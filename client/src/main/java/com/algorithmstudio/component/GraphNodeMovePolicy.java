package com.algorithmstudio.component;

import java.util.*;

/**
 * Pure Java movement and collision policy for interactive graph vertex dragging (MN-01).
 *
 * <p>Key specifications:
 * <ul>
 *   <li>Node radius R = 22.0, minimum gap G = 16.0, minimum center-to-center distance D = 60.0.</li>
 *   <li>Boundary margin includes node radius, stroke, and boundary padding 8.0 (default margin = 30.0).</li>
 *   <li>Continuous swept segment collision detection prevents tunneling during fast drags.</li>
 *   <li>Stops at earliest valid collision along the path and does not move any other nodes.</li>
 *   <li>Permits tangential and separating movements when nodes are in contact (distance == D).</li>
 *   <li>Intentional handling of non-finite (NaN, +/-Infinity) and invalid inputs without crashing.</li>
 *   <li>Pure Java, completely independent of JavaFX.</li>
 * </ul>
 */
public final class GraphNodeMovePolicy {

    public static final double NODE_RADIUS = 22.0;
    public static final double NODE_GAP = 16.0;
    public static final double MIN_DISTANCE = 60.0; // 2 * NODE_RADIUS + NODE_GAP
    public static final double BOUNDARY_PADDING = 8.0;
    public static final double DEFAULT_STROKE_WIDTH = 0.0;
    public static final double DEFAULT_BOUNDARY_MARGIN = NODE_RADIUS + DEFAULT_STROKE_WIDTH + BOUNDARY_PADDING; // 30.0

    /**
     * Epsilon tolerance for floating-point distance and root comparisons.
     */
    public static final double EPSILON = 1e-9;

    private GraphNodeMovePolicy() {}

    /**
     * Result of a movement evaluation containing the requested and accepted positions,
     * collision status, colliding obstacle ID, and boundary clamp status.
     */
    public record MoveResult(
            double requestedX,
            double requestedY,
            GraphLayoutSnapshot.Point2D acceptedPosition,
            boolean collided,
            String collidingNodeId,
            boolean clampedToBoundary
    ) {
        /**
         * Returns requested position as Point2D if coordinates are finite, or null otherwise.
         */
        public GraphLayoutSnapshot.Point2D requestedPosition() {
            if (Double.isFinite(requestedX) && Double.isFinite(requestedY)) {
                return new GraphLayoutSnapshot.Point2D(requestedX, requestedY);
            }
            return null;
        }
    }

    /**
     * Computes the boundary margin from radius, stroke width, and padding.
     */
    public static double computeBoundaryMargin(double radius, double strokeWidth, double padding) {
        double r = (Double.isFinite(radius) && radius >= 0.0) ? radius : NODE_RADIUS;
        double s = (Double.isFinite(strokeWidth) && strokeWidth >= 0.0) ? strokeWidth : DEFAULT_STROKE_WIDTH;
        double p = (Double.isFinite(padding) && padding >= 0.0) ? padding : BOUNDARY_PADDING;
        return r + s + p;
    }

    /**
     * Clamps coordinates to the boundary bounding box [margin, width - margin] x [margin, height - margin].
     */
    public static GraphLayoutSnapshot.Point2D clampToBounds(
            double x,
            double y,
            double width,
            double height,
            double boundaryMargin
    ) {
        double w = (Double.isFinite(width) && width > 0.0) ? width : GraphLayoutFactory.DEFAULT_LOGICAL_WIDTH;
        double h = (Double.isFinite(height) && height > 0.0) ? height : GraphLayoutFactory.DEFAULT_LOGICAL_HEIGHT;
        double margin = (Double.isFinite(boundaryMargin) && boundaryMargin >= 0.0) ? boundaryMargin : DEFAULT_BOUNDARY_MARGIN;

        double minX = margin;
        double maxX = Math.max(margin, w - margin);
        double minY = margin;
        double maxY = Math.max(margin, h - margin);

        if (w < 2.0 * margin) {
            minX = maxX = w / 2.0;
        }
        if (h < 2.0 * margin) {
            minY = maxY = h / 2.0;
        }

        double safeX = Double.isFinite(x) ? x : (minX + maxX) / 2.0;
        double safeY = Double.isFinite(y) ? y : (minY + maxY) / 2.0;

        double clampedX = Math.max(minX, Math.min(maxX, safeX));
        double clampedY = Math.max(minY, Math.min(maxY, safeY));

        return new GraphLayoutSnapshot.Point2D(clampedX, clampedY);
    }

    /**
     * Clamps coordinates to the default boundary bounding box using DEFAULT_BOUNDARY_MARGIN.
     */
    public static GraphLayoutSnapshot.Point2D clampToBounds(double x, double y, double width, double height) {
        return clampToBounds(x, y, width, height, DEFAULT_BOUNDARY_MARGIN);
    }

    /**
     * Checks if a position is valid (inside boundary margins and at least minDistance from all other nodes).
     */
    public static boolean isValidPosition(
            double x,
            double y,
            String movingNodeId,
            Map<String, GraphLayoutSnapshot.Point2D> otherNodes,
            double width,
            double height,
            double boundaryMargin,
            double minDistance
    ) {
        if (!Double.isFinite(x) || !Double.isFinite(y)) {
            return false;
        }
        double w = (Double.isFinite(width) && width > 0.0) ? width : GraphLayoutFactory.DEFAULT_LOGICAL_WIDTH;
        double h = (Double.isFinite(height) && height > 0.0) ? height : GraphLayoutFactory.DEFAULT_LOGICAL_HEIGHT;
        double margin = (Double.isFinite(boundaryMargin) && boundaryMargin >= 0.0) ? boundaryMargin : DEFAULT_BOUNDARY_MARGIN;
        double minDist = (Double.isFinite(minDistance) && minDistance >= 0.0) ? minDistance : MIN_DISTANCE;

        // Boundary check with epsilon
        if (x < margin - EPSILON || x > w - margin + EPSILON ||
                y < margin - EPSILON || y > h - margin + EPSILON) {
            return false;
        }

        if (otherNodes != null) {
            for (Map.Entry<String, GraphLayoutSnapshot.Point2D> entry : otherNodes.entrySet()) {
                if (entry.getKey() != null && entry.getKey().equals(movingNodeId)) {
                    continue;
                }
                GraphLayoutSnapshot.Point2D pos = entry.getValue();
                if (pos != null) {
                    double dist = pos.distance(x, y);
                    if (dist < minDist - EPSILON) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    /**
     * Checks if a position is valid using default margin and min distance.
     */
    public static boolean isValidPosition(
            double x,
            double y,
            String movingNodeId,
            Map<String, GraphLayoutSnapshot.Point2D> otherNodes,
            double width,
            double height
    ) {
        return isValidPosition(x, y, movingNodeId, otherNodes, width, height, DEFAULT_BOUNDARY_MARGIN, MIN_DISTANCE);
    }

    /**
     * Evaluates a proposed movement of movingNodeId to (targetX, targetY) against boundaries
     * and swept obstacles using default margin and min distance.
     */
    public static MoveResult calculateMove(
            GraphLayoutSnapshot snapshot,
            String movingNodeId,
            double targetX,
            double targetY
    ) {
        return calculateMove(snapshot, movingNodeId, targetX, targetY, DEFAULT_BOUNDARY_MARGIN, MIN_DISTANCE);
    }

    /**
     * Evaluates a proposed movement with custom boundary margin and min distance.
     */
    public static MoveResult calculateMove(
            GraphLayoutSnapshot snapshot,
            String movingNodeId,
            double targetX,
            double targetY,
            double boundaryMargin,
            double minDistance
    ) {
        if (snapshot == null) {
            throw new IllegalArgumentException("Snapshot must not be null");
        }
        if (movingNodeId == null || !snapshot.containsNode(movingNodeId)) {
            throw new IllegalArgumentException("Moving node '" + movingNodeId + "' does not exist in snapshot");
        }

        GraphLayoutSnapshot.Point2D start = snapshot.getPosition(movingNodeId);
        double margin = (Double.isFinite(boundaryMargin) && boundaryMargin >= 0.0) ? boundaryMargin : DEFAULT_BOUNDARY_MARGIN;
        double dMin = (Double.isFinite(minDistance) && minDistance >= 0.0) ? minDistance : MIN_DISTANCE;
        double w = snapshot.getLogicalWidth();
        double h = snapshot.getLogicalHeight();

        // Fail-fast validation of starting snapshot invariants:
        // Moving node must be inside boundary bounds and not overlapping any obstacle.
        if (start.x() < margin - EPSILON || start.x() > w - margin + EPSILON ||
                start.y() < margin - EPSILON || start.y() > h - margin + EPSILON) {
            throw new IllegalArgumentException("Moving node '" + movingNodeId + "' starts out of bounds: " + start +
                    " in bounds [" + margin + ", " + (w - margin) + "] x [" + margin + ", " + (h - margin) + "]");
        }

        for (Map.Entry<String, GraphLayoutSnapshot.Point2D> entry : snapshot.getPositions().entrySet()) {
            String otherId = entry.getKey();
            if (otherId.equals(movingNodeId)) {
                continue;
            }
            double distStart = start.distance(entry.getValue());
            if (distStart < dMin - EPSILON) {
                throw new IllegalArgumentException("Moving node '" + movingNodeId + "' starts overlapping node '" +
                        otherId + "' (dist=" + distStart + " < required D=" + dMin + ")");
            }
        }

        // 1. Intentional handling of non-finite inputs: retain current position without moving
        if (!Double.isFinite(targetX) || !Double.isFinite(targetY)) {
            return new MoveResult(targetX, targetY, start, false, null, false);
        }

        // 2. Clamp candidate target to boundary bounding box
        GraphLayoutSnapshot.Point2D clampedTarget = clampToBounds(targetX, targetY, w, h, margin);
        boolean clampedToBoundary = Math.abs(clampedTarget.x() - targetX) > EPSILON ||
                Math.abs(clampedTarget.y() - targetY) > EPSILON;

        // 3. Movement displacement vector V = clampedTarget - start
        double vx = clampedTarget.x() - start.x();
        double vy = clampedTarget.y() - start.y();
        double vSquared = vx * vx + vy * vy;

        if (vSquared < 1e-18) {
            // No movement requested (or already at clamped target)
            return new MoveResult(targetX, targetY, start, false, null, clampedToBoundary);
        }

        // 4. Continuous swept segment collision detection against all other nodes
        double tAllowed = 1.0;
        String hitNodeId = null;
        boolean collided = false;

        for (Map.Entry<String, GraphLayoutSnapshot.Point2D> entry : snapshot.getPositions().entrySet()) {
            String otherId = entry.getKey();
            if (otherId.equals(movingNodeId)) {
                continue;
            }

            GraphLayoutSnapshot.Point2D obstacle = entry.getValue();
            double deltaX = start.x() - obstacle.x();
            double deltaY = start.y() - obstacle.y();
            double distStart = Math.hypot(deltaX, deltaY);

            // Dot product (Delta . V) relates to movement direction relative to obstacle
            double dotDeltaV = deltaX * vx + deltaY * vy;
            double b = 2.0 * dotDeltaV;
            double c = (deltaX * deltaX + deltaY * deltaY) - (dMin * dMin);

            // Check if starting at or inside the contact threshold
            if (distStart <= dMin + EPSILON) {
                if (dotDeltaV < -EPSILON) {
                    // Moving towards/into the obstacle: immediately blocked at t = 0
                    tAllowed = 0.0;
                    hitNodeId = otherId;
                    collided = true;
                    break;
                }
                // If dotDeltaV >= -EPSILON: moving away (separating) or along tangent.
                // Tangent/separating movement increases distance: distance(t) >= dMin.
                // This obstacle does not block movement.
                continue;
            }

            // Starting strictly outside: distStart > dMin + EPSILON (so c > 0)
            double discriminant = b * b - 4.0 * vSquared * c;
            if (discriminant <= 0.0) {
                // Ray does not intersect the forbidden circle (or is tangent): no collision
                continue;
            }

            if (b >= 0.0) {
                // Obstacle is behind the direction of travel (both roots <= 0): no collision
                continue;
            }

            // Entry root into the forbidden circle
            double sqrtDisc = Math.sqrt(discriminant);
            double t1 = (-b - sqrtDisc) / (2.0 * vSquared);

            if (t1 < tAllowed && t1 < 1.0 - EPSILON) {
                tAllowed = Math.max(0.0, t1);
                hitNodeId = otherId;
                collided = true;
            }
        }

        // 5. Determine accepted position
        GraphLayoutSnapshot.Point2D accepted;
        if (collided) {
            double acceptedX = start.x() + tAllowed * vx;
            double acceptedY = start.y() + tAllowed * vy;

            // Robust bounded bisection backoff: at most 32 steps guarantees sub-nanometer precision
            if (hitNodeId != null) {
                GraphLayoutSnapshot.Point2D obstacle = snapshot.getPosition(hitNodeId);
                if (obstacle != null) {
                    double dist = Math.hypot(acceptedX - obstacle.x(), acceptedY - obstacle.y());
                    if (dist < dMin) {
                        double tLow = 0.0;
                        double tHigh = tAllowed;
                        for (int step = 0; step < 32 && (tHigh - tLow) > 1e-15; step++) {
                            double tMid = (tLow + tHigh) * 0.5;
                            double mx = start.x() + tMid * vx;
                            double my = start.y() + tMid * vy;
                            double mDist = Math.hypot(mx - obstacle.x(), my - obstacle.y());
                            if (mDist >= dMin) {
                                tLow = tMid; // Valid safe point
                            } else {
                                tHigh = tMid; // Inside obstacle
                            }
                        }
                        tAllowed = tLow;
                        acceptedX = start.x() + tAllowed * vx;
                        acceptedY = start.y() + tAllowed * vy;

                        // Final validity check: if still below dMin - EPSILON, safely fallback to start
                        dist = Math.hypot(acceptedX - obstacle.x(), acceptedY - obstacle.y());
                        if (dist < dMin - EPSILON) {
                            tAllowed = 0.0;
                            acceptedX = start.x();
                            acceptedY = start.y();
                        }
                    }
                }
            }

            // Boundary safeguard
            accepted = clampToBounds(acceptedX, acceptedY, w, h, margin);
        } else {
            accepted = clampedTarget;
        }

        return new MoveResult(targetX, targetY, accepted, collided, hitNodeId, clampedToBoundary);
    }

    /**
     * Applies a proposed move retaining the existing data revision counter.
     * Dragging must not implicitly alter data identity.
     */
    public static GraphLayoutSnapshot applyMove(
            GraphLayoutSnapshot snapshot,
            String movingNodeId,
            double targetX,
            double targetY
    ) {
        if (snapshot == null) {
            throw new IllegalArgumentException("Snapshot must not be null");
        }
        return applyMove(snapshot, movingNodeId, targetX, targetY, snapshot.getRevision());
    }

    /**
     * Applies a proposed move to the snapshot and returns a new immutable snapshot with the node moved
     * to the accepted position and an explicit new revision counter.
     */
    public static GraphLayoutSnapshot applyMove(
            GraphLayoutSnapshot snapshot,
            String movingNodeId,
            double targetX,
            double targetY,
            long newRevision
    ) {
        return applyMove(snapshot, movingNodeId, targetX, targetY, newRevision, DEFAULT_BOUNDARY_MARGIN, MIN_DISTANCE);
    }

    /**
     * Applies a proposed move with customized boundary margin and min distance.
     */
    public static GraphLayoutSnapshot applyMove(
            GraphLayoutSnapshot snapshot,
            String movingNodeId,
            double targetX,
            double targetY,
            long newRevision,
            double boundaryMargin,
            double minDistance
    ) {
        MoveResult result = calculateMove(snapshot, movingNodeId, targetX, targetY, boundaryMargin, minDistance);
        return snapshot.withMovedNode(movingNodeId, result.acceptedPosition(), newRevision);
    }
}
