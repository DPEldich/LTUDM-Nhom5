# UI-03 Changelog — Main Shell Redesign

## 1. Overview
TASK UI-03 transitions the application shell of AlgoVisual / Algorithm Studio from an oversized legacy monolithic sidebar to an Apple-inspired desktop architecture featuring a dedicated 52px Activity Rail, a collapsible 230px Contextual Sidebar with `Ctrl+B` shortcut, a compact 44px Topbar, an 8px inset Workspace Frame with 12px rounded corners, and a 26px bottom Status Bar.

---

## 2. Files Changed & Created

### 2.1 Modified Files
- `src/main/resources/com/algorithmstudio/css/layout.css`:
  - Added `.main-shell`, `.activity-rail`, `.rail-btn`, `.rail-btn-active`, `.rail-brand`.
  - Added `.shell-sidebar` (collapsible 230px contextual navigation panel).
  - Modernized `.topbar` to compact 44px height.
  - Implemented `.workspace-inset` and `.workspace-frame` with 12px background and border radius.
  - Added `.status-bar`, `.status-item`, `.status-dot`, `.status-text`.
- `src/main/resources/com/algorithmstudio/view/main.fxml`:
  - Redesigned root structure as a `StackPane` enclosing a multi-region `BorderPane` with persistent full-window `modalOverlay`.
  - Introduced 52px Activity Rail with icon-only buttons (`btnRailLanding`, `btnRailOverview`, `btnRailGraph`, `btnRailCpu`, `btnRailDatasets`, `btnRailAccount`).
  - Contextual sidebar hosts module section title and navigation button list.
  - Topbar hosts `btnSidebarToggle` (with Tooltip and `accessibleText`), breadcrumb, `btnApiContract`, `btnThemeToggle`, and `accountTrigger`.
  - Center hosts `.workspace-inset` with inner `.workspace-frame` containing `contentScrollPane` and `contentArea`.
  - Bottom hosts `.status-bar` with `serverStatusBox` (`serverStatusDot`, `serverStatusText`).
  - Added `<Tooltip>` and `accessibleText` to all shell icon-only buttons (resolving UI-02 review MINOR finding).
- `src/main/java/com/algorithmstudio/controller/MainController.java`:
  - Added `@FXML` fields and initialization for Activity Rail buttons.
  - Synchronized navigation active state across BOTH sidebar buttons (`.nav-button-active`) and Activity Rail buttons (`.rail-btn-active`).
  - Updated `toggleSidebar()` to cleanly collapse the contextual sidebar to 0 width (`visible=false; managed=false;`) while keeping the 52px Activity Rail permanently visible.
  - Added scene-level `KeyEvent.KEY_PRESSED` event filter for `Shortcut+B` (`Ctrl+B` / `Cmd+B`).
  - Implemented responsive width listener auto-collapsing the contextual sidebar below `1080px` with a manual toggle override guard (`userManualSidebarToggle`).
  - Adjusted `accountTrigger` popup menu to open downwards (`Side.BOTTOM`) beneath the Topbar.
- `docs/ui/UI_DESIGN_SYSTEM.md`:
  - Added Section 15 documenting the complete Main Shell Desktop Architecture.

### 2.2 Validation Artifacts Created
- `docs/ui/screenshots/ui03/01_shell_light_1440.png`: Standard 1440×900 Light theme shell.
- `docs/ui/screenshots/ui03/02_shell_dark_1440.png`: Standard 1440×900 Dark theme shell.
- `docs/ui/screenshots/ui03/03_shell_compact_960.png`: Minimum 960×600 compact desktop view.
- `docs/ui/screenshots/ui03/04_sidebar_collapsed.png`: Collapsed Contextual Sidebar with Activity Rail visible.
- `docs/ui/screenshots/ui03/05_modal_overlay.png`: Full-window modal overlay over redesigned shell.

---

## 3. Structural Comparison: Legacy vs UI-03 Redesign

| Aspect | Legacy Architecture (Pre-UI-03) | UI-03 Redesigned Desktop Shell |
|:---|:---|:---|
| **Shell Root** | `BorderPane` (left sidebar, center workspace, topbar inside center). | `StackPane` with `BorderPane` shell + full-coverage `modalOverlay`. |
| **Navigation** | Single monolithic 256px sidebar with labels only. | Dual-zone: 52px permanent **Activity Rail** + 230px **Contextual Sidebar**. |
| **Collapse Behavior** | Shrinks 256px to 72px textless buttons. | Contextual sidebar collapses completely (0px); Activity Rail remains 100% visible. |
| **Keyboard Shortcut** | None. | `Shortcut+B` (`Ctrl+B` / `Cmd+B`) registered at Scene level. |
| **Topbar** | 52px tall, mixed layout. | 44px compact bar with breadcrumb, global actions, and downward account menu. |
| **Workspace Frame** | Direct viewport flush with sidebar edges. | Soft Profile Inset: 8px margin, 12px rounded frame (`-color-bg-base`), zero clipping. |
| **Status Bar** | Inside sidebar footer. | Dedicated 26px bottom bar spanning full window width. |
| **Accessibility** | Missing tooltips on some icon buttons. | 100% of icon-only shell buttons declare `<Tooltip>` and `accessibleText`. |

---

## 4. Navigation & Behavioral Preservation
- **View Routing**: Tested all 6 routes (`landing`, `overview`, `graph`, `cpu`, `datasets`, `account`); view cache and controller cache function identically without memory leaks.
- **Theme Switching**: Toggling themes updates all shell regions (rail, sidebar, topbar, workspace frame, status bar, modal backdrop) in-place without rebuilding the Scene.
- **Authentication Guard**: Unauthenticated access displays `.modal-overlay-solid` covering the entire application shell, non-dismissible until login completes.
