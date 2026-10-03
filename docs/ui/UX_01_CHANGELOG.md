# UX-01 Changelog — Result Hierarchy & Core Workspace Clarity

## 1. Overview
- **Task ID**: UX-01
- **Focus**: Visual Priority & Result Hierarchy in Core Analytical Workspaces (Graph & CPU)
- **Role**: Senior JavaFX UI Architect + Data Visualization UX Designer
- **Status**: UX-01 IMPLEMENTATION COMPLETE — REVIEW PENDING
- **Build / Test**: PASS (`.\mvn.cmd clean compile test` — 0 compile errors, 0 test failures, 28 production Java files, 10 test files)

---

## 2. Key Architecture & Presentation Refinements

### 2.1 Graph Workspace Hierarchy (`graph.fxml`, `graph.css`)
- **Visual Priority Order**:
  1. Shortest path visualization (Dominant canvas surface)
  2. Path + Total Cost (Primary prominent result)
  3. Source / Destination / Algorithm (Quiet secondary metadata)
  4. Secondary actions (Export PNG / Reset)
  5. Advanced JSON / supporting details (Subordinate, collapsed by default)
- **Result Strip Restructuring**:
  - **Top Row (Primary Prominent Result)**:
    - Left: `Đường đi ngắn nhất:` label (`.graph-result-primary-label`, 12px semibold) followed by `.graph-path-chip` displaying `resultPath` (`A → C → E → F → H → I → J → L`) in monospace 13px bold font with high-contrast text and subtle container framing.
    - Right: `Tổng chi phí:` label (`.graph-result-primary-label`, 12px semibold) followed by `resultCost` (`.graph-result-cost-val`, 16px bold accent).
  - **Bottom Row (Secondary Supporting Metadata)**:
    - Inlined quiet row (`.graph-result-meta-row`): `Thuật toán: [resultAlgorithm] • Nguồn: [resultSource] • Đích: [resultDestination]` formatted with 11-12px muted/default typography.
- **Inspector Noise Reduction**:
  - Restyled `.graph-notice-box` from aggressive warning styling to quiet, neutral helper styling (`-color-bg-base`, `-color-separator`, `-color-fg-muted`).
  - Tuned inspector width to 268px (`minWidth="250" prefWidth="268" maxWidth="290"`) to guarantee zero truncation and comfortable breathing room on 960x600.
  - Set `minHeight="180"` on `.graph-canvas-frame` to ensure complete vertical visibility of the result strip in tight viewports.

### 2.2 CPU Scheduling Workspace Hierarchy (`cpu.fxml`, `cpu.css`)
- **Visual Priority Order**:
  1. Gantt Timeline Card (Dominant visual surface)
  2. Key Metrics Strip (Horizontal compact strip)
  3. Process Result Table (Secondary analytical detail)
  4. Scheduling Inspector (Configuration on the left)
  5. Secondary utilities (Export CSV / Reset)
- **Metrics Strip Hierarchy**:
  - Redesigned into a quiet, horizontal metric strip:
    `TG chờ TB  6.8   |   Hoàn tất TB  17.7   |   Thông lượng  0.24   |   Makespan  25`
  - Values (`valAvgWait`, `valAvgCompletion`, `valThroughput`, `valMakespan`) are bold, prominent 15px text (`.cpu-metric-value`).
  - Labels (`cpu-metric-label`) are quiet 12px muted text without trailing colons.
  - Items are separated by subtle 16px-height dividers (`.cpu-metric-sep`).
  - Configured `minWidth="-Infinity"` across all metric items to ensure zero truncation ellipses at 960x600.
- **Gantt & Table Balance**:
  - Gantt Timeline card (`.cpu-gantt-section`) remains visually dominant with clear block interval rendering and crisp border framing.
  - Process table section (`.cpu-table-section`) serves as secondary tabular detail with concise subtitle and tertiary `Xuất CSV` action.
  - Tuned `tableCpu` `minHeight="120"` for seamless responsive fit in 600px viewport.
  - Tuned inspector width to 320px (`minWidth="280" prefWidth="320" maxWidth="350"`), eliminating right-side pressure while keeping all 4 segmented algorithm buttons completely visible without text clipping.

---

## 3. Preserved Behavioral & Technical Contracts
- **Zero Business Logic Drift**: No changes to shortest path calculation (`DemoAlgorithmAdapter`, `GraphRequest`, `GraphResponse`) or CPU scheduling dispatch (`CpuRequest`, `CpuResponse`).
- **Zero Route or State Mutation**: `AppState`, `MainController`, routing, authentication, and user session mechanisms remain 100% untouched.
- **Zero Broken Bindings**:
  - `GraphController`: All `@FXML` fields preserved (`graphNodeCount`, `graphEdgeCount`, `graphCost`, `resultAlgorithm`, `resultSource`, `resultDestination`, `resultCost`, `resultPath`, `graphCanvasContainer`, `btnGraphRun`, `btnGraphReset`, `btnExportGraph`, `sourceNode`, `destinationNode`, `graphAlgorithm`, `graphMode`, `graphPayload`, `uploadDropzone`, `btnChooseFile`, `noticeBox`).
  - `CpuController`: All `@FXML` fields preserved (`cpuProcessCount`, `cpuQuantumMetric`, `avgWaitMetric`, `iconScheduleCard`, `algToggleGroup`, `btnAlgFcfs`, `btnAlgSjf`, `btnAlgPriority`, `btnAlgRr`, `txtQuantum`, `cmbPriorityMode`, `cpuPayload`, `btnCpuReset`, `btnCpuRun`, `iconGanttCard`, `badgeCpuAlg`, `ganttContainer`, `valAvgWait`, `valAvgCompletion`, `valThroughput`, `valMakespan`, `iconTableCard`, `btnExportCpu`, `tableCpu`, `colProcess`, `colArrival`, `colBurst`, `colPriority`, `colCompletion`, `colWaiting`).

---

## 4. Verification & Evidence Artifacts
- **Automated Validation Runner**: `src/test/java/com/algorithmstudio/Ux01ValidationRunner.java`
- **Screenshots Generated** (`docs/ui/screenshots/ux01/`):
  1. `01_graph_result_light.png`: Graph result hierarchy in Light theme (1280x800).
  2. `02_graph_result_dark.png`: Graph result hierarchy in Dark theme (1280x800).
  3. `03_cpu_result_light.png`: CPU Gantt & compact metrics in Light theme (1280x800).
  4. `04_cpu_result_dark.png`: CPU Gantt & compact metrics in Dark theme (1280x800).
  5. `05_graph_compact_960.png`: Graph workspace at 960x600 viewport (canvas dominant, result strip fully visible, no truncation).
  6. `06_cpu_compact_960.png`: CPU workspace at 960x600 viewport (Gantt dominant, metrics strip complete without ellipses, table reachable).
