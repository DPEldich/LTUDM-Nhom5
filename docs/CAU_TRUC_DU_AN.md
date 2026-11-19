# Cấu trúc dự án và bàn giao đồ án

## Cây thư mục chính thức

```text
AlgoVisual/
├── protocol/                         Mô hình dùng chung, thông điệp và TCP mã hóa
│   ├── src/main/java/                Mã nguồn của module
│   ├── src/test/java/                Kiểm thử
│   └── pom.xml
├── algorithm-core/                   Thuật toán đồ thị, lập lịch CPU, validation, trace
│   ├── src/main/java/
│   ├── src/test/java/
│   └── pom.xml
├── server/                           Server TCP, xác thực, xử lý yêu cầu, PostgreSQL
│   ├── src/main/java/
│   ├── src/main/resources/db/migration/  Các migration V1–V4
│   ├── src/test/                     Kiểm thử và fixture
│   └── pom.xml
├── client/                           Giao diện JavaFX và kết nối server
│   ├── src/main/java/                Controller, component, service, util
│   ├── src/main/resources/           FXML, CSS, ảnh và font ứng dụng
│   ├── src/test/                     Kiểm thử và fixture
│   └── pom.xml
├── config/                           Mẫu *.example và cấu hình local được Git bỏ qua
├── scripts/                          Khởi tạo DB, tạo khóa, migration, server, PING, test
├── data/
│   └── samples/
│       ├── cpu/                      44 file: 11 bộ tên × JSON, XML, TXT, CSV
│       ├── graph/                    30 file: 10 bộ × JSON, XML, TXT
│       ├── seed_sample_datasets.sql  Nạp 20 dataset hệ thống, chạy thủ công
│       └── README.md                 Mô tả kịch bản và cách nạp dữ liệu mẫu
├── docs/
│   ├── report/
│   │   └── LTUDM-Nhom5-DeTai10.docx   Bản báo cáo hiện có
│   ├── assets/design/                Ảnh và icon thiết kế gốc
│   ├── CAI_DAT_VA_CHAY.md             Cài đặt, chạy và kiểm thử
│   ├── KET_QUA_KIEM_TRA.md            Kết quả kiểm tra và các lỗi cần xử lý
│   └── CAU_TRUC_DU_AN.md              Tài liệu này
├── archive/
│   ├── legacy/                       Mã cũ, ngoài Maven reactor
│   ├── backups/                      Bản sao phục hồi dataset
│   └── README.md
├── keys/                             Khóa local; được Git bỏ qua
├── .github/workflows/ci.yml           Quy trình CI
├── .mvn/wrapper/                     Cấu hình Maven Wrapper
├── mvnw, mvnw.cmd                    Maven Wrapper cho POSIX và Windows
├── mvn.cmd                           Lệnh gọi Maven tương thích Windows
├── pom.xml                           Khai báo bốn module và cấu hình build chung
├── .gitignore                        Quy tắc bỏ qua dữ liệu local và kết quả sinh tự động
└── README.md                         Giới thiệu và liên kết tài liệu
```

Các thư mục `target/` được Maven tạo lại khi build. Ảnh kiểm chứng do một số test sinh trong `docs/**/screenshots/` cũng là kết quả tự động và được Git bỏ qua. Chỉ đưa ảnh đã chọn vào tài liệu báo cáo khi cần.

## Quan hệ giữa các module

- `protocol`: mô hình và giao thức dùng chung.
- `algorithm-core` phụ thuộc `protocol`: xử lý thuật toán, không cần JavaFX hoặc database.
- `server` phụ thuộc `protocol` và `algorithm-core`: chạy nghiệp vụ và lưu dữ liệu.
- `client` dùng `protocol` khi chạy; `algorithm-core` và `server` chỉ được thêm vào phạm vi test để dựng fixture.

Giữ nguyên package Java và cấu trúc `src/main`, `src/test` theo Maven. Tài nguyên được ứng dụng tải trực tiếp nằm trong `client/src/main/resources/`; ảnh thiết kế gốc trong `docs/assets/design/` là tư liệu tham khảo riêng.

## Đối chiếu sau khi sắp xếp ngày 19/11/2026

| Vị trí trước | Vị trí hiện tại |
| --- | --- |
| `Báo Cáo CK/` | `docs/report/` |
| `support/sample-data/cpu*` | `data/samples/cpu/` |
| `support/sample-data/graph*` | `data/samples/graph/` |
| `support/sample-data/grp.*` | `archive/backups/sample-aliases/` |
| `support/sample-data/README.md`, `seed_sample_datasets.sql` | `data/samples/` |
| `support/assets/design/` | `docs/assets/design/` |
| `support/legacy/` | `archive/legacy/` |
| `support/backups/` | `archive/backups/` |

Ba file `grp.*` sau khi đối chiếu SHA-256 trùng hoàn toàn với `graph-01.*` được giữ tại `archive/backups/sample-aliases/`. Thư viện demo hiện có 74 file dữ liệu: 44 CPU và 30 đồ thị. Bộ `cpu.*` là ví dụ 6 tiến trình riêng, được giữ cùng 10 bộ CPU đánh số.

Kết quả build/test cũ và tệp tạm được lưu bên ngoài dự án tại `D:\AlgoVisual-cleanup-backup-20261119-206c550d\build-before\`. Bản sao README, `.gitignore`, báo cáo và danh sách SHA-256 trước khi dọn nằm trong cùng thư mục sao lưu. Đường dẫn này chỉ áp dụng cho máy thực hiện đợt dọn.

Kết quả build/test mới trong đợt kiểm tra được giữ tại `verification-output/` trong cùng bản sao lưu; các thư mục `target/` và ảnh test được chuyển ra ngoài sau khi kiểm tra để cây bàn giao sạch. Maven sẽ tạo lại chúng khi chạy. Xem [kết quả kiểm tra](KET_QUA_KIEM_TRA.md) trước khi chốt bản nộp.

## Chuẩn bị bản nộp và buổi báo cáo

1. Dùng bản Word trong `docs/report/`; việc sắp xếp thư mục không xác nhận nội dung báo cáo đã hoàn chỉnh.
2. Làm theo [hướng dẫn cài đặt và chạy](CAI_DAT_VA_CHAY.md). Chuẩn bị PostgreSQL, khóa và pin trước buổi demo.
3. Dùng `data/samples/graph/graph-01.JSON` và `data/samples/cpu/cpu-01.JSON` để trình bày hai nhóm thuật toán; README dữ liệu mẫu mô tả các kịch bản khác.
4. Bản nộp mã nguồn gồm bốn module, `pom.xml`, Maven Wrapper, `scripts/`, cấu hình `*.example`, tài liệu và dữ liệu mẫu. `archive/` chỉ cần khi muốn bàn giao cả lịch sử.
5. Khi đóng gói để chia sẻ, loại `.git/`, mọi `target/`, cấu hình local `config/*.properties`, `keys/`, log, ảnh test tự động và bản sao lưu ngoài dự án. Giữ các mẫu `*.example` và giấy phép font đi kèm tài nguyên.
