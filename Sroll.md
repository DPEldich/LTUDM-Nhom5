# Tự cuộn theo tiến trình CPU — Kế hoạch thực hiện

## 1. Task và mục tiêu

- Task ID: `CPU-SCROLL-01`.
- Workspace: `D:\AlgoVisual`.
- Trạng thái: **complete — owner review PASS**, nghiệm thu ngày 17/10/2026.
- Tên file giữ đúng yêu cầu: `Sroll.md`.
- Đầu vào cho skill `antigravity-task-runner` khi anh yêu cầu thực hiện; việc tạo tài liệu không khởi chạy task.

Trong cửa sổ **Mô phỏng từng bước** của Lập lịch CPU, giản đồ Gantt tự cuộn ngang để con trỏ thời gian và phần tiến trình hiện tại nằm trong vùng nhìn thấy. Người dùng không phải kéo ngang khi playback chạy qua nhiều màn hình, nhưng vẫn chủ động cuộn xem lịch sử được.

Giữ nguyên bố cục mô phỏng, chiều rộng và giới hạn render Gantt, tốc độ, kết quả thuật toán, dữ liệu bảng/hàng đợi và request server. Phase chỉ thêm hành vi điều khiển viewport và một hành động quay lại vị trí hiện tại.

## 2. Baseline đã khảo sát

- Module hoạt động: `client`; root `src/` là mã cũ, không thuộc phạm vi.
- `component/CpuReplayGanttPane.java` sở hữu ScrollPane ngang riêng, chartContent, ReplayTrack, timelineAxis và playhead. Có `getScrollPane()`, `getTrack()`, `getLastUnitScale()`, `getCurrentSimulatedTime()`; tận dụng seam hiện có, không thêm API test dư thừa.
- ScrollPane đang `fitToWidth=false`, Hbar AS_NEEDED, Vbar NEVER, pannable=true. Không nhầm nó với `readyScrollPane` cuộn dọc toàn modal hoặc bảng trạng thái tiến trình.
- `setTrace()` khởi tạo dữ liệu/geometry một lần; `updateView()` và `updateSimulatedTime()` cập nhật prefix, block đang chạy, tooltip và requestLayout. Render width bị chặn ở 24.000px; không tăng hoặc bỏ cap để chữa auto-scroll.
- ReplayTrack.layoutChildren() đặt playhead theo inset trái + simulatedTime × scale; scale tính từ chiều rộng track trừ insets và right padding, chia makespan. Không giả định chỉ `time * một hằng số px` hoặc luôn dùng thời điểm kết thúc segment.
- `CpuSimulationModalController` đã có handlers play/pause, bước trước/sau, reset và updateView; playback dùng Timeline hiện có. `CpuReplaySession`/`CpuReplayView` là nguồn trạng thái/thời gian; không chuyển việc cuộn thành tác vụ engine/server.
- FXML: `view/cpu_simulation_modal.fxml`; CSS: `css/screens/cpu-simulation.css`. Có runner replay/UI/lifecycle/stress CPU simulation trong client/src/test; khảo sát entrypoint/lệnh chạy trước khi dùng vì các runner không nhất thiết là JUnit tests.

Kiểm tra lại status/source/quy tắc repo khi thực thi. Bảo toàn mọi dirty work, đặc biệt thay đổi tab Tài khoản và các fix theme/popup từ task khác; không giả định workspace sạch.

## 3. Contract hành vi

### 3.1. Theo dõi tự động mặc định

- Phiên/trace mới mặc định bật theo dõi; viewport bắt đầu ở đầu Gantt.
- Khi PLAYING và follow bật, theo dõi **playhead tại simulatedTime thực**, kể cả thời gian phân số bên trong segment và đoạn IDLE.
- Chỉ cuộn khi playhead ra khỏi vùng an toàn của viewport. Khởi điểm vùng an toàn: mép trái 10%, mép phải 80%; khi tiến tới mép phải, đặt playhead khoảng 65–70% chiều rộng viewport để còn khoảng trống phía trước. Có thể tinh chỉnh theo số đo/ảnh, phải giữ ngưỡng nhất quán và ghi actual values khi closeout.
- Khi lùi hoặc nhảy thời gian, nếu playhead ở bên trái vùng an toàn thì cuộn về để thấy nó. Không đặt hvalue=1 mỗi tick; không kéo hết về cuối toàn trace khi phần đó còn chưa chạy.
- Con trỏ đã nằm trong vùng nhìn an toàn thì không ghi hvalue thừa. Không ép toàn bộ segment dài phải lọt viewport; ưu tiên playhead và đầu đang phát triển của block.
- Nếu nội dung vừa viewport thì hvalue về đầu hợp lệ, không cuộn giả. Bảo đảm phần đầu t=0 và mốc hoàn tất không bị che; clamp ở biên và tính cả ruler/right padding.
- Chuyển tốc độ dùng timeline hiện có; auto-scroll không thay đổi simulatedTime, playback state hoặc số mốc sự kiện.

### 3.2. Quyền cuộn thủ công và quay lại

- Người dùng kéo scrollbar ngang, pan hoặc dùng cử chỉ/wheel ngang có thay đổi offset thực thì **tạm ngừng follow**, kể cả khi PLAYING. Playback tiếp tục bình thường.
- Chỉ thao tác trên Gantt ngang mới ngắt follow. Cuộn dọc modal, bảng, hàng đợi hoặc chỉ click/focus biểu đồ không ngắt.
- Phân biệt thay đổi hvalue do code/geometry với thao tác người dùng. Không dùng listener hvalue đơn thuần coi mọi thay đổi là manual, vì auto-scroll và resize cũng thay hvalue.
- Khi manual mode, hiện nút nhỏ **“Về vị trí đang chạy”** cạnh phần tiêu đề Gantt. Không thêm control vào mọi hàng dữ liệu hoặc chiếm diện tích footer playback.
- Nút có accessible text/tooltip rõ; nhấn sẽ bật follow và đưa playhead hiện tại vào vùng nhìn, kể cả khi PAUSED hoặc FINISHED; không tự phát mô phỏng.
- Nút ẩn và managed=false khi đang follow, loading/error hoặc chưa có trace. Không thêm chữ trạng thái lặp lại khi không cần.
- Nhấn Play/Tiếp tục sau khi người dùng tự cuộn **không tự bật follow lại**; chỉ nút quay lại, reset hoặc trace mới bật lại. Khi pause, không có thao tác tự kéo màn hình về vị trí chạy.

### 3.3. Bước trước/sau, reset và kết thúc

| Hành động | Viewport | Trạng thái follow |
| --- | --- | --- |
| Play/Tiếp tục, follow bật | Theo playhead khi vượt vùng an toàn | Giữ bật |
| Play/Tiếp tục, manual mode | Giữ vị trí người dùng chọn | Giữ tắt |
| Pause | Giữ offset hiện tại | Không đổi |
| Bước tiếp / Bước trước | Đưa mốc mới vào vùng nhìn nếu đang ngoài vùng an toàn, cả tiến/lùi | Không đổi follow; ở manual chỉ reveal một lần cho thao tác bước chủ động |
| Làm lại | Về đầu, t=0 theo session hiện có | Bật lại |
| Hoàn tất, follow bật | Thấy playhead cuối và phần Gantt cuối | Giữ bật, không phát sinh vòng tick/cuộn mới |
| Hoàn tất, manual mode | Không giành viewport từ người dùng | Giữ tắt, nút quay lại còn dùng được |
| “Về vị trí đang chạy” | Reveal vị trí hiện tại ngay khi geometry hợp lệ | Bật lại, không đổi playback state |
| Trace/phiên mới hoặc mở lại | Bắt đầu ở đầu | Bật lại, không dùng offset phiên cũ |

Giữ canStepNext/canStepPrevious/canReset và hành vi pause khi bước/reset của session/controller; không mở khóa control đang disabled để thực hiện cuộn.

### 3.4. Resize và geometry

- Khi follow bật, viewport resize/sidebar đổi/modal thay kích thước: tính lại geometry sau layout và giữ playhead trong vùng nhìn.
- Khi follow tắt: không chủ động nhảy tới playhead; chỉ chấp nhận clamp tự nhiên khi nội dung/viewport đổi kích thước.
- Geometry chưa sẵn sàng hoặc viewport width=0 thì bỏ qua/defer một lần hợp lệ; không tính NaN/Infinity, chia 0 hoặc đặt hvalue ngoài hmin/hmax.
- Nếu defer bằng Platform.runLater, coalesce yêu cầu và kiểm tra trace/generation/disposed trước khi áp dụng; không enqueue một callback vô hạn cho mỗi tick 50ms. Trace cũ không được cuộn phiên mới.

## 4. Yêu cầu kỹ thuật

- Chủ yếu triển khai trong CpuReplayGanttPane vì component sở hữu geometry và ScrollPane; controller chỉ truyền intent của các thao tác explicit nếu cần. Không đưa state viewport vào CpuReplaySession/DTO/engine.
- Lấy tọa độ playhead và viewport trong cùng hệ tọa độ sau CSS/layout, hoặc dùng đúng công thức geometry của track. Có thể dùng helper thuần nhỏ để tính offset nếu giúp kiểm thử, không tạo framework scrolling chung.
- Với content rộng C, viewport V, overflow=max(0,C−V), đổi hvalue trong [hmin,hmax] thành offset pixel theo cùng extent ScrollPane thực. Tính target offset theo vùng an toàn, clamp về [0,overflow], rồi đổi ngược; không hardcode hmax=1 trong thuật toán.
- Dùng actual scrollable extent, insets/content layout bounds và tọa độ track trong chartContent. Không nhầm bounds đã trừ scroll offset hoặc dùng screenX làm contentX.
- Giữ track và ruler cùng nằm trong một ScrollPane để đồng bộ. Không đổi hvalue của readyScrollPane hoặc scroll position của TableView/ListView.
- Ưu tiên thay đổi offset nhỏ, ổn định, chỉ khi cần. Không thêm một Timeline/AnimationTimer hoặc scroll animation mới cạnh timeline playback; không dựng lại segment nodes mỗi tick, không gọi layout toàn modal mỗi tick.
- Cờ programmatic scroll phải được reset an toàn; input manual trong khi đang chạy không bị callback follow cũ ghi đè. Handler scrollbar chỉ xử lý thanh ngang, không phụ thuộc vào việc scrollbar skin xuất hiện ngay ở constructor.
- Listener/event filter/property binding cần cleanup theo clear/setTrace/shutdown hiện có; không nhân đôi sau nhiều lần mở/đóng. Không làm mất keyboard focus khi auto-scroll.

## 5. Phạm vi

### Read Scope

- Sroll.md, skill hiện hành, AGENTS.md/quy tắc repo nếu có.
- `client/src/main/java/com/algorithmstudio/component/CpuReplayGanttPane.java`.
- `client/src/main/java/com/algorithmstudio/controller/CpuSimulationModalController.java`.
- `client/src/main/java/com/algorithmstudio/service/cpu/replay/`: CpuReplayView, CpuReplaySession và state liên quan; trace/response/segment models chỉ đọc.
- `client/src/main/resources/com/algorithmstudio/view/cpu_simulation_modal.fxml` và `css/screens/cpu-simulation.css`.
- Runner/test CpuSimulationReplay/UI/Lifecycle/Stress/QA04; shell MainController/ThemeManager chỉ đọc để hiểu viewport/lifecycle.

### Write Scope

- CpuReplayGanttPane: follow/manual state, reveal playhead, offset calculation, input/layout listeners và cleanup trực tiếp liên quan.
- CpuSimulationModalController: wiring nút quay lại, explicit step/reset intent và lifecycle cleanup tối thiểu; giữ playback/session/remote flow.
- cpu_simulation_modal.fxml và cpu-simulation.css: chỉ nút quay lại và bố trí cần thiết ở header Gantt. Tái sử dụng style hiện có, không redesign modal.
- Helper thuần nhỏ bên component nếu thật sự cần cho phép tính; test trực tiếp liên quan trong client/src/test.
- Artifact `target/cpu-scroll-01/` hoặc client/target. Sroll.md chỉ Codex cập nhật manifest/owner closeout.

### Ngoài phạm vi

- Engine/algorithms/backend/protocol/DTO/request semantics, CpuReplaySession state machine, timeline tick/speed/milestone semantics.
- Gantt chính ngoài modal, tab Đồ thị, CPU comparison/graph simulation, sidebar/account/dialog/theme fixes khác.
- Global CSS/ThemeManager/IconHelper/build/dependency hoặc root src/.
- Không đổi MAX_RENDER_WIDTH, giảm số segment/nội dung, giảm font hoặc scale toàn trace cho vừa màn hình để tránh scroll.
- Không commit/push/reset/checkout, hoàn nguyên dirty work hoặc sửa nghiệm thu task cũ. Không điều khiển/restart client của anh, logout hoặc mutation dữ liệu thật.

## 6. Workflow Antigravity Task Runner

1. **Codex preflight:** đọc skill/quy tắc, ghi HEAD/status và snapshot source/test trong write scope cùng dirty work tại target/cpu-scroll-01/baseline. Có HEAD thì không tạo commit baseline tự động.
2. Xác minh `agy models` lúc thực thi; mặc định Gemini 3.8 Flash (High), ID dự kiến `gemini-3.8-flash-high`. Truyền model mỗi lần gọi, không fallback nếu không sẵn sàng.
3. Tạo một conversation mới cho CPU-SCROLL-01; không resume task Account/Dialog. Thực hiện tuần tự, không subagent/background implementer/manage_task/timer loop.
4. Khảo sát geometry + intent/lifecycle, triển khai tối thiểu. Ghi rõ quyết định nhận diện manual input, vùng an toàn, phép đổi offset và cleanup.
5. Chạy focused tests/runner liên quan và visual fixture với trace giả lập; package. Chỉ chạy full client một lần nếu mức thay đổi controller/lifecycle cần kiểm tra rộng, không lặp broad tests vô cớ.
6. Codex review diff, phép tính, listeners/callback stale, tests và ảnh thật. Finding gửi `[REFACTOR_PROMPT]` cùng conversation/model; hai vòng thất bại cùng lỗi cốt lõi thì dừng blocked theo skill, không đổi model hoặc tự mở vòng vô hạn.
7. Codex tự closeout khi đạt: actual files, lệnh/count, state/request/geometry evidence, ảnh, finding đã sửa/còn lại và giới hạn. Không xin xác nhận thường lệ cho phần đã được giao.

Print timeout không đồng nghĩa hết quota: kiểm tra process/diff/log trước resume để tránh trùng executor. Hết quota thật thì ghi checkpoint task/workspace/conversation/model/checks/finding/bước tiếp theo/provider/reset đáng tin cậy rồi dừng; chỉ tiếp tục khi anh yêu cầu. Không tự tạo lịch/monitor hoặc đổi tài khoản/model.

## 7. Kiểm tra

### Ma trận chức năng

| Ca kiểm tra | Bằng chứng bắt buộc |
| --- | --- |
| Trace ngắn vừa viewport | Không scroll giả, không ghi offset lặp mỗi tick |
| Trace dài qua ≥3 viewport | Playhead theo thời gian phân số luôn nằm vùng nhìn khi follow bật; offset tăng đúng lúc |
| T=0, makespan cuối, segment rất dài | Clamp đúng, thấy con trỏ/đầu đang chạy và cuối trace, không NaN |
| IDLE và nhiều segment RR/MLFQ | Follow theo thời gian thực, không theo index hoặc tên process đơn thuần |
| Playback 0.5×/1×/2× và tốc độ hiện có khác | State/thời gian/kết quả như baseline, không thêm engine request |
| Prev/Next nhảy ra khỏi viewport hai phía | Reveal đúng mốc; theo policy manual/follow ở mục 3.3 |
| Pause → manual scroll → Resume | Offset người dùng không bị giành lại; nút quay lại hiện đúng |
| Kéo thumb/track, pan, wheel ngang | Chỉ input có thay đổi ngang thực ngắt follow; auto/resize không tự ngắt |
| Cuộn dọc modal/bảng/queues | Không ngắt follow và không bị auto-scroll thay offset dọc |
| Nút quay lại khi playing/paused/finished | Bật follow và reveal, không tự đổi playback state |
| Reset, trace mới, close/reopen | Hvalue đầu, follow bật, không callback/listener/offset cũ |
| Viewport chưa layout/resize liên tiếp | Không chia 0, callback trùng hoặc cuộn trace cũ |
| Trace lớn gần cap24.000px/fixture nhiều node | Giữ node caching/cap, không thêm unbounded queue/animation |

Các test phép tính phải có overflow=0, content/viewport đổi, hmin/hmax khác mặc định, biên trái/phải và dữ liệu không hợp lệ; không chỉ kiểm tra lại cùng biểu thức implementation.

### Lệnh dự kiến

```powershell
.\mvn.cmd -pl client "-Dtest=<tên JUnit scroll mới đã xác minh>" test
.\mvn.cmd -pl client -am -DskipTests package
```

Không chạy nguyên placeholder. Xác minh entrypoint/classpath/cách chạy các runner CpuSimulationReplayOwnerRunner, CpuSimulationUiOwnerRunner và CpuSimulationLifecycleOwnerRunner hiện có, chọn những runner liên quan. Đừng dùng `-Dtest` với runner chỉ có main rồi báo đã test. Không thêm dependency để đo UI.

### Visual QA và chống bằng chứng sai

- Dùng component/FXML/controller thật với controlled replay fixture; không gọi server thật hoặc thay production bằng mock.
- Mở actual modal trong Scene còn hoạt động. Không detach main root khiến MainController dispose controller. Bấm controls thật hoặc dùng timeline/session seam có sẵn; ghi rõ nếu kiểm tra component riêng thay vì full modal.
- Ảnh tại 1366×900 và 1000×680, Light/Dark: đầu trace, đang chạy sau ít nhất hai viewport, đoạn IDLE, bước lùi xa, manual mode/nút quay lại, quay lại follow và kết thúc. Có ảnh compact cuộn dọc đến Gantt nếu cần.
- Kích thước là **client viewport**, không cộng viền/titlebar Stage. Assert dimensions PNG thực và trạng thái sidebar/modal/follow/session trước chụp, không chỉ đặt tên file.
- Đo playhead bounds chuyển sang tọa độ viewport; assert nó nằm trong viewport với margin hợp lệ, không chỉ assert hvalue>0. Ghi content width, viewport width, scale, simulatedTime, targetX, hvalue và follow mode.
- Đo vvalue modal/bảng trước/sau; assert không đổi do follow. Đo node count/callback/listener trong chu kỳ open/reset/close đại diện để bắt leak.
- Nút “Về vị trí đang chạy” hiển thị đúng state, đủ chữ/tooltip/accessibility và thao tác bàn phím, không cắt/chồng phần tiêu đề khi compact.
- Phân biệt synthetic scroll events với thao tác native thật; nếu chỉ kiểm tra event/skin trực tiếp thì ghi rõ giới hạn về wheel/trackpad trên thiết bị thực. Không tuyên bố mọi loại chuột/DPI đã được kiểm tra.
- Artifact tại target/cpu-scroll-01: ảnh, measurements, test reports, state/request log và owner review. Không commit artifact tạm.

## 8. Tiêu chí nghiệm thu

- [x] Follow bật mặc định ở trace mới, tự cuộn khi playhead vượt vùng an toàn; đoạn IDLE/thời gian phân số được theo dõi đúng.
- [x] Playhead luôn nhìn thấy khi follow bật, không cần kéo ngang qua ≥3 viewport; không ép segment/scale để né scroll.
- [x] Cuộn hai chiều/biên đúng, không NaN/Infinity hoặc hvalue ngoài khoảng; trace ngắn không scroll giả.
- [x] Prev/Next/reset/pause/resume/finished theo đúng bảng hành vi, không thay state machine/tốc độ/kết quả.
- [x] Manual horizontal input tạm tắt follow; auto-scroll/resize/vertical input không bị nhận nhầm.
- [x] Nút quay lại chỉ hiện khi cần, bật follow/reveal đúng và không tự phát mô phỏng.
- [x] Không đổi vị trí cuộn dọc modal/queues/table, không giành focus hoặc giật viewport khi không cần.
- [x] Resize và mở/đóng/reset liên tục không leak/listener trùng/callback trace cũ; không thêm animation/tick loop.
- [x] Palette/layout/font mô phỏng hiện tại được giữ; nút mới đủ chữ ở desktop/compact, Light/Dark.
- [x] Focused tests/runner liên quan và package pass; visual/bounds thật được Codex review, giới hạn được ghi rõ.
- [x] Scope/dirty work/Phase cũ bảo toàn; không real-data mutation, commit/push hoặc restart client.

## 9. Prompt giao việc

```text
Thực hiện CPU-SCROLL-01 tại D:/AlgoVisual theo toàn bộ Sroll.md.
Anh đã yêu cầu dùng Antigravity Task Runner; đọc skill và quy tắc áp dụng.
Tự cuộn Gantt trong modal CPU từng bước theo playhead/simulatedTime, không Gantt chính hoặc scroll dọc.
Giữ layout, cap24000, node caching, thuật toán/session/timeline/speed/server behavior.
Theo dõi mặc định, vùng an toàn có margin; không setHvalue1 hoặc scroll mọi tick khi chưa cần.
Manual horizontal input tạm tắt follow; phân biệt programmatic/resize, không chặn manual.
Nút Ve vi tri dang chay bật lại/reveal mà không play; nhãn thực tiếng Việt đầy đủ.
Prev/Next reveal mốc một lần kể cả manual, không đổi follow; Reset/newtrace về đầu bậtfollow.
Pause/Resume không giành viewport manual; finished giữ policy tương ứng.
Tính đúng content/viewport/track/insets/hmin/hmax; khôngNaN/overflow/callbackstale.
Cleanup/coalesce minimal; không thêm animation/timer/remote request hoặc rebuildnodes mỗi tick.
Write scope component/controller modal CPU/FXML/CSS scope và tests trực tiếp; không sửa tab/theme/engine khác.
Bảo toàn dirty work, không commit/reset/push hoặc dữ liệu thật/restart client của anh.
Một task conversation mới, tuần tự, không subagents/backgroundimplementer/manage_task/timerloop.
Test trace ngắn/dài/IDLE/cap, manual/rejoin, prevnextresetresize/cancelreopen.
Đo playhead trong viewport, actual PNGdimensions, vvalue không đổi, glyph nút; không chỉassert hvalue>0.
Chạy focused/runner đã xác minh và package; fullclient chỉ khi cần, không lặp vô cớ.
Báo exact files/commands/counts/geometry/state/request/ảnh/finding/limits rồi dừng để Codex review.
Executor không sửa Sroll.md để tự closeout; Codex cập nhật sau nghiệm thu.
```

## 10. Manifest và owner closeout

| Task | Trạng thái | Executor dự kiến | Conversation | Model | Refactor loops | Owner review |
| --- | --- | --- | --- | --- | --- | --- |
| CPU-SCROLL-01 | complete | Antigravity; Codex review | 7010687f-45f4-4bb4-9307-6328eeced723 | gemini-3.8-flash-high | 2 | PASS: 30 JUnit tests; replay 3604 checks; owner 387 checks; package thành công |

Codex bổ sung baseline/dirty work, actual files, policy thực tế, checks/pass counts, ảnh/số đo, findings đã sửa/còn lại và giới hạn; kết luận pass / needs refactor / blocked / needs deeper review. Chỉ complete sau owner review đủ bằng chứng. Nếu phát hiện lỗi sau closeout, tạo follow-up mới, giữ lịch sử nghiệm thu cũ.

### Owner closeout — 17/10/2026

**Kết luận: PASS.** Baseline HEAD `10a45345621b9a34d3b37c9704589e1cf4a4b0ae`; ban đầu chỉ có `Sroll.md` untracked. Snapshot tại `target/cpu-scroll-01/baseline/client-src`. Không commit/push, restart client của anh hoặc thay đổi dữ liệu thật. Những phase trước giữ nguyên; ảnh cũ do runner baseline sinh lại đã được khôi phục, không nằm trong diff cuối.

Actual files: `CpuReplayGanttPane.java`, `CpuSimulationModalController.java`, `cpu_simulation_modal.fxml`, `cpu-simulation.css`; thêm `CpuGanttScrollHelper.java`, `CpuGanttScrollHelperTest.java`, `CpuReplayGanttScrollIntegrationTest.java`. Codex cập nhật riêng tài liệu này. Không sửa engine, replay session, protocol, main Gantt, theme hoặc build configuration.

Policy thực tế: vùng an toàn 10%–80%; vượt phải đưa playhead về 68%, lùi trái đưa về 15%, clamp đầu/cuối. Cuộn tay chỉ tắt follow khi hvalue đổi thực trong gesture. EventDispatcher gốc được delegate, transient wheel/key flags được xóa trong finally kể cả event bị consume. Nút quay lại bật follow/reveal, không play; bước trước/sau reveal một lần nhưng giữ manual; reset/new trace về đầu và bật follow. Geometry chưa hợp lệ chỉ coalesce một lần, chờ layout tiếp theo; callback có generation guard. Handler thanh cuộn được tháo/gắn lại khi đổi skin. Cap 24.000px, node caching và timeline phát hiện có giữ nguyên.

| Kiểm tra | Kết quả/bằng chứng |
| --- | --- |
| `.\mvn.cmd -pl client "-Dtest=CpuGanttScrollHelperTest,CpuReplayGanttScrollIntegrationTest" test` | 30 tests, 0 failures/errors: helper 12 + integration 18; kiểm tra report Surefire thật |
| `com.algorithmstudio.CpuSimulationReplayOwnerRunner` qua Java main/classpath thật | 3604 checks PASS; transcript có actual exit 0, không coi runner là JUnit |
| OwnerModalScrollAudit, actual MainFXML + ThemeManager + modal/controller thật | 132 checks PASS; 4 cấu hình Light/Dark × 1366×900/1000×680; controls/step/reset/close, manual/rejoin và glyph containment |
| OwnerFollowEdgeAudit | 234 checks PASS, Java exit 0; fake clock RR/MLFQ ở 0.5×/1×/2×, fractional time, IDLE, detached geometry, resize, node identity, cap lớn, skin lifecycle |
| OwnerControlAudit | 15 checks PASS; timeline thật tiếp tục phát trong manual không giành viewport; pause, Tab/Space trên return action, reset/prev/next/close |
| OwnerInputAudit + OwnerPanAudit | 4 + 2 checks PASS; wheel gửi vào viewport thật làm đổi hvalue, root wheel không đổi, consumed event dọn flags, external hvalue không nhận nhầm; pan thực qua skin với synthetic mouse events |
| `.\mvn.cmd -pl client -am -DskipTests package` | BUILD SUCCESS, 5 reactor modules; jar client cập nhật 16:49 ngày 17/10/2026 |
| `git diff --check`, scope/status review | PASS; chỉ 7 code/resource/test files ở scope và tài liệu này |

Owner harness và log cuối tại `target/cpu-scroll-01/`: `OwnerModalScrollAudit.java`, `OwnerFollowEdgeAudit.java`, `OwnerControlAudit.java`, `OwnerInputAudit.java`, `OwnerPanAudit.java`; tương ứng `owner-modal-final.log`, `owner-edge-final.log`, `owner-control-final.log`, `owner-input-final.log`, `owner-pan-final.log`. Classpath dùng `client/target/classes`, `client/target/test-classes`, `protocol/target/classes`, `algorithm-core/target/classes` và dependencies trong `client/target/test-classpath.txt`; harness biên dịch UTF-8 rồi gọi Java main riêng. Log executor: `executor-final.md`; owner closeout này là kết luận nghiệm thu.

**Visual và số đo:** 28 PNG tại `target/cpu-scroll-01/owner/`, kiểm tra đủ actual PNG dimensions (28 đúng, 0 sai). Mỗi cấu hình có start/far/idle/manual/rejoin/back/end. Codex đã xem ảnh đại diện đủ hai theme và hai kích thước, đo layout bounds của nét playhead qua viewport.sceneToLocal, không lấy kích thước ảnh định sẵn hoặc chỉ dựa vào hvalue. Content 12.456px; desktop viewport 905px: t=80 playhead x≈615–617px, t=160 x≈616–618px, kết thúc x≈868–870px. Compact viewport 814px: t=80 x≈553–555px, kết thúc x≈777–779px. Vvalue outer modal giữ 0; 6 track nodes ổn định trong fixture FCFS. Mẫu ảnh: `owner/light-1366x900-far.png`, `owner/light-1000x680-manual.png`, `owner/dark-1366x900-rejoin.png`, `owner/dark-1000x680-manual.png`. Bộ ảnh phụ cũ trong `screenshots/` thiếu stylesheet/theme đã bị loại khỏi bằng chứng; runner gây bằng chứng sai không được giữ trong source.

**Findings đã sửa qua 2 vòng:** nhấn thanh cuộn chưa di chuyển làm tắt follow; deferred runLater tự lặp khi chưa layout; handler bám skin cũ; wheel intent bị coi là movement; flags không được xóa khi event bị consume; test wheel sai target. Bản cuối có ca hồi quy đúng viewport và owner probe độc lập xác nhận. Không còn finding chặn nghiệm thu.

**Giới hạn kiểm chứng:** input dùng JavaFX synthetic events/skin và controls thật, chưa đo native wheel/trackpad trên mọi thiết bị hoặc DPI; không chạy heap profiler hay khẳng định mọi chu kỳ đều không leak. Không chạy lại toàn bộ client JUnit; dùng focused suites, runner replay và owner modal/lifecycle tương ứng. Warning JavaFX chạy trên unnamed module trong harness còn hiện, không phải CSS lookup warning. Unit helper kiểm tra hmin/hmax bất kỳ; runtime app giữ hmin=0/hmax=1 và owner thử thêm hmax=12. Thử native hmin khác 0 gặp quirk của JavaFX 17 ScrollPaneSkin.updatePosX (bytecode cục bộ dùng posX/(max−min), không trừ min); không sửa platform hoặc suy rộng kết quả runtime cho range đó. Không có setting range như vậy trong ứng dụng hiện tại.


