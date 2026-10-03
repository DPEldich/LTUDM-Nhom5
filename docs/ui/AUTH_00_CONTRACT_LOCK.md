# AUTH-00: Contract Lock

Để đảm bảo việc cấu trúc lại UI/Presentation layer không làm hỏng logic xác thực và nghiệp vụ của ứng dụng, các ràng buộc (contracts) sau phải được giữ nguyên hoàn toàn (KHÔNG ĐƯỢC PHÉP THAY ĐỔI).

## 1. FXML IDs (The Contract)
Bất kỳ FXML mới nào cũng BẮT BUỘC phải giữ lại chính xác các `fx:id` này, vì chúng được ánh xạ trực tiếp với `@FXML` trong Java Controllers.

### 1.1. Component dùng chung (LoginController & AuthModalController)
- **Controls Chuyển Đổi Chế Độ**:
  - `tabLogin` (Button): Nút kích hoạt form Đăng nhập.
  - `tabRegister` (Button): Nút kích hoạt form Đăng ký.
  - `panelLogin` (VBox): Vùng chứa nội dung form Đăng nhập.
  - `panelRegister` (VBox): Vùng chứa nội dung form Đăng ký.

- **Form Đăng Nhập (Login)**:
  - `loginUsername` (TextField): Trường nhập tên đăng nhập.
  - `loginPassword` (PasswordField): Trường nhập mật khẩu.
  - `btnSubmitLogin` (Button): Nút xác nhận đăng nhập.
  - `msgLogin` (Label): Nơi hiển thị thông báo lỗi/thành công cho quá trình đăng nhập.
  - `noteLogin` (HBox): Vùng gợi ý (ví dụ: thông tin tài khoản demo).

- **Form Đăng Ký (Register)**:
  - `regUsername` (TextField): Trường nhập tên đăng nhập đăng ký.
  - `regPassword` (PasswordField): Trường nhập mật khẩu đăng ký.
  - `regFullName` (TextField): Trường nhập họ và tên đầy đủ.
  - `regGender` (ComboBox<String>): Trường chọn giới tính.
  - `regDob` (DatePicker): Trường chọn ngày sinh.
  - `btnSubmitRegister` (Button): Nút xác nhận tạo tài khoản.
  - `msgRegister` (Label): Nơi hiển thị thông báo lỗi/thành công cho quá trình đăng ký.
  - `noteRegister` (HBox): Vùng gợi ý của form đăng ký.

### 1.2. Component riêng biệt (Chỉ có ở Standalone hoặc Modal)
- **Standalone Login (login.fxml)**:
  - `brandMark` (StackPane): Dùng để render icon ứng dụng bằng code (`IconHelper`).

- **Modal Auth (auth_modal.fxml)**:
  - `iconModalHead` (StackPane): Chứa icon tiêu đề của modal.
  - `btnCloseModal` (Button): Nút đóng modal.

## 2. Các Behavior Của Controller Bị Khóa
Không được phép sửa đổi Controller (`LoginController.java` và `AuthModalController.java`). Các behavior sau được kế thừa và đóng băng:

1. **Submit Behavior**:
   - Validation kiểm tra rỗng các trường bắt buộc (Username, Password, FullName).
   - Kiểm tra tồn tại/trùng lặp User (thông qua `AppState`).
2. **Keyboard Binding**:
   - Người dùng có thể nhấn `Enter` để nhảy focus sang trường tiếp theo.
   - Khi ở trường nhập cuối (như Password đối với Login, hoặc FullName đối với Register), nhấn `Enter` sẽ tự động trigger hàm Submit.
3. **SetTab Behavior**:
   - Khi gọi `setTab("login")` hoặc `"register"`, controller sẽ:
     - Xóa/thêm class `auth-segment-btn-active`.
     - Toggles `visible` và `managed` của `panelLogin` và `panelRegister`.
     - `requestFocus()` vào ô nhập đầu tiên của form hiện tại (ví dụ: `loginUsername`).
4. **Navigation**:
   - Đăng nhập xong ở **standalone** -> Chuyển sang `App.showMainView()`.
   - Đăng nhập xong ở **modal** -> Chuyển sang `AppState.getInstance().navigateTo("overview")` và trigger `onCloseCallback`.

*Kết luận: Bất cứ nỗ lực Redesign nào ở Presentation Layer cũng chỉ được phép thay đổi cấu trúc bọc bên ngoài (layout wrappers), styling, padding, màu sắc, font chữ. KHÔNG ĐƯỢC đổi kiểu control (vd: TextField sang ComboBox) hay xóa/đổi tên `fx:id`.*
