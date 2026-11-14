# CHƯƠNG 1. TỔNG QUAN ĐỀ TÀI

## 1.1. Giới thiệu bài toán

Trong chương trình đào tạo kỹ sư và cử nhân ngành Công nghệ Thông tin, các học phần nền tảng như *Cấu trúc dữ liệu & Giải thuật*, *Lý thuyết đồ thị* và *Hệ điều hành* đóng vai trò xương sống trong việc xây dựng tư duy thuật toán và hiểu biết về cơ chế vận hành của máy tính. Tuy nhiên, việc nắm bắt sâu sắc nguyên lý hoạt động của các thuật toán phức tạp luôn là một thách thức lớn đối với sinh viên:
- **Nhóm thuật toán tìm đường đi ngắn nhất trên đồ thị (Dijkstra, A\*)**: Quá trình duyệt tập đỉnh, cập nhật nhãn khoảng cách (relaxation), tối ưu hóa hàng đợi ưu tiên (Priority Queue) và đánh giá hàm ước lượng chi phí (Heuristic) chứa đựng nhiều biến trạng thái nội tại biến thiên liên tục. Người học rất khó hình dung diễn tiến động nếu chỉ tiếp cận qua mã giả trừu tượng, hình vẽ tĩnh trên tài liệu giáo trình hay các dòng xuất kết quả thô trên màn hình console.
- **Nhóm thuật toán điều độ / lập lịch tiến trình CPU (FCFS, SJF, Priority, Round Robin, SRTF, MLFQ)**: Cơ chế phân chia lát cắt thời gian (Time Quantum), quy tắc chiếm quyền (Preemption), điều phối hàng đợi đa cấp có phản hồi (Multi-Level Feedback Queue) cùng các công thức tính toán chỉ số hiệu năng hệ thống (Thời gian chờ trung bình, Thời gian lưu lại hệ thống, Thời gian đáp ứng, Thông lượng) đòi hỏi việc theo dõi tỉ mỉ từng xung nhịp đồng hồ, rất dễ phát sinh nhầm lẫn khi sinh viên thực hành tính toán thủ công.

Mặt khác, khi xem xét các phần mềm hoặc công cụ hỗ trợ trực quan hóa giải thuật hiện có, phần lớn bộc lộ các hạn chế kỹ thuật đáng kể:
1. **Tính chất cô lập (Standalone/Offline)**: Phần lớn các ứng dụng chỉ chạy cục bộ trên một máy tính cá nhân, không có hệ thống quản lý danh tính người dùng, thiếu kho lưu trữ tập trung và không hỗ trợ cơ chế chia sẻ, phân quyền bộ dữ liệu giữa các cá nhân trong môi trường mạng.
2. **Thiếu tính xác thực về kiến trúc mạng phân tán**: Một số giải pháp trên nền web thường nhúng sẵn thư viện thuật toán ở phía trình duyệt (Client-side execution) hoặc gọi qua các API trung gian đơn giản. Cách làm này không phản ánh đúng tinh thần của một hệ thống ứng dụng mạng phân tán thực thụ — nơi mà máy chủ phải đóng vai trò là "bộ não" tính toán tập trung, kiểm soát an toàn dữ liệu, điều phối tải đồng thời và chịu trách nhiệm xử lý các tình huống rủi ro của môi trường truyền thông không tin cậy.

Xuất phát từ yêu cầu thực tiễn của môn học *Lập trình ứng dụng mạng*, đề tài **AlgoVisual — Hệ thống trực quan hóa thuật toán tìm đường đi ngắn nhất và lập lịch CPU qua mạng phân tán** được nghiên cứu và hiện thực nhằm giải quyết trọn vẹn bài toán trên. Hệ thống được tổ chức theo kiến trúc **Client – Server chuẩn mực hoạt động trên nền tảng Socket TCP tùy biến**:
- **Phía Server**: Giữ vai trò quyết định tính hợp lệ của nghiệp vụ, tập trung hóa toàn bộ quá trình tính toán giải thuật, trích xuất vết thực thi (trace generation), bảo vệ dữ liệu trên hệ quản trị cơ sở dữ liệu PostgreSQL và quản lý phiên làm việc đa người dùng.
- **Phía Client**: Hoạt động như một thiết bị đầu cuối thông minh với giao diện đồ họa JavaFX hiện đại, chịu trách nhiệm thu nhận dữ liệu nhập từ người dùng, gửi yêu cầu mạng bất đồng bộ, tiếp nhận kết quả và trực quan hóa sinh động toàn bộ tiến trình giải thuật thông qua đồ họa tương tác và biểu đồ Gantt.

---

## 1.2. Mục tiêu và phạm vi

### 1.2.1. Mục tiêu của hệ thống

- **Mục tiêu giáo dục và chuyên môn giải thuật**:
  - Cung cấp một môi trường thực nghiệm trực quan, sinh động và chính xác cho hai chủ đề giải thuật kinh điển: Tìm đường đi ngắn nhất trên đồ thị (Dijkstra, A\*) và Lập lịch tiến trình CPU (FCFS, SJF, Priority, Round Robin, SRTF, MLFQ).
  - Tự hiện thực 100% mã nguồn thuật toán lõi trong nội bộ hệ thống mà không sử dụng các thư viện giải thuật có sẵn từ bên thứ ba. Nhờ đó, máy chủ có toàn quyền kiểm soát quá trình trích xuất vết trạng thái chi tiết theo từng khung hình (Simulation Trace Frames), tạo nền tảng vững chắc cho tính năng phát lại từng bước (Play/Pause, Step Next, Step Back) phía máy trạm.
  - Xây dựng chức năng so sánh đối chuẩn (Compare Benchmark) đa thuật toán trên cùng một tập dữ liệu đầu vào, giúp sinh viên và giảng viên dễ dàng phân tích ưu/nhược điểm và sự đánh đổi hiệu năng giữa các giải thuật.
- **Mục tiêu kỹ thuật lập trình ứng dụng mạng**:
  - Thiết kế và cài đặt một **giao thức truyền thông nhị phân tùy biến (Custom TCP Wire Protocol v1)** trên nền Java Socket thuần; định nghĩa rõ ràng ranh giới gói tin thông qua kỹ thuật đóng khung tiền tố độ dài 4-byte (Length-prefixed framing), kết hợp định dạng dữ liệu JSON nghiêm ngặt (Strict Schema DTO).
  - Triển khai giải pháp bảo mật kênh truyền toàn diện bằng **mã hóa lai (Hybrid Cryptography)**: thiết lập phiên an toàn bằng thuật toán phi đối xứng RSA-3072 OAEP SHA-256 kết hợp kỹ thuật ghim khóa công khai (Public Key Pinning); bảo vệ toàn vẹn và bí mật dữ liệu bằng thuật toán mã hóa khối đối xứng có xác thực AES-256-GCM AEAD, ngăn chặn hoàn toàn nguy cơ nghe lén, giả mạo dữ liệu hay tấn công phát lại (Replay Attack).
  - Hiện thực máy chủ đa luồng có kiểm soát tải: kết hợp kiến trúc ThreadPoolExecutor với hàng đợi tác vụ có giới hạn (Bounded Queue), cơ chế áp lực ngược (Backpressure) và bộ giám sát thời gian xử lý đơn điệu (Monotonic Timeout Watchdog), bảo đảm máy chủ vận hành ổn định trước áp lực truy cập đồng thời của nhiều máy trạm.
  - Lưu trữ dữ liệu an toàn, bền vững trên hệ quản trị PostgreSQL thông qua Connection Pool HikariCP; áp dụng cơ chế khóa lạc quan (Optimistic Locking) và khóa an toàn thực thi lặp (Idempotency Key) nhằm triệt tiêu hiện tượng ghi đè âm thầm hoặc trùng lặp bản ghi khi xảy ra sự cố chập chờn đường truyền mạng.

### 1.2.2. Phạm vi của hệ thống

#### a. Các nội dung thuộc phạm vi giải quyết (In-Scope)
- **Kiến trúc phân tầng và phân vùng trách nhiệm (Multi-Module Architecture)**:
  - Dự án được phân chia thành 4 module Maven độc lập: `protocol` (hợp đồng dữ liệu, mã hóa và truyền thông), `algorithm-core` (động cơ thuật toán và sinh vết mô phỏng), `server` (máy chủ dịch vụ, bảo mật và lưu trữ), và `client` (giao diện người dùng JavaFX).
  - Ranh giới trách nhiệm được phân định tuyệt đối: Server là nơi duy nhất quyết định tính hợp lệ nghiệp vụ và tính toán kết quả. Client hoàn toàn không chuyển sang tính toán cục bộ khi gặp sự cố mạng, bảo đảm tính nhất quán của một ứng dụng mạng phân tán.
- **Quản lý tài khoản, danh tính và phân quyền**:
  - Hỗ trợ đầy đủ các chức năng: Đăng ký tài khoản, Đăng nhập và liên kết danh tính người dùng (`UserPrincipal`) trực tiếp vào ngữ cảnh của phiên kết nối TCP (`ConnectionContext`).
  - Quản lý hồ sơ cá nhân và đổi mật khẩu an toàn: tích hợp cơ chế xác thực hai bước thông qua mã OTP ngẫu nhiên 6 chữ số gửi qua dịch vụ thư điện tử SMTP (tương thích tài khoản Gmail); áp dụng vé ủy quyền ngắn hạn (Grant Token) dùng một lần để thực hiện đổi mật khẩu.
  - Lưu trữ thông tin nhạy cảm đúng chuẩn công nghiệp: mật khẩu được băm bằng thuật toán `PBKDF2WithHmacSHA256` với 600.000 vòng lặp kết hợp chuỗi muối ngẫu nhiên 16-byte cho từng người dùng; áp dụng so sánh thời gian không đổi (`MessageDigest.isEqual()`) và băm giả định đối với tài khoản không tồn tại để triệt tiêu tấn công định thời (Timing Attack).
- **Chế độ dùng thử không cần đăng nhập (Use Trial)**:
  - Cho phép người dùng vãng lai trải nghiệm ngay các tính năng giải thuật cơ bản trên đồ thị và CPU, đồng thời xem danh sách các bộ dữ liệu công khai.
  - Máy chủ kiểm soát phân quyền chặt chẽ thông qua cờ `requiresPrincipal` tại bộ điều phối (`OperationDispatcher`); Client tự động nhận diện và hiển thị hộp thoại hướng dẫn đăng nhập khi người dùng thao tác vào các tính năng nâng cao hoặc dữ liệu riêng tư.
- **Xử lý và trực quan hóa thuật toán Đồ thị (Graph Visualization)**:
  - Hỗ trợ đồ thị có hướng (Directed) và vô hướng (Undirected) với quy mô từ 10 đỉnh trở lên; kiểm soát nghiêm ngặt các điều kiện biên: không cho phép đỉnh cô lập, trọng số cạnh không âm.
  - Thực thi thuật toán tìm đường đi ngắn nhất: Dijkstra và A\* (sử dụng hàm Heuristic khoảng cách Euclid trên tọa độ 2D).
  - Không gian làm việc đồ họa tương tác (Graph Canvas): kéo thả bố cục đỉnh, hiển thị nhãn trọng số, làm nổi bật đường đi tối ưu và hỗ trợ xuất ảnh đồ họa độ phân giải cao PNG.
  - Trình chiếu mô phỏng từng bước (Step-by-step trace): hỗ trợ Play, Pause, Step Next, Step Back và tùy chỉnh tốc độ diễn hoạt.
- **Xử lý và trực quan hóa thuật toán Lập lịch CPU (CPU Scheduling Visualization)**:
  - Hỗ trợ 6 thuật toán điều độ: FCFS, SJF, Priority, Round Robin (RR), SRTF, và Hàng đợi đa cấp có phản hồi (MLFQ với 3 hàng đợi Q0, Q1, Q2 và chu kỳ Priority Boost).
  - Kiểm tra hợp lệ dữ liệu tiến trình (tối thiểu 4 tiến trình, thời điểm đến $Arrival \ge 0$, thời gian thực thi $Burst > 0$).
  - Trực quan hóa tiến trình qua biểu đồ Gantt tương tác; tính toán chính xác bảng chỉ số thống kê hiệu năng hệ thống.
  - So sánh đối chuẩn (Compare Benchmark): chạy đồng thời cả 6 giải thuật trên cùng tập tiến trình đầu vào và thiết lập bảng xếp hạng tối ưu dựa trên thời gian chờ trung bình.
  - Trình diễn mô phỏng diễn biến CPU từng xung nhịp đồng hồ và trực quan hóa hàng đợi Ready Queue.
- **Quản lý, đồng bộ và tương tác bộ dữ liệu (Datasets & Community)**:
  - Quản lý danh mục bộ dữ liệu cá nhân (Private) và bộ dữ liệu công khai (Public); hỗ trợ nạp dữ liệu nâng cao từ các định dạng tệp tin thông dụng: JSON, XML, CSV, TXT.
  - Cơ chế tự động đồng bộ (Auto-sync) gắn liền số hiệu phiên bản (`version`), theo dõi trạng thái chỉnh sửa (dirty tracking) và cảnh báo bảo vệ dữ liệu khi đóng cửa sổ làm việc.
  - Tính năng đánh dấu sao yêu thích (Dataset Star/Unstar), lọc danh sách theo mức độ yêu thích (`TOP_STAR`, `STARED`).
- **Thống kê hoạt động và bảng xếp hạng (Analytics & Contributions)**:
  - Màn hình bảng xếp hạng Contributions: tôn vinh các bộ dữ liệu được cộng đồng đánh giá cao nhất (Top Star) và được tải sử dụng nhiều nhất (Top Usage).
  - Màn hình tài khoản: tích hợp biểu đồ cột trực quan hóa tần suất thực nghiệm thuật toán thành công trong 7 ngày gần nhất theo múi giờ địa phương (`Asia/Ho_Chi_Minh`).
- **Giao diện người dùng hiện đại và ổn định luồng**:
  - Giao diện JavaFX 17+ thiết kế theo phong cách kính mờ Liquid Glass / Glassmorphism, tích hợp thanh tiêu đề cửa sổ không viền tùy biến (Custom Window Chrome) và bộ font Google Sans.
  - Luồng giao diện bất đồng bộ hoàn toàn: các yêu cầu mạng được xử lý dưới nền; áp dụng định danh thế hệ phản hồi (Generation Token) nhằm triệt tiêu hiện tượng cập nhật nhầm màn hình khi người dùng chuyển tab nhanh, bảo đảm ứng dụng không bao giờ bị văng (crash) hay đóng băng.

#### b. Các nội dung nằm ngoài phạm vi giải quyết (Out-of-Scope)
- Hệ thống không hỗ trợ đồ thị có cạnh mang trọng số âm hoặc chu trình âm (các thuật toán như Bellman-Ford, Floyd-Warshall không thuộc phạm vi nghiên cứu).
- Hệ thống không hỗ trợ các thuật toán lập lịch thời gian thực cứng (như Rate Monotonic, Earliest Deadline First).
- Client không chứa logic tính toán dự phòng ngoại tuyến: khi mất kết nối mạng, Client sẽ thông báo lỗi truyền thông chứ không tự ý tính toán kết quả cục bộ.
- Hệ thống chưa triển khai kiến trúc cụm máy chủ phân tán (Clustering) hoặc cân bằng tải (Load Balancer); phiên bản hiện hành tập trung tối ưu hóa mô hình Client – Single Server kết nối cơ sở dữ liệu PostgreSQL.

---

## 1.3. Chức năng chính

### 1.3.1. Phân hệ máy trạm (Client)

1. **Quản lý danh tính và bảo mật phiên**:
   - **Xác thực**: Giao diện Đăng ký tài khoản mới, Đăng nhập hệ thống hoặc kích hoạt chế độ Dùng thử (Use Trial).
   - **Bảo mật tài khoản**: Xem và chỉnh sửa thông tin hồ sơ; giao diện liên kết hòm thư điện tử; modal xác nhận đổi mật khẩu bảo mật qua mã OTP 6 chữ số.
   - **Giám sát kết nối**: Theo dõi trạng thái kết nối mạng thời gian thực, hiển thị trạng thái đồng bộ dữ liệu và hiển thị hộp thoại đăng nhập lại giữ nguyên bản nháp khi xảy ra ngắt kết nối.
2. **Không gian làm việc Đồ thị (Graph Workspace)**:
   - **Nhập liệu**: Thêm đỉnh, thêm cạnh thủ công trên bảng dữ liệu, nạp tệp nâng cao hoặc chọn nhanh dữ liệu mẫu.
   - **Thiết lập tham số**: Lựa chọn giải thuật (Dijkstra, A\*), chế độ đồ thị (Có hướng / Vô hướng), chỉ định đỉnh nguồn và đỉnh đích.
   - **Canvas trực quan**: Hiển thị mạng đỉnh - cạnh sinh động; hỗ trợ chuột kéo thả đỉnh di chuyển tự do; tô sáng đường đi ngắn nhất tìm được; hỗ trợ xuất sơ đồ ra tệp ảnh PNG.
   - **Trình chiếu diễn tiến giải thuật**: Mở modal mô phỏng từng bước hiển thị quá trình mở rộng tập đỉnh, nhãn khoảng cách tạm thời và hàng đợi ưu tiên với bộ nút điều khiển phát lại trực quan.
3. **Không gian làm việc Lập lịch CPU (CPU Workspace)**:
   - **Quản lý tiến trình**: Bảng dữ liệu trực quan cho phép thêm, sửa, xóa tiến trình (Name, Arrival Time, Burst Time, Priority); hỗ trợ tải tệp cấu hình XML, JSON, CSV.
   - **Thiết lập điều độ**: Lựa chọn 1 trong 6 thuật toán; tùy chỉnh Time Quantum cho Round Robin; thiết lập quy tắc ưu tiên; cấu hình 3 hàng đợi và chu kỳ Boost cho MLFQ.
   - **Hiển thị kết quả**: Biểu đồ Gantt trực quan; bảng tổng hợp chi tiết các chỉ số hiệu năng từng tiến trình và giá trị trung bình toàn hệ thống.
   - **So sánh đối chuẩn (Compare Benchmark)**: Kích hoạt chạy đồng thời cả 6 giải thuật trên cùng tập dữ liệu, xuất bảng đối chiếu xếp hạng thời gian chờ trung bình và trực quan hóa toàn bộ các biểu đồ Gantt tương ứng.
   - **Mô phỏng xung nhịp**: Trình chiếu chi tiết trạng thái bộ xử lý CPU và hàng đợi Ready Queue tại từng thời điểm nhịp clock.
4. **Thư viện bộ dữ liệu (Dataset Library)**:
   - Duyệt danh mục dữ liệu cá nhân, dữ liệu hệ thống và dữ liệu công khai từ cộng đồng.
   - Tìm kiếm nhanh, lọc theo loại giải thuật, lọc theo phạm vi hiển thị; nạp nhanh vào workspace hoặc lưu bản sao độc lập.
   - Thực hiện thao tác đánh dấu sao yêu thích (Star / Unstar) cho các bộ dữ liệu.
5. **Đóng góp và Thống kê (Contributions & Account Analytics)**:
   - Màn hình Contributions tổng hợp bảng xếp hạng Top 10 bộ dữ liệu được Star nhiều nhất và Top 10 bộ dữ liệu có lượt dùng cao nhất.
   - Màn hình Account tích hợp biểu đồ cột thể hiện mật độ chạy thuật toán trong 7 ngày gần nhất của tài khoản.

### 1.3.2. Phân hệ máy chủ (Server)

1. **Giao tiếp mạng và bảo mật tầng truyền dẫn**:
   - Lắng nghe kết nối TCP trên cổng mặc định `5050`; quản lý vòng đời socket và cách ly ngữ cảnh phiên làm việc (`ConnectionContext`) cho từng client.
   - Thực thi quy trình bắt tay an toàn (Handshake): tiếp nhận và giải mã khóa phiên bằng RSA-3072 OAEP SHA-256; thiết lập cặp khóa mã hóa đối xứng AES-256-GCM riêng biệt cho hai chiều gửi/nhận.
   - Phân tích và đóng gói khung truyền dữ liệu theo cơ chế tiền tố độ dài (Length-prefixed Frame), kiểm tra tính toàn vẹn bằng thẻ xác thực GCM Tag và bộ đếm tuần tự (Sequence Number).
2. **Điều phối yêu cầu và quản lý tài nguyên (Dispatcher & Concurrency)**:
   - Bộ điều phối yêu cầu (`OperationDispatcher`) rà soát mã phép toán (`operation`), kiểm tra quyền truy cập tương ứng với danh tính phiên.
   - Quản lý luồng xử lý bằng `ThreadPoolExecutor` kết hợp hàng đợi tác vụ có giới hạn (`ArrayBlockingQueue`), chủ động từ chối yêu cầu bằng mã lỗi `SERVER_BUSY` khi máy chủ chạm ngưỡng quá tải.
   - Bộ giám sát thời gian thực thi (Watchdog): kiểm soát thời hạn tính toán tối đa theo đồng hồ đơn điệu (`System.nanoTime()`); tự động hủy luồng nếu tác vụ vượt quá ngưỡng thời gian hoặc phát hiện kết nối máy trạm đã ngắt đột ngột.
3. **Động cơ giải thuật lõi (Algorithm Core Engine)**:
   - Kiểm tra tính hợp lệ nghiệp vụ sâu (Deep Validation): rà soát ràng buộc đồ thị (tính liên thông yếu, trọng số, số lượng đỉnh) và tiến trình CPU (thời gian đến, thời gian chạy, số lượng tiến trình).
   - Thực thi tính toán đường đi ngắn nhất (Dijkstra, A\*) và điều độ tiến trình (FCFS, SJF, Priority, RR, SRTF, MLFQ); sinh ma trận dữ liệu diễn biến mô phỏng (Trace Generation) đóng gói thành các khung hình tuần tự phục vụ phát lại.
4. **Dịch vụ xác thực và thư điện tử (Auth & SMTP Email Service)**:
   - Băm mật khẩu người dùng với giải thuật `PBKDF2WithHmacSHA256` 600.000 vòng lặp kết hợp muối ngẫu nhiên 16-byte; bảo vệ an toàn trước các hình thức tấn công dò mật khẩu.
   - Tích hợp dịch vụ máy chủ thư điện tử chuẩn SMTP thông qua thư viện Jakarta Mail; định dạng nội dung thư HTML thẩm mỹ chứa mã OTP xác thực đổi mật khẩu.
   - Quản lý bộ nhớ đệm OTP (`EmailOtpStore`): sinh mã ngẫu nhiên 6 chữ số, thiết lập thời gian sống (TTL) 5 phút và áp dụng khoảng thời gian chờ (cooldown) ngăn chặn hành vi gửi thư rác liên tục.
5. **Tầng lưu trữ cơ sở dữ liệu (Persistence Layer)**:
   - Kết nối cơ sở dữ liệu PostgreSQL thông qua Connection Pool HikariCP hiệu năng cao.
   - Quản lý các bảng dữ liệu cốt lõi: người dùng (`users`), bộ dữ liệu (`datasets`), lịch sử nạp (`dataset_load_events`), bản ghi kiểm soát trùng lặp (`idempotency_records`), đánh dấu sao (`dataset_stars`), và nhật ký sử dụng thuật toán (`account_usages`).
   - Tự động di trú và đồng bộ cấu trúc bảng cơ sở dữ liệu bằng công cụ Flyway Migration (từ phiên bản cơ sở V1 đến các bản nâng cấp mở rộng V2, V3, V4).

---

## 1.4. Tính năng nâng cao

Bên cạnh việc đáp ứng đầy đủ và chặt chẽ các yêu cầu nghiệp vụ bắt buộc của đề tài, nhóm phát triển đã chủ động nghiên cứu, thiết kế và hiện thực thêm nhiều tính năng kỹ thuật nâng cao mang tính thực tiễn cao:

### 1. Kênh truyền thông bảo mật lai cấp doanh nghiệp (Custom Hybrid Encryption Protocol)
- Thay vì sử dụng socket TCP truyền văn bản thô (Plaintext) như đa phần các đồ án thông thường, nhóm đã tự thiết kế một giao thức bảo mật tầng ứng dụng toàn diện:
  - **Bắt tay mật mã phi đối xứng**: Sử dụng thuật toán RSA với kích thước khóa 3072-bit, cơ chế đệm tối ưu hóa an toàn RSA-OAEP kết hợp hàm băm SHA-256 để trao đổi bí mật phiên (Session Secret).
  - **Chống tấn công trung gian (Man-In-The-Middle - MITM)**: Phía Client áp dụng kỹ thuật ghim khóa công khai máy chủ (Public Key Pinning) dựa trên mã băm SHA-256 SPKI fingerprint, bảo đảm Client chỉ kết nối với đúng Server tin cậy đã được cấu hình từ trước.
  - **Mã hóa đối xứng có xác thực (AEAD)**: Toàn bộ tải tin (payload) được bảo vệ bằng giải thuật mã hóa khối AES-256-GCM. Mỗi gói tin gửi đi đều đi kèm tiêu đề xác thực AAD 29-byte, thẻ xác thực dữ liệu (Authentication Tag) 16-byte và bộ đếm tuần tự (Monotonic Sequence Counter) biến thiên cho từng khung truyền, triệt tiêu hoàn toàn nguy cơ nghe lén, sửa đổi gói tin hoặc tấn công phát lại (Replay Attack).

### 2. Xác thực đổi mật khẩu hai bước qua Email OTP chuẩn SMTP
- Hiện thực hoàn chỉnh dịch vụ gửi thư điện tử tương thích hoàn toàn với chuẩn gửi mail của Google (Gmail SMTP) và hỗ trợ kiểm thử tự động độc lập qua GreenMail.
- Quy trình thay đổi mật khẩu được thiết kế chặt chẽ theo tiêu chuẩn bảo mật hiện đại:
  1. Người dùng thực hiện liên kết hòm thư điện tử chính chủ với tài khoản.
  2. Khi có yêu cầu đổi mật khẩu, máy chủ sinh mã số ngẫu nhiên 6 chữ số có hiệu lực trong 5 phút và tự động gửi thư xác nhận; giao diện hiển thị địa chỉ email dưới dạng che giấu một phần (Masked Email, ví dụ: `nh***@gmail.com`) nhằm bảo vệ quyền riêng tư.
  3. Sau khi xác minh mã OTP chính xác, máy chủ cấp phát một vé ủy quyền ngắn hạn (Grant Token) dùng một lần để Client gửi kèm yêu cầu đổi mật khẩu mới, ngăn chặn hoàn toàn việc kẻ xấu giả mạo yêu cầu trực tiếp qua API.

### 3. Cơ chế kiểm soát phiên bản và lưu trữ bền vững (Enterprise Data Persistence)
- **Khóa lạc quan (Optimistic Locking)**: Mỗi bộ dữ liệu được quản lý bằng số hiệu phiên bản tăng dần (`version`). Khi người dùng lưu chỉnh sửa, Server kiểm tra số hiệu phiên bản kỳ vọng; nếu phát hiện dữ liệu đã bị sửa đổi từ một phiên làm việc khác, yêu cầu sẽ bị từ chối với mã lỗi `CONFLICT`, tránh việc ghi đè âm thầm làm mất mát dữ liệu.
- **Thực thi an toàn chống trùng lặp (Idempotency Control)**: Mọi thao tác ghi dữ liệu đều được gắn kèm một khóa định danh duy nhất (`idempotencyKey`). Nếu xảy ra sự cố chập chờn đường truyền khiến Client phải gửi lại yêu cầu (retry), Server sẽ nhận biết yêu cầu đã được xử lý thành công trước đó và trả lại kết quả tức thì mà không thực hiện ghi trùng lặp bản ghi trong cơ sở dữ liệu.
- **Cơ chế tự động đồng bộ (Auto-Sync & Dirty Tracking)**: Hệ thống tự động phát hiện mọi thay đổi trên giao diện nhập liệu hoặc tham số thuật toán, đánh dấu trạng thái chờ lưu và tự động cập nhật ngầm lên máy chủ ngay khi thao tác phân tích giải thuật hoàn tất thành công.

### 4. Mạng xã hội tương tác dữ liệu giải thuật (Dataset Star & Public Rankings)
- Bổ sung bảng liên kết `dataset_stars` trong cơ sở dữ liệu (Flyway migration `V3__add_dataset_stars.sql`), cho phép cộng đồng người dùng đánh giá và đánh dấu sao yêu thích các bộ dữ liệu chất lượng cao.
- Xây dựng màn hình **Contributions** cung cấp hai bảng xếp hạng thời gian thực:
  - **Top Star**: Tôn vinh các bộ dữ liệu nhận được nhiều lượt yêu thích nhất.
  - **Top Usage**: Thống kê các bộ dữ liệu có tần suất nạp và chạy thực nghiệm cao nhất hệ thống.

### 5. Hệ thống thống kê phân tích hoạt động người dùng (Account Usage Analytics)
- Bổ sung bảng ghi nhận vết thực thi `account_usages` (Flyway migration `V4__add_account_usages.sql`) có nhiệm vụ tự động lưu lại định danh mỗi lượt chạy thuật toán thành công của tài khoản.
- Tích hợp biểu đồ thống kê chuyên dụng ngay trong tab thông tin cá nhân của Client, trực quan hóa cường độ thực nghiệm thuật toán của người dùng trong khoảng thời gian 7 ngày gần nhất theo múi giờ địa phương (`Asia/Ho_Chi_Minh`).

### 6. Mở rộng giải thuật chuyên sâu & Trình mô phỏng chi tiết
- **Thuật toán Đồ thị A\***: Triển khai thuật toán tìm kiếm thông minh A\* kết hợp hàm Heuristic đánh giá khoảng cách hình học thực tế giữa các đỉnh trên không gian tọa độ 2D, cho phép người học so sánh sự khác biệt về số lượng đỉnh cần duyệt giữa Dijkstra và A\*.
- **Thuật toán lập lịch nâng cao MLFQ (Multi-Level Feedback Queue)**: Cài đặt thuật toán lập lịch phức tạp nhất trong lý thuyết hệ điều hành với mô hình 3 hàng đợi ưu tiên giảm dần, thời gian lượng tử hóa (quantum) linh hoạt tại từng mức và cơ chế tự động nâng mức ưu tiên định kỳ (Priority Boost) nhằm giải quyết triệt để tình trạng đói tiến trình (starvation).
- **Bộ máy sinh vết thực thi (Trace Generator)**: Tự động ghi lại toàn bộ trạng thái biến thiên tại từng bước chạy của thuật toán, cho phép người dùng điều khiển luồng mô phỏng tiến/lùi mượt mà mà không làm tiêu tốn tài nguyên tính toán lặp lại tại máy chủ.

### 7. Trải nghiệm giao diện người dùng cao cấp (Modern Liquid Glass & Window Chrome)
- **Thiết kế giao diện hiện đại Liquid Glass**: Toàn bộ các màn hình đăng nhập, trang chủ, không gian làm việc đồ họa và modal hội thoại đều được áp dụng ngôn ngữ thiết kế kính mờ (Glassmorphism), hệ màu sắc Dreamy Lavender sang trọng và các hiệu ứng chuyển động mượt mà (Scene Transitions).
- **Thanh tiêu đề cửa sổ không viền tùy biến (Custom Window Chrome)**: Hiện thực lớp `WindowChrome` thay thế hoàn toàn thanh tiêu đề thô sơ mặc định của hệ điều hành, hỗ trợ đầy đủ các thao tác kéo thả di chuyển cửa sổ, thu nhỏ (minimize), phóng to toàn màn hình (maximize) và đóng ứng dụng.
- **Tích hợp bộ nhận diện hình ảnh chất lượng cao**: Bổ sung bộ font chữ hiện đại Google Sans (`GoogleSans-Bold.ttf`, `GoogleSans-Regular.ttf`) và hình nền độ phân giải cao `Wallpaper.png`.
- **An toàn luồng giao diện với thế hệ phản hồi (Generation Token)**: Cơ chế lọc thông minh trên Client giúp loại bỏ hoàn toàn hiện tượng phản hồi mạng cũ cập nhật đè lên không gian làm việc mới khi người dùng thao tác chuyển đổi qua lại nhanh giữa các màn hình, giải quyết triệt để tình trạng văng hoặc xung đột giao diện trên JavaFX.
