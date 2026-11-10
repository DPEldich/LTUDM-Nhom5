# Hướng dẫn sử dụng và demo

Chuẩn bị theo [hướng dẫn cài chạy](CAI_DAT_VA_CHAY.md). Giữ server và PostgreSQL chạy trong suốt buổi demo.

## Tài khoản và Trial

Đăng ký tài khoản rồi đăng nhập; đăng ký không tự đăng nhập. Tài khoản GUI khác role PostgreSQL. Chọn **Use Trial** để vào workspace chưa xác thực.

| Màn hình Trial | Được dùng | Cần đăng nhập |
| --- | --- | --- |
| Tổng quan | Điều hướng trong phạm vi Trial | Trang tài khoản |
| Graph | Nhập cơ bản, chọn thuật toán, phân tích, xuất PNG | Nhập nâng cao, mô phỏng, CSV nếu có |
| CPU | Nhập cơ bản, chạy thuật toán | Nhập nâng cao, so sánh, CSV, mô phỏng |
| Bộ dữ liệu | Danh sách công khai, tìm kiếm, lọc, phân trang, Top Star | Stared, tạo và mọi thao tác trong card, gồm tải/sử dụng, Star/Hủy Star |

Chức năng khóa mở dialog yêu cầu đăng nhập. Hủy giữ dữ liệu; Đăng nhập hoặc Thoát kết thúc Trial và quay về màn hình đăng nhập. Graph hiện xuất PNG.

### Đổi mật khẩu qua email

1. Lần đầu, mở tab **Tài khoản**, chọn **Liên kết email** và nhập địa chỉ email cùng mật khẩu hiện tại. Nhập mã 6 chữ số nhận được để lưu email. **Chỉnh sửa mật khẩu** cũng mở màn hình này nếu tài khoản chưa có email.
2. Chọn **Chỉnh sửa mật khẩu**. Máy chủ gửi mã đến email đã liên kết và popup hiển thị địa chỉ đã che. Nhập mã trong vòng 5 phút. Nút **Gửi lại mã** mở sau thời gian chờ và mã mới thay thế mã cũ.
3. Sau khi xác nhận, nhập mật khẩu hiện tại và mật khẩu mới, rồi nhập lại mật khẩu mới để hoàn tất.

## Nạp file CPU XML

Trong nhập liệu CPU, chọn **Từ file**, tải file `.xml`, bấm **Kiểm tra hợp lệ** rồi **Áp dụng**. File dùng UTF-8, tối đa 2 MB; xem mẫu [cpu.xml](../support/sample-data/cpu.xml).

```xml
<cpu>
  <processes>
    <process name="P1" arrival="0" burst="8" priority="3" />
    <process name="P2" arrival="1" burst="4" priority="1" />
    <process name="P3" arrival="2" burst="9" priority="4" />
    <process name="P4" arrival="3" burst="5" priority="2" />
  </processes>
</cpu>
```

Cần tối thiểu 4 tiến trình, tên duy nhất, arrival nguyên không âm và burst nguyên dương. Priority bắt buộc với thuật toán Priority; nếu thiếu ở thuật toán khác, mặc định là 1. Chọn thuật toán, quantum và các tham số MLFQ trên giao diện. XML được chuẩn hóa thành JSON trước khi gửi máy chủ kiểm tra.

## Kịch bản đánh giá

1. Mở Trial, kiểm tra bốn tab, chạy Graph/CPU cơ bản và thử chức năng bị khóa.
2. Thoát Trial, đăng ký rồi đăng nhập; kiểm tra quyền tài khoản được mở.
3. Graph: dùng dữ liệu mặc định hoặc nhập 10–20 đỉnh không cô lập, trọng số không âm. Chọn nguồn/đích, chạy Dijkstra và A*, đối chiếu đường đi/chi phí trên cùng đầu vào.
4. Kéo đỉnh đổi bố cục, mở nhiều workspace, xuất PNG rồi mở ảnh kiểm tra. Mở mô phỏng, thử Play/Pause/Step.
5. CPU: nhập 4–12 tiến trình có arrival bằng 0, burst dương. Chạy lần lượt 6 thuật toán, điền quantum/priority theo biểu mẫu. Kiểm tra Gantt, chỉ số và Compare trên cùng đầu vào; thử mô phỏng.
6. Lưu Graph/CPU thành dataset, tìm kiếm/lọc/phân trang, nạp lại, đổi public/private. Dùng tài khoản thứ hai kiểm tra quyền với dữ liệu công khai và riêng tư.
7. Sửa hồ sơ, đổi mật khẩu, đăng xuất và đăng nhập lại.
8. Nhập dữ liệu sai để xem thông báo. Dừng server rồi gửi yêu cầu mới: ứng dụng cần báo lỗi mạng, không tự tính kết quả mới ở client.

Không có đường đi là kết quả hợp lệ, khác lỗi nhập liệu. Dataset xung đột version cần tải lại trước khi sửa. Mất kết nối/restart server cần đăng nhập lại. Ảnh xuất và dữ liệu lưu cần mở lại kiểm tra trực tiếp.

## Tự động đồng bộ và lưu trữ bền vững bộ dữ liệu (DATASET-PERSIST-01)

Luồng lưu thành công, nạp lại sau khởi động lại và giữ bản nháp qua mất kết nối/đăng nhập lại được ghi nhận trong [báo cáo kiểm chứng](KIEM_CHUNG.md). Lịch sử xử lý nằm trong [checkpoint rà soát](history/DATASET-PERSIST-01_CHECKPOINT.md).

### 1. Luồng tự động đồng bộ khi phân tích/chạy thuật toán
- **Nạp bộ dữ liệu từ thư viện**: Khi người dùng đăng nhập và bấm nạp bộ dữ liệu của mình (loại Đồ thị hoặc CPU), không gian làm việc sẽ gắn kết danh tính bộ dữ liệu, chủ sở hữu và phiên bản hiện tại (`version`). Thanh trạng thái đồng bộ trên thanh công cụ sẽ hiển thị badge `Đã lưu (vX)`.
- **Chỉnh sửa dữ liệu & tham số cấu hình**: Người dùng có thể chỉnh sửa dữ liệu thông qua cửa sổ Nhập nâng cao (hỗ trợ JSON, XML, CSV, TXT) hoặc thay đổi trực tiếp các tham số cấu hình:
  - *Đồ thị*: Thuật toán (Dijkstra, A*), chế độ (Directed, Undirected), đỉnh xuất phát và đỉnh đích.
  - *CPU*: Thuật toán (FCFS, SJF, Priority, RR, SRTF, MLFQ), quantum cho Round Robin, quy tắc độ ưu tiên (Lower/Higher number = higher priority), tham số hàng đợi MLFQ (Q0, Q1, Q2, boost time).
  - Ngay khi có thay đổi, hệ thống sẽ đánh dấu `dirty` và hiển thị trạng thái `Có thay đổi chưa phân tích`.
- **Kích hoạt tự động lưu**: Khi người dùng bấm **Phân tích** (Graph) hoặc **Chạy thuật toán** (CPU) và kết quả được tính toán thành công:
  - Client tự động gửi yêu cầu cập nhật bất đồng bộ (`DATASET_UPDATE`) mang theo `canonicalData` và toàn bộ `configMetadata` đã phân tích cùng với phiên bản kỳ vọng (`version`) và khóa `idempotencyKey`.
  - Quá trình chạy tính toán diễn ra mượt mà, không bị chặn luồng giao diện JavaFX.
  - Sau khi máy chủ PostgreSQL xác nhận ghi thành công, phiên bản tăng lên `v(X+1)` và giao diện cập nhật badge màu xanh `Đã lưu (vX+1)`.

### 2. Khôi phục bền vững sau khi khởi động lại
- Dữ liệu và cấu hình metadata được lưu trữ bền vững trong cơ sở dữ liệu PostgreSQL.
- Khi người dùng thoát ứng dụng hoặc tắt toàn bộ máy chủ và client, sau đó khởi động lại server và mở lại ứng dụng: nạp lại bộ dữ liệu từ Thư viện sẽ khôi phục trọn vẹn cả dữ liệu chuẩn hóa lẫn cấu hình tham số thuật toán mới nhất.

### 3. Lưu thất bại và Thử lại
- Nếu mất kết nối hoặc máy chủ từ chối phiên đăng nhập, nội dung nhập, cấu hình, liên kết bộ dữ liệu và yêu cầu lưu chưa được xác nhận vẫn được giữ trong workspace hiện tại.
- Bấm **Đăng nhập để lưu**, đăng nhập lại bằng tài khoản đã mở bản nháp, rồi bấm **Thử lại**. Hộp đăng nhập mở ngay trong workspace nên dữ liệu đang sửa vẫn còn.
- Tài khoản khác không được gửi yêu cầu lưu cũ. Bản nháp được giữ để có thể quay lại đúng tài khoản.
- Thử lại dùng đúng khóa và phiên bản của yêu cầu cũ. Nếu máy chủ đã lưu nhưng phản hồi bị mất, thao tác không tăng phiên bản hoặc tạo bản sao trùng. Các bản phân tích mới hơn được gửi sau khi yêu cầu cũ được xác nhận.
- Nếu nội dung mới chỉ được nhập mà chưa phân tích, đăng nhập lại rồi phân tích để lưu. Bản nháp được giữ trong bộ nhớ khi workspace còn mở; dữ liệu đã được máy chủ xác nhận lưu mới được bảo đảm nạp lại sau khi đóng và mở ứng dụng.

### 4. Dữ liệu công khai và dữ liệu mẫu hệ thống (Lưu bản sao)
- Khi nạp dữ liệu mẫu hệ thống hoặc dữ liệu công khai của người dùng khác, thanh trạng thái hiển thị rõ nhãn chỉ đọc `Dữ liệu công khai (Chỉ đọc)` hoặc `Dữ liệu mẫu hệ thống (Chỉ đọc)`.
- Các lượt chạy phân tích thử nghiệm trên dữ liệu này sẽ không ghi đè lên bộ dữ liệu gốc.
- Người dùng có thể bấm nút **Lưu bản sao** trên thanh công cụ để sao chép toàn bộ dữ liệu và cấu hình hiện tại thành một bộ dữ liệu mới thuộc quyền sở hữu của mình.

### 5. Cảnh báo an toàn dữ liệu
- Khi người dùng đóng tab không gian làm việc hoặc đóng cửa sổ ứng dụng trong khi còn thay đổi chưa được phân tích/lưu hoặc đang lưu dở, hộp thoại xác nhận sẽ xuất hiện cảnh báo để tránh vô tình mất dữ liệu.


## Star bộ dữ liệu

- Nút **Star** nằm ở góc dưới bên phải mỗi card, dưới nhóm Nạp/Thu hồi/Sửa/Xóa và hiển thị tổng lượt Star. Khi đã chọn, sao được tô và nút chuyển thành **Hủy Star**. Mỗi tài khoản chỉ Star một lần cho mỗi bộ dữ liệu; có thể hủy rồi chọn lại, kể cả dữ liệu của mình hoặc dữ liệu hệ thống có quyền xem.
- **Top Star** cạnh thanh tìm kiếm xếp tổng lượt Star giảm dần, gồm cả bộ chưa có Star. **Stared** đưa những bộ bạn đã Star lên trước và vẫn giữ các bộ còn lại. Chọn một chế độ sẽ bỏ chọn chế độ kia; bấm lại nút đang chọn để trở về thứ tự mặc định.
- Đổi chế độ về trang 1, giữ từ khóa và loại dữ liệu. Ở “Tất cả”, chế độ Star hiển thị danh sách chung Đồ thị/CPU để giữ đúng thứ hạng toàn bộ dữ liệu.
- Trong lúc lưu Star, nút tạm khóa. Thành công sẽ tải lại trang hiện tại; lỗi giữ trạng thái đang hiển thị và cho phép thử lại. Trial xem được Top Star; Star và Stared cần đăng nhập. Star được lưu trên máy chủ, giữ qua lần đăng nhập/khởi động lại.

Bản cập nhật cần client và server cùng phiên bản, database đã áp dụng V3; xem [hướng dẫn build và migration](CAI_DAT_VA_CHAY.md#3-build-và-migration).
