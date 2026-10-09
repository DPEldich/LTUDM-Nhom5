> **Tài liệu lịch sử trước backend remote.** Các nhận định về mock/local engine, lệnh chạy root và số test cũ không mô tả phiên bản hiện hành. Đọc [bàn giao backend hiện hành](../backend/BACKEND_HANDOFF.md) và [runbook local](../backend/LOCAL_RUNBOOK.md) trước; các contract GUI trong tài liệu này chỉ áp dụng khi không mâu thuẫn với contract hiện hành.

# 11: Test & Validation Matrix

## 1. Automated Unit Tests (JUnit)
Surefire currently discovers **0 tests**. The project also has explicit assertion-based validation runners; their results are separate from `mvn test`.
Running `mvn test` successfully compiles the test classes but executes 0 valid assertion paths. Do not report "All tests pass" as proof of business logic validity; it only proves compilation success.

## 2. Visual Validation Runners
The `src/test/java/com/algorithmstudio/` directory contains numerous utility classes ending in `*ValidationRunner.java`.
- **Type**: Custom JavaFX Application execution scripts (`public static void main`).
- **How Executed**: Manually via IDE or Maven Exec Plugin (`mvn exec:java`).
- **What they prove**: They boot isolated instances of the UI (e.g. `Auth03ValidationRunner` boots only the Auth window) and use JavaFX `Robot` or `WritableImage` to automatically capture screenshots in various resolutions and themes.
- **Has Assertions?**: Older screenshot-only runners require human image review. Input/CPU assertion runners below fail with nonzero exit status when a functional assertion fails; screenshots still require direct inspection.

| File | Type | How Executed | Has Assertions? | What It Proves |
|------|------|--------------|-----------------|----------------|
| `Auth*ValidationRunner` | Screenshot Generator | `mvn exec:java` | No | Auth layout and 2/3 window rule renders correctly. |
| `Ui*ValidationRunner` | Screenshot Generator | `mvn exec:java` | No | Typography, states, and responsive breakpoints render without clipping. |
| `Ux*ValidationRunner` | Screenshot Generator | `mvn exec:java` | No | Interaction states and workspace visual hierarchies. |
| `Ui10SidebarBreakpointTest` | JUnit (Empty/No-op) | `mvn test` | No | Currently executes 0 tests. |

## 3. Input and CPU assertion runners

Build using `.\mvn.cmd clean compile test test-compile`; explicitly execute each runner with `.\mvn.cmd -q exec:java '-Dexec.mainClass=com.algorithmstudio.<Class>' '-Dexec.classpathScope=test'`. These tests use isolated application instances and do not save account/input state.

| Runner | Main coverage |
| --- | --- |
| `CpuEngineValidationRunner` | FCFS/SJF/Priority/RR, idle, ties, metrics, limits, immutability |
| `CpuSrtfMlfqValidationRunner` | SRTF/MLFQ, preemption, quantum carry, boost ordering, independent bounded tick oracle |
| `CpuInputValidationRunner`, `CpuLifecycleValidationRunner` | Six-algorithm validation and asynchronous normal Run cancellation |
| `CpuAdv01cUiValidationRunner`, `CpuAdvancedReviewValidationRunner` | Six equal buttons, parameter applicability, Gantt geometry, actual keyboard behavior, Apply & Run once, themes/viewports |
| `CpuComparisonValidationRunner`, `CpuComparisonOwnerValidationRunner` | Immutable comparison snapshots, six real schedules, hand traces, raw ranking, ties/zeros/errors |
| `CpuComparisonUiValidationRunner` | Comparison charts/table, loading/error/ready, worker interruption, keyboard, snapshot invariants, responsive screenshots |
| `CpuComparisonLifecycleReviewRunner` | Independent close-route interruption without releasing the blocked worker, fresh reopen, unchanged main result, focus and actual inner-width geometry |
| `AdvancedInputUiValidationRunner`, `Input01ValidationRunner`, `Input05Fix1ValidationRunner` | Shared input normalization/commit/cancel, keyboard, layout and prior fixes |
| `GraphInputValidationRunner`, `InputHardeningValidationRunner` | Graph parser regression and hostile/malformed input boundaries |

Actual commands/counts, visual review and limitations are recorded in `docs/ui/input/ADV_01_REVIEW.md` and `ADV_02_REVIEW.md`. A native CSV Save dialog is not covered by automated UI traversal; CSV field escaping and its controller/export contract are inspected separately. Assertions plus image review provide evidence; successful screenshot creation alone is not a layout pass.

## 4. CPU simulation assertion runners — ANIM-CPU

As of2026-10-06, the phase04 matrix below provides **18,040 unique assertions across22 runners**, plus all5 `Input01ValidationRunner` batches. Repeated executions are not added to this total. Separate phase03 regression coverage is retained in its historical report. Build `.\mvn.cmd clean compile test test-compile` passes; Surefire executes0 tests, so execute the runners explicitly using the command in section3. FX runners must run one JVM at a time to avoid physical focus interference.

| Runner | Assertions | Coverage |
| --- | ---: | --- |
| `CpuSimulationTraceValidationRunner` | 1,205 | Six real scheduler traces, boundary reasons, sparse storage, budgets, final parity |
| `CpuSimulationTraceOwnerRunner` | 9,345 | Independent conservation/state/queue invariants, immutability and adversarial traces |
| `CpuSimulationReplayValidationRunner` | 572 | Clock, stepping, speed, pause/resume/reset and checkpoints |
| `CpuSimulationReplayOwnerRunner` | 3,604 | Independent playhead, conservation, final gating and replay invariants |
| `CpuSimulationUiValidationRunner` | 169 | Six algorithms, controls and popup rendering |
| `CpuSimulationLifecycleValidationRunner` | 111 | Close/interruption/reopen lifecycle |
| `CpuSimulationUiOwnerRunner` | 426 | Independent six-algorithm controls, exact viewport matrix, Vietnamese states and MLFQ semantic captures |
| `CpuSimulationLifecycleOwnerRunner` | 170 | True backdrop/replacement dismissals, uncooperative late-ready/error workers and active timer cleanup |
| `CpuSimulationStressOwnerRunner` | 118 | 1,000-process trace sizes/seek invariants and extreme idle/burst |
| `CpuSimulationQa04FixtureRunner` | 111 | Hand-calculated SRTF/RR/MLFQ collision fixtures and bidirectional replay |
| `CpuSimulationQa04LifecycleRunner` | 151 | Loading/playing close routes, duplicate requests, late callbacks,10 reopen cycles and keyboard |
| `CpuSimulationQa04StressRunner` | 130 | Real virtualized cell counts,2,000-segment layout/tick and actual worker budget-error/valid reopen |
| `CpuSimulationQa04UiRunner` | 144 | Real button/worker MLFQ playback and28 semantic/matrix screenshots |
| `CpuEngineValidationRunner` | 300 | Ordinary engine regression |
| `CpuSrtfMlfqValidationRunner` | 699 | Existing SRTF/MLFQ policies and independent oracle |
| `CpuInputValidationRunner` | 39 | Selected algorithm parsing/validation |
| `CpuComparisonValidationRunner` | 320 | Six-algorithm comparison/ranking |
| `CpuComparisonOwnerValidationRunner` | 21 | Comparison immutable/export contracts |
| `AdvancedInputUiValidationRunner` | 162 | Shared input overlay |
| `Input05Fix1ValidationRunner` | 213 | Prior input fixes |
| `GraphInputValidationRunner` | 14 | Graph input isolation |
| `InputHardeningValidationRunner` | 16 | Malformed/hostile input boundaries |

Owner independently ran trace9,345, replay3,604, comparison21, fixtures111, UI426, lifecycle170 and stress118. [Owner review](../ui/input/ANIM_CPU_REVIEW.md) records commands, scope checks, hand fixtures, audit and inspected images. [QA04 report](../ui/input/ANIM_CPU_04_REPORT.md) contains the full phase04 matrix and measured timings.

Screenshot evidence uses actual `Scene.snapshot` after layout and window-decoration adjustment, not filename dimensions alone. Viewport matrices cover1366×768/1440×900/1920×1080/1100×720/960×600/940×640 in both themes. Additional owner images show all three queues at boost, actual arrival→boost→dispatch explanations, completed rows/totals and the horizontally scrolled final IDLE/P4 segment. Matrix `-mid` files depict FINISHED at the top scroll position; they are not mid-playback evidence.

Serialized byte counts are not heap measurements. Cleared references/stopped Timelines and stable node counts do not prove zero heap leaks or constant render cost. The native CSV Save dialog was not automated. Regression runners may regenerate historical screenshots; owner restored those tracked outputs to their baseline and retained new animation evidence only.

## SIM-GRAPH validation — owner reviewed 2026-10-07

QA remained medium or smaller: default12/18 cost15; arbitrary10/12 cost7; purposeful tiny algorithm/oracle fixtures; a just-over-limit41-vertex guard and injected low frame budget. No large random/stress campaign was run. Counts below describe each executed runner independently; repeated runs are not added together.

| Main-entry runner | PASS checks | Purpose |
| --- | ---: | --- |
| GraphEngineRunner | 94 | Algorithm/mode/result cases |
| GraphEngineOwnerRunner | 73 | Independent small oracle and edge orientation |
| GraphTraceReplayRunner | 435 | Real decisions, immutable trace, replay |
| GraphTraceOwnerRunner | 29 | Independent heuristic/parent/overflow/replay |
| GraphSimulationOwnerRunner | 39 | Main FXML and production popup flow |
| GraphSimulationLifecycleOwnerRunner | 16 | Controlled late callbacks, apply and permanent cleanup |
| GraphGeometryOwnerRunner | 69 | Identity, arrows, loops, resize and spacing |
| GraphSimulationUiRunner | 53 | Controls and exact Scene screenshots |
| GraphSimulationQa04Runner | 192 | Hand answers, errors, keyboard, lifecycle, images, small CPU smoke |
| GraphQaOwnerFollowupRunner | 4 | Explicit heuristic formula and zero-weight explanation |
| GraphInputValidationRunner | 14 | Existing input contract regression |
| InputHardeningValidationRunner | 16 | Input hardening regression |

Build: `mvn.cmd compile test test-compile` → BUILD SUCCESS. Surefire runs **0 tests**; invoke each runner explicitly, e.g. `mvn.cmd -q test-compile exec:java -Dexec.mainClass=com.algorithmstudio.GraphSimulationQa04Runner -Dexec.classpathScope=test -Dexec.cleanupDaemonThreads=false`. Run JavaFX runners one JVM at a time. Pure engine/trace runners can use the compiled runtime classpath.

[Owner closeout](../ui/input/SIM_GRAPH_OWNER_CLOSEOUT.md) records independent review and screenshot limits. Programmatic PNG passed; native Save PNG and backend wire integration were not tested. Historical CPU campaign counts above are not Graph acceptance targets.
