package com.algorithmstudio.component;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Comprehensive unit tests for GraphNodeMovePolicy verifying:
 * - Exact distances at threshold (D = 60.0, D - eps, D + eps)
 * - Concentric / coincident centers
 * - Boundaries and four corners with boundary margin (radius 22 + stroke + padding 8 = 30.0+)
 * - Continuous swept segment collision preventing tunneling during fast drags
 * - Multiple obstacles along path stopping at earliest collision
 * - Non-interference: other nodes are never moved
 * - Contact sliding and separation (separating, tangential, penetrating)
 * - Robust handling of invalid/non-finite inputs (NaN, +/-Infinity)
 * (MN-01).
 */
class GraphNodeMovePolicyTest {

    private static final double EPSILON = 1e-9;
    private static final double D = GraphNodeMovePolicy.MIN_DISTANCE; // 60.0
    private static final double MARGIN = GraphNodeMovePolicy.DEFAULT_BOUNDARY_MARGIN; // 30.0

    @Test
    @DisplayName("Constants match MN-01 specifications (R=22, gap=16, D=60, padding=8, margin=30)")
    void testPolicyConstants() {
        assertEquals(22.0, GraphNodeMovePolicy.NODE_RADIUS, EPSILON);
        assertEquals(16.0, GraphNodeMovePolicy.NODE_GAP, EPSILON);
        assertEquals(60.0, GraphNodeMovePolicy.MIN_DISTANCE, EPSILON);
        assertEquals(8.0, GraphNodeMovePolicy.BOUNDARY_PADDING, EPSILON);
        assertEquals(30.0, GraphNodeMovePolicy.DEFAULT_BOUNDARY_MARGIN, EPSILON);

        // Custom stroke included in boundary margin
        double marginWithStroke = GraphNodeMovePolicy.computeBoundaryMargin(22.0, 2.0, 8.0);
        assertEquals(32.0, marginWithStroke, EPSILON);
    }

    // =========================================================================
    // 1. Exact Distances at Threshold (D, D - eps, D + eps)
    // =========================================================================

    @Test
    @DisplayName("Movement stopping exactly at threshold distance D = 60.0 is accepted without collision")
    void testExactThresholdDistanceD() {
        // Obstacle at (200, 200). Moving node at (200, 300) -> distance = 100.0
        Map<String, GraphLayoutSnapshot.Point2D> positions = Map.of(
                "M", new GraphLayoutSnapshot.Point2D(200.0, 300.0),
                "O", new GraphLayoutSnapshot.Point2D(200.0, 200.0)
        );
        GraphLayoutSnapshot snapshot = new GraphLayoutSnapshot(1L, 1000.0, 800.0, positions);

        // Target at exact distance D = 60.0 -> (200.0, 260.0)
        GraphNodeMovePolicy.MoveResult res = GraphNodeMovePolicy.calculateMove(snapshot, "M", 200.0, 260.0);

        assertFalse(res.collided(), "Moving exactly to distance D is not a collision");
        assertEquals(200.0, res.acceptedPosition().x(), EPSILON);
        assertEquals(260.0, res.acceptedPosition().y(), EPSILON);
        assertEquals(60.0, res.acceptedPosition().distance(snapshot.getPosition("O")), EPSILON);
    }

    @Test
    @DisplayName("Target slightly below threshold (D - 0.01) triggers collision and stops at D = 60.0")
    void testSlightlyBelowThreshold() {
        // Obstacle at (200, 200). Moving node at (200, 300)
        Map<String, GraphLayoutSnapshot.Point2D> positions = Map.of(
                "M", new GraphLayoutSnapshot.Point2D(200.0, 300.0),
                "O", new GraphLayoutSnapshot.Point2D(200.0, 200.0)
        );
        GraphLayoutSnapshot snapshot = new GraphLayoutSnapshot(1L, 1000.0, 800.0, positions);

        // Target at distance 59.99 (0.01 below 60.0) -> y = 259.99
        GraphNodeMovePolicy.MoveResult res = GraphNodeMovePolicy.calculateMove(snapshot, "M", 200.0, 259.99);

        assertTrue(res.collided(), "Target inside forbidden zone must trigger collision");
        assertEquals("O", res.collidingNodeId());
        assertEquals(200.0, res.acceptedPosition().x(), EPSILON);
        assertEquals(260.0, res.acceptedPosition().y(), 1e-4);
        assertTrue(res.acceptedPosition().distance(snapshot.getPosition("O")) >= 60.0 - EPSILON);
    }

    @Test
    @DisplayName("Target slightly above threshold (D + 0.01) is accepted without collision")
    void testSlightlyAboveThreshold() {
        // Obstacle at (200, 200). Moving node at (200, 300)
        Map<String, GraphLayoutSnapshot.Point2D> positions = Map.of(
                "M", new GraphLayoutSnapshot.Point2D(200.0, 300.0),
                "O", new GraphLayoutSnapshot.Point2D(200.0, 200.0)
        );
        GraphLayoutSnapshot snapshot = new GraphLayoutSnapshot(1L, 1000.0, 800.0, positions);

        // Target at distance 60.01 -> y = 260.01
        GraphNodeMovePolicy.MoveResult res = GraphNodeMovePolicy.calculateMove(snapshot, "M", 200.0, 260.01);

        assertFalse(res.collided(), "Target outside forbidden zone must not collide");
        assertEquals(200.0, res.acceptedPosition().x(), EPSILON);
        assertEquals(260.01, res.acceptedPosition().y(), EPSILON);
        assertEquals(60.01, res.acceptedPosition().distance(snapshot.getPosition("O")), 1e-4);
    }

    // =========================================================================
    // 2. Concentric / Coincident Centers
    // =========================================================================

    @Test
    @DisplayName("Target directly coincident with obstacle center stops at collision boundary D = 60.0")
    void testCoincidentTargetCenter() {
        Map<String, GraphLayoutSnapshot.Point2D> positions = Map.of(
                "M", new GraphLayoutSnapshot.Point2D(200.0, 350.0),
                "O", new GraphLayoutSnapshot.Point2D(200.0, 200.0)
        );
        GraphLayoutSnapshot snapshot = new GraphLayoutSnapshot(1L, 1000.0, 800.0, positions);

        // User drags directly to center of O (200.0, 200.0)
        GraphNodeMovePolicy.MoveResult res = GraphNodeMovePolicy.calculateMove(snapshot, "M", 200.0, 200.0);

        assertTrue(res.collided());
        assertEquals("O", res.collidingNodeId());
        assertEquals(200.0, res.acceptedPosition().x(), EPSILON);
        assertEquals(260.0, res.acceptedPosition().y(), 1e-4);
        assertEquals(60.0, res.acceptedPosition().distance(snapshot.getPosition("O")), 1e-4);
    }

    // =========================================================================
    // 3. Boundaries and Four Corners
    // =========================================================================

    @ParameterizedTest
    @CsvSource({
            "-100.0, 200.0, 30.0, 200.0, true",    // Past left boundary
            "1500.0, 200.0, 970.0, 200.0, true",   // Past right boundary (1000 - 30 = 970)
            "200.0, -50.0, 200.0, 30.0, true",     // Past top boundary
            "200.0, 900.0, 200.0, 570.0, true",    // Past bottom boundary (600 - 30 = 570)
            "-50.0, -50.0, 30.0, 30.0, true",      // Past top-left corner
            "1200.0, -50.0, 970.0, 30.0, true",    // Past top-right corner
            "-50.0, 800.0, 30.0, 570.0, true",     // Past bottom-left corner
            "1200.0, 800.0, 970.0, 570.0, true",   // Past bottom-right corner
            "200.0, 200.0, 200.0, 200.0, false"    // Inside bounds: not clamped
    })
    @DisplayName("Boundaries and corners clamp center coordinates to margin box [30, W-30] x [30, H-30]")
    void testBoundariesAndCorners(double targetX, double targetY, double expectedX, double expectedY, boolean shouldClamp) {
        Map<String, GraphLayoutSnapshot.Point2D> positions = Map.of(
                "M", new GraphLayoutSnapshot.Point2D(200.0, 200.0)
        );
        GraphLayoutSnapshot snapshot = new GraphLayoutSnapshot(1L, 1000.0, 600.0, positions);

        GraphNodeMovePolicy.MoveResult res = GraphNodeMovePolicy.calculateMove(snapshot, "M", targetX, targetY);

        assertEquals(expectedX, res.acceptedPosition().x(), EPSILON);
        assertEquals(expectedY, res.acceptedPosition().y(), EPSILON);
        assertEquals(shouldClamp, res.clampedToBoundary());
        assertFalse(res.collided());
    }

    @Test
    @DisplayName("Boundary margin with custom stroke (radius 22 + stroke 2 + padding 8 = 32.0)")
    void testCustomBoundaryMarginWithStroke() {
        Map<String, GraphLayoutSnapshot.Point2D> positions = Map.of(
                "M", new GraphLayoutSnapshot.Point2D(200.0, 200.0)
        );
        GraphLayoutSnapshot snapshot = new GraphLayoutSnapshot(1L, 1000.0, 600.0, positions);
        double customMargin = GraphNodeMovePolicy.computeBoundaryMargin(22.0, 2.0, 8.0); // 32.0

        GraphNodeMovePolicy.MoveResult res = GraphNodeMovePolicy.calculateMove(
                snapshot, "M", -10.0, -10.0, customMargin, 60.0
        );

        assertEquals(32.0, res.acceptedPosition().x(), EPSILON);
        assertEquals(32.0, res.acceptedPosition().y(), EPSILON);
        assertTrue(res.clampedToBoundary());
    }

    @Test
    @DisplayName("Clamping combined with collision: drag towards wall with obstacle stops at obstacle first")
    void testClampCombinedWithCollision() {
        // Obstacle at (100.0, 200.0). Moving node at (200.0, 200.0).
        // User drags to (-50.0, 200.0) towards the left wall.
        // Left wall margin is at x = 30.0. But obstacle at 100.0 blocks at x = 100 + 60 = 160.0!
        Map<String, GraphLayoutSnapshot.Point2D> positions = Map.of(
                "M", new GraphLayoutSnapshot.Point2D(200.0, 200.0),
                "O", new GraphLayoutSnapshot.Point2D(100.0, 200.0)
        );
        GraphLayoutSnapshot snapshot = new GraphLayoutSnapshot(1L, 1000.0, 600.0, positions);

        GraphNodeMovePolicy.MoveResult res = GraphNodeMovePolicy.calculateMove(snapshot, "M", -50.0, 200.0);

        assertTrue(res.clampedToBoundary());
        assertTrue(res.collided());
        assertEquals("O", res.collidingNodeId());
        assertEquals(160.0, res.acceptedPosition().x(), 1e-4);
        assertEquals(200.0, res.acceptedPosition().y(), EPSILON);
        assertEquals(60.0, res.acceptedPosition().distance(snapshot.getPosition("O")), 1e-4);
    }

    // =========================================================================
    // 4. Continuous Swept Collision & Tunneling Prevention
    // =========================================================================

    @Test
    @DisplayName("Fast drag jumping past an obstacle (tunneling) is stopped at the obstacle boundary")
    void testFastDragTunnelingPrevention() {
        // Obstacle O at (300, 200). Forbidden zone: x in [240, 360].
        // Moving node M at (100, 200). Both (100, 200) and (500, 200) have distance 200 >= 60!
        // A naive endpoint check would allow jumping from 100 to 500.
        // Swept segment collision MUST stop M at (240, 200).
        Map<String, GraphLayoutSnapshot.Point2D> positions = Map.of(
                "M", new GraphLayoutSnapshot.Point2D(100.0, 200.0),
                "O", new GraphLayoutSnapshot.Point2D(300.0, 200.0)
        );
        GraphLayoutSnapshot snapshot = new GraphLayoutSnapshot(1L, 1000.0, 600.0, positions);

        GraphNodeMovePolicy.MoveResult res = GraphNodeMovePolicy.calculateMove(snapshot, "M", 500.0, 200.0);

        assertTrue(res.collided(), "Swept segment through obstacle must collide");
        assertEquals("O", res.collidingNodeId());
        assertEquals(240.0, res.acceptedPosition().x(), 1e-4);
        assertEquals(200.0, res.acceptedPosition().y(), EPSILON);
        assertEquals(60.0, res.acceptedPosition().distance(snapshot.getPosition("O")), 1e-4);
    }

    @Test
    @DisplayName("Multiple obstacles in line of motion: node stops at the EARLIEST collision")
    void testMultipleObstaclesEarliestCollision() {
        // Obstacle 1 at (250, 200) -> boundary at x = 250 - 60 = 190.0
        // Obstacle 2 at (400, 200) -> boundary at x = 400 - 60 = 340.0
        // Moving node at (100, 200) moving to (600, 200).
        // Must stop at Obstacle 1 (x = 190.0), never reaching Obstacle 2.
        Map<String, GraphLayoutSnapshot.Point2D> positions = Map.of(
                "M", new GraphLayoutSnapshot.Point2D(100.0, 200.0),
                "O1", new GraphLayoutSnapshot.Point2D(250.0, 200.0),
                "O2", new GraphLayoutSnapshot.Point2D(400.0, 200.0)
        );
        GraphLayoutSnapshot snapshot = new GraphLayoutSnapshot(1L, 1000.0, 600.0, positions);

        GraphNodeMovePolicy.MoveResult res = GraphNodeMovePolicy.calculateMove(snapshot, "M", 600.0, 200.0);

        assertTrue(res.collided());
        assertEquals("O1", res.collidingNodeId(), "Must collide with the earliest obstacle O1");
        assertEquals(190.0, res.acceptedPosition().x(), 1e-4);
        assertEquals(200.0, res.acceptedPosition().y(), EPSILON);
        assertEquals(60.0, res.acceptedPosition().distance(snapshot.getPosition("O1")), 1e-4);
        assertTrue(res.acceptedPosition().distance(snapshot.getPosition("O2")) > 60.0);
    }

    @Test
    @DisplayName("Non-interference: applyMove never modifies other nodes in the layout")
    void testNonInterferenceWithOtherNodes() {
        Map<String, GraphLayoutSnapshot.Point2D> positions = Map.of(
                "A", new GraphLayoutSnapshot.Point2D(100.0, 100.0),
                "B", new GraphLayoutSnapshot.Point2D(300.0, 100.0),
                "C", new GraphLayoutSnapshot.Point2D(500.0, 100.0)
        );
        GraphLayoutSnapshot snapshot = new GraphLayoutSnapshot(1L, 1000.0, 600.0, positions);

        GraphLayoutSnapshot updated = GraphNodeMovePolicy.applyMove(snapshot, "A", 150.0, 150.0, 2L);

        assertEquals(2L, updated.getRevision());
        assertEquals(150.0, updated.getPosition("A").x(), EPSILON);
        assertEquals(150.0, updated.getPosition("A").y(), EPSILON);

        // Nodes B and C must remain in their EXACT original positions
        assertEquals(300.0, updated.getPosition("B").x(), EPSILON);
        assertEquals(100.0, updated.getPosition("B").y(), EPSILON);
        assertEquals(500.0, updated.getPosition("C").x(), EPSILON);
        assertEquals(100.0, updated.getPosition("C").y(), EPSILON);
    }

    // =========================================================================
    // 5. Contact Sliding and Separation
    // =========================================================================

    @Test
    @DisplayName("Contact separation: node in contact moving away is permitted without collision")
    void testContactSeparatingMovement() {
        // Obstacle at (200, 200). Moving node at (260, 200) -> in contact (dist = 60.0)
        Map<String, GraphLayoutSnapshot.Point2D> positions = Map.of(
                "M", new GraphLayoutSnapshot.Point2D(260.0, 200.0),
                "O", new GraphLayoutSnapshot.Point2D(200.0, 200.0)
        );
        GraphLayoutSnapshot snapshot = new GraphLayoutSnapshot(1L, 1000.0, 600.0, positions);

        // Moving directly away to (350, 200)
        GraphNodeMovePolicy.MoveResult resAway = GraphNodeMovePolicy.calculateMove(snapshot, "M", 350.0, 200.0);
        assertFalse(resAway.collided(), "Separating movement must not collide");
        assertEquals(350.0, resAway.acceptedPosition().x(), EPSILON);
        assertEquals(200.0, resAway.acceptedPosition().y(), EPSILON);

        // Moving obliquely away to (300, 250)
        GraphNodeMovePolicy.MoveResult resOblique = GraphNodeMovePolicy.calculateMove(snapshot, "M", 300.0, 250.0);
        assertFalse(resOblique.collided(), "Oblique separating movement must not collide");
        assertEquals(300.0, resOblique.acceptedPosition().x(), EPSILON);
        assertEquals(250.0, resOblique.acceptedPosition().y(), EPSILON);
    }

    @Test
    @DisplayName("Contact tangential movement: node in contact moving tangentially is permitted")
    void testContactTangentialMovement() {
        // Obstacle at (200, 200). Moving node at (260, 200) -> in contact (dist = 60.0)
        // Tangent direction is vertical (dy != 0, dx == 0)
        Map<String, GraphLayoutSnapshot.Point2D> positions = Map.of(
                "M", new GraphLayoutSnapshot.Point2D(260.0, 200.0),
                "O", new GraphLayoutSnapshot.Point2D(200.0, 200.0)
        );
        GraphLayoutSnapshot snapshot = new GraphLayoutSnapshot(1L, 1000.0, 600.0, positions);

        // Move tangentially up: (260, 150)
        GraphNodeMovePolicy.MoveResult resUp = GraphNodeMovePolicy.calculateMove(snapshot, "M", 260.0, 150.0);
        assertFalse(resUp.collided(), "Tangential movement must not collide");
        assertEquals(260.0, resUp.acceptedPosition().x(), EPSILON);
        assertEquals(150.0, resUp.acceptedPosition().y(), EPSILON);
        // Distance increases: sqrt(60^2 + 50^2) = 78.1 > 60.0
        assertTrue(resUp.acceptedPosition().distance(snapshot.getPosition("O")) >= 60.0);

        // Move tangentially down: (260, 250)
        GraphNodeMovePolicy.MoveResult resDown = GraphNodeMovePolicy.calculateMove(snapshot, "M", 260.0, 250.0);
        assertFalse(resDown.collided());
        assertEquals(260.0, resDown.acceptedPosition().x(), EPSILON);
        assertEquals(250.0, resDown.acceptedPosition().y(), EPSILON);
        assertTrue(resDown.acceptedPosition().distance(snapshot.getPosition("O")) >= 60.0);
    }

    @Test
    @DisplayName("Contact penetrating movement: node in contact moving into obstacle is immediately blocked")
    void testContactPenetratingMovementBlocked() {
        // Obstacle at (200, 200). Moving node at (260, 200) -> in contact (dist = 60.0)
        Map<String, GraphLayoutSnapshot.Point2D> positions = Map.of(
                "M", new GraphLayoutSnapshot.Point2D(260.0, 200.0),
                "O", new GraphLayoutSnapshot.Point2D(200.0, 200.0)
        );
        GraphLayoutSnapshot snapshot = new GraphLayoutSnapshot(1L, 1000.0, 600.0, positions);

        // Move directly into obstacle: towards (200, 200)
        GraphNodeMovePolicy.MoveResult resInto = GraphNodeMovePolicy.calculateMove(snapshot, "M", 220.0, 200.0);
        assertTrue(resInto.collided(), "Moving into obstacle at contact must be blocked");
        assertEquals("O", resInto.collidingNodeId());
        assertEquals(260.0, resInto.acceptedPosition().x(), EPSILON, "Node must remain at current contact position");
        assertEquals(200.0, resInto.acceptedPosition().y(), EPSILON);

        // Move obliquely into obstacle: (230, 210)
        GraphNodeMovePolicy.MoveResult resObliqueInto = GraphNodeMovePolicy.calculateMove(snapshot, "M", 230.0, 210.0);
        assertTrue(resObliqueInto.collided());
        assertEquals(260.0, resObliqueInto.acceptedPosition().x(), EPSILON);
        assertEquals(200.0, resObliqueInto.acceptedPosition().y(), EPSILON);
    }

    // =========================================================================
    // 6. Invalid and Non-Finite Inputs
    // =========================================================================

    @ParameterizedTest
    @CsvSource({
            "NaN, 200.0",
            "200.0, NaN",
            "Infinity, 200.0",
            "-Infinity, 200.0",
            "200.0, Infinity",
            "200.0, -Infinity"
    })
    @DisplayName("Non-finite coordinates retain current node position without moving or throwing")
    void testNonFiniteTargetCoordinates(double targetX, double targetY) {
        Map<String, GraphLayoutSnapshot.Point2D> positions = Map.of(
                "M", new GraphLayoutSnapshot.Point2D(200.0, 200.0)
        );
        GraphLayoutSnapshot snapshot = new GraphLayoutSnapshot(1L, 1000.0, 600.0, positions);

        GraphNodeMovePolicy.MoveResult res = GraphNodeMovePolicy.calculateMove(snapshot, "M", targetX, targetY);

        assertFalse(res.collided());
        assertFalse(res.clampedToBoundary());
        assertEquals(200.0, res.acceptedPosition().x(), EPSILON);
        assertEquals(200.0, res.acceptedPosition().y(), EPSILON);
    }

    @Test
    @DisplayName("Null snapshot or non-existent node throws clear IllegalArgumentException")
    void testNullOrMissingInputs() {
        GraphLayoutSnapshot snapshot = new GraphLayoutSnapshot(1L, 1000.0, 600.0, Map.of(
                "M", new GraphLayoutSnapshot.Point2D(100.0, 100.0)
        ));

        assertThrows(IllegalArgumentException.class, () ->
                GraphNodeMovePolicy.calculateMove(null, "M", 150.0, 150.0)
        );
        assertThrows(IllegalArgumentException.class, () ->
                GraphNodeMovePolicy.calculateMove(snapshot, "Unknown", 150.0, 150.0)
        );
        assertThrows(IllegalArgumentException.class, () ->
                GraphNodeMovePolicy.calculateMove(snapshot, null, 150.0, 150.0)
        );
    }

    // =========================================================================
    // 7. Fail-Fast Invariant Checks for Invalid Starting Snapshot
    // =========================================================================

    @Test
    @DisplayName("Fail-fast: moving node starting coincident with another node throws IllegalArgumentException")
    void testFailFastCoincidentCentersStart() {
        Map<String, GraphLayoutSnapshot.Point2D> positions = Map.of(
                "M", new GraphLayoutSnapshot.Point2D(200.0, 200.0),
                "O", new GraphLayoutSnapshot.Point2D(200.0, 200.0)
        );
        GraphLayoutSnapshot snapshot = new GraphLayoutSnapshot(1L, 1000.0, 600.0, positions);

        assertThrows(IllegalArgumentException.class, () ->
                GraphNodeMovePolicy.calculateMove(snapshot, "M", 300.0, 200.0)
        );
    }

    @Test
    @DisplayName("Fail-fast: moving node starting with slight penetration (dist < 60) throws IllegalArgumentException")
    void testFailFastSlightPenetrationStart() {
        // Obstacle at (200, 200). Moving node at (200, 259.5) -> dist = 59.5 < 60.0
        Map<String, GraphLayoutSnapshot.Point2D> positions = Map.of(
                "M", new GraphLayoutSnapshot.Point2D(200.0, 259.5),
                "O", new GraphLayoutSnapshot.Point2D(200.0, 200.0)
        );
        GraphLayoutSnapshot snapshot = new GraphLayoutSnapshot(1L, 1000.0, 600.0, positions);

        assertThrows(IllegalArgumentException.class, () ->
                GraphNodeMovePolicy.calculateMove(snapshot, "M", 200.0, 300.0)
        );
    }

    @ParameterizedTest
    @CsvSource({
            "-10.0, 200.0",   // Out-of-bounds left
            "1200.0, 200.0",  // Out-of-bounds right (W=1000, margin=30)
            "200.0, -10.0",   // Out-of-bounds top
            "200.0, 800.0"    // Out-of-bounds bottom (H=600, margin=30)
    })
    @DisplayName("Fail-fast: moving node starting out-of-bounds throws IllegalArgumentException")
    void testFailFastOutOfBoundsStart(double startX, double startY) {
        Map<String, GraphLayoutSnapshot.Point2D> positions = Map.of(
                "M", new GraphLayoutSnapshot.Point2D(startX, startY)
        );
        GraphLayoutSnapshot snapshot = new GraphLayoutSnapshot(1L, 1000.0, 600.0, positions);

        assertThrows(IllegalArgumentException.class, () ->
                GraphNodeMovePolicy.calculateMove(snapshot, "M", 200.0, 200.0)
        );
    }

    // =========================================================================
    // 8. Near-Tangent Trajectories & Revision Retention
    // =========================================================================

    @Test
    @DisplayName("Near-tangent trajectories: grazing just outside passes; grazing just inside stops at D >= 60.0")
    void testNearTangentTrajectories() {
        // Obstacle at (200, 200). Forbidden circle radius D = 60.0.
        // Exact horizontal tangent line is y = 260.0.
        Map<String, GraphLayoutSnapshot.Point2D> positions = Map.of(
                "M", new GraphLayoutSnapshot.Point2D(100.0, 260.001),
                "O", new GraphLayoutSnapshot.Point2D(200.0, 200.0)
        );
        GraphLayoutSnapshot snapshot = new GraphLayoutSnapshot(1L, 1000.0, 600.0, positions);

        // Grazing just outside (y = 260.001): closest distance is 60.001 > 60.0
        GraphNodeMovePolicy.MoveResult resOutside = GraphNodeMovePolicy.calculateMove(snapshot, "M", 300.0, 260.001);
        assertFalse(resOutside.collided(), "Near-tangent trajectory outside must not collide");
        assertEquals(300.0, resOutside.acceptedPosition().x(), EPSILON);
        assertEquals(260.001, resOutside.acceptedPosition().y(), EPSILON);

        // Grazing just inside (start at (100, 259.999), dist = sqrt(100^2 + 59.999^2) = 116.6 > 60)
        Map<String, GraphLayoutSnapshot.Point2D> posInside = Map.of(
                "M", new GraphLayoutSnapshot.Point2D(100.0, 259.999),
                "O", new GraphLayoutSnapshot.Point2D(200.0, 200.0)
        );
        GraphLayoutSnapshot snapInside = new GraphLayoutSnapshot(1L, 1000.0, 600.0, posInside);

        GraphNodeMovePolicy.MoveResult resInside = GraphNodeMovePolicy.calculateMove(snapInside, "M", 300.0, 259.999);
        assertTrue(resInside.collided(), "Near-tangent trajectory inside must collide");
        assertEquals("O", resInside.collidingNodeId());
        // Bounded bisection guarantees stopping distance is strictly >= 60.0 - EPSILON
        double actualDist = resInside.acceptedPosition().distance(snapInside.getPosition("O"));
        assertTrue(actualDist >= 60.0 - EPSILON, "Stopped distance must be >= 60.0 (was " + actualDist + ")");
        assertTrue(resInside.acceptedPosition().x() < 200.0, "Must stop before closest point at x=200");
    }

    @Test
    @DisplayName("applyMove without explicit newRevision retains existing data revision during drag")
    void testApplyMoveRetainsDataRevision() {
        Map<String, GraphLayoutSnapshot.Point2D> positions = Map.of(
                "M", new GraphLayoutSnapshot.Point2D(100.0, 100.0),
                "O", new GraphLayoutSnapshot.Point2D(300.0, 300.0)
        );
        GraphLayoutSnapshot snapshot = new GraphLayoutSnapshot(42L, 1000.0, 600.0, positions);

        // Dragging uses applyMove(snapshot, movingNodeId, targetX, targetY)
        GraphLayoutSnapshot updated = GraphNodeMovePolicy.applyMove(snapshot, "M", 150.0, 120.0);

        assertEquals(42L, updated.getRevision(), "Drag update must retain existing data revision");
        assertEquals(150.0, updated.getPosition("M").x(), EPSILON);
        assertEquals(120.0, updated.getPosition("M").y(), EPSILON);
    }
}
