# Giao thức mạng AlgoVisual v1 (PROTOCOL_V1)

**Trạng thái tài liệu:** Đặc tả kỹ thuật; OPERATION_SCHEMAS.md có ưu tiên khi khác biệt
**Phiên bản:** 1.0.0  
**Ngày lập dự thảo:** 2026-10-07  
**Phạm vi áp dụng:** **CHỈ TRIỂN KHAI VÀ KIỂM THỬ LOCALHOST (127.0.0.1)**  
*(Yêu cầu chạy trên hai máy qua LAN/Internet theo đề tài được ghi nhận và hoãn lại để nghiệm thu ở pha sau; không tuyên bố hoàn thành môi trường hai máy bằng kiểm thử localhost).*  
**Kiến trúc:** Client JavaFX ↔ Socket TCP (Port 5050) ↔ Server Java Headless, Mã hóa lai RSA 3072 / AES-256 GCM, Cơ sở dữ liệu PostgreSQL 18  

---

## 1. Tổng quan kiến trúc & Phân định ranh giới

```
+-------------------------------------------------------------------------+
|                              JAVAFX CLIENT                              |
|  - UI Views / Controllers (Graph, CPU, Compare, Simulation, Datasets)   |
|  - Input Parsing (JSON / CSV / Plaintext / XML) & Format Helper         |
|  - Trace Replay Player (Timeline, Stepping, Speed, Interpolation)       |
|  - Remote Client Proxy (Sequential Transport, Generation Matching)      |
+-------------------------------------------------------------------------+
                                    |
            Framed TCP Socket (Localhost 127.0.0.1:5050)
        [Length Prefix (4B) + Encrypted Body (Header AAD + Ciphertext + Tag)]
                                    |
+-------------------------------------------------------------------------+
|                               JAVA SERVER                               |
|  - TCP Acceptor Loop & Connection Handlers (Max 8 connections)          |
|  - Hybrid Crypto Engine (RSA-3072 OAEP Handshake + AES-256 GCM Session) |
|  - Dispatcher & Authentication Interceptor (Principal per Socket)       |
|  - Compute Thread Pool (4 Workers, Bounded Queue 16, Deadline Guard)    |
|  - Algorithm Core (Dijkstra, A*, FCFS, SJF, Priority, RR, SRTF, MLFQ)   |
|  - PostgreSQL Persistence (HikariCP, Users, Datasets, Idempotency)      |
+-------------------------------------------------------------------------+
```

1. **Ranh giới tính toán:** Toàn bộ validation nghiệp vụ, 6 thuật toán CPU, 2 thuật toán đồ thị, so sánh CPU và sinh simulation trace bắt buộc nằm ở Server. Client không chứa mã nguồn tính toán thuật toán, không dùng engine local làm fallback khi mất kết nối.
2. **Danh tính kết nối:** Mỗi kết nối socket TCP có phiên mã hóa và Principal riêng. Server không tin cậy `userId` do Client khai báo; mọi thao tác đều dựa trên Principal được xác thực của chính kết nối đó.

---

## 2. Framing và Đóng gói tầng truyền dẫn (Transport & Framing)

### 2.1 Định dạng Khung tin (TCP Frame Structure)

Mọi khung tin trao đổi qua socket TCP sử dụng cấu trúc:

```
+--------------------------+----------------------------------------------------+
| Length Prefix (4 bytes)  | Frame Body (Handshake Plaintext / Encrypted Frame) |
| Big-Endian Signed Int    | (Độ dài byte chính xác bằng giá trị Length Prefix) |
+--------------------------+----------------------------------------------------+
```

1. **Prefix độ dài:** Số nguyên 32-bit có dấu ở định dạng Big-Endian (`java.io.DataInputStream.readInt()` / `readFully()`).
2. **Quy tắc đọc khung:** Bên nhận bắt buộc đọc đủ 4 byte prefix, kiểm tra hợp lệ độ dài trước khi cấp phát bộ nhớ đệm, sau đó dùng `readFully` để đọc toàn bộ thân khung. Một lần `read()` của socket không tương ứng một khung tin.
3. **Giới hạn kích thước khung (Frame Size Limits - bao gồm cả Header và Tag):**
   - **Handshake Frame (Khung bắt tay):** Tối đa **32 KiB** (32,768 bytes).
   - **Request Frame (Khung yêu cầu):** Tối đa **4 MiB** (4,194,304 bytes).
   - **Response Frame (Khung phản hồi):** Tối đa **16 MiB** (16,777,216 bytes).
   - **Giới hạn file nhập liệu cục bộ tại Client:** Tối đa **2 MiB** (2,097,152 bytes).
4. **Xử lý vi phạm độ dài:**
   - Nếu `Length <= 0` hoặc `Length > MaxFrameSize`: Ngay lập tức từ chối, đóng kết nối socket, không phân bổ buffer, ghi log cảnh báo bảo mật.

### 2.2 Quy cách định dạng JSON UTF-8 & Strict Schema Enforcement

- **Độ sâu lồng nhau tối đa (Max Nesting Depth):** 64 cấp.
- **Tính toàn vẹn cú pháp:** Từ chối tuyệt đối JSON lỗi cú pháp, duplicate key, trailing content sau object đóng.
- **Ràng buộc số:** Cấm `NaN`, `Infinity`, `-Infinity`. Không chấp nhận số nguyên bị tràn hoặc số thập phân ở các trường định nghĩa số nguyên.
- **Ràng buộc Strict Schema Whitelist:**
  - **Mọi trường lạ/thừa không thuộc whitelist DTO quy định BẮT BUỘC bị từ chối với mã lỗi `BAD_REQUEST`.**
  - Không được bỏ qua (ignore) các trường lạ; không cho phép cấu hình lỏng lẻo.

---

## 3. Cấu trúc Phong bì thông điệp (Envelope Schemas)

### 3.1 Request Envelope

```json
{
  "version": 1,
  "requestId": "550e8400-e29b-41d4-a716-446655440000",
  "operation": "CPU_SCHEDULE",
  "payload": { ... }
}
```

| Trường | Kiểu dữ liệu | Bắt buộc | Ràng buộc |
|---|---|---|---|
| `version` | `Integer` | Có | Cố định là `1`. Sai version trả về `UNSUPPORTED_VERSION`. |
| `requestId` | `String (UUID)` | Có | UUID v4 chuẩn (36 ký tự). |
| `operation` | `String` | Có | Thuộc danh mục 21 operations hợp lệ. Sai trả về `UNKNOWN_OPERATION`. |
| `payload` | `Object` | Có | Đối tượng JSON tham số; không chứa trường lạ ngoài schema operation. |

### 3.2 Response Envelope

```json
{
  "version": 1,
  "requestId": "550e8400-e29b-41d4-a716-446655440000",
  "ok": true,
  "data": { ... },
  "error": null
}
```

Khi có lỗi (`ok: false`):
```json
{
  "version": 1,
  "requestId": "550e8400-e29b-41d4-a716-446655440000",
  "ok": false,
  "data": null,
  "error": {
    "code": "VALIDATION_FAILED",
    "message": "Dữ liệu đầu vào thuật toán không hợp lệ.",
    "details": [
      {
        "field": "processes[1].arrival",
        "severity": "ERROR",
        "message": "Thời điểm đến (arrival) phải >= 0."
      }
    ],
    "retryable": false
  }
}
```

### 3.3 Cấu trúc Chi tiết Lỗi & Quy tắc `retryable`

| Trường | Kiểu dữ liệu | Bắt buộc | Mô tả |
|---|---|---|---|
| `code` | `String` | Có | Mã lỗi tiêu chuẩn thuộc Catalog lỗi (Mục 10). |
| `message` | `String` | Có | Thông báo lỗi tiếng Việt thân thiện với người dùng. |
| `details` | `Array<FieldDiagnostic>` | Không | Danh sách chi tiết lỗi theo trường dữ liệu. |
| `retryable` | `Boolean` | Có | Gợi ý Client có thể tự động thử lại yêu cầu mà không đổi tham số hay không. |

**Quy tắc bất biến cho `retryable`:**
- `CONFLICT` có `retryable: false` đối với thử lại mù (blind retry) không đổi dữ liệu. Khi gặp `CONFLICT`, Client/người dùng bắt buộc phải nạp lại dữ liệu mới nhất, cập nhật `version`, hoặc xác nhận lại ý định sửa đổi; tuyệt đối không tự động retry cùng một payload cũ.
- Lỗi cú pháp/nghiệp vụ (`BAD_REQUEST`, `VALIDATION_FAILED`, `UNAUTHENTICATED`, `FORBIDDEN`, `NOT_FOUND`, `RESOURCE_LIMIT`): `retryable: false`.
- Chỉ các lỗi tạm thời (`SERVER_BUSY`, `TIMEOUT`, `DATABASE_UNAVAILABLE`): `retryable: true`.
- Không làm lộ stacktrace Java, câu lệnh SQL, mã băm, muối, hoặc khóa bảo mật trong thông báo lỗi.

---

## 4. Đặc tả Cơ chế Bắt tay & Mã hóa lai RSA / AES (Hybrid Cryptography)

### 4.1 Quy trình Bắt tay & Thiết lập Khóa (Handshake Protocol)

Để loại bỏ hoàn toàn sự phụ thuộc vòng (circular dependency), **`sessionId` được Server sinh ngẫu nhiên và gửi ngay trong `SERVER_HELLO` (Frame 1) trước khi bất kỳ thao tác AES nào diễn ra.**

```
+-----------------------------------------------------------------------------------------+
|                               QUY TRÌNH BẮT TAY MÃ HÓA (HANDSHAKE)                      |
|                                                                                         |
|    CLIENT                                                                   SERVER      |
|      |                                                                         |        |
|      |  1. TCP Connect (127.0.0.1:5050)                                        |        |
|      |========================================================================>|        |
|      |                                                                         |        |
|      |  2. Frame 1: SERVER_HELLO (Plaintext, <= 32 KiB)                        |        |
|      |<------------------------------------------------------------------------|        |
|      |     Raw bytes H = transmitted UTF-8 JSON bytes (không re-serialize)     |        |
|      |     { version: 1, sessionId: UUID, serverNonce: B64, pubKeyDer: B64 }   |        |
|      |                                                                         |        |
|      |  -- CLIENT VERIFICATION --                                              |        |
|      |  a. Tính SHA-256(pubKeyDer nhị phân). So sánh với 'server.public_key_pin'|        |
|      |     Nếu không khớp hoặc cấu hình chứa placeholder: FAIL FAST, NGẮT NGAY.|        |
|      |  b. Sinh clientNonce (32B), aesKeyC2S (32B), aesKeyS2C (32B),           |        |
|      |     clientNoncePrefix (4B), serverNoncePrefix (4B) bằng SecureRandom.   |        |
|      |  c. Đóng gói Binary Layout 138B, mã hóa RSA-3072 OAEP SHA-256 -> K (384B)|       |
|      |                                                                         |        |
|      |  3. Frame 2: CLIENT_KEY_EXCHANGE (Plaintext Framing, thân là K = 384B)  |        |
|      |------------------------------------------------------------------------>|        |
|      |                                                                         |        |
|      |                                         -- SERVER GIẢI MÃ & THIẾT LẬP --|        |
|      |                                         a. Giải mã K bằng RSA PrivKey   |        |
|      |                                         b. Kiểm tra Magic 'AV',         |        |
|      |                                            xác minh transcriptHash =    |        |
|      |                                            SHA-256(H).                  |        |
|      |                                                                         |        |
|      |  4. Frame 3: SERVER_FINISHED (AES-256 GCM, Direction 0x02, Seq = 0)     |        |
|      |<------------------------------------------------------------------------|        |
|      |     verifyData = HMAC-SHA256(aesKeyS2C, "ALGOVISUAL_V1_SERVER_FINISHED" |        |
|      |                  || TranscriptDigest)                                   |        |
|      |                                                                         |        |
|      |  -- CLIENT VERIFY SERVER_FINISHED (Seq = 0, Constant-time isEqual) --   |        |
|      |                                                                         |        |
|      |  5. Frame 4: CLIENT_ACK (AES-256 GCM, Direction 0x01, Seq = 0)          |        |
|      |------------------------------------------------------------------------>|        |
|      |     verifyData = HMAC-SHA256(aesKeyC2S, "ALGOVISUAL_V1_CLIENT_ACK"      |        |
|      |                  || TranscriptDigest)                                   |        |
|      |                                                                         |        |
|      |  ==== BẮT TAY HOÀN TẤT: BẮT ĐẦU RPC (Sequence tiếp theo bắt đầu từ 1) ====        |
|      |                                                                         |        |
+-----------------------------------------------------------------------------------------+
```

### 4.2 Định nghĩa Chuẩn xác của Transcript và Dữ liệu Xác minh (Transcript Specification)

1. **Chuỗi Byte Gốc $H$ và Khối Khóa $K$:**
   - **$H$:** Toàn bộ chuỗi byte UTF-8 gốc của payload thông điệp `SERVER_HELLO` đúng như đã truyền tải trên dây mạng (raw transmitted bytes). **Tuyệt đối không phân tích rồi serialize lại JSON (no JSON re-serialization)** để tránh khác biệt khoảng trắng hoặc thứ tự thuộc tính.
   - Nội dung JSON của $H$ ràng buộc trực tiếp:
     ```json
     {
       "version": 1,
       "sessionId": "550e8400-e29b-41d4-a716-446655440000",
       "serverNonce": "<32 bytes Base64>",
       "serverPublicKeyDer": "<Base64 X.509 SubjectPublicKeyInfo>"
     }
     ```
     Mọi tham số `version`, `sessionId`, `serverNonce` đều được liên kết mã hóa chặt chẽ qua mã băm của $H$.
   - **$K$:** Chính xác 384 bytes ciphertext RSA-3072 của khung `CLIENT_KEY_EXCHANGE`.
2. **Đầu vào Transcript (Transcript Input):**
   Chuỗi byte đầu vào để băm transcript được ghép nối chuẩn hóa theo quy tắc:
   $$\text{TranscriptInput} = \text{uint32}(\text{len}(H)) \parallel H \parallel \text{uint32}(\text{len}(K)) \parallel K$$
   *(Trong đó $\text{uint32}(x)$ là 4 bytes số nguyên không âm ở định dạng Big-Endian biểu diễn độ dài của mảng byte).*
3. **Mã băm Transcript Chuẩn (Canonical Transcript Digest):**
   $$\text{TranscriptDigest} = \text{SHA-256}(\text{TranscriptInput}) \quad (32 \text{ bytes nhị phân})$$
4. **Nhãn Phân vùng Miền & Payload FINISHED / ACK (Domain Labels & Verification):**
   - **`SERVER_FINISHED` (Server→Client, Seq = 0):**
     $$\text{ServerVerifyData} = \text{HMAC-SHA256}(\text{aesKeyServerToClient}, \text{"ALGOVISUAL_V1_SERVER_FINISHED"} \parallel \text{TranscriptDigest})$$
     Payload JSON sau khi giải mã:
     ```json
     {
       "status": "READY",
       "verifyData": "<Base64 32 bytes ServerVerifyData>"
     }
     ```
   - **`CLIENT_ACK` (Client→Server, Seq = 0):**
     $$\text{ClientVerifyData} = \text{HMAC-SHA256}(\text{aesKeyClientToServer}, \text{"ALGOVISUAL_V1_CLIENT_ACK"} \parallel \text{TranscriptDigest})$$
     Payload JSON sau khi giải mã:
     ```json
     {
       "status": "READY",
       "verifyData": "<Base64 32 bytes ClientVerifyData>"
     }
     ```
   - Cả hai bên thực hiện so sánh `verifyData` bằng hàm thời gian không đổi `java.security.MessageDigest.isEqual()`. Nếu không khớp, lập tức đóng kết nối.

### 4.3 Tham số Mật mã & Bố cục Nhị phân Cố định 138 Bytes

1. **Tham số RSA OAEP:**
   - Chỉ định tường minh bằng `javax.crypto.spec.OAEPParameterSpec`:
     ```java
     new OAEPParameterSpec("SHA-256", "MGF1", MGF1ParameterSpec.SHA256, PSpecified.DEFAULT);
     ```
   - Độ dài modulus 3072 bits ($k = 384$ bytes). Giới hạn plaintext tối đa:
     $$\text{MaxPlaintext} = 384 - 2(32) - 2 = 318 \text{ bytes}$$
2. **Bố cục Nhị phân 138 Bytes ($\le 318$ bytes limit):**
   ```
   +------------+-----------+----------------------+----------------------+
   | Offset     | Kích thước| Tên trường           | Mô tả                |
   +------------+-----------+----------------------+----------------------+
   | 0x00..0x01 | 2 bytes   | Magic Header         | 0x41, 0x56 ('AV')    |
   | 0x02..0x21 | 32 bytes  | clientNonce          | 32 bytes SecureRandom|
   | 0x22..0x41 | 32 bytes  | aesKeyClientToServer | Khóa AES-256 C->S    |
   | 0x42..0x61 | 32 bytes  | aesKeyServerToClient | Khóa AES-256 S->C    |
   | 0x62..0x65 | 4 bytes   | clientNoncePrefix    | Tiền tố Nonce C->S   |
   | 0x66..0x69 | 4 bytes   | serverNoncePrefix    | Tiền tố Nonce S->C   |
   | 0x6A..0x89 | 32 bytes  | transcriptHashSoFar  | SHA-256(H)           |
   +------------+-----------+----------------------+----------------------+
   Tổng cộng: 138 bytes
   ```
3. **Tham số AES-256 GCM & Ràng buộc Bộ đếm Sequence:**
   - Thuật toán: `AES/GCM/NoPadding`, độ dài tag xác thực 128 bits (16 bytes).
   - Randomness: Mọi khóa AES, nonces, muối được sinh từ `java.security.SecureRandom`.
   - **Giới hạn Sequence:** Bộ đếm sequence là số nguyên 64-bit tăng đơn điệu. Nếu sequence chạm ngưỡng tối đa `Long.MAX_VALUE` ($2^{63}-1$), kết nối bắt buộc phải đóng ngay lập tức; **tuyệt đối không wrap-around về 0**.
   - **Cấm Tái sử dụng Khóa (Zero Retry Key/Nonce Reuse):** Mỗi lần kết nối mới bắt buộc sinh bộ khóa AES và nonce prefix hoàn toàn mới. Nghiêm cấm sử dụng lại khóa/nonce cũ cho các lần kết nối lại hoặc retry.

### 4.4 Cấu trúc Khung Mã hóa Tầng mạng (Encrypted Wire Body Layout)

```
+------------------------------------+---------------------------------------------------------------+
| Length Prefix (4 bytes Big-Endian) | Encrypted Wire Body (Length bytes)                            |
+------------------------------------+---------------------------------------------------------------+
                                     | Header AAD (29 bytes) | Ciphertext (N bytes) | Tag (16 bytes) |
                                     +-----------------------+----------------------+----------------+
```

1. **Header AAD (29 bytes nhị phân dạng rõ):**
   - `version` (4 bytes Big-Endian): `0x00000001`.
   - `direction` (1 byte): `0x01` (Client→Server) hoặc `0x02` (Server→Client).
   - `sequence` (8 bytes Big-Endian): Bộ đếm tăng đơn điệu cho mỗi chiều.
   - `sessionId` (16 bytes Big-Endian): 128-bit nhị phân UUID.
2. **Ciphertext & Tag (AES-256 GCM):**
   - **Nonce GCM (96 bits / 12 bytes):** $\text{NoncePrefix (4 bytes)} \parallel \text{Sequence (8 bytes Big-Endian)}$.
   - **Dữ liệu AAD:** 29 bytes Header được nạp trực tiếp làm AAD cho `Cipher.updateAAD()`. Tag 16 bytes được gắn liền sau Ciphertext.

---

## 5. Phiên làm việc, Thời hạn, Hủy tác vụ và Đổi mật khẩu

### 5.1 Quản lý Phiên & Đổi mật khẩu

1. **Hiệu lực phiên:**
   - Khi gọi `AUTH_LOGOUT`: Server xóa ngay thông tin Principal khỏi phiên và đóng kết nối socket một cách duyên dáng.
   - Khi kết nối lại: Bắt buộc thực hiện lại toàn bộ quy trình bắt tay sinh khóa mới và đăng nhập lại; **không lưu mật khẩu ở client để tự động đăng nhập ngầm.**
2. **Chính sách khi Đổi mật khẩu (`PASSWORD_CHANGE`)**
   - Máy chủ yêu cầu quyền đổi mật khẩu ngắn hạn do `PASSWORD_CHANGE_OTP_VERIFY` cấp cho tài khoản và phiên hiện tại. Quyền được tiêu thụ khi transaction thành công.
   - Khi đổi mật khẩu thành công trong database transaction:
     - Cập nhật thời điểm đổi mật khẩu (`password_changed_at = CURRENT_TIMESTAMP`).
     - **Vô hiệu hóa toàn bộ các phiên/socket KHÁC của người dùng này**.
     - **Phiên kết nối hiện tại (nơi vừa thực hiện lệnh đổi mật khẩu) vẫn được duy trì trạng thái đăng nhập** với thông tin Principal đã cập nhật.

### 5.2 Cơ chế Hủy tác vụ Tính toán (Cancellation Semantics)

> [!IMPORTANT]
> **Việc đóng socket mạng đơn thuần KHÔNG THỂ ngắt các luồng tính toán nền trong Java.**

1. **Quy trình Hủy tại Server:**
   - Mỗi tác vụ tính toán được nộp vào `computeExecutor` và lưu giữ đối tượng `Future<?> taskHandle`.
   - Khi socket bị ngắt hoặc client gửi yêu cầu hủy: Server bắt buộc gọi `taskHandle.cancel(true)` để gửi tín hiệu `Thread.interrupt()`.
   - Vòng lặp thuật toán của cả Graph và CPU bắt buộc kiểm tra định kỳ:
     ```java
     if (Thread.currentThread().isInterrupted() || System.currentTimeMillis() > deadlineMillis) {
         throw new InterruptedException("Tác vụ tính toán đã bị hủy hoặc quá thời hạn.");
     }
     ```
2. **Phòng chống Race Condition tại Client (Generation Matching):**
   - Client sử dụng bộ đếm thế hệ `executionVersion`, `comparisonGeneration`, `simulationGeneration`.
   - Khi có callback/phản hồi từ socket cũ, nếu generation không khớp với thế hệ hiện tại của màn hình, phản hồi bị hủy bỏ ngay lập tức, không cập nhật lên giao diện.
   - Thao tác đóng kết nối cũ tuyệt đối không được phép đóng nhầm kết nối mới đang hoạt động.

### 5.3 Bảng Thời hạn Mặc định (Timeouts)

| Loại thời hạn | Giá trị mặc định | Phạm vi áp dụng | Hành vi khi quá hạn |
|---|---|---|---|
| **Connect Timeout** | 3,000 ms (3s) | Kết nối TCP socket local | Báo lỗi không thể kết nối server |
| **Handshake Timeout** | 5,000 ms (5s) | Trao đổi bắt tay RSA/AES | Đóng socket, hủy phiên |
| **Request Timeout** | 30,000 ms (30s) | Chờ phản hồi RPC | Client hủy request, đóng socket |
| **Compute Deadline** | 10,000 ms (10s) | Giới hạn tính toán tại Server | Ngắt thuật toán, trả `TIMEOUT` |
| **Session Idle Timeout** | 600,000 ms (10 min) | Socket mở không gửi RPC | Server đóng kết nối, hủy phiên |

---

## 6. Chính sách Mật khẩu & Bảo vệ Tài khoản

1. **Băm mật khẩu:** `PBKDF2WithHmacSHA256`, 600,000 vòng lặp, muối ngẫu nhiên 16 bytes, khóa băm 32 bytes, so sánh an toàn bằng `MessageDigest.isEqual`.
2. **Ràng buộc mật khẩu:** Độ dài từ 8 đến 128 ký tự UTF-8. Không cắt ngắn (no truncation).
3. **Ràng buộc tên đăng nhập:** 3 đến 32 ký tự ASCII chữ/số/`.`/`_`/`-`, chuẩn hóa chữ thường qua `Locale.ROOT`.
4. **Họ tên & Thông tin cá nhân:** Họ tên 1–100 ký tự. Ngày sinh định dạng `YYYY-MM-DD` (không ở tương lai). Giới tính thuộc: `"Nam"`, `"Nữ"`, `"Khác"`, `"Chưa cập nhật"`.
5. **Loại bỏ bí mật:** Tuyệt đối không trả về `password`, `passwordHash`, `passwordSalt` trong DTO, logs, hoặc bất kỳ phản hồi mạng nào.

---

## 7. Danh mục Thao tác & Đặc tả Chi tiết Nested DTO (Operation Catalog)

Các thao tác hỗ trợ
1. `PING`
2. `AUTH_REGISTER`
3. `AUTH_LOGIN`
4. `AUTH_ME`
5. `AUTH_LOGOUT`
6. `PROFILE_UPDATE`
7. `PASSWORD_CHANGE`
8. `GRAPH_VALIDATE`
9. `CPU_VALIDATE`
10. `GRAPH_SOLVE`
11. `CPU_SCHEDULE`
12. `CPU_COMPARE`
13. `GRAPH_TRACE`
14. `CPU_TRACE`
15. `DATASET_LIST`
16. `DATASET_GET`
17. `DATASET_LOAD`
18. `DATASET_CREATE`
19. `DATASET_UPDATE`
20. `DATASET_DELETE`
21. `DATASET_SET_VISIBILITY`
22. `PASSWORD_VERIFY`
23. `EMAIL_LINK_SEND`
24. `EMAIL_LINK_VERIFY`
25. `PASSWORD_CHANGE_OTP_SEND`
26. `PASSWORD_CHANGE_OTP_VERIFY`
27. `DATASET_SET_STAR`

### 7.1 Định dạng Đầu vào của Cạnh Đồ thị (Edge Input Shape)

**Bổ sung USE-TRIAL (17/10/2026):** Sau bắt tay mã hóa, kết nối chưa có principal được dùng `PING`, `AUTH_REGISTER`, `AUTH_LOGIN`, `GRAPH_VALIDATE`, `CPU_VALIDATE`, `GRAPH_SOLVE`, `CPU_SCHEDULE`, `DATASET_LIST`. Danh sách dataset chỉ trả bản tóm tắt công khai; bộ lọc PRIVATE trả danh sách rỗng, tìm kiếm/tổng số không gồm dữ liệu riêng tư. Các operation còn lại yêu cầu principal, gồm compare, trace, xem chi tiết/nạp/thay đổi dataset và thao tác tài khoản. Trial không tạo tài khoản hoặc principal giả. Xem bảng quyền hiện hành trong `OPERATION_SCHEMAS.md` và đặc tả `../HUONG_DAN_SU_DUNG.md`.

Trong các payload yêu cầu đồ thị (`GRAPH_VALIDATE`, `GRAPH_SOLVE`, `GRAPH_TRACE`, `DATASET_CREATE`, `DATASET_UPDATE`), trường `edges` chấp nhận 1 trong 2 định dạng:
1. **Dạng Mảng Tuple (Mặc định chuẩn):** `[u, v, weight]` với `u`: String (bắt buộc), `v`: String (bắt buộc), `weight`: Integer $\ge 0$ (bắt buộc). Ví dụ: `["A", "B", 4]`.
2. **Dạng Object (Tương thích):** `{"u": "A", "v": "B", "weight": 4}` hoặc `{"from": "A", "to": "B", "weight": 4}`.
- Trọng số `weight` bắt buộc là số nguyên không âm ($\ge 0$). Cạnh song song giữ nguyên số lượng và được gán ID tăng dần; cạnh khuyên ($u = v$) được chấp nhận và xử lý theo quy tắc `SELF_LOOP`.

---

### 7.2 Chi tiết Cấu trúc Nested DTO Phân hệ Lập lịch CPU

#### A. `CpuAlgorithmMetricEntryDto`
Được trả về trong danh sách `entries` của `CPU_COMPARE` cho đủ 6 thuật toán:
- `algorithm`: String enum (`"FCFS"`, `"SJF"`, `"Priority"`, `"RR"`, `"SRTF"`, `"MLFQ"`) [bắt buộc]
- `avgWait`: Double ($\ge 0.0$) [bắt buộc]
- `avgTurnaround`: Double ($\ge 0.0$) [bắt buộc]
- `avgResponse`: Double ($\ge 0.0$) [bắt buộc]
- `makespan`: Integer ($\ge 0$) [bắt buộc]
- `throughput`: Double ($\ge 0.0$) [bắt buộc]
- `rank`: Integer (>= 1, competition ranking 1, 1, 3 theo avgWait). Tie-break dùng để sắp thứ tự hiển thị, không phá đồng hạng hoặc BEST; giữ semantics của CpuComparisonResult hiện hữu. [bắt buộc]
- `segments`: List<`GanttSegmentDto`> (danh sách phân đoạn Gantt) [bắt buộc]
  - `name`: String [bắt buộc]
  - `start`: Integer ($\ge 0$) [bắt buộc]
  - `end`: Integer ($\ge \text{start}$) [bắt buộc]
- `metrics`: List<`ProcessMetricDto`> (số liệu chi tiết từng tiến trình) [bắt buộc]
  - `processName`: String [bắt buộc]
  - `completion`: Integer ($\ge 0$) [bắt buộc]
  - `waiting`: Integer ($\ge 0$) [bắt buộc]
  - `turnaround`: Integer ($\ge 0$) [bắt buộc]
  - `response`: Integer ($\ge 0$) [bắt buộc]

#### B. `CpuSimulationSnapshot`
Bản chụp tham số đầu vào được đóng băng tại thời điểm khởi tạo mô phỏng:
- `algorithm`: String enum (`"FCFS"`, `"SJF"`, `"Priority"`, `"RR"`, `"SRTF"`, `"MLFQ"`) [bắt buộc]
- `quantum`: Integer (nullable; bắt buộc $> 0$ nếu là RR, null nếu thuật toán khác)
- `priorityMode`: String (nullable; bắt buộc nếu là Priority: `"Lower number = higher priority"` hoặc `"Higher number = higher priority"`, null nếu khác)
- `mlfqQ0`: Integer (nullable; bắt buộc $> 0$ nếu là MLFQ, null nếu khác)
- `mlfqQ1`: Integer (nullable; bắt buộc $> 0$ nếu là MLFQ, null nếu khác)
- `mlfqQ2`: Integer (nullable; bắt buộc $> 0$ nếu là MLFQ, null nếu khác)
- `mlfqBoost`: Integer (nullable; bắt buộc $> 0$ nếu là MLFQ, null nếu khác)
- `processes`: List<`CpuSimulationProcessSnapshot`> (danh sách trạng thái ban đầu của tiến trình) [bắt buộc]

#### C. `CpuSimulationProcessSnapshot`
Ảnh chụp trạng thái của một tiến trình tại một khung hình cụ thể:
- `name`: String (tên tiến trình, duy nhất, không rỗng, $\ne \text{"IDLE"}$) [bắt buộc]
- `arrival`: Integer ($\ge 0$, **0 là hợp lệ**) [bắt buộc]
- `burst`: Integer ($> 0$) [bắt buộc]
- `priority`: Integer (mặc định 1 nếu thuật toán không dùng priority) [bắt buộc]
- `remainingBurst`: Integer ($\ge 0$) [bắt buộc]
- `status`: String enum (`"NOT_ARRIVED"`, `"READY"`, `"RUNNING"`, `"COMPLETED"`) [bắt buộc]
- `currentQueue`: Integer (-1 nếu không phải MLFQ, 0..2 nếu là hàng đợi MLFQ) [bắt buộc]
- `remainingQuantum`: Integer (-1 nếu không áp dụng hoặc hết quantum) [bắt buộc]
- `firstStart`: Integer (-1 nếu chưa từng được CPU thực thi, $\ge 0$ khi đã bắt đầu) [bắt buộc]
- `completionTime`: Integer (-1 nếu chưa hoàn thành, $\ge \text{arrival} + \text{burst}$ khi đã hoàn thành) [bắt buộc]

#### D. `CpuSimulationFrame`
Khung hình trạng thái tại một mốc sự kiện mô phỏng:
- `index`: Integer ($\ge 0$, chỉ số frame tăng dần) [bắt buộc]
- `timestamp`: Integer ($\ge 0$, thời điểm ảo trên timeline) [bắt buộc]
- `events`: List<`CpuSimulationEvent`> [bắt buộc]
- `runningProcess`: String (nullable; tên tiến trình đang chiếm CPU, hoặc null nếu CPU IDLE)
- `delta`: `CpuSimulationDelta` [bắt buộc]
- `checkpointIndex`: Integer (chỉ số của checkpoint gần nhất trước đó dùng để tái dựng trạng thái) [bắt buộc]

#### E. `CpuSimulationEvent`
Sự kiện lập lịch xảy ra tại mốc thời gian:
- `timestamp`: Integer ($\ge 0$) [bắt buộc]
- `type`: String enum (`"INITIALIZE"`, `"ARRIVAL"`, `"DISPATCH"`, `"PREEMPT"`, `"QUANTUM_EXPIRED"`, `"DEMOTE"`, `"REQUEUE"`, `"PRIORITY_BOOST"`, `"COMPLETE"`, `"IDLE_START"`, `"IDLE_END"`) [bắt buộc]
- `processName`: String (nullable nếu là sự kiện hệ thống IDLE)
- `reason`: `CpuSimulationReason` [bắt buộc]

#### F. `CpuSimulationReason`
Giải thích chi tiết quyết định lập lịch cho người dùng:
- `code`: String enum (`"INITIALIZE"`, `"ARRIVAL"`, `"FCFS_DISPATCH"`, `"SJF_DISPATCH"`, `"PRIORITY_DISPATCH"`, `"RR_DISPATCH"`, `"RR_QUANTUM_EXPIRED"`, `"RR_REQUEUE"`, `"SRTF_DISPATCH"`, `"SRTF_PREEMPT"`, `"SRTF_EQUAL_RETAIN"`, `"MLFQ_DISPATCH"`, `"MLFQ_HIGHER_QUEUE_PREEMPT"`, `"MLFQ_QUANTUM_EXPIRED"`, `"MLFQ_DEMOTE"`, `"MLFQ_Q2_REQUEUE"`, `"MLFQ_BOOST"`, `"COMPLETE"`, `"IDLE_START"`, `"IDLE_END"`, `"NON_PREEMPTIVE_RETAIN"`, `"RR_RETAIN"`) [bắt buộc]
- `targetProcess`: String (nullable)
- `secondaryProcess`: String (nullable)
- `queueIndex`: Integer ($\ge -1$) [bắt buộc]
- `remainingBurst`: Integer ($\ge -1$) [bắt buộc]
- `quantum`: Integer ($\ge -1$) [bắt buộc]
- `priority`: Integer ($\ge -1$) [bắt buộc]
- `description`: String (chuỗi tiếng Việt giải thích cho UI) [bắt buộc]
- `details`: Map<String, Object> (dữ liệu ngữ cảnh đóng băng) [bắt buộc]

#### G. `CpuSimulationDelta`
Biến đổi trạng thái thưa thớt giữa 2 frame liên tiếp:
- `processDeltas`: List<`ProcessStateDelta`> [bắt buộc]
  - `name`: String [bắt buộc]
  - `remainingBurst`: Integer ($\ge 0$) [bắt buộc]
  - `status`: String enum (`"NOT_ARRIVED"`, `"READY"`, `"RUNNING"`, `"COMPLETED"`) [bắt buộc]
  - `currentQueue`: Integer [bắt buộc]
  - `remainingQuantum`: Integer [bắt buộc]
  - `firstStart`: Integer [bắt buộc]
  - `completionTime`: Integer [bắt buộc]
- `queueOperations`: List<`CpuSimulationQueueOperation`> [bắt buộc]
- `runningProcess`: String (nullable)

#### H. `CpuSimulationQueueOperation`
Thao tác hàng đợi thưa thớt:
- `queueIndex`: Integer (-1 cho readyQueue đơn, 0..2 cho MLFQ) [bắt buộc]
- `type`: String enum (`"ADD_TAIL"`, `"ADD_HEAD"`, `"POLL_HEAD"`, `"REMOVE"`, `"CLEAR_AND_SET"`) [bắt buộc]
- `processName`: String (nullable nếu là CLEAR_AND_SET)
- `processNames`: List<String> (chỉ có giá trị khi type là CLEAR_AND_SET, null/rỗng nếu khác)

#### I. `CpuSimulationCheckpoint`
Điểm neo trạng thái toàn phần (được ghi tại frame 0 và định kỳ mỗi 128 frames):
- `frameIndex`: Integer ($\ge 0$) [bắt buộc]
- `timestamp`: Integer ($\ge 0$) [bắt buộc]
- `processSnapshots`: Map<String, `CpuSimulationProcessSnapshot`> [bắt buộc]
- `runningProcess`: String (nullable)
- `readyQueue`: List<String> (danh sách tên tiến trình trong ready queue theo thứ tự FIFO) [bắt buộc]
- `mlfqQueues`: List<List<String>> (3 danh sách con cho Q0, Q1, Q2) [bắt buộc]
- `cellCount`: Integer (tổng số ô trạng thái phục vụ tính toán ngân sách) [bắt buộc]

---

### 7.3 Chi tiết Cấu trúc Nested DTO Phân hệ Đồ thị (Graph Types)

#### A. `GraphVertexState`
Trạng thái của một đỉnh tại khung hình mô phỏng:
- `vertex`: String (mã định danh đỉnh) [bắt buộc]
- `status`: String enum (`"UNVISITED"`, `"FRONTIER"`, `"SETTLED"`) [bắt buộc]
- `g`: Long (nullable; null biểu thị khoảng cách vô cực $\infty$)
- `h`: Long (nullable; null đối với Dijkstra hoặc đỉnh không tới được đích)
- `f`: Long (nullable; null đối với Dijkstra hoặc đỉnh không tới được đích)
- `parentVertex`: String (nullable; đỉnh cha dẫn tới đỉnh hiện tại)
- `parentEdgeId`: Integer (nullable; ID cạnh được chọn)
- `reachableToGoal`: Boolean (true nếu có đường đi từ đỉnh này tới đích trong A*) [bắt buộc]

#### B. `GraphFrontierItem`
Phần tử trong hàng đợi biên (Frontier/PriorityQueue):
- `vertex`: String [bắt buộc]
- `vertexIndex`: Integer (thứ tự xuất hiện của đỉnh trong danh sách input, dùng để giải quyết hòa) [bắt buộc]
- `priority`: Long (chi phí ưu tiên: $g$ đối với Dijkstra, $f = g + h$ đối với A*) [bắt buộc]
- `g`: Long [bắt buộc]
- `h`: Long (nullable)
- `f`: Long (nullable)
- `parentVertex`: String (nullable)
- `parentEdgeId`: Integer (nullable)

#### C. `GraphTraceFrame`
Khung hình mô phỏng thuật toán đồ thị:
- `frameIndex`: Integer ($\ge 0$) [bắt buộc]
- `type`: String enum (`"INITIAL"`, `"PREPARE_HEURISTIC"`, `"START_SEARCH"`, `"SELECT_VERTEX"`, `"INSPECT_EDGE"`, `"FINISH_VERTEX"`, `"GOAL_REACHED"`, `"RECONSTRUCT_PATH"`, `"COMPLETE"`, `"NO_PATH"`) [bắt buộc; giữ GraphTraceFrameType hiện hữu]
- `currentVertex`: String (nullable)
- `currentEdge`: `GraphEdgeWireDto` (nullable; `{ "id": Integer, "u": String, "v": String, "weight": Integer }`)
- `decision`: String enum (`"NONE"`, `"UPDATED"`, `"NOT_IMPROVED"`, `"TIE_REJECTED"`, `"ALREADY_SETTLED"`, `"A_STAR_PRUNED"`, `"SELF_LOOP"`) [bắt buộc]
- `candidateG`: Long (nullable; chi phí thử nghiệm qua cạnh hiện tại)
- `candidateF`: Long (nullable)
- `vertexStates`: Map<String, `GraphVertexState`> [bắt buộc]
- `frontier`: List<`GraphFrontierItem`> [bắt buộc]
- `reconstructedPath`: List<String> [bắt buộc]
- `reconstructedEdgeIds`: List<Integer> [bắt buộc]
- `explanation`: String (tiếng Việt giải thích bước đi) [bắt buộc]
- `totalCostSoFar`: Long (nullable)

---

## 8. Cơ chế Idempotency, Chuẩn hóa Payload Digest & Quyền Replay

### 8.1 Chuẩn hóa Canonical Payload Digest

Trường `payload_digest VARCHAR(64)` trong bảng `idempotency_records` được sinh bằng hàm băm SHA-256 từ chuỗi JSON đã chuẩn hóa theo quy tắc:
1. **Sắp xếp Key đệ quy:** Mọi key trong JSON Object được sắp xếp tăng dần theo mã Unicode (Unicode code point order) ở tất cả các cấp lồng nhau.
2. **Bảo toàn thứ tự mảng:** Các phần tử trong JSON Array giữ nguyên vị trí ban đầu.
3. **Chuẩn hóa kiểu số:** Số nguyên không chứa dấu chấm động hoặc số mũ (`42`, `-7`). Số thực dùng định dạng thập phân tiêu chuẩn không thừa số 0 ở đầu/cuối (`3.14`).
4. **Định dạng không khoảng trắng:** Sử dụng dấu `:` giữa key và value, dấu `,` giữa các trường, không chứa khoảng trắng thừa ngoài chuỗi string.
5. **Mã băm:** Chuỗi hex viết thường 64 ký tự của SHA-256.

### 8.2 Semantics & Tái phát của `DATASET_LOAD`

1. **Ràng buộc duy nhất:** Khóa nghiệp vụ của sự kiện nạp được ràng buộc:
   $$\text{CONSTRAINT uq\_dataset\_load\_event UNIQUE (dataset\_id, user\_id, idempotency\_key)}$$
   và bản ghi idempotency:
   $$\text{CONSTRAINT uq\_idempotency\_user\_op\_key UNIQUE (user\_id, operation, idempotency\_key)}$$
2. **Lần gọi đầu tiên:**
   - Trong transaction: Kiểm tra quyền nạp, ghi sự kiện vào `dataset_load_events`, tăng `datasets.usage_count` thêm 1, ghi bản sao phản hồi vào `idempotency_records`.
3. **Lần gọi lại (Retry) trong thời hạn Retention (24 giờ):**
   - Nếu client gửi lại cùng `idempotency_key` và cùng `dataset_id`:
     - Server kiểm tra quyền hạn hiện thời: Dataset phải còn tồn tại trong DB và người gọi phải có quyền (là Owner hoặc dataset là PUBLIC).
     - Nếu hợp lệ: Trả về bản chụp dữ liệu đã lưu **mà KHÔNG tăng `usage_count` lần thứ hai**.
     - Nếu dataset đã bị đổi sang `PRIVATE` bởi người khác hoặc đã bị xóa: Server từ chối trả dữ liệu, trả về `FORBIDDEN` hoặc `NOT_FOUND`.
   - Nếu client gửi cùng `idempotency_key` nhưng khác `dataset_id` hoặc payload khác: Trả về lỗi `CONFLICT`.
4. **Hết hạn Retention (Sau 24 giờ):**
   - Sau thời hạn 24 giờ, bản ghi idempotency bị dọn dẹp. Hệ thống **không bảo đảm tính idempotency cho các key quá hạn**.
   - Client **tuyệt đối không được tự động retry các key cũ quá 24 giờ**; client bắt buộc sinh key mới theo ý định chủ động của người dùng.

---

## 9. Thiết kế Bảng Cơ sở dữ liệu PostgreSQL (Database Schema)

Toàn bộ DDL của 4 bảng được phục hồi đầy đủ, không cắt ngắn:

### 9.1 Bảng `users`
```sql
CREATE TABLE users (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    username VARCHAR(32) NOT NULL UNIQUE,
    password_algo VARCHAR(32) NOT NULL DEFAULT 'PBKDF2WithHmacSHA256',
    password_iterations INT NOT NULL DEFAULT 600000,
    password_salt VARCHAR(64) NOT NULL,
    password_hash VARCHAR(128) NOT NULL,
    full_name VARCHAR(100) NOT NULL,
    gender VARCHAR(20) NOT NULL DEFAULT 'Chưa cập nhật',
    dob DATE NULL,
    password_changed_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_users_username_lower ON users (LOWER(username));
```

### 9.2 Bảng `datasets`
```sql
CREATE TABLE datasets (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    owner_id UUID NULL REFERENCES users(id) ON DELETE CASCADE,
    type VARCHAR(10) NOT NULL CHECK (type IN ('GRAPH', 'CPU')),
    title VARCHAR(100) NOT NULL,
    description VARCHAR(1000) NOT NULL DEFAULT '',
    visibility VARCHAR(10) NOT NULL DEFAULT 'PRIVATE' CHECK (visibility IN ('PRIVATE', 'PUBLIC')),
    canonical_data JSONB NOT NULL,
    config_metadata JSONB NOT NULL DEFAULT '{}'::jsonb,
    version INT NOT NULL DEFAULT 1,
    usage_count BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_datasets_type_visibility ON datasets (type, visibility);
CREATE INDEX idx_datasets_owner ON datasets (owner_id);
```

### 9.3 Bảng `dataset_load_events`
```sql
CREATE TABLE dataset_load_events (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    dataset_id UUID NOT NULL REFERENCES datasets(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    idempotency_key VARCHAR(64) NOT NULL,
    loaded_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_dataset_load_event UNIQUE (dataset_id, user_id, idempotency_key)
);
```

### 9.4 Bảng `idempotency_records`
```sql
CREATE TABLE idempotency_records (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    operation VARCHAR(32) NOT NULL,
    idempotency_key VARCHAR(64) NOT NULL,
    payload_digest VARCHAR(64) NOT NULL,
    response_payload JSONB NOT NULL,
    status_code VARCHAR(32) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_idempotency_user_op_key UNIQUE (user_id, operation, idempotency_key)
);

CREATE INDEX idx_idempotency_expiry ON idempotency_records (expires_at);
```

---

## 10. Danh mục Mã lỗi Tiêu chuẩn (Standard Error Catalog)

| Mã lỗi | HTTP Analogy | Ý nghĩa | Retryable? | Hướng xử lý bắt buộc |
|---|---|---|---|---|
| `BAD_REQUEST` | 400 | Cú pháp sai, trường lạ (strict whitelist), nesting > 64 | `false` | Sửa tham số request theo schema |
| `UNSUPPORTED_VERSION` | 400 | Phiên bản giao thức khác 1 | `false` | Nâng cấp phần mềm client |
| `UNKNOWN_OPERATION` | 404 | Tên operation không thuộc danh mục hỗ trợ | `false` | Kiểm tra lại tên operation |
| `VALIDATION_FAILED` | 422 | Dữ liệu nghiệp vụ sai (đồ thị < 10 đỉnh, CPU < 4 tiến trình, `arrival < 0`) | `false` | Sửa dữ liệu đầu vào |
| `UNAUTHENTICATED` | 401 | Chưa đăng nhập khi gọi thao tác yêu cầu principal | `false` | Thực hiện đăng nhập trước |
| `INVALID_CREDENTIALS` | 401 | Sai tên đăng nhập/mật khẩu, hoặc sai mật khẩu hiện tại | `false` | Nhập lại mật khẩu chính xác |
| `USERNAME_TAKEN` | 409 | Tên đăng nhập đã tồn tại trong hệ thống | `false` | Chọn tên đăng nhập khác |
| `FORBIDDEN` | 403 | Không có quyền sửa/xóa hoặc truy cập dataset riêng tư người khác | `false` | Từ chối truy cập |
| `NOT_FOUND` | 404 | Dataset ID không tồn tại | `false` | Kiểm tra lại mã định danh dataset |
| `CONFLICT` | 409 | Xung đột phiên bản dữ liệu (optimistic lock) hoặc tái dùng key khác payload | `false` *(Cần nạp lại dữ liệu/đổi key; CẤM retry mù)* | Nạp lại phiên bản mới nhất, xác nhận ý định người dùng |
| `RESOURCE_LIMIT` | 413 | Vượt ngân sách (đồ thị > 40 đỉnh/120 cạnh, CPU > 10,000 frames) | `false` | Thu nhỏ quy mô bài toán |
| `SERVER_BUSY` | 503 | Hàng đợi tính toán (16 tasks) đã đầy | `true` | Đợi và thử lại với exponential backoff |
| `TIMEOUT` | 504 | Quá thời hạn tính toán `COMPUTE_DEADLINE` (10s) | `true` | Thử lại hoặc giảm độ phức tạp bài toán |
| `DATABASE_UNAVAILABLE` | 503 | CSDL PostgreSQL không phản hồi hoặc cạn kiệt connection pool | `true` | Thử lại sau khi CSDL phục hồi |
| `INTERNAL_ERROR` | 500 | Ngoại lệ máy chủ nội bộ không xử lý được | `false` | Kiểm tra log máy chủ |
| `EMAIL_LINK_REQUIRED` | 409 | Tài khoản chưa liên kết email | `false` | Xác minh và liên kết email |
| `OTP_REQUIRED` | 403 | Thiếu quyền đổi mật khẩu hợp lệ trong phiên | `false` | Xác nhận mã gửi qua email trước khi đổi mật khẩu |

---


### Dataset Star — bổ sung 10/11/2026

`DATASET_SET_STAR` yêu cầu principal, nhận `{datasetId, starred}` và trả `{datasetId, starred, starCount}`. Đây là thao tác đặt trạng thái rõ ràng, gửi lặp không cộng thêm lượt. Mỗi tài khoản chỉ giữ một Star cho mỗi bộ dữ liệu có quyền xem; có thể hủy rồi Star lại. Không tăng phiên bản, thời gian sửa hay lượt nạp của nội dung.

`DATASET_LIST` bổ sung `sort` (`DEFAULT`, `TOP_STAR`, `STARED`) và các trường `starCount`, `starredByMe` trong bản tóm tắt. Máy chủ kiểm tra quyền, tìm kiếm/lọc và sắp xếp trước phân trang. Chi tiết thứ tự, tương thích và quyền Trial theo [schema operation](OPERATION_SCHEMAS.md#dataset-star-semantics-dataset-star-01). Lưu bền vững qua migration V3, không sửa V1/V2 đã áp dụng.
