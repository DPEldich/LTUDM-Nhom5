package com.algorithmstudio;

import com.algorithmstudio.component.GanttChartPane;
import com.algorithmstudio.controller.CpuComparisonModalController;
import com.algorithmstudio.controller.CpuController;
import com.algorithmstudio.controller.MainController;
import com.algorithmstudio.controller.SharedInputModalController;
import com.algorithmstudio.model.CpuAlgorithmMetricEntry;
import com.algorithmstudio.model.CpuComparisonResult;
import com.algorithmstudio.model.CpuRequest;
import com.algorithmstudio.model.CpuResponse;
import com.algorithmstudio.service.cpu.CpuComparisonException;
import com.algorithmstudio.service.cpu.CpuComparisonService;
import com.algorithmstudio.service.cpu.DefaultCpuComparisonService;
import com.algorithmstudio.service.cpu.CpuComparisonSnapshot;
import com.algorithmstudio.util.AppState;
import com.algorithmstudio.util.ThemeManager;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.embed.swing.SwingFXUtils;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

import javax.imageio.ImageIO;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Comprehensive UI and Lifecycle Validation Runner for ADV-02B.
 * Validates:
 * - Compare button exact label, placement, and geometry in CPU sidebar.
 * - Strict deep snapshot capture on FX thread, worker parsing/scheduling off-FX.
 * - Committed payload invariant vs cancelled modal draft.
 * - Validation of ALL configs even when FCFS selected, error view with field label and guidance without stack trace.
 * - Service injection with latches: non-FX worker, immediate loading, repeated click guard.
 * - Meaningful latch cancellation: blocked worker receives InterruptedException on close BEFORE releasing latch.
 * - Main state invariants: main response identity, serialized payload, UI tables, Gantt, and configs untouched.
 * - Default 6-metric validation against owner hand-trace fractions.
 * - Synthetic zero, tie-breaking (1, 1, 3...), rounded-equal distinctions, and clean slate reset.
 * - Large valid metric rendering (up to 32-bit values) without clipping/ellipsis.
 * - Keyboard navigation: Tab / Shift+Tab focus trap across loading/error/ready states, Escape dismissal, Enter suppression.
 * - Responsive cards threshold (899px vertical vs 900px horizontal) and multi-viewport screenshots
 *   across 5 window viewports for both Light and Dark themes (top + bottom).
 */
public final class CpuComparisonUiValidationRunner extends Application {

    private Stage stage;
    private Scene scene;
    private MainController main;
    private CpuController cpu;
    private int checks = 0;

    private static final Path SCREENSHOT_DIR = Paths.get("docs", "ui", "screenshots", "advanced-cpu", "adv02");

    public static void main(String[] args) {
        Application.launch(CpuComparisonUiValidationRunner.class, args);
    }

    @Override
    public void start(Stage stage) {
        this.stage = stage;
        new Thread(() -> {
            try {
                runSuite();
                System.out.println("CPU_COMPARISON_UI_PASS checks=" + checks);
                Platform.runLater(stage::close);
                System.exit(0);
            } catch (Throwable t) {
                t.printStackTrace();
                Platform.runLater(stage::close);
                System.exit(1);
            }
        }, "adv02b-ui-test-thread").start();
    }

    private void runSuite() throws Exception {
        Files.createDirectories(SCREENSHOT_DIR);

        // 1. Initialize Application Shell and navigate to CPU Workspace
        fx(() -> {
            try {
                AppState.getInstance().setCurrentUser(AppState.getInstance().findUser("demo"));
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/main.fxml"));
                scene = new Scene(loader.load(), 1366, 768);
                main = loader.getController();
                ThemeManager.setScene(scene);
                ThemeManager.applyTheme("light");
                stage.setScene(scene);
                stage.setTitle("Algorithm Studio - ADV-02B Validation");
                stage.show();
                main.showView("cpu");
                cpu = (CpuController) main.getController("cpu");
            } catch (Exception ex) {
                throw new RuntimeException(ex);
            }
        });

        awaitCondition(() -> cpu != null && !cpu.isBusy());

        // Suite 1: Action Button Geometry & Layout Invariant
        testActionButtonGeometryAndLayoutInvariant();

        // Suite 2: Strict Snapshot Capture & Invalid Config Validation
        testStrictSnapshotCaptureAndValidation();

        // Suite 3: Worker Threading, Latches & Service Injection
        testWorkerThreadingAndLatches();

        // Suite 4: Owner Hand-Trace Mathematical Proof (All 6 Algorithms)
        testOwnerHandTraceMetricsAndRanking();

        // Suite 5: Synthetic Zero, Ties, Rounded-Equal, Clean Slate & Large Metrics
        testSyntheticZeroTiesAndRoundedEqual();

        // Suite 6: Focus Management & Keyboard Navigation (Tab, Shift+Tab, Escape, Enter)
        testFocusManagementAndKeyboardCycle();

        // Suite 7: Responsive Layout Boundary & Multi-Viewport Settled Screenshots
        testResponsiveLayoutAndScreenshots();
    }

    // =============================================================================================
    // Suite 1: Action Button Geometry & Layout Invariant
    // =============================================================================================
    private void testActionButtonGeometryAndLayoutInvariant() throws Exception {
        System.out.println("--> Running Suite 1: Action Button Geometry & Layout Invariant");

        fx(() -> {
            Button btnCompare = cpu.getBtnCpuCompare();
            require(btnCompare != null, "Compare button exists in CPU view");
            require("Compare Algorithms".equals(btnCompare.getText()), "Exact label is 'Compare Algorithms'");
            require(btnCompare.getMaxWidth() == Double.POSITIVE_INFINITY || btnCompare.getMaxWidth() == Double.MAX_VALUE,
                    "Compare button is full-width (maxWidth = Infinity)");

            // Placement: under 'Chạy lập lịch' and above 'Khôi phục mặc định'
            VBox parent = (VBox) btnCompare.getParent();
            require(parent != null, "Compare button parent is VBox");
            require(parent.getSpacing() == 8.0, "Actions VBox spacing is exactly 8.0px");

            int idxRun = parent.getChildren().indexOf(cpu.getBtnCpuRun());
            int idxCompare = parent.getChildren().indexOf(btnCompare);
            int idxReset = parent.getChildren().indexOf(cpu.getBtnCpuReset());

            require(idxRun >= 0 && idxCompare == idxRun + 1 && idxReset == idxCompare + 1,
                    "Compare button is positioned directly under Chạy lập lịch and above Khôi phục mặc định");

            // Verify 6 algorithm selector geometry remains intact (2 rows x 3 cols, 36px height, 8px gaps)
            GridPane grid = cpu.getGridCpuAlgorithms();
            require(grid != null, "Algorithm selector grid exists");
            require(grid.getHgap() == 8.0 && grid.getVgap() == 8.0, "Grid hgap and vgap are 8.0px");

            for (ToggleButton btn : List.of(cpu.getBtnAlgFcfs(), cpu.getBtnAlgSjf(), cpu.getBtnAlgPriority(),
                    cpu.getBtnAlgRr(), cpu.getBtnAlgSrtf(), cpu.getBtnAlgMlfq())) {
                require(btn != null, "Algorithm button exists");
                require(btn.getMaxWidth() == Double.POSITIVE_INFINITY || btn.getMaxWidth() == Double.MAX_VALUE,
                        "Button has percent width / max width");
            }
        });
    }

    // =============================================================================================
    // Suite 2: Strict Snapshot Capture & Invalid Config Validation
    // =============================================================================================
    private void testStrictSnapshotCaptureAndValidation() throws Exception {
        System.out.println("--> Running Suite 2: Strict Snapshot Capture & Invalid Config Validation");

        // 2A: Committed payload vs cancelled modal draft invariant
        fx(() -> {
            String initialCommittedPayload = cpu.getCpuPayload();
            cpu.openAdvancedInput();
            SharedInputModalController inputModal = main.getSharedInputModalController();
            require(inputModal != null, "SharedInputModalController loaded");

            // Edit draft in modal text area
            inputModal.setEditorText("[{\"name\":\"P_DRAFT\",\"arrival\":99,\"burst\":99,\"priority\":99}]");

            // Dismiss modal via Cancel button (draft discarded)
            Button btnCancel = (Button) scene.lookup("#btnCancel");
            if (btnCancel != null) {
                btnCancel.fire();
            } else {
                main.closeModal();
            }

            require(!main.isCpuComparisonModalActive(), "Modal closed");
            require(initialCommittedPayload.equals(cpu.getCpuPayload()), "Committed cpuPayload strictly preserved after cancelled draft");
        });

        // 2B: Validate ALL configs even when FCFS selected (RR quantum, Priority mode, MLFQ Q0, Q1, Q2, Boost)
        String[][] invalidConfigs = new String[][]{
                {"quantum", "-5", "Quantum (Round Robin)"},
                {"priorityMode", "Invalid Priority Direction", "Chế độ ưu tiên (Priority)"},
                {"mlfqQ0", "-2", "Quantum Q0 (MLFQ)"},
                {"mlfqQ1", "0", "Quantum Q1 (MLFQ)"},
                {"mlfqQ2", "-8", "Quantum Q2 (MLFQ)"},
                {"mlfqBoost", "0", "Chu kỳ Boost (MLFQ)"}
        };

        for (String[] tc : invalidConfigs) {
            String field = tc[0];
            String badVal = tc[1];
            String humanLabel = tc[2];

            fx(() -> {
                cpu.setSelectedAlgorithm("FCFS"); // Always FCFS selected!

                // Reset all to valid first
                cpu.getTxtQuantum().setText("3");
                cpu.getCmbPriorityMode().setValue("Lower number = higher priority");
                cpu.getTxtMlfqQ0().setText("2");
                cpu.getTxtMlfqQ1().setText("4");
                cpu.getTxtMlfqQ2().setText("8");
                cpu.getTxtMlfqBoost().setText("20");

                // Inject specific invalid config
                switch (field) {
                    case "quantum" -> cpu.getTxtQuantum().setText(badVal);
                    case "priorityMode" -> cpu.getCmbPriorityMode().setValue(badVal);
                    case "mlfqQ0" -> cpu.getTxtMlfqQ0().setText(badVal);
                    case "mlfqQ1" -> cpu.getTxtMlfqQ1().setText(badVal);
                    case "mlfqQ2" -> cpu.getTxtMlfqQ2().setText(badVal);
                    case "mlfqBoost" -> cpu.getTxtMlfqBoost().setText(badVal);
                }

                cpu.getBtnCpuCompare().fire();
            });

            awaitCondition(() -> {
                CpuComparisonModalController modal = main.getCpuComparisonModalController();
                return modal != null && modal.getErrorView().isVisible();
            });

            fx(() -> {
                CpuComparisonModalController modal = main.getCpuComparisonModalController();
                require(modal.getErrorView().isVisible(), "Error view visible for invalid " + field);
                require(!modal.getReadyScrollPane().isVisible(), "Ready view hidden on error for " + field);
                require(!modal.getLoadingView().isVisible(), "Loading view hidden on error for " + field);

                String title = modal.getLblErrorTitle().getText();
                require(title.contains(humanLabel), "Error title identifies field: " + title);
                require(modal.getLblErrorGuidance().getText().contains(humanLabel), "Guidance directs editing parameter");

                // Verify message does NOT contain raw Java stack traces
                String msg = modal.getLblErrorMessage().getText();
                require(!msg.contains("at com.algorithmstudio") && !msg.contains("Exception"), "No stack trace shown in error message: " + msg);

                // Close error modal
                modal.getBtnErrorClose().fire();
                require(!main.isCpuComparisonModalActive(), "Modal closed via error close button");
            });
        }

        // Restore valid defaults and select RR
        fx(() -> {
            cpu.getTxtQuantum().setText("3");
            cpu.getCmbPriorityMode().setValue("Lower number = higher priority");
            cpu.getTxtMlfqQ0().setText("2");
            cpu.getTxtMlfqQ1().setText("4");
            cpu.getTxtMlfqQ2().setText("8");
            cpu.getTxtMlfqBoost().setText("20");
            cpu.setSelectedAlgorithm("RR");
        });
    }

    // =============================================================================================
    // Suite 3: Worker Threading, Latches & Service Injection
    // =============================================================================================
    private void testWorkerThreadingAndLatches() throws Exception {
        System.out.println("--> Running Suite 3: Worker Threading, Latches & Service Injection");

        // Capture initial main screen state
        AtomicReference<CpuResponse> initialResponse = new AtomicReference<>();
        AtomicReference<String> initialPayload = new AtomicReference<>();
        AtomicReference<String> initialAlg = new AtomicReference<>();

        fx(() -> {
            initialResponse.set(cpu.getCurrentResponse());
            initialAlg.set(cpu.getSelectedAlgorithm());
            initialPayload.set(cpu.getCpuPayload());
        });

        // 3A: Prove worker is NOT FX Application Thread and loading overlay opens immediately
        CountDownLatch workerStartedLatch = new CountDownLatch(1);
        CountDownLatch workerProceedLatch = new CountDownLatch(1);
        AtomicBoolean workerIsFxThread = new AtomicBoolean(true);

        CpuComparisonService.AlgorithmScheduler blockingScheduler = req -> {
            workerIsFxThread.set(Platform.isFxApplicationThread());
            workerStartedLatch.countDown();
            workerProceedLatch.await(5, TimeUnit.SECONDS);
            return new com.algorithmstudio.service.cpu.CpuSchedulingEngine().schedule(req);
        };

        fx(() -> {
            cpu.setComparisonServiceForTesting(new DefaultCpuComparisonService(blockingScheduler));
            cpu.getBtnCpuCompare().fire();
        });

        // Immediate loading overlay assertion
        fx(() -> {
            CpuComparisonModalController modal = main.getCpuComparisonModalController();
            require(modal != null, "Comparison modal created");
            require(modal.getLoadingView().isVisible(), "Modal opened immediately in LOADING state");
            require(!modal.getReadyScrollPane().isVisible(), "Ready view is not visible yet");
        });

        // Wait for worker to enter execution
        require(workerStartedLatch.await(3, TimeUnit.SECONDS), "Worker started execution");
        require(!workerIsFxThread.get(), "Worker executed strictly OUTSIDE JavaFX Application Thread");

        // 3B: Repeated click guarded while comparison in flight
        fx(() -> {
            long genBefore = cpu.getComparisonGeneration();
            cpu.getBtnCpuCompare().fire(); // repeated click
            long genAfter = cpu.getComparisonGeneration();
            require(genBefore == genAfter, "Repeated click guarded: no duplicate task launched while active");
        });

        // Allow worker to finish
        workerProceedLatch.countDown();

        // Wait for ready state
        awaitCondition(() -> {
            CpuComparisonModalController modal = main.getCpuComparisonModalController();
            return modal != null && modal.getReadyScrollPane().isVisible();
        });

        fx(() -> {
            CpuComparisonModalController modal = main.getCpuComparisonModalController();
            require(modal.getReadyScrollPane().isVisible(), "Modal transitioned to READY state after worker completion");
            require(!modal.getLoadingView().isVisible(), "Loading view is hidden after completion");

            // Close modal
            modal.getBtnModalClose().fire();
            require(!main.isCpuComparisonModalActive(), "Modal closed");
        });

        // 3C: Meaningful latch cancellation: blocked worker receives InterruptedException on close BEFORE releasing latch
        CountDownLatch workerBlockedStarted = new CountDownLatch(1);
        CountDownLatch workerNeverReleased = new CountDownLatch(1);
        AtomicBoolean workerReceivedInterruptedException = new AtomicBoolean(false);

        CpuComparisonService.AlgorithmScheduler blockedScheduler = req -> {
            workerBlockedStarted.countDown();
            try {
                workerNeverReleased.await();
            } catch (InterruptedException ex) {
                workerReceivedInterruptedException.set(true);
                throw ex;
            }
            return new com.algorithmstudio.service.cpu.CpuSchedulingEngine().schedule(req);
        };

        fx(() -> {
            cpu.setComparisonServiceForTesting(new DefaultCpuComparisonService(blockedScheduler));
            cpu.getBtnCpuCompare().fire();
        });

        require(workerBlockedStarted.await(3, TimeUnit.SECONDS), "Worker started execution and entered blocked wait");

        long genBefore = cpu.getComparisonGeneration();
        Future<?> taskBefore = cpu.getActiveComparisonTask();
        require(taskBefore != null && !taskBefore.isDone(), "Worker task is active and incomplete");

        fx(() -> {
            // Close modal via MainController.closeModal()
            main.closeModal();
            require(!main.isCpuComparisonModalActive(), "Modal overlay closed");
        });

        // Blocked scheduler MUST receive InterruptedException on close BEFORE releasing latch
        long deadline = System.currentTimeMillis() + 3000;
        while (System.currentTimeMillis() < deadline && !workerReceivedInterruptedException.get()) {
            Thread.sleep(20);
        }

        require(workerReceivedInterruptedException.get(), "Blocked scheduler received InterruptedException on close BEFORE releasing latch");
        require(workerNeverReleased.getCount() == 1, "workerNeverReleased latch was NEVER released manually");

        fx(() -> {
            require(cpu.getComparisonGeneration() > genBefore, "Comparison generation advanced on cancellation");
            require(taskBefore.isCancelled(), "Future.cancel(true) was invoked on active task");
        });

        // Reopen with valid comparison service and assert it completes cleanly without old blocking task
        fx(() -> {
            cpu.setComparisonServiceForTesting(new DefaultCpuComparisonService());
            cpu.getBtnCpuCompare().fire();
        });

        awaitCondition(() -> {
            CpuComparisonModalController modal = main.getCpuComparisonModalController();
            return modal != null && modal.getReadyScrollPane().isVisible();
        });

        fx(() -> {
            CpuComparisonModalController modal = main.getCpuComparisonModalController();
            require(modal.getReadyScrollPane().isVisible(), "Reopening completes cleanly in READY state with new snapshot");
            modal.getBtnModalClose().fire();
        });

        // 3D: Main screen state invariant check
        fx(() -> {
            require(cpu.getCurrentResponse() == initialResponse.get(), "Main currentResponse identity strictly UNCHANGED");
            require(cpu.getSelectedAlgorithm().equals(initialAlg.get()), "Main selected algorithm strictly UNCHANGED");
            require(cpu.getCpuPayload().equals(initialPayload.get()), "Main cpuPayload strictly UNCHANGED");
        });
    }

    // =============================================================================================
    // Suite 4: Owner Hand-Trace Mathematical Proof (All 6 Algorithms)
    // =============================================================================================
    private void testOwnerHandTraceMetricsAndRanking() throws Exception {
        System.out.println("--> Running Suite 4: Owner Hand-Trace Mathematical Proof");

        // Reset to default dataset and execute comparison
        fx(() -> {
            cpu.triggerReset();
        });
        awaitCondition(() -> !cpu.isBusy());

        fx(() -> {
            cpu.getBtnCpuCompare().fire();
        });

        awaitCondition(() -> {
            CpuComparisonModalController modal = main.getCpuComparisonModalController();
            return modal != null && modal.getReadyScrollPane().isVisible();
        });

        fx(() -> {
            CpuComparisonModalController modal = main.getCpuComparisonModalController();
            CpuComparisonResult result = modal.getCurrentResult();
            require(result != null, "Comparison result is populated");

            List<CpuAlgorithmMetricEntry> chartEntries = result.getChartEntries();
            require(chartEntries.size() == 6, "Exactly 6 chart entries");

            // Verify fixed 6-card row order: FCFS, SJF, Priority, RR, SRTF, MLFQ
            require("FCFS".equals(chartEntries.get(0).getAlgorithm()), "Chart 0 is FCFS");
            require("SJF".equals(chartEntries.get(1).getAlgorithm()), "Chart 1 is SJF");
            require("Priority".equals(chartEntries.get(2).getAlgorithm()), "Chart 2 is Priority");
            require("RR".equals(chartEntries.get(3).getAlgorithm()), "Chart 3 is RR");
            require("SRTF".equals(chartEntries.get(4).getAlgorithm()), "Chart 4 is SRTF");
            require("MLFQ".equals(chartEntries.get(5).getAlgorithm()), "Chart 5 is MLFQ");

            // Verify exact owner hand-trace fractions:
            // FCFS: 46/6, 71/6, 46/6
            assertClose(chartEntries.get(0).getAvgWait(), 46.0 / 6.0, "FCFS Avg WT == 46/6");
            assertClose(chartEntries.get(0).getAvgTurnaround(), 71.0 / 6.0, "FCFS Avg TAT == 71/6");
            assertClose(chartEntries.get(0).getAvgResponse(), 46.0 / 6.0, "FCFS Avg RT == 46/6");

            // SJF: 38/6, 63/6, 38/6
            assertClose(chartEntries.get(1).getAvgWait(), 38.0 / 6.0, "SJF Avg WT == 38/6");
            assertClose(chartEntries.get(1).getAvgTurnaround(), 63.0 / 6.0, "SJF Avg TAT == 63/6");
            assertClose(chartEntries.get(1).getAvgResponse(), 38.0 / 6.0, "SJF Avg RT == 38/6");

            // Priority: 45/6, 70/6, 45/6
            assertClose(chartEntries.get(2).getAvgWait(), 45.0 / 6.0, "Priority Avg WT == 45/6");
            assertClose(chartEntries.get(2).getAvgTurnaround(), 70.0 / 6.0, "Priority Avg TAT == 70/6");
            assertClose(chartEntries.get(2).getAvgResponse(), 45.0 / 6.0, "Priority Avg RT == 45/6");

            // RR: 58/6, 83/6, 30/6
            assertClose(chartEntries.get(3).getAvgWait(), 58.0 / 6.0, "RR Avg WT == 58/6");
            assertClose(chartEntries.get(3).getAvgTurnaround(), 83.0 / 6.0, "RR Avg TAT == 83/6");
            assertClose(chartEntries.get(3).getAvgResponse(), 30.0 / 6.0, "RR Avg RT == 30/6");

            // SRTF: 36/6, 61/6, 31/6
            assertClose(chartEntries.get(4).getAvgWait(), 36.0 / 6.0, "SRTF Avg WT == 36/6");
            assertClose(chartEntries.get(4).getAvgTurnaround(), 61.0 / 6.0, "SRTF Avg TAT == 61/6");
            assertClose(chartEntries.get(4).getAvgResponse(), 31.0 / 6.0, "SRTF Avg RT == 31/6");

            // MLFQ: 64/6, 89/6, 13/6
            assertClose(chartEntries.get(5).getAvgWait(), 64.0 / 6.0, "MLFQ Avg WT == 64/6");
            assertClose(chartEntries.get(5).getAvgTurnaround(), 89.0 / 6.0, "MLFQ Avg TAT == 89/6");
            assertClose(chartEntries.get(5).getAvgResponse(), 13.0 / 6.0, "MLFQ Avg RT == 13/6");

            // Best Badges
            require(chartEntries.get(4).isBestWait(), "SRTF holds Best WT badge");
            require(chartEntries.get(4).isBestTurnaround(), "SRTF holds Best TAT badge");
            require(!chartEntries.get(0).isBestWait(), "FCFS does not hold Best WT");

            // Ranked Table: Competition Rank Order
            List<CpuAlgorithmMetricEntry> ranked = result.getRankedEntries();
            require("SRTF".equals(ranked.get(0).getAlgorithm()) && ranked.get(0).getRank() == 1, "Rank 1 is SRTF");
            require("SJF".equals(ranked.get(1).getAlgorithm()) && ranked.get(1).getRank() == 2, "Rank 2 is SJF");
            require("Priority".equals(ranked.get(2).getAlgorithm()) && ranked.get(2).getRank() == 3, "Rank 3 is Priority");
            require("FCFS".equals(ranked.get(3).getAlgorithm()) && ranked.get(3).getRank() == 4, "Rank 4 is FCFS");
            require("RR".equals(ranked.get(4).getAlgorithm()) && ranked.get(4).getRank() == 5, "Rank 5 is RR");
            require("MLFQ".equals(ranked.get(5).getAlgorithm()) && ranked.get(5).getRank() == 6, "Rank 6 is MLFQ");

            // Close modal
            modal.getBtnModalClose().fire();
        });
    }

    // =============================================================================================
    // Suite 5: Synthetic Zero, Ties, Rounded-Equal, Clean Slate & Large Metrics
    // =============================================================================================
    private void testSyntheticZeroTiesAndRoundedEqual() throws Exception {
        System.out.println("--> Running Suite 5: Synthetic Zero, Ties, Rounded-Equal, Clean Slate & Large Metrics");

        fx(() -> {
            CpuComparisonModalController modal = main.openCpuComparisonModal(cpu.getBtnCpuCompare());

            // 5A: Synthetic all-zero workload
            CpuComparisonSnapshot dummySnap = CpuComparisonSnapshot.captureFromCanonicalJson("""
                    [
                      {"name":"P1","arrival":0,"burst":1,"priority":1},
                      {"name":"P2","arrival":0,"burst":1,"priority":1},
                      {"name":"P3","arrival":0,"burst":1,"priority":1},
                      {"name":"P4","arrival":0,"burst":1,"priority":1}
                    ]""");

            CpuComparisonResult zeroResult = createSyntheticResult(dummySnap,
                    new double[]{0.0, 0.0, 0.0, 0.0, 0.0, 0.0},
                    new double[]{0.0, 0.0, 0.0, 0.0, 0.0, 0.0},
                    new double[]{0.0, 0.0, 0.0, 0.0, 0.0, 0.0});

            modal.setReadyState(dummySnap, zeroResult);

            require(modal.getReadyScrollPane().isVisible(), "Synthetic zero rendered");
            require(modal.getTableComparison().getItems().size() == 6, "6 rows in zero table");
            for (CpuAlgorithmMetricEntry e : modal.getTableComparison().getItems()) {
                require(e.getRank() == 1, "All algorithms rank 1 on zero workload");
                require(e.isBestWait() && e.isBestTurnaround(), "All receive best badges on zero");
            }

            // 5B: Synthetic Competition Ties (1, 1, 3...)
            CpuComparisonResult tiedResult = createSyntheticResult(dummySnap,
                    new double[]{4.0, 4.0, 5.0, 6.0, 7.0, 8.0},
                    new double[]{8.0, 8.0, 9.0, 10.0, 11.0, 12.0},
                    new double[]{4.0, 4.0, 5.0, 4.0, 3.0, 2.0});

            modal.setReadyState(dummySnap, tiedResult);

            require(tiedResult.getRankedEntries().get(0).getRank() == 1, "First entry rank 1");
            require(tiedResult.getRankedEntries().get(1).getRank() == 1, "Second entry rank 1");
            require(tiedResult.getRankedEntries().get(2).getRank() == 3, "Third entry rank 3 (skips 2 per competition ranking)");

            // 5C: Rounded-equal distinction (5.123 vs 5.124)
            CpuComparisonResult roundedResult = createSyntheticResult(dummySnap,
                    new double[]{5.123, 5.124, 6.0, 7.0, 8.0, 9.0},
                    new double[]{8.0, 8.0, 9.0, 10.0, 11.0, 12.0},
                    new double[]{5.123, 5.124, 6.0, 4.0, 3.0, 2.0});

            modal.setReadyState(dummySnap, roundedResult);

            require(roundedResult.getRankedEntries().get(0).getRank() == 1, "5.123 ranks #1");
            require(roundedResult.getRankedEntries().get(1).getRank() == 2, "5.124 ranks #2 despite both formatting to 5.12");

            // 5D: Clean slate reset assertion
            modal.setLoadingState();
            require(modal.getCurrentSnapshot() == null, "currentSnapshot cleanly reset to null");
            require(modal.getCurrentResult() == null, "currentResult cleanly reset to null");
            require(modal.getTableComparison().getItems().isEmpty(), "tableComparison items cleanly emptied");
            require(modal.getRowsWaitContainer().getChildren().isEmpty(), "rowsWaitContainer cleanly emptied");
            require(modal.getRowsTurnaroundContainer().getChildren().isEmpty(), "rowsTurnaroundContainer cleanly emptied");
            require("6 thuật toán • Cùng bộ dữ liệu".equals(modal.getLblModalSubtitle().getText()), "loading subtitle has user-facing placeholder");
            require(!modal.getLblModalSubtitle().getText().contains("N tiến trình"), "no literal 'N tiến trình' placeholder");

            // 5E: Large valid metric rendering (up to 32-bit float ranges)
            CpuComparisonResult largeResult = createSyntheticResult(dummySnap,
                    new double[]{1234567.89, 9876543.21, 500000.00, 250000.00, 100000.00, 50000.00},
                    new double[]{2345678.90, 8765432.10, 600000.00, 350000.00, 150000.00, 60000.00},
                    new double[]{1234567.89, 9876543.21, 500000.00, 250000.00, 100000.00, 50000.00});

            modal.setReadyState(dummySnap, largeResult);
            require("6 thuật toán • 4 tiến trình • Cùng bộ dữ liệu".equals(modal.getLblModalSubtitle().getText()), "ready state displays accurate process count in subtitle");
            require(modal.getRowsWaitContainer().getChildren().size() == 6, "6 large metric rows rendered");

            // Check that row values have 104px pref width and format with 2 decimals
            HBox firstRow = (HBox) modal.getRowsWaitContainer().getChildren().get(0);
            Label valLbl = (Label) firstRow.getChildren().get(2);
            require("1234567.89".equals(valLbl.getText()), "Large value formatted correctly: " + valLbl.getText());
            require(valLbl.getPrefWidth() == 104.0, "Value label has sufficient 104.0px numeric column width");

            // Capture screenshot of large metric rendering
            scene.getRoot().applyCss();
            scene.getRoot().layout();
            var snap = scene.snapshot(null);
            File out = SCREENSHOT_DIR.resolve("adv02_large_metric.png").toFile();
            try {
                ImageIO.write(SwingFXUtils.fromFXImage(snap, null), "png", out);
                require(out.exists() && out.length() > 0, "Large metric screenshot saved");
            } catch (Exception e) {
                throw new RuntimeException(e);
            }

            modal.getBtnModalClose().fire();
        });
        awaitCondition(() -> !main.isCpuComparisonModalActive());

        // 5F: 4 positive IntMAX MLFQ values + FlowPane wrapping verification at small viewport
        fx(() -> {
            stage.setWidth(940);
            stage.setHeight(640);
            cpu.triggerReset();
            cpu.getTxtMlfqQ0().setText("2147483647");
            cpu.getTxtMlfqQ1().setText("2147483647");
            cpu.getTxtMlfqQ2().setText("2147483647");
            cpu.getTxtMlfqBoost().setText("2147483647");
            cpu.getTxtQuantum().setText("2147483647");
            cpu.getBtnCpuCompare().fire();
        });
        awaitCondition(() -> {
            var m = main.getCpuComparisonModalController();
            return m != null && m.getReadyScrollPane().isVisible();
        });
        fx(() -> {
            scene.getRoot().applyCss();
            scene.getRoot().layout();
            var m = main.getCpuComparisonModalController();
            require(m.getConfigChipsBox() != null, "configChipsBox is bound");
            require(m.getConfigChipsBox() instanceof FlowPane, "configChipsBox is a FlowPane");
            FlowPane fp = m.getConfigChipsBox();
            require(fp.getHgap() == 8.0 && fp.getVgap() == 6.0, "FlowPane gap styling preserved");

            Label mlfqChip = m.getChipMlfqConfig();
            require(mlfqChip.isWrapText(), "MLFQ chip has wrapText enabled");
            String mlfqText = mlfqChip.getText();
            require("MLFQ: Q0=2147483647, Q1=2147483647, Q2=2147483647 • Boost=2147483647".equals(mlfqText),
                    "MLFQ chip displays all 4 complete 2147483647 values: " + mlfqText);
            require(!mlfqText.contains("ms") && !mlfqText.contains("tick"), "No ms units in MLFQ chip text");

            Label rrChip = m.getChipRrQuantum();
            require("RR: q=2147483647".equals(rrChip.getText()), "RR chip displays full max quantum");
            require(!rrChip.getText().contains("ms") && !rrChip.getText().contains("tick"), "No ms units in RR chip");

            Label priorityChip = m.getChipPriorityMode();
            require(!priorityChip.getText().contains("ms") && !priorityChip.getText().contains("tick"), "No ms units in Priority chip");

            // Header icon check (uses icon-primary and is visible)
            require(m.getIconModalHead() != null, "Header icon container exists");
            require(!m.getIconModalHead().getChildren().isEmpty(), "Header icon has graphic");
            require(m.getIconModalHead().getChildren().get(0).getStyleClass().contains("icon-primary"), "Header icon uses icon-primary");

            // Capture screenshot showing complete 2147483647 values in FlowPane at small viewport
            var snap = scene.snapshot(null);
            File out = SCREENSHOT_DIR.resolve("adv02_mlfq_intmax_flowpane.png").toFile();
            try {
                ImageIO.write(SwingFXUtils.fromFXImage(snap, null), "png", out);
                require(out.exists() && out.length() > 0, "MLFQ IntMAX FlowPane screenshot saved");
            } catch (Exception e) {
                throw new RuntimeException(e);
            }

            m.getBtnModalClose().fire();
            cpu.triggerReset();
        });
        awaitCondition(() -> !main.isCpuComparisonModalActive());
    }

    private CpuComparisonResult createSyntheticResult(CpuComparisonSnapshot snapshot, double[] wts, double[] tats, double[] rts) {
        List<CpuResponse> list = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            String alg = CpuComparisonSnapshot.STABLE_ALGORITHMS.get(i);
            list.add(new CpuResponse(alg, 3, null, null, wts[i], tats[i] + 2.0, 1.0, 10, tats[i], rts[i]));
        }
        return CpuComparisonResult.build(snapshot, list);
    }

    // =============================================================================================
    // Suite 6: Focus Management & Keyboard Navigation (Tab, Shift+Tab, Escape, Enter)
    // =============================================================================================
    private void testFocusManagementAndKeyboardCycle() throws Exception {
        System.out.println("--> Running Suite 6: Focus Management & Keyboard Navigation");

        fx(() -> {
            cpu.getBtnCpuCompare().fire();
        });

        awaitCondition(() -> {
            CpuComparisonModalController modal = main.getCpuComparisonModalController();
            return modal != null && modal.getReadyScrollPane().isVisible();
        });

        fx(() -> {
            CpuComparisonModalController modal = main.getCpuComparisonModalController();
            VBox root = modal.getModalRoot();

            // 6A: Initial focus starts inside popup
            Node initialFocus = scene.getFocusOwner();
            require(initialFocus != null && isDescendant(initialFocus, root), "Initial focus is inside modal popup");

            // 6B: Focus cycling in LOADING state (Header Close + Footer Close)
            modal.setLoadingState();
            List<Node> loadingFocusable = modal.getFocusableControls();
            require(loadingFocusable.size() == 2, "Loading state has exactly 2 focusable controls (Header X and Footer Đóng)");
            require(loadingFocusable.contains(modal.getBtnCloseHeader()) && loadingFocusable.contains(modal.getBtnModalClose()),
                    "Loading focus list contains both Header X and Footer Đóng");

            modal.getBtnCloseHeader().requestFocus();
            KeyEvent tabEvent = new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.TAB, false, false, false, false);
            modal.getModalRoot().fireEvent(tabEvent);
            require(scene.getFocusOwner() == modal.getBtnModalClose(), "Tab in loading state moved focus to Footer Đóng");

            modal.getModalRoot().fireEvent(tabEvent);
            require(scene.getFocusOwner() == modal.getBtnCloseHeader(), "Tab wrapped around back to Header X");

            KeyEvent shiftTabEvent = new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.TAB, true, false, false, false);
            modal.getModalRoot().fireEvent(shiftTabEvent);
            require(scene.getFocusOwner() == modal.getBtnModalClose(), "Shift+Tab wrapped backward to Footer Đóng");

            // 6C: Focus cycling in ERROR state (Header Close, Error Close, Footer Close)
            modal.setErrorState(new CpuComparisonException("Lỗi tham số thử nghiệm", "quantum"));
            List<Node> errorFocusable = modal.getFocusableControls();
            require(errorFocusable.size() == 3, "Error state has 3 focusable controls");
            require(errorFocusable.contains(modal.getBtnCloseHeader()) &&
                    errorFocusable.contains(modal.getBtnErrorClose()) &&
                    errorFocusable.contains(modal.getBtnModalClose()), "Error focus list contains all 3 controls");

            modal.getBtnCloseHeader().requestFocus();
            modal.getModalRoot().fireEvent(tabEvent);
            require(scene.getFocusOwner() == modal.getBtnErrorClose(), "Tab moved to Error Close");
            modal.getModalRoot().fireEvent(tabEvent);
            require(scene.getFocusOwner() == modal.getBtnModalClose(), "Tab moved to Footer Đóng");
            modal.getModalRoot().fireEvent(tabEvent);
            require(scene.getFocusOwner() == modal.getBtnCloseHeader(), "Tab wrapped back to Header X");

            // 6D: Focus cycling in READY state (Header Close, TableView, Footer Close)
            modal.getReadyScrollPane().setVisible(true);
            modal.getReadyScrollPane().setManaged(true);
            modal.getErrorView().setVisible(false);
            modal.getErrorView().setManaged(false);

            List<Node> readyFocusable = modal.getFocusableControls();
            require(readyFocusable.contains(modal.getBtnCloseHeader()) &&
                    readyFocusable.contains(modal.getTableComparison()) &&
                    readyFocusable.contains(modal.getBtnModalClose()), "Ready focus list contains Header X, Table, and Footer Đóng");

            modal.getBtnCloseHeader().requestFocus();
            modal.getModalRoot().fireEvent(tabEvent);
            require(scene.getFocusOwner() == modal.getTableComparison(), "Tab moved to TableComparison");
            modal.getModalRoot().fireEvent(tabEvent);
            require(scene.getFocusOwner() == modal.getBtnModalClose(), "Tab moved to Footer Đóng");
            modal.getModalRoot().fireEvent(tabEvent);
            require(scene.getFocusOwner() == modal.getBtnCloseHeader(), "Tab wrapped to Header X");

            // 6E: Enter key does not trigger main run (default button suspended)
            long runVersionBefore = cpu.getExecutionVersion();
            KeyEvent enterEvent = new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false);
            scene.getRoot().fireEvent(enterEvent);
            long runVersionAfter = cpu.getExecutionVersion();
            require(runVersionBefore == runVersionAfter, "Enter key did NOT trigger main CPU execution");

            // 6F: Escape closes modal and restores focus to btnCpuCompare
            KeyEvent escapeEvent = new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE, false, false, false, false);
            modal.getModalRoot().fireEvent(escapeEvent);
        });

        // Verify closed and focus restored
        awaitCondition(() -> !main.isCpuComparisonModalActive());

        fx(() -> {
            require(!main.isCpuComparisonModalActive(), "Modal closed via Escape key");
            require(scene.getFocusOwner() == cpu.getBtnCpuCompare(), "Focus restored to Compare Algorithms button");
        });
    }

    // =============================================================================================
    // Suite 7: Responsive Layout Boundary & Multi-Viewport Settled Screenshots
    // =============================================================================================
    private void testResponsiveLayoutAndScreenshots() throws Exception {
        System.out.println("--> Running Suite 7: Responsive Layout Boundary & Multi-Viewport Screenshots");

        // 7A: Real Geometry Checks: 1100x720 window and Dynamic Boundary Crossing near 900px
        fx(() -> {
            stage.setWidth(1100);
            stage.setHeight(720);
            ThemeManager.applyTheme("light");
            cpu.triggerReset();
        });
        awaitCondition(() -> !cpu.isBusy());
        fx(() -> cpu.getBtnCpuCompare().fire());
        awaitCondition(() -> {
            var m = main.getCpuComparisonModalController();
            return m != null && m.getReadyScrollPane().isVisible();
        });
        Thread.sleep(150);
        fx(() -> {
            scene.getRoot().applyCss();
            scene.getRoot().layout();
            var m = main.getCpuComparisonModalController();
            VBox cardWT = m.getCardAvgWait();
            VBox cardTAT = m.getCardAvgTurnaround();
            double available = cardWT.getParent().getLayoutBounds().getWidth();
            require(available < 900.0, "Real 1100x720 window exercises inner body width < 900: " + available);
            require(cardTAT.getLayoutY() > cardWT.getLayoutY(), "Real 1100x720 window stacks cards vertically: y1=" + cardWT.getLayoutY() + ", y2=" + cardTAT.getLayoutY());

            m.getBtnModalClose().fire();
        });
        awaitCondition(() -> !main.isCpuComparisonModalActive());

        // Dynamic boundary crossing test without manual layout method overrides:
        // Window 1270x720: targetWidth = 940 -> inner width = 888.0 < 900 -> vertical stacked
        // Resized to 1320x720: targetWidth = 976.8 -> inner width = 924.8 >= 900 -> horizontal side-by-side
        fx(() -> {
            stage.setWidth(1270);
            stage.setHeight(720);
            cpu.triggerReset();
        });
        awaitCondition(() -> !cpu.isBusy());
        fx(() -> cpu.getBtnCpuCompare().fire());
        awaitCondition(() -> {
            var m = main.getCpuComparisonModalController();
            return m != null && m.getReadyScrollPane().isVisible();
        });
        Thread.sleep(150);
        fx(() -> {
            scene.getRoot().applyCss();
            scene.getRoot().layout();
            var m = main.getCpuComparisonModalController();
            VBox cardWT = m.getCardAvgWait();
            VBox cardTAT = m.getCardAvgTurnaround();
            double belowWidth = cardWT.getParent().getLayoutBounds().getWidth();
            require(belowWidth < 900.0, "Window 1270px yields actual inner width < 900: " + belowWidth);
            require(cardTAT.getLayoutY() > cardWT.getLayoutY(), "Cards stacked vertically below 900 boundary");

            // Save boundary evidence below 900
            var snap = scene.snapshot(null);
            File out = SCREENSHOT_DIR.resolve("adv02_boundary_below900_1270x720.png").toFile();
            try { ImageIO.write(SwingFXUtils.fromFXImage(snap, null), "png", out); } catch (Exception e) { throw new RuntimeException(e); }
            require(out.exists() && out.length() > 0, "Boundary below 900 screenshot saved");

            // Dynamically resize window to 1320 (crosses 900 boundary)
            stage.setWidth(1320);
        });
        Thread.sleep(150);
        fx(() -> {
            scene.getRoot().applyCss();
            scene.getRoot().layout();
            var m = main.getCpuComparisonModalController();
            VBox cardWT = m.getCardAvgWait();
            VBox cardTAT = m.getCardAvgTurnaround();
            double aboveWidth = cardWT.getParent().getLayoutBounds().getWidth();
            require(aboveWidth >= 900.0, "Resized window 1320px yields actual inner width >= 900: " + aboveWidth);
            require(Math.abs(cardWT.getBoundsInParent().getWidth() - cardTAT.getBoundsInParent().getWidth()) <= 2.0, "Cards equal width above 900 boundary");
            require(cardWT.getLayoutY() == cardTAT.getLayoutY(), "Cards aligned horizontally in row 0 above 900 boundary");

            // Save boundary evidence above 900
            var snap = scene.snapshot(null);
            File out = SCREENSHOT_DIR.resolve("adv02_boundary_above900_1320x720.png").toFile();
            try { ImageIO.write(SwingFXUtils.fromFXImage(snap, null), "png", out); } catch (Exception e) { throw new RuntimeException(e); }
            require(out.exists() && out.length() > 0, "Boundary above 900 screenshot saved");

            m.getBtnModalClose().fire();
        });
        awaitCondition(() -> !main.isCpuComparisonModalActive());

        // 7B: 6 viewports x 2 themes x top + bottom screenshots
        int[][] viewports = new int[][]{
                {1366, 768},
                {1440, 900},
                {1920, 1080},
                {1100, 720},
                {940, 640},
                {960, 600}
        };

        String[] themes = new String[]{"light", "dark"};

        for (String theme : themes) {
            for (int[] vp : viewports) {
                int width = vp[0];
                int height = vp[1];

                fx(() -> {
                    stage.setWidth(width);
                    stage.setHeight(height);
                    ThemeManager.applyTheme(theme);
                    cpu.triggerReset();
                });
                awaitCondition(() -> !cpu.isBusy());

                // Open comparison modal
                fx(() -> {
                    cpu.getBtnCpuCompare().fire();
                });

                awaitCondition(() -> {
                    CpuComparisonModalController modal = main.getCpuComparisonModalController();
                    return modal != null && modal.getReadyScrollPane().isVisible();
                });

                // Let layout settle
                Thread.sleep(120);

                // Validate layout geometry threshold
                fx(() -> {
                    CpuComparisonModalController modal = main.getCpuComparisonModalController();
                    VBox cardWT = modal.getCardAvgWait();
                    VBox cardTAT = modal.getCardAvgTurnaround();

                    double availableWidth = cardWT.getParent().getLayoutBounds().getWidth();
                    if (availableWidth >= 900.0) {
                        // Horizontal: equal width within 2px (subpixel snapping)
                        double w1 = cardWT.getBoundsInParent().getWidth();
                        double w2 = cardTAT.getBoundsInParent().getWidth();
                        require(Math.abs(w1 - w2) <= 2.0, String.format("Horizontal cards equal width: %.1f vs %.1f at %dx%d %s", w1, w2, width, height, theme));
                        require(cardWT.getLayoutY() == cardTAT.getLayoutY(), "Horizontal cards in same row");
                    } else {
                        // Vertical: cards stacked vertically
                        double y1 = cardWT.getBoundsInParent().getMinY();
                        double y2 = cardTAT.getBoundsInParent().getMinY();
                        require(y2 > y1, String.format("Vertical cards stacked: y1=%.1f < y2=%.1f at %dx%d %s", y1, y2, width, height, theme));
                        require(cardTAT.getLayoutY() > cardWT.getLayoutY(), "Vertical cards second below first");
                    }

                    // Card row counts
                    require(modal.getRowsWaitContainer().getChildren().size() == 6, "WT card has exactly 6 rows");
                    require(modal.getRowsTurnaroundContainer().getChildren().size() == 6, "TAT card has exactly 6 rows");
                    require(modal.getTableComparison().getItems().size() == 6, "Table has exactly 6 rows");
                });

                // Capture settled screenshot (top)
                fx(() -> {
                    CpuComparisonModalController modal = main.getCpuComparisonModalController();
                    modal.getReadyScrollPane().setVvalue(0.0);
                    scene.getRoot().applyCss();
                    scene.getRoot().layout();

                    var snap = scene.snapshot(null);
                    String fileName = String.format("adv02_compare_%s_%dx%d_top.png", theme, width, height);
                    File out = SCREENSHOT_DIR.resolve(fileName).toFile();
                    try {
                        ImageIO.write(SwingFXUtils.fromFXImage(snap, null), "png", out);
                        require(out.exists() && out.length() > 0, "Screenshot saved: " + fileName);
                    } catch (Exception e) {
                        throw new RuntimeException(e);
                    }
                });

                // Capture bottom to review 6-row table
                fx(() -> {
                    CpuComparisonModalController modal = main.getCpuComparisonModalController();
                    modal.getReadyScrollPane().setVvalue(1.0);
                    scene.getRoot().applyCss();
                    scene.getRoot().layout();

                    var snap = scene.snapshot(null);
                    String fileName = String.format("adv02_compare_%s_%dx%d_bottom.png", theme, width, height);
                    File out = SCREENSHOT_DIR.resolve(fileName).toFile();
                    try {
                        ImageIO.write(SwingFXUtils.fromFXImage(snap, null), "png", out);
                        require(out.exists() && out.length() > 0, "Bottom screenshot saved: " + fileName);
                    } catch (Exception e) {
                        throw new RuntimeException(e);
                    }
                });

                // Close modal
                fx(() -> {
                    CpuComparisonModalController modal = main.getCpuComparisonModalController();
                    if (modal != null) modal.getBtnModalClose().fire();
                });
                awaitCondition(() -> !main.isCpuComparisonModalActive());
            }
        }

        // Restore default 1366x768 and Light theme
        fx(() -> {
            stage.setWidth(1366);
            stage.setHeight(768);
            ThemeManager.applyTheme("light");
            cpu.triggerReset();
        });
        awaitCondition(() -> !cpu.isBusy());
    }

    // =============================================================================================
    // Helper Methods
    // =============================================================================================
    private boolean isDescendant(Node node, Node parent) {
        while (node != null) {
            if (node == parent) return true;
            node = node.getParent();
        }
        return false;
    }

    private void assertClose(double actual, double expected, String msg) {
        checks++;
        if (Math.abs(actual - expected) > 1e-6) {
            throw new AssertionError(String.format("%s: expected %.6f but got %.6f", msg, expected, actual));
        }
    }

    private void require(boolean condition, String description) {
        checks++;
        if (!condition) {
            throw new AssertionError("Assertion Failed [" + checks + "]: " + description);
        }
    }

    private void awaitCondition(Callable<Boolean> condition) throws Exception {
        long deadline = System.currentTimeMillis() + 8000;
        while (System.currentTimeMillis() < deadline) {
            final boolean[] ok = new boolean[1];
            fx(() -> {
                try {
                    ok[0] = Boolean.TRUE.equals(condition.call());
                } catch (Exception e) {
                    ok[0] = false;
                }
            });
            if (ok[0]) return;
            Thread.sleep(40);
        }
        throw new AssertionError("Condition timed out after 8000ms");
    }

    private void fx(Runnable work) throws Exception {
        FutureTask<Void> task = new FutureTask<>(work, null);
        Platform.runLater(task);
        task.get(15, TimeUnit.SECONDS);
    }
}
