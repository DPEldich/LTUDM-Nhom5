# CHƯƠNG 1. TỔNG QUAN ĐỀ TÀI

## 1.1. Giới thiệu bài toán

Khi học các môn Cấu trúc dữ liệu & Giải thuật, Lý thuyết đồ thị và Hệ điều hành, sinh viên thường gặp nhiều khó khăn trong việc nắm bắt diễn biến của các thuật toán phức tạp nếu chỉ dựa vào mã giả trên giáo trình hoặc các dòng in kết quả dạng văn bản trên màn hình console:
- **Thuật toán tìm đường đi ngắn nhất trên đồ thị (Dijkstra, A\*)**: Trạng thái của tập đỉnh đã xét, nhãn khoảng cách tạm thời và hàng đợi ưu tiên thay đổi liên tục qua từng vòng lặp. Nếu chỉ nhìn vào kết quả cuối cùng, người học khó thấy được quy trình duyệt đỉnh, giãn cạnh (relaxation) và ảnh hưởng của hàm ước lượng khoảng cách (Heuristic) diễn ra như thế nào.
- **Thuật toán lập lịch tiến trình CPU (FCFS, SJF, Priority, Round Robin, SRTF, MLFQ)**: Việc phân chia lát cắt thời gian (Time Quantum), quy tắc cướp quyền (Preemption) và cơ chế nâng hạ hàng đợi đa cấp (MLFQ) đòi hỏi phải bám sát từng nhịp xung clock. Tự tính toán các chỉ số như thời gian chờ hay thời gian lưu lại hệ thống trên giấy rất tốn thời gian và dễ nhầm lẫn.

Khảo sát các phần mềm mô phỏng thuật toán hiện có cho thấy hai điểm hạn chế chính:
1. **Phần lớn là ứng dụng chạy cục bộ (Standalone)**: Dữ liệu chỉ nằm trên máy cá nhân, thiếu hệ thống tài khoản, không có kho lưu trữ tập trung và không thể chia sẻ dữ liệu với người khác.
2. **Thiếu tính chất của một hệ thống mạng phân tán**: Nhiều ứng dụng web nhúng thẳng mã giải thuật vào phía trình duyệt (chạy hoàn toàn ở client) hoặc chỉ gọi qua các API đơn giản. Cách làm này bỏ qua các yêu cầu cốt lõi của bài toán mạng phân tán: máy chủ phải là trung tâm xử lý dữ liệu, kiểm soát tải đồng thời, quản lý phiên và đảm bảo an toàn trên kênh truyền không tin cậy.

Xuất phát từ thực tế đó, nhóm chúng tôi chọn và hiện thực đề tài **AlgoVisual — Hệ thống trực quan hóa thuật toán tìm đường đi ngắn nhất và lập lịch CPU qua mạng phân tán**. Hệ thống được thiết kế theo mô hình Client – Server trên nền giao thức Socket TCP tùy biến:
- **Phía Server**: Đóng vai trò máy chủ tính toán tập trung. Toàn bộ logic chạy thuật toán, kiểm tra dữ liệu đầu vào, trích xuất từng khung hình mô phỏng (trace frames) và lưu trữ dữ liệu vào PostgreSQL đều do Server đảm nhiệm.
- **Phía Client**: Đóng vai trò máy trạm giao diện người dùng bằng JavaFX. Client tiếp nhận dữ liệu nhập, gửi yêu cầu qua mạng, nhận kết quả giải mã và hiển thị trực quan thông qua canvas đồ thị tương tác và biểu đồ Gantt.

![Hình 1.1: Sơ đồ kiến trúc tổng thể Client – Server](../../scripts/report/images/so_do_kien_truc_he_thong.png)
*Hình 1.1: Sơ đồ kiến trúc tổng thể Client – Server qua mạng phân tán của hệ thống AlgoVisual*

```mermaid
flowchart LR
    subgraph Client ["PHÂN HỆ MÁY TRẠM (CLIENT - JAVAFX)"]
        direction TB
        C1["<b>Giao diện Liquid Glass</b><br>• Thanh WindowChrome không viền<br>• Nhúng bộ font Google Sans"]
        C2["<b>Không gian làm việc & Đồ họa</b><br>• Canvas Đồ thị tương tác 2D<br>• Biểu đồ Gantt trực quan 60 FPS<br>• Trình chiếu mô phỏng từng bước<br>• Thư viện Dataset & Đánh dấu Star"]
        C3["<b>Điều phối mạng bất đồng bộ</b><br>• Remote Client Transport<br>• Luồng nền CompletableFuture<br>• Generation Token chống rò luồng<br>• Public Key Pinning (SHA-256 SPKI)"]
        C1 --- C2 --- C3
    end

    subgraph Network ["KÊNH TRUYỀN BẢO MẬT (TCP PORT 5050)"]
        direction TB
        N1["<b>Giao thức tùy biến Custom TCP</b><br>• Bắt tay lai RSA-3072 OAEP SHA-256<br>• Mã hóa khối AES-256-GCM AEAD<br>• 2 khóa phiên riêng cho 2 chiều gửi/nhận<br>• Thẻ xác thực Tag 128-bit chống giả mạo<br>• Monotonic Sequence chống Replay<br>• Đóng khung tiền tố độ dài 4-byte<br>• JSON Envelope (Strict Schema DTO)<br>• Cổng kiểm soát ngân sách bộ nhớ"]
    end

    subgraph Server ["PHÂN HỆ MÁY CHỦ (SERVER DAEMON)"]
        direction TB
        S1["<b>Quản lý kết nối & Điều phối</b><br>• Accept Loop & ConnectionContext<br>• OperationDispatcher (Kiểm tra quyền)"]
        S2["<b>ServerComputePool</b><br>• ThreadPoolExecutor + Bounded Queue<br>• Áp lực ngược (Backpressure) kiểm soát tải<br>• Monotonic Timeout Watchdog"]
        S3["<b>Động cơ giải thuật (Algorithm Core)</b><br>• Dijkstra, A* Heuristic khoảng cách Euclid<br>• FCFS, SJF, Priority, RR, SRTF, MLFQ<br>• Sinh vết mô phỏng theo từng khung hình"]
        S4["<b>Lưu trữ & Dịch vụ ngoại vi</b><br>• PostgreSQL qua HikariCP Connection Pool<br>• Flyway Migration tự động (V1 -> V4)<br>• PBKDF2 600.000 vòng + Salt 16-byte<br>• Dịch vụ gửi thư điện tử SMTP OTP"]
        S1 --- S2 --- S3 --- S4
    end

    Client <===>|"Socket TCP nhị phân (Mã hóa AES-256-GCM)"| Network
    Network <===>|"Giao thức khung truyền tiền tố độ dài"| Server

    classDef clientBox fill:#EFF6FF,stroke:#3B82F6,stroke-width:2px,color:#1E3A8A;
    classDef netBox fill:#FEF3C7,stroke:#F59E0B,stroke-width:2px,color:#78350F;
    classDef serverBox fill:#ECFDF5,stroke:#10B981,stroke-width:2px,color:#064E3B;

    class Client,C1,C2,C3 clientBox;
    class Network,N1 netBox;
    class Server,S1,S2,S3,S4 serverBox;
```

---

## 1.2. Mục tiêu và phạm vi

### 1.2.1. Mục tiêu của hệ thống

Nhóm đặt ra 4 mục tiêu kỹ thuật rõ ràng cần hoàn thành:

1. **Về giải thuật và mô phỏng**:
   - Cung cấp công cụ trực quan hóa chính xác cho hai chủ đề: Tìm đường đi ngắn nhất (Dijkstra, A\*) và Lập lịch tiến trình CPU (FCFS, SJF, Priority, Round Robin, SRTF, MLFQ).
   - Tự viết 100% mã nguồn thuật toán lõi, không phụ thuộc vào các thư viện giải thuật có sẵn. Điều này giúp nhóm chủ động can thiệp vào từng bước chạy để trích xuất các khung hình trạng thái (Simulation Trace Frames), phục vụ các thao tác phát lại từng bước (Play, Pause, Step Next, Step Back) ở Client.
   - Hỗ trợ chức năng so sánh đối chuẩn (Compare Benchmark), chạy đồng thời 6 giải thuật điều độ trên cùng một bộ dữ liệu để đối chiếu thời gian chờ và biểu đồ Gantt.

2. **Về giao thức mạng tầng ứng dụng**:
   - Tự thiết kế một giao thức truyền thông nhị phân trên Socket TCP thuần của Java. Sử dụng kỹ thuật đóng khung tiền tố độ dài 4-byte (Length-prefixed framing) để phân định ranh giới gói tin dứt khoát, kết hợp định dạng JSON DTO chặt chẽ.

3. **Về an toàn và bảo mật thông tin**:
   - Triển khai mô hình mã hóa lai hoàn chỉnh: trao đổi khóa phiên bằng RSA-3072 OAEP kết hợp ghim mã khóa công khai (Public Key Pinning); mã hóa dữ liệu đường truyền bằng AES-256-GCM có xác thực (AEAD).
   - Kiểm soát tính toàn vẹn và chống tấn công phát lại (Replay Attack) bằng bộ đếm tuần tự tăng dần. Lưu trữ mật khẩu an toàn bằng PBKDF2 600.000 vòng lặp.

4. **Về khả năng chịu tải và độ bền vững**:
   - Xây dựng máy chủ đa luồng có kiểm soát tài nguyên: kết hợp `ThreadPoolExecutor` với hàng đợi có giới hạn (`ArrayBlockingQueue`) và cơ chế áp lực ngược (Backpressure). Máy chủ chủ động từ chối yêu cầu bằng mã lỗi khi quá tải thay vì sập vì hết bộ nhớ.
   - Lưu trữ dữ liệu trên PostgreSQL qua Connection Pool HikariCP. Sử dụng cơ chế khóa lạc quan (Optimistic Locking) và mã an toàn lặp (Idempotency Key) để tránh ghi đè hoặc trùng lặp dữ liệu khi mạng chập chờn.

### 1.2.2. Phạm vi của hệ thống

#### a. Các nội dung trong phạm vi (In-Scope)
- **Kiến trúc đa module Maven**: Dự án được chia thành 4 module độc lập: `protocol` (hợp đồng dữ liệu, mã hóa và truyền thông), `algorithm-core` (thuật toán và sinh trace mô phỏng), `server` (máy chủ dịch vụ, bảo mật và lưu trữ), và `client` (giao diện JavaFX).
- **Phân định rõ trách nhiệm**: Server là nơi duy nhất kiểm tra tính hợp lệ nghiệp vụ và tính toán kết quả. Client không tự ý tính toán ngoại tuyến khi mất mạng, đảm bảo đúng nguyên tắc hệ thống mạng phân tán.
- **Quản lý tài khoản và phiên**:
  - Đầy đủ tính năng Đăng ký, Đăng nhập và liên kết danh tính người dùng vào phiên kết nối TCP.
  - Hỗ trợ đổi mật khẩu an toàn với xác thực hai bước qua mã OTP gửi về email (chuẩn SMTP Gmail).
  - Có chế độ Dùng thử (Use Trial) cho phép trải nghiệm ngay các giải thuật mà không bắt buộc đăng nhập.
- **Trực quan hóa Đồ thị**:
  - Hỗ trợ đồ thị có hướng và vô hướng từ 10 đỉnh trở lên.
  - Tìm đường đi ngắn nhất với Dijkstra và A\* (Heuristic khoảng cách Euclid trên tọa độ 2D).
  - Thao tác kéo thả đỉnh trực tiếp trên Canvas, tô màu đường đi tìm được và cho phép xuất ảnh PNG.
  - Trình phát mô phỏng từng bước: Play, Pause, Step Next, Step Back.
- **Trực quan hóa Lập lịch CPU**:
  - Hỗ trợ 6 giải thuật: FCFS, SJF, Priority, Round Robin, SRTF và MLFQ (3 hàng đợi có Priority Boost).
  - Hiển thị biểu đồ Gantt tương tác và bảng thống kê chỉ số hiệu năng (thời gian chờ, thời gian hoàn thành).
  - Tính năng Compare Benchmark: chạy cùng lúc 6 giải thuật trên cùng tập tiến trình đầu vào.
- **Quản lý bộ dữ liệu và cộng đồng**:
  - Quản lý dataset cá nhân và dataset công khai; nạp dữ liệu từ tệp JSON, XML, CSV, TXT.
  - Cơ chế tự động đồng bộ (Auto-sync) gắn liền số hiệu phiên bản và cảnh báo dữ liệu chưa lưu.
  - Tính năng đánh dấu sao yêu thích (Star/Unstar) và bảng xếp hạng Top Star / Top Usage.
  - Biểu đồ thống kê tần suất chạy thuật toán trong 7 ngày gần nhất trên màn hình tài khoản.
- **Giao diện người dùng JavaFX 17+**:
  - Thiết kế theo phong cách kính mờ Liquid Glass, dùng font Google Sans và thanh tiêu đề không viền tùy biến WindowChrome.
  - Xử lý bất đồng bộ qua CompletableFuture và cơ chế Generation Token chống xung đột luồng khi chuyển tab nhanh.

#### b. Các nội dung ngoài phạm vi (Out-of-Scope)
- Không hỗ trợ đồ thị có trọng số âm hoặc chu trình âm (các giải thuật Bellman-Ford, Floyd-Warshall không nằm trong đề tài).
- Không hỗ trợ các thuật toán lập lịch thời gian thực cứng (như Rate Monotonic hay Earliest Deadline First).
- Client không chứa logic tính toán dự phòng khi mất kết nối mạng.
- Chưa triển khai cụm máy chủ phân tán (Clustering) hay cân bằng tải (Load Balancer); hệ thống hiện tập trung tối ưu mô hình Client – Single Server kết nối cơ sở dữ liệu PostgreSQL.

---

## 1.3. Chức năng chính

### 1.3.1. Phân hệ máy trạm (Client)

1. **Quản lý phiên và tài khoản**:
   - Đăng ký, Đăng nhập và chế độ Dùng thử (Use Trial).
   - Xem thông tin tài khoản, liên kết email và đổi mật khẩu qua mã OTP gửi về hộp thư.
   - Tự động hiển thị hộp thoại đăng nhập lại giữ nguyên bản nháp khi đường truyền gặp sự cố ngắt kết nối.
2. **Không gian làm việc Đồ thị (Graph Workspace)**:
   - Nhập đỉnh và cạnh thủ công trên bảng, nạp nhanh dữ liệu mẫu hoặc tải từ tệp ngoài.
   - Chọn giải thuật (Dijkstra, A\*), chọn chế độ đồ thị (có hướng/vô hướng), chọn đỉnh xuất phát và đích đến.
   - Kéo thả đỉnh trực tiếp trên Canvas, xem đường đi ngắn nhất được tô màu nổi bật, xuất ảnh sơ đồ ra tệp PNG.
   - Mở cửa sổ mô phỏng từng bước để quan sát quá trình mở rộng tập đỉnh và trạng thái hàng đợi ưu tiên.
3. **Không gian làm việc Lập lịch CPU (CPU Workspace)**:
   - Thêm, sửa, xóa tiến trình (Name, Arrival Time, Burst Time, Priority); hỗ trợ nhập từ tệp XML, JSON, CSV.
   - Cấu hình tham số: Time Quantum cho Round Robin; quy tắc chiếm quyền; 3 hàng đợi và chu kỳ Boost cho MLFQ.
   - Xem biểu đồ Gantt và bảng tổng hợp các chỉ số trung bình (thời gian chờ, thời gian lưu lại).
   - Chạy tính năng Compare Benchmark để so sánh nhanh cả 6 giải thuật trên cùng tập tiến trình.
   - Quan sát diễn biến trạng thái của CPU và hàng đợi Ready Queue tại từng thời điểm xung nhịp clock.
4. **Thư viện bộ dữ liệu (Dataset Library)**:
   - Duyệt danh mục bộ dữ liệu cá nhân, dữ liệu hệ thống và dữ liệu công khai do người dùng khác chia sẻ.
   - Tìm kiếm, lọc theo loại giải thuật, nạp nhanh vào không gian làm việc hoặc tạo bản sao độc lập.
   - Đánh dấu sao yêu thích (Star / Unstar) cho các bộ dữ liệu chất lượng.
5. **Bảng xếp hạng và Thống kê**:
   - Màn hình Contributions tổng hợp Top 10 bộ dữ liệu nhiều sao nhất và Top 10 bộ dữ liệu có lượt dùng cao nhất.
   - Màn hình cá nhân có biểu đồ cột hiển thị tần suất chạy thực nghiệm thành công trong 7 ngày gần nhất.

### 1.3.2. Phân hệ máy chủ (Server)

1. **Xử lý mạng và bảo mật**:
   - Lắng nghe cổng TCP mặc định `5050`, quản lý vòng đời socket và cách ly ngữ cảnh phiên làm việc của từng client.
   - Thực thi quy trình bắt tay an toàn (Handshake 4 bước): giải mã khóa phiên bằng RSA-3072 OAEP SHA-256; thiết lập cặp khóa đối xứng AES-256-GCM riêng biệt cho 2 chiều gửi và nhận.
   - Đóng gói và phân tích khung truyền tiền tố độ dài, kiểm tra tính toàn vẹn bằng GCM Tag và bộ đếm tuần tự.
2. **Điều phối và kiểm soát tài nguyên**:
   - `OperationDispatcher` rà soát mã yêu cầu (`operation`) và kiểm tra quyền tương ứng với trạng thái đăng nhập.
   - Sử dụng `ThreadPoolExecutor` kết hợp `ArrayBlockingQueue`. Khi hàng đợi đầy, máy chủ trả về mã lỗi `SERVER_BUSY` để bảo vệ hệ thống không bị cạn bộ nhớ.
   - Giám sát thời hạn thực thi (Timeout Watchdog) bằng `System.nanoTime()`. Tác vụ chạy quá thời gian hoặc client ngắt kết nối đột ngột sẽ bị hủy luồng xử lý ngay lập tức.
3. **Bộ giải thuật lõi (Algorithm Core)**:
   - Rà soát tính hợp lệ nghiệp vụ sâu: kiểm tra tính liên thông, trọng số cạnh, số lượng đỉnh đồ thị và các tham số tiến trình CPU.
   - Chạy thuật toán tìm đường đi ngắn nhất (Dijkstra, A\*) và điều độ CPU (FCFS, SJF, Priority, RR, SRTF, MLFQ).
   - Tự động sinh chuỗi khung hình mô phỏng (Trace Frames) đóng gói gửi về Client phục vụ phát lại.
4. **Dịch vụ thư điện tử và xác thực OTP**:
   - Băm mật khẩu người dùng bằng `PBKDF2WithHmacSHA256` 600.000 vòng lặp kết hợp chuỗi muối ngẫu nhiên 16 byte.
   - Tích hợp dịch vụ gửi mail qua chuẩn SMTP Gmail bằng thư viện Jakarta Mail, gửi thư HTML chứa mã xác thực.
   - Quản lý mã OTP trong bộ nhớ đệm: mã số 6 chữ số ngẫu nhiên, hạn dùng 5 phút và có thời gian chờ giữa các lần gửi.
5. **Lưu trữ dữ liệu**:
   - Kết nối cơ sở dữ liệu PostgreSQL thông qua Connection Pool HikariCP.
   - Quản lý các bảng: người dùng (`users`), bộ dữ liệu (`datasets`), sự kiện nạp (`dataset_load_events`), mã chống trùng lặp (`idempotency_records`), đánh dấu sao (`dataset_stars`), và nhật ký sử dụng (`account_usages`).
   - Tự động di trú và đồng bộ cấu trúc bảng bằng công cụ Flyway Migration (từ bản V1 đến V4).

---

## 1.4. Các điểm mở rộng nổi bật của đề tài

Ngoài các yêu cầu cơ bản của bài tập lớn, nhóm đã chủ động hiện thực thêm các tính năng nâng cao để tăng tính hoàn thiện và độ an toàn của hệ thống:

### 1. Kênh truyền mã hóa lai tùy biến (Custom Hybrid Cryptography)
- Thay vì truyền dữ liệu dạng văn bản rõ (plaintext) qua socket thông thường, nhóm xây dựng một tầng bảo mật riêng:
  - **Bắt tay mật mã**: Dùng RSA-3072 bit với cơ chế đệm an toàn RSA-OAEP SHA-256 để trao đổi bí mật phiên.
  - **Chống tấn công trung gian (Anti-MITM)**: Phía Client áp dụng kỹ thuật ghim khóa công khai (Public Key Pinning) dựa trên mã băm SHA-256 SPKI fingerprint, bảo đảm Client chỉ kết nối với đúng Server định sẵn.
  - **Mã hóa dữ liệu AEAD**: Toàn bộ nội dung truyền đi được mã hóa bằng AES-256-GCM. Mỗi gói tin đều có tiêu đề xác thực AAD 29-byte, thẻ xác thực 16-byte và số thứ tự tăng dần để chống nghe lén và chống tấn công phát lại (Replay Attack).

### 2. Xác thực đổi mật khẩu qua Email OTP chuẩn SMTP
- Tích hợp dịch vụ gửi email chuẩn SMTP qua Gmail, có máy chủ ảo GreenMail phục vụ kiểm thử tự động độc lập.
- Quy trình đổi mật khẩu 3 bước an toàn:
  1. Người dùng liên kết hòm thư chính chủ với tài khoản.
  2. Khi yêu cầu đổi mật khẩu, hệ thống sinh mã OTP 6 chữ số gửi qua email; giao diện chỉ hiển thị email dạng che một phần (như `nh***@gmail.com`) để bảo vệ thông tin riêng tư.
  3. Sau khi xác thực đúng mã OTP, Server cấp một vé ủy quyền ngắn hạn (Grant Token) dùng một lần để Client gửi kèm mật khẩu mới. Kẻ gian không thể gửi lệnh đổi mật khẩu trực tiếp qua API nếu không có token này.

### 3. Kiểm soát phiên bản và an toàn ghi dữ liệu
- **Khóa lạc quan (Optimistic Locking)**: Mỗi bộ dữ liệu có số hiệu phiên bản (`version`). Nếu người dùng lưu dữ liệu mà phiên bản trên Server đã bị thay đổi bởi một phiên khác, Server từ chối bằng lỗi `CONFLICT`, tránh hiện tượng ghi đè làm mất dữ liệu.
- **Khóa an toàn lặp (Idempotency Key)**: Mọi thao tác ghi đều đi kèm một khóa định danh duy nhất. Nếu gặp sự cố mạng khiến Client phải gửi lại yêu cầu, Server nhận biết yêu cầu đã được xử lý xong trước đó và trả lại kết quả ngay, không tạo bản ghi trùng lặp trong cơ sở dữ liệu.
- **Tự động đồng bộ (Auto-Sync)**: Nhận diện thay đổi dữ liệu nhập trên giao diện, đánh dấu trạng thái chờ lưu và tự động cập nhật lên máy chủ ngay sau khi thuật toán chạy thành công.

### 4. Mạng xã hội thu nhỏ cho bộ dữ liệu thuật toán
- Thêm bảng liên kết `dataset_stars` trong cơ sở dữ liệu (Flyway `V3`), cho phép người dùng đánh giá và gắn sao yêu thích cho các bộ dữ liệu hay.
- Xây dựng màn hình Contributions với hai bảng xếp hạng thời gian thực: Top Star (được gắn sao nhiều nhất) và Top Usage (được nạp và sử dụng nhiều nhất).

### 5. Thống kê hoạt động cá nhân theo múi giờ địa phương
- Bảng nhật ký `account_usages` (Flyway `V4`) tự động ghi lại mỗi lượt chạy thuật toán thành công của từng tài khoản.
- Tích hợp biểu đồ cột trực quan trong tab thông tin cá nhân, thống kê số lượt thực nghiệm trong 7 ngày gần nhất theo múi giờ Việt Nam (`Asia/Ho_Chi_Minh`).

### 6. Mở rộng giải thuật A\* và MLFQ chuyên sâu
- **Thuật toán A\***: Tích hợp hàm Heuristic đánh giá khoảng cách hình học thực tế trên tọa độ 2D của đỉnh, giúp người học dễ dàng so sánh số lượng đỉnh duyệt giữa Dijkstra và A\*.
- **Thuật toán MLFQ**: Cài đặt mô hình 3 hàng đợi ưu tiên giảm dần, thời gian lát cắt (quantum) tăng dần ở các mức thấp và cơ chế Priority Boost định kỳ để chống đói tiến trình (starvation).
- **Bộ sinh vết thực thi (Trace Generator)**: Tự động ghi lại toàn bộ trạng thái biến thiên tại từng bước chạy, giúp Client điều khiển mô phỏng mượt mà mà không phải gửi yêu cầu tính toán lại lên Server.

### 7. Tối ưu trải nghiệm giao diện người dùng JavaFX
- **Phong cách kính mờ Liquid Glass**: Giao diện thiết kế theo phong cách Glassmorphism với màu chủ đạo Dreamy Lavender và hiệu ứng chuyển cảnh mượt.
- **Thanh tiêu đề WindowChrome không viền**: Tự viết lớp `WindowChrome` thay thế thanh tiêu đề mặc định của hệ điều hành, hỗ trợ kéo thả cửa sổ và các nút thu nhỏ, phóng to toàn màn hình.
- **Nhúng font chữ Google Sans**: Tích hợp trực tiếp file font `GoogleSans-Regular.ttf` và `GoogleSans-Bold.ttf`, đảm bảo chữ hiển thị đồng nhất và sắc nét trên mọi hệ điều hành.
- **Cơ chế thế hệ phản hồi (Generation Token)**: Client sinh mã token thế hệ mới mỗi khi đổi tab hoặc đổi không gian làm việc. Các gói tin mạng cũ quay về trễ sẽ bị hủy bỏ, ngăn ngừa tình trạng dữ liệu cũ cập nhật đè lên giao diện mới.
