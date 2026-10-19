package com.algorithmstudio.component;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for GraphLayoutSnapshot verifying immutability, defensive copying,
 * coordinate transformations, and non-finite input handling (MN-01).
 */
class GraphLayoutSnapshotTest {

    private static final double EPSILON = 1e-9;

    @Test
    @DisplayName("Point2D calculates exact Euclidean distance and validates finite coordinates")
    void testPoint2D() {
        GraphLayoutSnapshot.Point2D p1 = new GraphLayoutSnapshot.Point2D(10.0, 20.0);
        GraphLayoutSnapshot.Point2D p2 = new GraphLayoutSnapshot.Point2D(13.0, 24.0);

        assertEquals(5.0, p1.distance(p2), EPSILON);
        assertEquals(5.0, p1.distance(13.0, 24.0), EPSILON);
        assertTrue(Double.isNaN(p1.distance(null)));
        assertTrue(Double.isNaN(p1.distance(Double.NaN, 24.0)));

        assertThrows(IllegalArgumentException.class, () -> new GraphLayoutSnapshot.Point2D(Double.NaN, 0.0));
        assertThrows(IllegalArgumentException.class, () -> new GraphLayoutSnapshot.Point2D(0.0, Double.POSITIVE_INFINITY));
        assertThrows(IllegalArgumentException.class, () -> new GraphLayoutSnapshot.Point2D(Double.NEGATIVE_INFINITY, 0.0));
    }

    @Test
    @DisplayName("Snapshot defensively copies input map so mutations do not affect snapshot")
    void testInputDefensiveCopy() {
        Map<String, GraphLayoutSnapshot.Point2D> inputMap = new HashMap<>();
        inputMap.put("A", new GraphLayoutSnapshot.Point2D(100.0, 150.0));
        inputMap.put("B", new GraphLayoutSnapshot.Point2D(250.0, 300.0));

        GraphLayoutSnapshot snapshot = new GraphLayoutSnapshot(1L, 1180.0, 580.0, inputMap);

        // Mutate original map
        inputMap.put("C", new GraphLayoutSnapshot.Point2D(400.0, 400.0));
        inputMap.put("A", new GraphLayoutSnapshot.Point2D(999.0, 999.0));

        assertEquals(2, snapshot.getNodeCount());
        assertFalse(snapshot.containsNode("C"));
        assertEquals(100.0, snapshot.getPosition("A").x(), EPSILON);
        assertEquals(150.0, snapshot.getPosition("A").y(), EPSILON);
    }

    @Test
    @DisplayName("Returned positions map is unmodifiable")
    void testReturnedMapUnmodifiable() {
        Map<String, GraphLayoutSnapshot.Point2D> inputMap = Map.of(
                "A", new GraphLayoutSnapshot.Point2D(100.0, 150.0)
        );
        GraphLayoutSnapshot snapshot = new GraphLayoutSnapshot(1L, 1180.0, 580.0, inputMap);

        assertThrows(UnsupportedOperationException.class, () ->
                snapshot.getPositions().put("B", new GraphLayoutSnapshot.Point2D(200.0, 200.0))
        );
    }

    @Test
    @DisplayName("getNodeCoordinates and toLegacyPositions return deep-copied arrays")
    void testArrayCopiesAreIsolated() {
        Map<String, GraphLayoutSnapshot.Point2D> map = Map.of(
                "A", new GraphLayoutSnapshot.Point2D(120.0, 180.0)
        );
        GraphLayoutSnapshot snapshot = new GraphLayoutSnapshot(1L, 1180.0, 580.0, map);

        double[] coords1 = snapshot.getNodeCoordinates("A");
        assertNotNull(coords1);
        coords1[0] = 9999.0;

        double[] coords2 = snapshot.getNodeCoordinates("A");
        assertEquals(120.0, coords2[0], EPSILON, "Mutating returned array must not change snapshot state");

        Map<String, double[]> legacy = snapshot.toLegacyPositions();
        legacy.get("A")[0] = 8888.0;
        assertEquals(120.0, snapshot.getPosition("A").x(), EPSILON);
    }

    @Test
    @DisplayName("withMovedNode creates a new snapshot with updated revision, leaving original intact")
    void testWithMovedNodeImmutability() {
        Map<String, GraphLayoutSnapshot.Point2D> map = Map.of(
                "A", new GraphLayoutSnapshot.Point2D(100.0, 100.0),
                "B", new GraphLayoutSnapshot.Point2D(200.0, 200.0)
        );
        GraphLayoutSnapshot original = new GraphLayoutSnapshot(1L, 1180.0, 580.0, map);

        GraphLayoutSnapshot moved = original.withMovedNode("A", 150.0, 160.0, 2L);

        assertNotSame(original, moved);
        assertEquals(1L, original.getRevision());
        assertEquals(100.0, original.getPosition("A").x(), EPSILON);

        assertEquals(2L, moved.getRevision());
        assertEquals(150.0, moved.getPosition("A").x(), EPSILON);
        assertEquals(160.0, moved.getPosition("A").y(), EPSILON);
        assertEquals(200.0, moved.getPosition("B").x(), EPSILON, "Other nodes must remain untouched");

        // Non-existent node or non-finite coordinates return unchanged snapshot
        assertSame(original, original.withMovedNode("Z", 10.0, 10.0, 3L));
        assertSame(original, original.withMovedNode("A", Double.NaN, 10.0, 3L));
        assertSame(original, original.withMovedNode(null, 10.0, 10.0, 3L));
    }

    @Test
    @DisplayName("fromArrayMap parses raw coordinate maps safely")
    void testFromArrayMap() {
        Map<String, double[]> raw = new HashMap<>();
        raw.put("A", new double[]{10.0, 20.0});
        raw.put("B", new double[]{30.0, 40.0});
        raw.put("Invalid", new double[]{Double.NaN, 50.0});
        raw.put("Short", new double[]{60.0});

        GraphLayoutSnapshot snapshot = GraphLayoutSnapshot.fromArrayMap(5L, 1000.0, 600.0, raw);
        assertEquals(2, snapshot.getNodeCount());
        assertTrue(snapshot.containsNode("A"));
        assertTrue(snapshot.containsNode("B"));
        assertFalse(snapshot.containsNode("Invalid"));
        assertFalse(snapshot.containsNode("Short"));
    }

    @ParameterizedTest
    @ValueSource(doubles = {0.0, -100.0, Double.NaN, Double.NEGATIVE_INFINITY})
    @DisplayName("Invalid width or height throws IllegalArgumentException")
    void testInvalidDimensions(double invalidDim) {
        assertThrows(IllegalArgumentException.class, () ->
                new GraphLayoutSnapshot(1L, invalidDim, 500.0, Map.of())
        );
        assertThrows(IllegalArgumentException.class, () ->
                new GraphLayoutSnapshot(1L, 500.0, invalidDim, Map.of())
        );
    }
}
