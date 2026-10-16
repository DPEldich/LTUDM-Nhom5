# TODO — Giao diện đăng nhập / đăng ký Lavender

## SHELL-03 — Header và sidebar (hoàn tất)

- [x] Light: chữ mặc định `#747CA8`, cùng lớp màu nền `#E4E6EA` cho sidebar/header với alpha 0,10 (trong suốt 90%); chữ/icon không giảm opacity. Dark chọn màu tương ứng dễ đọc. Cùng nền cha để hai vùng liền nhau.
- [x] Chữ điều hướng tăng 1 px; mục chọn rõ bằng độ đậm và nền nhấn nhẹ. Tối giản typography: bỏ monospace/in hoa trang trí.
- [x] Header chỉ giữ tên trang hiện tại và nút đổi theme; bỏ API contract, breadcrumb tên ứng dụng và mô tả trùng.
- [x] Sidebar dùng logo tam giác mới cạnh “Algorithms Studio” bằng Cormorant Garamond; thu gọn chỉ giữ logo. Bỏ VISUAL ANALYTICS, tiêu đề nhóm và User workspace; giữ điều hướng và tên tài khoản.
- [x] Bỏ nút thu/mở riêng, tích hợp vào nút logo: xoay riêng ảnh 360 độ khoảng 400 ms, sidebar đổi chiều rộng mượt; xử lý bấm liên tục, Ctrl+B, tooltip/tên truy cập và vòng đời animation.
- [x] Kiểm tra main/compact, mở/thu, light/dark, chuyển trang/theme, tooltip và bàn phím; giữ chức năng điều hướng và tài khoản.
- Write scope: UI shell trong module client, helper font cần thiết, kiểm tra và ảnh/báo cáo SHELL-03. Không đổi nội dung dashboard, auth, backend, legacy src hoặc RunApplication.md.

## LAVENDER-02 — Điều chỉnh hình thức theo phản hồi (hoàn tất)

Yêu cầu mới sau nghiệm thu LAVENDER-01; không thay đổi lịch sử nghiệm thu trước.

- [x] Bo tròn hơn các ô nhập; tăng padding thêm 4 px và tăng cỡ chữ thêm 2 px so với bản Lavender trước.
- [x] Bo tròn vùng chuyển Đăng nhập / Đăng ký, nền trong suốt 60–70% (opacity nền khoảng 30–40%, chữ giữ rõ); hover xanh pastel.
- [x] Nút Đăng nhập / Tạo tài khoản bo tròn, rộng vừa nội dung và padding, không kéo hết chiều ngang; hover nền trong suốt nhưng chữ vẫn rõ và có focus bàn phím.
- [x] Logo lớn hơn, đặt cạnh chữ chính xác “Algorithms Studio”, dùng font Cormorant Garamond được đóng gói cùng ứng dụng và giấy phép tương ứng.
- [x] Kiểm tra cả hai form: bình thường, có dữ liệu, hover, focus, light/dark và cửa sổ nhỏ; giữ luồng xác thực hiện có.
- Read scope: TODO này, UI xác thực và bộ kiểm tra Lavender trong `client/`.
- Write scope: FXML/CSS/controller phục vụ auth, resources font/logo cần thiết, kiểm tra Lavender và báo cáo/ảnh `lavender-02`.
- Không sửa backend, mã legacy `src/`, `RunApplication.md` hoặc reset các thay đổi Lavender trước.

## Mục tiêu và phạm vi

- [x] Thiết kế lại màn hình đăng nhập / đăng ký của Algorithm Studio theo hướng form nổi trực tiếp trên ảnh nền.
- [x] Giữ các trường dữ liệu và chức năng xác thực hiện có.
- [x] Ưu tiên giao diện ít chữ, rõ thao tác, typography và khoảng cách được bố trí có chủ đích.
- Đã triển khai và được owner review ngày 2026-10-16; xem bằng chứng nghiệm thu ở cuối tài liệu.

## Tài nguyên và nguồn triển khai

- Ảnh tham khảo trong cuộc trao đổi: màn hình đăng nhập nền núi, form nằm giữa, các ô nhập và nút bo góc.
- Ảnh nền đã chọn: `Dreamy Lavender Mist Waves.png` ở thư mục gốc project.
- Hai logo mới hiện ở thư mục gốc project: `logo_triangle_24px.png` và `logo_triangle_32px.png`.
- Nguồn JavaFX đang hoạt động thuộc module `client/`; `src/` ở thư mục gốc là mã cũ, không thuộc reactor theo README hiện tại.
- [x] Đưa tài nguyên cần dùng vào resources của module `client/` khi triển khai.

## Bố cục đã thống nhất

- [x] Dùng hướng 1: ảnh nền phủ toàn bộ cửa sổ, cụm ô nhập nằm giữa và nổi trực tiếp trên nền.
- [x] Kích thước cửa sổ đăng nhập / đăng ký bằng kích thước cửa sổ chương trình chính; cụm nhập liệu giữ độ rộng vừa đọc, không kéo giãn theo toàn cửa sổ.
- [x] Giữ tỷ lệ ảnh khi phủ nền; chọn vùng cắt phù hợp theo kích thước cửa sổ.
- [x] Có thể thêm lớp phủ xanh tím nhẹ để kiểm soát độ chói và bảo đảm tương phản.
- [x] Không dùng thẻ lớn bao quanh form hoặc mảng giới thiệu lớn bên trái.
- [x] Giữ khoảng trống có chủ đích; không thêm nội dung để lấp khoảng trống.
- [x] Cho phép cuộn khi chiều cao cửa sổ không đủ, đặc biệt với form đăng ký.
- Gợi ý ban đầu để tinh chỉnh khi dựng UI: cụm nhập rộng khoảng 380–400 px, ô nhập cao 46–48 px, bo góc 14–16 px.

## Logo

- [x] Dùng `logo_triangle_32px.png` phía trên form cho cả đăng nhập và đăng ký.
- [x] Giữ logo ở kích thước gốc để tránh phóng lớn ảnh raster gây mờ.
- [x] Dự phòng bản 24 px cho vị trí nhỏ nếu cần.
- Quyết định mới nhất về tối giản: chỉ hiển thị logo phía trên; không thêm slogan hoặc đoạn giới thiệu. Không lặp tên ứng dụng nếu không cần để nhận diện.

## Nội dung và typography

- [x] Mỗi dòng chữ phải giúp thao tác hoặc hiểu trạng thái; chỉ thêm khi cần thiết.
- [x] Hai tab “Đăng nhập” / “Đăng ký” vừa chuyển chế độ vừa xác định form đang mở; không lặp tiêu đề bên dưới.
- [x] Bỏ các câu chào, câu dẫn, slogan, footer trang trí và nội dung chỉ để lấp khoảng trống.
- [x] Không thêm câu chuyển chế độ dưới nút vì đã có hai tab.
- [x] Dùng một font hỗ trợ tiếng Việt tốt; cỡ chữ nhập liệu dễ đọc.
- [x] Phân cấp bằng độ đậm, khoảng cách và căn chỉnh; hạn chế nhiều cỡ chữ hoặc nhiều màu chữ.
- [x] Dùng chữ tím than trên nền lavender, input trắng bán trong suốt và nút chính tím đậm.
- [x] Placeholder phải đủ tương phản để đọc rõ.

## Ô nhập và tương tác

- [x] Chuyển các nhãn phía trên ô nhập hiện tại thành placeholder ngắn trong ô.
- [x] Khi ô đã có dữ liệu, hiện tên trường thành nhãn nhỏ trong ô để người dùng vẫn nhận biết trường đang nhập.
- [x] Giữ tên hỗ trợ trình đọc màn hình cho các trường dù nhãn bên ngoài được bỏ.
- [x] Thêm biểu tượng mắt để ẩn / hiện mật khẩu cho cả hai form, kèm tooltip và tên hỗ trợ trình đọc màn hình.
- [x] Hướng dẫn định dạng chỉ xuất hiện khi cần, tránh hiển thị thường trực thành đoạn dài.
- [x] Đặt lỗi ngay dưới trường liên quan, ngắn gọn và chỉ rõ cách sửa.
- [x] Lỗi xác thực hoặc kết nối không gắn với một trường cần xuất hiện ở vị trí dễ thấy trong form.
- [x] Khi chuyển tab, giữ nền và có thể dùng chuyển cảnh mờ nhẹ, không gây xê dịch khó chịu.

## Form đăng nhập

- [x] Placeholder: “Tên đăng nhập”, “Mật khẩu”.
- [x] Một nút chính: “Đăng nhập”.
- [x] Không tự thêm đăng nhập Facebook/Twitter, “Ghi nhớ” hoặc “Quên mật khẩu” khi chưa có yêu cầu và luồng xử lý tương ứng.

## Form đăng ký

- [x] Giữ các trường hiện có: tên đăng nhập, mật khẩu, họ và tên, giới tính, ngày sinh.
- [x] Placeholder / lời nhắc: “Tên đăng nhập”, “Mật khẩu”, “Họ và tên”, “Giới tính”, “Ngày sinh”.
- [x] Bố trí giới tính và ngày sinh cùng hàng khi đủ chiều rộng.
- [x] Một nút chính: “Tạo tài khoản”.
- [x] Giữ cùng độ rộng và ngôn ngữ thiết kế với form đăng nhập.

## Kiểm tra khi triển khai

- [x] Kiểm tra hai form ở kích thước cửa sổ chính và kích thước cửa sổ nhỏ được ứng dụng hỗ trợ.
- [x] Kiểm tra nền không méo, logo rõ, chữ và placeholder đủ tương phản.
- [x] Kiểm tra ô có nội dung, focus, lỗi và chuyển tab không chồng lấn hoặc cắt chữ.
- [x] Kiểm tra thao tác bàn phím, thứ tự Tab và gửi form bằng Enter.
- [x] Kiểm tra ẩn / hiện mật khẩu không mất dữ liệu hoặc làm lộ mật khẩu ngoài ý muốn.
- [x] Kiểm tra đăng nhập / đăng ký và các trạng thái đang xử lý, thành công, thất bại vẫn hoạt động với luồng xác thực hiện có.
- [x] Chụp và xem lại giao diện thực tế trước khi bàn giao.

## Nghiệm thu LAVENDER-01 — 2026-10-16

- Trạng thái: hoàn tất sau hai vòng review sửa lỗi; owner đã xem ảnh JavaFX thực tế ở giao diện sáng/tối, form trống/có dữ liệu/lỗi, cửa sổ chính và cửa sổ nhỏ.
- Executor: Antigravity, model `gemini-3.8-flash-high`; conversation `b7848f49-ece5-47bb-a4b6-10afac6d2a7b`. Owner: Codex/Lien.
- Kiểm tra owner trên mã cuối: `.\mvn.cmd test -pl client` — BUILD SUCCESS, 78 tests, 0 failures/errors/skipped, kết thúc 18:11:34 +07:00.
- Kiểm tra riêng Lavender: 12 tests đạt; bộ render JavaFX: `LAVENDER_01_VALIDATION_PASS checks=37`, 12 ảnh, BUILD SUCCESS và thoát bình thường.
- `git diff --check`: đạt. Luồng backend/protocol không sửa; thay đổi sẵn có ở `RunApplication.md` được giữ nguyên.
- Cửa sổ đăng nhập mặc định 1380 × 880, giới hạn theo vùng màn hình khả dụng; form rộng tối đa 400 px, hỗ trợ cuộn ở cửa sổ nhỏ 720 × 480. Kích thước ảnh chụp nội dung nhỏ hơn kích thước cửa sổ do viền/title bar Windows.
- Logo 32 px đang dùng trên form; bản 24 px được đưa vào resources dự phòng.
- Báo cáo: [LAVENDER_IMPLEMENTATION.md](docs/ui/LAVENDER_IMPLEMENTATION.md). Ảnh: [đăng nhập](docs/ui/screenshots/lavender/01_login_main_light_1380x880.png), [đăng ký](docs/ui/screenshots/lavender/05_register_main_light_1380x880.png).
- Giới hạn kiểm chứng: kiểm tra module client với các dependency đã có local; không chạy lại toàn bộ reactor hoặc nghiệm thu kết nối hai máy. Test còn cảnh báo JavaFX unnamed module và lookup màu của hộp thoại dataset ngoài phạm vi Lavender, nhưng không có test thất bại.

## Nghiệm thu LAVENDER-02 — 2026-10-16

- Owner đã review diff so với snapshot bản LAVENDER-01 và các ảnh thực tế cho đăng nhập/đăng ký, dữ liệu trống/có dữ liệu/lỗi, light/dark, cửa sổ chính/nhỏ. Lỗi cắt chữ giới tính sau tăng font đã sửa bằng phân bổ hàng cân bằng và bỏ padding lồng nhau.
- Antigravity: `gemini-3.8-flash-high`; conversation `523ed51c-729d-44a3-b360-e31f69ef023a`; một vòng refactor sau review ảnh. Không commit/reset thay đổi sẵn có.
- Owner chạy `.\mvn.cmd test -pl client` trên bản cuối: BUILD SUCCESS, **80 tests, 0 failures/errors/skipped**, kết thúc 20:46:22 +07:00.
- Bộ Lavender: 14 tests đạt; render `LAVENDER_02_VALIDATION_PASS checks=64`, 16 ảnh; `git diff --check` đạt.
- Font được nạp và kiểm tra sau applyCss: `Cormorant Garamond SemiBold`; TTF và OFL được đóng gói. Logo được phóng từ PNG 32 px lên 56 px nên có độ mềm của raster.
- Hover được xác minh bằng trạng thái CSS mô phỏng và kiểm tra màu/alpha/kích thước; native Robot không đưa sự kiện hover tới cửa sổ tin cậy trong phiên kiểm tra. Không tuyên bố đã nghiệm thu rê chuột vật lý. Nguyên nhân OS cụ thể chưa xác định.
- Báo cáo: [LAVENDER_02_IMPLEMENTATION.md](docs/ui/LAVENDER_02_IMPLEMENTATION.md). Ảnh: [đăng nhập](docs/ui/screenshots/lavender-02/01_login_main_light_1380x880.png), [đăng ký có dữ liệu](docs/ui/screenshots/lavender-02/10_register_populated_light.png).
- Phạm vi kiểm tra toàn bộ module client; không chạy lại toàn bộ reactor. Cảnh báo JavaFX unnamed module và lookup màu trong test dataset ngoài phạm vi vẫn có, không làm test thất bại.

## Nghiệm thu SHELL-03 — 2026-10-16

- Owner đã review diff main.fxml/MainController/layout.css, các token theme mới và bộ kiểm tra sidebar; xem ảnh light/dark mở/thu, ảnh đang xoay logo và trạng thái cửa sổ nhỏ/chuyển trang. Hoàn tất một vòng refactor để tách animation rộng 220 ms khỏi logo360 độ/400 ms, sửa tên trang và family font.
- Executor Antigravity `gemini-3.8-flash-high`; conversation `55f7b6f5-c5ef-475a-ab93-836401ec9975`. Baseline thay đổi cũ được giữ nguyên, không commit/reset.
- `.\mvn.cmd test -pl client`: BUILD SUCCESS, **86 tests, 0 failures/errors/skipped**, kết thúc 21:56:32 +07:00. Trong đó 6 test SHELL-03 đạt.
- `Shell03UiValidationRunner`: `SHELL_03_VALIDATION_PASS checks=22`, 14 ảnh trong `docs/ui/screenshots/shell-03/`; logo tại300 ms đo287.625 độ, kết thúc chuẩn hóa0. `git diff --check` đạt.
- Light foreground mặc định#747CA8, lớp nền#E4E6EA alpha0.10 cho cả sidebar/header; dark foreground#9DA3C7 với nền tương ứng. Chỉ nền trong scene có alpha, không làm cửa sổ Windows trong suốt.
- Phím Enter/Space/Ctrl+B được kiểm tra bằng sự kiện tổng hợp; hover/focus probe được ghi là mô phỏng. Không khẳng định kiểm tra native OS input trong đợt này. Nền screenshot lỗi mất kết nối phản ánh fixture render không có server, không phải chứng cứ lỗi production.
- Báo cáo: [SHELL_03_IMPLEMENTATION.md](docs/ui/SHELL_03_IMPLEMENTATION.md). Ảnh chính: [light](docs/ui/screenshots/shell-03/01_desktop_light_expanded_1380x880.png), [dark](docs/ui/screenshots/shell-03/03_desktop_dark_expanded_1380x880.png).
