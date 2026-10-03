# AUTH-01 Changelog

## Structural Rebuild (Login & Register)

### 1. CSS & Dimensions
- Cập nhật `screens/auth.css`:
  - Khóa width `.auth-panel` và `.auth-modal` theo chuẩn thiết kế mới (360px - 400px, preferred 380px).
  - Tăng padding lên `32px` để form thoáng hơn ở chế độ 1 cột.

### 2. Standalone Login (login.fxml)
- Xóa bỏ cấu trúc form 2 cột ở phần Đăng ký (Register), chuyển hoàn toàn sang 1 cột (ngoại trừ cụm Giới tính / Ngày sinh vẫn chia nửa).
- Điều chỉnh hệ thống Title: Đưa khối Title chung lên sát Brand logo, nhường chỗ cho khối Title riêng từng form nằm ngay trên danh sách input field.
- Sử dụng `StackPane` bọc ngoài `panelLogin` và `panelRegister` để giữ khung không bị dịch chuyển đột ngột (layout jump) khi người dùng switch chế độ.
- Tất cả các `fx:id` và behavior được giữ nguyên hoàn toàn. Không sử dụng `layoutX/Y`.

### 3. Modal Auth (auth_modal.fxml)
- Áp dụng cấu trúc StackPane (tương tự `login.fxml`) để xử lý chiều cao tự nhiên khi switch panel.
- Áp dụng layout form Đăng ký 1 cột tương tự Standalone.
- Bọc lại Header modal để chứa tiêu đề "Tài khoản hệ thống" hợp lý.

### 4. Code Health
- Không có bất kỳ style inline nào.
- Build và Test (JavaFX Controller behavior) chạy ổn định mà không xảy ra NPE.

*Note: Visual polish, typography, và animation sẽ được thực hiện ở phase AUTH-02/AUTH-03.*
