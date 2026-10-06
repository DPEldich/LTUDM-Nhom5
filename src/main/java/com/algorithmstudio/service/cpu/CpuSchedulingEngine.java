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
 * and event-driven Round Robin with deterministic tie-breaking and resource bounds.
 */
public class CpuSchedulingEngine {

    public CpuResponse schedule(CpuRequest request) throws Exception {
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

        List<GanttSegment> segments;
        String displayAlg;

        switch (algUpper) {
            case "FCFS" -> {
                displayAlg = "FCFS";
                segments = runFcfs(workingProcesses);
            }
            case "SJF" -> {
                displayAlg = "SJF";
                segments = runSjf(workingProcesses);
            }
            case "PRIORITY" -> {
                displayAlg = "Priority";
                boolean isLowerHigher = !"Higher number = higher priority".equalsIgnoreCase(request.getPriorityMode());
                segments = runPriority(workingProcesses, isLowerHigher);
            }
            case "RR", "ROUND ROBIN", "ROUND_ROBIN" -> {
                displayAlg = "Round Robin";
                segments = runRoundRobin(workingProcesses, request.getQuantum());
            }
            case "SRTF" -> {
                displayAlg = "SRTF";
                segments = runSrtf(workingProcesses);
            }
            case "MLFQ" -> {
                displayAlg = "MLFQ";
                segments = runMlfq(workingProcesses, request.getMlfqQ0(), request.getMlfqQ1(), request.getMlfqQ2(), request.getMlfqBoost());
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

    private List<GanttSegment> runFcfs(List<ProcessWorkingState> processes) throws Exception {
        List<ProcessWorkingState> sorted = new ArrayList<>(processes);
        sorted.sort(Comparator
                .comparingInt(ProcessWorkingState::getArrival)
                .thenComparingInt(ProcessWorkingState::getInputIndex)
        );

        List<GanttSegment> segments = new ArrayList<>();
        int currentTime = 0;
        int eventCount = 0;

        for (ProcessWorkingState p : sorted) {
            if (Thread.currentThread().isInterrupted()) {
                throw new InterruptedException("Lập lịch CPU bị hủy.");
            }
            if (++eventCount > CpuSchedulingBudget.MAX_EVENTS) {
                throw new IllegalStateException("Số lượng sự kiện mô phỏng vượt ngân sách cho phép (" + CpuSchedulingBudget.MAX_EVENTS + ").");
            }

            if (currentTime < p.getArrival()) {
                segments.add(new GanttSegment("IDLE", currentTime, p.getArrival()));
                currentTime = p.getArrival();
            }

            p.recordStart(currentTime);
            long nextTime = (long) currentTime + p.getBurst();
            if (nextTime > CpuSchedulingBudget.MAX_TIMELINE) {
                throw new IllegalArgumentException("Tổng thời gian mô phỏng vượt giới hạn 32-bit.");
            }

            int start = currentTime;
            int end = (int) nextTime;
            currentTime = end;
            p.recordCompletion(currentTime);
            segments.add(new GanttSegment(p.getName(), start, end));

            if (segments.size() > CpuSchedulingBudget.MAX_SEGMENTS) {
                throw new IllegalStateException("Số lượng đoạn Gantt vượt ngân sách cho phép (" + CpuSchedulingBudget.MAX_SEGMENTS + ").");
            }
        }

        return segments;
    }

    private List<GanttSegment> runSjf(List<ProcessWorkingState> processes) throws Exception {
        List<ProcessWorkingState> remaining = new ArrayList<>(processes);
        List<GanttSegment> segments = new ArrayList<>();
        int currentTime = 0;
        int eventCount = 0;

        while (!remaining.isEmpty()) {
            if (Thread.currentThread().isInterrupted()) {
                throw new InterruptedException("Lập lịch CPU bị hủy.");
            }
            if (++eventCount > CpuSchedulingBudget.MAX_EVENTS) {
                throw new IllegalStateException("Số lượng sự kiện mô phỏng vượt ngân sách cho phép (" + CpuSchedulingBudget.MAX_EVENTS + ").");
            }

            final int now = currentTime;
            List<ProcessWorkingState> available = remaining.stream()
                    .filter(p -> p.getArrival() <= now)
                    .toList();

            if (available.isEmpty()) {
                int minArrival = remaining.stream().mapToInt(ProcessWorkingState::getArrival).min().getAsInt();
                segments.add(new GanttSegment("IDLE", currentTime, minArrival));
                currentTime = minArrival;
                continue;
            }

            ProcessWorkingState best = available.stream().min(
                    Comparator.comparingInt(ProcessWorkingState::getBurst)
                            .thenComparingInt(ProcessWorkingState::getArrival)
                            .thenComparingInt(ProcessWorkingState::getInputIndex)
            ).get();

            best.recordStart(currentTime);
            long nextTime = (long) currentTime + best.getBurst();
            if (nextTime > CpuSchedulingBudget.MAX_TIMELINE) {
                throw new IllegalArgumentException("Tổng thời gian mô phỏng vượt giới hạn 32-bit.");
            }

            int start = currentTime;
            int end = (int) nextTime;
            currentTime = end;
            best.recordCompletion(currentTime);
            segments.add(new GanttSegment(best.getName(), start, end));
            remaining.remove(best);

            if (segments.size() > CpuSchedulingBudget.MAX_SEGMENTS) {
                throw new IllegalStateException("Số lượng đoạn Gantt vượt ngân sách cho phép (" + CpuSchedulingBudget.MAX_SEGMENTS + ").");
            }
        }

        return segments;
    }

    private List<GanttSegment> runPriority(List<ProcessWorkingState> processes, boolean isLowerNumberHigher) throws Exception {
        List<ProcessWorkingState> remaining = new ArrayList<>(processes);
        List<GanttSegment> segments = new ArrayList<>();
        int currentTime = 0;
        int eventCount = 0;

        Comparator<ProcessWorkingState> priorityComparator = (a, b) -> {
            int cmp = isLowerNumberHigher
                    ? Integer.compare(a.getPriority(), b.getPriority())
                    : Integer.compare(b.getPriority(), a.getPriority());
            if (cmp != 0) return cmp;
            cmp = Integer.compare(a.getArrival(), b.getArrival());
            if (cmp != 0) return cmp;
            return Integer.compare(a.getInputIndex(), b.getInputIndex());
        };

        while (!remaining.isEmpty()) {
            if (Thread.currentThread().isInterrupted()) {
                throw new InterruptedException("Lập lịch CPU bị hủy.");
            }
            if (++eventCount > CpuSchedulingBudget.MAX_EVENTS) {
                throw new IllegalStateException("Số lượng sự kiện mô phỏng vượt ngân sách cho phép (" + CpuSchedulingBudget.MAX_EVENTS + ").");
            }

            final int now = currentTime;
            List<ProcessWorkingState> available = remaining.stream()
                    .filter(p -> p.getArrival() <= now)
                    .toList();

            if (available.isEmpty()) {
                int minArrival = remaining.stream().mapToInt(ProcessWorkingState::getArrival).min().getAsInt();
                segments.add(new GanttSegment("IDLE", currentTime, minArrival));
                currentTime = minArrival;
                continue;
            }

            ProcessWorkingState best = available.stream().min(priorityComparator).get();

            best.recordStart(currentTime);
            long nextTime = (long) currentTime + best.getBurst();
            if (nextTime > CpuSchedulingBudget.MAX_TIMELINE) {
                throw new IllegalArgumentException("Tổng thời gian mô phỏng vượt giới hạn 32-bit.");
            }

            int start = currentTime;
            int end = (int) nextTime;
            currentTime = end;
            best.recordCompletion(currentTime);
            segments.add(new GanttSegment(best.getName(), start, end));
            remaining.remove(best);

            if (segments.size() > CpuSchedulingBudget.MAX_SEGMENTS) {
                throw new IllegalStateException("Số lượng đoạn Gantt vượt ngân sách cho phép (" + CpuSchedulingBudget.MAX_SEGMENTS + ").");
            }
        }

        return segments;
    }

    private List<GanttSegment> runRoundRobin(List<ProcessWorkingState> processes, int quantum) throws Exception {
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
                    segments.add(new GanttSegment("IDLE", currentTime, nextArrival.getArrival()));
                    currentTime = nextArrival.getArrival();
                }
                while (unarrivedIdx < unarrived.size() && unarrived.get(unarrivedIdx).getArrival() <= currentTime) {
                    readyQueue.addLast(unarrived.get(unarrivedIdx++));
                }
            }

            ProcessWorkingState current = readyQueue.pollFirst();
            current.recordStart(currentTime);

            int slice = Math.min(current.getRemainingBurst(), quantum);
            long nextTime = (long) currentTime + slice;
            if (nextTime > CpuSchedulingBudget.MAX_TIMELINE) {
                throw new IllegalArgumentException("Tổng thời gian mô phỏng vượt giới hạn 32-bit.");
            }

            int start = currentTime;
            int end = (int) nextTime;
            currentTime = end;
            current.setRemainingBurst(current.getRemainingBurst() - slice);

            segments.add(new GanttSegment(current.getName(), start, end));
            if (segments.size() > CpuSchedulingBudget.MAX_SEGMENTS) {
                throw new IllegalStateException("Số lượng đoạn Gantt vượt ngân sách cho phép (" + CpuSchedulingBudget.MAX_SEGMENTS + ").");
            }

            // Order of events at t = end:
            // 1. Enqueue all newly arrived processes up to and including currentTime
            while (unarrivedIdx < unarrived.size() && unarrived.get(unarrivedIdx).getArrival() <= currentTime) {
                readyQueue.addLast(unarrived.get(unarrivedIdx++));
            }

            // 2. Then requeue current process if it has remaining burst
            if (current.getRemainingBurst() > 0) {
                readyQueue.addLast(current);
            } else {
                current.recordCompletion(currentTime);
            }
        }

        return segments;
    }

    private List<GanttSegment> runSrtf(List<ProcessWorkingState> processes) throws Exception {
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

        Comparator<ProcessWorkingState> srtfComparator = Comparator
                .comparingInt(ProcessWorkingState::getRemainingBurst)
                .thenComparingInt(ProcessWorkingState::getArrival)
                .thenComparingInt(ProcessWorkingState::getInputIndex);

        while (unarrivedIdx < unarrived.size() || !ready.isEmpty() || running != null) {
            if (Thread.currentThread().isInterrupted()) {
                throw new InterruptedException("Lập lịch CPU bị hủy.");
            }
            if (++eventCount > CpuSchedulingBudget.MAX_EVENTS) {
                throw new IllegalStateException("Số lượng sự kiện mô phỏng vượt ngân sách cho phép (" + CpuSchedulingBudget.MAX_EVENTS + ").");
            }

            // 1. If CPU is idle (no running process and ready queue empty)
            if (running == null && ready.isEmpty()) {
                ProcessWorkingState nextArr = unarrived.get(unarrivedIdx);
                if (currentTime < nextArr.getArrival()) {
                    segments.add(new GanttSegment("IDLE", currentTime, nextArr.getArrival()));
                    if (segments.size() > CpuSchedulingBudget.MAX_SEGMENTS) {
                        throw new IllegalStateException("Số lượng đoạn Gantt vượt ngân sách cho phép (" + CpuSchedulingBudget.MAX_SEGMENTS + ").");
                    }
                    currentTime = nextArr.getArrival();
                }
                while (unarrivedIdx < unarrived.size() && unarrived.get(unarrivedIdx).getArrival() <= currentTime) {
                    ready.add(unarrived.get(unarrivedIdx++));
                }
            }

            // 2. If no process is running, pick the best from ready queue
            if (running == null) {
                running = Collections.min(ready, srtfComparator);
                ready.remove(running);
                running.recordStart(currentTime);
                currentSegmentStart = currentTime;
            }

            // 3. running is now active. Determine how long it can run before the next event.
            long finishTime = (long) currentTime + running.getRemainingBurst();
            if (finishTime > CpuSchedulingBudget.MAX_TIMELINE) {
                throw new IllegalArgumentException("Tổng thời gian mô phỏng vượt giới hạn 32-bit.");
            }

            // Check next arrival
            if (unarrivedIdx < unarrived.size() && unarrived.get(unarrivedIdx).getArrival() < finishTime) {
                int nextArrTime = unarrived.get(unarrivedIdx).getArrival();
                int elapsed = nextArrTime - currentTime;
                running.setRemainingBurst(running.getRemainingBurst() - elapsed);
                currentTime = nextArrTime;

                // Collect all arrivals at nextArrTime
                List<ProcessWorkingState> newArrivals = new ArrayList<>();
                while (unarrivedIdx < unarrived.size() && unarrived.get(unarrivedIdx).getArrival() <= currentTime) {
                    ProcessWorkingState arrP = unarrived.get(unarrivedIdx++);
                    newArrivals.add(arrP);
                    ready.add(arrP);
                }

                // Check if any newly arrived process strictly preempts running
                boolean preempted = false;
                for (ProcessWorkingState arrP : newArrivals) {
                    if (arrP.getRemainingBurst() < running.getRemainingBurst()) {
                        preempted = true;
                        break;
                    }
                }

                if (preempted) {
                    segments.add(new GanttSegment(running.getName(), currentSegmentStart, currentTime));
                    if (segments.size() > CpuSchedulingBudget.MAX_SEGMENTS) {
                        throw new IllegalStateException("Số lượng đoạn Gantt vượt ngân sách cho phép (" + CpuSchedulingBudget.MAX_SEGMENTS + ").");
                    }
                    ready.add(running);
                    running = null;
                }
                // If not preempted, running continues and currentSegmentStart stays unchanged.
            } else {
                // No arrival before finishTime. running completes!
                currentTime = (int) finishTime;
                running.setRemainingBurst(0);
                running.recordCompletion(currentTime);
                segments.add(new GanttSegment(running.getName(), currentSegmentStart, currentTime));
                if (segments.size() > CpuSchedulingBudget.MAX_SEGMENTS) {
                    throw new IllegalStateException("Số lượng đoạn Gantt vượt ngân sách cho phép (" + CpuSchedulingBudget.MAX_SEGMENTS + ").");
                }
                running = null;

                // Also admit any processes arriving exactly at finishTime
                while (unarrivedIdx < unarrived.size() && unarrived.get(unarrivedIdx).getArrival() <= currentTime) {
                    ready.add(unarrived.get(unarrivedIdx++));
                }
            }
        }

        return segments;
    }

    private List<GanttSegment> runMlfq(List<ProcessWorkingState> processes, int q0, int q1, int q2, int boost) throws Exception {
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
                    segments.add(new GanttSegment("IDLE", currentTime, nextArrival.getArrival()));
                    if (segments.size() > CpuSchedulingBudget.MAX_SEGMENTS) {
                        throw new IllegalStateException("Số lượng đoạn Gantt vượt ngân sách cho phép (" + CpuSchedulingBudget.MAX_SEGMENTS + ").");
                    }
                    currentTime = nextArrival.getArrival();
                }

                // Collect arrivals at currentTime into Q0
                while (unarrivedIdx < unarrived.size() && unarrived.get(unarrivedIdx).getArrival() <= currentTime) {
                    ProcessWorkingState p = unarrived.get(unarrivedIdx++);
                    p.setCurrentQueue(0);
                    p.setRemainingQuantum(q0);
                    queues[0].addLast(p);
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

            int maxRun = Math.min(running.getRemainingBurst(), running.getRemainingQuantum());
            long nominalEnd = (long) currentTime + maxRun;
            if (nominalEnd > CpuSchedulingBudget.MAX_TIMELINE) {
                throw new IllegalArgumentException("Tổng thời gian mô phỏng vượt giới hạn 32-bit.");
            }

            // 3. Determine next potential interruption events
            // 3. Determine next potential interruption events
            // (a) Priority boost milestone: strictly greater than currentTime
            long nextBoost = (((long) currentTime / boost) + 1L) * boost;

            long sliceEnd = nominalEnd;
            boolean interruptedByHigherArrival = false;

            if (nextBoost <= sliceEnd) {
                sliceEnd = nextBoost;
            }

            // (b) Higher queue arrival (only preempts if running is in Q1 or Q2)
            if (level > 0 && unarrivedIdx < unarrived.size()) {
                long arrTime = unarrived.get(unarrivedIdx).getArrival();
                if (arrTime < sliceEnd) {
                    sliceEnd = arrTime;
                    interruptedByHigherArrival = true;
                }
            }

            int runDuration = (int) (sliceEnd - currentTime);
            running.setRemainingBurst(running.getRemainingBurst() - runDuration);
            running.setRemainingQuantum(running.getRemainingQuantum() - runDuration);

            segments.add(new GanttSegment(running.getName(), currentTime, (int) sliceEnd));
            if (segments.size() > CpuSchedulingBudget.MAX_SEGMENTS) {
                throw new IllegalStateException("Số lượng đoạn Gantt vượt ngân sách cho phép (" + CpuSchedulingBudget.MAX_SEGMENTS + ").");
            }
            currentTime = (int) sliceEnd;

            // 4. End-of-slice event sequence at currentTime:
            // Step A: Completion check
            boolean runningCompleted = running.getRemainingBurst() == 0;
            if (runningCompleted) {
                running.recordCompletion(currentTime);
            }

            // Step B: Arrivals at currentTime
            List<ProcessWorkingState> newArrivals = new ArrayList<>();
            while (unarrivedIdx < unarrived.size() && unarrived.get(unarrivedIdx).getArrival() <= currentTime) {
                newArrivals.add(unarrived.get(unarrivedIdx++));
            }

            // Step C: Priority boost check
            if (currentTime > 0 && currentTime % boost == 0) {
                Deque<ProcessWorkingState> newQ0 = new ArrayDeque<>();

                // 1. Unfinished running if level 0 (treated as head of Q0)
                if (!runningCompleted && level == 0) {
                    running.setCurrentQueue(0);
                    running.setRemainingQuantum(q0);
                    newQ0.addLast(running);
                }

                // 2. Existing Q0 FIFO
                while (!queues[0].isEmpty()) {
                    ProcessWorkingState p = queues[0].pollFirst();
                    p.setCurrentQueue(0);
                    p.setRemainingQuantum(q0);
                    newQ0.addLast(p);
                }

                // 3. New arrivals at milestone t FIFO (admitted to tail of Q0 before lower queues are boosted)
                for (ProcessWorkingState p : newArrivals) {
                    p.setCurrentQueue(0);
                    p.setRemainingQuantum(q0);
                    newQ0.addLast(p);
                }

                // 4. Running if level 1, then existing Q1 FIFO
                if (!runningCompleted && level == 1) {
                    running.setCurrentQueue(0);
                    running.setRemainingQuantum(q0);
                    newQ0.addLast(running);
                }
                while (!queues[1].isEmpty()) {
                    ProcessWorkingState p = queues[1].pollFirst();
                    p.setCurrentQueue(0);
                    p.setRemainingQuantum(q0);
                    newQ0.addLast(p);
                }

                // 5. Running if level 2, then existing Q2 FIFO
                if (!runningCompleted && level == 2) {
                    running.setCurrentQueue(0);
                    running.setRemainingQuantum(q0);
                    newQ0.addLast(running);
                }
                while (!queues[2].isEmpty()) {
                    ProcessWorkingState p = queues[2].pollFirst();
                    p.setCurrentQueue(0);
                    p.setRemainingQuantum(q0);
                    newQ0.addLast(p);
                }

                queues[0] = newQ0;
                // queues[1] and queues[2] are now empty
            } else {
                // Step D: Requeue / demote (if NOT boost)
                // Add new arrivals to tail of Q0
                for (ProcessWorkingState p : newArrivals) {
                    p.setCurrentQueue(0);
                    p.setRemainingQuantum(q0);
                    queues[0].addLast(p);
                }

                if (!runningCompleted) {
                    if (interruptedByHigherArrival) {
                        // Quantum carry on higher queue preempt: return to FRONT of current level
                        queues[level].addFirst(running);
                    } else {
                        // Quantum expired! Demote to lower queue (or requeue at tail of Q2)
                        if (level == 0) {
                            running.setCurrentQueue(1);
                            running.setRemainingQuantum(q1);
                            queues[1].addLast(running);
                        } else if (level == 1) {
                            running.setCurrentQueue(2);
                            running.setRemainingQuantum(q2);
                            queues[2].addLast(running);
                        } else {
                            running.setCurrentQueue(2);
                            running.setRemainingQuantum(q2);
                            queues[2].addLast(running);
                        }
                    }
                }
            }
        }

        return segments;
    }
}
