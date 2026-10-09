> **Tài liệu lịch sử trước backend remote.** Các nhận định về mock/local engine, lệnh chạy root và số test cũ không mô tả phiên bản hiện hành. Đọc [bàn giao backend hiện hành](../backend/BACKEND_HANDOFF.md) và [runbook local](../backend/LOCAL_RUNBOOK.md) trước; các contract GUI trong tài liệu này chỉ áp dụng khi không mâu thuẫn với contract hiện hành.

# 06: Graph Feature Contract

Updated 2026-10-07 — SIM-GRAPH owner review PASS_WITH_LIMITATIONS.

## Execution and input

`GraphController` captures committed canonical JSON and query settings. Parsing, validation and calculation run on a managed worker; cancellation and generation checks discard obsolete results. Applying advanced input cancels pending work before committing; Apply & Run starts the new query. `DemoAlgorithmAdapter` delegates to the real local `GraphShortestPathEngine`. Dijkstra and A* share the same solve loop with an optional trace recorder. No socket backend was introduced or verified.

JSON/plaintext/XML input remains supported through the shared modal; only Apply commits the draft. UTF-8 files are limited to 2 MB and XML external content is disabled. UI validation requires at least 10 unique nonblank, nonisolated vertices, existing query/endpoints and nonnegative 32-bit integer weights. IDs may be arbitrary strings. Each input edge retains its input-array index, including parallel, opposite and self-loop edges.

The default graph has **12 vertices / 18 edges**. A → L has cost **15**, path **A,C,E,F,H,I,J,L**, selected edge IDs **1,4,8,9,11,13,15**. Reset restores this payload. Algorithm selection alone does not calculate a new result.

## Algorithm and result contract

Directed mode follows input orientation; Undirected mode adds reverse traversal with the same original edge ID. Strict improvements update distance and parent; equal costs retain a deterministic existing parent. Stale queue entries are skipped, and a goal completes only when its valid entry is selected. Self-loops cannot create parent cycles.

A* computes reverse-BFS minimum hops to the goal and `h(v) = hopsToGoal(v) × wMin`. This heuristic does not depend on canvas coordinates. Unreachable vertices are pruned; when minimum edge weight is zero, reachable heuristic values are zero. A* is not guaranteed to expand fewer vertices than Dijkstra.

Arithmetic is checked using long values internally. `GraphResponse.totalCost` retains its int contract; an optimum exceeding Integer.MAX_VALUE reports a clear error instead of wrapping. NO_PATH returns an empty path and cost -1, displayed as “—” with an explanation. Source equal to destination returns cost 0 and a single-vertex path.

`GraphRequest` remains compatible. `GraphResponse` adds mode, status and selected path edge IDs; the immutable solve result is transient. These additive local DTO fields have not been tested against a remote backend.

## Step-by-step simulation

Open **Đường đi ngắn nhất → Mô phỏng từng bước**. The selected Dijkstra/A*, mode, source, destination and committed JSON are captured on the FX thread. The popup uses an independent immutable trace and never applies replay results to the main workspace. Production limits are **40 vertices / 120 input edges / 2,000 frames**; exceeding a budget yields an error without a partial success trace.

Frames represent actual engine decisions: INITIAL, optional A* heuristic preparation, start, vertex selection, atomic edge inspection with update/keep/prune reasons, settlement, reconstruction and COMPLETE/NO_PATH. INITIAL exposes no future path and does not autoplay. A source=goal trace is INITIAL → COMPLETE without artificial queue/BFS work.

`GraphReplaySession` is a pure-Java cursor/state machine. Previous/Next/Reset replay saved frames without rerunning the algorithm. Play/Pause uses a cancellable JavaFX Timeline; 0.5×/1×/2× changes replay speed only. Reset preserves speed; completion does not automatically loop.

The cached overlay owns a managed daemon worker, Future cancellation and a generation token. X, footer close, Escape, backdrop, modal replacement, navigation, hiding, detachment, logout and permanent window close stop playback and invalidate pending work. Late success/error callbacks cannot replace a new session. Ordinary popup close permits reuse; permanent shell disposal removes listeners and shuts down executors without recreating them. Background default buttons are suspended, Tab is trapped and focus returns to the trigger.

## Rendering and responsive UI

`GraphGeometryHelper` is shared by `GraphCanvas` and `GraphReplayCanvas`. The default A–L layout is preserved with a spacing correction; arbitrary IDs use a deterministic generic layout. Direction arrows, parallel curves, self-loops and selected edge identities are rendered separately. Replay creates visual nodes once, then changes their styles; resizing recalculates geometry without changing vertex IDs or text sizes.

The graph stylesheet is scoped to the Graph modal. Cards use two columns at actual width ≥900, and stack below it. Header/footer remain fixed while the body scrolls. Previous/Next/Reset widths are 96px, Play is 120px, speed is 84px; controls are 36px high with 8px gaps. Narrow tables may need their own scroll and tooltips for long vertex IDs.

## Verification and limits

Owner reviewed source, independent hand answers/oracle, replay and lifecycle runners, real keyboard controls and screenshots at 1366×768 light/dark and 940×640. Default cost 15 and the arbitrary 10-vertex/12-edge fixture cost 7 match exact selected edges. Programmatic main-canvas PNG capture passed; the native Windows Save PNG dialog was not automated. Dense graphs/long names may need scrolling or show clutter; no large-graph, heap-leak or performance certification is claimed.

See [roadmap](../TODO_SimulationGraph.md), [owner review](../ui/input/SIM_GRAPH_REVIEW.md), [QA report](../ui/input/SIM_GRAPH_04_REPORT.md) and [validation matrix](11_TEST_AND_VALIDATION_MATRIX.md).
