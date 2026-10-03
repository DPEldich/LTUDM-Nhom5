# UI-06 Changelog — Graph Workspace Redesign

## 1. Overview
TASK UI-06 redesigns the Graph Workspace (`graph.fxml`) of AlgoVisual / Algorithm Studio from a legacy vertical form-and-card stack into a high-productivity desktop analytical workspace adhering to Apple-inspired principles (*Clarity · Deference · Depth · Consistency · Softness · Reuse first*). All existing `GraphController` logic, algorithms, mock-client integration, `GraphRequest`/`GraphResponse` data models, and `GraphCanvas` rendering contracts are strictly preserved.

---

## 2. Files Changed & Created

### 2.1 New Files
- `src/main/resources/com/algorithmstudio/css/screens/graph.css`:
  - Implements screen-level styles for `.graph-workspace`, `.graph-header`, `.graph-kpi-chip`, `.graph-main-split`, `.graph-inspector`, `.graph-inspector-scroll`, `.graph-inspector-section`, `.graph-upload-box`, `.graph-advanced-pane`, `.graph-payload-input`, `.graph-visualization`, `.graph-canvas-toolbar`, `.graph-legend-box`, `.graph-canvas-frame`, and `.graph-result-strip`.
  - Refines `.graph-node`, `.graph-node-path`, `.graph-edge`, `.graph-edge-path`, `.graph-weight-badge`, and `.graph-weight-label` for modern theme adaptability with 0 hardcoded colors.
- `docs/ui/screenshots/ui06/`:
  - `01_graph_light.png`: Light mode workspace overview (1440×900).
  - `02_graph_dark.png`: Dark mode workspace overview (1440×900).
  - `03_graph_result.png`: Graph execution state with highlighted shortest path and cost calculation.
  - `04_graph_advanced_json.png`: Expanded advanced JSON disclosure panel.
  - `05_graph_compact_960.png`: Compact desktop workspace view (960×600).

### 2.2 Modified Files
- `src/main/resources/com/algorithmstudio/view/graph.fxml`:
  - Completely redesigned layout using a split analytical workspace pattern:
    - Top: Compact header with uppercase tracker, 20px page title, subtitle, and 3 summary KPI chips.
    - Left: Configuration Inspector (~280–310px) with dedicated scroll container, compact file import box, 2-column query parameters, de-emphasized advanced JSON disclosure (`TitledPane`), primary "Gửi yêu cầu" button, and secondary reset button.
    - Right: Expansive visualization pane (`HBox.hgrow="ALWAYS"`, `VBox.vgrow="ALWAYS"`) with meta toolbar, responsive canvas frame, and unified horizontal result strip.
  - Exactly 0 inline styles (`style=""`) and 0 hardcoded hex colors.
  - Strictly preserved 100% of original `@FXML` element IDs (23 IDs).
- `src/main/java/com/algorithmstudio/component/GraphCanvas.java`:
  - Added responsive 2D `Scale` vector transform and `layoutChildren()` implementation to auto-scale the 12-node topology fluidly to fit parent container width/height without scrollbars.
  - Preserved all `NODE_POSITIONS`, edge definitions, weight labels, path rendering logic, `renderGraph(...)`, and `captureImage()` public APIs.
- `src/main/java/com/algorithmstudio/controller/GraphController.java`:
  - Added dynamic width/height property bindings between `graphCanvas` and `graphCanvasContainer`.
  - Added safe null-checks for all icon boxes, badges, and controls.
  - Preserved all event handling semantics, payload parsing, algorithm client calls, and export PNG behaviors.
- `src/main/java/com/algorithmstudio/util/ThemeManager.java`:
  - Registered `graph.css` in Layer 5 (Screen-specific stylesheets) of the stylesheet pipeline.
- `docs/ui/UI_DESIGN_SYSTEM.md`:
  - Added Section 18 (*Graph Analytical Workspace Patterns*).

---

## 3. Structural Comparison: Legacy vs UI-06 Redesign

| Feature | Legacy Graph Screen | UI-06 Desktop Analytical Workspace |
|:---|:---|:---|
| **Workspace Architecture** | Vertical stack of 2 massive cards separated by large margins, forcing multi-level scrolling. | Dedicated analytical split workspace: compact top header + 280px left inspector + dominant right visualization canvas. |
| **Canvas Viewport** | Fixed 1180×620px canvas locked inside an inner horizontal ScrollPane. | Responsive vector-scaled viewport (`.graph-canvas-frame`) that scales dynamically to fit available screen space without scrollbars. |
| **Inspector & Parameters** | Sprawled over the upper card with a giant web-style dropzone. | Compact, organized left inspector (`.graph-inspector`) with dedicated internal scrolling (`.graph-inspector-scroll`), 2-column coordinate inputs, and compact file import. |
| **Advanced JSON Payload** | Occupied 8 full rows of primary visual space directly above action buttons. | De-emphasized inside an expandable `TitledPane` (`.graph-advanced-pane`, collapsed by default) with full monospace editing. |
| **Primary Action Hierarchy** | Competing buttons in bottom toolbar. | Exactly one `.btn-primary` ("Gửi yêu cầu") paired with a distinct secondary reset button ("Khôi phục dữ liệu mẫu"). |
| **Result Presentation** | 4 fragmented mini-cards in a grid plus a separate path box below with inline styles. | Single unified horizontal result strip (`.graph-result-strip`) with vertical separators and monospace path pill (`.graph-path-chip`). |
| **Graph Legend** | Hardcoded SVG line colors (`stroke="#9eb0bf"`, `stroke="#1597a6"`). | Semantic CSS classes (`.graph-legend-line-default`, `.graph-legend-line-path`) bound to design tokens. |
| **Inline Styles** | 7+ inline `style="..."` attributes. | Exactly 0 inline styles; 100% styled via `graph.css` and semantic classes. |

---

## 4. GraphCanvas Rendering Contract & Dynamic Vector Scaling
- **Contract Preservation**:
  - `graphCanvasContainer`: Preserved as root host StackPane in FXML.
  - `graphCanvas.renderGraph(res)`: Called identically by `GraphController.applyResponse(res)`.
  - `graphCanvas.captureImage()`: Returns a crisp `WritableImage` snapshot rendered by JavaFX.
  - `NODE_POSITIONS`: Exactly 12 node coordinate pairs preserved.
- **Dynamic Vector Scaling**:
  - Attached a `Scale(1.0, 1.0, 0, 0)` transform to `contentGroup`.
  - In `layoutChildren()`, dynamically computes `scale = Math.min(w / 1180.0, h / 580.0)`, clamped safely between 0.40× and 1.30×.
  - Centers the scaled graph horizontally and vertically inside the canvas container.
  - Eliminates the legacy inner horizontal ScrollPane debt, ensuring all 12 nodes (A through L) and edge weights remain fully visible at all times.

---

## 5. Responsive Behavior
- **960×600 (Compact Desktop)**:
  - Inspector maintains a compact 260px profile.
  - Sidebar auto-collapses into the 56px Activity Rail mode.
  - All 12 nodes remain centered and legible on screen.
  - Header summary chips and toolbar elements remain intact with zero clipping (`05_graph_compact_960.png`).
- **1280×720 & 1440×900 (Standard Desktop)**:
  - Optimum visual balance between configuration controls and visualization canvas (`01_graph_light.png`, `02_graph_dark.png`).
- **1920×1080 (High-DPI / Wide Screen)**:
  - Visualization canvas expands fluidly with `HBox.hgrow="ALWAYS"` and `VBox.vgrow="ALWAYS"`.

---

## 6. Theme Conformance & Visual Styling
- **Light Mode (`01_graph_light.png`)**:
  - Canvas background: Soft base `-color-bg-base` (`#F8FAFC`).
  - Nodes: Crisp white surfaces (`-color-bg-surface`), 2px border, and subtle drop shadow.
  - Path Highlight: Soft blue node fill (`-fx-color-accent-soft`), Apple blue border (`-color-accent-fill`), and solid 4px accent stroke edges.
- **Dark Mode (`02_graph_dark.png`)**:
  - Canvas background: Low-glare dark base (`#1E1E1E`).
  - Nodes: Dark tonal surfaces (`-color-bg-surface`) with high-contrast labels.
  - Path Highlight: Luminous accent path edges and glowing node highlights without neon artifacts.

---

## 7. Accessibility
- All inputs (TextFields, ComboBoxes, TextAreas, Buttons) have distinct hover, focused, and active states.
- Export button and file selector have accessible icons and clear textual labels.
- Dual-signal status indicators (status badge with checkmark glyph + text label; legend with line sample + text).
- Tab navigation order is strictly linear: Left Inspector inputs -> Actions -> Canvas Controls.

---

## 8. Static Audit Summary
- **Inline Styles (`style="..."`)**: Exactly 0 in `graph.fxml`.
- **Absolute Coordinates (`layoutX`/`layoutY`)**: Exactly 0 in `graph.fxml`.
- **Hex Colors**: Exactly 0 hardcoded hex codes in `graph.fxml` and `graph.css`.
- **Font Sizes**: Standardized to 12px (caption/input/key), 13px (body/val), 14px (section), 20px (page title).
- **Cursors**: Hand cursors removed in favor of native OS pointer cursor.

---

## 9. Acceptance Criteria Verification

- [x] GraphCanvas is the primary visual focus of the screen
- [x] Left configuration inspector is clear, structured, and ~280–310px
- [x] Advanced JSON payload is de-emphasized inside an expandable TitledPane
- [x] Result summary is a unified, compact horizontal strip without card-in-card clutter
- [x] Zero nested-scroll regression; inner horizontal scrollpane eliminated
- [x] Fixed giant 1180×620 viewport constraints replaced with responsive vector scaling
- [x] All existing graph behavior, mock adapter integration, and algorithms preserved
- [x] Algorithm execution ("Gửi yêu cầu") runs and applies response correctly
- [x] PNG image export works via `graphCanvas.captureImage()`
- [x] Graph visualization is clear and legible in both Light and Dark themes
- [x] Usable down to 960×600 compact desktop bounds
- [x] 100% of original 23 `@FXML` controller element IDs preserved
- [x] Zero business logic drift in `GraphController`
- [x] Build compiles cleanly (`mvn clean compile` PASS)
- [x] Test suite PASS (`mvn test` PASS)
- [x] All 5 required screenshot artifacts generated in `docs/ui/screenshots/ui06/`
- [x] Documentation updated (`UI_DESIGN_SYSTEM.md` Section 18)
