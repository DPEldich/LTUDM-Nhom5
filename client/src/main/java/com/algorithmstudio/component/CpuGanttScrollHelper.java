package com.algorithmstudio.component;

/**
 * Pure mathematical calculations for horizontal Gantt scrolling and viewport safe-zone containment.
 *
 * <p>Contract rules:
 * <ul>
 *   <li>Safe zone: left margin 10% (0.10), right margin 80% (0.80) of viewport width.</li>
 *   <li>Exceeding right margin positions playhead at lead ratio ~68% (0.68) of viewport width.</li>
 *   <li>Falling behind left margin positions playhead at back ratio ~15% (0.15) of viewport width.</li>
 *   <li>No scrolling or redundant offset changes if playhead is already within the safe zone.</li>
 *   <li>When content fits within viewport (overflow &lt;= 0), offset is strictly 0 and hvalue is hmin.</li>
 *   <li>Strict bounds clamping within [0, overflow] and [hmin, hmax]; prevents NaN and division by zero.</li>
 * </ul>
 */
public final class CpuGanttScrollHelper {

    public static final double SAFE_ZONE_LEFT_RATIO = 0.10;
    public static final double SAFE_ZONE_RIGHT_RATIO = 0.80;
    public static final double TARGET_LEAD_RATIO = 0.68;
    public static final double TARGET_BACK_RATIO = 0.15;

    private CpuGanttScrollHelper() {
        // Utility class
    }

    /**
     * Computes pixel scale (px per time unit) based on track width, insets, right ruler padding, and makespan.
     */
    public static double computeScale(double trackWidth, double insetLeft, double insetRight, double rightPadding, int makespan) {
        if (makespan <= 0 || Double.isNaN(trackWidth) || Double.isInfinite(trackWidth)) {
            return 1.0;
        }
        double netW = Math.max(10.0, trackWidth - insetLeft - insetRight - rightPadding);
        return netW / makespan;
    }

    /**
     * Computes playhead X coordinate relative to chartContent.
     */
    public static double computePlayheadContentX(double trackLayoutX, double insetLeft, double simulatedTime, double scale) {
        if (Double.isNaN(simulatedTime) || Double.isInfinite(simulatedTime) || simulatedTime < 0.0) {
            simulatedTime = 0.0;
        }
        if (Double.isNaN(scale) || Double.isInfinite(scale) || scale <= 0.0) {
            scale = 1.0;
        }
        double baseLayoutX = (Double.isNaN(trackLayoutX) || Double.isInfinite(trackLayoutX)) ? 0.0 : trackLayoutX;
        double baseInset = (Double.isNaN(insetLeft) || Double.isInfinite(insetLeft)) ? 0.0 : insetLeft;
        return baseLayoutX + baseInset + (simulatedTime * scale);
    }

    /**
     * Converts a ScrollPane horizontal value in [hmin, hmax] to a pixel scroll offset in [0, overflow].
     */
    public static double hvalueToPixelOffset(double hvalue, double hmin, double hmax, double overflow) {
        if (overflow <= 0.0 || Double.isNaN(overflow) || Double.isInfinite(overflow)) {
            return 0.0;
        }
        double hRange = hmax - hmin;
        if (hRange <= 0.0 || Double.isNaN(hRange) || Double.isInfinite(hRange)) {
            return 0.0;
        }
        double safeH = Double.isNaN(hvalue) ? hmin : Math.max(hmin, Math.min(hmax, hvalue));
        double ratio = (safeH - hmin) / hRange;
        return Math.max(0.0, Math.min(overflow, ratio * overflow));
    }

    /**
     * Converts a pixel scroll offset in [0, overflow] to a ScrollPane horizontal value in [hmin, hmax].
     */
    public static double pixelOffsetToHvalue(double pixelOffset, double hmin, double hmax, double overflow) {
        if (overflow <= 0.0 || Double.isNaN(overflow) || Double.isInfinite(overflow)) {
            return hmin;
        }
        double hRange = hmax - hmin;
        if (hRange <= 0.0 || Double.isNaN(hRange) || Double.isInfinite(hRange)) {
            return hmin;
        }
        double safeOffset = Double.isNaN(pixelOffset) ? 0.0 : Math.max(0.0, Math.min(overflow, pixelOffset));
        double ratio = safeOffset / overflow;
        return Math.max(hmin, Math.min(hmax, hmin + (ratio * hRange)));
    }

    /**
     * Calculates the target pixel offset required to keep the playhead within the safe zone.
     *
     * @param playheadContentX   Playhead X relative to content
     * @param currentPixelOffset Current scroll offset in pixels
     * @param viewportWidth      Visible viewport width
     * @param overflow           Total scrollable overflow (contentWidth - viewportWidth)
     * @param forceReveal        If true, ignores safe zone containment and reveals at target lead position
     * @return Target pixel scroll offset clamped to [0, overflow]
     */
    public static double computeTargetPixelOffset(
            double playheadContentX,
            double currentPixelOffset,
            double viewportWidth,
            double overflow,
            boolean forceReveal
    ) {
        if (overflow <= 0.0 || viewportWidth <= 0.0 || Double.isNaN(viewportWidth) || Double.isInfinite(viewportWidth)) {
            return 0.0;
        }
        if (Double.isNaN(playheadContentX) || Double.isInfinite(playheadContentX)) {
            return Math.max(0.0, Math.min(overflow, currentPixelOffset));
        }

        double safeCurrentOffset = Double.isNaN(currentPixelOffset) ? 0.0 : Math.max(0.0, Math.min(overflow, currentPixelOffset));
        double playheadVpX = playheadContentX - safeCurrentOffset;

        double safeMinX = viewportWidth * SAFE_ZONE_LEFT_RATIO;
        double safeMaxX = viewportWidth * SAFE_ZONE_RIGHT_RATIO;

        if (forceReveal) {
            double targetVpX = viewportWidth * TARGET_LEAD_RATIO;
            double desiredOffset = playheadContentX - targetVpX;
            return Math.max(0.0, Math.min(overflow, desiredOffset));
        }

        if (playheadVpX > safeMaxX) {
            double targetVpX = viewportWidth * TARGET_LEAD_RATIO;
            double desiredOffset = playheadContentX - targetVpX;
            return Math.max(0.0, Math.min(overflow, desiredOffset));
        }

        if (playheadVpX < safeMinX) {
            double targetVpX = viewportWidth * TARGET_BACK_RATIO;
            double desiredOffset = playheadContentX - targetVpX;
            return Math.max(0.0, Math.min(overflow, desiredOffset));
        }

        // Inside safe zone: preserve current offset without redundant adjustments
        return safeCurrentOffset;
    }
}
