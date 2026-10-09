package com.algorithmstudio.protocol.dto.graph;

import java.io.Serializable;
import java.util.Objects;

/**
 * Vertex state within a graph simulation frame (PROTOCOL_V1 §7.3 A).
 */
public final class GraphVertexStateDto implements Serializable {

    private final String vertex;
    private final String status;
    private final Long g;
    private final Long h;
    private final Long f;
    private final String parentVertex;
    private final Integer parentEdgeId;
    private final boolean reachableToGoal;

    public GraphVertexStateDto(
            String vertex,
            String status,
            Long g,
            Long h,
            Long f,
            String parentVertex,
            Integer parentEdgeId,
            boolean reachableToGoal
    ) {
        this.vertex = Objects.requireNonNull(vertex, "vertex không được null.");
        this.status = Objects.requireNonNull(status, "status không được null.");
        this.g = g;
        this.h = h;
        this.f = f;
        this.parentVertex = parentVertex;
        this.parentEdgeId = parentEdgeId;
        this.reachableToGoal = reachableToGoal;
    }

    public String getVertex() {
        return vertex;
    }

    public String getStatus() {
        return status;
    }

    public Long getG() {
        return g;
    }

    public Long getH() {
        return h;
    }

    public Long getF() {
        return f;
    }

    public String getParentVertex() {
        return parentVertex;
    }

    public Integer getParentEdgeId() {
        return parentEdgeId;
    }

    public boolean isReachableToGoal() {
        return reachableToGoal;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        GraphVertexStateDto that = (GraphVertexStateDto) o;
        return reachableToGoal == that.reachableToGoal && vertex.equals(that.vertex) && status.equals(that.status)
                && Objects.equals(g, that.g) && Objects.equals(h, that.h) && Objects.equals(f, that.f)
                && Objects.equals(parentVertex, that.parentVertex) && Objects.equals(parentEdgeId, that.parentEdgeId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(vertex, status, g, h, f, parentVertex, parentEdgeId, reachableToGoal);
    }

    @Override
    public String toString() {
        return "GraphVertexStateDto{vertex='" + vertex + "', status='" + status + "', g=" + g + ", f=" + f + '}';
    }
}
