# UI-02 Changelog — Component System & Interaction States

## 1. Overview
TASK UI-02 implements the complete reusable component system and interactive state architecture in `components.css`, fixes minor findings from the UI-01 review (status background tokens and shell typography standardization), applies non-critical smoke migrations to `api_modal.fxml` and `cpu.fxml`, and validates the entire component system via an automated headful gallery test runner with 4 snapshot artifacts.

---

## 2. Files Changed & Created

### 2.1 Modified Files
- `src/main/resources/com/algorithmstudio/css/theme.css`:
  - Added `-color-success-bg`, `-color-warning-bg`, `-color-danger-bg`, `-color-info-bg` tokens.
- `src/main/resources/com/algorithmstudio/css/theme-light.css`:
  - Added Light mode soft pastel status background tokens (`#E8F5E9`, `#FFF8E1`, `#FFEBEE`, `#E6F6F8`).
- `src/main/resources/com/algorithmstudio/css/theme-dark.css`:
  - Added Dark mode dark tinted status background tokens (`#15382E`, `#3B2D1D`, `#3B1E25`, `#14383C`).
- `src/main/resources/com/algorithmstudio/css/components.css`:
  - Enriched with 15 comprehensive semantic component groups:
    1. Buttons: `.btn-primary`, `.btn-secondary`, `.btn-tertiary`, `.btn-danger`, `.btn-icon`, `.btn-icon-subtle`.
    2. Form Inputs: `.field`, `.field-error`, `.field-helper-error`, `.password-field`, `.search-field`.
    3. Multi-line Inputs: `.text-area-field`, `.text-area` content styling.
    4. Dropdowns: `.combo-field`, `.combo-box` with arrow and popup list-view styling.
    5. Segmented Controls: `.segmented-control`, `.segmented-box`, `.segmented-item`, `.segmented-btn`.
    6. Navigation Items: `.nav-item`, `.nav-item-selected`, `.nav-item-icon`, `.nav-section-label`.
    7. Badges & Chips: `.badge`, `.status-badge`, `.badge-neutral`, `.badge-success`, `.badge-warning`, `.badge-danger`, `.badge-info`.
    8. Data Table: `.data-table` with row height 32px, header, concentric selection pill, and placeholder.
    9. List-Style Rows: `.list-row`, `.list-row-selected`, `.list-row-leading`, `.list-row-content`, `.list-row-trailing`.
    10. Dialog & Modal Surfaces: `.modal-backdrop`, `.dialog-surface`, `.modal-card`, `.dialog-title`, `.dialog-body`, `.dialog-actions`.
    11. State Primitives: `.state-container`, `.state-title`, `.state-message`, `.state-action`, `.loading-region`, `.error-region`, `.empty-region`.
    12. Toolbar & Section Headers: `.section-header`, `.section-header-title`, `.section-header-actions`, `.toolbar`, `.toolbar-group`, `.toolbar-separator`.
  - Enforced 5 interactive states across all controls (default, hover, focused, pressed/armed, disabled).
- `src/main/resources/com/algorithmstudio/css/layout.css`:
  - Standardized shell chrome font sizes to 14px section-title role (`.brand-title`, `.topbar-title`) and 12px caption role (`.brand-caption`, `.nav-label`, `.breadcrumb-label`).
- `src/main/resources/com/algorithmstudio/view/api_modal.fxml`:
  - Smoke migration: added `.dialog-surface` to root card, `.btn-icon` to close button, `.text-area-field` to contract TextAreas.
- `src/main/resources/com/algorithmstudio/view/cpu.fxml`:
  - Smoke migration: added `.segmented-control` and `.segmented-item` to algorithm toggle buttons, `.field` to quantum textfield, `.combo-field` to priority mode combo, `.text-area-field` to process payload, `.btn-secondary` to reset and export buttons, and `.data-table` to `tableCpu`.
- `docs/ui/UI_DESIGN_SYSTEM.md`:
  - Updated token tables with new status background tokens and expanded section 9 into the complete Component Catalog.

### 2.2 Validation Artifacts Created
- `docs/ui/screenshots/ui02/01_components_light.png`: Light mode gallery snapshot.
- `docs/ui/screenshots/ui02/02_components_dark.png`: Dark mode gallery snapshot.
- `docs/ui/screenshots/ui02/03_interaction_states.png`: Keyboard focus ring snapshot.
- `docs/ui/screenshots/ui02/04_table_segmented.png`: TableView and Segmented Control snapshot.

---

## 3. UI-01 Review Fixes Applied
1. **Status Background Tokens**: Replaced ad-hoc `derive(-color-status, -75%)` with explicit semantic tokens (`-color-success-bg`, `-color-warning-bg`, `-color-danger-bg`, `-color-info-bg`) providing tailored soft pastel tints in Light mode and subtle dark tints in Dark mode.
2. **Shell Typography Cleanup**: Replaced arbitrary 15px, 16px, 10px, 11px font sizes in `layout.css` with standard 14px Section Title and 12px Caption roles.

---

## 4. State Coverage Matrix

| Component Class | Default | Hover (`:hover`) | Focused (`:focused`) | Pressed (`:pressed`/`:armed`) | Disabled (`:disabled`) |
|:---|:---:|:---:|:---:|:---:|:---:|
| `.btn-primary` | Accent fill | Lightened fill | Concentric focus ring | Darkened fill | 0.4 opacity |
| `.btn-secondary` | Control bg + border | Tonal hover fill | Concentric focus ring | Darkened control fill | 0.4 opacity |
| `.btn-tertiary` | Transparent | Tonal hover fill | Concentric focus ring | Darkened control fill | 0.4 opacity |
| `.btn-danger` | Danger fill | Darkened danger | Concentric focus ring | Deep danger fill | 0.4 opacity |
| `.btn-icon` | Transparent | Control hover fill | Concentric focus ring | Deep control fill | 0.4 opacity |
| `.btn-icon-subtle` | Transparent | Control hover fill | Concentric focus ring | Deep control fill | 0.4 opacity |
| `.field` | Surface fill + border | - | Focus ring + Base fill | - | 0.45 opacity |
| `.field-error` | Surface fill + Red border | - | Red focus ring | - | 0.45 opacity |
| `.password-field` | Surface fill + border | - | Focus ring + Base fill | - | 0.45 opacity |
| `.search-field` | Surface fill + border | - | Focus ring + Base fill | - | 0.45 opacity |
| `.combo-field` | Surface fill + border | - | Focus ring | - | 0.45 opacity |
| `.text-area-field` | Surface content fill | - | Focus ring | - | 0.45 opacity |
| `.segmented-item` | Transparent | Muted text lift | Focus ring | - | 0.4 opacity (selected: base fill + shadow) |
| `.nav-item` | Transparent | Tonal hover fill | Focus ring | - | (active: control fill + accent text) |
| `.data-table` row | Surface fill + separator | Tonal hover fill | Focus ring | - | (selected: accent pill fill) |

---

## 5. Non-Critical Smoke Migrations
- `api_modal.fxml`: Validated modal dialog surface, icon button, and textarea field.
- `cpu.fxml`: Validated segmented control, form inputs, secondary buttons, and table view.
- Zero controller code, event handlers, or fx:id mappings were modified.
