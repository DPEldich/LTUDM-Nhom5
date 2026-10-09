package com.algorithmstudio.service.graph;

/**
 * Explicit decision made when inspecting an edge in the shortest-path search loop.
 */
public enum GraphEdgeDecision {
    UPDATED("Cải thiện khoảng cách"),
    NOT_IMPROVED("Không cải thiện (lớn hơn chi phí hiện tại)"),
    TIE_REJECTED("Bằng chi phí (giữ nguyên để tránh chu trình)"),
    ALREADY_SETTLED("Đỉnh kề đã chốt (Đã xét)"),
    A_STAR_PRUNED("Cắt tỉa nhánh không tới đích (A*)"),
    SELF_LOOP("Cạnh khuyên (bỏ qua)"),
    NONE("Không có");

    private final String vietnameseLabel;

    GraphEdgeDecision(String vietnameseLabel) {
        this.vietnameseLabel = vietnameseLabel;
    }

    public String getVietnameseLabel() {
        return vietnameseLabel;
    }
}
