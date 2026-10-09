> **Tài liệu lịch sử trước backend remote.** Các nhận định về mock/local engine, lệnh chạy root và số test cũ không mô tả phiên bản hiện hành. Đọc [bàn giao backend hiện hành](../backend/BACKEND_HANDOFF.md) và [runbook local](../backend/LOCAL_RUNBOOK.md) trước; các contract GUI trong tài liệu này chỉ áp dụng khi không mâu thuẫn với contract hiện hành.

# 09: UI Theme System Architecture

## 1. ThemeManager & Cascade Order
`ThemeManager.java` is the authoritative source for applying stylesheets to the JavaFX `Scene`.
Styles are applied atomically in a strict 6-layer cascade:
1. `theme.css` (Base tokens, spacing, typography config).
2. `theme-light.css` OR `theme-dark.css` (Active mode variables like `-color-bg-base`, `-color-text-main`).
3. `components.css` (Universal `.btn-primary`, `.field`, `.badge`).
4. `layout.css` (Sidebar, Topbar, Modals).
5. `screens/*.css` (View-specific grids and overrides).
   Includes `advanced-input.css` for the shared Graph/CPU overlay workspace; it is registered through ThemeManager's atomic cascade.
6. `app.css` (Legacy fallbacks).

## 2. Design System Tokens
- The UI relies entirely on CSS variables (custom properties like `-color-bg-control-pressed`).
- Zero inline styles (`style="..."`) are allowed in FXML.
- Zero absolute positioning (`layoutX`, `layoutY`) are allowed. Everything relies on Layout Containers (`VBox`, `HBox`, `StackPane`, `GridPane`) with paddings/margins.

## 3. Typography & Radii
- **Fonts**: `Segoe UI Variable Text`, `SF Pro Text`, fallback to system sans-serif. Monospace for JSON inputs (`Cascadia Code`).
- **Radii**: 12px for prominent cards/modals, 6px/4px for buttons and fields.
- **States**: Buttons and fields possess robust 5-state designs (default, hover, pressed, focused, disabled) via `.css` pseudo-classes. Focus uses a 2px `-color-focus` inset ring.
- **CPU ADV-01**: `.cpu-alg-grid` uses three equal columns and two 36px rows, with 8px gaps. Selection/focus preserves layout bounds. Scoped `cpu.css` styles the inspector and Gantt scroll panes. Gantt custom layout places data coordinates and ruler ticks together; it does not position application page controls absolutely.
- **CPU ADV-02**: `cpu-comparison.css` is registered once in ThemeManager's screen-stylesheet layer. Rules are scoped to `.comparison-modal-root`; six algorithm color tokens stay consistent between bars and table dots in both themes. Header/footer remain fixed, body scrolls, and chart cards use equal 50% columns only when actual inner width reaches 900px. Titles/scales and long configuration values wrap; numeric lanes keep equal width. Table header/filler and the X button use theme tokens, including dark mode. Column alignment is assigned through style classes rather than inline styles.

## 4. Cancelled ATX / LAF Roadmap
**CRITICAL**: The `AtlantaFX` theme redesign (ATX roadmap) was blocked and evaluated as high-risk. The native, custom JavaFX CSS theme system described above remains the absolute source of truth. Do not attempt to re-integrate AtlantaFX unless specifically authorized.

## 5. CPU replay overlay — ANIM-CPU

`cpu-simulation.css` is registered once in the screen-stylesheet layer of `ThemeManager`. Rules are scoped to the simulation modal and reuse light/dark tokens. Main Gantt entry styles remain scoped in `cpu.css`; Compare/advanced-input styles are preserved. Status badges display Vietnamese labels with English CSS suffixes (`state-ready`, `state-playing`, `state-paused`, `state-finished`).

Header/footer stay fixed while body scrolls. Queue/table cards use38%/62% widths only when the measured `cardsContainer` width reaches900px; below that they stack. There is one actual-width listener, not a scene-width proxy. Verified actual widths:1366×768→959px,1440×900→1014px,1920×1080→1128px,1100×720→888px,960×600→832px,940×640→813px, in both themes.

Prev/Next/Reset each use96px width, Play120px, speed84px; controls are36px high with8px group gaps. Captions change without changing those dimensions. The footer note wraps in remaining space. Do not replace these constraints with label-dependent sizing or adjacent unequal buttons.

Persistent ListViews and TableView virtualize long datasets; do not create a static label/card for every process on each tick. Explanations update at event milestones and table rows keep identity. Gantt's data-coordinate geometry is a custom chart layout, not absolute positioning of page controls; blocks are cached and render width is capped at24,000px. Extreme segment counts have measured layout costs, so stable node counts must not be described as constant-cost or guaranteed smooth animation.

Exact Scene snapshots after layout/decoration adjustment are under `docs/ui/screenshots/animation-cpu/`. `owner-*` initial matrices, `qa04-*` top/bottom FINISHED matrices and separate middle/boost/final semantic captures have different purposes. Historical phase03 files named narrow/dark do not all match their nominal viewport sizes; the owner and QA04 exact matrices provide current evidence. See [review](../ui/input/ANIM_CPU_REVIEW.md) for inspected captures and limitations.

## Graph simulation styling — SIM-GRAPH

`graph-simulation.css` is registered with ThemeManager; shared-looking simulation selectors are scoped under `.graph-sim-modal-root` to avoid CPU changes. Actual card width ≥900 uses two columns, otherwise stacked cards. Header/footer stay fixed; body and tables scroll. Prev/Next/Reset96px, Play120px, speed84px, height36px, gap8px. Vertex glyph/text size stays constant during graph relayout. Long labels have tooltips; generic layout is deterministic and does not guarantee a clutter-free dense graph.

Owner inspected exact Scene snapshots at 1366×768 light/dark and 940×640, including separate scroll positions for explanation and state table. See [evidence](../ui/input/SIM_GRAPH_OWNER_CLOSEOUT.md); native OS DPI behavior was not certified.

## SIDEBAR-MOTION-01 — 2026-10-07 (DONE)

Added a 220ms ease-in/ease-out width transition between248px and56px. Labels slide under a width-bound clip; final compact styling is applied at completion. Rapid toggles stop the old Timeline and reverse from the current width. AppState records the target immediately; responsive breakpoint and manual override remain intact. Window hide/permanent disposal stops and settles the transition. Only MainController behavior changed; no dependency added.

Verification: SidebarAnimationRunner13 PASS (actual intermediate widths, reversal, rapid toggles, compact content and disposal); existing Ui10SidebarBreakpointTest passed all9 checks; NavigationResponsivenessRunner41 PASS. Maven test-compile succeeded after one retry for a transient Windows mapped-file lock. Native OS scaling/performance was not certified.

## Standalone auth refresh — AUTH-REFRESH-01

`login.fxml` retains all field/action IDs and introduces `authShell`, `authStory`, `formViewport`. The standalone root adds `auth-refresh`, scoping its palette/layout overrides. LoginController owns bounded entrance/form Timelines, a clipped form viewport and removable width listener. Below860px the story is hidden. Controls, local validation, demo credentials and registration-to-login behavior are preserved. Review: [AUTH_REFRESH_01](../ui/input/AUTH_REFRESH_01_REVIEW.md).
