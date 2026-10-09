package com.algorithmstudio.controller;

import com.algorithmstudio.model.CpuRequest;
import com.algorithmstudio.service.input.*;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import java.util.*;
import java.util.function.BiConsumer;

public final class CpuInputModalController extends InputWorkspaceController<CpuRequest> {
    private static CpuValidationService defaultValidator = com.algorithmstudio.service.remote.RemoteCpuValidationService.getInstance();

    public static void setDefaultValidatorForTesting(CpuValidationService v) {
        defaultValidator = v != null ? v : com.algorithmstudio.service.remote.RemoteCpuValidationService.getInstance();
    }

    private final CpuInputParser parser = new CpuInputParser();
    private final CpuValidationService validator;
    private final String algorithm;
    private final TextField quantum = new TextField();
    private final ComboBox<String> priorityMode = new ComboBox<>();
    private final TextField mlfqQ0 = new TextField();
    private final TextField mlfqQ1 = new TextField();
    private final TextField mlfqQ2 = new TextField();
    private final TextField mlfqBoost = new TextField();

    public CpuInputModalController(SharedInputModalController shell, String initial, String sample,
                                  String algorithm, String q, String priority,
                                  BiConsumer<CpuRequest, Boolean> commit) {
        this(shell, initial, sample, algorithm, q, priority, "2", "4", "8", "20", defaultValidator, commit);
    }

    public CpuInputModalController(SharedInputModalController shell, String initial, String sample,
                                  String algorithm, String q, String priority,
                                  String q0, String q1, String q2, String boost,
                                  BiConsumer<CpuRequest, Boolean> commit) {
        this(shell, initial, sample, algorithm, q, priority, q0, q1, q2, boost, defaultValidator, commit);
    }

    public CpuInputModalController(SharedInputModalController shell, String initial, String sample,
                                  String algorithm, String q, String priority,
                                  String q0, String q1, String q2, String boost,
                                  CpuValidationService validator,
                                  BiConsumer<CpuRequest, Boolean> commit) {
        super(shell, sample, commit);
        this.validator = validator != null ? validator : defaultValidator;
        this.algorithm = algorithm;

        // RR Quantum parameter
        quantum.setId("inputQuantum");
        quantum.setText(q != null ? q : "3");
        boolean isRR = "RR".equals(algorithm);
        quantum.setDisable(!isRR);
        quantum.setVisible(isRR);
        quantum.setManaged(isRR);
        VBox quantumBox = addField("Quantum (RR)", quantum);
        quantumBox.setVisible(isRR);
        quantumBox.setManaged(isRR);

        // Priority mode parameter
        priorityMode.setId("inputPriorityMode");
        priorityMode.getItems().setAll("Lower number = higher priority", "Higher number = higher priority");
        priorityMode.setValue(priority != null ? priority : "Lower number = higher priority");
        priorityMode.setMaxWidth(Double.MAX_VALUE);
        boolean isPriority = "Priority".equals(algorithm);
        priorityMode.setDisable(!isPriority);
        priorityMode.setVisible(isPriority);
        priorityMode.setManaged(isPriority);
        VBox priorityBox = addField("Chế độ ưu tiên", priorityMode);
        priorityBox.setVisible(isPriority);
        priorityBox.setManaged(isPriority);

        // MLFQ parameters (4 fields)
        boolean isMlfq = "MLFQ".equals(algorithm);
        mlfqQ0.setId("inputMlfqQ0");
        mlfqQ0.setText(q0 != null ? q0 : "2");
        mlfqQ0.setDisable(!isMlfq);
        mlfqQ0.setVisible(isMlfq);
        mlfqQ0.setManaged(isMlfq);
        VBox q0Box = addField("Quantum Q0 (Cao nhất)", mlfqQ0);
        q0Box.setVisible(isMlfq);
        q0Box.setManaged(isMlfq);

        mlfqQ1.setId("inputMlfqQ1");
        mlfqQ1.setText(q1 != null ? q1 : "4");
        mlfqQ1.setDisable(!isMlfq);
        mlfqQ1.setVisible(isMlfq);
        mlfqQ1.setManaged(isMlfq);
        VBox q1Box = addField("Quantum Q1", mlfqQ1);
        q1Box.setVisible(isMlfq);
        q1Box.setManaged(isMlfq);

        mlfqQ2.setId("inputMlfqQ2");
        mlfqQ2.setText(q2 != null ? q2 : "8");
        mlfqQ2.setDisable(!isMlfq);
        mlfqQ2.setVisible(isMlfq);
        mlfqQ2.setManaged(isMlfq);
        VBox q2Box = addField("Quantum Q2 (Thấp nhất)", mlfqQ2);
        q2Box.setVisible(isMlfq);
        q2Box.setManaged(isMlfq);

        mlfqBoost.setId("inputMlfqBoost");
        mlfqBoost.setText(boost != null ? boost : "20");
        mlfqBoost.setDisable(!isMlfq);
        mlfqBoost.setVisible(isMlfq);
        mlfqBoost.setManaged(isMlfq);
        VBox boostBox = addField("Chu kỳ Priority Boost", mlfqBoost);
        boostBox.setVisible(isMlfq);
        boostBox.setManaged(isMlfq);

        // Format help tooltip on format selector
        String formatHelp = "JSON: [{name, arrival, burst, priority}]. CSV/plaintext: name arrival burst priority; CSV dùng dấu phẩy, hỗ trợ tên trong ngoặc kép. Priority bắt buộc trường priority; các thuật toán khác mặc định priority = 1 nếu thiếu. Tối thiểu 4 tiến trình.";
        shell.getFormatControl().setTooltip(new Tooltip(formatHelp));

        quantum.textProperty().addListener((o,a,b) -> invalidate());
        priorityMode.valueProperty().addListener((o,a,b) -> invalidate());
        mlfqQ0.textProperty().addListener((o,a,b) -> invalidate());
        mlfqQ1.textProperty().addListener((o,a,b) -> invalidate());
        mlfqQ2.textProperty().addListener((o,a,b) -> invalidate());
        mlfqBoost.textProperty().addListener((o,a,b) -> invalidate());

        shell.setApplyRunLabel("Áp dụng & Chạy");
        finish(initial);
    }

    public TextField getQuantumField() { return quantum; }
    public ComboBox<String> getPriorityModeCombo() { return priorityMode; }
    public TextField getMlfqQ0Field() { return mlfqQ0; }
    public TextField getMlfqQ1Field() { return mlfqQ1; }
    public TextField getMlfqQ2Field() { return mlfqQ2; }
    public TextField getMlfqBoostField() { return mlfqBoost; }

    @Override protected List<String> formats() { return List.of("JSON", "Plaintext", "CSV"); }

    @Override
    protected CpuRequest parse() {
        return parser.parse(shell.getEditorText(), shell.getSelectedFormat(), algorithm,
                quantum.getText(), priorityMode.getValue(),
                mlfqQ0.getText(), mlfqQ1.getText(), mlfqQ2.getText(), mlfqBoost.getText());
    }

    @Override protected List<InputDiagnostic> check(CpuRequest r) { return validator.validate(r); }
    @Override protected String canonical(CpuRequest r) { return parser.canonical(r); }
    @Override protected String summary(CpuRequest r) { return r.getProcesses().size() + " tiến trình • Thuật toán: " + algorithm; }

    @Override
    protected String context() {
        StringBuilder sb = new StringBuilder("Thuật toán: ").append(algorithm);
        if ("RR".equals(algorithm)) {
            sb.append("\nQuantum: ").append(quantum.getText());
        } else if ("Priority".equals(algorithm)) {
            sb.append("\nƯu tiên: ").append(priorityMode.getValue());
        } else if ("MLFQ".equals(algorithm)) {
            sb.append("\nMLFQ Quanta: Q0=").append(mlfqQ0.getText())
              .append(", Q1=").append(mlfqQ1.getText())
              .append(", Q2=").append(mlfqQ2.getText())
              .append("\nBoost: ").append(mlfqBoost.getText());
        } else {
            sb.append("\nTham số: Không áp dụng");
        }
        return sb.toString();
    }

    @Override
    protected void sampleContext() {
        quantum.setText("3");
        priorityMode.setValue("Lower number = higher priority");
        mlfqQ0.setText("2");
        mlfqQ1.setText("4");
        mlfqQ2.setText("8");
        mlfqBoost.setText("20");
    }
}
