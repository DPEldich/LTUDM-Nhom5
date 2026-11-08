# AlgoVisual

Đồ án Lập trình ứng dụng mạng: Trực quan hóa tìm đường đi ngắn nhất và lập lịch CPU.

**Thành viên:** 
  > Phan Thanh Nhàn — 3124410244
  > Nguyễn Anh Sỹ — 3124410306
  > Nguyễn Viết Khải — 3124410139

Ứng dụng gồm client JavaFX, server TCP mã hóa và PostgreSQL. Server kiểm tra dữ liệu, tính thuật toán và lưu trữ; client nhập liệu, hiển thị đồ thị/Gantt và phát lại mô phỏng. Có chế độ trải nghiệm với quyền giới hạn.
  > Repo tự build mã nguồn thuật toán mà không dùng API có sẵn. Vì khi mã nguồn được tự build thì có thể tùy ý phát triển tính năng Animation thuật toán, điều mà dùng API bên ngoài khó có thể làm được.

## Cây thư mục

Bốn thư mục đầu tiên trong sơ đồ là các module Maven đang dùng. Trong mỗi module, `src/main/` chứa mã và tài nguyên ứng dụng, còn `src/test/` chứa kiểm thử.

```text
AlgoVisual/
├── client/                  Giao diện JavaFX, nhập liệu, hiển thị và phát lại mô phỏng
├── server/                  Server TCP, xác thực, xử lý yêu cầu và lưu dữ liệu PostgreSQL
├── algorithm-core/          Kiểm tra đầu vào, tìm đường đi, lập lịch CPU và ghi trace
├── protocol/                Mô hình dùng chung, hợp đồng thông điệp và truyền TCP mã hóa
├── config/                  Mẫu và cấu hình local cho client, server và migration
├── scripts/                 Khởi tạo DB, tạo khóa, chạy migration, server, PING và test
├── docs/                    Hướng dẫn cài đặt, sử dụng, tiếp nhận mã nguồn và kiểm chứng
│   ├── backend/             Đặc tả giao thức và schema request/response
│   └── history/             Ghi chép xử lý lỗi và kiểm chứng theo từng đợt
├── support/                 Tư liệu dùng cho demo, thiết kế và tra cứu
│   ├── sample-data/         File Graph và CPU để nạp thử trong ứng dụng
│   ├── assets/design/       Ảnh và icon thiết kế gốc
│   ├── legacy/              Mã trước khi tách module, nằm ngoài Maven reactor
│   └── backups/             Bản sao phục hồi dataset
├── pom.xml                  Khai báo bốn module và cấu hình build chung
├── .mvn/wrapper/            Phiên bản Maven Wrapper
├── mvn.cmd, mvnw, mvnw.cmd   Lệnh build và chạy Maven
├── .gitignore               Quy tắc bỏ qua cấu hình local, khóa và kết quả build
└── README.md                Bản đồ repo và lệnh bắt đầu
```

Để lần theo lúc ứng dụng khởi động, mở lớp đầu vào của client hoặc server. [App.java](client/src/main/java/com/algorithmstudio/App.java) · [ServerApp.java](server/src/main/java/com/algorithmstudio/server/ServerApp.java) · [Bảng tra cứu mã nguồn](docs/BAN_GIAO.md#vị-trí-tra-cứu-mã-nguồn)

## Tài liệu bàn giao

| Tài liệu | Nội dung |
| --- | --- |
| [Bàn giao đồ án](docs/BAN_GIAO.md) | Chức năng, kiến trúc, vị trí mã nguồn và giới hạn |
| [Tiếp nhận mã nguồn](docs/Trainer.md) | Lộ trình đọc các module và lần theo một yêu cầu từ client đến server |
| [Cài đặt và chạy](docs/CAI_DAT_VA_CHAY.md) | Database, cấu hình, migration, khóa, server/client |
| [Sử dụng và demo](docs/HUONG_DAN_SU_DUNG.md) | Thao tác và kịch bản đánh giá |
| [Dữ liệu mẫu](support/sample-data/README.md) | File Graph và CPU cùng tham số để chạy demo |
| [Kiểm chứng](docs/KIEM_CHUNG.md) | Cách kiểm thử và kết quả xác minh |
| [Giao thức v1](docs/backend/PROTOCOL_V1.md) | Framing, mã hóa, vòng đời kết nối |
| [Schema operation](docs/backend/OPERATION_SCHEMAS.md) | Hợp đồng request/response và quyền truy cập |

## Bắt đầu

Cần JDK 17, PostgreSQL (môi trường đã dùng: 18), psql và mạng để tải Maven/dependency lần đầu. Chạy PowerShell tại gốc repo:

```powershell
.\mvn.cmd '-DskipTests' install
```

Máy mới cần hoàn tất [database, migration và khóa](docs/CAI_DAT_VA_CHAY.md) trước khi mở ứng dụng. Sau đó dùng hai terminal tại gốc repo:

```powershell
# Terminal A
set-Location D:\AlgoVisual
$serverCp = 'server/target/classes;protocol/target/classes;algorithm-core/target/classes;server/target/dependency/*'
java '-Dfile.encoding=UTF-8' -cp $serverCp com.algorithmstudio.server.ServerApp --config config/server.properties
```

```powershell
# Terminal B
set-Location D:\AlgoVisual
.\mvn.cmd -pl client javafx:run
```

Kiểm thử: `.\mvn.cmd test`. Bộ test đầy đủ cần PostgreSQL, cấu hình local và desktop cho JavaFX.

## Phạm vi

Bản bàn giao phục vụ đánh giá chức năng và mã nguồn trong môi trường local. Chạy hai máy qua LAN/Internet và triển khai DevOps cần nghiệm thu riêng. Chỉ chia sẻ cấu hình `*.example`; mật khẩu, khóa và cấu hình local không thuộc bộ nộp.
