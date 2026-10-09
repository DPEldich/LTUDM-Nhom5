# PostgreSQL local — thao tác cần người dùng

BE-04 đã nghiệm thu. BE-05 cần tài khoản PostgreSQL riêng và kiểm thử database thật; cài pgAdmin đơn thuần chưa cung cấp credential ứng dụng.

## 1. Chuẩn bị

- Dịch vụ PostgreSQL 18 chạy local, cổng 5432.
- Anh cần mật khẩu tài khoản `postgres` đã đặt lúc cài PostgreSQL. Không gửi mật khẩu qua chat. Nếu quên, báo lại tình trạng; không tự sửa pg_hba.conf để bỏ xác thực.
- Script tạo mới database `algovisual`, role `algovisual_migrator` và `algovisual_app`. Nếu tên đã tồn tại, script dừng để xem lại, không ghi đè.

## 2. Tạo database và role

Mở PowerShell tại `D:\AlgoVisual`, chạy:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\bootstrap_postgres_local.ps1
```

Nhập mật khẩu `postgres` khi được hỏi. Sau đó chọn hai mật khẩu riêng cho `algovisual_migrator` và `algovisual_app`; mỗi mật khẩu được nhập hai lần và không hiện trên màn hình. Lệnh `\connect` có thể hỏi lại mật khẩu quản trị.

`algovisual_migrator` sở hữu database để chạy migration; `algovisual_app` dùng lúc server chạy và không có quyền tạo bảng. Migration BE-05 sẽ cấp quyền DML trên các bảng nghiệp vụ cần thiết. Chưa tạo bảng nghiệp vụ ở bước này.

Script có thể dừng sau khi tạo một phần tài nguyên nếu nhập sai mật khẩu/ngắt phiên; không chạy lại mù quáng. Báo lỗi không chứa mật khẩu để kiểm tra trạng thái.

## 3. Cấu hình local

Trong `config/server.properties` hiện có, chỉ thay phần database (giữ cấu hình key/pin):

```properties
db.host=127.0.0.1
db.port=5432
db.name=algovisual
db.user=algovisual_app
db.password=MAT_KHAU_APP_ANH_VUA_DAT
```

File này được Git ignore. Không đưa mật khẩu vào file `.example`, tài liệu, ảnh chụp hoặc chat. Java Properties có quy tắc escape ký tự `\`; nếu mật khẩu chứa dấu này, cần ghi `\\`. Không tự thay mật khẩu PostgreSQL chỉ để thuận tiện cho file cấu hình.

Credential migrator sẽ dùng riêng cho chạy migration/kiểm thử ở BE-05; không dùng tài khoản `postgres` hoặc migrator làm tài khoản runtime của server.

## 4. Xác minh thủ công

```powershell
& 'C:\Program Files\PostgreSQL\18\bin\psql.exe' -X -W -h 127.0.0.1 -p 5432 -U algovisual_app -d algovisual -c 'SELECT current_user, current_database();'
```

Kết quả phải là `algovisual_app | algovisual`. Anh chỉ cần báo đã xong hoặc gửi thông báo lỗi đã che thông tin nhạy cảm. Đây là xác minh setup, chưa phải integration test JDBC/repository của BE-05.

Không cần cài thêm MySQL, Docker hoặc VPS để làm đợt local này.
