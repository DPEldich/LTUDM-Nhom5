package com.algorithmstudio.controller;

import com.algorithmstudio.component.FloatingLabelHelper;

import com.algorithmstudio.component.GraphLayoutFactory;
import com.algorithmstudio.component.GraphLayoutSnapshot;
import com.algorithmstudio.component.GraphNodeMovePolicy;
import com.algorithmstudio.component.GraphReplayCanvas;
import com.algorithmstudio.model.GraphRequest;
import com.algorithmstudio.service.graph.*;
import com.algorithmstudio.service.graph.replay.GraphReplaySession;
import com.algorithmstudio.service.graph.replay.GraphReplaySpeed;
import com.algorithmstudio.service.graph.replay.GraphReplayState;
import com.algorithmstudio.service.input.GraphInputParser;
import com.algorithmstudio.service.input.GraphValidationService;
import com.algorithmstudio.service.input.UnavailableGraphValidationService;
import com.algorithmstudio.service.input.InputDiagnostic;
import com.algorithmstudio.util.IconHelper;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.*;
import javafx.util.Duration;

import java.net.URL;
import java.util.*;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Controller for Step-by-Step Graph Simulation Modal (SIM-GRAPH-03).
 *
 * <p>Key architecture specifications:
 * <ul>
 *   <li>Dedicated managed daemon worker calculates trace off-FX; modal opens immediately in LOADING state without autoplay.</li>
 *   <li>Immutable raw snapshot strings captured on FX thread; worker never touches UI controls.</li>
 *   <li>Ready state initializes GraphReplaySession at Frame 0, speed 1.0×.</li>
 *   <li>GraphReplayCanvas maintains persistent cached node and edge-ID scene graph objects.</li>
 *   <li>Responsive 900px breakpoint for side-by-side vs stacked layout based on measured container width.</li>
 *   <li>Dynamic column display: Dijkstra shows Distance/Parent/Status; A* shows g/h/f/Parent/Status.</li>
 *   <li>Concise Vietnamese explanations and text-rich compact legend.</li>
 *   <li>Uniform 36px footer controls, 8px gaps, accessible Tab cycling and Escape dismissal.</li>
 * </ul>
 */
public class GraphSimulationModalController implements Initializable {

    // FXML Bindings - Root & Header
    @FXML private VBox modalRoot;
    @FXML private HBox modalHeader;
    @FXML private StackPane iconModalHead;
    @FXML private Label lblModalTitle;
    @FXML private Label lblModalSubtitle;
    @FXML private Button btnCloseHeader;

    // FXML Bindings - State Views
    @FXML private StackPane contentStack;
    @FXML private VBox loadingView;
    @FXML private ProgressIndicator progressIndicator;
    @FXML private Label lblLoadingTitle;
    @FXML private Label lblLoadingSubtitle;

    @FXML private VBox errorView;
    @FXML private StackPane iconErrorBox;
    @FXML private Label lblErrorTitle;
    @FXML private Label lblErrorMessage;
    @FXML private Label lblErrorGuidance;
    @FXML private Button btnErrorClose;

    // FXML Bindings - Ready ScrollPane & Content
    @FXML private ScrollPane readyScrollPane;
    @FXML private VBox readyContent;

    // Overview Strip
    @FXML private FlowPane overviewBar;
    @FXML private Label lblStepIndex;
    @FXML private Label lblAlgorithmMode;
    @FXML private Label lblCurrentEvent;
    @FXML private Label lblPathSummary;
    @FXML private Label lblCostSummary;
    @FXML private Label badgePlaybackState;

    // Main Responsive Container
    @FXML private VBox cardsContainer;
    @FXML private VBox cardGraph;
    @FXML private StackPane graphReplayContainer;
    @FXML private FlowPane legendBox;
    @FXML private VBox explanationBox;
    @FXML private Label lblExplanation;

    @FXML private VBox cardDetails;
    @FXML private ListView<String> listFrontier;
    @FXML private Label lblTableTitle;
    @FXML private Label lblTableSub;
    @FXML private TableView<VertexTableRow> tableVertices;
    @FXML private TableColumn<VertexTableRow, String> colVertex;
    @FXML private TableColumn<VertexTableRow, String> colG;
    @FXML private TableColumn<VertexTableRow, String> colH;
    @FXML private TableColumn<VertexTableRow, String> colF;
    @FXML private TableColumn<VertexTableRow, String> colParent;
    @FXML private TableColumn<VertexTableRow, String> colStatus;

    // Footer Controls
    @FXML private HBox modalFooter;
    @FXML private Button btnPrev;
    @FXML private Button btnPlayPause;
    @FXML private Button btnNext;
    @FXML private Button btnReset;
    @FXML private ComboBox<String> cmbSpeed;
    @FXML private Label lblFooterHint;
    @FXML private Button btnModalClose;

    // Canvas Component
    private final GraphReplayCanvas replayCanvas = new GraphReplayCanvas();

    // Data Collections
    private final ObservableList<VertexTableRow> vertexRows = FXCollections.observableArrayList();
    private final Map<String, VertexTableRow> rowMap = new HashMap<>();
    private final ObservableList<String> frontierItems = FXCollections.observableArrayList();

    // Lifecycle & Worker
    private final ExecutorService workerExecutor = createWorkerExecutor();

    private static ExecutorService createWorkerExecutor() {
        return Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "graph-sim-worker");
            t.setDaemon(true);
            return t;
        });
    }

    @FunctionalInterface
    public interface TraceProvider {
        GraphTrace provide(GraphRequest request, GraphTraceOptions options) throws Exception;
    }

    private TraceProvider traceProvider = com.algorithmstudio.service.remote.RemoteGraphTraceProvider.getInstance();

    public void setTraceProvider(TraceProvider provider) {
        setTraceProviderForTesting(provider);
    }

    public void setTraceProviderForTesting(TraceProvider provider) {
        this.traceProvider = provider != null ? provider : com.algorithmstudio.service.remote.RemoteGraphTraceProvider.getInstance();
    }

    private GraphValidationService validationService = com.algorithmstudio.service.remote.RemoteGraphValidationService.getInstance();

    public void setValidationService(GraphValidationService validationService) {
        setValidationServiceForTesting(validationService);
    }

    public void setValidationServiceForTesting(GraphValidationService validationService) {
        this.validationService = validationService != null ? validationService : com.algorithmstudio.service.remote.RemoteGraphValidationService.getInstance();
    }

    private final AtomicLong sessionToken = new AtomicLong(0);
    private Future<?> activeWorkerTask = null;
    private volatile boolean cancelled = false;
    private Runnable onCloseCallback;
    private Runnable onCancellationListener;

    private GraphSimulationSnapshot currentSnapshot;
    private GraphTrace currentTrace;
    private GraphLayoutSnapshot currentLayout;
    private GraphReplaySession session;
    private Timeline playbackTimeline;

    private double lastKnownBodyWidth = 880.0;
    private Boolean currentIsHorizontal = null;

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        // Setup Header & Close Icons
        if (iconModalHead != null) {
            iconModalHead.getChildren().setAll(IconHelper.createIcon("route", 18, "icon-primary"));
        }
        if (btnCloseHeader != null) {
            btnCloseHeader.setGraphic(IconHelper.createIcon("x", 16, "icon-muted"));
            btnCloseHeader.setOnAction(e -> handleClose());
            btnCloseHeader.setDefaultButton(false);
        }
        if (btnErrorClose != null) {
            btnErrorClose.setOnAction(e -> handleClose());
            btnErrorClose.setDefaultButton(false);
        }
        if (btnModalClose != null) {
            btnModalClose.setOnAction(e -> handleClose());
            btnModalClose.setDefaultButton(false);
        }
        if (iconErrorBox != null) {
            iconErrorBox.getChildren().setAll(IconHelper.createIcon("info", 20, "icon-danger"));
        }

        // Install Replay Canvas into container
        if (graphReplayContainer != null) {
            graphReplayContainer.getChildren().setAll(replayCanvas);
            replayCanvas.prefWidthProperty().bind(graphReplayContainer.widthProperty());
            replayCanvas.prefHeightProperty().bind(graphReplayContainer.heightProperty());
        }

        // Setup Speed ComboBox (0.5×, 1.0×, 2.0×)
        if (cmbSpeed != null) {
            cmbSpeed.getItems().setAll("0.5×", "1.0×", "2.0×");
            cmbSpeed.setValue("1.0×");
            FloatingLabelHelper.wrap(cmbSpeed, "Tốc độ");
            cmbSpeed.setOnAction(e -> {
                if (session != null) {
                    double speedVal = parseSpeed(cmbSpeed.getValue());
                    session.setSpeed(speedVal);
                    if (playbackTimeline != null) {
                        playbackTimeline.setRate(session.getSpeedMultiplier());
                    }
                }
            });
        }

        // Setup Playback Buttons Actions
        if (btnPlayPause != null) {
            btnPlayPause.setOnAction(e -> handlePlayPause());
        }
        if (btnNext != null) {
            btnNext.setOnAction(e -> handleStepNext());
        }
        if (btnPrev != null) {
            btnPrev.setOnAction(e -> handleStepPrevious());
        }
        if (btnReset != null) {
            btnReset.setOnAction(e -> handleReset());
        }

        // Setup Table Columns
        setupTableColumns();

        // Bind Table & List to Observable Lists
        if (tableVertices != null) {
            tableVertices.setItems(vertexRows);
        }
        if (listFrontier != null) {
            listFrontier.setItems(frontierItems);
        }

        // Responsive Body Width Listener
        if (cardsContainer != null) {
            cardsContainer.widthProperty().addListener((obs, oldW, newW) -> {
                if (newW != null && newW.doubleValue() > 0) {
                    lastKnownBodyWidth = newW.doubleValue();
                    updateResponsiveLayout(lastKnownBodyWidth);
                }
            });
        }

        // Setup Keyboard Navigation
        setupKeyboardNavigation();

        // Initialize monotonic Timeline (1000ms base step)
        initTimeline();

        // Default to loading state
        setLoadingState();
    }

    private void setupTableColumns() {
        if (colVertex != null) {
            colVertex.setCellValueFactory(data -> data.getValue().vertexProperty());
        }
        if (colG != null) {
            colG.setCellValueFactory(data -> data.getValue().gProperty());
        }
        if (colH != null) {
            colH.setCellValueFactory(data -> data.getValue().hProperty());
        }
        if (colF != null) {
            colF.setCellValueFactory(data -> data.getValue().fProperty());
        }
        if (colParent != null) {
            colParent.setCellValueFactory(data -> data.getValue().parentProperty());
        }
        if (colStatus != null) {
            colStatus.setCellValueFactory(data -> data.getValue().statusProperty());
        }
    }

    private void initTimeline() {
        playbackTimeline = new Timeline(new KeyFrame(Duration.millis(1000), e -> {
            if (session != null && session.getState() == GraphReplayState.PLAYING) {
                boolean advanced = session.tick();
                updateView(session.getCurrentFrame());
                if (!advanced || session.getState() == GraphReplayState.FINISHED) {
                    stopTimeline();
                }
            } else {
                stopTimeline();
            }
        }));
        playbackTimeline.setCycleCount(Animation.INDEFINITE);
    }

    private void startTimeline() {
        if (playbackTimeline != null) {
            if (session != null) {
                playbackTimeline.setRate(session.getSpeedMultiplier());
            }
            playbackTimeline.play();
        }
    }

    private void stopTimeline() {
        if (playbackTimeline != null) {
            playbackTimeline.stop();
        }
    }

    // =========================================================================
    // Control Handlers
    // =========================================================================

    private void handlePlayPause() {
        if (session == null) return;
        if (session.getState() == GraphReplayState.PLAYING) {
            session.pause();
            stopTimeline();
        } else if (session.canPlay()) {
            session.play();
            startTimeline();
        }
        updateView(session.getCurrentFrame());
    }

    private void handleStepNext() {
        if (session == null || !session.canStepNext()) return;
        stopTimeline();
        session.stepNext();
        updateView(session.getCurrentFrame());
    }

    private void handleStepPrevious() {
        if (session == null || !session.canStepPrevious()) return;
        stopTimeline();
        session.stepPrevious();
        updateView(session.getCurrentFrame());
    }

    private void handleReset() {
        if (session == null || !session.canReset()) return;
        stopTimeline();
        session.reset();
        updateView(session.getCurrentFrame());
    }

    private double parseSpeed(String label) {
        if (label == null) return 1.0;
        if (label.contains("0.5")) return 0.5;
        if (label.contains("2.0") || label.contains("2")) return 2.0;
        return 1.0;
    }

    // =========================================================================
    // Simulation Lifecycle: Start / Loading / Error / Ready
    // =========================================================================

    public void startSimulation(GraphSimulationSnapshot snapshot) {
        startSimulation(snapshot, null);
    }

    public void startSimulation(GraphSimulationSnapshot snapshot, GraphLayoutSnapshot layout) {
        if (workerExecutor.isShutdown()) {
            throw new IllegalStateException("Màn hình mô phỏng đã được đóng hoàn toàn.");
        }
        Objects.requireNonNull(snapshot, "snapshot không được null.");
        long token = sessionToken.incrementAndGet();
        final long sessionEpoch = com.algorithmstudio.service.remote.ClientSessionCoordinator.getInstance().getGeneration();
        final GraphLayoutSnapshot capturedLayout = layout;
        this.cancelled = false;

        setLoadingState();
        this.currentSnapshot = snapshot;
        this.currentLayout = capturedLayout;

        if (activeWorkerTask != null && !activeWorkerTask.isDone()) {
            activeWorkerTask.cancel(true);
            activeWorkerTask = null;
        }

        this.activeWorkerTask = workerExecutor.submit(() -> {
            try {
                if (cancelled || token != sessionToken.get() || Thread.currentThread().isInterrupted()) {
                    return;
                }

                GraphInputParser parser = new GraphInputParser();
                GraphRequest req = parser.parse(
                        snapshot.getRawPayload(),
                        "JSON",
                        snapshot.getAlgorithm(),
                        snapshot.getMode(),
                        snapshot.getSource(),
                        snapshot.getDestination()
                );

                if (cancelled || token != sessionToken.get() || Thread.currentThread().isInterrupted()) {
                    return;
                }

                GraphValidationService validator = this.validationService;
                List<InputDiagnostic> errors = validator.validate(req).stream()
                        .filter(d -> d.severity() != InputDiagnostic.Severity.WARNING)
                        .toList();
                if (!errors.isEmpty()) {
                    throw new IllegalArgumentException(errors.get(0).display());
                }

                if (cancelled || token != sessionToken.get() || Thread.currentThread().isInterrupted()) {
                    return;
                }

                GraphTrace trace = traceProvider.provide(req, GraphTraceOptions.defaults());

                Platform.runLater(() -> {
                    if (!cancelled && token == sessionToken.get() && sessionEpoch == com.algorithmstudio.service.remote.ClientSessionCoordinator.getInstance().getGeneration()) {
                        setReadyState(snapshot, trace, capturedLayout);
                    }
                });
            } catch (CancellationException ignored) {
                // Task cancelled cleanly
            } catch (Exception ex) {
                if (ex.getCause() instanceof CancellationException || ex.getCause() instanceof InterruptedException) {
                    return;
                }
                Platform.runLater(() -> {
                    if (!cancelled && token == sessionToken.get() && sessionEpoch == com.algorithmstudio.service.remote.ClientSessionCoordinator.getInstance().getGeneration()) {
                        setErrorState(ex);
                    }
                });
            }
        });
    }

    public void setLoadingState() {
        disposeSession();
        if (loadingView != null) {
            loadingView.setVisible(true);
            loadingView.setManaged(true);
        }
        if (errorView != null) {
            errorView.setVisible(false);
            errorView.setManaged(false);
        }
        if (readyScrollPane != null) {
            readyScrollPane.setVisible(false);
            readyScrollPane.setManaged(false);
        }
        if (lblModalSubtitle != null) {
            lblModalSubtitle.setText("Đang khởi tạo phiên mô phỏng thuật toán...");
        }
        disableFooterControls();
    }

    public void setErrorState(Throwable error) {
        disposeSession();
        if (loadingView != null) {
            loadingView.setVisible(false);
            loadingView.setManaged(false);
        }
        if (errorView != null) {
            errorView.setVisible(true);
            errorView.setManaged(true);
        }
        if (readyScrollPane != null) {
            readyScrollPane.setVisible(false);
            readyScrollPane.setManaged(false);
        }

        String title = "Không thể khởi tạo mô phỏng";
        String message = error != null && error.getMessage() != null ? error.getMessage() : "Đã xảy ra lỗi không xác định.";
        String guidance = "Vui lòng kiểm tra lại cấu hình đỉnh nguồn, đích hoặc dữ liệu đồ thị.";

        if (lblErrorTitle != null) lblErrorTitle.setText(title);
        if (lblErrorMessage != null) lblErrorMessage.setText(message);
        if (lblErrorGuidance != null) lblErrorGuidance.setText(guidance);

        disableFooterControls();
    }

    private void disableFooterControls() {
        if (btnPrev != null) btnPrev.setDisable(true);
        if (btnPlayPause != null) {
            btnPlayPause.setDisable(true);
            btnPlayPause.setText("Bắt đầu");
            btnPlayPause.setGraphic(null);
        }
        if (btnNext != null) btnNext.setDisable(true);
        if (btnReset != null) btnReset.setDisable(true);
        if (cmbSpeed != null) cmbSpeed.setDisable(true);
    }

    public void setReadyState(GraphSimulationSnapshot snapshot, GraphTrace trace) {
        setReadyState(snapshot, trace, null);
    }

    public void setReadyState(GraphSimulationSnapshot snapshot, GraphTrace trace, GraphLayoutSnapshot layout) {
        disposeSession();

        this.currentSnapshot = Objects.requireNonNull(snapshot, "Snapshot không được null.");
        this.currentTrace = Objects.requireNonNull(trace, "Trace không được null.");

        // Validate full node-set and layout validity on trace acceptance
        GraphLayoutSnapshot effectiveLayout;
        if (layout != null) {
            List<String> traceNodes = trace.solveResult() != null ? trace.solveResult().nodes() : null;
            if (traceNodes == null || !new LinkedHashSet<>(traceNodes).equals(layout.getNodeNames())) {
                setErrorState(new IllegalArgumentException("Bố trí đồ thị không tương thích với kết quả mô phỏng: danh sách đỉnh không khớp."));
                return;
            }
            if (!Double.isFinite(layout.getLogicalWidth()) || layout.getLogicalWidth() <= 0.0 ||
                    !Double.isFinite(layout.getLogicalHeight()) || layout.getLogicalHeight() <= 0.0 ||
                    !GraphLayoutFactory.isLayoutValid(layout, GraphNodeMovePolicy.MIN_DISTANCE, GraphNodeMovePolicy.DEFAULT_BOUNDARY_MARGIN)) {
                setErrorState(new IllegalArgumentException("Bố trí đồ thị không hợp lệ: vi phạm khoảng cách tối thiểu hoặc giới hạn biên."));
                return;
            }
            effectiveLayout = layout;
        } else {
            List<String> traceNodes = trace.solveResult() != null && trace.solveResult().nodes() != null
                    ? trace.solveResult().nodes() : Collections.emptyList();
            effectiveLayout = GraphLayoutFactory.createInitialLayout(traceNodes, 1L);
        }
        this.currentLayout = effectiveLayout;

        this.session = new GraphReplaySession(trace);
        if (cmbSpeed != null) {
            cmbSpeed.setDisable(false);
            cmbSpeed.setValue("1.0×");
            session.setSpeed(1.0);
        }

        // Subtitle
        String alg = snapshot.getAlgorithm();
        String mode = snapshot.getMode();
        String src = snapshot.getSource();
        String dst = snapshot.getDestination();
        int n = trace.solveResult() != null && trace.solveResult().nodes() != null ? trace.solveResult().nodes().size() : 0;
        int m = trace.solveResult() != null && trace.solveResult().edges() != null ? trace.solveResult().edges().size() : 0;
        if (lblModalSubtitle != null) {
            lblModalSubtitle.setText(alg + " • " + src + " → " + dst + " • " + mode + " • " + n + " đỉnh, " + m + " cạnh");
        }
        if (lblAlgorithmMode != null) {
            lblAlgorithmMode.setText(alg + " (" + mode + ")");
        }

        // Adjust Table Columns based on Algorithm
        boolean isAStar = "A*".equalsIgnoreCase(alg);
        if (colG != null) {
            colG.setText(isAStar ? "g (Chi phí)" : "Khoảng cách");
        }
        if (colH != null) {
            colH.setVisible(isAStar);
        }
        if (colF != null) {
            colF.setVisible(isAStar);
        }
        if (lblTableTitle != null) {
            lblTableTitle.setText("Bảng trạng thái các đỉnh (" + alg + ")");
        }
        if (lblTableSub != null) {
            lblTableSub.setText(isAStar
                    ? "g (chi phí từ nguồn), h (ước lượng tới đích), f (tổng = g + h), đỉnh trước"
                    : "Khoảng cách từ nguồn, đỉnh trước và trạng thái xử lý");
        }

        // Initialize Replay Canvas
        List<String> nodes = trace.solveResult() != null && trace.solveResult().nodes() != null
                ? trace.solveResult().nodes() : Collections.emptyList();
        List<GraphEdge> edges = trace.solveResult() != null && trace.solveResult().edges() != null
                ? trace.solveResult().edges() : Collections.emptyList();
        replayCanvas.initGraph(nodes, edges, mode, effectiveLayout);

        // Initialize Table Process Rows once to preserve identities
        initVertexRows(nodes);

        // Show Ready View
        if (loadingView != null) {
            loadingView.setVisible(false);
            loadingView.setManaged(false);
        }
        if (errorView != null) {
            errorView.setVisible(false);
            errorView.setManaged(false);
        }
        if (readyScrollPane != null) {
            readyScrollPane.setVisible(true);
            readyScrollPane.setManaged(true);
        }

        // Render Frame 0
        updateView(session.getCurrentFrame());

        // Update layout container
        updateResponsiveLayout(lastKnownBodyWidth);
    }

    private void initVertexRows(List<String> nodes) {
        vertexRows.clear();
        rowMap.clear();
        for (String node : nodes) {
            VertexTableRow row = new VertexTableRow(node);
            vertexRows.add(row);
            rowMap.put(node, row);
        }
    }

    // =========================================================================
    // View Rendering & State Synchronization
    // =========================================================================

    public void updateView(GraphTraceFrame frame) {
        if (frame == null || session == null) return;

        // 1. Step index & Event pill
        if (lblStepIndex != null) {
            lblStepIndex.setText(frame.frameIndex() + " / " + (session.getFrameCount() - 1));
        }
        if (lblCurrentEvent != null) {
            lblCurrentEvent.setText(formatFrameTypeVietnamese(frame.type()));
        }

        // 2. Path & Cost strictly from current frame (not pre-revealed)
        if (frame.type() == GraphTraceFrameType.COMPLETE) {
            if (lblPathSummary != null) {
                lblPathSummary.setText(String.join(" → ", frame.reconstructedPath()));
            }
            if (lblCostSummary != null) {
                lblCostSummary.setText(String.valueOf(frame.totalCostSoFar() != null ? frame.totalCostSoFar() : 0));
            }
        } else if (frame.type() == GraphTraceFrameType.NO_PATH) {
            if (lblPathSummary != null) {
                lblPathSummary.setText("Không có đường đi");
            }
            if (lblCostSummary != null) {
                lblCostSummary.setText("—");
            }
        } else if (!frame.reconstructedPath().isEmpty()) {
            if (lblPathSummary != null) {
                lblPathSummary.setText(String.join(" → ", frame.reconstructedPath()) + " (đang dựng)");
            }
            if (lblCostSummary != null) {
                lblCostSummary.setText("—");
            }
        } else {
            if (lblPathSummary != null) {
                lblPathSummary.setText("—");
            }
            if (lblCostSummary != null) {
                lblCostSummary.setText("—");
            }
        }

        // 3. Playback State Badge
        if (badgePlaybackState != null) {
            badgePlaybackState.getStyleClass().removeAll("badge-ready", "badge-playing", "badge-paused", "badge-finished");
            switch (session.getState()) {
                case PLAYING -> {
                    badgePlaybackState.setText("ĐANG PHÁT");
                    badgePlaybackState.getStyleClass().add("badge-playing");
                }
                case PAUSED -> {
                    badgePlaybackState.setText("TẠM DỪNG");
                    badgePlaybackState.getStyleClass().add("badge-paused");
                }
                case FINISHED -> {
                    badgePlaybackState.setText("KẾT THÚC");
                    badgePlaybackState.getStyleClass().add("badge-finished");
                }
                default -> {
                    badgePlaybackState.setText("SẴN SÀNG");
                    badgePlaybackState.getStyleClass().add("badge-ready");
                }
            }
        }

        // 4. Explanation
        if (lblExplanation != null) {
            lblExplanation.setText(frame.explanation());
        }

        // 5. Canvas
        replayCanvas.renderFrame(frame);

        // 6. Frontier ListView (clean formatting)
        frontierItems.clear();
        boolean isAStar = currentSnapshot != null && "A*".equalsIgnoreCase(currentSnapshot.getAlgorithm());
        if (frame.frontier().isEmpty()) {
            frontierItems.add("(Hàng đợi rỗng)");
        } else {
            for (GraphFrontierItem item : frame.frontier()) {
                String parentStr = item.parentVertex() != null ? item.parentVertex() : "gốc";
                if (isAStar) {
                    frontierItems.add(String.format("Đỉnh %s • f=%s (g=%d, h=%s) • từ %s",
                            item.vertex(),
                            item.f() != null ? String.valueOf(item.f()) : "—",
                            item.g(),
                            item.h() != null ? String.valueOf(item.h()) : "—",
                            parentStr
                    ));
                } else {
                    frontierItems.add(String.format("Đỉnh %s • khoảng cách=%d • từ %s",
                            item.vertex(), item.priority(), parentStr));
                }
            }
        }

        // 7. Vertex Status Table
        Set<String> pathNodes = new HashSet<>(frame.reconstructedPath());
        String currentVertex = frame.currentVertex();

        for (VertexTableRow row : vertexRows) {
            GraphVertexState vs = frame.getVertexState(row.getVertex());
            if (vs != null) {
                row.setG(vs.formatG());
                row.setH(vs.formatH());
                row.setF(vs.formatF());
                row.setParent(vs.formatParent());

                if (pathNodes.contains(row.getVertex())) {
                    row.setStatus("Đường tối ưu");
                } else if (row.getVertex().equals(currentVertex)) {
                    row.setStatus("Đang xét");
                } else {
                    switch (vs.status()) {
                        case FRONTIER -> row.setStatus("Đang chờ");
                        case CURRENT -> row.setStatus("Đang xét");
                        case SETTLED -> row.setStatus("Đã xét");
                        case UNREACHABLE_TO_GOAL -> row.setStatus("Không tới đích");
                        default -> row.setStatus("Chưa xét");
                    }
                }
            }
        }

        // 8. Update Footer Controls
        if (btnPrev != null) btnPrev.setDisable(!session.canStepPrevious());
        if (btnNext != null) btnNext.setDisable(!session.canStepNext());
        if (btnReset != null) btnReset.setDisable(!session.canReset());
        if (btnPlayPause != null) {
            btnPlayPause.setDisable(!session.canPlay() && !session.canPause());
            if (session.getState() == GraphReplayState.PLAYING) {
                btnPlayPause.setText("Tạm dừng");
            } else if (session.getState() == GraphReplayState.PAUSED) {
                btnPlayPause.setText("Tiếp tục");
            } else if (session.getState() == GraphReplayState.FINISHED) {
                btnPlayPause.setText("Hoàn tất");
            } else {
                btnPlayPause.setText("Bắt đầu");
            }
        }
    }

    private String formatFrameTypeVietnamese(GraphTraceFrameType type) {
        if (type == null) return "Không rõ";
        return switch (type) {
            case INITIAL -> "Khởi tạo";
            case PREPARE_HEURISTIC -> "Chuẩn bị Heuristic (A*)";
            case START_SEARCH -> "Bắt đầu tìm kiếm";
            case SELECT_VERTEX -> "Lấy đỉnh từ hàng đợi";
            case INSPECT_EDGE -> "Xét cạnh";
            case FINISH_VERTEX -> "Chốt đỉnh đã xét";
            case GOAL_REACHED -> "Đã chạm đích";
            case RECONSTRUCT_PATH -> "Tái tạo đường đi";
            case COMPLETE -> "Hoàn tất tìm đường";
            case NO_PATH -> "Không có đường đi";
        };
    }

    // =========================================================================
    // Responsive Layout Management
    // =========================================================================

    public void updateResponsiveLayout(double containerWidth) {
        if (cardsContainer == null || cardGraph == null || cardDetails == null) {
            return;
        }

        boolean horizontal = containerWidth >= 900.0;
        if (currentIsHorizontal != null && currentIsHorizontal == horizontal) {
            return;
        }
        currentIsHorizontal = horizontal;

        cardsContainer.getChildren().clear();

        if (horizontal) {
            // Side-by-side using 2-column GridPane
            GridPane grid = new GridPane();
            grid.setHgap(14);
            grid.setVgap(0);

            ColumnConstraints colLeft = new ColumnConstraints();
            colLeft.setPercentWidth(58.0);
            colLeft.setHgrow(Priority.ALWAYS);

            ColumnConstraints colRight = new ColumnConstraints();
            colRight.setPercentWidth(42.0);
            colRight.setHgrow(Priority.ALWAYS);

            grid.getColumnConstraints().setAll(colLeft, colRight);

            GridPane.setColumnIndex(cardGraph, 0);
            GridPane.setRowIndex(cardGraph, 0);
            GridPane.setColumnIndex(cardDetails, 1);
            GridPane.setRowIndex(cardDetails, 0);

            GridPane.setFillWidth(cardGraph, true);
            GridPane.setFillWidth(cardDetails, true);

            grid.getChildren().addAll(cardGraph, cardDetails);
            cardsContainer.getChildren().add(grid);
        } else {
            // Stacked vertically
            cardsContainer.getChildren().addAll(cardGraph, cardDetails);
        }
    }

    public void updateModalDimensions(double windowWidth, double windowHeight) {
        if (modalRoot == null) return;

        double targetWidth;
        if (windowWidth <= 1024) {
            targetWidth = windowWidth * 0.94;
        } else {
            targetWidth = Math.max(940, Math.min(1240, windowWidth * 0.80));
        }
        targetWidth = Math.min(targetWidth, windowWidth * 0.96);

        double targetHeight;
        if (windowHeight <= 720) {
            targetHeight = windowHeight * 0.92;
        } else {
            targetHeight = Math.max(620, Math.min(740, windowHeight * 0.92));
        }
        targetHeight = Math.min(targetHeight, windowHeight * 0.96);

        modalRoot.setMinWidth(targetWidth);
        modalRoot.setPrefWidth(targetWidth);
        modalRoot.setMaxWidth(targetWidth);

        modalRoot.setMinHeight(targetHeight);
        modalRoot.setPrefHeight(targetHeight);
        modalRoot.setMaxHeight(targetHeight);
    }

    // =========================================================================
    // Keyboard Navigation & Focus Trap
    // =========================================================================

    private void setupKeyboardNavigation() {
        if (modalRoot == null) return;

        modalRoot.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() == KeyCode.ESCAPE) {
                handleClose();
                event.consume();
                return;
            }

            if (event.getCode() == KeyCode.SPACE) {
                Node focusOwner = modalRoot.getScene() != null ? modalRoot.getScene().getFocusOwner() : null;
                if (!(focusOwner instanceof Button) && !(focusOwner instanceof ComboBox<?>)) {
                    if (session != null) {
                        handlePlayPause();
                        event.consume();
                        return;
                    }
                }
            }

            if (event.getCode() == KeyCode.TAB) {
                List<Node> focusables = getActiveFocusableNodes();
                if (focusables.isEmpty()) return;

                Node currentFocus = modalRoot.getScene() != null ? modalRoot.getScene().getFocusOwner() : null;
                int idx = focusables.indexOf(currentFocus);

                if (event.isShiftDown()) {
                    int nextIdx = (idx <= 0) ? focusables.size() - 1 : idx - 1;
                    focusables.get(nextIdx).requestFocus();
                } else {
                    int nextIdx = (idx < 0 || idx >= focusables.size() - 1) ? 0 : idx + 1;
                    focusables.get(nextIdx).requestFocus();
                }
                event.consume();
            }
        });
    }

    private List<Node> getActiveFocusableNodes() {
        List<Node> list = new ArrayList<>();

        if (loadingView != null && loadingView.isVisible()) {
            if (btnCloseHeader != null && !btnCloseHeader.isDisable()) list.add(btnCloseHeader);
            if (btnModalClose != null && !btnModalClose.isDisable()) list.add(btnModalClose);
            return list;
        }

        if (errorView != null && errorView.isVisible()) {
            if (btnCloseHeader != null && !btnCloseHeader.isDisable()) list.add(btnCloseHeader);
            if (btnErrorClose != null && !btnErrorClose.isDisable()) list.add(btnErrorClose);
            if (btnModalClose != null && !btnModalClose.isDisable()) list.add(btnModalClose);
            return list;
        }

        if (btnCloseHeader != null && !btnCloseHeader.isDisable()) list.add(btnCloseHeader);
        if (readyScrollPane != null && !readyScrollPane.isDisable()) list.add(readyScrollPane);
        if (listFrontier != null && !listFrontier.isDisable()) list.add(listFrontier);
        if (tableVertices != null && !tableVertices.isDisable()) list.add(tableVertices);

        if (btnPrev != null && !btnPrev.isDisable()) list.add(btnPrev);
        if (btnPlayPause != null && !btnPlayPause.isDisable()) list.add(btnPlayPause);
        if (btnNext != null && !btnNext.isDisable()) list.add(btnNext);
        if (btnReset != null && !btnReset.isDisable()) list.add(btnReset);
        if (cmbSpeed != null && !cmbSpeed.isDisable()) list.add(cmbSpeed);
        if (btnModalClose != null && !btnModalClose.isDisable()) list.add(btnModalClose);

        return list;
    }

    public void requestFocusInitial() {
        if (btnCloseHeader != null) {
            btnCloseHeader.requestFocus();
        } else if (btnModalClose != null) {
            btnModalClose.requestFocus();
        }
    }

    // =========================================================================
    // Cancellation, Cleanup and Disposal
    // =========================================================================

    public void setOnCancellationListener(Runnable listener) {
        this.onCancellationListener = listener;
    }

    public void setOnCloseCallback(Runnable callback) {
        this.onCloseCallback = callback;
    }

    public void cancel() {
        if (this.cancelled) return;
        this.cancelled = true;
        sessionToken.incrementAndGet();
        if (activeWorkerTask != null) {
            activeWorkerTask.cancel(true);
            activeWorkerTask = null;
        }
        stopTimeline();
        if (cmbSpeed != null) cmbSpeed.hide();
        if (onCancellationListener != null) {
            onCancellationListener.run();
        }
    }

    public void cancelAndClose() {
        cancel();
        dispose();
    }

    public void dispose() {
        stopTimeline();
        disposeSession();
    }

    public void shutdown() {
        cancelAndClose();
        workerExecutor.shutdownNow();
    }

    private void disposeSession() {
        stopTimeline();
        if (session != null) {
            session.close();
            session = null;
        }
        if (cmbSpeed != null) {
            cmbSpeed.hide();
        }
        this.currentTrace = null;
        this.currentSnapshot = null;
        this.currentLayout = null;

        replayCanvas.clear();
        vertexRows.clear();
        rowMap.clear();
        frontierItems.clear();
    }

    public boolean isCancelled() {
        return cancelled;
    }

    private void handleClose() {
        cancelAndClose();
        if (onCloseCallback != null) {
            onCloseCallback.run();
        }
    }

    // =========================================================================
    // Testing Seams & Getters
    // =========================================================================

    public VBox getModalRoot() { return modalRoot; }
    public VBox getLoadingView() { return loadingView; }
    public VBox getErrorView() { return errorView; }
    public Label getLblErrorMessage() { return lblErrorMessage; }
    public ScrollPane getReadyScrollPane() { return readyScrollPane; }
    public Button getBtnCloseHeader() { return btnCloseHeader; }
    public Button getBtnErrorClose() { return btnErrorClose; }
    public Button getBtnModalClose() { return btnModalClose; }
    public Button getBtnPrev() { return btnPrev; }
    public Button getBtnPlayPause() { return btnPlayPause; }
    public Button getBtnNext() { return btnNext; }
    public Button getBtnReset() { return btnReset; }
    public ComboBox<String> getCmbSpeed() { return cmbSpeed; }
    public Label getLblModalSubtitle() { return lblModalSubtitle; }
    public Label getLblStepIndex() { return lblStepIndex; }
    public Label getBadgePlaybackState() { return badgePlaybackState; }
    public Label getLblPathSummary() { return lblPathSummary; }
    public Label getLblCostSummary() { return lblCostSummary; }
    public Label getLblExplanation() { return lblExplanation; }
    public GraphReplayCanvas getReplayCanvas() { return replayCanvas; }
    public TableView<VertexTableRow> getTableVertices() { return tableVertices; }
    public ListView<String> getListFrontier() { return listFrontier; }
    public GraphSimulationSnapshot getCurrentSnapshot() { return currentSnapshot; }
    public GraphTrace getCurrentTrace() { return currentTrace; }
    public GraphLayoutSnapshot getCurrentLayout() { return currentLayout; }
    public GraphReplaySession getSession() { return session; }
    public Timeline getPlaybackTimeline() { return playbackTimeline; }
    public double getLastKnownBodyWidth() { return lastKnownBodyWidth; }
    public Boolean getCurrentIsHorizontal() { return currentIsHorizontal; }

    // =========================================================================
    // Observable Vertex Table Row Record
    // =========================================================================

    public static class VertexTableRow {
        private final String vertex;
        private final SimpleStringProperty g = new SimpleStringProperty("—");
        private final SimpleStringProperty h = new SimpleStringProperty("—");
        private final SimpleStringProperty f = new SimpleStringProperty("—");
        private final SimpleStringProperty parent = new SimpleStringProperty("—");
        private final SimpleStringProperty status = new SimpleStringProperty("Chưa xét");

        public VertexTableRow(String vertex) {
            this.vertex = Objects.requireNonNull(vertex, "vertex");
        }

        public String getVertex() { return vertex; }
        public SimpleStringProperty vertexProperty() { return new SimpleStringProperty(vertex); }

        public String getG() { return g.get(); }
        public void setG(String val) { this.g.set(val); }
        public SimpleStringProperty gProperty() { return g; }

        public String getH() { return h.get(); }
        public void setH(String val) { this.h.set(val); }
        public SimpleStringProperty hProperty() { return h; }

        public String getF() { return f.get(); }
        public void setF(String val) { this.f.set(val); }
        public SimpleStringProperty fProperty() { return f; }

        public String getParent() { return parent.get(); }
        public void setParent(String val) { this.parent.set(val); }
        public SimpleStringProperty parentProperty() { return parent; }

        public String getStatus() { return status.get(); }
        public void setStatus(String val) { this.status.set(val); }
        public SimpleStringProperty statusProperty() { return status; }
    }
}
