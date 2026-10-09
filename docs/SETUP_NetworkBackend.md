# SETUP_NetworkBackend — Người dùng setup bên ngoài

Ngày: 2026-10-07. Phạm vi: chuẩn bị môi trường cho bước client–server; chưa triển khai backend.

## 1. Phương án đề xuất

Dùng Java17 + SocketTCP + PostgreSQL cho tài khoản, bộ dữ liệu dùng chung và thống kê. PostgreSQL là lựa chọn kiến trúc đề xuất, không phải tên CSDL bắt buộc trong ảnh yêu cầu của thầy. Chỉ cần một hệ quản trị CSDL; nếu lớp đã quy định hệ khác, chốt lại trước khi agent viết persistence/migrations.

CSDL chạy trên máy server. Các máy client gửi yêu cầu tới Java server; client không truy cập trực tiếp CSDL hoặc chứa mật khẩu CSDL. PostgreSQL phù hợp với phần server đa client và dữ liệu chia sẻ. SQLite vẫn có thể dùng sau một application server cho demo nhỏ nhưng chỉ có một writer tại một thời điểm; phương án mặc định tài liệu này là PostgreSQL. [SQLite usage guidance](https://www.sqlite.org/whentouse.html).

## 2. Công cụ hiện có — kiểm tra thực tại D:/AlgoVisual

| Công cụ | Kết quả | Việc cần làm |
| --- | --- | --- |
| JDK/Javac17 | 17.0.12, hoạt động | Giữ môi trường hiện tại |
| Maven | 3.9.11, chạy bằng mvn.cmd trong project | Không cần cài thêm trên máy này |
| Git | Có trong PATH | Giữ hiện tại |
| PostgreSQL | Đã cài18.6; service Running; pg_isready127.0.0.1:5432 accepting connections | Không cần cài lại; xem audit mới |

Cập nhật sau khi Anh An cài PostgreSQL: service18.6 đã chạy, bin/psql có mặt và port5432 nhận kết nối. Ghi chú thư mục dữ liệu còn lại ở lượt kiểm tra trước đã được thay bằng kết quả này. Không cần cài lại. [Audit môi trường](NETWORK_ENVIRONMENT_CHECK.md).

Lưu ý khả năng chuyển máy: mvn.cmd hiện chỉ là script trỏ tới Maven được đóng gói trong NetBeans ở C:/Program Files/Apache NetBeans/java/maven/bin/mvn.cmd, không phải Maven Wrapper độc lập. Agent cần làm build/start scripts có tính di động trước bàn giao. Máy khác không phải cài NetBeans chỉ để chạy bản ứng dụng đã đóng gói.

## 3. Anh cần cài trên máy phát triển/server

### PostgreSQL + pgAdmin4

Tải Windows x64 installer từ [trang PostgreSQL chính thức](https://www.postgresql.org/download/windows/). Chọn bản stable được hỗ trợ; dùng PostgreSQL18 nếu installer cung cấp. Không cần bản beta/RC. Nếu đã có bản PostgreSQL17/18 hoạt động, dùng bản hiện có và ghi version thay vì cài một instance mới.

Installer EDB được dẫn từ trang chính thức có PostgreSQL server, pgAdmin và các công cụ bổ sung. pgAdmin là giao diện quản lý CSDL; không phải server Java của đồ án.

1. Chạy installer trên máy phát triển sẽ chạy Java server.
2. Chọn PostgreSQL Server, pgAdmin4 và Command Line Tools. StackBuilder/add-on không cần cho phạm vi hiện tại.
3. Giữ thư mục dữ liệu mặc định hoặc một thư mục local có quyền ghi.
4. Đặt mật khẩu cho tài khoản quản trị postgres và lưu riêng trên máy. Không gửi mật khẩu vào chat, ảnh chụp hoặc commit.
5. Dùng port5432 nếu chưa bị chiếm. Nếu phải chọn port khác, ghi lại để agent cấu hình kết nối. [Port mặc định](https://www.postgresql.org/docs/current/app-postgres.html).
6. Hoàn tất cài đặt; không cần tải thêm JDBC driver bằng StackBuilder. Agent sẽ khai báo driver trong Maven.
7. Mở pgAdmin và kiểm tra kết nối local.

### Kiểm tra bằng pgAdmin

Nếu chưa có server trong danh sách, Register Server:

- Name: AlgoVisual Local (tên hiển thị tùy ý).
- Host:127.0.0.1.
- Port:5432 hoặc port đã chọn.
- Maintenance database:postgres.
- Username:postgres.
- Password: mật khẩu anh vừa đặt, chỉ nhập trên máy.

Kết nối thành công → mở Query Tool và chạy:

```sql
SELECT version();
SELECT current_database(), current_user;
```

Đây là truy vấn chỉ đọc. Nếu thấy kết quả trả về thì môi trường CSDL đã sẵn sàng. Chưa cần tự tạo bảng, user ứng dụng hay seed dữ liệu: agent sẽ cung cấp bước bootstrap/migration đúng schema ở roadmap backend. Runtime Java server sẽ dùng một tài khoản riêng có quyền phù hợp, không dùng tài khoản postgres quản trị để hoạt động thường ngày.

## 4. Những phần agent tự chuẩn bị

- Module server/protocol và Socket client, scripts build/chạy Java.
- Maven dependencies cho JDBC, JSON và các thư viện đã chốt; tải tự động khi build có Internet.
- Schema/migrations, seed dữ liệu demo với mật khẩu hash, tài khoản CSDL ứng dụng và hướng dẫn bootstrap cụ thể.
- Cấu hình host/port/timeouts và template biến môi trường. Secret nằm ngoài Git; không ghi password vào source.
- RSA/AES handshake, khóa server và cách phân phối/xác thực public key; không yêu cầu anh tự cài OpenSSL trước.
- Kiểm tra kết nối, mã lỗi thân thiện và hướng dẫn đóng gói/chạy trên máy thứ hai.

Chưa yêu cầu thêm IDE, Docker, Postman hoặc công cụ AI mới cho coding. Anh đang có môi trường build đủ dùng; Antigravity hiện tại chỉ được dùng khi anh yêu cầu skill.

## 5. Chuẩn bị demo hai máy — khi backend đã chạy

- Máy A: Java server và PostgreSQL; máy B: Java client.
- Hai máy chung LAN trước. Chạy hai process trên cùng máy chỉ là kiểm tra ban đầu, chưa đáp ứng phần demo hai máy.
- Máy B cần runtime Java17 phù hợp hoặc bản client có runtime đi kèm do agent đóng gói. JavaFX sẽ được xử lý bằng build/package, không tải các JAR thủ công.
- Client dùng địa chỉ LAN của máy A và port Java server. Port server sẽ chốt trong roadmap; không nhầm với port5432 của CSDL.
- Chỉ mở firewall cho port Java server khi có cấu hình/demo cụ thể; CSDL local không cần mở port cho các máy client.
- VPS/Internet là bước triển khai sau, không cần mua trước để bắt đầu coding.

## 6. Thông tin anh báo lại sau setup

- PostgreSQL version.
- Port đã chọn.
- pgAdmin kết nối local thành công hay chưa; nếu lỗi, gửi nội dung lỗi đã bỏ thông tin nhạy cảm.

Không cần gửi mật khẩu. Agent có thể làm protocol/socket/engine integration trong lúc anh setup DB; các bước kiểm chứng persistence thật cần CSDL hoạt động.

## 7. Checklist

- [x] Máy hiện tại có JDK17/Javac, Maven và Git.
- [x] Anh đã cài PostgreSQL cho phương án backend.
- [x] PostgreSQL18.6 service Running trên máy hiện tại; port5432 ready.
- [ ] pgAdmin kết nối127.0.0.1 thành công.
- [ ] Hai truy vấn kiểm tra trả kết quả.
- [ ] Ghi version/port; secret giữ local.
- [ ] Agent triển khai và xác minh bootstrap/migrations ở giai đoạn backend.

Không đánh dấu backend hoàn thành chỉ vì cài CSDL xong.


Cập nhật2026-10-07: môi trường READY_FOR_CODING; credential SQL cho agent chưa được cấu hình. pgAdmin kết nối theo ảnh người dùng; chưa chạy được hai truy vấn xác thực từ agent. Xem NETWORK_ENVIRONMENT_CHECK.md để phân biệt các gate.
