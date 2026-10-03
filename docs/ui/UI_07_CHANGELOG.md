# UI-07 Changelog — CPU Workspace Redesign

## 1. Overview
TASK UI-07 redesigns the CPU Scheduling Workspace (`cpu.fxml`) of AlgoVisual / Algorithm Studio from a legacy vertical form-and-card stack into a high-productivity desktop analytical workspace adhering to Apple-inspired principles (*Clarity · Deference · Depth · Consistency · Softness · Reuse first*). All existing `CpuController` logic, scheduling algorithms (FCFS, SJF, Priority, RR), mock-client integration, `CpuRequest`/`CpuResponse` data models, and `GanttChartPane` rendering contracts are strictly preserved.

---

## 2. Files Changed & Created

### 2.1 New Files
- `src/main/resources/com/algorithmstudio/css/screens/cpu.css`:
  - Implements screen-level styles for `.cpu-workspace`, `.cpu-header`, `.cpu-kpi-chip`, `.cpu-main-split`, `.cpu-inspector`, `.cpu-inspector-scroll`, `.cpu-inspector-section`, `.cpu-segmented-box`, `.cpu-advanced-pane`, `.cpu-payload-input`, `.cpu-visualization`, `.cpu-gantt-section`, `.cpu-gantt-frame`, `.cpu-metrics-strip`, `.cpu-metric-item`, `.cpu-metric-sep`, `.cpu-table-section`, and `.cpu-table-region`.
  - Modernized `.gantt-block-idle`, `.gantt-block-a`, `.gantt-block-b`, `.gantt-block-c`, and `.gantt-block-d` using semantic theme tokens with 0 hardcoded colors.
- `docs/ui/screenshots/ui07/`:
  - `01_cpu_light.png`: Light mode workspace overview (1440×900).
  - `02_cpu_dark.png`: Dark mode workspace overview (1440×900).
  - `03_cpu_rr_result.png`: Round Robin execution state with Gantt timeline, metrics strip, and process table.
  - `04_cpu_table.png`: Process result table section with left-aligned process IDs, right-aligned numbers, and CSV export.
  - `05_cpu_compact_960.png`: Compact desktop workspace view (960×600).

### 2.2 Modified Files
- `src/main/resources/com/algorithmstudio/view/cpu.fxml`:
  - Completely redesigned layout using a split analytical workspace pattern:
    - Top: Compact header with 20px page title, subtitle, and 3 summary KPI chips (`cpuProcessCount`, `cpuQuantumMetric`, `avgWaitMetric`).
    - Left: Scheduling Inspector (280–310px) with dedicated scroll container (`.cpu-inspector-scroll`), 4-column balanced segmented algorithm picker, dynamic parameters for Quantum and Priority, monospace JSON payload editor, single primary "Chạy lập lịch" button, and secondary reset button.
    - Right: Expansive analytical workspace (`HBox.hgrow="ALWAYS"`) containing top Gantt timeline card, horizontal metrics strip, and fluid process result table (`VBox.vgrow="ALWAYS"`).
  - Exactly 0 inline styles (`style=""`) and 0 hardcoded hex colors.
  - Strictly preserved 100% of original `@FXML` element IDs (30 IDs).
- `src/main/java/com/algorithmstudio/component/GanttChartPane.java`:
  - Added responsive expansion constraints (`setMaxWidth(Double.MAX_VALUE)`) on the component root, `track`, and `timelineAxis`.
  - Strictly preserved segment ordering, duration weights, makespan calculations, time axis ticks, and `renderGantt(CpuResponse)` contract.
- `src/main/java/com/algorithmstudio/controller/CpuController.java`:
  - Added dynamic disabling for parameters based on active algorithm (`txtQuantum` enabled only for RR, `cmbPriorityMode` enabled only for Priority).
  - Standardized primary CTA text to "Chạy lập lịch" with play icon (`btnCpuRun`).
  - Added table column alignment discipline: process names left-aligned, numerical metric values right-aligned.
  - Added safe null-checks for icons and action controls.
- `src/main/java/com/algorithmstudio/util/ThemeManager.java`:
  - Registered `cpu.css` in Layer 5 (Screen-specific stylesheets) of the stylesheet pipeline.
- `src/main/resources/com/algorithmstudio/css/app.css`:
  - Removed legacy hardcoded pastel Gantt colors (`#dceaf6`, `#dff3f2`, `#e6f1e8`, `#f8ead8`), deferring Gantt block visual theming entirely to `cpu.css` design tokens.
- `docs/ui/UI_DESIGN_SYSTEM.md`:
  - Added Section 19 (*CPU Scheduling Workspace Patterns*).

---

## 3. Structural Comparison: Legacy vs UI-07 Redesign

| Feature | Legacy CPU Screen | UI-07 Desktop Analytical Workspace |
|:---|:---|:---|
| **Workspace Architecture** | Vertical stack of 3 giant cards (input, Gantt, table) forcing deep vertical scrolling. | Dedicated analytical split workspace: compact top header + 280px left inspector + dominant right analytical pane. |
| **Gantt Timeline** | Sandwiched inside Card 2 beneath inputs, competing with metrics cards. | Visual focus at the top of the analytical pane (`.cpu-gantt-section`), expanding horizontally to fit available width. |
| **Gantt Palette** | Hardcoded pastel hex colors (`#dceaf6`, `#dff3f2`, etc.) causing white leaks in Dark mode. | Semantic design tokens (`-fx-color-accent-soft`, `-color-info-bg`, `-color-success-bg`, `-color-warning-bg`) fully adapted for Light and Dark modes. |
| **Scheduling Inspector** | Form sprawled across Card 1 with competing buttons and unlinked inputs. | Compact 280px inspector (`.cpu-inspector`) with dedicated scrolling, 4-column balanced segmented control, and dynamic field disabling. |
| **Algorithm Controls** | Uneven toggle buttons without column constraints. | Balanced 4-column `GridPane` (25% each) ensuring all 4 algorithm labels remain legible without truncation even at 960px width. |
| **Process Payload Input** | Standard raw TextArea taking primary vertical focus. | Monospace editor within Processes section, sized appropriately (`prefRowCount="6"`, `minHeight="120"`). |
| **Primary Action Hierarchy** | Competing buttons ("Khôi phục dữ liệu mẫu" and "Gửi yêu cầu"). | Exactly one primary action: "Chạy lập lịch" (`.btn-primary`) paired with secondary "Khôi phục mặc định" (`.btn-secondary`). |
| **Result Metrics** | 4 fragmented mini-cards in a grid with custom color styles. | Compact horizontal metrics strip (`.cpu-metrics-strip`) with vertical 1px hairline dividers. |
| **Process Result Table** | Clamped at fixed `prefHeight="220"`, hiding rows and causing nested scrolling. | Fluid analytical table with `VBox.vgrow="ALWAYS"` and `minHeight="160"`, displaying all processes simultaneously. |
| **Column Alignment** | Default left-aligned numbers. | Process column left-aligned; numerical columns (Arrival, Burst, Priority, Completion, Waiting) right-aligned. |
| **Inline Styles** | Multiple inline styles in FXML (`-fx-text-fill: -fx-color-warning`, etc.). | Exactly 0 inline styles; 100% styled via `cpu.css` and semantic classes. |

---

## 4. Preservation of GanttChartPane & Controller Contract

### 4.1 GanttChartPane Contract
- **Root Element**: `ganttContainer` preserved as `StackPane` in FXML and dynamically populated by `CpuController`.
- **Public API**: `renderGantt(CpuResponse data)` untouched.
- **Timeline Math**: Duration-based weight calculations (`duration / makespan`), segment boundaries, time axis ticks, and process labels are 100% identical.
- **Visual-Only Adjustments**: Added `setMaxWidth(Double.MAX_VALUE)` to track and timeline axis for fluid expansion; visual styles moved to tokenized CSS classes.

### 4.2 Controller `@FXML` Bindings Audit
All 30 `@FXML` bindings are verified and preserved:
1. `cpuProcessCount`: Preserved (Label)
2. `cpuQuantumMetric`: Preserved (Label)
3. `avgWaitMetric`: Preserved (Label)
4. `iconScheduleCard`: Preserved (StackPane)
5. `algToggleGroup`: Preserved (ToggleGroup)
6. `btnAlgFcfs`: Preserved (ToggleButton)
7. `btnAlgSjf`: Preserved (ToggleButton)
8. `btnAlgPriority`: Preserved (ToggleButton)
9. `btnAlgRr`: Preserved (ToggleButton)
10. `txtQuantum`: Preserved (TextField)
11. `cmbPriorityMode`: Preserved (ComboBox<String>)
12. `cpuPayload`: Preserved (TextArea)
13. `btnCpuReset`: Preserved (Button)
14. `btnCpuRun`: Preserved (Button)
15. `iconGanttCard`: Preserved (StackPane)
16. `badgeCpuAlg`: Preserved (Label)
17. `ganttContainer`: Preserved (StackPane)
18. `valAvgWait`: Preserved (Label)
19. `valAvgCompletion`: Preserved (Label)
20. `valThroughput`: Preserved (Label)
21. `valMakespan`: Preserved (Label)
22. `iconTableCard`: Preserved (StackPane)
23. `btnExportCpu`: Preserved (Button)
24. `tableCpu`: Preserved (TableView<ProcessMetric>)
25. `colProcess`: Preserved (TableColumn)
26. `colArrival`: Preserved (TableColumn)
27. `colBurst`: Preserved (TableColumn)
28. `colPriority`: Preserved (TableColumn)
29. `colCompletion`: Preserved (TableColumn)
30. `colWaiting`: Preserved (TableColumn)

---

## 5. Verification & Testing

### 5.1 Automated Smoke Tests & Screen Evidence
The validation runner `Ui07CpuValidationRunner` executed the following verification sequence:
- **Light Theme (1440×900)**: Captured `01_cpu_light.png`.
- **Dark Theme (1440×900)**: Captured `02_cpu_dark.png` — verified zero white leaks and high contrast.
- **Algorithm Execution**: Triggered Round Robin schedule run; captured `03_cpu_rr_result.png` with complete Gantt chart timeline, updated metrics strip, and process table.
- **Analytical Table**: Captured `04_cpu_table.png` — verified left-aligned process IDs, right-aligned metrics, and CSV export action.
- **Compact Viewport (960×600)**: Captured `05_cpu_compact_960.png` — verified 280px inspector stability, legible segmented toggles, responsive Gantt chart, and absence of horizontal shell scrollbars.
- **Algorithm Switch Verifications**: Confirmed successful execution across FCFS, SJF, Priority, and Round Robin algorithms.

### 5.2 Build & Static Audit
- `mvn clean compile`: PASS (0 errors, 0 warnings)
- `mvn test`: PASS (0 failures)
- Static Audit:
  - 0 inline styles (`style=""`) in `cpu.fxml`.
  - 0 `layoutX` / `layoutY` in `cpu.fxml`.
  - 0 `11px` font sizes across `cpu.fxml` and `cpu.css`.
  - 0 `hand` cursors across `cpu.fxml` and `cpu.css`.
  - 0 fixed table heights.
  - 0 hardcoded hex colors in `cpu.css`.
