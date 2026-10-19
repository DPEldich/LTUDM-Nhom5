package com.algorithmstudio.component;

import java.io.Serializable;
import java.util.*;

/**
 * Immutable, deep-copied layout snapshot representing logical node coordinates,
 * dimensions, and data revision for client-side graph rendering (MN-01).
 *
 * <p>Pure Java, completely independent of JavaFX.
 * Preserves exact logical dimensions and prevents accidental shared mutable state.
 */
public final class GraphLayoutSnapshot implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * Immutable 2D point representation for logical node coordinates.
     */
    public record Point2D(double x, double y) implements Serializable {
        private static final long serialVersionUID = 1L;

        public Point2D {
            if (!Double.isFinite(x) || !Double.isFinite(y)) {
                throw new IllegalArgumentException("Point coordinates must be finite: (" + x + ", " + y + ")");
            }
        }

        public double distance(Point2D other) {
            if (other == null) {
                return Double.NaN;
            }
            double dx = this.x - other.x;
            double dy = this.y - other.y;
            return Math.sqrt(dx * dx + dy * dy);
        }

        public double distance(double ox, double oy) {
            if (!Double.isFinite(ox) || !Double.isFinite(oy)) {
                return Double.NaN;
            }
            double dx = this.x - ox;
            double dy = this.y - oy;
            return Math.sqrt(dx * dx + dy * dy);
        }

        @Override
        public String toString() {
            return String.format(Locale.ROOT, "(%.2f, %.2f)", x, y);
        }
    }

    private final long revision;
    private final double logicalWidth;
    private final double logicalHeight;
    private final Map<String, Point2D> positions;

    /**
     * Constructs an immutable snapshot with deep copying of positions.
     *
     * @param revision      the data or layout revision counter
     * @param logicalWidth  the logical space width (must be positive and finite)
     * @param logicalHeight the logical space height (must be positive and finite)
     * @param positions     map of vertex names to coordinates (defensively copied)
     */
    public GraphLayoutSnapshot(
            long revision,
            double logicalWidth,
            double logicalHeight,
            Map<String, Point2D> positions
    ) {
        if (!Double.isFinite(logicalWidth) || logicalWidth <= 0.0) {
            throw new IllegalArgumentException("Logical width must be positive and finite: " + logicalWidth);
        }
        if (!Double.isFinite(logicalHeight) || logicalHeight <= 0.0) {
            throw new IllegalArgumentException("Logical height must be positive and finite: " + logicalHeight);
        }
        this.revision = revision;
        this.logicalWidth = logicalWidth;
        this.logicalHeight = logicalHeight;

        if (positions == null || positions.isEmpty()) {
            this.positions = Collections.emptyMap();
        } else {
            Map<String, Point2D> copy = new LinkedHashMap<>();
            for (Map.Entry<String, Point2D> entry : positions.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null) {
                    copy.put(entry.getKey(), new Point2D(entry.getValue().x(), entry.getValue().y()));
                }
            }
            this.positions = Collections.unmodifiableMap(copy);
        }
    }

    /**
     * Factory helper to create a snapshot from a raw coordinate map (e.g. from existing helpers).
     */
    public static GraphLayoutSnapshot fromArrayMap(
            long revision,
            double logicalWidth,
            double logicalHeight,
            Map<String, double[]> arrayMap
    ) {
        Map<String, Point2D> points = new LinkedHashMap<>();
        if (arrayMap != null) {
            for (Map.Entry<String, double[]> entry : arrayMap.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null && entry.getValue().length >= 2) {
                    double x = entry.getValue()[0];
                    double y = entry.getValue()[1];
                    if (Double.isFinite(x) && Double.isFinite(y)) {
                        points.put(entry.getKey(), new Point2D(x, y));
                    }
                }
            }
        }
        return new GraphLayoutSnapshot(revision, logicalWidth, logicalHeight, points);
    }

    /**
     * Factory helper to create an initial deterministic valid layout for a vertex list.
     */
    public static GraphLayoutSnapshot createInitial(List<String> nodes, long revision) {
        return GraphLayoutFactory.createInitialLayout(nodes, revision);
    }

    /**
     * Factory helper to create an initial deterministic valid layout for a vertex list
     * with customized base dimensions.
     */
    public static GraphLayoutSnapshot createInitial(
            List<String> nodes,
            double baseWidth,
            double baseHeight,
            long revision
    ) {
        return GraphLayoutFactory.createInitialLayout(nodes, baseWidth, baseHeight, revision);
    }

    public long getRevision() {
        return revision;
    }

    public double getLogicalWidth() {
        return logicalWidth;
    }

    public double getLogicalHeight() {
        return logicalHeight;
    }

    /**
     * Returns an unmodifiable view of all vertex positions.
     */
    public Map<String, Point2D> getPositions() {
        return positions;
    }

    /**
     * Returns the immutable Point2D position of the specified node, or null if absent.
     */
    public Point2D getPosition(String node) {
        if (node == null) {
            return null;
        }
        return positions.get(node);
    }

    /**
     * Returns a fresh double[2] array with the coordinates of the node, or null if absent.
     * Guaranteed to never expose or share mutable internal array instances.
     */
    public double[] getNodeCoordinates(String node) {
        Point2D pt = getPosition(node);
        if (pt == null) {
            return null;
        }
        return new double[]{pt.x(), pt.y()};
    }

    public boolean containsNode(String node) {
        return node != null && positions.containsKey(node);
    }

    public Set<String> getNodeNames() {
        return positions.keySet();
    }

    public int getNodeCount() {
        return positions.size();
    }

    /**
     * Converts to legacy Map&lt;String, double[]&gt; for backward compatibility with
     * GraphGeometryHelper, returning freshly allocated double arrays for each entry.
     */
    public Map<String, double[]> toLegacyPositions() {
        Map<String, double[]> result = new LinkedHashMap<>();
        for (Map.Entry<String, Point2D> entry : positions.entrySet()) {
            result.put(entry.getKey(), new double[]{entry.getValue().x(), entry.getValue().y()});
        }
        return result;
    }

    /**
     * Returns a new immutable snapshot with the specified node moved to (newX, newY).
     * If the node is not present or coordinates are non-finite, returns this instance unchanged.
     */
    public GraphLayoutSnapshot withMovedNode(String node, double newX, double newY, long newRevision) {
        if (node == null || !positions.containsKey(node) || !Double.isFinite(newX) || !Double.isFinite(newY)) {
            return this;
        }
        Map<String, Point2D> newPositions = new LinkedHashMap<>(positions);
        newPositions.put(node, new Point2D(newX, newY));
        return new GraphLayoutSnapshot(newRevision, logicalWidth, logicalHeight, newPositions);
    }

    /**
     * Returns a new immutable snapshot with the specified node moved to newPos.
     */
    public GraphLayoutSnapshot withMovedNode(String node, Point2D newPos, long newRevision) {
        if (newPos == null) {
            return this;
        }
        return withMovedNode(node, newPos.x(), newPos.y(), newRevision);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof GraphLayoutSnapshot that)) return false;
        return revision == that.revision &&
                Double.compare(that.logicalWidth, logicalWidth) == 0 &&
                Double.compare(that.logicalHeight, logicalHeight) == 0 &&
                Objects.equals(positions, that.positions);
    }

    @Override
    public int hashCode() {
        return Objects.hash(revision, logicalWidth, logicalHeight, positions);
    }

    @Override
    public String toString() {
        return "GraphLayoutSnapshot{" +
                "revision=" + revision +
                ", logicalWidth=" + logicalWidth +
                ", logicalHeight=" + logicalHeight +
                ", nodeCount=" + positions.size() +
                '}';
    }
}
