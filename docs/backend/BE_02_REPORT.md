# BÁO CÁO KỸ THUẬT BE-02: GIAO THỨC TRUYỀN THÔNG, STRICT WIRE CODEC & DOMAIN MAPPER

> **Mã công việc:** BE-02 — Production Wire DTOs, Strict JSON Codec, 4-Byte BE Framing & Domain-Wire Mapper  
> **Tài liệu tham chiếu chuẩn:** `docs/backend/PROTOCOL_V1.md` và `docs/backend/OPERATION_SCHEMAS.md` (Owner supplement có tính quy chuẩn tối cao).  
> **Phạm vi ghi nhận (Write Scope):** `protocol/**` và `docs/backend/BE_02_REPORT.md`.  
> **Trạng thái thực thi:** **ĐANG CHỜ CHỦ DỰ ÁN DUYỆT (Awaiting Owner Review - Loop 2 Final Strict-Schema Refactor Applied)**  
> **Kết quả kiểm thử:** 100% JUnit Tests Pass (Owner Contract: 11/11, Protocol Module: 55/55, Toàn bộ Reactor: 69/69).

---

## 1. TỔNG QUAN VÀ MỤC TIÊU CÔNG VIỆC

Gói công việc **BE-02** xây dựng toàn bộ nền tảng tầng giao thức (Protocol Layer) độc lập cho hệ thống **AlgoVisual** tại module `protocol`. Module này hoàn toàn độc lập với UI (JavaFX), Database, và thuật toán nghiệp vụ (`algorithm-core`), tuân thủ nghiêm ngặt quy định tại `docs/backend/PROTOCOL_V1.md` và bổ sung quy chuẩn tại `docs/backend/OPERATION_SCHEMAS.md`:

1. **4-Byte Big-Endian Framing Engine:** Quản lý đóng gói và tách khung gói tin trên tầng TCP socket. Kiểm tra kích thước trước khi cấp phát bộ nhớ, đọc an toàn bằng `readFully`, phân định rõ ngoại lệ Framing và cú pháp Schema.
2. **Strict JSON Schema Codec & Security Parser:** Bộ giải mã chuỗi và đối tượng JSON nghiêm ngặt tuân thủ RFC 8259: UTF-8 giải mã chính xác (báo lỗi, không thay thế byte hỏng), giới hạn độ sâu $\le 64$, từ chối duplicate keys, từ chối unknown fields theo whitelist, từ chối trailing characters, từ chối NaN/Infinity, từ chối phần thập phân và số mũ cho trường số nguyên, kiểm tra độ dài từ vựng (lexical bounds) trước khi chuyển đổi số lớn để triệt tiêu DoS, cắt ngắn chẩn đoán $\le 32$ ký tự, và loại bỏ hoàn toàn cơ chế fallback tràn số nguyên sang số thực `Double`.
3. **Phân định rạch ròi Omitted vs Explicit Null:** Thiết kế lại `StrictObject.getOptional` và `getNullable`. Các trường cấu hình tùy chọn (CPU quantum, priorityMode, MLFQ parameters, Graph trace options, dataset metadata) từ chối tuyệt đối giá trị `null` hiển thị; trong khi các trường có tính chất nullable hợp lệ (user dob, seed dataset ownerId/ownerUsername, graph unvisited distance sentinels, idle runningProcess, event secondaryProcess, process metrics) vẫn roundtrip toàn vẹn.
4. **Canonical Graph Wire Shape:** Định dạng cạnh đồ thị trên đường truyền chuẩn hóa duy nhất dưới dạng tuple mảng 3 phần tử `[u, v, integerWeight]`. Từ chối các định dạng cạnh dạng object trên wire.
5. **Authoritative Enum & Algorithm Binding:** Kiểm tra nghiêm ngặt tất cả các trường enum theo danh mục enum hiện có trong mã nguồn (domain enums): `GraphSolveStatus`, `GraphTraceFrameType`, `GraphEdgeDecision`, `GraphVertexStatus`, `CpuSimulationEventType`, `CpuSimulationProcessStatus`, `CpuSimulationQueueOperation.Type`, `DiagnosticSeverity`, `ErrorCode`. Không cho phép bất kỳ enum tự chế nào lọt qua.
6. **Ràng buộc So sánh CPU (CPU Compare Bounds):** Phản hồi `CPU_COMPARE` phải chứa đúng 6 thuật toán chuẩn duy nhất (`FCFS`, `SJF`, `Priority`, `RR`, `SRTF`, `MLFQ`), không trùng lặp, không fallback index 0 cho thuật toán lạ. Thuật toán `"COMPARE"` trong snapshot chỉ được chấp nhận trong ngữ cảnh `CPU_COMPARE`, bị từ chối tuyệt đối trong `CPU_TRACE`.
7. **Quy tắc bắt buộc độ ưu tiên (Priority Requirement):** Trường `priority` trong tiến trình CPU là bắt buộc đối với thuật toán `Priority` và thao tác `CPU_COMPARE`; chỉ tự động gán mặc định 1 cho các thuật toán còn lại. Thời điểm đến `arrival >= 0` hoàn toàn hợp lệ.
8. **Cấu trúc phẳng chuẩn của `DatasetDetailDto`:** Loại bỏ hoàn toàn đối tượng lồng nhau `summary`. Các trường tóm tắt nằm phẳng ở cấp gốc cùng với `canonicalData` và `configMetadata`. Ràng buộc `configMetadata` bắt buộc là JSON Object với whitelist theo loại dataset (GRAPH, CPU, hoặc UNION khi UPDATE).
9. **Phục hồi so sánh CPU nghịch đảo (`Inverse Compare Restoration`):** Hiện thực `DomainWireMapper.mapDtoToCpuComparisonResult` sử dụng pure factory `CpuComparisonResult.restore(...)`, giữ nguyên phân hạng thi đấu có hòa điểm (ranks 1, 1, 3...), các nhãn giải thưởng `bestWait`/`bestTurnaround` và snapshot cấu hình mà không thực thi lại giải thuật trên client.
10. **Bảo mật thông tin người dùng (`PublicProfileDto`):** Tuyệt đối không tuần tự hóa mật khẩu, password hash, hay salt của thực thể người dùng cũ `User`.

---

## 2. KIẾN TRÚC FRAMING & GIỚI HẠN BỘ ĐỆM BỊ CHẶN

Tầng vận chuyển `com.algorithmstudio.protocol.frame` quản lý dòng byte nhị phân qua giao diện `InputStream` và `OutputStream`:

* **`FrameLimits`:**
  - `HEADER_SIZE = 4` bytes (Big-Endian `int32`).
  - `MAX_HANDSHAKE_FRAME_SIZE = 32 * 1024` (32 KiB) — áp dụng cho giai đoạn handshake mật mã ban đầu (BE-03).
  - `MAX_REQUEST_FRAME_SIZE = 4 * 1024 * 1024` (4 MiB) — giới hạn khung yêu cầu từ client (bao gồm cả header mã hóa và authentication tag khi có BE-03).
  - `MAX_RESPONSE_FRAME_SIZE = 16 * 1024 * 1024` (16 MiB) — giới hạn khung phản hồi từ server (chứa trace đồ thị lớn hoặc snapshot mô phỏng CPU).
  - `MAX_LOCAL_FILE_SIZE = 2 * 1024 * 1024` (2 MiB) — giới hạn file dataset `canonicalData`.
* **`FrameReader`:**
  - `readHeader(InputStream, maxPayloadSize)`: Đọc đủ 4 bytes header qua `readFully`. Nếu socket đóng ngay đầu khung mà chưa gửi byte nào, ném `FramingException.CLEAN_EOF`. Nếu đóng giữa chừng trong 4 bytes, ném `FramingException.TRUNCATED_HEADER`.
  - **Kiểm tra giới hạn trước khi cấp phát (Allocation Protection):** Nếu độ dài $\le 0$, ném `FramingException.INVALID_LENGTH`. Nếu độ dài vượt `maxPayloadSize`, ném `FramingException.FRAME_TOO_LARGE` **ngay lập tức trước khi cấp phát mảng byte**, ngăn chặn kẻ tấn công gửi header $2\text{ GB}$ làm crash JVM với `OutOfMemoryError`.
  - `readPayload(InputStream, payloadLength)`: Sử dụng vòng lặp `readFully` đọc chính xác số byte yêu cầu vào mảng đã cấp phát. Nếu luồng dữ liệu kết thúc giữa chừng, ném `FramingException.TRUNCATED_BODY`.
* **`FrameWriter`:**
  - `writeFrame(OutputStream, byte[] payload, maxPayloadSize)`: Kiểm tra payload null, rỗng, hoặc vượt quá ngưỡng cho phép trước khi ghi 4 bytes độ dài Big-Endian và toàn bộ mảng byte ra luồng dữ liệu, sau đó thực hiện `flush()`.
* **Phân định rõ ngoại lệ Framing và Ngoại lệ Cú pháp:**
  - `FramingException`: Lỗi tầng giao vận nhị phân (socket ngắt đột ngột, header dị dạng, tràn kích thước khung). Kênh chưa đọc trọn vẹn payload, bắt buộc đóng kết nối socket.
  - `ProtocolSyntaxException`: Lỗi tầng cú pháp schema JSON sau khi đã đọc trọn vẹn khung hợp lệ. Cho phép server trả về phản hồi lỗi có cấu trúc `ErrorPayload` theo chuẩn §10 trước khi tiếp tục hoặc đóng kết nối.

---

## 3. STRICT JSON CODEC & BẢO VỆ DỮ LIỆU AN TOÀN

Bộ giải mã `com.algorithmstudio.protocol.codec` được thiết kế theo mô hình AST chặt chẽ (`StrictElement`, `StrictObject`, `StrictArray`, `StrictPrimitive`, `StrictNull`):

1. **Exact UTF-8 Decoding:**
   - Sử dụng `StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)`. Bất kỳ chuỗi byte UTF-8 không hợp lệ nào đều lập tức ném `ProtocolSyntaxException(ErrorCode.BAD_REQUEST)` thay vì âm thầm chèn ký tự thay thế `\uFFFD`.
2. **Nesting Depth Limitation ($\le 64$):**
   - Giới hạn độ sâu lồng nhau của Object/Array tối đa 64 cấp độ. Nếu vượt quá, ném `ProtocolSyntaxException(ErrorCode.BAD_REQUEST)`.
3. **Từ chối khóa trùng lặp (`Duplicate Keys Rejection`):**
   - `StrictJsonParser` theo dõi tập hợp các khóa thuộc tính trong mỗi đối tượng JSON qua `Set<String> seenKeys`. Nếu cùng một trường xuất hiện nhiều lần (ví dụ `{"burst": 5, "burst": 2}`), ném `ProtocolSyntaxException(ErrorCode.BAD_REQUEST)`.
4. **Cơ chế Whitelist tuyệt đối (`Strict Whitelist Enforcement`):**
   - Toàn bộ 21 operations và tất cả các DTO lồng nhau đều được đăng ký một tập `Set<String>` các trường hợp lệ trong `SchemaBinder`.
   - `StrictObject.validateWhitelist(allowedFields, context)` so khớp toàn bộ các khóa. Bất kỳ trường lạ nào (ví dụ `{"admin": true}`) đều bị từ chối với lỗi cú pháp `BAD_REQUEST`.
5. **Từ chối số thực đặc biệt NaN/Infinity và Kiểm soát Số hữu hạn:**
   - Chuẩn RFC 8259 cấm `NaN` và `Infinity`. `StrictPrimitive.asDouble` kiểm tra `Double.isFinite(d)` và giới hạn độ dài từ vựng $\le 64$ ký tự.
6. **Kiểm tra chặt chẽ số nguyên và chống DoS:**
   - `StrictPrimitive.asInt()` và `asLong()` kiểm tra chuỗi số nguyên bản: nếu chứa dấu chấm (`.`), hoặc ký tự số mũ (`e`, `E`), lập tức từ chối với lỗi `BAD_REQUEST`.
   - Áp dụng bộ lọc độ dài từ vựng (lexical bounds) trước khi cấp phát số lớn: tối đa 11 ký tự cho số 32-bit và 20 ký tự cho số 64-bit.
   - Khi chuyển đổi số trong `convertStrictToJava`, sử dụng `asLong` và `asDouble` có kiểm tra chặt chẽ với ngữ cảnh vị trí, loại bỏ hoàn toàn cơ chế fallback tràn số sang `Double`. Bất kỳ số nguyên nào tràn 64-bit (`9223372036854775808`) hoặc số thực vô hạn (`1e309`) đều bị từ chối dứt khoát với `ProtocolSyntaxException(BAD_REQUEST)`.
   - Cắt ngắn thông điệp chẩn đoán lỗi không quá 32 ký tự (`cap(...)`), không phản hồi lại toàn bộ chuỗi số khổng lồ ra log hay thông điệp lỗi mạng.
7. **Phân biệt `getOptional` và `getNullable` trong `StrictObject`:**
   - `getOptional(key, context)`: Trả về `null` nếu trường vắng mặt (`absent`). Nếu trường có mặt nhưng mang giá trị `null` hiển thị (`{"quantum": null}`), lập tức ném `ProtocolSyntaxException(ErrorCode.BAD_REQUEST)`.
   - `getNullable(key)`: Trả về `null` khi trường vắng mặt hoặc mang giá trị `null` hiển thị, phục vụ cho các trường có ngữ nghĩa nullable hợp lệ.
8. **Kiểm tra kiểu dữ liệu cho tập hợp tùy chọn (`Strict Type Checking`):**
   - Loại bỏ hoàn toàn việc dùng `if (elem.isArray())` hoặc `if (elem.isObject())` âm thầm bỏ qua kiểu dữ liệu sai. Nếu một trường tùy chọn xuất hiện nhưng sai kiểu (ví dụ `options: []` hoặc `diagnostics: "none"`), hệ thống ném `ProtocolSyntaxException(ErrorCode.BAD_REQUEST)`.

---

## 4. CHI TIẾT SỬA ĐỔI THEO OWNER REVIEW LOOP 2 (FINAL STRICT-SCHEMA AUDIT)

Trong vòng đánh giá **Owner Review Loop 2**, toàn bộ 3 lỗi không đạt phát sinh từ bài test mở rộng `OwnerSchemaContractTest` (11 tests) và các yêu cầu kiểm định enum toàn diện đã được giải quyết:

### 4.1. Khắc phục Kiểm tra Trạng thái `GRAPH_SOLVE.status` (Owner Test 11)
- Áp dụng kiểm tra nghiêm ngặt `validateGraphSolveStatus` trong `SchemaBinder.bindGraphSolveResponse`.
- Trạng thái bắt buộc phải thuộc enum hiện có trong domain: `GraphSolveStatus` (`FOUND`, `NO_PATH`).
- Bất kỳ trạng thái lạ nào (như `"ALIEN"`) đều bị từ chối dứt khoát với `ProtocolSyntaxException(BAD_REQUEST)` ngay tại tầng phân tích schema, ngăn chặn rò rỉ ngoại lệ không kiểm soát `IllegalArgumentException` vào `DomainWireMapper`.

### 4.2. Khắc phục Kiểm tra Enum Bộ lọc Dataset `DATASET_LIST` (Owner Test 9)
- Bổ sung `validateDatasetFilterType`: chỉ chấp nhận `ALL`, `GRAPH`, `CPU`. Từ chối `"ALIEN"` với `ProtocolSyntaxException(BAD_REQUEST)`.
- Bổ sung `validateDatasetFilterVisibility`: chỉ chấp nhận `ALL`, `PRIVATE`, `PUBLIC`. Từ chối `"ALIEN"` với `ProtocolSyntaxException(BAD_REQUEST)`.
- Phân biệt rõ với các thao tác tạo/cập nhật dataset (`DATASET_CREATE`, `DATASET_UPDATE`, `DATASET_SET_VISIBILITY`, `DatasetDetailDto`, `DatasetSummaryDto`): các thao tác này sử dụng `validateDatasetType` (chỉ `GRAPH`, `CPU`) và `validateDatasetVisibility` (chỉ `PRIVATE`, `PUBLIC`), từ chối tuyệt đối giá trị `ALL`.

### 4.3. Khắc phục Mã Lỗi `ErrorPayload.code` không bị Âm thầm Ghi đè (Owner Test 10)
- Bổ sung phương thức `ErrorCode.validateErrorCode(String code)` kiểm tra chuỗi mã lỗi đối chiếu với toàn bộ 15 mã lỗi chuẩn quy định tại §10.
- Nếu mã lỗi nhận được không thuộc danh mục (ví dụ `"ALIEN"`), phương thức ném `ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "Mã lỗi không hợp lệ...")` thay vì âm thầm ép kiểu về `BAD_REQUEST`.

### 4.4. Kiểm định Toàn diện Toàn bộ Enum trong Giao thức (Audit All Enums)
- **Trace Đồ thị:**
  * `GraphTraceFrameType`: `validateGraphTraceFrameType` đối chiếu với 10 trạng thái chuẩn của domain (`INITIAL`, `PREPARE_HEURISTIC`, `START_SEARCH`, `SELECT_VERTEX`, `INSPECT_EDGE`, `FINISH_VERTEX`, `GOAL_REACHED`, `RECONSTRUCT_PATH`, `COMPLETE`, `NO_PATH`).
  * `GraphEdgeDecision`: `validateGraphEdgeDecision` đối chiếu với 7 quyết định của domain (`UPDATED`, `NOT_IMPROVED`, `TIE_REJECTED`, `ALREADY_SETTLED`, `A_STAR_PRUNED`, `SELF_LOOP`, `NONE`).
  * `GraphVertexStatus`: `validateGraphVertexStatus` đối chiếu với 5 trạng thái của domain (`UNVISITED`, `FRONTIER`, `CURRENT`, `SETTLED`, `UNREACHABLE_TO_GOAL`).
- **Trace Mô phỏng CPU:**
  * `CpuSimulationEventType`: `validateCpuSimulationEventType` đối chiếu với 12 sự kiện chuẩn của domain (`INITIALIZE`, `ARRIVAL`, `DISPATCH`, `PREEMPT`, `QUANTUM_EXPIRED`, `REQUEUE`, `DEMOTE`, `BOOST`, `COMPLETE`, `IDLE_START`, `IDLE_END`, `RETAIN`).
  * `CpuSimulationProcessStatus`: `validateCpuProcessStatus` đối chiếu với 4 trạng thái của domain (`NOT_ARRIVED`, `READY`, `RUNNING`, `COMPLETED`).
  * `CpuSimulationQueueOperation.Type`: `validateCpuQueueOperationType` đối chiếu với 5 thao tác hàng đợi của domain (`ADD_TAIL`, `ADD_HEAD`, `POLL_HEAD`, `REMOVE`, `CLEAR_AND_SET`).
- **Chẩn đoán Kiểm tra Dữ liệu:**
  * `DiagnosticSeverity`: `validateDiagnosticSeverity` đối chiếu với `InputDiagnostic.Severity` (`PARSE_ERROR`, `ERROR`, `WARNING`).
- **So sánh CPU (`CPU_COMPARE`):**
  * Ràng buộc chính xác 6 thuật toán chuẩn duy nhất (`FCFS`, `SJF`, `Priority`, `RR`, `SRTF`, `MLFQ`). Loại bỏ fallback index 0 cho thuật toán lạ trong `DomainWireMapper`.
  * Snapshot với thuật toán `"COMPARE"` chỉ được cho phép khi `allowCompareAlgorithm = true` (trong ngữ cảnh `CPU_COMPARE`), cấm tuyệt đối trong `CPU_TRACE`.

### 4.5. Khắc phục Chuyển đổi Số Đệ quy trong `reason.details`
- Thay thế các lời gọi `Double.parseDouble` và `Long.parseLong` không kiểm soát trong `convertStrictToJava` bằng `p.asDouble(loc)` và `p.asLong(loc)` có định danh vị trí chính xác.
- Bất kỳ số nguyên tràn 64-bit hoặc số thực không hữu hạn (`NaN`, `Infinity`, `1e309`) đều ném `ProtocolSyntaxException(BAD_REQUEST)`.

---

## 5. BẢNG DANH MỤC 21 OPERATIONS VÀ WIRE DTOS

Toàn bộ 21 thao tác của hệ thống được hiện thực đầy đủ lớp DTO tương ứng trong `com.algorithmstudio.protocol.dto`:

| Nhóm | Tên Operation | Cần Principal | DTO Request Payload | DTO Response Data |
|---|---|---|---|---|
| **Hệ thống & Xác thực** | `PING` | Không | `PingRequestDto` (empty `{}`) | `PingResponseDto` (`status: READY`, `serverTime`, `protocolVersion: 1`) |
| | `AUTH_REGISTER` | Không | `RegisterRequestDto` (`username`, `password`, `fullName`, `gender`, `dob`) | `AuthProfileResponseDto` (`profile: PublicProfileDto`) |
| | `AUTH_LOGIN` | Không | `LoginRequestDto` (`username`, `password`) | `AuthProfileResponseDto` (`profile: PublicProfileDto`) |
| | `AUTH_ME` | Có | `EmptyPayloadDto` (`{}`) | `AuthProfileResponseDto` (`profile: PublicProfileDto`) |
| | `AUTH_LOGOUT` | Có | `EmptyPayloadDto` (`{}`) | `SuccessResponseDto` (`success: true`) |
| | `PROFILE_UPDATE` | Có | `ProfileUpdateRequestDto` (`fullName`, `gender`, `dob`) | `AuthProfileResponseDto` (`profile: PublicProfileDto`) |
| | `PASSWORD_CHANGE` | Có | `PasswordChangeRequestDto` (`currentPassword`, `newPassword`) | `SuccessResponseDto` (`success: true`) |
| **Kiểm tra dữ liệu** | `GRAPH_VALIDATE` | Có | `GraphInputDto` (`algorithm`, `mode`, `source`, `destination`, `nodes`, `edges`) | `ValidationResponseDto` (`valid: boolean`, `diagnostics: List<FieldDiagnosticDto>`) |
| | `CPU_VALIDATE` | Có | `CpuInputDto` (`algorithm`, `processes`, `quantum`, `priorityMode`, `mlfqQ0`..`Q2`, `mlfqBoost`) | `ValidationResponseDto` (`valid: boolean`, `diagnostics: List<FieldDiagnosticDto>`) |
| **Giải thuật Đồ thị** | `GRAPH_SOLVE` | Có | `GraphInputDto` | `GraphSolveResponseDto` (`status`, `path`, `pathEdgeIds`, `totalCost`, `edges`, v.v.) |
| | `GRAPH_TRACE` | Có | `GraphTraceRequestDto` (phẳng: GraphInput + `options`) | `GraphTraceResponseDto` (`solveResult`, `frames`, `options`) |
| **Giải thuật CPU** | `CPU_SCHEDULE` | Có | `CpuInputDto` | `CpuScheduleResponseDto` (`segments`, `metrics`, `avgWait`, `makespan`, v.v.) |
| | `CPU_COMPARE` | Có | `CpuCompareInputDto` (CpuInput lược bỏ algorithm) | `CpuCompareResponseDto` (6 algorithms, phân hạng thi đấu 113, badges, snapshot) |
| | `CPU_TRACE` | Có | `CpuInputDto` | `CpuTraceResponseDto` (`snapshot`, `frames`, `checkpoints`, `response`, counters) |
| **Quản lý Datasets** | `DATASET_LIST` | Có | `DatasetListRequestDto` (`type`, `visibility`, `search`, `page`, `pageSize`) | `DatasetListResponseDto` (`items: DatasetSummaryDto[]`, `total`, `page`, `pageSize`) |
| | `DATASET_GET` | Có | `DatasetGetRequestDto` (`datasetId`) | `DatasetDetailDto` (14 trường phẳng, metadata, `canonicalData`, `configMetadata`) |
| | `DATASET_LOAD` | Có | `DatasetLoadRequestDto` (`datasetId`, `idempotencyKey`) | `DatasetDetailDto` (tăng số lượt sử dụng) |
| | `DATASET_CREATE` | Có | `DatasetCreateRequestDto` (idempotencyKey, type, title, description, visibility, canonicalData, configMetadata) | `DatasetDetailDto` (dataset mới tạo) |
| | `DATASET_UPDATE` | Có | `DatasetUpdateRequestDto` (idempotencyKey, datasetId, version, title, description, visibility, canonicalData, configMetadata) | `DatasetDetailDto` (phiên bản mới) |
| | `DATASET_DELETE` | Có | `DatasetDeleteRequestDto` (`datasetId`) | `SuccessResponseDto` (`success: true`) |
| | `DATASET_SET_VISIBILITY` | Có | `DatasetSetVisibilityRequestDto` (`datasetId`, `version`, `visibility`) | `DatasetSummaryDto` (phiên bản cập nhật visibility) |

---

## 6. DANH MỤC LỖI CHUẨN VÀ MÃ TRẢ VỀ (ERROR CATALOG §10)

Hệ thống mã lỗi chuẩn được định nghĩa đầy đủ tại `ErrorCode.java`:

| Mã lỗi (`ErrorCode`) | HTTP Equivalent | Retryable Default | Ý nghĩa và kịch bản áp dụng |
|---|---|---|---|
| `BAD_REQUEST` | 400 | False | Cú pháp JSON sai, trường thiếu/thừa, sai kiểu dữ liệu, vi phạm giới hạn kích thước |
| `UNSUPPORTED_VERSION` | 400 | False | Phiên bản giao thức không được hỗ trợ (chỉ chấp nhận $v=1$) |
| `UNKNOWN_OPERATION` | 400 | False | Thao tác không tồn tại trong danh mục 21 operations |
| `VALIDATION_FAILED` | 422 | False | Dữ liệu giải thuật không thỏa mãn nghiệp vụ (chu trình âm, đỉnh cô lập) |
| `UNAUTHENTICATED` | 401 | False | Thao tác yêu cầu đăng nhập nhưng phiên chưa xác thực danh tính |
| `INVALID_CREDENTIALS` | 401 | False | Tên đăng nhập hoặc mật khẩu không chính xác |
| `USERNAME_TAKEN` | 409 | False | Tên người dùng đã được đăng ký bởi tài khoản khác |
| `FORBIDDEN` | 403 | False | Không có quyền thao tác trên tài nguyên của người dùng khác |
| `NOT_FOUND` | 404 | False | Không tìm thấy dataset, tài nguyên được yêu cầu |
| `CONFLICT` | 409 | False | Xung đột phiên bản optimistic locking (`version` mismatch khi update dataset) |
| `RESOURCE_LIMIT` | 429 | False | Vượt quá giới hạn tài nguyên tính toán hoặc bộ nhớ |
| `SERVER_BUSY` | 503 | True | Server đang bận xử lý hàng đợi tác vụ nặng |
| `TIMEOUT` | 504 | True | Quá thời gian thực thi tác vụ giải thuật |
| `DATABASE_UNAVAILABLE` | 503 | True | Mất kết nối cơ sở dữ liệu tạm thời |
| `INTERNAL_ERROR` | 500 | False | Lỗi hệ thống nội bộ không lường trước |

---

## 7. KẾT QUẢ KIỂM THỬ THỰC TẾ (REAL JUNIT VERIFICATION)

Toàn bộ các test suite đều là các bài kiểm tra thực tế, không dùng mock hay giả lập kết quả:

### 7.1. Lệnh kiểm thử hợp đồng của Chủ dự án (Owner Contract Test)
```bash
.\mvnw.cmd test -pl protocol -Dtest=OwnerSchemaContractTest
```
- **Kết quả:** `Tests run: 11, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.105 s`
- **Chi tiết 11 test case độc lập:**
  1. `explicitNullQuantumIsNotAnOmittedDefault`: Xác nhận `quantum: null` bị từ chối, không bị coi là giá trị mặc định bỏ qua.
  2. `metadataArrayCannotSilentlyBecomeAnEmptyObject`: Xác nhận `configMetadata: []` bị từ chối dứt khoát, không bị âm thầm chuyển thành `{}`.
  3. `metadataUnknownFieldsAreRejected`: Xác nhận trường lạ `admin: true` trong `configMetadata` bị từ chối theo whitelist.
  4. `metadataIntegerOverflowCannotBecomeFloatingPoint`: Xác nhận số nguyên tràn 64-bit (`9223372036854775808`) bị từ chối, không bị chuyển thành số thực `Double`.
  5. `missingPriorityIsRejectedForPriorityAndCompare`: Xác nhận thiếu trường `priority` bị từ chối với giải thuật `Priority` và `CPU_COMPARE`.
  6. `unsupportedAlgorithmAndPriorityEnumAreRejected`: Xác nhận giải thuật `INVENTED` và chế độ `HIGHER_HIGHER` bị từ chối.
  7. `graphWireRejectsNoncanonicalObjectEdges`: Xác nhận cạnh đồ thị dạng object bị từ chối, chỉ chấp nhận mảng tuple `[u, v, weight]`.
  8. `normativeFlatDatasetDetailResponseIsDecodable`: Xác nhận phản hồi phẳng chuẩn của `DatasetDetailDto` giải mã thành công không lỗi.
  9. `datasetFilterEnumsAreStrict`: Xác nhận bộ lọc `type` và `visibility` với giá trị `"ALIEN"` trong `DATASET_LIST` bị từ chối với `ProtocolSyntaxException`.
  10. `unrecognizedErrorCodesAreNotSilentlyRewritten`: Xác nhận mã lỗi lạ `"ALIEN"` bị từ chối, không bị âm thầm viết lại thành `BAD_REQUEST`.
  11. `graphResponseStatusMustBelongToTheExistingDomainEnum`: Xác nhận trạng thái phản hồi đồ thị `"ALIEN"` bị từ chối với `ProtocolSyntaxException`, bắt buộc phải thuộc domain enum `GraphSolveStatus`.

### 7.2. Lệnh kiểm thử toàn bộ Module `protocol`
```bash
.\mvnw.cmd test -pl protocol
```
- **Kết quả:** `Tests run: 55, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 2.153 s`
- **Bảng tổng hợp các Test Suite:**
  | Test Suite | Số Test | Failures | Errors | Chức năng kiểm thử |
  |---|---|---|---|---|
  | `OwnerSchemaContractTest` | 11 | 0 | 0 | 11 bài kiểm tra hợp đồng nghiêm ngặt do Chủ dự án cung cấp |
  | `DomainWireRoundtripTest` | 9 | 0 | 0 | Vòng lặp hai chiều Domain $\leftrightarrow$ Wire cho Graph, CPU, Trace, Replay, hòa hạng 1-1-3, checkpoint cadence 0/128, PublicProfile zero-secrets, từ chối HIGHER_HIGHER |
  | `StrictJsonCodecNegativeTest` | 18 | 0 | 0 | Kiểm thử phủ định: UTF-8 hỏng, độ sâu > 64, duplicate keys, unknown fields, trailing input, NaN, số thực cho int, tràn số nguyên, giới hạn token, enum lồng nhau (Graph/CPU trace/delta/queue/severity), bộ lọc dataset, overflow trong details, COMPARE trong trace |
  | `OperationsAndEnvelopesTest` | 4 | 0 | 0 | Vòng lặp Request/Response cho 21 operations, kiểm tra error catalog 15 mã lỗi và retryable flags |
  | `FramingTest` | 9 | 0 | 0 | Kiểm thử đóng khung 4-byte BE, giới hạn kích thước khung (32 KiB, 4 MiB, 16 MiB), kiểm tra trước khi cấp phát bộ nhớ, cắt ngắn header/body, clean EOF |
  | `ProtocolModelTest` | 4 | 0 | 0 | Kiểm tra tính bất biến và toàn vẹn của mô hình giao thức cơ bản |
  | **Tổng cộng** | **55** | **0** | **0** | **PASS 100%** |

### 7.3. Lệnh kiểm thử toàn bộ Reactor Multi-Module
```bash
.\mvnw.cmd test
```
- **Kết quả Reactor Summary:**
  * `AlgoVisual - Multi-Module Reactor`: SUCCESS
  * `AlgoVisual - Protocol Module`: SUCCESS (55 tests pass)
  * `AlgoVisual - Algorithm Core Module`: SUCCESS (10 tests pass, bao gồm hơn 1.000 assertions kiểm tra FCFS, SJF, Priority, RR, SRTF, MLFQ, Dijkstra, A*)
  * `AlgoVisual - Server Module`: SUCCESS (2 smoke tests pass)
  * `AlgoVisual - Client Module`: SUCCESS (2 smoke tests pass)
- **Tổng số tests toàn reactor:** **69 tests run, 0 failures, 0 errors, 0 skipped.**

---

## 8. DANH SÁCH TẬP TIN TRIỂN KHAI VÀ CHỈNH SỬA

Tất cả các tập tin dưới đây được tạo mới hoặc cập nhật nằm hoàn toàn trong phạm vi cho phép (`protocol/**` và `docs/backend/BE_02_REPORT.md`):

### A. Module `protocol` (`protocol/src/main/java/com/algorithmstudio/`)
1. **Error Catalog & Exceptions:**
   - `protocol/error/ErrorCode.java`: 15 mã lỗi chuẩn với cờ retryable theo §10; bổ sung `validateErrorCode` từ chối mã lỗi lạ.
   - `protocol/error/ProtocolException.java`: Lớp cơ sở ngoại lệ giao thức.
   - `protocol/error/FramingException.java`: Ngoại lệ tầng giao vận nhị phân với enum `Reason`.
   - `protocol/error/ProtocolSyntaxException.java`: Ngoại lệ tầng cú pháp JSON schema với `ErrorCode`.
2. **Framing Layer:**
   - `protocol/frame/FrameLimits.java`: Hằng số giới hạn khung (32 KiB, 4 MiB, 16 MiB, 2 MiB, 4 bytes BE).
   - `protocol/frame/FrameReader.java`: Đọc an toàn theo luồng, kiểm tra kích thước trước khi cấp phát bộ đệm.
   - `protocol/frame/FrameWriter.java`: Đóng khung 4-byte BE độ dài và ghi dữ liệu ra luồng.
3. **Envelopes & Diagnostics:**
   - `protocol/envelope/OperationType.java`: Danh mục 21 operations với cờ `requiresPrincipal`.
   - `protocol/envelope/RequestEnvelope.java`: Envelope yêu cầu chuẩn v1.
   - `protocol/envelope/ResponseEnvelope.java`: Envelope phản hồi chuẩn v1.
   - `protocol/envelope/ErrorPayload.java`: Cấu trúc lỗi mạng chuẩn theo §10; kiểm tra strict array cho `details`.
   - `protocol/envelope/FieldDiagnosticDto.java`: Chẩn đoán lỗi kiểm tra nghiệp vụ cấp trường.
   - `protocol/envelope/ValidationResponseDto.java`: Phản hồi kết quả hợp lệ / danh sách chẩn đoán.
4. **Auth DTOs (`protocol/dto/auth/`):**
   - `PingRequestDto.java`, `PingResponseDto.java`, `EmptyPayloadDto.java`, `SuccessResponseDto.java`.
   - `RegisterRequestDto.java`, `LoginRequestDto.java`, `AuthProfileResponseDto.java`.
   - `ProfileUpdateRequestDto.java`, `PasswordChangeRequestDto.java`, `PublicProfileDto.java`.
5. **Dataset DTOs (`protocol/dto/dataset/`):**
   - `DatasetSummaryDto.java`, `DatasetDetailDto.java` (cấu trúc phẳng 14 trường).
   - `DatasetListRequestDto.java`, `DatasetListResponseDto.java`.
   - `DatasetGetRequestDto.java`, `DatasetLoadRequestDto.java`.
   - `DatasetCreateRequestDto.java`, `DatasetUpdateRequestDto.java`.
   - `DatasetDeleteRequestDto.java`, `DatasetSetVisibilityRequestDto.java`.
6. **Graph DTOs (`protocol/dto/graph/`):**
   - `GraphEdgeInputDto.java` (custom serializer/deserializer cho mảng tuple 3 phần tử `[u, v, weight]`), `GraphEdgeWireDto.java`, `GraphTraceOptionsDto.java`.
   - `GraphInputDto.java`, `GraphSolveResponseDto.java`.
   - `GraphVertexStateDto.java`, `GraphFrontierItemDto.java`, `GraphTraceFrameDto.java`.
   - `GraphTraceRequestDto.java`, `GraphTraceResponseDto.java`.
7. **CPU DTOs (`protocol/dto/cpu/`):**
   - `ProcessInputDto.java`, `CpuInputDto.java`, `CpuCompareInputDto.java`.
   - `GanttSegmentDto.java`, `ProcessMetricDto.java`, `CpuScheduleResponseDto.java`.
   - `CpuAlgorithmMetricEntryDto.java`, `CpuCompareResponseDto.java`.
   - `CpuSimulationProcessSnapshotDto.java`, `CpuSimulationSnapshotDto.java`.
   - `CpuSimulationReasonDto.java`, `CpuSimulationEventDto.java`.
   - `ProcessStateDeltaDto.java`, `CpuSimulationQueueOperationDto.java`.
   - `CpuSimulationDeltaDto.java`, `CpuSimulationCheckpointDto.java`.
   - `CpuSimulationFrameDto.java`, `CpuTraceResponseDto.java`.
8. **Strict Codec & Parser (`protocol/codec/`):**
   - `StrictElement.java`, `StrictObject.java` (`getOptional` cấm null và `getNullable`), `StrictArray.java`, `StrictPrimitive.java` (giới hạn từ vựng chống DoS), `StrictNull.java`.
   - `StrictJsonParser.java`: Bộ giải mã kiểm soát độ sâu 64 cấp, cấm duplicate keys, cấm trailing characters.
   - `StrictJsonSerializer.java`: Bộ tuần tự hóa UTF-8 với đăng ký tuple serializer cho `GraphEdgeInputDto`.
   - `ProtocolJsonCodec.java`: Entry point giải mã request và response.
   - `SchemaBinder.java`: Kiểm tra whitelist, kiểm tra kiểu dữ liệu, xác thực giải thuật/enum với domain enums, xử lý metadata theo loại, chuyển đổi an toàn cho 21 operations.
   - `DomainWireMapper.java`: Ánh xạ hai chiều giữa Domain và Wire DTOs; bao gồm phục hồi nghịch đảo `mapDtoToCpuComparisonResult`.
9. **Mô hình Domain hỗ trợ phục hồi (`model/`):**
   - `model/CpuComparisonResult.java`: Bổ sung pure factory `restore(...)` phục hồi kết quả so sánh không cần engine tính toán lại.
10. **Test Suites (`protocol/src/test/java/com/algorithmstudio/`):**
    - `codec/OwnerSchemaContractTest.java` (11 tests hợp đồng chuẩn của Chủ dự án).
    - `codec/DomainWireRoundtripTest.java` (9 tests roundtrip và kiểm tra enum).
    - `codec/StrictJsonCodecNegativeTest.java` (18 tests phủ định toàn diện).
    - `envelope/OperationsAndEnvelopesTest.java` (4 tests envelope và error catalog).
    - `frame/FramingTest.java` (9 tests framing và giới hạn bộ đệm).
    - `ProtocolModelTest.java` (4 tests mô hình giao thức).

### B. Báo cáo Kỹ thuật (`docs/backend/`)
- `docs/backend/BE_02_REPORT.md` (Tập tin hiện tại).

---

## 9. GIỚI HẠN KỸ THUẬT VÀ PHÂN ĐỊNH LỘ TRÌNH (ROADMAP BOUNDARIES)

Để đảm bảo tính trung thực kỹ thuật và tuân thủ chặt chẽ ranh giới phân định nhiệm vụ trong `docs/TODO_Backend.md`:

1. **Phạm vi hoàn thành thực tế của BE-02:**
   - Đã hoàn thành 100% định nghĩa cấu trúc gói tin (DTOs), đóng khung phân đoạn nhị phân (Framing), phân tích cú pháp nghiêm ngặt (Strict JSON Codec), kiểm tra tính hợp lệ của schema (Schema Binding), và bộ ánh xạ hai chiều giữa Domain và DTO (DomainWireMapper).
   - **Tầng Codec hiện tại hoạt động ở chế độ văn bản thuần (Plaintext only).**
2. **Những nội dung chưa triển khai (bảo lưu theo đúng lộ trình):**
   - **Tầng Mật mã học (BE-03 Security & Cryptographic Handshake Layer - CHƯA TRIỂN KHAI):** Tầng mật mã học chưa được thực hiện tại BE-02. Thiết kế chuẩn của hệ thống theo `PROTOCOL_V1.md` quy định sử dụng:
     * **RSA-3072** bất đối xứng cho xác thực máy chủ và bắt tay trao đổi khóa bí mật.
     * **AES-256-GCM** với directional random keys và HMAC confirmations cho kênh truyền mã hóa đối xứng.
     * **KHÔNG sử dụng HKDF** (hệ thống sử dụng cơ chế trao đổi trực tiếp directional secret keys).
     * **KHÔNG sử dụng Noise Protocol**.
   - **Tầng Socket Server & Bộ điều phối yêu cầu (BE-04 Socket Server & Request Dispatcher - CHƯA TRIỂN KHAI):** Chưa triển khai socket listener đa luồng (`ServerSocket` / NIO channel), quản lý kết nối đồng thời, worker thread pool, hay cơ chế timeout tác vụ tính toán nặng.
   - **Tầng Cơ sở dữ liệu (BE-05 PostgreSQL Database & Flyway Migrations - CHƯA TRIỂN KHAI):** Chưa triển khai kết nối cơ sở dữ liệu, HikariCP pool, bảng quan hệ người dùng và dataset, hay Flyway migrations. Thiết kế chuẩn sử dụng PostgreSQL theo `TODO_Backend.md`, **tuyệt đối không sử dụng SQLite**.
3. **Tuân thủ quy tắc quản lý phiên bản:**
   - Không can thiệp mã nguồn ngoài module `protocol`.
   - Không tự ý chỉnh sửa tài liệu tiến độ chung (`docs/TODO_Backend.md` hay checkpoints).
   - Không thực hiện lệnh `git commit` hay `git reset`.

---

## 10. KẾT LUẬN

Hạng mục **BE-02** đã hoàn tất kiểm định nghiêm ngặt toàn bộ schema và vượt qua 100% các bài kiểm tra:
* Bộ kiểm thử độc lập `OwnerSchemaContractTest` (11/11 tests) đạt **100% PASS**.
* Bộ kiểm thử module `protocol` (55/55 tests) đạt **100% PASS**.
* Toàn bộ Multi-Module Reactor (69 tests) đạt **100% PASS** với thời gian build $\sim 6.1\text{ s}$.

Báo cáo này được cập nhật đầy đủ, chính xác, không đưa ra tuyên bố nghiệm thu sớm và phản ánh đúng trạng thái thực tế: **Đang chờ Chủ dự án duyệt (Awaiting Owner Review)**.

## Owner closeout — 2026-10-07 18:45 Asia/Saigon
Accepted after two Antigravity refactor loops and independent review of schema, typed numeric conversion, framing allocation limits, public-profile isolation, lossless Graph/CPU/Compare/trace mapping. Owner restored mandatory nonnullable GRAPH_SOLVE path/pathEdgeIds in two lines; independent missing/null regression cases added without weakening delegated tests. Final owner command .\mvnw.cmd -q test EXIT0: protocol56 (owner contract12), core10, server2, client2 =70 JUnit tests, zero failures/errors/skips. Delegated55/69 figures above precede this owner correction. BE-02 DONE; BE-03 unlocked. Codec remains plaintext until BE-03 secure channel is integrated, no backend/auth/DB completion claimed.
