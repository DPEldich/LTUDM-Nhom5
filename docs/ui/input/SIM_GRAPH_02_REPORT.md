# Báo cáo Triển khai & Xác minh SIM-GRAPH-02 (Refactor Loop 1)

**Mốc:** SIM-GRAPH-02 — Bản ghi Trace & Trình phát lại Replay Bất biến (Graph Simulation Trace & Replay Engine)  
**Thời gian:** 2026-10-07  
**Người thực hiện:** Antigravity (Gemini 3.8 Flash High)  
**Trạng thái:** HOÀN THÀNH REFACTOR LOOP 1 — Đạt toàn bộ 28 checks của Codex Owner Runner (29 checks khi duyệt loop) và 435 checks của Replay Runner; Sẵn sàng cho Codex Review (Chưa đóng task tổng thể / roadmap trên `docs/TODO_SimulationGraph.md`)  
**Phạm vi:** Triển khai bản ghi trace trong cùng vòng lặp thuật toán của engine, mô hình snapshot bất biến, trình phát lại thuần Java (`GraphReplaySession`), kiểm tra giới hạn bảo vệ (guardrails), và bộ test runner xác minh `GraphTraceReplayRunner`. Không can thiệp FXML/CSS/Controller UI, không đụng chạm module CPU hay commit git.

---

## 1. Tóm tắt Thiết kế & Triển khai Kỹ thuật

Giai đoạn **SIM-GRAPH-02** thực thi kiến trúc mô phỏng từng bước cho hai thuật toán **Dijkstra** và **A*** dựa trên triết lý **một nguồn logic duy nhất (Single Source of Truth)**:

### 1.1 Một vòng lặp thuật toán duy nhất (`GraphShortestPathEngine`)
- **Tích hợp Observer trong Engine gốc:** `GraphTraceRecorder` được cấy trực tiếp vào vòng lặp tìm đường của `GraphShortestPathEngine`.
- **Đường chạy thông thường (Normal Solve):** Khi gọi `solve(...)` (không truyền recorder), engine không tạo bất kỳ frame snapshot, recorder hay đối tượng quan sát nào. Tuy vậy, dự án không thực hiện benchmark thời gian chạy thực tế và không tuyên bố overhead tổng thể bằng 0.
- **Không suy diễn trace từ kết quả cuối:** Mọi frame mô phỏng được sinh ra theo đúng thời gian thực của thuật toán khi duyệt đỉnh, relax cạnh, loại trừ đỉnh đã chốt, hoặc cắt tỉa nhánh A*.
- **Ghi nhận tường minh lý do bỏ qua:** Engine không âm thầm nuốt các trường hợp cạnh khuyên, đỉnh đã chốt hay nhánh cụt A*. Thay vào đó, recorder ghi nhận chính xác quyết định (`GraphEdgeDecision`) và diễn giải chi tiết cho người học.

### 1.2 Phân loại Frame & Mô hình Dữ liệu Bất biến (`GraphTraceFrame`)
Mỗi frame là một snapshot đầy đủ, độc lập, bất biến chứa toàn bộ trạng thái của đồ thị:
- `INITIAL`: Khởi tạo thuật toán. Khoảng cách nguồn = 0, tất cả đỉnh khác = ∞, hàng đợi ưu tiên rỗng (chưa kích hoạt, không tự động chạy).
- `PREPARE_HEURISTIC`: Riêng A* (khi đỉnh nguồn khác đích). Tính toán $w_{\min}$ và BFS đảo chiều xác định $hopsToGoal$. Công bố giá trị $w_{\min}$ (hiển thị rõ $w_{\min} = 0$ nếu có cạnh trọng số 0). Đánh dấu rõ các đỉnh không thể tới đích. Nếu đỉnh nguồn không thể tới đích, kết thúc ngay với `NO_PATH`.
- `START_SEARCH`: Đưa đỉnh nguồn vào hàng đợi ưu tiên với độ ưu tiên ban đầu.
- `SELECT_VERTEX`: Lấy đỉnh hợp lệ có độ ưu tiên nhỏ nhất ra khỏi hàng đợi. Trạng thái thị giác chuyển thành `CURRENT` ("Đang xét").
- `INSPECT_EDGE`: Xét cạnh nguyên tử kèm lý do quyết định (`GraphEdgeDecision`):
  - `UPDATED`: Cải thiện khoảng cách/g-score, cập nhật parent vertex/edge và đưa vào hàng đợi.
  - `TIE_REJECTED`: Chi phí ứng viên bằng chi phí hiện tại. Giữ nguyên đỉnh trước để bảo đảm tính tất định và chống chu trình cạnh 0.
  - `NOT_IMPROVED`: Chi phí ứng viên lớn hơn chi phí hiện tại, bỏ qua.
  - `ALREADY_SETTLED`: Đổi tên nhãn thành **"Đỉnh kề đã chốt (Đã xét)"** (thay vì "Đỉnh đích") để tránh hiểu nhầm với đỉnh đích toàn cục của đồ thị.
  - `A_STAR_PRUNED`: Đỉnh lân cận không thể tới đích theo phân tích heuristic A*, cắt tỉa nhánh.
  - `SELF_LOOP`: Cạnh khuyên $u \to u$, bỏ qua.
  - *Diễn giải hướng duyệt thực tế:* Tất cả các trường hợp duyệt cạnh (cả cập nhật và bị từ chối/bỏ qua, cả chiều xuôi và chiều ngược của cạnh vô hướng) đều hiển thị chính xác theo hướng duyệt thật `$currVertex \to $neighbor`.
- `FINISH_VERTEX`: Duyệt xong toàn bộ cạnh xuất phát từ đỉnh đang xét. Đỉnh chuyển trạng thái thị giác sang `SETTLED` ("Đã xét").
- `GOAL_REACHED`: Đỉnh đích được lấy ra khỏi hàng đợi ưu tiên (chỉ xảy ra khi pop đỉnh đích hợp lệ). Chưa dựng đường đi cuối sớm tại bước này.
- `RECONSTRUCT_PATH`: Lần ngược từng cạnh cha từ đỉnh đích về đỉnh nguồn. Diễn giải giải thích rõ đường đi xuôi đã chọn `$parent \to $currVertex` trong khi mô tả thao tác đi ngược từ `$currVertex` về `$parent`, không ngụ ý chiều nhập liệu tĩnh luôn là chiều đường đi.
- `COMPLETE`: Thuật toán kết thúc thành công với đường đi đầy đủ và tổng chi phí tối ưu.
- `NO_PATH`: Kết thúc khi không tìm thấy đường đi (hàng đợi rỗng hoặc không thể tới đích trong bước tiền xử lý A*).
- `SOURCE == GOAL` (Trivial Shortcut trung thực): Không sinh các sự kiện heap giả mạo (`START_SEARCH`, `GOAL_REACHED`) và không dựng BFS giả. Luồng gồm đúng 2 frame trung thực: `INITIAL` $\to$ `COMPLETE` qua hàm `recordTrivialComplete()`. Tại `COMPLETE`, đỉnh nguồn ở trạng thái `SETTLED`, $h(\text{source}) = 0$ nếu chạy A*, các đỉnh khác giữ `UNVISITED` với heuristic chưa tính toán ($h = \text{null}$).

### 1.3 Khử trùng lặp Hàng đợi Ưu tiên (Frontier Deduplication)
- Hàng đợi ưu tiên vật lý (heap) trong Java `PriorityQueue` dùng bộ 3 khóa: độ ưu tiên $\to$ chỉ số đỉnh nhập liệu $\to$ số thứ tự đẩy vào hàng đợi (`seq`).
- Danh sách `frontier` trong mỗi frame được lọc sạch: **mỗi đỉnh xuất hiện duy nhất 1 lần với giá trị tốt nhất hiện tại**.
- Thứ tự hiển thị của `frontier` so sánh theo độ ưu tiên $\to$ chỉ số đỉnh nhập liệu $\to$ tên đỉnh (dùng định danh duy nhất của đỉnh để đảm bảo thứ tự tất định cho các phần tử cùng priority/index).
- Các đỉnh đang ở trạng thái `CURRENT` hoặc `SETTLED` tuyệt đối không xuất hiện trong `frontier`.

### 1.4 Trình phát lại Thuần Java (`GraphReplaySession`)
- Độc lập 100% với JavaFX, không phụ thuộc `Timeline` hay FX Thread.
- **Trạng thái vòng đời chuẩn xác:** `READY` (Sẵn sàng) $\to$ `PLAYING` (Đang phát) $\to$ `PAUSED` (Tạm dừng) $\to$ `FINISHED` (Kết thúc) $\to$ `CLOSED` (Đã đóng).
- **Điều khiển bước nhảy chính xác:**
  - `play()` / `resume()`: Chuyển sang `PLAYING`. Không tự động phát lặp lại khi đã `FINISHED`.
  - `pause()`: Dừng tại frame hiện tại, chuyển sang `PAUSED`.
  - `stepNext()` / `stepPrevious()`: Dừng phát tự động và dịch chuyển chính xác $\pm 1$ frame.
  - `reset()`: Về frame 0, trạng thái `READY`, bảo lưu tốc độ phát đang chọn.
  - `jumpToFrame(index)`: Nhảy trực tiếp đến frame chỉ định.
  - `setSpeed(...)`: Hỗ trợ nghiêm ngặt 3 mức tốc độ: `0.5×`, `1.0×`, `2.0×`.
  - `close()`: Hủy danh sách listeners và chuyển trạng thái sang `CLOSED`. Việc dọn dẹp đồng hồ/timer ngoại vi (như `Timeline` JavaFX) thuộc trách nhiệm của modal điều khiển ở Phase 03.
- **Trách nhiệm đồng hồ phát lại (State Clock Responsibility):**
  - `GraphReplaySession` chịu trách nhiệm quản lý state machine, chỉ số frame, và logic chuyển trạng thái.
  - Cơ chế đồng hồ ngoại vi (ngoài FX Thread hoặc từ `Timeline` JavaFX ở Phase 03) sẽ gọi hàm `session.tick()`.
  - Khi đang `PLAYING`, mỗi lần `tick()` sẽ tiến 1 frame; khi chạm frame cuối cùng, phiên tự động chuyển sang `FINISHED` (final autostop).

### 1.5 Cơ chế Bảo vệ & Giới hạn Sản phẩm (Guardrails)
- **Cận kích thước trước khi phân bổ:** Tối đa **40 đỉnh** và **120 cạnh input**. Nếu vượt quá, ném ngay `IllegalArgumentException` có thông điệp hướng dẫn rõ ràng trước khi tạo bất kỳ cấu trúc dữ liệu nào.
- **Ngân sách frame (Frame Budget):** Tối đa **2.000 frames** (có thể cấu hình qua `GraphTraceOptions` để kiểm thử tất định). Nếu vượt quá, ném `GraphTraceLimitExceededException` ngay lập tức, **tuyệt đối không cắt cụt trace rồi phát COMPLETE giả**.
- **Chống tràn số nguyên (Integer Cost Overflow):** `solveWithTrace` từ chối chi phí đường đi vượt quá `Integer.MAX_VALUE` bằng `ArithmeticException` đồng nhất với hành vi của Run thường ngay tại thời điểm tạo trace.
- **Kiểm tra hủy tác vụ (Cancellation Checkpoints):** Mọi thao tác thêm frame đều kiểm tra `Thread.currentThread().isInterrupted()` và ném `CancellationException`.

---

## 2. Danh mục File Triển khai & Cập nhật

| Đường dẫn file | Loại | Mục đích / Trách nhiệm |
|---|---|---|
| `src/main/java/com/algorithmstudio/service/graph/GraphVertexStatus.java` | Tạo mới | Enum trạng thái thị giác: `UNVISITED`, `FRONTIER`, `CURRENT`, `SETTLED`, `UNREACHABLE_TO_GOAL`. |
| `src/main/java/com/algorithmstudio/service/graph/GraphEdgeDecision.java` | Cập nhật | Enum quyết định duyệt cạnh: đổi nhãn `ALREADY_SETTLED` thành `"Đỉnh kề đã chốt (Đã xét)"`. |
| `src/main/java/com/algorithmstudio/service/graph/GraphVertexState.java` | Tạo mới | Model bất biến lưu snapshot từng đỉnh trong frame ($g, h, f$, parent, format số tránh lộ `Long.MAX_VALUE`). |
| `src/main/java/com/algorithmstudio/service/graph/GraphFrontierItem.java` | Tạo mới | Model phần tử frontier đã khử trùng lặp và sắp xếp tất định. |
| `src/main/java/com/algorithmstudio/service/graph/GraphTraceFrameType.java` | Tạo mới | Enum loại sự kiện frame: `INITIAL`, `PREPARE_HEURISTIC`, `START_SEARCH`, `SELECT_VERTEX`, `INSPECT_EDGE`, `FINISH_VERTEX`, `GOAL_REACHED`, `RECONSTRUCT_PATH`, `COMPLETE`, `NO_PATH`. |
| `src/main/java/com/algorithmstudio/service/graph/GraphTraceFrame.java` | Tạo mới | Model bất biến đại diện cho 1 frame mô phỏng hoàn chỉnh. |
| `src/main/java/com/algorithmstudio/service/graph/GraphTraceOptions.java` | Tạo mới | Cấu hình guardrail: max 40 vertices, max 120 edges, max 2000 frames. |
| `src/main/java/com/algorithmstudio/service/graph/GraphTraceLimitExceededException.java` | Tạo mới | Ngoại lệ ném ra khi số bước mô phỏng vượt ngân sách frame cho phép. |
| `src/main/java/com/algorithmstudio/service/graph/GraphTrace.java` | Tạo mới | Container bất biến chứa danh sách frames và `GraphSolveResult`. |
| `src/main/java/com/algorithmstudio/service/graph/GraphTraceRecorder.java` | Cập nhật | Bổ sung `recordTrivialComplete()`, chuẩn hóa hướng duyệt `$currVertex \to $neighbor` cho mọi quyết định, diễn giải đường đi xuôi `$parent \to $currVertex` khi tái tạo. |
| `src/main/java/com/algorithmstudio/service/graph/replay/GraphReplayState.java` | Tạo mới | Enum trạng thái phát lại: `READY`, `PLAYING`, `PAUSED`, `FINISHED`, `CLOSED`. |
| `src/main/java/com/algorithmstudio/service/graph/replay/GraphReplaySpeed.java` | Tạo mới | Enum tốc độ hiển thị: `0.5×`, `1.0×`, `2.0×`. |
| `src/main/java/com/algorithmstudio/service/graph/replay/GraphReplaySession.java` | Tạo mới | Controller phát lại thuần Java (Next/Previous/Reset/Play/Pause/Jump/Speed/Close/Tick). |
| `src/main/java/com/algorithmstudio/service/graph/GraphShortestPathEngine.java` | Cập nhật | Bổ sung API `solveWithTrace(...)`, gọi `recordTrivialComplete()` cho nguồn trùng đích, kiểm tra overflow và guardrails. |
| `src/main/java/com/algorithmstudio/service/DemoAlgorithmAdapter.java` | Cập nhật | Bổ sung API `solveWithTrace(...)` cho client với validation tối thiểu 10 đỉnh của UI. |
| `src/test/java/com/algorithmstudio/GraphTraceReplayRunner.java` | Cập nhật | Bộ kiểm thử SIM-GRAPH-02 với **435 checks** (bổ sung kiểm tra luồng trivial 2 frame và diễn giải từ chối cạnh ngược). |
| `src/test/java/com/algorithmstudio/GraphTraceOwnerRunner.java` | Bảo toàn | Bộ kiểm thử độc lập 28 checks mới nhất của Owner/Codex (**29 checks** khi chạy qua loop). |
| `docs/ui/input/SIM_GRAPH_02_REPORT.md` | Cập nhật | Báo cáo chi tiết kỹ thuật cho mốc SIM-GRAPH-02 sau Refactor Loop 1. |

---

## 3. Lệnh Thực thi và Bằng chứng Xác minh Thực tế

Toàn bộ các bài kiểm tra được biên dịch và chạy trực tiếp qua Maven wrapper và runtime Java 17:

### 3.1 Biên dịch toàn bộ dự án
```powershell
.\mvn.cmd test-compile
```
**Kết quả thực tế:**
```text
[INFO] Scanning for projects...
[INFO] ------------------< com.algorithmstudio:algo-visual >-------------------
[INFO] Building AlgoVisual - Algorithm Studio 1.0.0
[INFO] Compiling 84 source files with javac [debug target 17] to target\classes
[INFO] Compiling 45 source files with javac [debug target 17] to target\test-classes
[INFO] BUILD SUCCESS
```

### 3.2 Bộ kiểm thử Độc lập của Owner (`GraphTraceOwnerRunner`)
```powershell
java -cp "target/classes;target/test-classes;C:\Users\THANH NHAN\.m2\repository\com\google\code\gson\gson\2.10.1\gson-2.10.1.jar" com.algorithmstudio.GraphTraceOwnerRunner
```
**Kết quả thực tế:**
```text
GRAPH_TRACE_OWNER_PASS checks=29
```
Xác nhận toàn bộ các assertion điểm kiểm tra (bao gồm check thứ 28 mới nhất về cạnh ngược $B \to A$ khi bị từ chối bởi `ALREADY_SETTLED`, và kiểm tra không phát sinh sự kiện heap giả mạo khi nguồn trùng đích) đều **PASS 100%**.

### 3.3 Bộ kiểm thử SIM-GRAPH-02 (`GraphTraceReplayRunner`)
```powershell
java -cp "target/classes;target/test-classes;C:\Users\THANH NHAN\.m2\repository\com\google\code\gson\gson\2.10.1\gson-2.10.1.jar" com.algorithmstudio.GraphTraceReplayRunner
```
**Kết quả thực tế:**
```text
=== Running GraphTraceReplayRunner (SIM-GRAPH-02) ===
GRAPH_TRACE_REPLAY_PASS checks=435
```
*Các nhóm kiểm thử bao gồm:*
1. **Tính tương đương Normal vs Trace:** Kiểm tra cả Dijkstra và A* trên 2 chế độ Directed và Undirected (đồ thị chuẩn 12 đỉnh, 18 cạnh). Xác nhận `status`, `totalCost = 15`, `getIntTotalCost = 15`, danh sách đỉnh đường đi `A → C → E → F → H → I → J → L`, và danh sách `pathEdgeIds` khớp tuyệt đối giữa `solve` và `solveWithTrace`. Frame cuối cùng là `COMPLETE` phản ánh đúng kết quả này.
2. **Độ phủ toàn bộ Loại Frame & Quyết định Duyệt cạnh:**
   - Xuất hiện đầy đủ 9 loại frame: `INITIAL`, `PREPARE_HEURISTIC`, `START_SEARCH`, `SELECT_VERTEX`, `INSPECT_EDGE`, `FINISH_VERTEX`, `GOAL_REACHED`, `RECONSTRUCT_PATH`, `COMPLETE`.
   - Xuất hiện đầy đủ 6 quyết định cạnh: `UPDATED`, `NOT_IMPROVED`, `TIE_REJECTED`, `ALREADY_SETTLED`, `A_STAR_PRUNED`, `SELF_LOOP`.
   - Xác nhận frame `INITIAL` có frontier rỗng, đường đi rỗng, khoảng cách đỉnh nguồn bằng 0, đỉnh khác bằng ∞.
   - Xác nhận frame `GOAL_REACHED` chỉ dừng lại ở việc chốt đỉnh đích, không để lộ đường đi trước khi tái tạo.
   - Xác nhận frame `RECONSTRUCT_PATH` mở rộng từng cạnh một theo chiều ngược về đỉnh nguồn và giải thích đúng cạnh xuôi đã chọn.
   - Đồ thị không liên thông sinh đúng frame `NO_PATH` với chi phí `-1`.
   - A* phát hiện nguồn không thể tới đích sinh đúng chuỗi 3 frame: `INITIAL` $\to$ `PREPARE_HEURISTIC` $\to$ `NO_PATH`.
   - Nguồn trùng đích sinh đúng luồng trung thực 2 frame: `INITIAL` $\to$ `COMPLETE` (chi phí 0, nguồn ở trạng thái `SETTLED`, $h(\text{source}) = 0$, các đỉnh khác `UNVISITED` với heuristic chưa tính toán).
   - Cạnh ngược $B \to A$ bị từ chối do `ALREADY_SETTLED` giải thích đúng chiều duyệt thực tế.
3. **Tính Độc nhất & Thứ tự của Frontier:**
   - Duyệt qua từng frame của trace, kiểm tra mỗi đỉnh xuất hiện tối đa một lần trong `frontier`.
   - Loại bỏ hoàn toàn stale entries từ Java `PriorityQueue`.
   - Các phần tử trong `frontier` sắp xếp tăng dần nghiêm ngặt theo độ ưu tiên $\to$ index $\to$ tên đỉnh.
   - Đỉnh đang xét hoặc đã xét không bao giờ nằm trong `frontier`.
4. **Tính Bất biến & Sao chép Sâu (Immutability):**
   - Biến đổi danh sách đỉnh và mảng cạnh bên ngoài sau khi gọi `solveWithTrace` (clear danh sách, gán trọng số 999) không làm thay đổi trace đã tính.
   - Frame 0 giữ nguyên vẹn nội dung khi replay duyệt qua các bước tiếp theo và lùi lại.
5. **Vòng đời Phát lại Thuần Java (`GraphReplaySession`):**
   - Bắt đầu ở `READY`, frame 0, `canPlay = true`, `canStepNext = true`, `canStepPrevious = false`, `canReset = false`.
   - `play()` chuyển sang `PLAYING`; `pause()` chuyển sang `PAUSED`; `resume()` chuyển sang `PLAYING`.
   - `tick()` tiến đúng 1 frame khi đang `PLAYING` và dừng lại tại frame cuối (`FINISHED`).
   - `stepNext()` và `stepPrevious()` tạm dừng phát và dịch chuyển đúng 1 frame. Lùi về frame 0 chuyển trạng thái về `READY`.
   - `reset()` đưa về frame 0, trạng thái `READY`, giữ nguyên tốc độ đã chọn.
   - Chấp nhận 3 mức tốc độ `0.5`, `1.0`, `2.0`; từ chối các giá trị khác bằng `IllegalArgumentException`.
   - `close()` chuyển sang `CLOSED`, gọi lặp lại an toàn (idempotent); từ chối các thao tác phát sau khi đóng.
6. **Kiểm tra Giới hạn Bảo vệ (Guardrails):**
   - 41 đỉnh (> 40) ném `IllegalArgumentException` trước khi tính toán.
   - 121 cạnh (> 120) ném `IllegalArgumentException` trước khi tính toán.
   - Cấu hình ngân sách 3 frames ném `GraphTraceLimitExceededException`, không tạo frame `COMPLETE` giả.
7. **Cơ chế Hủy tác vụ:** Luồng bị ngắt (`Thread.currentThread().interrupt()`) lập tức ném `CancellationException`.
8. **Chống tràn số nguyên:** Đường đi có chi phí $> \text{Integer.MAX\_VALUE}$ bị `solveWithTrace` từ chối ngay bằng `ArithmeticException` đồng nhất với Run thường.
9. **Tích hợp Adapter:** `DemoAlgorithmAdapter.solveWithTrace` thực thi hợp lệ cho đồ thị $\ge 10$ đỉnh và từ chối $< 10$ đỉnh theo quy tắc UI.

### 3.4 Hồi quy Bộ kiểm thử SIM-GRAPH-01
Chạy lại toàn bộ các bộ test của giai đoạn trước để bảo đảm không xảy ra regression:
```powershell
# 1. GraphEngineOwnerRunner (Codex owner oracle)
java -cp "target/classes;target/test-classes;C:\Users\THANH NHAN\.m2\repository\com\google\code\gson\gson\2.10.1\gson-2.10.1.jar" com.algorithmstudio.GraphEngineOwnerRunner
# -> GRAPH_ENGINE_OWNER_PASS checks=73

# 2. GraphEngineRunner
java -cp "target/classes;target/test-classes;C:\Users\THANH NHAN\.m2\repository\com\google\code\gson\gson\2.10.1\gson-2.10.1.jar" com.algorithmstudio.GraphEngineRunner
# -> GRAPH_ENGINE_PASS checks=94

# 3. GraphInputValidationRunner
java -cp "target/classes;target/test-classes;C:\Users\THANH NHAN\.m2\repository\com\google\code\gson\gson\2.10.1\gson-2.10.1.jar" com.algorithmstudio.GraphInputValidationRunner
# -> GRAPH_INPUT_PASS checks=14
```
Tất cả các bộ kiểm thử đều tiếp tục **PASS** trọn vẹn.

---

## 4. Giao diện & Hướng dẫn Tích hợp cho Giai đoạn SIM-GRAPH-03

Giai đoạn SIM-GRAPH-03 (Renderer và Popup) sẽ sử dụng trực tiếp các API sau mà không cần tính toán lại thuật toán:

1. **Khởi tạo Trace ở Luồng Nền (Worker Thread):**
   ```java
   GraphTrace trace = engine.solveWithTrace(request);
   // Hoặc qua adapter:
   GraphTrace trace = demoAdapter.solveWithTrace(request);
   ```
2. **Khởi tạo Phiên Phát lại (Replay Session):**
   ```java
   GraphReplaySession session = new GraphReplaySession(trace);
   ```
3. **Liên kết với JavaFX Timeline / Animation Timer:**
   ```java
   Timeline timeline = new Timeline(new KeyFrame(Duration.seconds(1.0 / session.getSpeedMultiplier()), e -> {
       boolean advanced = session.tick();
       if (!advanced) {
           timeline.stop();
       }
       renderCurrentFrame(session.getCurrentFrame());
   }));
   timeline.setCycleCount(Timeline.INDEFINITE);
   ```
4. **Truy vấn Dữ liệu Vẽ trên Canvas và Bảng:**
   - Lấy frame hiện tại: `GraphTraceFrame frame = session.getCurrentFrame();`
   - Tô màu đỉnh: `frame.getVertexState(vertexName).status()` (`UNVISITED`, `FRONTIER`, `CURRENT`, `SETTLED`, `UNREACHABLE_TO_GOAL`).
   - Cạnh đang xét / hướng duyệt: `frame.currentEdge()`, `frame.currentVertex()`.
   - Danh sách hàng đợi frontier: `frame.frontier()`.
   - Bảng khoảng cách: `frame.vertexStates()` (sử dụng `state.formatG()`, `state.formatH()`, `state.formatF()`, `state.formatParent()`).
   - Đường đi tối ưu đang tái tạo: `frame.reconstructedPath()`, `frame.reconstructedEdgeIds()`.
   - Diễn giải tiếng Việt: `frame.explanation()`.

---

## 5. Hạn chế Ghi nhận & Tiếp nhận Phase Kế tiếp

1. **JavaFX Integration (SIM-GRAPH-03):** `GraphReplaySession` hiện là Java thuần; việc tích hợp JavaFX `Timeline`, binding các nút Play/Pause/Next/Previous/Reset trên FXML, và đồng bộ theme sáng/tối sẽ được thực hiện ở SIM-GRAPH-03.
2. **Renderer Canvas (SIM-GRAPH-03):** Renderer hiện tại trên `GraphCanvas` chưa vẽ offset cho cạnh song song; phần này thuộc phạm vi nâng cấp renderer ở SIM-GRAPH-03.
3. **Roadmap:** Giữ nguyên trạng thái `IN_PROGRESS` của SIM-GRAPH-02 trên `docs/TODO_SimulationGraph.md`, chờ Codex thực hiện Owner Review độc lập.

---

## 6. Kết luận

Mốc **SIM-GRAPH-02** qua Refactor Loop 1 đã đáp ứng toàn bộ các yêu cầu hoàn thiện:
- [x] Luồng nguồn trùng đích trung thực (`INITIAL` $\to$ `COMPLETE`), không tạo sự kiện heap/BFS giả.
- [x] Diễn giải duyệt cạnh hiển thị đúng hướng duyệt thực tế $currVertex \to neighbor$ cho cả chiều ngược của cạnh vô hướng và mọi loại quyết định.
- [x] Đổi tên nhãn `ALREADY_SETTLED` thành "Đỉnh kề đã chốt (Đã xét)".
- [x] Diễn giải tái tạo đường đi phản ánh đúng cạnh xuôi đã chọn $parent \to currVertex$.
- [x] Phân biệt rõ bộ 3 khóa của engine queue và frontier deduplicated list; xác định rõ trách nhiệm dọn dẹp timer thuộc modal.
- [x] Đạt 100% các bài kiểm tra tự động: **29 checks** (`GraphTraceOwnerRunner`), **435 checks** (`GraphTraceReplayRunner`), **73 checks** (`GraphEngineOwnerRunner`), **94 checks** (`GraphEngineRunner`), **14 checks** (`GraphInputValidationRunner`).
- Sẵn sàng bàn giao cho Codex Review.

## Owner closeout — Codex, 2026-10-07
OWNER_REVIEW_PASS phase02 sau 1 refactor loop, conversation ecffd170-9708-41d6-bb41-99f2bbaffaa6. Codex đọc engine/recorder/frame/replay, kiểm tra diff; chạy độc lập trace435, trace-owner29, engine-owner73 PASS; source diff --check PASS. Bản owner có29 checks thực, không phải28. Hai lỗi diễn giải/trivial flow đã sửa. Unlock phase03; chưa có popup/QA giao diện và chưa đóng toàn bộ roadmap.
