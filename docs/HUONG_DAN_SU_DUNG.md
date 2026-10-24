# Hướng dẫn sử dụng và demo

Chuẩn bị theo [hướng dẫn cài chạy](CAI_DAT_VA_CHAY.md). Giữ server và PostgreSQL chạy trong suốt buổi demo.

## Tài khoản và Trial

Đăng ký tài khoản rồi đăng nhập; đăng ký không tự đăng nhập. Tài khoản GUI khác role PostgreSQL. Chọn **Use Trial** để vào workspace chưa xác thực.

| Màn hình Trial | Được dùng | Cần đăng nhập |
| --- | --- | --- |
| Tổng quan | Điều hướng trong phạm vi Trial | Trang tài khoản |
| Graph | Nhập cơ bản, chọn thuật toán, phân tích, xuất PNG | Nhập nâng cao, mô phỏng, CSV nếu có |
| CPU | Nhập cơ bản, chạy thuật toán | Nhập nâng cao, so sánh, CSV, mô phỏng |
| Bộ dữ liệu | Danh sách công khai, tìm kiếm, lọc, phân trang | Tạo và mọi thao tác trong card, gồm tải/sử dụng |

Chức năng khóa mở dialog yêu cầu đăng nhập. Hủy giữ dữ liệu; Đăng nhập hoặc Thoát kết thúc Trial và quay về màn hình đăng nhập. Graph hiện xuất PNG.

## Kịch bản đánh giá

1. Mở Trial, kiểm tra bốn tab, chạy Graph/CPU cơ bản và thử chức năng bị khóa.
2. Thoát Trial, đăng ký rồi đăng nhập; kiểm tra quyền tài khoản được mở.
3. Graph: dùng dữ liệu mặc định hoặc nhập 10–20 đỉnh không cô lập, trọng số không âm. Chọn nguồn/đích, chạy Dijkstra và A*, đối chiếu đường đi/chi phí trên cùng đầu vào.
4. Kéo đỉnh đổi bố cục, mở nhiều workspace, xuất PNG rồi mở ảnh kiểm tra. Mở mô phỏng, thử Play/Pause/Step.
5. CPU: nhập 4–12 tiến trình có arrival bằng 0, burst dương. Chạy lần lượt 6 thuật toán, điền quantum/priority theo biểu mẫu. Kiểm tra Gantt, chỉ số và Compare trên cùng đầu vào; thử mô phỏng.
6. Lưu Graph/CPU thành dataset, tìm kiếm/lọc/phân trang, nạp lại, đổi public/private. Dùng tài khoản thứ hai kiểm tra quyền với dữ liệu công khai và riêng tư.
7. Sửa hồ sơ, đổi mật khẩu, đăng xuất và đăng nhập lại.
8. Nhập dữ liệu sai để xem thông báo. Dừng server rồi gửi yêu cầu mới: ứng dụng cần báo lỗi mạng, không tự tính kết quả mới ở client.

Không có đường đi là kết quả hợp lệ, khác lỗi nhập liệu. Dataset xung đột version cần tải lại trước khi sửa. Mất kết nối/restart server cần đăng nhập lại. Ảnh xuất và dữ liệu lưu cần mở lại kiểm tra trực tiếp.
