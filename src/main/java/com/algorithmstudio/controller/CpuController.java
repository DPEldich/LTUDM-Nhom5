package com.algorithmstudio.controller;

import com.algorithmstudio.component.GanttChartPane;
import com.algorithmstudio.model.CpuRequest;
import com.algorithmstudio.model.CpuResponse;
import com.algorithmstudio.model.ProcessMetric;
import com.algorithmstudio.service.AlgorithmClient;
import com.algorithmstudio.service.DemoAlgorithmAdapter;
import com.algorithmstudio.util.IconHelper;
import com.google.gson.JsonParser;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.event.EventHandler;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Window;
import javafx.stage.WindowEvent;
import com.algorithmstudio.model.CpuComparisonResult;
import com.algorithmstudio.service.cpu.CpuComparisonException;
import com.algorithmstudio.service.cpu.CpuComparisonService;
import com.algorithmstudio.service.cpu.CpuComparisonSnapshot;
import com.algorithmstudio.service.cpu.CpuSchedulingEngine;
import com.algorithmstudio.service.cpu.CpuSimulationException;
import com.algorithmstudio.service.cpu.CpuSimulationSnapshot;
import com.algorithmstudio.service.cpu.CpuSimulationTrace;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;

import java.io.File;
import java.io.IOException;
import java.net.URL;
import java.nio.file.Files;
import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicLong;

public class CpuController implements Initializable {

    @FXML private Label cpuProcessCount;
    @FXML private Label cpuQuantumMetric;
    @FXML private Label avgWaitMetric;

    @FXML private StackPane iconScheduleCard;
    @FXML private GridPane gridCpuAlgorithms;
    @FXML private ToggleGroup algToggleGroup;
    @FXML private ToggleButton btnAlgFcfs;
    @FXML private ToggleButton btnAlgSjf;
    @FXML private ToggleButton btnAlgPriority;
    @FXML private ToggleButton btnAlgRr;
    @FXML private ToggleButton btnAlgSrtf;
    @FXML private ToggleButton btnAlgMlfq;

    @FXML private VBox sectionParameters;
    @FXML private VBox containerQuantum;
    @FXML private TextField txtQuantum;
    @FXML private VBox containerPriority;
    @FXML private ComboBox<String> cmbPriorityMode;
    @FXML private VBox containerMlfq;
    @FXML private TextField txtMlfqQ0;
    @FXML private TextField txtMlfqQ1;
    @FXML private TextField txtMlfqQ2;
    @FXML private TextField txtMlfqBoost;
    @FXML private VBox containerNoParams;

    @FXML private Label cpuDataSummary;
    @FXML private Button btnAdvancedCpu;
    private String cpuPayload = DEFAULT_PAYLOAD;
    private MainController mainController;

    @FXML private Button btnCpuReset;
    @FXML private Button btnCpuRun;
    @FXML private Button btnCpuCompare;

    @FXML private FlowPane ganttHeaderBox;
    @FXML private HBox ganttHeaderTitleBox;
    @FXML private Region ganttHeaderSpacer;
    @FXML private HBox ganttHeaderActions;
    @FXML private Button btnCpuSimulate;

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

    @FunctionalInterface
    public interface SimulationTraceProvider {
        CpuSimulationTrace generateTrace(CpuSimulationSnapshot snapshot) throws Exception;
    }

    private SimulationTraceProvider simulationTraceProvider = snapshot -> {
        CpuSchedulingEngine engine = new CpuSchedulingEngine();
        return engine.scheduleWithTrace(snapshot);
    };

    private GanttChartPane ganttChartPane;
    private AlgorithmClient algorithmClient;
    private CpuComparisonService comparisonService = new CpuComparisonService();
    private final ObservableList<ProcessMetric> tableData = FXCollections.observableArrayList();
    private CpuResponse currentResponse;
    private final AtomicLong executionVersion = new AtomicLong(0);
    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "cpu-controller-worker");
        t.setDaemon(true);
        return t;
    });
    private Future<?> activeTask = null;
    private final ExecutorService comparisonExecutor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "cpu-comparison-worker");
        t.setDaemon(true);
        return t;
    });
    private Future<?> activeComparisonTask = null;
    private final AtomicLong comparisonGeneration = new AtomicLong(0);
    private final ExecutorService simulationExecutor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "cpu-simulation-worker");
        t.setDaemon(true);
        return t;
    });
    private Future<?> activeSimulationTask = null;
    private final AtomicLong simulationGeneration = new AtomicLong(0);
    private boolean busy = false;
    private Window registeredWindow = null;
    private final EventHandler<WindowEvent> windowHiddenHandler = e -> {
        cancelPendingTasks();
        if (mainController != null && mainController.isCpuComparisonModalActive()) {
            mainController.closeModal();
        }
        if (mainController != null && mainController.isCpuSimulationModalActive()) {
            mainController.closeModal();
        }
    };

    public CpuController() {
        this(new DemoAlgorithmAdapter());
    }

    public CpuController(AlgorithmClient algorithmClient) {
        this.algorithmClient = algorithmClient != null ? algorithmClient : new DemoAlgorithmAdapter();
    }

    private void hookWindow(Window window) {
        if (registeredWindow == window) {
            return;
        }
        if (registeredWindow != null) {
            registeredWindow.removeEventHandler(WindowEvent.WINDOW_HIDDEN, windowHiddenHandler);
            registeredWindow = null;
        }
        if (window != null) {
            registeredWindow = window;
            window.addEventHandler(WindowEvent.WINDOW_HIDDEN, windowHiddenHandler);
        }
    }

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
        if (ganttContainer != null) {
            ganttChartPane = new GanttChartPane();
            ganttContainer.getChildren().add(ganttChartPane);

            // Invalidate on scene detach, parent detach, or window close
            ganttContainer.sceneProperty().addListener((obs, oldScene, newScene) -> {
                if (newScene == null) {
                    hookWindow(null);
                    cancelPendingTasks();
                } else {
                    if (newScene.getWindow() != null) {
                        hookWindow(newScene.getWindow());
                    }
                    newScene.windowProperty().addListener((wObs, oldW, newW) -> hookWindow(newW));

                    Node root = ganttContainer;
                    while (root.getParent() != null) {
                        root = root.getParent();
                    }
                    root.parentProperty().addListener((pObs, oldP, newP) -> {
                        if (newP == null) {
                            cancelPendingTasks();
                        }
                    });
                }
            });
            ganttContainer.parentProperty().addListener((obs, oldParent, newParent) -> {
                if (newParent == null) {
                    cancelPendingTasks();
                }
            });
            if (ganttContainer.getScene() != null) {
                Scene sc = ganttContainer.getScene();
                if (sc.getWindow() != null) {
                    hookWindow(sc.getWindow());
                }
                sc.windowProperty().addListener((wObs, oldW, newW) -> hookWindow(newW));
            }
        }

        // Priority Mode Combobox
        if (cmbPriorityMode != null) {
            cmbPriorityMode.getItems().setAll("Lower number = higher priority", "Higher number = higher priority");
            cmbPriorityMode.setValue("Lower number = higher priority");
        }

        // TableView Columns
        if (colProcess != null) {
            colProcess.setCellValueFactory(new PropertyValueFactory<>("processName"));
            colProcess.setStyle("-fx-alignment: CENTER-LEFT;");
        }
        if (colArrival != null) {
            colArrival.setCellValueFactory(new PropertyValueFactory<>("arrival"));
            colArrival.setStyle("-fx-alignment: CENTER-RIGHT;");
        }
        if (colBurst != null) {
            colBurst.setCellValueFactory(new PropertyValueFactory<>("burst"));
            colBurst.setStyle("-fx-alignment: CENTER-RIGHT;");
        }
        if (colPriority != null) {
            colPriority.setCellValueFactory(new PropertyValueFactory<>("priority"));
            colPriority.setStyle("-fx-alignment: CENTER-RIGHT;");
        }
        if (colCompletion != null) {
            colCompletion.setCellValueFactory(new PropertyValueFactory<>("completion"));
            colCompletion.setStyle("-fx-alignment: CENTER-RIGHT;");
        }
        if (colWaiting != null) {
            colWaiting.setCellValueFactory(new PropertyValueFactory<>("waiting"));
            colWaiting.setStyle("-fx-alignment: CENTER-RIGHT;");
        }

        if (tableCpu != null) {
            tableCpu.setItems(tableData);
        }

        // Single ToggleGroup invariant: Clicking current toggle button never deselects it
        for (ToggleButton btn : List.of(btnAlgFcfs, btnAlgSjf, btnAlgPriority, btnAlgRr, btnAlgSrtf, btnAlgMlfq)) {
            if (btn != null) {
                btn.addEventFilter(MouseEvent.MOUSE_PRESSED, e -> {
                    if (btn.isSelected()) {
                        e.consume(); // prevent untoggling on click
                    }
                });
                btn.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
                    if (e.getCode() == KeyCode.SPACE && btn.isSelected()) {
                        e.consume(); // prevent untoggling via Space key
                    }
                });
            }
        }

        if (algToggleGroup != null) {
            algToggleGroup.selectedToggleProperty().addListener((obs, oldVal, newVal) -> {
                if (newVal == null) {
                    if (oldVal != null) {
                        oldVal.setSelected(true);
                    }
                } else {
                    cancelPendingTasks();
                    updateParamContainers();
                }
            });
        }

        // Invalidate execution version and cancel active tasks on config changes
        if (txtQuantum != null) {
            txtQuantum.textProperty().addListener((obs, o, n) -> cancelPendingTasks());
        }
        if (cmbPriorityMode != null) {
            cmbPriorityMode.valueProperty().addListener((obs, o, n) -> cancelPendingTasks());
        }
        if (txtMlfqQ0 != null) {
            txtMlfqQ0.textProperty().addListener((obs, o, n) -> cancelPendingTasks());
        }
        if (txtMlfqQ1 != null) {
            txtMlfqQ1.textProperty().addListener((obs, o, n) -> cancelPendingTasks());
        }
        if (txtMlfqQ2 != null) {
            txtMlfqQ2.textProperty().addListener((obs, o, n) -> cancelPendingTasks());
        }
        if (txtMlfqBoost != null) {
            txtMlfqBoost.textProperty().addListener((obs, o, n) -> cancelPendingTasks());
        }

        // Invalidate on view navigation away from CPU
        com.algorithmstudio.util.AppState.getInstance().addNavigationListener(viewId -> {
            if (!"cpu".equalsIgnoreCase(viewId)) {
                cancelPendingTasks();
            }
        });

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
        if (btnCpuCompare != null) {
            btnCpuCompare.setGraphic(IconHelper.createIcon("bar-chart-3", 14, "icon-subtle"));
        }
        if (btnExportCpu != null) {
            btnExportCpu.setGraphic(IconHelper.createIcon("download", 14, "icon-subtle"));
        }
        if (btnCpuSimulate != null) {
            btnCpuSimulate.setGraphic(IconHelper.createIcon("play", 14, "icon-subtle"));
            btnCpuSimulate.setOnAction(e -> openCpuSimulationModal());
        }

        // Push actions to right on wide widths, wrap naturally at narrow widths
        if (ganttHeaderBox != null && ganttHeaderSpacer != null && ganttHeaderTitleBox != null && ganttHeaderActions != null) {
            ganttHeaderSpacer.prefWidthProperty().bind(
                javafx.beans.binding.Bindings.createDoubleBinding(() -> {
                    double boxWidth = ganttHeaderBox.getWidth();
                    double titleWidth = ganttHeaderTitleBox.getWidth();
                    double actionsWidth = ganttHeaderActions.getWidth();
                    double hgap = ganttHeaderBox.getHgap();
                    double rem = boxWidth - titleWidth - actionsWidth - (hgap * 2) - 24.0;
                    return Math.max(0.0, rem);
                }, ganttHeaderBox.widthProperty(), ganttHeaderTitleBox.widthProperty(), ganttHeaderActions.widthProperty())
            );
        }

        // Setup actions
        if (btnCpuReset != null) btnCpuReset.setOnAction(e -> handleReset());
        if (btnCpuRun != null) btnCpuRun.setOnAction(e -> handleRun());
        if (btnCpuCompare != null) btnCpuCompare.setOnAction(e -> openCpuComparisonModal());
        if (btnExportCpu != null) btnExportCpu.setOnAction(e -> handleExportCsv());
        if (btnAdvancedCpu != null) btnAdvancedCpu.setOnAction(e -> openAdvancedInput());

        // Default initial state
        updateParamContainers();
        handleReset();
    }

    public void updateParamContainers() {
        String alg = getSelectedAlgorithm();
        boolean isRr = "RR".equals(alg);
        boolean isPriority = "Priority".equals(alg);
        boolean isMlfq = "MLFQ".equals(alg);
        boolean isNone = !isRr && !isPriority && !isMlfq;

        if (containerQuantum != null) {
            containerQuantum.setVisible(isRr);
            containerQuantum.setManaged(isRr);
        }
        if (containerPriority != null) {
            containerPriority.setVisible(isPriority);
            containerPriority.setManaged(isPriority);
        }
        if (containerMlfq != null) {
            containerMlfq.setVisible(isMlfq);
            containerMlfq.setManaged(isMlfq);
        }
        if (containerNoParams != null) {
            containerNoParams.setVisible(isNone);
            containerNoParams.setManaged(isNone);
        }
    }

    private void setBusy(boolean busy) {
        this.busy = busy;
        if (btnCpuRun != null) {
            btnCpuRun.setDisable(busy);
            if (busy) {
                btnCpuRun.setText("Đang xử lý…");
                btnCpuRun.setGraphic(null);
            } else {
                btnCpuRun.setText("Chạy lập lịch");
                btnCpuRun.setGraphic(IconHelper.createIcon("play", 14, "icon-white"));
            }
        }
        if (btnCpuReset != null) {
            btnCpuReset.setDisable(busy);
        }
        if (btnCpuCompare != null) {
            btnCpuCompare.setDisable(busy);
        }
        if (btnCpuSimulate != null) {
            btnCpuSimulate.setDisable(busy);
        }
    }

    public String getSelectedAlgorithm() {
        if (btnAlgFcfs != null && btnAlgFcfs.isSelected()) return "FCFS";
        if (btnAlgSjf != null && btnAlgSjf.isSelected()) return "SJF";
        if (btnAlgPriority != null && btnAlgPriority.isSelected()) return "Priority";
        if (btnAlgSrtf != null && btnAlgSrtf.isSelected()) return "SRTF";
        if (btnAlgMlfq != null && btnAlgMlfq.isSelected()) return "MLFQ";
        return "RR";
    }

    public void setSelectedAlgorithm(String alg) {
        if ("FCFS".equalsIgnoreCase(alg) && btnAlgFcfs != null) btnAlgFcfs.setSelected(true);
        else if ("SJF".equalsIgnoreCase(alg) && btnAlgSjf != null) btnAlgSjf.setSelected(true);
        else if ("Priority".equalsIgnoreCase(alg) && btnAlgPriority != null) btnAlgPriority.setSelected(true);
        else if ("SRTF".equalsIgnoreCase(alg) && btnAlgSrtf != null) btnAlgSrtf.setSelected(true);
        else if ("MLFQ".equalsIgnoreCase(alg) && btnAlgMlfq != null) btnAlgMlfq.setSelected(true);
        else if (btnAlgRr != null) btnAlgRr.setSelected(true);
        updateParamContainers();
    }

    private void handleReset() {
        cancelPendingTasks();
        if (mainController != null && mainController.isCpuSimulationModalActive()) {
            mainController.closeModal();
        }
        cpuPayload = DEFAULT_PAYLOAD;
        updateDataSummary();
        if (txtQuantum != null) txtQuantum.setText("3");
        if (cmbPriorityMode != null) cmbPriorityMode.setValue("Lower number = higher priority");
        if (txtMlfqQ0 != null) txtMlfqQ0.setText("2");
        if (txtMlfqQ1 != null) txtMlfqQ1.setText("4");
        if (txtMlfqQ2 != null) txtMlfqQ2.setText("8");
        if (txtMlfqBoost != null) txtMlfqBoost.setText("20");
        setSelectedAlgorithm("RR");
        updateParamContainers();
        executeSchedulingAsync(true);
    }

    private void handleRun() {
        if (this.busy) {
            return;
        }
        executeSchedulingAsync(false);
    }

    private void executeSchedulingAsync(boolean isReset) {
        if (activeTask != null && !activeTask.isDone()) {
            activeTask.cancel(true);
            activeTask = null;
        }

        long token = executionVersion.incrementAndGet();
        setBusy(true);

        String payload = this.cpuPayload;
        String alg = getSelectedAlgorithm();
        String quantum = txtQuantum != null ? txtQuantum.getText() : "3";
        String priorityMode = cmbPriorityMode != null ? cmbPriorityMode.getValue() : "Lower number = higher priority";
        String q0 = txtMlfqQ0 != null ? txtMlfqQ0.getText() : "2";
        String q1 = txtMlfqQ1 != null ? txtMlfqQ1.getText() : "4";
        String q2 = txtMlfqQ2 != null ? txtMlfqQ2.getText() : "8";
        String boost = txtMlfqBoost != null ? txtMlfqBoost.getText() : "20";

        this.activeTask = executor.submit(() -> {
            try {
                if (token != executionVersion.get() || Thread.currentThread().isInterrupted()) {
                    return;
                }
                CpuRequest req = parsePayload(payload, alg, quantum, priorityMode, q0, q1, q2, boost);
                if (token != executionVersion.get() || Thread.currentThread().isInterrupted()) {
                    return;
                }
                CpuResponse res = algorithmClient.scheduleCpu(req);
                Platform.runLater(() -> {
                    if (token == executionVersion.get()) {
                        try {
                            applyResponse(res);
                        } finally {
                            setBusy(false);
                            activeTask = null;
                        }
                    }
                });
            } catch (Exception ex) {
                Platform.runLater(() -> {
                    if (token == executionVersion.get()) {
                        setBusy(false);
                        activeTask = null;
                        showAlert(Alert.AlertType.ERROR, isReset ? "Lỗi" : "Lỗi dữ liệu", ex.getMessage());
                    }
                });
            }
        });
    }

    public void cancelPendingTasks() {
        executionVersion.incrementAndGet();
        if (activeTask != null) {
            activeTask.cancel(true);
            activeTask = null;
        }
        cancelComparisonTask();
        cancelSimulationTask();
        if (mainController != null && mainController.isCpuSimulationModalActive()) {
            if (Platform.isFxApplicationThread()) {
                mainController.closeModal();
            } else {
                Platform.runLater(() -> {
                    if (mainController != null && mainController.isCpuSimulationModalActive()) {
                        mainController.closeModal();
                    }
                });
            }
        }
        if (Platform.isFxApplicationThread()) {
            setBusy(false);
        } else {
            Platform.runLater(() -> setBusy(false));
        }
    }

    public void cancelComparisonTask() {
        comparisonGeneration.incrementAndGet();
        if (activeComparisonTask != null) {
            activeComparisonTask.cancel(true);
            activeComparisonTask = null;
        }
    }

    public void cancelSimulationTask() {
        simulationGeneration.incrementAndGet();
        if (activeSimulationTask != null) {
            activeSimulationTask.cancel(true);
            activeSimulationTask = null;
        }
    }

    // Testing seams
    public boolean isBusy() { return busy; }
    public long getExecutionVersion() { return executionVersion.get(); }
    public Future<?> getActiveTask() { return activeTask; }
    public CpuResponse getCurrentResponse() { return currentResponse; }
    public Button getBtnCpuRun() { return btnCpuRun; }
    public Button getBtnCpuReset() { return btnCpuReset; }
    public Button getBtnCpuCompare() { return btnCpuCompare; }
    public Button getBtnCpuSimulate() { return btnCpuSimulate; }
    public FlowPane getGanttHeaderBox() { return ganttHeaderBox; }
    public Region getGanttHeaderSpacer() { return ganttHeaderSpacer; }
    public HBox getGanttHeaderActions() { return ganttHeaderActions; }
    public void setComparisonServiceForTesting(CpuComparisonService service) { this.comparisonService = service != null ? service : new CpuComparisonService(); }
    public CpuComparisonService getComparisonService() { return comparisonService; }
    public long getComparisonGeneration() { return comparisonGeneration.get(); }
    public Future<?> getActiveComparisonTask() { return activeComparisonTask; }
    public long getSimulationGeneration() { return simulationGeneration.get(); }
    public Future<?> getActiveSimulationTask() { return activeSimulationTask; }
    public void setSimulationTraceProviderForTesting(SimulationTraceProvider provider) {
        this.simulationTraceProvider = (provider != null) ? provider : (s -> new CpuSchedulingEngine().scheduleWithTrace(s));
    }
    public SimulationTraceProvider getSimulationTraceProvider() { return simulationTraceProvider; }
    public Button getBtnAdvancedCpu() { return btnAdvancedCpu; }
    public String getCpuPayload() { return cpuPayload; }
    public TextField getTxtQuantum() { return txtQuantum; }
    public ToggleButton getBtnAlgFcfs() { return btnAlgFcfs; }
    public ToggleButton getBtnAlgSjf() { return btnAlgSjf; }
    public ToggleButton getBtnAlgPriority() { return btnAlgPriority; }
    public ToggleButton getBtnAlgRr() { return btnAlgRr; }
    public ToggleButton getBtnAlgSrtf() { return btnAlgSrtf; }
    public ToggleButton getBtnAlgMlfq() { return btnAlgMlfq; }
    public GridPane getGridCpuAlgorithms() { return gridCpuAlgorithms; }
    public ComboBox<String> getCmbPriorityMode() { return cmbPriorityMode; }
    public TextField getTxtMlfqQ0() { return txtMlfqQ0; }
    public TextField getTxtMlfqQ1() { return txtMlfqQ1; }
    public TextField getTxtMlfqQ2() { return txtMlfqQ2; }
    public TextField getTxtMlfqBoost() { return txtMlfqBoost; }
    public VBox getContainerQuantum() { return containerQuantum; }
    public VBox getContainerPriority() { return containerPriority; }
    public VBox getContainerMlfq() { return containerMlfq; }
    public VBox getContainerNoParams() { return containerNoParams; }
    public Label getCpuQuantumMetric() { return cpuQuantumMetric; }
    public GanttChartPane getGanttChartPane() { return ganttChartPane; }

    public void setAlgorithmClientForTesting(AlgorithmClient client) { this.algorithmClient = client != null ? client : new DemoAlgorithmAdapter(); }
    public void triggerRun() { handleRun(); }
    public void triggerReset() { handleReset(); }
    public void simulateApplyModal(String canonicalPayload, boolean run) {
        cancelPendingTasks();
        if (mainController != null && mainController.isCpuSimulationModalActive()) {
            mainController.closeModal();
        }
        this.cpuPayload = canonicalPayload;
        updateDataSummary();
        if (run) handleRun();
    }

    public void setMainController(MainController controller) { this.mainController = controller; }

    public void openAdvancedInput() {
        if (mainController == null) return;
        SharedInputModalController shell = mainController.openSharedInputModal("Nhập dữ liệu tiến trình",
                "Nạp, chuẩn hóa và kiểm tra danh sách tiến trình trước khi lập lịch.", btnAdvancedCpu);
        if (shell == null) return;
        String q0 = txtMlfqQ0 != null ? txtMlfqQ0.getText() : "2";
        String q1 = txtMlfqQ1 != null ? txtMlfqQ1.getText() : "4";
        String q2 = txtMlfqQ2 != null ? txtMlfqQ2.getText() : "8";
        String boost = txtMlfqBoost != null ? txtMlfqBoost.getText() : "20";

        new CpuInputModalController(shell, cpuPayload, DEFAULT_PAYLOAD, getSelectedAlgorithm(),
                txtQuantum != null ? txtQuantum.getText() : "3",
                cmbPriorityMode != null ? cmbPriorityMode.getValue() : "Lower number = higher priority",
                q0, q1, q2, boost, (request, run) -> {
            cancelPendingTasks();
            if (mainController != null && mainController.isCpuSimulationModalActive()) {
                mainController.closeModal();
            }
            cpuPayload = new com.algorithmstudio.service.input.CpuInputParser().canonical(request);
            String alg = getSelectedAlgorithm();
            if ("RR".equals(alg) && txtQuantum != null) {
                txtQuantum.setText(String.valueOf(request.getQuantum()));
            } else if ("Priority".equals(alg) && cmbPriorityMode != null) {
                cmbPriorityMode.setValue(request.getPriorityMode());
            } else if ("MLFQ".equals(alg)) {
                if (txtMlfqQ0 != null) txtMlfqQ0.setText(String.valueOf(request.getMlfqQ0()));
                if (txtMlfqQ1 != null) txtMlfqQ1.setText(String.valueOf(request.getMlfqQ1()));
                if (txtMlfqQ2 != null) txtMlfqQ2.setText(String.valueOf(request.getMlfqQ2()));
                if (txtMlfqBoost != null) txtMlfqBoost.setText(String.valueOf(request.getMlfqBoost()));
            }
            updateDataSummary();
            if (run) handleRun();
        });
    }

    public void openCpuComparisonModal() {
        if (this.busy) {
            return;
        }
        if (mainController == null) {
            return;
        }
        if (mainController.isCpuComparisonModalActive()) {
            return;
        }

        final String rawPayload = this.cpuPayload;
        final String rawQuantum = txtQuantum != null ? txtQuantum.getText() : "";
        final String rawPriorityMode = cmbPriorityMode != null ? cmbPriorityMode.getValue() : "";
        final String rawQ0 = txtMlfqQ0 != null ? txtMlfqQ0.getText() : "";
        final String rawQ1 = txtMlfqQ1 != null ? txtMlfqQ1.getText() : "";
        final String rawQ2 = txtMlfqQ2 != null ? txtMlfqQ2.getText() : "";
        final String rawBoost = txtMlfqBoost != null ? txtMlfqBoost.getText() : "";

        CpuComparisonModalController modal = mainController.openCpuComparisonModal(btnCpuCompare);
        if (modal == null) {
            return;
        }
        modal.setOnCancellationListener(this::cancelComparisonTask);
        modal.setLoadingState();

        final long gen = comparisonGeneration.incrementAndGet();
        if (activeComparisonTask != null && !activeComparisonTask.isDone()) {
            activeComparisonTask.cancel(true);
            activeComparisonTask = null;
        }

        activeComparisonTask = comparisonExecutor.submit(() -> {
            try {
                if (gen != comparisonGeneration.get() || Thread.currentThread().isInterrupted() || modal.isCancelled()) {
                    return;
                }

                CpuComparisonSnapshot snapshot = CpuComparisonSnapshot.capture(
                        rawPayload,
                        rawQuantum,
                        rawPriorityMode,
                        rawQ0,
                        rawQ1,
                        rawQ2,
                        rawBoost
                );

                if (gen != comparisonGeneration.get() || Thread.currentThread().isInterrupted() || modal.isCancelled()) {
                    return;
                }

                CpuComparisonResult result = comparisonService.compare(snapshot, () -> gen != comparisonGeneration.get() || modal.isCancelled());

                if (gen != comparisonGeneration.get() || Thread.currentThread().isInterrupted() || modal.isCancelled()) {
                    return;
                }

                Platform.runLater(() -> {
                    if (gen == comparisonGeneration.get() && !modal.isCancelled()) {
                        modal.setReadyState(snapshot, result);
                    }
                });
            } catch (InterruptedException ex) {
                // Interrupted or cancelled, silently ignore
            } catch (CpuComparisonException ex) {
                Platform.runLater(() -> {
                    if (gen == comparisonGeneration.get() && !modal.isCancelled()) {
                        modal.setErrorState(ex);
                    }
                });
            } catch (Exception ex) {
                if (ex.getCause() instanceof InterruptedException || Thread.currentThread().isInterrupted()) {
                    return;
                }
                Platform.runLater(() -> {
                    if (gen == comparisonGeneration.get() && !modal.isCancelled()) {
                        modal.setErrorState(new CpuComparisonException(ex.getMessage(), null, ex));
                    }
                });
            }
        });
    }

    public void openCpuSimulationModal() {
        if (this.busy) {
            return;
        }
        if (mainController == null) {
            return;
        }
        if (mainController.isCpuSimulationModalActive()) {
            return;
        }

        final String rawPayload = this.cpuPayload;
        final String selectedAlg = getSelectedAlgorithm();
        final String rawQuantum = txtQuantum != null ? txtQuantum.getText() : "";
        final String rawPriorityMode = cmbPriorityMode != null ? cmbPriorityMode.getValue() : "";
        final String rawQ0 = txtMlfqQ0 != null ? txtMlfqQ0.getText() : "";
        final String rawQ1 = txtMlfqQ1 != null ? txtMlfqQ1.getText() : "";
        final String rawQ2 = txtMlfqQ2 != null ? txtMlfqQ2.getText() : "";
        final String rawBoost = txtMlfqBoost != null ? txtMlfqBoost.getText() : "";

        CpuSimulationModalController modal = mainController.openCpuSimulationModal(btnCpuSimulate);
        if (modal == null) {
            return;
        }
        modal.setOnCancellationListener(this::cancelSimulationTask);
        modal.setLoadingState();

        final long gen = simulationGeneration.incrementAndGet();
        if (activeSimulationTask != null && !activeSimulationTask.isDone()) {
            activeSimulationTask.cancel(true);
            activeSimulationTask = null;
        }

        activeSimulationTask = simulationExecutor.submit(() -> {
            try {
                if (gen != simulationGeneration.get() || Thread.currentThread().isInterrupted() || modal.isCancelled()) {
                    return;
                }

                CpuSimulationSnapshot snapshot = CpuSimulationSnapshot.capture(
                        rawPayload,
                        selectedAlg,
                        rawQuantum,
                        rawPriorityMode,
                        rawQ0,
                        rawQ1,
                        rawQ2,
                        rawBoost
                );

                if (snapshot.getProcessCount() < 4) {
                    throw new CpuSimulationException("Cần tối thiểu 4 tiến trình theo contract UI (hiện có: " + snapshot.getProcessCount() + ").", "processes");
                }

                if (gen != simulationGeneration.get() || Thread.currentThread().isInterrupted() || modal.isCancelled()) {
                    return;
                }

                CpuSimulationTrace trace = simulationTraceProvider.generateTrace(snapshot);

                if (gen != simulationGeneration.get() || Thread.currentThread().isInterrupted() || modal.isCancelled()) {
                    return;
                }

                Platform.runLater(() -> {
                    if (gen == simulationGeneration.get() && !modal.isCancelled()) {
                        modal.setReadyState(snapshot, trace);
                    }
                });
            } catch (InterruptedException ex) {
                // Interrupted or cancelled, silently ignore
            } catch (CpuSimulationException ex) {
                Platform.runLater(() -> {
                    if (gen == simulationGeneration.get() && !modal.isCancelled()) {
                        modal.setErrorState(ex);
                    }
                });
            } catch (Exception ex) {
                if (ex.getCause() instanceof InterruptedException || Thread.currentThread().isInterrupted()) {
                    return;
                }
                Platform.runLater(() -> {
                    if (gen == simulationGeneration.get() && !modal.isCancelled()) {
                        modal.setErrorState(new CpuSimulationException(ex.getMessage(), null, ex));
                    }
                });
            }
        });
    }

    private void updateDataSummary() {
        if (cpuDataSummary != null) {
            cpuDataSummary.setText(JsonParser.parseString(cpuPayload).getAsJsonArray().size() + " tiến trình • JSON");
        }
    }

    private CpuRequest parsePayload(String payload, String alg, String quantum, String priorityMode,
                                   String q0, String q1, String q2, String boost) throws Exception {
        var request = new com.algorithmstudio.service.input.CpuInputParser().parse(payload, "JSON",
                alg, quantum, priorityMode, q0, q1, q2, boost);
        var errors = new com.algorithmstudio.service.input.CpuInputValidator().validate(request).stream()
                .filter(d -> d.severity() != com.algorithmstudio.service.input.InputDiagnostic.Severity.WARNING).toList();
        if (!errors.isEmpty()) throw new IllegalArgumentException(errors.get(0).display());
        return request;
    }

    private void applyResponse(CpuResponse res) {
        this.currentResponse = res;

        if (cpuProcessCount != null) cpuProcessCount.setText(String.valueOf(res.getMetrics().size()));
        if (badgeCpuAlg != null) badgeCpuAlg.setText(res.getAlgorithm());

        // Header quantum metric: specific to algorithm
        if (cpuQuantumMetric != null) {
            String alg = res.getAlgorithm();
            if ("RR".equalsIgnoreCase(alg) || "Round Robin".equalsIgnoreCase(alg)) {
                cpuQuantumMetric.setText(String.valueOf(res.getQuantum()));
            } else if ("MLFQ".equalsIgnoreCase(alg)) {
                String q0 = txtMlfqQ0 != null ? txtMlfqQ0.getText() : "2";
                String q1 = txtMlfqQ1 != null ? txtMlfqQ1.getText() : "4";
                String q2 = txtMlfqQ2 != null ? txtMlfqQ2.getText() : "8";
                cpuQuantumMetric.setText(q0 + "/" + q1 + "/" + q2);
            } else {
                cpuQuantumMetric.setText("N/A");
            }
        }

        // Analytical metrics displayed with 2 decimals consistently
        if (avgWaitMetric != null) avgWaitMetric.setText(String.format(Locale.US, "%.2f", res.getAvgWait()));
        if (valAvgWait != null) valAvgWait.setText(String.format(Locale.US, "%.2f", res.getAvgWait()));
        if (valAvgCompletion != null) valAvgCompletion.setText(String.format(Locale.US, "%.2f", res.getAvgCompletion()));
        if (valThroughput != null) valThroughput.setText(String.format(Locale.US, "%.2f", res.getThroughput()));
        if (valMakespan != null) valMakespan.setText(String.valueOf(res.getMakespan()));

        tableData.setAll(res.getMetrics());
        if (ganttChartPane != null) ganttChartPane.renderGantt(res);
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
            sb.append("Process,Arrival,Burst,Priority,CT,TAT,WT,RT\n");
            for (ProcessMetric m : currentResponse.getMetrics()) {
                sb.append(com.algorithmstudio.service.input.InputSupport.csvField(m.getProcessName())).append(",")
                  .append(m.getArrival()).append(",")
                  .append(m.getBurst()).append(",")
                  .append(m.getPriority()).append(",")
                  .append(m.getCompletion()).append(",")
                  .append(m.getTurnaround()).append(",")
                  .append(m.getWaiting()).append(",")
                  .append(m.getResponse()).append("\n");
            }

            try {
                Files.writeString(file.toPath(), sb.toString());
                showAlert(Alert.AlertType.INFORMATION, "Thành công", "Đã xuất file CSV thành công: " + file.getAbsolutePath());
            } catch (IOException ex) {
                showAlert(Alert.AlertType.ERROR, "Lỗi xuất file", "Không thể ghi file CSV: " + ex.getMessage());
            }
        }
    }

    private boolean suppressAlerts = false;
    public void setSuppressAlertsForTesting(boolean suppress) { this.suppressAlerts = suppress; }

    private void showAlert(Alert.AlertType type, String title, String msg) {
        if (suppressAlerts) {
            return;
        }
        Alert alert = new Alert(type);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(msg);
        alert.show();
    }
}
