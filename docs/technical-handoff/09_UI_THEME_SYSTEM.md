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

## 4. Cancelled ATX / LAF Roadmap
**CRITICAL**: The `AtlantaFX` theme redesign (ATX roadmap) was blocked and evaluated as high-risk. The native, custom JavaFX CSS theme system described above remains the absolute source of truth. Do not attempt to re-integrate AtlantaFX unless specifically authorized.
