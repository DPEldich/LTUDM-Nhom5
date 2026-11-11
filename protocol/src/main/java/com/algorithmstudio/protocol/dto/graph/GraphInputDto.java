package com.algorithmstudio.protocol.dto.graph;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Canonical wire input representation for all graph operations (GRAPH_VALIDATE, GRAPH_SOLVE, GRAPH_TRACE).
 */
public final class GraphInputDto implements Serializable {

    private final String algorithm;
    private final String mode;
    private final String source;
    private final String destination;
    private final List<String> nodes;
    private final List<GraphEdgeInputDto> edges;
    private final String runId;

    public GraphInputDto(
            String algorithm,
            String mode,
            String source,
            String destination,
            List<String> nodes,
            List<GraphEdgeInputDto> edges
    ) {
        this(algorithm, mode, source, destination, nodes, edges, null);
    }

    public GraphInputDto(
            String algorithm,
            String mode,
            String source,
            String destination,
            List<String> nodes,
            List<GraphEdgeInputDto> edges,
            String runId
    ) {
        this.algorithm = Objects.requireNonNull(algorithm, "algorithm không được null.");
        this.mode = Objects.requireNonNull(mode, "mode không được null.");
        this.source = Objects.requireNonNull(source, "source không được null.");
        this.destination = Objects.requireNonNull(destination, "destination không được null.");
        this.nodes = nodes != null ? Collections.unmodifiableList(new ArrayList<>(nodes)) : Collections.emptyList();
        this.edges = edges != null ? Collections.unmodifiableList(new ArrayList<>(edges)) : Collections.emptyList();
        this.runId = runId;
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

    public List<GraphEdgeInputDto> getEdges() {
        return edges;
    }

    public String getRunId() {
        return runId;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        GraphInputDto that = (GraphInputDto) o;
        return algorithm.equals(that.algorithm) && mode.equals(that.mode)
                && source.equals(that.source) && destination.equals(that.destination)
                && nodes.equals(that.nodes) && edges.equals(that.edges)
                && Objects.equals(runId, that.runId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(algorithm, mode, source, destination, nodes, edges, runId);
    }

    @Override
    public String toString() {
        return "GraphInputDto{algorithm='" + algorithm + "', mode='" + mode + "', source='" + source + "', destination='" + destination + "', nodes=" + nodes.size() + ", edges=" + edges.size() + ", runId='" + runId + "'}";
    }
}
