package com.algorithmstudio.service.cpu;

import com.algorithmstudio.model.CpuComparisonResult;
import com.algorithmstudio.model.CpuRequest;
import com.algorithmstudio.model.CpuResponse;

import java.util.function.BooleanSupplier;

/**
 * Protocol service seam for CPU algorithm comparison across all 6 canonical algorithms.
 * In production client, this maps to the CPU_COMPARE TCP operation (BE-04/BE-08).
 */
public interface CpuComparisonService {

    CpuComparisonResult compare(CpuComparisonSnapshot snapshot) throws Exception;

    CpuComparisonResult compare(CpuComparisonSnapshot snapshot, BooleanSupplier cancellationCheck) throws Exception;

    @FunctionalInterface
    interface AlgorithmScheduler {
        CpuResponse schedule(CpuRequest request) throws Exception;
    }
}
