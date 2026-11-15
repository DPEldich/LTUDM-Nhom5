# CHƯƠNG 3. THIẾT KẾ HỆ THỐNG

## 3.1. Phân tích yêu cầu

Hệ thống AlgoVisual phục vụ việc học tập trực quan cấu trúc dữ liệu và giải thuật qua môi trường mạng máy tính. Ứng dụng phân định rõ ràng hai nhóm người dùng theo tiến trình trải nghiệm: **Khách vãng lai (Guest)** ở giai đoạn tiếp cận dùng thử và **Người dùng hệ thống (Authenticated User)** sau khi đã xác thực tài khoản.

### 3.1.1. Sơ đồ use case

Sơ đồ bên dưới mô tả dòng chức năng từ trái sang phải: bắt đầu từ các tác vụ dùng thử công khai của Khách vãng lai ở phần trước, chuyển tiếp qua hành động Đăng nhập để mở khóa các đặc quyền của Người dùng hệ thống ở phần sau, và kết thúc bằng việc lưu trữ tại các dịch vụ biên.

![Hình 3.1: Sơ đồ use case tổng quát theo trình tự: Khách vãng lai (trước) -> Người dùng hệ thống (sau)](../../scripts/report/images/so_do_use_case_tong_quat.png)

*Hình 3.1: Sơ đồ use case tổng quát theo trình tự: Khách vãng lai (trước) -> Người dùng hệ thống (sau)*

```mermaid
graph LR
    %% Định nghĩa màu sắc phân biệt trực quan
    classDef actorGuest fill:#EBF3FB,stroke:#185ABC,stroke-width:2.5px,color:#0D47A1;
    classDef actorUser fill:#E6F4EA,stroke:#137333,stroke-width:2.5px,color:#0D652D;
    classDef ucGuest fill:#FEF7E0,stroke:#EA8600,stroke-width:1.5px,color:#B06000;
    classDef ucUser fill:#F3E8FD,stroke:#7B1FA2,stroke-width:1.5px,color:#4A148C;
    classDef extStyle fill:#FCE8E6,stroke:#C5221F,stroke-width:2px,color:#B31412;

    %% PHẦN 1 (TRƯỚC - BÊN TRÁI): KHÁCH VÃNG LAI
    subgraph ZONE_GUEST ["PHẦN 1 (TRƯỚC): KHÁCH VÃNG LAI"]
        U_Guest["👤 KHÁCH VÃNG LAI<br/>(Guest)"]:::actorGuest
        
        UC_ViewAlgo(["Xem danh mục thuật toán"]):::ucGuest
        UC_RunAlgo(["Chạy mô phỏng từng bước"]):::ucGuest
        UC_InputData(["Nhập dữ liệu kiểm thử"]):::ucGuest
        
        UC_Register(["Đăng ký tài khoản"]):::ucGuest
        UC_Forgot(["Quên mật khẩu"]):::ucGuest
        UC_OTP(["Xác thực OTP qua Email"]):::ucGuest
        UC_Login(["Đăng nhập"]):::ucGuest
    end

    %% PHẦN 2 (SAU - TIẾP THEO SANG PHẢI): NGƯỜI DÙNG HỆ THỐNG
    subgraph ZONE_USER ["PHẦN 2 (SAU): NGƯỜI DÙNG HỆ THỐNG"]
        U_User["👤 NGƯỜI DÙNG HỆ THỐNG<br/>(Authenticated User)"]:::actorUser
        
        UC_ManageDataset(["Quản lý bộ dữ liệu cá nhân"]):::ucUser
        UC_Star(["Đánh giá / Yêu thích bộ dữ liệu"]):::ucUser
        UC_ExportTrace(["Xuất lịch sử vết JSON"]):::ucUser
        UC_ViewStats(["Xem thống kê cá nhân"]):::ucUser
        UC_Logout(["Đăng xuất an toàn"]):::ucUser
    end

    %% PHẦN 3 (PHẢI CÙNG): DỊCH VỤ NGOÀI
    subgraph ZONE_EXT ["PHẦN 3: DỊCH VỤ NGOÀI"]
        S_Mail["✉️ Máy chủ gửi thư<br/>(Gmail SMTP)"]:::extStyle
        S_DB["🗄️ Cơ sở dữ liệu<br/>(PostgreSQL)"]:::extStyle
    end

    %% KẾT NỐI LUỒNG
    U_Guest ==> UC_ViewAlgo
    U_Guest ==> UC_RunAlgo
    U_Guest ==> UC_Register
    U_Guest ==> UC_Forgot
    U_Guest ==> UC_Login

    UC_RunAlgo -.->|"<<include>>"| UC_InputData
    UC_Register -.->|"<<include>>"| UC_OTP
    UC_Forgot -.->|"<<include>>"| UC_OTP

    UC_Login ==>|"<<xác thực thành công>>"| U_User

    U_User ==> UC_ManageDataset
    U_User ==> UC_Star
    U_User ==> UC_ExportTrace
    U_User ==> UC_ViewStats
    U_User ==> UC_Logout

    UC_OTP --> S_Mail
    UC_Login --> S_DB
    UC_ManageDataset --> S_DB
    UC_Star --> S_DB
    UC_ViewStats --> S_DB
```

### 3.1.2. Đặc tả các use case chính

#### Use case 1: Đăng ký tài khoản và kích hoạt qua OTP
* **Tác nhân:** Khách vãng lai (Guest).
* **Điều kiện tiên quyết:** Ứng dụng kết nối thành công tới Server qua cổng TCP và phiên bắt tay mã hóa ban đầu hoàn tất.
* **Luồng sự kiện chính:**
  1. Người dùng mở màn hình đăng ký, nhập họ tên, địa chỉ email, tên đăng nhập và mật khẩu.
  2. Client kiểm tra hợp lệ dữ liệu tại chỗ (độ dài mật khẩu $\ge 8$ ký tự, định dạng email chuẩn RFC 5322).
  3. Client sinh khóa phiên tạm, mã hóa gói tin `REGISTER_REQUEST` và gửi lên Server.
  4. Server xác minh email và tên đăng nhập chưa tồn tại trong cơ sở dữ liệu.
  5. Server sinh mã OTP ngẫu nhiên gồm 6 chữ số, thời hạn 5 phút, lưu vào bộ nhớ tạm kèm mã băm SHA-256.
  6. Server kích hoạt luồng ngầm gửi thư chứa OTP qua máy chủ Gmail SMTP và gửi gói `REGISTER_OTP_SENT` về Client.
  7. Client hiển thị giao diện nhập mã xác thực OTP.
  8. Người dùng nhập đúng 6 chữ số OTP.
  9. Server đối soát mã OTP: nếu khớp, Server băm mật khẩu bằng PBKDF2 (600.000 vòng lặp) và lưu người dùng mới vào bảng `users`.
  10. Server trả về `REGISTER_SUCCESS`. Client thông báo thành công và chuyển sang màn hình đăng nhập.
* **Các trường hợp lỗi:**
  * *Tên đăng nhập hoặc email đã tồn tại:* Server phản hồi `REGISTER_FAIL` kèm mã lỗi tương ứng; Client hiển thị cảnh báo đỏ cạnh trường nhập liệu.
  * *Gửi email OTP thất bại:* Nếu kết nối SMTP gián đoạn, Server trả về lỗi dịch vụ gửi thư, hủy giao dịch tạm và yêu cầu người dùng thử lại.
  * *OTP hết hạn hoặc nhập sai quá 5 lần:* Mã OTP bị hủy bỏ, Server yêu cầu người dùng ấn nút "Gửi lại mã mới".

#### Use case 2: Đăng nhập an toàn và thiết lập phiên mã hóa
* **Tác nhân:** Khách vãng lai, Người dùng đã đăng ký.
* **Điều kiện tiên quyết:** Server đang lắng nghe; Client đã nạp chứng chỉ công khai của Server (RSA Public Key Pinning).
* **Luồng sự kiện chính:**
  1. Client kết nối Socket tới Server và nhận khóa công khai RSA-3072 của Server.
  2. Client sinh ngẫu nhiên khóa đối xứng AES-256 (Session Key), mã hóa khóa này bằng RSA-OAEP và gửi qua gói `HANDSHAKE_INIT`.
  3. Server giải mã bằng RSA Private Key, hoàn tất thỏa thuận khóa phiên. Toàn bộ thông điệp trao đổi từ bước này đều được bảo vệ bằng AES-256-GCM.
  4. Người dùng nhập tên tài khoản và mật khẩu, ấn nút "Đăng nhập".
  5. Client đóng gói thông tin đăng nhập vào khung tin mã hóa và gửi gói `LOGIN_REQUEST`.
  6. Server truy vấn bảng `users` theo tên đăng nhập. Nếu tài khoản tồn tại, trích xuất chuỗi Salt và thực hiện băm mật khẩu vừa nhận bằng PBKDF2.
  7. Server so sánh chuỗi băm tính toán với giá trị trong CSDL bằng thuật toán so sánh thời gian hằng số (`MessageDigest.isEqual`).
  8. Khớp dữ liệu: Server cấp mã phiên `session_token` (UUID v4 ngẫu nhiên), gắn quyền người dùng vào `SessionContext` trong bộ nhớ và lưu vết đăng nhập vào bảng `account_usages`.
  9. Server gửi `LOGIN_SUCCESS` kèm theo thông tin hồ sơ rút gọn.
  10. Client lưu `session_token` vào bộ nhớ an toàn và mở giao diện làm việc chính (Dashboard).
* **Các trường hợp lỗi:**
  * *Sai tài khoản hoặc mật khẩu:* Server trả về `LOGIN_FAIL_AUTH` chung để ngăn chặn kỹ thuật dò quét tài khoản (user enumeration).
  * *Tài khoản bị khóa:* Trả về `LOGIN_FAIL_LOCKED` kèm lý do.
  * *Chữ ký xác thực gói tin (GCM Tag) không hợp lệ:* Ngắt kết nối ngay lập tức và ghi log cảnh báo tấn công giả mạo dữ liệu.

#### Use case 3: Chạy mô phỏng thuật toán và điều khiển từng bước
* **Tác nhân:** Người dùng (Khách vãng lai hoặc Người dùng hệ thống).
* **Điều kiện tiên quyết:** Client đang kết nối ổn định với Server.
* **Luồng sự kiện chính:**
  1. Người dùng chọn thuật toán từ danh mục (ví dụ: Sắp xếp nhanh - Quicksort, Dijkstra, Cây nhị phân AVL).
  2. Người dùng nhập mảng dữ liệu đầu vào hoặc chọn tính năng "Sinh ngẫu nhiên".
  3. Người dùng ấn nút "Bắt đầu chạy".
  4. Client đóng gói mã thuật toán, tham số cấu hình và mảng dữ liệu vào gói `ALGO_RUN_REQUEST` gửi lên Server.
  5. Server kiểm tra tính hợp lệ của tham số đầu vào (kích thước mảng, giới hạn giá trị).
  6. Server giao nhiệm vụ tính toán cho một luồng Worker riêng biệt (`AlgorithmEngine`). Quá trình chạy thuật toán sẽ ghi lại toàn bộ chuỗi biến đổi dữ liệu thành các khung vết thực thi (`ExecutionStepTrace`).
  7. Server tuần tự truyền tải các gói tin vết `ALGO_STEP_DATA` về Client qua đường truyền mạng.
  8. Phía Client, thành phần `VisualizationCanvas` diễn hoạt lại chuyển động của các phần tử đồ họa (đổi màu khi so sánh, hoán vị vị trí, phân nhánh cây).
  9. Người dùng có thể ấn các nút điều khiển: "Tạm dừng (Pause)", "Tiếp tục (Resume)", "Bước kế tiếp (Step Next)", "Bước trước (Step Back)" hoặc kéo thanh trượt điều chỉnh tốc độ từ 50ms đến 2000ms.
  10. Khi thuật toán hoàn tất, Server gửi gói `ALGO_COMPLETED`.
* **Các trường hợp lỗi:**
  * *Dữ liệu đầu vào sai quy cách:* Mảng chứa phần tử không phải số nguyên hoặc độ dài vượt quá giới hạn cho phép ($N > 200$ đối với mảng, $V > 50$ đối với đồ thị). Server từ chối và phản hồi `ALGO_INPUT_INVALID`.
  * *Mất kết nối mạng giữa chừng:* Client tự động dừng đồng hồ mô phỏng, bảo toàn trạng thái hiện tại và hiển thị hộp thoại cảnh báo gián đoạn đường truyền.

#### Use case 4: Quản lý và chia sẻ bộ dữ liệu (Dataset)
* **Tác nhân:** Người dùng hệ thống đã đăng nhập.
* **Điều kiện tiên quyết:** Phiên làm việc còn hiệu lực (`session_token` hợp lệ).
* **Luồng sự kiện chính:**
  1. Người dùng mở bảng điều khiển "Bộ dữ liệu của tôi" và chọn "Tạo mới".
  2. Nhập tiêu đề, mô tả tóm tắt, chọn loại cấu trúc dữ liệu tương thích (Mảng, Đồ thị có trọng số, Danh sách liên kết) và nhập nội dung dữ liệu JSON.
  3. Chọn chế độ hiển thị: Công khai (Public) hoặc Riêng tư (Private).
  4. Client tự động sinh một mã `idempotencyKey` duy nhất cho giao dịch này để ngăn chặn tình trạng ấn lưu hai lần do độ trễ mạng.
  5. Gửi gói `DATASET_CREATE_REQUEST` kèm `idempotencyKey` lên Server.
  6. Server kiểm tra trong bảng `idempotency_records`: nếu khóa chưa từng xuất hiện, tiến hành ghi bản ghi vào bảng `datasets` với số phiên bản `version = 1`.
  7. Server phản hồi `DATASET_CREATE_SUCCESS` kèm ID của bộ dữ liệu mới tạo.
  8. Giao diện Client cập nhật bộ dữ liệu vào bảng danh sách cá nhân.
* **Các trường hợp lỗi:**
  * *Mạng chập chờn khiến Client gửi lại:* Server phát hiện trùng `idempotencyKey`, lập tức trả về kết quả thành công của giao dịch trước mà không chèn bản ghi trùng lặp vào CSDL.
  * *Cấu trúc JSON không khớp với kiểu cấu trúc dữ liệu:* Server trả về mã lỗi `DATASET_VALIDATION_ERROR` kèm vị trí dòng lỗi.

#### Use case 5: Đánh giá và lưu bộ dữ liệu yêu thích (Star Dataset)
* **Tác nhân:** Người dùng hệ thống đã đăng nhập.
* **Điều kiện tiên quyết:** Bộ dữ liệu mục tiêu đang ở trạng thái công khai (Public).
* **Luồng sự kiện chính:**
  1. Người dùng duyệt danh mục bộ dữ liệu cộng đồng và chọn một bộ dữ liệu quan tâm.
  2. Ấn vào biểu tượng ngôi sao để yêu thích.
  3. Client gửi gói tin `DATASET_STAR_TOGGLE` mang theo `dataset_id` và mã phiên.
  4. Server mở giao dịch trong CSDL, chèn bản ghi vào bảng `dataset_stars`. Nếu bản ghi đã tồn tại, xóa bỏ (bỏ thích).
  5. Cập nhật lại số lượng sao đếm được và trả về kết quả `DATASET_STAR_UPDATED` kèm trạng thái mới.
  6. Client cập nhật ngay số lượng sao trên giao diện mà không cần tải lại toàn bộ danh sách.
* **Các trường hợp lỗi:**
  * *Tự đánh giá bộ dữ liệu của chính mình:* Tùy theo cấu hình nghiệp vụ, hệ thống cho phép hoặc trả về cảnh báo nhắc nhở.
  * *Bộ dữ liệu vừa bị tác giả chuyển về chế độ Private hoặc đã bị xóa:* Server báo lỗi `DATASET_NOT_FOUND`, Client tự động gỡ bỏ mục đó khỏi giao diện cộng đồng.

---

## 3.2. Kiến trúc hệ thống

AlgoVisual áp dụng mô hình phân lớp Client - Server hướng dịch vụ qua giao thức TCP Socket chuyên dụng. Thiết kế này tách bạch tầng biểu diễn trực quan ở máy khách khỏi tầng tính toán thuật toán và lưu trữ dữ liệu tại máy chủ.

![Hình 3.2: Sơ đồ các thành phần kiến trúc hệ thống](../../scripts/report/images/so_do_kien_truc_he_thong.png)

*Hình 3.2: Sơ đồ các thành phần kiến trúc hệ thống*

```mermaid
flowchart TD
    subgraph CLIENT_LAYER ["TẦNG MÁY KHÁCH (DESKTOP CLIENT - JAVA SWING)"]
        UI["Giao diện người dùng<br/>(Swing FlatLaf UI)"]
        CANVAS["Bộ hiển thị đồ họa trực quan<br/>(Visualization Canvas)"]
        STATE["Quản lý trạng thái & Bộ đệm bước<br/>(Client State & Step Buffer)"]
        CLI_NET["Tầng mạng & Giải mã gói tin<br/>(Protocol Codec & Net Client)"]
        
        UI --> STATE
        CANVAS --> STATE
        STATE --> CLI_NET
    end

    CLI_NET <== "Kênh TCP nhị phân mã hóa<br/>(AES-256-GCM / Port 8888)" ==> SRV_NET

    subgraph SERVER_LAYER ["TẦNG MÁY CHỦ (APPLICATION SERVER - JAVA CORE)"]
        SRV_NET["Bộ tiếp nhận kết nối & Phân luồng<br/>(Socket Acceptor & Packet Router)"]
        SEC_CTX["Quản lý xác thực & Khóa phiên<br/>(Security & Session Manager)"]
        ALGO_ENG["Động cơ thuật toán & Trích xuất vết<br/>(Algorithm Computation Engine)"]
        DATA_SVC["Dịch vụ nghiệp vụ dữ liệu<br/>(Dataset & Account Service)"]
        DB_POOL["Hàng đợi kết nối CSDL<br/>(HikariCP Connection Pool)"]
        
        SRV_NET --> SEC_CTX
        SRV_NET --> ALGO_ENG
        SRV_NET --> DATA_SVC
        DATA_SVC --> DB_POOL
    end

    subgraph EXTERNAL_LAYER ["TẦNG DỊCH VỤ NGOÀI & LƯU TRỮ"]
        DB[(Cơ sở dữ liệu PostgreSQL<br/>Port 5432)]
        SMTP[Máy chủ thư Gmail SMTP<br/>TLS Port 587]
    end

    DB_POOL <== "JDBC Driver (PostgreSQL)" ==> DB
    SEC_CTX -.->|"Gửi mã OTP (JavaMail API)"| SMTP
```

### 3.2.1. Cấu trúc các package phần mềm

Mã nguồn dự án được tổ chức theo cấu trúc phân hệ rõ ràng, ngăn chặn việc phụ thuộc chéo:

1. **`algovisual.shared` (Mô hình dùng chung giữa Client và Server):**
   * `protocol`: Khai báo các hằng số mã lệnh (`CommandId`), định dạng khung tin nhị phân (`PacketHeader`, `PacketFrame`), các tiện ích tuần tự hóa JSON và tính toán kiểm tra lỗi CRC32.
   * `model`: Chứa các đối tượng truyền dữ liệu (DTO) như `UserDTO`, `DatasetDTO`, `ExecutionStepTrace`, `AlgorithmMetadata`.
   * `crypto`: Cài đặt các hàm mật mã: sinh cặp khóa RSA, mã hóa/giải mã AES-GCM, hàm băm PBKDF2 và bộ sinh số ngẫu nhiên an toàn (`SecureRandom`).

2. **`algovisual.server` (Máy chủ tính toán và điều phối):**
   * `network`: Chịu trách nhiệm mở `ServerSocket`, quản lý vòng đời luồng `ClientHandler`, giám sát nhịp tim (Heartbeat/Keep-alive) để ngắt sớm các kết nối chết.
   * `engine`: Cài đặt logic của các thuật toán kinh điển (Sorting, Graph, Tree). Mỗi thuật toán độc lập, nhận dữ liệu đầu vào và phát ra sự kiện thay đổi trạng thái (`TraceEvent`).
   * `service`: Xử lý nghiệp vụ chính gồm `AuthenticationService`, `DatasetService`, `OtpEmailService`.
   * `repository`: Thực thi các truy vấn SQL trực tiếp qua JDBC tối ưu, sử dụng `PreparedStatement` và kết hợp connection pool HikariCP.

3. **`algovisual.client` (Ứng dụng máy khách):**
   * `ui.views`: Tập hợp các màn hình giao diện Swing (Đăng nhập, Đăng ký, Bảng điều khiển, Màn hình mô phỏng).
   * `ui.canvas`: Thành phần vẽ đồ họa hai chiều tùy biến (`Graphics2D`), hỗ trợ khử răng cưa và vẽ mượt các thanh dữ liệu, nút đồ thị, liên kết cạnh.
   * `controller`: Điều hướng thao tác người dùng, xử lý sự kiện bấm nút, điều tiết tốc độ phát lại mô phỏng.
   * `net`: Lớp trừu tượng hóa mạng (`NetworkClient`), lắng nghe phản hồi từ máy chủ trên một luồng riêng và đẩy dữ liệu về giao diện thông qua `SwingUtilities.invokeLater` để tránh đóng băng màn hình.

### 3.2.2. Sơ đồ lớp chính (Class Diagram)

```mermaid
classDiagram
    class NetworkClient {
        -Socket socket
        -DataInputStream dis
        -DataOutputStream dos
        -SecretKey sessionKey
        -boolean isRunning
        +connect(String host, int port)
        +sendPacket(PacketFrame frame)
        +listenLoop()
        +disconnect()
    }

    class ProtocolCodec {
        +byte[] encode(PacketFrame frame, SecretKey key)
        +PacketFrame decode(byte[] rawBytes, SecretKey key)
        +byte[] computeAAD(PacketHeader header)
    }

    class PacketFrame {
        +int length
        +short magicNumber
        +byte version
        +short commandId
        +long requestId
        +long timestamp
        +byte[] payload
        +byte[] authTag
    }

    class SessionContext {
        +String sessionId
        +long userId
        +String username
        +SecretKey sessionKey
        +long lastActiveTime
        +boolean isHeartbeatValid()
    }

    class AlgorithmEngine {
        +List~ExecutionStepTrace~ execute(int algoId, String inputJson)
        -executeQuickSort(int[] arr)
        -executeDijkstra(GraphData graph)
        -executeAVLInsert(int[] values)
    }

    class DatasetService {
        -DatabaseConnectionPool pool
        +DatasetDTO createDataset(long userId, DatasetDTO dto, String idempotencyKey)
        +List~DatasetDTO~ getPublicDatasets(int limit, int offset)
        +boolean toggleStar(long userId, long datasetId)
    }

    class UserRepository {
        -DatabaseConnectionPool pool
        +User findByUsername(String username)
        +boolean save(User user)
        +boolean verifyPassword(String rawPassword, String saltHex, String hashHex)
    }

    class DatabaseConnectionPool {
        -HikariDataSource dataSource
        +Connection getConnection()
        +shutdown()
    }

    NetworkClient ..> ProtocolCodec : "sử dụng"
    ProtocolCodec ..> PacketFrame : "chuyển đổi"
    SessionContext "1" o-- "1" PacketFrame : "xác thực"
    DatasetService --> DatabaseConnectionPool : "truy vấn"
    UserRepository --> DatabaseConnectionPool : "truy vấn"
    DatasetService ..> AlgorithmEngine : "cung cấp dữ liệu"
```

*Hình 3.3: Sơ đồ các lớp đối tượng chính*

---

## 3.3. Thiết kế giao thức

Hệ thống thiết kế một giao thức truyền tin mức ứng dụng nhị phân chạy trên nền TCP (Custom Application Protocol over TCP). Giao thức này tối ưu kích thước gói tin, chống nghẽn đường truyền và bảo mật toàn vẹn dữ liệu.

### 3.3.1. Định dạng khung tin và cơ chế xác định kết thúc

Mỗi khung tin (Packet Frame) bao gồm 3 thành phần chính: **Độ dài khung tin (Frame Length)**, **Phần đầu dữ liệu bổ sung (AAD Header)** và **Khối thân mã hóa kèm chữ ký xác thực (Encrypted Payload & Tag)**.

![Hình 3.4: Quy cách đóng khung gói tin nhị phân trên đường truyền TCP](../../scripts/report/images/khung_tin_nhi_phan_chi_tiet.png)

*Hình 3.4: Quy cách đóng khung gói tin nhị phân trên đường truyền TCP*

```mermaid
flowchart TD
    classDef r1Style fill:#FEF3C7,stroke:#D97706,stroke-width:2px,color:#92400E;
    classDef r2Style fill:#EEF2FF,stroke:#4F46E5,stroke-width:1.5px,color:#312E81;
    classDef r3Style fill:#E0E7FF,stroke:#4338CA,stroke-width:1.5px,color:#3730A3;
    classDef r4aStyle fill:#FAF5FF,stroke:#9333EA,stroke-width:2px,color:#6B21A8;
    classDef r4bStyle fill:#ECFDF5,stroke:#059669,stroke-width:2px,color:#065F46;

    subgraph PACKET_FRAME ["CẤU TRÚC KHUNG TIN NHỊ PHÂN TRÊN ĐƯỜNG TRUYỀN TCP"]
        direction TB

        ROW1["<b>4 Bytes Big-Endian Length</b><br/>(Tổng độ dài toàn bộ gói tin, không bao gồm chính 4 byte này)"]:::r1Style

        subgraph ROW2 ["CÁC TRƯỜNG TIÊU ĐỀ AAD (29 BYTES BẢN RÕ)"]
            direction LR
            F_MAGIC["<b>Magic Number (2B)</b><br/>0x41 0x56<br/>('AV')"]:::r2Style
            F_VER["<b>Version (1B)</b><br/>0x01"]:::r2Style
            F_CMD["<b>Command ID (2B)</b><br/>Mã định danh<br/>chức năng"]:::r2Style
            F_REQ["<b>Request ID (8B)</b><br/>UUID 64-bit chống<br/>lặp lại gói tin"]:::r2Style
            F_TIME["<b>Timestamp (8B)</b><br/>Epoch mili-giây"]:::r2Style

            F_MAGIC --- F_VER --- F_CMD --- F_REQ --- F_TIME
        end

        ROW3["<b>Flags (8B): Bitmask các cờ điều khiển</b><br/>(GZIP nén dữ liệu, Khung tin cuối cùng EOF, Yêu cầu ACK phản hồi)"]:::r3Style

        subgraph ROW4 ["DỮ LIỆU ĐƯỢC BẢO VỆ MẬT MÃ (AES-256-GCM)"]
            direction LR
            F_PAYLOAD["<b>Encrypted Payload (Kích thước biến thiên N Bytes)</b><br/>Nội dung JSON được mã hóa bằng thuật toán đối xứng AES-256-GCM"]:::r4aStyle
            F_TAG["<b>Auth Tag GCM (16 Bytes)</b><br/>Kiểm tra tính toàn vẹn<br/>(128-bit MAC Tag)"]:::r4bStyle

            F_PAYLOAD --- F_TAG
        end

        ROW1 --> ROW2
        ROW2 --> ROW3
        ROW3 --> ROW4
    end
```

* **Quy cách xác định ranh giới gói tin:**
  TCP truyền dữ liệu theo luồng byte liên tục (Stream-oriented), không tự phân tách ranh giới bản tin. Khi gửi liên tiếp nhiều thông điệp, Socket dễ xảy ra hiện tượng dính gói hoặc xé vụn gói tin.
  AlgoVisual xử lý vấn đề này bằng kỹ thuật **Length-Prefixed Framing**:
  * Phía nhận luôn đọc trước đúng **4 bytes đầu tiên** từ luồng Socket bằng lệnh `readFully()`. Giá trị 32-bit nguyên dương Big-Endian này thể hiện độ dài chính xác $L$ của phần thân gói tin phía sau.
  * Tiếp đó, ứng dụng cấp phát hoặc dùng lại vùng đệm đúng $L$ byte để đọc vét cho đến khi nhận đủ dữ liệu rồi mới chuyển cho bộ giải mã `ProtocolCodec`.
  * Nhờ dựa vào số đếm byte thay vì ký tự phân cách (như `\n` hay `\0`), đường truyền có thể gửi dữ liệu nhị phân tùy ý mà không sợ bị cắt nhầm gói.

### 3.3.2. Bảng danh sách lệnh của giao thức

Mã lệnh được đánh số 16-bit nguyên dương, phân nhóm rõ ràng theo từng mảng nghiệp vụ:
* `0x0001 - 0x00FF`: Nhóm bắt tay bảo mật và quản lý kết nối.
* `0x0100 - 0x01FF`: Nhóm xác thực tài khoản và quản lý phiên.
* `0x0200 - 0x02FF`: Nhóm điều khiển mô phỏng thuật toán.
* `0x0300 - 0x03FF`: Nhóm quản lý bộ dữ liệu và tương tác cộng đồng.

Bảng 3.1: Danh sách lệnh của giao thức

| Mã lệnh (Hex) | Tên lệnh | Bên gửi | Dữ liệu gửi kèm | Phản hồi từ bên nhận |
| :--- | :--- | :--- | :--- | :--- |
| `0x0001` | `HANDSHAKE_REQ` | Client | Khóa tạm công khai, cờ hỗ trợ phiên bản giao thức | `HANDSHAKE_RESP` (Khóa công khai RSA-3072 của Server) |
| `0x0002` | `HANDSHAKE_KEY` | Client | Khóa phiên AES-256 mã hóa bằng RSA-OAEP | `HANDSHAKE_OK` hoặc `HANDSHAKE_FAIL` |
| `0x000F` | `HEARTBEAT_PING` | Client | Chuỗi thời gian máy khách | `HEARTBEAT_PONG` (Thời gian phản hồi) |
| `0x0101` | `REGISTER_REQ` | Client | Email, tên đăng nhập, mật khẩu thô | `REGISTER_OTP_SENT` hoặc `REGISTER_FAIL` kèm mã lỗi |
| `0x0102` | `REGISTER_VERIFY` | Client | Email, mã OTP 6 chữ số | `REGISTER_SUCCESS` hoặc `REGISTER_OTP_INVALID` |
| `0x0105` | `LOGIN_REQ` | Client | Tên đăng nhập, mật khẩu, vân tay thiết bị | `LOGIN_OK` (kèm `session_token`) hoặc `LOGIN_FAIL` |
| `0x0106` | `LOGOUT_REQ` | Client | Mã phiên `session_token` | `LOGOUT_SUCCESS` (Hủy phiên lập tức) |
| `0x0201` | `ALGO_LIST_REQ` | Client | Mã danh mục hoặc cờ lọc | `ALGO_LIST_RESP` (Mảng JSON thông tin thuật toán) |
| `0x0202` | `ALGO_RUN_REQ` | Client | `algoId`, mảng dữ liệu đầu vào, tham số cấu hình | `ALGO_INIT_OK` hoặc `ALGO_RUN_REJECTED` |
| `0x0203` | `ALGO_STEP_DATA` | Server | Số thứ tự bước, mảng trạng thái, biến con trỏ | Client nhận và xác nhận khi cần đồng bộ |
| `0x0204` | `ALGO_CONTROL` | Client | Lệnh: `PAUSE`, `RESUME`, `STEP_NEXT`, `CANCEL` | `ALGO_CONTROL_ACK` |
| `0x0205` | `ALGO_COMPLETED` | Server | Tổng số bước, thời gian tính toán, chỉ số tài nguyên | Client đóng trạng thái chạy, cho phép xuất file vết |
| `0x0301` | `DATASET_LIST_REQ` | Client | Bộ lọc: `type`, `page`, `limit` | `DATASET_LIST_RESP` (Danh sách các bộ dữ liệu) |
| `0x0302` | `DATASET_CREATE` | Client | Tiêu đề, dữ liệu JSON, trạng thái công khai, `idempotencyKey` | `DATASET_CREATE_OK` (kèm ID) hoặc `DATASET_CREATE_FAIL` |
| `0x0305` | `DATASET_STAR` | Client | `datasetId`, hành động (`STAR` hoặc `UNSTAR`) | `DATASET_STAR_ACK` (Số lượng sao cập nhật mới nhất) |

### 3.3.3. Các sơ đồ tuần tự (Sequence Diagrams)

#### Sơ đồ 1: Đăng nhập kèm trao khóa lai an toàn

```mermaid
sequenceDiagram
    autonumber
    participant C as Máy khách (Client)
    participant S as Máy chủ (Server)
    participant DB as Cơ sở dữ liệu (PostgreSQL)

    Note over C,S: Giai đoạn 1: Bắt tay thiết lập kênh truyền mã hóa
    C->>S: Gửi kết nối TCP (SYN)
    S-->>C: Chấp nhận kết nối (SYN-ACK)
    C->>S: HANDSHAKE_REQ (Yêu cầu nhận khóa công khai)
    S-->>C: HANDSHAKE_RESP (Server RSA-3072 Public Key)
    Note over C: Client kiểm tra tính hợp lệ của Khóa công khai<br/>(So khớp mã vân tay ghim cứng - Key Pinning)
    Note over C: Sinh ngẫu nhiên Session Key AES-256 (32 bytes)<br/>Mã hóa khóa phiên bằng RSA-OAEP
    C->>S: HANDSHAKE_KEY (Khóa phiên mã hóa)
    Note over S: Giải mã bằng RSA-3072 Private Key<br/>Khởi tạo phiên mã hóa đối xứng AES-GCM
    S-->>C: HANDSHAKE_OK (Kênh truyền bảo mật sẵn sàng)

    Note over C,S: Giai đoạn 2: Đăng nhập người dùng qua kênh bảo mật
    C->>S: LOGIN_REQ (Mã hóa AES-GCM: username, password)
    Note over S: Giải mã gói tin, kiểm tra tính toàn vẹn (GCM Tag)
    S->>DB: SELECT id, password_hash, salt, status FROM users WHERE username = ?
    DB-->>S: Trả về thông tin tài khoản
    Note over S: Thực hiện PBKDF2 (password, salt, 600000 vòng)<br/>So sánh kết quả bằng hàm so sánh thời gian hằng số
    alt Mật khẩu chính xác
        Note over S: Cấp phát Session Token (UUID v4)<br/>Tạo bản ghi phiên trong bộ nhớ Server
        S->>DB: INSERT INTO account_usages (user_id, action, timestamp)
        S-->>C: LOGIN_OK (Mã hóa: session_token, thông tin user)
        Note over C: Lưu phiên làm việc, chuyển sang màn hình chính
    else Sai mật khẩu hoặc tài khoản bị khóa
        S-->>C: LOGIN_FAIL (Mã lỗi xác thực)
        Note over C: Hiển thị cảnh báo lỗi lên giao diện
    end
```

*Hình 3.5: Sơ đồ tuần tự đăng nhập kèm trao khóa lai*

#### Sơ đồ 2: Mô phỏng thuật toán và truyền phát vết dữ liệu từng bước

```mermaid
sequenceDiagram
    autonumber
    participant C as Máy khách (Client)
    participant S as Bộ phân phối mạng (Server Dispatcher)
    participant E as Động cơ thuật toán (Algorithm Engine)

    C->>S: ALGO_RUN_REQ (algoId: Quicksort, array: [38, 27, 43, 3, 9, 82, 10])
    Note over S: Kiểm tra tính hợp lệ của mảng dữ liệu<br/>Khởi tạo luồng tính toán Worker riêng biệt
    S->>E: Kích hoạt thuật toán với dữ liệu đầu vào
    S-->>C: ALGO_INIT_OK (Chuẩn bị nhận luồng dữ liệu)
    
    loop Tính toán và phát vết thực thi theo thời gian thực
        E->>E: Thực hiện phép toán logic (So sánh, Hoán vị)
        E->>S: Đẩy bước vết ExecutionStepTrace vào hàng đợi
        S-->>C: ALGO_STEP_DATA (Step 1: Compare index 0 & 1, highlight yellow)
        Note over C: VisualizationCanvas dựng hình bước 1
        S-->>C: ALGO_STEP_DATA (Step 2: Swap index 0 & 3, animate position)
        Note over C: VisualizationCanvas diễn hoạt hoán vị
    end

    opt Người dùng ấn nút Tạm dừng (Pause) trên giao diện
        C->>S: ALGO_CONTROL (Action: PAUSE)
        Note over S: Luồng động cơ tạm hoãn gửi bước tiếp theo
        S-->>C: ALGO_CONTROL_ACK (Đã tạm dừng)
        C->>S: ALGO_CONTROL (Action: RESUME)
        Note over S: Động cơ tiếp tục phát luồng bước
    end

    E->>S: Thuật toán hoàn tất
    S-->>C: ALGO_COMPLETED (Total steps: 48, Execution time: 12ms)
    Note over C: Cập nhật giao diện hoàn tất, mở khóa nút xuất JSON
```

*Hình 3.6: Sơ đồ tuần tự mô phỏng thuật toán trực quan*

#### Sơ đồ 3: Quản lý tạo bộ dữ liệu có chống trùng lặp (Idempotency)

```mermaid
sequenceDiagram
    autonumber
    participant C as Máy khách (Client)
    participant S as Máy chủ (Server)
    participant DB as Cơ sở dữ liệu (PostgreSQL)

    Note over C: Người dùng nhập dữ liệu mẫu và nhấn "Lưu Dataset"<br/>Client tự động sinh khóa duy nhất idempotencyKey (UUID)
    C->>S: DATASET_CREATE (idempotencyKey: "k9a2-11ef", name, payload, isPublic)
    
    Note over S: Bắt đầu giao dịch cơ sở dữ liệu (DB Transaction)
    S->>DB: SELECT response_payload FROM idempotency_records WHERE key = 'k9a2-11ef'
    alt Khóa idempotency đã tồn tại trong hệ thống (Gửi lặp do chập chờn mạng)
        DB-->>S: Trả về kết quả giao dịch đã lưu trước đó
        Note over S: Không thực hiện lại thao tác chèn bản ghi
        S-->>C: DATASET_CREATE_OK (Trả lại kết quả cũ đã xử lý thành công)
    else Khóa mới hợp lệ (Lần gửi đầu tiên)
        S->>DB: INSERT INTO datasets (user_id, name, content, is_public, version) VALUES (...)
        S->>DB: INSERT INTO idempotency_records (key, user_id, action, status, response_payload) VALUES (...)
        S->>DB: COMMIT TRANSACTION
        S-->>C: DATASET_CREATE_OK (datasetId: 1042, version: 1)
        Note over C: Cập nhật danh sách bộ dữ liệu hiển thị trên bảng điều khiển
    end
```

*Hình 3.7: Sơ đồ tuần tự lưu bộ dữ liệu với cơ chế chống trùng*

#### Sơ đồ 4: Xác thực đăng ký tài khoản qua OTP Email

```mermaid
sequenceDiagram
    autonumber
    participant C as Máy khách (Client)
    participant S as Máy chủ (Server)
    participant M as Máy chủ thư Gmail SMTP
    participant DB as Cơ sở dữ liệu (PostgreSQL)

    C->>S: REGISTER_REQ (email: "sv@hcmue.edu.vn", username: "nguyenvana", pass)
    S->>DB: Kiểm tra trùng lặp email và username trong bảng users
    DB-->>S: Kết quả hợp lệ (Chưa tồn tại)
    Note over S: Sinh mã OTP ngẫu nhiên 6 chữ số (ví dụ: 849201)<br/>Lưu thông tin đăng ký vào bảng đệm kèm hạn dùng 5 phút
    S->>M: Kết nối TLS Port 587, gửi email xác thực chứa mã OTP
    M-->>S: Gửi thư thành công (250 OK)
    S-->>C: REGISTER_OTP_SENT (Thời gian hiệu lực: 300 giây)
    
    Note over C: Hiển thị hộp thoại đếm ngược và cho phép nhập mã OTP
    C->>S: REGISTER_VERIFY (email: "sv@hcmue.edu.vn", otpCode: "849201")
    Note over S: Kiểm tra thời hạn và so khớp mã OTP trong bảng đệm
    alt Mã OTP chính xác và còn trong hạn 5 phút
        Note over S: Sinh muối ngẫu nhiên 16 bytes<br/>Băm mật khẩu: PBKDF2-HMAC-SHA512 (600.000 vòng)
        S->>DB: INSERT INTO users (username, email, password_hash, salt, status)
        S->>DB: Xóa mã OTP đã sử dụng khỏi bảng đệm
        S-->>C: REGISTER_SUCCESS (Đăng ký tài khoản thành công)
        Note over C: Đóng hộp thoại xác thực, mở màn hình đăng nhập
    else Mã OTP sai hoặc đã quá hạn thời gian
        S-->>C: REGISTER_OTP_INVALID (Mã xác thực không hợp lệ hoặc đã hết hạn)
        Note over C: Báo lỗi đỏ, hiển thị nút "Gửi lại mã mới"
    end
```

*Hình 3.8: Sơ đồ tuần tự xác thực đăng ký qua email OTP*

---

## 3.4. Thiết kế xử lý đồng thời

Để đáp ứng hàng trăm máy khách kết nối và yêu cầu mô phỏng thuật toán cùng lúc mà không gây nghẽn kết nối, máy chủ AlgoVisual được thiết kế theo mô hình xử lý đa luồng kết hợp hàng đợi bất đồng bộ.

### 3.4.1. Phân loại luồng trên máy chủ

Bảng 3.2: Danh mục các luồng máy chủ và nhiệm vụ

| Tên nhóm luồng | Số lượng | Vòng đời | Nhiệm vụ chính |
| :--- | :--- | :--- | :--- |
| `AcceptorThread` | 1 | Chạy suốt quá trình sống của Server | Lắng nghe cổng TCP `8888`, chấp nhận kết nối Socket từ Client và chuyển giao ngay cho nhóm Worker xử lý. |
| `ClientHandlerThreadPool` | Cố định (32 đến 64 luồng) | Tái sử dụng liên tục (Thread Pool) | Đọc khung tin, giải mã dữ liệu AES-GCM, định tuyến lệnh và gửi gói tin phản hồi về Socket của máy khách. |
| `AlgorithmExecutorService` | Động (Tối đa 128 luồng ảo) | Khởi tạo theo tác vụ, hủy khi xong | Chạy mã thuật toán độc lập, tính toán trạng thái vết và đẩy dữ liệu vào hàng đợi xuất mà không chặn luồng mạng. |
| `ScheduledMaintenance` | 1 | Chạy định kỳ mỗi 60 giây | Quét dọn các phiên kết nối mất tín hiệu nhịp tim, thu hồi bộ nhớ đệm và xóa các bản ghi OTP hết hạn. |

### 3.4.2. Dữ liệu dùng chung và cơ chế đồng bộ

1. **Bộ đệm phiên làm việc toàn cục (`SessionRegistry`):**
   * *Bản chất:* Lưu trữ thông tin trạng thái của toàn bộ người dùng đang trực tuyến, đối chiếu `sessionId` sang `SessionContext`.
   * *Cơ chế:* Sử dụng `ConcurrentHashMap<String, SessionContext>`. Cấu trúc này chia nhỏ bảng băm thành nhiều phân đoạn (Lock Striping), cho phép hàng trăm luồng đọc cùng lúc mà không cần khóa chặn toàn bảng, chỉ khóa cục bộ khi có thao tác đăng nhập hoặc đăng xuất.

2. **Hàng đợi kết nối cơ sở dữ liệu (`HikariCP Connection Pool`):**
   * *Bản chất:* Quản lý tập trung 20 kết nối vật lý mở sẵn tới PostgreSQL.
   * *Cơ chế:* Luồng nghiệp vụ gọi `dataSource.getConnection()` để mượn kết nối từ hàng đợi không khóa `ConcurrentBag`. Sau khi hoàn thành câu lệnh SQL trong khối `try-with-resources`, kết nối được trả lại hàng đợi ngay lập tức, ngăn ngừa hiện tượng cạn kiệt kết nối (Connection Leak).

### 3.4.3. Các tình huống tranh chấp và giải pháp xử lý

Trong môi trường mạng, máy chủ thường đối mặt 5 tình huống tranh chấp dữ liệu sau:

1. **Tranh chấp cập nhật đồng thời cùng một bộ dữ liệu (Concurrent Modification):**
   * *Kịch bản:* Hai phiên làm việc cùng sửa đổi một bộ dữ liệu chia sẻ chung tại cùng một thời điểm.
   * *Giải pháp:* Áp dụng cơ chế **Khóa lạc quan (Optimistic Locking)** với cột `version` kiểu số nguyên trong bảng `datasets`. Khi cập nhật, câu lệnh SQL kiểm tra:
     $$\text{UPDATE datasets SET content = ?, version = version + 1 WHERE id = ? AND version = ?}$$
     Nếu luồng thứ hai cập nhật sau, số dòng bị ảnh hưởng bằng 0. Server lập tức nhận biết xung đột và gửi mã lỗi `CONCURRENT_CONFLICT`, yêu cầu Client tải lại bản ghi mới nhất trước khi chỉnh sửa tiếp.

2. **Tranh chấp đăng ký cùng email hoặc gửi lặp nhiều yêu cầu (Double Submit):**
   * *Kịch bản:* Người dùng ấn nút đăng ký liên tục nhiều lần do mạng lag khiến nhiều luồng Server tiếp nhận cùng lúc.
   * *Giải pháp:* Kết hợp ràng buộc duy nhất cấp cơ sở dữ liệu (`UNIQUE INDEX` trên cột `username` và `email`) với bảng kiểm soát chống lặp `idempotency_records`. Khi có hai luồng cùng cố chèn dữ liệu, cơ chế khóa mức hàng của PostgreSQL sẽ chỉ cho phép một giao dịch thành công; giao dịch thứ hai bắt lỗi vi phạm khóa chính và bị từ chối an toàn.

3. **Tranh chấp bấm đánh giá / yêu thích bộ dữ liệu (Star/Unstar Race Condition):**
   * *Kịch bản:* Người dùng ấn nút thích liên tục với tốc độ cao.
   * *Giải pháp:* Sử dụng khóa chính phức hợp gồm hai cột `(user_id, dataset_id)` trên bảng `dataset_stars`. Mọi thao tác ghi đều sử dụng cú pháp:
     $$\text{INSERT INTO dataset_stars ... ON CONFLICT (user_id, dataset_id) DO NOTHING}$$
     Thao tác này đảm bảo tính lũy kế (Idempotent), giữ số đếm sao chuẩn xác mà không cần khóa chặn toàn bảng.

4. **Quá tải hàng đợi gửi dữ liệu vết thuật toán (Backpressure Overload):**
   * *Kịch bản:* Động cơ thuật toán tính toán quá nhanh (sinh ra hàng nghìn bước mỗi giây), trong khi đường truyền mạng của Client chậm, khiến bộ đệm của Server đầy nhanh chóng dẫn đến tràn bộ nhớ (OutOfMemoryError).
   * *Giải pháp:* Bộ đệm truyền vết sử dụng cấu trúc `ArrayBlockingQueue<ExecutionStepTrace>` với sức chứa giới hạn tối đa 500 phần tử. Khi hàng đệm chạm ngưỡng đầy, luồng tính toán thuật toán sẽ tự động bị treo nhẹ (`queue.put()` bị chặn) cho đến khi luồng mạng gửi bớt dữ liệu ra Socket. Cơ chế điều tiết này giúp giữ mức tiêu thụ RAM luôn ổn định.

5. **Hủy phiên chạy mô phỏng khi thuật toán đang tính toán dở dang:**
   * *Kịch bản:* Người dùng đột ngột ấn nút "Hủy (Cancel)" hoặc đóng cửa sổ ứng dụng khi Server đang chạy thuật toán đồ thị nặng.
   * *Giải pháp:* Mỗi phiên chạy được gán một biến cờ nguyên tử `AtomicBoolean isCancelled` và một chuỗi nhận diện ngẫu nhiên `GenerationToken`. Ở mỗi bước lặp trong mã thuật toán, hệ thống kiểm tra nhanh cờ `isCancelled.get()`. Nếu cờ bật `true`, thuật toán ném ngoại lệ dừng sớm, giải phóng biến trạng thái và giải phóng luồng ngay lập tức.

---

## 3.5. Thiết kế bảo mật

Kiến trúc bảo mật của AlgoVisual áp dụng nguyên tắc phòng thủ nhiều lớp, bảo vệ dữ liệu trên đường truyền mạng (In-transit) lẫn khi lưu trong cơ sở dữ liệu (At-rest).

### 3.5.1. Trình tự trao khóa và phiên mã hóa

1. **Xác thực định danh máy chủ (Public Key Pinning):**
   * Máy khách lưu sẵn mã vân tay SHA-256 của khóa công khai Server. Trong bước bắt tay ban đầu, nếu khóa công khai trả về từ Server không khớp với mã vân tay ghim cứng, Client lập tức hủy kết nối. Thao tác này loại trừ nguy cơ bị tấn công đứng giữa (Man-In-The-Middle - MITM).

2. **Thỏa thuận khóa phiên đối xứng:**
   * Sau khi xác minh máy chủ, Client dùng hàm sinh số ngẫu nhiên an toàn (`SecureRandom`) để sinh khóa phiên AES 256-bit (Session Key).
   * Khóa phiên được đóng gói và mã hóa bằng thuật toán bất đối xứng RSA với chuẩn đệm **RSA/ECB/OAEPWithSHA-256AndMGF1Padding** nhằm ngăn chặn các đòn tấn công vét đệm (Padding Oracle Attack).

3. **Mã hóa dữ liệu liên tục bằng AES-256-GCM:**
   * Mọi gói tin nghiệp vụ sau bước trao khóa đều được mã hóa bằng thuật toán đối xứng **AES-256-GCM** (Galois/Counter Mode).
   * Đối với mỗi gói tin, Client và Server tạo ra một giá trị khởi tạo (IV/Nonce) 12 bytes không bao giờ lặp lại.
   * GCM đồng thời sinh ra một thẻ xác thực 128-bit (Auth Tag). Bất kỳ sự sửa đổi dù chỉ 1 bit trên đường truyền mạng đều khiến quá trình giải mã thất bại ngay lập tức, chặn đứng nguy cơ giả mạo dữ liệu.

### 3.5.2. Phân loại dữ liệu mã hóa

Bảng 3.3: Phân loại mức độ nhạy cảm và cơ chế bảo vệ dữ liệu

| Phân loại dữ liệu | Các trường thông tin tiêu biểu | Phương thức bảo vệ trên mạng | Phương thức lưu trữ CSDL |
| :--- | :--- | :--- | :--- |
| **Thông tin xác thực nhạy cảm cao** | Mật khẩu tài khoản, Khóa phiên, Mã xác thực OTP | Mã hóa AES-256-GCM toàn phần | Băm PBKDF2 (600.000 vòng) kèm Salt ngẫu nhiên; không bao giờ lưu mật khẩu thô |
| **Dữ liệu phiên làm việc** | `session_token`, Mã định danh người dùng (`user_id`) | Nằm trong Payload mã hóa GCM, gắn kèm mỗi Header | Lưu trong bảng đệm bộ nhớ đệm (RAM) có hạn dùng; tự hủy khi đăng xuất |
| **Dữ liệu nghiệp vụ người dùng** | Bộ dữ liệu JSON, Thuật toán tùy biến, Tên dataset | Mã hóa đường truyền AES-256-GCM | Lưu trữ dạng văn bản có cấu trúc JSONB trong PostgreSQL |
| **Vết thực thi thuật toán** | Mảng số nguyên, Chỉ số con trỏ, Màu sắc đồ thị | Mã hóa AES-256-GCM; nén dữ liệu Deflate nếu kích thước $>1\text{ KB}$ | Không lưu vĩnh viễn trong CSDL; truyền trực tiếp từ RAM máy chủ về máy khách |

### 3.5.3. Cơ chế lưu trữ mật khẩu an toàn

Hệ thống không lưu mật khẩu thô và loại bỏ hoàn toàn các hàm băm cũ (MD5, SHA-1). Thay vào đó, AlgoVisual áp dụng quy trình bảo mật chuẩn của Viện Tiêu chuẩn và Công nghệ Quốc gia Hoa Kỳ (NIST):

1. **Sinh muối ngẫu nhiên (Salt):** Mỗi tài khoản khi đăng ký được cấp một chuỗi Salt ngẫu nhiên 16 bytes bằng `SecureRandom`. Salt đảm bảo hai người dùng có cùng mật khẩu vẫn mang chuỗi băm khác nhau trong CSDL, vô hiệu hóa kiểu tấn công tra bảng băm sẵn (Rainbow Table).
2. **Kéo dãn khóa bằng PBKDF2:** Áp dụng thuật toán `PBKDF2WithHmacSHA512` với tham số cấu hình:
   * **Số vòng lặp (Iteration count):** $600.000$ vòng. Số vòng lặp lớn này làm chậm tốc độ tính toán của phần cứng tấn công (như GPU/ASIC), khiến việc vét cạn mật khẩu (Brute-force) trở nên bất khả thi về mặt chi phí và thời gian.
   * **Độ dài khóa sinh ra:** $256$ bits (32 bytes).
3. **So sánh thời gian hằng số (Constant-time Comparison):** Quá trình kiểm tra mật khẩu sử dụng phương thức `MessageDigest.isEqual()`. Hàm này duyệt qua từng byte với thời gian như nhau bất kể dữ liệu giống hay khác nhau ở vị trí nào, ngăn chặn hình thức tấn công đo thời gian xử lý (Timing Attack).

---

## 3.6. Thiết kế cơ sở dữ liệu

Cơ sở dữ liệu sử dụng hệ quản trị PostgreSQL 15, tối ưu hóa chuẩn hóa dữ liệu bậc 3 (3NF) kết hợp trường dữ liệu JSONB linh hoạt để chứa nội dung mảng và đồ thị.

### 3.6.1. Sơ đồ quan hệ thực thể (ERD)

```mermaid
erDiagram
    USERS ||--o{ DATASETS : "so_huu"
    USERS ||--o{ DATASET_STARS : "danh_gia"
    DATASETS ||--o{ DATASET_STARS : "duoc_danh_gia"
    USERS ||--o{ IDEMPOTENCY_RECORDS : "thuc_hien"
    DATASETS ||--o{ DATASET_LOAD_EVENTS : "ghi_nhan_luot_dung"
    USERS ||--o{ ACCOUNT_USAGES : "ghi_nhat_ky"

    USERS {
        bigint id PK
        varchar username UK
        varchar email UK
        varchar password_hash
        varchar password_salt
        varchar full_name
        varchar status
        timestamp created_at
        timestamp updated_at
    }

    DATASETS {
        bigint id PK
        bigint user_id FK
        varchar title
        text description
        varchar data_type
        jsonb data_payload
        boolean is_public
        integer star_count
        integer version
        timestamp created_at
        timestamp updated_at
    }

    DATASET_STARS {
        bigint user_id PK,FK
        bigint dataset_id PK,FK
        timestamp created_at
    }

    IDEMPOTENCY_RECORDS {
        varchar idempotency_key PK
        bigint user_id FK
        varchar action_name
        varchar status
        jsonb response_payload
        timestamp created_at
        timestamp expires_at
    }

    DATASET_LOAD_EVENTS {
        bigint id PK
        bigint dataset_id FK
        bigint user_id FK
        varchar algo_used
        timestamp loaded_at
    }

    ACCOUNT_USAGES {
        bigint id PK
        bigint user_id FK
        varchar action_type
        varchar ip_address
        timestamp performed_at
    }
```

*Hình 3.9: Sơ đồ quan hệ thực thể cơ sở dữ liệu (ERD)*

### 3.6.2. Đặc tả chi tiết các bảng dữ liệu

#### Bảng 1: `users` (Lưu trữ tài khoản người dùng)
Bảng 3.4: Cấu trúc bảng `users`

| Tên cột | Kiểu dữ liệu | Ràng buộc | Ý nghĩa / Ghi chú |
| :--- | :--- | :--- | :--- |
| `id` | `BIGSERIAL` | `PRIMARY KEY` | Khóa chính tự tăng, định danh duy nhất người dùng. |
| `username` | `VARCHAR(50)` | `NOT NULL, UNIQUE` | Tên tài khoản dùng để đăng nhập hệ thống. |
| `email` | `VARCHAR(255)` | `NOT NULL, UNIQUE` | Địa chỉ email để nhận mã xác thực OTP. |
| `password_hash` | `VARCHAR(128)` | `NOT NULL` | Chuỗi mã băm mật khẩu sinh ra từ PBKDF2 (chuỗi Hex). |
| `password_salt` | `VARCHAR(64)` | `NOT NULL` | Chuỗi muối ngẫu nhiên 16 bytes (chuỗi Hex). |
| `full_name` | `VARCHAR(100)` | `NOT NULL` | Họ và tên đầy đủ của người sử dụng. |
| `status` | `VARCHAR(20)` | `NOT NULL DEFAULT 'ACTIVE'` | Trạng thái: `ACTIVE`, `PENDING_OTP`, `LOCKED`. |
| `created_at` | `TIMESTAMP` | `NOT NULL DEFAULT NOW()` | Thời điểm tạo tài khoản. |
| `updated_at` | `TIMESTAMP` | `NOT NULL DEFAULT NOW()` | Thời điểm cập nhật hồ sơ gần nhất. |

#### Bảng 2: `datasets` (Lưu trữ các tập dữ liệu thực nghiệm thuật toán)
Bảng 3.5: Cấu trúc bảng `datasets`

| Tên cột | Kiểu dữ liệu | Ràng buộc | Ý nghĩa / Ghi chú |
| :--- | :--- | :--- | :--- |
| `id` | `BIGSERIAL` | `PRIMARY KEY` | Khóa chính định danh bộ dữ liệu. |
| `user_id` | `BIGINT` | `NOT NULL, FK -> users(id)` | Khóa ngoại xác định người tạo và sở hữu bộ dữ liệu. |
| `title` | `VARCHAR(150)` | `NOT NULL` | Tên tiêu đề ngắn gọn của bộ dữ liệu kiểm thử. |
| `description` | `TEXT` | `NULL` | Mô tả chi tiết ý đồ thiết kế dữ liệu (ví dụ: mảng nghịch đảo). |
| `data_type` | `VARCHAR(30)` | `NOT NULL` | Loại cấu trúc: `ARRAY_1D`, `GRAPH_WEIGHTED`, `TREE_BINARY`. |
| `data_payload` | `JSONB` | `NOT NULL` | Nội dung mảng/đồ thị được lưu dạng cấu trúc JSON linh hoạt. |
| `is_public` | `BOOLEAN` | `NOT NULL DEFAULT FALSE` | Cờ công khai: `true` (chia sẻ cộng đồng), `false` (cá nhân). |
| `star_count` | `INTEGER` | `NOT NULL DEFAULT 0` | Số lượng người dùng đã thả sao yêu thích (được đồng bộ). |
| `version` | `INTEGER` | `NOT NULL DEFAULT 1` | Số phiên bản phục vụ cơ chế khóa lạc quan (Optimistic Lock). |
| `created_at` | `TIMESTAMP` | `NOT NULL DEFAULT NOW()` | Thời gian khởi tạo dữ liệu. |
| `updated_at` | `TIMESTAMP` | `NOT NULL DEFAULT NOW()` | Thời gian sửa đổi dữ liệu gần nhất. |

#### Bảng 3: `dataset_stars` (Ghi nhận đánh giá yêu thích của người dùng)
Bảng 3.6: Cấu trúc bảng `dataset_stars`

| Tên cột | Kiểu dữ liệu | Ràng buộc | Ý nghĩa / Ghi chú |
| :--- | :--- | :--- | :--- |
| `user_id` | `BIGINT` | `PK, FK -> users(id) ON DELETE CASCADE` | Người thực hiện hành động yêu thích. |
| `dataset_id` | `BIGINT` | `PK, FK -> datasets(id) ON DELETE CASCADE` | Bộ dữ liệu được đánh giá. |
| `created_at` | `TIMESTAMP` | `NOT NULL DEFAULT NOW()` | Thời điểm đánh giá sao. |

#### Bảng 4: `idempotency_records` (Kiểm soát trùng lặp giao dịch mạng)
Bảng 3.7: Cấu trúc bảng `idempotency_records`

| Tên cột | Kiểu dữ liệu | Ràng buộc | Ý nghĩa / Ghi chú |
| :--- | :--- | :--- | :--- |
| `idempotency_key` | `VARCHAR(64)` | `PRIMARY KEY` | Khóa duy nhất do Client tạo cho mỗi giao dịch mạng. |
| `user_id` | `BIGINT` | `NOT NULL, FK -> users(id)` | Người thực hiện thao tác gửi dữ liệu. |
| `action_name` | `VARCHAR(50)` | `NOT NULL` | Tên tác vụ (ví dụ: `CREATE_DATASET`, `RUN_SIMULATION`). |
| `status` | `VARCHAR(20)` | `NOT NULL` | Trạng thái: `PROCESSING`, `COMPLETED`, `FAILED`. |
| `response_payload` | `JSONB` | `NULL` | Bản sao kết quả phản hồi để trả lại ngay nếu phát hiện gửi lặp. |
| `created_at` | `TIMESTAMP` | `NOT NULL DEFAULT NOW()` | Thời điểm ghi nhận giao dịch. |
| `expires_at` | `TIMESTAMP` | `NOT NULL` | Thời hạn hết giá trị kiểm tra (mặc định sau 24 giờ). |

#### Bảng 5: `dataset_load_events` (Nhật ký thực thi thuật toán với dữ liệu)
Bảng 3.8: Cấu trúc bảng `dataset_load_events`

| Tên cột | Kiểu dữ liệu | Ràng buộc | Ý nghĩa / Ghi chú |
| :--- | :--- | :--- | :--- |
| `id` | `BIGSERIAL` | `PRIMARY KEY` | Mã định danh bản ghi nhật ký. |
| `dataset_id` | `BIGINT` | `NOT NULL, FK -> datasets(id)` | Bộ dữ liệu đã được nạp vào mô phỏng. |
| `user_id` | `BIGINT` | `NULL, FK -> users(id)` | Người chạy (có thể mang giá trị NULL nếu là khách vãng lai). |
| `algo_used` | `VARCHAR(50)` | `NOT NULL` | Mã thuật toán đã chạy (ví dụ: `QUICKSORT`, `DIJKSTRA`). |
| `loaded_at` | `TIMESTAMP` | `NOT NULL DEFAULT NOW()` | Thời điểm nạp dữ liệu chạy mô phỏng. |

#### Bảng 6: `account_usages` (Nhật ký hoạt động tài khoản và giám sát bảo mật)
Bảng 3.9: Cấu trúc bảng `account_usages`

| Tên cột | Kiểu dữ liệu | Ràng buộc | Ý nghĩa / Ghi chú |
| :--- | :--- | :--- | :--- |
| `id` | `BIGSERIAL` | `PRIMARY KEY` | Khóa chính tự tăng của bảng nhật ký. |
| `user_id` | `BIGINT` | `NOT NULL, FK -> users(id)` | Người dùng kích hoạt hành động. |
| `action_type` | `VARCHAR(50)` | `NOT NULL` | Thao tác: `LOGIN_SUCCESS`, `LOGOUT`, `EXPORT_TRACE`. |
| `ip_address` | `VARCHAR(45)` | `NOT NULL` | Địa chỉ IP của máy khách kết nối (IPv4 hoặc IPv6). |
| `performed_at` | `TIMESTAMP` | `NOT NULL DEFAULT NOW()` | Thời điểm phát sinh hành vi. |

---

## 3.7. Thiết kế giao diện

Giao diện máy khách xây dựng trên nền tảng Java Swing kết hợp thư viện giao diện phẳng **FlatLaf**, hỗ trợ chuyển đổi linh hoạt giữa hai chế độ hiển thị Sáng (Light Mode) và Tối (Dark Mode).

### 3.7.1. Sơ đồ luồng chuyển màn hình

```mermaid
flowchart TD
    START((Khởi động ứng dụng)) --> SCR_LOGIN[Màn hình Đăng nhập]
    
    SCR_LOGIN -->|Chọn Đăng ký tài khoản| SCR_REG[Màn hình Đăng ký]
    SCR_REG -->|Gửi biểu mẫu thành công| SCR_OTP[Hộp thoại Xác thực OTP Email]
    SCR_OTP -->|Xác thực mã OTP hợp lệ| SCR_LOGIN
    SCR_OTP -->|Hủy bỏ / Quay lại| SCR_REG
    
    SCR_LOGIN -->|Chọn 'Chạy thử vãng lai'| SCR_SIM[Không gian Mô phỏng Thuật toán]
    SCR_LOGIN -->|Đăng nhập thành công| SCR_DASH[Bảng điều khiển Trung tâm Dashboard]
    
    SCR_DASH -->|Chọn thuật toán cần học| SCR_SIM
    SCR_DASH -->|Mở mục Dữ liệu cá nhân| SCR_DATA[Màn hình Quản lý Bộ dữ liệu]
    SCR_DASH -->|Cài đặt tài khoản| SCR_PROF[Màn hình Hồ sơ & Thống kê]
    
    SCR_DATA -->|Chọn nạp bộ dữ liệu vào giải thuật| SCR_SIM
    SCR_SIM -->|Xuất kết quả vết thực thi| POP_EXP[Hộp thoại Xuất file JSON]
    SCR_SIM -->|Quay về trang chủ| SCR_DASH
    
    SCR_DASH -->|Đăng xuất an toàn| SCR_LOGIN
```

*Hình 3.10: Sơ đồ luồng điều hướng giữa các màn hình*

### 3.7.2. Đặc tả các màn hình chính

#### 1. Màn hình Đăng nhập và Đăng ký (Authentication View)
* **Bố cục:** Thiết kế theo dạng thẻ (CardLayout) chia hai nửa cân đối. Bên trái là hình minh họa trực quan thuật toán đồ họa động; bên phải chứa biểu mẫu nhập liệu.
* **Các thành phần điều khiển:**
  * Trường văn bản nhập `Username` và `Password` (có biểu tượng mắt ẩn/hiện mật khẩu).
  * Nút "Đăng nhập", nút chuyển tab "Đăng ký mới" và liên kết "Chạy thử không cần tài khoản (Guest Mode)".
  * Bảng cảnh báo trạng thái mạng: Hiển thị chấm tròn xanh/đỏ báo hiệu trạng thái kết nối tới Server.
* **Cơ chế phản hồi:** Khi người dùng nhập sai dữ liệu, khung viền trường nhập liệu chuyển sang màu đỏ kèm thông điệp giải thích ngắn gọn, không dùng hộp thoại popup gây phiền toái.

#### 2. Bảng điều khiển trung tâm (Dashboard Overview)
* **Bố cục:** Sử dụng mô hình Sidebar cố định bên trái (điều hướng nhanh) và khu vực nội dung chính chiếm toàn bộ không gian bên phải.
* **Các thành phần chính:**
  * Khối tóm tắt: Hiển thị tổng số thuật toán có sẵn, số bộ dữ liệu cá nhân đã lưu và tổng số lượt mô phỏng đã hoàn thành.
  * Danh mục thuật toán phân nhóm theo chủ đề trực quan:
    * *Giải thuật sắp xếp (Sorting Algorithms):* Bubble Sort, Merge Sort, Quick Sort, Heap Sort.
    * *Cấu trúc dữ liệu cây (Tree Structures):* Cây tìm kiếm nhị phân (BST), Cây tự cân bằng AVL.
    * *Giải thuật đồ thị (Graph Algorithms):* Dijkstra (Tìm đường ngắn nhất), BFS (Duyệt theo chiều rộng), DFS (Duyệt theo chiều sâu).
  * Bảng tin "Dữ liệu cộng đồng nổi bật": Danh sách các bộ dữ liệu được nhiều lượt gắn sao nhất từ cộng đồng.

#### 3. Không gian mô phỏng thuật toán (Simulation Workspace)
* **Bố cục:** Đây là màn hình trọng tâm nhất của ứng dụng, chia thành 3 khu vực chức năng chính:
  * **Khu vực đỉnh (Thanh cấu hình & Nạp dữ liệu):** Cho phép chọn thuật toán, nhập mảng tùy ý, ấn nút "Sinh mảng ngẫu nhiên" hoặc mở danh sách chọn bộ dữ liệu đã lưu trong CSDL.
  * **Khu vực trung tâm (Khung vẽ đồ họa `VisualizationCanvas`):**
    * Vẽ trực tiếp bằng kỹ thuật đồ họa hai chiều `Java Graphics2D` khử răng cưa.
    * Các phần tử mảng hiển thị dạng cột đứng (Bar Chart) hoặc vòng tròn kèm giá trị số.
    * Quy ước màu sắc trạng thái rõ ràng:
      * *Màu xám/xanh dương nhạt:* Phần tử ở trạng thái chờ bình thường.
      * *Màu vàng:* Hai phần tử đang được con trỏ so sánh giá trị.
      * *Màu đỏ:* Hai phần tử đang thực hiện phép hoán vị (Swap).
      * *Màu xanh lá cây:* Phần tử đã nằm đúng vị trí có thứ tự cuối cùng.
  * **Khu vực đáy (Thanh điều khiển tiến trình):**
    * Dãy nút điều hướng chuẩn: `Chạy (Play)`, `Tạm dừng (Pause)`, `Lùi một bước (Step Backward)`, `Tới một bước (Step Forward)` và `Dừng hẳn (Stop)`.
    * Thanh trượt điều chỉnh tốc độ hoạt họa (Speed Slider): Cho phép tùy chỉnh khoảng cách giữa các bước từ 50ms (rất nhanh) đến 2000ms (chậm để quan sát kỹ).
    * Hộp văn bản giải thích mã giả (Pseudocode Window): Làm sáng (Highlight) dòng lệnh mã giả tương ứng với bước thực thi đang diễn ra trên khung vẽ đồ họa.

#### 4. Màn hình Quản lý bộ dữ liệu (Dataset Management)
* **Bố cục:** Bảng dữ liệu hai cột (Master-Detail View).
* **Các thành phần điều khiển:**
  * Bảng bên trái: Danh sách các bộ dữ liệu gồm các cột Tên, Kiểu dữ liệu, Chế độ chia sẻ, Số sao, Ngày tạo. Hỗ trợ thanh tìm kiếm và bộ lọc nhanh theo kiểu mảng/đồ thị.
  * Bảng bên phải: Trình soạn thảo dữ liệu JSON tích hợp tính năng kiểm tra lỗi cú pháp theo thời gian thực (JSON Syntax Validator).
  * Nhóm nút thao tác: "Tạo mới", "Lưu thay đổi", "Gắn sao / Bỏ sao", "Nạp vào khung mô phỏng" và "Xóa".

#### 5. Màn hình Hồ sơ & Thống kê cá nhân (Profile & Analytics)
* **Bố cục:** Thẻ thống kê trực quan.
* **Các thành phần điều khiển:**
  * Hiển thị thông tin cá nhân: Tên tài khoản, Email, Ngày gia nhập hệ thống.
  * Biểu đồ hoạt động: Tần suất chạy mô phỏng theo từng ngày trong tuần.
  * Nhật ký bảo mật: Danh sách 10 lần đăng nhập gần nhất, bao gồm thời gian chi tiết và địa chỉ IP kết nối.

#### 6. Hộp thoại xác thực mã OTP (OTP Verification Dialog)
* **Bố cục:** Cửa sổ Modal hiện nổi bật ở giữa màn hình.
* **Các thành phần điều khiển:**
  * Dòng thông báo nhắc nhở: "Mã xác nhận 6 chữ số đã được gửi tới hòm thư [email@domain]".
  * Ô nhập gồm 6 ô số rời nhau với tính năng tự động nhảy con trỏ sang ô tiếp theo khi người dùng gõ phím.
  * Đồng hồ đếm ngược hiệu lực mã: Bắt đầu từ 05:00 và đếm ngược dần về 00:00.
  * Nút "Xác nhận kích hoạt" và nút "Gửi lại mã mới" (chỉ kích hoạt sau khi đếm ngược 60 giây để chống spam thư rác).
