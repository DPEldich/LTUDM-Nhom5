package com.algorithmstudio.component;

import java.util.*;

/**
 * Factory for creating deterministic, valid initial layout snapshots for graph visualization (MN-01).
 *
 * <p>Key specifications:
 * <ul>
 *   <li>Delegates canonical 12 A-L demo layout directly to GraphGeometryHelper to preserve existing production visual layout.</li>
 *   <li>Normalizes logical dimensions before empty/single/canonical branches so that every nonempty layout is valid even for tiny inputs (e.g. 1x1, 50x50).</li>
 *   <li>Computes deterministic ellipse distribution for arbitrary vertex names.</li>
 *   <li>Automatically grows logical space for dense graphs so that all adjacent vertices satisfy
 *       the minimum center-to-center distance D = 60.0 and boundary margin >= 30.0.</li>
 *   <li>Pure Java, completely independent of JavaFX.</li>
 * </ul>
 */
public final class GraphLayoutFactory {

    public static final double DEFAULT_LOGICAL_WIDTH = 1180.0;
    public static final double DEFAULT_LOGICAL_HEIGHT = 580.0;
    public static final double DEFAULT_PAD_X = 55.0;
    public static final double DEFAULT_PAD_Y = 55.0;

    private GraphLayoutFactory() {}

    /**
     * Determines whether the given vertex list matches the canonical 12 demo set {A..L}.
     */
    public static boolean isCanonicalDemoSet(List<String> nodes) {
        return GraphGeometryHelper.isExactCanonicalDemo(nodes);
    }

    /**
     * Creates an initial deterministic valid layout snapshot using default logical dimensions (1180 x 580).
     */
    public static GraphLayoutSnapshot createInitialLayout(List<String> nodes, long revision) {
        return createInitialLayout(nodes, DEFAULT_LOGICAL_WIDTH, DEFAULT_LOGICAL_HEIGHT, revision);
    }

    /**
     * Creates an initial deterministic valid layout snapshot using customized base dimensions.
     * Automatically normalizes dimensions for small inputs and grows logical space for dense graphs.
     */
    public static GraphLayoutSnapshot createInitialLayout(
            List<String> nodes,
            double baseWidth,
            double baseHeight,
            long revision
    ) {
        double rawW = (Double.isFinite(baseWidth) && baseWidth > 0.0) ? baseWidth : DEFAULT_LOGICAL_WIDTH;
        double rawH = (Double.isFinite(baseHeight) && baseHeight > 0.0) ? baseHeight : DEFAULT_LOGICAL_HEIGHT;

        // Normalize logical dimensions before empty/single/canonical branches:
        // Must meet or exceed reference dimensions (1180 x 580) so that boundary margins (>= 30)
        // and node spacing (D >= 60) are guaranteed to be valid for small positive inputs (e.g. 1x1, 50x50).
        double scale = 1.0;
        if (rawW < DEFAULT_LOGICAL_WIDTH || rawH < DEFAULT_LOGICAL_HEIGHT) {
            scale = Math.max(DEFAULT_LOGICAL_WIDTH / rawW, DEFAULT_LOGICAL_HEIGHT / rawH);
        }
        double bw = rawW * scale;
        double bh = rawH * scale;

        if (nodes == null || nodes.isEmpty()) {
            return new GraphLayoutSnapshot(revision, bw, bh, Collections.emptyMap());
        }

        // Deduplicate non-blank vertex names preserving order
        List<String> uniqueNodes = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (String node : nodes) {
            if (node != null && !node.isBlank() && seen.add(node)) {
                uniqueNodes.add(node);
            }
        }

        if (uniqueNodes.isEmpty()) {
            return new GraphLayoutSnapshot(revision, bw, bh, Collections.emptyMap());
        }

        if (uniqueNodes.size() == 1) {
            Map<String, GraphLayoutSnapshot.Point2D> singlePos = new LinkedHashMap<>();
            singlePos.put(uniqueNodes.get(0), new GraphLayoutSnapshot.Point2D(bw / 2.0, bh / 2.0));
            return new GraphLayoutSnapshot(revision, bw, bh, singlePos);
        }

        // Case 1: Exact canonical 12 A-L demo set (delegate directly to GraphGeometryHelper)
        if (GraphGeometryHelper.isExactCanonicalDemo(uniqueNodes)) {
            Map<String, double[]> helperPositions = GraphGeometryHelper.computeNodePositions(uniqueNodes, bw, bh);
            Map<String, GraphLayoutSnapshot.Point2D> positions = new LinkedHashMap<>();
            for (Map.Entry<String, double[]> entry : helperPositions.entrySet()) {
                positions.put(entry.getKey(), new GraphLayoutSnapshot.Point2D(entry.getValue()[0], entry.getValue()[1]));
            }
            return new GraphLayoutSnapshot(revision, bw, bh, positions);
        }

        // Case 2: Generic ellipse distribution with auto-growth for dense graphs
        int total = uniqueNodes.size();
        double w = bw;
        double h = bh;

        double padX = DEFAULT_PAD_X;
        double padY = DEFAULT_PAD_Y;
        double rx0 = Math.max(80.0, (w - 2.0 * padX) / 2.0);
        double ry0 = Math.max(70.0, (h - 2.0 * padY) / 2.0);

        // Find the minimum distance between adjacent nodes on the base ellipse
        double minAdjacentDist = Double.POSITIVE_INFINITY;
        for (int i = 0; i < total; i++) {
            double angle1 = (2.0 * Math.PI * i / total) - (Math.PI / 2.0);
            double angle2 = (2.0 * Math.PI * ((i + 1) % total) / total) - (Math.PI / 2.0);
            double dx = rx0 * (Math.cos(angle2) - Math.cos(angle1));
            double dy = ry0 * (Math.sin(angle2) - Math.sin(angle1));
            double dist = Math.hypot(dx, dy);
            if (dist < minAdjacentDist) {
                minAdjacentDist = dist;
            }
        }

        // If dense graph exceeds capacity of base ellipse (adjacent dist < D = 60), grow logical space proportionally
        double requiredMinDistance = GraphNodeMovePolicy.MIN_DISTANCE;
        double growthScale = 1.0;
        if (minAdjacentDist < requiredMinDistance) {
            growthScale = Math.max(1.0, (requiredMinDistance + 0.50) / minAdjacentDist);
        }

        double logicalWidth = w * growthScale;
        double logicalHeight = h * growthScale;
        double rx = rx0 * growthScale;
        double ry = ry0 * growthScale;
        double cx = logicalWidth / 2.0;
        double cy = logicalHeight / 2.0;

        Map<String, GraphLayoutSnapshot.Point2D> positions = new LinkedHashMap<>();
        for (int i = 0; i < total; i++) {
            String node = uniqueNodes.get(i);
            double angle = (2.0 * Math.PI * i / total) - (Math.PI / 2.0);
            double x = cx + rx * Math.cos(angle);
            double y = cy + ry * Math.sin(angle);
            positions.put(node, new GraphLayoutSnapshot.Point2D(x, y));
        }

        return new GraphLayoutSnapshot(revision, logicalWidth, logicalHeight, positions);
    }

    /**
     * Validates whether all nodes in the snapshot satisfy boundary margins and minimum pairwise distance.
     */
    public static boolean isLayoutValid(
            GraphLayoutSnapshot snapshot,
            double minDistance,
            double boundaryMargin
    ) {
        if (snapshot == null) {
            return false;
        }
        double eps = GraphNodeMovePolicy.EPSILON;
        double w = snapshot.getLogicalWidth();
        double h = snapshot.getLogicalHeight();
        Map<String, GraphLayoutSnapshot.Point2D> positions = snapshot.getPositions();

        List<Map.Entry<String, GraphLayoutSnapshot.Point2D>> entries = new ArrayList<>(positions.entrySet());
        for (int i = 0; i < entries.size(); i++) {
            GraphLayoutSnapshot.Point2D p1 = entries.get(i).getValue();

            // Check boundary bounds
            if (p1.x() < boundaryMargin - eps || p1.x() > w - boundaryMargin + eps ||
                    p1.y() < boundaryMargin - eps || p1.y() > h - boundaryMargin + eps) {
                return false;
            }

            // Check pairwise distances
            for (int j = i + 1; j < entries.size(); j++) {
                GraphLayoutSnapshot.Point2D p2 = entries.get(j).getValue();
                if (p1.distance(p2) < minDistance - eps) {
                    return false;
                }
            }
        }
        return true;
    }
}
