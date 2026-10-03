# UI-13.1 CHANGELOG — Final UX Polish

## Overview
- **Task**: TASK UI-13.1 — Final UX Polish
- **Role**: Senior JavaFX UI Architect + Desktop UX Polish Specialist
- **Scope**: Corrective UX refinements targeting navigation streamline, account trigger deduplication, stat chip proportioning, and desktop scrollbar elegance.
- **Protected Contracts**: 100% preserved (all routes, AppState, algorithms, models, and accessibility standards remain intact).

---

## Changes Implemented

### 1. Sidebar Streamline & Overview Default View
- **Removed "Bắt đầu" (`btnNavLanding`) from Sidebar**:
  - The left sidebar now cleanly lists the core workspaces and personal settings:
    1. `Tổng quan` (`overview`)
    2. `Đường đi ngắn nhất` (`graph`)
    3. `Lập lịch CPU` (`cpu`)
    4. `Bộ dữ liệu` (`datasets`)
    5. `Tài khoản` (`account`)
  - The top brand identity block (`Thuật toán Studio` / `VISUAL ANALYTICS`) is preserved.
- **Default Application Landing View**:
  - Successfully transitioned default initial view upon login/app start from `landing` to `overview`.
  - Overview serves as the immediate system dashboard and launchpad for the analytics engines.
  - The `landing` route remains fully intact internally for backward compatibility.
- **Active Navigation State**:
  - Active button style (`.nav-button-active`) and breadcrumbs accurately synchronize upon entry.

### 2. Stat Chips / Metric Pills Compact Refinement (Graph & CPU)
- **Problem Resolved**:
  - Previously, `.graph-kpi-chip` and `.cpu-kpi-chip` had excessive vertical padding and height, feeling bulky ("cục") and oversized relative to content.
- **Refinement**:
  - Reduced vertical padding from `6px 12px` to `3px 10px`.
  - Refined spacing to `6px` and border radius to `6px`.
  - Typography hierarchy tightened: label at `12px` regular (`-color-fg-muted`), value at `14px` bold (`-color-fg-strong`).
  - Vertically centered and aligned to content baseline.
  - Overall chip height reduced to a sleek ~28px footprint that fits the text naturally.
  - Applied consistently across `Đường đi ngắn nhất` (`graph.fxml` / `graph.css`) and `Lập lịch CPU` (`cpu.fxml` / `cpu.css`).

### 3. Desktop Hover/Focus-Revealed Scrollbar
- **Problem Resolved**:
  - Scrollbars were permanently visible at full contrast, creating visual weight on clean cards and editors.
- **Refinement in `app.css`**:
  - Default thumb opacity set to `0.12` (subtle, ultra-faint hint preserving scroll affordance without visual noise).
  - Scrollbar thumb opacity smoothly transitions to `0.65` when user hovers or focuses the scrollable container (`.scroll-pane`, `.text-area`, `.table-view`).
  - Active hover / drag on the thumb transitions to `1.0` with `-color-fg-muted`.
  - Reduced scrollbar track footprint to `8px` and eliminated clunky arrow buttons.
  - 100% valid JavaFX CSS without breaking scrolling dynamics.

### 4. Account Duplication Elimination
- **Problem Resolved**:
  - User account was displayed redundantly in both the topbar (top-right) and the bottom of the sidebar.
- **Refinement**:
  - Removed duplicate `accountTrigger` cluster from the topbar in `main.fxml` and `MainController.java`.
  - Top-right area now strictly hosts essential utility controls: `API contract` modal button and theme toggle (`Light/Dark`).
  - The single primary account access point is consolidated into the bottom sidebar account row (`sidebarAccountRow`).
  - Account context menu (`showAccountMenu()`) is cleanly anchored to `sidebarAccountRow`:
    - Pops upwards (`Side.TOP, 0, -8`) in standard expanded desktop mode.
    - Pops to the right (`Side.RIGHT, 8, -40`) in compact rail mode.
  - All account capabilities (Manage Account, My Datasets, Update Profile, Logout/Login) are fully accessible.
  - Removed dead topbar account selectors (`.account-name`, `.account-role`) from `layout.css`.

---

## Verification
- `.\mvn.cmd clean compile test`: **BUILD SUCCESS** (0 compile errors, 0 test failures).
- Runtime verification: Verified via `Ui12_2ValidationRunner` and `Ui09AccountValidationRunner`.
