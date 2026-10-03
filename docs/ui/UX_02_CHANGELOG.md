# UX-02 Changelog — Interaction States & Affordance Polish

## Context & Objectives
- **Milestone**: UX-02 Interaction States & Affordance Polish.
- **Previous Review**: UX-01 Result Hierarchy — `STATUS: PASS` (`docs/ui/reviews/UX_01_REVIEW.md`).
- **Core Mission**: Establish a unified, quiet, and predictable interaction state language across all desktop controls:
  - **Hover**: Subtle contrast increase (`-color-bg-control-hover`, `-color-fg-muted` border), zero decorative scale/motion, zero layout shift.
  - **Pressed**: Crisp tactile feedback (`-color-bg-control-pressed`, `-color-accent-pressed`), zero inner movement, zero padding jitter.
  - **Focused**: Unbroken 2px focus ring (`-color-focus`) adhering strictly to the UI-11 focus contract across both Light and Dark modes.
  - **Selected**: Tonal surface (`-fx-color-accent-soft`), accent text/icon (`-fx-color-accent-ink`, `-color-accent-fg`), bold typography; **never** solid heavy blue fill on rows.
  - **Disabled**: Reduced surface/text contrast, `-color-separator` border, opacity `0.45`–`0.55`, unmistakably non-clickable while remaining readable.
- **Scope Constraint**: 100% Presentation-only layer. Zero business logic, zero algorithm service, zero model/DTO, zero route or auth changes.

---

## Changes by Subsystem

### 1. Button Interaction States (`components.css`)
- **Base `.btn`**: Added explicit baseline styling and focus-reset.
- **`.btn-primary`**:
  - Default: 2px transparent border, high-contrast accent fill.
  - Hover: `-color-accent-hover` (subtle darkening/brightening).
  - Pressed: `-color-accent-pressed`.
  - Focused: 2px `-color-focus` ring with zero layout jitter.
  - Disabled: Reduced opacity (0.45), preserved readability.
- **`.btn-secondary`**:
  - Default: `-color-bg-surface` with 1px `-color-border`.
  - Hover: `-color-bg-control-hover`, border elevated to `-color-fg-muted`.
  - Pressed: `-color-bg-control-pressed`.
  - Focused: 2px `-color-focus` ring with counter-adjusted padding (5px 13px vs 6px 14px) for zero dimensional shift.
  - Disabled: `-color-bg-control`, `-color-fg-muted` text, `-color-separator` border.
- **`.btn-tertiary`**:
  - Default: Transparent background and border.
  - Hover: Subtle ghost surface `-color-bg-control-hover`.
  - Pressed: `-color-bg-control-pressed`.
  - Focused: 2px `-color-focus` ring.
- **`.btn-danger`**:
  - Default: `-color-danger`.
  - Hover: Darkened danger tint (`derive(-color-danger, -10%)`).
  - Pressed: Deepened danger tint (`derive(-color-danger, -18%)`).
  - Focused: 2px `-color-focus` ring.
- **`.btn-compact`**:
  - Standardized as a 28px height, 12px font utility button for secondary toolbars (`Xuất CSV`, `Xuất PNG`, filters).
  - Complete default, hover, pressed, focused, disabled states.
- **`.btn-icon` & `.btn-icon-subtle`**:
  - 32px standard and 28px compact subtle icon buttons.
  - Default: 2px transparent border.
  - Hover: Clear surface feedback `-color-bg-control-hover`.
  - Pressed: `-color-bg-control-pressed`.
  - Focused: 2px `-color-focus` ring.

### 2. Navigation & Sidebar (`layout.css`)
- **`.nav-button`**:
  - Default: Transparent background, 2px transparent border (`-fx-padding: 0 10px;`).
  - Hover: `-color-bg-control-hover`, text elevated to `-color-fg-strong`.
  - Pressed: `-color-bg-control-pressed`.
  - Active (`.nav-button-active`): Rounded 8px tonal soft surface (`-fx-color-accent-soft`), accent text/icon (`-color-accent-fg`), bold typography.
  - Active Hover: Slightly brighter tonal soft surface (`derive(-fx-color-accent-soft, 5%)`) while preserving active text/icon color.
  - Focused: 2px `-color-focus` ring, seamless keyboard navigation.
  - Disabled: Reduced opacity (0.45).
- **`.sidebar-profile-btn`**:
  - Complete hover, pressed, focused, and disabled states with zero focus jitter.
- **Compact Sidebar Mode (`.sidebar-collapsed`)**:
  - Center-aligned icon navigation with preserved tooltip, accessibleText, active accent indicators, and focus rings.

### 3. Segmented Controls (`components.css`, `screens/cpu.css`, `screens/auth.css`)
- **Container (`.segmented-box`, `.cpu-segmented-box`, `.auth-segmented-box`)**:
  - Neutral container surface `-color-bg-control`, 1px border.
- **Items (`.segmented-item`, `.segmented-btn`, `.auth-segment-btn`)**:
  - Default: Transparent background, muted text.
  - Hover: `-color-bg-control-hover`, `-color-fg-strong` text.
  - Pressed: `-color-bg-control-pressed`.
  - Selected / Active: `-color-bg-base` (raised effect), bold text, 1px subtle border.
  - Selected Hover: Preserves selected background and bold weight while subtly highlighting border (`-color-fg-muted`).
  - Focused: 2px `-color-focus` ring.
  - Disabled: Dimmed opacity (0.45), non-interactive visual affordance.

### 4. Form Controls & Technical Editors (`components.css`, `screens/graph.css`, `screens/cpu.css`)
- Standardized across `.field`, `.text-field`, `.password-field`, `.search-field`, `.text-area-field`, `.combo-field`, and `.date-picker`:
  - Default: `-color-bg-surface`, `-color-border` 1px.
  - Hover: Border elevates to `-color-fg-muted`.
  - Focused: Unbroken 2px focus ring (`-color-focus`) with background transitioning to `-color-bg-base` for input contrast. Zero layout shift.
  - Disabled: `-color-bg-control` background, `-color-separator` border, `-color-fg-muted` text, opacity `0.55`.
- **Technical Editors (`.graph-payload-input`, `.cpu-payload-input`)**:
  - Cascadia Code / Consolas monospace typography preserved.
  - Complete hover, 2px focus ring, and disabled states.
- **Dropzone (`.graph-upload-box`)**:
  - Hover: Accent border highlight (`-color-accent-fill`), `-color-bg-control-hover`.
  - Pressed: `-color-bg-control-pressed`.
  - Focused: 2px `-color-focus` ring.

### 5. Table & List Rows (`components.css`, `screens/datasets.css`)
- **TableView Rows (`.data-table .table-row-cell`)**:
  - Removed old solid heavy blue fill.
  - Selected: Soft tonal accent surface (`-fx-color-accent-soft`), 1px accent border, bold accent text (`-fx-color-accent-ink`).
  - Hover: Gentle row surface highlight (`-color-bg-control-hover`).
  - Selected Hover: Subtle brightening of tonal surface (`derive(-fx-color-accent-soft, 5%)`).
- **List Rows (`.list-row`)**:
  - Default: Transparent background, 1px transparent border.
  - Hover: `-color-bg-control-hover`.
  - Pressed: `-color-bg-control-pressed`.
  - Focused: 2px `-color-focus` ring.
  - Selected: `-fx-color-accent-soft` with 1px `-fx-color-accent` border.
- **Dataset Rows (`.dataset-row`)**:
  - Hover: Background `-color-bg-control-hover`, border `-color-fg-muted`.
  - Pressed: `-color-bg-control-pressed`.
  - Focused: 2px `-color-focus` ring without row height jitter.

### 6. Design System Tokens (`theme.css`, `theme-light.css`, `theme-dark.css`)
- Added missing token `-color-bg-control-pressed`:
  - Base `theme.css`: `#28282B`
  - `theme-light.css`: `#D4D4D4`
  - `theme-dark.css`: `#28282B`
- Resolves all potential JavaFX CSS token resolution edge cases and guarantees Light/Dark parity.

---

## Visual Verification Artifacts
- `01_button_states_light.png`: Matrix of 7 button styles × 5 interaction states in Light mode.
- `02_button_states_dark.png`: Matrix of 7 button styles × 5 interaction states in Dark mode.
- `03_sidebar_states.png`: Main shell with active route, hover affordance, and account profile row.
- `04_segmented_states.png`: CPU, Datasets, and Auth segmented controls in default, hover, selected, focused, and disabled states.
- `05_form_focus_disabled.png`: Form controls matrix (TextField, SearchField, ComboBox, DatePicker, Payload Input).
- `06_dataset_row_hover.png`: Datasets screen demonstrating hovered dataset card with elevated action button.
- `07_dialog_focus.png`: Dialog window with 2px focused text input and action buttons.
- `08_compact_sidebar_states.png`: Collapsed compact icon navigation with active, hover, and focus states.

---

## Build & Test Status
- `.\mvn.cmd clean compile`: **PASS** (Zero warnings, zero errors).
- `.\mvn.cmd test`: **PASS** (100% test suite passing).
- `Ux02ValidationRunner`: **PASS** (All 8 screenshots generated cleanly).
