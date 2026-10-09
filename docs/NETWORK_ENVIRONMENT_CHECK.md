# NETWORK_ENVIRONMENT_CHECK — Kiểm tra môi trường backend

Ngày kiểm tra: 2026-10-07. Workspace: D:/AlgoVisual. Kiểm tra chỉ đọc môi trường và build project; không cài thêm phần mềm, sửa PostgreSQL, tạo user/database hoặc dừng process.

## Kết luận

READY_FOR_CODING. Không thiếu ứng dụng bắt buộc để bắt đầu phát triển Java TCP server/client. Tích hợp/kiểm thử CSDL bằng agent còn chờ cấu hình tài khoản kết nối được cung cấp local; chưa xác nhận truy vấn SQL từ agent thành công.

## Bằng chứng thực

| Hạng mục | Kết quả |
| --- | --- |
| OS | Windows11 x64 |
| CPU | Intel Core i5-10300H,4 cores/8 logical processors |
| RAM | 7.8GB khả dụng hệ điều hành; còn0.40–0.55GB tại thời điểm đo |
| Ổ C | 47.7GB trống /252.9GB |
| Ổ D | 166.5GB trống /200.5GB |
| Java/Javac | 17.0.12 |
| Maven | 3.9.11, dùng script mvn.cmd của project |
| Git | 2.51.0.windows.2 |
| Antigravity CLI | agy1.3.0, binary gọi được; không chạy task hoặc xác minh quota/model trong audit này |
| PostgreSQL | psql18.6; service postgresql-x64-18 Running |
| PostgreSQL readiness | pg_isready127.0.0.1:5432 → accepting connections |
| pgAdmin | Có process pgAdmin4; ảnh người dùng cung cấp cho thấy dashboard server đang kết nối |
| Build | mvn.cmd -q test-compile → exit0 |
| Tải thư viện | HEAD https://repo.maven.apache.org/maven2/ → HTTP200 |

Kiểm tra tập trung vào công cụ, dịch vụ, tài nguyên và workspace phục vụ coding; không duyệt nội dung tài liệu cá nhân trên toàn bộ C/D. Free RAM là ảnh chụp tại một thời điểm, không phải chứng nhận hiệu năng. Build này kiểm tra compile/test-compile; không được hiểu là đã kiểm thử backend chưa được viết.

## CSDL: phân biệt server sẵn sàng và truy vấn xác thực

Agent đã gọi psql với host127.0.0.1,port5432,userpostgres,databasepostgres và tùy chọn không hỏi password. Server trả `fe_sendauth: no password supplied`. Đây không phải lỗi cài đặt PostgreSQL; kết nối có yêu cầu mật khẩu nhưng agent chưa được cấu hình credential. Không đọc hay trích xuất password đã lưu trong pgAdmin.

Khi triển khai persistence, cung cấp bootstrap và template cấu hình local cho tài khoản ứng dụng riêng, ví dụ DB_HOST/DB_PORT/DB_NAME/DB_USER/DB_PASSWORD. Tên/định dạng cuối cùng sẽ chốt cùng backend. Không cần gửi password trong chat; không dùng postgres quản trị làm tài khoản runtime thường ngày. Chưa tạo database/schema/user để tránh đoán cấu trúc trước roadmap.

## Tài nguyên và khả năng chuyển máy

- CPU/ổ đĩa đủ cho build và demo vừa; RAM8GB có thể dùng nhưng hiện rất ít bộ nhớ trống. Đóng bớt tab Chrome và pgAdmin khi không cần; giữ PostgreSQL service hoạt động. Agent chạy build/UI runners tuần tự, không triển khai nhiều JVM/IDE nặng cùng lúc. Không bắt buộc nâng cấp phần cứng để bắt đầu.
- mvn.cmd hiện trỏ tới Maven của NetBeans trong Program Files. Máy này đã build thành công; trước bàn giao sang máy khác cần build scripts/Maven Wrapper có tính di động.
- Coding local đã sẵn sàng. Demo thực hai máy LAN và VPS chưa được kiểm tra ở bước này; làm sau khi có server/client, cấu hình port và bản đóng gói.

## Bước tiếp theo

Viết TODO_NetworkBackend.md và chốt protocol/module/schema. Có thể triển khai protocol/socket/engine trước; các kiểm chứng persistence cần credential local của role ứng dụng và migration đã định nghĩa. Không cần cài thêm IDE, Docker, MySQL hoặc công cụ AI để bắt đầu phương án PostgreSQL.
