package com.algorithmstudio.service.graph;

/**
 * Event type of a step-by-step simulation trace frame.
 */
public enum GraphTraceFrameType {
    INITIAL("Khởi tạo"),
    PREPARE_HEURISTIC("Chuẩn bị Heuristic (A*)"),
    START_SEARCH("Bắt đầu tìm kiếm"),
    SELECT_VERTEX("Chọn đỉnh"),
    INSPECT_EDGE("Xét cạnh"),
    FINISH_VERTEX("Hoàn tất đỉnh"),
    GOAL_REACHED("Đạt đỉnh đích"),
    RECONSTRUCT_PATH("Tái tạo đường đi"),
    COMPLETE("Hoàn tất"),
    NO_PATH("Không có đường đi");

    private final String vietnameseLabel;

    GraphTraceFrameType(String vietnameseLabel) {
        this.vietnameseLabel = vietnameseLabel;
    }

    public String getVietnameseLabel() {
        return vietnameseLabel;
    }
}
