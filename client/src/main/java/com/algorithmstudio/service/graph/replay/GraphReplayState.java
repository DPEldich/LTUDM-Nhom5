package com.algorithmstudio.service.graph.replay;

/**
 * Deterministic lifecycle states of a step-by-step graph simulation replay session.
 */
public enum GraphReplayState {
    READY("Sẵn sàng"),
    PLAYING("Đang phát"),
    PAUSED("Tạm dừng"),
    FINISHED("Kết thúc"),
    CLOSED("Đã đóng");

    private final String vietnameseLabel;

    GraphReplayState(String vietnameseLabel) {
        this.vietnameseLabel = vietnameseLabel;
    }

    public String getVietnameseLabel() {
        return vietnameseLabel;
    }
}
