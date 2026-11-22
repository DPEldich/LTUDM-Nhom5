package com.algorithmstudio.controller;

import com.algorithmstudio.component.FloatingLabelHelper;
import com.algorithmstudio.component.GraphCanvas;
import com.algorithmstudio.component.InspectorCollapseHelper;
import com.algorithmstudio.model.GraphRequest;
import com.algorithmstudio.model.GraphResponse;
import com.algorithmstudio.service.AlgorithmClient;
import com.algorithmstudio.service.UnavailableAlgorithmClient;
import com.algorithmstudio.service.input.GraphValidationService;
import com.algorithmstudio.service.input.UnavailableGraphValidationService;
import com.algorithmstudio.service.remote.RemoteDatasetClient;
import com.algorithmstudio.util.AppState;
import com.algorithmstudio.util.IconHelper;
import com.google.gson.JsonParser;
import javafx.application.Platform;
import javafx.embed.swing.SwingFXUtils;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.control.*;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.*;
import javafx.stage.FileChooser;

import javax.imageio.ImageIO;
import java.io.File;
import java.net.URL;
import java.util.Objects;
import java.util.ResourceBundle;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicLong;

public class GraphController implements Initializable {

    private volatile boolean disposed = false;

    @FXML private ScrollPane inspectorScrollPane;
    @FXML private VBox inspectorContainer;
    @FXML private HBox headerGraphInspector;
    @FXML private Label lblGraphInspectorTitle;
    @FXML private VBox sectionGraphData;
    @FXML private VBox sectionQueryParams;
    @FXML private VBox sectionGraphActions;
    @FXML private Label lblSourceNode;
    @FXML private Label lblDestinationNode;
    @FXML private Label lblGraphAlgorithm;
    @FXML private Label lblGraphMode;

    private InspectorCollapseHelper collapseHelper;

    @FXML private VBox graphRoot;
    @FXML private Label graphNodeCount;
    @FXML private Label graphEdgeCount;

    @FXML private StackPane iconRequestCard;

    @FXML private TextField sourceNode;
    @FXML private TextField destinationNode;
    @FXML private ComboBox<String> graphAlgorithm;
    @FXML private ComboBox<String> graphMode;
    @FXML private Button btnAdvancedGraph;
    @FXML private StackPane wrapperAdvancedGraph;
    private String graphPayload = DEFAULT_PAYLOAD;
    private MainController mainController;

    @FXML private Button btnGraphReset;
    @FXML private Button btnGraphRun;

    @FXML private StackPane iconVisualCard;
    @FXML private Button btnExportGraph;
    @FXML private Button btnGraphSimulate;
    @FXML private StackPane wrapperGraphSimulate;

    @FXML private VBox toolbarContainer;
    @FXML private HBox graphCanvasToolbar;
    @FXML private HBox toolbarActionsBox;
    @FXML private Region toolbarSpacer;
    @FXML private VBox visualizationContainer;

    @FXML private StackPane graphCanvasContainer;

    @FXML private HBox datasetSyncBox;
    @FXML private Label lblDatasetSyncStatus;
    @FXML private Button btnDatasetRetry;
    @FXML private Button btnDatasetSaveCopy;

    @FXML private Label resultCost;
    @FXML private Label resultPath;

    private GraphCanvas graphCanvas;
    private AlgorithmClient algorithmClient = com.algorithmstudio.service.remote.RemoteAlgorithmClient.getInstance();
    private RemoteDatasetClient datasetClient = com.algorithmstudio.service.remote.RemoteDatasetClient.getInstance();
    private final com.algorithmstudio.service.remote.WorkspaceDatasetCoordinator datasetCoordinator =
            new com.algorithmstudio.service.remote.WorkspaceDatasetCoordinator("GRAPH", datasetClient);
    private GraphValidationService validationService = com.algorithmstudio.service.remote.RemoteGraphValidationService.getInstance();

    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "graph-controller-worker");
        t.setDaemon(true);
        return t;
    });
    private Future<?> activeTask = null;
    private final AtomicLong executionVersion = new AtomicLong(0);
    private final AtomicLong dataRevision = new AtomicLong(1);
    private boolean busy = false;
    private boolean programmaticUpdate = false;
    private final java.util.function.Consumer<String> navListener = viewId -> {
        if (!"graph".equalsIgnoreCase(viewId)) {
            cancelPendingTasks();
        }
    };

    private static final String DEFAULT_PAYLOAD = """
            {
              "nodes": ["A","B","C","D","E","F","G","H","I","J","K","L"],
              "edges": [
                ["A","B",4],["A","C",2],["B","D",5],["B","E",7],
                ["C","E",3],["C","F",6],["D","G",2],["E","G",4],
                ["E","F",2],["F","H",3],["G","I",5],["H","I",1],
                ["H","J",4],["I","J",2],["I","K",6],["J","L",2],
                ["K","L",3],["G","K",4]
              ],
              "source": "A",
              "destination": "L"
            }""";

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        com.algorithmstudio.service.remote.ClientSessionCoordinator.getInstance().addSessionStateListener(sessionListener);

        // Initialize collapsible inspector (Requirement B)
        if (inspectorScrollPane != null && inspectorContainer != null && headerGraphInspector != null) {
            java.util.List<javafx.scene.Node> lowerNodes = new java.util.ArrayList<>();
            if (sectionGraphData != null) lowerNodes.add(sectionGraphData);
            if (sectionQueryParams != null) lowerNodes.add(sectionQueryParams);
            if (sectionGraphActions != null) lowerNodes.add(sectionGraphActions);

            collapseHelper = new InspectorCollapseHelper(
                    inspectorScrollPane,
                    inspectorContainer,
                    headerGraphInspector,
                    lblGraphInspectorTitle,
                    iconRequestCard,
                    lowerNodes,
                    280.0,
                    52.0
            );
        }

        // Floating labels on form fields (Requirement A)
        if (sourceNode != null) FloatingLabelHelper.wrap(sourceNode, "Nguồn", lblSourceNode);
        if (destinationNode != null) FloatingLabelHelper.wrap(destinationNode, "Đích", lblDestinationNode);
        if (graphAlgorithm != null) FloatingLabelHelper.wrap(graphAlgorithm, "Thuật toán", lblGraphAlgorithm);
        if (graphMode != null) FloatingLabelHelper.wrap(graphMode, "Chế độ", lblGraphMode);

        // Embed canvas into container
        if (graphCanvasContainer != null) {
            graphCanvas = new GraphCanvas();
            graphCanvas.setOnEndpointSelected((node, button) -> {
                if (disposed) return;
                TextField field = button == javafx.scene.input.MouseButton.PRIMARY ? sourceNode : destinationNode;
                if (field != null) field.setText(node);
            });
            graphCanvasContainer.getChildren().setAll(graphCanvas);
            graphCanvas.prefWidthProperty().bind(graphCanvasContainer.widthProperty());
            graphCanvas.prefHeightProperty().bind(graphCanvasContainer.heightProperty());
        }

        // Populate comboboxes
        if (graphAlgorithm != null) {
            graphAlgorithm.getItems().setAll("Dijkstra", "A*");
            graphAlgorithm.setValue("Dijkstra");
        }

        if (graphMode != null) {
            graphMode.getItems().setAll("Undirected", "Directed");
            graphMode.setValue("Undirected");
        }

        // Icons with safe null checks
        if (iconRequestCard != null && iconRequestCard.getChildren().isEmpty()) {
            iconRequestCard.getChildren().add(IconHelper.createIcon("file-input", 18, "icon-info"));
        }
        if (btnGraphReset != null) {
            btnGraphReset.setGraphic(IconHelper.createIcon("rotate-ccw", 14, "icon"));
        }
        if (btnGraphRun != null) {
            btnGraphRun.setGraphic(IconHelper.createIcon("send", 14, "icon-white"));
        }

        if (iconVisualCard != null && iconVisualCard.getChildren().isEmpty()) {
            iconVisualCard.getChildren().add(IconHelper.createIcon("network", 16, "icon-info"));
        }
        if (btnExportGraph != null) {
            btnExportGraph.setGraphic(IconHelper.createIcon("download", 14, "icon"));
        }
        if (btnGraphSimulate != null) {
            btnGraphSimulate.setGraphic(IconHelper.createIcon("play", 14, "icon"));
            btnGraphSimulate.setOnAction(e -> handleOpenSimulation());
        }

        if (graphRoot != null) {
            graphRoot.widthProperty().addListener((obs, oldW, newW) -> {
                if (newW != null) {
                    updateLayoutResponsiveness(newW.doubleValue());
                }
            });
            if (graphRoot.getWidth() > 0) {
                updateLayoutResponsiveness(graphRoot.getWidth());
            }
        }
        if (visualizationContainer != null) {
            visualizationContainer.widthProperty().addListener((obs, oldW, newW) -> {
                if (newW != null) {
                    updateToolbarResponsiveness(newW.doubleValue());
                }
            });
        }

        // Setup handlers
        if (btnGraphReset != null) {
            btnGraphReset.setOnAction(e -> handleReset());
        }
        if (btnGraphRun != null) {
            btnGraphRun.setOnAction(e -> handleManualRun());
        }
        if (btnExportGraph != null) {
            btnExportGraph.setOnAction(e -> handleExport());
        }
        if (btnAdvancedGraph != null) {
            btnAdvancedGraph.setOnAction(e -> openAdvancedInput());
        }

        // Setup dataset synchronization UI
        if (datasetSyncBox == null) {
            datasetSyncBox = new HBox(6);
            datasetSyncBox.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
            lblDatasetSyncStatus = new Label();
            btnDatasetRetry = new Button("Thử lại");
            btnDatasetRetry.getStyleClass().addAll("btn-secondary", "btn-compact");
            btnDatasetSaveCopy = new Button("Lưu bản sao");
            btnDatasetSaveCopy.getStyleClass().addAll("btn-secondary", "btn-compact");
            datasetSyncBox.getChildren().addAll(lblDatasetSyncStatus, btnDatasetRetry, btnDatasetSaveCopy);
            datasetSyncBox.setVisible(false);
            datasetSyncBox.setManaged(false);
            if (toolbarActionsBox != null) {
                toolbarActionsBox.getChildren().add(0, datasetSyncBox);
            }
        }
        if (btnDatasetRetry != null) {
            btnDatasetRetry.setGraphic(com.algorithmstudio.util.IconHelper.createIcon("rotate-ccw", 13, "icon"));
            btnDatasetRetry.setOnAction(e -> {
                if (!datasetCoordinator.canResumeSaving() && mainController != null) mainController.openAuthModal("login");
                else datasetCoordinator.retrySaveAsync();
            });
        }
        if (btnDatasetSaveCopy != null) {
            btnDatasetSaveCopy.setGraphic(com.algorithmstudio.util.IconHelper.createIcon("copy", 13, "icon"));
            btnDatasetSaveCopy.setOnAction(e -> handleSaveAsCopy());
        }
        datasetCoordinator.addStatusListener(this::updateDatasetSyncUi);

        // Listeners for dirty tracking on configuration inputs
        if (sourceNode != null) {
            sourceNode.textProperty().addListener((obs, o, n) -> {
                if (!programmaticUpdate && !Objects.equals(o, n)) {
                    cancelPendingTasks();
                    if (datasetCoordinator != null) datasetCoordinator.markDirty();
                    if (graphCanvas != null) graphCanvas.selectEndpoints(
                            sourceNode.getText().trim(), destinationNode.getText().trim());
                    if (resultCost != null) resultCost.setText("—");
                    if (resultPath != null) {
                        resultPath.setText("Chưa phân tích");
                        resultPath.setTooltip(null);
                    }
                }
            });
        }
        if (destinationNode != null) {
            destinationNode.textProperty().addListener((obs, o, n) -> {
                if (!programmaticUpdate && !Objects.equals(o, n)) {
                    cancelPendingTasks();
                    if (datasetCoordinator != null) datasetCoordinator.markDirty();
                    if (graphCanvas != null) graphCanvas.selectEndpoints(
                            sourceNode.getText().trim(), destinationNode.getText().trim());
                    if (resultCost != null) resultCost.setText("—");
                    if (resultPath != null) {
                        resultPath.setText("Chưa phân tích");
                        resultPath.setTooltip(null);
                    }
                }
            });
        }
        if (graphAlgorithm != null) {
            graphAlgorithm.valueProperty().addListener((obs, o, n) -> {
                if (!programmaticUpdate && !Objects.equals(o, n) && datasetCoordinator != null) {
                    datasetCoordinator.markDirty();
                }
            });
        }
        if (graphMode != null) {
            graphMode.valueProperty().addListener((obs, o, n) -> {
                if (!programmaticUpdate && !Objects.equals(o, n) && datasetCoordinator != null) {
                    datasetCoordinator.markDirty();
                }
            });
        }

        AppState.getInstance().addUserListener(userListener);

        // Configure Trial mode lock wrappers (TRIAL-05)
        com.algorithmstudio.util.TrialLockHelper.setupLockWrapper(wrapperAdvancedGraph, btnAdvancedGraph);
        com.algorithmstudio.util.TrialLockHelper.setupLockWrapper(wrapperGraphSimulate, btnGraphSimulate);

        // Invalidate execution version and cancel background task on navigation away
        AppState.getInstance().addNavigationListener(navListener);

        // Initial default state rendering (suppressed if navigating from Overview)
        String pendingAlg = AppState.getInstance().getPendingGraphAlgorithm();
        boolean suppressExecution = AppState.getInstance().isSuppressCalculationOnNavigation() || pendingAlg != null;
        if (suppressExecution) {
            setupDefaultState();
            if (pendingAlg != null) {
                setSelectedAlgorithm(pendingAlg);
                AppState.getInstance().consumePendingGraphAlgorithm();
            }
        } else {
            handleReset();
        }
    }

    private void setBusy(boolean busy) {
        this.busy = busy;
        if (btnGraphRun != null) {
            btnGraphRun.setDisable(busy);
            if (busy) {
                btnGraphRun.setText("Đang xử lý…");
                btnGraphRun.setGraphic(null);
            } else {
                btnGraphRun.setText("Phân tích");
                btnGraphRun.setGraphic(IconHelper.createIcon("send", 14, "icon-white"));
            }
        }
        if (btnGraphSimulate != null) {
            btnGraphSimulate.setDisable(busy || AppState.getInstance().isTrial());
        }
        if (btnAdvancedGraph != null) {
            btnAdvancedGraph.setDisable(busy || AppState.getInstance().isTrial());
        }
    }

    private final java.util.function.Consumer<com.algorithmstudio.model.User> userListener = user -> {
        String newUserId = null;
        if (user != null) {
            com.algorithmstudio.protocol.dto.auth.PublicProfileDto profile =
                    com.algorithmstudio.service.remote.ClientSessionCoordinator.getInstance().getCurrentProfile();
            if (profile != null) {
                newUserId = profile.getUserId();
            }
        }
        if (datasetCoordinator != null) {
            datasetCoordinator.onUserChanged(newUserId);
        }
    };

    private final java.util.function.Consumer<com.algorithmstudio.service.remote.ClientSessionCoordinator.SessionState> sessionListener = state -> {
        if (!AppState.getInstance().isTrial()
                && state != com.algorithmstudio.service.remote.ClientSessionCoordinator.SessionState.AUTHENTICATED) {
            cancelPendingTasks();
            if (mainController != null && mainController.isGraphSimulationModalActive()) mainController.closeModal();
        }
    };

    public void cancelPendingTasks() {
        executionVersion.incrementAndGet();
        if (activeTask != null) {
            activeTask.cancel(true);
            activeTask = null;
        }
        if (graphCanvas != null) {
            graphCanvas.endDrag();
        }
        if (Platform.isFxApplicationThread()) {
            setBusy(false);
        } else {
            Platform.runLater(() -> setBusy(false));
        }
    }

    public void setupDefaultState() {
        programmaticUpdate = true;
        try {
            cancelPendingTasks();
            long rev = dataRevision.incrementAndGet();
            graphPayload = DEFAULT_PAYLOAD;
            updateDataSummary();
            if (sourceNode != null) sourceNode.setText("A");
            if (destinationNode != null) destinationNode.setText("L");
            if (graphAlgorithm != null) graphAlgorithm.setValue("Dijkstra");
            if (graphMode != null) graphMode.setValue("Undirected");
            if (resultCost != null) resultCost.setText("—");
            if (resultPath != null) {
                resultPath.setText("—");
                resultPath.setTooltip(null);
            }
            renderInitialTopology(DEFAULT_PAYLOAD, "Dijkstra", "Undirected", "A", "L", rev);
            com.algorithmstudio.util.TrialLockHelper.syncLockState(wrapperAdvancedGraph, btnAdvancedGraph);
            com.algorithmstudio.util.TrialLockHelper.syncLockState(wrapperGraphSimulate, btnGraphSimulate);
        } finally {
            programmaticUpdate = false;
        }
    }

    private void handleReset() {
        if (datasetCoordinator != null && datasetCoordinator.hasUnsavedChanges()) {
            if (!suppressAlertsForTesting) {
                javafx.stage.Window owner = btnGraphReset != null && btnGraphReset.getScene() != null ? btnGraphReset.getScene().getWindow() : null;
                if (owner != null && owner.isShowing()) {
                    Alert confirm = com.algorithmstudio.util.DialogHelper.createConfirmation(
                            "Xác nhận khôi phục",
                            "Thay đổi chưa lưu",
                            "Không gian làm việc có thay đổi chưa được lưu lên máy chủ. Bạn có chắc muốn khôi phục mặc định và bỏ qua thay đổi?",
                            "Khôi phục",
                            true,
                            owner
                    );
                    java.util.Optional<ButtonType> result = confirm.showAndWait();
                    if (result.isEmpty() || result.get().getButtonData() != ButtonBar.ButtonData.OK_DONE) {
                        return;
                    }
                }
            }
        }
        if (datasetCoordinator != null) {
            datasetCoordinator.clear();
        }
        setupDefaultState();
        executeCalculationAsync(true, null);
    }

    void handleManualRun() {
        if (this.busy) {
            return;
        }
        executeCalculationAsync(false, java.util.UUID.randomUUID().toString());
    }

    void handleRun() {
        if (this.busy) {
            return;
        }
        executeCalculationAsync(false, null);
    }

    private void executeCalculationAsync(boolean isReset) {
        executeCalculationAsync(isReset, null);
    }

    private void executeCalculationAsync(boolean isReset, String runId) {
        if (activeTask != null && !activeTask.isDone()) {
            activeTask.cancel(true);
            activeTask = null;
        }

        long token = executionVersion.incrementAndGet();
        final long sessionEpoch = com.algorithmstudio.service.remote.ClientSessionCoordinator.getInstance().getGeneration();
        final long currentRev = dataRevision.get();
        final long coordinatorRev = datasetCoordinator != null ? datasetCoordinator.captureRevision() : 0;
        setBusy(true);

        String payload = this.graphPayload;
        String alg = graphAlgorithm != null ? graphAlgorithm.getValue() : "Dijkstra";
        String mode = graphMode != null ? graphMode.getValue() : "Undirected";
        String src = sourceNode != null ? sourceNode.getText() : "A";
        String dst = destinationNode != null ? destinationNode.getText() : "L";

        this.activeTask = executor.submit(() -> {
            try {
                Thread.interrupted();
                if (token != executionVersion.get() || Thread.currentThread().isInterrupted()) {
                    return;
                }

                var parser = new com.algorithmstudio.service.input.GraphInputParser();
                GraphRequest req = parser.parse(payload, "JSON", alg, mode, src, dst);
                if (runId != null) {
                    req.setRunId(runId);
                }

                var errors = validationService.validate(req).stream()
                        .filter(d -> d.severity() != com.algorithmstudio.service.input.InputDiagnostic.Severity.WARNING)
                        .toList();
                if (!errors.isEmpty()) {
                    throw new IllegalArgumentException(errors.get(0).display());
                }

                if (token != executionVersion.get() || Thread.currentThread().isInterrupted()) {
                    return;
                }

                final String analyzedCanonical = parser.canonical(req);
                final java.util.Map<String, Object> analyzedMeta = new java.util.LinkedHashMap<>();
                analyzedMeta.put("algorithm", req.getAlgorithm() != null ? req.getAlgorithm() : "Dijkstra");
                analyzedMeta.put("mode", req.getMode() != null ? req.getMode() : "Undirected");
                analyzedMeta.put("source", req.getSource() != null ? req.getSource() : "A");
                analyzedMeta.put("destination", req.getDestination() != null ? req.getDestination() : "L");

                GraphResponse res = algorithmClient.solveShortestPath(req);

                Platform.runLater(() -> {
                    if (token == executionVersion.get()
                            && sessionEpoch == com.algorithmstudio.service.remote.ClientSessionCoordinator.getInstance().getGeneration()
                            && currentRev == dataRevision.get()) {
                        try {
                            applyResponse(res);
                            if (!isReset && !disposed && datasetCoordinator != null) {
                                datasetCoordinator.persistAfterAnalysisAsync(analyzedCanonical, analyzedMeta, coordinatorRev);
                            }
                        } finally {
                            setBusy(false);
                            activeTask = null;
                        }
                    }
                });
            } catch (java.util.concurrent.CancellationException | InterruptedException ex) {
                Platform.runLater(() -> {
                    if (token == executionVersion.get()
                            && sessionEpoch == com.algorithmstudio.service.remote.ClientSessionCoordinator.getInstance().getGeneration()
                            && currentRev == dataRevision.get()) {
                        setBusy(false);
                        activeTask = null;
                    }
                });
            } catch (Exception ex) {
                if (ex.getCause() instanceof java.util.concurrent.CancellationException
                        || ex.getCause() instanceof InterruptedException) {
                    Platform.runLater(() -> {
                        if (token == executionVersion.get()
                                && sessionEpoch == com.algorithmstudio.service.remote.ClientSessionCoordinator.getInstance().getGeneration()
                                && currentRev == dataRevision.get()) {
                            setBusy(false);
                            activeTask = null;
                        }
                    });
                    return;
                }
                Platform.runLater(() -> {
                    if (token == executionVersion.get()
                            && sessionEpoch == com.algorithmstudio.service.remote.ClientSessionCoordinator.getInstance().getGeneration()
                            && currentRev == dataRevision.get()) {
                        setBusy(false);
                        activeTask = null;
                        showAlert(Alert.AlertType.ERROR, isReset ? "Lỗi" : "Lỗi dữ liệu", ex.getMessage());
                    }
                });
            }
        });
    }

    public void setMainController(MainController controller) {
        this.mainController = controller;
    }

    public void openAdvancedInput() {
        if (AppState.getInstance().isTrial()) {
            com.algorithmstudio.util.TrialLockHelper.showTrialLoginPrompt(
                    btnAdvancedGraph != null && btnAdvancedGraph.getScene() != null ? btnAdvancedGraph.getScene().getWindow() : null);
            return;
        }
        if (mainController == null) return;
        SharedInputModalController shell = mainController.openSharedInputModal("Nhập liệu đồ thị",
                "Nạp file, nhập tay và chuẩn hóa dữ liệu trước khi phân tích.", btnAdvancedGraph);
        if (shell == null) return;
        new GraphInputModalController(shell, graphPayload, DEFAULT_PAYLOAD,
                graphAlgorithm != null ? graphAlgorithm.getValue() : "Dijkstra",
                graphMode != null ? graphMode.getValue() : "Undirected",
                sourceNode != null ? sourceNode.getText() : "A",
                destinationNode != null ? destinationNode.getText() : "L",
                this.validationService, (request, run) -> {
            cancelPendingTasks();
            long rev = dataRevision.incrementAndGet();
            graphPayload = new com.algorithmstudio.service.input.GraphInputParser().canonical(request);
            if (datasetCoordinator != null) {
                datasetCoordinator.markDirty();
            }
            if (sourceNode != null) sourceNode.setText(request.getSource());
            if (destinationNode != null) destinationNode.setText(request.getDestination());
            if (graphMode != null) graphMode.setValue(request.getMode());
            updateDataSummary();
            renderInitialTopology(graphPayload,
                    request.getAlgorithm() != null ? request.getAlgorithm() : "Dijkstra",
                    request.getMode() != null ? request.getMode() : "Undirected",
                    request.getSource() != null ? request.getSource() : "A",
                    request.getDestination() != null ? request.getDestination() : "L",
                    rev);
            if (resultCost != null) resultCost.setText("—");
            if (resultPath != null) {
                resultPath.setText(run ? "Đang phân tích…" : "Chưa phân tích");
                resultPath.setTooltip(null);
            }
            if (run) handleRun();
        });
        if (btnAdvancedGraph != null && btnAdvancedGraph.getScene() != null && btnAdvancedGraph.getScene().getRoot() != null) {
            btnAdvancedGraph.getScene().getRoot().applyCss();
            btnAdvancedGraph.getScene().getRoot().layout();
        }
    }

    private void handleOpenSimulation() {
        if (AppState.getInstance().isTrial()) {
            com.algorithmstudio.util.TrialLockHelper.showTrialLoginPrompt(
                    btnGraphSimulate != null && btnGraphSimulate.getScene() != null ? btnGraphSimulate.getScene().getWindow() : null);
            return;
        }
        if (this.busy) {
            return;
        }
        if (mainController == null) {
            return;
        }

        // Capture committed payload and currently selected parameters on FX thread into immutable snapshot strings
        String payload = this.graphPayload;
        String alg = graphAlgorithm != null ? graphAlgorithm.getValue() : null;
        String mode = graphMode != null ? graphMode.getValue() : null;
        String src = sourceNode != null ? sourceNode.getText() : null;
        String dst = destinationNode != null ? destinationNode.getText() : null;

        // Verify layout snapshot against current data revision and topology
        com.algorithmstudio.component.GraphLayoutSnapshot layoutSnapshot = getGraphLayoutSnapshot();
        if (layoutSnapshot != null) {
            try {
                var parser = new com.algorithmstudio.service.input.GraphInputParser();
                GraphRequest req = parser.parse(payload, "JSON", alg, mode, src, dst);
                if (req.getNodes() == null || !layoutSnapshot.getNodeNames().equals(new java.util.LinkedHashSet<>(req.getNodes()))) {
                    layoutSnapshot = null; // Stale topology
                }
            } catch (Exception e) {
                layoutSnapshot = null;
            }
        }
        if (layoutSnapshot == null) {
            // Attempt to ensure compatible committed topology client-side before launch
            try {
                long rev = dataRevision.get();
                renderInitialTopology(payload, alg != null ? alg : "Dijkstra", mode != null ? mode : "Undirected",
                        src != null ? src : "A", dst != null ? dst : "L", rev);
                layoutSnapshot = getGraphLayoutSnapshot();
            } catch (Exception ignored) {}
        }

        if (layoutSnapshot == null) {
            showAlert(Alert.AlertType.ERROR, "Lỗi dữ liệu", "Không thể khởi tạo bố trí đồ thị cho dữ liệu hiện tại.");
            return;
        }

        com.algorithmstudio.service.graph.GraphSimulationSnapshot snapshot =
                new com.algorithmstudio.service.graph.GraphSimulationSnapshot(payload, alg, mode, src, dst);

        GraphSimulationModalController modalCtrl = mainController.openGraphSimulationModal(btnGraphSimulate);
        if (modalCtrl != null) {
            modalCtrl.startSimulation(snapshot, layoutSnapshot);
        }
    }

    public void updateLayoutResponsiveness(double rootWidth) {
        if (toolbarContainer == null || graphCanvasToolbar == null || toolbarActionsBox == null) return;
        boolean narrow = rootWidth > 0 && rootWidth < 900;
        applyToolbarResponsiveState(narrow);
    }

    public void updateToolbarResponsiveness(double width) {
        if (toolbarContainer == null || graphCanvasToolbar == null || toolbarActionsBox == null) return;
        boolean narrow = width > 0 && width < 600;
        applyToolbarResponsiveState(narrow);
    }

    private void applyToolbarResponsiveState(boolean narrow) {
        if (narrow) {
            if (graphCanvasToolbar.getChildren().contains(toolbarActionsBox)) {
                graphCanvasToolbar.getChildren().remove(toolbarActionsBox);
                if (toolbarSpacer != null) toolbarSpacer.setVisible(false);
                toolbarActionsBox.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
                toolbarContainer.getChildren().add(toolbarActionsBox);
            }
        } else {
            if (!graphCanvasToolbar.getChildren().contains(toolbarActionsBox)) {
                toolbarContainer.getChildren().remove(toolbarActionsBox);
                if (toolbarSpacer != null) toolbarSpacer.setVisible(true);
                toolbarActionsBox.setAlignment(javafx.geometry.Pos.CENTER_RIGHT);
                graphCanvasToolbar.getChildren().add(toolbarActionsBox);
            }
        }
    }

    private void updateDataSummary() {
        if (graphPayload == null || graphPayload.isBlank()) {
            if (graphNodeCount != null) graphNodeCount.setText("—");
            if (graphEdgeCount != null) graphEdgeCount.setText("—");
            return;
        }
        try {
            var json = JsonParser.parseString(graphPayload).getAsJsonObject();
            boolean hasNodes = json.has("nodes") && json.get("nodes").isJsonArray();
            boolean hasEdges = json.has("edges") && json.get("edges").isJsonArray();
            if (hasNodes && hasEdges) {
                int nodesCount = json.getAsJsonArray("nodes").size();
                int edgesCount = json.getAsJsonArray("edges").size();
                if (graphNodeCount != null) graphNodeCount.setText(String.valueOf(nodesCount));
                if (graphEdgeCount != null) graphEdgeCount.setText(String.valueOf(edgesCount));
            } else {
                if (graphNodeCount != null) graphNodeCount.setText("—");
                if (graphEdgeCount != null) graphEdgeCount.setText("—");
            }
        } catch (Exception ignored) {
            if (graphNodeCount != null) graphNodeCount.setText("—");
            if (graphEdgeCount != null) graphEdgeCount.setText("—");
        }
    }

    public void applyResponse(GraphResponse res) {
        if (res == null) return;

        if (graphNodeCount != null) {
            graphNodeCount.setText(String.valueOf(res.getNodes() != null ? res.getNodes().size() : 0));
        }
        if (graphEdgeCount != null) {
            graphEdgeCount.setText(String.valueOf(res.getEdges() != null ? res.getEdges().size() : 0));
        }

        long cost = res.getSolveResult() != null ? res.getSolveResult().totalCost() : res.getTotalCost();
        boolean hasPath = cost >= 0 && res.getPath() != null && !res.getPath().isEmpty();

        if (hasPath) {
            String costStr = String.valueOf(cost);
            if (resultCost != null) resultCost.setText(costStr);

            String pathStr = String.join(" → ", res.getPath());
            if (resultPath != null) {
                resultPath.setText(pathStr);
                resultPath.setTooltip(new Tooltip(pathStr));
            }
        } else {
            // NO_PATH display standard
            if (resultCost != null) resultCost.setText("—");
            if (resultPath != null) {
                resultPath.setText("Không có đường đi");
                resultPath.setTooltip(new Tooltip("Không tìm thấy đường đi"));
            }
        }

        if (graphCanvas != null) {
            long rev = dataRevision.get();
            if (res.getSolveResult() != null) {
                graphCanvas.renderGraph(res.getSolveResult(), rev);
            } else {
                graphCanvas.renderGraph(res, rev);
            }
        }
    }

    private void handleExport() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Xuất ảnh đồ thị");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Ảnh PNG (*.png)", "*.png"));
        chooser.setInitialFileName("shortest-path-graph.png");
        File file = chooser.showSaveDialog(btnExportGraph.getScene().getWindow());
        if (file != null) {
            try {
                WritableImage image = graphCanvas.captureImage();
                ImageIO.write(SwingFXUtils.fromFXImage(image, null), "png", file);
                showAlert(Alert.AlertType.INFORMATION, "Thành công", "Đã lưu ảnh đồ thị vào: " + file.getAbsolutePath());
            } catch (Exception ex) {
                showAlert(Alert.AlertType.ERROR, "Lỗi xuất ảnh", "Không thể lưu file: " + ex.getMessage());
            }
        }
    }

    private boolean suppressAlertsForTesting = false;
    private String lastLoadError = null;

    public void setSuppressAlertsForTesting(boolean suppress) {
        this.suppressAlertsForTesting = suppress;
        if (datasetCoordinator != null) {
            datasetCoordinator.setSuppressAlertsForTesting(suppress);
        }
    }
    public boolean isSuppressAlertsForTesting() { return suppressAlertsForTesting; }
    public String getLastLoadError() { return lastLoadError; }

    private void showAlert(Alert.AlertType type, String title, String msg) {
        if (suppressAlertsForTesting) {
            return;
        }
        javafx.stage.Window owner = btnExportGraph != null && btnExportGraph.getScene() != null
                ? btnExportGraph.getScene().getWindow()
                : null;
        Alert alert = com.algorithmstudio.util.DialogHelper.createAlert(type, title, null, msg, owner);
        alert.showAndWait();
    }

    // Testing seams
    public boolean isBusy() {
        return busy;
    }

    public long getExecutionVersion() {
        return executionVersion.get();
    }

    public Future<?> getActiveTask() {
        return activeTask;
    }

    public void triggerRun() {
        handleRun();
    }

    public void triggerReset() {
        handleReset();
    }

    public void setAlgorithmClientForTesting(AlgorithmClient client) {
        this.algorithmClient = client != null ? client : new UnavailableAlgorithmClient();
    }

    public void setValidationServiceForTesting(GraphValidationService service) {
        this.validationService = service != null ? service : new UnavailableGraphValidationService();
    }

    public AlgorithmClient getAlgorithmClient() {
        return algorithmClient;
    }

    public Button getBtnGraphRun() {
        return btnGraphRun;
    }

    public Button getBtnGraphReset() {
        return btnGraphReset;
    }

    public Label getResultCost() {
        return resultCost;
    }

    public Label getResultPath() {
        return resultPath;
    }

    public Label getGraphCost() {
        return resultCost;
    }

    public Label getGraphNodeCount() {
        return graphNodeCount;
    }

    public Label getGraphEdgeCount() {
        return graphEdgeCount;
    }

    public GraphCanvas getGraphCanvas() {
        return graphCanvas;
    }

    public TextField getSourceNode() {
        return sourceNode;
    }

    public TextField getDestinationNode() {
        return destinationNode;
    }

    public ComboBox<String> getGraphMode() {
        return graphMode;
    }

    public ComboBox<String> getGraphAlgorithm() {
        return graphAlgorithm;
    }

    public String getGraphPayload() {
        return graphPayload;
    }

    public Button getBtnGraphSimulate() {
        return btnGraphSimulate;
    }

    public VBox getToolbarContainer() {
        return toolbarContainer;
    }

    public HBox getToolbarActionsBox() {
        return toolbarActionsBox;
    }

    public void triggerOpenSimulation() {
        handleOpenSimulation();
    }

    public String getCanonicalPayload() {
        try {
            var parser = new com.algorithmstudio.service.input.GraphInputParser();
            String alg = graphAlgorithm != null ? graphAlgorithm.getValue() : "Dijkstra";
            String mode = graphMode != null ? graphMode.getValue() : "Undirected";
            String src = sourceNode != null ? sourceNode.getText() : "A";
            String dst = destinationNode != null ? destinationNode.getText() : "L";

            GraphRequest req = parser.parse(graphPayload, "JSON", alg, mode, src, dst);
            return parser.canonical(new GraphRequest(alg, mode, src, dst, req.getNodes(), req.getEdges()));
        } catch (Exception e) {
            return graphPayload;
        }
    }

    public java.util.Map<String, Object> getConfigMetadata() {
        java.util.Map<String, Object> meta = new java.util.LinkedHashMap<>();
        meta.put("algorithm", graphAlgorithm != null ? graphAlgorithm.getValue() : "Dijkstra");
        meta.put("mode", graphMode != null ? graphMode.getValue() : "Undirected");
        meta.put("source", sourceNode != null ? sourceNode.getText() : "A");
        meta.put("destination", destinationNode != null ? destinationNode.getText() : "L");
        return meta;
    }

    public void loadDataset(com.algorithmstudio.protocol.dto.dataset.DatasetDetailDto detail) {
        final long queuedExecutionVersion = executionVersion.get();
        final long queuedSessionEpoch = com.algorithmstudio.service.remote.ClientSessionCoordinator.getInstance().getGeneration();

        if (!Platform.isFxApplicationThread()) {
            Platform.runLater(() -> {
                if (queuedExecutionVersion != executionVersion.get() ||
                    queuedSessionEpoch != com.algorithmstudio.service.remote.ClientSessionCoordinator.getInstance().getGeneration()) {
                    return; // Stale execution or session changed before execution on FX thread
                }
                loadDataset(detail);
            });
            return;
        }

        if (queuedExecutionVersion != executionVersion.get() ||
            queuedSessionEpoch != com.algorithmstudio.service.remote.ClientSessionCoordinator.getInstance().getGeneration()) {
            return; // Stale execution or session changed
        }

        if (detail == null) {
            this.lastLoadError = "Thông tin bộ dữ liệu không hợp lệ (null).";
            showAlert(Alert.AlertType.ERROR, "Lỗi nạp dữ liệu", this.lastLoadError);
            return;
        }

        if (datasetCoordinator != null && datasetCoordinator.hasUnsavedChanges()) {
            if (!suppressAlertsForTesting) {
                javafx.stage.Window owner = btnExportGraph != null && btnExportGraph.getScene() != null ? btnExportGraph.getScene().getWindow() : null;
                if (owner != null && owner.isShowing()) {
                    Alert confirm = com.algorithmstudio.util.DialogHelper.createConfirmation(
                            "Xác nhận nạp dữ liệu",
                            "Thay đổi chưa lưu",
                            "Không gian làm việc có thay đổi chưa được lưu lên máy chủ. Bạn có chắc muốn nạp bộ dữ liệu và bỏ qua thay đổi?",
                            "Tiếp tục nạp",
                            true,
                            owner
                    );
                    java.util.Optional<ButtonType> result = confirm.showAndWait();
                    if (result.isEmpty() || result.get().getButtonData() != ButtonBar.ButtonData.OK_DONE) {
                        return;
                    }
                }
            }
        }

        final String snapshotPayload = detail.getCanonicalData();
        if (snapshotPayload == null || snapshotPayload.isBlank()) {
            this.lastLoadError = "Dữ liệu cấu hình đồ thị trống hoặc không hợp lệ.";
            showAlert(Alert.AlertType.ERROR, "Lỗi nạp dữ liệu", this.lastLoadError);
            return;
        }

        final java.util.Map<String, Object> snapshotMeta = detail.getConfigMetadata() != null
                ? java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(detail.getConfigMetadata()))
                : java.util.Collections.emptyMap();

        String alg = snapshotMeta.containsKey("algorithm") && snapshotMeta.get("algorithm") != null
                ? String.valueOf(snapshotMeta.get("algorithm")).trim() : null;
        String mode = snapshotMeta.containsKey("mode") && snapshotMeta.get("mode") != null
                ? String.valueOf(snapshotMeta.get("mode")).trim() : null;
        String src = snapshotMeta.containsKey("source") && snapshotMeta.get("source") != null
                ? String.valueOf(snapshotMeta.get("source")).trim() : null;
        String dst = snapshotMeta.containsKey("destination") && snapshotMeta.get("destination") != null
                ? String.valueOf(snapshotMeta.get("destination")).trim() : null;

        try {
            var json = JsonParser.parseString(snapshotPayload).getAsJsonObject();
            if (alg == null && json.has("algorithm") && !json.get("algorithm").isJsonNull()) {
                alg = json.get("algorithm").getAsString().trim();
            }
            if (mode == null && json.has("mode") && !json.get("mode").isJsonNull()) {
                mode = json.get("mode").getAsString().trim();
            }
            if (src == null && json.has("source") && !json.get("source").isJsonNull()) {
                src = json.get("source").getAsString().trim();
            }
            if (dst == null && json.has("destination") && !json.get("destination").isJsonNull()) {
                dst = json.get("destination").getAsString().trim();
            }
        } catch (Exception ex) {
            this.lastLoadError = "Định dạng JSON của bộ dữ liệu không hợp lệ: " + ex.getMessage();
            showAlert(Alert.AlertType.ERROR, "Lỗi dữ liệu", this.lastLoadError);
            return; // Reject malformed payload, preserve previous valid state
        }

        final String finalAlg = alg != null && !alg.isBlank() ? alg : "Dijkstra";
        final String finalMode = mode != null && !mode.isBlank() ? mode : "Undirected";
        final String finalSrc = src != null && !src.isBlank() ? src : "A";
        final String finalDst = dst != null && !dst.isBlank() ? dst : "L";

        // Validate and parse the payload BEFORE modifying any controller state!
        final GraphRequest parsedReq;
        try {
            var parser = new com.algorithmstudio.service.input.GraphInputParser();
            parsedReq = parser.parse(snapshotPayload, "JSON", finalAlg, finalMode, finalSrc, finalDst);
        } catch (Exception ex) {
            this.lastLoadError = "Không thể phân tích dữ liệu đồ thị: " + ex.getMessage();
            showAlert(Alert.AlertType.ERROR, "Lỗi dữ liệu", this.lastLoadError);
            return; // Reject malformed payload, preserve previous valid state
        }

        this.lastLoadError = null;
        cancelPendingTasks();
        programmaticUpdate = true;
        try {
            long rev = dataRevision.incrementAndGet();
            this.graphPayload = snapshotPayload;
            if (graphAlgorithm != null) graphAlgorithm.setValue(finalAlg);
            if (graphMode != null) graphMode.setValue(finalMode);
            if (sourceNode != null) sourceNode.setText(finalSrc);
            if (destinationNode != null) destinationNode.setText(finalDst);
            updateDataSummary();

            if (graphCanvas != null) {
                java.util.List<String> nodes = parsedReq.getNodes();
                java.util.List<com.algorithmstudio.service.graph.GraphEdge> edges = new java.util.ArrayList<>();
                if (parsedReq.getEdges() != null) {
                    int eId = 1;
                    for (Object[] e : parsedReq.getEdges()) {
                        if (e != null && e.length >= 3) {
                            String u = String.valueOf(e[0]);
                            String v = String.valueOf(e[1]);
                            int w = e[2] instanceof Number n ? n.intValue() : Integer.parseInt(String.valueOf(e[2]));
                            edges.add(new com.algorithmstudio.service.graph.GraphEdge(eId++, u, v, w));
                        }
                    }
                }
                var unloadedResult = new com.algorithmstudio.service.graph.GraphSolveResult(
                        com.algorithmstudio.service.graph.GraphSolveStatus.NO_PATH,
                        finalAlg, finalMode, finalSrc, finalDst,
                        nodes, edges,
                        java.util.Collections.emptyList(), java.util.Collections.emptyList(),
                        -1L, -1L, "Đã nạp bộ dữ liệu"
                );
                graphCanvas.renderGraph(unloadedResult, rev);
            }
            if (graphNodeCount != null) graphNodeCount.setText(String.valueOf(parsedReq.getNodes().size()));
            if (graphEdgeCount != null) graphEdgeCount.setText(String.valueOf(parsedReq.getEdges().size()));
            if (resultCost != null) resultCost.setText("—");
            if (resultPath != null) {
                resultPath.setText("Chưa phân tích");
                resultPath.setTooltip(null);
            }
        } finally {
            programmaticUpdate = false;
        }

        if (datasetCoordinator != null) {
            datasetCoordinator.bindDataset(detail);
        }
    }

    public void setSelectedAlgorithm(String alg) {
        if (alg == null || graphAlgorithm == null) return;
        for (String item : graphAlgorithm.getItems()) {
            if (item.equalsIgnoreCase(alg.trim())) {
                graphAlgorithm.setValue(item);
                return;
            }
        }
    }

    public String getSelectedAlgorithm() {
        return graphAlgorithm != null ? graphAlgorithm.getValue() : "Dijkstra";
    }

    public void dispose() {
        this.disposed = true;
        if (collapseHelper != null) {
            collapseHelper.dispose();
            collapseHelper = null;
        }
        com.algorithmstudio.service.remote.ClientSessionCoordinator.getInstance().removeSessionStateListener(sessionListener);
        AppState.getInstance().removeUserListener(userListener);
        cancelPendingTasks();
        AppState.getInstance().removeNavigationListener(navListener);
        if (graphCanvas != null) {
            graphCanvas.dispose();
        }
        if (datasetCoordinator != null) {
            datasetCoordinator.dispose();
        }
        executor.shutdownNow();
    }

    public com.algorithmstudio.service.remote.WorkspaceDatasetCoordinator getDatasetCoordinator() {
        return datasetCoordinator;
    }

    public void setDatasetClient(RemoteDatasetClient client) {
        this.datasetClient = client;
        if (datasetCoordinator != null) {
            datasetCoordinator.setDatasetClient(client);
        }
    }

    public boolean isSaving() {
        return datasetCoordinator != null && datasetCoordinator.isSaving();
    }

    public java.util.concurrent.CompletableFuture<com.algorithmstudio.protocol.dto.dataset.DatasetDetailDto> getInFlightSaveFuture() {
        return datasetCoordinator != null ? datasetCoordinator.getInFlightSaveFuture() : null;
    }

    private void updateDatasetSyncUi(com.algorithmstudio.service.remote.WorkspaceDatasetCoordinator coordinator) {
        if (datasetSyncBox == null) return;
        if (!coordinator.hasActiveDataset()) {
            datasetSyncBox.setVisible(false);
            datasetSyncBox.setManaged(false);
            return;
        }

        datasetSyncBox.setVisible(true);
        datasetSyncBox.setManaged(true);

        com.algorithmstudio.service.remote.WorkspaceDatasetCoordinator.SaveStatus status = coordinator.getStatus();
        String msg = coordinator.getStatusMessage();

        if (lblDatasetSyncStatus != null) {
            lblDatasetSyncStatus.setText(msg);
            lblDatasetSyncStatus.setMaxWidth(220);
            lblDatasetSyncStatus.getStyleClass().removeAll("badge-info", "badge-success", "badge-danger", "badge-warning", "badge-neutral", "badge");
            lblDatasetSyncStatus.getStyleClass().add("badge");
            switch (status) {
                case SAVING -> lblDatasetSyncStatus.getStyleClass().add("badge-info");
                case SAVED -> lblDatasetSyncStatus.getStyleClass().add("badge-success");
                case FAILED -> lblDatasetSyncStatus.getStyleClass().add("badge-danger");
                case CONFLICT -> lblDatasetSyncStatus.getStyleClass().add("badge-warning");
                case IDLE -> lblDatasetSyncStatus.getStyleClass().add("badge-neutral");
            }
            String tipText = (coordinator.getLastErrorMessage() != null && !coordinator.getLastErrorMessage().isBlank())
                    ? coordinator.getLastErrorMessage()
                    : msg;
            Tooltip tt = new Tooltip(tipText);
            tt.setWrapText(true);
            tt.setMaxWidth(350);
            lblDatasetSyncStatus.setTooltip(tt);
        }

        if (btnDatasetRetry != null) {
            boolean showRetry = (status == com.algorithmstudio.service.remote.WorkspaceDatasetCoordinator.SaveStatus.FAILED);
            btnDatasetRetry.setVisible(showRetry);
            btnDatasetRetry.setManaged(showRetry);
            btnDatasetRetry.setText(coordinator.canResumeSaving() ? "Thử lại" : "Đăng nhập để lưu");
        }

        if (btnDatasetSaveCopy != null) {
            boolean showSaveCopy = coordinator.canSaveCopy();
            btnDatasetSaveCopy.setVisible(showSaveCopy);
            btnDatasetSaveCopy.setManaged(showSaveCopy);
        }
    }

    private void handleSaveAsCopy() {
        javafx.stage.Window window = btnExportGraph != null && btnExportGraph.getScene() != null ? btnExportGraph.getScene().getWindow() : null;
        datasetCoordinator.showSaveAsCopyDialog(window, getCanonicalPayload(), getConfigMetadata(), () -> {
            // Successfully created and bound copy
        });
    }

    public boolean isExecutorShutdown() {
        return executor.isShutdown();
    }

    public StackPane getWrapperAdvancedGraph() {
        return wrapperAdvancedGraph;
    }

    public StackPane getWrapperGraphSimulate() {
        return wrapperGraphSimulate;
    }

    public Button getBtnAdvancedGraph() {
        return btnAdvancedGraph;
    }

    public Button getBtnExportGraph() {
        return btnExportGraph;
    }

    private void renderInitialTopology(String payload, String alg, String mode, String src, String dst, long rev) {
        if (graphCanvas == null || payload == null || payload.isBlank()) return;
        try {
            var parser = new com.algorithmstudio.service.input.GraphInputParser();
            GraphRequest req = parser.parse(payload, "JSON", alg, mode, src, dst);
            java.util.List<String> nodes = req.getNodes() != null ? req.getNodes() : java.util.Collections.emptyList();
            java.util.List<com.algorithmstudio.service.graph.GraphEdge> edges = new java.util.ArrayList<>();
            if (req.getEdges() != null) {
                int eId = 1;
                for (Object[] e : req.getEdges()) {
                    if (e != null && e.length >= 3) {
                        String u = String.valueOf(e[0]);
                        String v = String.valueOf(e[1]);
                        int w = e[2] instanceof Number n ? n.intValue() : Integer.parseInt(String.valueOf(e[2]));
                        edges.add(new com.algorithmstudio.service.graph.GraphEdge(eId++, u, v, w));
                    }
                }
            }
            var initialResult = new com.algorithmstudio.service.graph.GraphSolveResult(
                    com.algorithmstudio.service.graph.GraphSolveStatus.NO_PATH,
                    alg, mode, src, dst,
                    nodes, edges,
                    java.util.Collections.emptyList(), java.util.Collections.emptyList(),
                    -1L, 0L, "Khởi tạo dữ liệu"
            );
            graphCanvas.renderGraph(initialResult, rev);
        } catch (Exception ex) {
            if (graphCanvas != null) {
                graphCanvas.clear();
            }
            if (graphNodeCount != null) graphNodeCount.setText("—");
            if (graphEdgeCount != null) graphEdgeCount.setText("—");
            if (resultCost != null) resultCost.setText("—");
            if (resultPath != null) {
                resultPath.setText("Lỗi dữ liệu");
                resultPath.setTooltip(null);
            }
        }
    }

    public long getDataRevision() {
        return dataRevision.get();
    }

    public com.algorithmstudio.component.GraphLayoutSnapshot getGraphLayoutSnapshot() {
        if (graphCanvas == null) {
            return null;
        }
        com.algorithmstudio.component.GraphLayoutSnapshot snap = graphCanvas.getLayoutSnapshot();
        if (snap == null || snap.getRevision() != dataRevision.get()) {
            return null;
        }
        return snap;
    }

    public void setGraphCanvasForTesting(GraphCanvas canvas) {
        this.graphCanvas = canvas;
    }

    public InspectorCollapseHelper getCollapseHelper() {
        return collapseHelper;
    }
}
