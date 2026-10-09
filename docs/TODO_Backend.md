# TODO_Backend — Hoàn thiện backend client–server

Ngày lập: 2026-10-07. Trạng thái: **IN_PROGRESS — BE-00 đến BE-03 đã review; BE-04 đang triển khai**.

## 1. Mục tiêu và phạm vi

Hoàn thiện các chức năng và yêu cầu kỹ thuật của đồ án Java: client JavaFX giao tiếp với server qua socket TCP, server đa luồng, mã hóa lai RSA/AES, tài khoản và kho dữ liệu PostgreSQL, kiểm tra dữ liệu và tính toán tập trung ở server. Giữ nguyên các giao diện đã được người dùng chấp nhận, bao gồm animation, Compare và simulation.

**Chỉ triển khai và kiểm thử local trong đợt này.** Server và client chạy thành các tiến trình riêng trên cùng máy. Chưa deploy, chưa VPS, chưa cấu hình LAN/Internet, firewall, DNS hoặc PostgreSQL truy cập từ xa. Yêu cầu chạy trên hai máy của đề được ghi nhận là bước nghiệm thu sau; không được tuyên bố đã hoàn thành yêu cầu đó bằng kiểm thử localhost.

Người dùng đã xác nhận: **arrival >= 0**, do đó `arrival = 0` hợp lệ. Không đổi dữ liệu mẫu sang arrival > 0.

### Nguyên tắc bắt buộc cho agent thực thi

- Đọc AGENTS.md nếu có, các tài liệu hiện hữu và mã liên quan trước khi sửa. Không reset hoặc ghi đè các thay đổi GUI đang có.
- Thực hiện theo thứ tự phụ thuộc BE-00 → BE-11. Mỗi bước phải có kết quả kiểm tra và báo cáo thực tế trước khi đánh dấu hoàn thành.
- Toàn bộ validation nghiệp vụ, thuật toán, so sánh và sinh trace nằm ở server. Client được parse/chuyển đổi định dạng, bố trí hình, phát lại trace, xuất ảnh/CSV và hướng dẫn nhập liệu.
- Không dùng engine local làm fallback khi mất kết nối. Không thay PostgreSQL bằng bộ nhớ rồi báo rằng persistence đã đạt.
- Không lưu mật khẩu, khóa riêng hoặc cấu hình bí mật vào Git; không yêu cầu người dùng gửi mật khẩu qua chat.
- Không mở rộng sang thiết kế lại GUI, thuật toán mới, animation mới hoặc load test quy mô lớn.
- Nếu thiếu thông tin kết nối DB: vẫn làm phần độc lập, ghi rõ phần integration bị chặn; không ghi PASS cho test bị skip.
- Khi gián đoạn, cập nhật checklist và checkpoint gồm bước đang làm, file đã sửa, lệnh kiểm tra, lỗi và việc tiếp theo.

## 2. Hiện trạng cần đối chiếu trước coding

Tham khảo [kiểm tra môi trường](NETWORK_ENVIRONMENT_CHECK.md) và [hướng dẫn setup](SETUP_NetworkBackend.md).

- Java/Javac 17.0.12, Maven 3.9.11, PostgreSQL 18 đã có; dịch vụ PostgreSQL local nhận kết nối ở 5432.
- Chưa xác minh kết nối JDBC có xác thực vì agent chưa có credential DB. pgAdmin mở được không đồng nghĩa ứng dụng đã kết nối được.
- `mvn.cmd` hiện trỏ đến Maven của NetBeans, không phải Maven Wrapper độc lập. Cần chuẩn hóa cách build.
- RAM máy khoảng 8 GB, lượng trống lúc audit thấp. Chạy test tuần tự; không mở nhiều JavaFX/JVM cùng lúc khi không cần.
- Project hiện là một Maven module có JavaFX và Gson. `AlgorithmClient` có Run Graph/CPU nhưng chưa bao phủ Compare/Trace/Auth/Dataset.
- `DemoAlgorithmAdapter` chạy engine local. `CpuController` còn gọi dịch vụ Compare và engine sinh trace trực tiếp; `GraphSimulationModalController` còn dùng provider local. Chỉ thay adapter là chưa đủ.
- `GraphResponse` có kết quả nội bộ transient phục vụ render: phải thiết kế DTO mạng đầy đủ, không dựa vào transient để truyền dữ liệu.
- Tài khoản và dữ liệu mẫu hiện có phần xử lý local/stub. `User` có trường password; phải loại mật khẩu khỏi model gửi về client.
- Giữ các thay đổi đã hoàn thành về navigation, sidebar, login và chuyển cảnh login/logout; mọi thao tác mạng phải tránh chặn JavaFX Application Thread.

Các tên lớp và giới hạn dưới đây là điểm xuất phát từ audit, không thay thế việc đọc code hiện tại. Ghi lại khác biệt nếu code đã thay đổi.

## 3. Kiến trúc đích

Chuyển sang Maven multi-module để ranh giới tính toán được kiểm tra bằng dependency:

| Module | Trách nhiệm | Phụ thuộc production |
|---|---|---|
| `protocol` | DTO request/response, enum, framing, dữ liệu trace dùng chung | Không JavaFX, không DB, không engine |
| `algorithm-core` | Validation nghiệp vụ, Graph/CPU engine, Compare, sinh trace | protocol nếu cần; không JavaFX |
| `server` | TCP, phiên mã hóa, dispatcher, auth, repository PostgreSQL, gọi core | protocol, algorithm-core |
| `client` | JavaFX, remote service, nhập liệu, render và phát lại trace | protocol; **không algorithm-core** |

Root POM là aggregator. Giữ package/FXML/resource khi có thể để giảm rủi ro. DTO trace và trạng thái phát lại thuần dữ liệu có thể ở protocol; vòng lặp thuật toán và quyết định lập lịch không được chuyển theo sang client. Test client có thể sử dụng fixture độc lập, nhưng không đưa core vào production classpath.

Server phải chạy headless bằng Java 17, không khởi tạo JavaFX Toolkit. Có entrypoint và cấu hình riêng cho server/client. Chuẩn hóa Maven Wrapper thật hoặc hướng dẫn Maven trên PATH; không phụ thuộc đường dẫn NetBeans của một máy.

## 4. Hợp đồng TCP v1

### 4.1 Framing và envelope

- Dùng socket TCP, prefix chiều dài 4 byte big-endian, đọc đủ bằng `readFully` hoặc tương đương. Một lần `read/write` không tương ứng một thông điệp.
- Không Java Object Serialization, không HTTP giả lập, không UDP trong phạm vi này.
- Handshake tối đa 32 KiB/frame; request mã hóa tối đa 4 MiB/frame; response mã hóa tối đa 16 MiB/frame. Từ chối trước khi cấp phát nếu độ dài âm, zero không hợp lệ hoặc vượt giới hạn.
- Giữ giới hạn file nhập liệu hiện tại 2 MiB. Giới hạn frame là giới hạn độc lập, không nới lỏng giới hạn nhập liệu.
- JSON UTF-8: giới hạn nesting 64; từ chối JSON lỗi, duplicate key, trailing content, NaN/Infinity, số nguyên bị tràn/phân số và trường sai kiểu. Chốt whitelist trường cho từng operation v1.
- Request: `version`, `requestId` UUID, `operation`, `payload`. Response: `version`, `requestId`, `ok`, `data` hoặc `error`.
- Error gồm `code`, thông báo dễ hiểu, diagnostics theo field nếu có, `retryable`. Không trả stacktrace, SQL, mật khẩu, hash hay khóa.
- Response trace quá lớn phải trả RESOURCE_LIMIT rõ ràng, không trả trace cắt dở với trạng thái COMPLETE. Giới hạn cả quá trình tạo/serialize response.

### 4.2 Operations

| Nhóm | Operations | Quy tắc |
|---|---|---|
| Kết nối | `PING` | Chỉ sau handshake mã hóa; chưa cần login |
| Tài khoản | `AUTH_REGISTER`, `AUTH_LOGIN` | Cho phép chưa đăng nhập, có rate limit |
| Phiên/profile | `AUTH_ME`, `AUTH_LOGOUT`, `PROFILE_UPDATE`, `PASSWORD_CHANGE` | Cần principal hợp lệ |
| Kiểm tra | `GRAPH_VALIDATE`, `CPU_VALIDATE` | Validation nghiệp vụ tại server |
| Kết quả | `GRAPH_SOLVE`, `CPU_SCHEDULE`, `CPU_COMPARE` | Compare đủ 6 thuật toán trên cùng snapshot |
| Simulation | `GRAPH_TRACE`, `CPU_TRACE` | Server sinh trace; client phát lại |
| Kho dữ liệu | `DATASET_LIST`, `GET`, `LOAD`, `CREATE`, `UPDATE`, `DELETE`, `SET_VISIBILITY` | Quyền private/public/owner; mô tả DTO riêng từng operation |

Các operation ngoài allowlist chưa đăng nhập phải bị UNAUTHENTICATED. Không tin userId/ownerId do client khai báo; lấy danh tính từ phiên server.

`GET` dùng xem trước không tăng lượt dùng. `LOAD` là thao tác người dùng nạp dataset và tăng lượt dùng trong transaction. LOAD/CREATE/UPDATE phải có idempotency key để retry không tạo dữ liệu hoặc tăng lượt dùng lần hai. UPDATE dùng version để báo CONFLICT khi có thay đổi đồng thời. Không tự retry thao tác ghi nếu chưa bảo đảm idempotency.

### 4.3 Phiên, timeout và hủy

- Mỗi connection có phiên mã hóa và principal riêng. v1 dùng một request đang chờ trên mỗi connection, queue client có giới hạn; không để nhiều worker cùng đọc một socket.
- Mặc định: server bind `127.0.0.1:5050`, DB `127.0.0.1:5432`; connect 3 giây, handshake 5 giây, chờ response 30 giây, compute deadline 10 giây, phiên đăng nhập idle 10 phút. Cho phép cấu hình có validation.
- Reconnect sinh khóa mới và yêu cầu đăng nhập lại; không lưu mật khẩu để tự đăng nhập âm thầm.
- Logout/ngắt connection hết hiệu lực principal. Nếu đang chờ RPC, đóng socket ở background để hủy, không đợi hết timeout mới chuyển cảnh.
- Dùng generation/request identity để response cũ không cập nhật view đã đóng. Hủy phiên cũ không được đóng nhầm connection mới.
- Mã lỗi tối thiểu: BAD_REQUEST, UNSUPPORTED_VERSION, UNKNOWN_OPERATION, VALIDATION_FAILED, UNAUTHENTICATED, INVALID_CREDENTIALS, USERNAME_TAKEN, FORBIDDEN, NOT_FOUND, CONFLICT, RESOURCE_LIMIT, SERVER_BUSY, TIMEOUT, DATABASE_UNAVAILABLE, INTERNAL_ERROR.

## 5. Mã hóa lai và bảo vệ mật khẩu

### 5.1 RSA/AES cho kênh truyền

- RSA 3072 bit, OAEP SHA-256 với MGF1 SHA-256 được chỉ định bằng `OAEPParameterSpec`; không dựa vào default provider khác nhau.
- AES-256/GCM/NoPadding, authentication tag 128 bit. Mọi randomness lấy từ SecureRandom.
- Server có cặp RSA bền vững lưu ngoài Git. Client tin public key/fingerprint SHA-256 của DER qua cấu hình local đáng tin cậy; thiếu hoặc sai pin thì fail closed. Không tự tin key nhận từ cùng connection chưa xác thực.
- Handshake: server gửi version/public key/server nonce; client kiểm tra pin, sinh hai AES key độc lập cho hai chiều và nonce prefix, RSA-wrap vật liệu phiên kèm client/server nonce. Kiểm tra kích thước plaintext RSA phù hợp.
- Hai bên trao đổi FINISHED/ACK mã hóa để xác nhận transcript/nonce trước khi cho phép auth hoặc RPC.
- Nonce GCM 96 bit: prefix 32 bit ngẫu nhiên theo chiều/phiên + sequence 64 bit tăng đơn điệu. AAD chứa version, chiều, sequence và session/transcript identity. Kiểm tra sequence đúng tiếp theo, từ chối replay; không wrap counter hoặc tái dùng nonce/key.
- Reconnect luôn tạo key mới; không có AES key toàn cục dùng chung nhiều client. Không dùng ECB, IV cố định, CBC thiếu xác thực hoặc gửi credential plaintext.
- Tag lỗi, replay, transcript lỗi hoặc RSA unwrap lỗi phải đóng phiên, không thực thi handler; thông báo/log không tiết lộ chi tiết giải mã.

Đây là giao thức phục vụ yêu cầu RSA/AES của đồ án, không tuyên bố tương đương một triển khai TLS đã được kiểm toán. Đối chiếu thuật toán/provider Java 17 tại [Oracle JDK security providers](https://docs.oracle.com/en/java/javase/17/security/oracle-providers.html).

### 5.2 Password hashing và tài khoản

- Dùng `PBKDF2WithHmacSHA256`, mặc định 600.000 iterations, salt ngẫu nhiên tối thiểu 16 byte, derived hash 32 byte; lưu algorithm/iterations/salt/hash, so sánh constant-time. Mức iterations dựa trên [OWASP Password Storage](https://cheatsheetseries.owasp.org/cheatsheets/Password_Storage_Cheat_Sheet.html); đo thời gian trên máy và giới hạn concurrency thay vì âm thầm giảm độ mạnh.
- Password 8–128 ký tự cho tài khoản mới; không truncate. Username 3–32 ký tự ASCII chữ/số/`.`/`_`/`-`, normalize Locale.ROOT và unique. Họ tên 1–100 ký tự; ngày sinh nếu có phải hợp lệ và không tương lai; giới tính theo enum hiện hữu.
- Profile DTO tuyệt đối không có password/hash/salt. Sửa model và luồng cập nhật tài khoản hiện còn password local.
- Password change kiểm tra mật khẩu hiện tại, tạo salt mới, lưu transaction; xác định chính sách hết hiệu lực các phiên khác và test chính sách đó.
- Login báo lỗi chung cho sai username/password. Rate limit login/register/handshake có giới hạn bộ nhớ và thời gian hết hạn.
- Tài khoản `demo/demo123` không được hardcode production. Seed demo chỉ opt-in, password qua cấu hình local đáp ứng policy. Bỏ autofill/banner credential cũ nếu seed không được bật.

## 6. Server đa luồng và PostgreSQL

### 6.1 Server

- Tách accept loop, xử lý I/O connection và compute executor. Mặc định tối đa 8 connection handler, compute pool 4 worker (cấu hình 2 khi RAM thấp), queue compute 16, DB pool 4.
- Socket đang idle không giữ worker compute. Admission và queue đầy trả lỗi/đóng hợp lệ, không tạo thread vô hạn.
- Mỗi request có state riêng; không chia sẻ mutable engine/trace recorder/process queue giữa client.
- Deadline/cancel phải được kiểm tra trong vòng lặp thuật toán. `Future.cancel` đơn thuần không chứng minh compute đã dừng.
- Shutdown đóng socket, stream, future, executor và DB pool; cổng được giải phóng, không rò thread sau logout hoặc restart.
- Log requestId/operation/duration/result code; không log payload auth, khóa, mật khẩu hoặc dữ liệu nhạy cảm.

### 6.2 Database và cấu hình

- PostgreSQL database đề xuất `algovisual`; runtime role `algovisual_app` quyền tối thiểu. Tách quyền bootstrap/migration khỏi runtime; không dùng superuser postgres khi chạy ứng dụng.
- Credential qua environment hoặc file local được gitignore. `.env.example`/config mẫu chỉ chứa placeholder, không có bí mật thật.
- Không ghi đè database có sẵn, sửa pg_hba.conf, mở port DB ra ngoài hoặc thay đổi firewall trong task này.
- Migration có version, transaction phù hợp và hướng dẫn chạy lại an toàn. Prepared statement cho mọi dữ liệu người dùng.
- Bảng `users`: UUID, username chuẩn hóa unique, password algorithm/iterations/salt/hash, profile, timestamps.
- Bảng `datasets`: UUID, owner FK (seed hệ thống có thể null), type GRAPH/CPU, title/description, visibility PRIVATE/PUBLIC, canonical JSONB, metadata query/config JSONB, version, usage_count, timestamps.
- Bảng `dataset_load_events`: user/dataset/idempotency key unique. Insert event và tăng counter chung transaction; retry không tăng lần hai.
- Bảng/cơ chế idempotency cho mutation lưu kết quả tối thiểu có retention; không lưu payload password trong đó.
- Owner được sửa/xóa/share dataset của mình; public cho người khác đọc/nạp, không được sửa. Seed hệ thống readonly. Admin toàn năng không cần bổ sung khi đề không yêu cầu.
- Dataset phải được validation tại server khi lưu và nạp; persist qua restart. Metadata lưu đủ source/destination/directed hoặc thuật toán/quantum/MLFQ để nạp đúng cấu hình.

## 7. Nghiệp vụ phải giữ đúng

### Graph

- Endpoint public yêu cầu ít nhất 10 đỉnh, ID duy nhất, cạnh trỏ đến đỉnh có thật, trọng số nguyên không âm, source/destination tồn tại, không đỉnh cô lập.
- Không tự thêm yêu cầu toàn đồ thị liên thông: đồ thị không có đỉnh cô lập vẫn có thể không có đường source→destination. Trả NO_PATH rõ ràng.
- Chốt cách tính cô lập khi chỉ có self-loop theo validator hiện tại và ghi test; không thay đổi ngầm semantics.
- Trả đầy đủ nodes/edges/mode/path/edge IDs/cost/status để client dựng hình; giữ cạnh song song và hướng cạnh. Source = destination có cost 0.
- Kiểm tra null, sai kiểu, overflow trước khi gọi engine; không để Gson cast hoặc validator gây NPE lộ ra ngoài.
- Giữ directed/undirected, thuật toán hiện hữu và tính đúng đường đi. Dữ liệu mặc định hiện có 12 đỉnh/18 cạnh, A→L cost 15: xác minh lại bằng oracle trước dùng làm regression.
- Graph trace giữ budget hiện tại 40 đỉnh, 120 cạnh, 2.000 frame; kết hợp giới hạn wire. Tính cost nội bộ checked long; nếu DTO int không chứa được phải báo lỗi rõ ràng, không wrap.

### CPU và Compare

- Tối thiểu 4 tiến trình ở endpoint public; name/ID hợp lệ và duy nhất, burst > 0, **arrival >= 0**, quantum > 0 cho RR; Priority có priority hợp lệ theo chế độ đang hỗ trợ.
- Hỗ trợ FCFS, SJF, Priority, RR, SRTF, MLFQ. Không thay đổi tie-break, preemption và chính sách MLFQ đã chốt trong TODO_ADV nếu không có lý do được ghi lại.
- Snapshot bao gồm toàn bộ processes, algorithm, priority mode, RR quantum, MLFQ q0/q1/q2/boost. Default hiện tại RR 3; MLFQ 2/4/8, boost 20: đối chiếu code trước dùng.
- Compare chạy đủ 6 thuật toán trên một bản dữ liệu bất biến; validate cả priority và cấu hình cần cho mọi thuật toán. Không đổi arrival, không dùng kết quả đang hiển thị của lần chạy khác.
- Trả waiting/turnaround/response/completion, averages, throughput, makespan và Gantt; thứ hạng/best/tie nhất quán với tiêu chí UI hiện hữu.
- Giữ budget core hiện tại: 1.000 processes, 2.000 segments, 50.000 events, timeline không vượt int. Endpoint tối thiểu 4 khác với core unit fixture có thể ít hơn.
- CPU trace giữ giới hạn hiện có: 10.000 frames, 100.000 operations, 200.000 checkpoint cells, 4.000.000 reason characters, đồng thời kiểm tra giới hạn response.

### GUI tích hợp mạng

- Login/register/profile/password/logout gọi server bất đồng bộ; chỉ vào workspace khi login thành công. Giữ animation chuyển cảnh đã được duyệt.
- Advanced input modal: parse/normalize ở client; validation nghiệp vụ và Apply phải dùng server. Giữ đồng đều nút, khoảng cách và isolation snapshot.
- Run/Compare/Simulation đều remote; simulation chỉ replay trace đã nhận, không chạy lại engine ở client.
- UI có trạng thái kết nối thật, endpoint cấu hình được, loading/error/retry rõ ràng. Thay nội dung API contract HTTP giả bằng TCP operations thật.
- Navigation/logout/đóng popup phải hủy hoặc bỏ qua kết quả cũ; không chặn FX thread, không giữ view đã dispose bởi callback.
- Dataset UI có list/filter/pagination, xem trước, nạp, lưu, sửa, xóa, share/unshare và lượt dùng thật. Nạp cập nhật input/config; không tự chạy thuật toán trừ khi nút người dùng có ý nghĩa đó.
- Xuất PNG/CSV từ kết quả đã nhận vẫn là trách nhiệm client.

## 8. Roadmap thực thi

### BE-00 — Chốt baseline và hợp đồng

Phụ thuộc: không. Phạm vi: docs, audit, ignore/config mẫu; chưa đổi nghiệp vụ.

- [x] Đọc repository instructions; ghi git status, baseline build và các runner đang dùng, tránh thay đổi có sẵn.
- [x] Lập bản đồ tất cả call local: Run, Compare, Trace, validation, auth/profile, dataset và trạng thái API.
- [x] Chốt DTO/schema, enum, limits, error và semantics idempotency; xác nhận arrival >= 0 trong test plan.
- [x] Thêm ignore secrets/build outputs thích hợp; không ignore source, migration hoặc fixture cần review.
- [x] Ghi cách cung cấp DB credential local, không đọc trộm credential pgAdmin; xác định gate JDBC còn thiếu.

Gate: hợp đồng đủ để triển khai, baseline có bằng chứng, không tự nhận backend đã hoạt động.

### BE-01 — Tách module và build độc lập

Phụ thuộc BE-00. Phạm vi: POM, di chuyển source/resource, entrypoints, build scripts.

- [x] Tạo protocol/core/server/client theo sơ đồ; giữ nguyên hành vi GUI.
- [x] Tách DTO/replay data khỏi engine; chuẩn bị GraphResponse transient cho wire DTO ở BE-02.
- [x] Server chạy headless; client production dependency tree không chứa engine/core.
- [x] Chuẩn hóa portable Maven và hướng dẫn Java 17, lệnh build/run mỗi tiến trình.
- [x] Di chuyển test/runner đúng module; JUnit được phát hiện thật thay vì build thành công với 0 test.

Gate: build toàn bộ, server không cần JavaFX, GUI baseline mở được; lưu dependency tree.

### BE-02 — DTO, codec và framing

Phụ thuộc BE-01. Phạm vi protocol và test.

- [x] DTO đầy đủ Graph/CPU/Compare/Trace/Auth/Dataset; tách profile khỏi secrets.
- [x] Codec strict schema và framing giới hạn cấp phát; mapper domain↔wire không mất edge ID/checkpoint.
- [x] Test split frame, nhiều frame liên tiếp, EOF giữa frame, độ dài sai, JSON lỗi/null/type/duplicate/overflow và version sai.

Gate: round-trip fixture và test âm PASS; chưa giả lập rằng codec plaintext là mã hóa hoàn chỉnh.

### BE-03 — Handshake và encrypted channel

Phụ thuộc BE-02. Phạm vi crypto, key/config tooling và test.

- [x] RSA persistent key, trusted client pin, OAEP parameters, directional AES keys, GCM nonce/AAD/sequence.
- [x] FINISHED/ACK xác nhận handshake; thời hạn, cleanup và giới hạn frame handshake.
- [x] Test pin sai/thiếu, modified ciphertext/tag/header, replay/out-of-order, handshake sai và reconnect khóa mới.
- [x] Kiểm tra hai connection không dùng chung session key; logs không chứa key/credential.

Gate: tamper không tới handler; auth chỉ được gửi sau encrypted handshake.

### BE-04 — Server đa luồng và dispatcher

Phụ thuộc BE-03. Phạm vi server infrastructure.

- [x] Accept/I/O/compute tách biệt, admission/queue bounded, deadline và shutdown.
- [x] Dispatcher allowlist, principal per connection, error mapping, requestId correlation và PING thật.
- [x] Client transport tuần tự có queue bounded, reconnect/cancel/generation an toàn.
- [x] Test ít nhất 3 socket client cùng hoạt động; một client gửi sai/ngắt không phá client khác.

Gate: chạy tiến trình server riêng, nhiều client độc lập, cổng/thread được giải phóng khi shutdown.

### BE-05 — JDBC, migration và repository

Phụ thuộc BE-04 và credential PostgreSQL local. Phạm vi server persistence/config/scripts.

- [x] Bootstrap database/role an toàn, migration versioned, JDBC driver và pool.
- [x] Repository users/datasets/load events/idempotency, prepared SQL và transaction.
- [x] Test DB thực cho unique username, CRUD, rollback, optimistic conflict, LOAD retry và persist restart.
- [x] Test dùng database/schema riêng; cleanup chỉ tài nguyên test đã tạo, không drop DB của người dùng.

Gate: JDBC xác thực được và integration PostgreSQL PASS. Nếu thiếu credential, giữ bước chưa hoàn thành, không thay bằng fake DB.

### BE-06 — Auth, phiên và profile

Phụ thuộc BE-05. Phạm vi server auth + protocol model liên quan.

- [x] Register/login/hash/salt/rate limit, AUTH_ME/logout/idle expiry.
- [x] Profile và password change với validation/quyền; xác định invalidation phiên.
- [x] Loại plaintext password khỏi response/log/model client; seed demo opt-in.
- [x] Test hai user cùng password khác salt/hash, login sai, username trùng đồng thời, restart và quyền phiên.

Gate: tài khoản persist; không có password plaintext trong DB hoặc response; unauthenticated không chạy nghiệp vụ.

### BE-07 — Validation, Run, Compare và Trace ở server

Phụ thuộc BE-06. Phạm vi handlers/core/mappers/test.

- [x] GRAPH/CPU_VALIDATE và toàn bộ Run/Compare/Trace handlers gọi core trên server.
- [x] Validate null/type/constraints, arrival 0 hợp lệ, arrival âm bị từ chối, budgets và overflow.
- [x] Compare đủ 6 thuật toán cùng snapshot, response metrics/Gantt/ranking đúng.
- [x] Trace giữ semantics frame/checkpoint/reason, giới hạn serialization và cancellation thật.
- [x] Chứng minh kết quả mạng nhất quán với oracle/fixture độc lập, không chỉ so hai code path cùng engine.

Gate: các operation trả dữ liệu đúng qua encrypted TCP; lỗi input không crash server.

### BE-08 — Thay luồng GUI bằng remote services

Phụ thuộc BE-07. Phạm vi client controllers/services/config; giữ layout.

- [x] Remote auth/profile và chuyển cảnh, endpoint/status/error thật.
- [x] Run, Compare, Graph/CPU simulation và validation modal dùng RPC; bỏ production local adapter/engine call.
- [x] Callback theo lifecycle; cancel/logout/navigation không freeze, không apply response cũ.
- [x] Giữ export, animation/replay, các tham số và popup đã duyệt.
- [x] Tắt server: client báo mất kết nối, tuyệt đối không tạo kết quả mới bằng fallback local.

Gate: dependency/static search và hành vi server-off đều xác nhận client không tính thuật toán.

### BE-09 — Kho dữ liệu và quyền chia sẻ

Phụ thuộc BE-08. Phạm vi client Dataset UI + server handlers.

- [x] Thay card/stub bằng LIST/GET/LOAD thật có pagination/filter.
- [x] Save/update/delete/share/unshare theo owner; public của người khác chỉ đọc/nạp.
- [x] Metadata đủ để nạp Graph/CPU và cấu hình; canonical payload validate server.
- [x] LOAD tăng lượt dùng đúng một lần cho mỗi hành động với retry cùng key; GET không tăng.
- [x] Test hai tài khoản: private bị chặn, public nạp được, sửa/xóa trái quyền bị chặn, version conflict hiển thị rõ.

Gate: dữ liệu và lượt dùng tồn tại sau server restart; UI không còn alert giả báo đã lưu.

### BE-10 — Review và integration local

Phụ thuộc BE-09. Phạm vi tests/fixes trong roadmap.

- [x] Chạy unit/integration thực và GUI smoke ở mức nhỏ đến medium.
- [x] 3 client socket đồng thời, session/key/principal/response không lẫn; một request lỗi không ảnh hưởng các request khác.
- [x] Kiểm thử DB down, server down/restart, timeout, malformed frame, tamper và reconnect cần login lại.
- [x] Kiểm thử chậm mạng trong test: FX vẫn phản hồi; đóng modal/logout bỏ response cũ và cleanup worker.
- [x] Review secrets, SQL parameterization, protocol bounds, ownership, password, dependency và engine cancellation.
- [x] Sửa lỗi, chạy lại đúng nhóm ảnh hưởng; không chạy stress/đồ thị phức tạp không cần thiết.

Gate: không còn lỗi nghiêm trọng của phạm vi local; báo cáo phân biệt PASS/FAIL/SKIP/BLOCKED và số test thực.

Follow-up **BE-05-FIX1 — DONE trong BE-10**: sửa mapping lỗi pool/SQL wrapper thiếu SQLState; regression SqlStateClassifierTest và proxy DB outage. Không sửa báo cáo lịch sử BE-05. Owner closeout: docs/backend/BE_10_OWNER_CLOSEOUT.md; kiểm thử độc lập399PASS.

### BE-11 — Tài liệu và bàn giao

Phụ thuộc BE-10. Phạm vi docs/config examples/run recipes.

- [x] README local: Java/Maven/PostgreSQL, bootstrap/migration, key/pin, config, run server rồi client, seed opt-in.
- [x] Tài liệu protocol/schema/error, kiến trúc, hashing/encryption và cách kiểm chứng không tính ở client.
- [x] Báo cáo nghiệm thu mapping yêu cầu thầy→bằng chứng; cập nhật checkpoint/checklist.
- [x] Ghi rõ LAN/hai máy/VPS chưa thực hiện; hướng triển khai sau chỉ là ghi chú, không cấu hình trong đợt này.

Gate: người khác có thể chạy lại local theo hướng dẫn; không có bí mật trong tài liệu hay commit.

## 9. Mức kiểm thử và bằng chứng

JUnit 5/Surefire phải báo số test thực, không coi `0 tests` là đạt. Runner JavaFX có main nếu vẫn dùng phải chạy riêng, ghi lệnh và assertion count; không coi test-compile là đã chạy runner. PostgreSQL integration phải chạy trên DB thật đã cấu hình; test skip không thay thế gate persistence.

Mức Graph demo/review **medium trở xuống**: khoảng 10–20 đỉnh, 12–40 cạnh cho integration; fixture core 2–8 đỉnh để chứng minh từng trường hợp được phép, nhưng endpoint public vẫn yêu cầu ít nhất 10. CPU khoảng 4–12 tiến trình để tính tay và demo. Không benchmark hàng nghìn client hoặc chạy toàn bộ tổ hợp lớn chỉ để tăng số test.

| Nhóm | Bằng chứng tối thiểu |
|---|---|
| Protocol | Partial read, frame liên tiếp, giới hạn, JSON sai, correlation đúng |
| Crypto | Key riêng mỗi phiên/chiều; pin, tag và replay sai bị từ chối trước handler |
| Auth | Hash/salt persist, không secrets response/log, logout/idle/reconnect đúng |
| Graph | Default cost xác minh, directed/undirected, NO_PATH, source=destination, zero weight, overflow, null, <10 đỉnh, cô lập |
| CPU | Cả 6 thuật toán có fixture tính tay; arrival=0 PASS, arrival<0 FAIL, burst/quantum sai FAIL; idle/preemption/tie-break |
| Compare/Trace | Cùng snapshot, đủ 6 rows; metrics/ranking đúng; checkpoint/replay đúng, budget/cancel rõ |
| DB/Dataset | Restart persist, owner/public/private, prepared SQL, retry LOAD không tăng hai lần, conflict/rollback |
| GUI | Login→Run→Compare→Simulation→Dataset→logout; loading không block FX; server-off không fallback |
| Đồng thời | 3 socket clients hoạt động độc lập; queue đầy/timeout và client lỗi được cô lập |

Báo cáo từng bước lưu ở `docs/backend/BE_nn_REPORT.md`, báo cáo tổng ở `docs/backend/BACKEND_REVIEW.md` khi thực thi. Ghi ngày, thay đổi, command, exit code, test count, kết quả và hạn chế. Những đường dẫn này là đầu ra cần tạo, chưa phải bằng chứng đã có.

## 10. Đối chiếu yêu cầu đồ án

| Yêu cầu | Bước thực hiện | Điều kiện nghiệm thu local |
|---|---|---|
| Java client–server qua socket | BE-01–04,08 | Hai tiến trình riêng giao tiếp TCP thật |
| Server đa luồng, nhiều client | BE-04,10 | 3 client đồng thời và state riêng |
| RSA trao khóa/AES nội dung, key riêng client | BE-03,10 | Handshake + tamper/key isolation tests |
| Mật khẩu hash | BE-05,06 | DB hash/salt, không plaintext |
| Kiểm tra đầu vào, xử lý lỗi | BE-02,07,10 | Input xấu trả lỗi, server tiếp tục phục vụ |
| Toàn bộ validation/tính toán ở server | BE-01,07,08 | Client không core dependency; server-off không có kết quả mới |
| Graph nhập/chuẩn hóa, đường đi/cost, vẽ/export | BE-07,08 | Ràng buộc public đúng, remote result đủ render |
| CPU inputs, 6 thuật toán, metrics/Gantt | BE-07,08 | Run/Compare đúng, arrival >= 0 |
| Animation từng bước | BE-07,08 | Server trace, client replay cho Graph và CPU |
| CSDL tài khoản, mẫu dùng chung, thống kê | BE-05,06,09 | Persistence, quyền chia sẻ và usage thật |
| GUI trực quan | BE-08–10 | Giữ giao diện được duyệt, không block FX |
| Client/server hai máy LAN/Internet | **Để sau theo yêu cầu người dùng** | Không tuyên bố đã đạt bằng localhost |
| VPS/Internet bonus | **Ngoài phạm vi** | Chưa deploy |

## 11. Definition of Done

- [x] Server/client build và chạy độc lập; server không JavaFX, client không engine production.
- [x] Encrypted TCP có pin, session key riêng, giới hạn và timeout.
- [x] Server đa luồng, bounded resources, cleanup và cancellation có bằng chứng.
- [x] PostgreSQL thực lưu tài khoản/dataset/usage qua restart, runtime role tối thiểu.
- [x] Password hash/salt; profile và logs không chứa credential.
- [x] Validation + Run + Compare + Trace Graph/CPU đều tại server; arrival >= 0.
- [x] Client remote giữ GUI/animation/export và phản hồi khi mạng chậm.
- [x] Dataset quyền private/public/owner và retry/idempotency đúng.
- [x] Tests nhỏ/medium PASS với số lượng thực; không có gate bắt buộc bị skip.
- [x] Docs và config mẫu đủ chạy lại local; không secrets trong Git.
- [x] Báo cáo rõ phần hai máy/deploy/VPS còn ngoài phạm vi.

## 12. Nhật ký tiến độ

| Bước | Trạng thái ban đầu | Bằng chứng khi hoàn thành |
|---|---|---|
| BE-00 | DONE — owner review 2026-10-07 | BE_00_REPORT.md + PROTOCOL_V1.md + OPERATION_SCHEMAS.md |
| BE-01 | DONE — owner review 2026-10-07 | Reactor 18 JUnit PASS; headless/dependency isolation; launcher invalid-option exit 1 |
| BE-02 | DONE — owner review 2026-10-07 | 56 protocol/70 reactor PASS; owner12 schema tests; lossless trace/Compare |
| BE-03 | DONE — owner reviewed | 132 JUnit PASS; RSA/AES, deadline, tamper, key publication/ACL verified |
| BE-04 | DONE — owner direct repair 2026-10-08 | 171 JUnit PASS; admission giữ tới delivery hoàn tất; TCP/process/cancel regressions |
| BE-05 | DONE — owner accepted | PostgreSQL thật; full reactor 226 tests PASS; cache exact numeric và timeout fail-closed |
| BE-06 | DONE — owner accepted | Full reactor 278 tests PASS; real PostgreSQL auth, encrypted TCP lifecycle, cancellation and rate limits |
| BE-07 | DONE | Owner accepted: two Antigravity loops plus user-authorized Codex wire-budget repair; independent full reactor 317 PASS |
| BE-08 | DONE | Owner accepted: 353 tests PASS; bounded cleanup, real engine cancellation, FX epoch guards. See backend/BE_08_OWNER_CLOSEOUT.md |
| BE-09 | DONE | Owner accepted: Codex repair; full381 PASS + final affected-client15 PASS. See backend/BE_09_OWNER_CLOSEOUT.md |
| BE-10 | DONE | Owner independent399PASS; BE_10_OWNER_CLOSEOUT.md |
| BE-11 | DONE | Owner local handoff: build/install, PostgreSQL V1 status, headless recipe; backend/BE_11_OWNER_CLOSEOUT.md |

Checkpoint khi dừng: ghi bước hiện tại, việc đã xong, việc còn lại, lỗi/blocker, file/lệnh liên quan và hành động tiếp theo. Chỉ đổi TODO thành DONE khi gate thực sự đạt; roadmap này không tự tạo lịch chạy hay tự xác nhận các test chưa thực hiện.
