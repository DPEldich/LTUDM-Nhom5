package com.algorithmstudio.service;

import com.algorithmstudio.model.CpuRequest;
import com.algorithmstudio.model.CpuResponse;
import com.algorithmstudio.model.GraphRequest;
import com.algorithmstudio.model.GraphResponse;

/**
 * Protocol service seam for algorithm execution.
 * Client controllers depend only on this abstraction; in production,
 * requests are dispatched over encrypted TCP socket (BE-04/BE-08).
 */
public interface AlgorithmClient {
    GraphResponse solveShortestPath(GraphRequest request) throws Exception;
    CpuResponse scheduleCpu(CpuRequest request) throws Exception;
}
