package com.algorithmstudio.service.input;

import com.algorithmstudio.model.CpuRequest;
import java.util.List;

/**
 * Temporary unavailable transport implementation for {@link CpuValidationService}.
 * Fails clearly until client-server transport integration in BE-04/BE-08.
 * No fake successful backend, no local fallback.
 */
public class UnavailableCpuValidationService implements CpuValidationService {
    @Override
    public List<InputDiagnostic> validate(CpuRequest request) {
        throw new IllegalStateException("Dịch vụ kiểm tra dữ liệu CPU chưa khả dụng (chờ kết nối máy chủ BE-04/BE-08).");
    }
}
