# AUTH-03 Responsive Specification

## Design Direction
Bám sát nguyên tắc true centering, 2/3 window rule, compact height mode và multi-monitor policy cho giao diện Authentication. Đảm bảo form an toàn, không bị vỡ hoặc che khuất trên bất kỳ kích thước nào.

## 1. Window Sizing Formula (2/3 Rule)
- Kích thước cửa sổ (Stage) khi khởi động không vượt quá 2/3 không gian khả dụng (visual bounds) của màn hình được chọn.
- **Max Constraints**:
  - `maxAllowedWidth = visualWidth * 2/3`
  - `maxAllowedHeight = visualHeight * 2/3`
  - `targetWidth = min(maxAllowedWidth, 1040)`
  - `targetHeight = min(maxAllowedHeight, 680)`
- **Min Constraints**:
  - `effectiveMinWidth = min(720, maxAllowedWidth)`
  - `effectiveMinHeight = min(480, maxAllowedHeight)`

## 2. True Centering
Thay vì dùng `centerOnScreen()`, Stage được căn giữa chính xác dựa vào visual bounds của màn hình (tránh thanh taskbar):
- `x = visualBounds.minX + (visualWidth - targetWidth) / 2`
- `y = visualBounds.minY + (visualHeight - targetHeight) / 2`

## 3. Multi-monitor Policy
- Xác định screen đang chứa `primaryStage` nếu có.
- Nếu không xác định được, fallback về `Screen.getPrimary()`.
- Căn giữa và tính toán 2/3 rule dựa trên screen đã được xác định thay vì hardcode.

## 4. Compact-Height Mode
Trigger: `scene.height < 560px`.
Khi kích hoạt, class `.compact-height` được gán vào root `Scene` (thông qua property listener).
- Giảm padding của Auth Card (`auth-panel`) từ 24px xuống 16px.
- Giảm khoảng cách (`spacing`) giữa các section trong form từ 20px xuống 12px, 16px xuống 10px.
- Giữ nguyên các trường bắt buộc, nút bấm, và nhãn lỗi/trạng thái quan trọng.

## 5. Scroll Safety
- `login.fxml` và `auth_modal.fxml` (trong bối cảnh root) tận dụng `fitToWidth="true"`, `fitToHeight="true"`.
- `vbarPolicy="AS_NEEDED"` cho phép scroll theo chiều dọc khi màn hình quá lùn (dưới 480px).
- `hbarPolicy="NEVER"` cấm scroll ngang, Auth Card sẽ tự shrink tới min-width 360px an toàn.
- Focused field vẫn giữ được tầm nhìn thông qua native focus scroll handling.

## 6. CSS & Structural Refactoring
- Gỡ bỏ toàn bộ hardcoded `spacing="20"`, `spacing="16"` trong FXML.
- Thay thế bằng các class điều hướng dọc: `.auth-panel-content`, `.auth-header-box`, `.auth-fields-box`, `.auth-field-group`, `.auth-action-box`.
- Quản lý spacing qua CSS giúp Compact Mode hoạt động mượt mà khi switch state.

## 7. Tested Environment Matrix
- Khung nhìn chuẩn (1366x768, 1920x1080, 2560x1440) qua Test Runner.
- Khung nhìn hẹp/compact (720x480).
- Scale 125%/150% được support tự động bởi JavaFX DPI aware logic, form shell vẫn fix 360-400px.

## 8. Residual Limitations
- Việc Resize trực tiếp (kéo thả góc cửa sổ) nếu vượt qua threshold 560px sẽ trigger `.compact-height` theo thời gian thực (được cover).
- Form Auth Modal hiện không hỗ trợ 2/3 rule độc lập mà dựa vào Stage của `showMainView()`.
