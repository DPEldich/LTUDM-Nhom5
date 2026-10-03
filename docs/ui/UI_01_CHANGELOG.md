# UI-01 Changelog — Design Foundation & Token Architecture

## 1. Overview
TASK UI-01 establishes the foundational design system and token architecture for AlgoVisual / Algorithm Studio. It transforms the legacy, fragmented stylesheet structure into a structured 5-layer cascade governed by JavaFX looked-up colors and standard semantic component classes.

---

## 2. Files Changed & Created

### 2.1 Newly Created Files
- `src/main/resources/com/algorithmstudio/css/theme.css`: Core theme foundation, looked-up color declarations, Segoe UI typography fallbacks, focus ring normalization, legacy token bridge aliases.
- `src/main/resources/com/algorithmstudio/css/theme-light.css`: Light mode color palette overrides and legacy bridges.
- `src/main/resources/com/algorithmstudio/css/theme-dark.css`: Dark mode color palette overrides and legacy bridges.
- `src/main/resources/com/algorithmstudio/css/components.css`: Semantic component styling (`.btn-primary`, `.btn-secondary`, `.btn-tertiary`, `.btn-icon`, `.field`, `.combo-field`, `.segmented-control`, `.nav-item`, `.surface`, `.workspace`, `.dialog-surface`, `.badge`, `.status-badge`, `.data-table`).
- `src/main/resources/com/algorithmstudio/css/layout.css`: Shell layout classes (`.app-shell`, `.sidebar`, `.topbar`, `.workspace-container`, `.breadcrumb-*`).
- `docs/ui/UI_DESIGN_SYSTEM.md`: Comprehensive design system specification.
- `docs/ui/UI_01_CHANGELOG.md`: Implementation record and transition notes.
- `docs/ui/screenshots/ui01/01_light_foundation.png`: Light mode shell validation screenshot.
- `docs/ui/screenshots/ui01/02_dark_foundation.png`: Dark mode shell validation screenshot.
- `docs/ui/screenshots/ui01/03_focus_state.png`: Focused control state validation screenshot.

### 2.2 Modified Files
- `src/main/java/com/algorithmstudio/util/ThemeManager.java`:
  - Updated stylesheet loading pipeline to strictly enforce deterministic 5-layer order (`theme.css` -> active theme -> `components.css` -> `layout.css` -> `app.css`).
  - Switched from incremental `add()` to atomic `currentScene.getStylesheets().setAll(sheets)` to eliminate duplicate stylesheets upon repeated toggling.
  - Automatically synchronizes `.profile-soft`, `.theme-light`, and `.theme-dark` classes on the scene root node.
- `src/main/resources/com/algorithmstudio/view/main.fxml`:
  - Performed non-critical smoke migration on TopBar elements:
    - Replaced generic `.icon-button` on `btnThemeToggle` with semantic `.btn-icon`.
    - Replaced `.secondary-button` on `btnApiContract` with semantic `.btn-secondary`.
    - Extracted hardcoded inline style (`-fx-text-fill: ...; -fx-font-weight: bold;`) from `breadcrumbCurrent` to semantic `.breadcrumb-current` in `layout.css`.

---

## 3. Architecture Comparison: Old vs New

| Aspect | Legacy Architecture (Pre-UI-01) | New Foundation Architecture (UI-01) |
|:---|:---|:---|
| **Stylesheet Organization** | Flat, partially loaded files (`variables.css`, `theme-light.css`, `theme-dark.css`, `app.css`). | 5-layer structured cascade (`theme.css`, `theme-*.css`, `components.css`, `layout.css`, `app.css`). |
| **Token Representation** | Mixed `-fx-color-*` and ad-hoc hex values across CSS files. | 23+ standardized `-color-*` looked-up color tokens on `.root`. |
| **Legacy Compatibility** | None; any CSS change risked breaking existing screens. | Legacy bridges in Layer 1 & 2 map old `-fx-color-*` tokens to new system. |
| **Focus Handling** | Default Modena blue/faint focus glow with layout artifacts. | Modena faint focus disabled; sharp concentric inset focus ring on `:focused`. |
| **Component Classes** | Fragmented names (`.primary-button`, `.secondary-button`, `.icon-button`, `.card`, etc.). | Semantic unified naming (`.btn-primary`, `.btn-secondary`, `.btn-icon`, `.surface`, `.badge`, etc.). |
| **Typography** | Inconsistent font sizes; font family not unified. | Standardized scale (20/14/13/12px) with Segoe UI system fallback. |
| **Theme Switching** | Appended stylesheets or recreated nodes, prone to duplicates. | Atomic `setAll()` in `ThemeManager` with zero duplicates. |

---

## 4. Compatibility Decisions

1. **Retaining `app.css` as Layer 5 (Option A)**:
   - Moving all rules out of `app.css` immediately would create high regression risk across 11 FXML views.
   - `app.css` is retained as a transitional compatibility layer loaded after the new foundation.
   - Legacy screens continue to render reliably without modification.
2. **Backward-Compatible Token Bridges**:
   - `theme.css` maps legacy `-fx-color-bg`, `-fx-color-surface`, `-fx-color-border`, etc. directly to the new tokens.
   - Any screen using older token names automatically benefits from the new tonal palette.
3. **JavaFX 17 Compatibility**:
   - Strictly avoided Web CSS syntax (`--`, `color-mix`, `transition`, `:focus-visible`).
   - Relied purely on standard JavaFX CSS constructs compatible with OpenJFX 17.0.12.

---

## 5. Known Debts & Deferred Work

1. **Inline FXML Styles**:
   - Multiple unmigrated screens (`login.fxml`, `graph.fxml`, `cpu.fxml`, `account.fxml`, etc.) still contain inline `style="..."` attributes.
   - *Deferred to*: UI-02 (App Shell & Navigation) and UI-04 through UI-08 (Screen-specific redesigns).
2. **Legacy Component Classes**:
   - Selectors such as `.nav-button`, `.tab-button`, `.card`, `.result-box` in `app.css` remain in place.
   - *Deferred to*: Gradual migration per screen in UI-02 to UI-08.
3. **GraphCanvas & GanttChartPane Theme Integration**:
   - Custom canvas rendering uses hardcoded colors in Java code.
   - *Deferred to*: UI-04 (Algorithm Visualization Engine) and UI-05 (CPU Scheduling).
