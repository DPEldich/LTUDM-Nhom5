package com.algorithmstudio.service.remote;

import com.algorithmstudio.controller.GraphController;
import com.algorithmstudio.model.CpuRequest;
import com.algorithmstudio.model.CpuResponse;
import com.algorithmstudio.model.GraphRequest;
import com.algorithmstudio.model.GraphResponse;
import com.algorithmstudio.protocol.envelope.ResponseEnvelope;
import com.algorithmstudio.service.AlgorithmClient;

import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;

/**
 * BE-10 Client Delayed Response and Lifecycle Test.
 *
 * Verifies:
 * 1. Delayed remote response leaves JavaFX Application Thread fully responsive (no UI freeze).
 * 2. Closing a modal / view cancels the original pending remote task and discards old callbacks.
 * 3. Logging out / session re-configuration advances session epoch and prevents stale responses
 *    from applying to the active UI.
 */
public class ClientDelayedResponseAndLifecycleTest {

    @BeforeAll
    static void initFx() {
        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException ignored) {
            // JavaFX Platform already initialized
        }
        Platform.setImplicitExit(false);
    }

    @Test
    @DisplayName("Delayed remote response does NOT block JavaFX Application Thread")
    void testDelayedResponseLeavesJavaFxThreadResponsive() throws Exception {
        CountDownLatch enteredWorker = new CountDownLatch(1);
        CountDownLatch releaseWorker = new CountDownLatch(1);

        AlgorithmClient delayedClient = new AlgorithmClient() {
            @Override
            public GraphResponse solveShortestPath(GraphRequest request) throws Exception {
                enteredWorker.countDown();
                assertTrue(releaseWorker.await(5, TimeUnit.SECONDS), "Worker release timeout");
                return new GraphResponse("Dijkstra", List.of("A", "L"), List.of(), "A", "L", List.of("A", "L"), 42);
            }

            @Override
            public CpuResponse scheduleCpu(CpuRequest request) {
                throw new UnsupportedOperationException();
            }
        };

        GraphController controller = new GraphController();
        controller.setValidationServiceForTesting(req -> Collections.emptyList());
        controller.setAlgorithmClientForTesting(delayedClient);

        CompletableFuture<Button> runBtnFuture = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/graph.fxml"));
                loader.setControllerFactory(type -> controller);
                loader.load();

                Field runBtnField = GraphController.class.getDeclaredField("btnGraphRun");
                runBtnField.setAccessible(true);
                runBtnFuture.complete((Button) runBtnField.get(controller));
            } catch (Throwable t) {
                runBtnFuture.completeExceptionally(t);
            }
        });

        Button btnRun = runBtnFuture.get(5, TimeUnit.SECONDS);

        try {
            // Trigger Solve on FX thread
            Platform.runLater(btnRun::fire);

            // Wait for background worker to begin executing delayed remote call
            assertTrue(enteredWorker.await(3, TimeUnit.SECONDS), "Worker must begin execution");

            // While the background worker is held, prove JavaFX Application Thread is responsive
            CompletableFuture<String> sentinel = new CompletableFuture<>();
            Platform.runLater(() -> sentinel.complete("responsive"));

            assertEquals("responsive", sentinel.get(1, TimeUnit.SECONDS),
                    "JavaFX thread must remain responsive while remote response is delayed");

            Future<?> activeTask = controller.getActiveTask();
            assertNotNull(activeTask, "Active task must be running in background");
            assertFalse(activeTask.isDone(), "Active task must still be in flight");

        } finally {
            releaseWorker.countDown();
            CompletableFuture<Void> disposeFuture = new CompletableFuture<>();
            Platform.runLater(() -> {
                controller.dispose();
                disposeFuture.complete(null);
            });
            disposeFuture.get(3, TimeUnit.SECONDS);
        }
    }

    @Test
    @DisplayName("Disposing controller cancels pending worker task and acknowledges thread interruption")
    void testDisposingControllerCancelsPendingWorkerTask() throws Exception {
        CountDownLatch enteredWorker = new CountDownLatch(1);
        CountDownLatch releaseWorker = new CountDownLatch(1);
        CountDownLatch workerExitLatch = new CountDownLatch(1);
        AtomicBoolean wasInterrupted = new AtomicBoolean(false);

        AlgorithmClient delayedClient = new AlgorithmClient() {
            @Override
            public GraphResponse solveShortestPath(GraphRequest request) throws Exception {
                enteredWorker.countDown();
                try {
                    releaseWorker.await(5, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    wasInterrupted.set(true);
                    throw e;
                } finally {
                    workerExitLatch.countDown();
                }
                return new GraphResponse("Dijkstra", List.of("A", "L"), List.of(), "A", "L", List.of("A", "L"), 42);
            }

            @Override
            public CpuResponse scheduleCpu(CpuRequest request) {
                throw new UnsupportedOperationException();
            }
        };

        GraphController controller = new GraphController();
        controller.setValidationServiceForTesting(req -> Collections.emptyList());
        controller.setAlgorithmClientForTesting(delayedClient);

        CompletableFuture<Button> runBtnFuture = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/graph.fxml"));
                loader.setControllerFactory(type -> controller);
                loader.load();

                Field runBtnField = GraphController.class.getDeclaredField("btnGraphRun");
                runBtnField.setAccessible(true);
                runBtnFuture.complete((Button) runBtnField.get(controller));
            } catch (Throwable t) {
                runBtnFuture.completeExceptionally(t);
            }
        });

        Button btnRun = runBtnFuture.get(5, TimeUnit.SECONDS);

        Platform.runLater(btnRun::fire);
        assertTrue(enteredWorker.await(3, TimeUnit.SECONDS));

        Future<?> taskBeforeDispose = controller.getActiveTask();
        assertNotNull(taskBeforeDispose);
        assertFalse(taskBeforeDispose.isDone());

        // Dispose controller while worker is pending
        CompletableFuture<Void> disposeFuture = new CompletableFuture<>();
        Platform.runLater(() -> {
            controller.dispose();
            disposeFuture.complete(null);
        });
        disposeFuture.get(3, TimeUnit.SECONDS);

        // Verify task was cancelled and worker exited with thread interrupt acknowledgement
        assertTrue(taskBeforeDispose.isCancelled(), "Disposing controller must cancel active worker task");
        assertTrue(workerExitLatch.await(3, TimeUnit.SECONDS), "Worker task must exit promptly upon cancellation");
        assertTrue(wasInterrupted.get(), "Worker must acknowledge thread interruption on disposal");
        releaseWorker.countDown();
    }

    @Test
    @DisplayName("Actual encrypted TCP delayed response preserves shared connection after request cancellation")
    void testActualEncryptedTcpDelayedResponseLeavesJavaFxThreadResponsiveAndCancellationCleansUp() throws Exception {
        // Label: Production ClientAsyncTransport with held server-handler fixture.
        // Full authenticated algorithm adapter cancellation is verified in inherited BE-08 ClientRemoteAdapterIntegrationTest.testSolveShortestPathCancellation;
        // Full authenticated logout/re-login lifecycle is verified in inherited ClientRemoteAdapterIntegrationTest.testLogoutClearsSessionAndRequiresFreshLogin.
        java.security.KeyPairGenerator kpg = java.security.KeyPairGenerator.getInstance(com.algorithmstudio.protocol.crypto.CryptoConstants.RSA_ALGORITHM);
        kpg.initialize(com.algorithmstudio.protocol.crypto.CryptoConstants.RSA_KEY_SIZE_BITS);
        java.security.KeyPair kp = kpg.generateKeyPair();
        com.algorithmstudio.server.security.ServerKeyManager km =
                new com.algorithmstudio.server.security.ServerKeyManager("delayed_rpc_km", kp.getPrivate(), kp.getPublic());

        com.algorithmstudio.server.dispatcher.OperationDispatcher dispatcher = new com.algorithmstudio.server.dispatcher.OperationDispatcher();
        CountDownLatch serverEntered = new CountDownLatch(1);
        CountDownLatch serverHold = new CountDownLatch(1);
        CountDownLatch serverExited = new CountDownLatch(1);
        AtomicBoolean serverInterrupted = new java.util.concurrent.atomic.AtomicBoolean(false);

        dispatcher.registerHandler(com.algorithmstudio.protocol.envelope.OperationType.PING, (req, ctx) -> {
            serverEntered.countDown();
            try {
                serverHold.await(5, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                serverInterrupted.set(true);
                throw e;
            } finally {
                serverExited.countDown();
            }
            return com.algorithmstudio.protocol.envelope.ResponseEnvelope.success(req.getRequestId(), com.algorithmstudio.protocol.dto.auth.PingResponseDto.ready());
        });

        com.algorithmstudio.server.config.ServerConfig serverConfig = com.algorithmstudio.server.config.ServerConfig.ofEphemeral(4, 2, 8);
        try (com.algorithmstudio.server.AlgoVisualServer server = new com.algorithmstudio.server.AlgoVisualServer(serverConfig, km, dispatcher)) {
            server.start();
            int serverPort = server.getPort();

            com.algorithmstudio.protocol.transport.ClientTransportConfig clientConfig =
                    com.algorithmstudio.protocol.transport.ClientTransportConfig.of("127.0.0.1", serverPort, km.getPublicKeyPin());

            try (com.algorithmstudio.protocol.transport.ClientAsyncTransport transport =
                         new com.algorithmstudio.protocol.transport.ClientAsyncTransport(clientConfig)) {

                try {
                    // Initiate transport async request on FX thread through Platform.runLater (future carrier)
                    // Invariant: NO Future.get on FX thread
                    CompletableFuture<CompletableFuture<com.algorithmstudio.protocol.envelope.ResponseEnvelope<com.algorithmstudio.protocol.dto.auth.PingResponseDto>>> pingFutureCarrier =
                            new CompletableFuture<>();
                    Platform.runLater(() -> {
                        try {
                            pingFutureCarrier.complete(transport.ping());
                        } catch (Throwable t) {
                            pingFutureCarrier.completeExceptionally(t);
                        }
                    });

                    CompletableFuture<com.algorithmstudio.protocol.envelope.ResponseEnvelope<com.algorithmstudio.protocol.dto.auth.PingResponseDto>> pingFuture =
                            pingFutureCarrier.get(3, TimeUnit.SECONDS);

                    // Wait until server handler enters hold
                    assertTrue(serverEntered.await(3, TimeUnit.SECONDS), "Encrypted request must be received and held on server");

                    // While actual encrypted TCP RPC is held on server, prove JavaFX Application Thread finishes sentinel promptly
                    CompletableFuture<String> fxSentinel = new CompletableFuture<>();
                    Platform.runLater(() -> fxSentinel.complete("fx-responsive"));

                    assertEquals("fx-responsive", fxSentinel.get(1, TimeUnit.SECONDS),
                            "JavaFX Application Thread must remain responsive during real encrypted TCP delay");

                    // Cancel in-flight request
                    pingFuture.cancel(true);
                    assertTrue(pingFuture.isCancelled(), "Future must be marked cancelled");

                    // Cancellation is local to the frame. The shared authenticated
                    // channel must remain alive until the serialized response is read.
                    assertFalse(serverExited.await(300, TimeUnit.MILLISECONDS),
                            "Server request must not be interrupted by frame cancellation");
                    assertFalse(serverInterrupted.get(),
                            "Server worker must not be interrupted by frame cancellation");

                    serverHold.countDown();
                    assertTrue(serverExited.await(3, TimeUnit.SECONDS),
                            "Server must finish the cancelled request normally");

                    // The next request must reuse the authenticated channel.
                    ResponseEnvelope<com.algorithmstudio.protocol.dto.auth.PingResponseDto> nextPing =
                            transport.ping().get(3, TimeUnit.SECONDS);
                    assertTrue(nextPing.isOk(), "A new frame request must succeed on the shared connection");

                    java.lang.reflect.Field chField = com.algorithmstudio.protocol.transport.ClientAsyncTransport.class.getDeclaredField("activeChannel");
                    chField.setAccessible(true);
                    com.algorithmstudio.protocol.crypto.EncryptedChannel activeCh =
                            (com.algorithmstudio.protocol.crypto.EncryptedChannel) chField.get(transport);
                    assertNotNull(activeCh, "Shared active channel must remain available after cancellation");
                    assertTrue(activeCh.isOpen(), "Shared active channel must remain open after cancellation");

                } finally {
                    serverHold.countDown();
                }
            }
        }
    }

    @Test
    @DisplayName("Actual modal close event cancels pending simulation worker and terminates thread cleanly")
    void testActualModalCloseCancelsPendingSimulationWorkerTask() throws Exception {
        CountDownLatch traceStarted = new CountDownLatch(1);
        CountDownLatch traceHold = new CountDownLatch(1);
        CountDownLatch traceExit = new CountDownLatch(1);
        AtomicBoolean traceInterrupted = new AtomicBoolean(false);

        com.algorithmstudio.controller.GraphSimulationModalController modalController =
                new com.algorithmstudio.controller.GraphSimulationModalController();

        modalController.setValidationServiceForTesting(req -> Collections.emptyList());
        modalController.setTraceProviderForTesting((req, opts) -> {
            traceStarted.countDown();
            try {
                traceHold.await(5, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                traceInterrupted.set(true);
                throw e;
            } finally {
                traceExit.countDown();
            }
            com.algorithmstudio.service.graph.GraphSolveResult sr = new com.algorithmstudio.service.graph.GraphSolveResult(
                    com.algorithmstudio.service.graph.GraphSolveStatus.FOUND,
                    "Dijkstra", "Directed", "A", "B",
                    List.of("A", "B"), Collections.emptyList(), List.of("A", "B"), Collections.emptyList(),
                    1L, 0L, "OK"
            );
            return new com.algorithmstudio.service.graph.GraphTrace(sr, Collections.emptyList(), com.algorithmstudio.service.graph.GraphTraceOptions.defaults());
        });

        CompletableFuture<javafx.stage.Stage> stageFuture = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/graph_simulation_modal.fxml"));
                loader.setControllerFactory(type -> modalController);
                javafx.scene.Parent root = loader.load();

                javafx.stage.Stage stage = new javafx.stage.Stage();
                stage.setScene(new javafx.scene.Scene(root));
                stage.initModality(javafx.stage.Modality.APPLICATION_MODAL);
                stage.setOnHidden(e -> modalController.cancelAndClose());
                stage.show();
                stageFuture.complete(stage);
            } catch (Throwable t) {
                stageFuture.completeExceptionally(t);
            }
        });

        javafx.stage.Stage stage = stageFuture.get(5, TimeUnit.SECONDS);

        try {
            String validPayload = "{\"nodes\":[\"A\",\"B\",\"C\",\"D\",\"E\",\"F\",\"G\",\"H\",\"I\",\"J\"],\"edges\":[[\"A\",\"B\",1],[\"B\",\"C\",2],[\"C\",\"D\",3],[\"D\",\"E\",4],[\"E\",\"F\",5],[\"F\",\"G\",6],[\"G\",\"H\",7],[\"H\",\"I\",8],[\"I\",\"J\",9]]}";
            com.algorithmstudio.service.graph.GraphSimulationSnapshot snapshot = new com.algorithmstudio.service.graph.GraphSimulationSnapshot(
                    validPayload,
                    "Dijkstra",
                    "Directed",
                    "A",
                    "J"
            );

            Platform.runLater(() -> modalController.startSimulation(snapshot));
            assertTrue(traceStarted.await(3, TimeUnit.SECONDS), "Trace provider must begin execution");

            // Close modal stage on JavaFX thread
            Platform.runLater(stage::close);

            assertTrue(traceExit.await(3, TimeUnit.SECONDS), "Closing modal must promptly terminate background trace worker");
            assertTrue(traceInterrupted.get(), "Trace worker must receive thread interrupt on modal close");
            assertTrue(modalController.isCancelled(), "Modal controller must be marked cancelled");

        } finally {
            traceHold.countDown();
            Platform.runLater(() -> {
                modalController.shutdown();
                if (stage.isShowing()) {
                    stage.close();
                }
            });
        }
    }

    @Test
    @DisplayName("Session epoch change discards queued/stale algorithm responses on JavaFX thread")
    void testSessionEpochChangeDiscardsStaleResponse() throws Exception {
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch workerRelease = new CountDownLatch(1);
        CountDownLatch fxEntered = new CountDownLatch(1);
        CountDownLatch fxRelease = new CountDownLatch(1);

        GraphController controller = new GraphController();
        controller.setValidationServiceForTesting(req -> Collections.emptyList());
        controller.setAlgorithmClientForTesting(new AlgorithmClient() {
            @Override
            public GraphResponse solveShortestPath(GraphRequest request) throws Exception {
                entered.countDown();
                assertTrue(workerRelease.await(5, TimeUnit.SECONDS));
                return new GraphResponse("Dijkstra", List.of(), List.of(), "A", "L", List.of("A", "L"), 9999);
            }

            @Override
            public CpuResponse scheduleCpu(CpuRequest request) {
                throw new UnsupportedOperationException();
            }
        });

        CompletableFuture<Object[]> fixtureFuture = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/graph.fxml"));
                loader.setControllerFactory(type -> controller);
                loader.load();

                Field costField = GraphController.class.getDeclaredField("resultCost");
                costField.setAccessible(true);
                Label costLabel = (Label) costField.get(controller);

                Field runBtnField = GraphController.class.getDeclaredField("btnGraphRun");
                runBtnField.setAccessible(true);
                Button btnRun = (Button) runBtnField.get(controller);

                fixtureFuture.complete(new Object[]{costLabel, costLabel.getText(), btnRun});
            } catch (Throwable t) {
                fixtureFuture.completeExceptionally(t);
            }
        });

        Object[] fixture = fixtureFuture.get(5, TimeUnit.SECONDS);
        Label costLabel = (Label) fixture[0];
        String initialCostText = (String) fixture[1];
        Button btnRun = (Button) fixture[2];

        try {
            // Trigger run
            Platform.runLater(btnRun::fire);
            assertTrue(entered.await(3, TimeUnit.SECONDS));

            // Block JavaFX thread briefly to allow worker to queue its Platform.runLater success callback
            Platform.runLater(() -> {
                fxEntered.countDown();
                try {
                    fxRelease.await(5, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            });

            assertTrue(fxEntered.await(3, TimeUnit.SECONDS));

            // Release worker so it posts Platform.runLater
            workerRelease.countDown();
            controller.getActiveTask().get(3, TimeUnit.SECONDS);

            // Now advance session epoch (simulating logout/reconfigure) before FX processes the queued callback
            ClientSessionCoordinator coordinator = ClientSessionCoordinator.getInstance();
            coordinator.configure(coordinator.getConfig());

            // Release FX thread
            fxRelease.countDown();

            // Verify the cost label on UI does NOT display 9999 (stale response was discarded)
            CompletableFuture<String> finalCost = new CompletableFuture<>();
            Platform.runLater(() -> finalCost.complete(costLabel.getText()));

            assertEquals(initialCostText, finalCost.get(3, TimeUnit.SECONDS),
                    "Stale response must be discarded when session epoch advances");

        } finally {
            workerRelease.countDown();
            fxRelease.countDown();
            CompletableFuture<Void> disposeFuture = new CompletableFuture<>();
            Platform.runLater(() -> {
                controller.dispose();
                disposeFuture.complete(null);
            });
            disposeFuture.get(3, TimeUnit.SECONDS);
        }
    }
}
