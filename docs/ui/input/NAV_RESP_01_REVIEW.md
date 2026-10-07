# NAV-RESP-01 — Navigation responsiveness follow-up

Date: 2026-10-07. Owner: Codex. Status: DONE — OWNER_REVIEW_PASS.

User reported delayed navigation after opening Graph/CPU from Overview or using those workspaces, especially when entering Datasets. This is a new follow-up after SIM-GRAPH closeout; prior acceptance records remain historical.

## Findings and change

MainController loaded destination FXML synchronously inside the navigation callback and removed/reinserted cached views on every switch. Reattachment invalidated scene/CSS/layout and re-fired controller scene hooks. CpuController installed additional window/root listeners each time it reattached and registered an anonymous global navigation listener without disposal. Those are confirmed code-level avoidable costs; the user's longer freeze was not reproduced in the focused default-data run, so the report does not claim these explain every possible long pause.

The small passive Datasets view is now constructed once with the shell, moving its FXML parsing out of the first navigation click. Visited views remain attached in the existing StackPane; only the active view is visible and managed. Hidden views cannot receive pointer input or contribute to layout. Existing navigation cancellation prevents hidden workers from applying obsolete results. Graph/CPU input, selections and results remain cached.

CPU hooks now retain one scene/window listener and remove it before changing scenes. Permanent MainController disposal also disposes CPU: remove its global navigation listener and shut down calculation/comparison/simulation executors. Algorithm implementations, requests and replay semantics were not changed.

## Actual verification

`NavigationResponsivenessRunner` loads real main FXML, uses Overview Graph/CPU buttons, checks one visible/managed view, retained controller identity, no workspace scene detachment and preserved input. Controlled Graph and CPU clients remain blocked while navigation and library search execute; cancellation clears busy state without joining workers, and late callbacks are ignored. Result: **NAVIGATION_PASS checks=41**.

Observed before: cold Graph dispatch127ms + CSS/layout202ms; cold CPU110+165ms; cold Datasets39+50ms. Cached switches7–25ms. After: Datasets including its first navigation about15ms, later about14–27ms; route dispatch about1–2ms. These are single-run local observations, not statistical benchmarks or a guaranteed latency bound. Initial Graph/CPU creation still costs work; preloading the passive library adds a small one-time shell startup cost. Attached views are bounded by the finite existing route cache.

Regression: GraphSimulationQa04Runner192 PASS (includes small CPU Run/Compare/Simulation smoke), GraphSimulationLifecycleOwnerRunner16 PASS. Maven test-compile succeeded; Surefire0 is not presented as functional coverage. No stress test or heap/performance certification was run.

Reproduce with `mvn.cmd -q test-compile exec:java -Dexec.mainClass=com.algorithmstudio.NavigationResponsivenessRunner -Dexec.classpathScope=test -Dexec.cleanupDaemonThreads=false`. Run FX runners sequentially. Restart the application to load the corrected classes.
