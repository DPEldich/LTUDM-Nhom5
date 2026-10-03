# AUTH-00: Claude Compatibility & Redesign Bounds

Tài liệu này xác định những giới hạn và không gian sáng tạo có thể thực hiện trong quá trình Redesign UI cho Authentication phase, nhằm đảm bảo tuân thủ thiết kế từ Claude auth specification mà vẫn không vi phạm các "Contract Lock" (ràng buộc Controller).

## 1. Không Gian Thiết Kế An Toàn (What CAN be redesigned)
Chỉ những khía cạnh thuộc **Presentation Layer** mới được thay đổi an toàn:

### 1.1. Bố Cục Tổng Thể (Macro Layout)
- **Standalone Login**: Có thể thay đổi từ cấu trúc `ScrollPane > StackPane > VBox` thành một cấu trúc hiện đại hơn, ví dụ: Split-screen Layout (một bên là form, một bên là artwork/illustration hoặc text giới thiệu).
- **Modal Auth**: Có thể thay đổi chiều rộng, tỷ lệ chữ, viền, hoặc shadow để nhất quán với thiết kế Modal chung.

### 1.2. Bố Cục Chi Tiết (Micro Layout)
- Có thể thay thế các wrapper `VBox`, `HBox` không có `fx:id` bằng `GridPane` hoặc ngược lại để sắp xếp các control bên trong.
- **Form Controls**: Có thể thêm label ảo, icon bên trong text field (thông qua các class phụ), thay đổi placeholder (`promptText`) trên giao diện FXML.
- Có thể thêm các thành phần minh họa, typography hoặc label mô tả tĩnh mà không cần Controller quản lý.

### 1.3. Hệ Thống CSS / Theme
- Có thể bổ sung style class mới (`styleClass`) vào các thành phần FXML.
- Có thể thay đổi màu sắc, font chữ, border, padding, margin thông qua `theme.css` hoặc `components.css` hoặc tạo mới file CSS chỉ cho màn Login.
- Việc thay đổi các "Interaction States" (như `hover`, `focused`) là hoàn toàn an toàn và được khuyến khích.

## 2. Các Giới Hạn Tương Thích (What CANNOT be redesigned)

Dưới đây là các phân loại tương thích với đề xuất của Claude:

1. **Thêm Field Mới Để Submit** (VD: Confirm Password, Email)
   - **Phân loại**: **REJECT FOR SCOPE**
   - *Lý do*: Controller hiện tại không bắt validation hay lấy dữ liệu của các trường này, nếu thêm vào UI, nó sẽ chỉ mang tính chất trang trí (dead input).
   
2. **Logic Phân Tách Bằng Nhiều Step (Wizard Form)**
   - **Phân loại**: **REJECT FOR SCOPE**
   - *Lý do*: `LoginController` và `AuthModalController` đang kiểm tra tất cả các trường trên cùng một Form (cùng 1 panel). Chia nhỏ bằng UI có thể làm vỡ tính liền mạch của lệnh nhảy bằng phím Enter.
   
3. **Quên Mật Khẩu / Social Login (SSO)**
   - **Phân loại**: **DEFER**
   - *Lý do*: Tính năng chưa được hỗ trợ ở backend.
   - *Khuyến nghị*: Không thêm các nút ảo (dummy buttons) trừ khi design brief yêu cầu có placeholder "Đang phát triển".

4. **Kích Thước Cửa Sổ Khởi Động** (Split-screen layout)
   - **Phân loại**: **ACCEPT WITH MODIFICATION**
   - *Lý do*: Nếu đổi sang thiết kế dạng Split-screen cần một Stage to hơn (ví dụ 1024x768), ta buộc phải vào `App.java` để chỉnh `Scene` của `showLoginView()`. Việc sửa `App.java` này (chỉ 4 dòng liên quan đến Scene size) có thể chấp nhận được nếu được review kỹ, nhưng không được đụng vào logic chuyển hướng (navigation).

5. **Thiết Kế Lại Form Theo Kiểu Hiện Đại** (Thêm hình minh họa, chỉnh typography, màu sắc, margins, thêm icon label, đổi VBox thành GridPane)
   - **Phân loại**: **ACCEPT**
   - *Lý do*: Hoàn toàn nằm trong Presentation Layer, an toàn và đúng mục đích của việc làm mới giao diện.

## 3. Tổng Kết Khuyến Nghị Redesign
- **Cho UI-14 (Auth Redesign)**: Giữ nguyên tất cả các `fx:id`. Thiết kế một giao diện ấn tượng nhưng bám chặt vào khung xương của form cũ (Username + Password). 
- Phải đảm bảo Test chạy ổn định bằng cách không đổi thứ tự focus tab (liên quan đến `setOnKeyPressed` bằng nút Enter).
