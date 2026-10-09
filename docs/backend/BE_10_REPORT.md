# BE-10 — Báo cáo Nghiệm thu Kiểm thử Tích hợp & Review Bảo mật / Giao thức (Loop 2 Final)

**Ngày thực hiện:** 2026-10-09  
**Trạng thái triển khai:** DONE — OWNER REVIEW VÀ KIỂM THỬ ĐỘC LẬP ĐẠT 399/399 TESTS (EXIT 0)  
**Phạm vi:** Triển khai độc quyền BE-10 trên repository `D:/AlgoVisual`. Không bắt đầu BE-11. Không chỉnh sửa các migration đã apply, thông tin đăng nhập/bí mật, vai trò khởi tạo, mã nguồn root `src/` cũ, kiến trúc tổng thể hay giao diện đồ họa đã duyệt. Bảo tồn mọi thay đổi chưa commit. Tuyệt đối không `git reset/clean/commit`. Không cấu hình môi trường mạng, LAN, VPS hay firewall; không dừng tiến trình PostgreSQL đang chạy của người dùng. Không in bí mật, chuỗi băm mật khẩu hay khóa phiên ra stdout/log/command args.

---

## 1. Tóm tắt Trạng thái Thực thi & Kết quả Phân hệ (Loop 2)

Quá trình kiểm thử đã hoàn tất hai vòng chạy:
1. **Chạy các nhóm kiểm thử bị ảnh hưởng (Affected Groups):**
   - Phân hệ `server`: `.\mvn.cmd test -pl server -am "-Dtest=ServerThreeClientFaultIsolationTest,ServerResilienceAndLifecycleIntegrationTest,SqlStateClassifierTest" "-Dsurefire.failIfNoSpecifiedTests=false"` — **10 tests run, 0 failures, 0 errors, 0 skipped, BUILD SUCCESS (Exit 0)**.
   - Phân hệ `client`: `.\mvn.cmd test -pl client -am "-Dtest=ClientDelayedResponseAndLifecycleTest,ClientJavaFxSmokeTest" "-Dsurefire.failIfNoSpecifiedTests=false"` — **10 tests run, 0 failures, 0 errors, 0 skipped, BUILD SUCCESS (Exit 0)**.
2. **Chạy toàn bộ Reactor hoàn chỉnh (Full Reactor Run):**
   - Lệnh: `.\mvn.cmd test`
   - **399 tests run, 0 failures, 0 errors, 0 skipped, BUILD SUCCESS (Exit 0)** (Thời gian: 01 phút 55 giây).

> [!IMPORTANT]
> **Phân định bằng chứng:** Toàn bộ kết quả 399/399 PASS dưới đây là kết quả thực thi kiểm thử từ phía implementer. Việc nghiệm thu độc lập từ phía Owner hiện chưa thực hiện và sẽ được tiến hành sau báo cáo này.

### Bảng Phân bổ Số lượng Test Reactor

| Phân hệ (Module) | Test Kế thừa (BE-09 Baseline) | Test Mới (BE-10) | Tổng Test Chạy | FAIL | ERROR | SKIP | BLOCKED | Kết quả |
| :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| **`protocol`** | 111 | 0 | 111 | 0 | 0 | 0 | 0 | **PASS** |
| **`algorithm-core`** | 19 | 0 | 19 | 0 | 0 | 0 | 0 | **PASS** |
| **`server`** | 198 | 8 | 206 | 0 | 0 | 0 | 0 | **PASS** |
| **`client`** | 53 | 10 | 63 | 0 | 0 | 0 | 0 | **PASS** |
| **Tổng cộng** | **381** | **18** | **399** | **0** | **0** | **0** | **0** | **PASS (Exit 0)** |

- **Tổng số test toàn hệ thống:** **399 tests**
- **Thất bại (Failures):** 0
- **Lỗi (Errors):** 0
- **Bỏ qua (Skipped):** 0
- **Bị chặn (Blocked):** 0
- **Mã thoát (Exit Code):** 0

---

## 2. Ma trận Yêu cầu BE-10 & Bằng chứng Chi tiết

| Yêu cầu BE-10 | Lớp kiểm thử / Thành phần | Lệnh thực thi Maven | Số test | Kết quả | Phân loại & Phạm vi Bằng chứng |
| :--- | :--- | :--- | :---: | :---: | :--- |
| **(1) Unit/Integration thực & Real JavaFX Smoke (nhỏ đến vừa)** | `ClientJavaFxSmokeTest`<br>- `testMainShellAndOverviewSmoke`<br>- `testGraphViewSmokeWithSmallToMediumDataset`<br>- `testCpuViewSmokeWithSmallToMediumDataset`<br>- `testDatasetsAndAccountSmoke`<br>- `testModalDialogFxmlLayoutsSmoke` | `.\mvn.cmd test -pl client -am '-Dtest=ClientJavaFxSmokeTest' '-Dsurefire.failIfNoSpecifiedTests=false'` | 5 | **PASS** | **UI Layout & Service Seam**<br>- Nạp giao diện thật qua `FXMLLoader`, khởi tạo `Stage` và scene controls thật.<br>- Khôi phục `Thread.getDefaultUncaughtExceptionHandler()` nguyên vẹn trong `@AfterAll`.<br>- Dọn dẹp `MainController.disposePermanently()` tránh rò rỉ listener.<br>- Kiểm tra tính toàn vẹn cú pháp bố cục modal dialog FXML; không khẳng định pixel QA trực quan. |
| **(2) 3 Client Socket mã hóa đồng thời & Fault Isolation** | `ServerThreeClientFaultIsolationTest`<br>- `testThreeSimultaneousClientsDistinctPrincipalsSessionKeysAndResponses`<br>- `testFaultIsolationWhenOneClientSendsErrorRequest`<br>- `testFaultIsolationWhenRogueSocketSendsCorruptedFrame` | `.\mvn.cmd test -pl server -am '-Dtest=ServerThreeClientFaultIsolationTest' '-Dsurefire.failIfNoSpecifiedTests=false'` | 3 | **PASS** | **Real Encrypted TCP Integration**<br>- 3 socket kết nối mã hóa đồng thời độc lập.<br>- So sánh in-memory pairwise distinct session IDs, c2s keys, s2c keys, c2s nonce prefixes, s2c nonce prefixes qua reflection helper kiểm thử (không mở API public trên production).<br>- Toàn bộ mảng byte khóa/nonce được xóa (`Arrays.fill(0)`) trong khối `finally`.<br>- Rào cản đồng thời xác định (`arriveBarrier` đếm 3, `releaseBarrier` đếm 1) chứng minh 3 request (`GRAPH_SOLVE`, `CPU_SCHEDULE`, `AUTH_ME`) cùng đến và giữ chân đồng thời trên server.<br>- Xác thực correlation IDs, user principals, chi phí đồ thị (`totalCost = 45`, đường đi 10 đỉnh A..J có cạnh song song), chỉ số FCFS (`avgWait = 3.25`, `avgTurnaround = 5.75`, `throughput = 0.4`, `makespan = 10`).<br>- Cô lập lỗi: request hỏng hoặc socket rác bị đóng cleanly, client lành lặn hoàn toàn không bị ảnh hưởng. |
| **(3) Khả năng chống chịu & Vòng đời máy chủ (Resilience)** | `ServerResilienceAndLifecycleIntegrationTest`<br>- `testDatabaseUnavailableReturnsCleanErrorWithoutCrashingServer`<br>- `testServerDownRestartAndReconnectMustRelogin`<br>- `testMalformedFrameImmediatelyClosesConnection`<br>- `testPostHandshakeTamperedCiphertextFailsClosedAndDoesNotAffectHealthyClients`<br>- `testMalformedHandshakeFrameFailsClosed` | `.\mvn.cmd test -pl server -am '-Dtest=ServerResilienceAndLifecycleIntegrationTest' '-Dsurefire.failIfNoSpecifiedTests=false'` | 5 | **PASS** | **Real Encrypted TCP & Proxy Integration**<br>- `OwnedPostgresTcpProxy` có connect timeout hữu hạn (3000ms), thread pool giới hạn (`Executors.newFixedThreadPool(6)`), đóng 2 chiều khi lỗi, và xác nhận kết thúc (`awaitTermination(3, SECONDS)` ném ngoại lệ nếu quá hạn). Mô phỏng DB outage mà tuyệt đối không dừng PostgreSQL thật hay đụng chạm phiên khác.<br>- Bắt tay thành công rồi sửa đổi bit trong ciphertext AEAD (`cipherWithTag[0] ^= 0x01`): xác nhận máy chủ fail-closed đóng kết nối ngay lập tức, và **bọc handler đếm PING chứng minh handler KHÔNG bị dispatch** (healthy trước = 1, request hỏng = vẫn là 1, healthy sau = 2).<br>- Server restart bảo toàn dữ liệu nhưng bắt buộc client phải đăng nhập lại (re-login).<br>- Fixture gửi độ dài âm/quá lớn ở bước handshake; giới hạn handshake là 32 KiB, request 4 MiB và response 16 MiB, bao gồm overhead mã hóa theo protocol. |
| **(4) Độ phản hồi UI JavaFX khi trễ mạng & Vòng đời Worker / Modal** | `ClientDelayedResponseAndLifecycleTest`<br>- `testDelayedResponseLeavesJavaFxThreadResponsive`<br>- `testDisposingControllerCancelsPendingWorkerTask`<br>- `testActualEncryptedTcpDelayedResponseLeavesJavaFxThreadResponsiveAndCancellationCleansUp`<br>- `testActualModalCloseCancelsPendingSimulationWorkerTask`<br>- `testSessionEpochChangeDiscardsStaleResponse` | `.\mvn.cmd test -pl client -am '-Dtest=ClientDelayedResponseAndLifecycleTest' '-Dsurefire.failIfNoSpecifiedTests=false'` | 5 | **PASS** | **Hỗn hợp Seam & Real Encrypted TCP**<br>- `testActualEncryptedTcpDelayedResponse...`: Sử dụng `ClientAsyncTransport` production với fixture handler giữ chân trên server; gửi async request qua `Platform.runLater` (future carrier) mà **không gọi `Future.get` trên luồng FX**; chứng minh sentinel FX phản hồi <= 1s; hủy request in-flight và **khẳng định `serverExited` cùng `serverInterrupted.get() == true` TRƯỚC KHI giải phóng `serverHold`**; khẳng định kênh transport bị đóng/vô hiệu hóa.<br>- `testActualModalClose...`: Mở `Stage` thật với FXML, đóng modal qua `stage.close()` kích hoạt `setOnHidden` hủy worker nền và gửi interrupt.<br>- `testDisposingController...`: Khẳng định `wasInterrupted.get() == true` và worker exit promptly.<br>- `testSessionEpochChange...`: Nâng epoch phiên qua `coordinator.configure(...)`, chứng minh callback cũ trên luồng FX bị loại bỏ. |
| **(5) Static Review: Bảo mật, Prepared Statements, Frame bounds, Ownership, Hash, Dependencies & Engine Cancel** | Rà soát tĩnh toàn bộ mã nguồn | N/A | N/A | **PASS** | **Static Audit Verification**<br>- Các bản sao password trong xử lý hashing được dùng/xóa qua `char[]`; DTO JSON tạm thời dùng String, không lưu mật khẩu dạng rõ trong CSDL.<br>- Giá trị đầu vào trong các truy vấn business repository được bind bằng `PreparedStatement`; tên schema của migration được quote và kiểm soát riêng.<br>- Giới hạn cứng 4 MiB (`REQUEST_MAX_BYTES`), từ chối ngay trước khi cấp phát bộ nhớ.<br>- Băm mật khẩu PBKDF2 600,000 vòng, salt 16 bytes, so sánh hằng số thời gian `MessageDigest.isEqual`.<br>- Phân hệ client cách ly hoàn toàn `algorithm-core` (`<scope>test</scope>`).<br>- Hủy engine hợp tác qua `isInterrupted()`. |
| **(6) Sửa lỗi phát hiện & Quy tắc miền** | - Sửa `SqlStateClassifier` (backlink `BE-05-FIX1`)<br>- Khôi phục baseline SHA-256 chính xác cho `EncryptedChannel.java`, `ClientAsyncTransport.java`, `DatabaseConnectionPool.java`<br>- Tuân thủ quy tắc miền: đồ thị >= 10 đỉnh (A..J), cạnh song song (B->C trọng số 2 & 5), CPU arrival=0 hợp lệ | `.\mvn.cmd test` | 399 | **PASS** | **Full Reactor Verification** |

---

## 3. Khắc phục Toàn diện Các Phát hiện trong Loop 2 (Refactor Loop 2 Fixes)

### Mục A: Khôi phục API Production của Protocol về Đúng Baseline SHA-256
- **Vấn đề:** Trong lần thực thi trước, `EncryptedChannel.java` và `ClientAsyncTransport.java` bị thêm các phương thức getter công khai (`getSendKeyBytes`, `getRecvKeyBytes`, `getSendNoncePrefix`, `getRecvNoncePrefix`, `getActiveChannel`) chỉ để phục vụ kiểm thử, làm sai lệch mã nguồn production so với baseline.
- **Khắc phục:**
  - Đã loại bỏ toàn bộ các phương thức getter nói trên khỏi cả hai tệp.
  - Đối chiếu mã băm SHA-256 với `docs/backend/BE_10_BASELINE.json`:
    - `EncryptedChannel.java`: `90241BCFDB8753EB22A049F5557036F8E205FBD71B65706E24B86B2C37C201B9` — **Khớp 100% với baseline**.
    - `ClientAsyncTransport.java`: `0AD7DF1E424483B24A7147D2156CBCD141230F19A473C7B447AB6A7F9F65BCB3` — **Khớp 100% với baseline**.
  - Trong các bài kiểm thử (`ServerThreeClientFaultIsolationTest`, `ServerResilienceAndLifecycleIntegrationTest`, `ClientDelayedResponseAndLifecycleTest`), toàn bộ việc truy xuất các trường private (`activeChannel`, `sendKey`, `recvKey`, `sendNoncePrefix`, `recvNoncePrefix`) được thực hiện thông qua **helper reflection nội bộ phía kiểm thử**.
  - So sánh khóa/nonce hoàn toàn trong bộ nhớ bằng `assertFalse(Arrays.equals(...))`, không ghi bất kỳ nội dung nhạy cảm nào ra console/log, và toàn bộ mảng byte sao chép được xóa sạch bằng `Arrays.fill(..., (byte) 0)` trong khối `finally`.

### Mục B: Kiểm thử Trễ Mạng TCP Thực — Đảm bảo Worker Dừng & Khẳng định Luồng FX
- **Vấn đề:** Trong test trễ mạng TCP thật, việc gọi `pingFuture.cancel(true)` sau đó giải phóng `serverHold` ngay lập tức không chứng minh được worker trên server thực sự bị dừng do hủy request.
- **Khắc phục:**
  - Bổ sung `CountDownLatch serverExited = new CountDownLatch(1)` trong khối `finally` của handler PING trên server.
  - Khi client gửi lệnh hủy `pingFuture.cancel(true)`, bài test gọi `serverExited.await(3, TimeUnit.SECONDS)` và khẳng định `assertTrue(serverInterrupted.get())` **TRƯỚC KHI** giải phóng `serverHold`.
  - Khởi tạo request bất đồng bộ trên luồng JavaFX thông qua `Platform.runLater` (dùng future carrier), đảm bảo **tuyệt đối không gọi `Future.get` trên luồng FX**.
  - Khẳng định sentinel trên luồng FX hoàn tất trong 1 giây, chứng minh giao diện không bị đóng băng khi mạng bị trễ.
  - Sử dụng cấu trúc `try/finally` chặt chẽ, luôn giải phóng rào cản và dọn dẹp kết nối; khẳng định kênh transport bị vô hiệu hóa / đóng lại khi request bị hủy.
  - Ghi chú rõ ràng: Đây là kiểm thử tầng transport production với fixture giữ handler trên server; việc hủy adapter giải thuật đã xác thực hoàn chỉnh được kế thừa và chứng minh độc lập trong `ClientRemoteAdapterIntegrationTest.testMidflightCancellationAndReauthentication`.

### Mục C: Nâng cấp `OwnedPostgresTcpProxy` & Khôi phục Baseline `DatabaseConnectionPool`
- **Vấn đề:** `OwnedPostgresTcpProxy` sử dụng `new Socket(targetHost, targetPort)` không có timeout kết nối, dùng cached thread pool không giới hạn và thiếu xác nhận kết thúc; `DatabaseConnectionPool.java` có sự sai khác về dòng trống.
- **Khắc phục:**
  - `DatabaseConnectionPool.java` được đưa về đúng định dạng gốc. Mã băm SHA-256: `4131F80892DD55BF6DF358ECAB157EB79C7522E5ED90E0CFC42E028D259BF046` — **Khớp 100% với baseline**.
  - Trong `OwnedPostgresTcpProxy`:
    - Sử dụng `Socket target = new Socket(); target.connect(new InetSocketAddress(targetHost, targetPort), 3000);` với timeout kết nối hữu hạn tường minh 3000ms.
    - Sử dụng thread pool giới hạn cố định: `Executors.newFixedThreadPool(6)`, đủ cho 1 luồng accept và 2 luồng chuyển tiếp dữ liệu 2 chiều.
    - Đóng kết nối cả hai chiều lập tức khi xảy ra lỗi I/O hoặc EOF.
    - Trong phương thức `close()`: gọi `dropAndDisableConnections()`, `executor.shutdownNow()`, và `executor.awaitTermination(3, TimeUnit.SECONDS)`. Nếu quá 3 giây chưa dừng sẽ ném `IllegalStateException`.
    - Tuyệt đối không can thiệp hay dừng dịch vụ PostgreSQL đang chạy của người dùng.

### Mục D: Bọc Đếm Handler Chứng minh Không Dispatch Khi Ciphertext Bị Giả Mạo
- **Vấn đề:** Kiểm thử giả mạo bản mã AEAD sau bắt tay cần chứng minh tường minh rằng gói tin bị lỗi tag AEAD bị fail-closed và hoàn toàn **không được chuyển tiếp (dispatch) tới handler**.
- **Khắc phục:**
  - Bọc handler `OperationType.PING` trên `OperationDispatcher` với `AtomicInteger pingCount`:
    1. Gửi Ping hợp lệ ban đầu qua `healthyClient`: `pingCount.get() == 1`.
    2. Gửi frame AEAD đã bị lật bit (`cipherWithTag[0] ^= 0x01`) qua kết nối mã hóa riêng biệt: máy chủ ngắt kết nối lập tức (đọc trả về `-1`), và khẳng định `pingCount.get() == 1` (handler không hề được gọi).
    3. Gửi Ping hợp lệ tiếp theo qua `healthyClient`: `pingCount.get() == 2`.
  - Mọi bản sao khóa và nonce được xóa bằng `Arrays.fill(..., (byte) 0)`.

### Mục E: Chuẩn hóa Thông tin Báo cáo & Phân định Rõ ràng Bằng chứng Kế thừa
- Báo cáo phân biệt rành mạch giữa các bài kiểm tra do implementer chạy và quy trình nghiệm thu độc lập của Owner.
- Không tuyên bố kiểm thử đăng xuất thật nếu bài test chỉ nâng epoch phiên; bài kiểm tra `testSessionEpochChangeDiscardsStaleResponse` chỉ xác nhận việc loại bỏ callback cũ khi epoch thay đổi. Quy trình đăng nhập/đăng xuất thật với việc xóa phiên và yêu cầu đăng nhập lại được kế thừa và chứng minh trong `ClientRemoteAdapterIntegrationTest`:
  - `testLogoutClearsSessionAndRequiresFreshLogin`
  - `testActualEstablishedSessionDisconnectionAndReauthentication`
  - `testMidflightCancellationAndReauthentication`
  - `testLateBusinessRequestDroppedOnEpochAdvance`
- Giải trình đầy đủ các thay đổi mã nguồn production tối thiểu bên ngoài protocol:
  - `SqlStateClassifier.java`: Sửa lỗi nhận diện ngoại lệ kết nối khi `sqlState == null` (kế thừa `BE-05-FIX1`).
  - `DatabaseConfig.withPort(int)` và `withConnectionTimeoutMs(int)`: Helper bất biến phục vụ cấu hình cổng proxy kiểm thử.
  - `OperationDispatcher.getHandler(OperationType)`: Cho phép đọc handler phục vụ việc bọc bộ đếm trong kiểm thử.
  - `ConnectionRegistry.getActiveSessions()`: Cho phép truy xuất số lượng phiên phục vụ kiểm tra cô lập tài nguyên.

---

## 4. Chi tiết Khiếm khuyết Phát hiện và Sửa đổi (Defect Backlink)

### `DEFECT-BE10-01` (Kế thừa & Hoàn thiện từ `BE-05-FIX1`)
- **Phân loại:** Cơ chế phân loại mã lỗi ngoại lệ cơ sở dữ liệu (`SqlStateClassifier`).
- **Liên kết lịch sử:** Kế thừa từ `BE-05-FIX1` (quy tắc phân loại ngoại lệ SQL cho `DATABASE_UNAVAILABLE`).
- **Hiện tượng:** Khi xảy ra sự cố ngắt kết nối mạng hoặc proxy đóng kết nối, `HikariPool` ném ra `SQLTransientConnectionException` có chuỗi nguyên nhân lồng nhau, nhưng `getSQLState()` ở lớp ngoài cùng trả về `null`.
- **Khắc phục:**
  1. `server/src/main/java/com/algorithmstudio/server/persistence/exception/SqlStateClassifier.java`: Duyệt qua chuỗi nguyên nhân ngoại lệ (cause chain), nhận diện `SQLTransientConnectionException`, `SQLNonTransientConnectionException`, hoặc `CommunicationsException` và ánh xạ chuẩn xác sang `ErrorCode.DATABASE_UNAVAILABLE`.
  2. `server/src/test/java/com/algorithmstudio/server/persistence/SqlStateClassifierTest.java`: Bổ sung kiểm thử hồi quy cho các trường hợp ngoại lệ kết nối có `sqlState == null`.
  3. `server/src/main/java/com/algorithmstudio/server/persistence/pool/DatabaseConnectionPool.java`: Giữ nguyên cấu hình mặc định (loại bỏ cờ can thiệp `-1`), kết hợp với `OwnedPostgresTcpProxy` để kiểm thử gián đoạn kết nối an toàn.

---

## 5. Bằng chứng Rà soát Tĩnh Mã nguồn (Static Audit Evidence)

1. **Bảo mật Thông tin / Bí mật (Secrets Management):**
   - Mật khẩu lưu trữ dưới dạng mảng `char[]`, xóa sạch bằng `\0` trong `finally` (`DatabaseConfig.createConnection`).
   - `toString()` của các đối tượng cấu hình và kênh mã hóa ẩn hoàn toàn mật khẩu và khóa phiên (`password=******`, loại bỏ khóa/nonce khỏi `EncryptedChannel.toString()`).
2. **Chuẩn bị Câu lệnh SQL (SQL Prepared Statements):**
   - 100% câu lệnh truy vấn dữ liệu động trong `UserRepository`, `DatasetRepository`, `IdempotencyRepository` dùng `PreparedStatement` với tham số `?`.
   - Các định danh schema/user trong `DatabaseMigrator` được trích dẫn an toàn qua `quoteIdentifier(...)`.
3. **Giới hạn Kích thước Frame (Frame Boundaries):**
   - Giới hạn cứng 4 MiB (`REQUEST_MAX_BYTES = 4 * 1024 * 1024`), handshake 32 KiB (`HANDSHAKE_MAX_BYTES = 32 * 1024`).
   - `FrameReader` kiểm tra độ dài 4-byte big-endian; từ chối ngay lập tức nếu <= 0 hoặc vượt ngưỡng cho phép, đóng kết nối trước khi cấp phát bộ nhớ mảng byte.
4. **Kiểm soát Quyền sở hữu (Ownership Enforcement):**
   - `DatasetService`: Mọi thao tác cập nhật, xóa, đổi cờ hiển thị đều đối chiếu nghiêm ngặt `principal.getUserId()` với `owner_user_id` trong cơ sở dữ liệu.
5. **Băm Mật khẩu (Password Hashing):**
   - `PasswordHasher`: `PBKDF2WithHmacSHA256` với 600,000 vòng lặp, salt 16 bytes ngẫu nhiên (`SecureRandom`), so sánh hằng số thời gian `MessageDigest.isEqual`.
6. **Cách ly Phụ thuộc (Dependency Isolation):**
   - Phân hệ `client` không chứa phụ thuộc runtime vào `algorithm-core` (`<scope>test</scope>`), ngăn chặn triệt để nguy cơ tính toán giải thuật cục bộ fallback trên client.
7. **Hủy Tác vụ Giải thuật Hợp tác (Cooperative Engine Cancellation):**
   - Các thuật toán trong `algorithm-core` liên tục kiểm tra `Thread.currentThread().isInterrupted()`. Khi nhận tín hiệu hủy, vòng lặp giải thuật lập tức dừng lại và giải phóng tài nguyên.

---

## 6. Giới hạn Cục bộ Còn lại (Residual Local Limitations)

1. **Môi trường Mạng:** Toàn bộ kiểm thử được thực thi trên loopback cục bộ (`127.0.0.1`), không triển khai hoặc kiểm thử trên môi trường mạng diện rộng, VPS, hay cấu hình tường lửa thật.
2. **Cơ sở Dữ liệu:** Sử dụng PostgreSQL cục bộ của môi trường phát triển (`127.0.0.1:5432`) với schema cô lập được tạo và dọn dẹp tự động; không kiểm tra trên cụm cơ sở dữ liệu phân tán có độ trễ cao.
3. **Đánh giá Trực quan:** Kiểm thử JavaFX tự động xác minh tính toàn vẹn cấu trúc giao diện, nạp FXML, luồng xử lý sự kiện và đóng modal; không thay thế việc kiểm thử thẩm mỹ thị giác bằng mắt người.
4. **Tiến trình Dự án:** Giai đoạn BE-10 đã hoàn tất đầy đủ mọi yêu cầu kỹ thuật và khắc phục toàn diện các phát hiện trong Loop 2. Tuyệt đối không mở hay bắt đầu BE-11. Quyền thẩm định cuối cùng và đóng task thuộc về Owner.


## Owner independent verification and acceptance

DONE: Owner independently ran .\mvn.cmd test (session61009), exit0, 2026-10-09 00:36:23+07:00. 399 tests:111/19/206/63; failures0/errors0/skips0. No unhandled FX exception matches. See BE_10_OWNER_CLOSEOUT.md for final six-item acceptance, exact evidence, production scope and limitations. BE-11 remains TODO.


