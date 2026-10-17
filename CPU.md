# Phase Lập lịch CPU — Kế hoạch triển khai

## 1. Mục tiêu và trạng thái

- Task ID: `CPU-UI-01`.
- Workspace: `D:\AlgoVisual`.
- Trạng thái: `complete / owner reviewed pass` — triển khai bằng Antigravity, Codex đã review diff và ảnh ngày 17/10/2026.
- Mục tiêu: tối ưu giao diện tab **Lập lịch CPU** theo yêu cầu người dùng, giữ bố cục và hành vi hiện có.
- Tài liệu là đầu vào thực thi cho skill `antigravity-task-runner` khi người dùng yêu cầu. Tạo kế hoạch không đồng nghĩa khởi chạy task.
- Các Phase Tổng quan và Đường đi ngắn nhất là baseline cần bảo toàn, không phải phạm vi thiết kế lại trong task này.

## 2. Yêu cầu giao diện

### 2.1. Giữ bố cục, bỏ nội dung thừa

- Giữ cấu hình bên trái; Gantt, các chỉ số kết quả và Bảng tiến trình bên phải.
- Bỏ ba chip trên phải: **Tiến trình / Quantum / Chờ TB**.
- Bỏ vạch dọc `|` giữa các cột Bảng tiến trình, gồm header và cell. Không xóa dữ liệu hoặc gộp cột để thay cho việc bỏ viền.
- Giữ khoảng cách cột, căn chỉnh số liệu và phân biệt hàng nhẹ nhàng. Selected row và keyboard focus vẫn rõ.
- Rút gọn mô tả lặp; giữ nhãn giúp hiểu tham số, đơn vị và kết quả.
- Chỉ bỏ vạch dọc trong Bảng tiến trình; không tự mở rộng sang xóa tất cả đường phân cách Gantt/chỉ số nếu không có lý do thiết kế trực tiếp.

### 2.2. Sáu nút thuật toán bo tròn dạng pill

- FCFS, SJF, Priority, RR, SRTF, MLFQ dùng **nút chữ nhật bo tròn dạng pill** theo yêu cầu cập nhật của anh; chiều rộng theo ô lưới, không ép chiều rộng bằng chiều cao.
- Giữ lưới hai hàng × ba cột, tâm và khoảng cách cân đối.
- Chiều cao khởi điểm **36–40px**, bo góc bằng nửa chiều cao, font 13px. Đo nhãn dài nhất “Priority” với padding/viền/focus trước khi chốt; tăng chiều rộng hoặc khoảng cách nếu cần, không giảm font hoặc cắt nhãn.
- Cho phép nút giãn chiều rộng theo ô lưới; giữ chiều cao nhất quán và đủ padding, không ép hình tròn.
- Selected dùng nền nhấn nhẹ, chữ tương phản; hover, pressed, focus, disabled dễ nhận biết.
- Giữ ToggleGroup và quy tắc luôn có đúng một lựa chọn; nhấn chuột hoặc Space trên lựa chọn hiện tại không làm mất chọn.
- Giữ tên đầy đủ của control qua accessible text/tooltip hiện có.

### 2.3. “Tiến trình:” dưới Tham số

- Thêm dòng **“Tiến trình: 6”** ngay sau nhóm tham số hiện tại, trước nhóm nhập dữ liệu/thao tác.
- Luôn hiện với cả sáu thuật toán, kể cả FCFS/SJF/SRTF không có tham số riêng.
- Chỉ hiển thị tham số tương ứng như hiện có: Quantum cho RR; chế độ cho Priority; Q0/Q1/Q2/Boost cho MLFQ.
- Số tiến trình lấy từ dữ liệu đang nhập/nạp, không viết cố định và không chỉ cập nhật sau response.
- Cập nhật khi nhập liệu nâng cao, nạp dataset, reset và khi kết quả hợp lệ thay dữ liệu hiển thị theo luồng hiện tại.
- Payload không đọc được phải dùng “—” hoặc trạng thái rõ ràng tương đương; không giữ số đếm của dữ liệu trước hoặc phát sinh exception giao diện.
- Bỏ dòng “6 tiến trình • JSON” cũ để tránh lặp. Giữ nút “Mở nhập liệu nâng cao”; có thể rút gọn heading “Dữ liệu tiến trình” nếu chỉ còn lặp nghĩa.
- Tái sử dụng binding `cpuProcessCount` tại vị trí mới hoặc một cơ chế tương đương. Không tạo hai nguồn đếm độc lập.

## 3. Design contract

| Thành phần | Light mode | Dark mode |
| --- | --- | --- |
| Nền tab | `#E9E9EA` | `#0A0C21` |
| Nền component | `#E6E9EE` | `#0A0C21` |
| Chữ/icon chính | `#5A6399` | `#B6BCD4` |
| Header bảng, hàng/dải nhấn | Đề xuất `#DDE1E8`, đậm hơn nền một tone | Tone tối tương thích, viền nhẹ phân biệt |

- Bề mặt phẳng, bo góc mềm, viền mảnh; tránh bóng nặng hoặc tương phản gắt.
- Tăng chữ **đúng 1px theo vai trò hiện có**, không tăng chồng vì kế thừa nhiều selector.
- Giá trị tham chiếu: tiêu đề trang 24→25px; tiêu đề khối 16→17px; thuật toán 12→13px; nút hành động 13→14px; caption12→13px; caption-subtle11→12px; metric value15→16px.
- Xác minh baseline CSS/computed font trước khi sửa và ghi rõ chênh lệch nếu có.
- Bao gồm ô nhập, hộp chọn, bảng và chữ Gantt trong phạm vi tab. Không làm thay đổi kích thước chữ modal so sánh/mô phỏng ngoài phạm vi.
- Giữ màu các đoạn Gantt đủ phân biệt tiến trình, thời gian idle và lựa chọn. Không ép tất cả đoạn Gantt về một màu chỉ vì foreground chính dùng một mã.
- Chỉ hiển thị text cần cho lựa chọn, hành động hoặc ý nghĩa dữ liệu; phân cấp bằng kích thước, weight và khoảng cách, không bold toàn bộ.

### 3.1. Chống cắt chữ và mất nội dung

- Tính kích thước control từ **glyph tiếng Việt có dấu + icon + graphic gap + padding + border/insets**.
- Nút hành động font14px có thể bắt đầu với min/pref height40px và padding dọc6px; phải đo thực tế, không chỉ sao chép hằng số.
- Kiểm tra nhãn dài: “Mở nhập liệu nâng cao”, “Khôi phục mặc định”, “Mô phỏng từng bước”, nhãn so sánh và trạng thái đang xử lý.
- Kiểm tra focus với viền dày hơn và selected/disabled; không giảm font, bỏ dấu hoặc giấu text để làm vừa khối.
- Header bảng phải đọc đầy đủ. Khi không đủ chiều rộng cho sáu cột, cho phép cuộn ngang bảng hoặc dùng layout header phù hợp; không để dấu “…” là cách duy nhất đọc thông tin quan trọng.
- Gantt dài phải có cách xem toàn bộ bằng cơ chế cuộn/viewport hiện có; không co đến mức nhãn không thể đọc hoặc cắt đoạn ngoài khung.
- Toolbar/chỉ số có thể wrap trong khối khi thiếu chỗ, giữ cấu trúc trái/phải hiện tại.
- Cột cấu hình cuộn dọc khi thuật toán MLFQ làm nội dung dài; các nút cuối vẫn truy cập được.

### 3.2. Giới hạn CSS bắt buộc

- Scope rule mới dưới `.cpu-workspace` hoặc class chuyên biệt tương đương.
- `.cpu-alg-toggle` đang được Tổng quan tái sử dụng. Không sửa selector toàn cục khiến pill Tổng quan biến thành hình tròn hoặc đổi màu ngoài tab CPU.
- Style TableView phải giới hạn tại bảng CPU; không làm biến mất viền/đổi font bảng của modal hoặc tab khác.
- Nếu GanttChartPane được modal dùng chung, style phải dựa vào ancestor `.cpu-workspace`; không thay font inline toàn cục gây hồi quy modal.
- Kiểm tra computed font/fill/background/border thực tế của JavaFX, không coi khai báo CSS là bằng chứng đã áp dụng.

## 4. Read Scope

Đọc quy tắc repository áp dụng, sau đó khảo sát có mục tiêu:

- `CPU.md`, `README.md`, `pom.xml`, `client/pom.xml` và hướng dẫn chạy client liên quan.
- `client/src/main/resources/com/algorithmstudio/view/cpu.fxml`.
- `client/src/main/resources/com/algorithmstudio/css/screens/cpu.css`.
- `client/src/main/java/com/algorithmstudio/controller/CpuController.java`.
- `client/src/main/java/com/algorithmstudio/component/GanttChartPane.java` và helper trình bày trực tiếp liên quan.
- `components.css`, `layout.css`, `app.css`, ThemeManager và theme token để hiểu cascade; chỉ đọc, không mặc định được phép sửa.
- Cơ chế cache/viewport của shell và luồng nhận lựa chọn từ Tổng quan.
- FXML/controller modal CPU chỉ đọc để xác định phần dùng chung và nguy cơ hồi quy.
- Test CPU/FXML, validation, lifecycle, input và navigation hiện có trong `client/src/test`.
- Mục nghiệm thu liên quan trong `TongQuan.md` và `DuongDiNganNhat.md`, không đọc lại toàn bộ lịch sử không cần thiết.

Nguồn hoạt động là module `client`; root `src/` là mã cũ, không thuộc reactor.

## 5. Write Scope

### Được chỉnh

- `client/src/main/resources/com/algorithmstudio/view/cpu.fxml`.
- `client/src/main/resources/com/algorithmstudio/css/screens/cpu.css`, selector giới hạn theo mục 3.2.
- Phần tối thiểu của `client/src/main/java/com/algorithmstudio/controller/CpuController.java` để dọn binding chip, cập nhật số đếm, xử lý control/layout.
- `GanttChartPane.java` hoặc helper trình bày trực tiếp liên quan **chỉ nếu cần** cho palette, typography hoặc chống cắt chữ; báo rõ lý do và kiểm tra nơi tái sử dụng.
- Test trong `client/src/test` trực tiếp liên quan contract CPU mới hoặc bị ảnh hưởng bởi field đã bỏ.
- Artifact tạm trong `target/cpu-ui-01/` hoặc `client/target/`; không commit ảnh/log/build output.

### Không được chỉnh

- Engine, `algorithm-core/`, `server/`, `protocol/`, RPC, wire contract, database hoặc cấu hình dependency/build.
- Root `src/`, global theme, MainController/AppState, auth/session hoặc giao diện Tổng quan/Graph.
- Nội dung và bố cục modal so sánh/mô phỏng CPU ngoài phần dùng chung bắt buộc đã nêu. Nếu phát hiện cần mở rộng phạm vi, báo Codex trước khi sửa.
- Không đổi thuật toán, công thức metrics, đơn vị, ý nghĩa cột hoặc thêm fallback tính toán local.
- Không thêm tự chạy khi chọn thuật toán hoặc mở từ Tổng quan; giữ hành vi Run/Reset và điều hướng hiện có.
- Không giữ node ẩn/field giả để lách test. `cpuProcessCount` có thể chuyển sang dòng Tiến trình mới; `cpuQuantumMetric`/`avgWaitMetric` phải được dọn hoặc thống nhất vào control thật phù hợp. Không làm hai label chỉ số bị lệch dữ liệu.
- Không nới assertion, xóa test không liên quan hoặc sửa production ngoài scope để che test fail.
- Antigravity không sửa `CPU.md`, tài liệu closeout, TODO/CHANGELOG toàn cục; Codex cập nhật sau review.
- Không commit/push, xóa hoặc hoàn nguyên thay đổi có sẵn của người dùng.

## 6. Workflow Antigravity Task Runner

Một task `CPU-UI-01`, một conversation mới, chạy tuần tự. Không chia subagent/background implementer hoặc conversation song song.

### A. Preflight — Codex

- [ ] Đọc skill `antigravity-task-runner` hiện hành và quy tắc repository.
- [ ] Ghi HEAD, `git status --short`, danh sách thay đổi hiện có. Nhận diện thay đổi CPU từ Phase Tổng quan phải bảo toàn.
- [ ] Lưu snapshot file dự kiến sửa và test liên quan trong `target/cpu-ui-01/baseline/` để tách diff task mới khỏi dirty work trước đó.
- [ ] Xác minh lệnh build và tên test thực sự tồn tại.
- [ ] Chạy `agy models` và xác minh Gemini 3.8 Flash (High), ID dự kiến `gemini-3.8-flash-high`, hoặc đúng model người dùng đã chọn.
- [ ] Nếu model không khả dụng, ghi blocker; không tự chuyển model.
- [ ] Điền manifest và chỉ khởi chạy khi người dùng yêu cầu thực thi.

### B. Triển khai — Antigravity

- [ ] Khảo sát binding chip, số đếm, tham số động, TableView và các style dùng chung.
- [ ] Bỏ ba chip; dọn field/update/getter chỉ phục vụ node bị bỏ, cập nhật test sang control thật.
- [ ] Chuyển nút thuật toán thành sáu nút bo tròn dạng pill, giữ hai hàng × ba cột và invariant lựa chọn.
- [ ] Thêm Tiến trình dưới nhóm Tham số, cập nhật dữ liệu thật và bỏ summary JSON lặp.
- [ ] Bỏ vạch dọc bảng, đồng bộ palette/typography và trạng thái tương tác.
- [ ] Điều chỉnh kích thước/padding/control/viewport để không mất chữ; kiểm tra MLFQ và tên cột dài.
- [ ] Chạy check và render fixture ổn định; báo bằng chứng thật rồi dừng, không tự đánh dấu đã nghiệm thu.

### C. Review — Codex

- [ ] Đối chiếu từng file với snapshot; kiểm tra dirty work trước đó còn nguyên và không có thay đổi ngoài scope.
- [ ] Kiểm tra số đếm cập nhật trước/sau response, dataset, reset và payload không hợp lệ.
- [ ] Kiểm tra sáu lựa chọn và tham số tương ứng; no-autoselection loss và no-autorun từ Tổng quan.
- [ ] Kiểm tra các chỉ số và dữ liệu bảng không thay ý nghĩa sau khi bỏ chip.
- [ ] Kiểm tra computed font/color, bo góc pill, chiều cao nhất quán, vùng glyph đầy đủ và viền bảng thực tế.
- [ ] Xem ảnh sáng/tối/compact, cả RR/Priority/MLFQ và trạng thái idle/busy; kiểm tra Gantt/table thực sự có dữ liệu.
- [ ] Nếu có finding, gửi `[REFACTOR_PROMPT]` trong cùng conversation với file, lỗi và cách xác minh cụ thể; giữ model/phạm vi.
- [ ] Theo giới hạn skill: hai vòng thất bại cùng vấn đề hoặc hai lần sửa ngoài scope thì dừng và báo blocker, không tự đổi model.
- [ ] Chỉ đánh dấu `complete — reviewed` khi đủ bằng chứng; thiếu coverage ghi `needs deeper review` và nêu chính xác phần chưa kiểm tra.

## 7. Kế hoạch xác minh

### 7.1. Build và tests

Lệnh dự kiến từ root:

```powershell
.\mvn.cmd -pl client -am -DskipTests package
.\mvn.cmd -pl client "-Dtest=ClientJavaFxSmokeTest,OverviewAlgorithmSelectionTest" test
.\mvn.cmd -pl client test
```

- Xác minh tên test trước khi chạy; bổ sung suite CPU liên quan và test mới có ý nghĩa nếu cần cho số đếm/trạng thái bị thay đổi.
- Chạy tập trung trước, suite client một lần sau khi bản sửa ổn định. Chỉ chạy lại khi có lỗi hoặc thay đổi mới cần kiểm chứng.
- Không thêm test chỉ so khớp literal CSS/FXML hoặc lặp implementation.
- Phân biệt lỗi môi trường, timing/queue test và regression thật; lưu lần fail trung thực, không gọi full pass nếu suite còn lỗi chưa làm rõ.
- Báo lệnh, pass/fail count và hạn chế; không suy ra pass từ exit code đơn lẻ.

### 7.2. Ma trận hành vi

| Trường hợp | Kết quả cần đạt |
| --- | --- |
| Chọn cả sáu thuật toán bằng chuột/bàn phím | Một lựa chọn luôn tồn tại; nhãn đầy đủ, bo góc pill nhất quán |
| FCFS/SJF/SRTF | Dòng Tiến trình vẫn hiện dù không có tham số cấu hình |
| RR/Priority/MLFQ | Hiện đúng tham số, giá trị và validation giữ nguyên |
| Nhập/nạp/reset dữ liệu | Số tiến trình cập nhật đúng, không cần chờ chạy lập lịch |
| Payload không đọc được | Không giữ số cũ hoặc gây lỗi UI; thể hiện trạng thái rõ |
| Run thành công / lỗi / busy | Gantt, metrics và bảng đúng, nút và chữ không bị cắt |
| Mở từ Tổng quan lần đầu và khi cache | Nhận đúng thuật toán, không tự submit tính toán |
| Compare / simulation / CSV | Luồng hiện có hoạt động, không mất binding do dọn chip |
| Đổi theme / resize / quay lại tab | Layout ổn định, state và selection đúng; không ảnh hưởng Overview/Graph |

### 7.3. Render và audit hình học

- Sáng/tối ở 1366×900 và 1000×680; sidebar mở rộng và thu gọn.
- Kiểm tra ít nhất RR, Priority và MLFQ để bao phủ chiều cao tham số; thêm thuật toán không tham số để xác minh vị trí Tiến trình.
- Dùng FXML/controller thật với fixture CPU có dữ liệu Gantt/table; ghi rõ fixture UI khác kiểm chứng RPC có phiên đăng nhập.
- Fixture không khởi chạy live reset task rồi gán kết quả thủ công khi còn busy. Suppress khởi tạo theo seam hiện có hoặc dùng controlled service; capture trạng thái idle đã ổn định, busy kiểm tra riêng.
- Render sau nhiều layout/pulse ổn định. Xác minh kích thước ảnh và containment trong viewport, không ép trạng thái responsive rồi coi là bằng chứng tự thích ứng.
- Đo nút thuật toán: width = height, bán kính phù hợp, text full, glyph trong vùng chứa kể cả focus.
- Đo nút thao tác theo content box sau trừ insets và cộng icon/gap; không chỉ so text với toàn kích thước nút.
- Kiểm tra header/cell không còn viền dọc, đủ cột và giá trị; selected row/focus rõ. Kiểm tra cuộn ngang nếu dùng.
- Kiểm tra Gantt dài, tên tiến trình dài và dữ liệu bảng nhiều hàng; không chỉ dùng ảnh rỗng hoặc ít dữ liệu.
- Lưu ảnh sáng/tối/compact, trạng thái thuật toán và báo cáo computed style/measurement tại `target/cpu-ui-01/` hoặc `client/target/`.
- Không restart client người dùng đang mở có dữ liệu nhập; ưu tiên render/audit độc lập, không cần điều khiển máy.

## 8. Tiêu chí nghiệm thu

- [x] Không còn ba chip góc phải và vạch dọc trong Bảng tiến trình.
- [x] Bố cục trái/phải hiện tại được giữ, các thao tác luôn truy cập được khi cuộn.
- [x] Sáu nút bo tròn dạng pill, đủ nhãn, có selected/hover/focus và không mất lựa chọn.
- [x] Dòng Tiến trình đúng vị trí, luôn hiện, số đếm động chính xác và không lặp summary JSON.
- [x] Đúng palette sáng/tối và mức tăng chữ1px theo vai trò, không thay style tab khác.
- [x] Header/cell, ô nhập, hộp chọn và nút không cắt chữ do padding/viền/icon; Gantt/table xem đủ dữ liệu.
- [x] Sáu thuật toán, tham số, Run/Reset, Compare, mô phỏng và CSV giữ đúng hành vi.
- [x] Điều hướng/cache từ Tổng quan đúng và không tự chạy.
- [x] Có bằng chứng build/test và ảnh/measurement ở các kích thước/theme đã nêu, hạn chế được báo rõ.
- [x] Diff đúng phạm vi, bảo toàn thay đổi trước đó, không node giả hoặc thay đổi engine/RPC.

## 9. Prompt giao việc

```text
Thực hiện task CPU-UI-01 trong D:\AlgoVisual theo CPU.md.
Người dùng đã yêu cầu thực hiện bằng Antigravity Task Runner.
Đọc quy tắc repository áp dụng và toàn bộ CPU.md, tuân thủ Read/Write Scope và nội dung bị cấm.
Giữ bố cục cấu hình trái / Gantt-metrics-table phải; bỏ ba chip và viền dọc bảng.
Đổi sáu nút thuật toán thành nút bo tròn dạng pill, không ép hình tròn, không mất chữ Priority hoặc selection.
Đặt Tiến trình: <số thật> dưới nhóm Tham số, luôn hiện cả thuật toán không tham số, bỏ summary JSON lặp.
Áp palette sáng/tối, tăng chữ1px theo vai trò và giải quyết clipping từ kích thước control/insets/icon.
Scope CSS theo cpu-workspace; bảo toàn pill CPU ở Tổng quan và các bảng/modal dùng chung.
Không thay engine/RPC, không autorun mới; giữ tham số, Compare, simulation, CSV và navigation/cache.
Bảo toàn dirty work/snapshot của các Phase trước, không checkout/reset về HEAD.
Không sửa root src/global theme/MainController/AppState/backend/build config hoặc tài liệu closeout.
Chỉ sửa GanttChartPane/helper nếu bắt buộc cho trình bày và báo rõ lý do/phạm vi ảnh hưởng.
Giữ line ending ổn định, không tạo CRCRLF hoặc diff định dạng toàn file.
Triển khai trực tiếp, tuần tự; không spawn subagent/background implementer hoặc tạo task song song.
Chạy check phù hợp, render fixture idle ổn định và audit text bounds thật, không claim pass khi ảnh còn cắt.
Không hỏi xác nhận thường lệ; báo blocker thật nếu cần mở rộng phạm vi hoặc thiếu đầu vào.
Không commit/push, sửa tài liệu trạng thái hoặc tự đánh dấu đã owner review.
Kết thúc bằng kết quả, file đổi, lệnh/check pass-fail count, ảnh/measurement,
finding/hạn chế còn lại và phần Codex cần review. Dừng sau báo cáo.
```

Khi thực thi: mở conversation mới, xác minh model bằng `agy models`, truyền model rõ ràng mỗi lần gọi. Dùng `--continue` hoặc resume ID chỉ cho refactor của chính CPU-UI-01; không tái sử dụng conversation các Phase đã đóng.

## 10. Manifest và closeout

| Task | Trạng thái | Executor | Conversation | Model | Refactor loops | Bằng chứng |
| --- | --- | --- | --- | --- | --- | --- |
| CPU-UI-01 | complete / owner reviewed pass | Antigravity; Codex review | 943899e2-b184-4639-be7b-672b0a50ae11 | gemini-3.8-flash-high | 2 | 14 focused + 99 client tests pass; 12 ảnh; audit độc lập 8 tổ hợp |

Codex cập nhật baseline/snapshot, file thực sự sửa, check pass/fail, ảnh/measurement, finding, hạn chế và kết luận `pass / needs refactor / blocked / needs deeper review`. Chỉ đóng khi có đủ bằng chứng; không sửa lịch sử nghiệm thu task cũ.

Nếu hết quota, lưu checkpoint gồm task/workspace/conversation/model, check đã chạy, finding và bước tiếp theo, provider hết quota và bằng chứng reset đáng tin cậy; dừng và chỉ tiếp tục khi người dùng yêu cầu. Print timeout không phải quota exhaustion; kiểm tra tiến trình trước khi resume để tránh chạy trùng. Không tự đổi model hoặc tạo lịch tự tiếp tục.

Nếu phát hiện defect sau closeout, tạo follow-up mới như `CPU-UI-01-FIX1`, liên kết task gốc, ghi defect/phạm vi/check/tiêu chí nghiệm thu và ảnh hưởng downstream; không viết lại lịch sử task đã đóng.

## 11. Owner review — 17/10/2026

**Kết luận: pass.** Yêu cầu cập nhật trong lúc chạy: bo tròn các nút tên thuật toán dạng pill, thay yêu cầu hình tròn ban đầu. Giữ hai hàng × ba cột, cao 38px, font 13px; Priority hiển thị đầy đủ.

Baseline HEAD `c47d6e7cf13ae1c17e04e5ec269a07e8087c900a`; trạng thái đầu chỉ có CPU.md chưa tracked. Snapshot nguồn/test tại `target/cpu-ui-01/baseline/`. Không commit/push hoặc can thiệp client người dùng đang mở.

File thực sự thay đổi:

- `client/src/main/resources/com/algorithmstudio/view/cpu.fxml`: bỏ chip, dòng đếm dưới tham số, pill, bố cục compact và kích thước cột/nút CSV.
- `client/src/main/resources/com/algorithmstudio/css/screens/cpu.css`: palette, typography, padding, hover/focus/disabled, bỏ viền dọc bảng; khôi phục base Gantt dùng chung và chỉ override CPU.
- `client/src/main/java/com/algorithmstudio/controller/CpuController.java`: bỏ binding chip cũ, đếm payload an toàn và getters phục vụ kiểm tra; giữ luồng tính toán.
- `ClientJavaFxSmokeTest.java`, `AdvancedInputUiValidationRunner.java`, `CpuAdv01cUiValidationRunner.java`: thay tham chiếu control đã bỏ bằng control hiển thị thật, giữ kiểm tra kết quả.
- Thêm `client/src/test/java/com/algorithmstudio/controller/CpuVisualCaptureTest.java`: 5 kiểm tra FXML, đếm động, bố cục/style, tham số và busy state.

Hai vòng owner review đã sửa lỗi CSV bị rút gọn ở compact, giới hạn chiều cao và cuộn, base Gantt ảnh hưởng modal, màu filler header dark và khoảng đệm khung Gantt. Không thay shell/global theme, engine, RPC, modal logic hoặc tab khác.

Bằng chứng kiểm tra bản cuối:

| Kiểm tra | Kết quả |
| --- | --- |
| Focused: CpuVisualCaptureTest, ClientJavaFxSmokeTest, OverviewAlgorithmSelectionTest | 14 tests, 0 failure/error/skipped |
| `mvn -pl client test` | 99 tests, 0 failure/error/skipped; đối chiếu XML Surefire |
| `mvn package -DskipTests` | BUILD SUCCESS toàn reactor |
| `git diff --check` | Pass |
| Codex chạy độc lập OwnerCpuAudit | 8/8 tổ hợp theme × kích thước × sidebar; sáu lựa chọn/pill, đủ glyph nút kể cả CSV, count, palette, filler và viền bảng |

Antigravity cũng chạy reactor test thành công ở vòng 1; backend không đổi. Báo cáo test bản cuối được lưu tại `target/cpu-ui-01/final-test-reports/`.

Ảnh và số đo:

- `target/cpu-ui-01/screenshots/`: 12 ảnh FXML/controller fixture, sáng/tối, 1366×900 và 1000×680, sidebar mở/thu, RR/Priority/MLFQ/FCFS, bảng 12 hàng/Gantt 20 đoạn; ảnh 11 xác nhận cuộn tới Reset, ảnh 12 tới các cột cuối bảng.
- `target/cpu-ui-01/measurements.txt`: header font thật 13px, viền dọc 0, CSV 109px với nội dung cần 108.7px; compact vùng phải MaxX974/1000, MaxY634/680.
- `target/cpu-ui-01/OwnerCpuAudit.java`, `owner-audit.log`, `owner-*.png`: audit và ảnh đối chiếu độc lập của Codex.
- `target/cpu-ui-01/agy-loop1-report.md`, `agy-final-report.md`: báo cáo executor; kết luận owner dựa trên diff, XML, audit và ảnh, không chỉ dựa báo cáo.

Giới hạn nghiệm thu: render fixture độc lập, không phải phiên đăng nhập/server thật của anh; chưa thao tác hộp Save CSV hoặc modal trên client đang mở. Giữ nguyên code các luồng đó và kiểm tra hồi quy. Dữ liệu dài đã thử theo số hàng/đoạn; tên tiến trình rất dài vẫn dùng cơ chế tooltip/cắt nhãn hiện hữu của Gantt, không có cam kết toàn bộ tên tùy ý vừa mọi đoạn. Ở compact, child Gantt lệch 1px so với content inset do chiều cao tối thiểu (minY9 thay10, maxY144 thay143), nằm trong biên ngoài khung và không cắt chữ; audit chấp nhận dung sai 1px. Các ảnh/log trong target là artifact tạm, không nằm trong Git.
