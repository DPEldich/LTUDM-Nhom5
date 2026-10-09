> **Tài liệu lịch sử trước backend remote.** Các nhận định về mock/local engine, lệnh chạy root và số test cũ không mô tả phiên bản hiện hành. Đọc [bàn giao backend hiện hành](../backend/BACKEND_HANDOFF.md) và [runbook local](../backend/LOCAL_RUNBOOK.md) trước; các contract GUI trong tài liệu này chỉ áp dụng khi không mâu thuẫn với contract hiện hành.

# 01: System Architecture

## 1. High-Level Architecture Flow
The application uses a pure Desktop MVC pattern written in JavaFX.
- **Entry Point**: `App.java` extends `javafx.application.Application`.
- **View Layer**: `.fxml` files define structure, `.css` files define styles (no inline styles).
- **Controller Layer**: `.java` controllers bind to FXML components via `@FXML` and manage local view logic.
- **State Layer**: `AppState.java` serves as a global Singleton managing session data and publishing state changes to listeners.

## 2. Runtime Component Map
```text
App (Entry Point)
 ├─ Login Scene (login.fxml / LoginController)
 └─ Main Shell Scene (main.fxml / MainController)
     │
     ├─ Modal Overlay (Z-Index Top)
     │   ├─ auth_modal.fxml
     │   ├─ update_modal.fxml
     │   └─ api_modal.fxml
     │
     ├─ Sidebar (Navigation)
     │   └─ Drives AppState.navigateTo()
     │
     └─ Content Area (Dynamic StackPane cache)
         ├─ overview.fxml (OverviewController)
         ├─ graph.fxml (GraphController)
         ├─ cpu.fxml (CpuController)
         ├─ datasets.fxml (DatasetsController)
         └─ account.fxml (AccountController)
```

## 3. State Management (AppState.java)
- **Responsibility**: Global single source of truth for the current User, Navigation State, Theme, and Sidebar collapsed state.
- **Pattern**: Observer Pattern. Controllers register `Consumer` callbacks (`addNavigationListener`, `addUserListener`) to react to global changes rather than polling.

## 4. Theme & Styling Architecture
- **ThemeManager.java**: Replaces the `Scene` stylesheets atomically.
- **Cascade Strategy**:
  1. `theme.css` (Base tokens: radii, fonts, layout variables).
  2. `theme-light.css` / `theme-dark.css` (Active color mode).
  3. `components.css` (Buttons, fields, badges).
  4. `layout.css` (Sidebar, shell structures).
  5. `screens/*.css` (View-specific overrides).

## 5. Protected Boundaries
- **No Direct View Coupling**: Sibling controllers (e.g. `GraphController` and `CpuController`) do not reference each other. They communicate strictly via `AppState` or isolated models.
- **UI Code Separation**: `MainController` handles *shell* logic (sidebar toggle, modals). `GraphController` handles *graph* logic.

## Graph engine and replay — SIM-GRAPH (2026-10-07)

Graph now uses the local `GraphShortestPathEngine`, shared by ordinary solve and optional trace recording through `DemoAlgorithmAdapter`. `GraphSimulationSnapshot` captures committed input; immutable frames feed the pure-Java `GraphReplaySession`, separate from main results. `GraphSimulationModalController` owns worker/cancellation tokens and playback; `GraphReplayCanvas` and the main canvas share `GraphGeometryHelper`. No new dependency or backend is required. See [Graph contract](06_GRAPH_CONTRACT.md).
