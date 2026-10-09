package com.algorithmstudio.service;

import com.algorithmstudio.model.CpuRequest;
import com.algorithmstudio.model.CpuResponse;
import com.algorithmstudio.model.GraphRequest;
import com.algorithmstudio.model.GraphResponse;

/**
 * Temporary unavailable transport implementation for {@link AlgorithmClient}.
 * Fails clearly until client-server transport integration in BE-04/BE-08.
 * No fake successful backend, no local engine fallback.
 */
public class UnavailableAlgorithmClient implements AlgorithmClient {

    @Override
    public GraphResponse solveShortestPath(GraphRequest request) throws Exception {
        throw new IllegalStateException("Dịch vụ tìm đường đi ngắn nhất chưa khả dụng (chờ kết nối máy chủ BE-04/BE-08).");
    }

    @Override
    public CpuResponse scheduleCpu(CpuRequest request) throws Exception {
        throw new IllegalStateException("Dịch vụ lập lịch CPU chưa khả dụng (chờ kết nối máy chủ BE-04/BE-08).");
    }
}
