# UI-05 Changelog — Landing & Overview Redesign

## 1. Overview
TASK UI-05 completely redesigns the two front-door screens of AlgoVisual / Algorithm Studio:
- `landing.fxml` (Welcome & Quick Action Workspace Portal)
- `overview.fxml` (System Readiness & Module Workspace Summary)

Both views are transformed from legacy web hero banners and cluttered BI "card walls" into refined, modern Apple-inspired desktop workspace views adhering strictly to *Clarity · Deference · Depth · Consistency · Softness · Reuse first*.

---

## 2. Files Changed & Created

### 2.1 New Files
- `src/main/resources/com/algorithmstudio/css/screens/home.css`:
  - Implements screen-level styling for workspace pages: `.workspace-page`, `.landing-artwork-card`, `.landing-artwork-frame`, `.landing-action-card`, `.landing-recent-card`, `.landing-empty-box`, `.overview-kpi-chip`, `.overview-card`, `.overview-metric-strip`, `.overview-metric-cell`, `.overview-chip`, `.activity-summary-table`, `.activity-table-header`, and `.activity-row-title`.
  - Strictly references design tokens from `theme.css` (`-color-bg-surface`, `-color-bg-base`, `-color-border`, `-color-separator`, `-color-fg-strong`, `-color-fg-muted`, etc.) with zero hardcoded colors.
- `docs/ui/screenshots/ui05/`:
  - `01_landing_light.png`: Landing screen in light mode (1280×720).
  - `02_landing_dark.png`: Landing screen in dark mode (1280×720).
  - `03_overview_light.png`: Overview workspace summary in light mode (1280×720).
  - `04_overview_dark.png`: Overview workspace summary in dark mode (1280×720).
  - `05_compact_960.png`: Overview screen at compact desktop width (960×600).

### 2.2 Modified Files
- `src/main/resources/com/algorithmstudio/view/landing.fxml`:
  - Removed giant web hero banner and full-bleed image backgrounds.
  - Implemented 2-column desktop workspace: Left column houses module launchers and recent sessions empty state; Right column houses a de-emphasized system visualization accent card (280px width, <=30% viewport) containing `graph-hero.png`.
  - Added two primary quick launchers (`btnQuickGraph` with `.btn-primary`, `btnQuickCpu` with `.btn-secondary`).
  - Added clean empty state container (`.state-container.landing-empty-box`) with dataset shortcut (`btnOpenDatasets`).
  - Completely eliminated all inline `style=""` attributes (100% semantic CSS).
- `src/main/resources/com/algorithmstudio/view/overview.fxml`:
  - Eliminated the BI dashboard "card wall" of 8+ nested KPI metric boxes.
  - Implemented sleek top summary KPI chips (`.overview-kpi-chip`) showing problem counts, algorithm count, and client-server architecture model.
  - Reorganized module summaries into 2 high-clarity workspace cards (Graph Analysis and CPU Scheduling).
  - Replaced nested cards with unified horizontal `.overview-metric-strip` elements using vertical separators, displaying all authentic metric values cleanly.
  - Redesigned system readiness section into an `.activity-summary-table` utilizing `.list-row` semantics and status badges.
  - Completely eliminated all inline `style=""` attributes (100% semantic CSS).
- `src/main/java/com/algorithmstudio/controller/LandingController.java`:
  - Added `@FXML` bindings and action handlers for `btnQuickGraph` (`-> "graph"`), `btnQuickCpu` (`-> "cpu"`), and `btnOpenDatasets` (`-> "datasets"`).
  - Added safe icon setup and asset loading checks without touching business logic.
- `src/main/java/com/algorithmstudio/controller/OverviewController.java`:
  - Refactored bindings for top KPI chips, module card icons, status badges, and engine status rows (`iconEngineGraph`, `iconEngineCpu`, `iconEngineDatasets`).
  - Bound module action buttons (`btnOpenGraph` and `btnOpenCpu`) to navigate to `"graph"` and `"cpu"` respectively via `AppState.getInstance().navigateTo()`.
- `src/main/java/com/algorithmstudio/util/ThemeManager.java`:
  - Registered `home.css` in Layer 5 (Screen-specific stylesheets) of the stylesheet pipeline.
- `docs/ui/UI_DESIGN_SYSTEM.md`:
  - Added Section 17 ("Landing & Overview Workspace Patterns").

---

## 3. Structural Comparison: Legacy vs UI-05 Redesign

| Feature | Legacy Landing & Overview | UI-05 Redesigned Workspace |
|:---|:---|:---|
| **Landing Hierarchy** | Marketing/web hero banner with giant image occupying ~60% screen and multiple competing CTA buttons. | Refined desktop workspace portal: calm header, 2 parallel quick action cards, clean recent work container, and a compact 280px right-hand technical preview card (<=30% viewport). |
| **Landing Actions** | Multiple buttons without clear visual hierarchy. | Exactly 2 launcher actions: Graph Analysis (`.btn-primary`) and CPU Scheduling (`.btn-secondary`). |
| **Recent Sessions** | Missing or cluttered with placeholders. | Professional empty state (`.state-container`) with clear guidance and quick dataset link; zero fabricated data. |
| **Overview Layout** | BI dashboard card-wall with 8+ nested boxes and heavy borders. | 2 primary module cards with inline metric strips (`.overview-metric-strip`), top compact KPI chips, and a system readiness table. |
| **Metric Presentation** | Cards nested inside cards with large marketing numerals. | Flat inline key-value pairs (12px muted label + 13px bold value) separated by subtle vertical dividers. |
| **System Readiness** | Inconsistent status badges and bordered panels. | Clean `.activity-summary-table` with `.list-row` semantics, micro SVG icons, and high-contrast status badges. |
| **Inline Styles** | Several inline `style="..."` attributes scattered across FXML files. | Exactly 0 inline styles; 100% migrated to semantic classes in `home.css`. |
| **Navigation** | Disjointed event handling. | Standardized `AppState.getInstance().navigateTo(route)` maintaining full view-cache and shell navigation sync. |

---

## 4. Navigation Integrity & Route Verifications
Automated runtime harness (`Ui05HomeValidationRunner`) validated all quick action routes:
- `btnQuickGraph` on Landing -> routes to `"graph"` (verified)
- `btnQuickCpu` on Landing -> routes to `"cpu"` (verified)
- `btnOpenGraph` on Overview -> routes to `"graph"` (verified)
- `btnOpenCpu` on Overview -> routes to `"cpu"` (verified)
- `btnOpenDatasets` on Landing -> routes to `"datasets"` (verified)

All routes dispatch through `AppState.getInstance().navigateTo(route)`, ensuring the Activity Rail, Sidebar navigation items, and view cache in `MainController` remain perfectly synchronized.

---

## 5. Responsive Behavior
Verified across desktop form factors:
- **960×600 (Compact Desktop)**: No horizontal scrolling; cards scale fluidly with `HBox.hgrow="ALWAYS"`; metrics remain completely legible without overflow.
- **1280×720 (Standard HD)**: Optical balance is achieved with balanced whitespace and harmonious card proportions.
- **1440×900 & 1920×1080 (Wide Desktop)**: Content max-widths and responsive regions ensure layouts feel grounded and avoid stretching.

---

## 6. Theme & Color Token Conformance
Both light and dark themes were verified via runtime screenshots:
- **Light Theme**: Clean off-white surfaces (`-color-bg-surface`), gentle 1px separators, soft status tints (`-color-success-bg`, `-color-info-bg`), and deep legible typography (`-color-fg-strong`).
- **Dark Theme**: Low-glare dark surfaces, luminous high-contrast text, clear borders, and vibrant icon tints with zero dark/white leakages.

---

## 7. Static Audit Summary
- **Inline Styles**: 0 in `landing.fxml`, 0 in `overview.fxml`.
- **Hardcoded Coordinates**: 0 `layoutX`/`layoutY` in both FXML files.
- **Hardcoded Hex Colors**: 0 arbitrary hex codes; all styled via `home.css` and token variables.
- **Font Sizes**: Strictly standardized to 12px (caption/key), 13px (body/val), 14px (section), 20px (page title). 0 11px font sizes.
- **Cursors**: Hand cursors eliminated in favor of native desktop OS cursors.

---

## 8. Acceptance Criteria Verification

- [x] Landing no longer features giant hero layout
- [x] Overview no longer features card wall/BI dashboard feel
- [x] Quick actions are clear, distinct, and max 2 primary/secondary buttons
- [x] Zero fake recent data or fabricated analytics
- [x] Retained authentic calculation values without inventing unverified metrics
- [x] Graph and CPU navigation fully operational
- [x] Light and Dark modes render cleanly without white/black leaks
- [x] Responsive down to 960×600 compact desktop bounds
- [x] Zero inline visual styling in migrated FXML files
- [x] Build compiles cleanly (`mvn clean compile` PASS)
- [x] Tests PASS (`mvn test` PASS)
- [x] Runtime validation smoke PASS with automated headless harness
- [x] Design system documentation updated (`UI_DESIGN_SYSTEM.md` Section 17)
- [x] All 5 required screenshots generated in `docs/ui/screenshots/ui05/`
- [x] Zero business logic drift
