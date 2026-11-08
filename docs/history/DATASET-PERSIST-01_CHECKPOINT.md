# DATASET-PERSIST-01 — checkpoint rà soát

**Trạng thái hiện tại: đã nghiệm thu sau phần sửa trực tiếp của Codex/Lien, 85/85 test đạt.** Lịch sử dừng Antigravity và kết quả trước khi sửa được giữ phía dưới, không phải lỗi còn tồn tại ở bản hiện tại.

- Thời điểm: 02/11/2026, múi giờ Asia/Saigon.
- Workspace: `D:\AlgoVisual`.
- Trạng thái tại lần rà Antigravity: **blocked tại bước nghiệm thu**, chưa đóng tác vụ, chưa commit. Phần tiếp tục trực tiếp của Codex/Lien được ghi ở cuối tài liệu.
- Antigravity conversation: `81066bba-a68a-4334-b885-4425b15ff039`.
- Model cố định: `gemini-3.8-flash-high` — Gemini 3.8 Flash (High).
- Đã chạy một lượt triển khai và hai vòng yêu cầu sửa trong cùng conversation. Hai lần hết thời gian chờ CLI không phải hết quota.
- Lý do dừng: skill antigravity-task-runner yêu cầu dừng khi cùng vấn đề không được sửa sau hai vòng. Giữ liên kết và yêu cầu thử lưu khi mất kết nối đã được nêu ở cả hai vòng, nhưng kiểm tra cuối vẫn tái hiện lỗi.

## Đã làm và kiểm chứng

Đồ thị và CPU giữ thông tin bộ dữ liệu theo workspace, gửi cập nhật sau phân tích thành công, nhận phiên bản mới, hiển thị trạng thái lưu, hỗ trợ lưu bản sao dữ liệu của người khác và có xác nhận trước thao tác đóng/nạp đè dữ liệu chưa lưu. Dùng API và schema hiện có; không đổi cấu hình hoặc dữ liệu người dùng thật.

- Antigravity chạy 39 test client đạt: coordinator 9, lifecycle helper 5, remote adapter 14, graph visual 3, graph controller lifecycle 8.
- Codex/Lien bổ sung và chạy `DatasetAnalysisPersistenceTest`: 3 test đạt. Hai controller thực sự gửi dữ liệu/cấu hình mới sau phân tích; controller mới khôi phục đúng dữ liệu/cấu hình, lần lưu tiếp dùng phiên bản mới; tính toán thất bại không cập nhật.
- `ServerDatasetDurablePersistenceTest`: 1 test đạt trên PostgreSQL với schema riêng. Cập nhật cả Graph/CPU, đóng client/server/pool, mở pool/server/client mới rồi `DATASET_LOAD`; đối chiếu nội dung JSON, phiên bản và cấu hình.
- Tổng: 43 test đạt. Không chạy lại toàn bộ suite của dự án.
- Các thay đổi CPU XML và `support/sample-data/` từ yêu cầu trước được giữ nguyên.

Lệnh tái kiểm tra:

```powershell
.\mvn.cmd -pl client -am '-Dtest=DatasetAnalysisPersistenceTest,WorkspaceDatasetCoordinatorTest,WorkspaceDatasetPersistenceTest,ClientDatasetRemoteAdapterTest,GraphVisualCaptureTest,GraphControllerLifecycleTest' '-Dsurefire.failIfNoSpecifiedTests=false' test
.\mvn.cmd -pl server -am '-Dtest=ServerDatasetDurablePersistenceTest' '-Dsurefire.failIfNoSpecifiedTests=false' test
git diff --check
```

## Lỗi còn lại đã xác nhận

`ClientSessionCoordinator.send(...)` xử lý lỗi transport bằng cách xóa `currentProfile`, chuyển DISCONNECTED rồi gọi `AppState.setCurrentProfile(null)`. User listener mới trong cả GraphController và CpuController chuyển tiếp `null` vào `WorkspaceDatasetCoordinator.onUserChanged(null)`. Hàm này gọi `clear()` khi workspace đã gắn với user ID, xóa active dataset và mutation request, hủy future đang lưu. Vì vậy mất kết nối thật không bảo toàn liên kết/yêu cầu để thử lưu lại như kế hoạch.

Harness độc lập của Codex/Lien tại thời điểm rà soát:

```text
COPY_FUTURE_CANCELLED=false                         # đạt sau sửa
NEWER_UNANALYZED_EDIT_REMAINS_DIRTY=true             # đạt sau sửa
ANALYSIS_WRITE_ORDER=[A, C]                         # đạt sau sửa
CONNECTION_LOSS_RETAINS_DATASET_AND_RETRY=false      # lỗi còn lại
```

Harness nằm tạm ở `C:\Users\THANH NHAN\AppData\Local\Temp\algovisual-dataset-review-c451f221427c42b4a49d6e44c9b32b09\DatasetOwnerReview.java`. Ca cuối đặt authenticated profile, gắn một dataset thuộc chủ tài khoản, bắt đầu lưu, xóa profile rồi gọi `onUserChanged(null)` theo đúng đường user listener và hoàn tất request bằng lỗi kết nối. Sau đó active dataset không còn và trạng thái không phải FAILED.

## Kiểm tra bổ sung còn thiếu

Các test helper dùng client giả lập nên không bắt được tác dụng phụ xóa phiên của coordinator thật. Cần test tích hợp lỗi TCP thật, đăng nhập lại cùng tài khoản và thử lưu lại cùng mutation key/version. Tài khoản khác phải không được dùng mutation cũ. Cần phân biệt mất kết nối với đăng xuất chủ động theo cơ chế phiên hiện có.

Hai chỗ gọi `datasetClient.updateAsync(...)` và `createAsync(...)` cũng chưa có xử lý ngoại lệ ném đồng bộ trước khi trả future; cần kiểm tra tránh trạng thái SAVING bị treo nếu adapter ném lỗi. Đây là phát hiện từ rà mã, chưa có test tái hiện trong repo.

## Quyết định tại thời điểm dừng Antigravity

Cần quyết định của người dùng: cho Codex/Lien trực tiếp sửa phần còn lại, hoặc chỉ định model khác cho Antigravity. Không tự đổi model hoặc mở vòng Antigravity tiếp theo cho cùng vấn đề. Khi được tiếp tục, đọc checkpoint, kiểm tra working tree và process còn chạy trước; giữ nguyên các thay đổi đã có. Chỉ nghiệm thu khi lỗi mất phiên được sửa và test tích hợp tương ứng đạt.

## Tiếp tục trực tiếp — 02/11/2026

Người dùng đã yêu cầu Codex/Lien trực tiếp sửa tiếp và kiểm thử đầy đủ, không tiếp tục Antigravity. Giữ nguyên phần lịch sử phía trên để phân biệt trạng thái trước và sau sửa.

Đã sửa nguyên nhân gốc tại coordinator dùng chung cho Graph/CPU: mất principal hoặc đổi tài khoản không còn xóa bản nháp/yêu cầu chưa được xác nhận. Mọi lần gửi tiếp phải có principal đã xác thực khớp tài khoản mở bản nháp. Phản hồi cũ không thể hoàn tất một lần thử lưu mới. Thử lưu lại dùng nguyên mutation key/version, kể cả khi database đã commit trước khi mất socket. Cùng cơ chế xử lý cập nhật và tạo bản sao, bao gồm lỗi adapter ném đồng bộ hoặc không trả future.

Khi máy chủ trả UNAUTHENTICATED, client xóa phiên cũ và yêu cầu đăng nhập lại thay vì tiếp tục dùng một phiên bị từ chối. Nút đăng nhập trên workspace và menu tài khoản mở hộp đăng nhập trong màn hình hiện tại. Không thay root scene đang chứa bản nháp.

Test tích hợp mới dùng TCP mã hóa và PostgreSQL/schema riêng, ngắt socket trước commit, sau commit, tạo bản sao đã commit nhưng mất phản hồi và phiên bị máy chủ từ chối. Mỗi luồng cập nhật kiểm tra cả Graph/CPU, chặn tài khoản khác, đăng nhập lại tài khoản cũ, thử lưu cùng key/version và nạp lại dữ liệu đúng. Bản sao sau thử lại chỉ có một bản ghi trong database.

Kết quả nghiệm thu cuối cùng và lệnh kiểm chứng được cập nhật tại [KIEM_CHUNG.md](../KIEM_CHUNG.md). Bản nháp chưa lưu chỉ giữ trong workspace đang mở; không bổ sung kho bản nháp trên đĩa. Không đổi cấu hình/database người dùng thật, không thêm dependency, chưa commit.

Nghiệm thu cuối: 80 test client, 4 test protocol và 1 test server đều đạt trong một lượt reactor BUILD SUCCESS. Kiểm tra Principal và bắt đầu gửi mutation được bảo vệ bằng cùng session lock, bao gồm ca đổi tài khoản ngay trước dispatch. Các lỗi mất kết nối/mất phiên và ngoại lệ đồng bộ nêu trong checkpoint cũ đã được xử lý. Không còn chặn kỹ thuật trong phạm vi này.
