# BE-04 owner review notes — implementation running

Conversation4f1af2f1-69af-4106-8317-8e8e1bc295e4, session87517. Baseline132JUnit accepted. No verdict until completed diff and independent runtime/tests.

- RequestEnvelope has operation; ResponseEnvelope intentionally has no operation field under BE02/OPERATION_SCHEMAS. Interpret prompt "operation mismatch" as decoding response data strictly against pending request operation, not inventing a new wire field. Correlate requestId exactly. Identical response schemas across some auth operations rely on the requestId plus sequential in-flight policy.
- Reader must remain able to detect EOF while compute is in flight; future.get in the sole reader blocks this detection. Assert actual handler interruption, timely exit and pool capacity recovery for both running/queued cancellation.
- Avoid races around future installation/completion, one-in-flight state, active request deadline, send ordering and newly arriving next request. Handshake guard is accepted; preserve its implementation.
- Bounded compute queue16, client queue8, connection admission8. Idle socket does not occupy compute pool. Deadline includes queue wait and must close blocked response writes. All rejection/deadline/disconnect/shutdown paths release connection/task/scheduler resources.
- Server production only PING this phase; injectable test handlers must not become fake production login/algorithm results. Principal per connection may only be set by trusted server handler later BE06.
- Client cancellation/close/reconnect must fail/drop stale queued work and suppress old-generation responses; no stored passwords or blind mutation retry.
- Ensure ServerApp new blocking main doesn't hang old headless test; real separate JVM startup/PING/termination proof, port rebinding and noFXserver.
- Preserve accepted crypto/codec/core/clientGUI resources and owner regressions. Compare source hashes in BE_04_BASELINE.json before acceptance. No global checklist updates by Antigravity.

## Initial in-progress transport findings (recheck completed diff)

- ClientAsyncTransport currently records generationWhenEnqueued but never reads it; newGen also unused. This does not implement generation isolation.
- Cancellation/close during connect/handshake cannot close the connecting socket because only established activeChannel is tracked. Worker can finish handshake and send a request already cancelled, dangerous for mutations. Track owned connecting socket and cancellation state; check before publication/send/delivery. Close must not wait3seconds on caller/FX thread.
- close vs send queue-offer race can strand a future after worker exits/drain. Cancel identifying only requestId instead of PendingRpc identity can abort another request with duplicate IDs. Validate request operation equals expectedOp before transmission.
- Client SO_TIMEOUT bounds individual reads only, not total RPC or blocked output; total monotonic RPC deadline must own/close the socket to interrupt I/O, with bounded shared cleanup and queued-wait semantics documented.
- Ensure generation is invalidated on all cancel/failure/reconnect events and old-cycle cleanup cannot drain newly submitted next-generation work. CompletableFuture terminal delivery needs a checked lifecycle transition.

## Initial in-progress server findings (recheck completed diff)

- submit then setActiveComputeTask races completion/disconnect/deadline. Install task identity before execution; connection closure must invalidate later installs. Old task's finally/endRpc/watchdog must never clear/cancel a newer request.
- Compute watchdog currently cancels future and sends TIMEOUT directly on scheduler thread without a guarded write. Error writes in auth/syntax/busy/exception paths also bypass write deadline; one non-reading peer can block scheduler/reader indefinitely.
- Queued Future.cancel prevents runnable finally from running, leaving inFlight true and watchdog/tasks uncleared; remove cancelled work promptly from bounded compute queue and terminalize request state exactly once.
- Timeout vs successful response can both write; use a request-specific checked terminal state preventing duplicate responses. Reader may receive next legitimate request immediately after write before endRpc clears state; release state atomically with successful write/terminal completion without allowing old finally to reset newer work.
- Pipelining error currently uses random UUID, violating correlation; close untrusted protocol violation or recover trusted current requestId safely, never generate fabricated requestId.
- encodeResponse creates unbounded intermediate JSON before checking16MiB, not preallocation protection. Need bounded writer/encoder or explicit BE07 follow-up gate; don't claim bounded serialization merely because channel rejects later.
- Admission currently checks only established registry before handshake and acquires slot after handshake. newFixedThreadPool has unbounded task queue, so pending handshake sockets can grow without bound despite max8active sessions. Reserve admission at accept, include pending sockets and bound I/O queue; release on every failure and close ALL raw sockets during shutdown, not only established channels.
- Registry closeAll clears map/sets counter while tryAcquire/release may run; ensure closing state prevents late registrations and counters cannot go negative. Pending handshake completion after shutdown must never register a zombie session.
- Separate-JVM test initially failed missing password because it relied on root keys from module CWD. Process fixtures must be self-contained generated temporary key/password/config, no dependence on ignored production keys or reading personal credentials. Parent-relative launch scripts can cd repository root; arbitrary testconfig paths need explicit fixture configuration. No secret in args/logs.

Owner independent tests added during initial implementation: protocol/transport/OwnerClientLifecycleTest2 and server/OwnerAdmissionLifecycleTest2. Preserve tests unchanged; they assert handshake cancellation EOF<=700ms, close caller<300ms with terminalfuture, admission includes handshake1slot, shutdown rawsocket<1s. No independent verdict until actual runs.
Owner loop2 additional realTCPregression: OwnerClientEpochTest.cancellationCannotReplayRequestsQueuedForLostSession queuesPINGbehindblockedactivehandler, cancelsactive, requiresqueuedfailedWITHOUTexecution andexplicitnewPINGreconnectsuccess. Preserve test. OwnerBE04 now8tests (2client/3admission/2lifecycle/1epoch).
Finalloop2reviewBLOCKED: OwnerResponseAdmissionTest claimingResponseDoesNotAdmitNextRpcBeforeDelivery FAIL independently. hasInFlightRpc returnsfalse onTERMINAL_CLAIMED, tryBeginRpc replacesit beforewritecomplete. Thisviolates1inflight, losesdisconnecttrackedrequest, permits responseorderbreak. 170fullPASSbeforethisregression; current171/1failure. No thirdloop per skill.
