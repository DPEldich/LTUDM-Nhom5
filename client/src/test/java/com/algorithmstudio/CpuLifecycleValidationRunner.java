package com.algorithmstudio;

import com.algorithmstudio.controller.CpuController;
import com.algorithmstudio.controller.MainController;
import com.algorithmstudio.model.*;
import com.algorithmstudio.service.AlgorithmClient;
import com.algorithmstudio.util.AppState;
import com.algorithmstudio.util.ThemeManager;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;
import javafx.stage.WindowEvent;

import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Focused JavaFX Lifecycle Runner for ADV-01A:
 * Verifies that:
 * 1. Config change cancels in-flight job, advances generation, restores busy state.
 * 2. Modal Apply cancels in-flight job, restores busy state, discards stale result.
 * 3. Direct navigation via MainController.showView detaches view, cancels in-flight job, restores busy.
 * 4. Window closing (WINDOW_HIDDEN) cancels in-flight job, restores busy.
 * 5. Newer run cancels/supersedes older run, ensuring no stale commit.
 * 6. No stuck busy on completion or error.
 */
public final class CpuLifecycleValidationRunner extends Application {

    private static final AtomicInteger checks = new AtomicInteger(0);
    private Stage stage;
    private Scene mainScene;
    private MainController mainController;

    public static void main(String[] args) {
        launch(args);
    }

    @Override
    public void start(Stage primaryStage) {
        this.stage = primaryStage;
        new Thread(() -> {
            try {
                runLifecycleSuite();
                System.out.println("=========================================================");
                System.out.println("  CPU_LIFECYCLE_PASS checks=" + checks.get());
                System.out.println("=========================================================");
                Platform.runLater(primaryStage::close);
                System.exit(0);
            } catch (Throwable t) {
                System.err.println("❌ CPU LIFECYCLE RUNNER FAILED:");
                t.printStackTrace();
                System.exit(1);
            }
        }).start();
    }

    private void runLifecycleSuite() throws Throwable {
        System.out.println("=== STARTING CPU LIFECYCLE VALIDATION SUITE ===");

        // Setup MainController & load main scene
        fx(() -> {
            try {
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/main.fxml"));
                Parent root = loader.load();
                mainController = loader.getController();

                mainScene = new Scene(root, 1366, 768);
                ThemeManager.setScene(mainScene);
                ThemeManager.applyTheme("light");
                stage.setScene(mainScene);
                stage.show();
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        pause(300);

        // Test 1: Config change cancels latch-held job and clears busy
        testConfigChangeCancelsAndClearsBusy();

        // Test 2: Modal Apply cancels latch-held job and clears busy
        testApplyCancelsAndClearsBusy();

        // Test 3: Direct showView navigation cancels latch-held job via detach and clears busy
        testDirectShowViewNavigationCancels();

        // Test 4: Window hidden event cancels latch-held job and clears busy
        testWindowHiddenCancels();

        // Test 5: Newer run cancels older run and prevents stale commit
        testNewerRunSupersedesOlderRun();

        // Test 6: Normal completion and error do not leave controller stuck busy
        testNormalAndErrorCompletionNotStuckBusy();
    }

    private static class CpuViewContext {
        final CpuController controller;
        final Parent root;
        CpuViewContext(CpuController controller, Parent root) {
            this.controller = controller;
            this.root = root;
        }
    }

    private CpuViewContext loadCpuView(AlgorithmClient client) throws Throwable {
        final CpuViewContext[] box = new CpuViewContext[1];
        fx(() -> {
            try {
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/cpu.fxml"));
                if (client != null) {
                    loader.setControllerFactory(clazz -> new CpuController(client));
                }
                Parent root = loader.load();
                CpuController controller = loader.getController();
                if (client != null) {
                    controller.setAlgorithmClientForTesting(client);
                }
                Scene s = new Scene(root, 1200, 700);
                stage.setScene(s);
                box[0] = new CpuViewContext(controller, root);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        pause(100);
        // Wait until initial reset completes
        long deadline = System.currentTimeMillis() + 2000;
        while (box[0].controller.isBusy() && System.currentTimeMillis() < deadline) {
            pause(20);
        }
        return box[0];
    }

    private void testConfigChangeCancelsAndClearsBusy() throws Throwable {
        System.out.println("--> Test 1: Config change cancels in-flight job and clears busy");
        BlockingAlgorithmClient client = new BlockingAlgorithmClient();
        CpuViewContext ctx = loadCpuView(client);
        CpuController controller = ctx.controller;

        fx(() -> {
            require(!controller.isBusy(), "Controller starts not busy");
            require(!controller.getBtnCpuRun().isDisable(), "Run button enabled initially");
            require(!controller.getBtnCpuReset().isDisable(), "Reset button enabled initially");
        });

        // Trigger run with latch-held client
        client.arm();
        fx(controller::triggerRun);
        client.awaitStarted();

        // Verify controller entered busy state
        fx(() -> {
            require(controller.isBusy(), "Controller is busy during active calculation");
            require(controller.getBtnCpuRun().isDisable(), "Run button disabled while busy");
            require(controller.getBtnCpuReset().isDisable(), "Reset button disabled while busy");
        });

        long versionBefore = controller.getExecutionVersion();

        // Modify config via txtQuantum (triggers cancelPendingTasks)
        fx(() -> controller.getTxtQuantum().setText("7"));

        // Verify busy is cleared immediately on FX thread and generation advanced
        fx(() -> {
            require(!controller.isBusy(), "Busy cleared immediately after config change");
            require(!controller.getBtnCpuRun().isDisable(), "Run button re-enabled");
            require(!controller.getBtnCpuReset().isDisable(), "Reset button re-enabled");
            require(controller.getExecutionVersion() > versionBefore, "Generation token advanced");
        });

        // Release client and let stale job finish
        client.release();
        pause(100);

        // Verify stale response was discarded and controller still not busy
        fx(() -> {
            require(!controller.isBusy(), "Controller remains not busy after stale job completes");
        });
    }

    private void testApplyCancelsAndClearsBusy() throws Throwable {
        System.out.println("--> Test 2: Modal Apply cancels latch-held job and clears busy");
        BlockingAlgorithmClient client = new BlockingAlgorithmClient();
        CpuViewContext ctx = loadCpuView(client);
        CpuController controller = ctx.controller;

        client.arm();
        fx(controller::triggerRun);
        client.awaitStarted();

        fx(() -> require(controller.isBusy(), "Busy during run"));

        long versionBefore = controller.getExecutionVersion();

        // Simulate Modal Apply without run
        fx(() -> controller.simulateApplyModal("[{\"name\":\"P1\",\"arrival\":0,\"burst\":5,\"priority\":2},{\"name\":\"P2\",\"arrival\":1,\"burst\":3,\"priority\":1},{\"name\":\"P3\",\"arrival\":2,\"burst\":6,\"priority\":4},{\"name\":\"P4\",\"arrival\":3,\"burst\":2,\"priority\":3}]", false));

        fx(() -> {
            require(!controller.isBusy(), "Busy cleared upon Apply modal");
            require(!controller.getBtnCpuRun().isDisable(), "Run button enabled after Apply modal");
            require(!controller.getBtnCpuReset().isDisable(), "Reset button enabled after Apply modal");
            require(controller.getExecutionVersion() > versionBefore, "Generation token advanced on Apply");
        });

        client.release();
        pause(100);

        fx(() -> require(!controller.isBusy(), "Not stuck busy after release"));
    }

    private void testDirectShowViewNavigationCancels() throws Throwable {
        System.out.println("--> Test 3: Direct showView navigation cancels latch-held job and clears busy");
        BlockingAlgorithmClient client = new BlockingAlgorithmClient();

        fx(() -> {
            stage.setScene(mainScene);
            mainController.showView("cpu");
        });
        pause(150);

        CpuController controller = (CpuController) mainController.getController("cpu");
        require(controller != null, "CpuController registered in MainController");
        controller.setAlgorithmClientForTesting(client);

        client.arm();
        fx(controller::triggerRun);
        client.awaitStarted();
        fx(() -> require(controller.isBusy(), "Controller busy before navigation away"));

        // Navigate direct showView to "overview"
        fx(() -> mainController.showView("overview"));

        fx(() -> {
            require(!controller.isBusy(), "Controller busy cleared upon navigation away");
            require(!controller.getBtnCpuRun().isDisable(), "Run button enabled after navigation away");
        });

        client.release();
        pause(100);
        fx(() -> require(!controller.isBusy(), "Not stuck busy after navigation away"));
    }

    private void testWindowHiddenCancels() throws Throwable {
        System.out.println("--> Test 4: Window hidden event cancels latch-held job and clears busy");
        BlockingAlgorithmClient client = new BlockingAlgorithmClient();
        CpuViewContext ctx = loadCpuView(client);
        CpuController controller = ctx.controller;

        client.arm();
        fx(controller::triggerRun);
        client.awaitStarted();

        fx(() -> require(controller.isBusy(), "Controller busy before window hidden"));

        // Fire WINDOW_HIDDEN
        fx(() -> {
            stage.fireEvent(new WindowEvent(stage, WindowEvent.WINDOW_HIDDEN));
        });

        fx(() -> {
            require(!controller.isBusy(), "Busy cleared on window hidden");
            require(!controller.getBtnCpuRun().isDisable(), "Run button enabled after window hidden");
        });

        client.release();
        pause(100);
        fx(() -> require(!controller.isBusy(), "Not stuck busy after window hidden"));
    }

    private void testNewerRunSupersedesOlderRun() throws Throwable {
        System.out.println("--> Test 5: Newer run cancels older run and prevents stale commit");
        BlockingAlgorithmClient client1 = new BlockingAlgorithmClient();
        CpuViewContext ctx = loadCpuView(client1);
        CpuController controller = ctx.controller;

        // Start Run 1 (blocked)
        client1.arm();
        fx(controller::triggerRun);
        client1.awaitStarted();

        long version1 = controller.getExecutionVersion();
        fx(() -> require(controller.isBusy(), "Controller busy for Run 1"));

        // Now install fast client for Run 2
        CpuResponse fastResponse = new CpuResponse("Round Robin", 3, List.of(new GanttSegment("P1", 0, 5)), List.of(), 1.0, 5.0, 0.2, 5);
        controller.setAlgorithmClientForTesting(new AlgorithmClient() {
            @Override
            public GraphResponse solveShortestPath(GraphRequest request) { return null; }
            @Override
            public CpuResponse scheduleCpu(CpuRequest request) { return fastResponse; }
        });

        // Trigger Run 2 while Run 1 is still in flight
        fx(controller::triggerReset);
        pause(150);

        long version2 = controller.getExecutionVersion();
        require(version2 > version1, "Version 2 is greater than version 1");

        // Release client 1
        client1.release();
        pause(100);

        fx(() -> {
            require(!controller.isBusy(), "Controller not busy after newer run completed");
            require(controller.getCurrentResponse() == fastResponse, "Run 2 response committed, Run 1 discarded");
        });
    }

    private void testNormalAndErrorCompletionNotStuckBusy() throws Throwable {
        System.out.println("--> Test 6: Normal and error completions do not leave controller stuck busy");
        CpuViewContext ctx = loadCpuView(null); // Real engine
        CpuController controller = ctx.controller;
        controller.setSuppressAlertsForTesting(true);

        fx(() -> {
            require(!controller.isBusy(), "Controller not busy after normal initialization");
        });

        // Normal run
        fx(controller::triggerRun);
        pause(200);

        fx(() -> {
            require(!controller.isBusy(), "Controller not busy after normal run");
            require(!controller.getBtnCpuRun().isDisable(), "Run button enabled after normal run");
            require(!controller.getBtnCpuReset().isDisable(), "Reset button enabled after normal run");
            require(controller.getCurrentResponse() != null, "Current response set after normal run");
        });

        // Error completion
        controller.setAlgorithmClientForTesting(new AlgorithmClient() {
            @Override
            public GraphResponse solveShortestPath(GraphRequest request) { return null; }
            @Override
            public CpuResponse scheduleCpu(CpuRequest request) {
                throw new RuntimeException("Simulated calculation error");
            }
        });
        fx(controller::triggerRun);
        pause(200);

        fx(() -> {
            require(!controller.isBusy(), "Controller not busy after exception in scheduling client");
            require(!controller.getBtnCpuRun().isDisable(), "Run button enabled after error");
            require(!controller.getBtnCpuReset().isDisable(), "Reset button enabled after error");
        });
    }

    private static void require(boolean ok, String label) {
        checks.incrementAndGet();
        if (!ok) {
            throw new AssertionError("ASSERTION FAILED: " + label);
        }
    }

    private void fx(Runnable work) throws Throwable {
        CompletableFuture<Void> future = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                work.run();
                future.complete(null);
            } catch (Throwable t) {
                future.completeExceptionally(t);
            }
        });
        try {
            future.get(10, TimeUnit.SECONDS);
        } catch (ExecutionException e) {
            throw e.getCause();
        }
    }

    private void pause(long ms) throws InterruptedException {
        Thread.sleep(ms);
    }

    /**
     * Controllable AlgorithmClient for latch testing.
     */
    private static class BlockingAlgorithmClient implements AlgorithmClient {
        private volatile boolean blocking = false;
        private CountDownLatch startLatch = new CountDownLatch(1);
        private CountDownLatch releaseLatch = new CountDownLatch(1);

        public void arm() {
            blocking = true;
            startLatch = new CountDownLatch(1);
            releaseLatch = new CountDownLatch(1);
        }

        public void awaitStarted() throws InterruptedException, TimeoutException {
            if (!startLatch.await(5, TimeUnit.SECONDS)) {
                throw new TimeoutException("Timed out waiting for task to start");
            }
        }

        public void release() {
            blocking = false;
            releaseLatch.countDown();
        }

        @Override
        public GraphResponse solveShortestPath(GraphRequest request) {
            return null;
        }

        @Override
        public CpuResponse scheduleCpu(CpuRequest request) throws Exception {
            if (!blocking) {
                return new CpuResponse("Round Robin", 3, List.of(), List.of(), 0.0, 0.0, 0.0, 0);
            }
            startLatch.countDown();
            try {
                releaseLatch.await(5, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                throw e;
            }
            return new CpuResponse("Round Robin", 3, List.of(), List.of(), 0.0, 0.0, 0.0, 0);
        }
    }
}
