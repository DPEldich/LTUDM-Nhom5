# Tư liệu lưu trữ

Thư mục này nằm ngoài bốn module được khai báo trong `pom.xml` gốc và không tham gia build ứng dụng.

| Thư mục | Nội dung | Vị trí cũ |
| --- | --- | --- |
| `legacy/` | Mã nguồn, tài nguyên và các runner trước khi tách module; chỉ dùng tra cứu lịch sử | `support/legacy/` |
| `backups/` | Bản sao phục hồi dataset, giữ nguyên dữ liệu và hướng dẫn khôi phục | `support/backups/` |
| `backups/sample-aliases/` | Ba file `grp.*` trùng SHA-256 với `data/samples/graph/graph-01.*` | `support/sample-data/grp.*` |

Đọc mã nguồn hiện tại tại `../client/`, `../server/`, `../algorithm-core/` và `../protocol/`. Không chép đè mã hoặc dữ liệu từ bản lưu trữ vào ứng dụng đang chạy.

Các thư mục `target/` cũ được chuyển ra bản sao lưu bên ngoài repository trong đợt dọn ngày 19/11/2026. Chúng gồm kết quả build, log, ảnh kiểm chứng và tệp hỗ trợ biên soạn báo cáo; xem biên bản trong [hướng dẫn bàn giao](../docs/CAU_TRUC_DU_AN.md).
