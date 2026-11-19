# Cài đặt, chạy ứng dụng và kiểm thử

Các lệnh PowerShell dưới đây chạy từ thư mục gốc repository. Cần JDK 17; máy mới cần mạng để Maven Wrapper tải Maven và dependency. Server cần PostgreSQL cùng công cụ `psql` nếu khởi tạo database bằng script. CI dùng PostgreSQL 15; máy phát triển có script hỗ trợ tìm `psql` của PostgreSQL 18.

## 1. Build mã nguồn

```powershell
.\mvnw.cmd -v
.\mvnw.cmd -B '-DskipTests' install
```

Reactor build theo thứ tự `protocol` → `algorithm-core` → `server` → `client`. Lệnh `install` đưa các module vào kho Maven local để có thể chạy riêng client.

## 2. Cấu hình database

Với máy mới chưa có database và role AlgoVisual, chạy:

```powershell
.\scripts\bootstrap_postgres_local.ps1
```

Script yêu cầu mật khẩu quản trị PostgreSQL và mật khẩu riêng cho `algovisual_migrator`, `algovisual_app`. Script dừng nếu database hoặc role đã tồn tại. Máy đã cài đặt giữ cấu hình hiện có và bỏ qua bước khởi tạo này.

Tạo các file cấu hình local còn thiếu bằng mẫu tương ứng trong `config/`; không ghi đè file đã có:

| File local | File mẫu | Cần thiết lập |
| --- | --- | --- |
| `config/migration.properties` | `migration.properties.example` | Kết nối DB và mật khẩu role `algovisual_migrator` |
| `config/server.properties` | `server.properties.example` | Kết nối DB, mật khẩu role `algovisual_app`; SMTP khi demo email/OTP |
| `config/client.properties` | `client.properties.example` | Host, port và pin public key của server |

Ứng dụng đọc `config/*.properties`. File `.env.example` chỉ là tài liệu tham khảo, ứng dụng không tự nạp `.env`.

Sau khi cấu hình database, xem trạng thái rồi áp dụng migration nếu cần:

```powershell
.\scripts\migrate.ps1 status
.\scripts\migrate.ps1 migrate
```

Các migration chính thức nằm trong `server/src/main/resources/db/migration/` (V1–V4). Script nạp dữ liệu mẫu là bước tùy chọn riêng, xem [README dữ liệu mẫu](../data/samples/README.md).

## 3. Khóa máy chủ và pin client

```powershell
.\scripts\generate_server_keys.bat
```

Công cụ tạo khóa RSA-3072 trong `keys/server_keystore.p12`, lưu mật khẩu local vào `keys/keystore_password.txt` và in `SERVER_PUBLIC_KEY_PIN`. Khi khóa đã tồn tại, công cụ xác minh và giữ khóa đó.

Công cụ có thể tạo cấu hình client/server từ mẫu nếu file local chưa tồn tại. Điền cấu hình database sau khi tạo; với file client đã tồn tại, tự đặt `server.public_key_pin` bằng giá trị pin vừa in (64 ký tự hex). `security.keystore_password` và `security.key_password` để ở giá trị mẫu sẽ dùng mật khẩu khóa local theo cơ chế của server.

## 4. Chạy server và client

Mở hai terminal tại thư mục gốc repository:

```powershell
# Terminal A
.\scripts\run_server.bat
```

```powershell
# Terminal B, sau khi server đã khởi động
.\mvnw.cmd -pl client javafx:run
```

Kiểm tra kết nối TCP mã hóa bằng lệnh sau nếu cần:

```powershell
.\scripts\run_ping.bat
```

Mặc định dùng `127.0.0.1:5050`. Địa chỉ, cổng và pin của client phải khớp server. Trên POSIX, dùng `./mvnw` và các script `.sh` tương ứng cho tạo khóa, chạy server và PING; script khởi tạo PostgreSQL hiện có dành cho PowerShell.

## 5. Kiểm thử và đóng gói

```powershell
# Kiểm thử toàn bộ và đóng gói
.\mvnw.cmd -B verify

# Chỉ kiểm tra protocol và thuật toán, không cần PostgreSQL hoặc JavaFX
.\mvnw.cmd -B -pl protocol,algorithm-core -am test

# Nhóm kiểm thử PostgreSQL có script riêng
.\scripts\run_integration_tests.ps1
```

Toàn bộ test cần cấu hình PostgreSQL local hợp lệ và môi trường có thể khởi tạo JavaFX. Các kiểm thử persistence dùng schema riêng cho từng lần chạy và tự dọn schema đó. Trên Linux, CI dùng `xvfb-run --auto-servernum mvn test -B` để cung cấp màn hình ảo.

Kết quả test nằm trong `<module>/target/surefire-reports/`; JAR nằm trong `<module>/target/`. Server có JAR kèm dependency do Maven Shade tạo. Client hiện chạy bằng JavaFX Maven plugin; JAR client không phải bộ cài độc lập đi kèm JDK/JavaFX.
