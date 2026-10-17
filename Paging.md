# Phase phân trang Bộ dữ liệu — Kế hoạch thực hiện

## 1. Task và trạng thái

- Task ID: `DATASETS-UI-02`.
- Workspace: `D:\AlgoVisual`.
- Trạng thái: `complete` — Codex owner review: **pass**, ngày 2026-10-17.
- Task mới bổ sung bố cục thao tác và phân trang; không mở lại hoặc viết lại nghiệm thu `DATASETS-UI-01` trong BoDuLieu.md.
- Đầu vào cho skill `antigravity-task-runner` khi anh yêu cầu thực hiện. Tạo tài liệu không đồng nghĩa khởi chạy task.

Mục tiêu: đưa Nạp / Chia sẻ hoặc Thu hồi / Sửa / Xóa lên góc trên bên phải card; phân trang tối đa **3 bộ dữ liệu tổng cộng trên mỗi trang**, với thanh số trang theo ảnh tham chiếu. Giữ bố cục header, toolbar và hai nhóm Graph/CPU của tab.

## 2. Baseline đã khảo sát

- Nguồn hoạt động: module `client`; root `src/` là mã cũ, không thuộc phạm vi.
- `DatasetsController.PAGE_SIZE` hiện là 10; request DATASET_LIST đã truyền page/pageSize, response có items/total/page/pageSize.
- Server hiện chấp nhận pageSize 1–100; DTO constructor cũng chấp nhận 3. Không cần đổi default DTO hoặc backend để riêng tab này dùng 3.
- Phân trang hiện có Trước/Sau và label Trang x/y; currentPage/totalPages, search/filter và request epoch/lifecycle đã tồn tại.
- Card hiện đặt action cluster dưới nội dung để tránh clipping ở Phase trước. Task mới phải đưa cluster lên trên, đồng thời bảo toàn khả năng wrap và đủ chữ.
- UI-01 có test/render fixture. Đã từng mắc lỗi tháo root khỏi Scene khiến MainController dispose controller, ảnh compact sai kích thước, ảnh loaded/empty/error đều chụp loading và glyph chồng nút dù Label bounds vẫn vừa. Không lặp lại các lỗi này.

Các thông tin trên là baseline lúc lập kế hoạch; kiểm tra lại diff/status và nguồn khi bắt đầu thực thi, không giả định workspace đã được commit.

## 3. Contract thiết kế

### 3.1. Cụm thao tác ở góc trên bên phải

- Thứ tự: **Nạp → Chia sẻ/Thu hồi → Sửa → Xóa**; giữ điều kiện owner/system/non-owner và handler hiện có.
- Cụm nút căn trên/phải **bên trong từng card**, không phải góc trên của toàn tab. Nút vẫn thuộc đúng dữ liệu tương ứng.
- Tên/icon loại dữ liệu và thông tin chính bên trái; dành vùng chiều rộng riêng cho thao tác, không overlay lên chữ.
- Trạng thái, mô tả và metadata xếp gọn dưới tên; giữ tên đầy đủ, quyền hiển thị, chủ sở hữu/phiên bản cần thiết. Mô tả trống không tạo dòng giả hoặc khoảng trống thừa.
- Desktop ưu tiên bốn nút một hàng. Compact cho cluster wrap thành nhiều hàng trong vùng góc trên phải; không trả toàn bộ cluster về đáy card như UI-01. Có thể cho mô tả/metadata chạy toàn chiều rộng phía dưới phần đầu để giảm chiều cao, miễn không chồng nút.
- Dùng layout có chiều rộng được tính theo không gian còn lại; không đặt nút ở tọa độ tuyệt đối hoặc che chữ bằng clipping.
- Giảm padding/spacing dọc hợp lý, không giảm font. Card thông thường khởi điểm khoảng 110–140px, điều chỉnh theo nội dung thực tế; không khóa chiều cao khiến nội dung dài bị mất.
- Mục tiêu desktop **1366×900, sidebar mở**: hiển thị đủ ba card thông thường và thanh phân trang trong viewport. Dùng fixture có tên khoảng 20–60 ký tự, mô tả khoảng 60–120 ký tự, có cả nhóm Graph/CPU và hàng owner đủ bốn nút. Không chỉ chọn dữ liệu ngắn/rỗng để đạt ảnh.
- Với tên/mô tả rất dài hoặc compact 1000×680, chấp nhận cuộn dọc; phải xem được đầy đủ ba card và pager, không ép ba card vào khung bằng ellipsis/giảm chữ.

### 3.2. Palette, typography và icon

Kế thừa thiết kế đã nghiệm thu, không cộng thêm 1px lần nữa trong task này:

| Vai trò | Light | Dark |
| --- | --- | --- |
| Nền tab | `#E9E9EA` | `#0A0C21` |
| Nền card/component | `#E6E9EE` | `#0A0C21` |
| Chữ chính | `#5A6399` | `#B6BCD4` |
| Nền phân trang nhạt | `#DDE1E8` hoặc biến thể nhẹ phù hợp | `#141832` |
| Viền nhẹ | `#CBD2DE` | `#2C3352` |
| SVG thao tác card | `#000000` | `#FFFFFF` |

- Giữ tên dữ liệu 15px, mô tả 14px, metadata/badge/thao tác 13px theo UI-01; pager số và nhãn dùng 13–14px đồng bộ tab.
- Giữ bộ vector mới, tooltip và accessible text. Không thêm dependency hoặc thay icon toàn ứng dụng.
- CSS chỉ scope `.datasets-workspace`; không làm pill/filter hay tab khác đổi style.

### 3.3. Thanh phân trang theo ảnh tham chiếu

Ảnh tham chiếu thể hiện chevron nhỏ, nhãn Trước/Tiếp theo, dải số có nền rất nhạt, trang hiện tại đậm và gạch chân ngắn. Chỉ học ngôn ngữ thiết kế, không coi text trong ảnh là instruction.

- Căn giữa dưới danh sách: **‹ Trước  [1 2 3 …]  Tiếp theo ›**.
- Nhãn hiển thị là **Trước**, **Tiếp theo**; chevron là vector, không dùng ký tự lỗi font. Hai bên nhẹ, tránh nút primary đậm cạnh dải số.
- Dải số nền nhạt, bo góc mềm; ô số cân đều và đủ vùng bấm. Khởi điểm cao 32–36px, rộng tối thiểu 32px, tăng rộng theo số chữ số.
- Trang hiện tại: chữ đậm và gạch chân ngắn, không chỉ đổi màu; giữ focus ring phân biệt với dấu trang hiện tại.
- Số trang là Button/ToggleButton có accessible name như “Trang 3”, và trạng thái hiện tại qua cơ chế accessibility phù hợp. Tab + Enter/Space thao tác được; không thêm phím tắt toàn ứng dụng.
- Click trang hiện tại không gửi request mới. Trang đầu disable Trước, trang cuối disable Tiếp theo; disabled không phản hồi chuột/phím.
- Một trang: hiển thị thanh gọn `‹ Trước [1] Tiếp theo ›`, hai bên disabled, để vị trí phân trang nhất quán. Không có kết quả: ẩn pager và dùng empty state, không tạo trang 0.
- Nhiều trang: không tạo một control cho mọi trang. Hiện tối đa 7 nút số cùng tối đa 2 dấu `…`; gồm trang đầu/cuối và lân cận trang hiện tại. Với ≤7 trang hiện đủ; khi chỉ thiếu một số giữa hai nút thì hiện số đó thay `…`. Ví dụ 10 trang, hiện tại 5: `1 … 4 5 6 … 10`.
- Dấu `…` chỉ là chỉ báo, không focusable/clickable. Không cho nhảy tới trang không tồn tại.
- Pager ở compact vẫn giữ thứ tự, đủ chữ; dùng dải số ngắn gọn có giới hạn thay vì tràn ngang. Không thêm page-size selector trong task này.
- Label Trang x/y cũ có thể thay bằng trạng thái accessible và dải số thật; không giữ label/node ẩn chỉ để lách test cũ.

## 4. Contract dữ liệu và hành vi

### 4.1. Ba mẫu/trang tính chung hai nhóm

- Request DATASET_LIST của tab dùng **pageSize = 3**. Tất cả fetch/retry/filter/search/refresh sau mutation phải giữ giá trị này.
- Server phân trang trên tập dữ liệu phù hợp quyền và bộ lọc **trước khi client chia nhóm**. Mỗi response được chia Graph/CPU để trình bày; tổng card hai nhóm ≤3.
- Không tải 10 rồi chỉ ẩn bớt; không lấy 3 Graph + 3 CPU bằng hai request; không phân trang lại từng nhóm hoặc thay đổi thứ tự toàn cục của server.
- Nhóm không có mẫu trên trang thì visible/managed false. Nhóm có dữ liệu giữ tiêu đề và số mẫu của nhóm **trên trang hiện tại**; tổng ở header là total của toàn tập kết quả phù hợp filter/search, không phải items.size().
- Tổng số trang tính từ total và pageSize hợp lệ do response trả về; fixture/server phải phản hồi pageSize 3. Kiểm tra request và response thực, không hardcode “2 trang” hoặc mặc định chia cho 10 trong test.
- Giữ DTO/schema, sorting và phân quyền phía server. Nếu response không nhất quán với contract, báo lỗi/xử lý theo cơ chế lỗi hiện có; không dùng dữ liệu giả hay âm thầm giấu mẫu dư để tuyên bố đạt.

### 4.2. Điều hướng, tìm kiếm và trạng thái

- Trước/Sau/số trang gọi chung một đường điều hướng, có kiểm tra biên; không fetch ngoài [1, totalPages].
- Đổi loại hoặc từ khóa tìm kiếm/reset filter về trang 1. Giữ debounce và request epoch/session guard hiện có.
- Khi đang tải, vô hiệu hóa các thao tác phân trang để tránh request trùng; nếu giữ pager thì dùng dữ liệu trang đã xác nhận, không giả báo thành công cho trang chưa tải xong.
- Chỉ response hợp lệ của request mới nhất được cập nhật danh sách, total, trang hiện tại và trạng thái nút. Response cũ sau tìm kiếm/đổi trang/navigate away không được ghi đè.
- Loading/error/empty không hiển thị đồng thời với danh sách cũ như thể dữ liệu mới. Retry dùng đúng query/page thất bại, pageSize 3; không tự mất filter.
- Sau thêm/sửa/xóa/đổi visibility: giữ hành vi refresh hiện có, bổ sung điều chỉnh trang khi cần; không đổi ý nghĩa mutation hoặc quyền.
- Nếu refresh sau xóa/thu hồi trả page vượt tổng trang mới: điều chỉnh về trang cuối hợp lệ và fetch lại **có giới hạn**, giữ query/filter/pageSize. Không lặp vô hạn hoặc gọi mutation lần hai.
- Nếu total = 0: đặt trạng thái nội bộ về trang 1, hiện empty, ẩn pager; không cần fetch lặp để tìm dữ liệu không tồn tại.
- Thu hồi dữ liệu vẫn có thể còn nhìn thấy với owner. Chỉ điều chỉnh dựa trên response authoritative, không tự trừ total hoặc loại item vì giả định về quyền.
- Không thêm tự động Nạp, đổi workspace, gọi remote đồng bộ trên FX thread hoặc bỏ cancellation/lifecycle guard.

## 5. Phạm vi thực hiện

### Read Scope

- `Paging.md`, phần owner review của `BoDuLieu.md` và quy tắc repository áp dụng.
- `client/src/main/java/com/algorithmstudio/controller/DatasetsController.java`.
- `client/src/main/resources/com/algorithmstudio/view/datasets.fxml`.
- `client/src/main/resources/com/algorithmstudio/css/screens/datasets.css`.
- RemoteDatasetClient, DTO request/response, DatasetService/Repository: chỉ đọc để xác minh pageSize, tổng, quyền và thứ tự hiện có.
- Test dataset UI/remote/lifecycle hiện tại, đặc biệt DatasetsVisualCaptureTest và audit UI-01.
- Shell/ThemeManager/IconHelper: chỉ đọc để hiểu viewport, lifecycle và icon; không sửa mặc định.

### Write Scope

- Ba file datasets controller/FXML/CSS nêu trên: layout card/pager, kích thước trang, state/guard/clamp tối thiểu cho phân trang.
- Một helper thuần phía client để tính dải số trang nếu giúp kiểm thử và tránh controller phình; không tạo abstraction/framework mới.
- Test trực tiếp liên quan trong `client/src/test`; cập nhật fixture cũ theo request pageSize thay vì hardcode 10. Thêm test logic và UI có ý nghĩa, không nhân bản runner chụp ảnh lớn.
- Artifact tại `target/datasets-ui-02/` hoặc `client/target/`.
- `Paging.md`: chỉ Codex cập nhật manifest/owner closeout; executor không sửa.

### Không được chỉnh

- Backend/database, DTO/protocol default, RPC, remote transport, auth/quyền, sorting, build/dependency; server đã hỗ trợ 3.
- Global theme/components.css, MainController/AppState, IconHelper, tab khác, root `src/` hoặc nội dung/chức năng modal dữ liệu.
- Không bỏ xác nhận xóa, đổi callbacks/idempotency/session guards, tạo fallback local hoặc node ẩn/test giả.
- Không chỉnh BoDuLieu.md/CPU.md hay lịch sử nghiệm thu cũ, không commit/push/reset/checkout hoặc hoàn nguyên dirty work.
- Không thử mutation trên dữ liệu thật hoặc khởi động lại/điều khiển client của anh. Nếu cần mở rộng phạm vi vì blocker thật, báo rõ bằng chứng trước khi làm phần phụ thuộc.

## 6. Workflow Antigravity Task Runner

1. **Codex preflight:** đọc skill hiện hành và quy tắc repo; ghi HEAD/status, snapshot source/test dự kiến sửa và dirty work tại `target/datasets-ui-02/baseline/`. Không tạo commit baseline tự động.
2. Xác minh command/test và `agy models` khi thực thi. Mặc định Gemini 3.8 Flash (High), ID dự kiến `gemini-3.8-flash-high`; xác minh ID và truyền model mỗi lần gọi. Nếu anh chọn model khác thì theo lựa chọn đó và skill; không fallback khi model không sẵn sàng.
3. Một conversation mới cho DATASETS-UI-02, không resume UI-01. Làm tuần tự, không subagent/background implementer/task song song hoặc manage_task/timer loop.
4. Khảo sát ngắn, tập trung pageSize, render/card/pager, lifecycle và seam fixture; triển khai trong scope. Không đọc lại toàn bộ các Phase cũ hoặc rerun test không đổi nhiều lần.
5. Test logic/focused và render khi bản sửa ổn định; một lần full client suite và build. Codex review từng diff/test/ảnh so với snapshot, xác minh bounds/glyph và tính đúng dữ liệu.
6. Finding gửi `[REFACTOR_PROMPT]` cùng conversation/model, gồm file/lỗi/bằng chứng/fix cần thiết/forbidden scope. Hai vòng thất bại cùng lỗi cốt lõi thì dừng blocked và báo anh theo skill, không đổi model hoặc tự mở thêm vòng.
7. Codex closeout sau review đạt: actual files, counts/lệnh, ảnh/số đo, finding/giới hạn và kết luận. Không xin xác nhận thường lệ. Lỗi sau closeout tạo follow-up như DATASETS-UI-02-FIX1, không viết lại lịch sử.

Print timeout không phải hết quota: kiểm tra process/diff/log gần nhất trước resume để tránh hai implementer cùng task. Hết quota thật thì lưu checkpoint task/workspace/conversation/model, checks/finding/bước tiếp theo/provider/reset đáng tin cậy rồi dừng; chỉ tiếp tục khi anh yêu cầu. Không tự tạo lịch/monitor, đổi tài khoản/model để vượt quota.

## 7. Kiểm tra và bằng chứng nghiệm thu

### Lệnh dự kiến

```powershell
.\mvn.cmd -pl client -am -DskipTests package
.\mvn.cmd -pl client "-Dtest=DatasetsVisualCaptureTest,ClientDatasetRemoteAdapterTest,OwnerDatasetDialogTest" test
.\mvn.cmd -pl client test
```

Xác minh tên thực tế và thêm test paging mới vào focused khi tạo. Không chạy full reactor test lặp cho thay đổi chỉ phía client. Nếu test UI-01 từng có 14 mẫu/10 mỗi trang, cập nhật fixture để dùng request.getPageSize() và các kỳ vọng mới; giữ kiểm tra quyền/icon/trạng thái có ý nghĩa, không xóa để đạt test.

### Ma trận hành vi

| Trường hợp | Kỳ vọng |
| --- | --- |
| Tổng 0 | Empty, total0, không trang0, pager ẩn |
| Tổng 1 hoặc 3 | Một trang, đúng số card, [1] hiện tại, Trước/Tiếp disabled |
| Tổng 4 | Hai trang, trang1 có 3, trang2 có1 |
| Tổng 6/7/14 | Chia trang đúng; không thiếu/trùng ID khi duyệt dưới dữ liệu fixture ổn định |
| Trang có Graph và CPU | Tổng hai nhóm≤3, nhóm rỗng ẩn; count header không thành3 giả |
| Click số/Trước/Sau/current | Đúng request.page/pageSize3; current/biên disabled không request dư |
| Nhiều trang | Dải số có giới hạn, trang đầu/cuối/current đúng, ellipsis không tương tác |
| Search/filter/reset từ trang sau | Về1, total và số trang theo kết quả mới, debounce giữ đúng |
| Xóa mẫu cuối trang cuối | Clamp về trang hợp lệ, refresh có giới hạn, không lặp mutation |
| Thu hồi nhưng owner vẫn thấy mẫu | Theo response, không tự xóa mẫu/trừ total |
| Request cũ trả muộn | Không ghi đè trang/query mới; navigate away/dispose vẫn chặn callback |
| Lỗi tải trang và Retry | Error rõ, retry cùng query/page/pageSize; không hiện dữ liệu cũ sai trạng thái |

Test mutation/clamp bằng controlled remote fixture, không dữ liệu thật. Giữ ít nhất một request pending để chứng minh guard/cancellation và không khóa FX thread.

### Visual QA và chống bằng chứng sai

- Dùng FXML/controller thật với controlled remote seam; không mock ảnh hoặc chèn fixture vào production.
- **Giữ một Scene hoạt động trong test điều hướng/phân trang.** Không detach main root để tạo Scene khác: shell dispose controller khi scene thành null. Hoặc dùng fixture mới độc lập cho từng kích thước. Không sửa lifecycle production để chữa test.
- Sau resize/theme/sidebar, chờ CSS/layout ổn định. Xác minh root/viewport và kích thước PNG thực; không chỉ đặt tên ảnh 1000×680 hoặc crop ảnh desktop rồi gọi là responsive.
- Trước chụp loaded/empty/error, assert đúng visible/managed và loading đã kết thúc; số hàng hiển thị đúng response. Bấm nút `.fire()` trên control thực đang enabled, không gọi thẳng handler hoặc sửa currentPage để giả chuyển trang.
- Đo **Text của skin** so với Label gốc, bounds với card/nút; kiểm tra tên/mô tả/badge không mất/chồng chữ, cả focus/hover/disabled/busy. Không chấp nhận chỉ Label bounds vừa nhưng glyph tràn.
- Ảnh tối thiểu: desktop Light/Dark có 3 mẫu và pager trong viewport; compact mở/thu sidebar; trang cuối; dải số có ellipsis; tên/mô tả dài; cuộn đến cuối; empty/error. Gộp tình huống trong ảnh khi hợp lý.
- Có ảnh/measurement ở 1366×900 và 1000×680; desktop chứng minh3 card thông thường+pager không cần cuộn, compact/nội dung dài chứng minh cuộn tới đầy đủ. Ghi rõ nội dung fixture, kích thước, theme và vị trí cuộn.
- Lưu bằng chứng tại `target/datasets-ui-02/`: ảnh, số đo card/button/pager/font, request.page/pageSize/ID và tổng test. Artifact tạm không commit.

## 8. Tiêu chí nghiệm thu

- [x] Cụm thao tác nằm góc trên phải của từng card, giữ nhãn/icon/quyền/callback; không còn action cluster ở đáy.
- [x] Chữ tên/mô tả/badge/metadata đủ nội dung trong fixture dài, không chồng cụm nút; không giảm font.
- [x] Desktop 1366×900 hiển thị3 card thông thường và pager; compact/nội dung dài cuộn đủ, không tràn ngang.
- [x] Mọi request danh sách của tab có pageSize3; tổng hai nhóm trên mỗi trang≤3, nhóm rỗng ẩn.
- [x] Header total và số trang đúng theo filter/search/response; không tải 10 rồi ẩn bớt, không 3 mẫu riêng mỗi nhóm.
- [x] Pager số theo thiết kế ảnh: nền nhạt, current đậm+gạch chân, Trước/Tiếp theo, biên/keyboard/focus rõ.
- [x] Dải số/ellipsis có giới hạn; current/biên không tạo request thừa; 0/1/3/4/nhiều mẫu đúng.
- [x] Search/filter/reset về 1; xóa/thu hồi/refresh không kẹt trang cuối, clamp không lặp vô hạn.
- [x] Race, retry, async và navigate/dispose được kiểm tra; không đổi quyền hoặc lifecycle production.
- [x] Giữ palette/icon/type scale của UI-01, CSS không rò tab khác; không cộng thêm 1px toàn tab.
- [x] Build/focused/full client pass, ảnh và số đo thật được owner review; ghi rõ giới hạn.
- [x] Bảo toàn mọi dirty work các Phase trước; không dữ liệu thật, commit/push hoặc scope ngoài kế hoạch.

## 9. Prompt giao việc

```text
Thực hiện DATASETS-UI-02 tại D:/AlgoVisual theo toàn bộ Paging.md.
Anh đã yêu cầu dùng Antigravity Task Runner. Đọc quy tắc áp dụng và read/write scope.
Giữ nhóm Graph/CPU, đưa actions lên góc trên bên phải từng card; wrap đúng, không đè hoặc cắt chữ.
Tối ưu chiều cao để desktop 1366x900 thấy3 card thông thường và pager; compact/nội dung dài được cuộn.
Mỗi request DATASET_LIST của tab pageSize3, tổng3 mẫu cho cả hai nhóm, phân trang server trước chia nhóm.
Giữ header total authoritative; không tải 10 rồi giấu, không3 Graph+3 CPU.
Pager theo ảnh: Trước, số trong nền nhạt, current đậm+gạch chân, Tiếp theo; dải số có giới hạn/ellipsis.
Giữ search/filter reset1, request epoch/session/cancellation; clamp trang cuối sau refresh có giới hạn.
Giữ handler/quyền owner/system/non-owner và mutation confirmations, không đổi RPC/backend/DTO/default.
Scope datasets controller/FXML/CSS, helper client thuần nhỏ nếu cần và test liên quan.
Không sửa MainController/global theme/IconHelper/tab khác/build/docs closeout, không commit/reset.
Bảo toàn toàn bộ dirty work và snapshot các Phase trước; làm trực tiếp tuần tự, không subagent/manage_task.
Test controlled remote fixture, không mutation dữ liệu thật hoặc điều khiển client của anh.
Giữ một Scene hoạt động khi test pagination; không detach root làm controller dispose.
Đo glyph skin/full text/bounds; bấm nút thật, assert loaded/empty/error trước snapshot, PNG đúng kích thước.
Test 0/1/3/4/nhiều mẫu, hỗn hợpGraphCPU, số trang/biên/current/search/race/retry/clamp và pageSize3.
Chạy focused/build/fullclient khi ổn định; không rerun broad suite không có thay đổi/lỗi cần xác minh.
Báo exact files, commands/test counts, ảnh/measurements, finding và giới hạn; không tự claim owner review.
Không hỏi xác nhận thường lệ; chỉ báo blocker thật nếu thiếu đầu vào/phải mở scope. Dừng sau báo cáo.
```

## 10. Manifest và closeout

| Task | Trạng thái | Executor | Conversation | Model | Refactor loops | Bằng chứng |
| --- | --- | --- | --- | --- | --- | --- |
| DATASETS-UI-02 | complete / owner pass | Antigravity; Codex review | 356548dc-c856-441e-b772-6c07d4fd4062 | gemini-3.8-flash-high | 2 | 124 full client; 40 focused cuối; package pass; 12 ảnh + owner audits |

Codex ghi baseline, actual files, kiểm tra pass/fail/count, ảnh/số đo, finding đã sửa/còn lại, giới hạn và kết luận `pass / needs refactor / blocked / needs deeper review`. Chỉ complete sau review đủ bằng chứng; không chỉnh lịch sử task trước hoặc tuyên bố đã thử server thật khi mới dùng fixture.

### Owner closeout — 2026-10-17

**Kết luận: pass.** Baseline HEAD `d2c11f5a68e21843cbff1c6d76e67d94eb625a7c`; trước task chỉ có Paging.md chưa tracked. Snapshot source/test và status nằm tại `target/datasets-ui-02/baseline/`.

- Actual files: `DatasetsController.java`, `datasets.fxml`, `datasets.css`; thêm helper thuần `DatasetPaginationHelper.java`; cập nhật `DatasetsVisualCaptureTest.java`, thêm `DatasetPaginationHelperTest.java` và `DatasetPaginationLogicTest.java`. Paging.md do Codex cập nhật trạng thái/nghiệm thu. Không sửa backend/protocol/global theme/shell/tab khác hoặc tài liệu nghiệm thu Phase trước.
- Mỗi request dùng pageSize 3; phân nhóm sau phân trang server, total authoritative. Có pager số/ellipsis, current đậm và gạch chân, biên/loading guard, search/filter reset, retry và clamp giới hạn. Cụm thao tác nằm trên/phải card, compact wrap thành 2 hàng; description/metadata tận dụng chiều rộng phía dưới.
- Các finding trong review đã sửa: khe thời gian future hoàn tất nhưng FX callback chưa render vẫn khóa điều hướng bằng loading state; response sai contract hiện lỗi; clamp giới hạn; fixture và snapshot dùng Scene còn hoạt động, đúng kích thước/trạng thái; current có focus giữ đồng thời viền 1px và gạch chân 2px trong Light/Dark.
- Full client: `.\mvn.cmd -pl client test` **124 tests pass**, không failure/error/skipped. Sau sửa cuối chỉ CSS focus và kiểm tra UI, chạy lại focused **40 tests pass**: helper 11, logic 13, visual 1, remote adapter 14, owner dialog 1. Không lặp full suite không cần thiết. `.\mvn.cmd -pl client -am -DskipTests package`: **BUILD SUCCESS** sau sửa cuối. `git diff --check`: pass.
- Codex đối chiếu diff/snapshot, đọc tests và xem ảnh; audit độc lập 8 tổ hợp Light/Dark × 1366×900/1000×680 × sidebar mở/thu, kiểm tra full skin text, action bounds và số mẫu. Audit state độc lập xác nhận pending/completed-future guard, response không hợp lệ, retry và navigate-away cancellation. Log: `target/datasets-ui-02/owner-audit.log`, `owner-state-audit.log`; full-suite evidence giữ tại `full-client-reports/`.
- Có 12 ảnh thật tại `target/datasets-ui-02/screenshots/`: desktop, compact, text dài, cuối trang, ellipsis, empty/error, current có focus. Desktop fixture 3 card + pager đạt MaxY 806px trong 900px; owner fixture tất cả card có đủ bốn nút đạt MaxY 790px. Font giữ scale 25/17/15/14/13; icon đen/trắng đúng theme. Ảnh 06 trùng 01 vì desktop đã vừa viewport, không cần cuộn.
- Giới hạn nghiệm thu: dùng controlled remote fixture, chưa thử mutation/server dữ liệu thật; không điều khiển hoặc restart client của anh. Focus headless được mô phỏng bằng pseudo-class và kiểm tra computed border, chưa kiểm tra bàn phím trên cửa sổ native. Compact/text rất dài được cuộn như contract; không cam kết mọi độ dài nội dung đều vừa một màn hình. Không commit/push.

