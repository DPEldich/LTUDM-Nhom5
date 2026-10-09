> **Tài liệu lịch sử trước backend remote.** Các nhận định về mock/local engine, lệnh chạy root và số test cũ không mô tả phiên bản hiện hành. Đọc [bàn giao backend hiện hành](../backend/BACKEND_HANDOFF.md) và [runbook local](../backend/LOCAL_RUNBOOK.md) trước; các contract GUI trong tài liệu này chỉ áp dụng khi không mâu thuẫn với contract hiện hành.

# 04: Navigation & App State

## 1. AppState Singleton (`AppState.java`)
The application relies entirely on `com.algorithmstudio.util.AppState` for global state.
- **Is Logged In?**: Determined by `AppState.getInstance().isLoggedIn()` (returns true if `currentUser != null`).
- **Current View**: `currentView` String.
- **Theme**: `"light"` or `"dark"`.
- **Sidebar State**: `sidebarCollapsed` boolean.

**Listeners**:
Controllers subscribe to state changes via:
- `addUserListener()`
- `addNavigationListener()`
- `addThemeListener()`
- `addSidebarListener()`

## 2. Navigation Routing (`MainController.java`)
All main shell navigation routes through `MainController.showView(String viewId)`.

**Valid Route Keys:**
- `landing`
- `overview` (Default view after successful login)
- `graph`
- `cpu`
- `datasets`
- `account`

**View Caching:**
`MainController` maintains a `Map<String, Node> viewCache` and `Map<String, Object> controllerCache`. 
- **Rule**: Views are lazy-loaded on first access and cached for the duration of the session. Navigating between Graph and CPU preserves their state automatically because the exact `Node` is kept in memory.

## 3. Sidebar Responsive Behavior
- **Default Desktop (>=1080px)**: Expanded (248px width).
- **Compact Viewport (<1080px)**: Auto-collapses to Icon Rail (56px width) based on `Scene.widthProperty` listener.
- **Manual Toggle**: User can trigger `Ctrl+B` or click the toggle button, overriding the auto-collapse.

## 4. Modal System
Modals are loaded inside `MainController` using a Z-indexed `modalOverlay` (StackPane) on top of the main content.
- Support `auth_modal.fxml`, `update_modal.fxml`, `api_modal.fxml`.
- Click-outside and `ESC` to close ONLY if the user is authenticated.

## 5. Navigation Flow Map
```text
App Start
 ├─ Not Logged In ──> showLoginView() [login.fxml]
 │                     │ (Success)
 │                     └─> App.showMainView()
 │
 └─ Logged In ──────> showMainView() [main.fxml]
                       └─ showView("overview") [overview.fxml]
```

## Graph overlay lifecycle — SIM-GRAPH

Navigation and user listeners are dispatched through `List.copyOf`, so constructing a Graph view during navigation cannot mutate the active iteration. Owners retain listener references and remove them on permanent disposal. Opening another overlay, navigation or hiding closes Graph replay; ordinary close allows cached reuse. Window close, logout and shell detachment invoke idempotent permanent disposal, stopping replay and shutting down Graph workers. Applying advanced input cancels old main work before committing and running the new payload. Popup replay preserves the committed input, query and main result.

## Navigation follow-up — NAV-RESP-01 (2026-10-07)

Visited workspace views remain attached to contentArea and are hidden/unmanaged when inactive. This avoids scene reattachment and repeated CSS/skin initialization on navigation. Only one view is visible/managed. The small passive Datasets view is prepared with the shell; Graph/CPU remain lazy. Navigation still cancels pending calculations and closes simulation. CPU now removes its owned scene/window/navigation listeners and shuts down all three executors on permanent shell disposal. See [review](../ui/input/NAV_RESP_01_REVIEW.md).

## Auth/workspace scene transition — AUTH-TRANSITION-01

App.enterWorkspace()/logout() use AppSceneTransition; initial startup remains direct. Each App Scene carries its controller in userData for explicit disposal on replacement. A snapshot fade leads into a theme-aware brand bridge, then wrapped destination content is revealed and enabled. Hidden windows cancel animations and queued loads; only one transition runs. See [review](../ui/input/AUTH_TRANSITION_01_REVIEW.md).
