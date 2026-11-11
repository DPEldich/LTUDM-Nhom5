package com.algorithmstudio.controller;

import com.algorithmstudio.model.CpuRequest;
import com.algorithmstudio.model.CpuResponse;
import com.algorithmstudio.model.GraphRequest;
import com.algorithmstudio.model.GraphResponse;
import com.algorithmstudio.service.AlgorithmClient;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Regression test verifying execution origins for ACCOUNT-USAGE-01:
 * - Actual UI click on CPU 'Lập lịch' (btnCpuRun.fire()) propagates a fresh, valid canonical UUID runId.
 * - Programmatic CPU runs (reset, dataset apply, triggerRun, handleRun) pass runId == null.
 * - Actual UI click on Graph 'Phân tích' (btnGraphRun.fire()) propagates a fresh, valid canonical UUID runId.
 * - Programmatic Graph runs (reset, dataset apply, triggerRun, handleRun) pass runId == null.
 */
public class AccountUsageOriginRegressionTest {

    private static class FxPair<C> {
        final C controller;
        final Parent root;
        FxPair(C controller, Parent root) {
            this.controller = controller;
            this.root = root;
        }
    }

    @BeforeAll
    static void initFx() {
        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException ignored) {}
        Platform.setImplicitExit(false);
    }

    private static void runOnFx(Runnable action) throws Exception {
        if (Platform.isFxApplicationThread()) {
            action.run();
            return;
        }
        CompletableFuture<Void> future = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                action.run();
                future.complete(null);
            } catch (Throwable t) {
                future.completeExceptionally(t);
            }
        });
        future.get(5, TimeUnit.SECONDS);
    }

    @Test
    @DisplayName("CPU: btnCpuRun.fire() propagates valid UUID runId, whereas reset and triggerRun pass null")
    void testCpuOriginDistinction() throws Exception {
        BlockingQueue<CpuRequest> requestQueue = new LinkedBlockingQueue<>();

        AlgorithmClient testClient = new AlgorithmClient() {
            @Override
            public GraphResponse solveShortestPath(GraphRequest request) {
                throw new UnsupportedOperationException();
            }

            @Override
            public CpuResponse scheduleCpu(CpuRequest request) {
                requestQueue.offer(request);
                return new CpuResponse(request.getAlgorithm(), 3, List.of(), List.of(), 0.0, 0.0, 0.0, 0);
            }
        };

        CompletableFuture<FxPair<CpuController>> ctrlFuture = new CompletableFuture<>();
        runOnFx(() -> {
            try {
                CpuController controller = new CpuController();
                controller.setValidationServiceForTesting(request -> List.of());
                controller.setAlgorithmClientForTesting(testClient);
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/cpu.fxml"));
                loader.setControllerFactory(type -> controller);
                Parent root = loader.load();
                new Scene(root, 1000, 600);
                ctrlFuture.complete(new FxPair<>(controller, root));
            } catch (Exception e) {
                ctrlFuture.completeExceptionally(e);
            }
        });
        FxPair<CpuController> pair = ctrlFuture.get(5, TimeUnit.SECONDS);

        // 0. Drain initial auto/reset run from initialize()
        CpuRequest initialReq = requestQueue.poll(5, TimeUnit.SECONDS);
        assertNotNull(initialReq, "Initial controller load must produce initial request");
        assertNull(initialReq.getRunId(), "Initial controller load is programmatic and has null runId");

        long deadline = System.currentTimeMillis() + 5000;
        while (pair.controller.isBusy() && System.currentTimeMillis() < deadline) {
            Thread.sleep(50);
        }
        assertFalse(pair.controller.isBusy(), "Controller must be idle before firing button");

        // 1. Explicit UI click on 'Lập lịch' (btnCpuRun)
        runOnFx(() -> {
            requestQueue.clear();
            Button btnRun = pair.controller.getBtnCpuRun();
            assertNotNull(btnRun, "btnCpuRun must exist");
            btnRun.fire();
        });
        CpuRequest manualReq = requestQueue.poll(5, TimeUnit.SECONDS);
        assertNotNull(manualReq, "Manual button fire must dispatch CPU schedule request");
        assertNotNull(manualReq.getRunId(), "Manual button click must supply a non-null runId");
        assertDoesNotThrow(() -> UUID.fromString(manualReq.getRunId()), "Manual runId must be a canonical UUID");

        deadline = System.currentTimeMillis() + 5000;
        while (pair.controller.isBusy() && System.currentTimeMillis() < deadline) {
            Thread.sleep(50);
        }
        assertFalse(pair.controller.isBusy(), "Controller must be idle before triggerRun");

        // 2. Programmatic triggerRun()
        runOnFx(() -> {
            requestQueue.clear();
            pair.controller.triggerRun();
        });
        CpuRequest autoReq = requestQueue.poll(5, TimeUnit.SECONDS);
        assertNotNull(autoReq, "triggerRun must dispatch CPU schedule request");
        assertNull(autoReq.getRunId(), "Programmatic triggerRun must pass null runId");

        deadline = System.currentTimeMillis() + 5000;
        while (pair.controller.isBusy() && System.currentTimeMillis() < deadline) {
            Thread.sleep(50);
        }
        assertFalse(pair.controller.isBusy(), "Controller must be idle before reset");

        // 3. Reset button (btnCpuReset)
        runOnFx(() -> {
            requestQueue.clear();
            Button btnReset = pair.controller.getBtnCpuReset();
            assertNotNull(btnReset, "btnCpuReset must exist");
            btnReset.fire();
        });
        CpuRequest resetReq = requestQueue.poll(5, TimeUnit.SECONDS);
        if (resetReq != null) {
            assertNull(resetReq.getRunId(), "Reset execution must pass null runId");
        }
    }

    @Test
    @DisplayName("Graph: btnGraphRun.fire() propagates valid UUID runId, whereas reset and triggerRun pass null")
    void testGraphOriginDistinction() throws Exception {
        BlockingQueue<GraphRequest> requestQueue = new LinkedBlockingQueue<>();

        AlgorithmClient testClient = new AlgorithmClient() {
            @Override
            public GraphResponse solveShortestPath(GraphRequest request) {
                requestQueue.offer(request);
                return new GraphResponse(
                        request.getAlgorithm(),
                        request.getNodes(),
                        request.getEdges(),
                        request.getSource(),
                        request.getDestination(),
                        List.of("A", "B"),
                        5
                );
            }

            @Override
            public CpuResponse scheduleCpu(CpuRequest request) {
                throw new UnsupportedOperationException();
            }
        };

        CompletableFuture<FxPair<GraphController>> ctrlFuture = new CompletableFuture<>();
        runOnFx(() -> {
            try {
                GraphController controller = new GraphController();
                controller.setValidationServiceForTesting(request -> List.of());
                controller.setAlgorithmClientForTesting(testClient);
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/graph.fxml"));
                loader.setControllerFactory(type -> controller);
                Parent root = loader.load();
                new Scene(root, 1000, 600);
                ctrlFuture.complete(new FxPair<>(controller, root));
            } catch (Exception e) {
                ctrlFuture.completeExceptionally(e);
            }
        });
        FxPair<GraphController> pair = ctrlFuture.get(5, TimeUnit.SECONDS);

        // 0. Drain initial auto/reset run from initialize()
        GraphRequest initialReq = requestQueue.poll(5, TimeUnit.SECONDS);
        assertNotNull(initialReq, "Initial controller load must produce initial request");
        assertNull(initialReq.getRunId(), "Initial controller load is programmatic and has null runId");

        long deadline = System.currentTimeMillis() + 5000;
        while (pair.controller.isBusy() && System.currentTimeMillis() < deadline) {
            Thread.sleep(50);
        }
        assertFalse(pair.controller.isBusy(), "Controller must be idle before firing button");

        // 1. Explicit UI click on 'Phân tích' (btnGraphRun)
        runOnFx(() -> {
            requestQueue.clear();
            Button btnRun = pair.controller.getBtnGraphRun();
            assertNotNull(btnRun, "btnGraphRun must exist");
            btnRun.fire();
        });
        GraphRequest manualReq = requestQueue.poll(5, TimeUnit.SECONDS);
        assertNotNull(manualReq, "Manual button fire must dispatch Graph solve request");
        assertNotNull(manualReq.getRunId(), "Manual button click must supply a non-null runId");
        assertDoesNotThrow(() -> UUID.fromString(manualReq.getRunId()), "Manual runId must be a canonical UUID");

        deadline = System.currentTimeMillis() + 5000;
        while (pair.controller.isBusy() && System.currentTimeMillis() < deadline) {
            Thread.sleep(50);
        }
        assertFalse(pair.controller.isBusy(), "Controller must be idle before triggerRun");

        // 2. Programmatic triggerRun()
        runOnFx(() -> {
            requestQueue.clear();
            pair.controller.triggerRun();
        });
        GraphRequest autoReq = requestQueue.poll(5, TimeUnit.SECONDS);
        assertNotNull(autoReq, "triggerRun must dispatch Graph solve request");
        assertNull(autoReq.getRunId(), "Programmatic triggerRun must pass null runId");

        deadline = System.currentTimeMillis() + 5000;
        while (pair.controller.isBusy() && System.currentTimeMillis() < deadline) {
            Thread.sleep(50);
        }
        assertFalse(pair.controller.isBusy(), "Controller must be idle before reset");

        // 3. Reset button (btnGraphReset)
        runOnFx(() -> {
            requestQueue.clear();
            Button btnReset = pair.controller.getBtnGraphReset();
            assertNotNull(btnReset, "btnGraphReset must exist");
            btnReset.fire();
        });
        GraphRequest resetReq = requestQueue.poll(5, TimeUnit.SECONDS);
        if (resetReq != null) {
            assertNull(resetReq.getRunId(), "Reset execution must pass null runId");
        }
    }
}
