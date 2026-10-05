package com.algorithmstudio.controller;

import com.algorithmstudio.model.CpuRequest;
import com.algorithmstudio.service.input.*;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import java.util.*;
import java.util.function.BiConsumer;

public final class CpuInputModalController extends InputWorkspaceController<CpuRequest> {
    private final CpuInputParser parser = new CpuInputParser();
    private final CpuInputValidator validator = new CpuInputValidator();
    private final String algorithm;
    private final TextField quantum = new TextField();
    private final ComboBox<String> priorityMode = new ComboBox<>();

    public CpuInputModalController(SharedInputModalController shell, String initial, String sample, String algorithm, String q, String priority, BiConsumer<CpuRequest, Boolean> commit) {
        super(shell, sample, commit);
        this.algorithm = algorithm;

        quantum.setId("inputQuantum");
        quantum.setText(q);
        boolean isRR = "RR".equals(algorithm);
        quantum.setDisable(!isRR);
        VBox quantumBox = addField("Quantum (RR)", quantum);
        quantumBox.setVisible(isRR);
        quantumBox.setManaged(isRR);

        priorityMode.setId("inputPriorityMode");
        priorityMode.getItems().setAll("Lower number = higher priority", "Higher number = higher priority");
        priorityMode.setValue(priority);
        priorityMode.setMaxWidth(Double.MAX_VALUE);
        boolean isPriority = "Priority".equals(algorithm);
        priorityMode.setDisable(!isPriority);
        VBox priorityBox = addField("Chế độ ưu tiên", priorityMode);
        priorityBox.setVisible(isPriority);
        priorityBox.setManaged(isPriority);

        // Format help tooltip on format selector (preserving exact quoted CSV and XML syntax details)
        String formatHelp = "JSON: [{name, arrival, burst, priority}]. CSV/plaintext: name arrival burst priority; CSV dùng dấu phẩy, hỗ trợ tên trong ngoặc kép. Priority bắt buộc trường priority; các thuật toán khác mặc định priority = 1 nếu thiếu. Tối thiểu 4 tiến trình.";
        shell.getFormatControl().setTooltip(new Tooltip(formatHelp));

        quantum.textProperty().addListener((o,a,b) -> invalidate());
        priorityMode.valueProperty().addListener((o,a,b) -> invalidate());

        shell.setApplyRunLabel("Áp dụng & Chạy");
        finish(initial);
    }

    @Override protected List<String> formats() { return List.of("JSON", "Plaintext", "CSV"); }
    @Override protected CpuRequest parse() { return parser.parse(shell.getEditorText(), shell.getSelectedFormat(), algorithm, quantum.getText(), priorityMode.getValue()); }
    @Override protected List<InputDiagnostic> check(CpuRequest r) { return validator.validate(r); }
    @Override protected String canonical(CpuRequest r) { return parser.canonical(r); }
    @Override protected String summary(CpuRequest r) { return r.getProcesses().size() + " tiến trình • Thuật toán: " + algorithm; }
    @Override protected String context() {
        return "Thuật toán: " + algorithm
                + "\nQuantum: " + ("RR".equals(algorithm) ? quantum.getText() : "Không áp dụng")
                + "\nƯu tiên: " + ("Priority".equals(algorithm) ? priorityMode.getValue() : "Không áp dụng");
    }
    @Override protected void sampleContext() {
        quantum.setText("3");
        priorityMode.setValue("Lower number = higher priority");
    }
}
