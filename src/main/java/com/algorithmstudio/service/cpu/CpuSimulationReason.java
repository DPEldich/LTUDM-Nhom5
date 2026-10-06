package com.algorithmstudio.service.cpu;

import java.io.Serializable;
import java.util.*;

/**
 * Structured scheduling decision explanation for an event.
 * Encapsulates reason codes and typed, strictly immutable context data for UI rendering and localization.
 * Guarantees deep immutability: all scalar values, nested lists, and nested maps are deeply frozen.
 */
public final class CpuSimulationReason implements Serializable {

    private final String code;
    private final String targetProcess;
    private final String secondaryProcess;
    private final int queueIndex;
    private final int remainingBurst;
    private final int quantum;
    private final int priority;
    private final String description;
    private final Map<String, Object> details;

    public CpuSimulationReason(
            String code,
            String targetProcess,
            String secondaryProcess,
            int queueIndex,
            int remainingBurst,
            int quantum,
            int priority,
            String description,
            Map<String, Object> details) {
        this.code = Objects.requireNonNull(code, "Reason code không được null.");
        this.targetProcess = targetProcess;
        this.secondaryProcess = secondaryProcess;
        this.queueIndex = queueIndex;
        this.remainingBurst = remainingBurst;
        this.quantum = quantum;
        this.priority = priority;
        this.description = description != null ? description : "";
        this.details = freezeDetails(details);
    }

    public String getCode() {
        return code;
    }

    public String getTargetProcess() {
        return targetProcess;
    }

    public String getSecondaryProcess() {
        return secondaryProcess;
    }

    public int getQueueIndex() {
        return queueIndex;
    }

    public int getRemainingBurst() {
        return remainingBurst;
    }

    public int getQuantum() {
        return quantum;
    }

    public int getPriority() {
        return priority;
    }

    public String getDescription() {
        return description;
    }

    public Map<String, Object> getDetails() {
        return details;
    }

    @Override
    public String toString() {
        return description;
    }

    // =========================================================================
    // Deep freezing helpers
    // =========================================================================

    private static Map<String, Object> freezeDetails(Map<String, Object> input) {
        if (input == null || input.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<String, Object> frozen = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : input.entrySet()) {
            String key = Objects.requireNonNull(entry.getKey(), "Key trong details không được null.");
            frozen.put(key, freezeValue(entry.getValue()));
        }
        return Collections.unmodifiableMap(frozen);
    }

    private static Object freezeValue(Object val) {
        if (val == null) {
            return null;
        }
        if (val instanceof String || val instanceof Boolean || val instanceof Character || val instanceof Enum<?>) {
            return val;
        }
        if (val instanceof Integer || val instanceof Long || val instanceof Double || val instanceof Float
                || val instanceof Short || val instanceof Byte || val instanceof java.math.BigDecimal || val instanceof java.math.BigInteger) {
            return val;
        }
        if (val instanceof Number num) {
            if (num instanceof java.util.concurrent.atomic.AtomicInteger) {
                return Integer.valueOf(num.intValue());
            }
            if (num instanceof java.util.concurrent.atomic.AtomicLong) {
                return Long.valueOf(num.longValue());
            }
            if (num instanceof java.util.concurrent.atomic.LongAdder) {
                return Long.valueOf(num.longValue());
            }
            if (num instanceof java.util.concurrent.atomic.DoubleAdder) {
                return Double.valueOf(num.doubleValue());
            }
            throw new IllegalArgumentException("Unsupported mutable number subclass: " + val.getClass().getName());
        }
        if (val.getClass().isArray()) {
            int length = java.lang.reflect.Array.getLength(val);
            List<Object> frozenList = new ArrayList<>(length);
            for (int i = 0; i < length; i++) {
                frozenList.add(freezeValue(java.lang.reflect.Array.get(val, i)));
            }
            return Collections.unmodifiableList(frozenList);
        }
        if (val instanceof List<?> list) {
            List<Object> frozenList = new ArrayList<>(list.size());
            for (Object item : list) {
                frozenList.add(freezeValue(item));
            }
            return Collections.unmodifiableList(frozenList);
        }
        if (val instanceof Map<?, ?> map) {
            Map<String, Object> frozenMap = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                String k = String.valueOf(entry.getKey());
                frozenMap.put(k, freezeValue(entry.getValue()));
            }
            return Collections.unmodifiableMap(frozenMap);
        }
        if (val instanceof Set<?> set) {
            List<Object> frozenList = new ArrayList<>(set.size());
            for (Object item : set) {
                frozenList.add(freezeValue(item));
            }
            return Collections.unmodifiableList(frozenList);
        }
        // Scalar fallback for any other object: convert to immutable string representation
        return val.toString();
    }

    // =========================================================================
    // Factory methods
    // =========================================================================

    public static CpuSimulationReason initialize() {
        return new CpuSimulationReason(
                "INITIALIZE",
                null,
                null,
                -1,
                -1,
                -1,
                -1,
                "Khởi tạo mô phỏng tại t=0 trước khi tiếp nhận tiến trình.",
                Collections.emptyMap()
        );
    }

    public static CpuSimulationReason arrival(String processName, int arrivalTime, int burst, int priority, int queueIndex) {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("arrival", arrivalTime);
        details.put("burst", burst);
        details.put("priority", priority);
        if (queueIndex >= 0) {
            details.put("queue", queueIndex);
        }
        String desc = queueIndex >= 0
                ? "Tiến trình " + processName + " đến tại t=" + arrivalTime + " (burst=" + burst + "), vào hàng đợi Q" + queueIndex + "."
                : "Tiến trình " + processName + " đến tại t=" + arrivalTime + " (burst=" + burst + "), vào hàng đợi sẵn sàng.";
        return new CpuSimulationReason(
                "ARRIVAL",
                processName,
                null,
                queueIndex,
                burst,
                -1,
                priority,
                desc,
                details
        );
    }

    public static CpuSimulationReason fcfsDispatch(String processName, int arrival, int inputIndex) {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("arrival", arrival);
        details.put("inputIndex", inputIndex);
        return new CpuSimulationReason(
                "FCFS_DISPATCH",
                processName,
                null,
                -1,
                -1,
                -1,
                -1,
                "FCFS: Chọn " + processName + " theo thứ tự đến sớm nhất (arrival=" + arrival + ").",
                details
        );
    }

    public static CpuSimulationReason sjfDispatch(String processName, int burst, int arrival, int inputIndex, boolean tieBroken) {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("burst", burst);
        details.put("arrival", arrival);
        details.put("inputIndex", inputIndex);
        details.put("tieBroken", tieBroken);
        String desc = tieBroken
                ? "SJF: Chọn " + processName + " có burst ngắn nhất (" + burst + "), giải quyết hòa theo thời điểm đến (" + arrival + ")."
                : "SJF: Chọn " + processName + " có burst ngắn nhất (" + burst + ").";
        return new CpuSimulationReason(
                "SJF_DISPATCH",
                processName,
                null,
                -1,
                burst,
                -1,
                -1,
                desc,
                details
        );
    }

    public static CpuSimulationReason priorityDispatch(String processName, int priority, String mode, int arrival, int inputIndex, boolean tieBroken) {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("priority", priority);
        details.put("mode", mode);
        details.put("arrival", arrival);
        details.put("inputIndex", inputIndex);
        details.put("tieBroken", tieBroken);
        String desc = "Priority: Chọn " + processName + " có độ ưu tiên cao nhất (" + priority + ") theo chế độ " + mode + ".";
        if (tieBroken) {
            desc += " Giải quyết hòa theo thời điểm đến (" + arrival + ").";
        }
        return new CpuSimulationReason(
                "PRIORITY_DISPATCH",
                processName,
                null,
                -1,
                -1,
                -1,
                priority,
                desc,
                details
        );
    }

    public static CpuSimulationReason rrDispatch(String processName, int slice, int remainingBurst) {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("slice", slice);
        details.put("remainingBurst", remainingBurst);
        return new CpuSimulationReason(
                "RR_DISPATCH",
                processName,
                null,
                -1,
                remainingBurst,
                slice,
                -1,
                "Round Robin: Chọn " + processName + " ở đầu hàng đợi, cấp quantum " + slice + " (remaining=" + remainingBurst + ").",
                details
        );
    }

    public static CpuSimulationReason rrQuantumExpired(String processName, int remainingBurst) {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("remainingBurst", remainingBurst);
        return new CpuSimulationReason(
                "RR_QUANTUM_EXPIRED",
                processName,
                null,
                -1,
                remainingBurst,
                -1,
                -1,
                "Round Robin: " + processName + " hết thời lượng quantum (còn lại remaining=" + remainingBurst + ").",
                details
        );
    }

    public static CpuSimulationReason rrRequeue(String processName, int remainingBurst) {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("remainingBurst", remainingBurst);
        return new CpuSimulationReason(
                "RR_REQUEUE",
                processName,
                null,
                -1,
                remainingBurst,
                -1,
                -1,
                "Round Robin: Đưa " + processName + " về cuối hàng đợi sẵn sàng (sau các tiến trình vừa đến).",
                details
        );
    }

    public static CpuSimulationReason srtfDispatch(String processName, int remainingBurst, int arrival, int inputIndex, boolean tieBroken) {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("remainingBurst", remainingBurst);
        details.put("arrival", arrival);
        details.put("inputIndex", inputIndex);
        details.put("tieBroken", tieBroken);
        String desc = tieBroken
                ? "SRTF: Chọn " + processName + " có thời gian còn lại ngắn nhất (remaining=" + remainingBurst + "), giải quyết hòa theo arrival (" + arrival + ")."
                : "SRTF: Chọn " + processName + " có thời gian còn lại ngắn nhất (remaining=" + remainingBurst + ").";
        return new CpuSimulationReason(
                "SRTF_DISPATCH",
                processName,
                null,
                -1,
                remainingBurst,
                -1,
                -1,
                desc,
                details
        );
    }

    public static CpuSimulationReason srtfPreempt(String runningName, int runningRemaining, String incomingName, int incomingRemaining) {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("runningRemaining", runningRemaining);
        details.put("incomingRemaining", incomingRemaining);
        return new CpuSimulationReason(
                "SRTF_PREEMPT",
                runningName,
                incomingName,
                -1,
                runningRemaining,
                -1,
                -1,
                "SRTF: Tiến trình mới " + incomingName + " (remaining=" + incomingRemaining + ") ngắt "
                        + runningName + " (remaining=" + runningRemaining + "); " + runningName + " quay lại hàng đợi.",
                details
        );
    }

    public static CpuSimulationReason srtfEqualRetain(String runningName, int runningRemaining, String incomingName, int incomingRemaining) {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("runningRemaining", runningRemaining);
        details.put("incomingRemaining", incomingRemaining);
        return new CpuSimulationReason(
                "SRTF_EQUAL_RETAIN",
                runningName,
                incomingName,
                -1,
                runningRemaining,
                -1,
                -1,
                "SRTF: Tiến trình mới " + incomingName + " có remaining bằng tiến trình đang chạy "
                        + runningName + " (" + incomingRemaining + "); giữ nguyên tiến trình đang chạy.",
                details
        );
    }

    public static CpuSimulationReason mlfqDispatch(String processName, int queueIndex, int slice, int remainingBurst) {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("queueIndex", queueIndex);
        details.put("slice", slice);
        details.put("remainingBurst", remainingBurst);
        return new CpuSimulationReason(
                "MLFQ_DISPATCH",
                processName,
                null,
                queueIndex,
                remainingBurst,
                slice,
                -1,
                "MLFQ: Chọn " + processName + " từ hàng đợi ưu tiên cao nhất Q" + queueIndex
                        + ", cấp quantum " + slice + " (remaining=" + remainingBurst + ").",
                details
        );
    }

    public static CpuSimulationReason mlfqPreemptHigherArrival(String runningName, int queueIndex, int remainingQuantum, String incomingName) {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("queueIndex", queueIndex);
        details.put("remainingQuantum", remainingQuantum);
        details.put("incomingProcess", incomingName);
        return new CpuSimulationReason(
                "MLFQ_HIGHER_QUEUE_PREEMPT",
                runningName,
                incomingName,
                queueIndex,
                -1,
                remainingQuantum,
                -1,
                "MLFQ: Tiến trình " + incomingName + " đến Q0 ngắt " + runningName + " đang chạy ở Q" + queueIndex
                        + "; " + runningName + " giữ quantum còn lại (" + remainingQuantum + ") và đưa về đầu Q" + queueIndex + ".",
                details
        );
    }

    public static CpuSimulationReason mlfqQuantumExpired(String processName, int queueIndex, int remainingBurst) {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("queueIndex", queueIndex);
        details.put("remainingBurst", remainingBurst);
        return new CpuSimulationReason(
                "MLFQ_QUANTUM_EXPIRED",
                processName,
                null,
                queueIndex,
                remainingBurst,
                -1,
                -1,
                "MLFQ: " + processName + " hết quantum tại Q" + queueIndex + " (remaining=" + remainingBurst + ").",
                details
        );
    }

    public static CpuSimulationReason mlfqDemote(String processName, int fromQueue, int toQueue, int newQuantum) {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("fromQueue", fromQueue);
        details.put("toQueue", toQueue);
        details.put("newQuantum", newQuantum);
        return new CpuSimulationReason(
                "MLFQ_DEMOTE",
                processName,
                null,
                toQueue,
                -1,
                newQuantum,
                -1,
                "MLFQ: Hạ " + processName + " từ Q" + fromQueue + " xuống Q" + toQueue + ", cấp quantum " + newQuantum + ".",
                details
        );
    }

    public static CpuSimulationReason mlfqQ2Requeue(String processName, int remainingBurst, int quantum) {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("queueIndex", 2);
        details.put("remainingBurst", remainingBurst);
        details.put("quantum", quantum);
        return new CpuSimulationReason(
                "MLFQ_Q2_REQUEUE",
                processName,
                null,
                2,
                remainingBurst,
                quantum,
                -1,
                "MLFQ: " + processName + " hết quantum tại Q2, đưa về cuối Q2 theo cơ chế Round Robin (cấp lại quantum " + quantum + ").",
                details
        );
    }

    public static CpuSimulationReason mlfqBoost(int countBoosted, int boostMilestone) {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("countBoosted", countBoosted);
        details.put("boostMilestone", boostMilestone);
        return new CpuSimulationReason(
                "MLFQ_BOOST",
                null,
                null,
                0,
                -1,
                -1,
                -1,
                "MLFQ: Mốc nâng độ ưu tiên định kỳ tại t=" + boostMilestone + "; chuyển " + countBoosted
                        + " tiến trình về Q0 và đặt lại quantum.",
                details
        );
    }

    public static CpuSimulationReason complete(String processName, int completionTime, int turnaroundTime, int waitingTime) {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("completionTime", completionTime);
        details.put("turnaroundTime", turnaroundTime);
        details.put("waitingTime", waitingTime);
        return new CpuSimulationReason(
                "COMPLETE",
                processName,
                null,
                -1,
                0,
                -1,
                -1,
                "Tiến trình " + processName + " hoàn tất tại t=" + completionTime + " (TAT=" + turnaroundTime + ", WT=" + waitingTime + ").",
                details
        );
    }

    public static CpuSimulationReason idleStart(int currentTime, int nextEventTime) {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("idleStart", currentTime);
        details.put("nextEventTime", nextEventTime);
        return new CpuSimulationReason(
                "IDLE_START",
                null,
                null,
                -1,
                -1,
                -1,
                -1,
                "CPU rảnh rỗi từ t=" + currentTime + " (chờ sự kiện tiếp theo tại t=" + nextEventTime + ").",
                details
        );
    }

    public static CpuSimulationReason idleEnd(int currentTime) {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("currentTime", currentTime);
        return new CpuSimulationReason(
                "IDLE_END",
                null,
                null,
                -1,
                -1,
                -1,
                -1,
                "Kết thúc khoảng CPU rảnh rỗi tại t=" + currentTime + "; tiếp nhận tiến trình mới.",
                details
        );
    }

    public static CpuSimulationReason nonPreemptiveRetain(
            String policyName,
            String runningName,
            int remainingBurst,
            int priority,
            boolean isLowerNumberHigher) {
        String code = "NON_PREEMPTIVE_RETAIN";
        String modeStr = isLowerNumberHigher ? "Lower number = higher priority" : "Higher number = higher priority";
        String desc = switch (policyName) {
            case "FCFS" -> String.format(
                    "Tiến trình %s tiếp tục thực thi (FCFS không độc quyền, còn %d ms burst).",
                    runningName, remainingBurst);
            case "SJF" -> String.format(
                    "Tiến trình %s tiếp tục thực thi (SJF không độc quyền không bị ngắt giữa chừng, còn %d ms burst).",
                    runningName, remainingBurst);
            case "Priority" -> String.format(
                    "Tiến trình %s tiếp tục thực thi (Priority không độc quyền không bị ngắt, chế độ: %s, còn %d ms burst).",
                    runningName, modeStr, remainingBurst);
            default -> String.format(
                    "Tiến trình %s tiếp tục thực thi (thuật toán không độc quyền %s, còn %d ms burst).",
                    runningName, policyName, remainingBurst);
        };
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("policy", policyName);
        details.put("runningProcess", runningName);
        details.put("remainingBurst", remainingBurst);
        details.put("priority", priority);
        details.put("priorityMode", modeStr);
        return new CpuSimulationReason(
                code,
                runningName,
                null,
                -1,
                remainingBurst,
                -1,
                priority,
                desc,
                details
        );
    }

    public static CpuSimulationReason rrRetain(
            String runningName,
            int remainingQuantum,
            int remainingBurst) {
        String code = "RR_RETAIN";
        String desc = String.format(
                "Tiến trình %s tiếp tục thực thi (chưa hết quantum, còn %d ms quantum, %d ms burst).",
                runningName, remainingQuantum, remainingBurst);
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("runningProcess", runningName);
        details.put("remainingQuantum", remainingQuantum);
        details.put("remainingBurst", remainingBurst);
        return new CpuSimulationReason(
                code,
                runningName,
                null,
                -1,
                remainingBurst,
                remainingQuantum,
                -1,
                desc,
                details
        );
    }
}
