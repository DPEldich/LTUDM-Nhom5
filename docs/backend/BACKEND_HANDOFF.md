# Bàn giao backend hiện hành — BE-11

Tài liệu này mô tả backend local sau BE-10. Cách cài và chạy: [LOCAL_RUNBOOK.md](LOCAL_RUNBOOK.md). Bằng chứng nghiệm thu: [ACCEPTANCE_MATRIX.md](ACCEPTANCE_MATRIX.md). Không có triển khai hai máy hoặc VPS trong đợt này.

## Kiến trúc và trách nhiệm

| Module | Trách nhiệm production |
|---|---|
| protocol | DTO, strict JSON, framing, handshake/mã hóa, transport TCP bất đồng bộ |
| algorithm-core | Validation nghiệp vụ, Graph/CPU, metrics, trace; được server gọi |
| server | TCP đa luồng, admission/queue có giới hạn, principal theo connection, dispatcher, PostgreSQL/auth/dataset |
| client | JavaFX nhập liệu, chuyển định dạng, gọi remote, vẽ/export kết quả và replay trace |

Root `src` là mã legacy không tham gia reactor hiện hành. Client có thể kiểm tra cú pháp để hỗ trợ nhập liệu; server quyết định tính hợp lệ nghiệp vụ và tính kết quả. Client không có fallback tính thuật toán khi server mất kết nối. Dependency server/core trong client chỉ dành cho test fixture, không phải runtime production.

Đọc [PROTOCOL_V1.md](PROTOCOL_V1.md) để biết framing, handshake, correlation, timeout và cancellation; [OPERATION_SCHEMAS.md](OPERATION_SCHEMAS.md) là contract payload/response của 21 operation, có độ ưu tiên với các mô tả tóm tắt. DTO/codec ở `protocol/src/main/java`; đăng ký handler ở server. Không tự thêm field hay chuyển số thập phân thành số nguyên khi schema yêu cầu exact integer.

## Tính toán và dữ liệu

Graph hỗ trợ Dijkstra/A*, có hướng/vô hướng; ít nhất 10 đỉnh, không đỉnh cô lập, trọng số không âm, source/target tồn tại. Không bắt buộc toàn bộ đồ thị liên thông: không có đường trả kết quả NO_PATH theo contract. Kết quả giữ định danh cạnh, đường đi và chi phí đủ cho client render. Demo/test nhỏ hoặc medium.

CPU có FCFS, SJF, Priority, RR, SRTF, MLFQ; ít nhất 4 tiến trình, burst > 0, **arrival >= 0**. Quy tắc priority, quantum và MLFQ theo schema; Compare dùng cùng bộ dữ liệu/cấu hình và trả đủ 6 thuật toán. Run/Compare/Trace do server tính; animation trên client phát lại trace, không tái chạy engine.

PostgreSQL lưu users, datasets, dataset_load_events và idempotency_records. Migrator quản lý version/checksum và DDL; app role dùng quyền runtime. Không chạy ứng dụng bằng postgres/migrator. Xem [DATABASE_GUIDE.md](DATABASE_GUIDE.md), [AUTH_GUIDE.md](AUTH_GUIDE.md), [DATASET_REMOTE_GUIDE.md](DATASET_REMOTE_GUIDE.md). Dataset có quyền private/public/owner, system readonly; load ghi usage, retry ghi có idempotency. Đổi version sai trả CONFLICT, không ép ghi đè.

## Bảo mật và vòng đời

Handshake dùng RSA-3072 OAEP SHA-256/MGF1 SHA-256 để trao khóa; payload dùng AES-256-GCM. Client xác minh public-key pin từ config local; không tự tin khóa vừa nhận qua mạng. Khóa theo connection và hướng truyền, nonce/sequence bảo vệ từng frame; tag sai khiến connection bị đóng. Không xuất private key/session key để debug. Keystore/password/config thật nằm ngoài Git.

Password tài khoản dùng PBKDF2-HMAC-SHA256 với salt riêng; mặc định 600.000 vòng, salt 16 byte và derived key 32 byte. Không lưu password rõ trong users, không trả hash/salt trong profile. DB-role credential và keystore password là credential vận hành riêng, không phải tài khoản đăng nhập GUI.

Principal thuộc connection đã đăng nhập. Logout, disconnect, idle expiry hoặc đổi password xử lý lifecycle theo AUTH_GUIDE; reconnect cần login mới. Client gọi mạng và chờ kết quả ngoài FX thread; callback kiểm tra epoch để response cũ không cập nhật phiên mới. Cancellation/close có giới hạn tài nguyên và có regression test, không dùng queue vô hạn cho cleanup.

## Lỗi và retry

| Mã | Cách xử lý của caller |
|---|---|
| BAD_REQUEST, UNSUPPORTED_VERSION, UNKNOWN_OPERATION | Sửa request/version/operation |
| VALIDATION_FAILED | Hiển thị lỗi nhập liệu và sửa dữ liệu |
| UNAUTHENTICATED, INVALID_CREDENTIALS, USERNAME_TAKEN | Login hoặc sửa thông tin tài khoản |
| FORBIDDEN, NOT_FOUND, CONFLICT | Kiểm tra quyền, dữ liệu hiện tại và version |
| RESOURCE_LIMIT | Giảm kích thước/tài nguyên request |
| SERVER_BUSY, TIMEOUT, DATABASE_UNAVAILABLE | Có thể retry có giới hạn; ghi dữ liệu phải giữ idempotency key |
| INTERNAL_ERROR | Báo lỗi đã xử lý; không coi là thành công |

Envelope lỗi có correlation và trường theo protocol; không truyền SQL/password/stack trace nội bộ về GUI. PING chỉ chứng minh transport còn sống, không chứng minh DB đang phục vụ. Timeout ghi dữ liệu không đồng nghĩa giao dịch chắc chắn chưa commit: đọc lại trạng thái hoặc retry theo idempotency contract.

## Cách kiểm chứng trách nhiệm server

1. ` .\mvn.cmd -pl client dependency:tree '-Dscope=runtime' `: kiểm tra runtime không mang server/algorithm-core. Đối chiếu client/pom.xml, không nhầm dependency test với production.
2. Tìm source client: `rg -n 'com\.algorithmstudio\.(core|server)|MockApiClient' client/src/main`. Không có đường gọi engine/mock production; đối chiếu [GUI_REMOTE_GUIDE.md](GUI_REMOTE_GUIDE.md).
3. Chạy server rồi client theo runbook; đăng nhập, Run/Compare/Trace. Dừng server và thử request mới: phải báo lỗi kết nối, không tạo kết quả mới bằng local engine. Kết quả đã vẽ trước đó có thể vẫn hiển thị.
4. Bằng chứng tự động thực tế: ServerAlgorithmTcpIntegrationTest, ClientRemoteAdapterIntegrationTest và test lifecycle/timeout trong BE-10. Smoke `--smoke-test` chỉ kiểm tra entrypoint headless, không thay cho encrypted TCP/DB tests.

## Giới hạn bàn giao

399 test PASS là owner-run BE-10 ngày 2026-10-09, không phải số test mới của BE-11. BE-11 xác minh build/install, migration status và headless recipe; không khẳng định người dùng mới đã chạy toàn bộ demo theo tài liệu. Đồ án vẫn còn yêu cầu client/server hai máy chưa kiểm chứng. Không cấu hình LAN, firewall, VPS hoặc automation đánh thức trong bước này.
