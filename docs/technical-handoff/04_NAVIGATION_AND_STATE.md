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
