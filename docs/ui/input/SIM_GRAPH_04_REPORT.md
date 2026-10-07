# Báo cáo Triển khai & Xác minh SIM-GRAPH-04 (QA Medium & Lifecycle Review)

**Mốc:** SIM-GRAPH-04 — Kiểm thử QA Thuật toán, Vòng đời Popup, và Rà soát Độc lập (QA & Independent Review)  
**Thời gian:** 2026-10-07  
**Người thực hiện:** Antigravity (Gemini 3.8 Flash High), được ủy quyền bởi Anh An  
**Trạng thái triển khai:** HOÀN THÀNH — Toàn bộ 187 checks trong `GraphSimulationQa04Runner` PASS; 100% các bộ test của Owner từ Phase 01/02/03 tiếp tục PASS (`GraphSimulationLifecycleOwnerRunner` 16, `GraphSimulationOwnerRunner` 39, `GraphSimulationUiRunner` 53, `GraphGeometryOwnerRunner` 69, `GraphInputValidationRunner` 14, `InputHardeningValidationRunner` 16, `GraphQaOwnerFollowupRunner` 4).  
**Khuyến nghị:** Implementer đề xuất **PASS**; trạng thái nghiệm thu chính thức: **OWNER_REVIEW_PASS_WITH_LIMITATIONS** (Codex nghiệm thu 2026-10-07).  
**Phạm vi:** Kiểm thử medium trở xuống (10–20 đỉnh, 12–40 cạnh), bộ đáp án tính tay độc lập (không dùng engine làm self-oracle), các ca biên chưa phủ (truy vấn ngược có hướng/vô hướng, 2 thành phần không liên thông, nguồn trùng đích, cạnh 0-weight h0, cạnh song song/ngược chiều/self-loop, tên tùy ý), kiểm tra trạng thái lỗi/reopen, hủy worker bằng provider latch, triệt tiêu late callbacks, các tuyến đóng/thay thế modal, bẫy focus/phím tắt, thay đổi theme/kích thước khi modal đang mở, kiểm tra dọn dẹp vĩnh viễn, chụp canvas màn chính bằng mã, smoke tích hợp CPU, và chụp ảnh bằng chứng chọn lọc.

---

## 1. Danh mục Fixture & Bộ Đáp án Tính tay Độc lập (Independent Hand Answers)

Tuân thủ nghiêm ngặt nguyên tắc **không dùng engine làm self-oracle**, toàn bộ các ca kiểm thử trong `GraphSimulationQa04Runner` được đối chiếu trực tiếp với các đáp án tính tay độc lập:

### 1.1 Fixture 1: Đồ thị 10 đỉnh tùy ý, 12 cạnh, 2 thành phần không liên thông, cạnh song song, đối hướng, self-loop, trọng số 0
- **Tập đỉnh (10 đỉnh tùy ý):** `["N_alpha", "N_beta", "N_gamma", "N_delta", "N_eps", "N_zeta", "N_eta", "N_theta", "N_iota", "N_kappa"]`
- **Tập cạnh (12 cạnh, thỏa mãn không có đỉnh tách rời):**
  - Cạnh 0: `["N_alpha", "N_beta", 10]` (cạnh song song đắt)
  - Cạnh 1: `["N_alpha", "N_beta", 4]` (cạnh song song rẻ — tối ưu)
  - Cạnh 2: `["N_beta", "N_alpha", 6]` (cạnh đối hướng `N_beta → N_alpha`)
  - Cạnh 3: `["N_beta", "N_beta", 2]` (cạnh khuyên self-loop trên `N_beta`)
  - Cạnh 4: `["N_beta", "N_gamma", 0]` (cạnh trọng số 0 → $w_{\min} = 0$)
  - Cạnh 5: `["N_gamma", "N_delta", 3]`
  - Cạnh 6: `["N_delta", "N_eps", 2]`
  - Cạnh 7: `["N_alpha", "N_gamma", 8]` (nhánh rẽ trực tiếp khác)
  - Cạnh 8: `["N_zeta", "N_eta", 5]` (thuộc Thành phần 2)
  - Cạnh 9: `["N_eta", "N_theta", 2]` (thuộc Thành phần 2)
  - Cạnh 10: `["N_theta", "N_iota", 3]` (thuộc Thành phần 2)
  - Cạnh 11: `["N_iota", "N_kappa", 4]` (thuộc Thành phần 2)
- **Đặc điểm cấu trúc:**
  - Thành phần 1: `{"N_alpha", "N_beta", "N_gamma", "N_delta", "N_eps"}`
  - Thành phần 2: `{"N_zeta", "N_eta", "N_theta", "N_iota", "N_kappa"}`
  - Không có cạnh nối giữa Thành phần 1 và 2 (2 thành phần hoàn toàn độc lập, không có đỉnh tách rời theo validator).

#### Bảng đối chiếu đáp án tính tay (Hand Answers) cho Fixture 1:

| Tình huống kiểm thử | Chế độ | Điểm truy vấn | Kỳ vọng tính tay độc lập | Kết quả Engine & UI |
|---|---|---|---|---|
| **Truy vấn xuôi & Cạnh song song** | Directed | `N_alpha → N_delta` | Chi phí tối ưu: $4 + 0 + 3 = \mathbf{7}$.<br>Đường đi: `[N_alpha, N_beta, N_gamma, N_delta]`.<br>ID cạnh chọn: `[1, 4, 5]` (chọn cạnh 1 chi phí 4, **không chọn** cạnh 0 chi phí 10). | Khớp 100% cả Dijkstra và A*. Tô màu xanh lá chính xác cạnh ID 1. |
| **Heuristic 0-weight A*** | Directed | `N_alpha → N_delta` | $w_{\min} = 0$ (từ cạnh 4). $h[v] = hopsToGoal[v] \times 0 = 0$ cho mọi đỉnh tới được đích. Frame 1 là `PREPARE_HEURISTIC` giải thích $w_{\min} = 0, h=0$. | Khớp 100%. Diễn giải ghi nhận `wMin = 0: heuristic h = 0`. |
| **Truy vấn ngược (Directed vs Undirected)** | Directed | `N_delta → N_alpha` | `N_delta` chỉ có cạnh đi tới `N_eps`, không có cạnh ngược về `N_gamma/N_beta/N_alpha`.<br>Kỳ vọng: **NO_PATH**, chi phí `-1`, đường đi `[]`. | Khớp 100%. A* phát hiện `hopsToGoal` không chứa `N_delta`, dừng ở Frame 2 (`NO_PATH`). |
| **Truy vấn ngược (Undirected)** | Undirected | `N_delta → N_alpha` | Cạnh duyệt hai chiều: `N_delta --(5: 3)--> N_gamma --(4: 0)--> N_beta --(1: 4)--> N_alpha`.<br>Chi phí tối ưu: $3 + 0 + 4 = \mathbf{7}$.<br>ID cạnh: `[5, 4, 1]`. | Khớp 100% cả Dijkstra và A*. |
| **Cạnh đối hướng** | Directed | `N_beta → N_alpha` | Đi theo cạnh 2 (`N_beta → N_alpha`, weight 6) → Chi phí = **6**, cạnh `[2]`. | Khớp 100%. |
| **Cạnh đối hướng** | Undirected | `N_beta → N_alpha` | Đi theo cạnh 1 (weight 4) → Chi phí = **4**, cạnh `[1]`. | Khớp 100%. |
| **Hai thành phần không liên thông** | Cả 2 | `N_alpha → N_kappa` | Thuộc 2 thành phần tách biệt → **NO_PATH**, chi phí `-1`, UI hiển thị `—` và `Không có đường đi`. | Khớp 100%. |
| **Nguồn trùng đích** | Cả 2 | `N_alpha → N_alpha` | Chi phí = **0**, đường đi `[N_alpha]`, đúng 2 frame (`INITIAL → COMPLETE`), không có xét cạnh giả. | Khớp 100%. |
| **Cạnh khuyên (Self-loop)** | Cả 2 | `N_beta → N_gamma` | Cạnh 3 `[N_beta, N_beta, 2]` được duyệt với quyết định `SELF_LOOP`, không làm lặp vô tận. | Khớp 100%. |

---

### 1.2 Fixture 2: Tràn số nguyên 32-bit (Integer Overflow) trên ít cạnh lớn
- **Dữ liệu:** 10 đỉnh `N1..N10`. Cạnh `N1 → N2` trọng số `1.500.000.000`, `N2 → N3` trọng số `1.500.000.000`.
- **Kỳ vọng tính tay:** Chi phí 64-bit là `3.000.000.000` ($> \text{Integer.MAX\_VALUE} = 2.147.483.647$).
- **Kết quả:** Phép tính 64-bit chính xác; `getIntTotalCost()` ném `ArithmeticException` với thông báo `"Chi phí đường đi vượt phạm vi hỗ trợ..."`. Cả Run thường, `solveWithTrace`, và adapter đều từ chối một cách nhất quán, không xảy ra wrap số âm. Trên giao diện modal, kích hoạt `setErrorState` với thông điệp rõ ràng, vô hiệu hóa các nút phát/tốc độ.

### 1.3 Fixture 3: Giới hạn bảo vệ (Pre-allocation Guardrails) & Giới hạn Frame
- **41 đỉnh ($> 40$):** Ném `IllegalArgumentException` trước khi phân bổ dữ liệu.
- **121 cạnh ($> 120$):** Ném `IllegalArgumentException` trước khi phân bổ dữ liệu.
- **Injected Low Frame Cap:** Cấu hình ngân sách 3 frames cho một truy vấn cần 15 frames → ném `GraphTraceLimitExceededException`. Xác nhận **không phát sinh frame COMPLETE giả mạo**.

---

## 2. Kiểm thử Vòng đời, Giao diện & Xử lý Ngoại lệ (UI & Lifecycle QA)

### 2.1 Trạng thái Lỗi & Vô hiệu hóa Nút Điều khiển
Kiểm thử trực tiếp trên JavaFX Application Thread với các payload lỗi thực tế:
1. **Trọng số âm (`weight = -5`):** Validator báo lỗi dữ liệu `Trọng số âm`. Modal hiển thị `errorView`, `btnPlayPause`, `btnNext`, `btnPrev`, `btnReset`, `cmbSpeed` đều bị disable. Nút `btnErrorClose` và `btnCloseHeader` được kích hoạt. Nhấn `btnErrorClose` đóng modal an toàn.
2. **Nguồn không tồn tại (`GhostNode`):** Báo lỗi `Nguồn không tồn tại`.
3. **Đầu cạnh lạ (`GhostTarget`):** Báo lỗi `Cạnh tham chiếu đỉnh lạ`.
4. **Ít hơn 10 đỉnh (5 đỉnh):** Báo lỗi `Cần tối thiểu 10 đỉnh duy nhất`.
5. **Tràn chi phí nguyên:** Báo lỗi `Chi phí đường đi vượt phạm vi hỗ trợ`.
6. **Mở lại hợp lệ sau chuỗi lỗi:** Sau khi đóng màn hình lỗi, mở lại với đồ thị hợp lệ → modal nạp bình thường, chuyển sang trạng thái `READY` tại Frame 0, khôi phục đầy đủ quyền điều khiển của footer.

### 2.2 Provider Latch, Hủy Tác vụ & Ngăn chặn Callback Trả muộn
- **Hủy tác vụ đang loading:** Khi modal đang ở trạng thái `LOADING`, gọi `closeModal()` lập tức kích hoạt `activeWorkerTask.cancel(true)`. Luồng worker nền nhận tín hiệu ngắt `Thread.currentThread().isInterrupted()`.
- **Late-Error Callback Suppression:** Worker 1 bị đóng trong lúc tải, sau đó ném lỗi muộn `LATE_WORKER_1_ERROR`. Đồng thời, phiên mới (Session 2) được mở ngay lập tức. Nhờ cơ chế kiểm tra `token == sessionToken.get()`, lỗi trả muộn bị hủy bỏ hoàn toàn; Session 2 nạp thành công vào trạng thái `READY` mà không bị ghi đè thành lỗi.
- **Late-Ready Callback Suppression:** Worker 2 bị đóng trong lúc tải, sau đó trả về trace hợp lệ cho snapshot cũ. Đồng thời, phiên mới (Session 3) được mở với snapshot A*. Kết quả trả muộn của Worker 2 bị bỏ qua; Session 3 giữ nguyên cấu hình A* mà không bị ghi đè.
- **Số chu kỳ mở lại:** Đúng **3 chu kỳ** kiểm soát có chủ đích (không chạy soak loop 10 lần lãng phí tài nguyên).

### 2.3 Các Tuyến Đóng Modal & Thay thế Modal (Modal Replacement)
Kiểm tra thành công toàn bộ 7 tuyến đóng và thay thế modal:
1. **Header X button:** `btnCloseHeader.fire()` đóng modal và hủy worker.
2. **Footer Close button:** `btnModalClose.fire()` đóng modal an toàn.
3. **Backdrop click:** Nhấp chuột ngoài vùng modal vào `modalOverlay` đóng modal.
4. **Thay thế bằng API Contract modal:** Mở API modal tự động hủy và đóng Graph Simulation modal.
5. **Thay thế bằng Shared Input modal:** Mở Input modal tự động hủy và đóng Graph Simulation modal.
6. **Thay thế bằng CPU Comparison modal:** Mở modal so sánh CPU tự động hủy và đóng Graph Simulation modal.
7. **Thay thế bằng CPU Simulation modal:** Mở modal mô phỏng CPU tự động hủy và đóng Graph Simulation modal.

### 2.4 Bẫy Focus, Khôi phục Focus & Phím tắt
- **Focus Trap:** Khi modal mở, focus thuộc về modal (`btnCloseHeader` hoặc `btnModalClose`). Khi focus cố gắng thoát ra ngoài cây scene của modal, focus trap lập tức kéo focus trở lại modal.
- **Focus Return:** Khi modal đóng qua phím `Escape` hoặc nút Đóng, focus được hoàn trả chính xác về `graph.getBtnGraphSimulate()`.
- **Phím Tab:** Phím `Tab` di chuyển focus tuần tự qua các nút điều khiển hợp lệ; `Shift+Tab` di chuyển ngược lại.
- **Phím Space:** Nhấn `Space` khi không focus vào Button/ComboBox đóng vai trò phím tắt bật/tắt phát lại (`READY → PLAYING → PAUSED`).
- **Phím Next/Prev:** Di chuyển qua lại giữa Frame 0 và Frame 1 bằng nút điều khiển bàn phím.

### 2.5 Thay đổi Theme & Co giãn Màn hình Động khi Đang Mở
- **Đổi theme khi đang mở:** Chuyển `ThemeManager.applyTheme("dark")` rồi `ThemeManager.applyTheme("light")` khi popup đang mở. Giao diện và các lớp CSS cập nhật tức thời mà không làm gián đoạn phiên hay đóng modal.
- **Co giãn động (Responsive Breakpoint 900px):**
  - Đổi kích thước Scene về $940 \times 640$ khi modal đang mở: Chiều rộng card container $< 900$px kích hoạt bố cục xếp dọc (`currentIsHorizontal == false`).
  - Đổi kích thước Scene về $1366 \times 768$: Chiều rộng card container $\ge 900$px kích hoạt bố cục hai cột ngang (`currentIsHorizontal == true`).

### 2.6 Cô lập Màn hình Chính & Chụp Ảnh Canvas Bằng Mã
- **Bảo toàn dữ liệu chính:** Toàn bộ payload, chi phí hiển thị, chuỗi đường đi, và các nút điều khiển trên màn Graph chính giữ nguyên vẹn 100% trước, trong và sau khi mở mô phỏng.
- **Chụp ảnh Canvas bằng mã (`captureImage`):** Gọi `graphCanvas.captureImage()` kết xuất ảnh hợp lệ $1180 \times 580$ (`graph_main_canvas_programmatic.png`).  
  *Ghi nhận trung thực:* Hộp thoại native OS FileChooser (`showSaveDialog`) là hộp thoại hệ điều hành chặn luồng, không thể tự động hóa trong test headless/runner và được ghi rõ là chưa xác minh tự động.

### 2.7 Smoke Tích hợp CPU Run + Compare + Simulation
Sau khi hoàn tất các thao tác trên MainController và theme:
1. Điều hướng sang phân hệ CPU (`navigateTo("cpu")`).
2. Nhấn chạy lập lịch CPU (`btnCpuRun.fire()`) → hoàn tất thành công (`getCurrentResponse() != null`).
3. Mở và đóng modal so sánh CPU (`openCpuComparisonModal`).
4. Mở và đóng modal mô phỏng CPU (`openCpuSimulationModal`).
5. Điều hướng trở lại màn Graph mượt mà, không xảy ra xung đột controller hay rò rỉ listener.

### 2.8 Dọn dẹp Vĩnh viễn (Permanent Disposal) & Sự kiện Đóng Cửa sổ
- Gọi `main.disposePermanently()`:
  - Session của modal chuyển về `null`.
  - `workerExecutor.isShutdown() == true`.
  - Lệnh gọi `modal.startSimulation(...)` sau đó ném ngay `IllegalStateException` ("Màn hình mô phỏng đã được đóng hoàn toàn").
  - Sự kiện đóng cửa sổ OS `WindowEvent.WINDOW_CLOSE_REQUEST` kích hoạt dọn dẹp vĩnh viễn an toàn.

---

## 3. Lệnh Thực thi & Kết quả Kiểm thử Chi tiết

Toàn bộ các lệnh kiểm thử được chạy trực tiếp bằng Maven wrapper và JVM Java 17 thực tế:

### 3.1 Biên dịch
```powershell
.\mvn.cmd -q test-compile
```
*Kết quả:* `BUILD SUCCESS`.

### 3.2 Bộ kiểm thử Toàn diện SIM-GRAPH-04 (`GraphSimulationQa04Runner`)
```powershell
.\mvn.cmd exec:java '-Dexec.mainClass=com.algorithmstudio.GraphSimulationQa04Runner' '-Dexec.classpathScope=test' '-Dexec.cleanupDaemonThreads=false'
```
*Kết quả đầu ra thực tế:*
```text
=== PART 1: FUNCTIONAL & ALGORITHMIC QA (HAND-CALCULATED FIXTURES) ===
Functional QA checks passed. Starting UI & Lifecycle suite...
=== PART 2: UI & LIFECYCLE QA ===
--> Testing error states for invalid inputs
--> Testing valid reopen after errors
--> Testing controlled provider cancellation & late callbacks
--> Testing dismissal routes & modal replacement
--> Testing focus trap, focus return & keyboard navigation
--> Testing theme toggling & dynamic responsive resize while open
--> Generating selective QA04 screenshot evidence
Captured screenshot: graph_simulation_qa04_arbitrary_updated.png (1366x768, 111041 bytes)
Captured screenshot: graph_simulation_qa04_arbitrary_complete.png (1366x768, 120573 bytes)
Captured screenshot: graph_simulation_qa04_940_scrolledbody.png (940x640, 65907 bytes)
--> Verifying main workspace isolation & programmatic canvas capture
--> Testing small CPU Run + Compare + Simulation integration smoke
--> Testing permanent disposal & window close event
GRAPH_SIMULATION_QA04_PASS checks=187
[INFO] BUILD SUCCESS
```

### 3.3 Bộ kiểm thử Hồi quy của Owner & Nhập liệu
Chạy kiểm tra lại từng runner hiện có để bảo đảm không xảy ra bất kỳ hồi quy nào:

| Runner | Lệnh thực thi | Kết quả thực tế | Trạng thái |
|---|---|---|---|
| `GraphSimulationLifecycleOwnerRunner` | `.\mvn.cmd exec:java '-Dexec.mainClass=com.algorithmstudio.GraphSimulationLifecycleOwnerRunner' '-Dexec.classpathScope=test' '-Dexec.cleanupDaemonThreads=false'` | `GRAPH_SIMULATION_LIFECYCLE_OWNER_PASS checks=16` | **PASS** |
| `GraphSimulationOwnerRunner` | `.\mvn.cmd exec:java '-Dexec.mainClass=com.algorithmstudio.GraphSimulationOwnerRunner' '-Dexec.classpathScope=test' '-Dexec.cleanupDaemonThreads=false'` | `GRAPH_SIMULATION_OWNER_PASS checks=39` | **PASS** |
| `GraphSimulationUiRunner` | `.\mvn.cmd exec:java '-Dexec.mainClass=com.algorithmstudio.GraphSimulationUiRunner' '-Dexec.classpathScope=test' '-Dexec.cleanupDaemonThreads=false'` | `GRAPH_SIMULATION_UI_PASS checks=53` | **PASS** |
| `GraphGeometryOwnerRunner` | `java -cp ... com.algorithmstudio.GraphGeometryOwnerRunner` | `GRAPH_GEOMETRY_OWNER_PASS checks=69` | **PASS** |
| `GraphInputValidationRunner` | `java -cp ... com.algorithmstudio.GraphInputValidationRunner` | `GRAPH_INPUT_PASS checks=14` | **PASS** |
| `InputHardeningValidationRunner` | `java -cp ... com.algorithmstudio.InputHardeningValidationRunner` | `INPUT_HARDENING_PASS checks=16` | **PASS** |
| `GraphQaOwnerFollowupRunner` | `java -cp ... com.algorithmstudio.GraphQaOwnerFollowupRunner` | `GRAPH_QA_OWNER_FOLLOWUP_PASS checks=4` | **PASS** |

*Ghi chú quan trọng:* Các số lượng check trên là số lượng kiểm tra đơn lẻ thực tế của từng runner, **không cộng dồn lặp lại**.

---

## 4. Bằng chứng Ảnh chụp Màn hình Thực tế (Selective Evidence)

Toàn bộ ảnh chụp màn hình được kết xuất trực tiếp vào thư mục `docs/ui/screenshots/graph-simulation/` với kích thước Scene chính xác thông qua cơ chế bù trừ viền cửa sổ hệ điều hành:

| Tên File | Kích thước Ảnh | Kích thước Scene | Mô tả Trực quan & Bằng chứng Xác minh |
|---|---|---|---|
| [`graph_simulation_qa04_arbitrary_updated.png`](../screenshots/graph-simulation/graph_simulation_qa04_arbitrary_updated.png) | **1366 x 768** | 1366 x 768 | Đồ thị 10 đỉnh tùy ý (`N_alpha..N_kappa`), có hướng: Hiển thị 3 cạnh giữa `N_alpha` và `N_beta` tách rời rõ ràng (cạnh 10 trên, cạnh 4 giữa, cạnh 6 ngược hướng dưới), cạnh khuyên `N_beta` có vòng tròn và badge riêng; tại bước thư giãn cạnh `UPDATED`, cạnh đang xét màu cam, đỉnh đích vào hàng đợi Frontier. |
| [`graph_simulation_qa04_arbitrary_complete.png`](../screenshots/graph-simulation/graph_simulation_qa04_arbitrary_complete.png) | **1366 x 768** | 1366 x 768 | Hoàn tất đồ thị 10 đỉnh tùy ý: Chi phí 7, đường đi xanh lá nổi bật $N\_\alpha \to N\_\beta \to N\_\gamma \to N\_\delta$, **chọn chính xác cạnh #1 (chi phí 4) màu xanh lá, cạnh #0 (chi phí 10) giữ nguyên màu xám mặc định**, cạnh #4 (chi phí 0) màu xanh lá, bảng đỉnh cập nhật trạng thái "Đường tối ưu". |
| [`graph_simulation_qa04_940_scrolledbody.png`](../screenshots/graph-simulation/graph_simulation_qa04_940_scrolledbody.png) | **940 x 640** | 940 x 640 | Cửa sổ hẹp 940px, bố cục xếp dọc (stacked layout), thanh cuộn nội dung cuộn nhẹ (`vvalue = 0.35`): Khung diễn giải tiếng Việt hoàn chỉnh và phần trên của bảng trạng thái hiển thị rõ ràng, dễ đọc; footer cố định không bị che khuất hay tràn mép. |
| [`graph_main_canvas_programmatic.png`](../screenshots/graph-simulation/graph_main_canvas_programmatic.png) | **1180 x 580** | N/A (Canvas Node) | Ảnh chụp màn hình GraphCanvas chính thông qua phương thức `graphCanvas.captureImage()` bằng mã Java, xác nhận đường đi tối ưu A-L với chi phí 15 hiển thị chuẩn xác trên màn chính. |

---

## 5. Giới hạn Kỹ thuật & Tuyên bố Trung thực

Để bảo đảm tính khách quan tuyệt đối theo định hướng của Anh An và tài liệu roadmap:
1. **Không tuyên bố vô căn cứ:** Dự án **không** tuyên bố "hoàn toàn không rò rỉ bộ nhớ (zero heap leak)", "luôn mượt mà 60 FPS trong mọi hoàn cảnh", hay "A* luôn nhanh hơn Dijkstra". A* phụ thuộc vào tính chất heuristic và đồ thị; khi $w_{\min} = 0$, $h=0$ và A* thoái lui về cùng số bước xét như Dijkstra.
2. **Giới hạn đồ thị & Bố cục:** Bố cục đồ thị cho các đỉnh tên tùy ý sử dụng giải thuật phân bổ elip tất định. Đối với đồ thị rất dày đặc hoặc nhiều cạnh song song, nhãn trọng số vẫn có thể tiệm cận nhau; giới hạn hỗ trợ mô phỏng được chốt ở 40 đỉnh, 120 cạnh và 2.000 frames.
3. **Hộp thoại lưu tệp OS:** Chỉ xác minh chức năng kết xuất ảnh `graphCanvas.captureImage()` bằng mã; hộp thoại native `FileChooser.showSaveDialog` của hệ điều hành chưa được tự động hóa.
4. **Bảo toàn phạm vi:** Không có commit git, không reset working tree, không sửa đổi các file ngoài phạm vi (không đụng chạm cấu hình pom, mã nguồn CPU, tài liệu toàn cục).

---

## 6. Kết luận & Trạng thái Bàn giao

Mốc **SIM-GRAPH-04** đã hoàn thành toàn diện toàn bộ các tiêu chí kiểm thử medium-and-below:
- [x] Đã tạo runner mới `GraphSimulationQa04Runner` với **187 checks** độc lập hoàn toàn PASS.
- [x] 100% các bộ test hồi quy của Owner PASS (16 + 39 + 53 + 69 + 14 + 16 + 4).
- [x] Đã chụp và kiểm tra trực quan các ảnh bằng chứng chọn lọc với kích thước Scene chính xác.
- [x] Hoàn thiện tài liệu review `SIM_GRAPH_REVIEW.md` với khuyến nghị implementer **PASS**.
- Sẵn sàng bàn giao cho Codex / Owner xem xét nghiệm thu chính thức.


## Nghiệm thu chính thức — 2026-10-07

**OWNER_REVIEW_PASS_WITH_LIMITATIONS.** Owner bổ sung kiểm tra thật và chạy QA192 PASS; build SUCCESS, Surefire0 được phân biệt với runners chạy trực tiếp. Các số187 ở trên là lượt implementer trước bổ sung. Xem [owner closeout](SIM_GRAPH_OWNER_CLOSEOUT.md) để đọc source review, oracle độc lập, keyboard/lifecycle, ảnh cửa sổ hẹp và hạn chế đã xác minh. SIM-GRAPH-01→05 và 02-FIX1 đã đóng; không còn blocker trong scope medium.
