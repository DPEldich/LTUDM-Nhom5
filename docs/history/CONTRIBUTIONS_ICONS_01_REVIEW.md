# CONTRIBUTIONS-ICONS-01 — Bộ icon màu cho Cống hiến

- Kết quả: hoàn tất, 2026-11-10. Đây là yêu cầu giao diện tiếp theo của CONTRIBUTIONS-01; giữ nguyên biên bản nghiệm thu trước.
- Executor: Antigravity, `gemini-3.8-flash-high`; conversation `f5e61861-4e69-44fa-8cab-cc0615f069b3`.
- Owner review: Codex; 1 vòng yêu cầu sửa sau khi ảnh đầu cho thấy lớp căn kích thước SVG bị tô vàng thành hình vuông. Lỗi đã được sửa bằng selector riêng cho hình sao và kiểm tra lớp căn kích thước trong suốt ở cả hai theme.
- Baseline: HEAD `688f38ec66fee2fdf9a32888357006ede5c5f86a` cùng các thay đổi chưa commit của CONTRIBUTIONS-01. Đã lưu bản chụp và SHA256 trước task trong `target/contributions-icons-01/`; không commit/push.

## Thay đổi đã rà

Cúp tím–xanh cho sidebar; cúp vàng–cam ở đầu trang; sao vàng tô đầy cho bảng và từng hàng; biểu đồ cột xanh dương–ngọc thay icon play; icon làm mới xanh, cảnh báo cam đỏ và kho dữ liệu tím nhạt. Tất cả dùng SVGPath JavaFX, đổi sắc độ theo theme sáng/tối và giữ Liquid Glass, kích thước bảng, số hạng, huy chương cùng hành vi thống kê.

So với baseline, chỉ 5 file mã/test thay đổi: `MainController.java` (dòng icon Cống hiến), `IconHelper.java`, `ContributionsController.java`, `contributions.css`, `ContributionsClientFeatureTest.java`. Hàm `IconHelper.createIcon(...)` cũ được đối chiếu và giữ nguyên; không đổi backend, giao thức, dependency hay dữ liệu. Biên bản này do owner thêm sau rà soát.

## Kiểm chứng

```powershell
.\mvn.cmd -pl client -am '-Dtest=ContributionsClientFeatureTest,DatasetStarClientFeatureTest' '-Dsurefire.failIfNoSpecifiedTests=false' test
git diff --check
```

**17 tests đạt**, 0 failure/error/skipped: 8 test Cống hiến và 9 test hồi quy star. Build và kiểm tra whitespace đạt. Test kiểm tra màu thực của SVG, kích thước icon, lớp căn kích thước trong suốt, căn cột và các kiểm thử vòng đời client đã có.

Owner đã xem 6 ảnh trong `client/target/contributions-icons-01/screenshots/` (có bản sao tại `target/contributions-icons-01/screenshots/`): sáng/tối × rộng 1366×900/hẹp 1000×680, trạng thái lỗi/rỗng và nút sidebar. Sao có hình đúng, nhãn/cột không bị lệch bởi icon mới; báo cáo mới không có cảnh báo CSS về token không xác định.

Giới hạn: ảnh dùng fixture dữ liệu mẫu, chưa thao tác nghiệm thu trực tiếp trên phiên ứng dụng đang mở. Không chạy lại toàn bộ test repository vì phạm vi chỉ là icon client. Mở lại client để nạp bộ icon mới.
