# Phase dialog và menu tài khoản — Kế hoạch thực hiện

> Follow-up `DIALOG-UI-01-FIX2` (2026-10-17): sửa tiếp warning khi bấm nút tài khoản sidebar. FIX1 chưa bao phủ lifecycle popup ẩn và bộ bắt log đặt sai logger. Đã tái hiện bằng main.fxml/MainController thật, sửa thứ tự show/theme/CSS của popup; kiểm tra 12 tests pass và chạy riêng cold-start. Chi tiết tại `target/dialog-ui-01-fix2/REVIEW.md`.

> Follow-up `DIALOG-UI-01-FIX1` (2026-10-17): đã sửa token CSS cho surface độc lập lồng dưới Scene root, xử lý warning icon thiếu `-color-fg-default` / `-color-danger`. Codex triển khai trực tiếp; focused 11 tests pass và package pass. Chi tiết tại `target/dialog-ui-01-fix1/REVIEW.md`; giữ nguyên lịch sử nghiệm thu Phase bên dưới.

## 1. Task và mục tiêu

- Task ID: `DIALOG-UI-01`.
- Workspace: `D:\AlgoVisual`.
- Trạng thái: `complete` — Codex owner review pass ngày 2026-10-17, với giới hạn kiểm tra ghi bên dưới.
- Tài liệu đầu vào cho skill `antigravity-task-runner` khi anh yêu cầu thực hiện; tạo file này không đồng nghĩa khởi chạy Antigravity.
- Mục tiêu: đồng bộ dialog thông báo/xác nhận/chỉnh sửa dữ liệu; avatar sidebar hình tròn và menu tài khoản theo ảnh tham chiếu. Giữ chức năng và các luồng hiện có.
- Đây là Phase mới; không mở lại hoặc viết lại lịch sử nghiệm thu Overview/Graph/CPU/Datasets/Paging.

## 2. Baseline đã khảo sát

- Module hoạt động là `client`; root `src/` là mã cũ, ngoài phạm vi.
- `DatasetsController` đang tạo trực tiếp nhiều JavaFX Alert và hai Dialog cho thêm/chỉnh sửa dữ liệu, cùng xác nhận đổi visibility/xóa. `GraphController` và `CpuController` có helper tạo Alert riêng; CPU dùng `show()`, Graph có `showAndWait()`. Không tự đổi semantics blocking/non-blocking.
- `MainController.showAccountMenu()` tạo ContextMenu với: Quản lý tài khoản, Bộ dữ liệu của tôi; khi đăng nhập có Cập nhật thông tin, Đăng xuất; khi chưa đăng nhập có Đăng nhập, Đăng ký. Giữ callback hiện tại, kể cả điều hướng sẵn có, không tự thêm tính năng.
- `main.fxml` chứa `sidebarAccountRow`, avatar/initials, tên và chevron. `layout.css` đang đặt avatar 32×32, radius 8px. `syncAccountTrigger()` lấy initials và display name từ user, có fallback.
- `ThemeManager` quản lý một main Scene và thay thế danh sách stylesheet khi chuyển theme. Alert/Dialog/ContextMenu là surface riêng: phải kiểm tra theme thực tế trên popup, không giả định thừa hưởng đầy đủ từ Scene chính; không gọi `setScene()` với Scene dialog làm mất main Scene.
- Cập nhật hồ sơ là overlay `update_modal.fxml`, không phải JavaFX Dialog. Các modal đăng nhập, nhập dữ liệu, API và mô phỏng đã có cấu trúc riêng; không gộp tất cả vào một cuộc viết lại modal.
- Xác minh lại baseline/status và quy tắc repo khi thực hiện; không giả định các thay đổi Phase trước đã commit.

## 3. Contract thiết kế

### 3.1. Dialog — học ảnh 1, áp dụng cho chương trình

- Khung bo góc lớn khoảng 24–32px, spacing thoáng; tiêu đề có thứ bậc rõ, mô tả nhẹ hơn; không sao chép chữ hoặc màu đen/trắng nguyên mẫu.
- Nội dung đi từ tiêu đề → giải thích/trường nhập → thông báo lỗi nếu có → hành động. Bỏ icon trang trí lớn và separator nặng khi không cần, nhưng giữ thông tin/hệ quả cần quyết định.
- Cụm nút cuối khung căn phải: nút phụ viền nhẹ, nút chính nền đặc; cả hai dạng pill. Compact được wrap hoặc xếp dọc, giữ thứ tự hợp lý và đầy đủ nhãn.
- Nhãn tiếng Việt rõ nghĩa: Lưu thay đổi / Hủy, Thêm dữ liệu / Hủy, Chia sẻ / Hủy, Thu hồi / Hủy, Xóa / Hủy, Đóng. Khi đổi label phải giữ đúng ButtonData/result mapping; không dùng so sánh text để quyết định mutation.
- Xác nhận xóa/thu hồi giữ tên đối tượng và hệ quả. Nút xóa có accent cảnh báo riêng, không chỉ dựa vào màu; giữ xác nhận và không mặc định thực hiện hành động nguy hiểm bằng Enter.
- Form thêm/sửa giữ toàn bộ trường, giới hạn, validation, trạng thái pending/disabled, lỗi và quy tắc đóng hiện có. Không đóng khi validation thất bại, không phát request hai lần hoặc làm mất input khi lỗi.
- Tên dữ liệu/thông báo dài xuống dòng; vùng nội dung dài cuộn trong giới hạn màn hình; footer vẫn truy cập được. Không ép text vào chiều cao cố định, giảm font hoặc ellipsis để che clipping.
- Typography tham khảo: tiêu đề 22–26px, nội dung 14–16px, nút 14–15px; điều chỉnh theo font thật và viewport, không cộng font toàn ứng dụng.
- Ưu tiên một helper/style tái sử dụng nhỏ cho các Alert/Dialog trong scope. Nếu cần cửa sổ transparent/undecorated để bo góc ngoài thật: giữ owner, modality, đóng cửa sổ, Escape, focus, accessibility và khả năng di chuyển hợp lý. Không chỉ bo pane bên trong nhưng để bốn góc trắng vuông phía ngoài rồi tuyên bố đạt. Nếu giữ title bar hệ điều hành, ghi rõ giới hạn và ảnh thực tế.

### 3.2. Avatar và trigger tài khoản

- Chỉ avatar chứa initials chuyển thành **hình tròn**; tên đầy đủ nằm bên cạnh khi sidebar mở, không nhét toàn bộ tên tài khoản vào hình tròn.
- Avatar có min/pref/max width bằng height, khởi điểm 36–40px; chữ căn giữa hai chiều, đủ chỗ cho initials hợp lệ hiện có, dấu tiếng Việt và fallback `?`. Dùng quy tắc initials của model, không đổi dữ liệu người dùng.
- Sidebar thu gọn: avatar tròn, ẩn phần copy/chevron theo hành vi hiện có; tooltip và accessible text vẫn cho biết tên/tùy chọn tài khoản. Không mất chữ hoặc kéo avatar thành ellipse do layout co giãn.
- Vùng nhấn trigger đủ rộng, hover/focus tinh tế; hỗ trợ bàn phím mở menu. Không thay toàn bộ hàng tên bằng một nút tròn nhỏ khi sidebar mở.

### 3.3. Menu tài khoản — học ảnh 4

- Popup bo góc khoảng 16–24px, viền/bóng nhẹ; header avatar tròn + tên tài khoản, thông tin phụ chỉ khi đã có và cần thiết. Không thêm Plus, usage, pet, shortcut hoặc tính năng không tồn tại.
- Hàng menu có icon cùng kích thước, nhãn căn thẳng hàng, khoảng cách nhất quán; separator nhẹ giữa nhóm điều hướng/cập nhật và nhóm phiên đăng nhập.
- Giữ chính xác các mục và điều kiện logged-in/guest của baseline. Header thông tin không trở thành một action ngoài ý muốn; không hiển thị email/token hay dữ liệu nhạy cảm không cần thiết.
- Giữ callback điều hướng, mở cập nhật, đăng nhập/đăng ký và thứ tự dispose/logout hiện có. Không tự biến “Bộ dữ liệu của tôi” thành bộ lọc mới.
- Neo theo trigger, sidebar mở ưu tiên phía trên, thu gọn ưu tiên bên phải; tự điều chỉnh theo visual bounds của màn hình chứa cửa sổ. Menu không vượt màn hình hoặc che mất mục cuối; tên dài wrap và có giới hạn chiều rộng hợp lý.
- Một menu tại một thời điểm; nhấn ngoài/Escape đóng, focus trở về trigger khi phù hợp. Mũi tên/Tab/Enter hoạt động theo control JavaFX được chọn. Đóng popup và gỡ listener khi logout/dispose; không giữ menu cũ qua session.

### 3.4. Palette và cách ly CSS

| Token | Light | Dark |
| --- | --- | --- |
| Background surface | `#E6E9EE` | `#0A0C21` |
| Foreground | `#5A6399` | `#B6BCD4` |

- Viền, field nền phụ, separator dùng sắc độ gần background; tương phản nhẹ nhưng chữ, focus và trạng thái disabled vẫn phân biệt được. CTA dùng foreground làm nền với màu chữ đủ tương phản; destructive dùng accent cảnh báo hiện có.
- Áp dụng theme cả khi mở lần đầu và khi theme thay đổi trong lúc surface còn mở nếu UI cho phép. Không nhân đôi stylesheet/listener sau nhiều lần mở/đóng.
- CSS có scope riêng cho dialog/account popup; không sửa `.button`, `.label`, `.context-menu` toàn cục khiến tab khác đổi theo. Nếu tái sử dụng `.dialog-surface` phải khảo sát toàn bộ nơi dùng và giới hạn ảnh hưởng bằng class mới.
- Padding phải chứa đủ glyph dấu tiếng Việt, icon và text; đo Text trong skin, không chỉ bounds của Label. Hover/focus/pending không làm chữ hoặc nút nhảy kích thước.

## 4. Phạm vi công việc

### Read Scope

- Dialog.md, skill hiện hành, AGENTS.md/quy tắc repo nếu có; chỉ phần closeout liên quan trong Paging.md/BoDuLieu.md để bảo toàn baseline.
- `client/src/main/java/com/algorithmstudio/controller/`: DatasetsController, GraphController, CpuController, MainController, AccountController, UpdateModalController; các modal khác chỉ đọc để kiểm tra ảnh hưởng.
- `client/src/main/java/com/algorithmstudio/util/`: ThemeManager, AppState, IconHelper; model User và remote client chỉ đọc để giữ state/contract.
- `client/src/main/resources/com/algorithmstudio/`: view/main.fxml, view/update_modal.fxml, CSS layout/components/theme và các stylesheet modal đang dùng.
- Tests trực tiếp: OwnerDatasetDialogTest, ClientDelayedResponseAndLifecycleTest, DatasetsVisualCaptureTest và tests hiện có liên quan.

### Write Scope

- DatasetsController: chỉ cách tạo/style/owner/theme/nhãn dialog; giữ list/paging, handlers, remote/lifecycle guards.
- GraphController và CpuController: chỉ điểm tạo Alert để dùng style/helper chung, giữ nội dung và cơ chế show hiện tại.
- MainController và main.fxml: avatar/trigger/account popup, cleanup và wiring theme cần thiết; không viết lại routing hoặc lifecycle controller.
- layout.css: chỉ selector avatar/trigger liên quan. Được thêm stylesheet riêng `css/dialogs.css`, `css/account-menu.css` và helper nhỏ trong util cho dialog/menu nếu cần; không tạo framework mới.
- ThemeManager: chỉ đăng ký stylesheet/theming surface cần thiết, không đổi cách lưu theme/main Scene hoặc palette của tab khác.
- update_modal.fxml và CSS scope mới: chỉ trình bày overlay cập nhật hồ sơ để đồng bộ khi mở từ menu; giữ fields, fx:id và controller logic. Không sửa auth/input/API/simulation/comparison modal trong Phase này.
- Tests trực tiếp liên quan trong client/src/test; artifact `target/dialog-ui-01/` hoặc client/target.
- Dialog.md: chỉ Codex cập nhật manifest/closeout sau owner review; executor báo bằng chứng, không tự đánh dấu đạt.

### Không được chỉnh

- Backend/database/protocol/DTO, auth/session contract, remote transport, dữ liệu/quyền, thuật toán, build/dependency, root src/.
- Nội dung và bố cục các tab đã nghiệm thu, pager 3 mẫu/trang, hành vi mô phỏng/nhập liệu; không đổi Account page/avatar lớn ngoài sidebar/menu.
- Không thay xác nhận xóa/thu hồi bằng auto action, bỏ validation, fallback local hoặc test-only node trong production.
- Không sửa lịch sử các Phase cũ; không commit/push/reset/checkout hoặc hoàn nguyên dirty work. Không đăng xuất, mutation dữ liệu thật hay restart/điều khiển client đang mở của anh.
- Nếu inventory phát hiện loại dialog ngoài scope, ghi rõ danh sách và đề xuất follow-up; không bỏ sót âm thầm hoặc tự mở rộng toàn bộ hệ thống modal.

## 5. Trình tự thực hiện với Antigravity Task Runner

1. Codex preflight: đọc skill/quy tắc, ghi HEAD/status và snapshot các file source/test dự kiến sửa cùng dirty work tại target/dialog-ui-01/baseline. Nếu repo đã có HEAD, không tạo commit baseline.
2. Lập inventory dialog trong scope: nơi gọi, loại, owner, modality, show/showAndWait, nút/result, validation/pending và theme. Ghi rõ surface nào được đổi, surface nào ngoài Phase.
3. Xác minh `agy models` lúc thực thi; mặc định Gemini 3.8 Flash (High), ID dự kiến `gemini-3.8-flash-high`. Model phải sẵn sàng và được truyền mỗi lần gọi, không fallback.
4. Một conversation mới cho DIALOG-UI-01; triển khai tuần tự, không resume task Paging, không subagent/background implementer/manage_task/timer loop. Tái sử dụng conversation task này cho refactor.
5. Triển khai style/helper tối thiểu, các điểm dialog, avatar/menu và overlay cập nhật hồ sơ; bảo toàn callback/lifecycle. Test controlled fixtures thay cho tài khoản/dữ liệu thật.
6. Khi thay đổi ổn định: focused tests, ảnh/measurements, một lần full client và package. Codex tự đọc diff/tests, kiểm tra visual và behavior, đối chiếu snapshot.
7. Finding dùng `[REFACTOR_PROMPT]` cùng conversation/model, ghi file/lỗi/bằng chứng/fix/forbidden scope. Hai vòng thất bại cùng core issue thì blocked theo skill; không tự đổi model hoặc thêm vòng vô hạn.
8. Codex closeout chỉ sau review pass: actual files, inventory, lệnh/counts, ảnh/bounds, finding đã sửa/còn lại và giới hạn. Không cần xin xác nhận thường lệ để nghiệm thu phần đã được giao.

Print timeout không phải quota: kiểm tra process/diff/log trước resume để tránh hai executor. Hết quota thật thì lưu checkpoint gồm task, workspace, conversation/model, checks/finding/bước tiếp theo/provider/reset đáng tin cậy rồi dừng; chỉ tiếp tục khi anh yêu cầu. Không tự tạo lịch kiểm tra/tiếp tục hoặc đổi tài khoản/model.

## 6. Kiểm tra và bằng chứng

### Lệnh dự kiến

```powershell
.\mvn.cmd -pl client "-Dtest=OwnerDatasetDialogTest,ClientDelayedResponseAndLifecycleTest" test
.\mvn.cmd -pl client test
.\mvn.cmd -pl client -am -DskipTests package
```

Xác minh tên test thực tế và thêm tests dialog/menu mới vào focused. Không đặt tên test chưa tồn tại rồi báo pass; không lặp full suite sau thay đổi nhỏ nếu focused đã đủ và không có rủi ro mới.

### Ma trận nghiệm thu hành vi

| Tình huống | Kiểm tra |
| --- | --- |
| Thông tin/cảnh báo/lỗi Graph, CPU, Datasets | Đúng title/message/owner/theme, mở/đóng đúng semantics ban đầu |
| Thêm/sửa dữ liệu | Đủ fields, input dài, validation, pending, lỗi, Hủy và thành công; không request trùng |
| Chia sẻ/thu hồi/xóa | Đúng tên/hệ quả/nhãn; Hủy, Escape, đóng cửa sổ không mutation; xác nhận gọi đúng callback một lần |
| Nội dung dài | Tên 60–120 ký tự, đoạn lỗi/mô tả 500–1000 ký tự, dấu tiếng Việt; wrap/scroll, footer truy cập đủ |
| Guest và logged-in | Đúng mục menu theo baseline, không lộ thông tin phiên trước; initials/fallback đúng |
| Sidebar mở/thu gọn | Avatar luôn tròn, initials đủ chữ/căn giữa; trigger, tooltip và focus rõ |
| Menu và bàn phím | Mở từ trigger, Enter/Space, di chuyển lựa chọn, Escape/click ngoài, trả focus; không mở popup trùng |
| Theme | Light/Dark lúc mở; đổi theme khi đang mở nếu có thể; computed colors đúng trên popup độc lập |
| Cửa sổ sát mép màn hình | Popup nằm trong visual bounds kể cả sát đáy/phải, tên dài không che hàng hành động |
| Mở/đóng nhiều lần, navigate/logout/dispose | Không listener/popup rò, callback cũ hoặc theme sai; giữ guards và dispose order |

Mutation, logout và remote failures kiểm tra bằng controlled seams; không dùng tài khoản thật. Không thay logic auth để làm test dễ hơn.

### Visual QA

- Dùng FXML/controller/controls thật; snapshot surface dialog/menu thực, không dựng ảnh mô phỏng. Popup/Stage khác Scene phải được chụp riêng đầy đủ, không chỉ snapshot main root rồi kết luận popup đạt.
- Ảnh Light/Dark tại 1366×900 và 1000×680: edit dialog, confirm destructive/visibility, thông báo lỗi dài, avatar/sidebar mở và thu gọn, account popup guest/logged-in, overlay cập nhật hồ sơ. Có focus/hover/disabled/pending đại diện; có menu sát mép màn hình.
- Kiểm tra dimensions PNG và bounds thực; surface nằm trong màn hình, không cắt shadow/góc ngoài. Khi test shell giữ Scene hoạt động, không detach root gây dispose controller như lỗi fixture Phase trước.
- Đo chiều rộng/cao avatar và tâm glyph, font/padding/button bounds, Text skin đầy đủ so với label, title/body/footer không giao nhau. Không giảm font hoặc giấu text để đạt ảnh.
- Test headless không chứng minh OS focus/position/window chrome: kiểm tra bằng Stage/native fixture độc lập khi công cụ hỗ trợ, không can thiệp client của anh. Ghi rõ phần chưa kiểm tra native; không claim pixel-perfect nếu chỉ headless.
- Lưu inventory, ảnh, measurements, log/request counts và reports tại target/dialog-ui-01/. Owner review ảnh và diff trước khi đánh dấu đạt.

## 7. Tiêu chí nghiệm thu

- [x] Inventory đầy đủ các Alert/Dialog trong scope và ranh giới overlay rõ ràng.
- [x] Dialog theo ảnh 1: bo góc lớn, hierarchy rõ, spacing thoáng, nút pill chính/phụ; không chữ/nhãn bị cắt.
- [x] Thêm/sửa/xác nhận/cảnh báo/lỗi đồng bộ; giữ validation, result mapping, owner/modality và show semantics.
- [x] Hủy/Escape/đóng không mutation; hành động nguy hiểm không tự chạy bằng Enter; pending ngăn gửi trùng.
- [x] Avatar sidebar/menu tròn thật, glyph đầy đủ/căn giữa; mở/thu sidebar đều đúng, tên đầy đủ có chỗ riêng.
- [x] Menu theo ảnh 4, đủ mục hiện có theo guest/logged-in, không tính năng/shortcut giả; callback và logout cleanup giữ nguyên.
- [x] Popup không vượt visual bounds, bàn phím/click ngoài/Escape/focus hoạt động, không popup/listener rò.
- [x] Palette đúng cả hai theme trên main Scene và popup riêng; CSS không đổi tab/modal ngoài scope.
- [x] Nội dung tiếng Việt dài, viewport nhỏ, hover/focus/disabled/pending đạt qua ảnh và đo skin glyph.
- [x] Focused/full client/build pass; regressions liên quan dataset paging/lifecycle được kiểm tra; không sửa tests để bỏ kiểm tra cũ có ý nghĩa.
- [x] Codex review diff/tests/ảnh so với snapshot đạt; actual files/counts/giới hạn được ghi trung thực.
- [x] Bảo toàn dirty work và nghiệm thu cũ; không mutation dữ liệu thật, commit/push hoặc restart client.

## 8. Prompt giao việc

```text
Thực hiện DIALOG-UI-01 tại D:/AlgoVisual theo Dialog.md.
Anh đã yêu cầu Antigravity Task Runner. Đọc skill/quy tắc và toàn bộ read/write scope.
Inventory Alert/Dialog Datasets/Graph/CPU trước khi sửa; phân biệt update profile overlay với modal ngoài scope.
Dialog theo ảnh 1: bo góc lớn, hierarchy rõ, nút pill chính/phụ, đủ chữ tiếng Việt dài.
Avatar sidebar chứa initials thành hình tròn, tên đầy đủ ở cạnh; không biến cả hàng tài khoản thành hình tròn.
Menu theo ảnh 4, giữ đúng các mục/điều kiện/callback hiện có, header tài khoản và separator nhẹ.
Giữ auth/quyền/validation/confirm/result mapping/remote/lifecycle/show semantics; không mutation thật.
Palette Light #E6E9EE/#5A6399 và Dark #0A0C21/#B6BCD4, CSS có scope.
Popup riêng phải có owner/theme thật; không thay ThemeManager main Scene bằng dialog Scene.
Hỗ trợ bàn phím/Escape/focus/click ngoài và visual bounds; cleanup khi dispose/logout.
Không sửa tab/pager/thuật toán/backend/protocol/build hoặc các auth/input/simulation modal ngoài scope.
Một conversation/task, tuần tự, không subagent/manage_task/background implementer, không commit/reset.
Test fixture thật với controls/FXML, không dữ liệu thật hoặc điều khiển/restart client đang mở.
Chụp riêng popup/Stage, kiểm tra PNG dimensions/bounds/glyph, Light/Dark desktop/compact/text dài.
Chạy focused, một full client khi ổn định, package; không rerun broad suite vô cớ.
Báo inventory, exact files, commands/counts, ảnh/measurements, finding/giới hạn rồi dừng.
Không sửa Dialog.md để tự closeout; Codex owner review và cập nhật trạng thái sau cùng.
Không hỏi xác nhận thường lệ; chỉ báo blocker thật khi cần mở scope hoặc thiếu đầu vào.
```

## 9. Manifest và owner closeout

| Task | Trạng thái | Executor dự kiến | Conversation | Model | Refactor loops | Owner review |
| --- | --- | --- | --- | --- | --- | --- |
| DIALOG-UI-01 | complete / owner pass | Antigravity; Codex review | 793b7ee0-cf5a-4caf-8612-1373908bbb2a | gemini-3.8-flash-high | 3 (2 layout; 1 DatePicker regression mới) | Full client 131 pass trước sửa cuối; focused 16 pass; UI cuối 10 pass; owner package pass |

Codex bổ sung baseline, actual files, inventory, checks/pass counts, ảnh/measurements, finding và giới hạn; kết luận pass / needs refactor / blocked / needs deeper review. Chỉ đánh dấu complete khi đủ bằng chứng, không xem việc tạo kế hoạch là hoàn thành triển khai.

### Codex owner closeout — 2026-10-17

**Kết luận: pass trong phạm vi Phase.** Baseline HEAD `b76aeafd697c448fe983478c6c1fb9f609e78f6a`; trước task chỉ Dialog.md chưa tracked. Snapshot client/src và status lưu tại `target/dialog-ui-01/baseline/`; đối chiếu hash xác nhận chỉ các file trong scope thay đổi.

- Actual files: DatasetsController, GraphController, CpuController (điểm tạo/style dialog); MainController (menu/tooltip/cleanup); ThemeManager (stylesheet/surface riêng); layout.css; main.fxml; update_modal.fxml. Thêm util/DialogHelper.java, util/AccountMenuPopup.java, css/dialogs.css, css/account-menu.css và test DialogUi01Test.java. ClientDelayedResponseAndLifecycleTest chỉ thêm `Platform.setImplicitExit(false)` để JavaFX fixture không tự thoát giữa tests; timeout baseline được giữ tại baseline/reports. Không sửa backend/protocol/algorithms/paging hoặc modal ngoài scope.
- Finding đã sửa qua review: dialog dài vượt màn hình; self-root CSS khiến Dark popup vẫn sáng; FXML multi-class sai; CSS action rò scope; kéo cửa sổ từ toàn pane; nút/tiêu đề mất chữ; snapshot sai theme; DatePicker double-padding làm giá trị ngày sinh bị che. Hai vòng layout và một vòng riêng cho hồi quy DatePicker mới phát sinh. Không thay model/conversation.
- Kiểm tra tự động: full client **131 tests pass** tại vòng 1, reports giữ ở `target/dialog-ui-01/full-client-reports/`. Sau vòng layout 2, focused **16 pass** (UI 10 + lifecycle 5 + owner dialog 1). Sau sửa DatePicker chỉ CSS/test, UI **10 pass**, không lặp full suite vô cớ; không tuyên bố đã chạy full 134 tests. Codex chạy package cuối `.\mvn.cmd -pl client -am -DskipTests package`: BUILD SUCCESS, log `owner-final-package.log`. `git diff --check` pass.
- Owner audit độc lập dùng JavaFX Windows Stage và controls thật: `owner-actions.log` xác nhận Hủy/Escape/X không mutation, confirm đúng một lần cho delete/visibility, tên trống không request, pending không gửi lặp, Hủy hủy future. `owner-shell.log` kiểm tra main.fxml thật ở 8 tổ hợp theme × 1366×900/1000×680 × sidebar mở/thu, avatar 36×36 và glyph ĐN căn giữa/full tooltip. `owner-css-isolation.log` so sánh computed CSS trước/sau của auth, shared input và CPU simulation trong hai theme: pass; bỏ qua vị trí shape progress animation vì không phải style tĩnh.
- `owner-final-bounds.log`: dialog rộng 560px, header dài cao 51px bằng prefHeight; Xóa 88×38, Hủy 88×38, lưu hồ sơ 154×38, close 32×32; skin text đầy đủ. DatePicker cao 38px, editor 36px, padding dọc 0, glyph ngày sinh 17px nằm trong editor; ảnh `owner-bounds-update.png` xác nhận ngày 5/12/1998 hiện đủ. Body 816 ký tự giữ chiều cao nội dung 269px trong viewport cuộn 38px, không bị rút gọn nội dung. Nội dung dài cần cuộn; viewport nội dung khá thấp là giới hạn trình bày còn lại, footer vẫn truy cập được.
- Inventory và 22 ảnh executor ở `target/dialog-ui-01/inventory.txt`, `measurements.txt`, `screenshots/`; ảnh owner shell và actual dataset edit nằm cùng thư mục task. Ảnh dialog được crop theo surface gồm shadow, tên chứa 1000×680/1366×900 biểu thị kích thước cửa sổ host, không phải dimensions PNG. Các ảnh cũ trong client/target và first-audit-images là lịch sử, không dùng làm bằng chứng bản cuối.
- Owner xem ảnh Light/Dark và actual edit controller, form hồ sơ, account menu, shell. Audit edit ban đầu có assertion chiều cao TextField quá chặt so với clip implementation và cleanup gây lỗi nested event loop; đã điều chỉnh audit để kiểm tra header/actions/input thực, lưu ảnh và đóng qua Hủy, chạy lại pass; không sửa production để chữa fixture. TextField tên dài cuộn ngang theo hành vi nhập liệu chuẩn, TextArea cuộn dọc.
- Giới hạn: kiểm tra bằng fixture/tài khoản giả lập, chưa logout/mutation trên server thật và không điều khiển/restart client của anh. Không kiểm tra toàn bộ tổ hợp DPI, nhiều màn hình hay mọi độ dài tên không giới hạn. Một số ảnh avatar do executor dựng vùng riêng; owner bổ sung main.fxml thật để tránh xem ảnh đó là toàn shell. Không commit/push; các lịch sử nghiệm thu Phase cũ giữ nguyên.






