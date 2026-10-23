# INPUT-CPU-CONSOLE-01 — Owner review PASS

Ngày 2026-10-23. Owner review: Codex. Baseline sạch `14e2fa6`. Triển khai theo antigravity-task-runner bằng Gemini 3.8 Flash (High), conversation `547ecd12-6748-4f97-914a-e032d98ba224`, hai vòng sửa. Không đổi model, không commit.

## Phạm vi nghiệm thu

- Thêm cách nhập CPU Console không có header: `p# arrival burst priority`. Chuẩn hóa p/P và số 0 đầu thành P#, P0 hợp lệ, mã không liên tiếp, giữ nguyên thứ tự dòng. Priority là số nguyên 32-bit có dấu; arrival không âm, burst dương. Giữ contract 4–1000 tiến trình, 2 MB và giới hạn timeline.
- Báo lỗi theo token/dòng; trùng mã kể cả dòng đầu sai/thiếu trường; dẫn tới dòng khai báo trước; đếm đủ số dòng và thông báo rút gọn khi đạt giới hạn lỗi.
- Tái sử dụng editor chung, bản nháp theo cách nhập, kiểm tra cục bộ có độ trễ, lỗi cấu hình RR/MLFQ tại ô tương ứng. Kết quả máy chủ cũ bị loại sau sửa dữ liệu/đóng modal; di chuyển con trỏ giữ lỗi/cảnh báo đã kiểm tra.
- Chuyển một chiều sang JSON/Plaintext/CSV; giữ mã/thứ tự/bốn trường; Áp dụng & Chạy commit đúng request và cờ run. File xuất CPU dùng cpu_normalized với đuôi tương ứng.
- Review diff parser, serializer, controller CPU, hooks workspace/shell dùng chung, editor, diagnostic và các test; không sửa engine, schema wire, auth/trial hoặc mã legacy root src.

## Kiểm chứng độc lập cuối cùng

1. `.\mvn.cmd -pl client -am test '-Dtest=ConsoleInputInteractionTest,ConsoleVisualCaptureTest,ClientInputValidationResponsivenessTest,CpuConsoleInteractionTest,CpuConsoleVisualCaptureTest' '-Dsurefire.failIfNoSpecifiedTests=false'`: BUILD SUCCESS, 42 tests, 0 failures/errors. Gồm CPU interaction19, CPU visual1, Graph interaction17, Graph visual1, responsiveness4. Reactor biên dịch các module phụ thuộc; đây không phải full client/server suite.
2. `.\mvn.cmd -pl protocol,algorithm-core test`: BUILD SUCCESS, protocol143 (gồm CPU Console16), core19; 0 failures/errors. Tổng số test phân biệt trong các nhóm này: 204.
3. Owner sửa test chụp ảnh CSV để đổi giá trị ComboBox qua sự kiện thật, không đặt sẵn CSV bằng API bỏ qua listener; thêm assertion nội dung bắt đầu bằng header CSV và P5. Chạy lại riêng CpuConsoleVisualCaptureTest: PASS, tám ảnh tạo lại.
4. Xem trực tiếp ảnh lỗi sáng/tối ở hộp thoại nhỏ và ảnh preview CSV trong `target/input-cpu-console-01/screenshots/`: dấu lỗi đúng token; liên kết Quantum/Dòng2 nhìn thấy trong viewport; bản CSV giữ thứ tự P5,P1,P4,P2,P6,P3. Các test cảnh thật kiểm tra liên kết và điều hướng, callback bất đồng bộ, cảnh báo, nhập từ file và bản nháp.
5. `git diff --check`: PASS. Chỉ đóng task này, không mở task phụ thuộc.

## Giới hạn bằng chứng

UI dùng validator inject và kiểm thử callback; không tuyên bố chạy end-to-end với tài khoản/máy chủ thật. Không tự động thao tác hộp chọn tệp native hoặc Clipboard ngoài các handler hiện có. Test Áp dụng xác nhận request/cờ run; không thay thế kiểm thử toàn bộ màn chính/Gantt với mọi thuật toán. Source chưa commit, chưa đóng gói bản cài mới. Tên ảnh 940x640 mô tả kích thước viewport thử, card thực được tính theo quy tắc modal của ứng dụng.

Không có lỗi chặn nghiệm thu còn lại trong phạm vi được giao.
