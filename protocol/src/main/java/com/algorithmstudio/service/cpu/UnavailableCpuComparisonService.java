package com.algorithmstudio.service.cpu;

import com.algorithmstudio.model.CpuComparisonResult;

import java.util.function.BooleanSupplier;

/**
 * Temporary unavailable transport implementation for {@link CpuComparisonService}.
 * Fails clearly until client-server transport integration in BE-04/BE-08.
 * No fake successful backend, no local engine fallback.
 */
public class UnavailableCpuComparisonService implements CpuComparisonService {

    @Override
    public CpuComparisonResult compare(CpuComparisonSnapshot snapshot) throws Exception {
        return compare(snapshot, () -> false);
    }

    @Override
    public CpuComparisonResult compare(CpuComparisonSnapshot snapshot, BooleanSupplier cancellationCheck) throws Exception {
        throw new IllegalStateException("Dịch vụ so sánh CPU chưa khả dụng (chờ kết nối máy chủ BE-04/BE-08).");
    }
}
