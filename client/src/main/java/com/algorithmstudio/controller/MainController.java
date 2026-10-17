package com.algorithmstudio.controller;

import com.algorithmstudio.model.User;
import com.algorithmstudio.service.remote.ClientSessionCoordinator;
import com.algorithmstudio.util.AppState;
import com.algorithmstudio.util.IconHelper;
import com.algorithmstudio.util.ThemeManager;
import javafx.application.Platform;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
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
import javafx.scene.shape.Circle;

import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import com.algorithmstudio.util.FontHelper;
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
    @FXML private Button btnNavAccount;

    // Bottom Sidebar Account Row
    @FXML private Button sidebarAccountRow;
    @FXML private Label sidebarAvatarText;
    @FXML private VBox sidebarAccountCopy;
    @FXML private Label sidebarAccountName;
    @FXML private StackPane sidebarAccountChevron;

    // Status Bar
    @FXML private Circle serverStatusDot;
    @FXML private Label serverStatusText;
    @FXML private HBox serverStatusBox;

    // Topbar
    @FXML private Label pageTitle;
    @FXML private Button btnThemeToggle;

    // Center content
    @FXML private ScrollPane contentScrollPane;
    @FXML private StackPane contentArea;

    // Modal overlay
    @FXML private StackPane modalOverlay;
    @FXML private StackPane modalCardContainer;

    private final Map<String, Node> viewCache = new HashMap<>();
    private final Map<String, Object> controllerCache = new HashMap<>();

    private AuthModalController authModalController;
    private Node authModalNode;

    private UpdateModalController updateModalController;
    private Node updateModalNode;

    private ApiModalController apiModalController;
    private Node apiModalNode;

    private SharedInputModalController sharedInputModalController;
    private Node sharedInputModalNode;
    private CpuComparisonModalController cpuComparisonModalController;
    private Node cpuComparisonModalNode;
    private boolean isCpuComparisonModalActive = false;
    private CpuSimulationModalController cpuSimulationModalController;
    private Node cpuSimulationModalNode;
    private boolean isCpuSimulationModalActive = false;
    private GraphSimulationModalController graphSimulationModalController;
    private Node graphSimulationModalNode;
    private boolean isGraphSimulationModalActive = false;
    private Node lastModalTriggerNode;
    private final java.util.List<Button> suspendedDefaultButtons = new java.util.ArrayList<>();

    private boolean userManualSidebarToggle = false;
    private final DoubleProperty sidebarAnimatedWidth = new SimpleDoubleProperty(248);
    private Timeline sidebarTransition;
    private final java.util.function.Consumer<String> appNavigationListener = this::showView;
    private final java.util.function.Consumer<User> appUserListener = this::syncAccountTrigger;
    private final java.util.function.Consumer<ClientSessionCoordinator.SessionState> sessionStateListener = this::updateServerStatus;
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
        if (brandTitle != null) {
            brandTitle.setText("Algorithms Studio");
            try {
                javafx.scene.text.Font brandFont = FontHelper.loadBrandFont(19.0);
                if (brandFont != null) {
                    brandTitle.setFont(brandFont);
                }
            } catch (Exception e) {
                System.err.println("Could not load Cormorant Garamond font: " + e.getMessage());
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
            sidebarAccountChevron.getChildren().add(IconHelper.createIcon("chevron-down", 14, "icon-muted"));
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

        // Modal overlay click outside to close (only if logged in!)
        modalOverlay.setOnMouseClicked(e -> {
            if (e.getTarget() == modalOverlay) {
                if (AppState.getInstance().isLoggedIn()) {
                    closeModal();
                }
            }
        });

        // Escape key to close modal (only if logged in!)
        modalOverlay.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ESCAPE) {
                if (AppState.getInstance().isLoggedIn()) {
                    closeModal();
                }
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
        showView("overview");
    }

    private void initSidebarNav() {
        if (btnNavOverview != null) {
            btnNavOverview.setGraphic(IconHelper.createIcon("layout-dashboard", 18, "icon"));
            btnNavOverview.setOnAction(e -> AppState.getInstance().navigateTo("overview"));
        }
        if (btnNavGraph != null) {
            btnNavGraph.setGraphic(IconHelper.createIcon("route", 18, "icon"));
            btnNavGraph.setOnAction(e -> AppState.getInstance().navigateTo("graph"));
        }
        if (btnNavCpu != null) {
            btnNavCpu.setGraphic(IconHelper.createIcon("cpu", 18, "icon"));
            btnNavCpu.setOnAction(e -> AppState.getInstance().navigateTo("cpu"));
        }
        if (btnNavDatasets != null) {
            btnNavDatasets.setGraphic(IconHelper.createIcon("database", 18, "icon"));
            btnNavDatasets.setOnAction(e -> AppState.getInstance().navigateTo("datasets"));
        }
        if (btnNavAccount != null) {
            btnNavAccount.setGraphic(IconHelper.createIcon("user-round", 18, "icon"));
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

    private void attachWindowListeners(javafx.stage.Window window) {
        if (window != null) {
            window.setOnHidden(we -> {
                finishSidebarTransition();
                cancelLogoSpin();
                if (isGraphSimulationModalActive || isCpuSimulationModalActive || isCpuComparisonModalActive) {
                    closeModal();
                }
            });
            window.setOnCloseRequest(we -> disposePermanently());
        }
    }

    public synchronized void disposePermanently() {
        if (permanentlyDisposed) {
            return;
        }
        permanentlyDisposed = true;
        finishSidebarTransition();
        cancelLogoSpin();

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

        // Clean up cached controllers (including GraphController worker and listeners)
        for (Object ctrl : controllerCache.values()) {
            if (ctrl instanceof GraphController gc) {
                gc.dispose();
            }
            if (ctrl instanceof CpuController cc) {
                cc.dispose();
            }
            if (ctrl instanceof DatasetsController dc) {
                dc.dispose();
            }
        }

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
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    public void showView(String viewId) {
        if (isCpuComparisonModalActive || isCpuSimulationModalActive || isGraphSimulationModalActive) {
            closeModal();
        }

        // Reset sidebar nav button active states
        if (btnNavOverview != null) btnNavOverview.getStyleClass().remove("nav-button-active");
        if (btnNavGraph != null) btnNavGraph.getStyleClass().remove("nav-button-active");
        if (btnNavCpu != null) btnNavCpu.getStyleClass().remove("nav-button-active");
        if (btnNavDatasets != null) btnNavDatasets.getStyleClass().remove("nav-button-active");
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

        Node viewNode = viewCache.computeIfAbsent(viewId.toLowerCase(), this::loadView);
        if (viewNode != null) {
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
                String pendingAlg = AppState.getInstance().consumePendingGraphAlgorithm();
                Object ctrl = controllerCache.get("graph");
                if (ctrl instanceof GraphController gc) {
                    if (AppState.getInstance().isSuppressCalculationOnNavigation()) {
                        gc.cancelPendingTasks();
                    }
                    if (pendingAlg != null) {
                        gc.setSelectedAlgorithm(pendingAlg);
                    }
                }
            } else if ("cpu".equalsIgnoreCase(viewId)) {
                String pendingAlg = AppState.getInstance().consumePendingCpuAlgorithm();
                Object ctrl = controllerCache.get("cpu");
                if (ctrl instanceof CpuController cc) {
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
        }
    }

    private Node loadView(String viewId) {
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
        return viewId != null ? controllerCache.get(viewId.toLowerCase()) : null;
    }

    public GraphController getGraphController() {
        if (!controllerCache.containsKey("graph")) {
            loadView("graph");
        }
        Object ctrl = controllerCache.get("graph");
        return ctrl instanceof GraphController gc ? gc : null;
    }

    public CpuController getCpuController() {
        if (!controllerCache.containsKey("cpu")) {
            loadView("cpu");
        }
        Object ctrl = controllerCache.get("cpu");
        return ctrl instanceof CpuController cc ? cc : null;
    }

    public void openAuthModal(String tab) {
        if (isCpuComparisonModalActive || isCpuSimulationModalActive || isGraphSimulationModalActive) closeModal();
        if (authModalNode == null) return;
        authModalController.setTab(tab);
        authModalController.updateCloseButtonVisibility();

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
        if (!AppState.getInstance().isLoggedIn()) {
            openAuthModal("login");
            return;
        }
        if (isCpuComparisonModalActive || isCpuSimulationModalActive || isGraphSimulationModalActive) closeModal();
        if (updateModalNode == null) return;
        updateModalController.loadCurrentUser();

        modalOverlay.getStyleClass().remove("modal-overlay-solid");
        modalCardContainer.getChildren().setAll(updateModalNode);
        modalOverlay.setVisible(true);
        modalOverlay.setManaged(true);
        modalOverlay.requestFocus();
        Platform.runLater(() -> {
            Node initial = updateModalNode.lookup("#txtUsername");
            if (initial != null) initial.requestFocus();
        });
    }

    public void openApiModal() {
        if (isCpuComparisonModalActive || isCpuSimulationModalActive || isGraphSimulationModalActive) closeModal();
        if (apiModalNode == null) return;
        modalOverlay.getStyleClass().remove("modal-overlay-solid");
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
        if (!AppState.getInstance().isLoggedIn()) {
            // Cannot dismiss login screen if unauthenticated!
            return;
        }
        if (cpuComparisonModalController != null && isCpuComparisonModalActive) {
            cpuComparisonModalController.cancelAndClose();
            isCpuComparisonModalActive = false;
        }
        if (cpuSimulationModalController != null && isCpuSimulationModalActive) {
            cpuSimulationModalController.cancelAndClose();
            isCpuSimulationModalActive = false;
        }
        if (graphSimulationModalController != null && isGraphSimulationModalActive) {
            graphSimulationModalController.cancelAndClose();
            isGraphSimulationModalActive = false;
        }
        modalOverlay.setVisible(false);
        modalOverlay.setManaged(false);
        modalOverlay.getStyleClass().remove("modal-overlay-solid");
        modalCardContainer.getChildren().clear();
        restoreDefaultButtons();

        if (lastModalTriggerNode != null) {
            Node toFocus = lastModalTriggerNode;
            lastModalTriggerNode = null;
            Platform.runLater(toFocus::requestFocus);
        }
    }

    public CpuComparisonModalController openCpuComparisonModal(Node triggerNode) {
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
        this.lastModalTriggerNode = triggerNode;
        restoreDefaultButtons();
        suspendDefaultButtons(contentArea);

        isCpuComparisonModalActive = true;
        modalOverlay.getStyleClass().remove("modal-overlay-solid");
        modalCardContainer.getChildren().setAll(cpuComparisonModalNode);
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

    public CpuComparisonModalController getCpuComparisonModalController() {
        return cpuComparisonModalController;
    }

    public CpuSimulationModalController openCpuSimulationModal(Node triggerNode) {
        if (!AppState.getInstance().isLoggedIn()) {
            openAuthModal("login");
            return null;
        }
        if (isCpuComparisonModalActive || isGraphSimulationModalActive) closeModal();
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
        this.lastModalTriggerNode = triggerNode;
        restoreDefaultButtons();
        suspendDefaultButtons(contentArea);

        isCpuSimulationModalActive = true;
        modalOverlay.getStyleClass().remove("modal-overlay-solid");
        modalCardContainer.getChildren().setAll(cpuSimulationModalNode);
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

    public CpuSimulationModalController getCpuSimulationModalController() {
        return cpuSimulationModalController;
    }

    public GraphSimulationModalController openGraphSimulationModal(Node triggerNode) {
        if (!AppState.getInstance().isLoggedIn()) {
            openAuthModal("login");
            return null;
        }
        if (isCpuComparisonModalActive || isCpuSimulationModalActive) closeModal();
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

        if (sidebar != null) {
            sidebar.getStyleClass().remove("sidebar-collapsed");
            if (collapsed) {
                sidebar.getStyleClass().add("sidebar-collapsed");
            }
        }

        boolean visibleText = !collapsed;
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
        String initials = user != null ? user.getInitials() : "?";
        String displayName = user != null && user.getFullName() != null && !user.getFullName().isBlank()
                ? user.getFullName()
                : (user != null ? user.getUsername() : "Chưa đăng nhập");

        if (sidebarAvatarText != null) sidebarAvatarText.setText(initials);
        if (sidebarAccountName != null) sidebarAccountName.setText(displayName);
    }

    private void showAccountMenu() {
        ContextMenu menu = new ContextMenu();
        boolean loggedIn = AppState.getInstance().isLoggedIn();

        MenuItem itemProfile = new MenuItem("Quản lý tài khoản");
        itemProfile.setGraphic(IconHelper.createIcon("user-round", 14, "icon"));
        itemProfile.setOnAction(e -> AppState.getInstance().navigateTo("account"));
        menu.getItems().add(itemProfile);

        MenuItem itemDatasets = new MenuItem("Bộ dữ liệu của tôi");
        itemDatasets.setGraphic(IconHelper.createIcon("database", 14, "icon"));
        itemDatasets.setOnAction(e -> AppState.getInstance().navigateTo("datasets"));
        menu.getItems().add(itemDatasets);

        if (loggedIn) {
            MenuItem itemSettings = new MenuItem("Cập nhật thông tin");
            itemSettings.setGraphic(IconHelper.createIcon("settings-2", 14, "icon"));
            itemSettings.setOnAction(e -> openUpdateModal());
            menu.getItems().add(itemSettings);

            menu.getItems().add(new SeparatorMenuItem());

            MenuItem itemLogout = new MenuItem("Đăng xuất");
            itemLogout.setGraphic(IconHelper.createIcon("log-out", 14, "icon-danger"));
            itemLogout.setOnAction(e -> {
                disposePermanently();
                com.algorithmstudio.App.logout();
            });
            menu.getItems().add(itemLogout);
        } else {
            MenuItem itemLogin = new MenuItem("Đăng nhập");
            itemLogin.setGraphic(IconHelper.createIcon("log-in", 14, "icon"));
            itemLogin.setOnAction(e -> com.algorithmstudio.App.showLoginView());
            menu.getItems().add(itemLogin);

            MenuItem itemRegister = new MenuItem("Đăng ký");
            itemRegister.setGraphic(IconHelper.createIcon("user-plus", 14, "icon"));
            itemRegister.setOnAction(e -> com.algorithmstudio.App.showLoginView());
            menu.getItems().add(itemRegister);
        }

        if (sidebarAccountRow != null) {
            boolean collapsed = AppState.getInstance().isSidebarCollapsed();
            if (collapsed) {
                menu.show(sidebarAccountRow, Side.RIGHT, 8, -40);
            } else {
                menu.show(sidebarAccountRow, Side.TOP, 0, -8);
            }
        }
    }

    private void updateServerStatus(ClientSessionCoordinator.SessionState state) {
        if (serverStatusDot == null || serverStatusText == null) return;
        switch (state) {
            case AUTHENTICATED -> {
                serverStatusDot.setStyle("-fx-fill: -color-success;");
                serverStatusText.setText("Máy chủ trực tuyến");
            }
            case CONNECTING -> {
                serverStatusDot.setStyle("-fx-fill: -color-warning;");
                serverStatusText.setText("Đang kết nối máy chủ...");
            }
            case DISCONNECTED -> {
                serverStatusDot.setStyle("-fx-fill: -color-danger;");
                serverStatusText.setText("Mất kết nối máy chủ");
            }
        }
    }
}
