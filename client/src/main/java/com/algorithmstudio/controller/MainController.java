package com.algorithmstudio.controller;

import com.algorithmstudio.util.TrialLockHelper;

import com.algorithmstudio.model.User;
import com.algorithmstudio.service.remote.ClientSessionCoordinator;
import com.algorithmstudio.util.AppState;
import com.algorithmstudio.util.IconHelper;
import com.algorithmstudio.util.ThemeManager;
import javafx.application.Platform;
import javafx.animation.Animation;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.scene.effect.Effect;
import javafx.scene.effect.GaussianBlur;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.util.Duration;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.fxml.Initializable;
import javafx.geometry.Side;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.*;

import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.util.HashMap;
import java.util.Map;
import java.util.ResourceBundle;

public class MainController implements Initializable {

    // Single Unified Modern Sidebar
    @FXML private VBox sidebar;
    @FXML private HBox sidebarBrand;
    @FXML private ImageView brandLogoView;
    @FXML private Label brandTitle;
    @FXML private VBox brandCopy;
    @FXML private Button btnSidebarToggle;

    @FXML private Button btnNavOverview;
    @FXML private Button btnNavGraph;
    @FXML private Button btnNavCpu;
    @FXML private Button btnNavDatasets;
    @FXML private Button btnNavContributions;
    @FXML private Button btnNavAccount;
    @FXML private VBox boxAccountNav;

    // Bottom Sidebar Account Row
    @FXML private Button sidebarAccountRow;
    @FXML private Label sidebarAvatarText;
    @FXML private VBox sidebarAccountCopy;
    @FXML private Label sidebarAccountName;
    @FXML private StackPane sidebarAccountChevron;

    // Trial Mode Sidebar Exit (TRIAL-04)
    @FXML private VBox boxSidebarExitTrial;
    @FXML private Button btnSidebarExitTrial;

    // Status Bar

    // Topbar
    @FXML private Label pageTitle;
    @FXML private Label badgeTrial;
    @FXML private Button btnThemeToggle;

    // Graph Multi-Workspace Tabs (GRAPH-MULTIWINDOW-01)
    @FXML private HBox graphTabsBar;
    @FXML private HBox graphTabsContainer;
    @FXML private StackPane btnAddGraphWorkspaceWrapper;
    @FXML private Button btnAddGraphWorkspace;
    private GraphWorkspaceManager graphWorkspaceManager;

    // CPU Multi-Workspace Tabs (CPU-MULTIWINDOW-01)
    @FXML private HBox cpuTabsBar;
    @FXML private HBox cpuTabsContainer;
    @FXML private StackPane btnAddCpuWorkspaceWrapper;
    @FXML private Button btnAddCpuWorkspace;
    private CpuWorkspaceManager cpuWorkspaceManager;

    // Primary desktop shell (SIM-APPEARANCE-01)
    @FXML private BorderPane primaryShell;

    // Center content
    @FXML private ScrollPane contentScrollPane;
    @FXML private StackPane contentArea;

    // Modal overlay
    @FXML private StackPane modalOverlay;
    @FXML private StackPane modalCardContainer;

    // Simulation blur backdrop & appearance state (SIM-APPEARANCE-01)
    private static final double SIMULATION_BLUR_RADIUS = 18.0;
    private static final Duration SIMULATION_BLUR_DURATION = Duration.millis(160);
    private Effect previousShellEffect;
    private Timeline simulationBlurTimeline;
    private GaussianBlur simulationBlurEffect;

    private final Map<String, Node> viewCache = new HashMap<>();
    private final Map<String, Object> controllerCache = new HashMap<>();
    private com.algorithmstudio.util.AccountMenuPopup accountMenuPopup;

    private AuthModalController authModalController;
    private Node authModalNode;

    private UpdateModalController updateModalController;
    private Node updateModalNode;

    private ApiModalController apiModalController;
    private Node apiModalNode;

    private PasswordModalController passwordModalController;
    private Node passwordModalNode;

    private SharedInputModalController sharedInputModalController;
    private Node sharedInputModalNode;
    private CpuComparisonModalController cpuComparisonModalController;
    private Node cpuComparisonModalNode;
    private boolean isCpuComparisonModalActive = false;
    private Object cpuComparisonModalOwner;
    private CpuSimulationModalController cpuSimulationModalController;
    private Node cpuSimulationModalNode;
    private boolean isCpuSimulationModalActive = false;
    private Object cpuSimulationModalOwner;
    private GraphSimulationModalController graphSimulationModalController;
    private Node graphSimulationModalNode;
    private boolean isGraphSimulationModalActive = false;
    private Node lastModalTriggerNode;
    private final java.util.List<Button> suspendedDefaultButtons = new java.util.ArrayList<>();

    private boolean userManualSidebarToggle = false;
    private final DoubleProperty sidebarAnimatedWidth = new SimpleDoubleProperty(248);
    private Timeline sidebarTransition;
    private Timeline viewTransition;
    private Node activeView;
    private final java.util.function.Consumer<String> appNavigationListener = this::showView;
    private final java.util.function.Consumer<User> appUserListener = this::syncAccountTrigger;
    private final java.util.function.Consumer<ClientSessionCoordinator.SessionState> sessionStateListener = this::onSessionStateChanged;
    private boolean permanentlyDisposed = false;
    private Timeline logoSpinTimeline;

    public void spinLogo() {
        if (permanentlyDisposed || brandLogoView == null) return;
        if (logoSpinTimeline != null) {
            logoSpinTimeline.stop();
            logoSpinTimeline = null;
        }
        brandLogoView.setRotate(0.0);
        logoSpinTimeline = new Timeline(
            new KeyFrame(Duration.ZERO, new KeyValue(brandLogoView.rotateProperty(), 0.0)),
            new KeyFrame(Duration.millis(400), new KeyValue(brandLogoView.rotateProperty(), 360.0, Interpolator.EASE_BOTH))
        );
        logoSpinTimeline.setOnFinished(e -> {
            if (brandLogoView != null) {
                brandLogoView.setRotate(0.0);
            }
            logoSpinTimeline = null;
        });
        logoSpinTimeline.play();
    }

    public void cancelLogoSpin() {
        if (logoSpinTimeline != null) {
            logoSpinTimeline.stop();
            logoSpinTimeline = null;
        }
        if (brandLogoView != null) {
            brandLogoView.setRotate(0.0);
        }
    }

    public ImageView getBrandLogoView() {
        return brandLogoView;
    }

    public Label getBrandTitle() {
        return brandTitle;
    }

    public Timeline getLogoSpinTimeline() {
        return logoSpinTimeline;
    }

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        // Setup icons for Brand & Sidebar Toggle
        if (sidebar != null) {
            javafx.scene.shape.Rectangle sidebarClip = new javafx.scene.shape.Rectangle();
            sidebarClip.widthProperty().bind(sidebar.widthProperty());
            sidebarClip.heightProperty().bind(sidebar.heightProperty());
            sidebar.setClip(sidebarClip);
            sidebarAnimatedWidth.addListener((obs, oldWidth, newWidth) -> {
                double width = newWidth.doubleValue();
                sidebar.setMinWidth(width);
                sidebar.setPrefWidth(width);
                sidebar.setMaxWidth(width);
            });
        }
        if (brandLogoView != null) {
            try (InputStream stream = getClass().getResourceAsStream("/com/algorithmstudio/images/logo_triangle_32px.png")) {
                if (stream != null) {
                    brandLogoView.setImage(new Image(stream));
                }
            } catch (Exception e) {
                System.err.println("Could not load brand logo: " + e.getMessage());
            }
        }
        if (btnSidebarToggle != null) {
            btnSidebarToggle.setOnAction(e -> toggleSidebar());
            btnSidebarToggle.addEventHandler(KeyEvent.KEY_PRESSED, event -> {
                if (event.getCode() == KeyCode.ENTER) {
                    toggleSidebar();
                    event.consume();
                }
            });
            boolean isCollapsed = AppState.getInstance().isSidebarCollapsed();
            String tip = isCollapsed ? "Mở thanh điều hướng (Ctrl+B)" : "Thu gọn thanh điều hướng (Ctrl+B)";
            btnSidebarToggle.setTooltip(new Tooltip(tip));
            btnSidebarToggle.setAccessibleText(tip);
        }

        // Setup Sidebar Navigation Icons & Actions
        initSidebarNav();
        finishSidebarTransition();

        // Bottom Sidebar Profile Row Action
        if (sidebarAccountRow != null) {
            sidebarAccountRow.setOnAction(e -> showAccountMenu());
        }
        if (sidebarAccountChevron != null) {
            sidebarAccountChevron.getChildren().add(IconHelper.createIcon("chevron-down", 15, "icon-muted"));
        }

        // Topbar Actions
        if (btnThemeToggle != null) {
            boolean isDark = "dark".equalsIgnoreCase(AppState.getInstance().getCurrentTheme());
            btnThemeToggle.setGraphic(IconHelper.createIcon(isDark ? "moon" : "sun", 16, "icon"));
            btnThemeToggle.setOnAction(e -> {
                ThemeManager.toggleTheme();
                boolean darkNow = "dark".equalsIgnoreCase(AppState.getInstance().getCurrentTheme());
                btnThemeToggle.setGraphic(IconHelper.createIcon(darkNow ? "moon" : "sun", 16, "icon"));
                btnThemeToggle.setTooltip(new Tooltip(darkNow ? "Chuyển sang giao diện sáng" : "Chuyển sang giao diện tối"));
            });
        }

        // Modal overlay click outside to close (only if logged in and not locked!)
        modalOverlay.setOnMouseClicked(e -> {
            if (e.getTarget() == modalOverlay) {
                if (isModalDismissLocked()) {
                    return;
                }
                if (AppState.getInstance().isLoggedIn()) {
                    closeModal();
                }
            }
        });

        // Escape key to close modal (only if logged in and not locked!)
        modalOverlay.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ESCAPE) {
                if (isModalDismissLocked()) {
                    e.consume();
                    return;
                }
                if (AppState.getInstance().isLoggedIn()) {
                    closeModal();
                }
            }
        });

        // Block workspace switching during any active modal overlay (GRAPH-MULTIWINDOW-01, CPU-MULTIWINDOW-01)
        modalOverlay.visibleProperty().addListener((obs, oldV, isVisible) -> {
            boolean blocked = isVisible != null && isVisible;
            if (!blocked && (isCpuSimulationModalActive || isGraphSimulationModalActive || simulationBlurEffect != null)) {
                clearSimulationAppearance();
            }
            if (graphWorkspaceManager != null) {
                graphWorkspaceManager.setSwitchingBlocked(blocked);
            }
            if (cpuWorkspaceManager != null) {
                cpuWorkspaceManager.setSwitchingBlocked(blocked);
            }
        });

        // Setup Scene-level event filters: Shortcut+B and responsive width monitoring
        setupSceneListeners();

        // Listen for global navigation events
        AppState.getInstance().addNavigationListener(appNavigationListener);

        // Listen for user changes
        AppState.getInstance().addUserListener(appUserListener);
        syncAccountTrigger(AppState.getInstance().getCurrentUser());

        // Listen for session state changes
        ClientSessionCoordinator.getInstance().addSessionStateListener(sessionStateListener);

        // Setup Trial Mode Sidebar Exit (TRIAL-04)
        if (btnSidebarExitTrial != null) {
            btnSidebarExitTrial.setOnAction(e -> com.algorithmstudio.App.exitTrialToLogin());
        }
        syncTrialModeUi();

        // Preload modals
        initModals();

        // Show default initial view
        // The sample library is small and has no worker side effects. Construct it
        // once with the shell, so leaving Graph/CPU never parses its FXML on click.
        Node datasetsView = loadView("datasets");
        if (datasetsView != null) {
            datasetsView.setVisible(false);
            datasetsView.setManaged(false);
            viewCache.put("datasets", datasetsView);
            contentArea.getChildren().add(datasetsView);
        }

        // Setup Graph Multi-Workspace Manager (GRAPH-MULTIWINDOW-01)
        ensureWorkspaceManager();

        // Setup CPU Multi-Workspace Manager (CPU-MULTIWINDOW-01)
        ensureCpuWorkspaceManager();

        showView("overview");
    }

    public void ensureWorkspaceManager() {
        if (permanentlyDisposed) return;
        if (graphWorkspaceManager == null && contentArea != null) {
            graphWorkspaceManager = new GraphWorkspaceManager(this, contentArea, graphTabsBar, graphTabsContainer, btnAddGraphWorkspace, btnAddGraphWorkspaceWrapper);
            StackPane graphWorkspacesContainer = graphWorkspaceManager.getGraphContainer();
            viewCache.put("graph", graphWorkspacesContainer);
            if (!contentArea.getChildren().contains(graphWorkspacesContainer)) {
                contentArea.getChildren().add(graphWorkspacesContainer);
            }
        }
    }

    public void ensureCpuWorkspaceManager() {
        if (permanentlyDisposed) return;
        if (cpuWorkspaceManager == null && contentArea != null) {
            cpuWorkspaceManager = new CpuWorkspaceManager(this, contentArea, cpuTabsBar, cpuTabsContainer, btnAddCpuWorkspace, btnAddCpuWorkspaceWrapper);
            StackPane cpuWorkspacesContainer = cpuWorkspaceManager.getCpuContainer();
            viewCache.put("cpu", cpuWorkspacesContainer);
            if (!contentArea.getChildren().contains(cpuWorkspacesContainer)) {
                contentArea.getChildren().add(cpuWorkspacesContainer);
            }
        }
    }

    private void initSidebarNav() {
        if (btnNavOverview != null) {
            btnNavOverview.setGraphic(IconHelper.createIcon("blocks", 23, "icon"));
            btnNavOverview.setOnAction(e -> AppState.getInstance().navigateTo("overview"));
        }
        if (btnNavGraph != null) {
            btnNavGraph.setGraphic(IconHelper.createIcon("graph-star", 23, "icon"));
            btnNavGraph.setOnAction(e -> AppState.getInstance().navigateTo("graph"));
        }
        if (btnNavCpu != null) {
            btnNavCpu.setGraphic(IconHelper.createIcon("cog", 23, "icon"));
            btnNavCpu.setOnAction(e -> AppState.getInstance().navigateTo("cpu"));
        }
        if (btnNavDatasets != null) {
            btnNavDatasets.setGraphic(IconHelper.createIcon("database", 23, "icon"));
            btnNavDatasets.setOnAction(e -> AppState.getInstance().navigateTo("datasets"));
        }
        if (btnNavContributions != null) {
            btnNavContributions.setGraphic(IconHelper.createIcon("chart-no-axes-combined", 23, "icon"));
            btnNavContributions.setOnAction(e -> AppState.getInstance().navigateTo("contributions"));
        }
        if (btnNavAccount != null) {
            btnNavAccount.setGraphic(IconHelper.createIcon("user-round", 23, "icon"));
            btnNavAccount.setOnAction(e -> AppState.getInstance().navigateTo("account"));
        }
    }

    private void setupSceneListeners() {
        sidebar.sceneProperty().addListener((obs, oldScene, newScene) -> {
            if (newScene != null) {
                // Shortcut+B toggle
                newScene.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
                    if (event.isShortcutDown() && event.getCode() == KeyCode.B) {
                        toggleSidebar();
                        event.consume();
                    } else if (event.getCode() == KeyCode.ESCAPE && modalOverlay != null && modalOverlay.isVisible()) {
                        if (isModalDismissLocked()) {
                            event.consume();
                            return;
                        }
                        // Accessible Escape key to dismiss active modal if user is authenticated
                        if (AppState.getInstance().isLoggedIn()) {
                            closeModal();
                            event.consume();
                        }
                    }
                });

                // Accessible Modal Focus Trap (prevent focus leaving active modal)
                newScene.focusOwnerProperty().addListener((fObs, oldNode, newNode) -> {
                    if (modalOverlay != null && modalOverlay.isVisible() && newNode != null) {
                        if (!modalCardContainer.getChildren().isEmpty() && !isDescendant(newNode, modalCardContainer)) {
                            Platform.runLater(() -> {
                                if (modalOverlay.isVisible()) focusFirstControl(modalCardContainer);
                            });
                        }
                    }
                });

                // Responsive auto-collapse (below 1080px) & modal dynamic resize
                newScene.widthProperty().addListener((wObs, oldW, newW) -> {
                    if (!userManualSidebarToggle && newW != null) {
                        double width = newW.doubleValue();
                        if (width < 1080 && !AppState.getInstance().isSidebarCollapsed()) {
                            setSidebarState(true);
                        } else if (width >= 1080 && AppState.getInstance().isSidebarCollapsed()) {
                            setSidebarState(false);
                        }
                    }
                    if (modalOverlay != null && modalOverlay.isVisible() && newScene != null) {
                        if (sharedInputModalController != null) {
                            sharedInputModalController.updateModalDimensions(newScene.getWidth(), newScene.getHeight());
                        }
                        if (cpuComparisonModalController != null && isCpuComparisonModalActive) {
                            cpuComparisonModalController.updateModalDimensions(newScene.getWidth(), newScene.getHeight());
                        }
                        if (cpuSimulationModalController != null && isCpuSimulationModalActive) {
                            cpuSimulationModalController.updateModalDimensions(newScene.getWidth(), newScene.getHeight());
                        }
                        if (graphSimulationModalController != null && isGraphSimulationModalActive) {
                            graphSimulationModalController.updateModalDimensions(newScene.getWidth(), newScene.getHeight());
                        }
                    }
                });
                newScene.heightProperty().addListener((hObs, oldH, newH) -> {
                    if (modalOverlay != null && modalOverlay.isVisible() && newScene != null) {
                        if (sharedInputModalController != null) {
                            sharedInputModalController.updateModalDimensions(newScene.getWidth(), newScene.getHeight());
                        }
                        if (cpuComparisonModalController != null && isCpuComparisonModalActive) {
                            cpuComparisonModalController.updateModalDimensions(newScene.getWidth(), newScene.getHeight());
                        }
                        if (cpuSimulationModalController != null && isCpuSimulationModalActive) {
                            cpuSimulationModalController.updateModalDimensions(newScene.getWidth(), newScene.getHeight());
                        }
                        if (graphSimulationModalController != null && isGraphSimulationModalActive) {
                            graphSimulationModalController.updateModalDimensions(newScene.getWidth(), newScene.getHeight());
                        }
                    }
                });

                attachWindowListeners(newScene.getWindow());
                newScene.windowProperty().addListener((wObs, oldW, newW) -> attachWindowListeners(newW));
            } else if (oldScene != null && newScene == null) {
                disposePermanently();
            }
        });
    }

    private boolean suppressAlertsForTesting = false;

    public void setSuppressAlertsForTesting(boolean suppress) {
        this.suppressAlertsForTesting = suppress;
    }

    public boolean isSuppressAlertsForTesting() {
        return suppressAlertsForTesting;
    }

    public boolean hasAnyUnsavedChanges() {
        if (graphWorkspaceManager != null) {
            for (GraphWorkspace ws : graphWorkspaceManager.getWorkspaces()) {
                if (ws.getController() != null && ws.getController().getDatasetCoordinator() != null) {
                    if (ws.getController().getDatasetCoordinator().hasUnsavedChanges()) {
                        return true;
                    }
                }
            }
        }
        if (cpuWorkspaceManager != null) {
            for (CpuWorkspace ws : cpuWorkspaceManager.getWorkspaces()) {
                if (ws.getController() != null && ws.getController().getDatasetCoordinator() != null) {
                    if (ws.getController().getDatasetCoordinator().hasUnsavedChanges()) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private void attachWindowListeners(javafx.stage.Window window) {
        if (window != null) {
            window.setOnHidden(we -> {
                finishSidebarTransition();
                finishViewTransition();
                cancelLogoSpin();
                if (isGraphSimulationModalActive || isCpuSimulationModalActive || isCpuComparisonModalActive) {
                    closeModal();
                }
            });
            window.setOnCloseRequest(we -> {
                if (hasAnyUnsavedChanges() && !suppressAlertsForTesting) {
                    javafx.scene.control.Alert confirm = com.algorithmstudio.util.DialogHelper.createConfirmation(
                            "Xác nhận thoát",
                            "Thay đổi chưa lưu",
                            "Có các thay đổi chưa được lưu lên máy chủ trong các không gian làm việc. Bạn có chắc muốn thoát ứng dụng và bỏ qua thay đổi?",
                            "Thoát",
                            true,
                            window
                    );
                    java.util.Optional<javafx.scene.control.ButtonType> result = confirm.showAndWait();
                    if (result.isEmpty() || result.get().getButtonData() != javafx.scene.control.ButtonBar.ButtonData.OK_DONE) {
                        we.consume();
                        return;
                    }
                }
                disposePermanently();
            });
        }
    }

    public synchronized void disposePermanently() {
        if (permanentlyDisposed) {
            return;
        }
        permanentlyDisposed = true;
        finishSidebarTransition();
        finishViewTransition();
        activeView = null;
        cancelLogoSpin();
        com.algorithmstudio.util.TrialLockHelper.closeActiveDialog();

        // Hide, dispose and clear Account Menu popup
        if (accountMenuPopup != null) {
            accountMenuPopup.dispose();
            accountMenuPopup = null;
        }

        // Unregister AppState listeners
        AppState.getInstance().removeNavigationListener(appNavigationListener);
        AppState.getInstance().removeUserListener(appUserListener);
        ClientSessionCoordinator.getInstance().removeSessionStateListener(sessionStateListener);

        // Permanently shutdown Graph Simulation modal
        if (graphSimulationModalController != null) {
            graphSimulationModalController.shutdown();
            isGraphSimulationModalActive = false;
        }

        // Close other simulation modals if active
        if (cpuComparisonModalController != null && isCpuComparisonModalActive) {
            cpuComparisonModalController.cancelAndClose();
            isCpuComparisonModalActive = false;
        }
        if (cpuSimulationModalController != null && isCpuSimulationModalActive) {
            cpuSimulationModalController.cancelAndClose();
            isCpuSimulationModalActive = false;
        }
        clearSimulationAppearance();
        if (passwordModalController != null) {
            passwordModalController.dispose();
        }

        // Clean up all Graph Multi-Workspaces (GRAPH-MULTIWINDOW-01)
        if (graphWorkspaceManager != null) {
            graphWorkspaceManager.disposeAll();
        }

        // Clean up all CPU Multi-Workspaces (CPU-MULTIWINDOW-01)
        if (cpuWorkspaceManager != null) {
            cpuWorkspaceManager.disposeAll();
        }

        // Clean up cached controllers (avoid double-dispose active controller already disposed by manager.disposeAll)
        for (java.util.Map.Entry<String, Object> entry : controllerCache.entrySet()) {
            if ("graph".equalsIgnoreCase(entry.getKey()) || "cpu".equalsIgnoreCase(entry.getKey())) {
                continue; // Already disposed by manager.disposeAll()
            }
            Object ctrl = entry.getValue();
            if (ctrl instanceof GraphController gc) {
                gc.dispose();
            }
            if (ctrl instanceof CpuController cc) {
                cc.dispose();
            }
            if (ctrl instanceof DatasetsController dc) {
                dc.dispose();
            }
            if (ctrl instanceof ContributionsController cc) {
                cc.dispose();
            }
            if (ctrl instanceof AccountController ac) {
                ac.dispose();
            }
        }
        controllerCache.clear();

        // Clear modal overlay container
        if (modalCardContainer != null) {
            modalCardContainer.getChildren().clear();
        }
        if (modalOverlay != null) {
            modalOverlay.setVisible(false);
            modalOverlay.setManaged(false);
        }
        restoreDefaultButtons();
    }

    private boolean isDescendant(Node node, Node parent) {
        while (node != null) {
            if (node == parent) return true;
            node = node.getParent();
        }
        return false;
    }

    private boolean focusFirstControl(Parent parent) {
        for (Node child : parent.getChildrenUnmodifiable()) {
            if (child.isFocusTraversable() && !child.isDisable() && (child instanceof Control)) {
                child.requestFocus();
                return true;
            }
            if (child instanceof Parent p) {
                if (focusFirstControl(p)) return true;
            }
        }
        return false;
    }

    private void initModals() {
        try {
            FXMLLoader authLoader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/auth_modal.fxml"));
            authModalNode = authLoader.load();
            authModalController = authLoader.getController();
            authModalController.setOnCloseCallback(this::closeModal);

            FXMLLoader updateLoader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/update_modal.fxml"));
            updateModalNode = updateLoader.load();
            updateModalController = updateLoader.getController();
            updateModalController.setOnCloseCallback(this::closeModal);

            FXMLLoader apiLoader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/api_modal.fxml"));
            apiModalNode = apiLoader.load();
            apiModalController = apiLoader.getController();
            apiModalController.setOnCloseCallback(this::closeModal);

            FXMLLoader sharedInputLoader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/shared_input_modal_shell.fxml"));
            sharedInputModalNode = sharedInputLoader.load();
            sharedInputModalController = sharedInputLoader.getController();
            sharedInputModalController.setOnCloseCallback(this::closeModal);

            FXMLLoader passwordLoader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/password_modal.fxml"));
            passwordModalNode = passwordLoader.load();
            passwordModalController = passwordLoader.getController();
            passwordModalController.setOnCloseCallback(this::closeModal);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    public void showView(String viewId) {
        if (permanentlyDisposed) return;
        if (AppState.getInstance().isTrial() && "account".equalsIgnoreCase(viewId)) {
            return;
        }
        if (isCpuComparisonModalActive || isCpuSimulationModalActive || isGraphSimulationModalActive) {
            closeModal();
        }

        // Reset sidebar nav button active states
        if (btnNavOverview != null) btnNavOverview.getStyleClass().remove("nav-button-active");
        if (btnNavGraph != null) btnNavGraph.getStyleClass().remove("nav-button-active");
        if (btnNavCpu != null) btnNavCpu.getStyleClass().remove("nav-button-active");
        if (btnNavDatasets != null) btnNavDatasets.getStyleClass().remove("nav-button-active");
        if (btnNavContributions != null) btnNavContributions.getStyleClass().remove("nav-button-active");
        if (btnNavAccount != null) btnNavAccount.getStyleClass().remove("nav-button-active");

        String currentNavTitle;

        switch (viewId.toLowerCase()) {
            case "graph" -> {
                if (btnNavGraph != null) btnNavGraph.getStyleClass().add("nav-button-active");
                currentNavTitle = "Đường đi ngắn nhất";
            }
            case "cpu" -> {
                if (btnNavCpu != null) btnNavCpu.getStyleClass().add("nav-button-active");
                currentNavTitle = "Lập lịch CPU";
            }
            case "datasets" -> {
                if (btnNavDatasets != null) btnNavDatasets.getStyleClass().add("nav-button-active");
                currentNavTitle = "Bộ dữ liệu";
            }
            case "contributions" -> {
                if (btnNavContributions != null) btnNavContributions.getStyleClass().add("nav-button-active");
                currentNavTitle = "Cống hiến";
            }
            case "account" -> {
                if (btnNavAccount != null) btnNavAccount.getStyleClass().add("nav-button-active");
                currentNavTitle = "Tài khoản";
            }
            case "overview", "landing" -> {
                if (btnNavOverview != null) btnNavOverview.getStyleClass().add("nav-button-active");
                currentNavTitle = "Tổng quan";
            }
            default -> {
                if (btnNavOverview != null) btnNavOverview.getStyleClass().add("nav-button-active");
                currentNavTitle = "Tổng quan";
            }
        }

        if (pageTitle != null) {
            pageTitle.setText(currentNavTitle);
        }

        boolean isGraph = "graph".equalsIgnoreCase(viewId);
        if (graphWorkspaceManager != null) {
            graphWorkspaceManager.setTabsBarVisible(isGraph);
        }
        boolean isCpu = "cpu".equalsIgnoreCase(viewId);
        if (cpuWorkspaceManager != null) {
            cpuWorkspaceManager.setTabsBarVisible(isCpu);
        }

        Node viewNode = viewCache.computeIfAbsent(viewId.toLowerCase(), this::loadView);
        if (viewNode != null) {
            boolean changedView = activeView != viewNode;
            boolean animate = changedView && activeView != null;
            if (changedView) {
                finishViewTransition();
                activeView = viewNode;
            }
            // Keep visited views attached: detaching/reparenting invalidates CSS,
            // skins and scene listeners on every navigation. Hidden views do not
            // participate in layout or receive mouse/keyboard input.
            if (!contentArea.getChildren().contains(viewNode)) {
                contentArea.getChildren().add(viewNode);
            }
            for (Node cachedView : contentArea.getChildren()) {
                boolean active = cachedView == viewNode;
                cachedView.setVisible(active);
                cachedView.setManaged(active);
            }
            contentScrollPane.setVvalue(0.0);

            if ("graph".equalsIgnoreCase(viewId)) {
                if (graphWorkspaceManager != null) {
                    graphWorkspaceManager.ensureInitialWorkspace();
                    GraphWorkspace activeWs = graphWorkspaceManager.getActiveWorkspace();
                    if (activeWs != null) {
                        activeWs.setActive(true);
                    }
                }
                String pendingAlg = AppState.getInstance().consumePendingGraphAlgorithm();
                GraphController gc = getGraphController();
                if (gc != null) {
                    if (AppState.getInstance().isSuppressCalculationOnNavigation()) {
                        gc.cancelPendingTasks();
                    }
                    if (pendingAlg != null) {
                        gc.setSelectedAlgorithm(pendingAlg);
                    }
                }
            } else if ("cpu".equalsIgnoreCase(viewId)) {
                if (cpuWorkspaceManager != null) {
                    cpuWorkspaceManager.ensureInitialWorkspace();
                    CpuWorkspace activeWs = cpuWorkspaceManager.getActiveWorkspace();
                    if (activeWs != null) {
                        activeWs.setActive(true);
                    }
                }
                String pendingAlg = AppState.getInstance().consumePendingCpuAlgorithm();
                CpuController cc = getCpuController();
                if (cc != null) {
                    if (AppState.getInstance().isSuppressCalculationOnNavigation()) {
                        cc.cancelPendingTasks();
                    }
                    if (pendingAlg != null) {
                        cc.setSelectedAlgorithm(pendingAlg);
                    }
                }
            }
            AppState.getInstance().clearSuppressCalculationOnNavigation();

            Object datasetsCtrl = controllerCache.get("datasets");
            if (datasetsCtrl instanceof DatasetsController dc) {
                if ("datasets".equalsIgnoreCase(viewId)) {
                    dc.onNavigatedTo();
                } else {
                    dc.onNavigatedFrom();
                }
            }

            Object contributionsCtrl = controllerCache.get("contributions");
            if (contributionsCtrl instanceof ContributionsController cc) {
                if ("contributions".equalsIgnoreCase(viewId)) {
                    cc.onNavigatedTo();
                } else {
                    cc.onNavigatedFrom();
                }
            }

            Object accountCtrl = controllerCache.get("account");
            if (accountCtrl instanceof AccountController ac) {
                if ("account".equalsIgnoreCase(viewId)) {
                    ac.onNavigatedTo();
                } else {
                    ac.onNavigatedFrom();
                }
            }
            if (animate) animateViewChange();
        }
    }

    private void animateViewChange() {
        if (contentArea.getScene() == null || contentArea.getScene().getWindow() == null
                || !contentArea.getScene().getWindow().isShowing()
                || Boolean.FALSE.equals(java.awt.Toolkit.getDefaultToolkit().getDesktopProperty("win.clientAreaAnimation"))) {
            return;
        }
        // Animate the shared container so cached workspaces stay attached and interactive.
        contentArea.setOpacity(0.55);
        contentArea.setTranslateY(10);
        Timeline motion = new Timeline(new KeyFrame(Duration.millis(200),
                new KeyValue(contentArea.opacityProperty(), 1, Interpolator.EASE_OUT),
                new KeyValue(contentArea.translateYProperty(), 0, Interpolator.EASE_OUT)));
        viewTransition = motion;
        motion.setOnFinished(event -> finishViewTransition());
        Platform.runLater(() -> {
            if (viewTransition != motion || permanentlyDisposed) return;
            // Finish first-visit CSS/layout before starting the clock; rapid clicks only animate the latest view.
            contentArea.getScene().getRoot().applyCss();
            contentArea.getScene().getRoot().layout();
            motion.play();
        });
    }

    private void finishViewTransition() {
        if (viewTransition != null) {
            viewTransition.stop();
            viewTransition = null;
        }
        if (contentArea != null) {
            contentArea.setOpacity(1);
            contentArea.setTranslateY(0);
        }
    }

    private Node loadView(String viewId) {
        if (permanentlyDisposed) return null;
        if ("graph".equalsIgnoreCase(viewId)) {
            ensureWorkspaceManager();
            if (graphWorkspaceManager != null) {
                graphWorkspaceManager.ensureInitialWorkspace();
                StackPane container = graphWorkspaceManager.getGraphContainer();
                if (graphWorkspaceManager.getActiveController() != null) {
                    controllerCache.put("graph", graphWorkspaceManager.getActiveController());
                }
                return container;
            }
        }
        if ("cpu".equalsIgnoreCase(viewId)) {
            ensureCpuWorkspaceManager();
            if (cpuWorkspaceManager != null) {
                cpuWorkspaceManager.ensureInitialWorkspace();
                StackPane container = cpuWorkspaceManager.getCpuContainer();
                if (cpuWorkspaceManager.getActiveController() != null) {
                    controllerCache.put("cpu", cpuWorkspaceManager.getActiveController());
                }
                return container;
            }
        }
        try {
            String fxmlFile = "/com/algorithmstudio/view/" + viewId + ".fxml";
            FXMLLoader loader = new FXMLLoader(getClass().getResource(fxmlFile));
            Node node = loader.load();
            Object controller = loader.getController();
            controllerCache.put(viewId, controller);

            if (controller instanceof AccountController ac) {
                ac.setMainController(this);
            }
            if (controller instanceof GraphController gc) gc.setMainController(this);
            if (controller instanceof CpuController cc) cc.setMainController(this);
            if (controller instanceof DatasetsController dc) dc.setMainController(this);
            return node;
        } catch (IOException e) {
            e.printStackTrace();
            Label errorLabel = new Label("Không thể tải màn hình: " + viewId + "\n" + e.getMessage());
            errorLabel.setStyle("-fx-text-fill: -fx-color-danger; -fx-padding: 30px;");
            return errorLabel;
        }
    }

    public Object getController(String viewId) {
        if ("graph".equalsIgnoreCase(viewId)) {
            return getGraphController();
        }
        if ("cpu".equalsIgnoreCase(viewId)) {
            return getCpuController();
        }
        return viewId != null ? controllerCache.get(viewId.toLowerCase()) : null;
    }

    public GraphController getGraphController() {
        if (permanentlyDisposed) return null;
        ensureWorkspaceManager();
        if (graphWorkspaceManager != null) {
            graphWorkspaceManager.ensureInitialWorkspace();
            GraphController gc = graphWorkspaceManager.getActiveController();
            if (gc != null) {
                controllerCache.put("graph", gc);
                return gc;
            }
        }
        if (!controllerCache.containsKey("graph")) {
            loadView("graph");
        }
        Object ctrl = controllerCache.get("graph");
        return ctrl instanceof GraphController gc ? gc : null;
    }

    public void onActiveGraphWorkspaceChanged(GraphController activeGc) {
        if (activeGc != null) {
            controllerCache.put("graph", activeGc);
        }
    }

    public GraphWorkspaceManager getGraphWorkspaceManager() {
        ensureWorkspaceManager();
        return graphWorkspaceManager;
    }

    public CpuController getCpuController() {
        if (permanentlyDisposed) return null;
        ensureCpuWorkspaceManager();
        if (cpuWorkspaceManager != null) {
            cpuWorkspaceManager.ensureInitialWorkspace();
            CpuController cc = cpuWorkspaceManager.getActiveController();
            if (cc != null) {
                controllerCache.put("cpu", cc);
                return cc;
            }
        }
        if (!controllerCache.containsKey("cpu")) {
            loadView("cpu");
        }
        Object ctrl = controllerCache.get("cpu");
        return ctrl instanceof CpuController cc ? cc : null;
    }

    public void onActiveCpuWorkspaceChanged(CpuController activeCc) {
        if (activeCc != null) {
            controllerCache.put("cpu", activeCc);
        }
    }

    public CpuWorkspaceManager getCpuWorkspaceManager() {
        ensureCpuWorkspaceManager();
        return cpuWorkspaceManager;
    }

    public StackPane getBtnAddCpuWorkspaceWrapper() {
        return btnAddCpuWorkspaceWrapper;
    }

    public HBox getCpuTabsBar() {
        return cpuTabsBar;
    }

    public void openAuthModal(String tab) {
        if (isModalDismissLocked()) return;
        if (passwordModalController != null && modalCardContainer != null
                && modalCardContainer.getChildren().contains(passwordModalNode)) {
            passwordModalController.dispose();
        }
        if (isCpuComparisonModalActive || isCpuSimulationModalActive || isGraphSimulationModalActive) closeModal();
        if (authModalNode == null) return;
        authModalController.setTab(tab);
        authModalController.updateCloseButtonVisibility();

        clearSimulationAppearance();
        modalCardContainer.getChildren().setAll(authModalNode);

        // When not logged in, overlay is 100% solid, hiding the dashboard completely
        boolean loggedIn = AppState.getInstance().isLoggedIn();
        modalOverlay.getStyleClass().remove("modal-overlay-solid");
        if (!loggedIn) {
            modalOverlay.getStyleClass().add("modal-overlay-solid");
        }

        modalOverlay.setVisible(true);
        modalOverlay.setManaged(true);
        modalOverlay.requestFocus();
        Platform.runLater(() -> {
            Node initial = authModalNode.lookup("#loginUsername");
            if (initial != null) initial.requestFocus();
        });
    }

    public void openUpdateModal() {
        if (isModalDismissLocked()) return;
        if (AppState.getInstance().isTrial()) {
            TrialLockHelper.showTrialLoginPrompt();
            return;
        }
        if (passwordModalController != null && modalCardContainer != null
                && modalCardContainer.getChildren().contains(passwordModalNode)) {
            passwordModalController.dispose();
        }
        if (!AppState.getInstance().isLoggedIn()) {
            openAuthModal("login");
            return;
        }
        if (isCpuComparisonModalActive || isCpuSimulationModalActive || isGraphSimulationModalActive) closeModal();
        if (updateModalNode == null) return;
        updateModalController.loadCurrentUser();

        modalOverlay.getStyleClass().remove("modal-overlay-solid");
        modalCardContainer.getChildren().setAll(updateModalNode);
        applyGlassModalAppearance();
        modalOverlay.setVisible(true);
        modalOverlay.setManaged(true);
        modalOverlay.requestFocus();
        Platform.runLater(() -> {
            Node initial = updateModalNode.lookup("#txtUsername");
            if (initial != null) initial.requestFocus();
        });
    }

    public void openPasswordModal(Node triggerNode) {
        openPasswordModal(triggerNode, false);
    }

    public void openEmailLinkModal(Node triggerNode) {
        openPasswordModal(triggerNode, true);
    }

    private void openPasswordModal(Node triggerNode, boolean linkEmail) {
        if (isModalDismissLocked()) return;
        if (AppState.getInstance().isTrial()) {
            TrialLockHelper.showTrialLoginPrompt();
            return;
        }
        if (!AppState.getInstance().isLoggedIn()) {
            openAuthModal("login");
            return;
        }
        if (isCpuComparisonModalActive || isCpuSimulationModalActive || isGraphSimulationModalActive) closeModal();
        if (passwordModalNode == null) {
            initModals();
        }
        if (passwordModalNode == null) return;

        this.lastModalTriggerNode = triggerNode;
        restoreDefaultButtons();
        suspendDefaultButtons(contentArea);

        passwordModalController.resetModal();
        passwordModalController.setOnCloseCallback(this::closeModal);

        modalOverlay.getStyleClass().remove("modal-overlay-solid");
        modalCardContainer.getChildren().setAll(passwordModalNode);
        applyGlassModalAppearance();
        modalOverlay.setVisible(true);
        modalOverlay.setManaged(true);
        modalOverlay.requestFocus();

        passwordModalController.beginEmailVerification(linkEmail);
    }

    public boolean isModalDismissLocked() {
        return modalOverlay != null && modalOverlay.isVisible()
                && modalCardContainer != null && passwordModalNode != null
                && modalCardContainer.getChildren().contains(passwordModalNode)
                && passwordModalController != null && passwordModalController.isInProgress();
    }

    public boolean isWorkspaceSwitchBlocked() {
        return (modalOverlay != null && modalOverlay.isVisible())
                || isGraphSimulationModalActive
                || isCpuSimulationModalActive
                || isCpuComparisonModalActive;
    }

    public PasswordModalController getPasswordModalController() {
        return passwordModalController;
    }

    public Node getPasswordModalNode() {
        return passwordModalNode;
    }

    public Node getAuthModalNode() {
        return authModalNode;
    }

    public StackPane getModalCardContainer() {
        return modalCardContainer;
    }

    public StackPane getModalOverlay() {
        return modalOverlay;
    }

    public void openApiModal() {
        if (isModalDismissLocked()) return;
        if (AppState.getInstance().isTrial()) {
            TrialLockHelper.showTrialLoginPrompt();
            return;
        }
        if (passwordModalController != null && modalCardContainer != null
                && modalCardContainer.getChildren().contains(passwordModalNode)) {
            passwordModalController.dispose();
        }
        if (isCpuComparisonModalActive || isCpuSimulationModalActive || isGraphSimulationModalActive) closeModal();
        if (apiModalNode == null) return;
        modalOverlay.getStyleClass().remove("modal-overlay-solid");
        clearSimulationAppearance();
        modalCardContainer.getChildren().setAll(apiModalNode);
        modalOverlay.setVisible(true);
        modalOverlay.setManaged(true);
        modalOverlay.requestFocus();
        Platform.runLater(() -> {
            Node initial = apiModalNode.lookup("#btnCloseModal");
            if (initial != null) initial.requestFocus();
        });
    }

    public SharedInputModalController openSharedInputModal(String title, String subtitle, Node triggerNode) {
        if (isModalDismissLocked()) return null;
        if (AppState.getInstance().isTrial()) {
            TrialLockHelper.showTrialLoginPrompt();
            return null;
        }
        if (passwordModalController != null && modalCardContainer != null
                && modalCardContainer.getChildren().contains(passwordModalNode)) {
            passwordModalController.dispose();
        }
        if (!AppState.getInstance().isLoggedIn()) {
            openAuthModal("login");
            return null;
        }
        if (isCpuComparisonModalActive || isCpuSimulationModalActive || isGraphSimulationModalActive) closeModal();
        if (sharedInputModalNode == null) {
            initModals();
        }
        if (sharedInputModalNode == null) return null;

        this.lastModalTriggerNode = triggerNode;
        restoreDefaultButtons();
        suspendDefaultButtons(contentArea);

        // Reset controller state first to prevent cross-domain callback or payload contamination
        sharedInputModalController.resetState();
        sharedInputModalController.setTitle(title);
        sharedInputModalController.setSubtitle(subtitle);
        sharedInputModalController.setOnCloseCallback(this::closeModal);

        modalOverlay.getStyleClass().remove("modal-overlay-solid");
        clearSimulationAppearance();
        modalCardContainer.getChildren().setAll(sharedInputModalNode);
        modalOverlay.setVisible(true);
        modalOverlay.setManaged(true);
        modalOverlay.requestFocus();

        if (modalOverlay.getScene() != null && modalOverlay.getScene().getRoot() != null) {
            modalOverlay.getScene().getRoot().applyCss();
            modalOverlay.getScene().getRoot().layout();
        } else {
            modalOverlay.applyCss();
            modalOverlay.layout();
        }

        if (modalOverlay.getScene() != null) {
            sharedInputModalController.updateModalDimensions(
                modalOverlay.getScene().getWidth(),
                modalOverlay.getScene().getHeight()
            );
        }

        Platform.runLater(() -> sharedInputModalController.requestFocusInitial());
        return sharedInputModalController;
    }

    public SharedInputModalController getSharedInputModalController() {
        return sharedInputModalController;
    }

    public void closeModal() {
        if (isModalDismissLocked()) {
            return;
        }
        boolean isPasswordModalActive = modalCardContainer != null && passwordModalNode != null
                && modalCardContainer.getChildren().contains(passwordModalNode);
        boolean isSimulationActive = isCpuSimulationModalActive || isGraphSimulationModalActive;
        if (!AppState.getInstance().isLoggedIn() && !isPasswordModalActive && !isSimulationActive) {
            // Cannot dismiss login screen if unauthenticated!
            return;
        }
        if (cpuComparisonModalController != null && isCpuComparisonModalActive) {
            cpuComparisonModalController.cancelAndClose();
            cpuComparisonModalController.setOnCancellationListener(null);
            cpuComparisonModalController.setOwner(null);
            isCpuComparisonModalActive = false;
        }
        if (cpuSimulationModalController != null && isCpuSimulationModalActive) {
            cpuSimulationModalController.cancelAndClose();
            cpuSimulationModalController.setOnCancellationListener(null);
            cpuSimulationModalController.setOwner(null);
            isCpuSimulationModalActive = false;
        }
        if (passwordModalController != null) {
            passwordModalController.dispose();
        }
        if (graphSimulationModalController != null && isGraphSimulationModalActive) {
            graphSimulationModalController.cancelAndClose();
            isGraphSimulationModalActive = false;
        }
        clearSimulationAppearance();
        modalOverlay.setVisible(false);
        modalOverlay.setManaged(false);
        modalOverlay.getStyleClass().remove("modal-overlay-solid");
        modalCardContainer.getChildren().clear();
        restoreDefaultButtons();
        if (graphWorkspaceManager != null) {
            graphWorkspaceManager.setSwitchingBlocked(false);
        }
        if (cpuWorkspaceManager != null) {
            cpuWorkspaceManager.setSwitchingBlocked(false);
        }
        cpuComparisonModalOwner = null;
        cpuSimulationModalOwner = null;

        if (lastModalTriggerNode != null) {
            Node toFocus = lastModalTriggerNode;
            lastModalTriggerNode = null;
            Platform.runLater(toFocus::requestFocus);
        }

        if (!AppState.getInstance().isLoggedIn()) {
            openAuthModal("login");
        }
    }

    public CpuComparisonModalController openCpuComparisonModal(Node triggerNode) {
        return openCpuComparisonModal(triggerNode, getCpuController());
    }

    public CpuComparisonModalController openCpuComparisonModal(Node triggerNode, Object owner) {
        if (isModalDismissLocked()) return null;
        if (AppState.getInstance().isTrial()) {
            TrialLockHelper.showTrialLoginPrompt();
            return null;
        }
        if (passwordModalController != null && modalCardContainer != null
                && modalCardContainer.getChildren().contains(passwordModalNode)) {
            passwordModalController.dispose();
        }
        if (!AppState.getInstance().isLoggedIn()) {
            openAuthModal("login");
            return null;
        }
        if (isCpuSimulationModalActive || isGraphSimulationModalActive) closeModal();
        if (cpuComparisonModalNode == null) {
            try {
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/cpu_comparison_modal.fxml"));
                cpuComparisonModalNode = loader.load();
                cpuComparisonModalController = loader.getController();
                cpuComparisonModalController.setOnCloseCallback(this::closeModal);
            } catch (IOException e) {
                e.printStackTrace();
                return null;
            }
        }
        this.cpuComparisonModalOwner = owner;
        if (cpuComparisonModalController != null) {
            cpuComparisonModalController.setOwner(owner);
        }
        this.lastModalTriggerNode = triggerNode;
        restoreDefaultButtons();
        suspendDefaultButtons(contentArea);

        isCpuComparisonModalActive = true;
        modalOverlay.getStyleClass().remove("modal-overlay-solid");
        clearSimulationAppearance();
        modalCardContainer.getChildren().setAll(cpuComparisonModalNode);
        applyGlassModalAppearance();
        modalOverlay.setVisible(true);
        modalOverlay.setManaged(true);
        modalOverlay.requestFocus();

        if (modalOverlay.getScene() != null) {
            cpuComparisonModalController.updateModalDimensions(
                    modalOverlay.getScene().getWidth(),
                    modalOverlay.getScene().getHeight()
            );
        }
        Platform.runLater(() -> cpuComparisonModalController.requestFocusInitial());
        return cpuComparisonModalController;
    }

    public boolean isCpuComparisonModalActive() {
        return isCpuComparisonModalActive;
    }

    public Object getCpuComparisonModalOwner() {
        return cpuComparisonModalOwner;
    }

    public boolean isCpuComparisonModalActiveFor(Object owner) {
        if (!isCpuComparisonModalActive) return false;
        if (owner == null) return cpuComparisonModalOwner == null;
        return cpuComparisonModalOwner == owner;
    }

    public CpuComparisonModalController getCpuComparisonModalController() {
        return cpuComparisonModalController;
    }

    public CpuSimulationModalController openCpuSimulationModal(Node triggerNode) {
        return openCpuSimulationModal(triggerNode, getCpuController());
    }

    public CpuSimulationModalController openCpuSimulationModal(Node triggerNode, Object owner) {
        if (isModalDismissLocked()) return null;
        if (AppState.getInstance().isTrial()) {
            TrialLockHelper.showTrialLoginPrompt();
            return null;
        }
        if (passwordModalController != null && modalCardContainer != null
                && modalCardContainer.getChildren().contains(passwordModalNode)) {
            passwordModalController.dispose();
        }
        if (!AppState.getInstance().isLoggedIn()) {
            openAuthModal("login");
            return null;
        }
        if (isCpuComparisonModalActive) {
            closeModal();
        } else if (isGraphSimulationModalActive) {
            if (graphSimulationModalController != null) {
                graphSimulationModalController.cancelAndClose();
            }
            isGraphSimulationModalActive = false;
        }
        if (cpuSimulationModalNode == null) {
            try {
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/cpu_simulation_modal.fxml"));
                cpuSimulationModalNode = loader.load();
                cpuSimulationModalController = loader.getController();
                cpuSimulationModalController.setOnCloseCallback(this::closeModal);
            } catch (IOException e) {
                e.printStackTrace();
                return null;
            }
        }
        this.cpuSimulationModalOwner = owner;
        if (cpuSimulationModalController != null) {
            cpuSimulationModalController.setOwner(owner);
        }
        this.lastModalTriggerNode = triggerNode;
        restoreDefaultButtons();
        suspendDefaultButtons(contentArea);

        isCpuSimulationModalActive = true;
        modalOverlay.getStyleClass().remove("modal-overlay-solid");
        modalCardContainer.getChildren().setAll(cpuSimulationModalNode);
        applySimulationAppearance();
        modalOverlay.setVisible(true);
        modalOverlay.setManaged(true);
        modalOverlay.requestFocus();

        if (modalOverlay.getScene() != null) {
            cpuSimulationModalController.updateModalDimensions(
                    modalOverlay.getScene().getWidth(),
                    modalOverlay.getScene().getHeight()
            );
        }
        Platform.runLater(() -> cpuSimulationModalController.requestFocusInitial());
        return cpuSimulationModalController;
    }

    public boolean isCpuSimulationModalActive() {
        return isCpuSimulationModalActive;
    }

    public Object getCpuSimulationModalOwner() {
        return cpuSimulationModalOwner;
    }

    public boolean isCpuSimulationModalActiveFor(Object owner) {
        if (!isCpuSimulationModalActive) return false;
        if (owner == null) return cpuSimulationModalOwner == null;
        return cpuSimulationModalOwner == owner;
    }

    public CpuSimulationModalController getCpuSimulationModalController() {
        return cpuSimulationModalController;
    }

    public GraphSimulationModalController openGraphSimulationModal(Node triggerNode) {
        if (isModalDismissLocked()) return null;
        if (AppState.getInstance().isTrial()) {
            TrialLockHelper.showTrialLoginPrompt();
            return null;
        }
        if (passwordModalController != null && modalCardContainer != null
                && modalCardContainer.getChildren().contains(passwordModalNode)) {
            passwordModalController.dispose();
        }
        if (!AppState.getInstance().isLoggedIn()) {
            openAuthModal("login");
            return null;
        }
        if (isCpuComparisonModalActive) {
            closeModal();
        } else if (isCpuSimulationModalActive) {
            if (cpuSimulationModalController != null) {
                cpuSimulationModalController.cancelAndClose();
                cpuSimulationModalController.setOnCancellationListener(null);
                cpuSimulationModalController.setOwner(null);
            }
            this.cpuSimulationModalOwner = null;
            isCpuSimulationModalActive = false;
        }
        if (graphSimulationModalNode == null) {
            try {
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/graph_simulation_modal.fxml"));
                graphSimulationModalNode = loader.load();
                graphSimulationModalController = loader.getController();
                graphSimulationModalController.setOnCloseCallback(this::closeModal);
            } catch (IOException e) {
                e.printStackTrace();
                return null;
            }
        }
        this.lastModalTriggerNode = triggerNode;
        restoreDefaultButtons();
        suspendDefaultButtons(contentArea);

        isGraphSimulationModalActive = true;
        modalOverlay.getStyleClass().remove("modal-overlay-solid");
        modalCardContainer.getChildren().setAll(graphSimulationModalNode);
        applySimulationAppearance();
        modalOverlay.setVisible(true);
        modalOverlay.setManaged(true);
        modalOverlay.requestFocus();

        if (modalOverlay.getScene() != null) {
            graphSimulationModalController.updateModalDimensions(
                    modalOverlay.getScene().getWidth(),
                    modalOverlay.getScene().getHeight()
            );
        }
        Platform.runLater(() -> graphSimulationModalController.requestFocusInitial());
        return graphSimulationModalController;
    }

    public boolean isGraphSimulationModalActive() {
        return isGraphSimulationModalActive;
    }

    public GraphSimulationModalController getGraphSimulationModalController() {
        return graphSimulationModalController;
    }

    private void applyGlassModalAppearance() {
        applySimulationAppearance();
        if (modalOverlay != null) {
            modalOverlay.getStyleClass().remove("simulation-backdrop");
            if (!modalOverlay.getStyleClass().contains("glass-modal-backdrop")) {
                modalOverlay.getStyleClass().add("glass-modal-backdrop");
            }
        }
    }

    public void applySimulationAppearance() {
        if (modalOverlay != null) modalOverlay.getStyleClass().remove("glass-modal-backdrop");
        if (modalOverlay != null && !modalOverlay.getStyleClass().contains("simulation-backdrop")) {
            modalOverlay.getStyleClass().add("simulation-backdrop");
        }
        if (primaryShell == null) return;
        if (simulationBlurEffect == null) {
            previousShellEffect = primaryShell.getEffect();
            simulationBlurEffect = new GaussianBlur(0.0);
            primaryShell.setEffect(simulationBlurEffect);
            startSimulationBlurTimeline(0.0, SIMULATION_BLUR_RADIUS);
        } else {
            if (simulationBlurTimeline == null || simulationBlurTimeline.getStatus() != Animation.Status.RUNNING) {
                simulationBlurEffect.setRadius(SIMULATION_BLUR_RADIUS);
            }
        }
    }

    private void startSimulationBlurTimeline(double fromRadius, double toRadius) {
        if (simulationBlurTimeline != null) {
            simulationBlurTimeline.stop();
            simulationBlurTimeline = null;
        }
        simulationBlurEffect.setRadius(fromRadius);
        simulationBlurTimeline = new Timeline(
                new KeyFrame(Duration.ZERO, new KeyValue(simulationBlurEffect.radiusProperty(), fromRadius)),
                new KeyFrame(SIMULATION_BLUR_DURATION, new KeyValue(simulationBlurEffect.radiusProperty(), toRadius, Interpolator.EASE_OUT))
        );
        simulationBlurTimeline.play();
    }

    public void finishSimulationBlurTransition() {
        if (simulationBlurTimeline != null) {
            simulationBlurTimeline.stop();
            simulationBlurTimeline = null;
        }
        if (simulationBlurEffect != null) {
            simulationBlurEffect.setRadius(SIMULATION_BLUR_RADIUS);
        }
    }

    public void clearSimulationAppearance() {
        if (simulationBlurTimeline != null) {
            simulationBlurTimeline.stop();
            simulationBlurTimeline = null;
        }
        if (simulationBlurEffect != null) {
            if (primaryShell != null) {
                primaryShell.setEffect(previousShellEffect);
            }
            previousShellEffect = null;
            simulationBlurEffect = null;
        }
        if (modalOverlay != null) {
            modalOverlay.getStyleClass().removeAll("simulation-backdrop", "glass-modal-backdrop");
        }
    }

    public boolean isSimulationBlurActive() {
        return simulationBlurEffect != null;
    }

    public BorderPane getPrimaryShell() {
        return primaryShell;
    }

    private void suspendDefaultButtons(Parent parent) {
        for (Node child : parent.getChildrenUnmodifiable()) {
            if (child instanceof Button button && button.isDefaultButton()) {
                suspendedDefaultButtons.add(button); button.setDefaultButton(false);
            }
            if (child instanceof Parent nested) suspendDefaultButtons(nested);
        }
    }

    private void restoreDefaultButtons() {
        for (Button button : suspendedDefaultButtons) button.setDefaultButton(true);
        suspendedDefaultButtons.clear();
    }

    public void resetUserManualSidebarToggle() {
        this.userManualSidebarToggle = false;
    }

    public boolean isUserManualSidebarToggle() {
        return userManualSidebarToggle;
    }

    public void toggleSidebar() {
        if (permanentlyDisposed) return;
        userManualSidebarToggle = true;
        spinLogo();
        setSidebarState(!AppState.getInstance().isSidebarCollapsed());
    }

    public void setSidebarState(boolean collapsed) {
        if (permanentlyDisposed) return;
        AppState.getInstance().setSidebarCollapsed(collapsed);
        if (sidebar == null) return;
        double target = collapsed ? 56 : 248;
        double current = sidebar.getWidth() > 0 ? sidebar.getWidth() : sidebar.getPrefWidth();
        if (sidebarTransition != null) sidebarTransition.stop();
        sidebarAnimatedWidth.set(current);
        if (sidebar.getScene() == null || sidebar.getScene().getWindow() == null
                || !sidebar.getScene().getWindow().isShowing() || Math.abs(current - target) < 0.5) {
            finishSidebarTransition();
            return;
        }
        // Reveal the expanded content under a width-bound clip; keep it there
        // during collapse so labels slide away rather than disappearing at click.
        applySidebarPresentation(false);
        sidebarTransition = new Timeline(new KeyFrame(Duration.millis(220),
                new KeyValue(sidebarAnimatedWidth, target, Interpolator.EASE_BOTH)));
        sidebarTransition.setOnFinished(event -> finishSidebarTransition());
        sidebarTransition.play();
    }

    private void finishSidebarTransition() {
        if (sidebarTransition != null) {
            sidebarTransition.stop();
            sidebarTransition = null;
        }
        boolean collapsed = AppState.getInstance().isSidebarCollapsed();
        sidebarAnimatedWidth.set(collapsed ? 56 : 248);
        applySidebarPresentation(collapsed);
    }

    private void applySidebarPresentation(boolean collapsed) {
        boolean visibleText = !collapsed;
        if (sidebar != null) {
            sidebar.getStyleClass().remove("sidebar-collapsed");
            if (collapsed) {
                sidebar.getStyleClass().add("sidebar-collapsed");
            }
            for (Node label : sidebar.lookupAll(".sidebar-section-label")) {
                label.setVisible(visibleText);
                label.setManaged(visibleText);
            }
        }

        if (brandCopy != null) {
            brandCopy.setVisible(visibleText);
            brandCopy.setManaged(visibleText);
        }
        if (sidebarAccountCopy != null) {
            sidebarAccountCopy.setVisible(visibleText);
            sidebarAccountCopy.setManaged(visibleText);
        }
        if (sidebarAccountChevron != null) {
            sidebarAccountChevron.setVisible(visibleText);
            sidebarAccountChevron.setManaged(visibleText);
        }

        updateNavButton(btnNavOverview, "Tổng quan", collapsed);
        updateNavButton(btnNavGraph, "Đường đi ngắn nhất", collapsed);
        updateNavButton(btnNavCpu, "Lập lịch CPU", collapsed);
        updateNavButton(btnNavDatasets, "Bộ dữ liệu", collapsed);
        updateNavButton(btnNavContributions, "Cống hiến", collapsed);
        updateNavButton(btnNavAccount, "Tài khoản", collapsed);

        if (btnSidebarToggle != null) {
            String tip = collapsed ? "Mở thanh điều hướng (Ctrl+B)" : "Thu gọn thanh điều hướng (Ctrl+B)";
            btnSidebarToggle.setTooltip(new Tooltip(tip));
            btnSidebarToggle.setAccessibleText(tip);
        }
    }

    private void updateNavButton(Button btn, String text, boolean collapsed) {
        if (btn != null) {
            if (collapsed) {
                btn.setText("");
                btn.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
            } else {
                btn.setText(text);
                btn.setContentDisplay(ContentDisplay.LEFT);
            }
        }
    }

    private void syncAccountTrigger(User user) {
        syncTrialModeUi();
        String initials = user != null ? user.getInitials() : "?";
        String displayName = user != null && user.getFullName() != null && !user.getFullName().isBlank()
                ? user.getFullName()
                : (user != null ? user.getUsername() : "Chưa đăng nhập");

        if (sidebarAvatarText != null) sidebarAvatarText.setText(initials);
        if (sidebarAccountName != null) sidebarAccountName.setText(displayName);
        if (sidebarAccountRow != null) {
            sidebarAccountRow.setAccessibleText("Tùy chọn tài khoản cá nhân: " + displayName);
            sidebarAccountRow.setTooltip(new Tooltip("Tài khoản: " + displayName));
        }
        if (accountMenuPopup != null && accountMenuPopup.isShowing()) {
            accountMenuPopup.hide();
        }
        if (user == null && passwordModalController != null) {
            passwordModalController.onSessionInvalidated();
        }
        if (user == null && (isGraphSimulationModalActive || isCpuSimulationModalActive)) {
            closeModal();
        }
    }

    public void syncTrialModeUi() {
        boolean isTrial = AppState.getInstance().isTrial();
        if (boxAccountNav != null) {
            boxAccountNav.setVisible(!isTrial);
            boxAccountNav.setManaged(!isTrial);
        }
        if (btnNavAccount != null) {
            btnNavAccount.setVisible(!isTrial);
            btnNavAccount.setManaged(!isTrial);
        }
        if (sidebarAccountRow != null) {
            sidebarAccountRow.setVisible(!isTrial);
            sidebarAccountRow.setManaged(!isTrial);
        }
        if (boxSidebarExitTrial != null) {
            boxSidebarExitTrial.setVisible(isTrial);
            boxSidebarExitTrial.setManaged(isTrial);
        }
        if (badgeTrial != null) {
            badgeTrial.setVisible(isTrial);
            badgeTrial.setManaged(isTrial);
        }
    }

    public Button getBtnSidebarExitTrial() { return btnSidebarExitTrial; }
    public Label getBadgeTrial() { return badgeTrial; }
    public VBox getBoxAccountNav() { return boxAccountNav; }
    public VBox getBoxSidebarExitTrial() { return boxSidebarExitTrial; }
    public Button getBtnNavOverview() { return btnNavOverview; }
    public Button getBtnNavGraph() { return btnNavGraph; }
    public Button getBtnNavCpu() { return btnNavCpu; }
    public Button getBtnNavDatasets() { return btnNavDatasets; }
    public Button getBtnNavContributions() { return btnNavContributions; }
    public Button getBtnNavAccount() { return btnNavAccount; }
    public Button getSidebarAccountRow() { return sidebarAccountRow; }
    public Button getBtnThemeToggle() { return btnThemeToggle; }
    public StackPane getBtnAddGraphWorkspaceWrapper() { return btnAddGraphWorkspaceWrapper; }

    private void showAccountMenu() {
        if (sidebarAccountRow == null) return;
        if (accountMenuPopup != null && accountMenuPopup.isShowing()) {
            accountMenuPopup.hide();
            return;
        }
        if (accountMenuPopup == null) {
            accountMenuPopup = new com.algorithmstudio.util.AccountMenuPopup();
        }
        boolean collapsed = AppState.getInstance().isSidebarCollapsed();
        accountMenuPopup.show(
                sidebarAccountRow,
                collapsed,
                () -> AppState.getInstance().navigateTo("account"),
                () -> AppState.getInstance().navigateTo("datasets"),
                this::openUpdateModal,
                () -> {
                    if (accountMenuPopup != null) {
                        accountMenuPopup.dispose();
                        accountMenuPopup = null;
                    }
                    disposePermanently();
                    com.algorithmstudio.App.logout();
                },
                () -> openAuthModal("login"),
                () -> openAuthModal("register")
        );
    }

    private void onSessionStateChanged(ClientSessionCoordinator.SessionState state) {
        if (state == ClientSessionCoordinator.SessionState.DISCONNECTED
                && (isGraphSimulationModalActive || isCpuSimulationModalActive)) {
            closeModal();
        }
    }
}
