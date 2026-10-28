# Cơ chế runtime cốt lõi của AlgoVisual

Phân tích tĩnh mã nguồn tại commit `191bd38668f383c316bb9984b46770da5528dc8e`. Các con số dưới đây là giá trị mặc định trong mã, có thể bị cấu hình ghi đè; không phải kết quả đo tải. Worktree có thư mục `.archify/` mới chứa các sơ đồ, không có thay đổi mã ứng dụng được dùng làm bằng chứng.

## 1. Giao thức trao đổi dữ liệu

[Mở sơ đồ request/response](01-protocol.html).

Ứng dụng dùng TCP với endpoint mặc định `127.0.0.1:5050`. Sau handshake, request và response được serialize thành JSON UTF-8, mã hóa bằng AES-256-GCM rồi đóng frame. Các lớp envelope có `implements Serializable`, nhưng luồng mạng đang dùng JSON codec, không dùng Java Object Serialization.

```text
Remote adapter
  → RequestEnvelope → JSON UTF-8
  → AES-GCM → length-prefixed frame → TCP
  → đọc đủ frame → kiểm AAD / sequence / tag → giải mã
  → decode JSON → dispatcher kiểm operation và quyền → service
  → ResponseEnvelope → JSON → AES-GCM → TCP
  → client kiểm tra / giải mã → đối chiếu requestId → hoàn tất Future
```

| Envelope | Các trường |
| --- | --- |
| Request | `version`, `requestId`, `operation`, `payload` |
| Response | `version`, `requestId`, `ok`, `data`, `error` |
| Error | `code`, `message`, `details`, `retryable` |

`requestId` là UUID để liên kết phản hồi với yêu cầu. Khi thành công, `ok=true` và có `data`; khi thất bại, `ok=false` và có `error`. Mỗi kênh chỉ xử lý một RPC tại một thời điểm. Nhiều kênh vẫn được server phục vụ song song.

TCP là luồng byte: một lần đọc có thể chỉ nhận một phần frame hoặc dữ liệu của nhiều frame. `FrameReader` đọc prefix rồi lặp đến đủ body; kiểm độ dài trước khi cấp phát bộ nhớ.

### Cấu trúc frame RPC trên đường truyền

```text
┌────────────┬─────────────────────────────────────┬─────────────┬──────────┐
│ length     │ AAD, không mã hóa nhưng xác thực    │ ciphertext  │ GCM tag  │
│ 4 bytes BE │ 29 bytes                            │ N bytes     │ 16 bytes │
└────────────┴─────────────────────────────────────┴─────────────┴──────────┘
             └──────────── body: N + 45 bytes ────────────────────────────┘

AAD = version (4B) | direction (1B) | sequence (8B BE) | sessionId (16B)
direction: 0x01 = client → server; 0x02 = server → client
```

`length` là số byte của body, không bao gồm prefix 4 byte. Giới hạn body: handshake 32 KiB, request 4 MiB, response 16 MiB. Với RPC, giới hạn đã tính cả AAD 29B và tag 16B; plaintext tối đa tương ứng là giới hạn body trừ 45B.

Sai framing, version, chiều, session, sequence hoặc tag khiến kênh bị đóng. Nếu JSON sai nhưng vẫn lấy được `requestId` đáng tin, server có thể trả lỗi có cùng ID; nếu không, đóng kết nối.

## 2. Xử lý đa luồng phía server

[Mở sơ đồ đa luồng](02-server-threads.html). Các nhánh thành công, timeout và ngắt kết nối là các kết quả thay thế, không phải những bước nối tiếp của một request.

| Vai trò | Mặc định | Trách nhiệm |
| --- | --- | --- |
| Acceptor | 1 thread | `accept`, giữ slot kết nối, giao socket cho I/O |
| Connection admission | Tối đa 8 kết nối | Từ chối socket mới khi hết slot |
| I/O pool | 10 threads, queue 16 | Handshake, vòng đọc từng kết nối, giải mã, decode và nhận EOF |
| Compute pool | 4 workers, queue 16 | Dispatcher, service, thuật toán, serialize và phản hồi thông thường |
| Scheduler | 1 thread | Watchdog, deadline; không ghi socket kiểu blocking |
| Response writer pool | 8 threads, queue 16 | Gửi phản hồi timeout được scheduler chuyển sang |

Kích thước I/O là `maxConnections + 2`, queue I/O là `maxConnections + 8`. Writer có `max(4, maxConnections)` thread và queue `2 × maxConnections`.

Luồng bình thường:

1. Acceptor giữ slot; nếu không còn slot thì đóng riêng socket mới.
2. I/O worker hoàn tất handshake, tạo `ConnectionContext`, rồi chạy vòng đọc.
3. I/O nhận frame, xác thực và giải mã, decode request; tạo `RequestLifecycle` và deadline trước khi submit.
4. Compute task vào queue hữu hạn. I/O tiếp tục vòng đọc để phát hiện client ngắt kết nối; kết nối idle không chiếm compute worker.
5. Compute worker gọi dispatcher để kiểm phiên bản, operation allowlist và quyền, rồi chạy handler/service.
6. Chính compute worker serialize có giới hạn và gọi `WriteDeadlineGuard.writeGuarded` để trả response. Nó giành quyền terminal response trước khi ghi và dọn lifecycle sau đó.

Khi deadline thắng, scheduler giành quyền terminal response, cancel/interrupt task và giao việc gửi `TIMEOUT` cho writer pool. `tryBeginTerminalResponse` bảo đảm chỉ một bên thắng cuộc đua trả lời; compute hoàn tất muộn không được trả thêm response. Nếu compute tự phát hiện hết hạn trước, nó cũng có thể giành quyền trả `TIMEOUT` trực tiếp.

Queue compute đầy gây `SERVER_BUSY`; lỗi decode và lỗi queue có thể được trả ngay từ I/O. Khi client EOF/ngắt kết nối, I/O hủy tác vụ, đóng context và trả slot. Đây là lý do không thể mô tả mọi phản hồi đều đi qua writer pool.

Timeout mặc định: handshake 5 giây; compute 10 giây **bao gồm chờ queue**; request/write 30 giây; socket idle 10 phút. `WriteDeadlineGuard` giới hạn thao tác ghi, còn compute deadline giới hạn thời gian xử lý; đây là hai giới hạn khác nhau.

## 3. Trao đổi khóa và mã hóa gói tin

[Mở sơ đồ handshake và mã hóa](03-key-exchange.html).

Server nạp private key RSA-3072 từ PKCS12. Client có pin SHA-256 của public key cấu hình sẵn. Pin là điểm tin cậy để kiểm khóa nhận từ mạng; đăng nhập tài khoản là bước xác thực ứng dụng riêng, sau khi có kênh mã hóa.

| Bước | Hướng | Nội dung và xử lý |
| --- | --- | --- |
| 1. `SERVER_HELLO` | Server → client | Plaintext JSON H chứa version, sessionId, serverNonce 32B và public key DER dạng Base64. Client kiểm pin public key. |
| 2. `CLIENT_KEY_EXCHANGE` | Client → server | Client sinh hai khóa AES và hai nonce-prefix; đóng material 138B, mã hóa RSA-3072 OAEP để tạo K đúng 384B. Server giải mã và kiểm `SHA-256(H)`. |
| 3. `SERVER_FINISHED` | Server → client | AES-GCM với khóa S2C, sequence 0; chứa `READY` và HMAC xác nhận transcript. Client kiểm AAD, tag và HMAC. |
| 4. `CLIENT_ACK` | Client → server | AES-GCM với khóa C2S, sequence 0; chứa xác nhận transcript phía client. Server kiểm ACK trước khi bắt đầu nhận RPC. |
| 5. RPC | Hai chiều | Mỗi chiều bắt đầu sequence 1, dùng khóa, nonce-prefix và bộ đếm riêng. |

Client dùng `SecureRandom` sinh trực tiếp khóa AES, không lấy khóa từ mật khẩu và không dùng RSA để mã hóa toàn bộ dữ liệu RPC. RSA chỉ bọc material thiết lập phiên. OAEP dùng SHA-256 và MGF1(SHA-256).

Material 138 byte:

```text
AV (2B) | clientNonce (32B) | AES_C2S (32B) | AES_S2C (32B)
        | prefix_C2S (4B) | prefix_S2C (4B) | SHA-256(H) (32B)
```

Transcript và xác nhận:

```text
T = SHA-256(uint32BE(len(H)) || H || uint32BE(len(K)) || K)
serverVerify = HMAC-SHA256(AES_S2C, ASCII("ALGOVISUAL_V1_SERVER_FINISHED") || T)
clientVerify = HMAC-SHA256(AES_C2S, ASCII("ALGOVISUAL_V1_CLIENT_ACK") || T)
```

H và K là raw body thực sự đã truyền, không phải JSON được serialize lại. Hai bản xác nhận giúp hai phía kiểm tra việc nắm giữ khóa và sự thống nhất transcript.

Mỗi lần gửi RPC:

```text
nonce 12B = noncePrefix của chiều gửi (4B) || sequence (8B big-endian)
(ciphertext, tag) = AES-256-GCM(key_của_chiều_gửi, nonce, AAD, JSON_UTF8)
wire = uint32BE(29 + len(ciphertext) + 16) || AAD || ciphertext || tag
```

Nonce 12 byte được dựng lại ở hai phía, không có trường nonce riêng trên wire. AAD truyền rõ nhưng được tag bảo vệ. Bên nhận kiểm đúng version, chiều, session và sequence kế tiếp, sau đó xác thực tag; chỉ khi thành công mới chuyển plaintext lên handler. Sequence 0 dành cho handshake; sequence RPC tăng độc lập mỗi chiều, không quay vòng. Kênh tách `sendLock` và `recvLock`; lỗi mã hóa, hết sequence hoặc sai xác thực làm đóng kênh.

## Nguồn và kiểm chứng

Các sơ đồ đính kèm dẫn tới mã nguồn ở commit đã ghim. Điểm vào chính: `AlgoVisualServer`, `ServerConnectionHandler`, `ServerComputePool`, `OperationDispatcher`, `ClientHandshakeHandler`, `ServerHandshakeHandler`, `ClientKeyExchangeMaterial`, `EncryptedChannel`, `AadHeader`, `FrameReader`, `FrameWriter` và `ServerConfig`.

Cả ba HTML đã qua các cổng tự động validate, deliver, check và browser-check của Archify. Chưa có kiểm tra trực quan bằng mắt hoặc benchmark triển khai. Nội dung tiếng Việt; phần điều khiển Viewer dùng tiếng Anh dự phòng.
