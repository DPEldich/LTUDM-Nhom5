package com.algorithmstudio.protocol.dto.graph;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Data payload returned by GRAPH_SOLVE operation.
 * Contains nodes, indexed edges, algorithm, mode, source, destination, status, path, pathEdgeIds, totalCost, and message.
 */
public final class GraphSolveResponseDto implements Serializable {

    private final String status;
    private final String algorithm;
    private final String mode;
    private final String source;
    private final String destination;
    private final List<String> nodes;
    private final List<GraphEdgeWireDto> edges;
    private final List<String> path;
    private final List<Integer> pathEdgeIds;
    private final long totalCost;
    private final Long heuristicMinWeight;
    private final String message;

    public GraphSolveResponseDto(
            String status,
            String algorithm,
            String mode,
            String source,
            String destination,
            List<String> nodes,
            List<GraphEdgeWireDto> edges,
            List<String> path,
            List<Integer> pathEdgeIds,
            long totalCost,
            Long heuristicMinWeight,
            String message
    ) {
        this.status = Objects.requireNonNull(status, "status không được null.");
        this.algorithm = Objects.requireNonNull(algorithm, "algorithm không được null.");
        this.mode = Objects.requireNonNull(mode, "mode không được null.");
        this.source = Objects.requireNonNull(source, "source không được null.");
        this.destination = Objects.requireNonNull(destination, "destination không được null.");
        this.nodes = nodes != null ? Collections.unmodifiableList(new ArrayList<>(nodes)) : Collections.emptyList();
        this.edges = edges != null ? Collections.unmodifiableList(new ArrayList<>(edges)) : Collections.emptyList();
        this.path = path != null ? Collections.unmodifiableList(new ArrayList<>(path)) : Collections.emptyList();
        this.pathEdgeIds = pathEdgeIds != null ? Collections.unmodifiableList(new ArrayList<>(pathEdgeIds)) : Collections.emptyList();
        this.totalCost = totalCost;
        this.heuristicMinWeight = heuristicMinWeight;
        this.message = message != null ? message : "";
    }

    public String getStatus() {
        return status;
    }

    public String getAlgorithm() {
        return algorithm;
    }

    public String getMode() {
        return mode;
    }

    public String getSource() {
        return source;
    }

    public String getDestination() {
        return destination;
    }

    public List<String> getNodes() {
        return nodes;
    }

    public List<GraphEdgeWireDto> getEdges() {
        return edges;
    }

    public List<String> getPath() {
        return path;
    }

    public List<Integer> getPathEdgeIds() {
        return pathEdgeIds;
    }

    public long getTotalCost() {
        return totalCost;
    }

    public Long getHeuristicMinWeight() {
        return heuristicMinWeight;
    }

    public String getMessage() {
        return message;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        GraphSolveResponseDto that = (GraphSolveResponseDto) o;
        return totalCost == that.totalCost && status.equals(that.status) && algorithm.equals(that.algorithm)
                && mode.equals(that.mode) && source.equals(that.source) && destination.equals(that.destination)
                && nodes.equals(that.nodes) && edges.equals(that.edges) && path.equals(that.path)
                && pathEdgeIds.equals(that.pathEdgeIds) && Objects.equals(heuristicMinWeight, that.heuristicMinWeight)
                && message.equals(that.message);
    }

    @Override
    public int hashCode() {
        return Objects.hash(status, algorithm, mode, source, destination, nodes, edges, path, pathEdgeIds, totalCost, heuristicMinWeight, message);
    }

    @Override
    public String toString() {
        return "GraphSolveResponseDto{status='" + status + "', algorithm='" + algorithm + "', totalCost=" + totalCost + ", path=" + path + '}';
    }
}
