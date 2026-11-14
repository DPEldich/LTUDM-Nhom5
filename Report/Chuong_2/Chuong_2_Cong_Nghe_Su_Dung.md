# CHƯƠNG 2. CÔNG NGHỆ SỬ DỤNG

## 2.1. Giao thức giao vận

Hệ thống **AlgoVisual** sử dụng duy nhất giao thức **TCP (Transmission Control Protocol)** tại cổng mặc định `5050` cho toàn bộ giao tiếp giữa Client và Server thông qua các lớp mạng chuẩn của Java (`java.net.Socket` và `java.net.ServerSocket`). Hệ thống **hoàn toàn không sử dụng UDP**.

Nhóm quyết định chọn TCP và loại trừ UDP dựa trên 3 lý do kỹ thuật sau:

1. **Bảo đảm tính toàn vẹn cho dữ liệu mã hóa (Data Integrity)**:
   - Dữ liệu trao đổi giữa Client và Server đều mang cấu trúc phức tạp: danh sách đỉnh - cạnh có tọa độ và trọng số, tập tiến trình CPU và chuỗi JSON biểu diễn hợp đồng giao thức.
   - Quan trọng hơn, ở tầng bảo mật, toàn bộ tải tin được mã hóa bằng giải thuật **AES-256-GCM**. Chế độ GCM sinh ra một thẻ xác thực 128-bit (Authentication Tag) đi kèm gói tin. Thẻ này bắt buộc luồng byte nhận được phải nguyên vẹn tuyệt đối. Nếu dùng UDP, hiện tượng mất gói tin hoặc đảo lộn thứ tự truyền sẽ làm hỏng phép tính thẻ xác thực ngay lập tức, khiến việc giải mã thất bại. TCP cung cấp cơ chế kiểm soát lỗi, tự động truyền lại gói tin mất và sắp xếp lại luồng byte đúng tuần tự tại máy nhận.

2. **Duy trì trạng thái phiên và quy trình bắt tay bảo mật**:
   - Hệ thống vận hành theo mô hình phiên: sau khi đăng nhập thành công, danh tính người dùng (`UserPrincipal`) được gắn chặt vào ngữ cảnh của kết nối (`ConnectionContext`) trong suốt vòng đời của Socket.
   - Quy trình bắt tay mã hóa lai đòi hỏi 4 bước trao đổi tuần tự (Request/Response Handshake 1 và 2) để thống nhất khóa phiên. UDP vốn là giao thức phi kết nối, không duy trì phiên làm việc và không đảm bảo việc nhận thông điệp, hoàn toàn không phù hợp cho các quy trình đàm phán bảo mật nhiều bước.

3. **Kiểm soát luồng khi truyền tải gói tin kết quả lớn**:
   - Dữ liệu vết mô phỏng (Simulation Trace) của các thuật toán phức tạp chứa hàng trăm khung hình trạng thái phục vụ tính năng phát lại từng bước, kích thước có thể lên tới vài megabyte. Cơ chế Sliding Window và kiểm soát tắc nghẽn của TCP giúp điều tiết tốc độ truyền phù hợp với băng thông mạng thực tế, ngăn ngừa hiện tượng tràn bộ đệm nhận của Client.

---

## 2.2. Mô hình xử lý đồng thời

Để phục vụ đồng thời nhiều máy trạm mà vẫn bảo vệ tài nguyên máy chủ trước nguy cơ cạn kiệt bộ nhớ hoặc quá tải CPU, nhóm triển khai mô hình kiến trúc phân tầng: **I/O Worker per Connection kết hợp ThreadPoolExecutor chuyên trách tính toán có hàng đợi giới hạn (Bounded Queue)**.

![Hình 2.1: Sơ đồ mô hình xử lý đồng thời phía Server](../../scripts/report/images/so_do_mo_hinh_dong_thoi.png)
*Hình 2.1: Sơ đồ mô hình kiến trúc xử lý đồng thời và kiểm soát quá tải phía máy chủ (Server)*

```mermaid
flowchart TD
    subgraph Acceptor ["1. TẦNG TIẾP NHẬN KẾT NỐI (ACCEPT LOOP)"]
        A["Luồng Accept Loop chính<br><b>ServerSocket.accept()</b><br><i>Cổng dịch vụ: 5050</i>"]
    end

    subgraph IO_Layer ["2. TẦNG I/O MẠNG (1 LUỒNG / SOCKET)"]
        B["ServerConnectionHandler (Blocking Read)<br>• Đọc/ghi khung tin Length-prefixed 4-byte<br>• Giải mã AES-256-GCM & xác thực thẻ Tag 128-bit<br>• Kiểm tra Sequence Number chống Replay Attack"]
    end

    subgraph Compute_Pool ["3. TẦNG XỬ LÝ TÍNH TOÁN & CƠ SỞ DỮ LIỆU (ServerComputePool)"]
        C["ArrayBlockingQueue<br><i>Hàng đợi có giới hạn (Bounded Queue)</i><br><b>Cơ chế áp lực ngược (Backpressure):</b><br>Từ chối bằng mã lỗi SERVER_BUSY khi đầy bộ đệm"]
        D["Nhóm Worker Threads<br>• Thuật toán Đồ thị (Dijkstra, A* Euclid Heuristic)<br>• Lập lịch CPU (FCFS, SJF, Priority, RR, SRTF, MLFQ)<br>• Sinh vết mô phỏng từng khung hình (Trace Frames)<br>• Truy vấn cơ sở dữ liệu PostgreSQL qua HikariCP"]
        E["Monotonic Timeout Watchdog<br><i>Giám sát thời hạn bằng System.nanoTime()</i><br>Chủ động ngắt luồng (future.cancel) khi quá hạn hoặc ngắt kết nối"]
    end

    A -->|"Tạo kết nối Socket mới"| B
    B -->|"Đóng gói Callable Task"| C
    C -->|"Phân phối task"| D
    E -.->|"future.cancel(true)"| D

    classDef blueBox fill:#EEF2FF,stroke:#4F46E5,stroke-width:2px,color:#1E1B4B;
    classDef purpleBox fill:#FAF5FF,stroke:#9333EA,stroke-width:2px,color:#3B0764;
    classDef greenBox fill:#ECFDF5,stroke:#059669,stroke-width:2px,color:#064E3B;
    classDef orangeBox fill:#FFFBEB,stroke:#D97706,stroke-width:2px,color:#78350F;
    classDef redBox fill:#FEF2F2,stroke:#EF4444,stroke-width:2px,color:#991B1B;

    class A blueBox;
    class B purpleBox;
    class C orangeBox;
    class D greenBox;
    class E redBox;
```

### 1. Phân tầng kiến trúc luồng xử lý:
- **Tầng chấp nhận kết nối (Accept Loop)**: Một luồng đơn duy nhất chạy vòng lặp vô hạn `serverSocket.accept()` trong `AlgoVisualServer`. Luồng này chỉ làm một nhiệm vụ: tiếp nhận socket TCP mới tại cổng 5050, khởi tạo phiên và bàn giao ngay cho tầng I/O.
- **Tầng I/O mạng (1 luồng cho mỗi Client)**: Mỗi socket kết nối được phục vụ bởi một luồng `ServerConnectionHandler` chạy ở chế độ đọc chặn (`blocking read`). Luồng này chuyên trách việc đọc khung tin tiền tố độ dài, giải mã AES-256-GCM, kiểm tra số thứ tự gói tin và chuyển đổi chuỗi JSON thành đối tượng DTO.
- **Tầng tính toán và cơ sở dữ liệu (ServerComputePool)**: Thay vì để luồng I/O chạy thuật toán hoặc truy vấn cơ sở dữ liệu (điều này sẽ làm tắc luồng đọc/ghi của socket), toàn bộ tác vụ tính toán nặng (Dijkstra, A\*, lập lịch CPU, trích xuất trace mô phỏng, tương tác PostgreSQL) đều được đóng gói thành tác vụ `Callable` và chuyển giao sang `ServerComputePool`.

### 2. Lý do chọn mô hình ThreadPoolExecutor có hàng đợi giới hạn:
- **Không dùng mô hình "Mỗi Client một luồng cho toàn bộ tác vụ" (Thread-per-client)**:
  - Nếu một client gửi yêu cầu giải bài toán đồ thị quy mô lớn hoặc chạy mô phỏng MLFQ phức tạp, việc thực thi trực tiếp trên luồng kết nối sẽ chiếm dụng 100% CPU của luồng đó. Luồng này sẽ không thể tiếp nhận các lệnh khẩn cấp khác từ client (như lệnh Ping, lệnh hủy hoặc yêu cầu đóng socket).
  - Khi số lượng client tăng cao, việc tạo hàng trăm luồng đồng thời chạy thuật toán nặng sẽ gây nghẽn chuyển ngữ cảnh (Context Switching Overhead) và làm cạn kiệt bộ nhớ JVM.
- **Không sử dụng Java NIO Non-blocking Selector thuần túy**:
  - Java NIO rất mạnh trong việc duy trì hàng vạn kết nối rỗi, nhưng đòi hỏi phải thiết kế một cỗ máy trạng thái (State Machine) phức tạp để xử lý việc giải mã phân đoạn AES-256-GCM trên luồng non-blocking. Với quy mô phục vụ hàng chục client của một đồ án môn học, mô hình Blocking I/O kết hợp Thread Pool tính toán mang lại sự cân bằng tốt nhất giữa hiệu năng thực tế và độ trong sáng của mã nguồn.
- **Cơ chế áp lực ngược (Backpressure) chống quá tải**:
  - `ServerComputePool` sử dụng hàng đợi `ArrayBlockingQueue` có dung lượng cố định. Khi tất cả worker threads đều bận và hàng đợi đã đầy, máy chủ áp dụng chính sách từ chối có kiểm soát: trả về phản hồi mã lỗi `SERVER_BUSY` cho Client thay vì tiếp tục nhận tác vụ vô hạn dẫn đến lỗi sập hệ thống `OutOfMemoryError`.
- **Bộ giám sát thời hạn đơn điệu (Monotonic Deadline Watchdog)**:
  - Hệ thống sử dụng đồng hồ đơn điệu `System.nanoTime()` để thiết lập thời hạn tính toán tối đa cho từng yêu cầu.
  - Một bộ giám sát Watchdog độc lập sẽ chủ động can thiệp ngắt luồng (`future.cancel(true)`) nếu thuật toán chạy vượt quá ngưỡng thời gian quy định hoặc phát hiện client đã ngắt kết nối đột ngột giữa chừng, giải phóng ngay tài nguyên CPU cho các yêu cầu khác.

---

## 2.3. Giải pháp bảo mật

Hệ thống bảo vệ toàn diện dữ liệu đường truyền và thông tin lưu trữ thông qua kiến trúc **Mã hóa lai (Hybrid Cryptography)** kết hợp cơ chế băm mật khẩu chuẩn công nghiệp:

### 2.3.1. Mật mã bất đối xứng (Asymmetric Cryptography)
- **Thuật toán sử dụng**: **RSA-3072 bit** với chế độ đệm an toàn `RSA/ECB/OAEPWithSHA-256AndMGF1Padding` (Optimal Asymmetric Encryption Padding kết hợp hàm băm SHA-256 và hàm sinh mặt nạ MGF1).
- **Mục đích**: Sử dụng trong giai đoạn khởi tạo kết nối (quy trình bắt tay 4 bước giữa `ClientCryptoHandshake` và `CryptoHandshakeHandler`) để mã hóa và chuyển giao vật liệu khóa phiên đối xứng (Session Secret) từ Client lên Server an toàn qua mạng công khai. Độ dài khóa 3072-bit tương đương mức bảo mật 128-bit theo khuyến nghị của viện NIST, chống phá mã an toàn vượt niên hạn 2030.
- **Cơ chế chống tấn công trung gian (Anti-MITM qua Public Key Pinning)**:
  - Để ngăn chặn kẻ tấn công mạo danh máy chủ đứng ở giữa, Client được cấu hình cơ chế ghim khóa công khai (**Public Key Pinning**).
  - Phía Client lưu sẵn mã băm SHA-256 của cấu trúc khóa công khai Server (`SubjectPublicKeyInfo` - SPKI DER fingerprint). Trong bước bắt tay đầu tiên, Client kiểm tra dấu vân tay khóa công khai nhận từ Server; nếu không khớp với mã PIN định sẵn (`CLIENT_SERVER_PUBLIC_KEY_PIN`), Client sẽ lập tức hủy bỏ kết nối mà không gửi bất kỳ dữ liệu nào.

### 2.3.2. Mật mã đối xứng (Symmetric Cryptography)
- **Thuật toán sử dụng**: **AES-256-GCM** (Advanced Encryption Standard, độ dài khóa 256-bit, chế độ Galois/Counter Mode).
- **Dẫn xuất khóa phiên độc lập**:
  - Từ khóa bí mật chung được thỏa thuận qua bước bắt tay RSA, hệ thống sử dụng hàm dẫn xuất khóa **HKDF-SHA256** để sinh ra **hai khóa mã hóa AES-256 hoàn toàn độc lập**:
    - `client_to_server_key`: chuyên dùng mã hóa chiều gửi từ Client lên Server.
    - `server_to_client_key`: chuyên dùng mã hóa chiều phản hồi từ Server về Client.
- **Chứng thực tính toàn vẹn (AEAD - Authenticated Encryption with Associated Data)**:
  - Khác với AES-CBC truyền thống (chỉ bảo mật nội dung mà không chống sửa đổi), AES-GCM tự động tính toán một **thẻ xác thực 128-bit (Authentication Tag)** đi kèm mỗi khung truyền.
  - Bất kỳ hành vi can thiệp sửa đổi dù chỉ 1 bit trên đường truyền đều khiến phép kiểm tra GCM Tag thất bại. Server sẽ lập tức hủy bỏ khung tin và đóng kết nối.
- **Chống tấn công phát lại (Anti-Replay Attack qua Monotonic Sequence)**:
  - Mỗi khung tin truyền đi đều mang tiêu đề xác thực AAD (Additional Authenticated Data) dài 29-byte, chứa số thứ tự tuần tự tăng dần (`Sequence Number` 64-bit).
  - Giá trị Nonce (IV) 12-byte được sinh ngẫu nhiên hoặc kết hợp với số thứ tự phiên. Header AAD được đưa trực tiếp vào quá trình tính toán thẻ xác thực của AES-GCM nhưng không bị mã hóa che khuất.
  - Phía nhận luôn kiểm tra số thứ tự gói tin; mọi gói tin có số thứ tự cũ hơn hoặc trùng lặp sẽ bị từ chối ngay lập tức, loại bỏ hoàn toàn nguy cơ kẻ gian bắt lại gói tin cũ để phát lại.

### 2.3.3. Bảo mật mật khẩu người dùng
- **Thuật toán sử dụng**: **`PBKDF2WithHmacSHA256`** được triển khai tại [PasswordHashService.java](file:///d:/java/ltudm/doan/LapTrinhUngDungMang-master/LTUDM-Nhom5/server/src/main/java/com/algorithmstudio/server/auth/PasswordHashService.java).
- **Các thông số kỹ thuật cốt lõi**:
  - **Số vòng lặp (Iterations)**: **600.000 vòng**, tuân thủ khuyến nghị mới nhất của OWASP, làm chậm tối đa tốc độ thử vét cạn mật khẩu của phần cứng hiện đại.
  - **Muối ngẫu nhiên (Salt)**: Mỗi tài khoản khi đăng ký được cấp một chuỗi muối độc lập dài **16 byte (128-bit)** sinh từ bộ tạo số ngẫu nhiên mật mã `SecureRandom`, vô hiệu hóa các cuộc tấn công dựa trên bảng cầu vồng (Rainbow Tables).
  - **Khóa băm đầu ra (Derived Key)**: Độ dài **32 byte (256-bit)** lưu trong cơ sở dữ liệu.
- **Cơ chế chống tấn công định thời (Timing Attack & User Enumeration)**:
  - So sánh giá trị băm mật khẩu bằng hàm thời gian không đổi `MessageDigest.isEqual()`, ngăn chặn kẻ tấn công đo lường thời gian phản hồi của CPU để đoán từng byte mật khẩu.
  - Khi người dùng đăng nhập bằng tài khoản không tồn tại, Server vẫn chủ động thực hiện một phép tính băm giả định với chuỗi muối ngẫu nhiên để thời gian xử lý hoàn toàn tương đương với trường hợp tài khoản có thật, loại bỏ nguy cơ rò rỉ danh sách tài khoản hợp lệ từ thời gian phản hồi.

---

## 2.4. Định dạng dữ liệu trao đổi

Hệ thống kết hợp mô hình: **Khung nhị phân tiền tố độ dài (Binary Length-Prefixed Framing) ở tầng vận chuyển** bọc ngoài **chuỗi JSON UTF-8 chuẩn hóa nghiêm ngặt (Strict Schema DTO) ở tầng ứng dụng**.

![Hình 2.2: Cấu trúc khung truyền nhị phân tầng giao vận](../../scripts/report/images/so_do_khung_truyen_nhi_phan.png)
*Hình 2.2: Cấu trúc khung truyền nhị phân tầng giao vận (Length-Prefixed Binary Frame)*

```mermaid
flowchart LR
    subgraph Frame ["CẤU TRÚC KHUNG TRUYỀN SOCKET TCP (LENGTH-PREFIXED BINARY FRAME)"]
        direction LR
        L["<b>Tiền tố độ dài L</b><br>4 byte (Big-Endian int)<br><i>Xác định độ dài thân khung</i><br>Ngân sách: 32K / 4M / 16M"]
        
        subgraph Body ["Thân khung tin bảo mật (Đúng L byte)"]
            direction LR
            AAD["<b>Header AAD</b><br>29 byte (Bản rõ)<br>• Protocol Version (1B)<br>• Direction (1B)<br>• Session ID (16B)<br>• Sequence Number (8B)"]
            CIPHER["<b>Tải tin mã hóa</b><br>N byte (AES-256-GCM)<br>• Chuỗi JSON UTF-8 nén<br>• Request/Response Payload<br>• Strict Schema DTO"]
            TAG["<b>Thẻ xác thực Tag</b><br>16 byte (128-bit)<br>• Chứng thực AAD + Cipher<br>• Chống giả mạo dữ liệu"]
        end
    end

    L === AAD
    AAD === CIPHER
    CIPHER === TAG

    classDef prefixBox fill:#FEF3C7,stroke:#D97706,stroke-width:2px,color:#78350F;
    classDef aadBox fill:#EEF2FF,stroke:#4338CA,stroke-width:2px,color:#1E1B4B;
    classDef cipherBox fill:#FAF5FF,stroke:#7E22CE,stroke-width:2px,color:#3B0764;
    classDef tagBox fill:#ECFDF5,stroke:#15803D,stroke-width:2px,color:#14532D;

    class L prefixBox;
    class AAD aadBox;
    class CIPHER cipherBox;
    class TAG tagBox;
```

### 1. Cấu trúc khung truyền nhị phân (Binary Framing Structure):
- **Phân định ranh giới gói tin dứt khoát**: Bộ đọc khung tin (`FrameReader`) đọc chính xác 4 byte đầu tiên để xác định chiều dài $L$ của phần thân khung, sau đó cấp phát và đọc đúng $L$ byte tiếp theo thì kết thúc một bản tin. Cách làm này loại bỏ sự mơ hồ về ranh giới luồng byte của TCP, không cần dùng ký tự phân cách như dấu xuống dòng `\n` hay dấu đóng ngoặc `}` vốn rất dễ gây lỗi khi dữ liệu bên trong có chứa ký tự trùng khớp.
- **Kiểm soát ngân sách bộ nhớ (Memory Budget)**: Kích thước $L$ được kiểm tra nghiêm ngặt trước khi cấp phát mảng byte bộ đệm: tối đa **32 KiB** cho giai đoạn bắt tay, **4 MiB** cho gói tin yêu cầu (Request) và **16 MiB** cho gói tin kết quả mô phỏng (Response). Bất kỳ khung tin nào có độ dài âm hoặc vượt trần bộ nhớ đều bị từ chối ngay lập tức và đóng kết nối.

### 2. Định dạng nội dung tầng ứng dụng (JSON Strict Schema DTO):
- **Công nghệ sử dụng**: Thư viện **Google Gson** ở chế độ nghiệm ngặt (Strict JSON Parser).
- **Cấu trúc bao bì thông điệp thống nhất (Envelope Pattern)**:
  - **Khung yêu cầu (RequestEnvelope)**: Gồm 4 trường chuẩn:
    - `version`: Số hiệu phiên bản giao thức (hiện tại là `1`).
    - `requestId`: Chuỗi UUID định danh duy nhất cho từng lệnh RPC để ghép đôi chính xác phản hồi tương ứng.
    - `operation`: Tên phép toán nghiệp vụ (ví dụ: `GRAPH_SOLVE`, `CPU_SCHEDULE`, `DATASET_LIST`, `PASSWORD_CHANGE`).
    - `payload`: Đối tượng dữ liệu nghiệp vụ tương ứng với từng schema cụ thể.
  - **Khung phản hồi (ResponseEnvelope)**:
    - `version`: Phiên bản giao thức.
    - `requestId`: Trả lại đúng `requestId` của yêu cầu ban đầu.
    - `ok`: Cờ boolean thông báo trạng thái thành công (`true`) hay thất bại (`false`).
    - `data`: Dữ liệu kết quả nghiệp vụ (khi `ok = true`).
    - `error`: Đối tượng lỗi chi tiết gồm `code`, `message`, `details` và cờ `retryable` (khi `ok = false`).

### 3. Lý do lựa chọn JSON DTO và loại trừ Java Serialization / Plaintext:
- **Loại trừ tuần tự hóa đối tượng Java (Java Object Serialization)**: Sử dụng `ObjectInputStream/ObjectOutputStream` trong lập trình mạng tiềm ẩn lỗ hổng bảo mật nghiêm trọng (nguy cơ tấn công thực thi mã từ xa qua Deserialization Gadget Chains). Ngoài ra, tuần tự hóa Java gắn chặt với phiên bản class trên máy ảo JVM, gây khó khăn cho việc kiểm thử độc lập và không tương thích đa nền tảng.
- **Loại trừ văn bản thuần (Plaintext)**: Khó biểu diễn các cấu trúc dữ liệu lồng nhau phức tạp (đồ thị nhiều đỉnh, cạnh và cấu hình tham số MLFQ) và rất dễ vỡ cấu trúc khi chuỗi chứa ký tự phân tách đặc biệt.
- **Ưu thế của JSON DTO**: Định dạng JSON UTF-8 chuẩn hóa có tính tự mô tả cao, dễ đọc, dễ viết bài kiểm thử hợp đồng giao tiếp (Contract Testing) và tách biệt hoàn toàn mô hình dữ liệu đường truyền (`protocol DTO`) với thực thể lưu trữ nội bộ của Server (`domain models`).

---

## 2.5. Giao diện người dùng (GUI)

Phân hệ máy trạm được xây dựng trên nền tảng **JavaFX 17+** kết hợp mô hình MVC (Model – View – Controller), sử dụng **FXML** để bố cục màn hình và **CSS** để định dạng kiểu dáng trực quan.

### 1. Lý do lựa chọn JavaFX thay vì Java Swing:
- **Tăng tốc phần cứng và hiệu năng đồ họa**: JavaFX tích hợp bộ dựng hình đồ họa phần cứng hiện đại (Prism Engine qua DirectX/OpenGL), vượt trội hơn cơ chế vẽ phần mềm đơn luồng của Swing. Điều này là yếu tố quyết định cho tính năng đồ họa tương tác của đề tài: vẽ canvas đồ thị tự do với hàng chục đỉnh và hiển thị hoạt họa biểu đồ Gantt thời gian thực với tốc độ khung hình ổn định 60 FPS.
- **Phân tách ranh giới thiết kế rõ ràng**: Khác với Swing phải trộn lẫn mã Java để cấu hình layout giao diện, JavaFX tách bạch triệt để: FXML quản lý cây phân cấp giao diện (Scene Graph), CSS quản lý màu sắc, hiệu ứng thị giác và Controller thuần túy quản lý luồng tương tác logic.
- **Khả năng tùy biến giao diện hiện đại**: Hỗ trợ toàn diện các thuộc tính CSS (bo góc, đổ bóng, dải màu gradient, hiệu ứng mờ bán trong suốt) tạo nền tảng để xây dựng giao diện người dùng đạt chuẩn thẩm mỹ cao.

### 2. Các kỹ thuật giao diện đặc thù được tích hợp:
- **Ngôn ngữ thiết kế kính mờ Liquid Glass / Glassmorphism**: Toàn bộ hệ thống giao diện từ màn hình xác thực, trang chủ điều hướng đến các bảng vẽ mô phỏng được định kiểu bằng CSS tùy biến mang hiệu ứng kính mờ chiều sâu, kết hợp bảng màu Dreamy Lavender và chế độ nền tối (Dark Theme).
- **Thanh tiêu đề cửa sổ không viền tùy biến (Custom Window Chrome)**:
  - Triển khai lớp [WindowChrome.java](file:///d:/java/ltudm/doan/LapTrinhUngDungMang-master/LTUDM-Nhom5/client/src/main/java/com/algorithmstudio/util/WindowChrome.java) thay thế thanh tiêu đề thô sơ mặc định của hệ điều hành.
  - Tích hợp các nút điều khiển thu nhỏ, phóng to toàn màn hình, đóng cửa sổ mượt mà và hỗ trợ kéo thả di chuyển cửa sổ tự do trên mọi hệ điều hành.
- **Tích hợp bộ nhận diện font chữ Google Sans**:
  - Nhúng trực tiếp các tệp font `GoogleSans-Regular.ttf` và `GoogleSans-Bold.ttf` vào thư mục tài nguyên của client.
  - Bộ font được nạp động khi khởi động ứng dụng, bảo đảm kiểu chữ hiển thị sắc nét, đồng nhất trên tất cả các máy tính của người dùng mà không phụ thuộc vào font cài sẵn của hệ điều hành.
- **Xử lý bất đồng bộ và cơ chế thế hệ phản hồi (Generation Token)**:
  - Toàn bộ các thao tác gửi/nhận dữ liệu mạng đều được ủy thác cho luồng nền (`CompletableFuture`), không làm nghẽn luồng xử lý giao diện JavaFX Application Thread.
  - Kết quả từ máy chủ trả về được đồng bộ an toàn vào giao diện qua `Platform.runLater()`.
  - Hệ thống triển khai cơ chế **Generation Token**: mỗi khi người dùng chuyển đổi không gian làm việc hoặc đăng xuất, một mã thế hệ mới được sinh ra. Khi phản hồi mạng từ yêu cầu trước đó quay về trễ, Client sẽ so khớp token; nếu token đã cũ, phản hồi sẽ bị hủy bỏ âm thầm, giải quyết triệt để tình trạng hiển thị sai lệch dữ liệu hoặc gây văng ứng dụng do xung đột luồng giao diện.

---

## 2.6. Cơ sở dữ liệu và thư viện khác

### 2.6.1. Hệ quản trị cơ sở dữ liệu PostgreSQL
- **Hệ quản trị CSDL**: **PostgreSQL** (hỗ trợ các phiên bản 16, 17 và 18).
- **Lý do lựa chọn**:
  - PostgreSQL là hệ quản trị cơ sở dữ liệu quan hệ mã nguồn mở mạnh mẽ, tuân thủ nghiêm ngặt tiêu chuẩn ACID, hỗ trợ kiểu định danh toàn cầu UUID nguyên bản và kiểu dữ liệu JSONB tối ưu hóa việc lưu trữ các cấu hình tham số động của thuật toán.
  - Cung cấp cơ chế khóa hàng chi tiết (`Row-level Locking`) và khóa giao dịch cố vấn (`Advisory Locks`), là công cụ hoàn hảo để xử lý tranh chấp đồng thời khi nhiều client cùng lúc thực hiện thao tác lưu dữ liệu hoặc đánh dấu sao bộ dữ liệu.
  - Phân quyền tài khoản chặt chẽ: Hệ thống tách biệt tài khoản `algovisual_migrator` (chuyên trách thực thi DDL thay đổi cấu trúc bảng) và tài khoản ứng dụng `algovisual_app` (chỉ được cấp quyền DML thực hiện `SELECT`, `INSERT`, `UPDATE`, `DELETE` trên bảng nghiệp vụ), bảo vệ cơ sở dữ liệu theo nguyên tắc đặc quyền tối thiểu (Principle of Least Privilege).

### 2.6.2. Phương thức truy cập dữ liệu
- **Công nghệ sử dụng**: **JDBC thuần (Java Database Connectivity) với `PreparedStatement` kết hợp Connection Pool HikariCP**.
- **Lý do không sử dụng các ORM Frameworks (như Hibernate / JPA)**:
  - Các framework ORM như Hibernate tạo ra mức độ trừu tượng lớn, tiềm ẩn chi phí suy giảm hiệu năng từ các cơ chế không cần thiết (Lazy Loading, Dirty Checking ngầm, bộ nhớ đệm cấp một/cấp hai phức tạp và bài toán truy vấn N+1).
  - Với một máy chủ tính toán phân tán, việc sử dụng JDBC thuần giúp đội ngũ phát triển kiểm soát trực tiếp từng câu lệnh SQL thực thi, tối ưu hóa chính xác các chỉ mục (Index) và điều khiển giao dịch (Transaction) minh bạch.
  - Sử dụng `PreparedStatement` tham số hóa 100% các giá trị đầu vào (với toán tử `?`), tách rời dữ liệu và câu lệnh SQL, loại trừ hoàn toàn nguy cơ tấn công tiêm mã độc SQL Injection.
- **Thư viện Connection Pool HikariCP (v5.1.0)**:
  - HikariCP là thư viện quản lý kết nối cơ sở dữ liệu nhẹ và có tốc độ thực thi nhanh nhất hiện nay trong hệ sinh thái Java.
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
