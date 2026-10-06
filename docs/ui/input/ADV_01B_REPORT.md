# ADV-01B Implementation & Verification Report

**Milestone:** ADV-01B — CPU Scheduling: SRTF, MLFQ, and Canonical Parser/Validator (Loop 1 Refactor Complete)  
**Date:** 2026-10-06  
**Status:** PASS (SRTF Engine, MLFQ Engine, Parser/Validator Canonical Extension, and 699 Focused Checks Complete)  
**Scope:** ADV-01B only. UI layout (ADV-01C), visual comparison (ADV-02), and global closeout remain queued and untouched.

---

## 1. Executive Summary

ADV-01B delivers full, genuine event-driven implementations for the remaining two CPU scheduling algorithms specified in `docs/TODO_ADV.md` (Sections 3.1–3.4, 4 ADV-01B, and 6): **SRTF** (Shortest Remaining Time First) and **MLFQ** (Multi-Level Feedback Queue with 3 queues, Round Robin at all levels, quantum carry, and periodic priority boost).

### Loop 1 Refactor (MLFQ Boost FIFO Order Correction)
In initial verification, review discovered that the priority boost handler enqueued `newArrivals` at the front of `newQ0` ahead of `running` (if running at level 0) and existing Q0 waiting processes. The specification establishes that arrivals occurring at timestamp $t$ enter the tail of Q0 *before* boost, and boost preserves top-to-bottom FIFO with running treated as the head of its old queue.
Loop 1 corrects the boost queue reconstruction order:
1. **Unfinished running process if level 0** (head of Q0);
2. **Existing Q0 waiting processes** (FIFO);
3. **New arrivals at milestone $t$** (FIFO, admitted to tail of Q0 before lower queues are boosted);
4. **Running process if level 1**, followed by **existing Q1 waiting processes** (FIFO);
5. **Running process if level 2**, followed by **existing Q2 waiting processes** (FIFO).
*(If the running process completed at milestone $t$, it is omitted entirely).*

For lower queues (levels 1 and 2), new arrivals at $t$ correctly remain ahead of boosted lower-queue processes. For level 0, running and existing Q0 processes strictly precede new arrivals at the boost milestone. Additionally, dead variable `interruptedByBoost` was cleanly excised.

In addition, ADV-01B standardizes the input layer (`CpuInputParser` and `CpuInputValidator`):
1. **Canonical Six Algorithm IDs**: Exactly six canonical algorithm identifiers (`FCFS`, `SJF`, `Priority`, `RR`, `SRTF`, `MLFQ`) are accepted across Plaintext, CSV, and JSON. Unknown or unadvertised algorithm names are strictly rejected.
2. **Applicable Configuration Enforcement**: Configuration parameters (quantum, priority mode, MLFQ quanta/boost) are only required for the algorithm that actually utilizes them. SRTF, SJF, and FCFS require neither quantum, priority mode, nor MLFQ settings.
3. **Overloaded Parser with MLFQ Parameters**: An overloaded `parse()` method accepts MLFQ parameters (`mlfqQ0`, `mlfqQ1`, `mlfqQ2`, `mlfqBoost`) without breaking existing 5-argument caller contracts.
4. **Architectural Decision on Process Name "IDLE"**: Process name `"IDLE"` (case-insensitive) is formally reserved to prevent collisions with Gantt chart idle segments and styling (`gantt-block-idle` in `GanttChartPane`).
5. **Architectural Boundary on Minimum Process Count**: The pure scheduling engine accepts single-process workloads (`>= 1` process), allowing granular unit testing; the adapter layer (`DemoAlgorithmAdapter`) strictly preserves the application contract requirement of at least 4 processes.

---

## 2. File Modification & Creation Inventory

| File | Type | Description |
|---|---|---|
| `src/main/java/com/algorithmstudio/service/cpu/ProcessWorkingState.java` | Modified | Extended with `currentQueue` and `remainingQuantum` fields, getters, and setters to support isolated, deep-copy MLFQ state tracking. |
| `src/main/java/com/algorithmstudio/service/cpu/CpuSchedulingEngine.java` | Modified | Implemented genuine event-driven `runSrtf` and `runMlfq`; removed ADV-01A placeholder rejection for SRTF/MLFQ; enforced IDLE process name reservation; enforced MLFQ positive configuration guards and 32-bit overflow guards; implemented Loop 1 boost FIFO correction and removed unused `interruptedByBoost`. |
| `src/main/java/com/algorithmstudio/service/input/CpuInputValidator.java` | Modified | Added public `CANONICAL_ALGORITHMS` set (6 IDs) and `normalizeAlgorithm()`; validated algorithm canonicality; added IDLE process name error diagnostic; validated MLFQ fields when algorithm is MLFQ. |
| `src/main/java/com/algorithmstudio/service/input/CpuInputParser.java` | Modified | Added 9-argument overloaded `parse()` accepting MLFQ parameters; preserved existing 5-argument method with defaults (2, 4, 8, 20); rejected unknown algorithm IDs; enforced integer format. |
| `src/test/java/com/algorithmstudio/CpuEngineValidationRunner.java` | Modified | Adjusted only the unsupported algorithm assertions: removed rejection of SRTF and MLFQ (which are now supported); retained rejection of `UNKNOWN`. All 300 existing checks preserved. |
| `src/test/java/com/algorithmstudio/CpuSrtfMlfqValidationRunner.java` | Created | Comprehensive verification runner: Fixture A SRTF, edge cases, 8 handworked MLFQ traces, Loop 1 counterfixture & negative proof, Q0 waiting FIFO boost tests, canonical IDs, parser/validator rules, invariants, budgets, and an updated bounded randomized tick reference oracle (699 checks). |
| `docs/ui/input/ADV_01B_REPORT.md` | Created / Updated | This report document. |

---

## 3. Algorithmic Specifications & Implementation Details

### 3.1 SRTF (Shortest Remaining Time First) — Event-Driven
- **Preemption Rule**: A running process is preempted by a new arrival **only if** the new arrival has a **strictly smaller** remaining burst (`arrivalBurst < runningRemainingBurst`). If the remaining burst is **equal**, the currently running process retains the CPU.
- **Ready Set Selection**: When the CPU becomes idle or the running process completes/preempts, the candidate with the smallest remaining burst is selected from the ready set.
- **Deterministic Tie-Breaking**:
  1. Primary: smallest remaining burst.
  2. Secondary: earliest arrival time.
  3. Tertiary: original input index.
- **Segment Coalescing**: When future arrivals do not preempt the running process, the engine continues execution without fragmenting the Gantt segment into unnecessary tick-sized slices.
- **Zero Tick Loops**: Advances directly to the earliest arrival time or process completion time.

### 3.2 MLFQ (Multi-Level Feedback Queue) — Event-Driven
- **Queue Structure**: Three priority levels: Q0 (highest), Q1, Q2 (lowest). Default quanta: `[2, 4, 8]`. Round Robin at every level, including Q2.
- **Initial Admission**: All new arrivals enter at the tail of Q0.
- **Higher-Queue Preemption & Quantum Carry**:
  - When a process from Q1 or Q2 is running and a new process arrives (which always enters Q0), the lower-queue process is immediately preempted.
  - The preempted process keeps its remaining quantum (**quantum carry**).
  - The preempted process is returned to the **FRONT** of its current queue (`queues[level].addFirst(running)`).
- **Quantum Expiration & Demotion**:
  - When a process exhausts its quantum without completing:
    - Level 0 $\rightarrow$ demoted to tail of Q1, assigned Q1 quantum.
    - Level 1 $\rightarrow$ demoted to tail of Q2, assigned Q2 quantum.
    - Level 2 $\rightarrow$ remains in Q2, placed at tail of Q2, assigned Q2 quantum.
- **Periodic Priority Boost**:
  - Configurable cycle `mlfqBoost` (default 20). Triggers at $t = \text{boost}, 2\times\text{boost}, \dots$ ($t > 0$).
  - At boost milestone: all arrived, incomplete processes across Q0, Q1, and Q2 are moved to Q0, and their allotments are reset to `mlfqQ0`.
  - Queue rebuilding order at boost (Loop 1 refactored):
    1. Unfinished running process if level 0;
    2. Existing Q0 waiting processes (FIFO);
    3. New arrivals at timestamp $t$ (FIFO);
    4. Running process if level 1, then existing Q1 waiting processes (FIFO);
    5. Running process if level 2, then existing Q2 waiting processes (FIFO).
  - Completed processes at $t$ are omitted.
  - Quantum expiry at $t$ is replaced by boost (returns to Q0 with reset quantum).
- **Idle Jump & Absolute Next Boost**:
  - When all queues are empty, the timeline jumps directly to the next arrival, recording an `IDLE` segment.
  - Intermediate boost milestones during idle epochs are skipped without tick loops ("Không boost tiến trình chưa đến").
  - The next boost milestone is calculated strictly based on absolute time: `((currentTime / boost) + 1) * boost`.
- **Long Time Arithmetic**:
  - All time arithmetic and milestone calculations use 64-bit `long` to prevent 32-bit overflow before validating against `CpuSchedulingBudget.MAX_TIMELINE`.

### 3.3 Architectural Decisions
1. **Reserved Process Name "IDLE"**:
   - *Problem*: In Gantt rendering (`GanttChartPane.java` line 73), segments named `"IDLE"` are styled as `gantt-block-idle` (hatched/subtle background). A process named "IDLE" would be rendered as CPU downtime and create ambiguous metric reporting.
   - *Decision*: Process name `"IDLE"` (case-insensitive) is formally reserved. `CpuInputValidator` flags it with `InputDiagnostic(ERROR, ...)` and `CpuSchedulingEngine` throws `IllegalArgumentException`.
2. **Pure Engine vs Adapter Boundary**:
   - `CpuSchedulingEngine` accepts unit workloads with $\ge 1$ process, allowing targeted algorithmic verification.
   - `DemoAlgorithmAdapter.scheduleCpu` enforces the production contract requirement of $\ge 4$ processes (`processes.size() < 4`).

---

## 4. Hand-Calculated Verification Proofs

### 4.1 Fixture A SRTF
Input: `P1(arrival=0, burst=8, priority=2)`, `P2(1, 4, 1)`, `P3(2, 2, 4)`, `P4(3, 1, 3)`.
- $t=0$: P1 runs.
- $t=1$: P2 arrives (burst 4 < remaining 7). Preemption! Segment: `P1[0, 1]`.
- $t=2$: P3 arrives (burst 2 < remaining 3). Preemption! Segment: `P2[1, 2]`.
- $t=3$: P4 arrives (burst 1 == remaining 1 of P3). **Equal remaining retains running!** P3 continues.
- $t=4$: P3 completes. Segment: `P3[2, 4]`. Ready set: P4(1), P2(3), P1(7). P4 chosen.
- $t=5$: P4 completes. Segment: `P4[4, 5]`. Ready set: P2(3), P1(7). P2 chosen.
- $t=8$: P2 completes. Segment: `P2[5, 8]`. Ready set: P1(7). P1 chosen.
- $t=15$: P1 completes. Segment: `P1[8, 15]`.
- **Metrics**:
  - P1: firstStart=0, CT=15, TAT=15, WT=7, RT=0
  - P2: firstStart=1, CT=8, TAT=7, WT=3, RT=0
  - P3: firstStart=2, CT=4, TAT=2, WT=0, RT=0
  - P4: firstStart=4, CT=5, TAT=2, WT=1, RT=1
- **Averages**:
  - $\text{Avg WT} = (7 + 3 + 0 + 1) / 4 = 2.75$
  - $\text{Avg TAT} = (15 + 7 + 2 + 2) / 4 = 6.50$
  - $\text{Avg RT} = (0 + 0 + 0 + 1) / 4 = 0.25$
  - $\text{Makespan} = 15$, $\text{Throughput} = 4 / 15$.

### 4.2 MLFQ Handworked Traces & Counterfixtures
- **Counterfixture (Loop 1 Verified)**:
  - Input: `P1(0, 10)`, `P2(0, 10)`, `P3(5, 1)`. Quanta: `q0=4, q1=8, q2=16`, Boost: `5`.
  - $t=0..4$: `P1[0, 4]` in Q0, demoted to Q1 (rem=6).
  - $t=4..5$: `P2[4, 5]` in Q0 (level 0).
  - At $t=5$: Boost milestone triggers. P3 arrives.
  - Correct order at boost: P2 (unfinished level 0), then P3 (new arrival), then P1 (Q1).
  - Timeline prefix: `P1[0, 4]`, `P2[4, 5]`, `P2[5, 9]` (P2 resumes at 5 before P3!), `P3[9, 10]`.
  - Negative proof verified: P3 does NOT run at $t=5$.
- **Existing Q0 Waiting + New Arrival at Boost**:
  - Input: `P1(0, 10)`, `P2(0, 10)`, `P3(0, 10)`, `P4(5, 1)`. Quanta: `[3, 6, 12]`, Boost: `5`.
  - At $t=5$: P2 is running in Q0; P3 is waiting in Q0; P4 arrives at $t=5$; P1 is in Q1.
  - Verified order: `P2[5, 8]`, `P3[8, 10]`, `P3[10, 13]`, `P4[13, 14]`. P3 strictly precedes P4.
- **Trace 1 (Demotion & Q2 Execution)**:
  - `P1(0, 16)`: `P1[0, 2]` (Q0), `P1[2, 6]` (Q1), `P1[6, 14]` (Q2), `P1[14, 16]` (Q2 completion).
- **Trace 2 (Higher-Queue Preempt with Quantum Carry & Return to FRONT)**:
  - `P1(0, 10)`, `P2(3, 1)`: `P1[0, 2]` (Q0), `P1[2, 3]` (Q1 ran 1, carries 3), `P2[3, 4]` (Q0), `P1[4, 7]` (resumes FRONT of Q1 with carried quantum 3!), `P1[7, 11]` (Q2 completes).
- **Trace 3 (Priority Boost & Simultaneous Arrival from Lower Queue)**:
  - `P1(0, 25)`, `P2(20, 2)`: P1 in Q2 at $t=20$. P2 enters Q0 ahead of boosted lower-queue P1: `P2[20, 22]`, `P1[22, 24]`, `P1[24, 27]`.
- **Trace 4 (Idle Jump Skipping Boost Milestones)**:
  - `P1(0, 2)`, `P2(45, 3)`: `P1[0, 2]`, `IDLE[2, 45]`, `P2[45, 47]`, `P2[47, 48]`.
- **Trace 5 (Arrival & Input Index Tie-Breaking at Q0)**:
  - `PA(0, 3)`, `PB(0, 3)`: `PA[0, 2]`, `PB[2, 4]`, `PA[4, 5]`, `PB[5, 6]`.
- **Trace 6 (Completion Coinciding with Boost)**:
  - `P1(0, 14)`, `P2(0, 25)`: P1 completes at exactly $t=20$ (`P1[12, 20]`); never re-enqueued during boost.
- **Trace 7 (Quantum Expiration Coinciding with Boost)**:
  - Quanta `[2, 4, 8]`, Boost `6`: `P1[2, 6]` completes Q1 quantum at $t=6$. Boost replaces demotion $\rightarrow$ returns to Q0.
- **Trace 8 (Custom Quanta & Boost)**:
  - Quanta `[1, 2, 3]`, Boost `5`: verified across 5 segments.

---

## 5. Test Execution & Evidence

### 5.1 Compilation
- **Command:** `.\mvn.cmd test-compile`
- **Exit Code:** `0`
- **Result:** `BUILD SUCCESS` (42 main + 22 test sources compiled cleanly).

### 5.2 Focused SRTF & MLFQ Suite (`CpuSrtfMlfqValidationRunner`)
- **Command:** `.\mvn.cmd -q exec:java '-Dexec.mainClass=com.algorithmstudio.CpuSrtfMlfqValidationRunner' '-Dexec.classpathScope=test'`
- **Exit Code:** `0`
- **Total Checks:** `699` passing checks (**`CPU_SRTF_MLFQ_PASS checks=699`**).
- **Scope Verified:**
  1. Fixture A SRTF exact timeline and metrics.
  2. Strict smaller preemption and equal remaining retention in SRTF.
  3. Deterministic tie breaking and multi-preemption cascades in SRTF.
  4. MLFQ Traces 1 through 8.
  5. Loop 1 Counterfixture (`P1[0,4], P2[4,5], P2[5,9], P3[9,10]`) with negative proof on P3.
  6. Existing Q0 waiting FIFO priority over new arrivals at boost.
  7. Mid-quantum arrival inside Q0 ending at boost preserving FIFO.
  8. Canonical 6 algorithm IDs accepted, unknown rejected.
  9. Applicable configuration requirements (only require relevant fields).
  10. Overloaded parser with MLFQ fields & invalid MLFQ configuration rejection.
  11. Reserved `"IDLE"` process name rejection in validator and engine.
  12. Adapter $\ge 4$ processes boundary vs pure engine $\ge 1$ process.
  13. Invariants (conservation of busy time, makespan, metric equations, input immutability, determinism) across all 6 algorithms.
  14. Safety budgets (50k events, 2k segments, 32-bit timeline) and thread interruption responsiveness.
  15. Updated bounded randomized tick reference oracle cross-verification across 10 randomized workloads for both SRTF and MLFQ.

### 5.3 Engine Regression Suite (`CpuEngineValidationRunner`)
- **Command:** `.\mvn.cmd -q exec:java '-Dexec.mainClass=com.algorithmstudio.CpuEngineValidationRunner' '-Dexec.classpathScope=test'`
- **Exit Code:** `0`
- **Total Checks:** `300` passing checks (**`CPU_ENGINE_PASS checks=300`**).

### 5.4 Input Hardening & Graph Suites
- **Command:** `.\mvn.cmd -q exec:java '-Dexec.mainClass=com.algorithmstudio.InputHardeningValidationRunner' '-Dexec.classpathScope=test'`
  - **Exit Code:** `0` (**`INPUT_HARDENING_PASS checks=16`**).
- **Command:** `.\mvn.cmd -q exec:java '-Dexec.mainClass=com.algorithmstudio.GraphInputValidationRunner' '-Dexec.classpathScope=test'`
  - **Exit Code:** `0` (**`GRAPH_INPUT_PASS checks=14`**).

### 5.5 Honest Documentation of Legacy Failure (`CpuInputValidationRunner`)
- **Command:** `.\mvn.cmd -q exec:java '-Dexec.mainClass=com.algorithmstudio.CpuInputValidationRunner' '-Dexec.classpathScope=test'`
- **Exit Code:** `1`
- **Failure:** Line 20 checks `require(res.getAvgWait() == 6.8 && res.getSegments().size() == 10, "RR sample regression")`.
- **Root Cause & Status:** As documented in `docs/TODO_ADV.md` (Sections 2 and 4), this test expects the obsolete hardcoded demo mockup `6.8`. Genuine Round Robin scheduling yields `avgWait = 9.67`. Per specifications, updating UI test assertions is reserved for ADV-01C/ADV-01D and was not altered here.

---

## 6. Conclusion & Gate Verification

Phase ADV-01B Loop 1 refactor is **COMPLETED and VERIFIED**:
- MLFQ boost FIFO ordering strictly adheres to the roadmap specification without new arrivals jumping ahead of level 0 running or existing Q0 processes.
- Unused `interruptedByBoost` dead variable eliminated.
- Test suites: 699 checks (`CpuSrtfMlfqValidationRunner`) + 300 checks (`CpuEngineValidationRunner`) + 16 checks (`InputHardeningValidationRunner`) + 14 checks (`GraphInputValidationRunner`) pass cleanly.
- Strict write-scope boundaries respected: zero edits to UI controllers, FXML, CSS, README, pom, global TODO, or handoff.
- Changes remain uncommitted and ready for review.
Master review PASS: independently ran699 checks after boostFIFO correction; source reviewed SRTF/MLFQ invariants and parser applicable configs. Existing demo RR tests explicitly deferred to UI QA; no downstream comparison until Task1 review.
