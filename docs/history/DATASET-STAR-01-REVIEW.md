# DATASET-STAR-01 — Nghiệm thu mã nguồn

Ngày: 10/11/2026. Trạng thái: hoàn tất tính năng và rà soát mã nguồn; chưa áp dụng migration lên database đang dùng hoặc khởi động lại ứng dụng của người dùng.

## Phạm vi đã hoàn thành

- Star/Hủy Star ở góc dưới bên phải card, dưới nhóm thao tác; hiển thị tổng lượt và trạng thái đã chọn. Dùng cùng cỡ chữ 13px, chiều cao 30px, bo góc và xử lý focus/disabled của nhóm thao tác hiện tại; kiểm tra sáng/tối và cửa sổ rộng/hẹp.
- Top Star và Stared cạnh tìm kiếm, chọn luân phiên hoặc bỏ chọn để về mặc định. Stared ưu tiên dữ liệu đã chọn và giữ các dữ liệu còn lại. Đổi chế độ về trang 1; thao tác Star giữ trang, loại và từ khóa hiện tại.
- Sắp xếp trên server trước phân trang, giữ đúng thứ tự Đồ thị/CPU qua danh sách chung khi chọn Tất cả. Giới hạn một Star trên mỗi cặp tài khoản/bộ dữ liệu bằng khóa chính V3.
- API đặt trạng thái rõ ràng, khóa hàng dataset trong transaction trước khi kiểm tra quyền/ghi Star, xử lý gửi lặp và đồng thời. Star không thay đổi phiên bản, lượt nạp hay thời gian sửa nội dung. Dữ liệu hệ thống có thể Star; Trial yêu cầu đăng nhập cho Star/Stared.
- Kiểm tra phản hồi muộn, lỗi gửi đồng bộ/bất đồng bộ, hủy tác vụ khi đổi tài khoản/rời màn hình; đóng dialog khi điều hướng. Các phản hồi sửa/chia sẻ giữ trạng thái Star tương ứng với người yêu cầu.
- Cập nhật schema giao thức và hướng dẫn sử dụng/cài đặt. Không sửa V1/V2, không thêm dependency, không commit và không đổi cấu hình/khóa local.

## Thực thi và rà soát

| Task | Executor | Model | Conversation | Rà soát |
| --- | --- | --- | --- | --- |
| DATASET-STAR-01 | Antigravity theo yêu cầu người dùng, Codex rà soát và hoàn thiện kiểm thử | gemini-3.8-flash-high | f532614f-7818-41b0-b1cf-564f57c81281 | Hai lượt refactor; Codex hoàn thiện test JavaFX, kiểm tra hồi quy và tài liệu |

Baseline Git: `746e9dd493c31bd99bbcaaf1197806c1f73f95a2`, worktree sạch trước tác vụ. Dùng một cuộc hội thoại tuần tự. CLI hai lần hết giới hạn in kết quả; tiếp tục cùng cuộc hội thoại/model, không đổi model. Lượt cuối được dừng sau khi executor chờ tác vụ test đã kết thúc; Codex trực tiếp hoàn tất nghiệm thu.

Các phát hiện đã sửa: tham số PostgreSQL null chưa định kiểu, tranh chấp Star/thu hồi chia sẻ, thay đổi ngoài nhu cầu ở equals/hashCode, bỏ qua lỗi ánh xạ SQL, đăng ký listener trùng, nút Stared không mở lại sau đăng nhập, lỗi gửi đồng bộ giữ nút khóa, vòng đời/dialog JavaFX trong test, kiểm tra thứ tự và phản hồi sửa/chia sẻ.

## Kiểm chứng

- `.\mvn.cmd '-DskipTests' install`: **PASS** trên bản cuối, cả bốn module.
- `git diff --check`: **PASS**.
- Nhóm kiểm thử cuối: **133 ca, 0 failure, 0 error, 0 skipped**. Protocol 17, server/PostgreSQL 48, client 68; gồm 8 ca Star server, 9 ca Star UI, 19 ca remote adapter và các ca phân trang, quyền Trial, nạp chia sẻ, visual capture.

```powershell
.\mvn.cmd -pl client -am '-Dtest=ServerDatasetStarFeatureTest,ServerDatasetTcpIntegrationTest,PostgresIntegrationTest,DatasetStarClientFeatureTest,DatasetsVisualCaptureTest,OwnerTrialAcceptanceTest,ClientDatasetRemoteAdapterTest,DatasetPaginationLogicTest,DatasetPaginationHelperTest,DatasetSharedLoadRegressionTest,OwnerSchemaContractTest,OperationsAndEnvelopesTest' '-Dsurefire.failIfNoSpecifiedTests=false' test
```

Toàn bộ `.\mvn.cmd test` đã chạy 879 ca, gặp 9 error ở các assertion UI. Hai ca liên quan tính năng được cập nhật đúng hợp đồng mới (Trial có thêm Star và badge của nhóm danh sách ẩn) và đã PASS trong lượt 133 ca trên. Không thay kỳ vọng màu/font ngoài phạm vi để làm xanh bộ test.

Các lỗi ngoài phạm vi còn lại:

- AccountUi01Test: màu nút sửa và lookup phần tử tên dài (2 ca).
- CpuVisualCaptureTest: đo chiều cao toggle FCFS bằng 0 (1 ca).
- WorkspaceTabsStyleVisualTest: kỳ vọng font 13px trong khi mã hiện tại dùng 14px (2 ca).
- Shell03RegressionTest: font thương hiệu (1 ca) và đo chiều rộng sidebar sau animation, 59px so với kỳ vọng 56px (1 ca).

Đã chạy bốn lớp test này trên bản trích xuất HEAD gốc độc lập trong `target/dataset-star-review/baseline`: tái hiện 6 ca màu/font/lookup/kích thước nêu trên. Ca timing sidebar không tái hiện ở lượt chạy riêng đó. Vì vậy bộ test đầy đủ chưa được coi là xanh; các ca tính năng và hồi quy liên quan đã đạt.

Ảnh render cuối ở `client/target/datasets-star-01/screenshots/`: sáng/tối, 1366×900 và 1000×680 với Top Star, cùng hai ảnh Stared 1366×900. Đã xem trực tiếp ảnh, kiểm tra nút đã chọn/chưa chọn, card của chủ sở hữu/người khác/hệ thống. Bộ ảnh độc lập và kiểm tra tọa độ Star dưới/căn phải nhóm thao tác ở `target/dataset-star-review/`.

Log build/test và bản so sánh baseline nằm trong `target/dataset-star-review/` (artifact sinh ra, không commit).

## Khi đưa vào sử dụng

Cập nhật client/server cùng phiên bản, áp dụng migration V3 theo `docs/CAI_DAT_VA_CHAY.md`, rồi khởi động lại server và client. Tác vụ chỉ chạy migration trong schema kiểm thử riêng, không chạy migration trên dữ liệu đang dùng và không dừng các tiến trình ứng dụng của người dùng.

## Cập nhật setup theo yêu cầu người dùng — 10/11/2026, 13:20

Người dùng đã yêu cầu áp dụng các lệnh setup lên database đang dùng để chạy ứng dụng. Đã xác nhận PostgreSQL hoạt động và cấu hình server/migrator cùng trỏ tới `algovisual` tại `127.0.0.1:5432`.

- Trước setup: V1/V2 đã áp dụng, V3 đang PENDING.
- Đã chạy `scripts/migrate.ps1 migrate`: áp dụng đúng một script mới. Kiểm tra status: V1, V2, V3 đều YES trên schema public.
- Build lại bằng `.\mvn.cmd '-DskipTests' install`: PASS.
- Khởi động server tại `127.0.0.1:5050`; kết nối PostgreSQL thành công. Kiểm tra qua giao thức mã hóa với cấu hình client thật: DATASET_LIST DEFAULT và TOP_STAR đều OK, trả tổng 7 bộ dữ liệu công khai.
- Đã mở client bằng `.\mvn.cmd -pl client javafx:run`; cửa sổ “Đăng nhập — Thuật toán Studio” hoạt động. Server và client được để chạy cho người dùng đăng nhập.

Log setup: `target/dataset-star-review/setup-build.log`, `setup-server.log`, `setup-server-errors.log`, `setup-client.log`. Không đổi mật khẩu, khóa hoặc cấu hình local; migration chỉ bổ sung bảng/index/quyền Star, không xóa dữ liệu hiện có. Ghi chú chưa áp dụng database ở phần nghiệm thu phía trên là trạng thái của lần triển khai mã nguồn trước bước setup này.
