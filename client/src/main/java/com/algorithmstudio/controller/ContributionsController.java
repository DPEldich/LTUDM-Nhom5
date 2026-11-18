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
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;

import java.io.InputStream;
import java.net.URL;
import java.util.List;
import java.util.Objects;
import java.util.ResourceBundle;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

/**
 * Controller for the Contributions Hall of Fame screen (CONTRIBUTIONS-TABS-20261118).
 * Displays a single full-width shared card featuring inline tab switching between
 * "Yêu thích nhiều nhất" and "Sử dụng nhiều nhất" ranking tables.
 * Rank numbers use Skellige Italic Regular; metrics use IBM Plex Sans Regular (400).
 * Features independent per-table request epochs, generation guards, safe off-FX async fetching,
 * and responsive full-width Liquid Glass layout.
 */
public class ContributionsController implements Initializable {

    public static final String SORT_TOP_STAR = "TOP_STAR";
    public static final String SORT_TOP_USAGE = "TOP_USAGE";
    public static final int RANKING_PAGE_SIZE = 10;

    public static final String SKELLIGE_FONT_RESOURCE = "/com/algorithmstudio/fonts/SkelligeItalic-Regular.otf";
    private static volatile Font skelligeRankFont = null;
    private static volatile String skelligeFamily = null;

    public static final String IBM_PLEX_SANS_RESOURCE = "/com/algorithmstudio/fonts/ibm-plex-sans/IBMPlexSans-Regular.ttf";
    private static volatile Font ibmPlexSansFont = null;
    private static volatile String ibmPlexSansFamily = null;

    /**
     * Loads and confirms the Skellige Italic font at the requested size.
     * Throws IllegalStateException if the font fails to load or resolves to an unexpected family.
     */
    public static synchronized Font getRankFont(double size) {
        if (skelligeRankFont == null) {
            try (InputStream stream = ContributionsController.class.getResourceAsStream(SKELLIGE_FONT_RESOURCE)) {
                if (stream == null) {
                    throw new IllegalStateException("Skellige Italic font resource not found at " + SKELLIGE_FONT_RESOURCE);
                }
                Font loaded = Font.loadFont(stream, size);
                if (loaded == null) {
                    throw new IllegalStateException("JavaFX Font.loadFont returned null for " + SKELLIGE_FONT_RESOURCE);
                }
                String family = loaded.getFamily();
                if (family == null || !family.toLowerCase().contains("skellige")) {
                    throw new IllegalStateException("Font family verification failed! Expected containing 'Skellige', got: " + family);
                }
                skelligeFamily = family;
                skelligeRankFont = loaded;
            } catch (Exception e) {
                throw new IllegalStateException("Could not load bundled Skellige font: " + e.getMessage(), e);
            }
        }
        if (skelligeRankFont.getSize() == size) {
            return skelligeRankFont;
        }
        return Font.font(skelligeFamily, size);
    }

    public static String getRankFontFamily() {
        if (skelligeFamily == null) {
            getRankFont(22.0);
        }
        return skelligeFamily;
    }

    /**
     * Loads and confirms the genuine IBM Plex Sans Regular font.
     */
    public static synchronized Font getPlexSansFont(double size) {
        if (ibmPlexSansFont == null) {
            try (InputStream stream = ContributionsController.class.getResourceAsStream(IBM_PLEX_SANS_RESOURCE)) {
                if (stream == null) {
                    throw new IllegalStateException("IBM Plex Sans font resource not found at " + IBM_PLEX_SANS_RESOURCE);
                }
                Font loaded = Font.loadFont(stream, size);
                if (loaded == null) {
                    throw new IllegalStateException("JavaFX Font.loadFont returned null for " + IBM_PLEX_SANS_RESOURCE);
                }
                String family = loaded.getFamily();
                if (family == null || !family.toLowerCase().contains("plex")) {
                    throw new IllegalStateException("Font family verification failed! Expected containing 'Plex', but got: " + family);
                }
                ibmPlexSansFamily = family;
                ibmPlexSansFont = loaded;
            } catch (Exception e) {
                throw new IllegalStateException("Could not load bundled IBM Plex Sans font: " + e.getMessage(), e);
            }
        }
        if (ibmPlexSansFont.getSize() == size) {
            return ibmPlexSansFont;
        }
        return Font.font(ibmPlexSansFamily, FontWeight.NORMAL, size);
    }

    public static String getPlexSansFamily() {
        if (ibmPlexSansFamily == null) {
            getPlexSansFont(14.0);
        }
        return ibmPlexSansFamily;
    }

    public static Font getStatFont(double size) {
        return getPlexSansFont(size);
    }

    public static String getStatFontFamily() {
        return getPlexSansFamily();
    }

    /**
     * Derives uppercase author initials from owner username.
     * Multiple words -> first letter of first word + first letter of last word.
     * Single word -> first two letters (or full string if length < 2).
     * Blank/null -> "HT" (Hệ thống).
     */
    public static String deriveAuthorInitials(String ownerUsername) {
        if (ownerUsername == null || ownerUsername.isBlank()) {
            return "HT";
        }
        String clean = ownerUsername.trim();
        String[] parts = clean.split("\\s+");
        if (parts.length > 1) {
            String first = parts[0];
            String last = parts[parts.length - 1];
            String f = first.isEmpty() ? "" : first.substring(0, 1);
            String l = last.isEmpty() ? "" : last.substring(0, 1);
            return (f + l).toUpperCase();
        }
        if (clean.length() >= 2) {
            return clean.substring(0, 2).toUpperCase();
        }
        return clean.toUpperCase();
    }

    // --- FXML Bindings ---
    @FXML private ScrollPane scrollPane;
    @FXML private VBox workspaceRoot;

    // Shared Card and Tab Selectors
    @FXML private VBox sharedCard;
    @FXML private ToggleGroup rankingTabs;
    @FXML private ToggleButton tabFavorite;
    @FXML private ToggleButton tabUsage;
    @FXML private StackPane tablesStack;

    // Table 1: Top Star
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

    // Table 2: Top Usage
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
        setupSelectors();

        // Listen for session and user state changes
        ClientSessionCoordinator.getInstance().addSessionStateListener(sessionListener);
        AppState.getInstance().addUserListener(userListener);
    }

    private void setupIcons() {
        if (btnRefreshStar != null) {
            btnRefreshStar.setGraphic(IconHelper.createColoredIcon("refresh", 14, "contributions-refresh-icon"));
        }
        if (iconErrorStar != null) {
            iconErrorStar.getChildren().setAll(IconHelper.createColoredIcon("error", 32, "contributions-error-icon"));
        }
        if (iconEmptyStar != null) {
            iconEmptyStar.getChildren().setAll(IconHelper.createColoredIcon("empty-database", 32, "contributions-empty-icon"));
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

    private void setupSelectors() {
        if (rankingTabs == null) {
            rankingTabs = new ToggleGroup();
        }
        if (tabFavorite != null) {
            tabFavorite.setToggleGroup(rankingTabs);
        }
        if (tabUsage != null) {
            tabUsage.setToggleGroup(rankingTabs);
        }

        // Default selection: favorite
        if (tabFavorite != null && !tabFavorite.isSelected() && (tabUsage == null || !tabUsage.isSelected())) {
            tabFavorite.setSelected(true);
        }

        // Guard against blank deselection: there must always be exactly one selected
        rankingTabs.selectedToggleProperty().addListener((obs, oldVal, newVal) -> {
            if (newVal == null) {
                if (oldVal != null) {
                    oldVal.setSelected(true);
                }
                return;
            }
            if (newVal == tabFavorite) {
                showStarView();
            } else if (newVal == tabUsage) {
                showUsageView();
            }
        });

        // Keyboard Enter/Space support: ToggleButton handles Space by default, add filter for Enter
        if (tabFavorite != null) {
            tabFavorite.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
                if (e.getCode() == KeyCode.ENTER) {
                    tabFavorite.setSelected(true);
                    e.consume();
                }
            });
        }
        if (tabUsage != null) {
            tabUsage.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
                if (e.getCode() == KeyCode.ENTER) {
                    tabUsage.setSelected(true);
                    e.consume();
                }
            });
        }

        // Apply initial view visibility
        if (tabUsage != null && tabUsage.isSelected()) {
            showUsageView();
        } else {
            showStarView();
        }
    }

    public void selectFavoriteTab() {
        if (tabFavorite != null) {
            tabFavorite.setSelected(true);
        } else {
            showStarView();
        }
    }

    public void selectUsageTab() {
        if (tabUsage != null) {
            tabUsage.setSelected(true);
        } else {
            showUsageView();
        }
    }

    public boolean isFavoriteTabSelected() {
        return tabFavorite != null && tabFavorite.isSelected();
    }

    public boolean isUsageTabSelected() {
        return tabUsage != null && tabUsage.isSelected();
    }

    private void showStarView() {
        setVisible(contentAreaStar, true);
        setVisible(contentAreaUsage, false);
        setVisible(btnRefreshStar, true);
        setVisible(btnRefreshUsage, false);
    }

    private void showUsageView() {
        setVisible(contentAreaStar, false);
        setVisible(contentAreaUsage, true);
        setVisible(btnRefreshStar, false);
        setVisible(btnRefreshUsage, true);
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
    // Row Rendering (Four Columns: Rank, Title+Author+Avatar, Type, Isolated Metric)
    // =========================================================================

    public void renderStarRows(List<DatasetSummaryDto> items) {
        if (rowsContainerStar == null) return;
        rowsContainerStar.getChildren().clear();

        double metricWidth = computeMetricColumnWidth(items, true);
        applyMetricHeaderWidth(tableBoxStar, metricWidth);

        int rank = 1;
        for (DatasetSummaryDto item : items) {
            rowsContainerStar.getChildren().add(createRankingRow(rank, item, true, metricWidth));
            rank++;
        }
    }

    public void renderUsageRows(List<DatasetSummaryDto> items) {
        if (rowsContainerUsage == null) return;
        rowsContainerUsage.getChildren().clear();

        double metricWidth = computeMetricColumnWidth(items, false);
        applyMetricHeaderWidth(tableBoxUsage, metricWidth);

        int rank = 1;
        for (DatasetSummaryDto item : items) {
            rowsContainerUsage.getChildren().add(createRankingRow(rank, item, false, metricWidth));
            rank++;
        }
    }

    private double computeMetricColumnWidth(List<DatasetSummaryDto> items, boolean isStarTable) {
        double minWidth = 85.0;
        Font statFont = getStatFont(16.0);
        double maxNumberWidth = 0.0;
        if (items != null) {
            for (DatasetSummaryDto item : items) {
                long count = isStarTable ? item.getStarCount() : item.getUsageCount();
                Text text = new Text(String.valueOf(count));
                text.setFont(statFont);
                double w = text.getLayoutBounds().getWidth();
                if (w > maxNumberWidth) {
                    maxNumberWidth = w;
                }
            }
        }
        // Generous breathing room so exact numbers never clip or touch edges
        double neededWidth = Math.ceil(maxNumberWidth + 10.0);
        return Math.max(minWidth, neededWidth);
    }

    private void applyMetricHeaderWidth(VBox tableBox, double metricWidth) {
        if (tableBox != null && !tableBox.getChildren().isEmpty()) {
            Node headerNode = tableBox.getChildren().get(0);
            if (headerNode instanceof HBox headerRow && headerRow.getChildren().size() >= 4) {
                Node statHeader = headerRow.getChildren().get(3);
                if (statHeader instanceof Region r) {
                    r.setMinWidth(metricWidth);
                    r.setPrefWidth(metricWidth);
                    r.setMaxWidth(metricWidth);
                }
            }
        }
    }

    private HBox createRankingRow(int rank, DatasetSummaryDto item, boolean isStarTable, double metricWidth) {
        HBox row = new HBox(12);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().add("table-data-row");

        // 1. Rank: Plain glyphs Skellige Italic Regular (22px), subtle muted gold, NO medals/pills/borders
        Label rankLbl = new Label(String.valueOf(rank));
        rankLbl.getStyleClass().add("rank-number");
        rankLbl.setFont(getRankFont(22.0));
        rankLbl.setMinWidth(40);
        rankLbl.setPrefWidth(40);
        rankLbl.setMaxWidth(40);
        rankLbl.setAlignment(Pos.CENTER);
        rankLbl.setTooltip(new Tooltip("Hạng " + rank));

        // 2. Title Cell: Leading 40px square avatar with ~8px rounded corners + adjacent VBox
        HBox titleCell = new HBox(10);
        titleCell.setAlignment(Pos.CENTER_LEFT);
        titleCell.getStyleClass().add("row-cell-title-box");
        HBox.setHgrow(titleCell, Priority.ALWAYS);
        titleCell.setMinWidth(0);

        // 2a. Leading 40px square avatar with gently rounded corners (~8px)
        StackPane avatar = new StackPane();
        avatar.getStyleClass().add("row-cell-avatar");
        avatar.setMinWidth(40);
        avatar.setPrefWidth(40);
        avatar.setMaxWidth(40);
        avatar.setMinHeight(40);
        avatar.setPrefHeight(40);
        avatar.setMaxHeight(40);

        String authorName = (item.getOwnerUsername() != null && !item.getOwnerUsername().isBlank())
                ? item.getOwnerUsername()
                : "Hệ thống";
        String initials = deriveAuthorInitials(item.getOwnerUsername());
        Label initialsLbl = new Label(initials);
        initialsLbl.getStyleClass().add("row-cell-avatar-text");
        avatar.getChildren().add(initialsLbl);

        // 2b. Adjacent VBox: title (bold 15px) above author (14px muted)
        VBox textVBox = new VBox(2);
        textVBox.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(textVBox, Priority.ALWAYS);
        textVBox.setMinWidth(0);

        Label titleLbl = new Label(item.getTitle() != null ? item.getTitle() : "(Chưa đặt tên)");
        titleLbl.getStyleClass().add("row-cell-title");
        titleLbl.setMinWidth(0);
        titleLbl.setMaxWidth(Double.MAX_VALUE);
        titleLbl.setEllipsisString("...");

        String tipText = titleLbl.getText();
        if (item.getDescription() != null && !item.getDescription().isBlank()) {
            tipText += "\n" + item.getDescription();
        }
        Tooltip titleTooltip = new Tooltip(tipText);
        titleTooltip.setWrapText(true);
        titleTooltip.setMaxWidth(420);
        titleLbl.setTooltip(titleTooltip);

        Label authorLbl = new Label(authorName);
        authorLbl.getStyleClass().add("row-cell-author");
        authorLbl.setMinWidth(0);
        authorLbl.setMaxWidth(Double.MAX_VALUE);
        authorLbl.setEllipsisString("...");
        authorLbl.setTooltip(new Tooltip("Người đóng góp: " + authorName));

        textVBox.getChildren().addAll(titleLbl, authorLbl);
        titleCell.getChildren().addAll(avatar, textVBox);

        // 3. Type: Plain muted 'Đồ thị' / 'CPU'
        String type = item.getType() != null ? item.getType().toUpperCase() : "GRAPH";
        Label typeLbl = new Label("CPU".equals(type) ? "CPU" : "Đồ thị");
        typeLbl.getStyleClass().add("row-cell-type");
        typeLbl.setMinWidth(75);
        typeLbl.setPrefWidth(75);
        typeLbl.setMaxWidth(75);
        typeLbl.setAlignment(Pos.CENTER);

        // 4. Metric: Plain numerical stat, IBM Plex Sans Regular, centered in its cell
        Label statLbl = new Label();
        statLbl.getStyleClass().add("row-cell-stat");
        statLbl.setFont(getStatFont(16.0));
        statLbl.setMinWidth(metricWidth);
        statLbl.setPrefWidth(metricWidth);
        statLbl.setMaxWidth(metricWidth);
        statLbl.setAlignment(Pos.CENTER);

        if (isStarTable) {
            long starCount = item.getStarCount();
            statLbl.setText(String.valueOf(starCount));
            statLbl.setTooltip(new Tooltip(starCount + " lượt đánh giá yêu thích"));
        } else {
            long usageCount = item.getUsageCount();
            statLbl.setText(String.valueOf(usageCount));
            statLbl.setTooltip(new Tooltip(usageCount + " lượt nạp sử dụng thành công"));
        }

        row.getChildren().addAll(rankLbl, titleCell, typeLbl, statLbl);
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
    public VBox getSharedCard() { return sharedCard; }
    public ToggleGroup getRankingTabs() { return rankingTabs; }
    public ToggleButton getTabFavorite() { return tabFavorite; }
    public ToggleButton getTabUsage() { return tabUsage; }
    public StackPane getTablesStack() { return tablesStack; }

    public StackPane getContentAreaStar() { return contentAreaStar; }
    public StackPane getContentAreaUsage() { return contentAreaUsage; }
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

    public boolean isViewActive() { return viewActive; }
    public boolean isDisposed() { return disposed; }
    public long getStarRequestEpoch() { return starRequestEpoch.get(); }
    public long getUsageRequestEpoch() { return usageRequestEpoch.get(); }
}
