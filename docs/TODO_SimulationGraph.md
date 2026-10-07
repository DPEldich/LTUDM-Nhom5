# TODO_SimulationGraph — Minh họa từng bước Dijkstra và A*

Ngày lập: 2026-10-06. Chủ sở hữu: Anh An. Người triển khai và review: Codex.

## 1. Mục tiêu, phạm vi đã thống nhất và trạng thái

**Trạng thái: DONE — SIM-GRAPH-01→05 và 02-FIX1 đã owner review PASS_WITH_LIMITATIONS, đóng 2026-10-07.** Task minh họa CPU đã đóng; không mở lại lịch sử task CPU.

- [x] **SIM-GRAPH — Sản phẩm:** Dijkstra và A* chạy thật, có popup minh họa quá trình tìm đường trên đồ thị có hướng/vô hướng, phát lại từng bước và kết quả nhất quán với màn Graph.

Anh An đã đồng ý hướng triển khai và giới hạn **kiểm thử/review ở mức medium trở xuống**: đồ thị vừa, đủ chạy demo đồ án. Không yêu cầu stress test đồ thị lớn, hàng nghìn đỉnh/cạnh, benchmark dài hoặc số lượng assertions lớn như task CPU. Giảm quy mô kiểm tra, vẫn kiểm tra các điều kiện cần để thuật toán và vòng đời popup đúng.

Thực hiện tuần tự **SIM-GRAPH-01 → 02 → 03 → 04 → 05**. Mỗi giai đoạn có diff, bằng chứng kiểm tra tương ứng và ghi chú hạn chế trước khi chuyển sang phần phụ thuộc. Chỉ đánh dấu `[x]` khi đạt tiêu chí nghiệm thu. Codex mặc định thực hiện trực tiếp; nếu Anh An yêu cầu Antigravity thì đọc skill hiện hành, giữ triển khai tuần tự và owner review của Codex. Không mặc định coi tài liệu này là yêu cầu tạo agent, commit, tag, push hoặc backend mới.

### 1.1 Trong phạm vi

- Hai thuật toán hiện có: **Dijkstra, A***; hai mode **Directed, Undirected**.
- Thay logic Graph trả kết quả mẫu bằng engine Java thực; Run thường và mô phỏng dùng chung logic thuật toán.
- Bản ghi các quyết định thật, phiên phát lại độc lập, popup theo giao diện hiện tại.
- Hiển thị đồ thị, hàng đợi chờ xét, bảng khoảng cách/đỉnh trước, diễn giải tiếng Việt và đường đi cuối.
- Chỉnh renderer cần thiết cho tên đỉnh tùy ý, cạnh có hướng, cạnh song song/self-loop đang được input chấp nhận.
- Giữ nhập liệu JSON/plaintext/XML, dữ liệu đã Apply, reset và xuất ảnh PNG màn Graph.
- Dùng Java 17/JavaFX hiện có; ưu tiên không thêm thư viện.

### 1.2 Ngoài phạm vi

BFS/DFS như lựa chọn thuật toán mới, Bellman–Ford, trọng số âm, so sánh Graph, sửa đồ thị bằng kéo thả, force-directed layout, nhập tọa độ/heuristic mới, xuất video/GIF, lưu phiên, socket/server/database mới, đồ thị rất lớn, chứng nhận hiệu năng hoặc không rò bộ nhớ. BFS được dùng nội bộ để tính heuristic, không thêm vào bộ chọn thuật toán. Không refactor rộng CPU/Compare/input shell hay đổi README/pom/tài khoản ngoài nhu cầu trực tiếp.

## 2. Đọc mã nguồn và tiền đề bắt buộc

Các đường dẫn rút gọn dưới đây nằm trong `src/main/java/com/algorithmstudio/` hoặc `src/main/resources/com/algorithmstudio/` tương ứng. Xác minh API thực tế trước khi sửa; tên lớp mới là đề xuất, không ép tạo đủ lớp nếu thiết kế nhỏ hơn vẫn rõ trách nhiệm.

| Thành phần | File cần đọc | Điều cần xác minh |
| --- | --- | --- |
| Contract Graph | `docs/technical-handoff/06_GRAPH_CONTRACT.md` | Quy tắc nhập liệu và luồng Run/Reset/export |
| Màn chính | `controller/GraphController.java`, `view/graph.fxml`, `css/screens/graph.css` | Payload committed, source/destination, algorithm/mode, worker và cập nhật response |
| Client/model | `service/AlgorithmClient.java`, `service/DemoAlgorithmAdapter.java`, `model/GraphRequest.java`, `model/GraphResponse.java` | Response hiện có `int totalCost`, chưa có mode/status/edge IDs |
| Nhập liệu | `service/input/GraphInputParser.java`, `GraphInputValidator.java`, `controller/GraphInputModalController.java` | Tối thiểu 10 đỉnh; integer không âm; đỉnh hợp lệ; cạnh trùng/self-loop là warning |
| Renderer | `component/GraphCanvas.java` | Vị trí hardcoded A–L; đường đi hiện đánh dấu cả hai chiều; thiếu mũi tên |
| Overlay mẫu | `controller/MainController.java`, `CpuSimulationModalController.java`, `view/cpu_simulation_modal.fxml`, CSS của CPU simulation | Focus, backdrop/Escape/X, resize, loading/error, timer/worker cleanup |
| Theme | `util/ThemeManager.java`, CSS theme hiện tại | Đăng ký theme cho view mới, cập nhật khi đang mở |
| Kiểm tra cũ | `src/test/java/com/algorithmstudio/GraphInputValidationRunner.java` và runners nhập liệu liên quan | Kỳ vọng gán sẵn cần thay; các quy tắc nhập liệu khác cần giữ |

**Phát hiện ở thời điểm lập roadmap:**

1. `DemoAlgorithmAdapter.solveShortestPath()` chưa tính đường đi thật: A → L trả đường mẫu/chi phí 16; các cặp khác trả `[source, destination]`/chi phí 0. Không dùng kết quả này làm oracle cho engine mới.
2. `GraphController.handleRun()` dùng `Platform.runLater`, vẫn chạy tính toán trên FX thread; đây không phải worker nền. Reset cũng gọi solve trực tiếp. Khi thay bằng engine thật, cả Run/Reset/initial load phải dùng vòng đời phù hợp.
3. Default payload thực tế có **12 đỉnh, 18 cạnh**, khác con số 15 cạnh trong handoff cũ. Cập nhật tài liệu theo dữ liệu thực, không tự sửa payload để khớp tài liệu.
4. `GraphCanvas` đặt tên ngoài A–L vào tọa độ fallback, dễ chồng lên nhau; response chưa truyền mode nên có thể highlight cạnh ngược trong Directed.
5. `GraphInputValidationRunner` đang bảo vệ đường mẫu/chi phí 16. Chỉ thay assertion này bằng đáp án thật, không bỏ các assertions về parser/validation.

## 3. Contract thuật toán và kết quả thật

### 3.1 Input và danh tính cạnh

- Giữ yêu cầu UI/input **ít nhất 10 đỉnh**, mã đỉnh duy nhất và không rỗng, source/destination tồn tại, trọng số nguyên 32-bit không âm, endpoints hợp lệ, không có đỉnh tách rời theo validator hiện hành.
- Engine có thể nhận fixture nhỏ hơn 10 đỉnh để unit test logic; luồng sản phẩm vẫn đi qua validator và giữ tối thiểu 10. Ghi rõ ranh giới này, không vô tình hạ yêu cầu đồ án.
- Có chu trình, trọng số 0, nhiều thành phần liên thông hoặc source = destination là tình huống hợp lệ nếu thỏa validation chung.
- Mỗi cạnh có **edge ID theo index input**, endpoints và weight đã copy. Không nhận diện cạnh chỉ bằng chuỗi `u->v` hoặc cặp đỉnh: sẽ sai với cạnh song song và tên chứa ký tự phân cách.
- Directed chỉ tạo cung u → v. Undirected tạo hai hướng duyệt cho một cạnh hiển thị; self-loop không nhân đôi sự kiện vô ích. Cạnh song song giữ nguyên ID/trọng số; không âm thầm gộp hoặc bỏ warning.
- Copy sâu input, bao gồm từng `Object[]` cạnh. Không giữ tham chiếu mutable của parser/model/UI trong phiên.
- Validate algorithm/mode; không âm thầm fallback thuật toán lạ thành Dijkstra.

### 3.2 Dijkstra

- Dùng adjacency list và priority queue; khoảng cách nguồn = 0, còn lại là ∞.
- Chọn entry hợp lệ có khoảng cách nhỏ nhất. Bỏ entry heap đã lỗi thời, không đưa chúng vào frontier hiển thị như một đỉnh chờ thứ hai.
- Relax chỉ khi `candidate < current`; bằng nhau giữ parent/edge hiện tại. Quy tắc này tránh parent cycle qua cạnh trọng số 0.
- Tie trong queue theo **input index của đỉnh**; duyệt adjacency theo edge ID input. Các lần chạy cùng input phải tạo cùng kết quả và trace.
- Đích chỉ được chốt khi lấy ra entry hợp lệ theo điều kiện thuật toán, không khi vừa phát hiện cạnh tới đích.
- Hết frontier mà chưa tới đích → NO_PATH. Không dựng đường `[source, destination]` giả.

### 3.3 A* và heuristic đã chọn

Input chưa có tọa độ thực/heuristic; tọa độ canvas chỉ phục vụ vẽ. **Không dùng khoảng cách pixel/Euclidean trên màn hình làm heuristic.**

Chọn heuristic tự động, không thêm trường nhập:

1. Tính `wMin`: trọng số nhỏ nhất trong toàn bộ cạnh.
2. BFS từ đích trên reverse adjacency của Directed, hoặc adjacency thông thường của Undirected, để tính `hopsToGoal[v]` — số cạnh ít nhất tới đích.
3. Với đỉnh có thể tới đích: `h[v] = hopsToGoal[v] × wMin`. Đây là giới hạn dưới: mọi đường đi cần ít nhất từng ấy cạnh, mỗi cạnh có trọng số ≥ wMin. Với mỗi cung giữa các đỉnh có thể tới đích, heuristic thỏa tính nhất quán.
4. Đỉnh không có đường tới đích đánh dấu `Không tới đích`; không gán h = 0 rồi đóng đỉnh như thể heuristic nhất quán. A* loại các nhánh này khỏi frontier vì không thể thuộc lời giải; trace ghi rõ lý do khi gặp cạnh dẫn tới nhánh đó.
5. Nếu source không thể tới đích: sau bước chuẩn bị heuristic, kết thúc NO_PATH có giải thích; không phát sinh quá trình tìm kiếm giả.
6. Nếu `wMin = 0`, h = 0 ở các đỉnh có thể tới đích. Ghi rõ trong popup; không cam kết A* nhanh hơn Dijkstra hoặc nhất thiết xét ít đỉnh hơn.

- Queue theo f = g + h, tie theo input index đỉnh; relax g nghiêm ngặt, parent lưu cả đỉnh lẫn edge ID. Cập nhật entry khi g tốt hơn và bỏ stale entry.
- g là chi phí thật từ nguồn; h là ước lượng còn lại; f là tổng dùng để chọn. Giải thích ngắn các cột, không đưa công thức dài vào sidebar.
- Heuristic được tiền xử lý một lần; trace có bước PREPARE_HEURISTIC và giải thích nguồn h. Không mô phỏng BFS như thuật toán thứ ba.
- Cả Run thường và trace dùng cùng heuristic/quy tắc tie/termination. Kết quả A* và Dijkstra phải có cùng **chi phí tối ưu**; đường đi có thể khác khi có nhiều lời giải bằng nhau.

### 3.4 Giá trị số, NO_PATH và tính tương thích

- Dùng `long` nội bộ cho khoảng cách, g/h/f và phép cộng. INF là giá trị đặc biệt được kiểm tra trước phép toán; không cộng vào INF hoặc để wrap thành số âm.
- Giữ `GraphResponse.totalCost` kiểu `int` để tránh thay wire contract không cần thiết. Nếu kết quả tối ưu > `Integer.MAX_VALUE`, trả lỗi rõ “Chi phí đường đi vượt phạm vi hỗ trợ”, không ép kiểu/hiển thị số sai. Ghi hạn chế này trong handoff.
- Chốt biểu diễn response hiện tại: FOUND có `path` không rỗng và cost ≥ 0; **NO_PATH có `path = []`, `totalCost = -1`**. Không dùng 0 cho NO_PATH vì đường đi trọng số 0 là hợp lệ.
- Source = destination → FOUND, path `[source]`, cost 0; không cần có cạnh để đi từ nguồn tới chính nó.
- Màn chính/popup hiển thị “Không có đường đi”, chi phí “—” với NO_PATH; không để người dùng thấy sentinel -1. Export vẫn có thể xuất hình đồ thị không có đường highlight.
- Nội bộ nên có `GraphSolveResult` bất biến với status FOUND/NO_PATH, path vertex IDs, path edge IDs, mode và chi phí; adapter chuyển sang DTO cũ. Renderer nhận thêm metadata qua overload/presentation model, không suy đoán Directed từ response thiếu mode.
- Path của FOUND phải bắt đầu ở nguồn, kết thúc ở đích, mỗi bước tương ứng đúng cạnh/hướng; tổng weight các edge ID được chọn bằng totalCost.
- Badge/notice hiện tại phải phản ánh “Kết quả tính toán” cục bộ; không tuyên bố nhận từ server khi chưa có backend thật.

## 4. Trace và replay: quyết định thật, quy mô vừa

### 4.1 Một nguồn logic

Đề xuất `service/graph/GraphShortestPathEngine` có solve thường và solve có recorder tùy chọn. **Không viết engine riêng cho animation và không dựng trace từ đường đi cuối.** Hai đường gọi dùng cùng vòng lặp thuật toán; recorder quan sát các quyết định có thật.

Cho quy mô demo, ưu tiên frame bất biến chứa snapshot đầy đủ trạng thái; không cần sparse deltas/checkpoints phức tạp như CPU. Copy sâu collections để lùi bước khôi phục chính xác. Không serialize trace để làm kiểm thử bộ nhớ.

### 4.2 Các loại frame

| Frame | Trạng thái/lời giải thích bắt buộc |
| --- | --- |
| INITIAL | Chưa tìm kiếm; nguồn 0, đỉnh khác ∞, không có đường đi cuối; ready tại frame 0, không autoplay |
| PREPARE_HEURISTIC | Chỉ A*: công bố h và các đỉnh không thể tới đích; công thức/nguyên nhân ngắn |
| SELECT_VERTEX | Đỉnh lấy ra hợp lệ, giá trị distance hoặc g/h/f, lý do chọn và frontier sau khi lấy |
| INSPECT_EDGE | Cạnh đang xét; candidate, giá trị trước/sau; cập nhật hoặc giữ nguyên; giải thích rõ. Xét và quyết định là một bước nguyên tử |
| FINISH_VERTEX | Đỉnh đã xét xong các cạnh cần thiết; trạng thái và frontier nhất quán |
| GOAL_REACHED | Đích được chốt đúng điều kiện; kết thúc tìm kiếm, chưa tô sẵn toàn bộ đường trước khi dựng lại |
| RECONSTRUCT_PATH | Theo chuỗi parent/edge ID về nguồn, mỗi bước làm rõ thêm một cạnh của lời giải |
| COMPLETE / NO_PATH | Kết quả cuối, chi phí hoặc “Không có đường đi”; dừng phát, không tự lặp |

INITIAL → frame kế là bước khởi động thực tế: đưa nguồn vào frontier (Dijkstra) hoặc chuẩn bị heuristic/đưa nguồn vào frontier (A*). Có thể thêm START_SEARCH riêng để tránh state INITIAL chứa frontier chưa được giải thích. Source = destination dùng luồng ngắn có giải thích, không tạo xét cạnh giả.

Mỗi frame tối thiểu có: index/type, current vertex/edge nếu có, frontier logic đã sắp thứ tự, state từng đỉnh, distance/g/h/f, parent vertex/edge, danh sách path đã dựng và dữ liệu diễn giải. ∞ hoặc chưa có parent hiển thị đúng, không gán 0/chuỗi rỗng gây hiểu nhầm. Có thể giữ trạng thái phụ “Không tới đích” riêng với A*.

Frontier hiển thị mỗi đỉnh tối đa một lần với giá trị tốt nhất; không dump heap chứa stale entries. Frame INSPECT_EDGE ghi cả trường hợp không cải thiện, self-loop, đỉnh đã chốt hoặc nhánh A* không tới đích; không cần frame riêng cho mỗi stale heap pop nội bộ.

### 4.3 Giới hạn hỗ trợ mô phỏng

- Bản đầu giới hạn **tối đa 40 đỉnh, 120 cạnh input và 2.000 frames** cho popup. Đây là guardrail sản phẩm để giữ mô phỏng dễ xem, không phải mục tiêu stress test.
- Kiểm tra số đỉnh/cạnh trước tạo trace; kiểm tra frame budget trong recorder. Vượt giới hạn → lỗi có hướng dẫn giảm dữ liệu, không cắt trace rồi gọi COMPLETE.
- Không áp giới hạn popup thành validation toàn bộ input/Run thường; không vô tình hạ giới hạn nhập file 2 MB. Không tuyên bố Run thường hỗ trợ đồ thị lớn chỉ vì parser cho phép.
- Snapshot đầy đủ dưới các giới hạn trên là lựa chọn đơn giản chủ động. Nếu đo trực tiếp trên dữ liệu medium có vấn đề thì tối ưu đúng chỗ; không tự mở chiến dịch stress/benchmark.

### 4.4 Replay và điều khiển

- Phiên mới ở frame 0, tạm dừng; chỉ Bắt đầu/Bước tiếp mới tiến. Một bước là một quyết định, không phải một đơn vị thời gian như CPU.
- Bước trước/Bước tiếp tạm dừng rồi chuyển đúng một frame; bảng/frontier/đồ thị/giải thích cùng khôi phục nguyên tử.
- Làm lại dừng và về frame 0, giữ snapshot/tốc độ; không chạy lại engine và không reset màn chính.
- Bắt đầu/Tạm dừng/Tiếp tục giữ vị trí; đổi tốc độ chỉ đổi thời gian xem. Mỗi frame khoảng 1 giây ở 1×; có 0.5×/1×/2×. Không nội suy distance/g/h/f thành số không có trong thuật toán.
- Đến COMPLETE/NO_PATH thì timer dừng; Bước tiếp vô hiệu. Muốn phát lại dùng Làm lại. Ở frame 0, Bước trước vô hiệu.
- JavaFX Timeline hoặc cơ chế clock tương đương; không sleep/busy loop trên FX thread, không bỏ các frame quyết định khi UI chậm. Hiệu ứng fade nhẹ là phụ, không làm thay đổi state.
- Closing/dispose/loading/error phải dừng timer và hủy worker; không phát trace cũ sau lỗi của phiên mới.

## 5. Giao diện và renderer

### 5.1 Điểm vào và snapshot

- Nút **“Mô phỏng từng bước”** trong header vùng đồ thị, cạnh hành động xuất ảnh nhưng có phân cấp rõ; giữ Run “Phân tích” và bộ chọn thuật toán hiện tại.
- Khi mở: capture trên FX thread **payload đã Apply + thuật toán/mode/source/destination đang chọn**. Parse/validate/solve/record ngoài FX thread. Không dùng draft chưa Apply hoặc response cũ thuộc cấu hình khác.
- Popup không Apply, không đổi dữ liệu/thuật toán/query/response/canvas/export màn chính. Có thể tái sử dụng node popup, nhưng phải tạo phiên và token mới mỗi lần mở.
- Disable nút khi Run/Reset đang bận; chỉ một overlay/phiên hoạt động. Nền bị chặn thao tác trong popup.

### 5.2 Bố cục

Tiêu đề **“Mô phỏng từng bước — Đồ thị”**; phụ đề algorithm, source → destination, mode, số đỉnh/cạnh. Dùng overlay trong MainController, không mở Stage production mới.

| Vùng | Nội dung |
| --- | --- |
| Trạng thái phiên | Loading / lỗi / sẵn sàng; bước k/N và Đang phát/Tạm dừng/Kết thúc |
| Đồ thị, vùng chính bên trái | Đỉnh/cạnh/weight, current highlight, path dựng dần, chú giải ngắn |
| Vùng phải | Frontier có thứ tự và bảng đỉnh; Dijkstra: distance/parent/status; A*: g/h/f/parent/status |
| Diễn giải dưới đồ thị | Một hoặc hai câu tiếng Việt về thao tác thật; tên dài có wrap/tooltip |
| Footer | Bước trước, Bắt đầu/Tạm dừng/Tiếp tục, Bước tiếp, Làm lại, tốc độ, Đóng |

- Header/footer cố định, body có cuộn. Đo **chiều rộng nội dung thực**; từ 900px trở lên chia hai cột, nhỏ hơn xếp dọc; bảng không ép chữ nhỏ để vừa.
- Các nút thao tác cùng chiều cao (ưu tiên 36px), gap nhất quán (ưu tiên 8px). Bước trước/Bước tiếp/Làm lại có chiều rộng bằng nhau; nút phát có chiều rộng ổn định đủ cho các nhãn, không làm layout giật.
- CSS scoped cho Graph simulation, phối màu ứng dụng, hỗ trợ sáng/tối và resize. Sidebar chỉ giữ frontier, bảng và chú thích cần thiết; không lặp mô tả dài/JSON/hướng dẫn nhập liệu.
- Đỉnh chưa xét: trung tính; frontier: xanh; current: cam; đã xử lý: màu dịu; path cuối: xanh lá. Cạnh đang xét nổi bật; cập nhật có chỉ báo rõ. Luôn có nhãn/chú giải, không chỉ dựa vào màu.
- Trạng thái đỉnh nhất quán: Chưa xét/Đang chờ/Đang xét/Đã xét; “Đã xét” không đồng nghĩa chắc chắn nằm trên đường đi cuối.
- Không hiện đường tối ưu/chi phí cuối trước khi thuật toán chốt; bảng parent là đường tốt nhất tạm thời, không phải lời giải đã hoàn tất.

### 5.3 Cách vẽ

- Layout xác định theo danh sách đỉnh, giữ nguyên tọa độ qua mọi frame. Có thể giữ layout mẫu A–L cho đúng bộ demo; tên khác dùng layout tròn/grid đơn giản, nhãn có tooltip. Không cho mọi tên lạ rơi vào cùng tọa độ.
- Directed có mũi tên; Undirected không có. Highlight chính xác edge ID/hướng, không tự tô cạnh ngược.
- Cạnh song song dùng offset/cong nhẹ và weight riêng; self-loop có hình vòng và weight. Không cần bố trí tối ưu hoàn toàn cho đồ thị dày.
- Dựng nodes/edges một lần mỗi phiên, cập nhật style/label theo frame; không xóa và tạo toàn bộ scene graph mỗi tick. Cache theo node ID/edge ID.
- Tận dụng phần renderer dùng chung khi nhỏ gọn; không ép CpuReplaySession nhận state Graph hoặc refactor cả CPU để dùng chung.
- Fit-to-view và vùng xem/cuộn đủ cho đồ thị vừa, nhãn không tràn footer. Không bắt buộc pan/zoom nâng cao trong bản đầu.
- Màn Graph thường dùng cùng metadata mode/path edge IDs để kết quả thật hiển thị đúng; PNG xuất từ kết quả màn chính, không vô tình lấy frame popup.

## 6. Worker, overlay và vòng đời

- Capture controls trên FX thread; worker chỉ xử lý snapshot Java. Cập nhật scene graph qua FX thread khi kết quả hoàn chỉnh và token phiên còn hợp lệ.
- Run/Reset/initial load: worker thực, generation token/cancel để response cũ không ghi đè lần chạy mới. Khôi phục nhãn/disabled state trong cả success/error/cancel; không reset controls từ callback cũ.
- Popup: loading → ready hoặc error; lỗi không làm mất kết quả chính. Cancel kiểm tra cả trong vòng lặp thuật toán và recorder ở các điểm phù hợp.
- Đóng bằng X/Đóng/Escape/backdrop theo quy tắc overlay hiện tại; chuyển trang, logout và đóng cửa sổ cũng cleanup. Audit mọi nhánh đang chỉ xét CPU comparison/simulation trong MainController và bổ sung Graph đúng chỗ.
- Gỡ listeners khi dispose; không nhân đôi listener khi mở lại. Callback trả muộn bị bỏ qua; timer/controller cũ không đổi phiên mới.
- Focus đầu tiên vào thao tác hợp lệ, keyboard không xuyên nền, đóng trả focus về nút mở nếu còn trong scene.
- Không tự tạo executor mới mỗi lần bấm mà không shutdown; dùng cơ chế sống theo controller/app hoặc executor managed sẵn.

## 7. Giai đoạn thực thi và nghiệm thu

### SIM-GRAPH-01 — Engine thật và tích hợp kết quả Graph

- [x] Đọc baseline, ghi file liên quan và thay đổi người dùng có sẵn; không reset working tree.
- [x] Tạo graph model nội bộ/adjacency/edge IDs và Dijkstra/A* theo mục 3.
- [x] DemoAlgorithmAdapter gọi engine thật; Run thường không tạo trace không cần thiết.
- [x] Run/Reset/initial load dùng worker phù hợp; xử lý FOUND/NO_PATH/overflow rõ.
- [x] Truyền mode/path edge IDs cho kết quả màn chính; badge/notice không giả server.
- [x] Thay assertion bảo vệ demo gán sẵn, giữ các validation checks khác.
- [x] Kiểm tra engine bằng fixtures nhỏ/medium với đáp án độc lập; ghi `docs/ui/input/SIM_GRAPH_01_REPORT.md`.

**Gate:** đổi source/destination/weights/mode làm kết quả thay đổi đúng; Dijkstra/A* có chi phí tối ưu bằng nhau; default 12 đỉnh/18 cạnh có chi phí **15** theo đường A → C → E → F → H → I → J → L (2+3+2+3+1+2+2). Xác minh từ payload thật, không sửa engine để hardcode đáp án này. Không còn fallback đường giả; input/export màn chính vẫn hoạt động.

### SIM-GRAPH-02 — Trace và replay bất biến

- [x] Recorder trong engine chung; frames theo mục 4, frontier không lặp/stale, parent edge chính xác.
- [x] Replay session có next/previous/reset/play state; không phụ thuộc JavaFX để test state.
- [x] Guards 40 đỉnh/120 cạnh/2.000 frames; cancel/immutability/NO_PATH/overflow đúng.
- [x] So sánh solve thường với solve có trace về status/cost/path/edge IDs cùng thuật toán.
- [x] Kiểm tra lùi rồi tiến trả đúng state, dữ liệu đầu vào đổi sau capture không ảnh hưởng phiên.
- [x] Ghi `docs/ui/input/SIM_GRAPH_02_REPORT.md`.

**Gate:** final frame khớp engine; không suy diễn trace từ path cuối; steps có quyết định cập nhật và không cập nhật; replay ngược khôi phục toàn bộ state mà không chạy lại thuật toán.

### SIM-GRAPH-03 — Renderer và popup

- [x] Renderer xử lý tên tùy ý, Directed/Undirected, parallel edges/self-loop, giữ layout ổn định.
- [x] Tạo FXML/CSS/controller Graph simulation, loading/error/ready, legend/frontier/table/diễn giải.
- [x] Thêm nút mở, snapshot committed và lifecycle vào GraphController/MainController/theme.
- [x] Điều khiển đủ, nút đều và cách đều, frame 0 không autoplay, final không lặp.
- [x] Chạy smoke UI medium, chụp bằng chứng chọn lọc; ghi `docs/ui/input/SIM_GRAPH_03_REPORT.md`.

**Gate:** từ màn Graph mở được cả hai thuật toán; Next/Previous/Play/Pause/Reset dùng thật; không ảnh hưởng kết quả chính; tên ngoài A–L nhìn được; Directed không tô ngược cạnh; sáng/tối và cửa sổ hẹp không cắt nút.

### SIM-GRAPH-04 — QA và owner review mức medium trở xuống

- [x] Thực hiện bộ kiểm tra giới hạn ở mục 8; chỉ sửa lỗi trong phạm vi.
- [x] Review độc lập các điểm rủi ro: heuristic/termination, edge identity/direction, copy sâu, callbacks/timers, CSS/overlay ảnh hưởng CPU.
- [x] Build, chạy runners thực, kiểm tra trực quan bằng chứng; báo riêng assertion thực và điều chưa xác minh.
- [x] Ghi `docs/ui/input/SIM_GRAPH_04_REPORT.md` và `docs/ui/input/SIM_GRAPH_REVIEW.md`; kết luận PASS/PASS_WITH_LIMITATIONS/FAIL cùng lý do.

**Gate:** các lỗi sai thuật toán, crash, stale callback, phát sau đóng, nút không truy cập được đều phải sửa; không chấp nhận bằng việc “demo đẹp”. Không yêu cầu stress lớn để thông qua.

### SIM-GRAPH-05 — Handoff và đóng task

- [x] Cập nhật `docs/technical-handoff/06_GRAPH_CONTRACT.md`: engine thật, 12/18 default, heuristic, NO_PATH/overflow, popup limits, metadata/worker.
- [x] Cập nhật handoff kiến trúc/UI/troubleshooting cần thiết theo diff thực; không ghi lại toàn bộ lịch sử CPU.
- [x] Báo cách mở mô phỏng, dữ liệu demo, kiểm tra đã chạy và hạn chế; link review/screenshot thật.
- [x] Đánh dấu các checkbox đạt gate, chốt trạng thái roadmap theo review. Nếu còn lỗi blocking, để task chưa hoàn thành và ghi rõ bước tiếp.

## 8. Kế hoạch kiểm thử và review — medium trở xuống

### 8.1 Quy mô và nguyên tắc

- Bộ demo/QA chính: **10–20 đỉnh, khoảng 12–40 cạnh**. Một fixture medium bổ sung tối đa **30 đỉnh/60 cạnh** nếu cần kiểm tra cuộn/độ dễ đọc.
- Fixtures engine nhỏ 2–8 đỉnh để kiểm tra một quyết định cụ thể là hợp lệ; không dùng chúng để chứng minh UI chấp nhận <10 đỉnh.
- Không chạy đồ thị hàng nghìn đỉnh/cạnh, random hàng nghìn vòng, leak soak, benchmark nhiều lần hay hàng chục nghìn assertions. Không đặt target số assertions.
- Kiểm tra guard vượt giới hạn bằng một fixture vừa vượt số lượng hoặc budget nhỏ inject vào recorder; không cần tạo đồ thị khổng lồ để thử lỗi.
- Dùng bảng đáp án tính tay. Có thể thêm một oracle Floyd–Warshall nhỏ trong test để kiểm tra chi phí của vài fixture đã chọn; không gọi chính engine làm oracle và không thêm thuật toán này vào production.
- A* và Dijkstra có chi phí bằng nhau là kiểm tra bổ sung, **không thay đáp án độc lập**, vì hai bên có thể dùng chung lỗi.
- Khi checks đã pass và không có thay đổi mới, không chạy lặp hàng loạt. Nếu sửa lỗi, chạy lại nhóm liên quan và regression cần thiết.

### 8.2 Ma trận chức năng gọn

| Nhóm | Fixture/điều kiện | Kỳ vọng |
| --- | --- | --- |
| Demo mặc định | Payload thực A → L, 12/18 | Chi phí 15; path/cạnh hợp lệ; final popup khớp Run |
| Có hướng/vô hướng | Cùng cạnh u → v, truy vấn theo chiều ngược; UI fixture ≥10 đỉnh | Directed không tự đi ngược; Undirected có thể đi ngược đúng weight |
| Không có đường | Hai thành phần không có đỉnh tách rời | NO_PATH, “—”, không đường giả; A* giải thích tiền xử lý |
| Đầu = đích | Một đỉnh hợp lệ trong graph UI | Cost 0, path một đỉnh; replay ngắn không crash |
| Cập nhật tốt hơn | Có đường đến cùng đỉnh đắt trước, rẻ sau | Đổi distance/parent/edge; frontier không lặp stale entries |
| Hòa chi phí | Hai đường tối ưu bằng nhau | Tie ổn định trong từng thuật toán; không ép hai thuật toán cùng path |
| Trọng số 0/chu trình | Một fixture nhỏ có cycle/zero edge | Không parent cycle/loop; h=0 được giải thích |
| Cạnh đặc biệt | Song song trọng số khác + self-loop | Chọn đúng edge ID; hình vẽ không gộp sai/highlight nhầm |
| Tên tùy ý | N01…N12 hoặc tên Việt ngắn | Layout không fallback chồng điểm; tooltip hợp lệ |
| Input lỗi | Weight âm, endpoint/source sai, <10 đỉnh qua UI | Giữ validation hiện có, không tính tiếp input lỗi |
| Phạm vi số | Vài cạnh int lớn gây tổng >int | Lỗi rõ, không âm hoặc wrap; không cần graph lớn |
| Snapshot/replay | Capture, sửa input gốc, Next/Previous/Reset | Phiên giữ nguyên; quay lại state chính xác; không chạy lại engine |
| Budget | Một giới hạn vừa vượt hoặc frame cap test nhỏ | Lỗi có hướng dẫn; không COMPLETE giả/trace bị cắt |

Không cần tổ hợp đầy đủ mọi hàng × mọi mode × mọi kích thước. Chọn fixtures có chủ đích để phủ nhánh; hai thuật toán phải được kiểm tra ở cả Directed và Undirected ít nhất một lần.

### 8.3 UI/lifecycle tối thiểu

- Ảnh sáng/tối tại **1366×768**, thêm cửa sổ hẹp **940×640**; tối đa một ảnh **1920×1080** nếu cần minh chứng bố cục hai cột. Không cần chụp tích Descartes mọi frame/theme/size.
- Chọn ảnh thể hiện INITIAL, một bước relax có cập nhật, một bước giữ nguyên, final path và NO_PATH. Có thể gộp ảnh trong báo cáo; chỉ dùng file ảnh có thật.
- Kiểm tra Start → Pause → Next → Previous → Resume → Complete → Reset; đổi tốc độ không đổi kết quả.
- Đóng khi đang phát; đóng khi worker chưa xong bằng worker test có latch/hook ngắn; mở lại 3 lần; phiên cũ không cập nhật popup mới. Không thêm sleeps dài để giả lập tải.
- Kiểm tra Escape/X/backdrop theo overlay hiện hành, focus, resize, theme khi popup mở và navigation/logout cleanup.
- Màn chính sau đóng: payload/query/algorithm/mode/path/cost không đổi do popup; Run/Reset/advanced input và capture PNG còn dùng được.
- CPU: một smoke nhỏ cho Run + Compare + Simulation mở/đóng sau sửa MainController/theme. Không chạy lại toàn bộ stress/historical suites CPU nếu không có thay đổi liên quan.

### 8.4 Build, runners và bằng chứng

- Dùng Maven wrapper hiện có `mvn.cmd`; ghi lệnh và output BUILD SUCCESS thực. Build không thay cho functional checks.
- Repo đang có các `*Runner` dùng `main`; xác minh Surefire có thực thi tests hay báo 0 tests. Nếu runner không được phát hiện, chạy entry points trực tiếp với runtime classpath đúng; không ghi “tests passed” chỉ từ compile.
- Có thể gom kiểm tra thành khoảng 3 runners: engine/trace, replay, UI/lifecycle; tái chạy `GraphInputValidationRunner` và input regression liên quan. Không bắt buộc tạo đúng ba lớp nếu gom nhỏ hơn vẫn đọc được.
- Mỗi report ghi baseline/diff, fixture và đáp án, lệnh đã chạy, checks pass/fail, đường dẫn screenshot và hạn chế. Phân biệt ảnh offscreen với xác minh native UI; chưa thử hộp thoại Save PNG thật thì ghi chưa xác minh phần đó.
- Owner review xác nhận bằng source và một số fixture độc lập, không chỉ chép báo cáo implementer. Không khẳng định “không leak”, “luôn mượt”, “A* luôn nhanh hơn” nếu chưa có bằng chứng.

## 9. Definition of Done

- [x] Dijkstra/A* tính kết quả thật theo trọng số/hướng/query, không còn đường demo gán sẵn.
- [x] Heuristic A* được triển khai đúng và hiển thị minh bạch; no-path/zero-weight/ties/overflow rõ ràng.
- [x] Run thường và trace dùng cùng logic; final popup khớp kết quả engine, từng bước giải thích quyết định thật.
- [x] Popup đủ điều khiển, không autoplay, lùi/tiến/reset đúng, không lộ kết quả cuối sớm.
- [x] Đồ thị vừa nhìn rõ, tên tùy ý không chồng fallback, mũi tên/cạnh song song/path edge IDs đúng.
- [x] Nút đều và cách đều; sáng/tối/hẹp dùng được; sidebar không có text dài dư thừa.
- [x] Timer/worker cleanup đúng, response cũ không ghi đè, dữ liệu/kết quả chính không bị popup thay đổi.
- [x] Checks medium trở xuống và regression có liên quan pass; build thật; không cần stress đồ thị lớn.
- [x] Báo cáo/review/handoff đã cập nhật; hạn chế ghi đúng; roadmap chốt theo bằng chứng.

## 10. Nhật ký thực thi

| Giai đoạn | Trạng thái ban đầu | Báo cáo/bằng chứng khi thực hiện |
| --- | --- | --- |
| SIM-GRAPH-01 | DONE — OWNER_REVIEW_PASS | Conversation f9d108a3-575a-4c02-be29-9bfe366937e0; Gemini 3.8 Flash (High); 1 refactor loop; engine94/owner73/input14 PASS; báo cáo SIM_GRAPH_01_REPORT.md |
| SIM-GRAPH-02 | DONE — OWNER_REVIEW_PASS | Conversation ecffd170-9708-41d6-bb41-99f2bbaffaa6; Gemini 3.8 Flash (High); 1 refactor loop; trace435/owner29/engine-owner73 PASS; báo cáo SIM_GRAPH_02_REPORT.md |
| SIM-GRAPH-03 | DONE — OWNER_REVIEW_PASS | Conversation a4ed65e3-7204-43e0-a700-c97df73252ff; Gemini 3.8 Flash (High); 2 loops + owner corrections; UI39/53, lifecycle16, geometry69 PASS; Scene screenshots inspected; report SIM_GRAPH_03_REPORT.md |
| SIM-GRAPH-04 | DONE — OWNER_REVIEW_PASS_WITH_LIMITATIONS | Conversation fe757a4c-040e-4704-9aff-b0fc5f429f3c; Gemini 3.8 Flash (High); 0 refactor loops; implementer187 / owner enhanced192 PASS; independent review and images inspected; SIM_GRAPH_OWNER_CLOSEOUT.md |
| SIM-GRAPH-05 | DONE — OWNER_CLOSEOUT | Codex direct handoff/roadmap closeout 2026-10-07; contract06, architecture01, FXML03, lifecycle04, theme09, matrix11, risks13, status14 and TODO pointers updated |

Nhật ký đã chốt theo bằng chứng chạy thực và owner review. Các báo cáo/ảnh được liên kết hiện đã tồn tại; xem closeout để phân biệt lượt implementer và lượt owner.

### SIM-GRAPH-02-FIX1 — Phát hiện bổ sung trong QA04

- Liên kết: phase02 đã đóng ownerPASS; không sửa lại lịch sử nghiệm thu.
- Trạng thái: DONE — OWNER_REVIEW_PASS (2026-10-07). Owner phát hiện PREPARE_HEURISTIC có BFS/wMin nhưng chưa viết rõ phép nhân trong diễn giải UI.
- Read scope: GraphTraceRecorder, TODO_SimulationGraph mục heuristic, trace owner tests.
- Write scope: GraphTraceRecorder (chỉ diễn giải), GraphQaOwnerFollowupRunner, báo cáo/review QA04 và log này.
- Acceptance: diễn giải h = số cạnh tối thiểu × wMin; h0 khi trọng số0; số h thực đúng. Không đổi thuật toán, frame count hay contract.
- Verify: runner độc lập4 checks và trace owner29 regression đã chạy PASS; phase05 được mở và đóng sau gate04.

### Owner closeout — 2026-10-07

[Review chính thức](ui/input/SIM_GRAPH_REVIEW.md), [bằng chứng owner](ui/input/SIM_GRAPH_OWNER_CLOSEOUT.md), [handoff Graph](technical-handoff/06_GRAPH_CONTRACT.md). Build và QA medium PASS. Native Save PNG/backend chưa xác minh; không chứng nhận heap/performance hay layout đồ thị dày. Không còn blocking issue trong phạm vi đã thống nhất.
