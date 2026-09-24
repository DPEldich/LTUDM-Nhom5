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

    @Override
    public CpuResponse scheduleCpu(CpuRequest request) throws Exception {
        // TODO: SOCKET_INTEGRATION - Send CpuRequest over Java Socket to Server here.

        List<ProcessTask> processes = request.getProcesses();
        if (processes == null || processes.size() < 4) {
            throw new IllegalArgumentException("Cần tối thiểu 4 tiến trình.");
        }
        for (ProcessTask p : processes) {
            if (p.getBurst() <= 0 || p.getArrival() < 0) {
                throw new IllegalArgumentException("Burst phải > 0 và Arrival phải ≥ 0.");
            }
        }
        int quantum = request.getQuantum();
        if ("RR".equalsIgnoreCase(request.getAlgorithm()) && quantum <= 0) {
            throw new IllegalArgumentException("Quantum phải > 0 cho Round Robin.");
        }

        // If default sample (6 processes, RR, quantum 3), return exact polished sample data from HTML
        if ("RR".equalsIgnoreCase(request.getAlgorithm()) && processes.size() == 6 && quantum == 3) {
            List<GanttSegment> segments = List.of(
                    new GanttSegment("P1", 0, 3),
                    new GanttSegment("P2", 3, 6),
                    new GanttSegment("P3", 6, 9),
                    new GanttSegment("P4", 9, 11),
                    new GanttSegment("P1", 11, 13),
                    new GanttSegment("P5", 13, 16),
                    new GanttSegment("P6", 16, 19),
                    new GanttSegment("P3", 19, 22),
                    new GanttSegment("P5", 22, 24),
                    new GanttSegment("P6", 24, 25)
            );
            List<ProcessMetric> metrics = List.of(
                    new ProcessMetric("P1", 0, 5, 2, 13, 8),
                    new ProcessMetric("P2", 1, 3, 1, 6, 2),
                    new ProcessMetric("P3", 2, 6, 4, 22, 14),
                    new ProcessMetric("P4", 3, 2, 3, 11, 6),
                    new ProcessMetric("P5", 5, 4, 2, 24, 15),
                    new ProcessMetric("P6", 6, 5, 1, 25, 14)
            );
            return new CpuResponse("Round Robin", 3, segments, metrics, 6.8, 17.7, 0.24, 25);
        }

        // Dynamic scheduler simulation matching cpuServerDemo fallback in HTML:
        List<ProcessTask> sorted = new ArrayList<>(processes);
        sorted.sort(Comparator.comparingInt(ProcessTask::getArrival));

        int t = 0;
        List<GanttSegment> segments = new ArrayList<>();
        List<ProcessMetric> metrics = new ArrayList<>();

        for (ProcessTask p : sorted) {
            int arrival = p.getArrival();
            int burst = p.getBurst();
            if (t < arrival) {
                segments.add(new GanttSegment("IDLE", t, arrival));
                t = arrival;
            }
            int start = t;
            t += burst;
            segments.add(new GanttSegment(p.getName(), start, t));
            int waiting = Math.max(0, start - arrival);
            metrics.add(new ProcessMetric(p.getName(), arrival, burst, p.getPriority(), t, waiting));
        }

        int makespan = t;
        double sumWait = 0;
        double sumComp = 0;
        for (ProcessMetric m : metrics) {
            sumWait += m.getWaiting();
            sumComp += m.getCompletion();
        }
        double avgWait = metrics.isEmpty() ? 0 : Math.round((sumWait / metrics.size()) * 10.0) / 10.0;
        double avgComp = metrics.isEmpty() ? 0 : Math.round((sumComp / metrics.size()) * 10.0) / 10.0;
        double throughput = makespan > 0 ? Math.round(((double) metrics.size() / makespan) * 100.0) / 100.0 : 0;

        String algDisplay = switch (request.getAlgorithm().toUpperCase()) {
            case "RR" -> "Round Robin";
            case "FCFS" -> "FCFS";
            case "SJF" -> "SJF";
            case "PRIORITY" -> "Priority";
            default -> request.getAlgorithm();
        };

        return new CpuResponse(algDisplay, quantum, segments, metrics, avgWait, avgComp, throughput, makespan);
    }
}
