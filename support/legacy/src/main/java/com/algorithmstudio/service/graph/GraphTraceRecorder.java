package com.algorithmstudio.service.graph;

import java.util.*;
import java.util.concurrent.CancellationException;

/**
 * Recorder that observes the shortest-path execution loop and constructs immutable trace frames.
 * Enforces frame budget limit and cancellation checkpoints before each frame creation.
 */
public final class GraphTraceRecorder {

    private final GraphTraceOptions options;
    private final List<GraphTraceFrame> frames = new ArrayList<>();

    private String algorithm;
    private String mode;
    private String source;
    private String destination;
    private List<String> nodes = Collections.emptyList();
    private List<GraphEdge> edges = Collections.emptyList();
    private Map<String, Integer> nodeIndexMap = Collections.emptyMap();
    private long wMin = 0L;

    // Running state
    private final Map<String, GraphVertexStatus> currentStatus = new HashMap<>();
    private final Map<String, Long> currentG = new HashMap<>();
    private final Map<String, Long> currentH = new HashMap<>();
    private final Map<String, Long> currentF = new HashMap<>();
    private final Map<String, String> parentVertex = new HashMap<>();
    private final Map<String, Integer> parentEdge = new HashMap<>();
    private final Map<String, Boolean> reachableToGoal = new HashMap<>();
    private final Map<String, GraphFrontierItem> activeFrontier = new HashMap<>();
    private final List<String> reconstructedPath = new ArrayList<>();
    private final List<Integer> reconstructedEdgeIds = new ArrayList<>();

    public GraphTraceRecorder(GraphTraceOptions options) {
        this.options = options != null ? options : GraphTraceOptions.defaults();
    }

    public GraphTraceOptions options() {
        return options;
    }

    private void checkCancellationAndBudget() {
        if (Thread.currentThread().isInterrupted()) {
            throw new CancellationException("Thuật toán tìm đường bị hủy giữa chừng.");
        }
        if (frames.size() >= options.maxFrames()) {
            throw new GraphTraceLimitExceededException(
                    "Số lượng bước mô phỏng vượt quá giới hạn tối đa (" + options.maxFrames() + " frames). Vui lòng giảm quy mô đồ thị."
            );
        }
    }

    private String formatNumber(Long val) {
        if (val == null || val == Long.MAX_VALUE) {
            return "∞";
        }
        return String.valueOf(val);
    }

    private void addFrame(
            GraphTraceFrameType type,
            String currentVertex,
            GraphEdge currentEdge,
            GraphEdgeDecision decision,
            Long candidateG,
            Long candidateF,
            String explanation,
            Long totalCostSoFar
    ) {
        checkCancellationAndBudget();

        // Build deep-copied immutable map of vertex states
        Map<String, GraphVertexState> vStates = new LinkedHashMap<>(nodes.size());
        for (String node : nodes) {
            GraphVertexStatus status = currentStatus.getOrDefault(node, GraphVertexStatus.UNVISITED);

            // While selecting or inspecting a vertex, its visual status in this frame is CURRENT
            if (node.equals(currentVertex) && (type == GraphTraceFrameType.SELECT_VERTEX || type == GraphTraceFrameType.INSPECT_EDGE)) {
                status = GraphVertexStatus.CURRENT;
            }

            vStates.put(node, new GraphVertexState(
                    node,
                    status,
                    currentG.get(node),
                    currentH.get(node),
                    currentF.get(node),
                    parentVertex.get(node),
                    parentEdge.get(node),
                    reachableToGoal.getOrDefault(node, true)
            ));
        }

        // Build sorted deduplicated frontier list (single best entry per queued vertex)
        List<GraphFrontierItem> sortedFrontier = new ArrayList<>(activeFrontier.values());
        Collections.sort(sortedFrontier);

        GraphTraceFrame frame = new GraphTraceFrame(
                frames.size(),
                type,
                currentVertex,
                currentEdge,
                decision,
                candidateG,
                candidateF,
                vStates,
                sortedFrontier,
                new ArrayList<>(reconstructedPath),
                new ArrayList<>(reconstructedEdgeIds),
                explanation,
                totalCostSoFar
        );
        frames.add(frame);
    }

    public void recordInitial(
            String algorithm,
            String mode,
            String source,
            String destination,
            List<String> nodes,
            List<GraphEdge> edges,
            Map<String, Integer> nodeIndexMap
    ) {
        this.algorithm = algorithm;
        this.mode = mode;
        this.source = source;
        this.destination = destination;
        this.nodes = Collections.unmodifiableList(new ArrayList<>(nodes));
        this.edges = Collections.unmodifiableList(new ArrayList<>(edges));
        this.nodeIndexMap = Collections.unmodifiableMap(new HashMap<>(nodeIndexMap));

        for (String node : nodes) {
            currentStatus.put(node, GraphVertexStatus.UNVISITED);
            currentG.put(node, node.equals(source) ? 0L : Long.MAX_VALUE);
            currentH.put(node, null);
            currentF.put(node, null);
            reachableToGoal.put(node, true);
        }

        String explanation = "Khởi tạo thuật toán " + algorithm + " (" + mode + "). " +
                "Đặt khoảng cách đỉnh nguồn " + source + " = 0, tất cả các đỉnh còn lại là ∞. " +
                "Hàng đợi ưu tiên chưa kích hoạt.";
        addFrame(GraphTraceFrameType.INITIAL, null, null, GraphEdgeDecision.NONE, null, null, explanation, null);
    }

    public void recordPrepareHeuristic(
            long wMin,
            Map<String, Integer> hopsToGoal,
            Map<String, Long> heuristicMap
    ) {
        this.wMin = wMin;
        for (String node : nodes) {
            boolean reachable = hopsToGoal.containsKey(node);
            reachableToGoal.put(node, reachable);
            if (reachable) {
                Long hVal = heuristicMap.get(node);
                currentH.put(node, hVal);
                if (node.equals(source)) {
                    currentF.put(node, hVal);
                }
            } else {
                currentStatus.put(node, GraphVertexStatus.UNREACHABLE_TO_GOAL);
                currentH.put(node, null);
                currentF.put(node, null);
            }
        }

        String wMinNote = wMin == 0
                ? " (wMin = 0: heuristic h = 0 cho các đỉnh tới được đích)."
                : " (wMin = " + wMin + ").";

        String explanation = "Tiền xử lý A*: BFS ngược từ đích " + destination +
                " xác định số cạnh tối thiểu, rồi tính h = số cạnh × wMin" + wMinNote +
                " Có " + hopsToGoal.size() + "/" + nodes.size() +
                " đỉnh tới được đích; các đỉnh còn lại được đánh dấu 'Không tới đích'.";

        addFrame(GraphTraceFrameType.PREPARE_HEURISTIC, null, null, GraphEdgeDecision.NONE, null, null, explanation, null);
    }

    public void recordStartSearch(long initPriority) {
        boolean isAStar = "A*".equals(algorithm);
        Long hSource = currentH.get(source);
        currentStatus.put(source, GraphVertexStatus.FRONTIER);

        GraphFrontierItem item = new GraphFrontierItem(
                source,
                nodeIndexMap.get(source),
                initPriority,
                0L,
                hSource,
                isAStar ? initPriority : null,
                null,
                null
        );
        activeFrontier.put(source, item);

        String prioDesc = isAStar
                ? " (g=0, h=" + formatNumber(hSource) + ", f=" + formatNumber(initPriority) + ")"
                : " (khoảng cách=0)";

        String explanation = "Bắt đầu tìm kiếm: Đưa đỉnh nguồn " + source +
                " vào hàng đợi ưu tiên với độ ưu tiên " + formatNumber(initPriority) + prioDesc + ".";

        addFrame(GraphTraceFrameType.START_SEARCH, null, null, GraphEdgeDecision.NONE, null, null, explanation, null);
    }

    public void recordSelectVertex(String currVertex, long priority, long g, Long h, Long f) {
        boolean isAStar = "A*".equals(algorithm);
        activeFrontier.remove(currVertex);

        String prioDesc = isAStar
                ? "f=" + formatNumber(priority) + " (g=" + formatNumber(g) + ", h=" + formatNumber(h) + ")"
                : "khoảng cách=" + formatNumber(priority);

        String explanation = "Lấy đỉnh " + currVertex + " ra khỏi hàng đợi ưu tiên với " + prioDesc +
                ". Đỉnh chuyển sang trạng thái Đang xét.";

        addFrame(GraphTraceFrameType.SELECT_VERTEX, currVertex, null, GraphEdgeDecision.NONE, null, null, explanation, null);
    }

    public void recordInspectEdge(
            String currVertex,
            GraphEdge edgeObj,
            GraphEdgeDecision decision,
            String neighbor,
            Long candidateG,
            Long candidateF,
            Long oldG
    ) {
        boolean isAStar = "A*".equals(algorithm);

        if (decision == GraphEdgeDecision.UPDATED) {
            currentG.put(neighbor, candidateG);
            if (isAStar && candidateF != null) {
                currentF.put(neighbor, candidateF);
            }
            parentVertex.put(neighbor, currVertex);
            parentEdge.put(neighbor, edgeObj.id());
            currentStatus.put(neighbor, GraphVertexStatus.FRONTIER);

            long prio = isAStar ? candidateF : candidateG;
            GraphFrontierItem item = new GraphFrontierItem(
                    neighbor,
                    nodeIndexMap.get(neighbor),
                    prio,
                    candidateG,
                    currentH.get(neighbor),
                    isAStar ? candidateF : null,
                    currVertex,
                    edgeObj.id()
            );
            activeFrontier.put(neighbor, item);
        }

        String explanation;
        switch (decision) {
            case UPDATED -> explanation = "Xét cạnh #" + edgeObj.id() + " (" + currVertex + " -> " + neighbor +
                    ", trọng số " + edgeObj.weight() + "): Cải thiện khoảng cách tới " + neighbor +
                    " từ " + formatNumber(oldG) + " xuống " + candidateG +
                    ". Cập nhật đỉnh trước là " + currVertex + " và đưa " + neighbor + " vào hàng đợi.";
            case TIE_REJECTED -> explanation = "Xét cạnh #" + edgeObj.id() + " (" + currVertex + " -> " + neighbor +
                    ", trọng số " + edgeObj.weight() + "): Chi phí ứng viên " + candidateG +
                    " bằng chi phí hiện tại " + formatNumber(oldG) +
                    ". Giữ nguyên đường đi trước đó để đảm bảo tính tất định và tránh chu trình.";
            case NOT_IMPROVED -> explanation = "Xét cạnh #" + edgeObj.id() + " (" + currVertex + " -> " + neighbor +
                    ", trọng số " + edgeObj.weight() + "): Chi phí ứng viên " + candidateG +
                    " lớn hơn chi phí hiện tại " + formatNumber(oldG) + ". Bỏ qua, không cập nhật.";
            case ALREADY_SETTLED -> explanation = "Xét cạnh #" + edgeObj.id() + " (" + currVertex + " -> " + neighbor +
                    ", trọng số " + edgeObj.weight() + "): Đỉnh kề " + neighbor +
                    " đã được chốt (Đã xét). Bỏ qua cạnh này.";
            case A_STAR_PRUNED -> explanation = "Xét cạnh #" + edgeObj.id() + " (" + currVertex + " -> " + neighbor +
                    ", trọng số " + edgeObj.weight() + "): Đỉnh " + neighbor +
                    " không thể tới được đỉnh đích " + destination + ". Cắt tỉa nhánh này theo A*.";
            case SELF_LOOP -> explanation = "Xét cạnh khuyên #" + edgeObj.id() + " (" + currVertex + " -> " + neighbor +
                    ", trọng số " + edgeObj.weight() + "): Cạnh khuyên không thể cải thiện khoảng cách, bỏ qua.";
            default -> explanation = "Xét cạnh #" + edgeObj.id() + " (" + currVertex + " -> " + neighbor + ").";
        }

        addFrame(GraphTraceFrameType.INSPECT_EDGE, currVertex, edgeObj, decision, candidateG, candidateF, explanation, null);
    }

    public void recordFinishVertex(String currVertex) {
        currentStatus.put(currVertex, GraphVertexStatus.SETTLED);
        String explanation = "Đã duyệt xong tất cả các cạnh xuất phát từ đỉnh " + currVertex +
                ". Đóng đỉnh " + currVertex + " (Đã xét).";
        addFrame(GraphTraceFrameType.FINISH_VERTEX, currVertex, null, GraphEdgeDecision.NONE, null, null, explanation, null);
    }

    public void recordGoalReached(String currVertex, long totalCost) {
        activeFrontier.remove(currVertex);
        currentStatus.put(currVertex, GraphVertexStatus.SETTLED);
        String explanation = "Đã lấy đỉnh đích " + currVertex +
                " ra khỏi hàng đợi ưu tiên với chi phí tối ưu " + totalCost +
                ". Đạt đỉnh đích! Bắt đầu tái tạo đường đi tối ưu.";
        addFrame(GraphTraceFrameType.GOAL_REACHED, currVertex, null, GraphEdgeDecision.NONE, null, null, explanation, totalCost);
    }

    public void recordReconstructPathStep(String currVertex, String parent, int edgeId, GraphEdge edgeObj) {
        // Prepend parent edge so path is built towards source
        if (reconstructedPath.isEmpty()) {
            reconstructedPath.add(currVertex);
        }
        reconstructedPath.add(0, parent);
        reconstructedEdgeIds.add(0, edgeId);

        String explanation = "Tái tạo đường đi: Đi ngược từ đỉnh " + currVertex +
                " về đỉnh trước " + parent + " (cạnh đã chọn " + parent + " -> " + currVertex +
                ", trọng số " + edgeObj.weight() + ", cạnh #" + edgeId + ").";

        addFrame(GraphTraceFrameType.RECONSTRUCT_PATH, parent, edgeObj, GraphEdgeDecision.NONE, null, null, explanation, null);
    }

    public void recordTrivialComplete() {
        currentStatus.put(source, GraphVertexStatus.SETTLED);
        if ("A*".equals(algorithm)) {
            currentH.put(source, 0L);
            currentF.put(source, 0L);
        }
        reconstructedPath.clear();
        reconstructedPath.add(source);
        reconstructedEdgeIds.clear();

        String explanation = "Điểm nguồn " + source + " trùng với điểm đích " + destination +
                ". Thuật toán kết thúc ngay với chi phí không âm 0 và đường đi [" + source + "].";

        addFrame(GraphTraceFrameType.COMPLETE, null, null, GraphEdgeDecision.NONE, null, null, explanation, 0L);
    }

    public void recordComplete(List<String> finalPath, List<Integer> finalEdgeIds, long totalCost) {
        reconstructedPath.clear();
        reconstructedPath.addAll(finalPath);
        reconstructedEdgeIds.clear();
        reconstructedEdgeIds.addAll(finalEdgeIds);

        String pathStr = String.join(" -> ", finalPath);
        String explanation = "Thuật toán " + algorithm + " hoàn tất. " +
                "Đã tìm thấy đường đi tối ưu từ " + source + " tới " + destination +
                ": " + pathStr + " với tổng chi phí " + totalCost + ".";

        addFrame(GraphTraceFrameType.COMPLETE, null, null, GraphEdgeDecision.NONE, null, null, explanation, totalCost);
    }

    public void recordNoPath(String explanation) {
        addFrame(GraphTraceFrameType.NO_PATH, null, null, GraphEdgeDecision.NONE, null, null, explanation, -1L);
    }

    public GraphTrace toTrace(GraphSolveResult solveResult) {
        return new GraphTrace(solveResult, frames, options);
    }
}
