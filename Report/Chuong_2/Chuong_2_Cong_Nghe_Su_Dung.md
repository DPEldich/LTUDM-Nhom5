# CHƯƠNG 2. CÔNG NGHỆ SỬ DỤNG

## 2.1. Giao thức giao vận

Trong kiến trúc phân tán của hệ thống **AlgoVisual**, toàn bộ quá trình giao tiếp giữa máy trạm (Client) và máy chủ (Server) được xây dựng **độc quyền trên nền tảng giao thức TCP (Transmission Control Protocol)** thông qua thư viện mạng chuẩn của Java (`java.net.Socket` và `java.net.ServerSocket`) tại cổng dịch vụ mặc định `5050`. Hệ thống **hoàn toàn không sử dụng giao thức UDP**.

### Lý do lựa chọn TCP và loại trừ UDP:

1. **Yêu cầu tuyệt đối về tính toàn vẹn dữ liệu (Data Integrity)**:
   - Các dữ liệu trao đổi giữa Client và Server mang tính cấu trúc cao: mô hình mạng đồ thị (danh sách đỉnh, tọa độ, danh sách cạnh có trọng số), tập tiến trình CPU (thời điểm đến, thời gian chạy, cấu hình đa hàng đợi MLFQ) và chuỗi dữ liệu JSON biểu diễn hợp đồng giao thức.
   - Đặc biệt, ở tầng bảo mật, toàn bộ tải tin được mã hóa bằng thuật toán khối đối xứng **AES-256-GCM**. Chế độ GCM yêu cầu dữ liệu giải mã phải nguyên vẹn từng byte kèm theo thẻ xác thực 128-bit (Authentication Tag). Nếu sử dụng UDP, hiện tượng mất gói tin (packet loss) hay sai lệch thứ tự truyền (out-of-order) sẽ ngay lập tức làm hỏng quá trình tính toán thẻ xác thực và phá vỡ cấu trúc cú pháp của bộ giải mã JSON.
   - TCP cung cấp cơ chế kiểm soát lỗi, tự động truyền lại gói tin bị mất và sắp xếp lại luồng byte đúng tuần tự tại tầng giao vận, bảo đảm thông điệp đến đích luôn chính xác 100%.

2. **Bản chất hướng kết nối và quản lý phiên làm việc (Connection-Oriented & Stateful Session)**:
   - Hệ thống vận hành theo mô hình phiên: danh tính người dùng (`UserPrincipal`) sau khi xác thực thành công sẽ được gắn kết chặt chẽ vào ngữ cảnh của kết nối (`ConnectionContext`) trong suốt vòng đời của Socket.
   - Quy trình bắt tay mã hóa lai (Hybrid Handshake) đòi hỏi 4 bước trao đổi tuần tự (Request Handshake 1, Response Handshake 1, Request Handshake 2, Response Handshake 2) để thống nhất khóa phiên. UDP vốn là giao thức phi kết nối (Connectionless), không duy trì trạng thái phiên và không đảm bảo việc nhận thông điệp, hoàn toàn không phù hợp cho các quy trình đàm phán bảo mật đa bước.

3. **Cơ chế kiểm soát luồng và chống nghẽn (Flow & Congestion Control)**:
   - Các gói tin kết quả mô phỏng (Simulation Trace) chứa hàng trăm khung hình trạng thái phục vụ tính năng phát lại từng bước, kích thước có thể lên tới vài megabyte. Cơ chế Sliding Window và kiểm soát tắc nghẽn của TCP giúp điều tiết tốc độ truyền dữ liệu phù hợp với băng thông mạng thực tế, ngăn ngừa hiện tượng tràn bộ đệm nhận của Client.

---

## 2.2. Mô hình xử lý đồng thời

Để đáp ứng năng lực phục vụ đồng thời cho nhiều máy trạm mà vẫn bảo vệ tài nguyên máy chủ trước nguy cơ cạn kiệt bộ nhớ hoặc quá tải bộ xử lý, hệ thống triển khai mô hình kiến trúc: **I/O Worker per Connection kết hợp Dedicated Compute ThreadPoolExecutor với hàng đợi có giới hạn (Bounded Queue)**.

```
                  ┌───────────────────────────────────────────────┐
                  │           Luồng Accept Loop chính             │
                  │             (ServerSocket.accept)             │
                  └───────────────────────┬───────────────────────┘
                                          │ Tạo kết nối
                                          ▼
                ┌───────────────────────────────────────────────────┐
                │        Nhóm luồng I/O mạng (1 luồng / socket)     │
                │     Đọc/ghi khung tin TCP, giải mã AES-256-GCM     │
                └─────────────────────────┬─────────────────────────┘
                                          │ Đẩy task nghiệp vụ
                                          ▼
                ┌───────────────────────────────────────────────────┐
                │       ServerComputePool (ThreadPoolExecutor)      │
                │   ┌───────────────────────────────────────────┐   │
                │   │  Hàng đợi có giới hạn (ArrayBlockingQueue)│   │
                │   └─────────────────────┬─────────────────────┘   │
                │                         ▼                         │
                │    Nhóm Worker Threads (Tính toán Graph, CPU, DB) │
                └───────────────────────────────────────────────────┘
```

### 1. Phân tầng kiến trúc luồng xử lý:
- **Tầng chấp nhận kết nối (Accept Loop)**: Một luồng đơn duy nhất chạy vòng lặp vô hạn `serverSocket.accept()` trong `AlgoVisualServer`, chịu trách nhiệm duy nhất là tiếp nhận kết nối TCP mới và khởi tạo phiên kết nối.
- **Tầng I/O mạng (Connection I/O Handler)**: Mỗi máy trạm sau khi kết nối sẽ được phục vụ bởi một luồng `ServerConnectionHandler` chạy chế độ đọc chặn (`blocking read`). Luồng này chuyên trách việc đọc khung tin tiền tố độ dài, giải mã mật mã AES-256-GCM, xác thực số thứ tự gói tin và chuyển đổi JSON thành DTO.
- **Tầng tính toán và xử lý nghiệp vụ (ServerComputePool)**: Thay vì để luồng I/O trực tiếp chạy các thuật toán nặng hoặc truy vấn cơ sở dữ liệu (điều sẽ làm tắc nghẽn việc đọc/ghi dữ liệu của kết nối), toàn bộ các tác vụ tính toán (Dijkstra, A\*, lập lịch CPU, trích xuất vết thực thi) và tương tác với PostgreSQL đều được đóng gói thành tác vụ (`Callable/Runnable`) và chuyển giao sang `ServerComputePool`.

### 2. Lý do lựa chọn mô hình ThreadPoolExecutor có hàng đợi giới hạn thay vì các phương án khác:
- **Không sử dụng mô hình "Mỗi Client một luồng cho toàn bộ tác vụ" (Thread-per-client)**:
  - Nếu một client gửi yêu cầu giải bài toán đồ thị quy mô lớn hoặc chạy mô phỏng MLFQ phức tạp, việc thực thi trực tiếp trên luồng kết nối sẽ chiếm dụng 100% tài nguyên CPU của luồng đó, làm tê liệt khả năng tiếp nhận các lệnh khẩn cấp khác (như lệnh PING, yêu cầu hủy bỏ hoặc đóng kết nối).
  - Nguy hiểm hơn, nếu số lượng máy trạm tăng cao (ví dụ 100 client), việc tạo 100 luồng đồng thời chạy thuật toán nặng sẽ gây ra hiện tượng nghẽn chuyển ngữ cảnh (Context Switching Overhead) và cạn kiệt bộ nhớ JVM.
- **Không sử dụng thuần túy Java NIO Non-blocking Selector**:
  - Mặc dù Java NIO rất mạnh trong việc duy trì hàng chục ngàn kết nối rỗi (idle connections), nhưng việc cài đặt cỗ máy trạng thái (State Machine) xử lý giải mã phân đoạn AES-256-GCM trên luồng non-blocking làm tăng độ phức tạp mã nguồn lên mức không cần thiết đối với quy mô đồ án. Mô hình Blocking I/O kết hợp Thread Pool tính toán mang lại sự cân bằng hoàn hảo giữa tính dễ bảo trì của mã nguồn và hiệu năng phục vụ thực tế.
- **Cơ chế áp lực ngược (Backpressure) và bảo vệ quá tải**:
  - `ServerComputePool` sử dụng `ArrayBlockingQueue` với kích thước giới hạn cố định. Khi tất cả các worker threads đều đang bận và hàng đợi đã đầy, máy chủ áp dụng chính sách từ chối có kiểm soát: ngay lập tức trả về phản hồi mã lỗi `SERVER_BUSY` cho Client thay vì tiếp tục nhận tác vụ vô hạn định dẫn đến lỗi sập hệ thống `OutOfMemoryError`.
- **Cơ chế hủy bỏ và giám sát thời gian thực thi (Monotonic Deadline Watchdog)**:
  - Hệ thống sử dụng đồng hồ đơn điệu `System.nanoTime()` để thiết lập thời hạn tính toán tối đa (Deadline budget) cho từng yêu cầu.
  - Một bộ giám sát Watchdog độc lập sẽ chủ động can thiệp ngắt luồng (`future.cancel(true)`) nếu thuật toán chạy vượt quá ngưỡng thời gian quy định hoặc phát hiện máy trạm đã ngắt kết nối đột ngột giữa chừng, lập tức giải phóng tài nguyên CPU cho các yêu cầu khác.

---

## 2.3. Giải pháp bảo mật

Hệ thống bảo vệ toàn diện dữ liệu trên đường truyền và thông tin lưu trữ thông qua kiến trúc **Mã hóa lai (Hybrid Cryptography)** kết hợp cơ chế băm mật khẩu chuẩn công nghiệp:

### 2.3.1. Mật mã bất đối xứng (Asymmetric Cryptography)
- **Thuật toán sử dụng**: **RSA-3072 bit** (Rivest–Shamir–Adleman).
- **Chế độ đệm an toàn**: `RSA/ECB/OAEPWithSHA-256AndMGF1Padding` (Optimal Asymmetric Encryption Padding với hàm băm SHA-256 và hàm sinh mặt nạ MGF1).
- **Mục đích**: Được sử dụng trong giai đoạn khởi tạo kết nối (quy trình bắt tay 4 bước giữa `ClientCryptoHandshake` và `CryptoHandshakeHandler`) nhằm mã hóa và chuyển giao vật liệu khóa phiên đối xứng (Session Secret) từ Client lên Server một cách an toàn qua kênh truyền công khai. Độ dài khóa 3072-bit tương đương mức bảo mật an toàn 128-bit theo khuyến nghị của viện NIST, có khả năng chống phá mã an toàn vượt niên hạn 2030.
- **Cơ chế chống tấn công trung gian (Anti-MITM qua Public Key Pinning)**:
  - Để ngăn ngừa kẻ tấn công mạo danh máy chủ đứng ở giữa, Client được cấu hình cơ chế ghim khóa công khai (**Public Key Pinning**).
  - Phía Client lưu trữ giá trị băm SHA-256 của cấu trúc khóa công khai máy chủ (`SubjectPublicKeyInfo` - SPKI DER fingerprint). Trong bước bắt tay đầu tiên, Client kiểm tra dấu vân tay khóa công khai nhận từ Server; nếu không khớp hoàn toàn với mã PIN đã cấu hình trước (`CLIENT_SERVER_PUBLIC_KEY_PIN`), Client sẽ ngay lập tức hủy bỏ kết nối mà không gửi bất kỳ dữ liệu nhạy cảm nào.

### 2.3.2. Mật mã đối xứng (Symmetric Cryptography)
- **Thuật toán sử dụng**: **AES-256-GCM** (Advanced Encryption Standard, độ dài khóa 256-bit, chế độ Galois/Counter Mode).
- **Dẫn xuất khóa phiên độc lập**:
  - Từ khóa bí mật chung được thỏa thuận qua bước bắt tay RSA, hệ thống sử dụng hàm dẫn xuất khóa **HKDF-SHA256** (HMAC-based Extract-and-Expand Key Derivation Function) để sinh ra **hai khóa mã hóa AES-256 hoàn toàn độc lập**:
    - `client_to_server_key`: chuyên dùng mã hóa chiều gửi từ Client lên Server.
    - `server_to_client_key`: chuyên dùng mã hóa chiều phản hồi từ Server về Client.
- **Chứng thực tính toàn vẹn (AEAD - Authenticated Encryption with Associated Data)**:
  - Khác với chế độ AES-CBC truyền thống (chỉ bảo mật nội dung nhưng không chống sửa đổi), AES-GCM tự động tính toán một **thẻ xác thực 128-bit (Authentication Tag)** đi kèm mỗi khung truyền.
  - Bất kỳ hành vi can thiệp sửa đổi dù chỉ 1 bit trên đường truyền đều khiến phép kiểm tra GCM Tag thất bại, Server sẽ lập tức hủy bỏ khung tin và đóng kết nối.
- **Chống tấn công phát lại (Anti-Replay Attack qua Monotonic Sequence)**:
  - Mỗi khung tin truyền đi đều mang một tiêu đề xác thực AAD (Additional Authenticated Data) dài 29-byte, chứa số thứ tự tuần tự tăng dần đơn điệu (`Sequence Number` 64-bit).
  - Giá trị Nonce (IV) 12-byte được tạo ngẫu nhiên hoặc kết hợp với số thứ tự phiên. Header AAD được đưa trực tiếp vào quá trình tính toán thẻ xác thực của AES-GCM nhưng không bị mã hóa che khuất.
  - Phía nhận luôn kiểm tra số thứ tự gói tin; mọi gói tin có số thứ tự cũ hơn hoặc trùng lặp sẽ bị từ chối ngay lập tức, triệt tiêu hoàn toàn khả năng kẻ gian bắt gói tin cũ và phát lại (Replay Attack).

### 2.3.3. Bảo mật mật khẩu người dùng
- **Thuật toán sử dụng**: **`PBKDF2WithHmacSHA256`** (Password-Based Key Derivation Function 2 kết hợp HMAC-SHA256) được triển khai tại [PasswordHashService.java](file:///d:/java/ltudm/doan/LapTrinhUngDungMang-master/LTUDM-Nhom5/server/src/main/java/com/algorithmstudio/server/auth/PasswordHashService.java).
- **Các thông số kỹ thuật cốt lõi**:
  - **Số vòng lặp (Iterations)**: **600.000 vòng**, tuân thủ nghiêm ngặt khuyến nghị bảo mật mới nhất của tổ chức OWASP, làm chậm tối đa tốc độ thử vét cạn mật khẩu của phần cứng hiện đại.
  - **Muối ngẫu nhiên (Salt)**: Mỗi tài khoản khi đăng ký được cấp phát một chuỗi muối độc lập dài **16 byte (128-bit)** sinh từ bộ tạo số ngẫu nhiên mật mã an toàn `SecureRandom`, vô hiệu hóa hoàn toàn các cuộc tấn công dựa trên bảng cầu vồng (Rainbow Tables).
  - **Khóa băm đầu ra (Derived Key)**: Độ dài **32 byte (256-bit)** lưu trữ trong cơ sở dữ liệu.
- **Cơ chế chống tấn công định thời (Timing Attack & User Enumeration)**:
  - So sánh giá trị băm mật khẩu bằng hàm thời gian không đổi `MessageDigest.isEqual()`, ngăn chặn kẻ tấn công đo lường thời gian phản hồi của CPU để đoán từng byte mật khẩu.
  - Khi người dùng đăng nhập với một tên tài khoản không tồn tại trong hệ thống, Server vẫn chủ động thực hiện một phép tính băm giả định với chuỗi muối ngẫu nhiên để thời gian xử lý hoàn toàn tương đương với trường hợp tài khoản có thật, loại bỏ nguy cơ rò rỉ danh sách tài khoản hợp lệ từ thời gian phản hồi.

---

## 2.4. Định dạng dữ liệu trao đổi

Hệ thống áp dụng kiến trúc định dạng dữ liệu lai: **Khung nhị phân tiền tố độ dài (Binary Length-Prefixed Framing) ở tầng vận chuyển** bọc ngoài **chuỗi JSON UTF-8 chuẩn hóa nghiêm ngặt (Strict Schema DTO) ở tầng ứng dụng**.

### 1. Cấu trúc khung truyền nhị phân (Binary Framing Structure):
Mỗi thông điệp truyền qua Socket TCP được đóng gói theo định dạng byte chặt chẽ:

```
┌─────────────────────────┬────────────────────────────────────────────────────────┐
│  Tiền tố độ dài L       │                     Thân khung tin                     │
│  (4 byte, Big-Endian)   │                      (Đúng L byte)                     │
└─────────────────────────┴────────────────────────────────────────────────────────┘
                          │◄─────────────────────── L byte ───────────────────────►│
                          ┌────────────────────┬────────────────────┬──────────────┐
                          │  Header AAD        │  JSON đã mã hóa    │  Tag GCM     │
                          │  (29 byte)         │  (N byte)          │  (16 byte)   │
                          └────────────────────┴────────────────────┴──────────────┘
                          Tổng độ dài thân khung: L = 29 + N + 16 (byte)
```

- **Xác định ranh giới gói tin dứt khoát**: Bộ đọc khung tin (`FrameReader`) đọc chính xác 4 byte đầu tiên để xác định chiều dài $L$ của phần thân khung, sau đó cấp phát và đọc đủ $L$ byte tiếp theo thì kết thúc một bản tin. Cách làm này triệt tiêu hoàn toàn sự mơ hồ về ranh giới luồng byte của TCP, không cần sử dụng ký tự phân cách như dấu xuống dòng `\n` hay dấu đóng ngoặc `}` vốn rất dễ gây lỗi khi dữ liệu bên trong có chứa ký tự trùng khớp.
- **Bảo vệ chống cạn kiệt tài nguyên (Memory Budget)**: Kích thước $L$ được kiểm tra nghiêm ngặt trước khi cấp phát mảng byte bộ đệm: tối đa **32 KiB** cho giai đoạn bắt tay, **4 MiB** cho gói tin yêu cầu (Request) và **16 MiB** cho gói tin kết quả mô phỏng (Response). Bất kỳ khung tin nào có độ dài âm hoặc vượt trần ngân sách bộ nhớ đều bị từ chối ngay lập tức và đóng kết nối.

### 2. Định dạng nội dung tầng ứng dụng (JSON Strict Schema DTO):
- **Công nghệ sử dụng**: Thư viện **Google Gson** cấu hình chế độ nghiệm ngặt (Strict JSON Parser).
- **Cấu trúc bao bì thông điệp thống nhất (Envelope Pattern)**:
  - **Khung yêu cầu (RequestEnvelope)**: Gồm 4 trường chuẩn hóa:
    - `version`: Số hiệu phiên bản giao thức (hiện tại là `1`).
    - `requestId`: Chuỗi UUID định danh duy nhất cho từng lệnh RPC, dùng để ghép đôi chính xác phản hồi tương ứng.
    - `operation`: Tên phép toán nghiệp vụ (ví dụ: `GRAPH_SOLVE`, `CPU_SCHEDULE`, `DATASET_LIST`, `PASSWORD_CHANGE`).
    - `payload`: Đối tượng dữ liệu nghiệp vụ tương ứng với từng schema cụ thể.
  - **Khung phản hồi (ResponseEnvelope)**:
    - `version`: Phiên bản giao thức.
    - `requestId`: Trả lại đúng `requestId` của yêu cầu ban đầu.
    - `ok`: Cờ boolean thông báo trạng thái thành công (`true`) hay thất bại (`false`).
    - `data`: Dữ liệu kết quả nghiệp vụ (nếu `ok = true`).
    - `error`: Đối tượng lỗi chi tiết gồm `code`, `message`, `details` và cờ `retryable` (nếu `ok = false`).

### 3. Lý do lựa chọn JSON DTO và loại trừ Java Serialization / Plaintext:
- **Loại trừ tuần tự hóa đối tượng Java (Java Object Serialization)**: Việc sử dụng `ObjectInputStream/ObjectOutputStream` trong lập trình mạng từ lâu đã được cảnh báo là lỗ hổng bảo mật nghiêm trọng (nguy cơ tấn công thực thi mã từ xa qua Deserialization Gadget Chains). Ngoài ra, tuần tự hóa Java gắn chặt với phiên bản class trên máy ảo JVM, gây khó khăn cho việc kiểm thử độc lập và hoàn toàn mất đi khả năng tương thích đa nền tảng.
- **Loại trừ văn bản thuần (Plaintext)**: Khó biểu diễn các cấu trúc dữ liệu lồng nhau phức tạp (như đồ thị nhiều đỉnh, cạnh và cấu hình tham số MLFQ) và rất dễ vỡ cấu trúc khi chuỗi chứa ký tự phân tách đặc biệt.
- **Ưu thế của JSON DTO**: Định dạng JSON UTF-8 chuẩn hóa có tính tự mô tả cao, dễ đọc, dễ viết bài kiểm thử hợp đồng giao tiếp (Contract Testing) và tách biệt hoàn toàn mô hình dữ liệu đường truyền (`protocol DTO`) với thực thể lưu trữ nội bộ của Server (`domain models`).

---

## 2.5. Giao diện người dùng (GUI)

Phân hệ máy trạm được xây dựng hoàn toàn trên nền tảng **JavaFX 17+** kết hợp mô hình kiến trúc MVC (Model – View – Controller), sử dụng **FXML** để bố cục màn hình và **CSS** để định dạng kiểu dáng trực quan.

### 1. Lý do lựa chọn JavaFX thay vì Java Swing:
- **Tăng tốc phần cứng và hiệu năng đồ họa**: JavaFX tích hợp bộ dựng hình đồ họa phần cứng hiện đại (Prism Engine qua DirectX/OpenGL), vượt trội hoàn toàn so với cơ chế vẽ phần mềm đơn luồng cũ kỹ của Swing. Điều này mang ý nghĩa sống còn đối với tính năng đồ họa tương tác của đề tài: vẽ canvas đồ thị tự do với hàng chục đỉnh và hiển thị hoạt họa biểu đồ Gantt thời gian thực với tốc độ khung hình ổn định 60 FPS.
- **Phân tách ranh giới thiết kế rõ ràng**: Khác với Swing phải trộn lẫn mã Java để cấu hình layout giao diện, JavaFX cho phép tách bạch triệt để: FXML quản lý cây phân cấp giao diện (Scene Graph), CSS quản lý màu sắc, hiệu ứng thị giác và Controller thuần túy quản lý luồng tương tác logic.
- **Khả năng tùy biến giao diện cao cấp**: Hỗ trợ toàn diện các thuộc tính CSS hiện đại (bo góc, đổ bóng, dải màu gradient, hiệu ứng mờ bán trong suốt) tạo nền tảng để xây dựng giao diện người dùng đạt chuẩn thẩm mỹ công nghiệp.

### 2. Các công nghệ và kỹ thuật giao diện đặc thù được tích hợp:
- **Ngôn ngữ thiết kế kính mờ Liquid Glass / Glassmorphism**: Toàn bộ hệ thống giao diện từ màn hình xác thực, trang chủ điều hướng đến các bảng vẽ mô phỏng được định kiểu bằng CSS tùy biến mang hiệu ứng kính mờ chiều sâu, kết hợp bảng màu sắc hiện đại Dreamy Lavender và chế độ nền tối (Dark Theme).
- **Thanh tiêu đề cửa sổ không viền tùy biến (Custom Window Chrome)**:
  - Triển khai lớp [WindowChrome.java](file:///d:/java/ltudm/doan/LapTrinhUngDungMang-master/LTUDM-Nhom5/client/src/main/java/com/algorithmstudio/util/WindowChrome.java) thay thế hoàn toàn thanh tiêu đề thô sơ mặc định của hệ điều hành.
  - Tích hợp các nút điều khiển thu nhỏ, phóng to toàn màn hình, đóng cửa sổ mượt mà và hỗ trợ tính năng kéo thả di chuyển cửa sổ tự do trên mọi hệ điều hành.
- **Tích hợp bộ nhận diện font chữ Google Sans**:
  - Nhúng trực tiếp các tệp font bản quyền mở `GoogleSans-Regular.ttf` và `GoogleSans-Bold.ttf` vào thư mục tài nguyên của client.
  - Bộ font được nạp động khi khởi động ứng dụng, bảo đảm kiểu chữ hiển thị sắc nét, đồng nhất trên tất cả các máy tính của người dùng mà không cần cài đặt thêm font vào hệ điều hành.
- **Xử lý bất đồng bộ và cơ chế thế hệ phản hồi (Generation Token)**:
  - Toàn bộ các thao tác gửi/nhận dữ liệu mạng đều được ủy thác cho luồng nền (`CompletableFuture`), tuyệt đối không làm nghẽn luồng xử lý giao diện JavaFX Application Thread.
  - Kết quả từ máy chủ trả về được đồng bộ an toàn vào giao diện thông qua `Platform.runLater()`.
  - Đặc biệt, hệ thống triển khai cơ chế **Generation Token**: mỗi khi người dùng chuyển đổi không gian làm việc hoặc đăng xuất, một mã thế hệ mới được sinh ra. Khi phản hồi mạng từ yêu cầu trước đó quay về trễ, Client sẽ so khớp token; nếu token đã cũ, phản hồi sẽ bị loại bỏ âm thầm, giải quyết triệt để tình trạng hiển thị sai lệch dữ liệu hoặc gây văng ứng dụng do xung đột luồng giao diện.

---

## 2.6. Cơ sở dữ liệu và thư viện khác

### 2.6.1. Hệ quản trị cơ sở dữ liệu PostgreSQL
- **Hệ quản trị CSDL**: **PostgreSQL** (hỗ trợ các phiên bản 16, 17 và 18).
- **Lý do lựa chọn**:
  - PostgreSQL là hệ quản trị cơ sở dữ liệu quan hệ mã nguồn mở mạnh mẽ, tuân thủ nghiêm ngặt tiêu chuẩn ACID, hỗ trợ kiểu định danh toàn cầu UUID nguyên bản và kiểu dữ liệu JSONB tối ưu hóa việc lưu trữ các cấu hình tham số động của thuật toán.
  - Cung cấp cơ chế khóa hàng chi tiết (`Row-level Locking`) và khóa giao dịch cố vấn (`Advisory Locks`), là công cụ hoàn hảo để xử lý tranh chấp đồng thời khi nhiều client cùng lúc thực hiện thao tác lưu dữ liệu hoặc đánh dấu sao bộ dữ liệu.
  - Cơ chế phân quyền tài khoản chặt chẽ: Hệ thống tách biệt tài khoản `algovisual_migrator` (chuyên trách thực thi DDL thay đổi cấu trúc bảng) và tài khoản ứng dụng `algovisual_app` (chỉ được cấp quyền DML thực hiện `SELECT`, `INSERT`, `UPDATE`, `DELETE` trên bảng nghiệp vụ), bảo vệ cơ sở dữ liệu theo nguyên tắc đặc quyền tối thiểu (Principle of Least Privilege).

### 2.6.2. Phương thức truy cập dữ liệu
- **Công nghệ sử dụng**: **JDBC thuần (Java Database Connectivity) với `PreparedStatement` kết hợp Connection Pool HikariCP**.
- **Lý do không sử dụng các ORM Frameworks (như Hibernate / JPA)**:
  - Các framework ORM như Hibernate thường tạo ra mức độ trừu tượng quá lớn, tiềm ẩn chi phí suy giảm hiệu năng từ các cơ chế không cần thiết (Lazy Loading, Dirty Checking ngầm, bộ nhớ đệm cấp một/cấp hai phức tạp và bài toán truy vấn N+1).
  - Với một máy chủ tính toán phân tán hiệu năng cao, việc sử dụng JDBC thuần giúp đội ngũ phát triển kiểm soát tuyệt đối từng câu lệnh SQL thực thi, tối ưu hóa chính xác các chỉ mục (Index) và điều khiển giao dịch (Transaction) một cách minh bạch.
  - Sử dụng `PreparedStatement` tham số hóa 100% các giá trị đầu vào (với toán tử `?`), tách rời dữ liệu và câu lệnh SQL, loại trừ hoàn toàn nguy cơ tấn công tiêm mã độc SQL Injection.
- **Thư viện Connection Pool HikariCP (v5.1.0)**:
  - HikariCP là thư viện quản lý kết nối cơ sở dữ liệu nhẹ nhất và có tốc độ thực thi nhanh nhất hiện nay trong hệ sinh thái Java.
  - Lớp `DatabaseConnectionPool` đóng gói HikariDataSource, duy trì sẵn một nhóm kết nối thường trực (cấu hình mặc định tối thiểu 2 kết nối rỗi, tối đa 4 kết nối và thời gian chờ cấp phát 5000ms), giúp loại bỏ chi phí đắt đỏ của việc khởi tạo và giải phóng kết nối TCP vật lý tới PostgreSQL sau mỗi truy vấn.

### 2.6.3. Công cụ quản lý di trú cơ sở dữ liệu (Flyway Migration)
- **Thư viện sử dụng**: **Flyway Community Edition**.
- **Vai trò**: Quản lý lịch sử tiến hóa của cơ sở dữ liệu dưới dạng mã nguồn (Database as Code).
- **Các bản di trú thực tế trong dự án**:
  - `V1__initial_schema.sql`: Khởi tạo bảng người dùng (`users`), bảng bộ dữ liệu (`datasets`), bảng sự kiện nạp dữ liệu (`dataset_load_events`) và bảng khóa an toàn thực thi lặp (`idempotency_records`).
  - `V2__add_user_email.sql`: Bổ sung trường địa chỉ thư điện tử (`email`) phục vụ tính năng xác thực hai lớp.
  - `V3__add_dataset_stars.sql`: Tạo bảng liên kết `dataset_stars` phục vụ tính năng đánh dấu sao và xếp hạng bộ dữ liệu.
  - `V4__add_account_usages.sql`: Tạo bảng nhật ký thực nghiệm thuật toán `account_usages` phục vụ biểu đồ thống kê cá nhân.
- Cơ chế kiểm tra mã băm Checksum của Flyway bảo đảm cấu trúc cơ sở dữ liệu giữa các môi trường làm việc cá nhân của các thành viên trong nhóm luôn được đồng bộ hóa hoàn toàn tự động và chính xác.

### 2.6.4. Các thư viện và API bổ trợ khác

| Tên thư viện / API | Phiên bản | Module sử dụng | Mục đích và vai trò trong hệ thống |
|---|---|---|---|
| **Google Gson** | `2.10.1` | `protocol`, `server`, `client` | Chuyển đổi hai chiều giữa Java DTO và chuỗi JSON UTF-8 ở chế độ kiểm tra nghiêm ngặt (Strict Binding). |
| **Jakarta Mail & Angus Mail** | `2.1.5` / `2.0.5` | `server` | Triển khai giao thức SMTP qua kênh bảo mật TLS cổng 587, định dạng và tự động gửi thư chứa mã xác thực OTP qua Gmail. |
| **SLF4J & slf4j-simple** | `2.0.13` | `server`, `protocol` | Ghi nhận nhật ký hoạt động (Logging) của máy chủ, giám sát kết nối client và ghi nhận vết lỗi hệ thống. |
| **JUnit 5 (Jupiter)** | `5.10.2` | Tất cả modules | Khung kiểm thử tự động toàn diện (Unit Tests, Contract Tests, Integration Tests) cho cả 4 module. |
| **GreenMail** | `2.1.0` | `server` (test) | Máy chủ SMTP ảo chạy trong bộ nhớ phục vụ kiểm thử tự động tính năng gửi email OTP độc lập mà không cần kết nối mạng internet. |
| **TestFX** | `4.0.18` | `client` (test) | Thư viện giả lập tương tác giao diện người dùng tự động cho các bài kiểm thử hồi quy trên JavaFX. |
| **PostgreSQL JDBC Driver** | `42.7.12` | `server` | Trình điều khiển kết nối cơ sở dữ liệu chính thức cho PostgreSQL. |
