package com.algorithmstudio.controller;

import com.algorithmstudio.component.FloatingLabelHelper;

import com.algorithmstudio.component.CpuReplayGanttPane;
import com.algorithmstudio.service.cpu.CpuSimulationEvent;
import com.algorithmstudio.service.cpu.CpuSimulationException;
import com.algorithmstudio.service.cpu.CpuSimulationProcessStatus;
import com.algorithmstudio.service.cpu.CpuSimulationSnapshot;
import com.algorithmstudio.service.cpu.CpuSimulationTrace;
import com.algorithmstudio.service.cpu.replay.CpuProcessInterpolationRecord;
import com.algorithmstudio.service.cpu.replay.CpuReplaySession;
import com.algorithmstudio.service.cpu.replay.CpuReplayState;
import com.algorithmstudio.service.cpu.replay.CpuReplayView;
import com.algorithmstudio.util.IconHelper;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.*;
import javafx.util.Duration;

import java.net.URL;
import java.util.*;

/**
 * Controller for Step-by-Step CPU Simulation Modal (ANIM-CPU-03).
 *
 * <p>Key specifications:
 * <ul>
 *   <li>Dedicated worker daemon calculates trace; modal opens immediately in LOADING state without autoplay.</li>
 *   <li>Ready state initializes pure CpuReplaySession at Frame 0, speed 1.0x.</li>
 *   <li>Visualizes executed prefix + smooth growing block with playhead in CpuReplayGanttPane.</li>
 *   <li>Persistent virtualized ListView queue components (one Ready Queue / three MLFQ Q0/Q1/Q2).</li>
 *   <li>Queue contents and milestone explanations update strictly when frame index changes, not per interpolation tick.</li>
 *   <li>Current running / remaining quantum label updates on each interpolation tick.</li>
 *   <li>Virtualized process status TableView with stable row identities and persistent scroll position.</li>
 *   <li>CT/WT/TAT/RT metrics display '—' until process status is COMPLETED.</li>
 *   <li>Final simulation statistics visible strictly in state FINISHED.</li>
 *   <li>Responsive 900px breakpoint for side-by-side vs stacked layout based on actual measured card container width.</li>
 *   <li>Idempotent cleanup and cancellation stopping Timeline, closing session, and clearing listeners.</li>
 *   <li>Accessible Tab / Shift+Tab keyboard cycling and Escape key dismissal.</li>
 * </ul>
 */
public class CpuSimulationModalController implements Initializable {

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
    @FXML private Label lblSimTime;
    @FXML private Label lblStepIndex;
    @FXML private Label lblCpuStatus;
    @FXML private Label badgePlaybackState;

    // Gantt Container
    @FXML private StackPane ganttReplayContainer;
    @FXML private Button btnReturnToRunning;
    private final CpuReplayGanttPane replayGanttPane = new CpuReplayGanttPane();

    // Middle Cards Container
    @FXML private VBox cardsContainer;
    @FXML private VBox cardQueues;
    @FXML private Label lblQueuesTitle;
    @FXML private Label lblQueuesSub;
    @FXML private Label lblRunningQuantumInfo;
    @FXML private VBox boxQueueContent;

    // Persistent Virtualized Queue ListViews
    private final ListView<String> listReadyQueue = new ListView<>();
    private final ListView<String> listMlfqQ0 = new ListView<>();
    private final ListView<String> listMlfqQ1 = new ListView<>();
    private final ListView<String> listMlfqQ2 = new ListView<>();
    private final VBox mlfqQueuesBox = new VBox(6);

    @FXML private VBox cardProcessTable;
    @FXML private TableView<SimulationProcessRow> tableProcesses;
    @FXML private TableColumn<SimulationProcessRow, String> colName;
    @FXML private TableColumn<SimulationProcessRow, Integer> colArrival;
    @FXML private TableColumn<SimulationProcessRow, Integer> colBurst;
    @FXML private TableColumn<SimulationProcessRow, String> colRemaining;
    @FXML private TableColumn<SimulationProcessRow, CpuSimulationProcessStatus> colStatus;
    @FXML private TableColumn<SimulationProcessRow, String> colConfig;
    @FXML private TableColumn<SimulationProcessRow, String> colCT;
    @FXML private TableColumn<SimulationProcessRow, String> colWT;
    @FXML private TableColumn<SimulationProcessRow, String> colTAT;
    @FXML private TableColumn<SimulationProcessRow, String> colRT;

    // Milestone Explanations
    @FXML private VBox cardExplanations;
    @FXML private ListView<String> listExplanations;

    // Final Statistics (Finished only)
    @FXML private VBox cardFinalStats;
    @FXML private Label lblFinalAvgWait;
    @FXML private Label lblFinalAvgTat;
    @FXML private Label lblFinalAvgRt;
    @FXML private Label lblFinalMakespan;
    @FXML private Label lblFinalThroughput;

    // Footer Controls
    @FXML private HBox modalFooter;
    @FXML private Button btnPrev;
    @FXML private Button btnPlayPause;
    @FXML private Button btnNext;
    @FXML private Button btnReset;
    @FXML private ComboBox<String> cmbSpeed;
    @FXML private Label lblFooterHint;
    @FXML private Button btnModalClose;

    // Lifecycle & Session State
    private volatile boolean cancelled = false;
    private Object owner;
    private Runnable onCloseCallback;
    private Runnable onCancellationListener;

    private CpuSimulationSnapshot currentSnapshot;
    private CpuSimulationTrace currentTrace;
    private CpuReplaySession session;
    private Timeline playbackTimeline;

    private final ObservableList<SimulationProcessRow> processRows = FXCollections.observableArrayList();
    private final Map<String, SimulationProcessRow> rowMap = new HashMap<>();

    private int lastRenderedFrameIndex = -1;
    private CpuReplayState lastRenderedState = null;
    private double lastKnownBodyWidth = 880.0;
    private Boolean currentIsHorizontal = null;

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        // Setup Header & Close Icons
        if (iconModalHead != null) {
            iconModalHead.getChildren().setAll(IconHelper.createIcon("play", 18, "icon-primary"));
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

        // Install Gantt Component
        if (ganttReplayContainer != null) {
            ganttReplayContainer.getChildren().setAll(replayGanttPane);
        }

        // Setup Return to Running Button
        if (btnReturnToRunning != null) {
            btnReturnToRunning.setOnAction(e -> handleReturnToRunning());
            btnReturnToRunning.setTooltip(new Tooltip("Quay lại vị trí tiến trình đang chạy và bật tự cuộn"));
            btnReturnToRunning.setAccessibleText("Về vị trí đang chạy và tiếp tục tự cuộn");
            btnReturnToRunning.setVisible(false);
            btnReturnToRunning.setManaged(false);
        }
        replayGanttPane.followPlayheadProperty().addListener((obs, oldVal, newVal) -> updateReturnButtonVisibility());

        // Setup Persistent Virtualized Queue Views
        setupQueueComponents();

        // Setup Speed ComboBox (0.5x, 1.0x, 2.0x)
        if (cmbSpeed != null) {
            cmbSpeed.getItems().setAll("0.5×", "1.0×", "2.0×");
            cmbSpeed.setValue("1.0×");
            FloatingLabelHelper.wrap(cmbSpeed, "Tốc độ");
            cmbSpeed.setOnAction(e -> {
                if (session != null) {
                    double speedVal = parseSpeed(cmbSpeed.getValue());
                    session.setSpeed(speedVal);
                    updateView(session.getView());
                }
            });
        }

        // Setup Control Buttons Actions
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

        // Setup Table Columns & Properties
        setupTableColumns();

        // Responsive Body Width Listener (Actual Inner Card-Grid Body Width)
        if (cardsContainer != null) {
            cardsContainer.widthProperty().addListener((obs, oldW, newW) -> {
                if (newW != null && newW.doubleValue() > 0) {
                    lastKnownBodyWidth = newW.doubleValue();
                    updateResponsiveLayout(lastKnownBodyWidth);
                }
            });
        }

        // Keyboard Navigation (Tab / Shift+Tab cycling & Escape)
        setupKeyboardNavigation();

        // Initialize monotonic ~50ms Timeline
        initTimeline();

        // Default to loading state
        setLoadingState();
    }

    private void setupQueueComponents() {
        listReadyQueue.getStyleClass().add("simulation-queue-list");
        listReadyQueue.setPrefHeight(120);
        listReadyQueue.setMinHeight(80);

        listMlfqQ0.getStyleClass().add("simulation-queue-list");
        listMlfqQ0.setPrefHeight(70);
        listMlfqQ1.getStyleClass().add("simulation-queue-list");
        listMlfqQ1.setPrefHeight(70);
        listMlfqQ2.getStyleClass().add("simulation-queue-list");
        listMlfqQ2.setPrefHeight(70);

        mlfqQueuesBox.getChildren().setAll(
                new Label("Mức Q0:"), listMlfqQ0,
                new Label("Mức Q1:"), listMlfqQ1,
                new Label("Mức Q2:"), listMlfqQ2
        );
    }

    private void initTimeline() {
        playbackTimeline = new Timeline(new KeyFrame(Duration.millis(50), e -> {
            if (session != null && session.getState() == CpuReplayState.PLAYING) {
                session.tick();
                updateView(session.getView());
                if (session.getState() == CpuReplayState.FINISHED) {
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
        if (session.getState() == CpuReplayState.PLAYING) {
            session.pause();
            stopTimeline();
        } else if (session.getView().canPlay()) {
            session.play();
            startTimeline();
        }
        updateView(session.getView());
    }

    private void handleReturnToRunning() {
        replayGanttPane.returnToRunning();
        updateReturnButtonVisibility();
    }

    public void updateReturnButtonVisibility() {
        if (btnReturnToRunning == null) return;
        boolean hasTrace = (currentTrace != null && session != null);
        boolean isReadyOrActive = (readyScrollPane != null && readyScrollPane.isVisible());
        boolean isManual = !replayGanttPane.isFollowPlayhead();
        boolean show = hasTrace && isReadyOrActive && isManual;
        btnReturnToRunning.setVisible(show);
        btnReturnToRunning.setManaged(show);
    }

    private void handleStepNext() {
        if (session == null || !session.getView().canStepNext()) return;
        stopTimeline();
        session.stepNext();
        updateView(session.getView());
        replayGanttPane.revealStepPlayhead();
    }

    private void handleStepPrevious() {
        if (session == null || !session.getView().canStepPrevious()) return;
        stopTimeline();
        session.stepPrevious();
        updateView(session.getView());
        replayGanttPane.revealStepPlayhead();
    }

    private void handleReset() {
        if (session == null || !session.getView().canReset()) return;
        stopTimeline();
        session.reset();
        replayGanttPane.resetToBeginning();
        updateView(session.getView());
        updateReturnButtonVisibility();
    }

    private double parseSpeed(String label) {
        if (label == null) return 1.0;
        if (label.contains("0.5")) return 0.5;
        if (label.contains("2.0") || label.contains("2")) return 2.0;
        return 1.0;
    }

    // =========================================================================
    // State Transitions: Loading / Error / Ready
    // =========================================================================

    public void setLoadingState() {
        dispose();
        this.cancelled = false;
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
            lblModalSubtitle.setText("Đang khởi tạo phiên mô phỏng...");
        }

        // Disable playback buttons while loading
        disableFooterControls();
    }

    public void setErrorState(Throwable error) {
        dispose();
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
        String guidance = "Vui lòng kiểm tra lại dữ liệu đầu vào hoặc cấu hình của thuật toán được chọn.";

        if (error instanceof CpuSimulationException simEx) {
            if (simEx.getField() != null && !simEx.getField().isBlank()) {
                guidance = "Lỗi tại tham số: '" + simEx.getField() + "'. Vui lòng điều chỉnh giá trị hợp lệ trước khi mô phỏng.";
            }
        }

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
    }

    public void setReadyState(CpuSimulationSnapshot snapshot, CpuSimulationTrace trace) {
        this.currentSnapshot = Objects.requireNonNull(snapshot, "Snapshot không được null.");
        this.currentTrace = Objects.requireNonNull(trace, "Trace không được null.");

        // Clean any old session
        if (this.session != null) {
            this.session.close();
            this.session = null;
        }

        this.lastRenderedFrameIndex = -1;
        this.lastRenderedState = null;

        // Initialize pure replay session at Frame 0, default speed 1.0x, no autoplay
        this.session = new CpuReplaySession(trace);
        if (cmbSpeed != null) {
            cmbSpeed.setValue("1.0×");
        }

        // Initialize Replay Gantt Chart
        replayGanttPane.setTrace(trace);

        // Update Header Subtitle
        String alg = snapshot.getAlgorithm();
        int pCount = snapshot.getProcessCount();
        String configStr = switch (alg) {
            case "RR" -> "q=" + snapshot.getQuantum();
            case "Priority" -> "Chế độ: " + snapshot.getPriorityMode();
            case "MLFQ" -> "Q0=" + snapshot.getMlfqQ0() + ", Q1=" + snapshot.getMlfqQ1() + ", Q2=" + snapshot.getMlfqQ2() + ", Boost=" + snapshot.getMlfqBoost();
            default -> "Mặc định";
        };
        if (lblModalSubtitle != null) {
            lblModalSubtitle.setText(alg + " • " + pCount + " tiến trình • " + configStr);
        }

        // Install queue views into container once
        boolean isMlfq = "MLFQ".equalsIgnoreCase(alg);
        if (boxQueueContent != null) {
            boxQueueContent.getChildren().setAll(isMlfq ? mlfqQueuesBox : listReadyQueue);
        }
        if (lblQueuesTitle != null) {
            lblQueuesTitle.setText(isMlfq ? "Hàng đợi MLFQ (3 mức)" : "Hàng đợi sẵn sàng (Ready Queue)");
        }
        if (lblQueuesSub != null) {
            lblQueuesSub.setText(isMlfq ? "Thứ tự ưu tiên Q0 → Q1 → Q2 • FIFO mỗi hàng" : "Thứ tự các tiến trình đang chờ được cấp CPU");
        }

        // Initialize Table Process Rows once to preserve item identities
        initProcessRows(snapshot);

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

        // Initial view render at Frame 0
        updateView(session.getView());
        updateReturnButtonVisibility();

        // Focus close button initially
        Platform.runLater(this::requestFocusInitial);
    }

    private void initProcessRows(CpuSimulationSnapshot snapshot) {
        processRows.clear();
        rowMap.clear();

        for (CpuSimulationSnapshot.SnapshotProcess p : snapshot.getSnapshotProcesses()) {
            SimulationProcessRow row = new SimulationProcessRow(
                    p.name(),
                    p.arrival(),
                    p.burst(),
                    p.priority()
            );
            processRows.add(row);
            rowMap.put(p.name(), row);
        }

        if (tableProcesses != null) {
            tableProcesses.setItems(processRows);
        }
    }

    // =========================================================================
    // View Synchronization on Tick / Milestone
    // =========================================================================

    public void updateView(CpuReplayView view) {
        if (view == null) return;

        int frameIdx = view.getCurrentFrameIndex();
        boolean milestoneChanged = (frameIdx != lastRenderedFrameIndex);

        // 1. Overview Bar (t advances per tick, badge state changes on state transition)
        double tSim = view.getSimulatedTime();
        String formattedTSim = String.format(Locale.US, (tSim == (long) tSim) ? "%.0f" : "%.1f", tSim);
        if (lblSimTime != null) {
            lblSimTime.setText("t = " + formattedTSim);
        }
        if (lblStepIndex != null) {
            lblStepIndex.setText("Mốc " + frameIdx + " / " + view.getLastFrameIndex());
        }
        if (lblCpuStatus != null) {
            if (view.isIdle()) {
                lblCpuStatus.setText("Rảnh rỗi (IDLE)");
            } else {
                lblCpuStatus.setText("Đang chạy (" + view.getRunningProcess() + ")");
            }
        }

        // State badge: update text and style only when state actually changed
        CpuReplayState st = view.getState();
        if (badgePlaybackState != null && st != lastRenderedState) {
            badgePlaybackState.getStyleClass().removeAll("state-ready", "state-playing", "state-paused", "state-finished");
            badgePlaybackState.setText(st.getVietnameseLabel());
            badgePlaybackState.getStyleClass().add("state-" + st.name().toLowerCase(Locale.ROOT));
        }

        // 2. Gantt Chart (updates fractional block & playhead)
        replayGanttPane.updateView(view);

        // 3. Queues Card:
        // - Queue membership updates ONLY on milestone frame changes
        // - Running queue / remaining quantum updates every tick
        renderQueues(view, milestoneChanged);

        // 4. Process Table (in-place row property updates preserve scroll position)
        renderTableRows(view);

        // 5. Milestone Explanations (updates ONLY on milestone frame changes to preserve scroll)
        if (milestoneChanged) {
            renderExplanations(view);
        }

        // 6. Final Statistics (Visible strictly in FINISHED state)
        if (cardFinalStats != null) {
            boolean isFinished = (st == CpuReplayState.FINISHED);
            cardFinalStats.setVisible(isFinished);
            cardFinalStats.setManaged(isFinished);
            if (isFinished) {
                if (lblFinalAvgWait != null) lblFinalAvgWait.setText(String.format(Locale.US, "%.2f", view.getAvgWaitOrThrow()));
                if (lblFinalAvgTat != null) lblFinalAvgTat.setText(String.format(Locale.US, "%.2f", view.getAvgTurnaroundOrThrow()));
                if (lblFinalAvgRt != null) lblFinalAvgRt.setText(String.format(Locale.US, "%.2f", view.getAvgResponseOrThrow()));
                if (lblFinalMakespan != null) lblFinalMakespan.setText(String.valueOf(view.getMakespanOrThrow()));
                if (lblFinalThroughput != null) lblFinalThroughput.setText(String.format(Locale.US, "%.2f", view.getThroughputOrThrow()));
            }
        }

        // 7. Footer Controls Capabilities & Labels
        updateControlButtons(view);
        updateReturnButtonVisibility();

        this.lastRenderedFrameIndex = frameIdx;
        this.lastRenderedState = st;
    }

    private void renderQueues(CpuReplayView view, boolean milestoneChanged) {
        String alg = currentSnapshot != null ? currentSnapshot.getAlgorithm() : "RR";
        boolean isMlfq = "MLFQ".equalsIgnoreCase(alg);

        // Update queue list items only when milestone frame changed
        if (milestoneChanged) {
            if (isMlfq) {
                List<List<String>> mlfq = view.getMlfqQueues();
                listMlfqQ0.getItems().setAll((mlfq != null && !mlfq.isEmpty()) ? mlfq.get(0) : Collections.emptyList());
                listMlfqQ1.getItems().setAll((mlfq != null && mlfq.size() > 1) ? mlfq.get(1) : Collections.emptyList());
                listMlfqQ2.getItems().setAll((mlfq != null && mlfq.size() > 2) ? mlfq.get(2) : Collections.emptyList());
            } else {
                List<String> readyQ = view.getReadyQueue();
                listReadyQueue.getItems().setAll(readyQ != null ? readyQ : Collections.emptyList());
            }
        }

        // Running process info updates every tick
        if (lblRunningQuantumInfo != null) {
            if (view.isIdle()) {
                lblRunningQuantumInfo.setText("CPU rảnh rỗi (IDLE)");
            } else {
                CpuProcessInterpolationRecord runningRec = view.getProcessStates().get(view.getRunningProcess());
                if (runningRec != null) {
                    if (isMlfq) {
                        lblRunningQuantumInfo.setText(String.format(Locale.US,
                                "Đang chạy: %s tại Hàng Q%d • Quantum còn lại: %.1f",
                                runningRec.name(), runningRec.currentQueue(), runningRec.remainingQuantum()));
                    } else if ("RR".equalsIgnoreCase(alg)) {
                        lblRunningQuantumInfo.setText(String.format(Locale.US,
                                "Đang chạy: %s • Quantum còn lại: %.1f",
                                runningRec.name(), runningRec.remainingQuantum()));
                    } else {
                        lblRunningQuantumInfo.setText("Đang chạy: " + runningRec.name());
                    }
                }
            }
        }
    }

    private void renderTableRows(CpuReplayView view) {
        Map<String, CpuProcessInterpolationRecord> states = view.getProcessStates();
        String alg = currentSnapshot != null ? currentSnapshot.getAlgorithm() : "RR";
        boolean isMlfq = "MLFQ".equalsIgnoreCase(alg);
        boolean isPriority = "Priority".equalsIgnoreCase(alg);

        for (SimulationProcessRow row : processRows) {
            CpuProcessInterpolationRecord rec = states.get(row.getName());
            if (rec != null) {
                row.setRemaining(String.format(Locale.US, "%.1f", rec.remainingBurst()));
                row.setStatus(rec.status());

                if (isMlfq) {
                    row.setConfig(String.format(Locale.US, "Q%d (q: %.1f)", rec.currentQueue(), rec.remainingQuantum()));
                } else if (isPriority) {
                    row.setConfig("Ưu tiên: " + rec.priority());
                } else {
                    row.setConfig("—");
                }

                // CT/WT/TAT/RT: hidden ('—') until status is COMPLETED
                if (rec.hasCompletionMetrics()) {
                    row.setCt(String.valueOf(rec.rawCompletionTime()));
                    row.setWt(String.valueOf(rec.getWaitingTime().orElse(0)));
                    row.setTat(String.valueOf(rec.getTurnaroundTime().orElse(0)));
                    row.setRt(String.valueOf(rec.getResponseTime().orElse(0)));
                } else {
                    row.setCt("—");
                    row.setWt("—");
                    row.setTat("—");
                    row.setRt("—");
                }
            }
        }
    }

    private void renderExplanations(CpuReplayView view) {
        if (listExplanations == null) return;

        List<CpuSimulationEvent> events = view.getCurrentEvents();
        List<String> descriptions = new ArrayList<>();

        if (events == null || events.isEmpty()) {
            descriptions.add("Mốc khởi tạo ban đầu (Frame 0): trước khi tiếp nhận các tiến trình tại t = 0.");
        } else {
            for (CpuSimulationEvent ev : events) {
                if (ev.reason() != null && ev.reason().getDescription() != null) {
                    descriptions.add(ev.reason().getDescription());
                } else {
                    descriptions.add(String.format(Locale.US, "[%s] Sự kiện: %s (tiến trình: %s)",
                            ev.timestamp(), ev.type(), ev.processName()));
                }
            }
        }

        listExplanations.getItems().setAll(descriptions);
    }

    private void updateControlButtons(CpuReplayView view) {
        CpuReplayState st = view.getState();
        boolean canPlay = view.canPlay();
        boolean canPause = view.canPause();

        if (btnPlayPause != null) {
            btnPlayPause.setDisable(!canPlay && !canPause);

            if (st != lastRenderedState) {
                switch (st) {
                    case READY -> {
                        btnPlayPause.setText("Bắt đầu");
                        btnPlayPause.setGraphic(IconHelper.createIcon("play", 14, "icon-white"));
                    }
                    case PLAYING -> {
                        btnPlayPause.setText("Tạm dừng");
                        btnPlayPause.setGraphic(null);
                    }
                    case PAUSED -> {
                        btnPlayPause.setText("Tiếp tục");
                        btnPlayPause.setGraphic(IconHelper.createIcon("play", 14, "icon-white"));
                    }
                    case FINISHED -> {
                        btnPlayPause.setText("Hoàn tất");
                        btnPlayPause.setGraphic(null);
                    }
                }
            }
        }

        if (btnNext != null) {
            btnNext.setDisable(!view.canStepNext());
        }
        if (btnPrev != null) {
            btnPrev.setDisable(!view.canStepPrevious());
        }
        if (btnReset != null) {
            btnReset.setDisable(!view.canReset());
        }
    }

    // =========================================================================
    // Table Setup
    // =========================================================================

    private void setupTableColumns() {
        if (colName != null) {
            colName.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().getName()));
            colName.setCellFactory(col -> new TableCell<>() {
                @Override
                protected void updateItem(String item, boolean empty) {
                    super.updateItem(item, empty);
                    if (empty || item == null) {
                        setText(null);
                    } else {
                        setText(item);
                        getStyleClass().add("table-cell-left");
                    }
                }
            });
        }

        if (colArrival != null) {
            colArrival.setCellValueFactory(data -> new SimpleObjectProperty<>(data.getValue().getArrival()));
            colArrival.setCellFactory(col -> new TableCell<>() {
                @Override
                protected void updateItem(Integer item, boolean empty) {
                    super.updateItem(item, empty);
                    if (empty || item == null) {
                        setText(null);
                    } else {
                        setText(String.valueOf(item));
                        getStyleClass().add("table-cell-right");
                    }
                }
            });
        }

        if (colBurst != null) {
            colBurst.setCellValueFactory(data -> new SimpleObjectProperty<>(data.getValue().getBurst()));
            colBurst.setCellFactory(col -> new TableCell<>() {
                @Override
                protected void updateItem(Integer item, boolean empty) {
                    super.updateItem(item, empty);
                    if (empty || item == null) {
                        setText(null);
                    } else {
                        setText(String.valueOf(item));
                        getStyleClass().add("table-cell-right");
                    }
                }
            });
        }

        if (colRemaining != null) {
            colRemaining.setCellValueFactory(data -> data.getValue().remainingProperty());
            colRemaining.setCellFactory(col -> new TableCell<>() {
                @Override
                protected void updateItem(String item, boolean empty) {
                    super.updateItem(item, empty);
                    if (empty || item == null) {
                        setText(null);
                    } else {
                        setText(item);
                        getStyleClass().add("table-cell-right");
                    }
                }
            });
        }

        if (colStatus != null) {
            colStatus.setCellValueFactory(data -> data.getValue().statusProperty());
            colStatus.setCellFactory(col -> new TableCell<>() {
                @Override
                protected void updateItem(CpuSimulationProcessStatus item, boolean empty) {
                    super.updateItem(item, empty);
                    if (empty || item == null) {
                        setText(null);
                        setGraphic(null);
                    } else {
                        Label badge = new Label(item.getVietnameseLabel());
                        String cssClass = switch (item) {
                            case NOT_ARRIVED -> "badge-status-not-arrived";
                            case READY -> "badge-status-ready";
                            case RUNNING -> "badge-status-running";
                            case COMPLETED -> "badge-status-completed";
                        };
                        badge.getStyleClass().add(cssClass);
                        HBox box = new HBox(badge);
                        box.setAlignment(Pos.CENTER);
                        setGraphic(box);
                        setText(null);
                    }
                }
            });
        }

        if (colConfig != null) {
            colConfig.setCellValueFactory(data -> data.getValue().configProperty());
            colConfig.setCellFactory(col -> new TableCell<>() {
                @Override
                protected void updateItem(String item, boolean empty) {
                    super.updateItem(item, empty);
                    if (empty || item == null) {
                        setText(null);
                    } else {
                        setText(item);
                        getStyleClass().add("table-cell-center");
                    }
                }
            });
        }

        if (colCT != null) {
            colCT.setCellValueFactory(data -> data.getValue().ctProperty());
            colCT.setCellFactory(col -> new TableCell<>() {
                @Override
                protected void updateItem(String item, boolean empty) {
                    super.updateItem(item, empty);
                    if (empty || item == null) {
                        setText(null);
                    } else {
                        setText(item);
                        getStyleClass().add("table-cell-right");
                    }
                }
            });
        }

        if (colWT != null) {
            colWT.setCellValueFactory(data -> data.getValue().wtProperty());
            colWT.setCellFactory(col -> new TableCell<>() {
                @Override
                protected void updateItem(String item, boolean empty) {
                    super.updateItem(item, empty);
                    if (empty || item == null) {
                        setText(null);
                    } else {
                        setText(item);
                        getStyleClass().add("table-cell-right");
                    }
                }
            });
        }

        if (colTAT != null) {
            colTAT.setCellValueFactory(data -> data.getValue().tatProperty());
            colTAT.setCellFactory(col -> new TableCell<>() {
                @Override
                protected void updateItem(String item, boolean empty) {
                    super.updateItem(item, empty);
                    if (empty || item == null) {
                        setText(null);
                    } else {
                        setText(item);
                        getStyleClass().add("table-cell-right");
                    }
                }
            });
        }

        if (colRT != null) {
            colRT.setCellValueFactory(data -> data.getValue().rtProperty());
            colRT.setCellFactory(col -> new TableCell<>() {
                @Override
                protected void updateItem(String item, boolean empty) {
                    super.updateItem(item, empty);
                    if (empty || item == null) {
                        setText(null);
                    } else {
                        setText(item);
                        getStyleClass().add("table-cell-right");
                    }
                }
            });
        }

        if (tableProcesses != null) {
            tableProcesses.setSelectionModel(null);
            tableProcesses.setFixedCellSize(34.0);
            tableProcesses.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        }
    }

    // =========================================================================
    // Responsive Layout Management
    // =========================================================================

    public void updateResponsiveLayout(double innerWidth) {
        if (cardsContainer == null || cardQueues == null || cardProcessTable == null) {
            return;
        }

        boolean horizontal = innerWidth >= 900.0;
        if (currentIsHorizontal != null && currentIsHorizontal == horizontal) {
            return;
        }
        currentIsHorizontal = horizontal;

        cardsContainer.getChildren().clear();

        GridPane grid = new GridPane();
        grid.setMaxWidth(Double.MAX_VALUE);

        if (horizontal) {
            grid.setHgap(14.0);
            grid.setVgap(0.0);

            ColumnConstraints colQueues = new ColumnConstraints();
            colQueues.setPercentWidth(38.0);
            colQueues.setHgrow(Priority.ALWAYS);

            ColumnConstraints colTable = new ColumnConstraints();
            colTable.setPercentWidth(62.0);
            colTable.setHgrow(Priority.ALWAYS);

            grid.getColumnConstraints().setAll(colQueues, colTable);

            cardQueues.setMinWidth(0);
            cardQueues.setMaxWidth(Double.MAX_VALUE);
            cardProcessTable.setMinWidth(0);
            cardProcessTable.setMaxWidth(Double.MAX_VALUE);

            GridPane.setConstraints(cardQueues, 0, 0);
            GridPane.setConstraints(cardProcessTable, 1, 0);
            GridPane.setFillWidth(cardQueues, true);
            GridPane.setFillWidth(cardProcessTable, true);
            GridPane.setFillHeight(cardQueues, true);
            GridPane.setFillHeight(cardProcessTable, true);

            grid.getChildren().addAll(cardQueues, cardProcessTable);
        } else {
            grid.setHgap(0.0);
            grid.setVgap(14.0);

            ColumnConstraints colFull = new ColumnConstraints();
            colFull.setPercentWidth(100.0);
            colFull.setHgrow(Priority.ALWAYS);

            grid.getColumnConstraints().setAll(colFull);

            cardQueues.setMinWidth(0);
            cardQueues.setMaxWidth(Double.MAX_VALUE);
            cardProcessTable.setMinWidth(0);
            cardProcessTable.setMaxWidth(Double.MAX_VALUE);

            GridPane.setConstraints(cardQueues, 0, 0);
            GridPane.setConstraints(cardProcessTable, 0, 1);
            GridPane.setFillWidth(cardQueues, true);
            GridPane.setFillWidth(cardProcessTable, true);

            grid.getChildren().addAll(cardQueues, cardProcessTable);
        }

        cardsContainer.getChildren().add(grid);
    }

    public void updateModalDimensions(double windowWidth, double windowHeight) {
        if (modalRoot == null) return;

        double targetWidth;
        if (windowWidth <= 1024) {
            targetWidth = windowWidth * 0.92;
        } else {
            targetWidth = Math.max(940, Math.min(1180, windowWidth * 0.74));
        }
        targetWidth = Math.min(targetWidth, windowWidth * 0.96);

        double targetHeight;
        if (windowHeight <= 720) {
            targetHeight = windowHeight * 0.92;
        } else {
            targetHeight = Math.max(640, Math.min(840, windowHeight * 0.82));
        }
        targetHeight = Math.min(targetHeight, windowHeight * 0.96);

        modalRoot.setMinWidth(targetWidth);
        modalRoot.setPrefWidth(targetWidth);
        modalRoot.setMaxWidth(targetWidth);

        modalRoot.setMinHeight(targetHeight);
        modalRoot.setPrefHeight(targetHeight);
        modalRoot.setMaxHeight(targetHeight);

        // Responsive layout breakpoint is driven by actual measured card container width,
        // which triggers automatically via cardsContainer.widthProperty listener.
    }

    // =========================================================================
    // Keyboard Navigation & Focus
    // =========================================================================

    private void setupKeyboardNavigation() {
        if (modalRoot == null) return;

        modalRoot.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() == KeyCode.ESCAPE) {
                handleClose();
                event.consume();
                return;
            }

            // SPACE shortcut toggles Play/Pause when focus is not on a Button or ComboBox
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

        // Ready / Playing / Paused / Finished: all visible enabled interactables
        if (btnCloseHeader != null && !btnCloseHeader.isDisable()) list.add(btnCloseHeader);
        if (btnReturnToRunning != null && btnReturnToRunning.isVisible() && !btnReturnToRunning.isDisable()) {
            list.add(btnReturnToRunning);
        }
        if (readyScrollPane != null && !readyScrollPane.isDisable()) list.add(readyScrollPane);

        boolean isMlfq = currentSnapshot != null && "MLFQ".equalsIgnoreCase(currentSnapshot.getAlgorithm());
        if (isMlfq) {
            if (!listMlfqQ0.isDisable()) list.add(listMlfqQ0);
            if (!listMlfqQ1.isDisable()) list.add(listMlfqQ1);
            if (!listMlfqQ2.isDisable()) list.add(listMlfqQ2);
        } else {
            if (!listReadyQueue.isDisable()) list.add(listReadyQueue);
        }

        if (tableProcesses != null && !tableProcesses.isDisable()) list.add(tableProcesses);
        if (listExplanations != null && !listExplanations.isDisable()) list.add(listExplanations);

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
        if (this.cancelled) {
            return;
        }
        this.cancelled = true;
        stopTimeline();
        if (cmbSpeed != null) {
            cmbSpeed.hide();
        }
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
        if (session != null) {
            session.close();
            session = null;
        }
        if (cmbSpeed != null) {
            cmbSpeed.hide();
        }
        this.currentTrace = null;
        this.currentSnapshot = null;
        this.lastRenderedFrameIndex = -1;
        this.lastRenderedState = null;

        replayGanttPane.clear();
        processRows.clear();
        rowMap.clear();

        listReadyQueue.getItems().clear();
        listMlfqQ0.getItems().clear();
        listMlfqQ1.getItems().clear();
        listMlfqQ2.getItems().clear();

        if (listExplanations != null) {
            listExplanations.getItems().clear();
        }
        if (lblRunningQuantumInfo != null) {
            lblRunningQuantumInfo.setText("");
        }
        updateReturnButtonVisibility();
    }

    public boolean isCancelled() {
        return cancelled;
    }

    public void setOwner(Object owner) {
        this.owner = owner;
    }

    public Object getOwner() {
        return owner;
    }

    public boolean isOwnedBy(Object candidate) {
        return this.owner == candidate;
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
    public ScrollPane getReadyScrollPane() { return readyScrollPane; }
    public Button getBtnCloseHeader() { return btnCloseHeader; }
    public Button getBtnErrorClose() { return btnErrorClose; }
    public Button getBtnModalClose() { return btnModalClose; }
    public Button getBtnReturnToRunning() { return btnReturnToRunning; }
    public Button getBtnPrev() { return btnPrev; }
    public Button getBtnPlayPause() { return btnPlayPause; }
    public Button getBtnNext() { return btnNext; }
    public Button getBtnReset() { return btnReset; }
    public ComboBox<String> getCmbSpeed() { return cmbSpeed; }
    public Label getLblModalSubtitle() { return lblModalSubtitle; }
    public Label getLblSimTime() { return lblSimTime; }
    public Label getLblStepIndex() { return lblStepIndex; }
    public Label getLblCpuStatus() { return lblCpuStatus; }
    public Label getBadgePlaybackState() { return badgePlaybackState; }
    public Label getLblErrorTitle() { return lblErrorTitle; }
    public Label getLblErrorMessage() { return lblErrorMessage; }
    public Label getLblErrorGuidance() { return lblErrorGuidance; }
    public CpuReplayGanttPane getReplayGanttPane() { return replayGanttPane; }
    public TableView<SimulationProcessRow> getTableProcesses() { return tableProcesses; }
    public VBox getCardQueues() { return cardQueues; }
    public VBox getCardProcessTable() { return cardProcessTable; }
    public VBox getCardExplanations() { return cardExplanations; }
    public VBox getCardFinalStats() { return cardFinalStats; }
    public ListView<String> getListReadyQueue() { return listReadyQueue; }
    public ListView<String> getListMlfqQ0() { return listMlfqQ0; }
    public ListView<String> getListMlfqQ1() { return listMlfqQ1; }
    public ListView<String> getListMlfqQ2() { return listMlfqQ2; }
    public Label getLblRunningQuantumInfo() { return lblRunningQuantumInfo; }
    public ListView<String> getListExplanations() { return listExplanations; }
    public CpuSimulationSnapshot getCurrentSnapshot() { return currentSnapshot; }
    public CpuSimulationTrace getCurrentTrace() { return currentTrace; }
    public CpuReplaySession getSession() { return session; }
    public Timeline getPlaybackTimeline() { return playbackTimeline; }
    public double getLastKnownBodyWidth() { return lastKnownBodyWidth; }
    public Boolean getCurrentIsHorizontal() { return currentIsHorizontal; }
    public int getLastRenderedFrameIndex() { return lastRenderedFrameIndex; }

    // =========================================================================
    // Observable Process Table Row Record
    // =========================================================================

    public static class SimulationProcessRow {
        private final String name;
        private final int arrival;
        private final int burst;
        private final int priority;

        private final SimpleStringProperty remaining = new SimpleStringProperty();
        private final SimpleObjectProperty<CpuSimulationProcessStatus> status = new SimpleObjectProperty<>();
        private final SimpleStringProperty config = new SimpleStringProperty();
        private final SimpleStringProperty ct = new SimpleStringProperty("—");
        private final SimpleStringProperty wt = new SimpleStringProperty("—");
        private final SimpleStringProperty tat = new SimpleStringProperty("—");
        private final SimpleStringProperty rt = new SimpleStringProperty("—");

        public SimulationProcessRow(String name, int arrival, int burst, int priority) {
            this.name = name;
            this.arrival = arrival;
            this.burst = burst;
            this.priority = priority;
            this.remaining.set(String.valueOf(burst));
            this.status.set(CpuSimulationProcessStatus.NOT_ARRIVED);
            this.config.set("—");
        }

        public String getName() { return name; }
        public int getArrival() { return arrival; }
        public int getBurst() { return burst; }
        public int getPriority() { return priority; }

        public String getRemaining() { return remaining.get(); }
        public void setRemaining(String val) { this.remaining.set(val); }
        public SimpleStringProperty remainingProperty() { return remaining; }

        public CpuSimulationProcessStatus getStatus() { return status.get(); }
        public void setStatus(CpuSimulationProcessStatus val) { this.status.set(val); }
        public SimpleObjectProperty<CpuSimulationProcessStatus> statusProperty() { return status; }

        public String getConfig() { return config.get(); }
        public void setConfig(String val) { this.config.set(val); }
        public SimpleStringProperty configProperty() { return config; }

        public String getCt() { return ct.get(); }
        public void setCt(String val) { this.ct.set(val); }
        public SimpleStringProperty ctProperty() { return ct; }

        public String getWt() { return wt.get(); }
        public void setWt(String val) { this.wt.set(val); }
        public SimpleStringProperty wtProperty() { return wt; }

        public String getTat() { return tat.get(); }
        public void setTat(String val) { this.tat.set(val); }
        public SimpleStringProperty tatProperty() { return tat; }

        public String getRt() { return rt.get(); }
        public void setRt(String val) { this.rt.set(val); }
        public SimpleStringProperty rtProperty() { return rt; }
    }
}
