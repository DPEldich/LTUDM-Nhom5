# BE-09 — Báo cáo cuối

BE-09 đã được owner review và chốt sau khi người dùng cho phép Codex sửa trực tiếp đến hết task này. Chi tiết bằng chứng và giới hạn: [BE_09_OWNER_CLOSEOUT.md](BE_09_OWNER_CLOSEOUT.md).

## Chức năng

Kho bộ dữ liệu dùng đủ7 thao tác thật qua TCP mã hóa và PostgreSQL: LIST/GET/LOAD/CREATE/UPDATE/DELETE/SET_VISIBILITY. Có phân trang, tìm kiếm, quyền owner/private/public/system, kiểm tra phiên bản, retry theo cùng ý định, đếm lượt nạp và lưu giữ sau server restart. Nạp lại Graph/CPU khôi phục dữ liệu cùng cấu hình; client không tính thuật toán cục bộ.

## Những điểm đã sửa qua review

- Lưu/sửa không chờ mạng trên luồng FX; chỉ đóng sau ACK, lỗi giữ hộp thoại mở.
- Hủy original futures khi rời màn hình; kiểm tra epoch/generation/dialog trước khi áp dụng phản hồi.
- Khôi phục cấu hình từ canonical JSON khi thiếu metadata; hỗ trợ CPU JSON array/object, lưu cấu hình đang chọn.
- Kiểm tra số nguyên chính xác, Priority bắt buộc priority, arrival0 hợp lệ, JSON trùng trường/quá sâu bị chặn.
- Giữ hỗ trợ cạnh song song; chống tràn offset; thông báo SQL không lộ chi tiết.
- Sửa ánh xạ metadata số nguyên để không gửi3.0 thay3.

## Kiểm thử

Full reactor độc lập:381 PASS (protocol111/core19/server198/client53),0 failure/error/skip. Sau chỉnh sửa ánh xạ payload cuối, nhóm client liên quan chạy lại15 PASS. Bài kiểm thử mới giữ phản hồi lưu ở trạng thái pending, chứng minh FX vẫn xử lý sự kiện và navigation hủy request.

Tệp sản phẩm thay đổi nằm trong client controllers/remote adapter/FXML/CSS và server dataset handlers/service/persistence mapping/offset. Protocol/core/auth/crypto/transport production và applied migrations được giữ nguyên. Không deploy/VPS/LAN/firewall, không in credential.

## Giới hạn

Test JavaFX kiểm tra hành vi điều khiển và event loop; không xác nhận thẩm mỹ/pixel/GPU. Một số race được kiểm tra bằng seam có kiểm soát và review guard, không phải kiểm thử mọi hoán vị thời gian. BE-10/11 vẫn TODO; quyền dùng Codex trực tiếp chỉ áp dụng đến hết BE-09.
