# USE-TRIAL — Báo cáo triển khai và nghiệm thu

Ngày: 17/10/2026. Đặc tả: `Trial.md`.

Trạng thái: PASS — owner đã review và đóng Phase Use Trial ngày 17/10/2026.

## Hành vi đã triển khai

- Use Trial là nút chữ xanh pastel dưới Đăng nhập, có hover/pressed/focus và chặn nhấn lặp khi chuyển màn hình hoặc đang đăng nhập.
- Trial là trạng thái truy cập riêng, không tạo user/profile/principal giả. Workspace bắt đầu ở Tổng quan, chỉ có bốn tab đã thống nhất và nút Thoát ở cuối sidebar.
- Graph khóa Nhập liệu nâng cao và Mô phỏng từng bước. Nút hiện hành là Xuất PNG, tiếp tục được sử dụng; không thêm CSV hoặc đổi PNG thành CSV.
- CPU khóa Nhập liệu nâng cao, Compare Algorithms, Xuất CSV và Mô phỏng từng bước.
- Bộ dữ liệu cho xem/tìm kiếm/lọc/phân trang danh sách công khai. Thêm Graph, Thêm CPU và cả bốn thao tác Nạp/Thu hồi hoặc Chia sẻ/Sửa/Xóa trong card vẫn hiện nhưng bị khóa.
- Control nghiệp vụ disabled thật; wrapper nhận chuột/Enter/Space mở một dialog với nội dung “Đăng nhập để sử dụng tính năng này”. Hủy/Escape/đóng giữ nguyên Trial; Đăng nhập trở về Form đăng nhập.
- Thoát và Đăng nhập từ dialog dọn transport, hủy tác vụ, tăng epoch và dispose workspace qua `AppSceneTransition`. Lựa chọn thuật toán chờ, cờ điều hướng và dữ liệu màn hình cũ không đi vào phiên mới.
- Kết nối Trial có trạng thái riêng `TRIAL_CONNECTED`, không bị coi là phiên đăng nhập. Lỗi transport không tự đưa Trial về login hoặc làm mất callback lỗi do đổi epoch của request.
- Client tiếp tục gọi thuật toán trên server qua TCP mã hóa. Không có engine hoặc fallback tính toán local mới.

## Quyền server cuối cùng

| Chưa có principal | Operation | Phạm vi |
| --- | --- | --- |
| Cho phép như trước | PING, AUTH_REGISTER, AUTH_LOGIN | Giữ bắt tay mã hóa và chính sách auth hiện có |
| Cho phép Trial | GRAPH_VALIDATE, CPU_VALIDATE | Validation hiện có, cùng giới hạn đầu vào |
| Cho phép Trial | GRAPH_SOLVE, CPU_SCHEDULE | Kết quả cơ bản, không cung cấp trace mô phỏng |
| Cho phép Trial | DATASET_LIST | Chỉ DatasetSummary công khai; tìm kiếm và tổng số cũng chỉ công khai; PRIVATE filter trả rỗng |
| Yêu cầu principal | CPU_COMPARE, GRAPH_TRACE, CPU_TRACE | Chặn ở dispatcher và AlgorithmService |
| Yêu cầu principal | DATASET_GET, DATASET_LOAD, DATASET_CREATE, DATASET_UPDATE, DATASET_DELETE, DATASET_SET_VISIBILITY | Không mở quyền xem chi tiết, nạp hoặc sửa dữ liệu cho Trial |
| Yêu cầu principal | AUTH_ME, AUTH_LOGOUT, PROFILE_UPDATE, PASSWORD_CHANGE | Giữ quyền tài khoản hiện có |

Server dựa trên principal thật của kết nối và operation allowlist, không tin cờ Trial do client gửi. Định dạng payload và version giao thức không thay đổi. Các giới hạn compute queue, connection admission, kích thước frame/response, validation, budget và deadline hiện có tiếp tục áp dụng cho khách; không có giới hạn thuật toán phụ thuộc user cần gỡ bỏ.

## Vị trí thay đổi

- Client: `App`, `AppState`, `ClientSessionCoordinator`, `TrialLockHelper`, các controller Login/Main/Graph/CPU/Datasets, FXML và stylesheet tương ứng.
- Protocol: `OperationType` cập nhật yêu cầu principal của năm operation Trial.
- Server: `OperationDispatcher`, `AlgorithmService`, `DatasetService`.
- Test: `TrialModeComprehensiveTest`, `OwnerTrialAcceptanceTest`, auth-gate TCP test, dataset TCP/PostgreSQL test; fixture xác thực/dọn socket cho test tài nguyên thuật toán.
- Tài liệu: auth guide, operation schemas, protocol v1, dataset remote guide, GUI remote guide và thư mục `docs/trial/`.
- Root `src/`, engine production và schema database không thay đổi.

## Bằng chứng kiểm thử

| Kiểm tra | Lệnh hoặc bằng chứng | Kết quả |
| --- | --- | --- |
| Auth gate, RPC thuật toán thật, chặn gọi trực tiếp service | ServerAuthGateAndErrorMappingTest | 8 pass trong lượt toàn reactor |
| Dataset công khai/riêng tư, tìm kiếm, quyền GET/LOAD | ServerDatasetTcpIntegrationTest | 11 pass trong lượt tập trung |
| State, UI lock, dialog thật, mất server và quyền | TrialModeComprehensiveTest | 9 pass trong lượt tập trung |
| Nghiệm thu độc lập | OwnerTrialAcceptanceTest | 8 pass: nút login, bốn tab, reset, card, click/Enter/Space, Thoát/dialog Login, controller Graph/CPU nhận kết quả từ TCP server thật, và xử lý hủy giữa chừng / login race |
| Tổng quan chọn thuật toán | OverviewAlgorithmSelectionTest | 4 pass trong lượt tập trung |
| Toàn reactor | `.\mvn.cmd test` | 531 pass, 0 failure, 0 error, 0 skip (Protocol: 111, Core: 19, Server: 211, Client: 190) |

Các lượt tập trung dùng Maven `-Dtest=...`; khi chạy qua reactor có `-Dsurefire.failIfNoSpecifiedTests=false` để module không chứa test được chọn không báo lỗi. Toàn bộ 531 test trên cả 4 module đã được thực thi và vượt qua đầy đủ qua lệnh `.\mvn.cmd test`, tuyệt đối không dùng `-DskipTests`.

Ảnh được tạo bằng JavaFX snapshot với stylesheet thực tế tại `docs/trial/screenshots/`; ảnh nghiệm thu độc lập tại `client/target/trial-owner/screenshots/`. Một số ảnh thể hiện trạng thái trước khi nhận kết quả để kiểm tra khóa; bằng chứng tính toán thật nằm trong assertion của các test RPC/controller.

## Các điểm được sửa qua review

- Giữ lỗi mạng và phục hồi trạng thái bận trong Trial thay vì làm callback lỗi bị loại bởi epoch.
- Không hủy tác vụ Graph/CPU chỉ vì session Trial chưa có principal, kể cả khi chuyển sang TRIAL_CONNECTED.
- Xóa state điều hướng tạm khi đổi phiên; giữ vòng đời dispose controller.
- Không dùng hook giả lập dialog làm bằng chứng click nút Đăng nhập: các test hiện tương tác dialog thật; không còn hook trong mã sản phẩm.
- Không mở quyền chủ sở hữu cho Trial. Các thao tác card vẫn disabled và handler/API đều chặn, dù nút được giữ hiển thị.
- Sửa fixture test tài nguyên để có principal hợp lệ và đóng socket sau test; không giảm chặn auth để làm test cũ pass.
- Test Tổng quan có lỗi phụ thuộc state/listener còn sót từ test trước trong baseline. Reset state trong setup của test này để kiểm tra thuật toán bằng phiên sạch; giữ nguyên các assertion chọn thuật toán và không tự chạy tính toán.
- Kiểm tra giải phóng cổng trong `ServerProcessIsolationTest`: bổ sung vòng chờ rebind có chặn thời gian (5 giây) với probe bind toàn địa chỉ và `SO_REUSEADDR=false` để xử lý thời gian trễ thu hồi socket/trạng thái `TIME_WAIT` của Winsock trên Windows sau khi tiến trình JVM máy chủ kết thúc; thêm assertion tiến trình đã tắt, giữ kiểm tra chiếm lại cổng và không cho phép chia sẻ cổng. Owner đã siết lại probe sau review và chạy riêng test này: 1 pass lúc 19:31:02, log `target/trial-port-final.log`.

## Hoàn tất

Đã hoàn tất checklist trong `Trial.md` và owner review. Lượt toàn reactor kết thúc 19:29:09 +07:00 ngày 17/10/2026: 531 pass, log `target/trial-final-reactor.log`. Sau đó chỉ siết kiểm tra dọn cổng trong test, đã chạy lại test liên quan thành công. Không có yêu cầu commit/push/deploy trong phase này.
