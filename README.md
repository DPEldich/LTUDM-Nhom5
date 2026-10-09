# AlgoVisual — chạy và bàn giao local

Cập nhật 2026-10-09, BE-11. Backend TCP/PostgreSQL đã được nghiệm thu local qua BE-10: 399 test, không failure/error/skip. Yêu cầu chạy client và server trên hai máy qua LAN/Internet **chưa được nghiệm thu**. Không có triển khai VPS trong đợt này.

Đồ án Lập trình ứng dụng mạng: Tìm đường đi ngắn nhất và lập lịch CPU.
Thành viên: Phan Thanh Nhàn — 3124410244; Nguyễn Anh Sỹ — 3124410306; Nguyễn Viết Khải — 3124410139.

## Bắt đầu

Dùng PowerShell tại thư mục gốc project (ví dụ `D:\AlgoVisual`). Cần JDK17, PostgreSQL18 đang chạy, công cụ psql; Maven3.9+ hoặc wrapper có sẵn. JavaFX và JDBC được Maven tải về, không cần cài riêng. Máy cần mạng để tải dependency lần đầu.

```powershell
java -version
.\mvn.cmd -version
```

Làm theo [hướng dẫn setup và chạy local](docs/backend/LOCAL_RUNBOOK.md). Thứ tự: bootstrap database mới → cấu hình local → migration → khóa/pin → server → client. Nếu máy đã setup xong thì dùng phần “Chạy hằng ngày”, không bootstrap lại.

```powershell
.\mvn.cmd '-DskipTests' install
```

Lệnh này build/install các module vào Maven cache, chưa chạy test. Sau khi cấu hình DB:

```powershell
.\mvn.cmd test
```

Mốc kiểm thử độc lập gần nhất: BE-10, 2026-10-09 00:36:23+07:00, protocol111/core19/server206/client63 =399; xem [nghiệm thu BE-10](docs/backend/BE_10_OWNER_CLOSEOUT.md). Đây là số test của phiên bản nghiệm thu, không phải số cố định cho mọi thay đổi tương lai.

## Kiến trúc hiện hành

| Module | Trách nhiệm |
| --- | --- |
| protocol | DTO, parsing/normalization, framing, RSA/AES và transport TCP; không engine/JavaFX/DB |
| algorithm-core | Validation nghiệp vụ, Dijkstra/A*, 6 CPU algorithms, compare và trace; chạy trong server |
| server | Server headless, principal mỗi socket, dispatch, bounded workers, PostgreSQL |
| client | JavaFX nhập liệu, gọi remote API, bố trí đồ thị/Gantt và phát lại trace do server trả |

Root `src/` là mã cũ không thuộc reactor; nguồn hoạt động nằm trong bốn module. Client production không phụ thuộc algorithm-core; dependency core/server trong client chỉ dùng cho test. Không tính toán local làm fallback khi mất server.

## Tài liệu hiện hành

- [Runbook local và xử lý lỗi](docs/backend/LOCAL_RUNBOOK.md).
- [Kiến trúc, bảo mật, schema và cách kiểm chứng](docs/backend/BACKEND_HANDOFF.md).
- [Mapping yêu cầu thầy và bằng chứng nghiệm thu](docs/backend/ACCEPTANCE_MATRIX.md).
- [Protocol v1](docs/backend/PROTOCOL_V1.md) và [operation schemas](docs/backend/OPERATION_SCHEMAS.md): supplement schemas có ưu tiên khi nội dung khác nhau.
- [PostgreSQL](docs/backend/DATABASE_GUIDE.md), [auth](docs/backend/AUTH_GUIDE.md), [algorithm RPC](docs/backend/ALGORITHM_RPC_GUIDE.md), [GUI remote](docs/backend/GUI_REMOTE_GUIDE.md), [datasets](docs/backend/DATASET_REMOTE_GUIDE.md).
- [Roadmap và trạng thái](docs/TODO_Backend.md), [checkpoint](docs/backend/EXECUTION_CHECKPOINT.md).

`docs/technical-handoff/` lưu snapshot giai đoạn GUI trước backend. Các mô tả demo local/zero tests/root javafx:run ở đó không phải trạng thái runtime hiện hành.

## Cấu hình và bí mật

Chỉ các file `config/*.properties.example` được chia sẻ. Các file local `.properties`, `keys/` và log đã nằm trong `.gitignore`; không gửi mật khẩu qua chat, không đưa password vào command arguments, không commit keystore/password. Public-key pin được lấy từ bootstrap tin cậy, không tự chấp nhận pin lấy từ mạng khi kết nối lỗi.
