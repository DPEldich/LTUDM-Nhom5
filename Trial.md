# Phase: Use Trial — Chương trình Trải nghiệm

Ngày lập: 17/10/2026.

## 1. Mục tiêu và phạm vi

Cho phép người dùng chưa đăng nhập vào Chương trình Trải nghiệm, sử dụng các chức năng cơ bản và nhìn thấy những chức năng dành cho tài khoản đăng nhập.

Tài liệu triển khai và tiêu chí nghiệm thu Phase Use Trial. Owner đã nghiệm thu ngày 17/10/2026 sau review mã nguồn, kiểm tra giao diện và toàn bộ 531 test đạt; bằng chứng tại `docs/trial/IMPLEMENTATION_REPORT.md` và `docs/trial/OWNER_REVIEW.md`.

Nguồn hoạt động nằm trong `client`, `server`, `protocol`, `algorithm-core`. Root `src/` là mã cũ ngoài Maven reactor, không sửa để triển khai phase này. Client tiếp tục gọi server để tính toán, không bổ sung engine hoặc fallback tính toán local.

## 2. Điểm vào tại Form đăng nhập

- Thêm nút chữ **Use Trial** ngay dưới nút đăng nhập, chỉ hiện trong phần đăng nhập.
- Chỉ dùng chữ màu xanh pastel nhẹ, không nền hoặc viền; có hiệu ứng hover, nhấn và focus bàn phím theo giao diện hiện có.
- Nhấn Use Trial mở workspace tại tab **Tổng quan**, hiển thị trạng thái **Chương trình Trải nghiệm**.
- Không yêu cầu nhập thông tin đăng nhập, không tạo user giả và không gán principal của tài khoản đăng nhập.
- Chặn nhấn lặp trong lúc chuyển màn hình; vô hiệu hóa điểm vào khi đang gửi yêu cầu đăng nhập để tránh tranh chấp trạng thái.

## 3. Trạng thái truy cập và sidebar

Quản lý tập trung ba trạng thái: chưa vào workspace, Trial, đã đăng nhập. Không dùng riêng `currentUser == null` để quyết định phải quay về Form đăng nhập vì Trial cũng không có user.

Sidebar Trial chỉ hiển thị bốn tab:

1. Tổng quan.
2. Đường đi ngắn nhất.
3. Lập lịch CPU.
4. Bộ dữ liệu.

Ẩn mục tài khoản và các tab khác khỏi sidebar Trial; chặn cả điều hướng trực tiếp tới màn hình không được phép. Các liên kết từ Tổng quan vẫn hoạt động trong phạm vi quyền Trial.

Ở góc dưới sidebar, thêm nút nhỏ **Thoát**, tách khỏi danh sách tab và luôn tiếp cận được ở các kích thước cửa sổ được hỗ trợ. Nhấn Thoát quay lại Form đăng nhập, không yêu cầu xác nhận bổ sung.

Thoát Trial phải hủy tác vụ đang chạy, đóng dialog/modal, bỏ qua callback cũ, xóa trạng thái và kết quả tạm của Trial, đồng thời dọn kết nối theo vòng đời session hiện có. Khi vào Trial lại, bắt đầu bằng trạng thái mặc định. Đăng nhập thành công phải phục hồi quyền của tài khoản theo cơ chế hiện có; đăng xuất phải dọn dữ liệu riêng tư trước khi cho phép vào Trial.

## 4. Ma trận quyền

| Màn hình | Chức năng được dùng | Chức năng bị khóa |
| --- | --- | --- |
| Tổng quan | Toàn bộ chức năng trong phạm vi điều hướng Trial | Không khóa |
| Đường đi ngắn nhất | Nhập liệu cơ bản, chọn thuật toán, phân tích, khôi phục mặc định và chức năng còn lại ngoài danh sách khóa | Nhập liệu nâng cao, Xuất CSV, Mô phỏng từng bước |
| Lập lịch CPU | Nhập liệu cơ bản, chọn thuật toán, chạy lập lịch, khôi phục mặc định và chức năng còn lại ngoài danh sách khóa | Nhập liệu nâng cao, Compare Algorithms, Xuất CSV, Mô phỏng từng bước |
| Bộ dữ liệu | Xem danh sách công khai, tìm kiếm, lọc, phân trang | Thêm Graph, Thêm CPU và tất cả thao tác trong từng card, kể cả thao tác tải/sử dụng dữ liệu |

Mọi chức năng bị khóa vẫn xuất hiện với trạng thái trực quan bị vô hiệu hóa. Không ẩn nút, không thực thi hành động nghiệp vụ và không gửi yêu cầu bị cấm lên server.

Lưu ý hiện trạng: màn hình Graph đang có **Xuất PNG**, không phải Xuất CSV. Trong phase này giữ nguyên PNG và quyền sử dụng của PNG; khóa CSV nếu có đường truy cập tương ứng. Không tự thêm hoặc đổi PNG thành CSV. Ghi rõ khác biệt này trong biên bản nghiệm thu.

## 5. Dialog cho chức năng bị khóa

Thay đề xuất tooltip bằng dialog với nội dung chính xác:

> Đăng nhập để sử dụng tính năng này

Dialog có hai lựa chọn:

- **Hủy**: đóng dialog, giữ nguyên màn hình và dữ liệu Trial hiện tại.
- **Đăng nhập**: kết thúc Trial, dọn tác vụ/trạng thái tạm và quay lại Form đăng nhập. Chỉ cấp quyền đầy đủ sau khi đăng nhập thành công.

Quy ước tương tác để đồng thời đáp ứng trạng thái khóa và dialog: control nghiệp vụ bên trong được disable thật; một wrapper bao quanh nhận thao tác chọn để chỉ mở dialog. Wrapper hỗ trợ chuột và bàn phím Enter/Space, có mô tả trợ năng về yêu cầu đăng nhập. Không bật lại control nghiệp vụ chỉ để nhận click. Kiểm tra cơ chế nhận sự kiện thực tế trên JavaFX, gồm cả các nút được tạo động trong card.

Escape hoặc đóng dialog tương đương Hủy. Không mở nhiều dialog khi nhấn liên tục. Các lần cập nhật trạng thái chạy/loading/kết quả không được vô tình bật lại chức năng bị khóa.

## 6. Thiết kế triển khai

### 6.1. Client

- Bổ sung trạng thái truy cập và chính sách quyền tập trung tại tầng state/service; các controller dùng chung chính sách thay vì tự suy luận rời rạc.
- Cập nhật `LoginController`, `login.fxml` và stylesheet cho Use Trial.
- Cập nhật `App`, `AppState`, `MainController`, `main.fxml` cho điểm vào Trial, sidebar, nút Thoát, điều hướng và vòng đời màn hình.
- Rà soát `ClientSessionCoordinator` và các remote adapter: cho phép các request Trial hợp lệ mà không buộc đăng nhập hoặc tự chuyển về Form đăng nhập khi chưa có principal.
- Áp dụng khóa ở `GraphController`, `CpuController`, `DatasetsController`, FXML tương ứng và nơi tạo card động. Điều kiện enable phải kết hợp quyền với trạng thái hiện có của màn hình.
- Tạo dialog dùng chung cho mọi điểm khóa; kiểm tra quyền lại trong handler để tránh gọi nghiệp vụ qua đường khác.
- Hủy request và loại callback cũ khi chuyển Trial/đăng nhập/Thoát; dọn listener khi dispose controller.
- Khi không kết nối được server, hiển thị lỗi và khả năng thử lại trong Trial theo cơ chế hiện có.

### 6.2. Server và protocol

Hiện `OperationDispatcher` chỉ cho PING, AUTH_REGISTER, AUTH_LOGIN hoạt động khi chưa có principal; các operation khác yêu cầu xác thực. Vì vậy chỉ bổ sung UI sẽ chưa đủ để Trial chạy thuật toán và xem dữ liệu.

- Lập allowlist operation Trial cụ thể sau khi đối chiếu `OperationType`, DTO và handler: chỉ chạy Graph/CPU cơ bản, đọc danh sách/metadata công khai cần để dựng card, cùng các thao tác hỗ trợ vòng đời request thực sự cần thiết.
- Giữ yêu cầu principal cho compare, trace mô phỏng, thay đổi dữ liệu, tải/sử dụng dataset trong card và thao tác tài khoản riêng tư.
- Kiểm tra cả dispatcher và service; không gỡ auth gate toàn cục hoặc chỉ tin cờ Trial từ client.
- Dataset Trial chỉ trả dữ liệu công khai và trường cần thiết cho danh sách; không làm lộ dữ liệu riêng tư qua tìm kiếm, lọc, tổng số bản ghi hoặc truy vấn theo ID.
- Nếu một operation hiện gộp kết quả cơ bản và trace, tách quyền theo payload hoặc thiết kế operation riêng trước khi mở cho khách; không vô tình trả trace cho Trial.
- Giữ validation, giới hạn kích thước đầu vào, thời gian chạy, tài nguyên và giới hạn request hiện có; bổ sung giới hạn khách khi cơ chế hiện tại phụ thuộc user.
- Chỉ thay đổi protocol khi cần; cập nhật tài liệu operation/auth và các test bị ảnh hưởng cùng với thay đổi.

Các khóa nhập liệu nâng cao và xuất file là quyền giao diện client. Server chịu trách nhiệm bảo vệ dữ liệu và operation tương ứng, không coi việc disable nút là cơ chế bảo vệ API.

## 7. Thứ tự thực hiện

- [x] TRIAL-01: Rà soát đường gọi thực tế, lập bảng operation/payload được phép và bị khóa; xác định các auth guard cần thay đổi.
- [x] TRIAL-02: Thêm state và chính sách quyền tập trung; thiết kế vòng đời Trial, đăng nhập, Thoát và callback bất đồng bộ.
- [x] TRIAL-03: Mở quyền server giới hạn cho Trial và kiểm thử auth gate, dữ liệu công khai, giới hạn request.
- [x] TRIAL-04: Thêm Use Trial, workspace Trial, bốn tab và nút Thoát ở cuối sidebar.
- [x] TRIAL-05: Khóa các chức năng theo ma trận, thêm wrapper và dialog dùng chung cho mọi điểm khóa.
- [x] TRIAL-06: Kiểm thử luồng hoàn chỉnh, hồi quy tài khoản đăng nhập, kiểm tra giao diện và cập nhật tài liệu bàn giao.

## 8. Tiêu chí nghiệm thu

- [x] Use Trial nằm ngay dưới nút đăng nhập, có đúng kiểu chữ xanh pastel và các trạng thái tương tác.
- [x] Không nhập username/password vẫn vào Tổng quan bằng Trial; không phát sinh tài khoản hoặc principal giả.
- [x] Sidebar Trial có đúng bốn tab; nút Thoát ở góc dưới đưa về Form đăng nhập.
- [x] Tổng quan dùng được đầy đủ; Graph và CPU chạy cơ bản được qua server.
- [x] Toàn bộ chức năng khóa trong ma trận vẫn hiện, không thực thi nghiệp vụ bằng chuột, bàn phím hoặc gọi handler trực tiếp.
- [x] Chọn vùng chức năng khóa mở đúng một dialog với đúng nội dung, nút Hủy và Đăng nhập.
- [x] Hủy/Escape giữ nguyên dữ liệu Trial; Đăng nhập dọn Trial và mở Form đăng nhập.
- [x] Loading, reset, chuyển tab, nhận kết quả và dựng lại card không bật lại chức năng khóa.
- [x] Bộ dữ liệu chỉ hiển thị dữ liệu công khai; tìm kiếm, lọc và phân trang hoạt động; mọi thao tác trong card bị khóa.
- [x] Gọi trực tiếp các operation cấm khi chưa đăng nhập bị server từ chối; không lộ dữ liệu riêng tư hoặc trace.
- [x] Thoát khi request đang chạy không cập nhật kết quả cũ sang màn hình đăng nhập hoặc phiên tiếp theo.
- [x] Đăng nhập từ Trial phục hồi quyền hiện có; đăng xuất rồi vào Trial không giữ dữ liệu tài khoản.
- [x] Mất kết nối server có thông báo đúng; không phát sinh fallback tính toán local.
- [x] Kiểm tra giao diện tại kích thước cửa sổ được hỗ trợ, sidebar thu gọn nếu có, focus bàn phím và chế độ giao diện hiện có.
- [x] Chạy các test liên quan tới state, điều hướng, dialog, quyền controller, remote adapter, server auth gate và dataset; sau đó chạy kiểm thử hồi quy phù hợp của reactor, ghi lại kết quả thực tế.

## 9. Bàn giao

Ghi danh sách file thay đổi, bảng operation Trial cuối cùng, kết quả kiểm thử, ảnh kiểm chứng giao diện và các giới hạn còn tồn tại. Chỉ đánh dấu hoàn tất phase khi các tiêu chí nghiệm thu đã được kiểm chứng; không dùng số test của mốc nghiệm thu cũ làm kết quả cho phase này.
