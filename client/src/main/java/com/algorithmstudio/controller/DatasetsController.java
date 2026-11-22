package com.algorithmstudio.controller;

import com.algorithmstudio.component.FloatingLabelHelper;

import com.algorithmstudio.model.User;
import com.algorithmstudio.protocol.dto.dataset.DatasetCreateRequestDto;
import com.algorithmstudio.protocol.dto.dataset.DatasetDetailDto;
import com.algorithmstudio.protocol.dto.dataset.DatasetListRequestDto;
import com.algorithmstudio.protocol.dto.dataset.DatasetListResponseDto;
import com.algorithmstudio.protocol.dto.dataset.DatasetSetStarResponseDto;
import com.algorithmstudio.protocol.dto.dataset.DatasetSummaryDto;
import com.algorithmstudio.protocol.dto.dataset.DatasetUpdateRequestDto;
import com.algorithmstudio.protocol.error.ErrorCode;
import com.algorithmstudio.protocol.error.ProtocolSyntaxException;
import com.algorithmstudio.service.remote.ClientErrorMapper;
import com.algorithmstudio.service.remote.RemoteDatasetClient;
import com.algorithmstudio.util.AppState;
import com.algorithmstudio.util.DatasetExportHelper;
import com.algorithmstudio.util.DialogHelper;
import com.algorithmstudio.util.IconHelper;
import com.algorithmstudio.util.TrialLockHelper;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import javafx.animation.TranslateTransition;
import javafx.application.Platform;
import javafx.beans.value.ChangeListener;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import javafx.util.Duration;

import java.io.File;
import java.io.InputStream;
import java.net.URL;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

/**
 * Controller for Datasets Library screen (BE-09 end-to-end integration).
 * Fully connects to RemoteDatasetClient with authoritative server validation,
 * off-FX debouncing, epoch guards, and transactional mutations.
 */
public class DatasetsController implements Initializable {

    private static final Gson GSON = new Gson();
    public static final int PAGE_SIZE = 4;
    private static final int FULLSCREEN_PAGE_SIZE = 6;

    public static final String IBM_PLEX_SANS_RESOURCE = "/com/algorithmstudio/fonts/ibm-plex-sans/IBMPlexSans-Regular.ttf";
    private static volatile Font ibmPlexSansFont = null;
    private static volatile String ibmPlexSansFamily = null;

    /**
     * Loads and confirms the genuine IBM Plex Sans Regular font.
     */
    public static synchronized Font getPlexSansFont(double size) {
        if (ibmPlexSansFont == null) {
            try (InputStream stream = DatasetsController.class.getResourceAsStream(IBM_PLEX_SANS_RESOURCE)) {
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
            getPlexSansFont(13.0);
        }
        return ibmPlexSansFamily;
    }

    // --- Original 8 FXML bindings & Row Placeholders (Protected Contracts) ---
    @FXML private Button btnAddGraphDataset;
    @FXML private StackPane wrapperAddGraph;
    @FXML private Button btnAddCpuDataset;
    @FXML private StackPane wrapperAddCpu;
    @FXML private Button btnRunGraph1;
    @FXML private Button btnShareGraph2;
    @FXML private Button btnRunCpu1;
    @FXML private Button btnShareCpu2;
    @FXML private HBox rowGraph1;
    @FXML private HBox rowGraph2;
    @FXML private HBox rowCpu1;
    @FXML private HBox rowCpu2;
    @FXML private StackPane iconRowGraph1;
    @FXML private StackPane iconRowGraph2;
    @FXML private StackPane iconRowCpu1;
    @FXML private StackPane iconRowCpu2;

    // --- Modern Desktop Library FXML bindings ---
    @FXML private ToggleGroup filterToggleGroup;
    @FXML private ToggleButton filterAll;
    @FXML private ToggleButton filterGraph;
    @FXML private ToggleButton filterCpu;
    @FXML private TextField searchField;
    @FXML private ToggleButton btnTopStar;
    @FXML private ToggleButton btnStarred;
    @FXML private StackPane wrapperStarred;

    @FXML private VBox sectionGraph;
    @FXML private VBox sectionCpu;
    @FXML private VBox sectionUnified;
    @FXML private VBox containerGraphRows;
    @FXML private VBox containerCpuRows;
    @FXML private VBox containerUnifiedRows;

    @FXML private VBox loadingStateBox;
    @FXML private VBox errorStateBox;
    @FXML private StackPane errorStateIcon;
    @FXML private Label lblErrorTitle;
    @FXML private Label lblErrorMessage;
    @FXML private Button btnRetry;

    @FXML private VBox emptyStateBox;
    @FXML private StackPane emptyStateIcon;
    @FXML private Button btnResetFilter;

    @FXML private HBox paginationBox;
    @FXML private Button btnPrevPage;
    @FXML private HBox pagerNumbersBox;
    @FXML private Button btnNextPage;

    // --- State and Concurrency Management ---
    private final RemoteDatasetClient datasetClient;
    public DatasetsController() { this(RemoteDatasetClient.getInstance()); }
    public DatasetsController(RemoteDatasetClient client) { this.datasetClient = Objects.requireNonNull(client); }
    private MainController mainController;
    private int currentPage = 1;
    private int totalPages = 1;
    private int pageSize = PAGE_SIZE;
    private Stage paginationStage;
    private final ChangeListener<Boolean> windowStateListener = (obs, before, after) -> {
        if (updatePageSize()) fetchDatasets();
    };
    private int clampRetries = 0;
    private String currentSort = "DEFAULT";

    public String getCurrentSort() {
        return currentSort;
    }

    public ToggleButton getBtnTopStar() {
        return btnTopStar;
    }

    public ToggleButton getBtnStarred() {
        return btnStarred;
    }
    private final AtomicLong requestEpoch = new AtomicLong(0);
    private final AtomicLong loadRequestEpoch = new AtomicLong(0);
    private final AtomicLong controllerGeneration = new AtomicLong(0);
    private final ScheduledThreadPoolExecutor workerExecutor = createWorkerExecutor();

    private static ScheduledThreadPoolExecutor createWorkerExecutor() {
        ScheduledThreadPoolExecutor exec = new ScheduledThreadPoolExecutor(2, r -> {
            Thread t = new Thread(r, "DatasetsController-Worker");
            t.setDaemon(true);
            return t;
        });
        exec.setRemoveOnCancelPolicy(true);
        return exec;
    }

    private ScheduledFuture<?> searchDebounceTask;
    private CompletableFuture<?> inFlightRawRequest;
    private final Set<CompletableFuture<?>> pendingRequests = ConcurrentHashMap.newKeySet();
    private <T> CompletableFuture<T> trackFuture(CompletableFuture<T> request) {
        trackRequest(request);
        return request;
    }
    private void trackRequest(CompletableFuture<?> request) {
        pendingRequests.add(request);
        request.whenComplete((value, error) -> pendingRequests.remove(request));
    }
    private final Consumer<User> userListener = this::onUserChanged;
    private final Consumer<com.algorithmstudio.service.remote.ClientSessionCoordinator.SessionState> sessionListener = this::onSessionStateChanged;
    private volatile boolean disposed = false;
    private volatile boolean viewActive = false;
    private volatile boolean isLoading = false;

    private Dialog<?> activeDialog;
    private CompletableFuture<?> activeDialogFuture;

    public void setMainController(MainController mainController) {
        this.mainController = mainController;
    }

    public boolean isViewActive() {
        return viewActive;
    }

    public boolean isLoading() {
        return isLoading;
    }

    public void setViewActiveForTesting(boolean active) {
        this.viewActive = active;
    }

    public Dialog<?> getActiveDialog() {
        return activeDialog;
    }

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        // Preload genuine IBM Plex Sans font for numeric counters directly (failure must be explicit)
        getPlexSansFont(13.0);

        // 2. Add Buttons
        if (btnAddGraphDataset != null) {
            btnAddGraphDataset.setGraphic(IconHelper.createIcon("plus", 13, "icon"));
            btnAddGraphDataset.setTooltip(new Tooltip("Lưu cấu hình đồ thị hiện tại"));
            btnAddGraphDataset.setOnAction(e -> handleAddGraphDataset());
        }
        if (btnAddCpuDataset != null) {
            btnAddCpuDataset.setGraphic(IconHelper.createIcon("plus", 13, "icon"));
            btnAddCpuDataset.setTooltip(new Tooltip("Lưu cấu hình CPU hiện tại"));
            btnAddCpuDataset.setOnAction(e -> handleAddCpuDataset());
        }
        com.algorithmstudio.util.TrialLockHelper.setupLockWrapper(wrapperAddGraph, btnAddGraphDataset);
        com.algorithmstudio.util.TrialLockHelper.setupLockWrapper(wrapperAddCpu, btnAddCpuDataset);

        // Star Sort Toggles: Top Star & Stared (Mutually Exclusive)
        if (btnTopStar != null) {
            btnTopStar.setGraphic(IconHelper.createIcon("star", 14, "icon"));
            btnTopStar.setOnAction(e -> {
                if (btnTopStar.isSelected()) {
                    if (btnStarred != null) {
                        btnStarred.setSelected(false);
                    }
                    currentSort = "TOP_STAR";
                } else {
                    currentSort = "DEFAULT";
                }
                currentPage = 1;
                fetchDatasets();
            });
        }
        if (btnStarred != null) {
            btnStarred.setGraphic(IconHelper.createIcon("star", 14, "icon"));
            btnStarred.setOnAction(e -> {
                if (AppState.getInstance().isTrial()) {
                    btnStarred.setSelected(false);
                    TrialLockHelper.showTrialLoginPrompt(getWindow());
                    return;
                }
                if (btnStarred.isSelected()) {
                    if (btnTopStar != null) {
                        btnTopStar.setSelected(false);
                    }
                    currentSort = "STARED";
                } else {
                    currentSort = "DEFAULT";
                }
                currentPage = 1;
                fetchDatasets();
            });
        }
        TrialLockHelper.setupLockWrapper(wrapperStarred, btnStarred);

        // 3. States & Action Icons
        if (emptyStateIcon != null) {
            emptyStateIcon.getChildren().setAll(IconHelper.createIcon("database", 24, "icon-muted"));
        }
        if (errorStateIcon != null) {
            errorStateIcon.getChildren().setAll(IconHelper.createIcon("alert-circle", 24, "icon-danger"));
        }
        if (btnResetFilter != null) {
            btnResetFilter.setGraphic(IconHelper.createIcon("rotate-ccw", 13, "icon"));
            btnResetFilter.setOnAction(e -> resetFilters());
        }
        if (btnRetry != null) {
            btnRetry.setGraphic(IconHelper.createIcon("rotate-ccw", 13, "icon"));
            btnRetry.setOnAction(e -> fetchDatasets());
        }

        // 4. Pagination Controls
        if (btnPrevPage != null) {
            btnPrevPage.setGraphic(IconHelper.createIcon("chevron-left", 14, "icon"));
            btnPrevPage.setGraphicTextGap(6);
            btnPrevPage.setContentDisplay(ContentDisplay.LEFT);
            btnPrevPage.setOnAction(e -> navigateToPage(currentPage - 1));
        }
        if (btnNextPage != null) {
            btnNextPage.setGraphic(IconHelper.createIcon("chevron-right", 14, "icon"));
            btnNextPage.setGraphicTextGap(6);
            btnNextPage.setContentDisplay(ContentDisplay.RIGHT);
            btnNextPage.setOnAction(e -> navigateToPage(currentPage + 1));
        }

        // 5. Filter & Search listeners
        if (filterToggleGroup != null) {
            filterToggleGroup.selectedToggleProperty().addListener((obs, oldVal, newVal) -> {
                if (newVal == null) {
                    if (oldVal != null) {
                        oldVal.setSelected(true);
                    } else if (filterAll != null) {
                        filterAll.setSelected(true);
                    }
                } else {
                    currentPage = 1;
                    fetchDatasets();
                }
            });
        }

        if (searchField != null) {
            FloatingLabelHelper.wrap(searchField, "Tìm kiếm");
            searchField.textProperty().addListener((obs, oldVal, newVal) -> {
                currentPage = 1;
                scheduleDebouncedSearch();
            });
        }

        // 6. User and Session Listeners
        AppState.getInstance().addUserListener(userListener);
        com.algorithmstudio.service.remote.ClientSessionCoordinator.getInstance().addSessionStateListener(sessionListener);

        // 7. Initial Fetch ONLY if view is currently active
        if (viewActive) {
            fetchDatasets();
        }
    }

    public void onNavigatedTo() {
        stopWatchingWindowState();
        if (getWindow() instanceof Stage stage) {
            paginationStage = stage;
            stage.maximizedProperty().addListener(windowStateListener);
            stage.fullScreenProperty().addListener(windowStateListener);
        }
        updatePageSize();
        this.viewActive = true;
        fetchDatasets();
    }

    private boolean updatePageSize() {
        int nextPageSize = paginationStage != null
                && (paginationStage.isMaximized() || paginationStage.isFullScreen())
                ? FULLSCREEN_PAGE_SIZE : PAGE_SIZE;
        if (pageSize == nextPageSize) return false;
        pageSize = nextPageSize;
        currentPage = 1;
        return true;
    }

    private void stopWatchingWindowState() {
        if (paginationStage == null) return;
        paginationStage.maximizedProperty().removeListener(windowStateListener);
        paginationStage.fullScreenProperty().removeListener(windowStateListener);
        paginationStage = null;
    }

    public void onNavigatedFrom() {
        this.viewActive = false;
        stopWatchingWindowState();
        cancelInFlightWork();
        closeActiveDialogs();
    }

    public void dispose() {
        this.disposed = true;
        this.viewActive = false;
        stopWatchingWindowState();
        cancelInFlightWork();
        closeActiveDialogs();
        com.algorithmstudio.service.remote.ClientSessionCoordinator.getInstance().removeSessionStateListener(sessionListener);
        AppState.getInstance().removeUserListener(userListener);
        workerExecutor.shutdownNow();
    }

    private void onSessionStateChanged(com.algorithmstudio.service.remote.ClientSessionCoordinator.SessionState state) {
        if (disposed) return;
        if (!Platform.isFxApplicationThread()) {
            Platform.runLater(() -> onSessionStateChanged(state));
            return;
        }
        // Connection confirmation is not a new session. Cancelling the request that
        // established Trial connectivity would close its shared transport and can
        // invalidate a freshly authenticated session as well.
        if (state == com.algorithmstudio.service.remote.ClientSessionCoordinator.SessionState.AUTHENTICATED
                || state == com.algorithmstudio.service.remote.ClientSessionCoordinator.SessionState.TRIAL_CONNECTED) return;
        cancelInFlightWork();
        closeActiveDialogs();
        if (viewActive && !disposed) {
            renderError(new IllegalStateException(state == com.algorithmstudio.service.remote.ClientSessionCoordinator.SessionState.CONNECTING
                    ? "Đang kết nối máy chủ. Vui lòng thử lại sau." : "Mất kết nối máy chủ. Vui lòng thử lại."));
        }
    }

    private void onUserChanged(User user) {
        if (disposed) return;
        if (!Platform.isFxApplicationThread()) {
            Platform.runLater(() -> onUserChanged(user));
            return;
        }
        if (disposed) return;

        // Invalidate pending mutations and list responses immediately on account change
        cancelInFlightWork();
        closeActiveDialogs();

        boolean isTrial = AppState.getInstance().isTrial();
        boolean requiresLogin = !AppState.getInstance().isLoggedIn();
        if (btnStarred != null) {
            btnStarred.setDisable(requiresLogin);
            TrialLockHelper.syncLockState(wrapperStarred, btnStarred);
        }
        if (btnAddGraphDataset != null) {
            btnAddGraphDataset.setDisable(isTrial);
            TrialLockHelper.syncLockState(wrapperAddGraph, btnAddGraphDataset);
        }
        if (btnAddCpuDataset != null) {
            btnAddCpuDataset.setDisable(isTrial);
            TrialLockHelper.syncLockState(wrapperAddCpu, btnAddCpuDataset);
        }
        if (requiresLogin && "STARED".equalsIgnoreCase(currentSort)) {
            currentSort = "DEFAULT";
            if (btnStarred != null) {
                btnStarred.setSelected(false);
            }
        }
        currentPage = 1;
        if (viewActive) {
            fetchDatasets();
        }
    }

    private void cancelInFlightWork() {
        for (CompletableFuture<?> request : pendingRequests) request.cancel(true);
        pendingRequests.clear();
        requestEpoch.incrementAndGet();
        loadRequestEpoch.incrementAndGet();
        controllerGeneration.incrementAndGet();
        isLoading = false;
        if (searchDebounceTask != null && !searchDebounceTask.isDone()) {
            searchDebounceTask.cancel(true);
            searchDebounceTask = null;
        }
        if (inFlightRawRequest != null && !inFlightRawRequest.isDone()) {
            inFlightRawRequest.cancel(true);
            inFlightRawRequest = null;
        }
    }

    <T> Optional<T> showDatasetDialog(Dialog<T> dialog) {
        dialog.getDialogPane().getStyleClass().add("dataset-dialog");
        DialogHelper.useGlassSurface(dialog);
        return dialog.showAndWait();
    }

    private javafx.stage.Window getWindow() {
        if (paginationBox != null && paginationBox.getScene() != null) {
            return paginationBox.getScene().getWindow();
        }
        return com.algorithmstudio.util.ThemeManager.getCurrentWindow();
    }

    void closeActiveDialogs() {
        if (activeDialogFuture != null && !activeDialogFuture.isDone()) {
            activeDialogFuture.cancel(true);
            activeDialogFuture = null;
        }
        if (activeDialog != null) {
            activeDialog.close();
            activeDialog = null;
        }
    }

    private void showStarErrorAlert(String header, String content) {
        Alert alert = DialogHelper.createAlert(Alert.AlertType.ERROR, "Thao tác Star thất bại", header, content, getWindow());
        this.activeDialog = alert;
        try {
            showDatasetDialog(alert);
        } finally {
            if (this.activeDialog == alert) {
                this.activeDialog = null;
            }
        }
    }

    private void scheduleDebouncedSearch() {
        if (disposed || !viewActive) return;
        if (searchDebounceTask != null && !searchDebounceTask.isDone()) {
            searchDebounceTask.cancel(true);
            searchDebounceTask = null;
        }
        searchDebounceTask = workerExecutor.schedule(() -> {
            Platform.runLater(this::fetchDatasets);
        }, 300, TimeUnit.MILLISECONDS);
    }

    void resetFilters() {
        if (filterAll != null) {
            filterAll.setSelected(true);
        }
        if (searchField != null) {
            searchField.clear();
        }
        if (btnTopStar != null) {
            btnTopStar.setSelected(false);
        }
        if (btnStarred != null) {
            btnStarred.setSelected(false);
        }
        currentSort = "DEFAULT";
        currentPage = 1;
        fetchDatasets();
    }

    void fetchDatasets() {
        fetchDatasets(false);
    }

    private void fetchDatasets(boolean isRecursiveClamp) {
        if (disposed || !viewActive) return;
        if (!isRecursiveClamp) {
            clampRetries = 0;
        }
        isLoading = true;
        long epoch = requestEpoch.incrementAndGet();
        long generation = controllerGeneration.incrementAndGet();
        long sessionEpoch = com.algorithmstudio.service.remote.ClientSessionCoordinator.getInstance().getGeneration();

        // Show loading state
        showLoadingState();

        String type = "ALL";
        if (filterGraph != null && filterGraph.isSelected()) {
            type = "GRAPH";
        } else if (filterCpu != null && filterCpu.isSelected()) {
            type = "CPU";
        }

        String search = null;
        if (searchField != null && searchField.getText() != null && !searchField.getText().trim().isBlank()) {
            search = searchField.getText().trim();
        }

        DatasetListRequestDto request = new DatasetListRequestDto(type, "ALL", search, currentPage, pageSize, currentSort);

        CompletableFuture<DatasetListResponseDto> rawFuture;
        try { rawFuture = datasetClient.listAsync(request); }
        catch (RuntimeException error) {
            isLoading = false;
            renderError(error);
            return;
        }
        this.inFlightRawRequest = rawFuture;
        trackRequest(rawFuture);

        rawFuture.whenComplete((result, ex) -> {
            if (disposed || !viewActive || epoch != requestEpoch.get() || generation != controllerGeneration.get() ||
                sessionEpoch != com.algorithmstudio.service.remote.ClientSessionCoordinator.getInstance().getGeneration()) {
                return; // Stale epoch, stale session, navigated away, or disposed
            }
            Platform.runLater(() -> {
                if (disposed || !viewActive || epoch != requestEpoch.get() || generation != controllerGeneration.get() ||
                    sessionEpoch != com.algorithmstudio.service.remote.ClientSessionCoordinator.getInstance().getGeneration()) {
                    return;
                }
                if (ex != null) {
                    renderError(ex);
                } else {
                    renderSuccess(result, request);
                }
            });
        });
    }

    private void showLoadingState() {
        if (loadingStateBox != null) {
            loadingStateBox.setVisible(true);
            loadingStateBox.setManaged(true);
        }
        if (errorStateBox != null) {
            errorStateBox.setVisible(false);
            errorStateBox.setManaged(false);
        }
        if (emptyStateBox != null) {
            emptyStateBox.setVisible(false);
            emptyStateBox.setManaged(false);
        }
        if (sectionGraph != null) {
            sectionGraph.setVisible(false);
            sectionGraph.setManaged(false);
        }
        if (sectionCpu != null) {
            sectionCpu.setVisible(false);
            sectionCpu.setManaged(false);
        }
        if (sectionUnified != null) {
            sectionUnified.setVisible(false);
            sectionUnified.setManaged(false);
        }
        if (paginationBox != null) {
            paginationBox.setVisible(false);
            paginationBox.setManaged(false);
        }
        if (btnPrevPage != null) {
            btnPrevPage.setDisable(true);
        }
        if (btnNextPage != null) {
            btnNextPage.setDisable(true);
        }
        if (pagerNumbersBox != null) {
            pagerNumbersBox.setDisable(true);
        }
    }

    private void renderError(Throwable ex) {
        isLoading = false;
        if (loadingStateBox != null) {
            loadingStateBox.setVisible(false);
            loadingStateBox.setManaged(false);
        }
        if (emptyStateBox != null) {
            emptyStateBox.setVisible(false);
            emptyStateBox.setManaged(false);
        }
        if (sectionGraph != null) {
            sectionGraph.setVisible(false);
            sectionGraph.setManaged(false);
        }
        if (sectionCpu != null) {
            sectionCpu.setVisible(false);
            sectionCpu.setManaged(false);
        }
        if (sectionUnified != null) {
            sectionUnified.setVisible(false);
            sectionUnified.setManaged(false);
        }
        if (paginationBox != null) {
            paginationBox.setVisible(false);
            paginationBox.setManaged(false);
        }

        String msg = ex.getCause() != null ? ex.getCause().getMessage() : ex.getMessage();
        if (msg == null || msg.isBlank()) msg = "Đã xảy ra lỗi khi kết nối đến máy chủ.";

        if (lblErrorMessage != null) {
            lblErrorMessage.setText(msg);
        }
        if (errorStateBox != null) {
            errorStateBox.setVisible(true);
            errorStateBox.setManaged(true);
        }
    }

    public int getCurrentPage() {
        return currentPage;
    }

    public int getTotalPages() {
        return totalPages;
    }

    private void navigateToPage(int targetPage) {
        if (disposed || !viewActive) return;
        if (isLoading) return;
        if (targetPage < 1 || targetPage > totalPages) return;
        if (targetPage == currentPage) return;
        if (inFlightRawRequest != null && !inFlightRawRequest.isDone()) return;
        this.currentPage = targetPage;
        fetchDatasets(false);
    }

    private void renderSuccess(DatasetListResponseDto result, DatasetListRequestDto request) {
        if (result == null) {
            renderError(new IllegalArgumentException("Phản hồi danh sách bộ dữ liệu không được null."));
            return;
        }

        int requestedPageSize = request.getPageSize();
        // 1. Validate pageSize against the request that produced this response
        if (result.getPageSize() != requestedPageSize) {
            renderError(new IllegalArgumentException("Kích thước trang không hợp lệ: " + result.getPageSize() + ", yêu cầu chính xác " + requestedPageSize));
            return;
        }

        // 2. Validate page against request page
        if (result.getPage() != request.getPage()) {
            renderError(new IllegalArgumentException("Số trang phản hồi (" + result.getPage() + ") không khớp với trang yêu cầu (" + request.getPage() + ")."));
            return;
        }

        // 3. Validate total
        long total = result.getTotal();
        if (total < 0) {
            renderError(new IllegalArgumentException("Tổng số bộ dữ liệu không hợp lệ: " + total));
            return;
        }

        // 4. Validate items list
        if (result.getItems() == null) {
            renderError(new IllegalArgumentException("Danh sách bộ dữ liệu không được null."));
            return;
        }

        // 5. Validate items count never exceeds the requested page size
        if (result.getItems().size() > requestedPageSize) {
            renderError(new IllegalArgumentException("Số lượng bộ dữ liệu trong trang (" + result.getItems().size() + ") vượt quá kích thước trang tối đa (" + requestedPageSize + ")."));
            return;
        }

        // 6. Validate items count vs total
        if (result.getItems().size() > total) {
            renderError(new IllegalArgumentException("Số lượng bộ dữ liệu trong trang (" + result.getItems().size() + ") vượt quá tổng số mẫu (" + total + ")."));
            return;
        }

        // 7. Validate total == 0 vs items
        if (total == 0 && !result.getItems().isEmpty()) {
            renderError(new IllegalArgumentException("Tổng số bộ dữ liệu bằng 0 nhưng danh sách không rỗng."));
            return;
        }

        // 8. Validate individual items (non-null, id, valid type, matching filter)
        for (DatasetSummaryDto item : result.getItems()) {
            if (item == null) {
                renderError(new IllegalArgumentException("Phát hiện mẫu dữ liệu null trong danh sách."));
                return;
            }
            if (item.getId() == null || item.getId().isBlank()) {
                renderError(new IllegalArgumentException("Mẫu dữ liệu thiếu ID hợp lệ."));
                return;
            }
            String itemType = item.getType();
            if (itemType == null || (!"GRAPH".equalsIgnoreCase(itemType) && !"CPU".equalsIgnoreCase(itemType))) {
                renderError(new IllegalArgumentException("Loại bộ dữ liệu không xác định hoặc không hợp lệ: " + itemType));
                return;
            }
            if (!"ALL".equalsIgnoreCase(request.getType()) && !request.getType().equalsIgnoreCase(itemType)) {
                renderError(new IllegalArgumentException("Loại bộ dữ liệu " + itemType + " không khớp bộ lọc đã chọn (" + request.getType() + ")."));
                return;
            }
        }

        // 9. Compute totalPages for total > 0
        int computedTotalPages = total == 0 ? 1 : (int) Math.ceil((double) total / requestedPageSize);

        // 10. Bounded last-page clamp: only when response page matches requested page but exceeds new totalPages
        if (total > 0 && result.getPage() == request.getPage() && result.getPage() > computedTotalPages) {
            if (clampRetries < 2) {
                clampRetries++;
                currentPage = computedTotalPages;
                fetchDatasets(true);
                return;
            } else {
                clampRetries = 0;
                renderError(new IllegalStateException("Không thể xác định trang dữ liệu hợp lệ sau khi điều chỉnh phân trang."));
                return;
            }
        }

        // 11. Consistency check: if total > 0 and page <= totalPages, items must not be empty!
        if (total > 0 && result.getItems().isEmpty()) {
            renderError(new IllegalStateException("Không có dữ liệu trên trang hợp lệ (" + result.getPage() + " / " + computedTotalPages + ") dù tổng số là " + total + "."));
            return;
        }

        // At this point, response is completely valid and consistent
        clampRetries = 0;
        totalPages = computedTotalPages;
        currentPage = result.getPage();
        isLoading = false;

        if (loadingStateBox != null) {
            loadingStateBox.setVisible(false);
            loadingStateBox.setManaged(false);
        }
        if (errorStateBox != null) {
            errorStateBox.setVisible(false);
            errorStateBox.setManaged(false);
        }

        // True Empty State (total == 0)
        if (total == 0) {
            currentPage = 1;
            totalPages = 1;
            if (emptyStateBox != null) {
                emptyStateBox.setVisible(true);
                emptyStateBox.setManaged(true);
            }
            if (sectionGraph != null) {
                sectionGraph.setVisible(false);
                sectionGraph.setManaged(false);
            }
            if (sectionCpu != null) {
                sectionCpu.setVisible(false);
                sectionCpu.setManaged(false);
            }
            if (sectionUnified != null) {
                sectionUnified.setVisible(false);
                sectionUnified.setManaged(false);
            }
            if (paginationBox != null) {
                paginationBox.setVisible(false);
                paginationBox.setManaged(false);
            }
            return;
        }

        // Populated state
        if (emptyStateBox != null) {
            emptyStateBox.setVisible(false);
            emptyStateBox.setManaged(false);
        }

        renderPagination();

        boolean isStarSort = "TOP_STAR".equalsIgnoreCase(request.getSort()) || "STARED".equalsIgnoreCase(request.getSort()) || "STARRED".equalsIgnoreCase(request.getSort());
        boolean isUnifiedView = "ALL".equalsIgnoreCase(request.getType()) && isStarSort;

        if (isUnifiedView) {
            if (sectionGraph != null) {
                sectionGraph.setVisible(false);
                sectionGraph.setManaged(false);
            }
            if (sectionCpu != null) {
                sectionCpu.setVisible(false);
                sectionCpu.setManaged(false);
            }
            if (sectionUnified != null) {
                sectionUnified.setVisible(true);
                sectionUnified.setManaged(true);
            }
            if (containerUnifiedRows != null) {
                containerUnifiedRows.getChildren().clear();
                for (DatasetSummaryDto item : result.getItems()) {
                    boolean isGraph = "GRAPH".equalsIgnoreCase(item.getType());
                    containerUnifiedRows.getChildren().add(createDatasetRow(item, isGraph));
                }
            }
        } else {
            if (sectionUnified != null) {
                sectionUnified.setVisible(false);
                sectionUnified.setManaged(false);
            }

            List<DatasetSummaryDto> graphItems = new ArrayList<>();
            List<DatasetSummaryDto> cpuItems = new ArrayList<>();
            for (DatasetSummaryDto item : result.getItems()) {
                if ("GRAPH".equalsIgnoreCase(item.getType())) {
                    graphItems.add(item);
                } else if ("CPU".equalsIgnoreCase(item.getType())) {
                    cpuItems.add(item);
                }
            }

            // Populate Graph section
            boolean hasGraph = !graphItems.isEmpty();
            if (sectionGraph != null) {
                sectionGraph.setVisible(hasGraph);
                sectionGraph.setManaged(hasGraph);
            }
            if (containerGraphRows != null) {
                containerGraphRows.getChildren().clear();
                for (DatasetSummaryDto item : graphItems) {
                    containerGraphRows.getChildren().add(createDatasetRow(item, true));
                }
            }

            // Populate CPU section
            boolean hasCpu = !cpuItems.isEmpty();
            if (sectionCpu != null) {
                sectionCpu.setVisible(hasCpu);
                sectionCpu.setManaged(hasCpu);
            }
            if (containerCpuRows != null) {
                containerCpuRows.getChildren().clear();
                for (DatasetSummaryDto item : cpuItems) {
                    containerCpuRows.getChildren().add(createDatasetRow(item, false));
                }
            }
        }
    }

    private void renderPagination() {
        if (paginationBox == null) return;
        if (totalPages <= 0 || (emptyStateBox != null && emptyStateBox.isVisible())) {
            paginationBox.setVisible(false);
            paginationBox.setManaged(false);
            return;
        }

        paginationBox.setVisible(true);
        paginationBox.setManaged(true);

        if (btnPrevPage != null) {
            btnPrevPage.setDisable(currentPage <= 1);
        }
        if (btnNextPage != null) {
            btnNextPage.setDisable(currentPage >= totalPages);
        }

        if (pagerNumbersBox != null) {
            pagerNumbersBox.setDisable(false);
            pagerNumbersBox.getChildren().clear();
            List<DatasetPaginationHelper.PageItem> items = DatasetPaginationHelper.computePageItems(currentPage, totalPages);
            for (DatasetPaginationHelper.PageItem item : items) {
                if (item.isEllipsis()) {
                    Label ellipsis = new Label("…");
                    ellipsis.getStyleClass().add("pager-ellipsis");
                    ellipsis.setFocusTraversable(false);
                    ellipsis.setMouseTransparent(true);
                    pagerNumbersBox.getChildren().add(ellipsis);
                } else {
                    int pageNum = item.getPageNumber();
                    Button pageBtn = new Button(String.valueOf(pageNum));
                    pageBtn.getStyleClass().add("pager-number-btn");
                    pageBtn.setFont(getPlexSansFont(13.0));
                    pageBtn.setFocusTraversable(true);
                    if (pageNum == currentPage) {
                        pageBtn.getStyleClass().add("pager-current");
                        pageBtn.setAccessibleText("Trang " + pageNum + ", trang hiện tại");
                        pageBtn.setAccessibleRoleDescription("Trang hiện tại");
                    } else {
                        pageBtn.setAccessibleText("Trang " + pageNum);
                    }
                    pageBtn.setOnAction(e -> navigateToPage(pageNum));
                    pagerNumbersBox.getChildren().add(pageBtn);
                }
            }
        }
    }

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

    private Node createDatasetRow(DatasetSummaryDto item, boolean isGraph) {
        boolean isSystemSeed = item.getOwnerId() == null;
        boolean canMutate = AppState.getInstance().isTrial() || (item.isOwner() && !isSystemSeed);
        boolean isPub = "PUBLIC".equalsIgnoreCase(item.getVisibility());

        // -------------------------------------------------------------
        // TOP TIER: Left (Avatar + Title/Author) & Right (Nạp, Sửa, Xóa)
        // -------------------------------------------------------------
        HBox topTier = new HBox(12);
        topTier.setAlignment(Pos.CENTER_LEFT);
        topTier.getStyleClass().add("dataset-top-tier");

        // Top Left: Avatar + Title & Author
        HBox topLeft = new HBox(12);
        topLeft.setAlignment(Pos.CENTER_LEFT);
        topLeft.getStyleClass().add("dataset-title-box");
        HBox.setHgrow(topLeft, Priority.ALWAYS);
        topLeft.setMinWidth(0);

        // Avatar: 40px square with radius 8 and subtle translucent gradient/highlight
        StackPane avatar = new StackPane();
        avatar.getStyleClass().add("dataset-avatar");
        avatar.setMinWidth(40);
        avatar.setPrefWidth(40);
        avatar.setMaxWidth(40);
        avatar.setMinHeight(40);
        avatar.setPrefHeight(40);
        avatar.setMaxHeight(40);

        String authorName = (item.getOwnerUsername() != null && !item.getOwnerUsername().isBlank())
                ? item.getOwnerUsername().trim()
                : "Hệ thống";
        String initials = deriveAuthorInitials(item.getOwnerUsername());
        Label initialsLbl = new Label(initials);
        initialsLbl.getStyleClass().add("dataset-avatar-text");
        avatar.getChildren().add(initialsLbl);
        Tooltip.install(avatar, new Tooltip(isSystemSeed ? "Bộ dữ liệu hệ thống" : "Người đóng góp: " + authorName));

        // Title and Author in VBox
        VBox titleAndAuthorBox = new VBox(2);
        titleAndAuthorBox.setAlignment(Pos.CENTER_LEFT);
        titleAndAuthorBox.setMinWidth(0);
        HBox.setHgrow(titleAndAuthorBox, Priority.ALWAYS);

        Label titleLbl = new Label(item.getTitle() != null ? item.getTitle() : "(Chưa đặt tên)");
        titleLbl.getStyleClass().add("dataset-name");
        titleLbl.setMinWidth(0);
        titleLbl.setMaxWidth(Double.MAX_VALUE);
        titleLbl.setEllipsisString("...");

        // Title Tooltip: Title + Version + Description
        StringBuilder tooltipBuilder = new StringBuilder(item.getTitle() != null ? item.getTitle() : "");
        if (item.getVersion() > 0) {
            tooltipBuilder.append(" (v").append(item.getVersion()).append(")");
        }
        if (item.getDescription() != null && !item.getDescription().isBlank()) {
            tooltipBuilder.append("\n").append(item.getDescription().trim());
        }
        titleLbl.setTooltip(new Tooltip(tooltipBuilder.toString()));

        Label authorLbl = new Label(isSystemSeed ? "Hệ thống" : authorName);
        authorLbl.getStyleClass().add("dataset-author");
        authorLbl.setMinWidth(0);
        authorLbl.setMaxWidth(Double.MAX_VALUE);
        authorLbl.setEllipsisString("...");
        authorLbl.setTooltip(new Tooltip(isSystemSeed ? "Bộ dữ liệu hệ thống" : "Tác giả: " + authorName));

        titleAndAuthorBox.getChildren().addAll(titleLbl, authorLbl);
        topLeft.getChildren().addAll(avatar, titleAndAuthorBox);

        // Top Right: Actions (Nạp, Sửa, Xóa)
        FlowPane actionsBox = new FlowPane();
        actionsBox.setAlignment(Pos.TOP_RIGHT);
        actionsBox.setHgap(8);
        actionsBox.setVgap(6);
        actionsBox.getStyleClass().add("dataset-actions");
        actionsBox.setMinWidth(0);

        HBox primaryActions = new HBox(8);
        primaryActions.setAlignment(Pos.CENTER_RIGHT);
        primaryActions.setMinWidth(Region.USE_PREF_SIZE);
        actionsBox.getChildren().add(primaryActions);

        Button btnLoad = new Button();
        btnLoad.getStyleClass().addAll("btn-secondary", "btn-compact", "dataset-action-btn", "dataset-btn-load");
        btnLoad.setGraphic(IconHelper.createIcon("file-input", 17, "dataset-action-icon"));
        btnLoad.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
        btnLoad.setTooltip(new Tooltip("Nạp bộ dữ liệu vào không gian làm việc"));
        btnLoad.setAccessibleText("Nạp bộ dữ liệu: " + item.getTitle());
        btnLoad.setMinWidth(Region.USE_PREF_SIZE);
        btnLoad.setOnAction(e -> handleLoadDataset(item));
        primaryActions.getChildren().add(AppState.getInstance().isTrial()
                ? TrialLockHelper.createLockWrapper(btnLoad) : btnLoad);

        if (canMutate) {
            Button btnEdit = new Button();
            btnEdit.getStyleClass().addAll("btn-secondary", "btn-compact", "dataset-action-btn", "dataset-btn-edit");
            btnEdit.setGraphic(IconHelper.createIcon("pencil", 17, "dataset-action-icon"));
            btnEdit.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
            btnEdit.setTooltip(new Tooltip("Chỉnh sửa tên và mô tả"));
            btnEdit.setAccessibleText("Chỉnh sửa bộ dữ liệu: " + item.getTitle());
            btnEdit.setMinWidth(Region.USE_PREF_SIZE);
            btnEdit.setOnAction(e -> handleEditDataset(item));
            primaryActions.getChildren().add(AppState.getInstance().isTrial()
                    ? TrialLockHelper.createLockWrapper(btnEdit) : btnEdit);

            Button btnDelete = new Button();
            btnDelete.getStyleClass().addAll("btn-secondary", "btn-compact", "dataset-action-btn", "dataset-btn-delete", "btn-danger");
            btnDelete.setGraphic(IconHelper.createIcon("trash-2", 17, "dataset-action-icon"));
            btnDelete.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
            btnDelete.setTooltip(new Tooltip("Xóa bộ dữ liệu"));
            btnDelete.setAccessibleText("Xóa bộ dữ liệu: " + item.getTitle());
            btnDelete.setMinWidth(Region.USE_PREF_SIZE);
            btnDelete.setOnAction(e -> handleDeleteDataset(item));
            primaryActions.getChildren().add(AppState.getInstance().isTrial()
                    ? TrialLockHelper.createLockWrapper(btnDelete) : btnDelete);
        }

        topTier.getChildren().addAll(topLeft, actionsBox);

        // -------------------------------------------------------------
        // BOTTOM TIER: Left (Usage count + Star button) & Right (Visibility)
        // -------------------------------------------------------------
        HBox bottomTier = new HBox(12);
        bottomTier.setAlignment(Pos.CENTER_LEFT);
        bottomTier.getStyleClass().add("dataset-bottom-section");

        // Bottom Left: Star button FIRST, then usage count adjacent
        HBox bottomLeft = new HBox(8);
        bottomLeft.setAlignment(Pos.CENTER_LEFT);
        bottomLeft.getStyleClass().add("dataset-bottom-left");
        HBox.setHgrow(bottomLeft, Priority.ALWAYS);

        long usageVal = Math.max(0, item.getUsageCount());
        Label usageLbl = new Label(usageVal + " lượt nạp");
        usageLbl.getStyleClass().addAll("dataset-usage-count", "dataset-meta");
        usageLbl.setMinWidth(Region.USE_PREF_SIZE);
        usageLbl.setAccessibleText(usageVal + " lượt nạp");

        HBox usageRun = new HBox(3);
        usageRun.setAlignment(Pos.CENTER_LEFT);
        Label numLbl = new Label(String.valueOf(usageVal));
        numLbl.getStyleClass().addAll("dataset-usage-number", "dataset-numeric-plex");
        numLbl.setFont(getPlexSansFont(13.0));
        Label textLbl = new Label("lượt nạp");
        textLbl.getStyleClass().add("dataset-usage-label");
        usageRun.getChildren().addAll(numLbl, textLbl);

        usageLbl.setGraphic(usageRun);
        usageLbl.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);

        Button btnStar = new Button();
        btnStar.getStyleClass().addAll("btn-secondary", "btn-compact", "dataset-action-btn", "dataset-btn-star");
        if (item.isStarredByMe()) {
            btnStar.getStyleClass().add("dataset-btn-star-active");
        }
        String starIconClass = item.isStarredByMe() ? "icon-star-filled" : "icon-star-outline";
        btnStar.setGraphic(IconHelper.createIcon("star", 15, starIconClass));
        btnStar.setText(String.valueOf(item.getStarCount()));
        btnStar.setContentDisplay(ContentDisplay.RIGHT);
        btnStar.setFont(getPlexSansFont(13.0));
        btnStar.setGraphicTextGap(5);
        btnStar.setTooltip(new Tooltip((item.isStarredByMe() ? "Hủy Star (" : "Star (") + item.getStarCount() + " lượt)"));
        btnStar.setAccessibleText((item.isStarredByMe() ? "Hủy Star bộ dữ liệu " : "Star bộ dữ liệu ") + item.getTitle() + ", hiện có " + item.getStarCount() + " lượt");
        btnStar.setMinWidth(Region.USE_PREF_SIZE);

        btnStar.setOnAction(e -> {
            if (AppState.getInstance().isTrial()) {
                TrialLockHelper.showTrialLoginPrompt(getWindow());
                return;
            }
            handleToggleStar(item, btnStar);
        });

        Node starNode = AppState.getInstance().isTrial()
                ? TrialLockHelper.createLockWrapper(btnStar) : btnStar;

        bottomLeft.getChildren().addAll(starNode, usageLbl);

        // Top actions: Format selector and download icon before the load/edit/delete group
        HBox downloadControls = new HBox(0);
        downloadControls.setAlignment(Pos.CENTER_LEFT);
        downloadControls.getStyleClass().add("dataset-download-controls");
        downloadControls.setMinWidth(Region.USE_PREF_SIZE);

        ComboBox<String> cmbDownloadFormat = new ComboBox<>();
        cmbDownloadFormat.getItems().setAll(
                DatasetExportHelper.ExportFormat.JSON.getLabel(),
                DatasetExportHelper.ExportFormat.XML.getLabel()
        );
        cmbDownloadFormat.setValue(DatasetExportHelper.ExportFormat.JSON.getLabel());
        cmbDownloadFormat.getStyleClass().add("dataset-download-format");
        cmbDownloadFormat.setAccessibleText("Kiểu file");
        cmbDownloadFormat.setTooltip(new Tooltip("Kiểu file"));
        cmbDownloadFormat.setMinWidth(Region.USE_PREF_SIZE);

        Button btnDownload = new Button();
        btnDownload.getStyleClass().addAll("btn-secondary", "btn-compact", "dataset-action-btn", "dataset-btn-download");
        btnDownload.setGraphic(IconHelper.createIcon("download", 16, "dataset-action-icon"));
        btnDownload.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
        btnDownload.setTooltip(new Tooltip("Tải bộ dữ liệu"));
        btnDownload.setAccessibleText("Tải bộ dữ liệu");
        btnDownload.setAccessibleHelp(item.getTitle() != null ? item.getTitle() : "");
        btnDownload.setMinWidth(Region.USE_PREF_SIZE);
        btnDownload.setOnAction(e -> handleDownloadDataset(item, cmbDownloadFormat, btnDownload));

        Node formatControlNode = AppState.getInstance().isTrial()
                ? createTrialControlLockWrapper(cmbDownloadFormat) : cmbDownloadFormat;
        Node downloadBtnNode = AppState.getInstance().isTrial()
                ? TrialLockHelper.createLockWrapper(btnDownload) : btnDownload;

        downloadControls.getChildren().addAll(formatControlNode, downloadBtnNode);
        actionsBox.getChildren().add(0, downloadControls);

        // Bottom Right: Two-state segmented choice or Read-Only Label
        Node visControl;
        if (canMutate) {
            visControl = createVisibilitySegmentedControl(item, isPub);
        } else {
            visControl = createReadOnlyVisibilityLabel(item, isSystemSeed, isPub);
        }

        HBox bottomRight = new HBox(visControl);
        bottomRight.setAlignment(Pos.CENTER_RIGHT);
        bottomRight.getStyleClass().add("dataset-visibility-container");
        bottomRight.setMinWidth(Region.USE_PREF_SIZE);

        bottomTier.getChildren().addAll(bottomLeft, bottomRight);

        // Responsive Adaptive Layout: Custom VBox updating arrangement on layoutChildren without leaks
        VBox row = new VBox(12) {
            @Override
            protected void layoutChildren() {
                double w = getWidth();
                if (w <= 0 && getPrefWidth() > 0) {
                    w = getPrefWidth();
                }
                if (w <= 0 && getParent() instanceof Region p && p.getWidth() > 0) {
                    w = p.getWidth();
                }
                if (w <= 0 && getScene() != null) {
                    w = getScene().getWidth();
                }
                boolean isNarrow = w > 0 && w < 600.0;
                if (isNarrow) {
                    if (!getStyleClass().contains("dataset-row-narrow")) {
                        getStyleClass().add("dataset-row-narrow");
                    }
                    actionsBox.setAlignment(Pos.CENTER_LEFT);
                    bottomRight.setAlignment(Pos.CENTER_LEFT);
                    actionsBox.setMinWidth(0);
                    actionsBox.setPrefWrapLength(Math.max(0, w - 32.0));
                    if (getChildren().size() != 4) {
                        topTier.getChildren().setAll(topLeft);
                        bottomTier.getChildren().setAll(bottomLeft);
                        getChildren().setAll(topTier, actionsBox, bottomTier, bottomRight);
                    }
                } else {
                    getStyleClass().remove("dataset-row-narrow");
                    actionsBox.setAlignment(Pos.CENTER_RIGHT);
                    bottomRight.setAlignment(Pos.CENTER_RIGHT);
                    actionsBox.setMinWidth(Region.USE_PREF_SIZE);
                    actionsBox.setPrefWrapLength(400.0);
                    if (getChildren().size() != 2) {
                        getChildren().setAll(topTier, bottomTier);
                        topTier.getChildren().setAll(topLeft, actionsBox);
                        bottomTier.getChildren().setAll(bottomLeft, bottomRight);
                    }
                }
                super.layoutChildren();
            }
        };
        row.getStyleClass().add("dataset-row");
        row.getStyleClass().add(isGraph ? "dataset-row-graph" : "dataset-row-cpu");

        // Initial 2-tier setup
        row.getChildren().addAll(topTier, bottomTier);
        row.widthProperty().addListener((obs, oldVal, newVal) -> row.requestLayout());

        return row;
    }

    private Node createVisibilitySegmentedControl(DatasetSummaryDto item, boolean isPub) {
        StackPane segContainer = new StackPane();
        segContainer.getStyleClass().add("dataset-visibility-segmented");
        segContainer.setAlignment(Pos.CENTER_LEFT);

        Region indicator = new Region();
        indicator.getStyleClass().add("dataset-visibility-indicator");
        indicator.setManaged(false);
        indicator.setMouseTransparent(true);
        indicator.setPrefWidth(92.0);
        indicator.setPrefHeight(28.0);
        indicator.resize(92.0, 28.0);
        indicator.setTranslateX(isPub ? 2.0 : 94.0);
        indicator.setTranslateY(2.0);

        HBox buttonsBox = new HBox(0);
        buttonsBox.setAlignment(Pos.CENTER_LEFT);
        buttonsBox.getStyleClass().add("dataset-visibility-buttons");

        ToggleGroup visGroup = new ToggleGroup();

        ToggleButton btnPublic = new ToggleButton("Công khai");
        btnPublic.setId("btnVisPublic");
        btnPublic.getStyleClass().addAll("dataset-visibility-btn", "dataset-vis-public");
        btnPublic.setToggleGroup(visGroup);
        btnPublic.setSelected(isPub);
        btnPublic.setPrefWidth(92.0);
        btnPublic.setMinWidth(92.0);
        btnPublic.setMaxWidth(92.0);
        btnPublic.setPrefHeight(28.0);
        btnPublic.setMinHeight(28.0);
        btnPublic.setMaxHeight(28.0);
        btnPublic.setAccessibleText("Chuyển quyền hiển thị sang Công khai: " + item.getTitle());

        ToggleButton btnPrivate = new ToggleButton("Riêng tư");
        btnPrivate.setId("btnVisPrivate");
        btnPrivate.getStyleClass().addAll("dataset-visibility-btn", "dataset-vis-private");
        btnPrivate.setToggleGroup(visGroup);
        btnPrivate.setSelected(!isPub);
        btnPrivate.setPrefWidth(92.0);
        btnPrivate.setMinWidth(92.0);
        btnPrivate.setMaxWidth(92.0);
        btnPrivate.setPrefHeight(28.0);
        btnPrivate.setMinHeight(28.0);
        btnPrivate.setMaxHeight(28.0);
        btnPrivate.setAccessibleText("Chuyển quyền hiển thị sang Riêng tư: " + item.getTitle());

        buttonsBox.getChildren().addAll(btnPublic, btnPrivate);
        segContainer.getChildren().addAll(indicator, buttonsBox);

        segContainer.setMinWidth(188.0);
        segContainer.setPrefWidth(188.0);
        segContainer.setMaxWidth(188.0);
        segContainer.setMinHeight(32.0);
        segContainer.setPrefHeight(32.0);
        segContainer.setMaxHeight(32.0);

        btnPublic.setOnAction(e -> {
            if (AppState.getInstance().isTrial()) {
                btnPublic.setSelected(isPub);
                btnPrivate.setSelected(!isPub);
                TrialLockHelper.showTrialLoginPrompt(getWindow());
                return;
            }
            if (isPub) {
                // Already public - no-op!
                btnPublic.setSelected(true);
                btnPrivate.setSelected(false);
                return;
            }
            // Selecting currently non-active option: revert visual state until server confirms
            btnPublic.setSelected(false);
            btnPrivate.setSelected(true);
            handleToggleVisibility(item, segContainer);
        });

        btnPrivate.setOnAction(e -> {
            if (AppState.getInstance().isTrial()) {
                btnPublic.setSelected(isPub);
                btnPrivate.setSelected(!isPub);
                TrialLockHelper.showTrialLoginPrompt(getWindow());
                return;
            }
            if (!isPub) {
                // Already private - no-op!
                btnPublic.setSelected(false);
                btnPrivate.setSelected(true);
                return;
            }
            // Selecting currently non-active option: revert visual state until server confirms
            btnPublic.setSelected(true);
            btnPrivate.setSelected(false);
            handleToggleVisibility(item, segContainer);
        });

        if (AppState.getInstance().isTrial()) {
            StackPane trialWrapper = new StackPane(segContainer);
            trialWrapper.getStyleClass().add("trial-lock-wrapper");
            btnPublic.setDisable(true);
            btnPrivate.setDisable(true);
            trialWrapper.setFocusTraversable(true);
            trialWrapper.setAccessibleText("Chức năng bị khóa: Đăng nhập để sử dụng tính năng này");
            trialWrapper.addEventHandler(MouseEvent.MOUSE_CLICKED, e -> {
                e.consume();
                TrialLockHelper.showTrialLoginPrompt(getWindow());
            });
            trialWrapper.addEventHandler(KeyEvent.KEY_PRESSED, e -> {
                if (e.getCode() == KeyCode.ENTER || e.getCode() == KeyCode.SPACE) {
                    e.consume();
                    TrialLockHelper.showTrialLoginPrompt(getWindow());
                }
            });
            return trialWrapper;
        }

        return segContainer;
    }

    private Node createTrialControlLockWrapper(Control control) {
        StackPane trialWrapper = new StackPane(control);
        trialWrapper.getStyleClass().add("trial-lock-wrapper");
        control.setDisable(true);
        trialWrapper.setFocusTraversable(true);
        trialWrapper.setAccessibleText("Chức năng bị khóa: Đăng nhập để sử dụng tính năng này");
        trialWrapper.addEventHandler(MouseEvent.MOUSE_CLICKED, e -> {
            e.consume();
            TrialLockHelper.showTrialLoginPrompt(getWindow());
        });
        trialWrapper.addEventHandler(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.ENTER || e.getCode() == KeyCode.SPACE) {
                e.consume();
                TrialLockHelper.showTrialLoginPrompt(getWindow());
            }
        });
        return trialWrapper;
    }

    private record PreparedDatasetExport(String suggestedFileName, String content) {}

    File chooseDatasetSaveFile(String suggestedFileName, DatasetExportHelper.ExportFormat format) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Tải bộ dữ liệu");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(
                format.getFilterDescription(), format.getFilterExtension()));
        chooser.setInitialFileName(suggestedFileName);
        return chooser.showSaveDialog(getWindow());
    }

    private boolean isDownloadContextValid(long epoch, long generation, long sessionEpoch) {
        return !disposed
                && viewActive
                && epoch == requestEpoch.get()
                && generation == controllerGeneration.get()
                && sessionEpoch == com.algorithmstudio.service.remote.ClientSessionCoordinator.getInstance().getGeneration();
    }

    private void restoreDownloadControls(ComboBox<String> formatCombo, Button downloadBtn) {
        boolean lockedByTrial = AppState.getInstance().isTrial();
        if (formatCombo != null) {
            formatCombo.setDisable(lockedByTrial);
        }
        if (downloadBtn != null) {
            downloadBtn.setDisable(lockedByTrial);
        }
    }

    private void showDownloadAlert(Alert.AlertType type, String title, String header, String content) {
        Alert alert = DialogHelper.createAlert(type, title, header, content, getWindow());
        this.activeDialog = alert;
        try {
            showDatasetDialog(alert);
        } finally {
            if (this.activeDialog == alert) {
                this.activeDialog = null;
            }
        }
    }

    private static Throwable unwrapAsyncError(Throwable ex) {
        Throwable curr = ex;
        while (curr != null && curr.getCause() != null
                && (curr instanceof CompletionException || curr instanceof ExecutionException)) {
            curr = curr.getCause();
        }
        return curr != null ? curr : ex;
    }

    void handleDownloadDataset(DatasetSummaryDto item, ComboBox<String> formatCombo, Button downloadBtn) {
        if (disposed || !viewActive || item == null) return;
        if (AppState.getInstance().isTrial()) {
            TrialLockHelper.showTrialLoginPrompt(getWindow());
            return;
        }
        if (downloadBtn != null && downloadBtn.isDisabled()) {
            return;
        }
        if (item.getId() == null || item.getId().isBlank()) {
            showDownloadAlert(Alert.AlertType.ERROR, "Tải bộ dữ liệu thất bại", "Bộ dữ liệu không hợp lệ", "Thông tin bộ dữ liệu không tồn tại.");
            return;
        }

        final DatasetExportHelper.ExportFormat format;
        try {
            format = DatasetExportHelper.ExportFormat.fromLabel(formatCombo != null ? formatCombo.getValue() : null);
        } catch (IllegalArgumentException ex) {
            showDownloadAlert(Alert.AlertType.ERROR, "Tải bộ dữ liệu thất bại", "Định dạng không hợp lệ", ex.getMessage());
            return;
        }

        if (formatCombo != null) formatCombo.setDisable(true);
        if (downloadBtn != null) downloadBtn.setDisable(true);

        long epoch = requestEpoch.get();
        long generation = controllerGeneration.get();
        long sessionEpoch = com.algorithmstudio.service.remote.ClientSessionCoordinator.getInstance().getGeneration();
        String datasetId = item.getId();

        CompletableFuture<DatasetDetailDto> fetchFuture;
        try {
            fetchFuture = datasetClient.getAsync(datasetId);
            trackRequest(fetchFuture);
        } catch (RuntimeException syncEx) {
            restoreDownloadControls(formatCombo, downloadBtn);
            showDownloadAlert(Alert.AlertType.ERROR, "Tải bộ dữ liệu thất bại", "Không thể tải bộ dữ liệu",
                    ClientErrorMapper.toUserFriendlyMessage(syncEx));
            return;
        }

        CompletableFuture<PreparedDatasetExport> prepareFuture;
        try {
            prepareFuture = fetchFuture.thenApplyAsync(detail -> {
                if (Thread.currentThread().isInterrupted() || !isDownloadContextValid(epoch, generation, sessionEpoch)) {
                    throw new CancellationException("Tác vụ tải bộ dữ liệu đã bị hủy.");
                }
                if (detail == null || detail.getCanonicalData() == null || detail.getCanonicalData().isBlank()) {
                    throw new IllegalArgumentException("Bộ dữ liệu không chứa nội dung dữ liệu hợp lệ.");
                }
                if (detail.getId() != null && !datasetId.equals(detail.getId())) {
                    throw new IllegalStateException("Máy chủ trả về phản hồi không khớp với bộ dữ liệu được chọn.");
                }
                String exported = DatasetExportHelper.exportDataset(detail, format);
                String effectiveTitle = (detail.getTitle() != null && !detail.getTitle().isBlank())
                        ? detail.getTitle() : item.getTitle();
                String effectiveType = (detail.getType() != null && !detail.getType().isBlank())
                        ? detail.getType() : item.getType();
                String suggestedFileName = DatasetExportHelper.buildSuggestedFileName(effectiveTitle, effectiveType, format);
                return new PreparedDatasetExport(suggestedFileName, exported);
            }, workerExecutor);
            trackRequest(prepareFuture);
        } catch (RejectedExecutionException rex) {
            restoreDownloadControls(formatCombo, downloadBtn);
            return;
        }

        prepareFuture.whenComplete((prepared, ex) -> {
            if (!isDownloadContextValid(epoch, generation, sessionEpoch)) {
                return;
            }
            Platform.runLater(() -> {
                if (!isDownloadContextValid(epoch, generation, sessionEpoch)) {
                    restoreDownloadControls(formatCombo, downloadBtn);
                    return;
                }
                if (ex != null) {
                    restoreDownloadControls(formatCombo, downloadBtn);
                    Throwable cause = unwrapAsyncError(ex);
                    if (cause instanceof CancellationException) {
                        return;
                    }
                    showDownloadAlert(Alert.AlertType.ERROR, "Tải bộ dữ liệu thất bại", "Không thể tải bộ dữ liệu",
                            ClientErrorMapper.toUserFriendlyMessage(cause));
                    return;
                }

                File targetFile;
                try {
                    targetFile = chooseDatasetSaveFile(prepared.suggestedFileName(), format);
                } catch (RuntimeException chooserEx) {
                    restoreDownloadControls(formatCombo, downloadBtn);
                    String msg = chooserEx.getMessage() != null && !chooserEx.getMessage().isBlank()
                            ? chooserEx.getMessage() : "Không thể mở hộp thoại lưu tệp.";
                    showDownloadAlert(Alert.AlertType.ERROR, "Tải bộ dữ liệu thất bại", "Không thể chọn nơi lưu tệp", msg);
                    return;
                }

                if (targetFile == null) {
                    restoreDownloadControls(formatCombo, downloadBtn);
                    return;
                }

                if (!isDownloadContextValid(epoch, generation, sessionEpoch)) {
                    restoreDownloadControls(formatCombo, downloadBtn);
                    return;
                }

                Path targetPath = targetFile.toPath();
                CompletableFuture<Void> writeFuture;
                try {
                    writeFuture = CompletableFuture.runAsync(() -> {
                        if (Thread.currentThread().isInterrupted() || !isDownloadContextValid(epoch, generation, sessionEpoch)) {
                            throw new CancellationException("Tác vụ ghi tệp đã bị hủy.");
                        }
                        try {
                            DatasetExportHelper.writeUtf8Atomically(targetPath, prepared.content());
                        } catch (java.io.IOException ioEx) {
                            throw new CompletionException(ioEx);
                        }
                    }, workerExecutor);
                    trackRequest(writeFuture);
                } catch (RejectedExecutionException rex) {
                    restoreDownloadControls(formatCombo, downloadBtn);
                    return;
                }

                writeFuture.whenComplete((ignored, writeEx) -> Platform.runLater(() -> {
                    restoreDownloadControls(formatCombo, downloadBtn);
                    if (!isDownloadContextValid(epoch, generation, sessionEpoch)) {
                        return;
                    }
                    if (writeEx != null) {
                        Throwable cause = unwrapAsyncError(writeEx);
                        if (cause instanceof CancellationException) {
                            return;
                        }
                        String detailMsg = cause != null && cause.getMessage() != null && !cause.getMessage().isBlank()
                                ? cause.getMessage() : "Đã xảy ra lỗi khi ghi tệp bộ dữ liệu.";
                        showDownloadAlert(Alert.AlertType.ERROR, "Tải bộ dữ liệu thất bại", "Không thể lưu tệp bộ dữ liệu", detailMsg);
                        return;
                    }
                    showDownloadAlert(
                            Alert.AlertType.INFORMATION,
                            "Tải bộ dữ liệu thành công",
                            "Đã lưu tệp " + format.getLabel(),
                            "Đã lưu bộ dữ liệu vào:\n" + targetPath.toAbsolutePath().normalize()
                    );
                }));
            });
        });
    }

    private Node createReadOnlyVisibilityLabel(DatasetSummaryDto item, boolean isSystemSeed, boolean isPub) {
        String labelText = isSystemSeed ? "Hệ thống" : (isPub ? "Công khai" : "Riêng tư");
        Label lbl = new Label(labelText);
        lbl.getStyleClass().addAll(
                "dataset-visibility-label",
                isSystemSeed ? "badge-system" : (isPub ? "badge-success" : "badge-neutral")
        );
        lbl.setTooltip(new Tooltip(isSystemSeed ? "Bộ dữ liệu chuẩn hệ thống" : "Quyền hiển thị: " + labelText));
        lbl.setMinWidth(Region.USE_PREF_SIZE);
        return lbl;
    }

    private void handleToggleStar(DatasetSummaryDto item, Button btnStar) {
        if (disposed || !viewActive || item == null || btnStar == null) return;
        if (AppState.getInstance().isTrial()) {
            TrialLockHelper.showTrialLoginPrompt(getWindow());
            return;
        }

        btnStar.setDisable(true);
        long epoch = requestEpoch.get();
        long generation = controllerGeneration.get();
        long sessionEpoch = com.algorithmstudio.service.remote.ClientSessionCoordinator.getInstance().getGeneration();
        String datasetId = item.getId();
        boolean targetStarred = !item.isStarredByMe();

        CompletableFuture<DatasetSetStarResponseDto> future;
        try {
            future = datasetClient.setStarAsync(datasetId, targetStarred);
            trackRequest(future);
        } catch (RuntimeException syncEx) {
            btnStar.setDisable(false);
            String msg = syncEx.getCause() != null ? syncEx.getCause().getMessage() : syncEx.getMessage();
            if (msg == null || msg.isBlank()) msg = "Không thể cập nhật trạng thái Star. Vui lòng thử lại.";
            showStarErrorAlert("Không thể cập nhật trạng thái Star", msg);
            return;
        }

        future.whenComplete((resp, ex) -> {
            if (disposed || !viewActive || epoch != requestEpoch.get() || generation != controllerGeneration.get() ||
                sessionEpoch != com.algorithmstudio.service.remote.ClientSessionCoordinator.getInstance().getGeneration()) {
                return; // Guard against stale response / account switch / navigation / disposal
            }

            Platform.runLater(() -> {
                if (disposed || !viewActive || epoch != requestEpoch.get() || generation != controllerGeneration.get() ||
                    sessionEpoch != com.algorithmstudio.service.remote.ClientSessionCoordinator.getInstance().getGeneration()) {
                    return; // Guard again on FX thread
                }

                if (ex != null) {
                    btnStar.setDisable(false);
                    String msg = ex.getCause() != null ? ex.getCause().getMessage() : ex.getMessage();
                    if (msg == null || msg.isBlank()) msg = "Không thể cập nhật trạng thái Star. Vui lòng thử lại.";
                    showStarErrorAlert("Không thể cập nhật trạng thái Star", msg);
                } else if (resp == null || !datasetId.equals(resp.getDatasetId())) {
                    btnStar.setDisable(false);
                    showStarErrorAlert("Phản hồi không hợp lệ", "Máy chủ trả về phản hồi không hợp lệ cho bộ dữ liệu này.");
                } else {
                    // Success: Authoritative state confirmed, refresh current page preserving filters/search/sort/page
                    fetchDatasets(false);
                }
            });
        });
    }

    private List<CompletableFuture<DatasetDetailDto>> findAllInFlightSaveFuturesFor(String datasetId) {
        List<CompletableFuture<DatasetDetailDto>> list = new ArrayList<>();
        if (mainController == null || datasetId == null) return list;
        GraphWorkspaceManager gwm = mainController.getGraphWorkspaceManager();
        if (gwm != null) {
            for (GraphWorkspace ws : gwm.getWorkspaces()) {
                if (ws.getController() != null && ws.getController().getDatasetCoordinator() != null) {
                    var coord = ws.getController().getDatasetCoordinator();
                    if (datasetId.equals(coord.getDatasetId()) && coord.isSaving() && coord.getInFlightSaveFuture() != null) {
                        list.add(coord.getInFlightSaveFuture());
                    }
                }
            }
        }
        CpuWorkspaceManager cwm = mainController.getCpuWorkspaceManager();
        if (cwm != null) {
            for (CpuWorkspace ws : cwm.getWorkspaces()) {
                if (ws.getController() != null && ws.getController().getDatasetCoordinator() != null) {
                    var coord = ws.getController().getDatasetCoordinator();
                    if (datasetId.equals(coord.getDatasetId()) && coord.isSaving() && coord.getInFlightSaveFuture() != null) {
                        list.add(coord.getInFlightSaveFuture());
                    }
                }
            }
        }
        return list;
    }

    void handleLoadDataset(DatasetSummaryDto item) {
        if (AppState.getInstance().isTrial()) {
            TrialLockHelper.showTrialLoginPrompt();
            return;
        }
        if (item == null || item.getId() == null || item.getId().isBlank()) {
            Alert alert = DialogHelper.createAlert(Alert.AlertType.ERROR, "Lỗi nạp dữ liệu", "Bộ dữ liệu không hợp lệ", "Thông tin bộ dữ liệu không tồn tại.", getWindow());
            showDatasetDialog(alert);
            return;
        }
        String idempotencyKey = UUID.randomUUID().toString();
        long loadEpoch = loadRequestEpoch.incrementAndGet();
        long sessionEpoch = com.algorithmstudio.service.remote.ClientSessionCoordinator.getInstance().getGeneration();

        List<CompletableFuture<DatasetDetailDto>> inFlightSaves = findAllInFlightSaveFuturesFor(item.getId());
        CompletableFuture<DatasetDetailDto> rawLoadFuture;
        if (!inFlightSaves.isEmpty()) {
            CompletableFuture<Void> allSaves = CompletableFuture.allOf(inFlightSaves.toArray(new CompletableFuture[0]));
            rawLoadFuture = allSaves.thenCompose(v -> {
                if (disposed || loadEpoch != loadRequestEpoch.get() ||
                    sessionEpoch != com.algorithmstudio.service.remote.ClientSessionCoordinator.getInstance().getGeneration()) {
                    CompletableFuture<DatasetDetailDto> cancelled = new CompletableFuture<>();
                    cancelled.cancel(true);
                    return cancelled;
                }
                return datasetClient.loadAsync(item.getId(), idempotencyKey);
            });
        } else {
            rawLoadFuture = datasetClient.loadAsync(item.getId(), idempotencyKey);
        }

        trackFuture(rawLoadFuture)
                .whenComplete((detail, ex) -> Platform.runLater(() -> {
                    if (disposed || loadEpoch != loadRequestEpoch.get() ||
                        sessionEpoch != com.algorithmstudio.service.remote.ClientSessionCoordinator.getInstance().getGeneration()) {
                        return; // Stale load epoch, cancelled on navigation/dispose, or session invalidation
                    }
                    if (ex != null) {
                        String msg = ex.getCause() != null ? ex.getCause().getMessage() : ex.getMessage();
                        Alert alert = DialogHelper.createAlert(Alert.AlertType.ERROR, "Lỗi nạp dữ liệu", "Không thể nạp bộ dữ liệu", msg != null ? msg : "Yêu cầu nạp thất bại.", getWindow());
                        showDatasetDialog(alert);
                        return;
                    }
                    if (detail == null || detail.getCanonicalData() == null || detail.getCanonicalData().isBlank()) {
                        Alert alert = DialogHelper.createAlert(Alert.AlertType.ERROR, "Lỗi nạp dữ liệu", "Dữ liệu bộ dữ liệu không hợp lệ", "Bộ dữ liệu không chứa nội dung dữ liệu hợp lệ.", getWindow());
                        showDatasetDialog(alert);
                        return;
                    }
                    if ("GRAPH".equalsIgnoreCase(detail.getType())) {
                        AppState.getInstance().setSuppressCalculationOnNavigation(true);
                        AppState.getInstance().navigateTo("graph");
                        if (mainController != null) {
                            GraphController gc = mainController.getGraphController();
                            if (gc != null) gc.loadDataset(detail);
                        }
                    } else if ("CPU".equalsIgnoreCase(detail.getType())) {
                        AppState.getInstance().setSuppressCalculationOnNavigation(true);
                        AppState.getInstance().navigateTo("cpu");
                        if (mainController != null) {
                            CpuController cc = mainController.getCpuController();
                            if (cc != null) cc.loadDataset(detail);
                        }
                    }
                }));
    }

    void handleAddGraphDataset() {
        if (AppState.getInstance().isTrial()) {
            TrialLockHelper.showTrialLoginPrompt();
            return;
        }
        if (!AppState.getInstance().isLoggedIn()) {
            if (mainController != null) mainController.openAuthModal("login");
            return;
        }
        if (mainController == null) return;
        GraphController gc = mainController.getGraphController();
        if (gc == null) return;

        String canonical = gc.getCanonicalPayload();
        Map<String, Object> metadata = gc.getConfigMetadata();

        // Validate node count >= 10
        try {
            JsonObject root = JsonParser.parseString(canonical).getAsJsonObject();
            JsonArray nodes = root.getAsJsonArray("nodes");
            if (nodes == null || nodes.size() < 10) {
                Alert alert = DialogHelper.createAlert(Alert.AlertType.WARNING, "Cấu hình chưa đủ điều kiện", "Đồ thị cần tối thiểu 10 đỉnh",
                        "Bộ dữ liệu đồ thị yêu cầu tối thiểu 10 đỉnh (hiện tại có "
                        + (nodes != null ? nodes.size() : 0) + " đỉnh). Vui lòng thêm đỉnh trong không gian làm việc Đồ thị trước khi lưu.", getWindow());
                showDatasetDialog(alert);
                return;
            }
            Set<String> nodeSet = new HashSet<>();
            for (JsonElement n : nodes) {
                if (n.isJsonPrimitive()) nodeSet.add(n.getAsString().trim());
            }
            String src = metadata.get("source") != null ? String.valueOf(metadata.get("source")).trim() : null;
            String dst = metadata.get("destination") != null ? String.valueOf(metadata.get("destination")).trim() : null;
            if (src != null && !nodeSet.contains(src)) {
                Alert alert = DialogHelper.createAlert(Alert.AlertType.WARNING, "Đỉnh xuất phát không hợp lệ", "Đỉnh source không có trong đồ thị",
                        "Đỉnh xuất phát '" + src + "' không tồn tại trong danh sách đỉnh của đồ thị.", getWindow());
                showDatasetDialog(alert);
                return;
            }
            if (dst != null && !nodeSet.contains(dst)) {
                Alert alert = DialogHelper.createAlert(Alert.AlertType.WARNING, "Đỉnh đích không hợp lệ", "Đỉnh destination không có trong đồ thị",
                        "Đỉnh đích '" + dst + "' không tồn tại trong danh sách đỉnh của đồ thị.", getWindow());
                showDatasetDialog(alert);
                return;
            }
        } catch (Exception e) {
            Alert alert = DialogHelper.createAlert(Alert.AlertType.ERROR, "Lỗi dữ liệu đồ thị", "Dữ liệu đồ thị không hợp lệ", e.getMessage(), getWindow());
            showDatasetDialog(alert);
            return;
        }

        showSaveDatasetDialog("GRAPH", canonical, metadata);
    }

    void handleAddCpuDataset() {
        if (AppState.getInstance().isTrial()) {
            TrialLockHelper.showTrialLoginPrompt();
            return;
        }
        if (!AppState.getInstance().isLoggedIn()) {
            if (mainController != null) mainController.openAuthModal("login");
            return;
        }
        if (mainController == null) return;
        CpuController cc = mainController.getCpuController();
        if (cc == null) return;

        String canonical = cc.getCanonicalPayload();
        Map<String, Object> metadata;
        try {
            metadata = cc.getConfigMetadata();
        } catch (IllegalArgumentException e) {
            Alert alert = DialogHelper.createAlert(Alert.AlertType.ERROR, "Lỗi cấu hình CPU", "Cấu hình không hợp lệ", e.getMessage(), getWindow());
            showDatasetDialog(alert);
            return;
        }

        // Validate process count >= 4
        try {
            JsonElement root = JsonParser.parseString(canonical);
            JsonArray procs = root.isJsonArray() ? root.getAsJsonArray() : root.getAsJsonObject().getAsJsonArray("processes");
            if (procs == null || procs.size() < 4) {
                Alert alert = DialogHelper.createAlert(Alert.AlertType.WARNING, "Cấu hình chưa đủ điều kiện", "CPU cần tối thiểu 4 tiến trình",
                        "Bộ dữ liệu CPU yêu cầu tối thiểu 4 tiến trình (hiện tại có "
                        + (procs != null ? procs.size() : 0) + " tiến trình). Vui lòng thêm tiến trình trong không gian làm việc CPU trước khi lưu.", getWindow());
                showDatasetDialog(alert);
                return;
            }
        } catch (Exception e) {
            Alert alert = DialogHelper.createAlert(Alert.AlertType.ERROR, "Lỗi dữ liệu CPU", "Dữ liệu CPU không hợp lệ", e.getMessage(), getWindow());
            showDatasetDialog(alert);
            return;
        }

        showSaveDatasetDialog("CPU", canonical, metadata);
    }

    private void showSaveDatasetDialog(String type, String canonical, Map<String, Object> metadata) {
        Dialog<ButtonType> dialog = new Dialog<>();
        this.activeDialog = dialog;
        String typeLabel = "GRAPH".equalsIgnoreCase(type) ? "Đồ thị" : "CPU";
        dialog.setTitle("Lưu bộ dữ liệu " + typeLabel);
        dialog.getDialogPane().getStyleClass().add("dataset-form-dialog");

        ButtonType btnTypeSave = new ButtonType("Lưu thay đổi", ButtonBar.ButtonData.OK_DONE);
        ButtonType btnTypeCancel = new ButtonType("Hủy", ButtonBar.ButtonData.CANCEL_CLOSE);
        dialog.getDialogPane().getButtonTypes().addAll(btnTypeSave, btnTypeCancel);

        Node headerNode = DialogHelper.createDialogHeader(
                "Lưu bộ dữ liệu " + typeLabel,
                null,
                null,
                dialog::close
        );
        dialog.getDialogPane().setHeader(headerNode);

        VBox form = new VBox(14);

        TextField txtName = new TextField();
        txtName.setPromptText("Tên bộ dữ liệu (bắt buộc)");
        txtName.setPrefWidth(320);

        TextArea txtDesc = new TextArea();
        txtDesc.setPromptText("Mô tả tóm tắt (tùy chọn)");
        txtDesc.setPrefRowCount(3);
        txtDesc.setPrefWidth(320);
        txtDesc.setWrapText(true);

        ComboBox<String> cmbVisibility = new ComboBox<>();
        cmbVisibility.getItems().addAll("Riêng tư (Chỉ mình tôi)", "Công khai (Mọi người đều xem được)");
        cmbVisibility.setValue("Riêng tư (Chỉ mình tôi)");
        cmbVisibility.setMaxWidth(Double.MAX_VALUE);

        Label lblError = new Label();
        lblError.getStyleClass().add("dialog-error-label");
        lblError.setWrapText(true);
        lblError.setVisible(false);
        lblError.managedProperty().bind(lblError.visibleProperty());

        form.getChildren().addAll(
                FloatingLabelHelper.wrap(txtName, "Tên bộ dữ liệu *"),
                FloatingLabelHelper.wrap(txtDesc, "Mô tả"),
                FloatingLabelHelper.wrap(cmbVisibility, "Quyền hiển thị"),
                lblError);

        ScrollPane scroll = new ScrollPane(form);
        scroll.getStyleClass().add("dialog-content-scroll");
        scroll.setFitToWidth(true);
        scroll.setMaxHeight(380);

        dialog.getDialogPane().setContent(scroll);
        DialogHelper.styleDialog(dialog, getWindow());

        Button saveBtn = (Button) dialog.getDialogPane().lookupButton(btnTypeSave);
        final String[] idempotencyKeyHolder = new String[]{ UUID.randomUUID().toString() };
        final String[] lastInputSignature = new String[]{ "" };

        dialog.setOnHidden(e -> {
            if (activeDialogFuture != null && !activeDialogFuture.isDone()) {
                activeDialogFuture.cancel(true);
                activeDialogFuture = null;
            }
            if (activeDialog == dialog) {
                activeDialog = null;
            }
        });

        saveBtn.addEventFilter(javafx.event.ActionEvent.ACTION, event -> {
            event.consume(); // Always consume to prevent auto-closing!

            String name = txtName.getText() != null ? txtName.getText().trim() : "";
            if (name.isBlank()) {
                lblError.setText("Vui lòng nhập tên bộ dữ liệu.");
                lblError.setVisible(true);
                return;
            }

            String currentSig = name + "|" + txtDesc.getText() + "|" + cmbVisibility.getValue();
            if (!currentSig.equals(lastInputSignature[0])) {
                idempotencyKeyHolder[0] = UUID.randomUUID().toString();
                lastInputSignature[0] = currentSig;
            }

            saveBtn.setDisable(true);
            lblError.setVisible(false);

            String visibility = cmbVisibility.getValue().startsWith("Công khai") ? "PUBLIC" : "PRIVATE";
            DatasetCreateRequestDto request = new DatasetCreateRequestDto(
                    idempotencyKeyHolder[0],
                    type,
                    name,
                    txtDesc.getText() != null ? txtDesc.getText().trim() : "",
                    visibility,
                    canonical,
                    metadata
            );

            long dialogEpoch = requestEpoch.get();
            long dialogGeneration = controllerGeneration.get();
            long dialogSessionEpoch = com.algorithmstudio.service.remote.ClientSessionCoordinator.getInstance().getGeneration();

            CompletableFuture<DatasetDetailDto> rawFuture = datasetClient.createAsync(request);
            this.activeDialogFuture = rawFuture;
            trackRequest(rawFuture);

            rawFuture.whenComplete((created, ex) -> Platform.runLater(() -> {
                if (disposed || activeDialog != dialog || !dialog.isShowing() || dialogEpoch != requestEpoch.get() || dialogGeneration != controllerGeneration.get() ||
                    dialogSessionEpoch != com.algorithmstudio.service.remote.ClientSessionCoordinator.getInstance().getGeneration()) {
                    return; // Guard against stale session/epoch
                }
                if (ex != null) {
                    saveBtn.setDisable(false);
                    Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
                    lblError.setText("Lỗi lưu dữ liệu: " + (cause.getMessage() != null ? cause.getMessage() : "Thất bại"));
                    lblError.setVisible(true);
                } else {
                    activeDialogFuture = null;
                    dialog.setResult(btnTypeSave);
                    dialog.close();
                    fetchDatasets();
                }
            }));
        });

        showDatasetDialog(dialog);
    }

    private void handleEditDataset(DatasetSummaryDto item) {
        if (AppState.getInstance().isTrial()) {
            TrialLockHelper.showTrialLoginPrompt();
            return;
        }
        long epoch = requestEpoch.get();
        long generation = controllerGeneration.get();
        long sessionEpoch = com.algorithmstudio.service.remote.ClientSessionCoordinator.getInstance().getGeneration();

        trackFuture(datasetClient.getAsync(item.getId()))
                .whenComplete((detail, ex) -> Platform.runLater(() -> {
                    if (disposed || !viewActive || epoch != requestEpoch.get() || generation != controllerGeneration.get() ||
                        sessionEpoch != com.algorithmstudio.service.remote.ClientSessionCoordinator.getInstance().getGeneration()) {
                        return;
                    }
                    if (ex != null) {
                        Alert alert = DialogHelper.createAlert(Alert.AlertType.ERROR, "Lỗi", "Không thể tải thông tin bộ dữ liệu", ex.getMessage(), getWindow());
                        showDatasetDialog(alert);
                        return;
                    }
                    showEditDialog(detail);
                }));
    }

    private void showEditDialog(DatasetDetailDto detail) {
        Dialog<ButtonType> dialog = new Dialog<>();
        this.activeDialog = dialog;
        dialog.setTitle("Chỉnh sửa bộ dữ liệu");
        dialog.getDialogPane().getStyleClass().add("dataset-form-dialog");

        ButtonType btnTypeSave = new ButtonType("Lưu thay đổi", ButtonBar.ButtonData.OK_DONE);
        ButtonType btnTypeCancel = new ButtonType("Hủy", ButtonBar.ButtonData.CANCEL_CLOSE);
        dialog.getDialogPane().getButtonTypes().addAll(btnTypeSave, btnTypeCancel);

        Node headerNode = DialogHelper.createDialogHeader(
                "Chỉnh sửa bộ dữ liệu",
                null,
                null,
                dialog::close
        );
        dialog.getDialogPane().setHeader(headerNode);

        VBox form = new VBox(14);

        TextField txtName = new TextField(detail.getTitle());
        txtName.setPrefWidth(320);

        TextArea txtDesc = new TextArea(detail.getDescription() != null ? detail.getDescription() : "");
        txtDesc.setPrefRowCount(3);
        txtDesc.setPrefWidth(320);
        txtDesc.setWrapText(true);

        Label lblError = new Label();
        lblError.getStyleClass().add("dialog-error-label");
        lblError.setWrapText(true);
        lblError.setVisible(false);
        lblError.managedProperty().bind(lblError.visibleProperty());

        form.getChildren().addAll(
                FloatingLabelHelper.wrap(txtName, "Tên bộ dữ liệu *"),
                FloatingLabelHelper.wrap(txtDesc, "Mô tả"),
                lblError);

        ScrollPane scroll = new ScrollPane(form);
        scroll.getStyleClass().add("dialog-content-scroll");
        scroll.setFitToWidth(true);
        scroll.setMaxHeight(380);

        dialog.getDialogPane().setContent(scroll);
        DialogHelper.styleDialog(dialog, getWindow());

        Button saveBtn = (Button) dialog.getDialogPane().lookupButton(btnTypeSave);
        final String[] idempotencyKeyHolder = new String[]{ UUID.randomUUID().toString() };
        final String[] lastInputSignature = new String[]{ "" };

        dialog.setOnHidden(e -> {
            if (activeDialogFuture != null && !activeDialogFuture.isDone()) {
                activeDialogFuture.cancel(true);
                activeDialogFuture = null;
            }
            if (activeDialog == dialog) {
                activeDialog = null;
            }
        });

        saveBtn.addEventFilter(javafx.event.ActionEvent.ACTION, event -> {
            event.consume(); // Always consume to prevent auto-closing!

            String name = txtName.getText() != null ? txtName.getText().trim() : "";
            if (name.isBlank()) {
                lblError.setText("Vui lòng nhập tên bộ dữ liệu.");
                lblError.setVisible(true);
                return;
            }

            String currentSig = name + "|" + txtDesc.getText();
            if (!currentSig.equals(lastInputSignature[0])) {
                idempotencyKeyHolder[0] = UUID.randomUUID().toString();
                lastInputSignature[0] = currentSig;
            }

            saveBtn.setDisable(true);
            lblError.setVisible(false);

            DatasetUpdateRequestDto request = new DatasetUpdateRequestDto(
                    idempotencyKeyHolder[0],
                    detail.getId(),
                    detail.getVersion(),
                    name,
                    txtDesc.getText() != null ? txtDesc.getText().trim() : "",
                    detail.getVisibility(),
                    detail.getCanonicalData(),
                    detail.getConfigMetadata()
            );

            long dialogEpoch = requestEpoch.get();
            long dialogGeneration = controllerGeneration.get();
            long dialogSessionEpoch = com.algorithmstudio.service.remote.ClientSessionCoordinator.getInstance().getGeneration();

            CompletableFuture<DatasetDetailDto> rawFuture = datasetClient.updateAsync(request);
            this.activeDialogFuture = rawFuture;
            trackRequest(rawFuture);

            rawFuture.whenComplete((updated, ex) -> Platform.runLater(() -> {
                if (disposed || activeDialog != dialog || !dialog.isShowing() || dialogEpoch != requestEpoch.get() || dialogGeneration != controllerGeneration.get() ||
                    dialogSessionEpoch != com.algorithmstudio.service.remote.ClientSessionCoordinator.getInstance().getGeneration()) {
                    return;
                }
                if (ex != null) {
                    saveBtn.setDisable(false);
                    Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
                    if (cause instanceof ProtocolSyntaxException pe && pe.getErrorCode() == ErrorCode.CONFLICT) {
                        lblError.setText("Xung đột phiên bản: Bộ dữ liệu đã bị chỉnh sửa ở phiên khác. Vui lòng đóng hộp thoại và làm mới danh sách.");
                    } else {
                        lblError.setText("Lỗi cập nhật: " + cause.getMessage());
                    }
                    lblError.setVisible(true);
                } else {
                    activeDialogFuture = null;
                    dialog.setResult(btnTypeSave);
                    dialog.close();
                    fetchDatasets();
                }
            }));
        });

        showDatasetDialog(dialog);
    }

    void handleToggleVisibility(DatasetSummaryDto item) {
        handleToggleVisibility(item, null);
    }

    void handleToggleVisibility(DatasetSummaryDto item, Node controlToDisable) {
        if (disposed || !viewActive || item == null) return;
        if (AppState.getInstance().isTrial()) {
            TrialLockHelper.showTrialLoginPrompt(getWindow());
            return;
        }
        boolean isSystemSeed = item.getOwnerId() == null;
        if (isSystemSeed || !item.isOwner()) {
            return;
        }

        boolean isPub = "PUBLIC".equalsIgnoreCase(item.getVisibility());
        String targetVis = isPub ? "PRIVATE" : "PUBLIC";
        String actionLabel = isPub ? "Thu hồi" : "Chia sẻ";
        String actionName = isPub ? "thu hồi (chuyển sang Riêng tư)" : "chia sẻ (chuyển sang Công khai)";

        String content = isPub
                ? "Bộ dữ liệu này sẽ chỉ hiển thị với riêng bạn."
                : "Tất cả người dùng khác sẽ có thể xem và nạp bộ dữ liệu này.";

        Alert confirm = DialogHelper.createConfirmation(
                "Xác nhận thay đổi quyền hiển thị",
                "Bạn có chắc muốn " + actionName + " bộ dữ liệu \"" + item.getTitle() + "\"?",
                content,
                actionLabel,
                false,
                getWindow()
        );

        long preModalEpoch = requestEpoch.get();
        long preModalGeneration = controllerGeneration.get();
        long preModalSessionEpoch = com.algorithmstudio.service.remote.ClientSessionCoordinator.getInstance().getGeneration();

        Optional<ButtonType> result = showDatasetDialog(confirm);
        if (result.isEmpty() || (result.get().getButtonData() != ButtonBar.ButtonData.OK_DONE && result.get() != ButtonType.OK)) {
            // Cancelled: keep existing state, do nothing
            return;
        }

        if (disposed || !viewActive || preModalEpoch != requestEpoch.get() ||
            preModalGeneration != controllerGeneration.get() ||
            preModalSessionEpoch != com.algorithmstudio.service.remote.ClientSessionCoordinator.getInstance().getGeneration()) {
            return;
        }

        if (controlToDisable != null) {
            controlToDisable.setDisable(true);
        }
        long epoch = requestEpoch.get();
        long generation = controllerGeneration.get();
        long sessionEpoch = com.algorithmstudio.service.remote.ClientSessionCoordinator.getInstance().getGeneration();

        CompletableFuture<DatasetSummaryDto> future;
        try {
            future = datasetClient.setVisibilityAsync(item.getId(), item.getVersion(), targetVis);
            trackRequest(future);
        } catch (RuntimeException syncEx) {
            if (controlToDisable != null) {
                controlToDisable.setDisable(false);
            }
            Throwable cause = syncEx.getCause() != null ? syncEx.getCause() : syncEx;
            String msg = cause.getMessage() != null && !cause.getMessage().isBlank()
                    ? cause.getMessage() : "Không thể thay đổi quyền hiển thị.";
            Alert alert = DialogHelper.createAlert(Alert.AlertType.ERROR, "Lỗi thay đổi quyền hiển thị", "Không thể thay đổi quyền", msg, getWindow());
            showDatasetDialog(alert);
            return;
        }

        future.whenComplete((updated, ex) -> Platform.runLater(() -> {
            if (disposed || !viewActive || epoch != requestEpoch.get() || generation != controllerGeneration.get() ||
                sessionEpoch != com.algorithmstudio.service.remote.ClientSessionCoordinator.getInstance().getGeneration()) {
                return;
            }
            if (ex != null) {
                if (controlToDisable != null) {
                    controlToDisable.setDisable(false);
                }
                Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
                String errHeader = "Không thể thay đổi quyền";
                String errMsg = cause.getMessage();
                if (cause instanceof ProtocolSyntaxException pe && pe.getErrorCode() == ErrorCode.CONFLICT) {
                    errHeader = "Xung đột phiên bản";
                    errMsg = "Bộ dữ liệu đã bị cập nhật ở phiên khác. Danh sách sẽ được tự động làm mới.";
                }
                Alert alert = DialogHelper.createAlert(Alert.AlertType.ERROR, "Lỗi thay đổi quyền hiển thị", errHeader, errMsg, getWindow());
                showDatasetDialog(alert);
                fetchDatasets();
                return;
            }

            if (updated == null || !item.getId().equals(updated.getId())) {
                if (controlToDisable != null) {
                    controlToDisable.setDisable(false);
                }
                fetchDatasets();
                return;
            }

            boolean serverIsPub = "PUBLIC".equalsIgnoreCase(updated.getVisibility());
            double targetX = serverIsPub ? 2.0 : 94.0;

            if (controlToDisable != null) {
                ToggleButton btnPub = (ToggleButton) controlToDisable.lookup("#btnVisPublic");
                ToggleButton btnPriv = (ToggleButton) controlToDisable.lookup("#btnVisPrivate");
                if (btnPub != null) btnPub.setSelected(serverIsPub);
                if (btnPriv != null) btnPriv.setSelected(!serverIsPub);

                Region indicator = (Region) controlToDisable.lookup(".dataset-visibility-indicator");
                if (indicator != null && Math.abs(indicator.getTranslateX() - targetX) > 0.5) {
                    TranslateTransition tt = new TranslateTransition(Duration.millis(160), indicator);
                    tt.setToX(targetX);
                    tt.setOnFinished(e -> {
                        if (controlToDisable != null) {
                            controlToDisable.setDisable(false);
                        }
                        fetchDatasets();
                    });
                    tt.play();
                    return;
                }
                if (indicator != null) {
                    indicator.setTranslateX(targetX);
                }
                controlToDisable.setDisable(false);
            }
            fetchDatasets();
        }));
    }

    private void handleDeleteDataset(DatasetSummaryDto item) {
        if (AppState.getInstance().isTrial()) {
            TrialLockHelper.showTrialLoginPrompt();
            return;
        }
        Alert confirm = DialogHelper.createConfirmation(
                "Xác nhận xóa bộ dữ liệu",
                "Bạn có chắc chắn muốn xóa bộ dữ liệu \"" + item.getTitle() + "\"?",
                "Hành động này không thể hoàn tác.",
                "Xóa",
                true,
                getWindow()
        );

        Optional<ButtonType> result = showDatasetDialog(confirm);
        if (result.isPresent() && (result.get().getButtonData() == ButtonBar.ButtonData.OK_DONE || result.get() == ButtonType.OK)) {
            long epoch = requestEpoch.get();
            long generation = controllerGeneration.get();
            long sessionEpoch = com.algorithmstudio.service.remote.ClientSessionCoordinator.getInstance().getGeneration();

            trackFuture(datasetClient.deleteAsync(item.getId()))
                    .whenComplete((resp, ex) -> Platform.runLater(() -> {
                        if (disposed || !viewActive || epoch != requestEpoch.get() || generation != controllerGeneration.get() ||
                            sessionEpoch != com.algorithmstudio.service.remote.ClientSessionCoordinator.getInstance().getGeneration()) {
                            return;
                        }
                        if (ex != null) {
                            Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
                            Alert alert = DialogHelper.createAlert(Alert.AlertType.ERROR, "Lỗi xóa dữ liệu", "Không thể xóa bộ dữ liệu", cause.getMessage(), getWindow());
                            showDatasetDialog(alert);
                        }
                        fetchDatasets();
                    }));
        }
    }

    public StackPane getWrapperAddGraph() { return wrapperAddGraph; }
    public StackPane getWrapperAddCpu() { return wrapperAddCpu; }
    public Button getBtnAddGraphDataset() { return btnAddGraphDataset; }
    public Button getBtnAddCpuDataset() { return btnAddCpuDataset; }
}
