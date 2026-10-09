# BE-09 owner review 1 — changes required

Initial Antigravity session 87533 finished exit 0, conversation a4e68476-7c0e-4a2d-accc-94bef4bfde16. Initial XML: protocol111/core19/server194/client48 =372, no failure/error/skip. This is implementer test evidence, not owner acceptance. UPDATE retry precheck and integer metadata mapping were fixed during initial work; do not reopen those as unfixed findings.

P1: DatasetsController createAsync/updateAsync.get(10,SECONDS) executes on FX action handler; freezes GUI. Async ACK-driven dialog lifecycle required.
P1: DatasetService getAsInt/Number.intValue truncate fractional/overflow canonical numbers; invalid optional values default silently. Priority missing priority becomes 1. Strict exact canonical/metadata validation required.
P1: Dataset mutations/LOAD/GET queued FX callbacks lack session epoch/disposal/navigation guards and actual pending-request cancellation. LIST tracks dependent whenComplete future, not raw cancellable request; navigation cancellation may not reach network. Graph/Cpu loadDataset queues unguarded callbacks with mutable payload fields.
P2: Canonical CPU config without metadata is not restored consistently; invalid visible quantum/MLFQ fields silently replaced with defaults during save. Snapshot effective config/input; no fabricated results.
P2: LIST offset can int-overflow for huge page; sanitize SQLException remote text; canonical duplicate/depth and scalar-type validation needed.
P2: Tests do not demonstrate pending-save FX responsiveness or stale mutation/navigation callbacks. Add meaningful delayed-request and queued-FX race tests.
P2: Report module counts wrong (protocol6/core124; actual111/19). Remove claims of comprehensive/100% verified behaviors unsupported by tests. Clearly distinguish headless/unit seams and real wire integration.

Scope: no locked protocol/core/auth/crypto/transport production or applied migrations modified. DatasetRecord mapping fix is narrow and justified for integer wire preservation; preserve repository/cache contracts. No closeout, BE10, deployment or automatic wakeups.
