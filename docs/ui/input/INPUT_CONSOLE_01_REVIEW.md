# INPUT-CONSOLE-01 — Owner review PASS

Ngày: 2026-10-23. Người review: Codex. Triển khai qua skill antigravity-task-runner, Gemini 3.8 Flash (High), conversation `f87cf77b-28e6-4aaf-bc1f-2b5ec1457a68`, hai vòng sửa. Hai lần hết thời gian CLI được tiếp tục trong cùng vòng, không đổi model.

## Phạm vi đã kiểm tra

Parser Console và vị trí token, cạnh trùng theo hướng, số nguyên dương, chỉ số đỉnh, giới hạn khai báo; controller nhập Graph; hooks bất đồng bộ của workspace dùng chung; FXML/CSS; serializer một chiều và controls sao chép/lưu. Canvas nhận mã đỉnh chuỗi số theo contract hiện có. Không thay engine hoặc quy tắc validator của định dạng cũ.

Đã sửa sau review: khôi phục bản nháp và Nguồn/Đích theo cách nhập; bỏ phép đo ký tự ước lượng; dùng Text.rangeShape; sửa tràn chiều rộng/chồng chiều cao ở modal nhỏ; chuyển tab Chuẩn hóa sau callback hợp lệ; giữ lỗi máy chủ khi chỉ di chuyển con trỏ; phục hồi sau lỗi chuyển đổi; giữ hành vi nút Kiểm tra/Chuẩn hóa của CPU và định dạng cũ. Owner bổ sung test XML thật 37.000 cạnh (JSON dưới 2 MB, XML trên 2 MB), so sánh vùng token với chữ JavaFX và assertion chuyển tab CPU.

## Bằng chứng cuối cùng

- `.\mvn.cmd -pl client -am test '-Dtest=ConsoleInputInteractionTest,ConsoleVisualCaptureTest,ClientInputValidationResponsivenessTest' '-Dsurefire.failIfNoSpecifiedTests=false'`: BUILD SUCCESS, 22 tests, 0 failures/errors. Reactor biên dịch protocol/core/server/client; chỉ chạy các test được chỉ định.
- `.\mvn.cmd -pl protocol,algorithm-core test`: BUILD SUCCESS; protocol 127 tests (gồm 16 Console), core 19 tests, 0 failures/errors.
- `git diff --check`: PASS sau dọn khoảng trắng ở các dòng mới.
- Xem trực tiếp ảnh lỗi sáng/tối trong `target/input-console-01/screenshots/`: nhãn dòng và gạch chân khớp `5`, `99`, `abc`; nút thu gọn nằm trong viewport; ba dòng lỗi hiển thị và cuộn được; không chồng editor/hint/footer ở kích thước nhỏ. Có tổng cộng tám ảnh được test capture tạo lại.

Kiểm thử UI dùng GraphValidationService được inject; không coi đây là chạy end-to-end với tài khoản và máy chủ thật. Bộ responsiveness hiện có kiểm tra callback muộn và hủy tác vụ. Các phép cuộn trong test hình học là smoke check; không quảng bá thành kiểm thử pixel toàn bộ vị trí cuộn. Kiểm thử sao chép/lưu không tự động thao tác hộp chọn tệp hệ điều hành.

Giới hạn Console: UTF-8 2 MB, tối đa 10.000 đỉnh/50.000 cạnh và danh sách lỗi có giới hạn. Giữ quy tắc sản phẩm ít nhất 10 đỉnh và không có đỉnh cô lập. Chuyển đổi chỉ Console sang JSON/Plaintext/XML. Chưa commit hoặc đóng gói bản cài mới.

Các thay đổi có sẵn ở RunApplication.md và ảnh trial không được đưa vào phạm vi nghiệm thu. Không mở task phụ thuộc mới.
