# UI RELEASE CHECKLIST — Algorithm Studio

This checklist represents the release readiness criteria for the complete AlgoVisual / Algorithm Studio desktop UI redesign (Waves UI-00 through UI-13).

---

## 1. Build & Compilation Verification
- [x] `.\mvn.cmd clean compile` succeeds with zero errors (28 production Java source files compiled).
- [x] `.\mvn.cmd test` succeeds with zero failures (Surefire test runner passes).
- [x] Zero deprecated compiler flags or broken Maven dependencies (`pom.xml` clean).
- [x] All 9 test and validation harnesses (`GenerateIcons`, `Ui08`..`Ui12_2`) compile cleanly under `src/test/java/`.

---

## 2. Runtime & Route Walkthrough
- [x] **Standalone Authentication View** (`login.fxml`): Login and Register modes toggle seamlessly; form submission succeeds; demo credentials (`demo / demo123`) functional; stage bounds constrained (420x520 min, 440x580 pref).
- [x] **Main Application Shell** (`main.fxml`):
  - [x] Single modern sidebar (248px desktop) with brand mark, section captions, 18px Lucide outline icons, and bottom profile row.
  - [x] Compact icon-only rail (56px) collapses cleanly without text ellipsis.
  - [x] `Shortcut+B` (Ctrl+B) keyboard shortcut toggles sidebar expand/collapse.
  - [x] Auto-collapse engages below 1080px scene width; expands above 1080px. Manual toggle intent is preserved.
  - [x] Topbar action cluster (API contract, Theme toggle, Account profile) remains uncompressed across all resolutions.
  - [x] Status bar displays connection indicator and client version metadata without line wrapping.
- [x] **Landing View** (`landing.fxml`): Clean launchpad with quick action cards, technical system preview card, and empty state guidance.
- [x] **Overview View** (`overview.fxml`): Symmetrical workspace cards, active telemetry chips, and engine status indicators.
- [x] **Graph Workspace** (`graph.fxml`): 310px inspector, vector `GraphCanvas` scaling (0.4x to 1.3x), and unified result strip calculate and render shortest paths accurately.
- [x] **CPU Workspace** (`cpu.fxml`): 352px widened inspector, un-truncated algorithm segmented control (FCFS, SJF, Priority, RR), 160px JSON payload editor, dynamic Gantt timeline, metrics strip, and process result table calculate and render scheduling metrics accurately.
- [x] **Datasets Library** (`datasets.fxml`): Category filter segmented controls, real-time search field, and sample dataset rows navigate and display correctly.
- [x] **Account Settings** (`account.fxml`): 1120px centered surface, 2-column balanced composition on wide desktop, dynamic stacked layout on compact viewports (<1080px / 960x600), factual metadata property rows, session details, and clean logout/login loop.
- [x] **Dialog Overlays**:
  - [x] Auth modal (`auth_modal.fxml`): Trapped focus, submit on Enter, opaque solid backdrop when unauthenticated.
  - [x] API Contract modal (`api_modal.fxml`): Fit-content height, Escape key dismissal.
  - [x] Update Profile dialog (`update_modal.fxml`): Initial focus on `#txtUsername`, save on Enter, Escape key dismissal.

---

## 3. Responsive & HiDPI Standards
- [x] Minimum supported viewport **960 × 600 px** verified with zero horizontal shell scroll (`hbarPolicy="NEVER"`).
- [x] Standard viewports (1024×640, 1280×720, 1366×768, 1440×900, 1600×900) verified.
- [x] Full HD **1920 × 1080 px** verified with fluid analytical expansion and bounded inspector width.
- [x] Single shell scroll ownership verified on Landing, Datasets, and Account views; zero nested scrollbars.
- [x] All icons use resolution-independent vector SVG paths via `IconHelper`.

---

## 4. Accessibility & Keyboard Navigation (UI-11)
- [x] Full application keyboard walk verified using `Tab`, `Shift+Tab`, `Space`, `Enter`, `Escape`.
- [x] Universal visible 2px `-color-focus` outline rings in Light (`#005FB8`) and Dark (`#007FD4`) themes.
- [x] 100% of actionable icon-only buttons possess explicit hover `Tooltip` and `accessibleText`.
- [x] Non-color-only communication for active route indicators (tonal background + bold text), active segmented items, and badges.
- [x] Modals trap keyboard focus within `modalCardContainer` via `focusOwnerProperty` listener.
- [x] Zero decorative motion or animation loops.

---

## 5. Visual QA & Design System Fidelity (UI-12, UI-12.1 & UI-12.2)
- [x] Page header rhythm unified across all workspace views (Eyebrow, Page Title, Subtitle, Telemetry).
- [x] Spacing rhythm locked to 4/8/12/16/20/24/32px grid scale.
- [x] Typography roles strictly conform to >=12px constraint (0 sub-12px active styles; 0 11px font declarations).
- [x] Radius hierarchy enforced (4px tags, 6px badges, 8px controls, 12px surfaces, 16px modals, 999px pills).
- [x] Control density normalized: standard inputs/buttons at 32px, compact actions at 28px.
- [x] Symmetrical Light and Dark theme contrast with zero black or white leaks.
- [x] Stage icons configured with complete multi-resolution tiers (16, 32, 48, 64, 128, 256px).
- [x] 14-screenshot visual evidence suite stored in `docs/ui/screenshots/ui12/`, 7-screenshot corrective pass suite in `docs/ui/screenshots/ui12_1/`, and 11-screenshot typography suite in `docs/ui/screenshots/ui12_2/`.

---

## 6. Codebase Hygiene & Cleanup (UI-13)
- [x] **0 inline visual styles** (`style="..."`) across all FXML files.
- [x] **0 hardcoded coordinates** (`layoutX` / `layoutY`) in FXML.
- [x] **0 hardcoded hex colors** outside theme token definition files (`theme.css`, `theme-light.css`, `theme-dark.css`).
- [x] **0 instances of `cursor: hand`**; standard desktop platform pointer dynamics respected.
- [x] **0 undefined CSS tokens**; verified via automated scanner across all stylesheets.
- [x] **Dead legacy files deleted**: `variables.css` and `SnapshotLanding.java` removed from git.
- [x] **Unused imports removed** from `GraphCanvas.java`, `CpuController.java`, `GraphController.java`, and `AccountController.java`.
- [x] **22 stale `@FXML` bindings and dead handlers pruned** (20 in `AccountController`, 1 in `LoginController`, 1 in `UpdateModalController`).
- [x] **0 test validation runners** in production source (`src/main/java/`).
- [x] **0 JavaFX CSS runtime conversion warnings**.
- [x] Exact 6-layer stylesheet cascade verified and deterministic in `ThemeManager.java`.
