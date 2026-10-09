package com.algorithmstudio.controller;

import com.algorithmstudio.component.GraphCanvas;
import com.algorithmstudio.model.GraphRequest;
import com.algorithmstudio.model.GraphResponse;
import com.algorithmstudio.service.AlgorithmClient;
import com.algorithmstudio.service.UnavailableAlgorithmClient;
import com.algorithmstudio.service.input.GraphValidationService;
import com.algorithmstudio.service.input.UnavailableGraphValidationService;
import com.algorithmstudio.util.AppState;
import com.algorithmstudio.util.IconHelper;
import com.google.gson.JsonParser;
import javafx.application.Platform;
import javafx.embed.swing.SwingFXUtils;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.control.*;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.stage.FileChooser;

import javax.imageio.ImageIO;
import java.io.File;
import java.net.URL;
import java.util.ResourceBundle;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicLong;

public class GraphController implements Initializable {

    @FXML private Label graphNodeCount;
    @FXML private Label graphEdgeCount;
    @FXML private Label graphCost;

    @FXML private StackPane iconRequestCard;

    @FXML private TextField sourceNode;
    @FXML private TextField destinationNode;
    @FXML private ComboBox<String> graphAlgorithm;
    @FXML private ComboBox<String> graphMode;
    @FXML private Label graphDataSummary;
    @FXML private Button btnAdvancedGraph;
    private String graphPayload = DEFAULT_PAYLOAD;
    private MainController mainController;

    @FXML private Button btnGraphReset;
    @FXML private Button btnGraphRun;

    @FXML private StackPane iconVisualCard;
    @FXML private HBox badgeServerResult;
    @FXML private Button btnExportGraph;
    @FXML private Button btnGraphSimulate;

    @FXML private StackPane graphCanvasContainer;

    @FXML private Label resultAlgorithm;
    @FXML private Label resultSource;
    @FXML private Label resultDestination;
    @FXML private Label resultCost;
    @FXML private Label resultPath;

    @FXML private HBox legendSwatchDefault;
    @FXML private HBox legendSwatchPath;
    @FXML private HBox noticeBox;

    private GraphCanvas graphCanvas;
    private AlgorithmClient algorithmClient = com.algorithmstudio.service.remote.RemoteAlgorithmClient.getInstance();
    private GraphValidationService validationService = com.algorithmstudio.service.remote.RemoteGraphValidationService.getInstance();

    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "graph-controller-worker");
        t.setDaemon(true);
        return t;
    });
    private Future<?> activeTask = null;
    private final AtomicLong executionVersion = new AtomicLong(0);
    private boolean busy = false;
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
        // Embed canvas into container
        if (graphCanvasContainer != null) {
            graphCanvas = new GraphCanvas();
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
        if (badgeServerResult != null && badgeServerResult.getChildren().size() <= 1) {
            badgeServerResult.getChildren().add(0, IconHelper.createIcon("check-circle-2", 12, "icon-success"));
        }
        if (btnExportGraph != null) {
            btnExportGraph.setGraphic(IconHelper.createIcon("download", 14, "icon"));
        }
        if (btnGraphSimulate != null) {
            btnGraphSimulate.setGraphic(IconHelper.createIcon("play", 14, "icon"));
            btnGraphSimulate.setOnAction(e -> handleOpenSimulation());
        }

        if (noticeBox != null && noticeBox.getChildren().size() <= 1) {
            noticeBox.getChildren().add(0, IconHelper.createIcon("info", 16, "icon-warning"));
        }

        // Setup handlers
        if (btnGraphReset != null) {
            btnGraphReset.setOnAction(e -> handleReset());
        }
        if (btnGraphRun != null) {
            btnGraphRun.setOnAction(e -> handleRun());
        }
        if (btnExportGraph != null) {
            btnExportGraph.setOnAction(e -> handleExport());
        }
        if (btnAdvancedGraph != null) {
            btnAdvancedGraph.setOnAction(e -> openAdvancedInput());
        }

        // Invalidate execution version and cancel background task on navigation away
        AppState.getInstance().addNavigationListener(navListener);

        // Initial default state rendering (genuine background execution)
        handleReset();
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
            btnGraphSimulate.setDisable(busy);
        }
    }

    private final java.util.function.Consumer<com.algorithmstudio.service.remote.ClientSessionCoordinator.SessionState> sessionListener = state -> {
        if (state != com.algorithmstudio.service.remote.ClientSessionCoordinator.SessionState.AUTHENTICATED) {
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
        if (Platform.isFxApplicationThread()) {
            setBusy(false);
        } else {
            Platform.runLater(() -> setBusy(false));
        }
    }

    private void handleReset() {
        cancelPendingTasks();
        graphPayload = DEFAULT_PAYLOAD;
        updateDataSummary();
        if (sourceNode != null) sourceNode.setText("A");
        if (destinationNode != null) destinationNode.setText("L");
        if (graphAlgorithm != null) graphAlgorithm.setValue("Dijkstra");
        if (graphMode != null) graphMode.setValue("Undirected");

        executeCalculationAsync(true);
    }

    private void handleRun() {
        if (this.busy) {
            return;
        }
        executeCalculationAsync(false);
    }

    private void executeCalculationAsync(boolean isReset) {
        if (activeTask != null && !activeTask.isDone()) {
            activeTask.cancel(true);
            activeTask = null;
        }

        long token = executionVersion.incrementAndGet();
        final long sessionEpoch = com.algorithmstudio.service.remote.ClientSessionCoordinator.getInstance().getGeneration();
        setBusy(true);

        String payload = this.graphPayload;
        String alg = graphAlgorithm != null ? graphAlgorithm.getValue() : "Dijkstra";
        String mode = graphMode != null ? graphMode.getValue() : "Undirected";
        String src = sourceNode != null ? sourceNode.getText() : "A";
        String dst = destinationNode != null ? destinationNode.getText() : "L";

        this.activeTask = executor.submit(() -> {
            try {
                if (token != executionVersion.get() || Thread.currentThread().isInterrupted()) {
                    return;
                }

                var parser = new com.algorithmstudio.service.input.GraphInputParser();
                GraphRequest req = parser.parse(payload, "JSON", alg, mode, src, dst);

                var errors = validationService.validate(req).stream()
                        .filter(d -> d.severity() != com.algorithmstudio.service.input.InputDiagnostic.Severity.WARNING)
                        .toList();
                if (!errors.isEmpty()) {
                    throw new IllegalArgumentException(errors.get(0).display());
                }

                if (token != executionVersion.get() || Thread.currentThread().isInterrupted()) {
                    return;
                }

                GraphResponse res = algorithmClient.solveShortestPath(req);

                Platform.runLater(() -> {
                    if (token == executionVersion.get() && sessionEpoch == com.algorithmstudio.service.remote.ClientSessionCoordinator.getInstance().getGeneration()) {
                        try {
                            applyResponse(res);
                        } finally {
                            setBusy(false);
                            activeTask = null;
                        }
                    }
                });
            } catch (java.util.concurrent.CancellationException | InterruptedException ex) {
                Platform.runLater(() -> {
                    if (token == executionVersion.get() && sessionEpoch == com.algorithmstudio.service.remote.ClientSessionCoordinator.getInstance().getGeneration()) {
                        setBusy(false);
                        activeTask = null;
                    }
                });
            } catch (Exception ex) {
                if (ex.getCause() instanceof java.util.concurrent.CancellationException
                        || ex.getCause() instanceof InterruptedException) {
                    Platform.runLater(() -> {
                        if (token == executionVersion.get() && sessionEpoch == com.algorithmstudio.service.remote.ClientSessionCoordinator.getInstance().getGeneration()) {
                            setBusy(false);
                            activeTask = null;
                        }
                    });
                    return;
                }
                Platform.runLater(() -> {
                    if (token == executionVersion.get() && sessionEpoch == com.algorithmstudio.service.remote.ClientSessionCoordinator.getInstance().getGeneration()) {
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
            graphPayload = new com.algorithmstudio.service.input.GraphInputParser().canonical(request);
            if (sourceNode != null) sourceNode.setText(request.getSource());
            if (destinationNode != null) destinationNode.setText(request.getDestination());
            if (graphMode != null) graphMode.setValue(request.getMode());
            updateDataSummary();
            if (run) handleRun();
        });
        if (btnAdvancedGraph != null && btnAdvancedGraph.getScene() != null && btnAdvancedGraph.getScene().getRoot() != null) {
            btnAdvancedGraph.getScene().getRoot().applyCss();
            btnAdvancedGraph.getScene().getRoot().layout();
        }
    }

    private void handleOpenSimulation() {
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

        com.algorithmstudio.service.graph.GraphSimulationSnapshot snapshot =
                new com.algorithmstudio.service.graph.GraphSimulationSnapshot(payload, alg, mode, src, dst);

        GraphSimulationModalController modalCtrl = mainController.openGraphSimulationModal(btnGraphSimulate);
        if (modalCtrl != null) {
            modalCtrl.startSimulation(snapshot);
        }
    }

    private void updateDataSummary() {
        try {
            var json = JsonParser.parseString(graphPayload).getAsJsonObject();
            int nodesCount = json.has("nodes") && json.get("nodes").isJsonArray() ? json.getAsJsonArray("nodes").size() : 0;
            int edgesCount = json.has("edges") && json.get("edges").isJsonArray() ? json.getAsJsonArray("edges").size() : 0;
            if (graphDataSummary != null) {
                graphDataSummary.setText(nodesCount + " đỉnh • " + edgesCount + " cạnh • JSON");
            }
        } catch (Exception ignored) {
        }
    }

    private void applyResponse(GraphResponse res) {
        if (res == null) return;

        if (graphNodeCount != null) {
            graphNodeCount.setText(String.valueOf(res.getNodes() != null ? res.getNodes().size() : 0));
        }
        if (graphEdgeCount != null) {
            graphEdgeCount.setText(String.valueOf(res.getEdges() != null ? res.getEdges().size() : 0));
        }

        if (resultAlgorithm != null) {
            resultAlgorithm.setText(res.getAlgorithm());
        }
        if (resultSource != null) {
            resultSource.setText(res.getSource());
        }
        if (resultDestination != null) {
            resultDestination.setText(res.getDestination());
        }

        long cost = res.getSolveResult() != null ? res.getSolveResult().totalCost() : res.getTotalCost();
        boolean hasPath = cost >= 0 && res.getPath() != null && !res.getPath().isEmpty();

        if (hasPath) {
            String costStr = String.valueOf(cost);
            if (graphCost != null) graphCost.setText(costStr);
            if (resultCost != null) resultCost.setText(costStr);

            String pathStr = String.join(" → ", res.getPath());
            if (resultPath != null) resultPath.setText(pathStr);
        } else {
            // NO_PATH display standard
            if (graphCost != null) graphCost.setText("—");
            if (resultCost != null) resultCost.setText("—");
            if (resultPath != null) resultPath.setText("Không có đường đi");
        }

        if (graphCanvas != null) {
            if (res.getSolveResult() != null) {
                graphCanvas.renderGraph(res.getSolveResult());
            } else {
                graphCanvas.renderGraph(res);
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

    private void showAlert(Alert.AlertType type, String title, String msg) {
        Alert alert = new Alert(type);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(msg);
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
        return graphCost;
    }

    public GraphCanvas getGraphCanvas() {
        return graphCanvas;
    }

    public String getGraphPayload() {
        return graphPayload;
    }

    public Button getBtnGraphSimulate() {
        return btnGraphSimulate;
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
        if (detail == null) return;
        cancelPendingTasks();

        final String snapshotPayload = detail.getCanonicalData();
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

        if (snapshotPayload != null) {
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
            } catch (Exception ignored) {}
        }

        final String finalAlg = alg != null && !alg.isBlank() ? alg : "Dijkstra";
        final String finalMode = mode != null && !mode.isBlank() ? mode : "Undirected";
        final String finalSrc = src != null && !src.isBlank() ? src : "A";
        final String finalDst = dst != null && !dst.isBlank() ? dst : "L";

        final long loadVersion = executionVersion.get();
        final long sessionEpoch = com.algorithmstudio.service.remote.ClientSessionCoordinator.getInstance().getGeneration();

        Runnable applyDataset = () -> {
            if (loadVersion != executionVersion.get() ||
                sessionEpoch != com.algorithmstudio.service.remote.ClientSessionCoordinator.getInstance().getGeneration()) {
                return; // Guard against stale load or session invalidation
            }

            this.graphPayload = snapshotPayload;
            if (graphAlgorithm != null) graphAlgorithm.setValue(finalAlg);
            if (graphMode != null) graphMode.setValue(finalMode);
            if (sourceNode != null) sourceNode.setText(finalSrc);
            if (destinationNode != null) destinationNode.setText(finalDst);
            updateDataSummary();

            try {
                var parser = new com.algorithmstudio.service.input.GraphInputParser();
                GraphRequest req = parser.parse(snapshotPayload, "JSON", finalAlg, finalMode, finalSrc, finalDst);
                if (graphCanvas != null) {
                    java.util.List<String> nodes = req.getNodes();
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
                    var unloadedResult = new com.algorithmstudio.service.graph.GraphSolveResult(
                            com.algorithmstudio.service.graph.GraphSolveStatus.NO_PATH,
                            finalAlg, finalMode, finalSrc, finalDst,
                            nodes, edges,
                            java.util.Collections.emptyList(), java.util.Collections.emptyList(),
                            -1L, -1L, "Đã nạp bộ dữ liệu"
                    );
                    graphCanvas.renderGraph(unloadedResult);
                }
                if (graphNodeCount != null) graphNodeCount.setText(String.valueOf(req.getNodes().size()));
                if (graphEdgeCount != null) graphEdgeCount.setText(String.valueOf(req.getEdges().size()));
                if (graphCost != null) graphCost.setText("—");
                if (resultCost != null) resultCost.setText("—");
                if (resultPath != null) resultPath.setText("Chưa phân tích");
                if (resultAlgorithm != null) resultAlgorithm.setText(finalAlg);
                if (resultSource != null) resultSource.setText(finalSrc);
                if (resultDestination != null) resultDestination.setText(finalDst);
            } catch (Exception ignored) {}
        };
        if (Platform.isFxApplicationThread()) applyDataset.run();
        else Platform.runLater(applyDataset);
    }

    public void dispose() {
        com.algorithmstudio.service.remote.ClientSessionCoordinator.getInstance().removeSessionStateListener(sessionListener);
        cancelPendingTasks();
        AppState.getInstance().removeNavigationListener(navListener);
        executor.shutdownNow();
    }
}
