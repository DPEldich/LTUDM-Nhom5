package com.algorithmstudio.controller;

import com.algorithmstudio.component.GraphCanvas;
import com.algorithmstudio.model.GraphRequest;
import com.algorithmstudio.model.GraphResponse;
import com.algorithmstudio.service.AlgorithmClient;
import com.algorithmstudio.service.DemoAlgorithmAdapter;
import com.algorithmstudio.util.IconHelper;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import javafx.application.Platform;
import javafx.embed.swing.SwingFXUtils;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.control.*;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;

import javax.imageio.ImageIO;
import java.io.File;
import java.io.IOException;
import java.net.URL;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.ResourceBundle;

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
    private final AlgorithmClient algorithmClient = new DemoAlgorithmAdapter();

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

        btnAdvancedGraph.setOnAction(e -> openAdvancedInput());
        // Initial default state rendering
        handleReset();
    }

    private void handleReset() {
        graphPayload = DEFAULT_PAYLOAD;
        updateDataSummary();
        sourceNode.setText("A");
        destinationNode.setText("L");
        graphAlgorithm.setValue("Dijkstra");
        graphMode.setValue("Undirected");

        try {
            GraphRequest req = parsePayload();
            GraphResponse res = algorithmClient.solveShortestPath(req);
            applyResponse(res);
        } catch (Exception ex) {
            showAlert(Alert.AlertType.ERROR, "Lỗi", ex.getMessage());
        }
    }

    private void handleRun() {
        btnGraphRun.setDisable(true);
        btnGraphRun.setText("Đang xử lý…");

        Platform.runLater(() -> {
            try {
                GraphRequest req = parsePayload();
                GraphResponse res = algorithmClient.solveShortestPath(req);
                applyResponse(res);
            } catch (Exception ex) {
                showAlert(Alert.AlertType.ERROR, "Lỗi dữ liệu", ex.getMessage());
            } finally {
                btnGraphRun.setDisable(false);
                btnGraphRun.setText("Phân tích");
                btnGraphRun.setGraphic(IconHelper.createIcon("send", 14, "icon-white"));
            }
        });
    }

    public void setMainController(MainController controller) { this.mainController = controller; }

    public void openAdvancedInput() {
        if (mainController == null) return;
        SharedInputModalController shell = mainController.openSharedInputModal("Nhập liệu đồ thị",
                "Nạp file, nhập tay và chuẩn hóa dữ liệu trước khi phân tích.", btnAdvancedGraph);
        if (shell == null) return;
        new GraphInputModalController(shell, graphPayload, DEFAULT_PAYLOAD, graphAlgorithm.getValue(),
                graphMode.getValue(), sourceNode.getText(), destinationNode.getText(), (request, run) -> {
            graphPayload = new com.algorithmstudio.service.input.GraphInputParser().canonical(request);
            sourceNode.setText(request.getSource()); destinationNode.setText(request.getDestination());
            graphMode.setValue(request.getMode()); updateDataSummary();
            if (run) handleRun();
        });
    }

    private void updateDataSummary() {
        var json = JsonParser.parseString(graphPayload).getAsJsonObject();
        graphDataSummary.setText(json.getAsJsonArray("nodes").size() + " đỉnh • " + json.getAsJsonArray("edges").size() + " cạnh • JSON");
    }

    private GraphRequest parsePayload() throws Exception {
        var request = new com.algorithmstudio.service.input.GraphInputParser().parse(graphPayload, "JSON",
                graphAlgorithm.getValue(), graphMode.getValue(), sourceNode.getText(), destinationNode.getText());
        var errors = new com.algorithmstudio.service.input.GraphInputValidator().validate(request).stream()
                .filter(d -> d.severity() != com.algorithmstudio.service.input.InputDiagnostic.Severity.WARNING).toList();
        if (!errors.isEmpty()) throw new IllegalArgumentException(errors.get(0).display());
        return request;
    }
    private void applyResponse(GraphResponse res) {
        graphNodeCount.setText(String.valueOf(res.getNodes().size()));
        graphEdgeCount.setText(String.valueOf(res.getEdges().size()));
        graphCost.setText(String.valueOf(res.getTotalCost()));

        resultAlgorithm.setText(res.getAlgorithm());
        resultSource.setText(res.getSource());
        resultDestination.setText(res.getDestination());
        resultCost.setText(String.valueOf(res.getTotalCost()));

        String pathStr = String.join(" → ", res.getPath());
        resultPath.setText(pathStr);

        graphCanvas.renderGraph(res);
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
}
