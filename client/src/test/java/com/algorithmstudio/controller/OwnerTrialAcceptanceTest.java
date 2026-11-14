package com.algorithmstudio.controller;

import com.algorithmstudio.util.AppState;
import com.algorithmstudio.util.TrialLockHelper;
import com.algorithmstudio.util.ThemeManager;
import com.algorithmstudio.protocol.dto.dataset.DatasetSummaryDto;
import com.algorithmstudio.App;
import com.algorithmstudio.util.AppSceneTransition;
import com.algorithmstudio.service.remote.ClientSessionCoordinator;
import com.algorithmstudio.protocol.transport.ClientTransportConfig;
import com.algorithmstudio.server.AlgoVisualServer;
import com.algorithmstudio.server.config.ServerConfig;
import com.algorithmstudio.server.security.ServerKeyManager;
import javafx.application.Platform;
import javafx.embed.swing.SwingFXUtils;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.DialogPane;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.io.File;
import java.util.ArrayList;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

/** Independent owner acceptance checks; production implementations are delegated. */
class OwnerTrialAcceptanceTest {
    @BeforeAll static void startFx() throws Exception {
        try { Platform.startup(() -> {}); } catch (IllegalStateException ignored) {}
        Platform.setImplicitExit(false);
        fx(() -> AppState.getInstance().resetForTesting());
    }

    private static void fx(Runnable work) throws Exception {
        CompletableFuture<Void> done = new CompletableFuture<>();
        Platform.runLater(() -> {
            try { work.run(); done.complete(null); }
            catch (Throwable error) { done.completeExceptionally(error); }
        });
        done.get(30, TimeUnit.SECONDS);
    }

    @Test void trialBoundaryClearsPendingNavigationWithoutFakeUser() throws Exception {
        fx(() -> {
            AppState state = AppState.getInstance();
            try {
                state.navigateTo("graph", "A*");
                state.navigateTo("cpu", "MLFQ");
                state.enterTrial();
                assertTrue(state.isTrial());
                assertFalse(state.isLoggedIn());
                assertNull(state.getCurrentUser());
                assertNull(state.getCurrentProfile());
                assertNull(state.getPendingGraphAlgorithm());
                assertNull(state.getPendingCpuAlgorithm());
                assertFalse(state.isSuppressCalculationOnNavigation());
                assertEquals("overview", state.getCurrentView());
                state.navigateTo("account");
                assertEquals("overview", state.getCurrentView());
                state.exitToLogin();
                assertFalse(state.isTrial());
                assertFalse(state.isLoggedIn());
            } finally { state.exitToLogin(); }
        });
    }

    @Test void trialShellAndLockedScreensRenderAndStayLockedAfterReset() throws Exception {
        fx(() -> {
            Stage stage = new Stage();
            MainController main = null;
            AppState state = AppState.getInstance();
            try {
                state.enterTrial();
                state.setCurrentTheme("light");
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/main.fxml"));
                Parent root = loader.load();
                main = loader.getController();
                Scene scene = new Scene(root, 1380, 880);
                ThemeManager.setScene(scene);
                stage.setScene(scene);
                stage.show();
                root.applyCss(); root.layout();
                assertTrue(root.lookup("#btnSidebarExitTrial").isVisible());
                assertFalse(root.lookup("#btnNavAccount").isVisible());
                assertTrue(root.lookup("#badgeTrial").isVisible());
                capture(scene, "overview");

                state.setSuppressCalculationOnNavigation(true);
                main.showView("graph");
                root.applyCss(); root.layout();
                locked(root, "btnAdvancedGraph", "wrapperAdvancedGraph");
                locked(root, "btnGraphSimulate", "wrapperGraphSimulate");
                assertFalse(root.lookup("#btnExportGraph").isDisabled(), "Existing PNG remains available");
                ((Button) root.lookup("#btnGraphReset")).fire();
                locked(root, "btnAdvancedGraph", "wrapperAdvancedGraph");
                locked(root, "btnGraphSimulate", "wrapperGraphSimulate");
                ((GraphController) main.getController("graph")).cancelPendingTasks();
                capture(scene, "graph");

                state.setSuppressCalculationOnNavigation(true);
                main.showView("cpu");
                root.applyCss(); root.layout();
                locked(root, "btnAdvancedCpu", "wrapperAdvancedCpu");
                locked(root, "btnCpuCompare", "wrapperCpuCompare");
                locked(root, "btnCpuSimulate", "wrapperCpuSimulate");
                locked(root, "btnExportCpu", "wrapperExportCpu");
                capture(scene, "cpu");
                ThemeManager.toggleTheme();
                root.applyCss(); root.layout();
                capture(scene, "cpu-dark");
                ThemeManager.toggleTheme();
                // A fresh scene provides exact compact dimensions synchronously;
                // native window resizing is asynchronous on Windows.
                stage.setScene(null);
                scene.setRoot(new StackPane());
                Scene compact = new Scene(root, 1000, 680);
                ThemeManager.setScene(compact);
                root.applyCss(); root.layout();
                assertTrue(root.lookup("#btnSidebarExitTrial").localToScene(
                        root.lookup("#btnSidebarExitTrial").getBoundsInLocal()).getMaxY() <= 680);
                capture(compact, "cpu-compact");
            } catch (Exception error) { throw new RuntimeException(error); }
            finally {
                TrialLockHelper.closeActiveDialog();
                if (main != null) main.disposePermanently();
                stage.close();
                state.exitToLogin();
            }
        });
    }

    private static void locked(Parent root, String buttonId, String wrapperId) {
        Node button = root.lookup("#" + buttonId);
        Node wrapper = root.lookup("#" + wrapperId);
        assertNotNull(button, buttonId);
        assertNotNull(wrapper, wrapperId);
        assertTrue(button.isDisabled(), buttonId + " must be truly disabled");
        assertFalse(wrapper.isDisabled(), wrapperId + " must receive restriction interactions");
        assertTrue(wrapper.isFocusTraversable(), wrapperId + " must be keyboard accessible");
    }

    @Test void trialEntryIsBelowLoginAndOnlyOnLoginPanel() throws Exception {
        fx(() -> {
            Stage stage = new Stage();
            LoginController login = null;
            try {
                AppState.getInstance().exitToLogin();
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/login.fxml"));
                Parent root = loader.load();
                login = loader.getController();
                Scene scene = new Scene(root, 1000, 800);
                ThemeManager.setScene(scene);
                stage.setScene(scene); stage.show();
                root.applyCss(); root.layout();
                Button trial = login.getBtnUseTrial();
                assertNotNull(trial);
                assertEquals("Use Trial", trial.getText());
                assertFalse(trial.isDisabled());
                assertTrue(trial.localToScene(trial.getBoundsInLocal()).getMinY()
                        >= login.getBtnSubmitLogin().localToScene(login.getBtnSubmitLogin().getBoundsInLocal()).getMaxY());
                capture(scene, "login-use-trial");
                login.getTabRegister().fire();
                assertFalse(login.getPanelLogin().isVisible());
            } catch (Exception error) { throw new RuntimeException(error); }
            finally { if (login != null) login.dispose(); stage.close(); }
        });
    }

    @Test void disabledControlWrapperOpensCancelableDialogByMouseAndKeyboard() throws Exception {
        fx(() -> {
            Stage stage = new Stage();
            try {
                AppState.getInstance().enterTrial();
                Button restricted = new Button("Restricted");
                AtomicBoolean ran = new AtomicBoolean();
                restricted.setOnAction(event -> ran.set(true));
                StackPane wrapper = TrialLockHelper.createLockWrapper(restricted);
                stage.setScene(new Scene(wrapper, 600, 300)); stage.show();
                assertTrue(restricted.isDisabled());
                restricted.fire();
                assertFalse(ran.get());
                assertDialogThenCancel(() -> wrapper.fireEvent(new MouseEvent(MouseEvent.MOUSE_CLICKED,
                        20, 20, 20, 20, MouseButton.PRIMARY, 1, false, false, false, false,
                        false, false, false, false, false, true, null)));
                assertDialogThenCancel(() -> wrapper.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED,
                        "", "", KeyCode.ENTER, false, false, false, false)));
                assertDialogThenCancel(() -> wrapper.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED,
                        "", "", KeyCode.SPACE, false, false, false, false)));
                assertTrue(AppState.getInstance().isTrial());
                assertFalse(ran.get());
            } finally {
                TrialLockHelper.closeActiveDialog(); stage.close(); AppState.getInstance().exitToLogin();
            }
        });
    }

    @Test void everyPublicDatasetCardActionRemainsVisibleAndLocked() throws Exception {
        fx(() -> {
            DatasetsController datasets = null;
            try {
                AppState.getInstance().enterTrial();
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/datasets.fxml"));
                Parent root = loader.load();
                datasets = loader.getController();
                locked(root, "btnAddGraphDataset", "wrapperAddGraph");
                locked(root, "btnAddCpuDataset", "wrapperAddCpu");
                var method = DatasetsController.class.getDeclaredMethod("createDatasetRow", DatasetSummaryDto.class, boolean.class);
                method.setAccessible(true);
                DatasetSummaryDto item = new DatasetSummaryDto("trial-public", "another-owner", "Public owner", false,
                        "GRAPH", "Public graph", "Trial public fixture", "PUBLIC", 1, 0,
                        "2026-10-17T00:00:00Z", "2026-10-17T00:00:00Z");
                Parent card = (Parent) method.invoke(datasets, item, true);
                Scene scene = new Scene(new StackPane(card), 1100, 300);
                ThemeManager.setScene(scene);
                scene.getRoot().applyCss(); scene.getRoot().layout();
                var actions = card.lookupAll(".dataset-action-btn");
                assertEquals(5, actions.size(), "Trial must display load, visibility, edit, delete and Star as locked actions");
                locked(root, "btnStarred", "wrapperStarred");
                assertFalse(root.lookup("#btnTopStar").isDisabled());
                for (Node action : actions) {
                    assertTrue(action.isDisabled());
                    assertTrue(action.getParent().isFocusTraversable());
                }
                capture(scene, "public-dataset-card");
            } catch (Exception error) { throw new RuntimeException(error); }
            finally { if (datasets != null) datasets.dispose(); AppState.getInstance().exitToLogin(); }
        });
    }

    @Test void datasetConnectionConfirmationPreservesPendingListRequest() throws Exception {
        var pending = new CompletableFuture<com.algorithmstudio.protocol.dto.dataset.DatasetListResponseDto>();
        var calls = new java.util.concurrent.atomic.AtomicInteger();
        AtomicReference<DatasetsController> controllerRef = new AtomicReference<>();
        try {
            fx(() -> {
                AppState.getInstance().enterTrial();
                var remote = new com.algorithmstudio.service.remote.RemoteDatasetClient() {
                    @Override public CompletableFuture<com.algorithmstudio.protocol.dto.dataset.DatasetListResponseDto> listAsync(
                            com.algorithmstudio.protocol.dto.dataset.DatasetListRequestDto request) {
                        calls.incrementAndGet(); return pending;
                    }
                };
                DatasetsController controller = new DatasetsController(remote);
                controllerRef.set(controller);
                try {
                    FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/datasets.fxml"));
                    loader.setControllerFactory(type -> controller);
                    loader.load();
                    controller.onNavigatedTo();
                    var listener = DatasetsController.class.getDeclaredMethod("onSessionStateChanged", ClientSessionCoordinator.SessionState.class);
                    listener.setAccessible(true);
                    listener.invoke(controller, ClientSessionCoordinator.SessionState.TRIAL_CONNECTED);
                    listener.invoke(controller, ClientSessionCoordinator.SessionState.AUTHENTICATED);
                    assertFalse(pending.isCancelled());
                    assertEquals(1, calls.get(), "Connectivity confirmation must not restart or cancel the active list RPC");
                    pending.complete(new com.algorithmstudio.protocol.dto.dataset.DatasetListResponseDto(
                            java.util.List.of(), 0, 1, DatasetsController.PAGE_SIZE));
                } catch (Exception error) { throw new RuntimeException(error); }
            });
            awaitFxCondition(() -> !controllerRef.get().isLoading());
        } finally {
            fx(() -> {
                if (controllerRef.get() != null) controllerRef.get().dispose();
                AppState.getInstance().exitToLogin();
            });
        }
    }

    @Test void realTrialEntryExitAndDialogLoginReturnToLoginScene() throws Exception {
        AtomicReference<Stage> stageRef = new AtomicReference<>();
        AtomicReference<Stage> previousStage = new AtomicReference<>();
        AtomicReference<double[]> geometry = new AtomicReference<>();
        var stageField = App.class.getDeclaredField("primaryStage");
        stageField.setAccessible(true);
        try {
            fx(() -> {
                try {
                    previousStage.set((Stage) stageField.get(null));
                    Stage stage = new Stage();
                    stageRef.set(stage);
                    stageField.set(null, stage);
                    AppState.getInstance().exitToLogin();
                    App.showLoginView();
                    stage.show();
                    stage.setWidth(1200);
                    stage.setHeight(800);
                    stage.setX(40);
                    stage.setY(40);
                    geometry.set(new double[]{stage.getX(), stage.getY(), stage.getWidth(), stage.getHeight()});
                    ((LoginController) stage.getScene().getUserData()).getBtnUseTrial().fire();
                } catch (Exception error) { throw new RuntimeException(error); }
            });
            Thread.sleep(150);
            fx(() -> capture(stageRef.get().getScene(), "enter-workspace-motion"));
            awaitTransition();
            fx(() -> {
                assertTrue(AppState.getInstance().isTrial());
                Stage stage = stageRef.get();
                assertInstanceOf(MainController.class, stage.getScene().getUserData());
                assertArrayEquals(geometry.get(), new double[]{stage.getX(), stage.getY(), stage.getWidth(), stage.getHeight()}, 1,
                        "Entering the workspace must preserve window geometry");
                ((MainController) stage.getScene().getUserData()).getBtnSidebarExitTrial().fire();
            });
            Thread.sleep(150);
            fx(() -> capture(stageRef.get().getScene(), "return-login-motion"));
            awaitTransition();
            fx(() -> {
                Stage stage = stageRef.get();
                assertFalse(AppState.getInstance().isTrial());
                LoginController login = assertInstanceOf(LoginController.class, stage.getScene().getUserData());
                assertArrayEquals(geometry.get(), new double[]{stage.getX(), stage.getY(), stage.getWidth(), stage.getHeight()}, 1,
                        "Returning to login must preserve window geometry");
                login.getBtnUseTrial().fire();
            });
            awaitTransition();
            fx(() -> {
                CompletableFuture<Void> clicked = new CompletableFuture<>();
                Platform.runLater(() -> {
                    try {
                        DialogPane dialog = Window.getWindows().stream().filter(window -> window.getScene() != null)
                                .map(window -> window.getScene().getRoot()).filter(DialogPane.class::isInstance)
                                .map(DialogPane.class::cast).findFirst().orElseThrow();
                        var loginType = dialog.getButtonTypes().stream().filter(type -> "Đăng nhập".equals(type.getText()))
                                .findFirst().orElseThrow();
                        ((Button) dialog.lookupButton(loginType)).fire();
                        clicked.complete(null);
                    } catch (Throwable error) {
                        clicked.completeExceptionally(error); TrialLockHelper.closeActiveDialog();
                    }
                });
                TrialLockHelper.showTrialLoginPrompt(stageRef.get());
                clicked.join();
            });
            awaitTransition();
            fx(() -> {
                assertFalse(AppState.getInstance().isTrial());
                assertFalse(AppState.getInstance().isLoggedIn());
                assertInstanceOf(LoginController.class, stageRef.get().getScene().getUserData());
            });
        } finally {
            fx(() -> {
                TrialLockHelper.closeActiveDialog();
                Stage stage = stageRef.get();
                if (stage != null) {
                    Object controller = stage.getScene() != null ? stage.getScene().getUserData() : null;
                    if (controller instanceof MainController main) main.disposePermanently();
                    if (controller instanceof LoginController login) login.dispose();
                    stage.close();
                }
                try { stageField.set(null, previousStage.get()); }
                catch (Exception error) { throw new RuntimeException(error); }
                AppState.getInstance().exitToLogin();
            });
        }
    }

    private static void awaitTransition() throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
        AtomicBoolean finished = new AtomicBoolean();
        while (System.nanoTime() < deadline) {
            fx(() -> finished.set(!AppSceneTransition.isActive()));
            if (finished.get()) return;
            Thread.sleep(30);
        }
        fail("Scene transition did not finish");
    }

    @Test void realTrialRpcUpdatesGraphAndCpuControllersWithoutAuthentication() throws Exception {
        var keys = java.security.KeyPairGenerator.getInstance("RSA");
        keys.initialize(3072);
        var pair = keys.generateKeyPair();
        var keyManager = new ServerKeyManager("trial-owner", pair.getPrivate(), pair.getPublic());
        AtomicReference<GraphController> graphRef = new AtomicReference<>();
        AtomicReference<CpuController> cpuRef = new AtomicReference<>();
        try (AlgoVisualServer server = new AlgoVisualServer(ServerConfig.ofEphemeral(8, 4, 16), keyManager)) {
            server.start();
            try (ClientSessionCoordinator coordinator = new ClientSessionCoordinator(
                    ClientTransportConfig.of("127.0.0.1", server.getPort(), keyManager.getPublicKeyPin()))) {
            fx(() -> {
                coordinator.enterTrial();
                try {
                    AppState.getInstance().setSuppressCalculationOnNavigation(true);
                    FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/graph.fxml"));
                    GraphController graph = new GraphController();
                    graph.setAlgorithmClientForTesting(new com.algorithmstudio.service.remote.RemoteAlgorithmClient(coordinator));
                    graph.setValidationServiceForTesting(new com.algorithmstudio.service.remote.RemoteGraphValidationService(coordinator));
                    loader.setControllerFactory(type -> graph);
                    loader.load();
                    graphRef.set(loader.getController());
                    graphRef.get().triggerRun();
                } catch (Exception error) { throw new RuntimeException(error); }
            });
            awaitFxCondition(() -> "15".equals(graphRef.get().getResultCost().getText()));
            fx(() -> {
                assertEquals("15", graphRef.get().getResultCost().getText());
                assertTrue(AppState.getInstance().isTrial());
                assertFalse(coordinator.isAuthenticated());
                assertTrue(graphRef.get().getBtnAdvancedGraph().isDisabled());
                try {
                    AppState.getInstance().setSuppressCalculationOnNavigation(true);
                    FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/cpu.fxml"));
                    CpuController cpu = new CpuController(new com.algorithmstudio.service.remote.RemoteAlgorithmClient(coordinator));
                    cpu.setValidationServiceForTesting(new com.algorithmstudio.service.remote.RemoteCpuValidationService(coordinator));
                    loader.setControllerFactory(type -> cpu);
                    loader.load();
                    cpuRef.set(loader.getController());
                    cpuRef.get().getBtnCpuRun().fire();
                } catch (Exception error) { throw new RuntimeException(error); }
            });
            awaitFxCondition(() -> !cpuRef.get().getTableCpu().getItems().isEmpty());
            fx(() -> {
                assertFalse(cpuRef.get().getTableCpu().getItems().isEmpty());
                assertTrue(cpuRef.get().getBtnCpuCompare().isDisabled());
                assertTrue(cpuRef.get().getBtnExportCpu().isDisabled());
                assertTrue(AppState.getInstance().isTrial());
                assertFalse(coordinator.isAuthenticated());
            });

            // Exit Trial while a real encrypted RPC is held inside the server handler.
            var entered = new java.util.concurrent.CountDownLatch(1);
            var release = new java.util.concurrent.CountDownLatch(1);
            server.getDispatcher().registerHandler(com.algorithmstudio.protocol.envelope.OperationType.GRAPH_SOLVE, (request, context) -> {
                entered.countDown();
                release.await(5, TimeUnit.SECONDS);
                return com.algorithmstudio.protocol.envelope.ResponseEnvelope.failure(request.getRequestId(),
                        com.algorithmstudio.protocol.envelope.ErrorPayload.of(
                                com.algorithmstudio.protocol.error.ErrorCode.BAD_REQUEST, "Late test response", false));
            });
            var nodes = java.util.List.of("A", "B", "C", "D", "E", "F", "G", "H", "I", "J");
            var edges = new ArrayList<com.algorithmstudio.protocol.dto.graph.GraphEdgeInputDto>();
            for (int i = 0; i < nodes.size() - 1; i++) edges.add(
                    new com.algorithmstudio.protocol.dto.graph.GraphEdgeInputDto(nodes.get(i), nodes.get(i + 1), 1));
            var operation = com.algorithmstudio.protocol.envelope.OperationType.GRAPH_SOLVE;
            var request = com.algorithmstudio.protocol.envelope.RequestEnvelope.of(operation,
                    new com.algorithmstudio.protocol.dto.graph.GraphInputDto("Dijkstra", "Directed", "A", "J", nodes, edges));
            var pending = coordinator.send(request, operation);
            try {
                assertTrue(entered.await(5, TimeUnit.SECONDS), "Trial RPC must be in flight before exit");
                long generation = coordinator.getGeneration();
                fx(coordinator::exitTrial);
                assertTrue(coordinator.getGeneration() > generation);
                release.countDown();
                assertThrows(Exception.class, () -> pending.get(5, TimeUnit.SECONDS), "Late response must be rejected after Trial exit");
                assertFalse(AppState.getInstance().isTrial());
            } finally { release.countDown(); }

            // Deterministic login race: a Trial request must not share an in-progress login.
            var loginEntered = new java.util.concurrent.CountDownLatch(1);
            var finishLogin = new java.util.concurrent.CountDownLatch(1);
            server.getDispatcher().registerHandler(com.algorithmstudio.protocol.envelope.OperationType.AUTH_LOGIN, (loginRequest, context) -> {
                loginEntered.countDown();
                finishLogin.await(5, TimeUnit.SECONDS);
                var id = java.util.UUID.randomUUID();
                context.setPrincipal(new com.algorithmstudio.server.auth.UserPrincipal(id, "trial-account"));
                return com.algorithmstudio.protocol.envelope.ResponseEnvelope.success(loginRequest.getRequestId(),
                        new com.algorithmstudio.protocol.dto.auth.AuthProfileResponseDto(
                                new com.algorithmstudio.protocol.dto.auth.PublicProfileDto(id.toString(), "trial-account", "Trial Test", "Nam", null)));
            });
            fx(coordinator::enterTrial);
            var login = coordinator.loginWithTicket("trial-account", "TestPassword123!");
            try {
                assertTrue(loginEntered.await(5, TimeUnit.SECONDS));
                assertTrue(coordinator.send(request, operation).isCompletedExceptionally(),
                        "Trial requests must be rejected while authentication is in progress");
                finishLogin.countDown();
                login.future().get(5, TimeUnit.SECONDS);
                var ping = com.algorithmstudio.protocol.envelope.OperationType.PING;
                coordinator.send(com.algorithmstudio.protocol.envelope.RequestEnvelope.of(ping,
                        new com.algorithmstudio.protocol.dto.auth.EmptyPayloadDto()), ping).get(5, TimeUnit.SECONDS);
                assertTrue(coordinator.isAuthenticated());
                assertEquals(ClientSessionCoordinator.SessionState.AUTHENTICATED, coordinator.getSessionState());
            } finally { finishLogin.countDown(); }
            }
        } finally {
            fx(() -> {
                if (graphRef.get() != null) graphRef.get().dispose();
                if (cpuRef.get() != null) cpuRef.get().dispose();
                for (Window window : new ArrayList<>(Window.getWindows())) {
                    if (window.getScene() != null && window.getScene().getRoot() instanceof DialogPane) window.hide();
                }
                AppState.getInstance().exitToLogin();
            });
        }
    }

    private static void awaitFxCondition(java.util.function.BooleanSupplier condition) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
        AtomicBoolean complete = new AtomicBoolean();
        while (System.nanoTime() < deadline) {
            fx(() -> complete.set(condition.getAsBoolean()));
            if (complete.get()) return;
            Thread.sleep(30);
        }
        AtomicReference<String> dialogs = new AtomicReference<>("");
        fx(() -> {
            StringBuilder details = new StringBuilder();
            for (Window window : new ArrayList<>(Window.getWindows())) {
                if (window.getScene() == null || !(window.getScene().getRoot() instanceof DialogPane pane)) continue;
                details.append(pane.getContentText()).append(" ");
                for (Node node : pane.lookupAll(".label")) {
                    if (node instanceof javafx.scene.control.Label label) details.append(label.getText()).append(" ");
                }
                capture(window.getScene(), "rpc-error");
            }
            dialogs.set(details.toString());
        });
        fail("Trial operation did not complete. Dialogs: " + dialogs.get());
    }

    private static void assertDialogThenCancel(Runnable trigger) {
        AtomicBoolean sawDialog = new AtomicBoolean();
        CompletableFuture<Void> verification = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                for (Window window : new ArrayList<>(Window.getWindows())) {
                    if (window.getScene() == null || !(window.getScene().getRoot() instanceof DialogPane pane)) continue;
                    if (pane.getButtonTypes().stream().noneMatch(type -> "Đăng nhập".equals(type.getText()))
                            || pane.getButtonTypes().stream().noneMatch(type -> "Hủy".equals(type.getText()))) continue;
                    assertTrue(TrialLockHelper.isDialogShowing());
                    assertEquals(2, pane.getButtonTypes().size());
                    assertTrue(pane.getButtonTypes().stream().anyMatch(type -> "Đăng nhập".equals(type.getText())));
                    var cancel = pane.getButtonTypes().stream().filter(type -> "Hủy".equals(type.getText())).findFirst().orElseThrow();
                    sawDialog.set(true);
                    capture(window.getScene(), "restriction-dialog");
                    ((Button) pane.lookupButton(cancel)).fire();
                }
                verification.complete(null);
            } catch (Throwable error) {
                verification.completeExceptionally(error);
                TrialLockHelper.closeActiveDialog();
            }
        });
        trigger.run(); // showAndWait runs a nested FX event loop, allowing the verifier above.
        verification.join();
        assertTrue(sawDialog.get(), "Wrapper must open the dialog");
        assertFalse(TrialLockHelper.isDialogShowing());
    }

    private static void capture(Scene scene, String name) {
        try {
            File output = new File("target/trial-owner/screenshots/" + name + ".png");
            output.getParentFile().mkdirs();
            ImageIO.write(SwingFXUtils.fromFXImage(scene.snapshot(null), null), "png", output);
        } catch (Exception error) { throw new RuntimeException(error); }
    }
}
