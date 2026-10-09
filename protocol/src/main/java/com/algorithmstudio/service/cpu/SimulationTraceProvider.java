package com.algorithmstudio.service.cpu;

/**
 * Protocol service seam for CPU simulation trace generation.
 * Maps to CPU_TRACE operation in BE-04/BE-08.
 */
@FunctionalInterface
public interface SimulationTraceProvider {
    CpuSimulationTrace generateTrace(CpuSimulationSnapshot snapshot) throws Exception;
}
