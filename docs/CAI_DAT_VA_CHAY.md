# Cài đặt và chạy AlgoVisual trên Windows

Tất cả lệnh PowerShell chạy từ gốc project, ví dụ `Set-Location D:\AlgoVisual`. Dùng JDK 17; `JAVA_HOME` trỏ tới JDK, `java -version` và `.\mvn.cmd -version` phải cùng toolchain. Maven Wrapper/launcher đã có; PostgreSQL 18 cần chạy tại 127.0.0.1:5432. pgAdmin là công cụ quản trị tùy chọn, không phải server DB. Không cần cài MySQL, Redis hay Docker.

## 1. Database mới, chỉ làm một lần

Nếu `algovisual` hoặc một trong hai role đã tồn tại, **bỏ qua bootstrap** và kiểm tra setup đang có; script cố ý dừng, không ghi đè resources.

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\bootstrap_postgres_local.ps1
```

Nhập password role quản trị `postgres` tại prompt, rồi chọn password riêng cho `algovisual_migrator` và `algovisual_app`. Password này khác password khóa màn hình pgAdmin/master password. Script dùng psql `\password`, không chạy nguyên script trong Query Tool. Nếu không tìm thấy psql, thêm PostgreSQL bin vào PATH; script có fallback PostgreSQL 18 ở Program Files.

`algovisual_migrator` sở hữu database và chạy DDL/migration; `algovisual_app` là runtime DML, không superuser/DDL. Không dùng postgres cho server. Nếu bootstrap dừng giữa chừng, kiểm tra database/roles đã tạo; không xóa hay chạy lại mù quáng.

## 2. Cấu hình local, không ghi đè file có sẵn

```powershell
foreach ($name in 'server','migration','client') {
    $dest = "config/$name.properties"
    if (!(Test-Path -LiteralPath $dest)) {
        Copy-Item -LiteralPath "$dest.example" -Destination $dest
    }
}
```

Tự sửa bằng editor tại máy, không gửi password qua chat:

| File | Giá trị cần điền |
| --- | --- |
| config/migration.properties | db.host=127.0.0.1, db.port=5432, db.name=algovisual, db.user=algovisual_migrator, db.password của migrator |
| config/server.properties | cùng host/port/name, db.user=algovisual_app, db.password của app; server.host=127.0.0.1, server.port=5050 |
| config/client.properties | server.host=127.0.0.1, server.port=5050; pin 64 ký tự hex ở bước 4 |

Giữ các giới hạn mặc định trong template; không cần tăng workers/pool cho demo. File dùng Java Properties: password có dấu backslash phải escape `\\`; dấu cách đầu cần `\ `; ký tự ngoài Latin-1 dùng `\uXXXX` nếu loader Properties byte-stream. Không dùng editor tự thêm dấu ngoặc kép quanh password vì chúng trở thành một phần password. Không ghi secret lên dòng lệnh.

## 3. Build và migration

```powershell
.\mvn.cmd '-DskipTests' install
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\migrate.ps1 migrate
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\migrate.ps1 status
```

`install` cần thiết để lệnh chạy một module tìm được protocol/core trong Maven cache. Migration dùng credential migrator, schema mặc định public, cấp quyền app; status phải báo migration V1, V2, V3 và V4 đã áp dụng (V3 bổ sung Star bộ dữ liệu; V4 bổ sung bảng `account_usages` ghi nhận số lượng sử dụng thuật toán theo ACCOUNT-USAGE-01). Migration không phải thao tác chạy mỗi lần mở app; không sửa SQL V1 đã apply hoặc checksum/history để né lỗi. Có checksum mismatch thì dừng và kiểm tra đúng phiên bản/config.

Script migration compile server và copy dependency runtime rồi gọi MigrationCli; không truyền password trong args. Lệnh status là đọc, không apply migration.

## 4. Khóa RSA và public-key pin

Từ gốc project sau build:

```powershell
$serverCp = 'server/target/classes;protocol/target/classes;algorithm-core/target/classes;server/target/dependency/*'
java '-Dfile.encoding=UTF-8' -cp $serverCp com.algorithmstudio.server.security.ServerKeyBootstrap
```

Bootstrap tạo `keys/server_keystore.p12` và `keys/keystore_password.txt` local nếu chưa có; tái sử dụng bộ khóa đã có, không xoay khóa khi server start. Ghi nhận `SERVER_PUBLIC_KEY_PIN` (64hex, thông tin public) và điền vào `server.public_key_pin` trong client.properties. Bootstrap chỉ tạo config từ template khi file chưa tồn tại; nếu đã copy client.properties ở bước 2 thì phải điền pin thủ công. Không lấy pin từ kết nối không tin cậy.

Template server có thể giữ placeholder keystore/key password vì loader sẽ đọc `keys/keystore_password.txt` local theo fallback. Dùng cặp file do bootstrap tạo cùng alias `algovisual_server`; không tự xóa password file khi vẫn giữ keystore. Nếu đã có khóa nhưng thiếu password thì phục hồi password đúng bằng quy trình local của người dùng, không tái tạo khóa để che lỗi.

## 5. Chạy hằng ngày: hai terminal

Terminal A, gốc project:

```powershell
$serverCp = 'server/target/classes;protocol/target/classes;algorithm-core/target/classes;server/target/dependency/*'
java '-Dfile.encoding=UTF-8' -cp $serverCp com.algorithmstudio.server.ServerApp --config config/server.properties
```

Server mở cổng 5050 và tiếp tục chạy cho tới Ctrl+C; shutdown hook dọn listener/pool. Classpath phải có runtime dependency wildcard, không chỉ ba JAR module. Có thể kiểm tra listener bằng `Test-NetConnection 127.0.0.1 -Port 5050`; TCP connect thành công chưa chứng minh DB/login khỏe.

Terminal B, gốc project:

```powershell
.\mvn.cmd -pl client javafx:run
```

Giữ terminal A chạy. Đăng ký tài khoản, sau đó đăng nhập riêng (register không auto-login). Credential runtime PostgreSQL là credential backend, không phải tài khoản đăng nhập GUI. Tài khoản GUI nằm trong bảng users và được băm mật khẩu.

Sau khi đổi source: build/install lại, restart server/client. Khi server restart/socket mất kết nối, client phải login lại; không tự khôi phục principal bằng password lưu sẵn.

### Gửi mã qua Gmail SMTP

Sau khi áp dụng migration V2, dùng một tài khoản Gmail riêng cho AlgoVisual. Bật Xác minh 2 bước và tạo Mật khẩu ứng dụng. Điền các giá trị sau vào `config/server.properties` local của máy chủ rồi khởi động lại server. [Hướng dẫn của Google](https://support.google.com/accounts/answer/185833?hl=vi)

```properties
smtp.host=smtp.gmail.com
smtp.port=587
smtp.username=replace_with_gmail_username@gmail.com
smtp.password=replace_with_gmail_app_password
```

Nhập mật khẩu ứng dụng liền mạch, bỏ khoảng trắng phân nhóm nếu Google hiển thị. Giữ mật khẩu ứng dụng trong cấu hình local đã được Git bỏ qua hoặc đặt biến môi trường `SMTP_PASSWORD` cho tiến trình server. Biến môi trường `SMTP_USERNAME` có thể đặt tài khoản gửi. Gmail dùng STARTTLS trên cổng 587. [Cấu hình SMTP của Gmail](https://support.google.com/mail/answer/7104828)

Để thử gửi thật, mở **Tài khoản → Liên kết email** và xác minh địa chỉ nhận thư bạn kiểm soát. Sau đó chọn **Chỉnh sửa mật khẩu**, nhập mã mới nhận và hoàn thành các bước mật khẩu. Nếu máy chủ chưa cấu hình SMTP, luồng sẽ báo lỗi gửi và yêu cầu xác nhận email vẫn được áp dụng.

## 6. Demo seed tùy chọn

Mặc định `seed.demo_enabled=false`; không đảm bảo demo/demo123 tồn tại. Nếu cần, tự cấu hình `seed.demo_enabled=true`, username/password đủ policy trong server.properties local rồi khởi động server. Seed không ghi đè tài khoản đã tồn tại; xong demo đặt false. Seed tài khoản không tự tạo mọi dataset mẫu: tạo/lưu dataset qua GUI và chọn visibility phù hợp. System dataset fixture trong test không phải dữ liệu seed production đã được cài cho người dùng.

## 7. Kiểm thử và demo

```powershell
.\mvn.cmd test
```

Đây là test thật, bao gồm PG với schema ngẫu nhiên sở hữu riêng và JavaFX trên Windows desktop. Cần cả credential app/migrator; test compile hay build `-DskipTests` không thay thế test. Kết quả hiện tại lấy từ báo cáo Surefire sau mỗi lần chạy. Không chạy hai Maven reactor song song. File `scripts/run_integration_tests.ps1` chỉ chạy nhóm persistence, không thay thế full reactor.

Demo đồ thị 10–20 đỉnh, không đỉnh cô lập, weight>=0, source/destination tồn tại. CPU 4–12 tiến trình, arrival>=0 (0 hợp lệ), burst>0, Priority cần priority, RR quantum>0. Chọn đủ 6 thuật toán, Compare 6, simulation Play/Pause/Step, lưu/load private/public dataset và đăng xuất/đăng nhập. Server tính toán/validation/trace; client vẽ và phát lại kết quả.

## 8. Chẩn đoán lỗi

| Hiện tượng | Kiểm tra/hành động |
| --- | --- |
| password authentication failed | Role PostgreSQL và password trong file local đúng nhau; password pgAdmin master không thay thế password role |
| Database/role already exists | Bootstrap đã làm trước; kiểm tra resources rồi bỏ qua bootstrap, không xóa DB |
| relation missing / migration pending | Status đúng DB/schema và dùng migrator; apply migration nếu là setup mới |
| PIN mismatch / placeholder | Đối chiếu pin từ khóa server tin cậy và client.properties; không bỏ pinning |
| Connection refused / TIMEOUT | Server còn chạy, host/port đúng; Ctrl+C/start lại có thể yêu cầu login mới |
| DATABASE_UNAVAILABLE | PG service đang chạy, credential/pool đúng; PING READY không chứng minh DB sẵn sàng |
| UNAUTHENTICATED sau reconnect | Login mới trên socket mới |
| CONFLICT khi edit dataset | Reload version mới; không tự đổi key cho request đã thành công mà chưa nhận ACK |
| SERVER_BUSY | Chờ và thao tác lại có kiểm soát; không tăng giới hạn/tự retry mutation mù quáng |
| Dependency/module not found | Chạy install reactor từ root trước lệnh một module; kiểm tra cùng JAVA_HOME |

## 9. Phạm vi còn lại

Chưa chạy hai máy qua LAN/Internet, chưa VPS/deploy/firewall. Pha sau cần cấu hình endpoint/binding, truyền pin qua kênh tin cậy và nghiệm thu multi-machine riêng. Không suy ra hoàn thành yêu cầu triển khai hai máy từ loopback local.
