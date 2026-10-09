> **Tài liệu lịch sử trước backend remote.** Các nhận định về mock/local engine, lệnh chạy root và số test cũ không mô tả phiên bản hiện hành. Đọc [bàn giao backend hiện hành](../backend/BACKEND_HANDOFF.md) và [runbook local](../backend/LOCAL_RUNBOOK.md) trước; các contract GUI trong tài liệu này chỉ áp dụng khi không mâu thuẫn với contract hiện hành.

# 02: Source Tree Map

The repository is structured as a standard Maven project. Below are the key directories and their semantic responsibilities.

```text
algo-visual/
 ├─ pom.xml                  (Dependencies: JavaFX, Gson; Build config)
 ├─ docs/                    (Documentation & Screenshots)
 │   └─ technical-handoff/   (This package)
 │
 ├─ src/main/java/com/algorithmstudio/
 │   ├─ App.java             (Entry point, Stage setup, Login vs Main routing)
 │   ├─ Launcher.java        (Maven execution shim to bypass module-path issues)
 │   │
 │   ├─ component/           (Custom JavaFX Nodes)
 │   │   ├─ GanttChartPane.java  (CPU visualization drawing surface)
 │   │   └─ GraphCanvas.java     (Shortest path nodes/edges drawing surface)
 │   │
 │   ├─ controller/          (FXML View Controllers)
 │   │   ├─ MainController.java    (Shell, Sidebar, Modals, View Router)
 │   │   ├─ LoginController.java   (Primary authentication window)
 │   │   ├─ AuthModalController.java (In-app auth modal)
 │   │   ├─ GraphController.java   (Shortest path workspace logic)
 │   │   ├─ CpuController.java     (Scheduling workspace logic)
 │   │   ├─ DatasetsController.java(Sample data listing)
 │   │   ├─ AccountController.java (User profile logic)
 │   │   ├─ OverviewController.java(Dashboard landing view)
 │   │   └─ ApiModalController.java/UpdateModalController.java (Dialogs)
 │   │
 │   ├─ model/               (Data structures / DTOs)
 │   │   ├─ User.java
 │   │   ├─ GraphRequest.java, GraphResponse.java
 │   │   ├─ CpuRequest.java, CpuResponse.java
 │   │   └─ ProcessTask.java, ProcessMetric.java, GanttSegment.java
 │   │
 │   ├─ service/             (Business logic & Integration)
 │   │   ├─ AlgorithmClient.java (Handles API/Local requests)
 │   │   └─ DemoAlgorithmAdapter.java (Local execution logic for Graph/CPU)
 │   │
 │   └─ util/                (Globals & Helpers)
 │       ├─ AppState.java    (Singleton observer state)
 │       ├─ ThemeManager.java(CSS application orchestrator)
 │       └─ IconHelper.java  (SVG path rendering)
 │
 ├─ src/main/resources/com/algorithmstudio/
 │   ├─ view/                (.fxml layout definitions mapped 1:1 to controllers)
 │   ├─ css/                 (Cascading stylesheets)
 │   │   ├─ theme.css, components.css, layout.css
 │   │   ├─ theme-light.css, theme-dark.css
 │   │   └─ screens/         (Isolated view styles)
 │   └─ images/              (Static assets)
 │
 └─ src/test/java/com/algorithmstudio/
     └─ *ValidationRunner.java (Robot/Visual snapshot generators. Not JUnit tests with assertions)
```
