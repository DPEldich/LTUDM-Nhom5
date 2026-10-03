# AUTH-00: Current Auth Audit

## 1. Auth Structure Hiện Tại
Hệ thống xác thực hiện tại được chia thành 2 luồng (flows) song song với giao diện và logic Controller gần như tương đồng nhau:

### 1.1. Standalone Login View
- **FXML**: `src/main/resources/com/algorithmstudio/view/login.fxml`
- **Controller**: `src/main/java/com/algorithmstudio/controller/LoginController.java`
- **Vai trò**: Màn hình đăng nhập/đăng ký độc lập xuất hiện khi ứng dụng khởi động (nếu người dùng chưa đăng nhập).
- **Cấu trúc FXML**: Gốc là `ScrollPane` (styleClass `auth-root`), bên trong là `StackPane` (`auth-container`) bọc một `VBox` (`auth-panel`).

### 1.2. Modal Auth View
- **FXML**: `src/main/resources/com/algorithmstudio/view/auth_modal.fxml`
- **Controller**: `src/main/java/com/algorithmstudio/controller/AuthModalController.java`
- **Vai trò**: Modal đăng nhập/đăng ký được nhúng bên trong app (có thể được gọi khi hết hạn session hoặc các luồng phụ).
- **Cấu trúc FXML**: Gốc là `VBox` (styleClass `auth-modal`), chiều rộng cố định (prefWidth 460, maxWidth 480). Hỗ trợ nút đóng (Close Button) phụ thuộc vào trạng thái đăng nhập.

## 2. Các State Thực Sự Đã Tồn Tại
Thông qua mã nguồn Controller, các trạng thái sau đang tồn tại thực tế:
1. **Mode State**: Đang ở form Đăng nhập (Login) hoặc form Đăng ký (Register). Chuyển đổi bằng cách gỡ/thêm class `auth-segment-btn-active` và thay đổi thuộc tính `visible` / `managed` của các Panel.
2. **Message State**: 
   - **Error**: Lỗi trống trường, sai mật khẩu, trùng username (sử dụng class `auth-error-msg`).
   - **Success**: Đăng ký thành công, đăng nhập thành công (sử dụng class `auth-success-msg`).
3. **Pre-filled State**: Username `demo` / Password `demo123` được điền sẵn ở chế độ Login.
4. **Close Button Visibility (Modal)**: Chỉ hiện nút X đóng modal khi `AppState.getInstance().isLoggedIn()` trả về true.

## 3. Window/Stage Behavior
Theo `App.java`:
- Khi ứng dụng khởi động chưa login, cửa sổ được thiết lập:
  - Width x Height: 440 x 580
  - MinWidth x MinHeight: 420 x 520
  - Vị trí: `centerOnScreen()`
  - Resizeable: Mặc định (nhưng FXML dùng `ScrollPane` fitToWidth/fitToHeight để chống tràn layout khi co nhỏ).

## 4. Responsive / Theme / Accessibility Baseline
- **Responsive**: Form tự co giãn dọc nhờ ScrollPane (bản standalone). (Statically inferred từ mã nguồn, actually tested khi resize màn hình).
- **Theme**: Tuân thủ hệ thống biến CSS hiện hành (e.g., `-color-bg-control-pressed`, `-color-accent-fill`). (Actually tested).
- **Accessibility**: Các component input và button đều có thẻ `accessibleText`. Tooltip được dùng cho nút Close ở Modal. (Statically inferred).
- **Keyboard Shortcuts**: Người dùng có thể nhấn phím `Enter` để nhảy (focus) sang trường tiếp theo, hoặc để kích hoạt (submit) form. (Actually tested).

## 5. Risk Register
- **Stage/Window Sizing**: Nếu đổi layout sang chia cột (split-screen), kích thước tĩnh (440x580) sẽ bị vỡ, rủi ro cắt xén (clipping).
- **Mode Switch Layout Stability**: VBox chứa Login và Register dùng thuộc tính `managed` và `visible` để ẩn/hiện, việc đổi từ VBox sang cấu trúc khác có thể phá vỡ tính ổn định của việc chuyển tab.
- **FXML/Controller Binding Risk**: Việc xóa nhầm một fx:id không dùng trực quan nhưng có gọi trong logic sẽ gây crash (NullPointerException).
- **Focus/Default Button Risk**: Rủi ro mất chuỗi tab-order hoặc hỏng tính năng bấm `Enter` để submit nếu thay đổi các control thành phần.
- **Compact-height Risk**: Giao diện đăng ký dài hơn giao diện đăng nhập, nếu không có ScrollPane sẽ vỡ khi thu nhỏ chiều cao.
- **Theme Cascade**: Sửa đổi CSS cục bộ có thể bị đè nếu không tuân thủ tính đặc trưng (specificity) của hệ thống.
- **Scope Creep vào Auth Logic**: Rủi ro lớn nhất là lỡ tay chèn thêm validation hoặc thay đổi luồng đăng nhập (business flow).
