# UI ARCHITECTURE AUDIT & REDESIGN BASELINE
**Dự án:** AlgoVisual / Algorithm Studio (Lập trình Ứng dụng Mạng)  
**Tác giả:** Senior JavaFX UI Architect  
**Phiên bản Baseline:** Commit `ad32ca6 only UI`  
**Ngày thực hiện:** 2026-10-02  
**Mục tiêu:** Thiết lập baseline kỹ thuật chính xác, lập controller contract map, audit CSS/Theme/Layout, và khóa các nguyên tắc kiến trúc trước khi triển khai sóng Redesign UI theo đặc tả *Đặc tả kỹ thuật UI/UX JavaFX — Bản phản biện & hoàn thiện (v2)*.

---

## 1. TỔNG QUAN HỆ THỐNG UI & CÔNG NGHỆ HIỆN TẠI

### 1.1. Tech Stack UI
- **Java:** OpenJDK 17 (`source: 17`, `target: 17`)
- **JavaFX:** OpenJFX 17.0.12 (`javafx-controls`, `javafx-fxml`, `javafx-graphics`, `javafx-swing`)
- **JSON Serialization:** Google Gson 2.10.1
- **Icon System:** Vector SVG Path thuần (Lucide icons trích xuất tọa độ 24×24) nạp qua `com.algorithmstudio.util.IconHelper`, không dùng Ikonli hay web fonts.
- **UI Frameworks:** Không dùng ControlsFX, MaterialFX hay bất kỳ bên thứ ba nào.
- **Kiến trúc UI:** JavaFX MVC thuần với FXML (11 file) + Controller (11 file) + Singleton State Manager (`AppState`) + Dynamic View Swapping trong Shell chính (`MainController`).

### 1.2. Danh mục màn hình (11 FXML + 11 Controller)
| STT | Màn hình | FXML (`src/main/resources/com/algorithmstudio/view/`) | Controller (`com.algorithmstudio.controller.`) | Loại màn hình |
|---|---|---|---|---|
| 1 | Main Shell | `main.fxml` | `MainController.java` | Khung ứng dụng chính (Sidebar + Topbar + Content Host) |
| 2 | Login Standalone | `login.fxml` | `LoginController.java` | Cửa sổ đăng nhập/đăng ký độc lập (Scene riêng) |
| 3 | Auth Modal | `auth_modal.fxml` | `AuthModalController.java` | Modal popup đăng nhập/đăng ký lồng trong Main Shell |
| 4 | Landing | `landing.fxml` | `LandingController.java` | Tab "Bắt đầu" (Artwork Showcase) |
| 5 | Overview | `overview.fxml` | `OverviewController.java` | Dashboard tổng quan hệ thống & lối tắt |
| 6 | Graph Workspace | `graph.fxml` | `GraphController.java` | Workspace trực quan hóa thuật toán đồ thị & đường đi |
| 7 | CPU Workspace | `cpu.fxml` | `CpuController.java` | Workspace lập lịch CPU, bảng số liệu & Gantt chart |
| 8 | Datasets | `datasets.fxml` | `DatasetsController.java` | Kho dữ liệu mẫu dùng chung |
| 9 | Account Center | `account.fxml` | `AccountController.java` | Quản lý hồ sơ và các thao tác tài khoản |
| 10 | Update Profile Modal | `update_modal.fxml` | `UpdateModalController.java` | Modal cập nhật thông tin cá nhân |
| 11 | API Contract Modal | `api_modal.fxml` | `ApiModalController.java` | Modal hiển thị tài liệu hợp đồng payload Socket/HTTP |

---

## 2. INVENTORY TOÀN BỘ 11 MÀN HÌNH FXML & CONTROLLER

### 2.1. Main Shell (`main.fxml` / `MainController.java`)
- **Root Layout:** `BorderPane` (prefWidth: 1360, prefHeight: 880)
- **Container chính:**
  - `left`: `VBox` (`fx:id="sidebar"`, styleClass: `sidebar`, spacing: 6, prefWidth: 256, minWidth: 256, maxWidth: 256).
    - Brand box: `HBox` (`styleClass="brand-box"`) chứa `StackPane` (`fx:id="brandMark"`), `VBox` (`fx:id="brandCopy"`), `Button` (`fx:id="btnSidebarToggle"`).
    - Nav Section: `Label` (`fx:id="navSectionLabel"`).
    - Nav List: `VBox` chứa 6 Button navigation: `btnNavLanding`, `btnNavOverview`, `btnNavGraph`, `btnNavCpu`, `btnNavDatasets`, `btnNavAccount`.
    - Spacer: `Region` (`VBox.vgrow="ALWAYS"`).
    - Footer: `VBox` (`styleClass="sidebar-footer"`) chứa Server Status (`serverStatusBox`, `serverStatusDot`, `serverStatusText`) và `Button` (`fx:id="accountTrigger"`).
  - `center`: `BorderPane`
    - `top`: `HBox` (`styleClass="topbar"`, minHeight: 56, prefHeight: 56) chứa Breadcrumb (`breadcrumbCurrent`), Page Title (`pageTitle`), Top Actions (`btnThemeToggle`, `btnApiContract`).
    - `center`: `StackPane` chứa `ScrollPane` (`fx:id="contentScrollPane"`, `fitToWidth="true"`, `fitToHeight="true"`) bọc `StackPane` (`fx:id="contentArea"`) và lớp phủ `StackPane` (`fx:id="modalOverlay"`, `styleClass="modal-overlay"`, `visible="false"`, `managed="false"`) bọc `StackPane` (`fx:id="modalCardContainer"`).
- **fx:id bindings (24 ids):**
  - Sidebar: `sidebar`, `brandMark`, `brandCopy`, `btnSidebarToggle`, `navSectionLabel`, `btnNavLanding`, `btnNavOverview`, `btnNavGraph`, `btnNavCpu`, `btnNavDatasets`, `btnNavAccount`, `serverStatusBox`, `serverStatusDot`, `serverStatusText`, `accountTrigger`, `accountAvatarText`, `accountCopy`, `accountName`, `accountRole`, `accountChevron`.
  - Topbar: `breadcrumbCurrent`, `pageTitle`, `btnThemeToggle`, `btnApiContract`.
  - Center/Overlay: `contentScrollPane`, `contentArea`, `modalOverlay`, `modalCardContainer`.
- **Event Handlers:**
  - Đăng ký qua mã Java trong `MainController.initialize()`:
    - 6 nav buttons -> `AppState.getInstance().navigateTo(viewId)`
    - `btnSidebarToggle` -> `toggleSidebar()`
    - `btnThemeToggle` -> `ThemeManager.toggleTheme()`
    - `btnApiContract` -> `openApiModal()`
    - `accountTrigger` -> `showAccountMenu()` (hiển thị JavaFX `ContextMenu`)
    - `modalOverlay.setOnMouseClicked(...)` -> click ngoài backdrop để đóng modal (khi đã login)
    - `modalOverlay.setOnKeyPressed(...)` -> phím ESC để đóng modal
- **Inline Styles phát hiện:**
  - `serverStatusBox`: `-fx-padding: 0 4px;`
  - `breadcrumbCurrent`: `-fx-text-fill: -fx-color-text;`
- **Kích thước hard-code:**
  - `prefWidth="1360"`, `prefHeight="880"` trên BorderPane
  - `sidebar` cố định 256px (khi collapse đổi thành 72px bằng code Java)
  - `topbar` cao 56px (từ CSS)
- **Icon Sources:** SVG Path Lucide qua `IconHelper`: `waypoints`, `panel-left-close`, `house`, `layout-dashboard`, `route`, `bar-chart-3`, `database`, `user-round`, `chevron-up`, `sun`, `moon`, `plug`.

### 2.2. Login Standalone (`login.fxml` / `LoginController.java`)
- **Root Layout:** `ScrollPane` (`styleClass="scroll-pane"`, `fitToWidth="true"`, `fitToHeight="true"`, inline style: `-fx-background-color: -fx-color-bg;`)
- **Container chính:** `VBox` căn giữa (spacing: 24, padding: 40px 24px) bọc `VBox` (`styleClass="modal-card"`, prefWidth: 500, maxWidth: 520).
  - Header: `HBox` (`styleClass="modal-head"`) chứa `StackPane` (`fx:id="iconModalHead"`).
  - Body: `VBox` (`styleClass="modal-body"`, spacing: 18) chứa Tab Switcher (`tabLogin`, `tabRegister`), Form Login (`panelLogin`), Form Register (`panelRegister`).
- **fx:id bindings (16 ids):**
  - Card & Tabs: `brandMark`, `iconModalHead`, `tabLogin`, `tabRegister`, `panelLogin`, `panelRegister`.
  - Login form: `loginUsername`, `loginPassword`, `btnSubmitLogin`, `msgLogin`, `noteLogin`.
  - Register form: `regUsername`, `regPassword`, `regFullName`, `regGender`, `regDob`, `btnSubmitRegister`, `msgRegister`, `noteRegister`.
- **Event Handlers:**
  - `tabLogin` / `tabRegister` -> `setTab("login" | "register")`
  - `btnSubmitLogin` -> `handleLogin()`
  - `btnSubmitRegister` -> `handleRegister()`
  - Phím Enter trên `loginUsername`, `loginPassword`, `regUsername`, `regPassword` -> chuyển focus / submit.
- **Inline Styles phát hiện:**
  - ScrollPane: `-fx-background-color: -fx-color-bg;`
  - VBox root: `-fx-padding: 40px 24px; -fx-background-color: -fx-color-bg;`
  - brandMark: `-fx-background-radius: 12px;`
  - Title: `-fx-font-size: 22px; -fx-font-weight: bold; -fx-text-fill: -fx-color-text;`
  - Caption: `-fx-font-size: 11px;`
  - Form labels: `-fx-font-weight: bold; -fx-font-size: 12px;` (lặp lại 7 lần)
  - Controller dynamic inline style: `msgLogin.setStyle("-fx-text-fill: -fx-color-danger; -fx-font-weight: bold;")`
- **Kích thước hard-code:**
  - Modal card `prefWidth="500"`, `maxWidth="520"`
  - Scene dimensions trong `App.java`: 560×720, minWidth=500, minHeight=600.

### 2.3. Auth Modal (`auth_modal.fxml` / `AuthModalController.java`)
- **Root Layout:** `VBox` (`styleClass="modal-card"`, prefWidth: 520, maxWidth: 540, spacing: 0)
- **Container chính:** Tương đồng 95% với Login card nhưng root là VBox (không có ScrollPane ngoài) và Header có thêm `Button fx:id="btnCloseModal"`.
- **fx:id bindings (17 ids):**
  - Tương tự LoginController, cộng thêm `btnCloseModal`.
- **Event Handlers:**
  - `btnCloseModal` -> `close()` -> gọi `onCloseCallback` (gắn bởi `MainController`).
- **Inline Styles phát hiện:** Tương tự `login.fxml` trên các Form labels.

### 2.4. Landing View (`landing.fxml` / `LandingController.java`)
- **Root Layout:** `StackPane` (`fx:id="rootContainer"`, `styleClass="landing-clean-root"`, alignment: `CENTER`)
- **Container chính:** Chứa duy nhất một `ImageView` (`fx:id="heroImageView"`, `preserveRatio="true"`, `smooth="true"` trỏ tới `@../images/graph-hero.png`).
- **fx:id bindings (2 ids):** `rootContainer`, `heroImageView`.
- **Event Handlers & Resize Listener:**
  - Controller lắng nghe `rootContainer.widthProperty()` và `heightProperty()` để tính toán động `setFitWidth()` và `setFitHeight()` trừ 48px padding.
  - Gắn hiệu ứng đổ bóng: `heroImageView.setEffect(new DropShadow(24, 0, 8, Color.rgb(0, 0, 0, 0.35)))`.

### 2.5. Overview Dashboard (`overview.fxml` / `OverviewController.java`)
- **Root Layout:** `VBox` (`styleClass="page-container"`, spacing: 28)
- **Container chính:**
  - Hero Section: `HBox` chứa Title & Subtitle + 3 hộp chỉ số `metric-box` (`metricTop1`, `metricTop2`, `metricTop3`).
  - 2 Thẻ Module chính: `GridPane` (2 cột 50% / 50%, hgap: 20, vgap: 20)
    - Cột 0: Thẻ Đồ thị (`styleClass="card"`) chứa `iconGraphCard`, `badgeGraphCard`, 4 hộp kết quả (`result-box`), `Label` (`fx:id="pathChipGraph"`), `Button` (`fx:id="btnOpenGraph"`).
    - Cột 1: Thẻ CPU (`styleClass="card"`) chứa `iconCpuCard`, `badgeCpuCard`, 4 hộp kết quả (`result-box`), `Label` (`fx:id="pathChipCpu"`), `Button` (`fx:id="btnOpenCpu"`).
  - Footer: Ghi chú hệ thống (`styleClass="card-muted"`).
- **fx:id bindings (9 ids):** `metricTop1`, `metricTop2`, `metricTop3`, `iconGraphCard`, `iconCpuCard`, `badgeGraphCard`, `badgeCpuCard`, `btnOpenGraph`, `btnOpenCpu`.
- **Event Handlers:**
  - `btnOpenGraph` -> `AppState.getInstance().navigateTo("graph")`
  - `btnOpenCpu` -> `AppState.getInstance().navigateTo("cpu")`

### 2.6. Graph Workspace (`graph.fxml` / `GraphController.java`)
- **Root Layout:** `VBox` (`styleClass="page-container"`, spacing: 24)
- **Container chính:**
  - Hero Section: `HBox` chứa Title và 3 Metric Boxes (`graphNodeCount`, `graphEdgeCount`, `graphCost`).
  - Card 1 - Request Data (`styleClass="card"`):
    - `GridPane` (40% / 60%):
      - Trái: Dropzone upload file (`uploadDropzone`, `uploadIconBox`, `btnChooseFile`).
      - Phải: Form tham số (`sourceNode`, `destinationNode`, `graphAlgorithm`, `graphMode`).
    - Payload Area: `TextArea` (`fx:id="graphPayload"`, prefRowCount: 8).
    - Toolbar: `btnGraphReset`, `btnGraphRun`.
    - Notice box: `noticeBox`.
  - Card 2 - Visual Workspace (`styleClass="card"`):
    - Header: `iconVisualCard`, `badgeServerResult`, `btnExportGraph`.
    - Canvas Host: `ScrollPane` (minHeight: 520, prefHeight: 620) chứa `StackPane` (`fx:id="graphCanvasContainer"`, minWidth: 1180, minHeight: 620).
    - Legend: `HBox` chứa 2 đường kẻ mẫu (`Line`).
    - Kết quả tóm tắt: `GridPane` (25% × 4) chứa `resultAlgorithm`, `resultSource`, `resultDestination`, `resultCost`.
    - Đường đi chi tiết: `Label` (`fx:id="resultPath"`, `styleClass="path-chip"`).
- **fx:id bindings (20 ids):**
  - Metrics: `graphNodeCount`, `graphEdgeCount`, `graphCost`.
  - Request: `iconRequestCard`, `uploadDropzone`, `uploadIconBox`, `btnChooseFile`, `sourceNode`, `destinationNode`, `graphAlgorithm`, `graphMode`, `graphPayload`, `btnGraphReset`, `btnGraphRun`, `noticeBox`.
  - Visual & Result: `iconVisualCard`, `badgeServerResult`, `btnExportGraph`, `graphCanvasContainer`, `resultAlgorithm`, `resultSource`, `resultDestination`, `resultCost`, `resultPath`.
- **Event Handlers:**
  - `btnChooseFile` & `uploadDropzone` -> `handleChooseFile()` (mở FileChooser)
  - `btnGraphReset` -> `handleReset()` (khôi phục JSON mẫu)
  - `btnGraphRun` -> `handleRun()` (parse JSON -> gọi AlgorithmClient -> render)
  - `btnExportGraph` -> `handleExport()` (chụp snapshot canvas -> lưu PNG)

### 2.7. CPU Scheduling Workspace (`cpu.fxml` / `CpuController.java`)
- **Root Layout:** `VBox` (`styleClass="page-container"`, spacing: 24)
- **Container chính:**
  - Hero Section: `HBox` chứa Title và 3 Metric Boxes (`cpuProcessCount`, `cpuQuantumMetric`, `avgWaitMetric`).
  - Card 1 - Input Data (`styleClass="card"`):
    - `GridPane` (45% / 55%):
      - Cột 0: Segmented Algorithm selector (`algToggleGroup`, `btnAlgFcfs`, `btnAlgSjf`, `btnAlgPriority`, `btnAlgRr`).
      - Cột 1: `txtQuantum`, `cmbPriorityMode`.
    - Payload Area: `TextArea` (`fx:id="cpuPayload"`, prefRowCount: 8).
    - Toolbar: `btnCpuReset`, `btnCpuRun`.
  - Card 2 - Gantt Timeline (`styleClass="card"`):
    - Header: `iconGanttCard`, `badgeCpuAlg`.
    - Gantt Host: `StackPane` (`fx:id="ganttContainer"`).
    - Metrics Summary: `GridPane` (25% × 4) chứa `valAvgWait`, `valAvgCompletion`, `valThroughput`, `valMakespan`.
  - Card 3 - Results Table (`styleClass="card"`):
    - Header: `iconTableCard`, `btnExportCpu`.
    - Bảng dữ liệu: `TableView<ProcessMetric>` (`fx:id="tableCpu"`, prefHeight: 220, fixedCellSize: 36) với 6 TableColumn: `colProcess`, `colArrival`, `colBurst`, `colPriority`, `colCompletion`, `colWaiting`.
- **fx:id bindings (24 ids):**
  - Metrics: `cpuProcessCount`, `cpuQuantumMetric`, `avgWaitMetric`.
  - Card 1: `iconScheduleCard`, `algToggleGroup`, `btnAlgFcfs`, `btnAlgSjf`, `btnAlgPriority`, `btnAlgRr`, `txtQuantum`, `cmbPriorityMode`, `cpuPayload`, `btnCpuReset`, `btnCpuRun`.
  - Card 2: `iconGanttCard`, `badgeCpuAlg`, `ganttContainer`, `valAvgWait`, `valAvgCompletion`, `valThroughput`, `valMakespan`.
  - Card 3: `iconTableCard`, `btnExportCpu`, `tableCpu`, `colProcess`, `colArrival`, `colBurst`, `colPriority`, `colCompletion`, `colWaiting`.
- **Event Handlers:**
  - `btnCpuReset` -> `handleReset()`
  - `btnCpuRun` -> `handleRun()`
  - `btnExportCpu` -> `handleExportCsv()` (xuất kết quả bảng ra CSV)

### 2.8. Datasets Center (`datasets.fxml` / `DatasetsController.java`)
- **Root Layout:** `VBox` (`styleClass="page-container"`, spacing: 24)
- **Container chính:**
  - Hero Section.
  - `GridPane` (50% / 50%, hgap: 20, vgap: 20):
    - Cột 0: Thẻ Graph Datasets (`iconGraphDatasets`, `btnAddGraphDataset`, các item nạp nhanh `btnRunGraph1`, `btnShareGraph2`).
    - Cột 1: Thẻ CPU Datasets (`iconCpuDatasets`, `btnAddCpuDataset`, các item nạp nhanh `btnRunCpu1`, `btnShareCpu2`).
- **fx:id bindings (8 ids):** `iconGraphDatasets`, `iconCpuDatasets`, `btnAddGraphDataset`, `btnAddCpuDataset`, `btnRunGraph1`, `btnShareGraph2`, `btnRunCpu1`, `btnShareCpu2`.
- **Event Handlers:**
  - `btnRunGraph1` -> `AppState.getInstance().navigateTo("graph")`
  - `btnRunCpu1` -> `AppState.getInstance().navigateTo("cpu")`
  - `btnAddGraphDataset`, `btnAddCpuDataset`, `btnShareGraph2`, `btnShareCpu2` -> `showNotice()` (hiển thị Dialog thông báo chờ kết nối Socket/DB).

### 2.9. Account Center (`account.fxml` / `AccountController.java`)
- **Root Layout:** `VBox` (`styleClass="page-container"`, spacing: 24)
- **Container chính:**
  - Hero Section: 3 Metric boxes (`accountStatusMetric`, `accountUsernameMetric`, `metricTop1..3`).
  - `GridPane` (45% / 55%):
    - Cột 0 - Hồ sơ tài khoản: Header (`iconProfileCard`, `badgeAccountState`, `lblAccountBadge`), Avatar Banner (`accountLargeAvatar`, `accountDisplayName`, `accountDisplayHandle`), Details List (`accountUsernameValue`, `accountFullNameValue`, `accountGenderValue`, `accountDobValue`, cùng 4 icon StackPane `detailIcon*`), Note Box (`accountNoteBox`).
    - Cột 1 - Quản lý tài khoản: 3 Action Cards (`actionCardUpdate`, `actionCardLogin`, `actionCardRegister`).
- **fx:id bindings (24 ids):**
  - Metrics: `metricTop1`, `metricTop2`, `metricTop3`, `accountStatusMetric`, `accountUsernameMetric`.
  - Profile Card: `iconProfileCard`, `badgeAccountState`, `lblAccountBadge`, `accountLargeAvatar`, `accountDisplayName`, `accountDisplayHandle`, `detailIconUser`, `detailIconId`, `detailIconGender`, `detailIconDob`, `accountUsernameValue`, `accountFullNameValue`, `accountGenderValue`, `accountDobValue`, `accountNoteBox`.
  - Action Cards: `iconManagerCard`, `actionCardUpdate`, `actionCardLogin`, `actionCardRegister`, `actionIconUpdate`, `actionIconLogin`, `actionIconRegister`, `arrowUpdate`, `arrowLogin`, `arrowRegister`.
- **Event Handlers:**
  - `actionCardUpdate` -> gọi `mainController.openUpdateModal()`
  - `actionCardLogin` & `actionCardRegister` -> gọi `App.logout()` (đưa về Scene Login)
  - Đồng bộ người dùng qua `AppState.getInstance().addUserListener(...)`.

### 2.10. Update Profile Modal (`update_modal.fxml` / `UpdateModalController.java`)
- **Root Layout:** `VBox` (`styleClass="modal-card"`, prefWidth: 540, maxWidth: 560, spacing: 0)
- **Container chính:**
  - Header: `iconModalHead`, `btnCloseModal`.
  - Body: `GridPane` (50% / 50%) chứa `txtUsername`, `txtPassword`, `txtFullName`, `cmbGender`, `dpDob`.
  - Thông báo: `Label fx:id="msgStatus"`.
  - Toolbar: `btnReset`, `btnSave`.
- **fx:id bindings (10 ids):** `iconModalHead`, `btnCloseModal`, `txtUsername`, `txtPassword`, `txtFullName`, `cmbGender`, `dpDob`, `msgStatus`, `btnReset`, `btnSave`.
- **Event Handlers:**
  - `btnCloseModal` -> `close()`
  - `btnReset` -> `loadCurrentUser()`
  - `btnSave` -> `handleSave()` (validate, cập nhật thông tin trong AppState, gọi `notifyUserListeners()`).

### 2.11. API Contract Modal (`api_modal.fxml` / `ApiModalController.java`)
- **Root Layout:** `VBox` (`styleClass="modal-card"`, prefWidth: 580, maxWidth: 600, spacing: 0)
- **Container chính:**
  - Header: `iconModalHead`, `btnCloseModal`.
  - Body: 2 TextArea hiển thị mẫu hợp đồng JSON (`txtGraphContract`, `txtCpuContract`, `editable="false"`).
- **fx:id bindings (4 ids):** `iconModalHead`, `btnCloseModal`, `txtGraphContract`, `txtCpuContract`.
- **Event Handlers:**
  - `btnCloseModal` -> gọi `onCloseCallback`.

---

## 3. CONTROLLER CONTRACT MAP (BẢO VỆ TUYỆT ĐỐI)

Bảng này khóa chặt hợp đồng giữa file FXML và mã Controller. Bất kỳ sự thay đổi tên `fx:id` nào trong FXML mà không đồng bộ trong Controller sẽ gây ra `NullPointerException` hoặc `LoadException` lúc runtime.

### 3.1. Phân loại mức độ rủi ro (Migration Risk)
- **HIGH:** fx:id tham gia trực tiếp vào luồng dữ liệu, tính toán, binding sự kiện, gọi adapter thuật toán, hoặc ảnh hưởng tới toàn bộ ứng dụng (Main, Graph, Cpu, Login).
- **MEDIUM:** fx:id phục vụ hiển thị động dữ liệu (Label/Text), sync user profile, modal callback.
- **LOW:** fx:id chỉ dùng để chèn icon lúc initialize, hoặc container chỉ dùng cho styling.

### 3.2. Bảng Controller Contract Map chi tiết

| Màn hình | fx:id | Kiểu Node JavaFX | Controller Field | Method đọc/ghi | Được đổi tên không? | Migration Risk | Ghi chú kiến trúc |
|---|---|---|---|---|---|---|---|
| **Main** | `sidebar` | `VBox` | `sidebar` | `toggleSidebar` | KHÔNG | **HIGH** | Đổi độ rộng 256 <-> 72 khi collapse |
| **Main** | `brandMark` | `StackPane` | `brandMark` | `initialize` | Có thể (thận trọng) | LOW | Chèn SVG icon |
| **Main** | `brandCopy` | `VBox` | `brandCopy` | `toggleSidebar` | KHÔNG | MEDIUM | Ẩn/hiện khi sidebar collapse |
| **Main** | `btnSidebarToggle` | `Button` | `btnSidebarToggle` | `initialize`, `toggleSidebar` | KHÔNG | **HIGH** | Gắn handler toggle & đổi icon |
| **Main** | `navSectionLabel` | `Label` | `navSectionLabel` | `toggleSidebar` | KHÔNG | MEDIUM | Ẩn/hiện tiêu đề mục nav |
| **Main** | `btnNavLanding` | `Button` | `btnNavLanding` | `initialize`, `showView`, `toggleSidebar` | KHÔNG | **HIGH** | Active class + tooltip + nav handler |
| **Main** | `btnNavOverview` | `Button` | `btnNavOverview` | `initialize`, `showView`, `toggleSidebar` | KHÔNG | **HIGH** | Active class + tooltip + nav handler |
| **Main** | `btnNavGraph` | `Button` | `btnNavGraph` | `initialize`, `showView`, `toggleSidebar` | KHÔNG | **HIGH** | Active class + tooltip + nav handler |
| **Main** | `btnNavCpu` | `Button` | `btnNavCpu` | `initialize`, `showView`, `toggleSidebar` | KHÔNG | **HIGH** | Active class + tooltip + nav handler |
| **Main** | `btnNavDatasets` | `Button` | `btnNavDatasets` | `initialize`, `showView`, `toggleSidebar` | KHÔNG | **HIGH** | Active class + tooltip + nav handler |
| **Main** | `btnNavAccount` | `Button` | `btnNavAccount` | `initialize`, `showView`, `toggleSidebar` | KHÔNG | **HIGH** | Active class + tooltip + nav handler |
| **Main** | `serverStatusBox` | `HBox` | `serverStatusBox` | - | Có | LOW | Chỉ bọc UI trạng thái server |
| **Main** | `serverStatusDot` | `Circle` | `serverStatusDot` | - | Có | LOW | Điểm màu trạng thái |
| **Main** | `serverStatusText` | `Label` | `serverStatusText` | `toggleSidebar` | KHÔNG | MEDIUM | Ẩn khi collapse |
| **Main** | `accountTrigger` | `Button` | `accountTrigger` | `initialize`, `showAccountMenu` | KHÔNG | **HIGH** | Kích hoạt ContextMenu tài khoản |
| **Main** | `accountAvatarText`| `Label` | `accountAvatarText` | `syncAccountTrigger` | KHÔNG | MEDIUM | Hiển thị chữ cái đầu tên User |
| **Main** | `accountCopy` | `VBox` | `accountCopy` | `toggleSidebar` | KHÔNG | MEDIUM | Ẩn khi collapse |
| **Main** | `accountName` | `Label` | `accountName` | `syncAccountTrigger` | KHÔNG | MEDIUM | Hiển thị tên người dùng |
| **Main** | `accountRole` | `Label` | `accountRole` | `syncAccountTrigger` | KHÔNG | MEDIUM | Hiển thị role |
| **Main** | `accountChevron` | `StackPane` | `accountChevron` | `initialize`, `toggleSidebar` | KHÔNG | LOW | Chứa icon chevron, ẩn khi collapse |
| **Main** | `breadcrumbCurrent`| `Label` | `breadcrumbCurrent`| `showView` | KHÔNG | MEDIUM | Cập nhật breadcrumb theo viewId |
| **Main** | `pageTitle` | `Label` | `pageTitle` | `showView` | KHÔNG | MEDIUM | Cập nhật title topbar |
| **Main** | `btnThemeToggle` | `Button` | `btnThemeToggle` | `initialize` | KHÔNG | **HIGH** | Đổi theme qua ThemeManager |
| **Main** | `btnApiContract` | `Button` | `btnApiContract` | `initialize` | KHÔNG | **HIGH** | Mở ApiModal |
| **Main** | `contentScrollPane`| `ScrollPane` | `contentScrollPane`| `showView` | KHÔNG | **HIGH** | Cuộn nội dung về đỉnh `vvalue = 0` |
| **Main** | `contentArea` | `StackPane` | `contentArea` | `showView` | KHÔNG | **HIGH** | Nạp và tráo Node các màn hình |
| **Main** | `modalOverlay` | `StackPane` | `modalOverlay` | `open*Modal`, `closeModal`, `initialize` | KHÔNG | **HIGH** | Lớp nền mờ/đậm che phủ modal |
| **Main** | `modalCardContainer`| `StackPane` | `modalCardContainer`| `open*Modal`, `closeModal` | KHÔNG | **HIGH** | Khung chứa nội dung modal được nạp |
| **Graph** | `graphNodeCount` | `Label` | `graphNodeCount` | `applyResponse` | KHÔNG | MEDIUM | Hiển thị số lượng đỉnh |
| **Graph** | `graphEdgeCount` | `Label` | `graphEdgeCount` | `applyResponse` | KHÔNG | MEDIUM | Hiển thị số lượng cạnh |
| **Graph** | `graphCost` | `Label` | `graphCost` | `applyResponse` | KHÔNG | MEDIUM | Hiển thị tổng chi phí |
| **Graph** | `iconRequestCard`| `StackPane` | `iconRequestCard` | `initialize` | Có | LOW | Chèn icon thẻ request |
| **Graph** | `uploadDropzone` | `VBox` | `uploadDropzone` | `initialize` | KHÔNG | **HIGH** | Click để mở FileChooser |
| **Graph** | `uploadIconBox` | `StackPane` | `uploadIconBox` | `initialize` | Có | LOW | Chèn icon upload |
| **Graph** | `btnChooseFile` | `Button` | `btnChooseFile` | `initialize`, `handleChooseFile` | KHÔNG | **HIGH** | Mở FileChooser |
| **Graph** | `sourceNode` | `TextField` | `sourceNode` | `parsePayload`, `handleReset` | KHÔNG | **HIGH** | Điểm bắt đầu thuật toán |
| **Graph** | `destinationNode`| `TextField` | `destinationNode`| `parsePayload`, `handleReset` | KHÔNG | **HIGH** | Điểm kết thúc thuật toán |
| **Graph** | `graphAlgorithm` | `ComboBox<String>`| `graphAlgorithm`| `initialize`, `parsePayload`, `handleReset` | KHÔNG | **HIGH** | Lựa chọn Dijkstra / A* |
| **Graph** | `graphMode` | `ComboBox<String>`| `graphMode` | `initialize`, `parsePayload`, `handleReset` | KHÔNG | **HIGH** | Lựa chọn Directed / Undirected |
| **Graph** | `graphPayload` | `TextArea` | `graphPayload` | `parsePayload`, `handleReset`, `handleChooseFile` | KHÔNG | **HIGH** | Chứa chuỗi JSON đồ thị đầu vào |
| **Graph** | `btnGraphReset` | `Button` | `btnGraphReset` | `initialize` | KHÔNG | **HIGH** | Reset về dữ liệu đồ thị mặc định |
| **Graph** | `btnGraphRun` | `Button` | `btnGraphRun` | `initialize`, `handleRun` | KHÔNG | **HIGH** | Gửi yêu cầu tính toán |
| **Graph** | `iconVisualCard` | `StackPane` | `iconVisualCard` | `initialize` | Có | LOW | Chèn icon visual card |
| **Graph** | `badgeServerResult`| `HBox` | `badgeServerResult`| `initialize` | Có | LOW | Chèn icon check |
| **Graph** | `btnExportGraph` | `Button` | `btnExportGraph` | `initialize`, `handleExport` | KHÔNG | **HIGH** | Xuất ảnh Canvas ra PNG |
| **Graph** | `graphCanvasContainer`| `StackPane` | `graphCanvasContainer`| `initialize` | KHÔNG | **HIGH** | Nhúng GraphCanvas custom node |
| **Graph** | `resultAlgorithm`| `Label` | `resultAlgorithm`| `applyResponse` | KHÔNG | MEDIUM | Tên thuật toán kết quả |
| **Graph** | `resultSource` | `Label` | `resultSource` | `applyResponse` | KHÔNG | MEDIUM | Nguồn kết quả |
| **Graph** | `resultDestination`| `Label`| `resultDestination`| `applyResponse` | KHÔNG | MEDIUM | Đích kết quả |
| **Graph** | `resultCost` | `Label` | `resultCost` | `applyResponse` | KHÔNG | MEDIUM | Chi phí kết quả |
| **Graph** | `resultPath` | `Label` | `resultPath` | `applyResponse` | KHÔNG | **HIGH** | Chuỗi đường đi ngắn nhất |
| **Graph** | `legendSwatchDefault`| `HBox` | `legendSwatchDefault`| *(Khai báo nhưng không dùng)* | Xóa an toàn | LOW | **LỖI PHÁT HIỆN: FXML không có** |
| **Graph** | `legendSwatchPath`| `HBox` | `legendSwatchPath` | *(Khai báo nhưng không dùng)* | Xóa an toàn | LOW | **LỖI PHÁT HIỆN: FXML không có** |
| **Graph** | `noticeBox` | `HBox` | `noticeBox` | `initialize` | Có | LOW | Chèn icon warning |
| **CPU** | `cpuProcessCount`| `Label` | `cpuProcessCount`| `applyResponse` | KHÔNG | MEDIUM | Số tiến trình |
| **CPU** | `cpuQuantumMetric`| `Label` | `cpuQuantumMetric`| `applyResponse` | KHÔNG | MEDIUM | Quantum metric |
| **CPU** | `avgWaitMetric` | `Label` | `avgWaitMetric` | `applyResponse` | KHÔNG | MEDIUM | Thời gian chờ TB metric |
| **CPU** | `iconScheduleCard`| `StackPane`| `iconScheduleCard`| `initialize` | Có | LOW | Chèn icon |
| **CPU** | `algToggleGroup` | `ToggleGroup` | `algToggleGroup` | FXML define | KHÔNG | **HIGH** | Nhóm toggle thuật toán CPU |
| **CPU** | `btnAlgFcfs` | `ToggleButton`| `btnAlgFcfs` | `getSelectedAlgorithm`, `setSelectedAlgorithm` | KHÔNG | **HIGH** | Chọn FCFS |
| **CPU** | `btnAlgSjf` | `ToggleButton`| `btnAlgSjf` | `getSelectedAlgorithm`, `setSelectedAlgorithm` | KHÔNG | **HIGH** | Chọn SJF |
| **CPU** | `btnAlgPriority` | `ToggleButton`| `btnAlgPriority` | `getSelectedAlgorithm`, `setSelectedAlgorithm` | KHÔNG | **HIGH** | Chọn Priority |
| **CPU** | `btnAlgRr` | `ToggleButton`| `btnAlgRr` | `getSelectedAlgorithm`, `setSelectedAlgorithm` | KHÔNG | **HIGH** | Chọn Round Robin |
| **CPU** | `txtQuantum` | `TextField` | `txtQuantum` | `parsePayload`, `handleReset` | KHÔNG | **HIGH** | Quantum value input |
| **CPU** | `cmbPriorityMode`| `ComboBox<String>`| `cmbPriorityMode`| `initialize`, `parsePayload`, `handleReset` | KHÔNG | **HIGH** | Chế độ ưu tiên CPU |
| **CPU** | `cpuPayload` | `TextArea` | `cpuPayload` | `parsePayload`, `handleReset` | KHÔNG | **HIGH** | JSON mảng tiến trình |
| **CPU** | `btnCpuReset` | `Button` | `btnCpuReset` | `initialize` | KHÔNG | **HIGH** | Reset form CPU |
| **CPU** | `btnCpuRun` | `Button` | `btnCpuRun` | `initialize`, `handleRun` | KHÔNG | **HIGH** | Chạy mô phỏng lập lịch |
| **CPU** | `iconGanttCard` | `StackPane` | `iconGanttCard` | `initialize` | Có | LOW | Chèn icon Gantt |
| **CPU** | `badgeCpuAlg` | `Label` | `badgeCpuAlg` | `applyResponse` | KHÔNG | MEDIUM | Badge tên thuật toán trên Gantt |
| **CPU** | `ganttContainer` | `StackPane` | `ganttContainer` | `initialize` | KHÔNG | **HIGH** | Nhúng GanttChartPane custom node |
| **CPU** | `valAvgWait` | `Label` | `valAvgWait` | `applyResponse` | KHÔNG | MEDIUM | Giá trị chờ TB |
| **CPU** | `valAvgCompletion`| `Label`| `valAvgCompletion`| `applyResponse` | KHÔNG | MEDIUM | Giá trị hoàn tất TB |
| **CPU** | `valThroughput` | `Label` | `valThroughput` | `applyResponse` | KHÔNG | MEDIUM | Giá trị thông lượng |
| **CPU** | `valMakespan` | `Label` | `valMakespan` | `applyResponse` | KHÔNG | MEDIUM | Giá trị Makespan |
| **CPU** | `iconTableCard` | `StackPane` | `iconTableCard` | `initialize` | Có | LOW | Chèn icon bảng |
| **CPU** | `btnExportCpu` | `Button` | `btnExportCpu` | `initialize`, `handleExportCsv` | KHÔNG | **HIGH** | Xuất kết quả CSV |
| **CPU** | `tableCpu` | `TableView` | `tableCpu` | `initialize`, `applyResponse` | KHÔNG | **HIGH** | Bảng kết quả tiến trình |
| **CPU** | `colProcess` | `TableColumn` | `colProcess` | `initialize` (CellValueFactory) | KHÔNG | **HIGH** | Cột Tên tiến trình |
| **CPU** | `colArrival` | `TableColumn` | `colArrival` | `initialize` (CellValueFactory) | KHÔNG | **HIGH** | Cột Arrival Time |
| **CPU** | `colBurst` | `TableColumn` | `colBurst` | `initialize` (CellValueFactory) | KHÔNG | **HIGH** | Cột Burst Time |
| **CPU** | `colPriority` | `TableColumn` | `colPriority` | `initialize` (CellValueFactory) | KHÔNG | **HIGH** | Cột Priority |
| **CPU** | `colCompletion` | `TableColumn` | `colCompletion` | `initialize` (CellValueFactory) | KHÔNG | **HIGH** | Cột Completion Time |
| **CPU** | `colWaiting` | `TableColumn` | `colWaiting` | `initialize` (CellValueFactory) | KHÔNG | **HIGH** | Cột Waiting Time |
| **Login** | `brandMark` | `StackPane` | `brandMark` | `initialize` | Có | LOW | Chèn icon logo |
| **Login** | `iconModalHead` | `StackPane` | `iconModalHead` | `initialize` | Có | LOW | Chèn icon header |
| **Login** | `tabLogin` | `Button` | `tabLogin` | `initialize`, `setTab` | KHÔNG | **HIGH** | Chuyển tab Đăng nhập |
| **Login** | `tabRegister` | `Button` | `tabRegister` | `initialize`, `setTab` | KHÔNG | **HIGH** | Chuyển tab Đăng ký |
| **Login** | `panelLogin` | `VBox` | `panelLogin` | `setTab` | KHÔNG | **HIGH** | Panel form Đăng nhập |
| **Login** | `panelRegister` | `VBox` | `panelRegister` | `setTab` | KHÔNG | **HIGH** | Panel form Đăng ký |
| **Login** | `loginUsername` | `TextField` | `loginUsername` | `handleLogin`, `initialize` | KHÔNG | **HIGH** | Nhập username đăng nhập |
| **Login** | `loginPassword` | `PasswordField`| `loginPassword`| `handleLogin`, `initialize` | KHÔNG | **HIGH** | Nhập password đăng nhập |
| **Login** | `btnSubmitLogin` | `Button` | `btnSubmitLogin` | `initialize` | KHÔNG | **HIGH** | Nút gửi đăng nhập |
| **Login** | `msgLogin` | `Label` | `msgLogin` | `handleLogin`, `clearMessages` | KHÔNG | **HIGH** | Thông báo lỗi/thành công |
| **Login** | `noteLogin` | `HBox` | `noteLogin` | `initialize` | Có | LOW | Ghi chú tài khoản demo |
| **Login** | `regUsername` | `TextField` | `regUsername` | `handleRegister`, `initialize` | KHÔNG | **HIGH** | Đăng ký username |
| **Login** | `regPassword` | `PasswordField`| `regPassword`| `handleRegister`, `initialize` | KHÔNG | **HIGH** | Đăng ký password |
| **Login** | `regFullName` | `TextField` | `regFullName` | `handleRegister`, `initialize` | KHÔNG | **HIGH** | Đăng ký họ tên |
| **Login** | `regGender` | `ComboBox<String>`| `regGender`| `initialize`, `handleRegister` | KHÔNG | **HIGH** | Giới tính |
| **Login** | `regDob` | `DatePicker` | `regDob` | `handleRegister` | KHÔNG | **HIGH** | Ngày sinh |
| **Login** | `btnSubmitRegister`| `Button` | `btnSubmitRegister`| `initialize` | KHÔNG | **HIGH** | Nút gửi đăng ký |
| **Login** | `msgRegister` | `Label` | `msgRegister` | `handleRegister`, `clearMessages`| KHÔNG | **HIGH** | Thông báo đăng ký |
| **Login** | `noteRegister` | `HBox` | `noteRegister` | `initialize` | Có | LOW | Chèn icon email |
| **AuthModal**| *(Tương tự LoginController, cộng thêm:)* | | | | | | |
| **AuthModal**| `btnCloseModal` | `Button` | `btnCloseModal` | `initialize`, `updateCloseButtonVisibility` | KHÔNG | **HIGH** | Nút tắt popup auth |
| **Account** | `metricTop1..3` | `HBox` | `metricTop1..3` | `initialize` | Có | LOW | Chèn icon metric top |
| **Account** | `accountStatusMetric`| `Label`| `accountStatusMetric`| `syncUserData` | KHÔNG | MEDIUM | Metric trạng thái |
| **Account** | `accountUsernameMetric`|`Label`| `accountUsernameMetric`| `syncUserData` | KHÔNG | MEDIUM | Metric username |
| **Account** | `iconProfileCard`| `StackPane`| `iconProfileCard`| `initialize` | Có | LOW | Chèn icon |
| **Account** | `badgeAccountState`|`HBox` | `badgeAccountState`| `initialize` | Có | LOW | Chèn icon check |
| **Account** | `lblAccountBadge`| `Label` | `lblAccountBadge`| `syncUserData` | KHÔNG | MEDIUM | Nhãn badge |
| **Account** | `accountLargeAvatar`|`Label` | `accountLargeAvatar`| `syncUserData` | KHÔNG | MEDIUM | Chữ cái avatar |
| **Account** | `accountDisplayName`|`Label` | `accountDisplayName`| `syncUserData` | KHÔNG | MEDIUM | Tên hiển thị lớn |
| **Account** | `accountDisplayHandle`|`Label`| `accountDisplayHandle`| `syncUserData` | KHÔNG | MEDIUM | Handle @username |
| **Account** | `detailIconUser..Dob`|`StackPane`| 4 fields | `initialize` | Có | LOW | Chèn icon chi tiết |
| **Account** | `accountUsernameValue`|`Label` | `accountUsernameValue`| `syncUserData` | KHÔNG | MEDIUM | Giá trị username |
| **Account** | `accountFullNameValue`|`Label` | `accountFullNameValue`| `syncUserData` | KHÔNG | MEDIUM | Giá trị họ tên |
| **Account** | `accountGenderValue`|`Label` | `accountGenderValue`| `syncUserData` | KHÔNG | MEDIUM | Giá trị giới tính |
| **Account** | `accountDobValue` | `Label` | `accountDobValue`| `syncUserData` | KHÔNG | MEDIUM | Giá trị ngày sinh |
| **Account** | `accountNoteBox`| `HBox` | `accountNoteBox` | `initialize` | Có | LOW | Chèn icon info |
| **Account** | `iconManagerCard`| `StackPane`| `iconManagerCard`| `initialize` | Có | LOW | Chèn icon settings |
| **Account** | `actionCardUpdate`| `VBox` | `actionCardUpdate`| `initialize` | KHÔNG | **HIGH** | Mở update modal |
| **Account** | `actionCardLogin` | `VBox` | `actionCardLogin` | `initialize` | KHÔNG | **HIGH** | Đăng xuất về login |
| **Account** | `actionCardRegister`|`VBox` | `actionCardRegister`| `initialize` | KHÔNG | **HIGH** | Đăng xuất về login |
| **Account** | `actionIconUpdate..Register`|`StackPane`| 3 fields | `initialize` | Có | LOW | Icon các action card |
| **Account** | `arrowUpdate..Register`|`StackPane`| 3 fields | `initialize` | Có | LOW | Icon mũi tên |
| **UpdateModal**| `iconModalHead`| `StackPane` | `iconModalHead` | `initialize` | Có | LOW | Chèn icon bút chì |
| **UpdateModal**| `btnCloseModal`| `Button` | `btnCloseModal` | `initialize`, `close` | KHÔNG | **HIGH** | Đóng modal update |
| **UpdateModal**| `txtUsername` | `TextField` | `txtUsername` | `loadCurrentUser`, `handleSave` | KHÔNG | **HIGH** | Sửa username |
| **UpdateModal**| `txtPassword` | `PasswordField`| `txtPassword` | `loadCurrentUser`, `handleSave` | KHÔNG | **HIGH** | Nhập mật khẩu mới |
| **UpdateModal**| `txtFullName` | `TextField` | `txtFullName` | `loadCurrentUser`, `handleSave` | KHÔNG | **HIGH** | Sửa họ tên |
| **UpdateModal**| `cmbGender` | `ComboBox<String>`| `cmbGender` | `initialize`, `loadCurrentUser`, `handleSave` | KHÔNG | **HIGH** | Sửa giới tính |
| **UpdateModal**| `dpDob` | `DatePicker` | `dpDob` | `loadCurrentUser`, `handleSave` | KHÔNG | **HIGH** | Sửa ngày sinh |
| **UpdateModal**| `msgStatus` | `Label` | `msgStatus` | `loadCurrentUser`, `handleSave`, `close` | KHÔNG | **HIGH** | Báo trạng thái cập nhật |
| **UpdateModal**| `btnReset` | `Button` | `btnReset` | `initialize` | KHÔNG | MEDIUM | Khôi phục thông tin |
| **UpdateModal**| `btnSave` | `Button` | `btnSave` | `initialize`, `handleSave` | KHÔNG | **HIGH** | Lưu thông tin |
| **ApiModal** | `iconModalHead` | `StackPane` | `iconModalHead` | `initialize` | Có | LOW | Chèn icon plug |
| **ApiModal** | `btnCloseModal` | `Button` | `btnCloseModal` | `initialize` | KHÔNG | **HIGH** | Đóng API modal |
| **ApiModal** | `txtGraphContract`| `TextArea` | `txtGraphContract`| `initialize` | KHÔNG | MEDIUM | Hiện spec graph payload |
| **ApiModal** | `txtCpuContract` | `TextArea` | `txtCpuContract` | `initialize` | KHÔNG | MEDIUM | Hiện spec CPU payload |
| **Datasets** | `iconGraphDatasets`| `StackPane`| `iconGraphDatasets`| `initialize` | Có | LOW | Chèn icon |
| **Datasets** | `iconCpuDatasets` | `StackPane`| `iconCpuDatasets` | `initialize` | Có | LOW | Chèn icon |
| **Datasets** | `btnAddGraphDataset`|`Button` | `btnAddGraphDataset`| `initialize` | KHÔNG | MEDIUM | Mở thông báo thêm dataset |
| **Datasets** | `btnAddCpuDataset` | `Button` | `btnAddCpuDataset` | `initialize` | KHÔNG | MEDIUM | Mở thông báo thêm dataset |
| **Datasets** | `btnRunGraph1` | `Button` | `btnRunGraph1` | `initialize` | KHÔNG | **HIGH** | Điều hướng sang Graph |
| **Datasets** | `btnShareGraph2` | `Button` | `btnShareGraph2` | `initialize` | KHÔNG | MEDIUM | Mở thông báo chia sẻ |
| **Datasets** | `btnRunCpu1` | `Button` | `btnRunCpu1` | `initialize` | KHÔNG | **HIGH** | Điều hướng sang CPU |
| **Datasets** | `btnShareCpu2` | `Button` | `btnShareCpu2` | `initialize` | KHÔNG | MEDIUM | Mở thông báo chia sẻ |
| **Overview** | `metricTop1..3` | `HBox` | `metricTop1..3` | `initialize` | Có | LOW | Chèn icon |
| **Overview** | `iconGraphCard` | `StackPane` | `iconGraphCard` | `initialize` | Có | LOW | Chèn icon |
| **Overview** | `iconCpuCard` | `StackPane` | `iconCpuCard` | `initialize` | Có | LOW | Chèn icon |
| **Overview** | `badgeGraphCard` | `HBox` | `badgeGraphCard` | `initialize` | Có | LOW | Chèn icon check |
| **Overview** | `badgeCpuCard` | `HBox` | `badgeCpuCard` | `initialize` | Có | LOW | Chèn icon check |
| **Overview** | `pathChipGraph` | `Label` | *(Khai báo FXML)* | - | Có | LOW | Hiển thị chip đường đi tĩnh |
| **Overview** | `pathChipCpu` | `Label` | *(Khai báo FXML)* | - | Có | LOW | Hiển thị chip timeline tĩnh |
| **Overview** | `btnOpenGraph` | `Button` | `btnOpenGraph` | `initialize` | KHÔNG | **HIGH** | Điều hướng sang Graph |
| **Overview** | `btnOpenCpu` | `Button` | `btnOpenCpu` | `initialize` | KHÔNG | **HIGH** | Điều hướng sang CPU |
| **Landing** | `rootContainer` | `StackPane` | `rootContainer` | `initialize` | KHÔNG | **HIGH** | Lắng nghe resize sự kiện |
| **Landing** | `heroImageView` | `ImageView` | `heroImageView` | `initialize` | KHÔNG | **HIGH** | Chứa ảnh và tính toán scale |

---

## 4. CSS & STYLING AUDIT

Hệ thống CSS hiện tại gồm 4 file trong `src/main/resources/com/algorithmstudio/css/`:
1. `variables.css` (10 dòng)
2. `theme-dark.css` (35 dòng)
3. `theme-light.css` (35 dòng)
4. `app.css` (869 dòng)

### 4.1. Phân tích Token và Magic Values

#### A. Magic Colors phát hiện trong `app.css`
Mặc dù đã có token trong `theme-dark.css` và `theme-light.css`, `app.css` vẫn chứa nhiều giá trị màu hard-code trực tiếp (magic colors):
- `#ffffff` xuất hiện 14 lần (ví dụ: `.brand-mark .icon-svg`, `.account-avatar-text`, `.btn-primary`, `.landing-lead-card .h3`).
- `#000000` xuất hiện 2 lần (`.hero-image-wrap`, `.landing-clean-card`).
- `rgba(255, 255, 255, 0.6)` (`.gantt-block`).
- `rgba(20, 40, 61, 0.45)` (`.modal-overlay`).
- `#102a43`, `#b9c9d6` (`.landing-lead-card`).
- Dải màu cố định của Gantt Chart (không đi qua token):
  - `#ececf1` & `#596172` (`.gantt-block-idle`)
  - `#dceaf6` & `#185887` (`.gantt-block-a`)
  - `#dff3f2` & `#0b7078` (`.gantt-block-b`)
  - `#e6f1e8` & `#28684f` (`.gantt-block-c`)
  - `#f8ead8` & `#8a5a1d` (`.gantt-block-d`)
- Dải màu Showcase Hero: `#0b1118`, `#243447`, `#111a24`, `#94a3b8`, `#1e293b`, `rgba(16, 185, 129, 0.15)`, `#34d399`, `#e2e8f0`.

#### B. Magic Radii phát hiện
- `6px`: `.scroll-bar .thumb`, `.segmented-btn`, `.graph-weight-badge`, `.menu-item`
- `7px`: `.nav-button`, `.account-avatar`, `.icon-btn`, `.text-field`, `.text-area`, `.combo-box`
- `8px`: `.brand-mark`, `.account-trigger`, `.section-icon-box`, `.metric-box`, `.result-box`, `.btn`, `.segmented-box`, `.graph-canvas-pane`, `.gantt-track`, `.table-view`, `.landing-feature-card`, `.context-menu`, `.notice-box`
- `10px`: `.card`, `.upload-dropzone`, `.engine-card`
- `12px`: `.modal-card`, `.hero-showcase-frame`
- `14px`: inline style trong `account.fxml` (`accountLargeAvatar`)
- `16px`: `.landing-clean-card`
- `22px`: `.graph-node` (tròn đường kính 44px)
- `999px`: `.badge`, `.path-chip`, `.algorithm-pill`, `.hero-status-badge`
- **Nhận định:** Tồn tại sự phân mảnh radius (6, 7, 8, 10, 12, 14, 16, 22, 999). Cần chuẩn hóa theo thang Soft Profile: `r-xs: 4`, `r-sm: 6`, `r-md: 8`, `r-lg: 12`, `r-xl: 16`, `r-full: pill`.

#### C. Shadows & Gradients phát hiện
- `.segmented-btn:selected`: `dropshadow(gaussian, rgba(0,0,0,0.08), 3, 0, 0, 1)`
- `.modal-overlay-solid .modal-card`: `dropshadow(gaussian, rgba(0,0,0,0.12), 32, 0, 0, 10)`
- `.modal-card`: `dropshadow(gaussian, rgba(0,0,0,0.18), 24, 0, 0, 8)`
- `.context-menu`: `dropshadow(gaussian, rgba(0,0,0,0.14), 16, 0, 0, 4)`
- `.hero-showcase-frame`: `dropshadow(gaussian, rgba(0, 0, 0, 0.25), 24, 0, 0, 6)`
- `.engine-card:hover`: `dropshadow(gaussian, rgba(0, 0, 0, 0.08), 16, 0, 0, 4)`
- `.landing-clean-card`: `dropshadow(gaussian, rgba(0, 0, 0, 0.4), 32, 0, 0, 8)`
- Trong mã Java: `LandingController.java:47` chứa `new DropShadow(24, 0, 8, Color.rgb(0, 0, 0, 0.35))`
- Không phát hiện linear-gradient trang trí (Đạt tiêu chuẩn cấm gradient trang trí).
- Không phát hiện CSS Glassmorphism/blur (Đạt tiêu chuẩn cấm blur).

#### D. Selector Structure sâu & Override
- `.scroll-pane > .viewport`
- `.scroll-bar:vertical, .scroll-bar:horizontal`
- `.table-view .column-header .label`
- `.table-view .table-row-cell:selected`
- `.result-box.accent .result-box-val` (chồng class biến thể)
- `.brand-mark .icon-svg` (ràng buộc màu stroke con)
- `.nav-button-active .icon-svg` (ràng buộc màu stroke con)
- `.btn-primary .icon-svg` (ràng buộc stroke trắng)

#### E. State Coverage (Tình trạng trạng thái tương tác)
- `:hover`: Đã có trên `.btn`, `.btn-primary`, `.nav-button`, `.account-trigger`, `.icon-btn`, `.upload-dropzone`, `.table-row-cell`, `.landing-feature-card`, `.engine-card`, `.algorithm-pill`.
- `:pressed` / `:armed`: **HOÀN TOÀN THIẾU** trên hầu hết các Button trong `app.css`. Nhấn chuột không có phản hồi thị giác `derive(nền, -8%)`.
- `:focused`: Chỉ có trên `.text-field:focused`, `.text-area:focused`, `.combo-box:focused` và `.menu-item:focused`. Các Button (`.btn`, `.btn-primary`, `.nav-button`) **chưa có focus ring tùy biến**; vẫn bị phụ thuộc vào focus mặc định của JavaFX Modena hoặc viền mờ.
- `:disabled`: **THIẾU** định nghĩa chuẩn `-fx-opacity: 0.4;` cho toàn bộ button system.
- `cursor: hand`: Đang bị gán bừa bãi cho Button, dropzone, card, segmented button, account trigger. Vi phạm nguyên tắc desktop Apple HIG (chỉ link và drag divider mới đổi cursor).

### 4.2. Đánh giá Selector: Giữ / Migrate / Deprecate / Dead

| Selector | File | Trạng thái đề xuất | Lý do kỹ thuật |
|---|---|---|---|
| `.root` | `variables.css` | MIGRATE | Chuyển font stack sang Inter đóng gói + fallback hệ thống chuẩn |
| `.mono-font` | `variables.css` | KEEP | Chuẩn cho code, JSON payload, metrics kỹ thuật |
| `.sidebar`, `.topbar` | `app.css` | MIGRATE | Tách sang `layout.css` |
| `.btn`, `.btn-primary`, `.icon-btn` | `app.css` | MIGRATE | Tách sang `components.css`, bổ sung đủ 5 trạng thái (hover, pressed, focused, disabled) |
| `.segmented-box`, `.segmented-btn` | `app.css` | MIGRATE | Tách sang `components.css`, chuẩn hóa bo góc đồng tâm Soft Profile |
| `.text-field`, `.text-area`, `.combo-box` | `app.css` | MIGRATE | Tách sang `components.css`, chuẩn hóa chiều cao Standard (32px), Compact (28px) |
| `.table-view`, `.column-header`, `.table-row-cell` | `app.css` | MIGRATE | Tách sang `components.css`, bo góc dòng chọn thụt lề `-fx-background-insets: 1 8;` |
| `.card`, `.result-box`, `.metric-box` | `app.css` | MIGRATE | Chuẩn hóa tonal hierarchy: `bg-base` -> `bg-surface` -> `bg-raised` |
| `.modal-overlay`, `.modal-card`, `.modal-head`, `.modal-body` | `app.css` | MIGRATE | Chuẩn hóa elevation, shadow đơn lớp, radius `r-xl` (16px) |
| `.graph-*` (`graph-edge`, `graph-node`, `graph-canvas-pane`) | `app.css` | MIGRATE | Đưa biến màu canvas/node/edge vào lookup token của theme |
| `.gantt-*` (`gantt-block-*`, `gantt-track`, `gantt-times`) | `app.css` | MIGRATE | Chuyển các màu khối Gantt cứng (`#ececf1`, `#dceaf6`...) sang semantic token |
| `.hero-showcase-*` (lines 748-813) | `app.css` | DEPRECATE / DEAD | Class phục vụ terminal hero card từ bản prototype cũ, không còn FXML nào dùng (Landing hiện chỉ dùng `landing-clean-card` / Image) |
| `.engine-card`, `.engine-bullet-item` (lines 826-843) | `app.css` | DEPRECATE / DEAD | Class từ prototype HTML cũ, không có fx:id hay class nào trong 11 FXML đang tham chiếu |
| `.landing-lead-card`, `.landing-step-card`, `.step-number` | `app.css` | DEPRECATE / DEAD | Không có trong `landing.fxml` hiện tại |
| `.status-dot`, `.status-text` | `app.css` | MIGRATE | Tách sang `components.css` |

---

## 5. THEME MANAGER & THEME ARCHITECTURE AUDIT

### 5.1. Cơ chế ThemeManager hiện tại (`ThemeManager.java`)
```java
currentScene.getStylesheets().clear();
String variablesCss = .../variables.css;
String appCss = .../app.css;

currentScene.getStylesheets().add(variablesCss);
if ("dark".equalsIgnoreCase(theme)) {
    currentScene.getStylesheets().add(darkCss);
} else {
    currentScene.getStylesheets().add(lightCss);
}
currentScene.getStylesheets().add(appCss);
```

### 5.2. Nhận định rủi ro kiến trúc Theme hiện tại
1. **Thứ tự nạp Stylesheet (Load Order):**
   - Thứ tự: `variables.css` -> `theme-dark.css` / `theme-light.css` -> `app.css`.
   - Vấn đề: `app.css` được nạp sau cùng. Do đó, nếu `app.css` định nghĩa lại bất kỳ property nào với selector có cùng độ đặc hiệu (specificity), nó sẽ ghi đè giá trị token của theme!
2. **Cơ chế chuyển theme bằng cách thay thế Stylesheet thay vì Root Class:**
   - Hiện tại ThemeManager hoán đổi file CSS trên `Scene.getStylesheets()`.
   - Trong JavaFX, việc gọi `clear()` và nạp lại stylesheet kích hoạt recalculate CSS toàn bộ scene graph, dễ gây chớp giật (FOUC).
   - Theo đặc tả UI/UX v2: Kiến trúc chuẩn là nạp một bộ stylesheet thống nhất, và chuyển Light/Dark thông qua CSS class trên `.root` (hoặc nạp theme tokens + override class `.theme-light`).
3. **Cơ chế Soft Profile:**
   - Chưa có class `.profile-soft` trên root.

### 5.3. Khả năng Migrate sang Kiến trúc 5 Tầng Mới
Có thể hoàn toàn migrate sang cấu trúc:
1. `theme.css` (Base theme tokens: dark mode mặc định, typography, reset Modena focus ring)
2. `theme-light.css` (Chỉ ghi đè các lookup token khi root có `.theme-light`)
3. `theme-dark.css` (Token dark mode chuẩn hóa)
4. `components.css` (Các component tái sử dụng: Button, Segmented, Input, Card, Table, Modal...)
5. `layout.css` (Sidebar, Topbar, Content workspace, Inset padding)

**Bằng chứng an toàn runtime:**
- `ThemeManager.applyTheme(String)` chỉ thao tác trên danh sách `currentScene.getStylesheets()`.
- Việc thay đổi danh sách file nạp trong `ThemeManager` mà vẫn giữ nguyên các tên style class (`.btn`, `.card`, `.sidebar`...) sẽ không làm gãy Controller hay bất kỳ logic Java nào!

---

## 6. LAYOUT & RESPONSIVENESS AUDIT

### 6.1. Bảng đánh giá các vấn đề Layout hiện tại

| Màn hình / Khu vực | Hiện trạng layout | Vấn đề phát hiện | Rủi ro dưới 960×600 | Hướng xử lý theo UI/UX Spec v2 |
|---|---|---|---|---|
| **Main Shell: Sidebar** | `VBox` cố định `prefWidth=256`, `minWidth=256`, `maxWidth=256` | Khi cửa sổ co lại, sidebar không tự thu gọn. Toggle dựa vào code thủ công | Dưới 960px, sidebar chiếm gần 1/3 bề ngang | Tự động collapse sidebar thành icon bar khi width < 1024px; hỗ trợ shortcut Ctrl+B |
| **Main Shell: Center Host** | `ScrollPane` bọc `StackPane fx:id="contentArea"` | Đặt ScrollPane ở vỏ ngoài cùng khiến nội dung bên trong khó dùng 100% viewport height | Gây thanh cuộn dọc kép nếu trang con có ScrollPane | Giữ ScrollPane ngoài cho các trang dài (Overview, Datasets, Account); với Graph/CPU cho phép fit height |
| **Main Shell: Modal Overlay** | `StackPane` với `StackPane modalCardContainer` | Không có giới hạn maxHeight/maxWidth theo tỷ lệ cửa sổ | Khi màn hình nhỏ, modal bị cắt góc nếu không cuộn được | Đặt `maxHeight` co giãn, `r-xl` 16px, shadow mềm |
| **Login Window** | `ScrollPane` bọc `VBox` căn giữa | Cửa sổ nhỏ (560×720). Nếu user co lại dưới 600px height, nội dung cuộn bình thường | An toàn, nhưng padding 40px quá dày | Giảm padding dọc thành 24px khi chiều cao eo hẹp |
| **Graph Workspace** | `ScrollPane` bọc `StackPane` (minWidth: 1180, minHeight: 620) | Hard-code kích thước 1180×620. Trên màn hình 960px xuất hiện thanh cuộn ngang lớn | Vỡ bố cục ngang trên màn hình nhỏ | Giữ minWidth hợp lý cho GraphCanvas, hỗ trợ panning/zoom hoặc responsive layout |
| **Graph: Form tham số** | `GridPane` (40% / 60%) chia cột | Bố cục co giãn tốt theo % | An toàn | Giữ nguyên cấu trúc %, chỉnh padding & gap |
| **CPU: Gantt Chart** | `GanttChartPane` nhúng trong `StackPane` | Chiều rộng block Gantt bind theo `track.widthProperty()`. Có `minWidth=48` | Khi có quá nhiều tiến trình (makespan lớn), tổng minWidth vượt quá chiều rộng track | Cho phép Gantt track cuộn ngang nếu số tiến trình > 10 |
| **CPU: Bảng kết quả** | `TableView` với `CONSTRAINED_RESIZE_POLICY` | Đặt cố định `prefHeight="220"`, `fixedCellSize="36"` | Bảng không tận dụng được không gian trống bên dưới nếu người dùng phóng to cửa sổ | Sử dụng `VBox.vgrow="ALWAYS"` cho bảng |
| **Account Center** | `GridPane` (45% / 55%) | Co giãn ổn định | Khá tốt | Giữ nguyên |

---

## 7. CUSTOM COMPONENT AUDIT

Có đúng **2 custom visual component** trong codebase kế thừa JavaFX node:

### 7.1. `GraphCanvas` (`src/main/java/com/algorithmstudio/component/GraphCanvas.java`)
- **Kế thừa:** `javafx.scene.layout.Pane`
- **Lý do tồn tại:** Vẽ trực quan đồ thị các đỉnh (Node), cạnh (Line), trọng số (Weight Badge Pill) và highlight đường đi ngắn nhất (Path Highlighting). Cung cấp hàm `captureImage()` để xuất PNG.
- **Đánh giá giữ lại:** **BẮT BUỘC GIỮ LẠI 100%**. Đây là tính năng cốt lõi của môn học và đồ án.
- **Presentation concern cần token hóa trong đợt Redesign:**
  - Tọa độ đỉnh `NODE_POSITIONS` hiện hard-code trên diện tích 1180×620.
  - Màu nền canvas (`-fx-graph-canvas-bg`), màu cạnh mặc định (`graph-edge`), màu cạnh kết quả (`graph-edge-path`), màu nút (`graph-node`), màu nút đích (`graph-node-path`) cần đồng bộ hoàn toàn với palette token của `theme.css`.
- **Logic cấm rewrite:**
  - Thuật toán duyệt danh sách `edges`, `nodes`, `path` trong `renderGraph(GraphResponse)`.
  - Cơ chế chụp `this.snapshot(...)` trong `captureImage()`.

### 7.2. `GanttChartPane` (`src/main/java/com/algorithmstudio/component/GanttChartPane.java`)
- **Kế thừa:** `javafx.scene.layout.VBox`
- **Lý do tồn tại:** Tạo timeline trục thời gian và các khối thực thi CPU theo tỷ lệ thời lượng (`weight = duration / makespan`) tương ứng với từng tiến trình và trạng thái IDLE.
- **Đánh giá giữ lại:** **BẮT BUỘC GIỮ LẠI 100%**.
- **Presentation concern cần token hóa:**
  - Màu nền các khối: `gantt-block-idle`, `gantt-block-a`, `gantt-block-b`, `gantt-block-c`, `gantt-block-d`. Hiện tại gán màu cứng trong `app.css` (`#ececf1`, `#dceaf6`...). Cần chuyển sang các biến semantic token (`-color-gantt-idle`, `-color-gantt-p1`...).
  - Chiều cao track: 88px/96px nên điều chỉnh linh hoạt theo density mode.
- **Logic cấm rewrite:**
  - Logic tính `makespan` và tập điểm thời gian `TreeSet<Integer> timePoints`.
  - Binding tỷ lệ độ rộng: `block.prefWidthProperty().bind(track.widthProperty().multiply(weight))`.

---

## 8. BASELINE SCREENSHOT REPORT

Tất cả 10 ảnh baseline đại diện cho trạng thái ban đầu của ứng dụng đã được chụp tự động và lưu trữ tại thư mục:  
`docs/ui/screenshots/baseline/`

| STT | File Screenshot | Màn hình ghi nhận | Trạng thái hiển thị |
|---|---|---|---|
| 1 | `01_login.png` | Cửa sổ Đăng nhập độc lập | Form login với tài khoản demo điền sẵn, card bo 12px |
| 2 | `02_landing.png` | Tab "Bắt đầu" (Landing) | Artwork đồ thị căn giữa responsive với drop shadow |
| 3 | `03_overview.png` | Dashboard Tổng quan | 3 metric boxes top, 2 card Đồ thị & CPU, chip kết quả |
| 4 | `04_graph_top.png` | Đồ thị: Phần trên | Form tham số, dropzone tải file, textarea JSON |
| 5 | `05_graph_visualization.png` | Đồ thị: Canvas & Kết quả | Canvas 12 đỉnh nối cạnh, highlight đường đi A->L, bảng kết quả |
| 6 | `06_cpu.png` | Lập lịch CPU | Segmented button chọn thuật toán, Gantt timeline, bảng TableView |
| 7 | `07_datasets.png` | Kho dữ liệu mẫu | 2 card danh sách dataset đồ thị và CPU |
| 8 | `08_account.png` | Quản lý tài khoản | Thông tin User demo, avatar tròn, 3 action card |
| 9 | `09_update_modal.png` | Modal Cập nhật thông tin | Popup cập nhật thông tin người dùng với backdrop overlay |
| 10 | `10_api_modal.png` | Modal API Contract | Popup hiển thị JSON request/response hợp đồng mạng |

---

## 9. BUILD VERIFICATION REPORT

### 9.1. Lệnh thực hiện
- `.\mvn.cmd clean compile`
- `.\mvn.cmd test`

### 9.2. Kết quả kiểm tra
- **`clean compile`:** `BUILD SUCCESS` (Tổng thời gian: 3.326 s, biên dịch 29 file nguồn Java với target 17, copy 17 resources).
- **`test`:** `BUILD SUCCESS` (Không có test suite hỏng, không có lỗi cấu hình).
- **Trạng thái:** Mã nguồn hoàn toàn nguyên vẹn, tuân thủ 100% nguyên tắc không sửa đổi business logic hay DTO.
