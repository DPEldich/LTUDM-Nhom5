# Session Handoff — Algorithm Studio

## Current Status

### UI-00 → UI-12
COMPLETE + REVIEW PASS

### UI-12.1
IMPLEMENTATION COMPLETE — REVIEW PENDING

### UI-13
NOT STARTED (BLOCKED)

---

## What UI-12.1 Changed

### Sidebar
- Replaced two-tier rail/sidebar desktop layout with a single modern sidebar (248px desktop).
- Unified desktop sidebar: Brand identity, section captions (`KHÔNG GIAN LÀM VIỆC`, `CÁ NHÂN`), 8px rounded tonal surface active selection (no thick left border / no strong outline), fixed bottom profile row.
- Compact icon-only mode (56px) with centered 18px icons, clean tooltips, accessibleText.
- Route sync preserved (`landing`, `overview`, `graph`, `cpu`, `datasets`, `account`).
- `Ctrl+B` toggle shortcut and auto-collapse threshold preserved.

### CPU
- Widened inspector area to preferred 352px (min 310px compact, max 376px desktop).
- Algorithm segmented control: 32px height, 4 equal 25% columns; full `FCFS`, `SJF`, `Priority`, `RR` labels render without truncation.
- Larger JSON editor: Visual height 160px (`prefRowCount="8"`, `prefHeight="160"`, `minHeight="120"`), monospace font, comfortable padding.
- Scheduling behavior untouched (algorithms, Gantt, metrics, CSV export preserved).

### Account
- Wide responsive 2-column composition (max width 1120px centered) eliminating wide-screen empty void.
- Left column (~60%): Profile identity, large avatar, edit profile button, factual fields.
- Right column (~40%, 460px): Session state, logout button, local storage callout note box.
- Compact vertical composition: Automatically stacks vertically on < 1180px / 960x600.
- Truthful existing account information only; removed implementation leaks (`Đang hoạt động (AppState)` -> `Đang hoạt động`, `Client Session (Cục bộ)` -> `Phiên cục bộ trên thiết bị này`).

### Icons
- Lucide-style outline icon system bundled natively via `IconHelper.java` (`SVGPath`).
- 18px sidebar icons, 16px inline/topbar icons, consistent visual stroke weight and semantic colors.
- Zero external icon dependency (no Ikonli / ControlsFX).

### App Icon
- Multi-resolution application icon assets (`app-icon-16.png` through `app-icon-256.png` and `app-icon.ico`).
- JavaFX Stage icon registration in `App.java` via `loadAppIcons(primaryStage)`.

---

## Protected Contracts

Do not change during UI-12.1 review:
- Route keys (`landing`, `overview`, `graph`, `cpu`, `datasets`, `account`).
- `MainController` navigation semantics and view caching.
- `AppState` behavior and listeners.
- Graph shortest-path algorithms and canvas execution.
- CPU scheduling algorithms, quantum logic, Gantt rendering.
- Auth / session semantics and User model.
- Datasets store and loader behavior.
- Accessibility work from UI-11 (focus rings, tooltips, accessibleText, modal focus trap).
- Responsive behavior from UI-10 (breakpoints, viewport bounds 960x600 to 1920x1080).

---

## Build Baseline

- `.\mvn.cmd clean compile`:
  - **Result**: `[INFO] BUILD SUCCESS` (Total time: 2.871 s, 29 source files compiled, 0 errors).
- `.\mvn.cmd test`:
  - **Result**: `[INFO] BUILD SUCCESS` (Tests run: 0 failures, 0 errors; stress test `Ui10SidebarBreakpointTest` passed with 100% success).

---

## Review Pending

**Next mandatory action**:
Run UI-12.1 independent review using `REVIEW_UI_12_1.md`.

UI-13 must remain blocked until:
`UI-12.1 REVIEW: PASS — UI-13 MAY START`

---

## Minimal Bootstrap Files For Next Session

Next session should initially read only:
1. `docs/ui/SESSION_HANDOFF.md`
2. `docs/ui/CURRENT_UI_STATE.md`
3. `docs/ui/UI_DESIGN_SYSTEM.md`
4. `docs/ui/UI_12_1_CHANGELOG.md`
5. `REVIEW_UI_12_1.md`

Then only read changed UI-12.1 source files if review requires them:
- `src/main/resources/com/algorithmstudio/view/main.fxml`
- `src/main/java/com/algorithmstudio/controller/MainController.java`
- `src/main/resources/com/algorithmstudio/css/layout.css`
- `src/main/resources/com/algorithmstudio/view/cpu.fxml`
- `src/main/resources/com/algorithmstudio/css/screens/cpu.css`
- `src/main/resources/com/algorithmstudio/view/account.fxml`
- `src/main/resources/com/algorithmstudio/controller/AccountController.java`
- `src/main/resources/com/algorithmstudio/css/screens/account.css`
- `src/main/java/com/algorithmstudio/util/IconHelper.java`
- `src/main/java/com/algorithmstudio/App.java`

Do not rescan the whole repository.
