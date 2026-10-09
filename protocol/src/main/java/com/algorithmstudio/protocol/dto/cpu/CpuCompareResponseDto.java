package com.algorithmstudio.protocol.dto.cpu;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Data payload returned by CPU_COMPARE operation.
 * Contains 6 evaluated algorithm metric entries, ranking/best sets, and configuration snapshot.
 */
public final class CpuCompareResponseDto implements Serializable {

    private final List<CpuAlgorithmMetricEntryDto> entries;
    private final CpuSimulationSnapshotDto snapshot;
    private final double minWait;
    private final double minTurnaround;
    private final double maxWait;
    private final double maxTurnaround;
    private final List<String> bestWaitAlgorithms;
    private final List<String> bestTurnaroundAlgorithms;

    public CpuCompareResponseDto(
            List<CpuAlgorithmMetricEntryDto> entries,
            CpuSimulationSnapshotDto snapshot,
            double minWait,
            double minTurnaround,
            double maxWait,
            double maxTurnaround,
            List<String> bestWaitAlgorithms,
            List<String> bestTurnaroundAlgorithms
    ) {
        this.entries = entries != null ? Collections.unmodifiableList(new ArrayList<>(entries)) : Collections.emptyList();
        this.snapshot = Objects.requireNonNull(snapshot, "snapshot không được null.");
        this.minWait = minWait;
        this.minTurnaround = minTurnaround;
        this.maxWait = maxWait;
        this.maxTurnaround = maxTurnaround;
        this.bestWaitAlgorithms = bestWaitAlgorithms != null ? Collections.unmodifiableList(new ArrayList<>(bestWaitAlgorithms)) : Collections.emptyList();
        this.bestTurnaroundAlgorithms = bestTurnaroundAlgorithms != null ? Collections.unmodifiableList(new ArrayList<>(bestTurnaroundAlgorithms)) : Collections.emptyList();
    }

    public List<CpuAlgorithmMetricEntryDto> getEntries() {
        return entries;
    }

    public CpuSimulationSnapshotDto getSnapshot() {
        return snapshot;
    }

    public double getMinWait() {
        return minWait;
    }

    public double getMinTurnaround() {
        return minTurnaround;
    }

    public double getMaxWait() {
        return maxWait;
    }

    public double getMaxTurnaround() {
        return maxTurnaround;
    }

    public List<String> getBestWaitAlgorithms() {
        return bestWaitAlgorithms;
    }

    public List<String> getBestTurnaroundAlgorithms() {
        return bestTurnaroundAlgorithms;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        CpuCompareResponseDto that = (CpuCompareResponseDto) o;
        return Double.compare(that.minWait, minWait) == 0 && Double.compare(that.minTurnaround, minTurnaround) == 0
                && Double.compare(that.maxWait, maxWait) == 0 && Double.compare(that.maxTurnaround, maxTurnaround) == 0
                && entries.equals(that.entries) && snapshot.equals(that.snapshot)
                && bestWaitAlgorithms.equals(that.bestWaitAlgorithms)
                && bestTurnaroundAlgorithms.equals(that.bestTurnaroundAlgorithms);
    }

    @Override
    public int hashCode() {
        return Objects.hash(entries, snapshot, minWait, minTurnaround, maxWait, maxTurnaround, bestWaitAlgorithms, bestTurnaroundAlgorithms);
    }

    @Override
    public String toString() {
        return "CpuCompareResponseDto{entriesCount=" + entries.size() + ", minWait=" + minWait + ", minTAT=" + minTurnaround + '}';
    }
}
