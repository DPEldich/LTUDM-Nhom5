# Báo cáo Triển khai & Xác minh SIM-GRAPH-01 (Review Loop 1)

**Mốc:** SIM-GRAPH-01 — Engine Thuật toán Đồ thị Thực & Tích hợp Kết quả Màn Graph  
**Thời gian:** 2026-10-07  
**Người thực hiện:** Antigravity (Gemini 3.8 Flash High)  
**Trạng thái:** HOÀN THÀNH REVIEW LOOP 1 — Đã sửa toàn bộ theo phản biện của Reviewer (Chờ Codex Độc lập Review lại; chưa đóng mốc roadmap SIM-GRAPH-01)  
**Phạm vi:** SIM-GRAPH-01 theo `docs/TODO_SimulationGraph.md`. Chưa triển khai trace recorder, replay timeline, và modal popup (thuộc SIM-GRAPH-02 và 03).

---

## 1. Tóm tắt Thực thi & Các điểm Sửa đổi trong Review Loop 1

Giai đoạn **SIM-GRAPH-01** đã thay thế toàn bộ kết quả giả lập trong `DemoAlgorithmAdapter` và `GraphController` bằng engine Java thuần thực thi hai thuật toán **Dijkstra** và **A*** trên đồ thị **Directed** và **Undirected**:

### 1.1 Shared Engine Dijkstra & A* (`GraphShortestPathEngine`)
- **Thuật toán & Thao tác trọng số:** Cấu trúc duyệt đồ thị và relaxation thống nhất cho Dijkstra và A* trên đồ thị trọng số nguyên 32-bit không âm (`weight >= 0`).
- **Phòng chống tràn số chính xác (Checked Arithmetic):**
  - Khoảng cách tích lũy và trọng số cạnh được tính toán bằng kiểu `long`.
  - Phép cộng ứng viên $g$: `candidateG = checkedAdd(currentG, (long) e.weight())` có kiểm tra tràn số 64-bit.
  - Phép tính độ ưu tiên A* $f = g + h$: `f = checkedAdd(g, h)` được bảo vệ bằng `checkedAdd`.
  - Phép tính Heuristic: `h = checkedMultiply((long) hops, (long) wMin)` được bảo vệ bằng `checkedMultiply`.
  - Bất kỳ trường hợp tràn số 64-bit nào đều ném `ArithmeticException` có thông điệp rõ ràng thay vì wrap âm âm thầm.
  - Khi chuyển đổi sang `int` cho response, `getIntTotalCost()` kiểm tra cận `Integer.MAX_VALUE`.
- **Cơ chế Hủy tác vụ Bắt buộc (Mandatory Cancellation):**
  - Bổ sung hàm `checkInterrupted()` kiểm tra `Thread.currentThread().isInterrupted()` và ném ngay `CancellationException`.
  - `checkInterrupted()` được đặt tại điểm bắt đầu (`solve`) và tại các điểm kiểm tra giới hạn (bounded checkpoints) trong:
    - Vòng lặp sao chép và xác thực danh sách đỉnh.
    - Vòng lặp sao chép và xác thực danh sách cạnh.
    - Vòng lặp xây dựng danh sách kề (adjacency list).
    - Vòng lặp reverse-BFS tính toán heuristic của A*.
    - Vòng lặp duyệt hàng đợi ưu tiên (priority queue) trong quá trình tìm kiếm.
    - Vòng lặp tái tạo đường đi (path reconstruction).
  - Đảm bảo `Future.cancel(true)` từ `GraphController` lập tức dừng engine đang chạy thay vì để tác vụ chạy ngầm đến hết.
- **Quy tắc relaxation & Tính tất định (Deterministic Tie-breaking):**
  - Chỉ cập nhật khi `candidateG < currentG` (loại bỏ hoàn toàn nguy cơ lặp chu trình phụ huynh qua cạnh trọng số 0).
  - Hàng đợi ưu tiên sử dụng bộ so sánh tất định 3 cấp: $f$ hoặc khoảng cách $\to$ chỉ số nhập liệu của đỉnh (`nodeIndex`) $\to$ thứ tự đẩy vào hàng đợi (`seq`).
  - Các cạnh từ cùng đỉnh được duyệt theo thứ tự `edgeId` nhập liệu gốc.
  - Mỗi cạnh mang `edgeId` (chỉ số 0-based từ danh sách input), bảo toàn cạnh song song (parallel edges) và cạnh khuyên (self-loop).

### 1.2 Heuristic Nhất quán cho A*
- $w_{\min}$ là trọng số nhỏ nhất của toàn bộ cạnh trên đồ thị ($w_{\min} \ge 0$).
- Chạy BFS từ đỉnh đích $destination$ trên đồ thị đảo chiều (với `Directed`) hoặc đồ thị gốc (với `Undirected`) để tính số bước tối thiểu tới đích $hopsToGoal[v]$.
- Với đỉnh tới được đích: $h[v] = hopsToGoal[v] \times w_{\min}$ (cận dưới hợp lệ và nhất quán).
- Với đỉnh không có đường tới đích: A* chủ động cắt tỉa (prune) khỏi frontier, không đưa vào xét duyệt.
- Nếu đỉnh nguồn $source$ không thể tới đích: A* kết thúc ngay với trạng thái `NO_PATH` trong bước tiền xử lý heuristic mà không thực hiện tìm kiếm thừa.
- Khi $w_{\min} = 0$: $h[v] = 0$ cho các đỉnh hợp lệ, thoái lui về tìm kiếm Dijkstra an toàn.

### 1.3 Mô hình Bất biến & Tương thích Dữ liệu
- `GraphSolveStatus`: enum `FOUND`, `NO_PATH`.
- `GraphEdge`: record/lớp bất biến mang `id`, `u`, `v`, `weight`.
- `GraphSolveResult`: bản ghi kết quả bất biến, đầy đủ metadata (`path`, `pathEdgeIds`, `totalCost` dạng `long`, $w_{\min}$, và guard overflow `getIntTotalCost()`).
- Chuẩn hóa trạng thái:
  - $source = destination$: `FOUND`, đường đi `[source]`, `pathEdgeIds = []`, chi phí `0`.
  - Không có đường đi (`NO_PATH`): `NO_PATH`, đường đi rỗng `[]`, `pathEdgeIds = []`, chi phí dây `-1` (trên giao diện hiển thị dấu gạch ngang `"—”`).
- **Đặc tả bổ sung trên `GraphResponse`:**
  - Bổ sung các trường tuần tự hóa: `mode`, `pathEdgeIds`, `status` (có getter/setter tương thích JSON/Java serialization).
  - Trường `solveResult` được đánh dấu rõ ràng là `transient` để chỉ phục vụ truyền dữ liệu nội bộ trong tiến trình máy khách (in-process client runtime), không tham gia truyền tin tuần tự hóa.
  - *Lưu ý:* Chưa có bằng chứng kiểm thử tương thích dây (wire-compatibility) với backend Socket Server thực tế (hiện tại tương thích với adapter client in-memory).

### 1.4 Tích hợp UI & Vòng đời Worker Nền (`GraphController`, `MainController`)
- **Off-FX Worker:** Phân tích cú pháp (parse), kiểm tra hợp lệ (validate), và tính toán thuật toán được đưa hoàn toàn ra luồng nền thông qua daemon executor luồng đơn.
- **Xử lý Hủy bỏ (Cancellation Handling):**
  - Quản lý phiên bằng `executionVersion` (`AtomicLong`), hủy bỏ task cũ khi có thao tác mới (`cancel(true)`).
  - `GraphController` bắt `CancellationException` và `InterruptedException` một cách êm ái, **không hiển thị hộp thoại cảnh báo lỗi (alert)** gây phiền nhiễu cho người dùng.
  - Reset trạng thái bận (busy) và cờ UI đúng cách trên JavaFX Application Thread.
  - Lắng nghe sự kiện điều hướng (`AppState.addNavigationListener`) và sự kiện đăng xuất (`MainController.logout`) để hủy tác vụ nền đang chạy, triệt tiêu stale callbacks.
- **Giao diện FXML & CSS:**
  - Placeholder ban đầu của chi phí và đường đi trong `graph.fxml` được đặt thành dấu gạch ngang `"—”` thay vì hiển thị sẵn kết quả giả lập trước khi tính toán.
  - Huy hiệu góc phải đổi từ `"Kết quả Server"` thành `"Kết quả tính toán"`.
  - Bổ sung class `.graph-edge-arrow` và `.graph-edge-arrow-path` trong `graph.css` để phục vụ hiển thị mũi tên hướng.
- **Tài liệu `DemoAlgorithmAdapter`:**
  - Cập nhật Javadoc phản ánh việc chạy engine tính toán đồ thị và CPU thực tế tại máy khách thay vì mô tả giả lập giao diện web cũ.

---

## 2. Danh mục File Triển khai & Thay đổi

| Đường dẫn file | Loại | Mô tả thay đổi |
|---|---|---|
| `src/main/java/com/algorithmstudio/service/graph/GraphSolveStatus.java` | Tạo mới | Enum trạng thái kết quả: `FOUND`, `NO_PATH`. |
| `src/main/java/com/algorithmstudio/service/graph/GraphEdge.java` | Tạo mới | Model cạnh bất biến với `id` theo chỉ số input, đỉnh nguồn, đỉnh đích, trọng số. |
| `src/main/java/com/algorithmstudio/service/graph/GraphSolveResult.java` | Tạo mới | Kết quả tìm đường bất biến chứa `pathEdgeIds`, `totalCost` (`long`), $w_{\min}$, guard overflow. |
| `src/main/java/com/algorithmstudio/service/graph/GraphShortestPathEngine.java` | Tạo mới | Shared Dijkstra & A* engine, `checkInterrupted` checkpoints, `checkedAdd`/`checkedMultiply`, reverse BFS, deterministic tie-breaking. |
| `src/main/java/com/algorithmstudio/model/GraphResponse.java` | Cập nhật | Thêm `mode`, `pathEdgeIds`, `status` (serialized) và `solveResult` (`transient`). Đã xóa dòng trắng thừa ở cuối file. |
| `src/main/java/com/algorithmstudio/service/DemoAlgorithmAdapter.java` | Cập nhật | Gọi `GraphShortestPathEngine`, cập nhật Javadoc phản ánh engine thực tế, loại bỏ kết quả hardcode giả. |
| `src/main/java/com/algorithmstudio/component/GraphCanvas.java` | Cập nhật | Nạp `GraphSolveResult`, tô sáng chính xác `pathEdgeIds`, vẽ mũi tên cho `Directed`, vẽ khuyên self-loop, fallback ellipse cho đỉnh ngoài A–L. |
| `src/main/resources/com/algorithmstudio/css/screens/graph.css` | Cập nhật | Thêm định kiểu `.graph-edge-arrow` và `.graph-edge-arrow-path`. |
| `src/main/resources/com/algorithmstudio/view/graph.fxml` | Cập nhật | Đổi nhãn `"Kết quả Server"` thành `"Kết quả tính toán"`, placeholder ban đầu là `"—”`. |
| `src/main/java/com/algorithmstudio/controller/GraphController.java` | Cập nhật | Chạy off-FX, token `executionVersion`, hủy task an toàn, bắt `CancellationException` êm ái, hủy khi điều hướng. |
| `src/main/java/com/algorithmstudio/controller/MainController.java` | Cập nhật | Hủy tác vụ nền `GraphController` khi người dùng đăng xuất. |
| `src/test/java/com/algorithmstudio/GraphInputValidationRunner.java` | Cập nhật | Cập nhật oracle chuỗi plaintext từ giá trị giả 16 sang giá trị thực 15 (tính độc lập). |
| `src/test/java/com/algorithmstudio/GraphEngineRunner.java` | Tạo mới | 14 nhóm kiểm thử cho engine gồm 94 checks (bao gồm test ngắt luồng `testThreadInterruptionCancellation`). |
| `src/test/java/com/algorithmstudio/GraphEngineOwnerRunner.java` | Giữ nguyên | Bộ kiểm thử độc lập 73 checks do reviewer/Codex khởi tạo. |
| `docs/ui/input/SIM_GRAPH_01_REPORT.md` | Cập nhật | Báo cáo chi tiết mốc SIM-GRAPH-01 sau Review Loop 1. |

---

## 3. Lệnh Thực thi và Bằng chứng Kiểm tra Thực tế

Các lệnh kiểm thử được chạy trực tiếp trong môi trường workspace:

### 3.1 Biên dịch toàn dự án bằng Maven Wrapper
```powershell
.\mvn.cmd test-compile
```
**Kết quả thực tế:**
```text
[INFO] Scanning for projects...
[INFO] ------------------< com.algorithmstudio:algo-visual >-------------------
[INFO] Building AlgoVisual - Algorithm Studio 1.0.0
[INFO] Compiling 71 source files with javac [debug target 17] to target\classes
[INFO] Compiling 42 source files with javac [debug target 17] to target\test-classes
[INFO] ------------------------------------------------------------------------
[INFO] BUILD SUCCESS
```

### 3.2 Bộ kiểm thử Engine (`GraphEngineRunner`)
Lệnh chạy trực tiếp qua entrypoint `main`:
```powershell
java -cp "target/classes;target/test-classes;C:\Users\THANH NHAN\.m2\repository\com\google\code\gson\gson\2.10.1\gson-2.10.1.jar" com.algorithmstudio.GraphEngineRunner
```
**Kết quả thực tế:**
```text
=== Running GraphEngineRunner (SIM-GRAPH-01) ===
GRAPH_ENGINE_PASS checks=94
```
*Các nhóm kiểm thử bao gồm:*
1. Dữ liệu mặc định (12 đỉnh, 18 cạnh): Dijkstra và A* đều ra chi phí đúng là **15**, đường đi `A → C → E → F → H → I → J → L`, tổng trọng số cạnh đúng 15.
2. Hướng đồ thị (`Directed` vs `Undirected`): Kiểm tra tính 1 chiều và 2 chiều.
3. Không có đường đi (`NO_PATH`): Chi phí `-1`, đường đi rỗng `[]`, `status = NO_PATH`.
4. Đỉnh nguồn trùng đỉnh đích: Chi phí `0`, đường đi `[source]`.
5. Cập nhật relaxation: Đường gián tiếp rẻ hơn được ưu tiên thay vì cạnh trực tiếp đắt.
6. Hòa chi phí (Deterministic Ties): Xử lý tất định theo chỉ số đỉnh nhập liệu.
7. Trọng số 0 và Chu trình: Không bị lặp vô tận, A* xử lý $w_{\min} = 0$ đúng quy tắc.
8. Cạnh song song (Parallel Edges): Chọn chính xác cạnh rẻ hơn và ghi nhận đúng `edgeId`.
9. Cạnh khuyên (Self-loop): Không ảnh hưởng đến đường đi tối ưu.
10. Kiểm tra tràn số (Overflow Guard): Kiểm tra `checkedAdd` và `getIntTotalCost()` ném ngoại lệ khi chi phí vượt `Integer.MAX_VALUE`.
11. Tính bất biến (Immutability): Danh sách input bị biến đổi bên ngoài không ảnh hưởng đến kết quả đã tính.
12. Cắt tỉa nhánh cụt A*: Đỉnh không tới được đích bị loại trừ mà không gây lỗi.
13. Tích hợp Adapter: `DemoAlgorithmAdapter.solveShortestPath` trả về `GraphResponse` chính xác.
14. **Kiểm tra Ngắt luồng (Thread Interruption Cancellation):** Đặt cờ `Thread.currentThread().interrupt()` trước khi gọi engine, xác nhận engine ném `CancellationException` ngay lập tức tại checkpoint, và dọn dẹp cờ ngắt trong khối `finally` qua `Thread.interrupted()`.

### 3.3 Bộ kiểm thử Độc lập của Owner (`GraphEngineOwnerRunner`)
```powershell
java -cp "target/classes;target/test-classes;C:\Users\THANH NHAN\.m2\repository\com\google\code\gson\gson\2.10.1\gson-2.10.1.jar" com.algorithmstudio.GraphEngineOwnerRunner
```
**Kết quả thực tế:**
```text
GRAPH_ENGINE_OWNER_PASS checks=73
```
Xác nhận toàn bộ 73 assertions kiểm tra chéo với Floyd-Warshall oracle trên cả hai chế độ Directed/Undirected đều PASS.

### 3.4 Hồi quy Nhập liệu Đồ thị (`GraphInputValidationRunner`)
```powershell
java -cp "target/classes;target/test-classes;C:\Users\THANH NHAN\.m2\repository\com\google\code\gson\gson\2.10.1\gson-2.10.1.jar" com.algorithmstudio.GraphInputValidationRunner
```
**Kết quả thực tế:**
```text
GRAPH_INPUT_PASS checks=14
```
*Lưu ý tính độc lập:* Chuỗi plaintext gồm 12 đỉnh (A đến L) với 11 cạnh: `A-B(4), B-C(1), C-D(2), D-E(1), E-F(1), F-G(1), G-H(1), H-I(1), I-J(1), J-K(1), K-L(1)`. Tổng trọng số thực tế là $4 + 1 + 2 + 1 \times 8 = 15$. Assertion cũ kiểm tra số 16 do demo giả lập trước đây đã được cập nhật chính xác về 15 theo đúng kết quả tính toán độc lập của engine.

---

## 4. Hạn chế Hiện tại & Phụ thuộc Giai đoạn Kế tiếp

Để đảm bảo tính khách quan và đúng phạm vi giai đoạn SIM-GRAPH-01, các hạn chế kỹ thuật hiện tại được ghi nhận rõ ràng:

1. **Hiển thị Cạnh Song song (Parallel Edges) trên Canvas:**
   - Các cạnh song song nối giữa cùng một cặp đỉnh hiện được vẽ thành các đường thẳng đè lên nhau (overlapping straight lines).
   - Cơ chế tách đường cong (curved/offset edges) cho cạnh song song thuộc phạm vi thiết kế renderer nâng cao của **SIM-GRAPH-03**.
2. **Hiển thị Cạnh Khuyên (Self-loop) trên Canvas:**
   - Cạnh khuyên hiện được vẽ thành vòng tròn phía trên đỉnh nhưng **chưa có mũi tên chỉ hướng (directed arrow)** trên cung tròn.
   - Việc tính toán tiếp tuyến và vẽ mũi tên trên cung cong hoãn sang **SIM-GRAPH-03**.
3. **Bố cục Đồ thị Tổng quát (General Graph Layout):**
   - Đồ thị hiện sử dụng tọa độ cố định cho tập đỉnh A–L và thuật toán phân bổ hình ellipse cho các đỉnh có tên bất kỳ ngoài tập A–L.
   - Cảnh báo hiện tại của `GraphInputValidator` đối với các đỉnh không phải A–L sẽ trở nên **lỗi thời (stale)** sau khi bố cục đồ thị tổng quát (force-directed hoặc tự động dàn trang) được hoàn thiện ở **SIM-GRAPH-03**.
4. **Trace Recorder (SIM-GRAPH-02):**
   - SIM-GRAPH-01 chỉ giải quyết thuật toán và kết quả cuối cùng. Giai đoạn SIM-GRAPH-02 sẽ bổ sung observer ghi nhận từng bước duyệt (trace frames) mà không làm phân nhánh thuật toán nền tảng.
5. **Modal Popup Minh họa (SIM-GRAPH-03):**
   - Giao diện modal popup mô phỏng từng bước và thanh điều khiển timeline chưa được mở trong giai đoạn này.
6. **Tương thích Giao thức Tuần tự hóa Socket:**
   - Mặc dù `GraphResponse` đã bổ sung các getter/setter cho `mode`, `pathEdgeIds`, `status`, việc tương thích dây với backend Socket Server bên ngoài chưa được kiểm chứng thực tế và sẽ cần kiểm tra khi kết nối Socket thực sự được bật.

---

## 5. Kết luận

Giai đoạn **SIM-GRAPH-01** đã hoàn tất việc sửa chữa theo phản biện của Review Loop 1:
- [x] Cơ chế hủy tác vụ (`checkInterrupted()` ném `CancellationException`) hoạt động ở tất cả các vòng lặp trọng yếu của engine và được xử lý êm ái trên UI.
- [x] Phòng chống tràn số 64-bit đầy đủ với `checkedAdd` và `checkedMultiply`.
- [x] Giới hạn hiển thị trên `GraphCanvas` (cạnh song song đè nhau, khuyên chưa có mũi tên, ellipse fallback) và tính lỗi thời của cảnh báo A–L được trình bày trung thực.
- [x] Metadata bổ trợ trên `GraphResponse` (`transient solveResult`) được ghi nhận chi tiết.
- [x] 100% build sạch (`BUILD SUCCESS`), cả 3 runner trọng yếu đều PASS (`94` engine checks, `73` owner checks, `14` input checks).
- Mốc SIM-GRAPH-01 sẵn sàng để Codex thực hiện kiểm tra độc lập và **chưa đánh dấu đóng phase** trên roadmap.

## Owner closeout — Codex, 2026-10-07
OWNER_REVIEW_PASS cho phase01 sau 1 refactor loop, conversation f9d108a3-575a-4c02-be29-9bfe366937e0. Codex kiểm tra source/diff và chạy độc lập GraphEngineRunner94, GraphEngineOwnerRunner73 (oracle riêng), GraphInputValidationRunner14; tất cả PASS. git diff --check cho source PASS. Unlock phase02; các giới hạn renderer ghi trên được xử lý ở phase03. Chưa xác minh native Save PNG, không kết luận toàn bộ SIM-GRAPH đã hoàn thành.
