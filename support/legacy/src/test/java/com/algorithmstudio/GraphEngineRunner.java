package com.algorithmstudio;

import com.algorithmstudio.model.GraphRequest;
import com.algorithmstudio.model.GraphResponse;
import com.algorithmstudio.service.DemoAlgorithmAdapter;
import com.algorithmstudio.service.graph.GraphEdge;
import com.algorithmstudio.service.graph.GraphShortestPathEngine;
import com.algorithmstudio.service.graph.GraphSolveResult;
import com.algorithmstudio.service.graph.GraphSolveStatus;

import java.util.*;

/**
 * Verification test runner for SIM-GRAPH-01.
 * Tests Dijkstra and A* shared engine, deterministic ties, edge IDs, directions,
 * NO_PATH, same-source, zero-weights/cycles, overflow guard, and immutability.
 */
public final class GraphEngineRunner {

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
        System.out.println("=== Running GraphEngineRunner (SIM-GRAPH-01) ===");

        GraphShortestPathEngine engine = new GraphShortestPathEngine();

        testDefaultPayload(engine);
        testDirectedVsUndirected(engine);
        testNoPath(engine);
        testSameSource(engine);
        testBetterRelaxation(engine);
        testDeterministicTies(engine);
        testZeroWeightAndCycle(engine);
        testParallelEdges(engine);
        testSelfLoop(engine);
        testOverflowGuard(engine);
        testImmutabilityAndDeepCopy(engine);
        testAStarPruning(engine);
        testThreadInterruptionCancellation(engine);
        testAdapterIntegration();

        System.out.println("GRAPH_ENGINE_PASS checks=" + checks);
    }

    private static void require(boolean ok, String label) {
        checks++;
        if (!ok) {
            throw new AssertionError("FAILED: " + label);
        }
    }

    private static void testDefaultPayload(GraphShortestPathEngine engine) {
        // 1. Undirected Dijkstra
        GraphSolveResult resDijkstraUndir = engine.solve(
                "Dijkstra", "Undirected", "A", "L", DEFAULT_NODES, DEFAULT_EDGES
        );
        require(resDijkstraUndir.status() == GraphSolveStatus.FOUND, "Default undirected Dijkstra found");
        require(resDijkstraUndir.totalCost() == 15L, "Default undirected Dijkstra cost is 15");
        require(resDijkstraUndir.getIntTotalCost() == 15, "Default undirected Dijkstra int cost is 15");
        List<String> expectedPath = List.of("A", "C", "E", "F", "H", "I", "J", "L");
        require(resDijkstraUndir.path().equals(expectedPath), "Default undirected Dijkstra path matches");
        List<Integer> expectedEdges = List.of(1, 4, 8, 9, 11, 13, 15);
        require(resDijkstraUndir.pathEdgeIds().equals(expectedEdges), "Default undirected Dijkstra path edge IDs match");

        // Verify edge weight sum: A->C(2) + C->E(3) + E->F(2) + F->H(3) + H->I(1) + I->J(2) + J->L(2) = 15
        long edgeSum = 0;
        for (int eId : resDijkstraUndir.pathEdgeIds()) {
            edgeSum += resDijkstraUndir.edges().get(eId).weight();
        }
        require(edgeSum == 15L, "Edge sum matches total cost 15");

        // 2. Undirected A*
        GraphSolveResult resAStarUndir = engine.solve(
                "A*", "Undirected", "A", "L", DEFAULT_NODES, DEFAULT_EDGES
        );
        require(resAStarUndir.status() == GraphSolveStatus.FOUND, "Default undirected A* found");
        require(resAStarUndir.totalCost() == 15L, "Default undirected A* cost matches 15");
        require(resAStarUndir.path().equals(expectedPath), "Default undirected A* path matches");
        require(resAStarUndir.heuristicMinWeight() == 1L, "Default wMin is 1");

        // 3. Directed Dijkstra A -> L (All edges in the optimal path are directed forward)
        GraphSolveResult resDijkstraDir = engine.solve(
                "Dijkstra", "Directed", "A", "L", DEFAULT_NODES, DEFAULT_EDGES
        );
        require(resDijkstraDir.status() == GraphSolveStatus.FOUND, "Default directed Dijkstra A->L found");
        require(resDijkstraDir.totalCost() == 15L, "Default directed Dijkstra cost 15");
        require(resDijkstraDir.path().equals(expectedPath), "Default directed Dijkstra path matches");

        // 4. Directed A* A -> L
        GraphSolveResult resAStarDir = engine.solve(
                "A*", "Directed", "A", "L", DEFAULT_NODES, DEFAULT_EDGES
        );
        require(resAStarDir.status() == GraphSolveStatus.FOUND, "Default directed A* A->L found");
        require(resAStarDir.totalCost() == 15L, "Default directed A* cost 15");

        // 5. Directed L -> A (No outgoing edges from L)
        GraphSolveResult resDijkstraDirRev = engine.solve(
                "Dijkstra", "Directed", "L", "A", DEFAULT_NODES, DEFAULT_EDGES
        );
        require(resDijkstraDirRev.status() == GraphSolveStatus.NO_PATH, "Directed L->A is NO_PATH");
        require(resDijkstraDirRev.totalCost() == -1L, "Directed L->A cost -1");
        require(resDijkstraDirRev.path().isEmpty(), "Directed L->A path is empty");

        GraphSolveResult resAStarDirRev = engine.solve(
                "A*", "Directed", "L", "A", DEFAULT_NODES, DEFAULT_EDGES
        );
        require(resAStarDirRev.status() == GraphSolveStatus.NO_PATH, "Directed A* L->A is NO_PATH");
        require(resAStarDirRev.totalCost() == -1L, "Directed A* L->A cost -1");

        // 6. Undirected reverse L -> A
        GraphSolveResult resUndirRev = engine.solve(
                "Dijkstra", "Undirected", "L", "A", DEFAULT_NODES, DEFAULT_EDGES
        );
        require(resUndirRev.status() == GraphSolveStatus.FOUND, "Undirected L->A found");
        require(resUndirRev.totalCost() == 15L, "Undirected L->A cost 15");
        List<String> expectedRevPath = List.of("L", "J", "I", "H", "F", "E", "C", "A");
        require(resUndirRev.path().equals(expectedRevPath), "Undirected L->A reverse path matches");
    }

    private static void testDirectedVsUndirected(GraphShortestPathEngine engine) {
        List<String> nodes = List.of("X", "Y");
        List<Object[]> edges = List.<Object[]>of(new Object[]{"X", "Y", 7});

        // Directed X -> Y
        GraphSolveResult d1 = engine.solve("Dijkstra", "Directed", "X", "Y", nodes, edges);
        require(d1.status() == GraphSolveStatus.FOUND && d1.totalCost() == 7L, "Directed X->Y found cost 7");

        // Directed Y -> X (does not exist)
        GraphSolveResult d2 = engine.solve("Dijkstra", "Directed", "Y", "X", nodes, edges);
        require(d2.status() == GraphSolveStatus.NO_PATH && d2.totalCost() == -1L, "Directed Y->X is NO_PATH");

        // Undirected Y -> X (traverses in reverse)
        GraphSolveResult u1 = engine.solve("Dijkstra", "Undirected", "Y", "X", nodes, edges);
        require(u1.status() == GraphSolveStatus.FOUND && u1.totalCost() == 7L, "Undirected Y->X found cost 7");
        require(u1.path().equals(List.of("Y", "X")), "Undirected Y->X path is [Y, X]");
    }

    private static void testNoPath(GraphShortestPathEngine engine) {
        // Two disjoint components: {C1, C2} and {C3, C4}
        List<String> nodes = List.of("C1", "C2", "C3", "C4");
        List<Object[]> edges = List.of(
                new Object[]{"C1", "C2", 3},
                new Object[]{"C3", "C4", 4}
        );

        GraphSolveResult dijkstra = engine.solve("Dijkstra", "Undirected", "C1", "C4", nodes, edges);
        require(dijkstra.status() == GraphSolveStatus.NO_PATH, "Disconnected components Dijkstra NO_PATH");
        require(dijkstra.totalCost() == -1L, "Dijkstra NO_PATH cost -1");
        require(dijkstra.path().isEmpty(), "Dijkstra NO_PATH path empty");

        GraphSolveResult astar = engine.solve("A*", "Undirected", "C1", "C4", nodes, edges);
        require(astar.status() == GraphSolveStatus.NO_PATH, "Disconnected components A* NO_PATH");
        require(astar.totalCost() == -1L, "A* NO_PATH cost -1");
        require(astar.path().isEmpty(), "A* NO_PATH path empty");
    }

    private static void testSameSource(GraphShortestPathEngine engine) {
        List<String> nodes = List.of("S1", "S2");
        List<Object[]> edges = List.<Object[]>of(new Object[]{"S1", "S2", 10});

        GraphSolveResult dijkstra = engine.solve("Dijkstra", "Undirected", "S1", "S1", nodes, edges);
        require(dijkstra.status() == GraphSolveStatus.FOUND, "Same-source Dijkstra FOUND");
        require(dijkstra.totalCost() == 0L, "Same-source Dijkstra cost 0");
        require(dijkstra.path().equals(List.of("S1")), "Same-source Dijkstra path [S1]");
        require(dijkstra.pathEdgeIds().isEmpty(), "Same-source Dijkstra 0 edge IDs");

        GraphSolveResult astar = engine.solve("A*", "Undirected", "S1", "S1", nodes, edges);
        require(astar.status() == GraphSolveStatus.FOUND, "Same-source A* FOUND");
        require(astar.totalCost() == 0L, "Same-source A* cost 0");
        require(astar.path().equals(List.of("S1")), "Same-source A* path [S1]");
    }

    private static void testBetterRelaxation(GraphShortestPathEngine engine) {
        // Direct expensive edge vs indirect cheaper path
        List<String> nodes = List.of("A", "B", "C");
        List<Object[]> edges = List.of(
                new Object[]{"A", "B", 10},
                new Object[]{"A", "C", 2},
                new Object[]{"C", "B", 3}
        );

        GraphSolveResult d = engine.solve("Dijkstra", "Directed", "A", "B", nodes, edges);
        require(d.status() == GraphSolveStatus.FOUND && d.totalCost() == 5L, "Relaxation finds cheaper indirect path");
        require(d.path().equals(List.of("A", "C", "B")), "Path is A -> C -> B");

        GraphSolveResult a = engine.solve("A*", "Directed", "A", "B", nodes, edges);
        require(a.status() == GraphSolveStatus.FOUND && a.totalCost() == 5L, "A* finds cheaper indirect path");
        require(a.path().equals(List.of("A", "C", "B")), "A* path is A -> C -> B");
    }

    private static void testDeterministicTies(GraphShortestPathEngine engine) {
        // Source S, target T.
        // Two paths: S -> N1 -> T (cost 2 + 3 = 5)
        //            S -> N2 -> T (cost 2 + 3 = 5)
        // N1 has node index 1, N2 has node index 2. Tie breaker must choose N1!
        List<String> nodes = List.of("S", "N1", "N2", "T");
        List<Object[]> edges = List.of(
                new Object[]{"S", "N1", 2},
                new Object[]{"S", "N2", 2},
                new Object[]{"N1", "T", 3},
                new Object[]{"N2", "T", 3}
        );

        for (int i = 0; i < 5; i++) {
            GraphSolveResult d = engine.solve("Dijkstra", "Directed", "S", "T", nodes, edges);
            require(d.totalCost() == 5L, "Ties cost 5");
            require(d.path().equals(List.of("S", "N1", "T")), "Deterministic tie prefers smaller node index N1");

            GraphSolveResult a = engine.solve("A*", "Directed", "S", "T", nodes, edges);
            require(a.totalCost() == 5L, "A* ties cost 5");
            require(a.path().equals(List.of("S", "N1", "T")), "A* deterministic tie prefers N1");
        }
    }

    private static void testZeroWeightAndCycle(GraphShortestPathEngine engine) {
        // Cycle of 0-weight edges: A -> B(0) -> C(0) -> A(0), then C -> D(5)
        List<String> nodes = List.of("A", "B", "C", "D");
        List<Object[]> edges = List.of(
                new Object[]{"A", "B", 0},
                new Object[]{"B", "C", 0},
                new Object[]{"C", "A", 0},
                new Object[]{"C", "D", 5}
        );

        GraphSolveResult d = engine.solve("Dijkstra", "Directed", "A", "D", nodes, edges);
        require(d.status() == GraphSolveStatus.FOUND, "0-weight cycle Dijkstra terminates");
        require(d.totalCost() == 5L, "0-weight cycle Dijkstra cost 5");
        require(d.path().equals(List.of("A", "B", "C", "D")), "0-weight cycle path A->B->C->D");

        GraphSolveResult a = engine.solve("A*", "Directed", "A", "D", nodes, edges);
        require(a.status() == GraphSolveStatus.FOUND, "0-weight cycle A* terminates");
        require(a.totalCost() == 5L, "0-weight cycle A* cost 5");
        require(a.heuristicMinWeight() == 0L, "wMin is 0 when 0-weight edge present");
    }

    private static void testParallelEdges(GraphShortestPathEngine engine) {
        List<String> nodes = List.of("U", "V");
        List<Object[]> edges = List.of(
                new Object[]{"U", "V", 10}, // edge 0
                new Object[]{"U", "V", 2}   // edge 1
        );

        GraphSolveResult d = engine.solve("Dijkstra", "Directed", "U", "V", nodes, edges);
        require(d.totalCost() == 2L, "Parallel edges selects cheaper edge");
        require(d.pathEdgeIds().equals(List.of(1)), "Cheaper edge ID 1 selected");

        GraphSolveResult a = engine.solve("A*", "Directed", "U", "V", nodes, edges);
        require(a.totalCost() == 2L, "A* parallel edges selects cheaper edge");
        require(a.pathEdgeIds().equals(List.of(1)), "A* selects edge ID 1");
    }

    private static void testSelfLoop(GraphShortestPathEngine engine) {
        List<String> nodes = List.of("A", "B");
        List<Object[]> edges = List.of(
                new Object[]{"A", "A", 1}, // edge 0 self-loop
                new Object[]{"A", "B", 4}  // edge 1
        );

        GraphSolveResult d = engine.solve("Dijkstra", "Undirected", "A", "B", nodes, edges);
        require(d.totalCost() == 4L, "Self-loop does not distort cost");
        require(d.path().equals(List.of("A", "B")), "Path is A -> B");
        require(d.pathEdgeIds().equals(List.of(1)), "Path edge ID is 1");
    }

    private static void testOverflowGuard(GraphShortestPathEngine engine) {
        List<String> nodes = List.of("O1", "O2", "O3");
        List<Object[]> edges = List.of(
                new Object[]{"O1", "O2", 2_000_000_000},
                new Object[]{"O2", "O3", 2_000_000_000}
        );

        GraphSolveResult res = engine.solve("Dijkstra", "Directed", "O1", "O3", nodes, edges);
        require(res.totalCost() == 4_000_000_000L, "Long distance computes 4,000,000,000 without 32-bit overflow");

        boolean threw = false;
        try {
            res.getIntTotalCost();
        } catch (ArithmeticException ex) {
            threw = true;
            require(ex.getMessage().contains("Chi phí đường đi vượt phạm vi hỗ trợ"), "Clear overflow error message");
        }
        require(threw, "getIntTotalCost threw ArithmeticException on > Integer.MAX_VALUE");
    }

    private static void testImmutabilityAndDeepCopy(GraphShortestPathEngine engine) {
        List<String> mutableNodes = new ArrayList<>(List.of("M1", "M2"));
        List<Object[]> mutableEdges = new ArrayList<>(Collections.<Object[]>singletonList(new Object[]{"M1", "M2", 5}));

        GraphRequest req = new GraphRequest("Dijkstra", "Directed", "M1", "M2", mutableNodes, mutableEdges);
        GraphSolveResult res = engine.solve(req);

        // Mutate inputs after solve
        mutableNodes.add("M3");
        mutableEdges.clear();
        req.getNodes().add("M4");

        // Result should remain intact
        require(res.nodes().size() == 2, "Result nodes list deep-copied");
        require(res.edges().size() == 1, "Result edges list deep-copied");
        require(res.totalCost() == 5L, "Result cost intact");

        // Test unmodifiable collections
        boolean unmodifiable = false;
        try {
            res.nodes().add("HACK");
        } catch (UnsupportedOperationException ex) {
            unmodifiable = true;
        }
        require(unmodifiable, "Result nodes list is unmodifiable");
    }

    private static void testAStarPruning(GraphShortestPathEngine engine) {
        // Directed graph: S -> DeadEnd (no path to Goal), S -> Goal
        List<String> nodes = List.of("S", "DeadEnd", "Goal");
        List<Object[]> edges = List.of(
                new Object[]{"S", "DeadEnd", 1},
                new Object[]{"S", "Goal", 10}
        );

        GraphSolveResult a = engine.solve("A*", "Directed", "S", "Goal", nodes, edges);
        require(a.status() == GraphSolveStatus.FOUND, "A* finds Goal");
        require(a.totalCost() == 10L, "A* cost is 10");
        require(a.path().equals(List.of("S", "Goal")), "A* path avoids dead end");
    }

    private static void testThreadInterruptionCancellation(GraphShortestPathEngine engine) {
        Thread.currentThread().interrupt();
        boolean threw = false;
        try {
            engine.solve("Dijkstra", "Undirected", "A", "L", DEFAULT_NODES, DEFAULT_EDGES);
        } catch (java.util.concurrent.CancellationException ex) {
            threw = true;
            require(ex.getMessage().contains("bị hủy"), "CancellationException carries clear cancellation message");
        } finally {
            Thread.interrupted(); // Clear interrupt status unconditionally
        }
        require(threw, "Engine throws CancellationException when thread is interrupted");
        require(!Thread.currentThread().isInterrupted(), "Interrupt status cleared in finally");
    }

    private static void testAdapterIntegration() {
        DemoAlgorithmAdapter adapter = new DemoAlgorithmAdapter();
        GraphRequest req = new GraphRequest(
                "Dijkstra", "Undirected", "A", "L",
                new ArrayList<>(DEFAULT_NODES),
                new ArrayList<>(DEFAULT_EDGES)
        );

        try {
            GraphResponse resp = adapter.solveShortestPath(req);
            require(resp.getTotalCost() == 15, "DemoAlgorithmAdapter returns true cost 15");
            require(resp.getPath().equals(List.of("A", "C", "E", "F", "H", "I", "J", "L")), "DemoAlgorithmAdapter returns real path");
            require(resp.getSolveResult() != null, "DemoAlgorithmAdapter attaches solveResult");
            require(resp.getSolveResult().totalCost() == 15L, "SolveResult attached matches cost 15");
        } catch (Exception ex) {
            throw new RuntimeException("Adapter integration failed", ex);
        }
    }
}
