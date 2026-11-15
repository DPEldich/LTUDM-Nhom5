package com.algorithmstudio.component;

import com.algorithmstudio.service.input.ConsoleDiagnostic;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.geometry.VPos;
import javafx.scene.Node;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.*;
import javafx.scene.control.skin.TextAreaSkin;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.shape.Path;
import javafx.scene.shape.PathElement;
import javafx.scene.text.Font;
import javafx.scene.text.Text;
import javafx.scene.text.TextAlignment;

import java.util.*;
import java.util.function.Consumer;

/**
 * Rich editor container for Graph Console input (INPUT-CONSOLE-01).
 * <p>
 * Features:
 * <ul>
 *   <li>Line numbers gutter with line markers (error ✖, warning ⚠, incomplete ✎) positioned
 *       at exact line bounds and baselines from the JavaFX text layout.</li>
 *   <li>Visible token underline and light background highlights over exact error spans
 *       rendered via Text.rangeShape and TextAreaSkin character bounds.</li>
 *   <li>Mouse-transparent highlight overlay clipped strictly to text viewport.</li>
 *   <li>Collapsible bounded error list (~3 visible, scrollable) below editor with persistent preference.</li>
 *   <li>Responsive status bar with edge counter and always-visible collapse toggle.</li>
 *   <li>Clicking an issue selects line/token in editor; duplicate and field links are keyboard focusable.</li>
 *   <li>Theme-aware styling for Light and Dark modes.</li>
 * </ul>
 */
public class ConsoleEditorPane extends VBox {

    private static final double GUTTER_WIDTH = 48.0;

    private final TextArea editor;
    private final Canvas gutterCanvas;
    private final Canvas highlightCanvas;
    private final StackPane editorStack;
    private final HBox editorBox;

    // Status bar & counters
    private final BorderPane statusBar;
    private final Label lblEdgeCounter;
    private final Label lblIssueSummary;
    private final Button btnToggleErrorList;

    // Collapsible bounded error list (~3 visible rows at 940x640)
    private final VBox errorListContainer;
    private final ListView<ConsoleDiagnostic> lstErrors;
    private final ObservableList<ConsoleDiagnostic> errorItems = FXCollections.observableArrayList();

    private final Map<Integer, ConsoleDiagnostic> lineDiagnosticsMap = new HashMap<>();
    private final List<ConsoleDiagnostic> currentDiagnostics = new ArrayList<>();
    private boolean consoleModeActive = false;
    private boolean userCollapsedErrorList = false;
    private Consumer<String> sidebarFieldFocusHandler;
    private boolean repaintPending;
    private final Runnable postLayoutRepaint = () -> {
        if (consoleModeActive && repaintPending) {
            repaintPending = false;
            repaintGutter();
            repaintHighlights();
        }
    };

    private static class ResizableCanvas extends Canvas {
        ResizableCanvas(double width, double height) {
            super(width, height);
        }

        @Override
        public boolean isResizable() {
            return true;
        }

        @Override
        public double minWidth(double height) {
            return 0;
        }

        @Override
        public double minHeight(double width) {
            return 0;
        }

        @Override
        public double maxWidth(double height) {
            return Double.MAX_VALUE;
        }

        @Override
        public double maxHeight(double width) {
            return Double.MAX_VALUE;
        }

        @Override
        public double prefWidth(double height) {
            return getWidth();
        }

        @Override
        public double prefHeight(double width) {
            return getHeight();
        }
    }

    public ConsoleEditorPane(TextArea editor) {
        this.editor = Objects.requireNonNull(editor, "editor must not be null");
        this.getStyleClass().add("console-editor-pane");
        this.setSpacing(6);
        this.setMinSize(0, 0);
        VBox.setVgrow(this, Priority.ALWAYS);

        // 1. Gutter Canvas (fixed width 48px, resizable height)
        this.gutterCanvas = new ResizableCanvas(GUTTER_WIDTH, 200) {
            @Override
            public double minWidth(double height) { return GUTTER_WIDTH; }
            @Override
            public double prefWidth(double height) { return GUTTER_WIDTH; }
            @Override
            public double maxWidth(double height) { return GUTTER_WIDTH; }
        };
        this.gutterCanvas.getStyleClass().add("console-editor-gutter");

        // 2. Editor + Highlight Overlay Stack
        this.highlightCanvas = new ResizableCanvas(200, 200);
        this.highlightCanvas.setMouseTransparent(true);
        this.highlightCanvas.getStyleClass().add("console-highlight-canvas");

        this.editorStack = new StackPane();
        this.editorStack.setAlignment(Pos.TOP_LEFT);
        this.editorStack.setMinSize(0, 0);
        this.editorStack.setPrefHeight(0);
        this.editor.setMinSize(0, 0);
        this.editor.setPrefHeight(0);
        VBox.setVgrow(editor, Priority.ALWAYS);
        HBox.setHgrow(editorStack, Priority.ALWAYS);

        this.highlightCanvas.widthProperty().bind(editor.widthProperty());
        this.highlightCanvas.heightProperty().bind(editor.heightProperty());
        this.editorStack.getChildren().addAll(editor, highlightCanvas);

        // 3. Editor Box (Gutter + Stack)
        this.editorBox = new HBox(4);
        this.editorBox.setAlignment(Pos.TOP_LEFT);
        this.editorBox.setFillHeight(true);
        this.editorBox.setMinSize(0, 0);
        this.editorBox.setPrefHeight(0);
        VBox.setVgrow(this.editorBox, Priority.ALWAYS);
        this.editorBox.getChildren().addAll(gutterCanvas, editorStack);

        // 4. Responsive Status bar below editor (BorderPane guarantees toggle button is always visible)
        this.statusBar = new BorderPane();
        this.statusBar.getStyleClass().add("console-status-bar");
        this.statusBar.setPadding(new Insets(4, 6, 4, 6));
        this.statusBar.setMinSize(0, 0);
        this.statusBar.setMinHeight(30.0);
        this.statusBar.setPrefHeight(30.0);
        this.statusBar.setMaxHeight(32.0);
        VBox.setVgrow(this.statusBar, Priority.NEVER);

        this.lblEdgeCounter = new Label("Cạnh: 0 / 0 đã khai báo");
        this.lblEdgeCounter.getStyleClass().addAll("caption", "console-edge-counter");

        this.lblIssueSummary = new Label("Chưa có cạnh");
        this.lblIssueSummary.getStyleClass().addAll("caption", "console-issue-counter");

        HBox leftInfo = new HBox(10);
        leftInfo.setAlignment(Pos.CENTER_LEFT);
        leftInfo.setMinSize(0, 0);
        leftInfo.getChildren().addAll(lblEdgeCounter, lblIssueSummary);

        this.btnToggleErrorList = new Button("Danh sách lỗi (0) ▼");
        this.btnToggleErrorList.getStyleClass().addAll("btn-tertiary", "btn-compact", "console-toggle-btn");
        this.btnToggleErrorList.setDefaultButton(false);
        this.btnToggleErrorList.setMinWidth(Region.USE_PREF_SIZE);

        this.statusBar.setLeft(leftInfo);
        this.statusBar.setRight(btnToggleErrorList);

        // 5. Collapsible bounded error list (~96-120px height for ~3 concise rows)
        this.errorListContainer = new VBox(4);
        this.errorListContainer.getStyleClass().add("console-error-list-container");
        this.errorListContainer.setPadding(new Insets(2, 0, 0, 0));
        this.errorListContainer.setMinSize(0, 0);

        this.lstErrors = new ListView<>(errorItems);
        this.lstErrors.getStyleClass().add("console-error-list");
        this.lstErrors.setMinHeight(96.0);
        this.lstErrors.setPrefHeight(105.0);
        this.lstErrors.setMaxHeight(120.0);
        this.lstErrors.setMinWidth(0);
        VBox.setVgrow(this.errorListContainer, Priority.NEVER);

        setupErrorListCellFactory();
        this.errorListContainer.getChildren().add(lstErrors);

        // Wire toggle button and preserve user collapse preference
        btnToggleErrorList.setOnAction(e -> {
            boolean visible = !errorListContainer.isVisible();
            userCollapsedErrorList = !visible;
            errorListContainer.setVisible(visible);
            errorListContainer.setManaged(visible);
            btnToggleErrorList.setText("Danh sách lỗi (" + errorItems.size() + ") " + (visible ? "▲" : "▼"));
        });

        this.getChildren().addAll(editorBox, statusBar, errorListContainer);

        // Synchronize gutter and highlight overlay with TextArea events
        gutterCanvas.heightProperty().bind(editor.heightProperty());
        editor.scrollTopProperty().addListener((obs, oldVal, newVal) -> repaintAll());
        editor.scrollLeftProperty().addListener((obs, oldVal, newVal) -> repaintAll());
        editor.textProperty().addListener((obs, oldVal, newVal) -> repaintAll());
        editor.widthProperty().addListener((obs, oldVal, newVal) -> repaintAll());
        editor.heightProperty().addListener((obs, oldVal, newVal) -> repaintAll());
        editor.fontProperty().addListener((obs, oldVal, newVal) -> repaintAll());

        // Repaint when scene is set or layout pulses
        this.sceneProperty().addListener((obs, oldScene, newScene) -> {
            if (oldScene != null) oldScene.removePostLayoutPulseListener(postLayoutRepaint);
            if (newScene != null) {
                newScene.addPostLayoutPulseListener(postLayoutRepaint);
                Platform.runLater(this::repaintAll);
            }
        });

        // Click on gutter selects line
        gutterCanvas.setOnMouseClicked(event -> {
            double y = event.getY();
            int line = findLineForY(y);
            if (line > 0) {
                selectLine(line);
            }
        });

        // Click in error list navigates to error location
        lstErrors.getSelectionModel().selectedItemProperty().addListener((obs, oldItem, item) -> {
            if (item != null) {
                handleDiagnosticSelected(item);
            }
        });

        setConsoleModeActive(false);
    }

    public void setSidebarFieldFocusHandler(Consumer<String> handler) {
        this.sidebarFieldFocusHandler = handler;
    }

    public void setConsoleModeActive(boolean active) {
        this.consoleModeActive = active;
        gutterCanvas.setVisible(active);
        gutterCanvas.setManaged(active);
        highlightCanvas.setVisible(active);
        statusBar.setVisible(active);
        statusBar.setManaged(active);

        if (!active) {
            errorListContainer.setVisible(false);
            errorListContainer.setManaged(false);
            lineDiagnosticsMap.clear();
            currentDiagnostics.clear();
            errorItems.clear();
            clearHighlights();
        } else {
            Platform.runLater(this::repaintAll);
        }
    }

    public boolean isConsoleModeActive() {
        return consoleModeActive;
    }

    public TextArea getEditor() {
        return editor;
    }

    public Canvas getHighlightCanvas() {
        return highlightCanvas;
    }

    public Canvas getGutterCanvas() {
        return gutterCanvas;
    }

    public BorderPane getStatusBar() {
        return statusBar;
    }

    public Button getBtnToggleErrorList() {
        return btnToggleErrorList;
    }

    public VBox getErrorListContainer() {
        return errorListContainer;
    }

    public List<ConsoleDiagnostic> getCurrentDiagnostics() {
        return Collections.unmodifiableList(currentDiagnostics);
    }

    public Label getEdgeCounterLabel() {
        return lblEdgeCounter;
    }

    public Label getIssueSummaryLabel() {
        return lblIssueSummary;
    }

    private static class DiagnosticCounts {
        long errorCount;
        long warningCount;
        long incompleteCount;
    }

    private DiagnosticCounts populateDiagnostics(List<ConsoleDiagnostic> diagnostics) {
        lineDiagnosticsMap.clear();
        currentDiagnostics.clear();
        errorItems.clear();

        DiagnosticCounts counts = new DiagnosticCounts();
        if (diagnostics != null) {
            currentDiagnostics.addAll(diagnostics);
            for (ConsoleDiagnostic cd : diagnostics) {
                errorItems.add(cd);
                if (cd.lineNumber() > 0) {
                    ConsoleDiagnostic existing = lineDiagnosticsMap.get(cd.lineNumber());
                    if (existing == null || isMoreSevere(cd, existing)) {
                        lineDiagnosticsMap.put(cd.lineNumber(), cd);
                    }
                }
                if (cd.severity() == ConsoleDiagnostic.Severity.ERROR || cd.severity() == ConsoleDiagnostic.Severity.PARSE_ERROR) {
                    counts.errorCount++;
                } else if (cd.severity() == ConsoleDiagnostic.Severity.WARNING) {
                    counts.warningCount++;
                } else if (cd.severity() == ConsoleDiagnostic.Severity.INCOMPLETE) {
                    counts.incompleteCount++;
                }
            }
        }
        return counts;
    }

    private void finalizeDiagnosticsLayout(boolean hasIssues) {
        int totalIssues = errorItems.size();
        boolean shouldShow = hasIssues && !userCollapsedErrorList;
        btnToggleErrorList.setText("Danh sách lỗi (" + totalIssues + ") " + (shouldShow ? "▲" : "▼"));

        errorListContainer.setVisible(shouldShow);
        errorListContainer.setManaged(shouldShow);

        Platform.runLater(this::repaintAll);
    }

    public void setProcessDiagnostics(List<ConsoleDiagnostic> diagnostics, int processCount) {
        setProcessDiagnostics(diagnostics, processCount, null);
    }

    public void setProcessDiagnostics(List<ConsoleDiagnostic> diagnostics, int processCount, String customStatus) {
        DiagnosticCounts counts = populateDiagnostics(diagnostics);

        // CPU Counter format: '6 tiến trình · 2 lỗi' (no declared edges text)
        String counterText;
        if (customStatus != null && !customStatus.isBlank()) {
            counterText = customStatus;
        } else if (counts.errorCount > 0) {
            counterText = processCount + " tiến trình · " + counts.errorCount + " lỗi";
        } else if (counts.warningCount > 0) {
            counterText = processCount + " tiến trình · " + counts.warningCount + " cảnh báo";
        } else if (counts.incompleteCount > 0) {
            counterText = processCount + " tiến trình · Đang nhập...";
        } else {
            counterText = processCount + " tiến trình · 0 lỗi";
        }
        lblEdgeCounter.setText(counterText);

        // Update issue summary badge
        lblIssueSummary.getStyleClass().removeAll("badge-danger", "badge-warning", "badge-success", "badge-neutral");
        if (counts.errorCount > 0) {
            lblIssueSummary.setText("✖ " + counts.errorCount + " lỗi" + (counts.warningCount > 0 ? " • " + counts.warningCount + " cảnh báo" : ""));
            lblIssueSummary.getStyleClass().add("badge-danger");
        } else if (counts.warningCount > 0) {
            lblIssueSummary.setText("⚠ 0 lỗi • " + counts.warningCount + " cảnh báo");
            lblIssueSummary.getStyleClass().add("badge-warning");
        } else if (counts.incompleteCount > 0) {
            lblIssueSummary.setText("✎ Đang nhập dở dang...");
            lblIssueSummary.getStyleClass().add("badge-neutral");
        } else if (processCount < 4) {
            lblIssueSummary.setText("✎ Cần ≥ 4 tiến trình");
            lblIssueSummary.getStyleClass().add("badge-neutral");
        } else {
            lblIssueSummary.setText("✓ Cú pháp Console hợp lệ");
            lblIssueSummary.getStyleClass().add("badge-success");
        }

        finalizeDiagnosticsLayout(counts.errorCount > 0 || counts.warningCount > 0);
    }

    public void setDiagnostics(List<ConsoleDiagnostic> diagnostics, int processCount) {
        setProcessDiagnostics(diagnostics, processCount);
    }

    public void setDiagnostics(List<ConsoleDiagnostic> diagnostics, int declaredM, int enteredEdges) {
        DiagnosticCounts counts = populateDiagnostics(diagnostics);

        // Update counters
        String edgeStatus;
        if (declaredM <= 0 && enteredEdges <= 0) {
            edgeStatus = "Chưa có cạnh";
        } else if (enteredEdges < declaredM) {
            edgeStatus = enteredEdges + " / " + declaredM + " (thiếu)";
        } else if (enteredEdges == declaredM) {
            edgeStatus = enteredEdges + " / " + declaredM + " (đủ)";
        } else {
            edgeStatus = enteredEdges + " / " + declaredM + " (thừa)";
        }
        lblEdgeCounter.setText("Cạnh: " + edgeStatus);

        // Update issue summary badge
        lblIssueSummary.getStyleClass().removeAll("badge-danger", "badge-warning", "badge-success", "badge-neutral");
        if (counts.errorCount > 0) {
            lblIssueSummary.setText("✖ " + counts.errorCount + " lỗi • " + counts.warningCount + " cảnh báo");
            lblIssueSummary.getStyleClass().add("badge-danger");
        } else if (counts.warningCount > 0) {
            lblIssueSummary.setText("⚠ 0 lỗi • " + counts.warningCount + " cảnh báo");
            lblIssueSummary.getStyleClass().add("badge-warning");
        } else if (counts.incompleteCount > 0) {
            lblIssueSummary.setText("✎ Đang nhập dở dang...");
            lblIssueSummary.getStyleClass().add("badge-neutral");
        } else if (enteredEdges < declaredM || declaredM == 0) {
            lblIssueSummary.setText("✎ Đang nhập...");
            lblIssueSummary.getStyleClass().add("badge-neutral");
        } else {
            lblIssueSummary.setText("✓ Cú pháp Console hợp lệ");
            lblIssueSummary.getStyleClass().add("badge-success");
        }

        finalizeDiagnosticsLayout(counts.errorCount > 0 || counts.warningCount > 0);
    }

    public void revealFirstError() {
        if (!errorItems.isEmpty()) {
            userCollapsedErrorList = false;
            errorListContainer.setVisible(true);
            errorListContainer.setManaged(true);
            btnToggleErrorList.setText("Danh sách lỗi (" + errorItems.size() + ") ▲");
            lstErrors.getSelectionModel().selectFirst();
            handleDiagnosticSelected(errorItems.get(0));
        }
    }

    public void selectLine(int lineNumber) {
        String text = editor.getText();
        if (text == null || text.isEmpty()) return;

        List<Integer> lineStarts = computeLineStartOffsets(text);
        if (lineNumber < 1 || lineNumber > lineStarts.size()) return;

        int lineStart = lineStarts.get(lineNumber - 1);
        int lineEnd = (lineNumber < lineStarts.size()) ? lineStarts.get(lineNumber) : text.length();

        if (lineEnd > lineStart && text.charAt(lineEnd - 1) == '\n') {
            lineEnd--;
            if (lineEnd > lineStart && text.charAt(lineEnd - 1) == '\r') {
                lineEnd--;
            }
        }
        editor.selectRange(lineStart, lineEnd);
        editor.requestFocus();
    }

    public void selectRange(int startChar, int endChar) {
        String text = editor.getText();
        if (text == null) return;
        int len = text.length();
        int s = Math.max(0, Math.min(len, startChar));
        int e = Math.max(s, Math.min(len, endChar));
        editor.selectRange(s, e);
        editor.requestFocus();
    }

    private void handleDiagnosticSelected(ConsoleDiagnostic cd) {
        if (cd == null) return;

        if (cd.fieldTarget() != null && !cd.fieldTarget().isBlank()) {
            if (sidebarFieldFocusHandler != null) {
                sidebarFieldFocusHandler.accept(cd.fieldTarget());
            }
            return;
        }

        if (cd.startChar() >= 0 && cd.endChar() > cd.startChar()) {
            selectRange(cd.startChar(), cd.endChar());
        } else if (cd.lineNumber() > 0) {
            selectLine(cd.lineNumber());
        }
    }

    private String formatShortFieldTarget(String target) {
        if (target == null || target.isBlank()) return "Thanh bên";
        String lower = target.toLowerCase(Locale.ROOT);
        if (lower.contains("q0")) return "Q0";
        if (lower.contains("q1")) return "Q1";
        if (lower.contains("q2")) return "Q2";
        if (lower.contains("boost")) return "Boost";
        if (lower.contains("quantum")) return "Quantum";
        if (lower.contains("priority") || lower.contains("ưu tiên")) return "Ưu tiên";
        if (lower.contains("source") || lower.contains("nguồn")) return "Nguồn";
        if (lower.contains("dest") || lower.contains("đích")) return "Đích";
        return target;
    }

    public ListView<ConsoleDiagnostic> getErrorListView() {
        return lstErrors;
    }

    private void setupErrorListCellFactory() {
        lstErrors.setCellFactory(listView -> new ListCell<>() {
            private final BorderPane root = new BorderPane();
            private final Label lblSeverity = new Label();
            private final Label lblContent = new Label();
            private final Hyperlink lnkRelated = new Hyperlink();

            {
                root.setMinSize(0, 0);
                root.maxWidthProperty().bind(Bindings.createDoubleBinding(
                        () -> Math.max(0.0, getWidth() - getInsets().getLeft() - getInsets().getRight() - 2.0),
                        widthProperty(), insetsProperty()));
                root.prefWidthProperty().bind(Bindings.createDoubleBinding(
                        () -> Math.max(0.0, getWidth() - getInsets().getLeft() - getInsets().getRight() - 2.0),
                        widthProperty(), insetsProperty()));

                lblSeverity.getStyleClass().add("severity-tag");
                lblSeverity.setMinWidth(Region.USE_PREF_SIZE);
                BorderPane.setMargin(lblSeverity, new Insets(0, 8, 0, 0));
                BorderPane.setAlignment(lblSeverity, Pos.CENTER_LEFT);

                lblContent.getStyleClass().add("issue-content");
                lblContent.setWrapText(false);
                lblContent.setTextOverrun(OverrunStyle.ELLIPSIS);
                lblContent.setMinWidth(0);
                lblContent.setMaxWidth(Double.MAX_VALUE);
                BorderPane.setAlignment(lblContent, Pos.CENTER_LEFT);

                lnkRelated.getStyleClass().addAll("caption", "related-line-link");
                lnkRelated.setFocusTraversable(true);
                lnkRelated.setMinWidth(Region.USE_PREF_SIZE);
                BorderPane.setMargin(lnkRelated, new Insets(0, 4, 0, 8));
                BorderPane.setAlignment(lnkRelated, Pos.CENTER_RIGHT);

                root.setLeft(lblSeverity);
                root.setCenter(lblContent);
            }

            @Override
            protected void updateItem(ConsoleDiagnostic item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setGraphic(null);
                    setText(null);
                    setTooltip(null);
                } else {
                    lblSeverity.getStyleClass().removeAll("severity-error", "severity-warning", "severity-incomplete");
                    switch (item.severity()) {
                        case PARSE_ERROR, ERROR -> {
                            lblSeverity.setText("✖ Lỗi");
                            lblSeverity.getStyleClass().add("severity-error");
                        }
                        case WARNING -> {
                            lblSeverity.setText("⚠ Cảnh báo");
                            lblSeverity.getStyleClass().add("severity-warning");
                        }
                        case INCOMPLETE -> {
                            lblSeverity.setText("✎ Đang nhập");
                            lblSeverity.getStyleClass().add("severity-incomplete");
                        }
                    }

                    String locText = item.lineNumber() > 0 ? ("Dòng " + item.lineNumber() + ": ") :
                            (item.fieldTarget() != null ? ("[" + formatShortFieldTarget(item.fieldTarget()) + "] ") : "");
                    lblContent.setText(locText + item.title() + " — " + item.message());
                    setTooltip(new Tooltip(item.title() + "\n" + item.message()));

                    if (item.relatedLineNumber() > 0) {
                        lnkRelated.setText("[Dòng " + item.relatedLineNumber() + "]");
                        lnkRelated.setTooltip(new Tooltip("Di chuyển tới dòng ban đầu " + item.relatedLineNumber()));
                        lnkRelated.setVisible(true);
                        lnkRelated.setManaged(true);
                        lnkRelated.setOnAction(e -> {
                            selectLine(item.relatedLineNumber());
                            e.consume();
                        });
                        root.setRight(lnkRelated);
                    } else if (item.fieldTarget() != null) {
                        String shortTarget = formatShortFieldTarget(item.fieldTarget());
                        lnkRelated.setText("[" + shortTarget + "]");
                        lnkRelated.setTooltip(new Tooltip("Chuyển con trỏ tới ô tham số " + shortTarget));
                        lnkRelated.setVisible(true);
                        lnkRelated.setManaged(true);
                        lnkRelated.setOnAction(e -> {
                            if (sidebarFieldFocusHandler != null) {
                                sidebarFieldFocusHandler.accept(item.fieldTarget());
                            }
                            e.consume();
                        });
                        root.setRight(lnkRelated);
                    } else {
                        lnkRelated.setVisible(false);
                        lnkRelated.setManaged(false);
                        root.setRight(null);
                    }

                    setGraphic(root);
                    setText(null);
                }
            }
        });
    }

    public void repaintAll() {
        if (!consoleModeActive) return;
        // CSS, floating-label padding and scroll offsets may settle after the triggering property change.
        repaintPending = true;
        repaintGutter();
        repaintHighlights();
    }

    private void repaintGutter() {
        if (!consoleModeActive) return;

        double width = gutterCanvas.getWidth();
        double height = gutterCanvas.getHeight();
        if (width <= 0 || height <= 0) return;

        GraphicsContext gc = gutterCanvas.getGraphicsContext2D();
        gc.clearRect(0, 0, width, height);

        boolean dark = isDarkTheme();
        Color gutterBg = dark ? Color.web("#1e2029", 0.95) : Color.web("#f6f8fa", 0.95);
        Color gutterBorder = dark ? Color.web("#3f4455", 0.8) : Color.web("#d0d7de", 0.8);
        Color numColor = dark ? Color.web("#8b949e") : Color.web("#57606a");

        // Gutter background
        gc.setFill(gutterBg);
        gc.fillRect(0, 0, width, height);

        // Separator line
        gc.setStroke(gutterBorder);
        gc.setLineWidth(1.0);
        gc.strokeLine(width - 0.5, 0, width - 0.5, height);

        String text = editor.getText();
        if (text == null) text = "";

        List<Integer> lineStarts = computeLineStartOffsets(text);
        int totalLines = lineStarts.size();

        gc.setFont(Font.font("Consolas", 11.5));
        gc.setTextBaseline(VPos.CENTER);
        gc.setTextAlign(TextAlignment.RIGHT);

        for (int line = 1; line <= totalLines; line++) {
            Rectangle2D lineBounds = getLineBounds(line, lineStarts, text);
            if (lineBounds == null) continue;

            double lineY = lineBounds.getMinY();
            double lineH = lineBounds.getHeight();
            double centerY = lineY + (lineH / 2.0);

            // Cull if completely off screen
            if (lineY + lineH < 0 || lineY > height) continue;

            // Draw line marker on left if diagnostic exists
            if (lineDiagnosticsMap.containsKey(line)) {
                ConsoleDiagnostic diag = lineDiagnosticsMap.get(line);
                drawMarker(gc, diag.severity(), 12.0, centerY);
            }

            // Draw line number aligned right near separator
            gc.setFill(numColor);
            gc.fillText(String.valueOf(line), width - 8.0, centerY);
        }
    }

    private void repaintHighlights() {
        if (!consoleModeActive) {
            clearHighlights();
            return;
        }

        double width = highlightCanvas.getWidth();
        double height = highlightCanvas.getHeight();
        if (width <= 0 || height <= 0) return;

        GraphicsContext gc = highlightCanvas.getGraphicsContext2D();
        gc.clearRect(0, 0, width, height);

        if (currentDiagnostics.isEmpty()) return;

        String text = editor.getText();
        if (text == null || text.isEmpty()) return;

        // Clip highlights strictly to text content viewport (excluding borders and scrollbars)
        Bounds clipBounds = getContentClipBounds();

        gc.save();
        if (clipBounds != null) {
            gc.beginPath();
            gc.rect(clipBounds.getMinX(), clipBounds.getMinY(), clipBounds.getWidth(), clipBounds.getHeight());
            gc.clip();
        }

        for (ConsoleDiagnostic diag : currentDiagnostics) {
            int startChar = diag.startChar();
            int endChar = diag.endChar();

            if (startChar < 0 || endChar <= startChar || startChar >= text.length()) {
                continue;
            }

            Rectangle2D bounds = getTokenBounds(startChar, Math.min(endChar, text.length()));
            if (bounds == null) continue;

            // Cull if completely off canvas or outside clip
            if (clipBounds != null) {
                if (bounds.getMaxY() < clipBounds.getMinY() || bounds.getMinY() > clipBounds.getMaxY()) continue;
                if (bounds.getMaxX() < clipBounds.getMinX() || bounds.getMinX() > clipBounds.getMaxX()) continue;
            } else {
                if (bounds.getMaxY() < 0 || bounds.getMinY() > height) continue;
                if (bounds.getMaxX() < 0 || bounds.getMinX() > width) continue;
            }

            drawTokenHighlight(gc, diag.severity(), bounds.getMinX(), bounds.getMinY(), bounds.getWidth(), bounds.getHeight());
        }

        gc.restore();
    }

    public Rectangle2D getTokenBounds(int startChar, int endChar) {
        // 1. Preferred method: Text.rangeShape(start, end) inside TextArea content
        Text textNode = getTextNode();
        if (textNode != null) {
            PathElement[] elements = textNode.rangeShape(startChar, endChar);
            if (elements != null && elements.length > 0) {
                Path p = new Path(elements);
                p.setFill(Color.BLACK);
                p.setStroke(null);
                Bounds localBounds = p.getLayoutBounds();
                Bounds sceneBounds = textNode.localToScene(localBounds);
                Bounds canvasBounds = highlightCanvas.sceneToLocal(sceneBounds);
                if (canvasBounds != null) {
                    return new Rectangle2D(
                            canvasBounds.getMinX(),
                            canvasBounds.getMinY(),
                            canvasBounds.getWidth(),
                            canvasBounds.getHeight()
                    );
                }
            }
        }

        // 2. Fallback method: TextAreaSkin.getCharacterBounds(i)
        TextAreaSkin skin = getSkin();
        if (skin != null && startChar < editor.getText().length()) {
            Rectangle2D startB = skin.getCharacterBounds(startChar);
            Rectangle2D endB = skin.getCharacterBounds(Math.max(startChar, Math.min(editor.getText().length() - 1, endChar - 1)));
            if (startB != null && endB != null) {
                double x = startB.getMinX();
                double y = startB.getMinY();
                double w = Math.max(endB.getMaxX() - startB.getMinX(), startB.getWidth());
                double h = startB.getHeight();
                return new Rectangle2D(x, y, w, h);
            }
        }

        return null;
    }

    public Rectangle2D getLineBounds(int lineNumber, List<Integer> lineStarts, String text) {
        if (lineNumber < 1 || lineNumber > lineStarts.size()) return null;

        int lineStart = lineStarts.get(lineNumber - 1);
        // 1. A caret also has correct row geometry for blank and trailing empty lines.
        Text textNode = getTextNode();
        if (textNode != null) {
            PathElement[] elements = textNode.caretShape(lineStart, true);
            if (elements != null && elements.length > 0) {
                Path p = new Path(elements);
                Bounds sc = textNode.localToScene(p.getLayoutBounds());
                Bounds gb = gutterCanvas.sceneToLocal(sc);
                if (gb != null) {
                    return new Rectangle2D(gb.getMinX(), gb.getMinY(), gb.getWidth(), gb.getHeight());
                }
            }
        }

        // 2. Character bounds via skin
        TextAreaSkin skin = getSkin();
        if (skin != null && text.length() > 0) {
            int probe = Math.min(lineStart, text.length() - 1);
            Rectangle2D cb = skin.getCharacterBounds(probe);
            if (cb != null) {
                if (lineStart >= text.length()) {
                    // Empty trailing line: step down by height
                    Rectangle2D prev = skin.getCharacterBounds(text.length() - 1);
                    double prevH = prev != null ? prev.getHeight() : 20.0;
                    return new Rectangle2D(cb.getMinX(), cb.getMaxY(), cb.getWidth(), prevH);
                }
                return cb;
            }
        }

        // 3. Fallback proportional estimation
        double estimatedH = 20.0;
        double scrollTop = editor.getScrollTop();
        return new Rectangle2D(0, (lineNumber - 1) * estimatedH - scrollTop + 6.0, GUTTER_WIDTH, estimatedH);
    }

    private Bounds getContentClipBounds() {
        Node contentNode = editor.lookup(".content");
        if (contentNode != null) {
            Bounds sceneBounds = contentNode.localToScene(contentNode.getBoundsInLocal());
            return highlightCanvas.sceneToLocal(sceneBounds);
        }
        return highlightCanvas.getBoundsInLocal();
    }

    private int findLineForY(double y) {
        String text = editor.getText();
        if (text == null || text.isEmpty()) return 1;

        List<Integer> lineStarts = computeLineStartOffsets(text);
        for (int line = 1; line <= lineStarts.size(); line++) {
            Rectangle2D b = getLineBounds(line, lineStarts, text);
            if (b != null && y >= b.getMinY() && y <= b.getMaxY()) {
                return line;
            }
        }
        return 1;
    }

    private void clearHighlights() {
        GraphicsContext gc = highlightCanvas.getGraphicsContext2D();
        gc.clearRect(0, 0, highlightCanvas.getWidth(), highlightCanvas.getHeight());
    }

    private void drawTokenHighlight(GraphicsContext gc, ConsoleDiagnostic.Severity severity, double x, double y, double w, double h) {
        Color bgColor;
        Color strokeColor;
        double lineWidth;

        switch (severity) {
            case PARSE_ERROR, ERROR -> {
                bgColor = Color.rgb(248, 81, 73, 0.22);
                strokeColor = Color.web("#f85149");
                lineWidth = 2.0;
            }
            case WARNING -> {
                bgColor = Color.rgb(227, 179, 65, 0.22);
                strokeColor = Color.web("#e3b341");
                lineWidth = 1.6;
            }
            case INCOMPLETE -> {
                bgColor = Color.rgb(88, 166, 255, 0.20);
                strokeColor = Color.web("#58a6ff");
                lineWidth = 1.4;
            }
            default -> {
                return;
            }
        }

        // 1. Soft token background fill
        gc.setFill(bgColor);
        gc.fillRoundRect(x - 1.0, y, w + 2.0, h, 3, 3);

        // 2. Visible token underline
        gc.setStroke(strokeColor);
        gc.setLineWidth(lineWidth);
        gc.strokeLine(x - 0.5, y + h - 1.0, x + w + 0.5, y + h - 1.0);
    }

    private void drawMarker(GraphicsContext gc, ConsoleDiagnostic.Severity severity, double centerX, double centerY) {
        double radius = 4.0;
        switch (severity) {
            case PARSE_ERROR, ERROR -> {
                gc.setFill(Color.web("#f85149"));
                gc.fillOval(centerX - radius, centerY - radius, radius * 2, radius * 2);
                gc.setStroke(Color.web("#b62324"));
                gc.strokeOval(centerX - radius, centerY - radius, radius * 2, radius * 2);
            }
            case WARNING -> {
                gc.setFill(Color.web("#e3b341"));
                gc.fillOval(centerX - radius, centerY - radius, radius * 2, radius * 2);
            }
            case INCOMPLETE -> {
                gc.setFill(Color.web("#58a6ff"));
                gc.fillOval(centerX - radius, centerY - radius, radius * 2, radius * 2);
            }
        }
    }

    private TextAreaSkin getSkin() {
        return editor.getSkin() instanceof TextAreaSkin s ? s : null;
    }

    private Text getTextNode() {
        // The skin also contains a hidden prompt Text; its geometry is not the editor's text layout.
        for (Node node : editor.lookupAll(".text")) {
            if (node instanceof Text text && text.isVisible() && Objects.equals(text.getText(), editor.getText())) {
                return text;
            }
        }
        return null;
    }

    private boolean isDarkTheme() {
        try {
            if ("dark".equalsIgnoreCase(com.algorithmstudio.util.AppState.getInstance().getCurrentTheme())) {
                return true;
            }
            if (getScene() != null) {
                for (String sheet : getScene().getStylesheets()) {
                    if (sheet.contains("theme-dark")) return true;
                }
            }
        } catch (Exception ignored) {}
        return false;
    }

    private static boolean isMoreSevere(ConsoleDiagnostic a, ConsoleDiagnostic b) {
        return rankSeverity(a.severity()) > rankSeverity(b.severity());
    }

    private static int rankSeverity(ConsoleDiagnostic.Severity s) {
        return switch (s) {
            case ERROR, PARSE_ERROR -> 3;
            case WARNING -> 2;
            case INCOMPLETE -> 1;
        };
    }

    private static List<Integer> computeLineStartOffsets(String text) {
        List<Integer> list = new ArrayList<>();
        list.add(0);
        int len = text.length();
        for (int i = 0; i < len; i++) {
            if (text.charAt(i) == '\n') {
                list.add(i + 1);
            }
        }
        return list;
    }
}
