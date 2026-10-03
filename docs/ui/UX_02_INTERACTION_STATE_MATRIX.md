# UX-02 Interaction State Matrix

This matrix documents the visual and tactile specifications for every core UI control across the application, guaranteeing consistent desktop affordance without layout shift or decorative excess.

| Component | Default | Hover | Pressed | Focused | Selected | Disabled | Notes |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **`.btn-primary`** | `-color-accent-fill`, white text, 2px transparent border | `-color-accent-hover` (subtle shift) | `-color-accent-pressed` | 2px `-color-focus` ring, 0px jitter | N/A | Opacity 0.45, text readable | Primary action per view |
| **`.btn-secondary`** | `-color-bg-surface`, 1px `-color-border` | `-color-bg-control-hover`, border `-color-fg-muted` | `-color-bg-control-pressed` | 2px `-color-focus` ring (padding compensated) | N/A | `-color-bg-control`, opacity 0.45 | Standard utility button |
| **`.btn-tertiary`** | Transparent background & border | `-color-bg-control-hover` | `-color-bg-control-pressed` | 2px `-color-focus` ring | N/A | Opacity 0.45 | Ghost / inline link button |
| **`.btn-danger`** | `-color-danger`, white text | `derive(-color-danger, -10%)` | `derive(-color-danger, -18%)` | 2px `-color-focus` ring | N/A | Opacity 0.45 | Destructive actions |
| **`.btn-compact`** | 28px height, 12px text, `-color-bg-surface` | `-color-bg-control-hover`, border `-color-fg-muted` | `-color-bg-control-pressed` | 2px `-color-focus` ring | N/A | Opacity 0.45 | Secondary toolbars |
| **`.btn-icon`** | 32px square, transparent, 2px transparent border | `-color-bg-control-hover` surface | `-color-bg-control-pressed` | 2px `-color-focus` ring | N/A | Opacity 0.45 | Requires tooltip & accessibleText |
| **`.btn-icon-subtle`** | 28px square, transparent, 2px transparent border | `-color-bg-control-hover` surface | `-color-bg-control-pressed` | 2px `-color-focus` ring | N/A | Opacity 0.45 | Dialog close, clear actions |
| **`.nav-button`** | Transparent, 2px transparent border, muted text | `-color-bg-control-hover`, strong text & icon | `-color-bg-control-pressed` | 2px `-color-focus` ring | N/A (see `.nav-button-active`) | Opacity 0.45 | Sidebar route navigation |
| **`.nav-button-active`** | `-fx-color-accent-soft`, bold text, accent icon | `derive(-fx-color-accent-soft, 5%)`, bold text | `derive(-fx-color-accent-soft, -5%)` | 2px `-color-focus` ring | Tonal soft surface | N/A | Active route indicator |
| **`.sidebar-profile-btn`** | Transparent, 2px transparent border | `-color-bg-control-hover` | `-color-bg-control-pressed` | 2px `-color-focus` ring | N/A | Opacity 0.45 | Account menu anchor |
| **`.segmented-item`** | Transparent, muted text, 1px transparent border | `-color-bg-control-hover`, strong text | `-color-bg-control-pressed` | 2px `-color-focus` ring | `-color-bg-base`, bold, 1px border | Opacity 0.45 | Tab/segmented item |
| **`.field` / `.text-field`** | 32px height, `-color-bg-surface`, 1px border | Border `-color-fg-muted` | N/A | 2px `-color-focus` ring, `-color-bg-base` | N/A | `-color-bg-control`, opacity 0.55 | Standard text inputs |
| **`.search-field`** | 999px pill, 32px height, `-color-bg-surface` | Border `-color-fg-muted` | N/A | 2px `-color-focus` ring, `-color-bg-base` | N/A | `-color-bg-control`, opacity 0.55 | Catalog & filter search |
| **`.combo-field`** | 32px height, `-color-bg-surface`, 1px border | Border `-color-fg-muted` | N/A | 2px `-color-focus` ring | Selected item has soft tonal fill | `-color-bg-control`, opacity 0.55 | Dropdown selectors |
| **`.date-picker`** | 32px height, `-color-bg-surface`, 1px border | Border `-color-fg-muted`, arrow hover | N/A | 2px `-color-focus` ring | N/A | Opacity 0.55 | Calendar picker |
| **`.text-area-field`** | `-color-bg-surface`, 1px border | Border `-color-fg-muted` | N/A | 2px `-color-focus` ring | N/A | `-color-bg-control`, opacity 0.55 | Multiline input |
| **`.graph-payload-input`** | Monospace typography, `-color-bg-base` | Border `-color-fg-muted` | N/A | 2px `-color-focus` ring | N/A | `-color-bg-control`, opacity 0.55 | Graph JSON technical editor |
| **`.cpu-payload-input`** | Monospace typography, `-color-bg-base` | Border `-color-fg-muted` | N/A | 2px `-color-focus` ring | N/A | `-color-bg-control`, opacity 0.55 | CPU JSON technical editor |
| **`.table-row-cell`** | `-color-bg-surface`, 1px bottom separator | `-color-bg-control-hover` | N/A | Standard row focus | `-fx-color-accent-soft`, bold, 1px accent border | N/A | No heavy blue fill; alignment kept |
| **`.list-row`** | Transparent, 1px transparent border | `-color-bg-control-hover` | `-color-bg-control-pressed` | 2px `-color-focus` ring | `-fx-color-accent-soft`, 1px accent border | Opacity 0.45 | Reusable list items |
| **`.dataset-row`** | `-color-bg-surface`, 1px `-color-border` | `-color-bg-control-hover`, border `-color-fg-muted` | `-color-bg-control-pressed` | 2px `-color-focus` ring | N/A | Opacity 0.55 | Dataset catalog card row |
| **`.graph-upload-box`** | `-color-bg-base`, 1px border | `-color-bg-control-hover`, border `-color-accent-fill` | `-color-bg-control-pressed` | 2px `-color-focus` ring | N/A | Opacity 0.45 | File dropzone |

---

## Design System Guarantees
1. **Zero Layout Jitter**:
   - Focus rings use 2px thickness with pre-allocated 2px transparent borders or counter-adjusted padding so inner text/icons never move by even 1 pixel when focused.
2. **Focus Contract Intact**:
   - 2px `-color-focus` ring is universally applied and never obscured by hover, active, or selected pseudo-classes.
3. **Restraint & Native Desktop Feel**:
   - Zero scaling animations, zero decorative glow, zero transforms. Hover states provide immediate, quiet, clear feedback.
4. **Light/Dark Parity**:
   - Every state resolves seamlessly to curated tokens (`-color-bg-control-hover`, `-color-bg-control-pressed`, `-fx-color-accent-soft`, `-fx-color-accent-ink`) across both themes.
