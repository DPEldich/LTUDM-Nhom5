package com.algorithmstudio.service.graph;

import java.util.*;

/**
 * Immutable snapshot of a single simulation frame.
 * Holds complete state of all vertices, active deduplicated frontier,
 * current focus, decision reason, reconstructed path prefix, and Vietnamese explanation.
 */
public final class GraphTraceFrame {
    private final int frameIndex;
    private final GraphTraceFrameType type;
    private final String currentVertex;
    private final GraphEdge currentEdge;
    private final GraphEdgeDecision decision;
    private final Long candidateG;
    private final Long candidateF;
    private final Map<String, GraphVertexState> vertexStates;
    private final List<GraphFrontierItem> frontier;
    private final List<String> reconstructedPath;
    private final List<Integer> reconstructedEdgeIds;
    private final String explanation;
    private final Long totalCostSoFar;

    public GraphTraceFrame(
            int frameIndex,
            GraphTraceFrameType type,
            String currentVertex,
            GraphEdge currentEdge,
            GraphEdgeDecision decision,
            Long candidateG,
            Long candidateF,
            Map<String, GraphVertexState> vertexStates,
            List<GraphFrontierItem> frontier,
            List<String> reconstructedPath,
            List<Integer> reconstructedEdgeIds,
            String explanation,
            Long totalCostSoFar
    ) {
        this.frameIndex = frameIndex;
        this.type = Objects.requireNonNull(type, "type");
        this.currentVertex = currentVertex;
        this.currentEdge = currentEdge;
        this.decision = decision != null ? decision : GraphEdgeDecision.NONE;
        this.candidateG = candidateG;
        this.candidateF = candidateF;
        this.vertexStates = vertexStates != null
                ? Collections.unmodifiableMap(new LinkedHashMap<>(vertexStates))
                : Collections.emptyMap();
        this.frontier = frontier != null
                ? Collections.unmodifiableList(new ArrayList<>(frontier))
                : Collections.emptyList();
        this.reconstructedPath = reconstructedPath != null
                ? Collections.unmodifiableList(new ArrayList<>(reconstructedPath))
                : Collections.emptyList();
        this.reconstructedEdgeIds = reconstructedEdgeIds != null
                ? Collections.unmodifiableList(new ArrayList<>(reconstructedEdgeIds))
                : Collections.emptyList();
        this.explanation = explanation != null ? explanation : "";
        this.totalCostSoFar = totalCostSoFar;
    }

    public int frameIndex() {
        return frameIndex;
    }

    public GraphTraceFrameType type() {
        return type;
    }

    public String currentVertex() {
        return currentVertex;
    }

    public GraphEdge currentEdge() {
        return currentEdge;
    }

    public GraphEdgeDecision decision() {
        return decision;
    }

    public Long candidateG() {
        return candidateG;
    }

    public Long candidateF() {
        return candidateF;
    }

    public Map<String, GraphVertexState> vertexStates() {
        return vertexStates;
    }

    public GraphVertexState getVertexState(String vertex) {
        return vertexStates.get(vertex);
    }

    public List<GraphFrontierItem> frontier() {
        return frontier;
    }

    public List<String> reconstructedPath() {
        return reconstructedPath;
    }

    public List<Integer> reconstructedEdgeIds() {
        return reconstructedEdgeIds;
    }

    public String explanation() {
        return explanation;
    }

    public Long totalCostSoFar() {
        return totalCostSoFar;
    }

    public boolean isTerminal() {
        return type == GraphTraceFrameType.COMPLETE || type == GraphTraceFrameType.NO_PATH;
    }

    @Override
    public String toString() {
        return "GraphTraceFrame{" +
                "index=" + frameIndex +
                ", type=" + type +
                ", currVertex='" + currentVertex + '\'' +
                ", decision=" + decision +
                ", explanation='" + explanation + '\'' +
                '}';
    }
}
