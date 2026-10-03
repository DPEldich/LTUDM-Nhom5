# UI-08 CHANGELOG — Datasets Library Redesign

## 1. Overview
- **Phase**: UI-08
- **Scope**: Complete redesign of the Datasets Catalog workspace (`datasets.fxml`, `DatasetsController.java`, `screens/datasets.css`).
- **Design Philosophy**: Apple-inspired Soft Profile desktop catalog conforming to *Clarity · Deference · Depth · Consistency · Softness · Reuse first*.
- **Status**: **PASS (Review Approved)**

---

## 2. Summary of Changes

### 2.1 FXML Architecture (`datasets.fxml`)
- **Structure Migration**: Replaced the legacy 2-card 50%/50% grid (`.card`, `.result-box`, inline styles) with a modern desktop dataset catalog.
- **Compact Workspace Header**:
  - Eyebrow category tracker: `THƯ VIỆN & MẪU KIỂM THỬ`
  - Status badge: `LIVE SAMPLES`
  - Page title: `Kho dữ liệu giải thuật`
  - Dynamic dataset counter chip: `#lblSummaryCount` (`4 bộ dữ liệu`)
- **Library Toolbar**:
  - Segmented Category Filter (`.segmented-box`): `Tất cả` (4), `Đồ thị` (2), `CPU` (2) bound to `filterToggleGroup`.
  - Search Input Field (`#searchField`, `.search-field`): Real-time, local case-insensitive search by dataset name, algorithm, or category.
  - Secondary Add Action Buttons: `#btnAddGraphDataset` and `#btnAddCpuDataset` styled as `.btn-secondary, .btn-compact` to clearly communicate non-persistence placeholder status.
- **Dataset Library Surface (`.datasets-library`)**:
  - Two dedicated sections (`#sectionGraph`, `#sectionCpu`) with structured headers and section badges.
  - 4 desktop list rows (`.dataset-row`) strictly adhering to pre-UI-08 source truth:
    - Row 1: `Demo Graph 12 Nodes` with Dijkstra badge, vector route icon, description `12 nodes • 18 edges • Dijkstra`, and primary action button `#btnRunGraph1` ("Mở đồ thị").
    - Row 2: `Weighted Network` with category badge, vector network icon, description `Dữ liệu mẫu cho kiểm thử weight`, and secondary button `#btnShareGraph2` ("Chia sẻ").
    - Row 3: `Balanced RR Demo` with Round Robin badge, vector CPU icon, description `6 processes • quantum 3`, and primary action button `#btnRunCpu1` ("Mở lập lịch").
    - Row 4: `Priority Stress Test` with Priority badge, vector sliders icon, description `5 processes • varied priority`, and secondary button `#btnShareCpu2` ("Chia sẻ").
  - **Truth Model Remediation**: All unproven claims (negative weight/cycle claims, strongly connected claim, arrival/burst values, optimal latency claim, resource contention, priority inversion) were removed from the catalog.
- **Truthful Empty State (`#emptyStateBox`, `.dataset-empty`)**:
  - Displays centered circular database icon, "Không tìm thấy bộ dữ liệu phù hợp", helpful descriptive text, and `#btnResetFilter` ("Xóa bộ lọc tìm kiếm").

### 2.2 Controller Architecture (`DatasetsController.java`)
- **100% Contract Preservation (8/8 `@FXML` bindings)**:
  1. `iconGraphDatasets` (StackPane) — Section icon
  2. `iconCpuDatasets` (StackPane) — Section icon
  3. `btnAddGraphDataset` (Button) — Preserved notice alert
  4. `btnAddCpuDataset` (Button) — Preserved notice alert
  5. `btnRunGraph1` (Button) — Preserved navigation to `"graph"`
  6. `btnShareGraph2` (Button) — Preserved notice alert
  7. `btnRunCpu1` (Button) — Preserved navigation to `"cpu"`
  8. `btnShareCpu2` (Button) — Preserved notice alert
- **Local Reactive Filtering & Search**:
  - Instantaneous, zero-backend, presentation-level filtering on row visibility and layout management (`setVisible`, `setManaged`).
  - Section headers auto-hide if all constituent rows are filtered out.
  - Empty state auto-activates when 0 rows match.
  - Counter badge updates dynamically (`0 bộ dữ liệu`, `2 bộ dữ liệu`, `4 bộ dữ liệu`).
  - Safe unselect prevention on segmented buttons.

### 2.3 Stylesheet Architecture (`screens/datasets.css` & `ThemeManager.java`)
- Created dedicated Layer 5 screen stylesheet `screens/datasets.css`:
  - Zero hardcoded hex colors (pure `-color-*` design tokens).
  - Standard typography hierarchy (20px, 14px, 13px, 12px; zero 11px micro-text).
  - Standard corner radii (XS=4px, SM=6px, MD=8px, LG=12px, Full=999px).
  - Hover states and focus rings without `cursor: hand`.
- Registered `screens/datasets.css` in `ThemeManager.java` Layer 5 cascade.

---

## 3. Verification & Testing

### 3.1 Automated Verification Runner (`Ui08DatasetsValidationRunner`)
Automated verification sequence successfully executed:
1. `01_datasets_light.png`: Light theme (1440×900) verified with Soft Profile palette, crisp row boundaries, and balanced toolbar.
2. `02_datasets_dark.png`: Dark theme (1440×900) verified with zero white leaks, deep dark surfaces, and readable contrast.
3. `03_datasets_graph_filter.png`: "Đồ thị" filter activated; CPU section smoothly hidden; count badge updated to `2 bộ dữ liệu`.
4. `04_datasets_cpu_filter.png`: "CPU" filter activated; Graph section smoothly hidden; count badge updated to `2 bộ dữ liệu`.
5. `05_datasets_compact_960.png`: Compact 960×600 resolution verified; sidebar auto-collapsed; zero horizontal shell scrollbars; actions fully accessible.
6. `06_datasets_empty_search.png`: Non-matching search query verified; clean empty state displayed; reset filter action functional.

### 3.2 Build & Static Audit
- `mvn clean compile`: **PASS** (0 errors)
- `mvn test`: **PASS** (0 failures)
- Static Audit:
  - 0 inline styles (`style=""`) in `datasets.fxml`.
  - 0 `layoutX` / `layoutY` coordinate styles in `datasets.fxml`.
  - 0 hardcoded hex codes in `datasets.css`.
  - 0 `cursor: hand` rules.
  - 0 `11px` font size rules.
  - 0 collisions with legacy `app.css`.
