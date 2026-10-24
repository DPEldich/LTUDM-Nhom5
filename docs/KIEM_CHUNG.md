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
