package com.algorithmstudio.component;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for CpuGanttScrollHelper verifying all geometric and mathematical contract rules:
 * - Safe zone containment (10% left margin, 80% right margin)
 * - Forward advance positioning (~68% lead ratio)
 * - Reverse step positioning (~15% back ratio)
 * - Zero overflow (content <= viewport) never scrolls
 * - Non-standard hmin/hmax and arbitrary extent mappings
 * - Robust handling of NaN, Infinity, negative and zero values
 */
class CpuGanttScrollHelperTest {

    private static final double EPSILON = 1e-4;

    @Test
    @DisplayName("Scale calculation respects makespan, track width, insets and ruler right padding")
    void testComputeScale() {
        double trackW = 1000.0;
        double insetL = 10.0;
        double insetR = 10.0;
        double rulerPadding = 36.0;
        int makespan = 100;

        // netW = 1000 - 10 - 10 - 36 = 944.0. scale = 944.0 / 100 = 9.44
        double scale = CpuGanttScrollHelper.computeScale(trackW, insetL, insetR, rulerPadding, makespan);
        assertEquals(9.44, scale, EPSILON);

        // Degenerate / zero makespan defaults safely to 1.0
        assertEquals(1.0, CpuGanttScrollHelper.computeScale(trackW, insetL, insetR, rulerPadding, 0), EPSILON);
        assertEquals(1.0, CpuGanttScrollHelper.computeScale(Double.NaN, insetL, insetR, rulerPadding, 10), EPSILON);
    }

    @Test
    @DisplayName("Playhead content X is computed from track layout X, insets, simulated time and scale")
    void testComputePlayheadContentX() {
        double trackLayoutX = 0.0;
        double insetL = 12.0;
        double scale = 10.0;

        // t = 0 -> X = 12.0
        assertEquals(12.0, CpuGanttScrollHelper.computePlayheadContentX(trackLayoutX, insetL, 0.0, scale), EPSILON);

        // Fractional time t = 5.5 -> X = 12.0 + 55.0 = 67.0
        assertEquals(67.0, CpuGanttScrollHelper.computePlayheadContentX(trackLayoutX, insetL, 5.5, scale), EPSILON);

        // Long time t = 120.0 -> X = 12.0 + 1200.0 = 1212.0
        assertEquals(1212.0, CpuGanttScrollHelper.computePlayheadContentX(trackLayoutX, insetL, 120.0, scale), EPSILON);

        // Negative or NaN time clamps safely to 0
        assertEquals(12.0, CpuGanttScrollHelper.computePlayheadContentX(trackLayoutX, insetL, -5.0, scale), EPSILON);
        assertEquals(12.0, CpuGanttScrollHelper.computePlayheadContentX(trackLayoutX, insetL, Double.NaN, scale), EPSILON);
    }

    @Test
    @DisplayName("Offset to hvalue and hvalue to offset round-trip correctly")
    void testHvalueAndPixelOffsetRoundTrip() {
        double overflow = 2000.0;
        double hmin = 0.0;
        double hmax = 1.0;

        // 0 offset -> 0.0 hvalue
        assertEquals(0.0, CpuGanttScrollHelper.pixelOffsetToHvalue(0.0, hmin, hmax, overflow), EPSILON);
        assertEquals(0.0, CpuGanttScrollHelper.hvalueToPixelOffset(0.0, hmin, hmax, overflow), EPSILON);

        // Full overflow -> 1.0 hvalue
        assertEquals(1.0, CpuGanttScrollHelper.pixelOffsetToHvalue(overflow, hmin, hmax, overflow), EPSILON);
        assertEquals(overflow, CpuGanttScrollHelper.hvalueToPixelOffset(1.0, hmin, hmax, overflow), EPSILON);

        // Halfway offset -> 0.5 hvalue
        assertEquals(0.5, CpuGanttScrollHelper.pixelOffsetToHvalue(1000.0, hmin, hmax, overflow), EPSILON);
        assertEquals(1000.0, CpuGanttScrollHelper.hvalueToPixelOffset(0.5, hmin, hmax, overflow), EPSILON);

        // Non-standard hmin = -50, hmax = 50
        double customMin = -50.0;
        double customMax = 50.0;
        double customH = CpuGanttScrollHelper.pixelOffsetToHvalue(500.0, customMin, customMax, overflow);
        assertEquals(-25.0, customH, EPSILON);
        assertEquals(500.0, CpuGanttScrollHelper.hvalueToPixelOffset(-25.0, customMin, customMax, overflow), EPSILON);
    }

    @Test
    @DisplayName("Content fitting viewport (overflow <= 0) never scrolls and returns hmin / 0 offset")
    void testZeroOverflowNeverScrolls() {
        assertEquals(0.0, CpuGanttScrollHelper.hvalueToPixelOffset(0.5, 0.0, 1.0, 0.0), EPSILON);
        assertEquals(0.0, CpuGanttScrollHelper.pixelOffsetToHvalue(150.0, 0.0, 1.0, 0.0), EPSILON);
        assertEquals(0.0, CpuGanttScrollHelper.computeTargetPixelOffset(500.0, 100.0, 800.0, 0.0, false), EPSILON);
        assertEquals(0.0, CpuGanttScrollHelper.computeTargetPixelOffset(500.0, 100.0, 800.0, -50.0, true), EPSILON);
    }

    @Test
    @DisplayName("Playhead within safe zone [10%, 80%] does not trigger scrolling or change offset")
    void testPlayheadWithinSafeZonePreservesOffset() {
        double viewportW = 1000.0;
        double overflow = 3000.0;
        double currentOffset = 500.0;

        // Viewport visible range: [500, 1500]. Safe zone: [500 + 100, 500 + 800] = [600, 1300].
        // Playhead at 700 (viewport X = 200, 20%): inside safe zone -> offset unchanged
        double target1 = CpuGanttScrollHelper.computeTargetPixelOffset(700.0, currentOffset, viewportW, overflow, false);
        assertEquals(currentOffset, target1, EPSILON);

        // Playhead at 1200 (viewport X = 700, 70%): inside safe zone -> offset unchanged
        double target2 = CpuGanttScrollHelper.computeTargetPixelOffset(1200.0, currentOffset, viewportW, overflow, false);
        assertEquals(currentOffset, target2, EPSILON);

        // Playhead exactly at 600 (10%): boundary inside -> offset unchanged
        double target3 = CpuGanttScrollHelper.computeTargetPixelOffset(600.0, currentOffset, viewportW, overflow, false);
        assertEquals(currentOffset, target3, EPSILON);

        // Playhead exactly at 1300 (80%): boundary inside -> offset unchanged
        double target4 = CpuGanttScrollHelper.computeTargetPixelOffset(1300.0, currentOffset, viewportW, overflow, false);
        assertEquals(currentOffset, target4, EPSILON);
    }

    @Test
    @DisplayName("Playhead exceeding right boundary (> 80%) scrolls to lead ratio ~68%")
    void testPlayheadExceedingRightBoundaryScrollsToLeadRatio() {
        double viewportW = 1000.0;
        double overflow = 4000.0;
        double currentOffset = 500.0;

        // Playhead at 1400 (viewport X = 900, 90% > 80%):
        // Desired target viewport X = 1000 * 0.68 = 680.0
        // Desired offset = 1400 - 680 = 720.0
        double target = CpuGanttScrollHelper.computeTargetPixelOffset(1400.0, currentOffset, viewportW, overflow, false);
        assertEquals(720.0, target, EPSILON);

        // Resulting playhead in new viewport: 1400 - 720 = 680 (exactly 68% of viewport)
        double newPlayheadVpX = 1400.0 - target;
        assertEquals(680.0, newPlayheadVpX, EPSILON);
    }

    @Test
    @DisplayName("Playhead falling behind left boundary (< 10%) scrolls to back ratio ~15%")
    void testPlayheadFallingBehindLeftBoundaryScrollsToBackRatio() {
        double viewportW = 1000.0;
        double overflow = 4000.0;
        double currentOffset = 800.0;

        // Playhead at 850 (viewport X = 50, 5% < 10%):
        // Desired target viewport X = 1000 * 0.15 = 150.0
        // Desired offset = 850 - 150 = 700.0
        double target = CpuGanttScrollHelper.computeTargetPixelOffset(850.0, currentOffset, viewportW, overflow, false);
        assertEquals(700.0, target, EPSILON);

        // Resulting playhead in new viewport: 850 - 700 = 150 (exactly 15% of viewport)
        double newPlayheadVpX = 850.0 - target;
        assertEquals(150.0, newPlayheadVpX, EPSILON);
    }

    @Test
    @DisplayName("Force reveal scrolls directly to lead ratio even when inside safe zone")
    void testForceRevealCentersPlayhead() {
        double viewportW = 1000.0;
        double overflow = 4000.0;
        double currentOffset = 500.0;

        // Playhead at 900 (viewport X = 400, inside safe zone). Force reveal must reposition to 68%
        double target = CpuGanttScrollHelper.computeTargetPixelOffset(900.0, currentOffset, viewportW, overflow, true);
        assertEquals(900.0 - (1000.0 * 0.68), target, EPSILON);
    }

    @Test
    @DisplayName("Scroll offset clamps strictly at boundaries [0, overflow]")
    void testClampingAtBoundaries() {
        double viewportW = 1000.0;
        double overflow = 2000.0;

        // Playhead near start t=0 (content X = 50.0): target would be 50 - 680 = -630 -> clamped to 0
        double targetStart = CpuGanttScrollHelper.computeTargetPixelOffset(50.0, 0.0, viewportW, overflow, true);
        assertEquals(0.0, targetStart, EPSILON);

        // Playhead near end (content X = 2950.0): target would be 2950 - 680 = 2270 -> clamped to overflow (2000)
        double targetEnd = CpuGanttScrollHelper.computeTargetPixelOffset(2950.0, 1500.0, viewportW, overflow, true);
        assertEquals(2000.0, targetEnd, EPSILON);
    }

    @ParameterizedTest
    @ValueSource(doubles = {Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
    @DisplayName("Handles abnormal floating-point inputs without exception or NaN propagation")
    void testAbnormalInputs(double invalidVal) {
        assertDoesNotThrow(() -> {
            double s = CpuGanttScrollHelper.computeScale(invalidVal, 10, 10, 36, 100);
            assertFalse(Double.isNaN(s));

            double x = CpuGanttScrollHelper.computePlayheadContentX(0, 10, invalidVal, 10);
            assertFalse(Double.isNaN(x));

            double off = CpuGanttScrollHelper.hvalueToPixelOffset(invalidVal, 0, 1, 1000);
            assertFalse(Double.isNaN(off));

            double h = CpuGanttScrollHelper.pixelOffsetToHvalue(invalidVal, 0, 1, 1000);
            assertFalse(Double.isNaN(h));

            double target = CpuGanttScrollHelper.computeTargetPixelOffset(invalidVal, 100, 1000, 2000, false);
            assertFalse(Double.isNaN(target));
        });
    }
}
