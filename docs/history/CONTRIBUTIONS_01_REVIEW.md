# CONTRIBUTIONS-01 — Biên bản nghiệm thu

- Ngày: 2026-11-10.
- Kết quả: hoàn tất sau rà soát mã, giao thức, truy vấn, vòng đời client và ảnh render JavaFX.
- Baseline: `688f38ec66fee2fdf9a32888357006ede5c5f86a`; chưa commit/push.
- Executor: Antigravity, `gemini-3.8-flash-high`, conversation `131216a1-225d-495a-8be2-be15a5767101`.
- Owner review: Codex; 2 vòng yêu cầu sửa. Hai lần CLI hết thời gian chờ 20 phút được tiếp tục trong cùng conversation; không gặp lỗi quota.

## Hành vi đã nghiệm thu

Tab **Cống hiến** nằm sau **Bộ dữ liệu**, gồm hai bảng Top 10 công khai toàn thời gian: nhiều star nhất và nhiều lượt nạp thành công nhất. Mỗi bảng gộp CPU/Graph, có số hạng và huy chương vàng/bạc/đồng cho ba vị trí đầu. Dữ liệu được sắp xếp tại server trước khi phân trang; đồng điểm dùng ngày tạo rồi ID giảm dần.

Client dùng Liquid Glass, hỗ trợ sáng/tối và bố cục hai cột/một cột. Mỗi bảng có trạng thái tải, lỗi/thử lại, rỗng và làm mới độc lập. Token riêng từng bảng cùng generation của controller/session loại phản hồi cũ; không hủy RPC đang chạy vì transport được dùng chung. Xem bảng không thay đổi star hoặc lượt dùng.

Tái sử dụng `DATASET_LIST`, bổ sung sort `TOP_USAGE`; không thêm migration hoặc dependency. Cần cập nhật và khởi động lại cả client lẫn server.

## Kiểm chứng

```powershell
.\mvn.cmd -pl client -am '-Dtest=ContributionsProtocolContractTest,OwnerSchemaContractTest,ServerContributionsFeatureTest,ServerDatasetStarFeatureTest,ContributionsClientFeatureTest,DatasetStarClientFeatureTest' '-Dsurefire.failIfNoSpecifiedTests=false' test
git diff --check
```

Kết quả: **48 tests, 0 failures, 0 errors, 0 skipped**, reactor build thành công; kiểm tra whitespace đạt.

| Phạm vi | Test class | Số test |
| --- | --- | ---: |
| Protocol | ContributionsProtocolContractTest | 4 |
| Protocol | OwnerSchemaContractTest | 13 |
| Server | ServerContributionsFeatureTest | 6 |
| Server | ServerDatasetStarFeatureTest | 8 |
| Client | ContributionsClientFeatureTest | 8 |
| Client | DatasetStarClientFeatureTest | 9 |

Server test dùng schema cô lập, kiểm tra hơn 10 bản ghi trộn CPU/Graph, loại private, phân trang, đồng điểm ngày tạo/ID, số đếm bằng 0, quyền Trial và hồi quy star/load idempotency. Client test kiểm tra yêu cầu PUBLIC/ALL/page 1/10, trạng thái độc lập, refresh chồng nhau, phản hồi muộn, kết nối Trial, disconnect/dispose, lỗi đồng bộ và hình học giao diện.

Đã xem ảnh render dữ liệu mẫu ở sáng/tối, rộng 1366×900 và hẹp 1000×680. Ảnh nằm trong `client/target/contributions-01/screenshots/` và bản sao `target/contributions-01/screenshots/` (thư mục build bị Git bỏ qua). Không còn cảnh báo CSS về token không xác định trong báo cáo test mới.

Giới hạn kiểm chứng: không chạy toàn bộ test của repository và chưa thao tác nghiệm thu thủ công trên phiên ứng dụng đang chạy với dữ liệu thật; ảnh là fixture kiểm thử. Không thay đổi cấu hình local, khóa hay dữ liệu ứng dụng thật.
