# ADV-01C Implementation & Visual QA Report

**Milestone:** ADV-01C — CPU Scheduling UI Integration, Responsive Layout & Gantt Visualization (Review Loop 2 Complete)  
**Date:** 2026-10-06  
**Status:** PASS (UI Integration, Geometry, Coordinate Alignment, Short-Segment Legibility, Tooltips, Rendering Width Bounds, and 3,951 Checks Passing)  
**Scope:** ADV-01C only. Engine, DTO, parser contracts preserved; Graph workspace and global closeout remain untouched.

---

## 1. Executive Summary

Milestone ADV-01C delivers the visual, responsive, and interactive frontend integration for the 6 CPU scheduling algorithms (`FCFS`, `SJF`, `Priority`, `RR`, `SRTF`, `MLFQ`) in the Algorithm Studio workspace.

### Review Loop 2 Resolution (Gantt Coordinate Alignment, Legibility & Bounded Width)
Following Review Loop 1 (which resolved the blank vertical height collapse), Review Loop 2 resolves remaining visual precision and legibility findings identified upon inspecting generated images:
1. **Short-Segment Label Truncation Root Cause:**
   - In earlier captures, duration-1 segments (e.g., RR `P5[22,23]`, MLFQ `P2[15,16]`, and `P6[24,25]`) experienced severe text clipping (rendering only `"P / 2"`).
   - This occurred because segment blocks were constrained by an arbitrary `minWidth` coupled with `HBox.Hgrow`, while ruler ticks had `minWidth(0)` plus an extra managed `lastTick`. In uneven-duration workloads, the extra tick node in the ruler shifted all preceding ticks leftward, while individual block clamping distorted proportional widths.
2. **Unified Cumulative-X Positioning Model:**
   - Redesigned `GanttChartPane` to use the **SAME actual cumulative x/width coordinate model** for both `GanttTrack` and `GanttTimelineAxis`.
   - Both track blocks and timeline ticks calculate position from $x = \text{insetsLeft} + (t \times \text{scale})$, accounting for border and padding offsets.
   - Overrode `layoutChildren()` using `resizeRelocate()`. The last tick at $t = \text{makespan}$ is placed at its exact coordinate and does **not** redistribute or compress any preceding ticks.
   - Independent geometric assertions prove that every segment block's start boundary matches its time tick within 1.0px (down to 0.00px), and its end boundary matches the subsequent time tick within 1.0px. Continuity between adjacent blocks is strictly 0.00px.
3. **Short-Segment Legibility & Tooltip Accessibility:**
   - Scaled the base unit time width for ordinary workloads to $\ge 54.0$px per time unit. A duration-1 segment now receives $\ge 54$px width, comfortably displaying full process names (`P5`) and intervals (`22–23`) without text truncation.
   - Installed accessible, complete `Tooltip` instances on every segment block (showing process name, start time, end time, duration) and every ruler tick (showing exact timestamp).
4. **Rendering Width Bound (Safety Ceiling):**
   - Enforced `MAX_RENDER_WIDTH = 24000.0`px as a strict upper bound.
   - High segment counts (120 and 2000 segments) and extreme durations (up to $1,000,000$) are clamped to this ceiling, preventing GPU texture overflow and memory exhaustion (no billion-pixel allocations).
5. **Honest Evaluation of UI Limitations:**
   - Earlier screenshots exhibited truncated short-segment labels due to inadequate pixel-per-unit budgeting; this is now resolved with the wider scrollable content scale ($\ge 54$px/unit).
   - In compact popup dialogs (e.g., 940×640), the Priority Boost field is reachable by vertically scrolling the parameters pane rather than having all fields simultaneously in view without scrolling. This is an expected and functional responsive design trade-off that maintains usability without overflowing the window.

---

## 2. File Modification & Creation Inventory

| File | Type | Description |
|---|---|---|
| `src/main/resources/com/algorithmstudio/view/cpu.fxml` | Modified | Restructured algorithm selector to a 2×3 `GridPane` (33.333% equal columns, 8px gaps); added dynamic parameter containers (`containerQuantum`, `containerPriority`, `containerMlfq`, `containerNoParams`); added explicit height bounds to `ganttContainer`. |
| `src/main/resources/com/algorithmstudio/css/screens/cpu.css` | Modified | Added `.cpu-alg-grid` and `.cpu-alg-toggle` with 36px fixed height and 1px border invariant; optimized `.gantt-block` padding (`4px 3px`) for maximum short-segment label breathing room; styled scrollpane. |
| `src/main/java/com/algorithmstudio/component/GanttChartPane.java` | Modified | Overhauled with unified cumulative-x coordinate layout (`GanttTrack` and `GanttTimelineAxis`), 1:1 boundary alignment, short-segment legibility ($\ge 54$px/unit), complete tooltips, and rendering width bounds (`MAX_RENDER_WIDTH = 24000.0`px). |
| `src/main/java/com/algorithmstudio/controller/CpuController.java` | Modified | Wired 6 algorithm toggle buttons; implemented single `ToggleGroup` invariant; managed parameter containers; removed auto-run on toggle change; formatted metrics to 2 decimals; updated CSV export with CT/TAT/WT/RT. |
| `src/main/java/com/algorithmstudio/controller/CpuInputModalController.java` | Modified | Added 11-argument overloaded constructor carrying draft MLFQ quanta/boost; implemented visibility/managed flags on controls; wired 9-argument parser; implemented modal Cancel, Sample, Apply, and Apply & Run workflows. |
| `src/test/java/com/algorithmstudio/CpuAdv01cUiValidationRunner.java` | Created | Comprehensive UI validation runner testing geometry (36px, 8px gaps), toggle invariants, parameter containers, modal MLFQ integration, genuine execution for all 6 algorithms, exact geometric boundary assertions within 1px, uneven durations, 120/2000 segments, tooltips, and capturing 18 settled screenshots (2,713 checks). |
| `src/test/java/com/algorithmstudio/CpuInputValidationRunner.java` | Modified | Updated to verify all 6 algorithms and updated mathematical expectations for RR $q=3$ sample (39 checks). |
| `src/test/java/com/algorithmstudio/AdvancedInputUiValidationRunner.java` | Modified | Updated expected `valAvgWait` to `9.67` with mathematical proof; replaced Gantt lookup with `gantt.getTrack()`; added async `awaitCondition` (162 checks). |
| `docs/ui/screenshots/advanced-cpu/adv01/*.png` | Created / Updated | 18 multi-viewport screenshots for RR sample, MLFQ workspace, and MLFQ modal popup across light and dark themes. |
| `docs/ui/input/ADV_01C_REPORT.md` | Updated | This report document. |

---

## 3. UI Architecture & Feature Specifications

### 3.1 6-Algorithm Toggle Selector (2 Rows × 3 Equal Columns)
- **Grid Layout**:
  - Row 0: `FCFS` (col 0), `SJF` (col 1), `Priority` (col 2)
  - Row 1: `RR` (col 0), `SRTF` (col 1), `MLFQ` (col 2)
- **Geometry & Invariants**:
  - Equal 33.333333% column constraints (`percentWidth="33.333333"`).
  - Fixed 36px height across all states (`minHeight="36" prefHeight="36" maxHeight="36"`).
  - 8px horizontal gaps (`hgap="8"`) and 8px vertical gaps (`vgap="8"`).
  - 1px border width invariant across normal, hover, selected, and focused states (zero layout jumping).
  - **Single ToggleGroup**: Always exactly 1 button selected. Event filters on mouse click and Space key prevent untoggling the current selection.
  - **Run Trigger**: Switching algorithms cancels pending tasks and updates parameter containers, but does **not** trigger execution. Explicit Run (`btnCpuRun`), Reset (`btnCpuReset`), and modal Apply & Run (`btnApplyRun`) are the sole execution triggers.

### 3.2 Dynamic Parameter Containers
- **Round Robin (`RR`)**: Shows `containerQuantum` (TextField `txtQuantum`, default `3`).
- **Priority**: Shows `containerPriority` (ComboBox `cmbPriorityMode`, options: `"Lower number = higher priority"`, `"Higher number = higher priority"`).
- **MLFQ**: Shows `containerMlfq` with 4 fields:
  - 3-column GridPane for queue quanta: Q0 (`txtMlfqQ0`, default `2`), Q1 (`txtMlfqQ1`, default `4`), Q2 (`txtMlfqQ2`, default `8`).
  - Priority Boost cycle: (`txtMlfqBoost`, default `20`).
- **Non-Parametric (`FCFS`, `SJF`, `SRTF`)**: Shows `containerNoParams` with informational notice.
- Hidden containers are marked both `visible=false` and `managed=false`. Raw text field values are preserved in the DOM when toggling away.

### 3.3 Modal Advanced Input Integration (`CpuInputModalController`)
- **Draft Values**: Overloaded constructor passes current MLFQ values (`q0, q1, q2, boost`) along with quantum and priority mode.
- **Workflow Invariants**:
  - **Hủy (Cancel)**: Closes modal without committing any draft edits.
  - **Dữ liệu mẫu (Sample)**: Resets draft values to canonical defaults (`2, 4, 8, 20`).
  - **Áp dụng (Apply)**: Commits applicable fields only, updates data summary chip, and marks state clean without running.
  - **Áp dụng & Chạy (Apply & Run)**: Commits applicable fields, updates data summary, and triggers `handleRun()` exactly once.

### 3.4 Responsive Gantt Chart Component (`GanttChartPane`)
- **Unified Cumulative-X Model**:
  - Both `GanttTrack` and `GanttTimelineAxis` use a common time-to-pixel scale:
    $$\text{scale} = \frac{\text{netContentWidth}}{\text{makespan}}$$
  - Segment $i$ starts at $\text{insetsLeft} + (\text{start}_i \times \text{scale})$ and ends at $\text{insetsLeft} + (\text{end}_i \times \text{scale})$.
  - Time ruler tick $j$ at timestamp $t_j$ is placed at $\text{insetsLeft} + (t_j \times \text{scale})$.
  - Boundary difference between segment block edges and ruler tick marks is mathematically $0.00$px ($\le 1.0$px asserted).
  - The final tick at $t = \text{makespan}$ is placed at $\text{insetsLeft} + (\text{makespan} \times \text{scale})$ and does **not** redistribute preceding widths.
- **Short-Segment Legibility**:
  - Ordinary workloads use $\text{unitWidth} \ge 54.0$px, giving duration-1 segments $\ge 54$px width. Full process titles (`P5`) and intervals (`22–23`) are fully visible without truncation.
- **Tooltips**:
  - Comprehensive tooltips installed on every segment block (process name, start time, end time, duration) and every tick mark (exact timestamp).
- **Safety Width Ceiling**:
  - `MAX_RENDER_WIDTH = 24000.0`px ensures extreme makespans (e.g. $1,000,000$) or massive workloads (2000 segments) remain bounded and never crash JavaFX GPU texture memory.

### 3.5 Header & Metric Hierarchy
- **Header Quantum Metric**:
  - Round Robin: Displays quantum (e.g. `"3"`).
  - MLFQ: Displays composite quantum string (e.g. `"2/4/8"`).
  - Non-parametric: Displays `"N/A"`.
- **Metrics Strip**:
  - Average Waiting Time: `valAvgWait` formatted to 2 decimals (`9.67`).
  - Average Completion Time: `valAvgCompletion` formatted to 2 decimals (`16.67`).
  - Throughput: `valThroughput` formatted to 2 decimals (`0.24`).
  - Makespan: `valMakespan` (`25`).

---

## 4. Mathematical Handtrace Proof (RR Sample $q=3$)

### Workload Definition
| Process | Arrival Time ($AT$) | Burst Time ($BT$) | Priority |
|:---:|:---:|:---:|:---:|
| **P1** | 0 | 5 | 2 |
| **P2** | 1 | 3 | 1 |
| **P3** | 2 | 6 | 4 |
| **P4** | 3 | 2 | 3 |
| **P5** | 5 | 4 | 2 |
| **P6** | 6 | 5 | 1 |

### Execution Timeline (Quantum $q = 3$, New Arrivals Admitted Before Requeued Process)
1. **$t = 0 \to 3$**: P1 executes 3 units (rem: 2). At $t = 1$, P2 arrives; at $t = 2$, P3 arrives; at $t = 3$, P4 arrives. P1 requeues. Ready queue: `[P2, P3, P4, P1]`.
2. **$t = 3 \to 6$**: P2 executes 3 units (rem: 0). At $t = 5$, P5 arrives; at $t = 6$, P6 arrives. **P2 completes at $t = 6$**. Ready queue: `[P3, P4, P1, P5, P6]`.
3. **$t = 6 \to 9$**: P3 executes 3 units (rem: 3). P3 requeues. Ready queue: `[P4, P1, P5, P6, P3]`.
4. **$t = 9 \to 11$**: P4 executes 2 units (rem: 0). **P4 completes at $t = 11$**. Ready queue: `[P1, P5, P6, P3]`.
5. **$t = 11 \to 13$**: P1 executes 2 units (rem: 0). **P1 completes at $t = 13$**. Ready queue: `[P5, P6, P3]`.
6. **$t = 13 \to 16$**: P5 executes 3 units (rem: 1). P5 requeues. Ready queue: `[P6, P3, P5]`.
7. **$t = 16 \to 19$**: P6 executes 3 units (rem: 2). P6 requeues. Ready queue: `[P3, P5, P6]`.
8. **$t = 19 \to 22$**: P3 executes 3 units (rem: 0). **P3 completes at $t = 22$**. Ready queue: `[P5, P6]`.
9. **$t = 22 \to 23$**: P5 executes 1 unit (rem: 0). **P5 completes at $t = 23$**. Ready queue: `[P6]`.
10. **$t = 23 \to 25$**: P6 executes 2 units (rem: 0). **P6 completes at $t = 25$**. Ready queue: `[]`.

### Derived Metrics & Verification
| Process | Arrival ($AT$) | Burst ($BT$) | Completion ($CT$) | Turnaround ($TAT = CT - AT$) | Waiting ($WT = TAT - BT$) | Response ($RT$) |
|:---:|:---:|:---:|:---:|:---:|:---:|:---:|
| **P1** | 0 | 5 | **13** | $13 - 0 = 13$ | $13 - 5 = \mathbf{8}$ | $0 - 0 = 0$ |
| **P2** | 1 | 3 | **6** | $6 - 1 = 5$ | $5 - 3 = \mathbf{2}$ | $3 - 1 = 2$ |
| **P3** | 2 | 6 | **22** | $22 - 2 = 20$ | $20 - 6 = \mathbf{14}$ | $6 - 2 = 4$ |
| **P4** | 3 | 2 | **11** | $11 - 3 = 8$ | $8 - 2 = \mathbf{6}$ | $9 - 3 = 6$ |
| **P5** | 5 | 4 | **23** | $23 - 5 = 18$ | $18 - 4 = \mathbf{14}$ | $13 - 5 = 8$ |
| **P6** | 6 | 5 | **25** | $25 - 6 = 19$ | $19 - 5 = \mathbf{14}$ | $16 - 6 = 10$ |
| **Total** | — | **25** | **100** | **83** | **58** | **30** |
| **Average**| — | — | $\mathbf{16.666\dots \approx 16.67}$ | $\mathbf{13.833\dots \approx 13.83}$ | $\mathbf{9.666\dots \approx 9.67}$ | $\mathbf{5.00}$ |

- **Average Waiting Time**: $58 / 6 = 9.666\dots \to \mathbf{9.67}$.
- **Average Completion Time**: $100 / 6 = 16.666\dots \to \mathbf{16.67}$.
- **Throughput**: $6 / 25 = \mathbf{0.24}$ processes/unit time.
- **Makespan**: $\mathbf{25}$.

---

## 5. Verification & Test Suite Results

All six test suites were compiled and executed in clean standalone JVM instances, all exiting with code 0:

| Test Runner | Command | Checks | Exit Code | Status |
|---|---|:---:|:---:|:---:|
| `CpuEngineValidationRunner` | `.\mvn.cmd -q exec:java '-Dexec.mainClass=com.algorithmstudio.CpuEngineValidationRunner' '-Dexec.classpathScope=test'` | **300** | 0 | **PASS** |
| `CpuLifecycleValidationRunner` | `.\mvn.cmd -q exec:java '-Dexec.mainClass=com.algorithmstudio.CpuLifecycleValidationRunner' '-Dexec.classpathScope=test'` | **38** | 0 | **PASS** |
| `CpuSrtfMlfqValidationRunner` | `.\mvn.cmd -q exec:java '-Dexec.mainClass=com.algorithmstudio.CpuSrtfMlfqValidationRunner' '-Dexec.classpathScope=test'` | **699** | 0 | **PASS** |
| `CpuInputValidationRunner` | `.\mvn.cmd -q exec:java '-Dexec.mainClass=com.algorithmstudio.CpuInputValidationRunner' '-Dexec.classpathScope=test'` | **39** | 0 | **PASS** |
| `AdvancedInputUiValidationRunner` | `.\mvn.cmd -q exec:java '-Dexec.mainClass=com.algorithmstudio.AdvancedInputUiValidationRunner' '-Dexec.classpathScope=test'` | **162** | 0 | **PASS** |
| `CpuAdv01cUiValidationRunner` | `.\mvn.cmd exec:java '-Dexec.mainClass=com.algorithmstudio.CpuAdv01cUiValidationRunner' '-Dexec.classpathScope=test'` | **2713** | 0 | **PASS** |
| **Total** | | **3951** | | **PASS** |

### Detailed Check Coverage in `CpuAdv01cUiValidationRunner` (2,713 Checks)
1. **Geometry Tests**: All 6 buttons verified for exact 36px height ($\pm 1.0$px), equal width ($\pm 1.0$px), 8px horizontal gaps, 8px vertical gaps, and geometry invariance across unselected, selected, and focused states.
2. **ToggleGroup Invariant**: Clicking or pressing Space on the currently selected toggle button never deselects it; switching toggles strictly deselects the old button and selects the new button.
3. **Parameter Containers Relevance**: Verified visible/managed states for all 6 algorithms.
4. **Run Trigger Invariants**: Verified that selecting an algorithm increments execution version and cancels pending tasks, but does NOT set controller to busy or trigger execution; explicit Run and Reset execute exactly once.
5. **Modal MLFQ Integration**: Verified draft values, Cancel non-committal behavior, Sample default reset (`2, 4, 8, 20`), Apply custom values commit, and Apply & Run single execution.
6. **All 6 Algorithms Execution**: Verified genuine simulation and correct metrics across all 6 engines.
7. **Geometric Boundary Assertions within 1px**: Verified every segment's start and end boundaries match time ticks within 1.0px on:
   - Dedicated uneven durations workload (`[1, 7, 2, 15, 3, 1, 9]`).
   - 120-segment high-concurrency response.
   - 2000-segment massive workload (with bounds $\le \text{MAX_RENDER_WIDTH}$).
   - Restored genuine RR sample workload.
8. **Short-Segment Legibility & Tooltip Completeness**: Verified that duration-1 segment (`P5[22,23]`) has width $\ge 48.0$px (actual $\ge 54$px), labels `"P5"` and `"22–23"` fit inside the block without clipping, and complete tooltips (name, start, end, duration) are present on every block and tick.
9. **Responsive Multi-Viewport Snapshots**: Verified 18 settled layout screenshots across light and dark themes at small and large viewports.

---

## 6. Visual QA & Screenshot Inventory

18 settled layout screenshots were captured and visually self-inspected:

| Filename | Resolution | Theme | Content / Scenario | Gantt Status |
|---|:---:|:---:|---|:---:|
| `adv01_light_1366x768.png` | 1366×768 | Light | Standard workspace, RR sample | **Full Gantt Visible, Legible, 1:1 Aligned** |
| `adv01_dark_1366x768.png` | 1366×768 | Dark | Standard workspace, RR sample | **Full Gantt Visible, Legible, 1:1 Aligned** |
| `adv01_light_1440x900.png` | 1440×900 | Light | Standard workspace, RR sample | **Full Gantt Visible, Legible, 1:1 Aligned** |
| `adv01_dark_1440x900.png` | 1440×900 | Dark | Standard workspace, RR sample | **Full Gantt Visible, Legible, 1:1 Aligned** |
| `adv01_light_1920x1080.png` | 1920×1080 | Light | Full HD workspace, RR sample | **Full Gantt Visible, Legible, 1:1 Aligned** |
| `adv01_dark_1920x1080.png` | 1920×1080 | Dark | Full HD workspace, RR sample | **Full Gantt Visible, Legible, 1:1 Aligned** |
| `adv01_light_940x640.png` | 940×640 | Light | Compact workspace, RR sample | **Full Gantt Visible, Legible, 1:1 Aligned** |
| `adv01_dark_940x640.png` | 940×640 | Dark | Compact workspace, RR sample | **Full Gantt Visible, Legible, 1:1 Aligned** |
| `adv01_light_960x600.png` | 960×600 | Light | Minimum viewport, RR sample | **Full Gantt Visible, Legible, 1:1 Aligned** |
| `adv01_dark_960x600.png` | 960×600 | Dark | Minimum viewport, RR sample | **Full Gantt Visible, Legible, 1:1 Aligned** |
| `adv01_mlfq_light_1366x768.png` | 1366×768 | Light | MLFQ configured workspace | **Full Gantt Visible, Legible, 1:1 Aligned** |
| `adv01_mlfq_dark_1366x768.png` | 1366×768 | Dark | MLFQ configured workspace | **Full Gantt Visible, Legible, 1:1 Aligned** |
| `adv01_mlfq_light_940x640.png` | 940×640 | Light | Compact MLFQ workspace | **Full Gantt Visible, Legible, 1:1 Aligned** |
| `adv01_mlfq_dark_940x640.png` | 940×640 | Dark | Compact MLFQ workspace | **Full Gantt Visible, Legible, 1:1 Aligned** |
| `adv01_popup_mlfq_light_1366x768.png` | 1366×768 | Light | MLFQ Advanced Input Modal | **Modal Form Visible, Fields Accessible** |
| `adv01_popup_mlfq_dark_1366x768.png` | 1366×768 | Dark | MLFQ Advanced Input Modal | **Modal Form Visible, Fields Accessible** |
| `adv01_popup_mlfq_light_940x640.png` | 940×640 | Light | Compact MLFQ Modal | **Modal Form Visible, Fields Accessible via Scroll** |
| `adv01_popup_mlfq_dark_940x640.png` | 940×640 | Dark | Compact MLFQ Modal | **Modal Form Visible, Fields Accessible via Scroll** |

### Self-Review Inspection Findings
- **Gantt Chart Blocks & Boundaries**: Every segment block displays full titles (`P1`–`P6`), visible intervals (`0–3`, `22–23`, etc.), semantic token colors, and 86px height. Boundary lines align strictly with corresponding time ruler ticks below without drift.
- **Short-Segment Legibility**: Segment blocks of duration 1 (`P5[22,23]` in RR, `P2[15,16]` and `P6[24,25]` in MLFQ) are wide ($\ge 54$px) and display full labels without truncation.
- **Scroll Behavior**: Smooth horizontal scrolling is preserved; total content width is strictly capped at $\le 24,000$px regardless of makespan.
- **Modal Popup**: All MLFQ controls (Q0, Q1, Q2, Priority Boost) are functional. In compact viewports (940×640), the parameters pane is scrollable, ensuring all fields and action buttons remain reachable.

---

## 7. Known Limitations & Handoff to ADV-01D

- **Scope Adherence**: All changes were strictly restricted to the specified write scope (`CpuController`, `CpuInputModalController`, `cpu.fxml`, `cpu.css`, `GanttChartPane`, and test validation fixtures). No engine modifications, DTO changes, Graph workspace edits, or git commits/tags were performed.
- **Pre-existing Dirty State**: All pre-existing modified files in the working directory were preserved intact.
- **Readiness**: All 6 test suites pass (3,951 checks total). Milestone ADV-01C is complete and ready for Milestone **ADV-01D** (Full QA & Regression Suite).
