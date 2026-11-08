# DATASET-SHARED-LOAD-FIX1-20261028

Status: reviewed complete — owner: Lien, 2026-10-28.

User case: `tester` imports `test.JSON`, clicks Apply, saves a public graph dataset, then `nhfnphnn` loads it but sees default data. Source file contains 20 nodes, 38 weighted edges, source A and destination T.

Baseline: `7789b1c00fb89ad9a14658a1d7b1e91ef82333b0` (clean).
Antigravity conversation: `5442b271-180d-47bf-b25a-73566fb9cd6e`, model `gemini-3.8-flash-high`, two owner review loops. Overlapping CLI invocations caused concurrent edits/tests; the owner stopped those processes and independently verified the frozen source. No overlapping verification results were used for closeout.

Scope: client import/apply/dataset load lifecycle and regression tests; isolated server dataset TCP tests. No dependencies, UI/CSS/FXML, authentication changes or production server changes.

## Evidence and recovery

- Exact original file SHA256: `E6493F601D1F89F454D71CB8075DC1CD93DBA995FB49D0477E004AC7FD3DF1F1`.
- Read-only audit found existing `DATASET TESTER` (`4691e24b-9b62-4a72-9aa9-22c177f798c2`) already stored default 12 nodes/18 edges. The historical save cause has not been reproduced.
- Confirmed import defect: file destination T was replaced by the previous sidebar destination L.
- User explicitly approved restoring this dataset from the supplied file and retaining a backup. A transaction checked dataset identity/version, backed up the complete original dataset row, and replaced only canonical data/config metadata plus normal version/timestamp fields. Owner, title, description, visibility and usage were verified unchanged.
- Independent post-commit read verified exact node/edge array equality to the original,20/38,A→T.
- Read-only repository lookup using the real `nhfnphnn` user ID verified public access to the restored `tester` dataset. This was not a real-account UI login.
- Backup: [before.json](../../support/backups/dataset-recovery-20261028-4691e24b-9b62-4a72-9aa9-22c177f798c2/before.json); the same folder contains `after.json`, source file and recovery note.

## Acceptance

Import → Apply → Save → shared Load retains exact node IDs, endpoints, weights and A→T. New/existing graph workspace loads must reject stale results; list refresh must not drop a pending load; invalid data must produce an error without replacing valid state. Cross-user TCP verification runs in an isolated database schema. Owner independently reviews and verifies before closeout.

## Reviewed implementation and checks

- File import synchronizes source/destination/mode before Apply; the original file now retains destination T.
- Dataset loads use their own request sequence, independent from list refresh, and reject old/session-invalid responses. Navigation suppresses default calculations before applying the dataset.
- Graph/CPU load parses before state mutation, applies on the FX thread and reports malformed input while retaining previous valid state. CPU clears previous solve results after a valid load.
- Owner: `mvn.cmd test -pl client -Dtest=DatasetSharedLoadRegressionTest,ClientDatasetRemoteAdapterTest,GraphControllerLifecycleTest,GraphMultiwindowTest,CpuMultiwindowTest,DatasetPaginationLogicTest` — 70 tests passed.
- Owner: `mvn.cmd test -pl server -Dtest=ServerDatasetTcpIntegrationTest` — 12 tests passed; separate schema and temporary test accounts, not real-account UI login.
- After adding explicit assertions that invalid loads report errors: `mvn.cmd test -pl client -Dtest=DatasetSharedLoadRegressionTest,GraphControllerLifecycleTest` — 15 tests passed.
- `git diff --check` passed. Logs under `target/dataset-shared-load-fix1/owner-*-final.log`.
- `mvn.cmd package -pl client -am -DskipTests` passed after the test runs; latest artifact: `client/target/client-1.0.0.jar`.
- Visual fixture capture reviewed: graph count20/38, parameters A→T; mocked solve result used only to exercise rendering. The real-account dataset was independently verified through database/repository reads.
- Existing JavaFX theme lookup warnings remain outside this dataset fix. No dependencies, authentication, server production code or UI styling changed. No commit created; no downstream dependency unlocks required.

Historical limitation: the original save that produced12/18 was not reproduced. The persisted row was recovered from the supplied original under explicit user approval, and the confirmed import/lifecycle defects are fixed and tested.
