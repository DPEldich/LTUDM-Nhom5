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
 * Deep immutable snapshot of committed CPU scheduling data for algorithm comparison.
 * Encapsulates the verified process workload alongside all required algorithm configurations:
 * Round Robin quantum, Priority interpretation mode, and MLFQ multi-queue parameters (Q0, Q1, Q2, boost).
 *
 * <p>Invariants:
 * <ul>
 *   <li>Immutable: Neither mutation of the original inputs nor mutation of generated requests
 *       or getter returns affects the internal state.</li>
 *   <li>Validation: Enforces field-specific positive integer and priority mode validation
 *       across ALL configuration parameters regardless of any currently selected algorithm.
 *       Invalid strings and null configurations never silently default to fallback values.</li>
 *   <li>Process count: Enforces a minimum of 4 processes and normal input constraints
 *       (unique, non-blank names, reserved "IDLE" keyword rejection, non-negative arrival,
 *       strictly positive burst, 32-bit timeline budget, max 1,000 processes matching
 *       {@link CpuSchedulingBudget#MAX_PROCESSES}).</li>
 * </ul>
 */
public final class CpuComparisonSnapshot implements Serializable {

    public static final int DEFAULT_QUANTUM = 3;
    public static final String DEFAULT_PRIORITY_MODE = "Lower number = higher priority";
    public static final int DEFAULT_MLFQ_Q0 = 2;
    public static final int DEFAULT_MLFQ_Q1 = 4;
    public static final int DEFAULT_MLFQ_Q2 = 8;
    public static final int DEFAULT_MLFQ_BOOST = 20;

    public static final List<String> STABLE_ALGORITHMS = Collections.unmodifiableList(List.of(
            "FCFS", "SJF", "Priority", "RR", "SRTF", "MLFQ"
    ));

    /**
     * Immutable value representation of an input process within the snapshot.
     */
    public record SnapshotProcess(String name, int arrival, int burst, int priority) implements Serializable {
        public SnapshotProcess {
            Objects.requireNonNull(name, "Tên tiến trình không được null.");
        }

        public ProcessTask toProcessTask() {
            return new ProcessTask(name, arrival, burst, priority);
        }
    }

    private final List<SnapshotProcess> processes;
    private final int quantum;
    private final String priorityMode;
    private final int mlfqQ0;
    private final int mlfqQ1;
    private final int mlfqQ2;
    private final int mlfqBoost;

    private CpuComparisonSnapshot(
            List<SnapshotProcess> processes,
            int quantum,
            String priorityMode,
            int mlfqQ0,
            int mlfqQ1,
            int mlfqQ2,
            int mlfqBoost) {
        this.processes = Collections.unmodifiableList(new ArrayList<>(processes));
        this.quantum = quantum;
        this.priorityMode = priorityMode;
        this.mlfqQ0 = mlfqQ0;
        this.mlfqQ1 = mlfqQ1;
        this.mlfqQ2 = mlfqQ2;
        this.mlfqBoost = mlfqBoost;
    }

    // =============================================================================================
    // Factory / Capture methods
    // =============================================================================================

    /**
     * Captures a snapshot from canonical JSON using the default UI configuration:
     * quantum=3, priorityMode="Lower number = higher priority", Q0=2, Q1=4, Q2=8, boost=20.
     * Convenience factory intended for tests and default workflows.
     */
    public static CpuComparisonSnapshot captureFromCanonicalJson(String canonicalJson) {
        return capture(
                canonicalJson,
                String.valueOf(DEFAULT_QUANTUM),
                DEFAULT_PRIORITY_MODE,
                String.valueOf(DEFAULT_MLFQ_Q0),
                String.valueOf(DEFAULT_MLFQ_Q1),
                String.valueOf(DEFAULT_MLFQ_Q2),
                String.valueOf(DEFAULT_MLFQ_BOOST)
        );
    }

    /**
     * Synonym for {@link #captureFromCanonicalJson(String)}.
     */
    public static CpuComparisonSnapshot capture(String canonicalJson) {
        return captureFromCanonicalJson(canonicalJson);
    }

    /**
     * Strict capture factory accepting canonical JSON and ALL raw configuration strings.
     * Every field is strictly validated: null or invalid strings (empty, negative, non-numeric)
     * fail immediately with field context.
     */
    public static CpuComparisonSnapshot capture(
            String canonicalJson,
            String rawQuantum,
            String rawPriorityMode,
            String rawQ0,
            String rawQ1,
            String rawQ2,
            String rawBoost) {

        int q = parsePositiveIntStrict(rawQuantum, "quantum");
        String pMode = parsePriorityModeStrict(rawPriorityMode, "priorityMode");
        int q0 = parsePositiveIntStrict(rawQ0, "mlfqQ0");
        int q1 = parsePositiveIntStrict(rawQ1, "mlfqQ1");
        int q2 = parsePositiveIntStrict(rawQ2, "mlfqQ2");
        int boost = parsePositiveIntStrict(rawBoost, "mlfqBoost");

        List<SnapshotProcess> procList = parseAndValidateJson(canonicalJson);

        return new CpuComparisonSnapshot(procList, q, pMode, q0, q1, q2, boost);
    }

    /**
     * Creates a snapshot from an existing list of ProcessTask and explicit validated primitive configs.
     * Defensively copies each process task to guarantee immutability.
     */
    public static CpuComparisonSnapshot fromProcesses(
            List<ProcessTask> tasks,
            int quantum,
            String priorityMode,
            int mlfqQ0,
            int mlfqQ1,
            int mlfqQ2,
            int mlfqBoost) {

        if (quantum <= 0) {
            throw new CpuComparisonException("Giá trị quantum phải > 0: " + quantum, "quantum");
        }
        String pMode = parsePriorityModeStrict(priorityMode, "priorityMode");
        if (mlfqQ0 <= 0) {
            throw new CpuComparisonException("Quantum Q0 của MLFQ phải > 0: " + mlfqQ0, "mlfqQ0");
        }
        if (mlfqQ1 <= 0) {
            throw new CpuComparisonException("Quantum Q1 của MLFQ phải > 0: " + mlfqQ1, "mlfqQ1");
        }
        if (mlfqQ2 <= 0) {
            throw new CpuComparisonException("Quantum Q2 của MLFQ phải > 0: " + mlfqQ2, "mlfqQ2");
        }
        if (mlfqBoost <= 0) {
            throw new CpuComparisonException("Chu kỳ boost của MLFQ phải > 0: " + mlfqBoost, "mlfqBoost");
        }

        List<SnapshotProcess> procList = validateAndCopyProcesses(tasks);

        return new CpuComparisonSnapshot(procList, quantum, pMode, mlfqQ0, mlfqQ1, mlfqQ2, mlfqBoost);
    }

    // =============================================================================================
    // Request creation
    // =============================================================================================

    /**
     * Creates a fresh, deep CpuRequest for the specified algorithm.
     * Mutating the returned request or its processes does NOT affect the snapshot or subsequent calls.
     */
    public CpuRequest createRequestFor(String algorithmId) {
        String normAlg = normalizeAlgorithmId(algorithmId);
        List<ProcessTask> deepCopiedTasks = new ArrayList<>(processes.size());
        for (SnapshotProcess p : processes) {
            deepCopiedTasks.add(p.toProcessTask());
        }
        return new CpuRequest(
                normAlg,
                quantum,
                priorityMode,
                deepCopiedTasks,
                mlfqQ0,
                mlfqQ1,
                mlfqQ2,
                mlfqBoost
        );
    }

    /**
     * Creates fresh deep CpuRequests for all 6 canonical algorithms in fixed stable order:
     * FCFS, SJF, Priority, RR, SRTF, MLFQ.
     */
    public List<CpuRequest> createAllRequests() {
        List<CpuRequest> list = new ArrayList<>(STABLE_ALGORITHMS.size());
        for (String alg : STABLE_ALGORITHMS) {
            list.add(createRequestFor(alg));
        }
        return list;
    }

    // =============================================================================================
    // Getters (defensive copying)
    // =============================================================================================

    /**
     * Returns a freshly created list of ProcessTask instances.
     * Callers can freely mutate this list or individual tasks without altering the snapshot.
     */
    public List<ProcessTask> getProcesses() {
        List<ProcessTask> copy = new ArrayList<>(processes.size());
        for (SnapshotProcess p : processes) {
            copy.add(p.toProcessTask());
        }
        return copy;
    }

    /**
     * Returns an unmodifiable list of immutable value process records.
     */
    public List<SnapshotProcess> getSnapshotProcesses() {
        return processes;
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

    // =============================================================================================
    // Internal Validation Helpers
    // =============================================================================================

    public static String normalizeAlgorithmId(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new CpuComparisonException("Thuật toán không được để trống.", "algorithm");
        }
        String trimmed = raw.trim().toUpperCase();
        return switch (trimmed) {
            case "FCFS" -> "FCFS";
            case "SJF" -> "SJF";
            case "PRIORITY" -> "Priority";
            case "RR", "ROUND ROBIN", "ROUND_ROBIN" -> "RR";
            case "SRTF" -> "SRTF";
            case "MLFQ" -> "MLFQ";
            default -> throw new CpuComparisonException("Thuật toán không được hỗ trợ: " + raw, "algorithm");
        };
    }

    private static int parsePositiveIntStrict(String raw, String fieldName) {
        if (raw == null) {
            throw new CpuComparisonException("Trường '" + fieldName + "' không được null.", fieldName);
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            throw new CpuComparisonException("Trường '" + fieldName + "' không được để trống.", fieldName);
        }
        if (!trimmed.matches("[+-]?\\d+")) {
            throw new CpuComparisonException("Giá trị '" + fieldName + "' không hợp lệ: '" + raw + "'. Phải là số nguyên.", fieldName);
        }
        int val;
        try {
            val = Integer.parseInt(trimmed);
        } catch (NumberFormatException ex) {
            throw new CpuComparisonException("Giá trị '" + fieldName + "' vượt quá phạm vi số nguyên 32-bit: '" + raw + "'.", fieldName);
        }
        if (val <= 0) {
            throw new CpuComparisonException("Giá trị '" + fieldName + "' phải > 0 (nhận được: " + val + ").", fieldName);
        }
        return val;
    }

    private static String parsePriorityModeStrict(String raw, String fieldName) {
        if (raw == null) {
            throw new CpuComparisonException("Trường '" + fieldName + "' không được null.", fieldName);
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            throw new CpuComparisonException("Trường '" + fieldName + "' không được để trống.", fieldName);
        }
        if ("Lower number = higher priority".equalsIgnoreCase(trimmed)) {
            return "Lower number = higher priority";
        }
        if ("Higher number = higher priority".equalsIgnoreCase(trimmed)) {
            return "Higher number = higher priority";
        }
        throw new CpuComparisonException(
                "Chế độ ưu tiên không hợp lệ: '" + raw + "'. Chỉ chấp nhận 'Lower number = higher priority' hoặc 'Higher number = higher priority'.",
                fieldName
        );
    }

    private static List<SnapshotProcess> parseAndValidateJson(String json) {
        if (json == null || json.isBlank()) {
            throw new CpuComparisonException("Dữ liệu JSON không được để trống.", "processes");
        }
        InputSupport.checkSize(json);

        JsonElement root;
        try {
            root = InputSupport.parseJson(json);
        } catch (Exception ex) {
            throw new CpuComparisonException("JSON không hợp lệ: " + ex.getMessage(), "processes", ex);
        }

        if (!root.isJsonArray()) {
            throw new CpuComparisonException("Dữ liệu CPU phải là mảng JSON.", "processes");
        }

        JsonArray arr = root.getAsJsonArray();
        if (arr.size() < 4) {
            throw new CpuComparisonException("Cần tối thiểu 4 tiến trình (hiện có: " + arr.size() + ").", "processes");
        }
        if (arr.size() > CpuSchedulingBudget.MAX_PROCESSES) {
            throw new CpuComparisonException("Số lượng tiến trình vượt quá giới hạn tối đa: " + CpuSchedulingBudget.MAX_PROCESSES, "processes");
        }

        List<SnapshotProcess> result = new ArrayList<>(arr.size());
        Set<String> uniqueNames = new HashSet<>();
        long totalBurst = 0;
        long maxArrival = 0;

        for (int i = 0; i < arr.size(); i++) {
            JsonElement el = arr.get(i);
            String loc = "processes[" + i + "]";
            if (el == null || !el.isJsonObject()) {
                throw new CpuComparisonException(loc + " phải là một đối tượng JSON.", loc);
            }
            JsonObject obj = el.getAsJsonObject();

            // 1. Process Name (strict string using InputSupport.string, rejecting numeric/bool/array/null)
            String nameLoc = loc + ".name";
            if (!obj.has("name")) {
                throw new CpuComparisonException("Tên tiến trình tại " + nameLoc + " không được để trống.", nameLoc);
            }
            String name;
            try {
                name = InputSupport.string(obj.get("name"), nameLoc);
            } catch (Exception ex) {
                throw CpuComparisonException.forField(ex.getMessage(), nameLoc, ex);
            }
            validateProcessName(name, nameLoc, uniqueNames);

            // 2. Arrival (strict integer using InputSupport.integer)
            String arrLoc = loc + ".arrival";
            if (!obj.has("arrival")) {
                throw new CpuComparisonException("Trường " + arrLoc + " không được để trống.", arrLoc);
            }
            int arrival;
            try {
                arrival = InputSupport.integer(obj.get("arrival"), arrLoc);
            } catch (Exception ex) {
                throw CpuComparisonException.forField(ex.getMessage(), arrLoc, ex);
            }
            if (arrival < 0) {
                throw new CpuComparisonException("Arrival của tiến trình '" + name + "' không được âm (" + arrival + ").", arrLoc);
            }

            // 3. Burst (strict integer using InputSupport.integer)
            String burstLoc = loc + ".burst";
            if (!obj.has("burst")) {
                throw new CpuComparisonException("Trường " + burstLoc + " không được để trống.", burstLoc);
            }
            int burst;
            try {
                burst = InputSupport.integer(obj.get("burst"), burstLoc);
            } catch (Exception ex) {
                throw CpuComparisonException.forField(ex.getMessage(), burstLoc, ex);
            }
            if (burst <= 0) {
                throw new CpuComparisonException("Burst của tiến trình '" + name + "' phải > 0 (" + burst + ").", burstLoc);
            }

            // 4. Priority: Missing priority defaults to 1; explicit null or invalid fails!
            String prioLoc = loc + ".priority";
            int priority = 1;
            if (obj.has("priority")) {
                try {
                    priority = InputSupport.integer(obj.get("priority"), prioLoc);
                } catch (Exception ex) {
                    throw CpuComparisonException.forField(ex.getMessage(), prioLoc, ex);
                }
            }

            totalBurst += burst;
            maxArrival = Math.max(maxArrival, arrival);

            result.add(new SnapshotProcess(name, arrival, burst, priority));
        }

        if (totalBurst + maxArrival > CpuSchedulingBudget.MAX_TIMELINE) {
            throw new CpuComparisonException("Tổng thời gian mô phỏng vượt giới hạn timeline 32-bit.", "processes");
        }

        return result;
    }

    private static List<SnapshotProcess> validateAndCopyProcesses(List<ProcessTask> inputTasks) {
        if (inputTasks == null || inputTasks.size() < 4) {
            int sz = inputTasks == null ? 0 : inputTasks.size();
            throw new CpuComparisonException("Cần tối thiểu 4 tiến trình (hiện có: " + sz + ").", "processes");
        }
        if (inputTasks.size() > CpuSchedulingBudget.MAX_PROCESSES) {
            throw new CpuComparisonException("Số lượng tiến trình vượt quá giới hạn tối đa: " + CpuSchedulingBudget.MAX_PROCESSES, "processes");
        }

        List<SnapshotProcess> result = new ArrayList<>(inputTasks.size());
        Set<String> uniqueNames = new HashSet<>();
        long totalBurst = 0;
        long maxArrival = 0;

        for (int i = 0; i < inputTasks.size(); i++) {
            ProcessTask p = inputTasks.get(i);
            String loc = "processes[" + i + "]";
            if (p == null) {
                throw new CpuComparisonException("Tiến trình tại vị trí " + i + " không được null.", loc);
            }
            validateProcessName(p.getName(), loc + ".name", uniqueNames);

            if (p.getArrival() < 0) {
                throw new CpuComparisonException("Arrival của " + p.getName() + " không được âm (" + p.getArrival() + ").", loc + ".arrival");
            }
            if (p.getBurst() <= 0) {
                throw new CpuComparisonException("Burst của " + p.getName() + " phải > 0 (" + p.getBurst() + ").", loc + ".burst");
            }

            totalBurst += p.getBurst();
            maxArrival = Math.max(maxArrival, p.getArrival());

            result.add(new SnapshotProcess(p.getName(), p.getArrival(), p.getBurst(), p.getPriority()));
        }

        if (totalBurst + maxArrival > CpuSchedulingBudget.MAX_TIMELINE) {
            throw new CpuComparisonException("Tổng thời gian mô phỏng vượt giới hạn timeline 32-bit.", "processes");
        }

        return result;
    }

    private static void validateProcessName(String name, String loc, Set<String> uniqueNames) {
        if (name == null || name.isBlank()) {
            throw new CpuComparisonException("Tên tiến trình tại " + loc + " không được để trống.", loc);
        }
        if (!name.equals(name.trim())) {
            throw new CpuComparisonException("Tên tiến trình không được chứa khoảng trắng ở đầu hoặc cuối: '" + name + "'.", loc);
        }
        if (name.contains("\n") || name.contains("\r")) {
            throw new CpuComparisonException("Tên tiến trình không được chứa ký tự xuống dòng: '" + name + "'.", loc);
        }
        if ("IDLE".equalsIgnoreCase(name.trim())) {
            throw new CpuComparisonException("Tên 'IDLE' là từ khóa được bảo lưu cho khoảng thời gian CPU rảnh rỗi.", loc);
        }
        if (!uniqueNames.add(name)) {
            throw new CpuComparisonException("Tên tiến trình bị trùng: " + name, loc);
        }
    }
}
