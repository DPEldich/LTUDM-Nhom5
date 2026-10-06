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
