# 03: FXML ↔ Controller Contract Matrix

This matrix maps physical `.fxml` views to their exact Java controller and highlights the critical `fx:id` bindings that must not be broken during UI work. 

| View / FXML | Controller | Route / Entry | Important `fx:id` | Important Actions | Important Models/Services |
|-------------|------------|---------------|-------------------|-------------------|---------------------------|
| **main.fxml** | `MainController` | App Shell (Root) | `sidebar`, `btnSidebarToggle`, `contentArea`, `modalOverlay`, `modalCardContainer`, `sidebarAccountRow` | `toggleSidebar()`, `showView()`, `openAuthModal()`, `showAccountMenu()` | `AppState`, `ThemeManager` |
| **login.fxml** | `LoginController` | Start (if not logged in) | `panelLogin`, `panelRegister`, `loginUsername`, `loginPassword`, `btnSubmitLogin`, `btnSubmitRegister` | `doLogin()`, `doRegister()`, `switchPanel()` | `AppState` |
| **auth_modal.fxml** | `AuthModalController` | Modal (when logged in but needs re-auth or guest login) | `panelLogin`, `panelRegister`, `loginUsername`, `btnSubmitLogin`, `btnCancel` | `doLogin()`, `doRegister()`, `closeModal()` | `AppState` |
| **overview.fxml** | `OverviewController` | `overview` | `btnOpenGraph`, `btnOpenCpu`, `metricTop1` | Navigates to graph/cpu | none |
| **graph.fxml** | `GraphController` | `graph` | `graphCanvasContainer`, `graphDataSummary`, `btnAdvancedGraph`, `btnGraphRun`, `graphAlgorithm`, `resultPath`, `resultCost` | `openAdvancedInput()`, run/reset/export handlers | `GraphCanvas`, `GraphInputParser`, `GraphInputValidator`, `AlgorithmClient` |
| **cpu.fxml** | `CpuController` | `cpu` | `ganttContainer`, `cpuDataSummary`, `btnAdvancedCpu`, `btnCpuRun`, `algToggleGroup`, `tableCpu` | `openAdvancedInput()`, run/reset/export handlers | `GanttChartPane`, `CpuInputParser`, `CpuInputValidator`, `AlgorithmClient` |
| **shared_input_modal_shell.fxml** | `SharedInputModalController` + domain workspace controller | `MainController.openSharedInputModal()` | `modalRoot`, `configSlot`, `cmbFormatSelector`, `txtRawEditor`, `txtNormalizedPreview`, `lstValidationDiagnostics`, `btnApply`, `btnApplyRun` | Draft normalize/validate/apply/cancel; keyboard traversal | `GraphInputModalController`, `CpuInputModalController`, `service/input` |
| **datasets.fxml** | `DatasetsController` | `datasets` | `listDatasets`, `searchField`, `btnFilterGraph`, `btnFilterCpu` | `loadDatasets()`, `useDataset()` | Data loading |
| **account.fxml** | `AccountController` | `account` | `lblUsername`, `lblFullName`, `btnUpdateProfile`, `btnLogout` | `showUpdateModal()`, `doLogout()` | `AppState`, `User` |
| **update_modal.fxml** | `UpdateModalController` | Modal | `txtUsername`, `txtPassword`, `txtFullName`, `btnSave`, `btnCancel` | `saveProfile()`, `loadCurrentUser()` | `User` |
| **api_modal.fxml** | `ApiModalController` | Modal | `txtApiUrl`, `btnSave`, `btnCancel` | `saveConfig()` | API Config |

**CRITICAL RULE**: Do not remove `fx:id` bindings or delete layout containers (`StackPane`, `VBox`) that wrap these nodes. Doing so will break the `Controller.java` `@FXML` injection and crash the application at runtime with a `LoadException`.
