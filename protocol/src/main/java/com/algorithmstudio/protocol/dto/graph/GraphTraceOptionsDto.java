package com.algorithmstudio.protocol.dto.graph;

import java.io.Serializable;
import java.util.Objects;

/**
 * Execution bounds and budget configuration for graph simulation tracing.
 * Defaults match server ceilings: 40 vertices, 120 edges, 2,000 frames.
 */
public final class GraphTraceOptionsDto implements Serializable {

    public static final int DEFAULT_MAX_VERTICES = 40;
    public static final int DEFAULT_MAX_EDGES = 120;
    public static final int DEFAULT_MAX_FRAMES = 2000;

    private final int maxVertices;
    private final int maxEdges;
    private final int maxFrames;

    public GraphTraceOptionsDto() {
        this(DEFAULT_MAX_VERTICES, DEFAULT_MAX_EDGES, DEFAULT_MAX_FRAMES);
    }

    public GraphTraceOptionsDto(int maxVertices, int maxEdges, int maxFrames) {
        this.maxVertices = maxVertices > 0 ? maxVertices : DEFAULT_MAX_VERTICES;
        this.maxEdges = maxEdges > 0 ? maxEdges : DEFAULT_MAX_EDGES;
        this.maxFrames = maxFrames > 0 ? maxFrames : DEFAULT_MAX_FRAMES;
    }

    public static GraphTraceOptionsDto defaults() {
        return new GraphTraceOptionsDto(DEFAULT_MAX_VERTICES, DEFAULT_MAX_EDGES, DEFAULT_MAX_FRAMES);
    }

    public int getMaxVertices() {
        return maxVertices;
    }

    public int getMaxEdges() {
        return maxEdges;
    }

    public int getMaxFrames() {
        return maxFrames;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        GraphTraceOptionsDto that = (GraphTraceOptionsDto) o;
        return maxVertices == that.maxVertices && maxEdges == that.maxEdges && maxFrames == that.maxFrames;
    }

    @Override
    public int hashCode() {
        return Objects.hash(maxVertices, maxEdges, maxFrames);
    }

    @Override
    public String toString() {
        return "GraphTraceOptionsDto{maxVertices=" + maxVertices + ", maxEdges=" + maxEdges + ", maxFrames=" + maxFrames + '}';
    }
}
