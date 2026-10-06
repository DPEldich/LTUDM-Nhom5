package com.algorithmstudio.service.cpu;

import com.algorithmstudio.model.CpuRequest;
import com.algorithmstudio.model.ProcessTask;
import com.algorithmstudio.service.input.InputSupport;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.io.Serializable;
import java.util.*;

/**
 * Deep immutable snapshot of input processes and configuration for step-by-step CPU simulation.
 * Enforces Run applicability validation rules (only parameters relevant to the selected algorithm
 * are required/validated), and accepts 1 or more processes for pure engine testing.
 */
public final class CpuSimulationSnapshot implements Serializable {

    public static final int DEFAULT_QUANTUM = 3;
    public static final String DEFAULT_PRIORITY_MODE = "Lower number = higher priority";
    public static final int DEFAULT_MLFQ_Q0 = 2;
    public static final int DEFAULT_MLFQ_Q1 = 4;
    public static final int DEFAULT_MLFQ_Q2 = 8;
    public static final int DEFAULT_MLFQ_BOOST = 20;

    /**
     * Immutable value representation of an input process task.
     */
    public record SnapshotProcess(String name, int arrival, int burst, int priority) implements Serializable {
        public SnapshotProcess {
            Objects.requireNonNull(name, "Tên tiến trình không được null.");
        }

        public ProcessTask toProcessTask() {
            return new ProcessTask(name, arrival, burst, priority);
        }
    }

    private final String algorithm;
    private final List<SnapshotProcess> processes;
    private final int quantum;
    private final String priorityMode;
    private final int mlfqQ0;
    private final int mlfqQ1;
    private final int mlfqQ2;
    private final int mlfqBoost;

    private CpuSimulationSnapshot(
            String algorithm,
            List<SnapshotProcess> processes,
            int quantum,
            String priorityMode,
            int mlfqQ0,
            int mlfqQ1,
            int mlfqQ2,
            int mlfqBoost) {
        this.algorithm = algorithm;
        this.processes = Collections.unmodifiableList(new ArrayList<>(processes));
        this.quantum = quantum;
        this.priorityMode = priorityMode;
        this.mlfqQ0 = mlfqQ0;
        this.mlfqQ1 = mlfqQ1;
        this.mlfqQ2 = mlfqQ2;
        this.mlfqBoost = mlfqBoost;
    }

    // =========================================================================
    // Factory methods
    // =========================================================================

    /**
     * Creates a deep snapshot from an existing CpuRequest.
     * Enforces Run-level applicability validation.
     */
    public static CpuSimulationSnapshot fromRequest(CpuRequest request) {
        if (request == null) {
            throw new CpuSimulationException("CpuRequest không được null.", "request");
        }

        String normAlg = normalizeAlgorithm(request.getAlgorithm());
        List<ProcessTask> inputTasks = request.getProcesses();
        List<SnapshotProcess> procList = validateAndCopyTasks(inputTasks);

        int q = request.getQuantum() > 0 ? request.getQuantum() : DEFAULT_QUANTUM;
        if ("RR".equals(normAlg)) {
            if (request.getQuantum() <= 0) {
                throw new CpuSimulationException("Quantum phải > 0 cho Round Robin: " + request.getQuantum(), "quantum");
            }
            q = request.getQuantum();
        }

        String pMode = request.getPriorityMode() != null ? request.getPriorityMode() : DEFAULT_PRIORITY_MODE;
        if ("Priority".equals(normAlg)) {
            pMode = parsePriorityMode(request.getPriorityMode(), "priorityMode");
        }

        int q0 = request.getMlfqQ0() > 0 ? request.getMlfqQ0() : DEFAULT_MLFQ_Q0;
        int q1 = request.getMlfqQ1() > 0 ? request.getMlfqQ1() : DEFAULT_MLFQ_Q1;
        int q2 = request.getMlfqQ2() > 0 ? request.getMlfqQ2() : DEFAULT_MLFQ_Q2;
        int boost = request.getMlfqBoost() > 0 ? request.getMlfqBoost() : DEFAULT_MLFQ_BOOST;

        if ("MLFQ".equals(normAlg)) {
            if (request.getMlfqQ0() <= 0) {
                throw new CpuSimulationException("Quantum Q0 của MLFQ phải > 0: " + request.getMlfqQ0(), "mlfqQ0");
            }
            if (request.getMlfqQ1() <= 0) {
                throw new CpuSimulationException("Quantum Q1 của MLFQ phải > 0: " + request.getMlfqQ1(), "mlfqQ1");
            }
            if (request.getMlfqQ2() <= 0) {
                throw new CpuSimulationException("Quantum Q2 của MLFQ phải > 0: " + request.getMlfqQ2(), "mlfqQ2");
            }
            if (request.getMlfqBoost() <= 0) {
                throw new CpuSimulationException("Chu kỳ boost của MLFQ phải > 0: " + request.getMlfqBoost(), "mlfqBoost");
            }
            q0 = request.getMlfqQ0();
            q1 = request.getMlfqQ1();
            q2 = request.getMlfqQ2();
            boost = request.getMlfqBoost();
        }

        return new CpuSimulationSnapshot(normAlg, procList, q, pMode, q0, q1, q2, boost);
    }

    /**
     * Creates a snapshot from raw process list and parameters.
     */
    public static CpuSimulationSnapshot fromProcesses(
            List<ProcessTask> tasks,
            String algorithm,
            int quantum,
            String priorityMode,
            int mlfqQ0,
            int mlfqQ1,
            int mlfqQ2,
            int mlfqBoost) {
        String normAlg = normalizeAlgorithm(algorithm);
        List<SnapshotProcess> procList = validateAndCopyTasks(tasks);

        int q = quantum > 0 ? quantum : DEFAULT_QUANTUM;
        if ("RR".equals(normAlg)) {
            if (quantum <= 0) {
                throw new CpuSimulationException("Quantum phải > 0 cho Round Robin: " + quantum, "quantum");
            }
            q = quantum;
        }

        String pMode = priorityMode != null ? priorityMode : DEFAULT_PRIORITY_MODE;
        if ("Priority".equals(normAlg)) {
            pMode = parsePriorityMode(priorityMode, "priorityMode");
        }

        int q0 = mlfqQ0 > 0 ? mlfqQ0 : DEFAULT_MLFQ_Q0;
        int q1 = mlfqQ1 > 0 ? mlfqQ1 : DEFAULT_MLFQ_Q1;
        int q2 = mlfqQ2 > 0 ? mlfqQ2 : DEFAULT_MLFQ_Q2;
        int boost = mlfqBoost > 0 ? mlfqBoost : DEFAULT_MLFQ_BOOST;

        if ("MLFQ".equals(normAlg)) {
            if (mlfqQ0 <= 0) {
                throw new CpuSimulationException("Quantum Q0 của MLFQ phải > 0: " + mlfqQ0, "mlfqQ0");
            }
            if (mlfqQ1 <= 0) {
                throw new CpuSimulationException("Quantum Q1 của MLFQ phải > 0: " + mlfqQ1, "mlfqQ1");
            }
            if (mlfqQ2 <= 0) {
                throw new CpuSimulationException("Quantum Q2 của MLFQ phải > 0: " + mlfqQ2, "mlfqQ2");
            }
            if (mlfqBoost <= 0) {
                throw new CpuSimulationException("Chu kỳ boost của MLFQ phải > 0: " + mlfqBoost, "mlfqBoost");
            }
            q0 = mlfqQ0;
            q1 = mlfqQ1;
            q2 = mlfqQ2;
            boost = mlfqBoost;
        }

        return new CpuSimulationSnapshot(normAlg, procList, q, pMode, q0, q1, q2, boost);
    }

    /**
     * Captures a snapshot from raw inputs with Run applicability validation.
     * Does NOT fail if unselected configuration strings are invalid/null.
     */
    public static CpuSimulationSnapshot capture(
            String canonicalJson,
            String algorithm,
            String rawQuantum,
            String rawPriorityMode,
            String rawQ0,
            String rawQ1,
            String rawQ2,
            String rawBoost) {

        String normAlg = normalizeAlgorithm(algorithm);
        List<SnapshotProcess> procList = parseAndValidateJson(canonicalJson);

        int q = DEFAULT_QUANTUM;
        if ("RR".equals(normAlg)) {
            q = parsePositiveIntStrict(rawQuantum, "quantum");
        } else if (rawQuantum != null && !rawQuantum.isBlank()) {
            try {
                q = Integer.parseInt(rawQuantum.trim());
                if (q <= 0) q = DEFAULT_QUANTUM;
            } catch (Exception ignored) {
                q = DEFAULT_QUANTUM;
            }
        }

        String pMode = DEFAULT_PRIORITY_MODE;
        if ("Priority".equals(normAlg)) {
            pMode = parsePriorityMode(rawPriorityMode, "priorityMode");
        } else if (rawPriorityMode != null && !rawPriorityMode.isBlank()) {
            if ("Higher number = higher priority".equalsIgnoreCase(rawPriorityMode.trim())) {
                pMode = "Higher number = higher priority";
            }
        }

        int q0 = DEFAULT_MLFQ_Q0;
        int q1 = DEFAULT_MLFQ_Q1;
        int q2 = DEFAULT_MLFQ_Q2;
        int boost = DEFAULT_MLFQ_BOOST;

        if ("MLFQ".equals(normAlg)) {
            q0 = parsePositiveIntStrict(rawQ0, "mlfqQ0");
            q1 = parsePositiveIntStrict(rawQ1, "mlfqQ1");
            q2 = parsePositiveIntStrict(rawQ2, "mlfqQ2");
            boost = parsePositiveIntStrict(rawBoost, "mlfqBoost");
        }

        return new CpuSimulationSnapshot(normAlg, procList, q, pMode, q0, q1, q2, boost);
    }

    // =========================================================================
    // Request creation & Getters
    // =========================================================================

    /**
     * Constructs a fresh, defensively-copied CpuRequest from this snapshot.
     */
    public CpuRequest toCpuRequest() {
        List<ProcessTask> tasksCopy = new ArrayList<>(processes.size());
        for (SnapshotProcess p : processes) {
            tasksCopy.add(p.toProcessTask());
        }
        return new CpuRequest(
                algorithm,
                quantum,
                priorityMode,
                tasksCopy,
                mlfqQ0,
                mlfqQ1,
                mlfqQ2,
                mlfqBoost
        );
    }

    public String getAlgorithm() {
        return algorithm;
    }

    public List<SnapshotProcess> getSnapshotProcesses() {
        return processes;
    }

    public List<ProcessTask> getProcesses() {
        List<ProcessTask> copy = new ArrayList<>(processes.size());
        for (SnapshotProcess p : processes) {
            copy.add(p.toProcessTask());
        }
        return copy;
    }

    public int getProcessCount() {
        return processes.size();
    }

    public int getQuantum() {
        return quantum;
    }

    public String getPriorityMode() {
        return priorityMode;
    }

    public int getMlfqQ0() {
        return mlfqQ0;
    }

    public int getMlfqQ1() {
        return mlfqQ1;
    }

    public int getMlfqQ2() {
        return mlfqQ2;
    }

    public int getMlfqBoost() {
        return mlfqBoost;
    }

    // =========================================================================
    // Validation helpers
    // =========================================================================

    public static String normalizeAlgorithm(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new CpuSimulationException("Thuật toán không được để trống.", "algorithm");
        }
        String trimmed = raw.trim().toUpperCase();
        return switch (trimmed) {
            case "FCFS" -> "FCFS";
            case "SJF" -> "SJF";
            case "PRIORITY" -> "Priority";
            case "RR", "ROUND ROBIN", "ROUND_ROBIN" -> "RR";
            case "SRTF" -> "SRTF";
            case "MLFQ" -> "MLFQ";
            default -> throw new CpuSimulationException("Thuật toán không được hỗ trợ: " + raw, "algorithm");
        };
    }

    private static String parsePriorityMode(String raw, String fieldName) {
        if (raw == null || raw.isBlank()) {
            throw new CpuSimulationException("Chế độ ưu tiên không được để trống.", fieldName);
        }
        String trimmed = raw.trim();
        if ("Lower number = higher priority".equalsIgnoreCase(trimmed)) {
            return "Lower number = higher priority";
        }
        if ("Higher number = higher priority".equalsIgnoreCase(trimmed)) {
            return "Higher number = higher priority";
        }
        throw new CpuSimulationException(
                "Chế độ ưu tiên không hợp lệ: '" + raw + "'. Chỉ chấp nhận 'Lower number = higher priority' hoặc 'Higher number = higher priority'.",
                fieldName
        );
    }

    private static int parsePositiveIntStrict(String raw, String fieldName) {
        if (raw == null || raw.isBlank()) {
            throw new CpuSimulationException("Trường '" + fieldName + "' không được để trống.", fieldName);
        }
        int val;
        try {
            val = Integer.parseInt(raw.trim());
        } catch (NumberFormatException ex) {
            throw new CpuSimulationException("Giá trị '" + fieldName + "' không phải số nguyên hợp lệ: " + raw, fieldName);
        }
        if (val <= 0) {
            throw new CpuSimulationException("Giá trị '" + fieldName + "' phải > 0 (nhận được: " + val + ").", fieldName);
        }
        return val;
    }

    private static List<SnapshotProcess> validateAndCopyTasks(List<ProcessTask> inputTasks) {
        if (inputTasks == null || inputTasks.isEmpty()) {
            throw new CpuSimulationException("Danh sách tiến trình không được để trống.", "processes");
        }
        if (inputTasks.size() > CpuSchedulingBudget.MAX_PROCESSES) {
            throw new CpuSimulationException("Số lượng tiến trình vượt quá giới hạn tối đa: " + CpuSchedulingBudget.MAX_PROCESSES, "processes");
        }

        List<SnapshotProcess> result = new ArrayList<>(inputTasks.size());
        Set<String> uniqueNames = new HashSet<>();
        long totalBurst = 0;
        long maxArrival = 0;

        for (int i = 0; i < inputTasks.size(); i++) {
            ProcessTask p = inputTasks.get(i);
            String loc = "processes[" + i + "]";
            if (p == null) {
                throw new CpuSimulationException("Tiến trình tại vị trí " + i + " không được null.", loc);
            }
            validateProcessName(p.getName(), loc + ".name", uniqueNames);

            if (p.getArrival() < 0) {
                throw new CpuSimulationException("Arrival của " + p.getName() + " không được âm (" + p.getArrival() + ").", loc + ".arrival");
            }
            if (p.getBurst() <= 0) {
                throw new CpuSimulationException("Burst của " + p.getName() + " phải > 0 (" + p.getBurst() + ").", loc + ".burst");
            }

            totalBurst += p.getBurst();
            maxArrival = Math.max(maxArrival, p.getArrival());

            result.add(new SnapshotProcess(p.getName(), p.getArrival(), p.getBurst(), p.getPriority()));
        }

        if (totalBurst + maxArrival > CpuSchedulingBudget.MAX_TIMELINE) {
            throw new CpuSimulationException("Tổng thời gian mô phỏng vượt giới hạn 32-bit.", "processes");
        }

        return result;
    }

    private static List<SnapshotProcess> parseAndValidateJson(String json) {
        if (json == null || json.isBlank()) {
            throw new CpuSimulationException("Dữ liệu JSON không được để trống.", "processes");
        }
        InputSupport.checkSize(json);

        JsonElement root;
        try {
            root = InputSupport.parseJson(json);
        } catch (Exception ex) {
            throw new CpuSimulationException("JSON không hợp lệ: " + ex.getMessage(), "processes", ex);
        }

        if (!root.isJsonArray()) {
            throw new CpuSimulationException("Dữ liệu CPU phải là mảng JSON.", "processes");
        }

        JsonArray arr = root.getAsJsonArray();
        if (arr.isEmpty()) {
            throw new CpuSimulationException("Danh sách tiến trình không được để trống.", "processes");
        }
        if (arr.size() > CpuSchedulingBudget.MAX_PROCESSES) {
            throw new CpuSimulationException("Số lượng tiến trình vượt quá giới hạn tối đa: " + CpuSchedulingBudget.MAX_PROCESSES, "processes");
        }

        List<SnapshotProcess> result = new ArrayList<>(arr.size());
        Set<String> uniqueNames = new HashSet<>();
        long totalBurst = 0;
        long maxArrival = 0;

        for (int i = 0; i < arr.size(); i++) {
            JsonElement el = arr.get(i);
            String loc = "processes[" + i + "]";
            if (el == null || !el.isJsonObject()) {
                throw new CpuSimulationException(loc + " phải là một đối tượng JSON.", loc);
            }
            JsonObject obj = el.getAsJsonObject();

            String nameLoc = loc + ".name";
            if (!obj.has("name")) {
                throw new CpuSimulationException("Tên tiến trình tại " + nameLoc + " không được để trống.", nameLoc);
            }
            String name;
            try {
                name = InputSupport.string(obj.get("name"), nameLoc);
            } catch (Exception ex) {
                throw new CpuSimulationException(ex.getMessage(), nameLoc, ex);
            }
            validateProcessName(name, nameLoc, uniqueNames);

            String arrLoc = loc + ".arrival";
            if (!obj.has("arrival")) {
                throw new CpuSimulationException("Trường " + arrLoc + " không được để trống.", arrLoc);
            }
            int arrival;
            try {
                arrival = InputSupport.integer(obj.get("arrival"), arrLoc);
            } catch (Exception ex) {
                throw new CpuSimulationException(ex.getMessage(), arrLoc, ex);
            }
            if (arrival < 0) {
                throw new CpuSimulationException("Arrival của tiến trình '" + name + "' không được âm (" + arrival + ").", arrLoc);
            }

            String burstLoc = loc + ".burst";
            if (!obj.has("burst")) {
                throw new CpuSimulationException("Trường " + burstLoc + " không được để trống.", burstLoc);
            }
            int burst;
            try {
                burst = InputSupport.integer(obj.get("burst"), burstLoc);
            } catch (Exception ex) {
                throw new CpuSimulationException(ex.getMessage(), burstLoc, ex);
            }
            if (burst <= 0) {
                throw new CpuSimulationException("Burst của tiến trình '" + name + "' phải > 0 (" + burst + ").", burstLoc);
            }

            int priority = 1;
            String prioLoc = loc + ".priority";
            if (obj.has("priority")) {
                try {
                    priority = InputSupport.integer(obj.get("priority"), prioLoc);
                } catch (Exception ex) {
                    throw new CpuSimulationException(ex.getMessage(), prioLoc, ex);
                }
            }

            totalBurst += burst;
            maxArrival = Math.max(maxArrival, arrival);

            result.add(new SnapshotProcess(name, arrival, burst, priority));
        }

        if (totalBurst + maxArrival > CpuSchedulingBudget.MAX_TIMELINE) {
            throw new CpuSimulationException("Tổng thời gian mô phỏng vượt giới hạn timeline 32-bit.", "processes");
        }

        return result;
    }

    private static void validateProcessName(String name, String loc, Set<String> uniqueNames) {
        if (name == null || name.isBlank()) {
            throw new CpuSimulationException("Tên tiến trình tại " + loc + " không được để trống.", loc);
        }
        if (!name.equals(name.trim())) {
            throw new CpuSimulationException("Tên tiến trình không được chứa khoảng trắng ở đầu hoặc cuối: '" + name + "'.", loc);
        }
        if (name.contains("\n") || name.contains("\r")) {
            throw new CpuSimulationException("Tên tiến trình không được chứa ký tự xuống dòng: '" + name + "'.", loc);
        }
        if ("IDLE".equalsIgnoreCase(name.trim())) {
            throw new CpuSimulationException("Tên 'IDLE' là từ khóa được bảo lưu cho khoảng thời gian CPU rảnh rỗi.", loc);
        }
        if (!uniqueNames.add(name)) {
            throw new CpuSimulationException("Tên tiến trình bị trùng: " + name, loc);
        }
    }
}
