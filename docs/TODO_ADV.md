# TODO_ADV — CPU Scheduling: 6 thuật toán và so sánh

Ngày lập: 2026-10-06. Chủ sở hữu: Anh An. Người thực thi/review: Codex.

## 1. Mục tiêu và trạng thái

Đây là roadmap mới, tiếp nối `docs/TODO.md` và INPUT-05-FIX1 đã đóng. Không mở lại hoặc sửa lịch sử các task cũ. Đã triển khai và review PASS cả ADV-01 và ADV-02 ngày 2026-10-06. Bằng chứng: [ADV_01_REVIEW](ui/input/ADV_01_REVIEW.md), [ADV_02_REVIEW](ui/input/ADV_02_REVIEW.md).

Hai task sản phẩm đã thống nhất:

- [x] **ADV-01 — Task 1:** bổ sung SRTF, MLFQ; bảo đảm cả 6 thuật toán tính lịch thực sự; thiết kế bộ chọn 2 hàng × 3 cột với các nút đều nhau và cách đều.
- [x] **ADV-02 — Task 2:** nút `Compare Algorithms` mở popup so sánh đủ 6 thuật toán trên cùng một bộ dữ liệu đã áp dụng, đồng bộ giao diện hiện tại.

Thứ tự bắt buộc: ADV-01A → ADV-01B → ADV-01C → ADV-01D → review đóng ADV-01 → ADV-02A → ADV-02B → ADV-02C → review đóng ADV-02. Mỗi bước phải có bằng chứng kiểm tra trước khi sang bước phụ thuộc.

## 2. Hiện trạng trước triển khai và phạm vi

Stack: Java 17, JavaFX, Maven; lệnh dự án là `.\mvn.cmd`. Không thêm thư viện nếu JDK/JavaFX hiện có đáp ứng được.

Các điểm cần đọc trước khi viết mã:

| Thành phần | File hiện tại | Ý nghĩa |
| --- | --- | --- |
| Màn CPU | `src/main/resources/com/algorithmstudio/view/cpu.fxml` | Bộ chọn FCFS/SJF/Priority/RR, tham số, Gantt, bảng, xuất CSV |
| Điều khiển CPU | `src/main/java/com/algorithmstudio/controller/CpuController.java` | Chọn thuật toán, dữ liệu đã áp dụng, chạy lịch, hiển thị response |
| Dịch vụ | `src/main/java/com/algorithmstudio/service/AlgorithmClient.java`, `DemoAlgorithmAdapter.java` | Điểm gọi `scheduleCpu(CpuRequest)` |
| DTO | `src/main/java/com/algorithmstudio/model/{CpuRequest,CpuResponse,ProcessTask,ProcessMetric,GanttSegment}.java` | Dữ liệu đầu vào và kết quả |
| Nhập liệu | `controller/{CpuInputModalController,InputWorkspaceController,SharedInputModalController}.java`, `service/input/{CpuInputParser,CpuInputValidator}.java` | Draft, chuẩn hóa, validation, Apply/Cancel |
| Modal/theme | `MainController.java`, `util/ThemeManager.java`, CSS hiện tại | Overlay, focus, đóng/mở, theme sáng/tối |
| Gantt | `src/main/java/com/algorithmstudio/component/GanttChartPane.java` | Render các đoạn thực thi và IDLE |
| Handoff | `docs/technical-handoff/03_FXML_CONTROLLER_CONTRACTS.md`, `07_CPU_CONTRACT.md`, `09_UI_THEME_SYSTEM.md` | Contract và kiến trúc UI |

**Phát hiện nền tảng trước ADV-01 (đã được thay bằng engine thật):** `DemoAlgorithmAdapter.scheduleCpu` đang trả lịch RR cố định khi có 6 tiến trình và quantum 3; các trường hợp khác chạy theo thứ tự arrival, không phân biệt đúng các thuật toán. Không dùng kết quả demo này để so sánh hoặc chỉ thêm tên SRTF/MLFQ vào UI.

Trong roadmap này được phép thay phần tính lịch CPU demo bằng engine thật, mở rộng DTO CPU một cách tương thích và cập nhật các kiểm tra cũ vốn kỳ vọng kết quả cố định. Phải ghi rõ thay đổi contract; không giữ số demo bằng cách đặc biệt hóa bộ dữ liệu mẫu.

Ngoài phạm vi: Graph/pathfinding, GraphCanvas, đăng nhập/tài khoản, database, triển khai socket/backend mới, hoạt hình từng bước, mô phỏng I/O, đa CPU, xuất báo cáo so sánh riêng. Không sửa README hoặc mã không liên quan chỉ để dọn dẹp.

## 3. Quy ước mô phỏng và thuật toán

Các quy tắc dưới đây là **mặc định triển khai đề xuất của roadmap**, chưa phải giá trị được người dùng chọn riêng. Codex sử dụng để có hành vi xác định, ghi rõ trong UI/handoff; nếu yêu cầu đồ án đầy đủ có quy tắc khác thì đối chiếu trước khi thay đổi.

### 3.1 Quy tắc chung

- Một CPU, một CPU burst cho mỗi tiến trình, không I/O, chi phí chuyển ngữ cảnh bằng 0; thời gian nguyên, cùng đơn vị mô phỏng.
- Giữ validation hiện có: tối thiểu 4 tiến trình ở tầng sản phẩm, tên duy nhất/không trống, arrival ≥ 0, burst > 0, giới hạn nguồn 2 MB và bảo vệ tràn số. Engine có thể nhận ít tiến trình hơn để kiểm tra thuật toán riêng.
- Không chạy tiến trình trước arrival, không sửa ProcessTask gốc. Tạo trạng thái remaining/firstStart/queue riêng cho mỗi lượt chạy.
- Timeline bắt đầu ở 0; ghi IDLE nếu không có tiến trình sẵn sàng. Mọi đoạn có end > start, liên tục, không chồng lấn. Có thể gộp đoạn liền kề cùng tên mà không ảnh hưởng firstStart/completion.
- Tie-break chung: arrival tăng dần, sau đó vị trí trong danh sách đầu vào; không phụ thuộc HashMap hoặc tên tiến trình.
- SJF và Priority là **không ngắt**. SRTF, RR, MLFQ có ngắt theo quy tắc dưới đây.
- Xử lý thời điểm biên xác định: ghi nhận phần CPU đã chạy; hoàn tất tiến trình nếu remaining = 0; tiếp nhận arrivals tại thời điểm đó; xử lý boost nếu có; xử lý requeue/demotion của tiến trình chưa hoàn tất nếu không bị boost thay thế; chọn tiến trình tiếp theo. Không thêm cùng tiến trình hai lần.

### 3.2 Sáu thuật toán

| ID | Quy tắc |
| --- | --- |
| FCFS | Chạy theo arrival và thứ tự đầu vào, mỗi tiến trình đến hoàn tất. |
| SJF | Khi CPU rảnh, chọn burst nhỏ nhất trong các tiến trình đã đến, tie-break chung; chạy đến hoàn tất. |
| Priority | Khi CPU rảnh, chọn priority tốt nhất theo chế độ lower/higher number; tie-break chung; chạy đến hoàn tất. |
| RR | FIFO ready queue, chạy tối đa quantum > 0; arrivals trong lượt chạy được đưa vào queue trước khi đưa tiến trình hết quantum về cuối queue. |
| SRTF | Chọn remaining nhỏ nhất trong ready set; khi có arrival mới, ngắt chỉ nếu có remaining **nhỏ hơn** tiến trình đang chạy. Nếu bằng nhau giữ tiến trình đang chạy; khi cần chọn mới dùng tie-break chung. Không yêu cầu quantum hoặc priority. |
| MLFQ | Theo đặc tả 3.3; mức ưu tiên do engine quản lý, không lấy từ priority nhập cho thuật toán Priority. |

### 3.3 MLFQ — phiên bản có giới hạn, có thể giải thích

- Ba hàng: Q0 cao nhất, Q1, Q2 thấp nhất. Mặc định quantum `[2, 4, 8]`; người dùng có thể chỉnh từng quantum nguyên dương. RR tại mọi hàng, kể cả Q2.
- Tiến trình mới vào cuối Q0. CPU luôn chọn hàng không rỗng cao nhất; FIFO trong cùng hàng.
- Dùng hết quantum mà chưa xong: xuống cuối hàng thấp hơn; tại Q2 quay về cuối Q2. Một quantum là allotment tại mức đó.
- Arrival ở hàng cao hơn ngắt tiến trình đang chạy ở hàng thấp: tiến trình bị ngắt giữ remaining quantum, quay về **đầu hàng hiện tại**. Arrival cùng hàng không ngắt.
- Priority boost định kỳ: mặc định mỗi 20 đơn vị, trường cấu hình phải nguyên dương. Tại các mốc 20, 40, ... đưa mọi tiến trình đã đến/chưa xong lên Q0, reset quantum. Thứ tự boost: hàng Q0→Q1→Q2, giữ FIFO nội bộ, tính tiến trình đang chạy như ở đầu hàng cũ nếu chưa có trong queue. Arrivals cùng mốc được tiếp nhận trước boost. Không giữ thêm bản sao của tiến trình đang chạy.
- Nếu completion trùng boost thì tiến trình đã hoàn tất không được đưa lại vào queue. Nếu hết quantum trùng boost thì boost thay cho demotion.
- Không boost tiến trình chưa đến. Khi CPU idle nhảy thẳng đến arrival tiếp theo, tính mốc boost tiếp theo theo thời gian tuyệt đối, không lặp qua từng mốc idle.
- UI phải ghi rõ “3 hàng đợi; RR ở từng hàng; nâng ưu tiên định kỳ; không mô phỏng I/O”. Không quảng bá đây là mọi biến thể MLFQ.

### 3.4 Chỉ số — một nguồn tính toán dùng cho màn chính và so sánh

Với mỗi tiến trình: `CT = thời điểm hoàn tất`, `TAT = CT − arrival`, `WT = TAT − burst`, `RT = firstStart − arrival`.

- Trung bình: tổng chỉ số / số tiến trình, dùng double đủ chính xác; chỉ làm tròn khi hiển thị. Không xếp hạng bằng số đã làm tròn.
- Makespan: thời điểm kết thúc timeline tính từ 0. Throughput = số tiến trình / makespan theo quy ước này.
- `avgCompletion` hiện tại là trung bình thời điểm CT tuyệt đối; **không dùng làm Avg TAT**. Bổ sung trường rõ nghĩa hoặc kết quả domain riêng; giữ getter/constructor cũ khi còn caller sử dụng và cập nhật nhãn đúng nghĩa.
- RT cần firstStart do engine ghi nhận hoặc suy ra từ đoạn thực thi đầu tiên; không lấy WT thay RT với thuật toán có ngắt.
- Không giả định SRTF/SJF luôn đứng đầu mọi chỉ số hoặc MLFQ luôn tốt hơn; tất cả kết quả tính từ cùng dữ liệu.

## 4. ADV-01 — Task 1

### ADV-01A — Engine và contract CPU

- [x] Audit caller, DTO, parser/validator, các fixture demo và kiểm tra đang phụ thuộc lịch cố định.
- [x] Tách engine tính lịch thuần Java khỏi controller/rendering; có API dùng chung cho chạy đơn và so sánh. Tên file mới do Codex chọn phù hợp kiến trúc.
- [x] Thay nhánh CPU demo trong adapter bằng engine; nhánh Graph giữ nguyên.
- [x] Triển khai đúng FCFS, SJF không ngắt, Priority không ngắt, RR và bộ tính WT/TAT/RT chung.
- [x] Mở rộng request để chứa cấu hình MLFQ rõ nghĩa, không nhét 3 quantum vào một chuỗi `priorityMode`; duy trì default phù hợp khi caller cũ không truyền trường mới.
- [x] Bảo vệ thời gian cộng dồn, số lượng đoạn/event và lượng bộ nhớ; không tạo một segment cho mỗi tick. Dùng mô phỏng theo sự kiện, không lặp hàng tỷ tick với burst lớn. Đặt budget cụ thể trong mã/handoff, thông báo nếu vượt budget; không trả kết quả một phần như thành công.
- [x] Chạy engine ngoài JavaFX Application Thread cho dữ liệu lớn; có trạng thái đang chạy, chặn bấm lặp và bỏ kết quả lỗi thời sau khi dữ liệu thay đổi/đóng view.

Gate: kiểm tra lịch/metrics tính tay cho 4 thuật toán; bỏ hardcode mẫu; input không bị mutate; Graph không hồi quy.

### ADV-01B — SRTF và MLFQ

- [x] Thực hiện SRTF theo 3.2 và MLFQ theo 3.3 bằng cùng engine/result model.
- [x] Kiểm tra preemption, remaining quantum, demotion, boost, các sự kiện trùng thời điểm, idle và deterministic tie-break.
- [x] Parser/validator nhận đủ 6 ID chuẩn và từ chối ID lạ; cấu hình chỉ bắt buộc cho thuật toán sử dụng nó.

Gate: lịch kỳ vọng độc lập, kiểm tra conservation burst, CT/WT/TAT/RT và không starvation trên fixture boost.

### ADV-01C — UI 6 nút và tham số

- [x] Bộ chọn đúng 2 hàng × 3 cột: hàng 1 `FCFS | SJF | Priority`, hàng 2 `RR | SRTF | MLFQ`.
- [x] Dùng GridPane cột bằng nhau/percent width hoặc layout tương đương; cùng width/height, gap ngang và dọc 8px, cao đề xuất 36px, chữ căn giữa. Không dùng chiều rộng theo độ dài nhãn, không dùng `-fx-margin` vì JavaFX không hỗ trợ.
- [x] Một ToggleGroup, luôn có đúng một lựa chọn; trạng thái selected/focused không làm thay đổi hình học. RR giữ mặc định.
- [x] RR hiện quantum; Priority hiện chế độ priority; MLFQ hiện Q0/Q1/Q2 quantum + chu kỳ boost; FCFS/SJF/SRTF ẩn và unmanaged các trường không áp dụng.
- [x] Popup nhập liệu nâng cao phản ánh đúng tham số, validation và summary mới; Cancel không commit, Apply commit, Apply & Run commit rồi chạy một lần.
- [x] Reset khôi phục mẫu/defaults và kết quả thật, không số cố định. Chọn thuật toán/cấu hình không tự thay đổi dữ liệu tiến trình.
- [x] Cập nhật Gantt badge, summary, CSV và metric labels đủ chính xác. Với thuật toán không có quantum đơn, không hiển thị quantum RR như tham số của nó.
- [x] Giữ cách trình bày sáng/tối, token màu/font/radius hiện tại, CSS có scope; không nén 6 nút vào một hàng hoặc thêm cuộn ngang.

### ADV-01D — Kiểm tra và đóng Task 1

- [x] Fixture từng thuật toán và các trường hợp biên theo mục 6.
- [x] Đo layout bounds của cả 6 nút: cùng kích thước (sai số pixel snapping ≤ 1px), gap ngang/dọc 8px (≤ 1px), không cắt chữ/tràn. Kiểm tra trước/sau selected/focused.
- [x] Chạy light/dark tại 1366×768, 1440×900, 1920×1080, 940×640, 960×600; kiểm tra màn CPU và popup tham số. Lưu ảnh sau khi layout/resize đã ổn định.
- [x] Rà diff/source, compile, kiểm tra regression, cập nhật handoff; lập `docs/ui/input/ADV_01_REVIEW.md` với kết quả thực tế.

Chỉ đóng ADV-01 và mở ADV-02 khi review PASS. Nếu một fixture demo cũ đổi kết quả, thay expected bằng lịch tính tay đúng và giải thích; không bỏ assertion để làm pass.

## 5. ADV-02 — Task 2

### ADV-02A — Dữ liệu so sánh

- [x] Nút có nhãn chính xác `Compare Algorithms`, đặt dưới “Chạy lập lịch” và trước “Khôi phục mặc định” trong sidebar CPU; full width và gap đồng bộ, không tranh vai trò nút chạy chính.
- [x] Khi nhấn: snapshot sâu **danh sách tiến trình đã Apply** cùng cấu hình RR/Priority/MLFQ; không dùng draft chưa Apply hoặc dữ liệu mặc định thay thế. Validate toàn bộ cấu hình cần cho 6 thuật toán, kể cả khi đang chọn FCFS.
- [x] Cấu hình cho thuật toán chưa được mở giữ default và được hiển thị rõ trong popup. Nếu cấu hình sai, báo trường cụ thể, cho chỉnh tại cấu hình CPU; không âm thầm dùng default khác.
- [x] Chạy cả 6 từ cùng snapshot qua engine dùng chung, mỗi lượt có trạng thái độc lập, ngoài FX thread. Một lỗi làm popup có trạng thái lỗi, không dựng bảng 4/5 thuật toán như thành công đủ 6.
- [x] Mở popup trạng thái loading ngay; có thể đóng/Escape khi đang tính. Kết quả đến sau khi đóng phải bị bỏ, không tự mở lại. Không spawn nhiều lượt khi bấm liên tiếp.
- [x] Không gọi `applyResponse` cho từng kết quả so sánh, không đổi selected algorithm, `currentResponse`, Gantt/bảng chính hoặc cấu hình khi mở/đóng popup.
- [x] Kết quả gắn snapshot, không tự trộn với dữ liệu thay đổi. Lần mở tiếp theo tạo snapshot mới.

### ADV-02B — Popup đồng bộ chương trình

Không sao chép theme tím của ảnh tham khảo. Tái sử dụng kiến trúc overlay hiện tại; thêm view/controller popup chuyên biệt khi cần, không nhồi nội dung vào editor nhập liệu và không mở Stage production riêng.

- [x] Tiêu đề “So sánh thuật toán”; icon biểu đồ, nút X, subtitle “6 thuật toán • N tiến trình • Cùng bộ dữ liệu”.
- [x] Phần cấu hình ngắn: RR quantum, Priority mode, MLFQ Q0/Q1/Q2 + boost, đơn vị thời gian và giả định không I/O/chi phí chuyển ngữ cảnh bằng 0.
- [x] Hai card biểu đồ ngang: **Thời gian chờ trung bình (Avg WT)** và **Thời gian quay vòng trung bình (Avg TAT)**, mỗi card đúng 6 thanh. Thứ tự cố định FCFS/SJF/Priority/RR/SRTF/MLFQ; màu thuật toán nhất quán ở cả hai biểu đồ và bảng, đọc được trong light/dark.
- [x] Mỗi hàng hiển thị tên, giá trị 2 số thập phân, thanh tỷ lệ tuyến tính từ 0. Mỗi biểu đồ có scale riêng và nhãn/tooltip giải thích; không suy diễn chiều dài giữa hai biểu đồ khác đơn vị scale. Nếu mọi giá trị bằng 0 thì không chia cho 0, vẫn hiển thị 0.00.
- [x] Badge “Tốt nhất” cho mọi thuật toán cùng đạt min ở từng chỉ số, có chữ/icon để không chỉ dựa vào màu.
- [x] Bảng đúng 6 dòng: Thuật toán, Avg WT, Avg TAT, Avg RT, Xếp hạng. Xếp hạng tăng dần theo WT chưa làm tròn; đồng hạng dùng competition ranking `1,1,3`; tie floating dùng tolerance 1e-9. Tie xếp ổn định theo thứ tự thuật toán; không thêm tiêu chí phụ để giả tạo một người thắng.
- [x] Footer ghi “Xếp hạng theo thời gian chờ trung bình; kết quả phụ thuộc bộ dữ liệu và cấu hình”; nút “Đóng”. Không có Apply hoặc tự đổi thuật toán theo hạng 1.
- [x] Modal centered, kích thước tương đương advanced input hiện tại, header/footer cố định và phần giữa cuộn khi cần. Hai card đặt cạnh nhau khi body đủ rộng, chuyển dọc khi body < 900px; bảng vẫn đọc được, cho cuộn ngang nếu cần. Không chỉ scale nhỏ chữ.
- [x] Hai card cùng chiều rộng/height trong bố cục ngang, 6 hàng cùng chiều cao/gap; spacing nhất quán 8/12/16px. CSS dùng theme tokens, radius/font phù hợp modal hiện tại.
- [x] Focus bắt đầu trong popup, Tab/ShiftTab không thoát overlay, Escape/X/Đóng đều đóng và trả focus về Compare Algorithms; background không nhận Enter hoặc thao tác chạy. UI controls có accessibleText/labels rõ.

### ADV-02C — QA và đóng Task 2

- [x] Chứng minh mỗi kết quả so sánh bằng chạy riêng đúng thuật toán với cùng input/config; đủ 6, không dùng cached result khác bộ dữ liệu.
- [x] Kiểm tra RT riêng cho thuật toán có ngắt, TAT không bị nhầm CT, đồng hạng, số khác nhau nhưng hiển thị tròn giống nhau, mọi chỉ số 0, lỗi cấu hình, loading/đóng sớm/reopen.
- [x] Snapshot không bị engine mutate; mở/đóng compare không đổi bất kỳ kết quả chính hoặc draft/committed input.
- [x] Kiểm tra bố cục ngang/dọc, light/dark và toàn bộ viewport mục 4; ảnh đủ 6 thanh mỗi chart và 6 dòng bảng, không clipping.
- [x] Kiểm tra focus/Escape/background Enter, Graph, dữ liệu nâng cao, CSV và reset.
- [x] Cập nhật FXML/controller contract, CPU contract, theme docs nếu có thay đổi; lập `docs/ui/input/ADV_02_REVIEW.md`. Chỉ đóng khi review PASS.

## 6. Kế hoạch kiểm chứng bắt buộc

### Fixture tính tay tối thiểu

Fixture A: `P1(arrival=0,burst=8), P2(1,4), P3(2,2), P4(3,1)`; thứ tự đầu vào P1→P4.

- FCFS: P1[0,8], P2[8,12], P3[12,14], P4[14,15]; Avg WT = 7.00; Avg TAT = 10.75; Avg RT = 7.00.
- SJF không ngắt: P1[0,8], P4[8,9], P3[9,11], P2[11,15]; Avg WT = 5.50; Avg TAT = 9.25; Avg RT = 5.50.
- SRTF: P1[0,1], P2[1,2], P3[2,4], P4[4,5], P2[5,8], P1[8,15]. Tại t=3 P3 còn 1 bằng P4 nên giữ P3; Avg WT = 2.75; Avg TAT = 6.50; Avg RT = 0.25.

Codex bổ sung expected độc lập cho Priority cả hai mode, RR quantum 1/3/lớn hơn burst, MLFQ các quantum/boost; không lấy engine đang kiểm tra làm oracle.

### Nhóm biên/invariant

- Arrival đồng thời, equal burst/remaining/priority, dữ liệu không sắp thứ tự, burst 1, idle đầu/giữa timeline, quantum đúng bằng remaining.
- RR arrival trùng hết quantum; SRTF nhiều lần preempt; MLFQ arrival cao hơn, giữ quantum sau preempt, xuống Q2, boost trùng completion/arrival/quantum, nhiều boost, idle vượt nhiều mốc boost.
- Với mọi thuật toán: tổng duration theo tên = burst; CT đúng đoạn cuối; WT/TAT/RT không âm; tổng busy time = tổng burst; input trước/sau giống nhau; chạy lại cho cùng kết quả.
- Tên CSV có dấu phẩy/ngoặc kép, input JSON/CSV/plaintext, min 4, invalid quantum/boost, tràn 32-bit, segment budget và giới hạn 2 MB.
- UI: geometry thật, sự kiện bàn phím thật rồi assert selection; không ép selection/giá trị để che failure. Không chỉ assert lại công thức trong implementation.

### Lệnh và bằng chứng

Chạy `.\mvn.cmd clean compile test` và các runner phù hợp. Surefire hiện có thể báo 0 tests; không gọi đó là bằng chứng thuật toán/UI đã pass. Runners mới phải chạy rõ bằng `exec:java`, exit khác 0 khi fail và báo số checks:

```powershell
.\mvn.cmd test-compile
.\mvn.cmd -q exec:java '-Dexec.mainClass=com.algorithmstudio.<RunnerMoi>' '-Dexec.classpathScope=test'
.\mvn.cmd -q exec:java '-Dexec.mainClass=com.algorithmstudio.CpuInputValidationRunner' '-Dexec.classpathScope=test'
.\mvn.cmd -q exec:java '-Dexec.mainClass=com.algorithmstudio.AdvancedInputUiValidationRunner' '-Dexec.classpathScope=test'
.\mvn.cmd -q exec:java '-Dexec.mainClass=com.algorithmstudio.Input01ValidationRunner' '-Dexec.classpathScope=test'
.\mvn.cmd -q exec:java '-Dexec.mainClass=com.algorithmstudio.Input05Fix1ValidationRunner' '-Dexec.classpathScope=test'
```

`<RunnerMoi>` là placeholder phải thay bằng lớp thật trong báo cáo. Thêm Graph/hardening runner khi sửa shared service/modal có nguy cơ ảnh hưởng. Không chạy lại hàng loạt không cần thiết sau khi đã pass nếu không có thay đổi mới.

Ảnh lưu `docs/ui/screenshots/advanced-cpu/adv01/` và `adv02/`, tên chứa theme/viewport/state. Đọc ảnh để review, không chỉ chứng minh file tồn tại. Mỗi report gồm scope, diff, quy tắc, commands/exit/count, ảnh, hạn chế thật và kết luận PASS/FAIL.

## 7. Quy trình thực thi và Definition of Done

- Trước triển khai: đọc AGENTS.md nếu có, kiểm tra Git status, ghi nhận dirty files. Workspace hiện có thay đổi của roadmap trước và README người dùng; không reset/clean/revert chúng.
- Thực thi trực tiếp bởi Codex; không tự dùng Antigravity/sub-agent nếu không có yêu cầu rõ cho lần triển khai này. File này không tự cấp quyền delegation.
- Không mở rộng sang task ngoài phạm vi. Quyết định triển khai thông thường tự xử lý; nếu phát hiện khác biệt thực sự với yêu cầu đồ án hoặc cần thư viện/backend mới, nêu cụ thể trước khi làm phần phụ thuộc.
- Mỗi task chỉ đánh dấu `[x]` khi source review, tests và visual QA đều pass. Báo cáo phải ghi kết quả thực, không khẳng định đã test khi chưa chạy.
- Ghi rõ mọi sửa đổi test cũ vì loại bỏ demo; không giữ lịch RR hardcode hoặc cập nhật số expected theo output chưa được chứng minh.
- Không tạo commit/PR/publish tự động trong phạm vi lập roadmap; khi triển khai tuân thủ yêu cầu người dùng lúc đó.
- Nếu có lỗi sau closeout, tạo task hậu kiểm `ADV-01-FIX1`/`ADV-02-FIX1`, giữ lịch sử; chỉ block task downstream nếu lỗi làm kết quả của nó không còn đáng tin.

**Hoàn thành sản phẩm khi:** sáu thuật toán chạy đúng trên dữ liệu bất kỳ hợp lệ; sáu nút đều/cách đều; tham số phù hợp; popup compare đủ sáu thuật toán từ một snapshot, metrics/ranking đúng; màn chính không bị thay đổi bởi so sánh; light/dark/viewport/focus đều đạt; handoff và bằng chứng review đầy đủ.

## 8. Nhật ký thực thi (Codex cập nhật khi làm)

| Bước | Trạng thái | Bằng chứng / blocker |
| --- | --- | --- |
| ADV-01A | REVIEW PASS | 302 engine + 38 lifecycle; conversation d64295fe-987e-41f3-a7c9-9577f14fc7ff; 1 refactor loop; ADV_01A_REPORT.md |
| ADV-01B | REVIEW PASS | 699 preemptive + 300 engine; 1 refactor loop; 3ea69525-0420-4ee7-b690-6610fc66df88; ADV_01B_REPORT.md |
| ADV-01C | REVIEW PASS | 2713 UI checks; 2 distinct rendering review loops; 4da2bbb6-ba53-4192-9ef9-459a22e8ac60; ADV_01C_REPORT.md |
| ADV-01D | REVIEW PASS | Owner: 4425 checks + 5 assertion batches, clean build, visual review; ADV_01_REVIEW.md |
| ADV-02A | REVIEW PASS | 320 + owner21 checks; 1 refactor; 728281b6-0094-4e80-af96-4b6beb463eb4; deferred UI/lifecycle verified in B |
| ADV-02B | REVIEW PASS | 275 UI checks; 2 review loops; 18d062cd-171a-493b-8bf2-f0cd0369ff7f; ADV_02B_REPORT.md |
| ADV-02C | REVIEW PASS | Owner final clean build + 1115 checks; actual inner-width/6 cancellation routes; ADV_02_REVIEW.md |


