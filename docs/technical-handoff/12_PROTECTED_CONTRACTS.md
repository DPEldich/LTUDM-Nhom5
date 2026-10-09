> **Tài liệu lịch sử trước backend remote.** Các nhận định về mock/local engine, lệnh chạy root và số test cũ không mô tả phiên bản hiện hành. Đọc [bàn giao backend hiện hành](../backend/BACKEND_HANDOFF.md) và [runbook local](../backend/LOCAL_RUNBOOK.md) trước; các contract GUI trong tài liệu này chỉ áp dụng khi không mâu thuẫn với contract hiện hành.

# 12: Protected Contracts

The following architectural and behavioral decisions are deeply integrated into the application. Future AI sessions **MUST NOT** modify these unless explicitly instructed to do so by the user.

## 1. Local Simulation Semantics
- **Contract**: `DemoAlgorithmAdapter` simulates Server logic locally. Local auth validates against an in-memory `AppState.users` array.
- **Source**: `DemoAlgorithmAdapter.java`, `LoginController.java`
- **Why Protected**: The backend API does not exist yet. Altering this to require network calls will instantly break the application.
- **What task may change it**: Only tasks specifically titled "SOCKET_INTEGRATION" or "BACKEND_AUTH_INTEGRATION".

## 2. Global State & View Router
- **Contract**: `AppState` acts as the single source of truth for the `currentUser` and `currentView`. `MainController` handles view swapping via `showView(String viewId)`.
- **Source**: `AppState.java`, `MainController.java`
- **Why Protected**: Creating multiple JavaFX `Stage` windows or bypassing `MainController` for navigation will break view caching and modal behavior.
- **What task may change it**: Redesign of the primary window shell architecture.

## 3. UI-Only Ownership Boundary
- **Contract**: FXML controllers only handle UI bindings and event listeners. Business logic for parsing/scheduling/pathfinding belongs in the `service` or `model` layers. Visualizing graphics belongs purely in `GraphCanvas` or `GanttChartPane`.
- **Source**: `GraphController.java`, `CpuController.java`
- **Why Protected**: Prevents massive controller bloat and ensures visual components can be easily tested.

## 4. CSS Cascade Atomicity
- **Contract**: `ThemeManager.java` replaces the entire `Scene` stylesheet array on theme toggle.
- **Source**: `ThemeManager.java`
- **Why Protected**: Adding inline styles or appending random stylesheets will break dark mode transitions and ruin the visual hierarchy.
