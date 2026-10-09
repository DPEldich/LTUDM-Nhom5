package com.algorithmstudio;

import com.algorithmstudio.service.graph.GraphShortestPathEngine;
import com.algorithmstudio.service.graph.GraphSolveResult;
import com.algorithmstudio.service.graph.GraphSolveStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class GraphEngineTest {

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

    @Test
    @DisplayName("Default 12-node 18-edge graph Dijkstra undirected finds cost 15")
    void testDefaultDijkstraCost15() {
        GraphShortestPathEngine engine = new GraphShortestPathEngine();
        GraphSolveResult res = engine.solve("Dijkstra", "Undirected", "A", "L", DEFAULT_NODES, DEFAULT_EDGES);
        assertEquals(GraphSolveStatus.FOUND, res.status());
        assertEquals(15L, res.totalCost());
        assertEquals(15, res.getIntTotalCost());
        assertEquals(List.of("A", "C", "E", "F", "H", "I", "J", "L"), res.path());
    }

    @Test
    @DisplayName("Default 12-node 18-edge graph A* undirected finds cost 15")
    void testDefaultAStarCost15() {
        GraphShortestPathEngine engine = new GraphShortestPathEngine();
        GraphSolveResult res = engine.solve("A*", "Undirected", "A", "L", DEFAULT_NODES, DEFAULT_EDGES);
        assertEquals(GraphSolveStatus.FOUND, res.status());
        assertEquals(15L, res.totalCost());
        assertEquals(List.of("A", "C", "E", "F", "H", "I", "J", "L"), res.path());
    }

    @Test
    @DisplayName("GraphEngineRunner main suite passes cleanly")
    void testGraphEngineRunnerSuite() {
        assertDoesNotThrow(() -> GraphEngineRunner.main(new String[0]));
    }
}
