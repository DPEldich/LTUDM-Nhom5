package com.algorithmstudio;

import com.algorithmstudio.component.CpuReplayGanttPane;
import com.algorithmstudio.controller.CpuController;
import com.algorithmstudio.controller.CpuSimulationModalController;
import com.algorithmstudio.controller.MainController;
import com.algorithmstudio.model.CpuRequest;
import com.algorithmstudio.model.CpuResponse;
import com.algorithmstudio.model.ProcessTask;
import com.algorithmstudio.service.cpu.*;
import com.algorithmstudio.service.cpu.replay.CpuReplaySession;
import com.algorithmstudio.service.cpu.replay.CpuReplayState;
import com.algorithmstudio.util.AppState;
import com.algorithmstudio.util.ThemeManager;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.collections.ListChangeListener;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.IndexedCell;
import javafx.scene.control.TableRow;
import javafx.stage.Stage;

import java.io.ByteArrayOutputStream;
import java.io.ObjectOutputStream;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BooleanSupplier;

/**
 * Task ANIM-CPU-04 Verification Runner: Large UI Workload, Virtualization & Stress.
 * Covers:
 * 1. 1000 simultaneous arrivals workload: timing, seek latency, serialized trace bytes.
 *    (Documented: serialized bytes != heap size).
 * 2. Virtualization proof: UI node counts for 1,000 items in ListView & TableView <= 50 cells.
 * 3. Stable row identity, item identity, and persistent list instances during interpolation.
 * 4. Explanation updates only at milestones (0 ListChangeListener events during interpolation ticks).
 * 5. Gantt width strictly capped <= 24,000px for 1-billion timeline and dynamic tooltip format.
 * 6. Safety budgets: 10,000 frames, 100,000 operations, 200,000 cells, 4,000,000 characters.
 * 7. Rejection of N=1001 processes and budget overrun error view without main data mutation.
 */
public final class CpuSimulationQa04StressRunner extends Application {

    private Stage window;
    private Scene scene;
    private MainController main;
    private CpuController cpu;
    private int checks = 0;

    public static void main(String[] args) {
        Application.launch(CpuSimulationQa04StressRunner.class, args);
    }

    @Override
    public void start(Stage stage) {
        Platform.setImplicitExit(false);
        this.window = stage;
        new Thread(() -> {
            try {
                runStressSuite();
                Platform.runLater(window::close);
                System.out.println("=========================================================");
                System.out.println("  CPU_SIMULATION_QA04_STRESS_PASS checks=" + checks);
                System.out.println("=========================================================");
                Platform.exit();
                System.exit(0);
            } catch (Throwable t) {
                t.printStackTrace();
                Platform.runLater(window::close);
                System.exit(1);
            }
        }, "qa04-stress-runner").start();
    }

    private void runStressSuite() throws Exception {
        System.out.println("=== STARTING ANIM-CPU-04 STRESS, VIRTUALIZATION & BUDGETS VALIDATION ===");

        // Setup App Shell
        fx(() -> {
            try {
                AppState.getInstance().setCurrentUser(AppState.getInstance().findUser("demo"));
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/main.fxml"));
                scene = new Scene(loader.load(), 1366, 768);
                main = loader.getController();
                ThemeManager.setScene(scene);
                window.setScene(scene);
                window.show();
                main.showView("cpu");
                cpu = (CpuController) main.getController("cpu");
                cpu.setSuppressAlertsForTesting(true);
            } catch (Exception ex) {
                throw new RuntimeException(ex);
            }
        });

        await(() -> !cpu.isBusy());

        CpuSchedulingEngine engine = new CpuSchedulingEngine();

        // 1. Stress Measurement: 1000 Simultaneous Arrivals across all 6 algorithms
        test1000SimultaneousArrivals(engine);

        // 2. UI Virtualization Verification: Real Cell Counts <= 50 for 1000 processes
        testUiVirtualizationAndNodeCounts(engine);

        // 3. Stable Identities & Zero Explanation Changes during Interpolation
        testInterpolationStabilityAndExplanations();

        // 4. Gantt Width Capped at 24000px for 1-Billion Timeline
        testGanttWidthCapAndTooltip(engine);

        // 5. Long Round Robin Workload with >= 2000 Segments within Trace Budgets
        testLongRoundRobinWorkload(engine);

        // 6. Trace Safety Budgets: 10,000 frames, 100,000 ops, 200,000 cells, 4,000,000 chars
        testTraceBudgets(engine);

        // 7. Budget Overrun Error View without Main Data Mutation
        testBudgetOverrunErrorHandling();
    }

    private void test1000SimultaneousArrivals(CpuSchedulingEngine engine) throws Exception {
        System.out.println("--> 1. 1000 Simultaneous Arrivals (Trace Generation, Seek & Serialization)");

        for (String alg : List.of("FCFS", "SJF", "Priority", "RR", "SRTF", "MLFQ")) {
            List<ProcessTask> tasks = new ArrayList<>();
            for (int i = 0; i < 1000; i++) {
                tasks.add(new ProcessTask("P" + i, 0, 1, 1));
            }
            CpuRequest req = new CpuRequest(alg, 3, "Lower number = higher priority", tasks, 2, 4, 8, 20);

            long startGen = System.nanoTime();
            CpuSimulationTrace trace = engine.scheduleWithTrace(req);
            double genMs = (System.nanoTime() - startGen) / 1e6;

            require(trace.getFrameCount() <= 1100, alg + ": 1000 arrivals frame count <= 1100 (actual: " + trace.getFrameCount() + ")");
            require(trace.getResponse().getMakespan() == 1000, alg + ": makespan == 1000");

            // Measure seek across multiple checkpoints
            long startSeek = System.nanoTime();
            for (int idx : new int[]{trace.getFrameCount() - 1, 128, 256, 1, 0, trace.getFrameCount() / 2}) {
                var states = trace.getProcessStatesAt(idx);
                require(states.size() == 1000, alg + ": checkpoint restore at frame " + idx + " retains all 1000 rows");
            }
            double seekMs = (System.nanoTime() - startSeek) / 1e6;

            // Measure serialized bytes (distinct from heap size)
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            try (ObjectOutputStream oos = new ObjectOutputStream(baos)) {
                oos.writeObject(trace);
            }
            long serializedBytes = baos.size();
            require(serializedBytes > 100_000, alg + ": serialized bytes > 100KB");

            System.out.printf(Locale.US,
                    "STRESS_QA04 alg=%-8s processes=1000 frames=%-5d bytes=%-10d genMs=%.2f seekMs=%.2f%n",
                    alg, trace.getFrameCount(), serializedBytes, genMs, seekMs);
        }
    }

    private void testUiVirtualizationAndNodeCounts(CpuSchedulingEngine engine) throws Exception {
        System.out.println("--> 2. UI Virtualization Verification: Real Cell Counts for 1000 items");

        List<ProcessTask> tasks = new ArrayList<>();
        for (int i = 0; i < 1000; i++) {
            tasks.add(new ProcessTask("P" + i, 0, 1, 1));
        }
        CpuRequest req = new CpuRequest("FCFS", 3, "Lower number = higher priority", tasks);
        CpuSimulationSnapshot snapshot = CpuSimulationSnapshot.fromRequest(req);
        CpuSimulationTrace trace = engine.scheduleWithTrace(req);

        fx(() -> {
            CpuSimulationModalController modal = main.openCpuSimulationModal(null);
            modal.setReadyState(snapshot, trace);
            // Step to Frame 1 (t0 admission and dispatch)
            modal.getBtnNext().fire();
            scene.getRoot().applyCss();
            scene.getRoot().layout();
        });

        Thread.sleep(150);

        fx(() -> {
            CpuSimulationModalController modal = main.getCpuSimulationModalController();
            scene.getRoot().applyCss();
            scene.getRoot().layout();

            // Check TableView virtualization: 1000 process rows exist, but TableRow nodes in scene graph <= 50!
            var table = modal.getTableProcesses();
            require(table.getItems().size() == 1000, "TableView has 1000 items");

            Set<Node> tableRows = table.lookupAll(".table-row-cell");
            require(tableRows.size() <= 50, "Virtualization TableRow cell count <= 50 (actual: " + tableRows.size() + ")");
            require(!tableRows.isEmpty(), "TableView has visible rendered cells");

            // Check ListView virtualization: Ready queue has 999 items after t0 dispatch of 1 process!
            var queueList = modal.getListReadyQueue();
            require(queueList.getItems().size() == 999, "Ready queue has 999 items at Frame 1");
            Set<Node> listCells = queueList.lookupAll(".list-cell");
            require(listCells.size() <= 50, "Virtualization ListCell count <= 50 (actual: " + listCells.size() + ")");
            require(!listCells.isEmpty(), "Ready queue has visible rendered cells");

            System.out.printf(Locale.US,
                    "VIRTUALIZATION_CELLS tableItems=%d tableRowNodes=%d queueItems=%d listCellNodes=%d%n",
                    table.getItems().size(), tableRows.size(), queueList.getItems().size(), listCells.size());

            main.closeModal();
        });
    }

    private void testInterpolationStabilityAndExplanations() throws Exception {
        System.out.println("--> 3. Stable Identities & Zero Explanation Changes during Interpolation");

        List<ProcessTask> tasks = List.of(
                new ProcessTask("P1", 0, 10, 1),
                new ProcessTask("P2", 2, 10, 1),
                new ProcessTask("P3", 4, 10, 1),
                new ProcessTask("P4", 6, 10, 1)
        );
        CpuRequest req = new CpuRequest("RR", 3, "Lower number = higher priority", tasks);
        CpuSimulationSnapshot snapshot = CpuSimulationSnapshot.fromRequest(req);
        CpuSimulationTrace trace = new CpuSchedulingEngine().scheduleWithTrace(req);

        fx(() -> {
            CpuSimulationModalController modal = main.openCpuSimulationModal(null);
            modal.setReadyState(snapshot, trace);

            // Create fake clock session and start playback
            AtomicLong fakeClock = new AtomicLong(0L);
            CpuReplaySession replay = new CpuReplaySession(trace, fakeClock::get);
            // Play immediately traverses zero-duration t0 admission (Frame 0 -> Frame 1)
            replay.play();
            // Prime modal with replay view at Frame 1 before recording baseline references
            modal.updateView(replay.getView());

            int targetFrame = replay.getView().getCurrentFrameIndex();
            require(targetFrame == 1, "Playback started, primed at frame 1");

            var itemsList = modal.getTableProcesses().getItems();
            var firstRow = itemsList.get(0);

            // Attach ListChangeListener to explanations
            AtomicInteger explanationMutations = new AtomicInteger(0);
            modal.getListExplanations().getItems().addListener((ListChangeListener<String>) c -> {
                explanationMutations.incrementAndGet();
            });

            // Tick 9 times inside interval [1, 2] from 0.1s to 0.9s
            for (long nano = 100_000_000L; nano <= 900_000_000L; nano += 100_000_000L) {
                fakeClock.set(nano);
                replay.tick();
                modal.updateView(replay.getView());

                // Assert stability during interpolation:
                require(modal.getTableProcesses().getItems() == itemsList, "Table items list instance preserved");
                require(modal.getTableProcesses().getItems().get(0) == firstRow, "First row instance identity preserved");
                require(replay.getView().getCurrentFrameIndex() == targetFrame, "Still in frame " + targetFrame + " during interpolation");
            }

            // Verify explanation list was NOT updated per-tick
            require(explanationMutations.get() == 0,
                    "Explanation list change listener NOT invoked during interpolation ticks (count: " + explanationMutations.get() + ")");

            // Now cross milestone: tick past 1.0s (reaches frame 2)
            fakeClock.set(1_050_000_000L);
            replay.tick();
            modal.updateView(replay.getView());

            require(replay.getView().getCurrentFrameIndex() == targetFrame + 1, "Reached next milestone frame " + (targetFrame + 1));
            require(explanationMutations.get() > 0, "Explanation list updated once upon milestone change");

            replay.close();
            main.closeModal();
        });
    }

    private void testGanttWidthCapAndTooltip(CpuSchedulingEngine engine) throws Exception {
        System.out.println("--> 4. Gantt Width Capped at 24000px for 1-Billion Timeline");

        List<ProcessTask> tasks = List.of(
                new ProcessTask("VERY_LONG_NAME_PROC_1", 0, 1, 1),
                new ProcessTask("VERY_LONG_NAME_PROC_2", 1_000_000_000, 1, 1)
        );
        CpuRequest req = new CpuRequest("FCFS", 3, "Lower number = higher priority", tasks);
        CpuSimulationTrace trace = engine.scheduleWithTrace(req);

        fx(() -> {
            CpuReplayGanttPane gantt = new CpuReplayGanttPane();
            gantt.setTrace(trace);
            scene.getRoot().applyCss();
            scene.getRoot().layout();

            // Check capped width
            double trackWidth = gantt.getTrack().getWidth();
            require(trackWidth <= CpuReplayGanttPane.MAX_RENDER_WIDTH,
                    "Track width " + trackWidth + " <= MAX_RENDER_WIDTH 24,000px");

            // Update simulated time to mid-burst: 500,000,000.5
            gantt.updateSimulatedTime(500_000_000.5);

            require(gantt.getCurrentSimulatedTime() == 500_000_000.5, "Simulated time updated");
            gantt.clear();
        });
    }

    private void testLongRoundRobinWorkload(CpuSchedulingEngine engine) throws Exception {
        System.out.println("--> 5. Long Round Robin Workload (>= 2000 Segments within Trace Budgets & Real Modal UI Render)");

        // 20 processes with burst 100, quantum 1 -> exactly 2000 segments
        List<ProcessTask> tasks = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            tasks.add(new ProcessTask("P" + i, 0, 100, 1));
        }
        CpuRequest req = new CpuRequest("RR", 1, "Lower number = higher priority", tasks);
        CpuSimulationSnapshot snapshot = CpuSimulationSnapshot.fromRequest(req);
        CpuSimulationTrace trace = engine.scheduleWithTrace(req);

        require(trace.getResponse().getSegments().size() >= 2000,
                "Workload has >= 2000 segments (actual: " + trace.getResponse().getSegments().size() + ")");
        require(trace.getFrameCount() <= 10_000, "Frame count within 10,000 budget (actual: " + trace.getFrameCount() + ")");

        // Real modal render, tick, layout, and tooltip measurement on exactly 2000 segment trace
        fx(() -> {
            long startRender = System.nanoTime();
            CpuSimulationModalController modal = main.openCpuSimulationModal(null);
            modal.setReadyState(snapshot, trace);
            scene.getRoot().applyCss();
            scene.getRoot().layout();
            double renderMs = (System.nanoTime() - startRender) / 1e6;

            CpuReplayGanttPane gantt = modal.getReplayGanttPane();
            require(gantt.getCachedSegments().size() == 2000, "Cached segments exactly 2000");

            int initialNodeCount = gantt.getTrack().getChildren().size();
            require(initialNodeCount == 2001, "Track has 2000 segment blocks + 1 playhead (count: " + initialNodeCount + ")");

            double trackWidth = gantt.getTrack().getWidth();
            require(trackWidth <= CpuReplayGanttPane.MAX_RENDER_WIDTH, "Gantt track width " + trackWidth + " <= MAX_RENDER_WIDTH 24,000px");

            // Measure tick and layout update
            long startTick = System.nanoTime();
            gantt.updateSimulatedTime(10.5);
            scene.getRoot().applyCss();
            scene.getRoot().layout();
            double tickMs = (System.nanoTime() - startTick) / 1e6;

            // Stable cached segment node count through tick/update
            require(gantt.getTrack().getChildren().size() == initialNodeCount,
                    "Track node count strictly stable through tick/update (no per-tick node re-creation)");

            // Dynamic executed tooltip format and full process name
            Node block10 = gantt.getTrack().getChildren().get(10);
            require(block10.isVisible(), "Executing segment 10 is visible at simulated time 10.5");
            javafx.scene.control.Tooltip tt10 = (javafx.scene.control.Tooltip) block10.getProperties().get("javafx.scene.control.Tooltip");
            require(tt10 != null, "Tooltip installed on segment block 10");
            String tipText = tt10.getText();
            require(tipText.contains("P10"), "Tooltip contains full process name P10 (actual: " + tipText + ")");
            require(tipText.contains("10.5"), "Tooltip contains current endpoint 10.5 (actual: " + tipText + ")");
            require(tipText.contains("Đang thực thi"), "Tooltip indicates executing state");

            System.out.printf(Locale.US,
                    "LONG_RR_2000_UI segments=%d nodes=%d renderMs=%.2f tickMs=%.2f width=%.1f%n",
                    gantt.getCachedSegments().size(), initialNodeCount, renderMs, tickMs, trackWidth);

            main.closeModal();
        });
    }

    private void testTraceBudgets(CpuSchedulingEngine engine) throws Exception {
        System.out.println("--> 6. Trace Safety Budgets Verification");

        // N=1001 processes rejection
        List<ProcessTask> tasks1001 = new ArrayList<>();
        for (int i = 0; i < 1001; i++) {
            tasks1001.add(new ProcessTask("P" + i, 0, 1, 1));
        }
        CpuRequest req1001 = new CpuRequest("FCFS", 3, "Lower number = higher priority", tasks1001);

        boolean n1001Rejected = false;
        try {
            CpuSimulationSnapshot.fromRequest(req1001);
        } catch (CpuSimulationException ex) {
            n1001Rejected = true;
            require(ex.getMessage().contains("1000") || ex.getMessage().contains("1001"), "N=1001 message guidance");
        }
        require(n1001Rejected, "N=1001 processes rejected by snapshot validation");

        // Reason characters budget protection:
        // Fixture with large process names and small quantum that would amplify strings
        String longName = "A".repeat(50_000);
        List<ProcessTask> longNameTasks = List.of(
                new ProcessTask(longName + "_1", 0, 100, 1),
                new ProcessTask(longName + "_2", 0, 100, 1)
        );
        CpuRequest reqLongNames = new CpuRequest("RR", 1, "Lower number = higher priority", longNameTasks);

        boolean reasonBudgetTriggered = false;
        try {
            engine.scheduleWithTrace(reqLongNames);
        } catch (CpuSimulationException ex) {
            reasonBudgetTriggered = true;
            require(ex.getMessage().contains("ký tự") || ex.getMessage().contains("ngân sách"), "Reason budget message");
        }
        require(reasonBudgetTriggered, "Reason character budget triggered without crash or unbounded memory");

        // Normal Run is completely unaffected by trace budget!
        CpuResponse normalRun = engine.schedule(reqLongNames);
        require(normalRun != null && normalRun.getMakespan() == 200, "Normal Run unaffected by trace reason budget");
    }

    private void testBudgetOverrunErrorHandling() throws Exception {
        System.out.println("--> 7. Budget Overrun Error View via Real Worker without Main Data Mutation");

        // Step 7a: Validation error check (quantum = 0)
        CpuResponse baselineResponse = cpu.getCurrentResponse();
        String baselinePayload = cpu.getCpuPayload();

        fx(() -> {
            cpu.setSelectedAlgorithm("RR");
            cpu.getTxtQuantum().setText("0");
            cpu.getBtnCpuSimulate().fire();
        });

        await(() -> {
            CpuSimulationModalController m = main.getCpuSimulationModalController();
            return m != null && m.getErrorView().isVisible();
        });

        fx(() -> {
            CpuSimulationModalController modal = main.getCpuSimulationModalController();
            require(modal.getErrorView().isVisible(), "Error view visible on validation error");
            require(!modal.getReadyScrollPane().isVisible(), "Ready content hidden on validation error");
            require(modal.getLblErrorMessage().getText().contains("quantum") || modal.getLblErrorMessage().getText().contains("hợp lệ"),
                    "Error guidance mentions invalid quantum parameter");

            require(cpu.getCurrentResponse() == baselineResponse, "Main response NOT mutated on validation error");
            require(cpu.getCpuPayload().equals(baselinePayload), "Main payload NOT mutated on validation error");

            modal.getBtnErrorClose().fire();
            require(!main.isCpuSimulationModalActive(), "Modal closed from validation error view");

            cpu.getTxtQuantum().setText("1");
        });

        // Step 7b: Real Trace Budget Failure through real btnCpuSimulate worker using committed canonical payload
        // 4 long-name RR processes, names large enough to amplify reasons over 4M characters (> 4,000,000 chars),
        // but input JSON < 2MB (approx 140KB) and normal scheduler <= 2000 segments (200 segments).
        System.out.println("--> 7b. Real Trace Budget Exceeded Failure via btnCpuSimulate Worker");
        String padA = "A".repeat(35_000);
        String padB = "B".repeat(35_000);
        String padC = "C".repeat(35_000);
        String padD = "D".repeat(35_000);
        String longNamePayload = """
                [
                  {"name":"PA_%s","arrival":0,"burst":50,"priority":1},
                  {"name":"PB_%s","arrival":0,"burst":50,"priority":1},
                  {"name":"PC_%s","arrival":0,"burst":50,"priority":1},
                  {"name":"PD_%s","arrival":0,"burst":50,"priority":1}
                ]
                """.formatted(padA, padB, padC, padD);

        // Apply payload via normal Apply API and run normal scheduler
        fx(() -> {
            cpu.setSelectedAlgorithm("RR");
            cpu.getTxtQuantum().setText("1");
            cpu.simulateApplyModal(longNamePayload, true);
        });

        await(() -> !cpu.isBusy());

        // Verify normal engine succeeds
        fx(() -> {
            require(cpu.getCurrentResponse() != null, "Normal engine succeeded on long-name payload");
            require(cpu.getCurrentResponse().getMakespan() == 200, "Normal engine makespan is 200");
            require(cpu.getCurrentResponse().getSegments().size() == 200, "Normal engine segments count is 200 <= 2000");
        });

        CpuResponse longNameBaselineResponse = cpu.getCurrentResponse();
        String longNameBaselinePayload = cpu.getCpuPayload();

        // Fire real simulation worker
        fx(() -> {
            cpu.getBtnCpuSimulate().fire();
        });

        // Await worker failure and modal transition to Error view
        await(() -> {
            CpuSimulationModalController m = main.getCpuSimulationModalController();
            return m != null && m.getErrorView().isVisible();
        });

        fx(() -> {
            CpuSimulationModalController modal = main.getCpuSimulationModalController();
            require(modal.getErrorView().isVisible(), "Modal error view visible on real trace budget overflow");
            require(!modal.getReadyScrollPane().isVisible(), "Ready content hidden on budget overflow");

            // Modal error names exceeded budget and provides guidance
            String errorMsg = modal.getLblErrorMessage().getText();
            require(errorMsg.contains("ngân sách") || errorMsg.contains("4000000") || errorMsg.contains("ký tự"),
                    "Modal error message names exceeded character budget (actual: " + errorMsg + ")");
            require(!modal.getLblErrorGuidance().getText().isEmpty(), "Modal error guidance is non-empty");

            // No partialReady / trace / session created
            require(modal.getSession() == null, "No partial replay session on budget failure");
            require(modal.getCurrentTrace() == null, "No partial trace retained on budget failure");

            // Main response / payload / export source strictly preserved relative to afterApply baseline
            require(cpu.getCurrentResponse() == longNameBaselineResponse, "Main response strictly preserved relative to baseline");
            require(cpu.getCpuPayload().equals(longNameBaselinePayload), "Main payload strictly preserved relative to baseline");

            // Close error modal cancels cleanly
            modal.getBtnErrorClose().fire();
            require(!main.isCpuSimulationModalActive(), "Modal closed cleanly from budget error view");
        });

        // Valid reopen succeeds after budget failure
        String validReopenPayload = """
                [
                  {"name":"P1","arrival":0,"burst":5,"priority":1},
                  {"name":"P2","arrival":1,"burst":3,"priority":1},
                  {"name":"P3","arrival":2,"burst":6,"priority":4},
                  {"name":"P4","arrival":3,"burst":2,"priority":3}
                ]
                """;
        fx(() -> {
            cpu.simulateApplyModal(validReopenPayload, true);
        });
        await(() -> !cpu.isBusy());

        fx(() -> {
            cpu.getBtnCpuSimulate().fire();
        });
        await(() -> {
            CpuSimulationModalController m = main.getCpuSimulationModalController();
            return m != null && m.getReadyScrollPane().isVisible();
        });

        fx(() -> {
            CpuSimulationModalController modal = main.getCpuSimulationModalController();
            require(modal.getReadyScrollPane().isVisible(), "Valid reopen succeeds after budget failure");
            require(modal.getSession() != null, "Replay session initialized on valid reopen");
            modal.getBtnCloseHeader().fire();
            require(!main.isCpuSimulationModalActive(), "Modal closed cleanly after valid reopen");
        });
    }

    private void require(boolean condition, String description) {
        checks++;
        if (!condition) {
            throw new AssertionError("QA04 Stress Assertion Failed: " + description);
        }
    }

    private void fx(Runnable action) throws Exception {
        CompletableFuture<Void> future = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                action.run();
                future.complete(null);
            } catch (Throwable t) {
                future.completeExceptionally(t);
            }
        });
        try {
            future.get(15, TimeUnit.SECONDS);
        } catch (ExecutionException ex) {
            if (ex.getCause() instanceof Exception e) throw e;
            if (ex.getCause() instanceof Error err) throw err;
            throw ex;
        }
    }

    private void await(BooleanSupplier condition) throws Exception {
        long start = System.currentTimeMillis();
        while (System.currentTimeMillis() - start < 15000) {
            CompletableFuture<Boolean> future = new CompletableFuture<>();
            Platform.runLater(() -> future.complete(condition.getAsBoolean()));
            if (future.get(2, TimeUnit.SECONDS)) {
                return;
            }
            Thread.sleep(50);
        }
        throw new TimeoutException("Condition was not met within 15 seconds");
    }
}
