package com.algorithmstudio.controller;

import com.algorithmstudio.model.CpuAlgorithmMetricEntry;
import com.algorithmstudio.model.CpuComparisonResult;
import com.algorithmstudio.service.cpu.CpuComparisonException;
import com.algorithmstudio.service.cpu.CpuComparisonSnapshot;
import com.algorithmstudio.util.IconHelper;
import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.*;

import java.net.URL;
import java.util.*;

/**
 * Dedicated Controller for CPU Algorithm Comparison Modal (ADV-02B).
 * Displays performance metrics, comparative horizontal bar charts,
 * and competition-ranked overview table for all 6 CPU scheduling algorithms.
 */
public class CpuComparisonModalController implements Initializable {

    // FXML Bindings - Root & Header
    @FXML private VBox modalRoot;
    @FXML private HBox modalHeader;
    @FXML private StackPane iconModalHead;
    @FXML private Label lblModalSubtitle;
    @FXML private Button btnCloseHeader;

    // FXML Bindings - State Views
    @FXML private StackPane contentStack;
    @FXML private VBox loadingView;
    @FXML private ProgressIndicator progressIndicator;
    @FXML private VBox errorView;
    @FXML private StackPane iconErrorBox;
    @FXML private Label lblErrorTitle;
    @FXML private Label lblErrorMessage;
    @FXML private Label lblErrorGuidance;
    @FXML private Button btnErrorClose;

    // FXML Bindings - Ready ScrollPane & Content
    @FXML private ScrollPane readyScrollPane;
    @FXML private VBox readyContent;

    // Config Strip
    @FXML private FlowPane configChipsBox;
    @FXML private Label chipRrQuantum;
    @FXML private Label chipPriorityMode;
    @FXML private Label chipMlfqConfig;

    // Chart Cards & Rows Containers
    @FXML private VBox cardsContainer;
    @FXML private VBox cardAvgWait;
    @FXML private Label lblWaitScale;
    @FXML private VBox rowsWaitContainer;

    @FXML private VBox cardAvgTurnaround;
    @FXML private Label lblTurnaroundScale;
    @FXML private VBox rowsTurnaroundContainer;

    // Table Section
    @FXML private TableView<CpuAlgorithmMetricEntry> tableComparison;
    @FXML private TableColumn<CpuAlgorithmMetricEntry, String> colAlg;
    @FXML private TableColumn<CpuAlgorithmMetricEntry, String> colWait;
    @FXML private TableColumn<CpuAlgorithmMetricEntry, String> colTurnaround;
    @FXML private TableColumn<CpuAlgorithmMetricEntry, String> colResponse;
    @FXML private TableColumn<CpuAlgorithmMetricEntry, String> colRank;

    // Footer
    @FXML private HBox modalFooter;
    @FXML private Button btnModalClose;

    // State Tracking
    private volatile boolean cancelled = false;
    private Object owner;
    private Runnable onCloseCallback;
    private Runnable onCancellationListener;
    private CpuComparisonSnapshot currentSnapshot;
    private CpuComparisonResult currentResult;
    private double lastKnownBodyWidth = 880.0;
    private Boolean currentIsHorizontal = null;

    private static final Map<String, String> ALG_CLASSES = Map.of(
            "FCFS", "fcfs",
            "SJF", "sjf",
            "Priority", "priority",
            "RR", "rr",
            "SRTF", "srtf",
            "MLFQ", "mlfq"
    );

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        // Setup Header & Close Icons
        if (iconModalHead != null) {
            iconModalHead.getChildren().setAll(IconHelper.createIcon("bar-chart-3", 18, "icon-primary"));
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

        // Setup Table Columns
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
        if (readyContent != null) {
            readyContent.widthProperty().addListener((obs, oldW, newW) -> {
                if (newW != null && newW.doubleValue() > 0) {
                    // readyContent has padding: 20px left, 20px right (-40px horizontal insets)
                    double innerWidth = Math.max(0.0, newW.doubleValue() - 40.0);
                    lastKnownBodyWidth = innerWidth;
                    updateResponsiveLayout(lastKnownBodyWidth);
                }
            });
        }

        // Accessible Keyboard Trap & Focus Cycling (Tab / Shift+Tab / Escape)
        setupKeyboardNavigation();

        // Default to loading state
        setLoadingState();
    }

    private void setupTableColumns() {
        if (colAlg != null) {
            colAlg.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().getAlgorithm()));
            colAlg.setCellFactory(col -> new TableCell<>() {
                @Override
                protected void updateItem(String item, boolean empty) {
                    super.updateItem(item, empty);
                    if (empty || item == null) {
                        setText(null);
                        setGraphic(null);
                    } else {
                        HBox box = new HBox(8);
                        box.setAlignment(Pos.CENTER_LEFT);
                        Region dot = new Region();
                        dot.getStyleClass().addAll("alg-color-dot", "dot-" + ALG_CLASSES.getOrDefault(item, "fcfs"));
                        Label name = new Label(item);
                        name.getStyleClass().add("alg-name-label");
                        box.getChildren().addAll(dot, name);
                        setGraphic(box);
                        setText(null);
                    }
                }
            });
        }

        if (colWait != null) {
            colWait.setCellValueFactory(data ->
                    new SimpleStringProperty(String.format(Locale.US, "%.2f", data.getValue().getAvgWait())));
            colWait.setCellFactory(col -> new TableCell<>() {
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

        if (colTurnaround != null) {
            colTurnaround.setCellValueFactory(data ->
                    new SimpleStringProperty(String.format(Locale.US, "%.2f", data.getValue().getAvgTurnaround())));
            colTurnaround.setCellFactory(col -> new TableCell<>() {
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

        if (colResponse != null) {
            colResponse.setCellValueFactory(data ->
                    new SimpleStringProperty(String.format(Locale.US, "%.2f", data.getValue().getAvgResponse())));
            colResponse.setCellFactory(col -> new TableCell<>() {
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

        if (colRank != null) {
            colRank.setCellValueFactory(data ->
                    new SimpleStringProperty(String.valueOf(data.getValue().getRank())));
            colRank.setCellFactory(col -> new TableCell<>() {
                @Override
                protected void updateItem(String item, boolean empty) {
                    super.updateItem(item, empty);
                    if (empty || item == null) {
                        setText(null);
                        setGraphic(null);
                    } else {
                        Label badge = new Label("Hạng #" + item);
                        badge.getStyleClass().add("1".equals(item) ? "badge-rank-1" : "badge-rank-other");
                        HBox box = new HBox(badge);
                        box.setAlignment(Pos.CENTER);
                        setGraphic(box);
                        setText(null);
                        getStyleClass().add("table-cell-center");
                    }
                }
            });
        }

        if (tableComparison != null) {
            tableComparison.setSelectionModel(null);
            tableComparison.setFixedCellSize(36.0);
            tableComparison.setMinHeight(258.0);
            tableComparison.setPrefHeight(258.0);
            tableComparison.setMaxHeight(260.0);
            tableComparison.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        }
    }

    private void setupKeyboardNavigation() {
        if (modalRoot != null) {
            modalRoot.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
                if (event.getCode() == KeyCode.TAB && !event.isControlDown() && !event.isAltDown() && !event.isMetaDown()) {
                    List<Node> focusable = getFocusableControls();
                    if (focusable.isEmpty()) return;

                    Node currentFocus = modalRoot.getScene() != null ? modalRoot.getScene().getFocusOwner() : null;
                    int currentIndex = -1;
                    for (int i = 0; i < focusable.size(); i++) {
                        if (focusable.get(i) == currentFocus) {
                            currentIndex = i;
                            break;
                        }
                    }

                    if (event.isShiftDown()) {
                        // Shift + Tab (Backward cycle)
                        if (currentIndex <= 0) {
                            focusable.get(focusable.size() - 1).requestFocus();
                        } else {
                            focusable.get(currentIndex - 1).requestFocus();
                        }
                        event.consume();
                    } else {
                        // Tab (Forward cycle)
                        if (currentIndex == -1 || currentIndex >= focusable.size() - 1) {
                            focusable.get(0).requestFocus();
                        } else {
                            focusable.get(currentIndex + 1).requestFocus();
                        }
                        event.consume();
                    }
                } else if (event.getCode() == KeyCode.ESCAPE) {
                    handleClose();
                    event.consume();
                }
            });
        }
    }

    public List<Node> getFocusableControls() {
        List<Node> list = new ArrayList<>();
        if (btnCloseHeader != null && btnCloseHeader.isVisible() && !btnCloseHeader.isDisabled()) {
            list.add(btnCloseHeader);
        }
        if (errorView != null && errorView.isVisible()) {
            if (btnErrorClose != null && btnErrorClose.isVisible() && !btnErrorClose.isDisabled()) {
                list.add(btnErrorClose);
            }
        }
        if (readyScrollPane != null && readyScrollPane.isVisible()) {
            if (tableComparison != null && tableComparison.isVisible() && !tableComparison.isDisabled()) {
                list.add(tableComparison);
            }
        }
        if (btnModalClose != null && btnModalClose.isVisible() && !btnModalClose.isDisabled()) {
            list.add(btnModalClose);
        }
        return list;
    }

    // --- State Management ---

    public void setLoadingState() {
        this.cancelled = false;
        this.currentSnapshot = null;
        this.currentResult = null;

        if (lblModalSubtitle != null) {
            lblModalSubtitle.setText("6 thuật toán • Cùng bộ dữ liệu");
        }
        if (chipRrQuantum != null) chipRrQuantum.setText("");
        if (chipPriorityMode != null) chipPriorityMode.setText("");
        if (chipMlfqConfig != null) chipMlfqConfig.setText("");

        if (lblWaitScale != null) lblWaitScale.setText("");
        if (lblTurnaroundScale != null) lblTurnaroundScale.setText("");
        if (rowsWaitContainer != null) rowsWaitContainer.getChildren().clear();
        if (rowsTurnaroundContainer != null) rowsTurnaroundContainer.getChildren().clear();

        if (tableComparison != null) {
            tableComparison.getItems().clear();
        }

        if (lblErrorTitle != null) lblErrorTitle.setText("");
        if (lblErrorMessage != null) lblErrorMessage.setText("");
        if (lblErrorGuidance != null) lblErrorGuidance.setText("");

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
    }

    public void setErrorState(CpuComparisonException ex) {
        this.currentSnapshot = null;
        this.currentResult = null;

        if (rowsWaitContainer != null) rowsWaitContainer.getChildren().clear();
        if (rowsTurnaroundContainer != null) rowsTurnaroundContainer.getChildren().clear();
        if (tableComparison != null) tableComparison.getItems().clear();

        if (loadingView != null) {
            loadingView.setVisible(false);
            loadingView.setManaged(false);
        }
        if (readyScrollPane != null) {
            readyScrollPane.setVisible(false);
            readyScrollPane.setManaged(false);
        }
        if (errorView != null) {
            errorView.setVisible(true);
            errorView.setManaged(true);
        }

        String field = ex != null ? ex.getField() : null;
        String rawMsg = ex != null && ex.getMessage() != null ? ex.getMessage() : "Đã xảy ra lỗi không xác định.";
        String msg = rawMsg.contains("\n") ? rawMsg.split("\n")[0] : rawMsg;

        if (field != null) {
            String humanField = mapFieldToHumanLabel(field);
            if (lblErrorTitle != null) {
                lblErrorTitle.setText("Lỗi cấu hình tham số: " + humanField);
            }
            if (lblErrorMessage != null) {
                lblErrorMessage.setText(msg);
            }
            if (lblErrorGuidance != null) {
                lblErrorGuidance.setText("Vui lòng đóng cửa sổ này và chỉnh sửa tham số " + humanField
                        + " trong thanh bên CPU trước khi so sánh lại.");
            }
        } else {
            if (lblErrorTitle != null) {
                lblErrorTitle.setText("Không thể so sánh thuật toán");
            }
            if (lblErrorMessage != null) {
                lblErrorMessage.setText(msg);
            }
            if (lblErrorGuidance != null) {
                lblErrorGuidance.setText("Không thể hoàn thành so sánh do lỗi tính toán hoặc dữ liệu không hợp lệ. Vui lòng kiểm tra lại dữ liệu tiến trình và thử lại.");
            }
        }
    }

    private String mapFieldToHumanLabel(String field) {
        if ("quantum".equalsIgnoreCase(field)) return "Quantum (Round Robin)";
        if ("priorityMode".equalsIgnoreCase(field)) return "Chế độ ưu tiên (Priority)";
        if ("mlfqQ0".equalsIgnoreCase(field)) return "Quantum Q0 (MLFQ)";
        if ("mlfqQ1".equalsIgnoreCase(field)) return "Quantum Q1 (MLFQ)";
        if ("mlfqQ2".equalsIgnoreCase(field)) return "Quantum Q2 (MLFQ)";
        if ("mlfqBoost".equalsIgnoreCase(field)) return "Chu kỳ Boost (MLFQ)";
        if ("processes".equalsIgnoreCase(field)) return "Dữ liệu tiến trình";
        return "Cấu hình CPU";
    }

    public void setReadyState(CpuComparisonSnapshot snapshot, CpuComparisonResult result) {
        this.currentSnapshot = Objects.requireNonNull(snapshot, "snapshot không được null");
        this.currentResult = Objects.requireNonNull(result, "result không được null");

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
            readyScrollPane.setVvalue(0.0);
        }

        // Subtitle
        if (lblModalSubtitle != null) {
            lblModalSubtitle.setText("6 thuật toán • " + snapshot.getProcesses().size() + " tiến trình • Cùng bộ dữ liệu");
        }

        // Config Strip Chips
        if (chipRrQuantum != null) {
            chipRrQuantum.setText("RR: q=" + snapshot.getQuantum());
        }
        if (chipPriorityMode != null) {
            String pDesc = snapshot.getPriorityMode().contains("Lower") ? "Thấp hơn = Ưu tiên hơn" : "Cao hơn = Ưu tiên hơn";
            chipPriorityMode.setText("Priority: " + pDesc);
        }
        if (chipMlfqConfig != null) {
            chipMlfqConfig.setText(String.format("MLFQ: Q0=%d, Q1=%d, Q2=%d • Boost=%d",
                    snapshot.getMlfqQ0(), snapshot.getMlfqQ1(), snapshot.getMlfqQ2(), snapshot.getMlfqBoost()));
        }

        // Render Chart Cards (Fixed 6 algorithm order)
        renderChartCards(result);

        // Render Ranked Table (Competition order)
        if (tableComparison != null) {
            tableComparison.setItems(FXCollections.observableArrayList(result.getRankedEntries()));
        }

        // Perform initial responsive layout
        updateResponsiveLayout(lastKnownBodyWidth);
    }

    private void renderChartCards(CpuComparisonResult result) {
        List<CpuAlgorithmMetricEntry> entries = result.getChartEntries();
        double maxWait = result.getMaxWait();
        double maxTAT = result.getMaxTurnaround();

        if (lblWaitScale != null) {
            lblWaitScale.setText(String.format(Locale.US, "Thang đo: 0.00 – %.2f đơn vị thời gian • Càng thấp càng tốt", maxWait));
        }
        if (lblTurnaroundScale != null) {
            lblTurnaroundScale.setText(String.format(Locale.US, "Thang đo: 0.00 – %.2f đơn vị thời gian • Càng thấp càng tốt", maxTAT));
        }

        if (rowsWaitContainer != null) {
            rowsWaitContainer.getChildren().clear();
            for (CpuAlgorithmMetricEntry entry : entries) {
                rowsWaitContainer.getChildren().add(createChartRow(entry, entry.getAvgWait(), maxWait, entry.isBestWait()));
            }
        }

        if (rowsTurnaroundContainer != null) {
            rowsTurnaroundContainer.getChildren().clear();
            for (CpuAlgorithmMetricEntry entry : entries) {
                rowsTurnaroundContainer.getChildren().add(createChartRow(entry, entry.getAvgTurnaround(), maxTAT, entry.isBestTurnaround()));
            }
        }
    }

    private HBox createChartRow(CpuAlgorithmMetricEntry entry, double value, double maxValue, boolean isBest) {
        HBox row = new HBox(10);
        row.getStyleClass().add("comparison-chart-row");
        row.setAlignment(Pos.CENTER_LEFT);
        row.setMinHeight(32.0);
        row.setPrefHeight(32.0);
        row.setMaxHeight(32.0);

        String alg = entry.getAlgorithm();
        String algClass = ALG_CLASSES.getOrDefault(alg, "fcfs");

        // 1. Algorithm Label Box (Dot + Name)
        HBox labelBox = new HBox(6);
        labelBox.getStyleClass().add("alg-label-box");
        labelBox.setAlignment(Pos.CENTER_LEFT);
        Region dot = new Region();
        dot.getStyleClass().addAll("alg-color-dot", "dot-" + algClass);
        Label lblName = new Label(alg);
        lblName.getStyleClass().add("alg-name-label");
        labelBox.getChildren().addAll(dot, lblName);

        // 2. Bar Track & Bar Fill
        StackPane track = new StackPane();
        track.getStyleClass().add("chart-bar-track");
        HBox.setHgrow(track, Priority.ALWAYS);
        track.setAlignment(Pos.CENTER_LEFT);

        Region fill = new Region();
        fill.getStyleClass().addAll("bar-fill", "bar-" + algClass);

        // Responsive bar width computation
        Runnable updateFill = () -> {
            double trackW = track.getWidth();
            if (trackW > 0) {
                double barW = (maxValue > 0) ? Math.max(0.0, Math.min(trackW, (value / maxValue) * trackW)) : 0.0;
                fill.setPrefWidth(barW);
                fill.setMaxWidth(barW);
                fill.setMinWidth(barW);
            }
        };
        track.widthProperty().addListener((obs, o, n) -> updateFill.run());
        track.getChildren().add(fill);

        // Tooltip on track
        Tooltip tip = new Tooltip(String.format(Locale.US, "%s: %.2f (Thang đo tối đa: %.2f)", alg, value, maxValue));
        Tooltip.install(track, tip);

        // 3. Value Label (2 decimals, wide enough for full 32-bit float values)
        Label lblValue = new Label(String.format(Locale.US, "%.2f", value));
        lblValue.getStyleClass().add("chart-row-value");
        lblValue.setMinWidth(104.0);
        lblValue.setPrefWidth(104.0);
        lblValue.setMaxWidth(104.0);
        lblValue.setAlignment(Pos.CENTER_RIGHT);

        // 4. Best Badge Container (Fixed width placeholder ensures alignment)
        StackPane badgeContainer = new StackPane();
        badgeContainer.getStyleClass().add("badge-container");
        if (isBest) {
            Label badge = new Label("Tốt nhất");
            badge.getStyleClass().add("comparison-best-badge");
            badgeContainer.getChildren().add(badge);
        }

        row.getChildren().addAll(labelBox, track, lblValue, badgeContainer);
        return row;
    }

    // --- Responsive Dynamic Layout (900px Breakpoint) ---

    public void updateResponsiveLayout(double bodyWidth) {
        if (cardsContainer == null || cardAvgWait == null || cardAvgTurnaround == null) return;

        boolean isHorizontal = bodyWidth >= 900.0;
        if (currentIsHorizontal != null && currentIsHorizontal == isHorizontal) {
            return; // Avoid clearing and recreating card grid on every width pulse
        }
        currentIsHorizontal = isHorizontal;

        cardsContainer.getChildren().clear();

        GridPane grid = new GridPane();
        grid.setMaxWidth(Double.MAX_VALUE);
        grid.getStyleClass().add(isHorizontal ? "cards-horizontal-grid" : "cards-vertical-grid");

        if (isHorizontal) {
            grid.setHgap(16.0);
            grid.setVgap(0.0);

            ColumnConstraints c1 = new ColumnConstraints();
            c1.setPercentWidth(50.0);
            c1.setHgrow(Priority.ALWAYS);

            ColumnConstraints c2 = new ColumnConstraints();
            c2.setPercentWidth(50.0);
            c2.setHgrow(Priority.ALWAYS);

            grid.getColumnConstraints().setAll(c1, c2);

            cardAvgWait.setMinWidth(0);
            cardAvgWait.setMaxWidth(Double.MAX_VALUE);
            cardAvgTurnaround.setMinWidth(0);
            cardAvgTurnaround.setMaxWidth(Double.MAX_VALUE);

            GridPane.setConstraints(cardAvgWait, 0, 0);
            GridPane.setConstraints(cardAvgTurnaround, 1, 0);
            GridPane.setFillWidth(cardAvgWait, true);
            GridPane.setFillWidth(cardAvgTurnaround, true);
            GridPane.setFillHeight(cardAvgWait, true);
            GridPane.setFillHeight(cardAvgTurnaround, true);

            grid.getChildren().addAll(cardAvgWait, cardAvgTurnaround);
        } else {
            grid.setHgap(0.0);
            grid.setVgap(16.0);

            ColumnConstraints c1 = new ColumnConstraints();
            c1.setPercentWidth(100.0);
            c1.setHgrow(Priority.ALWAYS);

            grid.getColumnConstraints().setAll(c1);

            cardAvgWait.setMinWidth(0);
            cardAvgWait.setMaxWidth(Double.MAX_VALUE);
            cardAvgTurnaround.setMinWidth(0);
            cardAvgTurnaround.setMaxWidth(Double.MAX_VALUE);

            GridPane.setConstraints(cardAvgWait, 0, 0);
            GridPane.setConstraints(cardAvgTurnaround, 0, 1);
            GridPane.setFillWidth(cardAvgWait, true);
            GridPane.setFillWidth(cardAvgTurnaround, true);

            grid.getChildren().addAll(cardAvgWait, cardAvgTurnaround);
        }

        cardsContainer.getChildren().add(grid);
    }

    // --- Dimensions & Focus Lifecycle ---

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
            targetHeight = Math.max(640, Math.min(820, windowHeight * 0.80));
        }
        targetHeight = Math.min(targetHeight, windowHeight * 0.96);

        modalRoot.setMinWidth(targetWidth);
        modalRoot.setPrefWidth(targetWidth);
        modalRoot.setMaxWidth(targetWidth);

        modalRoot.setMinHeight(targetHeight);
        modalRoot.setPrefHeight(targetHeight);
        modalRoot.setMaxHeight(targetHeight);

        // Actual available card-grid / inner body width is targetWidth minus modal borders,
        // scrollbar gutter (~14px), and content padding (20px * 2 = 40px)
        this.lastKnownBodyWidth = Math.max(0.0, targetWidth - 54.0);
        updateResponsiveLayout(lastKnownBodyWidth);
    }

    public void requestFocusInitial() {
        if (btnCloseHeader != null) {
            btnCloseHeader.requestFocus();
        } else if (btnModalClose != null) {
            btnModalClose.requestFocus();
        }
    }

    public void setOnCancellationListener(Runnable listener) {
        this.onCancellationListener = listener;
    }

    public void cancelAndClose() {
        this.cancelled = true;
        if (onCancellationListener != null) {
            try {
                onCancellationListener.run();
            } catch (Exception ignored) {
            }
        }
    }

    public void cancel() {
        this.cancelled = true;
        if (onCancellationListener != null) {
            try {
                onCancellationListener.run();
            } catch (Exception ignored) {
            }
        }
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

    public void setOnCloseCallback(Runnable callback) {
        this.onCloseCallback = callback;
    }

    private void handleClose() {
        cancelAndClose();
        if (onCloseCallback != null) {
            onCloseCallback.run();
        }
    }

    // Testing Seams
    public VBox getModalRoot() { return modalRoot; }
    public VBox getLoadingView() { return loadingView; }
    public VBox getErrorView() { return errorView; }
    public ScrollPane getReadyScrollPane() { return readyScrollPane; }
    public TableView<CpuAlgorithmMetricEntry> getTableComparison() { return tableComparison; }
    public VBox getCardAvgWait() { return cardAvgWait; }
    public VBox getCardAvgTurnaround() { return cardAvgTurnaround; }
    public VBox getRowsWaitContainer() { return rowsWaitContainer; }
    public VBox getRowsTurnaroundContainer() { return rowsTurnaroundContainer; }
    public Button getBtnCloseHeader() { return btnCloseHeader; }
    public Button getBtnModalClose() { return btnModalClose; }
    public Button getBtnErrorClose() { return btnErrorClose; }
    public Label getLblErrorTitle() { return lblErrorTitle; }
    public Label getLblErrorMessage() { return lblErrorMessage; }
    public Label getLblErrorGuidance() { return lblErrorGuidance; }
    public CpuComparisonSnapshot getCurrentSnapshot() { return currentSnapshot; }
    public CpuComparisonResult getCurrentResult() { return currentResult; }
    public FlowPane getConfigChipsBox() { return configChipsBox; }
    public Label getChipRrQuantum() { return chipRrQuantum; }
    public Label getChipPriorityMode() { return chipPriorityMode; }
    public Label getChipMlfqConfig() { return chipMlfqConfig; }
    public Label getLblModalSubtitle() { return lblModalSubtitle; }
    public StackPane getIconModalHead() { return iconModalHead; }
    public double getLastKnownBodyWidth() { return lastKnownBodyWidth; }
}
