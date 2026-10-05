package com.algorithmstudio.controller;

import com.algorithmstudio.component.GanttChartPane;
import com.algorithmstudio.model.CpuRequest;
import com.algorithmstudio.model.CpuResponse;
import com.algorithmstudio.model.ProcessMetric;
import com.algorithmstudio.model.ProcessTask;
import com.algorithmstudio.service.AlgorithmClient;
import com.algorithmstudio.service.DemoAlgorithmAdapter;
import com.algorithmstudio.util.IconHelper;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.control.*;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.layout.StackPane;
import javafx.stage.FileChooser;

import java.io.File;
import java.io.IOException;
import java.net.URL;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.ResourceBundle;

public class CpuController implements Initializable {

    @FXML private Label cpuProcessCount;
    @FXML private Label cpuQuantumMetric;
    @FXML private Label avgWaitMetric;

    @FXML private StackPane iconScheduleCard;
    @FXML private ToggleGroup algToggleGroup;
    @FXML private ToggleButton btnAlgFcfs;
    @FXML private ToggleButton btnAlgSjf;
    @FXML private ToggleButton btnAlgPriority;
    @FXML private ToggleButton btnAlgRr;

    @FXML private TextField txtQuantum;
    @FXML private ComboBox<String> cmbPriorityMode;
    @FXML private Label cpuDataSummary;
    @FXML private Button btnAdvancedCpu;
    private String cpuPayload = DEFAULT_PAYLOAD;
    private MainController mainController;

    @FXML private Button btnCpuReset;
    @FXML private Button btnCpuRun;

    @FXML private StackPane iconGanttCard;
    @FXML private Label badgeCpuAlg;
    @FXML private StackPane ganttContainer;

    @FXML private Label valAvgWait;
    @FXML private Label valAvgCompletion;
    @FXML private Label valThroughput;
    @FXML private Label valMakespan;

    @FXML private StackPane iconTableCard;
    @FXML private Button btnExportCpu;

    @FXML private TableView<ProcessMetric> tableCpu;
    @FXML private TableColumn<ProcessMetric, String> colProcess;
    @FXML private TableColumn<ProcessMetric, Integer> colArrival;
    @FXML private TableColumn<ProcessMetric, Integer> colBurst;
    @FXML private TableColumn<ProcessMetric, Integer> colPriority;
    @FXML private TableColumn<ProcessMetric, Integer> colCompletion;
    @FXML private TableColumn<ProcessMetric, Integer> colWaiting;

    private GanttChartPane ganttChartPane;
    private final AlgorithmClient algorithmClient = new DemoAlgorithmAdapter();
    private final ObservableList<ProcessMetric> tableData = FXCollections.observableArrayList();
    private CpuResponse currentResponse;

    private static final String DEFAULT_PAYLOAD = """
            [
              {"name":"P1","arrival":0,"burst":5,"priority":2},
              {"name":"P2","arrival":1,"burst":3,"priority":1},
              {"name":"P3","arrival":2,"burst":6,"priority":4},
              {"name":"P4","arrival":3,"burst":2,"priority":3},
              {"name":"P5","arrival":5,"burst":4,"priority":2},
              {"name":"P6","arrival":6,"burst":5,"priority":1}
            ]""";

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        // Gantt Chart Component
        ganttChartPane = new GanttChartPane();
        ganttContainer.getChildren().add(ganttChartPane);

        // Priority Mode Combobox
        cmbPriorityMode.getItems().addAll("Lower number = higher priority", "Higher number = higher priority");
        cmbPriorityMode.setValue("Lower number = higher priority");

        // TableView Columns
        colProcess.setCellValueFactory(new PropertyValueFactory<>("processName"));
        colArrival.setCellValueFactory(new PropertyValueFactory<>("arrival"));
        colBurst.setCellValueFactory(new PropertyValueFactory<>("burst"));
        colPriority.setCellValueFactory(new PropertyValueFactory<>("priority"));
        colCompletion.setCellValueFactory(new PropertyValueFactory<>("completion"));
        colWaiting.setCellValueFactory(new PropertyValueFactory<>("waiting"));
        
        // Alignment: Process left-aligned, numeric columns right-aligned
        colProcess.setStyle("-fx-alignment: CENTER-LEFT;");
        colArrival.setStyle("-fx-alignment: CENTER-RIGHT;");
        colBurst.setStyle("-fx-alignment: CENTER-RIGHT;");
        colPriority.setStyle("-fx-alignment: CENTER-RIGHT;");
        colCompletion.setStyle("-fx-alignment: CENTER-RIGHT;");
        colWaiting.setStyle("-fx-alignment: CENTER-RIGHT;");
        
        tableCpu.setItems(tableData);

        // Dynamic control relevance for Quantum and Priority
        if (txtQuantum != null && btnAlgRr != null) {
            txtQuantum.disableProperty().bind(btnAlgRr.selectedProperty().not());
        }
        if (cmbPriorityMode != null && btnAlgPriority != null) {
            cmbPriorityMode.disableProperty().bind(btnAlgPriority.selectedProperty().not());
        }

        // Icons
        if (iconScheduleCard != null) {
            iconScheduleCard.getChildren().setAll(IconHelper.createIcon("sliders-horizontal", 16, "icon-subtle"));
        }
        if (iconGanttCard != null) {
            iconGanttCard.getChildren().setAll(IconHelper.createIcon("bar-chart-3", 16, "icon-subtle"));
        }
        if (iconTableCard != null) {
            iconTableCard.getChildren().setAll(IconHelper.createIcon("table-2", 16, "icon-subtle"));
        }

        if (btnCpuReset != null) {
            btnCpuReset.setGraphic(IconHelper.createIcon("rotate-ccw", 14, "icon-subtle"));
        }
        if (btnCpuRun != null) {
            btnCpuRun.setGraphic(IconHelper.createIcon("play", 14, "icon-white"));
            btnCpuRun.setText("Chạy lập lịch");
        }
        if (btnExportCpu != null) {
            btnExportCpu.setGraphic(IconHelper.createIcon("download", 14, "icon-subtle"));
        }

        // Setup actions
        btnCpuReset.setOnAction(e -> handleReset());
        btnCpuRun.setOnAction(e -> handleRun());
        btnExportCpu.setOnAction(e -> handleExportCsv());

        btnAdvancedCpu.setOnAction(e -> openAdvancedInput());
        // Default run
        handleReset();
    }

    private String getSelectedAlgorithm() {
        if (btnAlgFcfs.isSelected()) return "FCFS";
        if (btnAlgSjf.isSelected()) return "SJF";
        if (btnAlgPriority.isSelected()) return "Priority";
        return "RR";
    }

    private void setSelectedAlgorithm(String alg) {
        btnAlgFcfs.setSelected("FCFS".equalsIgnoreCase(alg));
        btnAlgSjf.setSelected("SJF".equalsIgnoreCase(alg));
        btnAlgPriority.setSelected("Priority".equalsIgnoreCase(alg));
        btnAlgRr.setSelected("RR".equalsIgnoreCase(alg) || "Round Robin".equalsIgnoreCase(alg));
    }

    private void handleReset() {
        cpuPayload = DEFAULT_PAYLOAD;
        updateDataSummary();
        txtQuantum.setText("3");
        setSelectedAlgorithm("RR");
        cmbPriorityMode.setValue("Lower number = higher priority");

        try {
            CpuRequest req = parsePayload();
            CpuResponse res = algorithmClient.scheduleCpu(req);
            applyResponse(res);
        } catch (Exception ex) {
            showAlert(Alert.AlertType.ERROR, "Lỗi", ex.getMessage());
        }
    }

    private void handleRun() {
        btnCpuRun.setDisable(true);
        btnCpuRun.setText("Đang xử lý…");

        Platform.runLater(() -> {
            try {
                CpuRequest req = parsePayload();
                CpuResponse res = algorithmClient.scheduleCpu(req);
                applyResponse(res);
            } catch (Exception ex) {
                showAlert(Alert.AlertType.ERROR, "Lỗi dữ liệu", ex.getMessage());
            } finally {
                btnCpuRun.setDisable(false);
                btnCpuRun.setText("Chạy lập lịch");
                btnCpuRun.setGraphic(IconHelper.createIcon("play", 14, "icon-white"));
            }
        });
    }

    public void setMainController(MainController controller) { this.mainController = controller; }

    public void openAdvancedInput() {
        if (mainController == null) return;
        SharedInputModalController shell = mainController.openSharedInputModal("Nhập dữ liệu tiến trình",
                "Nạp, chuẩn hóa và kiểm tra danh sách tiến trình trước khi lập lịch.", btnAdvancedCpu);
        if (shell == null) return;
        new CpuInputModalController(shell, cpuPayload, DEFAULT_PAYLOAD, getSelectedAlgorithm(), txtQuantum.getText(),
                cmbPriorityMode.getValue(), (request, run) -> {
            cpuPayload = new com.algorithmstudio.service.input.CpuInputParser().canonical(request);
            if ("RR".equals(request.getAlgorithm())) txtQuantum.setText(String.valueOf(request.getQuantum()));
            cmbPriorityMode.setValue(request.getPriorityMode()); updateDataSummary();
            if (run) handleRun();
        });
    }

    private void updateDataSummary() {
        cpuDataSummary.setText(JsonParser.parseString(cpuPayload).getAsJsonArray().size() + " tiến trình • JSON");
    }

    private CpuRequest parsePayload() throws Exception {
        var request = new com.algorithmstudio.service.input.CpuInputParser().parse(cpuPayload, "JSON",
                getSelectedAlgorithm(), txtQuantum.getText(), cmbPriorityMode.getValue());
        var errors = new com.algorithmstudio.service.input.CpuInputValidator().validate(request).stream()
                .filter(d -> d.severity() != com.algorithmstudio.service.input.InputDiagnostic.Severity.WARNING).toList();
        if (!errors.isEmpty()) throw new IllegalArgumentException(errors.get(0).display());
        return request;
    }
    private void applyResponse(CpuResponse res) {
        this.currentResponse = res;

        cpuProcessCount.setText(String.valueOf(res.getMetrics().size()));
        cpuQuantumMetric.setText(String.valueOf(res.getQuantum()));
        avgWaitMetric.setText(String.format("%.1f", res.getAvgWait()));

        badgeCpuAlg.setText(res.getAlgorithm());

        valAvgWait.setText(String.format("%.1f", res.getAvgWait()));
        valAvgCompletion.setText(String.format("%.1f", res.getAvgCompletion()));
        valThroughput.setText(String.format("%.2f", res.getThroughput()));
        valMakespan.setText(String.valueOf(res.getMakespan()));

        tableData.setAll(res.getMetrics());
        ganttChartPane.renderGantt(res);
    }

    private void handleExportCsv() {
        if (currentResponse == null || currentResponse.getMetrics().isEmpty()) {
            showAlert(Alert.AlertType.WARNING, "Cảnh báo", "Không có dữ liệu để xuất.");
            return;
        }

        FileChooser chooser = new FileChooser();
        chooser.setTitle("Xuất kết quả CPU sang CSV");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("CSV (*.csv)", "*.csv"));
        chooser.setInitialFileName("cpu-results.csv");
        File file = chooser.showSaveDialog(btnExportCpu.getScene().getWindow());

        if (file != null) {
            StringBuilder sb = new StringBuilder();
            sb.append("Process,Arrival,Burst,Priority,Completion,Waiting\n");
            for (ProcessMetric m : currentResponse.getMetrics()) {
                sb.append(com.algorithmstudio.service.input.InputSupport.csvField(m.getProcessName())).append(",")
                  .append(m.getArrival()).append(",")
                  .append(m.getBurst()).append(",")
                  .append(m.getPriority()).append(",")
                  .append(m.getCompletion()).append(",")
                  .append(m.getWaiting()).append("\n");
            }

            try {
                Files.writeString(file.toPath(), sb.toString());
                showAlert(Alert.AlertType.INFORMATION, "Thành công", "Đã xuất file CSV thành công: " + file.getAbsolutePath());
            } catch (IOException ex) {
                showAlert(Alert.AlertType.ERROR, "Lỗi xuất file", "Không thể ghi file CSV: " + ex.getMessage());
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
