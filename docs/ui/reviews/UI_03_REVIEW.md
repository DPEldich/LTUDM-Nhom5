# UI-03 REVIEW — Main Shell Redesign

## Verdict
**PASS — UI-04 MAY START**

---

## 1. Scope Discipline
- **Zero Child Screen Redesign**: The internal views (`landing`, `overview`, `graph`, `cpu`, `datasets`, `account`) have not been restructured or modified. Their internal cards, controls, and canvas nodes remain identical.
- **Zero Business Logic Modification**: `AlgorithmClient`, pathfinding algorithms, CPU scheduling algorithms, authentication logic, and dataset loaders remain completely untouched.
- **Zero Dependency Creep**: No external UI frameworks (AtlantaFX, ControlsFX, MaterialFX, Ikonli) were added. The project remains on standard Java 17 + OpenJFX 17.0.12.
- **Visualizer Intact**: `GraphCanvas` and `GanttChartPane` were not rewritten or touched.

---

## 2. Activity Rail Verification
- **Dimensions**: Strictly fixed at `52px` (`-fx-pref-width: 52px; -fx-min-width: 52px; -fx-max-width: 52px;`).
- **Module Items**: Houses vector SVG icons for Brand Mark, Bắt đầu (Home), Tổng quan, Đường đi ngắn nhất, Lập lịch CPU, Bộ dữ liệu, and Tài khoản (pinned to bottom via `Region VBox.vgrow="ALWAYS"`).
- **Selected State**: Uses `.rail-btn-active` with `-color-bg-control` tonal background and subtle 1px border. No saturated full-blue slabs.
- **Accessibility & Focus**:
  - 100% of rail buttons declare `<Tooltip>` and `accessibleText`.
  - Focused state renders a prominent 2px `-color-focus` ring with 8px corner radius.
  - Zero `-fx-cursor: hand;` declarations.
- **State Synchronization**: Strictly one active item at a time, synchronized with both the active route and the contextual sidebar.

---

## 3. Contextual Sidebar Verification
- **Role Separation**: Clear structural hierarchy between the 52px Activity Rail (global module switching) and the 230px Contextual Sidebar (current workspace context and labeled navigation list).
- **Dimensions**: Expanded width bounded to 230px (`prefWidth="230" maxWidth="230"`).
- **Collapse Mechanics**: Setting `collapsed=true` sets `visible=false`, `managed=false`, `prefWidth=0`, `maxWidth=0`. The sidebar is completely removed from layout calculations, allowing the center workspace to expand to 100% available width.
- **Borders & Spacing**: Clean 1px right border (`-color-separator`), 6px vertical spacing, standard token-based padding. No thick legacy borders.

---

## 4. Collapse Behavior & Shortcuts
- **Header Button**: `btnSidebarToggle` toggles sidebar state, dynamically swapping its icon between `panel-left-close` and `panel-left-open` with updated tooltips.
- **Keyboard Shortcut**: `Shortcut+B` (`Ctrl+B` on Windows/Linux, `Cmd+B` on macOS) is registered as a Scene-level event filter and fires reliably regardless of which control currently holds focus.
- **Responsive Auto-collapse**:
  - Automatically collapses the sidebar when window width drops below `1080px`.
  - Guarded by `userManualSidebarToggle`: If the user explicitly toggles the sidebar (via button or `Ctrl+B`), their manual intent is preserved and will not flap/oscillate on resize.
- **No Animation Lag**: Sidebar toggles instantly without janky Java animations or non-standard CSS transitions.

---

## 5. Top Bar Verification
- **Height**: Compact `44px` height (`minHeight="44" prefHeight="44"`).
- **Hierarchy & Deference**:
  - Left: Sidebar toggle button, vertical separator, breadcrumb label (`THUẬT TOÁN STUDIO / [Module]`), and current title.
  - Right: `btnApiContract`, `btnThemeToggle`, vertical separator, and `accountTrigger`.
- **Clutter Control**: No screen-specific action pollution in the global top bar.
- **Responsiveness**: At 960px minimum width, the topbar controls fit comfortably without wrapping or overlapping.

---

## 6. Workspace Inset (Soft Profile)
- **Geometry**: Content container is wrapped in `.workspace-inset` (8px padding from outer shell) and `.workspace-frame` (12px background and border radius in `-color-bg-base`).
- **Surface Elevation**: Subtle 1px `-color-separator` border with zero static faux drop-shadows.
- **Viewport Growth**: The workspace frame properly grows horizontally and vertically to fill all available space (`fitToWidth="true"`, `fitToHeight="true"`).
- **Child Views**: All child FXML views render cleanly inside the frame without clipping.

---

## 7. Status Bar Verification
- **Height**: Compact `26px` bottom chrome (`minHeight="26" prefHeight="26"`).
- **Multi-Signal Connectivity**: Connection status displays both a colored dot (`-color-success`) and descriptive text (`serverStatusText`: "API Server sẵn sàng"), satisfying WCAG non-color-only signal requirements.
- **Scope Discipline**: Status bar is strictly reserved for environment status and client build metadata. Form errors, validation states, and notifications are kept out.
- **Layout Stability**: Does not wrap or clip at 960px width.

---

## 8. Navigation Contract (High Risk) — PASS
- **Route Validation**: All 6 routes were validated through programmatic and interactive navigation:
  - `landing` -> PASS
  - `overview` -> PASS
  - `graph` -> PASS
  - `cpu` -> PASS
  - `datasets` -> PASS
  - `account` -> PASS
- **Active State Synchronization**: Both the Activity Rail and Contextual Sidebar synchronize simultaneously when switching routes.
- **Cache Integrity**: `viewCache` and `controllerCache` in `MainController` retain instantiated view nodes, preventing redundant FXML reloads and memory leaks.
- **Scroll Position**: `contentScrollPane.setVvalue(0.0)` executes on route navigation, resetting viewport scroll position cleanly.

---

## 9. Modal Overlay Compatibility (High Risk) — PASS
- **Z-Order & Scope**: The modal overlay is anchored at the root `StackPane` level, correctly covering the entire window (Topbar, Activity Rail, Sidebar, Workspace, and Status Bar).
- **No Frame Clipping**: The modal card is centered and completely unaffected by the 12px workspace inset radius or clip bounds.
- **Unauthenticated Lockdown**: When `!AppState.getInstance().isLoggedIn()`, `.modal-overlay-solid` is applied, rendering the overlay 100% opaque and completely disabling dismiss-on-backdrop and ESC key triggers.
- **Authenticated Modals**: API contract modal and profile update modal open cleanly with a semi-transparent backdrop and dismiss reliably via backdrop click, ESC, or close button.

---

## 10. Responsive Behavior
- **1440 × 900**: Standard desktop presentation renders with balanced proportions, generous workspace margins, and clear visual hierarchy.
- **960 × 600**: Compact desktop presentation cleanly auto-collapses the contextual sidebar; Activity Rail remains anchored; Topbar actions do not clip; Status Bar does not wrap; Workspace expands to utilize all available width.
- **1920 × 1080**: Workspace expands smoothly without edge distortion or pixel misalignment.

---

## 11. Theme Validation
- **Light Mode**: Clean distinction between `-color-bg-window` (shell backdrop), `-color-bg-surface` (chrome panels), and `-color-bg-base` (inset workspace).
- **Dark Mode**: Soft dark tones without harsh contrast, white flash leaks, or saturated neon accents.
- **Dynamic In-Place Switching**: Toggling theme updates the entire shell dynamically without requiring a Scene rebuild or view reload.

---

## 12. CSS Hygiene
- All layout rules are consolidated in `layout.css`.
- JavaFX 17 CSS compliance: Zero unsupported web CSS (`var()`, custom `--*` properties, CSS transitions/animations).
- Zero `-fx-cursor: hand;` in newly added shell classes.
- Design tokens from `theme.css` reused consistently.

---

## 13. Accessibility
- All icon-only buttons in the shell declare both `<Tooltip>` and `accessibleText`:
  - `btnSidebarToggle`
  - `btnRailLanding`, `btnRailOverview`, `btnRailGraph`, `btnRailCpu`, `btnRailDatasets`, `btnRailAccount`
  - `btnThemeToggle`
  - `btnApiContract`
  - `accountTrigger`
- Focus indicators conform to the 2px `-color-focus` specification.
- Status bar employs dual signaling (text + icon dot).

---

## 14. Build & Test Verification
- `.\mvn.cmd clean compile`: **BUILD SUCCESS** (29 source files, 20 resources compiled cleanly).
- `.\mvn.cmd test`: **BUILD SUCCESS** (all automated tests pass).
- Headless automated runtime runner executed and passed:
  - 5/5 verification screenshots generated in `docs/ui/screenshots/ui03/`.
  - All 6 navigation routes loaded and verified.

---

## 15. Findings

### BLOCKER
*None.*

### MAJOR
*None.*

### MINOR
1. **Inline Token Styles on Account Label**: `main.fxml` lines 61-62 contain inline styles (`style="-fx-font-weight: bold; -fx-text-fill: -color-fg-strong;"` and `style="-fx-font-size: 11px; -fx-text-fill: -color-fg-muted;"`). While they reference design tokens correctly, they should be converted to utility classes (`.font-bold`, `.text-muted-11`) during future cleanup.
2. **Shell-Level ScrollPane Inset**: `contentScrollPane` wraps `contentArea` in the shell frame. As screen redesigns roll out (UI-04+), screens with fixed canvas viewports (like Graph and CPU) will migrate to owning their internal scrolling/pan-zoom behavior.

---

## 16. Required Corrections
*None prior to UI-04.* Minor findings are non-blocking and tracked for respective view waves.

---

## 17. Go/No-Go Decision
The redesigned Main Shell establishes a solid, responsive, and accessible foundation conforming strictly to the Apple-inspired design principles. All architectural constraints, navigation contracts, and modal overlay safeguards are intact.

---

UI-03 REVIEW: PASS — UI-04 MAY START
