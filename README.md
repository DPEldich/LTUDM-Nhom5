# AlgoVisual

Đồ án Lập trình ứng dụng mạng: Trực quan hóa tìm đường đi ngắn nhất và lập lịch CPU.

**Thành viên:** 
  > Phan Thanh Nhàn — 3124410244
  > Nguyễn Anh Sỹ — 3124410306
  > Nguyễn Viết Khải — 3124410139

Ứng dụng gồm client JavaFX, server TCP mã hóa và PostgreSQL. Server kiểm tra dữ liệu, tính thuật toán và lưu trữ; client nhập liệu, hiển thị đồ thị/Gantt và phát lại mô phỏng. Có chế độ trải nghiệm với quyền giới hạn.
  > Repo tự build mã nguồn thuật toán mà không dùng API có sẵn. Vì khi mã nguồn được tự build thì có thể tùy ý phát triển tính năng Animation thuật toán, điều mà dùng API bên ngoài khó có thể làm được.

## Tài liệu bàn giao

| Tài liệu | Nội dung |
| --- | --- |
| [Bàn giao đồ án](docs/BAN_GIAO.md) | Chức năng, kiến trúc, cây thư mục và giới hạn |
| [Cài đặt và chạy](docs/CAI_DAT_VA_CHAY.md) | Database, cấu hình, migration, khóa, server/client |
| [Sử dụng và demo](docs/HUONG_DAN_SU_DUNG.md) | Thao tác và kịch bản đánh giá |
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
