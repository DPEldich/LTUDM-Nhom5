package com.algorithmstudio.service.graph;

/**
 * Visual and algorithmic lifecycle status of a vertex in shortest-path simulation.
 */
public enum GraphVertexStatus {
    UNVISITED("Chưa xét"),
    FRONTIER("Đang chờ"),
    CURRENT("Đang xét"),
    SETTLED("Đã xét"),
    UNREACHABLE_TO_GOAL("Không tới đích");

    private final String vietnameseLabel;

    GraphVertexStatus(String vietnameseLabel) {
        this.vietnameseLabel = vietnameseLabel;
    }

    public String getVietnameseLabel() {
        return vietnameseLabel;
    }
}
