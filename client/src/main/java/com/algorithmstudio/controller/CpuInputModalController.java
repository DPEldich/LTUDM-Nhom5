package com.algorithmstudio.controller;

import com.algorithmstudio.component.ConsoleEditorPane;
import com.algorithmstudio.model.CpuRequest;
import com.algorithmstudio.service.input.*;
import javafx.animation.PauseTransition;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

import java.io.File;
import java.util.*;
import java.util.function.BiConsumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Controller for CPU Scheduling Input Workspace Modal with support for 'Nhập tay',
 * 'Từ file', and 'Nhập tay Console' (INPUT-CPU-CONSOLE-01).
 */
public final class CpuInputModalController extends InputWorkspaceController<CpuRequest> {
    private static CpuValidationService defaultValidator = com.algorithmstudio.service.remote.RemoteCpuValidationService.getInstance();

    public static void setDefaultValidatorForTesting(CpuValidationService v) {
        defaultValidator = v != null ? v : com.algorithmstudio.service.remote.RemoteCpuValidationService.getInstance();
    }

    public static final String DEFAULT_CONSOLE_SAMPLE = CpuConsoleParser.DEFAULT_CONSOLE_SAMPLE;
    public static final String CONSOLE_HINT = CpuConsoleParser.CONSOLE_HINT;

    private final CpuInputParser parser = new CpuInputParser();
    private final CpuConsoleParser consoleParser = new CpuConsoleParser();
    private final CpuValidationService validator;
    private final String algorithm;

    // Sidebar fields and inline error indicators
    private final TextField quantum = new TextField();
    private final Label lblQuantumError = new Label();

    private final ComboBox<String> priorityMode = new ComboBox<>();
    private final Label lblPriorityModeError = new Label();

    private final TextField mlfqQ0 = new TextField();
    private final Label lblMlfqQ0Error = new Label();

    private final TextField mlfqQ1 = new TextField();
    private final Label lblMlfqQ1Error = new Label();

    private final TextField mlfqQ2 = new TextField();
    private final Label lblMlfqQ2Error = new Label();

    private final TextField mlfqBoost = new TextField();
    private final Label lblMlfqBoostError = new Label();

    // Rich Console editor component
    private final ConsoleEditorPane consoleEditorPane;

    // Local check debouncing ~400ms
    private final PauseTransition debounceTimer = new PauseTransition(Duration.millis(400));

    // Mode snapshot tracking across transitions without heuristic guessing
    private record ModeSnapshot(String raw, String format) {}
    private final Map<String, ModeSnapshot> modeSnapshots = new HashMap<>();
    private String previousMode = "Nhập tay";

    // Cached authoritative server diagnostics for exact raw snapshot (preserved across caret movements)
    private final List<InputDiagnostic> cachedServerDiagnostics = new ArrayList<>();
    private String cachedServerRaw = null;
    private String cachedServerContext = null;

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

        lblQuantumError.getStyleClass().addAll("caption", "sidebar-field-error-label");
        lblQuantumError.setWrapText(true);
        lblQuantumError.setVisible(false);
        lblQuantumError.setManaged(false);

        VBox quantumBox = addField("Quantum (RR)", quantum);
        quantumBox.getChildren().add(lblQuantumError);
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

        lblPriorityModeError.getStyleClass().addAll("caption", "sidebar-field-error-label");
        lblPriorityModeError.setWrapText(true);
        lblPriorityModeError.setVisible(false);
        lblPriorityModeError.setManaged(false);

        VBox priorityBox = addField("Chế độ ưu tiên", priorityMode);
        priorityBox.getChildren().add(lblPriorityModeError);
        priorityBox.setVisible(isPriority);
        priorityBox.setManaged(isPriority);

        // MLFQ parameters (4 fields)
        boolean isMlfq = "MLFQ".equals(algorithm);
        mlfqQ0.setId("inputMlfqQ0");
        mlfqQ0.setText(q0 != null ? q0 : "2");
        mlfqQ0.setDisable(!isMlfq);
        mlfqQ0.setVisible(isMlfq);
        mlfqQ0.setManaged(isMlfq);

        lblMlfqQ0Error.getStyleClass().addAll("caption", "sidebar-field-error-label");
        lblMlfqQ0Error.setWrapText(true);
        lblMlfqQ0Error.setVisible(false);
        lblMlfqQ0Error.setManaged(false);

        VBox q0Box = addField("Quantum Q0 (Cao nhất)", mlfqQ0);
        q0Box.getChildren().add(lblMlfqQ0Error);
        q0Box.setVisible(isMlfq);
        q0Box.setManaged(isMlfq);

        mlfqQ1.setId("inputMlfqQ1");
        mlfqQ1.setText(q1 != null ? q1 : "4");
        mlfqQ1.setDisable(!isMlfq);
        mlfqQ1.setVisible(isMlfq);
        mlfqQ1.setManaged(isMlfq);

        lblMlfqQ1Error.getStyleClass().addAll("caption", "sidebar-field-error-label");
        lblMlfqQ1Error.setWrapText(true);
        lblMlfqQ1Error.setVisible(false);
        lblMlfqQ1Error.setManaged(false);

        VBox q1Box = addField("Quantum Q1", mlfqQ1);
        q1Box.getChildren().add(lblMlfqQ1Error);
        q1Box.setVisible(isMlfq);
        q1Box.setManaged(isMlfq);

        mlfqQ2.setId("inputMlfqQ2");
        mlfqQ2.setText(q2 != null ? q2 : "8");
        mlfqQ2.setDisable(!isMlfq);
        mlfqQ2.setVisible(isMlfq);
        mlfqQ2.setManaged(isMlfq);

        lblMlfqQ2Error.getStyleClass().addAll("caption", "sidebar-field-error-label");
        lblMlfqQ2Error.setWrapText(true);
        lblMlfqQ2Error.setVisible(false);
        lblMlfqQ2Error.setManaged(false);

        VBox q2Box = addField("Quantum Q2 (Thấp nhất)", mlfqQ2);
        q2Box.getChildren().add(lblMlfqQ2Error);
        q2Box.setVisible(isMlfq);
        q2Box.setManaged(isMlfq);

        mlfqBoost.setId("inputMlfqBoost");
        mlfqBoost.setText(boost != null ? boost : "20");
        mlfqBoost.setDisable(!isMlfq);
        mlfqBoost.setVisible(isMlfq);
        mlfqBoost.setManaged(isMlfq);

        lblMlfqBoostError.getStyleClass().addAll("caption", "sidebar-field-error-label");
        lblMlfqBoostError.setWrapText(true);
        lblMlfqBoostError.setVisible(false);
        lblMlfqBoostError.setManaged(false);

        VBox boostBox = addField("Chu kỳ Priority Boost", mlfqBoost);
        boostBox.getChildren().add(lblMlfqBoostError);
        boostBox.setVisible(isMlfq);
        boostBox.setManaged(isMlfq);

        // Format help tooltip on format selector
        String formatHelp = "JSON: [{name, arrival, burst, priority}]. XML: <cpu><processes><process name=\"P1\" arrival=\"0\" burst=\"5\" priority=\"1\" /></processes></cpu>. CSV/plaintext: name arrival burst priority; CSV dùng dấu phẩy, hỗ trợ tên trong ngoặc kép. Priority bắt buộc trường priority; các thuật toán khác mặc định priority = 1 nếu thiếu. Tối thiểu 4 tiến trình. Console: 'p# arrival burst priority' mỗi dòng (không header).";
        shell.getFormatControl().setTooltip(new Tooltip(formatHelp));

        // Configure normalized target format options & base filename for export
        shell.setNormalizedTargetFormatOptions(List.of("JSON (Canonical)", "Plaintext", "CSV"), "JSON (Canonical)");
        shell.setNormalizedFileBaseName("cpu_normalized");

        // Initialize mode snapshots
        modeSnapshots.put("Nhập tay", new ModeSnapshot(initial != null ? initial : "", "JSON"));
        modeSnapshots.put("Nhập tay Console", new ModeSnapshot("", "Console"));
        modeSnapshots.put("Từ file", new ModeSnapshot("", "JSON"));

        // Embed ConsoleEditorPane wrapping txtRawEditor in editorWrapper
        this.consoleEditorPane = new ConsoleEditorPane(shell.getEditorControl());
        this.consoleEditorPane.setSidebarFieldFocusHandler(target -> {
            if ("quantum".equalsIgnoreCase(target)) {
                quantum.requestFocus();
            } else if ("priorityMode".equalsIgnoreCase(target)) {
                priorityMode.requestFocus();
            } else if ("mlfqQ0".equalsIgnoreCase(target)) {
                mlfqQ0.requestFocus();
            } else if ("mlfqQ1".equalsIgnoreCase(target)) {
                mlfqQ1.requestFocus();
            } else if ("mlfqQ2".equalsIgnoreCase(target)) {
                mlfqQ2.requestFocus();
            } else if ("mlfqBoost".equalsIgnoreCase(target)) {
                mlfqBoost.requestFocus();
            }
        });

        if (shell.getEditorWrapper() != null) {
            shell.setEditorSurface(consoleEditorPane, "Dữ liệu nguồn");
        }

        // Live text & caret listeners for debounced checking (~400ms)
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

        quantum.textProperty().addListener((o, a, b) -> {
            if ("RR".equalsIgnoreCase(algorithm)) {
                invalidate();
                if (isConsoleMode()) debounceTimer.playFromStart();
            }
        });
        priorityMode.valueProperty().addListener((o, a, b) -> {
            if ("Priority".equalsIgnoreCase(algorithm)) {
                invalidate();
                if (isConsoleMode()) debounceTimer.playFromStart();
            }
        });
        mlfqQ0.textProperty().addListener((o, a, b) -> {
            if ("MLFQ".equalsIgnoreCase(algorithm)) {
                invalidate();
                if (isConsoleMode()) debounceTimer.playFromStart();
            }
        });
        mlfqQ1.textProperty().addListener((o, a, b) -> {
            if ("MLFQ".equalsIgnoreCase(algorithm)) {
                invalidate();
                if (isConsoleMode()) debounceTimer.playFromStart();
            }
        });
        mlfqQ2.textProperty().addListener((o, a, b) -> {
            if ("MLFQ".equalsIgnoreCase(algorithm)) {
                invalidate();
                if (isConsoleMode()) debounceTimer.playFromStart();
            }
        });
        mlfqBoost.textProperty().addListener((o, a, b) -> {
            if ("MLFQ".equalsIgnoreCase(algorithm)) {
                invalidate();
                if (isConsoleMode()) debounceTimer.playFromStart();
            }
        });

        shell.setApplyRunLabel("Áp dụng & Chạy");
        finish(initial);
    }

    public TextField getQuantumField() { return quantum; }
    public ComboBox<String> getPriorityModeCombo() { return priorityMode; }
    public TextField getMlfqQ0Field() { return mlfqQ0; }
    public TextField getMlfqQ1Field() { return mlfqQ1; }
    public TextField getMlfqQ2Field() { return mlfqQ2; }
    public TextField getMlfqBoostField() { return mlfqBoost; }

    public Label getQuantumErrorLabel() { return lblQuantumError; }
    public Label getPriorityModeErrorLabel() { return lblPriorityModeError; }
    public Label getMlfqQ0ErrorLabel() { return lblMlfqQ0Error; }
    public Label getMlfqQ1ErrorLabel() { return lblMlfqQ1Error; }
    public Label getMlfqQ2ErrorLabel() { return lblMlfqQ2Error; }
    public Label getMlfqBoostErrorLabel() { return lblMlfqBoostError; }

    public ConsoleEditorPane getConsoleEditorPane() { return consoleEditorPane; }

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
        modeSnapshots.put(previousMode, new ModeSnapshot(curRaw, curFormat));

        previousMode = newMode;

        // 2. Configure UI according to target mode
        if ("Nhập tay Console".equals(newMode)) {
            if (getFormatFieldBox() != null) {
                getFormatFieldBox().setVisible(false);
                getFormatFieldBox().setManaged(false);
            }
            shell.setEditorHint(CONSOLE_HINT);
            shell.setNormalizedToolbarVisible(true);
            shell.setNormalizedTargetFormatOptions(List.of("JSON (Canonical)", "Plaintext", "CSV"), "JSON (Canonical)");
            shell.setNormalizedFileBaseName("cpu_normalized");
            consoleEditorPane.setConsoleModeActive(true);

            ModeSnapshot snap = modeSnapshots.get("Nhập tay Console");
            shell.setEditorText(snap != null && snap.raw() != null ? snap.raw() : "");
            clearSidebarErrors();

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
            }
        }
        invalidate();
        validate(false);
    }

    @Override
    protected void beforeFileLoaded(File file, String raw, String format) {
        if (isConsoleMode()) {
            modeSnapshots.put("Nhập tay Console", new ModeSnapshot(shell.getEditorText(), "Console"));
        }
    }

    @Override
    protected void afterFileLoaded(File file, String raw, String format) {
        modeSnapshots.put("Từ file", new ModeSnapshot(raw, format));
    }

    @Override
    protected void loadSample() {
        if (isConsoleMode()) {
            shell.setEditorText(DEFAULT_CONSOLE_SAMPLE);
            sampleContext();
            clearSidebarErrors();
            invalidate();
            validate(false);
        } else {
            super.loadSample();
        }
    }

    private static final Pattern PROCESS_INDEX_PATTERN = Pattern.compile("^processes\\[(\\d+)\\](?:\\.(\\w+))?$");

    private List<ConsoleDiagnostic> mapServerDiagnostics(List<InputDiagnostic> serverDiagnostics, List<CpuConsoleParser.ProcessRowRecord> processRows) {
        if (serverDiagnostics == null || serverDiagnostics.isEmpty()) {
            return Collections.emptyList();
        }

        List<ConsoleDiagnostic> mapped = new ArrayList<>();
        for (InputDiagnostic sd : serverDiagnostics) {
            ConsoleDiagnostic.Severity sev = (sd.severity() == InputDiagnostic.Severity.WARNING)
                    ? ConsoleDiagnostic.Severity.WARNING
                    : ConsoleDiagnostic.Severity.ERROR;
            String title = sd.title() != null ? sd.title() : "Lỗi máy chủ";
            String msg = sd.message() != null ? sd.message() : title;
            String loc = sd.location() != null ? sd.location().trim() : "";

            // 1. Structured location matching first
            if ("mlfqQ0".equalsIgnoreCase(loc)) {
                mapped.add(new ConsoleDiagnostic(sev, title, msg, -1, -1, -1, -1, "mlfqQ0"));
                continue;
            }
            if ("mlfqQ1".equalsIgnoreCase(loc)) {
                mapped.add(new ConsoleDiagnostic(sev, title, msg, -1, -1, -1, -1, "mlfqQ1"));
                continue;
            }
            if ("mlfqQ2".equalsIgnoreCase(loc)) {
                mapped.add(new ConsoleDiagnostic(sev, title, msg, -1, -1, -1, -1, "mlfqQ2"));
                continue;
            }
            if ("mlfqBoost".equalsIgnoreCase(loc)) {
                mapped.add(new ConsoleDiagnostic(sev, title, msg, -1, -1, -1, -1, "mlfqBoost"));
                continue;
            }
            if ("quantum".equalsIgnoreCase(loc)) {
                mapped.add(new ConsoleDiagnostic(sev, title, msg, -1, -1, -1, -1, "quantum"));
                continue;
            }
            if ("priorityMode".equalsIgnoreCase(loc)) {
                mapped.add(new ConsoleDiagnostic(sev, title, msg, -1, -1, -1, -1, "priorityMode"));
                continue;
            }

            // 2. Structured processes[i] or processes[i].field
            Matcher matcher = PROCESS_INDEX_PATTERN.matcher(loc);
            if (matcher.matches()) {
                int index;
                try {
                    index = Integer.parseInt(matcher.group(1));
                } catch (NumberFormatException nfe) {
                    index = -1;
                }
                String field = matcher.group(2);
                if (processRows != null && index >= 0 && index < processRows.size()) {
                    CpuConsoleParser.ProcessRowRecord row = processRows.get(index);
                    CpuConsoleParser.TokenSpan span = null;
                    if ("name".equalsIgnoreCase(field)) {
                        span = row.idSpan();
                    } else if ("arrival".equalsIgnoreCase(field)) {
                        span = row.arrivalSpan();
                    } else if ("burst".equalsIgnoreCase(field)) {
                        span = row.burstSpan();
                    } else if ("priority".equalsIgnoreCase(field)) {
                        span = row.prioritySpan();
                    }
                    if (span != null) {
                        mapped.add(new ConsoleDiagnostic(sev, title, msg, row.lineNumber(), span.startChar(), span.endChar(), -1, null));
                    } else {
                        mapped.add(new ConsoleDiagnostic(sev, title, msg, row.lineNumber(), row.lineStart(), row.lineEnd(), -1, null));
                    }
                    continue;
                } else {
                    // Out-of-range or absurd index: safely fall back to global diagnostic without failing callback
                    mapped.add(new ConsoleDiagnostic(sev, title, msg, -1, -1, -1, -1, null));
                    continue;
                }
            }

            // 3. Fallback semantic matching on title/message (exact field priority)
            String lower = (title + " " + msg + " " + loc).toLowerCase(Locale.ROOT);
            if (lower.contains("mlfqq0") || lower.contains("quantum q0") || lower.contains("q0")) {
                mapped.add(new ConsoleDiagnostic(sev, title, msg, -1, -1, -1, -1, "mlfqQ0"));
            } else if (lower.contains("mlfqq1") || lower.contains("quantum q1") || lower.contains("q1")) {
                mapped.add(new ConsoleDiagnostic(sev, title, msg, -1, -1, -1, -1, "mlfqQ1"));
            } else if (lower.contains("mlfqq2") || lower.contains("quantum q2") || lower.contains("q2")) {
                mapped.add(new ConsoleDiagnostic(sev, title, msg, -1, -1, -1, -1, "mlfqQ2"));
            } else if (lower.contains("boost") || lower.contains("mlfqboost")) {
                mapped.add(new ConsoleDiagnostic(sev, title, msg, -1, -1, -1, -1, "mlfqBoost"));
            } else if (lower.contains("quantum")) {
                mapped.add(new ConsoleDiagnostic(sev, title, msg, -1, -1, -1, -1, "quantum"));
            } else if (lower.contains("prioritymode") || lower.contains("chế độ ưu tiên")) {
                mapped.add(new ConsoleDiagnostic(sev, title, msg, -1, -1, -1, -1, "priorityMode"));
            } else {
                // General or unmapped server error/warning: global diagnostic without misleading line span
                mapped.add(new ConsoleDiagnostic(sev, title, msg, -1, -1, -1, -1, null));
            }
        }
        return mapped;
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
                quantum.getText(),
                priorityMode.getValue(),
                mlfqQ0.getText(),
                mlfqQ1.getText(),
                mlfqQ2.getText(),
                mlfqBoost.getText(),
                caretLine,
                isDebounced
        );

        List<ConsoleDiagnostic> diagnosticsToDisplay = new ArrayList<>(result.diagnostics());

        // If raw and context match cachedServerRaw (caret movement only), merge cached server diagnostics!
        if (cachedServerRaw != null && Objects.equals(cachedServerRaw, raw) && Objects.equals(cachedServerContext, context())) {
            diagnosticsToDisplay.addAll(mapServerDiagnostics(cachedServerDiagnostics, result.processRows()));
        }

        consoleEditorPane.setProcessDiagnostics(diagnosticsToDisplay, result.processCount());
        updateSidebarErrors(diagnosticsToDisplay);

        // Update global shell status badge immediately on local check
        boolean hasLocalErrors = diagnosticsToDisplay.stream().anyMatch(d ->
                d.severity() == ConsoleDiagnostic.Severity.ERROR || d.severity() == ConsoleDiagnostic.Severity.PARSE_ERROR);
        boolean hasIncomplete = diagnosticsToDisplay.stream().anyMatch(d ->
                d.severity() == ConsoleDiagnostic.Severity.INCOMPLETE);

        if (hasLocalErrors) {
            shell.setStatus("Có lỗi", "badge-danger");
        } else if (hasIncomplete || result.processCount() < CpuConsoleParser.MIN_PROCESS_COUNT) {
            shell.setStatus("Đang nhập...", "badge-neutral");
        } else {
            boolean currentServerResult = cachedServerRaw != null
                    && Objects.equals(cachedServerRaw, raw)
                    && Objects.equals(cachedServerContext, context());
            if (currentServerResult) {
                boolean serverHasErrors = cachedServerDiagnostics.stream().anyMatch(d -> d.severity() != InputDiagnostic.Severity.WARNING);
                boolean serverHasWarnings = cachedServerDiagnostics.stream().anyMatch(d -> d.severity() == InputDiagnostic.Severity.WARNING);
                boolean localHasWarnings = diagnosticsToDisplay.stream().anyMatch(d -> d.severity() == ConsoleDiagnostic.Severity.WARNING);
                if (serverHasErrors) {
                    shell.setStatus("Có lỗi", "badge-danger");
                } else if (serverHasWarnings || localHasWarnings) {
                    shell.setStatus("Cảnh báo", "badge-warning");
                } else {
                    shell.setStatus("Sẵn sàng", "badge-success");
                }
            } else {
                shell.setStatus("Chưa kiểm tra", "badge-neutral");
            }
        }
    }

    private void updateSidebarErrors(List<ConsoleDiagnostic> diagnostics) {
        ConsoleDiagnostic qDiag = null;
        ConsoleDiagnostic pmDiag = null;
        ConsoleDiagnostic q0Diag = null;
        ConsoleDiagnostic q1Diag = null;
        ConsoleDiagnostic q2Diag = null;
        ConsoleDiagnostic boostDiag = null;

        if (diagnostics != null) {
            for (ConsoleDiagnostic d : diagnostics) {
                if ("quantum".equalsIgnoreCase(d.fieldTarget()) && qDiag == null) qDiag = d;
                if ("priorityMode".equalsIgnoreCase(d.fieldTarget()) && pmDiag == null) pmDiag = d;
                if ("mlfqQ0".equalsIgnoreCase(d.fieldTarget()) && q0Diag == null) q0Diag = d;
                if ("mlfqQ1".equalsIgnoreCase(d.fieldTarget()) && q1Diag == null) q1Diag = d;
                if ("mlfqQ2".equalsIgnoreCase(d.fieldTarget()) && q2Diag == null) q2Diag = d;
                if ("mlfqBoost".equalsIgnoreCase(d.fieldTarget()) && boostDiag == null) boostDiag = d;
            }
        }

        applyFieldDiagnostic(quantum, lblQuantumError, qDiag);
        applyFieldDiagnostic(priorityMode, lblPriorityModeError, pmDiag);
        applyFieldDiagnostic(mlfqQ0, lblMlfqQ0Error, q0Diag);
        applyFieldDiagnostic(mlfqQ1, lblMlfqQ1Error, q1Diag);
        applyFieldDiagnostic(mlfqQ2, lblMlfqQ2Error, q2Diag);
        applyFieldDiagnostic(mlfqBoost, lblMlfqBoostError, boostDiag);
    }

    private void applyFieldDiagnostic(Control control, Label lblError, ConsoleDiagnostic diag) {
        if (diag != null) {
            if (!control.getStyleClass().contains("text-field-error")) {
                control.getStyleClass().add("text-field-error");
            }
            lblError.setText(diag.message());
            lblError.setVisible(true);
            lblError.setManaged(true);
        } else {
            control.getStyleClass().remove("text-field-error");
            lblError.setVisible(false);
            lblError.setManaged(false);
        }
    }

    private void clearSidebarErrors() {
        quantum.getStyleClass().remove("text-field-error");
        lblQuantumError.setVisible(false);
        lblQuantumError.setManaged(false);

        priorityMode.getStyleClass().remove("text-field-error");
        lblPriorityModeError.setVisible(false);
        lblPriorityModeError.setManaged(false);

        mlfqQ0.getStyleClass().remove("text-field-error");
        lblMlfqQ0Error.setVisible(false);
        lblMlfqQ0Error.setManaged(false);

        mlfqQ1.getStyleClass().remove("text-field-error");
        lblMlfqQ1Error.setVisible(false);
        lblMlfqQ1Error.setManaged(false);

        mlfqQ2.getStyleClass().remove("text-field-error");
        lblMlfqQ2Error.setVisible(false);
        lblMlfqQ2Error.setManaged(false);

        mlfqBoost.getStyleClass().remove("text-field-error");
        lblMlfqBoostError.setVisible(false);
        lblMlfqBoostError.setManaged(false);
    }

    @Override
    public boolean validate(boolean reveal) {
        if (isConsoleMode()) {
            var result = consoleParser.diagnose(
                    shell.getEditorText(),
                    algorithm,
                    quantum.getText(),
                    priorityMode.getValue(),
                    mlfqQ0.getText(),
                    mlfqQ1.getText(),
                    mlfqQ2.getText(),
                    mlfqBoost.getText(),
                    -1,
                    false
            );

            consoleEditorPane.setProcessDiagnostics(result.diagnostics(), result.processCount());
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
                quantum.getText(),
                priorityMode.getValue(),
                mlfqQ0.getText(),
                mlfqQ1.getText(),
                mlfqQ2.getText(),
                mlfqBoost.getText(),
                -1,
                false
        );

        List<ConsoleDiagnostic> merged = new ArrayList<>(result.diagnostics());
        merged.addAll(mapServerDiagnostics(cachedServerDiagnostics, result.processRows()));

        consoleEditorPane.setProcessDiagnostics(merged, result.processCount());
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
        return List.of("JSON", "Plaintext", "CSV", "XML");
    }

    @Override
    protected CpuRequest parse() {
        if (isConsoleMode()) {
            return consoleParser.parse(shell.getEditorText(), algorithm, quantum.getText(), priorityMode.getValue(),
                    mlfqQ0.getText(), mlfqQ1.getText(), mlfqQ2.getText(), mlfqBoost.getText());
        }
        return parser.parse(shell.getEditorText(), shell.getSelectedFormat(), algorithm,
                quantum.getText(), priorityMode.getValue(),
                mlfqQ0.getText(), mlfqQ1.getText(), mlfqQ2.getText(), mlfqBoost.getText());
    }

    @Override
    protected List<InputDiagnostic> check(CpuRequest r) {
        return validator.validate(r);
    }

    @Override
    protected String canonical(CpuRequest r) {
        return parser.canonical(r);
    }

    @Override
    protected String formatNormalized(CpuRequest r, String targetFormat) {
        if (r == null) return "";
        if (!isConsoleMode()) {
            return canonical(r);
        }
        if (targetFormat == null) return canonical(r);
        if (targetFormat.contains("Plaintext")) {
            return CpuConsoleSerializers.toPlaintext(r);
        }
        if (targetFormat.contains("CSV")) {
            return CpuConsoleSerializers.toCsv(r);
        }
        return CpuConsoleSerializers.toJson(r);
    }

    @Override
    protected String summary(CpuRequest r) {
        return r.getProcesses().size() + " tiến trình • Thuật toán: " + algorithm;
    }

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
