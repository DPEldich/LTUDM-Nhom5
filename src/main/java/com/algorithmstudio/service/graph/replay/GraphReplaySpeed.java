package com.algorithmstudio.service.graph.replay;

/**
 * Supported playback speed settings for graph simulation replay.
 * Supports strictly 0.5×, 1.0×, and 2.0×.
 */
public enum GraphReplaySpeed {
    HALF(0.5, "0.5×"),
    NORMAL(1.0, "1.0×"),
    DOUBLE(2.0, "2.0×");

    private final double multiplier;
    private final String displayLabel;

    GraphReplaySpeed(double multiplier, String displayLabel) {
        this.multiplier = multiplier;
        this.displayLabel = displayLabel;
    }

    public double getMultiplier() {
        return multiplier;
    }

    public String getDisplayLabel() {
        return displayLabel;
    }

    public static GraphReplaySpeed fromMultiplier(double multiplier) {
        if (Math.abs(multiplier - 0.5) < 1e-4) return HALF;
        if (Math.abs(multiplier - 1.0) < 1e-4) return NORMAL;
        if (Math.abs(multiplier - 2.0) < 1e-4) return DOUBLE;
        throw new IllegalArgumentException("Tốc độ phát không được hỗ trợ: " + multiplier + " (chỉ chấp nhận 0.5, 1.0, 2.0).");
    }
}
