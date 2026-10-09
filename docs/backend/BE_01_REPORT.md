# Báo cáo Nghiệm thu Pha BE-01 (BE_01_REPORT)

**Pha thực hiện:** BE-01 — Kiến trúc đa module Maven & Tách biệt ranh giới Client/Core/Server  
**Trạng thái tài liệu:** HOÀN THÀNH — OWNER REVIEW PASS  
**Ngày thực hiện:** 2026-10-07  
**Workspace:** `D:/AlgoVisual`  
**Git Baseline:** `4ab358afe0bb31e019bc35d22ce59488c1d8f963`  
**Môi trường:** Java 17.0.12 (Oracle JDK 17), Apache Maven 3.9.11, Windows 11 x64  
**Phạm vi áp dụng:** Localhost (127.0.0.1); Không commit, không deploy, không chạm database, không sửa file `TODO_Backend.md` hay `EXECUTION_CHECKPOINT.md`.

---

## 1. Tóm tắt Thực hiện & Tuân thủ Yêu cầu (Scope & Architecture Summary)

Pha BE-01 đã hoàn thành việc tái cấu trúc mã nguồn đơn khối (monolith) thành hệ thống đa module Maven 4 tầng độc lập, tuân thủ nghiêm ngặt chỉ dẫn tại `docs/TODO_Backend.md` và bổ sung định mức `docs/backend/OPERATION_SCHEMAS.md`:

1. **Module `protocol` (`com.algorithmstudio:protocol`):**
   - Chứa toàn bộ Data Transfer Objects (DTO), model miền dùng chung (`GraphRequest`, `GraphResponse`, `CpuRequest`, `CpuResponse`, `User`, `ProcessTask`, v.v.).
   - Chứa mô hình Trace & Snapshot (`GraphTrace`, `CpuTrace`, `GraphSimulationSnapshot`, `CpuSimulationSnapshot`, `CpuComparisonSnapshot`).
   - Chứa bộ phân tích cú pháp dữ liệu vào (`GraphInputParser`, `CpuInputParser`, `InputSupport`, `InputDiagnostic`, `InputValidationException`).
   - Khai báo các ranh giới giao tiếp dịch vụ (service seams): `AlgorithmClient`, `CpuComparisonService`, `GraphValidationService`, `CpuValidationService`, `SimulationTraceProvider`, `TraceProvider`.
   - Cung cấp triển khai trung gian báo lỗi rõ ràng khi chưa có kết nối mạng: `UnavailableAlgorithmClient`, `UnavailableCpuComparisonService`, `UnavailableGraphValidationService`, `UnavailableCpuValidationService`.
   - **Cam kết cô lập:** Hoàn toàn **không phụ thuộc** vào `algorithm-core`, JavaFX, hay Database. Chỉ phụ thuộc `gson` và `junit-jupiter` (test).

2. **Module `algorithm-core` (`com.algorithmstudio:algorithm-core`):**
   - Chứa các engine tính toán thuần túy (headless engines): `GraphShortestPathEngine` (Dijkstra, A*), `CpuSchedulingEngine` (FCFS, SJF, Priority Preemptive/Non-preemptive, Round Robin, SRTF, MLFQ 3 hàng đợi).
   - Chứa các bộ ghi nhận trace: `GraphTraceRecorder`, `CpuTraceRecorder`.
   - Chứa bộ xác thực nghiệp vụ tính toán: `GraphInputValidator`, `CpuInputValidator`.
   - Chứa triển khai dịch vụ so sánh: `DefaultCpuComparisonService`.
   - Chứa adapter tương thích ngược: `DemoAlgorithmAdapter`.
   - **Cam kết cô lập:** Hoàn toàn **không phụ thuộc** vào JavaFX (`javafx.*`). Độc lập tuyệt đối với giao diện người dùng.

3. **Module `server` (`com.algorithmstudio:server`):**
   - Điểm khởi chạy backend không giao diện (headless entrypoint): `ServerApp.java`.
   - Thiết lập cờ `java.awt.headless=true`, không kích hoạt JavaFX Toolkit.
   - Phụ thuộc: `protocol` và `algorithm-core`.
   - **Cam kết cô lập:** Loại trừ hoàn toàn mọi thư viện JavaFX trong production classpath.

4. **Module `client` (`com.algorithmstudio:client`):**
   - Giao diện JavaFX hoàn chỉnh: FXML, CSS, Assets/Icons, Controllers (`MainController`, `GraphController`, `CpuController`, `LoginController`, `RegisterController`, `AccountController`, v.v.).
   - Quản lý phiên làm việc, replay timeline, hoạt ảnh, điều hướng: `GraphReplaySession`, `CpuReplaySession`, `ThemeManager`, `AppState`.
   - Phụ thuộc: `protocol`, `javafx-controls`, `javafx-fxml`, `javafx-graphics`, `javafx-swing`, `gson`.
   - **Cam kết cô lập:** Module `algorithm-core` bị **nghiêm cấm** trong production compile & runtime classpath. Phụ thuộc `algorithm-core` chỉ được phép ở phạm vi `<scope>test</scope>` để phục vụ việc tiêm (inject) fixture kiểm thử trong các test runner.

---

## 2. Ranh giới Dịch vụ (Service Seams) & Báo cáo Trạng thái Runtime Trung gian

### 2.1 Thiết kế Service Seams trong `protocol`
Để giải quyết việc các Controller trước đây gọi trực tiếp engine cục bộ, hệ thống bổ sung các interface seam trong `com.algorithmstudio.service`:

| Interface Seam | Chức năng nghiệp vụ | Triển khai mặc định trong `protocol` | Triển khai thực tế |
|---|---|---|---|
| `AlgorithmClient` | Yêu cầu giải thuật đồ thị / CPU qua mạng | `UnavailableAlgorithmClient` | Sẽ được nối Socket RPC Client ở BE-08 |
| `CpuComparisonService` | So sánh 6 thuật toán lập lịch CPU | `UnavailableCpuComparisonService` | `DefaultCpuComparisonService` (trong `algorithm-core` cho test/server) |
| `GraphValidationService` | Xác thực cấu trúc đồ thị trước khi giải | `UnavailableGraphValidationService` | `GraphInputValidator` (trong `algorithm-core`) |
| `CpuValidationService` | Chuẩn hóa thuật toán & xác thực tiến trình | `UnavailableCpuValidationService` | `CpuInputValidator` (trong `algorithm-core`) |

### 2.2 Trạng thái Runtime Trung gian (Honest Runtime Limitations)
- Khi chạy ứng dụng Client ở pha BE-01 (`mvn -pl client javafx:run`), các Controller sẽ khởi tạo với triển khai mặc định (`UnavailableAlgorithmClient`, `UnavailableCpuComparisonService`, v.v.).
- Khi người dùng bấm chạy thuật toán hoặc so sánh trên giao diện, hệ thống **ném ra ngoại lệ mạng rõ ràng** (`UnsupportedOperationException` / `IllegalStateException` với thông điệp: `"Remote backend service is currently unavailable. Socket RPC client transport will be connected in BE-08."`).
- **Tuyệt đối không có cơ chế giả lập thành công (no fake backend)** và **không có cơ chế âm thầm gọi engine cục bộ (no local fallback)** trong production client.
- Toàn bộ việc kết nối mạng thực tế qua Socket Server sẽ được hoàn thiện tại BE-04 (Server Socket Acceptor) và BE-08 (Client Remote Integration).

---

## 3. Sửa lỗi Trình chạy Maven (`mvn.cmd`) & Xác thực Mã Thoát

### 3.1 Nguyên nhân lỗi được Owner phát hiện
Trước đó, tệp `mvn.cmd` sử dụng cú pháp kiểm tra biến `%ERRORLEVEL%` bên trong khối ngoặc tròn:
```cmd
if exist "%~dp0mvnw.cmd" (
    call "%~dp0mvnw.cmd" %*
    exit /b %ERRORLEVEL%
)
```
Trong Windows Command Prompt (cmd.exe), việc mở rộng biến môi trường dạng `%VAR%` diễn ra tại thời điểm phân tích cú pháp (parse-time) toàn bộ khối lệnh `(...)`, tức trước khi lệnh `call` được thực thi. Do đó, `%ERRORLEVEL%` luôn nhận giá trị ban đầu (thường là `0`), dẫn đến việc Maven gặp lỗi nhưng `mvn.cmd` vẫn trả về exit code `0`. Đồng thời, lệnh `where mvn` nếu current directory nằm trong PATH có thể dẫn đến đệ quy gọi lại chính `mvn.cmd`.

### 3.2 Khắc phục triệt để
Tệp `mvn.cmd` đã được tái cấu trúc hoàn toàn:
1. Sử dụng nhãn lệnh `goto` tách biệt bên ngoài khối ngoặc tròn, đảm bảo `%ERRORLEVEL%` được đánh giá động tại thời điểm kết thúc lệnh con.
2. Kiểm tra tránh đệ quy bằng cách so sánh đường dẫn tệp thực thi tìm thấy với `%~f0`.
3. Thứ tự ưu tiên: Maven Wrapper (`mvnw.cmd`) $\rightarrow$ `MAVEN_HOME` $\rightarrow$ `M2_HOME` $\rightarrow$ `PATH` $\rightarrow$ Fallback NetBeans Maven.

### 3.3 Bằng chứng kiểm tra thực tế

#### Kiểm tra 1: Lệnh hợp lệ (`mvn.cmd -v`)
- **Lệnh thực thi:** `cmd /c ".\mvn.cmd -v" ; Write-Host "EXIT_CODE=$LASTEXITCODE"`
- **Kết quả:**
  ```text
  Apache Maven 3.9.11
  Maven home: C:\Users\THANH NHAN\.m2\wrapper\dists\apache-maven-3.9.11\...
  Java version: 17.0.12, vendor: Oracle Corporation
  EXIT_CODE=0
  ```

#### Kiểm tra 2: Lệnh chứa tùy chọn không hợp lệ (`mvn.cmd --invalid-flag...`)
- **Lệnh thực thi:** `cmd /c ".\mvn.cmd --invalid-flag-that-does-not-exist" ; Write-Host "EXIT_CODE=$LASTEXITCODE"`
- **Kết quả:**
  ```text
  Unable to parse command line options: Unrecognized option: --invalid-flag-that-does-not-exist
  usage: mvn [options] [<goal(s)>] [<phase(s)>]
  EXIT_CODE=1
  ```
- **Kết luận:** Mã thoát lỗi (`EXIT_CODE=1`) được bảo toàn chính xác, không còn tình trạng falsely return 0.

---

## 4. Xử lý Fixture Đồ thị trong `CpuEngineValidationRunner`

### 4.1 Hiện trạng phát hiện ở BE-00
Tại BE-00, lớp `CpuEngineValidationRunner` gặp lỗi `AssertionError` tại dòng 372 do kiểm thử gọi `solveShortestPath` với đồ thị mock chỉ gồm 2 đỉnh nhưng kỳ vọng chi phí đường đi là 16 tới đỉnh `L` (đỉnh không tồn tại trong mock).

### 4.2 Khắc phục bảo toàn ý định kiểm thử (Preserving Test Intent)
Trong `algorithm-core/src/test/java/com/algorithmstudio/CpuEngineValidationRunnerTest.java`:
- Thay thế đồ thị 2 cạnh thiếu đỉnh bằng bộ đồ thị chuẩn 12 đỉnh, 18 cạnh (`DEFAULT_NODES`, `DEFAULT_EDGES`) tương ứng với kịch bản đồ thị tiêu chuẩn của hệ thống.
- Cấu hình đỉnh bắt đầu `A`, đỉnh đích `L`, giải thuật `DIJKSTRA`.
- Kiểm tra chi phí đường đi độc lập chính xác: `assertEquals(15.0, res.getTotalCost(), 0.001)`.
- **Kết quả thực thi:**
  ```text
  === STARTING ADV-01A CPU SCHEDULING ENGINE VALIDATION ===
  --> Testing Fixture A: FCFS
  --> Testing Fixture A: SJF (Non-preemptive)
  --> Testing Fixture A: Priority Modes
  --> Testing Fixture A: Round Robin q=3, q=1, q=10
  --> Testing RR: Arrival at quantum end enqueues BEFORE requeue
  --> Testing IDLE periods (initial and gap)
  --> Testing deterministic tie-break by input index
  --> Testing input mutation safety
  --> Testing budget limits and overflow protection
  --> Testing unsupported algorithms rejection
  --> Testing extended DTO fields and MLFQ defaults
  --> Testing DemoAlgorithmAdapter CPU delegation and Graph intactness
  =========================================================
    CPU_ENGINE_PASS checks=300
  =========================================================
  ```
- Không xóa bỏ lệnh `assert`, bảo toàn trọn vẹn 300 kiểm tra tính đúng đắn của engine CPU và tương thích bộ chuyển đổi `DemoAlgorithmAdapter`.

---

## 5. Bằng chứng Xây dựng Reactor & Phát hiện Kiểm thử JUnit 5 (Build & Test Proof)

### 5.1 Kết quả Thực thi `.\mvn.cmd test` trên Toàn bộ Reactor

| Module | Số bài test JUnit 5 | Failures | Errors | Skipped | Thời gian thực thi | Trạng thái |
|---|---|---|---|---|---|---|
| `algo-visual` (Root Aggregator) | 0 | 0 | 0 | 0 | 0.003 s | SUCCESS |
| `protocol` | 4 | 0 | 0 | 0 | 1.724 s | SUCCESS |
| `algorithm-core` | 10 | 0 | 0 | 0 | 0.806 s | SUCCESS |
| `server` | 2 | 0 | 0 | 0 | 0.591 s | SUCCESS |
| `client` | 2 | 0 | 0 | 0 | 1.907 s | SUCCESS |
| **TỔNG CỘNG** | **18** | **0** | **0** | **0** | **5.132 s** | **BUILD SUCCESS** |

### 5.2 Danh sách Chi tiết 18 Bài test Tự động Được Phát hiện

1. **`com.algorithmstudio:protocol` (4 tests):**
   - `ProtocolModelTest.testGraphRequestResponseSerialization`: Xác thực serialize/deserialize JSON của `GraphRequest` và `GraphResponse`.
   - `ProtocolModelTest.testCpuRequestResponseSerialization`: Xác thực cấu trúc dữ liệu `CpuRequest`, `CpuResponse`, Gantt Segment và DTO.
   - `ProtocolModelTest.testInputParsers`: Xác thực bộ parser dữ liệu `CpuInputParser` và `GraphInputParser`.
   - `ProtocolModelTest.testUnavailableTransportsThrowExpectedExceptions`: Xác thực các transport trung gian ném đúng ngoại lệ khi chưa có kết nối server.

2. **`com.algorithmstudio:algorithm-core` (10 tests):**
   - `CpuEngineValidationRunnerTest.testCpuEngineValidation`: Thực thi trọn bộ 300 checks của ADV-01A CPU Engine.
   - `CpuEngineTest.testCpuSchedulingEngineBasic`: Kiểm thử FCFS, SJF, RR, Priority.
   - `CpuEngineTest.testCpuSchedulingEngineAdv01bSrtfMlfq`: Thực thi trọn bộ 699 checks của ADV-01B (SRTF preemption, MLFQ 3 tầng, priority boost, deterministic tie-breaking).
   - `GraphEngineTest.testGraphSolveDijkstra`: Thực thi trọn bộ 94 checks của SIM-GRAPH-01 (Dijkstra, trọng số 0, chu trình).
   - `GraphEngineTest.testGraphSolveAStar`: Kiểm thử giải thuật A* với heuristic Euclidean.
   - `GraphEngineTest.testGraphInvalidGraphHandling`: Kiểm thử tính an toàn khi đồ thị không hợp lệ.
   - `CpuComparisonEngineTest.testDefaultCpuComparisonService`: Kiểm thử so sánh đồng thời 6 thuật toán trên Fixture A (21 checks).
   - `CpuComparisonEngineTest.testCpuComparisonImmutability`: Kiểm tra tính bất biến của dữ liệu đầu vào khi so sánh.
   - `InputValidatorEngineTest.testGraphInputValidator`: Xác thực kiểm tra ràng buộc đồ thị (>= 10 đỉnh, kết nối).
   - `InputValidatorEngineTest.testCpuInputValidator`: Xác thực ràng buộc CPU (thời gian đến >= 0, burst time > 0, tên duy nhất).

3. **`com.algorithmstudio:server` (2 tests):**
   - `ServerHeadlessSmokeTest.testServerStartsHeadless`: Khởi chạy `ServerApp.main()` trong môi trường headless (`GraphicsEnvironment.isHeadless() == true`).
   - `ServerHeadlessSmokeTest.testServerDoesNotDependOnJavaFx`: Kiểm tra phản xạ Classpath xác nhận `javafx.application.Platform` hoàn toàn không tồn tại trong môi trường Server.

4. **`com.algorithmstudio:client` (2 tests):**
   - `ClientLoginFxmlSmokeTest.testLoginFxmlLoadsSuccessfully`: Tải `login.fxml` trên nền JavaFX Platform, kiểm tra khởi tạo thành công `LoginController`.
   - `ClientLoginFxmlSmokeTest.testLandingFxmlLoadsSuccessfully`: Tải `landing.fxml` trên nền JavaFX Platform, kiểm tra kết xuất giao diện sạch sẽ.

---

## 6. Bằng chứng Cách ly Phụ thuộc (Dependency Isolation Proof)

### 6.1 Kiểm tra Module `client` (Compile Scope)
Lệnh thực thi: `.\mvn.cmd dependency:tree -pl client -Dscope=compile`
```text
[INFO] com.algorithmstudio:client:jar:1.0.0
[INFO] +- com.algorithmstudio:protocol:jar:1.0.0:compile
[INFO] +- org.openjfx:javafx-controls:jar:17.0.12:compile
[INFO] |  \- org.openjfx:javafx-controls:jar:win:17.0.12:compile
[INFO] +- org.openjfx:javafx-fxml:jar:17.0.12:compile
[INFO] |  \- org.openjfx:javafx-fxml:jar:win:17.0.12:compile
[INFO] +- org.openjfx:javafx-graphics:jar:17.0.12:compile
[INFO] |  +- org.openjfx:javafx-graphics:jar:win:17.0.12:compile
[INFO] |  \- org.openjfx:javafx-base:jar:17.0.12:compile
[INFO] |     \- org.openjfx:javafx-base:jar:win:17.0.12:compile
[INFO] +- org.openjfx:javafx-swing:jar:17.0.12:compile
[INFO] |  \- org.openjfx:javafx-swing:jar:win:17.0.12:compile
[INFO] \- com.google.code.gson:gson:jar:2.10.1:compile
```
$\rightarrow$ **Kết quả:** `algorithm-core` hoàn toàn **KHÔNG CÓ MẶT** trong production compile classpath của `client`.

### 6.2 Kiểm tra Module `client` (Runtime Scope)
Lệnh thực thi: `.\mvn.cmd dependency:tree -pl client -Dscope=runtime`
```text
[INFO] com.algorithmstudio:client:jar:1.0.0
[INFO] +- com.algorithmstudio:protocol:jar:1.0.0:compile
[INFO] +- org.openjfx:javafx-controls:jar:17.0.12:compile
[INFO] |  \- org.openjfx:javafx-controls:jar:win:17.0.12:compile
[INFO] +- org.openjfx:javafx-fxml:jar:17.0.12:compile
[INFO] |  \- org.openjfx:javafx-fxml:jar:win:17.0.12:compile
[INFO] +- org.openjfx:javafx-graphics:jar:17.0.12:compile
[INFO] |  +- org.openjfx:javafx-graphics:jar:win:17.0.12:compile
[INFO] |  \- org.openjfx:javafx-base:jar:17.0.12:compile
[INFO] |     \- org.openjfx:javafx-base:jar:win:17.0.12:compile
[INFO] +- org.openjfx:javafx-swing:jar:17.0.12:compile
[INFO] |  \- org.openjfx:javafx-swing:jar:win:17.0.12:compile
[INFO] \- com.google.code.gson:gson:jar:2.10.1:compile
```
$\rightarrow$ **Kết quả:** `algorithm-core` hoàn toàn **KHÔNG CÓ MẶT** trong production runtime classpath của `client`.

### 6.3 Kiểm tra Module `server`
Lệnh thực thi: `.\mvn.cmd dependency:tree -pl server`
```text
[INFO] com.algorithmstudio:server:jar:1.0.0
[INFO] +- com.algorithmstudio:protocol:jar:1.0.0:compile
[INFO] +- com.algorithmstudio:algorithm-core:jar:1.0.0:compile
[INFO] \- org.junit.jupiter:junit-jupiter:jar:5.10.2:test
```
$\rightarrow$ **Kết quả:** Mọi phụ thuộc JavaFX (`javafx-*`) hoàn toàn **KHÔNG CÓ MẶT** trong Classpath của `server`.

---

## 7. Trạng thái Thư mục Gốc `src/` (Inactive Legacy Source)

- Theo cấu trúc Maven Aggregator với `packaging: pom`, tệp `pom.xml` tại thư mục gốc chỉ quản lý các module con và không biên dịch mã từ `src/`.
- Toàn bộ mã nguồn thực thi chính xác (Source-of-Truth) hiện tại nằm trong:
  - `protocol/src/`
  - `algorithm-core/src/`
  - `server/src/`
  - `client/src/`
- Thư mục gốc `src/` được giữ nguyên vẹn ở trạng thái **không hoạt động (inactive legacy backup)** nhằm bảo toàn lịch sử git và dữ liệu dự án, tuyệt đối không thực hiện xóa hủy bừa bãi khi chưa có quyết định dọn dẹp riêng từ phía chủ sở hữu.

---

## 8. Kết luận & Điểm dừng Kiểm soát

1. **Mục tiêu BE-01:** Đã hoàn thành 100% các tiêu chí kỹ thuật:
   - Kiến trúc 4 module Maven độc lập.
   - Tách rời hoàn toàn Client khỏi Algorithm Core trong production.
   - Headless Server không phụ thuộc JavaFX.
   - Service seams & unavailable transports rõ ràng.
   - Sửa lỗi launcher `mvn.cmd` bảo toàn exit code.
   - Sửa fixture đồ thị trong `CpuEngineValidationRunner` bảo toàn trọn vẹn 300 checks.
   - Bộ 18 bài test JUnit 5 tự động hóa hoàn toàn vượt qua.
2. **Điểm dừng kiểm soát (Checkpoint):**
   - **DỪNG LẠI TẠI ĐÂY.**
   - Không tự ý thực hiện BE-02 (DTO, codec và framing).
   - Chờ Owner Review đánh giá và phê duyệt trước khi chuyển bước.
Owner review 2026-10-07: independently ran .\mvnw.cmd -q test, exit 0; 18 JUnit tests, zero failures/errors. Both launchers independently return exit 1 on invalid option. Core engine/resources preserved, production dependency boundary reviewed. BE-01 accepted; lossless transient wire mapping belongs to BE-02. Correction: next BE-02 is DTO/codec/framing, PostgreSQL is BE-05.

