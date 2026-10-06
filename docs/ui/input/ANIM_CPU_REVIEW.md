# ANIM-CPU — Owner review và bàn giao

Ngày nghiệm thu:2026-10-06. Owner:Codex. **OWNER_REVIEW_PASS** cho toàn bộ `TODO_AnimationCPU.md`, ANIM-CPU-01→05. Bản dựng và chức năng đã kiểm tra; không commit/tag và không triển khai Graph animation.

## 1. Kết quả sử dụng

Trong màn **Lập lịch CPU**, chọn một trong FCFS/SJF/Priority/RR/SRTF/MLFQ, cấu hình tham số và dữ liệu đã Apply, rồi nhấn **Mô phỏng từng bước** trong header Gantt. Popup mở tại t=0 trước admission, không tự phát. Bắt đầu/Tạm dừng/Tiếp tục, Bước trước/Bước tiếp, Làm lại và tốc độ0.5×/1×/2× điều khiển một trace bất biến. Gantt chạy dần, hàng đợi, remaining/quantum và giải thích cùng mốc; chỉ công bố CT/WT/TAT/RT của tiến trình hoàn tất và tổng kết khi kết thúc.

Nút cùng nhóm cao36px, gap8px; Previous/Next/Reset rộng96px bằng nhau. Light/dark, header/footer cố định, body/Gantt cuộn, bố cục ngang/dọc dựa trên chiều rộng nội dung thực900px. Đóng popup không Apply kết quả mô phỏng vào màn chính.

## 2. Phạm vi và review nguồn

- Engine ghi sự kiện ngay trong sáu vòng lập lịch thật; normal schedule và trace dùng cùng thuật toán. Không suy hàng đợi/quyết định từ Gantt cuối, không thêm scheduler giả. Sparse delta + checkpoint128 tránh ma trận frames×processes.
- Snapshot deep immutable capture canonical committed input/config liên quan trên FX thread; parse/trace ở worker riêng. FCFS không bị tham số RR/MLFQ ẩn chặn; Compare vẫn validate-all. Response cuối defensive-copy; collection/reason state không rò tham chiếu mutable.
- Replay pure Java dùng monotonic clock/fake clock, giữ overshoot, same-timestamp admission, pause/resume và quantum carry. Không chạy lại engine khi quay lui, reset hoặc đổi tốc độ. Bộ kiểm tra độc lập xác nhận executed+remaining=burst và một tiến trình ở đúng một trạng thái/queue.
- Main overlay giữ generation/cancellation guard. Header/footer/Esc/backdrop/navigation/window hide/modal replacement/Reset/Apply đóng phiên, dừng Timeline, xóa refs và cancel Future. Latch tests xác nhận interruption trước khi giải phóng worker; worker cố ý bỏ qua interrupt vẫn không ghi late-ready/late-error vào phiên mới. Executor daemon của controller có thể tồn tại nhàn rỗi để dùng lại; không tuyên bố hủy được mọi thread ngay lập tức.
- UI tạo table rows một lần, virtualized Ready/Q0/Q1/Q2 lists; explanations/queue chỉ đổi ở milestone. Cached Gantt blocks không tạo lại mỗi tick, future blocks ẩn, tooltip hiển thị endpoint đã thực thi. Clear tháo bindings và xóa cả nested track/axis models.
- Diff production toàn roadmap gồm shared engine, CpuController/MainController, ThemeManager, cpu.fxml/cpu.css và các lớp/FXML/CSS simulation mới. Phase03 hash baseline xác nhận các source cũ khác giữ nguyên. Phase04 hash baseline chỉ có controller simulation đổi badge sang tiếng Việt; test mới phase03 sửa đúng assertion caption. Owner tự mở rộng runner riêng; agent không sửa owner runners.
- Graph/account/backend/README/pom/dependencies/Compare/input scheduling policy giữ nguyên. Các ảnh lịch sử bị regression runners tạo lại đã khôi phục đúng baseline; retained target files là đầu ra build hiện tại, không coi là source implementation.

## 3. Xác minh thực thi

Build độc lập cuối: `.\mvn.cmd clean compile test test-compile` — **BUILD SUCCESS**,23:06:03 ngày2026-10-06;67 production classes,41 test classes. Surefire: **0 tests**, không dùng kết quả này làm bằng chứng logic.

Chạy assertion runner:

```powershell
.\mvn.cmd -q exec:java '-Dexec.mainClass=com.algorithmstudio.<Runner>' '-Dexec.classpathScope=test'
```

[QA04 report](ANIM_CPU_04_REPORT.md) và [matrix11](../../technical-handoff/11_TEST_AND_VALIDATION_MATRIX.md) liệt kê **18.040 assertions duy nhất/22 runners**, cộng toàn bộ5 batches của Input01. Không cộng lần chạy lại. New QA04:fixture111/lifecycle151/stress130/UI144=536. Owner mới:UI426/lifecycle170/stress118=714. Trace1205+owner9345; replay572+owner3604; ordinary engine300/SRTF-MLFQ699/input39/comparison320+owner21; simulation UI169/lifecycle111; input UI162/fix213/Graph14/hardening16 đều PASS.

Owner trực tiếp chạy và kiểm tra output:TraceOwner9345,ReplayOwner3604,ComparisonOwner21,QA04Fixture111,UiOwner426,LifecycleOwner170,StressOwner118 — **13.795 assertions độc lập**, không chỉ tin exit0/report agent. Pure source tests không thay expected cũ để né regression. Bộ hồi quy normal CPU lifecycle38,ADV UI2713/owner231,Compare UI275/lifecycle106 đã PASS ở phase03 khi shared integration thay đổi; phase04 chỉ sửa localized playback badge nên không chạy lại các suite đó vô cớ. Xem [report03](ANIM_CPU_03_REPORT.md).

Sau clean build chỉ docs thay đổi; không cần lặp toàn bộ functional matrix. `git diff --check` và kiểm tra source/doc bindings/link/status là bước cuối.

## 4. Fixtures và ảnh được xem trực tiếp

- SRTF:P1(0,8),P2(1,4),P3(2,2),P4(3,1). t=3 P3 còn1=P4 burst1 nên giữ P3. CT=15/8/4/5;WT=7/3/0/1;RT=0/0/0/1. Reason `SRTF_EQUAL_RETAIN` không mặc định đồng nghĩa event type RETAIN.
- RR:P1(0,4),P2/P3/P4(2,1),q2. Ở t=2 arrivals vào trước requeue P1; dispatch P2, ready=P3/P4/P1. Merged same-process Gantt vẫn giữ quantum events.
- MLFQ:P1/P2(0,10),P3(5,1),P4(30,1),quanta4/8/16,boost5. t=5 arrival P3 → boost → dispatch P2; readyQ0=P3/P1, Q1/Q2 rỗng, running quantum4. PrefixP1[0,4],P2[4,9],P3[9,10]; trace vẫn có boost5 dù P2 liên tục. Kết thúc CT21/19/10/31,WT11/9/4/0,TAT21/19/5/1,RT0/4/4/0; averagesWT6/TAT11.5/RT2,makespan31. IDLE21–30 rồiP4 30–31.
- MLFQ high-Q preemption giữ quantum, Q2 rotate tail, completion/boost collision và bidirectional restore đã qua fixture/owner invariants. Long idle1 tỷ không sinh1 tỷ tick.

Ảnh actual Scene đã xem:owner light940/dark960/light1920/dark1440;QA04 boost và finished-bottom;QA04 dark940-bottom/light1920-top; owner boost-queues/boost-explanation/final-gantt-end. Các ảnh dưới dùng sau khi cuộn để chứng minh nội dung thật, không suy từ filename:

| Ảnh trong `../screenshots/animation-cpu/` | Bằng chứng |
| --- | --- |
| [qa04-mlfq-middle-paused.png](../screenshots/animation-cpu/qa04-mlfq-middle-paused.png) | Play rồi Pause có playhead phân số |
| [owner-mlfq-boost-queues.png](../screenshots/animation-cpu/owner-mlfq-boost-queues.png) | Tất cả Q0/Q1/Q2 và bốn trạng thái tiến trình tại boost |
| [owner-mlfq-boost-explanation.png](../screenshots/animation-cpu/owner-mlfq-boost-explanation.png) | Arrival→boost→dispatch và lý do tiếng Việt |
| [owner-mlfq-finished-table.png](../screenshots/animation-cpu/owner-mlfq-finished-table.png) | Bốn rows completed vớiCT; rightmost metrics dùng horizontal scroll |
| [owner-mlfq-finished-totals.png](../screenshots/animation-cpu/owner-mlfq-finished-totals.png) | WT6/TAT11.5/RT2/makespan31/throughput0.13 |
| [owner-mlfq-finished-gantt-end.png](../screenshots/animation-cpu/owner-mlfq-finished-gantt-end.png) | Horizontal scroll tớiIDLE21–30/P4 30–31 và con trỏ cuối |

12 owner initial viewport captures +24 QA04 FINISHED top/bottom captures cover1366×768,1440×900,1920×1080,1100×720,960×600,940×640, cả sáng/tối. Measured body widths959/1014/1128/888/832/813 chứng minh resize qua ngưỡng900 thực tế. Scene snapshot tính window decorations và chờ layout ổn định. QA04 `-mid` là vị trí top tạiFINISHED, không phải giữa playback. Historical phase03 narrow940 file từng vẫn1366×768; ảnh mới exact Scene là bằng chứng hiện tại.

## 5. Budget, hiệu năng và giới hạn

Trace budgets:10.000 frames/100.000 event+delta operations/200.000 checkpoint cells/4.000.000 UTF-16 explanation characters. Tên60.000 ký tự +RRq1 có thể tạo11.533.247 explanation chars với413ops, nên thêm character cap là cần thiết. Real UI worker fixture4 tên35k,RRq1,burst50/input~140KB:normal Run succeeds200segments/makespan200,trace từ chối budget, không partialReady, giữ main response/payload và mở lại được phiên hợp lệ.

1.000 simultaneous arrivals mỗi thuật toán:1.002frames/makespan1.000; serialized trace1.411.004–1.583.247 bytes; trên máy kiểm tra generation~0.58–0.84s và6 seek~1.27–5.42ms theo QA04 lượt2. Không gọi serialized bytes là heap. UI giữ1.000table items/999ready items, nhưng chỉ6table cells/5list cells trong viewport kiểm tra.

2.000segments:2.001 cached track nodes, widthcap24.000px; initial render/layout1.87–2.01s và measured update/layout149.51–161.62ms. Có thể giật ở giới hạn này; stable nodes không chứng minh O(1), leak-free hay smooth60fps. Những số đo phụ thuộc máy/lượt chạy. Timers/model disposal đã kiểm tra; chưa heap-profile listener/thread leaks và không hứa worker uncooperative bị kết thúc ngay. Native CSV Save dialog chưa được tự động thao tác; source CSV/retained main response contract giữ nguyên.

## 6. Audit và đóng roadmap

| Task | Executor/conversation | Model | Refactor rounds | Kết quả |
| --- | --- | --- | ---: | --- |
|01 | Antigravity `c80eed60-bdd6-481e-b132-5c96ef663f9e` | Gemini3.8FlashHigh |4, findings khác nhau | OWNER_REVIEW_PASS |
|02 | Antigravity `757c223f-ec51-4148-a576-59ab78b093ab` | Gemini3.8FlashHigh |1 | OWNER_REVIEW_PASS |
|03 | Antigravity `e1f8c9e3-7221-4f3d-a50b-c8011dd74b36` | Gemini3.8FlashHigh |2 | OWNER_REVIEW_PASS |
|04 | Antigravity `a63be60c-94a3-46db-812e-75422e1151f1` | Gemini3.8FlashHigh |2:caption;QA evidence gaps | OWNER_REVIEW_PASS |
|05 | Codex owner trực tiếp | Model phiên Codex hiện tại |0 delegation | OWNER_REVIEW_PASS |

Mọi invocation Antigravity đều chọn rõ **Gemini 3.8 Flash (High)**,CLI ID`gemini-3.8-flash-high`; inventory được xác minh. Chỉ một task Antigravity tại một thời điểm. Print timeout/server restart tiếp tục cùng conversation; không tính thành đổi model hay hoàn tất task. Không có hai failed review rounds cho cùng core issue; không có blocker cần quyết định sản phẩm.

Handoff03/07/09/11 cập nhật theo API thực;runbook10 sửa tuyên bố sai vềmvn test,roadmap index14 bổ sung hồ sơ mới. Owner chuẩn hóa report04:loại bỏ normalRun<5ms chưa đo, leak-free/O(1) không chứng minh và mô tả ảnh ngoài viewport; giữ history phase03 và ghi caption correction ở04. Source/layout/module ngoài phạm vi không mở rộng.

Owner đóng toàn bộ checklist/manifest trong [TODO_AnimationCPU](../../TODO_AnimationCPU.md). Không còn downstream blocked trong roadmap này. Nếu phát hiện defect sau nghiệm thu, tạo ANIM-CPU-FIX1 có finding/bằng chứng/scope riêng thay vì viết lại lịch sử.
