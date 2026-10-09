# BE-09 owner pre-review — initial draft, not closeout

Observed while initial conversation a4e68476-7c0e-4a2d-accc-94bef4bfde16 is still running. Recheck final implementation before issuing a formal refactor. Zero formal loops used.

- DatasetService.getOptionalInt uses Gson getAsInt and getOptionalMetaInt uses Number.intValue: fractional and overflowing numbers can silently become valid integers. Require exact integral range checks; invalid supplied values must fail rather than silently select defaults.
- CPU process parsing defaults missing priority to 1 even when effective algorithm is Priority. Preserve mandatory priority for Priority validation.
- DatasetService.update checks current version before updateDatasetIdempotent. A retry of a successful UPDATE with the same key/original version will now fail CONFLICT before consulting the cached receipt. Verify same-key replay returns original result while current ownership/existence still applies.
- DATASET_LIST page offset in DatasetRepository is int multiplication. Validate or safely bound huge page values; no integer overflow/SQL failure.
- DatasetHandlers exposes SQLException.getMessage in client error text. Keep database diagnostics internal and return sanitized DATABASE_UNAVAILABLE.
- Canonical JSON parsing currently uses JsonParser.parseString without an explicit strict duplicate/depth policy. Review strict canonical validation requirements and malicious nested payloads.

These are draft findings, not an acceptance result. No production files modified by owner during the running initial task.

- Initial Graph/Cpu loadDataset queues Platform.runLater without captured session epoch/controller generation; reads mutable graphPayload/cpuPayload in queued callback. Recheck final callsite and add delivery guards/snapshot to prevent logout/reload races. CPU getConfigMetadata silently substitutes defaults for malformed visible numeric inputs, so save may succeed with a different configuration than user entered. CPU load defaults RR while server canonical default FCFS and ignores canonical config when metadata absent; verify complete effective config roundtrip.

- Initial DatasetsController imports nonexistent DatasetVisibilityRequestDto/PagedResult and invokes adapter/DTO APIs that do not match current normative classes (category/name/algorithm/etc). Compile final active modules before review; do not change locked protocol to accommodate invented APIs. Save/edit event filters currently future.get(10,SECONDS) on FX thread: prohibited UI freeze. Replace asynchronous event.consume upfront, ACK-driven close, lifecycle guards and actual cancellable raw request tracking. Mutation/load callbacks currently lack epoch/disposed guards. LIST tracks dependent whenComplete future; cancellation must reach original adapter future. Debounce scheduled executor has unbounded delayed queue; enforce cancellation removal/bounds.

Initial realwire ServerDatasetTcpIntegrationTest XML9tests4failures5errors0skip at22:12local. Rootquantum3.0responsefailure: DatasetRecord.toDetailDto GSON.fromJson(configMetadata,MapType) materializes integer JSON as Double. Fix mapping in allowed dataset service/adapter with exact range checks (or precisely justified persistence mapping scope), never relax locked protocol integer validation. Re-run all sevenops and preserved repositorytests. Secondary failures cascadefromfailedCREATE; don'tcount as separate proof.
