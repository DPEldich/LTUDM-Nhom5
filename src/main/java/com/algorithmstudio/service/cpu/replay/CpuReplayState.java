package com.algorithmstudio.service.cpu.replay;

/**
 * Deterministic lifecycle states of a step-by-step CPU simulation replay session.
 */
public enum CpuReplayState {
    READY("Sẵn sàng"),
    PLAYING("Đang phát"),
    PAUSED("Tạm dừng"),
    FINISHED("Kết thúc");

    private final String vietnameseLabel;

    CpuReplayState(String vietnameseLabel) {
        this.vietnameseLabel = vietnameseLabel;
    }

    public String getVietnameseLabel() {
        return vietnameseLabel;
    }
}
