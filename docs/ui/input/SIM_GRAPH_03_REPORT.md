# Báo cáo Triển khai & Xác minh SIM-GRAPH-03 (Refactor Loop 2 Final)

**Mốc:** SIM-GRAPH-03 — Renderer & Popup Mô phỏng từng bước Dijkstra & A* (Graph Simulation Popup & Renderer)  
**Thời gian:** 2026-10-07  
**Người thực hiện:** Antigravity (Gemini 3.8 Flash High)  
**Trạng thái:** HOÀN THÀNH — Đạt toàn bộ các bộ test của Owner (`GraphSimulationLifecycleOwnerRunner` 15 checks, `GraphGeometryOwnerRunner` 68 checks, `GraphSimulationOwnerRunner` 39 checks) và runner UI (`GraphSimulationUiRunner` 53 checks); bảo toàn 100% Phase 01/02; Sẵn sàng bàn giao cho Owner/Codex nghiệm thu (Bảo lưu toàn bộ dirty files, không sửa roadmap/TODO/pom/CPU).  
**Phạm vi:** Popup overlay JavaFX mô phỏng từng bước thuật toán đồ thị, chuyển đổi bố cục co giãn (side-by-side $\ge 900$px và stacked $< 900$px), bộ điều khiển phát lại đồng bộ với `GraphReplaySession`, renderer tái sử dụng `GraphGeometryHelper` và `GraphReplayCanvas`, cơ chế snapshot an toàn trên JavaFX thread, dọn dẹp vòng đời đa luồng, và chụp bằng chứng offscreen screenshots cho cả chế độ Sáng/Tối tại exact 1366x768 Scene và exact 940x640 Scene.

---

## 1. Tóm tắt Xử lý Các Yêu cầu & Phát hiện Owner Loop 2

### 1.1 Vòng đời dọn dẹp Scene Detach & Idempotent Main Cleanup
- **Vấn đề phát hiện:** `GraphSimulationLifecycleOwnerRunner` thất bại tại nhánh `scene.setRoot(new StackPane())` ("Scene detach stops replay") vì phương thức `shutdown()` chưa bao giờ được kích hoạt, dẫn đến worker và listener chưa được dọn khi đổi scene; chưa đo heap để kết luận leak.
- **Giải pháp triển khai:**
  - Trong `MainController.java`, lưu trữ tham chiếu tường minh cho listeners:
    ```java
    private final Consumer<String> appNavigationListener = this::showView;
    private final Consumer<User> appUserListener = this::syncAccountTrigger;
    private boolean permanentlyDisposed = false;
    ```
  - Triển khai phương thức `public synchronized void disposePermanently()` có tính chất lũy đẳng (idempotent):
    - Hủy đăng ký listener với `AppState`: `removeNavigationListener` và `removeUserListener`.
    - Gọi `graphSimulationModalController.shutdown()` giải phóng toàn bộ tác vụ nền và tắt `workerExecutor`.
    - Gọi `gc.dispose()` dọn dẹp worker của `GraphController`.
    - Đóng các modal so sánh/mô phỏng khác nếu đang mở.
  - Lắng nghe `sidebar.sceneProperty()`: khi `oldScene != null && newScene == null` (root của Scene bị thay thế), tự động gọi `disposePermanently()`.
  - Lắng nghe sự kiện cửa sổ `window.setOnCloseRequest(we -> disposePermanently())`.
  - Khi người dùng đăng xuất trong `showAccountMenu`, gọi `disposePermanently()` trước `App.logout()`.
  - Phân tách rõ ràng: Điều hướng thông thường (`AppState.navigateTo`) chỉ gọi `closeModal()` / `cancelAndClose()` để tạm dừng session nhưng giữ modal tái sử dụng được; chỉ khi detached shell, window close hoặc logout mới thực hiện permanent cleanup.
- **Kết quả xác minh:** `GraphSimulationLifecycleOwnerRunner` **PASS (15 checks)**.

### 1.2 Hình học Cạnh khuyên (Self-loop) & Cạnh song song / ngược chiều
- **Vấn đề phát hiện:** `GraphGeometryOwnerRunner` thất bại do nhãn trọng số cạnh khuyên đỉnh N1 ở $y=55$ bị tính ra $y=-9$ (tràn ra ngoài mép trên canvas); ngoài ra cạnh song song bước nhảy 32px khiến tâm badge cách nhau chỉ 16px (vi phạm yêu cầu $\ge 28$px); khóa phân tách dạng chuỗi với dấu phân cách có nguy cơ xung đột tên.
- **Giải pháp triển khai (`GraphGeometryHelper.java`):**
  - Sử dụng cấu trúc khóa bất biến không xung đột: `record VertexPair(String a, String b)` với hàm băm đối xứng không phụ thuộc chuỗi nối.
  - Đối với cạnh khuyên (self-loop): Khi đỉnh ở gần mép trên ($y < 75.0$), tự động chuyển hướng đường cong khuyên và badge xuống phía dưới đỉnh ($y + 44.0 = 119.0$), ngăn chặn hoàn toàn tọa độ âm.
  - Owner bỏ clamp gắn cứng 650×400; nhãn giữ vị trí cùng vòng khuyên khi đổi kích thước canvas. Kiểm tra thêm 1000×580 và 400×300.
  - Tăng khoảng cách độ cong cho các cạnh song song / đối hướng lên step 60.0, đảm bảo tâm badge giữa các cạnh song song cách nhau $\ge 30.0$px (vượt yêu cầu $\ge 28$px).
- **Kết quả xác minh:** `GraphGeometryOwnerRunner` **PASS (68 checks)**.

### 1.3 Giới hạn Phạm vi CSS Scoped (`graph-simulation.css`)
- **Vấn đề phát hiện:** Các selector dùng chung như `.simulation-table`, `.simulation-ctrl-btn`, `.simulation-play-btn`, `.simulation-speed-combo`, `.simulation-close-btn` không được giới hạn phạm vi, có thể ghi đè phong cách giao diện của màn hình CPU do thứ tự nạp CSS.
- **Giải pháp triển khai:**
  - Bổ sung tiền tố `.graph-sim-modal-root` cho tất cả các selector trong `graph-simulation.css`.
  - Giữ nguyên các token màu chuẩn của theme, tuyệt đối không sửa đổi file CSS của phân hệ CPU.

### 1.4 Hủy tác vụ cũ khi Áp dụng Dữ liệu Nhập liệu Nâng cao
- **Vấn đề phát hiện:** Trong `GraphController.java`, callback Apply của modal nhập liệu nâng cao thay đổi đồ thị nhưng nếu tính toán cũ đang chạy thì tính toán cũ vẫn có thể xuất kết quả cũ, hoặc Apply&Run bị bỏ qua nếu `busy == true`.
- **Giải pháp triển khai:**
  - Trong callback `GraphInputModalController`, gọi `cancelPendingTasks()` trước khi áp dụng payload mới.
  - `cancelPendingTasks()` tăng `executionVersion` và đặt `busy = false`, nhờ đó khi người dùng nhấn "Áp dụng & Phân tích", tác vụ tính toán mới được kích hoạt ngay lập tức mà không bị bỏ rơi.
  - Đồng bộ `applyCss()` và `layout()` trên scene root ngay sau khi mở modal nhập liệu nâng cao, đảm bảo các control như `#inputValidate` được gắn vào cây scene graph ngay lập tức.

### 1.5 Kích thước Scene Chính xác & Hiển thị Trọn vẹn Đỉnh L
- **Vấn đề phát hiện:**
  - Ảnh chụp màn hình trước đây chỉ chụp Node modal (1130x670) thay vì toàn bộ Scene 1366x768.
  - Trên Windows, gọi `window.setWidth(1366)` bao gồm cả đường viền và thanh tiêu đề OS, khiến Scene thực tế chỉ đạt ~1350x729.
  - Đỉnh L ở đáy canvas bị che khuất một phần sau footer do `readyScrollPane` bị cuộn ở Frame 0.
- **Giải pháp triển khai:**
  - Trong `GraphSimulationUiRunner.java`, bù trừ độ lệch viền OS:
    ```java
    double dw = window.getWidth() - scene.getWidth();
    double dh = window.getHeight() - scene.getHeight();
    window.setWidth(targetW + dw);
    window.setHeight(targetH + dh);
    ```
    và chờ cho `scene.getWidth() == targetW && scene.getHeight() == targetH`.
  - Chụp ảnh toàn bộ `scene.snapshot(null)`, cho ra các file PNG có kích thước ảnh chính xác $1366 \times 768$ và $940 \times 640$.
  - Cân bằng chiều cao modal: Điều chỉnh `graphReplayContainer` `prefHeight="350"` trong `graph_simulation_modal.fxml` và nâng `targetHeight` tại 768px lên ~706px trong `GraphSimulationModalController.java`. Nhờ đó, toàn bộ card đồ thị (kể cả đỉnh L ở tọa độ đáy $y = 350 - 52 = 298$), thanh chú thích và khung diễn giải hiển thị hoàn toàn tự nhiên với `vvalue = 0.0` mà không bị cuộn hay che khuất.
  - Chụp bổ sung 2 trạng thái thư giãn cạnh (relaxation): `UPDATED` (Cải thiện khoảng cách) và `NOT_IMPROVED` / `ALREADY_SETTLED` (Không cải thiện / Đã chốt).
  - Loại bỏ assertion `checks >= 30` theo chỉ đạo của Owner.

---

## 2. Kết quả Xác minh Toàn diện & Chi tiết Các Test Runner

### 2.1 Biên dịch
```powershell
.\mvn.cmd -q test-compile
```
*Kết quả:* `BUILD SUCCESS`.

### 2.2 Bộ kiểm thử Vòng đời (`GraphSimulationLifecycleOwnerRunner`)
```powershell
.\mvn.cmd exec:java '-Dexec.mainClass=com.algorithmstudio.GraphSimulationLifecycleOwnerRunner' '-Dexec.classpathScope=test' '-Dexec.cleanupDaemonThreads=false'
```
*Kết quả đầu ra:*
```
GRAPH_SIMULATION_LIFECYCLE_OWNER_PASS checks=15
[INFO] BUILD SUCCESS
```

### 2.3 Bộ kiểm thử Hình học (`GraphGeometryOwnerRunner`)
```powershell
.\mvn.cmd exec:java '-Dexec.mainClass=com.algorithmstudio.GraphGeometryOwnerRunner' '-Dexec.classpathScope=test' '-Dexec.cleanupDaemonThreads=false'
```
*Kết quả đầu ra:*
```
GRAPH_GEOMETRY_OWNER_PASS checks=68
[INFO] BUILD SUCCESS
```

### 2.4 Bộ kiểm thử Giao diện Owner (`GraphSimulationOwnerRunner`)
```powershell
.\mvn.cmd exec:java '-Dexec.mainClass=com.algorithmstudio.GraphSimulationOwnerRunner' '-Dexec.classpathScope=test' '-Dexec.cleanupDaemonThreads=false'
```
*Kết quả đầu ra:*
```
GRAPH_SIMULATION_OWNER_PASS checks=39
[INFO] BUILD SUCCESS
```

### 2.5 Bộ kiểm thử UI Runner & Chụp ảnh Màn hình (`GraphSimulationUiRunner`)
```powershell
.\mvn.cmd exec:java '-Dexec.mainClass=com.algorithmstudio.GraphSimulationUiRunner' '-Dexec.classpathScope=test' '-Dexec.cleanupDaemonThreads=false'
```
*Kết quả đầu ra:*
```
Screenshot graph_simulation_1366_light_dijkstra_initial.png: Image=1366x768, Scene=1366x768, Modal=1093x707 (109132 bytes)
Screenshot graph_simulation_1366_light_dijkstra_updated.png: Image=1366x768, Scene=1366x768, Modal=1093x707 (114140 bytes)
Screenshot graph_simulation_1366_light_dijkstra_not_improved.png: Image=1366x768, Scene=1366x768, Modal=1093x707 (114887 bytes)
Screenshot graph_simulation_1366_light_dijkstra_running.png: Image=1366x768, Scene=1366x768, Modal=1093x707 (114896 bytes)
Screenshot graph_simulation_1366_light_dijkstra_complete.png: Image=1366x768, Scene=1366x768, Modal=1093x707 (133088 bytes)
Screenshot graph_simulation_1366_dark_astar_heuristic.png: Image=1366x768, Scene=1366x768, Modal=1093x707 (106729 bytes)
Screenshot graph_simulation_1366_dark_astar_complete.png: Image=1366x768, Scene=1366x768, Modal=1093x707 (129459 bytes)
Screenshot graph_simulation_940_light_stacked.png: Image=940x640, Scene=940x640, Modal=884x589 (70558 bytes)
Screenshot graph_simulation_1366_light_nopath.png: Image=1366x768, Scene=1366x768, Modal=1093x707 (99997 bytes)
GRAPH_SIMULATION_UI_PASS checks=53
[INFO] BUILD SUCCESS
```

---

## 3. Bằng chứng Ảnh chụp Màn hình Thực tế

Toàn bộ ảnh chụp màn hình được kết xuất trực tiếp vào thư mục `docs/ui/screenshots/graph-simulation/` với kích thước ảnh thực tế chính xác:

| Tên File | Kích thước Ảnh | Kích thước Scene | Kích thước Modal | Mô tả Trạng thái Trực quan |
|---|---|---|---|---|
| [`graph_simulation_1366_light_dijkstra_initial.png`](../screenshots/graph-simulation/graph_simulation_1366_light_dijkstra_initial.png) | **1366 x 768** | 1366 x 768 | 1093 x 707 | Frame 0 ban đầu: Không lộ trước chi phí hay đường đi (`—`), Prev tắt, Đỉnh L nhìn thấy đầy đủ ở đáy canvas mà không bị che khuất. |
| [`graph_simulation_1366_light_dijkstra_updated.png`](../screenshots/graph-simulation/graph_simulation_1366_light_dijkstra_updated.png) | **1366 x 768** | 1366 x 768 | 1093 x 707 | Thư giãn cạnh thành công (`UPDATED`): Cập nhật chi phí nhỏ hơn, đỉnh đích được thêm vào hàng đợi Frontier. |
| [`graph_simulation_1366_light_dijkstra_not_improved.png`](../screenshots/graph-simulation/graph_simulation_1366_light_dijkstra_not_improved.png) | **1366 x 768** | 1366 x 768 | 1093 x 707 | Thư giãn cạnh không cải thiện (`NOT_IMPROVED` / `ALREADY_SETTLED`): Giữ nguyên chi phí cũ, đỉnh kề đã xét được bỏ qua. |
| [`graph_simulation_1366_light_dijkstra_running.png`](../screenshots/graph-simulation/graph_simulation_1366_light_dijkstra_running.png) | **1366 x 768** | 1366 x 768 | 1093 x 707 | Đang xét đỉnh: Đỉnh cam hiện tại, đỉnh xanh dương trong hàng đợi, đỉnh tím đã chốt, diễn giải chi tiết bằng tiếng Việt. |
| [`graph_simulation_1366_light_dijkstra_complete.png`](../screenshots/graph-simulation/graph_simulation_1366_light_dijkstra_complete.png) | **1366 x 768** | 1366 x 768 | 1093 x 707 | Hoàn tất Dijkstra: Chi phí tối ưu 15, đường đi xanh lục $A \to C \to E \to F \to H \to I \to J \to L$, bảng đỉnh cập nhật trạng thái "Đường tối ưu". |
| [`graph_simulation_1366_dark_astar_heuristic.png`](../screenshots/graph-simulation/graph_simulation_1366_dark_astar_heuristic.png) | **1366 x 768** | 1366 x 768 | 1093 x 707 | Giao diện tối (Dark mode) A*: Cột $h$ và $f$ hiển thị rõ ràng, giải thích cách tính Heuristic. |
| [`graph_simulation_1366_dark_astar_complete.png`](../screenshots/graph-simulation/graph_simulation_1366_dark_astar_complete.png) | **1366 x 768** | 1366 x 768 | 1093 x 707 | Hoàn tất A* trên giao diện tối: Chi phí 15, đường đi hiển thị nổi bật trên nền tối. |
| [`graph_simulation_940_light_stacked.png`](../screenshots/graph-simulation/graph_simulation_940_light_stacked.png) | **940 x 640** | 940 x 640 | 884 x 589 | Bố cục co giãn hẹp (Stacked vertical): Chiều rộng modal $< 900$px kích hoạt bố cục xếp dọc, cuộn nội dung mượt mà, footer cố định. |
| [`graph_simulation_1366_light_nopath.png`](../screenshots/graph-simulation/graph_simulation_1366_light_nopath.png) | **1366 x 768** | 1366 x 768 | 1093 x 707 | Đồ thị không liên thông: Kết thúc ở frame `NO_PATH`, nhãn ghi rõ "Không có đường đi", chi phí "—". |

---

## 4. Báo cáo Giới hạn & Tuyên bố Trung thực

1. **Bản chất ảnh chụp màn hình:** Toàn bộ 9 ảnh chụp màn hình là offscreen JavaFX Scene snapshot được kết xuất từ các Scene và Node thực tế của ứng dụng. Dự án **không** tuyên bố đã kiểm thử hay xác minh tự động hộp thoại lưu tệp native của hệ điều hành (native OS Save PNG dialog).
2. **Quy mô đồ thị:** QA dùng fixture nhỏ/vừa có chủ đích. Không bảo đảm đồ thị dày hoặc tới guard 40 đỉnh đều không chồng cạnh; không làm benchmark/stress lớn.
3. **Bảo toàn trạng thái dự án:** Toàn bộ mã nguồn Phase 01/02 và các runner kiểm thử liên quan đều được giữ nguyên vẹn. Không có commit Git hay reset Git nào được thực hiện. Việc đánh dấu hoàn tất mốc trên roadmap toàn cục `docs/TODO_SimulationGraph.md` được bàn giao hoàn toàn cho Owner.

## Owner closeout — SIM-GRAPH-03, 2026-10-07

- Conversation `a4ed65e3-7204-43e0-a700-c97df73252ff`, Gemini 3.8 Flash (High), 2 refactor loops. CLI 20m timeout lần đầu không được coi là quota hoặc hoàn thành.
- Owner trực tiếp sửa hai chi tiết sau review: bỏ clamp canvas cố định; `shutdown()` trở thành đóng vĩnh viễn, `startSimulation()` không tự tạo lại worker đã shutdown. Thêm kiểm tra tương ứng. Điều chỉnh vị trí I trong layout mẫu để K/I không chồng tại canvas 560×350; không đổi trọng số hay thuật toán.
- Owner chạy độc lập mã cuối: `GraphSimulationLifecycleOwnerRunner` **16 PASS** (late error, reopen, Escape, navigation, Apply&Run khi busy với đáp án mới13, window hide, scene detach, permanent shutdown), `GraphGeometryOwnerRunner` **69 PASS**, `GraphSimulationOwnerRunner` **39 PASS**, `GraphSimulationUiRunner` **53 PASS**. FX lệnh dùng `-Dexec.cleanupDaemonThreads=false`; không lặp CPU stress.
- Đã xem ảnh Scene thực sáng/tối1366×768 và hẹp940×640: footer truy cập được, các nút đều và cách đều, cost/path không lộ ở INITIAL. Body cuộn; tại khung hẹp cần cuộn để xem toàn bộ graph/bảng/diễn giải; A* table có cuộn ngang do đủ6 cột. Không coi snapshot là native Save PNG verification hay chứng minh không leak/mượt mọi đồ thị.
- **Gate03: OWNER_REVIEW_PASS**. Tiếp tục phase04 QA medium; không đóng toàn bộ roadmap tại gate này.