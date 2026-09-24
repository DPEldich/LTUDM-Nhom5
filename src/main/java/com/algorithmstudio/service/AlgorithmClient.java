package com.algorithmstudio.service;

import com.algorithmstudio.model.CpuRequest;
import com.algorithmstudio.model.CpuResponse;
import com.algorithmstudio.model.GraphRequest;
import com.algorithmstudio.model.GraphResponse;

/**
 * Service interface for algorithm calculations.
 * In a full client-server deployment, an implementation of this interface
 * will send requests over Java Sockets to the backend server.
 */
public interface AlgorithmClient {

    /**
     * Solves the shortest path problem on the given graph.
     *
     * @param request GraphRequest containing nodes, edges, algorithm, source, destination
     * @return GraphResponse containing the shortest path, total cost, and metadata
     * @throws Exception if validation or connection fails
     */
    GraphResponse solveShortestPath(GraphRequest request) throws Exception;

    /**
     * Solves the CPU scheduling problem for given processes and algorithm.
     *
     * @param request CpuRequest containing algorithm, quantum, priority mode, and process list
     * @return CpuResponse containing Gantt segments, process metrics, and statistics
     * @throws Exception if validation or connection fails
     */
    CpuResponse scheduleCpu(CpuRequest request) throws Exception;
}
