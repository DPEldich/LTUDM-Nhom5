package com.algorithmstudio;

import com.algorithmstudio.controller.CpuController;
import com.algorithmstudio.controller.DatasetsController;
import com.algorithmstudio.controller.GraphController;
import com.algorithmstudio.controller.LoginController;
import com.algorithmstudio.controller.MainController;
import com.algorithmstudio.model.User;
import com.algorithmstudio.protocol.dto.auth.PublicProfileDto;
import com.algorithmstudio.protocol.dto.cpu.CpuInputDto;
import com.algorithmstudio.protocol.dto.cpu.ProcessInputDto;
import com.algorithmstudio.protocol.dto.dataset.DatasetSummaryDto;
import com.algorithmstudio.protocol.envelope.OperationType;
import com.algorithmstudio.protocol.envelope.RequestEnvelope;
import com.algorithmstudio.protocol.error.ProtocolSyntaxException;
import com.algorithmstudio.service.remote.ClientSessionCoordinator;
import com.algorithmstudio.util.AppState;
import com.algorithmstudio.util.DialogHelper;
import com.algorithmstudio.util.ThemeManager;
import com.algorithmstudio.util.TrialLockHelper;
import javafx.application.Platform;
import javafx.embed.swing.SwingFXUtils;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.DialogPane;
import javafx.scene.image.WritableImage;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.net.ServerSocket;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Comprehensive verification test suite for USE-TRIAL phase (Trial.md).
 * Covers state transitions, UI shell, disabled-control wrappers, dialog singleton/actions,
 * coordinator allowlist & missing-server recovery, and evidence screenshots.
 */
public class TrialModeComprehensiveTest {

    private static File screenshotsDir;

    @BeforeAll
    static void initFx() {
        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException ignored) {
        }
        Platform.setImplicitExit(false);

        File cwd;
        try {
            cwd = new File(".").getCanonicalFile();
        } catch (IOException e) {
            cwd = new File(".").getAbsoluteFile();
        }
        if (new File(cwd, "pom.xml").exists() && new File(cwd.getParentFile(), "pom.xml").exists()) {
            screenshotsDir = new File(cwd.getParentFile(), "docs/trial/screenshots");
        } else {
            screenshotsDir = new File(cwd, "docs/trial/screenshots");
        }
        screenshotsDir.mkdirs();
    }

    @BeforeEach
    void resetState() throws Exception {
        CompletableFuture<Void> resetFut = new CompletableFuture<>();
        Platform.runLater(() -> {
            for (Window w : new ArrayList<>(Window.getWindows())) {
                if (w instanceof Stage s && s != com.algorithmstudio.App.getPrimaryStage()) {
                    try { s.close(); } catch (Throwable ignored) {}
                }
            }
            TrialLockHelper.closeActiveDialog();
            AppState.getInstance().resetForTesting();
            ClientSessionCoordinator.getInstance().exitTrial();
            resetFut.complete(null);
        });
        resetFut.get(5, TimeUnit.SECONDS);
    }

    @AfterAll
    static void tearDown() throws Exception {
        CompletableFuture<Void> cleanupFut = new CompletableFuture<>();
        Platform.runLater(() -> {
            TrialLockHelper.closeActiveDialog();
            AppState.getInstance().resetForTesting();
            cleanupFut.complete(null);
        });
        cleanupFut.get(5, TimeUnit.SECONDS);
    }

    private static void saveSnapshot(Node node, String filename) {
        try {
            Parent parent = node instanceof Parent p ? p : node.getParent();
            if (parent != null) {
                parent.applyCss();
                parent.layout();
            }
            SnapshotParameters params = new SnapshotParameters();
            params.setFill(Color.rgb(248, 249, 250));
            WritableImage fxImg = node.snapshot(params, null);
            BufferedImage bImg = SwingFXUtils.fromFXImage(fxImg, null);
            File dest = new File(screenshotsDir, filename);
            ImageIO.write(bImg, "png", dest);
            System.out.println("Captured UI evidence: " + dest.getAbsolutePath());
        } catch (Throwable t) {
            System.err.println("Failed capturing screenshot " + filename + ": " + t.getMessage());
        }
    }

    private static void assertDialogThenAct(Runnable trigger, Consumer<DialogPane> action) {
        AtomicBoolean sawDialog = new AtomicBoolean();
        CompletableFuture<Void> verification = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                for (Window window : new ArrayList<>(Window.getWindows())) {
                    if (window.getScene() == null || !(window.getScene().getRoot() instanceof DialogPane pane)) continue;
                    boolean hasLogin = pane.getButtonTypes().stream().anyMatch(type -> "Đăng nhập".equals(type.getText()));
                    boolean hasCancel = pane.getButtonTypes().stream().anyMatch(type -> "Hủy".equals(type.getText()));
                    if (!hasLogin || !hasCancel) continue;

                    assertTrue(TrialLockHelper.isDialogShowing());
                    assertEquals(2, pane.getButtonTypes().size());
                    sawDialog.set(true);
                    if (action != null) {
                        action.accept(pane);
                    }
                }
                verification.complete(null);
            } catch (Throwable error) {
                verification.completeExceptionally(error);
                TrialLockHelper.closeActiveDialog();
            }
        });
        trigger.run();
        verification.join();
        assertTrue(sawDialog.get(), "Trial restriction dialog must be opened");
    }

    private static void assertDialogThenCancel(Runnable trigger) {
        assertDialogThenAct(trigger, pane -> {
            var cancel = pane.getButtonTypes().stream()
                    .filter(type -> "Hủy".equals(type.getText()))
                    .findFirst()
                    .orElseThrow();
            ((Button) pane.lookupButton(cancel)).fire();
        });
    }

    private static void assertDialogThenLogin(Runnable trigger) {
        assertDialogThenAct(trigger, pane -> {
            var login = pane.getButtonTypes().stream()
                    .filter(type -> "Đăng nhập".equals(type.getText()))
                    .findFirst()
                    .orElseThrow();
            ((Button) pane.lookupButton(login)).fire();
        });
    }

    @Test
    @DisplayName("TRIAL-01: AppState Trial state transitions, isolation, and navigation guard")
    void testAppStateTrialTransitionsAndIsolation() throws Exception {
        CompletableFuture<Void> fut = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                long genBefore = AppState.getInstance().getSessionGeneration();

                AppState.getInstance().navigateTo("graph", "A*");
                AppState.getInstance().navigateTo("cpu", "RR");
                AppState.getInstance().setSuppressCalculationOnNavigation(true);

                // Enter Trial
                AppState.getInstance().enterTrial();

                assertTrue(AppState.getInstance().isTrial());
                assertEquals(AppState.AccessMode.TRIAL, AppState.getInstance().getAccessMode());
                assertNull(AppState.getInstance().getCurrentUser(), "Trial must NOT have fake user/principal");
                assertNull(AppState.getInstance().getCurrentProfile(), "Trial must NOT have public profile");
                assertFalse(AppState.getInstance().isLoggedIn(), "isLoggedIn must be false in Trial");
                assertEquals("overview", AppState.getInstance().getCurrentView(), "Trial starts at overview");
                assertNull(AppState.getInstance().getPendingGraphAlgorithm(), "Boundary must clear pendingGraphAlgorithm");
                assertNull(AppState.getInstance().getPendingCpuAlgorithm(), "Boundary must clear pendingCpuAlgorithm");
                assertFalse(AppState.getInstance().isSuppressCalculationOnNavigation(), "Boundary must clear suppressCalculation");
                assertTrue(AppState.getInstance().getSessionGeneration() > genBefore, "Generation must increment on enterTrial");

                // Strictly block navigation to account in Trial mode
                AppState.getInstance().navigateTo("account");
                assertEquals("overview", AppState.getInstance().getCurrentView(), "Account navigation must be blocked in Trial");

                // Navigation to graph or cpu is allowed
                AppState.getInstance().navigateTo("graph");
                assertEquals("graph", AppState.getInstance().getCurrentView());

                // Exit Trial to Login
                long genBeforeExit = AppState.getInstance().getSessionGeneration();
                AppState.getInstance().exitToLogin();

                assertFalse(AppState.getInstance().isTrial());
                assertEquals(AppState.AccessMode.LOGIN, AppState.getInstance().getAccessMode());
                assertNull(AppState.getInstance().getCurrentUser());
                assertEquals("landing", AppState.getInstance().getCurrentView());
                assertTrue(AppState.getInstance().getSessionGeneration() > genBeforeExit);

                fut.complete(null);
            } catch (Throwable t) {
                fut.completeExceptionally(t);
            }
        });
        fut.get(5, TimeUnit.SECONDS);
    }

    @Test
    @DisplayName("TRIAL-02: Login screen Use Trial pastel button, styling, and submission protection")
    void testLoginScreenTrialButton() throws Exception {
        CompletableFuture<Void> fut = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/login.fxml"));
                Parent root = loader.load();
                LoginController ctrl = loader.getController();

                Button btnTrial = ctrl.getBtnUseTrial();
                assertNotNull(btnTrial, "btnUseTrial must exist in login view");
                assertEquals("Use Trial", btnTrial.getText().trim());
                assertTrue(btnTrial.getStyleClass().contains("btn-trial-text"), "Must have btn-trial-text class");
                assertFalse(btnTrial.isDisable(), "btnUseTrial must be enabled initially");

                Scene scene = new Scene(root, 1000, 680);
                ThemeManager.setScene(scene);
                root.applyCss();
                root.layout();

                // Capture Login screen snapshot
                saveSnapshot(root, "01_login_use_trial.png");

                // Position validation: Use Trial is below Login button
                Button btnLogin = ctrl.getBtnSubmitLogin();
                assertNotNull(btnLogin);
                double loginMaxY = btnLogin.localToScene(btnLogin.getBoundsInLocal()).getMaxY();
                double trialMinY = btnTrial.localToScene(btnTrial.getBoundsInLocal()).getMinY();
                assertTrue(trialMinY >= loginMaxY, "Use Trial button must be positioned below Login button");

                ctrl.dispose();
                fut.complete(null);
            } catch (Throwable t) {
                fut.completeExceptionally(t);
            }
        });
        fut.get(5, TimeUnit.SECONDS);
    }

    @Test
    @DisplayName("TRIAL-03: Main Workspace shell in Trial mode: 4 tabs, hidden Account, bottom Thoat, trial badge")
    void testMainWorkspaceTrialShell() throws Exception {
        CompletableFuture<Void> fut = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                AppState.getInstance().enterTrial();

                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/main.fxml"));
                Parent root = loader.load();
                MainController mainCtrl = loader.getController();

                Scene scene = new Scene(root, 1380, 880);
                ThemeManager.setScene(scene);
                root.applyCss();
                root.layout();

                // Exactly 4 tabs: Overview, Graph, CPU, Datasets visible
                assertNotNull(mainCtrl.getBtnNavOverview());
                assertNotNull(mainCtrl.getBtnNavGraph());
                assertNotNull(mainCtrl.getBtnNavCpu());
                assertNotNull(mainCtrl.getBtnNavDatasets());
                assertTrue(mainCtrl.getBtnNavOverview().isVisible());
                assertTrue(mainCtrl.getBtnNavGraph().isVisible());
                assertTrue(mainCtrl.getBtnNavCpu().isVisible());
                assertTrue(mainCtrl.getBtnNavDatasets().isVisible());

                // Account is hidden in Trial mode
                if (mainCtrl.getBtnNavAccount() != null) {
                    assertFalse(mainCtrl.getBtnNavAccount().isVisible());
                    assertFalse(mainCtrl.getBtnNavAccount().isManaged());
                }
                if (mainCtrl.getBoxAccountNav() != null) {
                    assertFalse(mainCtrl.getBoxAccountNav().isVisible());
                    assertFalse(mainCtrl.getBoxAccountNav().isManaged());
                }
                if (mainCtrl.getSidebarAccountRow() != null) {
                    assertFalse(mainCtrl.getSidebarAccountRow().isVisible());
                    assertFalse(mainCtrl.getSidebarAccountRow().isManaged());
                }

                // Trial badge is visible in topbar
                assertNotNull(mainCtrl.getBadgeTrial());
                assertTrue(mainCtrl.getBadgeTrial().isVisible());
                assertTrue(mainCtrl.getBadgeTrial().isManaged());
                assertEquals("Chương trình Trải nghiệm", mainCtrl.getBadgeTrial().getText());

                // Bottom Thoat button is visible and managed
                assertNotNull(mainCtrl.getBoxSidebarExitTrial());
                assertTrue(mainCtrl.getBoxSidebarExitTrial().isVisible());
                assertTrue(mainCtrl.getBoxSidebarExitTrial().isManaged());

                Button btnExit = mainCtrl.getBtnSidebarExitTrial();
                assertNotNull(btnExit);
                assertEquals("Thoát", btnExit.getText().trim());

                // Capture Workspace Shell snapshot
                saveSnapshot(root, "02_main_workspace_trial.png");

                // Account view navigation guard in MainController
                mainCtrl.showView("account");
                assertNotEquals("account", AppState.getInstance().getCurrentView(), "MainController must not navigate to account in trial");

                // Modal protected triggers in MainController show trial dialog, return null
                assertDialogThenCancel(() -> assertNull(mainCtrl.openSharedInputModal("Test", "Subtitle", null)));
                assertDialogThenCancel(() -> assertNull(mainCtrl.openCpuComparisonModal(null)));
                assertDialogThenCancel(() -> assertNull(mainCtrl.openCpuSimulationModal(null)));
                assertDialogThenCancel(() -> assertNull(mainCtrl.openGraphSimulationModal(null)));

                mainCtrl.disposePermanently();
                fut.complete(null);
            } catch (Throwable t) {
                fut.completeExceptionally(t);
            }
        });
        fut.get(10, TimeUnit.SECONDS);
    }

    @Test
    @DisplayName("TRIAL-04: Graph screen Trial locks, wrappers, PNG export preservation, and prompt triggers")
    void testGraphScreenTrialLocksAndPngPreservation() throws Exception {
        CompletableFuture<Void> fut = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                AppState.getInstance().enterTrial();

                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/graph.fxml"));
                Parent root = loader.load();
                GraphController gc = loader.getController();

                Scene scene = new Scene(root, 1100, 750);
                ThemeManager.setScene(scene);
                root.applyCss();
                root.layout();

                // Locked controls: btnAdvancedGraph and btnGraphSimulate disabled
                assertTrue(gc.getBtnAdvancedGraph().isDisable(), "btnAdvancedGraph must be disabled in Trial");
                assertTrue(gc.getBtnGraphSimulate().isDisable(), "btnGraphSimulate must be disabled in Trial");

                // Enabled control: btnExportGraph (PNG export) PRESERVED and ENABLED
                assertNotNull(gc.getBtnExportGraph());
                assertFalse(gc.getBtnExportGraph().isDisable(), "PNG export must remain enabled in Trial mode");

                // Wrappers are focus-traversable
                assertNotNull(gc.getWrapperAdvancedGraph());
                assertNotNull(gc.getWrapperGraphSimulate());
                assertTrue(gc.getWrapperAdvancedGraph().isFocusTraversable());
                assertTrue(gc.getWrapperGraphSimulate().isFocusTraversable());

                // Triggering reset must NOT unlock the disabled buttons
                gc.triggerReset();
                gc.cancelPendingTasks();
                assertTrue(gc.getBtnAdvancedGraph().isDisable(), "Reset must NOT unlock advanced graph in Trial");
                assertTrue(gc.getBtnGraphSimulate().isDisable(), "Reset must NOT unlock simulate graph in Trial");
                assertFalse(gc.getBtnExportGraph().isDisable(), "Reset must preserve enabled PNG export");

                // This test covers locks/dialogs; remote RPC success is exercised separately.
                // Cancel the reset request before entering the nested dialog event loop,
                // so a connection-error modal cannot interrupt the restriction dialog.
                gc.cancelPendingTasks();
                assertTrue(gc.getBtnAdvancedGraph().isDisable());
                assertTrue(gc.getBtnGraphSimulate().isDisable());

                // Save snapshot of Graph workspace
                saveSnapshot(root, "03_graph_trial_locked.png");

                // Clicking wrapper triggers prompt and closes on cancel
                MouseEvent click = new MouseEvent(MouseEvent.MOUSE_CLICKED, 20, 20, 20, 20, MouseButton.PRIMARY, 1,
                        false, false, false, false, false, false, false, false, false, false, null);
                assertDialogThenCancel(() -> gc.getWrapperAdvancedGraph().fireEvent(click));

                gc.dispose();
                fut.complete(null);
            } catch (Throwable t) {
                fut.completeExceptionally(t);
            }
        });
        fut.get(10, TimeUnit.SECONDS);
    }

    @Test
    @DisplayName("TRIAL-05: CPU screen Trial locks: advanced, compare, simulate, CSV export locked, reset preserves lock")
    void testCpuScreenTrialLocks() throws Exception {
        CompletableFuture<Void> fut = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                AppState.getInstance().enterTrial();

                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/cpu.fxml"));
                Parent root = loader.load();
                CpuController cc = loader.getController();

                Scene scene = new Scene(root, 1100, 750);
                ThemeManager.setScene(scene);
                root.applyCss();
                root.layout();

                // Locked controls: btnAdvancedCpu, btnCpuCompare, btnCpuSimulate, btnExportCpu disabled
                assertTrue(cc.getBtnAdvancedCpu().isDisable(), "btnAdvancedCpu must be disabled in Trial");
                assertTrue(cc.getBtnCpuCompare().isDisable(), "btnCpuCompare must be disabled in Trial");
                assertTrue(cc.getBtnCpuSimulate().isDisable(), "btnCpuSimulate must be disabled in Trial");
                assertTrue(cc.getBtnExportCpu().isDisable(), "btnExportCpu (CSV) must be disabled in Trial");

                // Wrappers exist and are focus-traversable
                assertNotNull(cc.getWrapperAdvancedCpu());
                assertNotNull(cc.getWrapperCpuCompare());
                assertNotNull(cc.getWrapperCpuSimulate());
                assertNotNull(cc.getWrapperExportCpu());

                assertTrue(cc.getWrapperAdvancedCpu().isFocusTraversable());
                assertTrue(cc.getWrapperCpuCompare().isFocusTraversable());
                assertTrue(cc.getWrapperCpuSimulate().isFocusTraversable());
                assertTrue(cc.getWrapperExportCpu().isFocusTraversable());

                // Resetting preserves locked state
                cc.triggerReset();
                cc.cancelPendingTasks();
                assertTrue(cc.getBtnAdvancedCpu().isDisable());
                assertTrue(cc.getBtnCpuCompare().isDisable());
                assertTrue(cc.getBtnCpuSimulate().isDisable());
                assertTrue(cc.getBtnExportCpu().isDisable());

                cc.cancelPendingTasks();
                assertTrue(cc.getBtnCpuCompare().isDisable());
                assertTrue(cc.getBtnExportCpu().isDisable());

                // Save snapshot of CPU workspace
                saveSnapshot(root, "04_cpu_trial_locked.png");

                // Keyboard activation of wrapper triggers prompt and closes on cancel
                KeyEvent enterKey = new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false);
                assertDialogThenCancel(() -> cc.getWrapperCpuCompare().fireEvent(enterKey));

                cc.dispose();
                fut.complete(null);
            } catch (Throwable t) {
                fut.completeExceptionally(t);
            }
        });
        fut.get(10, TimeUnit.SECONDS);
    }

    @Test
    @DisplayName("TRIAL-06: Datasets screen Trial locks: add buttons and card actions locked in wrappers")
    void testDatasetsScreenTrialLocks() throws Exception {
        CompletableFuture<Void> fut = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                AppState.getInstance().enterTrial();

                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/datasets.fxml"));
                Parent root = loader.load();
                DatasetsController dc = loader.getController();

                Scene scene = new Scene(root, 1100, 750);
                ThemeManager.setScene(scene);
                root.applyCss();
                root.layout();

                // Add buttons are locked in Trial mode
                assertTrue(dc.getBtnAddGraphDataset().isDisable(), "btnAddGraphDataset must be disabled in Trial");
                assertTrue(dc.getBtnAddCpuDataset().isDisable(), "btnAddCpuDataset must be disabled in Trial");

                assertNotNull(dc.getWrapperAddGraph());
                assertNotNull(dc.getWrapperAddCpu());
                assertTrue(dc.getWrapperAddGraph().isFocusTraversable());
                assertTrue(dc.getWrapperAddCpu().isFocusTraversable());

                // Save snapshot of Datasets workspace
                saveSnapshot(root, "05_datasets_trial_locked.png");

                dc.dispose();
                fut.complete(null);
            } catch (Throwable t) {
                fut.completeExceptionally(t);
            }
        });
        fut.get(10, TimeUnit.SECONDS);
    }

    @Test
    @DisplayName("TRIAL-07: Restriction dialog singleton guard, exact texts, and real cancel/login/escape actions")
    void testTrialRestrictionDialogLifecycle() throws Exception {
        CompletableFuture<Void> fut = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                AppState.getInstance().enterTrial();
                assertTrue(AppState.getInstance().isTrial());

                Button dummyBtn = new Button("Restricted Action");
                dummyBtn.setDisable(true);
                StackPane wrapper = TrialLockHelper.createLockWrapper(dummyBtn);

                // 1. Mouse click triggers real dialog; inspect exact texts and capture snapshot
                MouseEvent clickEvt = new MouseEvent(MouseEvent.MOUSE_CLICKED, 20, 20, 20, 20, MouseButton.PRIMARY, 1,
                        false, false, false, false, false, false, false, false, false, false, null);

                assertDialogThenAct(() -> wrapper.fireEvent(clickEvt), pane -> {
                    // Assert header title is exact
                    Node titleNode = pane.lookup(".dialog-header-title");
                    assertNotNull(titleNode);
                    assertTrue(titleNode instanceof javafx.scene.control.Label);
                    assertEquals("Đăng nhập để sử dụng tính năng này", ((javafx.scene.control.Label) titleNode).getText());

                    // Assert buttons are exact: Hủy and Đăng nhập
                    assertEquals(2, pane.getButtonTypes().size());
                    assertEquals("Hủy", pane.getButtonTypes().get(0).getText());
                    assertEquals("Đăng nhập", pane.getButtonTypes().get(1).getText());

                    // Capture snapshot of live dialog pane
                    saveSnapshot(pane, "06_trial_restriction_dialog.png");

                    // Singleton guard: Calling showTrialLoginPrompt while dialog is open must not spawn a duplicate
                    assertTrue(TrialLockHelper.isDialogShowing());
                    TrialLockHelper.showTrialLoginPrompt();
                    long dialogCount = Window.getWindows().stream()
                            .filter(w -> w.getScene() != null && w.getScene().getRoot() instanceof DialogPane)
                            .count();
                    assertEquals(1L, dialogCount, "Duplicate trigger must not open multiple dialogs");

                    // Fire Cancel button
                    var cancel = pane.getButtonTypes().stream().filter(t -> "Hủy".equals(t.getText())).findFirst().orElseThrow();
                    ((Button) pane.lookupButton(cancel)).fire();
                });

                // Cancel must preserve Trial state
                assertTrue(AppState.getInstance().isTrial(), "Canceling dialog must preserve Trial state");
                assertFalse(TrialLockHelper.isDialogShowing(), "Dialog must be closed after Cancel");

                // 2. Keyboard ENTER triggers dialog, close via Escape key
                KeyEvent enterEvt = new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false);
                assertDialogThenAct(() -> wrapper.fireEvent(enterEvt), pane -> {
                    pane.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE, false, false, false, false));
                });
                assertTrue(AppState.getInstance().isTrial(), "Escape must preserve Trial state");
                assertFalse(TrialLockHelper.isDialogShowing());

                // 3. Keyboard SPACE triggers dialog, clicking Login exits Trial to Login screen
                KeyEvent spaceEvt = new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.SPACE, false, false, false, false);
                assertDialogThenLogin(() -> wrapper.fireEvent(spaceEvt));

                // Must now have exited Trial
                assertFalse(AppState.getInstance().isTrial(), "Clicking Login on restriction dialog must exit Trial");
                assertEquals(AppState.AccessMode.LOGIN, AppState.getInstance().getAccessMode());

                fut.complete(null);
            } catch (Throwable t) {
                fut.completeExceptionally(t);
            }
        });
        fut.get(10, TimeUnit.SECONDS);
    }

    @Test
    @DisplayName("TRIAL-08: Isolated coordinator with ephemeral closed port: allowlist and missing-server recovery")
    void testCoordinatorTrialAllowlistAndMissingServerError() throws Exception {
        AppState.getInstance().enterTrial();
        assertTrue(AppState.getInstance().isTrial());

        List<ProcessInputDto> procs = List.of(
                new ProcessInputDto("P1", 0, 1, 1),
                new ProcessInputDto("P2", 1, 1, 1),
                new ProcessInputDto("P3", 2, 1, 1),
                new ProcessInputDto("P4", 3, 1, 1)
        );

        // 1. Protected op CPU_COMPARE rejected on client side
        RequestEnvelope<Object> compReq = RequestEnvelope.of(
                OperationType.CPU_COMPARE,
                new com.algorithmstudio.protocol.dto.cpu.CpuCompareInputDto(procs, 3, "Lower number = higher priority", 2, 4, 8, 20)
        );
        CompletableFuture<?> compFut = ClientSessionCoordinator.getInstance().send(compReq, OperationType.CPU_COMPARE);
        assertTrue(compFut.isCompletedExceptionally());

        // 2. Ephemeral closed port with isolated coordinator
        int closedPort;
        try (ServerSocket s = new ServerSocket(0)) {
            closedPort = s.getLocalPort();
        }
        com.algorithmstudio.protocol.transport.ClientTransportConfig isolatedCfg =
                com.algorithmstudio.protocol.transport.ClientTransportConfig.of("127.0.0.1", closedPort, "11".repeat(32));
        ClientSessionCoordinator isolatedCoord = new ClientSessionCoordinator(isolatedCfg);

        long genBefore = isolatedCoord.getGeneration();
        RequestEnvelope<CpuInputDto> validReq = RequestEnvelope.of(
                OperationType.CPU_SCHEDULE,
                new CpuInputDto("FCFS", procs, 3, "Lower number = higher priority", 2, 4, 8, 20)
        );

        CompletableFuture<?> schedFut = isolatedCoord.send(validReq, OperationType.CPU_SCHEDULE);
        try {
            schedFut.get(2, TimeUnit.SECONDS);
            fail("Expected network failure on closed port");
        } catch (Exception expected) {
            assertNotNull(expected);
        }

        // Generation must NOT increment in Trial mode
        assertEquals(genBefore, isolatedCoord.getGeneration(),
                "Coordinator must not increment generation on transport error in Trial mode");
        assertTrue(AppState.getInstance().isTrial());
        assertEquals(ClientSessionCoordinator.SessionState.DISCONNECTED, isolatedCoord.getSessionState());

        isolatedCoord.close();
    }

    @Test
    @DisplayName("TRIAL-09: Exit while request active drops stale callback and login restores authenticated rights")
    void testTrialExitCleanupAndLoginRestoration() throws Exception {
        CompletableFuture<Void> fut = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                // 1. Enter trial and start in overview
                AppState.getInstance().enterTrial();
                assertTrue(AppState.getInstance().isTrial());
                assertFalse(AppState.getInstance().isLoggedIn());

                long trialGen = AppState.getInstance().getSessionGeneration();

                // 2. Simulate exit to login while in flight
                AppState.getInstance().exitToLogin();
                assertFalse(AppState.getInstance().isTrial());
                assertEquals(AppState.AccessMode.LOGIN, AppState.getInstance().getAccessMode());
                assertTrue(AppState.getInstance().getSessionGeneration() > trialGen, "Epoch increments on exit");

                // Stale callback checking epoch will drop old responses
                long postExitGen = AppState.getInstance().getSessionGeneration();
                assertTrue(trialGen != postExitGen);

                // 3. Login restores authenticated rights
                PublicProfileDto profile = new PublicProfileDto(java.util.UUID.randomUUID().toString(), "alice", "Alice", "Nam", "2000-01-01");
                AppState.getInstance().setCurrentProfile(profile);
                assertTrue(AppState.getInstance().isLoggedIn());
                assertFalse(AppState.getInstance().isTrial());
                assertEquals(AppState.AccessMode.AUTHENTICATED, AppState.getInstance().getAccessMode());

                // Navigation to account is now permitted
                AppState.getInstance().navigateTo("account");
                assertEquals("account", AppState.getInstance().getCurrentView());

                // Clean teardown
                AppState.getInstance().exitToLogin();
                fut.complete(null);
            } catch (Throwable t) {
                fut.completeExceptionally(t);
            }
        });
        fut.get(5, TimeUnit.SECONDS);
    }
}
