# BE-09 — Owner closeout (2026-10-08)

Status: DONE. User authorized Codex direct implementation only through BE-09. Antigravity initial implementation and partial refactor were reviewed; its session15744 was interrupted before direct edits. No Antigravity process remained during Codex edits/tests. BE-10 and BE-11 remain TODO; direct-Codex exception expires here.

## Final behavior

The library uses all seven authenticated encrypted-TCP dataset operations against PostgreSQL. Lists are paginated/searchable and contain only owned or public records. Only owners can update/delete/change visibility; system records remain read-only. GET leaves usage unchanged. LOAD uses the same idempotency key for replay, increments usage once and rechecks current access before serving cached results. UPDATE replay returns the original receipt instead of failing after its first version increment. Real two-user tests and same-schema server restart verify rights and persisted data/usage.

Save/edit dialogs consume the event and wait asynchronously for an acknowledgement. Failures leave the dialog open. Original futures are tracked and cancelled on navigation/disposal; queued deliveries check session epoch, controller generation and dialog identity. The hidden preloaded library does not fetch. Debounce removes cancelled scheduled tasks. Graph/CPU load applies immutable snapshots on FX, restores effective canonical/metadata configuration and resets displayed results without client-side algorithm computation. CPU array and object payloads are supported; saving separates processes from current configuration. Invalid visible numeric fields fail instead of silently replacing values.

Canonical JSON rejects duplicate keys, non-JSON syntax and depth over64. Numeric validation rejects fractions/overflow/wrong types, preserves arrival0 and requires priority for Priority. Parallel graph edges remain supported. LIST offset arithmetic cannot wrap; SQL failure responses are sanitized. Narrow DatasetRecord integer-preserving Gson mapping fixes 3 becoming3.0 on the wire.

## Independent verification

- Full reactor: `.\mvnw.cmd test`, session29058, exit0, 2026-10-08 23:00:53 local. Protocol111, core19, server198, client53 =381 tests; zero failures/errors/skips. Preserves BE-08 baseline353.
- After final save-payload mapping changes: `.\mvnw.cmd test '-Dtest=ClientDatasetRemoteAdapterTest,OwnerDatasetDialogTest' '-Dsurefire.failIfNoSpecifiedTests=false'`, session68250, exit0, 23:01:39 local:15 tests, zero failures/errors/skips.
- Server dataset integration10 tests and OwnerCanonicalJsonTest3 validate actual encrypted TCP/PostgreSQL and strict parsing respectively. Client dataset integration14 includes real adapter calls plus UI configuration/lifecycle seams.
- OwnerDatasetDialogTest holds a controlled remote future while firing the actual save button, proves a subsequent FX sentinel runs before the response, and verifies navigation cancels that original future. This is a controlled UI/network seam, not a real delayed network test.
- Locked production protocol/core/auth/crypto/connection/transport SHA subset unchanged against BE_09_BASELINE.json. Applied migrations and secret config untouched; no reset/clean/commit/deployment/public database deletion.

## Limits

Automated JavaFX tests exercise controls and the real dialog/event loop on Windows. They do not certify pixel layout, GPU rendering or subjective animation smoothness. Stale-delivery guards were reviewed and lifecycle regressions passed; this is not exhaustive testing of every timing permutation. JavaFX unnamed-module and standalone test-dialog CSS lookup warnings are non-fatal; no unhandled FX exception remains in final verification output. PostgreSQL fixtures use isolated owned schemas and clean them up.

See BE_09_OWNER_REVIEW_1.md for the rejected initial findings and BE_09_REPORT.md for the final concise report. No BE-10 work started.
