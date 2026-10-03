# AlgoVisual / Algorithm Studio — UI Design System (v2.0)

> **Specification & Architecture Source**: Based on *UI_UX_SPEC_V2.md* (Apple-inspired: Clarity · Deference · Depth · Consistency · Softness · Reuse first) and implemented in **TASK UI-01**.

---

## 1. Design Principles

1. **Clarity**: Content and algorithmic visualization take central stage. Text, badges, and controls use clear tonal contrast and unambiguous hierarchy.
2. **Deference**: UI chrome (toolbars, borders, separators) recedes into the background to allow data structures (graphs, memory blocks, process queues) to stand out.
3. **Depth**: Hierarchy is achieved through subtle elevation surfaces (`-color-bg-base`, `-color-bg-surface`, `-color-bg-raised`), not heavy shadows or artificial 3D bevels.
4. **Consistency**: Uniform density (32px / 28px standard controls), identical 4pt grid rhythm, standardized corner radii (XS to Full Pill), and predictable interactive states across all modules.
5. **Softness (Soft Profile)**: Default visual language avoids harsh contrast, neon glows, glassmorphism, or heavy blurs. It favors soft rounded surfaces, fine subtle borders (`-color-separator`), and calm tones.
6. **Reuse First**: Zero arbitrary inline styling. Every control, panel, badge, and heading must strictly inherit from standard semantic tokens and components.

---

## 2. Theme Architecture

The system utilizes a strict **6-tier cascade** governed by JavaFX looked-up colors. Legacy `variables.css` has been completely deleted.

```
src/main/resources/com/algorithmstudio/css/
├── theme.css             (Layer 1: Design tokens, looked-up colors, typography fallbacks, focus reset)
├── theme-light.css       (Layer 2a: Light mode token values & bridge fallbacks)
├── theme-dark.css        (Layer 2b: Dark mode token values & bridge fallbacks)
├── components.css        (Layer 3: Semantic component classes, typography utilities, 5-state controls)
├── layout.css            (Layer 4: Shell containers, single sidebar, topbar, responsive workspace layout)
├── screens/              (Layer 5: Modular screen stylesheets: auth, home, graph, cpu, datasets, account)
└── app.css               (Layer 6: Universal JavaFX control defaults and transparency)
```

---

## 3. Stylesheet Load Order

Managed deterministically and atomically in [ThemeManager.java](file:///d:/AlgoVisual/src/main/java/com/algorithmstudio/util/ThemeManager.java) via `Scene.getStylesheets().setAll(...)`:

| Order | Stylesheet | Role | Scope |
|:---:|:---|:---|:---|
| 1 | `theme.css` | Foundation Tokens & Defaults | Declares all `-color-*` tokens on `.root`, disables Modena faint focus, sets Segoe UI typography fallback, provides bridge aliases. |
| 2 | `theme-light.css` OR `theme-dark.css` | Active Theme Palette | Overrides `-color-*` tokens with concrete theme colors. Synchronizes `.theme-light` / `.theme-dark` and `.profile-soft` on root. |
| 3 | `components.css` | Semantic Component Classes | Reusable styles for buttons, text fields, combos, segmented controls, badges, cards, data tables, typography scale. |
| 4 | `layout.css` | Structural Shell Layout | Standard styles for `.app-shell`, single sidebar (`.sidebar-modern`), `.topbar`, `.workspace-container`, and breadcrumbs. |
| 5 | `screens/*.css` | Modular Screen Styles | Screen-specific rules for `auth.css`, `home.css`, `graph.css`, `cpu.css`, `datasets.css`, `account.css`. |
| 6 | `app.css` | Global Control Defaults | ScrollPane/ScrollBar transparency and ContextMenu/MenuItem defaults. |

---

## 4. Color Tokens (JavaFX Looked-Up Colors)

All color tokens are declared on `.root` and resolved dynamically by JavaFX CSS. **No Web CSS custom properties (`--foo`) are used**.

### 4.1 Base Semantic Tokens

| Token Name | Light Theme Value | Dark Theme Value | Usage Description |
|:---|:---:|:---:|:---|
| `-color-bg-window` | `#F5F6F8` | `#121417` | Window background / outermost shell backdrop |
| `-color-bg-surface` | `#FFFFFF` | `#1A1D21` | Sidebar, main card containers, panels |
| `-color-bg-base` | `#F8F9FA` | `#16181C` | Canvas backdrop, editor background, workspace viewport |
| `-color-bg-raised` | `#FFFFFF` | `#22262C` | Floating popovers, tooltips, dialogs, active modals |
| `-color-bg-control` | `#FFFFFF` | `#22262C` | Default input fields, unselected buttons, combo boxes |
| `-color-bg-control-hover` | `#F0F2F5` | `#2C3138` | Hover background for secondary/icon controls |
| `-color-bg-control-pressed` | `#D4D4D4` | `#28282B` | Pressed tactile background for controls |
| `-color-bg-selection` | `#E3EDFD` | `#1B3252` | Selected list/table item background |
| `-color-border` | `#D6DAE1` | `#2D323B` | Control borders, input strokes, panel outlines |
| `-color-separator` | `#E5E8ED` | `#22262C` | Subtle dividers, horizontal rules, table grid lines |
| `-color-focus` | `#3366FF` | `#4B7BFF` | Accessible keyboard focus ring |
| `-color-fg-strong` | `#111827` | `#F0F3F8` | Primary headings, active item labels, emphasized metrics |
| `-color-fg-default` | `#2D3748` | `#C9D1D9` | Standard body text, control labels, table content |
| `-color-fg-muted` | `#64748B` | `#8B949E` | Secondary captions, helper hints, breadcrumb roots |
| `-color-fg-disabled` | `#A0AEC0` | `#484F58` | Disabled text, inactive icons |
| `-color-fg-on-accent` | `#FFFFFF` | `#FFFFFF` | Text rendered on filled accent surfaces |
| `-color-accent-fill` | `#2B5CE6` | `#3B6DF6` | Primary button fill, active tab indicators, key accents |
| `-color-accent-hover` | `#224CC0` | `#5280F8` | Hover state for accent elements |
| `-color-accent-pressed` | `#1A3B99` | `#2A57D0` | Pressed / armed state for accent elements |
| `-color-accent-fg` | `#2B5CE6` | `#4B7BFF` | Accent colored text, active link items |
| `-color-success` | `#1A7F37` | `#89D185` | Success status, execution completed, valid syntax |
| `-color-success-bg` | `#E8F5E9` | `#15382E` | Success badge background tint |
| `-color-warning` | `#946800` | `#CCA700` | Warning badges, pending state, notice highlights |
| `-color-warning-bg` | `#FFF8E1` | `#3B2D1D` | Warning badge background tint |
| `-color-danger` | `#C72E0F` | `#F48771` | Errors, failed test cases, destructive actions |
| `-color-danger-bg` | `#FFEBEE` | `#3B1E25` | Danger badge background tint |
| `-color-info` | `#08727E` | `#79D5DA` | Informational callouts, hint badges |
| `-color-info-bg` | `#E6F6F8` | `#14383C` | Info badge background tint |

### 4.2 Legacy Compatibility Bridges
To prevent unmigrated screens from breaking, legacy token names are aliased directly to the new semantic tokens in `theme.css`:
- `-fx-color-bg: -color-bg-base;`
- `-fx-color-surface: -color-bg-surface;`
- `-fx-color-border: -color-border;`
- `-fx-color-text: -color-fg-default;`
- `-fx-color-text-muted: -color-fg-muted;`
- `-fx-color-primary: -color-accent-fill;`
- `-fx-color-danger: -color-danger;`
- `-fx-color-success: -color-success;`
- `-fx-color-warning: -color-warning;`

---

## 5. Typography Roles (UI-12.2 Standardized)

System font stack adheres to:
```css
/* UI Sans-Serif Stack */
-fx-font-family: "Segoe UI Variable Text", "Segoe UI Variable", "Segoe UI", "SF Pro Text", -apple-system, sans-serif;

/* Technical Monospace Stack (Graph/CPU editors) */
.mono-font, .graph-payload-input, .cpu-payload-input {
    -fx-font-family: "Cascadia Code", "Consolas", "JetBrains Mono", monospace;
    -fx-font-size: 13px;
    -fx-font-weight: normal;
}
```
*Note*: No external font dependencies or webfont downloads are bundled. The stack uses native system fonts. Segoe UI provides first-class support on Windows with complete coverage for Vietnamese diacritics.

| Role | CSS Selector | Font Size | Weight | Line Height / Tracking | Usage |
|:---|:---|:---:|:---:|:---|:---|
| **Page Title** | `.page-title`, `.h1`, `.auth-title` | `24px` | Bold (`700`) | Strong tonal contrast (`-color-fg-strong`) | Screen header, top-level view name |
| **Section Title** | `.section-title`, `.h2` | `16px` | Semi-bold (`600–700`) | Medium contrast (`-color-fg-strong`) | Card headers, panel sections, inspector groups |
| **Body / Input / Label** | `.body-text`, `.field`, `.text-field`, `.nav-button`, `.auth-field-label` | `13px` | Normal/Medium (`400–500`) | Standard readable contrast (`-color-fg-default`) | Standard form controls, descriptions, sidebar items, table rows |
| **Caption / Meta / Badge** | `.caption`, `.badge`, `.breadcrumb-label`, `.nav-section-label` | `12px` | Normal/Semi-bold (`400–600`) | Subtle secondary contrast (`-color-fg-muted`) | Timestamps, status hints, badges, breadcrumbs |
| **Technical Code Input** | `.graph-payload-input`, `.cpu-payload-input` | `13px` | Normal (`400`) | Monospace, padding 10px 12px | Graph and CPU JSON structured inputs |

> [!NOTE]
> **Zero 11px Rule**: All active 11px typography has been replaced with the 12px minimum floor across the entire codebase.

---

## 6. Radius System

Corner radii are standardized to a strict harmonic scale. Every element with a background and border must synchronize `-fx-background-radius` and `-fx-border-radius`:

| Token | Radius Value | Applied Components |
|:---|:---:|:---|
| **XS** | `4px` | Badges, tags, small status indicators |
| **SM** | `6px` | Compact buttons (`.btn-compact`), icon buttons (`.btn-icon`), segmented items |
| **MD** | `8px` | Standard buttons (`.btn-primary`, `.btn-secondary`), text fields (`.field`), combo boxes (`.combo-field`) |
| **LG** | `12px` | Cards, surfaces (`.surface`), workspace containers |
| **XL** | `16px` | Floating dialogs, popovers, modal windows (`.dialog-surface`) |
| **Full** | `999px` | Pill buttons, circular avatars, toggle switches |

---

## 7. Density & Sizing Grid

The system follows a strict **4pt base rhythm**:
`4px` / `8px` / `12px` / `16px` / `24px` / `32px`.

### Standard Control Heights:
- **Standard Controls**: `32px` min-height (`.btn-primary`, `.btn-secondary`, `.field`, `.combo-field`).
- **Compact Controls**: `28px` min-height (`.btn-compact`, table inline actions).
- **Icon-Only Buttons**: `28×28px` min-size (`.btn-icon`) with centered SVG or text glyph.
- **Table / List Rows**: `32px` fixed cell height.

---

## 8. Focus System

Modena's default fuzzy outer glow is disabled on `.root`:
```css
.root {
    -fx-focus-color: transparent;
    -fx-faint-focus-color: transparent;
}
```

Accessible, sharp keyboard focus is implemented via `:focused` selectors using concentric inset borders:
```css
.btn-primary:focused,
.btn-secondary:focused,
.field:focused,
.combo-field:focused {
    -fx-border-color: -color-focus;
    -fx-border-width: 1.5px;
    -fx-border-insets: -1px;
}
```
- **Zero layout shift**: Insets prevent control dimensions from expanding on focus.
- **High visibility**: Tested on both Light and Dark surfaces.
- **JavaFX 17 compatibility**: Implemented with standard `:focused` pseudo-class (no unsupported `:focus-visible`).

---

## 9. Component System & Interaction Catalog

All interactive controls provide consistent, complete feedback across 5 standard states:
1. **Default**: Resting state with balanced tonal contrast.
2. **Hover** (`:hover`): Subtle background or text brightness shift (no layout expansion).
3. **Focused** (`:focused`): Concentric keyboard focus ring (`-color-focus` inset border).
4. **Pressed / Armed** (`:pressed`, `:armed`): Visual sink via darkened or saturated tonal fill.
5. **Disabled** (`:disabled`): `0.4`–`0.45` opacity, de-saturated text, no hover/press response.

### 9.1 Buttons
- `.btn-primary`: Accent filled button (32px, 8px radius) reserved strictly for the primary action per view (e.g. "Run Simulation", "Sign In").
- `.btn-secondary`: Outlined / control-background button (32px, 8px radius) for secondary tasks ("Reset", "API Contract").
- `.btn-tertiary`: Ghost / flat button (32px, 8px radius) with transparent resting fill, highlighting on hover ("View Logs").
- `.btn-danger`: Destructive action button (32px, 8px radius, `-color-danger` fill) for permanent operations ("Delete Dataset").
- `.btn-icon`: Standard icon button (32×32px, min 28×28px, 6px radius) for toolbars and actions. Must have tooltip/accessibleText.
- `.btn-icon-subtle`: Compact borderless icon button (28×28px, 6px radius) for inline dismiss or disclosure actions.

### 9.2 Form Controls
- `.field`, `.text-field`: Standard single-line input (32px height, 8px radius, `-color-bg-surface` fill, `-color-border` stroke).
- `.field-error`: Input with validation failure (1.5px `-color-danger` border, red focus ring).
- `.field-helper-error`: 12px caption displayed directly below `.field-error` with `-color-danger` text.
- `.password-field`: Obscured input (32px height, 8px radius) matching standard field properties.
- `.search-field`: Full pill search input (32px height, 999px radius, search icon padding, prompt text in `-color-fg-muted`).
- `.text-area-field`: Multi-line text input (8px radius, clean scroll viewport, `-color-bg-surface` content).
- `.combo-field`, `.combo-box`: Dropdown control (32px height, 8px radius) with themed arrow button and elevated popup list view.

### 9.3 Segmented Control
- `.segmented-control`, `.segmented-box`: Container (8px radius, 2px padding, `-color-bg-control` fill).
- `.segmented-item`, `.segmented-btn`: ToggleButton item (6px radius concentric to container, 12px font, `:selected` with `-color-bg-base`, soft shadow, zero web tab underlines).

### 9.4 Navigation Items
- `.nav-item`: Sidebar link (6px radius, 13px font, left icon gap 8px, hover `-color-bg-control-hover`).
- `.nav-item-selected`, `.nav-item-active`: Tonal active item (`-color-bg-control` fill, `-color-accent-fg` label/icon, bold).
- `.nav-item-icon`: 16×16px centered icon slot.
- `.nav-section-label`: 12px bold caption (`-color-fg-muted`) for sidebar grouping headers.

### 9.5 Badges & Status Indicators
- `.badge`, `.status-badge`: Full pill indicator (999px radius, 12px bold font, padding 3px 10px).
- `.badge-neutral`: Neutral tag with `-color-bg-control` and `-color-fg-muted`.
- `.badge-success`, `.badge.success`: Success indicator with `-color-success-bg` tint and `-color-success` text.
- `.badge-warning`, `.badge.warning`: Warning indicator with `-color-warning-bg` tint and `-color-warning` text.
- `.badge-danger`, `.badge.danger`: Error indicator with `-color-danger-bg` tint and `-color-danger` text.
- `.badge-info`, `.badge.info`: Informational indicator with `-color-info-bg` tint and `-color-info` text.
*Accessibility Rule*: Badges must always combine text/icon with color, never color alone.

### 9.6 Data Table
- `.data-table`: Clean TableView (8px radius, `-color-bg-surface` fill, `-color-border` stroke).
- Headers: 12px bold label in `-color-fg-muted`, bottom border in `-color-border`.
- Rows: 32px fixed height, bottom `-color-separator` line, hover highlight in `-color-bg-control-hover`.
- Selection: Concentric 6px radius selection pill (`-color-accent-fill`, `-color-fg-on-accent` text).
- Placeholders: Centered 13px label in `-color-fg-muted`.

### 9.7 List-Style Rows
- `.list-row`: Horizontal row primitive (8px radius, padding 8px 12px, hover highlight).
- `.list-row-selected`: Tonal selected state.
- `.list-row-leading`: Left icon, checkbox, or avatar slot (min-width 24px).
- `.list-row-content`: VBox center with title and caption.
- `.list-row-trailing`: Right action button or metadata badge slot.

### 9.8 Dialog & Modal Surfaces
- `.modal-backdrop`: Screen dimming layer (`rgba(0, 0, 0, 0.45)`).
- `.dialog-surface`, `.modal-card`: Elevated container (16px radius, `-color-bg-raised`, 28px blur shadow).
- `.dialog-title`, `.modal-title`: 16px bold title (`-color-fg-strong`).
- `.dialog-body`, `.modal-body`: Content container with 12px spacing.
- `.dialog-actions`, `.modal-actions`: Right-aligned HBox with 10px spacing and primary/secondary button slots.

### 9.9 State Primitives (Empty / Loading / Error)
- `.state-container`: Centered VBox with 12px vertical spacing and 32px padding.
- `.state-title`: 14px bold heading.
- `.state-message`: 13px body text in `-color-fg-muted` (max-width 420px).
- `.state-action`: Primary/secondary call to action button.
- `.loading-region`: Centered container with standard `ProgressIndicator`.
- `.error-region`: Tinted container (8px radius, `-color-danger-bg` fill, `-color-danger` border).
- `.empty-region`: Dashed border container (8px radius, 1px dashed `-color-border`) for zero-data states.

### 9.10 Toolbar & Section Headers
- `.section-header`: Clean horizontal bar with `.section-header-title` (14px bold) and right-aligned `.section-header-actions`.
- `.toolbar`: Rounded chrome container (8px radius, 6px padding, `-color-bg-surface` fill, `-color-border` stroke).
- `.toolbar-group`: Sub-group of icon buttons with 4px spacing.
- `.toolbar-separator`: 1px vertical separator line in `-color-separator`.

### 9.11 Anti-Patterns & Constraints
- **Never use `cursor: hand`**: Desktop JavaFX applications preserve standard platform pointer dynamics.
- **Never mix radius scales**: Adhere strictly to 6px, 8px, 12px, 16px, or 999px.
- **Never inline colors**: Reference `-color-*` looked-up tokens; do not declare raw hex codes in component rules.
- **Never rely on color alone**: Status indications must always feature text or glyph signals alongside color.

---

## 10. Light/Dark Mode Behavior

- Dynamic switching is triggered via `ThemeManager.toggleTheme()` or `ThemeManager.applyTheme("light"|"dark")`.
- **Zero Scene Recreation**: Theme switches update scene stylesheets in-place without rebuilding stage graphs or resetting scroll positions.
- **Deduplication Safeguard**: `ThemeManager` uses `currentScene.getStylesheets().setAll(sheets)` ensuring zero stylesheet duplication when toggling repeatedly.
- **Root Class Synchronization**: The root node is kept synchronized with `.profile-soft`, `.theme-light`, or `.theme-dark`.

---

## 11. Legacy Compatibility Strategy

To ensure zero downtime and prevent regression in existing screens during incremental migration:
1. **Transitional Compatibility**: `app.css` is retained as Layer 5 in the stylesheet cascade.
2. **Token Bridging**: Old token names (`-fx-color-bg`, `-fx-color-surface`, etc.) are mapped to new semantic tokens so unmigrated screens adapt naturally to the new palette.
3. **No Blanket Deletions**: Existing legacy classes (`.card`, `.btn`, `.result-box`, `.nav-button`) remain active until targeted for screen-level migration in subsequent tasks (UI-02 through UI-08).

---

## 12. Examples: FXML Class Usage

### Standard Primary & Secondary Action Bar
```xml
<HBox spacing="8" alignment="CENTER_LEFT">
    <Button text="Run Simulation" styleClass="btn-primary" />
    <Button text="Reset Graph" styleClass="btn-secondary" />
    <Button fx:id="btnSettings" styleClass="btn-icon">
        <graphic>
            <SVGPath content="M..." />
        </graphic>
    </Button>
</HBox>
```

### Search Field with Badge
```xml
<HBox spacing="12" alignment="CENTER_LEFT">
    <TextField promptText="Search algorithm..." styleClass="field" prefWidth="240" />
    <Label text="LIVE" styleClass="badge, badge-success" />
</HBox>
```

### Content Card / Surface
```xml
<VBox styleClass="surface" spacing="12" padding="16">
    <Label text="Algorithm Execution Trace" styleClass="section-title" />
    <Label text="Step 4: Dijkstra relaxation in progress..." styleClass="body-text" />
    <Label text="Elapsed: 124ms" styleClass="caption" />
</VBox>
```

---

## 13. Rules for Future Migration Tasks (UI-02 → UI-08)

1. **Strictly No Inline Styles**: Do not use `style="-fx-..."` in FXML files. Add semantic classes in `components.css` or `layout.css`.
2. **Follow Radius Scale**: Only use 4px, 6px, 8px, 12px, 16px, or 999px. Synchronize background and border radii.
3. **Preserve Height Density**: TextFields, ComboBoxes, and Buttons must use 32px height (or 28px for compact).
4. **Use Token Palette**: Do not declare raw hex codes (`#123456`) in component rules. Reference `-color-*` looked-up tokens.
5. **No Unsupported Web CSS**: Never introduce `--var`, `color-mix()`, `calc()`, `transition: all`, or `:focus-visible`.
6. **No Heavy External Libraries**: Maintain pure JavaFX CSS with `IconHelper` and standard controls.

---

## 14. Known Limitations of JavaFX 17 CSS

- **No CSS Custom Properties (`--variable`)**: JavaFX CSS uses looked-up colors declared on `.root` without double dashes.
- **No CSS Transitions / Animations**: Transitions must be driven programmatically via JavaFX `FadeTransition`, `Timeline`, or `TranslateTransition`.
- **No `:focus-visible` Pseudo-Class**: Supported pseudo-class is `:focused`.
- **No Sub-pixel Box Shadow Blurs**: JavaFX `DropShadow` effect should only be applied to floating overlay surfaces, not general buttons.
- **Case-Insensitive Looked-up Color Resolution**: Token names must be uniquely identifiable to prevent ambiguous resolution.

---

## 15. Main Shell Desktop Architecture (UI-03)

The application shell establishes an Apple-inspired desktop productivity workspace built around five distinct functional zones:

```
+---------------------------------------------------------------------------------------------------+
|  Topbar (44px): [Sidebar Toggle] | THUẬT TOÁN STUDIO / Breadcrumb         [API] [Theme] [Account]  |
+---------+--------------------+--------------------------------------------------------------------+
| Activity| Contextual Sidebar | Inset Workspace Frame (12px Radius, 8px Margin)                    |
| Rail    | (230px, Collapsible|                                                                    |
| (52px)  |  via Ctrl+B):      |   +------------------------------------------------------------+   |
|         |                    |   |                                                            |   |
| [Brand] | [Module Title]     |   |                                                            |   |
| [Home]  | - Bắt đầu          |   |                 Active View Content                        |   |
| [Overv] | - Tổng quan        |   |           (Landing / Graph / CPU / Datasets)               |   |
| [Graph] | - Đường đi ngắn    |   |                                                            |   |
| [CPU]   | - Lập lịch CPU     |   |                                                            |   |
| [Data]  | - Bộ dữ liệu       |   +------------------------------------------------------------+   |
| ...     | - Tài khoản        |                                                                    |
| [User]  |                    |                                                                    |
+---------+--------------------+--------------------------------------------------------------------+
|  Status Bar (26px): [● API Server sẵn sàng]                   Algorithm Studio v1.0.0 • Desktop    |
+---------------------------------------------------------------------------------------------------+
|  Modal Overlay (StackPane z-order: Top, 100% Window Coverage, Solid on Unauthenticated)          |
+---------------------------------------------------------------------------------------------------+
```

### 15.1 Activity Rail
- **Width**: Strictly fixed at `52px` (`-fx-pref-width: 52px; -fx-min-width: 52px; -fx-max-width: 52px;`).
- **Permanence**: Permanently visible across all desktop window sizes (960×600 up to 1920×1080).
- **Controls**: Standardized 36×36px button targets (`.rail-btn`) with 8px corner radius.
- **Selection Visual**: Tonal resting highlight (`-color-bg-control` with 1px border), avoiding heavy full-blue saturation.
- **Accessibility**: All rail icon buttons MUST declare `<Tooltip>` and `accessibleText`.

### 15.2 Contextual Sidebar
- **Width**: `230px` default expanded width.
- **Collapsible**: Smoothly collapses to `0px` (`visible=false; managed=false;`) when toggled.
- **Keyboard Shortcut**: `Shortcut+B` (`Ctrl+B` on Windows/Linux, `Cmd+B` on macOS) triggers immediate toggle via scene event filter.
- **Responsive Auto-collapse**: When the window is resized below `1080px`, the contextual sidebar automatically collapses to preserve workspace width. If the user explicitly toggles the sidebar, their manual preference is preserved.

### 15.3 Top Bar (44px)
- **Height**: Compact `44px` height (`-fx-min-height: 44px; -fx-pref-height: 44px;`).
- **Hierarchy**: Left region hosts the sidebar toggle button, separator, and breadcrumb label. Right region hosts global actions (`btnApiContract`, `btnThemeToggle`, and `accountTrigger`).
- **Account Trigger**: Dropdown menu opens downward (`Side.BOTTOM`) directly beneath the trigger.

### 15.4 Inset Workspace Frame
- **Soft Profile Inset**: Content sits inside an 8px padded margin with an inner 12px rounded container (`-color-bg-base` fill, `-color-separator` border).
- **Viewport Independence**: The inner frame hosts `contentScrollPane` and `contentArea`, ensuring child views cleanly fill the space without layout shifts or outer shell clipping.

### 15.5 Bottom Status Bar (26px)
- **Height**: Compact `26px` bar (`-fx-min-height: 26px; -fx-pref-height: 26px;`).
- **Purpose**: Displays system connection status (`serverStatusBox` with animated/tinted status dot) and client metadata.
- **Separation of Concerns**: Transient user notifications or form validation messages are strictly prohibited from polluting the status bar.

### 15.6 Modal Overlay Preservation
- **Backdrop**: Full window coverage via root `StackPane` z-order.
- **Solid Mode**: If the user is unauthenticated, `modalOverlay` receives `.modal-overlay-solid`, completely obscuring the dashboard until authenticated.
- **Interaction**: Dismissible via ESC or backdrop click if authenticated; strictly non-dismissible if unauthenticated.

---

## 16. Authentication & Login Desktop System (AUTH Rebuild)

The authentication system provides a unified, desktop-first visual language across both the standalone Login window and the in-app Auth Modal.

```
┌──────────────────────────────────────────────┐
│                                              │
│               [ Brand Mark ]                 │
│              Algorithm Studio                │
│         VISUAL ALGORITHM WORKSPACE           │
│                                              │
│        [  Đăng nhập  |   Đăng ký   ]         │
│                                              │
│  Chào mừng trở lại                           │
│  Đăng nhập để vào không gian làm việc.       │
│                                              │
│  Username                                    │
│  [ demo                                   ]  │
│                                              │
│  Password                                    │
│  [ ••••••••                               ]  │
│                                              │
│  [               →] Đăng nhập             ]  │
│                                              │
│  ⓘ Tài khoản demo: demo / demo123           │
│                                              │
│   Algorithm Studio v1.0 • Desktop Client     │
└──────────────────────────────────────────────┘
```

### 16.1 Geometry, Window Bounds & Form Hierarchy
- **Responsive Window Sizing (2/3 Rule)**: The authentication window dynamically bounds itself to a maximum of 2/3 of the active display's visual area (max 1040x680), with safe floor constraints (720x480).
- **True Centering**: Window position (`x`/`y`) is calculated explicitly against the selected screen's visual bounds (omitting the taskbar).
- **Compact Height Mode**: Below `560px` in scene height, the `.compact-height` trigger activates, fluidly reducing internal VBox spacing and padding to prevent form truncation.
- **Panel Surface**: `.auth-panel` uses a 12px corner radius, standard 24px padding (16px in compact mode), `-color-bg-base` fill, and a delicate 1px `-color-separator` border.
- **Brand Deference**: Compact 32×32px brand badge with vector SVG icon, 14px Semibold title. Avoids oversized hero images or decorative glass.
- **Form Typography**: Page Title at 24px Bold, succinct 13px muted subtitle. Field labels at 12px Bold with 4px gap to inputs. Button height fixed at 36px.

### 16.2 Segmented Mode Switching
- **Mechanism**: A unified `.auth-segmented-box` houses `tabLogin` and `tabRegister`. Styled as a tonal pad (padding 3px, `-color-bg-control` fill). Active segments rely on subtle shadow and bold typography rather than heavy borders.
- **Minimal Layout Shift**: Register mode places Username and Password side-by-side in a 2-column grid, matching the row count of the Login form and preventing layout jumping.
- **Focus Management**: Switching to Login automatically focuses `loginUsername`; switching to Register focuses `regUsername`.

### 16.3 Field System & Validation
- **Field Height**: 36px height on TextFields, PasswordFields, ComboBoxes, and DatePickers with 8px corner radius.
- **Spacing Grid**: 16px between field groups, 20px margin before the primary action button.
- **Labels**: High-contrast 12px bold labels positioned 4px above each field. Stripped of unnecessary asterisks.
- **Feedback**: Inline feedback utilizes `.auth-error-msg` (`-color-danger`) and `.auth-success-msg` (`-color-success-ink`), completely eliminating inline CSS mutations.

### 16.4 Keyboard Navigation Flow
- **Login**: `loginUsername` [Enter] -> `loginPassword` [Enter] -> `handleLogin()`.
- **Register**: `regUsername` [Enter] -> `regPassword` [Enter] -> `regFullName` [Enter] -> `handleRegister()`.

### 16.5 Auth Modal Dialog
- **Dialog Surface**: `.auth-modal` styled with 16px radius, 460px width, and content-fitted height (`maxHeight="-Infinity"`).
- **Header**: Includes `iconModalHead` badge, title, subtitle, and an accessible `btnCloseModal` with `<Tooltip>` and `accessibleText`.

---

## 17. Landing & Overview Workspace Patterns

### 17.1 Landing Workspace Architecture
The Landing view is transformed from a marketing/web-style hero banner into an intentional, desktop-first workspace portal:
- **Header**: Minimalist page header featuring an uppercase category tracker (`LỚP TRỰC QUAN CLIENT`), standard 20px `.page-title` (`Không gian làm việc Algorithm Studio`), and concise purpose subtitle.
- **Two-Column Optical Balance**:
  - **Left Primary Column (`HBox.hgrow="ALWAYS"`)**: Houses quick module launchers and the recent sessions container.
  - **Right Visual Accent Card (`.landing-artwork-card`, width 280px, <=30% viewport)**: De-emphasizes the historical hero graphic (`graph-hero.png`) by framing it within a subtle 8px border (`.landing-artwork-frame`) as a technical system preview rather than a dominant background banner.
- **Quick Action Launcher Cards**:
  - Two parallel cards (`.landing-action-card`) for the two core modules: *Graph Theory Analysis* and *CPU Scheduling Simulation*.
  - Strict action hierarchy: Graph has `.btn-primary` (accent filled); CPU has `.btn-secondary` (subtle border/tonal), preventing competing primary buttons.
  - Hover feedback: cards subtly adjust background to `-color-bg-control-hover` and border to `-color-border`.

### 17.2 Overview Workspace Summary
The Overview screen replaces the legacy BI dashboard "metric card wall" with a calm, scannable workspace digest:
- **Top Summary Chips (`.overview-kpi-chip`)**: Compact horizontal summary row displaying system problem counts, loaded algorithms, and architecture model in small 12px pill chips without excessive visual weight.
- **Primary Module Cards (`.overview-card`)**:
  - Each module card provides a section header with icon box, title, subtitle, and status badge (`.status-badge.success`).
  - **Inline Metric Strip (`.overview-metric-strip`)**: Eliminates nested card-in-card containers. Key metrics (Đỉnh, Cạnh, Thuật toán, Chi phí / Tiến trình, Thuật toán, Quantum, TG chờ TB) are arranged inline with vertical dividers (`Separator`) and clean key-value pairs (`.overview-metric-key` and `.overview-metric-val`).
  - **Execution Path / Timeline Chip**: Monospace pill (`.overview-chip.mono-font`) showing the current algorithmic result path (`A → C → F → J → L` or `Gantt timeline 0 → 25`).
  - Module action button: `.btn-primary` navigates directly into the respective workspace.
- **System Readiness & Activity Table (`.activity-summary-table`)**:
  - Structured list rows (`.list-row`) displaying the status of the Graph Engine, CPU Scheduling Engine, and Dataset Store.
  - High-clarity status badges (`.status-badge.success` "Sẵn sàng" and `.status-badge.info` "Đã nạp") paired with micro SVG glyphs.

### 17.3 Quick Action Rules
1. **Count Limit**: Maximum 2 quick actions per workspace section to avoid decision fatigue.
2. **Hierarchy**: Exactly one `.btn-primary` per visual grouping; secondary actions must use `.btn-secondary` or `.btn-tertiary`.
3. **Navigation Integration**: All actions must dispatch via `AppState.getInstance().navigateTo(route)` to ensure consistent MainController routing, view caching, and Activity Rail synchronization.

### 17.4 Recent Work & Empty State Pattern
- **Authenticity Discipline**: In the absence of a persisted recent sessions model, the workspace must NOT fabricate fake history rows.
- **Intentional Empty State**: Uses `.state-container.landing-empty-box` with a soft circle icon, explicit message ("Chưa có phiên làm việc gần đây"), and a clear secondary route button ("Kho dữ liệu mẫu") leading into datasets.

### 17.5 Metric Simplification Rules
- **Flat Presentation**: Never nest cards inside cards for simple metrics.
- **Inline Strips**: Group related metrics in a single horizontal strip with subtle vertical separators.
- **Typography Scale**: Metric values use 13px bold `-color-fg-strong`; metric keys use 12px `-color-fg-muted`. No oversized 28px/36px BI typography.
- **Data Integrity**: Preserve existing engine calculation values; do not invent hardcoded analytics or fake telemetries.

---

## 18. Graph Analytical Workspace Patterns

### 18.1 Analytical Workspace Architecture
The Graph view is structured as a dedicated desktop analytical workspace:
- **Top Header (`.graph-header`)**: Compact header containing context category tracker (`PHÂN TÍCH THUẬT TOÁN ĐỒ THỊ`), 20px `.page-title` (`Đường đi ngắn nhất`), concise subtitle, and right-aligned compact KPI chips (`.graph-kpi-chip`: Đỉnh, Cạnh, Chi phí).
- **Split Workspace Layout (`.graph-main-split`)**:
  - **Left Configuration Inspector (`.graph-inspector`)**: Fixed-width (~280–310px) configuration panel containing all data import, query parameters, payload editing, and execution triggers.
  - **Center/Right Visualization Pane (`.graph-visualization`)**: Occupies remaining viewport (`HBox.hgrow="ALWAYS"`, `VBox.vgrow="ALWAYS"`), making the graph canvas the primary focal point of the screen.

### 18.2 Configuration Inspector Pattern
- **Single Tonal Surface**: Eliminates card-in-card nesting. The inspector is rendered on `-color-bg-surface` with 12px radius and 1px separator border.
- **Independent Scrolling**: Wrapped in a dedicated `ScrollPane` (`.graph-inspector-scroll`, `fitToWidth="true"`, `vbarPolicy="AS_NEEDED"`), ensuring that parameter adjustments never force the canvas or main shell to scroll.
- **Structured Sections**:
  - *Data Import*: Compact desktop upload container (`.graph-upload-box`) with browse button (`.btn-secondary`), replacing oversized web dropzones.
  - *Query Parameters*: Clean 2-column grid for source and destination nodes, followed by algorithm and mode selectors.
  - *Primary Action*: Exactly one `.btn-primary` button ("Gửi yêu cầu") paired with a secondary reset button ("Khôi phục dữ liệu mẫu").

### 18.3 Visualization-First Layout & Dynamic Scaling
- **Canvas Viewport Frame (`.graph-canvas-frame`)**: Soft-profile 8px frame housing `graphCanvasContainer`.
- **Dynamic Vector Scaling**: `GraphCanvas` utilizes a 2D `Scale` transform around `(0, 0)` combined with dynamic centering in `layoutChildren()`. The entire 12-node topology (spanning ~1180×580 bounds) scales fluidly between 0.40× and 1.30× to fit the available viewport:
  - Eliminates legacy inner horizontal ScrollPanes.
  - Ensures all 12 nodes (A through L) and edge weights remain fully visible and centered across all supported screen sizes (from 960×600 compact desktop to 1920×1080 wide screens).
  - Preserves exact node coordinates, edge connections, weights, and rendering logic.

### 18.4 Result Strip Pattern
- **Flat Inline Summary (`.graph-result-strip`)**: Replaces disconnected mini-card grids with a unified horizontal strip located beneath the canvas.
- **Content Hierarchy**:
  - Key-value metric pairs: Thuật toán, Điểm nguồn, Điểm đích, Tổng chi phí (highlighted with `-color-accent-fill`).
  - Monospace path badge (`.graph-path-chip`): Displays complete path traversal (`A → C → E → F → H → I → J → L`) cleanly formatted in a pill container.

### 18.5 Advanced JSON Disclosure
- **De-emphasized Visibility**: The raw JSON payload (`graphPayload`) is enclosed inside an expandable `TitledPane` (`.graph-advanced-pane`, collapsed by default).
- **Desktop Monospace Editing**: When opened, provides full editing capabilities using monospace typography without displacing the graph canvas or cluttering the primary workflow.

### 18.6 Visualization Color Guidance
- **Default Nodes (`.graph-node`)**: Neutral surface fill (`-color-bg-surface`), crisp 2px border (`-color-border`), and subtle drop shadow. Label text in high-contrast `-color-fg-strong`.
- **Path Highlight Nodes (`.graph-node-path`)**: Tonal accent background tint (`-fx-color-accent-soft`), prominent 2.5px accent border (`-color-accent-fill`), accent label text (`-color-accent-fg`), and soft glow effect.
- **Edges (`.graph-edge`)**: Neutral 2px grey vector lines (`-color-border`).
- **Path Highlight Edges (`.graph-edge-path`)**: Solid 4px accent stroke (`-color-accent-fill`).
- **Weight Badges (`.graph-weight-badge`)**: Crisp 6px radius pills displaying legible 11px muted numbers (`-color-fg-muted`).
---

## 19. CPU Scheduling Workspace Patterns

### 19.1 Analytical Workspace Architecture
The CPU Scheduling screen (`cpu.fxml`) is designed as a desktop analytical workspace:
- **Top Header (`.cpu-header`)**:
  - Compact title hierarchy: 20px `.h2` (`Lập lịch CPU`) paired with concise descriptive subtitle.
  - KPI Summary Chips (`.cpu-kpi-chip`): 3 compact pill badges (`cpuProcessCount`, `cpuQuantumMetric`, `avgWaitMetric`) anchored top-right for quick at-a-glance status.
- **Split Workspace Layout (`.cpu-main-split`)**:
  - **Left Scheduling Inspector (`.cpu-inspector`)**: Narrow, focused configuration column (280–310px width) housing algorithm selection, dynamic parameters, payload input, and actions.
  - **Center/Right Analytical Pane (`.cpu-visualization`)**: Fluid analytical area (`HBox.hgrow="ALWAYS"`) containing the Gantt timeline, metrics summary strip, and process result table.

### 19.2 Scheduling Inspector Pattern
- **Flat Tonal Inspector**: Single unified container on `-color-bg-surface` with 12px border radius and 1px separator border, eliminating card-in-card nesting.
- **Independent Scrolling**: Wrapped in a dedicated `ScrollPane` (`.cpu-inspector-scroll`, `minWidth="280"`, `hbarPolicy="NEVER"`, `vbarPolicy="AS_NEEDED"`), ensuring that vertical parameters adjust without forcing outer window scroll.
- **Segmented Algorithm Selector**:
  - 4-column balanced `GridPane` housing `btnAlgFcfs`, `btnAlgSjf`, `btnAlgPriority`, `btnAlgRr` within `algToggleGroup`.
  - Styled with `.segmented-box, .segmented-control` and `.segmented-btn, .segmented-item`.
  - Zero web-style underlines; clear tonal selection background.
- **Dynamic Parameter Relevance**:
  - `txtQuantum` (Quantum time) automatically bound to active Round Robin state (`disableProperty().bind(btnAlgRr.selectedProperty().not())`).
  - `cmbPriorityMode` automatically bound to active Priority state (`disableProperty().bind(btnAlgPriority.selectedProperty().not())`).
- **Single Primary Action**:
  - Vibrant `.btn-primary` button ("Chạy lập lịch") with play icon.
  - Secondary reset button ("Khôi phục mặc định", `.btn-secondary`) with reset icon.

### 19.3 Gantt Timeline Visual Rules
- **Dominant Analytical Focus**: Positioned at the top of the right pane inside `.cpu-gantt-section` and framed by `.cpu-gantt-frame` on `-color-bg-base`.
- **Dynamic Sizing**: Track and timeline axis expand to fill available width via `setMaxWidth(Double.MAX_VALUE)`. Process blocks bind widths proportionally (`prefWidthProperty().bind(track.widthProperty().multiply(weight))`).
- **Restrained Scheduling Palette**:
  - Replaces legacy pastel hex colors (`#ececf1`, `#dceaf6`, etc.) with semantic theme tokens:
    - IDLE: `-color-bg-control` with muted label `-color-fg-muted`.
    - P1 / P4: `-fx-color-accent-soft` with accent text `-color-accent-fg`.
    - P2 / P6: `-color-info-bg` with info text `-color-info`.
    - P3: `-color-success-bg` with success text `-color-success`.
    - P5 / Others: `-color-warning-bg` with warning text `-color-warning`.
  - High contrast in both Light and Dark modes with zero white leaks.
- **Timeline Ruler**: Crisp time tick scale rendered below blocks using monospace typography with minimum 12px font size.

### 19.4 Metrics Strip Pattern
- **Inline Flat Summary (`.cpu-metrics-strip`)**: Compact 10px rounded bar placed immediately beneath the Gantt frame.
- **Inline Separators**: Vertical 1px hairline dividers (`.cpu-metric-sep`) separate analytical metrics:
  - Thời gian chờ TB (`valAvgWait`)
  - Hoàn tất TB (`valAvgCompletion`)
  - Thông lượng (`valThroughput`)
  - Makespan (`valMakespan`)
- **Typography Scale**: Labels in 12px `-color-fg-muted`, values in 14px bold `-color-fg-strong`.

### 19.5 Analytical Result Table Guidance
- **Analytical Growth**: Replaced legacy fixed 220px table height with fluid `VBox.vgrow="ALWAYS"` and `minHeight="160"`, allowing all process rows to be displayed simultaneously.
- **Data Alignment Discipline**:
  - Process identifier column (`colProcess`) is left-aligned (`-fx-alignment: CENTER-LEFT;`).
  - Numeric metrics columns (`colArrival`, `colBurst`, `colPriority`, `colCompletion`, `colWaiting`) are right-aligned (`-fx-alignment: CENTER-RIGHT;`).
- **Table Controls**: Header includes section icon, title, subtitle, and an accessible "Xuất CSV" secondary action (`btnExportCpu`) with tooltip.
- **Row Styling**: 32px standard row height, subtle selection tint, no horizontal scrollbars at standard desktop resolutions.

---

## 20. Datasets Library Workspace Patterns (UI-08)

### 20.1 Library Workspace Architecture
The Datasets view is structured as a dedicated desktop dataset catalog and sample library:
- **Top Header (`.datasets-header`)**: Compact header containing context category tracker (`THƯ VIỆN & MẪU KIỂM THỬ`), `LIVE SAMPLES` status tag, 20px `.page-title` (`Kho dữ liệu giải thuật`), descriptive subtitle, and dynamic total dataset count badge (`4 bộ dữ liệu`).
- **Library Toolbar (`.datasets-toolbar`)**: Single horizontal toolbar on `-color-bg-surface` with 10px corner radius and `-color-border` stroke:
  - *Segmented Category Filter*: Tonal segmented control (`Tất cả`, `Đồ thị`, `CPU`) providing instant, local presentation-level filtering across dataset groups.
  - *Search Bar*: Full pill input (`.search-field`, 32px height, 999px radius) for real-time case-insensitive filtering on dataset titles, algorithms, or metadata terms.
  - *Action Restraint*: Secondary action buttons (`+ Thêm Graph`, `+ Thêm CPU`) styled as `.btn-secondary, .btn-compact` to clearly communicate non-persistence placeholder status without dominating the primary visual hierarchy.

### 20.2 Dataset Row Pattern (`.dataset-row`)
- **Tonal List Row Hierarchy**: Replaces legacy disconnected card-in-card containers with fluid, horizontal rows on `-color-bg-surface` (8px radius, 1px `-color-border` stroke):
  - *Leading Glyph Slot (`.dataset-row-icon`)*: 36×36px rounded square with subtle category color tint (`.dataset-row-icon-graph` with `-color-info-bg`; `.dataset-row-icon-cpu` with `-color-success-bg`) and 16px vector icon.
  - *Content Center*:
    - Top row: 14px bold dataset title (`.dataset-name`) paired with a semantic algorithm badge (`.badge-info` for Dijkstra, `.badge-neutral` for Bellman-Ford, `.badge-success` for Round Robin, `.badge-warning` for Priority).
    - Middle row: 13px primary description (`.dataset-description`).
    - Bottom row: Structured metadata line (`.dataset-meta-row`) with 12px muted technical tags and bullet dividers.
  - *Trailing Action Slot (`.dataset-actions`)*: Dedicated right-anchored action area hosting `.btn-primary` ("Mở đồ thị", "Mở lập lịch") for direct workspace navigation or `.btn-secondary` ("Chia sẻ") for placeholder notices.
- **Hover & Interaction Feedback**: Rows gently elevate with `-color-bg-control-hover` and `-color-accent-fill` outline on hover.

### 20.3 Truthful Empty State Pattern (`.dataset-empty`)
- **Authenticity Discipline**: In the absence of matching datasets during filter or search operations, the catalog displays a dedicated `.dataset-empty` container (dashed border, 10px radius, `-color-bg-base` fill):
  - Centered 48×48px circular database glyph.
  - 14px bold title: "Không tìm thấy bộ dữ liệu phù hợp".
  - 13px muted message: "Không có bộ dữ liệu nào khớp với từ khóa tìm kiếm hoặc danh mục đang chọn."
  - Direct call-to-action button: "Xóa bộ lọc tìm kiếm" (`.btn-secondary, .btn-compact`) which clears the search input, restores the "Tất cả" category filter, and immediately repopulates all catalog rows.

---

## 21. Account & Dialogs Desktop Settings Patterns (UI-09)

### 21.1 Settings-Style Desktop Workspace Architecture
The Account screen transitions from a web-style 2-column card dashboard to an Apple-inspired desktop settings workspace (`.account-workspace`):
- **Bounded Inset Layout**: Central container bounded to `maxWidth="820px"` (`.account-container`) with fluid vertical stacking and 20px spacing, ensuring optimal readability and no horizontal stretching on ultra-wide monitors.
- **Settings Header (`.account-header`)**:
  - Context tracker (`THIẾT LẬP TÀI KHOẢN`, `.eyebrow`).
  - Screen title (`Tài khoản`, `.h1`) alongside an active session badge (`.badge.success`).
  - Clear descriptive subtitle (`.subtitle`).
- **Surface Groups (`.account-surface`)**: Settings panels styled as rounded surfaces (12px radius, 1px `-color-border` stroke, `-color-bg-surface` fill) containing grouped property rows separated by `-color-separator`.

### 21.2 Profile Identity & Metadata Rows Pattern
- **Profile Header Block (`.account-identity`)**:
  - *Large Avatar (`.account-large-avatar`)*: 52×52px rounded square (12px radius) filled with `-color-accent-fill`, displaying crisp, bold uppercase initials in `-color-fg-on-accent`.
  - *Name and Handle*: 16px bold display name (`.account-display-name`) paired with a 12px monospace muted handle (`.account-display-handle`).
  - *Primary Action Slot*: "Chỉnh sửa hồ sơ" button (`.btn-secondary`), directly wired to open the profile update dialog via `mainController.openUpdateModal()`.
- **Property Rows (`.account-field-list`, `.account-field-row`)**:
  - 13px muted label (`.account-field-label`, min-width 140px, pref-width 180px) on the left.
  - 13px strong value (`.account-field-value`) on the right.
  - Zero fake status indicators or decorative badges on factual user data (Username, Họ tên, Giới tính, Ngày sinh).

### 21.3 Session & Security Section Pattern
- **Factual Capability Principle**: Displays only verified, active runtime session capabilities. Does not invent unbacked features (e.g. password reset backend, MFA, cloud sync, or account deletion).
- **Session Rows (`.account-session-row`)**:
  - *Loại phiên*: "Client Session (Cục bộ)" reflecting standalone desktop runtime.
  - *Trạng thái xác thực*: "Đang hoạt động (AppState)" reflecting client state synchronization.
  - *Đăng xuất tài khoản*: Destructive/session exit action styled as `.btn-danger`, cleanly triggering `App.logout()` to return to the authentication view.
- **System Callout (`.account-note-box`)**: Clean informational callout box with vector info glyph, explaining client-side storage semantics without distracting from primary settings.

### 21.4 Desktop Dialog & Modal Surface Pattern (`.dialog-surface`)
- **Dimensions & Proportions**:
  - Fixed standard width (480px width, max-width 500px).
  - Explicit `maxHeight="-Infinity"` ensuring fit-content vertical sizing without empty card stretch.
  - Standard 16px corner radius with subtle ambient dropshadow.
- **Structure**:
  - *Header*: 18px vector glyph slot, 16px bold title (`.dialog-title`), 12px description, and top-right close button (`btnCloseModal`, `.btn-icon`).
  - *Body (`.dialog-body`)*: Form fields in a 2-column GridPane with `.field`, `.password-field`, `.combo-field`, and `DatePicker`.
  - *Actions (`.dialog-actions`)*: Right-aligned button bar containing one secondary action ("Hủy", `.btn-secondary`) and one primary action ("Lưu thay đổi", `.btn-primary`).

### 21.5 Validation & Destructive Action Discipline
- **Inline Validation Feedback**: Form error states are presented directly inside the dialog via `.field-helper-error` and `.field-error` input borders. The global shell status bar is NEVER polluted with dialog validation errors.
- **Positive Confirmation**: Successful save operations immediately display `.field-helper-success` feedback, synchronize `AppState` user listeners across all active shell triggers and workspaces, and update avatar initials and display names without requiring screen reloads.
- **Destructive Restraint**: Logout is reversible via login and styled with clear `.btn-danger` semantics; no fake confirmation modal is injected when the baseline supports direct logout.

---

## 22. Responsive Viewport & HiDPI Guidelines (UI-10)

### 22.1 Viewport Contract & Resolution Support
Algorithm Studio is engineered to support desktop monitors and laptops across standard screen resolutions with zero layout breakage:
- **Minimum Supported Viewport**: **960 × 600 px**
- **Target Standard Viewports**:
  - `1024 × 640` (Compact Laptops / Small Displays)
  - `1280 × 720` (Standard 720p Desktop)
  - `1366 × 768` (Standard Laptop Display)
  - `1440 × 900` (16:10 Laptop Display)
  - `1600 × 900` (Wide Desktop Display)
  - `1920 × 1080` (Full HD Desktop Display)
- **Zero Horizontal Shell Scroll Rule**: The main application shell must never exhibit horizontal scrollbars (`hbarPolicy="NEVER"` on `contentScrollPane`). All topbar actions, breadcrumb items, navigation icons, and status bar indicators must remain fully visible and unclipt at all supported resolutions.

### 22.2 Breakpoint Strategy & Shell Adaptability
- **Sidebar Auto-Collapse Threshold**: At scene widths below **1080 px**, the Contextual Sidebar automatically collapses to 0px (hidden and unmanaged), leaving only the compact 52px Activity Rail visible. When the scene width is 1080 px or higher, the sidebar expands to show full navigation labels (230px width). Total left shell width is 52px when collapsed and 282px (52px rail + 230px sidebar) when expanded.
- **Manual Toggle Override**: When a user explicitly toggles the sidebar (`btnSidebarToggle`), their manual intent is strictly preserved across subsequent window resize events without being overridden by auto-collapse listeners.
- **Resize Oscillation Prevention**: Sizing changes are handled linearly on window resize listeners without cyclical trigger loops.

### 22.3 Scroll Ownership Hierarchy
- **Shell-Level Content Scroll (`contentScrollPane`)**:
  - Configured with `fitToWidth="true"`, `fitToHeight="true"`, and `hbarPolicy="NEVER"`.
  - Exclusively owns vertical scrolling for pages whose content naturally exceeds viewport height (Landing, Datasets catalog, Account settings).
- **Embedded Child Views**:
  - Child views must NOT wrap their root layout in a redundant `<ScrollPane>`.
  - Nested scrolling is strictly prohibited unless an isolated inner component requires independent vertical scrolling (such as `.cpu-inspector-scroll` for CPU configuration parameters or `.json-area` for large JSON payloads).

### 22.4 Sizing Discipline: Min / Pref / Max & Growth Rules
- **Topbar Actions**: Always apply `minWidth="-Infinity"` to action clusters (API contract, Theme toggle, Account button) to prevent button compression, text clipping, or icon squishing. Title containers should use `minWidth="0"` with label ellipsis to gracefully defer space to actions.
- **Status Bar**: Status bar elements must specify `minWidth="-Infinity"` and avoid wrapping under any compact window width.
- **Workspace Canvas & Gantt Frames**:
  - Analytical canvases (e.g. `graph-canvas-frame`, `cpu-gantt-frame`) must have bounded minimum heights (e.g. `minHeight="240"` for Graph canvas) combined with `VBox.vgrow="ALWAYS"`. This permits them to compress neatly at 960×600 while expanding fully to 600px+ on 1080p screens.
  - Table views in analytical screens must use `VBox.vgrow="ALWAYS"` with reasonable minimum heights (`minHeight="160"`) rather than static pixel heights.
- **Dialogs & Overlays**:
  - Dialog surfaces (`.dialog-surface`) must specify `maxHeight="-Infinity"` to prevent vertical stretching inside `modalCardContainer`.
  - Widths are bounded (e.g. 480–500px) with centered layout within the full-window backdrop overlay.

### 22.5 HiDPI & Vector Asset Guidance
- **Vector Icons via IconHelper**: All icons in topbar, sidebar, status bar, and workspace controls use resolution-independent SVG paths (`SVGPath` or `-fx-shape`). Vectors scale infinitely without raster pixelation or blur on HiDPI displays.
- **Simulated vs Native OS HiDPI**: In headless or test harnesses, HiDPI scaling is simulated via JavaFX `Scale` transforms (e.g. 1.25x / 1.5x) to verify layout stability, crisp vector paths, and absence of text clipping. True native OS-level DPI display scaling (e.g. Windows 125%/150%/175% scaling) relies on the underlying platform graphics pipeline (`-Dsun.java2d.uiScale`).
- **Raster Asset Handling**: Technical illustrations and hero images (`graph-hero.png`) must specify `preserveRatio="true"` and `smooth="true"` to ensure high-quality bicubic/bilinear filtering without unnatural aspect-ratio distortion.

---

## 23. Accessibility & Keyboard Navigation System (UI-11)

### 23.1 Keyboard-First Navigation Principles
Algorithm Studio is built to be fully operable without a mouse.
- **Universal Tab Traversal**: All interactive controls (buttons, text inputs, dropdowns, date pickers, segmented items, tab switches) can be reached sequentially via `Tab` (forward) and `Shift+Tab` (backward).
- **No Keyboard Traps**: Focus transitions seamlessly through views, forms, and dialogs.
- **Activation Shortcuts**: Standard controls trigger via `Space` and `Enter`. Form text fields submit on `Enter`. Modals dismiss on `Escape` (when permitted by authentication state).
- **Shell Shortcuts**: `Shortcut+B` (Ctrl+B on Windows/Linux, Cmd+B on macOS) toggles the Contextual Sidebar.

### 23.2 Focus Ring Standards
- **Token**: Focused controls display a prominent 2px solid outline using `-color-focus` (`#005FB8` in Light theme, `#007FD4` in Dark theme).
- **Geometry**: Border radii match component geometry (8px for buttons/cards, 7px for nav buttons, 999px for search pills).
- **Layout Shift**: Focus rings are rendered via `-fx-border-color` with pre-allocated border widths or inner outlines, ensuring zero layout shift when focus changes.
- **Non-Interactive Exclusions**: Decorative nodes, canvas drawings, status text, and section headers specify `focusTraversable="false"` to prevent extraneous tab stops.

### 23.3 Icon-Only Controls & Accessible Metadata
- **Rule**: Every icon-only actionable button MUST provide both:
  1. A visible hover `Tooltip` with a descriptive label and keyboard shortcut hint where applicable (e.g. `Đóng cửa sổ (Escape)`).
  2. An `accessibleText` attribute describing the action for assistive technology.
- **Redundant Noise Prevention**: Text buttons with clear visible labels do not require redundant tooltips or noisy duplicate `accessibleText`.

### 23.4 Form Semantics & Error Communication
- **Explicit Visible Labels**: Every input field is accompanied by an explicit, visible `<Label>`. Placeholder (`promptText`) is treated purely as an example hint, never as the sole label.
- **Contextual Errors**: Validation failures are announced via visible, contextual inline text (`.field-helper-error`, `.auth-error-msg`), clearly explaining the required remedy.
- **Required Fields**: Indicated visually with asterisks `*` and described in helper text.

### 23.5 Non-Color-Only State Communication
- **Core Requirement**: No state (active selection, validation error, success, connection status, severity) may be communicated solely by color.
- **Active Navigation & Segmented Items**:
  - Active navigation buttons display a 3px accent indicator bar on the left, bold text weight, and distinct background tint.
  - Active segmented buttons display bold typography, a raised surface, and a 1.5px accent border.
- **Status Indicators**: Status dots (e.g. Server Status) are always paired with explicit textual labels ("API Server sẵn sàng").
- **Badges & Tags**: Status pills always contain text ("Sẵn sàng", "Đã nạp", "Dijkstra", "Round Robin").

### 23.6 Modal & Overlay Keyboard Safety
- **Initial Focus**: Opening a modal immediately directs keyboard focus to the first logical actionable control (e.g. `#txtUsername` in Update Profile dialog, `#btnCloseModal` in API Contract modal, `#loginUsername` in Auth modal).
- **Focus Trapping**: Modals trap Tab focus within the active dialog using a scene `focusOwnerProperty` listener, preventing keyboard focus from escaping into the background shell.
- **Escape Key Dismissal**: Modals close on `Escape` when the session is authenticated. Unauthenticated initial login modal prevents `Escape` to ensure security invariants.

### 23.7 Reduced Motion Policy
- **Zero Decorative Motion**: The application does not employ continuous background animations, blinking effects, or gratuitous layout transitions.
- **Transition Restraint**: Scene and modal presentation happens instantly and predictably, eliminating visual motion triggers for motion-sensitive users.

### 23.8 Platform-Specific Accessibility Limitations
- **JavaFX Assistive Technology Support**: JavaFX provides platform-native accessibility hooks via `accessibleText` and `accessibleRole`. However, screen-reader behavior varies significantly by operating system and screen-reader software (e.g. Windows Narrator vs NVDA vs JAWS).
- **Canvas Visualizations**: Custom 2D canvas elements (`GraphCanvas`, `GanttChartPane`) do not expose internal graphic primitives to the OS accessibility tree; instead, analytical results are comprehensively represented via standard, focusable, tabular UI components (the CPU process analysis table and graph inspector fields).

---

## 24. Visual QA Standards & Cross-Screen Harmony (UI-12)

### 24.1 Unified Page Header Hierarchy
All primary desktop workspaces (Overview, Graph, CPU, Datasets, Account) adhere to an identical header rhythm:
1. **Eyebrow Context Tracker**: 11px uppercase monospace label (`.caption, .mono-font` or `.eyebrow`) indicating the analytical layer (e.g. `LỚP TRỰC QUAN CLIENT`, `PHÂN TÍCH THUẬT TOÁN ĐỒ THỊ`, `PHÂN TÍCH ĐIỀU PHỐI TIẾN TRÌNH`, `THƯ VIỆN & MẪU KIỂM THỬ`).
2. **Page Title**: 20px bold (`.page-title` or `.h1`), communicating current workspace context.
3. **Descriptive Subtitle**: 13px muted text (`.subtitle`), providing operational guidance without visual noise.
4. **Header Telemetry / Status**: Right-aligned compact KPI pills (`.cpu-kpi-chip`, `.graph-kpi-chip`, `.badge`) providing at-a-glance operational parameters.

### 24.2 Spacing & Vertical Rhythm Scale
- **Grid Steps**: Layout spacing is strictly aligned to the 4 / 8 / 12 / 16 / 20 / 24 / 32px token system.
- **Page Container Margins**: 14px to 20px padding around workspace containers, paired with 14px to 20px gaps between major sections.
- **Split Workspaces**: 16px horizontal spacing between configuration inspectors and visualization/canvas panes.

### 24.3 Radius Scale Enforcement
Arbitrary radius values are prohibited across all CSS layers:
- `4px`: Mini status tags and chip indicators.
- `6px`: Table row selection highlights, badges, tooltips.
- `8px`: Standard buttons, text inputs, combo boxes, rail buttons, table frames.
- `10px / 12px`: Toolbar containers, feature cards, surface containers, inspector panels.
- `16px`: Dialog surfaces, floating modals, auth panels.
- `999px`: Search field pills, status indicator dots, circular avatars.

### 24.4 Control Density & Sizing Contract
- **Standard Controls**: Fixed 32px height across `.field`, `.password-field`, `.combo-field`, `.date-picker`, `.btn-primary`, and `.btn-secondary`.
- **Compact Controls**: 28px height for secondary toolbar triggers, export buttons, and compact chips.
- **Segmented Switchers**: 28px to 30px height with balanced inner padding and 1.5px active border.

### 24.5 Strict Zero-Inline-Style Policy
- All styling must be declared exclusively within the 6-layer CSS hierarchy.
- Direct inline `style="..."` attributes on FXML elements are strictly prohibited in production code.

### 24.6 Light / Dark Theme Parity
- **Symmetric Contrast**: Light and Dark modes share identical spacing, geometry, typography hierarchy, and semantic meaning.
- **No White / Black Clipping**: Surfaces strictly use semantic tokens (`-color-bg-base`, `-color-bg-surface`, `-color-bg-window`, `-color-border`, `-color-fg-strong`, `-color-fg-muted`).
- **Accent Restraint**: Accent color (`-color-accent-fill`) is reserved for primary actions, selected indicators, and active paths, avoiding eye fatigue in dark environments.

---

## 25. Production Packaging, Technical Debt Pruning & Cascade Integrity (UI-13)

### 25.1 6-Layer Deterministic Stylesheet Cascade
The JavaFX application runtime strictly enforces a 6-layer stylesheet cascade order managed exclusively by `ThemeManager.java`:
1. **Layer 1: Theme Tokens (`theme.css`)**: Foundation looked-up color variables, geometry tokens, typography tokens, and spacing tokens.
2. **Layer 2: Concrete Palette (`theme-light.css` / `theme-dark.css`)**: Active palette binding hex color values to semantic design tokens.
3. **Layer 3: Component System (`components.css`)**: Reusable UI controls (buttons, inputs, dropdowns, segmented items, metrics, data tables, modal cards, SVG vectors).
4. **Layer 4: Shell Layout (`layout.css`)**: Primary desktop chrome architecture (activity rail, sidebar navigation, topbar header, inset workspace, status bar, account profile).
5. **Layer 5: Screen Styles (`screens/*.css`)**: Modular, isolated screen stylesheets (`auth.css`, `home.css`, `graph.css`, `cpu.css`, `datasets.css`, `account.css`).
6. **Layer 6: Transitional Compatibility (`app.css`)**: Minimal global fallbacks for native JavaFX controls (ScrollPane transparency, ContextMenu styling, standard utility classes).

### 25.2 Dead Technical Debt Policy
- Obsolete selectors from earlier prototyping phases are systematically pruned.
- Pre-redesign card wrappers (`.card`, `.result-box`, `.metric-box`, `.hero-showcase-*`, `.engine-card`) are prohibited in active layouts.
- Component styling must reside strictly within Layers 3 and 4, not in screen-specific stylesheets or legacy fallback files.

### 25.3 Validation & Test Tooling Quarantine
- Test harnesses and validation runners must strictly reside within `src/test/java/com/algorithmstudio/`.
- No validation runners, mock datasets, or test dependencies may be placed in production source (`src/main/java/`).

### 25.4 Release Readiness Contract
A screen or component is certified release-ready only when:
- Compiles with 0 warnings/errors.
- Passes all automated tests.
- Contains 0 inline styles.
- Emits 0 CSS lookup/type conversion warnings at runtime.
- Maintains verified visual parity and accessibility compliance across Light and Dark themes.

---

## 26. Result Hierarchy & Analytical Workspace Clarity (UX-01)

### 26.1 "Result First, Configuration Second" Principle
In analytical workspaces (Graph, CPU Scheduling), the user's primary goal upon triggering an execution is to perceive and evaluate computation results within 2–3 seconds:
- **Inspector (Left)**: Input surface. Remained secondary and quiet; does not visually compete with visualization canvas or primary outputs.
- **Visualization (Center/Right)**: Dominant visual surface. Takes the majority of screen area and leads user attention.
- **Result Strip / KPI Outputs**: Immediate prominent results displayed in clear visual grouping directly bound to the visualization.

### 26.2 Graph Workspace Result Architecture
- **Visual Priority**:
  1. Shortest path visualization (Dominant canvas with highlighted path)
  2. Path + Total Cost (Primary prominent result)
  3. Algorithm / Source / Destination (Quiet supporting metadata)
  4. Secondary utilities (Export PNG, Reset)
  5. Advanced JSON / structured payload (Subordinate disclosure)
- **Two-Tier Result Strip**:
  - **Tier 1 (Prominent Output)**: `.graph-result-primary-label` + `.graph-path-chip` (13px bold monospace path) on the left, paired with `Tổng chi phí: [val]` (16px bold accent value) on the right.
  - **Tier 2 (Quiet Metadata)**: `.graph-result-meta-row` with 11-12px muted labels and clean bullet separators (`Thuật toán: Dijkstra • Nguồn: A • Đích: L`).

### 26.3 CPU Scheduling Workspace Result Architecture
- **Visual Priority**:
  1. Gantt Timeline Card (Dominant visual surface)
  2. Key Metrics Strip (Horizontal compact strip)
  3. Process Result Table (Secondary analytical detail)
  4. Scheduling Inspector (Configuration on the left)
  5. Secondary utilities (Export CSV, Reset)
- **Horizontal Metric Strip Pattern**:
  - `TG chờ TB  6.8   |   Hoàn tất TB  17.7   |   Thông lượng  0.24   |   Makespan  25`
  - Values (`.cpu-metric-value`) are prominent 15px bold text; labels (`.cpu-metric-label`) are quiet 12px muted text without trailing colons.
  - Separators (`.cpu-metric-sep`) are subtle 16px vertical tonal dividers.
  - Items configured with `minWidth="-Infinity"` to guarantee zero text truncation across responsive breakpoints.

### 26.4 Responsive Bounds at 960×600
- In compact 960x600 viewports, both workspaces maintain full usability:
  - Inspector widths (`268px` for Graph, `320px` for CPU) leave ample room for visualization.
  - Canvas and Gantt timeline remain fully visible with reduced minimum heights (`minHeight="180"` for canvas, `minHeight="120"` for process table).
  - Result and metric strips display all values without ellipsis truncation or overlapping cards.

---

## 27. Interaction States & Affordances (UX-02)

### 27.1 Core Interaction Questions
Every interactive element visually answers 4 fundamental questions:
1. **Can I click this?** (Affordance: surface contrast, clear border or glyph, non-disabled cursor).
2. **Where am I hovering/focusing?** (Immediate feedback: `-color-bg-control-hover`, 2px `-color-focus` ring).
3. **What have I selected?** (Prominent tonal surface `-fx-color-accent-soft`, bold typography, accent icon).
4. **Is this control disabled?** (Reduced contrast, opacity 0.45–0.55, `-color-separator` border, unmistakable non-clickable appearance).

### 27.2 Hover Restraint & Desktop Native Feel
- No scaling animations, no decorative bounce, no glows, no layout shifts.
- Hover states provide immediate, quiet visual confirmation (`-color-bg-control-hover`, `-color-fg-muted` border).
- Never allow hover styling to override or look stronger than active/selected states.

### 27.3 Tactile Pressed State
- Pressed controls transition to `-color-bg-control-pressed` (or `-color-accent-pressed` for primary actions).
- Padding and border dimensions remain invariant during pressed/armed states to eliminate all inner content jitter.

### 27.4 Universal 2px Focus Treatment (UI-11 Contract)
- All focusable elements receive an unbroken 2px `-color-focus` ring.
- Focus borders are either pre-allocated via 2px transparent borders (e.g. `.btn-primary`, `.nav-button`, `.btn-icon`) or mathematically compensated with matching 1px padding reduction (e.g. `.field`, `.btn-secondary`), completely eliminating layout jump when tabbing.
- Focus is never hidden by hover or active states.

### 27.5 Tonal Selection & Row Treatment
- Selected table and list rows strictly utilize soft tonal accent (`-fx-color-accent-soft`), 1px accent border, and bold accent text (`-fx-color-accent-ink`).
- Solid heavy blue fills are strictly forbidden on data tables and lists.



