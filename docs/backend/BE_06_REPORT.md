# BÁO CÁO KỸ THUẬT GÓI CÔNG VIỆC BE-06 (FINAL OWNER REVIEW LOOP 2 CLOSEOUT)
## Production PostgreSQL Authentication, PBKDF2 Cryptographic Security & Session Lifecycle Architecture

---

### 1. TỔNG QUAN THỰC HIỆN VÀ PHẠM VI (EXECUTIVE SUMMARY)

Gói công việc **BE-06 (Final Owner Review Loop 2 Closeout)** đã hoàn thành toàn diện việc củng cố tầng xác thực sản xuất cho AlgoVisual Server, tích hợp đầy đủ cơ sở dữ liệu PostgreSQL 18 thực tế, giải quyết triệt để toàn bộ các phản hồi từ Chủ sở hữu (Owner Review Loop 1 và Loop 2), tuân thủ nghiêm ngặt theo đặc tả [PROTOCOL_V1.md](file:///D:/AlgoVisual/docs/backend/PROTOCOL_V1.md) (§1, §4, §5, §6), tài liệu bổ sung quy chuẩn [OPERATION_SCHEMAS.md](file:///D:/AlgoVisual/docs/backend/OPERATION_SCHEMAS.md), và các yêu cầu kỹ thuật trong `BE_06_OWNER_REVIEW_NOTES.md`.

#### Các cải tiến an ninh cốt lõi hoàn thiện trong Loop 2:
1. **Khắc phục triệt để lỗ hổng an ninh dọn dẹp hậu commit (`AuthService.changePassword`)**:
   - Trong phiên bản trước, `checkCancellation(context)` được đặt trước lệnh `registry.invalidateOtherSessionsForUser(...)`. Khi kết nối bị ngắt hoặc hết hạn deadline ngay sau khi commit CSDL thành công, thao tác đổi mật khẩu đã ghi bền vững vào PostgreSQL nhưng việc vô hiệu hóa các phiên đồng thời khác của người dùng lại bị bỏ qua (bỏ sót dọn dẹp an ninh).
   - **Giải pháp dứt điểm**: Lệnh vô hiệu hóa toàn bộ các phiên khác của cùng người dùng qua `registry.invalidateOtherSessionsForUser(userId, context.getSessionId())` được đặt trong khối `finally` của khối lệnh hậu commit (`if (committed)`). Thao tác này được bảo đảm **LUÔN LUÔN THỰC THI VÔ ĐIỀU KIỆN** ngay cả khi yêu cầu bị ngắt/hủy, socket bị đóng hoặc hook kiểm thử ném ngoại lệ.
   - **Giữ khóa per-user xuyên suốt dọn dẹp**: Khóa stripe `ReentrantLock` theo người dùng tiếp tục được giữ nguyên trong suốt quá trình commit CSDL và vô hiệu hóa các phiên khác, ngăn chặn tuyệt đối trường hợp một yêu cầu đăng nhập cạnh tranh sử dụng mật khẩu cũ có thể vượt qua xác thực hoặc liên kết phiên trước khi quá trình dọn dẹp hoàn tất.
   - **Phân biệt rõ ràng hai trạng thái**:
     - *Hủy bỏ trước commit (Pre-commit cancellation)*: Giao dịch CSDL bị hủy, rollback hoàn toàn dữ liệu, mật khẩu cũ giữ nguyên, không vô hiệu hóa phiên nào.
     - *Đã commit thành công kèm mất phản hồi (Committed state + Lost reply)*: Mật khẩu mới đã lưu bền vững, toàn bộ các phiên khác của cùng user bị đóng và xóa principal, phiên hiện tại đã đóng không bị hồi sinh (resurrected), ném `InterruptedException` thể hiện việc mất kênh gửi phản hồi.
   - **Kiểm thử hồi quy thực tế**: Bổ sung bài kiểm thử hồi quy CSDL thực tế `testPostCommitCancellationInvalidatesOtherSessions` sử dụng hook kiểm thử package-private hẹp `setPostCommitHookForTest` mô phỏng ngắt socket/hủy context ngay sau commit: xác minh mật khẩu mới được lưu trong DB, tất cả các phiên khác của cùng user bị đóng, các phiên của user khác hoàn toàn không bị ảnh hưởng, phiên hiện tại giữ nguyên trạng thái đóng. Đồng thời xác minh bài kiểm thử hủy bỏ trước commit vẫn PASS 100%.

2. **Chuẩn hóa bộ giới hạn tần suất đơn điệu & Cửa sổ cố định (`AuthRateLimiter`)**:
   - **Đồng hồ đơn điệu thực tế**: Thay thế `System::currentTimeMillis` bằng `MONOTONIC_CLOCK = () -> TimeUnit.NANOSECONDS.toMillis(System.nanoTime())` trên toàn bộ các constructor sản xuất, loại bỏ hoàn toàn khả năng bị tấn công thao túng thời gian hệ thống wall-clock (NTP skew, daylight saving, tua ngược/tua xuôi thời gian).
   - **Cửa sổ thời gian cố định (Fixed-Duration Window)**: Văn bản hóa chính xác mô hình cửa sổ cố định 60,000 ms (1 phút) với việc reset bộ đếm khi thời gian đơn điệu trôi qua ngưỡng cửa sổ, không phải sliding event log tiêu tốn bộ nhớ.
   - **Đấu nối chuẩn ngân sách toàn cục mặc định**: Constructor mặc định `new AuthRateLimiter()` đấu nối tường minh tới hằng số `DEFAULT_MAX_GLOBAL_ATTEMPTS = 2000` (thay vì giá trị tính toán thừa 10,000 trước đó).
   - **Bảo vệ chống tràn số học (Arithmetic Overflow Guards)**: master constructor kiểm soát nghiêm ngặt biên tham số đầu vào (`maxCapacity <= 100,000`, `windowMs <= 86,400,000 ms`, `maxAttempts <= 10,000`, `maxGlobalAttempts <= 1,000,000`); hàm `calculateSafeGlobalBudget` kẹp an toàn tích `capacity * attempts` tránh tràn số nguyên âm.
   - **Bổ sung 4 bài kiểm thử đơn vị chuyên sâu**: kiểm tra hằng số mặc định 2000, kiểm tra chặn biên tham số/chống tràn, kiểm tra rollover cửa sổ đơn điệu cho cả quota cá nhân và toàn cục, kiểm tra tranh chấp đồng thời 2 worker trên cùng một địa chỉ IP (đảm bảo đúng 10 lượt thành công, 20 lượt bị từ chối với `RESOURCE_LIMIT`, không có race condition).

3. **Đồng bộ cấu hình tài khoản mẫu Opt-In (`DemoUserSeedService`)**:
   - Hỗ trợ đầy đủ các thuộc tính cấu hình không bí mật tùy chọn: `seed.demo_fullname`, `seed.demo_gender`, `seed.demo_dob` (hỗ trợ cả định dạng dấu chấm và dấu gạch dưới).
   - Toàn bộ dữ liệu tài khoản mẫu được thẩm định qua `AuthValidator.validateRegister`.
   - Cập nhật đồng bộ tài liệu mẫu `config/server.properties.example` và `docs/backend/AUTH_GUIDE.md`. Mặc định tắt an toàn (`seed.demo_enabled=false`), không ghi đè tài khoản hiện hữu, không in thông tin mật khẩu hay lỗi SQL ra log.

---

### 2. CÁC TỆP ĐÃ TẠO MỚI VÀ SỬA ĐỔI TRONG BE-06

#### Tệp mã nguồn sản xuất (`server/src/main`):
1. `com.algorithmstudio.server.auth.PasswordHashResult`: Bản ghi bất biến đóng gói thông tin hash PBKDF2; che giấu salt và hash trong `toString()` (`[PROTECTED]`).
2. `com.algorithmstudio.server.auth.PasswordHashService`: Hiện thực băm `PBKDF2WithHmacSHA256` 600,000 iterations, salt 16B, hash 32B, kiểm tra biên độ dài Base64 trước decode, xóa trắng mảng ký tự và mảng byte trung gian trong `finally`, Semaphore(2) cap, dummy hash cho username không tồn tại.
3. `com.algorithmstudio.server.auth.AuthException`: Ngoại lệ miền xác thực mang mã `ErrorCode` và danh sách chi tiết `FieldDiagnosticDto`.
4. `com.algorithmstudio.server.auth.AuthValidator`: Thẩm định cú pháp/ngữ nghĩa: username ASCII 3..32 ký tự không khoảng trắng (chuẩn hóa `Locale.ROOT`), mật khẩu 8..128 ký tự không cắt tỉa, họ tên 1..100 ký tự thực tế, enum giới tính tiếng Việt (`"Nam"`, `"Nữ"`, `"Khác"`, `"Chưa cập nhật"`), ngày sinh ISO không ở tương lai.
5. `com.algorithmstudio.server.auth.AuthRateLimiter`: Bộ giới hạn tần suất 2 lớp (tách biệt attempt budget và failure counter), ngân sách toàn cục mặc định 2,000, cửa sổ cố định đơn điệu 60s (`System.nanoTime`), fail-closed khi đầy dung lượng, bảo vệ chống tràn số học.
6. `com.algorithmstudio.server.auth.AuthService`: Dịch vụ nghiệp vụ xác thực trung tâm kết nối PostgreSQL, stripe lock `ReentrantLock` theo deadline, liên kết principal nguyên tử `tryBindPrincipal`, dọn dẹp vô hiệu hóa các phiên khác vô điều kiện sau commit trong `changePassword`.
7. `com.algorithmstudio.server.auth.AuthHandlers`: Bộ ánh xạ envelope RPC sang `AuthService`, xử lý ngoại lệ `ServerBusyException` sang `ErrorCode.SERVER_BUSY` (retryable=true).
8. `com.algorithmstudio.server.auth.DemoUserSeedService`: Dịch vụ khởi tạo tài khoản mẫu opt-in an toàn, thẩm định qua `AuthValidator`, hỗ trợ đầy đủ các knob cấu hình hồ sơ.

#### Tệp kiểm thử tự động (`server/src/test`):
9. `OwnerAuthLimiterTest`: 3 bài kiểm thử của Chủ sở hữu (bảo toàn nguyên vẹn 100%).
10. `OwnerAuthCancellationIntegrationTest`: 1 bài kiểm thử tích hợp CSDL của Chủ sở hữu (bảo toàn nguyên vẹn 100%).
11. `AuthRateLimiterTest`: 11 bài kiểm thử đơn vị (bổ sung 4 bài kiểm thử Loop 2: hằng số mặc định, chống tràn biên, rollover đơn điệu, 2-worker per-address race).
12. `AuthValidatorTest`: 10 bài kiểm thử đơn vị cho toàn bộ các quy tắc thẩm định.
13. `PasswordHashServiceTest`: 7 bài kiểm thử đơn vị: tính ngẫu nhiên salt, Base64, độ trễ PBKDF2 600k iterations, Semaphore(2) cap, dummy hash.
14. `PostgresAuthIntegrationTest`: 17 bài kiểm thử tích hợp PostgreSQL 18 qua schema ngẫu nhiên: đăng ký, trùng username, sai mật khẩu, đổi mật khẩu, cập nhật hồ sơ, demo user seed, đóng dọn dẹp mock context/socket qua `@AfterEach`, hủy bỏ trước commit rollback DB, ánh xạ Semaphore busy sang `SERVER_BUSY`, và kiểm thử hồi quy dọn dẹp hậu commit khi bị ngắt kết nối.
15. `ServerAuthTcpIntegrationTest`: 3 bài kiểm thử tích hợp toàn trình qua socket TCP mã hóa RSA-3072 + AES-256 GCM (ACK-then-EOF, hủy phiên đồng thời, idle timeout 10 phút).

#### Tệp tài liệu và cấu hình mẫu:
16. `config/server.properties.example`: Mẫu cấu hình máy chủ bổ sung các knob hồ sơ demo không bí mật.
17. `docs/backend/AUTH_GUIDE.md`: Hướng dẫn kỹ thuật hệ thống xác thực cập nhật đầy đủ đặc tả Loop 2.
18. `docs/backend/BE_06_REPORT.md`: Báo cáo kỹ thuật gói công việc BE-06 hoàn chỉnh.

---

### 3. ĐO LƯỜNG VÀ ĐÁNH GIÁ HIỆU NĂNG PBKDF2 TRÊN MÁY CHỦ (HOST BENCHMARK)

Giải thuật băm mật khẩu `PBKDF2WithHmacSHA256` với 600,000 vòng lặp đã được đo lường thực tế trên môi trường máy chủ cục bộ:
- **Độ trễ băm đo được trên máy chủ**: **~461 ms đến 513 ms** cho mỗi lần băm (600,000 iterations).
- **Mức độ an toàn**: Độ trễ xấp xỉ 0.5s đạt tiêu chuẩn khuyến nghị OWASP Password Storage Cheat Sheet chống lại tấn công vét cạn bằng phần cứng GPU/FPGA/ASIC.
- **Giới hạn tài nguyên (Concurrency Cap)**: Với `Semaphore(2)`, máy chủ chỉ cho phép tối đa 2 tác vụ băm PBKDF2 song song. Khi hàng đợi băm đầy, trả về mã lỗi `ErrorCode.SERVER_BUSY` kèm `retryable=true`, bảo vệ tài nguyên CPU của hệ thống khỏi nghẽn luồng.

---

### 4. BẢNG TỔNG HỢP KẾT QUẢ KIỂM THỬ JUNIT SUREFIRE XML

Toàn bộ các bài kiểm thử đã được chạy và xác minh thông qua Maven Reactor:

```powershell
.\mvnw.cmd test
```

#### Số liệu chính xác trích xuất trực tiếp từ các tệp XML `TEST-*.xml` của Maven Surefire:

| Phân Hệ (Module) | Tổng Số Bài Kiểm Thử | Thất Bại (Failures) | Lỗi (Errors) | Bỏ Qua (Skipped) | Thời Gian Chạy | Trạng Thái |
| :--- | :---: | :---: | :---: | :---: | :---: | :---: |
| **`algorithm-core`** | **10** | **0** | **0** | **0** | **~0.7s** | **PASS** |
| **`client`** | **2** | **0** | **0** | **0** | **~1.7s** | **PASS** |
| **`protocol`** | **111** | **0** | **0** | **0** | **~6.7s** | **PASS** |
| **`server`** | **155** | **0** | **0** | **0** | **~53.8s** | **PASS** |
| **TỔNG CỘNG REACTOR** | **278** | **0** | **0** | **0** | **~1m 03s** | **BUILD SUCCESS** |

#### Chi tiết 52 bài kiểm thử thuộc phạm vi xác thực BE-06 (Module `server`):

1. **`OwnerAuthLimiterTest`**: **3/3 PASS** (Owner Tests)
   - `successfulLoginCannotResetTheAdmissionBudget`: PASS
   - `admissionLimitsAttemptsEvenWithoutFailedLoginCallbacks`: PASS
   - `capacityCannotEvictAnActiveBlockedClientToAdmitNewKeys`: PASS
2. **`OwnerAuthCancellationIntegrationTest`**: **1/1 PASS** (Owner Test)
   - `cancellationWhileProfileUpdateIsBlockedRollsBackItsWrite`: PASS
3. **`AuthRateLimiterTest`**: **11/11 PASS**
   - `testNormalRequestsAllowed`: PASS
   - `testExceedingMaxFailuresRejectsWithResourceLimit`: PASS
   - `testSuccessResetsFailureCounter`: PASS
   - `testBoundedCapacityUnderLoad`: PASS
   - `testInjectedClockExpiry`: PASS
   - `testGlobalAdmissionBudget`: PASS
   - `testSmallConcurrencyCapacityAndAdmission`: PASS
   - `testDefaultConstructorWiresConstantsAndMonotonicClock`: PASS *(Loop 2)*
   - `testConstructorParameterBoundsAndOverflowProtection`: PASS *(Loop 2)*
   - `testMonotonicWindowRolloverForPerClientAndGlobalBudget`: PASS *(Loop 2)*
   - `testPerAddressConcurrencyWithTwoWorkers`: PASS *(Loop 2)*
4. **`AuthValidatorTest`**: **10/10 PASS**
   - Thẩm định toàn diện username ASCII thô không khoảng trắng, mật khẩu 8..128 ký tự không cắt tỉa, họ tên $\le 100$ ký tự thực tế, enum giới tính tiếng Việt (`"Nam"`, `"Nữ"`, `"Khác"`, `"Chưa cập nhật"`), ngày sinh ISO hợp lệ không ở tương lai.
5. **`PasswordHashServiceTest`**: **7/7 PASS**
   - Đo lường PBKDF2 600k iterations (~461-513 ms), vệ sinh mảng byte và char RAM, định dạng Base64, Semaphore(2) cap, dummy hash.
6. **`PostgresAuthIntegrationTest`**: **17/17 PASS**
   - Tích hợp thực tế với PostgreSQL 18 qua schema ngẫu nhiên độc lập (`test_*`): đăng ký, trùng username, sai mật khẩu, đổi mật khẩu, cập nhật hồ sơ, demo user seed, dọn dẹp mock context/socket qua `@AfterEach`, hủy bỏ trước commit kích hoạt rollback CSDL, ánh xạ Semaphore busy sang `ErrorCode.SERVER_BUSY`, và kiểm thử hồi quy dọn dẹp hậu commit khi socket bị ngắt kết nối (`testPostCommitCancellationInvalidatesOtherSessions`).
7. **`ServerAuthTcpIntegrationTest`**: **3/3 PASS**
   - Tích hợp socket TCP mã hóa RSA-3072 + AES-256 GCM: vòng đời PING $\rightarrow$ REGISTER $\rightarrow$ LOGIN $\rightarrow$ ME $\rightarrow$ PROFILE_UPDATE $\rightarrow$ PASSWORD_CHANGE $\rightarrow$ LOGOUT kèm ACK-then-EOF; hủy phiên đồng thời; hết hạn idle timeout 10 phút.

---

### 5. RÀ SOÁT CÁC CỔNG DỰ PHÒNG VÀ RANH GIỚI BẢO MẬT (RESIDUAL GATES)

1. **Giới hạn phạm vi gói công việc (Scope Boundary)**:
   - Toàn bộ công việc BE-06 chỉ thực thi tầng máy chủ (Server Backend), giao thức xác thực và cơ sở dữ liệu PostgreSQL.
   - Không can thiệp vào tầng giao diện người dùng JavaFX UI hay mã nguồn client hiện hành.
2. **Cổng dự phòng BE-08 (Residual Client GUI Gate)**:
   - Module `client` hiện thời vẫn đang sử dụng mock credentials cục bộ phục vụ demo ngoại tuyến độc lập.
   - Việc loại bỏ mock credentials, tích hợp client GUI trực tiếp vào kênh mạng mã hóa TCP với `AuthService` trên máy chủ và cập nhật chuyển đổi sang các DTO chuẩn sẽ được thực hiện đúng lộ trình tại gói công việc **BE-08 (Frontend-Backend Integration)**.
3. **Kỷ luật dọn dẹp môi trường (Environment Cleanliness)**:
   - Đã xác minh trên PostgreSQL cục bộ (`127.0.0.1:5432`): 0 schema tạm rò rỉ (`test_*`, `owner_*`).
   - Mọi kết nối socket kiểm thử và mock context đều được giải phóng triệt để.

---

### 6. KẾT LUẬN VÀ DỪNG CHỜ CHỦ SỞ HỮU (STOP FOR OWNER REVIEW)

Gói công việc BE-06 đã hoàn thành xuất sắc toàn bộ các tiêu chí kỹ thuật, an ninh mật mã, quản lý phiên và kiểm thử tự động, vượt qua 100% các bài kiểm thử cơ sở và kiểm thử của Chủ sở hữu:
- **Reactor Maven Build**: **SUCCESS (278/278 tests PASS, 0 Failures, 0 Errors, 0 Skipped)**.
- **Kỷ luật ranh giới**: Không chỉnh sửa `docs/TODO_Backend.md`, không tự ý chuyển sang BE-07.
- **DỪNG LẠI CHỜ CHỦ SỞ HỮU RÀ SOÁT (STOP FOR OWNER REVIEW)**.

## Owner closeout — 2026-10-08
OWNER ACCEPTED after initial implementation and two formal review loops. Independent owner full-reactor command `.\mvnw.cmd -q test` (session 10228) EXIT 0. Surefire XML: protocol 111, algorithm-core 10, server 155, client 2 = **278 tests, 0 failures/errors/skips**. Owner admission-limit regressions and real-PostgreSQL blocked-update cancellation regression pass. The post-commit password-change cancellation regression proves other same-user sessions are invalidated even when the originating connection closes after commit. Production limiter uses monotonic fixed windows and its documented global budget; successful calls retain attempt accounting. Accepted baseline changes stayed within authorized server seams; protocol/core/client unchanged. GUI remote auth remains BE-08, not claimed implemented here. BE-07 unlocked. No active Antigravity CLI; BE-06 conversation closed after owner acceptance.
