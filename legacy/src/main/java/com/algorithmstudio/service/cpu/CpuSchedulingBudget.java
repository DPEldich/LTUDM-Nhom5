package com.algorithmstudio.service.cpu;

/**
 * Budget and limit definitions to prevent resource exhaustion, JavaFX render overload,
 * timeline overflow, and runaway simulation loops.
 */
public final class CpuSchedulingBudget {
    private CpuSchedulingBudget() {}

    /** Maximum allowed processes in a single request (matching manageable JavaFX render budget). */
    public static final int MAX_PROCESSES = 1_000;

    /** Maximum number of Gantt segments allowed (defensible JavaFX-render node budget). */
    public static final int MAX_SEGMENTS = 2_000;

    /** Maximum event/scheduling iterations allowed in event-driven simulation. */
    public static final int MAX_EVENTS = 50_000;

    /** Maximum 32-bit integer timeline duration. */
    public static final long MAX_TIMELINE = Integer.MAX_VALUE;
}
