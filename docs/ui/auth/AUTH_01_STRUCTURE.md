# AUTH-01 Structure Result

## Overview
Giao diện Đăng nhập và Đăng ký đã được đập đi xây lại về mặt cấu trúc (hierarchy) nhằm chuẩn bị cho việc áp dụng typography và visual polish (ở phase AUTH-02). 

## 1. Composition
- Form được bọc trong một **Auth Card** (380px preferred width, min 360px, max 400px).
- Không còn thiết kế chia cột phức tạp, form Đăng ký giờ đây đã áp dụng thiết kế One-Column thẳng từ trên xuống để người dùng dễ focus.
- Form được center trên màn hình bằng `StackPane` root (trong modal) hoặc thông qua `ScrollPane` (đối với standalone).

## 2. Segmented Mode Layout
- Mặc dù vẫn sử dụng `VBox` với `managed=false` để ẩn hiện nội dung, hai VBox `panelLogin` và `panelRegister` nay được bọc trong một **StackPane** chung (Form Content Region).
- Điều này đảm bảo khi chuyển mode, form sẽ luôn bung từ đỉnh (TOP_CENTER) và chiều cao card tự động giãn ra một cách mượt mà theo nội dung thực tế (chiều cao tự nhiên) thay vì bị giật khung.

## 3. Contract Preservation
- 100% `fx:id` (ví dụ: `msgLogin`, `tabRegister`, `regDob`) được giữ nguyên.
- Logical Tab order từ trên xuống dưới được bảo toàn (Username -> Password -> Submit).
- Phím tắt `Enter` để nhảy trường và Submit vẫn hoạt động vì luồng Controller không bị tác động.
- Dữ liệu demo (demo/demo123) vẫn được hiển thị nguyên vẹn.

## 4. Light/Dark Compatibility
- Không có một giá trị HEX màu hoặc px (cho margin/padding bất hợp lý) nào được hardcode inline.
- Toàn bộ form sử dụng CSS classes (`styleClass`) và thừa kế các Design Tokens (-color-bg-base, -color-separator). Do đó, giao diện tự động tương thích mượt mà với Dark Mode.
