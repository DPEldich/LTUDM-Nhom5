# UI-12.2 CHANGELOG — Typography & Content Density Refinement

**Timestamp**: 2026-10-03  
**Status**: COMPLETE — REVIEW PENDING  
**Scope**: Typography standardization, text density reduction, VS Code-inspired technical inputs, FXML copy pruning.

---

## 1. Summary of Changes

UI-12.2 establishes a disciplined, quiet, and high-readability typography hierarchy across the entire desktop application while dramatically lowering visible text density.

1. **Active 11px Elimination**:
   - Replaced all active `11px` font sizes project-wide with the minimum floor of `12px`.
   - Result: **0 active instances of 11px typography** across all CSS and FXML files.

2. **Typography Architecture Standardization**:
   - **UI Sans-Serif Typography**: Defaulted to native desktop neutral sans-serif stack: `"Segoe UI Variable Text", "Segoe UI Variable", "Segoe UI", "SF Pro Text", -apple-system, sans-serif`.
   - **Technical Typography**: Dedicated to structured JSON code editors in Graph and CPU workspaces: `"Cascadia Code", "Consolas", "JetBrains Mono", monospace` at `13px` regular weight with clean VS Code-inspired quiet chrome and focused rings.
   - **Standard Type Scale**:
     - Page Title: `24px / 700` (`.page-title`, `.h1`, `.auth-title`)
     - Section Title: `16px / 600` (`.section-title`, `.h2`)
     - Body / Label / Input / Nav: `13px / 400–500` (`.body-text`, `.field`, `.text-field`, `.nav-button`)
     - Meta / Caption / Badge / Breadcrumb: `12px / 400–500` (`.caption`, `.badge`, `.breadcrumb-label`)

3. **Content Density Pruning**:
   - Removed repeated category eyebrows across all primary screens (`LỚP TRỰC QUAN CLIENT`, `PHÂN TÍCH THUẬT TOÁN ĐỒ THỊ`, `PHÂN TÍCH ĐIỀU PHỐI TIẾN TRÌNH`, `THIẾT LẬP TÀI KHOẢN`, `THƯ VIỆN & MẪU KIỂM THỬ`).
   - Removed redundant explanatory paragraphs and decorative badges (`LIVE SAMPLES`, `Client` badge in graph inspector).
   - Removed decorative filler text (e.g., bottom overview footer paragraph).
   - Replaced verbose verbosity with concise imperative phrases:
     - `Bắt đầu phân tích đồ thị` → `Phân tích đồ thị`
     - `Bắt đầu lập lịch CPU` → `Mở lập lịch`
     - `Mở trình trực quan` → `Mở đồ thị` / `Mở lập lịch`
     - `Gửi yêu cầu` → `Phân tích`
     - `Khôi phục dữ liệu mẫu` → `Khôi phục mặc định`
     - `Quản lý thông tin hồ sơ và phiên làm việc trong Algorithm Studio.` → `Quản lý hồ sơ và phiên làm việc.`

4. **Visual Inspector Refinements**:
   - Graph workspace inspector: Removed redundant `Client` badge to eliminate text truncation on `Cấu hình phân tích`. Standardized section headers.
   - CPU workspace inspector: Formatted algorithm toggles, parameters, and process textarea with 13px mono editor and structured helper note `Cấu trúc: [{name, arrival, burst, priority}]`.
   - Account workspace: Streamlined identity and session sections, removed redundant field sub-descriptions, condensed session rows, and simplified the local session notice to a single sentence.

---

## 2. Modified Files

| File | Change Category | Description |
|---|---|---|
| `src/main/resources/com/algorithmstudio/css/theme.css` | Typography Foundation | Standardized UI font stack (`Segoe UI Variable Text`) and technical mono stack (`Cascadia Code`, `Consolas`, 13px). |
| `src/main/resources/com/algorithmstudio/css/components.css` | Type Scale | Standardized `.page-title` (24px), `.section-title` (16px), `.h1` (24px), `.h2` (20px), `.eyebrow` (12px). |
| `src/main/resources/com/algorithmstudio/css/layout.css` | Type Scale & Chrome | Upgraded captions, sidebar labels and role from 11px to 12px. Removed `-fx-cursor: hand;`. |
| `src/main/resources/com/algorithmstudio/css/screens/auth.css` | Typography Scale | Standardized `.auth-title` (24px), `.auth-subtitle` (13px), `.auth-field-label` (13px). Fixed `-color-success-ink` to `-color-success`. |
| `src/main/resources/com/algorithmstudio/css/screens/graph.css` | Technical Typography | Upgraded `.graph-payload-input` to 13px mono, quiet borders, 10px 12px padding. |
| `src/main/resources/com/algorithmstudio/css/screens/cpu.css` | Technical Typography | Upgraded `.cpu-payload-input` to 13px mono, quiet borders, 10px 12px padding. |
| `src/main/resources/com/algorithmstudio/view/landing.fxml` | Density & Copy | Removed eyebrow, shortened title & subtitle, pruned card body copy, shortened CTAs. |
| `src/main/resources/com/algorithmstudio/view/overview.fxml` | Density & Copy | Removed eyebrow, streamlined header, simplified card subtitles and buttons, pruned footer note. |
| `src/main/resources/com/algorithmstudio/view/graph.fxml` | Density & Copy | Removed eyebrow, shortened subtitle, removed redundant Client badge, updated buttons to `Phân tích`. |
| `src/main/resources/com/algorithmstudio/view/cpu.fxml` | Density & Copy | Removed eyebrow, updated subtitle, simplified section titles, pruned timeline/table sub-labels. |
| `src/main/resources/com/algorithmstudio/view/datasets.fxml` | Density & Copy | Removed eyebrow and `LIVE SAMPLES` badge, cleaned subtitles and section headers. |
| `src/main/resources/com/algorithmstudio/view/account.fxml` | Density & Copy | Removed eyebrow, pruned redundant sub-descriptions, simplified session rows and single-line note. |
| `src/main/java/com/algorithmstudio/controller/GraphController.java` | UI Sync | Reset `btnGraphRun` text to `Phân tích` upon execution finish. |
| `src/test/java/com/algorithmstudio/Ui12_2ValidationRunner.java` | Test / QA Runner | Created automated runner to capture all 11 required visual evidence screenshots. |

---

## 3. Visual Evidence Artifacts

Generated under `docs/ui/screenshots/ui12_2/`:
- `01_login_typography.png`: Standardized 24px title, 13px labels, 12px hint.
- `02_landing_typography.png`: Clean workspace entry point, short action cards, concise CTAs.
- `03_overview_typography.png`: Tight KPI strip, clear module cards, clean readiness table.
- `04_graph_typography.png`: Shortest path header without eyebrow, non-truncated inspector header.
- `05_cpu_typography.png`: Clean 352px inspector, full algorithm labels, neat Gantt and process table.
- `06_datasets_typography.png`: Quiet dataset catalog without decorative badge clutter.
- `07_account_typography.png`: Balanced 2-column desktop layout with clear value hierarchy.
- `08_graph_technical_input.png`: VS Code-inspired JSON editor with 13px mono font.
- `09_cpu_technical_input.png`: VS Code-inspired CPU process JSON editor with focus outline.
- `10_dark_typography.png`: Full dark theme readability and contrast parity.
- `11_compact_960.png`: Responsive 960x600 layout with collapsed sidebar and unclipped content.
