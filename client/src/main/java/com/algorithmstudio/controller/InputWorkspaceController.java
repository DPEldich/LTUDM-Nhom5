package com.algorithmstudio.controller;

import com.algorithmstudio.component.FloatingFieldWrapper;
import com.algorithmstudio.component.FloatingLabelHelper;

import com.algorithmstudio.service.input.*;
import com.algorithmstudio.service.remote.ClientErrorMapper;
import com.algorithmstudio.service.remote.ClientSessionCoordinator;
import com.algorithmstudio.util.AppState;
import javafx.application.Platform;
import javafx.scene.control.*;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.*;
import javafx.stage.FileChooser;
import java.io.File;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * Draft workspace shared by domains; committed data is delivered only by Apply (INPUT-05-FIX1 / BE-08).
 * Executes authoritative remote server validation off the JavaFX application thread via a bounded worker pool.
 * Dropping stale validation responses across text edits, modal dismissals, and navigation.
 */
public abstract class InputWorkspaceController<T> {

    public interface ValidationTask extends Runnable {
        void onRejected();
    }

    private static final ThreadPoolExecutor VALIDATION_EXECUTOR = new ThreadPoolExecutor(
            2, 4, 60L, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(16),
            r -> {
                Thread t = new Thread(r, "input-validator-worker");
                t.setDaemon(true);
                return t;
            },
            (r, executor) -> {
                executor.purge();
                if (r instanceof FutureTask<?> ft) {
                    ft.cancel(true);
                }
                throw new RejectedExecutionException("Validation queue saturated");
            }
    );

    public static ThreadPoolExecutor getValidationExecutorForTesting() {
        return VALIDATION_EXECUTOR;
    }

    protected final SharedInputModalController shell;
    protected final VBox config = new VBox(10);
    private final ComboBox<String> inputMode = new ComboBox<>();
    protected final VBox formatFieldBox;
    private final Label fileInfo = new Label();
    private final String sample;
    private final BiConsumer<T, Boolean> commit;
    protected T normalized;
    private List<InputDiagnostic> diagnostics = List.of();

    private final AtomicLong validationGeneration = new AtomicLong(0);
    private Future<?> activeValidationTask = null;
    private volatile boolean isDisposed = false;
    private String lastValidatedRaw = null;
    private long lastValidatedSessionEpoch = -1;

    private final java.util.concurrent.atomic.AtomicReference<ClientSessionCoordinator.SessionState> lastSeenSessionState =
            new java.util.concurrent.atomic.AtomicReference<>(null);
    private final java.util.concurrent.atomic.AtomicReference<com.algorithmstudio.model.User> lastSeenUser =
            new java.util.concurrent.atomic.AtomicReference<>(null);

    private final Consumer<String> navListener = viewId -> {
        cancelPendingValidation();
        invalidate();
    };
    private final Consumer<com.algorithmstudio.model.User> userListener = user -> {
        com.algorithmstudio.model.User prev = lastSeenUser.getAndSet(user);
        if (prev != null && user == null) {
            cancelPendingValidation();
            invalidate();
        }
    };
    private final Consumer<ClientSessionCoordinator.SessionState> sessionListener = state -> {
        ClientSessionCoordinator.SessionState prev = lastSeenSessionState.getAndSet(state);
        if (prev == ClientSessionCoordinator.SessionState.AUTHENTICATED &&
                state != ClientSessionCoordinator.SessionState.AUTHENTICATED) {
            cancelPendingValidation();
            invalidate();
        }
    };

    protected InputWorkspaceController(SharedInputModalController shell, String sample, BiConsumer<T, Boolean> commit) {
        this.shell = shell; this.sample = sample; this.commit = commit;
        inputMode.setId("inputMode"); inputMode.getItems().setAll(inputModes()); inputMode.setValue("Nhập tay"); inputMode.setMaxWidth(Double.MAX_VALUE);
        fileInfo.setWrapText(true); fileInfo.getStyleClass().add("caption");
        fileInfo.setVisible(false); fileInfo.setManaged(false); // Hide file info by default unless actual file selected

        addField("Cách nhập", inputMode);
        this.formatFieldBox = addField("Định dạng đầu vào", shell.getFormatControl());
        config.getChildren().add(fileInfo);

        inputMode.valueProperty().addListener((o, a, b) -> {
            shell.getEditorControl().setEditable("Nhập tay".equals(b) || "Nhập tay Console".equals(b));
            onInputModeChanged(b);
        });
        shell.setOnLoadFileCallback(this::chooseFile);
        shell.setEditorChangeListener(raw -> invalidate());
        shell.setFormatChangeListener(format -> invalidate());
        shell.setNormalizedTargetFormatChangeListener(this::handleNormalizedTargetFormatChanged);
        shell.setOnClearCallback(() -> {
            fileInfo.setText(""); fileInfo.setVisible(false); fileInfo.setManaged(false);
            invalidate();
        });
        shell.setOnSampleCallback(this::loadSample);
        shell.setOnApplyCallback(raw -> apply(false));
        shell.setOnApplyAndRunCallback(raw -> apply(true));
        shell.setOnCancelCallback(this::dispose);
        shell.setApplyGuard(run -> {
            if (isCurrentValid()) {
                return true;
            }
            invalidate();
            validate(true);
            return false;
        });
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
        Label label = new Label(title);
        label.getStyleClass().add("caption");
        if (field instanceof Control c) {
            c.setAccessibleText(title);
            label.setLabelFor(c);
            FloatingFieldWrapper wrapper = FloatingLabelHelper.wrap(c, title, label);
            VBox box = new VBox(4, wrapper);
            config.getChildren().add(box);
            return box;
        }
        VBox box = new VBox(4, label, field);
        config.getChildren().add(box);
        return box;
    }

    protected void finish(String initial) {
        Button normalize = new Button("Chuẩn hóa dữ liệu"); normalize.setId("inputNormalize"); normalize.getStyleClass().add("btn-secondary"); normalize.setMaxWidth(Double.MAX_VALUE);
        normalize.setOnAction(e -> handleExplicitNormalize());
        Button validate = new Button("Kiểm tra hợp lệ"); validate.setId("inputValidate"); validate.getStyleClass().add("btn-secondary"); validate.setMaxWidth(Double.MAX_VALUE);
        validate.setOnAction(e -> handleExplicitValidate());
        config.getChildren().addAll(normalize, validate);
        shell.setConfigContent(config); shell.setFormatOptions(formats(), "JSON"); shell.setEditorText(initial);
        shell.setEditorHint("Kéo thả một tệp hoặc nhập tay • " + String.join(", ", formats()) + " • UTF-8 • tối đa 2 MB");
        invalidate(); validate(false);

        AppState.getInstance().addNavigationListener(navListener);
        AppState.getInstance().addUserListener(userListener);
        ClientSessionCoordinator.getInstance().addSessionStateListener(sessionListener);
    }

    protected abstract List<String> formats();
    protected abstract T parse();
    protected abstract List<InputDiagnostic> check(T value);
    protected abstract String canonical(T value);
    protected abstract String summary(T value);
    protected abstract String context();
    protected void sampleContext() {}
    protected List<String> inputModes() { return List.of("Nhập tay", "Từ file"); }
    protected void onInputModeChanged(String newMode) {}
    public ComboBox<String> getInputModeControl() { return inputMode; }
    public VBox getFormatFieldBox() { return formatFieldBox; }

    protected void loadSample() {
        inputMode.setValue("Nhập tay");
        shell.setFormatOptions(formats(), "JSON");
        shell.setEditorText(sample);
        sampleContext();
        fileInfo.setText(""); fileInfo.setVisible(false); fileInfo.setManaged(false);
        invalidate(); validate(false);
    }

    private boolean selectNormalizedOnValidationSuccess = false;

    protected void handleExplicitNormalize() {
        if (isConsoleWorkspace()) {
            selectNormalizedOnValidationSuccess = true;
            validate(true);
        } else {
            validate(false);
            shell.selectTab(1);
        }
    }

    protected void handleExplicitValidate() {
        if (isConsoleWorkspace()) {
            selectNormalizedOnValidationSuccess = false;
            validate(true);
        } else {
            validate(false);
            shell.selectTab(2);
        }
    }

    protected boolean isConsoleWorkspace() {
        return false;
    }

    protected void onServerValidationCompleted(List<InputDiagnostic> serverDiagnostics) {}

    protected void onConsoleExplicitValidationFailed() {}

    protected void beforeFileLoaded(File file, String raw, String format) {}

    protected void afterFileLoaded(File file, String raw, String format) {}

    protected void handleNormalizedTargetFormatChanged(String targetFormat) {
        if (normalized != null && isCurrentValid()) {
            try {
                String converted = formatNormalized(normalized, targetFormat);
                InputSupport.checkSize(converted);
                shell.setNormalizedPreview(converted);
                String sourceLabel = isConsoleWorkspace() ? "Console" : shell.getSelectedFormat();
                shell.setConversionInfo(sourceLabel + " → " + targetFormat);
                shell.setNormalizedHeaderTitle("Dữ liệu chuẩn hóa (" + targetFormat + ")");
                if (shell.getCopyNormalizedButton() != null) shell.getCopyNormalizedButton().setDisable(false);
                if (shell.getSaveNormalizedButton() != null) shell.getSaveNormalizedButton().setDisable(false);
                long warnCount = diagnostics.stream().filter(d -> d.severity() == InputDiagnostic.Severity.WARNING).count();
                String targetState = warnCount > 0 ? "Cảnh báo" : "Sẵn sàng";
                String targetBadge = warnCount > 0 ? "badge-warning" : "badge-success";
                shell.setStatus(targetState, targetBadge);
                shell.setValidationDiagnostics(
                        diagnostics.isEmpty() ? List.of("✓ Sẵn sàng • Dữ liệu hợp lệ.") : diagnostics.stream().map(InputDiagnostic::display).toList(),
                        0,
                        (int) warnCount
                );
            } catch (Exception ex) {
                shell.setNormalizedPreview("");
                if (shell.getCopyNormalizedButton() != null) shell.getCopyNormalizedButton().setDisable(true);
                if (shell.getSaveNormalizedButton() != null) shell.getSaveNormalizedButton().setDisable(true);
                shell.setStatus("Có lỗi", "badge-danger");
                InputDiagnostic issue = new InputDiagnostic(InputDiagnostic.Severity.ERROR, "Lỗi chuyển đổi", ex.getMessage(), "Chuẩn hóa");
                shell.setValidationDiagnostics(List.of(issue.display()), 1, 0);
            }
        }
    }

    protected String formatNormalized(T value, String targetFormat) {
        return canonical(value);
    }

    public void invalidate() {
        cancelPendingValidation();
        validationGeneration.incrementAndGet();
        selectNormalizedOnValidationSuccess = false;
        normalized = null;
        lastValidatedRaw = null;
        lastValidatedSessionEpoch = -1;
        diagnostics = List.of();
        shell.setNormalizedPreview(""); shell.setStatus("Chưa kiểm tra", "badge-neutral");
        shell.setApplyEnabled(false); shell.setApplyRunEnabled(false);
        shell.setNormalizedControlsEnabled(false);
        shell.setValidationDiagnostics(List.of("Chưa kiểm tra • Chuẩn hóa hoặc kiểm tra dữ liệu để tiếp tục."), 0, 0);
        String srcFmt = isConsoleWorkspace() ? "Console" : shell.getSelectedFormat();
        String tgtFmt = isConsoleWorkspace() ? shell.getSelectedNormalizedTargetFormat() : "JSON";
        shell.setConversionInfo(srcFmt + " → " + tgtFmt);
        shell.setSummary("Chưa kiểm tra • " + srcFmt + " → " + tgtFmt, context());
    }

    public boolean validate(boolean reveal) {
        if (isDisposed) return false;

        T parsed;
        String canonical;
        try {
            parsed = parse();
            canonical = canonical(parsed);
            InputSupport.checkSize(canonical);
        } catch (IllegalArgumentException ex) {
            cancelPendingValidation();
            validationGeneration.incrementAndGet();
            normalized = null;
            lastValidatedRaw = null;
            lastValidatedSessionEpoch = -1;
            diagnostics = List.of();
            InputDiagnostic.Severity severity = ex instanceof InputValidationException ? InputDiagnostic.Severity.ERROR : InputDiagnostic.Severity.PARSE_ERROR;
            InputDiagnostic issue = new InputDiagnostic(severity, "Không thể chuẩn hóa", ex.getMessage(), "Dữ liệu nguồn");
            diagnostics = List.of(issue);
            shell.setNormalizedPreview("");
            shell.setStatus("Có lỗi", "badge-danger");
            shell.setConversionInfo(shell.getSelectedFormat() + " → JSON");
            shell.setApplyEnabled(false);
            shell.setApplyRunEnabled(false);
            shell.setNormalizedControlsEnabled(false);
            shell.setValidationDiagnostics(List.of(issue.display()), 1, 0);
            shell.setSummary("Chuyển đổi: " + shell.getSelectedFormat() + " → JSON\nTrạng thái: " + (severity == InputDiagnostic.Severity.ERROR ? "Có lỗi dữ liệu" : "Có lỗi cú pháp"), context());
            if (reveal) shell.selectTab(2);
            return false;
        }

        // Local parse & canonical succeeded. Update preview immediately on FX thread.
        String initialSrcFmt = isConsoleWorkspace() ? "Console" : shell.getSelectedFormat();
        String initialTgtFmt = isConsoleWorkspace() ? shell.getSelectedNormalizedTargetFormat() : "JSON";
        shell.setNormalizedPreview(canonical);
        shell.setConversionInfo(initialSrcFmt + " → " + initialTgtFmt);
        shell.setStatus("Đang kiểm tra...", "badge-neutral");
        shell.setValidationDiagnostics(List.of("Đang kiểm tra dữ liệu từ máy chủ..."), 0, 0);
        shell.setApplyEnabled(false);
        shell.setApplyRunEnabled(false);
        shell.setNormalizedControlsEnabled(false);

        cancelPendingValidation();
        final long gen = validationGeneration.incrementAndGet();
        this.normalized = null;
        this.lastValidatedRaw = null;
        this.lastValidatedSessionEpoch = -1;

        final T immutableInput = parsed;
        final String rawSnapshot = shell.getEditorText();
        final String formatSnapshot = shell.getSelectedFormat();
        final String contextSnapshot = context();
        final long capturedSessionEpoch = ClientSessionCoordinator.getInstance().getGeneration();
        final boolean shouldReveal = reveal;

        ValidationTask task = new ValidationTask() {
            @Override
            public void run() {
                try {
                    if (Thread.currentThread().isInterrupted() || gen != validationGeneration.get() || isDisposed
                            || capturedSessionEpoch != ClientSessionCoordinator.getInstance().getGeneration()) {
                        return;
                    }
                    List<InputDiagnostic> diag = check(immutableInput);
                    if (Thread.currentThread().isInterrupted() || gen != validationGeneration.get() || isDisposed
                            || capturedSessionEpoch != ClientSessionCoordinator.getInstance().getGeneration()) {
                        return;
                    }
                    Platform.runLater(() -> {
                        if (gen != validationGeneration.get() || isDisposed
                                || capturedSessionEpoch != ClientSessionCoordinator.getInstance().getGeneration()) {
                            return;
                        }
                        normalized = immutableInput;
                        lastValidatedRaw = rawSnapshot;
                        lastValidatedSessionEpoch = capturedSessionEpoch;
                        diagnostics = diag != null ? diag : List.of();
                        long errors = diagnostics.stream().filter(d -> d.severity() != InputDiagnostic.Severity.WARNING).count();
                        long warnings = diagnostics.size() - errors;
                        String state = errors > 0 ? "Có lỗi" : warnings > 0 ? "Cảnh báo" : "Sẵn sàng";
                        shell.setStatus(state, errors > 0 ? "badge-danger" : warnings > 0 ? "badge-warning" : "badge-success");
                        shell.setValidationDiagnostics(
                                diagnostics.isEmpty() ? List.of("✓ Sẵn sàng • Dữ liệu hợp lệ.") : diagnostics.stream().map(InputDiagnostic::display).toList(),
                                (int) errors,
                                (int) warnings
                        );
                        String sourceLabel = isConsoleWorkspace() ? "Console" : formatSnapshot;
                        String targetLabel = isConsoleWorkspace() ? shell.getSelectedNormalizedTargetFormat() : "JSON";
                        shell.setSummary(summary(immutableInput) + "\nChuyển đổi: " + sourceLabel + " → " + targetLabel + "\nTrạng thái: " + state, contextSnapshot);
                        shell.setApplyEnabled(errors == 0);
                        shell.setApplyRunEnabled(errors == 0);
                        shell.setNormalizedControlsEnabled(errors == 0);
                        if (errors == 0) {
                            if (isConsoleWorkspace()) {
                                shell.setNormalizedToolbarVisible(true);
                                shell.setNormalizedHeaderTitle("Dữ liệu chuẩn hóa (" + shell.getSelectedNormalizedTargetFormat() + ")");
                                if (selectNormalizedOnValidationSuccess) {
                                    shell.selectTab(1);
                                    selectNormalizedOnValidationSuccess = false;
                                }
                            } else {
                                shell.setNormalizedToolbarVisible(false);
                                shell.setNormalizedHeaderTitle("Dữ liệu chuẩn hóa (Canonical Preview)");
                            }
                            handleNormalizedTargetFormatChanged(shell.getSelectedNormalizedTargetFormat());
                        } else {
                            selectNormalizedOnValidationSuccess = false;
                        }

                        onServerValidationCompleted(diagnostics);

                        if (shouldReveal && errors > 0) {
                            if (isConsoleWorkspace()) {
                                shell.selectTab(0);
                                onConsoleExplicitValidationFailed();
                            } else {
                                shell.selectTab(2);
                            }
                        }
                    });
                } catch (Throwable t) {
                    if (Thread.currentThread().isInterrupted() || gen != validationGeneration.get() || isDisposed
                            || capturedSessionEpoch != ClientSessionCoordinator.getInstance().getGeneration()) {
                        return;
                    }
                    Platform.runLater(() -> {
                        if (gen != validationGeneration.get() || isDisposed
                                || capturedSessionEpoch != ClientSessionCoordinator.getInstance().getGeneration()) {
                            return;
                        }
                        normalized = null;
                        lastValidatedRaw = null;
                        lastValidatedSessionEpoch = -1;
                        String userMsg = ClientErrorMapper.toUserFriendlyMessage(t);
                        InputDiagnostic issue = new InputDiagnostic(InputDiagnostic.Severity.ERROR, "Lỗi kiểm tra", userMsg, "Máy chủ");
                        diagnostics = List.of(issue);
                        shell.setStatus("Có lỗi", "badge-danger");
                        shell.setValidationDiagnostics(List.of(issue.display()), 1, 0);
                        String sourceLabel = isConsoleWorkspace() ? "Console" : formatSnapshot;
                        String targetLabel = isConsoleWorkspace() ? shell.getSelectedNormalizedTargetFormat() : "JSON";
                        shell.setSummary("Chuyển đổi: " + sourceLabel + " → " + targetLabel + "\nTrạng thái: Có lỗi kết nối", contextSnapshot);
                        shell.setApplyEnabled(false);
                        shell.setApplyRunEnabled(false);
                        shell.setNormalizedControlsEnabled(false);
                        if (shouldReveal) {
                            if (isConsoleWorkspace()) {
                                shell.selectTab(0);
                                onConsoleExplicitValidationFailed();
                            } else {
                                shell.selectTab(2);
                            }
                        }
                    });
                }
            }

            @Override
            public void onRejected() {
                Platform.runLater(() -> {
                    if (gen != validationGeneration.get() || isDisposed) return;
                    normalized = null;
                    lastValidatedRaw = null;
                    lastValidatedSessionEpoch = -1;
                    InputDiagnostic issue = new InputDiagnostic(InputDiagnostic.Severity.ERROR, "Hệ thống bận", "Bộ kiểm tra đang quá tải. Vui lòng thử lại sau.", "Hệ thống");
                    diagnostics = List.of(issue);
                    shell.setStatus("Có lỗi", "badge-danger");
                    shell.setValidationDiagnostics(List.of(issue.display()), 1, 0);
                    shell.setSummary("Chuyển đổi: " + formatSnapshot + " → JSON\nTrạng thái: Hệ thống bận", contextSnapshot);
                    shell.setApplyEnabled(false);
                    shell.setApplyRunEnabled(false);
                    shell.setNormalizedControlsEnabled(false);
                });
            }
        };

        try {
            activeValidationTask = VALIDATION_EXECUTOR.submit(task);
        } catch (RejectedExecutionException rex) {
            task.onRejected();
        }

        return isCurrentValid();
    }

    private boolean isCurrentValid() {
        if (normalized == null || lastValidatedRaw == null) return false;
        if (lastValidatedSessionEpoch != ClientSessionCoordinator.getInstance().getGeneration()) return false;
        String cur = shell.getEditorText();
        if (!Objects.equals(lastValidatedRaw, cur)) return false;
        return diagnostics.stream().noneMatch(d -> d.severity() != InputDiagnostic.Severity.WARNING);
    }

    private void apply(boolean run) {
        T commitData = normalized;
        dispose();
        commit.accept(commitData, run);
    }

    public void cancelPendingValidation() {
        if (activeValidationTask != null) {
            activeValidationTask.cancel(true);
            activeValidationTask = null;
        }
    }

    public void dispose() {
        isDisposed = true;
        cancelPendingValidation();
        validationGeneration.incrementAndGet();
        normalized = null;
        lastValidatedRaw = null;
        lastValidatedSessionEpoch = -1;
        AppState.getInstance().removeNavigationListener(navListener);
        AppState.getInstance().removeUserListener(userListener);
        ClientSessionCoordinator.getInstance().removeSessionStateListener(sessionListener);
    }

    public boolean isDisposed() {
        return isDisposed;
    }

    public T getNormalized() {
        return normalized;
    }

    public Future<?> getActiveValidationTask() {
        return activeValidationTask;
    }

    public long getValidationGeneration() {
        return validationGeneration.get();
    }

    public boolean loadFile(File file) {
        try {
            String name = file.getName().toLowerCase(Locale.ROOT);
            String format = name.endsWith(".json") ? "JSON" : name.endsWith(".xml") ? "XML" : name.endsWith(".csv") ? "CSV" : name.endsWith(".txt") ? "Plaintext" : null;
            if (format == null || !formats().contains(format)) throw new IllegalArgumentException("Định dạng tệp không được hỗ trợ. Chọn " + String.join(", ", formats()) + ".");
            String raw = InputSupport.readFile(file.toPath());
            beforeFileLoaded(file, raw, format);
            inputMode.setValue("Từ file");
            shell.setFormatOptions(formats(), format);
            shell.setEditorText(raw);
            fileInfo.setText(file.getName() + " • " + format + " • UTF-8");
            fileInfo.setVisible(true); fileInfo.setManaged(true);
            afterFileLoaded(file, raw, format);
            invalidate();
            validate(false);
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
