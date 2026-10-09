package com.algorithmstudio.service.graph;

import com.algorithmstudio.model.GraphRequest;

import java.util.*;
import java.util.concurrent.CancellationException;

/**
 * Shared, deterministic shortest-path engine for Dijkstra and A* algorithms.
 * Supports Directed and Undirected graphs with non-negative integer weights.
 * Observes thread interruption and throws CancellationException at bounded checkpoints.
 *
 * Provides both standard solve (zero frame allocation overhead) and trace-recording solve
 * using the exact same underlying algorithm loop and deterministic tie-breaking.
 */
public final class GraphShortestPathEngine {

    private static final class DirectedArc {
        final int edgeId;
        final String to;
        final int weight;

        DirectedArc(int edgeId, String to, int weight) {
            this.edgeId = edgeId;
            this.to = to;
            this.weight = weight;
        }
    }

    private static final class SearchNode implements Comparable<SearchNode> {
        final String vertex;
        final int vertexIndex;
        final long priority; // distance for Dijkstra, f = g + h for A*
        final long g;
        final long seq;

        SearchNode(String vertex, int vertexIndex, long priority, long g, long seq) {
            this.vertex = vertex;
            this.vertexIndex = vertexIndex;
            this.priority = priority;
            this.g = g;
            this.seq = seq;
        }

        @Override
        public int compareTo(SearchNode o) {
            int cmp = Long.compare(this.priority, o.priority);
            if (cmp != 0) return cmp;
            cmp = Integer.compare(this.vertexIndex, o.vertexIndex);
            if (cmp != 0) return cmp;
            return Long.compare(this.seq, o.seq);
        }
    }

    private static void checkInterrupted() {
        if (Thread.currentThread().isInterrupted()) {
            throw new CancellationException("Thuật toán tìm đường bị hủy giữa chừng.");
        }
    }

    private static long checkedAdd(long a, long b) {
        if (a > Long.MAX_VALUE - b) {
            throw new ArithmeticException("Khoảng cách vượt giới hạn số nguyên 64-bit.");
        }
        return a + b;
    }

    private static long checkedMultiply(long a, long b) {
        try {
            return Math.multiplyExact(a, b);
        } catch (ArithmeticException ex) {
            throw new ArithmeticException("Giá trị heuristic vượt giới hạn số nguyên 64-bit.");
        }
    }

    // =========================================================================
    // Standard Solve APIs (Zero Frame Allocations)
    // =========================================================================

    private volatile com.algorithmstudio.service.CoreCheckpointProbe checkpointProbe;

    public void setCheckpointProbeForTest(com.algorithmstudio.service.CoreCheckpointProbe probe) {
        this.checkpointProbe = probe;
    }

    public GraphSolveResult solve(GraphRequest request) {
        return solve(request, null);
    }

    public GraphSolveResult solve(GraphRequest request, com.algorithmstudio.service.CoreCheckpointProbe probe) {
        if (request == null) {
            throw new IllegalArgumentException("Yêu cầu tìm đường đi không được để trống.");
        }
        return solve(
                request.getAlgorithm(),
                request.getMode(),
                request.getSource(),
                request.getDestination(),
                request.getNodes(),
                request.getEdges(),
                probe
        );
    }

    public GraphSolveResult solve(
            String algorithmRaw,
            String modeRaw,
            String sourceRaw,
            String destinationRaw,
            List<String> nodesRaw,
            List<Object[]> edgesRaw
    ) {
        return solve(algorithmRaw, modeRaw, sourceRaw, destinationRaw, nodesRaw, edgesRaw, null);
    }

    public GraphSolveResult solve(
            String algorithmRaw,
            String modeRaw,
            String sourceRaw,
            String destinationRaw,
            List<String> nodesRaw,
            List<Object[]> edgesRaw,
            com.algorithmstudio.service.CoreCheckpointProbe probe
    ) {
        return solveInternal(algorithmRaw, modeRaw, sourceRaw, destinationRaw, nodesRaw, edgesRaw, null, probe);
    }

    // =========================================================================
    // Trace-Recording Solve APIs
    // =========================================================================

    public GraphTrace solveWithTrace(GraphRequest request) {
        return solveWithTrace(request, GraphTraceOptions.defaults());
    }

    public GraphTrace solveWithTrace(GraphRequest request, GraphTraceOptions options) {
        return solveWithTrace(request, options, null);
    }

    public GraphTrace solveWithTrace(GraphRequest request, GraphTraceOptions options, com.algorithmstudio.service.CoreCheckpointProbe probe) {
        if (request == null) {
            throw new IllegalArgumentException("Yêu cầu tìm đường đi không được để trống.");
        }
        return solveWithTrace(
                request.getAlgorithm(),
                request.getMode(),
                request.getSource(),
                request.getDestination(),
                request.getNodes(),
                request.getEdges(),
                options,
                probe
        );
    }

    public GraphTrace solveWithTrace(
            String algorithmRaw,
            String modeRaw,
            String sourceRaw,
            String destinationRaw,
            List<String> nodesRaw,
            List<Object[]> edgesRaw
    ) {
        return solveWithTrace(algorithmRaw, modeRaw, sourceRaw, destinationRaw, nodesRaw, edgesRaw, GraphTraceOptions.defaults(), null);
    }

    public GraphTrace solveWithTrace(
            String algorithmRaw,
            String modeRaw,
            String sourceRaw,
            String destinationRaw,
            List<String> nodesRaw,
            List<Object[]> edgesRaw,
            GraphTraceOptions options
    ) {
        return solveWithTrace(algorithmRaw, modeRaw, sourceRaw, destinationRaw, nodesRaw, edgesRaw, options, null);
    }

    public GraphTrace solveWithTrace(
            String algorithmRaw,
            String modeRaw,
            String sourceRaw,
            String destinationRaw,
            List<String> nodesRaw,
            List<Object[]> edgesRaw,
            GraphTraceOptions options,
            com.algorithmstudio.service.CoreCheckpointProbe probe
    ) {
        checkInterrupted();

        GraphTraceOptions effectiveOptions = options != null ? options : GraphTraceOptions.defaults();

        // Guardrail checks BEFORE allocation
        if (nodesRaw != null && nodesRaw.size() > effectiveOptions.maxVertices()) {
            throw new IllegalArgumentException(
                    "Đồ thị mô phỏng vượt quá giới hạn tối đa " + effectiveOptions.maxVertices() +
                            " đỉnh (hiện có " + nodesRaw.size() + " đỉnh). Vui lòng giảm quy mô đồ thị."
            );
        }
        if (edgesRaw != null && edgesRaw.size() > effectiveOptions.maxEdges()) {
            throw new IllegalArgumentException(
                    "Đồ thị mô phỏng vượt quá giới hạn tối đa " + effectiveOptions.maxEdges() +
                            " cạnh (hiện có " + edgesRaw.size() + " cạnh). Vui lòng giảm quy mô đồ thị."
            );
        }

        // Deep-copy input snapshot to guarantee immutability against external mutations
        List<String> nodesSnapshot = nodesRaw != null ? new ArrayList<>(nodesRaw) : null;
        List<Object[]> edgesSnapshot = null;
        if (edgesRaw != null) {
            edgesSnapshot = new ArrayList<>(edgesRaw.size());
            for (Object[] edge : edgesRaw) {
                edgesSnapshot.add(edge != null ? edge.clone() : null);
            }
        }

        GraphTraceRecorder recorder = new GraphTraceRecorder(effectiveOptions);
        GraphSolveResult result = solveInternal(
                algorithmRaw,
                modeRaw,
                sourceRaw,
                destinationRaw,
                nodesSnapshot,
                edgesSnapshot,
                recorder,
                probe
        );
        // Ensure integer cost overflow is rejected same as normal Run does
        result.getIntTotalCost();
        return recorder.toTrace(result);
    }

    // =========================================================================
    // Shared Internal Engine Execution Loop
    // =========================================================================

    private GraphSolveResult solveInternal(
            String algorithmRaw,
            String modeRaw,
            String sourceRaw,
            String destinationRaw,
            List<String> nodesRaw,
            List<Object[]> edgesRaw,
            GraphTraceRecorder recorder,
            com.algorithmstudio.service.CoreCheckpointProbe probe
    ) {
        checkInterrupted();

        // 1. Validate and canonicalize algorithm
        if (algorithmRaw == null || algorithmRaw.isBlank()) {
            throw new IllegalArgumentException("Thuật toán không được để trống.");
        }
        String algorithm = algorithmRaw.trim();
        if (!"Dijkstra".equalsIgnoreCase(algorithm) && !"A*".equalsIgnoreCase(algorithm)) {
            throw new IllegalArgumentException("Thuật toán không được hỗ trợ: " + algorithmRaw);
        }
        algorithm = "A*".equalsIgnoreCase(algorithm) ? "A*" : "Dijkstra";

        // 2. Validate and canonicalize mode
        if (modeRaw == null || modeRaw.isBlank()) {
            throw new IllegalArgumentException("Chế độ đồ thị không được để trống.");
        }
        String mode = modeRaw.trim();
        if (!"Directed".equalsIgnoreCase(mode) && !"Undirected".equalsIgnoreCase(mode)) {
            throw new IllegalArgumentException("Chế độ đồ thị không được hỗ trợ: " + modeRaw);
        }
        mode = "Directed".equalsIgnoreCase(mode) ? "Directed" : "Undirected";

        // 3. Deep-copy and validate vertices
        if (nodesRaw == null || nodesRaw.isEmpty()) {
            throw new IllegalArgumentException("Danh sách đỉnh không được để trống.");
        }
        List<String> nodes = new ArrayList<>(nodesRaw.size());
        Set<String> nodeSet = new HashSet<>(nodesRaw.size());
        Map<String, Integer> nodeIndexMap = new HashMap<>(nodesRaw.size());
        for (int i = 0; i < nodesRaw.size(); i++) {
            checkInterrupted();
            String n = nodesRaw.get(i);
            if (n == null || n.isBlank()) {
                throw new IllegalArgumentException("Mã đỉnh tại vị trí " + i + " không được để trống.");
            }
            if (!nodeSet.add(n)) {
                throw new IllegalArgumentException("Đỉnh bị trùng lặp: " + n);
            }
            nodes.add(n);
            nodeIndexMap.put(n, i);
        }

        // 4. Validate source and destination
        if (sourceRaw == null || sourceRaw.isBlank()) {
            throw new IllegalArgumentException("Điểm nguồn không được để trống.");
        }
        String source = sourceRaw.trim();
        if (!nodeSet.contains(source)) {
            throw new IllegalArgumentException("Điểm nguồn không tồn tại trong danh sách đỉnh: " + source);
        }

        if (destinationRaw == null || destinationRaw.isBlank()) {
            throw new IllegalArgumentException("Điểm đích không được để trống.");
        }
        String destination = destinationRaw.trim();
        if (!nodeSet.contains(destination)) {
            throw new IllegalArgumentException("Điểm đích không tồn tại trong danh sách đỉnh: " + destination);
        }

        // 5. Deep-copy and validate edges
        List<GraphEdge> edges = new ArrayList<>();
        if (edgesRaw != null) {
            for (int i = 0; i < edgesRaw.size(); i++) {
                checkInterrupted();
                Object[] rawEdge = edgesRaw.get(i);
                if (rawEdge == null || rawEdge.length < 3) {
                    throw new IllegalArgumentException("Cạnh tại chỉ số " + i + " không hợp lệ: cần [nguồn, đích, trọng số].");
                }
                String u = String.valueOf(rawEdge[0]).trim();
                String v = String.valueOf(rawEdge[1]).trim();
                if (!nodeSet.contains(u) || !nodeSet.contains(v)) {
                    throw new IllegalArgumentException("Cạnh tại chỉ số " + i + " tham chiếu đỉnh không tồn tại: " + u + " -> " + v);
                }

                int w;
                if (rawEdge[2] instanceof Number num) {
                    double dVal = num.doubleValue();
                    if (dVal < 0 || dVal != Math.floor(dVal) || dVal > Integer.MAX_VALUE) {
                        throw new IllegalArgumentException("Trọng số cạnh tại chỉ số " + i + " phải là số nguyên không âm hợp lệ: " + rawEdge[2]);
                    }
                    w = num.intValue();
                } else {
                    try {
                        w = Integer.parseInt(String.valueOf(rawEdge[2]).trim());
                    } catch (NumberFormatException ex) {
                        throw new IllegalArgumentException("Trọng số cạnh tại chỉ số " + i + " không phải số nguyên: " + rawEdge[2]);
                    }
                }
                if (w < 0) {
                    throw new IllegalArgumentException("Trọng số cạnh tại chỉ số " + i + " không được âm: " + w);
                }
                edges.add(new GraphEdge(i, u, v, w));
            }
        }

        // Record INITIAL frame
        if (recorder != null) {
            recorder.recordInitial(algorithm, mode, source, destination, nodes, edges, nodeIndexMap);
        }

        // 6. Handle same-source case
        if (source.equals(destination)) {
            GraphSolveResult sameSourceResult = new GraphSolveResult(
                    GraphSolveStatus.FOUND,
                    algorithm,
                    mode,
                    source,
                    destination,
                    nodes,
                    edges,
                    List.of(source),
                    Collections.emptyList(),
                    0L,
                    0L,
                    "Điểm nguồn trùng với điểm đích (chi phí 0)."
            );
            if (recorder != null) {
                recorder.recordTrivialComplete();
            }
            return sameSourceResult;
        }

        // 7. Build adjacency list in deterministic input edge order
        Map<String, List<DirectedArc>> adj = new HashMap<>(nodes.size());
        for (String node : nodes) {
            adj.put(node, new ArrayList<>());
        }
        for (GraphEdge edge : edges) {
            checkInterrupted();
            adj.get(edge.u()).add(new DirectedArc(edge.id(), edge.v(), edge.weight()));
            if ("Undirected".equals(mode)) {
                if (!edge.u().equals(edge.v())) {
                    adj.get(edge.v()).add(new DirectedArc(edge.id(), edge.u(), edge.weight()));
                }
            }
        }

        // 8. Compute wMin and Heuristic for A*
        long wMin = 0L;
        if (!edges.isEmpty()) {
            int minVal = Integer.MAX_VALUE;
            for (GraphEdge edge : edges) {
                if (edge.weight() < minVal) {
                    minVal = edge.weight();
                }
            }
            wMin = minVal;
        }

        Map<String, Integer> hopsToGoal = new HashMap<>(nodes.size());
        Map<String, Long> heuristic = new HashMap<>(nodes.size());

        if ("A*".equals(algorithm)) {
            // Reverse BFS from destination to compute minimum hops to goal
            Map<String, List<String>> revAdj = new HashMap<>(nodes.size());
            for (String node : nodes) {
                revAdj.put(node, new ArrayList<>());
            }
            for (GraphEdge edge : edges) {
                if ("Directed".equals(mode)) {
                    revAdj.get(edge.v()).add(edge.u());
                } else {
                    revAdj.get(edge.v()).add(edge.u());
                    if (!edge.u().equals(edge.v())) {
                        revAdj.get(edge.u()).add(edge.v());
                    }
                }
            }

            ArrayDeque<String> bfsQueue = new ArrayDeque<>();
            bfsQueue.add(destination);
            hopsToGoal.put(destination, 0);

            while (!bfsQueue.isEmpty()) {
                checkInterrupted();
                String curr = bfsQueue.poll();
                int currentHops = hopsToGoal.get(curr);
                for (String prev : revAdj.get(curr)) {
                    if (!hopsToGoal.containsKey(prev)) {
                        hopsToGoal.put(prev, currentHops + 1);
                        bfsQueue.add(prev);
                    }
                }
            }

            // Assign admissible heuristic h[v] = hopsToGoal[v] * wMin with checked multiplication
            for (Map.Entry<String, Integer> entry : hopsToGoal.entrySet()) {
                long hVal = checkedMultiply((long) entry.getValue(), wMin);
                heuristic.put(entry.getKey(), hVal);
            }

            if (recorder != null) {
                recorder.recordPrepareHeuristic(wMin, hopsToGoal, heuristic);
            }

            // Early exit if source cannot reach destination
            if (!hopsToGoal.containsKey(source)) {
                GraphSolveResult noPathResult = new GraphSolveResult(
                        GraphSolveStatus.NO_PATH,
                        algorithm,
                        mode,
                        source,
                        destination,
                        nodes,
                        edges,
                        Collections.emptyList(),
                        Collections.emptyList(),
                        -1L,
                        wMin,
                        "Không có đường đi: đỉnh nguồn không thể tới đỉnh đích (phát hiện trong giai đoạn tiền xử lý heuristic)."
                );
                if (recorder != null) {
                    recorder.recordNoPath("Không có đường đi: đỉnh nguồn " + source +
                            " không thể tới đỉnh đích " + destination + " (phát hiện trong giai đoạn tiền xử lý heuristic của A*).");
                }
                return noPathResult;
            }
        }

        // 9. Shortest path search loop
        PriorityQueue<SearchNode> pq = new PriorityQueue<>();
        Map<String, Long> dist = new HashMap<>(nodes.size());
        Map<String, String> parentVertex = new HashMap<>(nodes.size());
        Map<String, Integer> parentEdge = new HashMap<>(nodes.size());
        Set<String> settled = new HashSet<>(nodes.size());

        dist.put(source, 0L);
        long seq = 0;
        long initPriority = "A*".equals(algorithm) ? heuristic.getOrDefault(source, 0L) : 0L;
        pq.add(new SearchNode(source, nodeIndexMap.get(source), initPriority, 0L, ++seq));

        if (recorder != null) {
            recorder.recordStartSearch(initPriority);
        }

        while (!pq.isEmpty()) {
            checkInterrupted();
            SearchNode curr = pq.poll();

            // Skip stale heap entry
            if (settled.contains(curr.vertex)) {
                continue;
            }
            if (curr.g > dist.getOrDefault(curr.vertex, Long.MAX_VALUE)) {
                continue;
            }

            com.algorithmstudio.service.CoreCheckpointProbe effectiveProbe = (probe != null) ? probe : this.checkpointProbe;
            if (effectiveProbe != null) {
                try {
                    effectiveProbe.onCheckpoint("graph_search_step");
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new CancellationException("Thuật toán tìm đường bị hủy tại checkpoint core: " + e.getMessage());
                }
            }

            if (curr.vertex.equals(destination)) {
                settled.add(curr.vertex);
                if (recorder != null) {
                    recorder.recordGoalReached(curr.vertex, curr.g);
                }
                break; // Goal reached and finalized
            }

            if (recorder != null) {
                Long hVal = "A*".equals(algorithm) ? heuristic.get(curr.vertex) : null;
                Long fVal = "A*".equals(algorithm) ? curr.priority : null;
                recorder.recordSelectVertex(curr.vertex, curr.priority, curr.g, hVal, fVal);
            }

            settled.add(curr.vertex);

            // Traverse outgoing arcs in input edge ID order
            for (DirectedArc arc : adj.get(curr.vertex)) {
                checkInterrupted();
                String neighbor = arc.to;
                GraphEdge edgeObj = edges.get(arc.edgeId);

                // Self-loop inspection
                if (neighbor.equals(curr.vertex)) {
                    if (recorder != null) {
                        long candG = checkedAdd(curr.g, (long) arc.weight);
                        recorder.recordInspectEdge(
                                curr.vertex, edgeObj, GraphEdgeDecision.SELF_LOOP,
                                neighbor, candG, null, dist.getOrDefault(neighbor, Long.MAX_VALUE)
                        );
                    }
                    continue;
                }

                // Neighbor already settled inspection
                if (settled.contains(neighbor)) {
                    if (recorder != null) {
                        long candG = checkedAdd(curr.g, (long) arc.weight);
                        recorder.recordInspectEdge(
                                curr.vertex, edgeObj, GraphEdgeDecision.ALREADY_SETTLED,
                                neighbor, candG, null, dist.getOrDefault(neighbor, Long.MAX_VALUE)
                        );
                    }
                    continue;
                }

                // In A*, prune neighbor if it cannot reach destination
                if ("A*".equals(algorithm) && !hopsToGoal.containsKey(neighbor)) {
                    if (recorder != null) {
                        long candG = checkedAdd(curr.g, (long) arc.weight);
                        recorder.recordInspectEdge(
                                curr.vertex, edgeObj, GraphEdgeDecision.A_STAR_PRUNED,
                                neighbor, candG, null, dist.getOrDefault(neighbor, Long.MAX_VALUE)
                        );
                    }
                    continue;
                }

                // Checked addition for candidate distance
                long candidateG = checkedAdd(curr.g, (long) arc.weight);
                long currentG = dist.getOrDefault(neighbor, Long.MAX_VALUE);

                // Strict inequality: only relax if candidate is strictly smaller
                // This prevents parent cycle formation via 0-weight edges
                if (candidateG < currentG) {
                    dist.put(neighbor, candidateG);
                    parentVertex.put(neighbor, curr.vertex);
                    parentEdge.put(neighbor, arc.edgeId);

                    long priority;
                    Long candidateF = null;
                    if ("A*".equals(algorithm)) {
                        long h = heuristic.getOrDefault(neighbor, 0L);
                        priority = checkedAdd(candidateG, h);
                        candidateF = priority;
                    } else {
                        priority = candidateG;
                    }

                    pq.add(new SearchNode(neighbor, nodeIndexMap.get(neighbor), priority, candidateG, ++seq));

                    if (recorder != null) {
                        recorder.recordInspectEdge(
                                curr.vertex, edgeObj, GraphEdgeDecision.UPDATED,
                                neighbor, candidateG, candidateF, currentG
                        );
                    }
                } else {
                    GraphEdgeDecision decision = (candidateG == currentG)
                            ? GraphEdgeDecision.TIE_REJECTED
                            : GraphEdgeDecision.NOT_IMPROVED;

                    if (recorder != null) {
                        Long candidateF = "A*".equals(algorithm)
                                ? checkedAdd(candidateG, heuristic.getOrDefault(neighbor, 0L))
                                : null;
                        recorder.recordInspectEdge(
                                curr.vertex, edgeObj, decision,
                                neighbor, candidateG, candidateF, currentG
                        );
                    }
                }
            }

            if (recorder != null) {
                recorder.recordFinishVertex(curr.vertex);
            }
        }

        // 10. Check if destination was reached
        if (!settled.contains(destination)) {
            GraphSolveResult noPathResult = new GraphSolveResult(
                    GraphSolveStatus.NO_PATH,
                    algorithm,
                    mode,
                    source,
                    destination,
                    nodes,
                    edges,
                    Collections.emptyList(),
                    Collections.emptyList(),
                    -1L,
                    wMin,
                    "Không tìm thấy đường đi từ " + source + " tới " + destination + "."
            );
            if (recorder != null) {
                recorder.recordNoPath("Hàng đợi ưu tiên đã rỗng nhưng chưa đạt đỉnh đích " + destination +
                        ". Kết luận: Không tìm thấy đường đi từ " + source + " tới " + destination + ".");
            }
            return noPathResult;
        }

        // 11. Reconstruct path and path edge IDs from destination back to source
        List<String> pathNodes = new ArrayList<>();
        List<Integer> pathEdges = new ArrayList<>();
        String currVertex = destination;
        while (!currVertex.equals(source)) {
            checkInterrupted();
            pathNodes.add(currVertex);
            Integer edgeId = parentEdge.get(currVertex);
            pathEdges.add(edgeId);
            String parent = parentVertex.get(currVertex);
            if (recorder != null) {
                GraphEdge edgeObj = edges.get(edgeId);
                recorder.recordReconstructPathStep(currVertex, parent, edgeId, edgeObj);
            }
            currVertex = parent;
        }
        pathNodes.add(source);
        Collections.reverse(pathNodes);
        Collections.reverse(pathEdges);

        long totalCost = dist.get(destination);

        if (recorder != null) {
            recorder.recordComplete(pathNodes, pathEdges, totalCost);
        }

        return new GraphSolveResult(
                GraphSolveStatus.FOUND,
                algorithm,
                mode,
                source,
                destination,
                nodes,
                edges,
                pathNodes,
                pathEdges,
                totalCost,
                wMin,
                "Đã tìm thấy đường đi tối ưu thành công."
        );
    }
}
