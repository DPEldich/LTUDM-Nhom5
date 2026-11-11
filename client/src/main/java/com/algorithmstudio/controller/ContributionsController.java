package com.algorithmstudio.controller;

import com.algorithmstudio.model.User;
import com.algorithmstudio.protocol.dto.dataset.DatasetListRequestDto;
import com.algorithmstudio.protocol.dto.dataset.DatasetListResponseDto;
import com.algorithmstudio.protocol.dto.dataset.DatasetSummaryDto;
import com.algorithmstudio.service.remote.ClientSessionCoordinator;
import com.algorithmstudio.service.remote.RemoteDatasetClient;
import com.algorithmstudio.util.AppState;
import com.algorithmstudio.util.IconHelper;
import javafx.application.Platform;
import javafx.beans.value.ChangeListener;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.net.URL;
import java.util.List;
import java.util.Objects;
import java.util.ResourceBundle;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

/**
 * Controller for the Contributions Hall of Fame screen (CONTRIBUTIONS-01).
 * Displays two independent Top 10 tables: "Được star nhiều nhất" and "Được dùng nhiều nhất".
 * Features independent per-table request epochs, generation guards, safe off-FX async fetching
 * without cancelling shared transport, Liquid Glass rendering, and responsive wide/narrow layout adaptivity.
 */
public class ContributionsController implements Initializable {

    public static final String SORT_TOP_STAR = "TOP_STAR";
    public static final String SORT_TOP_USAGE = "TOP_USAGE";
    public static final int RANKING_PAGE_SIZE = 10;
    public static final double BREAKPOINT_WIDE = 1080.0;

    // --- FXML Bindings ---
    @FXML private ScrollPane scrollPane;
    @FXML private VBox workspaceRoot;
    @FXML private StackPane iconHeaderAward;
    @FXML private Button btnRefreshAll;

    @FXML private GridPane tablesContainer;

    // Card 1: Top Star
    @FXML private VBox cardTopStar;
    @FXML private StackPane iconCardStar;
    @FXML private Button btnRefreshStar;
    @FXML private StackPane contentAreaStar;
    @FXML private VBox loadingBoxStar;
    @FXML private VBox errorBoxStar;
    @FXML private StackPane iconErrorStar;
    @FXML private Label lblErrorStar;
    @FXML private Button btnRetryStar;
    @FXML private VBox emptyBoxStar;
    @FXML private StackPane iconEmptyStar;
    @FXML private VBox tableBoxStar;
    @FXML private VBox rowsContainerStar;

    // Card 2: Top Usage
    @FXML private VBox cardTopUsage;
    @FXML private StackPane iconCardUsage;
    @FXML private Button btnRefreshUsage;
    @FXML private StackPane contentAreaUsage;
    @FXML private VBox loadingBoxUsage;
    @FXML private VBox errorBoxUsage;
    @FXML private StackPane iconErrorUsage;
    @FXML private Label lblErrorUsage;
    @FXML private Button btnRetryUsage;
    @FXML private VBox emptyBoxUsage;
    @FXML private StackPane iconEmptyUsage;
    @FXML private VBox tableBoxUsage;
    @FXML private VBox rowsContainerUsage;

    // --- State and Concurrency Management ---
    private final RemoteDatasetClient datasetClient;

    // Separate tokens for independent tables
    private final AtomicLong starRequestEpoch = new AtomicLong(0);
    private final AtomicLong usageRequestEpoch = new AtomicLong(0);
    private final AtomicLong controllerGeneration = new AtomicLong(0);
    private long lastLoadedSessionGeneration = -1;

    private final Consumer<User> userListener = this::onUserChanged;
    private final Consumer<ClientSessionCoordinator.SessionState> sessionListener = this::onSessionStateChanged;

    private volatile boolean disposed = false;
    private volatile boolean viewActive = false;
    private Boolean currentLayoutWide = null;

    private ChangeListener<Number> widthListener;

    public ContributionsController() {
        this(RemoteDatasetClient.getInstance());
    }

    public ContributionsController(RemoteDatasetClient datasetClient) {
        this.datasetClient = Objects.requireNonNull(datasetClient, "datasetClient cannot be null");
    }

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        setupIcons();
        setupActions();
        setupResponsiveLayout();

        // Listen for session and user state changes
        ClientSessionCoordinator.getInstance().addSessionStateListener(sessionListener);
        AppState.getInstance().addUserListener(userListener);
    }

    private void setupIcons() {
        if (iconHeaderAward != null) {
            iconHeaderAward.getChildren().setAll(IconHelper.createColoredIcon("trophy-header", 26, "contributions-header-trophy"));
        }
        if (btnRefreshAll != null) {
            btnRefreshAll.setGraphic(IconHelper.createColoredIcon("refresh", 16, "contributions-refresh-icon"));
        }
        if (iconCardStar != null) {
            iconCardStar.getChildren().setAll(IconHelper.createColoredIcon("top-star", 18, "contributions-card-star-icon"));
        }
        if (btnRefreshStar != null) {
            btnRefreshStar.setGraphic(IconHelper.createColoredIcon("refresh", 14, "contributions-refresh-icon"));
        }
        if (iconErrorStar != null) {
            iconErrorStar.getChildren().setAll(IconHelper.createColoredIcon("error", 32, "contributions-error-icon"));
        }
        if (iconEmptyStar != null) {
            iconEmptyStar.getChildren().setAll(IconHelper.createColoredIcon("empty-database", 32, "contributions-empty-icon"));
        }

        if (iconCardUsage != null) {
            iconCardUsage.getChildren().setAll(IconHelper.createColoredIcon("top-usage", 18, "contributions-card-usage-icon"));
        }
        if (btnRefreshUsage != null) {
            btnRefreshUsage.setGraphic(IconHelper.createColoredIcon("refresh", 14, "contributions-refresh-icon"));
        }
        if (iconErrorUsage != null) {
            iconErrorUsage.getChildren().setAll(IconHelper.createColoredIcon("error", 32, "contributions-error-icon"));
        }
        if (iconEmptyUsage != null) {
            iconEmptyUsage.getChildren().setAll(IconHelper.createColoredIcon("empty-database", 32, "contributions-empty-icon"));
        }
    }

    private void setupActions() {
        if (btnRefreshAll != null) {
            btnRefreshAll.setOnAction(e -> refreshAll());
        }
        if (btnRefreshStar != null) {
            btnRefreshStar.setOnAction(e -> refreshStarTable());
        }
        if (btnRetryStar != null) {
            btnRetryStar.setOnAction(e -> refreshStarTable());
        }
        if (btnRefreshUsage != null) {
            btnRefreshUsage.setOnAction(e -> refreshUsageTable());
        }
        if (btnRetryUsage != null) {
            btnRetryUsage.setOnAction(e -> refreshUsageTable());
        }
    }

    private void setupResponsiveLayout() {
        if (scrollPane != null && tablesContainer != null) {
            widthListener = (obs, oldVal, newVal) -> {
                if (newVal != null) {
                    applyLayoutMode(newVal.doubleValue());
                }
            };
            scrollPane.widthProperty().addListener(widthListener);
            Platform.runLater(() -> applyLayoutMode(scrollPane.getWidth()));
        }
    }

    public void applyLayoutMode(double containerWidth) {
        if (tablesContainer == null || cardTopStar == null || cardTopUsage == null) return;
        boolean wide = (containerWidth <= 0 || containerWidth >= BREAKPOINT_WIDE);

        // Avoid detach and rebuild on every width pixel if layout mode is unchanged
        if (currentLayoutWide != null && currentLayoutWide.booleanValue() == wide) {
            return;
        }
        currentLayoutWide = wide;

        tablesContainer.getChildren().clear();
        tablesContainer.getColumnConstraints().clear();
        tablesContainer.getRowConstraints().clear();

        if (wide) {
            ColumnConstraints col1 = new ColumnConstraints();
            col1.setPercentWidth(50);
            col1.setHgrow(Priority.ALWAYS);
            ColumnConstraints col2 = new ColumnConstraints();
            col2.setPercentWidth(50);
            col2.setHgrow(Priority.ALWAYS);
            tablesContainer.getColumnConstraints().addAll(col1, col2);

            GridPane.setConstraints(cardTopStar, 0, 0);
            GridPane.setConstraints(cardTopUsage, 1, 0);
        } else {
            ColumnConstraints col = new ColumnConstraints();
            col.setPercentWidth(100);
            col.setHgrow(Priority.ALWAYS);
            tablesContainer.getColumnConstraints().add(col);

            GridPane.setConstraints(cardTopStar, 0, 0);
            GridPane.setConstraints(cardTopUsage, 0, 1);
        }
        tablesContainer.getChildren().addAll(cardTopStar, cardTopUsage);
    }

    // =========================================================================
    // Lifecycle Management
    // =========================================================================

    public void onNavigatedTo() {
        this.viewActive = true;
        this.lastLoadedSessionGeneration = ClientSessionCoordinator.getInstance().getGeneration();
        refreshAll();
    }

    public void onNavigatedFrom() {
        this.viewActive = false;
        // Invalidate both pending tables without cancelling underlying network RPCs
        starRequestEpoch.incrementAndGet();
        usageRequestEpoch.incrementAndGet();
        controllerGeneration.incrementAndGet();
    }

    public void dispose() {
        this.disposed = true;
        this.viewActive = false;
        starRequestEpoch.incrementAndGet();
        usageRequestEpoch.incrementAndGet();
        controllerGeneration.incrementAndGet();

        if (scrollPane != null && widthListener != null) {
            scrollPane.widthProperty().removeListener(widthListener);
        }

        ClientSessionCoordinator.getInstance().removeSessionStateListener(sessionListener);
        AppState.getInstance().removeUserListener(userListener);
    }

    private void onSessionStateChanged(ClientSessionCoordinator.SessionState state) {
        if (disposed) return;
        if (!Platform.isFxApplicationThread()) {
            Platform.runLater(() -> onSessionStateChanged(state));
            return;
        }

        // On actual reconnection/re-authentication when view is active, refresh tables
        if (state == ClientSessionCoordinator.SessionState.AUTHENTICATED
                || state == ClientSessionCoordinator.SessionState.TRIAL_CONNECTED) {
            long currentGen = ClientSessionCoordinator.getInstance().getGeneration();
            if (viewActive && !disposed && currentGen != lastLoadedSessionGeneration) {
                lastLoadedSessionGeneration = currentGen;
                refreshAll();
            }
        } else if (state == ClientSessionCoordinator.SessionState.DISCONNECTED) {
            // Invalidate pending requests so stale arrivals are dropped
            starRequestEpoch.incrementAndGet();
            usageRequestEpoch.incrementAndGet();
            controllerGeneration.incrementAndGet();

            if (viewActive && !disposed) {
                showErrorState(errorBoxStar, lblErrorStar, loadingBoxStar, emptyBoxStar, tableBoxStar,
                        new IllegalStateException("Mất kết nối máy chủ. Vui lòng thử lại."));
                showErrorState(errorBoxUsage, lblErrorUsage, loadingBoxUsage, emptyBoxUsage, tableBoxUsage,
                        new IllegalStateException("Mất kết nối máy chủ. Vui lòng thử lại."));
            }
        }
    }

    private void onUserChanged(User user) {
        if (disposed) return;
        if (!Platform.isFxApplicationThread()) {
            Platform.runLater(() -> onUserChanged(user));
            return;
        }

        // Account switch invalidates pending requests on both tables even if hidden
        starRequestEpoch.incrementAndGet();
        usageRequestEpoch.incrementAndGet();
        controllerGeneration.incrementAndGet();

        if (viewActive && !disposed) {
            lastLoadedSessionGeneration = ClientSessionCoordinator.getInstance().getGeneration();
            refreshAll();
        }
    }

    // =========================================================================
    // Data Loading & Ranking Queries
    // =========================================================================

    public void refreshAll() {
        if (disposed || !viewActive) return;
        long sessionEpoch = ClientSessionCoordinator.getInstance().getGeneration();
        lastLoadedSessionGeneration = sessionEpoch;

        refreshStarTableInternal(sessionEpoch);
        refreshUsageTableInternal(sessionEpoch);
    }

    public void refreshStarTable() {
        if (disposed || !viewActive) return;
        long sessionEpoch = ClientSessionCoordinator.getInstance().getGeneration();
        refreshStarTableInternal(sessionEpoch);
    }

    public void refreshUsageTable() {
        if (disposed || !viewActive) return;
        long sessionEpoch = ClientSessionCoordinator.getInstance().getGeneration();
        refreshUsageTableInternal(sessionEpoch);
    }

    private void refreshStarTableInternal(long sessionEpoch) {
        // Independent token: only increments starRequestEpoch
        long epoch = starRequestEpoch.incrementAndGet();
        long gen = controllerGeneration.get();

        showLoadingState(loadingBoxStar, errorBoxStar, emptyBoxStar, tableBoxStar);
        DatasetListRequestDto request = new DatasetListRequestDto("ALL", "PUBLIC", "", 1, RANKING_PAGE_SIZE, SORT_TOP_STAR);

        try {
            CompletableFuture<DatasetListResponseDto> future = datasetClient.listAsync(request);
            future.whenComplete((response, ex) -> Platform.runLater(() -> {
                if (isStarStale(epoch, gen, sessionEpoch)) return;

                if (ex != null) {
                    showErrorState(errorBoxStar, lblErrorStar, loadingBoxStar, emptyBoxStar, tableBoxStar, ex);
                } else if (response == null || response.getItems() == null || response.getItems().isEmpty()) {
                    showEmptyState(emptyBoxStar, loadingBoxStar, errorBoxStar, tableBoxStar);
                } else {
                    renderStarRows(response.getItems());
                    showTableState(tableBoxStar, loadingBoxStar, errorBoxStar, emptyBoxStar);
                }
            }));
        } catch (RuntimeException syncEx) {
            showErrorState(errorBoxStar, lblErrorStar, loadingBoxStar, emptyBoxStar, tableBoxStar, syncEx);
        }
    }

    private void refreshUsageTableInternal(long sessionEpoch) {
        // Independent token: only increments usageRequestEpoch
        long epoch = usageRequestEpoch.incrementAndGet();
        long gen = controllerGeneration.get();

        showLoadingState(loadingBoxUsage, errorBoxUsage, emptyBoxUsage, tableBoxUsage);
        DatasetListRequestDto request = new DatasetListRequestDto("ALL", "PUBLIC", "", 1, RANKING_PAGE_SIZE, SORT_TOP_USAGE);

        try {
            CompletableFuture<DatasetListResponseDto> future = datasetClient.listAsync(request);
            future.whenComplete((response, ex) -> Platform.runLater(() -> {
                if (isUsageStale(epoch, gen, sessionEpoch)) return;

                if (ex != null) {
                    showErrorState(errorBoxUsage, lblErrorUsage, loadingBoxUsage, emptyBoxUsage, tableBoxUsage, ex);
                } else if (response == null || response.getItems() == null || response.getItems().isEmpty()) {
                    showEmptyState(emptyBoxUsage, loadingBoxUsage, errorBoxUsage, tableBoxUsage);
                } else {
                    renderUsageRows(response.getItems());
                    showTableState(tableBoxUsage, loadingBoxUsage, errorBoxUsage, emptyBoxUsage);
                }
            }));
        } catch (RuntimeException syncEx) {
            showErrorState(errorBoxUsage, lblErrorUsage, loadingBoxUsage, emptyBoxUsage, tableBoxUsage, syncEx);
        }
    }

    private boolean isStarStale(long epoch, long gen, long sessionEpoch) {
        return disposed || !viewActive || epoch != starRequestEpoch.get()
                || gen != controllerGeneration.get()
                || sessionEpoch != ClientSessionCoordinator.getInstance().getGeneration();
    }

    private boolean isUsageStale(long epoch, long gen, long sessionEpoch) {
        return disposed || !viewActive || epoch != usageRequestEpoch.get()
                || gen != controllerGeneration.get()
                || sessionEpoch != ClientSessionCoordinator.getInstance().getGeneration();
    }

    // =========================================================================
    // Row Rendering & Liquid Glass Medals
    // =========================================================================

    public void renderStarRows(List<DatasetSummaryDto> items) {
        if (rowsContainerStar == null) return;
        rowsContainerStar.getChildren().clear();

        int rank = 1;
        for (DatasetSummaryDto item : items) {
            rowsContainerStar.getChildren().add(createRankingRow(rank, item));
            rank++;
        }
    }

    public void renderUsageRows(List<DatasetSummaryDto> items) {
        if (rowsContainerUsage == null) return;
        rowsContainerUsage.getChildren().clear();

        int rank = 1;
        for (DatasetSummaryDto item : items) {
            rowsContainerUsage.getChildren().add(createRankingRow(rank, item));
            rank++;
        }
    }

    private HBox createRankingRow(int rank, DatasetSummaryDto item) {
        HBox row = new HBox(8);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().add("table-data-row");

        // 1. Rank Medal / Badge (#1 Gold, #2 Silver, #3 Bronze, #4-10 Neutral)
        Label rankBadge = new Label(String.valueOf(rank));
        rankBadge.getStyleClass().add("rank-badge");
        if (rank == 1) {
            rankBadge.getStyleClass().add("rank-gold");
            rankBadge.setTooltip(new Tooltip("Hạng nhất (Top 1)"));
        } else if (rank == 2) {
            rankBadge.getStyleClass().add("rank-silver");
            rankBadge.setTooltip(new Tooltip("Hạng nhì (Top 2)"));
        } else if (rank == 3) {
            rankBadge.getStyleClass().add("rank-bronze");
            rankBadge.setTooltip(new Tooltip("Hạng ba (Top 3)"));
        } else {
            rankBadge.getStyleClass().add("rank-neutral");
            rankBadge.setTooltip(new Tooltip("Hạng " + rank));
        }
        rankBadge.setMinWidth(32);
        rankBadge.setPrefWidth(32);
        rankBadge.setMaxWidth(32);
        rankBadge.setAlignment(Pos.CENTER);

        // 2. Title Cell (With full-title tooltip)
        Label titleLbl = new Label(item.getTitle() != null ? item.getTitle() : "(Chưa đặt tên)");
        titleLbl.getStyleClass().add("row-cell-title");
        titleLbl.setMinWidth(0);
        titleLbl.setPrefWidth(120);
        titleLbl.setMaxWidth(Double.MAX_VALUE);
        titleLbl.setEllipsisString("...");
        HBox.setHgrow(titleLbl, Priority.ALWAYS);

        String tipText = item.getTitle();
        if (item.getDescription() != null && !item.getDescription().isBlank()) {
            tipText += "\n" + item.getDescription();
        }
        titleLbl.setTooltip(new Tooltip(tipText));

        // 3. Contributor / Author (Fallback to "Hệ thống" when owner is absent)
        String authorName = (item.getOwnerUsername() != null && !item.getOwnerUsername().isBlank())
                ? item.getOwnerUsername()
                : "Hệ thống";
        Label authorLbl = new Label(authorName);
        authorLbl.getStyleClass().add("row-cell-author");
        authorLbl.setMinWidth(95);
        authorLbl.setPrefWidth(95);
        authorLbl.setMaxWidth(95);
        authorLbl.setEllipsisString("...");
        authorLbl.setTooltip(new Tooltip("Người đóng góp: " + authorName));

        // 4. Type Badge (GRAPH or CPU)
        String type = item.getType() != null ? item.getType().toUpperCase() : "GRAPH";
        Label typeBadge = new Label(type);
        typeBadge.getStyleClass().add("badge-type");
        if ("CPU".equalsIgnoreCase(type)) {
            typeBadge.getStyleClass().add("badge-type-cpu");
        } else {
            typeBadge.getStyleClass().add("badge-type-graph");
        }
        typeBadge.setMinWidth(62);
        typeBadge.setPrefWidth(62);
        typeBadge.setMaxWidth(62);
        typeBadge.setAlignment(Pos.CENTER);

        // 5. Star Stat Cell
        HBox starBox = new HBox(4);
        starBox.setAlignment(Pos.CENTER_RIGHT);
        starBox.setMinWidth(52);
        starBox.setPrefWidth(52);
        starBox.setMaxWidth(52);
        Node starIcon = IconHelper.createColoredIcon("star-row", 12, "row-cell-star-icon");
        Label starLbl = new Label(String.valueOf(item.getStarCount()));
        starLbl.getStyleClass().add("row-cell-stat");
        starBox.getChildren().addAll(starIcon, starLbl);
        Tooltip.install(starBox, new Tooltip(item.getStarCount() + " lượt đánh giá yêu thích (star)"));

        // 6. Usage Stat Cell (Authoritative successful DATASET_LOAD count)
        HBox usageBox = new HBox(4);
        usageBox.setAlignment(Pos.CENTER_RIGHT);
        usageBox.setMinWidth(68);
        usageBox.setPrefWidth(68);
        usageBox.setMaxWidth(68);
        Label usageLbl = new Label(String.valueOf(item.getUsageCount()));
        usageLbl.getStyleClass().add("row-cell-stat");
        usageBox.getChildren().add(usageLbl);
        Tooltip.install(usageBox, new Tooltip(item.getUsageCount() + " lượt nạp sử dụng thành công"));

        row.getChildren().addAll(rankBadge, titleLbl, authorLbl, typeBadge, starBox, usageBox);
        return row;
    }

    // =========================================================================
    // State Switching Helpers
    // =========================================================================

    private void showLoadingState(VBox loading, VBox error, VBox empty, VBox table) {
        setVisible(loading, true);
        setVisible(error, false);
        setVisible(empty, false);
        setVisible(table, false);
    }

    private void showErrorState(VBox error, Label errLbl, VBox loading, VBox empty, VBox table, Throwable ex) {
        setVisible(loading, false);
        setVisible(error, true);
        setVisible(empty, false);
        setVisible(table, false);
        if (errLbl != null) {
            String msg = ex.getMessage();
            if (msg == null || msg.isBlank()) msg = "Không thể kết nối đến máy chủ.";
            errLbl.setText(msg);
        }
    }

    private void showEmptyState(VBox empty, VBox loading, VBox error, VBox table) {
        setVisible(loading, false);
        setVisible(error, false);
        setVisible(empty, true);
        setVisible(table, false);
    }

    private void showTableState(VBox table, VBox loading, VBox error, VBox empty) {
        setVisible(loading, false);
        setVisible(error, false);
        setVisible(empty, false);
        setVisible(table, true);
    }

    private void setVisible(Node node, boolean visible) {
        if (node != null) {
            node.setVisible(visible);
            node.setManaged(visible);
        }
    }

    // =========================================================================
    // Getters for Testing & Inspections
    // =========================================================================

    public ScrollPane getScrollPane() { return scrollPane; }
    public VBox getWorkspaceRoot() { return workspaceRoot; }
    public Button getBtnRefreshAll() { return btnRefreshAll; }
    public GridPane getTablesContainer() { return tablesContainer; }
    public VBox getCardTopStar() { return cardTopStar; }
    public VBox getCardTopUsage() { return cardTopUsage; }
    public Button getBtnRefreshStar() { return btnRefreshStar; }
    public Button getBtnRefreshUsage() { return btnRefreshUsage; }
    public Button getBtnRetryStar() { return btnRetryStar; }
    public Button getBtnRetryUsage() { return btnRetryUsage; }
    public VBox getRowsContainerStar() { return rowsContainerStar; }
    public VBox getRowsContainerUsage() { return rowsContainerUsage; }
    public VBox getLoadingBoxStar() { return loadingBoxStar; }
    public VBox getLoadingBoxUsage() { return loadingBoxUsage; }
    public VBox getErrorBoxStar() { return errorBoxStar; }
    public VBox getErrorBoxUsage() { return errorBoxUsage; }
    public VBox getEmptyBoxStar() { return emptyBoxStar; }
    public VBox getEmptyBoxUsage() { return emptyBoxUsage; }
    public VBox getTableBoxStar() { return tableBoxStar; }
    public VBox getTableBoxUsage() { return tableBoxUsage; }
    public Boolean getCurrentLayoutWide() { return currentLayoutWide; }
    public boolean isWideLayout() { return currentLayoutWide != null && currentLayoutWide; }
    public boolean isViewActive() { return viewActive; }
    public boolean isDisposed() { return disposed; }
    public long getStarRequestEpoch() { return starRequestEpoch.get(); }
    public long getUsageRequestEpoch() { return usageRequestEpoch.get(); }
}
