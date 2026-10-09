# BÁO CÁO KỸ THUẬT GÓI CÔNG VIỆC BE-08
## Đấu Nối Giao Diện Đồ Họa Client JavaFX Vào Hệ Thống Máy Chủ Mã Hóa Từ Xa (Remote Client GUI Wiring)
### Lịch sử báo cáo Formal Loop 2; nghiệm thu owner cuối cùng ở tài liệu riêng

**BE-08 đã được owner nghiệm thu sau sửa trực tiếp: 353/353 test PASS. Xem [BE_08_OWNER_CLOSEOUT.md](BE_08_OWNER_CLOSEOUT.md). Số 351 và các mô tả bên dưới phản ánh bản loop 2 trước sửa owner.**

---

### 1. TỔNG QUAN THỰC HIỆN VÀ PHẠM VI (EXECUTIVE SUMMARY)

Gói công việc **BE-08** đã hoàn thành toàn diện việc chuyển đổi và đấu nối phân hệ ứng dụng giao diện đồ họa JavaFX (`client`) sang giao tiếp từ xa qua mạng với máy chủ `AlgoVisualServer` thông qua giao thức nhị phân mã hóa chuẩn v1 (`protocol`), tuân thủ tuyệt đối các yêu cầu kỹ thuật và ràng buộc kiến trúc sau hai vòng tinh chỉnh quy chuẩn (Formal Loop 1 & Formal Loop 2):

- **Loại bỏ hoàn toàn cơ chế xác thực giả lập và tính toán cục bộ (Zero Mock Auth & Zero Local Fallback)**:
  - Phân hệ `client` không còn sử dụng bất kỳ lớp giả lập nào (`MockAuth`, `DemoAlgorithmClient`, `LocalDemo`).
  - Giao diện không tự động điền sẵn tài khoản demo (`demo`/`demo123`) trong môi trường sản xuất; không mặc định giả định có tài khoản công khai.
  - Sau khi đăng ký tài khoản thành công qua `AUTH_REGISTER`, phiên làm việc **không tự động đăng nhập**; người dùng phải đăng nhập tường minh bằng thông tin tài khoản đã tạo. Mật khẩu được xóa sạch khỏi bộ nhớ ngay khi hoàn thành lệnh gọi.
  - Phân hệ sản xuất `client` chỉ phụ thuộc duy nhất vào `protocol`; phân hệ `algorithm-core` được cô lập triệt để trong `<scope>test</scope>` (chỉ dùng cho các bài test hoặc runner kiểm thử chất lượng giao diện).
- **Kênh truyền mã hóa Client-Server (Encrypted Client-Server Channel)**:
  - Kết nối qua bộ truyền thông bất đồng bộ có giới hạn `ClientAsyncTransport` (1 RPC in-flight, tối đa 8 RPC xếp hàng).
  - Khóa bắt tay RSA-3072, mã hóa khung tin AES-256 GCM (máy chủ giải mã và xử lý yêu cầu), kiểm tra mã ghim khóa công khai SHA-256 (Public Key Pinning) fail-fast trước khi mở kết nối mạng.
- **Kiểm tra đầu vào bất đồng bộ ngoài luồng FX, cô lập thế hệ và bảo vệ hàng đợi bão hòa (Off-FX Validation & Rejection Safety)**:
  - Phân tích cú pháp và hiển thị dữ liệu chuẩn hóa tức thì trên luồng giao diện FX.
  - Kiểm tra nghiệp vụ từ xa (`GRAPH_VALIDATE`, `CPU_VALIDATE`) thực thi bất đồng bộ ngoài luồng trên bộ luồng giới hạn (`VALIDATION_EXECUTOR`, hàng đợi tối đa 16).
  - Nút Áp dụng (Apply / Apply & Run) tạm thời bị vô hiệu hóa cho đến khi máy chủ phản hồi 0 lỗi.
  - Mọi thao tác gõ phím mới (`invalidate`), chuyển tab định dạng, thay đổi phiên kết nối hoặc đóng hộp thoại (`dispose`) lập tức hủy bỏ tác vụ RPC đang chạy và loại bỏ triệt để phản hồi lỗi thời (stale responses).
  - Loại bỏ hoàn toàn `DiscardOldestPolicy`: áp dụng chiến lược từ chối an toàn tài nguyên (purge tác vụ đã hủy, thông báo "Hệ thống bận", khôi phục trạng thái nút trên FX mà không làm rò rỉ tác vụ hay nghẽn giao diện).
- **Xử lý bất đồng bộ triệt để ngoài luồng JavaFX (Off-FX Threading & Epoch Isolation)**:
  - Tuyệt đối không có lệnh gọi chặn `get()`, `join()`, hay `await()` trên luồng sự kiện JavaFX (`JavaFX Application Thread`).
  - Mọi thao tác kết nối, bắt tay, gửi yêu cầu, hủy phiên, đóng kết nối đều được đưa sang luồng nền (`lifecycleExecutor` / `CompletableFuture`).
  - Toàn bộ các bước cập nhật trạng thái `AppState` và hoàn tất `CompletableFuture` được đồng bộ hóa nghiêm ngặt dưới khóa (`synchronized (lock)`) theo thế hệ phiên (`generation`), ngăn chặn hoàn toàn lỗi đăng nhập cũ thất bại xóa trắng `AppState` của phiên mới.
  - Đăng nhập GUI trả về vé phiên tường minh (`LoginTicket`), ngăn chặn việc từ chối nhầm callback chuyển cảnh workspace hợp lệ.
  - Mọi thao tác hủy (`cancel`) và gián đoạn (`InterruptedException`) được lan truyền nhất quán, phục hồi cờ interrupt và hủy CompletableFuture mạng bên dưới.
- **Bảo toàn chi phí đường đi 64-bit phi tổn thất (Lossless 64-bit Cost)**:
  - Dữ liệu `totalCost` dạng `long` 64-bit được chuyển tiếp và lưu giữ trọn vẹn qua lớp wire DTO và domain result, đã kiểm chứng thực tế với chi phí đường đi $19,327,352,823\text{ L}$ mà không bị ném lỗi `ArithmeticException` hay tràn số nguyên 32-bit.
- **Bảo toàn nguyên vẹn mã nguồn máy chủ, lõi thuật toán và giao thức**:
  - Không sửa đổi bất kỳ tệp mã nguồn sản xuất nào của `server`, `algorithm-core`, hay `protocol` (SHA-256 toàn bộ các tệp sản xuất được bảo toàn nguyên vẹn 100%).
  - Không sửa đổi mã nguồn legacy tại thư mục gốc `src/`.
  - Toàn bộ 317 bài kiểm thử baseline accepted được bảo toàn 100%.

---

### 2. CÁC TỆP ĐÃ SỬA ĐỔI VÀ NÂNG CẤP TRONG VÒNG FORMAL LOOP 2

#### 2.1. Mã nguồn sản xuất Client (`client/src/main`):
1. [ClientSessionCoordinator.java](file:///D:/AlgoVisual/client/src/main/java/com/algorithmstudio/service/remote/ClientSessionCoordinator.java):
   - **Cơ chế vé đăng nhập tường minh (`LoginTicket`)**: Cung cấp bản ghi `public record LoginTicket(CompletableFuture<PublicProfileDto> future, long generation)` và phương thức `loginWithTicket(username, password)`. Thế hệ phiên được cấp phát nguyên tử bên trong khối đồng bộ hóa `synchronized (lock)`, giúp luồng GUI nhận diện chính xác epoch mà không phụ thuộc vào việc suy đoán thế hệ trước hay sau khi bắt đầu.
   - **Chiến lược từ chối bão hòa an toàn tài nguyên (Resource-Safe Bounded Rejection)**:
     - Thay thế triệt để `DiscardOldestPolicy` trong `lifecycleExecutor` bằng bộ xử lý `RejectedExecutionHandler` an toàn: dọn dẹp hàng đợi bằng `purge()`, hủy các tác vụ `FutureTask` đang xếp hàng và ném `RejectedExecutionException`.
     - Bổ sung bộ luồng daemon dọn dẹp chuyên dụng `DEDICATED_CLEANUP_EXECUTOR` phục vụ việc đóng socket và kênh truyền (`closeTransportSafely`) ngay cả khi hàng đợi vòng đời bị bão hòa cực hạn, ngăn chặn rò rỉ kênh truyền hoặc treo Future mãi mãi.
     - Trong `logout()`, bắt `RejectedExecutionException` và bảo đảm đóng transport, xóa trạng thái và hoàn tất `logoutFuture` sạch sẽ.
   - **Bảo vệ nguyên tử đồng bộ hóa trạng thái phiên (`AppState`)**:
     - Đưa toàn bộ các lệnh `syncAppStateUser(null)` và hoàn tất `deliveryFuture.complete` / `completeExceptionally` vào bên trong phạm vi bảo vệ của `synchronized (lock)` theo đúng thế hệ phiên (`gen == sessionGeneration.get()`) và danh tính transport (`transport == currentTransport`).
     - Ngăn chặn triệt để trường hợp một phản hồi thất bại từ phiên đăng nhập cũ (đến trễ sau khi đã ngắt kết nối/thử lại) xóa nhầm `AppState` của phiên đăng nhập mới đã thành công.
     - Tái cấu trúc `updateProfile()` sử dụng `deliveryFuture` và khóa bảo vệ tương đồng với `send()`, bảo đảm hoàn tất ngoại lệ `CancellationException` khi thế hệ phiên thay đổi.
2. [LoginController.java](file:///D:/AlgoVisual/client/src/main/java/com/algorithmstudio/controller/LoginController.java) & [AuthModalController.java](file:///D:/AlgoVisual/client/src/main/java/com/algorithmstudio/controller/AuthModalController.java):
   - Sử dụng `loginWithTicket` để nhận vé tác vụ với thế hệ `ticket.generation()` được gán chính xác từ `coordinator`.
   - Bảo vệ callback chuyển cảnh `App.enterWorkspace()`: chỉ kích hoạt khi bộ điều khiển chưa bị giải phóng (`!disposed`) và thế hệ phiên vẫn khớp với vé đăng nhập đã cấp.
   - Gỡ bỏ hoàn toàn việc điền sẵn thông tin đăng nhập demo (`demo`/`demo123`).
   - Đấu nối phương thức `dispose()` với vòng đời giao diện: hủy đăng ký listener thuộc tính cảnh/cửa sổ (`sceneProperty`, `windowProperty`) và giải phóng bộ điều khiển khi chuyển cảnh trong [App.java](file:///D:/AlgoVisual/client/src/main/java/com/algorithmstudio/App.java).
   - Xóa trắng các trường mật khẩu ngay sau khi hoàn thành thao tác.
3. [InputWorkspaceController.java](file:///D:/AlgoVisual/client/src/main/java/com/algorithmstudio/controller/InputWorkspaceController.java) & [SharedInputModalController.java](file:///D:/AlgoVisual/client/src/main/java/com/algorithmstudio/controller/SharedInputModalController.java):
   - Thay thế `DiscardOldestPolicy` trong `VALIDATION_EXECUTOR` (hàng đợi 16 tác vụ) bằng chiến lược từ chối an toàn: dọn dẹp tác vụ đã hủy và ném `RejectedExecutionException`.
   - Trong `validate(false)`, bắt ngoại lệ `RejectedExecutionException` và kích hoạt `task.onRejected()` trên luồng FX: hiển thị thông báo "Hệ thống bận", vô hiệu hóa các nút Apply mà không gây ngoại lệ unhandled hay làm đơ giao diện.
   - Di chuyển đăng ký `navListener`, `userListener`, `sessionListener` sang phương thức `finish()` sau khi các trường của lớp con đã được khởi tạo hoàn tất, tránh xung đột khởi tạo.
   - Áp dụng cơ chế theo dõi chuyển đổi trạng thái nguyên tử (`prev == AUTHENTICATED && state != AUTHENTICATED`) cho các listener phiên/người dùng, chỉ kích hoạt hủy khi thực sự chuyển đổi từ trạng thái đã xác thực sang mất kết nối/đăng xuất (tránh hủy nhầm quá trình kiểm tra ban đầu khi modal vừa mở).
   - Phương thức `isCurrentValid()` đối chiếu chặt chẽ với thế hệ phiên hiện tại (`coordinator.getGeneration()`), đồng thời xóa trắng snapshot hợp lệ ngay khi bắt đầu một lượt kiểm tra mới.
   - Bổ sung bộ lọc phím `KeyCode.ESCAPE` trên hộp thoại để gọi `handleClose()` đồng nhất với nút bấm X và Hủy.
4. [RemoteAlgorithmClient.java](file:///D:/AlgoVisual/client/src/main/java/com/algorithmstudio/service/remote/RemoteAlgorithmClient.java):
   - Hiện thực hóa `AlgorithmClient` kết nối trực tiếp đến máy chủ qua `GRAPH_SOLVE` và `CPU_SCHEDULE`.
   - Ánh xạ phi tổn thất `mapDtoToGraphResponseLossless` bảo toàn `long totalCost` (đã chứng minh với $19,327,352,823\text{ L}$).
   - Kiểm tra chặt chẽ đầu vào: từ chối số thực và kiểm tra tràn số nguyên nghiêm ngặt bằng `BigDecimal.intValueExact()` (từ chối `BigInteger("18446744073709551617")`).
5. [ClientErrorMapper.java](file:///D:/AlgoVisual/client/src/main/java/com/algorithmstudio/service/remote/ClientErrorMapper.java):
   - Ánh xạ 15 mã lỗi chuẩn sang tiếng Việt thân thiện, không làm lộ stacktrace hay thông tin nhạy cảm.

#### 2.2. Bộ kiểm thử đơn vị và tích hợp Client (`client/src/test`):
- [ClientInputValidationResponsivenessTest.java](file:///D:/AlgoVisual/client/src/test/java/com/algorithmstudio/controller/ClientInputValidationResponsivenessTest.java) (4 bài kiểm thử):
  1. `delayedRemoteValidationDoesNotBlockJavaFxApplicationThread`: Xác thực từ xa diễn ra hoàn toàn ngoài luồng FX, không làm đơ giao diện khi máy chủ có độ trễ; nút Apply bị vô hiệu hóa trong khi đang chờ và được bật khi nhận 0 lỗi.
  2. `invalidateBeforeResponseDropsStaleValidationResponse`: Thay đổi nội dung trước khi máy chủ phản hồi lập tức tăng thế hệ kiểm tra, loại bỏ kết quả cũ và giữ nút Apply vô hiệu hóa.
  3. `modalDisposeCancelsActiveValidationTask`: Đóng hộp thoại (dispose) hủy bỏ ngay lập tức tác vụ kiểm tra đang chạy.
  4. `testValidationQueueSaturationRejection`: Kiểm tra bão hòa hàng đợi xác thực (20 tác vụ), chứng minh hệ thống xử lý từ chối an toàn, hiển thị "Hệ thống bận", giải phóng hàng đợi mà không rò rỉ tác vụ hay làm đơ giao diện.
- [OwnerRemoteInputMappingTest.java](file:///D:/AlgoVisual/client/src/test/java/com/algorithmstudio/service/remote/OwnerRemoteInputMappingTest.java) (4 bài kiểm thử):
  - Ánh xạ DTO chính xác, từ chối số thực và kiểm tra nghiêm ngặt không ép kiểu tràn số nguyên (`BigInteger` vượt ngưỡng).
- [OwnerSessionInvalidationTest.java](file:///D:/AlgoVisual/client/src/test/java/com/algorithmstudio/service/remote/OwnerSessionInvalidationTest.java) (2 bài kiểm thử):
  - Kiểm tra cấu hình nghiêm ngặt (từ chối mã PIN sai chuẩn hex/độ dài, endpoint sai, không âm thầm fallback).
  - Cô lập phiên: khi mất kết nối, phiên chuyển sang `DISCONNECTED` và xóa sạch thông tin người dùng.
- [ClientLoginFxmlSmokeTest.java](file:///D:/AlgoVisual/client/src/test/java/com/algorithmstudio/controller/ClientLoginFxmlSmokeTest.java) (2 bài kiểm thử):
  - Kiểm tra tải nạp FXML giao diện đăng nhập không lỗi.
- [ClientRemoteAdapterIntegrationTest.java](file:///D:/AlgoVisual/client/src/test/java/com/algorithmstudio/service/remote/ClientRemoteAdapterIntegrationTest.java) (24 bài kiểm thử):
  - Toàn bộ 24 bài kiểm thử tích hợp thực tế chạy trên máy chủ TCP mã hóa tự động khởi động và kết nối CSDL PostgreSQL với schema cô lập (`DatabaseConfig.createConnection`):
    1. Đăng ký thành công nhưng KHÔNG tự động đăng nhập (`testRegistrationDoesNotAutoLogin`).
    2. Đăng nhập tường minh chuyển trạng thái sang `AUTHENTICATED` (`testExplicitLoginSucceeds`).
    3. Cập nhật hồ sơ người dùng thành công, bảo toàn tính bất biến của username (`testUpdateProfileSucceeds`).
    4. Thao tác `GRAPH_VALIDATE` trên đồ thị 10 đỉnh và phát hiện lỗi đỉnh không tồn tại (`testGraphValidateOperation`).
    5. Thao tác `GRAPH_SOLVE` với Dijkstra và A* trên đồ thị 10 đỉnh (`testGraphSolveOperation`).
    6. Thao tác `GRAPH_SOLVE` với chi phí 64-bit cực lớn: $19,327,352,823\text{ L}$ được bảo toàn phi tổn thất không bị tràn số nguyên (`testGraphSolvePreserves64BitCostLosslessly`).
    7. Thao tác `GRAPH_TRACE` sinh khung hình mô phỏng đồ thị từng bước (`testGraphTraceOperation`).
    8. Thao tác `CPU_VALIDATE` kiểm tra 4 tiến trình hợp lệ và bắt lỗi burst time $\le 0$ (`testCpuValidateOperation`).
    9. Thao tác `CPU_SCHEDULE` thực thi cả 6 thuật toán CPU (`testCpuScheduleAllSixAlgorithms`).
    10. Thao tác `CPU_COMPARE` so sánh đồng thời 6 thuật toán với thứ hạng 1-6 (`testCpuCompareOperation`).
    11. Thao tác `CPU_TRACE` sinh chuỗi sự kiện và khung hình mô phỏng lập lịch (`testCpuTraceOperation`).
    12. Bảo mật: Sai mã PIN khóa công khai thất bại ngay lập tức trước khi thiết lập phiên (`testPinMismatchFailsFast`).
    13. Hành vi trung thực khi máy chủ tắt: thất bại với lỗi mạng rõ ràng, KHÔNG sinh kết quả tính toán cục bộ (`testServerOffLeavesNoLocalResult`).
    14. Cô lập phiên: Đăng xuất xóa phiên làm việc, kết nối lại bắt buộc phải đăng nhập mới (`testLogoutClearsSessionAndRequiresFreshLogin`).
    15. Cập nhật hồ sơ muộn được kiểm soát bằng chốt chặn (barrier latch) và bị hủy bỏ khi chuyển thế hệ phiên (`testLateProfileUpdateCancelledOnSessionAdvance`).
    16. Yêu cầu nghiệp vụ muộn được kiểm soát bằng chốt chặn và bị loại bỏ khi chuyển epoch kết nối (`testLateBusinessRequestDroppedOnEpochAdvance`).
    17. Đua trạng thái đăng nhập và đăng xuất đồng thời (`testLoginVsLogoutRace`).
    18. Hủy bỏ tác vụ giữa chừng (barrier-controlled) và tái xác thực kết nối sạch sẽ, tái sử dụng năng lực worker trên máy chủ (`testMidflightCancellationAndReauthentication`).
    19. Đăng nhập cũ thất bại đến trễ không xóa sạch `AppState` của phiên đăng nhập mới thành công (`testOldFailedLoginDoesNotClearNewLoginAppState`).
    20. Bão hòa hàng đợi vòng đời coordinator bảo toàn việc dọn dẹp kênh truyền và hoàn tất tác vụ không bị rò rỉ (`testLifecycleExecutorSaturationPreservesCleanup`).
    21. Luồng đăng nhập GUI thực tế qua `LoginController` đạt tới callback chuyển cảnh không gian làm việc an toàn (`testGuiLoginControllerEntersWorkspace`).
    22. Đăng nhập GUI cũ thành công đến trễ sau khi đã đăng xuất/đăng nhập lại bị hủy bỏ và không kích hoạt chuyển cảnh (`testGuiLoginControllerStaleSuccessDropped`).
    23. Đấu nối giải phóng bộ điều khiển `LoginController.dispose()` gỡ bỏ liên kết thuộc tính sạch sẽ (`testGuiLoginControllerDispose`).
    24. Mất kết nối TCP thực tế khi đang xác thực và tái kết nối / tái xác thực thành công (`testActualEstablishedSessionDisconnectionAndReauthentication`).

---

### 3. KẾT QUẢ KIỂM THỬ THỰC TẾ (SUREFIRE XML TEST RESULTS)

Lệnh kiểm thử toàn bộ reactor đã được thực thi và kết thúc với mã thoát `0` (BUILD SUCCESS):
```powershell
.\mvnw.cmd test
```

Dữ liệu tổng hợp thực tế trích xuất trực tiếp từ toàn bộ 60 tệp báo cáo `TEST-*.xml` của Maven Surefire trên toàn bộ 4 phân hệ:

| Phân hệ (Module) | Số tệp Test Suites | Tổng số Tests | Thất bại (Failures) | Lỗi (Errors) | Bỏ qua (Skipped) | Thời gian chạy |
| :--- | :---: | :---: | :---: | :---: | :---: | :---: |
| `protocol` | 13 | 111 | 0 | 0 | 0 | ~8.3 s |
| `algorithm-core` | 7 | 19 | 0 | 0 | 0 | ~1.1 s |
| `server` | 35 | 185 | 0 | 0 | 0 | ~85.0 s |
| `client` | 5 | 36 | 0 | 0 | 0 | ~14.5 s |
| **TOÀN BỘ DỰ ÁN (REACTOR)** | **60** | **351** | **0** | **0** | **0** | **~01:45 min** |

- **Bảo toàn 317 bài kiểm thử baseline accepted**: Toàn bộ 317 bài kiểm thử trước đó (315 bài phân hệ backend + 2 bài nạp FXML của Client) đều được bảo toàn nguyên vẹn 100%, không bị sửa đổi hay bỏ qua.
- **Tổng cộng 36 bài kiểm thử phân hệ Client (5 Suites)**:
  - `ClientLoginFxmlSmokeTest`: 2 bài kiểm thử nạp FXML giao diện đăng nhập không lỗi.
  - `ClientInputValidationResponsivenessTest`: 4 bài kiểm thử tính phản hồi luồng FX, hủy bỏ xác thực lỗi thời và bão hòa hàng đợi xác thực.
  - `OwnerRemoteInputMappingTest`: 4 bài kiểm thử ánh xạ đầu vào của Chủ sở hữu (bao gồm từ chối tràn số nguyên `BigInteger`).
  - `OwnerSessionInvalidationTest`: 2 bài kiểm thử cấu hình nghiêm ngặt và cô lập phiên khi mất kết nối.
  - `ClientRemoteAdapterIntegrationTest`: 24 bài kiểm thử tích hợp mạng mã hóa thực tế toàn trình (bao gồm các ca thử nghiệm chứng minh chốt chặn barrier, bão hòa vòng đời, GUI login controller, và tái kết nối thực tế).
- **Tổng số: 351/351 bài kiểm thử PASS 100% (0 thất bại, 0 lỗi, 0 bỏ qua)**.

---

### 4. BẰNG CHỨNG KIỂM TRA PHỤ THUỘC TĨNH (STATIC DEPENDENCY SEARCH EVIDENCE)

Kiểm tra tĩnh trên toàn bộ mã nguồn sản xuất của Client (`client/src/main`) qua lệnh PowerShell:
```powershell
Get-ChildItem -Recurse -Filter "*.java" client/src/main | Select-String -Pattern "com.algorithmstudio.core", "DemoAlgorithmClient", "MockAuth"
```
**Kết quả: 0 kết quả tìm thấy (Zero hits).**
- Phân hệ sản xuất `client` không chứa bất kỳ import hoặc tham chiếu nào đến:
  - `com.algorithmstudio.core`
  - `DemoAlgorithmClient`
  - `MockAuth`
  - Bất kỳ lớp tính toán thuật toán cục bộ nào.
- Trong tệp `client/pom.xml`, dependency `algorithm-core` được khai báo nghiêm ngặt với `<scope>test</scope>`.

---

### 5. CHI TIẾT 7 THAO TÁC THUẬT TOÁN VÀ BẢO TOÀN CHI PHÍ 64-BIT

1. **Kiểm tra đồ thị (`GRAPH_VALIDATE`)**: Đã xác thực thành công trên đồ thị $\ge 10$ đỉnh cho cả hai chế độ có hướng và vô hướng.
2. **Giải thuật đồ thị (`GRAPH_SOLVE`)**:
   - Dijkstra và A* đều được thực thi trên máy chủ và trả về kết quả đồng nhất qua mạng.
   - **Bảo toàn chi phí 64-bit ($19,327,352,823\text{ L}$)**:
     - Đã thiết lập đồ thị gồm chuỗi 10 cạnh có trọng số lớn ($9 \times 2,000,000,000 + 1,327,352,823 = 19,327,352,823$).
     - Mỗi trọng số cạnh nằm trong giới hạn số nguyên 32-bit hợp lệ, nhưng tổng chi phí tích lũy là $19,327,352,823\text{ L}$ (vượt xa trần $2^{31}-1 = 2,147,483,647$).
     - Phương thức `mapDtoToGraphResponseLossless` chuyển tiếp chính xác vào `GraphResponse.getSolveResult().totalCost()`, giữ nguyên giá trị $19,327,352,823\text{ L}$ mà không bị ép kiểu làm sai lệch hay ném `ArithmeticException`.
3. **Mô phỏng đồ thị (`GRAPH_TRACE`)**: Nhận dữ liệu khung hình từ máy chủ, cung cấp đầy đủ các bước duyệt đỉnh cho giao diện Canvas.
4. **Kiểm tra tiến trình CPU (`CPU_VALIDATE`)**: Xác thực 4 tiến trình hợp lệ; phát hiện và trả về chẩn đoán lỗi khi thời gian burst $\le 0$.
5. **Lập lịch tiến trình CPU (`CPU_SCHEDULE`)**: Xác thực thành công cả 6 thuật toán (FCFS, SJF, Priority, RR, SRTF, MLFQ) trên cùng một cấu hình tiến trình.
6. **So sánh thuật toán CPU (`CPU_COMPARE`)**: So sánh đồng thời cả 6 thuật toán, xếp hạng từ 1 đến 6 có tính đến đồng hạng.
7. **Mô phỏng lập lịch CPU (`CPU_TRACE`)**: Trả về danh sách sự kiện mô phỏng và các khung hình biểu đồ Gantt kèm các điểm checkpoint định kỳ.

---

### 6. HÀNH VI NGOẠI TUYẾN, HỦY TÁC VỤ VÀ CÔ LẬP PHIÊN LÀM VIỆC

1. **Hành vi khi máy chủ tắt (`Server OFF`)**:
   - Khi cấu hình máy chủ chỉ đến cổng đóng (`65534`), mọi yêu cầu kết nối hoặc gọi thuật toán đều phát sinh ngoại lệ mạng trung thực (`"Không thể kết nối đến máy chủ..."`).
   - Phiên làm việc lập tức chuyển về trạng thái `DISCONNECTED`.
   - Tuyệt đối không sinh kết quả thuật toán cục bộ hay dữ liệu giả.
2. **Cơ chế vé đăng nhập và thế hệ phiên (`Login Ticket & Session Generation`)**:
   - `loginWithTicket` cung cấp vé có thế hệ phiên tường minh (`LoginTicket.generation()`).
   - Mỗi lần đăng xuất hoặc tái kết nối, biến `sessionGeneration` tăng lên.
   - Các phản hồi RPC trễ từ phiên cũ khi đến nơi sẽ bị hủy bỏ và không được phép ghi đè lên giao diện hiện tại.
3. **Cô lập sau khi đăng xuất (`Logout Session Isolation`)**:
   - Khi gọi `logout()`, phiên làm việc trên máy chủ bị hủy bỏ và socket được đóng sạch sẽ ngoài luồng FX qua bộ luồng dọn dẹp daemon chuyên dụng.
   - Các yêu cầu thuật toán sau khi đã đăng xuất bị từ chối với lỗi `UNAUTHENTICATED`.
   - Kết nối lại bắt buộc phải thực hiện lệnh `AUTH_LOGIN` mới với thông tin xác thực hợp lệ; không có cơ chế tự động gửi lại mật khẩu lưu tạm.
4. **Lan truyền hủy bỏ và tái sử dụng năng lực worker (`Cancellation & Worker Reusability`)**:
   - Khi người dùng hủy tác vụ hoặc luồng bị gián đoạn, cờ ngắt `Thread.currentThread().interrupt()` được bảo toàn trọn vẹn, đồng thời hủy bỏ `CompletableFuture` mạng bên dưới (`future.cancel(true)`).
   - Đã chứng minh bằng kiểm thử điều khiển chốt chặn (barrier latch): tác vụ bị hủy giữa chừng giải phóng kênh truyền và cho phép phiên làm việc tái xác thực và thực thi yêu cầu tiếp theo mà không bị nghẽn năng lực phục vụ của worker.
5. **Kiểm tra cấu hình nghiêm ngặt (`Fail-Fast Configuration Validation`)**:
   - Cấu hình client (`config/client.properties`) được kiểm tra chặt chẽ khi khởi tạo: mã PIN phải đủ 64 ký tự hex hợp lệ, cổng mạng trong dải hợp lệ.
   - Báo lỗi cấu hình ngay lập tức nếu sai định dạng, tuyệt đối không âm thầm kết nối dự phòng (fallback) về localhost với mã PIN cứng.

---

### 7. KIỂM THỬ THỦ CÔNG GIAO DIỆN VÀ MINH BẠCH GIỚI HẠN MÔI TRƯỜNG

- **Minh bạch giới hạn môi trường thực thi**: Toàn bộ chu trình kiểm thử tự động diễn ra trong môi trường dòng lệnh/headless (không có màn hình đồ họa vật lý mở liên tục). Nhóm kỹ thuật công khai minh bạch không tạo lập ảnh chụp màn hình giả lập hay xác nhận trực quan ảo. Tính ổn định và khả năng phản hồi của giao diện đã được kiểm chứng thực tế thông qua các bài kiểm thử luồng JavaFX (`ClientInputValidationResponsivenessTest`), kiểm thử nạp FXML (`ClientLoginFxmlSmokeTest`) và bộ kiểm thử tích hợp mạng mã hóa TCP toàn trình (`ClientRemoteAdapterIntegrationTest`). Khả năng tái sử dụng worker pool của máy chủ được kiểm chứng thông qua việc hoàn tất tuần tự các yêu cầu mới dưới giới hạn kết nối nghiêm ngặt mà không đưa ra tuyên bố thái quá về việc giải phóng bộ đệm socket tức thì ở cấp độ hệ điều hành.
- **Các luồng trực quan khuyến nghị cho Chủ sở hữu kiểm thử thủ công**:
  1. Khởi động máy chủ: `mvn exec:java -pl server -Dexec.mainClass="com.algorithmstudio.server.ServerApp"`.
  2. Khởi động giao diện Client: `mvn javafx:run -pl client`.
  3. Kiểm tra các luồng:
     - Đèn trạng thái máy chủ (đỏ khi server tắt, xanh khi đăng nhập thành công).
     - Đăng ký người dùng mới $\rightarrow$ Kiểm tra không tự đăng nhập $\rightarrow$ Đăng nhập thủ công.
     - Chạy mô phỏng đồ thị và lập lịch CPU qua máy chủ.
     - Tắt máy chủ giữa chừng $\rightarrow$ Quan sát thông báo lỗi tiếng Việt trung thực.
  4. Chi tiết xem tại [GUI_REMOTE_GUIDE.md](file:///D:/AlgoVisual/docs/backend/GUI_REMOTE_GUIDE.md).

---

### 8. KẾT LUẬN VÀ BÀN GIAO (CONCLUSION & NEXT STEPS)

1. Gói công việc **BE-08** đã hoàn thành toàn diện sau 2 vòng formal review, đáp ứng đầy đủ tất cả các tiêu chí kỹ thuật và kiến trúc đã đề ra.
2. Không thực hiện các tác vụ của BE-09 (CRUD tập dữ liệu).
3. Không tự ý commit git, reset git, clean git, hay đánh dấu hoàn thành toàn bộ hệ thống (`DONE` trong TODO).
4. Dừng lại tại đây để **Chủ sở hữu (Owner) tiến hành thẩm định và nghiệm thu chính thức**.

