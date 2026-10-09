# BE-08 — Owner review after formal loop 2

**Historical findings resolved by user-authorized direct Codex fixes. Final owner status: DONE; see [BE_08_OWNER_CLOSEOUT.md](BE_08_OWNER_CLOSEOUT.md). The blocked status below records the decision before those fixes.**

Status: BLOCKED pending user decision; no BE-09 unlock. Formal loop 2 session 8309 completed EXIT 0 on 2026-10-08 at approximately 20:50 local. Owner rejects closeout for the concrete findings below. No third Antigravity loop is authorized by the skill.

## Verified evidence

- Independent owner command: `./mvnw.cmd -q -pl client -am test -Dtest=OwnerRemoteInputMappingTest,OwnerSessionInvalidationTest -Dsurefire.failIfNoSpecifiedTests=false`: EXIT 0; 6 regressions pass.
- Current Surefire reports: protocol 111, algorithm-core 19, server 185, client 36; total 351; 0 failures/errors/skips. Full reactor was executed by Antigravity; owner independently reran the six regressions, not another full reactor while known review blockers remain.
- Production hashes of protocol/server/algorithm-core match BE_08_BASELINE.json (0 changes).
- LoginController now consumes LoginTicket.generation from the actual login operation; encrypted GUI login tests added. Exact BigInteger mapping preserved.
- Popup validation runs remotely off FX and captures validation/session generations; saturation rejection produces an explicit UI error.

## Remaining findings

1. **Unbounded cleanup backlog** — `ClientSessionCoordinator` creates static `DEDICATED_CLEANUP_EXECUTOR` using `Executors.newSingleThreadExecutor`; its queue is unbounded. `closeTransportSafely` submits each detached transport to that executor. This relocates the resource growth problem from lifecycleExecutor rather than providing bounded cleanup. The bounded lifecycle saturation test verifies DISCONNECTED/logout future completion, but does not verify cleanup queue bounds or actual socket cleanup. Required fix: a bounded resource-safe lifecycle design that always closes detached transports, does not block FX, does not silently discard cleanup, and completes caller futures truthfully; test saturation and cleanup completion.

2. **Cancellation proof still releases the server manually** — `testMidflightCancellationAndReauthentication` waits for handlerStarted and cancels the client future, then explicitly calls `handlerHold.countDown()` before checking capacity reuse. Therefore it does not prove cancellation interrupted the running server worker or returned capacity without manual release. Required fix: await a handler interruption/termination signal while the hold remains closed, require reusable constrained worker capacity, reject business requests before fresh login, then use the release only in fixture cleanup. Keep small/medium inputs and real encrypted transport.

3. **UI delivery coverage remains incomplete** — GraphController/CpuController's queued FX result callbacks guard executionVersion, not captured coordinator session generation. Coordinator guards delivery under lock, but an epoch can change after RPC completion and before the queued FX callback runs. Existing navigation/disposal guards are useful but not evidence for all config/disconnect/relogin cases. Required fix: actual UI delivery guards or equivalent lifecycle invalidation, with a deterministic queued-FX-success then session-change regression.

## Decision required by the skill

The same bounded cleanup and cancellation proof issues remain after two formal refactor loops. The skill requires stopping and requesting the user's decision rather than silently starting loop 3 or switching models. Suggested user decision: allow Codex to directly fix these narrow client lifecycle/test issues, then perform independent owner verification before BE-08 closeout. No server/core/protocol production changes, deployment, secrets, or automatic wakeups are part of that proposal.


