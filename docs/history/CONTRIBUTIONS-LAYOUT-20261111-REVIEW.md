# CONTRIBUTIONS-LAYOUT-20261111 — Sửa chân trang Cống hiến

- Trạng thái: [x] Đã sửa và owner review đạt, ngày 2026-11-11.
- Đây là bản sửa tiếp theo của [CONTRIBUTIONS-01](CONTRIBUTIONS_01_REVIEW.md) và [CONTRIBUTIONS-ICONS-01](CONTRIBUTIONS_ICONS_01_REVIEW.md); giữ nguyên biên bản trước.
- Baseline: HEAD `fcdf072`, worktree sạch trước khi chạy; chưa commit/push.
- Executor theo yêu cầu người dùng: Antigravity, `gemini-3.8-flash-high`, conversation `511d7154-893b-4ea6-a407-c644221fce74`.
- Owner: Codex; 1 vòng yêu cầu siết kiểm thử sau rà soát.

## Thay đổi đã rà

`contributions.fxml` bật `fitToHeight` để nền nội dung phủ hết viewport khi ít dữ liệu, đồng thời vẫn giữ chiều cao nội dung dài và cuộn tới hàng cuối. Bỏ bốn nhãn mô tả nhỏ dưới tiêu đề trang và hai bảng.

`contributions.css` đồng bộ nền workspace, ScrollPane và viewport riêng của trang; nâng nền sáng từ `#F4F4F5` lên `#F8F8FA`, giữ nền tối `#151831`. Xóa CSS của các nhãn đã bỏ. Không cần thay đổi controller, CSS dùng chung, backend hay dependency.

`ContributionsClientFeatureTest.java` giữ tám test tính năng và thêm một test bố cục trong shell mô phỏng cấu trúc cuộn lồng của `main.fxml`: hai hàng tại 1366×866 phủ hết viewport; đủ mười hàng tại 1000×680 chuyển một cột, giữ chiều cao nội dung và sau khi cuộn, hàng cuối nằm trọn trong viewport con lẫn cha, đệm đáy còn nhìn thấy. Kiểm tra bằng bounds thực trên FX thread.

## Kiểm chứng

```powershell
.\mvn.cmd -pl client -am '-Dtest=ContributionsClientFeatureTest' '-Dsurefire.failIfNoSpecifiedTests=false' test
git diff --check
```

Owner chạy lại trên bản cuối: **BUILD SUCCESS; 9 tests, 0 failures, 0 errors, 0 skipped**. Kiểm tra whitespace đạt. Diff chỉ gồm ba file mã/test trên và biên bản này do owner thêm.

Owner đã xem ảnh render sáng/tối, ảnh ít hàng phủ kín chân trang và ảnh cuộn xuống hàng thứ mười trong `client/target/contributions-icons-01/screenshots/`. Ảnh fixture mới:

- `contributions-nested-shell-few-rows-fixed-bottom.png`
- `contributions-nested-shell-stacked-scrolled-bottom.png`

Giới hạn: chưa thao tác thủ công trên phiên ứng dụng đang chạy cùng dữ liệu server thật; không chạy toàn bộ test repository. Không có thay đổi dữ liệu hay tác vụ phụ thuộc cần mở khóa.
