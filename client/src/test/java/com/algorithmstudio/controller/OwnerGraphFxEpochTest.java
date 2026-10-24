package com.algorithmstudio.controller;

import com.algorithmstudio.model.*;
import com.algorithmstudio.service.AlgorithmClient;
import com.algorithmstudio.service.remote.ClientSessionCoordinator;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.control.Label;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

/** UI delivery regression; the controlled service is a unit-test seam, not a remote-server claim. */
class OwnerGraphFxEpochTest {
    @Test void queuedGraphSuccessCannotUpdateUiAfterSessionChange() throws Exception {
        try { Platform.startup(() -> {}); } catch (IllegalStateException alreadyStarted) { }
        CountDownLatch entered = new CountDownLatch(1), response = new CountDownLatch(1);
        CountDownLatch fxEntered = new CountDownLatch(1), fxRelease = new CountDownLatch(1);
        GraphController controller = new GraphController();
        controller.setValidationServiceForTesting(request -> List.of());
        controller.setAlgorithmClientForTesting(new AlgorithmClient() {
            public GraphResponse solveShortestPath(GraphRequest request) throws Exception {
                entered.countDown();
                assertTrue(response.await(5, TimeUnit.SECONDS));
                return new GraphResponse("Dijkstra", List.of(), List.of(), "A", "B", List.of("A", "B"), 777);
            }
            public CpuResponse scheduleCpu(CpuRequest request) { throw new UnsupportedOperationException(); }
        });
        CompletableFuture<Object[]> loaded = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/graph.fxml"));
                loader.setControllerFactory(type -> controller);
                loader.load();
                var field = GraphController.class.getDeclaredField("resultCost");
                field.setAccessible(true);
                Label cost = (Label) field.get(controller);
                loaded.complete(new Object[]{cost, cost.getText(), controller.getActiveTask()});
            } catch (Throwable failure) { loaded.completeExceptionally(failure); }
        });
        try {
            Object[] fixture = loaded.get(5, TimeUnit.SECONDS);
            assertTrue(entered.await(3, TimeUnit.SECONDS));
            Platform.runLater(() -> {
                fxEntered.countDown();
                try { fxRelease.await(5, TimeUnit.SECONDS); }
                catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            });
            assertTrue(fxEntered.await(3, TimeUnit.SECONDS));
            response.countDown();
            ((Future<?>) fixture[2]).get(3, TimeUnit.SECONDS); // Success is now queued on FX.
            var coordinator = ClientSessionCoordinator.getInstance();
            coordinator.configure(coordinator.getConfig()); // Listener goes behind the queued success.
            fxRelease.countDown();
            CompletableFuture<String> displayed = new CompletableFuture<>();
            Platform.runLater(() -> displayed.complete(((Label) fixture[0]).getText()));
            assertEquals(fixture[1], displayed.get(3, TimeUnit.SECONDS));
        } finally {
            response.countDown(); fxRelease.countDown();
            CompletableFuture<Void> disposed = new CompletableFuture<>();
            Platform.runLater(() -> { controller.dispose(); disposed.complete(null); });
            disposed.get(3, TimeUnit.SECONDS);
        }
    }

    @Test void queuedStaleSuccessWhileNewerRequestActiveLeavesNewerBusyAndFutureIntact() throws Exception {
        try { Platform.startup(() -> {}); } catch (IllegalStateException alreadyStarted) { }
        CountDownLatch enteredReq1 = new CountDownLatch(1), responseReq1 = new CountDownLatch(1);
        CountDownLatch fxEntered = new CountDownLatch(1), fxRelease = new CountDownLatch(1);
        GraphController controller = new GraphController();
        controller.setValidationServiceForTesting(request -> List.of());
        controller.setAlgorithmClientForTesting(new AlgorithmClient() {
            public GraphResponse solveShortestPath(GraphRequest request) throws Exception {
                enteredReq1.countDown();
                assertTrue(responseReq1.await(5, TimeUnit.SECONDS));
                return new GraphResponse("Dijkstra", List.of(), List.of(), "A", "B", List.of("A", "B"), 777);
            }
            public CpuResponse scheduleCpu(CpuRequest request) { throw new UnsupportedOperationException(); }
        });
        CompletableFuture<Object[]> loaded = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/graph.fxml"));
                loader.setControllerFactory(type -> controller);
                loader.load();
                var field = GraphController.class.getDeclaredField("resultCost");
                field.setAccessible(true);
                Label cost = (Label) field.get(controller);
                loaded.complete(new Object[]{cost, cost.getText(), controller.getActiveTask()});
            } catch (Throwable failure) { loaded.completeExceptionally(failure); }
        });
        try {
            Object[] fixture = loaded.get(5, TimeUnit.SECONDS);
            assertTrue(enteredReq1.await(3, TimeUnit.SECONDS));

            Platform.runLater(() -> {
                fxEntered.countDown();
                try { fxRelease.await(5, TimeUnit.SECONDS); }
                catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            });
            assertTrue(fxEntered.await(3, TimeUnit.SECONDS));

            responseReq1.countDown();
            ((Future<?>) fixture[2]).get(3, TimeUnit.SECONDS); // Request 1 success is now queued on FX.

            // Newer request 2 state:
            // Increment executionVersion directly, rendering queued request 1 stale without un-setting busy
            var execField = GraphController.class.getDeclaredField("executionVersion");
            execField.setAccessible(true);
            java.util.concurrent.atomic.AtomicLong ver = (java.util.concurrent.atomic.AtomicLong) execField.get(controller);
            ver.incrementAndGet();

            // Set controller busy and activeTask representing in-flight request 2
            var busyField = GraphController.class.getDeclaredField("busy");
            busyField.setAccessible(true);
            busyField.set(controller, true);

            var activeTaskField = GraphController.class.getDeclaredField("activeTask");
            activeTaskField.setAccessible(true);
            CompletableFuture<Void> req2Task = new CompletableFuture<>();
            activeTaskField.set(controller, req2Task);

            // Unpause FX to deliver stale request 1
            fxRelease.countDown();

            // Wait a tick for stale callback to execute on FX
            CompletableFuture<Void> drained = new CompletableFuture<>();
            Platform.runLater(() -> drained.complete(null));
            drained.get(3, TimeUnit.SECONDS);

            // Stale success must NEVER have cleared request 2's busy or activeTask (Item A)
            assertTrue(controller.isBusy(), "Stale success must not clear active busy state of newer request");
            assertSame(req2Task, controller.getActiveTask(), "Stale success must not clear activeTask of newer request");
            assertEquals(fixture[1], ((Label) fixture[0]).getText(), "Stale success must not update UI");
        } finally {
            responseReq1.countDown(); fxRelease.countDown();
            CompletableFuture<Void> disposed = new CompletableFuture<>();
            Platform.runLater(() -> { controller.dispose(); disposed.complete(null); });
            disposed.get(3, TimeUnit.SECONDS);
        }
    }
}
