# TODO.md — Advanced Input Modal Roadmap

## WORKSPACE-TABS-STYLE-01 — DONE (2026-10-24)

- [x] Đổi thanh cửa sổ Graph/CPU sang tab phẳng: chữ lavender, gạch chân tab đang chọn, hover nhẹ và focus rõ, đồng bộ sáng/tối.
- Owner review PASS sau một vòng sửa Antigravity; kiểm chứng độc lập 34 test, đã xem chín ảnh desktop/viewport nhỏ và đo tương phản chữ. [Review và giới hạn kiểm chứng](ui/workspace-tabs-style/IMPLEMENTATION_REPORT.md).

## CPU-MULTIWINDOW-01 — DONE (2026-10-24)

- [x] Đa cửa sổ Lập lịch CPU: tối đa 3 CPU độc lập, đổi tên/đóng/chuyển cửa sổ, giữ dữ liệu trong phiên và bảo vệ chủ sở hữu modal so sánh/mô phỏng.
- Owner review PASS sau hai vòng sửa Antigravity; kiểm chứng độc lập 101 test trọng tâm, không có exception JavaFX chưa xử lý, đã xem sáu ảnh sáng/tối và viewport nhỏ. [Review và giới hạn kiểm chứng](ui/cpu-multiwindow/IMPLEMENTATION_REPORT.md).

## GRAPH-MULTIWINDOW-01 — DONE (2026-10-24)

- [x] Đa cửa sổ cho Đường đi ngắn nhất: tối đa 3 Graph độc lập, thanh tab trên header, đổi tên/đóng/chuyển Graph, giữ trạng thái trong phiên và routing vào Graph đang chọn.
- Owner review PASS sau hai vòng sửa Antigravity; kiểm chứng độc lập 42 test trọng tâm, xem ảnh sáng/tối và viewport nhỏ. [Review và giới hạn kiểm chứng](ui/graph-multiwindow/IMPLEMENTATION_REPORT.md).

## ACCOUNT-PASSWORD-01 — DONE (2026-10-23)

- [x] Thay đổi mật khẩu qua hai dialog, xác minh chỉ đọc ở bước đầu, xác nhận khớp trước khi lưu; nút mật khẩu mint và nút hồ sơ chỉ còn icon bên phải.
- Owner review PASS sau hai vòng sửa Antigravity; kiểm chứng protocol 144, client 29 và server 34 tests. [Review và giới hạn kiểm chứng](ui/input/ACCOUNT_PASSWORD_01_REVIEW.md).

## INPUT-CPU-CONSOLE-01 — DONE (2026-10-23)

- [x] Console CPU: p# arrival burst priority, mã P chuẩn hóa và không liên tiếp, lỗi theo token/dòng, cấu hình sidebar, giữ thứ tự/bản nháp và chuyển đổi một chiều JSON/Plaintext/CSV.
- Owner review PASS sau hai vòng sửa Antigravity và kiểm chứng độc lập: protocol143 + core19 + focused client42 tests, ảnh sáng/tối/modal nhỏ và CSV thực đã xem. [Review và giới hạn kiểm chứng](ui/input/INPUT_CPU_CONSOLE_01_REVIEW.md).

## INPUT-CONSOLE-01 — DONE (2026-10-23)

- [x] Thêm Nhập tay Console cho Graph: cú pháp n m / u v w, nhãn số, Nguồn/Đích bên trái, lỗi theo token/dòng, bản nháp riêng và chuyển đổi một chiều JSON/Plaintext/XML.
- Owner review PASS sau hai vòng sửa Antigravity và kiểm chứng độc lập: 127 protocol + 19 core + 22 focused client tests; ảnh sáng/tối và modal nhỏ đã xem. [Review và giới hạn kiểm chứng](ui/input/INPUT_CONSOLE_01_REVIEW.md).

## Algorithm Studio — Graph & CPU

> Roadmap cho Antigravity triển khai 2 phần nhập liệu nâng cao: **Graph** và **CPU**.
> Quy trình bắt buộc: **Audit → Shared Modal → Graph → CPU → Conversion/Validation → QA → Final Review**.
> Không được tự nhảy phase khi review chưa PASS.

## Execution status — 2026-10-05
- [x] INPUT-00 — REVIEW PASS; contract audit reviewed against current source; one refactor loop fixed validation/security inaccuracies.
- [x] INPUT-01 — REVIEW PASS after owner-authorized direct repair; five assertion batches pass, measured card layout and screenshots verified.
- [x] INPUT-02 — REVIEW PASS; parser 14 checks and UI integration 10 checks; see INPUT_02_REPORT.md.
- [x] INPUT-03 — REVIEW PASS; CPU 28 checks, combined UI 20 checks; see INPUT_03_REPORT.md.
- [x] INPUT-04 — REVIEW PASS; hardening 16 checks, UI 30 checks; see INPUT_04_REPORT.md.
- [x] INPUT-05 — REVIEW PASS; UI 149 assertions and 16 viewport/theme images; see INPUT_05_REPORT.md.
- [x] INPUT-06 — REVIEW PASS; clean build, 220 explicit checks plus five shell QA batches; see INPUT_06_FINAL_REVIEW.md.

INPUT-00 REVIEW: PASS — INPUT-01 MAY START
Evidence: three `docs/ui/input/INPUT_00_*.md` audits; DTO/controller/adapter/modal/theme source review; `mvn.cmd compile` BUILD SUCCESS. Protected source files untouched. Existing fixed GraphCanvas positioning remains a documented limitation.

Historical INPUT-01 REVIEW: NO-GO — superseded by the PASS below.
Review evidence: Antigravity conversation `f3485268-c55a-4858-8060-d74bac0f1221`, model Gemini 3.6 Flash (High), two refactor loops. Latest strict runner exits 1 at sizing assertion: viewport 1366×768; expected 1010.84×640, measured 1043×672. Runner currently uses `getBoundsInParent()` including CSS shadow; verify card layout dimensions separately and retain independent visual clipping assertions. Latest run did not reach Enter/background CPU, cancellation, focus trap/restoration assertions. Build/test compilation succeeds, but this does not establish runtime QA PASS. Shell implementation retained for review; no downstream phase unlocked. User decision needed under skill two-loop limit: authorize Lien to repair/review directly or authorize a revised Antigravity retry.

INPUT-01 REVIEW: PASS — INPUT-02 MAY START (supersedes NO-GO above).
Owner authorized direct repair/review. Fixed shadow-inclusive sizing measurement to layout bounds and corrected newline expectation for selected text. `mvn.cmd test-compile exec:java -Dexec.mainClass=com.algorithmstudio.Input01ValidationRunner -Dexec.classpathScope=test`: exit 0, all five batches pass including Enter/background action, cancel, focus trap and restoration. Exact Scene screenshots regenerated at 1366×768, 1440×900, 1920×1080, 940×640 and 960×600; small viewport header/footer visually reviewed.

INPUT-06 REVIEW: PASS — ADVANCED INPUT UX COMPLETE
Final evidence: `docs/ui/input/INPUT_06_FINAL_REVIEW.md`. All roadmap phases complete; source/visual/security/regression review passed. Maven build succeeds (Surefire 0 discovered tests); explicit runners pass 220 checks plus five shell assertion batches. Existing demo scheduling/pathfinding and fixed GraphCanvas positioning remain documented limits.

---

# 0. Mục tiêu sản phẩm

Hiện panel trái của Graph/CPU quá hẹp để phục vụ tốt các yêu cầu:
- nhập file;
- nhập tay;
- chuyển đổi định dạng;
- preview dữ liệu;
- validate ràng buộc;
- áp dụng dữ liệu vào luồng phân tích/lập lịch.

Giải pháp mới: chuyển các thao tác phức tạp vào **large modal workspace**, còn màn chính giữ tối giản.

## Style
Học tinh thần popup Antigravity:
- modal lớn, centered;
- overlay dim;
- bo góc mềm;
- cột trái điều hướng/cấu hình;
- cột phải là vùng thao tác chính;
- footer cố định;
- hòa với custom JavaFX theme hiện tại.

## Kích thước đề xuất
- width: ~72–76% app window;
- height: ~78–82%;
- preferred min: ~940×640;
- preferred max: ~1180×820;
- khi app nhỏ: modal dùng ~90–92% vùng khả dụng.

Ưu tiên dùng modal architecture hiện có (`modalOverlay` / `modalCardContainer`), không mở Stage rời nếu không cần.

---

# 1. Protected Contracts

Không được làm thay đổi:
- Graph algorithm semantics;
- CPU scheduling semantics;
- `AppState` routing;
- `GraphCanvas`;
- `GanttChartPane`;
- result contracts;
- ThemeManager cascade;
- Light/Dark behavior;
- focus/keyboard conventions.

Được phép thêm:
- modal FXML/controller;
- client-side parser/normalizer;
- client-side validator;
- format converter;
- file preview;
- normalized preview;
- wiring về Graph/CPU controller.

Không được làm:
- backend/network/database;
- AtlantaFX/LAF;
- inline CSS;
- `layoutX/layoutY` page structure;
- unrelated redesign.

---

# 2. Shared UX Pattern

```text
┌──────────────────────────────────────────────────────────────────────┐
│  Nhập liệu nâng cao                                           [ × ] │
│  Nạp, chuẩn hóa và kiểm tra dữ liệu trước khi áp dụng.              │
├──────────────────────┬───────────────────────────────────────────────┤
│ CẤU HÌNH             │ [Nguồn] [Chuẩn hóa] [Kiểm tra] [Tóm tắt]    │
│                      │                                               │
│ Cách nhập            │  Editor / File Preview                       │
│ Định dạng            │                                               │
│ Domain options       │  Normalized Preview / Validation             │
│ Quick actions        │                                               │
├──────────────────────┴───────────────────────────────────────────────┤
│ [Xóa] [Nạp mẫu]                         [Hủy] [Áp dụng] [Áp dụng & chạy] │
└──────────────────────────────────────────────────────────────────────┘
```

---

# INPUT-00 — Current Contract Audit

## Goal
Khóa input contract hiện tại trước khi code.

## Read
### Global
- `docs/technical-handoff/TECHNICAL_HANDOFF_INDEX.md`
- `docs/technical-handoff/12_PROTECTED_CONTRACTS.md`
- `AppState.java`
- `MainController.java`
- `main.fxml`

### Graph
- `GraphController.java`
- `graph.fxml`
- `GraphRequest.java`
- `GraphResponse.java`
- `GraphCanvas.java`
- `AlgorithmClient.java`
- `DemoAlgorithmAdapter.java`

### CPU
- `CpuController.java`
- `cpu.fxml`
- `CpuRequest.java`
- `CpuResponse.java`
- `GanttChartPane.java`

## Audit Graph
- current input structure;
- file-loading path;
- role of `txtJsonInput`;
- source/destination ownership;
- directed/undirected;
- existing request shape;
- safe client-side conversion boundary.

## Audit CPU
- exact process schema;
- arrival/burst/priority/quantum representation;
- algorithm-specific fields;
- requirements before `doSchedule()`.

## Deliverables
- `docs/ui/input/INPUT_00_GRAPH_CONTRACT.md`
- `docs/ui/input/INPUT_00_CPU_CONTRACT.md`
- `docs/ui/input/INPUT_00_INTEGRATION_RISKS.md`

## Gate
`INPUT-00 REVIEW: PASS — INPUT-01 MAY START`

---

# INPUT-01 — Shared Modal Shell

## Goal
Dựng shell modal dùng chung trước khi làm domain logic.

## Structure
### Header
- title;
- short subtitle;
- close;
- status chip optional.

### Left panel
Target ~240–280px:
- input mode;
- input format;
- domain options;
- convert/validate;
- quick actions.

### Right workspace
- Source;
- Normalized;
- Validation;
- Summary.

### Sticky footer
Left:
- Clear;
- Load sample.

Right:
- Cancel;
- Apply;
- Apply & Run.

## Visual
- modal radius: 16px;
- inner surface: 10–12px;
- fields/editors: 8px;
- dim overlay;
- no heavy shadow;
- use current theme tokens.

## Gate
`INPUT-01 REVIEW: PASS — INPUT-02 MAY START`

---

# INPUT-02 — Graph Advanced Input Modal

## A. Simplify main Graph inspector

Giữ:
- Nguồn;
- Đích;
- Thuật toán;
- Chế độ;
- Phân tích;
- Khôi phục.

Thay vùng nhập phức tạp bằng:

```text
Dữ liệu
[ 12 đỉnh • 18 cạnh • JSON ]
[ Mở nhập liệu nâng cao ]
```

Không giữ raw JSON editor lớn trong inspector.

---

## B. Left config

### Cách nhập
- Từ file
- Nhập tay

### Định dạng đầu vào
Tối thiểu theo yêu cầu:
- Plaintext
- JSON
- XML

### Định dạng chuẩn
Khuyến nghị:
- JSON canonical

Chỉ chốt sau INPUT-00 nếu hợp với `GraphRequest`.

### Tùy chọn Graph
- Có hướng / Vô hướng
- Có trọng số / Không trọng số nếu contract hỗ trợ
- Nguồn
- Đích

### Actions
- Chuẩn hóa dữ liệu
- Kiểm tra hợp lệ
- Nạp mẫu
- Xóa

---

## C. Right workspace

### Tab 1 — Dữ liệu nguồn
**File mode**
- drag/drop;
- chọn file;
- filename;
- detected format;
- raw preview.

**Manual mode**
- editor lớn;
- mono 13px;
- spacing thoáng;
- không dùng TextArea nhỏ.

### Tab 2 — Dữ liệu chuẩn hóa
- read-only preview;
- hiển thị conversion rõ ràng:
  - Plaintext → JSON
  - XML → JSON

### Tab 3 — Kiểm tra
Bắt buộc theo đề:
- tối thiểu 10 đỉnh;
- không có đỉnh tách rời;
- trọng số hợp lệ;
- source tồn tại;
- destination tồn tại.

Phân biệt:
- Error
- Warning

### Tab 4 — Tóm tắt
- input format;
- normalized format;
- vertex count;
- edge count;
- graph mode;
- source;
- destination;
- validation state.

---

## D. Footer
- Xóa
- Nạp mẫu
- Hủy
- Áp dụng
- **Áp dụng & Phân tích**

Primary: `Áp dụng & Phân tích`.

## E. Regression
Phải giữ nguyên:
- algorithm behavior;
- GraphCanvas;
- path/cost;
- PNG export;
- reset/sample flow.

## Gate
`INPUT-02 REVIEW: PASS — INPUT-03 MAY START`

---

# INPUT-03 — CPU Advanced Input Modal

## A. Simplify main CPU inspector

Giữ:
- FCFS/SJF/Priority/RR;
- algorithm-specific parameters;
- Chạy lập lịch;
- Khôi phục.

Thay raw JSON editor bằng:

```text
Dữ liệu tiến trình
[ 6 tiến trình • JSON ]
[ Mở nhập liệu nâng cao ]
```

---

## B. Left config

### Cách nhập
- Từ file
- Nhập tay

### Định dạng
Khuyến nghị:
- Plaintext
- JSON
- CSV
- XML chỉ khi thật sự implement/required

Không advertise format chưa support.

### Normalized
Khuyến nghị:
- JSON canonical process list.

### Context
- selected algorithm;
- Quantum khi RR;
- priority option khi Priority.

---

## C. Right workspace

### Tab 1 — Dữ liệu nguồn
- file preview hoặc editor lớn.

### Tab 2 — Dữ liệu chuẩn hóa
Preview process list dùng đúng field names thật.

### Tab 3 — Kiểm tra
Theo đề:
- `burst > 0`
- `arrival >= 0`
- `quantum > 0` với RR
- priority hợp lệ với Priority

Thêm nếu contract yêu cầu:
- missing field;
- empty list;
- invalid id;
- parse error.

### Tab 4 — Tóm tắt
- process count;
- input format;
- normalized format;
- algorithm;
- quantum;
- priority mode;
- validation state.

---

## D. Footer
- Xóa
- Nạp mẫu
- Hủy
- Áp dụng
- **Áp dụng & Chạy**

Primary: `Áp dụng & Chạy`.

## E. Regression
Phải giữ:
- FCFS;
- SJF;
- Priority;
- RR;
- Gantt;
- metrics;
- table;
- CSV export.

## Gate
`INPUT-03 REVIEW: PASS — INPUT-04 MAY START`

---

# INPUT-04 — Conversion & Validation Hardening

## Goal
Thống nhất cách convert/validate giữa Graph và CPU.

## Conversion UX
Luôn hiển thị rõ:
`Input format → Canonical format`

Ví dụ:
- Plaintext → JSON
- XML → JSON
- CSV → JSON

Không convert âm thầm.

## Error model
### Parse Error
Không parse được source.

### Validation Error
Parse được nhưng domain data sai.

### Warning
Data dùng được nhưng bất thường.

## Presentation
Mỗi lỗi nên có:
- icon;
- title ngắn;
- message;
- field/location nếu có.

## Apply state
Khuyến nghị:
- Apply khi normalized data hợp lệ;
- Apply & Run khi domain validation pass.

Không tạo business state giả.

## Gate
`INPUT-04 REVIEW: PASS — INPUT-05 MAY START`

---

# INPUT-05 — Responsive / Theme / Accessibility QA

## Viewports
- 1366×768
- 1440×900
- 1920×1080
- gần min app size

Verify:
- footer không bị cắt;
- editor vẫn usable;
- right workspace được ưu tiên;
- scroll predictable.

## Light/Dark
Kiểm:
- editor;
- normalized preview;
- validation;
- file dropzone;
- tabs;
- footer;
- overlay.

## Keyboard
- Tab;
- Shift+Tab;
- Escape theo modal convention;
- focus visible;
- editor multiline behavior đúng.

## Accessibility
Không chỉ dùng màu.
Luôn có text:
- Chưa kiểm tra
- Có lỗi
- Cảnh báo
- Sẵn sàng

## Gate
`INPUT-05 REVIEW: PASS — INPUT-06 MAY START`

---

# INPUT-06 — Final Integration Review

## Graph compliance
- [x] file input
- [x] manual input
- [x] plaintext
- [x] structured format
- [x] client-side conversion
- [x] >=10 vertices
- [x] isolated vertex check
- [x] weight validation
- [x] source/destination check
- [x] apply to analysis

## CPU compliance
- [x] file input
- [x] manual input
- [x] FCFS
- [x] SJF
- [x] Priority
- [x] RR
- [x] arrival validation
- [x] burst validation
- [x] priority validation
- [x] quantum validation
- [x] apply to scheduling

## Regression
### Graph
- [x] path unchanged
- [x] cost unchanged
- [x] PNG export unchanged

### CPU
- [x] Gantt unchanged
- [x] metrics unchanged
- [x] table unchanged
- [x] CSV export unchanged

### Shell
- [x] modal overlay works
- [x] sidebar unaffected
- [x] theme unaffected
- [x] auth/account unaffected

## Build
```powershell
.\mvn.cmd clean compile
.\mvn.cmd test
```

## Final verdict
`INPUT-06 REVIEW: PASS — ADVANCED INPUT UX COMPLETE`

---

# 4. Suggested File Architecture

Chỉ tham khảo, không ép trước INPUT-00:

```text
view/
├── graph_input_modal.fxml
└── cpu_input_modal.fxml

controller/
├── GraphInputModalController.java
└── CpuInputModalController.java

service/input/
├── GraphInputParser.java
├── GraphInputValidator.java
├── GraphFormatConverter.java
├── CpuInputParser.java
├── CpuInputValidator.java
└── CpuFormatConverter.java

css/screens/
└── advanced-input.css
```

---

# 5. Product Copy

## Graph
Title: **Nhập liệu đồ thị**

Subtitle:
*Nạp file, nhập tay và chuẩn hóa dữ liệu trước khi phân tích.*

Tabs:
- Dữ liệu nguồn
- Dữ liệu chuẩn hóa
- Kiểm tra
- Tóm tắt

Primary:
**Áp dụng & Phân tích**

## CPU
Title: **Nhập dữ liệu tiến trình**

Subtitle:
*Nạp, chuẩn hóa và kiểm tra danh sách tiến trình trước khi lập lịch.*

Tabs:
- Dữ liệu nguồn
- Dữ liệu chuẩn hóa
- Kiểm tra
- Tóm tắt

Primary:
**Áp dụng & Chạy**

---

# 6. Project Management Rules

Mỗi phase:
1. implementation task;
2. independent review;
3. PASS gate;
4. mới được sang phase sau.

Implementation report cần:
- files changed;
- scope;
- preserved behavior;
- screenshots;
- build result;
- limitations.

Review cần:
- BLOCKER;
- MAJOR;
- MINOR;
- GO/NO-GO.

---

# 7. External Dependency Rule

Nếu cần thêm parser/editor/dependency mới:
**STOP và hỏi user trước**.

Ưu tiên stack JavaFX/JDK/dependency hiện có.

---

# 8. Execution Order

```text
INPUT-00
↓
INPUT-01
↓
INPUT-02 Graph
↓
INPUT-03 CPU
↓
INPUT-04 Conversion/Validation
↓
INPUT-05 QA
↓
INPUT-06 Final Review
```

---

# 9. Final State

```text
ADVANCED INPUT UX:
- GRAPH: COMPLETE
- CPU: COMPLETE
- FILE INPUT: COMPLETE
- MANUAL INPUT: COMPLETE
- FORMAT CONVERSION: COMPLETE
- VALIDATION UX: COMPLETE
- MAIN WORKSPACES: SIMPLIFIED
```

## INPUT-05-FIX1 — Popup navigation and sidebar refinement
- [x] REVIEW PASS — Owner: Lien; executor: Antigravity exception, Gemini 3.6 Flash (High); follows closed INPUT-05/06.
- Defect: unequal adjacent workspace tabs and redundant sidebar text reported by owner.
- Read scope: shared modal/domain controllers, advanced CSS/FXML, existing UI QA and input contracts.
- Write scope: SharedInputModalController, InputWorkspaceController, GraphInputModalController, CpuInputModalController, shared_input_modal_shell.fxml, advanced-input.css; focused QA runner/report/screenshots.
- Acceptance: four equal-width 36–38px controls with 8px gaps, centered labels and active theme state; sidebar retains input mode/format/relevant parameters/actions; help becomes tooltip, file label only after actual selection, conversion shown in normalization tab, CPU algorithm in summary and only applicable quantum/priority fields visible. Preserve draft/apply/validation/keyboard behavior.
- Verification: Maven test-compile, existing AdvancedInputUiValidationRunner/Input01ValidationRunner and visual review at large/small viewports in light/dark.
- Blocker/unlock impact: none; original phases remain closed. Lien alone applies closeout after review.
- Master review: PASS after two refactor loops; independent Maven test-compile + focused 213 checks, Advanced UI 162 checks, Input01 five assertion batches. Reviewed small/large light/dark screenshots. Report: docs/ui/input/INPUT_05_FIX1_REPORT.md. No downstream blockers.

## SIM-GRAPH completion — 2026-10-07

SIM-GRAPH-01 → 05 and follow-up02-FIX1 are DONE, owner review PASS_WITH_LIMITATIONS. Real Dijkstra/A*, directed/undirected edge-aware rendering and the independent step-by-step popup supersede the historical fixed Graph demo limitations recorded earlier in this file. Previous INPUT/CPU acceptance history remains closed.

See [Graph roadmap](TODO_SimulationGraph.md), [owner review](ui/input/SIM_GRAPH_REVIEW.md) and [current Graph contract](technical-handoff/06_GRAPH_CONTRACT.md).

## NAV-RESP-01 — chuyển tab chậm (follow-up 2026-10-07)

- Trạng thái: DONE — OWNER_REVIEW_PASS. Lien/Codex xử lý trực tiếp; không mở lại các phase SIM-GRAPH đã đóng.
- Trigger: sau Tổng quan → Graph/CPU hoặc thao tác ở workspace, sang Bộ dữ liệu có khoảng chờ.
- Scope: MainController cache/mount/disposal; CpuController listener lifecycle; NavigationResponsivenessRunner.
- Fix: dựng Bộ dữ liệu cùng shell; giữ view đã mở gắn trong StackPane, chỉ view hiện tại visible/managed; CPU chỉ đăng ký một scene/window listener và gỡ navigation listener/executors khi đóng vĩnh viễn.
- Verify: navigation41, Graph QA192, Graph lifecycle16 PASS. Đã thử thao tác thư viện trong khi cả worker Graph/CPU bị giữ bằng latch; callback muộn không ghi đè. Không có timing assertion hay stress graph lớn.
- [Review và giới hạn phép đo](ui/input/NAV_RESP_01_REVIEW.md). Không còn blocker trong phạm vi sửa này.

## SIDEBAR-MOTION-01 — DONE (2026-10-07)

- Sidebar trượt thu gọn/mở rộng 220ms, đảo chiều khi bấm lại giữa animation; clip giữ nội dung trong vùng sidebar.
- Giữ Ctrl+B, breakpoint tự thu gọn và ưu tiên lựa chọn thủ công; dừng animation khi đóng/ẩn shell.
- SidebarAnimationRunner13, breakpoint9, navigation41 PASS. Chi tiết tại technical-handoff/09_UI_THEME_SYSTEM.md.

## AUTH-REFRESH-01 — DONE (2026-10-07)

- Thiết kế lại đăng nhập/đăng ký standalone: khối giới thiệu xanh lam–tím–xanh ngọc, hình đồ thị, nền chuyển sắc, form gọn và nút đồng đều.
- Animation mở form360ms, chuyển form240ms; bấm nhanh/focus/cleanup đúng; dưới860px chỉ hiện form, cửa sổ thấp vẫn cuộn được.
- AuthRefreshRunner22 và SidebarAnimationRunner13 PASS; ảnh sáng/tối/nhỏ đã kiểm tra. Không mở lại lịch sử AUTH00–04.
- [Review và ảnh thật](ui/input/AUTH_REFRESH_01_REVIEW.md).

## AUTH-REFRESH-01-FIX1 — DONE (2026-10-07)

Theo feedback của Anh An, giản lược phần trái thành logo vector của ứng dụng, tên Algorithm Studio và một dòng “Trực quan thuật toán”; bỏ slogan, danh sách tính năng và hình đồ thị minh họa. Nền xanh–tím dịu, tăng khoảng trống. Giữ nguyên các controls/bố cục nhập liệu bên phải, animation và responsive behavior. AuthRefreshRunner22 PASS; đã kiểm tra ảnh thực. [Ảnh mới](ui/screenshots/auth-minimal/login-light.png).

## AUTH-TRANSITION-01 — DONE (2026-10-07)

Màn chuyển cảnh logo tối giản cho đăng nhập → workspace và đăng xuất → đăng nhập; fade màn cũ180ms, hiện logo trong khi chuẩn bị, reveal màn mới300ms. Chặn thao tác chồng, khôi phục focus/input, dọn controller cũ và dừng khi cửa sổ ẩn. SceneTransitionRunner14, AuthRefreshRunner22 PASS. [Review/ảnh](ui/input/AUTH_TRANSITION_01_REVIEW.md).
