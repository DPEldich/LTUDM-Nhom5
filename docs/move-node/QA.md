# MoveNode QA & Visual Evidence Report (MN-04)

**Date**: 2026-10-19 (Asia/Saigon)  
**Status**: VERIFIED  
**Workspace**: `D:\AlgoVisual`  
**Baseline HEAD**: `74011ac2e62adc07f77c6ef8eb6476c4b2a78c15`  
**Execution Context**: JavaFX headless testing via genuine synthetic FX `MouseEvent` dispatching (`fireEvent`). Note: No manual OS mouse hardware driver interaction is claimed; all interactions are genuine JavaFX scene graph dispatched events.

---

## 1. Test Verification Commands & Actual Results

### 1.1 Focused MoveNode Suite (MN-01 to MN-04)

Command:
```powershell
.\mvn.cmd test -pl client "-Dtest=GraphLayoutSnapshotTest,GraphLayoutFactoryTest,GraphNodeMovePolicyTest,GraphCanvasDragTest,GraphReplayCanvasSnapshotTest,GraphControllerLifecycleTest,GraphSimulationModalLayoutIntegrationTest,MoveNodeVisualQaTest"
```

Result:
- **Total Tests Run**: 115
- **Failures**: 0
- **Errors**: 0
- **Skipped**: 0
- **Time**: 11.985 s
- **Breakdown**:
  - `GraphCanvasDragTest`: 18 passed
  - `GraphLayoutFactoryTest`: 18 passed
  - `GraphLayoutSnapshotTest`: 10 passed
  - `GraphNodeMovePolicyTest`: 37 passed
  - `GraphReplayCanvasSnapshotTest`: 10 passed
  - `GraphControllerLifecycleTest`: 8 passed
  - `GraphSimulationModalLayoutIntegrationTest`: 8 passed
  - `MoveNodeVisualQaTest`: 6 passed

### 1.2 Dedicated Standalone Geometry Runner

Command:
```powershell
.\mvn.cmd -pl client exec:java "-Dexec.mainClass=com.algorithmstudio.GraphGeometryOwnerRunner" "-Dexec.classpathScope=test"
```

Result:
- **Output**: `GRAPH_GEOMETRY_OWNER_PASS checks=69`
- **Status**: SUCCESS (69 checks verified)

### 1.3 Mandated Reactor Suite (`client -am test`)

Command:
```powershell
.\mvn.cmd -pl client -am test
```

Result:
- **Reactor Summary**:
  - `AlgoVisual - Multi-Module Reactor`: SUCCESS [0.003 s]
  - `AlgoVisual - Protocol Module`: SUCCESS [7.793 s]
  - `AlgoVisual - Algorithm Core Module`: SUCCESS [0.899 s]
  - `AlgoVisual - Server Module`: SUCCESS [01:30 min]
  - `AlgoVisual - Client Module`: SUCCESS [01:00 min] (305 tests run, 0 failures, 0 errors, 0 skipped)
- **Overall Total Time**: 02:39 min
- **Owner report audit**: protocol 111, algorithm-core 19, server 211, client 305 = **646 tests**, zero failures/errors/skips.
- **Side Effect Handling**: Overwritten tracked trial images (`docs/trial/screenshots/`) cleanly restored to baseline with `git checkout -- docs/trial/screenshots/`.

---

## 2. Visual QA Evidence Screenshots

All visual captures were generated on the JavaFX rendering thread with real CSS stylesheets and FXML structures applied:

| # | Filename | Description |
|---|---|---|
| 01 | [01_main_graph_before_drag_desktop_light_1366x900.png](screenshots/01_main_graph_before_drag_desktop_light_1366x900.png) | Desktop Light (1366x900): Initial canonical 12-node 18-edge graph before drag |
| 02 | [02_main_graph_after_drag_desktop_light_1366x900.png](screenshots/02_main_graph_after_drag_desktop_light_1366x900.png) | Desktop Light (1366x900): Main graph after genuine primary press/drag/release on node C |
| 03 | [03_replay_modal_exact_after_snapshot_desktop_light_1366x900.png](screenshots/03_replay_modal_exact_after_snapshot_desktop_light_1366x900.png) | Desktop Light (1366x900): Replay modal initialized via `handleOpenSimulation` with exact same moved layout |
| 04 | [04_main_graph_after_drag_desktop_dark_1366x900.png](screenshots/04_main_graph_after_drag_desktop_dark_1366x900.png) | Desktop Dark (1366x900): Main graph in dark theme after dragging node B |
| 05 | [05_replay_modal_exact_after_snapshot_desktop_dark_1366x900.png](screenshots/05_replay_modal_exact_after_snapshot_desktop_dark_1366x900.png) | Desktop Dark (1366x900): Replay modal in dark theme with exact moved layout |
| 06 | [06_main_graph_compact_1000x680.png](screenshots/06_main_graph_compact_1000x680.png) | Compact Window (1000x680): Main graph with collapsed sidebar, uniform scale, zero boundary clipping |
| 07 | [07_replay_modal_compact_1000x680.png](screenshots/07_replay_modal_compact_1000x680.png) | Compact Window (1000x680): Replay modal responsive fit, bounds clip preventing overflow |
| 08 | [08_main_graph_dense_parallel_selfloop_after_drag_1366x900.png](screenshots/08_main_graph_dense_parallel_selfloop_after_drag_1366x900.png) | Dense named graph (8 nodes): Parallel edges, reverse edge, self-loop on Bravo after drag |
| 09 | [09_replay_modal_dense_parallel_selfloop_snapshot_1366x900.png](screenshots/09_replay_modal_dense_parallel_selfloop_snapshot_1366x900.png) | Replay modal rendering exact same dense topology, separated badge anchors, and self-loop |
| 10 | [10_replay_modal_frame_step_preserved_layout_1366x900.png](screenshots/10_replay_modal_frame_step_preserved_layout_1366x900.png) | Replay modal frame step (Next): Trace highlighting advances while layout positions remain fixed |
| 11 | [11_replay_modal_reopen_updated_snapshot_1366x900.png](screenshots/11_replay_modal_reopen_updated_snapshot_1366x900.png) | Reopen integration: Modal closed, node B dragged on main, modal reopened receives updated snapshot |

---

## 3. Scenario Coverage

1. **Genuine Event Drag & Drop**:
   - `GraphCanvas` responds to primary mouse button press, drag, and release.
   - Non-primary buttons (secondary/middle) are ignored.
   - Pointer offset is recorded on press; node center does not jump to pointer.
   - Scene-to-local coordinate transformations accurately reverse canvas scale and translate.

2. **Boundary & Collision Constraints**:
   - Minimum pairwise center distance $D = 2R + G = 60$ logic units strictly enforced.
   - Continuous swept collision checking prevents hopping across obstacles during fast drag.
   - Boundary margin (8 units beyond radius) prevents nodes from clipping outside the canvas frame.
   - Canvas clip (`Rectangle`) protects against any visual rendering spill.

3. **Replay Modal Layout Synchronization**:
   - `GraphController.handleOpenSimulation` captures client layout snapshot along with parameters snapshot.
   - Overloaded `startSimulation(snapshot, layoutSnapshot)` initializes `GraphReplayCanvas`.
   - Node identities and positions are identical between main and modal viewports.
   - Edge geometry (curved parallel lines, self-loops, arrows, weight badge offsets) matches identically.

4. **Read-Only Simulation & Playback Stability**:
   - `GraphReplayCanvas` does not install dragging handlers; primary drag events bubble without moving nodes.
   - Frame navigation (`Next`, `Prev`), speed multiplier changes, and step `Reset` retain the session layout.
   - Node and edge Shape scene objects are reused across frames with zero re-instantiation.

5. **Lifecycle & Modal Reopen**:
   - Closing simulation modal and moving further nodes updates layout coordinates while retaining the data revision; reopening captures those latest coordinates.
   - Reopening simulation modal delivers the latest layout snapshot to the modal.
   - Stale worker callbacks from canceled or outdated sessions are guarded and cannot overwrite newer layouts.

6. **Image Export**:
   - `GraphCanvas.captureImage()` exports a high-fidelity image containing the moved node positions.

---

## 4. Remaining Limitations

1. **In-Memory Client Persistence Only**: Custom node layouts persist during the client application session across analysis runs and modal sessions for compatible topologies. Layouts are not persisted to database or disk across application restarts (as specified in Phase 1 scope of `MoveNode.md`).
2. **Edge Collision Heuristic**: Collision avoidance strictly constrains node centers and boundary margins. It does not perform dynamic edge-rerouting to prevent edge-node intersections in arbitrarily dense user configurations.
3. **Legacy runner fixture**: An explicit attempt to run `GraphSimulationLifecycleOwnerRunner` failed because its fixture returned a null modal and attempted remote work without authentication. It is not counted as passing. Current modal lifecycle/layout behavior is covered instead by injected JUnit integration tests and the main-controller visual QA flow. No backend/auth change was made to accommodate the old runner.
4. **Visual scope**: The named parallel/self-loop screenshot fixture has 8 vertices; high vertex counts are covered by factory unit tests up to 100 vertices. Uniform fitting reduces text size for dense graphs and smaller modal viewports. Screenshots were visually inspected by the owner; OS hardware mouse/focus behavior was not manually exercised.
