package com.algorithmstudio;

import com.algorithmstudio.model.GraphRequest;
import com.algorithmstudio.service.DemoAlgorithmAdapter;
import com.algorithmstudio.service.graph.*;
import com.algorithmstudio.service.graph.replay.GraphReplaySession;
import com.algorithmstudio.service.graph.replay.GraphReplaySpeed;
import com.algorithmstudio.service.graph.replay.GraphReplayState;

import java.util.*;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Verification test runner for SIM-GRAPH-02.
 * Validates immutable trace recording, frame types, deduplicated frontier,
 * pure-Java replay lifecycle, guardrail limits, cancellation, and overflow protection.
 */
public final class GraphTraceReplayRunner {

    private static int checks = 0;

    private static final List<String> DEFAULT_NODES = List.of(
            "A", "B", "C", "D", "E", "F", "G", "H", "I", "J", "K", "L"
    );

    private static final List<Object[]> DEFAULT_EDGES = List.of(
            new Object[]{"A", "B", 4}, new Object[]{"A", "C", 2}, new Object[]{"B", "D", 5}, new Object[]{"B", "E", 7},
            new Object[]{"C", "E", 3}, new Object[]{"C", "F", 6}, new Object[]{"D", "G", 2}, new Object[]{"E", "G", 4},
            new Object[]{"E", "F", 2}, new Object[]{"F", "H", 3}, new Object[]{"G", "I", 5}, new Object[]{"H", "I", 1},
            new Object[]{"H", "J", 4}, new Object[]{"I", "J", 2}, new Object[]{"I", "K", 6}, new Object[]{"J", "L", 2},
            new Object[]{"K", "L", 3}, new Object[]{"G", "K", 4}
    );

    public static void main(String[] args) {
        System.out.println("=== Running GraphTraceReplayRunner (SIM-GRAPH-02) ===");

        GraphShortestPathEngine engine = new GraphShortestPathEngine();

        testNormalVsTraceParity(engine);
        testFrameEventTypesAndDecisions(engine);
        testFrontierDeduplicationAndOrder(engine);
        testSnapshotImmutability(engine);
        testReplaySessionLifecycle(engine);
        testGuardrailLimits(engine);
        testCancellationCheckpoint(engine);
        testIntegerCostOverflow(engine);
        testAdapterIntegration();

        System.out.println("GRAPH_TRACE_REPLAY_PASS checks=" + checks);
    }

    private static void require(boolean ok, String label) {
        checks++;
        if (!ok) {
            throw new AssertionError("FAILED: " + label);
        }
    }

    // =========================================================================
    // 1. Normal vs Trace Parity
    // =========================================================================

    private static void testNormalVsTraceParity(GraphShortestPathEngine engine) {
        String[] algorithms = {"Dijkstra", "A*"};
        String[] modes = {"Directed", "Undirected"};

        for (String alg : algorithms) {
            for (String mode : modes) {
                GraphSolveResult normal = engine.solve(alg, mode, "A", "L", DEFAULT_NODES, DEFAULT_EDGES);
                GraphTrace trace = engine.solveWithTrace(alg, mode, "A", "L", DEFAULT_NODES, DEFAULT_EDGES);

                require(normal.status() == trace.status(), alg + " " + mode + " status parity");
                require(normal.totalCost() == trace.totalCost(), alg + " " + mode + " cost parity (15)");
                require(normal.getIntTotalCost() == trace.getIntTotalCost(), alg + " " + mode + " int cost parity");
                require(normal.path().equals(trace.path()), alg + " " + mode + " path nodes parity");
                require(normal.pathEdgeIds().equals(trace.pathEdgeIds()), alg + " " + mode + " path edges parity");
                require(normal.heuristicMinWeight() == trace.solveResult().heuristicMinWeight(), alg + " " + mode + " wMin parity");

                // Final frame in trace must match engine final result
                GraphTraceFrame lastFrame = trace.getLastFrame();
                require(lastFrame != null && lastFrame.type() == GraphTraceFrameType.COMPLETE, alg + " " + mode + " last frame is COMPLETE");
                require(lastFrame.reconstructedPath().equals(normal.path()), alg + " " + mode + " last frame path matches");
                require(lastFrame.reconstructedEdgeIds().equals(normal.pathEdgeIds()), alg + " " + mode + " last frame edge IDs match");
                require(lastFrame.totalCostSoFar() != null && lastFrame.totalCostSoFar() == normal.totalCost(), alg + " " + mode + " last frame cost matches");
            }
        }
    }

    // =========================================================================
    // 2. Frame Event Types & Decision Coverage
    // =========================================================================

    private static void testFrameEventTypesAndDecisions(GraphShortestPathEngine engine) {
        // Fixture designed to provoke all decisions:
        // - N0: source
        // - N1: reachable via N0->N1 (weight 5), then improved via N0->N2 (1) + N2->N1 (2) -> UPDATED
        // - N2: self-loop N2->N2 (3) -> SELF_LOOP
        // - N3: tie path: N0->N2 (1) + N2->N3 (3) vs N0->N3 (4) -> TIE_REJECTED
        // - N4: not improved: N0->N4 (2), then N2->N4 (10) -> NOT_IMPROVED
        // - N5: neighbor in settled set -> ALREADY_SETTLED
        // - N6: dead-end that cannot reach destination L (in A*) -> A_STAR_PRUNED
        // - Goal: L
        List<String> nodes = List.of("N0", "N1", "N2", "N3", "N4", "N5", "N6", "L");
        List<Object[]> edges = List.of(
                new Object[]{"N0", "N1", 5},   // edge 0
                new Object[]{"N0", "N2", 1},   // edge 1
                new Object[]{"N2", "N1", 2},   // edge 2: relaxes N1 from 5 to 3 (UPDATED)
                new Object[]{"N2", "N2", 3},   // edge 3: self loop (SELF_LOOP)
                new Object[]{"N0", "N3", 4},   // edge 4
                new Object[]{"N2", "N3", 3},   // edge 5: candidate 1+3=4 == 4 (TIE_REJECTED)
                new Object[]{"N0", "N4", 2},   // edge 6
                new Object[]{"N2", "N4", 10},  // edge 7: candidate 1+10=11 > 2 (NOT_IMPROVED)
                new Object[]{"N4", "L", 20},   // edge 8: allows N4 to reach L so it is not pruned
                new Object[]{"N0", "N5", 1},   // edge 9
                new Object[]{"N5", "N0", 1},   // edge 10: points back to N0 which is settled (ALREADY_SETTLED)
                new Object[]{"N0", "N6", 2},   // edge 11: N6 cannot reach L (A_STAR_PRUNED in A*)
                new Object[]{"N3", "L", 2}     // edge 12: reaches goal
        );

        // Run A* Directed
        GraphTrace traceAStar = engine.solveWithTrace("A*", "Directed", "N0", "L", nodes, edges);

        Set<GraphTraceFrameType> frameTypes = new HashSet<>();
        Set<GraphEdgeDecision> decisions = new HashSet<>();

        for (GraphTraceFrame f : traceAStar.frames()) {
            frameTypes.add(f.type());
            if (f.decision() != GraphEdgeDecision.NONE) {
                decisions.add(f.decision());
            }
        }

        // Verify all required frame types are present
        require(frameTypes.contains(GraphTraceFrameType.INITIAL), "A* trace contains INITIAL");
        require(frameTypes.contains(GraphTraceFrameType.PREPARE_HEURISTIC), "A* trace contains PREPARE_HEURISTIC");
        require(frameTypes.contains(GraphTraceFrameType.START_SEARCH), "A* trace contains START_SEARCH");
        require(frameTypes.contains(GraphTraceFrameType.SELECT_VERTEX), "A* trace contains SELECT_VERTEX");
        require(frameTypes.contains(GraphTraceFrameType.INSPECT_EDGE), "A* trace contains INSPECT_EDGE");
        require(frameTypes.contains(GraphTraceFrameType.FINISH_VERTEX), "A* trace contains FINISH_VERTEX");
        require(frameTypes.contains(GraphTraceFrameType.GOAL_REACHED), "A* trace contains GOAL_REACHED");
        require(frameTypes.contains(GraphTraceFrameType.RECONSTRUCT_PATH), "A* trace contains RECONSTRUCT_PATH");
        require(frameTypes.contains(GraphTraceFrameType.COMPLETE), "A* trace contains COMPLETE");

        // Verify explicit edge decisions
        require(decisions.contains(GraphEdgeDecision.UPDATED), "Decisions contain UPDATED");
        require(decisions.contains(GraphEdgeDecision.NOT_IMPROVED), "Decisions contain NOT_IMPROVED");
        require(decisions.contains(GraphEdgeDecision.TIE_REJECTED), "Decisions contain TIE_REJECTED");
        require(decisions.contains(GraphEdgeDecision.ALREADY_SETTLED), "Decisions contain ALREADY_SETTLED");
        require(decisions.contains(GraphEdgeDecision.A_STAR_PRUNED), "Decisions contain A_STAR_PRUNED");
        require(decisions.contains(GraphEdgeDecision.SELF_LOOP), "Decisions contain SELF_LOOP");

        // Verify INITIAL frame properties
        GraphTraceFrame frame0 = traceAStar.getFrame(0);
        require(frame0.type() == GraphTraceFrameType.INITIAL, "Frame 0 is INITIAL");
        require(frame0.frontier().isEmpty(), "Frame 0 frontier is empty");
        require(frame0.reconstructedPath().isEmpty(), "Frame 0 path is empty");
        require(frame0.getVertexState("N0").g() == 0L, "Frame 0 source g is 0");
        require(frame0.getVertexState("N1").isInfiniteG(), "Frame 0 non-source g is INF");

        // Verify PREPARE_HEURISTIC frame
        GraphTraceFrame frameHeur = traceAStar.getFrame(1);
        require(frameHeur.type() == GraphTraceFrameType.PREPARE_HEURISTIC, "Frame 1 is PREPARE_HEURISTIC");
        require(!frameHeur.getVertexState("N6").reachableToGoal(), "N6 marked unreachable to goal");
        require(frameHeur.getVertexState("N6").status() == GraphVertexStatus.UNREACHABLE_TO_GOAL, "N6 status is UNREACHABLE_TO_GOAL");

        // Verify START_SEARCH frame
        GraphTraceFrame frameStart = traceAStar.getFrame(2);
        require(frameStart.type() == GraphTraceFrameType.START_SEARCH, "Frame 2 is START_SEARCH");
        require(frameStart.frontier().size() == 1, "START_SEARCH frontier contains source");
        require(frameStart.frontier().get(0).vertex().equals("N0"), "START_SEARCH frontier vertex is N0");

        // Verify GOAL_REACHED frame does NOT yet expose reconstructed path
        Optional<GraphTraceFrame> goalFrameOpt = traceAStar.frames().stream()
                .filter(f -> f.type() == GraphTraceFrameType.GOAL_REACHED)
                .findFirst();
        require(goalFrameOpt.isPresent(), "GOAL_REACHED frame exists");
        GraphTraceFrame goalFrame = goalFrameOpt.get();
        require(goalFrame.currentVertex().equals("L"), "GOAL_REACHED currentVertex is L");
        require(goalFrame.reconstructedPath().isEmpty(), "GOAL_REACHED path not yet reconstructed");

        // Verify RECONSTRUCT_PATH frames
        List<GraphTraceFrame> reconFrames = traceAStar.frames().stream()
                .filter(f -> f.type() == GraphTraceFrameType.RECONSTRUCT_PATH)
                .toList();
        require(!reconFrames.isEmpty(), "RECONSTRUCT_PATH frames exist");
        // Each step prepends one parent edge
        int prevSize = 0;
        for (GraphTraceFrame rf : reconFrames) {
            require(rf.reconstructedPath().size() > prevSize, "Reconstructed path grows step-by-step");
            prevSize = rf.reconstructedPath().size();
            require(rf.currentEdge() != null, "Reconstruct frame highlights current edge");
        }

        // Test NO_PATH scenario
        List<String> discNodes = List.of("A", "B", "C", "D");
        List<Object[]> discEdges = List.of(new Object[]{"A", "B", 1}, new Object[]{"C", "D", 2});
        GraphTrace noPathTrace = engine.solveWithTrace("Dijkstra", "Directed", "A", "D", discNodes, discEdges);
        require(noPathTrace.status() == GraphSolveStatus.NO_PATH, "Disconnected graph status is NO_PATH");
        require(noPathTrace.getLastFrame().type() == GraphTraceFrameType.NO_PATH, "Last frame is NO_PATH");
        require(noPathTrace.getLastFrame().explanation().contains("Không tìm thấy đường đi"), "NO_PATH explanation present");

        // Test A* early NO_PATH when source cannot reach destination in heuristic phase
        GraphTrace aStarNoPathTrace = engine.solveWithTrace("A*", "Directed", "A", "D", discNodes, discEdges);
        require(aStarNoPathTrace.status() == GraphSolveStatus.NO_PATH, "A* disconnected graph status is NO_PATH");
        require(aStarNoPathTrace.getFrameCount() == 3, "A* early no-path has 3 frames: INITIAL -> PREPARE_HEURISTIC -> NO_PATH");
        require(aStarNoPathTrace.getFrame(0).type() == GraphTraceFrameType.INITIAL, "Frame 0 is INITIAL");
        require(aStarNoPathTrace.getFrame(1).type() == GraphTraceFrameType.PREPARE_HEURISTIC, "Frame 1 is PREPARE_HEURISTIC");
        require(aStarNoPathTrace.getFrame(2).type() == GraphTraceFrameType.NO_PATH, "Frame 2 is NO_PATH");

        // Test SAME_SOURCE faithful trivial shortcut: INITIAL -> COMPLETE
        GraphTrace sameSourceTrace = engine.solveWithTrace("Dijkstra", "Directed", "A", "A", discNodes, discEdges);
        require(sameSourceTrace.status() == GraphSolveStatus.FOUND, "Same source status is FOUND");
        require(sameSourceTrace.totalCost() == 0L, "Same source cost is 0");
        require(sameSourceTrace.path().equals(List.of("A")), "Same source path is [A]");
        require(sameSourceTrace.getFrameCount() == 2, "Same source has 2 frames (INITIAL, COMPLETE)");
        require(sameSourceTrace.getFrame(0).type() == GraphTraceFrameType.INITIAL, "Same source frame 0 is INITIAL");
        require(sameSourceTrace.getFrame(1).type() == GraphTraceFrameType.COMPLETE, "Same source frame 1 is COMPLETE");
        require(sameSourceTrace.getLastFrame().getVertexState("A").status() == GraphVertexStatus.SETTLED, "Source status is SETTLED at COMPLETE");

        // Test A* same source: no fake BFS, no fake unreachable, h(source)=0, other vertices UNVISITED
        GraphTrace sameAStar = engine.solveWithTrace("A*", "Undirected", "A", "A", discNodes, discEdges);
        require(sameAStar.getFrameCount() == 2, "A* same source has 2 frames (INITIAL, COMPLETE)");
        require(sameAStar.getLastFrame().getVertexState("A").h() == 0L, "A* same source h(source) is 0");
        require(sameAStar.getLastFrame().getVertexState("B").status() == GraphVertexStatus.UNVISITED, "Other vertices UNVISITED");
        require(sameAStar.getLastFrame().getVertexState("B").h() == null, "Other vertices heuristic uncomputed");

        // Test ZERO_WEIGHT edge and wMin == 0 visible
        List<Object[]> zeroEdges = List.of(new Object[]{"A", "B", 0}, new Object[]{"B", "C", 2});
        GraphTrace zeroTrace = engine.solveWithTrace("A*", "Directed", "A", "C", List.of("A", "B", "C"), zeroEdges);
        require(zeroTrace.solveResult().heuristicMinWeight() == 0L, "wMin is 0");
        GraphTraceFrame zeroHeurFrame = zeroTrace.getFrame(1);
        require(zeroHeurFrame.explanation().contains("wMin = 0"), "wMin = 0 visible in explanation");

        // Test reverse rejection explanation on undirected edge
        List<Object[]> revEdges = List.of(new Object[]{"A", "B", 1}, new Object[]{"B", "C", 2}, new Object[]{"A", "C", 5});
        GraphTrace revTrace = engine.solveWithTrace("Dijkstra", "Undirected", "A", "C", List.of("A", "B", "C"), revEdges);
        boolean reverseRejectionFound = false;
        for (GraphTraceFrame f : revTrace.frames()) {
            if (f.type() == GraphTraceFrameType.INSPECT_EDGE && "B".equals(f.currentVertex()) && f.decision() == GraphEdgeDecision.ALREADY_SETTLED) {
                if (f.explanation().contains("B -> A") || f.explanation().contains("B → A")) {
                    reverseRejectionFound = true;
                }
            }
        }
        require(reverseRejectionFound, "Reverse rejection explanation shows traversal B -> A");
    }

    // =========================================================================
    // 3. Frontier Deduplication & Deterministic Order Invariant
    // =========================================================================

    private static void testFrontierDeduplicationAndOrder(GraphShortestPathEngine engine) {
        GraphTrace trace = engine.solveWithTrace("Dijkstra", "Undirected", "A", "L", DEFAULT_NODES, DEFAULT_EDGES);

        for (GraphTraceFrame frame : trace.frames()) {
            List<GraphFrontierItem> frontier = frame.frontier();

            // 1. Check deduplication: each vertex appears at most once
            Set<String> seenVertices = new HashSet<>();
            for (GraphFrontierItem item : frontier) {
                require(seenVertices.add(item.vertex()), "Frontier contains deduplicated vertex: " + item.vertex());

                // If vertex is in frontier, it must not be SETTLED or CURRENT
                GraphVertexStatus vStatus = frame.getVertexState(item.vertex()).status();
                require(vStatus == GraphVertexStatus.FRONTIER, "Frontier vertex visual status is FRONTIER");
            }

            // 2. Check deterministic ordering
            for (int i = 0; i < frontier.size() - 1; i++) {
                GraphFrontierItem a = frontier.get(i);
                GraphFrontierItem b = frontier.get(i + 1);
                require(a.compareTo(b) <= 0, "Frontier items strictly sorted by priority/tie-breaker");
            }
        }
    }

    // =========================================================================
    // 4. Immutability & Deep-copy
    // =========================================================================

    private static void testSnapshotImmutability(GraphShortestPathEngine engine) {
        List<String> mutableNodes = new ArrayList<>(List.of("A", "B", "C"));
        List<Object[]> mutableEdges = new ArrayList<>();
        mutableEdges.add(new Object[]{"A", "B", 3});
        mutableEdges.add(new Object[]{"B", "C", 4});

        GraphTrace trace = engine.solveWithTrace("Dijkstra", "Directed", "A", "C", mutableNodes, mutableEdges);

        // Mutate inputs after trace creation
        mutableNodes.add("D");
        mutableNodes.clear();
        mutableEdges.get(0)[2] = 999;
        mutableEdges.clear();

        // Trace must be unaffected
        require(trace.nodes().size() == 3, "Trace nodes unaffected by external mutation");
        require(trace.edges().size() == 2, "Trace edges unaffected by external mutation");
        require(trace.edges().get(0).weight() == 3, "Trace edge weight unaffected by array mutation");
        require(trace.totalCost() == 7L, "Trace total cost unaffected");

        // Verify frame immutability across replay navigation
        GraphReplaySession session = new GraphReplaySession(trace);
        GraphTraceFrame initialFrame0 = session.getCurrentFrame();
        require(initialFrame0.frameIndex() == 0, "Initial frame index is 0");
        String frame0Explanation = initialFrame0.explanation();

        session.play();
        session.tick();
        session.tick();
        session.stepNext();
        require(session.getCurrentFrameIndex() > 0, "Playhead advanced");

        // Frame 0 should not have been mutated
        GraphTraceFrame queriedFrame0 = trace.getFrame(0);
        require(queriedFrame0.explanation().equals(frame0Explanation), "Frame 0 explanation immutable");
        require(queriedFrame0.frontier().isEmpty(), "Frame 0 frontier remains empty");

        session.reset();
        require(session.getCurrentFrameIndex() == 0, "Reset restores frame 0");
        require(session.getCurrentFrame().explanation().equals(frame0Explanation), "Frame 0 matches initial snapshot");
        session.close();
    }

    // =========================================================================
    // 5. Pure-Java Replay Lifecycle & Navigation
    // =========================================================================

    private static void testReplaySessionLifecycle(GraphShortestPathEngine engine) {
        GraphTrace trace = engine.solveWithTrace("Dijkstra", "Undirected", "A", "L", DEFAULT_NODES, DEFAULT_EDGES);
        int totalFrames = trace.getFrameCount();
        require(totalFrames > 5, "Trace has enough frames for replay verification");

        GraphReplaySession session = new GraphReplaySession(trace);
        AtomicInteger listenerEvents = new AtomicInteger(0);
        session.addChangeListener(s -> listenerEvents.incrementAndGet());

        // Initial state
        require(session.getState() == GraphReplayState.READY, "Initial state is READY");
        require(session.getCurrentFrameIndex() == 0, "Initial frameIndex is 0");
        require(session.canPlay(), "Can play initially");
        require(session.canStepNext(), "Can step next initially");
        require(!session.canStepPrevious(), "Cannot step previous at frame 0");
        require(!session.canReset(), "Cannot reset at frame 0 in READY");

        // Play -> PLAYING
        session.play();
        require(session.getState() == GraphReplayState.PLAYING, "State is PLAYING after play()");
        require(session.canPause(), "Can pause when PLAYING");

        // Tick advances while PLAYING
        boolean ticked = session.tick();
        require(ticked, "Tick succeeded");
        require(session.getCurrentFrameIndex() == 1, "Frame index is 1 after tick");

        // Pause -> PAUSED
        session.pause();
        require(session.getState() == GraphReplayState.PAUSED, "State is PAUSED after pause()");
        require(!session.tick(), "Tick returns false when PAUSED");
        require(session.getCurrentFrameIndex() == 1, "Frame index does not change while paused");

        // Step next -> pauses and advances
        session.stepNext();
        require(session.getCurrentFrameIndex() == 2, "StepNext advanced to frame 2");
        require(session.getState() == GraphReplayState.PAUSED, "State remains PAUSED after stepNext");

        // Step previous -> decreases frame
        session.stepPrevious();
        require(session.getCurrentFrameIndex() == 1, "StepPrevious decreased to frame 1");

        // Step previous to 0 -> state becomes READY
        session.stepPrevious();
        require(session.getCurrentFrameIndex() == 0, "StepPrevious at 0");
        require(session.getState() == GraphReplayState.READY, "State becomes READY at frame 0");

        // Jump to frame
        session.jumpToFrame(5);
        require(session.getCurrentFrameIndex() == 5, "Jumped to frame 5");
        require(session.getState() == GraphReplayState.PAUSED, "State is PAUSED after jump");

        // Jump to last frame -> FINISHED
        session.jumpToFrame(totalFrames - 1);
        require(session.getCurrentFrameIndex() == totalFrames - 1, "At last frame");
        require(session.getState() == GraphReplayState.FINISHED, "State is FINISHED at last frame");
        require(!session.canStepNext(), "Cannot step next at last frame");
        require(!session.canPlay(), "Cannot play at last frame without reset");

        // Reset -> READY, frame 0
        session.reset();
        require(session.getCurrentFrameIndex() == 0, "Reset restores to frame 0");
        require(session.getState() == GraphReplayState.READY, "Reset sets state to READY");

        // Tick loop autostop at last frame
        session.play();
        while (session.getState() == GraphReplayState.PLAYING) {
            session.tick();
        }
        require(session.getState() == GraphReplayState.FINISHED, "Auto-stopped at FINISHED");
        require(session.getCurrentFrameIndex() == totalFrames - 1, "Auto-stopped at last frame");

        // Speed settings
        session.setSpeed(0.5);
        require(session.getSpeed() == GraphReplaySpeed.HALF, "Speed is 0.5x");
        session.setSpeed(1.0);
        require(session.getSpeed() == GraphReplaySpeed.NORMAL, "Speed is 1.0x");
        session.setSpeed(2.0);
        require(session.getSpeed() == GraphReplaySpeed.DOUBLE, "Speed is 2.0x");

        try {
            session.setSpeed(3.0);
            require(false, "Invalid speed must throw");
        } catch (IllegalArgumentException ex) {
            require(ex.getMessage().contains("Tốc độ phát không được hỗ trợ"), "Invalid speed error message correct");
        }

        // Close session
        require(listenerEvents.get() > 10, "Listener received change events");
        session.close();
        require(session.isClosed(), "Session is closed");
        require(session.getState() == GraphReplayState.CLOSED, "State is CLOSED");

        // Operations after close must throw
        try {
            session.play();
            require(false, "Play after close must throw");
        } catch (IllegalStateException ex) {
            require(ex.getMessage().contains("Phiên phát lại đã đóng"), "Close exception message correct");
        }

        // Idempotent close
        session.close();
        require(session.isClosed(), "Idempotent close succeeded");
    }

    // =========================================================================
    // 6. Guardrail Limits & Fail Fast
    // =========================================================================

    private static void testGuardrailLimits(GraphShortestPathEngine engine) {
        // Test maxVertices limit: 41 vertices > 40
        List<String> bigNodes = new ArrayList<>();
        for (int i = 0; i <= 40; i++) {
            bigNodes.add("V" + i);
        }
        List<Object[]> edges = Collections.singletonList(new Object[]{"V0", "V1", 1});

        try {
            engine.solveWithTrace("Dijkstra", "Directed", "V0", "V1", bigNodes, edges);
            require(false, "Over maxVertices must throw before allocation");
        } catch (IllegalArgumentException ex) {
            require(ex.getMessage().contains("vượt quá giới hạn tối đa 40 đỉnh"), "Vertex limit error message correct");
        }

        // Test maxEdges limit: 121 edges > 120
        List<String> smallNodes = List.of("A", "B", "C");
        List<Object[]> bigEdges = new ArrayList<>();
        for (int i = 0; i < 121; i++) {
            bigEdges.add(new Object[]{"A", "B", 1 + i});
        }

        try {
            engine.solveWithTrace("Dijkstra", "Directed", "A", "B", smallNodes, bigEdges);
            require(false, "Over maxEdges must throw before allocation");
        } catch (IllegalArgumentException ex) {
            require(ex.getMessage().contains("vượt quá giới hạn tối đa 120 cạnh"), "Edge limit error message correct");
        }

        // Test maxFrames budget overflow: custom options maxFrames = 3
        GraphTraceOptions smallBudget = new GraphTraceOptions(40, 120, 3);
        try {
            engine.solveWithTrace("Dijkstra", "Undirected", "A", "L", DEFAULT_NODES, DEFAULT_EDGES, smallBudget);
            require(false, "Exceeding frame budget must throw GraphTraceLimitExceededException");
        } catch (GraphTraceLimitExceededException ex) {
            require(ex.getMessage().contains("vượt quá giới hạn tối đa (3 frames)"), "Frame budget overflow message correct");
        }
    }

    // =========================================================================
    // 7. Cancellation Checkpoint
    // =========================================================================

    private static void testCancellationCheckpoint(GraphShortestPathEngine engine) {
        Thread.currentThread().interrupt();
        try {
            engine.solveWithTrace("Dijkstra", "Undirected", "A", "L", DEFAULT_NODES, DEFAULT_EDGES);
            require(false, "Pre-interrupted thread must throw CancellationException");
        } catch (CancellationException ex) {
            require(ex.getMessage().contains("bị hủy"), "Cancellation exception message correct");
        } finally {
            // Clean up interrupted status
            Thread.interrupted();
        }
        require(!Thread.currentThread().isInterrupted(), "Interruption cleared");
    }

    // =========================================================================
    // 8. Integer Cost Overflow Protection
    // =========================================================================

    private static void testIntegerCostOverflow(GraphShortestPathEngine engine) {
        List<String> nodes = List.of("A", "B", "C");
        List<Object[]> overflowEdges = List.of(
                new Object[]{"A", "B", Integer.MAX_VALUE},
                new Object[]{"B", "C", 100}
        );

        // 1. Normal solve: calculate result, getIntTotalCost throws ArithmeticException
        GraphSolveResult normalResult = engine.solve("Dijkstra", "Directed", "A", "C", nodes, overflowEdges);
        require(normalResult.status() == GraphSolveStatus.FOUND, "Normal solve finds 64-bit path");
        long expected64BitCost = (long) Integer.MAX_VALUE + 100L;
        require(normalResult.totalCost() == expected64BitCost, "Normal solve total cost is 64-bit accurate");

        boolean normalRejected = false;
        try {
            normalResult.getIntTotalCost();
        } catch (ArithmeticException ex) {
            normalRejected = true;
            require(ex.getMessage().contains("Chi phí đường đi vượt phạm vi hỗ trợ"), "Normal overflow error message correct");
        }
        require(normalRejected, "Normal getIntTotalCost rejects int overflow");

        // 2. Trace solve: solveWithTrace must reject int overflow upon trace creation
        boolean traceRejected = false;
        try {
            engine.solveWithTrace("Dijkstra", "Directed", "A", "C", nodes, overflowEdges);
        } catch (ArithmeticException ex) {
            traceRejected = true;
            require(ex.getMessage().contains("Chi phí đường đi vượt phạm vi hỗ trợ"), "Trace creation overflow error message matches Run");
        }
        require(traceRejected, "solveWithTrace rejects int overflow upon trace creation matching Run");
    }

    // =========================================================================
    // 9. DemoAlgorithmAdapter Integration
    // =========================================================================

    private static void testAdapterIntegration() {
        DemoAlgorithmAdapter adapter = new DemoAlgorithmAdapter();

        GraphRequest validRequest = new GraphRequest(
                "Dijkstra", "Undirected", "A", "L", DEFAULT_NODES, DEFAULT_EDGES
        );

        GraphTrace trace = adapter.solveWithTrace(validRequest);
        require(trace != null, "Adapter solveWithTrace returns trace");
        require(trace.totalCost() == 15L, "Adapter solveWithTrace cost is 15");

        // Under 10 nodes request must be rejected by adapter client validation
        GraphRequest smallRequest = new GraphRequest(
                "Dijkstra", "Undirected", "A", "B", List.of("A", "B", "C"), Collections.singletonList(new Object[]{"A", "B", 1})
        );
        try {
            adapter.solveWithTrace(smallRequest);
            require(false, "Adapter must reject < 10 nodes");
        } catch (IllegalArgumentException ex) {
            require(ex.getMessage().contains("tối thiểu 10 đỉnh"), "Adapter rejects < 10 nodes");
        }
    }
}
