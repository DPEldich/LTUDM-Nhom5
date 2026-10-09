package com.algorithmstudio.service;

import com.algorithmstudio.model.*;

import java.util.*;

/**
 * Adapter that executes actual CPU scheduling and Graph shortest-path calculations
 * locally on the client using dedicated local engines (CpuSchedulingEngine and GraphShortestPathEngine).
 *
 * // TODO: SOCKET_INTEGRATION
 * When connecting to the real Java Socket backend server, replace this class
 * (or create a SocketAlgorithmClient implementing AlgorithmClient) with code that:
 * 1. Serializes the request to JSON (or binary protocol).
 * 2. Opens Socket socket = new Socket(serverHost, serverPort).
 * 3. Sends request over OutputStream.
 * 4. Receives JSON response over InputStream.
 * 5. Deserializes response into GraphResponse or CpuResponse.
 */
public class DemoAlgorithmAdapter implements AlgorithmClient {

    private final com.algorithmstudio.service.graph.GraphShortestPathEngine graphEngine =
            new com.algorithmstudio.service.graph.GraphShortestPathEngine();

    @Override
    public GraphResponse solveShortestPath(GraphRequest request) throws Exception {
        if (request == null) {
            throw new IllegalArgumentException("Yêu cầu không được để trống.");
        }

        // Client-side validation matching HTML rules:
        if (request.getNodes() == null || request.getNodes().size() < 10) {
            throw new IllegalArgumentException("Đồ thị phải có tối thiểu 10 đỉnh.");
        }
        if (request.getSource() == null || !request.getNodes().contains(request.getSource())) {
            throw new IllegalArgumentException("Điểm nguồn phải tồn tại trong danh sách đỉnh.");
        }
        if (request.getDestination() == null || !request.getNodes().contains(request.getDestination())) {
            throw new IllegalArgumentException("Điểm đích phải tồn tại trong danh sách đỉnh.");
        }
        if (request.getEdges() != null) {
            for (Object[] edge : request.getEdges()) {
                if (edge == null || edge.length < 3 || ((Number) edge[2]).doubleValue() < 0) {
                    throw new IllegalArgumentException("Mỗi cạnh phải có weight không âm.");
                }
            }
        }

        com.algorithmstudio.service.graph.GraphSolveResult result = graphEngine.solve(request);
        return GraphResponse.fromSolveResult(result);
    }

    public com.algorithmstudio.service.graph.GraphSolveResult solve(GraphRequest request) {
        return graphEngine.solve(request);
    }

    public com.algorithmstudio.service.graph.GraphTrace solveWithTrace(GraphRequest request) {
        return solveWithTrace(request, com.algorithmstudio.service.graph.GraphTraceOptions.defaults());
    }

    public com.algorithmstudio.service.graph.GraphTrace solveWithTrace(
            GraphRequest request,
            com.algorithmstudio.service.graph.GraphTraceOptions options
    ) {
        if (request == null) {
            throw new IllegalArgumentException("Yêu cầu không được để trống.");
        }
        if (request.getNodes() == null || request.getNodes().size() < 10) {
            throw new IllegalArgumentException("Đồ thị phải có tối thiểu 10 đỉnh.");
        }
        return graphEngine.solveWithTrace(request, options);
    }


    private final com.algorithmstudio.service.cpu.CpuSchedulingEngine cpuSchedulingEngine =
            new com.algorithmstudio.service.cpu.CpuSchedulingEngine();

    @Override
    public CpuResponse scheduleCpu(CpuRequest request) throws Exception {
        if (request == null || request.getProcesses() == null || request.getProcesses().size() < 4) {
            throw new IllegalArgumentException("Cần tối thiểu 4 tiến trình.");
        }
        return cpuSchedulingEngine.schedule(request);
    }
}
