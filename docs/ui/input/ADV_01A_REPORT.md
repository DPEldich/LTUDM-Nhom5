# ADV-01A Implementation & Verification Report

**Milestone:** ADV-01A — CPU Scheduling Engine & Contract Extension (Loop 1 Refactor Complete)  
**Date:** 2026-10-06  
**Status:** PASS (Engine, Contract, and JavaFX Lifecycle verification complete)  
**Scope:** ADV-01A only. Subsequent phases (ADV-01B through ADV-02) remain untouched and queued.

---

## 1. Executive Summary

ADV-01A replaces the placeholder CPU scheduler simulation and hardcoded demo mock in `DemoAlgorithmAdapter` with a genuine, pure-Java scheduling engine architecture. Additionally, Loop 1 resolves JavaFX lifecycle handling, budget boundaries for UI rendering, and adapter contract boundaries.

Key achievements:
1. **Pure-Java Scheduling Engine Architecture**: Implemented in package `com.algorithmstudio.service.cpu`:
   - `CpuSchedulingBudget`: Defensible JavaFX-render bounds (segment budget: 2,000; process budget: 1,000; event budget: 50,000; timeline limit: 2,147,483,647) to avoid UI freeze and excessive scene graph node instantiation.
   - `ProcessWorkingState`: Deep-copy process representation maintaining remaining burst, first start, completion time, turnaround time, waiting time, and response time, leaving input `ProcessTask` instances strictly unmutated.
   - `CpuSchedulingEngine`: Implements genuine FCFS, non-preemptive SJF, non-preemptive Priority (both modes), and event-driven Round Robin.
2. **Deterministic Tie-Breaking & Timeline Invariants**:
   - Tie-breaking: Primary criterion (burst for SJF, priority for Priority), secondary tie-break by arrival time, tertiary tie-break by original input index.
   - Event-driven Round Robin: At quantum expiration, all arrivals occurring up to and including the quantum end time are enqueued into the ready queue *before* the preempted process is requeued.
   - Timeline strictly starts at 0 with explicit `IDLE` segments for non-zero arrival offsets and inter-process idle gaps.
   - Continuous event-driven simulation (no tick-by-tick looping).
   - Thread interruption checks (`Thread.currentThread().isInterrupted()`) to allow clean task cancellation without partial success state.
3. **CPU DTO Extensions**:
   - `ProcessMetric`: Preserved legacy 6-argument constructor and getters; added `firstStart`, `turnaround`, `response`, and new 9-argument constructor.
   - `CpuResponse`: Preserved legacy 8-argument constructor and getters; added `avgTurnaround`, `avgResponse`, and new 10-argument constructor. Unrounded double metrics computed directly (`makespan` from 0, `throughput = processCount / makespan`).
   - `CpuRequest`: Preserved legacy 4-argument constructor and getters; extended MLFQ configuration defaults (`mlfqQ0 = 2`, `mlfqQ1 = 4`, `mlfqQ2 = 8`, `mlfqBoost = 20`) and 8-argument constructor.
   - Unsupported algorithms in this stage (`SRTF`, `MLFQ`) explicitly rejected with `UnsupportedOperationException`.
4. **Adapter Delegation & Graph Preservation**:
   - `DemoAlgorithmAdapter.solveShortestPath`: Preserved byte-for-byte (lines 1 to 64 completely untouched).
   - `DemoAlgorithmAdapter.scheduleCpu`: Restored min 4 process boundary (`processes.size() < 4`), and delegates to `CpuSchedulingEngine.schedule(request)`. Engine itself supports unit fixtures starting from 1 process.
5. **CpuController Asynchronous & Robust Lifecycle Handling**:
   - Both `handleRun()` and `handleReset()` compute off the JavaFX Application Thread on a dedicated daemon thread executor.
   - UI busy state management (`btnCpuRun` disabled with "Đang xử lý…", `btnCpuReset` disabled during computation). Repeated run while busy is rejected.
   - Generation version token (`AtomicLong executionVersion`) invalidates and discards stale calculation results upon subsequent input changes, configuration changes, or view navigation.
   - `cancelPendingTasks()` cancels active in-flight `Future<?>` via `cancel(true)`, increments generation token, and immediately restores `busy = false` on the FX thread.
   - Reused across all invalidation paths: configuration changes (quantum text, priority combo, algorithm toggles), Modal Apply, view navigation away, scene/parent detach via direct `MainController.showView`, and `WindowEvent.WINDOW_HIDDEN`.
   - Window listener uses `addEventHandler(WindowEvent.WINDOW_HIDDEN)` rather than overriding host `setOnHidden`, handles scene already attached to window, and prevents duplicate registrations.
   - Non-blocking `showAlert` with `setSuppressAlertsForTesting(boolean)` prevents modal dialog freeze in automated test runners.
   - Minimal lifecycle hook in `MainController`: `public Object getController(String viewId)`.

---

## 2. File Modification & Creation Inventory

| File | Type | Description |
|---|---|---|
| `src/main/java/com/algorithmstudio/service/cpu/CpuSchedulingBudget.java` | Created | Defines defensible JavaFX render budgets: max 1k processes, 2k segments, 50k events, 32-bit timeline bound. |
| `src/main/java/com/algorithmstudio/service/cpu/ProcessWorkingState.java` | Created | Deep-copy process state tracking remaining burst, first start, completion, TAT, WT, RT. |
| `src/main/java/com/algorithmstudio/service/cpu/CpuSchedulingEngine.java` | Created | Pure-Java engine for FCFS, SJF, Priority (both modes), RR; deterministic tie-breaks, IDLE segments, unrounded double metrics, rejection of SRTF/MLFQ. |
| `src/main/java/com/algorithmstudio/model/ProcessMetric.java` | Modified | Extended with `firstStart`, `turnaround`, `response`; preserved legacy constructor and getters. |
| `src/main/java/com/algorithmstudio/model/CpuResponse.java` | Modified | Extended with `avgTurnaround`, `avgResponse`; preserved legacy constructor and getters. |
| `src/main/java/com/algorithmstudio/model/CpuRequest.java` | Modified | Extended with MLFQ defaults (2/4/8, boost 20); preserved legacy constructor and getters. |
| `src/main/java/com/algorithmstudio/service/DemoAlgorithmAdapter.java` | Modified | CPU method validates min 4 processes and delegates to `CpuSchedulingEngine`; Graph method `solveShortestPath` byte-preserved. |
| `src/main/java/com/algorithmstudio/controller/CpuController.java` | Modified | Async compute off FX thread, generation token, robust `cancelPendingTasks()` restoring busy, config/Apply/detach/window cancellation, testing seams. |
| `src/main/java/com/algorithmstudio/controller/MainController.java` | Modified | Minimal lifecycle hook `getController(String viewId)` for controller inspection during view swapping. |
| `src/test/java/com/algorithmstudio/CpuEngineValidationRunner.java` | Created | Independent pure-Java engine runner verifying hand-calculated Fixture A, edge cases, budgets, and delegation (302 checks). |
| `src/test/java/com/algorithmstudio/CpuLifecycleValidationRunner.java` | Created | Focused JavaFX lifecycle test runner verifying config changes, Apply, navigation detach, window closing, newer run superseding, no stuck busy (38 checks). |
| `docs/ui/input/ADV_01A_REPORT.md` | Created / Updated | This report document. |

---

## 3. Hand-Calculated Verification Proof (Fixture A)

Input: `P1(arrival=0, burst=8, priority=2)`, `P2(1, 4, 1)`, `P3(2, 2, 4)`, `P4(3, 1, 3)`. Input order: `P1 -> P2 -> P3 -> P4`.

### 3.1 FCFS
- Timeline: P1[0, 8], P2[8, 12], P3[12, 14], P4[14, 15]
- Metrics:
  - P1: firstStart=0, CT=8, TAT=8, WT=0, RT=0
  - P2: firstStart=8, CT=12, TAT=11, WT=7, RT=7
  - P3: firstStart=12, CT=14, TAT=12, WT=10, RT=10
  - P4: firstStart=14, CT=15, TAT=12, WT=11, RT=11
- Averages: Avg WT = 7.00, Avg TAT = 10.75, Avg RT = 7.00, Avg CT = 12.25. Makespan = 15, Throughput = 4/15.

### 3.2 SJF (Non-preemptive)
- Timeline: P1[0, 8], P4[8, 9], P3[9, 11], P2[11, 15]
- Metrics:
  - P1: firstStart=0, CT=8, TAT=8, WT=0, RT=0
  - P4: firstStart=8, CT=9, TAT=6, WT=5, RT=5
  - P3: firstStart=9, CT=11, TAT=9, WT=7, RT=7
  - P2: firstStart=11, CT=15, TAT=14, WT=10, RT=10
- Averages: Avg WT = 5.50, Avg TAT = 9.25, Avg RT = 5.50, Avg CT = 10.75. Makespan = 15, Throughput = 4/15.

### 3.3 Priority Mode 1: Lower number = higher priority
- Timeline: P1[0, 8], P2[8, 12], P4[12, 13], P3[13, 15]
- Metrics:
  - P1: CT=8, TAT=8, WT=0, RT=0
  - P2: CT=12, TAT=11, WT=7, RT=7
  - P4: CT=13, TAT=10, WT=9, RT=9
  - P3: CT=15, TAT=13, WT=11, RT=11
- Averages: Avg WT = 6.75, Avg TAT = 10.50, Avg RT = 6.75, Avg CT = 12.00. Makespan = 15, Throughput = 4/15.

### 3.4 Priority Mode 2: Higher number = higher priority
- Timeline: P1[0, 8], P3[8, 10], P4[10, 11], P2[11, 15]
- Metrics:
  - P1: CT=8, TAT=8, WT=0, RT=0
  - P3: CT=10, TAT=8, WT=6, RT=6
  - P4: CT=11, TAT=8, WT=7, RT=7
  - P2: CT=15, TAT=14, WT=10, RT=10
- Averages: Avg WT = 5.75, Avg TAT = 9.50, Avg RT = 5.75, Avg CT = 11.00. Makespan = 15, Throughput = 4/15.

### 3.5 Round Robin q=3
- Timeline: P1[0, 3], P2[3, 6], P3[6, 8], P4[8, 9], P1[9, 12], P2[12, 13], P1[13, 15] (7 segments)
- Order at t=3: P4 arrives, enqueued before P1 requeued -> queue: [P2, P3, P4, P1]
- Metrics:
  - P1: firstStart=0, CT=15, TAT=15, WT=7, RT=0
  - P2: firstStart=3, CT=13, TAT=12, WT=8, RT=2
  - P3: firstStart=6, CT=8, TAT=6, WT=4, RT=4
  - P4: firstStart=8, CT=9, TAT=6, WT=5, RT=5
- Averages: Avg WT = 6.00, Avg TAT = 9.75, Avg RT = 2.75, Avg CT = 11.25. Makespan = 15, Throughput = 4/15.

### 3.6 Round Robin q=1
- Timeline: 15 single-quantum segments.
- Metrics:
  - P1: firstStart=0, CT=15, TAT=15, WT=7, RT=0
  - P2: firstStart=1, CT=11, TAT=10, WT=6, RT=0
  - P3: firstStart=3, CT=8, TAT=6, WT=4, RT=1
  - P4: firstStart=5, CT=6, TAT=3, WT=2, RT=2
- Averages: Avg WT = 4.75, Avg TAT = 8.50, Avg RT = 0.75, Avg CT = 10.00. Makespan = 15, Throughput = 4/15.

### 3.7 Round Robin q=10 (Large Quantum >= max burst)
- Timeline: P1[0, 8], P2[8, 12], P3[12, 14], P4[14, 15]
- Demonstrates equivalence to FCFS: Avg WT = 7.00, Avg TAT = 10.75, Avg RT = 7.00.

---

## 4. Test Execution & Evidence

### 4.1 Compilation
- **Command:** `.\mvn.cmd test-compile`
- **Exit Code:** `0`
- **Result:** `BUILD SUCCESS` (42 main sources + 21 test sources compiled cleanly).

### 4.2 Focused Engine Test Suite
- **Command:** `.\mvn.cmd -q exec:java '-Dexec.mainClass=com.algorithmstudio.CpuEngineValidationRunner' '-Dexec.classpathScope=test'`
- **Exit Code:** `0`
- **Total Checks:** `302` passing checks (`CPU_ENGINE_PASS checks=302`).
- **Coverage:** Fixture A across all 4 algorithms + priority modes + RR q1/q3/q10; RR arrival at quantum end order; initial/gap IDLE segments; deterministic input index tie-break; deep-copy process mutation resistance; excessive events budget protection; 32-bit timeline overflow protection; rejection of SRTF and MLFQ; DTO fields & MLFQ defaults; adapter CPU delegation; Graph method intactness.

### 4.3 Focused JavaFX Lifecycle Test Suite
- **Command:** `.\mvn.cmd -q exec:java '-Dexec.mainClass=com.algorithmstudio.CpuLifecycleValidationRunner' '-Dexec.classpathScope=test'`
- **Exit Code:** `0`
- **Total Checks:** `38` passing checks (`CPU_LIFECYCLE_PASS checks=38`).
- **Scenarios Verified:**
  1. **Config change**: In-flight latch-held task is canceled, generation token advances, `busy` state is restored immediately on FX thread, buttons re-enabled, stale calculation discarded.
  2. **Modal Apply**: Simulating modal Apply cancels active task, advances token, clears busy state, buttons re-enabled.
  3. **Direct showView navigation**: Navigating away via `MainController.showView("overview")` detaches view and cancels in-flight task, restoring busy state.
  4. **Window closing (WINDOW_HIDDEN)**: Window hidden event cancels in-flight task and restores busy state.
  5. **Newer run supersedes older run**: Triggering a newer run while older run is blocked cancels the previous task, increments generation token; older response when unblocked is discarded without overwriting newer response.
  6. **No stuck busy**: Both normal completion and calculation exception properly exit busy state, leaving Run and Reset buttons enabled.

### 4.4 Honest Documentation of Deferred Failures (Legacy Hardcoded Demo Tests)
As identified in Section 2 and Section 4 of `docs/TODO_ADV.md`, legacy UI fixtures from previous milestones checked against the obsolete hardcoded mockup values:
1. `CpuInputValidationRunner`:
   - **Command:** `.\mvn.cmd -q exec:java '-Dexec.mainClass=com.algorithmstudio.CpuInputValidationRunner' '-Dexec.classpathScope=test'`
   - **Exit Code:** `1`
   - **Failure Detail:** Line 20 checks `require(res.getAvgWait() == 6.8 && res.getSegments().size() == 10, "RR sample regression")`.
   - **Root Cause & Rationale:** The obsolete `DemoAlgorithmAdapter` had hardcoded `avgWait = 6.8` for the 6-process sample. Genuine Round Robin calculation with quantum 3 yields `avgWait = 9.67` (`58.0 / 6.0`), because P5 finishes at 23 (wait=14) and P6 finishes at 25 (wait=14). As instructed, this legacy assertion is deferred to subsequent UI QA phases (ADV-01C/ADV-01D) and was NOT silently overwritten with engine output.
2. `AdvancedInputUiValidationRunner`:
   - **Command:** `.\mvn.cmd -q exec:java '-Dexec.mainClass=com.algorithmstudio.AdvancedInputUiValidationRunner' '-Dexec.classpathScope=test'`
   - **Exit Code:** `1`
   - **Failure Detail:** Line 80 checks `require(lblAvgWait.getText().equals("6.8"), "CPU RR wait unchanged")`.
   - **Root Cause & Rationale:** This UI test directly expects the old hardcoded 6.8 label. Deferred to ADV-01C/ADV-01D when the UI result display and test expectations are updated in lockstep.

---

## 5. Architectural & Implementation Limits

1. **Single CPU Architecture**: Assumes single core, 0 context-switch overhead, 0 I/O.
2. **Current Algorithm Scope**: FCFS, SJF (non-preemptive), Priority (non-preemptive, both modes), and Round Robin (event-driven). SRTF and MLFQ are explicitly reserved for phase ADV-01B and are rejected with `UnsupportedOperationException`.
3. **Safety Budgets (Defensible JavaFX-render budgets)**:
   - Maximum 1,000 processes per request (`MAX_PROCESSES`).
   - Maximum 2,000 Gantt segments per schedule (`MAX_SEGMENTS`), preventing excessive JavaFX node rendering on the chart canvas.
   - Maximum 50,000 event/scheduler loop iterations (`MAX_EVENTS`).
   - 32-bit integer timeline overflow protection (`MAX_TIMELINE = Integer.MAX_VALUE = 2,147,483,647`).
4. **Adapter Contract Boundary**:
   - `DemoAlgorithmAdapter` enforces minimum 4 processes (`processes.size() < 4`).
   - `CpuSchedulingEngine` accepts any input with `>= 1` processes for fine-grained unit fixtures.
5. **Lifecycle & Threading**:
   - `CpuController` runs parsing and scheduling on background daemon thread.
   - Generation version token prevents stale responses from committing to the UI when the user reconfigures parameters, modifies inputs, navigates away, or closes the window.
   - Cancellation cleans up resources, interrupts active workers, and restores UI responsiveness immediately on the JavaFX Application Thread.

---

## 6. Conclusion

Phase ADV-01A loop 1 refactor is **COMPLETED**.
All write-scope files comply with strict requirements. No files outside the allowed scope (`README`, `pom.xml`, `AppState`, Graph components, FXML/CSS, global TODO) were edited. Changes remain uncommitted and ready for review.
Master review PASS: independent engine302/lifecycle38 pass; Graph method diff preserved; MainController read-only controller lookup accepted as minimal QA seam. UI demo expected values deferred explicitly to ADV-01C/D. No dependency/model/backend changes.
