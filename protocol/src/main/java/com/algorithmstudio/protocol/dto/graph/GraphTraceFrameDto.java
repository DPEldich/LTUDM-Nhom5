package com.algorithmstudio.protocol.dto.graph;

import java.io.Serializable;
import java.util.*;

/**
 * State snapshot of a single step/event in graph algorithm simulation (PROTOCOL_V1 §7.3 C).
 */
public final class GraphTraceFrameDto implements Serializable {

    private final int frameIndex;
    private final String type;
    private final String currentVertex;
    private final GraphEdgeWireDto currentEdge;
    private final String decision;
    private final Long candidateG;
    private final Long candidateF;
    private final Map<String, GraphVertexStateDto> vertexStates;
    private final List<GraphFrontierItemDto> frontier;
    private final List<String> reconstructedPath;
    private final List<Integer> reconstructedEdgeIds;
    private final String explanation;
    private final Long totalCostSoFar;

    public GraphTraceFrameDto(
            int frameIndex,
            String type,
            String currentVertex,
            GraphEdgeWireDto currentEdge,
            String decision,
            Long candidateG,
            Long candidateF,
            Map<String, GraphVertexStateDto> vertexStates,
            List<GraphFrontierItemDto> frontier,
            List<String> reconstructedPath,
            List<Integer> reconstructedEdgeIds,
            String explanation,
            Long totalCostSoFar
    ) {
        this.frameIndex = frameIndex;
        this.type = Objects.requireNonNull(type, "type không được null.");
        this.currentVertex = currentVertex;
        this.currentEdge = currentEdge;
        this.decision = Objects.requireNonNull(decision, "decision không được null.");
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

    public int getFrameIndex() {
        return frameIndex;
    }

    public String getType() {
        return type;
    }

    public String getCurrentVertex() {
        return currentVertex;
    }

    public GraphEdgeWireDto getCurrentEdge() {
        return currentEdge;
    }

    public String getDecision() {
        return decision;
    }

    public Long getCandidateG() {
        return candidateG;
    }

    public Long getCandidateF() {
        return candidateF;
    }

    public Map<String, GraphVertexStateDto> getVertexStates() {
        return vertexStates;
    }

    public List<GraphFrontierItemDto> getFrontier() {
        return frontier;
    }

    public List<String> getReconstructedPath() {
        return reconstructedPath;
    }

    public List<Integer> getReconstructedEdgeIds() {
        return reconstructedEdgeIds;
    }

    public String getExplanation() {
        return explanation;
    }

    public Long getTotalCostSoFar() {
        return totalCostSoFar;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        GraphTraceFrameDto that = (GraphTraceFrameDto) o;
        return frameIndex == that.frameIndex && type.equals(that.type) && decision.equals(that.decision)
                && Objects.equals(currentVertex, that.currentVertex) && Objects.equals(currentEdge, that.currentEdge)
                && Objects.equals(candidateG, that.candidateG) && Objects.equals(candidateF, that.candidateF)
                && vertexStates.equals(that.vertexStates) && frontier.equals(that.frontier)
                && reconstructedPath.equals(that.reconstructedPath) && reconstructedEdgeIds.equals(that.reconstructedEdgeIds)
                && explanation.equals(that.explanation) && Objects.equals(totalCostSoFar, that.totalCostSoFar);
    }

    @Override
    public int hashCode() {
        return Objects.hash(frameIndex, type, currentVertex, currentEdge, decision, candidateG, candidateF,
                vertexStates, frontier, reconstructedPath, reconstructedEdgeIds, explanation, totalCostSoFar);
    }

    @Override
    public String toString() {
        return "GraphTraceFrameDto{frameIndex=" + frameIndex + ", type='" + type + "', currentVertex='" + currentVertex + "'}";
    }
}
