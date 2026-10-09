package com.algorithmstudio.service.input;

import com.algorithmstudio.model.CpuRequest;
import java.util.List;

/**
 * Protocol service seam for CPU scheduling input validation.
 * In production client, maps to CPU_VALIDATE operation (BE-04/BE-08).
 */
public interface CpuValidationService {
    List<InputDiagnostic> validate(CpuRequest request);

    static String normalizeAlgorithm(String raw) {
        if (raw == null) return null;
        String trimmed = raw.trim();
        if ("FCFS".equalsIgnoreCase(trimmed)) return "FCFS";
        if ("SJF".equalsIgnoreCase(trimmed)) return "SJF";
        if ("Priority".equalsIgnoreCase(trimmed) || "PRIORITY".equalsIgnoreCase(trimmed)) return "Priority";
        if ("RR".equalsIgnoreCase(trimmed) || "Round Robin".equalsIgnoreCase(trimmed) || "ROUND_ROBIN".equalsIgnoreCase(trimmed) || "ROUND ROBIN".equalsIgnoreCase(trimmed)) return "RR";
        if ("SRTF".equalsIgnoreCase(trimmed)) return "SRTF";
        if ("MLFQ".equalsIgnoreCase(trimmed)) return "MLFQ";
        return null;
    }
}
