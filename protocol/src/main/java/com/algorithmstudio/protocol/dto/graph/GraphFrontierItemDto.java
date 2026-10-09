package com.algorithmstudio.protocol.dto.graph;

import java.io.Serializable;
import java.util.Objects;

/**
 * Priority queue frontier item in graph search (PROTOCOL_V1 §7.3 B).
 */
public final class GraphFrontierItemDto implements Serializable {

    private final String vertex;
    private final int vertexIndex;
    private final long priority;
    private final long g;
    private final Long h;
    private final Long f;
    private final String parentVertex;
    private final Integer parentEdgeId;

    public GraphFrontierItemDto(
            String vertex,
            int vertexIndex,
            long priority,
            long g,
            Long h,
            Long f,
            String parentVertex,
            Integer parentEdgeId
    ) {
        this.vertex = Objects.requireNonNull(vertex, "vertex không được null.");
        this.vertexIndex = vertexIndex;
        this.priority = priority;
        this.g = g;
        this.h = h;
        this.f = f;
        this.parentVertex = parentVertex;
        this.parentEdgeId = parentEdgeId;
    }

    public String getVertex() {
        return vertex;
    }

    public int getVertexIndex() {
        return vertexIndex;
    }

    public long getPriority() {
        return priority;
    }

    public long getG() {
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

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        GraphFrontierItemDto that = (GraphFrontierItemDto) o;
        return vertexIndex == that.vertexIndex && priority == that.priority && g == that.g
                && vertex.equals(that.vertex) && Objects.equals(h, that.h) && Objects.equals(f, that.f)
                && Objects.equals(parentVertex, that.parentVertex) && Objects.equals(parentEdgeId, that.parentEdgeId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(vertex, vertexIndex, priority, g, h, f, parentVertex, parentEdgeId);
    }

    @Override
    public String toString() {
        return "GraphFrontierItemDto{vertex='" + vertex + "', priority=" + priority + ", g=" + g + '}';
    }
}
