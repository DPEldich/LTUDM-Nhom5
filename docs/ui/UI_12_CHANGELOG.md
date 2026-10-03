# UI-12 CHANGELOG — Visual QA & Cross-Screen Polish

## 1. Overview
- **Task**: UI-12 — Visual QA & Cross-Screen Polish
- **Role**: Senior JavaFX Visual QA Lead + Design Systems Reviewer
- **Goal**: Perform comprehensive visual QA across the entire application, eliminate visual drift between screens, standardize spacing, typography hierarchy, radius scale, button density, alignment, Light/Dark parity, and generate the complete 14-screenshot visual evidence suite without altering business/algorithm logic or introducing external dependencies.

---

## 2. Files Modified & Created

### Created
1. `src/test/java/com/algorithmstudio/Ui12VisualQaValidationRunner.java`
   - Automated JavaFX visual QA harness executing all screen routes, capturing Light/Dark theme parity, dialog surfaces, and viewport bounds (960×600 compact and 1920×1080 Full HD).
2. `docs/ui/screenshots/ui12/` (14 snapshots generated):
   - `01_login_light.png` — Standalone authentication view in Light mode.
   - `02_shell_landing_light.png` — Main shell landing view in Light mode.
   - `03_overview_light.png` — Analytics overview and telemetry summary in Light mode.
   - `04_graph_light.png` — Graph shortest path analytical workspace in Light mode.
   - `05_cpu_light.png` — CPU scheduling analytical workspace in Light mode.
   - `06_datasets_light.png` — Datasets catalog and library view in Light mode.
   - `07_account_light.png` — Account settings view in Light mode.
   - `08_graph_dark.png` — Graph workspace in Dark mode.
   - `09_cpu_dark.png` — CPU scheduling workspace in Dark mode.
   - `10_account_dark.png` — Account settings in Dark mode.
   - `11_dialog_light.png` — Update Profile dialog surface in Light mode.
   - `12_dialog_dark.png` — Update Profile dialog surface in Dark mode.
   - `13_compact_960.png` — Main shell auto-collapsed at 960×600 minimum viewport.
   - `14_fullhd_1920.png` — Fluid workspace growth at 1920×1080 Full HD.
3. `docs/ui/UI_12_VISUAL_QA_MATRIX.md`
   - Comprehensive cross-screen visual matrix evaluating Spacing, Typography, Radius, Density, Alignment, Light/Dark parity, Findings, and Status.
4. `docs/ui/UI_12_CHANGELOG.md`
   - This document.

### Modified
1. `src/main/resources/com/algorithmstudio/css/screens/auth.css`
   - Added `.auth-container` class (`-fx-padding: 16px 12px; -fx-alignment: CENTER;`) to replace lingering inline padding.
2. `src/main/resources/com/algorithmstudio/view/login.fxml`
   - Replaced inline `style="-fx-padding: 16px 12px;"` with `styleClass="auth-container"`.
   - **Achieved 0 inline styles across all FXML files in the repository**.
3. `src/main/resources/com/algorithmstudio/view/cpu.fxml`
   - Harmonized header hierarchy: added eyebrow context tracker (`PHÂN TÍCH ĐIỀU PHỐI TIẾN TRÌNH`, `.caption, .mono-font`), standardized title to `.page-title` (20px bold), and standardized subtitle to `.subtitle` (13px muted).
4. `src/main/resources/com/algorithmstudio/css/components.css`
   - Added semantic typography classes (`.h1`, `.h2`, `.eyebrow`, `.subtitle`) directly into Layer 3 `components.css` so that screen views do not rely on legacy fallback stylesheets.
5. `docs/ui/UI_DESIGN_SYSTEM.md`
   - Added Section 24: Visual QA Standards & Cross-Screen Harmony.

---

## 3. Visual QA & Polish Results
- **Spacing Rhythm**: All page headers, split containers, card insets, and form rows conform to the 4 / 8 / 12 / 16 / 20 / 24 / 32px layout scale.
- **Typography Role Consistency**:
  - Eyebrow category tracker: 11px uppercase monospace (`.caption, .mono-font` or `.eyebrow`).
  - Page title: 20px bold (`.page-title`).
  - Subtitle: 13px muted (`.subtitle`).
  - Section titles: 14px semibold (`.section-title`).
  - Data / table numbers: 13px/14px bold with monospace alignment where numerical.
- **Radius Scale Consistency**:
  - 4px: Badges, tiny indicators.
  - 6px: Status pills, table selection cells.
  - 8px: Standard controls, buttons, text fields, rail icons, table frames.
  - 10px / 12px: Toolbars, KPI chips, surface cards, inspector panels.
  - 16px: Dialog surfaces, modal cards, standalone auth panels.
  - 999px: Search input pills, circular status dots.
- **Control Density**: Uniform 32px standard control height across all text inputs, buttons, dropdowns, and search fields.
- **Light / Dark Theme Parity**: Verified across all screens and dialogs. No white leaks, no black clipping, high contrast text and focus outlines.
- **Zero Inline Styles**: 100% declarative JavaFX CSS throughout the application.
