package com.algorithmstudio.controller;

import com.algorithmstudio.model.User;
import com.algorithmstudio.util.AppState;
import com.algorithmstudio.util.IconHelper;
import com.algorithmstudio.util.ThemeManager;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.fxml.Initializable;
import javafx.geometry.Side;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.*;
import javafx.scene.shape.Circle;

import java.io.IOException;
import java.net.URL;
import java.util.HashMap;
import java.util.Map;
import java.util.ResourceBundle;

public class MainController implements Initializable {

    // Sidebar
    @FXML private VBox sidebar;
    @FXML private StackPane brandMark;
    @FXML private VBox brandCopy;
    @FXML private Button btnSidebarToggle;
    @FXML private Label navSectionLabel;

    @FXML private Button btnNavLanding;
    @FXML private Button btnNavOverview;
    @FXML private Button btnNavGraph;
    @FXML private Button btnNavCpu;
    @FXML private Button btnNavDatasets;
    @FXML private Button btnNavAccount;

    @FXML private Circle serverStatusDot;
    @FXML private Label serverStatusText;
    @FXML private HBox serverStatusBox;

    @FXML private Button accountTrigger;
    @FXML private Label accountAvatarText;
    @FXML private VBox accountCopy;
    @FXML private Label accountName;
    @FXML private Label accountRole;
    @FXML private StackPane accountChevron;

    // Topbar
    @FXML private Label breadcrumbCurrent;
    @FXML private Label pageTitle;
    @FXML private Button btnThemeToggle;
    @FXML private Button btnApiContract;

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

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        // Setup icons
        brandMark.getChildren().add(IconHelper.createIcon("waypoints", 18, "icon-white"));
        btnSidebarToggle.setGraphic(IconHelper.createIcon("panel-left-close", 16, "icon"));

        btnNavLanding.setGraphic(IconHelper.createIcon("house", 16, "icon"));
        btnNavOverview.setGraphic(IconHelper.createIcon("layout-dashboard", 16, "icon"));
        btnNavGraph.setGraphic(IconHelper.createIcon("route", 16, "icon"));
        btnNavCpu.setGraphic(IconHelper.createIcon("bar-chart-3", 16, "icon"));
        btnNavDatasets.setGraphic(IconHelper.createIcon("database", 16, "icon"));
        btnNavAccount.setGraphic(IconHelper.createIcon("user-round", 16, "icon"));

        accountChevron.getChildren().add(IconHelper.createIcon("chevron-up", 14, "icon-muted"));

        btnThemeToggle.setGraphic(IconHelper.createIcon("sun", 16, "icon"));
        btnApiContract.setGraphic(IconHelper.createIcon("plug", 15, "icon"));

        // Setup navigation button events
        btnNavLanding.setOnAction(e -> AppState.getInstance().navigateTo("landing"));
        btnNavOverview.setOnAction(e -> AppState.getInstance().navigateTo("overview"));
        btnNavGraph.setOnAction(e -> AppState.getInstance().navigateTo("graph"));
        btnNavCpu.setOnAction(e -> AppState.getInstance().navigateTo("cpu"));
        btnNavDatasets.setOnAction(e -> AppState.getInstance().navigateTo("datasets"));
        btnNavAccount.setOnAction(e -> AppState.getInstance().navigateTo("account"));

        // Sidebar collapse toggle
        btnSidebarToggle.setOnAction(e -> toggleSidebar());

        // Theme toggle
        btnThemeToggle.setOnAction(e -> {
            ThemeManager.toggleTheme();
            boolean isDark = "dark".equalsIgnoreCase(AppState.getInstance().getCurrentTheme());
            btnThemeToggle.setGraphic(IconHelper.createIcon(isDark ? "moon" : "sun", 16, "icon"));
            btnThemeToggle.setTooltip(new Tooltip(isDark ? "Chuyển sang giao diện sáng" : "Chuyển sang giao diện tối"));
        });

        // API Contract Modal button
        btnApiContract.setOnAction(e -> openApiModal());

        // Account trigger popup menu
        accountTrigger.setOnAction(e -> showAccountMenu());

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

        // Listen for global navigation events
        AppState.getInstance().addNavigationListener(this::showView);

        // Listen for user changes
        AppState.getInstance().addUserListener(this::syncAccountTrigger);
        syncAccountTrigger(AppState.getInstance().getCurrentUser());

        // Preload modals
        initModals();

        // Show default initial view
        showView("landing");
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
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    public void showView(String viewId) {
        // Reset nav button active states
        btnNavLanding.getStyleClass().remove("nav-button-active");
        btnNavOverview.getStyleClass().remove("nav-button-active");
        btnNavGraph.getStyleClass().remove("nav-button-active");
        btnNavCpu.getStyleClass().remove("nav-button-active");
        btnNavDatasets.getStyleClass().remove("nav-button-active");
        btnNavAccount.getStyleClass().remove("nav-button-active");

        String currentNavTitle;
        String currentBreadcrumb;

        switch (viewId.toLowerCase()) {
            case "overview" -> {
                btnNavOverview.getStyleClass().add("nav-button-active");
                currentNavTitle = "Trực quan thuật toán";
                currentBreadcrumb = "Tổng quan";
            }
            case "graph" -> {
                btnNavGraph.getStyleClass().add("nav-button-active");
                currentNavTitle = "Tìm đường đi ngắn nhất";
                currentBreadcrumb = "Đường đi ngắn nhất";
            }
            case "cpu" -> {
                btnNavCpu.getStyleClass().add("nav-button-active");
                currentNavTitle = "Lập lịch CPU";
                currentBreadcrumb = "Lập lịch CPU";
            }
            case "datasets" -> {
                btnNavDatasets.getStyleClass().add("nav-button-active");
                currentNavTitle = "Kho dữ liệu mẫu";
                currentBreadcrumb = "Bộ dữ liệu";
            }
            case "account" -> {
                btnNavAccount.getStyleClass().add("nav-button-active");
                currentNavTitle = "Quản lý tài khoản";
                currentBreadcrumb = "Tài khoản";
            }
            default -> {
                btnNavLanding.getStyleClass().add("nav-button-active");
                currentNavTitle = "Chào mừng đến Algorithm Studio";
                currentBreadcrumb = "Bắt đầu";
            }
        }

        breadcrumbCurrent.setText(currentBreadcrumb);
        pageTitle.setText(currentNavTitle);

        Node viewNode = viewCache.computeIfAbsent(viewId.toLowerCase(), this::loadView);
        if (viewNode != null) {
            contentArea.getChildren().setAll(viewNode);
            contentScrollPane.setVvalue(0.0);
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
            return node;
        } catch (IOException e) {
            e.printStackTrace();
            Label errorLabel = new Label("Không thể tải màn hình: " + viewId + "\n" + e.getMessage());
            errorLabel.setStyle("-fx-text-fill: -fx-color-danger; -fx-padding: 30px;");
            return errorLabel;
        }
    }

    public void openAuthModal(String tab) {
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
    }

    public void openUpdateModal() {
        if (!AppState.getInstance().isLoggedIn()) {
            openAuthModal("login");
            return;
        }
        if (updateModalNode == null) return;
        updateModalController.loadCurrentUser();

        modalOverlay.getStyleClass().remove("modal-overlay-solid");
        modalCardContainer.getChildren().setAll(updateModalNode);
        modalOverlay.setVisible(true);
        modalOverlay.setManaged(true);
        modalOverlay.requestFocus();
    }

    public void openApiModal() {
        if (apiModalNode == null) return;
        modalOverlay.getStyleClass().remove("modal-overlay-solid");
        modalCardContainer.getChildren().setAll(apiModalNode);
        modalOverlay.setVisible(true);
        modalOverlay.setManaged(true);
        modalOverlay.requestFocus();
    }

    public void closeModal() {
        if (!AppState.getInstance().isLoggedIn()) {
            // Cannot dismiss login screen if unauthenticated!
            return;
        }
        modalOverlay.setVisible(false);
        modalOverlay.setManaged(false);
        modalOverlay.getStyleClass().remove("modal-overlay-solid");
        modalCardContainer.getChildren().clear();
    }

    private void toggleSidebar() {
        boolean collapsed = !AppState.getInstance().isSidebarCollapsed();
        AppState.getInstance().setSidebarCollapsed(collapsed);

        sidebar.setPrefWidth(collapsed ? 72 : 256);
        sidebar.setMinWidth(collapsed ? 72 : 256);
        sidebar.setMaxWidth(collapsed ? 72 : 256);

        brandCopy.setVisible(!collapsed);
        brandCopy.setManaged(!collapsed);

        navSectionLabel.setVisible(!collapsed);
        navSectionLabel.setManaged(!collapsed);

        serverStatusText.setVisible(!collapsed);
        serverStatusText.setManaged(!collapsed);

        accountCopy.setVisible(!collapsed);
        accountCopy.setManaged(!collapsed);
        accountChevron.setVisible(!collapsed);
        accountChevron.setManaged(!collapsed);

        btnSidebarToggle.setGraphic(IconHelper.createIcon(collapsed ? "panel-left-open" : "panel-left-close", 16, "icon"));

        btnNavLanding.setText(collapsed ? "" : "Bắt đầu");
        btnNavOverview.setText(collapsed ? "" : "Tổng quan");
        btnNavGraph.setText(collapsed ? "" : "Đường đi ngắn nhất");
        btnNavCpu.setText(collapsed ? "" : "Lập lịch CPU");
        btnNavDatasets.setText(collapsed ? "" : "Bộ dữ liệu");
        btnNavAccount.setText(collapsed ? "" : "Tài khoản");

        if (collapsed) {
            btnNavLanding.setTooltip(new Tooltip("Bắt đầu"));
            btnNavOverview.setTooltip(new Tooltip("Tổng quan"));
            btnNavGraph.setTooltip(new Tooltip("Đường đi ngắn nhất"));
            btnNavCpu.setTooltip(new Tooltip("Lập lịch CPU"));
            btnNavDatasets.setTooltip(new Tooltip("Bộ dữ liệu"));
            btnNavAccount.setTooltip(new Tooltip("Tài khoản"));
        } else {
            btnNavLanding.setTooltip(null);
            btnNavOverview.setTooltip(null);
            btnNavGraph.setTooltip(null);
            btnNavCpu.setTooltip(null);
            btnNavDatasets.setTooltip(null);
            btnNavAccount.setTooltip(null);
        }
    }

    private void syncAccountTrigger(User user) {
        if (user != null) {
            accountAvatarText.setText(user.getInitials());
            accountName.setText(user.getFullName() != null && !user.getFullName().isBlank() ? user.getFullName() : user.getUsername());
            accountRole.setText("User workspace");
        } else {
            accountAvatarText.setText("?");
            accountName.setText("Chưa đăng nhập");
            accountRole.setText("Guest");
        }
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

        menu.show(accountTrigger, Side.TOP, 0, -8);
    }
}
