package com.algorithmstudio.service.graph;

/**
 * Configuration and guardrail limits for simulation trace generation.
 * Default limits: 40 vertices, 120 input edges, 2000 frames.
 */
public final class GraphTraceOptions {
    public static final int DEFAULT_MAX_VERTICES = 40;
    public static final int DEFAULT_MAX_EDGES = 120;
    public static final int DEFAULT_MAX_FRAMES = 2000;

    private final int maxVertices;
    private final int maxEdges;
    private final int maxFrames;

    public GraphTraceOptions(int maxVertices, int maxEdges, int maxFrames) {
        if (maxVertices <= 0) {
            throw new IllegalArgumentException("maxVertices phải > 0 (nhận " + maxVertices + ").");
        }
        if (maxEdges <= 0) {
            throw new IllegalArgumentException("maxEdges phải > 0 (nhận " + maxEdges + ").");
        }
        if (maxFrames <= 0) {
            throw new IllegalArgumentException("maxFrames phải > 0 (nhận " + maxFrames + ").");
        }
        this.maxVertices = maxVertices;
        this.maxEdges = maxEdges;
        this.maxFrames = maxFrames;
    }

    public static GraphTraceOptions defaults() {
        return new GraphTraceOptions(DEFAULT_MAX_VERTICES, DEFAULT_MAX_EDGES, DEFAULT_MAX_FRAMES);
    }

    public int maxVertices() {
        return maxVertices;
    }

    public int maxEdges() {
        return maxEdges;
    }

    public int maxFrames() {
        return maxFrames;
    }

    @Override
    public String toString() {
        return "GraphTraceOptions{maxVertices=" + maxVertices + ", maxEdges=" + maxEdges + ", maxFrames=" + maxFrames + '}';
    }
}
