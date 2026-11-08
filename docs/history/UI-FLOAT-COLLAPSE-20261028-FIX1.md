# UI-FLOAT-COLLAPSE-20261028-FIX1

- Status: reviewed complete (owner: Lien, 2026-10-28).
- Follows: UI-FLOAT-COLLAPSE-20261028, previously reviewed complete.
- Reported defect: CPU inspector can remain 52px wide with expanded controls still visible; restore-icon hover logs a CSS Paint conversion warning.
- Read scope: shared collapse helper, CPU/graph callers, theme/component CSS and related JavaFX tests.
- Write scope: collapse helper, inspector CSS and focused regression tests; this follow-up record.
- Acceptance: mouse click/hover, completed collapse/expand, rapid reversal and CSS reapplication keep width, hidden controls and restore icon consistent on CPU/graph in both themes; no inspector CSS conversion warning; input values retained.
- Verification: reproduce with a shown JavaFX stage and real pointer events; focused regression suite, themed snapshots, diff check.
- Dependency impact: no downstream task is opened or unlocked by this fix.

## Cause and fix

- The expanded inspector restored `minWidth=0`. A populated Gantt has a large preferred width, so the HBox could squeeze the inspector to 52px or even 0px while its controls were logically expanded. Empty-chart verification missed this case.
- Inspector width now stays bound to the animation/state in both expanded and collapsed states; the result pane and its chart scroll viewport handle the remaining space.
- During animation the content keeps its expanded width and fades under the clip instead of squeezing its controls. Reversal preserves the current width/opacity before stopping the old timeline.
- Removed competing collapsed-width declarations from CSS and replaced both undefined hover tokens with the existing `-color-bg-control-hover` token.

## Verification

- New main-shell regression uses populated CPU Gantt/table data, CPU/graph light/dark themes, bubbling mouse clicks, hover CSS recalculation, collapse/restore cycles, preserved table rows and frame continuity on reversal.
- Before the fix: hover Paint conversion warnings were reproduced; populated-chart restoration also failed the width assertion. After the fix: all checks pass.
- Final command: `.\mvn.cmd -pl client test '-Dtest=FloatingLabelHelperRegressionTest,InspectorCollapseMouseRegressionTest,InspectorCollapseRegressionTest,ConsoleInputInteractionTest,LavenderAuthRegressionTest,AccountPasswordModalTest,DialogUi01Test,VisualRenderCaptureTest'`.
- Result: 85 tests, 0 failures, 0 errors, 0 skipped; no inspector CSS conversion warnings. `git diff --check` passes.
- Populated main-shell snapshots and reproduction logs: `target/ui-collapse-fix1/` (generated local artifacts). Repeated restoration logs show 52px collapsed and 300px expanded.
- Full backend/reactor suite was not rerun; changes are confined to inspector UI and its regression coverage.
