> **Tài liệu lịch sử trước backend remote.** Các nhận định về mock/local engine, lệnh chạy root và số test cũ không mô tả phiên bản hiện hành. Đọc [bàn giao backend hiện hành](../backend/BACKEND_HANDOFF.md) và [runbook local](../backend/LOCAL_RUNBOOK.md) trước; các contract GUI trong tài liệu này chỉ áp dụng khi không mâu thuẫn với contract hiện hành.

# 03: FXML ↔ Controller Contract Matrix

This matrix maps physical `.fxml` views to their exact Java controller and highlights the critical `fx:id` bindings that must not be broken during UI work. 

| View / FXML | Controller | Route / Entry | Important `fx:id` | Important Actions | Important Models/Services |
|-------------|------------|---------------|-------------------|-------------------|---------------------------|
| **main.fxml** | `MainController` | App Shell (Root) | `sidebar`, `btnSidebarToggle`, `contentArea`, `modalOverlay`, `modalCardContainer`, `sidebarAccountRow` | `toggleSidebar()`, `showView()`, `openAuthModal()`, `showAccountMenu()` | `AppState`, `ThemeManager` |
| **login.fxml** | `LoginController` | Start (if not logged in) | `panelLogin`, `panelRegister`, `loginUsername`, `loginPassword`, `btnSubmitLogin`, `btnSubmitRegister` | `doLogin()`, `doRegister()`, `switchPanel()` | `AppState` |
| **auth_modal.fxml** | `AuthModalController` | Modal (when logged in but needs re-auth or guest login) | `panelLogin`, `panelRegister`, `loginUsername`, `btnSubmitLogin`, `btnCancel` | `doLogin()`, `doRegister()`, `closeModal()` | `AppState` |
| **overview.fxml** | `OverviewController` | `overview` | `btnOpenGraph`, `btnOpenCpu`, `metricTop1` | Navigates to graph/cpu | none |
| **graph.fxml** | `GraphController` | `graph` | `graphCanvasContainer`, `graphDataSummary`, `btnAdvancedGraph`, `btnGraphRun`, `graphAlgorithm`, `resultPath`, `resultCost` | `openAdvancedInput()`, run/reset/export handlers | `GraphCanvas`, `GraphInputParser`, `GraphInputValidator`, `AlgorithmClient` |
| **cpu.fxml** | `CpuController` | `cpu` | `ganttContainer`, `cpuDataSummary`, `btnAdvancedCpu`, `btnCpuRun`, `algToggleGroup`, `gridCpuAlgorithms`, `btnAlgSrtf`, `btnAlgMlfq`, `txtMlfqQ0/Q1/Q2`, `txtMlfqBoost`, `tableCpu` | `openAdvancedInput()`, run/reset/export handlers; selection does not run | `GanttChartPane`, `CpuInputParser`, `CpuInputValidator`, `AlgorithmClient`, `CpuSchedulingEngine` |
| **shared_input_modal_shell.fxml** | `SharedInputModalController` + domain workspace controller | `MainController.openSharedInputModal()` | `modalRoot`, `configSlot`, `cmbFormatSelector`, `txtRawEditor`, `txtNormalizedPreview`, `lstValidationDiagnostics`, `btnApply`, `btnApplyRun` | Draft normalize/validate/apply/cancel; keyboard traversal | `GraphInputModalController`, `CpuInputModalController`, `service/input` |
| **datasets.fxml** | `DatasetsController` | `datasets` | `listDatasets`, `searchField`, `btnFilterGraph`, `btnFilterCpu` | `loadDatasets()`, `useDataset()` | Data loading |
| **account.fxml** | `AccountController` | `account` | `lblUsername`, `lblFullName`, `btnUpdateProfile`, `btnLogout` | `showUpdateModal()`, `doLogout()` | `AppState`, `User` |
| **update_modal.fxml** | `UpdateModalController` | Modal | `txtUsername`, `txtPassword`, `txtFullName`, `btnSave`, `btnCancel` | `saveProfile()`, `loadCurrentUser()` | `User` |
| **api_modal.fxml** | `ApiModalController` | Modal | `txtApiUrl`, `btnSave`, `btnCancel` | `saveConfig()` | API Config |

**CRITICAL RULE**: Do not remove `fx:id` bindings or delete layout containers (`StackPane`, `VBox`) that wrap these nodes. Doing so will break the `Controller.java` `@FXML` injection and crash the application at runtime with a `LoadException`.

## CPU comparison additions — ADV-02

- `cpu.fxml` → `CpuController`: `btnCpuCompare` invokes `openCpuComparisonModal()`; full-width placement between `btnCpuRun` and `btnCpuReset`.
- `cpu_comparison_modal.fxml` → `CpuComparisonModalController`: `modalRoot`, `contentStack`, `loadingView`, `errorView`, `readyScrollPane`, `readyContent`, `cardsContainer`, `cardAvgWait`, `cardAvgTurnaround`, `rowsWaitContainer`, `rowsTurnaroundContainer`, `tableComparison`, `colAlg/colWait/colTurnaround/colResponse/colRank`, `btnCloseHeader`, `btnErrorClose`, `btnModalClose`. The renderer owns presentation and keyboard traversal; `CpuController` owns snapshot capture, worker and cancellation.
- `MainController.openCpuComparisonModal(trigger)` mounts the cached renderer inside the existing overlay, synchronizes dimensions, suspends underlying default buttons and restores trigger focus on close. The renderer cancellation callback reaches `CpuController.cancelComparisonTask()`.

## CPU step-by-step simulation — ANIM-CPU

- `cpu.fxml` → `CpuController`: `btnCpuSimulate` invokes `openCpuSimulationModal()` from the Gantt header. `ganttHeaderBox`, `ganttHeaderTitleBox`, `ganttHeaderSpacer` and `ganttHeaderActions` participate in header wrapping; preserve their controller bindings. The six algorithm selector buttons retain their existing equal grid.
- `cpu_simulation_modal.fxml` → `CpuSimulationModalController`: critical bindings are `modalRoot`, `modalHeader`, `contentStack`, `loadingView`, `errorView`, `readyScrollPane`, `readyContent`, `cardsContainer`, `ganttReplayContainer`, `cardQueues`, `boxQueueContent`, `cardProcessTable`, `tableProcesses`, `cardExplanations`, `listExplanations`, `cardFinalStats`, `badgePlaybackState` and `modalFooter`. Table columns are `colName`, `colArrival`, `colBurst`, `colRemaining`, `colStatus`, `colConfig`, `colCT`, `colWT`, `colTAT`, `colRT`.
- Controls: `btnPrev`, `btnPlayPause`, `btnNext`, `btnReset`, `cmbSpeed`, `btnCloseHeader`, `btnErrorClose`, `btnModalClose`. The controller wires their actions during initialization. Ready/Playing/Paused/Finished captions are Vietnamese; English names are used only for state/CSS identifiers.
- `CpuController` captures committed JSON and raw selected-algorithm configuration on the FX thread. Its dedicated `cpu-simulation-worker` validates and computes trace; `Future.cancel(true)`, generation checks and `modal.isCancelled()` discard stale completions. `SimulationTraceProvider` is an injectable verification seam; production uses `CpuSchedulingEngine.scheduleWithTrace(snapshot)`.
- `MainController.openCpuSimulationModal(trigger)` mounts one cached renderer inside the existing overlay, sets dimensions, suspends background default Run and restores entry focus. Opening another modal, navigation or window hiding closes simulation. Reset/Apply/configuration cancellation also invalidates pending work. No production Stage is created.
- `CpuSimulationModalController` owns its `CpuReplaySession`, 50ms Timeline, virtualized queues/table and independent `CpuReplayGanttPane`. `cancelAndClose()` stops playback, closes the session and clears trace/snapshot/table/queue/Gantt references. Cached UI listeners belong to the cached renderer and are not reinstalled on every open. A closed popup never applies its result to the main CPU view.
- See [CPU contract](07_CPU_CONTRACT.md), [validation matrix](11_TEST_AND_VALIDATION_MATRIX.md) and [owner review](../ui/input/ANIM_CPU_REVIEW.md) for invariants and reproducible verification.

## Graph simulation — SIM-GRAPH

- `graph.fxml` / `GraphController`: preserve `btnGraphSimulate`, which opens the existing shell overlay using the committed snapshot. Run/Reset/Apply invalidate obsolete main calculations.
- `graph_simulation_modal.fxml` / `GraphSimulationModalController`: preserve header/footer, loading/error/ready views, `readyScrollPane`, graph/frontier/state-table containers and `btnPrev`, `btnPlayPause`, `btnNext`, `btnReset`, `cmbSpeed`, `btnCloseHeader`, `btnModalClose` bindings. See the FXML for the complete binding list.
- `MainController` mounts the cached Graph popup, restores trigger focus and suspends background default buttons. Modal replacement/navigation/hide close replay. `disposePermanently()` removes owned listeners and shuts down workers; a permanently shut-down popup cannot restart.
- The worker validates/parses snapshot input and builds the trace away from the FX thread. `TraceProvider` is an injectable verification seam; production delegates to the real engine. Late callbacks are guarded by cancellation/generation. `GraphReplaySession` only changes the frame cursor; replay never commits a result to GraphController.
- [Graph contract](06_GRAPH_CONTRACT.md) and [owner review](../ui/input/SIM_GRAPH_REVIEW.md) document behavior and evidence.
