# USE-TRIAL — Owner review

Status: PASS — owner accepted 17/10/2026, after independent review and full reactor verification.

## Run manifest

| Task | Executor | Model | Conversation | Baseline | Scope |
| --- | --- | --- | --- | --- | --- |
| USE-TRIAL | Antigravity, explicitly requested | gemini-3.8-flash-high | 52436312-2d44-493f-a3c1-9a1d26c4f7c3 | f68df3cf096a285c63f16f18eb069700d979498b | active client/server/protocol source/tests and relevant documentation |

Pre-existing untracked file: `Trial.md`. No other baseline changes. Legacy root `src/`, credentials, migrations, real data and unrelated global closeout files are outside implementation scope. CLI print timeouts are continuations of the same task, not acceptance or quota exhaustion.

## Baseline evidence

The first full reactor run reached client with one existing error in `OverviewAlgorithmSelectionTest.testAlgorithmPropagationAndNoAutoCalculation`: expected A*, received Dijkstra. The isolated test passed; a subsequent client-module run reproduced the error. This must remain visible in the final test report unless a verified fix resolves it. No tests should be weakened to hide the failure.

Interim server auth-gate report: 6 tests, 0 failures/errors/skips. This is focused evidence only, not full-phase verification.

## Review items sent to implementer

- [x] Complete all client UI, dataset card locks and handler guards; no partial closeout.
- [x] Verify actual disabled-control wrapper mouse/keyboard behavior, dialog cancel/login/Escape, single dialog, and cleanup.
- [x] Reset pending algorithms, suppression and current view on Trial boundaries; preserve proper listener disposal and cross-thread visibility.
- [x] Avoid leaving login disabled when Use Trial cannot start a transition; verify pastel entry appearance.
- [x] Strengthen dataset tests with deterministic public/private fixtures, IDs, totals, private filter and unique private search; avoid vacuous empty-list assertions.
- [x] Exercise real unauthenticated Graph/CPU computations and direct-service denial for compare/trace.
- [x] Show connection failures and recover busy state in Trial despite transport epoch changes; verify retry and client operation allowlist consistency.
- [x] Verify previous-workspace disposal, callback isolation, authenticated-right restoration and truthful connection status.
- [x] Inspect complete final diff, execute full reactor tests and visually inspect captured screenshots.

## Acceptance

Owner reviewed client/server/protocol changes, real disabled wrappers and dialogs, session cleanup and callback isolation, public-only dataset queries and server auth guards. JavaFX screenshots were inspected in light/dark themes and at 1000 × 680; the sidebar Exit remains accessible. Graph retains Export PNG as specified; no CSV was added.

Final command: `.\mvn.cmd test`, completed 17/10/2026 19:29:09 +07:00: protocol 111, algorithm-core 19, server 211, client 190 — 531 tests, zero failures/errors/skips. Log: `target/trial-final-reactor.log`. Independent owner Trial acceptance: 8 tests; comprehensive Trial: 9 tests. `git diff --check` passed.

The first final-reactor attempt exposed an intermittent Windows port-rebind failure in ServerProcessIsolationTest. The isolated retry passed; the implementer added a bounded 5-second rebind wait before the successful full reactor. Owner then hardened the probe to SO_REUSEADDR=false and wildcard binding, added an explicit process-termination assertion, and reran ServerProcessIsolationTest: 1 pass, zero failures/errors/skips at 19:31:02, log `target/trial-port-final.log`. No production change or unrelated process termination was used to hide the failure. The earlier Overview test state leak is fixed by resetting test state, preserving all assertions.

`Trial.md` implementation and acceptance checklists are now complete. No commit, push or deployment was requested or performed.
