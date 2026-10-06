# ADV-01 — Independent master review

Date: 2026-10-06. Verdict: **PASS**. Owner: Codex/Lien. Implementation: authorized Antigravity exception, Gemini 3.8 Flash (High), sequential ADV-01A/B/C. ADV-01D is the owner’s direct verification and closeout.

## Scope and source review

Reviewed engine, budgets, DTO compatibility, parser/validator, background lifecycle, selector, advanced-input commit callbacks, CSV and Gantt. Four existing algorithms now compute actual schedules; SRTF uses strict remaining-time preemption and MLFQ implements the specified three queues/boost ordering. Independent hand traces and a bounded tick oracle cover collisions, ties, idle, conservation and overflow. Graph implementation, README, dependencies and backend architecture were preserved.

Review fixes: restored adapter minimum-four boundary and cancellation cleanup; corrected MLFQ boost FIFO; removed auto-run on selection; fixed collapsed Gantt; replaced independently stretching track/ruler with shared coordinates and complete tooltips. ADV-01C required two reviews for distinct rendering findings. No commits or destructive Git actions; the agent’s extra baseline tag in ADV-01B is retained.

## Commands actually run by owner

Build: `.\mvn.cmd clean compile test test-compile` → exit 0. Surefire reports **0 tests**; runner results below provide the functional evidence.

Each runner used `.\mvn.cmd -q exec:java '-Dexec.mainClass=com.algorithmstudio.<Class>' '-Dexec.classpathScope=test'` in a separate JVM. All exited 0.

| Class | Checks |
| --- | ---: |
| CpuEngineValidationRunner | 300 |
| CpuSrtfMlfqValidationRunner | 699 |
| CpuInputValidationRunner | 39 |
| CpuLifecycleValidationRunner | 38 |
| CpuAdv01cUiValidationRunner | 2713 |
| CpuAdvancedReviewValidationRunner | 231 |
| AdvancedInputUiValidationRunner | 162 |
| GraphInputValidationRunner | 14 |
| InputHardeningValidationRunner | 16 |
| Input05Fix1ValidationRunner | 213 |
| Input01ValidationRunner | 5 assertion batches |

Total: **4,425 counted checks plus five assertion batches**. The new owner runner dispatches Space press/release and arrow key events through actual control behavior, without setting selection to conceal a failure. A counting client proves Reset and actual modal Apply & Run invoke scheduling once. It measures six-button dimensions/gaps at every viewport/theme, scrolls to the reset/boost controls and reaches the final Gantt segment. An initial measurement incorrectly included the focus shadow; it was corrected to transform actual layout bounds, preserving the 8px criterion.

## Visual review

Evidence: `docs/ui/screenshots/advanced-cpu/adv01/`. Agent captured 18 RR/MLFQ/main/modal images; owner added ten `adv01_review_popup_<theme>_<viewport>.png` captures after scrolling to the bottom of the configuration.

Owner inspected representative main/modal captures spanning all five window sizes (1366×768, 1440×900, 1920×1080, 940×640, 960×600) and both themes. The buttons are equal and separated, Gantt labels/ticks render, modal header/footer remain inside the window, and boost/actions are reachable. Configuration may require scrolling at small sizes. Gantt scrolls horizontally for readable short labels; width is capped at 24,000px, so very dense/extreme ratios can still truncate labels and use complete tooltips. The process table uses its own scrolling at small heights. Native decorated test window content is smaller than the named outer window size.

## Metrics and boundaries

Default RR trace: P1[0,3], P2[3,6], P3[6,9], P4[9,11], P1[11,13], P5[13,16], P6[16,19], P3[19,22], P5[22,23], P6[23,25]. CT sum=100, WT sum=58, TAT sum=83. Thus Avg CT=16.6667, WT=9.6667, TAT=13.8333. Main “Hoàn tất TB” remains CT; comparison must use avgTurnaround. CSV source review confirms separate CT/TAT/WT/RT and existing escaping. No actual native Save dialog was automated in this step.

Task 1 is closed. ADV-02A is unlocked; comparison is not yet implemented at this closeout.
