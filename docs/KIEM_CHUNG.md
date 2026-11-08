# Kiểm chứng bản bàn giao

## Chạy lại

Tại gốc repo, dùng JDK 17:

```powershell
.\mvn.cmd '-DskipTests' install
.\mvn.cmd test
```

Lệnh đầu build/install cả bốn module và biên dịch test, nhưng không chạy test. Lệnh sau chạy suite tự động, gồm PostgreSQL thật và JavaFX; cần cấu hình app/migrator local và desktop. Không chạy hai reactor song song. Báo cáo nằm tại `*/target/surefire-reports/`.

Các test DB dùng schema ngẫu nhiên riêng và dọn schema đó sau test. Script `scripts/run_integration_tests.ps1` chỉ chạy nhóm persistence, không thay toàn bộ suite. Chạy thêm [kịch bản demo](HUONG_DAN_SU_DUNG.md) để đánh giá GUI.

## Phạm vi kiểm tra đợt dọn dẹp

- Đối chiếu Git để bảo đảm mã nguồn, tài nguyên, test và POM của bốn module không thay đổi.
- Đối chiếu nội dung từng file mã cũ sau khi chuyển từ `src/` sang `legacy/src/`.
- Build và chạy bộ kiểm thử; kết quả thực tế được ghi bên dưới.
- Kiểm tra liên kết Markdown trong bộ tài liệu bàn giao.

Không dùng số test của báo cáo lịch sử làm kết quả hiện tại. Đợt này không nghiệm thu triển khai hai máy hay DevOps.

## Kết quả ngày 24/10/2026

Môi trường: Windows 11, Oracle JDK 17.0.12, Maven Wrapper 3.9.11, PostgreSQL local.

Build `.\mvn.cmd '-DskipTests' install`: **SUCCESS**, đủ bốn module.

Full reactor `.\mvn.cmd test`, kết thúc 10:09:44 (UTC+7): **chưa đạt toàn bộ**.

| Module | Tổng | Đạt | Errors | Skipped |
| --- | ---: | ---: | ---: | ---: |
| protocol | 144 | 144 | 0 | 0 |
| algorithm-core | 19 | 19 | 0 | 0 |
| server | 218 | 218 | 0 | 0 |
| client | 398 | 394 | 4 | 0 |
| Tổng | 779 | 775 | 4 | 0 |

Surefire phân loại bốn ca sau là Errors (có assertion được bọc trong ExecutionException):

| Test | Kết quả quan sát |
| --- | --- |
| AccountUi01Test.test02_ColorPalette | Mong màu chữ #5A6399, thực tế #1A7F37 |
| AccountUi01Test.test04_VietnameseLongNameAndUsernameNoClipping | Tra cứu node nhận null |
| ClientInputValidationResponsivenessTest.testValidationQueueSaturationRejection | RejectedExecutionException: Validation queue saturated |
| CpuVisualCaptureTest.testVisualCaptureAndMeasurements | Toggle FCFS cao 0px, test yêu cầu 36–40px |

Không sửa mã hoặc thay kỳ vọng test trong đợt dọn dẹp. Cần rà soát riêng bốn ca này trước khi tuyên bố toàn bộ kiểm thử đạt. Chưa chạy đối chứng độc lập trên checkout nguyên bản; kết quả đối chiếu nội dung xác nhận các module hoạt động không đổi so với HEAD.

Đã đối chiếu 685 file nguồn/tài nguyên/test/POM, gồm mã cũ được chuyển vào legacy: nội dung không đổi (chuẩn hóa CRLF/LF khi so sánh). Các liên kết Markdown hợp lệ. `git diff --check` đạt. Root `target/` không còn file được Git theo dõi.

Log build/test của lần kiểm chứng này nằm trên máy thực hiện tại `target/handoff-verification/`; ảnh QA được gom vào `target/handoff-qa/`. Đây là kết quả sinh lại, không thuộc source được Git theo dõi. Người nhận repo chạy lại các lệnh trên để tạo báo cáo riêng.

## Bổ sung kiểm chứng DATASET-PERSIST-01 — 02/11/2026

Lượt Antigravity trước đã kiểm chứng lưu thành công và khởi động lại server nhưng chưa giải quyết được mất liên kết khi mất phiên. Sau khi người dùng yêu cầu tiếp tục trực tiếp, Codex/Lien sửa và kiểm tra lại cả đường phiên đăng nhập lẫn hai controller. Lịch sử trước/sau sửa được giữ tại [checkpoint](history/DATASET-PERSIST-01_CHECKPOINT.md).

### Hành vi được kiểm chứng

- Bản nháp Graph/CPU giữ nội dung, cấu hình và liên kết bộ dữ liệu khi mất kết nối hoặc phiên bị máy chủ từ chối. Đăng nhập lại trong workspace rồi bấm Thử lại sẽ dùng nguyên yêu cầu cũ, khóa idempotency và phiên bản.
- Tài khoản khác không được gửi mutation cũ hoặc tạo bản sao từ mutation đó. Bản nháp vẫn còn để quay lại tài khoản ban đầu.
- Phản hồi đến muộn, workspace bị thay thế/đóng hoặc thay đổi phiên không thể cập nhật nhầm trạng thái. Lỗi adapter đồng bộ, future rỗng và phản hồi rỗng đều kết thúc trạng thái đang lưu.
- Thử lại một yêu cầu chưa rõ đã commit hay chưa phải xác nhận yêu cầu đó trước khi lưu bản phân tích mới hơn. Thứ tự request có thể là `[A, A, C]`, với hai A dùng cùng key/version và chỉ commit một lần; B cũ không được ghi sau C.
- Thay đổi chưa phân tích trong lúc đang lưu không bị đánh dấu nhầm là đã lưu. Xung đột phiên bản giữ bản nháp và không tự ghi đè.
- Nút đăng nhập và menu tài khoản dùng hộp đăng nhập trong workspace. Test controller xác nhận nội dung còn nguyên và nút đổi từ Đăng nhập để lưu sang Thử lại sau khi xác thực đúng tài khoản.

### TCP mã hóa và PostgreSQL thật

`ClientDatasetRemoteAdapterTest` dùng schema riêng, handler sản phẩm và transport thật. Các ca mới ngắt socket trước commit, sau commit nhưng trước phản hồi, trả UNAUTHENTICATED khi principal phía server bị xóa và làm mất phản hồi tạo bản sao. Mỗi ca cập nhật kiểm tra cả Graph/CPU; đăng nhập tài khoản khác bị chặn, đăng nhập lại tài khoản cũ rồi thử lưu và DATASET_LOAD phải trả đúng nội dung/cấu hình. Phiên bản cuối vẫn là 2 trong ca mất phản hồi sau commit; bản sao chỉ có một bản ghi trong database.

`ServerDatasetDurablePersistenceTest` cập nhật cả hai loại dữ liệu, đóng client/server/pool rồi tạo pool/server/client mới. Nội dung JSON, cấu hình và phiên bản nạp lại khớp bản cập nhật.

Fixture test reconnect có giới hạn số lần đăng nhập riêng để thực hiện nhiều lần xác thực liên tiếp; giới hạn trong server sản phẩm không thay đổi. Fixture JavaFX giữ toolkit hoạt động giữa các ca và các test nhiều workspace không chờ hộp thoại xác nhận thủ công.

### Kết quả cuối

| Nhóm test | Số ca đạt |
| --- | ---: |
| WorkspaceDatasetCoordinatorTest | 15 |
| WorkspaceDatasetPersistenceTest | 5 |
| DatasetAnalysisPersistenceTest | 4 |
| ClientDatasetRemoteAdapterTest | 18 |
| OwnerSessionInvalidationTest | 2 |
| CpuMultiwindowTest | 17 |
| DatasetSharedLoadRegressionTest | 7 |
| GraphControllerLifecycleTest | 8 |
| GraphVisualCaptureTest | 3 |
| CpuConsoleInteractionTest — testXmlFileLoading | 1 |
| CpuXmlInputParserTest — protocol | 4 |
| ServerDatasetDurablePersistenceTest — server | 1 |
| **Tổng** | **85** |

Lượt kiểm chứng cuối đạt **85/85**, không failure, error hoặc skipped; toàn bộ reactor BUILD SUCCESS. Bao gồm ca đổi tài khoản giữa lúc kiểm tra khả năng lưu và gửi request: cả cập nhật lẫn tạo bản sao đều không được gửi bằng tài khoản khác. Đây là bộ kiểm chứng tập trung cho thay đổi, không phải toàn bộ suite dự án. Báo cáo XML/TXT nằm trong `protocol/target/surefire-reports`, `client/target/surefire-reports` và `server/target/surefire-reports`.

```powershell
.\mvn.cmd -pl client -am '-Dtest=DatasetAnalysisPersistenceTest,WorkspaceDatasetCoordinatorTest,WorkspaceDatasetPersistenceTest,ClientDatasetRemoteAdapterTest,OwnerSessionInvalidationTest,GraphVisualCaptureTest,GraphControllerLifecycleTest,DatasetSharedLoadRegressionTest,CpuMultiwindowTest,CpuXmlInputParserTest,ServerDatasetDurablePersistenceTest,CpuConsoleInteractionTest#testXmlFileLoading' '-Dsurefire.failIfNoSpecifiedTests=false' test
git diff --check
```

Bản nháp chưa lưu được giữ trong bộ nhớ của workspace đang mở. Chưa bổ sung lưu bản nháp ra đĩa khi đóng ứng dụng hoặc reset/discard workspace. Dữ liệu đã được máy chủ xác nhận lưu được giữ trong PostgreSQL và đã kiểm tra nạp lại sau khởi động lại.
