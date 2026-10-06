package com.algorithmstudio.service;

import com.algorithmstudio.model.*;

import java.util.*;

/**
 * Temporary Demo Adapter that simulates Server responses on the Client side,
 * exactly matching the behavior of `graphServerDemo` and `cpuServerDemo` in UI.html.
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

    @Override
    public GraphResponse solveShortestPath(GraphRequest request) throws Exception {
        // TODO: SOCKET_INTEGRATION - Send GraphRequest over Java Socket to Server here.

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
        for (Object[] edge : request.getEdges()) {
            if (edge.length < 3 || ((Number) edge[2]).doubleValue() < 0) {
                throw new IllegalArgumentException("Mỗi cạnh phải có weight không âm.");
            }
        }

        // Demo response logic mimicking graphServerDemo in web mockup:
        List<String> path;
        int totalCost;
        if ("A".equals(request.getSource()) && "L".equals(request.getDestination())) {
            path = List.of("A", "C", "E", "F", "H", "I", "J", "L");
            totalCost = 16;
        } else {
            // Sample fallback path between source and destination
            path = List.of(request.getSource(), request.getDestination());
            totalCost = 0;
        }

        return new GraphResponse(
                request.getAlgorithm(),
                new ArrayList<>(request.getNodes()),
                new ArrayList<>(request.getEdges()),
                request.getSource(),
                request.getDestination(),
                path,
                totalCost
        );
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
