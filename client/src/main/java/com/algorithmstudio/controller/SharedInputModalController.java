package com.algorithmstudio.controller;

import com.algorithmstudio.component.FloatingFieldWrapper;
import com.algorithmstudio.component.FloatingLabelHelper;

import com.algorithmstudio.util.IconHelper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.input.Clipboard;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.Parent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.net.URL;
import java.util.List;
import java.util.ResourceBundle;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Shared Modal Shell Controller for Advanced Input Workspace (INPUT-01 / INPUT-05-FIX1).
 * Reusable shell across Graph and CPU domains with 2-column workspace layout.
 */
public class SharedInputModalController implements Initializable {

    // FXML Bindings - Header
    @FXML private VBox modalRoot;
    @FXML private Label lblModalStatus;
    @FXML private Button btnCloseModal;
    @FXML private ToggleButton navSource;
    @FXML private ToggleButton navNormalized;
    @FXML private ToggleButton navValidation;
    @FXML private ToggleButton navSummary;
    private List<ToggleButton> navigationButtons;

    // FXML Bindings - Left Column Config Slot
    @FXML private VBox vboxLeftConfig;
    @FXML private StackPane iconConfigSection;
    @FXML private VBox configSlot;
    @FXML private HBox fileActions;

    // FXML Bindings - Right Workspace & Tabs
    @FXML private TabPane tabPaneWorkspace;
    @FXML private Tab tabSource;
    @FXML private Tab tabNormalized;
    @FXML private Tab tabValidation;
    @FXML private Tab tabSummary;

    // FXML Bindings - Editor Controls
    @FXML private VBox editorWrapper;
    @FXML private ComboBox<String> cmbFormatSelector;
    @FXML private Button btnLoadFile;
    @FXML private Button btnPasteClipboard;
    @FXML private TextArea txtRawEditor;
    @FXML private Label lblEditorHint;
    @FXML private StackPane iconFileHint;

    // FXML Bindings - Tab Views
    @FXML private Label lblNormalizedHeaderTitle;
    @FXML private Label lblConversionInfo;
    @FXML private HBox toolbarNormalized;
    @FXML private ComboBox<String> cmbNormalizedTargetFormat;
    @FXML private Button btnCopyNormalized;
    @FXML private Button btnSaveNormalized;
    @FXML private TextArea txtNormalizedPreview;
    @FXML private Label lblValidationCount;
    @FXML private ListView<String> lstValidationDiagnostics;
    @FXML private Label lblSummaryOverview;
    @FXML private Label lblSummaryExecution;
    @FXML private VBox summaryCardsContainer;

    // FXML Bindings - Footer Controls
    @FXML private Button btnClear;
    @FXML private Button btnSample;
    @FXML private Button btnCancel;
    @FXML private Button btnApply;
    @FXML private Button btnApplyRun;

    // Domain Event Callbacks
    private Runnable onCloseCallback;
    private Runnable onCancelCallback;
    private Consumer<String> onApplyCallback;
    private Consumer<String> onApplyRunCallback;
    private Runnable onSampleCallback;
    private Runnable onClearCallback;
    private Runnable onLoadFileCallback;
    private Consumer<String> editorChangeListener;
    private Consumer<String> formatChangeListener;
    private Consumer<String> normalizedTargetFormatChangeListener;
    private Predicate<Boolean> applyGuard;

    private boolean isUpdatingProgrammatically = false;
    private String normalizedFileBaseName = "graph_normalized";
    private final ObservableList<String> validationListItems = FXCollections.observableArrayList();

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        navigationButtons = List.of(navSource, navNormalized, navValidation, navSummary);
        for (int i = 0; i < navigationButtons.size(); i++) {
            int index = i;
            ToggleButton button = navigationButtons.get(i);
            button.setOnAction(event -> selectTab(index));
            button.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
                if (event.getCode() == KeyCode.ENTER) {
                    selectTab(index);
                    event.consume();
                } else if (event.getCode() == KeyCode.LEFT || event.getCode() == KeyCode.RIGHT) {
                    int next = Math.floorMod(index + (event.getCode() == KeyCode.LEFT ? -1 : 1), navigationButtons.size());
                    selectTab(next);
                    navigationButtons.get(next).requestFocus();
                    event.consume();
                }
            });
        }
        tabPaneWorkspace.getSelectionModel().selectedIndexProperty().addListener((obs, oldIndex, newIndex) -> {
            if (newIndex.intValue() >= 0) navigationButtons.get(newIndex.intValue()).setSelected(true);
        });
        modalRoot.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() == KeyCode.ESCAPE) {
                handleClose();
                event.consume();
                return;
            }
            if (event.getCode() == KeyCode.TAB && event.isControlDown()) {
                int index = Math.floorMod(getSelectedTabIndex() + (event.isShiftDown() ? -1 : 1), navigationButtons.size());
                selectTab(index);
                navigationButtons.get(index).requestFocus();
                event.consume();
                return;
            }
            if (event.getCode() == KeyCode.TAB && !event.isControlDown() && !event.isAltDown() && !event.isMetaDown()) {
                java.util.ArrayList<Node> controls = new java.util.ArrayList<>();
                controls.addAll(navigationButtons);
                controls.add(btnCloseModal);
                collectConfigControls(configSlot, controls);
                int selected = tabPaneWorkspace.getSelectionModel().getSelectedIndex();
                if (selected == 0) controls.add(txtRawEditor);
                else if (selected == 1) {
                    collectConfigControls(toolbarNormalized, controls);
                    controls.add(txtNormalizedPreview);
                }
                else if (selected == 2) controls.add(lstValidationDiagnostics);
                controls.addAll(List.of(btnClear, btnSample, btnCancel, btnApply, btnApplyRun));
                controls.removeIf(node -> node.isDisabled() || !isTreeVisible(node) || !node.isFocusTraversable());
                Node focus = modalRoot.getScene().getFocusOwner();
                int index = controls.indexOf(focus);
                if (!controls.isEmpty()) controls.get(Math.floorMod(index + (event.isShiftDown() ? -1 : 1), controls.size())).requestFocus();
                event.consume();
            }
        });

        // Render Header & Section Icons using Lucide helper
        if (btnCloseModal != null) {
            btnCloseModal.setGraphic(IconHelper.createIcon("x", 16, "icon"));
            btnCloseModal.setDefaultButton(false);
            btnCloseModal.setOnAction(e -> handleClose());
        }
        if (iconConfigSection != null) {
            iconConfigSection.getChildren().setAll(IconHelper.createIcon("sliders-horizontal", 16, "icon"));
        }
        if (iconFileHint != null) {
            iconFileHint.getChildren().setAll(IconHelper.createIcon("info", 14, "icon-muted"));
        }

        // Initialize Format Selector Defaults (neutral JSON until domain sets options)
        if (cmbFormatSelector != null) {
            cmbFormatSelector.getItems().setAll("JSON (Canonical)");
            cmbFormatSelector.getSelectionModel().selectFirst();
            cmbFormatSelector.valueProperty().addListener((obs, oldVal, newVal) -> {
                if (!isUpdatingProgrammatically && formatChangeListener != null && newVal != null) {
                    formatChangeListener.accept(newVal);
                }
            });
        }

        // Bind Diagnostics List
        if (lstValidationDiagnostics != null) {
            lstValidationDiagnostics.setItems(validationListItems);
            lstValidationDiagnostics.setCellFactory(list -> new ListCell<>() {
                private final Label label = new Label();
                { label.setWrapText(true); label.maxWidthProperty().bind(list.widthProperty().subtract(40)); }
                @Override protected void updateItem(String item, boolean empty) {
                    super.updateItem(item, empty); label.setText(item); setText(null); setGraphic(empty ? null : label);
                }
            });
        }

        // Listen for raw editor text changes
        if (txtRawEditor != null) {
            setEditorSurface(txtRawEditor, "Dữ liệu nguồn");
            txtRawEditor.textProperty().addListener((obs, oldVal, newVal) -> {
                if (!isUpdatingProgrammatically && editorChangeListener != null) {
                    editorChangeListener.accept(newVal != null ? newVal : "");
                }
            });
        }

        // Ensure all action buttons are defaultButton=false
        if (btnLoadFile != null) btnLoadFile.setDefaultButton(false);
        if (btnPasteClipboard != null) btnPasteClipboard.setDefaultButton(false);
        if (btnClear != null) btnClear.setDefaultButton(false);
        if (btnSample != null) btnSample.setDefaultButton(false);
        if (btnCancel != null) btnCancel.setDefaultButton(false);
        if (btnApply != null) btnApply.setDefaultButton(false);
        if (btnApplyRun != null) btnApplyRun.setDefaultButton(false);
        if (btnCopyNormalized != null) {
            btnCopyNormalized.setDefaultButton(false);
            btnCopyNormalized.setOnAction(e -> handleCopyNormalized());
        }
        if (btnSaveNormalized != null) {
            btnSaveNormalized.setDefaultButton(false);
            btnSaveNormalized.setOnAction(e -> handleSaveNormalized());
        }
        if (cmbNormalizedTargetFormat != null) {
            cmbNormalizedTargetFormat.getItems().setAll("JSON (Canonical)", "Plaintext", "XML");
            cmbNormalizedTargetFormat.getSelectionModel().selectFirst();
            FloatingLabelHelper.wrap(cmbNormalizedTargetFormat, "Chuyển đổi");
            cmbNormalizedTargetFormat.valueProperty().addListener((obs, oldVal, newVal) -> {
                if (!isUpdatingProgrammatically && normalizedTargetFormatChangeListener != null && newVal != null) {
                    normalizedTargetFormatChangeListener.accept(newVal);
                }
            });
        }

        // Toolbar Buttons
        if (btnPasteClipboard != null) {
            btnPasteClipboard.setOnAction(e -> handlePasteClipboard());
        }
        if (btnLoadFile != null) {
            btnLoadFile.setOnAction(e -> {
                if (onLoadFileCallback != null) {
                    onLoadFileCallback.run();
                }
            });
        }

        // Footer Actions
        if (btnClear != null) {
            btnClear.setOnAction(e -> handleClear());
        }
        if (btnSample != null) {
            btnSample.setOnAction(e -> handleSample());
        }
        if (btnCancel != null) {
            btnCancel.setOnAction(e -> handleCancel());
        }
        if (btnApply != null) {
            btnApply.setOnAction(e -> handleApply());
        }
        if (btnApplyRun != null) {
            btnApplyRun.setOnAction(e -> handleApplyRun());
        }

        // Initial state: disabled apply buttons, status "Chưa kiểm tra"
        resetState();
    }

    private void collectConfigControls(Parent parent, java.util.List<Node> controls) {
        for (Node child : parent.getChildrenUnmodifiable()) {
            if (child instanceof Control control && !(control instanceof Label)) {
                if (control.isFocusTraversable()) controls.add(control);
            } else if (child instanceof Parent nested) collectConfigControls(nested, controls);
        }
    }

    private boolean isTreeVisible(Node node) {
        for (Node current = node; current != null; current = current.getParent()) {
            if (!current.isVisible()) return false;
        }
        return true;
    }

    // --- Clean Slate Reset for Every Opening ---
    public void resetState() {
        isUpdatingProgrammatically = true;
        try {
            setTitle("Nhập liệu nâng cao");
            setSubtitle("Cấu hình tham số, chỉnh sửa dữ liệu thô và kiểm tra ràng buộc trước khi phân tích");
            setStatus("Chưa kiểm tra", "badge-neutral");
            setApplyEnabled(false);
            setApplyRunEnabled(false);
            setApplyRunLabel("Áp dụng & Chạy");

            if (txtRawEditor != null) txtRawEditor.setText("");
            if (txtNormalizedPreview != null) txtNormalizedPreview.setText("");
            if (lblConversionInfo != null) lblConversionInfo.setText("");

            validationListItems.clear();
            if (lblValidationCount != null) lblValidationCount.setText("0 lỗi • 0 cảnh báo");

            setSummary("Chưa có dữ liệu nhập.", "Mặc định hệ thống.");
            selectTab(0);

            if (configSlot != null) {
                configSlot.getChildren().clear();
                VBox placeholder = new VBox(8);
                placeholder.getStyleClass().add("config-placeholder-card");
                Label title = new Label("Cấu hình miền");
                title.getStyleClass().addAll("caption", "font-weight-bold");
                Label desc = new Label("Khung cấu hình dành cho các tham số riêng của thuật toán.");
                desc.getStyleClass().addAll("caption", "text-muted");
                desc.setWrapText(true);
                placeholder.getChildren().addAll(title, desc);
                configSlot.getChildren().addAll(placeholder, fileActions);
            }

            // Clear callbacks to prevent cross-domain contamination
            onCloseCallback = null;
            onCancelCallback = null;
            onApplyCallback = null;
            onApplyRunCallback = null;
            onSampleCallback = null;
            onClearCallback = null;
            onLoadFileCallback = null;
            editorChangeListener = null;
            formatChangeListener = null;
            normalizedTargetFormatChangeListener = null;
            applyGuard = null;
            setFormatOptions(List.of("JSON (Canonical)"), "JSON (Canonical)");
            if (cmbNormalizedTargetFormat != null) {
                cmbNormalizedTargetFormat.getItems().setAll("JSON (Canonical)");
                cmbNormalizedTargetFormat.setValue("JSON (Canonical)");
                cmbNormalizedTargetFormat.setDisable(true);
            }
            if (btnCopyNormalized != null) btnCopyNormalized.setDisable(true);
            if (btnSaveNormalized != null) btnSaveNormalized.setDisable(true);
            normalizedFileBaseName = "graph_normalized";
            setNormalizedToolbarVisible(false);
            setNormalizedHeaderTitle("Dữ liệu chuẩn hóa (Canonical Preview)");
            txtRawEditor.setEditable(true);
            txtRawEditor.setOnDragOver(null);
            txtRawEditor.setOnDragDropped(null);
        } finally {
            isUpdatingProgrammatically = false;
        }
    }

    // --- Public Configuration & Data APIs ---

    public void setTitle(String title) {
        modalRoot.setAccessibleText(title);
    }

    public void setSubtitle(String subtitle) {
        modalRoot.setAccessibleHelp(subtitle);
    }

    public void setStatus(String statusText, String badgeStyleClass) {
        if (lblModalStatus != null) {
            lblModalStatus.setText(statusText);
            lblModalStatus.getStyleClass().clear();
            lblModalStatus.getStyleClass().add("status-badge");
            if (badgeStyleClass != null && !badgeStyleClass.isBlank()) {
                lblModalStatus.getStyleClass().add(badgeStyleClass);
            } else {
                lblModalStatus.getStyleClass().add("badge-neutral");
            }
        }
    }

    public void setConfigContent(Node configNode) {
        if (configSlot != null && configNode != null) {
            configSlot.getChildren().setAll(configNode, fileActions);
        }
    }

    public VBox getConfigSlot() {
        return configSlot;
    }

    public void setEditorText(String text) {
        isUpdatingProgrammatically = true;
        try {
            if (txtRawEditor != null) {
                txtRawEditor.setText(text != null ? text : "");
            }
        } finally {
            isUpdatingProgrammatically = false;
        }
    }

    public String getEditorText() {
        return txtRawEditor != null ? txtRawEditor.getText() : "";
    }

    public TextArea getEditorControl() {
        return txtRawEditor;
    }

    public void setEditorHint(String hint) { lblEditorHint.setText(hint); btnLoadFile.setTooltip(new Tooltip(hint)); }
    public ComboBox<String> getFormatControl() { return cmbFormatSelector; }
    public void setApplyGuard(Predicate<Boolean> guard) { applyGuard = guard; }

    public void setNormalizedPreview(String text) {
        if (txtNormalizedPreview != null) {
            txtNormalizedPreview.setText(text != null ? text : "");
        }
    }

    public String getNormalizedPreview() {
        return txtNormalizedPreview != null ? txtNormalizedPreview.getText() : "";
    }

    public void setNormalizedHeaderTitle(String title) {
        if (lblNormalizedHeaderTitle != null && title != null) {
            lblNormalizedHeaderTitle.setText(title);
        }
    }

    public void setNormalizedToolbarVisible(boolean visible) {
        if (toolbarNormalized != null) {
            toolbarNormalized.setVisible(visible);
            toolbarNormalized.setManaged(visible);
        }
    }

    public void setConversionInfo(String text) {
        if (lblConversionInfo != null) {
            lblConversionInfo.setText(text != null ? text : "");
        }
    }

    public void setValidationDiagnostics(List<String> items, int errorCount, int warningCount) {
        validationListItems.clear();
        if (items != null) {
            validationListItems.addAll(items);
        }
        if (lblValidationCount != null) {
            lblValidationCount.setText(errorCount + " lỗi • " + warningCount + " cảnh báo");
        }
    }

    public void setSummary(String overviewText, String executionText) {
        if (lblSummaryOverview != null) {
            lblSummaryOverview.setText(overviewText != null ? overviewText : "");
        }
        if (lblSummaryExecution != null) {
            lblSummaryExecution.setText(executionText != null ? executionText : "");
        }
    }

    public void setFormatOptions(List<String> formats, String defaultFormat) {
        if (cmbFormatSelector != null && formats != null && !formats.isEmpty()) {
            isUpdatingProgrammatically = true;
            try {
                cmbFormatSelector.getItems().setAll(formats);
                if (defaultFormat != null && formats.contains(defaultFormat)) {
                    cmbFormatSelector.getSelectionModel().select(defaultFormat);
                } else {
                    cmbFormatSelector.getSelectionModel().selectFirst();
                }
            } finally {
                isUpdatingProgrammatically = false;
            }
        }
    }

    public String getSelectedFormat() {
        return cmbFormatSelector != null ? cmbFormatSelector.getValue() : "JSON (Canonical)";
    }

    public void setApplyEnabled(boolean enabled) {
        if (btnApply != null) {
            btnApply.setDisable(!enabled);
        }
    }

    public boolean isApplyButtonDisabled() {
        return btnApply != null && btnApply.isDisable();
    }

    public void setApplyRunEnabled(boolean enabled) {
        if (btnApplyRun != null) {
            btnApplyRun.setDisable(!enabled);
        }
    }

    public void setApplyRunLabel(String label) {
        if (btnApplyRun != null && label != null) {
            btnApplyRun.setText(label);
        }
    }

    public void selectTab(int index) {
        if (tabPaneWorkspace != null && index >= 0 && index < tabPaneWorkspace.getTabs().size()) {
            tabPaneWorkspace.getSelectionModel().select(index);
            navigationButtons.get(index).setSelected(true);
        }
    }

    public int getSelectedTabIndex() {
        return tabPaneWorkspace != null ? tabPaneWorkspace.getSelectionModel().getSelectedIndex() : 0;
    }

    public TabPane getTabPane() {
        return tabPaneWorkspace;
    }

    public String getStatusText() {
        return lblModalStatus != null ? lblModalStatus.getText() : "";
    }

    public void requestFocusInitial() {
        if (txtRawEditor != null) {
            txtRawEditor.requestFocus();
        } else if (btnCloseModal != null) {
            btnCloseModal.requestFocus();
        }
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
            targetHeight = Math.max(640, Math.min(820, windowHeight * 0.80));
        }
        targetHeight = Math.min(targetHeight, windowHeight * 0.96);

        modalRoot.setMinWidth(targetWidth);
        modalRoot.setPrefWidth(targetWidth);
        modalRoot.setMaxWidth(targetWidth);

        modalRoot.setMinHeight(targetHeight);
        modalRoot.setPrefHeight(targetHeight);
        modalRoot.setMaxHeight(targetHeight);
    }

        public void setEditorSurface(Node surface, String labelText) {
        if (editorWrapper == null || surface == null) return;
        VBox.setVgrow(surface, Priority.ALWAYS);
        Node wrapped;
        if (surface instanceof FloatingFieldWrapper ffw) {
            wrapped = ffw;
        } else if (surface instanceof Control ctrl) {
            wrapped = FloatingLabelHelper.wrap(ctrl, labelText);
        } else if (surface instanceof Region reg) {
            wrapped = FloatingLabelHelper.wrapRegion(reg, labelText);
        } else {
            wrapped = surface;
        }
        VBox.setVgrow(wrapped, Priority.ALWAYS);
        editorWrapper.getChildren().setAll(wrapped);
    }

    public VBox getModalRoot() { return modalRoot; }
    public VBox getEditorWrapper() { return editorWrapper; }
    public Label getModalStatusLabel() { return lblModalStatus; }
    public Button getApplyButton() { return btnApply; }
    public Button getApplyRunButton() { return btnApplyRun; }
    public boolean isApplyEnabled() { return btnApply != null && !btnApply.isDisable(); }
    public boolean isApplyRunEnabled() { return btnApplyRun != null && !btnApplyRun.isDisable(); }
    public HBox getNormalizedToolbar() { return toolbarNormalized; }
    public ComboBox<String> getNormalizedTargetFormatControl() { return cmbNormalizedTargetFormat; }
    public Button getCopyNormalizedButton() { return btnCopyNormalized; }
    public Button getSaveNormalizedButton() { return btnSaveNormalized; }
    public String getSelectedNormalizedTargetFormat() {
        return cmbNormalizedTargetFormat != null && cmbNormalizedTargetFormat.getValue() != null
                ? cmbNormalizedTargetFormat.getValue() : "JSON (Canonical)";
    }
    public void setNormalizedTargetFormatOptions(List<String> formats, String defaultFormat) {
        if (cmbNormalizedTargetFormat != null && formats != null && !formats.isEmpty()) {
            isUpdatingProgrammatically = true;
            try {
                cmbNormalizedTargetFormat.getItems().setAll(formats);
                if (defaultFormat != null && formats.contains(defaultFormat)) {
                    cmbNormalizedTargetFormat.setValue(defaultFormat);
                } else {
                    cmbNormalizedTargetFormat.getSelectionModel().selectFirst();
                }
            } finally {
                isUpdatingProgrammatically = false;
            }
        }
    }
    public void setNormalizedControlsEnabled(boolean enabled) {
        if (cmbNormalizedTargetFormat != null) cmbNormalizedTargetFormat.setDisable(!enabled);
        if (btnCopyNormalized != null) btnCopyNormalized.setDisable(!enabled);
        if (btnSaveNormalized != null) btnSaveNormalized.setDisable(!enabled);
    }
    public void setNormalizedTargetFormatChangeListener(Consumer<String> listener) {
        this.normalizedTargetFormatChangeListener = listener;
    }

    public void setNormalizedFileBaseName(String baseName) {
        this.normalizedFileBaseName = (baseName != null && !baseName.isBlank()) ? baseName : "graph_normalized";
    }

    public String getNormalizedFileBaseName() {
        return normalizedFileBaseName;
    }

    // --- Callbacks Wiring ---
    public void setOnCloseCallback(Runnable onClose) { this.onCloseCallback = onClose; }
    public void setOnCancelCallback(Runnable onCancel) { this.onCancelCallback = onCancel; }
    public void setOnApplyCallback(Consumer<String> onApply) { this.onApplyCallback = onApply; }
    public void setOnApplyAndRunCallback(Consumer<String> onApplyRun) { this.onApplyRunCallback = onApplyRun; }
    public void setOnSampleCallback(Runnable onSample) { this.onSampleCallback = onSample; }
    public void setOnClearCallback(Runnable onClear) { this.onClearCallback = onClear; }
    public void setOnLoadFileCallback(Runnable onLoadFile) { this.onLoadFileCallback = onLoadFile; }
    public void setEditorChangeListener(Consumer<String> listener) { this.editorChangeListener = listener; }
    public void setFormatChangeListener(Consumer<String> listener) { this.formatChangeListener = listener; }

    // --- Private Handlers ---
    private void handleClose() {
        if (onCancelCallback != null) {
            onCancelCallback.run();
        }
        if (onCloseCallback != null) {
            onCloseCallback.run();
        }
    }

    private void handleCancel() {
        handleClose();
    }

    private void handlePasteClipboard() {
        try {
            Clipboard clipboard = Clipboard.getSystemClipboard();
            if (clipboard.hasString() && txtRawEditor != null && txtRawEditor.isEditable()) {
                txtRawEditor.setText(clipboard.getString());
                selectTab(0);
            }
        } catch (Exception e) {
            // System clipboard empty or fallback
        }
    }

    private void handleCopyNormalized() {
        String text = txtNormalizedPreview != null ? txtNormalizedPreview.getText() : "";
        if (text == null || text.isBlank()) {
            setStatus("Không có dữ liệu để sao chép", "badge-warning");
            return;
        }
        try {
            Clipboard clipboard = Clipboard.getSystemClipboard();
            javafx.scene.input.ClipboardContent content = new javafx.scene.input.ClipboardContent();
            content.putString(text);
            clipboard.setContent(content);
            setStatus("Đã sao chép vào bộ nhớ tạm", "badge-success");
        } catch (Exception ex) {
            setStatus("Lỗi sao chép: " + ex.getMessage(), "badge-danger");
        }
    }

    private void handleSaveNormalized() {
        String text = txtNormalizedPreview != null ? txtNormalizedPreview.getText() : "";
        if (text == null || text.isBlank()) {
            setStatus("Không có dữ liệu để lưu", "badge-warning");
            return;
        }
        try {
            com.algorithmstudio.service.input.InputSupport.checkSize(text);
            javafx.stage.FileChooser chooser = new javafx.stage.FileChooser();
            chooser.setTitle("Lưu dữ liệu chuẩn hóa");
            String format = getSelectedNormalizedTargetFormat();
            String ext = format.contains("CSV") ? "*.csv" : format.contains("Plaintext") ? "*.txt" : format.contains("XML") ? "*.xml" : "*.json";
            chooser.getExtensionFilters().add(new javafx.stage.FileChooser.ExtensionFilter("Dữ liệu " + format, ext));
            chooser.setInitialFileName(normalizedFileBaseName + "." + (ext.replace("*.", "")));
            java.io.File file = chooser.showSaveDialog(txtNormalizedPreview.getScene() != null ? txtNormalizedPreview.getScene().getWindow() : null);
            if (file != null) {
                java.nio.file.Files.writeString(file.toPath(), text, java.nio.charset.StandardCharsets.UTF_8);
                setStatus("Đã lưu tệp: " + file.getName(), "badge-success");
            }
        } catch (Exception ex) {
            setStatus("Lỗi lưu tệp: " + ex.getMessage(), "badge-danger");
        }
    }

    private void handleClear() {
        setEditorText("");
        setNormalizedPreview("");
        setConversionInfo("");
        setValidationDiagnostics(List.of("Chưa có dữ liệu kiểm tra."), 0, 0);
        setStatus("Chưa kiểm tra", "badge-neutral");
        setApplyEnabled(false);
        setApplyRunEnabled(false);
        if (onClearCallback != null) {
            onClearCallback.run();
        }
    }

    private void handleSample() {
        if (onSampleCallback != null) {
            onSampleCallback.run();
        }
    }

    private void handleApply() {
        if (applyGuard != null && !applyGuard.test(false)) return;
        if (onApplyCallback != null) {
            onApplyCallback.accept(getEditorText());
        }
        if (onCloseCallback != null) {
            onCloseCallback.run();
        }
    }

    private void handleApplyRun() {
        if (applyGuard != null && !applyGuard.test(true)) return;
        if (onApplyRunCallback != null) {
            onApplyRunCallback.accept(getEditorText());
        } else if (onApplyCallback != null) {
            onApplyCallback.accept(getEditorText());
        }
        if (onCloseCallback != null) {
            onCloseCallback.run();
        }
    }
}
