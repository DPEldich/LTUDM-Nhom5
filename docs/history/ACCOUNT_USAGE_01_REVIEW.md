# ACCOUNT-USAGE-01 — Nghiệm thu thống kê sử dụng

- Ngày: 2026-11-11. Kết quả: hoàn tất mã nguồn, giao thức, migration và kiểm thử; chưa áp dụng migration lên database đang dùng.
- Executor: Antigravity, `gemini-3.8-flash-high`; conversation `4023d09b-4bbc-4038-af2d-720dca708fa8`. Owner review: Codex.
- Baseline là HEAD `688f38ec66fee2fdf9a32888357006ede5c5f86a` cùng các thay đổi chưa commit từ các task trước, được lưu ở `target/account-usage-01/baseline/`. Không commit/push.
- Một vòng rà sửa được tiếp tục qua các lần CLI hết thời gian chờ. Owner sửa lỗi `BarChart` bind `accessibleText`: dùng `accessibleHelp` cho chú thích ngày đầy đủ, giữ binding của JavaFX.

## Hành vi

Thẻ **Số lượng sử dụng** nằm dưới hồ sơ cá nhân, dùng Liquid Glass sáng/tối và BarChart JavaFX. Bố cục hẹp có thứ tự Hồ sơ → Biểu đồ → Bảo mật. Biểu đồ cộng chung CPU/Graph, đủ 7 ngày trọn vẹn kết thúc vào hôm qua theo `Asia/Ho_Chi_Minh`, cột 0 có chiều cao 0, trục số nguyên, có tổng lượt và tooltip.

Chỉ nút Lập lịch/Phân tích chủ động mới tạo runId. Server ghi sau tính toán thành công; các lần tự chạy/reset/nạp dữ liệu, trace/mô phỏng và so sánh không cộng lượt. Kết quả Graph NO_PATH là một lần tính toán hợp lệ. Khóa `(user_id, run_id)` chống đếm trùng. Thời gian hoàn tất lấy từ clock server. API thống kê lấy userId từ principal đã xác thực.

Ghi thống kê thất bại làm yêu cầu tracked trả lỗi rõ ràng thay vì báo thành công nhưng mất lượt. Yêu cầu không tracked giữ hành vi cũ. Client loại phản hồi cũ khi đổi tài khoản/phiên, rời tab hoặc dispose; không hủy RPC trên transport dùng chung.

## Kiểm chứng

```powershell
.\mvn.cmd -pl client -am '-Dtest=AccountUsageProtocolTest,ServerAccountUsageFeatureTest,AccountUsageClientFeatureTest,AccountUsageOriginRegressionTest,ContributionsClientFeatureTest,DatasetStarClientFeatureTest' '-Dsurefire.failIfNoSpecifiedTests=false' test
git diff --check
```

Owner chạy reactor: **38 tests đạt, 0 failure/error/skipped** (protocol 4, server 9, client 25). Log: `target/account-usage-01/owner-tests.log`. Antigravity cũng chạy lại 21 test tính năng mới thành công. Đây là kiểm thử tập trung, không phải toàn bộ suite repository.

Đã kiểm tra chống trùng, phân quyền, tính toán thành công/thất bại, hủy trước ghi, lỗi storage, đồng hồ cố định qua ranh giới ngày/tháng/năm/năm nhuận và thao tác JavaFX Button.fire phân biệt thủ công/tự động. Client kiểm tra phản hồi cũ, đổi tài khoản, lỗi/thử lại và điều hướng. Owner xem ảnh render rộng/hẹp, sáng/tối và toàn bộ bằng 0 trong `client/target/account-usage-01/`; không còn lỗi JavaFX bind thuộc tính trợ năng trong báo cáo mới.

## Triển khai

Theo `docs/CAI_DAT_VA_CHAY.md`, build/cài các module rồi chạy `scripts/migrate.ps1 migrate` và `scripts/migrate.ps1 status`; cần V4 được áp dụng trước khi dùng tính năng. Cập nhật và khởi động lại cả client/server. Kiểm thử database chỉ dùng schema cô lập. Không thay đổi cấu hình local, khóa hoặc dữ liệu thật.

Giới hạn: dữ liệu bắt đầu được ghi từ khi triển khai, không phục hồi lịch sử cũ. Ảnh dùng fixture; chưa nghiệm thu trực tiếp trên phiên ứng dụng đang mở.
