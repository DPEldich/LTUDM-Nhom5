package com.algorithmstudio.service.graph;

import com.algorithmstudio.model.GraphRequest;

/**
 * Protocol service seam for Graph simulation trace generation.
 * Maps to GRAPH_TRACE operation in BE-04/BE-08.
 */
@FunctionalInterface
public interface TraceProvider {
    GraphTrace provide(GraphRequest request, GraphTraceOptions options) throws Exception;
}
