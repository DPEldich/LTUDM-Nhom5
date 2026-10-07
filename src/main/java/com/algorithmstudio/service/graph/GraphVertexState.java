package com.algorithmstudio.service.graph;

import java.util.Objects;

/**
 * Immutable snapshot of a single vertex's algorithmic status and distance values in a trace frame.
 */
public final class GraphVertexState {
    private final String vertex;
    private final GraphVertexStatus status;
    private final Long g; // null or Long.MAX_VALUE represents infinity
    private final Long h; // null if Dijkstra or unreachable
    private final Long f; // null if Dijkstra or unreachable
    private final String parentVertex;
    private final Integer parentEdgeId;
    private final boolean reachableToGoal;

    public GraphVertexState(
            String vertex,
            GraphVertexStatus status,
            Long g,
            Long h,
            Long f,
            String parentVertex,
            Integer parentEdgeId,
            boolean reachableToGoal
    ) {
        this.vertex = Objects.requireNonNull(vertex, "vertex");
        this.status = Objects.requireNonNull(status, "status");
        this.g = g;
        this.h = h;
        this.f = f;
        this.parentVertex = parentVertex;
        this.parentEdgeId = parentEdgeId;
        this.reachableToGoal = reachableToGoal;
    }

    public String vertex() {
        return vertex;
    }

    public GraphVertexStatus status() {
        return status;
    }

    public Long g() {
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

    public boolean reachableToGoal() {
        return reachableToGoal;
    }

    public boolean isInfiniteG() {
        return g == null || g == Long.MAX_VALUE;
    }

    public String formatG() {
        return isInfiniteG() ? "∞" : String.valueOf(g);
    }

    public String formatH() {
        if (!reachableToGoal) {
            return "Không tới đích";
        }
        return h == null ? "—" : String.valueOf(h);
    }

    public String formatF() {
        if (!reachableToGoal) {
            return "—";
        }
        return (f == null || f == Long.MAX_VALUE) ? "∞" : String.valueOf(f);
    }

    public String formatParent() {
        if (parentVertex == null) {
            return "—";
        }
        return parentEdgeId != null ? parentVertex + " (cạnh #" + parentEdgeId + ")" : parentVertex;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        GraphVertexState that = (GraphVertexState) o;
        return reachableToGoal == that.reachableToGoal &&
                vertex.equals(that.vertex) &&
                status == that.status &&
                Objects.equals(g, that.g) &&
                Objects.equals(h, that.h) &&
                Objects.equals(f, that.f) &&
                Objects.equals(parentVertex, that.parentVertex) &&
                Objects.equals(parentEdgeId, that.parentEdgeId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(vertex, status, g, h, f, parentVertex, parentEdgeId, reachableToGoal);
    }

    @Override
    public String toString() {
        return "GraphVertexState{" +
                "vertex='" + vertex + '\'' +
                ", status=" + status +
                ", g=" + formatG() +
                ", h=" + formatH() +
                ", f=" + formatF() +
                ", parent=" + formatParent() +
                '}';
    }
}
