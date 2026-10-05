package com.algorithmstudio.controller;

import com.algorithmstudio.service.input.*;
import javafx.scene.control.*;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.*;
import javafx.stage.FileChooser;
import java.io.File;
import java.util.*;
import java.util.function.BiConsumer;

/** Draft workspace shared by domains; committed data is delivered only by Apply (INPUT-05-FIX1). */
public abstract class InputWorkspaceController<T> {
    protected final SharedInputModalController shell;
    protected final VBox config = new VBox(10);
    private final ComboBox<String> inputMode = new ComboBox<>();
    private final Label fileInfo = new Label();
    private final String sample;
    private final BiConsumer<T, Boolean> commit;
    protected T normalized;
    private List<InputDiagnostic> diagnostics = List.of();

    protected InputWorkspaceController(SharedInputModalController shell, String sample, BiConsumer<T, Boolean> commit) {
        this.shell = shell; this.sample = sample; this.commit = commit;
        inputMode.setId("inputMode"); inputMode.getItems().setAll("Nhập tay", "Từ file"); inputMode.setValue("Nhập tay"); inputMode.setMaxWidth(Double.MAX_VALUE);
        fileInfo.setWrapText(true); fileInfo.getStyleClass().add("caption");
        fileInfo.setVisible(false); fileInfo.setManaged(false); // Hide file info by default unless actual file selected

        addField("Cách nhập", inputMode);
        addField("Định dạng đầu vào", shell.getFormatControl());
        config.getChildren().add(fileInfo);

        inputMode.valueProperty().addListener((o, a, b) -> {
            shell.getEditorControl().setEditable("Nhập tay".equals(b));
        });
        shell.setOnLoadFileCallback(this::chooseFile);
        shell.setEditorChangeListener(raw -> invalidate());
        shell.setFormatChangeListener(format -> invalidate());
        shell.setOnClearCallback(() -> {
            fileInfo.setText(""); fileInfo.setVisible(false); fileInfo.setManaged(false);
            invalidate();
        });
        shell.setOnSampleCallback(() -> {
            inputMode.setValue("Nhập tay");
            shell.setFormatOptions(formats(), "JSON"); shell.setEditorText(sample);
            sampleContext();
            fileInfo.setText(""); fileInfo.setVisible(false); fileInfo.setManaged(false);
            invalidate(); validate(false);
        });
        shell.setOnApplyCallback(raw -> apply(false));
        shell.setOnApplyAndRunCallback(raw -> apply(true));
        shell.setApplyGuard(run -> validate(true));
        shell.getEditorControl().setOnDragOver(e -> {
            if (e.getDragboard().hasFiles()) e.acceptTransferModes(TransferMode.COPY);
            e.consume();
        });
        shell.getEditorControl().setOnDragDropped(e -> {
            boolean loaded = e.getDragboard().hasFiles() && e.getDragboard().getFiles().size() == 1 && loadFile(e.getDragboard().getFiles().get(0));
            e.setDropCompleted(loaded); e.consume();
        });
    }

    protected VBox addField(String title, javafx.scene.Node field) {
        Label label = new Label(title); label.getStyleClass().add("caption");
        if (field instanceof Control c) { c.setAccessibleText(title); label.setLabelFor(c); }
        VBox box = new VBox(4, label, field);
        config.getChildren().add(box);
        return box;
    }

    protected void finish(String initial) {
        Button normalize = new Button("Chuẩn hóa dữ liệu"); normalize.setId("inputNormalize"); normalize.getStyleClass().add("btn-secondary"); normalize.setMaxWidth(Double.MAX_VALUE);
        normalize.setOnAction(e -> { validate(false); shell.selectTab(1); });
        Button validate = new Button("Kiểm tra hợp lệ"); validate.setId("inputValidate"); validate.getStyleClass().add("btn-secondary"); validate.setMaxWidth(Double.MAX_VALUE);
        validate.setOnAction(e -> { validate(false); shell.selectTab(2); });
        config.getChildren().addAll(normalize, validate);
        shell.setConfigContent(config); shell.setFormatOptions(formats(), "JSON"); shell.setEditorText(initial);
        shell.setEditorHint("Kéo thả một tệp hoặc nhập tay • " + String.join(", ", formats()) + " • UTF-8 • tối đa 2 MB");
        invalidate(); validate(false);
    }

    protected abstract List<String> formats();
    protected abstract T parse();
    protected abstract List<InputDiagnostic> check(T value);
    protected abstract String canonical(T value);
    protected abstract String summary(T value);
    protected abstract String context();
    protected void sampleContext() {}

    public void invalidate() {
        normalized = null; diagnostics = List.of();
        shell.setNormalizedPreview(""); shell.setStatus("Chưa kiểm tra", "badge-neutral");
        shell.setApplyEnabled(false); shell.setApplyRunEnabled(false);
        shell.setValidationDiagnostics(List.of("Chưa kiểm tra • Chuẩn hóa hoặc kiểm tra dữ liệu để tiếp tục."), 0, 0);
        shell.setConversionInfo(shell.getSelectedFormat() + " → JSON");
        shell.setSummary("Chưa kiểm tra • " + shell.getSelectedFormat() + " → JSON", context());
    }

    public boolean validate(boolean reveal) {
        try {
            normalized = parse(); diagnostics = check(normalized);
            String canonical = canonical(normalized);
            InputSupport.checkSize(canonical);
            shell.setNormalizedPreview(canonical);
            shell.setConversionInfo(shell.getSelectedFormat() + " → JSON");
            long errors = diagnostics.stream().filter(d -> d.severity() != InputDiagnostic.Severity.WARNING).count();
            long warnings = diagnostics.size() - errors;
            String state = errors > 0 ? "Có lỗi" : warnings > 0 ? "Cảnh báo" : "Sẵn sàng";
            shell.setStatus(state, errors > 0 ? "badge-danger" : warnings > 0 ? "badge-warning" : "badge-success");
            shell.setValidationDiagnostics(diagnostics.isEmpty() ? List.of("✓ Sẵn sàng • Dữ liệu hợp lệ.") : diagnostics.stream().map(InputDiagnostic::display).toList(), (int)errors, (int)warnings);
            shell.setSummary(summary(normalized) + "\nChuyển đổi: " + shell.getSelectedFormat() + " → JSON\nTrạng thái: " + state, context());
            shell.setApplyEnabled(errors == 0); shell.setApplyRunEnabled(errors == 0);
            if (reveal && errors > 0) shell.selectTab(2);
            return errors == 0;
        } catch (IllegalArgumentException ex) {
            normalized = null;
            InputDiagnostic.Severity severity = ex instanceof InputValidationException ? InputDiagnostic.Severity.ERROR : InputDiagnostic.Severity.PARSE_ERROR;
            InputDiagnostic issue = new InputDiagnostic(severity, "Không thể chuẩn hóa", ex.getMessage(), "Dữ liệu nguồn");
            diagnostics = List.of(issue);
            shell.setNormalizedPreview(""); shell.setStatus("Có lỗi", "badge-danger");
            shell.setConversionInfo(shell.getSelectedFormat() + " → JSON");
            shell.setApplyEnabled(false); shell.setApplyRunEnabled(false);
            shell.setValidationDiagnostics(List.of(issue.display()), 1, 0);
            shell.setSummary("Chuyển đổi: " + shell.getSelectedFormat() + " → JSON\nTrạng thái: " + (severity == InputDiagnostic.Severity.ERROR ? "Có lỗi dữ liệu" : "Có lỗi cú pháp"), context());
            if (reveal) shell.selectTab(2);
            return false;
        }
    }

    private void apply(boolean run) {
        commit.accept(normalized, run);
    }

    public boolean loadFile(File file) {
        try {
            String name = file.getName().toLowerCase(Locale.ROOT);
            String format = name.endsWith(".json") ? "JSON" : name.endsWith(".xml") ? "XML" : name.endsWith(".csv") ? "CSV" : name.endsWith(".txt") ? "Plaintext" : null;
            if (format == null || !formats().contains(format)) throw new IllegalArgumentException("Định dạng tệp không được hỗ trợ. Chọn " + String.join(", ", formats()) + ".");
            String raw = InputSupport.readFile(file.toPath());
            inputMode.setValue("Từ file"); shell.setFormatOptions(formats(), format); shell.setEditorText(raw);
            fileInfo.setText(file.getName() + " • " + format + " • UTF-8");
            fileInfo.setVisible(true); fileInfo.setManaged(true);
            invalidate(); validate(false);
            return true;
        } catch (java.io.IOException | IllegalArgumentException ex) {
            invalidate(); shell.setStatus("Có lỗi", "badge-danger");
            shell.setValidationDiagnostics(List.of("Lỗi đọc tệp • " + ex.getMessage()), 1, 0); shell.selectTab(2);
            return false;
        }
    }

    private void chooseFile() {
        FileChooser chooser = new FileChooser(); chooser.setTitle("Chọn tệp dữ liệu");
        List<String> extensions = formats().stream().map(f -> switch(f) { case "JSON" -> "*.json"; case "XML" -> "*.xml"; case "CSV" -> "*.csv"; default -> "*.txt"; }).toList();
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Dữ liệu hỗ trợ", extensions));
        File file = chooser.showOpenDialog(shell.getEditorControl().getScene().getWindow());
        if (file != null) loadFile(file);
    }
}
