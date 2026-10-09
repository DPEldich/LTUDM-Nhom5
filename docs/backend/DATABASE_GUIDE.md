# HƯỚNG DẪN QUẢN TRỊ & SỬ DỤNG POSTGRESQL (DATABASE GUIDE)
## Dự Án AlgoVisual — Lớp Lưu Trữ Dữ Liệu & Migration BE-05 (Loop 1 Hardened)

Tài liệu này cung cấp hướng dẫn kỹ thuật toàn diện về kiến trúc cơ sở dữ liệu PostgreSQL, phân quyền người dùng (Least Privilege), cơ chế di chuyển lược đồ (Transactional Migration Engine), hệ thống kho lưu trữ (Repositories), cơ chế Idempotency & khóa giao dịch (Transaction Advisory Locks), và quy trình kiểm thử tích hợp thực tế trong phân hệ máy chủ AlgoVisual.

---

### 1. KIẾN TRÚC PHÂN QUYỀN & NGUYÊN TẮC BẢO MẬT (LEAST PRIVILEGE)

Hệ thống phân tách nghiêm ngặt hai vai trò người dùng PostgreSQL độc lập, bảo vệ máy chủ khỏi các nguy cơ leo thang đặc quyền hoặc vô tình thay đổi cấu trúc bảng trong thời gian chạy (runtime):

| Vai trò (Role) | Phạm vi sử dụng | Quyền hạn được cấp (Grants) | Hạn chế nghiêm ngặt (Denials) |
| :--- | :--- | :--- | :--- |
| **`algovisual_migrator`** | Quản trị lược đồ, chạy công cụ Migration CLI, chuẩn bị schema cô lập cho kiểm thử tích hợp | Sở hữu cơ sở dữ liệu `algovisual`; Toàn quyền DDL (`CREATE`, `ALTER`, `DROP` trong schema quản lý); Quyền đọc/ghi bảng lịch sử di chuyển `migration_history`. | Không sử dụng làm tài khoản chạy ứng dụng máy chủ (runtime). |
| **`algovisual_app`** | Tiến trình máy chủ AlgoVisual (`ServerApp`), phục vụ các kết nối client | Chỉ được cấp quyền DML tối thiểu (`SELECT`, `INSERT`, `UPDATE`, `DELETE`) trên 4 bảng nghiệp vụ: `users`, `datasets`, `dataset_load_events`, `idempotency_records`. | **TUYỆT ĐỐI KHÔNG CÓ QUYỀN DDL**; Không có quyền ghi vào `migration_history`; Không có quyền can thiệp vào các bảng hệ thống hoặc schema khác. |

> [!IMPORTANT]
> **Không bao giờ chạy Server Runtime bằng tài khoản Migrator hoặc Superuser (`postgres`).**
> Cấu hình máy chủ phải trỏ tới `algovisual_app`. Bất kỳ nỗ lực thực thi DDL nào từ tài khoản `algovisual_app` sẽ bị PostgreSQL từ chối với lỗi quyền hạn `42501` (`insufficient_privilege`).

---

### 2. CẤU HÌNH LIÊN KẾT CƠ SỞ DỮ LIỆU & TIMEOUTS (CONFIGURATION)

Hệ thống sử dụng các tệp cấu hình Java Properties chuẩn. Mật khẩu được đọc an toàn qua `DatabaseConfig` và **tuyệt đối không bao giờ được ghi ra log hoặc hiển thị trong `toString()`**.

#### Phiên bản Thư viện Pinned:
- **JDBC Driver**: `org.postgresql:postgresql:42.7.12` (Bản vá bảo mật chính thức & giới hạn CPU SCRAM, tương thích Java 17 và PostgreSQL 18).
- **Connection Pool**: `com.zaxxer:HikariCP:5.1.0` (Giới hạn tài nguyên chặt chẽ, tối đa 4 kết nối runtime, 3 kết nối test).

#### Các giá trị Timeouts bắt buộc (Finite Timeouts):
| Tham số | Giá trị Runtime App | Giá trị Migration DDL | Mục đích |
| :--- | :--- | :--- | :--- |
| `connectTimeout` | 5 giây (`5s`) | 5 giây (`5s`) | Ngăn chặn treo khi TCP kết nối tới PostgreSQL bị gián đoạn |
| `socketTimeout` | 30 giây (`30s`) | 60 giây (`60s`) | Giới hạn thời gian chờ phản hồi TCP socket mức driver |
| `statement_timeout` | 10 giây (`10000ms`) | 60 giây (`60000ms`) | Ngăn câu lệnh SQL chạy vô tận hoặc chiếm dụng kết nối |
| `lock_timeout` | 5 giây (`5000ms`) | 10 giây (`10000ms`) | Giới hạn thời gian chờ đợi hàng hoặc khóa bảng / advisory lock |
| `connectionTimeout` | 5 giây (`5000ms`) | 5 giây (`5000ms`) | Giới hạn thời gian HikariCP mượn kết nối từ pool |

#### Safe Connection Factory (`DatabaseConfig.createConnection`):
- Toàn bộ kết nối trực tiếp tạo bởi công cụ di chuyển (bao gồm `MigrationCli`) đều thông qua `config.createConnection()`.
- Phương thức này thiết lập cấu hình đầy đủ qua JDBC Properties: `connectTimeout`, `socketTimeout`, `options` (`-c statement_timeout=... -c lock_timeout=...`), và `ApplicationName`.
- Mật khẩu dạng `char[]` được chuyển đổi thành chuỗi tạm thời và **xóa sạch ngay lập tức (`Arrays.fill(pass, '\0')`) trong khối `finally`** ngay cả khi việc kết nối gặp lỗi. Tuyệt đối không đưa mật khẩu vào URL, log hay argv.

#### A. Cấu hình Runtime Server: `config/server.properties`
*(Tệp này được Git bỏ qua hoàn toàn — xem mẫu tại `config/server.properties.example`)*:
```properties
# PostgreSQL Runtime Settings (algovisual_app)
db.host=127.0.0.1
db.port=5432
db.name=algovisual
db.user=algovisual_app
db.password=REPLACE_WITH_APP_PASSWORD

# Bounded Connection Pool Settings (HikariCP)
db.pool.min_idle=2
db.pool.max_size=4
db.pool.connection_timeout_ms=5000
db.pool.idle_timeout_ms=600000
db.pool.max_lifetime_ms=1800000
```

#### B. Cấu hình Migration DDL: `config/migration.properties`
*(Tệp này được Git bỏ qua hoàn toàn — xem mẫu tại `config/migration.properties.example`)*:
```properties
# PostgreSQL Migration Tool Settings (algovisual_migrator)
db.host=127.0.0.1
db.port=5432
db.name=algovisual
db.user=algovisual_migrator
db.password=REPLACE_WITH_MIGRATOR_PASSWORD
```

---

### 3. CẤU TRÚC LƯỢC ĐỒ DỮ LIỆU & RÀNG BUỘC (SCHEMA & CONSTRAINTS)

Phiên bản lược đồ khởi tạo `V1__initial_schema.sql` định nghĩa 4 bảng dữ liệu nghiệp vụ chuẩn hóa:

```mermaid
erDiagram
    users ||--o{ datasets : "owns"
    users ||--o{ dataset_load_events : "loads"
    users ||--o{ idempotency_records : "executes"
    datasets ||--o{ dataset_load_events : "referenced_by"

    users {
        uuid id PK
        varchar username UK "ASCII lowercase, 3-32 chars"
        varchar email UK "RFC 5322 compatible"
        varchar password_hash "PBKDF2/Argon2 digest only"
        varchar password_salt "Hex salt"
        varchar full_name "Display name"
        varchar gender "MALE, FEMALE, OTHER"
        timestamptz created_at
        timestamptz updated_at
    }

    datasets {
        uuid id PK
        uuid owner_id FK "NULL = System Seed (Readonly)"
        varchar name "Dataset title"
        varchar type "GRAPH, CPU"
        varchar visibility "PUBLIC, PRIVATE"
        jsonb data "Canonical algorithm payload"
        jsonb metadata "Extra properties"
        bigint load_count ">= 0"
        bigint version "Optimistic lock version >= 1"
        timestamptz created_at
        timestamptz updated_at
    }

    dataset_load_events {
        uuid id PK
        uuid dataset_id FK
        uuid user_id FK
        varchar idempotency_key "64 chars"
        timestamptz loaded_at
    }

    idempotency_records {
        uuid id PK
        uuid user_id FK
        varchar operation "DATASET_LOAD, DATASET_CREATE, DATASET_UPDATE"
        varchar idempotency_key "64 chars"
        varchar payload_digest "SHA-256 canonical hash 64 chars"
        jsonb response_payload "Cached DTO snapshot"
        varchar status_code "OK"
        timestamptz created_at
        timestamptz expires_at "24h TTL"
    }
```

#### Các ràng buộc toàn vẹn quan trọng (Key Invariants):
1. **Username không phân biệt chữ hoa/thường (`ASCII lower unique`)**: Ràng buộc duy nhất trên `LOWER(username)`.
2. **Loại Dataset bất biến (`type immutable`)**: Không cho phép sửa đổi `type` (`GRAPH` hoặc `CPU`) sau khi tạo.
3. **Khóa lạc quan (`Optimistic Locking`)**: Bảng `datasets` sử dụng trường `version INT NOT NULL`. Cập nhật kiểm tra nguyên tử `WHERE id = ? AND version = ?` và ném `RepositoryConflictException` khi có xung đột.
4. **Dataset hệ thống bất biến (Seed datasets)**: Khi `owner_id IS NULL`, dataset là tài nguyên chung chỉ đọc. Mọi thao tác chỉnh sửa hoặc xóa đều bị chặn với `RepositoryForbiddenException`.
5. **Dữ liệu JSONB chuẩn hóa (`Canonical Storage`)**: Cột `canonical_data` và `config_metadata` được lưu dưới dạng `JSONB` nguyên bản.
6. **Thời hạn Idempotency 24h (`24h TTL`)**: Bản ghi hết hạn bị từ chối tái sử dụng ngay khi tra cứu (`RepositoryConflictException`), yêu cầu sinh khóa mới.
7. **Bảo toàn dữ liệu người dùng khi dọn dẹp**: Tác vụ dọn dẹp `cleanupExpired` chỉ xóa các bản ghi `idempotency_records` quá hạn, **hoàn toàn không bao giờ chạm tới bảng `datasets`**.

---

### 4. CƠ CHẾ KHÓA GIAO DỊCH (TRANSACTION ADVISORY LOCKS & IDEMPOTENCY)

Để giải quyết triệt để xung đột chạy đua (race condition) khi 2 luồng đồng thời gửi yêu cầu đầu tiên với cùng một idempotency key:
- **Tuần tự hóa trước tra cứu**: Trước bất kỳ thao tác tra cứu hay đột biến nào, tiến trình thực thi câu lệnh PostgreSQL:
  ```sql
  SELECT pg_advisory_xact_lock(?)
  ```
  trong đó tham số khóa là mã băm nguyên tử 64-bit tính từ `hash(userId, operation, idempotencyKey)`.
- **Khóa tự động giải phóng khi kết thúc giao dịch**: `pg_advisory_xact_lock` gắn liền với vòng đời của giao dịch (`COMMIT` hoặc `ROLLBACK`), hoàn toàn không bị rò rỉ khóa nếu có sự cố.
- **Xử lý yêu cầu đồng thời**:
  - Luồng thắng cuộc (đến trước) giành khóa, nhận thấy bản ghi chưa tồn tại, thực thi tạo/nạp dataset, ghi nhận idempotency record và commit.
  - Luồng thứ hai (đến sau) chờ khóa, khi khóa được giải phóng và giao dịch bắt đầu, nó lập tức đọc thấy bản ghi đã commit của luồng thứ nhất và trả về bản chụp gốc (chỉ số `usage_count` hoặc `version` giữ nguyên, không gây lỗi trùng lặp `23505`).
- **Phát hiện xung đột tải trọng**: Nếu cùng một khóa nhưng tải trọng (`payload_digest`) hoặc `datasetId` khác nhau, hệ thống lập tức ném lỗi `RepositoryConflictException`.
- **Xác thực quyền truy cập hiện tại**: Khi phát lại kết quả từ bộ nhớ đệm (cached replay), hệ thống kiểm tra lại trạng thái thực tế của dataset:
  - Nếu dataset đã bị xóa $\to$ ném `RepositoryNotFoundException`.
  - Nếu dataset bị chuyển sang `PRIVATE` bởi người sở hữu $\to$ ném `RepositoryForbiddenException`.
- **Thất bại an toàn khi cache bị hỏng**: Nếu dữ liệu JSON trong cache bị thiếu trường bắt buộc (`createdAt`, `updatedAt`, `id`), hàm giải mã ném `IllegalStateException` (fail-closed), tuyệt đối không tự ý rơi về đọc dòng hiện tại trong cơ sở dữ liệu.

---

### 5. CÔNG CỤ DI CHUYỂN LƯỢC ĐỒ (MIGRATION CLI & ENGINE)

`DatabaseMigrator` hỗ trợ quản trị lược đồ giao dịch và bảo toàn dữ liệu:
- **Bảo vệ giao dịch người gọi (Caller-Owned Transaction Protection)**: `DatabaseMigrator` lập tức từ chối thực thi và ném `SQLException` nếu kết nối được truyền vào đang có transaction mở (`!conn.getAutoCommit()`). Điều này ngăn ngừa việc migration vô tình commit hoặc can thiệp vào công việc đang dở dang của người gọi.
- **Ngữ cảnh Timeout hữu hạn (`TimeoutContext`)**: Khi thực thi migration trên các kết nối trực tiếp, `DatabaseMigrator` tự động áp dụng `statement_timeout = 60000ms` và `lock_timeout = 10000ms` nếu kết nối chưa có giới hạn hữu hạn, đồng thời khôi phục trạng thái ban đầu của kết nối sau khi hoàn tất.
- **Advisory Lock (`pg_advisory_lock(0x416C676F5669734CL)`)**: Tuần tự hóa các tiến trình di chuyển, chống chạy đồng thời.
- **SHA-256 Checksum Validation**: Kiểm tra tính toàn vẹn của mã nguồn SQL. Nếu phát hiện sai lệch (checksum drift), hệ thống dừng lại ngay lập tức.
- **Trạng thái Dirty (Giao dịch thất bại)**: Nếu script gặp lỗi cú pháp hoặc runtime, toàn bộ thay đổi DDL được rollback trong giao dịch, và bản ghi được đánh dấu `success = false` (DIRTY) để ngăn chặn các lần chạy tiếp theo.
- **Phát hiện bảng nghiệp vụ tồn tại từ trước (`checkUnexpectedExistingTables`)**: Nếu schema chưa có lịch sử migration nhưng đã có sẵn các bảng `users`, `datasets`, công cụ từ chối áp dụng V1 để tránh ghi đè dữ liệu không quản lý.
- **Cấp quyền DML tự động**: Sau khi hoàn thành migration, tự động cấp quyền `SELECT, INSERT, UPDATE, DELETE` trên các bảng nghiệp vụ cho role `algovisual_app`.

#### A. Xem trạng thái Migration (`status`)
```cmd
.\scripts\migrate.bat status
```
hoặc:
```powershell
.\scripts\migrate.ps1 -Command status
```

#### B. Thực thi di chuyển lược đồ (`migrate`)
```cmd
.\scripts\migrate.bat migrate
```
hoặc:
```powershell
.\scripts\migrate.ps1 -Command migrate
```

---

### 6. QUY TẮC MÃ HÓA CANONICAL JSON & SHA-256 DIGEST

Lớp `CanonicalPayloadDigest` chuẩn hóa dữ liệu JSON phục vụ tính toán mã băm an toàn:
- **Bộ nhớ đệm streaming có kiểm soát**: Đếm dung lượng UTF-8 trước khi ghi vào bộ đệm, dừng ngay lập tức nếu kích thước vượt quá giới hạn 2 MiB ($2\,097\,152\text{ bytes}$).
- **Giới hạn đệ quy**: Tối đa 64 tầng lồng nhau (`MAX_RECURSION_DEPTH = 64`), ngăn chặn tấn công tràn ngăn xếp (StackOverflow).
- **Kiểm tra độ dài số học trước khi cấp phát**:
  - Đối với số có scale dương lớn hơn độ chính xác (`scale >= precision`, ví dụ `1e-10000`), hệ thống tính toán chính xác số ký tự mở rộng phần thập phân và các số 0 dẫn đầu (`signLen + 2 + scale`) để kiểm tra ngân sách byte UTF-8 **TRƯỚC KHI** gọi `toPlainString()`.
  - Đối với số nguyên hoặc số có scale âm, độ dài được tính qua `signLen + precision + abs(scale)`.
  - Loại bỏ hoàn toàn nguy cơ cạn kiệt bộ nhớ RAM khi gặp các số cực lớn hoặc số mũ lớn trong tải trọng.
- **Từ chối ký tự UTF-16 lỗi**: Không chấp nhận các ký tự surrogate đơn lẻ (unpaired surrogate) để tránh va chạm mã băm.
- **Sắp xếp khóa Unicode điểm mã**: Sắp xếp các khóa của đối tượng theo thứ tự điểm mã Unicode (`codePointCompare`).
- **Mã băm chuẩn**: SHA-256 định dạng chuỗi 64 ký tự hex viết thường.

---

### 7. KIỂM THỬ TÍCH HỢP POSTGRESQL THỰC TẾ (INTEGRATION TESTING GATE)

Kiểm thử tích hợp giao tiếp trực tiếp với cơ sở dữ liệu PostgreSQL cục bộ tại `127.0.0.1:5432`, thực thi toàn bộ **33 kịch bản kiểm thử tích hợp**:
- `PostgresIntegrationTest`: 27 bài kiểm tra bao quát toàn bộ nghiệp vụ (Users, Datasets, CRUD, Optimistic Lock, JSONB, Migrator Checksum Drift, Rollback, Advisory Lock, Concurrency CREATE/UPDATE, TTL Expiration, Replay Access Denial, Strict Cache Snapshot Corruption Fail-Closed, Held Advisory Lock Finite Deadline).
- `OwnerPersistenceIntegrationTest`: 4 bài kiểm tra độc lập do Owner thiết lập (Caller-Owned Open Transaction Rejection, Replay Timestamps Preservation, Simultaneous Load Lock Race, Expired Record Conflict).
- `OwnerDigestLimitsTest`: 2 bài kiểm tra giới hạn chuẩn hóa tải trọng và độ chính xác số học lớn.

#### Quy trình cô lập an toàn tuyệt đối:
1. Mỗi lượt chạy kiểm thử tạo một schema tạm thời ngẫu nhiên độc lập: `test_schema_<uuid>` hoặc `owner_be05_<uuid>` do `algovisual_migrator` sở hữu.
2. Áp dụng toàn bộ migration vào schema tạm thời và cấp quyền DML cho `algovisual_app`.
3. Khởi tạo connection pool `DatabaseConnectionPool` (giới hạn tối đa 3 kết nối) kết nối dưới quyền `algovisual_app`.
4. Khi kết thúc suite, dọn dẹp **DUY NHẤT** schema tạm thời vừa tạo (`DROP SCHEMA <test_schema> CASCADE`). **Tuyệt đối không bao giờ chạm vào schema `public` hay dữ liệu sản phẩm.**

#### Lệnh thực thi kiểm thử tích hợp:
```cmd
.\scripts\run_integration_tests.bat
```
hoặc:
```powershell
.\scripts\run_integration_tests.ps1
```
hoặc qua Maven:
```powershell
.\mvnw.cmd test "-Dtest=PostgresIntegrationTest,OwnerPersistenceIntegrationTest,OwnerDigestLimitsTest" "-Dsurefire.failIfNoSpecifiedTests=false" -pl server -am
```
*Kết quả xác nhận: 33/33 bài kiểm tra PASS 100%, 0 lỗi, 0 thất bại, 0 bỏ qua.*

---

### 8. XỬ LÝ LỖI & PHÂN LOẠI SQLSTATE AN TOÀN

Lớp `SqlStateClassifier` ánh xạ an toàn các mã lỗi PostgreSQL (`SQLState`) sang mã lỗi giao thức nội bộ mà không làm rò rỉ câu truy vấn SQL hay tham số người dùng:
- `23505` (unique_violation) $\to$ `ErrorCode.CONFLICT`
- `23503` (foreign_key_violation) $\to$ `ErrorCode.NOT_FOUND`
- `42501` (insufficient_privilege) $\to$ `ErrorCode.FORBIDDEN`
- `57014` (query_canceled) / `57P01` $\to$ `ErrorCode.CANCELLED`
- `08000` - `08006` (connection_exception) $\to$ `ErrorCode.INTERNAL_ERROR`
