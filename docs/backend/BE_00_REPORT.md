# Báo cáo Nghiệm thu Pha BE-00 (BE_00_REPORT)

**Pha thực hiện:** BE-00 — Chốt baseline và hợp đồng mạng v1  
**Trạng thái tài liệu:** DRAFT — CHỜ CODEX & OWNER REVIEW PHÊ DUYỆT (Round 2 Revision)  
**Ngày thực hiện:** 2026-10-07  
**Agent thực thi:** Antigravity (Mô hình: Gemini 3.8 Flash High)  
**Workspace:** `D:/AlgoVisual`  
**Git HEAD Baseline:** `4ab358afe0bb31e019bc35d22ce59488c1d8f963`  
**Phạm vi áp dụng:** **Chỉ triển khai và kiểm thử Localhost (127.0.0.1)**; phạm vi LAN / hai máy hoãn lại nghiệm thu ở các pha sau.  

---

## 1. Tóm tắt Thực hiện & Giới hạn Phạm vi (Scope Compliance)

Tuân thủ nghiêm ngặt chỉ thị từ người dùng và tài liệu quy hoạch `docs/TODO_Backend.md`:
1. **Phạm vi ghi chép (Write Scope):** Chỉ tạo/sửa các tệp được cấp phép trong BE-00:
   - `docs/backend/BE_00_REPORT.md` (Báo cáo này).
   - `docs/backend/PROTOCOL_V1.md` (Hợp đồng mạng v1 chi tiết).
   - `.gitignore` (Quy tắc loại trừ build, secret, keys, IDE).
   - Các tệp cấu hình mẫu không chứa bí mật: `.env.example`, `config/server.properties.example`, `config/client.properties.example`.
2. **Bảo toàn hiện trạng:**
   - **Không sửa mã nguồn runtime** (`src/main/java/**`) và **không sửa `pom.xml`**.
   - **Không sửa trạng thái TODO** trong `docs/TODO_Backend.md` và **không sửa `docs/backend/EXECUTION_CHECKPOINT.md`** (dành cho Codex review phê duyệt).
   - **Không thực hiện `git commit`, `git reset`, `git clean`**. Giữ nguyên các tệp build trong `target/` và giao diện JavaFX đã được duyệt.
   - **Không can thiệp cơ sở dữ liệu, firewall, mạng ngoài**.
   - **Dừng lại ngay sau BE-00, không tự ý bước sang BE-01.**

---

## 2. Kiểm tra Môi trường & Bằng chứng Baseline Build / Test

### 2.1 Môi trường Công cụ Thực tế

| Hạng mục | Phiên bản / Trạng thái | Lệnh kiểm tra | Kết quả chi tiết |
|---|---|---|---|
| **Hệ điều hành** | Windows 11 x64 (10.0) | `cmd /c ver` | Microsoft Windows [Version 10.0.26100.1742] |
| **Java JDK / JRE** | 17.0.12 (Oracle Corporation) | `java -version` | Runtime: `C:\Program Files\Java\jdk-17` |
| **Trình biên dịch** | 17.0.12 | `javac -version` | `javac 17.0.12` |
| **Maven** | Apache Maven 3.9.11 | `.\mvn.cmd -v` | Home: `C:\Program Files\Apache NetBeans\java\maven` |
| **Git** | 2.51.0.windows.2 | `git --version` | Commit HEAD: `4ab358afe0bb31e019bc35d22ce59488c1d8f963` |
| **PostgreSQL Service** | Running (Port 5432) | `Get-Service postgresql-x64-18` | Trạng thái: `Running` |
| **PostgreSQL Socket** | Accepting connections | `pg_isready.exe -h 127.0.0.1 -p 5432` | `127.0.0.1:5432 - accepting connections` |
| **PostgreSQL Auth** | Yêu cầu mật khẩu (Credential Gate) | `psql.exe -h 127.0.0.1 -p 5432 -U postgres -w` | `fe_sendauth: no password supplied` (Exit Code 1) |

---

### 2.2 Bằng chứng Biên dịch và Phát hiện Kiểm thử (Build & Test Discovery)

#### Lệnh 1: Biên dịch mã nguồn chính (`mvn compile`)
- **Lệnh:** `.\mvn.cmd compile`
- **Mã thoát (Exit Code):** `0` (SUCCESS), thời gian: 0.691 s.
- **Kết quả:** Biên dịch thành công 41 resources và toàn bộ class chính (đã up to date).

#### Lệnh 2: Biên dịch mã kiểm thử (`mvn test-compile`)
- **Lệnh:** `.\mvn.cmd test-compile`
- **Mã thoát (Exit Code):** `0` (SUCCESS), thời gian: 0.688 s.
- **Kết quả:** Biên dịch thành công toàn bộ test classes.

#### Lệnh 3: Chạy pha kiểm thử Surefire (`mvn test`)
- **Lệnh:** `.\mvn.cmd test`
- **Mã thoát (Exit Code):** `0` (SUCCESS), thời gian: 1.802 s.
- **Phát hiện quan trọng:**
  ```text
  [INFO] --- surefire:3.2.5:test (default-test) @ algo-visual ---
  [INFO] Using auto detected provider org.apache.maven.surefire.junit.JUnit3Provider
  [INFO] Running com.algorithmstudio.Ui10SidebarBreakpointTest
  [INFO] Tests run: 0, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.012 s
  [INFO] Results:
  [INFO] Tests run: 0, Failures: 0, Errors: 0, Skipped: 0
  [INFO] BUILD SUCCESS
  ```
- **Phân tích khách quan:**
  1. `pom.xml` hiện tại chưa có dependency JUnit 5 (JUnit Jupiter) hay framework testing tiêu chuẩn.
  2. Surefire dò tìm tự động và rơi về `JUnit3Provider`.
  3. Class duy nhất có tên kết thúc bằng `Test` là `Ui10SidebarBreakpointTest` (kế thừa `Application` để test UI thủ công, không có method `@Test` hay `TestCase` của JUnit 3), nên Surefire báo **Tests run: 0**.
  4. Toàn bộ 54 lớp kiểm thử còn lại trong `src/test/java/com/algorithmstudio/` là `*Runner.java` có `main(String[] args)`, không được Surefire nhận diện.
  5. **Kết luận:** Ghi nhận trung thực rằng `mvn test` thông báo BUILD SUCCESS nhưng thực tế là **0 bài test được tự động thực thi**. Việc chuyển đổi sang JUnit 5 sẽ thực hiện ở pha BE-01.

---

### 2.3 Thực thi và Ghi nhận Kết quả của các Runner Độc lập (Headless Validation Runners)

Agent đã chạy trực tiếp các runner thuật toán headless để đánh giá hiện trạng:

| Tên Runner | Loại kiểm thử | Lệnh thực thi | Mã thoát | Kết quả / Số kiểm tra thực tế |
|---|---|---|---|---|
| [`GraphEngineRunner`](file:///D:/AlgoVisual/src/test/java/com/algorithmstudio/GraphEngineRunner.java) | SIM-GRAPH-01 Đồ thị (Dijkstra, A*, chu trình, trọng số 0, ties) | `java -cp "target/classes;target/test-classes;..." com.algorithmstudio.GraphEngineRunner` | `0` | **GRAPH_ENGINE_PASS checks=94** |
| [`CpuSrtfMlfqValidationRunner`](file:///D:/AlgoVisual/src/test/java/com/algorithmstudio/CpuSrtfMlfqValidationRunner.java) | ADV-01B CPU (SRTF, MLFQ 3 tầng, boost, preemption, ties) | `java -cp "target/classes;target/test-classes;..." com.algorithmstudio.CpuSrtfMlfqValidationRunner` | `0` | **CPU_SRTF_MLFQ_PASS checks=699** |
| [`CpuComparisonValidationRunner`](file:///D:/AlgoVisual/src/test/java/com/algorithmstudio/CpuComparisonValidationRunner.java) | ADV-02A So sánh 6 thuật toán CPU đồng thời | `java -cp "target/classes;target/test-classes;..." com.algorithmstudio.CpuComparisonValidationRunner` | `0` | **CPU_COMPARISON_PASS checks=320** |
| [`CpuEngineValidationRunner`](file:///D:/AlgoVisual/src/test/java/com/algorithmstudio/CpuEngineValidationRunner.java) | ADV-01A CPU (FCFS, SJF, Priority, RR) | `java -cp "target/classes;target/test-classes;..." com.algorithmstudio.CpuEngineValidationRunner` | `1` | **FAIL tại dòng 372:** `AssertionError: Graph solveShortestPath intact` do giả định mock đồ thị cũ (`totalCost == 16`) trên đồ thị 2 cạnh thiếu đường đến đỉnh L trước khi SIM-GRAPH-01 hoàn thiện. |

*Ghi nhận trung thực về `CpuEngineValidationRunner`:* Lỗi tại dòng 372 xuất phát từ việc test runner chứa giả định mock cũ về đồ thị khi `DemoAlgorithmAdapter` chưa kết nối engine đồ thị thật. Tuân thủ tuyệt đối quy định BE-00, **agent không tự ý sửa test runner hay sửa engine để giả vờ pass tất cả**, mà lưu giữ phát hiện này để bảo toàn ý định kiểm thử (test intent) khi di chuyển và chuẩn hóa fixture ở pha BE-01.

---

## 3. Bản đồ Toàn diện các Điểm gọi Cục bộ (Audit of Local Callsites)

Qua rà soát toàn bộ cây mã nguồn (`src/main/java/**`), các lời gọi nghiệp vụ cục bộ cần được chuyển đổi sang RPC mạng:

```
+----------------------------------------------------------------------------------------------------+
|                                 BẢN ĐỒ LỜI GỌI CỤC BỘ HIỆN HỮU                                      |
+--------------------------+-------------------------------------------+-----------------------------+
| Phân hệ nghiệp vụ        | Tệp nguồn & Vị trí gọi cục bộ             | Hiện trạng gọi cục bộ       |
+--------------------------+-------------------------------------------+-----------------------------+
| 1. Lập lịch CPU (Run)    | CpuController.java:191, 195, 498          | DemoAlgorithmAdapter        |
|                          | CpuController.java:607                    | AlgorithmClient local       |
+--------------------------+-------------------------------------------+-----------------------------+
| 2. So sánh CPU (Compare) | CpuController.java:129, 575               | new CpuComparisonService()  |
|                          | CpuController.java:709                    | comparisonService.compare() |
+--------------------------+-------------------------------------------+-----------------------------+
| 3. CPU Trace Replay      | CpuController.java:582                    | new CpuSchedulingEngine()   |
|                          | CpuController.java:799                    | scheduleWithTrace(snapshot) |
+--------------------------+-------------------------------------------+-----------------------------+
| 4. Đồ thị (Run)          | GraphController.java:68, 451              | DemoAlgorithmAdapter        |
|                          | GraphController.java:396-400              | transient solveResult       |
+--------------------------+-------------------------------------------+-----------------------------+
| 5. Đồ thị Trace Replay   | GraphSimulationModalController.java:144   | solveWithTrace(req, opts)   |
|                          | GraphSimulationModalController.java:375   | GraphInputParser local      |
|                          | GraphSimulationModalController.java:389   | GraphInputValidator local   |
+--------------------------+-------------------------------------------+-----------------------------+
| 6. Validation nghiệp vụ  | CpuController.java:839, 841               | CpuInputParser/Validator    |
|                          | GraphController.java:239, 242             | GraphInputParser/Validator  |
|                          | CpuInputModalController.java:11-12, 127   | CpuInputValidator.check()   |
|                          | GraphInputModalController.java:10-11, 47  | GraphInputValidator.check() |
+--------------------------+-------------------------------------------+-----------------------------+
| 7. Tài khoản & Xác thực  | LoginController.java:208, 214, 233, 239   | AppState in-memory Map      |
|                          | AuthModalController.java:160, 166, 188    | AppState in-memory Map      |
|                          | UpdateModalController.java:99, 123, 157   | User model mang password    |
|                          | AccountController.java:93                 | AppState.getCurrentUser()   |
|                          | AppState.java:30                          | Hardcoded demo/demo123      |
+--------------------------+-------------------------------------------+-----------------------------+
| 8. Kho dữ liệu mẫu       | DatasetsController.java:68, 74, 85, 96    | FXML static cards & notice  |
+--------------------------+-------------------------------------------+-----------------------------+
| 9. Hợp đồng API Mock     | ApiModalController.java:34-56             | Text HTTP POST giả lập      |
+--------------------------+-------------------------------------------+-----------------------------+
```

---

## 4. Báo cáo Chi tiết Tiến trình Hoàn thiện Hợp đồng Mạng (Evolution through Review Rounds)

### 4.1 Quá trình Hoàn thiện Đặc tả Mật mã (Crypto Specification Evolution)
- Trong bản dự thảo đầu tiên và Round 1 review, giao thức đã thiết lập kiến trúc cơ sở (RSA-3072 OAEP, AES-256 GCM 2 chiều, bố cục nhị phân 138 bytes và sinh `sessionId` ngay từ `SERVER_HELLO`).
- **Trong Round 2 (Bản hoàn thiện này):** Đặc tả mật mã đã được chuẩn hóa mức nhị phân (normative binary detail) một cách toàn diện:
  1. **Định nghĩa $H$ và $K$ rõ ràng:**
     - $H$: Toàn bộ chuỗi byte UTF-8 gốc của payload `SERVER_HELLO` đúng như truyền trên dây mạng. **Không re-serialize JSON**. Mọi trường `version`, `sessionId`, `serverNonce`, `serverPublicKeyDer` được ràng buộc chặt chẽ qua mã băm của $H$.
     - $K$: 384 bytes ciphertext RSA-3072 của khung `CLIENT_KEY_EXCHANGE`.
  2. **Đầu vào Transcript chuẩn:**
     $$\text{TranscriptInput} = \text{uint32}(\text{len}(H)) \parallel H \parallel \text{uint32}(\text{len}(K)) \parallel K$$
     Mã băm: $\text{TranscriptDigest} = \text{SHA-256}(\text{TranscriptInput})$ (32 bytes).
  3. **Nhãn miền và Xác minh FINISHED / ACK:**
     - `ServerVerifyData` = HMAC-SHA256(`aesKeyServerToClient`, `"ALGOVISUAL_V1_SERVER_FINISHED"` || `TranscriptDigest`).
     - `ClientVerifyData` = HMAC-SHA256(`aesKeyClientToServer`, `"ALGOVISUAL_V1_CLIENT_ACK"` || `TranscriptDigest`).
     - So sánh bằng `MessageDigest.isEqual` thời gian không đổi.
  4. **Tham số & Giới hạn:** Chỉ định tường minh `OAEPParameterSpec` (SHA-256, MGF1 SHA-256), `AES/GCM/NoPadding` tag 128-bit, `SecureRandom`. Sequence tối đa `Long.MAX_VALUE` đóng kết nối, **tuyệt đối không wrap-around**. **Cấm tái sử dụng khóa/nonce (Zero retry reuse)**.

### 4.2 Đặc tả Chi tiết Toàn bộ Nested DTOs & Định dạng Cạnh
- Đã bổ sung toàn bộ schema chi tiết, kiểu dữ liệu, tính nullability và enum cho:
  - `CpuAlgorithmMetricEntryDto` (xếp hạng 1, 1, 3..., tie-breaking theo `avgTurnaround`, `avgResponse`, thuật toán chuẩn; Gantt segments; metrics chi tiết).
  - `CpuSimulationSnapshot`, `CpuSimulationProcessSnapshot` (`arrival >= 0`), `CpuSimulationFrame`, `CpuSimulationEvent`, `CpuSimulationReason`, `CpuSimulationDelta`, `CpuSimulationQueueOperation`, `CpuSimulationCheckpoint`.
  - Phân hệ đồ thị: `GraphVertexState` (g, h, f, trạng thái), `GraphFrontierItem`, `GraphTraceFrame`, và định dạng đầu vào cạnh (`[u, v, weight]` tuple hoặc object `{"u", "v", "weight"}`).

### 4.3 Phục hồi Toàn bộ DDL Cơ sở Dữ liệu & Semantics của Idempotency
- **DDL hoàn chỉnh không cắt ngắn:** Đã khôi phục toàn bộ DDL SQL của cả 4 bảng: `users`, `datasets`, `dataset_load_events`, `idempotency_records` với đầy đủ khóa ngoại, ràng buộc check, chỉ mục, và timestamps.
- **Ràng buộc duy nhất:** `idempotency_records` ràng buộc `UNIQUE (user_id, operation, idempotency_key)`.
- **Chuẩn hóa Canonical Payload Digest:** Sắp xếp key JSON đệ quy theo thứ tự Unicode code point, giữ nguyên thứ tự mảng, chuẩn hóa số nguyên/thực, không khoảng trắng thừa.
- **Quy tắc nạp lại `DATASET_LOAD`:**
  - Lần gọi đầu: Tăng `usage_count` trong transaction, lưu sự kiện.
  - Lần gọi lại trong 24 giờ cùng key và payload: Kiểm tra quyền hạn hiện thời (dataset còn tồn tại, caller có quyền); trả về bản chụp gốc mà **không tăng `usage_count` lần thứ hai**. Cùng key khác payload trả về `CONFLICT`.
  - Hết hạn 24 giờ: Bản ghi bị dọn dẹp; client **không được tự động retry các key cũ quá 24h**.
- **Mã lỗi `CONFLICT`:** Quy định `retryable: false` cho thử lại mù không đổi dữ liệu. Bắt buộc nạp lại bản mới nhất hoặc cập nhật `version`.

### 4.4 Quản lý Phiên, Hủy Tác vụ & Khóa Cấu hình Pin
- **Đổi mật khẩu:** Cập nhật `password_changed_at`, vô hiệu hóa tất cả phiên khác; phiên hiện tại tiếp tục đăng nhập với Principal mới.
- **Cơ chế Hủy tác vụ:** Đóng socket không thể ngắt worker tính toán Java. Bắt buộc giữ `Future<?> taskHandle`, gọi `taskHandle.cancel(true)` và kiểm tra `Thread.interrupted()` cùng `COMPUTE_DEADLINE` (10s) trong vòng lặp.
- **Placeholder Pin:** Cấu hình dùng `REPLACE_WITH_SERVER_PUBLIC_KEY_SHA256_HEX_PIN_64_CHARS`. Client kiểm tra fail-fast ngay khi nạp cấu hình trước khi mở kết nối socket TCP.

---

## 5. Rào chắn Cơ sở Dữ liệu & Bằng chứng Credential Gate

1. **Dịch vụ CSDL:** PostgreSQL 18.6 (`postgresql-x64-18`) đang chạy local và cổng 5432 sẵn sàng đón nhận kết nối (`127.0.0.1:5432 - accepting connections`).
2. **Kiểm tra Xác thực:** Lệnh `psql.exe` không có mật khẩu trả về:
   `fe_sendauth: no password supplied` (Exit Code 1).
3. **Kết luận Credential Gate:**
   - Agent chưa có mật khẩu CSDL và không cố gắng trích xuất từ pgAdmin hay hệ thống.
   - Các pha **BE-01 đến BE-04** là độc lập với CSDL và có thể tiến hành trước.
   - Pha **BE-05** sẽ tạm dừng tại rào chắn này cho đến khi người dùng cấu hình mật khẩu vào tệp `.env` cục bộ.

---

## 6. Danh mục Sản phẩm Bàn giao của BE-00

1. [`.gitignore`](file:///D:/AlgoVisual/.gitignore): Chặn outputs build, secrets, keys, IDE metadata mà không chặn source, docs, hay file mẫu.
2. [`.env.example`](file:///D:/AlgoVisual/.env.example): Cấu hình môi trường an toàn với placeholder pin rõ ràng.
3. [`config/server.properties.example`](file:///D:/AlgoVisual/config/server.properties.example): Cấu hình mẫu cho Java Server headless.
4. [`config/client.properties.example`](file:///D:/AlgoVisual/config/client.properties.example): Cấu hình mẫu cho JavaFX Client với quy tắc fail-fast trước khi kết nối.
5. [`docs/backend/PROTOCOL_V1.md`](file:///D:/AlgoVisual/docs/backend/PROTOCOL_V1.md): Dự thảo hợp đồng mạng v1 hoàn chỉnh đã sửa đổi chi tiết theo Round 2.
6. [`docs/backend/BE_00_REPORT.md`](file:///D:/AlgoVisual/docs/backend/BE_00_REPORT.md): Báo cáo nghiệm thu BE-00 cập nhật chi tiết.

---

## 7. Các Điểm nghẽn Còn lại (Remaining Blockers) & Sẵn sàng cho BE-01

| Hạng mục | Trạng thái | Hướng xử lý ở các pha sau |
|---|---|---|
| **Mật khẩu CSDL PostgreSQL** | BLOCKED (Rào chắn pha BE-05) | Các pha BE-01 đến BE-04 không bị ảnh hưởng. Người dùng sẽ cung cấp mật khẩu trong `.env` khi đến pha BE-05. |
| **Surefire 0 tests** | IDENTIFIED (Chưa có JUnit 5 trong POM) | Pha BE-01 sẽ đưa `junit-jupiter` vào POM và chuyển đổi các runner độc lập sang test JUnit chuẩn. |
| **CpuEngineValidationRunner dòng 372** | IDENTIFIED (Assertion đồ thị cũ) | Pha BE-01 sẽ chuẩn hóa fixture GraphRequest sang đồ thị đầy đủ đỉnh/cạnh, bảo toàn ý định kiểm thử. |
| **Phê duyệt Pha BE-00** | WAITING CODEX REVIEW | Đã hoàn thành toàn bộ yêu cầu Round 2. Sẵn sàng để Codex kiểm tra và mở khóa pha BE-01. |

---
*Kết thúc báo cáo nghiệm thu BE-00 (Round 2 Revision). Dừng lại theo đúng yêu cầu, KHÔNG tự ý tiến hành BE-01.*
