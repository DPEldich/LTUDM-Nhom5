# Implementation Report: CPU Multi-Workspace Feature (CPU-MULTIWINDOW-01)

**Task Reference**: CPU-MULTIWINDOW-01  
**Baseline Git Commit**: `d6229ca8dd7bd0a80ce1da0de1ed7f76471fcf02`  
**Conversation ID**: `df42f555-74c4-4dba-b057-20131c226f0d`  
**Model**: Gemini 3.8 Flash High  
**Status**: Verification Complete (Owner Review Round 2 Complete, 101 Focused Tests Passing Cleanly)

---

## 1. Overview & Objectives

Feature `CPU-MULTIWINDOW-01` introduces full multi-workspace capability to the CPU Scheduling module in AlgoVisual, mirroring the proven architecture of `GRAPH-MULTIWINDOW-01` without OS-level multi-windowing:
- Shell topbar tab bar integration beside the "Lập lịch CPU" view header, visible only during CPU view navigation.
- Initial single workspace (`CPU 1`), max 3 workspaces concurrently, trailing `+` button disabled at 3 with tooltip on button and wrapper.
- Monotonically increasing sequence title generation (`CPU 1`, `CPU 2`, `CPU 3`, `CPU 4` upon close and reopen) preventing name collisions.
- Accessible tab interactions: double-click / `F2` inline rename (Enter saves, Escape cancels, blur preserves edit without focus stealing, blank names rejected), close button hidden when only 1 workspace exists, closing active workspace selects adjacent tab, arrow keys / Space / Enter / Delete / Ctrl+W keyboard navigation.
- Independent workspace isolation: dedicated FXML view and `CpuController` per workspace, independent process payloads, selected algorithm, quantum, priority mode, all 4 MLFQ fields (`mlfqQ0`, `mlfqQ1`, `mlfqQ2`, `mlfqBoost`), table metrics, and Gantt charts.
- Shared modal overlays (`CpuComparisonModalController`, `CpuSimulationModalController`, `CpuInputModalController`) block workspace switching and creation across public manager APIs while tracking owner identity explicitly.

---

## 2. Files Modified & Created

### Production Code (Client Module)
- **Created**: [`CpuWorkspace.java`](file:///D:/AlgoVisual/client/src/main/java/com/algorithmstudio/controller/CpuWorkspace.java)
  - Represents individual CPU workspace instances with dedicated tab node, inline rename controls, accessibility key bindings, and active/managed visibility management.
- **Created**: [`CpuWorkspaceManager.java`](file:///D:/AlgoVisual/client/src/main/java/com/algorithmstudio/controller/CpuWorkspaceManager.java)
  - Manages CPU multi-workspace lifecycle: up to 3 workspaces, monotonic sequence naming, adjacent tab selection on active close, modal guard enforcement across public APIs (`createWorkspace`, `closeWorkspace`, `selectWorkspace`), view caching and scene-safe teardown (`disposeAll`).
- **Modified**: [`MainController.java`](file:///D:/AlgoVisual/client/src/main/java/com/algorithmstudio/controller/MainController.java)
  - Injected `cpuTabsBar`, `cpuTabsContainer`, `btnAddCpuWorkspaceWrapper`, `btnAddCpuWorkspace`.
  - Added `ensureCpuWorkspaceManager()`, tab bar visibility synchronization on navigation, dynamic routing of `getCpuController()` and `getController("cpu")` to the active workspace.
  - Added modal ownership tracking (`cpuComparisonModalOwner`, `cpuSimulationModalOwner`), owner-specific query methods (`isCpuComparisonModalActiveFor`, `isCpuSimulationModalActiveFor`), and default owner binding to active controller for one-arg modal entrypoints.
  - Restored `TrialLockHelper.showTrialLoginPrompt()` in `openCpuSimulationModal`.
- **Modified**: [`CpuController.java`](file:///D:/AlgoVisual/client/src/main/java/com/algorithmstudio/controller/CpuController.java)
  - Bound all modal closing side effects (`setupDefaultState`, `cancelPendingTasks` both immediate and queued `Platform.runLater`, and advanced input modal callback) to owner-specific `isCpuSimulationModalActiveFor(this)`.
  - Preserved global early guards in `openCpuSimulationModal` and `openCpuComparisonModal`.
  - Implemented idempotent `dispose()` (`if (disposed) return;`) shutting down all 3 thread pools (`executor`, `comparisonExecutor`, `simulationExecutor`), unhooking scene, window, AppState navigation, and ClientSessionCoordinator listeners.
  - Guarded `cancelPendingTasks()`, `cancelComparisonTask()`, and `cancelSimulationTask()` against executionVersion increments after disposal.
  - Made `DEFAULT_PAYLOAD` `public static final` and exposed test seams.
- **Modified**: [`CpuComparisonModalController.java`](file:///D:/AlgoVisual/client/src/main/java/com/algorithmstudio/controller/CpuComparisonModalController.java)
  - Added `owner` field with `setOwner`, `getOwner`, and `isOwnedBy(candidate)` methods.
- **Modified**: [`CpuSimulationModalController.java`](file:///D:/AlgoVisual/client/src/main/java/com/algorithmstudio/controller/CpuSimulationModalController.java)
  - Added `owner` field with `setOwner`, `getOwner`, and `isOwnedBy(candidate)` methods.
- **Modified**: [`main.fxml`](file:///D:/AlgoVisual/client/src/main/resources/com/algorithmstudio/view/main.fxml)
  - Declared `cpuTabsBar` beside `badgeTrial` containing `cpuTabsContainer` and `btnAddCpuWorkspaceWrapper`.
- **Modified**: [`layout.css`](file:///D:/AlgoVisual/client/src/main/resources/com/algorithmstudio/css/layout.css)
  - Aliased `.graph-tab...` and `.cpu-tab...` rules for consistent workspace tab styling.

### Test Code & Evidence
- **Created**: [`CpuMultiwindowTest.java`](file:///D:/AlgoVisual/client/src/test/java/com/algorithmstudio/controller/CpuMultiwindowTest.java)
  - 17 comprehensive unit & integration tests covering tab limits, monotonic naming, rename lifecycle, adjacent selection on close, stale callbacks on closed workspaces, independent state & deep Gantt inspection, dataset loading routing, modal switch blocking, comparison modal owner isolation & stale result drops, navigation persistence, narrow topbar layout bounds (960px & 1024px) with Trial badge, simulation modal owner isolation & no cross-workspace cancellation, real stale simulation results after modal reuse, queued stale scheduling success vs newer in-flight request (OwnerGraphFxEpoch pattern), lifecycle idempotency & listener unhooking, and one-arg modal owner binding.
- **Created**: [`CpuMultiwindowVisualCaptureTest.java`](file:///D:/AlgoVisual/client/src/test/java/com/algorithmstudio/controller/CpuMultiwindowVisualCaptureTest.java)
  - Deterministic visual capture test generating 6 high-fidelity screenshot assets with completed Gantt blocks and table metrics without production network loading.
- **Created**: Visual evidence artifacts in [`docs/ui/cpu-multiwindow/screenshots/`](file:///D:/AlgoVisual/docs/ui/cpu-multiwindow/screenshots/)

---

## 3. Owner Review Rounds Summary

### Round 1 Fixes
1. **Simulation Modal Owner Isolation**:
   - Replaced global `mainController.isCpuSimulationModalActive()` checks in `setupDefaultState`, `cancelPendingTasks` (including queued `Platform.runLater`), and `openAdvancedInput` with `isCpuSimulationModalActiveFor(this)`.
   - Verified that inactive controller cancellations, default state resets, or disposal operations never cancel or close an active simulation modal owned by another workspace.
2. **Real Stale Simulation Results & Modal Overloads**:
   - Verified that when workspace 1's simulation worker finishes after modal close, its delayed trace and snapshot do not overwrite workspace 2's active simulation modal.
   - Updated one-arg `openCpuComparisonModal(triggerNode)` and `openCpuSimulationModal(triggerNode)` to assign the currently active CPU controller as owner instead of `null` wildcard.
   - Restored original `TrialLockHelper.showTrialLoginPrompt()` in `openCpuSimulationModal`.
3. **Deep State Independence & Epoch Stale Scheduling Callback**:
   - Strengthened assertions in `testIndependentWorkspacesState` to verify `GanttTrack` rendered children blocks (`track.getChildren().size() == 2`), timeline ticks, TableView process metric items, payload, algorithm, quantum, priority mode, and all 4 MLFQ parameters.
   - Verified dataset loading affects only the active workspace, leaving background workspaces untouched.
   - Implemented `testQueuedStaleSchedulingSuccessWhileNewerRequestActiveLeavesNewerBusyAndFutureIntact` verifying stale completed requests queued on FX never clear a newer request's `busy` flag or `activeTask`.
4. **Lifecycle & Disposed Idempotency**:
   - Added idempotency guard (`if (disposed) return;`) to `CpuController.dispose()`.
   - Verified all 3 executors (`executor`, `comparisonExecutor`, `simulationExecutor`) shut down on disposal.
   - Verified manager disposed guard prevents re-creation after `disposeAll()`.
   - Verified `executionVersion` remains unchanged when subsequent navigation or session state events fire after disposal.
5. **Deterministic Visual Evidence**:
   - In `CpuMultiwindowVisualCaptureTest`, replaced synchronous `triggerRun` with deterministic completed results via `applyResponse` fixture.
   - Verified `!isBusy`, non-null response, 6 process rows in table, and 6 Gantt blocks before snapshot generation.
   - Inspected measured collapsed sidebar state at narrow viewports (< 1080px).

### Round 2 Resolution
1. **Valid Simulation Trace Fixtures**:
   - Replaced synthetic empty traces in `CpuMultiwindowTest` with valid trace fixtures generated via `CpuSchedulingEngine.scheduleWithTrace(...)` using test-scoped `algorithm-core`.
   - Eliminated the uncaught JavaFX Application Thread `IllegalArgumentException: Trace phải chứa ít nhất 1 frame`.
   - Asserted real modal readiness state after trace delivery: `assertNotNull(simModal.getSession())`, `assertNotNull(simModal.getReadyScrollPane())`, `assertTrue(simModal.getReadyScrollPane().isVisible())`, `assertEquals(0, simModal.getSession().getCurrentFrameIndex())`, and non-empty trace frames.
2. **Uncaught JavaFX Exception Guarding**:
   - Installed `Thread.setDefaultUncaughtExceptionHandler((t, e) -> uncaughtExceptions.add(e))` in `CpuMultiwindowTest` and `CpuMultiwindowVisualCaptureTest`.
   - Added `@AfterEach` assertion ensuring `uncaughtExceptions.isEmpty()` across every test run, and cleanly restored original handler in `@AfterAll`.
3. **Live Off-FX Inactive Cancellation Testing**:
   - Moved off-FX `cc1.cancelPendingTasks()` invocation while `cc1` is still live, before calling `cc1.dispose()`. This avoids early-return on `if (disposed) return;` and exercises the owner-isolation check across threads.
4. **Deterministic Stale Modal Futures & Latches**:
   - Configured background worker release latches in both comparison and simulation stale tests to ignore interruption until explicitly released.
   - Recorded `workerDone` latches inside `finally` blocks.
   - Captured the original worker `Future<?>` before closing modal 1, awaited `workerDone` after modal 2 is verified ready, drained the JavaFX thread queue, and asserted that modal 2 ready result/session remains untouched.
   - Explicitly asserted modal ownership at the moment of worker release.

---

## 4. Verification & Test Execution Results

Command executed:
```powershell
.\mvn.cmd -pl client -am "-Dtest=CpuMultiwindowTest,CpuMultiwindowVisualCaptureTest,GraphMultiwindowTest,GraphMultiwindowVisualCaptureTest,GraphControllerLifecycleTest,OwnerGraphFxEpochTest,OverviewAlgorithmSelectionTest,OwnerTrialAcceptanceTest,CpuConsoleInteractionTest,CpuGanttScrollHelperTest,CpuReplayGanttScrollIntegrationTest" "-Dsurefire.failIfNoSpecifiedTests=false" test
```

### Test Results Breakdown (Queried Directly from Surefire XML Reports)
| Test Class | Tests Run | Failures | Errors | Status |
| :--- | :---: | :---: | :---: | :---: |
| `com.algorithmstudio.component.CpuGanttScrollHelperTest` | 12 | 0 | 0 | **PASS** |
| `com.algorithmstudio.component.CpuReplayGanttScrollIntegrationTest` | 18 | 0 | 0 | **PASS** |
| `com.algorithmstudio.controller.CpuConsoleInteractionTest` | 19 | 0 | 0 | **PASS** |
| `com.algorithmstudio.controller.CpuMultiwindowTest` | 17 | 0 | 0 | **PASS** |
| `com.algorithmstudio.controller.CpuMultiwindowVisualCaptureTest` | 1 | 0 | 0 | **PASS** |
| `com.algorithmstudio.controller.GraphControllerLifecycleTest` | 8 | 0 | 0 | **PASS** |
| `com.algorithmstudio.controller.GraphMultiwindowTest` | 11 | 0 | 0 | **PASS** |
| `com.algorithmstudio.controller.GraphMultiwindowVisualCaptureTest` | 1 | 0 | 0 | **PASS** |
| `com.algorithmstudio.controller.OverviewAlgorithmSelectionTest` | 4 | 0 | 0 | **PASS** |
| `com.algorithmstudio.controller.OwnerGraphFxEpochTest` | 2 | 0 | 0 | **PASS** |
| `com.algorithmstudio.controller.OwnerTrialAcceptanceTest` | 8 | 0 | 0 | **PASS** |
| **Total** | **101** | **0** | **0** | **ALL PASS** |

Build outcome: `BUILD SUCCESS` (Total time: 47.484 s).  
Zero uncaught JavaFX exceptions logged.

---

## 5. Visual Evidence Screenshots

Visual artifacts are stored under [`docs/ui/cpu-multiwindow/screenshots/`](file:///D:/AlgoVisual/docs/ui/cpu-multiwindow/screenshots/):

1. [`01_desktop_light_1366x768_all_3_tabs.png`](file:///D:/AlgoVisual/docs/ui/cpu-multiwindow/screenshots/01_desktop_light_1366x768_all_3_tabs.png):
   - Desktop Light theme (1366×768), 3 open tabs (`CPU 1`, `CPU 2`, `CPU 3`), `CPU 1` active with 6 Gantt blocks, completed table metrics, and disabled `+` button.
2. [`02_desktop_dark_1366x768_all_3_tabs.png`](file:///D:/AlgoVisual/docs/ui/cpu-multiwindow/screenshots/02_desktop_dark_1366x768_all_3_tabs.png):
   - Desktop Dark theme (1366×768), 3 open tabs, `CPU 2` active with dark theme styling, completed metrics, and disabled `+` button.
3. [`03_small_viewport_light_1024x640_3_long_titles_trial_collapsed.png`](file:///D:/AlgoVisual/docs/ui/cpu-multiwindow/screenshots/03_small_viewport_light_1024x640_3_long_titles_trial_collapsed.png):
   - Small viewport Light theme (1024×640), 3 long workspace titles showing text ellipsis, Trial badge visible in topbar, measured collapsed sidebar (< 1080px), non-overlapping theme toggle and add button.
4. [`04_small_viewport_dark_960x640_3_long_titles_trial_collapsed.png`](file:///D:/AlgoVisual/docs/ui/cpu-multiwindow/screenshots/04_small_viewport_dark_960x640_3_long_titles_trial_collapsed.png):
   - Narrow viewport Dark theme (960×640), 3 long titles, Trial badge visible, measured collapsed sidebar, verified topbar bounding without overflow.
5. [`05_desktop_light_single_tab_close_hidden.png`](file:///D:/AlgoVisual/docs/ui/cpu-multiwindow/screenshots/05_desktop_light_single_tab_close_hidden.png):
   - Desktop Light theme (1366×768), single initial workspace (`CPU 1`), close `x` button hidden, `+` button enabled.
6. [`06_desktop_dark_trial_mode_with_badge_and_tabs.png`](file:///D:/AlgoVisual/docs/ui/cpu-multiwindow/screenshots/06_desktop_dark_trial_mode_with_badge_and_tabs.png):
   - Desktop Dark theme (1366×768) in Trial mode with Trial badge, 3 tabs open, trial lock indicators synced on modal action buttons, completed metrics displayed.

---

## 6. Known Scope Limitations & Non-Regressions

- **No Disk Persistence**: As specified in the task contract, workspace state is preserved in memory for the duration of the application session; workspaces are not written to local disk.
- **Single Workspace Minimum / 3 Max Limit**: Tab bar strictly enforces $1 \le N \le 3$ open CPU workspaces simultaneously.
- **Visual Capture Fixtures**: Visual verification test renders completed scheduling results via direct deterministic `applyResponse` fixtures to provide stable visual state without live FileChooser automation.
- **Scope of Test Execution**: Verification was conducted against the authorized 11 focused test suites (101 total tests), ensuring comprehensive coverage of multi-workspace lifecycle, modal owner isolation, UI rendering, and regressions.
- **Architecture Integrity**: No modifications were made to root legacy files, `protocol/`, `algorithm-core/`, `server/`, `GanttChartPane`, algorithm execution semantics, or global `TODO.md`/`CHANGELOG.md`.

## 7. Owner review — PASS (2026-10-24)

Codex đã rà diff sản phẩm, hai lớp workspace mới, owner của modal, hủy ba nhóm tác vụ, callback theo phiên bản, routing dữ liệu/Tổng quan và tài nguyên khi đóng. Hai vòng review Antigravity đã sửa đường đóng mô phỏng chéo CPU và các test pass giả do trace không có frame. Conversation `df42f555-74c4-4dba-b057-20131c226f0d`, model `gemini-3.8-flash-high`; baseline sạch `d6229ca8dd7bd0a80ce1da0de1ed7f76471fcf02`.

Owner chạy độc lập lại đúng nhóm 11 suite ở trên, kết thúc lúc **08:43:37, 2026-10-24 (Asia/Saigon)**: **101 tests, 0 failures, 0 errors, 0 skipped; BUILD SUCCESS**. Log local: `target/cpu-multiwindow-owner-final.log`. Kiểm tra log không có `Exception in thread` hoặc `Detected unhandled`; hai suite CPU mới thu thập exception chưa xử lý và làm test thất bại nếu có.

Owner đã xem đủ sáu ảnh trong `screenshots/`: desktop sáng/tối, CPU đơn, Trial và ba tên dài ở 1024×640/960×640. Thanh cửa sổ không chồng nút đóng/thêm/theme; vùng Gantt và bảng tiếp tục dùng cơ chế cuộn sẵn có. Ảnh là fixture hiển thị trực tiếp kết quả định trước, không phải bằng chứng tính đúng thuật toán Round Robin hoặc thao tác máy chủ live. Các test mô phỏng dùng engine qua dependency chỉ dành cho test để sinh trace có frame/checkpoint hợp lệ và xác nhận replay session/Ready view thực sự sẵn sàng.

Giới hạn kiểm chứng: chạy nhóm focused, không tuyên bố toàn bộ client suite xanh. Test dataset kiểm tra hợp đồng `getCpuController()` và áp dụng DTO vào CPU đang chọn; không tự động hóa RPC thư viện qua UI hay FileChooser xuất CSV. Các lifecycle runner cũ dạng Application không được chạy riêng trong lượt này; vòng đời đa cửa sổ, ngắt tác vụ, kết quả cũ, owner modal và replay được kiểm tra bằng các JUnit suite đã liệt kê. Trạng thái chỉ giữ trong phiên ứng dụng; rời mục CPU vẫn hủy tác vụ theo chính sách hiện hành.

Không sửa root src cũ, backend/protocol/core, GanttChartPane, POM hoặc cấu hình bí mật. Các ảnh Graph bị chụp lại trong lúc test đã về baseline; chỉ giữ tài liệu/ảnh CPU mới. `git diff --check` không có lỗi whitespace. Đóng **CPU-MULTIWINDOW-01**; không có dependency kế tiếp cần mở khóa. Không tạo commit trong tác vụ này.
