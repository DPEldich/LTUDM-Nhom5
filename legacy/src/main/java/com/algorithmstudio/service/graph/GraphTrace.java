package com.algorithmstudio.service.graph;

import java.util.*;

/**
 * Immutable trace containing all recorded simulation frames and the corresponding solve result.
 */
public final class GraphTrace {
    private final GraphSolveResult solveResult;
    private final List<GraphTraceFrame> frames;
    private final GraphTraceOptions options;

    public GraphTrace(GraphSolveResult solveResult, List<GraphTraceFrame> frames, GraphTraceOptions options) {
        this.solveResult = Objects.requireNonNull(solveResult, "solveResult");
        this.frames = frames != null ? Collections.unmodifiableList(new ArrayList<>(frames)) : Collections.emptyList();
        this.options = options != null ? options : GraphTraceOptions.defaults();
    }

    public GraphSolveResult solveResult() {
        return solveResult;
    }

    public List<GraphTraceFrame> frames() {
        return frames;
    }

    public GraphTraceOptions options() {
        return options;
    }

    public int getFrameCount() {
        return frames.size();
    }

    public GraphTraceFrame getFrame(int index) {
        if (index < 0 || index >= frames.size()) {
            throw new IndexOutOfBoundsException("Chỉ số frame không hợp lệ: " + index + " (tổng số: " + frames.size() + ").");
        }
        return frames.get(index);
    }

    public GraphTraceFrame getFirstFrame() {
        return frames.isEmpty() ? null : frames.get(0);
    }

    public GraphTraceFrame getLastFrame() {
        return frames.isEmpty() ? null : frames.get(frames.size() - 1);
    }

    public GraphSolveStatus status() {
        return solveResult.status();
    }

    public String algorithm() {
        return solveResult.algorithm();
    }

    public String mode() {
        return solveResult.mode();
    }

    public String source() {
        return solveResult.source();
    }

    public String destination() {
        return solveResult.destination();
    }

    public List<String> nodes() {
        return solveResult.nodes();
    }

    public List<GraphEdge> edges() {
        return solveResult.edges();
    }

    public List<String> path() {
        return solveResult.path();
    }

    public List<Integer> pathEdgeIds() {
        return solveResult.pathEdgeIds();
    }

    public long totalCost() {
        return solveResult.totalCost();
    }

    /**
     * Converts total cost to int, or throws ArithmeticException if total cost exceeds Integer.MAX_VALUE.
     * Rejects int cost overflow exactly like Run/GraphSolveResult does.
     */
    public int getIntTotalCost() {
        return solveResult.getIntTotalCost();
    }
}
