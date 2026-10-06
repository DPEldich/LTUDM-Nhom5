package com.algorithmstudio.service.cpu;

/**
 * Lifecycle status of a process within CPU simulation trace frames.
 */
public enum CpuSimulationProcessStatus {
    NOT_ARRIVED("Chưa đến"),
    READY("Đang chờ"),
    RUNNING("Đang chạy"),
    COMPLETED("Hoàn tất");

    private final String vietnameseLabel;

    CpuSimulationProcessStatus(String vietnameseLabel) {
        this.vietnameseLabel = vietnameseLabel;
    }

    public String getVietnameseLabel() {
        return vietnameseLabel;
    }
}
