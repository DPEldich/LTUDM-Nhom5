# HƯỚNG DẪN VẬN HÀNH KHO DỮ LIỆU TỪ XA QUA GIAO THỨC MÃ HÓA (DATASET REMOTE GUIDE)
## Giao thức TCP v1 Mã hóa RSA-3072 + AES-256 GCM & PostgreSQL Backend (TASK BE-09)

---

### 1. TỔNG QUAN KIẾN TRÚC KHO DỮ LIỆU TỪ XA (OVERVIEW)

**USE-TRIAL — 17/10/2026:** Kết nối chưa đăng nhập được gọi `DATASET_LIST` để xem, tìm kiếm, lọc và phân trang danh sách công khai. Không trả canonicalData/configMetadata, không có quyền chủ sở hữu; tổng số và tìm kiếm không gồm dữ liệu riêng tư. Bộ lọc PRIVATE trả rỗng. `DATASET_GET`, `DATASET_LOAD` và mọi thao tác thay đổi dữ liệu vẫn yêu cầu principal. Trên giao diện Trial, Thêm Graph/Thêm CPU và bốn thao tác trong card vẫn hiện nhưng bị khóa; chọn vùng khóa mở dialog yêu cầu đăng nhập. Quyền hiện có của tài khoản đăng nhập được giữ nguyên.

Kho dữ liệu bài toán thuật toán (`datasets`) trong AlgoVisual đã được chuyển đổi hoàn toàn từ các thẻ tĩnh cục bộ (hardcoded stub cards) sang phân hệ **Thư viện Dữ liệu từ xa đích thực (Authoritative Remote Dataset Library)** kết nối qua giao thức mã hóa TCP v1 (`protocol`):

1. **Không tính toán và không giả lập cục bộ (Authoritative Server Validation & Zero Local Fallback)**:
   - Mọi quy tắc nghiệp vụ về tính hợp lệ của đồ thị và lập lịch CPU được thẩm định và xác thực tập trung, có thẩm quyền duy nhất tại máy chủ `AlgoVisualServer` ([DatasetService.java](file:///D:/AlgoVisual/server/src/main/java/com/algorithmstudio/server/dataset/DatasetService.java)).
   - Client JavaFX chỉ đóng vai trò phân tích cú pháp biểu diễn giao diện (parse representation) và gửi dữ liệu chuẩn tắc (canonical JSON) kèm cấu hình metadata lên máy chủ. Client tuyệt đối không tự tính toán giả kết quả thuật toán khi nạp dữ liệu.
2. **Kênh truyền mã hóa hai đầu (Real Encrypted TCP Transport)**:
   - Tất cả 7 thao tác kho dữ liệu giao tiếp qua kết nối TCP mã hóa được xác thực bằng RSA-3072 bắt tay khóa bất đối xứng và AES-256 GCM cho từng khung tin dữ liệu với mã định danh ghim khóa công khai SHA-256 (Public Key Pinning).
3. **Kiểm soát truy cập nghiêm ngặt theo chủ sở hữu (Multi-Tenant Authorization & Access Control)**:
   - **Định danh chủ sở hữu (owner)**: Trích xuất trực tiếp và có thẩm quyền từ ngữ cảnh phiên kết nối (`ConnectionContext.getPrincipal().getUserId()`), tuyệt đối không chấp nhận định danh người dùng do client tự khai báo trong payload yêu cầu.
   - **Bộ dữ liệu công khai (PUBLIC)**: Mọi người dùng đã xác thực đều có thể xem danh sách (`DATASET_LIST`), đọc chi tiết (`DATASET_GET`) và nạp vào không gian làm việc (`DATASET_LOAD`).
   - **Bộ dữ liệu riêng tư (PRIVATE)**: Chỉ chủ sở hữu mới có thể nhìn thấy trong danh sách, đọc chi tiết, nạp dữ liệu hoặc chỉnh sửa. Bất kỳ người dùng khác truy cập sẽ bị từ chối với lỗi `FORBIDDEN` hoặc `NOT_FOUND`.
   - **Dữ liệu mẫu hệ thống (System Seeds)**: Là các bản ghi có `owner_id IS NULL`, mặc định ở chế độ công khai (`PUBLIC`) và **chỉ đọc tuyệt đối (strictly readonly)**. Mọi thao tác đột biến (`UPDATE`, `DELETE`, `SET_VISIBILITY`) đối với dữ liệu mẫu hệ thống đều bị chặn với lỗi `FORBIDDEN`.
4. **Idempotency giao dịch và xử lý lặp lại an toàn (Transactional Idempotency & 24h Retention)**:
   - Tất cả các thao tác thay đổi trạng thái hoặc tăng biến đếm (`DATASET_CREATE`, `DATASET_UPDATE`, `DATASET_LOAD`) đều yêu cầu khóa `idempotencyKey` hợp lệ (chuỗi tối đa 64 ký tự).
   - Khóa được băm SHA-256 cùng với nội dung payload (`payloadDigest`) và lưu vào bảng `idempotency_records` trong giao dịch có khóa advisory lock (`pg_advisory_xact_lock`).
   - Thử lại (retry) cùng khóa với cùng nội dung trả về nguyên vẹn kết quả lưu trong bộ đệm (cached replay). Thử lại cùng khóa với nội dung khác nhau lập tức bị từ chối với mã lỗi `CONFLICT`.
   - Khi phát lại từ bộ đệm (cached replay), máy chủ luôn kiểm tra lại quyền truy cập hiện tại của người dùng đối với bộ dữ liệu (tránh phát lại khi quyền truy cập đã bị thu hồi).
5. **Đếm lượt nạp chính xác (Authoritative Usage Count)**:
   - Thao tác xem chi tiết `DATASET_GET` **không làm tăng** biến đếm lượt nạp (`usage_count`).
   - Thao tác nạp dữ liệu `DATASET_LOAD` tăng biến đếm `usage_count` đúng 1 lần cho mỗi khóa thao tác (kể cả khi gửi song song nhiều yêu cầu cùng khóa, biến đếm chỉ tăng 1 đơn vị duy nhất).
   - Biến đếm lượt nạp và dữ liệu được lưu bền vững vào PostgreSQL và tồn tại nguyên vẹn sau khi máy chủ khởi động lại.
6. **Kiểm soát phiên bản chống xung đột đồng thời (Optimistic Concurrency Control)**:
   - Thao tác cập nhật (`DATASET_UPDATE`) và chia sẻ (`DATASET_SET_VISIBILITY`) yêu cầu số phiên bản dương (`version > 0`).
   - Máy chủ kiểm tra phiên bản nguyên tử trong câu lệnh SQL `UPDATE ... WHERE id = ? AND version = ?`. Nếu phiên bản không khớp, máy chủ phản hồi trung thực mã lỗi `CONFLICT`.

---

### 2. CHI TIẾT 7 THAO TÁC KHO DỮ LIỆU TRÊN DÂY TRUYỀN (WIRE PROTOCOL)

Toàn bộ 7 thao tác tuân thủ nghiêm ngặt chuẩn định dạng phong bì Protocol v1 ([OPERATION_SCHEMAS.md](file:///D:/AlgoVisual/docs/backend/OPERATION_SCHEMAS.md)):

| Thao tác (Operation) | Mã giao thức (OpCode) | Đối tượng yêu cầu (Request DTO) | Đối tượng phản hồi (Response DTO) | Quy tắc bảo mật & Tính chất |
| :--- | :--- | :--- | :--- | :--- |
| **1. Danh sách** | `DATASET_LIST` | `DatasetListRequestDto` | `DatasetListResponseDto` | Phân trang, lọc theo loại (`GRAPH`/`CPU`/`ALL`), lọc quyền (`PUBLIC`/`PRIVATE`/`ALL`), tìm kiếm; chỉ hiển thị dữ liệu công khai + dữ liệu riêng tư của chính người gọi. |
| **2. Xem chi tiết** | `DATASET_GET` | `DatasetGetRequestDto` | `DatasetDetailDto` | Đọc dữ liệu chi tiết; không tăng `usage_count`; chặn `FORBIDDEN` nếu là private của người khác. |
| **3. Nạp dữ liệu** | `DATASET_LOAD` | `DatasetLoadRequestDto` | `DatasetDetailDto` | Tăng `usage_count` đúng 1 lần; có idempotency key; re-check quyền truy cập khi replay. |
| **4. Tạo mới** | `DATASET_CREATE` | `DatasetCreateRequestDto` | `DatasetDetailDto` | Thẩm định đồ thị (>=10 đỉnh, không cô lập, trọng số >=0) hoặc CPU (>=4 tiến trình, arrival >=0, burst >0); whitelist metadata; idempotency key. |
| **5. Cập nhật** | `DATASET_UPDATE` | `DatasetUpdateRequestDto` | `DatasetDetailDto` | Chỉ chủ sở hữu; tăng version + 1; kiểm tra xung đột version `CONFLICT`; cấm sửa system seed; idempotency key. |
| **6. Xóa dữ liệu** | `DATASET_DELETE` | `DatasetDeleteRequestDto` | `SuccessResponseDto` | Chỉ chủ sở hữu; cấm xóa system seed; xóa toàn bộ liên kết nạp (`cascade`). |
| **7. Đổi quyền hiển thị** | `DATASET_SET_VISIBILITY` | `DatasetSetVisibilityRequestDto` | `DatasetSummaryDto` | Chỉ chủ sở hữu; chuyển đổi giữa `PUBLIC` và `PRIVATE`; kiểm tra xung đột version `CONFLICT`. |

---

### 3. QUY TẮC THẨM ĐỊNH NỘI DUNG VÀ CẤU HÌNH (AUTHORITATIVE VALIDATION)

#### 3.1. Dữ liệu chuẩn tắc Đồ thị (GRAPH Canonical Data):
- **Số đỉnh tối thiểu**: Đồ thị phải chứa ít nhất **10 đỉnh** (`nodes.length >= 10`).
- **Không có đỉnh cô lập**: Mỗi đỉnh trong danh sách đỉnh phải có ít nhất một cạnh vào hoặc cạnh ra kết nối với các đỉnh khác.
- **Trọng số cạnh không âm**: Mọi cạnh `[u, v, weight]` phải có trọng số $weight \ge 0$.
- **Đỉnh nguồn & Đích tồn tại**: Nếu có chỉ định `source` và `destination`, cả hai đỉnh này phải nằm trong danh sách đỉnh `nodes`.
- **Danh sách trắng Metadata Đồ thị**:
  - `algorithm`: Chuỗi hợp lệ (`"Dijkstra"`, `"A*"`).
  - `mode`: Chuỗi hợp lệ (`"Directed"`, `"Undirected"`).
  - `source`: Chuỗi tên đỉnh nguồn.
  - `destination`: Chuỗi tên đỉnh đích.
  - Mọi trường lạ khác ngoài 4 trường trên đều bị từ chối với lỗi `BAD_REQUEST` hoặc `VALIDATION_FAILED`.

#### 3.2. Dữ liệu chuẩn tắc Lập lịch CPU (CPU Canonical Data):
- **Số tiến trình tối thiểu**: Phải chứa ít nhất **4 tiến trình** (`processes.length >= 4`).
- **Thời điểm đến (Arrival time)**: $arrival \ge 0$ cho từng tiến trình.
- **Thời gian thực thi (Burst time)**: $burst > 0$ cho từng tiến trình.
- **Danh sách trắng Metadata CPU**:
  - `algorithm`: Chuỗi hợp lệ (`"FCFS"`, `"SJF"`, `"Priority"`, `"RR"`, `"SRTF"`, `"MLFQ"`).
  - `quantum`: Số nguyên dương $> 0$ (áp dụng cho thuật toán Round Robin).
  - `priorityMode`: Chuỗi hợp lệ (`"Lower number = higher priority"` hoặc `"Higher number = higher priority"`).
  - `mlfqQ0`, `mlfqQ1`, `mlfqQ2`: Số nguyên dương $> 0$ (áp dụng cho MLFQ).
  - `mlfqBoost`: Số nguyên dương $> 0$ (áp dụng cho MLFQ).

---

### 4. THIẾT KẾ PHÂN HỆ CLIENT VÀ GIAO DIỆN ĐỒ HỌA (CLIENT INTEGRATION)

#### 4.1. Lớp Adapter từ xa (`RemoteDatasetClient`)
Singleton [RemoteDatasetClient.java](file:///D:/AlgoVisual/client/src/main/java/com/algorithmstudio/service/remote/RemoteDatasetClient.java) cung cấp cả hai phương thức bất đồng bộ (`*Async` trả về `CompletableFuture<T>`) và đồng bộ có giới hạn thời gian chờ (`getBlocking`):
- Ủy quyền toàn bộ 7 thao tác cho [ClientSessionCoordinator.java](file:///D:/AlgoVisual/client/src/main/java/com/algorithmstudio/service/remote/ClientSessionCoordinator.java).
- Lan truyền cờ hủy (`cancel(true)`) tới tầng transport bên dưới khi caller hủy future.
- Tự động bóc tách (unwrap) phong bì `ResponseEnvelope<T>`, chuyển đổi mã lỗi máy chủ thành `ProtocolSyntaxException` mang đầy đủ thông tin mã lỗi (`ErrorCode`) và chi tiết chẩn đoán (`details`) bằng tiếng Việt thân thiện thông qua `ClientErrorMapper`.

#### 4.2. Bộ điều khiển màn hình Thư viện Dữ liệu (`DatasetsController`)
Lớp [DatasetsController.java](file:///D:/AlgoVisual/client/src/main/java/com/algorithmstudio/controller/DatasetsController.java) quản lý toàn bộ vòng đời của màn hình Datasets:
- **Thay thế hoàn toàn thẻ tĩnh (Dynamic Record Rendering)**: Loại bỏ các thẻ tĩnh cố định; tự động hiển thị danh sách dòng dữ liệu đồ thị (`containerGraphRows`) và CPU (`containerCpuRows`) dựa trên phản hồi thực tế từ máy chủ.
- **Tìm kiếm Debounce ngoài luồng FX**: Thanh tìm kiếm `searchField` lắng nghe thay đổi văn bản, áp dụng cơ chế hoãn 300ms trên bộ luồng daemon giới hạn (`workerExecutor`), tránh gửi yêu cầu liên tục gây nghẽn mạng.
- **Bảo vệ thế hệ yêu cầu đơn điệu (Monotonic Epoch Guard)**:
  - Mỗi khi thay đổi tìm kiếm, chuyển tab lọc (`Tất cả` / `Đồ thị` / `CPU`) hoặc chuyển trang, bộ điều khiển tăng số thế hệ `requestEpoch.incrementAndGet()`.
  - Phản hồi đến trễ từ một thế hệ cũ (stale response) hoặc khi bộ điều khiển đã bị đóng/chuyển trang (`disposed || epoch != requestEpoch.get()`) sẽ bị loại bỏ ngay lập tức, không bao giờ ghi đè lên giao diện hiện tại.
- **Hộp thoại tương tác chuẩn**:
  - Hộp thoại **Lưu bộ dữ liệu**: Cho phép người dùng lưu đồ thị hoặc CPU hiện tại thành bộ dữ liệu mới (với kiểm tra trước phía client tối thiểu 10 đỉnh / 4 tiến trình).
  - Hộp thoại **Chỉnh sửa**: Tải dữ liệu chi tiết hiện tại, cho phép sửa tên và mô tả, tự động phát sinh `idempotencyKey` mới khi nội dung thay đổi.
  - Hộp thoại **Xác nhận xóa**: Xác nhận người dùng trước khi gọi `DATASET_DELETE`.
  - Nút **Chia sẻ / Thu hồi**: Chuyển đổi nhanh quyền hiển thị giữa `PUBLIC` và `PRIVATE`.

#### 4.3. Nạp dữ liệu vào không gian làm việc (`GraphController` & `CpuController`)
Khi người dùng bấm **Nạp** (Load) một bộ dữ liệu từ thư viện:
1. `DatasetsController` gọi `loadAsync(id, idempotencyKey)` để máy chủ tăng biến đếm sử dụng đúng 1 lần và trả về `DatasetDetailDto`.
2. Dữ liệu được chuyển sang `GraphController.loadDataset(detail)` hoặc `CpuController.loadDataset(detail)`.
3. Bộ điều khiển phân tích cú pháp chuẩn tắc, khôi phục các tham số thuật toán (chế độ, nguồn, đích, quantum, priorityMode) và dựng lại mô hình trực quan trên Canvas / Bảng tiến trình.
4. **Không tính toán giả (No fake computed result)**: Các chỉ số kết quả (độ dài đường đi, chi phí, thời gian chờ trung bình, thời gian hoàn thành) được thiết lập về trạng thái mặc định chưa giải (`"—"`, `"Chưa phân tích"`). Chỉ khi người dùng bấm **Chạy** (Run / Solve), thuật toán mới được gửi lên máy chủ để tính toán đích thực.

---

### 5. HƯỚNG DẪN KIỂM THỬ VÀ XÁC MINH (VERIFICATION)

#### 5.1. Chạy bài kiểm thử máy chủ tích hợp mã hóa TCP (Server Dataset TCP Integration Test):
```powershell
.\mvnw.cmd test "-Dtest=ServerDatasetTcpIntegrationTest" "-Dsurefire.failIfNoSpecifiedTests=false" -pl server -am
```
*Kết quả xác minh*: 9/9 bài kiểm thử đạt (`BUILD SUCCESS`). Bao gồm thẩm định xác thực từ chối, tạo mới, kiểm soát truy cập 2 người dùng, đếm lượt nạp, xung đột phiên bản, dữ liệu hệ thống chỉ đọc và bảo toàn sau khi máy chủ khởi động lại.

#### 5.2. Chạy bài kiểm thử Client Adapter tích hợp (Client Dataset Remote Adapter Test):
```powershell
.\mvnw.cmd test "-Dtest=ClientDatasetRemoteAdapterTest" "-Dsurefire.failIfNoSpecifiedTests=false" -pl client -am
```
*Kết quả xác minh*: 10/10 bài kiểm thử đạt (`BUILD SUCCESS`). Bao gồm kiểm thử kết nối mã hóa thực tế cho cả 7 thao tác, unwrap lỗi, hủy yêu cầu, nạp dữ liệu không tính toán giả cho Graph/CPU và vòng đời thế hệ đơn điệu của DatasetsController.

#### 5.3. Chạy toàn bộ Reactor kiểm thử chuẩn:
```powershell
.\mvnw.cmd test
```
*Kết quả xác minh*: 372/372 bài kiểm thử đạt (`BUILD SUCCESS`, 0 failures, 0 errors, 0 skipped).

Final2026-10-08 owner verification supersedes counts above: server dataset10 PASS, client dataset14 PASS, full reactor381 PASS. Final affected-client15 PASS after save-payload mapping. See BE_09_OWNER_CLOSEOUT.md for actual coverage/limitations. CPU canonical array/object accepted; save/edit waits asynchronously, navigation/disposal cancels pending requests.
