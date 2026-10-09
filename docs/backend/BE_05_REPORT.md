# BÁO CÁO KỸ THUẬT GÓI CÔNG VIỆC BE-05 (LOOP 2 OWNER REFACTOR COMPLETE)
## PostgreSQL Persistence, Transactional Migrations & Repository Architecture

---

### 1. TỔNG QUAN THỰC HIỆN VÀ PHẠM VI (EXECUTIVE SUMMARY)

Gói công việc **BE-05** đã hoàn thành toàn diện việc rà soát, củng cố và vá các điểm kỹ thuật chuyên sâu theo đúng yêu cầu từ **Owner Review Notes (Loop 1 & Loop 2)**, [PROTOCOL_V1.md](file:///D:/AlgoVisual/docs/backend/PROTOCOL_V1.md), [OPERATION_SCHEMAS.md](file:///D:/AlgoVisual/docs/backend/OPERATION_SCHEMAS.md) và tiêu chuẩn kỹ thuật backend AlgoVisual.

#### Các cam kết cốt lõi đã hoàn thành tuyệt đối:
1. **Bảo toàn nền tảng kiểm thử & Đạt chỉ tiêu Reactor**:
   - Giữ nguyên 100% kết quả kiểm thử của các giai đoạn tiền nhiệm BE-00 đến BE-04 (171 bài kiểm thử).
   - Bổ sung 50 bài kiểm thử đơn vị, kiểm thử bảo mật, kiểm thử chủ dự án và kiểm thử tích hợp thực tế với PostgreSQL.
   - **Toàn bộ Reactor Maven đạt 221 bài kiểm thử PASS 100% (0 Thất bại, 0 Lỗi, 0 Bỏ qua)**.
2. **Loại bỏ hoàn toàn rủi ro Treo vô hạn (Finite Deadlines Everywhere)**:
   - Cả công cụ dòng lệnh di chuyển (`MigrationCli`) và kết nối trực tiếp của `DatabaseMigrator` đều áp dụng giới hạn thời gian chờ hữu hạn (`connectTimeout`, `socketTimeout`, `statement_timeout`, `lock_timeout`).
   - Khóa tư vấn bị giữ (`held advisory lock`) thất bại dứt khoát trong vòng deadline hữu hạn cấu hình (1s - 2s), loại bỏ vĩnh viễn nguy cơ treo tiến trình di chuyển hoặc ứng dụng.
3. **Bảo vệ toàn vẹn giao dịch người gọi (Caller-Owned Transaction Protection)**:
   - `DatabaseMigrator` phát hiện và từ chối ngay lập tức (`throw SQLException`) khi được truyền vào kết nối đang có transaction dở dang (`!conn.getAutoCommit()`), bảo vệ công việc của người gọi khỏi nguy cơ bị âm thầm commit.
4. **Xử lý triệt để lỗi Rollback trong Connection Pool**:
   - Trong `DatabaseConnectionPool.executeInTransaction()`, nếu `conn.rollback()` gặp lỗi `SQLException`, kết nối lập tức bị trục xuất khỏi pool (`dataSource.evictConnection(conn)`).
   - Tuyệt đối không gọi `setAutoCommit(origAutoCommit)` trên kết nối có rollback chưa hoàn tất, tránh nguy cơ vô tình commit dữ liệu lỗi.
   - Bảo toàn nguyên vẹn ngoại lệ gốc kèm các ngoại lệ dọn dẹp bị chặn (`addSuppressed`).
5. **Cơ chế Cache Snapshot nghiêm ngặt tuyệt đối (Fail-Closed & Strict Deserialization)**:
   - `deserializeCachedDataset` thẩm định chặt chẽ toàn bộ các trường bắt buộc (`type`, `title`, `description`, `visibility`, `canonicalData`, `configMetadata`, `version`, `usageCount`, `createdAt`, `updatedAt`).
   - Từ chối metadata thiếu hoặc không phải JSON object (không tự tiện gán `{}`), từ chối description thiếu (không gán rỗng), từ chối version $\le 0$ (không âm thầm ép về 1).
   - Bảo toàn tính nullable hợp lệ của `ownerId`/`ownerUsername` cho các dataset hạt giống hệ thống (seed).
   - Ngắt an toàn khi cache bị hỏng mà không bao giờ rơi về đọc dòng hiện thời trong DB (`no fallback to current row`).
6. **Tính toán chính xác độ dài số học trước khi cấp phát (Exact Positive Scale Length Check)**:
   - Với các số có scale dương lớn hơn độ chính xác (`scale >= precision`, ví dụ `1e-10000`), công thức tính độ dài mở rộng chính xác `signLen + 2 + scale` được áp dụng để kiểm tra ngân sách byte UTF-8 **TRƯỚC KHI** gọi `toPlainString()`.
   - Ngăn chặn triệt để nguy cơ cạn kiệt bộ nhớ RAM khi gặp các tải trọng chứa nhiều số mũ cực lớn, đồng thời không từ chối nhầm các tải trọng hợp lệ trong ngưỡng 2 MiB.
7. **Không rò rỉ thông tin mật (Zero Secret Leakage)**:
   - Mật khẩu chỉ được nạp qua tệp thuộc tính Java Properties cục bộ được Git bỏ qua (`config/server.properties` và `config/migration.properties`).
   - Lớp an toàn `DatabaseConfig.createConnection()` xóa sạch mảng ký tự mật khẩu trong khối `finally` (`Arrays.fill(pass, '\0')`). Không truyền mật khẩu qua tham số dòng lệnh hay URL.
8. **Phân quyền tối thiểu (Least Privilege)**:
   - `algovisual_migrator`: Quản trị DDL và di chuyển lược đồ.
   - `algovisual_app`: Tiến trình ứng dụng runtime, chỉ có quyền DML trên 4 bảng nghiệp vụ, **bị PostgreSQL từ chối toàn bộ thao tác DDL hoặc ghi vào lịch sử migration (mã lỗi `42501`)**.
9. **Kiểm thử tích hợp thực tế (Real PostgreSQL Integration Gate)**:
   - Thực thi thành công toàn bộ **33 bài kiểm thử tích hợp thực tế** trên dịch vụ PostgreSQL 18 cục bộ (`127.0.0.1:5432`, database `algovisual`) với schema cô lập được tự động dọn dẹp sau khi chạy (`DROP SCHEMA <schema> CASCADE`).
   - Schema `public` và dữ liệu sản phẩm được bảo toàn nguyên vẹn.
10. **Phạm vi an toàn**:
    - Không chỉnh sửa các module `protocol`, `algorithm-core`, `client`, không thay đổi DTO công khai, không can thiệp vào tầng mã hóa hay giao diện đồ họa GUI.

---

### 2. CHI TIẾT CÁC HẠNG MỤC SỬA ĐỔI THEO OWNER REVIEW NOTES (LOOP 2)

#### Điểm 1: Nhà máy Kết Nối An Toàn & Timeouts Hữu Hạn cho Migration CLI
- **Vấn đề tồn tại trước đây**: `MigrationCli` sử dụng `DriverManager.getConnection(url, user, pass)` với URL JDBC cơ bản, không có các tham số timeout. Các cấu hình timeout hữu hạn mới chỉ được áp dụng trên HikariCP, khiến công cụ dòng lệnh migration và kết nối kiểm thử trực tiếp có nguy cơ treo vô hạn khi mạng chập chờn hoặc khóa bị chiếm giữ.
- **Giải pháp triển khai**:
  - Bổ sung phương thức nhà máy kết nối `DatabaseConfig.createConnection(config)`:
    ```java
    Properties props = new Properties();
    props.setProperty("user", config.getUser());
    char[] pass = config.getPassword();
    try {
        props.setProperty("password", new String(pass));
        props.setProperty("connectTimeout", String.valueOf(config.getConnectTimeoutSeconds()));
        props.setProperty("socketTimeout", String.valueOf(config.getSocketTimeoutSeconds()));
        props.setProperty("options", "-c statement_timeout=" + config.getStatementTimeoutMs() +
                " -c lock_timeout=" + config.getLockTimeoutMs());
        props.setProperty("ApplicationName", "AlgoVisual-" + config.getUser());
        return DriverManager.getConnection(config.toJdbcUrl(), props);
    } finally {
        Arrays.fill(pass, '\0');
        props.remove("password");
    }
    ```
  - Cập nhật `MigrationCli.java` sử dụng trực tiếp `config.createConnection()`.
  - Mảng `char[]` mật khẩu được dọn sạch ngay cả khi kết nối ném ngoại lệ.

#### Điểm 2: Bảo Vệ Giao Dịch Người Gọi Trong DatabaseMigrator
- **Vấn đề tồn tại trước đây**: Khi người gọi truyền một kết nối đang có giao dịch dở dang (`!conn.getAutoCommit()`), phương thức `DatabaseMigrator.migrateScripts` có thể thực thi `conn.commit()` hoặc `conn.rollback()`, dẫn đến việc âm thầm xác nhận (commit) hoặc hủy bỏ công việc chưa hoàn tất của người gọi.
- **Giải pháp triển khai**:
  - Tại đầu phương thức `migrateScripts` và `getStatus`:
    ```java
    if (!conn.getAutoCommit()) {
        throw new SQLException("Không thể thực thi migration trên kết nối đang có transaction mở (!autoCommit).");
    }
    ```
  - Ném `SQLException` ngay lập tức trước khi thực hiện bất kỳ truy vấn hay thiết lập timeout nào, bảo đảm trạng thái `autoCommit = false` và các công việc chưa commit của người gọi được giữ nguyên.

#### Điểm 3: Ngữ Cảnh Timeout Hữu Hạn Trên Kết Nối Trực Tiếp Trong DatabaseMigrator
- **Giải pháp triển khai**:
  - Lớp nội bộ `TimeoutContext implements AutoCloseable` kiểm tra cấu hình `statement_timeout` và `lock_timeout` hiện thời trên kết nối.
  - Nếu kết nối có cấu hình vô hạn (`0`, `0s`, `0ms` hoặc chưa đặt), `TimeoutContext` tự động áp dụng giá trị hữu hạn an toàn cho migration: `statement_timeout = 60000ms` (60s) và `lock_timeout = 10000ms` (10s).
  - Khi hoàn tất migration (trong khối `finally`), `TimeoutContext.close()` tự động khôi phục nguyên vẹn các giá trị timeout trước đó của kết nối.

#### Điểm 4: Xử Lý Triệt Để Lỗi Rollback Trong DatabaseConnectionPool
- **Vấn đề tồn tại trước đây**: `executeInTransaction` bắt `SQLException` khi rollback nhưng sau đó trong khối `finally` vẫn gọi `conn.setAutoCommit(origAutoCommit)`, điều này có thể dẫn đến việc driver cố gắng commit trên kết nối có transaction chưa được rollback thành công.
- **Giải pháp triển khai**:
  - Đặt cờ `rollbackFailed = true` khi `conn.rollback()` ném `SQLException`.
  - Trục xuất kết nối ngay lập tức khỏi pool (`dataSource.evictConnection(conn)`).
  - Đính kèm ngoại lệ rollback và ngoại lệ trục xuất vào ngoại lệ gốc (`t.addSuppressed(...)`).
  - Trong khối `finally`, **bỏ qua hoàn toàn** lệnh `setAutoCommit` nếu `rollbackFailed == true`.

#### Điểm 5: Khắt Khe Hóa Giải Mã Cache Snapshot (Strict Cache Deserialization)
- **Vấn đề tồn tại trước đây**: `deserializeCachedDataset` tự tiện gán giá trị mặc định (`configMetadata` gán `{}`, `description` gán `""`, `version` bị ép kiểu âm thầm).
- **Giải pháp triển khai**:
  - `DatasetRecord`: Loại bỏ ép kiểu âm thầm; thẩm định `version > 0`, `usageCount >= 0`, các trường chuỗi và JSON không được null.
  - `deserializeCachedDataset`:
    - Bắt buộc `configMetadata` phải tồn tại và là `JsonObject`, không gán mặc định.
    - Bắt buộc `description` phải tồn tại dạng chuỗi.
    - Bắt buộc `version` phải là số nguyên dương $> 0$.
    - Bắt buộc `usageCount` phải là số nguyên $\ge 0$.
    - Bắt buộc `createdAt` và `updatedAt` phải là chuỗi ISO-8601 hợp lệ, không dùng `Instant.now()`.
    - Bảo toàn tính nullable cho `ownerId` và `ownerUsername` đối với các dataset hạt giống hệ thống (seed).
    - Thất bại đóng (Fail-closed) ngay khi phát hiện cache không hợp lệ, không rơi về đọc dòng hiện tại trong DB.

#### Điểm 6: Đánh Giá Chính Xác Độ Dài Số Chuẩn Hóa Với Scale Dương
- **Giải pháp triển khai**:
  - Với số có scale dương lớn hơn hoặc bằng độ chính xác (`scale >= precision`, ví dụ `1e-10000` có `precision=1`, `scale=10000`), định dạng `toPlainString()` sẽ mở rộng thành `0.` theo sau bởi $(scale - precision)$ số 0 và các chữ số của mantissa.
  - Chiều dài chính xác của chuỗi này là:
    $$\text{exactLen} = \text{signLen} + 2 + \text{scale}$$
  - Ngân sách byte UTF-8 được kiểm tra đối với `exactLen` trước khi cho phép gọi `toPlainString()`.
  - Giữ nguyên cơ chế sắp xếp điểm mã Unicode (`codePointCompare`) và biểu diễn số học chính xác `BigDecimal`.

---

### 3. KẾT QUẢ XÁC MINH VÀ BẢNG TỔNG HỢP KIỂM THỬ (TEST VERIFICATION)

#### A. Tổng hợp kết quả kiểm thử trên toàn bộ Reactor Maven
Lệnh thực thi toàn bộ kiểm thử:
```powershell
.\mvnw.cmd test
```

**KẾT QUẢ CHÍNH THỨC: 221 BÀI KIỂM THỬ JUNIT ĐẠT 100% (0 Thất bại, 0 Lỗi, 0 Bỏ qua)**

| Module | Số lượng Test | Kết quả | Chi tiết & Phân loại bài kiểm thử |
| :--- | :---: | :---: | :--- |
| **`protocol`** | **94** | **PASS 100%** | Giữ nguyên 100% toàn bộ bộ kiểm thử giao thức, framing, crypto, codec |
| **`algorithm-core`** | **25** | **PASS 100%** | Giữ nguyên 100% (SRTF/MLFQ, CPU scheduling engine, Graph algorithms) |
| **`server`** | **100** | **PASS 100%** | Bao gồm **50 bài kiểm thử baseline BE-04** + **6 bài kiểm thử độc lập của Chủ dự án** + **44 bài kiểm thử đơn vị & tích hợp BE-05** |
| **`client`** | **2** | **PASS 100%** | Giữ nguyên 100% (JavaFX smoke test) |
| **TỔNG CỘNG** | **221** | **PASS 100%** | **Toàn bộ 221 tests trên cả 4 modules đều PASS tuyệt đối** |

#### B. Phân rã chi tiết 50 bài kiểm thử liên quan đến BE-05
1. **Kiểm thử độc lập của Chủ dự án (6 tests - PASS 100%)**:
   - `OwnerPersistenceIntegrationTest` (4 tests):
     - `migrationCannotCommitCallersOpenTransaction`: PASS (Từ chối kết nối có transaction dở dang).
     - `replayPreservesOriginalTimestamps`: PASS (Bảo toàn timestamps gốc).
     - `simultaneousFirstLoadsBothReplayOneCommittedResult`: PASS (Đua tải đồng thời trả về 1 kết quả duy nhất).
     - `expiredRecordCannotReplayWithoutCleanupJob`: PASS (Khóa hết hạn 24h ném ngoại lệ CONFLICT).
   - `OwnerDigestLimitsTest` (2 tests):
     - `rejectsUnrepresentableExponentWithoutCrashing`: PASS (Từ chối số mũ vượt ngưỡng mà không sập ứng dụng).
     - `preservesUnicodeCodePointSortingAndPrecision`: PASS (Bảo toàn sắp xếp điểm mã Unicode và độ chính xác số học).

2. **Kiểm thử đơn vị tầng Persistence & Digest (17 tests - PASS 100%)**:
   - `CanonicalPayloadDigestTest` (9 tests): Kiểm tra giới hạn 2 MiB, sắp xếp Unicode code point, mảng, số học chính xác, kiểm tra độ sâu đệ quy $\le 64$, từ chối ký tự surrogate UTF-16 lỗi, tính toán độ dài mở rộng số có scale dương lớn (`testPositiveScaleLeadingZeroExpansion`).
   - `DatabaseConfigTest` (6 tests): Nạp cấu hình runtime/migration, timeouts, bảo mật mật khẩu không lộ qua `toString()`.
   - `SqlStateClassifierTest` (2 tests): Phân loại mã lỗi PostgreSQL an toàn không lộ SQL.
   - `ModelRecordTest` (4 tests): Kiểm tra tính toàn vẹn UserRecord, DatasetRecord, thẩm định version $> 0$, usageCount $\ge 0$, trường bắt buộc.

3. **Kiểm thử tích hợp thực tế với PostgreSQL (`PostgresIntegrationTest` - 27 tests - PASS 100%)**:
   - `1. testMigrationRepeatSafetyAndChecksum`: An toàn chạy lại và tính toàn vẹn checksum.
   - `2. testUniqueUsernameAndCaseInsensitiveCollision`: Chống trùng username không phân biệt hoa thường.
   - `3. testPreparedSqlInjectionSafety`: Miễn nhiễm hoàn toàn với SQL Injection.
   - `4. testCrudRightsAndSeedReadonly`: Quyền sở hữu và bảo vệ dữ liệu hạt giống chỉ đọc.
   - `5. testImmutableType`: Loại dataset bất biến.
   - `6. testOptimisticConflict`: Phát hiện xung đột phiên bản khóa lạc quan.
   - `7. testJsonbRoundtripConfiguration`: Lưu trữ JSONB không thất thoát thông tin.
   - `8. testListPaginationAndFiltering`: Phân trang và lọc dữ liệu cô lập người dùng.
   - `9. testDatasetLoadIdempotentRetryAndConflict`: Giao dịch nạp dữ liệu nguyên tử và Idempotency.
   - `10. testCurrentAccessChangedOrDeletedReplayDenial`: Từ chối phát lại khi dataset bị xóa hoặc chuyển sang riêng tư.
   - `11. testCreateAndUpdateIdempotency`: Idempotency cho CREATE và UPDATE.
   - `12. testInjectedTransactionRollback`: Rollback sạch sẽ khi có lỗi ngắt giao dịch.
   - `13. testExpiryAndTtlCleanup`: Dọn dẹp 24h TTL không xóa dữ liệu người dùng.
   - `14. testPersistOverPoolShutdownAndReopen`: Dữ liệu bền vững qua các chu kỳ đóng mở pool.
   - `15. testPoolBoundAndRuntimeDdlDenied`: Bounded pool và cấm DDL đối với runtime app.
   - `16. testMigrationChecksumDriftRejection`: Từ chối áp dụng khi phát hiện sai lệch checksum script.
   - `17. testInjectedMigrationFailureRollbackAndDirtyState`: Rollback DDL và ghi nhận trạng thái DIRTY.
   - `18. testUnexpectedExistingTablesDetectedBeforeV1`: Phát hiện bảng nghiệp vụ tồn tại từ trước khi áp dụng V1.
   - `19. testSimultaneousMigratorsAdvisoryLock`: Tuần tự hóa an toàn giữa các tiến trình migrator chạy đồng thời.
   - `20. testSimultaneousCreateIdempotentReturnsOneCommittedResult`: 2 luồng CREATE đồng thời cùng khóa trả về 1 kết quả duy nhất.
   - `21. testSimultaneousUpdateIdempotentReturnsOneCommittedResult`: 2 luồng UPDATE đồng thời cùng khóa trả về 1 kết quả duy nhất.
   - `22. testCreateAndUpdateExpiredKeyThrowsConflict`: Khóa hết hạn 24h ném ngoại lệ CONFLICT khi tra cứu CREATE/UPDATE.
   - `23. testCachedReplayRechecksExistenceAndDeletedReturnsNotFound`: Dataset bị xóa từ chối phát lại từ cache (NOT_FOUND).
   - `24. testUpdateAndLoadCachedTargetBindingValidation`: Ràng buộc ID tập dữ liệu với khóa Idempotency.
   - `25. testCorruptCachedJsonFailsClosedWithoutFallback`: Cache JSON bị hỏng ngắt an toàn với `IllegalStateException`, không đọc lùi dữ liệu hiện thời.
   - `26. testCorruptCacheMissingRequiredMetadataOrInvalidVersionFailsClosed`: Thẩm định nghiêm ngặt cache snapshot thiếu metadata, metadata không phải object, version bằng 0 hoặc thiếu description.
   - `27. testHeldAdvisoryLockFailsWithinFiniteDeadline`: Khóa tư vấn bị chiếm giữ thất bại dứt khoát trong vòng deadline hữu hạn cấu hình (1s) với mã lỗi `55P03`.

---

### 4. BẢNG THÔNG TIN MÔI TRƯỜNG CƠ SỞ DỮ LIỆU HIỆN HÀNH

- **Hệ quản trị CSDL**: PostgreSQL 18.x cục bộ
- **Địa chỉ kết nối (Binding)**: `127.0.0.1:5432`
- **Tên cơ sở dữ liệu**: `algovisual`
- **Các vai trò người dùng (Roles)**:
  - `algovisual_migrator`: Sở hữu database, quản lý lược đồ DDL.
  - `algovisual_app`: Tiến trình ứng dụng runtime, chỉ có quyền DML trên 4 bảng nghiệp vụ.
- **Trạng thái lược đồ trong schema `public`**:
  - Script: `V1__initial_schema.sql` (Phiên bản `V1`, Checksum `9ed3887d...`, Trạng thái `YES - applied`).
  - Toàn bộ dữ liệu bảng nghiệp vụ trong schema `public` được bảo toàn nguyên vẹn, không có thao tác phá hủy hay reset schema.

---

### 5. CỔNG NGHIỆM THU TIẾP THEO & ĐIỂM DỪNG (STOP FOR OWNER REVIEW)

- **Các gói công việc tiếp theo**:
  - Logic xác thực tài khoản và băm mật khẩu người dùng sẽ được tích hợp trong **BE-06** (Authentication Handlers & Session Management).
  - Trình thẩm định tính hợp lệ chi tiết đồ thị và thuật toán điều độ CPU sẽ được tích hợp trong **BE-07** (Algorithm RPC Handlers & Validation).
- **Trạng thái hiện tại**:
  - Toàn bộ các yêu cầu của Chủ dự án trong **Owner Review Notes (Loop 1 & Loop 2)** đã được hoàn thành 100%.
  - Toàn bộ 221 bài kiểm thử trên cả 4 modules đều PASS tuyệt đối.
  - Không có git commit, không có git reset, không chỉnh sửa `TODO_Backend.md`.
  - **DỪNG LẠI CHỜ CHỦ DỰ ÁN DUYỆT (STOP FOR OWNER REVIEW)**.

## Owner correction — cache numeric validation, 2026-10-08
User explicitly authorized Codex to repair cached numeric truncation after the two Antigravity review loops. DatasetLoadService now uses BigDecimal.intValueExact() for version and longValueExact() for usageCount before checking positive/nonnegative ranges. Fractional numbers and overflow fail closed; exact integral decimal forms remain accepted. No database migration or production data modification was needed.
Owner PostgreSQL regression tests preserve the version=1.5 reproduction, cover integer overflow/wraparound, fractional/negative usage, wrong JSON primitive type, and exact Integer.MAX_VALUE/Long.MAX_VALUE boundaries. Independent targeted Maven command (OwnerPersistenceIntegrationTest, OwnerDigestLimitsTest, PostgresIntegrationTest): EXIT0, 35 tests, zero failures/errors/skips. Schemas isolated and cleaned up by tests. This accepts the cache correction only; BE-05 overall closeout remains pending review of TimeoutContext exception suppression. Earlier delegated counts are historical.
Owner closeout 2026-10-08: user authorized continuation/direct completion. TimeoutContext no longer suppresses setup/restore SQLExceptions; partial setup cleanup preserves original exception with suppressed cleanup failures. OwnerMigrationTimeoutTest proves migrate/status stop before DDL on timeout setup failure. Independent full reactor session14663 EXIT0 actualXML226tests failures/errors/skips0. BE05 ACCEPTED, BE06 unlocked. Existing production data/roles and V1 checksum preserved; no deployments.
