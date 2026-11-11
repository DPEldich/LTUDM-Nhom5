package com.algorithmstudio.controller;

import com.algorithmstudio.util.AppState;

import com.algorithmstudio.component.FloatingLabelHelper;
import com.algorithmstudio.component.GanttChartPane;
import com.algorithmstudio.component.InspectorCollapseHelper;
import com.algorithmstudio.model.CpuRequest;
import com.algorithmstudio.model.CpuResponse;
import com.algorithmstudio.model.ProcessMetric;
import com.algorithmstudio.service.AlgorithmClient;
import com.algorithmstudio.service.UnavailableAlgorithmClient;
import com.algorithmstudio.service.cpu.UnavailableCpuComparisonService;
import com.algorithmstudio.service.input.CpuValidationService;
import com.algorithmstudio.service.input.UnavailableCpuValidationService;
import com.algorithmstudio.service.remote.RemoteDatasetClient;
import com.algorithmstudio.service.remote.WorkspaceDatasetCoordinator;
import com.algorithmstudio.util.IconHelper;
import com.google.gson.JsonParser;
import java.util.Objects;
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

    @FXML private ScrollPane scrollCpuInspector;
    @FXML private VBox cpuInspectorContent;
    @FXML private HBox headerCpuInspector;
    @FXML private Label lblCpuInspectorTitle;
    @FXML private VBox sectionAlgSelection;
    @FXML private VBox sectionProcessInput;
    @FXML private VBox sectionCpuActions;

    private InspectorCollapseHelper collapseHelper;

    @FXML private Label cpuProcessCount;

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

    @FXML private Button btnAdvancedCpu;
    @FXML private StackPane wrapperAdvancedCpu;
    private String cpuPayload = DEFAULT_PAYLOAD;
    private MainController mainController;

    @FXML private Button btnCpuReset;
    @FXML private Button btnCpuRun;
    @FXML private Button btnCpuCompare;
    @FXML private StackPane wrapperCpuCompare;

    @FXML private FlowPane ganttHeaderBox;
    @FXML private HBox ganttHeaderTitleBox;
    @FXML private Region ganttHeaderSpacer;
    @FXML private HBox ganttHeaderActions;
    @FXML private Button btnCpuSimulate;
    @FXML private StackPane wrapperCpuSimulate;

    @FXML private StackPane iconGanttCard;
    @FXML private Label badgeCpuAlg;
    @FXML private StackPane ganttContainer;

    @FXML private HBox datasetSyncBox;
    @FXML private Label lblDatasetSyncStatus;
    @FXML private Button btnDatasetRetry;
    @FXML private Button btnDatasetSaveCopy;

    @FXML private Label valAvgWait;
    @FXML private Label valAvgCompletion;
    @FXML private Label valThroughput;
    @FXML private Label valMakespan;

    @FXML private StackPane iconTableCard;
    @FXML private Button btnExportCpu;
    @FXML private StackPane wrapperExportCpu;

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

    private SimulationTraceProvider simulationTraceProvider = com.algorithmstudio.service.remote.RemoteCpuSimulationTraceProvider.getInstance();

    private GanttChartPane ganttChartPane;
    private AlgorithmClient algorithmClient = com.algorithmstudio.service.remote.RemoteAlgorithmClient.getInstance();
    private RemoteDatasetClient datasetClient = com.algorithmstudio.service.remote.RemoteDatasetClient.getInstance();
    private final WorkspaceDatasetCoordinator datasetCoordinator =
            new WorkspaceDatasetCoordinator("CPU", datasetClient);
    private CpuComparisonService comparisonService = com.algorithmstudio.service.remote.RemoteCpuComparisonService.getInstance();
    private CpuValidationService validationService = com.algorithmstudio.service.remote.RemoteCpuValidationService.getInstance();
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
    private volatile boolean disposed = false;
    private boolean programmaticUpdate = false;
    private Window registeredWindow = null;
    private Scene registeredScene;
    private final javafx.beans.value.ChangeListener<Window> sceneWindowListener =
            (obs, oldWindow, newWindow) -> hookWindow(newWindow);
    private final java.util.function.Consumer<String> navigationListener = viewId -> {
        if (!"cpu".equalsIgnoreCase(viewId)) cancelPendingTasks();
    };

    private void hookScene(Scene scene) {
        if (registeredScene == scene) return;
        if (registeredScene != null) {
            registeredScene.windowProperty().removeListener(sceneWindowListener);
        }
        registeredScene = scene;
        if (scene != null) scene.windowProperty().addListener(sceneWindowListener);
        hookWindow(scene == null ? null : scene.getWindow());
    }

    public void dispose() {
        if (disposed) {
            return;
        }
        cancelPendingTasks();
        if (collapseHelper != null) {
            collapseHelper.dispose();
            collapseHelper = null;
        }
        disposed = true;
        com.algorithmstudio.service.remote.ClientSessionCoordinator.getInstance().removeSessionStateListener(sessionListener);
        com.algorithmstudio.util.AppState.getInstance().removeUserListener(userListener);
        com.algorithmstudio.util.AppState.getInstance().removeNavigationListener(navigationListener);
        if (datasetCoordinator != null) {
            datasetCoordinator.dispose();
        }
        hookScene(null);
        if (mainController != null && mainController.isCpuComparisonModalActiveFor(this)) {
            mainController.closeModal();
        }
        if (mainController != null && mainController.isCpuSimulationModalActiveFor(this)) {
            mainController.closeModal();
        }
        executor.shutdownNow();
        comparisonExecutor.shutdownNow();
        simulationExecutor.shutdownNow();
    }
    private final EventHandler<WindowEvent> windowHiddenHandler = e -> {
        cancelPendingTasks();
        if (mainController != null && mainController.isCpuComparisonModalActiveFor(this)) {
            mainController.closeModal();
        }
        if (mainController != null && mainController.isCpuSimulationModalActiveFor(this)) {
            mainController.closeModal();
        }
    };

    public CpuController() {
        this(com.algorithmstudio.service.remote.RemoteAlgorithmClient.getInstance(), com.algorithmstudio.service.remote.RemoteDatasetClient.getInstance());
    }

    public CpuController(AlgorithmClient algorithmClient) {
        this(algorithmClient, com.algorithmstudio.service.remote.RemoteDatasetClient.getInstance());
    }

    public CpuController(AlgorithmClient algorithmClient, RemoteDatasetClient datasetClient) {
        this.algorithmClient = algorithmClient != null ? algorithmClient : com.algorithmstudio.service.remote.RemoteAlgorithmClient.getInstance();
        this.datasetClient = datasetClient != null ? datasetClient : com.algorithmstudio.service.remote.RemoteDatasetClient.getInstance();
        this.datasetCoordinator.setDatasetClient(this.datasetClient);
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

    public static final String DEFAULT_PAYLOAD = """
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
        com.algorithmstudio.service.remote.ClientSessionCoordinator.getInstance().addSessionStateListener(sessionListener);

        // Initialize collapsible inspector (Requirement B)
        if (scrollCpuInspector != null && cpuInspectorContent != null && headerCpuInspector != null) {
            List<Node> lowerNodes = new java.util.ArrayList<>();
            if (gridCpuAlgorithms != null) lowerNodes.add(gridCpuAlgorithms);
            if (sectionParameters != null) lowerNodes.add(sectionParameters);
            if (sectionProcessInput != null) lowerNodes.add(sectionProcessInput);
            if (sectionCpuActions != null) lowerNodes.add(sectionCpuActions);

            collapseHelper = new InspectorCollapseHelper(
                    scrollCpuInspector,
                    cpuInspectorContent,
                    headerCpuInspector,
                    lblCpuInspectorTitle,
                    iconScheduleCard,
                    lowerNodes,
                    300.0,
                    52.0
            );
        }

        // Floating labels on parameter controls (Requirement A)
        if (txtQuantum != null) FloatingLabelHelper.wrap(txtQuantum, "Quantum (RR)");
        if (cmbPriorityMode != null) FloatingLabelHelper.wrap(cmbPriorityMode, "Chế độ ưu tiên");
        if (txtMlfqQ0 != null) FloatingLabelHelper.wrap(txtMlfqQ0, "Q0 (RR)");
        if (txtMlfqQ1 != null) FloatingLabelHelper.wrap(txtMlfqQ1, "Q1 (RR)");
        if (txtMlfqQ2 != null) FloatingLabelHelper.wrap(txtMlfqQ2, "Q2 (RR)");
        if (txtMlfqBoost != null) FloatingLabelHelper.wrap(txtMlfqBoost, "Chu kỳ Priority Boost");

        // Gantt Chart Component
        if (ganttContainer != null) {
            ganttChartPane = new GanttChartPane();
            ganttContainer.getChildren().add(ganttChartPane);

            // One listener per owned scene, removed before attaching another.
            ganttContainer.sceneProperty().addListener((obs, oldScene, newScene) -> {
                hookScene(newScene);
                if (newScene == null) cancelPendingTasks();
            });
            hookScene(ganttContainer.getScene());
        }
        // Priority Mode Combobox
        if (cmbPriorityMode != null) {
            cmbPriorityMode.getItems().setAll("Lower number = higher priority", "Higher number = higher priority");
            cmbPriorityMode.setValue("Lower number = higher priority");
        }

        // TableView Columns
        if (colProcess != null) {
            colProcess.setCellValueFactory(new PropertyValueFactory<>("processName"));
        }
        if (colArrival != null) {
            colArrival.setCellValueFactory(new PropertyValueFactory<>("arrival"));
        }
        if (colBurst != null) {
            colBurst.setCellValueFactory(new PropertyValueFactory<>("burst"));
        }
        if (colPriority != null) {
            colPriority.setCellValueFactory(new PropertyValueFactory<>("priority"));
        }
        if (colCompletion != null) {
            colCompletion.setCellValueFactory(new PropertyValueFactory<>("completion"));
        }
        if (colWaiting != null) {
            colWaiting.setCellValueFactory(new PropertyValueFactory<>("waiting"));
        }

        if (tableCpu != null) {
            // Delegate so JavaFX 17 fits the columns while keeping horizontal scrolling available.
            tableCpu.setColumnResizePolicy(features -> TableView.CONSTRAINED_RESIZE_POLICY.call(features));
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
                    if (!programmaticUpdate && datasetCoordinator != null) {
                        datasetCoordinator.markDirty();
                    }
                }
            });
        }

        // Invalidate execution version, cancel active tasks, and mark dirty on config changes
        if (txtQuantum != null) {
            txtQuantum.textProperty().addListener((obs, o, n) -> {
                cancelPendingTasks();
                if (!programmaticUpdate && !Objects.equals(o, n) && datasetCoordinator != null) {
                    datasetCoordinator.markDirty();
                }
            });
        }
        if (cmbPriorityMode != null) {
            cmbPriorityMode.valueProperty().addListener((obs, o, n) -> {
                cancelPendingTasks();
                if (!programmaticUpdate && !Objects.equals(o, n) && datasetCoordinator != null) {
                    datasetCoordinator.markDirty();
                }
            });
        }
        if (txtMlfqQ0 != null) {
            txtMlfqQ0.textProperty().addListener((obs, o, n) -> {
                cancelPendingTasks();
                if (!programmaticUpdate && !Objects.equals(o, n) && datasetCoordinator != null) {
                    datasetCoordinator.markDirty();
                }
            });
        }
        if (txtMlfqQ1 != null) {
            txtMlfqQ1.textProperty().addListener((obs, o, n) -> {
                cancelPendingTasks();
                if (!programmaticUpdate && !Objects.equals(o, n) && datasetCoordinator != null) {
                    datasetCoordinator.markDirty();
                }
            });
        }
        if (txtMlfqQ2 != null) {
            txtMlfqQ2.textProperty().addListener((obs, o, n) -> {
                cancelPendingTasks();
                if (!programmaticUpdate && !Objects.equals(o, n) && datasetCoordinator != null) {
                    datasetCoordinator.markDirty();
                }
            });
        }
        if (txtMlfqBoost != null) {
            txtMlfqBoost.textProperty().addListener((obs, o, n) -> {
                cancelPendingTasks();
                if (!programmaticUpdate && !Objects.equals(o, n) && datasetCoordinator != null) {
                    datasetCoordinator.markDirty();
                }
            });
        }

        // Invalidate on view navigation away from CPU
        com.algorithmstudio.util.AppState.getInstance().addNavigationListener(navigationListener);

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
        if (btnCpuRun != null) btnCpuRun.setOnAction(e -> handleManualRun());
        if (btnCpuCompare != null) btnCpuCompare.setOnAction(e -> openCpuComparisonModal());
        if (btnExportCpu != null) btnExportCpu.setOnAction(e -> handleExportCsv());
        if (btnAdvancedCpu != null) btnAdvancedCpu.setOnAction(e -> openAdvancedInput());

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
            if (ganttHeaderActions != null) {
                ganttHeaderActions.getChildren().add(0, datasetSyncBox);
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
        AppState.getInstance().addUserListener(userListener);

        // Configure Trial mode lock wrappers (TRIAL-05)
        com.algorithmstudio.util.TrialLockHelper.setupLockWrapper(wrapperAdvancedCpu, btnAdvancedCpu);
        com.algorithmstudio.util.TrialLockHelper.setupLockWrapper(wrapperCpuCompare, btnCpuCompare);
        com.algorithmstudio.util.TrialLockHelper.setupLockWrapper(wrapperCpuSimulate, btnCpuSimulate);
        com.algorithmstudio.util.TrialLockHelper.setupLockWrapper(wrapperExportCpu, btnExportCpu);

        // Default initial state
        updateParamContainers();
        String pendingAlg = AppState.getInstance().getPendingCpuAlgorithm();
        boolean suppressExecution = AppState.getInstance().isSuppressCalculationOnNavigation() || pendingAlg != null;
        if (suppressExecution) {
            setupDefaultState();
            if (pendingAlg != null) {
                setSelectedAlgorithm(pendingAlg);
                AppState.getInstance().consumePendingCpuAlgorithm();
            }
        } else {
            handleReset();
        }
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
        boolean isTrial = AppState.getInstance().isTrial();
        if (btnCpuReset != null) {
            btnCpuReset.setDisable(busy);
        }
        if (btnCpuCompare != null) {
            btnCpuCompare.setDisable(busy || isTrial);
        }
        if (btnCpuSimulate != null) {
            btnCpuSimulate.setDisable(busy || isTrial);
        }
        if (btnAdvancedCpu != null) {
            btnAdvancedCpu.setDisable(busy || isTrial);
        }
        if (btnExportCpu != null) {
            btnExportCpu.setDisable(busy || isTrial);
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

    public void setupDefaultState() {
        programmaticUpdate = true;
        try {
            cancelPendingTasks();
            if (mainController != null && mainController.isCpuSimulationModalActiveFor(this)) {
                mainController.closeModal();
            }
            cpuPayload = DEFAULT_PAYLOAD;
            updateProcessCountFromPayload();
            if (txtQuantum != null) txtQuantum.setText("3");
            if (cmbPriorityMode != null) cmbPriorityMode.setValue("Lower number = higher priority");
            if (txtMlfqQ0 != null) txtMlfqQ0.setText("2");
            if (txtMlfqQ1 != null) txtMlfqQ1.setText("4");
            if (txtMlfqQ2 != null) txtMlfqQ2.setText("8");
            if (txtMlfqBoost != null) txtMlfqBoost.setText("20");
            setSelectedAlgorithm("RR");
            updateParamContainers();
            com.algorithmstudio.util.TrialLockHelper.syncLockState(wrapperAdvancedCpu, btnAdvancedCpu);
            com.algorithmstudio.util.TrialLockHelper.syncLockState(wrapperCpuCompare, btnCpuCompare);
            com.algorithmstudio.util.TrialLockHelper.syncLockState(wrapperCpuSimulate, btnCpuSimulate);
            com.algorithmstudio.util.TrialLockHelper.syncLockState(wrapperExportCpu, btnExportCpu);
        } finally {
            programmaticUpdate = false;
        }
    }

    private void handleReset() {
        if (datasetCoordinator != null && datasetCoordinator.hasUnsavedChanges()) {
            if (!suppressAlerts) {
                Window owner = btnCpuReset != null && btnCpuReset.getScene() != null ? btnCpuReset.getScene().getWindow() : null;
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
        executeSchedulingAsync(true, null);
    }

    private void handleManualRun() {
        if (this.busy) {
            return;
        }
        executeSchedulingAsync(false, java.util.UUID.randomUUID().toString());
    }

    private void handleRun() {
        if (this.busy) {
            return;
        }
        executeSchedulingAsync(false, null);
    }

    private void executeSchedulingAsync(boolean isReset) {
        executeSchedulingAsync(isReset, null);
    }

    private void executeSchedulingAsync(boolean isReset, String runId) {
        if (activeTask != null && !activeTask.isDone()) {
            activeTask.cancel(true);
            activeTask = null;
        }

        long token = executionVersion.incrementAndGet();
        final long sessionEpoch = com.algorithmstudio.service.remote.ClientSessionCoordinator.getInstance().getGeneration();
        final long coordinatorRev = datasetCoordinator != null ? datasetCoordinator.captureRevision() : 0;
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
                if (runId != null) {
                    req.setRunId(runId);
                }
                if (token != executionVersion.get() || Thread.currentThread().isInterrupted()) {
                    return;
                }

                final String analyzedCanonical = new com.algorithmstudio.service.input.CpuInputParser().canonical(req);
                final java.util.Map<String, Object> analyzedMeta = new java.util.LinkedHashMap<>();
                analyzedMeta.put("algorithm", req.getAlgorithm());
                analyzedMeta.put("quantum", req.getQuantum());
                if (req.getPriorityMode() != null) analyzedMeta.put("priorityMode", req.getPriorityMode());
                analyzedMeta.put("mlfqQ0", req.getMlfqQ0());
                analyzedMeta.put("mlfqQ1", req.getMlfqQ1());
                analyzedMeta.put("mlfqQ2", req.getMlfqQ2());
                analyzedMeta.put("mlfqBoost", req.getMlfqBoost());

                CpuResponse res = algorithmClient.scheduleCpu(req);
                Platform.runLater(() -> {
                    if (!disposed && token == executionVersion.get() && sessionEpoch == com.algorithmstudio.service.remote.ClientSessionCoordinator.getInstance().getGeneration()) {
                        try {
                            applyResponse(res);
                            if (!isReset && datasetCoordinator != null) {
                                datasetCoordinator.persistAfterAnalysisAsync(analyzedCanonical, analyzedMeta, coordinatorRev);
                            }
                        } finally {
                            setBusy(false);
                            activeTask = null;
                        }
                    }
                });
            } catch (Exception ex) {
                Platform.runLater(() -> {
                    if (!disposed && token == executionVersion.get() && sessionEpoch == com.algorithmstudio.service.remote.ClientSessionCoordinator.getInstance().getGeneration()) {
                        setBusy(false);
                        activeTask = null;
                        showAlert(Alert.AlertType.ERROR, isReset ? "Lỗi" : "Lỗi dữ liệu", ex.getMessage());
                    }
                });
            }
        });
    }

    private final java.util.function.Consumer<com.algorithmstudio.service.remote.ClientSessionCoordinator.SessionState> sessionListener = state -> {
        if (!AppState.getInstance().isTrial()
                && state != com.algorithmstudio.service.remote.ClientSessionCoordinator.SessionState.AUTHENTICATED) {
            cancelPendingTasks();
            if (mainController != null && mainController.isCpuComparisonModalActiveFor(this)) {
                mainController.closeModal();
            }
            if (mainController != null && mainController.isCpuSimulationModalActiveFor(this)) {
                mainController.closeModal();
            }
        }
    };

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

    public void cancelPendingTasks() {
        if (disposed) {
            return;
        }
        executionVersion.incrementAndGet();
        if (activeTask != null) {
            activeTask.cancel(true);
            activeTask = null;
        }
        cancelComparisonTask();
        cancelSimulationTask();
        if (mainController != null && mainController.isCpuSimulationModalActiveFor(this)) {
            if (Platform.isFxApplicationThread()) {
                if (mainController != null && mainController.isCpuSimulationModalActiveFor(this)) {
                    mainController.closeModal();
                }
            } else {
                Platform.runLater(() -> {
                    if (mainController != null && mainController.isCpuSimulationModalActiveFor(this)) {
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
        if (disposed) {
            return;
        }
        comparisonGeneration.incrementAndGet();
        if (activeComparisonTask != null) {
            activeComparisonTask.cancel(true);
            activeComparisonTask = null;
        }
    }

    public void cancelSimulationTask() {
        if (disposed) {
            return;
        }
        simulationGeneration.incrementAndGet();
        if (activeSimulationTask != null) {
            activeSimulationTask.cancel(true);
            activeSimulationTask = null;
        }
    }

    // Testing seams
    public boolean isBusy() { return busy; }
    public boolean isDisposed() { return disposed; }
    public boolean isExecutorShutdown() { return executor.isShutdown(); }
    public boolean isComparisonExecutorShutdown() { return comparisonExecutor.isShutdown(); }
    public boolean isSimulationExecutorShutdown() { return simulationExecutor.isShutdown(); }
    public boolean areAllExecutorsShutdown() { return executor.isShutdown() && comparisonExecutor.isShutdown() && simulationExecutor.isShutdown(); }
    public long getExecutionVersion() { return executionVersion.get(); }
    public Future<?> getActiveTask() { return activeTask; }
    public CpuResponse getCurrentResponse() { return currentResponse; }
    public Button getBtnCpuRun() { return btnCpuRun; }
    public Button getBtnCpuReset() { return btnCpuReset; }
    public Button getBtnCpuCompare() { return btnCpuCompare; }
    public Button getBtnCpuSimulate() { return btnCpuSimulate; }
    public Button getBtnExportCpu() { return btnExportCpu; }
    public FlowPane getGanttHeaderBox() { return ganttHeaderBox; }
    public Region getGanttHeaderSpacer() { return ganttHeaderSpacer; }
    public HBox getGanttHeaderActions() { return ganttHeaderActions; }
    public void setAlgorithmClient(AlgorithmClient client) { setAlgorithmClientForTesting(client); }
    public void setComparisonService(CpuComparisonService service) { setComparisonServiceForTesting(service); }
    public void setValidationService(CpuValidationService service) { setValidationServiceForTesting(service); }
    public void setSimulationTraceProvider(SimulationTraceProvider provider) { setSimulationTraceProviderForTesting(provider); }
    public void setComparisonServiceForTesting(CpuComparisonService service) { this.comparisonService = service != null ? service : com.algorithmstudio.service.remote.RemoteCpuComparisonService.getInstance(); }
    public CpuComparisonService getComparisonService() { return comparisonService; }
    public long getComparisonGeneration() { return comparisonGeneration.get(); }
    public Future<?> getActiveComparisonTask() { return activeComparisonTask; }
    public long getSimulationGeneration() { return simulationGeneration.get(); }
    public Future<?> getActiveSimulationTask() { return activeSimulationTask; }
    public void setSimulationTraceProviderForTesting(SimulationTraceProvider provider) {
        this.simulationTraceProvider = (provider != null) ? provider : com.algorithmstudio.service.remote.RemoteCpuSimulationTraceProvider.getInstance();
    }
    public void setValidationServiceForTesting(CpuValidationService service) {
        this.validationService = service != null ? service : com.algorithmstudio.service.remote.RemoteCpuValidationService.getInstance();
    }
    public SimulationTraceProvider getSimulationTraceProvider() { return simulationTraceProvider; }
    public Button getBtnAdvancedCpu() { return btnAdvancedCpu; }
    public StackPane getWrapperAdvancedCpu() { return wrapperAdvancedCpu; }
    public StackPane getWrapperCpuCompare() { return wrapperCpuCompare; }
    public StackPane getWrapperCpuSimulate() { return wrapperCpuSimulate; }
    public StackPane getWrapperExportCpu() { return wrapperExportCpu; }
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
    public GanttChartPane getGanttChartPane() { return ganttChartPane; }
    public StackPane getGanttContainer() { return ganttContainer; }
    public Label getCpuProcessCount() { return cpuProcessCount; }
    public Label getValAvgWait() { return valAvgWait; }
    public Label getValAvgCompletion() { return valAvgCompletion; }
    public Label getValThroughput() { return valThroughput; }
    public Label getValMakespan() { return valMakespan; }
    public TableView<ProcessMetric> getTableCpu() { return tableCpu; }

    public void setAlgorithmClientForTesting(AlgorithmClient client) { this.algorithmClient = client != null ? client : new UnavailableAlgorithmClient(); }
    public void triggerRun() { handleRun(); }
    public void triggerReset() { handleReset(); }
    public void simulateApplyModal(String canonicalPayload, boolean run) {
        cancelPendingTasks();
        if (mainController != null && mainController.isCpuSimulationModalActiveFor(this)) {
            mainController.closeModal();
        }
        this.cpuPayload = canonicalPayload;
        updateProcessCountFromPayload();
        if (run) handleRun();
    }

    public void setMainController(MainController controller) { this.mainController = controller; }

    public void openAdvancedInput() {
        if (com.algorithmstudio.util.AppState.getInstance().isTrial()) {
            com.algorithmstudio.util.TrialLockHelper.showTrialRestrictionDialog();
            return;
        }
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
                q0, q1, q2, boost, this.validationService, (request, run) -> {
            cancelPendingTasks();
            if (mainController != null && mainController.isCpuSimulationModalActiveFor(this)) {
                mainController.closeModal();
            }
            cpuPayload = new com.algorithmstudio.service.input.CpuInputParser().canonical(request);
            if (datasetCoordinator != null) {
                datasetCoordinator.markDirty();
            }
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
            updateProcessCountFromPayload();
            if (run) handleRun();
        });
    }

    public void openCpuComparisonModal() {
        if (com.algorithmstudio.util.AppState.getInstance().isTrial()) {
            com.algorithmstudio.util.TrialLockHelper.showTrialRestrictionDialog();
            return;
        }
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

        CpuComparisonModalController modal = mainController.openCpuComparisonModal(btnCpuCompare, this);
        if (modal == null) {
            return;
        }
        modal.setOnCancellationListener(this::cancelComparisonTask);
        modal.setLoadingState();

        final long gen = comparisonGeneration.incrementAndGet();
        final long sessionEpoch = com.algorithmstudio.service.remote.ClientSessionCoordinator.getInstance().getGeneration();
        if (activeComparisonTask != null && !activeComparisonTask.isDone()) {
            activeComparisonTask.cancel(true);
            activeComparisonTask = null;
        }

        activeComparisonTask = comparisonExecutor.submit(() -> {
            try {
                if (disposed || gen != comparisonGeneration.get() || Thread.currentThread().isInterrupted() || modal.isCancelled() || !modal.isOwnedBy(this)) {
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

                if (disposed || gen != comparisonGeneration.get() || Thread.currentThread().isInterrupted() || modal.isCancelled() || !modal.isOwnedBy(this)) {
                    return;
                }

                CpuComparisonResult result = comparisonService.compare(snapshot, () -> disposed || gen != comparisonGeneration.get() || modal.isCancelled() || !modal.isOwnedBy(this));

                if (disposed || gen != comparisonGeneration.get() || Thread.currentThread().isInterrupted() || modal.isCancelled() || !modal.isOwnedBy(this)) {
                    return;
                }

                Platform.runLater(() -> {
                    if (!disposed && modal.isOwnedBy(this) && gen == comparisonGeneration.get() && sessionEpoch == com.algorithmstudio.service.remote.ClientSessionCoordinator.getInstance().getGeneration() && !modal.isCancelled()) {
                        modal.setReadyState(snapshot, result);
                    }
                });
            } catch (InterruptedException ex) {
                // Interrupted or cancelled, silently ignore
            } catch (CpuComparisonException ex) {
                Platform.runLater(() -> {
                    if (!disposed && modal.isOwnedBy(this) && gen == comparisonGeneration.get() && sessionEpoch == com.algorithmstudio.service.remote.ClientSessionCoordinator.getInstance().getGeneration() && !modal.isCancelled()) {
                        modal.setErrorState(ex);
                    }
                });
            } catch (Exception ex) {
                if (ex.getCause() instanceof InterruptedException || Thread.currentThread().isInterrupted()) {
                    return;
                }
                Platform.runLater(() -> {
                    if (!disposed && modal.isOwnedBy(this) && gen == comparisonGeneration.get() && sessionEpoch == com.algorithmstudio.service.remote.ClientSessionCoordinator.getInstance().getGeneration() && !modal.isCancelled()) {
                        modal.setErrorState(new CpuComparisonException(ex.getMessage(), null, ex));
                    }
                });
            }
        });
    }

    public void openCpuSimulationModal() {
        if (com.algorithmstudio.util.AppState.getInstance().isTrial()) {
            com.algorithmstudio.util.TrialLockHelper.showTrialRestrictionDialog();
            return;
        }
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

        CpuSimulationModalController modal = mainController.openCpuSimulationModal(btnCpuSimulate, this);
        if (modal == null) {
            return;
        }
        modal.setOnCancellationListener(this::cancelSimulationTask);
        modal.setLoadingState();

        final long gen = simulationGeneration.incrementAndGet();
        final long sessionEpoch = com.algorithmstudio.service.remote.ClientSessionCoordinator.getInstance().getGeneration();
        if (activeSimulationTask != null && !activeSimulationTask.isDone()) {
            activeSimulationTask.cancel(true);
            activeSimulationTask = null;
        }

        activeSimulationTask = simulationExecutor.submit(() -> {
            try {
                if (disposed || gen != simulationGeneration.get() || Thread.currentThread().isInterrupted() || modal.isCancelled() || !modal.isOwnedBy(this)) {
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

                if (disposed || gen != simulationGeneration.get() || Thread.currentThread().isInterrupted() || modal.isCancelled() || !modal.isOwnedBy(this)) {
                    return;
                }

                CpuSimulationTrace trace = simulationTraceProvider.generateTrace(snapshot);

                if (disposed || gen != simulationGeneration.get() || Thread.currentThread().isInterrupted() || modal.isCancelled() || !modal.isOwnedBy(this)) {
                    return;
                }

                Platform.runLater(() -> {
                    if (!disposed && modal.isOwnedBy(this) && gen == simulationGeneration.get() && sessionEpoch == com.algorithmstudio.service.remote.ClientSessionCoordinator.getInstance().getGeneration() && !modal.isCancelled()) {
                        modal.setReadyState(snapshot, trace);
                    }
                });
            } catch (InterruptedException ex) {
                // Interrupted or cancelled, silently ignore
            } catch (CpuSimulationException ex) {
                Platform.runLater(() -> {
                    if (!disposed && modal.isOwnedBy(this) && gen == simulationGeneration.get() && sessionEpoch == com.algorithmstudio.service.remote.ClientSessionCoordinator.getInstance().getGeneration() && !modal.isCancelled()) {
                        modal.setErrorState(ex);
                    }
                });
            } catch (Exception ex) {
                if (ex.getCause() instanceof InterruptedException || Thread.currentThread().isInterrupted()) {
                    return;
                }
                Platform.runLater(() -> {
                    if (!disposed && modal.isOwnedBy(this) && gen == simulationGeneration.get() && sessionEpoch == com.algorithmstudio.service.remote.ClientSessionCoordinator.getInstance().getGeneration() && !modal.isCancelled()) {
                        modal.setErrorState(new CpuSimulationException(ex.getMessage(), null, ex));
                    }
                });
            }
        });
    }

    public void updateProcessCountFromPayload() {
        if (cpuProcessCount == null) return;
        try {
            if (cpuPayload == null || cpuPayload.isBlank()) {
                cpuProcessCount.setText("—");
                return;
            }
            var data = JsonParser.parseString(cpuPayload);
            if (data.isJsonArray()) {
                cpuProcessCount.setText(String.valueOf(data.getAsJsonArray().size()));
            } else if (data.isJsonObject() && data.getAsJsonObject().has("processes") && data.getAsJsonObject().get("processes").isJsonArray()) {
                cpuProcessCount.setText(String.valueOf(data.getAsJsonObject().getAsJsonArray("processes").size()));
            } else {
                cpuProcessCount.setText("—");
            }
        } catch (Exception ex) {
            cpuProcessCount.setText("—");
        }
    }

    private CpuRequest parsePayload(String payload, String alg, String quantum, String priorityMode,
                                   String q0, String q1, String q2, String boost) throws Exception {
        var request = new com.algorithmstudio.service.input.CpuInputParser().parse(payload, "JSON",
                alg, quantum, priorityMode, q0, q1, q2, boost);
        var errors = validationService.validate(request).stream()
                .filter(d -> d.severity() != com.algorithmstudio.service.input.InputDiagnostic.Severity.WARNING).toList();
        if (!errors.isEmpty()) throw new IllegalArgumentException(errors.get(0).display());
        return request;
    }

    private void applyResponse(CpuResponse res) {
        this.currentResponse = res;

        if (cpuProcessCount != null) cpuProcessCount.setText(String.valueOf(res.getMetrics().size()));
        if (badgeCpuAlg != null) badgeCpuAlg.setText(res.getAlgorithm());

        // Analytical metrics displayed with 2 decimals consistently
        if (valAvgWait != null) valAvgWait.setText(String.format(Locale.US, "%.2f", res.getAvgWait()));
        if (valAvgCompletion != null) valAvgCompletion.setText(String.format(Locale.US, "%.2f", res.getAvgCompletion()));
        if (valThroughput != null) valThroughput.setText(String.format(Locale.US, "%.2f", res.getThroughput()));
        if (valMakespan != null) valMakespan.setText(String.valueOf(res.getMakespan()));

        tableData.setAll(res.getMetrics());
        if (ganttChartPane != null) ganttChartPane.renderGantt(res);
    }

    private void handleExportCsv() {
        if (com.algorithmstudio.util.AppState.getInstance().isTrial()) {
            com.algorithmstudio.util.TrialLockHelper.showTrialRestrictionDialog();
            return;
        }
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

    public String getCanonicalPayload() {
        var data = JsonParser.parseString(cpuPayload != null ? cpuPayload : DEFAULT_PAYLOAD);
        return (data.isJsonArray() ? data : data.getAsJsonObject().get("processes")).toString();
    }

    public java.util.Map<String, Object> getConfigMetadata() {
        java.util.Map<String, Object> meta = new java.util.LinkedHashMap<>();
        meta.put("algorithm", getSelectedAlgorithm());

        String quantumText = txtQuantum != null ? txtQuantum.getText() : null;
        if (quantumText != null && !quantumText.trim().isBlank()) {
            try {
                int q = Integer.parseInt(quantumText.trim());
                if (q <= 0) {
                    throw new IllegalArgumentException("Quantum phải là số nguyên dương lớn hơn 0 (giá trị: " + quantumText + ").");
                }
                meta.put("quantum", q);
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("Giá trị Quantum không hợp lệ: '" + quantumText + "'. Vui lòng nhập số nguyên dương.");
            }
        } else {
            meta.put("quantum", 3);
        }

        meta.put("priorityMode", cmbPriorityMode != null && cmbPriorityMode.getValue() != null ? cmbPriorityMode.getValue() : "Lower number = higher priority");

        meta.put("mlfqQ0", parsePositiveIntOrThrow(txtMlfqQ0, "mlfqQ0", 2));
        meta.put("mlfqQ1", parsePositiveIntOrThrow(txtMlfqQ1, "mlfqQ1", 4));
        meta.put("mlfqQ2", parsePositiveIntOrThrow(txtMlfqQ2, "mlfqQ2", 8));
        meta.put("mlfqBoost", parsePositiveIntOrThrow(txtMlfqBoost, "mlfqBoost", 20));
        return meta;
    }

    private static int parsePositiveIntOrThrow(TextField field, String name, int defaultValue) {
        if (field == null || field.getText() == null || field.getText().trim().isBlank()) {
            return defaultValue;
        }
        String txt = field.getText().trim();
        try {
            int val = Integer.parseInt(txt);
            if (val <= 0) {
                throw new IllegalArgumentException("Tham số " + name + " phải lớn hơn 0 (giá trị: " + txt + ").");
            }
            return val;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Tham số " + name + " không phải số nguyên hợp lệ: '" + txt + "'.");
        }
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
            if (!suppressAlerts) {
                Window owner = btnExportCpu != null && btnExportCpu.getScene() != null ? btnExportCpu.getScene().getWindow() : null;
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
            this.lastLoadError = "Dữ liệu cấu hình CPU trống hoặc không hợp lệ.";
            showAlert(Alert.AlertType.ERROR, "Lỗi nạp dữ liệu", this.lastLoadError);
            return;
        }

        final java.util.Map<String, Object> snapshotMeta = detail.getConfigMetadata() != null
                ? java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(detail.getConfigMetadata()))
                : java.util.Collections.emptyMap();

        String alg = snapshotMeta.containsKey("algorithm") && snapshotMeta.get("algorithm") != null
                ? String.valueOf(snapshotMeta.get("algorithm")).trim() : null;
        Integer quantum = snapshotMeta.containsKey("quantum") && snapshotMeta.get("quantum") instanceof Number n
                ? n.intValue() : null;
        String priorityMode = snapshotMeta.containsKey("priorityMode") && snapshotMeta.get("priorityMode") != null
                ? String.valueOf(snapshotMeta.get("priorityMode")).trim() : null;
        Integer q0 = snapshotMeta.containsKey("mlfqQ0") && snapshotMeta.get("mlfqQ0") instanceof Number n ? n.intValue() : null;
        Integer q1 = snapshotMeta.containsKey("mlfqQ1") && snapshotMeta.get("mlfqQ1") instanceof Number n ? n.intValue() : null;
        Integer q2 = snapshotMeta.containsKey("mlfqQ2") && snapshotMeta.get("mlfqQ2") instanceof Number n ? n.intValue() : null;
        Integer boost = snapshotMeta.containsKey("mlfqBoost") && snapshotMeta.get("mlfqBoost") instanceof Number n ? n.intValue() : null;

        String rawProcesses = snapshotPayload;
        try {
            var elem = com.google.gson.JsonParser.parseString(snapshotPayload);
            if (elem.isJsonObject()) {
                var json = elem.getAsJsonObject();
                if (alg == null && json.has("algorithm") && !json.get("algorithm").isJsonNull()) {
                    alg = json.get("algorithm").getAsString().trim();
                }
                if (quantum == null && json.has("quantum") && !json.get("quantum").isJsonNull() && json.get("quantum").isJsonPrimitive()) {
                    quantum = json.get("quantum").getAsInt();
                }
                if (priorityMode == null && json.has("priorityMode") && !json.get("priorityMode").isJsonNull()) {
                    priorityMode = json.get("priorityMode").getAsString().trim();
                }
                if (q0 == null && json.has("mlfqQ0") && !json.get("mlfqQ0").isJsonNull()) q0 = json.get("mlfqQ0").getAsInt();
                if (q1 == null && json.has("mlfqQ1") && !json.get("mlfqQ1").isJsonNull()) q1 = json.get("mlfqQ1").getAsInt();
                if (q2 == null && json.has("mlfqQ2") && !json.get("mlfqQ2").isJsonNull()) q2 = json.get("mlfqQ2").getAsInt();
                if (boost == null && json.has("mlfqBoost") && !json.get("mlfqBoost").isJsonNull()) boost = json.get("mlfqBoost").getAsInt();
                if (json.has("processes") && json.get("processes").isJsonArray()) {
                    rawProcesses = json.get("processes").toString();
                }
            } else if (!elem.isJsonArray()) {
                this.lastLoadError = "Dữ liệu CPU phải là mảng tiến trình JSON hoặc đối tượng chứa mảng processes.";
                showAlert(Alert.AlertType.ERROR, "Lỗi dữ liệu CPU", this.lastLoadError);
                return;
            }
        } catch (Exception ex) {
            this.lastLoadError = "Định dạng JSON của bộ dữ liệu không hợp lệ: " + ex.getMessage();
            showAlert(Alert.AlertType.ERROR, "Lỗi dữ liệu CPU", this.lastLoadError);
            return;
        }

        final String finalAlg = alg != null && !alg.isBlank() ? alg : "FCFS";
        final int finalQuantum = quantum != null ? quantum : 3;
        final String finalPriorityMode = priorityMode != null && !priorityMode.isBlank() ? priorityMode : "Lower number = higher priority";
        final int finalQ0 = q0 != null ? q0 : 2;
        final int finalQ1 = q1 != null ? q1 : 4;
        final int finalQ2 = q2 != null ? q2 : 8;
        final int finalBoost = boost != null ? boost : 20;

        final String finalProcesses = rawProcesses;

        // Parse and validate BEFORE mutating controller state!
        final com.algorithmstudio.model.CpuRequest parsedReq;
        try {
            var parser = new com.algorithmstudio.service.input.CpuInputParser();
            parsedReq = parser.parse(finalProcesses, "JSON", finalAlg, String.valueOf(finalQuantum), finalPriorityMode,
                    String.valueOf(finalQ0), String.valueOf(finalQ1), String.valueOf(finalQ2), String.valueOf(finalBoost));
        } catch (Exception ex) {
            this.lastLoadError = "Không thể phân tích dữ liệu CPU: " + ex.getMessage();
            showAlert(Alert.AlertType.ERROR, "Lỗi dữ liệu CPU", this.lastLoadError);
            return;
        }

        this.lastLoadError = null;
        cancelPendingTasks();
        programmaticUpdate = true;
        try {
            this.cpuPayload = rawProcesses;
            selectAlgorithm(finalAlg);
            if (txtQuantum != null) txtQuantum.setText(String.valueOf(finalQuantum));
            if (cmbPriorityMode != null) cmbPriorityMode.setValue(finalPriorityMode);
            if (txtMlfqQ0 != null) txtMlfqQ0.setText(String.valueOf(finalQ0));
            if (txtMlfqQ1 != null) txtMlfqQ1.setText(String.valueOf(finalQ1));
            if (txtMlfqQ2 != null) txtMlfqQ2.setText(String.valueOf(finalQ2));
            if (txtMlfqBoost != null) txtMlfqBoost.setText(String.valueOf(finalBoost));
            updateParamContainers();
            updateProcessCountFromPayload();

            tableData.clear();
            for (var p : parsedReq.getProcesses()) {
                tableData.add(new ProcessMetric(p.getName(), p.getArrival(), p.getBurst(), p.getPriority(), 0, 0));
            }
            if (cpuProcessCount != null) cpuProcessCount.setText(String.valueOf(parsedReq.getProcesses().size()));
            if (valAvgWait != null) valAvgWait.setText("—");
            if (valAvgCompletion != null) valAvgCompletion.setText("—");
            if (valThroughput != null) valThroughput.setText("—");
            if (valMakespan != null) valMakespan.setText("—");
            if (ganttChartPane != null) ganttChartPane.renderGantt(null);
            this.currentResponse = null;
        } finally {
            programmaticUpdate = false;
        }

        if (datasetCoordinator != null) {
            datasetCoordinator.bindDataset(detail);
        }
    }

    public void selectAlgorithm(String alg) {
        if (alg == null) return;
        String upper = alg.trim().toUpperCase();
        if (upper.contains("FCFS") && btnAlgFcfs != null) btnAlgFcfs.setSelected(true);
        else if (upper.contains("SJF") && btnAlgSjf != null) btnAlgSjf.setSelected(true);
        else if (upper.contains("PRIORITY") && btnAlgPriority != null) btnAlgPriority.setSelected(true);
        else if ((upper.contains("RR") || upper.contains("ROUND")) && btnAlgRr != null) btnAlgRr.setSelected(true);
        else if (upper.contains("SRTF") && btnAlgSrtf != null) btnAlgSrtf.setSelected(true);
        else if (upper.contains("MLFQ") && btnAlgMlfq != null) btnAlgMlfq.setSelected(true);
    }

    public WorkspaceDatasetCoordinator getDatasetCoordinator() {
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

    public boolean isSuppressAlertsForTesting() {
        return suppressAlerts;
    }

    private void updateDatasetSyncUi(WorkspaceDatasetCoordinator coordinator) {
        if (datasetSyncBox == null) return;
        if (!coordinator.hasActiveDataset()) {
            datasetSyncBox.setVisible(false);
            datasetSyncBox.setManaged(false);
            return;
        }

        datasetSyncBox.setVisible(true);
        datasetSyncBox.setManaged(true);

        WorkspaceDatasetCoordinator.SaveStatus status = coordinator.getStatus();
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
            boolean showRetry = (status == WorkspaceDatasetCoordinator.SaveStatus.FAILED);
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
        Window window = btnExportCpu != null && btnExportCpu.getScene() != null ? btnExportCpu.getScene().getWindow() : null;
        datasetCoordinator.showSaveAsCopyDialog(window, getCanonicalPayload(), getConfigMetadata(), () -> {
            // Successfully created and bound copy
        });
    }

    private boolean suppressAlerts = false;
    private String lastLoadError = null;

    public void setSuppressAlertsForTesting(boolean suppress) {
        this.suppressAlerts = suppress;
        if (datasetCoordinator != null) {
            datasetCoordinator.setSuppressAlertsForTesting(suppress);
        }
    }
    public String getLastLoadError() { return lastLoadError; }

    private void showAlert(Alert.AlertType type, String title, String msg) {
        if (suppressAlerts) {
            return;
        }
        javafx.stage.Window owner = btnExportCpu != null && btnExportCpu.getScene() != null
                ? btnExportCpu.getScene().getWindow()
                : null;
        Alert alert = com.algorithmstudio.util.DialogHelper.createAlert(type, title, null, msg, owner);
        alert.show();
    }

    public InspectorCollapseHelper getCollapseHelper() {
        return collapseHelper;
    }
}
