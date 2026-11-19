# Kết quả kiểm tra ngày 19/11/2026

**Việc tổ chức và dọn cây thư mục đã hoàn tất. Mã nguồn biên dịch, đóng gói được; toàn bộ bộ kiểm thử hiện chưa đạt.** Việc dọn thư mục không sửa logic ứng dụng, test hoặc nội dung bản báo cáo Word.

## Tệp và đường dẫn

- Đối chiếu SHA-256: 8.409 tệp giữ nguyên nội dung sau khi di chuyển, gồm mã nguồn, tài nguyên, báo cáo, cấu hình, khóa và kết quả build/test cũ. Bốn tệp được chủ động cập nhật là README gốc, `.gitignore`, README dữ liệu mẫu và dòng chú thích đường dẫn trong SQL seed.
- Riêng 588 tệp mã nguồn/tài nguyên/test đang dùng, cấu hình và khóa local được kiểm tra lại sau các thao tác sắp xếp; không đổi nội dung. Các chỉnh sửa giao diện có sẵn từ trước được giữ nguyên.
- Báo cáo `report/LTUDM-Nhom5-DeTai10.docx` trùng mã băm với bản trước khi dọn.
- Thư viện demo còn 74 file: 44 CPU, 30 đồ thị. Cả 74 file đọc được bằng UTF-8 không BOM; 21 JSON và 21 XML phân tích cú pháp thành công. Đây là kiểm tra định dạng, không thay thế kiểm chứng kết quả thuật toán cho từng mẫu.
- Ba file `grp.*` trùng hoàn toàn với `graph-01.*` được giữ ở `archive/backups/sample-aliases/`.
- Các liên kết tài liệu local và bốn module khai báo trong `pom.xml` đã được kiểm tra. Cấu hình local, khóa, kết quả build và tệp khóa tạm của Word được `.gitignore` loại khỏi Git.

## Build và test

Môi trường kiểm tra: Windows, Java 17.0.12, Maven Wrapper 3.9.11, PostgreSQL local.

| Lệnh | Kết quả |
| --- | --- |
| `.\mvnw.cmd -B install` | Dừng ở server do 2 ca lỗi; client chưa chạy trong lượt này |
| `.\mvnw.cmd -B -pl server -am '-Dtest=OwnerAdmissionLifecycleTest,OwnerClientEpochTest' '-Dsurefire.failIfNoSpecifiedTests=false' test` | Chạy lại 4 ca thuộc 2 lớp; 2 ca lỗi tái hiện |
| `.\mvnw.cmd -B '-DskipTests' install` | Cả 4 module biên dịch, đóng gói và install thành công; lệnh này bỏ qua chạy test |
| `.\mvnw.cmd -B -pl client test` | Chạy đủ 544 ca client; có 33 ca không đạt |

Kết quả tổng hợp lấy từ các XML Surefire, mỗi module/ca chỉ tính một lần:

| Module | Số ca | Đạt | Assertion failure | Error | Bỏ qua |
| --- | ---: | ---: | ---: | ---: | ---: |
| `protocol` | 157 | 157 | 0 | 0 | 0 |
| `algorithm-core` | 19 | 19 | 0 | 0 | 0 |
| `server` | 260 | 258 | 1 | 1 | 0 |
| `client` | 544 | 511 | 5 | 28 | 0 |
| **Tổng** | **980** | **945** | **6** | **29** | **0** |

Một số test bọc assertion của JavaFX trong luồng khác nên Surefire ghi nhận dưới dạng `Error`; cột này giữ nguyên phân loại của công cụ.

## Các nhóm lỗi cần xử lý trước khi chốt kiểm thử

| Lớp kiểm thử | Số ca không đạt | Hiện tượng quan sát được |
| --- | ---: | --- |
| `OwnerAdmissionLifecycleTest` | 1 | Hủy yêu cầu đang xếp hàng chưa giải phóng dung lượng hàng đợi theo assertion |
| `OwnerClientEpochTest` | 1 | Timeout khi kiểm tra hủy yêu cầu và phiên kết nối |
| `AccountPasswordModalTest` | 1 | Nền modal không khớp nền gradient mà test mong đợi |
| `OwnerTrialAcceptanceTest` | 1 | Test mong đợi 5 hành động bị khóa; giao diện trả về 4 |
| `SimulationModalAppearanceTest` | 2 | Nền mô phỏng/so sánh không khớp gradient tham chiếu |
| `WorkspaceTabsStyleVisualTest` | 2 | Cỡ chữ tiêu đề tab là 14px, test mong đợi 13px |
| `ClientDatasetRemoteAdapterTest` | 12 | Thao tác bị hủy hoặc yêu cầu đăng nhập; một số ca tiếp theo thiếu `datasetId` |
| `ClientRemoteAdapterIntegrationTest` | 13 | Phiên/đăng nhập, hủy yêu cầu, validation và callback chưa đạt assertion |
| `Shell03RegressionTest` | 1 | Font tiêu đề là Google Sans; test mong đợi Cormorant |
| `VisualRenderCaptureTest` | 1 | Assertion mong đợi giá trị khác null |

Các hiện tượng trên là kết quả quan sát, chưa phải kết luận nguyên nhân gốc. Không nới assertion hoặc thay đổi nghiệp vụ trong đợt sắp xếp này.

## Nơi lưu bằng chứng

Thư mục local: `D:\AlgoVisual-cleanup-backup-20261119-206c550d\`.

- `inventory-before.csv`, `integrity-after.csv`: đường dẫn và SHA-256 trước/sau.
- `originals/`: bản README, `.gitignore` và Word trước khi chỉnh đường dẫn.
- `build-before/`: toàn bộ 7.524 tệp build/test/tạm cũ, khoảng 288,56 MiB.
- `verification-output/`: các thư mục build/test mới và ảnh kiểm chứng sau lượt chạy; XML Surefire nằm tại `<module>/target/surefire-reports/` bên trong thư mục này.
- `verification-results.json`: kết quả từng suite và tên/message của từng ca lỗi.
- `verification-build.log`, `verification-server-retry.log`, `verification-package.log`, `verification-client.log`: log các lệnh kiểm tra tương ứng.

Chưa rà soát nội dung học thuật/định dạng Word hoặc thực hiện buổi demo thủ công. Các lỗi kiểm thử nêu trên cần được xử lý trước khi xác nhận toàn bộ đồ án đạt kiểm thử.
