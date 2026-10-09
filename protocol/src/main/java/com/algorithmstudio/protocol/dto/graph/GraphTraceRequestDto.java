package com.algorithmstudio.protocol.dto.graph;

import java.io.Serializable;
import java.util.List;
import java.util.Objects;

/**
 * Payload for GRAPH_TRACE operation (GraphInput plus optional GraphTraceOptions).
 */
public final class GraphTraceRequestDto implements Serializable {

    private final String algorithm;
    private final String mode;
    private final String source;
    private final String destination;
    private final List<String> nodes;
    private final List<GraphEdgeInputDto> edges;
    private final GraphTraceOptionsDto options;

    public GraphTraceRequestDto(GraphInputDto graphInput, GraphTraceOptionsDto options) {
        Objects.requireNonNull(graphInput, "graphInput không được null.");
        this.algorithm = graphInput.getAlgorithm();
        this.mode = graphInput.getMode();
        this.source = graphInput.getSource();
        this.destination = graphInput.getDestination();
        this.nodes = List.copyOf(graphInput.getNodes());
        this.edges = List.copyOf(graphInput.getEdges());
        this.options = options != null ? options : GraphTraceOptionsDto.defaults();
    }

    public GraphTraceRequestDto(
            String algorithm,
            String mode,
            String source,
            String destination,
            List<String> nodes,
            List<GraphEdgeInputDto> edges,
            GraphTraceOptionsDto options
    ) {
        this.algorithm = Objects.requireNonNull(algorithm, "algorithm không được null.");
        this.mode = Objects.requireNonNull(mode, "mode không được null.");
        this.source = Objects.requireNonNull(source, "source không được null.");
        this.destination = Objects.requireNonNull(destination, "destination không được null.");
        this.nodes = nodes != null ? List.copyOf(nodes) : List.of();
        this.edges = edges != null ? List.copyOf(edges) : List.of();
        this.options = options != null ? options : GraphTraceOptionsDto.defaults();
    }

    public GraphInputDto getGraphInput() {
        return new GraphInputDto(algorithm, mode, source, destination, nodes, edges);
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

    public GraphTraceOptionsDto getOptions() {
        return options;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        GraphTraceRequestDto that = (GraphTraceRequestDto) o;
        return Objects.equals(algorithm, that.algorithm) &&
                Objects.equals(mode, that.mode) &&
                Objects.equals(source, that.source) &&
                Objects.equals(destination, that.destination) &&
                Objects.equals(nodes, that.nodes) &&
                Objects.equals(edges, that.edges) &&
                Objects.equals(options, that.options);
    }

    @Override
    public int hashCode() {
        return Objects.hash(algorithm, mode, source, destination, nodes, edges, options);
    }

    @Override
    public String toString() {
        return "GraphTraceRequestDto{algorithm='" + algorithm + "', mode='" + mode + "', source='" + source +
                "', destination='" + destination + "', nodes=" + nodes + ", edges=" + edges + ", options=" + options + '}';
    }
}
