# ACCOUNT-USAGE-01-LAYOUT-FIX1 — Sửa chồng lấn tab Tài khoản

- Trạng thái: [x] Đã sửa và rà soát ngày 2026-11-11; thực hiện trực tiếp bằng Codex.
- Theo sau [ACCOUNT-USAGE-01](ACCOUNT_USAGE_01_REVIEW.md), giữ nguyên biên bản trước. Người dùng báo avatar/nút hồ sơ và các thành phần bị tràn trong tab Tài khoản.
- Baseline HEAD `fcdf072` cùng các thay đổi Cống hiến chưa commit của yêu cầu trước; giữ nguyên các thay đổi đó. Chưa commit/push.

## Nguyên nhân và bản sửa

CSS `.account-identity` đặt chiều cao tối thiểu 52px, ghi đè `minHeight="-Infinity"` trong FXML. Khi nhóm nút xuống hàng thứ hai, vùng tiêu đề bị co nhỏ hơn nội dung, khiến avatar/nút vượt đường viền và khoảng đệm.

Bỏ giá trị cố định này; đặt chiều cao tối thiểu của trang theo chiều cao ưu tiên để vùng cuộn giữ được đầy đủ nội dung. Controller chỉ chuyển bố cục khi qua ngưỡng đổi hàng/cột, và yêu cầu tính lại chiều cao ở lượt JavaFX kế tiếp sau thay đổi cấu trúc trong lúc layout. Giữ các hành vi tài khoản, thống kê và mật khẩu.

Write scope: `AccountController.java`, `view/account.fxml`, `css/screens/account.css`, `AccountUsageClientFeatureTest.java` và biên bản này. Không thêm dependency, không đổi backend/dữ liệu/cấu hình.

## Kiểm chứng

Test mới tái hiện lỗi trước khi sửa. Bản cuối đo các thành phần nằm trong khung và khoảng đệm, không giao nhau theo chiều dọc, nút đăng xuất cuộn tới được. Kiểm tra sáng/tối tại các độ rộng nội dung 1180 → 1100 → 970 → 740 → 1100 → 1180, chiều cao 748; bao gồm cả đổi hàng nút trong bố cục hai cột và chuyển một/hai cột.

```powershell
.\mvn.cmd -pl client -am '-Dtest=AccountUsageClientFeatureTest,AccountPasswordModalTest,AccountUsageOriginRegressionTest' '-Dsurefire.failIfNoSpecifiedTests=false' test
git diff --check
```

**BUILD SUCCESS; 34 tests, 0 failures, 0 errors, 0 skipped**: thống kê client 7, mật khẩu 25, nguồn ghi nhận sử dụng 2. Log: `target/account-layout-final-tests.log`. Whitespace đạt.

Đã chạy thêm `AccountUi01Test`: 4/7 đạt, 3 lỗi cũ. Chạy riêng class này trên ba file production lấy nguyên từ HEAD trước sửa tái hiện đúng ba lỗi: selector chú thích chọn ghi chú biểu đồ 11px thay vì 13px; màu ghi chú biểu đồ trong suốt thay vì màu ô thông báo; tìm Text trên nút sửa hồ sơ hiện chỉ có icon trả null. Không thay đổi test cũ để bỏ qua các lỗi đó. Log đối chiếu: `target/account-layout-legacy-baseline.log`; log chạy cùng các test liên quan trên bản sửa: `target/account-layout-owner-tests.log`.

Đã xem ảnh render sáng/tối trong `client/target/account-usage-01/account_layout_*.png`. Giới hạn: fixture dùng dữ liệu mẫu, chưa nghiệm thu thủ công với server thật; không chạy toàn bộ suite. Không có tác vụ phụ thuộc cần mở khóa.
