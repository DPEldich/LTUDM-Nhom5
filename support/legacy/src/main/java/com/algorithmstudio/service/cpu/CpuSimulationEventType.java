package com.algorithmstudio.service.cpu;

/**
 * Categorization of scheduling events occurring within the CPU simulation.
 */
public enum CpuSimulationEventType {
    INITIALIZE("Khởi tạo"),
    ARRIVAL("Tiến trình đến"),
    DISPATCH("Cấp phát CPU"),
    PREEMPT("Bị ngắt"),
    QUANTUM_EXPIRED("Hết quantum"),
    REQUEUE("Xếp lại hàng đợi"),
    DEMOTE("Hạ cấp hàng đợi"),
    BOOST("Nâng độ ưu tiên"),
    COMPLETE("Hoàn tất"),
    IDLE_START("CPU rảnh rỗi"),
    IDLE_END("Kết thúc rảnh rỗi"),
    RETAIN("Tiếp tục thực thi (giữ CPU)");

    private final String vietnameseLabel;

    CpuSimulationEventType(String vietnameseLabel) {
        this.vietnameseLabel = vietnameseLabel;
    }

    public String getVietnameseLabel() {
        return vietnameseLabel;
    }
}
