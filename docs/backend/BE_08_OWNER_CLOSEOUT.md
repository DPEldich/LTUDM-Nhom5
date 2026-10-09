# BE-08 — Nghiệm thu owner cuối cùng

**Trạng thái: DONE / owner accepted — 2026-10-08.** Người dùng yêu cầu dừng sau BE-08; không triển khai hoặc khởi chạy BE-09.

## Thay đổi sau review loop 2

Người dùng đã cho phép Codex sửa trực tiếp các điểm còn lại. Không có vòng Antigravity thứ ba.

- Cleanup dùng 2 worker, hàng đợi hữu hạn 32. Mỗi transport giữ một admission slot từ trước khi khởi tạo đến khi đóng xong; tối đa 32 transport sống/đang chờ đóng trong process. Vì mỗi lease chỉ đưa vào cleanup một lần, việc nhận transport luôn giữ sẵn đủ chỗ đóng; khi hết chỗ, login thất bại rõ ràng, không tạo thêm kết nối và không chặn FX.
- Future logout chỉ hoàn tất sau khi `ClientAsyncTransport.close()` đã chạy xong; lỗi cleanup được truyền về caller. Không silently drop tác vụ đóng socket.
- Callback Graph/CPU Run, Compare, CPU/Graph trace và cập nhật hồ sơ kiểm tra session epoch tại thời điểm chạy trên FX. Listener mất phiên hủy tác vụ và đóng modal simulation/comparison liên quan; gỡ listener khi controller dispose.
- Kiểm thử hủy chuyển từ custom handler chặn luồng đọc request sang checkpoint bên trong engine Graph thật. Server có đúng 1 compute worker. Hủy future phải làm worker nhận interrupt và kết thúc trong timeout hữu hạn trong khi chốt vẫn đóng; RPC trước login mới bị chặn. Sau đó login mới và RPC thật thành công. Chốt chỉ được mở trong cleanup fixture.

## Kiểm chứng độc lập

Lệnh cuối cùng: `./mvnw.cmd -q test` — **EXIT 0**, session 36742.

| Module | Suites | Tests | Failures | Errors | Skipped |
| --- | ---: | ---: | ---: | ---: | ---: |
| protocol | 13 | 111 | 0 | 0 | 0 |
| algorithm-core | 7 | 19 | 0 | 0 | 0 |
| server | 35 | 185 | 0 | 0 | 0 |
| client | 7 | 38 | 0 | 0 | 0 |
| Tổng | 62 | **353** | **0** | **0** | **0** |

Trước full reactor, các nhóm owner và 24 bài encrypted client integration đã chạy targeted và đạt. Test PostgreSQL dùng schema fixture riêng, cleanup hữu hạn; không thay database/role của người dùng.

Bằng chứng mới:

- `OwnerCleanupAdmissionTest`: giữ 2 worker cleanup, xếp 32 lease vào hàng đợi, xác nhận login tiếp theo bị từ chối, future chưa báo đóng sớm, sau đó giải phóng và xác nhận toàn bộ transport đóng/hàng đợi rỗng.
- `OwnerGraphFxEpochTest`: success đã xếp hàng trên FX; đổi cấu hình/session trước khi FX xử lý; callback không ghi kết quả cũ. Đây là UI unit-test với service seam có kiểm soát, không được trình bày là bằng chứng kết nối server.
- `ClientRemoteAdapterIntegrationTest`: GUI login, profile, 7 operations, 6 CPU algorithms, long graph cost, server-off/pin/EOF/logout/relogin và cancellation bên trong engine sử dụng encrypted TCP thật + PostgreSQL fixture.

SHA-256 của production `protocol/server/algorithm-core` đối chiếu baseline BE-08: **0 file thay đổi**. Static search `DemoAlgorithmClient|MockAuth|com.algorithmstudio.core` trong `client/src/main`: **0 kết quả**; core/server chỉ có test scope trong client Maven.

## Giới hạn và điểm dừng

Giữ bố cục/animation đã duyệt; các kiểm thử GUI tự động không thay thế đánh giá thẩm mỹ của người dùng. Không tuyên bố socket/worker giải phóng tức thì: test dùng timeout hữu hạn và xác nhận interruption/capacity reuse. Không triển khai LAN/VPS, không sửa server/core/protocol production, không đọc/hiển thị mật khẩu, không tạo lại automation đánh thức. BE-09 vẫn TODO theo yêu cầu dừng của người dùng.

`BE_08_OWNER_REVIEW_2.md` và số 351 trong báo cáo loop 2 là lịch sử trước sửa owner, không phải trạng thái nghiệm thu cuối cùng; tài liệu này là kết luận owner hiện hành.
