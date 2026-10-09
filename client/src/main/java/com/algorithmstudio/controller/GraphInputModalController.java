package com.algorithmstudio.controller;

import com.algorithmstudio.model.GraphRequest;
import com.algorithmstudio.service.input.*;
import javafx.scene.control.*;
import java.util.*;
import java.util.function.BiConsumer;

public final class GraphInputModalController extends InputWorkspaceController<GraphRequest> {
    private static GraphValidationService defaultValidator = com.algorithmstudio.service.remote.RemoteGraphValidationService.getInstance();

    public static void setDefaultValidatorForTesting(GraphValidationService v) {
        defaultValidator = v != null ? v : com.algorithmstudio.service.remote.RemoteGraphValidationService.getInstance();
    }

    private final GraphInputParser parser = new GraphInputParser();
    private final GraphValidationService validator;
    private final String algorithm;
    private final TextField source = new TextField(), destination = new TextField();
    private final ComboBox<String> mode = new ComboBox<>();

    public GraphInputModalController(SharedInputModalController shell, String initial, String sample, String algorithm, String graphMode, String src, String dst, BiConsumer<GraphRequest, Boolean> commit) {
        this(shell, initial, sample, algorithm, graphMode, src, dst, defaultValidator, commit);
    }

    public GraphInputModalController(SharedInputModalController shell, String initial, String sample, String algorithm, String graphMode, String src, String dst, GraphValidationService validator, BiConsumer<GraphRequest, Boolean> commit) {
        super(shell, sample, commit);
        this.validator = validator != null ? validator : defaultValidator;
        this.algorithm = algorithm;

        mode.getItems().setAll("Undirected", "Directed");
        mode.setValue(graphMode);
        mode.setMaxWidth(Double.MAX_VALUE);
        source.setText(src);
        destination.setText(dst);
        source.setId("inputSource");
        destination.setId("inputDestination");
        mode.setId("inputGraphMode");

        addField("Chế độ đồ thị", mode);
        addField("Nguồn", source);
        addField("Đích", destination);

        // Format help tooltip on format selector (removing long sidebar text per requirement)
        String formatHelp = "Trọng số nguyên không âm. Plaintext: Nguồn Đích Trọng_số; dòng nodes: A B... XML: <graph><nodes><node>A</node></nodes><edges><edge source=\"A\" target=\"B\" weight=\"4\"/></edges></graph>. Nguồn/Đích được ưu tiên.";
        shell.getFormatControl().setTooltip(new Tooltip(formatHelp));

        source.textProperty().addListener((o,a,b) -> invalidate());
        destination.textProperty().addListener((o,a,b) -> invalidate());
        mode.valueProperty().addListener((o,a,b) -> invalidate());

        shell.setApplyRunLabel("Áp dụng & Phân tích");
        finish(initial);
    }

    @Override protected List<String> formats() { return List.of("JSON", "Plaintext", "XML"); }
    @Override protected GraphRequest parse() { return parser.parse(shell.getEditorText(), shell.getSelectedFormat(), algorithm, mode.getValue(), source.getText(), destination.getText()); }
    @Override protected List<InputDiagnostic> check(GraphRequest r) { return validator.validate(r); }
    @Override protected String canonical(GraphRequest r) { return parser.canonical(r); }
    @Override protected String summary(GraphRequest r) { return r.getNodes().size() + " đỉnh • " + r.getEdges().size() + " cạnh\n" + r.getSource() + " → " + r.getDestination(); }
    @Override protected String context() {
        String modeVal = mode != null ? mode.getValue() : "";
        String srcVal = source != null ? source.getText() : "";
        String dstVal = destination != null ? destination.getText() : "";
        return "Thuật toán: " + algorithm + "\nChế độ: " + modeVal + "\nNguồn: " + srcVal + " • Đích: " + dstVal;
    }
    @Override protected void sampleContext() { source.setText("A"); destination.setText("L"); mode.setValue("Undirected"); }
}
