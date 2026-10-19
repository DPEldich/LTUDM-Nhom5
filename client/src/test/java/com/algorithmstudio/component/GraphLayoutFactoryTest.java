package com.algorithmstudio.component;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for GraphLayoutFactory verifying:
 * - Canonical 12 demo layout preservation exactly matching GraphGeometryHelper
 * - Dimension normalization for small/tiny dimensions (including 1x1 and 50x50)
 * - Boundary containment and pairwise minimum distance D >= 60.0
 * - Auto-growing logical space for dense graphs
 * (MN-01).
 */
class GraphLayoutFactoryTest {

    private static final double EPSILON = 1e-9;
    private static final List<String> CANONICAL_12 = List.of(
            "A", "B", "C", "D", "E", "F", "G", "H", "I", "J", "K", "L"
    );

    @Test
    @DisplayName("Canonical 12 demo layout delegates to GraphGeometryHelper and matches every coordinate")
    void testCanonical12DemoMatchesExistingHelper() {
        GraphLayoutSnapshot snapshot = GraphLayoutFactory.createInitialLayout(CANONICAL_12, 1L);

        assertEquals(1180.0, snapshot.getLogicalWidth(), EPSILON);
        assertEquals(580.0, snapshot.getLogicalHeight(), EPSILON);
        assertEquals(12, snapshot.getNodeCount());

        // Compare every coordinate against existing production GraphGeometryHelper
        Map<String, double[]> expectedHelper = GraphGeometryHelper.computeNodePositions(CANONICAL_12, 1180.0, 580.0);
        for (String node : CANONICAL_12) {
            double[] exp = expectedHelper.get(node);
            assertNotNull(exp, "Expected helper coordinates for node: " + node);
            GraphLayoutSnapshot.Point2D actual = snapshot.getPosition(node);
            assertNotNull(actual, "Snapshot missing node: " + node);
            assertEquals(exp[0], actual.x(), EPSILON, "X coordinate mismatch for node " + node);
            assertEquals(exp[1], actual.y(), EPSILON, "Y coordinate mismatch for node " + node);
        }

        // Verify valid layout: all pairwise distances >= 60.0 and margins >= 30.0
        assertTrue(GraphLayoutFactory.isLayoutValid(snapshot, 60.0, 30.0));

        double closest = Double.POSITIVE_INFINITY;
        for (int i = 0; i < CANONICAL_12.size(); i++) {
            for (int j = i + 1; j < CANONICAL_12.size(); j++) {
                double d = snapshot.getPosition(CANONICAL_12.get(i)).distance(snapshot.getPosition(CANONICAL_12.get(j)));
                closest = Math.min(closest, d);
            }
        }
        assertTrue(closest >= 60.0, "All canonical pairs must satisfy D >= 60.0 (closest=" + closest + ")");
    }

    @ParameterizedTest
    @CsvSource({
            "1.0, 1.0",
            "50.0, 50.0"
    })
    @DisplayName("Singleton layout on tiny dimensions normalizes dimensions and places node inside valid bounds")
    void testSingletonTinyDimensions(double tinyW, double tinyH) {
        GraphLayoutSnapshot snapshot = GraphLayoutFactory.createInitialLayout(List.of("X"), tinyW, tinyH, 1L);
        assertEquals(1, snapshot.getNodeCount());
        assertTrue(GraphLayoutFactory.isLayoutValid(snapshot, 60.0, 30.0),
                "Singleton on tiny dimensions (" + tinyW + "x" + tinyH + ") must be valid");
        GraphLayoutSnapshot.Point2D p = snapshot.getPosition("X");
        assertTrue(p.x() >= 30.0 && p.x() <= snapshot.getLogicalWidth() - 30.0);
        assertTrue(p.y() >= 30.0 && p.y() <= snapshot.getLogicalHeight() - 30.0);
    }

    @ParameterizedTest
    @CsvSource({
            "1.0, 1.0",
            "50.0, 50.0"
    })
    @DisplayName("Two-node layout on tiny dimensions normalizes dimensions and preserves D >= 60.0")
    void testTwoNodeTinyDimensions(double tinyW, double tinyH) {
        GraphLayoutSnapshot snapshot = GraphLayoutFactory.createInitialLayout(List.of("N1", "N2"), tinyW, tinyH, 1L);
        assertEquals(2, snapshot.getNodeCount());
        assertTrue(GraphLayoutFactory.isLayoutValid(snapshot, 60.0, 30.0),
                "Two-node layout on tiny dimensions (" + tinyW + "x" + tinyH + ") must be valid");
        double dist = snapshot.getPosition("N1").distance(snapshot.getPosition("N2"));
        assertTrue(dist >= 60.0, "Two-node distance must be >= 60.0 (was " + dist + ")");
    }

    @ParameterizedTest
    @CsvSource({
            "1.0, 1.0",
            "50.0, 50.0"
    })
    @DisplayName("Canonical 12 layout on tiny dimensions normalizes dimensions and preserves validity")
    void testCanonicalTinyDimensions(double tinyW, double tinyH) {
        GraphLayoutSnapshot snapshot = GraphLayoutFactory.createInitialLayout(CANONICAL_12, tinyW, tinyH, 1L);
        assertEquals(12, snapshot.getNodeCount());
        assertTrue(GraphLayoutFactory.isLayoutValid(snapshot, 60.0, 30.0),
                "Canonical 12 on tiny dimensions (" + tinyW + "x" + tinyH + ") must be valid");
    }

    @Test
    @DisplayName("Empty or null node list produces safe empty snapshot with base dimensions")
    void testEmptyAndNullNodes() {
        GraphLayoutSnapshot emptySnap = GraphLayoutFactory.createInitialLayout(Collections.emptyList(), 1L);
        assertEquals(0, emptySnap.getNodeCount());
        assertEquals(1180.0, emptySnap.getLogicalWidth(), EPSILON);
        assertEquals(580.0, emptySnap.getLogicalHeight(), EPSILON);

        GraphLayoutSnapshot nullSnap = GraphLayoutFactory.createInitialLayout(null, 1L);
        assertEquals(0, nullSnap.getNodeCount());
    }

    @Test
    @DisplayName("Single node is placed exactly at center of logical space")
    void testSingleNodeAtCenter() {
        GraphLayoutSnapshot snapshot = GraphLayoutFactory.createInitialLayout(List.of("CenterNode"), 1L);
        assertEquals(1, snapshot.getNodeCount());
        assertEquals(590.0, snapshot.getPosition("CenterNode").x(), EPSILON);
        assertEquals(290.0, snapshot.getPosition("CenterNode").y(), EPSILON);
        assertTrue(GraphLayoutFactory.isLayoutValid(snapshot, 60.0, 30.0));
    }

    @Test
    @DisplayName("Duplicate node names are deduplicated preserving order")
    void testDeduplicateNodes() {
        List<String> withDupes = List.of("N1", "N2", "N1", "N3", "N2");
        GraphLayoutSnapshot snapshot = GraphLayoutFactory.createInitialLayout(withDupes, 1L);
        assertEquals(3, snapshot.getNodeCount());
        assertTrue(snapshot.containsNode("N1"));
        assertTrue(snapshot.containsNode("N2"));
        assertTrue(snapshot.containsNode("N3"));
    }

    @ParameterizedTest
    @ValueSource(ints = {15, 20, 25, 30, 40, 50, 75, 100})
    @DisplayName("Dense graphs grow logical space so all pairwise distances strictly satisfy D >= 60.0")
    void testDenseGraphLayoutValidity(int nodeCount) {
        List<String> nodes = new ArrayList<>();
        for (int i = 1; i <= nodeCount; i++) {
            nodes.add("V" + i);
        }

        GraphLayoutSnapshot snapshot = GraphLayoutFactory.createInitialLayout(nodes, 1L);
        assertEquals(nodeCount, snapshot.getNodeCount());

        // For large nodeCount (>= 26), base ellipse is too dense, so space must have grown
        if (nodeCount >= 26) {
            assertTrue(snapshot.getLogicalWidth() > 1180.0,
                    "Logical width must grow for dense graph (count=" + nodeCount + ", width=" + snapshot.getLogicalWidth() + ")");
            assertTrue(snapshot.getLogicalHeight() > 580.0,
                    "Logical height must grow for dense graph (count=" + nodeCount + ", height=" + snapshot.getLogicalHeight() + ")");
            // Aspect ratio must be preserved
            assertEquals(1180.0 / 580.0, snapshot.getLogicalWidth() / snapshot.getLogicalHeight(), 1e-4);
        }

        // Verify all nodes are strictly valid: boundary margin >= 30 and min pairwise distance >= 60.0
        assertTrue(GraphLayoutFactory.isLayoutValid(snapshot, 60.0, 30.0),
                "Layout must be fully valid for dense graph with " + nodeCount + " nodes");

        // Verify every adjacent pair distance >= 60.0
        for (int i = 0; i < nodeCount; i++) {
            GraphLayoutSnapshot.Point2D p1 = snapshot.getPosition(nodes.get(i));
            GraphLayoutSnapshot.Point2D p2 = snapshot.getPosition(nodes.get((i + 1) % nodeCount));
            double dist = p1.distance(p2);
            assertTrue(dist >= 60.0,
                    "Adjacent distance must be >= 60.0 (count=" + nodeCount + ", i=" + i + ", dist=" + dist + ")");
        }
    }
}
