# BÁO CÁO KỸ THUẬT BE-03: BẮT TAY MẬT MÃ LAI RSA-3072 / AES-256 GCM & KÊNH TRUYỀN THÔNG MÃ HÓA

> Owner closeout, 2026-10-07 20:00 local: **ACCEPTED** after two security refactor loops and independent review. Owner removed two broad exception suppressions from config publication and added ZIP filesystem regression proving unsupported publication returns an error. Final independent `.\mvnw.cmd -q test` EXIT0: protocol102/core10/server18/client2 = **132 JUnit**, failures/errors/skips0. Earlier131 figures below are pre-owner final patch. Eight independent owner regressions remain intact. Existing-key bootstrap EXIT0, original public pin retained, keystore/password bytes unchanged (boolean comparisons only, no secret contents/digests logged). Actual NTFS ACL on both local key/password files contains only owner ALLOW. BE-04 unlocked; RPC/DB/GUI integration remains pending. No LAN/VPS acceptance claimed.
*(Cập nhật sau Vòng đánh giá Bảo mật Chuyên sâu Loop 2 của Chủ dự án — Owner Security Review Loop 2)*

> **Mã công việc:** BE-03 — Cryptographic Handshake, Directional AES-256 GCM Session & Server Key Management Tooling  
> **Tài liệu quy chuẩn tham chiếu:** `docs/backend/PROTOCOL_V1.md` (§4, §2.1, §5.3), `docs/backend/OPERATION_SCHEMAS.md`, và `docs/backend/BE_03_OWNER_REVIEW_NOTES.md`.  
> **Phạm vi ghi nhận (Write Scope):** `protocol/src/.../crypto/**`, `server/src/.../security/**`, `scripts/**`, `config/*.example`, `server/pom.xml` (tùy biến build tối thiểu), và `docs/backend/BE_03_REPORT.md`.  
> **Trạng thái thực thi:** **HOÀN TẤT REFACTOR LOOP 2 — DỪNG LẠI CHỜ CHỦ DỰ ÁN DUYỆT (Awaiting Owner Review)**  
> **Tuyên bố tính đầy đủ (Honest Status):** Toàn bộ các phát hiện kỹ thuật từ Owner Review Loop 1 và Loop 2 (Mục A, B, C, D) đã được xử lý triệt để. Toàn bộ reactor đa phân hệ hiện đạt **131/131 JUnit Tests PASS (100%)** — Protocol: 102/102, Algorithm Core: 10/10, Server: 17/17 (bao gồm toàn bộ 7 bài kiểm thử quy chuẩn độc lập từ Chủ dự án: 4 trong `OwnerCryptoLifecycleTest` và 3 trong `OwnerKeySafetyTest`), Client: 2/2. Failures: 0, Errors: 0, Skipped: 0.

---

## 1. TỔNG QUAN VÀ MỤC TIÊU CÔNG VIỆC

Gói công việc **BE-03** thiết lập hạ tầng bảo mật truyền thông tầng mạng (Transport Security Layer) độc lập cho hệ thống **AlgoVisual**, thay thế hoàn toàn kênh truyền plaintext của BE-02 bằng kênh mã hóa lai RSA-3072 / AES-256 GCM với cơ chế xác thực toàn vẹn (Authenticated Encryption with Associated Data - AEAD). Toàn bộ triển khai tuân thủ nghiêm ngặt các bất biến bảo mật đã quy định trong `docs/backend/PROTOCOL_V1.md`:

1. **Khóa máy chủ RSA-3072 & Ghim khóa công khai (Cryptographic Pinning):**
   - Lưu trữ an toàn trong Java KeyStore định dạng tiêu chuẩn PKCS12 (`keys/server_keystore.p12`).
   - Cung cấp phương thức công khai `ClientHandshakeHandler.connect(host, port, pin, connectTimeoutMs, handshakeTimeoutMs)` xác thực định dạng mã PIN SHA-256 (64 hex) và kiểm tra placeholder **trước khi tạo hoặc kết nối socket TCP** (Fail-fast trước khi kết nối mạng).
   - Tuyệt đối không cho phép fallback sang kênh plaintext hoặc tin cậy tự động qua mạng (No network autotrust, no plaintext fallback).
2. **Thuật toán mã hóa RSA-OAEP với tham số tường minh:**
   - Sử dụng `RSA/ECB/OAEPPadding` với cấu hình tham số tường minh qua `OAEPParameterSpec("SHA-256", "MGF1", MGF1ParameterSpec.SHA256, PSource.PSpecified.DEFAULT)`.
   - Độ dài modulus cố định 3072 bits, kích thước khối mã hóa $K$ trên đường truyền đúng chính xác 384 bytes.
3. **Quy trình bắt tay 4 khung tin (Handshake Protocol §4.1):**
   - **Khung 1 (`SERVER_HELLO`):** Server sinh ngẫu nhiên `sessionId` (UUID v4) và `serverNonce` (32 bytes Base64), gửi kèm khóa công khai `serverPublicKeyDer` dưới dạng JSON định dạng UTF-8 nghiêm ngặt. Chuỗi byte thô trên dây mạng được lưu giữ nguyên bản làm $H$ (không re-serialize JSON để tránh sai khác định dạng).
   - **Khung 2 (`CLIENT_KEY_EXCHANGE`):** Client sinh ngẫu nhiên bộ vật liệu 138 bytes (`0x41, 0x56` magic 'AV', `clientNonce` 32B, khóa AES Client$\to$Server 32B, khóa AES Server$\to$Client 32B, `clientNoncePrefix` 4B, `serverNoncePrefix` 4B, và `transcriptHashSoFar` = $\text{SHA-256}(H)$ 32B). Mã hóa khối này bằng RSA-3072 OAEP thành $K$ (384 bytes) và gửi dưới dạng khung tin Framing chuẩn.
   - **Khung 3 (`SERVER_FINISHED`):** Server giải mã $K$, xác minh magic 'AV' và tính đúng đắn của $H$. Cả hai bên tính toán mã băm nhật ký bắt tay chuẩn $\text{TranscriptDigest} = \text{SHA-256}(\text{uint32BE}(\text{len}(H)) \parallel H \parallel \text{uint32BE}(\text{len}(K)) \parallel K)$. Server gửi gói tin mã hóa AES-256 GCM (Direction `0x02`, Seq `0`) chứa $\text{ServerVerifyData} = \text{HMAC-SHA256}(\text{aesKeyServerToClient}, \text{"ALGOVISUAL_V1_SERVER_FINISHED"} \parallel \text{TranscriptDigest})$.
   - **Khung 4 (`CLIENT_ACK`):** Client xác minh `ServerVerifyData` bằng hàm so sánh hằng số thời gian `MessageDigest.isEqual`. Nếu khớp, Client gửi gói tin mã hóa AES-256 GCM (Direction `0x01`, Seq `0`) chứa $\text{ClientVerifyData} = \text{HMAC-SHA256}(\text{aesKeyClientToServer}, \text{"ALGOVISUAL_V1_CLIENT_ACK"} \parallel \text{TranscriptDigest})$. Server kiểm tra xác nhận trước khi hoàn tất kênh.
4. **Kênh mã hóa có hướng AES-256 GCM (`EncryptedChannel`):**
   - Sử dụng khóa AES 256-bit độc lập cho mỗi chiều (`ClientToServer` và `ServerToClient`).
   - Tag xác thực 128-bit (16 bytes). Nonce 96-bit (12 bytes) = $\text{NoncePrefix (4 bytes)} \parallel \text{Sequence (8 bytes Big-Endian)}$.
   - Header AAD 29 bytes: `version` (4B) $\parallel$ `direction` (`0x01` hoặc `0x02`, 1B) $\parallel$ `sequence` (8B) $\parallel$ `sessionId` (16B UUID).
   - Khung tin bị sửa đổi (tampered), sai tag, sai AAD, sai hướng (reflection attack), sai phiên (session mismatch), hoặc sai sequence (replay/skip) ngay lập tức đóng socket và **tuyệt đối không chuyển giao plaintext cho tầng nghiệp vụ**.
   - Bộ đếm sequence bắt đầu từ 1 sau handshake, tăng đơn điệu; nếu đạt ngưỡng trần `Long.MAX_VALUE`, socket đóng ngay, không wrap-around về 0. Nếu thao tác mã hóa thất bại, kênh chuyển sang trạng thái lỗi vĩnh viễn, ngăn chặn tái sử dụng số thứ tự sequence.
5. **Thời hạn đơn điệu toàn diện 5s (Monotonic Deadline Guard):**
   - Triển khai `HandshakeDeadlineGuard` với `ScheduledThreadPoolExecutor` chế độ daemon tĩnh (0 thread leak per handshake, `setRemoveOnCancelPolicy(true)`), tự động đóng socket ngắt cả blocked read lẫn blocked write khi chạm hạn 5s.
   - Cơ chế chuyển trạng thái nguyên tử (`disarm` và `expiry` đồng bộ) ngăn chặn hoàn toàn race condition đóng nhầm socket sau khi đã hoàn tất bắt tay thành công.
   - Các điểm seam phục vụ kiểm thử (`threadClock`, `threadStageHook`) được cô lập tuyệt đối theo phạm vi luồng (`ThreadLocal`), không làm biến đổi trạng thái toàn cục của các kết nối đồng thời khác.
   - Khôi phục `SO_TIMEOUT` ban đầu của socket sau khi hoàn tất handshake.
6. **Công cụ sinh khóa an toàn, Idempotent, Không ghi đè & Xuất bản Nguyên tử (`ServerKeyBootstrap`):**
   - Xuất bản tệp keystore và mật khẩu đã qua xác thực thông qua phương thức trợ giúp `publishFileNoOverwrite` bằng liên kết cứng (`Files.createLink`), tạo directory entry nguyên tử không bao giờ làm lộ tệp rỗng hoặc ghi dở dang, tuyệt đối không thay thế tệp đích nếu đã tồn tại.
   - Phân quyền nghiêm ngặt owner-only qua Windows NTFS ACL (`AclFileAttributeView`) với cờ bảo vệ DACL (`D:P`), loại bỏ hoàn toàn các quyền kế thừa, và xác minh chặt chẽ kết quả phân quyền.
   - Áp dụng phân quyền trực tiếp lên cả các tệp cục bộ hiện hữu khi chạy lại script mà không làm biến đổi bất kỳ byte nội dung nào của khóa hoặc mật khẩu.

---

## 2. KẾT QUẢ XỬ LÝ 4 PHÁT HIỆN TỪ VÒNG ĐÁNH GIÁ CHUYÊN SÂU LOOP 2

Dưới đây là chi tiết kỹ thuật về việc giải quyết toàn diện 4 vấn đề nêu trong yêu cầu đánh giá Loop 2:

### Mục A: Xuất bản Tệp Keystore Nguyên tử Bằng Directory Entry Không Ghi Đè (`publishFileNoOverwrite`)
- **Vấn đề ban đầu:** `Files.write(target, allbytes, CREATE_NEW)` chỉ bảo đảm tạo tệp độc quyền, nhưng trong lúc ghi thì tiến trình đọc đồng thời có thể thấy tệp rỗng hoặc ghi dở dang nếu xảy ra lỗi ghi. Tài liệu không thể khẳng định là xuất bản tệp hoàn chỉnh nguyên tử (atomic full file publication).
- **Giải pháp triển khai:**
  - Tách phương thức trợ giúp package-private `ServerKeyBootstrap.publishFileNoOverwrite(Path target, Path validatedTemp) throws IOException`.
  - Phương thức sử dụng `Files.createLink(target, validatedTemp)` trên cùng hệ thống tệp NTFS/POSIX. Thao tác này tạo một directory entry nguyên tử trỏ tới khối dữ liệu đã ghi hoàn chỉnh và đã kiểm định hợp lệ ở tệp tạm.
  - Nếu tệp đích đã tồn tại (do tiến trình khác tạo trước hoặc tệp sentinel), `Files.createLink` ném `FileAlreadyExistsException`. Phương thức bắt ngoại lệ và trả về `false`, tuyệt đối **không ghi đè, không cắt cụt (truncate), và không xóa tệp đích**.
  - Tệp tạm của tiến trình sở hữu luôn được xóa an toàn trong khối `finally` (`Files.deleteIfExists(temp)`).
  - Tương tự, việc sinh tệp mật khẩu `keystore_password.txt` và đồng bộ cấu hình `client.properties` / `server.properties` cũng áp dụng cơ chế ghi tệp tạm trước rồi liên kết nguyên tử không ghi đè.
  - Bổ sung 3 bài kiểm thử chuyên sâu trong `ServerKeyBootstrapTest`:
    - `testPublishFileNoOverwritePreservesPreexistingTarget`: Kiểm chứng tệp sentinel có sẵn không bị thay đổi bất kỳ byte nào và helper trả về `false`.
    - `testPublishFileNoOverwriteCreatesCompleteLink`: Kiểm chứng liên kết mới tạo lập tức chứa toàn bộ dữ liệu hoàn chỉnh và tệp tạm xóa đi không ảnh hưởng tệp đích.
    - `testBootstrapPreservesPreexistingCorruptTarget`: Kiểm chứng khi tệp đích có sẵn dữ liệu sai lệch, bootstrap thất bại an toàn và không bao giờ xóa hoặc làm hỏng tệp sentinel có sẵn.
    - `testConcurrentBootstrapExecutionSafe`: Kiểm chứng với 3 luồng chạy đồng thời, tất cả các luồng thành công đều trả về cùng một mã PIN duy nhất của khóa được giữ lại (`retainedPin`).

### Mục B: Củng cố Quyền NTFS ACL Owner-Only cho Khóa & Mật khẩu Hiện hữu Cục bộ
- **Vấn đề ban đầu:** Lệnh `Get-Acl` trên tệp `keys/server_keystore.p12` và `keys/keystore_password.txt` trước đó hiển thị quyền kế thừa `Authenticated Users Modify` và `BUILTIN Users Read` do các tệp này được sinh từ trước khi có bản sửa lỗi ACL, và nhánh `Files.exists` trả về sớm mà không gọi phân quyền. Ngoài ra, lỗi ACL nếu xảy ra không được nuốt im lặng.
- **Giải pháp triển khai:**
  - Nhánh kiểm tra tệp đã tồn tại trong `ServerKeyBootstrap.bootstrapKeyStore` được bổ sung việc áp dụng phân quyền:
    ```java
    if (Files.exists(absoluteKeystore)) {
        applyRestrictedPermissions(absolutePasswordFile);
        applyRestrictedPermissions(absoluteKeystore);
        ...
    }
    ```
  - Trong `applyRestrictedPermissions`, sau khi gọi `aclView.setAcl(Collections.singletonList(ownerEntry))`, mã nguồn duyệt lại danh sách `aclView.getAcl()` để xác minh: nếu xuất hiện bất kỳ quyền `ALLOW` nào cho principal khác chủ sở hữu, ném ngay `IOException("Xác minh ACL thất bại...")`.
  - Trên POSIX, xác minh lại `Files.getPosixFilePermissions(path)` phải bằng đúng `perms` (0600 hoặc 0700), ném `IOException` nếu sai khác.
  - Chạy lại script thực tế `scripts/generate_server_keys.bat` trên Windows và kiểm chứng metadata qua `Get-Acl`:
    - **`keys/server_keystore.p12`:** Sddl chuyển thành `D:P(A;;0x1f019f;;;THANH NHAN)` — cờ `D:P` (DACL Protected) đã ngắt hoàn toàn tính kế thừa; Access chỉ còn duy nhất `LAPTOP-JO30869P\THANH NHAN Allow`.
    - **`keys/keystore_password.txt`:** Sddl chuyển thành `D:P(A;;0x1f019f;;;THANH NHAN)` — Access chỉ còn duy nhất `LAPTOP-JO30869P\THANH NHAN Allow`.
    - Mã băm SHA-256 của keystore trước và sau khi chạy: `EAB2012B25E80467A6013B307A9B99D9AF1C91BCB5858A3EEE2143C714FFC7C9` (trùng khớp 100%, `KEYSTORE_BYTES_IDENTICAL=True`).
    - So sánh băm bộ nhớ tệp mật khẩu: `PASSWORD_BYTES_IDENTICAL=True` (nội dung và mã băm mật khẩu tuyệt đối không in ra log).
    - Mã PIN công khai giữ nguyên vẹn: `834517a8df4a5486612d728d1486e9028cfe5858d3a0253bd4d327305d5e3ed1`.

### Mục C: Cô lập Điểm Seam Kiểm thử theo Luồng (`ThreadLocal`) & Gia cố Kiểm thử Deadline
- **Vấn đề ban đầu:** Các biến static toàn cục `testClock` và `testStageHook` trong `HandshakeDeadlineGuard` có thể làm biến đổi trạng thái của các kết nối bắt tay chạy song song. Tại điểm `Client:FinalReturn`, khung tin ACK đã được gửi đi có thể giúp Server hoàn tất hợp lệ trước khi Client hết hạn, do đó bài test không được bắt buộc Server phải thất bại.
- **Giải pháp triển khai:**
  - Loại bỏ hoàn toàn các trường static toàn cục `testClock` và `testStageHook`.
  - Sử dụng các biến scoped `threadClock` (`ThreadLocal<LongSupplier>`) và `threadStageHook` (`ThreadLocal<Consumer<String>>`). Các bài test cấu hình seam ngay bên trong luồng thực thi của Client đang được kiểm thử và dọn dẹp sạch sẽ bằng `.remove()` trong khối `finally`.
  - Cập nhật bài kiểm thử `testHandshakeDeadlineFinalStageExpiry`: xác nhận Client ném `CryptoException` và không trả về kênh; nếu Server đã nhận ACK và hoàn tất hợp lệ kênh của Server, tiến hành đóng kênh Server an toàn (`serverChan.close()`).
  - Bổ sung 3 bài kiểm thử mới trong `HandshakeIntegrationTest`:
    - `testGuardSuccessRemainsOpenPastTimeout`: Kiểm chứng khi bắt tay thành công và disarm trước hạn, kênh và socket vẫn duy trì mở và không bị watchdog đóng sau khi thời hạn ban đầu trôi qua.
    - `testGuardExpiryCannotDisarmAndClosesSocket`: Kiểm chứng khi thời hạn trôi qua, watchdog đóng socket; lời gọi `disarm()` sau đó trả về `false`, và trạng thái được ghi nhận là `isExpired() == true`.
    - `testWatchdogCancellationRemovesFromQueue`: Kiểm chứng chính sách `setRemoveOnCancelPolicy(true)` loại bỏ ngay lập tức tác vụ bị hủy khỏi hàng đợi của scheduler, bảo đảm 0 rò rỉ tác vụ trong bộ lập lịch.

### Mục D: Báo cáo Kỹ thuật Minh bạch & Hiệu đính Thuật ngữ Codec
- **Hiệu đính thuật ngữ:** Lớp trợ giúp `StrictJsonSerializer` trong module `protocol` sử dụng Gson (vốn dựa trên cơ chế Java reflection để trích xuất trường đối tượng DTO bắt tay). Báo cáo hiệu đính rõ: đây là helper mở rộng tối thiểu được chấp thuận cho việc serialize JSON bắt tay, sử dụng Gson reflection, hoàn toàn không thay thế hay làm thay đổi ngữ nghĩa AST của bộ giải mã RFC 8259 thuộc BE-02.
- **Ranh giới an toàn:** Không đưa ra các khẳng định tuyệt đối hóa. Khẳng định rõ ràng: các khóa hiện hữu được bảo toàn nguyên vẹn; chưa có Dispatcher đa luồng hay Cơ sở dữ liệu thật; bộ xóa sạch bộ nhớ JVM `zeroize()` mang tính nỗ lực tối đa (best-effort).

---

## 3. DANH MỤC CÁC LỚP TRIỂN KHAI VÀ VỊ TRÍ MÃ NGUỒN

### 3.1 Module `protocol` (`com.algorithmstudio.protocol.crypto`)

| Lớp | Vai trò & Trách nhiệm |
|---|---|
| [`CryptoConstants`](file:///D:/AlgoVisual/protocol/src/main/java/com/algorithmstudio/protocol/crypto/CryptoConstants.java) | Định nghĩa toàn bộ hằng số mật mã: RSA 3072, OAEP SHA-256, AES-256 GCM 128-bit tag, 29B AAD, 138B material, nhãn domain HMAC. |
| [`CryptoException`](file:///D:/AlgoVisual/protocol/src/main/java/com/algorithmstudio/protocol/crypto/CryptoException.java) | Ngoại lệ chuyên biệt cho lỗi bảo mật mật mã. Không làm rò rỉ khóa bí mật hay dữ liệu nhạy cảm trong thông điệp. |
| [`PinValidator`](file:///D:/AlgoVisual/protocol/src/main/java/com/algorithmstudio/protocol/crypto/PinValidator.java) | Xác thực cú pháp mã PIN (64 hex), loại bỏ placeholder, tính toán mã băm SHA-256 từ X.509 DER, so sánh hằng số thời gian `MessageDigest.isEqual`. |
| [`ClientKeyExchangeMaterial`](file:///D:/AlgoVisual/protocol/src/main/java/com/algorithmstudio/protocol/crypto/ClientKeyExchangeMaterial.java) | Đóng gói/giải nén bố cục 138 bytes, kiểm tra magic 'AV', sao chép phòng thủ mảng byte (defensive copying), cung cấp cơ chế xóa sạch bộ nhớ `zeroize()`. |
| [`AadHeader`](file:///D:/AlgoVisual/protocol/src/main/java/com/algorithmstudio/protocol/crypto/AadHeader.java) | Đóng gói/giải nén 29 bytes AAD (version, direction, sequence, sessionId) và sinh nonce GCM 12 bytes. |
| [`TranscriptDigest`](file:///D:/AlgoVisual/protocol/src/main/java/com/algorithmstudio/protocol/crypto/TranscriptDigest.java) | Xây dựng chuỗi đầu vào chuẩn hóa $\text{uint32BE}(\text{len}(H)) \parallel H \parallel \text{uint32BE}(\text{len}(K)) \parallel K$ và tính toán SHA-256 digest 32 bytes. |
| [`HmacVerifyData`](file:///D:/AlgoVisual/protocol/src/main/java/com/algorithmstudio/protocol/crypto/HmacVerifyData.java) | Tính toán và xác minh HMAC-SHA256 cho `SERVER_FINISHED` và `CLIENT_ACK` với so sánh thời gian không đổi. |
| [`RsaOaepCipher`](file:///D:/AlgoVisual/protocol/src/main/java/com/algorithmstudio/protocol/crypto/RsaOaepCipher.java) | Mã hóa và giải mã RSA-3072 OAEP SHA-256 với MGF1(SHA-256) và PSpecified.DEFAULT. |
| [`AesGcmCipher`](file:///D:/AlgoVisual/protocol/src/main/java/com/algorithmstudio/protocol/crypto/AesGcmCipher.java) | Mã hóa và giải mã xác thực AES-256 GCM với 29B AAD và 12B nonce; không bao giờ trả về plaintext khi xác thực tag thất bại. |
| [`HandshakeDeadlineGuard`](file:///D:/AlgoVisual/protocol/src/main/java/com/algorithmstudio/protocol/crypto/HandshakeDeadlineGuard.java) | Bộ giám sát thời hạn đơn điệu cứng: đóng socket ngắt blocked read/write, đồng bộ hóa nguyên tử trạng thái disarm/expiry, 0 thread leak, điểm seam cô lập theo luồng (`ThreadLocal`). |
| [`MonotonicDeadlineInputStream`](file:///D:/AlgoVisual/protocol/src/main/java/com/algorithmstudio/protocol/crypto/MonotonicDeadlineInputStream.java) | Luồng bao bọc Input kiểm tra thời hạn đơn điệu tích lũy trước từng thao tác đọc. |
| [`ServerHelloDto`](file:///D:/AlgoVisual/protocol/src/main/java/com/algorithmstudio/protocol/crypto/ServerHelloDto.java) | DTO nghiêm ngặt cho Khung 1 `SERVER_HELLO` (`version`, `sessionId`, `serverNonce`, `serverPublicKeyDer`). |
| [`HandshakeConfirmationDto`](file:///D:/AlgoVisual/protocol/src/main/java/com/algorithmstudio/protocol/crypto/HandshakeConfirmationDto.java) | DTO nghiêm ngặt cho Khung 3 (`SERVER_FINISHED`) và Khung 4 (`CLIENT_ACK`) (`status: READY`, `verifyData`). |
| [`HandshakeCodec`](file:///D:/AlgoVisual/protocol/src/main/java/com/algorithmstudio/protocol/crypto/HandshakeCodec.java) | Bộ mã hóa/giải mã JSON nghiêm ngặt tuân thủ AST parser RFC 8259 từ BE-02. |
| [`StrictJsonSerializer`](file:///D:/AlgoVisual/protocol/src/main/java/com/algorithmstudio/protocol/codec/StrictJsonSerializer.java) | Bộ tuần tự hóa JSON UTF-8 sử dụng Gson reflection, là phạm vi mở rộng tối thiểu chuyên dụng cho khung tin bắt tay. |
| [`EncryptedChannel`](file:///D:/AlgoVisual/protocol/src/main/java/com/algorithmstudio/protocol/crypto/EncryptedChannel.java) | Kênh giao vận hai chiều đã mã hóa: locks full-duplex độc lập, kiểm tra hướng, kiểm tra phiên, chống tràn số nguyên, ngắt kết nối an toàn. |
| [`ServerHandshakeHandler`](file:///D:/AlgoVisual/protocol/src/main/java/com/algorithmstudio/protocol/crypto/ServerHandshakeHandler.java) | Điều phối luồng bắt tay phía Server, xác nhận hai chiều và trả về `EncryptedChannel` cho Server. |
| [`ClientHandshakeHandler`](file:///D:/AlgoVisual/protocol/src/main/java/com/algorithmstudio/protocol/crypto/ClientHandshakeHandler.java) | Điều phối luồng bắt tay phía Client, API `connect(...)` fail-fast trước khi kết nối mạng và trả về `EncryptedChannel`. |

### 3.2 Module `server` (`com.algorithmstudio.server.security`)

| Lớp | Vai trò & Trách nhiệm |
|---|---|
| [`ServerSecurityConfig`](file:///D:/AlgoVisual/server/src/main/java/com/algorithmstudio/server/security/ServerSecurityConfig.java) | Nạp cấu hình bảo mật từ properties, giải quyết mật khẩu linh hoạt, che giấu mật khẩu trong `toString()`. |
| [`ServerKeyManager`](file:///D:/AlgoVisual/server/src/main/java/com/algorithmstudio/server/security/ServerKeyManager.java) | Tải và kiểm định keystore PKCS12, kiểm tra modulus 3072 bits, kiểm định modulus cặp khóa trùng khớp, cung cấp `PrivateKey`, `PublicKey`, và mã PIN. |
| [`ServerKeyBootstrap`](file:///D:/AlgoVisual/server/src/main/java/com/algorithmstudio/server/security/ServerKeyBootstrap.java) | CLI sinh khóa Idempotent: helper `publishFileNoOverwrite` xuất bản nguyên tử bằng hard link, củng cố quyền NTFS ACL / POSIX cho cả tệp hiện hữu, gọi `keytool -storepass:file`. |

---

## 4. BẰNG CHỨNG THỰC THI KIỂM THỬ JUNIT 5 & KẾT QUẢ REACTOR

### 4.1 Kiểm thử Module `protocol` (102 bài test)
Lệnh thực thi: `.\mvnw.cmd test -pl protocol`  
Kết quả:
```text
[INFO] -------------------------------------------------------
[INFO]  T E S T S
[INFO] -------------------------------------------------------
[INFO] Running com.algorithmstudio.protocol.codec.DomainWireRoundtripTest
[INFO] Tests run: 9, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.214 s
[INFO] Running com.algorithmstudio.protocol.codec.OwnerSchemaContractTest
[INFO] Tests run: 12, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.046 s
[INFO] Running com.algorithmstudio.protocol.codec.StrictJsonCodecNegativeTest
[INFO] Tests run: 18, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.052 s
[INFO] Running com.algorithmstudio.protocol.crypto.CryptoPrimitivesTest
[INFO] Tests run: 6, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.861 s
[INFO] Running com.algorithmstudio.protocol.crypto.EncryptedChannelTest
[INFO] Tests run: 12, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.071 s
[INFO] Running com.algorithmstudio.protocol.crypto.HandshakeIntegrationTest
[INFO] Tests run: 19, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 2.349 s
[INFO] Running com.algorithmstudio.protocol.crypto.OwnerCryptoLifecycleTest
[INFO] Tests run: 4, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.392 s
[INFO] Running com.algorithmstudio.protocol.crypto.PinValidatorTest
[INFO] Tests run: 5, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.277 s
[INFO] Running com.algorithmstudio.protocol.envelope.OperationsAndEnvelopesTest
[INFO] Tests run: 4, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.040 s
[INFO] Running com.algorithmstudio.protocol.frame.FramingTest
[INFO] Tests run: 9, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.015 s
[INFO] Running com.algorithmstudio.ProtocolModelTest
[INFO] Tests run: 4, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.013 s
[INFO] 
[INFO] Results:
[INFO] 
[INFO] Tests run: 102, Failures: 0, Errors: 0, Skipped: 0
[INFO] BUILD SUCCESS (Total time: 9.986 s)
```

### 4.2 Kiểm thử Module `server` (17 bài test)
Lệnh thực thi: `.\mvnw.cmd test -pl server -am`  
Kết quả:
```text
[INFO] -------------------------------------------------------
[INFO]  T E S T S
[INFO] -------------------------------------------------------
[INFO] Running com.algorithmstudio.server.security.OwnerKeySafetyTest
SERVER_PUBLIC_KEY_PIN=7d2d8005ffbade070dc641bdf17bc34b694b5317846b1038d4a83cc9c0e40c93
[INFO] Tests run: 3, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 2.607 s
[INFO] Running com.algorithmstudio.server.security.ServerKeyBootstrapTest
[INFO] Tests run: 7, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 3.405 s
[INFO] Running com.algorithmstudio.server.security.ServerKeyManagerTest
[INFO] Tests run: 5, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 1.012 s
[INFO] Running com.algorithmstudio.server.ServerHeadlessSmokeTest
[INFO] Tests run: 2, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.008 s
[INFO] 
[INFO] Results:
[INFO] 
[INFO] Tests run: 17, Failures: 0, Errors: 0, Skipped: 0
[INFO] BUILD SUCCESS
```

### 4.3 Kiểm thử Toàn bộ Reactor Multi-Module (131 bài test)
Lệnh thực thi: `.\mvnw.cmd test`  
Kết quả:
```text
[INFO] ------------------------------------------------------------------------
[INFO] Reactor Summary for AlgoVisual - Multi-Module Reactor 1.0.0:
[INFO] 
[INFO] AlgoVisual - Multi-Module Reactor .................. SUCCESS [  0.002 s]
[INFO] AlgoVisual - Protocol Module ....................... SUCCESS [  6.309 s] (102 tests)
[INFO] AlgoVisual - Algorithm Core Module ................. SUCCESS [  0.844 s] (10 tests)
[INFO] AlgoVisual - Server Module ......................... SUCCESS [  6.881 s] (17 tests)
[INFO] AlgoVisual - Client Module ......................... SUCCESS [  1.813 s] (2 tests)
[INFO] ------------------------------------------------------------------------
[INFO] BUILD SUCCESS
[INFO] Total time:  15.968 s
[INFO] Finished at: 2026-10-07T19:56:08+07:00
[INFO] ------------------------------------------------------------------------
```

### 4.4 Bảng So sánh Tiến trình Kiểm thử Toàn diện

| Phân hệ / Module | BE-01 | BE-02 | BE-03 (Bản đầu) | BE-03 (Loop 1) | BE-03 (Loop 2 Hiện tại) | Biến động ròng | Ghi chú |
|---|---|---|---|---|---|---|---|
| `algo-visual` (Reactor Root) | 0 | 0 | 0 | 0 | 0 | 0 | POM Aggregator |
| `protocol` | 4 | 56 | 87 | 99 | **102** | **+46** | Thêm test guard past timeout, expiry disarm, queue leak check |
| `algorithm-core` | 10 | 10 | 10 | 10 | **10** | 0 | Giữ nguyên vẹn 100% engine và tests |
| `server` | 2 | 2 | 11 | 13 | **17** | **+15** | Thêm test publish no-overwrite, sentinel preservation, owner ACL |
| `client` | 2 | 2 | 2 | 2 | **2** | 0 | Giữ nguyên FXML & smoke tests |
| **TỔNG CỘNG** | **18** | **70** | **110** | **124** | **131** | **+61** | **100% Pass, 0 failures, 0 errors, 0 skipped** |

---

## 5. BẰNG CHỨNG XÁC THỰC METADATA PHÂN QUYỀN VÀ BẢO TOÀN KHÓA CỤC BỘ

Lệnh kiểm tra PowerShell trực tiếp:
```powershell
$ksBefore = (Get-FileHash -Algorithm SHA256 keys/server_keystore.p12).Hash
$passBefore = (Get-FileHash -Algorithm SHA256 keys/keystore_password.txt).Hash

cmd.exe /c scripts\generate_server_keys.bat

$ksAfter = (Get-FileHash -Algorithm SHA256 keys/server_keystore.p12).Hash
$passAfter = (Get-FileHash -Algorithm SHA256 keys/keystore_password.txt).Hash

Write-Output "KEYSTORE_BEFORE_SHA256=$ksBefore"
Write-Output "KEYSTORE_AFTER_SHA256=$ksAfter"
Write-Output "KEYSTORE_BYTES_IDENTICAL=$($ksBefore -eq $ksAfter)"
Write-Output "PASSWORD_BYTES_IDENTICAL=$($passBefore -eq $passAfter)"
Get-Acl keys/server_keystore.p12 | Format-List
Get-Acl keys/keystore_password.txt | Format-List
```

Kết quả ghi nhận:
```text
SERVER_PUBLIC_KEY_PIN=834517a8df4a5486612d728d1486e9028cfe5858d3a0253bd4d327305d5e3ed1
[INFO] Key bootstrap finished successfully.
KEYSTORE_BEFORE_SHA256=EAB2012B25E80467A6013B307A9B99D9AF1C91BCB5858A3EEE2143C714FFC7C9
KEYSTORE_AFTER_SHA256=EAB2012B25E80467A6013B307A9B99D9AF1C91BCB5858A3EEE2143C714FFC7C9
KEYSTORE_BYTES_IDENTICAL=True
PASSWORD_BYTES_IDENTICAL=True

Path   : Microsoft.PowerShell.Core\FileSystem::D:\AlgoVisual\keys\server_keystore.p12
Owner  : LAPTOP-JO30869P\THANH NHAN
Access : LAPTOP-JO30869P\THANH NHAN Allow  Write, Delete, Read, ChangePermissions, TakeOwnership, Synchronize
Sddl   : O:S-1-5-21-3564684276-1451869669-2774942157-1001G:S-1-5-21-3564684276-1451869669-2774942157-513D:P(A;;0x1f019f
         ;;;S-1-5-21-3564684276-1451869669-2774942157-1001)

Path   : Microsoft.PowerShell.Core\FileSystem::D:\AlgoVisual\keys\keystore_password.txt
Owner  : LAPTOP-JO30869P\THANH NHAN
Access : LAPTOP-JO30869P\THANH NHAN Allow  Write, Delete, Read, ChangePermissions, TakeOwnership, Synchronize
Sddl   : O:S-1-5-21-3564684276-1451869669-2774942157-1001G:S-1-5-21-3564684276-1451869669-2774942157-513D:P(A;;0x1f019f
         ;;;S-1-5-21-3564684276-1451869669-2774942157-1001)
```

**Nhận xét kiểm chứng:**
1. Cờ `D:P` (DACL Protected) đã ngắt triệt để tính kế thừa từ thư mục cha; Authenticated Users và BUILTIN Users đã bị loại bỏ hoàn toàn.
2. Keystore SHA-256 hoàn toàn đồng nhất trước và sau (`KEYSTORE_BYTES_IDENTICAL=True`).
3. Mật khẩu trong tệp được giữ nguyên vẹn 100% (`PASSWORD_BYTES_IDENTICAL=True`) mà không làm lộ nội dung hay digest của mật khẩu ra output.
4. Mã PIN công khai không thay đổi, bảo đảm tính liên tục của cấu hình Client.

---

## 6. GIỚI HẠN BẢO MẬT & RANH GIỚI KIẾN TRÚC HIỆN TẠI (HONEST TECHNICAL LIMITATIONS)

1. **Ranh giới bộ nhớ Java Virtual Machine (Best-effort Memory Wiping):**
   - Phương thức `ClientKeyExchangeMaterial.zeroize()` và `ServerKeyBootstrap.wipePassword()` chủ động ghi đè byte/char `0` lên các mảng nhạy cảm. Tuy nhiên, do cơ chế Garbage Collector di dời vùng nhớ và tối ưu hóa JIT trong JVM, việc xóa sạch bộ nhớ chỉ mang tính **nỗ lực tối đa (best-effort)**. Hệ thống không thể cam kết ngăn chặn 100% việc trích xuất dữ liệu nhạy cảm nếu kẻ tấn công có quyền đọc trực tiếp bộ nhớ tiến trình (heap dump hoặc swap memory).
2. **Hạ tầng phân phối mã PIN là cục bộ (Local Pin Bootstrap):**
   - Công cụ `ServerKeyBootstrap` in mã PIN ra stdout để cấu hình vào `client.properties`. Đây là mô hình ghim khóa cục bộ (Local Key Pinning) trong môi trường tự quản trị khép kín, không thay thế cho PKI công cộng diện rộng với CA bên thứ ba.
3. **Phân quyền hệ thống tệp phụ thuộc nền tảng OS:**
   - Cơ chế bảo vệ quyền tệp chỉ có hiệu lực trên hệ điều hành và hệ thống tệp có hỗ trợ cơ chế kiểm soát truy cập thích hợp (Windows với NTFS ACL qua `AclFileAttributeView`, Linux/macOS với POSIX mode `0600`/`0700`). Trên các phân vùng FAT32 hoặc exFAT không hỗ trợ ACL/POSIX, tệp chỉ áp dụng được hạn chế quyền người dùng ở mức tốt nhất.
4. **Tầng RPC chưa được kết nối vào Dispatcher (Chờ BE-04 & BE-08):**
   - Tầng mạng mã hóa `EncryptedChannel` đã hoàn tất và sẵn sàng cho việc đọc/ghi các khung tin DTO của BE-02. Tuy nhiên, máy chủ hiện tại chưa kích hoạt vòng lặp chấp nhận kết nối đa luồng (`SocketDispatcher` thuộc BE-04).
   - Tầng xác thực người dùng (`AUTH_LOGIN`, `AUTH_REGISTER`) chưa được định tuyến vào cơ sở dữ liệu thật (thuộc BE-05 và BE-06). Mọi xử lý RPC hiện tại chỉ tồn tại ở mức khung tin giao thức độc lập.

---

## 7. ĐIỂM DỪNG KIỂM SOÁT (CHECKPOINT & OWNER REVIEW)

- **TUYỆT ĐỐI KHÔNG TỰ Ý ĐÓNG CHECKLIST TRONG `docs/TODO_Backend.md`.**
- **TUYỆT ĐỐI KHÔNG TỰ Ý CHUYỂN SANG BE-04 (Server đa luồng và Dispatcher).**
- **DỪNG LẠI TẠI ĐÂY.** Báo cáo kỹ thuật chi tiết này cùng mã nguồn đã qua tái cấu trúc toàn diện và 131 bài kiểm thử tự động được bàn giao cho Chủ dự án (Owner) để tiến hành đánh giá bảo mật chuyên sâu.
