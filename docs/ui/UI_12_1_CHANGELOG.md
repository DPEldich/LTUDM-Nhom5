# UI-12.1 — Visual Corrections Before Final Cleanup

## Overview
- **Phase**: UI-12.1 (Pre-UI-13 Corrective Visual Pass)
- **Role**: Senior JavaFX Visual QA Lead + Design Systems Reviewer
- **Objective**: Address 4 concrete UX/visual layout deficiencies identified via manual runtime inspection before starting UI-13 Final Cleanup:
  1. Redesign Left Navigation to a single modern sidebar.
  2. Widen CPU Scheduling Inspector and prevent segmented control label truncation.
  3. Reorganize Account screen into a responsive 2-column composition and clean user-facing copy.
  4. Standardize outline vector icon system (Lucide outline family via `IconHelper.java`, no new dependencies).
  5. Multi-resolution application window icon integration.

---

## 1. Left Navigation — Single Modern Sidebar Redesign
- **Previous 2-Tier Architecture**: 52px Activity Rail + 230px Contextual Sidebar created visual fragmentation, heavy borders, tool-like visual clutter, and redundant icons next to labels.
- **New Single Unified Sidebar**:
  - **Desktop (>= 1080px)**:
    - Width: 248px.
    - Hierarchy:
      1. Brand / App Identity at top: 32x32 rounded icon container (`-color-accent-fill`) + "Thuật toán Studio" / "VISUAL ANALYTICS".
      2. Section Caption: "KHÔNG GIAN LÀM VIỆC" (11px, bold, muted).
      3. Navigation rows (38–42px height, 13px label, 18px Lucide icon): Bắt đầu, Tổng quan, Đường đi ngắn nhất, Lập lịch CPU, Bộ dữ liệu.
      4. Section Caption: "CÁ NHÂN" (11px, bold, muted).
      5. Navigation row: Tài khoản.
      6. Bottom Fixed Profile Row: User avatar circle with initials, Display Name ("Tài khoản Demo"), Role ("User workspace"), and dropdown chevron.
    - Selected row styling: Rounded 8px tonal surface (`-fx-color-accent-soft`), accent text (`-color-accent-fg`), bold font weight. **Removed thick 3px left indicator and strong border**.
  - **Compact (< 1080px or `Ctrl+B`)**:
    - Automatically collapses into a single 56px icon-only rail.
    - Labels cleanly hidden without text truncation ellipsis; `ContentDisplay.GRAPHIC_ONLY`.
    - Icons centered (18px) with native `Tooltip` and `accessibleText` preserved.
    - Active route state clearly highlighted with rounded 8px tonal background.
    - No dual-rail/second sidebar simultaneously.
  - **Preserved Contracts**:
    - Route keys: `landing`, `overview`, `graph`, `cpu`, `datasets`, `account`.
    - `Ctrl+B` keyboard shortcut and responsive breakpoint monitoring.
    - Account context menu popup.

---

## 2. CPU Workspace — Widened Inspector & Un-truncated Controls
- **Inspector Sizing**:
  - Preferred width: 352px (min 310px compact, max 376px wide desktop).
  - Internal horizontal padding: 16px.
  - Field spacing: 6px between label and control, 14px between section blocks.
- **Algorithm Segmented Control**:
  - Sizing: 32px height constraint.
  - Equal-width columns (4 columns at 25% each = ~80px width per button).
  - All labels (`FCFS`, `SJF`, `Priority`, `RR`) render 100% full text without truncation.
- **JSON Input Editor**:
  - Visual height: increased to 160px (`prefRowCount="8"`, `prefHeight="160"`, `minHeight="120"`).
  - Full inspector width with monospace font and comfortable internal padding.
- **Preserved Logic**:
  - `CpuController` algorithm execution, Gantt timeline rendering, quantum/priority conditional toggling, DTO processing, and CSV export.

---

## 3. Account — Responsive 2-Column Composition & Copy Cleanup
- **Layout Architecture**:
  - Workspace width: max width 1120px, centered horizontally within the workspace to eliminate wide-screen empty void.
  - **Desktop (>= 1180px)**:
    - 2-Column composition (gap: 24px):
      - Left column (~60% width): Profile / Identity card, large avatar ("TD"), "Chỉnh sửa hồ sơ" button, factual fields (username, full name, gender, DOB).
      - Right column (~40% width, prefWidth 460px): Session & Security card (session type, authentication state, "Đăng xuất" danger button) + System Notice callout box.
  - **Compact (< 1180px / 960x600)**:
    - Responsive listener automatically switches to a stacked vertical flow without horizontal scrolling.
- **Copy Cleanup**:
  - Replaced implementation leak `"Đang hoạt động (AppState)"` with clean user-facing `"Đang hoạt động"`.
  - Replaced `"Client Session (Cục bộ)"` with `"Phiên cục bộ trên thiết bị này"`.
  - Replaced `"Được quản lý thông qua AppState"` with `"Được quản lý trên phiên máy khách"`.
  - Zero invented features (no fake MFA, password reset, or cloud sync).

---

## 4. Icon System Standardized (Lucide Outline)
- All icons rendered via native JavaFX `SVGPath` in `IconHelper.java` (no third-party dependencies):
  - Sidebar icons: 18px.
  - Topbar & inline icons: 16px.
  - Mappings: `house`, `layout-dashboard`, `route`, `cpu`, `chart-no-axes-gantt`, `database`, `user-round`, `sun`, `moon`, `plug`, `log-out`, `pencil`, `play`, `download`, `rotate-ccw`.
  - Consistent outline stroke, semantic color tokens, and rounded caps/joins.

---

## 5. Application Window Icon
- Generated complete multi-resolution icon assets under `src/main/resources/com/algorithmstudio/images/`:
  - `app-icon-16.png`
  - `app-icon-32.png`
  - `app-icon-48.png`
  - `app-icon-64.png`
  - `app-icon-128.png`
  - `app-icon-256.png`
  - `app-icon.ico` (multi-resolution Windows icon for packaging)
- Configured in `App.java`: `loadAppIcons(primaryStage)` populates `stage.getIcons()` with all resolution tiers.

---

## 6. Verification & Screenshot Evidence
All 7 visual evidence screenshots captured and verified:
- [01_sidebar_light.png](file:///d:/AlgoVisual/docs/ui/screenshots/ui12_1/01_sidebar_light.png) — Single modern sidebar expanded (Light mode)
- [02_sidebar_dark.png](file:///d:/AlgoVisual/docs/ui/screenshots/ui12_1/02_sidebar_dark.png) — Single modern sidebar expanded (Dark mode)
- [03_sidebar_compact.png](file:///d:/AlgoVisual/docs/ui/screenshots/ui12_1/03_sidebar_compact.png) — Collapsed 56px icon rail with active state
- [04_cpu_input_light.png](file:///d:/AlgoVisual/docs/ui/screenshots/ui12_1/04_cpu_input_light.png) — CPU inspector (352px) with full labels: FCFS, SJF, Priority, RR (Light)
- [05_cpu_input_dark.png](file:///d:/AlgoVisual/docs/ui/screenshots/ui12_1/05_cpu_input_dark.png) — CPU inspector with full labels (Dark)
- [06_account_wide.png](file:///d:/AlgoVisual/docs/ui/screenshots/ui12_1/06_account_wide.png) — Balanced 2-column Account layout on wide screen (1440x900)
- [07_account_compact.png](file:///d:/AlgoVisual/docs/ui/screenshots/ui12_1/07_account_compact.png) — Stacked Account layout on compact screen (960x600)

## 7. Automated Test Suite
- `mvn clean compile test`: **BUILD SUCCESS**
- `Ui10SidebarBreakpointTest`: **100% PASS** (1050px auto-collapse, 1120px auto-expand, manual toggle override preserved, zero oscillation).
