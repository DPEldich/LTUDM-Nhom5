package com.algorithmstudio.service.graph;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Immutable result of a graph shortest-path computation.
 */
public final class GraphSolveResult {
    private final GraphSolveStatus status;
    private final String algorithm;
    private final String mode;
    private final String source;
    private final String destination;
    private final List<String> nodes;
    private final List<GraphEdge> edges;
    private final List<String> path;
    private final List<Integer> pathEdgeIds;
    private final long totalCost;
    private final long heuristicMinWeight;
    private final String message;

    public GraphSolveResult(
            GraphSolveStatus status,
            String algorithm,
            String mode,
            String source,
            String destination,
            List<String> nodes,
            List<GraphEdge> edges,
            List<String> path,
            List<Integer> pathEdgeIds,
            long totalCost,
            long heuristicMinWeight,
            String message
    ) {
        this.status = Objects.requireNonNull(status, "status");
        this.algorithm = algorithm != null ? algorithm : "Dijkstra";
        this.mode = mode != null ? mode : "Undirected";
        this.source = source != null ? source : "";
        this.destination = destination != null ? destination : "";
        this.nodes = nodes != null ? Collections.unmodifiableList(new ArrayList<>(nodes)) : Collections.emptyList();
        this.edges = edges != null ? Collections.unmodifiableList(new ArrayList<>(edges)) : Collections.emptyList();
        this.path = path != null ? Collections.unmodifiableList(new ArrayList<>(path)) : Collections.emptyList();
        this.pathEdgeIds = pathEdgeIds != null ? Collections.unmodifiableList(new ArrayList<>(pathEdgeIds)) : Collections.emptyList();
        this.totalCost = totalCost;
        this.heuristicMinWeight = heuristicMinWeight;
        this.message = message != null ? message : "";
    }

    public GraphSolveStatus status() {
        return status;
    }

    public String algorithm() {
        return algorithm;
    }

    public String mode() {
        return mode;
    }

    public String source() {
        return source;
    }

    public String destination() {
        return destination;
    }

    public List<String> nodes() {
        return nodes;
    }

    public List<GraphEdge> edges() {
        return edges;
    }

    public List<String> path() {
        return path;
    }

    public List<Integer> pathEdgeIds() {
        return pathEdgeIds;
    }

    public long totalCost() {
        return totalCost;
    }

    public long heuristicMinWeight() {
        return heuristicMinWeight;
    }

    public String message() {
        return message;
    }

    public boolean isFound() {
        return status == GraphSolveStatus.FOUND;
    }

    /**
     * Converts total cost to int for response compatibility.
     * Returns -1 for NO_PATH.
     * Throws ArithmeticException if the optimal cost exceeds Integer.MAX_VALUE.
     */
    public int getIntTotalCost() {
        if (status == GraphSolveStatus.NO_PATH) {
            return -1;
        }
        if (totalCost > Integer.MAX_VALUE) {
            throw new ArithmeticException("Chi phí đường đi vượt phạm vi hỗ trợ (tối đa " + Integer.MAX_VALUE + ").");
        }
        return (int) totalCost;
    }

    public List<Object[]> edgesAsObjects() {
        List<Object[]> list = new ArrayList<>(edges.size());
        for (GraphEdge edge : edges) {
            list.add(edge.toObjectArray());
        }
        return list;
    }
}
