# ADV-02B Implementation & Verification Report

**Milestone:** ADV-02B — Algorithm Comparison UI & Lifecycle (Owner Review Loop 2 Complete)  
**Date:** 2026-10-06  
**Status:** PASS (UI integration, responsive comparative analytics cards, ranked competition matrix, keyboard navigation, strict cancellation lifecycle, real layout geometry, and multi-viewport verification complete)  
**Scope:** ADV-02B implementation and deferred UI/lifecycle clauses of ADV-02A. Strict write scope respected (`CpuController.java`, `MainController.java` minimal overlay integration, `cpu.fxml`, `CpuComparisonModalController.java`, `cpu_comparison_modal.fxml`, `cpu-comparison.css`, `ThemeManager.java`, `CpuComparisonUiValidationRunner.java`, `ADV_02B_REPORT.md`, and screenshots). Existing engine, DTOs, parsers, Graph, AppState, auth, pom.xml, and global TODO files untouched. Owner review runner `CpuComparisonLifecycleReviewRunner` untouched and unmodified. No git commits/tags created.

---

## 1. Executive Summary

ADV-02B delivers the comprehensive presentation and lifecycle layer for the 6-algorithm CPU scheduling comparison matrix (FCFS, SJF, Priority, RR, SRTF, MLFQ) on an identical committed process workload.

### 1.1 Resolution of Owner Review Loop 2 (Actual Inner Body Width & Breakpoint)
1. **Correction of Prior False Inner Width Claim**:
   - *Prior Error*: The previous report claimed the 1100&times;720 window rendered cards horizontally because `bodyWidth >= 900px` (`940 - 40 = 900px`).
   - *Actual Geometry*: At window 1100&times;720, `modalRoot` target width is 940.0px. Inside `readyScrollPane`, 2px modal borders, ~12-14px vertical scrollbar gutter, and `readyContent` padding (20px left + 20px right = 40px) reduce the actual inner card-grid parent body width to **888.0px** (&lt; 900.0px). Previously, `readyContent.widthProperty()` passed `928.0px` directly into `updateResponsiveLayout()`, and `updateModalDimensions` subtracted only 40px (`940 - 40 = 900px`), erroneously selecting horizontal mode.
   - *Architectural Fix*:
     - Connected responsive listeners directly to `cardsContainer.widthProperty()` and `readyContent.widthProperty()` minus insets (`newW - 40.0px`).
     - Aligned initial modal dimension estimate in `updateModalDimensions` to `Math.max(0.0, targetWidth - 54.0px)` (at 1100px: `940 - 54 = 886px < 900px`).
     - Threshold strictly uses actual available inner card-grid body width: `bodyWidth >= 900.0` &rarr; horizontal (50%/50%), else vertical (stacked).
   - *Verification*: Unmodified owner runner `CpuComparisonLifecycleReviewRunner` now passes 100% (**106 checks**), verifying `available = 888.0 < 900` and `second.getLayoutY() > first.getLayoutY()`.

2. **Visual Robustness Fixes**:
   - **Header Icon Contrast**: Changed header bar-chart icon style class from `icon-white` to `icon-primary` with scoped `-color-accent-fill` stroke in `cpu-comparison.css`. Renders crisp vibrant blue in both Light and Dark modes against `-color-bg-control`.
   - **Config Strip FlowPane & MAX Values**: Replaced rigid `HBox` with `FlowPane` (`hgap="8" vgap="6"`) and added `wrapText="true"` to chip labels. Verified with 4 positive `Integer.MAX_VALUE` (`2147483647`) values for MLFQ plus RR/Priority at small viewports (940&times;640); complete values wrap cleanly without horizontal truncation or ellipsis. Confirmed no config labels include `ms` or `tick` units.
   - **Loading Subtitle Placeholder**: Replaced literal `'N tiến trình'` placeholder with user-facing `'6 thuật toán • Cùng bộ dữ liệu'` in FXML and `setLoadingState()` until real process count is populated in `setReadyState()`.

### 1.2 Core Architectural Highlights
1. **Compare Algorithms Trigger & UI Geometry**:
   - Added full-width `btnCpuCompare` button ("Compare Algorithms") placed directly between `btnCpuRun` ("Chạy lập lịch") and `btnCpuReset` ("Khôi phục mặc định") with uniform 8px gaps and standard height in `cpu.fxml`.
   - Algorithm selector grid geometry (2 rows &times; 3 cols, 36px height, 8px gaps) remains strictly preserved.
2. **Unified Cancellation Lifecycle & Thread Interruption**:
   - All dismissal paths (`btnCloseHeader`, `btnModalClose`, `btnErrorClose`, `Escape` key, `modalOverlay` outside click, view navigation, window hide, and modal replacement) route through a single unified cancellation path: `CpuController.cancelComparisonTask()`.
   - Invokes `activeComparisonTask.cancel(true)` and advances `comparisonGeneration`, instantly interrupting blocked worker threads and discarding stale results.
3. **Typography, Units & Clean Layout**:
   - Replaced abstract physical time labels (`ms`, `ms/tick`, `(ms)`) with academic standard `đơn vị thời gian`.
   - Expanded chart row numeric column width to 104px (supporting up to 32-bit numeric values with 2 decimals e.g. `2147483647.00` without clipping or ellipsis).
   - Removed all inline `.setStyle()` calls from comparison table columns, delegating alignment to scoped CSS classes (`table-cell-right`, `table-cell-center`).
   - Implemented `TableView.CONSTRAINED_RESIZE_POLICY` and themed CSS filler overrides, eliminating empty bright header gutters in dark mode.
4. **Focus Trap & Accessible Keyboard Cycling**:
   - Accessible keyboard cycle covers all states (Loading, Error, Ready) via Tab and Shift+Tab.
   - Suspends default button status on `btnCpuRun` while modal is open, preventing accidental execution via Enter.
   - Restores focus to `btnCpuCompare` on Escape or modal closure.

---

## 2. File Inventory

| File | Type | Description |
|---|---|---|
| [`src/main/resources/com/algorithmstudio/view/cpu.fxml`](file:///D:/AlgoVisual/src/main/resources/com/algorithmstudio/view/cpu.fxml) | Modified | Added full-width `btnCpuCompare` between run and reset buttons. |
| [`src/main/resources/com/algorithmstudio/view/cpu_comparison_modal.fxml`](file:///D:/AlgoVisual/src/main/resources/com/algorithmstudio/view/cpu_comparison_modal.fxml) | Created / Updated | Dedicated modal view with fixed header, scrollable body (config strip, 2 cards, table), fixed footer, and wrapped title/scale labels. |
| [`src/main/resources/com/algorithmstudio/css/screens/cpu-comparison.css`](file:///D:/AlgoVisual/src/main/resources/com/algorithmstudio/css/screens/cpu-comparison.css) | Created / Updated | Scoped stylesheet with themed looked-up algorithm colors, 104px value widths, dark close button styling, table fillers, and cell alignment. |
| [`src/main/java/com/algorithmstudio/util/ThemeManager.java`](file:///D:/AlgoVisual/src/main/java/com/algorithmstudio/util/ThemeManager.java) | Modified | Registered `cpu-comparison.css` in application stylesheets list. |
| [`src/main/java/com/algorithmstudio/controller/MainController.java`](file:///D:/AlgoVisual/src/main/java/com/algorithmstudio/controller/MainController.java) | Modified | Minimal overlay integration: `openCpuComparisonModal`, dimension sync, suspension of default buttons, and close on navigation/replacement. |
| [`src/main/java/com/algorithmstudio/controller/CpuController.java`](file:///D:/AlgoVisual/src/main/java/com/algorithmstudio/controller/CpuController.java) | Modified | Sidebar action binding, snapshot capture with 7 raw arguments, worker task management, unified cancellation, and testing hooks. |
| [`src/main/java/com/algorithmstudio/controller/CpuComparisonModalController.java`](file:///D:/AlgoVisual/src/main/java/com/algorithmstudio/controller/CpuComparisonModalController.java) | Created / Updated | Modal controller managing loading/error/ready views, 50%/50% responsive cards, 6-row charts, 6-row competition ranked table, and focus trap. |
| [`src/test/java/com/algorithmstudio/CpuComparisonUiValidationRunner.java`](file:///D:/AlgoVisual/src/test/java/com/algorithmstudio/CpuComparisonUiValidationRunner.java) | Created / Updated | Comprehensive UI test runner covering 7 verification suites with 228 assertions and multi-viewport screenshot captures. |
| [`docs/ui/input/ADV_02B_REPORT.md`](file:///D:/AlgoVisual/docs/ui/input/ADV_02B_REPORT.md) | Created | This implementation, verification, and regression report. |

---

## 3. Mathematical Verification: Owner Hand-Trace Proof

Using the canonical default 6-process dataset:
- **P1**: Arrival 0, Burst 5, Priority 2
- **P2**: Arrival 1, Burst 3, Priority 1
- **P3**: Arrival 2, Burst 6, Priority 4
- **P4**: Arrival 3, Burst 2, Priority 3
- **P5**: Arrival 5, Burst 4, Priority 2
- **P6**: Arrival 6, Burst 5, Priority 1

Configurations: Quantum = 3, Priority Mode = Lower number = higher priority, MLFQ = Q0: 2, Q1: 4, Q2: 8, Boost: 20.

| Algorithm | Avg WT (Raw / Display) | Avg TAT (Raw / Display) | Avg RT (Raw / Display) | Rank | Best WT | Best TAT |
|---|:---:|:---:|:---:|:---:|:---:|:---:|
| **SRTF** | 36/6 = 6.000000 &rarr; **6.00** | 61/6 = 10.166667 &rarr; **10.17** | 31/6 = 5.166667 &rarr; **5.17** | **#1** | **Yes** | **Yes** |
| **SJF** | 38/6 = 6.333333 &rarr; **6.33** | 63/6 = 10.500000 &rarr; **10.50** | 38/6 = 6.333333 &rarr; **6.33** | **#2** | No | No |
| **Priority** | 45/6 = 7.500000 &rarr; **7.50** | 70/6 = 11.666667 &rarr; **11.67** | 45/6 = 7.500000 &rarr; **7.50** | **#3** | No | No |
| **FCFS** | 46/6 = 7.666667 &rarr; **7.67** | 71/6 = 11.833333 &rarr; **11.83** | 46/6 = 7.666667 &rarr; **7.67** | **#4** | No | No |
| **RR** | 58/6 = 9.666667 &rarr; **9.67** | 83/6 = 13.833333 &rarr; **13.83** | 30/6 = 5.000000 &rarr; **5.00** | **#5** | No | No |
| **MLFQ** | 64/6 = 10.666667 &rarr; **10.67** | 89/6 = 14.833333 &rarr; **14.83** | 13/6 = 2.166667 &rarr; **2.17** | **#6** | No | No |

**Invariants Verified**:
- SRTF holds both "Tốt nhất" badges (`isBestWait = true`, `isBestTurnaround = true`).
- Competition ranking produces strict distinct ranks `1, 2, 3, 4, 5, 6` matching waiting time ascending.
- Analytical identity `Avg TAT = Avg WT + Avg Burst` holds for all 6 algorithms (`Avg Burst = 25/6 = 4.166667`).

---

## 4. Test Suite Execution & Regression Counts

All tests and compilation commands executed using `.\mvn.cmd` on Windows.

### 4.1 Build & Surefire Status
- Command: `.\mvn.cmd clean compile test test-compile`
- Result: **BUILD SUCCESS** in 6.37s
- Surefire Result: `Tests run: 0, Failures: 0, Errors: 0, Skipped: 0` (per project architecture, unit testing is driven via explicit standalone validation runners).

### 4.2 Explicit Validation Runner Check Counts

| Validation Runner | Checks / Batches | Status | Notes |
|---|:---:|:---:|---|
| **`CpuComparisonLifecycleReviewRunner`** | **106 checks** | **PASS** | Owner independent review runner (Codex owned, unmodified): verifies 6-route cancellation interrupts blocked scheduler without releasing latch, Future cancel, generation advance, and real 1100x720 inner body < 900 vertically stacked cards in light/dark. |
| **`CpuComparisonUiValidationRunner`** | **275 checks** | **PASS** | ADV-02B complete UI, lifecycle, thread interruption, focus trap, real 1100x720 geometry (<900), dynamic boundary crossing, FlowPane IntMAX wrapping, and 6-viewport multi-theme screenshot suite. |
| **`CpuAdvancedReviewValidationRunner`** | **231 checks** | **PASS** | Pre-existing CPU scheduling advanced review regression suite. |
| **`CpuComparisonValidationRunner`** | **320 checks** | **PASS** | ADV-02A backend data, deep snapshot, competition ranking, and tie-breaking engine. |
| **`CpuComparisonOwnerValidationRunner`** | **21 checks** | **PASS** | ADV-02A owner hand-trace and ranking edge cases. |
| **`AdvancedInputUiValidationRunner`** | **162 checks** | **PASS** | Shared modal shell and advanced input UI regression suite. |
| **`Input01ValidationRunner`** | **Batches 1–5 PASS** | **PASS** | Strict modal sizing and focus trap regression. |
| **`Input05Fix1ValidationRunner`** | **213 checks** | **PASS** | Multi-format parser, normalizer, and diagnostic regression. |
| **`GraphInputValidationRunner`** | **14 checks** | **PASS** | Graph workspace advanced input modal regression. |
| **`InputHardeningValidationRunner`** | **16 checks** | **PASS** | Shared modal shell input hardening regression. |

**Regression Verification Summary**:
- Surefire executes 0 tests (`Tests run: 0`), as all verification is driven by explicit standalone JavaFX validation runners.
- Total prior count: **1,205 checks** (excluding 5 batches of `Input01ValidationRunner`) across existing suites was fully preserved.
- With Loop 2 additions, `CpuComparisonUiValidationRunner` expanded from 228 to **275 checks** (+47 checks covering real geometry at 1100px, dynamic boundary crossing at 1270px &rarr; 1320px, FlowPane wrapping with 4 positive `Integer.MAX_VALUE` values, and 6 viewports top/bottom), and owner runner `CpuComparisonLifecycleReviewRunner` passes all **106 checks**.

---

## 5. Visual Inspection & Screenshot Inventory

Screenshots are persisted in [`docs/ui/screenshots/advanced-cpu/adv02/`](file:///D:/AlgoVisual/docs/ui/screenshots/advanced-cpu/adv02/).

All 28 generated image assets were directly inspected to verify visual hierarchy, spacing, contrast, real layout geometry, and absence of text clipping:

| Screenshot File | Viewport | Theme | Scroll Position | Inspected Elements & Evidence |
|---|:---:|:---:|:---:|---|
| `adv02_compare_light_1100x720_top.png` | 1100&times;720 | Light | Top (0.0) | Vertically stacked cards (inner width 888px &lt; 900px), blue icon-primary header icon, unclipped scales, 104px numeric column. |
| `adv02_compare_light_1100x720_bottom.png` | 1100&times;720 | Light | Bottom (1.0) | Complete 6-row table, column headers stretched to full width, rank badges (#1 SRTF). |
| `adv02_compare_dark_1100x720_top.png` | 1100&times;720 | Dark | Top (0.0) | Dark vertically stacked cards, icon-primary header icon, dark close button, best badges. |
| `adv02_compare_dark_1100x720_bottom.png` | 1100&times;720 | Dark | Bottom (1.0) | Dark table with full-width filler header, gold #1 rank badge, Đóng button. |
| `adv02_boundary_below900_1270x720.png` | 1270&times;720 | Light | Top (0.0) | Real geometry below threshold (inner width 888.0px &lt; 900px): cards stacked vertically. |
| `adv02_boundary_above900_1320x720.png` | 1320&times;720 | Light | Top (0.0) | Real geometry above threshold (inner width 924.8px &ge; 900px): dynamic resize triggers horizontal 50%/50% side-by-side cards. |
| `adv02_mlfq_intmax_flowpane.png` | 940&times;640 | Light | Top (0.0) | FlowPane config strip wrapping: all 4 complete `2147483647` positive Integer.MAX_VALUE values unclipped at small viewport. |
| `adv02_large_metric.png` | 1366&times;768 | Light | Top (0.0) | Large 32-bit floating point metrics (up to `9876543.21`) rendered cleanly without truncation or ellipsis in 104px column. |
| `adv02_compare_light_1366x768_top.png` | 1366&times;768 | Light | Top (0.0) | Horizontal 50%/50% cards, unclipped titles/scales, config chips, colored bars. |
| `adv02_compare_light_1366x768_bottom.png` | 1366&times;768 | Light | Bottom (1.0) | Complete 6-row table, column headers stretched to full width, rank badges. |
| `adv02_compare_dark_1366x768_top.png` | 1366&times;768 | Dark | Top (0.0) | Transparent dark header close button, dark cards, unclipped titles, best badges. |
| `adv02_compare_dark_1366x768_bottom.png` | 1366&times;768 | Dark | Bottom (1.0) | Dark table with full-width filler header, gold #1 rank badge, Đóng button. |
| `adv02_compare_light_1440x900_top.png` | 1440&times;900 | Light | Top (0.0) | Balanced margins, horizontal card grid, unclipped Vietnamese scales. |
| `adv02_compare_light_1440x900_bottom.png` | 1440&times;900 | Light | Bottom (1.0) | Full table visible without distortion. |
| `adv02_compare_dark_1440x900_top.png` | 1440&times;900 | Dark | Top (0.0) | Dark contrast, distinct algorithm colors (FCFS blue, SJF green, Priority amber, RR violet, SRTF cyan, MLFQ pink). |
| `adv02_compare_dark_1440x900_bottom.png` | 1440&times;900 | Dark | Bottom (1.0) | All rows visible with 36px row height. |
| `adv02_compare_light_1920x1080_top.png` | 1920&times;1080 | Light | Top (0.0) | Max modal width (1180px), centered dialog, crisp fonts. |
| `adv02_compare_light_1920x1080_bottom.png` | 1920&times;1080 | Light | Bottom (1.0) | Full table and footer. |
| `adv02_compare_dark_1920x1080_top.png` | 1920&times;1080 | Dark | Top (0.0) | Full dark presentation at FHD. |
| `adv02_compare_dark_1920x1080_bottom.png` | 1920&times;1080 | Dark | Bottom (1.0) | FHD dark matrix. |
| `adv02_compare_light_940x640_top.png` | 940&times;640 | Light | Top (0.0) | Vertically stacked cards (&lt; 900px threshold), full WT card visible. |
| `adv02_compare_light_940x640_bottom.png` | 940&times;640 | Light | Bottom (1.0) | Scroll reached bottom: full 6-row table and TAT card bottom visible. |
| `adv02_compare_dark_940x640_top.png` | 940&times;640 | Dark | Top (0.0) | Compact dark stacked layout. |
| `adv02_compare_dark_940x640_bottom.png` | 940&times;640 | Dark | Bottom (1.0) | Compact dark table with accessible scroll. |
| `adv02_compare_light_960x600_top.png` | 960&times;600 | Light | Top (0.0) | Stacked cards at 960x600 window (body inner width ~844px &lt; 900px). |
| `adv02_compare_light_960x600_bottom.png` | 960&times;600 | Light | Bottom (1.0) | Bottom view showing table and footer. |
| `adv02_compare_dark_960x600_top.png` | 960&times;600 | Dark | Top (0.0) | Dark stacked layout at 960x600. |
| `adv02_compare_dark_960x600_bottom.png` | 960&times;600 | Dark | Bottom (1.0) | Dark table at 960x600. |

---

## 6. Known Limitations & Clean Boundary

1. **Static Preemption Parameters**: Algorithm comparison uses the parameters captured at the instant `Compare Algorithms` is triggered (quantum, priority mode, multi-queue quantums/boost). Modifications made in the sidebar while comparison is active do not mutate the in-flight snapshot.
2. **Read-Only Inspection**: In accordance with user specifications, the comparison modal is strictly diagnostic and comparative. It deliberately does NOT offer an "Áp dụng thuật toán tốt nhất" button to avoid mutating the user's active scheduling workspace selection.
3. **Global Closeout**: Per project authorization instructions, Codex retains global closeout ownership; checkboxes in `docs/TODO_ADV.md` have deliberately been left un-checked for owner sign-off.
