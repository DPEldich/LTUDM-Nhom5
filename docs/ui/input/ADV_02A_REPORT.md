# ADV-02A Implementation & Verification Report

**Milestone:** ADV-02A — CPU Algorithm Comparison Data, Deep Snapshot, Ranking & Execution Service (Review Loop 1 Complete)  
**Date:** 2026-10-06  
**Status:** PASS (Data model, deep immutable snapshot, 6-algorithm execution service, and ranking verification complete)  
**Scope:** ADV-02A only. Pure Java snapshot, service, comparison result/metrics model, validation runner, and report. UI button, loading state, modal overlay, and chart rendering are intentionally deferred to ADV-02B. No existing files modified, no git commits/tags created.

---

## 1. Executive Summary

ADV-02A delivers the complete, pure-Java backend service and data architecture required for comparing all 6 CPU scheduling algorithms (FCFS, SJF, Priority, RR, SRTF, MLFQ) on an identical committed process workload.

Key achievements:
1. **Deep Immutable Snapshot (`CpuComparisonSnapshot`)**:
   - Deep-captures committed processes and all configuration parameters: RR quantum, Priority interpretation mode, and MLFQ multi-queue parameters (Q0, Q1, Q2, boost).
   - Strict field-specific validation: validates positive integers (`> 0`) and canonical priority mode across ALL configuration fields regardless of the currently selected algorithm. Invalid strings (e.g. `"abc"`, `"-1"`, `"0"`, `""`) and null configurations never silently fall back to defaults.
   - Preserves defaults: quantum=3, priorityMode="Lower number = higher priority", Q0=2, Q1=4, Q2=8, boost=20 (accessible via no-arg configuration convenience factory for tests/defaults).
   - Enforces a minimum of 4 processes and normal input constraints (unique, non-blank, untrimmed names, reserved `"IDLE"` keyword rejection, arrival &ge; 0, burst &gt; 0, 32-bit timeline budget, max 1,000 processes matching shared `CpuSchedulingBudget.MAX_PROCESSES`).
   - Parity with canonical parser: enforces strict string typing on process names via `InputSupport.string` (rejecting numeric, boolean, array, and null names); enforces strict integer typing on priority (explicit null fails, missing priority defaults to 1, non-integer fails). Valid names with comma and quote characters are preserved.
   - Complete immutability: neither mutation of original input lists/JSON nor mutation of generated requests affects snapshot state. Getters return defensive copies.
   - Generates fresh deep `CpuRequest` instances for each of the 6 canonical algorithms in fixed stable order: `FCFS`, `SJF`, `Priority`, `RR`, `SRTF`, `MLFQ`.
2. **Comparison Execution Service (`CpuComparisonService`)**:
   - Executes all 6 algorithms on the calling worker thread (UI thread scheduling deferred to ADV-02B).
   - Instantiates separate working state per algorithm run using the shared real `CpuSchedulingEngine`.
   - Checked cancellation: checks `Thread.currentThread().isInterrupted()` and optional `BooleanSupplier` before and after each algorithm execution. Propagates interruption immediately.
   - Atomic error isolation: any error halts execution with algorithm/field context; no successful partial list is ever returned.
   - Test seams: injectable `AlgorithmScheduler` allows mock/spy inspection, failure injection, and cancellation testing without modifying production paths.
3. **Immutable Comparison Result & Metrics Model (`CpuComparisonResult`, `CpuAlgorithmMetricEntry`)**:
   - `CpuAlgorithmMetricEntry`: encapsulates actual raw unrounded `avgWait`, `avgTurnaround`, `avgResponse`, `avgCompletion`, `throughput`, `makespan`, `rank`, `bestWait`, and `bestTurnaround`. Strictly validates that all metrics are finite and non-negative.
   - Distinguishes metrics: `avgTurnaround` is actual TAT (never confused with CT), and `avgResponse` is actual RT (never replaced with WT).
   - `chartEntries`: exactly 6 entries in FIXED stable order (`FCFS`, `SJF`, `Priority`, `RR`, `SRTF`, `MLFQ`) for horizontal chart rendering.
   - `rankedEntries`: exactly 6 entries sorted by competition rank ascending, breaking ties by stable algorithm index.
4. **Standard Competition Ranking (`1, 1, 3...`) with 1e-9 Tolerance Grouping**:
   - Primary ranking criterion: raw unrounded Average Waiting Time (`avgWait`).
   - Standard competition ranking: tied algorithms receive identical rank; next rank skips by group count.
   - Tolerance grouping with tie anchor: avoids non-transitive comparator issues by sorting by exact raw value first, then grouping with floating-point tolerance `1e-9`.
   - Tie anchor rule: the first element of a group establishes the anchor WT; subsequent elements within `anchorWT + 1e-9` join the group. Elements exceeding anchor by `> 1e-9` initiate a new group with rank equal to their 1-based index.
   - Deterministic tie-breaking: within identical ranks, entries in the ranked table are ordered by stable algorithm sequence.
   - Best badges: all algorithms tied for minimum WT (within `1e-9`) receive `bestWait = true`; all tied for minimum TAT receive `bestTurnaround = true`.
   - All-zero handling: synthetic workloads with zero metrics produce no NaNs; all rank 1 and all receive best badges.

---

## 2. File Inventory

| File | Type | Description |
|---|---|---|
| [`src/main/java/com/algorithmstudio/service/cpu/CpuComparisonException.java`](file:///D:/AlgoVisual/src/main/java/com/algorithmstudio/service/cpu/CpuComparisonException.java) | Created | Exception carrying field context and/or algorithm context with `forField` and `forAlgorithm` factory helpers. |
| [`src/main/java/com/algorithmstudio/service/cpu/CpuComparisonSnapshot.java`](file:///D:/AlgoVisual/src/main/java/com/algorithmstudio/service/cpu/CpuComparisonSnapshot.java) | Created | Deep immutable snapshot of committed processes and all 6-algorithm configurations with strict validation. |
| [`src/main/java/com/algorithmstudio/service/cpu/CpuComparisonService.java`](file:///D:/AlgoVisual/src/main/java/com/algorithmstudio/service/cpu/CpuComparisonService.java) | Created | Pure-Java service running 6 algorithms sequentially on worker thread with cancellation and failure isolation. |
| [`src/main/java/com/algorithmstudio/model/CpuAlgorithmMetricEntry.java`](file:///D:/AlgoVisual/src/main/java/com/algorithmstudio/model/CpuAlgorithmMetricEntry.java) | Created | Immutable scalar metrics entry with raw unrounded metrics, competition rank, and best badges. |
| [`src/main/java/com/algorithmstudio/model/CpuComparisonResult.java`](file:///D:/AlgoVisual/src/main/java/com/algorithmstudio/model/CpuComparisonResult.java) | Created | Immutable comparison result providing fixed chart order, ranked table order, and tie-breaking logic. |
| [`src/test/java/com/algorithmstudio/CpuComparisonValidationRunner.java`](file:///D:/AlgoVisual/src/test/java/com/algorithmstudio/CpuComparisonValidationRunner.java) | Created | Comprehensive verification runner covering 25 scenario groups with 320 counted checks. |
| [`docs/ui/input/ADV_02A_REPORT.md`](file:///D:/AlgoVisual/docs/ui/input/ADV_02A_REPORT.md) | Created | This implementation and verification report document. |

---

## 3. Public APIs Intended for ADV-02B

In ADV-02B, the UI modal controller and background worker consume the following clean public APIs:

### 3.1 Snapshot Creation
```java
// Primary strict capture from canonical JSON with current raw strings from UI controls
// (Every parameter is strictly validated; null or invalid strings fail with field context)
CpuComparisonSnapshot snapshot = CpuComparisonSnapshot.capture(
    cpuPayloadJson,                     // Canonical applied JSON payload
    txtQuantum.getText(),               // Raw Round Robin quantum string
    cmbPriorityMode.getValue(),         // Raw Priority interpretation mode string
    txtMlfqQ0.getText(),                // Raw MLFQ Q0 quantum string
    txtMlfqQ1.getText(),                // Raw MLFQ Q1 quantum string
    txtMlfqQ2.getText(),                // Raw MLFQ Q2 quantum string
    txtMlfqBoost.getText()              // Raw MLFQ priority boost cycle string
);

// Convenience factory for tests/defaults (applies 3, Lower-mode, 2, 4, 8, 20)
CpuComparisonSnapshot snapshot = CpuComparisonSnapshot.captureFromCanonicalJson(cpuPayloadJson);
```

### 3.2 Service Execution (Worker Thread)
```java
// Run comparison across all 6 algorithms with optional cancellation check
CpuComparisonService comparisonService = new CpuComparisonService();
CpuComparisonResult result = comparisonService.compare(snapshot, () -> isCancelled);
```

### 3.3 Consuming Results in UI
```java
// Fixed 6-algorithm order for horizontal chart cards (FCFS, SJF, Priority, RR, SRTF, MLFQ)
List<CpuAlgorithmMetricEntry> chartEntries = result.getChartEntries();
for (CpuAlgorithmMetricEntry entry : chartEntries) {
    String name = entry.getAlgorithm();
    double wt = entry.getAvgWait();               // Raw unrounded, UI formats with %.2f
    double tat = entry.getAvgTurnaround();        // Raw unrounded, UI formats with %.2f
    boolean isBestWT = entry.isBestWait();        // Render "Tốt nhất" badge
    boolean isBestTAT = entry.isBestTurnaround(); // Render "Tốt nhất" badge
}

// 6-row table ordered by competition rank ascending, ties broken by stable algorithm index
List<CpuAlgorithmMetricEntry> rankedEntries = result.getRankedEntries();
for (CpuAlgorithmMetricEntry row : rankedEntries) {
    int rank = row.getRank();                     // 1, 1, 3...
    String name = row.getAlgorithm();
    double wt = row.getAvgWait();
    double tat = row.getAvgTurnaround();
    double rt = row.getAvgResponse();
}

// Global bounds for chart bar scale calculation
double maxWait = result.getMaxWait();
double maxTurnaround = result.getMaxTurnaround();
```

---

## 4. Verification Proof & Mathematical Checks

### 4.1 Independent Hand-Calculated Traces (Fixture A)

Input: `P1(arrival=0, burst=8, priority=2)`, `P2(1, 4, 1)`, `P3(2, 2, 4)`, `P4(3, 1, 3)` with input sequence `P1 -> P2 -> P3 -> P4`.

| Algorithm | Timeline | Avg WT | Avg TAT | Avg RT | Avg CT | Rank | Best Badges |
|---|---|---|---|---|---|---|---|
| **SRTF** | P1[0,1], P2[1,2], P3[2,4], P4[4,5], P2[5,8], P1[8,15] | **2.75** | **6.50** | **0.25** | 8.00 | **1** | Best WT, Best TAT |
| **MLFQ** | P1[0,2], P2[2,4], P3[4,6], P4[6,7], P1[7,11], P2[11,13], P1[13,15] | **5.00** | **8.75** | **1.50** | 10.25 | **2** | - |
| **SJF** | P1[0,8], P4[8,9], P3[9,11], P2[11,15] | **5.50** | **9.25** | **5.50** | 10.75 | **3** | - |
| **RR (q=3)** | P1[0,3], P2[3,6], P3[6,8], P4[8,9], P1[9,12], P2[12,13], P1[13,15] | **6.00** | **9.75** | **2.75** | 11.25 | **4** | - |
| **Priority (Lower=high)** | P1[0,8], P2[8,12], P4[12,13], P3[13,15] | **6.75** | **10.50** | **6.75** | 12.00 | **5** | - |
| **FCFS** | P1[0,8], P2[8,12], P3[12,14], P4[14,15] | **7.00** | **10.75** | **7.00** | 12.25 | **6** | - |

Every algorithm in the comparison service was proved to match a genuine, separate individual run of `CpuSchedulingEngine.schedule(request)` to within `< 1e-9`.

### 4.2 Preemptive Invariant Proofs
- **RT != WT**:
  - SRTF: `RT = 0.25`, `WT = 2.75`. Difference: `2.50`.
  - RR: `RT = 2.75`, `WT = 6.00`. Difference: `3.25`.
  - MLFQ: `RT = 1.50`, `WT = 5.00`. Difference: `3.50`.
  - Confirms RT is recorded from the initial allocation time and never substituted with WT.
- **TAT != CT**:
  - FCFS: `TAT = 10.75`, `CT = 12.25`.
  - Confirms average completion time is distinct from average turnaround time.

---

## 5. Ranking Rules & Tie Anchor Specification

### 5.1 Primary Metric & Sorting
- Ranking is performed on **raw unrounded double** Average Waiting Time (`avgWait`).
- To prevent non-transitive comparison cycles (e.g. `|a - b| < eps && |b - c| < eps` but `|a - c| > eps`), sorting is strictly exact:
  ```java
  sortedByWait.sort(Comparator
      .comparingDouble(CpuAlgorithmMetricEntry::getAvgWait)
      .thenComparingInt(CpuAlgorithmMetricEntry::getStableIndex)
  );
  ```

### 5.2 Tie Anchor Rule & Competition Ranking
- **Tie Anchor Definition**: In the sorted list of raw WT values, the first element of each tie group establishes the tie anchor `anchorWT`.
- Any subsequent element `i` whose WT satisfies `currentWT - anchorWT <= 1e-9` is placed in the same group and assigned `groupRank`.
- When an element exceeds the anchor by `> 1e-9`, a new group is initiated:
  - `anchorWT = currentWT`
  - `groupRank = i + 1` (1-based index in the sorted list)
- This produces standard competition ranking (`1, 1, 3...` or `1, 1, 1, 4...`).

### 5.3 Deterministic Stable Algorithm Order for Ties
- In the 6-row ranked table (`rankedEntries`), entries are ordered by `rank` ascending, and tied ranks are broken by `stableAlgorithmIndex` ascending:
  ```java
  tableList.sort(Comparator
      .comparingInt(CpuAlgorithmMetricEntry::getRank)
      .thenComparingInt(CpuAlgorithmMetricEntry::getStableIndex)
  );
  ```
- Stable index mapping:
  0: FCFS, 1: SJF, 2: Priority, 3: RR, 4: SRTF, 5: MLFQ.
- Completely tied workloads (such as all-zero bursts) produce:
  - FCFS (rank 1), SJF (rank 1), Priority (rank 1), RR (rank 1), SRTF (rank 1), MLFQ (rank 1).
  - All receive `bestWait = true` and `bestTurnaround = true`.

---

## 6. Cancellation & Error Isolation Architecture

1. **Cancellation Propagation**:
   - `checkCancellation()` evaluates `Thread.currentThread().isInterrupted()` and any registered `BooleanSupplier` before starting each algorithm and after finishing all 6.
   - If cancelled, the service throws `InterruptedException` immediately.
   - Any scheduled background task can be aborted via `Future.cancel(true)` without producing partial or stale comparison output.
2. **Error Atomicity**:
   - If an algorithm fails during simulation, the exception is caught and rethrown as `CpuComparisonException` containing the offending algorithm ID.
   - Execution aborts immediately. The service never returns a 4- or 5-algorithm partial result list.

---

## 7. Commands Actually Run, Exit Codes, and Check Counts

All commands executed using `.\mvn.cmd` on Windows Powershell.

| Command | Exit Code | Checks / Batches | Status |
|---|:---:|:---:|:---:|
| `.\mvn.cmd test-compile` | 0 | - | PASS |
| `.\mvn.cmd -q exec:java '-Dexec.mainClass=com.algorithmstudio.CpuComparisonValidationRunner' '-Dexec.classpathScope=test'` | 0 | **320** | **PASS** |
| `.\mvn.cmd -q exec:java '-Dexec.mainClass=com.algorithmstudio.CpuEngineValidationRunner' '-Dexec.classpathScope=test'` | 0 | 300 | PASS (Zero regression) |
| `.\mvn.cmd -q exec:java '-Dexec.mainClass=com.algorithmstudio.CpuSrtfMlfqValidationRunner' '-Dexec.classpathScope=test'` | 0 | 699 | PASS (Zero regression) |
| `.\mvn.cmd -q exec:java '-Dexec.mainClass=com.algorithmstudio.CpuInputValidationRunner' '-Dexec.classpathScope=test'` | 0 | 39 | PASS (Zero regression) |
| `.\mvn.cmd -q exec:java '-Dexec.mainClass=com.algorithmstudio.CpuLifecycleValidationRunner' '-Dexec.classpathScope=test'` | 0 | 38 | PASS (Zero regression) |
| `.\mvn.cmd -q exec:java '-Dexec.mainClass=com.algorithmstudio.CpuAdvancedReviewValidationRunner' '-Dexec.classpathScope=test'` | 0 | 231 | PASS (Zero regression) |

Total counted checks in `CpuComparisonValidationRunner`: **320 checks**.  
Combined test suite passing without regression: **1,627 checks**.

---

## 8. Limitations & Handoff to ADV-02B

### 8.1 Scope Limitations of ADV-02A
- **UI Deferred**: The `Compare Algorithms` button in the sidebar, loading spinner/state, modal overlay dialog, responsive horizontal charts, and TableView presentation are part of ADV-02B.
- **Worker Thread Dispatch**: In ADV-02A, `CpuComparisonService.compare(...)` runs synchronously on the calling thread. The JavaFX background executor integration and platform thread marshal (`Platform.runLater`) belong to ADV-02B.
- **2-Decimal Formatting**: Numerical rounding to 2 decimal places (`%.2f`) is deferred to UI presentation in ADV-02B; ADV-02A comparison and ranking operates strictly on raw double precision.

### 8.2 Handoff Notes for Codex / ADV-02B
- `CpuComparisonSnapshot` is ready to be instantiated directly in `CpuController` when the user clicks the `Compare Algorithms` button.
- The snapshot factory `capture(payload, quantum, priorityMode, q0, q1, q2, boost)` provides complete strict validation of all 6 parameters and will throw field-specific `CpuComparisonException` if the user left any configuration field null or invalid.
- `CpuComparisonResult.getChartEntries()` and `result.getRankedEntries()` are pre-sorted and validated, eliminating the need for sorting or tie-breaking logic in JavaFX controllers.
- Roadmap status remains untouched in accordance with instructions.

Master review PASS: independently ran comparison320 and owner hand-trace21 checks. Strict raw-config/null/type parity verified after one refactor; stable ranking and immutable snapshots reviewed. UI clauses continue in ADV-02B.
