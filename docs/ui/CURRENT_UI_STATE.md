# Current UI State — Algorithm Studio

**Current Status**: UX-02 COMPLETE — REVIEW PASS — UX REFINEMENT COMPLETE  
**UX-02 Review**: PASS (`docs/ui/reviews/UX_02_REVIEW.md`)  
**UX-02 Scope**: Interaction States & Affordance Polish (Buttons, Navigation, Segmented, Form, Table/List Rows, Toolbar/Icon, Focus Ring, Disabled States)  
**UX-01 Review**: PASS (`docs/ui/reviews/UX_01_REVIEW.md`)  
**Build / Test Baseline**: PASS (`.\mvn.cmd clean compile test` — 0 compile errors, 0 test failures, 28 production Java files, 11 test files)  
**UX-02 Matrix**: DOCUMENTED (`docs/ui/UX_02_INTERACTION_STATE_MATRIX.md`)  
**UX-02 Changelog**: DOCUMENTED (`docs/ui/UX_02_CHANGELOG.md`)  

**Next Action**: Ready for Final Acceptance / Release  
**Gate Condition**: UX-00 through UX-02 all PASS review. Interaction states, result hierarchy, typography, and production packaging complete.  


---

## Architecture Summary (Post UI-13.1 UX Polish)
- **Foundation**: Java 17 + OpenJFX 17.0.12.
- **Sidebar & Shell Navigation (UI-13.1)**:
  - Sidebar cleanly focused on core modules: `Tổng quan`, `Đường đi ngắn nhất`, `Lập lịch CPU`, `Bộ dữ liệu`, `Tài khoản`.
  - Default view upon login / app start is `Tổng quan` (`overview.fxml`), serving as the analytics dashboard.
  - Removed duplicate account trigger from topbar; consolidated single primary access point into sidebar bottom account block with smart context menu placement (`Side.TOP` / `Side.RIGHT`).
- **Compact Stat Chips (UI-13.1)**:
  - KPI chips in Graph and CPU headers redesigned to a sleek ~28px footprint (`padding: 3px 10px`, `12px` muted label, `14px` bold value, baseline centered).
- **Subtle Desktop Scrollbars (UI-13.1)**:
  - Default thumb opacity `0.12` (subtle hint); smoothly increases to `0.65` on container hover/focus and `1.0` on direct thumb interaction. Tracks slimmed to `8px`.
- **Typography & Font Architecture (UI-12.2)**:
  - Default UI sans-serif stack: `"Segoe UI Variable Text", "Segoe UI Variable", "Segoe UI", "SF Pro Text", -apple-system, sans-serif`.
  - Technical Monospace stack: `"Cascadia Code", "Consolas", "JetBrains Mono", monospace` at 13px regular weight for Graph and CPU structured JSON payload inputs.
  - Standard Type Scale:
    - Page Title: 24px bold (`.page-title`, `.h1`, `.auth-title`)
    - Section Title: 16px bold (`.section-title`, `.h2`)
    - Body / Label / Input / Nav: 13px regular/medium (`.body-text`, `.field`, `.text-field`, `.nav-button`, `.auth-field-label`)
    - Meta / Caption / Badge: 12px regular/bold (`.caption`, `.badge`, `.breadcrumb-label`)
  - **Zero 11px Active Typography**: Completely eliminated 11px font sizes across all styles and FXMLs.
- **Content Density & Copy Optimization (UI-12.2)**:
  - Removed repeated category eyebrows across all primary screens (`LỚP TRỰC QUAN CLIENT`, `PHÂN TÍCH THUẬT TOÁN ĐỒ THỊ`, `PHÂN TÍCH ĐIỀU PHỐI TIẾN TRÌNH`, `THIẾT LẬP TÀI KHOẢN`, `THƯ VIỆN & MẪU KIỂM THỬ`).
  - Pruned explanatory filler, verbose descriptions, and decorative badges (`LIVE SAMPLES`, `Client` badge in graph inspector).
  - Shortened action phrases to direct imperatives (`Phân tích đồ thị`, `Mở lập lịch`, `Phân tích`, `Khôi phục mặc định`).
- **Technical Input Visual Style (UI-12.2)**:
  - Graph JSON payload and CPU process textarea formatted with 13px monospace regular font, 10px 12px padding, quiet borders, and clear focus ring.
- **Main Shell & Navigation (UI-12.1 preserved)**:
  - Single modern sidebar (248px desktop >= 1080px) and compact icon rail (56px < 1080px or `Ctrl+B`).
- **Protected Contracts**:
  - All navigation routes, `AppState`, `MainController`, business models, graph algorithms, and CPU scheduling algorithms remain 100% intact.
- **Result Hierarchy & Core Workspace Clarity (UX-01)**:
  - Graph result strip reorganized: Shortest Path + Total Cost visually lead on the top row; Algorithm, Source, and Destination are quiet inline metadata on the bottom row.
  - CPU metrics strip streamlined: Clean horizontal pattern (`TG chờ TB  6.8 | Hoàn tất TB  17.7 | Thông lượng  0.24 | Makespan  25`) with prominent 15px values and quiet 12px labels.
  - Visual balance: Dominant Gantt and Graph Canvas visualizations, quiet secondary analytical process table, and unobtrusive left inspectors without warning clutter.
  - 960x600 responsive fit: Full visibility without text clipping or truncated metric items.

---

## UX-01 Evidence Artifacts
1. `docs/ui/UX_01_CHANGELOG.md`
2. `docs/ui/screenshots/ux01/`:
   - `01_graph_result_light.png`: Shortest path workspace result hierarchy in Light theme (1280x800).
   - `02_graph_result_dark.png`: Shortest path workspace result hierarchy in Dark theme (1280x800).
   - `03_cpu_result_light.png`: CPU scheduling Gantt & compact horizontal metrics in Light theme (1280x800).
   - `04_cpu_result_dark.png`: CPU scheduling Gantt & compact horizontal metrics in Dark theme (1280x800).
   - `05_graph_compact_960.png`: Graph workspace at 960x600 compact viewport with complete result strip and zero clipping.
   - `06_cpu_compact_960.png`: CPU workspace at 960x600 compact viewport with dominant Gantt, unclipped metrics, and reachable table.
