# Trainer — Hướng dẫn tiếp nhận mã nguồn AlgoVisual

Đối tượng: thành viên đã biết Java và các khái niệm mạng cơ bản, chưa từng tự thiết kế một ứng dụng TCP nhiều client. Tài liệu được đối chiếu với source hiện tại ngày 25/10/2026.

Mục tiêu sau khoảng **3 ngày rưỡi, 24 giờ học tập trung**: em tự lần được một yêu cầu từ giao diện đến server và database, giải thích được các quyết định về giao thức, luồng và mã hóa, rồi sửa một chức năng nhỏ mà không phá các quy tắc đang có. Đây là mục tiêu tiếp nhận repo, chưa phải trở thành chuyên gia mạng hay mật mã.

Anh muốn em giữ một sơ đồ trong đầu trước khi bắt đầu:

```text
Client JavaFX
  → remote adapter → coordinator → transport
  → JSON UTF-8 → AES-GCM → frame → TCP
Server
  → đọc frame → kiểm tra/giải mã → decode → dispatcher
  → kiểm tra quyền → handler → service
       ├─ algorithm-core: validation, tính toán, tạo trace
       └─ repository → JDBC/HikariCP → PostgreSQL
  → response đi ngược lại → client render/phát lại
```

Client chịu trách nhiệm nhập liệu và hiển thị. Server chịu trách nhiệm kiểm tra nghiệp vụ, chạy thuật toán, phân quyền và lưu trữ. Chế độ Trial cũng đi qua server. Khi mạng lỗi, client không chuyển sang engine cục bộ để tính thay.

## I. Các kiến thức cốt lõi liên quan tới lập trình ứng dụng mạng

### 1. Học tới đâu là đủ để bắt đầu đọc repo?

Chia mức độ học thành ba mức để không bị cuốn vào quá nhiều lý thuyết:

- **Mức A — nhận biết:** nói được khái niệm dùng làm gì, phân biệt với khái niệm gần giống; chưa cần tự cài đặt.
- **Mức B — hiểu và lần mã:** giải thích được luồng dữ liệu, đọc được API đang dùng và dự đoán được khi có lỗi.
- **Mức C — tự làm bài nhỏ:** tự viết hoặc mô phỏng một ví dụ ngắn, chỉ ra ca lỗi và cách xử lý. Chỉ các nền tảng trực tiếp bảo vệ tính đúng của hệ thống mới cần mức này trong đợt học đầu.

Học theo thứ tự bảng dưới. Mỗi ô keyword là một cụm có thể dùng để tìm tài liệu/video; ưu tiên hiểu ví dụ nhỏ trước khi đọc lớp dài trong repo.

| Thứ tự | Keyword nên tìm | Mức cần đạt | Cụ thể phải hiểu được | Chưa cần học sâu trong đợt này |
| --- | --- | --- | --- | --- |
| 1 | `Java Maven multi module`, `dependency scope test`, `classpath`, `Java package` | B | Vì sao build ở root tạo bốn module; package giống nhau vẫn có thể nằm ở module khác; dependency test không phải dependency chạy thật | Tự viết Maven plugin, JPMS nâng cao |
| 2 | `client server`, `IP address port`, `localhost loopback`, `TCP vs UDP` | B | Server bind địa chỉ/cổng; client connect; `127.0.0.1` luôn là máy đang chạy tiến trình đó; repo dùng TCP | Routing, subnetting nâng cao, TCP congestion control |
| 3 | `Java Socket ServerSocket`, `blocking IO`, `InputStream OutputStream`, `EOF`, `try with resources` | C | `accept()` tạo socket riêng cho một client; đọc/ghi có thể chờ; EOF khác chưa có dữ liệu; phải đóng tài nguyên ở các đường lỗi | Java NIO Selector, Netty, UDP socket |
| 4 | `TCP byte stream message boundaries`, `partial read`, `length prefixed framing`, `big endian`, `UTF-8 byte length` | C | Một lần gửi không tương ứng một lần đọc; đọc đủ prefix/body; kiểm tra độ dài trước cấp phát; đếm byte UTF-8 thay vì ký tự | Tự thiết kế binary serialization tổng quát |
| 5 | `request response RPC`, `JSON DTO serialization`, `protocol version`, `request correlation ID`, `strict schema validation` | B | Phân biệt envelope/payload; ghép response đúng request; JSON hợp lệ cú pháp chưa chắc hợp lệ nghiệp vụ | HTTP/REST/gRPC, schema registry |
| 6 | `Java ExecutorService ThreadPoolExecutor`, `ArrayBlockingQueue`, `bounded queue backpressure`, `Future CompletableFuture` | C | Luồng I/O khác luồng xử lý; task có thể chờ queue; queue đầy phải từ chối; future biểu diễn kết quả về sau | ForkJoin tuning, virtual threads, reactive programming |
| 7 | `Java race condition synchronized`, `AtomicReference`, `Semaphore`, `cancellation interruption`, `monotonic deadline System.nanoTime` | B, riêng race/deadline cần mô phỏng mức C | Worker và watchdog có thể cùng muốn trả kết quả; interrupt cần code hợp tác; thời hạn phải tính cả chờ queue | Chứng minh Java Memory Model, tự viết lock-free queue |
| 8 | `JavaFX Application Thread`, `Platform.runLater`, `async stale response generation token` | B | Không chờ socket/future trên luồng giao diện; callback cũ không được cập nhật workspace/phiên mới | Animation và kiến trúc UI toàn bộ |
| 9 | `symmetric asymmetric encryption`, `hybrid encryption`, `RSA OAEP SHA256`, `AES GCM AEAD`, `nonce IV AAD authentication tag` | B; quy tắc nonce phải giải thích chắc | RSA trao vật liệu khóa; AES mã hóa dữ liệu; tag phát hiện sửa đổi; nonce không lặp với cùng khóa; AAD được xác thực nhưng không bị che nội dung | Chứng minh toán RSA/GCM hoặc tự viết thuật toán mật mã |
| 10 | `public key pinning SHA256 SPKI DER`, `man in the middle`, `HMAC transcript`, `replay attack sequence number`, `forward secrecy` | B, forward secrecy chỉ A | Pin trả lời “đúng server không?”; transcript ràng buộc các bước bắt tay; sequence chặn phát lại; trao khóa RSA tĩnh không cung cấp forward secrecy | PKI/X.509 chain đầy đủ, triển khai TLS stack |
| 11 | `authentication authorization principal session`, `password hashing PBKDF2 salt`, `rate limiting` | B | Có kênh mã hóa chưa có nghĩa đã login; hash mật khẩu khác mã hóa; quyền lấy từ principal server | OAuth2/JWT, SSO |
| 12 | `PostgreSQL JDBC PreparedStatement`, `HikariCP connection pool`, `SQL primary foreign unique key`, `JSONB` | B | Server mượn connection, bind tham số, trả connection; DB giữ dữ liệu qua lần tắt chương trình | ORM/Hibernate, tối ưu query plan chuyên sâu |
| 13 | `database transaction commit rollback`, `optimistic locking version`, `idempotency key payload digest`, `PostgreSQL advisory transaction lock`, `database migration checksum` | B; transaction/idempotency cần mô phỏng mức C | Nhiều bước lưu phải cùng thành công; hai người sửa không được ghi đè âm thầm; retry không tạo hiệu ứng lặp; schema thay đổi có lịch sử | Distributed transaction, replication, sharding |

**Thứ tự phụ thuộc:** nắm 2–4 rồi mới đọc framing/socket; nắm 5–8 rồi mới đọc server đa luồng; nắm 9–11 rồi mới đọc handshake/auth; nắm 12–13 rồi mới đọc luồng lưu dataset. Không bắt đầu bằng việc đọc toàn bộ `ServerConnectionHandler.java` khi còn chưa hiểu queue và future.

### 2. Lộ trình hơn 3 ngày

Thời gian dưới đây gồm cả đọc lý thuyết và thực hành, không phải cộng thêm 24 giờ đọc code ngoài giờ học.

| Buổi | Thời lượng | Học và đọc gì | Sản phẩm để tự kiểm tra |
| --- | --- | --- | --- |
| Ngày 1 sáng | 3 giờ | Nhóm 1–3; xem mục II; làm theo tài liệu cài đặt nếu máy chưa có môi trường | Chỉ ra bốn module; phân biệt cổng ứng dụng 5050 và PostgreSQL 5432; mô tả connect/accept |
| Ngày 1 chiều | 4 giờ | Nhóm 4–5; đọc `FrameReader`, `FrameWriter`, envelope và codec | Vẽ được frame; viết demo đọc đủ dữ liệu khi stream trả về từng đoạn ngắn; theo được một PING |
| Ngày 2 sáng | 3 giờ | Nhóm 6–7; đọc accept loop, compute pool, connection context | Vẽ ba client, bốn worker và queue; giải thích vì sao client nhàn rỗi không giữ compute worker |
| Ngày 2 chiều | 4 giờ | Nhóm 8–11; đọc client transport, handshake và encrypted channel | Vẽ được bốn frame bắt tay; giải thích pin, hai khóa AES, nonce/sequence; phân biệt handshake với login |
| Ngày 3 sáng | 3 giờ | Nhóm 12–13; đọc SQL V1, pool, dataset service/repository | Mô phỏng hai người sửa version 3; mô phỏng server commit nhưng client không nhận response |
| Ngày 3 chiều | 4 giờ | Ghép mục III; debug một luồng login, một lần tính và một lần lưu/load; đọc test liên quan | Ghi được call chain, điểm kiểm tra quyền, điểm commit và đường xử lý lỗi |
| Ngày 4 nửa buổi | 3 giờ | Vá lỗ hổng kiến thức; thực hiện một thay đổi nhỏ và chạy kiểm thử phù hợp | Tự thuyết minh luồng end-to-end trong 10 phút; chỉ ra file phải sửa và test cần chạy |

Nếu môi trường mất nhiều giờ để cài, dành buổi dự phòng xử lý tiếp; không bỏ framing, deadline hoặc transaction để chạy kịp lịch. Hiểu chắc một luồng mẫu có ích hơn đọc lướt mọi class.

### 3. Bài tập ngắn trước khi đọc phần kiến trúc

1. **Stream bị chia nhỏ:** giả sử body 10 byte nhưng lần đọc đầu chỉ có 3 byte. Viết vòng lặp đọc tiếp 7 byte còn lại; EOF giữa body phải báo khung bị cắt. Dùng stream giả hoặc bài test riêng, chưa sửa transport thật.
2. **Giới hạn tài nguyên:** mô phỏng pool 2 worker, queue 2 task rồi gửi 5 task chậm. Chỉ ra task chạy, task chờ và task bị từ chối.
3. **Race timeout:** đặt worker và watchdog cùng hoàn tất gần một thời điểm. Giải thích vì sao cần một thao tác đồng bộ để giành quyền trả phản hồi.
4. **Lưu lại sau mất kết nối:** vẽ hai trường hợp “chưa commit” và “đã commit, mất response”. Nêu được vì sao `requestId` một mình chưa giải quyết việc ghi lặp.

Đạt yêu cầu khi em tự giải thích được cả bốn bài bằng lời và sơ đồ, không cần thuộc tên mọi method.

## II. Cây thư mục: ngày đầu em nên tìm gì ở đâu?

### 1. Bản đồ toàn repo

Anh khuyên em mở root `pom.xml` trước. Nó khai báo đúng bốn module đang build. Đừng thấy một class quen trong `legacy/` rồi sửa ngay: sửa đúng tên nhưng sai source root thì ứng dụng hiện tại không thay đổi.

```text
AlgoVisual/
├── protocol/                  Hợp đồng dữ liệu và cơ chế truyền dùng chung
│   └── src/
│       ├── main/java/com/algorithmstudio/
│       │   ├── model/         Model dùng chung
│       │   ├── service/       Interface, dữ liệu domain, parser dùng chung
│       │   └── protocol/
│       │       ├── dto/        Payload cho auth, graph, cpu, dataset
│       │       ├── envelope/   Request/response và danh sách operation
│       │       ├── codec/      Strict JSON, schema binding, domain-wire mapping
│       │       ├── frame/      Đọc/ghi khung có prefix độ dài
│       │       ├── crypto/     Bắt tay, pinning, RSA/AES, kênh mã hóa
│       │       ├── transport/  Client TCP bất đồng bộ và CLI PING
│       │       └── error/      Lỗi giao thức/framing
│       └── test/java/          Kiểm thử hợp đồng, frame, crypto, transport
├── algorithm-core/
│   └── src/{main,test}/        Engine và kiểm thử thuật toán/validation
├── server/
│   └── src/
│       ├── main/java/com/algorithmstudio/server/
│       │   ├── config/         Cấu hình listener, giới hạn, timeout
│       │   ├── connection/     Context, registry, vòng đời RPC, ghi có deadline
│       │   ├── compute/        Worker pool có giới hạn
│       │   ├── dispatcher/     Chọn handler và chặn operation cần đăng nhập
│       │   ├── security/       Đọc/tạo keystore, cấu hình khóa RSA
│       │   ├── auth/           Tài khoản, principal, hash mật khẩu, limiter
│       │   ├── algorithm/      Adapter/handler gọi algorithm-core
│       │   ├── dataset/        Nghiệp vụ dataset, validation, handler
│       │   └── persistence/    Config/pool/migration/model/repository/digest/lỗi DB
│       ├── main/resources/db/migration/  SQL có version
│       └── test/java/          Test server, TCP, auth, dataset và PostgreSQL
├── client/
│   └── src/
│       ├── main/java/com/algorithmstudio/
│       │   ├── controller/     Sự kiện UI và quản lý workspace
│       │   ├── component/      Canvas đồ thị, Gantt, editor và thành phần vẽ
│       │   ├── service/remote/ Gọi server, điều phối phiên, ánh xạ lỗi
│       │   ├── service/{cpu,graph}/replay/  Phát lại trace đã có
│       │   └── util/           AppState, theme, dialog và tiện ích UI
│       ├── main/resources/com/algorithmstudio/
│       │   └── view/, css/, images/, fonts/
│       └── test/java/          Test UI, lifecycle và tích hợp phía client
├── config/                    Template *.properties.example và cấu hình local
├── scripts/                   Bootstrap DB, migrate, chạy server/PING/test, tạo khóa
├── docs/                      Hướng dẫn chạy, sử dụng, bàn giao, kiểm chứng
│   └── backend/               Đặc tả giao thức và schema operation
├── keys/                      Khóa/password file local, không phải source để bàn giao
├── assets/design/             Tư liệu thiết kế rời
├── legacy/src/                Bản nguồn cũ để tham khảo, ngoài reactor
├── .mvn/wrapper/              Maven Wrapper
├── .archify/                  Artifact sơ đồ đang có trên máy, ngoài reactor
├── target/, */target/         Kết quả build và dữ liệu sinh ra, không sửa như source
├── .git/                      Lịch sử và metadata Git
├── .gitignore                 Quy tắc bỏ qua file local/build/secret
├── .env.example               Mẫu mô tả biến cấu hình
├── pom.xml                    Module, phiên bản dependency và cấu hình build chung
├── mvn.cmd, mvnw, mvnw.cmd    Launcher/wrapper Maven
├── README.md                  Điểm vào tài liệu và lệnh chạy nhanh
└── Trainer.md                 Tài liệu đang đọc
```

Cây trên chọn các nhánh quan trọng, không liệt kê mọi file. Các thư mục local như `keys/`, `.archify/`, `target/` có thể không xuất hiện trên máy mới. Không thêm `legacy/` vào source root IDE và không lấy file trong `target/classes` làm nơi sửa mã.

### 2. Ranh giới giữa các module

```text
client ───────────→ protocol
server ───────────→ protocol
server ───────────→ algorithm-core ───────────→ protocol
```

Đây là quan hệ dependency chạy thật. `client/pom.xml` có dependency vào `server` và `algorithm-core` ở scope **test** để dựng fixture; đừng từ đó suy ra client production được phép gọi engine trực tiếp.

Một chỗ dễ nhầm: `protocol/.../service/` chứa cả parser, interface và cấu trúc dữ liệu domain. Không phải cứ thấy package `service.cpu` hoặc `service.graph` là đã tìm tới engine. Engine thực thi nằm trong `algorithm-core/`; replay phía client chỉ hiển thị lại trace server gửi về.

### 3. Bảng “em muốn tìm phần này thì mở đâu?”

Trong các bảng bên dưới, đường dẫn bắt đầu từ gốc repo. Với file Java, tên ngắn được giải nghĩa theo thư mục/package đã chỉ ra.

| Việc cần tìm | Điểm bắt đầu | Đọc tiếp để hiểu nguyên nhân |
| --- | --- | --- |
| Chương trình client khởi động thế nào | `client/.../App.java` | `service/remote/ClientSessionCoordinator.java` và controller tương ứng |
| Server khởi động, nạp DB/khóa và mở cổng | `server/.../ServerApp.java` | `AlgoVisualServer.java`, `config/ServerConfig.java` |
| Một client được nhận vào hay từ chối | `AlgoVisualServer.acceptLoop()` | `connection/ConnectionRegistry.java` |
| Byte TCP trở thành một request thế nào | `protocol/.../frame/FrameReader.java` | `crypto/EncryptedChannel.java`, `codec/ProtocolJsonCodec.java` |
| Tên lệnh, payload, lỗi mạng | `protocol/.../envelope/OperationType.java` | `dto/`, `codec/SchemaBinder.java`, `error/ErrorCode.java` |
| Yêu cầu được chuyển tới nghiệp vụ nào | `server/.../dispatcher/OperationDispatcher.java` | `AuthHandlers`, `AlgorithmHandlers`, `DatasetHandlers` |
| UI gọi mạng, reconnect, logout | `client/.../service/remote/ClientSessionCoordinator.java` | `protocol/.../transport/ClientAsyncTransport.java` |
| UI nhận kết quả cũ sau khi đổi màn hình | Controller/workspace tương ứng | Generation token trong coordinator/remote adapter và transport epoch |
| Deadline, hủy tác vụ, phản hồi hai lần | `server/.../connection/ServerConnectionHandler.java` | `RequestLifecycle`, `ConnectionContext`, `WriteDeadlineGuard` |
| Số worker, queue, lỗi server bận | `server/.../compute/ServerComputePool.java` | `config/server.properties.example`, `ServerConfig` |
| Pin hoặc bắt tay không thành công | `protocol/.../crypto/ClientHandshakeHandler.java` | `ServerHandshakeHandler`, `PinValidator`, `server/.../security/` |
| Login, hash mật khẩu, đổi mật khẩu | `server/.../auth/AuthService.java` | `PasswordHashService`, `AuthRateLimiter`, `persistence/repository/UserRepository` |
| Dataset được lưu/cấp quyền ra sao | `server/.../dataset/DatasetService.java` | `persistence/repository/DatasetRepository`, `DatasetLoadService` |
| SQL/schema và lịch sử migration | `server/src/main/resources/db/migration/V1__initial_schema.sql` | `server/.../persistence/migration/DatabaseMigrator.java` |
| Dijkstra/A*, sáu thuật toán CPU | `algorithm-core/.../service/graph/GraphShortestPathEngine.java` | `service/cpu/CpuSchedulingEngine.java`, validator và trace recorder |
| Đổi giao diện, không đổi mạng | `client/.../controller/`, `component/` | `client/src/main/resources/com/algorithmstudio/view/` và `css/` |
| Cách tái hiện hành vi bằng test | `src/test/java/` của module sở hữu hành vi | Tên test cụ thể được dẫn trong mục III |

### 4. Chuẩn bị máy trước khi debug

Làm theo [Cài đặt và chạy](docs/CAI_DAT_VA_CHAY.md) theo thứ tự: JDK 17 → PostgreSQL/role → cấu hình local → build/install → migration → khóa và pin → server → client. Đừng tạo lại DB hoặc khóa nếu máy đã có cấu hình đúng.

Repo hiện đọc các file `config/*.properties` qua Java Properties. **Chỉ copy `.env.example` thành `.env` không tự cấu hình được ứng dụng**; các loader đang đọc properties, không tự nạp file `.env` này.

Sau khi đã setup, chạy tại root bằng hai terminal:

```powershell
# Build/install sau khi đổi source hoặc nhận repo lần đầu.
.\mvn.cmd '-DskipTests' install

# Terminal A: server.
$serverCp = 'server/target/classes;protocol/target/classes;algorithm-core/target/classes;server/target/dependency/*'
java '-Dfile.encoding=UTF-8' -cp $serverCp com.algorithmstudio.server.ServerApp --config config/server.properties
```

```powershell
# Terminal B: client, giữ terminal server hoạt động.
.\mvn.cmd -pl client javafx:run
```

`-DskipTests` là build bỏ qua chạy test, không phải bằng chứng tính đúng. Hướng dẫn kiểm thử nằm trong [KIEM_CHUNG.md](docs/KIEM_CHUNG.md). Bản hiện tại được bàn giao cho môi trường local; chạy hai máy qua LAN/Internet còn cần cấu hình và nghiệm thu riêng.

## III. Kiến trúc lập trình ứng dụng mạng — các điểm em phải nắm chắc

### 1. Lập trình socket: quản lý một đường truyền sống lâu

#### 1.1. Ai mở kết nối, ai nhận kết nối?

`ServerApp` đọc cấu hình, mở pool DB nếu có cấu hình DB, nạp khóa RSA từ keystore rồi tạo `AlgoVisualServer`. Trong `start()`, server tạo `ServerSocket` và chạy một thread acceptor. `accept()` chờ kết nối mới; socket trả về là đường liên lạc riêng với client vừa kết nối, còn listener tiếp tục nhận những client khác.

Phía client, `ClientAsyncTransport.ensureConnected()` tạo `Socket`, gọi `connect(host, port, timeout)`, thực hiện handshake rồi giữ `EncryptedChannel` để dùng lại cho các RPC sau. Không mở một socket mới cho mỗi lần bấm nút nếu kênh hiện tại còn dùng được.

Đọc các điểm này theo thứ tự:

1. `AlgoVisualServer.start()` → `acceptLoop()` → `handleIncomingSocket()`.
2. `ClientAsyncTransport.ensureConnected()`.
3. `ServerConnectionHandler.run()` → `EncryptedChannel.read()/write()`.

#### 1.2. Đừng coi TCP là hàng đợi JSON

TCP đưa một luồng byte theo thứ tự. Bên gửi có thể ghi 100 byte, bên nhận lần đầu chỉ đọc được 20 byte; hai lần ghi cũng có thể nằm chung trong dữ liệu sẵn có ở phía nhận. Ứng dụng phải tự xác định ranh giới thông điệp.

Repo dùng **length prefix**:

```text
[4 byte độ dài body, big-endian][body đúng bằng độ dài đó]
```

`FrameReader` tự đọc bốn byte prefix, ghép thành số nguyên, kiểm tra `0 < length <= limit`, sau đó lặp `read()` tới khi đủ body. Đây là logic đọc đủ tương đương ý tưởng `readFully`, không phải gọi một lần `read()` rồi coi đã xong. Kiểm tra giới hạn diễn ra trước `new byte[length]` để phía gửi không ép server cấp phát một mảng cực lớn.

Nếu body dài 10 byte thì prefix là `00 00 00 0A`. Độ dài tính bằng **byte**, không phải `String.length()`; JSON có tiếng Việt khiến hai con số này dễ khác nhau.

| Loại body | Giới hạn |
| --- | --- |
| Frame handshake | 32 KiB |
| Frame request | 4 MiB |
| Frame response | 16 MiB |

Giới hạn body mã hóa đã bao gồm header AAD và tag, chưa gồm prefix 4 byte. Vì overhead mã hóa là 45 byte, JSON response không được chiếm trọn 16 MiB. `BoundedResponseSerializer` kiểm soát phần này trước khi gửi. Giới hạn file nhập cục bộ ở client là 2 MiB, thuộc một tầng kiểm soát khác.

#### 1.3. EOF, timeout và đóng kết nối

EOF trước prefix mới nghĩa là peer đã đóng luồng; EOF giữa prefix/body là frame chưa hoàn chỉnh. Timeout nghĩa là không hoàn tất thao tác đúng thời hạn. Frame hoặc xác thực mã hóa sai khiến kênh bị đóng; server không cố đọc tiếp những byte đã mất tính tin cậy.

`setSoTimeout()` giới hạn việc chờ đọc, không tự giải quyết mọi lần ghi bị kẹt hay một peer cứ gửi nhỏ giọt để kéo dài tổng thời gian. Vì vậy repo còn có watchdog theo deadline, chủ động đóng socket để giải phóng I/O đang chờ. Khi server reader phát hiện client rời đi, khối `finally` hủy compute đang gắn với kết nối, đóng context và trả slot.

**Tự kiểm tra:** nếu client A gửi frame dở rồi ngắt, em chỉ ra được vì sao handler A dừng và client B vẫn tiếp tục. Đọc `FramingTest`, `ClientAsyncTransportTest` và `ServerThreeClientFaultIsolationTest` để xem các hành vi được kiểm thử.

### 2. Thiết kế giao thức trao đổi phục vụ nhiều client

#### 2.1. Phân biệt ba tầng trước khi debug

| Tầng | Trả lời câu hỏi | Mã phụ trách |
| --- | --- | --- |
| Frame | Cần đọc bao nhiêu byte để có một thông điệp? | `FrameReader`, `FrameWriter`, `FrameLimits` |
| Kênh mã hóa | Thông điệp có đúng phiên/chiều/thứ tự và còn nguyên vẹn không? | `EncryptedChannel`, `AadHeader`, `AesGcmCipher` |
| Giao thức ứng dụng | Đang yêu cầu làm gì, payload nào, có quyền không, kết quả gì? | Envelope, DTO, codec, dispatcher, handler |

Một JSON đúng schema vẫn có thể không được phép chạy vì chưa login. Một người đã login vẫn có thể gửi input thuật toán sai. Mỗi tầng chịu một loại kiểm tra.

#### 2.2. Hợp đồng request/response

Ví dụ dưới đây là **JSON trước khi mã hóa**, dùng để hiểu schema; không phải chuỗi được gửi thẳng lên TCP:

```json
{
  "version": 1,
  "requestId": "550e8400-e29b-41d4-a716-446655440000",
  "operation": "PING",
  "payload": {}
}
```

Response mang cùng `requestId`, có `version`, `ok`, `data` và `error`. Thành công trả dữ liệu; thất bại có `error.code`, `message`, `details` và `retryable`. Xem `RequestEnvelope`, `ResponseEnvelope`, `ErrorPayload` và `ErrorCode` để biết cấu trúc chính xác.

`ProtocolJsonCodec` và các lớp strict parser/schema binder từ chối field thừa, key trùng, dữ liệu sau JSON, kiểu sai, độ sâu quá giới hạn và giá trị số không hợp lệ. Sau đó validator nghiệp vụ mới xét các điều kiện như burst CPU dương hoặc trọng số đồ thị không âm. Thêm một field DTO phải kiểm tra cả schema binding, mapping và test round-trip, không chỉ thêm getter.

**Lưu ý về source hiện tại:** `OperationType` có **22 giá trị**, gồm cả `PASSWORD_VERIFY`. Một số comment/tài liệu cũ vẫn nói 21. Khi tra danh sách operation và `requiresPrincipal`, đọc enum và codec đang chạy, rồi đối chiếu [OPERATION_SCHEMAS.md](docs/backend/OPERATION_SCHEMAS.md); đừng suy luận quyền từ con số trong comment.

#### 2.3. Nhiều client đồng thời, từng kết nối tuần tự

Anh muốn em phân biệt rõ hai điều này:

```text
Client A: request A1 → response A1 → request A2 → response A2
Client B: request B1 ─────────────→ response B1
Client C: request C1 → response C1
          Các dòng A/B/C có thể tiến triển đồng thời.
```

Mỗi channel v1 chỉ có **một RPC in-flight**, tức một yêu cầu đã gửi và đang chờ phản hồi. Client transport dùng một worker lấy task từ queue, gửi xong thì đọc response rồi mới xử lý task kế tiếp; mặc định tối đa 8 task chờ. Queue đầy làm future thất bại ngay. Đây là hàng đợi phía client, không phải tám yêu cầu cùng bay trên một socket.

Server giữ `ConnectionContext` và `RequestLifecycle` riêng cho từng kết nối/yêu cầu. Gửi thêm request lúc request cũ còn ACTIVE là pipelining không được hỗ trợ và kênh bị đóng. Có một trường hợp chuyển giao được xử lý riêng: peer đã nhận response nhưng writer server chưa kịp nhả trạng thái; `awaitDeliveryHandoff()` chờ phần chuyển giao đó để không từ chối nhầm request hợp lệ kế tiếp.

Các ID không thay thế nhau:

| Giá trị | Dùng để làm gì? |
| --- | --- |
| `requestId` | Ghép response với lần gọi RPC; client kiểm tra khi nhận kết quả |
| `sessionId` | Định danh phiên mã hóa của kết nối và ràng buộc frame vào phiên |
| `sequence` | Thứ tự frame mỗi chiều, phục vụ xác thực và chống phát lại |
| `principal.userId` | Danh tính người dùng do server xác thực |
| `epoch/generation` | Bỏ công việc/callback thuộc phiên hoặc workspace cũ |
| `idempotencyKey` | Nhận diện lại cùng một ý định ghi/load để tránh hiệu ứng lặp |

Response không mang field `operation` riêng. Client dùng operation đang chờ để decode đúng kiểu dữ liệu và kiểm tra `requestId`; không nên mô tả cơ chế này là so sánh hai field operation trên request và response.

#### 2.4. Quyền truy cập thuộc server

Handshake thành công mới chỉ tạo kênh bảo vệ dữ liệu. `AUTH_LOGIN` thành công mới gắn `UserPrincipal` vào `ConnectionContext`. Dispatcher chặn operation có `requiresPrincipal=true` nếu chưa có principal; service/repository tiếp tục kiểm tra quyền trên tài nguyên cụ thể.

Trial cho phép PING, register/login, validate Graph/CPU, solve Graph, schedule CPU và list dataset trong phạm vi được phép. Compare/trace và các thao tác dataset còn lại yêu cầu login. Client ẩn nút chỉ giúp trải nghiệm; chốt quyền vẫn phải nằm ở server.

Khi reconnect, kênh AES và context đều mới nên không còn principal cũ; phải login lại. Register không tự login. Logout xóa principal rồi đóng kết nối sau phản hồi. Đổi mật khẩu thành công vô hiệu hóa các phiên khác của cùng người dùng; phiên hiện tại có thể tiếp tục nếu còn hợp lệ. Xem `AuthService` và `ConnectionRegistry`.

#### 2.5. Lỗi và retry

| Tình huống | Cách hiểu và xử lý |
| --- | --- |
| `BAD_REQUEST`, `VALIDATION_FAILED` | Sửa request/input, không gửi lại nguyên dữ liệu sai |
| `UNAUTHENTICATED`, `FORBIDDEN` | Kiểm tra login/quyền; không bypass auth gate |
| `CONFLICT` | Reload trạng thái/version hoặc giải quyết ý định ghi; không blind retry |
| `SERVER_BUSY`, `TIMEOUT`, `DATABASE_UNAVAILABLE` | Có thể là lỗi tạm thời; phải xét tính an toàn của thao tác trước khi thử lại |
| Frame lỗi, tag sai, sequence sai | Kênh mất tin cậy, đóng và thiết lập phiên mới nếu cần |

`retryable=true` không chứng minh thao tác trước chưa commit và cũng không có nghĩa transport tự replay. Transport hiện không tự phát lại các request thuộc epoch lỗi. Chuyện lưu trữ an toàn khi mất response được giải thích ở mục 5.

### 3. Server đa luồng: tách việc chờ mạng khỏi việc xử lý

#### 3.1. Các nhóm thực thi đang có

| Thành phần | Trách nhiệm | Giới hạn mặc định/đặc điểm |
| --- | --- | --- |
| Acceptor thread | Chờ `accept()`, xin slot, giao socket cho I/O executor | Một acceptor; không chạy nghiệp vụ trong vòng nhận kết nối |
| `ConnectionRegistry` | Giữ slot, context, tra phiên để vô hiệu hóa | Tối đa 8 kết nối, tính cả slot đã giữ cho handshake |
| I/O executor | Handshake, đọc frame và phát hiện EOF cho mỗi kết nối | `maxConnections + 2` thread; queue `maxConnections + 8` |
| `ServerComputePool` | Dispatch handler: thuật toán, auth, dataset/DB | 4 worker; queue 16 task có giới hạn |
| Response executor | Gửi phản hồi timeout từ watchdog mà không khóa scheduler | `max(4, maxConnections)` thread; queue `2 × maxConnections` |
| Scheduler | Kích hoạt deadline/watchdog | Một thread; callback tránh ghi socket blocking |
| HikariCP | Cấp connection PostgreSQL cho công việc cần DB | Tối đa 4 connection, tối thiểu idle 2 theo template |

Các số là cấu hình/template hiện tại, không phải hằng số của TCP. **Phản hồi bình thường vẫn có thể được ghi ngay trên compute worker** trong `submitComputeTask()`. Response executor chủ yếu tách đường trả timeout khỏi scheduler; đừng đọc tên lớp rồi kết luận mọi response đều qua một pool ghi riêng.

Vì handler I/O còn đọc tiếp sau khi submit compute, nó có thể phát hiện EOF và yêu cầu hủy task đang chạy. Client chỉ kết nối rồi ngồi yên sẽ giữ tài nguyên kết nối/I/O, nhưng không chiếm compute worker.

#### 3.2. Một yêu cầu đi qua các luồng thế nào?

1. Acceptor nhận socket, giữ slot; vượt giới hạn thì đóng **kết nối mới**.
2. I/O worker thực hiện handshake, đăng ký context và đọc frame mã hóa.
3. Handler decode request, tạo lifecycle và deadline trước khi đưa task vào compute queue.
4. Compute worker lấy task, dispatcher kiểm tra quyền rồi gọi handler/service.
5. Worker serialize response trong giới hạn và giành quyền trả kết quả.
6. Ghi có deadline; bên sở hữu việc trả kết quả cleanup timer/lifecycle và nhả trạng thái RPC.
7. Reader tiếp tục phục vụ yêu cầu kế tiếp trên kết nối đó.

Ví dụ A/B/C cùng gửi yêu cầu: các task có thể được các worker khác nhau xử lý; A tính lâu không bắt B/C phải chờ cùng một vòng lặp nghiệp vụ. Tuy nhiên CPU, DB và các pool vẫn là tài nguyên dùng chung, nên “đồng thời” không có nghĩa mọi client luôn đạt tốc độ như chạy một mình.

Với mặc định 8 kết nối và mỗi kết nối một RPC, không nên kỳ vọng luôn lấp đầy queue compute 16 chỉ bằng 8 client hợp lệ. Queue là một giới hạn bảo vệ riêng; test có thể cấu hình nhiều kết nối hơn để kiểm tra bão hòa. Tăng queue không làm CPU chạy nhanh hơn.

#### 3.3. Vì sao có lifecycle, atomic và lock?

Hai đường có thể đua nhau: worker vừa có kết quả thì watchdog cũng báo hết giờ. Nếu cả hai gửi response, client nhận thừa frame và toàn bộ việc ghép request sau đó có thể sai.

`RequestLifecycle.tryBeginTerminalResponse()` đồng bộ việc giành quyền, chỉ một bên chuyển được từ `ACTIVE` sang `TERMINAL_CLAIMED`. Trạng thái còn có `CANCELLED` và `COMPLETED`; không nên tự coi chúng là một chuỗi tuyến tính duy nhất, vì hủy có thể xen vào việc xử lý/trả kết quả. `ConnectionContext.endRpc(lifecycle)` kiểm tra đúng object lifecycle để task cũ không xóa trạng thái của yêu cầu mới.

Phía client cũng có race: callback của phiên đăng nhập cũ về sau khi người dùng đã logout hoặc mở workspace khác. Transport dùng epoch, coordinator và UI dùng generation token để bỏ kết quả cũ. Mã hóa đúng không tự ngăn lỗi cập nhật nhầm giao diện này.

#### 3.4. Timeout nào chịu trách nhiệm gì?

| Thời hạn mặc định | Ý nghĩa |
| --- | --- |
| Connect client 3 giây | Chờ thiết lập TCP |
| Handshake 5 giây | Hoàn tất toàn bộ bắt tay trong thời hạn |
| Compute 10 giây | Từ lúc server tạo deadline trước submit, gồm chờ queue và xử lý; có kiểm tra sau serialization |
| Request client 30 giây | Guard của RPC sau `ensureConnected`, bao phủ encode/write/read/decode; không gồm chờ queue client hoặc connect/handshake |
| Write server 30 giây | Giới hạn ghi bằng `WriteDeadlineGuard`; không nên hiểu là mọi công việc server đều chung một đồng hồ 30 giây |
| Session idle 600 giây | Timeout đọc chờ dữ liệu trên kết nối server |

Deadline dùng `System.nanoTime()` để đo khoảng thời gian, tránh ảnh hưởng khi giờ hệ thống thay đổi. Watchdog có thể `cancel(true)` và đóng socket để giải phóng I/O; interrupt chỉ là yêu cầu hợp tác đối với compute. Engine cần kiểm tra hủy tại checkpoint, JDBC có thêm timeout riêng; không có bảo đảm một lệnh cancel sẽ lập tức dừng mọi công việc ở tất cả tầng.

Khi tắt server, phải đóng listener, socket đang handshake, channel hoạt động, executor và scheduler; entrypoint còn quản lý pool DB. Đừng chỉ dừng acceptor rồi để các client/task còn sống.

**Đọc test theo câu hỏi:** `ServerConcurrencyAndAdmissionTest` cho giới hạn/đồng thời; `ServerCancellationAndDeadlineTest` cho hủy/deadline; `OwnerRequestLifecycleTest` và `OwnerResponseAdmissionTest` cho tranh chấp trả response; `ServerResilienceAndLifecycleIntegrationTest` cho phục hồi và lifecycle. Tên `Owner...` là tên kiểm thử hiện có, không phải một service nghiệp vụ riêng.

### 4. Bảo vệ kênh truyền bằng mã hóa lai

#### 4.1. Vì sao cần cả RSA và AES?

Đọc cơ chế theo trách nhiệm: **RSA-3072/OAEP trao vật liệu khóa nhỏ; AES-256-GCM bảo vệ các thông điệp ứng dụng sau đó**. RSA public key có thể công khai; private key thuộc server. Mỗi kết nối có hai khóa AES ngẫu nhiên mới, một cho client → server và một cho server → client.

Đây là giao thức mã hóa riêng của đồ án, chạy trên TCP, không phải một phiên TLS. Em cần hiểu và giữ đúng hợp đồng đã có; dùng thư viện Java cryptography qua các lớp wrapper của repo, không tự viết phép toán RSA/AES.

#### 4.2. Bốn frame bắt tay

```text
Client                                      Server
   | -------- thiết lập TCP ----------------> |
   | <------- SERVER_HELLO (H) -------------- |
   | kiểm tra SHA-256(publicKey DER) với pin  |
   | sinh hai khóa AES + nonce material      |
   | -------- CLIENT_KEY_EXCHANGE (K) ------> |
   |           server giải RSA, kiểm H       |
   | <------- SERVER_FINISHED, AES, seq 0 --- |
   | -------- CLIENT_ACK, AES, seq 0 -------> |
   | ===== RPC, mỗi chiều bắt đầu seq 1 ===== |
```

1. **SERVER_HELLO:** JSON rõ chứa version, session ID, nonce server và public key DER. Giữ nguyên byte nhận được thành `H`.
2. **Kiểm pin:** client so SHA-256 của DER public key với pin đã cấu hình từ nguồn tin cậy. Định dạng pin sai/placeholder bị từ chối từ cấu hình trước khi mở kết nối; pin đúng định dạng nhưng không khớp khóa server bị từ chối khi nhận hello. Không bỏ pin khi gặp lỗi.
3. **CLIENT_KEY_EXCHANGE:** client sinh 138 byte gồm magic `AV`, client nonce, hai khóa AES 32 byte, hai nonce prefix 4 byte và `SHA-256(H)`. Mã hóa bằng RSA OAEP với SHA-256, MGF1 SHA-256 thành ciphertext `K` dài 384 byte. Server giải mã bằng private key và đối chiếu hash của hello.
4. **FINISHED/ACK:** xác nhận hai phía giữ đúng khóa và cùng transcript bằng AES-GCM và HMAC-SHA256 với nhãn riêng cho từng chiều. Chỉ sau khi xác minh mới dùng kênh cho RPC.

Transcript digest băm chuỗi `len(H) || H || len(K) || K`, trong đó độ dài là 4 byte big-endian. Không parse rồi serialize lại hello để băm: khoảng trắng hoặc thứ tự field có thể đổi byte, làm hai bên tính khác nhau.

Đọc `ClientHandshakeHandler` song song với `ServerHandshakeHandler`, sau đó mở `ClientKeyExchangeMaterial`, `TranscriptDigest`, `HmacVerifyData` và `RsaOaepCipher`. Chưa cần học thuộc offset từng byte; cần giải thích được mỗi thành phần bảo vệ điều gì.

#### 4.3. Frame sau handshake

```text
[length: 4 byte]
[AAD: version 4 | direction 1 | sequence 8 | sessionId 16]
[ciphertext của JSON UTF-8]
[GCM tag: 16 byte]
```

- **AAD 29 byte** được truyền rõ nhưng được xác thực cùng ciphertext. Sửa header cũng khiến frame không được chấp nhận.
- **Nonce 12 byte** được dựng từ `noncePrefix 4 byte || sequence 8 byte`; không cần gửi thêm nonce riêng trong body.
- **Sequence độc lập mỗi chiều**, tăng đơn điệu; frame nhận phải đúng số đang chờ. Sequence handshake là 0, RPC từ 1. Đến ngưỡng `Long.MAX_VALUE` thì đóng, không quay về 0.
- **Direction/session ID** phải khớp để không nhận frame phản chiếu hoặc frame thuộc phiên khác.
- **Tag** xác thực nội dung; tag sai thì đóng kênh và không đưa plaintext vào handler.

Điều phải nhớ chắc: **không dùng lại cùng nonce với cùng khóa AES-GCM**. Reconnect phải sinh khóa/prefix mới. Không reset sequence rồi giữ khóa cũ để “thử lại cho tiện”.

#### 4.4. Bốn khái niệm không được đánh đồng

| Khái niệm | Vai trò trong repo |
| --- | --- |
| Public-key pin | Client kiểm tra đúng khóa server tin cậy; không phải mật khẩu người dùng |
| AES session keys | Mã hóa/xác thực dữ liệu trên một kết nối; không lưu làm password hash |
| User principal | Server ghi nhớ người đã login trên kết nối; không lấy danh tính từ `userId` client tự gửi |
| PBKDF2 password hash | Server kiểm tra mật khẩu dựa trên hash/salt lưu DB; không giải mã lại mật khẩu |

`PasswordHashService` hiện dùng PBKDF2-HMAC-SHA256, 600.000 vòng, salt 16 byte và derived key 32 byte. Có semaphore giới hạn hai phép hash đồng thời trong service; đây là giới hạn công việc mật mã, khác số compute worker và khác số socket.

Khóa RSA được nạp từ PKCS#12 qua `ServerKeyManager`; `ServerKeyBootstrap` chuẩn bị khóa local, server không tự tạo cặp khóa mới mỗi lần startup. Khi đổi khóa RSA phải phân phối lại pin. Đọc [hướng dẫn khóa và pin](docs/CAI_DAT_VA_CHAY.md) trước khi đụng `keys/`; bàn giao source không kèm private key/password/config thật.

Giới hạn cần hiểu đúng: trao khóa bằng RSA tĩnh không cung cấp forward secrecy; không suy ra giao thức đồ án có mọi tính chất của TLS hiện đại hoặc đã được kiểm toán bảo mật. Mã hóa client–server cũng không tự mã hóa các bảng PostgreSQL hay chứng minh đường JDBC đã dùng TLS.

**Tự kiểm tra:** giải thích được vì sao kẻ thay public key trong hello bị pin chặn, vì sao sửa payload bị tag phát hiện, và vì sao ghi lại frame cũ rồi gửi lại bị sequence chặn. Đọc `HandshakeIntegrationTest`, `EncryptedChannelTest`, `PinValidatorTest` và `OwnerCryptoLifecycleTest`.

### 5. Lưu trữ bằng cơ sở dữ liệu: đúng cả khi có nhiều client và mất mạng

#### 5.1. Chỉ server truy cập PostgreSQL

```text
RemoteDatasetClient
  → ClientSessionCoordinator → ClientAsyncTransport
  → TCP mã hóa
  → ServerConnectionHandler → OperationDispatcher
  → DatasetHandlers → DatasetService
  → DatasetRepository / DatasetLoadService
  → DatabaseConnectionPool → PostgreSQL
```

Client không biết mật khẩu DB và không tự viết SQL. Handler nối giao thức với nghiệp vụ; service kiểm tra input/quyền và điều phối; repository thực hiện SQL. `DatasetLoadService` nằm trong package repository nhưng có trách nhiệm điều phối transaction/idempotency cho cả create/update/load, không chỉ một câu SELECT.

#### 5.2. Những dữ liệu thực sự được lưu

| Bảng | Vai trò | Điều em cần nhớ |
| --- | --- | --- |
| `users` | Hồ sơ và dữ liệu kiểm tra mật khẩu | Lưu thuật toán hash, iteration, salt, hash; không lưu password rõ |
| `datasets` | Bộ dữ liệu GRAPH/CPU và metadata | `owner_id`, visibility, JSONB canonical/config, version, usage count |
| `dataset_load_events` | Ghi nhận lần load có khóa idempotency | Unique `(dataset_id, user_id, idempotency_key)` giúp chống đếm lặp |
| `idempotency_records` | Ghi lại kết quả của ý định đã xử lý | Scope `(user_id, operation, idempotency_key)`, kèm digest và hạn dùng |

Migrator còn quản lý bảng lịch sử migration. Không nên hiểu DB tự lưu toàn bộ kết quả của mỗi lần chạy thuật toán: schema trên tập trung vào tài khoản, dataset và thông tin phục vụ lưu/load an toàn. Kết quả/trace được server trả về để client hiển thị.

`owner_id` rỗng biểu diễn dataset hệ thống và được nghiệp vụ bảo vệ chỉ đọc. Dataset public cho phép người khác đọc trong phạm vi quyền truy cập, không cho phép họ sửa/xóa của chủ sở hữu. Để biết chính xác scope list/get/load, đọc `DatasetService` và `DatasetRepository`.

#### 5.3. Connection pool không phải pool client socket

HikariCP giữ các connection tới PostgreSQL để server mượn rồi trả lại. Có 8 client TCP không đồng nghĩa giữ 8 connection DB; một client đang ngồi yên không cần giữ JDBC connection. Mặc định DB pool tối đa 4 và có thời hạn chờ mượn; JDBC còn cấu hình connect/socket/statement/lock timeout.

Repository dùng `PreparedStatement` để bind giá trị thay vì ghép input trực tiếp vào SQL. Các connection/statement/result set cần đóng đúng scope; với connection của pool, `close()` thường trả nó về pool để tái sử dụng.

#### 5.4. Transaction: một lần load có nhiều hiệu ứng

`DATASET_GET` đọc chi tiết; `DATASET_LOAD` là thao tác có hiệu ứng ghi nhận sử dụng. Lần load mới cần kiểm tra tồn tại/quyền, tạo load event, tăng usage count và lưu kết quả idempotency. Các bước phải dùng cùng transaction:

```text
BEGIN
  khóa theo user + operation + idempotency key
  kiểm tra record cũ / digest / quyền
  nếu là lần mới: insert load event
                  increment usage_count
                  insert idempotency record cùng snapshot response
COMMIT
```

Nếu bước nào thất bại trước commit thì rollback toàn bộ, tránh có event mà thiếu count hoặc có count mà thiếu record chống lặp. `DatabaseConnectionPool.executeInTransaction()` quản lý commit/rollback và phục hồi trạng thái connection. Không mở connection mới giữa một chuỗi thao tác rồi tưởng chúng còn cùng transaction.

`DatasetLoadService` dùng transaction-scoped advisory lock để hai task cùng ý định không đồng thời vượt qua bước “chưa có record”. Lock này dành cho cùng user/operation/key, không phải khóa toàn server. Các unique constraint và kiểm tra quyền vẫn cần thiết.

#### 5.5. Idempotency: server đã lưu nhưng client chưa nhận được kết quả

Tình huống điển hình: client gửi `DATASET_CREATE`, server commit thành công, mạng đứt trước khi response đến client. Client thấy lỗi mạng nhưng DB đã có dataset. Nếu bấm gửi lại với một key mới ngay, có thể tạo dataset thứ hai.

Cơ chế hiện tại cho create/update/load:

1. Client mang một `idempotencyKey` cho cùng ý định; mỗi lần RPC vẫn có `requestId` để ghép response.
2. Server tính digest payload đã chuẩn hóa. Cùng user + operation + key và cùng digest thì có thể trả lại snapshot đã lưu, không thực hiện hiệu ứng lần nữa.
3. Cùng key nhưng payload khác bị `CONFLICT`; không được lấy key cũ cho ý định mới.
4. Record có TTL 24 giờ. Khi phát hiện key hết hạn, service từ chối reuse theo kiểm tra hiện có; TTL không đồng nghĩa được phép retry vô hạn hay tự động đổi key cho một kết quả chưa rõ.
5. Với cached load, service còn kiểm tra quyền và sự tồn tại **hiện tại**: dataset đã bị xóa/chuyển private không được đọc lại chỉ vì trước đó từng truy cập được.

Đây là chống lặp cho các thao tác đã triển khai, không phải tuyên bố mạng có giao hàng “exactly once”. `DATASET_DELETE` và `DATASET_SET_VISIBILITY` không đi qua cùng cơ chế key này; xem DTO/service cụ thể thay vì áp một quy tắc cho mọi lệnh ghi.

**Timeout hay cancel không đảo ngược một transaction đã commit.** Trước khi quyết định retry, phân biệt “chắc chắn thất bại” và “chưa biết kết quả”. Giữ cùng key/payload cho cùng ý định theo hợp đồng; khi có conflict hoặc hết hạn cần đối chiếu trạng thái rồi quyết định, không tạo ý định mới một cách mù quáng.

#### 5.6. Optimistic locking: hai người cùng sửa một dataset

Ví dụ A và B cùng lấy version 3. A update thành công → version 4. B gửi update dựa trên version 3 thì phải nhận `CONFLICT`, thay vì âm thầm ghi đè A.

`DatasetRepository` kiểm tra quyền sở hữu rồi thực hiện cập nhật có điều kiện, về ý tưởng:

```sql
UPDATE datasets
SET ..., version = version + 1
WHERE id = ? AND version = ?;
```

Cập nhật không trúng version thì service/repository báo xung đột theo luồng hiện có. Client cần reload, cho người dùng đối chiếu và gửi lại với version mới nếu còn muốn sửa. Đừng chỉ thay version trong request rồi tự gửi lại dữ liệu cũ: như vậy vẫn có thể ghi đè thay đổi của người khác về mặt ý nghĩa.

Phân biệt: **version ngăn sửa từ bản cũ; idempotency key ngăn cùng ý định bị thực hiện lặp; transaction giữ nhiều bước ghi nhất quán**. Cả ba giải quyết các lỗi khác nhau.

#### 5.7. Migration và quyền DB

SQL V1 nằm trong `server/src/main/resources/db/migration/`; `DatabaseMigrator` quản lý version/checksum/lịch sử. Role `algovisual_migrator` chạy DDL, role `algovisual_app` dùng lúc server chạy và được cấp DML. Tài khoản DB khác tài khoản GUI trong bảng `users`.

Không sửa V1 đã apply hoặc sửa history để né checksum mismatch. Khi cần đổi schema, đọc quy ước migrator và thêm migration version tiếp theo. `ServerApp` kiểm tra kết nối DB nhưng không thay cho bước chạy migration.

**Test để đọc:** `PostgresIntegrationTest`, `OwnerPersistenceIntegrationTest`, `ServerDatasetTcpIntegrationTest`, `PostgresAuthIntegrationTest`. Chú ý test TCP kiểm tra cả đường mạng/nghiệp vụ, còn test repository đi sâu transaction, quyền và dữ liệu. Cần PostgreSQL/cấu hình đúng để chạy nhóm integration này.

### 6. Buổi thực hành tiếp nhận: lần ba luồng thật

#### Luồng A — PING để nối các tầng

Đặt breakpoint ở `ClientAsyncTransport.executeSingleRpc()`, `EncryptedChannel.write()/read()`, `ServerConnectionHandler.run()` và `OperationDispatcher.dispatch()`. Theo `RequestEnvelope.of(PING, ...)` → encode → encrypt/frame → đọc/giải mã → dispatcher → `PingResponseDto.ready()` → decode response.

Quan sát request ID, operation, trạng thái lifecycle và các thread; tránh in secret ra log. PING READY chứng minh đường ứng dụng này trả lời được, **chưa chứng minh login, migration hay query dataset khỏe**.

#### Luồng B — Login rồi chạy thuật toán

Theo coordinator gọi login → transport → `AuthHandlers` → `AuthService` → `UserRepository`/password hasher → bind principal. Sau đó theo `RemoteAlgorithmClient` hoặc remote service tương ứng → `AlgorithmHandlers` → `AlgorithmService` → engine trong `algorithm-core` → mapping DTO → response → controller render.

Tự trả lời: validator nào nằm ở server, khi nào principal được gắn, tính toán chạy thread nào và UI cập nhật thread nào? Lưu ý basic solve/schedule có thể chạy ở Trial; chọn compare/trace nếu muốn quan sát auth gate từ chối khi chưa login.

#### Luồng C — Create rồi load dataset

Theo `RemoteDatasetClient` → `DatasetHandlers` → `DatasetService` → `DatasetLoadService` → repository → transaction. Ghi lại key, digest, dataset version, điểm commit. Đọc test retry/concurrency trước khi tự làm thí nghiệm mạng đứt; không phá DB đang dùng để demo.

Khi cần tra nhanh source từ root:

```powershell
rg -n 'DATASET_CREATE|DATASET_LOAD' protocol/src/main/java server/src/main/java client/src/main/java
rg -n 'tryBeginTerminalResponse|compute_deadline_ms' server/src/main/java config/server.properties.example
rg -n 'currentEpoch|sessionGeneration' protocol/src/main/java client/src/main/java
```

### 7. Kiểm tra mức sẵn sàng nhận việc

Trước khi sửa chức năng mạng đầu tiên, em nên trả lời được:

- Một request từ nút bấm đi qua những lớp nào và kết quả được đưa về UI ra sao?
- Vì sao `read()` một lần chưa đủ, và length được kiểm tra ở đâu?
- Tám kết nối, bốn compute worker và bốn DB connection là ba giới hạn khác nhau thế nào?
- Có nhiều client thì phần nào đồng thời, phần nào vẫn tuần tự?
- Ai thắng khi worker và watchdog cùng muốn trả kết quả? Task cũ có được xóa lifecycle mới không?
- Pin, session ID, request ID, sequence, principal và idempotency key khác nhau ở đâu?
- Khi reconnect, vì sao phải có khóa mới và phải login lại?
- Nếu timeout sau commit, làm sao tránh lưu trùng? Nếu hai người cùng sửa version cũ thì sao?
- Muốn thêm field/operation, cần rà DTO, codec/schema, dispatcher/handler, adapter client, quyền và test nào?

Khi nhận một thay đổi, em hãy ghi trước call chain và quy tắc cần giữ, sửa tại module sở hữu trách nhiệm rồi chạy test liên quan. Ví dụ đổi framing phải xem `FramingTest`; đổi lifecycle phải xem test deadline/admission; đổi dataset phải xem test TCP và PostgreSQL. Lệnh toàn bộ là `.\mvn.cmd test`, cần DB và desktop cho các nhóm tương ứng; không chạy hai Maven reactor song song. Tài liệu này được kiểm tra bằng đối chiếu source, không phải báo cáo rằng toàn bộ test đã được chạy lại.

Tài liệu tra cứu tiếp: [README](README.md), [Bàn giao](docs/BAN_GIAO.md), [Cài đặt và chạy](docs/CAI_DAT_VA_CHAY.md), [Giao thức v1](docs/backend/PROTOCOL_V1.md), [Schema operation](docs/backend/OPERATION_SCHEMAS.md), [Kiểm chứng](docs/KIEM_CHUNG.md). Khi tài liệu/comment khác source, lần tới enum, codec, handler và test hiện tại để xác định hành vi thực tế rồi cập nhật tài liệu cùng thay đổi.
