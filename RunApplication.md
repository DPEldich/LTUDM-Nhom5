# Hướng dẫn chạy AlgoVisual

Hướng dẫn dành cho anh chạy chương trình trên máy Windows tại `D:\AlgoVisual`. Chương trình gồm **PostgreSQL → server → ứng dụng giao diện client**, cần chạy theo thứ tự này.

## 1. Cần mở gì?

| Thành phần | Có cần mở? | Công dụng |
|---|---|---|
| Dịch vụ PostgreSQL 18 | Có, phải đang chạy | Lưu tài khoản và bộ dữ liệu |
| PowerShell thứ nhất | Có, giữ mở | Chạy server |
| PowerShell thứ hai | Có, giữ mở khi ứng dụng chạy | Mở giao diện client |
| pgAdmin 4 | Không bắt buộc | Chỉ mở khi cần quản trị hoặc kiểm tra database |
| Antigravity/Codex/IDE | Không bắt buộc | Không cần để sử dụng ứng dụng |

**Máy anh đã setup DB và chạy migration rồi:** bắt đầu từ phần 2. Chỉ xem phần 4 nếu thiếu cấu hình, chuyển sang máy mới hoặc phải setup lại. Không chạy bootstrap để mở ứng dụng hằng ngày.

## 2. Chạy chương trình hằng ngày

### Bước 1 — Kiểm tra PostgreSQL

Nhấn `Win + R`, nhập `services.msc`, nhấn Enter. Tìm dịch vụ PostgreSQL 18 (tên thường có dạng `postgresql-x64-18`). Trạng thái phải là **Running**. Nếu đang dừng, chuột phải → **Start**; Windows có thể yêu cầu quyền quản trị.

Không cần giữ pgAdmin mở. Việc đóng pgAdmin không làm PostgreSQL dừng.

### Bước 2 — Chạy server trong PowerShell thứ nhất

Mở PowerShell, dán lần lượt:

```powershell
Set-Location D:\AlgoVisual
$serverCp = 'server/target/classes;protocol/target/classes;algorithm-core/target/classes;server/target/dependency/*'
java '-Dfile.encoding=UTF-8' -cp $serverCp com.algorithmstudio.server.ServerApp --config config/server.properties
```

Giữ cửa sổ này mở. Khi server khởi động thành công và tiếp tục chờ kết nối, chuyển sang bước 3. Nếu xuất hiện lỗi rồi trả về dấu nhắc PowerShell, server chưa chạy: xem phần 5.

Nếu máy chưa build hoặc vừa cập nhật code, chạy lệnh sau **trước khi chạy server**:

```powershell
Set-Location D:\AlgoVisual
.\mvn.cmd '-DskipTests' install
```

Đợi dòng `BUILD SUCCESS` rồi mới chạy lệnh server. Không cần build lại mỗi lần mở nếu code và các thư mục `target` vẫn giữ nguyên. Lần đầu Maven có thể cần Internet để tải thư viện.

### Bước 3 — Mở client trong PowerShell thứ hai

Mở thêm một cửa sổ PowerShell, dán:

```powershell
Set-Location D:\AlgoVisual
.\mvn.cmd -pl client javafx:run
```

Đợi cửa sổ **Thuật toán Studio** xuất hiện. Giữ cả hai PowerShell mở trong lúc sử dụng.

### Bước 4 — Đăng nhập và sử dụng

- Dùng tài khoản đã đăng ký trong chương trình. Nếu chưa có, chuyển sang **Đăng ký**, tạo tài khoản rồi quay lại **Đăng nhập**.
- Không dùng tài khoản PostgreSQL `postgres`, `algovisual_app` hoặc `algovisual_migrator` để đăng nhập giao diện.
- Không mặc định dùng `demo/demo123`: tài khoản demo chỉ tồn tại khi đã được tạo hoặc bật seed phù hợp.
- Đồ thị: chuẩn bị ít nhất 10 đỉnh, không có đỉnh cô lập, trọng số không âm và source/destination tồn tại.
- CPU: ít nhất 4 tiến trình, `burst > 0`, **`arrival >= 0` — nhập 0 được**. RR cần quantum > 0; Priority cần độ ưu tiên hợp lệ.

Server phải tiếp tục chạy để đăng nhập, tính toán và thao tác bộ dữ liệu. Nếu restart server hoặc mất kết nối, anh cần đăng nhập lại.

## 3. Đóng chương trình

1. Đăng xuất nếu muốn, sau đó đóng cửa sổ giao diện client.
2. Trong PowerShell chạy server, nhấn `Ctrl + C` để dừng server.
3. Sau khi tiến trình kết thúc, đóng các PowerShell.

Có thể để dịch vụ PostgreSQL tiếp tục chạy. Không xóa database, file config hay thư mục `keys` khi đóng ứng dụng.

## 4. Setup lần đầu hoặc khi chuyển máy

### 4.1. Chuẩn bị công cụ

Cần **JDK 17** và **PostgreSQL 18**. Maven launcher đã có trong project; JavaFX/JDBC do Maven tải, không cần cài riêng. Kiểm tra trong PowerShell:

```powershell
Set-Location D:\AlgoVisual
java -version
.\mvn.cmd -version
```

Cả hai phải dùng Java 17. Nếu không nhận `java`, kiểm tra cài JDK, `JAVA_HOME` và PATH rồi mở lại PowerShell.

### 4.2. Tạo database — chỉ khi chưa có

Nếu đã có database `algovisual` và hai role `algovisual_migrator`, `algovisual_app`, **bỏ qua bước này**.

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\bootstrap_postgres_local.ps1
```

Nhập mật khẩu quản trị của role `postgres`, rồi đặt mật khẩu riêng cho hai role khi script hỏi. Mật khẩu role PostgreSQL khác mật khẩu master của pgAdmin. Khi gõ mật khẩu, terminal có thể không hiện ký tự; đây là bình thường.

Nếu script báo resources đã tồn tại hoặc dừng giữa chừng, kiểm tra database/roles trước; không xóa dữ liệu hay chạy lại liên tục.

### 4.3. Chuẩn bị ba file cấu hình

Chạy đoạn sau để tạo file còn thiếu; không ghi đè file anh đã điền:

```powershell
foreach ($name in 'server','migration','client') {
    $dest = "config/$name.properties"
    if (!(Test-Path -LiteralPath $dest)) {
        Copy-Item -LiteralPath "$dest.example" -Destination $dest
    }
}
```

Mở các file bằng editor, điền đúng:

| File | Thông tin cần kiểm tra |
|---|---|
| `config/server.properties` | `db.host=127.0.0.1`, `db.port=5432`, `db.name=algovisual`, `db.user=algovisual_app`, `db.password` là mật khẩu role app; `server.host=127.0.0.1`, `server.port=5050` |
| `config/migration.properties` | Cùng host/port/database, `db.user=algovisual_migrator`, `db.password` là mật khẩu role migrator |
| `config/client.properties` | `server.host=127.0.0.1`, `server.port=5050`; điền public-key pin ở bước 4.5 |

Lưu file sau khi sửa. Không thêm dấu ngoặc kép quanh mật khẩu, không gửi mật khẩu qua chat. Nếu mật khẩu có backslash/ký tự đặc biệt, xem quy tắc Java Properties trong [runbook chi tiết](docs/backend/LOCAL_RUNBOOK.md).

### 4.4. Build và khởi tạo bảng database

```powershell
.\mvn.cmd '-DskipTests' install
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\migrate.ps1 migrate
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\migrate.ps1 status
```

Build phải báo `BUILD SUCCESS`; status phải báo V1 `initial_schema` có `Applied YES`. Không sửa migration đã áp dụng hoặc checksum để bỏ qua lỗi. Không cần chạy migration mỗi lần mở chương trình; chỉ chạy khi setup hoặc có migration mới.

### 4.5. Chuẩn bị khóa server và pin client

```powershell
$serverCp = 'server/target/classes;protocol/target/classes;algorithm-core/target/classes;server/target/dependency/*'
java '-Dfile.encoding=UTF-8' -cp $serverCp com.algorithmstudio.server.security.ServerKeyBootstrap
```

Công cụ tạo khóa nếu chưa có và tái sử dụng khóa đã tồn tại. Lấy giá trị public `SERVER_PUBLIC_KEY_PIN` được in ra, điền vào dòng `server.public_key_pin` trong `config/client.properties`, rồi lưu file.

Giữ nguyên cặp `keys/server_keystore.p12` và `keys/keystore_password.txt`. Với template mặc định, server đọc mật khẩu khóa từ file local này. Không tạo lại/xóa khóa chỉ để bỏ lỗi pin hoặc mật khẩu.

Sau bước này, quay lại **phần 2**: server trước, client sau.

## 5. Nếu không chạy được

| Lỗi/hiện tượng | Cách xử lý |
|---|---|
| Không nhận `java` hoặc Java sai phiên bản | Kiểm tra JDK 17, JAVA_HOME/PATH; mở lại PowerShell |
| `ClassNotFoundException`, thiếu dependency/module | Chạy build/install ở gốc project; dùng nguyên classpath server trong phần 2 |
| `password authentication failed` | Kiểm tra đúng role và mật khẩu trong server/migration config; không dùng mật khẩu master pgAdmin |
| `DATABASE_UNAVAILABLE` hoặc lỗi kết nối DB | PostgreSQL phải Running; kiểm tra host 127.0.0.1, port 5432 và credential |
| Thiếu bảng hoặc migration chưa áp dụng | Chạy migration/status theo phần 4.4, đúng database và role migrator |
| `Connection refused` hoặc client không kết nối | Server chưa chạy hoặc sai endpoint; xem PowerShell thứ nhất |
| Port 5050 đã được dùng | Kiểm tra có server cũ đang chạy không; dừng tiến trình server cũ của mình trước khi mở lại |
| Pin chưa điền hoặc `PIN mismatch` | Đối chiếu pin từ ServerKeyBootstrap với client.properties; không tắt kiểm tra pin |
| `UNAUTHENTICATED` sau restart server | Đăng nhập lại trong client |
| Không đăng nhập được bằng demo | Đăng ký tài khoản mới; demo không mặc định được tạo |

Có thể mở PowerShell khác để kiểm tra port server:

```powershell
Test-NetConnection 127.0.0.1 -Port 5050
```

`TcpTestSucceeded=True` chỉ chứng minh port nhận kết nối; vẫn phải đăng nhập để kiểm tra ứng dụng hoạt động đầy đủ.

## 6. Lệnh kiểm thử dành cho lúc cần kiểm tra code

```powershell
Set-Location D:\AlgoVisual
.\mvn.cmd test
```

Không cần chạy test trước mỗi lần dùng ứng dụng. Test cần PostgreSQL/config app và migrator đầy đủ; một số test dùng JavaFX trên Windows. Không chạy nhiều lệnh build/test Maven cùng lúc.

Hướng dẫn này áp dụng chạy **local trên một máy**; chưa bao gồm hai máy LAN hay VPS.
