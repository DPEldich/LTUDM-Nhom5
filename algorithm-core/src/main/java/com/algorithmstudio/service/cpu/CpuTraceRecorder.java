package com.algorithmstudio.service.cpu;

import com.algorithmstudio.model.CpuResponse;

import java.util.*;

/**
 * Internal trace recorder hooked directly into CpuSchedulingEngine execution paths.
 * Records atomic milestone frames, events, sparse state deltas, sparse queue operations,
 * and periodic checkpoints while strictly enforcing resource budgets and thread interruption.
 */
public final class CpuTraceRecorder {

    public static final int MAX_FRAMES = 10_000;
    public static final int MAX_OPERATIONS = 100_000;
    public static final int MAX_CHECKPOINT_CELLS = 200_000;
    public static final long MAX_REASON_CHARACTERS = 4_000_000L;
    public static final int CHECKPOINT_INTERVAL = 128;



    public static final long MAX_WIRE_PAYLOAD_BYTES = 16_777_171L;

    private final CpuSimulationSnapshot snapshot;
    private final List<CpuSimulationFrame> frames = new ArrayList<>();
    private final List<CpuSimulationCheckpoint> checkpoints = new ArrayList<>();
    private final Map<String, CpuSimulationProcessSnapshot> latestStates = new LinkedHashMap<>();

    // Working queue state for computing sparse queue deltas
    private final Deque<String> currentReadyQueue = new ArrayDeque<>();
    @SuppressWarnings("unchecked")
    private final Deque<String>[] currentMlfqQueues = new Deque[3];

    private final List<CpuSimulationEvent> pendingEvents = new ArrayList<>();
    private final List<CpuSimulationQueueOperation> pendingQueueOps = new ArrayList<>();
    private int pendingOperations = 0;
    private int totalOperations = 0;
    private int totalCheckpointCells = 0;
    private long pendingReasonCharacters = 0L;
    private long totalReasonCharacters = 0L;
    private long estimatedWireBytes = 256L;

    public static long estimateJsonUtf8(String s) {
        if (s == null) return 4L;
        long len = 2L; // quotes
        int n = s.length();
        for (int i = 0; i < n; i++) {
            char c = s.charAt(i);
            if (c == '"' || c == '\\' || c == '/' || c == '\b' || c == '\f' || c == '\n' || c == '\r' || c == '\t') {
                len += 2L;
            } else if (c < 0x20 || c == '\u2028' || c == '\u2029') {
                len += 6L;
            } else if (c <= 0x7F) {
                len += 1L;
            } else if (c <= 0x7FF) {
                len += 2L;
            } else if (Character.isHighSurrogate(c) && i + 1 < n && Character.isLowSurrogate(s.charAt(i + 1))) {
                len += 4L;
                i++;
            } else {
                len += 3L;
            }
        }
        return len;
    }

    public CpuTraceRecorder(CpuSimulationSnapshot snapshot) {
        this.snapshot = Objects.requireNonNull(snapshot, "Snapshot không được null.");
        this.currentMlfqQueues[0] = new ArrayDeque<>();
        this.currentMlfqQueues[1] = new ArrayDeque<>();
        this.currentMlfqQueues[2] = new ArrayDeque<>();
    }

    /**
     * Initializes Frame 0: Baseline pre-admission state at t=0 before any arrivals are accepted.
     */
    public void initFrame0(List<ProcessWorkingState> initialProcesses) throws InterruptedException {
        checkInterrupted();

        if (frames.size() >= MAX_FRAMES) {
            throw new CpuSimulationException("Số lượng khung hình mô phỏng vượt quá ngân sách cho phép: " + MAX_FRAMES);
        }

        // Incremental wire calculation for initial state before allocating collections
        long initWire = 2048L;
        if (snapshot.getSnapshotProcesses() != null) {
            for (CpuSimulationSnapshot.SnapshotProcess p : snapshot.getSnapshotProcesses()) {
                // Snapshot input plus final metrics; Gantt names are reserved per frame below.
                initWire += 2L * estimateJsonUtf8(p.name()) + 512L;
            }
        }
        for (ProcessWorkingState p : initialProcesses) {
            initWire += estimateJsonUtf8(p.getName()) * 3L + 768L; // checkpoint key + name + delta
        }
        if (estimatedWireBytes + initWire > MAX_WIRE_PAYLOAD_BYTES) {
            throw new CpuSimulationException("Kích thước dữ liệu mô phỏng CPU vượt quá giới hạn tối đa cho phép (" +
                    MAX_WIRE_PAYLOAD_BYTES + " bytes tải trọng + 45 bytes mã hóa dây <= 16 MiB).");
        }
        estimatedWireBytes += initWire;

        Map<String, CpuSimulationProcessSnapshot> preArrivalMap = new LinkedHashMap<>();
        for (ProcessWorkingState p : initialProcesses) {
            CpuSimulationProcessSnapshot s = new CpuSimulationProcessSnapshot(
                    p.getName(),
                    p.getArrival(),
                    p.getBurst(),
                    p.getPriority(),
                    p.getBurst(),
                    CpuSimulationProcessStatus.NOT_ARRIVED,
                    p.getCurrentQueue(),
                    0,
                    -1,
                    -1
            );
            preArrivalMap.put(p.getName(), s);
            latestStates.put(p.getName(), s);
        }

        int cp0Cells = preArrivalMap.size();
        if (totalCheckpointCells + cp0Cells > MAX_CHECKPOINT_CELLS) {
            throw new CpuSimulationException("Số lượng ô trạng thái checkpoint vượt quá ngân sách cho phép: " + MAX_CHECKPOINT_CELLS);
        }

        // Checkpoint 0
        CpuSimulationCheckpoint cp0 = new CpuSimulationCheckpoint(
                0,
                0,
                preArrivalMap,
                null,
                Collections.emptyList(),
                Collections.emptyList()
        );
        totalCheckpointCells += cp0.getCellCount();
        checkpoints.add(cp0);

        // Frame 0 event
        CpuSimulationEvent initEvent = new CpuSimulationEvent(
                0,
                CpuSimulationEventType.INITIALIZE,
                null,
                CpuSimulationReason.initialize()
        );
        List<CpuSimulationEvent> frame0Events = List.of(initEvent);

        long initChars = initEvent.reason() != null && initEvent.reason().getDescription() != null
                ? (long) initEvent.reason().getDescription().length()
                : 0L;
        if (totalReasonCharacters + pendingReasonCharacters + initChars > MAX_REASON_CHARACTERS) {
            throw new CpuSimulationException("Dung lượng mô tả diễn giải sự kiện vượt quá ngân sách cho phép (" + MAX_REASON_CHARACTERS + " ký tự).");
        }
        totalReasonCharacters += initChars;

        // Frame 0 delta: initial registration of all processes
        List<CpuSimulationDelta.ProcessStateDelta> deltas = new ArrayList<>(initialProcesses.size());
        for (CpuSimulationProcessSnapshot s : preArrivalMap.values()) {
            deltas.add(new CpuSimulationDelta.ProcessStateDelta(
                    s.name(),
                    s.remainingBurst(),
                    s.status(),
                    s.currentQueue(),
                    s.remainingQuantum(),
                    s.firstStart(),
                    s.completionTime()
            ));
        }

        int frame0Ops = 1 + deltas.size();
        if (totalOperations + pendingOperations + frame0Ops > MAX_OPERATIONS) {
            throw new CpuSimulationException("Số lượng thao tác sự kiện và biến đổi vượt quá ngân sách cho phép: " + MAX_OPERATIONS);
        }
        totalOperations += frame0Ops;

        CpuSimulationDelta delta0 = new CpuSimulationDelta(
                deltas,
                Collections.emptyList(),
                null
        );

        CpuSimulationFrame frame0 = new CpuSimulationFrame(
                0,
                0,
                frame0Events,
                null,
                delta0,
                0
        );
        frames.add(frame0);
    }

    public void addEvent(CpuSimulationEvent event) throws InterruptedException {
        checkInterrupted();
        Objects.requireNonNull(event, "Event không được null.");
        if (totalOperations + pendingOperations + 1 > MAX_OPERATIONS) {
            throw new CpuSimulationException("Số lượng thao tác sự kiện và biến đổi vượt quá ngân sách cho phép: " + MAX_OPERATIONS);
        }
        long eventChars = event.reason() != null && event.reason().getDescription() != null
                ? (long) event.reason().getDescription().length()
                : 0L;
        if (totalReasonCharacters + pendingReasonCharacters + eventChars > MAX_REASON_CHARACTERS) {
            throw new CpuSimulationException("Dung lượng mô tả diễn giải sự kiện vượt quá ngân sách cho phép (" + MAX_REASON_CHARACTERS + " ký tự).");
        }

        // Incremental wire budget check before adding event
        long eventWire = 768L + estimateJsonUtf8(event.processName());
        if (event.reason() != null) {
            eventWire += estimateJsonUtf8(event.reason().getCode());
            eventWire += estimateJsonUtf8(event.reason().getDescription());
            eventWire += estimateJsonUtf8(event.reason().getTargetProcess());
            eventWire += estimateJsonUtf8(event.reason().getSecondaryProcess());
            if (event.reason().getDetails() != null) {
                for (Map.Entry<String, Object> ent : event.reason().getDetails().entrySet()) {
                    eventWire += estimateJsonUtf8(ent.getKey()) + estimateJsonUtf8(String.valueOf(ent.getValue())) + 8L;
                }
            }
        }
        if (estimatedWireBytes + eventWire > MAX_WIRE_PAYLOAD_BYTES) {
            throw new CpuSimulationException("Kích thước dữ liệu mô phỏng CPU (ước tính " + (estimatedWireBytes + eventWire) +
                    " bytes) vượt quá giới hạn tối đa cho phép (" + MAX_WIRE_PAYLOAD_BYTES + " bytes tải trọng + 45 bytes mã hóa dây <= 16 MiB).");
        }
        estimatedWireBytes += eventWire;

        pendingEvents.add(event);
        pendingOperations += 1;
        pendingReasonCharacters += eventChars;
    }

    // =========================================================================
    // Sparse Queue Operation hooks
    // =========================================================================

    public void recordQueueAddTail(int queueIndex, String processName) throws InterruptedException {
        checkInterrupted();
        Objects.requireNonNull(processName, "Tên tiến trình không được null.");
        if (totalOperations + pendingOperations + 1 > MAX_OPERATIONS) {
            throw new CpuSimulationException("Số lượng thao tác sự kiện và biến đổi vượt quá ngân sách cho phép: " + MAX_OPERATIONS);
        }
        if (queueIndex < 0) {
            currentReadyQueue.addLast(processName);
        } else {
            currentMlfqQueues[queueIndex].addLast(processName);
        }
        pendingQueueOps.add(CpuSimulationQueueOperation.addTail(queueIndex, processName));
        pendingOperations += 1;
    }

    public void recordQueueAddHead(int queueIndex, String processName) throws InterruptedException {
        checkInterrupted();
        Objects.requireNonNull(processName, "Tên tiến trình không được null.");
        if (totalOperations + pendingOperations + 1 > MAX_OPERATIONS) {
            throw new CpuSimulationException("Số lượng thao tác sự kiện và biến đổi vượt quá ngân sách cho phép: " + MAX_OPERATIONS);
        }
        if (queueIndex < 0) {
            currentReadyQueue.addFirst(processName);
        } else {
            currentMlfqQueues[queueIndex].addFirst(processName);
        }
        pendingQueueOps.add(CpuSimulationQueueOperation.addHead(queueIndex, processName));
        pendingOperations += 1;
    }

    public void recordQueuePollHead(int queueIndex, String processName) throws InterruptedException {
        checkInterrupted();
        Objects.requireNonNull(processName, "Tên tiến trình không được null.");
        if (totalOperations + pendingOperations + 1 > MAX_OPERATIONS) {
            throw new CpuSimulationException("Số lượng thao tác sự kiện và biến đổi vượt quá ngân sách cho phép: " + MAX_OPERATIONS);
        }
        if (queueIndex < 0) {
            currentReadyQueue.pollFirst();
        } else {
            currentMlfqQueues[queueIndex].pollFirst();
        }
        pendingQueueOps.add(CpuSimulationQueueOperation.pollHead(queueIndex, processName));
        pendingOperations += 1;
    }

    public void recordQueueRemove(int queueIndex, String processName) throws InterruptedException {
        checkInterrupted();
        Objects.requireNonNull(processName, "Tên tiến trình không được null.");
        if (totalOperations + pendingOperations + 1 > MAX_OPERATIONS) {
            throw new CpuSimulationException("Số lượng thao tác sự kiện và biến đổi vượt quá ngân sách cho phép: " + MAX_OPERATIONS);
        }
        if (queueIndex < 0) {
            currentReadyQueue.remove(processName);
        } else {
            currentMlfqQueues[queueIndex].remove(processName);
        }
        pendingQueueOps.add(CpuSimulationQueueOperation.remove(queueIndex, processName));
        pendingOperations += 1;
    }

    public void recordQueueClearAndSet(int queueIndex, List<String> processNames) throws InterruptedException {
        checkInterrupted();
        int cost = 1 + (processNames != null ? processNames.size() : 0);
        if (totalOperations + pendingOperations + cost > MAX_OPERATIONS) {
            throw new CpuSimulationException("Số lượng thao tác sự kiện và biến đổi vượt quá ngân sách cho phép: " + MAX_OPERATIONS);
        }
        if (queueIndex < 0) {
            currentReadyQueue.clear();
            if (processNames != null) {
                currentReadyQueue.addAll(processNames);
            }
        } else {
            currentMlfqQueues[queueIndex].clear();
            if (processNames != null) {
                currentMlfqQueues[queueIndex].addAll(processNames);
            }
        }
        pendingQueueOps.add(CpuSimulationQueueOperation.clearAndSet(queueIndex, processNames));
        pendingOperations += cost;
    }

    /**
     * Commits all pending events and sparse deltas at milestone timestamp into an atomic simulation frame.
     */
    public void commitFrame(
            int timestamp,
            String runningProcess,
            List<ProcessWorkingState> currentProcesses) throws InterruptedException {

        checkInterrupted();

        if (frames.size() >= MAX_FRAMES) {
            throw new CpuSimulationException("Số lượng khung hình mô phỏng vượt quá ngân sách cho phép: " + MAX_FRAMES);
        }

        // Calculate process state deltas relative to latest committed state
        List<CpuSimulationDelta.ProcessStateDelta> processDeltas = new ArrayList<>();
        Map<String, CpuSimulationProcessSnapshot> newStates = new LinkedHashMap<>();

        for (ProcessWorkingState p : currentProcesses) {
            CpuSimulationProcessSnapshot prev = latestStates.get(p.getName());
            CpuSimulationProcessStatus currentStatus = determineStatus(p, runningProcess);

            boolean changed = prev == null
                    || prev.remainingBurst() != p.getRemainingBurst()
                    || prev.status() != currentStatus
                    || prev.currentQueue() != p.getCurrentQueue()
                    || prev.remainingQuantum() != p.getRemainingQuantum()
                    || prev.firstStart() != p.getFirstStart()
                    || prev.completionTime() != p.getCompletionTime();

            CpuSimulationProcessSnapshot updated = new CpuSimulationProcessSnapshot(
                    p.getName(),
                    p.getArrival(),
                    p.getBurst(),
                    p.getPriority(),
                    p.getRemainingBurst(),
                    currentStatus,
                    p.getCurrentQueue(),
                    p.getRemainingQuantum(),
                    p.getFirstStart(),
                    p.getCompletionTime()
            );
            newStates.put(p.getName(), updated);

            if (changed) {
                processDeltas.add(new CpuSimulationDelta.ProcessStateDelta(
                        updated.name(),
                        updated.remainingBurst(),
                        updated.status(),
                        updated.currentQueue(),
                        updated.remainingQuantum(),
                        updated.firstStart(),
                        updated.completionTime()
                ));
            }
        }

        int deltaOps = processDeltas.size();
        if (totalOperations + pendingOperations + deltaOps > MAX_OPERATIONS) {
            throw new CpuSimulationException("Số lượng thao tác sự kiện và biến đổi vượt quá ngân sách cho phép: " + MAX_OPERATIONS);
        }

        // Invariant validations
        validateFrameInvariants(runningProcess, currentReadyQueue, currentMlfqQueues, newStates);

        int frameIndex = frames.size();
        int cpIndex = checkpoints.size() - 1;

        // Incremental wire size check for frame, deltas, and potential checkpoint
        long frameWire = 768L + 2L * estimateJsonUtf8(runningProcess);
        for (CpuSimulationDelta.ProcessStateDelta psd : processDeltas) {
            frameWire += estimateJsonUtf8(psd.name()) + 256L;
        }
        for (CpuSimulationQueueOperation qo : pendingQueueOps) {
            frameWire += estimateJsonUtf8(qo.getProcessName()) + 128L;
            if (qo.getProcessNames() != null) {
                for (String name : qo.getProcessNames()) frameWire += estimateJsonUtf8(name) + 4L;
            }
        }
        if (frameIndex % CHECKPOINT_INTERVAL == 0) {
            for (CpuSimulationProcessSnapshot s : newStates.values()) {
                frameWire += 2L * estimateJsonUtf8(s.name()) + 512L;
            }
            for (String s : currentReadyQueue) {
                frameWire += estimateJsonUtf8(s) + 4L;
            }
            for (Deque<String> q : currentMlfqQueues) {
                if (q != null) {
                    for (String s : q) {
                        frameWire += estimateJsonUtf8(s) + 4L;
                    }
                }
            }
        }
        if (estimatedWireBytes + frameWire > MAX_WIRE_PAYLOAD_BYTES) {
            throw new CpuSimulationException("Kích thước dữ liệu mô phỏng CPU (ước tính " + (estimatedWireBytes + frameWire) +
                    " bytes) vượt quá giới hạn tối đa cho phép (" + MAX_WIRE_PAYLOAD_BYTES + " bytes tải trọng + 45 bytes mã hóa dây <= 16 MiB).");
        }
        estimatedWireBytes += frameWire;

        // Periodic checkpoint creation every 128 frames
        if (frameIndex % CHECKPOINT_INTERVAL == 0) {
            int prospectiveCells = newStates.size() + (runningProcess != null ? 1 : 0) + currentReadyQueue.size()
                    + currentMlfqQueues[0].size() + currentMlfqQueues[1].size() + currentMlfqQueues[2].size();

            if (totalCheckpointCells + prospectiveCells > MAX_CHECKPOINT_CELLS) {
                throw new CpuSimulationException("Số lượng ô trạng thái checkpoint vượt quá ngân sách cho phép: " + MAX_CHECKPOINT_CELLS);
            }

            List<List<String>> mlfqSnapshot = List.of(
                    new ArrayList<>(currentMlfqQueues[0]),
                    new ArrayList<>(currentMlfqQueues[1]),
                    new ArrayList<>(currentMlfqQueues[2])
            );
            CpuSimulationCheckpoint cp = new CpuSimulationCheckpoint(
                    frameIndex,
                    timestamp,
                    newStates,
                    runningProcess,
                    new ArrayList<>(currentReadyQueue),
                    mlfqSnapshot
            );

            totalCheckpointCells += cp.getCellCount();
            checkpoints.add(cp);
            cpIndex = checkpoints.size() - 1;
        }

        // Commit updated process states to latestStates tracker
        latestStates.putAll(newStates);
        totalOperations += pendingOperations + deltaOps;
        pendingOperations = 0;
        totalReasonCharacters += pendingReasonCharacters;
        pendingReasonCharacters = 0L;

        CpuSimulationDelta delta = new CpuSimulationDelta(
                processDeltas,
                new ArrayList<>(pendingQueueOps),
                runningProcess
        );

        CpuSimulationFrame frame = new CpuSimulationFrame(
                frameIndex,
                timestamp,
                new ArrayList<>(pendingEvents),
                runningProcess,
                delta,
                cpIndex
        );

        frames.add(frame);
        pendingEvents.clear();
        pendingQueueOps.clear();
    }

    public CpuSimulationTrace buildTrace(CpuResponse response) {
        return new CpuSimulationTrace(
                snapshot,
                frames,
                checkpoints,
                response,
                totalOperations,
                totalCheckpointCells,
                totalReasonCharacters
        );
    }

    public int getFrameCount() {
        return frames.size();
    }

    public long getTotalReasonCharacters() {
        return totalReasonCharacters;
    }

    public int getTotalOperations() {
        return totalOperations;
    }

    public int getTotalCheckpointCells() {
        return totalCheckpointCells;
    }

    private void checkInterrupted() throws InterruptedException {
        if (Thread.currentThread().isInterrupted()) {
            throw new InterruptedException("Lập lịch mô phỏng CPU bị hủy.");
        }
    }

    private CpuSimulationProcessStatus determineStatus(ProcessWorkingState p, String runningProcess) {
        if (p.isCompleted()) {
            return CpuSimulationProcessStatus.COMPLETED;
        }
        if (runningProcess != null && runningProcess.equals(p.getName())) {
            return CpuSimulationProcessStatus.RUNNING;
        }
        if (currentReadyQueue.contains(p.getName())) {
            return CpuSimulationProcessStatus.READY;
        }
        for (Deque<String> q : currentMlfqQueues) {
            if (q.contains(p.getName())) {
                return CpuSimulationProcessStatus.READY;
            }
        }
        return CpuSimulationProcessStatus.NOT_ARRIVED;
    }

    private static void validateFrameInvariants(
            String runningProcess,
            Deque<String> readyQueue,
            Deque<String>[] mlfqQueues,
            Map<String, CpuSimulationProcessSnapshot> states) {

        Set<String> queueMembers = new HashSet<>();

        if (readyQueue != null) {
            for (String name : readyQueue) {
                if (!queueMembers.add(name)) {
                    throw new CpuSimulationException("Tiến trình bị lặp trong hàng đợi: " + name);
                }
                CpuSimulationProcessSnapshot s = states.get(name);
                if (s != null && s.isCompleted()) {
                    throw new CpuSimulationException("Tiến trình đã hoàn tất không được nằm trong hàng đợi: " + name);
                }
            }
        }

        if (mlfqQueues != null) {
            for (Deque<String> q : mlfqQueues) {
                for (String name : q) {
                    if (!queueMembers.add(name)) {
                        throw new CpuSimulationException("Tiến trình bị lặp giữa các hàng đợi MLFQ: " + name);
                    }
                    CpuSimulationProcessSnapshot s = states.get(name);
                    if (s != null && s.isCompleted()) {
                        throw new CpuSimulationException("Tiến trình đã hoàn tất không được nằm trong hàng đợi MLFQ: " + name);
                    }
                }
            }
        }

        if (runningProcess != null) {
            if (queueMembers.contains(runningProcess)) {
                throw new CpuSimulationException("Tiến trình đang chạy không được cùng lúc nằm trong hàng đợi sẵn sàng: " + runningProcess);
            }
            CpuSimulationProcessSnapshot s = states.get(runningProcess);
            if (s != null && s.isCompleted()) {
                throw new CpuSimulationException("Tiến trình đã hoàn tất không được ở trạng thái running: " + runningProcess);
            }
        }
    }
}
