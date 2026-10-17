# Phase Tổng quan — Kế hoạch triển khai

## Mục tiêu và trạng thái

- Task ID: `TQ-01`.
- Workspace: `D:\AlgoVisual`.
- Trạng thái: `complete — reviewed` — đã triển khai qua Antigravity, Codex review và nghiệm thu ngày 2026-10-17.
- Mục tiêu: thiết kế lại tab **Tổng quan** theo yêu cầu người dùng, tái sử dụng component và luồng chọn thuật toán hiện có.
- Tài liệu này là đầu vào thực thi cho skill `antigravity-task-runner`; việc tạo tài liệu không đồng nghĩa đã khởi chạy task.

## Yêu cầu giao diện

### Phần 1 — Tổng quan hệ thống

Đặt hai component cạnh nhau, mỗi component gồm tên bài toán, bộ chọn thuật toán và nút điều hướng:

| Component | Nội dung | Hành động |
| --- | --- | --- |
| Đường đi ngắn nhất | Các thuật toán đồ thị thực sự được hỗ trợ trong chương trình | Mở đồ thị |
| Lập lịch CPU | Các thuật toán CPU thực sự được hỗ trợ trong chương trình | Mở lập lịch |

- Khảo sát danh sách thuật toán trong code hiện tại; không suy ra danh sách đầy đủ từ ảnh hoặc bảng trạng thái cũ.
- Tái sử dụng control, style và cách ánh xạ thuật toán từ màn hình Graph/CPU. Chỉ trích xuất phần dùng chung nhỏ nếu cần; không tái cấu trúc toàn bộ màn hình.
- Thuật toán chọn ở Tổng quan phải được áp dụng khi mở màn hình tương ứng, kể cả khi màn hình đó đã được tạo và được cache.
- Sau khi điều hướng, người dùng vẫn đổi thuật toán bình thường tại màn hình đích.
- Không tự chạy thuật toán khi chỉ chọn hoặc mở màn hình.
- Dùng nhãn “Mở lập lịch” cho CPU để diễn đạt đúng hành động.

### Phần 2 — Run IT, NOW!

- Dời hai thẻ cũ “Đường đi ngắn nhất” và “Lập lịch CPU” xuống dưới tiêu đề chính xác **Run IT, NOW!**.
- Giữ thông tin hữu ích và hành động điều hướng của hai thẻ, đồng bộ giao diện với phần trên.
- Số liệu và đường đi hiện đang viết cố định trong `overview.fxml` phải được nhận diện là dữ liệu mẫu. Nếu tiếp tục dùng chúng, có một nhãn “Dữ liệu mẫu” ngắn gọn, rõ ràng; không trình bày như kết quả tính toán hoặc trạng thái thời gian thực.
- Không mở rộng Phase này thành hệ thống lưu lịch sử hoặc đồng bộ kết quả chạy gần nhất.

### Nội dung loại bỏ

- Ba khối góc phải: “Bài toán”, “Thuật toán CPU”, “Kiến trúc”.
- Toàn bộ bảng “Trạng thái hệ thống”.
- Field FXML, khởi tạo icon và CSS chỉ phục vụ những thành phần đã bỏ; kiểm tra tham chiếu trước khi xóa style dùng chung.

## Quy tắc thiết kế

| Thuộc tính | Quy ước |
| --- | --- |
| Background component | `#E6E9EE` |
| Foreground chính | `#5A6399` |
| Dải số liệu, hàng nhấn hoặc nền bảng | `#DDE1E8` — màu đề xuất đậm hơn background một tone |
| Font size | Tăng đúng 1px so với vai trò chữ tương ứng hiện có |
| Bề mặt | Phẳng, bo góc mềm, viền mảnh, không đổ bóng nặng |
| Typography | Phân cấp bằng kích thước, trọng lượng và khoảng cách; tránh bold toàn bộ |
| Tương tác | Hover nhẹ, selected và keyboard focus dễ nhận biết |

- Tham chiếu ảnh 1 để nhận diện bố cục cũ; học ngôn ngữ thiết kế từ ảnh 2: khoảng trắng thoáng, các hàng gọn, đường phân cách nhẹ, chữ tiết chế.
- Không sao chép nội dung Model Credits, vòng phần trăm hay các chi tiết không liên quan từ ảnh 2.
- Chỉ hiển thị chữ cần cho lựa chọn, hành động, đơn vị hoặc ý nghĩa dữ liệu. Bỏ mô tả lặp và badge “Sẵn sàng” mang tính trang trí.
- Giữ accessible text và tooltip cần thiết dù tinh giản chữ nhìn thấy.
- Áp dụng palette và tăng chữ trong tab Tổng quan; không thay global theme, sidebar hoặc các màn hình khác.
- Nếu ứng dụng hỗ trợ đổi theme, kiểm tra cả hai theme để tránh chữ, icon hoặc control bị mất tương phản.
- Hai cột có chiều rộng cân bằng ở cửa sổ thông thường. Khi thiếu chỗ, xếp dọc hoặc dùng cơ chế layout phù hợp hiện có; không để cắt chữ hay che nút.

## Read Scope

Đọc các quy tắc repository áp dụng trước khi thực hiện, sau đó khảo sát có mục tiêu:

- `pom.xml`, `client/pom.xml`, tài liệu chạy client và test liên quan.
- `client/src/main/resources/com/algorithmstudio/view/overview.fxml`.
- `client/src/main/java/com/algorithmstudio/controller/OverviewController.java`.
- `client/src/main/resources/com/algorithmstudio/css/screens/home.css`.
- FXML và controller của Graph, CPU, Main; cơ chế cache màn hình và điều hướng.
- `client/src/main/java/com/algorithmstudio/util/AppState.java`.
- Các component chọn thuật toán, ánh xạ thuật toán và design token liên quan.
- Test JavaFX/FXML và điều hướng hiện có trong `client/src/test`.

Repository có cả `src/` ở root và module `client/`. Reactor Maven hiện khai báo `client`; xác minh đường chạy thực tế trước khi sửa, không tự đồng bộ hai cây nguồn.

## Write Scope

Được chỉnh:

- `client/src/main/resources/com/algorithmstudio/view/overview.fxml`.
- `client/src/main/java/com/algorithmstudio/controller/OverviewController.java`.
- `client/src/main/resources/com/algorithmstudio/css/screens/home.css`, với selector giới hạn trong Tổng quan để không ảnh hưởng Landing.
- Phần tối thiểu cần thiết trong `AppState.java`, `MainController.java`, `GraphController.java`, `CpuController.java` để truyền lựa chọn thuật toán và xử lý cache/lifecycle.
- Component/helper dùng chung nhỏ trong module client nếu thực sự cần để tái sử dụng bộ chọn thuật toán.
- Test liên quan trực tiếp trong `client/src/test` cho luồng lựa chọn và điều hướng mới.

Không chỉnh:

- `algorithm-core/`, `server/`, `protocol/`, thuật toán tính toán và wire contract.
- Cây `src/` ở root, trừ khi có bằng chứng đây là nguồn chạy chính và Codex đã cập nhật phạm vi trước khi triển khai.
- Global theme, auth, account, dataset, database, dependency/build configuration hoặc tài nguyên không liên quan.
- `TODO.md`, `MASTER_TODO.md`, `CHANGELOG.md`, matrix/flowchart và tài liệu closeout toàn cục. Codex cập nhật sau review nếu quy tắc dự án yêu cầu.
- Không commit, push, xóa hoặc hoàn nguyên thay đổi có sẵn của người dùng.

## Trình tự thực hiện

Thực hiện một task `TQ-01` tuần tự trong một conversation Antigravity; các bước dưới đây là checkpoint, không phải task chạy song song.

### A. Preflight — Codex

- [x] Đọc skill hiện tại và quy tắc repository; xác nhận phạm vi thực thi.
- [x] Ghi baseline `HEAD`, `git status --short`, danh sách file đã thay đổi; nhận diện dirty files trong Write Scope để bảo toàn thay đổi có sẵn.
- [x] Xác minh module và lệnh build/test thực tế.
- [x] Chạy `agy models`, xác minh model mặc định của skill là Gemini 3.8 Flash (High), ID dự kiến `gemini-3.8-flash-high`. Nếu người dùng đã chỉ định model khác, dùng đúng model đó.
- [x] Không tự đổi model nếu model yêu cầu không khả dụng. Ghi blocker và báo người dùng.
- [x] Lập manifest một dòng trước khi chạy.

### B. Khảo sát và triển khai — Antigravity

- [x] Xác định danh sách thuật toán chuẩn, cơ chế chọn, reset và cache của hai màn hình.
- [x] Tạo bố cục hai phần, bỏ ba chip và bảng trạng thái.
- [x] Tái sử dụng bộ chọn và nối hành động mở màn hình với thuật toán đã chọn.
- [x] Dời hai thẻ cũ xuống “Run IT, NOW!”, nhận diện dữ liệu mẫu.
- [x] Áp dụng palette, typography +1px, spacing và trạng thái tương tác trong phạm vi Tổng quan.
- [x] Dọn binding/icon/CSS thừa, bảo toàn style được màn hình khác sử dụng.
- [x] Kiểm tra và báo cáo bằng chứng; không tự đánh dấu task hoàn tất toàn cục.

### C. Xác minh và review — Codex

- [x] Review từng file trong diff so với baseline, kiểm tra phạm vi và thay đổi có sẵn.
- [x] Kiểm tra truyền thuật toán cả lần mở đầu và lần mở lại màn hình được cache; không để reset mặc định ghi đè lựa chọn.
- [x] Chạy build và test phù hợp theo phần dưới.
- [x] Kiểm tra trực quan bằng ứng dụng thật; sửa các lỗi layout/typography trước closeout.
- [x] Nếu có finding, gửi `[REFACTOR_PROMPT]` trong cùng conversation, nêu file, lỗi, cách xác minh và giới hạn phạm vi.
- [x] Áp dụng giới hạn hai vòng thất bại cùng vấn đề theo skill; không tự chuyển model.
- [x] Chỉ Codex chốt task sau khi đủ bằng chứng; chưa kiểm tra được thì ghi rõ `needs deeper review`.

## Kế hoạch xác minh

Lệnh dự kiến từ root; xác nhận profile/toolchain trong repository trước khi chạy:

```powershell
mvn -pl client -am -DskipTests package
mvn -pl client -am test
```

Nếu repo có Maven Wrapper hoặc profile JavaFX riêng, dùng cấu hình có sẵn. Không thay build config chỉ để làm check pass. Tóm tắt lỗi môi trường và bằng chứng thay thế nếu có; không báo pass cho check chưa chạy.

Kiểm tra hành vi:

1. FXML tải thành công, không còn binding tới node đã bỏ.
2. Mỗi thuật toán được hỗ trợ xuất hiện đúng trong bộ chọn tương ứng.
3. Chọn từng thuật toán → mở đúng màn hình → thuật toán được chọn đúng.
4. Quay về Tổng quan, đổi lựa chọn và mở lại màn hình đã cache → lựa chọn mới được áp dụng.
5. Đổi thuật toán trực tiếp tại màn hình đích vẫn hoạt động; không tự chạy khi điều hướng.
6. Hai nút trên thẻ cũ vẫn điều hướng đúng, không vô tình áp dụng lựa chọn cũ không liên quan.

Kiểm tra trực quan:

- Cửa sổ như ảnh tham chiếu khoảng 1366×900 và kích thước nhỏ nhất ứng dụng hỗ trợ.
- Không tràn ngang, cắt chữ, chồng control; cuộn được nếu chiều cao thiếu.
- Chữ tăng 1px theo từng vai trò; màu đúng; selected/hover/focus và bàn phím hoạt động.
- Landing và các màn hình khác không bị ảnh hưởng bởi CSS dùng chung.
- Chụp ảnh Tổng quan sau thay đổi và lưu đường dẫn bằng chứng trong báo cáo.

Chỉ thêm test cho hành vi mới có ý nghĩa, ưu tiên lựa chọn/điều hướng và trường hợp cache; không viết test chỉ so khớp literal CSS hoặc lặp lại cấu trúc FXML.

## Tiêu chí nghiệm thu

- [x] Chỉ còn hai phần chính đúng thứ tự: “Tổng quan hệ thống”, “Run IT, NOW!”.
- [x] Phần trên có hai bộ chọn thuật toán và hai hành động đúng bài toán.
- [x] Thuật toán được truyền chính xác, không gây reset sai hoặc tự chạy.
- [x] Hai thẻ cũ được dời xuống phần dưới và có giao diện đồng bộ.
- [x] Không còn ba chip và bảng trạng thái hệ thống.
- [x] Dữ liệu mẫu không được trình bày như kết quả thực tế.
- [x] Đạt palette, typography +1px và tinh giản nội dung theo quy tắc trên.
- [x] Có bằng chứng build, kiểm tra hành vi và kiểm tra trực quan; mọi hạn chế được nêu rõ.
- [x] Diff đúng phạm vi và không ghi đè thay đổi có sẵn.

## Prompt giao việc cho Antigravity

```text
Thực hiện task TQ-01 trong D:\AlgoVisual theo TongQuan.md.
Người dùng yêu cầu dùng Antigravity Task Runner cho task này.
Đọc quy tắc repository áp dụng, sau đó đọc toàn bộ TongQuan.md.
Tuân thủ Read Scope, Write Scope, nội dung bị cấm và tiêu chí nghiệm thu.
Khảo sát code hiện tại trước khi chọn cách tái sử dụng bộ chọn thuật toán.
Triển khai đầy đủ giao diện và truyền lựa chọn đến Graph/CPU, gồm trường hợp cache.
Bảo toàn mọi thay đổi có sẵn; không sửa module backend/core/protocol hoặc global theme.
Không chỉnh tài liệu closeout toàn cục, không tự đánh dấu task đã review, không commit/push.
Thực hiện các check phù hợp và báo bằng chứng thật; không suy ra thành công từ exit code đơn lẻ.
Tiếp tục trong phạm vi đã giao, chỉ báo blocker khi thực sự thiếu đầu vào hoặc cần mở rộng phạm vi.
Kết thúc bằng: kết quả, file thay đổi, hành vi đã thực hiện, lệnh/check và kết quả,
đường dẫn ảnh kiểm tra giao diện, rủi ro hoặc check chưa chạy, điểm Codex cần review.
```

Khi chạy: mở conversation mới, truyền model đã xác minh rõ ràng ở mỗi lần gọi. Chỉ dùng `--continue` cho refactor/follow-up của chính `TQ-01`. Không khởi chạy agent hoặc conversation song song.

## Task Run Manifest và closeout

| Task | Trạng thái | Conversation | Model | Vòng refactor | Kết quả / bằng chứng |
| --- | --- | --- | --- | --- | --- |
| TQ-01 | complete — reviewed | 6ad87a7e-1e17-4f98-bb4f-177c41dde0bf | gemini-3.8-flash-high (đã xác minh bằng agy models) | 1 | Baseline eb7e08c0b1d73143ab7ee4c830093960ead7b3da; mã nguồn sạch, TongQuan.md untracked có sẵn. Review cuối pass; build package pass; 91 test client pass; ảnh sáng/tối/compact đã kiểm tra |

### Review vòng 1 — Codex, 2026-10-17

- Build độc lập bằng `.\mvn.cmd -pl client -am -DskipTests package`: BUILD SUCCESS.
- Đã mở main.fxml/controller thật trong cửa sổ review riêng, quan sát 1366×900 và 1000×680, sáng/tối. Không thực hiện đăng nhập; chưa nghiệm thu RPC có phiên đăng nhập.
- Findings gửi lại cùng conversation: luồng initialize còn tự submit tính toán trước khi áp dụng lựa chọn; CPU selected trong light theme bị CSS dùng chung ghi đè; còn mô tả/labelling lặp; cần kiểm tra compact khi sidebar mở rộng; test cần await FX assertions, chứng minh không submit, bỏ đường dẫn profile cá nhân và không nuốt lỗi chụp ảnh.
- CLI print timeout sau 20 phút là hết thời gian chờ, không phải hết quota. Đã tiếp tục đúng conversation với model giữ nguyên.
- Cửa sổ review và công cụ tạm nằm trong `target/tq-review/`, không thuộc mã production.

Codex ghi audit sau review: baseline, file đã đổi, check pass/fail, ảnh UI, finding còn lại và kết luận `pass / needs refactor / blocked / needs deeper review`. Nếu hết quota, lưu checkpoint có conversation, model, công việc còn lại và dừng; chỉ tiếp tục khi người dùng yêu cầu, không tạo lịch tự chạy lại.


### Nghiệm thu cuối — Codex, 2026-10-17 01:22 (Asia/Saigon)

**Kết luận: PASS.** Task TQ-01 đã hoàn tất sau một vòng refactor trong cùng conversation và bước dọn định dạng/kiểm chứng cuối của Codex. Không commit hoặc push.

Kết quả:

- Hai phần đúng thứ tự; đã bỏ ba chip và bảng trạng thái; hai thẻ cũ nằm dưới “Run IT, NOW!” với nhãn dữ liệu mẫu.
- Hai thuật toán đồ thị Dijkstra/A* và sáu thuật toán CPU lấy theo chức năng đang có; chọn thuật toán rồi mở áp dụng đúng, gồm cả màn hình cache. Không tự submit tính toán khi mở từ Tổng quan; Run/Reset và điều hướng trực tiếp vẫn giữ hành vi hiện tại.
- Màu, typography +1px, selected/focus và độ đặc hiệu CSS đã được review. CSS thay đổi giới hạn trong Tổng quan, phần Landing dùng chung được bảo toàn.
- Đã xem ảnh render sáng/tối, compact và sidebar mở rộng. Audit độc lập không ép trạng thái: 1366px → vùng Tổng quan 1098px/hai cột; 1000px → 724px/một cột; trở lại 1366px → hai cột.
- Sau khi người dùng thoát chế độ điều khiển, không gửi thêm thao tác chuột/bàn phím. Kiểm tra cuối bằng test JavaFX/FXML thật và xem ảnh render; không thực hiện đăng nhập GUI thủ công.
- Codex chuẩn hóa lỗi CRCRLF phát sinh trong file agent sửa; cập nhật chú thích breakpoint 820px, cỡ badge 13px và bỏ thao tác ép layout trong test ảnh để assert cơ chế tự xếp cột.

| Check | Kết quả | Bằng chứng |
| --- | --- | --- |
| `.\mvn.cmd -pl client -am -DskipTests package` cuối | BUILD SUCCESS | `target/tq-review/final-build.log` |
| `.\mvn.cmd -pl client -am test` lần đầu | Protocol 111/core 19/server 206 đạt; client lỗi timing logo | `target/tq-review/tests.log`; không coi lần này là full reactor pass |
| `.\mvn.cmd -pl client -Dtest=Shell03RegressionTest test` | 6/6 đạt | `target/tq-review/logo-recheck.log` |
| `.\mvn.cmd -pl client test` sau refactor | 91 test, 0 failure/error/skip | `target/tq-review/client-final-tests.log`; gồm cả test logo |
| `.\mvn.cmd -pl client -Dtest=OverviewVisualCaptureTest,OverviewAlgorithmSelectionTest test` sau tinh chỉnh cuối | 5 test, 0 failure/error/skip | `target/tq-review/overview-final-tests.log` |
| `git diff --check` | Đạt | Không có lỗi whitespace |
| Audit tự đổi bố cục 1366→1000→1366 | Đạt, false→true→false | `target/tq-review/TqRenderAudit.java`, `target/tq-review/audit-auto-1000.png` |

Ảnh giao diện cuối (artifact sinh trong target, không commit):

- `client/target/screenshots/tq-01/01_overview_desktop_light_1366x900.png`.
- `client/target/screenshots/tq-01/02_overview_desktop_dark_1366x900.png`.
- `client/target/screenshots/tq-01/03_overview_compact_light_960x600.png`.
- `client/target/screenshots/tq-01/04_overview_stacked_sidebar_expanded_1000x680.png`.

Phạm vi cuối: 7 file production thuộc client và 2 file test Tổng quan; tài liệu này do Codex cập nhật. Không sửa root src, backend/core/protocol, global theme hoặc cấu hình build. Không có finding nghiêm trọng còn mở. Số liệu ở phần dưới vẫn là dữ liệu mẫu theo phạm vi Phase; mở lại client để nạp giao diện mới.

## TQ-02 — Điều chỉnh giao diện theo phản hồi ngày 2026-10-17

- Trạng thái: complete — reviewed; task mới sau khi TQ-01 đã đóng, không sửa lại lịch sử nghiệm thu TQ-01.
- Executor: Antigravity, model gemini-3.8-flash-high đã xác minh; conversation mới, tuần tự.
- Read Scope: overview.fxml, home.css, ThemeManager và OverviewVisualCaptureTest.
- Write Scope của Antigravity: chỉ `client/src/main/resources/com/algorithmstudio/view/overview.fxml` và `client/src/main/resources/com/algorithmstudio/css/screens/home.css`.
- Baseline: toàn bộ thay đổi TQ-01 chưa commit được bảo toàn; snapshot hai file trước lượt này tại `target/tq-02/home.before.css` và `target/tq-02/overview.before.fxml`.
- [x] Nút CPU dạng pill, bo góc 18px; selected lavender nhạt, chữ rõ, focus nhận biết được.
- [x] Bỏ sáu Separator dọc giữa các thông tin; giữ nhãn, số liệu và khoảng cách.
- [x] Tiêu đề “Run IT, NOW!” tăng từ 17px lên 19px.
- [x] Background vùng tab Tổng quan `#E9E9EA`; không đổi nền card hoặc tab khác.
- [x] Render bằng test có sẵn, review diff so với snapshot và xem ảnh sáng/tối/compact; Codex nghiệm thu sau kiểm tra.


### Nghiệm thu TQ-02

- Kết luận: PASS; conversation `4697bf3f-35eb-4c50-84be-f8e56a90231e`, model `gemini-3.8-flash-high`, một vòng refactor.
- Review phát hiện font 19px bị rule section-title ghi đè và tiêu đề ngoài card quá nhạt trên nền sáng ở theme tối. Đã sửa độ đặc hiệu selector và màu tiêu đề trong cùng conversation.
- `.\mvn.cmd -pl client -Dtest=OverviewVisualCaptureTest test`: 1 test, 0 failure/error/skip, BUILD SUCCESS.
- `.\mvn.cmd -pl client -DskipTests package`: BUILD SUCCESS; log `target/tq-02/build.log`.
- Audit JavaFX computed style (sáng/tối): Run IT, NOW! = 19px; nền #E9E9EA; tiêu đề #5A6399; pill radius 18px, selected #CDD2E7; số Separator = 0. Bằng chứng `target/tq-02/style-audit.log`.
- Render độc lập xác minh responsive 1366→1000→1366. Ảnh compact trong test có thể chụp giữa các lượt layout; ảnh audit ổn định không bị cắt. Không thực hiện thao tác điều khiển máy.
- Đã review diff với snapshot TQ-01; lượt này chỉ sửa 2 file CSS/FXML, không sửa logic, test hoặc theme toàn cục. `git diff --check` đạt; không commit/push.
- Ảnh cuối: `target/tq-02/overview-light.png`, `target/tq-02/overview-dark.png`, `target/tq-02/overview-compact.png`.

## TQ-02-FIX1 — Sửa chữ nút bị cắt và cập nhật Dark mode

- Trạng thái: complete — reviewed. Follow-up của TQ-02 đã nghiệm thu; ghi nhận lỗi lọt review ở chiều cao chữ nút, không mở lại hay sửa lịch sử task cũ.
- Executor: Antigravity, Gemini 3.8 Flash (High), conversation mới; Codex review/closeout.
- Read Scope: CSS/FXML Tổng quan, base components.css, ThemeManager và test render hiện có.
- Write Scope: home.css và overview.fxml trong client. Không sửa global theme, Java, test hoặc các module khác.
- Baseline: giữ nguyên mọi thay đổi chưa commit của TQ-01/TQ-02; snapshot hai file trong target/tq-03/.
- [x] Sửa cả bốn nút: không cắt chữ/dấu tiếng Việt, giữ font14px và icon. Nguyên nhân base height32px + padding dọc16px; tăng min/pref height40px và padding dọc6px hoặc cách tính tương đương.
- [x] Dark mode Tổng quan: Background #0A0C21, Foreground chính #B6BCD4; tone card/strip/control tối tương thích, selected rõ.
- [x] Giữ light mode, tiêu đề Run IT NOW19px, pill18px, không separator và logic điều hướng.
- [x] Build/test render và kiểm tra text bounds/computed styles, ảnh sáng/tối/compact trước nghiệm thu.
- Không có task downstream nào được mở bởi follow-up này; không commit/push.


### Nghiệm thu TQ-02-FIX1 — 2026-10-17

- PASS. Conversation `98673b23-7c93-4cb2-94dc-cc5b750fe257`, model `gemini-3.8-flash-high`, 0 vòng refactor. Codex review diff, dọn một dòng trống cuối CSS, kiểm chứng độc lập và đóng task.
- Lượt này chỉ sửa `client/src/main/resources/com/algorithmstudio/css/screens/home.css`; đối chiếu snapshot `target/tq-03/home.before.css`. FXML, Java, test và các thay đổi TQ-01/TQ-02 được bảo toàn. Không commit/push.
- Cả bốn nút cao tối thiểu/ưu tiên 40px, padding dọc 6px, giữ font14px, nhãn, icon và focus.
- Dark mode Tổng quan: nền #0A0C21, chữ/icon chính #B6BCD4, card #11152F, strip/control #181D3A, selected pill #30395F. Nền sáng và các tính năng trước đó giữ nguyên.
- Test `.\mvn.cmd -pl client -Dtest=OverviewVisualCaptureTest test`: BUILD SUCCESS; 1 test, 0 failure/error/skip.
- Build `.\mvn.cmd -pl client -DskipTests package`: BUILD SUCCESS; log `target/tq-03/build.log`.
- Audit JavaFX độc lập `target/tq-03/Tq03Audit.java`: PASS sáng/tối × 1366/1000px. Đo đủ chiều cao toàn bộ glyph tiếng Việt và chiều rộng chữ + icon + padding cho cả bốn nút; không bị rút gọn nhãn. Xác minh nền, màu chữ tiêu đề và font19px thực tế. Log `target/tq-03/style-text-audit.log`.
- Đã xem ảnh sáng/tối/cửa sổ nhỏ từ FXML/controller thật; không thao tác điều khiển máy. Ảnh: `target/tq-03/overview-light-1366.png`, `target/tq-03/overview-dark-1366.png`, `target/tq-03/overview-dark-1000.png`.
- `git diff --check`: đạt sau dọn EOF. Không còn finding thuộc phạm vi task.
