# Current UI State — Algorithm Studio

**Current Status**: UI-12.1 IMPLEMENTATION COMPLETE — REVIEW PENDING  
**UI-12.1 Implementation**: PASS  
**Build / Test Baseline**: PASS (`.\mvn.cmd clean compile test` — 0 compile errors, 0 test failures)  
**Independent Review**: PENDING (NOT YET RUN)  
**UI-13 Status**: NOT STARTED / BLOCKED (must NOT start until UI-12.1 independent review passes)  

**Next Mandatory Action**: RUN UI-12.1 INDEPENDENT REVIEW (`REVIEW_UI_12_1.md`)  
**Gate Condition for UI-13**: After review PASS only: `UI-12.1 REVIEW: PASS — UI-13 MAY START`  

---

## Architecture Summary (Post UI-12.1 Visual Corrections)
- **Foundation**: Java 17 + OpenJFX 17.0.12.
- **Main Shell & Navigation (UI-12.1)**:
  - Single modern sidebar (248px desktop >= 1100px): Brand mark with "Thuật toán Studio", section captions (`KHÔNG GIAN LÀM VIỆC`, `CÁ NHÂN`), text-first navigation rows with 18px Lucide outline icons, 8px rounded tonal surface active state without thick left bar or heavy outlines, fixed bottom account/profile row with initials, name, and role.
  - Compact icon-only rail (56px width at < 1100px or `Ctrl+B`): Centered 18px icons, clean tooltips, accessibleText preserved, zero simultaneous dual-rail/sidebar clutter.
  - Route keys (`landing`, `overview`, `graph`, `cpu`, `datasets`, `account`) and `MainController` contracts 100% preserved.
- **CPU Scheduling Workspace (UI-12.1)**:
  - Widened inspector: Preferred 352px (min 310px compact, max 376px desktop).
  - 32px equal-width algorithm segmented control: `FCFS`, `SJF`, `Priority`, `RR` all render 100% full labels without truncation.
  - JSON input editor: Visual height expanded to 160px (`prefRowCount="8"`, `prefHeight="160"`, `minHeight="120"`). Monospace typography, comfortable internal padding.
  - Algorithm execution, quantum/priority logic, Gantt timeline, and CSV export strictly preserved.
- **Account Settings (UI-12.1)**:
  - Max width centered at 1120px within workspace, resolving wide desktop void.
  - Responsive 2-column composition on desktop (>= 1180px): Left column (~60%) Profile Identity & fields; Right column (~40%, 460px) Session & Security + callout note box.
  - Responsive stacked layout on compact viewports (< 1180px).
  - Clean user-facing copy: `Đang hoạt động`, `Phiên cục bộ trên thiết bị này`, `Được quản lý trên phiên máy khách`. Zero invented data.
- **Icon System (UI-12.1)**:
  - Standardized on Lucide outline system bundled directly via `IconHelper.java` (`SVGPath`).
  - Zero external icon dependencies.
- **Application Window Icon (UI-12.1)**:
  - Multi-resolution assets (16x16, 32x32, 48x48, 64x64, 128x128, 256x256) and `app-icon.ico`.
  - Registered to JavaFX Stage via `loadAppIcons(primaryStage)` in `App.java`.
- **Accessibility & Focus**:
  - Full keyboard walk, focus rings (`-color-focus`, 2px, 8px radius), 100% tooltip/accessibleText coverage, modal focus trap.
- **Theme Parity**:
  - Full Light and Dark mode parity across all screens and components.

---

## UI-12.1 Evidence Artifacts
1. `docs/ui/UI_12_1_CHANGELOG.md`
2. `docs/ui/screenshots/ui12_1/`:
   - `01_sidebar_light.png`
   - `02_sidebar_dark.png`
   - `03_sidebar_compact.png`
   - `04_cpu_input_light.png`
   - `05_cpu_input_dark.png`
   - `06_account_wide.png`
   - `07_account_compact.png`
