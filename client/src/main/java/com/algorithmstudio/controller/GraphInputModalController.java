package com.algorithmstudio.controller;

import com.algorithmstudio.component.ConsoleEditorPane;
import com.algorithmstudio.model.GraphRequest;
import com.algorithmstudio.service.input.*;
import com.google.gson.*;
import javafx.animation.PauseTransition;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

import java.io.File;
import java.util.*;
import java.util.function.BiConsumer;

/**
 * Controller for Graph Input Workspace Modal with support for 'Nhập tay', 'Từ file',
 * and 'Nhập tay Console' (INPUT-CONSOLE-01).
 */
public final class GraphInputModalController extends InputWorkspaceController<GraphRequest> {
    private static GraphValidationService defaultValidator = com.algorithmstudio.service.remote.RemoteGraphValidationService.getInstance();

    public static void setDefaultValidatorForTesting(GraphValidationService v) {
        defaultValidator = v != null ? v : com.algorithmstudio.service.remote.RemoteGraphValidationService.getInstance();
    }

    public static final String DEFAULT_CONSOLE_SAMPLE = """
            10 12
            # Mẫu đồ thị Console 10 đỉnh 12 cạnh
            1 2 4
            1 3 2
            2 4 5
            3 5 3
            4 6 1
            5 6 4
            6 7 6
            7 8 2
            8 9 3
            9 10 5
            1 10 15
            3 8 7
            """;

    public static final String CONSOLE_HINT = "Header 'n m', theo sau là m dòng cạnh 'u v w'. Đỉnh 1..n (tối thiểu 10 đỉnh, không đỉnh cô lập), trọng số nguyên dương (1..2147483647). Nguồn/đích ở thanh bên. UTF-8 • tối đa 2 MB.";

    private final GraphInputParser parser = new GraphInputParser();
    private final GraphConsoleParser consoleParser = new GraphConsoleParser();
    private final GraphValidationService validator;
    private final String algorithm;

    // Sidebar fields and inline error indicators
    private final TextField source = new TextField(), destination = new TextField();
    private final Label lblSourceError = new Label(), lblDestinationError = new Label();
    private final ComboBox<String> mode = new ComboBox<>();

    // Rich Console editor component
    private final ConsoleEditorPane consoleEditorPane;

    // Local check debouncing ~400ms
    private final PauseTransition debounceTimer = new PauseTransition(Duration.millis(400));

    // Mode snapshot tracking across transitions without heuristic syntax guessing
    private record ModeSnapshot(String raw, String format, String source, String destination) {}
    private final Map<String, ModeSnapshot> modeSnapshots = new HashMap<>();
    private String previousMode = "Nhập tay";

    // Cached authoritative server diagnostics for exact raw snapshot (preserved across caret movements)
    private final List<InputDiagnostic> cachedServerDiagnostics = new ArrayList<>();
    private String cachedServerRaw = null;
    private String cachedServerContext = null;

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

        lblSourceError.getStyleClass().addAll("caption", "sidebar-field-error-label");
        lblSourceError.setWrapText(true);
        lblSourceError.setMaxWidth(Double.MAX_VALUE);
        lblSourceError.setVisible(false);
        lblSourceError.setManaged(false);

        lblDestinationError.getStyleClass().addAll("caption", "sidebar-field-error-label");
        lblDestinationError.setWrapText(true);
        lblDestinationError.setMaxWidth(Double.MAX_VALUE);
        lblDestinationError.setVisible(false);
        lblDestinationError.setManaged(false);

        addField("Chế độ đồ thị", mode);
        VBox srcBox = addField("Nguồn", source);
        srcBox.getChildren().add(lblSourceError);
        VBox dstBox = addField("Đích", destination);
        dstBox.getChildren().add(lblDestinationError);

        // Format help tooltip on format selector
        String formatHelp = "Console: dòng 1 'n m', theo sau m dòng 'u v w'. Đỉnh 1..n (n <= 10000, m <= 50000), tối thiểu 10 đỉnh, không đỉnh cô lập. Trọng số nguyên dương <= 2147483647. Plaintext: Nguồn Đích Trọng_số; dòng nodes: A B... XML: <graph><nodes>...</nodes><edges>...</edges></graph>. Nguồn/Đích ưu tiên ở thanh bên. UTF-8 <= 2MB.";
        shell.getFormatControl().setTooltip(new Tooltip(formatHelp));

        // Configure normalized target format options
        shell.setNormalizedTargetFormatOptions(List.of("JSON (Canonical)", "Plaintext", "XML"), "JSON (Canonical)");

        // Initialize mode snapshots
        modeSnapshots.put("Nhập tay", new ModeSnapshot(initial != null ? initial : "", "JSON", src != null ? src : "A", dst != null ? dst : "L"));
        modeSnapshots.put("Nhập tay Console", new ModeSnapshot("", "Console", "1", "10"));
        modeSnapshots.put("Từ file", new ModeSnapshot("", "JSON", src != null ? src : "A", dst != null ? dst : "L"));

        // Embed ConsoleEditorPane wrapping txtRawEditor in editorWrapper
        this.consoleEditorPane = new ConsoleEditorPane(shell.getEditorControl());
        this.consoleEditorPane.setSidebarFieldFocusHandler(target -> {
            if ("source".equalsIgnoreCase(target)) {
                source.requestFocus();
            } else if ("destination".equalsIgnoreCase(target)) {
                destination.requestFocus();
            }
        });

        if (shell.getEditorWrapper() != null) {
            shell.setEditorSurface(consoleEditorPane, "Dữ liệu nguồn");
        }

        // Live text & caret listeners for debounced checking
        debounceTimer.setOnFinished(e -> runLocalConsoleCheck(true));

        shell.getEditorControl().textProperty().addListener((obs, oldVal, newVal) -> {
            if (isConsoleMode()) {
                debounceTimer.playFromStart();
            }
        });

        shell.getEditorControl().caretPositionProperty().addListener((obs, oldVal, newVal) -> {
            if (isConsoleMode()) {
                debounceTimer.playFromStart();
            }
        });

        source.textProperty().addListener((o, a, b) -> {
            invalidate();
            if (isConsoleMode()) debounceTimer.playFromStart();
        });
        destination.textProperty().addListener((o, a, b) -> {
            invalidate();
            if (isConsoleMode()) debounceTimer.playFromStart();
        });
        mode.valueProperty().addListener((o, a, b) -> {
            invalidate();
            if (isConsoleMode()) debounceTimer.playFromStart();
        });

        shell.setApplyRunLabel("Áp dụng & Phân tích");
        finish(initial);
    }

    @Override
    protected List<String> inputModes() {
        return List.of("Nhập tay", "Từ file", "Nhập tay Console");
    }

    public boolean isConsoleMode() {
        return "Nhập tay Console".equals(getInputModeControl().getValue());
    }

    @Override
    protected boolean isConsoleWorkspace() {
        return isConsoleMode();
    }

    public ConsoleEditorPane getConsoleEditorPane() {
        return consoleEditorPane;
    }

    public Label getSourceErrorLabel() {
        return lblSourceError;
    }

    public Label getDestinationErrorLabel() {
        return lblDestinationError;
    }

    @Override
    public void invalidate() {
        cachedServerDiagnostics.clear();
        cachedServerRaw = null;
        cachedServerContext = null;
        super.invalidate();
    }

    @Override
    protected void onInputModeChanged(String newMode) {
        if (Objects.equals(previousMode, newMode)) {
            return;
        }

        // 1. Save snapshot of departing mode
        String curRaw = shell.getEditorText();
        String curFormat = shell.getSelectedFormat();
        String curSrc = source.getText();
        String curDst = destination.getText();
        modeSnapshots.put(previousMode, new ModeSnapshot(curRaw, curFormat, curSrc, curDst));

        previousMode = newMode;

        // 2. Configure UI according to target mode
        if ("Nhập tay Console".equals(newMode)) {
            if (getFormatFieldBox() != null) {
                getFormatFieldBox().setVisible(false);
                getFormatFieldBox().setManaged(false);
            }
            shell.setEditorHint(CONSOLE_HINT);
            shell.setNormalizedToolbarVisible(true);
            consoleEditorPane.setConsoleModeActive(true);

            ModeSnapshot snap = modeSnapshots.get("Nhập tay Console");
            if (snap != null) {
                shell.setEditorText(snap.raw() != null ? snap.raw() : "");
                source.setText(snap.source() != null ? snap.source() : "1");
                destination.setText(snap.destination() != null ? snap.destination() : "10");
            } else {
                shell.setEditorText("");
                source.setText("1");
                destination.setText("10");
            }

            runLocalConsoleCheck(true);
        } else {
            if (getFormatFieldBox() != null) {
                getFormatFieldBox().setVisible(true);
                getFormatFieldBox().setManaged(true);
            }
            shell.setEditorHint("Kéo thả một tệp hoặc nhập tay • " + String.join(", ", formats()) + " • UTF-8 • tối đa 2 MB");
            shell.setNormalizedToolbarVisible(false);
            consoleEditorPane.setConsoleModeActive(false);
            clearSidebarErrors();

            ModeSnapshot snap = modeSnapshots.get(newMode);
            if (snap != null) {
                shell.setEditorText(snap.raw() != null ? snap.raw() : "");
                if (snap.format() != null && formats().contains(snap.format())) {
                    shell.setFormatOptions(formats(), snap.format());
                }
                if (snap.source() != null && !snap.source().isBlank()) {
                    source.setText(snap.source());
                }
                if (snap.destination() != null && !snap.destination().isBlank()) {
                    destination.setText(snap.destination());
                }
            }
        }
        invalidate();
        validate(false);
    }

    @Override
    protected void beforeFileLoaded(File file, String raw, String format) {
        if (isConsoleMode()) {
            modeSnapshots.put("Nhập tay Console", new ModeSnapshot(
                    shell.getEditorText(), "Console", source.getText(), destination.getText()));
        }
    }

    @Override
    protected void afterFileLoaded(File file, String raw, String format) {
        if ("JSON".equalsIgnoreCase(format) && raw != null && !raw.isBlank()) {
            try {
                JsonElement root = JsonParser.parseString(raw);
                if (root.isJsonObject()) {
                    JsonObject obj = root.getAsJsonObject();
                    String newSource = null;
                    String newDestination = null;
                    String newMode = null;

                    if (obj.has("source") && obj.get("source").isJsonPrimitive()) {
                        String s = obj.get("source").getAsString().trim();
                        if (!s.isBlank()) newSource = s;
                    }
                    if (obj.has("destination") && obj.get("destination").isJsonPrimitive()) {
                        String d = obj.get("destination").getAsString().trim();
                        if (!d.isBlank()) newDestination = d;
                    }
                    if (obj.has("mode") && obj.get("mode").isJsonPrimitive()) {
                        String m = obj.get("mode").getAsString().trim();
                        if ("Directed".equalsIgnoreCase(m)) {
                            newMode = "Directed";
                        } else if ("Undirected".equalsIgnoreCase(m)) {
                            newMode = "Undirected";
                        }
                    }

                    if (newSource != null) {
                        source.setText(newSource);
                    }
                    if (newDestination != null) {
                        destination.setText(newDestination);
                    }
                    if (newMode != null) {
                        mode.setValue(newMode);
                    }
                }
            } catch (JsonParseException | IllegalStateException ignored) {
                // Invalid JSON structure; leave existing parameter inputs untouched so editor diagnostics can report error
            }
        }
        modeSnapshots.put("Từ file", new ModeSnapshot(
                raw, format, source.getText(), destination.getText()));
    }

    @Override
    protected void loadSample() {
        if (isConsoleMode()) {
            shell.setEditorText(DEFAULT_CONSOLE_SAMPLE);
            source.setText("1");
            destination.setText("10");
            mode.setValue("Undirected");
            clearSidebarErrors();
            invalidate();
            validate(false);
        } else {
            super.loadSample();
        }
    }

    public void runLocalConsoleCheck(boolean isDebounced) {
        if (isDisposed() || !isConsoleMode()) return;

        String raw = shell.getEditorText();
        int caretLine = 1;
        try {
            int caretPos = shell.getEditorControl().getCaretPosition();
            for (int i = 0; i < Math.min(caretPos, raw.length()); i++) {
                if (raw.charAt(i) == '\n') caretLine++;
            }
        } catch (Exception ignored) {
            caretLine = 1;
        }

        var result = consoleParser.diagnose(
                raw,
                algorithm,
                mode.getValue(),
                source.getText(),
                destination.getText(),
                caretLine,
                isDebounced
        );

        List<ConsoleDiagnostic> diagnosticsToDisplay = new ArrayList<>(result.diagnostics());

        // If raw and context match cachedServerRaw (caret movement only), merge cached server diagnostics!
        if (cachedServerRaw != null && Objects.equals(cachedServerRaw, raw) && Objects.equals(cachedServerContext, context())) {
            for (InputDiagnostic sd : cachedServerDiagnostics) {
                if (sd.severity() == InputDiagnostic.Severity.WARNING) continue;
                String msg = sd.message() != null ? sd.message() : sd.title();
                String lower = (sd.title() + " " + msg + " " + sd.location()).toLowerCase(Locale.ROOT);
                if (lower.contains("nguồn") || lower.contains("source")) {
                    diagnosticsToDisplay.add(ConsoleDiagnostic.sidebarError(sd.title(), msg, "source"));
                } else if (lower.contains("đích") || lower.contains("destination")) {
                    diagnosticsToDisplay.add(ConsoleDiagnostic.sidebarError(sd.title(), msg, "destination"));
                } else {
                    diagnosticsToDisplay.add(ConsoleDiagnostic.error(sd.title(), msg, 1, 0, 0));
                }
            }
        }

        consoleEditorPane.setDiagnostics(diagnosticsToDisplay, result.declaredEdges(), result.enteredEdges());
        updateSidebarErrors(diagnosticsToDisplay);

        // Update global shell status badge immediately on local check
        boolean hasLocalErrors = diagnosticsToDisplay.stream().anyMatch(d ->
                d.severity() == ConsoleDiagnostic.Severity.ERROR || d.severity() == ConsoleDiagnostic.Severity.PARSE_ERROR);
        boolean hasIncomplete = diagnosticsToDisplay.stream().anyMatch(d ->
                d.severity() == ConsoleDiagnostic.Severity.INCOMPLETE);

        if (hasLocalErrors) {
            shell.setStatus("Có lỗi", "badge-danger");
        } else if (hasIncomplete || result.enteredEdges() < result.declaredEdges() || result.declaredEdges() == 0) {
            shell.setStatus("Đang nhập...", "badge-neutral");
        } else {
            boolean currentServerResult = cachedServerRaw != null
                    && Objects.equals(cachedServerRaw, raw)
                    && Objects.equals(cachedServerContext, context());
            shell.setStatus(currentServerResult ? "Sẵn sàng" : "Chưa kiểm tra",
                    currentServerResult ? "badge-success" : "badge-neutral");
        }
    }

    private void updateSidebarErrors(List<ConsoleDiagnostic> diagnostics) {
        ConsoleDiagnostic srcDiag = null;
        ConsoleDiagnostic dstDiag = null;

        if (diagnostics != null) {
            for (ConsoleDiagnostic d : diagnostics) {
                if ("source".equalsIgnoreCase(d.fieldTarget()) && srcDiag == null) {
                    srcDiag = d;
                }
                if ("destination".equalsIgnoreCase(d.fieldTarget()) && dstDiag == null) {
                    dstDiag = d;
                }
            }
        }

        if (srcDiag != null) {
            if (!source.getStyleClass().contains("text-field-error")) {
                source.getStyleClass().add("text-field-error");
            }
            lblSourceError.setText(srcDiag.message());
            lblSourceError.setVisible(true);
            lblSourceError.setManaged(true);
        } else {
            source.getStyleClass().remove("text-field-error");
            lblSourceError.setVisible(false);
            lblSourceError.setManaged(false);
        }

        if (dstDiag != null) {
            if (!destination.getStyleClass().contains("text-field-error")) {
                destination.getStyleClass().add("text-field-error");
            }
            lblDestinationError.setText(dstDiag.message());
            lblDestinationError.setVisible(true);
            lblDestinationError.setManaged(true);
        } else {
            destination.getStyleClass().remove("text-field-error");
            lblDestinationError.setVisible(false);
            lblDestinationError.setManaged(false);
        }
    }

    private void clearSidebarErrors() {
        source.getStyleClass().remove("text-field-error");
        destination.getStyleClass().remove("text-field-error");
        lblSourceError.setVisible(false);
        lblSourceError.setManaged(false);
        lblDestinationError.setVisible(false);
        lblDestinationError.setManaged(false);
    }

    @Override
    public boolean validate(boolean reveal) {
        if (isConsoleMode()) {
            var result = consoleParser.diagnose(
                    shell.getEditorText(),
                    algorithm,
                    mode.getValue(),
                    source.getText(),
                    destination.getText(),
                    -1,
                    false
            );

            consoleEditorPane.setDiagnostics(result.diagnostics(), result.declaredEdges(), result.enteredEdges());
            updateSidebarErrors(result.diagnostics());

            if (result.hasErrors()) {
                shell.setStatus("Có lỗi", "badge-danger");
                List<String> diagStrings = result.diagnostics().stream().map(ConsoleDiagnostic::display).toList();
                long errs = result.diagnostics().stream().filter(d -> d.severity() == ConsoleDiagnostic.Severity.ERROR || d.severity() == ConsoleDiagnostic.Severity.PARSE_ERROR).count();
                long warns = result.diagnostics().stream().filter(d -> d.severity() == ConsoleDiagnostic.Severity.WARNING).count();
                shell.setValidationDiagnostics(diagStrings, (int) errs, (int) warns);
                shell.setSummary("Chuyển đổi: Console → " + shell.getSelectedNormalizedTargetFormat() + "\nTrạng thái: Có lỗi cú pháp", context());
                shell.setApplyEnabled(false);
                shell.setApplyRunEnabled(false);
                shell.setNormalizedControlsEnabled(false);

                if (reveal) {
                    shell.selectTab(0);
                    consoleEditorPane.revealFirstError();
                }
                return false;
            }
        }
        return super.validate(reveal);
    }

    @Override
    protected void onServerValidationCompleted(List<InputDiagnostic> serverDiagnostics) {
        if (!isConsoleMode() || isDisposed()) return;

        cachedServerDiagnostics.clear();
        if (serverDiagnostics != null) {
            cachedServerDiagnostics.addAll(serverDiagnostics);
        }
        cachedServerRaw = shell.getEditorText();
        cachedServerContext = context();

        var result = consoleParser.diagnose(
                shell.getEditorText(),
                algorithm,
                mode.getValue(),
                source.getText(),
                destination.getText(),
                -1,
                false
        );

        List<ConsoleDiagnostic> merged = new ArrayList<>(result.diagnostics());
        for (InputDiagnostic sd : cachedServerDiagnostics) {
            if (sd.severity() == InputDiagnostic.Severity.WARNING) continue;
            String msg = sd.message() != null ? sd.message() : sd.title();
            String lower = (sd.title() + " " + msg + " " + sd.location()).toLowerCase(Locale.ROOT);
            if (lower.contains("nguồn") || lower.contains("source")) {
                merged.add(ConsoleDiagnostic.sidebarError(sd.title(), msg, "source"));
            } else if (lower.contains("đích") || lower.contains("destination")) {
                merged.add(ConsoleDiagnostic.sidebarError(sd.title(), msg, "destination"));
            } else {
                merged.add(ConsoleDiagnostic.error(sd.title(), msg, 1, 0, 0));
            }
        }

        consoleEditorPane.setDiagnostics(merged, result.declaredEdges(), result.enteredEdges());
        updateSidebarErrors(merged);
    }

    @Override
    protected void onConsoleExplicitValidationFailed() {
        if (isConsoleMode() && consoleEditorPane != null) {
            consoleEditorPane.revealFirstError();
        }
    }

    @Override
    protected List<String> formats() {
        return List.of("JSON", "Plaintext", "XML");
    }

    @Override
    protected GraphRequest parse() {
        if (isConsoleMode()) {
            return consoleParser.parse(shell.getEditorText(), algorithm, mode.getValue(), source.getText(), destination.getText());
        }
        return parser.parse(shell.getEditorText(), shell.getSelectedFormat(), algorithm, mode.getValue(), source.getText(), destination.getText());
    }

    @Override
    protected List<InputDiagnostic> check(GraphRequest r) {
        return validator.validate(r);
    }

    @Override
    protected String canonical(GraphRequest r) {
        return parser.canonical(r);
    }

    @Override
    protected String formatNormalized(GraphRequest r, String targetFormat) {
        if (r == null) return "";
        if (!isConsoleMode()) {
            return canonical(r); // Non-console always uses canonical JSON!
        }
        if (targetFormat == null) return canonical(r);
        if (targetFormat.contains("Plaintext")) {
            return GraphConsoleSerializers.toPlaintext(r);
        }
        if (targetFormat.contains("XML")) {
            return GraphConsoleSerializers.toXml(r);
        }
        return GraphConsoleSerializers.toJson(r);
    }

    @Override
    protected String summary(GraphRequest r) {
        return r.getNodes().size() + " đỉnh • " + r.getEdges().size() + " cạnh\n" + r.getSource() + " → " + r.getDestination();
    }

    @Override
    protected String context() {
        String modeVal = mode != null ? mode.getValue() : "";
        String srcVal = source != null ? source.getText() : "";
        String dstVal = destination != null ? destination.getText() : "";
        return "Thuật toán: " + algorithm + "\nChế độ: " + modeVal + "\nNguồn: " + srcVal + " • Đích: " + dstVal;
    }

    @Override
    protected void sampleContext() {
        if (isConsoleMode()) {
            source.setText("1");
            destination.setText("10");
        } else {
            source.setText("A");
            destination.setText("L");
        }
        mode.setValue("Undirected");
    }

    @Override
    public void dispose() {
        debounceTimer.stop();
        if (consoleEditorPane != null) {
            consoleEditorPane.setConsoleModeActive(false);
        }
        if (shell.getEditorWrapper() != null) {
            shell.setEditorSurface(shell.getEditorControl(), "Dữ liệu nguồn");
        }
        super.dispose();
    }
}
