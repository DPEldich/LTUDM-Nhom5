# HƯỚNG DẪN VẬN HÀNH VÀ KẾT NỐI GUI TỪ XA QUA GIAO THỨC MÃ HÓA (GUI REMOTE GUIDE)
## Giao thức TCP v1 Mã hóa RSA-3072 + AES-256 GCM (TASK BE-08)

---

### 1. TỔNG QUAN KIẾN TRÚC GUI TỪ XA (OVERVIEW)

**USE-TRIAL — 17/10/2026:** Nút chữ xanh pastel `Use Trial` dưới Đăng nhập mở Tổng quan ở trạng thái chưa xác thực, với bốn tab Tổng quan/Đường đi ngắn nhất/Lập lịch CPU/Bộ dữ liệu. Trial tiếp tục gọi server qua kênh mã hóa, không tính toán local. Các chức năng bị khóa vẫn hiện dưới dạng control disabled; wrapper nhận click/Enter/Space mở dialog “Đăng nhập để sử dụng tính năng này”, có Hủy và Đăng nhập. Hủy/Escape giữ dữ liệu; Đăng nhập và nút Thoát cuối sidebar kết thúc Trial, dispose workspace, hủy tác vụ và trở về Form đăng nhập. Lỗi mạng vẫn hiển thị trong Trial để thử lại. Xem ma trận quyền tại `Trial.md` và bằng chứng tại `docs/trial/`.

Hệ thống giao diện người dùng JavaFX (`client`) trong AlgoVisual đã được chuyển đổi hoàn toàn từ mô hình tính toán cục bộ/giả lập sang mô hình **Client-Server từ xa đích thực**:
- **Không có tính toán thuật toán cục bộ trong sản xuất (Zero Local Fallback)**: Mọi thao tác kiểm tra tính hợp lệ và giải thuật đồ thị / lập lịch CPU đều được ủy quyền 100% cho máy chủ `AlgoVisualServer` thông qua giao thức nhị phân mã hóa chuẩn v1 (`protocol`).
- **Phụ thuộc phân hệ sản xuất tinh gọn**: Phân hệ `client/pom.xml` chỉ phụ thuộc vào `protocol` ở phạm vi biên dịch/chạy sản xuất (`compile`). Phân hệ `algorithm-core` được cách ly tuyệt đối trong `<scope>test</scope>` (chỉ dùng cho các runner kiểm thử chất lượng giao diện hoặc fixture kiểm thử).
- **Kênh truyền mã hóa Client-Server (Encrypted Client-Server Channel)**: Mọi liên lạc giữa Client và Server đều đi qua lớp truyền thông bất đồng bộ có giới hạn `ClientAsyncTransport`, được bảo vệ bằng RSA-3072 bắt tay khóa bất đối xứng và AES-256 GCM bảo vệ khung tin dữ liệu (máy chủ giải mã và xử lý yêu cầu) kèm ghim mã khóa công khai (SHA-256 Public Key Pinning).
- **Kiểm tra đầu vào bất đồng bộ ngoài luồng FX (Off-FX Input Validation)**: Khi người dùng chỉnh sửa văn bản hoặc chuyển đổi định dạng, cú pháp được phân tích và chuẩn hóa tức thì trên luồng giao diện trong khi tác vụ kiểm tra nghiệp vụ từ xa (`GRAPH_VALIDATE`, `CPU_VALIDATE`) được gửi tới máy chủ trên luồng nền chuyên dụng (`VALIDATION_EXECUTOR`). Nút Áp dụng (Apply / Apply & Run) tạm thời bị vô hiệu hóa cho đến khi máy chủ phản hồi 0 lỗi. Mọi thao tác gõ phím mới, chuyển tab hoặc đóng modal lập tức hủy bỏ tác vụ đang chạy và loại bỏ triệt để phản hồi muộn (stale responses).
- **Xử lý bất đồng bộ triệt để ngoài luồng JavaFX (Off-FX Threading)**: Không có bất kỳ lệnh gọi chặn `get()`, `join()`, hay `await()` nào được thực thi trên JavaFX Application Thread. Toàn bộ chu trình bắt tay, gửi nhận dữ liệu và ngắt kết nối đều diễn ra trên các luồng worker nền chuyên dụng (`ExecutorService` / `CompletableFuture`).

---

### 2. CẤU HÌNH KẾT NỐI CLIENT (CONFIGURATION)

#### 2.1. Tệp cấu hình mẫu: `config/client.properties.example`
Tệp cấu hình không chứa bí mật mẫu được lưu tại `config/client.properties.example`:
```properties
# Remote Java TCP Server Endpoint
server.host=127.0.0.1
server.port=5050

# Cryptographic Pinning (SHA-256 fingerprint của khóa công khai RSA-3072, 64 ký tự hex)
server.public_key_pin=REPLACE_WITH_SERVER_PUBLIC_KEY_SHA256_HEX_PIN_64_CHARS

# Network Timeouts (mili-giây)
network.connect_timeout_ms=3000
network.handshake_timeout_ms=5000
network.request_timeout_ms=30000

# Client Concurrency Queue (1 in-flight, tối đa 8 yêu cầu xếp hàng)
network.client_queue_capacity=8
```

#### 2.2. Khởi tạo cấu hình thực tế cho môi trường phát triển
1. Sao chép `config/client.properties.example` thành `config/client.properties`:
   ```powershell
   Copy-Item config/client.properties.example config/client.properties
   ```
2. Cập nhật mã PIN thực tế từ máy chủ: Khi máy chủ khởi động, mã PIN SHA-256 (64 ký tự hex) được in ra nhật ký console (hoặc trích xuất từ `ServerKeyManager.getPublicKeyPin()`). Điền mã PIN này vào trường `server.public_key_pin`.
3. **Quy tắc kiểm tra nghiêm ngặt (Fail-Fast Pin Rule)**: Nếu mã PIN bị thiếu, chứa chuỗi giữ chỗ (`REPLACE_WITH...`), hoặc không đúng 64 ký tự hex, `ClientAsyncTransport` sẽ hủy khởi tạo ngay lập tức trước khi mở bất kỳ socket TCP nào ra mạng.

---

### 3. VÒNG ĐỜI PHIÊN LÀM VIỆC VÀ TRẠNG THÁI GIAO DIỆN (SESSION LIFECYCLE)

#### 3.1. Bộ điều phối phiên trung tâm (`ClientSessionCoordinator`)
Mọi trạng thái kết nối và xác thực của client được quản lý tập trung bởi [ClientSessionCoordinator.java](file:///D:/AlgoVisual/client/src/main/java/com/algorithmstudio/service/remote/ClientSessionCoordinator.java):
- **Trạng thái phiên (`SessionState`)**:
  - `DISCONNECTED`: Mất kết nối hoặc chưa đăng nhập. Đèn trạng thái đỏ: `"Mất kết nối máy chủ"`.
  - `CONNECTING`: Đang kết nối hoặc đang thực hiện bắt tay mã hóa / đăng nhập. Đèn trạng thái vàng: `"Đang kết nối máy chủ..."`.
  - `AUTHENTICATED`: Đã xác thực thành công qua máy chủ. Đèn trạng thái xanh: `"Máy chủ trực tuyến"`.
- **Thế hệ phiên (`sessionGeneration`) và Vé đăng nhập (`LoginTicket`)**:
  - Mỗi khi kết nối lại, đăng xuất hoặc hủy tác vụ, số thế hệ phiên được tăng lên (`sessionGeneration.incrementAndGet()`).
  - Giao diện đăng nhập nhận vé tường minh `LoginTicket(future, generation)` được cấp phát nguyên tử dưới khóa, đảm bảo callback chuyển cảnh sang không gian làm việc (`App.enterWorkspace()`) xác định chính xác thế hệ phiên mà không đoán trước hay phụ thuộc độ trễ.
  - Mọi phản hồi mạng muộn (late callbacks) khi hoàn thành sẽ đối chiếu số thế hệ. Nếu thế hệ không khớp, kết quả bị hủy bỏ tức thì, ngăn chặn hoàn toàn hiện tượng ghi đè dữ liệu trang khác hoặc phục hồi phiên trái phép.
- **Bảo vệ hàng đợi bão hòa (Resource-Safe Rejection)**:
  - Thay thế `DiscardOldestPolicy` bằng chiến lược từ chối ném `RejectedExecutionException` và dọn dẹp tác vụ đã hủy.
  - Các thao tác đóng kết nối và dọn dẹp kênh truyền được bảo đảm thực thi qua bộ luồng daemon chuyên dụng mà không bị rò rỉ socket hay kẹt Future.
- **Không tự động đăng nhập khi đăng ký**:
  - Sau khi đăng ký tài khoản thành công qua `AUTH_REGISTER`, phiên làm việc vẫn giữ nguyên trạng thái `DISCONNECTED`. Người dùng phải thực hiện thao tác đăng nhập tường minh (`AUTH_LOGIN`) bằng thông tin đã tạo.
  - Mật khẩu dạng mảng ký tự hoặc ô nhập liệu được xóa sạch ngay khi hoàn tất lệnh gọi; không bao giờ lưu trữ mật khẩu văn bản thô trong bộ nhớ cho việc tự động kết nối lại.

#### 3.2. Hiển thị trạng thái máy chủ trên giao diện chính (`MainController`)
- Đèn trạng thái `serverStatusDot` và nhãn `serverStatusText` ở góc chân trang giao diện được tự động cập nhật qua listener phiên:
  - Khi máy chủ tắt hoặc lỗi kết nối: Đèn đỏ `"Mất kết nối máy chủ"`.
  - Khi đang kết nối: Đèn vàng `"Đang kết nối máy chủ..."`.
  - Khi đã đăng nhập và sẵn sàng: Đèn xanh `"Máy chủ trực tuyến"`.

---

### 4. BẢY THAO TÁC THUẬT TOÁN TỪ XA (7 REMOTE ALGORITHM OPERATIONS)

Các dịch vụ điều phối giao diện được cấu hình để gửi nhận trực tiếp 7 thao tác qua giao thức chuẩn v1:

1. **`GRAPH_VALIDATE`** ([RemoteGraphValidationService.java](file:///D:/AlgoVisual/client/src/main/java/com/algorithmstudio/service/remote/RemoteGraphValidationService.java)):
   - Kiểm tra đồ thị có hướng và vô hướng (hỗ trợ $\ge 10$ đỉnh).
   - Kiểm tra tính hợp lệ của đỉnh nguồn/đích, phát hiện đỉnh cô lập và trọng số không hợp lệ từ xa.
2. **`GRAPH_SOLVE`** ([RemoteAlgorithmClient.java](file:///D:/AlgoVisual/client/src/main/java/com/algorithmstudio/service/remote/RemoteAlgorithmClient.java)):
   - Tìm đường đi ngắn nhất với Dijkstra và A*.
   - **Bảo toàn chi phí 64-bit phi tổn thất (Lossless 64-bit `totalCost`)**: Hỗ trợ chi phí đường đi vượt ngưỡng $2^{31}-1$ (đã kiểm chứng thực tế với giá trị $19,327,352,823\text{ L}$). Trường hiển thị thích ứng mà không bị tràn số nguyên âm hay ném lỗi thu hẹp kiểu dữ liệu bất thường.
3. **`GRAPH_TRACE`** ([RemoteGraphTraceProvider.java](file:///D:/AlgoVisual/client/src/main/java/com/algorithmstudio/service/remote/RemoteGraphTraceProvider.java)):
   - Nhận chuỗi khung hình mô phỏng thuật toán từ máy chủ để tái hiện trên giao diện hoạt họa Canvas mà không cần chạy lại động cơ đồ thị.
4. **`CPU_VALIDATE`** ([RemoteCpuValidationService.java](file:///D:/AlgoVisual/client/src/main/java/com/algorithmstudio/service/remote/RemoteCpuValidationService.java)):
   - Kiểm tra tính hợp lệ của danh sách tiến trình (thời điểm đến $\ge 0$, burst $> 0$, số lượng từ 4 đến 1,000 tiến trình).
5. **`CPU_SCHEDULE`** ([RemoteAlgorithmClient.java](file:///D:/AlgoVisual/client/src/main/java/com/algorithmstudio/service/remote/RemoteAlgorithmClient.java)):
   - Thực thi cả 6 thuật toán kinh điển: FCFS, SJF, Priority, Round Robin, SRTF, MLFQ.
   - Nhận biểu đồ Gantt chuẩn xác kèm thời gian chờ trung bình và thời gian lưu lại trung bình.
6. **`CPU_COMPARE`** ([RemoteCpuComparisonService.java](file:///D:/AlgoVisual/client/src/main/java/com/algorithmstudio/service/remote/RemoteCpuComparisonService.java)):
   - So sánh đồng thời cả 6 thuật toán CPU trên cùng một cấu hình tiến trình.
   - Trả về số liệu biểu đồ và thứ tự xếp hạng từ 1 đến 6 (hỗ trợ đồng hạng công bằng).
7. **`CPU_TRACE`** ([RemoteCpuSimulationTraceProvider.java](file:///D:/AlgoVisual/client/src/main/java/com/algorithmstudio/service/remote/RemoteCpuSimulationTraceProvider.java)):
   - Nhận chuỗi sự kiện mô phỏng và các mốc checkpoint định kỳ (bao gồm checkpoint 0 và 128) để tái hiện hoạt họa biểu đồ Gantt theo thời gian thực.

---

### 5. HÀNH VI KHI MẤT KẾT NỐI VÀ XỬ LÝ LỖI (OFFLINE & ERROR HANDLING)

1. **Hành vi trung thực khi mất kết nối (Honest Offline Behavior)**:
   - Khi tắt máy chủ (`Server OFF`), mọi thao tác yêu cầu thuật toán hoặc xác thực mới đều phát sinh lỗi mạng trung thực, **tuyệt đối không âm thầm sinh kết quả tính toán cục bộ giả**.
   - Dữ liệu thuật toán đã hiển thị trước đó trên màn hình được giữ nguyên làm dữ liệu lịch sử trực quan.
2. **Ánh xạ thông điệp tiếng Việt thân thiện (`ClientErrorMapper`)**:
   - Tất cả 15 mã lỗi chuẩn của giao thức (`INVALID_CREDENTIALS`, `UNAUTHENTICATED`, `VALIDATION_FAILED`, `RESOURCE_LIMIT`, `TIMEOUT`, v.v.) được chuyển đổi sang thông điệp tiếng Việt rõ ràng, dễ hiểu.
   - Không để lộ dấu vết ngăn xếp (stacktrace), câu truy vấn SQL hay thông tin nhạy cảm của hệ thống lên giao diện người dùng.

---

### 6. HƯỚNG DẪN KIỂM THỬ VÀ XÁC MINH ĐỘC LẬP (VERIFICATION GUIDE)

#### 6.1. Chạy toàn bộ kiểm thử tự động của Reactor (Surefire XML Verified)
Để kiểm tra tính toàn vẹn của toàn bộ hệ thống (351 bài kiểm thử, 0 lỗi, 0 thất bại):
```powershell
.\mvnw.cmd -q test
```

#### 6.2. Chạy riêng kiểm thử tích hợp GUI Remote Adapter
Để kiểm tra bộ tích hợp 24 ca thử nghiệm mã hóa TCP thực tế của Client:
```powershell
.\mvnw.cmd test -am -pl client "-Dtest=ClientRemoteAdapterIntegrationTest"
```

#### 6.3. Chạy kiểm thử tính phản hồi giao diện, bão hòa hàng đợi và xác thực ngoài luồng JavaFX
Để kiểm tra tính phản hồi (4 bài kiểm thử), cơ chế hủy bỏ tác vụ xác thực lỗi thời và bão hòa hàng đợi:
```powershell
.\mvnw.cmd test -am -pl client "-Dtest=ClientInputValidationResponsivenessTest"
```

#### 6.4. Chạy kiểm thử cô lập phiên và hủy bỏ RPC lỗi thời
Để kiểm tra cơ chế kiểm tra cấu hình nghiêm ngặt và cô lập phiên khi ngắt kết nối:
```powershell
.\mvnw.cmd test -am -pl client "-Dtest=OwnerSessionInvalidationTest"
```

#### 6.5. Chạy kiểm thử ánh xạ dữ liệu thuật toán an toàn
Để kiểm tra ánh xạ chi phí 64-bit và từ chối tràn số nguyên:
```powershell
.\mvnw.cmd test -am -pl client "-Dtest=OwnerRemoteInputMappingTest"
```

#### 6.6. Khởi chạy máy chủ thực tế (Headless Server)
Để khởi chạy máy chủ độc lập trên cổng 5050:
```powershell
.\mvnw.cmd exec:java -pl server "-Dexec.mainClass=com.algorithmstudio.server.ServerApp"
```

#### 6.7. Khởi chạy ứng dụng đồ họa JavaFX Client
Để khởi chạy giao diện đồ họa thực tế kết nối tới máy chủ:
```powershell
.\mvnw.cmd javafx:run -pl client
```

#### 6.8. Giới hạn môi trường và các luồng kiểm thử giao diện thủ công chưa thực hiện
- **Môi trường chạy**: Do môi trường CLI/Agent hoạt động trong chế độ headless (không có màn hình đồ họa vật lý mở liên tục), các bài kiểm thử tự động tập trung vào toàn bộ chu trình xử lý mạng mã hóa TCP, ánh xạ miền dữ liệu, mô phỏng tải lớn và logic chuyển đổi trạng thái của JavaFX.
- **Khuyến nghị kiểm thử thủ công cho Chủ sở hữu**:
  1. Khởi chạy máy chủ bằng lệnh ở mục 6.6.
  2. Khởi chạy giao diện bằng lệnh ở mục 6.7 trên máy trạm có màn hình hiển thị.
  3. Mở tab Đăng ký tài khoản mới $\rightarrow$ Kiểm tra giao diện không tự đăng nhập $\rightarrow$ Đăng nhập với tài khoản vừa tạo $\rightarrow$ Đèn trạng thái chuyển sang xanh `"Máy chủ trực tuyến"`.
  4. Chạy thuật toán Dijkstra trên đồ thị mẫu $\rightarrow$ Quan sát kết quả và bảng mô phỏng.
  5. Thử tắt máy chủ (Ctrl+C trên cửa sổ server) $\rightarrow$ Bấm nút chạy thuật toán lại $\rightarrow$ Quan sát thông báo lỗi tiếng Việt trung thực và đèn trạng thái chuyển sang đỏ `"Mất kết nối máy chủ"`.

## Owner closeout BE-08 (2026-10-08)
Cleanup có 2 worker và hàng đợi 32; admission giới hạn 32 transport sống/đang chờ đóng. Nếu hết chỗ, hãy đợi cleanup xong rồi thử login lại; không tăng hàng đợi vô hạn hay âm thầm tạo thêm kênh. Logout future chỉ hoàn tất sau khi transport đóng. Khi hủy request đang chạy làm mất kênh, phải login mới trước business RPC. Callback Run/Compare/Trace/Profile kiểm tra lại session epoch trên FX. Kiểm thử độc lập 353/353 PASS; xem [BE_08_OWNER_CLOSEOUT.md](BE_08_OWNER_CLOSEOUT.md). Người dùng yêu cầu dừng sau BE-08, chưa làm BE-09.
