package com.algorithmstudio.service.input;

import com.algorithmstudio.model.GraphRequest;
import java.util.List;

/**
 * Temporary unavailable transport implementation for {@link GraphValidationService}.
 * Fails clearly until client-server transport integration in BE-04/BE-08.
 * No fake successful backend, no local fallback.
 */
public class UnavailableGraphValidationService implements GraphValidationService {
    @Override
    public List<InputDiagnostic> validate(GraphRequest request) {
        throw new IllegalStateException("Dịch vụ kiểm tra dữ liệu đồ thị chưa khả dụng (chờ kết nối máy chủ BE-04/BE-08).");
    }
}
