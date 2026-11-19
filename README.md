# AlgoVisual

Đồ án Lập trình ứng dụng mạng: Trực quan hóa tìm đường đi ngắn nhất và lập lịch CPU.

**Thành viên:** 
  > Phan Thanh Nhàn — 3124410244
  > Nguyễn Anh Sỹ — 3124410306
  > Nguyễn Viết Khải — 3124410139

Ứng dụng gồm client JavaFX, server TCP mã hóa và PostgreSQL. Server kiểm tra dữ liệu, tính thuật toán và lưu trữ; client nhập liệu, hiển thị đồ thị/Gantt và phát lại mô phỏng. Có chế độ trải nghiệm với quyền giới hạn.
  > Repo tự build mã nguồn thuật toán mà không dùng API có sẵn. Vì khi mã nguồn được tự build thì có thể tùy ý phát triển tính năng Animation thuật toán, điều mà dùng API bên ngoài khó có thể làm được.

## Tài liệu và báo cáo

- [Báo cáo đồ án](docs/report/LTUDM-Nhom5-DeTai10.docx)
- [Cây thư mục và hướng dẫn bàn giao](docs/CAU_TRUC_DU_AN.md)
- [Cài đặt, chạy ứng dụng và kiểm thử](docs/CAI_DAT_VA_CHAY.md)
- [Kết quả kiểm tra và các lỗi còn lại](docs/KET_QUA_KIEM_TRA.md)
- [Dữ liệu mẫu dùng khi trình bày](data/samples/README.md)

Mã nguồn đang dùng nằm trong bốn module `protocol`, `algorithm-core`, `server` và `client`. Tư liệu cũ được giữ riêng trong [archive](archive/README.md).
