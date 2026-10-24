# Bàn giao đồ án AlgoVisual

Ngày cập nhật: 24/10/2026. Phạm vi: dọn repository và chuẩn bị tài liệu trước DevOps.

## Chức năng

- Graph: nhập liệu, Dijkstra/A*, đường đi và chi phí, kéo đỉnh, nhiều workspace, xuất PNG, mô phỏng từng bước.
- CPU: FCFS, SJF, Priority, Round Robin, SRTF, MLFQ; Gantt, chỉ số kết quả, so sánh và mô phỏng.
- Bộ dữ liệu: lưu/nạp, tìm kiếm, lọc, phân trang, công khai/riêng tư và quyền sở hữu.
- Tài khoản: đăng ký, đăng nhập, hồ sơ, đổi mật khẩu, đăng xuất.
- Use Trial: trải nghiệm chức năng cơ bản chưa đăng nhập; các thao tác nâng cao và dữ liệu riêng tư bị giới hạn.
- JavaFX: chủ đề sáng/tối, yêu cầu mạng trên luồng nền và bỏ qua phản hồi cũ khi đổi workspace/phiên.

## Kiến trúc

| Module | Trách nhiệm |
| --- | --- |
| protocol | DTO, parser, codec, schema, framing, handshake, TCP transport |
| algorithm-core | Validation nghiệp vụ, engine Graph/CPU, so sánh, tạo trace |
| server | TCP listener/dispatcher, session, bounded workers, auth, PostgreSQL |
| client | JavaFX/FXML/CSS, nhập liệu, remote adapter, render và replay |

Luồng chính: client → TCP mã hóa → server → engine hoặc repository → PostgreSQL → phản hồi về client. Client production không phụ thuộc engine/server; các dependency này trong client chỉ dùng cho test. Trial vẫn cần server.

## Cây thư mục

```text
AlgoVisual/
├── protocol/src/{main,test}/
├── algorithm-core/src/{main,test}/
├── server/src/{main,test}/
├── client/src/{main,test}/
├── config/                  # Template và cấu hình local bị Git ignore
├── scripts/                 # Bootstrap DB, migration, chạy server, test
├── docs/                    # Tài liệu bàn giao
│   └── backend/             # Giao thức và schema operation
├── assets/design/           # Ảnh/icon thiết kế rời
├── legacy/src/              # Nguồn cũ, không thuộc reactor
├── .mvn/wrapper/
├── pom.xml                  # Reactor 4 module
├── mvn.cmd, mvnw, mvnw.cmd
└── README.md
```

Tài nguyên chạy thật nằm trong `client/src/main/resources`; migration trong `server/src/main/resources/db/migration`. `legacy/src` giữ nguyên nội dung mã cũ trước khi tách module, chỉ để tham khảo, không thêm vào source root trong IDE. Package, Java, FXML, CSS và POM của bốn module được giữ nguyên trong đợt dọn dẹp.

`target/` và `*/target/` là kết quả build được Maven sinh lại. Prompt, TODO, checkpoint, biên bản từng phiên và ảnh QA được loại khỏi bộ nộp; test có thể sinh lại ảnh khi chạy. Các runner kiểm thử được giữ vì là mã kiểm thử.

Các file build trước đây được Git theo dõi đã được bỏ khỏi index, nhưng vẫn giữ trên máy. Log cũ ở `docs/backend` được chuyển vào `target/handoff-history/` để tham khảo local. Lịch sử tài liệu đã xóa vẫn có thể tra cứu từ commit trước trong Git.

## Vị trí tra cứu mã nguồn

| Nội dung | Vị trí |
| --- | --- |
| Entrypoint client | `client/src/main/java/com/algorithmstudio/App.java` |
| Entrypoint server | `server/src/main/java/com/algorithmstudio/server/ServerApp.java` |
| Giao diện và tương tác | `client/src/main/java/com/algorithmstudio/controller/` |
| FXML, CSS, ảnh, font | `client/src/main/resources/com/algorithmstudio/` |
| Thuật toán Graph/CPU | `algorithm-core/src/main/java/com/algorithmstudio/service/` |
| Hợp đồng mạng | `protocol/src/main/java/` |
| Lược đồ database | `server/src/main/resources/db/migration/` |
| Kiểm thử | `src/test/java/` bên trong mỗi module |

## Dữ liệu và bảo mật

PostgreSQL lưu users, datasets, dataset_load_events và idempotency_records; migrator quản lý lịch sử migration. Role migrator chạy DDL; role app dùng khi chạy server. Dataset dùng version để phát hiện xung đột, idempotency cho thao tác ghi và phân quyền theo người dùng; dataset hệ thống chỉ đọc.

TCP dùng RSA-3072 để trao khóa, AES-256-GCM cho payload và SHA-256 public-key pin phía client. Mật khẩu tài khoản dùng PBKDF2-HMAC-SHA256 với salt riêng. Principal thuộc kết nối; reconnect cần đăng nhập lại.

Máy người chấm tạo database và khóa riêng theo hướng dẫn. Không gửi `keys/`, `config/*.properties`, mật khẩu hoặc dữ liệu DB thật. Không bảo đảm có sẵn tài khoản demo; seed là tùy chọn.

## Hợp đồng và giới hạn

Graph tối thiểu 10 đỉnh, không có đỉnh cô lập, trọng số không âm; không có đường đi trả NO_PATH. CPU tối thiểu 4 tiến trình, arrival ≥ 0, burst > 0; RR cần quantum > 0, Priority cần mức ưu tiên. Xem chi tiết field/giới hạn trong [schema operation](backend/OPERATION_SCHEMAS.md); schema có ưu tiên khi khác mô tả tổng quát.

Môi trường hiện hành là Windows/JDK 17/PostgreSQL local. Chưa xác nhận chạy hai máy, VPS, CI/CD hoặc tải production. Test tự động không thay thế việc mở GUI và chạy demo. Cấu hình endpoint, firewall, triển khai và nghiệm thu nhiều máy thuộc giai đoạn tiếp theo.
