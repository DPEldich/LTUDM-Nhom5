# ADV-02 — Independent master review

Date: 2026-10-06. Owner: Codex/Lien. Verdict: **PASS**. Implementation uses the explicitly authorized Antigravity exception, Gemini 3.8 Flash (High), sequential ADV-02A/B. ADV-02C is owner verification and closeout. Both product tasks are closed after the evidence below passed.

## Source and contract review

Reviewed immutable snapshot/request copying, strict all-algorithm parameter validation, shared real engine, six response metrics, raw-value ranking and rendering lifecycle. Comparison captures committed canonical input and raw configuration strings at click; parsing and six schedules run off JavaFX. No comparison path applies a response to the main CPU results. Graph, engine/DTO/parser during UI work, account state, dependencies and README remained outside the changes.

Independent default six-process hand traces verify WT/TAT/RT respectively: FCFS 46/6,71/6,46/6; SJF 38/6,63/6,38/6; Priority 45/6,70/6,45/6; RR 58/6,83/6,30/6; SRTF 36/6,61/6,31/6; MLFQ 64/6,89/6,13/6. Ranking by WT is SRTF,SJF,Priority,FCFS,RR,MLFQ. RT is intentionally not the ranking criterion. Best WT/TAT ties are all marked, rank competition uses 1,1,3 and 1e-9 tolerance, rounding never creates ties.

ADV-02A required one refactor for fail-closed capture/type boundaries. ADV-02B review one fixed worker interruption, stale renderer state, clipped card headings, numeric width, incorrect ms labeling, keyboard traversal and dark header/filler styling. Owner then found that the first responsive fix measured outer content including padding: at a 1100px window, actual inner width was 888px but cards stayed horizontal. Review two requires measuring actual available card width, wrapping long configuration and a visible light-theme header icon. No commits or destructive Git operations were made in ADV-02.

## Verification evidence

Build and runner commands use `.\mvn.cmd`. Surefire runs **0 tests**; functional evidence comes from explicit assertion runners, not from an empty test suite. Each runner executes in a separate JVM using `.\mvn.cmd -q exec:java '-Dexec.mainClass=com.algorithmstudio.<Class>' '-Dexec.classpathScope=test'`.

- ADV-02A owner commands: comparison data/service runner **320** checks and independent hand-trace runner **21**, both exit 0.
- ADV-02B review-one agent commands: build `clean compile test test-compile` exit 0; comparison UI **228**, comparison data **320**, owner mathematical **21**, CPU independent UI **231**, advanced input UI **162**, input fix **213**, Graph **14**, input hardening **16**, plus Input01 five batches. Total **1,205 checks plus five batches**, all exit 0. These are recorded agent runs; source/results are reviewed independently.
- Owner lifecycle runner: six close routes (header/footer/Escape/Main close/navigation/window hide) each interrupt a scheduler blocked on an unreleased latch, cancel its Future, advance generation, reopen with quantum7 and complete six fresh results without changing the main result. Initial run reached the actual-width assertion and failed on the 888px horizontal layout; this failure is retained above rather than counted as a pass.
- Review two now measures `cardsContainer` actual width, deducts content insets for its fallback, wraps configuration in FlowPane, and uses a themed header icon. Actual 1100px/1270px windows give inner width888 and stack; resizing to1320px gives width924.8 and equal horizontal cards. Agent UI **275**, unmodified owner lifecycle **106**, prior CPU owner **231** all passed.

### Final owner commands — final production source

`.\mvn.cmd clean compile test test-compile` → **exit0, BUILD SUCCESS**, Surefire0 tests. Owner then independently executed:

| Runner | Count | Exit |
| --- | ---: | ---: |
| CpuComparisonValidationRunner | 320 | 0 |
| CpuComparisonOwnerValidationRunner | 21 | 0 |
| CpuComparisonUiValidationRunner | 275 | 0 |
| CpuComparisonLifecycleReviewRunner | 106 | 0 |
| CpuAdvancedReviewValidationRunner | 231 | 0 |
| AdvancedInputUiValidationRunner | 162 | 0 |

**1,115 final owner checks**, plus the prior task/agent regressions explicitly recorded above. The owner lifecycle runner covers all six interruption routes, real loading Tab/ShiftTab/background Enter, new snapshots on reopen, main response identity, focus return and actual inner geometry in both themes. Its success path now closes JavaFX orderly rather than exiting with a pending render job; recompiled and rerun106 checks, exit0. A transient Windows compiler-status file lock cleared on a sequential retry; no production workaround or skipped assertion was used.

Scope comparison against the pre-ADV-02B source snapshot showed only the permitted UI/controller/theme additions and new runners. `git diff --check -- src docs` passed. Graph implementation, engine/DTO/parser during B, README, pom and AppState did not change. Global closeout is applied by owner after these results.

## Visual evidence and practical limits

Screenshots are under `docs/ui/screenshots/advanced-cpu/adv02/`. Owner inspected representative final captures spanning all five required window sizes and both themes, plus the actual below900 boundary and IntMAX configuration wrapping. Examples include light1440x900 top, dark1920x1080 top, light1366x768 bottom, light940x640 bottom and dark960x600 bottom. Header/footer remain fixed and the full table is reachable through scrolling; small windows intentionally stack the two charts rather than shrinking text. The expanded matrix includes1100x720 and two near-boundary resize captures; 28 comparison images provide the evidence.

The simulator uses one CPU, one burst per process, no I/O and zero context-switch cost, with bounded events/processes/segments and signed 32-bit time. Work exceeding limits yields an error, never a partial ranking. Native CSV Save-dialog interaction is not automated; CSV controller/field escaping remain source-reviewed and ADV-01 evidence applies. This task does not add comparison export or step animation.

Handoff updated: `03_FXML_CONTROLLER_CONTRACTS.md`, `07_CPU_CONTRACT.md`, `09_UI_THEME_SYSTEM.md`, `11_TEST_AND_VALIDATION_MATRIX.md`. Owner closes ADV-02A/B/C and ADV-02 in `docs/TODO_ADV.md`; ADV-01 retains its earlier independent PASS record.
