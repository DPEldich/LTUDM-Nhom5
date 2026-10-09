# HƯỚNG DẪN KỸ THUẬT GIAO THỨC TÍNH TOÁN THUẬT TOÁN (BE-07 ALGORITHM RPC GUIDE)
## AlgoVisual Protocol v1 Algorithm Execution, Simulation Traces & Comparison Engine

---

### 1. TỔNG QUAN KIẾN TRÚC VÀ NGUYÊN TẮC BẢO MẬT

Hệ thống tính toán thuật toán trên máy chủ AlgoVisual (`server`) được tích hợp chặt chẽ theo đặc tả chuẩn [PROTOCOL_V1.md](file:///D:/AlgoVisual/docs/backend/PROTOCOL_V1.md) (§1, §4.2, §7) và [OPERATION_SCHEMAS.md](file:///D:/AlgoVisual/docs/backend/OPERATION_SCHEMAS.md).

#### Các nguyên lý bất biến:
1. **Cổng kiểm soát xác thực bắt buộc (Authentication Gate)**:
   - Toàn bộ 7 thao tác thuật toán (`GRAPH_VALIDATE`, `CPU_VALIDATE`, `GRAPH_SOLVE`, `CPU_SCHEDULE`, `CPU_COMPARE`, `GRAPH_TRACE`, `CPU_TRACE`) đều yêu cầu kết nối có người dùng đã đăng nhập (`requiresPrincipal == true`).
   - Mọi yêu cầu gửi khi chưa hoàn tất đăng nhập sẽ bị từ chối ngay lập tức ở tầng điều phối `OperationDispatcher` với mã lỗi chuẩn `ErrorCode.UNAUTHENTICATED`.
2. **Thực thi hoàn toàn Headless (Zero JavaFX Dependency)**:
   - Máy chủ tính toán hoạt động thuần túy trên nền tảng máy ảo headless Java tiêu chuẩn (`java.awt.headless=true`).
   - Tuyệt đối không khởi tạo JavaFX Toolkit, Scene Graph hay bất kỳ thành phần giao diện người dùng nào trong `server`, `algorithm-core` và `protocol`.
3. **Mô hình tính toán bất đồng bộ có giới hạn (Bounded Worker Pool & Compute Offloading)**:
   - Luồng I/O mạng (`algovisual-io-worker`) đọc và phân giải yêu cầu, sau đó chuyển giao tác vụ tính toán sang bể tính toán máy chủ (`ServerComputePool`).
   - Thời hạn tính toán tối đa đơn điệu: 10 giây (`10,000 ms`, bao gồm thời gian xếp hàng trong bể tính toán).
   - Phản hồi được ghi ra socket qua luồng riêng biệt (`algovisual-response-writer`) nhằm chống tắc nghẽn luồng đọc mạng.
4. **Hủy bỏ thực tế và giải phóng tài nguyên tức thì (Prompt Worker Cancellation)**:
   - Động cơ thuật toán, dịch vụ tính toán `AlgorithmService`, bộ ánh xạ `DomainWireMapper` và bộ tuần tự hóa `BoundedResponseSerializer` liên tục kiểm tra cờ ngắt (`Thread.currentThread().isInterrupted()`), trạng thái kết nối (`context.isClosed()`), và cờ hủy bỏ (`lifecycle.isCancelled()`) tại các điểm kiểm tra hữu hạn (checkpoints).
   - Khi client ngắt kết nối đột ngột hoặc hết hạn deadline (bị ngắt bởi `deadlineWatchdog`), tác vụ tính toán bị hủy ngay lập tức và luồng worker được giải phóng nhanh chóng để tái sử dụng cho các yêu cầu kế tiếp.
5. **Trần bảo vệ tài nguyên máy chủ và kiểm soát khuếch đại bộ nhớ (Budgets & Amplification Protection)**:
   - Tham số tùy chọn client gửi lên không bao giờ có thể nâng trần máy chủ.
   - Trần mô phỏng đồ thị: Tối đa 40 đỉnh, 120 cạnh, 2,000 khung hình (`frames`).
   - Trần mô phỏng CPU: Tối đa 1,000 tiến trình, 2,000 phân đoạn Gantt, 50,000 sự kiện, 10,000 khung hình, 100,000 thao tác hàng đợi, 200,000 ô checkpoint, 4,000,000 ký tự giải thích. Bước nhảy checkpoint định kỳ: chu kỳ 128 (bao gồm checkpoint tại frame 0 và frame 128).
   - Trần đóng khung truyền thông trên dây dẫn mạng: Giới hạn cứng 16 MiB ($16,777,216$ bytes), bao gồm 45 bytes phụ phí mật mã AES-GCM (4 bytes độ dài khung + 1 byte loại bao thư + 12 bytes IV + 16 bytes GCM tag + 12 bytes phụ phí bao thư). Do đó giới hạn tải trọng payload tối đa là $16,777,171$ bytes.
   - Kiểm soát kích thước gia tăng: `AlgorithmService` ước tính dung lượng serialization tích lũy theo từng khung hình trước khi phân bổ đối tượng DTO đầy đủ. Nếu ước tính vượt quá $16,777,171$ bytes, hệ thống ném ngay `ErrorCode.RESOURCE_LIMIT` thay vì âm thầm cắt ngắn khung hình hoặc cấp phát bộ nhớ bừa bãi.

---

### 2. DANH MỤC 7 THAO TÁC THUẬT TOÁN (ALGORITHM OPERATIONS)

| Thao tác | Request Payload | Response Data | Yêu cầu xác thực | Mục đích nghiệp vụ |
| :--- | :--- | :--- | :---: | :--- |
| `GRAPH_VALIDATE` | `GraphInputDto` | `ValidationResponseDto` | **Có** | Kiểm tra cú pháp, số lượng đỉnh, tính cô lập, trọng số của đồ thị. |
| `CPU_VALIDATE` | `CpuInputDto` | `ValidationResponseDto` | **Có** | Kiểm tra cú pháp, tên tiến trình, thời điểm đến $\ge 0$, thời gian chạy $> 0$. |
| `GRAPH_SOLVE` | `GraphInputDto` | `GraphSolveResponseDto` | **Có** | Giải thuật toán Dijkstra / A* tìm đường đi ngắn nhất hoặc xác định không có đường đi. |
| `CPU_SCHEDULE` | `CpuInputDto` | `CpuScheduleResponseDto` | **Có** | Lập lịch tiến trình đơn thuật toán, tính toán Gantt chart và các chỉ số đo lường. |
| `CPU_COMPARE` | `CpuCompareInputDto` | `CpuCompareResponseDto` | **Có** | So sánh đồng thời cả 6 thuật toán CPU trên cùng một tập dữ liệu đầu vào. |
| `GRAPH_TRACE` | `GraphTraceRequestDto`| `GraphTraceResponseDto` | **Có** | Mô phỏng chi tiết từng bước thuật toán tìm đường trên đồ thị theo khung hình. |
| `CPU_TRACE` | `CpuInputDto` | `CpuTraceResponseDto` | **Có** | Mô phỏng chi tiết từng bước lập lịch CPU với checkpoint trạng thái định kỳ 128 frames. |

---

### 3. QUY CHUẨN DỮ LIỆU ĐẦU VÀO VÀ ĐẶC TẢ VALIDATION

#### 3.1. Đồ thị (Graph Operations)
- **Số lượng đỉnh**: Tối thiểu 10 đỉnh trên endpoint công khai (`nodes.size() >= 10`).
- **Tính cô lập**: Không được chứa đỉnh cô lập (mọi đỉnh phải tham gia ít nhất 1 cạnh).
- **Tính liên thông**: Cho phép các thành phần liên thông tách rời không có đỉnh cô lập; nếu không có đường đi từ `source` đến `destination`, trả về trạng thái hợp lệ `status: "NO_PATH"` và `totalCost: -1` (không coi là lỗi dữ liệu).
- **Đỉnh xuất phát và kết thúc**: Bắt buộc phải tồn tại trong danh sách đỉnh. Khi `source == destination`, trả về `status: "FOUND"`, đường đi gồm đúng đỉnh đó và `totalCost: 0`.
- **Cạnh và trọng số**: Cạnh định dạng mảng tuple 3 phần tử `[u, v, weight]`. Trọng số `weight` phải là số nguyên không âm ($\ge 0$). Cạnh khuyên (`u == v`) và cạnh song song được bảo toàn nguyên vẹn thứ tự `id` từ đầu vào.
- **Trường chi phí**: Chi phí tổng `totalCost` sử dụng kiểu dữ liệu `long` (64-bit), bảo toàn chính xác giá trị vượt dải số nguyên 32-bit (ví dụ $19,327,352,823$).

#### 3.2. Lập lịch CPU (CPU Operations)
- **Số lượng tiến trình**: Tối thiểu 4 tiến trình trên endpoint công khai, tối đa 1,000 tiến trình (`4 <= processes.size() <= 1000`).
- **Thuộc tính tiến trình**:
  - `name`: Duy nhất, không rỗng, không chứa khoảng trắng hai đầu, không trùng với tên bảo lưu `"IDLE"`.
  - `arrival`: Số nguyên không âm ($\ge 0$). **Thời điểm đến bằng 0 là hoàn toàn hợp lệ**.
  - `burst`: Số nguyên dương ($> 0$).
  - `priority`: Mặc định là `1` nếu thiếu trong các thuật toán không sử dụng độ ưu tiên. Bắt buộc cung cấp đối với `Priority` và `CPU_COMPARE`.
- **Sáu thuật toán chuẩn**: `FCFS`, `SJF`, `Priority`, `RR`, `SRTF`, `MLFQ`.
- **Tham số thuật toán**:
  - `quantum` (cho RR): Mặc định là `3` (phải $> 0$).
  - `priorityMode`: Đúng 2 chuỗi quy chuẩn `"Lower number = higher priority"` hoặc `"Higher number = higher priority"`.
  - `mlfqQ0`, `mlfqQ1`, `mlfqQ2`, `mlfqBoost`: Mặc định lần lượt là `2`, `4`, `8`, `20` (tất cả phải $> 0$).
- **Đặc tả so sánh (`CPU_COMPARE`)**: Bỏ qua trường thuật toán đơn lẻ; luôn tính toán đồng bộ cả 6 thuật toán trên cùng một ảnh chụp cấu hình bất biến (`CpuSimulationSnapshotDto`). Bảng xếp hạng và tập thuật toán tốt nhất (`bestWaitAlgorithms`, `bestTurnaroundAlgorithms`) sử dụng ngưỡng dung sai bằng nhau $10^{-9}$.

---

### 4. MÃ LỖI VÀ XỬ LÝ NGOẠI LỆ

Tuân thủ nghiêm ngặt bảng mã lỗi [ErrorCode.java](file:///D:/AlgoVisual/protocol/src/main/java/com/algorithmstudio/protocol/error/ErrorCode.java):

| Tình huống ngoại lệ | Mã lỗi phản hồi | Quy chuẩn chi tiết |
| :--- | :--- | :--- |
| Chưa đăng nhập | `UNAUTHENTICATED` | Trả về trước khi thực thi bất kỳ bộ xử lý nào. |
| Dữ liệu kiểm tra không hợp lệ (Run / Compare / Trace) | `VALIDATION_FAILED` | Đi kèm danh sách chi tiết `details: [ { field, severity, message } ]`. Tuyệt đối không dùng mã lỗi tự chế `VALIDATION_ERROR`. |
| Vượt trần tài nguyên / tràn timeline / vượt số lượng tiến trình / phình to tải trọng dây dẫn | `RESOURCE_LIMIT` | Áp dụng khi vượt quá trần cấu hình máy chủ, số tiến trình $> 1000$, tổng timeline $> 2^{31}-1$, hoặc ước tính wire payload $> 16,777,171$ bytes. Không trả về `INTERNAL_ERROR`. |
| Lỗi cú pháp JSON / sai cấu trúc bao thư / sai kiểu dữ liệu số trên dây | `BAD_REQUEST` | Xử lý fail-closed an toàn, phản hồi mã lỗi `BAD_REQUEST` nhưng vẫn bảo toàn kênh truyền TCP mã hóa cho các yêu cầu hợp lệ tiếp theo (như `PING`). |
| Quá hạn tính toán 10 giây | `TIMEOUT` | Bị ngắt bởi bộ giám sát thời hạn đơn điệu `deadlineWatchdog`. |
| Dịch vụ chưa cấu hình | `INTERNAL_ERROR` | Thông báo thành thật dịch vụ chưa được cấu hình, không giả mạo thành công. |

---

### 5. VÍ DỤ TƯƠNG TÁC GIAO THỨC (WIRE EXAMPLES)

#### 5.1. Yêu cầu `GRAPH_SOLVE` (Dijkstra)
```json
{
  "version": 1,
  "requestId": "9b1deb4d-3b7d-4bad-9bdd-2b0d7b3dcb6d",
  "operation": "GRAPH_SOLVE",
  "payload": {
    "algorithm": "Dijkstra",
    "mode": "Directed",
    "source": "V0",
    "destination": "V9",
    "nodes": ["V0", "V1", "V2", "V3", "V4", "V5", "V6", "V7", "V8", "V9"],
    "edges": [
      ["V0", "V1", 2],
      ["V0", "V2", 5],
      ["V1", "V2", 1],
      ["V2", "V3", 3],
      ["V3", "V4", 1],
      ["V4", "V5", 4],
      ["V5", "V6", 2],
      ["V6", "V7", 1],
      ["V7", "V8", 3],
      ["V8", "V9", 2]
    ]
  }
}
```

#### Phản hồi thành công:
```json
{
  "version": 1,
  "requestId": "9b1deb4d-3b7d-4bad-9bdd-2b0d7b3dcb6d",
  "ok": true,
  "data": {
    "status": "FOUND",
    "algorithm": "Dijkstra",
    "mode": "Directed",
    "source": "V0",
    "destination": "V9",
    "nodes": ["V0", "V1", "V2", "V3", "V4", "V5", "V6", "V7", "V8", "V9"],
    "edges": [
      {"id": 0, "u": "V0", "v": "V1", "weight": 2},
      {"id": 1, "u": "V0", "v": "V2", "weight": 5},
      {"id": 2, "u": "V1", "v": "V2", "weight": 1},
      {"id": 3, "u": "V2", "v": "V3", "weight": 3},
      {"id": 4, "u": "V3", "v": "V4", "weight": 1},
      {"id": 5, "u": "V4", "v": "V5", "weight": 4},
      {"id": 6, "u": "V5", "v": "V6", "weight": 2},
      {"id": 7, "u": "V6", "v": "V7", "weight": 1},
      {"id": 8, "u": "V7", "v": "V8", "weight": 3},
      {"id": 9, "u": "V8", "v": "V9", "weight": 2}
    ],
    "path": ["V0", "V1", "V2", "V3", "V4", "V5", "V6", "V7", "V8", "V9"],
    "pathEdgeIds": [0, 2, 3, 4, 5, 6, 7, 8, 9],
    "totalCost": 19,
    "heuristicMinWeight": 1,
    "message": "Tìm thấy đường đi ngắn nhất."
  },
  "error": null
}
```

#### 5.2. Yêu cầu `CPU_COMPARE`
```json
{
  "version": 1,
  "requestId": "c85d7b5b-21a4-44df-9195-234e4f9b8821",
  "operation": "CPU_COMPARE",
  "payload": {
    "processes": [
      {"name": "P1", "arrival": 0, "burst": 6, "priority": 2},
      {"name": "P2", "arrival": 1, "burst": 2, "priority": 1},
      {"name": "P3", "arrival": 2, "burst": 1, "priority": 3},
      {"name": "P4", "arrival": 3, "burst": 3, "priority": 4}
    ],
    "quantum": 3,
    "priorityMode": "Lower number = higher priority",
    "mlfqQ0": 2,
    "mlfqQ1": 4,
    "mlfqQ2": 8,
    "mlfqBoost": 20
  }
}
```

---

### 6. BỘ KIỂM THỬ TÍCH HỢP ĐỘC LẬP (VERIFICATION & ORACLES)

1. **Bộ kiểm thử độc lập Hand-Worked Oracle**:
   - `ServerAlgorithmTcpIntegrationTest` kiểm tra cả 6 thuật toán CPU so với oracle tính toán bằng tay `OwnerCpuHandOracleTest`:
     - FCFS: `avgWait=4.25, avgTat=7.25, makespan=12`
     - SJF: `avgWait=4.00, avgTat=7.00, makespan=12`
     - Priority: `avgWait=4.25, avgTat=7.25, makespan=12`
     - RR (q=3): `avgWait=3.50, avgTat=6.50, makespan=12`
     - SRTF: `avgWait=2.00, avgTat=5.00, makespan=12` (Xác minh preemption: $P_2$ đến tại $t=1$ tước quyền $P_1$, hoàn tất tại $t=3$)
     - MLFQ: `avgWait=3.50, avgTat=6.50, makespan=12` (Xác minh demotion: $P_1$ xuống Q1 tại $t=2$, $P_4$ xuống Q1 tại $t=7$; xác minh boost: `MLFQ_BOOST`)
   - Kiểm tra đồng hạng xếp hạng với tolerance $10^{-9}$: SRTF hạng 1, RR và MLFQ đồng hạng 2, SJF hạng 4, FCFS và Priority đồng hạng 5.
   - Đồ thị 10 đỉnh với cạnh song song được giải chính xác với chi phí 19 và thứ tự cạnh định danh bất biến.
2. **Khả năng phục hồi khung dữ liệu lỗi**:
   - Yêu cầu mang sai kiểu dữ liệu số trong JSON nhận phản hồi lỗi `BAD_REQUEST` mà không làm gián đoạn kênh truyền mã hóa; yêu cầu `PING` tiếp theo trên cùng kênh thành công bình thường.
3. **Kiểm tra hủy bỏ tức thì và tái sử dụng worker trong cấu hình 1 worker**:
   - Điểm quan sát điểm dừng `CoreCheckpointProbe` được đặt sâu bên trong vòng lặp thực thi của động cơ thuật toán thực tế (`GraphShortestPathEngine` và `CpuSchedulingEngine`) sau khi tính toán đã bắt đầu.
   - Khi client ngắt kết nối đột ngột giữa chừng hoặc khi quá hạn deadline 2500ms (cấu hình bảo đảm đăng ký PBKDF2 600,000 vòng chạy thoải mái không bị timeout giả), worker nhận cờ ngắt và kết thúc thực thi ngay lập tức tại điểm probe. Sau đó, kết nối tiếp theo gửi RPC giải thuật toán thực tế tái sử dụng thành công đúng worker duy nhất đó mà không bị rò rỉ hay tắc nghẽn bể tính toán.
4. **Kiểm thử mô phỏng Checkpoint 0 và 128 qua Pure Delta Replay**:
   - Bài kiểm thử mô phỏng với 4 tiến trình tạo ra hơn 140 khung hình qua kết nối TCP mã hóa, khẳng định sự hiện diện đầy đủ của `checkpoint 0` và `checkpoint 128`.
   - Thuật toán replay delta thuần túy từ khung hình 0 đến 128 trực tiếp từ wire DTO mà không chạy lại động cơ, đối chứng chính xác 100% tất cả các trường tiến trình, ready queue, tiến trình đang chạy và mốc thời gian so với snapshot tại checkpoint 128.
5. **Kiểm soát ngân sách dây truyền thông tích lũy sớm (Early Pre-Allocation Wire Budget)**:
   - Các bộ ghi nhận `GraphTraceRecorder` và `CpuTraceRecorder` khống chế trần tải mạng $16,777,171$ bytes bằng cách ước tính tích lũy kích thước JSON/UTF-8 trước mỗi khung hình/sự kiện, chủ động ném `RESOURCE_LIMIT` trước khi phân bổ đối tượng thay vì đợi toàn bộ vết mô phỏng hoàn tất. Ca kiểm thử hồi quy đồ thị nhãn dài từ chối sớm thành công mà không gây áp lực bộ nhớ.

### Owner-reviewed bounds (2026-10-08)
Recorder wire accounting reserves repeated map-key and nested-value labels, current-edge labels, finalresult fields, CPU checkpoint names and bulk queue lists. Conservative estimated admission may reject near-boundary traces; final streamed serialization independently enforces16MiB TOTAL including45byte crypto overhead. CPU/Graph cancellation occurs at bounded checkpoints; worker reuse verified under one-worker fixture, no instantaneous-release SLA. Server returns64bit graphcost losslessly; GUIremoteadapter handling is BE08.
