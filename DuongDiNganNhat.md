# Phase Đường đi ngắn nhất — Kế hoạch triển khai

## 1. Mục tiêu và trạng thái

- Task ID: `DDNN-01`.
- Workspace: `D:\AlgoVisual`.
- Trạng thái: `complete — reviewed` — đã triển khai qua Antigravity và Codex nghiệm thu ngày 2026-10-17.
- Mục tiêu: tối ưu giao diện tab **Đường đi ngắn nhất**, giữ bố cục cấu hình trái / trực quan phải và bảo toàn chức năng hiện có.
- Tài liệu này là đầu vào cho Antigravity Task Runner khi người dùng yêu cầu thực thi. Việc tạo kế hoạch không khởi chạy task.
- Quy ước bố cục đã dùng trong kế hoạch: “chiều dài Cấu hình phân tích ngang với Trực quan đồ thị” nghĩa là **hai khối có chiều cao bằng nhau, mép trên và dưới thẳng hàng**, không chia hai cột thành cùng chiều rộng.

## 2. Yêu cầu sản phẩm

### 2.1. Loại bỏ nội dung thừa

- Ba khối Đỉnh / Cạnh / Chi phí ở góc trên bên phải.
- Chú giải “Cạnh” và “Đường đi tối ưu” phía trên canvas.
- Khối “Tính toán kết quả trực quan trên đồ thị” trong Cấu hình phân tích.
- Dòng metadata dưới kết quả gồm thuật toán, nguồn và đích.
- Chữ “JSON” trong tóm tắt dữ liệu.
- Mô tả phụ lặp lại tên khối hoặc hành động, nếu không giúp lựa chọn hay hiểu kết quả.

Phải xóa cả binding, khởi tạo icon và CSS chỉ phục vụ node đã bỏ. Không giữ node ẩn để làm test cũ pass. Kiểm tra tham chiếu trước khi xóa style dùng chung.

### 2.2. Giữ bố cục và chức năng

- Cấu hình phân tích vẫn ở trái; Trực quan đồ thị và kết quả vẫn ở phải.
- Hai khối thẳng hàng ở mép trên và dưới, chiều cao thích ứng với nội dung và cửa sổ.
- Bề mặt khối cấu hình giãn đủ chiều cao; nội dung trong khối cuộn khi cần. Không kéo giãn nút, ô nhập hoặc tạo khoảng trống bất hợp lý để lấp chiều cao.
- Giữ nhập liệu nâng cao, nguồn/đích, chọn thuật toán/chế độ, Phân tích, Khôi phục mặc định, Xuất PNG và Mô phỏng từng bước.
- Giữ khả năng nhận thuật toán từ Tổng quan, gồm màn hình cache và quy tắc không tự chạy khi mở từ Tổng quan đã có ở Phase trước.

### 2.3. Cấu hình phân tích

Thay dòng “12 đỉnh • 18 cạnh • JSON” bằng hai ô thông tin cân đối:

| Ô | Nội dung |
| --- | --- |
| Đỉnh | Số lượng đỉnh hiện tại, giá trị lớn và nhãn ngắn |
| Cạnh | Số lượng cạnh hiện tại, giá trị lớn và nhãn ngắn |

- Dùng dữ liệu đếm thật; cập nhật khi nhập, nạp dataset, khôi phục hoặc nhận dữ liệu đồ thị mới.
- Tái sử dụng `graphNodeCount` / `graphEdgeCount` hoặc cơ chế cập nhật tương đương; không viết cố định 12/18.
- Số liệu phản ánh đồ thị hiện tại, không tiếp tục hiển thị số của dữ liệu trước khi payload mới không hợp lệ. Dùng trạng thái “—” hoặc trạng thái rõ ràng tương đương cho dữ liệu chưa đọc được; giữ luồng báo lỗi hiện có.
- Đề xuất giá trị số 22px, nhãn 13px; hai ô không dùng vạch dọc ngăn cách.
- Nhóm nguồn/đích, thuật toán/chế độ và thao tác phải có phân cấp dễ quét, không lặp nhãn không cần thiết.

### 2.4. Kết quả dưới đồ thị

Sắp thành hai hàng, căn trái:

```text
Đường đi ngắn nhất:  A → C → … → L
Tổng chi phí:       15
```

- Nhãn đường đi: 12 → 13px.
- Chuỗi đường đi: 13 → 14px.
- Giá trị tổng chi phí: 16 → 17px; nằm dưới hàng đường đi.
- Không cộng thêm một lần tăng chữ nữa lên các kích thước đã chốt ở trên.
- Đường đi dài có cách xem đầy đủ, ưu tiên wrap phù hợp và co giãn chiều cao; không chỉ hiển thị dấu “…” mà không có cách đọc phần còn lại.
- Giữ trạng thái chưa có kết quả, không có đường đi, lỗi dữ liệu và kết quả hợp lệ. Chi phí không bị cắt hoặc ép tràn bởi chuỗi đường đi.
- Tôn trọng kiểu dữ liệu chi phí hiện có, gồm giá trị lớn; không thu hẹp về int khi chỉ đổi giao diện.

## 3. Quy tắc thiết kế

| Thành phần | Light mode | Dark mode |
| --- | --- | --- |
| Nền tab | `#E9E9EA` | `#0A0C21` |
| Nền component | `#E6E9EE` | `#0A0C21`, phân biệt bằng viền và tone phụ |
| Foreground chính: chữ/icon | `#5A6399` | `#B6BCD4` |
| Dải thông tin, hàng nhấn hoặc bảng | Đề xuất `#DDE1E8`, đậm hơn nền một tone | Tone tối tương thích, đậm hơn bề mặt chứa; viền nhẹ đủ phân biệt |

- Tăng chữ 1px theo từng vai trò hiện có. Ngoại lệ có chủ đích là số đỉnh/cạnh được phóng lớn theo mục 2.3.
- Tiêu đề trang hiện 24px → 25px; tiêu đề khối 16px → 17px; nhãn trường 12px → 13px; chữ nút hiện 13px → 14px.
- Đối chiếu CSS thực tế trước triển khai; ghi lại nếu baseline khác các giá trị tham chiếu trong kế hoạch.
- Bề mặt phẳng, bo góc mềm, viền mảnh; ưu tiên khoảng trắng và trọng lượng chữ vừa phải.
- Chỉ giữ nội dung cần cho lựa chọn, thao tác, đơn vị hoặc ý nghĩa dữ liệu; giữ accessible text/tooltip cần thiết.
- Hover, selected, focus, disabled và busy phải dễ nhận biết trong cả hai theme.
- Đường đi tối ưu, cạnh thường, mũi tên, trọng số và nhãn đỉnh vẫn phân biệt được trên canvas sau khi bỏ chú giải.
- Nếu nhãn đỉnh/trọng số trên canvas hiện lần lượt 13px/12px, tăng lên 14px/13px; kiểm tra kích thước node/badge và bố trí không cắt chữ.

### Quy tắc chống cắt chữ bắt buộc

- Tính kích thước từ **chữ có dấu tiếng Việt + icon + khoảng cách icon/chữ + padding + viền**.
- Không giữ height32px rồi tăng padding dọc/font khiến vùng chữ thiếu chiều cao. Nút font14px có thể dùng min/pref height40px và padding dọc6px nếu phù hợp.
- Không giải quyết bằng giảm font, bỏ dấu, giấu chữ hoặc đổi thành nút chỉ có icon.
- Kiểm tra cả trạng thái focus có viền dày hơn, nhãn dài như “Mở nhập liệu nâng cao”, “Khôi phục mặc định”, “Mô phỏng từng bước”, và nhãn đang xử lý nếu có.
- Toolbar có thể wrap thành hàng trong cùng khối khi thiếu chỗ, nhưng giữ bố cục cấu hình trái / trực quan phải.
- Kiểm tra computed style của JavaFX; selector mới không được bị style chung ghi đè âm thầm.

## 4. Read Scope

Đọc quy tắc repository áp dụng trước, sau đó khảo sát có mục tiêu:

- `DuongDiNganNhat.md`, `README.md`, `pom.xml`, `client/pom.xml` và hướng dẫn chạy client liên quan.
- `client/src/main/resources/com/algorithmstudio/view/graph.fxml`.
- `client/src/main/resources/com/algorithmstudio/css/screens/graph.css`.
- `client/src/main/java/com/algorithmstudio/controller/GraphController.java`.
- `client/src/main/java/com/algorithmstudio/component/GraphCanvas.java` và helper vẽ đồ thị khi cần.
- `components.css`, `layout.css`, `app.css`, ThemeManager và các theme token để kiểm tra cascade; không mặc định được phép sửa các file này.
- Cơ chế chứa màn hình, cache và viewport trong MainController/main.fxml.
- Test Graph/FXML, lifecycle và điều hướng hiện có, gồm `ClientJavaFxSmokeTest`, `OwnerGraphFxEpochTest` và `OverviewAlgorithmSelectionTest` nếu có.
- `TongQuan.md` chỉ đọc những mục liên quan palette và hành vi điều hướng đã nghiệm thu.

Nguồn đang hoạt động nằm trong module `client`. Root `src/` là mã cũ không thuộc reactor; không tự đồng bộ hai cây nguồn.

## 5. Write Scope và nội dung bị cấm

### Được chỉnh

- `client/src/main/resources/com/algorithmstudio/view/graph.fxml`.
- `client/src/main/resources/com/algorithmstudio/css/screens/graph.css`, với selector giới hạn trong `.graph-workspace` hoặc phạm vi tương đương.
- Phần tối thiểu trong `client/src/main/java/com/algorithmstudio/controller/GraphController.java` để cập nhật số đếm, dọn field/icon của node bị bỏ và xử lý layout/kết quả.
- `client/src/main/java/com/algorithmstudio/component/GraphCanvas.java` hoặc helper trình bày canvas trực tiếp liên quan, **chỉ nếu** cần cho palette, typography hoặc kích thước hiển thị; ghi rõ lý do trong báo cáo.
- Test liên quan trực tiếp trong `client/src/test` để cập nhật contract giao diện và kiểm chứng hành vi thay đổi có ý nghĩa.
- Artifact kiểm tra sinh trong `target/ddnn-01/` hoặc `client/target/`; không commit ảnh/log/build output.

### Không được chỉnh

- `algorithm-core/`, `server/`, `protocol/`, engine, wire contract và database.
- Root `src/`, global theme, cấu hình dependency/build và giao diện các tab khác.
- MainController, AppState, luồng auth/session hoặc điều hướng ngoài phạm vi Graph; nếu phát hiện phụ thuộc bắt buộc, báo Codex đánh giá phạm vi trước khi sửa.
- Không thay cách tính toán, thêm fallback tính local, tự chạy mới hoặc thay ý nghĩa của kết quả server.
- Không sửa test không liên quan chỉ để làm suite pass.
- Không giữ field/node giả hoặc ẩn để lách test. Hiện `graphCost` và `resultCost` cùng nhận chi phí; khi bỏ chip trên, thống nhất vào label kết quả thật và cập nhật getter/test phù hợp, tránh null binding hoặc hai nguồn dữ liệu lệch nhau.
- Không chỉnh tài liệu closeout toàn cục, `DuongDiNganNhat.md` hoặc `TongQuan.md` trong lượt Antigravity. Codex cập nhật trạng thái sau review.
- Không commit/push, xóa hoặc hoàn nguyên thay đổi có sẵn của người dùng.

## 6. Trình tự thực thi bằng Antigravity Task Runner

Một task `DDNN-01`, một conversation mới; các checkpoint dưới đây chạy tuần tự, không tách agent/conversation song song.

### A. Preflight — Codex

- [x] Đọc skill `antigravity-task-runner` hiện hành và quy tắc repository áp dụng.
- [x] Ghi HEAD, `git status --short`, danh sách file đã thay đổi; xác định dirty files thuộc các Phase trước và bảo toàn chúng.
- [x] Lưu snapshot các file sẽ sửa trong `target/ddnn-01/baseline/` để review phần thay đổi của riêng task, vì workspace có thể chưa commit các Phase trước.
- [x] Xác minh module/lệnh chạy và các test Graph hiện có.
- [x] Chạy `agy models`; xác minh model mặc định theo skill là Gemini 3.8 Flash (High), ID dự kiến `gemini-3.8-flash-high`. Nếu người dùng chọn model khác, xác minh và giữ đúng model đó.
- [x] Nếu model không khả dụng, ghi blocker; không tự chuyển model.
- [x] Điền Task Run Manifest trước khi gọi CLI. Chỉ khởi chạy khi người dùng yêu cầu thực thi.

### B. Triển khai — Antigravity

- [x] Khảo sát node/binding và số đếm hiện có; ghi kích thước chữ baseline.
- [x] Bỏ các nội dung ở mục 2.1, dọn tham chiếu liên quan.
- [x] Chuyển số đỉnh/cạnh vào cấu hình, cập nhật từ dữ liệu hiện tại và xử lý payload không đọc được.
- [x] Cân chiều cao hai khối, giữ bố cục và các thao tác hiện có; xử lý toolbar/viewport khi thiếu chỗ.
- [x] Đổi kết quả sang hai hàng, bảo toàn dữ liệu và khả năng xem đường đi dài.
- [x] Áp dụng palette, font +1px và kích thước control đủ cho chữ; giữ canvas rõ ràng.
- [x] Chạy check liên quan, render ảnh và báo cáo bằng chứng thật; không tự đánh dấu task đã review.

### C. Review và nghiệm thu — Codex

- [x] Review diff từng file so với snapshot, kiểm tra không mất thay đổi có sẵn và không vượt Write Scope.
- [x] Kiểm tra cập nhật số đếm qua nhập/nạp/reset/response, trạng thái lỗi và chi phí lớn.
- [x] Kiểm tra getter/test sau khi bỏ chip; không chấp nhận node ẩn hoặc binding giả.
- [x] Xác minh các chức năng và contract điều hướng/cache từ Tổng quan vẫn đúng.
- [x] Đo computed font/color, vùng chữ so với content box và kiểm tra ảnh ở các theme/kích thước.
- [x] Kiểm tra đúng chiều cao/thẳng hàng của hai khối sau khi layout ổn định; không chỉ so tên ảnh.
- [x] Nếu có finding, gửi `[REFACTOR_PROMPT]` trong cùng conversation, giữ model và phạm vi; nêu file, lỗi và cách xác minh.
- [x] Áp dụng giới hạn hai vòng thất bại cùng vấn đề theo skill; không tự chuyển model hoặc đóng task thiếu bằng chứng.
- [x] Chỉ Codex đánh dấu `complete — reviewed` khi đạt tiêu chí. Thiếu bằng chứng thì ghi rõ hạn chế và để `needs deeper review`.

## 7. Kế hoạch xác minh

### Build và test

Lệnh từ root; dùng Maven wrapper/configuration có sẵn, không thay build config để làm check pass:

```powershell
.\mvn.cmd -pl client -am -DskipTests package
.\mvn.cmd -pl client "-Dtest=ClientJavaFxSmokeTest,OwnerGraphFxEpochTest,OverviewAlgorithmSelectionTest" test
```

- Xác minh tên test tồn tại trước khi chạy; bổ sung test Graph trực tiếp liên quan nếu cần. Không dùng tùy chọn bỏ qua việc không tìm thấy test để che lỗi chọn sai suite.
- Sau khi kiểm tra tập trung đạt, chạy `.\mvn.cmd -pl client test` một lần để bắt hồi quy phần client dùng chung. Không lặp suite rộng nếu không có thay đổi/lỗi mới cần xác minh.
- Chỉ thêm test có ý nghĩa cho số đếm động, trạng thái kết quả, dữ liệu không hợp lệ hoặc contract đã thay đổi. Không thêm test chỉ so khớp literal CSS/FXML.
- Báo riêng lỗi môi trường, lỗi test và check chưa chạy; không suy ra pass từ exit code đơn lẻ.

### Ma trận hành vi

| Trường hợp | Kết quả cần đạt |
| --- | --- |
| Mở từ Tổng quan với Dijkstra/A* lần đầu và khi cache | Đúng thuật toán, không tự submit phân tích do thay đổi giao diện |
| Nhập/nạp một đồ thị khác | Số đỉnh/cạnh mới đúng, không giữ số đếm cũ |
| Khôi phục mặc định | Dữ liệu, số đếm, tham số và kết quả tuân theo hành vi hiện có |
| Phân tích hợp lệ | Đường đi, chi phí và canvas đồng bộ |
| Không có đường đi | Hiển thị trạng thái rõ; không giữ kết quả thành công trước đó |
| Payload không hợp lệ | Luồng lỗi hiện có hoạt động, số đếm không gây hiểu nhầm |
| Đường đi dài / chi phí lớn | Xem được toàn bộ, không cắt chữ hoặc làm tràn layout |
| Xuất PNG và mô phỏng | Tiếp tục hoạt động, không mất tham chiếu sau khi dọn node |
| Đổi theme / resize / điều hướng lại | Màu, layout và trạng thái đúng, không rò listener mới |

### Kiểm tra trực quan và kích thước

- 1366×900 và kích thước tối thiểu ứng dụng 1000×680; kiểm tra sidebar thu gọn và mở rộng.
- Cả sáng và tối; thao tác được bằng bàn phím, focus rõ.
- Kiểm tra với đường đi dài, nhãn trường/nút tiếng Việt có dấu, trạng thái busy và phần viewport còn lại sau khi xuống hàng kết quả.
- Đo chữ thực tế của JavaFX so với vùng chứa sau trừ padding/viền; đo cả chiều dọc và ngang kèm icon.
- Render sau khi layout/pulse ổn định; ghi kích thước ảnh thật. Không ép trạng thái layout bằng helper rồi coi đó là bằng chứng tự thích ứng.
- Lưu ảnh tổng thể sáng/tối/compact và ảnh hoặc dữ liệu đo thể hiện hai khối thẳng hàng trong `target/ddnn-01/` hoặc `client/target/`.
- Có thể dùng fixture JavaFX/FXML thật để review mà không đăng nhập. Phân biệt rõ fixture UI với kiểm chứng RPC thực tế; không đưa bypass vào production.
- Không tự khởi động lại phiên client người dùng đang mở nếu có nguy cơ mất dữ liệu nhập. Kiểm tra không cần thao tác điều khiển máy thì ưu tiên render/audit độc lập.

## 8. Tiêu chí nghiệm thu

- [x] Không còn ba chip trên phải, chú giải cạnh/đường đi, notice box và dòng metadata dưới kết quả.
- [x] Bố cục cấu hình trái / trực quan phải được giữ; hai khối bằng chiều cao, thẳng mép, cuộn hợp lý khi thiếu chỗ.
- [x] Hai ô Đỉnh/Cạnh hiển thị nổi bật, dữ liệu động chính xác và không chứa chữ JSON.
- [x] Đường đi và tổng chi phí nằm hai hàng đúng thứ tự, tăng chữ đúng một lần và đọc được dữ liệu dài/lớn.
- [x] Nền tab và component đúng palette sáng/tối; chỉ ảnh hưởng Graph trong phạm vi Phase.
- [x] Canvas còn phân biệt rõ đỉnh/cạnh/trọng số/đường đi được chọn.
- [x] Không cắt chữ tiếng Việt do padding, icon hoặc viền; toolbar không che nút ở cửa sổ tối thiểu.
- [x] Nhập liệu, phân tích, reset, xuất PNG, mô phỏng, cache và điều hướng từ Tổng quan hoạt động đúng.
- [x] Build, test phù hợp và kiểm tra ảnh/measurement đạt; mọi hạn chế được ghi trung thực.
- [x] Diff đúng phạm vi; bảo toàn thay đổi có sẵn; không có node giả để lách test hoặc thay đổi thuật toán/RPC.

## 9. Prompt giao việc cho Antigravity

```text
Thực hiện task DDNN-01 trong D:\AlgoVisual theo DuongDiNganNhat.md.
Người dùng đã yêu cầu thực hiện bằng Antigravity Task Runner.
Đọc quy tắc repository áp dụng và toàn bộ DuongDiNganNhat.md trước khi sửa.
Tuân thủ Read Scope, Write Scope, nội dung bị cấm và tiêu chí nghiệm thu.
Giữ bố cục cấu hình trái / trực quan phải; cân chiều cao hai khối, không chia đều chiều rộng.
Bỏ nội dung thừa, chuyển số đếm thật vào cấu hình, dời chi phí xuống dưới đường đi,
áp dụng palette/font và giải quyết tận gốc clipping chữ tiếng Việt.
Giữ logic thuật toán, RPC, lifecycle và contract mở từ Tổng quan hiện có.
Không giữ node/binding giả để lách test sau khi bỏ chip; cập nhật getter/test theo control thật.
Bảo toàn dirty files thuộc các Phase trước; review baseline snapshot trước khi sửa.
Không sửa global theme, root src, backend/core/protocol, build config hoặc các tab khác.
Chỉ chỉnh GraphCanvas/helper trình bày nếu thực sự cần và giải thích trong báo cáo.
Giữ line ending ổn định, không tạo CRCRLF hoặc diff định dạng toàn file.
Không commit/push, không sửa tài liệu closeout hoặc tự đánh dấu task đã review.
Không hỏi xác nhận thường lệ; tiếp tục trong phạm vi đã giao và báo blocker thật nếu có.
Chạy check liên quan, render ảnh thật và báo rõ giới hạn; không nhận vơ check chưa chạy.
Kết thúc bằng: kết quả, file thay đổi, hành vi đã thực hiện, lệnh/check và pass/fail,
đường dẫn ảnh/measurement, finding còn lại và điểm Codex cần review. Sau báo cáo thì dừng.
```

Khi thực thi: xác minh model bằng `agy models`, mở conversation mới, truyền model rõ ràng mỗi lần gọi. Chỉ dùng `--continue` hoặc resume ID cho refactor/follow-up của chính DDNN-01; không tái sử dụng conversation các task Tổng quan đã đóng.

## 10. Task Run Manifest và closeout

| Task | Trạng thái | Executor | Conversation | Model | Vòng refactor | Kết quả / bằng chứng |
| --- | --- | --- | --- | --- | --- | --- |
| DDNN-01 | complete — reviewed | Antigravity; Codex review | fa3044f6-4f58-4d0d-855b-b775626a6eae | gemini-3.8-flash-high, đã xác minh | 1 | HEAD eb7e08c0b1d73143ab7ee4c830093960ead7b3da; snapshot target/ddnn-01/baseline; dirty work các Phase trước được giữ nguyên |

Codex ghi audit sau review: baseline/snapshot, file thực sự sửa, kết quả từng check, ảnh/measurement, finding, hạn chế và kết luận `pass / needs refactor / blocked / needs deeper review`. Chỉ cập nhật tài liệu task liên quan; không tự sửa lịch sử các task đã đóng.

Nếu hết quota, lưu checkpoint gồm task, workspace, conversation, model, check đã chạy, finding còn lại, bước tiếp theo và bằng chứng quota/reset rồi dừng. Chỉ tiếp tục khi người dùng yêu cầu; không tự tạo lịch kiểm tra hoặc tự chuyển model.

Nếu người dùng phát hiện lỗi sau closeout, tạo follow-up mới như `DDNN-01-FIX1`, liên kết về task gốc và nêu rõ defect, phạm vi, verification, tiêu chí nghiệm thu; không viết lại lịch sử nghiệm thu cũ.


## 11. Biên bản nghiệm thu DDNN-01 — 2026-10-17

**Kết luận: PASS.** Triển khai bằng Antigravity, một vòng refactor theo finding của Codex. CLI từng hết thời gian chờ và bị chờ sau báo cáo; đã tiếp tục cùng conversation/model, không mở task trùng, không coi timeout là hết quota.

### Thay đổi đã nghiệm thu

- Bỏ ba chip, legend, notice và metadata; dọn binding/icon/CSS liên quan, không giữ node giả.
- Đỉnh/Cạnh là hai ô số lớn 22px trong cấu hình, cập nhật thật khi nhập/nạp/reset/response và về “—” khi payload không đọc được.
- Giữ cấu hình trái/trực quan phải; hai khối cùng chiều cao. Inspector cuộn khi cửa sổ thấp, toolbar xuống hàng khi vùng trực quan hẹp.
- Đường đi wrap và có tooltip cập nhật; chi phí xuống hàng dưới, kiểu long từ solveResult được bảo toàn. Tooltip được thay thế/clear khi reset/nạp, không tích lũy handler.
- Palette, font +1px, nút đủ chỗ cho tiếng Việt; canvas co theo viewport, cạnh/đỉnh được chọn vẫn phân biệt được.
- Bảo toàn điều hướng/cache từ Tổng quan, RPC và lifecycle. Không thay engine hoặc giao thức.

### Phạm vi file cuối

- Production: `graph.fxml`, `graph.css`, `GraphController.java`, `GraphCanvas.java` trong client.
- GraphCanvas chỉ đổi phần trình bày: min-size, scale/clip viewport và kích thước badge; không đổi thuật toán hình học/tính đường đi.
- Test cũ cập nhật field chi phí thật: `ClientJavaFxSmokeTest`, `OwnerGraphFxEpochTest`, `ClientDelayedResponseAndLifecycleTest`; runner nhập liệu kiểm tra hai label Đỉnh/Cạnh thay summary đã bỏ.
- Thêm `GraphVisualCaptureTest` cho số đếm, trạng thái kết quả và render/measurement. Codex chỉnh câu kết luận trong artifact để chỉ mô tả những assertion đã thực hiện.
- Snapshot so sánh: `target/ddnn-01/baseline/`. Các thay đổi Tổng quan có sẵn được bảo toàn; không sửa MainController/AppState/global theme/backend/build trong task này.

### Review và bằng chứng

| Check | Kết quả / bằng chứng |
| --- | --- |
| Build `.\mvn.cmd -pl client -am -DskipTests package` | BUILD SUCCESS; `target/ddnn-01/build.log` |
| Test tập trung Graph/FXML/navigation | 13 test đạt theo báo cáo runner; được chạy lại trong suite cuối |
| Client suite trong lượt refactor | Một lỗi timing/saturation của `ClientInputValidationResponsivenessTest`; không coi lượt đó là full pass |
| Recheck validation riêng | 4/4 đạt; `target/ddnn-01/input-recheck.log` |
| Codex `.\mvn.cmd -pl client test` cuối | 94 test, 0 failure/error/skip; BUILD SUCCESS; `target/ddnn-01/client-final-tests.log` |
| Audit layout/controls độc lập | Sáng/tối, 1366→1000→1366: panel top/bottom bằng nhau; chiều cao713px/493px; nút đủ vùng chữ sau trừ insets và cộng icon/gap; toolbar nằm trong viewport |
| Audit chi phí long | `9876543210` từ solveResult hiển thị nguyên vẹn, không thu hẹp int; `target/ddnn-01/owner-audit.log` |
| Diff/whitespace | Review so snapshot, không có file ngoài scope mới; `git diff --check` đạt |

Vòng review đầu đã phát hiện và yêu cầu sửa: ảnh compact cắt bên phải, toolbar quá muộn mới wrap, fixture chụp khi busy, màu control/kết quả chưa đúng, số đo clipping chưa trừ padding/icon, tooltip cũ. Sau sửa, Codex xem ảnh và đo lại độc lập bằng `target/ddnn-01/OwnerGraphAudit.java`.

Ảnh kết quả ổn định:

- `target/ddnn-01/screenshots/01_graph_desktop_light_1366x900.png`.
- `target/ddnn-01/screenshots/02_graph_desktop_dark_1366x900.png`.
- `target/ddnn-01/screenshots/03_graph_compact_sidebar_expanded_1000x680.png`.
- `target/ddnn-01/screenshots/04_graph_long_path_state_1366x900.png`.
- `target/ddnn-01/screenshots/05_graph_no_path_state_1366x900.png`.
- Audit riêng: `target/ddnn-01/owner-light-1366.png`, `owner-light-1000.png`, `owner-dark-1366.png`, `owner-dark-1000.png`.

### Giới hạn kiểm chứng

- Kiểm tra giao diện bằng FXML/controller thật và fixture kết quả, không đăng nhập GUI hay thao tác điều khiển máy, không khởi động lại client đang mở của người dùng.
- Xuất PNG và mô phỏng giữ handler và luồng hiện có, được review code; không thực hiện lưu file qua dialog hoặc chạy mô phỏng có phiên đăng nhập thủ công trong lượt này.
- Canvas thu nhỏ toàn bộ theo viewport; ở kích thước nhỏ, nhãn đỉnh dài có tooltip để đọc đầy đủ. Đường đi trong kết quả có wrap/tooltip.
- Adapter legacy `GraphResponse.fromSolveResult` có giới hạn int riêng; task không sửa protocol. UI lấy long từ solveResult khi có và audit long đã đạt. Không dùng giới hạn adapter này để thu hẹp dữ liệu UI.
- Không commit/push. Không có finding nghiêm trọng còn mở trong phạm vi giao diện đã giao.
