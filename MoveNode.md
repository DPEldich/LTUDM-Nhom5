# MoveNode — Kế hoạch kéo thả đỉnh và đồng nhất bố trí đồ thị

Ngày lập: 2026-10-19 (Asia/Saigon).
Trạng thái: REVIEWED/DONE — MN-01 đến MN-04 đã triển khai qua Antigravity và được Codex/Lien review ngày 2026-10-19. Reactor đạt 646 test; bằng chứng và giới hạn kiểm thử tại `docs/move-node/QA.md`, audit tại `docs/move-node/EXECUTION.md`.
Workspace: `D:\AlgoVisual`.

## 1. Mục tiêu và phạm vi

Ở tab **Đường đi ngắn nhất**, người dùng kéo thả các đỉnh trong **Trực quan đồ thị**, với khoảng cách tối thiểu giữa các đỉnh và giới hạn di chuyển bên trong vùng vẽ.

**Mô phỏng từng bước phải dùng đúng bố trí sau khi kéo ở Trực quan đồ thị**, nhưng chỉ cho xem, không cho kéo thả hoặc chỉnh vị trí. Toàn bộ chức năng mô phỏng hiện có được giữ nguyên: trace, play/pause, tiến/lùi, tốc độ, reset bước, bảng trạng thái và giải thích.

Đồng nhất nghĩa là cùng tọa độ logic, tỷ lệ, vị trí tương đối, cách đi cạnh và nhãn trọng số; không yêu cầu cùng số pixel vì hai viewport có kích thước khác nhau. Màu và nhấn mạnh trong mô phỏng vẫn phụ thuộc frame đang xem.

Chỉ thay đổi trình bày phía client. Không thay đổi topology, trọng số, heuristic A*, kết quả thuật toán, RPC, dữ liệu lưu server hoặc schema database. Không thêm lưu bố trí qua lần khởi động ứng dụng trong phase này.

## 2. Cơ sở mã nguồn đã khảo sát

- `README.md`: reactor hiện hành gồm protocol, algorithm-core, server, client. Root `src/` là mã cũ, không thuộc reactor.
- `client/src/main/java/com/algorithmstudio/component/GraphCanvas.java`: hiện tính lại vị trí mỗi lần render; dùng không gian tham chiếu 1180 × 580, Group có Scale và căn giữa; có clip vùng vẽ.
- `client/src/main/java/com/algorithmstudio/component/GraphGeometryHelper.java`: bán kính đỉnh 22; bố trí demo A–L hoặc ellipse tổng quát; hình học cạnh, cạnh song song, mũi tên và self-loop dùng chung.
- `client/src/main/java/com/algorithmstudio/component/GraphReplayCanvas.java`: hiện tự tính bố trí khi init; cần kiểm tra cả đường resize/layout trước khi sửa.
- `client/src/main/java/com/algorithmstudio/controller/GraphController.java`: mở modal tại `handleOpenSimulation`, tạo snapshot tham số và gọi `startSimulation`.
- `client/src/main/java/com/algorithmstudio/controller/GraphSimulationModalController.java`: nhận snapshot, lấy trace bất đồng bộ rồi init replay canvas.
- `protocol/src/main/java/com/algorithmstudio/service/graph/GraphSimulationSnapshot.java`: snapshot tham số hiện thuộc protocol; không đưa trạng thái bố trí UI vào lớp này.
- Test hiện hành cần tham khảo: `GraphGeometryOwnerRunner`, `GraphSimulationLifecycleOwnerRunner`, `GraphSimulationUiRunner`, `controller/GraphVisualCaptureTest`, `controller/OwnerGraphFxEpochTest` trong module client.

Đây là cơ sở kế hoạch, không phải cam kết tên API mới. Khi coding phải đọc lại mã hiện tại và mọi AGENTS.md áp dụng, tránh dùng giả định từ snapshot cũ.

## 3. Hành vi cần đạt

### 3.1 Kéo thả tại đồ thị chính

- Chỉ chuột trái trên đỉnh bắt đầu kéo. Giữ offset điểm nhấn để đỉnh không nhảy về tâm chuột.
- Đổi cursor để nhận biết có thể kéo/đang kéo; không thêm hiệu ứng làm mất màu đánh dấu đường đi.
- Đổi tọa độ scene về tọa độ logic bằng phép biến đổi ngược thực tế của content group; không chia thủ công chỉ theo một hệ số scale.
- Cạnh, nhãn trọng số, self-loop và mũi tên cập nhật ngay khi đỉnh di chuyển.
- Các đỉnh khác đứng yên. Thả chuột hoặc mất tương tác phải kết thúc drag sạch sẽ, không để trạng thái kéo bị kẹt.
- Không dựng lại toàn bộ node scene graph trong mỗi mouse event: giữ node đang nhận gesture và cập nhật hình học liên quan.

### 3.2 Khoảng cách tối thiểu

- Mặc định đề xuất cho triển khai: bán kính `R = 22`, khoảng hở giữa hai viền `G = 16`, khoảng cách tâm tối thiểu `D = 2R + G = 60` đơn vị logic.
- Các giá trị là hằng có tên rõ ràng; khoảng hở co giãn cùng toàn bộ đồ thị.
- Mọi vị trí được chấp nhận phải thỏa `distance(centerA, centerB) >= D`, có epsilon nhỏ được giải thích và kiểm thử.
- Khi gặp đỉnh khác, dừng tại vị trí hợp lệ gần nhất dọc đường di chuyển; không tự đẩy các đỉnh khác.
- Kiểm tra va chạm liên tục trên đoạn từ vị trí hợp lệ cũ đến ứng viên mới, không chỉ kiểm tra điểm cuối. Kéo nhanh không được xuyên qua vùng cấm của đỉnh khác.
- Bố trí ban đầu cũng phải hợp lệ. Giữ bố trí demo nếu đã hợp lệ; ellipse dày có thể cần thuật toán bố trí thay thế ổn định.
- Nếu số đỉnh vượt sức chứa của không gian logic chuẩn, dùng không gian logic lớn hơn được fit đồng đều vào viewport, thay vì âm thầm giảm D hoặc để chồng lấn. Tính kích thước từ dữ liệu; kiểm thử mật độ cao và ghi rõ giới hạn khả năng đọc. Không thêm giới hạn dữ liệu mới trong backend.

### 3.3 Biên và responsive

- Toàn bộ hình tròn, kể cả viền, nằm trong vùng vẽ; khoảng đệm biên mặc định 8 đơn vị logic ngoài bán kính/viền.
- Chặn tọa độ tâm theo bán kính và padding trước khi chấp nhận di chuyển; clip chỉ là lớp bảo vệ cuối, không thay thế kiểm tra biên.
- Fit đồng đều theo cả hai chiều và căn giữa; không ép scale tối thiểu khiến đỉnh tràn ở viewport quá nhỏ.
- Resize thay đổi phép hiển thị, không tự tính lại vị trí logic đã kéo; không méo tỷ lệ hoặc làm mất khoảng cách logic.
- Rà soát phần nhô ra của self-loop, badge và arrow gần biên. Ưu tiên giữ toàn bộ hình học nhìn thấy bằng padding/đổi hướng loop phù hợp; mọi điều chỉnh phải dùng chung cho hai canvas.
- Biên phase này ràng buộc đỉnh; không bổ sung thuật toán tránh mọi giao cắt cạnh hoặc mọi va chạm nhãn.

### 3.4 Vòng đời bố trí

| Sự kiện | Bố trí |
| --- | --- |
| Kéo/thả | Cập nhật trong bộ nhớ phía client |
| Resize, đổi theme | Giữ tọa độ logic |
| Phân tích lại cùng dữ liệu, đổi nguồn/đích/thuật toán/chế độ | Giữ bố trí nếu tập đỉnh tương thích |
| Nạp/commit dữ liệu đồ thị mới, kể cả trùng tên đỉnh | Tạo bố trí mới theo revision dữ liệu |
| Hủy hộp nhập dữ liệu | Giữ bố trí cũ |
| Khôi phục mặc định ở màn hình chính | Xóa tùy chỉnh, dựng lại bố trí mặc định |
| Mở mô phỏng | Chụp bố trí hiện tại trên FX thread |
| Tiến/lùi/play/reset bước/resize mô phỏng | Giữ bố trí snapshot |
| Đóng rồi mở lại mô phỏng | Nhận snapshot mới nhất từ đồ thị chính |
| Xuất PNG | Xuất bố trí đang hiển thị |

Phân biệt revision dữ liệu và tham số truy vấn; không dùng duy nhất tập tên đỉnh làm danh tính đồ thị. Kết quả async cũ không được ghi đè bố trí của revision mới. Nếu dữ liệu đã commit nhưng canvas đang hiển thị revision cũ, dựng bố trí hợp lệ cho revision mới trước khi mở mô phỏng; không ghép nhầm bố trí cũ với trace mới.

## 4. Thiết kế triển khai đề xuất

1. Tạo model bố trí **thuộc client**: ánh xạ vertex ID sang điểm bất biến, kích thước không gian logic và revision. Dùng defensive copy sâu, không chia sẻ `double[]` mutable.
2. Tách phép kiểm tra biên/va chạm/bố trí ban đầu khỏi JavaFX để unit test độc lập. Tên gợi ý: `GraphLayoutSnapshot`, `GraphNodeMovePolicy`; được điều chỉnh theo convention dự án.
3. `GraphCanvas` giữ layout hiện tại độc lập với solve result, cache node/edge views; render kết quả chỉ cập nhật dữ liệu và style khi layout còn tương thích.
4. Cả hai canvas dùng chung cách tính geometry và phép fit từ cùng layout logic. Rà soát lại cache hình học khi resize; không quay về `computeNodePositions` trong replay sau khi đã nhận snapshot.
5. Bổ sung đường truyền layout client-only, ví dụ overload `startSimulation(parametersSnapshot, layoutSnapshot)`, đồng thời giữ API cũ cho call site/test cần thiết. Không sửa DTO/wire chỉ để truyền tọa độ giữa hai controller trong cùng process.
6. Modal giữ snapshot theo từng session/epoch. Callback trace cũ không được dùng layout phiên khác; retry cùng session giữ layout đã chụp. Snapshot thiếu hoặc không tương thích phải được xử lý có chủ đích, không ghép từng phần tùy tiện.
7. `GraphReplayCanvas` chỉ render layout được truyền vào; không cài handler kéo, không dùng lại listener mutable từ canvas chính. Style theo trace vẫn cập nhật bình thường.

## 5. Queue coding cho Antigravity

Chạy tuần tự; mỗi task một conversation mới. Task sau chỉ mở sau khi Codex/Lien review và đóng task trước. Toàn phase chỉ hoàn tất khi kiểm thử đồng nhất hai canvas đạt.

| Task | Nội dung | Phụ thuộc | Trạng thái |
| --- | --- | --- | --- |
| MN-01 | Model layout, bố trí hợp lệ, chính sách biên và va chạm, unit test | Không | reviewed |
| MN-02 | Drag ở GraphCanvas, cache hình học, persistence/reset/revision, PNG | MN-01 reviewed | reviewed |
| MN-03 | Truyền snapshot vào mô phỏng, render đồng nhất và chỉ xem | MN-02 reviewed | reviewed |
| MN-04 | Kiểm thử tích hợp, hồi quy mô phỏng, visual QA và bàn giao | MN-03 reviewed | reviewed |

### Read Scope chung

`MoveNode.md`, `README.md`, `pom.xml`, `client/pom.xml`, AGENTS.md áp dụng nếu có; các component/controller/test nêu tại mục 2; CSS/FXML đồ thị liên quan; protocol model và replay session để hiểu contract (read-only).

### Write Scope theo task

- MN-01: model/helper mới phục vụ layout ở `client/src/main/java/com/algorithmstudio/component/`; `GraphGeometryHelper.java` khi cần; test tương ứng trong `client/src/test/java/`.
- MN-02: `GraphCanvas.java`, `GraphController.java`, helper/layout của MN-01, test tương ứng; chỉ CSS đồ thị đang dùng nếu cần cursor/style drag. Ghi chính xác đường dẫn CSS trong manifest trước khi chạy.
- MN-03: `GraphController.java`, `GraphSimulationModalController.java`, `GraphReplayCanvas.java`, layout/helper phía client và test liên quan.
- MN-04: test đồ thị liên quan trong client và bằng chứng/báo cáo mới dưới `docs/move-node/`. Sửa production khi cần phải chỉ rõ file trong manifest và review lại task bị ảnh hưởng.

Forbidden: root `src/`, production code của `protocol/`, `algorithm-core/`, `server/`; config, keys, secrets, database/migrations; pom/dependency/lock files nếu chưa chứng minh cần thiết; màn hình CPU và tính năng khác. Không sửa global TODO/CHANGELOG/matrix/flow hoặc đánh dấu hoàn tất thay owner. Không commit, push, deploy, cài thêm công cụ hoặc dọn file không liên quan trong task này.

## 6. Quy trình dùng skill antigravity-task-runner khi coding sau này

Skill tham chiếu: `C:/Users/THANH NHAN/.codex/skills/antigravity-task-runner/SKILL.md`.
Phần dưới lưu quy trình bàn giao đã áp dụng khi người dùng yêu cầu thực thi. Các lần chạy thực tế và kết quả nằm trong audit; không tự khởi chạy lại khi chỉ đọc kế hoạch.

Trước mỗi đợt thực thi:

1. Đọc lại skill và quy tắc repository hiện hành; kiểm tra task/dependency và baseline `HEAD`, `git status --short`, `git diff --name-only`. Không làm sạch thay đổi có sẵn của người dùng.
2. Tạo manifest có task, executor, model, read/write scope chính xác, forbidden files, dependency, baseline và trạng thái. Không chạy nhiều conversation song song.
3. Kiểm tra CLI và `agy models`. Theo skill hiện tại, default là Gemini 3.8 Flash (High), ID tham chiếu `gemini-3.8-flash-high`; phải xác nhận ID thực tế trước khi chạy. Nếu thiếu model thì báo blocker, không tự đổi model. Lựa chọn rõ ràng của người dùng được ưu tiên.
4. Một conversation mới cho task mới; continuation/refactor chỉ dùng cho task đang làm, luôn truyền model rõ ràng. Dùng flags/timeout theo skill hiện hành và môi trường thực tế; lưu conversation ID. Nếu print timeout, kiểm tra tiến trình/diff trước khi chạy lại để tránh hai executor cùng ghi.
5. Antigravity triển khai và báo bằng chứng; Codex/Lien tự kiểm tra diff, scope, runtime path và chạy kiểm thử phù hợp. Exit code CLI không phải bằng chứng nghiệm thu.
6. Nếu có lỗi review, gửi `[REFACTOR_PROMPT]` trong cùng conversation, nêu file, lỗi, yêu cầu sửa, verification và forbidden scope. Sau hai vòng thất bại cùng lỗi cốt lõi thì dừng báo blocker theo skill; không tự chuyển model.
7. Chỉ owner đóng task và mở task tiếp theo sau review đạt. Nếu quota thực sự cạn, ghi checkpoint, dừng và chờ người dùng yêu cầu tiếp tục; không tạo lịch tự chạy lại.

### Prompt mẫu cho từng task

```text
Triển khai task <MN-0N> tại D:\AlgoVisual theo MoveNode.md.
Người dùng yêu cầu dùng Antigravity cho đợt coding này.
Đọc quy tắc repository áp dụng và các mục liên quan của MoveNode.md trước khi sửa.
Task: <mục tiêu cụ thể và dependency đã được owner xác nhận>.
Read Scope: <danh sách đường dẫn đã kiểm tra>.
Write Scope: <danh sách chính xác cho task này, gồm test>.
Forbidden files/actions: <theo kế hoạch và manifest>.
Required behavior: <trích đủ tiêu chí áp dụng, đặc biệt invariant khoảng cách,
biên, revision, snapshot và mô phỏng chỉ xem khi task liên quan>.
Verification: <lệnh kiểm thử đã xác nhận + kịch bản UI cần có bằng chứng>.
Không sửa root src/, protocol/backend hoặc đánh dấu task/global roadmap hoàn tất.
Không hỏi xác nhận cho lựa chọn kỹ thuật thường lệ trong scope;
báo blocker nếu thiếu dữ liệu thật sự, cần mở rộng scope hoặc thay đổi yêu cầu sản phẩm.
Báo cáo: file thay đổi; hành vi đạt; lệnh kiểm thử và kết quả thật;
bằng chứng UI; hạn chế còn lại; không tuyên bố pass nếu chưa kiểm chứng.
```

## 7. Kiểm thử và tiêu chí nghiệm thu

### Kiểm thử tự động

- Unit: khoảng cách đúng/ngay dưới/ngay trên D; trùng tâm; bốn cạnh/góc; clamp kết hợp va chạm; đoạn kéo xuyên đỉnh; nhiều vật cản; dữ liệu rỗng/một đỉnh và dữ liệu dày; snapshot không bị sửa gián tiếp.
- JavaFX: giữ offset lúc nhấn; chuyển scene → logic dưới scale/translate; release ngoài canvas; resize; giữ layout khi render lại; reset; đổi revision; callback async cũ.
- Geometry: cạnh thường/có hướng/song song/ngược chiều/self-loop; nhãn và arrow theo đỉnh; highlight vẫn đúng edge ID.
- Replay: cùng tọa độ logic với đồ thị chính; resize/frame/reset bước không đổi layout; đóng/mở nhận layout mới; drag trong replay không đổi tọa độ; trace lỗi/retry và callback session cũ không làm lẫn snapshot.
- PNG: ảnh xuất dùng vị trí mới và không bị clipping đỉnh.

Lệnh nền tảng từ root (PowerShell):

```powershell
.\mvn.cmd -pl client -am test
```

Khi phát triển dùng test có mục tiêu theo cấu hình Surefire thực tế; khi nghiệm thu chạy lệnh trên và đối chiếu report trong `target/surefire-reports`. Các lớp `*Runner` cần xác minh cách chạy hiện có, không mặc định chúng được Surefire phát hiện. Ghi số test pass/fail/skip thực tế; không tái sử dụng số test từ README. Nếu môi trường không chạy được JavaFX, ghi rõ phần chưa kiểm chứng và chưa đóng nghiệm thu UI.

### Visual QA bắt buộc

1. Demo A–L: kéo một đỉnh, chạm đỉnh khác, kéo nhanh xuyên vật cản, kéo sát bốn cạnh và góc.
2. Mở mô phỏng sau kéo: so sánh bố trí, nhãn/cạnh; thử kéo trong modal và xác nhận không có thay đổi.
3. Play/pause/next/prev/reset bước, đổi tốc độ; bố trí cố định, trạng thái vẫn đổi đúng trace.
4. Đóng modal, kéo tiếp ở màn hình chính, mở lại; bố trí mới được cập nhật.
5. Resize màn hình chính và modal ở kích thước desktop/compact mà ứng dụng hỗ trợ; theme sáng/tối; dữ liệu tên dài, cạnh song song/self-loop và đồ thị dày.
6. Phân tích lại giữ vị trí; nạp dữ liệu mới và khôi phục mặc định reset đúng; xuất PNG đúng bố trí.

Lưu ảnh đối chiếu và báo cáo dưới `docs/move-node/` khi coding MN-04. Không đánh dấu checkbox nghiệm thu từ kế hoạch trước khi có bằng chứng.

## 8. Bàn giao và điều kiện đóng phase

- [x] MN-01 đã owner review, unit test đạt.
- [x] MN-02 đã owner review, drag/biên/khoảng cách/vòng đời đạt.
- [x] MN-03 đã owner review, mô phỏng đồng nhất và chỉ xem đạt.
- [x] MN-04 có kiểm thử hồi quy và ảnh QA đối chiếu.
- [x] Diff chỉ nằm trong scope; không sửa mã legacy hoặc wire/backend.
- [x] Có audit ngắn: task, conversation ID, model, số vòng refactor, file, lệnh test/kết quả, bằng chứng và hạn chế.
- [x] Codex/Lien kiểm tra cuối rồi mới chuyển trạng thái phase sang REVIEWED/DONE.

Nếu phát hiện lỗi sau khi đã đóng, tạo task `MN-0N-FIX1` liên kết task gốc, ghi lỗi và kiểm thử tái hiện; không sửa lịch sử nghiệm thu để che lỗi.
