package com.algorithmstudio.service.cpu;

import com.algorithmstudio.model.CpuRequest;
import com.algorithmstudio.model.CpuResponse;
import com.algorithmstudio.model.GanttSegment;
import com.algorithmstudio.model.ProcessMetric;
import com.algorithmstudio.model.ProcessTask;

import java.util.*;

/**
 * Pure Java CPU Scheduling Engine.
 * Implements FCFS, non-preemptive SJF, non-preemptive Priority (both modes),
 * event-driven Round Robin, SRTF, and 3-queue MLFQ with deterministic tie-breaking.
 * Uses a single unified scheduling loop per algorithm for both normal execution
 * and optional step-by-step trace simulation.
 */
public class CpuSchedulingEngine {

    private volatile com.algorithmstudio.service.CoreCheckpointProbe checkpointProbe;

    public void setCheckpointProbeForTest(com.algorithmstudio.service.CoreCheckpointProbe probe) {
        this.checkpointProbe = probe;
    }

    public CpuResponse schedule(CpuRequest request) throws Exception {
        return schedule(request, null);
    }

    public CpuResponse schedule(CpuRequest request, com.algorithmstudio.service.CoreCheckpointProbe probe) throws Exception {
        return scheduleInternal(request, null, probe);
    }

    public CpuSimulationTrace scheduleWithTrace(CpuRequest request) throws Exception {
        return scheduleWithTrace(request, (com.algorithmstudio.service.CoreCheckpointProbe) null);
    }

    public CpuSimulationTrace scheduleWithTrace(CpuRequest request, com.algorithmstudio.service.CoreCheckpointProbe probe) throws Exception {
        if (request == null) {
            throw new IllegalArgumentException("CpuRequest không được null.");
        }
        CpuSimulationSnapshot snapshot = CpuSimulationSnapshot.fromRequest(request);
        return scheduleWithTrace(snapshot, probe);
    }

    public CpuSimulationTrace scheduleWithTrace(CpuSimulationSnapshot snapshot) throws Exception {
        return scheduleWithTrace(snapshot, null);
    }

    public CpuSimulationTrace scheduleWithTrace(CpuSimulationSnapshot snapshot, com.algorithmstudio.service.CoreCheckpointProbe probe) throws Exception {
        if (snapshot == null) {
            throw new IllegalArgumentException("CpuSimulationSnapshot không được null.");
        }
        CpuRequest request = snapshot.toCpuRequest();
        CpuTraceRecorder recorder = new CpuTraceRecorder(snapshot);
        CpuResponse response = scheduleInternal(request, recorder, probe);
        return recorder.buildTrace(response);
    }

    private CpuResponse scheduleInternal(CpuRequest request, CpuTraceRecorder recorder, com.algorithmstudio.service.CoreCheckpointProbe probe) throws Exception {
        if (request == null) {
            throw new IllegalArgumentException("CpuRequest không được null.");
        }

        List<ProcessTask> inputTasks = request.getProcesses();
        if (inputTasks == null || inputTasks.isEmpty()) {
            throw new IllegalArgumentException("Danh sách tiến trình không được để trống.");
        }
        if (inputTasks.size() > CpuSchedulingBudget.MAX_PROCESSES) {
            throw new IllegalArgumentException("Số lượng tiến trình vượt quá giới hạn tối đa: " + CpuSchedulingBudget.MAX_PROCESSES);
        }

        // Validate individual processes and calculate timeline bound
        long totalBurst = 0;
        long maxArrival = 0;
        Set<String> uniqueNames = new HashSet<>();

        for (int i = 0; i < inputTasks.size(); i++) {
            ProcessTask p = inputTasks.get(i);
            if (p == null) {
                throw new IllegalArgumentException("Tiến trình tại vị trí " + i + " không được null.");
            }
            if (p.getName() == null || p.getName().isBlank()) {
                throw new IllegalArgumentException("Tên tiến trình tại vị trí " + i + " không được để trống.");
            }
            if ("IDLE".equalsIgnoreCase(p.getName().trim())) {
                throw new IllegalArgumentException("Tên tiến trình '" + p.getName() + "' là từ khóa được bảo lưu cho khoảng thời gian CPU rảnh rỗi.");
            }
            if (!uniqueNames.add(p.getName())) {
                throw new IllegalArgumentException("Tên tiến trình bị trùng: " + p.getName());
            }
            if (p.getArrival() < 0) {
                throw new IllegalArgumentException("Arrival của " + p.getName() + " không được âm (" + p.getArrival() + ").");
            }
            if (p.getBurst() <= 0) {
                throw new IllegalArgumentException("Burst của " + p.getName() + " phải > 0 (" + p.getBurst() + ").");
            }

            totalBurst += p.getBurst();
            maxArrival = Math.max(maxArrival, p.getArrival());
        }

        if (totalBurst + maxArrival > CpuSchedulingBudget.MAX_TIMELINE) {
            throw new IllegalArgumentException("Tổng thời gian mô phỏng vượt giới hạn 32-bit.");
        }

        String rawAlg = request.getAlgorithm();
        if (rawAlg == null || rawAlg.isBlank()) {
            throw new IllegalArgumentException("Thuật toán không được để trống.");
        }
        String algUpper = rawAlg.trim().toUpperCase();

        // Algorithm specific validation
        boolean isRr = "RR".equals(algUpper) || "ROUND ROBIN".equals(algUpper) || "ROUND_ROBIN".equals(algUpper);
        if (isRr && request.getQuantum() <= 0) {
            throw new IllegalArgumentException("Quantum phải > 0 cho Round Robin.");
        }

        boolean isPriority = "PRIORITY".equals(algUpper);
        if (isPriority) {
            String pMode = request.getPriorityMode();
            if (pMode == null || (!pMode.equalsIgnoreCase("Lower number = higher priority")
                    && !pMode.equalsIgnoreCase("Higher number = higher priority"))) {
                throw new IllegalArgumentException("Chế độ ưu tiên không hợp lệ: " + pMode);
            }
        }

        boolean isMlfq = "MLFQ".equals(algUpper);
        if (isMlfq && (request.getMlfqQ0() <= 0 || request.getMlfqQ1() <= 0 || request.getMlfqQ2() <= 0 || request.getMlfqBoost() <= 0)) {
            throw new IllegalArgumentException("Cấu hình MLFQ không hợp lệ (tất cả quantum và boost phải > 0).");
        }

        // Deep-copy input into working state list (original list and tasks remain untouched)
        List<ProcessWorkingState> workingProcesses = new ArrayList<>(inputTasks.size());
        for (int i = 0; i < inputTasks.size(); i++) {
            workingProcesses.add(new ProcessWorkingState(inputTasks.get(i), i));
        }

        if (recorder != null) {
            recorder.initFrame0(workingProcesses);
        }

        List<GanttSegment> segments;
        String displayAlg;

        switch (algUpper) {
            case "FCFS" -> {
                displayAlg = "FCFS";
                Comparator<ProcessWorkingState> comp = Comparator
                        .comparingInt(ProcessWorkingState::getArrival)
                        .thenComparingInt(ProcessWorkingState::getInputIndex);
                segments = runNonPreemptive(workingProcesses, comp, "FCFS", false, recorder, probe);
            }
            case "SJF" -> {
                displayAlg = "SJF";
                Comparator<ProcessWorkingState> comp = Comparator
                        .comparingInt(ProcessWorkingState::getBurst)
                        .thenComparingInt(ProcessWorkingState::getArrival)
                        .thenComparingInt(ProcessWorkingState::getInputIndex);
                segments = runNonPreemptive(workingProcesses, comp, "SJF", false, recorder, probe);
            }
            case "PRIORITY" -> {
                displayAlg = "Priority";
                boolean isLowerHigher = !"Higher number = higher priority".equalsIgnoreCase(request.getPriorityMode());
                Comparator<ProcessWorkingState> comp = (a, b) -> {
                    int c = isLowerHigher
                            ? Integer.compare(a.getPriority(), b.getPriority())
                            : Integer.compare(b.getPriority(), a.getPriority());
                    if (c != 0) return c;
                    c = Integer.compare(a.getArrival(), b.getArrival());
                    if (c != 0) return c;
                    return Integer.compare(a.getInputIndex(), b.getInputIndex());
                };
                segments = runNonPreemptive(workingProcesses, comp, "Priority", isLowerHigher, recorder, probe);
            }
            case "RR", "ROUND ROBIN", "ROUND_ROBIN" -> {
                displayAlg = "Round Robin";
                segments = runRoundRobin(workingProcesses, request.getQuantum(), recorder, probe);
            }
            case "SRTF" -> {
                displayAlg = "SRTF";
                segments = runSrtf(workingProcesses, recorder, probe);
            }
            case "MLFQ" -> {
                displayAlg = "MLFQ";
                segments = runMlfq(workingProcesses, request.getMlfqQ0(), request.getMlfqQ1(), request.getMlfqQ2(), request.getMlfqBoost(), recorder, probe);
            }
            default -> throw new IllegalArgumentException("Thuật toán không được hỗ trợ: " + rawAlg);
        }

        // Compute metrics accurately without premature rounding
        int n = workingProcesses.size();
        double sumWait = 0.0;
        double sumTat = 0.0;
        double sumRt = 0.0;
        double sumCt = 0.0;

        List<ProcessMetric> metrics = new ArrayList<>(n);
        for (ProcessWorkingState p : workingProcesses) {
            ProcessMetric m = p.toProcessMetric();
            metrics.add(m);
            sumWait += m.getWaiting();
            sumTat += m.getTurnaround();
            sumRt += m.getResponse();
            sumCt += m.getCompletion();
        }

        double avgWait = n > 0 ? sumWait / n : 0.0;
        double avgTat = n > 0 ? sumTat / n : 0.0;
        double avgRt = n > 0 ? sumRt / n : 0.0;
        double avgCt = n > 0 ? sumCt / n : 0.0;

        int makespan = segments.isEmpty() ? 0 : segments.get(segments.size() - 1).getEnd();
        double throughput = makespan > 0 ? (double) n / makespan : 0.0;

        return new CpuResponse(
                displayAlg,
                request.getQuantum(),
                segments,
                metrics,
                avgWait,
                avgCt,
                throughput,
                makespan,
                avgTat,
                avgRt
        );
    }

    /**
     * Unified single scheduling loop for non-preemptive algorithms (FCFS, SJF, Priority).
     * Shared selection, dispatch, execution, and completion logic across both normal and trace runs.
     */
    private List<GanttSegment> runNonPreemptive(
            List<ProcessWorkingState> processes,
            Comparator<ProcessWorkingState> comparator,
            String policyName,
            boolean isLowerNumberHigher,
            CpuTraceRecorder recorder,
            com.algorithmstudio.service.CoreCheckpointProbe probe) throws Exception {

        List<ProcessWorkingState> unarrived = new ArrayList<>(processes);
        unarrived.sort(Comparator
                .comparingInt(ProcessWorkingState::getArrival)
                .thenComparingInt(ProcessWorkingState::getInputIndex)
        );

        List<ProcessWorkingState> ready = new ArrayList<>();
        List<GanttSegment> segments = new ArrayList<>();
        int currentTime = 0;
        int unarrivedIdx = 0;
        int eventCount = 0;

        // Collect arrivals at t = 0
        while (unarrivedIdx < unarrived.size() && unarrived.get(unarrivedIdx).getArrival() <= currentTime) {
            ProcessWorkingState arrP = unarrived.get(unarrivedIdx++);
            ready.add(arrP);
            if (recorder != null) {
                recorder.recordQueueAddTail(-1, arrP.getName());
                recorder.addEvent(new CpuSimulationEvent(
                        currentTime,
                        CpuSimulationEventType.ARRIVAL,
                        arrP.getName(),
                        CpuSimulationReason.arrival(arrP.getName(), currentTime, arrP.getBurst(), arrP.getPriority(), -1)
                ));
            }
        }

        while (unarrivedIdx < unarrived.size() || !ready.isEmpty()) {
            if (Thread.currentThread().isInterrupted()) {
                throw new InterruptedException("Lập lịch CPU bị hủy.");
            }
            if (++eventCount > CpuSchedulingBudget.MAX_EVENTS) {
                throw new IllegalStateException("Số lượng sự kiện mô phỏng vượt ngân sách cho phép (" + CpuSchedulingBudget.MAX_EVENTS + ").");
            }

            // 1. Idle jump if ready queue is empty
            if (ready.isEmpty()) {
                ProcessWorkingState nextArrival = unarrived.get(unarrivedIdx);
                if (currentTime < nextArrival.getArrival()) {
                    if (recorder != null) {
                        recorder.addEvent(new CpuSimulationEvent(
                                currentTime,
                                CpuSimulationEventType.IDLE_START,
                                null,
                                CpuSimulationReason.idleStart(currentTime, nextArrival.getArrival())
                        ));
                        recorder.commitFrame(currentTime, null, processes);
                    }
                    segments.add(new GanttSegment("IDLE", currentTime, nextArrival.getArrival()));
                    if (segments.size() > CpuSchedulingBudget.MAX_SEGMENTS) {
                        throw new IllegalStateException("Số lượng đoạn Gantt vượt ngân sách cho phép (" + CpuSchedulingBudget.MAX_SEGMENTS + ").");
                    }
                    currentTime = nextArrival.getArrival();
                    if (recorder != null) {
                        recorder.addEvent(new CpuSimulationEvent(
                                currentTime,
                                CpuSimulationEventType.IDLE_END,
                                null,
                                CpuSimulationReason.idleEnd(currentTime)
                        ));
                    }
                }
                while (unarrivedIdx < unarrived.size() && unarrived.get(unarrivedIdx).getArrival() <= currentTime) {
                    ProcessWorkingState arrP = unarrived.get(unarrivedIdx++);
                    ready.add(arrP);
                    if (recorder != null) {
                        recorder.recordQueueAddTail(-1, arrP.getName());
                        recorder.addEvent(new CpuSimulationEvent(
                                currentTime,
                                CpuSimulationEventType.ARRIVAL,
                                arrP.getName(),
                                CpuSimulationReason.arrival(arrP.getName(), currentTime, arrP.getBurst(), arrP.getPriority(), -1)
                        ));
                    }
                }
            }

            // 2. Select next process by policy comparator
            ProcessWorkingState best = ready.stream().min(comparator).get();
            ready.remove(best);
            best.recordStart(currentTime);

            com.algorithmstudio.service.CoreCheckpointProbe effectiveProbe = (probe != null) ? probe : this.checkpointProbe;
            if (effectiveProbe != null) {
                effectiveProbe.onCheckpoint("cpu_schedule_step");
            }

            if (recorder != null) {
                recorder.recordQueueRemove(-1, best.getName());
                CpuSimulationReason dispatchReason = buildNonPreemptiveDispatchReason(
                        policyName, best, ready, isLowerNumberHigher
                );
                recorder.addEvent(new CpuSimulationEvent(
                        currentTime,
                        CpuSimulationEventType.DISPATCH,
                        best.getName(),
                        dispatchReason
                ));
                recorder.commitFrame(currentTime, best.getName(), processes);
            }

            int start = currentTime;
            int burstTarget = currentTime + best.getRemainingBurst();
            if (burstTarget > CpuSchedulingBudget.MAX_TIMELINE) {
                throw new IllegalArgumentException("Tổng thời gian mô phỏng vượt giới hạn 32-bit.");
            }

            // 3. Execution: Optional chronological arrival recording during burst if recorder is active
            if (recorder != null) {
                while (unarrivedIdx < unarrived.size() && unarrived.get(unarrivedIdx).getArrival() < burstTarget) {
                    int nextArrTime = unarrived.get(unarrivedIdx).getArrival();
                    int elapsed = nextArrTime - currentTime;
                    best.setRemainingBurst(best.getRemainingBurst() - elapsed);
                    currentTime = nextArrTime;

                    while (unarrivedIdx < unarrived.size() && unarrived.get(unarrivedIdx).getArrival() <= currentTime) {
                        ProcessWorkingState arrP = unarrived.get(unarrivedIdx++);
                        ready.add(arrP);
                        recorder.recordQueueAddTail(-1, arrP.getName());
                        recorder.addEvent(new CpuSimulationEvent(
                                currentTime,
                                CpuSimulationEventType.ARRIVAL,
                                arrP.getName(),
                                CpuSimulationReason.arrival(arrP.getName(), currentTime, arrP.getBurst(), arrP.getPriority(), -1)
                        ));
                    }
                    recorder.addEvent(new CpuSimulationEvent(
                            currentTime,
                            CpuSimulationEventType.RETAIN,
                            best.getName(),
                            CpuSimulationReason.nonPreemptiveRetain(policyName, best.getName(), best.getRemainingBurst(), best.getPriority(), isLowerNumberHigher)
                    ));
                    recorder.commitFrame(currentTime, best.getName(), processes);
                }
            }

            // 4. Completion
            best.setRemainingBurst(0);
            currentTime = burstTarget;
            best.recordCompletion(currentTime);
            segments.add(new GanttSegment(best.getName(), start, currentTime));
            if (segments.size() > CpuSchedulingBudget.MAX_SEGMENTS) {
                throw new IllegalStateException("Số lượng đoạn Gantt vượt ngân sách cho phép (" + CpuSchedulingBudget.MAX_SEGMENTS + ").");
            }

            if (recorder != null) {
                recorder.addEvent(new CpuSimulationEvent(
                        currentTime,
                        CpuSimulationEventType.COMPLETE,
                        best.getName(),
                        CpuSimulationReason.complete(best.getName(), currentTime, best.getTurnaroundTime(), best.getWaitingTime())
                ));
            }

            // Collect arrivals at exactly currentTime
            while (unarrivedIdx < unarrived.size() && unarrived.get(unarrivedIdx).getArrival() <= currentTime) {
                ProcessWorkingState arrP = unarrived.get(unarrivedIdx++);
                ready.add(arrP);
                if (recorder != null) {
                    recorder.recordQueueAddTail(-1, arrP.getName());
                    recorder.addEvent(new CpuSimulationEvent(
                            currentTime,
                            CpuSimulationEventType.ARRIVAL,
                            arrP.getName(),
                            CpuSimulationReason.arrival(arrP.getName(), currentTime, arrP.getBurst(), arrP.getPriority(), -1)
                    ));
                }
            }

            if (recorder != null && ready.isEmpty() && unarrivedIdx >= unarrived.size()) {
                recorder.commitFrame(currentTime, null, processes);
            }
        }

        return segments;
    }

    private static CpuSimulationReason buildNonPreemptiveDispatchReason(
            String policyName,
            ProcessWorkingState best,
            List<ProcessWorkingState> ready,
            boolean isLowerNumberHigher) {

        return switch (policyName) {
            case "FCFS" -> CpuSimulationReason.fcfsDispatch(best.getName(), best.getArrival(), best.getInputIndex());
            case "SJF" -> {
                boolean tieBroken = ready.stream().anyMatch(o -> o.getBurst() == best.getBurst());
                yield CpuSimulationReason.sjfDispatch(best.getName(), best.getBurst(), best.getArrival(), best.getInputIndex(), tieBroken);
            }
            case "Priority" -> {
                boolean tieBroken = ready.stream().anyMatch(o -> o.getPriority() == best.getPriority());
                String modeStr = isLowerNumberHigher ? "Lower number = higher priority" : "Higher number = higher priority";
                yield CpuSimulationReason.priorityDispatch(best.getName(), best.getPriority(), modeStr, best.getArrival(), best.getInputIndex(), tieBroken);
            }
            default -> CpuSimulationReason.fcfsDispatch(best.getName(), best.getArrival(), best.getInputIndex());
        };
    }

    /**
     * Unified single scheduling loop for Round Robin.
     * Shared selection, quantum execution, arrival enqueue, and requeue logic.
     */
    private List<GanttSegment> runRoundRobin(
            List<ProcessWorkingState> processes,
            int quantum,
            CpuTraceRecorder recorder,
            com.algorithmstudio.service.CoreCheckpointProbe probe) throws Exception {

        List<ProcessWorkingState> unarrived = new ArrayList<>(processes);
        unarrived.sort(Comparator
                .comparingInt(ProcessWorkingState::getArrival)
                .thenComparingInt(ProcessWorkingState::getInputIndex)
        );

        Deque<ProcessWorkingState> readyQueue = new ArrayDeque<>();
        List<GanttSegment> segments = new ArrayList<>();
        int currentTime = 0;
        int unarrivedIdx = 0;
        int eventCount = 0;

        while (unarrivedIdx < unarrived.size() && unarrived.get(unarrivedIdx).getArrival() <= currentTime) {
            ProcessWorkingState arrP = unarrived.get(unarrivedIdx++);
            readyQueue.addLast(arrP);
            if (recorder != null) {
                recorder.recordQueueAddTail(-1, arrP.getName());
                recorder.addEvent(new CpuSimulationEvent(
                        currentTime,
                        CpuSimulationEventType.ARRIVAL,
                        arrP.getName(),
                        CpuSimulationReason.arrival(arrP.getName(), currentTime, arrP.getBurst(), arrP.getPriority(), -1)
                ));
            }
        }

        while (unarrivedIdx < unarrived.size() || !readyQueue.isEmpty()) {
            if (Thread.currentThread().isInterrupted()) {
                throw new InterruptedException("Lập lịch CPU bị hủy.");
            }
            if (++eventCount > CpuSchedulingBudget.MAX_EVENTS) {
                throw new IllegalStateException("Số lượng sự kiện mô phỏng vượt ngân sách cho phép (" + CpuSchedulingBudget.MAX_EVENTS + ").");
            }

            if (readyQueue.isEmpty()) {
                ProcessWorkingState nextArrival = unarrived.get(unarrivedIdx);
                if (currentTime < nextArrival.getArrival()) {
                    if (recorder != null) {
                        recorder.addEvent(new CpuSimulationEvent(
                                currentTime,
                                CpuSimulationEventType.IDLE_START,
                                null,
                                CpuSimulationReason.idleStart(currentTime, nextArrival.getArrival())
                        ));
                        recorder.commitFrame(currentTime, null, processes);
                    }
                    segments.add(new GanttSegment("IDLE", currentTime, nextArrival.getArrival()));
                    if (segments.size() > CpuSchedulingBudget.MAX_SEGMENTS) {
                        throw new IllegalStateException("Số lượng đoạn Gantt vượt ngân sách cho phép (" + CpuSchedulingBudget.MAX_SEGMENTS + ").");
                    }
                    currentTime = nextArrival.getArrival();
                    if (recorder != null) {
                        recorder.addEvent(new CpuSimulationEvent(
                                currentTime,
                                CpuSimulationEventType.IDLE_END,
                                null,
                                CpuSimulationReason.idleEnd(currentTime)
                        ));
                    }
                }
                while (unarrivedIdx < unarrived.size() && unarrived.get(unarrivedIdx).getArrival() <= currentTime) {
                    ProcessWorkingState arrP = unarrived.get(unarrivedIdx++);
                    readyQueue.addLast(arrP);
                    if (recorder != null) {
                        recorder.recordQueueAddTail(-1, arrP.getName());
                        recorder.addEvent(new CpuSimulationEvent(
                                currentTime,
                                CpuSimulationEventType.ARRIVAL,
                                arrP.getName(),
                                CpuSimulationReason.arrival(arrP.getName(), currentTime, arrP.getBurst(), arrP.getPriority(), -1)
                        ));
                    }
                }
            }

            ProcessWorkingState current = readyQueue.pollFirst();
            current.recordStart(currentTime);

            com.algorithmstudio.service.CoreCheckpointProbe effectiveProbe = (probe != null) ? probe : this.checkpointProbe;
            if (effectiveProbe != null) {
                effectiveProbe.onCheckpoint("cpu_schedule_step");
            }

            current.setRemainingQuantum(quantum);

            int slice = Math.min(current.getRemainingBurst(), quantum);
            if (recorder != null) {
                recorder.recordQueuePollHead(-1, current.getName());
                recorder.addEvent(new CpuSimulationEvent(
                        currentTime,
                        CpuSimulationEventType.DISPATCH,
                        current.getName(),
                        CpuSimulationReason.rrDispatch(current.getName(), slice, current.getRemainingBurst())
                ));
                recorder.commitFrame(currentTime, current.getName(), processes);
            }

            int sliceStart = currentTime;
            int targetEnd = currentTime + slice;
            if (targetEnd > CpuSchedulingBudget.MAX_TIMELINE) {
                throw new IllegalArgumentException("Tổng thời gian mô phỏng vượt giới hạn 32-bit.");
            }

            // Optional intermediate arrival recording during slice if recorder is active
            if (recorder != null) {
                while (unarrivedIdx < unarrived.size() && unarrived.get(unarrivedIdx).getArrival() < targetEnd) {
                    int nextArrTime = unarrived.get(unarrivedIdx).getArrival();
                    int elapsed = nextArrTime - currentTime;
                    current.setRemainingBurst(current.getRemainingBurst() - elapsed);
                    current.setRemainingQuantum(current.getRemainingQuantum() - elapsed);
                    currentTime = nextArrTime;

                    while (unarrivedIdx < unarrived.size() && unarrived.get(unarrivedIdx).getArrival() <= currentTime) {
                        ProcessWorkingState arrP = unarrived.get(unarrivedIdx++);
                        readyQueue.addLast(arrP);
                        recorder.recordQueueAddTail(-1, arrP.getName());
                        recorder.addEvent(new CpuSimulationEvent(
                                currentTime,
                                CpuSimulationEventType.ARRIVAL,
                                arrP.getName(),
                                CpuSimulationReason.arrival(arrP.getName(), currentTime, arrP.getBurst(), arrP.getPriority(), -1)
                        ));
                    }
                    recorder.addEvent(new CpuSimulationEvent(
                            currentTime,
                            CpuSimulationEventType.RETAIN,
                            current.getName(),
                            CpuSimulationReason.rrRetain(current.getName(), current.getRemainingQuantum(), current.getRemainingBurst())
                    ));
                    recorder.commitFrame(currentTime, current.getName(), processes);
                }
            }

            int finalElapsed = targetEnd - currentTime;
            current.setRemainingBurst(current.getRemainingBurst() - finalElapsed);
            current.setRemainingQuantum(current.getRemainingQuantum() - finalElapsed);
            currentTime = targetEnd;
            segments.add(new GanttSegment(current.getName(), sliceStart, targetEnd));
            if (segments.size() > CpuSchedulingBudget.MAX_SEGMENTS) {
                throw new IllegalStateException("Số lượng đoạn Gantt vượt ngân sách cho phép (" + CpuSchedulingBudget.MAX_SEGMENTS + ").");
            }

            // Order of events at t = targetEnd:
            // 1. Completion (if burst reached 0) MUST precede arrivals at the same timestamp
            if (current.getRemainingBurst() == 0) {
                current.recordCompletion(currentTime);
                current.setRemainingQuantum(0);
                if (recorder != null) {
                    recorder.addEvent(new CpuSimulationEvent(
                            currentTime,
                            CpuSimulationEventType.COMPLETE,
                            current.getName(),
                            CpuSimulationReason.complete(current.getName(), currentTime, current.getTurnaroundTime(), current.getWaitingTime())
                    ));
                }
            }

            // 2. Arrivals at currentTime
            while (unarrivedIdx < unarrived.size() && unarrived.get(unarrivedIdx).getArrival() <= currentTime) {
                ProcessWorkingState arrP = unarrived.get(unarrivedIdx++);
                readyQueue.addLast(arrP);
                if (recorder != null) {
                    recorder.recordQueueAddTail(-1, arrP.getName());
                    recorder.addEvent(new CpuSimulationEvent(
                            currentTime,
                            CpuSimulationEventType.ARRIVAL,
                            arrP.getName(),
                            CpuSimulationReason.arrival(arrP.getName(), currentTime, arrP.getBurst(), arrP.getPriority(), -1)
                    ));
                }
            }

            // 3. Requeue if not completed (AFTER all new arrivals)
            if (current.getRemainingBurst() > 0) {
                current.setRemainingQuantum(0);
                readyQueue.addLast(current);
                if (recorder != null) {
                    recorder.recordQueueAddTail(-1, current.getName());
                    recorder.addEvent(new CpuSimulationEvent(
                            currentTime,
                            CpuSimulationEventType.QUANTUM_EXPIRED,
                            current.getName(),
                            CpuSimulationReason.rrQuantumExpired(current.getName(), current.getRemainingBurst())
                    ));
                    recorder.addEvent(new CpuSimulationEvent(
                            currentTime,
                            CpuSimulationEventType.REQUEUE,
                            current.getName(),
                            CpuSimulationReason.rrRequeue(current.getName(), current.getRemainingBurst())
                    ));
                }
            }

            if (recorder != null && readyQueue.isEmpty() && unarrivedIdx >= unarrived.size()) {
                recorder.commitFrame(currentTime, null, processes);
            }
        }

        return segments;
    }

    /**
     * Unified single scheduling loop for Shortest Remaining Time First (SRTF).
     * Shared selection, preemption check, equal remaining retention, and completion logic.
     */
    private List<GanttSegment> runSrtf(
            List<ProcessWorkingState> processes,
            CpuTraceRecorder recorder,
            com.algorithmstudio.service.CoreCheckpointProbe probe) throws Exception {

        Comparator<ProcessWorkingState> srtfComparator = Comparator
                .comparingInt(ProcessWorkingState::getRemainingBurst)
                .thenComparingInt(ProcessWorkingState::getArrival)
                .thenComparingInt(ProcessWorkingState::getInputIndex);

        List<ProcessWorkingState> unarrived = new ArrayList<>(processes);
        unarrived.sort(Comparator
                .comparingInt(ProcessWorkingState::getArrival)
                .thenComparingInt(ProcessWorkingState::getInputIndex)
        );

        List<ProcessWorkingState> ready = new ArrayList<>();
        List<GanttSegment> segments = new ArrayList<>();
        int currentTime = 0;
        int unarrivedIdx = 0;
        int eventCount = 0;
        ProcessWorkingState running = null;
        int currentSegmentStart = -1;

        while (unarrivedIdx < unarrived.size() && unarrived.get(unarrivedIdx).getArrival() <= currentTime) {
            ProcessWorkingState arrP = unarrived.get(unarrivedIdx++);
            ready.add(arrP);
            if (recorder != null) {
                recorder.recordQueueAddTail(-1, arrP.getName());
                recorder.addEvent(new CpuSimulationEvent(
                        currentTime,
                        CpuSimulationEventType.ARRIVAL,
                        arrP.getName(),
                        CpuSimulationReason.arrival(arrP.getName(), currentTime, arrP.getBurst(), arrP.getPriority(), -1)
                ));
            }
        }

        while (unarrivedIdx < unarrived.size() || !ready.isEmpty() || running != null) {
            if (Thread.currentThread().isInterrupted()) {
                throw new InterruptedException("Lập lịch CPU bị hủy.");
            }
            if (++eventCount > CpuSchedulingBudget.MAX_EVENTS) {
                throw new IllegalStateException("Số lượng sự kiện mô phỏng vượt ngân sách cho phép (" + CpuSchedulingBudget.MAX_EVENTS + ").");
            }

            // 1. Idle jump if CPU is idle and ready queue is empty
            if (running == null && ready.isEmpty()) {
                ProcessWorkingState nextArr = unarrived.get(unarrivedIdx);
                if (currentTime < nextArr.getArrival()) {
                    if (recorder != null) {
                        recorder.addEvent(new CpuSimulationEvent(
                                currentTime,
                                CpuSimulationEventType.IDLE_START,
                                null,
                                CpuSimulationReason.idleStart(currentTime, nextArr.getArrival())
                        ));
                        recorder.commitFrame(currentTime, null, processes);
                    }
                    segments.add(new GanttSegment("IDLE", currentTime, nextArr.getArrival()));
                    if (segments.size() > CpuSchedulingBudget.MAX_SEGMENTS) {
                        throw new IllegalStateException("Số lượng đoạn Gantt vượt ngân sách cho phép (" + CpuSchedulingBudget.MAX_SEGMENTS + ").");
                    }
                    currentTime = nextArr.getArrival();
                    if (recorder != null) {
                        recorder.addEvent(new CpuSimulationEvent(
                                currentTime,
                                CpuSimulationEventType.IDLE_END,
                                null,
                                CpuSimulationReason.idleEnd(currentTime)
                        ));
                    }
                }
                while (unarrivedIdx < unarrived.size() && unarrived.get(unarrivedIdx).getArrival() <= currentTime) {
                    ProcessWorkingState arrP = unarrived.get(unarrivedIdx++);
                    ready.add(arrP);
                    if (recorder != null) {
                        recorder.recordQueueAddTail(-1, arrP.getName());
                        recorder.addEvent(new CpuSimulationEvent(
                                currentTime,
                                CpuSimulationEventType.ARRIVAL,
                                arrP.getName(),
                                CpuSimulationReason.arrival(arrP.getName(), currentTime, arrP.getBurst(), arrP.getPriority(), -1)
                        ));
                    }
                }
            }

            // 2. Dispatch if no process running
            if (running == null) {
                running = Collections.min(ready, srtfComparator);
                ready.remove(running);
                running.recordStart(currentTime);

                com.algorithmstudio.service.CoreCheckpointProbe effectiveProbe = (probe != null) ? probe : this.checkpointProbe;
                if (effectiveProbe != null) {
                    effectiveProbe.onCheckpoint("cpu_schedule_step");
                }

                currentSegmentStart = currentTime;

                if (recorder != null) {
                    recorder.recordQueueRemove(-1, running.getName());
                    int runningRem = running.getRemainingBurst();
                    boolean tieBroken = ready.stream().anyMatch(o -> o.getRemainingBurst() == runningRem);
                    recorder.addEvent(new CpuSimulationEvent(
                            currentTime,
                            CpuSimulationEventType.DISPATCH,
                            running.getName(),
                            CpuSimulationReason.srtfDispatch(running.getName(), running.getRemainingBurst(), running.getArrival(), running.getInputIndex(), tieBroken)
                    ));
                    recorder.commitFrame(currentTime, running.getName(), processes);
                }
            }

            // 3. Running is active: evaluate next milestone
            long finishTime = (long) currentTime + running.getRemainingBurst();
            if (finishTime > CpuSchedulingBudget.MAX_TIMELINE) {
                throw new IllegalArgumentException("Tổng thời gian mô phỏng vượt giới hạn 32-bit.");
            }

            if (unarrivedIdx < unarrived.size() && unarrived.get(unarrivedIdx).getArrival() < finishTime) {
                int nextArrTime = unarrived.get(unarrivedIdx).getArrival();
                int elapsed = nextArrTime - currentTime;
                running.setRemainingBurst(running.getRemainingBurst() - elapsed);
                currentTime = nextArrTime;

                List<ProcessWorkingState> newArrivals = new ArrayList<>();
                while (unarrivedIdx < unarrived.size() && unarrived.get(unarrivedIdx).getArrival() <= currentTime) {
                    ProcessWorkingState arrP = unarrived.get(unarrivedIdx++);
                    newArrivals.add(arrP);
                    ready.add(arrP);
                    if (recorder != null) {
                        recorder.recordQueueAddTail(-1, arrP.getName());
                        recorder.addEvent(new CpuSimulationEvent(
                                currentTime,
                                CpuSimulationEventType.ARRIVAL,
                                arrP.getName(),
                                CpuSimulationReason.arrival(arrP.getName(), currentTime, arrP.getBurst(), arrP.getPriority(), -1)
                        ));
                    }
                }

                boolean preempted = false;
                ProcessWorkingState preemptingP = null;
                for (ProcessWorkingState arrP : newArrivals) {
                    if (arrP.getRemainingBurst() < running.getRemainingBurst()) {
                        preempted = true;
                        preemptingP = arrP;
                        break;
                    }
                }

                if (preempted) {
                    segments.add(new GanttSegment(running.getName(), currentSegmentStart, currentTime));
                    if (segments.size() > CpuSchedulingBudget.MAX_SEGMENTS) {
                        throw new IllegalStateException("Số lượng đoạn Gantt vượt ngân sách cho phép (" + CpuSchedulingBudget.MAX_SEGMENTS + ").");
                    }
                    ready.add(running);
                    if (recorder != null) {
                        recorder.recordQueueAddTail(-1, running.getName());
                        recorder.addEvent(new CpuSimulationEvent(
                                currentTime,
                                CpuSimulationEventType.PREEMPT,
                                running.getName(),
                                CpuSimulationReason.srtfPreempt(running.getName(), running.getRemainingBurst(), preemptingP.getName(), preemptingP.getRemainingBurst())
                        ));
                    }

                    running = Collections.min(ready, srtfComparator);
                    ready.remove(running);
                    running.recordStart(currentTime);
                    currentSegmentStart = currentTime;

                    if (recorder != null) {
                        recorder.recordQueueRemove(-1, running.getName());
                        int runningRem = running.getRemainingBurst();
                        boolean tieBroken = ready.stream().anyMatch(o -> o.getRemainingBurst() == runningRem);
                        recorder.addEvent(new CpuSimulationEvent(
                                currentTime,
                                CpuSimulationEventType.DISPATCH,
                                running.getName(),
                                CpuSimulationReason.srtfDispatch(running.getName(), running.getRemainingBurst(), running.getArrival(), running.getInputIndex(), tieBroken)
                        ));
                        recorder.commitFrame(currentTime, running.getName(), processes);
                    }
                } else {
                    if (recorder != null) {
                        for (ProcessWorkingState arrP : newArrivals) {
                            if (arrP.getRemainingBurst() == running.getRemainingBurst()) {
                                recorder.addEvent(new CpuSimulationEvent(
                                        currentTime,
                                        CpuSimulationEventType.DISPATCH,
                                        running.getName(),
                                        CpuSimulationReason.srtfEqualRetain(running.getName(), running.getRemainingBurst(), arrP.getName(), arrP.getRemainingBurst())
                                ));
                            }
                        }
                        recorder.commitFrame(currentTime, running.getName(), processes);
                    }
                }
            } else {
                // No arrival before finishTime: running completes!
                currentTime = (int) finishTime;
                running.setRemainingBurst(0);
                running.recordCompletion(currentTime);
                segments.add(new GanttSegment(running.getName(), currentSegmentStart, currentTime));
                if (segments.size() > CpuSchedulingBudget.MAX_SEGMENTS) {
                    throw new IllegalStateException("Số lượng đoạn Gantt vượt ngân sách cho phép (" + CpuSchedulingBudget.MAX_SEGMENTS + ").");
                }

                if (recorder != null) {
                    recorder.addEvent(new CpuSimulationEvent(
                            currentTime,
                            CpuSimulationEventType.COMPLETE,
                            running.getName(),
                            CpuSimulationReason.complete(running.getName(), currentTime, running.getTurnaroundTime(), running.getWaitingTime())
                    ));
                }
                running = null;

                while (unarrivedIdx < unarrived.size() && unarrived.get(unarrivedIdx).getArrival() <= currentTime) {
                    ProcessWorkingState arrP = unarrived.get(unarrivedIdx++);
                    ready.add(arrP);
                    if (recorder != null) {
                        recorder.recordQueueAddTail(-1, arrP.getName());
                        recorder.addEvent(new CpuSimulationEvent(
                                currentTime,
                                CpuSimulationEventType.ARRIVAL,
                                arrP.getName(),
                                CpuSimulationReason.arrival(arrP.getName(), currentTime, arrP.getBurst(), arrP.getPriority(), -1)
                        ));
                    }
                }

                if (!ready.isEmpty()) {
                    running = Collections.min(ready, srtfComparator);
                    ready.remove(running);
                    running.recordStart(currentTime);
                    currentSegmentStart = currentTime;

                    if (recorder != null) {
                        recorder.recordQueueRemove(-1, running.getName());
                        int runningRem = running.getRemainingBurst();
                        boolean tieBroken = ready.stream().anyMatch(o -> o.getRemainingBurst() == runningRem);
                        recorder.addEvent(new CpuSimulationEvent(
                                currentTime,
                                CpuSimulationEventType.DISPATCH,
                                running.getName(),
                                CpuSimulationReason.srtfDispatch(running.getName(), running.getRemainingBurst(), running.getArrival(), running.getInputIndex(), tieBroken)
                        ));
                        recorder.commitFrame(currentTime, running.getName(), processes);
                    }
                } else if (recorder != null && unarrivedIdx >= unarrived.size()) {
                    recorder.commitFrame(currentTime, null, processes);
                }
            }
        }

        return segments;
    }

    /**
     * Unified single scheduling loop for Multi-Level Feedback Queue (MLFQ).
     * Shared 3-queue round robin, higher queue preemption with quantum carry,
     * priority boost, and demotion logic.
     */
    private List<GanttSegment> runMlfq(
            List<ProcessWorkingState> processes,
            int q0,
            int q1,
            int q2,
            int boost,
            CpuTraceRecorder recorder,
            com.algorithmstudio.service.CoreCheckpointProbe probe) throws Exception {

        if (q0 <= 0 || q1 <= 0 || q2 <= 0 || boost <= 0) {
            throw new IllegalArgumentException("Cấu hình MLFQ không hợp lệ (tất cả quantum và boost phải > 0).");
        }

        List<ProcessWorkingState> unarrived = new ArrayList<>(processes);
        unarrived.sort(Comparator
                .comparingInt(ProcessWorkingState::getArrival)
                .thenComparingInt(ProcessWorkingState::getInputIndex)
        );

        @SuppressWarnings("unchecked")
        Deque<ProcessWorkingState>[] queues = new Deque[3];
        queues[0] = new ArrayDeque<>();
        queues[1] = new ArrayDeque<>();
        queues[2] = new ArrayDeque<>();

        int unarrivedIdx = 0;
        int currentTime = 0;
        int eventCount = 0;
        List<GanttSegment> segments = new ArrayList<>();

        while (unarrivedIdx < unarrived.size() && unarrived.get(unarrivedIdx).getArrival() <= currentTime) {
            ProcessWorkingState p = unarrived.get(unarrivedIdx++);
            p.setCurrentQueue(0);
            p.setRemainingQuantum(q0);
            queues[0].addLast(p);
            if (recorder != null) {
                recorder.recordQueueAddTail(0, p.getName());
                recorder.addEvent(new CpuSimulationEvent(
                        currentTime,
                        CpuSimulationEventType.ARRIVAL,
                        p.getName(),
                        CpuSimulationReason.arrival(p.getName(), currentTime, p.getBurst(), p.getPriority(), 0)
                ));
            }
        }

        while (unarrivedIdx < unarrived.size() || !queues[0].isEmpty() || !queues[1].isEmpty() || !queues[2].isEmpty()) {
            if (Thread.currentThread().isInterrupted()) {
                throw new InterruptedException("Lập lịch CPU bị hủy.");
            }
            if (++eventCount > CpuSchedulingBudget.MAX_EVENTS) {
                throw new IllegalStateException("Số lượng sự kiện mô phỏng vượt ngân sách cho phép (" + CpuSchedulingBudget.MAX_EVENTS + ").");
            }

            // 1. If all queues are empty, handle IDLE jump
            if (queues[0].isEmpty() && queues[1].isEmpty() && queues[2].isEmpty()) {
                ProcessWorkingState nextArrival = unarrived.get(unarrivedIdx);
                if (currentTime < nextArrival.getArrival()) {
                    if (recorder != null) {
                        recorder.addEvent(new CpuSimulationEvent(
                                currentTime,
                                CpuSimulationEventType.IDLE_START,
                                null,
                                CpuSimulationReason.idleStart(currentTime, nextArrival.getArrival())
                        ));
                        recorder.commitFrame(currentTime, null, processes);
                    }
                    segments.add(new GanttSegment("IDLE", currentTime, nextArrival.getArrival()));
                    if (segments.size() > CpuSchedulingBudget.MAX_SEGMENTS) {
                        throw new IllegalStateException("Số lượng đoạn Gantt vượt ngân sách cho phép (" + CpuSchedulingBudget.MAX_SEGMENTS + ").");
                    }
                    currentTime = nextArrival.getArrival();
                    if (recorder != null) {
                        recorder.addEvent(new CpuSimulationEvent(
                                currentTime,
                                CpuSimulationEventType.IDLE_END,
                                null,
                                CpuSimulationReason.idleEnd(currentTime)
                        ));
                    }
                }

                while (unarrivedIdx < unarrived.size() && unarrived.get(unarrivedIdx).getArrival() <= currentTime) {
                    ProcessWorkingState p = unarrived.get(unarrivedIdx++);
                    p.setCurrentQueue(0);
                    p.setRemainingQuantum(q0);
                    queues[0].addLast(p);
                    if (recorder != null) {
                        recorder.recordQueueAddTail(0, p.getName());
                        recorder.addEvent(new CpuSimulationEvent(
                                currentTime,
                                CpuSimulationEventType.ARRIVAL,
                                p.getName(),
                                CpuSimulationReason.arrival(p.getName(), currentTime, p.getBurst(), p.getPriority(), 0)
                        ));
                    }
                }
                continue;
            }

            // 2. Select highest non-empty queue
            int level = -1;
            if (!queues[0].isEmpty()) level = 0;
            else if (!queues[1].isEmpty()) level = 1;
            else level = 2;

            ProcessWorkingState running = queues[level].pollFirst();
            running.recordStart(currentTime);

            com.algorithmstudio.service.CoreCheckpointProbe effectiveProbe = (probe != null) ? probe : this.checkpointProbe;
            if (effectiveProbe != null) {
                effectiveProbe.onCheckpoint("cpu_schedule_step");
            }

            int maxRun = Math.min(running.getRemainingBurst(), running.getRemainingQuantum());
            long nominalEnd = (long) currentTime + maxRun;
            if (nominalEnd > CpuSchedulingBudget.MAX_TIMELINE) {
                throw new IllegalArgumentException("Tổng thời gian mô phỏng vượt giới hạn 32-bit.");
            }

            long nextBoost = (((long) currentTime / boost) + 1L) * boost;
            long sliceEnd = nominalEnd;
            boolean interruptedByHigherArrival = false;

            if (nextBoost <= sliceEnd) {
                sliceEnd = nextBoost;
            }

            if (level > 0 && unarrivedIdx < unarrived.size()) {
                long arrTime = unarrived.get(unarrivedIdx).getArrival();
                if (arrTime < sliceEnd) {
                    sliceEnd = arrTime;
                    interruptedByHigherArrival = true;
                }
            }

            int sliceStart = currentTime;

            if (recorder != null) {
                recorder.recordQueuePollHead(level, running.getName());
                int plannedSlice = (int) (sliceEnd - currentTime);
                recorder.addEvent(new CpuSimulationEvent(
                        currentTime,
                        CpuSimulationEventType.DISPATCH,
                        running.getName(),
                        CpuSimulationReason.mlfqDispatch(running.getName(), level, plannedSlice, running.getRemainingBurst())
                ));
                recorder.commitFrame(currentTime, running.getName(), processes);

                // Optional intermediate arrivals during Q0 execution
                while (level == 0 && unarrivedIdx < unarrived.size() && unarrived.get(unarrivedIdx).getArrival() < sliceEnd) {
                    int nextArrTime = unarrived.get(unarrivedIdx).getArrival();
                    int elapsed = nextArrTime - currentTime;
                    running.setRemainingBurst(running.getRemainingBurst() - elapsed);
                    running.setRemainingQuantum(running.getRemainingQuantum() - elapsed);
                    currentTime = nextArrTime;

                    while (unarrivedIdx < unarrived.size() && unarrived.get(unarrivedIdx).getArrival() <= currentTime) {
                        ProcessWorkingState arrP = unarrived.get(unarrivedIdx++);
                        arrP.setCurrentQueue(0);
                        arrP.setRemainingQuantum(q0);
                        queues[0].addLast(arrP);
                        recorder.recordQueueAddTail(0, arrP.getName());
                        recorder.addEvent(new CpuSimulationEvent(
                                currentTime,
                                CpuSimulationEventType.ARRIVAL,
                                arrP.getName(),
                                CpuSimulationReason.arrival(arrP.getName(), currentTime, arrP.getBurst(), arrP.getPriority(), 0)
                        ));
                    }
                    recorder.commitFrame(currentTime, running.getName(), processes);
                }
            }

            int runDuration = (int) (sliceEnd - currentTime);
            running.setRemainingBurst(running.getRemainingBurst() - runDuration);
            running.setRemainingQuantum(running.getRemainingQuantum() - runDuration);

            segments.add(new GanttSegment(running.getName(), sliceStart, (int) sliceEnd));
            if (segments.size() > CpuSchedulingBudget.MAX_SEGMENTS) {
                throw new IllegalStateException("Số lượng đoạn Gantt vượt ngân sách cho phép (" + CpuSchedulingBudget.MAX_SEGMENTS + ").");
            }
            currentTime = (int) sliceEnd;

            // Step A: Completion check
            boolean runningCompleted = running.getRemainingBurst() == 0;
            if (runningCompleted) {
                running.recordCompletion(currentTime);
                if (recorder != null) {
                    recorder.addEvent(new CpuSimulationEvent(
                            currentTime,
                            CpuSimulationEventType.COMPLETE,
                            running.getName(),
                            CpuSimulationReason.complete(running.getName(), currentTime, running.getTurnaroundTime(), running.getWaitingTime())
                    ));
                }
            }

            // Step B: Arrivals at currentTime
            List<ProcessWorkingState> newArrivals = new ArrayList<>();
            while (unarrivedIdx < unarrived.size() && unarrived.get(unarrivedIdx).getArrival() <= currentTime) {
                ProcessWorkingState arrP = unarrived.get(unarrivedIdx++);
                newArrivals.add(arrP);
                if (recorder != null) {
                    recorder.addEvent(new CpuSimulationEvent(
                            currentTime,
                            CpuSimulationEventType.ARRIVAL,
                            arrP.getName(),
                            CpuSimulationReason.arrival(arrP.getName(), currentTime, arrP.getBurst(), arrP.getPriority(), 0)
                    ));
                }
            }

            // Step C: Priority boost check
            if (currentTime > 0 && currentTime % boost == 0) {
                Deque<ProcessWorkingState> newQ0 = new ArrayDeque<>();
                List<String> newQ0Names = new ArrayList<>();
                int boostedCount = 0;

                // 1. Unfinished running if level 0
                if (!runningCompleted && level == 0) {
                    running.setCurrentQueue(0);
                    running.setRemainingQuantum(q0);
                    newQ0.addLast(running);
                    newQ0Names.add(running.getName());
                    boostedCount++;
                }

                // 2. Existing Q0 FIFO
                while (!queues[0].isEmpty()) {
                    ProcessWorkingState p = queues[0].pollFirst();
                    p.setCurrentQueue(0);
                    p.setRemainingQuantum(q0);
                    newQ0.addLast(p);
                    newQ0Names.add(p.getName());
                    boostedCount++;
                }

                // 3. New arrivals at milestone t FIFO
                for (ProcessWorkingState p : newArrivals) {
                    p.setCurrentQueue(0);
                    p.setRemainingQuantum(q0);
                    newQ0.addLast(p);
                    newQ0Names.add(p.getName());
                    boostedCount++;
                }

                // 4. Running if level 1, then existing Q1 FIFO
                if (!runningCompleted && level == 1) {
                    running.setCurrentQueue(0);
                    running.setRemainingQuantum(q0);
                    newQ0.addLast(running);
                    newQ0Names.add(running.getName());
                    boostedCount++;
                }
                while (!queues[1].isEmpty()) {
                    ProcessWorkingState p = queues[1].pollFirst();
                    p.setCurrentQueue(0);
                    p.setRemainingQuantum(q0);
                    newQ0.addLast(p);
                    newQ0Names.add(p.getName());
                    boostedCount++;
                }

                // 5. Running if level 2, then existing Q2 FIFO
                if (!runningCompleted && level == 2) {
                    running.setCurrentQueue(0);
                    running.setRemainingQuantum(q0);
                    newQ0.addLast(running);
                    newQ0Names.add(running.getName());
                    boostedCount++;
                }
                while (!queues[2].isEmpty()) {
                    ProcessWorkingState p = queues[2].pollFirst();
                    p.setCurrentQueue(0);
                    p.setRemainingQuantum(q0);
                    newQ0.addLast(p);
                    newQ0Names.add(p.getName());
                    boostedCount++;
                }

                queues[0] = newQ0;

                if (recorder != null) {
                    recorder.recordQueueClearAndSet(0, newQ0Names);
                    recorder.recordQueueClearAndSet(1, Collections.emptyList());
                    recorder.recordQueueClearAndSet(2, Collections.emptyList());
                    recorder.addEvent(new CpuSimulationEvent(
                            currentTime,
                            CpuSimulationEventType.BOOST,
                            null,
                            CpuSimulationReason.mlfqBoost(boostedCount, currentTime)
                    ));
                }
            } else {
                // Step D: Requeue / demote (if NOT boost)
                for (ProcessWorkingState p : newArrivals) {
                    p.setCurrentQueue(0);
                    p.setRemainingQuantum(q0);
                    queues[0].addLast(p);
                    if (recorder != null) {
                        recorder.recordQueueAddTail(0, p.getName());
                    }
                }

                if (!runningCompleted) {
                    if (interruptedByHigherArrival) {
                        queues[level].addFirst(running);
                        if (recorder != null) {
                            recorder.recordQueueAddHead(level, running.getName());
                            String incName = !queues[0].isEmpty() ? queues[0].peekFirst().getName() : "Q0";
                            recorder.addEvent(new CpuSimulationEvent(
                                    currentTime,
                                    CpuSimulationEventType.PREEMPT,
                                    running.getName(),
                                    CpuSimulationReason.mlfqPreemptHigherArrival(running.getName(), level, running.getRemainingQuantum(), incName)
                            ));
                        }
                    } else {
                        if (recorder != null) {
                            recorder.addEvent(new CpuSimulationEvent(
                                    currentTime,
                                    CpuSimulationEventType.QUANTUM_EXPIRED,
                                    running.getName(),
                                    CpuSimulationReason.mlfqQuantumExpired(running.getName(), level, running.getRemainingBurst())
                            ));
                        }
                        if (level == 0) {
                            running.setCurrentQueue(1);
                            running.setRemainingQuantum(q1);
                            queues[1].addLast(running);
                            if (recorder != null) {
                                recorder.recordQueueAddTail(1, running.getName());
                                recorder.addEvent(new CpuSimulationEvent(
                                        currentTime,
                                        CpuSimulationEventType.DEMOTE,
                                        running.getName(),
                                        CpuSimulationReason.mlfqDemote(running.getName(), 0, 1, q1)
                            ));
                            }
                        } else if (level == 1) {
                            running.setCurrentQueue(2);
                            running.setRemainingQuantum(q2);
                            queues[2].addLast(running);
                            if (recorder != null) {
                                recorder.recordQueueAddTail(2, running.getName());
                                recorder.addEvent(new CpuSimulationEvent(
                                        currentTime,
                                        CpuSimulationEventType.DEMOTE,
                                        running.getName(),
                                        CpuSimulationReason.mlfqDemote(running.getName(), 1, 2, q2)
                            ));
                            }
                        } else {
                            running.setCurrentQueue(2);
                            running.setRemainingQuantum(q2);
                            queues[2].addLast(running);
                            if (recorder != null) {
                                recorder.recordQueueAddTail(2, running.getName());
                                recorder.addEvent(new CpuSimulationEvent(
                                        currentTime,
                                        CpuSimulationEventType.REQUEUE,
                                        running.getName(),
                                        CpuSimulationReason.mlfqQ2Requeue(running.getName(), running.getRemainingBurst(), q2)
                            ));
                            }
                        }
                    }
                }
            }

            if (recorder != null && queues[0].isEmpty() && queues[1].isEmpty() && queues[2].isEmpty() && unarrivedIdx >= unarrived.size()) {
                recorder.commitFrame(currentTime, null, processes);
            }
        }

        return segments;
    }
}
