package com.algorithmstudio.service.cpu.replay;

import com.algorithmstudio.service.cpu.CpuSimulationProcessStatus;

import java.io.Serializable;
import java.util.Objects;
import java.util.OptionalInt;

/**
 * Immutable record representing the interpolated state of an individual process
 * at a specific point in time (milestone or fractional preview).
 *
 * <p>Invariants:
 * <ul>
 *   <li>Only the RUNNING process has its remaining burst / quantum decremented by simulated elapsed time.</li>
 *   <li>CPU conservation holds at all times: executedBurst + remainingBurst == burst.</li>
 *   <li>Per product contract (roadmap 3.3), completion metrics (CT, WT, TAT, RT) stay unavailable
 *       until the process has reached COMPLETED status. Even though response time (RT) is known early
 *       in trace recording, it is kept hidden until completion.</li>
 * </ul>
 */
public record CpuProcessInterpolationRecord(
        String name,
        int arrival,
        int burst,
        int priority,
        double remainingBurst,
        double executedBurst,
        CpuSimulationProcessStatus status,
        int currentQueue,
        double remainingQuantum,
        int firstStart,
        int rawCompletionTime
) implements Serializable {

    public CpuProcessInterpolationRecord {
        Objects.requireNonNull(name, "Tên tiến trình không được null.");
        Objects.requireNonNull(status, "Trạng thái không được null.");
    }

    /**
     * Checks whether total executed CPU burst plus remaining burst strictly equals total burst.
     */
    public boolean isCpuTimeConserved() {
        return Math.abs((executedBurst + remainingBurst) - burst) < 1e-6;
    }

    /**
     * Returns true if and only if completion metrics (CT, WT, TAT, RT) are available for this process.
     * Per product specification, metrics are available strictly when status is COMPLETED.
     */
    public boolean hasCompletionMetrics() {
        return status == CpuSimulationProcessStatus.COMPLETED && rawCompletionTime >= 0;
    }

    /**
     * Completion time (CT). Available only once process is COMPLETED.
     */
    public OptionalInt getCompletionTime() {
        if (!hasCompletionMetrics()) {
            return OptionalInt.empty();
        }
        return OptionalInt.of(rawCompletionTime);
    }

    /**
     * Turnaround time (TAT = CT - Arrival). Available only once process is COMPLETED.
     */
    public OptionalInt getTurnaroundTime() {
        if (!hasCompletionMetrics()) {
            return OptionalInt.empty();
        }
        return OptionalInt.of(rawCompletionTime - arrival);
    }

    /**
     * Waiting time (WT = TAT - Burst). Available only once process is COMPLETED.
     */
    public OptionalInt getWaitingTime() {
        if (!hasCompletionMetrics()) {
            return OptionalInt.empty();
        }
        return OptionalInt.of((rawCompletionTime - arrival) - burst);
    }

    /**
     * Response time (RT = FirstStart - Arrival). Per product contract, hidden until COMPLETED.
     */
    public OptionalInt getResponseTime() {
        if (!hasCompletionMetrics() || firstStart < 0) {
            return OptionalInt.empty();
        }
        return OptionalInt.of(firstStart - arrival);
    }

    public int getCompletionTimeOrThrow() {
        return getCompletionTime().orElseThrow(() ->
                new IllegalStateException("Thời gian hoàn tất (CT) chưa sẵn sàng khi tiến trình chưa COMPLETED: " + name));
    }

    public int getTurnaroundTimeOrThrow() {
        return getTurnaroundTime().orElseThrow(() ->
                new IllegalStateException("Thời gian lưu lại (TAT) chưa sẵn sàng khi tiến trình chưa COMPLETED: " + name));
    }

    public int getWaitingTimeOrThrow() {
        return getWaitingTime().orElseThrow(() ->
                new IllegalStateException("Thời gian chờ (WT) chưa sẵn sàng khi tiến trình chưa COMPLETED: " + name));
    }

    public int getResponseTimeOrThrow() {
        return getResponseTime().orElseThrow(() ->
                new IllegalStateException("Thời gian phản hồi (RT) chưa sẵn sàng khi tiến trình chưa COMPLETED: " + name));
    }

    public boolean isCompleted() {
        return status == CpuSimulationProcessStatus.COMPLETED;
    }

    public boolean isRunning() {
        return status == CpuSimulationProcessStatus.RUNNING;
    }

    public boolean isReady() {
        return status == CpuSimulationProcessStatus.READY;
    }

    public boolean isNotArrived() {
        return status == CpuSimulationProcessStatus.NOT_ARRIVED;
    }
}
