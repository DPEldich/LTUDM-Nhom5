package com.algorithmstudio.service.graph;

import java.util.Objects;

/**
 * Immutable representation of a logical frontier entry.
 * Exactly one active best entry per queued vertex, without stale heap duplicates.
 * Natural ordering matches the engine's deterministic tie-breaking (priority -> vertexIndex -> vertex).
 */
public final class GraphFrontierItem implements Comparable<GraphFrontierItem> {
    private final String vertex;
    private final int vertexIndex;
    private final long priority; // distance for Dijkstra, f = g + h for A*
    private final long g;
    private final Long h; // null for Dijkstra
    private final Long f; // null for Dijkstra
    private final String parentVertex;
    private final Integer parentEdgeId;

    public GraphFrontierItem(
            String vertex,
            int vertexIndex,
            long priority,
            long g,
            Long h,
            Long f,
            String parentVertex,
            Integer parentEdgeId
    ) {
        this.vertex = Objects.requireNonNull(vertex, "vertex");
        this.vertexIndex = vertexIndex;
        this.priority = priority;
        this.g = g;
        this.h = h;
        this.f = f;
        this.parentVertex = parentVertex;
        this.parentEdgeId = parentEdgeId;
    }

    public String vertex() {
        return vertex;
    }

    public int vertexIndex() {
        return vertexIndex;
    }

    public long priority() {
        return priority;
    }

    public long g() {
        return g;
    }

    public Long h() {
        return h;
    }

    public Long f() {
        return f;
    }

    public String parentVertex() {
        return parentVertex;
    }

    public Integer parentEdgeId() {
        return parentEdgeId;
    }

    @Override
    public int compareTo(GraphFrontierItem o) {
        int cmp = Long.compare(this.priority, o.priority);
        if (cmp != 0) return cmp;
        cmp = Integer.compare(this.vertexIndex, o.vertexIndex);
        if (cmp != 0) return cmp;
        return this.vertex.compareTo(o.vertex);
    }

    public String formatPriority() {
        return priority == Long.MAX_VALUE ? "∞" : String.valueOf(priority);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        GraphFrontierItem that = (GraphFrontierItem) o;
        return vertexIndex == that.vertexIndex &&
                priority == that.priority &&
                g == that.g &&
                vertex.equals(that.vertex) &&
                Objects.equals(h, that.h) &&
                Objects.equals(f, that.f) &&
                Objects.equals(parentVertex, that.parentVertex) &&
                Objects.equals(parentEdgeId, that.parentEdgeId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(vertex, vertexIndex, priority, g, h, f, parentVertex, parentEdgeId);
    }

    @Override
    public String toString() {
        return "GraphFrontierItem{" +
                "vertex='" + vertex + '\'' +
                ", priority=" + formatPriority() +
                ", g=" + g +
                (h != null ? ", h=" + h + ", f=" + f : "") +
                '}';
    }
}
