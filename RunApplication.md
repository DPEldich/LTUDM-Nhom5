# Chạy AlgoVisual trên Windows

Chạy theo thứ tự: **PostgreSQL → Server → Client**. Các lệnh dưới đây dùng PowerShell tại `D:\AlgoVisual`, dành cho máy đã cấu hình database, migration, khóa và các file `config/*.properties`.

## 1. Bật PostgreSQL

Nhấn `Win + R` → nhập `services.msc` → tìm dịch vụ **PostgreSQL 18** → bảo đảm trạng thái **Running**. Không cần mở pgAdmin.

## 2. Build khi vừa cập nhật code

Đóng client và dừng server cũ trước khi build. Mở PowerShell:

```powershell
Set-Location D:\AlgoVisual
.\mvn.cmd '-DskipTests' install
```

Đợi **BUILD SUCCESS**. Có thể bỏ qua bước này nếu đã build bản mới nhất. Cần **JDK 17**; lần đầu tải thư viện cần Internet.

## 3. Chạy server — PowerShell thứ nhất

Kiểm tra server đã chạy chưa:

```powershell
Get-NetTCPConnection -State Listen -LocalPort 5050 -ErrorAction SilentlyContinue | Select-Object LocalAddress,LocalPort,OwningProcess
```

Nếu có kết quả, cổng 5050 đã được sử dụng. Nếu đó là server AlgoVisual đã mở trước, bỏ qua lệnh mở server và sang bước 4. Nếu chưa rõ tiến trình nào, kiểm tra PID trong cột `OwningProcess` trước khi dừng; không mở thêm server trùng cổng.

Nếu không có kết quả, chạy:

```powershell
Set-Location D:\AlgoVisual
$serverCp = 'server/target/classes;protocol/target/classes;algorithm-core/target/classes;server/target/dependency/*'
java '-Dfile.encoding=UTF-8' -cp $serverCp com.algorithmstudio.server.ServerApp --config config/server.properties
```

**Giữ PowerShell này mở.** Đợi server khởi động thành công rồi mở client. Nếu gặp `Address already in use: bind`, có tiến trình khác đang giữ cổng; bản server vừa mở đã dừng, nhưng server cũ có thể vẫn đang chạy.

## 4. Mở giao diện — PowerShell thứ hai

```powershell
Set-Location D:\AlgoVisual
.\mvn.cmd -pl client javafx:run
```

Cửa sổ đăng nhập / đăng ký sẽ xuất hiện. Dùng tài khoản của ứng dụng; chưa có thì chọn **Đăng ký**. Giữ server và hai PowerShell chạy trong lúc sử dụng. Sau khi sửa giao diện, cần đóng rồi mở lại client để thấy bản mới.

## 5. Đóng chương trình

Đóng cửa sổ client → nhấn `Ctrl + C` trong PowerShell chạy server → đóng các PowerShell.

## 6. Cổng 5050 vẫn mở sau khi đóng client

Server vẫn chạy; không phải lỗi. Nhấn `Ctrl + C` **đúng tab chạy server**, không phải tab kiểm tra cổng.

Nếu không tìm thấy tab, lấy PID ở mục 3, xác nhận là server AlgoVisual rồi dừng (thay `25492` bằng PID hiện tại):

```powershell
Stop-Process -Id 25492
Get-NetTCPConnection -State Listen -LocalPort 5050 -ErrorAction SilentlyContinue
```

Không có kết quả là cổng đã được giải phóng. Lần sau chạy lại server rồi mở client.

## Khi không chạy được

- **Không nhận `java` hoặc sai phiên bản:** kiểm tra `java -version`, dùng JDK 17.
- **Không kết nối được:** kiểm tra PostgreSQL và server đang chạy; endpoint local mặc định là `127.0.0.1:5050`.
- **Port 5050 đã được dùng:** kiểm tra server cũ còn chạy không; không mở thêm server trùng port.
- **Thiếu class/thư viện:** chạy lại bước build, đợi BUILD SUCCESS.
- **Sai mật khẩu DB, thiếu bảng, lỗi khóa/pin hoặc máy chưa setup:** xem [hướng dẫn setup và xử lý lỗi](docs/backend/LOCAL_RUNBOOK.md). Không chạy bootstrap/migration lại chỉ để mở ứng dụng hằng ngày.
