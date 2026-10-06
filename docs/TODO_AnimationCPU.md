# TODO_AnimationCPU — Minh họa từng bước cho 6 thuật toán CPU

Ngày lập: 2026-10-06. Chủ sở hữu: Anh An. Người triển khai/review: Codex.

## 1. Mục tiêu, trạng thái và cách thực thi

**Hoàn thành và owner review PASS ngày 2026-10-06.** Antigravity Task Runner triển khai tuần tự01→04 với Gemini 3.8 Flash (High); Codex kiểm tra độc lập, cập nhật handoff và đóng05. Bằng chứng: [ANIM_CPU_REVIEW.md](ui/input/ANIM_CPU_REVIEW.md),18.040 assertions/22 runners +5 Input01 batches và build PASS. Phạm vi chỉ CPU.

- [x] **ANIM-CPU — Sản phẩm:** minh họa FCFS, SJF, Priority, RR, SRTF, MLFQ bằng Gantt chạy dần, trạng thái tiến trình, hàng đợi, lời giải thích và điều khiển từng bước.

Tiền đề: ADV-01/ADV-02 đã review PASS. Đọc `docs/TODO_ADV.md`, `docs/ui/input/ADV_01_REVIEW.md`, `ADV_02_REVIEW.md` và `docs/technical-handoff/07_CPU_CONTRACT.md` trước khi triển khai. Không mở lại hoặc sửa lịch sử task đã đóng.

Thực hiện tuần tự **ANIM-CPU-01 → 02 → 03 → 04 → 05 → owner review/closeout**. Không đánh dấu hoàn thành bằng việc tạo UI giả hoặc chỉ thêm hiệu ứng xuất hiện cho kết quả cuối. Mỗi bước phải có diff, kiểm tra và báo cáo trước khi mở bước phụ thuộc. Mặc định Codex thực thi trực tiếp; chỉ dùng Antigravity khi người dùng yêu cầu rõ, theo skill hiện hành và model được xác minh.

## 2. Phạm vi và các file nền tảng

| Thành phần | File cần đọc | Vai trò |
| --- | --- | --- |
| Engine thật | `src/main/java/com/algorithmstudio/service/cpu/CpuSchedulingEngine.java`, `ProcessWorkingState.java`, `CpuSchedulingBudget.java` | Sáu thuật toán, thứ tự sự kiện, quantum/boost và giới hạn |
| Kết quả | `model/CpuRequest.java`, `CpuResponse.java`, `ProcessTask.java`, `ProcessMetric.java`, `GanttSegment.java` dưới package hiện tại | Input, segments, CT/TAT/WT/RT |
| Màn CPU | `controller/CpuController.java`, `view/cpu.fxml` | Input đã Apply, chọn thuật toán, cấu hình, Run/reset/export |
| Gantt | `component/GanttChartPane.java` | Hình học track/ticks, IDLE, tooltip, cuộn ngang |
| Overlay mẫu | `controller/MainController.java`, `CpuComparisonModalController.java`, `view/cpu_comparison_modal.fxml` | Loading/error/ready, hủy worker, focus và responsive |
| Nhập liệu/theme | `service/input/CpuInputParser.java`, `CpuInputValidator.java`, `util/ThemeManager.java`, CSS hiện tại | Cấu hình áp dụng cho từng thuật toán và giao diện sáng/tối |
| Kiểm tra | `src/test/java/com/algorithmstudio/*Cpu*Runner.java`, các comparison/input runners | Giữ bằng chứng cũ, thêm kiểm tra mới |

Các đường dẫn package rút gọn ở bảng trên nằm trong `src/main/java/com/algorithmstudio/` hoặc `src/main/resources/com/algorithmstudio/` tương ứng. Kiểm tra tên API thực tế trước khi sửa; tên lớp mới trong roadmap là đề xuất.

**Trong phạm vi:** thêm bộ ghi trace từ engine, phiên phát lại độc lập, popup minh họa, điều khiển và QA cho sáu thuật toán. Tái sử dụng Java 17/JavaFX và overlay/theme hiện có; không cần thư viện mới.

**Ngoài phạm vi:** minh họa Graph, hoạt hình so sánh sáu thuật toán cùng lúc, I/O, đa CPU, chi phí chuyển ngữ cảnh, xuất video/GIF, lưu phiên, database/backend/socket mới, đổi thuật toán hoặc công thức thống kê, sửa README/pom/tài khoản hay dọn mã không liên quan. Không mở Stage production riêng.

## 3. Hành vi sản phẩm đã chọn cho bản đầu

### 3.1 Điểm vào và nguồn dữ liệu

- Thêm nút nhãn **“Mô phỏng từng bước”** trong header card Gantt, cạnh tiêu đề/phụ đề ở bên phải; nút phụ, không thay nút Run hoặc chen vào bộ chọn sáu thuật toán. Ở cửa sổ hẹp, header xuống dòng và nút vẫn tiếp cận được.
- Khi nhấn, dùng **dữ liệu đã Apply + thuật toán hiện đang chọn + cấu hình liên quan tại thời điểm nhấn**. Đây là lần mô phỏng mới, không dùng `currentResponse` cũ nếu nó thuộc thuật toán/cấu hình khác.
- Capture giá trị thô trên FX thread thành phiên bất biến. Parse/validate/tính trace ngoài FX thread. Áp dụng cùng quy tắc với Run: FCFS không bị chặn bởi MLFQ ẩn không hợp lệ; RR validate quantum; Priority validate mode/priority; MLFQ validate Q0/Q1/Q2/boost. Không dùng contract validate-all của Compare cho tính năng này.
- Dùng dữ liệu committed, không dùng draft chưa Apply hoặc tự thay dữ liệu mặc định. Đóng popup không Apply và không đổi selected algorithm, cấu hình, payload, response, Gantt/bảng/CSV màn chính.
- Chỉ mở một phiên. Trong lúc normal Run đang bận, nút bị vô hiệu hóa theo cơ chế hiện có. Khi popup mở, nền không nhận thao tác.

### 3.2 Popup và bố cục

Tiêu đề **“Mô phỏng từng bước”**, icon phù hợp, X; phụ đề gồm thuật toán, số tiến trình và cấu hình ngắn. Đơn vị là **đơn vị thời gian mô phỏng**, không tự gán milliseconds.

| Vùng | Nội dung bắt buộc |
| --- | --- |
| Trạng thái | Loading, lỗi có hướng dẫn, hoặc phiên sẵn sàng; không hiển thị trace dở dang như thành công |
| Tổng quan phiên | Thời điểm t, bước k/N, tiến trình đang chạy hoặc CPU rảnh; trạng thái Đang phát/Tạm dừng/Kết thúc |
| Gantt minh họa | Tiền tố lịch đã thực thi, đoạn đang chạy tăng dần, con trỏ thời gian; màu tiến trình ổn định và IDLE riêng |
| Hàng đợi | Các tiến trình ready theo thứ tự có ý nghĩa; MLFQ hiển thị riêng Q0, Q1, Q2 và quantum còn lại |
| Bảng trạng thái | Tên, arrival, burst, remaining, trạng thái; Priority thêm ưu tiên, MLFQ thêm mức/quantum. Có trạng thái Chưa đến/Đang chờ/Đang chạy/Hoàn tất |
| Giải thích | Sự kiện tại bước hiện tại và lý do chọn/giữ/ngắt/chuyển hàng; tiếng Việt, dựa trên trace thật |
| Điều khiển | “Bước trước”, “Bắt đầu”/“Tạm dừng”/“Tiếp tục”, “Bước tiếp”, “Làm lại”; tốc độ 0.5×/1×/2×; nút “Đóng” |

- Header/footer cố định, body cuộn; Gantt cuộn ngang và có tooltip đầy đủ. Tái sử dụng kích thước overlay tương đương Compare/advanced input.
- Hai vùng hàng đợi và bảng trạng thái có thể đặt cạnh nhau khi **chiều rộng nội dung thực tế ≥900px**, xếp dọc khi <900px; đo chiều rộng sau padding/gutter, tránh lỗi từng xảy ra ở Compare.
- Điều khiển cùng nhóm có chiều cao và khoảng cách đều. Bước trước/Bước tiếp/Làm lại dùng cột đều; nút phát có thể rộng hơn nhưng giữ chiều cao/gap đồng bộ. Nhãn thay đổi không làm layout giật.
- Theme xám/xanh của ứng dụng, sáng/tối, CSS scoped; không inline style hoặc tọa độ tuyệt đối cho bố cục trang. Không cần hiệu ứng bay/chuyển động phức tạp trong bản đầu; highlight/fade nhẹ đủ rõ.
- Mỗi hàng đợi có thể cuộn khi dài; bảng dùng virtualization. Không tạo 1.000 thẻ tiến trình cố định cùng lúc hoặc giảm cỡ chữ để ép vừa.

### 3.3 Quy tắc điều khiển và đồng bộ hiển thị

- Ready bắt đầu ở **frame0: trước khi tiếp nhận arrivals tại t=0**, mọi tiến trình Chưa đến, Gantt chưa chạy. Không autoplay. “Bắt đầu” hoặc “Bước tiếp” mới xử lý bước đầu.
- Một **bước** là một mốc sự kiện có ý nghĩa, không phải một đơn vị thời gian. Các sự kiện cùng timestamp được gom thành một frame nguyên tử, có danh sách diễn giải theo đúng thứ tự; frame0 và frame tiếp nhận tại t=0 có thể cùng thời gian.
- “Bước tiếp” và “Bước trước” luôn tạm dừng rồi đi đến frame kế/trước. Nếu đang nội suy giữa hai mốc, Bước trước về mốc trước đó, Bước tiếp đến mốc kế. Ở một frame chính xác, đi sang frame liền kề; không bỏ bước.
- “Làm lại” dừng, về frame0, giữ snapshot/tốc độ phiên. Không tính lại engine và không reset dữ liệu màn chính.
- Pause giữ đúng playhead. Resume tiếp tục từ đó. Tốc độ thay đổi chỉ tốc độ xem, không đổi simulation time, trace, lịch hoặc kết quả.
- Kết thúc: dừng timer, trạng thái Kết thúc, mọi tiến trình hoàn tất, Gantt/kết quả khớp engine; vô hiệu Bước tiếp. Muốn phát lại dùng Làm lại, không tự lặp.
- Frame0 vô hiệu Bước trước/Làm lại khi không có gì cần reset. Loading/error chỉ cho đóng và các hành vi hợp lệ; không cho phát trace cũ.
- CT/TAT/WT/RT nếu hiển thị trong popup chỉ công bố cho tiến trình đã hoàn tất; trước đó hiển thị “—”, không dùng số0 giả. Thống kê cuối chỉ xuất hiện khi kết thúc; không gây hiểu nhầm rằng số cuối đã đạt ở bước đầu.
- Khi nội suy t giữa hai sự kiện, remaining giảm theo thời gian CPU thực chạy; hiển thị có thể một chữ số thập phân. Quantum chỉ giảm ở tiến trình đang chạy. Tổng CPU đã chạy + remaining phải bằng burst; phần preview không sửa trạng thái trace.
- Điều khiển dùng JavaFX Timeline/clock trên FX thread; dữ liệu sự kiện là nguồn sự thật. Không `Thread.sleep` trên FX thread, không phụ thuộc mỗi callback đến đúng giờ. Khi UI chậm, dùng thời gian thực đã trôi và xử lý mốc theo thứ tự; không bỏ sự kiện hoặc chạy double.
- Mỗi khoảng giữa hai mốc có thời lượng xem chuẩn 1 giây ở tốc độ1×; tiến trình nội suy simulation time trong khoảng đó. Khoảng idle dài cũng dùng khoảng xem này, không đợi hàng giờ. Hiển thị “Phát theo mốc sự kiện; tốc độ phục vụ minh họa”.
- Hai frame cùng timestamp (frame0 → admission/dispatch tại t=0) chuyển nguyên tử khi phát, không nội suy hoặc chia cho khoảng thời gian0. Các nút từng bước vẫn truy cập được cả hai frame. Lời giải thích chỉ đổi tại mốc; không tạo sự kiện giả ở giữa khoảng.

## 4. Trace phải phản ánh quyết định thực của sáu thuật toán

**Không suy diễn lý do chọn CPU/hàng đợi từ Gantt cuối.** `GanttSegment` hiện chỉ có name/start/end; các đoạn liền kề cùng tên có thể được gộp, không đủ để biết hết quantum hay boost. Thêm recorder/observer vào engine thật và giữ sự kiện ngay cả khi Gantt gộp đoạn. Không viết một scheduler riêng cho animation.

| Thuật toán | Những điều phải thấy và giải thích |
| --- | --- |
| FCFS | Arrival vào ready; chọn theo arrival/thứ tự input. Tiến trình mới đến không ngắt tiến trình đang chạy |
| SJF | Chọn burst nhỏ nhất trong ready khi CPU rảnh; không ngắt. Tie theo arrival rồi input index |
| Priority | Chọn ưu tiên theo mode lower/higher hiện tại; tie chung. Arrival ưu tiên tốt hơn không ngắt vì phiên bản không ngắt |
| RR | Ready FIFO, quantum còn lại, hết quantum/requeue. Arrivals tại mốc hết quantum vào queue trước tiến trình bị đưa lại cuối |
| SRTF | Remaining của running/ready; ngắt chỉ khi arrival có remaining nhỏ hơn. Remaining bằng nhau giữ running, lời giải thích ghi rõ |
| MLFQ | Chọn hàng cao nhất; FIFO từng hàng; hết quantum xuống hàng hoặc quay cuốiQ2; preemption do Q0 giữ quantum và đưa running về đầu hàng cũ; boost/reset quantum/thứ tự đúng |

Giữ toàn bộ quy tắc ADV-01: một CPU/một burst, không I/O/context switch; timeline từ0 có IDLE, cùng tie-break và công thức. Tại cùng mốc: cập nhật execution/completion → tiếp nhận arrivals → boost nếu có → requeue/demotion khi boost không thay thế → dispatch. Completion trùng boost không tái nhập; quantum trùng boost không demote lần nữa. Boost xử lý Q0→Q1→Q2 FIFO, running chưa xong ở đầu hàng cũ, arrivals cùng mốc vào Q0 trước boost; khi idle bỏ các boost không có ready process.

Non-preemptive vẫn cần frame arrival trong khoảng chạy dài, dù Gantt không đổi running. Ghi sự kiện theo thời gian thực của thuật toán, không xuất arrival timestamp cũ sau completion mới rồi gọi đó là trace có thứ tự. CPU có thể vẫn chạy cùng tiến trình qua một mốc arrival, quantum hoặc boost; trace không được mất mốc đó do merge Gantt.

## 5. Contract, chi phí bộ nhớ và vòng đời

### 5.1 Contract đề xuất

- `CpuSimulationSnapshot`: input/config/algorithm deep immutable; tên và cấu hình validate bằng đường Run hiện hành. Không reuse mutable requests/working state giữa phiên.
- `CpuSimulationTrace`: snapshot + danh sách frame/sự kiện/delta có thứ tự + checkpoints + kết quả `CpuResponse` được defensive-copy. Không trả tham chiếu mutable vào engine.
- Frame gồm index, timestamp, ordered events và thay đổi trạng thái/hàng đợi. Event types có thể gồm ARRIVAL, DISPATCH, PREEMPT, QUANTUM_EXPIRED, REQUEUE, DEMOTE, BOOST, COMPLETE, IDLE_START/END. Chốt danh sách/API sau đối chiếu engine, ghi trong báo cáo01.
- Reason codes và dữ liệu quyết định (remaining/burst/priority/queue/tie) do engine cung cấp; UI dịch thành lời giải thích. Không ghi tên tiến trình chứa ký tự markup thành HTML.
- Frame biểu diễn trạng thái **sau toàn bộ sự kiện tại mốc**, có nhiều nhất một running, mỗi ready process ở đúng một queue, completed không nằm ready/running. Không để trạng thái trung gian tự mâu thuẫn hiện trên UI.
- Engine có entrypoint trace tùy chọn, ví dụ `scheduleWithTrace`; `schedule(request)` cũ vẫn dùng cùng thuật toán, không tạo trace khi không được yêu cầu. Không đổi `AlgorithmClient`/DTO wire cũ nếu wrapper riêng đủ dùng; nếu cần đổi phải chứng minh tương thích.
- Replay dựng trạng thái frame bằng checkpoint+delta. Bước trước/seek không gọi lại scheduler. Giữ checkpoint định kỳ128 frames và frame0; không deep-copy toàn bộ1.000 tiến trình cho mọi event.

### 5.2 Budget mặc định để triển khai

Giữ limits engine: 1.000 processes, 2.000 segments, 50.000 iterations/events, signed32-bit timeline và nguồn2MB. Thêm budget trace riêng:

| Giới hạn | Giá trị | Cách tính |
| --- | ---: | --- |
| Frames | 10.000 | Bao gồm frame0 và frame cuối |
| Events + delta operations | 100.000 | Đếm mọi event và mỗi thay đổi trạng thái/queue; boost n tiến trình phải đếm theo n, không chỉ1 boost |
| Checkpoint cells | 200.000 | Tổng bản ghi trạng thái tiến trình và queue-membership được lưu ở mọi checkpoint |
| Explanation characters | 4.000.000 | Tổng độ dài UTF-16 của lời giải thích các event được giữ; chặn trước append, gồm cả frame0 |

Bổ sung khi review ngày 2026-10-06: fixture RR quantum1, tên60.000 ký tự và burst64 tạo **11.533.247 ký tự giải thích với chỉ413 operations**, trong khi normal Run hợp lệ (makespan103). Budget số thao tác không đủ chặn việc lặp tên dài trong chuỗi giải thích. Giới hạn ký tự bổ sung chỉ áp dụng trace, không sửa giới hạn tên hoặc validation của Run/Compare; báo cáo01/04 phải ghi kiểm tra và tradeoff này.

Không tạo trace theo từng tick đến makespan, không dùng ma trận frames×processes. Vượt budget phải trả lỗi hướng dẫn giảm dữ liệu/đổi tham số; normal Run/Compare vẫn dùng budget hiện có và có thể chạy được. Không cắt bỏ events rồi trình bày như trace đầy đủ. Nếu cần thay các mức trên do đo hiệu năng, owner phải ghi lý do/số đo trong báo cáo trước closeout; không âm thầm tăng/giảm.

### 5.3 Lifecycle và accessibility

- Modal mở loading ngay; worker daemon riêng, cancellation token/generation và Future.cancel(true). Engine/recorder kiểm tra ngắt, kể cả vòng boost và checkpoint lớn.
- X/Đóng/Escape/backdrop/navigation/modal replacement/window hide đều dừng Timeline, hủy worker, bỏ callback cũ và giải phóng phiên/timer/listeners. Kết quả đến muộn không mở lại hoặc ghi vào phiên mới.
- MainController và CpuController phối hợp một cleanup idempotent. Không gọi callback đóng đệ quy; không tích lũy listeners qua mỗi lần mở. Reset normal CPU hoặc Apply input phải invalid phiên nếu có thay đổi từ nguồn bên ngoài.
- Reopen dùng input/config mới; không giữ trace/tốc độ tiến trình cũ ngoài default tốc độ1×. Loading/error phải clear dữ liệu cũ. Không spawn lặp khi bấm liên tiếp.
- Focus bắt đầu trong popup, Tab/ShiftTab xoay trong các control đang enabled ở mọi state; Escape đóng và trả focus về nút minh họa. Default Run dưới nền tạm đình chỉ. Space chỉ phát/pause khi không xung đột control đang focus; không hijack thao tác ComboBox/Button. Các nút có accessibleText, trạng thái có chữ, không chỉ màu.

## 6. Task queue và phạm vi sửa

### ANIM-CPU-01 — Trace từ engine thật

- [x] Chốt event/frame schema và boundary ordering, reason codes, immutability, budgets, checkpoints; báo cáo `docs/ui/input/ANIM_CPU_01_REPORT.md`.
- [x] Thêm recorder tùy chọn vào cả sáu đường thuật toán; preserve normal schedule và không trace khi Run/Compare thường.
- [x] Kiểm tra arrival giữa non-preemptive execution, tie, idle, merged segments, RR/SRTF/MLFQ boundaries; final trace-result bằng normal result.
- [x] Thêm pure runner có expected tính tay, không dùng cùng recorder làm oracle; đo giới hạn/cancellation, input không mutate.

Write scope: `service/cpu` và model trace mới, tests mới, báo cáo01. Không sửa UI, Graph, global roadmap closeout, hoặc phá các expected đúng của tests cũ để làm PASS.

### ANIM-CPU-02 — Replay controller độc lập UI

- [x] Xây trạng thái ready/playing/paused/finished và playhead từ trace; next/previous/reset/speed/interpolation đúng mục3.
- [x] Restore checkpoint+delta, không chạy lại engine; CPU time conservation, queue order và quantum carry chính xác.
- [x] Kiểm tra bằng fake clock/deterministic time, không test bằng ngủ/chờ thời gian dài; backlog callback, frame0 cùngt0, cuối phiên và speed change khi paused/playing.
- [x] Báo cáo `ANIM_CPU_02_REPORT.md`; không phụ thuộc control JavaFX để kiểm tra phần state machine.

Write scope: service/replay classes mới, tests mới, báo cáo02. Trace contract chỉ đổi nếu cần và bổ sung kiểm tra tương thích; chưa sửa MainController.

### ANIM-CPU-03 — Popup và tích hợp CPU

- [x] Thêm nút trong header Gantt; popup loading/error/ready, worker lifecycle, snapshot theo Run, không mutate main.
- [x] View/controller/CSS riêng, đăng ký theme; Gantt replay component có thể reuse geometry/tooltip của GanttChartPane nhưng không giữ shared Node hoặc đổi Gantt màn chính.
- [x] Đủ sáu thuật toán, MLFQ ba queues; ready/current process/remaining/lời giải thích cập nhật cùng frame/playhead.
- [x] Đủ controls, focus/default-button cleanup, close/reopen và responsive actual inner width.
- [x] Báo cáo `ANIM_CPU_03_REPORT.md`; kiểm tra FX thread và lifecycle bằng latches, không chỉ nhìn ảnh.

Write scope: CpuController/MainController tối thiểu, cpu.fxml, controller/view/CSS simulation mới, ThemeManager, replay Gantt component, tests/báo cáo03/screenshots. Không thay UI Compare/advanced input, engine scheduling policy, account/Graph. Nếu sửa GanttChartPane chung phải chứng minh hình học/behavior thường giữ nguyên.

### ANIM-CPU-04 — Fixtures, hiệu năng và UI QA

- [x] Đủ fixture ở mục7, cả normal/trace/replay khớp; phát đến cuối và đi lùi/tiến lại cho cùng trạng thái.
- [x] Test loading/error/playing/paused/finished, close tất cả routes, repeated click, stale callback, cancel/reopen mới, main invariants.
- [x] Light/dark tại1366×768,1440×900,1920×1080,940×640,960×600; thêm1100×720 và resize qua actual900px. Đo bounds/gaps/overflow; screenshot sau layout ổn định, xem trực tiếp.
- [x] Capture ban đầu, giữa phiên, MLFQ boost và cuối phiên; cuộn để chứng minh đủ queues/bảng/footer. Thư mục `docs/ui/screenshots/animation-cpu/`.
- [x] Stress giới hạn, long idle/burst, many arrivals, checkpoint seek; ghi kích thước trace/bộ nhớ, thời gian tạo/restore trên máy kiểm tra. Không giữ listener/timer sau close nhiều lần.
- [x] Báo cáo `ANIM_CPU_04_REPORT.md`; build và các regressions liên quan PASS.

Write scope: tests/báo cáo/screenshots. Fix production code theo finding cụ thể; không tự mở rộng chức năng.

### ANIM-CPU-05 — Owner review, handoff và closeout

- [x] Owner đọc diff/contract/lifecycle/scope, tự chạy kiểm tra độc lập và xem ảnh; không tin riêng exit0 hoặc báo cáo agent.
- [x] Cập nhật handoff03/07/09/11 và lập `docs/ui/input/ANIM_CPU_REVIEW.md` với commands/counts, fixtures, ảnh, tradeoffs/budgets và hạn chế thực tế.
- [x] Ghi model/conversation/refactor nếu có delegation được ủy quyền; không tự commit/tag/reset/clean Git.
- [x] Chỉ owner đánh dấu roadmap/task sản phẩm[x] sau review PASS và hết blocker. Nếu phát hiện lỗi sau closeout, tạo ANIM-CPU-FIX1 với finding/evidence, giữ lịch sử.

## 7. Bộ kiểm chứng bắt buộc

### 7.1 Fixtures tính tay và edge cases

1. **Non-preemptive arrival:** P1(0,5),P2(1,2),P3(2,1),P4(3,1). FCFS giữ P1[0,5], arrival frames t1/t2/t3 vẫn hiện; SJF dispatch P3 ởt5 trước P4 rồi P2. Tie P3/P4 theo arrival. Thêm Priority cả hai mode, arrival tốt hơn không ngắt.
2. **SRTF:** P1(0,8),P2(1,4),P3(2,2),P4(3,1). Trace running: P1[0,1],P2[1,2],P3[2,4],P4[4,5],P2[5,8],P1[8,15]. Ởt3 P4 remaining1 bằng P3 remaining1 nên không ngắt. Final CT15,8,4,5; WT7,3,0,1; RT0,0,0,1 theo input.
3. **RR q2:** P1(0,4),P2(2,1),P3(2,1),P4(2,1). P1[0,2],P2[2,3],P3[3,4],P4[4,5],P1[5,7]. Ởt2 queue sau requeue: P2,P3,P4,P1. Quantum event không bị mất; giữ input order arrivals cùngt.
4. **MLFQ boost collision:** dùng fixture đã có ADV-01: P1(0,10),P2(0,10),P3(5,1), quanta4/8/16, boost5; prefix P1[0,4],P2[4,5],P2[5,9],P3[9,10]. Có thể dùng3 tiến trình ở pure tests; UI fixture phải thêm tiến trình arrival muộn hợp lệ. Đọc trace t5 để chứng minh admission/boost/running-head và không duplicate.
5. **MLFQ higher-queue preemption:** P1(0,10),P2(3,1),Q2/Q4/Q8,boost100 trong pure fixture. P1 chạy Q0[0,2],Q1[2,3], bị P2 ngắt; khi quay lại Q1 còn quantum3, không reset4. Bổ sung Q2 tail round-robin, completion/quantum/arrival trùngboost và empty-idle skip.
6. **Idle/scale:** bốn tiến trình arrival rất muộn, burst ngắn; trace nhảy idle theo sự kiện, không tạo hàng triệu frames. Gantt/tooltip giữ đúng số thời gian, không cố tạo vùng vẽ hàng tỷ pixel.
7. **Merge Gantt:** một tiến trình RR nhiều lượt (pure test), cùng tên liền kề được merge nhưng trace vẫn có quantum events. Tương tự MLFQ boost mà cùng running được chọn lại.
8. **Isolation:** input tên có dấu/phẩy/ngoặc kép, mutate request/getter bên ngoài, cancelled draft; trace nguyên vẹn. Final CT/TAT/WT/RT và makespan như normal; average CT không bị nhầm TAT.
9. **Budgets/errors:** invalid selected config, overflow,1001 processes, recorder overrun, boost large-change budget, interruption ở recorder/checkpoint; fail no partial. Cấu hình không áp dụng sai không chặn FCFS.

Bộ1–5 là minimum; bổ sung tie/nonzero-arrival/all-six default dataset và oracle hiện có. Pure engine tests được ít hơn4 tiến trình, validation UI vẫn tối thiểu4. Không thay expected bằng output vừa nhận hoặc chỉ so hai đường cùng implementation.

### 7.2 Commands và regressions

Build: `.\mvn.cmd clean compile test test-compile`. Surefire hiện chạy0tests; phải execute runner có assertions bằng `.\mvn.cmd -q exec:java '-Dexec.mainClass=com.algorithmstudio.<Runner>' '-Dexec.classpathScope=test'`. Mỗi UI runner JVM riêng; không chạy hai UI suites đồng thời làm nhiễu focus.

- Engine/trace thay đổi: `CpuEngineValidationRunner`, `CpuSrtfMlfqValidationRunner`, `CpuInputValidationRunner`, `CpuComparisonValidationRunner`, `CpuComparisonOwnerValidationRunner` và runner trace/replay mới.
- Lifecycle/UI chung thay đổi: `CpuLifecycleValidationRunner`, `CpuAdv01cUiValidationRunner`, `CpuAdvancedReviewValidationRunner`, `CpuComparisonUiValidationRunner`, `CpuComparisonLifecycleReviewRunner`, `AdvancedInputUiValidationRunner`; Input01/Input05Fix1/GraphInput/InputHardening khi ảnh hưởng shared overlay/validation/theme.
- CSV source/export contract và reset giữ nguyên; không tuyên bố đã kiểm tra native Save dialog nếu chưa thực hiện. Báo cáo phân biệt assertion evidence, screenshot evidence và giới hạn chưa tự động hóa.
- Sau một lần build/check PASS, chỉ lặp hoặc mở rộng khi có thay đổi mới/failure/chưa rõ. Không sửa tests cũ để bỏ assertion vì animation làm hỏng Run/Compare.

## 8. Điều kiện hoàn thành và manifest

**Sản phẩm hoàn thành khi:** sáu thuật toán đều có trace quyết định thật và phát lại đúng; điều khiển quay lui/tiến/pause/speed/reset xác định; MLFQ queues/quantum/boost đúng; kết thúc bằng lịch/statistics normal engine; UI sáng/tối/viewport/focus đạt; timer/worker không sống sau close; main và Compare không đổi; budgets/handoff/independent review đầy đủ.

| Task | Trạng thái ban đầu | Phụ thuộc | Bằng chứng đóng |
| --- | --- | --- | --- |
| ANIM-CPU-01 | OWNER_REVIEW_PASS | ADV-01/02 PASS | Trace1205 + owner9345 + regressions1379; report01 |
| ANIM-CPU-02 | OWNER_REVIEW_PASS | 01 review PASS | Replay572 + owner3604; trace regressions10550; report02 |
| ANIM-CPU-03 | OWNER_REVIEW_PASS | 02 review PASS | UI169/lifecycle111 + owner UI384/lifecycle102/stress118; 12 exact viewport images; report03 |
| ANIM-CPU-04 | OWNER_REVIEW_PASS | 03 review PASS | QA536 + owner UI426/lifecycle170/stress118; 18,040 unique checks +5 Input01 batches; report04 |
| ANIM-CPU-05 | OWNER_REVIEW_PASS | 04 review PASS | Independent ANIM_CPU_REVIEW; handoff03/07/09/11; build/status/links/source scope PASS |

Tài liệu này chỉ mở roadmap animation CPU mới; không thay đổi trạng thái ADV-01/ADV-02 đã đóng và không tạo tác vụ triển khai Graph.
