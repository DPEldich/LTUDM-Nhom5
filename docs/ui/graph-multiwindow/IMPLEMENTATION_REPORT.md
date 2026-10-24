# GRAPH-MULTIWINDOW-01 — Owner review PASS

Ngày nghiệm thu: 2026-10-24. Executor: Antigravity, Gemini 3.8 Flash (High).
Conversation: `6f6e3d04-bc55-47ce-8eaf-47e70dec662b`; hai vòng owner refactor, sau đó Codex kiểm chứng độc lập.

## Hành vi bàn giao

- Thanh Graph chỉ xuất hiện trong mục Đường đi ngắn nhất, cạnh tên trang trên header.
- Khởi đầu Graph 1, tối đa ba Graph mở; nút + bị vô hiệu hóa khi đủ ba, tooltip đặt trên wrapper vẫn nhận hover.
- Mỗi Graph có nút đóng khi có hơn một Graph. Đóng Graph đang chọn chuyển sang Graph liền kề. Không đóng Graph cuối cùng.
- Tên mặc định sinh theo thứ tự Graph 1, Graph 2, Graph 3…; đóng rồi mở tiếp có thể thành Graph 4. Bộ sinh tránh trùng tên đang mở.
- Nhấp đúp hoặc F2 để đổi tên; Enter lưu, Escape hủy, bỏ qua tên rỗng. Rời ô nhập sẽ lưu tên hợp lệ mà không giành lại focus. Tên dài rút gọn với tooltip đầy đủ.
- Phím trái/phải chuyển Graph, Enter/Space chọn, Delete hoặc Ctrl+W đóng khi focus ở tab.
- Mỗi Graph sở hữu view FXML, GraphController, canvas, payload, nguồn/đích, thuật toán Dijkstra/A*, chế độ, kết quả và worker riêng.
- Chuyển Graph giữ trạng thái và không hủy phân tích của Graph khác. Kết quả cập nhật đúng controller khởi chạy; callback cũ bị chặn theo executionVersion/session/dataRevision hiện có.
- Modal đang mở chặn tạo, chọn và đóng Graph. Graph đầu tiên có đường bootstrap riêng để truy cập controller không để nội dung trống khi modal đang mở.
- Bộ dữ liệu và tổng quan tiếp tục dùng MainController.getGraphController/getController("graph"), nay trả về controller của Graph đang chọn.
- Đóng Graph giải phóng worker/listener/canvas; đóng shell giải phóng tất cả Graph và ngăn khởi tạo lại sau dispose.
- Rời mục Graph rồi quay lại giữ các Graph và lựa chọn trong phiên. Tác vụ bị hủy khi rời mục Graph theo chính sách hiện có. Không lưu/khôi phục qua lần tắt ứng dụng.

## Tệp triển khai

- `client/src/main/java/com/algorithmstudio/controller/GraphWorkspace.java`: tab, đổi tên, bàn phím và view/controller của từng Graph.
- `client/src/main/java/com/algorithmstudio/controller/GraphWorkspaceManager.java`: giới hạn, chọn/đóng, bootstrap, modal guard và dispose.
- `client/src/main/java/com/algorithmstudio/controller/MainController.java`: tích hợp header, routing controller đang chọn và cleanup.
- `client/src/main/java/com/algorithmstudio/controller/GraphController.java`: accessor phục vụ kiểm thử; thuật toán và logic phiên bản tác vụ giữ nguyên so với baseline.
- `client/src/main/resources/com/algorithmstudio/view/main.fxml`, `css/layout.css`: thanh tab theo theme hiện có.
- Tests: `GraphMultiwindowTest`, `GraphMultiwindowVisualCaptureTest`, bổ sung `OwnerGraphFxEpochTest`.

Không sửa root src/ cũ, protocol, algorithm-core, server, GraphCanvas, POM hoặc cấu hình bí mật.

## Kiểm chứng độc lập

Baseline: HEAD `dcd943cc7d0a070b1211418386ad209d85ca2ccb`, worktree sạch trước khi chạy.

```powershell
.\mvn.cmd -pl client -am '-Dtest=GraphMultiwindowTest,GraphMultiwindowVisualCaptureTest,GraphControllerLifecycleTest,OwnerGraphFxEpochTest,OverviewAlgorithmSelectionTest,OwnerTrialAcceptanceTest,GraphSimulationModalLayoutIntegrationTest' '-Dsurefire.failIfNoSpecifiedTests=false' test
```

Owner chạy độc lập lúc 07:32 ngày 2026-10-24 (Asia/Saigon): BUILD SUCCESS, 42 tests, 0 failures/errors/skipped. Log local: `target/graph-multiwindow-owner-verification.log`.

| Nhóm | Tests |
| --- | ---: |
| GraphMultiwindowTest | 11 |
| GraphMultiwindowVisualCaptureTest | 1 |
| GraphControllerLifecycleTest | 8 |
| OwnerGraphFxEpochTest | 2 |
| OverviewAlgorithmSelectionTest | 4 |
| OwnerTrialAcceptanceTest | 8 |
| GraphSimulationModalLayoutIntegrationTest | 8 |

Test kiểm tra dữ liệu/cấu hình/bố trí đỉnh riêng; Graph nền nhận kết quả khi Graph khác đang chọn; callback đã xếp hàng bị bỏ qua sau khi đóng Graph; executor shutdown; modal guards; đổi tên/focus; giới hạn và điều hướng. Dataset test kiểm tra hợp đồng routing controller đang chọn và áp dụng DTO, không thao tác RPC thư viện qua UI. Test callback mới dùng trạng thái tác vụ được kiểm soát để bắt việc callback cũ xóa busy/future mới.

Ảnh `screenshots/01` đến `06` đã được Codex xem (desktop sáng/tối, Graph đơn, Trial, tên dài ở 1024×640 và 960×640). Các nút trên thanh Graph nằm trong viewport; sidebar nhỏ tự thu gọn theo breakpoint. Tên file 03 còn suffix `expanded` biểu thị yêu cầu fixture ban đầu, không chứng minh sidebar thực tế đang mở rộng. Test bounds bổ sung kiểm tra vị trí nút đóng, nút + và theme toggle ở viewport nhỏ.

Giới hạn: kiểm thử bất đồng bộ dùng dịch vụ giả lập có kiểm soát; không phải nghiệm thu thao tác thủ công qua máy chủ live. Chưa tự động hóa FileChooser xuất PNG trong phase này; luồng xuất vẫn thuộc canvas/controller riêng của Graph. Không tuyên bố toàn bộ client suite xanh: lượt exploratory trước có 4 lỗi; hai nhóm Graph/modal và Trial sau đó pass trong lượt focused trên, các mismatch AccountUi01 nằm ngoài phạm vi và chưa được chứng minh baseline tại đây. Không đổi account UI/test.

Owner đã rà diff, scope, lifecycle, modal callback ownership, routing và ảnh; `git diff --check` không báo lỗi whitespace. Các ảnh move-node phát sinh từ lượt test rộng đã được trả về baseline; chỉ giữ ảnh của tác vụ này. Đóng GRAPH-MULTIWINDOW-01; không có dependency kế tiếp cần mở khóa.
