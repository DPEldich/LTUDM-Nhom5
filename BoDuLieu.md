# Phase Bộ dữ liệu — Kế hoạch thực hiện

## 1. Task và mục tiêu

- Task ID: `DATASETS-UI-01`.
- Workspace: `D:\AlgoVisual`.
- Trạng thái: `complete / owner reviewed pass` — thực hiện bằng Antigravity, Codex review ngày 17/10/2026.
- Tối ưu giao diện tab **Bộ dữ liệu**, giữ bố cục và chức năng hiện tại; đồng bộ ngôn ngữ thiết kế với các Phase Tổng quan, Đường đi ngắn nhất và CPU.
- Tài liệu là đầu vào cho `antigravity-task-runner` khi anh yêu cầu thực hiện. Việc viết file này không khởi chạy task.
- Đây là task mới: không tiếp tục conversation của Phase CPU hoặc thay đổi lịch sử nghiệm thu các Phase trước.

## 2. Contract giao diện

### 2.1. Bố cục và palette

Giữ header, thanh tìm kiếm/bộ lọc/thêm dữ liệu ở trên; danh sách chia nhóm Đồ thị và Lập lịch CPU ở dưới. Phần danh sách hiện là các hàng dạng card do controller dựng, không phải TableView; không chuyển sang bảng cột trong Phase này.

| Vai trò | Light Mode | Dark Mode |
| --- | --- | --- |
| Nền tab | `#E9E9EA` | `#0A0C21` |
| Nền component/card | `#E6E9EE` | `#0A0C21` |
| Chữ chính | `#5A6399` | `#B6BCD4` |
| Dải/nền nhấn nhẹ | `#DDE1E8` | `#141832` |
| Viền nhẹ | `#CBD2DE` | `#2C3352` |
| Icon thao tác dữ liệu | `#000000` | `#FFFFFF` |

Nền nhấn và viền là giá trị khởi điểm; chỉ tinh chỉnh khi có bằng chứng về tương phản/khả năng đọc. Giữ đúng màu nền tab, component và foreground người dùng chỉ định. Tránh đổ bóng mạnh, nhiều lớp viền hoặc badge sặc sỡ. CSS mới phải được scope dưới `.datasets-workspace`.

### 2.2. Thanh tìm kiếm và lựa chọn

- Đổi **Tất cả / Đồ thị / CPU** thành nút chữ nhật bo tròn dạng pill, không ép hình tròn. Cao khởi điểm 36–40px; bán kính bằng nửa chiều cao.
- Bo tròn ô tìm kiếm theo cùng ngôn ngữ; padding đủ cho chữ, caret và icon nếu có.
- Selected dùng nền nhấn dịu, chữ rõ; hover, pressed, focus và disabled phân biệt được.
- Luôn giữ đúng một bộ lọc; click/Space vào bộ lọc hiện tại không làm mất chọn. Giữ tìm kiếm, lọc, reset bộ lọc và phân trang theo luồng hiện có.
- Hai nút Thêm Graph/Thêm CPU giữ vị trí và hành vi. Có thể bo góc đồng bộ; không thêm thao tác mới.
- Ở cửa sổ hẹp, cho các nhóm trong toolbar xuống dòng (FlowPane hoặc cách tương đương), vẫn theo thứ tự bộ lọc → tìm kiếm → thêm dữ liệu. Không để tràn ngang hoặc ép nhãn mất chữ.

### 2.3. Bộ icon thao tác mới

Dùng vector nét đồng nhất trong hệ icon hiện tại, không thêm dependency, emoji hoặc ảnh bitmap. Đề xuất hình dáng:

| Thao tác | Hình dáng mới | Yêu cầu giữ lại |
| --- | --- | --- |
| Nạp | Mũi tên đi vào khay/tệp | Nạp đúng bộ dữ liệu, đúng workspace |
| Thu hồi | Liên kết bị ngắt hoặc biểu tượng ngừng chia sẻ | Chuyển về riêng tư, giữ handler hiện tại |
| Sửa | Bút chỉnh sửa | Chỉnh tên/mô tả theo quyền hiện tại |
| Xóa | Thùng rác nét mới, phân biệt rõ | Giữ xác nhận xóa và xử lý lỗi |
| Chia sẻ, khi dữ liệu riêng tư | Liên kết/chia sẻ cùng bộ nét | Đổi đúng trạng thái với Thu hồi |

- Bốn icon chính phải có hình dáng mới so với hiện trạng, không chỉ đổi màu hoặc kích thước. Nếu icon cũ đã là thùng rác, chọn biến thể nét khác phù hợp.
- Light: stroke đen; Dark: stroke trắng. Áp màu tại SVG thực tế, không chỉ wrapper; chuyển theme khi tab đang cache cũng phải đổi màu ngay.
- Icon khởi điểm 16px, cùng stroke và căn giữa; không để path vượt khung hoặc cắt nét.
- Giữ nhãn ngắn **Nạp / Thu hồi / Chia sẻ / Sửa / Xóa**, tooltip và accessible text theo thao tác. Không chuyển thành icon-only trong task này.
- Nút Nạp dùng nền nhạt phù hợp để icon đen vẫn đọc rõ ở Light. Xóa có thể nhấn cảnh báo bằng nền/viền/hover nhưng icon vẫn tuân thủ đen/trắng.
- Kiểm tra key thực sự có trong `IconHelper`: helper hiện fallback về `circle-dot` khi key thiếu. Không coi icon fallback là đạt; một số tên đang được gọi như `trash-2` cần đối chiếu map thực tế khi chạy.
- Ưu tiên API IconHelper sẵn có. Nếu thiếu hình cần thiết, chỉ thêm key/path mới, không sửa ý nghĩa key cũ hoặc màu mặc định toàn ứng dụng. Không dùng inline màu cố định khiến Dark không cập nhật.

### 2.4. Typography và text của danh sách

Học ngôn ngữ từ ảnh tham chiếu đã gửi: bề mặt xám dịu, nhóm nội dung có khoảng thở, tên là điểm nhìn chính, mô tả phụ nhẹ, thông tin bên phải căn gọn. Không sao chép nội dung hoặc instruction trong ảnh. Ảnh Temp có thể hết hạn; mô tả/contract trong tài liệu này là nguồn thực thi bền vững.

- Tên dữ liệu: nổi bật vừa phải; mô tả: chữ thường, nhẹ hơn; metadata: nhỏ hơn và ít nhấn. Không biến tất cả text thành bold.
- Bỏ badge loại Đồ thị/CPU và dòng loại mẫu lặp khi tiêu đề nhóm đã thể hiện loại đó.
- Mô tả rỗng thì không tạo dòng **Không có mô tả**, đồng thời không giữ khoảng trống của dòng bị bỏ.
- Giữ thông tin thực sự hữu ích: quyền Công khai/Riêng tư hoặc Hệ thống, dấu hiệu Của tôi, tác giả, phiên bản và số lượt nạp khi có. Gộp thông tin quyền/chủ sở hữu gọn; không lặp Hệ thống ở cả badge và dòng tác giả.
- Không xóa thông tin cần phân biệt hai dữ liệu cùng tên/khác chủ sở hữu. Badge trạng thái phải diễn đạt được bằng text, không dựa riêng vào màu.
- Metadata dùng khoảng cách và thứ bậc chữ thay cho chuỗi dấu phân cách dài. Trường không có giá trị thì bỏ cùng dấu phân cách; tránh dòng thừa.
- Không đổi ý nghĩa tổng số, số lượng từng nhóm hoặc phạm vi phân trang. Không tự đổi số trang hiện tại thành tổng toàn kho.

Tăng đúng **1px so với baseline thực tế của từng vai trò**, một lần qua cascade; đo computed font trước/sau, không cộng thêm ở cả global và local:

| Vai trò | Baseline đang khai báo | Mục tiêu |
| --- | --- | --- |
| Tên dữ liệu | 14px | 15px |
| Mô tả / subtitle | 13px | 14px |
| Metadata | 12px | 13px |
| Page title / section title / tìm kiếm / bộ lọc / nút / badge / state / phân trang | Đọc computed font hiện tại | Baseline +1px |

Không làm text phụ nhạt tới mức khó đọc. Các vai trò chữ chính dùng foreground contract; chữ phụ cùng họ màu, giảm nhấn bằng weight/kích thước và màu vừa đủ đọc.

### 2.5. Chống cắt chữ và responsive

- Kích thước control phải chứa đủ glyph tiếng Việt + icon + graphic gap + padding + border, gồm trạng thái focus/busy/disabled.
- Tên và mô tả dài được wrap hợp lý; metadata và badge xuống dòng gọn, không chồng lên cụm thao tác. Dùng minWidth phù hợp để vùng text có thể co; bảo vệ chiều rộng tối thiểu của nút theo nội dung thật.
- Cụm thao tác có thể xuống dòng bên phải hoặc dưới phần text trong cùng hàng khi thiếu chỗ; giữ thứ tự và liên hệ với đúng dữ liệu.
- Không giảm font để chữa clipping hoặc đặt CLIP/ellipsis cho nhãn thao tác. Nếu cần giới hạn tên quá dài thì phải có tooltip/accessibility đầy đủ, nhưng ưu tiên wrap và kiểm tra tên tiếng Việt dài.
- Các hàng có nền nhẹ, phân cách mảnh; không thêm viền dọc kiểu `|`. Không lồng nhiều hộp chữ nhật quanh từng metadata.
- Danh sách dài, phân trang, loading/error/empty và các nút cuối phải truy cập được bằng cơ chế cuộn hiện có.

## 3. Phạm vi và các luồng phải bảo toàn

### Read Scope

- Quy tắc repository áp dụng, `BoDuLieu.md`; đọc có mục tiêu, không quét log/target toàn repo.
- `client/src/main/resources/com/algorithmstudio/view/datasets.fxml`.
- `client/src/main/resources/com/algorithmstudio/css/screens/datasets.css`.
- `client/src/main/java/com/algorithmstudio/controller/DatasetsController.java`: dựng hàng, lọc/tìm kiếm, load/mutation, async/lifecycle và theme.
- `client/src/main/java/com/algorithmstudio/util/IconHelper.java`; CSS icon/global theme để hiểu cascade, chỉ đọc.
- DTO/RemoteDatasetClient, navigation, modal dữ liệu và test liên quan để hiểu contract, không mặc định được sửa.
- Các bài học review CPU: sai kích thước scene, nút bị rút gọn, minWidth/minHeight và style dùng chung.

### Write Scope

- `datasets.fxml`, `datasets.css` tại module `client`.
- Phần trình bày tối thiểu của `DatasetsController.java`: cấu trúc hàng/toolbar, text, style class và icon.
- `IconHelper.java` chỉ khi thiếu vector: thêm key/path riêng, không thay key/API/default đang dùng nơi khác; nêu rõ diff và kiểm tra ảnh hưởng.
- Test UI liên quan trực tiếp trong `client/src/test`; thêm một lớp kiểm tra contract nếu cần. Không tạo nhiều runner trùng nhau.
- Artifact tạm tại `target/datasets-ui-01/` hoặc `client/target/`.
- Codex giữ quyền cập nhật trạng thái/closeout trong `BoDuLieu.md`; Antigravity không sửa tài liệu này.

### Ngoài phạm vi

- Không sửa backend, database, DTO/protocol, RPC, dependency/build, root `src/` cũ hoặc thuật toán.
- Không sửa global theme/components.css, MainController/AppState, tab khác hoặc bố cục/chức năng modal thêm/sửa dữ liệu.
- Không thay owner checks, quyền Hệ thống/không sở hữu, visibility mapping, xác nhận xóa, payload/ID/version, idempotency, async/cancellation hoặc xử lý lỗi.
- Không thay nút bằng handler giả, tính toán local hoặc dữ liệu fixture trong production. Không giữ node ẩn để lách test.
- Không gọi mutation lên dữ liệu thật, khởi động lại/điều khiển client của anh, commit/push, checkout/reset hay hoàn nguyên dirty work.

## 4. Trình tự thực hiện với Antigravity Task Runner

1. **Preflight — Codex:** đọc skill hiện hành và quy tắc repo; ghi HEAD/status và lưu snapshot các file nguồn/test dự kiến sửa tại `target/datasets-ui-01/baseline/`. Bảo toàn toàn bộ thay đổi các Phase trước, kể cả chưa commit; không tạo commit baseline tự động.
2. Xác minh test/command thực sự tồn tại. Chạy `agy models` khi bắt đầu phiên thực thi; dùng Gemini 3.8 Flash (High), ID dự kiến `gemini-3.8-flash-high`, truyền rõ model mỗi lần gọi. Nếu người dùng chỉ định model khác thì theo skill và xác minh ID đó. Không tự fallback.
3. Mở **một conversation mới** cho DATASETS-UI-01; điền manifest. Triển khai trực tiếp, tuần tự; không subagent/background implementer hoặc task song song. Không dùng manage_task/timer/polling loop để thay cho triển khai.
4. Khảo sát baseline ngắn: chốt computed font, cấu trúc hàng, key SVG, quyền hiển thị nút và đường đi test fixture. Sau đó sửa FXML/CSS/controller trong scope, tránh mở rộng đọc không cần thiết.
5. Build, chạy test tập trung, render fixture và đo. Sửa các lỗi phát hiện trước khi báo cáo; một lần full client suite sau khi bản sửa ổn định. Không chạy đi chạy lại full reactor khi chỉ sửa trình bày.
6. **Owner review — Codex:** đối chiếu từng file diff với snapshot, test thực tế, ảnh và số đo; xác minh scope/style dùng chung và permissions còn đúng. Không chấp nhận claim pass chỉ vì tên ảnh hoặc executor nói đã pass.
7. Finding cụ thể gửi `[REFACTOR_PROMPT]` trong **cùng conversation**, cùng model, gồm file/lỗi/fix/evidence và forbidden scope. Hai vòng sửa thất bại cùng lỗi cốt lõi thì dừng blocked theo skill, báo rõ phần còn lại; không tự đổi model.
8. Khi review đạt, Codex cập nhật tiêu chí, manifest, kết quả và giới hạn; không cần xin xác nhận nghiệm thu thường lệ. Defect phát hiện sau closeout phải có task mới như `DATASETS-UI-01-FIX1`, không viết lại lịch sử task đã đóng.

Print timeout không đồng nghĩa hết quota hoặc task đã dừng. Kiểm tra process/diff/log gần nhất trước resume, tránh gửi hai lượt implement đồng thời. Nếu hết quota thật: lưu checkpoint task/workspace/conversation/model, check đã chạy, finding/bước tiếp theo, provider và bằng chứng reset; dừng, chỉ tiếp tục khi anh yêu cầu. Không tự tạo lịch/monitor hoặc đổi tài khoản/model để vượt quota.

## 5. Kiểm tra và bằng chứng

### Build/test

Xác minh lệnh theo repo khi thực thi. Dự kiến:

```powershell
.\mvn.cmd -pl client -am -DskipTests package
.\mvn.cmd -pl client "-Dtest=ClientJavaFxSmokeTest,ClientDatasetRemoteAdapterTest,OwnerDatasetDialogTest" test
.\mvn.cmd -pl client test
```

Thêm lớp contract UI mới vào lệnh focused nếu có. `Ui08DatasetsValidationRunner` là Application runner, không mặc định coi nó được Surefire chạy; khảo sát tính tương thích trước khi tái sử dụng. Không khởi động runner cũ vào server thật để thử Xóa/Thu hồi. Test bằng controlled remote seam, tên fixture ghi rõ; không nới assertion unrelated.

Kiểm tra có ý nghĩa:

- FXML nạp đúng; bộ lọc không mất chọn; tìm kiếm/reset/phân trang giữ luồng.
- Dữ liệu Hệ thống/không thuộc mình chỉ có thao tác được phép; dữ liệu của mình có đúng Sửa/Xóa và Thu hồi hoặc Chia sẻ. Icon mới không làm mất/nhầm callback.
- Đổi Light → Dark → Light ngay trên tab đã cache: SVG stroke đổi đúng đen/trắng; không thay icon/foreground tab khác.
- Rỗng/loading/error/retry hiển thị đúng, không đẩy nút khỏi vùng cuộn hoặc hiện trạng thái mâu thuẫn.
- Tên/mô tả dài và nút busy/focus/disabled đủ glyph; ít nhất một hàng owner có đủ 4 thao tác để đo trường hợp rộng nhất.

### Visual QA

Render **FXML/controller thật** bằng fixture độc lập, không dùng ảnh mock thay bằng chứng thực thi. Dùng remote seam sẵn có hoặc test seam tối thiểu, không thay production remote behavior.

| Tình huống | Bằng chứng cần có |
| --- | --- |
| 1366×900, Light/Dark | Danh sách Graph/CPU, đủ bộ lọc và icon |
| 1000×680, Light/Dark, sidebar mở/thu | Toolbar wrap, hàng owner đầy đủ nút, không tràn ngang |
| Owner PUBLIC/PRIVATE, system seed, non-owner | Quyền và Thu hồi/Chia sẻ đúng trạng thái |
| Tên tiếng Việt dài, mô tả nhiều dòng, metadata dài | Không chồng, không mất chữ thao tác; đủ thông tin |
| Nhiều hàng và trang tiếp theo | Cuộn tới cuối/phân trang; không chỉ chụp phần đầu |
| Loading/empty/error, tìm kiếm không có kết quả | Text gọn, nút retry/reset đọc đủ |

- Đo **kích thước PNG/scene thực**, không chỉ ghi 1000×680 trong tên file. Chờ CSS/layout ổn định sau resize/theme/sidebar, tránh ảnh mang viewport cũ.
- Đo bounds so với viewport/footer, font computed, padding/viền, icon SVG và glyph. Nếu nội dung dài hơn viewport, chứng minh cuộn tới phần cuối bằng ảnh/measurement.
- Ghi baseline và font cuối theo vai trò, stroke icon ở cả hai theme; kiểm tra selected/hover/focus/busy chứ không chỉ idle.
- Lưu ảnh và báo cáo gọn tại `target/datasets-ui-01/`; không cần ảnh cho mọi tổ hợp trùng nhau nếu một ảnh có thể chứng minh nhiều tiêu chí.

## 6. Tiêu chí nghiệm thu

- [x] Bố cục tab và hai nhóm dữ liệu giữ nguyên; không chuyển card list thành TableView.
- [x] Nền tab/component/foreground đúng hai theme, style không rò sang tab khác.
- [x] Bộ lọc và tìm kiếm bo tròn; selected/hover/focus rõ, luôn có một bộ lọc.
- [x] Bốn thao tác có icon hình dáng mới, cùng bộ nét; Light đen/Dark trắng; không fallback icon.
- [x] Chia sẻ/Thu hồi đổi đúng trạng thái, quyền thao tác và callback nguyên vẹn.
- [x] Typography +1px theo baseline từng vai trò, ít text/badge lặp; thông tin quyền/tác giả/phiên bản cần thiết vẫn rõ.
- [x] Không có dòng mô tả giả hoặc khoảng trống thừa; tên dài/metadata wrap hợp lý.
- [x] Không cắt chữ trong bộ lọc, search, thao tác, state hoặc phân trang; compact không tràn và cuộn tới đủ nội dung.
- [x] Loading/error/empty/retry/search/filter/pagination và dataset actions không hồi quy.
- [x] Có build/test pass, ảnh thật và số đo; owner đã review từng file thay đổi và ghi giới hạn thực tế.
- [x] Bảo toàn dirty work, không thay backend/global theme/tab khác hoặc dữ liệu thật; chưa commit/push.

## 7. Prompt giao việc

```text
Thực hiện DATASETS-UI-01 tại D:/AlgoVisual theo toàn bộ BoDuLieu.md.
Anh đã yêu cầu sử dụng Antigravity Task Runner cho task này.
Đọc quy tắc áp dụng và contract/read-write scope, khảo sát baseline có mục tiêu rồi triển khai.
Giữ card list chia Graph/CPU; bo tròn bộ lọc dạng pill và search, toolbar wrap khi hẹp.
Đổi hình icon Nạp/Thu hồi/Sửa/Xóa đồng bộ vector; Chia sẻ cùng bộ nét.
SVG phải đen Light/trắng Dark, đổi theme khi cache cũng đúng, không fallback circle-dot.
Tinh giản text/badge lặp, giữ thông tin quyền/tác giả/phiên bản; font đúng baseline+1px.
Scope CSS dưới datasets-workspace; bảo vệ icon và các tab/modal khác.
Giữ callbacks, quyền owner/system/non-owner, visibility, async/lifecycle và xác nhận xóa.
Chỉ sửa file được phép; IconHelper chỉ thêm key/path khi cần, không đổi key/API cũ.
Bảo toàn dirty work/snapshot các Phase trước; không commit/reset hoặc sửa owner closeout docs.
Làm trực tiếp tuần tự, không subagent/background implementer/manage_task hoặc task song song.
Test bằng controlled fixture, không mutation/server dữ liệu thật, không điều khiển client của anh.
Đo scene/PNG thật, SVG stroke, font/glyph+padding+icon, viewport/cuộn ở desktop và compact.
Chạy focused test, full client suite khi ổn định và build; không chạy broad reactor test lặp lại.
Không claim pass khi ảnh/test còn lỗi; báo kết quả/file đổi/command và số test/ảnh/measurement/finding/giới hạn.
Không hỏi xác nhận thường lệ; chỉ báo blocker thật khi thiếu đầu vào hoặc cần mở scope.
Dừng sau báo cáo để Codex owner review.
```

## 8. Manifest và closeout

| Task | Trạng thái | Executor | Conversation | Model | Refactor loops | Bằng chứng |
| --- | --- | --- | --- | --- | --- | --- |
| DATASETS-UI-01 | complete / owner reviewed pass | Antigravity; Codex review | 121d8be2-bc64-438a-951d-ceb89120aee4 | gemini-3.8-flash-high | 2 | 21 focused / 100 client tests pass; package pass; 8 ảnh và audit độc lập |

Codex điền baseline, actual files, lệnh và số test pass/fail, ảnh/measurement, finding đã sửa/còn lại, giới hạn và kết luận `pass / needs refactor / blocked / needs deeper review`. Chỉ đánh dấu complete sau review đủ bằng chứng; không sao chép câu “không có giới hạn” nếu mới kiểm tra fixture.

## 9. Owner review — 17/10/2026

**Kết luận: pass.** Đã triển khai và review theo contract; hai vòng refactor được dùng để sửa lỗi chữ/layout và độ tin cậy của fixture. Không commit/push hoặc can thiệp chương trình người dùng đang mở.

Baseline HEAD: `c47d6e7cf13ae1c17e04e5ec269a07e8087c900a`. Snapshot tại `target/datasets-ui-01/baseline/`, gồm source/test hiện có, status/diff và CPU.md. Đối chiếu hash sau triển khai xác nhận toàn bộ nguồn/test/tài liệu CPU được bảo toàn.

### File thay đổi và kết quả

- `client/src/main/resources/com/algorithmstudio/view/datasets.fxml`: toolbar FlowPane cho phép xuống dòng, giữ thứ tự và chức năng bộ lọc/tìm kiếm/thêm dữ liệu.
- `client/src/main/resources/com/algorithmstudio/css/screens/datasets.css`: nền, chữ, pill/search, card, icon, state và phân trang; selector giới hạn trong datasets-workspace.
- `client/src/main/java/com/algorithmstudio/controller/DatasetsController.java`: chỉ thay cách dựng hàng. Tên, badge, mô tả/metadata tách thành các dòng; cụm thao tác đặt dưới nội dung, căn phải, có wrap. Card cao hơn trước nên danh sách dùng cuộn dọc; giữ bố cục nhóm Graph/CPU. Loại text/badge lặp và mô tả trống, giữ thông tin quyền/chủ sở hữu/phiên bản/lượt nạp.
- `client/src/main/java/com/algorithmstudio/util/IconHelper.java`: thêm vector key thiếu, không sửa key/path/API cũ. Các thao tác dùng file-input, link-2-off/link-2, pencil và trash-2; SVG đen Light/trắng Dark.
- Thêm `client/src/test/java/com/algorithmstudio/controller/DatasetsVisualCaptureTest.java`: test contract và render fixture qua shell thật, kiểm tra state/rights/font/icon/geometry/phân trang; không sửa các test cũ để che lỗi.

Controller giữ nguyên dependency client final, handler quyền dữ liệu, callback, phân trang, async/cancellation và lifecycle. Setter test/debug tạm đã được bỏ. Không sửa MainController, global theme, modal logic, backend, protocol hoặc build config.

### Finding và bằng chứng đã giải quyết

1. Tên dài và badge chạm nút, mô tả bị ellipsis: sửa cấu trúc card và chiều rộng/chiều cao wrap. Audit so sánh **Text của skin** với Label gốc, không chỉ bounds Label; tên/mô tả/metadata/badge đủ nội dung và không giao vùng nút ở các fixture đã thử.
2. Màu tên và font badge lệch contract: tên dùng #5A6399/#B6BCD4, badge 12→13px; baseline computed được lưu tại `baseline/owner-fonts.log`.
3. Ảnh loaded/empty/error ban đầu đều ở loading: test chia bước FX và chờ visible/managed đúng trước chụp; ảnh cuối khác nội dung và owner đã mở xem trực tiếp.
4. Ảnh compact sai kích thước và controller bị dispose khi test tháo root khỏi Scene: giữ một Scene, resize/layout root và snapshot đúng viewport, không sửa lifecycle production. Fixture 14 dữ liệu, 10/trang; nút Next.fire() sang trang 2 và Prev.fire() về trang 1, kiểm tra controller còn active và button đúng field.

| Kiểm tra bản cuối | Kết quả |
| --- | --- |
| Focused: ClientJavaFxSmokeTest, ClientDatasetRemoteAdapterTest, OwnerDatasetDialogTest, DatasetsVisualCaptureTest | 21 tests, 0 failure/error |
| `mvn -pl client test` | 100 tests, 0 failure/error/skipped; đối chiếu XML Surefire |
| Codex: `mvn -pl client -am -DskipTests package` | BUILD SUCCESS; log owner-package.log |
| OwnerDatasetAudit độc lập | Light→Dark→Light, 1366×900/1000×680, sidebar mở/thu; 12 lượt/8 tổ hợp khác nhau pass |
| `git diff --check` và hash snapshot | Pass; chỉ 4 file nguồn trong scope thay đổi, thêm 1 UI test; dirty CPU giữ nguyên |

Bằng chứng trong `target/datasets-ui-01/`:

- `screenshots/`: 8 ảnh loaded sáng/tối, compact, tên dài, cuộn tới phân trang, empty và error. PNG đã xác minh đúng 1366×900 hoặc 1000×680. Ảnh phân trang chụp trang 1; việc sang trang 2/quay lại có assertion trong test.
- `measurements.txt`, `DATASETS-UI-01-REPORT.md`: số đo font, SVG stroke và snapshot/state.
- `OwnerDatasetAudit.java`, `owner-final-audit.log`, `owner-*.png`: audit bổ sung của Codex. Ảnh owner dùng card fixture trong chrome shell, không phải ảnh điều hướng thực; label count của fixture này không dùng để kết luận tổng số dữ liệu.
- `owner-package.log`, `final-test-reports/`: build và kết quả test bản cuối.

### Giới hạn kiểm tra

Ảnh và thao tác được thực hiện trong fixture, không phải phiên đăng nhập/server thật của anh. Không thực hiện Nạp/Thu hồi/Sửa/Xóa lên dữ liệu thật hoặc chạy hộp xác nhận mutation end-to-end; giữ handler/quyền nguyên vẹn và dựa thêm test remote/dialog hiện có. Các trạng thái loaded/empty/error và phân trang đã được kiểm tra; ảnh lỗi có nút Retry nhưng chưa thử một vòng mất kết nối rồi phục hồi server thật. Chữ dài được xác minh với fixture đã lưu, không cam kết mọi chuỗi tùy ý hoặc mọi mức DPI ngoài hai kích thước đã thử. Artifact trong target là tạm, không nằm trong Git.
