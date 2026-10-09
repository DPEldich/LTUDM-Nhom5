# Đối chiếu nghiệm thu local — BE-11

Phạm vi: backend local trên một máy, hai tiến trình client/server qua TCP thật. **Chưa nghiệm thu yêu cầu triển khai trên hai máy LAN/Internet; chưa deploy VPS.** Tài liệu này không thay rubric/chấm điểm của thầy.

Bằng chứng tổng hợp: [BE_10_OWNER_CLOSEOUT.md](BE_10_OWNER_CLOSEOUT.md). Owner chạy độc lập `.\mvn.cmd test`, exit 0, kết thúc 2026-10-09 00:36:23 +07:00: protocol 111 + algorithm-core 19 + server 206 + client 63 = **399 test**, failure/error/skip đều 0. Đây là baseline BE-10 được bàn giao, không phải lần chạy test mới trong BE-11. Các tên test dưới đây tìm trong `server/src/test`, `client/src/test`, `protocol/src/test` và `algorithm-core/src/test`.

| Yêu cầu | Hiện thực và bằng chứng | Kết luận trong phạm vi |
|---|---|---|
| Java client–server socket | Reactor 4 module, encrypted TCP; ServerAlgorithmTcpIntegrationTest, ClientRemoteAdapterIntegrationTest | Đã kiểm chứng local |
| Client/server hai máy LAN/Internet | Test localhost không thay thế hai máy | Chưa thực hiện |
| Server đa luồng phục vụ nhiều client | ServerThreeClientFaultIsolationTest: barrier 3 handler, principal/correlation/kết quả riêng; ServerLifecycleDeterminismTest | Đã kiểm chứng local |
| Mã hóa lai, khóa riêng mỗi client | HandshakeIntegrationTest; ServerResilienceAndLifecycleIntegrationTest; pin, khóa từng connection, AEAD tamper fail-closed | Đã kiểm chứng local |
| Password hash, không plaintext | PostgresAuthIntegrationTest; ServerAuthTcpIntegrationTest; PBKDF2/salt và DTO profile | Đã kiểm chứng local |
| Validation lỗi được xử lý | Strict codec/schema, ServerAlgorithmTcpIntegrationTest, SqlStateClassifierTest; server còn phục vụ sau lỗi | Đã kiểm chứng local |
| Toàn bộ validation nghiệp vụ/tính toán ở server | Module/runtime isolation, ClientRemoteAdapterIntegrationTest, [handoff](BACKEND_HANDOFF.md) | Đã kiểm chứng local |
| Graph nhập file/chuyển định dạng, tối thiểu 10 đỉnh, không cô lập, trọng số >=0 | Server Graph validation, remote adapter; source/target, NO_PATH, long cost/edge identity; GUI normalization và renderer | Đã kiểm chứng local; demo nhỏ/medium |
| Đường đi/cost, vẽ toàn graph và export ảnh | Server trả graph/path/cost; client render/export giữ GUI đã duyệt; BE-08 closeout | Đã review; không tuyên bố BE-11 chạy demo export mới |
| CPU nhập form/file, constraints | Server validation: burst>0, **arrival>=0**, quantum>0, priority theo algorithm; typed schema tests | Đã kiểm chứng local |
| CPU 6 thuật toán, metrics/Gantt | FCFS/SJF/Priority/RR/SRTF/MLFQ; core tests + ServerAlgorithmTcpIntegrationTest + ClientRemoteAdapterIntegrationTest | Đã kiểm chứng local |
| Hoạt hình từng bước Graph/CPU | Server trace, client replay; OwnerTraceWireBudgetTest, ClientJavaFxSmokeTest, lifecycle regression | Đã kiểm chứng; FX smoke dùng service fixture ở một số case |
| So sánh trên cùng dữ liệu | Compare 6 algorithm tại server; remote adapter/schema tests | Đã kiểm chứng local |
| GUI trực quan/phản hồi mạng chậm | ClientDelayedResponseAndLifecycleTest có actual encrypted TCP + FX sentinel; modal close/epoch; OwnerGraphFxEpochTest | Đã kiểm chứng các tình huống ghi trong closeout |
| Tài khoản lưu DB | PostgreSQL migration/repository/auth và restart tests; [BE-06 report](BE_06_REPORT.md) | Đã kiểm chứng DB thật |
| Mẫu dùng chung/chia sẻ/usage | ServerDatasetTcpIntegrationTest; ClientDatasetRemoteAdapterTest; OwnerDatasetDialogTest; [BE-09 closeout](BE_09_OWNER_CLOSEOUT.md) | Đã kiểm chứng quyền, idempotency, persistence local |
| Server/DB lỗi, cancel, restart | ServerResilienceAndLifecycleIntegrationTest, OwnerCleanupAdmissionTest; proxy outage sở hữu riêng, không tắt dịch vụ PostgreSQL | Đã kiểm chứng tình huống có kiểm soát |
| Tài liệu chạy lại, config không secrets | [runbook](LOCAL_RUNBOOK.md), config/*.properties.example; BE-11 closeout | Recipe build/status/headless đã chạy; setup mới cần credential riêng |
| VPS/Internet bonus | Không thuộc đợt thực hiện | Chưa thực hiện |

## Kịch bản demo đề nghị

Theo runbook: server → client → đăng ký/login → Graph 10–20 đỉnh → Run/animation/export → CPU 4–12 tiến trình, có arrival=0 → Run 6 thuật toán/Compare → save/share/load dataset → logout/login. Seed demo chỉ bật opt-in; không mặc định hứa có account demo hoặc system datasets. Dataset/tài khoản test không phải nội dung demo mặc định.

## Phần còn lại ngoài phạm vi

Khi có yêu cầu mới, chuẩn bị host/port và pin cho client trên máy thứ hai, rồi kiểm chứng kết nối, nhiều client và lỗi mạng giữa hai máy. Đây chỉ là ghi chú kế hoạch; BE-11 không đổi network binding, firewall hay triển khai.
