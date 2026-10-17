# HƯỚNG DẪN KỸ THUẬT HỆ THỐNG XÁC THỰC VÀ PHÂN QUYỀN (BE-06 AUTH GUIDE)
## AlgoVisual Server Authentication, PBKDF2 Cryptographic Security & Session Lifecycle

---

### 1. TỔNG QUAN KIẾN TRÚC VÀ TIÊU CHUẨN

Hệ thống xác thực của AlgoVisual Server được thiết kế tuân thủ nghiêm ngặt theo đặc tả [PROTOCOL_V1.md](file:///D:/AlgoVisual/docs/backend/PROTOCOL_V1.md) (§1, §4, §5, §6) và tài liệu bổ sung quy chuẩn [OPERATION_SCHEMAS.md](file:///D:/AlgoVisual/docs/backend/OPERATION_SCHEMAS.md).

#### Các nguyên lý bảo mật bất biến:
1. **Xác thực qua kênh mã hóa TCP (Encrypted Channel Only)**:
   - Toàn bộ giao tiếp xác thực chỉ được phép thực thi sau khi hoàn tất bắt tay mật mã RSA-3072 OAEP và thiết lập kênh mã hóa AES-256 GCM hai chiều (Direction 0x01 / 0x02) với số thứ tự đơn điệu chống phát lại (anti-replay).
   - Tuyệt đối không hỗ trợ hoặc chuyển giao qua kết nối bản rõ (plaintext).
2. **Kỷ luật băm mật khẩu chuẩn OWASP**:
   - Sử dụng giải thuật chuẩn `PBKDF2WithHmacSHA256` với **600,000 vòng lặp (iterations)** (theo khuyến nghị OWASP Password Storage Cheat Sheet).
   - Salt ngẫu nhiên bảo mật $\ge 16$ bytes tạo từ `SecureRandom`.
   - Kết quả băm 32 bytes (256 bits), mã hóa Base64 chuẩn RFC 4648. Kiểm tra giới hạn độ dài chuỗi Base64 trước khi giải mã ($20 \le \text{salt} \le 64$, $40 \le \text{hash} \le 64$).
   - So sánh chuỗi băm thời gian không đổi bằng `MessageDigest.isEqual` chống tấn công định thời (timing attacks).
   - Vệ sinh bộ nhớ: Mảng `char[]` mật khẩu, `PBEKeySpec` và toàn bộ các mảng byte hash trung gian (`derivedHash`, `salt`, `expectedHash`, `computedHash`) được ghi đè `\0` / xóa sạch trong khối `finally`.
   - Giới hạn tải băm: Hạn chế tối đa 2 tác vụ băm PBKDF2 đồng thời bằng `Semaphore` non-blocking. Khi hàng đợi băm đầy, trả về mã lỗi `ErrorCode.SERVER_BUSY` (retryable=true).
   - Chống vét cạn tài khoản (User Enumeration Defense): Thực hiện dummy hash 600,000 vòng lặp khi tên đăng nhập không tồn tại nhằm duy trì độ trễ tương đương.
3. **Quản lý phiên gắn liền với kết nối (Connection-Bound Principal)**:
   - Trạng thái người dùng (`principal`) được lưu trực tiếp trên đối tượng kết nối `ConnectionContext` của socket hiện thời.
   - Cổng bảo vệ nghiệp vụ (`Authentication Gate`): Mọi thao tác ngoài allowlist chưa đăng nhập (`PING`, `AUTH_REGISTER`, `AUTH_LOGIN`, cùng 5 thao tác thuộc Chế độ dùng thử `USE-TRIAL`: `GRAPH_VALIDATE`, `CPU_VALIDATE`, `GRAPH_SOLVE`, `CPU_SCHEDULE`, và `DATASET_LIST` - với danh sách bộ dữ liệu công khai `PUBLIC` duy nhất, không làm lộ bản ghi/số lượng riêng tư) khi chưa đăng nhập đều bị từ chối với `ErrorCode.UNAUTHENTICATED`.
   - `AUTH_REGISTER`: Lưu thông tin vào CSDL nhưng **không tự động đăng nhập** (theo đúng bổ sung quy chuẩn `OPERATION_SCHEMAS.md`).
   - `AUTH_LOGIN`: Xác thực thông tin qua DB và gán định danh phiên trên kết nối hiện tại một cách nguyên tử thông qua `context.tryBindPrincipal(...)`. Nếu kết nối bị đóng hoặc yêu cầu bị hủy, từ chối gán danh tính muộn (late auth binding).
   - Socket mới kết nối không bao giờ kế thừa phiên của socket cũ.
   - Khi socket ngắt kết nối hoặc hết hạn idle timeout (mặc định 10 phút), phiên tự động hủy bỏ.
4. **Vòng đời đăng xuất chuẩn xác (Delivery Before Close)**:
   - Khi nhận `AUTH_LOGOUT`, máy chủ hủy phiên (`clearPrincipal`), đánh dấu đóng socket sau phản hồi (`requestCloseAfterResponse`).
   - Phản hồi `{ success: true }` được gửi thành công và hoàn tất ghi xuống tầng mạng; socket được đóng êm thuận (`closeQuietly`) **TRƯỚC KHI** gọi `endRpc` đánh thức vòng lặp đọc.
   - Không có yêu cầu nào tiếp theo được phép nhận hoặc tiếp nhận xử lý sau khi đã yêu cầu đăng xuất.
5. **Giao dịch đổi mật khẩu an toàn & Vô hiệu hóa phiên đồng thời**:
   - Sử dụng khóa đồng bộ theo người dùng có giới hạn thời gian (`ReentrantLock` theo stripe, ngắt theo thời hạn deadline còn lại) kết hợp khóa dòng CSDL (`SELECT ... FOR UPDATE`) trong giao dịch PostgreSQL độc lập.
   - Kiểm tra tính hợp lệ của principal ngay sau khi nhận khóa per-user để tránh xung đột với các phiên đã bị vô hiệu hóa đồng thời.
   - Tạo salt mới và cập nhật hash mới theo chuẩn ACID. Kiểm tra hủy bỏ giữa các bước tốn kém và trước khi commit (tự động rollback CSDL khi bị hủy trước commit).
   - **Bảo đảm dọn dẹp hậu commit (Mandatory Post-Commit Security Cleanup)**: Ngay sau khi commit thành công vào CSDL, máy chủ **luôn luôn thực thi vô hiệu hóa và đóng toàn bộ các kết nối đồng thời khác của cùng người dùng** qua `ConnectionRegistry` dưới khóa per-user còn đang giữ (ngăn chặn tuyệt đối đăng nhập cạnh tranh bằng mật khẩu cũ). Hành vi dọn dẹp này được thực thi vô điều kiện ngay cả khi yêu cầu bị ngắt/hủy hoặc socket hiện tại bị ngắt kết nối ngay sau commit (phân biệt rạch ròi giữa rollback trước commit và trạng thái đã commit kèm lost reply).
6. **Bộ giới hạn tần suất hai lớp tách biệt & Cửa sổ cố định đơn điệu (Monotonic Fixed-Window Rate Limiter)**:
   - Tách biệt hoàn toàn ngân sách cho phép thử (`attemptCount`) và bộ đếm lỗi (`failureCount`).
   - `checkAllowed(key)` tự động trừ ngân sách thử cho mọi thao tác đắt đỏ (`AUTH_REGISTER`, `AUTH_LOGIN`, `PASSWORD_CHANGE`).
   - Đăng nhập thành công chỉ reset bộ đếm lỗi (`failureCount = 0`), **tuyệt đối không bao giờ reset ngân sách thử (`attemptCount`)**, ngăn chặn việc kẻ tấn công lợi dụng một tài khoản hợp lệ để vét cạn tài nguyên.
   - **Ngân sách toàn cục định mức chuẩn**: Mặc định 2,000 lượt thử toàn cục (`DEFAULT_MAX_GLOBAL_ATTEMPTS = 2000`) bảo vệ CPU khỏi tấn công PBKDF2 phân tán qua nhiều địa chỉ IP khác nhau.
   - **Thời gian đơn điệu (Monotonic Clock)**: Sử dụng `System.nanoTime()` chuyển đổi sang mili-giây nhất quán, độc lập hoàn toàn với đồng hồ hệ thống wall-clock, loại bỏ triệt để rủi ro tua ngược/tua xuôi thời gian (chống clock manipulation).
   - **Cửa sổ thời gian cố định (Fixed-Duration Window)**: 60,000 ms (1 phút). Dung lượng tối đa: 1,000 bản ghi, fail-closed khi đầy bộ nhớ, không bao giờ tự ý đẩy các địa chỉ đang bị chặn ra khỏi bộ nhớ.
   - Kiểm soát biên tham số nghiêm ngặt trong constructor, chống tràn số học (arithmetic overflow).
7. **Bảo mật dữ liệu tuyệt đối (Zero Secret Exposure)**:
   - Các phản hồi DTO, nhật ký hệ thống (logs), ngoại lệ và phương thức `toString()` không bao giờ in salt, hash, mật khẩu hay chuỗi SQL thô.

---

### 2. DANH MỤC CÁC THAO TÁC XÁC THỰC (OPERATIONS CATALOG)

| Mã Thao Tác | Request Payload | Response Data | Yêu Cầu Đăng Nhập | Mô Tả Nghiệp Vụ |
| :--- | :--- | :--- | :--- | :--- |
| `AUTH_REGISTER` | `RegisterRequestDto` | `AuthProfileResponseDto` | Không | Đăng ký tài khoản mới; kiểm tra trùng username; lưu thông tin CSDL; không tự động đăng nhập. |
| `AUTH_LOGIN` | `LoginRequestDto` | `AuthProfileResponseDto` | Không | Kiểm tra mật khẩu; gán principal cho socket; reset bộ đếm lỗi; trả thông tin hồ sơ. |
| `AUTH_ME` | `EmptyPayloadDto` | `AuthProfileResponseDto` | **Có** | Lấy thông tin hồ sơ người dùng hiện tại từ CSDL thông qua principal của socket. |
| `AUTH_LOGOUT` | `EmptyPayloadDto` | `SuccessResponseDto` | **Có** | Xóa principal khỏi socket; gửi phản hồi thành công; đóng socket êm thuận. |
| `PROFILE_UPDATE` | `ProfileUpdateRequestDto` | `AuthProfileResponseDto` | **Có** | Cập nhật họ tên, giới tính, ngày sinh. Username là bất biến không thể sửa. |
| `PASSWORD_CHANGE`| `PasswordChangeRequestDto`| `SuccessResponseDto` | **Có** | Xác thực mật khẩu cũ; đổi salt + hash mới; đóng các kết nối khác của cùng user. |

---

### 3. QUY TẮC THẨM ĐỊNH DỮ LIỆU ĐẦU VÀO (INPUT VALIDATION SPEC)

Mọi yêu cầu gửi lên máy chủ đều được thẩm định ngữ nghĩa nghiêm ngặt trước khi tương tác với CSDL. Lỗi thẩm định trả về `ErrorCode.VALIDATION_FAILED` kèm mảng `FieldDiagnosticDto` chi tiết:

1. **Username (`tên đăng nhập`)**:
   - Độ dài: từ 3 đến 32 ký tự.
   - Thẩm định trên chuỗi đầu vào thực tế (actual input) trước khi chuyển chữ thường: từ chối nếu có khoảng trắng bao quanh hoặc khoảng trắng xen kẽ.
   - Tập ký tự hợp lệ: chữ cái ASCII (`a-z`, `A-Z`), chữ số (`0-9`), dấu chấm (`.`), gạch dưới (`_`), gạch ngang (`-`).
   - Chuẩn hóa: `Locale.ROOT` chuyển về chữ thường để bảo đảm tính duy nhất không phân biệt hoa thường (không cắt tỉa).
2. **Password (`mật khẩu`)**:
   - Độ dài: từ 8 đến 128 ký tự.
   - Tuyệt đối không cắt tỉa (no trim) và không cắt ngắn (no truncation).
3. **Full Name (`họ và tên`)**:
   - Độ dài chuỗi thực tế: từ 1 đến 100 ký tự (ngăn chặn bypass bằng chuỗi khoảng trắng quá khổ).
   - Không được để trống.
4. **Gender (`giới tính`)**:
   - Với `AUTH_REGISTER`: tùy chọn, mặc định là `"Chưa cập nhật"` nếu không cung cấp hoặc để trống.
   - Với `PROFILE_UPDATE`: trường bắt buộc (required).
   - Giá trị hợp lệ theo tiếng Việt chuẩn: `"Nam"`, `"Nữ"`, `"Khác"`, `"Chưa cập nhật"`.
5. **Date of Birth (`ngày sinh`)**:
   - Tùy chọn (nullable). Nếu có, phải đúng định dạng chuẩn ISO-8601 (`YYYY-MM-DD`).
   - Phải là ngày hợp lệ theo lịch thực tế và **không được ở tương lai** so với thời điểm hiện tại.

---

### 4. CẤU HÌNH HỆ THỐNG VÀ THAM SỐ KHỞI ĐỘNG

Các tham số cấu hình xác thực được thiết lập trong tệp `config/server.properties` (được Git bỏ qua):

```properties
# ==============================================================================
# ALGOVISUAL SERVER CONFIGURATION
# ==============================================================================
server.host=127.0.0.1
server.port=5050
server.max_connections=8

# Compute pool & timeouts
server.compute_workers=4
server.compute_queue_capacity=16
server.handshake_timeout_ms=5000
server.request_timeout_ms=30000
server.compute_deadline_ms=10000
server.session_idle_timeout_ms=600000

# ==============================================================================
# OPT-IN DEMO USER SEED CONFIGURATION
# (Mặc định seed.demo_enabled=false, chỉ kích hoạt khi kiểm thử môi trường đóng)
# ==============================================================================
seed.demo_enabled=false
seed.demo_username=demo_account
seed.demo_password=DemoPassword123!
seed.demo_fullname=AlgoVisual Demo User
seed.demo_gender=Chưa cập nhật
seed.demo_dob=2000-01-01
```

> [!IMPORTANT]
> **Quy tắc an toàn Demo Seed**:
> 1. Tính năng khởi tạo tài khoản mẫu (`DemoUserSeedService`) mặc định bị tắt (`seed.demo_enabled=false`).
> 2. Không bao giờ tự động khởi tạo trên CSDL thực tế khi chưa bật cờ cấu hình.
> 3. Nếu tài khoản demo đã tồn tại trong CSDL, hệ thống chỉ ghi log thông báo và **không bao giờ ghi đè** lên tài khoản hiện hữu.
> 4. Toàn bộ các trường của tài khoản demo được thẩm định nghiêm ngặt qua `AuthValidator.validateRegister`.
> 5. Thông điệp lỗi ghi log là thông điệp tổng quát an toàn, không bao giờ chứa chi tiết SQL, hash, salt hay thông tin dòng bản ghi.

---

### 5. KIẾN TRÚC MÃ NGUỒN VÀ TÍNH NĂNG CHÍNH

Tầng xác thực phía máy chủ được tổ chức trong gói `com.algorithmstudio.server.auth`:

- **[`PasswordHashService.java`](file:///D:/AlgoVisual/server/src/main/java/com/algorithmstudio/server/auth/PasswordHashService.java)**:
  - Hiện thực băm `PBKDF2WithHmacSHA256` với 600,000 vòng lặp.
  - Quản lý đồng thời qua `Semaphore(2)`. Ném `ServerBusyException` khi quá tải.
  - Hàm `computeDummyHash()` thực thi đúng 600,000 vòng lặp ngăn chặn rò rỉ thời gian.
  - Vệ sinh sạch mảng ký tự mật khẩu và mảng byte hash trong bộ nhớ RAM.
- **[`AuthValidator.java`](file:///D:/AlgoVisual/server/src/main/java/com/algorithmstudio/server/auth/AuthValidator.java)**:
  - Thẩm định toàn bộ các trường đầu vào theo luật nghiệp vụ chuẩn.
- **[`AuthRateLimiter.java`](file:///D:/AlgoVisual/server/src/main/java/com/algorithmstudio/server/auth/AuthRateLimiter.java)**:
  - Giới hạn tần suất hai lớp tách biệt: ngân sách thử độc lập với bộ đếm lỗi.
  - Dung lượng hữu hạn 1,000 khóa, cửa sổ thời gian cố định đơn điệu 60 giây (`System.nanoTime`), ngân sách toàn cục mặc định 2,000 lần thử chống DoS phân tán.
  - Cơ chế fail-closed khi đầy bộ nhớ, bảo vệ chống tràn số học (arithmetic overflow), hỗ trợ injected clock đơn điệu phục vụ kiểm thử.
- **[`AuthService.java`](file:///D:/AlgoVisual/server/src/main/java/com/algorithmstudio/server/auth/AuthService.java)**:
  - Dịch vụ nghiệp vụ trung tâm kết nối trực tiếp với PostgreSQL qua `DatabaseConnectionPool`.
  - Khóa đồng bộ per-user `ReentrantLock` theo stripe có giới hạn thời gian (deadline-aware, interruptible) kết hợp khóa dòng CSDL (`SELECT FOR UPDATE`).
  - Kiểm tra hủy bỏ yêu cầu tại các ranh giới đắt đỏ và trước khi commit giao dịch; tự động rollback CSDL khi bị hủy trước commit.
  - Gán principal nguyên tử thông qua `context.tryBindPrincipal(...)`.
  - Bảo đảm dọn dẹp vô hiệu hóa các phiên kết nối khác ngay sau khi commit thành công dưới khóa per-user, ngay cả khi kết nối bị ngắt hoặc yêu cầu bị hủy sau commit.
- **[`AuthHandlers.java`](file:///D:/AlgoVisual/server/src/main/java/com/algorithmstudio/server/auth/AuthHandlers.java)**:
  - Bộ điều phối các thao tác nhận envelope từ client và ánh xạ tới `AuthService`.
  - Bắt ngoại lệ `ServerBusyException` và ánh xạ chuẩn sang `ErrorCode.SERVER_BUSY` (retryable=true).
- **[`DemoUserSeedService.java`](file:///D:/AlgoVisual/server/src/main/java/com/algorithmstudio/server/auth/DemoUserSeedService.java)**:
  - Dịch vụ khởi tạo tài khoản mẫu opt-in an toàn, thẩm định qua `AuthValidator`, không để lộ SQL/hash.

---

### 6. QUY TRÌNH KIỂM THỬ VÀ XÁC MINH HỆ THỐNG

Để thực thi bộ kiểm thử xác thực và toàn bộ reactor backend:

```powershell
# Chạy bộ kiểm thử đơn vị và tích hợp xác thực
.\mvnw.cmd test "-Dtest=OwnerAuthLimiterTest,OwnerAuthCancellationIntegrationTest,AuthRateLimiterTest,AuthValidatorTest,PasswordHashServiceTest,PostgresAuthIntegrationTest,ServerAuthTcpIntegrationTest" "-Dsurefire.failIfNoSpecifiedTests=false"

# Chạy toàn bộ 273 bài kiểm thử của Reactor Maven
.\mvnw.cmd test
```

Tất cả các bài kiểm thử đều sử dụng schema ngẫu nhiên tạm thời trên PostgreSQL cục bộ (`test_*`) và tự động dọn dẹp sau khi kết thúc, không bao giờ can thiệp vào schema `public` hay làm lộ mật khẩu ra màn hình console.
