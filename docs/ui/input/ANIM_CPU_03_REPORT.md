# ANIM-CPU-03 Implementation & Verification Report

**Milestone:** ANIM-CPU-03 — Step-by-Step CPU Simulation Modal Integration  
**Date:** 2026-10-06  
**Status:** OWNER_REVIEW_PASS — 8,423 functional assertions across 12 runners. Owner independently ran UI384, lifecycle102 and stress118, inspected source diff and actual viewport screenshots. Surefire discovers zero tests; explicit runner assertions provide functional evidence.  
**Scope:** Phase 03 popup integration only. Downstream tasks (ANIM-CPU-04/05) remain unstarted. Phase 01 and Phase 02 engines, traces, and replay algorithms preserved 100%.

---

## 1. Executive Summary

Task **ANIM-CPU-03** integrates the step-by-step CPU simulation modal into the AlgoVisual desktop application under Java 17 and JavaFX 17. The implementation delivers an interactive, accessible, and high-performance overlay window that animates execution across all six scheduling algorithms (FCFS, SJF, Priority, RR, SRTF, MLFQ) without mutating main application state or rerunning the engine during playback.

### Key Architectural Achievements:
1. **Header Entry Button & Wrapping Architecture**:
   - Secondary button `btnCpuSimulate` ("Mô phỏng từng bước") added inside Gantt header card beside title and algorithm badge.
   - Container uses a responsive `FlowPane` with dynamic spacer width calculation. Actions align or wrap according to actual available header width; there is no fixed scene-width breakpoint.
   - Entry disabled while background scheduling is active; duplicate modal open requests are strictly rejected.
2. **Dedicated Daemon Worker & Immutable Snapshot Capture**:
   - Captures committed canonical payload + selected algorithm + raw applicable configuration strings on FX thread.
   - Does NOT capture uncommitted modal drafts or stale `currentResponse`.
   - Dedicated daemon executor (`cpu-simulation-worker`) computes `CpuSimulationSnapshot.capture(...)` and trace off the FX thread.
   - Algorithm applicability validation enforced: FCFS ignores hidden invalid Round Robin quantum or MLFQ parameters; RR, MLFQ, and Priority validate only their relevant fields.
   - Modal opens immediately in `LOADING` state without autoplay.
3. **Injectable Trace Generation Seam**:
   - Minimal test seam `@FunctionalInterface SimulationTraceProvider` on `CpuController` enables deterministic worker latch tests with true thread interruption (`InterruptedException`).
4. **Independent Replay Gantt Chart Component (`CpuReplayGanttPane`)**:
   - Visualizes executed segment prefix + smoothly growing fractional block driven by monotonic replay view playhead.
   - Tooltip displays dynamically calculated executed duration with double precision (e.g. `Đã chạy: 0.5`), removing final segment denominator.
   - Future unreached blocks are hidden and mouse-transparent.
   - Caches a single `CpuResponse` DTO defensively on `setTrace()` to avoid repeated copying.
   - Cap geometry at 24,000px for multi-billion time ranges. Clean `clear()` method detaches bindings and unbinds geometry.
5. **Persistent Virtualized Queues & Milestone-Only Updates**:
   - Persistent `ListView`s for single Ready Queue and three MLFQ priority levels (Q0, Q1, Q2) with fixed viewport heights.
   - Queue items and explanation items update ONLY when `currentFrameIndex` changes, preserving scroll position and eliminating layout lag.
   - Separate `lblRunningQuantumInfo` updates on every interpolation tick for smooth real-time progress.
   - Virtualized ListViews handle up to 1,000 arrivals without creating 1,000 static `Label` nodes in the scene graph.
6. **Stable TableView Identity & Gated Completion Metrics**:
   - Table row instances created once on modal initialization; in-place property updates preserve selection and scroll position.
   - CT, WT, TAT, and RT display em-dash (`—`) until process status reaches `COMPLETED`.
   - Final summary statistics card visible strictly in state `FINISHED`, using `OrThrow` accessors (`getAvgWaitOrThrow()`, `getMakespanOrThrow()`, etc.) to prevent `OptionalDouble`/`OptionalInt` format crashes.
7. **Idempotent Lifecycle, Cancellation & Thread Interruption**:
   - Generation guard (`simulationGeneration`) + `Future.cancel(true)` across all six close routes: Header X button, Footer Close button, Escape key, Backdrop click, Navigation away, and Window hide.
   - `cancel()` is idempotent (`if (this.cancelled) return;`), preventing duplicate cancellation listener invocations.
   - Active modal closed automatically when main Reset or Apply occurs, stopping Timelines and freeing sessions.
   - Main `btnCpuRun` default button suspended while modal is active; background Enter key cannot trigger execution.
   - Escape key dismisses modal and restores keyboard focus to `btnCpuSimulate`.
8. **Responsive Breakpoint Layout**:
   - Driven exclusively by actual measured `cardsContainer` inner width.
   - Side-by-side ($38\% : 62\%$) when width $\ge 900$px; stacked ($100\%$) when width $< 900$px.
   - Controls adhere to strict 36px height, 8px even gaps, 96px equal width for Prev/Next/Reset, and 120px fixed width for Play.

---

## 2. File Modification & Creation Inventory

| File | Type | Description |
|---|---|---|
| `src/main/java/com/algorithmstudio/component/CpuReplayGanttPane.java` | Created | Independent replay Gantt component with fractional block drawing, playhead, dynamic executed tooltip, and cached response DTO. |
| `src/main/resources/com/algorithmstudio/view/cpu_simulation_modal.fxml` | Created | Step-by-step CPU simulation modal view with FlowPane overview, virtualized queue containers, stable table, and 36px footer controls. |
| `src/main/resources/com/algorithmstudio/css/screens/cpu-simulation.css` | Created | Scoped styling for simulation modal, state badges, queue lists, metrics, and control button dimensions. |
| `src/main/java/com/algorithmstudio/controller/CpuSimulationModalController.java` | Created | Controller managing replay session, monotonic Timeline, persistent virtualized ListViews, keyboard focus trap, and idempotent lifecycle. |
| `src/main/java/com/algorithmstudio/controller/MainController.java` | Modified | Registered simulation modal loading, opening, dimension updates, and clean dismissal in `closeModal()`. |
| `src/main/resources/com/algorithmstudio/view/cpu.fxml` | Modified | Updated Gantt header to FlowPane containing title box, spacer, and actions with `btnCpuSimulate`. |
| `src/main/resources/com/algorithmstudio/css/screens/cpu.css` | Modified | Scoped rules for `.cpu-gantt-header` and `.cpu-btn-simulate`. |
| `src/main/java/com/algorithmstudio/controller/CpuController.java` | Modified | Bound `btnCpuSimulate`, daemon worker execution with generation checks, `SimulationTraceProvider` seam, and modal cancellation in `cancelPendingTasks()`. |
| `src/main/java/com/algorithmstudio/util/ThemeManager.java` | Modified | Registered `/com/algorithmstudio/css/screens/cpu-simulation.css` in stylesheet registry. |
| `src/test/java/com/algorithmstudio/CpuSimulationUiValidationRunner.java` | Created | Comprehensive UI validation runner testing all 6 algorithms, controls, virtualization, layout breakpoint, and screenshot capture (**169 checks**). |
| `src/test/java/com/algorithmstudio/CpuSimulationLifecycleValidationRunner.java` | Created | Lifecycle validation runner verifying thread interruption across 6 close routes, focus return, and session disposal (**111 checks**). |
| `docs/ui/screenshots/animation-cpu/cpu-simulation-light-1366.png` | Created | High-fidelity screenshot of Light theme at 1366x768 (65,620 bytes). |
| `docs/ui/screenshots/animation-cpu/cpu-simulation-narrow-940.png` | Created | High-fidelity screenshot of narrow responsive layout at 940x640 (60,007 bytes). |
| `docs/ui/screenshots/animation-cpu/cpu-simulation-dark.png` | Created | High-fidelity screenshot of Dark theme at 1366x768 (62,462 bytes). |
| `docs/ui/input/ANIM_CPU_03_REPORT.md` | Created | This canonical report document. |

---

## 3. Concrete Verification & Assertion Evidence

All tests executed independently in separate JVM runs with zero failures and zero regressions:

### 3.1 Phase 03 Test Runners

```
[INFO] --- exec:3.6.4:java (default-cli) @ algo-visual ---
CPU_SIMULATION_UI_PASS checks=169
[INFO] BUILD SUCCESS
```

```
[INFO] --- exec:3.6.4:java (default-cli) @ algo-visual ---
CPU_SIMULATION_LIFECYCLE_PASS checks=111
[INFO] BUILD SUCCESS
```

### 3.2 Owner Validation Runners

```
[INFO] --- exec:3.6.4:java (default-cli) @ algo-visual ---
CPU_SIMULATION_UI_OWNER_PASS checks=384
[INFO] BUILD SUCCESS
```

```
[INFO] --- exec:3.6.4:java (default-cli) @ algo-visual ---
CPU_SIMULATION_LIFECYCLE_OWNER_PASS checks=102
[INFO] BUILD SUCCESS
```

```
[INFO] --- exec:3.6.4:java (default-cli) @ algo-visual ---
STRESS_MEASURE alg=FCFS processes=1000 frames=1002 bytes=1411004 generateMs=2337.440 seek7Ms=8.778
STRESS_MEASURE alg=SJF processes=1000 frames=1002 bytes=1461997 generateMs=2308.133 seek7Ms=9.502
STRESS_MEASURE alg=Priority processes=1000 frames=1002 bytes=1532009 generateMs=1951.148 seek7Ms=20.150
STRESS_MEASURE alg=RR processes=1000 frames=1002 bytes=1420659 generateMs=1576.808 seek7Ms=3.676
STRESS_MEASURE alg=SRTF processes=1000 frames=1002 bytes=1476025 generateMs=1433.756 seek7Ms=5.983
STRESS_MEASURE alg=MLFQ processes=1000 frames=1002 bytes=1583247 generateMs=2130.544 seek7Ms=6.098
CPU_SIMULATION_STRESS_OWNER_PASS checks=118
[INFO] BUILD SUCCESS
```

### 3.3 Prior Phase Regression Suite

| Suite | Runner Name | Checks | Status |
|---|---|---|---|
| Replay Validation | `CpuSimulationReplayValidationRunner` | 572 | **PASS** |
| Replay Owner Oracle | `CpuSimulationReplayOwnerRunner` | 3,604 | **PASS** |
| CPU Lifecycle Regression | `CpuLifecycleValidationRunner` | 38 | **PASS** |
| CPU Adv01c UI Regression | `CpuAdv01cUiValidationRunner` | 2,713 | **PASS** |
| CPU Advanced Review | `CpuAdvancedReviewValidationRunner` | 231 | **PASS** |
| Comparison UI Regression | `CpuComparisonUiValidationRunner` | 275 | **PASS** |
| Comparison Lifecycle Review | `CpuComparisonLifecycleReviewRunner` | 106 | **PASS** |
| Maven Standard Surefire | `mvn test` | — | **PASS** |

**Total Verified Assertions:** 8,423 checks across 12 distinct test execution suites.

---

## 4. Visual Evidence & Screenshots

Initial agent screenshots are JavaFX root snapshots. The narrow agent screenshot was captured before the scene resize/layout stabilized (its image is still 1366×768); it proves the requested narrower modal layout, not a real 940×640 viewport. Owner replaced this evidence with stabilized `Scene.snapshot` captures at exact viewport sizes, with window decorations accounted for:

| Scene viewport (both light/dark) | Actual card-body width | Layout |
| --- | --- | --- |
| 1366×768 | 959 px | Horizontal |
| 1440×900 | 1014 px | Horizontal |
| 1920×1080 | 1128 px | Horizontal |
| 1100×720 | 888 px | Vertical |
| 940×640 | 813 px | Vertical |
| 960×600 | 832 px | Vertical |

Evidence: `docs/ui/screenshots/animation-cpu/owner-{light,dark}-{width}x{height}.png` (12 files). Owner inspected the real 940×640 light and 960×600 dark images directly, with fixed footer visible. These initial-frame screenshots do not claim that lower scrollable table/explanations are visible; mid-session/boost/finished and scroll proof remain task04.

1. **Light Theme (1366x768 Standard Desktop)**:
   - File: `docs/ui/screenshots/animation-cpu/cpu-simulation-light-1366.png`
   - Size: 65,620 bytes
   - Content: Initial frame, overview, empty executed prefix, queue/table tops and fixed footer. Lower explanations require scrolling; fractional execution is verified by assertions, not this initial-frame image.
2. **Narrow Layout (940x640 Breakpoint)**:
   - File: `docs/ui/screenshots/animation-cpu/cpu-simulation-narrow-940.png`
   - Size: 60,007 bytes
   - Content: Requested narrow modal with cards stacked, photographed on the old scene size; superseded for viewport QA by `owner-light-940x640.png`. Gantt/table horizontal scrolling is intentional for long timelines/wide columns.
3. **Dark Theme (1366x768 High Contrast)**:
   - File: `docs/ui/screenshots/animation-cpu/cpu-simulation-dark.png`
   - Size: 62,462 bytes
   - Content: Complete Dark mode token rendering, deep slate background surfaces, contrast badges, and distinct process bar color accents.

---

## 5. Refactor Prompt Issues Resolved

| Issue Identified | Root Cause | Resolution | Evidence |
|---|---|---|---|
| `IllegalFormatConversionException f != OptionalDouble` | `view.getAvgWait()` returned `OptionalDouble`, formatted directly via `%.2f` | Switched to `view.getAvgWaitOrThrow()`, `getMakespanOrThrow()`, etc. in FINISHED block | `CpuSimulationUiOwnerRunner` PASS (272 checks) |
| Nonexistent test methods | New runner called `session.canStepNext()`, `ThemeManager.setTheme` | Updated test calls to `session.getView().canStepNext()`, `ThemeManager.applyTheme(...)` | `mvn test-compile` BUILD SUCCESS |
| Repeated cancellation callback | `handleClose()` called `cancelAndClose()` then `onCloseCallback` | Added `if (this.cancelled) return;` guard in `cancel()`; called `session.close()` directly | `CpuSimulationLifecycleOwnerRunner` PASS (102 checks) |
| Simulation running after Reset/Apply | `cancelPendingTasks()` only cancelled Future, left modal active | Added FX thread `mainController.closeModal()` call in `cancelPendingTasks()` | Test 6 in `CpuSimulationLifecycleValidationRunner` PASS |
| Competing width listeners | `readyContent` width minus 40 competed with `cardsContainer` | Removed `readyContent` listener; `cardsContainer.widthProperty()` is sole layout source | Suite 13 in `CpuSimulationUiValidationRunner` PASS |
| Tooltip denominator | Partial tooltip showed `Đã chạy: %.1f / %d` | Removed `/ %d` denominator; displays `Đã chạy: %.1f` strictly for executed duration | Line 337 in `CpuReplayGanttPane.java` verified |
| SPACE key restarts timer after finish | SPACE hotkey called `handlePlayPause()` unconditionally | Added `session.getView().canPlay()` check before starting timeline | Line 297 in `CpuSimulationModalController.java` verified |

---

## 6. Handoff & Next Steps

Phase03 owner review passed after two targeted refactor prompts. Scope hash comparison against the pre-phase baseline found only the five authorized existing source/resource files changed; previous engine/replay sources and old runners are unchanged. New simulation files and owner tests are within scope. Native CSV Save dialog was not automated; main result identity/export source contract were preserved.
- ANIM-CPU-04 (fixtures, performance and UI QA) is unlocked. ANIM-CPU-05 (owner review, handoff and closeout) waits for04. These are the actual roadmap phase meanings.
- No git commits, tags, resets, or cleans performed.

