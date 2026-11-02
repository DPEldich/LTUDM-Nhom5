package com.algorithmstudio.controller;

import com.algorithmstudio.component.ConsoleEditorPane;
import com.algorithmstudio.model.CpuRequest;
import com.algorithmstudio.model.ProcessTask;
import com.algorithmstudio.service.input.*;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Bounds;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

public class CpuConsoleInteractionTest {

    private static final String DEFAULT_CPU_JSON = """
            [
              {"name": "P1", "arrival": 0, "burst": 5, "priority": 1},
              {"name": "P2", "arrival": 1, "burst": 4, "priority": 2},
              {"name": "P3", "arrival": 2, "burst": 3, "priority": 3},
              {"name": "P4", "arrival": 3, "burst": 2, "priority": 4}
            ]
            """;

    @BeforeAll
    static void initFx() {
        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException ignored) {}
        Platform.setImplicitExit(false);
    }

    private static void runOnFx(Runnable r) throws Exception {
        CompletableFuture<Void> future = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                r.run();
                future.complete(null);
            } catch (Throwable t) {
                future.completeExceptionally(t);
            }
        });
        future.get(8, TimeUnit.SECONDS);
    }

    private static final class Fixture {
        final SharedInputModalController shell;
        final CpuInputModalController modal;
        final Stage stage;
        final Scene scene;
        final AtomicReference<CpuRequest> committedRequest = new AtomicReference<>();
        final AtomicBoolean committedRun = new AtomicBoolean(false);

        Fixture(String algorithm, CpuValidationService validator) throws Exception {
            CompletableFuture<SharedInputModalController> shellFuture = new CompletableFuture<>();
            CompletableFuture<Stage> stageFuture = new CompletableFuture<>();
            CompletableFuture<Scene> sceneFuture = new CompletableFuture<>();
            Platform.runLater(() -> {
                try {
                    FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/shared_input_modal_shell.fxml"));
                    Parent root = loader.load();
                    SharedInputModalController s = loader.getController();
                    Stage st = new Stage();
                    Scene sc = new Scene(root, 950, 650);
                    st.setScene(sc);
                    st.show();
                    stageFuture.complete(st);
                    sceneFuture.complete(sc);
                    shellFuture.complete(s);
                } catch (Exception e) {
                    shellFuture.completeExceptionally(e);
                }
            });
            this.shell = shellFuture.get(5, TimeUnit.SECONDS);
            this.stage = stageFuture.get(5, TimeUnit.SECONDS);
            this.scene = sceneFuture.get(5, TimeUnit.SECONDS);

            CompletableFuture<CpuInputModalController> modalFuture = new CompletableFuture<>();
            Platform.runLater(() -> {
                CpuInputModalController m = new CpuInputModalController(
                        shell, DEFAULT_CPU_JSON, DEFAULT_CPU_JSON,
                        algorithm, "3", "Lower number = higher priority",
                        "2", "4", "8", "20",
                        validator, (req, run) -> {
                            committedRequest.set(req);
                            committedRun.set(run);
                        }
                );
                modalFuture.complete(m);
            });
            this.modal = modalFuture.get(5, TimeUnit.SECONDS);
        }

        void close() {
            try {
                runOnFx(() -> {
                    modal.dispose();
                    stage.close();
                });
            } catch (Exception ignored) {}
        }
    }

    @Test
    @DisplayName("CPU Modal contains 3 input modes and mode switching toggles format control & console editor")
    void testCpuModalThreeInputModesAndFormatControlVisibility() throws Exception {
        Fixture fix = new Fixture("RR", req -> Collections.emptyList());

        runOnFx(() -> {
            var inputModeCombo = fix.modal.getInputModeControl();
            assertEquals(3, inputModeCombo.getItems().size());
            assertTrue(inputModeCombo.getItems().contains("Nhập tay"));
            assertTrue(inputModeCombo.getItems().contains("Từ file"));
            assertTrue(inputModeCombo.getItems().contains("Nhập tay Console"));

            // Initially 'Nhập tay', format selector visible
            assertEquals("Nhập tay", inputModeCombo.getValue());
            assertTrue(fix.modal.getFormatFieldBox().isVisible());
            assertFalse(fix.modal.getConsoleEditorPane().isConsoleModeActive());

            // Switch to 'Nhập tay Console'
            inputModeCombo.setValue("Nhập tay Console");
            assertTrue(fix.modal.isConsoleMode());
            assertFalse(fix.modal.getFormatFieldBox().isVisible(), "Format control must be hidden for Console");
            assertTrue(fix.modal.getConsoleEditorPane().isConsoleModeActive(), "ConsoleEditorPane must be active");
            assertEquals("cpu_normalized", fix.shell.getNormalizedFileBaseName());

            // Switch back to 'Nhập tay'
            inputModeCombo.setValue("Nhập tay");
            assertFalse(fix.modal.isConsoleMode());
            assertTrue(fix.modal.getFormatFieldBox().isVisible());
            assertFalse(fix.modal.getConsoleEditorPane().isConsoleModeActive());
        });

        fix.close();
    }

    @Test
    @DisplayName("Approved CPU sample: correct 6-row order (p5, p1, p4, p2, p6, p3) and canonical roundtrip")
    void testSampleLoadingOrderAndCanonicalRoundtrip() throws Exception {
        Fixture fix = new Fixture("RR", req -> Collections.emptyList());

        runOnFx(() -> {
            fix.modal.getInputModeControl().setValue("Nhập tay Console");
            fix.shell.setEditorText(CpuConsoleParser.DEFAULT_CONSOLE_SAMPLE);

            var result = new CpuConsoleParser().diagnose(
                    fix.shell.getEditorText(), "RR", "3", "Lower number = higher priority",
                    "2", "4", "8", "20", -1, false
            );
            assertFalse(result.hasErrors(), "Approved sample must not produce errors");
            assertEquals(6, result.processCount());

            CpuRequest req = result.request();
            assertNotNull(req);
            List<ProcessTask> tasks = req.getProcesses();
            assertEquals(6, tasks.size());
            assertEquals("P5", tasks.get(0).getName());
            assertEquals("P1", tasks.get(1).getName());
            assertEquals("P4", tasks.get(2).getName());
            assertEquals("P2", tasks.get(3).getName());
            assertEquals("P6", tasks.get(4).getName());
            assertEquals("P3", tasks.get(5).getName());

            // Roundtrip conversion: JSON, Plaintext, CSV
            String json = CpuConsoleSerializers.toJson(req);
            assertTrue(json.contains("\"name\": \"P5\""));
            String plaintext = CpuConsoleSerializers.toPlaintext(req);
            assertTrue(plaintext.startsWith("P5 5 4 2"));
            String csv = CpuConsoleSerializers.toCsv(req);
            assertTrue(csv.startsWith("name,arrival,burst,priority\nP5,5,4,2"));
        });

        fix.close();
    }

    @Test
    @DisplayName("Process counter format: '6 tiến trình · 2 lỗi' (no declared edges text)")
    void testProcessCounterAndCustomStatusFormat() throws Exception {
        Fixture fix = new Fixture("FCFS", req -> Collections.emptyList());

        runOnFx(() -> {
            fix.modal.getInputModeControl().setValue("Nhập tay Console");
            String rawWith2Errors = """
                    p1 0 5 1
                    p2 -1 4 2
                    p3 2 3 3
                    p4 3 2 4
                    p5 -1 2 5
                    p6 5 2 6
                    """;
            fix.shell.setEditorText(rawWith2Errors);
            fix.modal.runLocalConsoleCheck(false);

            String counterText = fix.modal.getConsoleEditorPane().getEdgeCounterLabel().getText();
            assertEquals("6 tiến trình · 2 lỗi", counterText, "CPU counter must strictly display '6 tiến trình · 2 lỗi'");
            assertFalse(counterText.contains("Cạnh"), "CPU counter must not mention edges");
        });

        fix.close();
    }

    @Test
    @DisplayName("Duplicate ID registered at first occurrence even if numeric values or arity are malformed")
    void testDuplicateIdFirstOccurrenceRegisteredEvenIfMalformed() throws Exception {
        Fixture fix = new Fixture("FCFS", req -> Collections.emptyList());

        runOnFx(() -> {
            fix.modal.getInputModeControl().setValue("Nhập tay Console");

            // Row 1: invalid burst -5, Row 4: same canonical ID P1 (p001)
            String raw = """
                    p1 0 -5 2
                    p2 1 3 1
                    p3 2 4 1
                    p001 3 2 1
                    """;
            fix.shell.setEditorText(raw);
            fix.modal.runLocalConsoleCheck(false);

            List<ConsoleDiagnostic> diags = fix.modal.getConsoleEditorPane().getCurrentDiagnostics();
            // Both invalid burst in row 1 AND duplicate error in row 4 must be reported!
            boolean hasBurstError = diags.stream().anyMatch(d -> d.lineNumber() == 1 && d.title().contains("Burst"));
            boolean hasDuplicateError = diags.stream().anyMatch(d -> d.lineNumber() == 4 && d.title().contains("trùng lặp") && d.relatedLineNumber() == 1);

            assertTrue(hasBurstError, "Row 1 invalid burst must be reported");
            assertTrue(hasDuplicateError, "Row 4 duplicate ID P1 must be reported cross-referencing row 1");
        });

        fix.close();
    }

    @Test
    @DisplayName("Sidebar inline errors and real Scene focus navigation with unclipped visible links at 940x640")
    void testSidebarInlineErrorsAndFocusNavigationRealScene() throws Exception {
        Fixture fixRR = new Fixture("RR", req -> Collections.emptyList());

        runOnFx(() -> {
            fixRR.stage.setWidth(940);
            fixRR.stage.setHeight(640);
            fixRR.shell.updateModalDimensions(940, 640);
            fixRR.modal.getInputModeControl().setValue("Nhập tay Console");

            String errorRaw = """
                    p5 5 4 2
                    p1 0 -5 2
                    p4 3 abc 3
                    p1 1 3 1
                    p6 6 5 1
                    p3 2 6 4
                    """;
            fixRR.shell.setEditorText(errorRaw);
            fixRR.modal.getQuantumField().setText("0"); // Invalid RR quantum
            fixRR.modal.runLocalConsoleCheck(false);

            assertTrue(fixRR.modal.getQuantumErrorLabel().isVisible(), "Quantum error label must be visible");
            assertTrue(fixRR.modal.getQuantumField().getStyleClass().contains("text-field-error"));

            ConsoleDiagnostic qDiag = fixRR.modal.getConsoleEditorPane().getCurrentDiagnostics().stream()
                    .filter(d -> "quantum".equals(d.fieldTarget()))
                    .findFirst().orElse(null);
            assertNotNull(qDiag);

            fixRR.modal.getConsoleEditorPane().revealFirstError();
            assertTrue(fixRR.modal.getQuantumField().isFocused(), "Quantum field must be focused in real Scene");

            // Apply CSS and layout to scene root so ListView and VirtualFlow cells are laid out at 940x640
            fixRR.scene.getRoot().applyCss();
            fixRR.scene.getRoot().layout();

            // Verify that all visible related hyperlinks in error list are bounded within ListView viewport
            ListView<ConsoleDiagnostic> errorList = fixRR.modal.getConsoleEditorPane().getErrorListView();
            assertTrue(errorList.isVisible());
            errorList.applyCss();
            errorList.layout();

            Bounds listBounds = errorList.localToScene(errorList.getBoundsInLocal());
            boolean verifiedQuantumLink = false;
            for (javafx.scene.Node cellNode : errorList.lookupAll(".list-cell")) {
                if (cellNode instanceof ListCell<?> cell && cell.getItem() != null) {
                    Hyperlink link = (Hyperlink) cell.lookup(".related-line-link");
                    if (link != null && link.isVisible()) {
                        link.applyCss();
                        link.layout();
                        Bounds linkBounds = link.localToScene(link.getBoundsInLocal());
                        assertTrue(linkBounds.getMinX() >= listBounds.getMinX(),
                                "Link minX (" + linkBounds.getMinX() + ") must be within ListView (" + listBounds.getMinX() + ")");
                        assertTrue(linkBounds.getMaxX() <= listBounds.getMaxX() + 4.0,
                                "Link maxX (" + linkBounds.getMaxX() + ") must be within ListView (" + listBounds.getMaxX() + ") - no clipping at right!");
                        if (link.getText().contains("Quantum")) {
                            verifiedQuantumLink = true;
                        }
                    }
                }
            }
            assertTrue(verifiedQuantumLink, "Quantum related link must be verified in ListView viewport");

            // Scroll to duplicate error (index 3) and verify [Dòng 2] link bounds and click selection
            errorList.scrollTo(3);
            fixRR.scene.getRoot().layout();
            boolean verifiedDupLink = false;
            for (javafx.scene.Node cellNode : errorList.lookupAll(".list-cell")) {
                if (cellNode instanceof ListCell<?> cell && cell.getItem() != null) {
                    Hyperlink link = (Hyperlink) cell.lookup(".related-line-link");
                    if (link != null && link.isVisible() && link.getText().contains("Dòng 2")) {
                        link.applyCss();
                        link.layout();
                        Bounds linkBounds = link.localToScene(link.getBoundsInLocal());
                        assertTrue(linkBounds.getMinX() >= listBounds.getMinX(),
                                "Link minX must be within ListView");
                        assertTrue(linkBounds.getMaxX() <= listBounds.getMaxX() + 4.0,
                                "Link maxX must be within ListView");
                        verifiedDupLink = true;

                        // Clicking duplicate line link selects line in editor
                        link.fire();
                        assertTrue(fixRR.shell.getEditorControl().getSelection().getLength() > 0,
                                "Clicking duplicate line link must select row in editor");
                    }
                }
            }
            assertTrue(verifiedDupLink, "Duplicate line cross-reference link must be verified and clickable");
        });

        fixRR.close();
    }

    @Test
    @DisplayName("Defensive: absurd server diagnostic process index (e.g. processes[999999999999999999].burst) falls back safely")
    void testDefensiveAbsurdServerProcessIndex() throws Exception {
        InputDiagnostic absurdIndexDiag = new InputDiagnostic(
                InputDiagnostic.Severity.ERROR,
                "Lỗi chỉ số vượt giới hạn",
                "Tiến trình chỉ số khổng lồ.",
                "processes[999999999999999999].burst"
        );
        Fixture fix = new Fixture("FCFS", req -> List.of(absurdIndexDiag));

        runOnFx(() -> {
            fix.modal.getInputModeControl().setValue("Nhập tay Console");
            fix.shell.setEditorText(CpuConsoleParser.DEFAULT_CONSOLE_SAMPLE);
            assertDoesNotThrow(() -> fix.modal.validate(false));
        });

        Thread.sleep(250);

        runOnFx(() -> {
            List<ConsoleDiagnostic> diags = fix.modal.getConsoleEditorPane().getCurrentDiagnostics();
            ConsoleDiagnostic mapped = diags.stream()
                    .filter(d -> d.title().contains("Lỗi chỉ số vượt giới hạn"))
                    .findFirst().orElse(null);
            assertNotNull(mapped, "Absurd index diagnostic must be mapped");
            assertEquals(-1, mapped.lineNumber(), "Absurd index must fall back to global diagnostic");
        });

        fix.close();
    }

    @Test
    @DisplayName("Warning readiness: warning survives validation, conversion change, and caret debounce without green overwrite")
    void testWarningReadinessPreservedAcrossConversionAndDebounce() throws Exception {
        InputDiagnostic warn = new InputDiagnostic(InputDiagnostic.Severity.WARNING, "Cảnh báo máy chủ", "Tài nguyên tiệm cận ngưỡng.", "processes");
        Fixture fix = new Fixture("FCFS", req -> List.of(warn));

        runOnFx(() -> {
            fix.modal.getInputModeControl().setValue("Nhập tay Console");
            fix.shell.setEditorText(CpuConsoleParser.DEFAULT_CONSOLE_SAMPLE);
            fix.modal.validate(false);
        });

        Thread.sleep(250);

        runOnFx(() -> {
            assertEquals("Cảnh báo", fix.shell.getModalStatusLabel().getText(), "Status must be 'Cảnh báo' for warning");
            assertTrue(fix.shell.getModalStatusLabel().getStyleClass().contains("badge-warning"));
            assertTrue(fix.shell.isApplyEnabled(), "Warnings must still allow Apply");

            // Format change (JSON -> Plaintext -> CSV) must retain 'Cảnh báo' and NOT become 'Sẵn sàng' green
            fix.shell.getNormalizedTargetFormatControl().setValue("Plaintext");
            assertEquals("Cảnh báo", fix.shell.getModalStatusLabel().getText(), "Format change must retain 'Cảnh báo'");
            assertTrue(fix.shell.getModalStatusLabel().getStyleClass().contains("badge-warning"));
            assertTrue(fix.shell.isApplyEnabled());

            // Debounced caret check must retain 'Cảnh báo'
            fix.shell.getEditorControl().positionCaret(5);
            fix.modal.runLocalConsoleCheck(true);
            assertEquals("Cảnh báo", fix.shell.getModalStatusLabel().getText(), "Caret debounce must retain 'Cảnh báo'");
            assertTrue(fix.shell.getModalStatusLabel().getStyleClass().contains("badge-warning"));
            assertTrue(fix.shell.isApplyEnabled());
        });

        fix.close();
    }

    @Test
    @DisplayName("Relevant-only sidebar validation: FCFS ignores hidden RR/MLFQ, RR ignores MLFQ, MLFQ ignores RR")
    void testRelevantOnlySidebarValidation() throws Exception {
        // 1. FCFS: even if quantum has "-99" and mlfqQ0 has "0", FCFS must validate successfully
        Fixture fixFcfs = new Fixture("FCFS", req -> Collections.emptyList());
        runOnFx(() -> {
            fixFcfs.modal.getInputModeControl().setValue("Nhập tay Console");
            fixFcfs.shell.setEditorText(CpuConsoleParser.DEFAULT_CONSOLE_SAMPLE);

            // Set invalid hidden sidebar values
            fixFcfs.modal.getQuantumField().setText("-99");
            fixFcfs.modal.getMlfqQ0Field().setText("0");

            fixFcfs.modal.validate(false);
        });
        Thread.sleep(250);
        runOnFx(() -> {
            assertTrue(fixFcfs.shell.isApplyEnabled(), "FCFS must validate successfully despite invalid hidden RR/MLFQ fields");
            assertFalse(fixFcfs.modal.getQuantumErrorLabel().isVisible(), "Hidden quantum error must not show in FCFS");
            assertFalse(fixFcfs.modal.getMlfqQ0ErrorLabel().isVisible(), "Hidden MLFQ Q0 error must not show in FCFS");
        });
        fixFcfs.close();

        // 2. RR: invalid MLFQ hidden fields must be ignored
        Fixture fixRR = new Fixture("RR", req -> Collections.emptyList());
        runOnFx(() -> {
            fixRR.modal.getInputModeControl().setValue("Nhập tay Console");
            fixRR.shell.setEditorText(CpuConsoleParser.DEFAULT_CONSOLE_SAMPLE);

            fixRR.modal.getQuantumField().setText("4"); // valid RR quantum
            fixRR.modal.getMlfqQ0Field().setText("-1");  // invalid MLFQ field (hidden)

            fixRR.modal.validate(false);
        });
        Thread.sleep(250);
        runOnFx(() -> {
            assertTrue(fixRR.shell.isApplyEnabled(), "RR must validate successfully ignoring invalid hidden MLFQ field");
            assertFalse(fixRR.modal.getQuantumErrorLabel().isVisible());
            assertFalse(fixRR.modal.getMlfqQ0ErrorLabel().isVisible());
        });
        fixRR.close();

        // 3. MLFQ: invalid RR hidden field must be ignored
        Fixture fixMlfq = new Fixture("MLFQ", req -> Collections.emptyList());
        runOnFx(() -> {
            fixMlfq.modal.getInputModeControl().setValue("Nhập tay Console");
            fixMlfq.shell.setEditorText(CpuConsoleParser.DEFAULT_CONSOLE_SAMPLE);

            fixMlfq.modal.getQuantumField().setText("-50"); // invalid RR quantum (hidden)
            fixMlfq.modal.getMlfqQ0Field().setText("2");     // valid MLFQ
            fixMlfq.modal.getMlfqQ1Field().setText("4");
            fixMlfq.modal.getMlfqQ2Field().setText("8");
            fixMlfq.modal.getMlfqBoostField().setText("20");

            fixMlfq.modal.validate(false);
        });
        Thread.sleep(250);
        runOnFx(() -> {
            assertTrue(fixMlfq.shell.isApplyEnabled(), "MLFQ must validate successfully ignoring invalid hidden RR quantum");
            assertFalse(fixMlfq.modal.getQuantumErrorLabel().isVisible());
            assertFalse(fixMlfq.modal.getMlfqQ0ErrorLabel().isVisible());
        });
        fixMlfq.close();
    }

    @Test
    @DisplayName("Server diagnostics mapping: structured locations mlfqQ0, processes[i].priority, warnings, and caret debounce")
    void testServerDiagnosticsMappingStructuredAndProcessTokens() throws Exception {
        InputDiagnostic q0Err = new InputDiagnostic(InputDiagnostic.Severity.ERROR, "Lỗi Q0", "Quantum Q0 không hợp lệ.", "mlfqQ0");
        InputDiagnostic p1PriorityErr = new InputDiagnostic(InputDiagnostic.Severity.ERROR, "Lỗi priority", "Độ ưu tiên không được chấp nhận.", "processes[1].priority");
        InputDiagnostic warnDiag = new InputDiagnostic(InputDiagnostic.Severity.WARNING, "Cảnh báo tải", "Thời gian xử lý có thể dài.", "processes[0].arrival");

        Fixture fix = new Fixture("MLFQ", req -> List.of(q0Err, p1PriorityErr, warnDiag));

        runOnFx(() -> {
            fix.modal.getInputModeControl().setValue("Nhập tay Console");
            fix.shell.setEditorText(CpuConsoleParser.DEFAULT_CONSOLE_SAMPLE);
            fix.modal.validate(false);
        });

        Thread.sleep(200);

        runOnFx(() -> {
            List<ConsoleDiagnostic> diags = fix.modal.getConsoleEditorPane().getCurrentDiagnostics();

            // 1. mlfqQ0 must map to mlfqQ0 sidebar field (NOT generic quantum)
            ConsoleDiagnostic q0Mapped = diags.stream().filter(d -> "mlfqQ0".equals(d.fieldTarget())).findFirst().orElse(null);
            assertNotNull(q0Mapped, "Server diagnostic with location mlfqQ0 must map to mlfqQ0 fieldTarget");
            assertTrue(fix.modal.getMlfqQ0ErrorLabel().isVisible());
            assertFalse(fix.modal.getQuantumErrorLabel().isVisible(), "RR quantum must NOT receive mlfqQ0 error");

            // 2. processes[1].priority must map to process 1 (row 2 in sample: 'p1 0 5 2') priority token
            ConsoleDiagnostic p1Mapped = diags.stream().filter(d -> d.lineNumber() == 2 && d.title().contains("priority")).findFirst().orElse(null);
            assertNotNull(p1Mapped, "Server diagnostic processes[1].priority must map to raw process row 2");
            assertTrue(p1Mapped.startChar() > 0 && p1Mapped.endChar() > p1Mapped.startChar(), "Token span must be mapped");

            // 3. Warning must be kept in cached list with WARNING severity
            ConsoleDiagnostic warnMapped = diags.stream().filter(d -> d.severity() == ConsoleDiagnostic.Severity.WARNING && d.title().contains("Cảnh báo")).findFirst().orElse(null);
            assertNotNull(warnMapped, "Server warning must be preserved in diagnostics list");

            // 4. Caret-only movement preserves cached server diagnostics
            fix.shell.getEditorControl().positionCaret(5);
            fix.modal.runLocalConsoleCheck(true);

            List<ConsoleDiagnostic> diagsAfterCaret = fix.modal.getConsoleEditorPane().getCurrentDiagnostics();
            assertTrue(diagsAfterCaret.stream().anyMatch(d -> "mlfqQ0".equals(d.fieldTarget())));
            assertTrue(diagsAfterCaret.stream().anyMatch(d -> d.lineNumber() == 2 && d.title().contains("priority")));
        });

        fix.close();
    }

    @Test
    @DisplayName("Real TextArea typing invalidates server cache and drops stale delayed callbacks without manual invalidate")
    void testRealTextAreaTypingInvalidatesServerCacheAndRejectsStaleDelayedResponses() throws Exception {
        CompletableFuture<List<InputDiagnostic>> delayedResponse = new CompletableFuture<>();
        Fixture fix = new Fixture("FCFS", req -> {
            try {
                return delayedResponse.get(5, TimeUnit.SECONDS);
            } catch (Exception e) {
                return Collections.emptyList();
            }
        });

        // 1. Initial successful validation
        delayedResponse.complete(Collections.emptyList());
        runOnFx(() -> {
            fix.modal.getInputModeControl().setValue("Nhập tay Console");
            fix.shell.setEditorText(CpuConsoleParser.DEFAULT_CONSOLE_SAMPLE);
            fix.modal.validate(false);
        });

        Thread.sleep(250);

        runOnFx(() -> {
            assertTrue(fix.shell.isApplyEnabled(), "Apply button must be enabled initially");
            assertEquals("Sẵn sàng", fix.shell.getModalStatusLabel().getText());
        });

        // 2. Now user types via TextArea.replaceText WITHOUT calling modal.invalidate()
        CompletableFuture<List<InputDiagnostic>> delayedNext = new CompletableFuture<>();
        CpuInputModalController.setDefaultValidatorForTesting(req -> {
            try {
                return delayedNext.get(5, TimeUnit.SECONDS);
            } catch (Exception e) {
                return Collections.emptyList();
            }
        });

        runOnFx(() -> {
            // Real edit on TextArea
            fix.shell.getEditorControl().replaceText(0, 2, "p9");

            // Apply / ApplyRun / NormalizedControls must be IMMEDIATELY disabled!
            assertFalse(fix.shell.isApplyEnabled(), "Apply must be immediately disabled on TextArea edit");
            assertFalse(fix.shell.isApplyRunEnabled(), "ApplyRun must be immediately disabled on TextArea edit");
            assertNull(fix.modal.getNormalized(), "Normalized cache must be immediately dropped");
            assertEquals("Chưa kiểm tra", fix.shell.getModalStatusLabel().getText());
        });

        // 3. Stale completion from an old validator task cannot re-enable Apply
        delayedNext.complete(Collections.emptyList());
        Thread.sleep(150);

        runOnFx(() -> {
            assertFalse(fix.shell.isApplyEnabled(), "Stale callback must not enable Apply after text edit");
        });

        fix.close();
    }

    @Test
    @DisplayName("Disposal cancels pending/delayed server validation tasks gracefully")
    void testDisposalCancelsDelayedServerValidationGracefully() throws Exception {
        CompletableFuture<List<InputDiagnostic>> slowValidator = new CompletableFuture<>();
        Fixture fix = new Fixture("FCFS", req -> {
            try {
                return slowValidator.get(5, TimeUnit.SECONDS);
            } catch (Exception e) {
                return Collections.emptyList();
            }
        });

        runOnFx(() -> {
            fix.modal.getInputModeControl().setValue("Nhập tay Console");
            fix.shell.setEditorText(CpuConsoleParser.DEFAULT_CONSOLE_SAMPLE);
            fix.modal.validate(false);

            // Dispose while validation is executing in background
            fix.modal.dispose();
            assertTrue(fix.modal.isDisposed());
        });

        // Now let slow validator finish
        slowValidator.complete(Collections.emptyList());
        Thread.sleep(100);

        runOnFx(() -> {
            assertFalse(fix.shell.isApplyEnabled(), "Disposed modal must not accept delayed validation results");
            assertNull(fix.modal.getNormalized());
        });

        fix.close();
    }

    @Test
    @DisplayName("Incomplete row while caret is in line shows INCOMPLETE without red status or cursor jump")
    void testIncompleteCaretLineInConsoleEditor() throws Exception {
        Fixture fix = new Fixture("FCFS", req -> Collections.emptyList());

        runOnFx(() -> {
            fix.modal.getInputModeControl().setValue("Nhập tay Console");
            String raw = "p1 0 5 1\np2 1 4 2\np3 2 3 3\np4 3";
            fix.shell.getEditorControl().setText(raw);
            fix.shell.getEditorControl().positionCaret(raw.length()); // caret is at line 4

            fix.modal.runLocalConsoleCheck(true);

            assertEquals("Đang nhập...", fix.shell.getModalStatusLabel().getText());
            assertTrue(fix.shell.getModalStatusLabel().getStyleClass().contains("badge-neutral"));
            assertFalse(fix.shell.getModalStatusLabel().getStyleClass().contains("badge-danger"));
        });

        fix.close();
    }

    @Test
    @DisplayName("Explicit validation: failure stays on Source tab (Tab 0) and reveals error; success switches to Normalized (Tab 1)")
    void testExplicitButtonsValidationSuccessAndFailure() throws Exception {
        Fixture fix = new Fixture("FCFS", req -> Collections.emptyList());

        runOnFx(() -> {
            fix.modal.getInputModeControl().setValue("Nhập tay Console");

            // 1. Failure case
            fix.shell.setEditorText("p1 0 5 1\n# only 1 process");
            Button btnNormalize = (Button) fix.shell.getConfigSlot().lookup("#inputNormalize");
            btnNormalize.fire();

            assertEquals(0, fix.shell.getSelectedTabIndex(), "Failed validation must stay on Tab 0");
            assertTrue(fix.modal.getConsoleEditorPane().getErrorListContainer().isVisible(), "Error list must be expanded on failure");
            assertFalse(fix.shell.isApplyEnabled());

            // 2. Success case
            fix.shell.setEditorText(CpuConsoleParser.DEFAULT_CONSOLE_SAMPLE);
            btnNormalize.fire();
        });

        Thread.sleep(250);

        runOnFx(() -> {
            assertEquals(1, fix.shell.getSelectedTabIndex(), "Successful Normalize must switch to Tab 1 (Normalized)");
            assertTrue(fix.shell.isApplyEnabled(), "Apply button must be enabled");
            assertTrue(fix.shell.getNormalizedToolbar().isVisible(), "Normalized toolbar must be visible");
        });

        fix.close();

        // 3. Delayed async validation with Normalize button
        CompletableFuture<List<InputDiagnostic>> slowValidator = new CompletableFuture<>();
        Fixture fixDelayed = new Fixture("FCFS", req -> {
            try {
                return slowValidator.get(5, TimeUnit.SECONDS);
            } catch (Exception e) {
                return Collections.emptyList();
            }
        });

        runOnFx(() -> {
            fixDelayed.modal.getInputModeControl().setValue("Nhập tay Console");
            fixDelayed.shell.setEditorText(CpuConsoleParser.DEFAULT_CONSOLE_SAMPLE);
            Button btnNormalize = (Button) fixDelayed.shell.getConfigSlot().lookup("#inputNormalize");
            btnNormalize.fire();

            // During async validation, modal MUST stay on Tab 0
            assertEquals(0, fixDelayed.shell.getSelectedTabIndex(), "During async validation, modal must stay on Tab 0");
        });

        slowValidator.complete(Collections.emptyList());
        Thread.sleep(250);

        runOnFx(() -> {
            // Once async validation completes successfully, switches to Tab 1
            assertEquals(1, fixDelayed.shell.getSelectedTabIndex(), "After async success, modal must switch to Tab 1");
            assertTrue(fixDelayed.shell.isApplyEnabled());
        });

        fixDelayed.close();
    }

    @Test
    @DisplayName("Server-valid readiness survives pending debounce after explicit Check/Normalize/Apply")
    void testServerValidReadinessSurvivesPendingDebounce() throws Exception {
        Fixture fix = new Fixture("FCFS", req -> Collections.emptyList());

        runOnFx(() -> {
            fix.modal.getInputModeControl().setValue("Nhập tay Console");
            fix.shell.setEditorText(CpuConsoleParser.DEFAULT_CONSOLE_SAMPLE);
            fix.modal.validate(false);
        });

        Thread.sleep(250);

        runOnFx(() -> {
            assertEquals("Sẵn sàng", fix.shell.getModalStatusLabel().getText());
            assertTrue(fix.shell.isApplyEnabled());

            // Simulate debounced check triggered right after server completion
            fix.modal.runLocalConsoleCheck(true);

            // Status must SURVIVE and remain 'Sẵn sàng' and Apply remains enabled!
            assertEquals("Sẵn sàng", fix.shell.getModalStatusLabel().getText(), "Status must survive debounced check");
            assertTrue(fix.shell.isApplyEnabled(), "Apply must remain enabled");
        });

        fix.close();
    }

    @Test
    @DisplayName("Separate drafts for all modes: preserve empty draft on switch, never auto sample, sample explicit")
    void testModeRoundtripPreservesSeparateDraftsAndEmptyDraft() throws Exception {
        Fixture fix = new Fixture("FCFS", req -> Collections.emptyList());

        runOnFx(() -> {
            // Freeform mode starts with DEFAULT_CPU_JSON
            assertEquals("Nhập tay", fix.modal.getInputModeControl().getValue());
            String freeformDraft = fix.shell.getEditorText();
            assertTrue(freeformDraft.contains("P1"));

            // Switch to Console: draft MUST be empty initially (never auto sample!)
            fix.modal.getInputModeControl().setValue("Nhập tay Console");
            assertEquals("", fix.shell.getEditorText(), "Console draft must be empty initially, never auto-sample");

            // Type something in Console
            String customConsole = "p1 0 5 1\np2 1 4 2\np3 2 3 3\np4 3 2 4\n";
            fix.shell.setEditorText(customConsole);

            // Switch back to Freeform: restores original Freeform draft
            fix.modal.getInputModeControl().setValue("Nhập tay");
            assertEquals(freeformDraft, fix.shell.getEditorText());

            // Switch to Console: restores custom Console draft
            fix.modal.getInputModeControl().setValue("Nhập tay Console");
            assertEquals(customConsole, fix.shell.getEditorText());

            // Explicit load sample respects current mode
            Button btnSample = (Button) fix.shell.getModalRoot().lookup("#btnSample");
            btnSample.fire();
            assertEquals(CpuConsoleParser.DEFAULT_CONSOLE_SAMPLE, fix.shell.getEditorText());
        });

        fix.close();
    }

    @Test
    @DisplayName("CPU XML file loading selects XML and parses processes through the modal")
    void testXmlFileLoading() throws Exception {
        Fixture fix = new Fixture("RR", req -> Collections.emptyList());
        File tempFile = File.createTempFile("test_cpu_import", ".xml");
        tempFile.deleteOnExit();
        String xml = """
                <cpu><processes>
                  <process name="P1" arrival="0" burst="8" priority="3" />
                  <process name="P2" arrival="1" burst="4" priority="1" />
                  <process name="P3" arrival="2" burst="9" priority="4" />
                  <process name="P4" arrival="3" burst="5" priority="2" />
                </processes></cpu>
                """;
        Files.writeString(tempFile.toPath(), xml);
        try {
            runOnFx(() -> {
                assertTrue(fix.modal.formats().contains("XML"));
                assertTrue(fix.modal.loadFile(tempFile));
                assertEquals("Từ file", fix.modal.getInputModeControl().getValue());
                assertEquals("XML", fix.shell.getSelectedFormat());
                assertEquals(xml, fix.shell.getEditorText());
                var request = fix.modal.parse();
                assertEquals(4, request.getProcesses().size());
                assertEquals("P1", request.getProcesses().get(0).getName());
                assertEquals(8, request.getProcesses().get(0).getBurst());
                assertEquals(3, request.getQuantum());
            });
        } finally {
            fix.close();
        }
    }

    @Test
    @DisplayName("File loading while in Console preserves Console draft and places file in 'Từ file'")
    void testFileLoadingWhileInConsolePreservesConsoleDraft() throws Exception {
        Fixture fix = new Fixture("FCFS", req -> Collections.emptyList());

        File tempFile = File.createTempFile("test_cpu_import", ".json");
        tempFile.deleteOnExit();
        String fileContent = "[{\"name\":\"P99\",\"arrival\":0,\"burst\":10,\"priority\":1},"
                + "{\"name\":\"P98\",\"arrival\":1,\"burst\":10,\"priority\":1},"
                + "{\"name\":\"P97\",\"arrival\":2,\"burst\":10,\"priority\":1},"
                + "{\"name\":\"P96\",\"arrival\":3,\"burst\":10,\"priority\":1}]";
        Files.writeString(tempFile.toPath(), fileContent);

        runOnFx(() -> {
            fix.modal.getInputModeControl().setValue("Nhập tay Console");
            String consoleDraft = "p1 0 5 1\np2 1 4 2\np3 2 3 3\np4 3 2 4\n";
            fix.shell.setEditorText(consoleDraft);

            // Load file
            boolean loaded = fix.modal.loadFile(tempFile);
            assertTrue(loaded);

            // Mode is now 'Từ file' with loaded file content
            assertEquals("Từ file", fix.modal.getInputModeControl().getValue());
            assertEquals(fileContent, fix.shell.getEditorText());

            // Switching back to Console restores original Console draft!
            fix.modal.getInputModeControl().setValue("Nhập tay Console");
            assertEquals(consoleDraft, fix.shell.getEditorText());
        });

        fix.close();
    }

    @Test
    @DisplayName("Normalize tab one-way conversions: JSON, Plaintext, CSV preserve row order and recover on format change")
    void testNormalizeOneWayConversionsAndRecovery() throws Exception {
        Fixture fix = new Fixture("RR", req -> Collections.emptyList());

        runOnFx(() -> {
            fix.modal.getInputModeControl().setValue("Nhập tay Console");
            fix.shell.setEditorText(CpuConsoleParser.DEFAULT_CONSOLE_SAMPLE);
            fix.modal.validate(false);
        });

        Thread.sleep(250);

        runOnFx(() -> {
            fix.shell.selectTab(1);

            // 1. JSON
            fix.shell.getNormalizedTargetFormatControl().setValue("JSON (Canonical)");
            String jsonPreview = fix.shell.getNormalizedPreview();
            assertTrue(jsonPreview.contains("\"P5\""));
            assertTrue(jsonPreview.contains("\"P1\""));
            assertFalse(fix.shell.getCopyNormalizedButton().isDisable());
            assertFalse(fix.shell.getSaveNormalizedButton().isDisable());

            // 2. Plaintext
            fix.shell.getNormalizedTargetFormatControl().setValue("Plaintext");
            String plainPreview = fix.shell.getNormalizedPreview();
            assertTrue(plainPreview.startsWith("P5 5 4 2"));

            // 3. CSV
            fix.shell.getNormalizedTargetFormatControl().setValue("CSV");
            String csvPreview = fix.shell.getNormalizedPreview();
            assertTrue(csvPreview.startsWith("name,arrival,burst,priority\nP5,5,4,2"));

            // Recovery: changing format back to JSON maintains "Sẵn sàng"
            fix.shell.getNormalizedTargetFormatControl().setValue("JSON (Canonical)");
            assertEquals("Sẵn sàng", fix.shell.getModalStatusLabel().getText());
        });

        fix.close();
    }

    @Test
    @DisplayName("Apply & Run callback commits run==true and preserves original sample row order")
    void testApplyAndRunCallbackWithOriginalRowOrder() throws Exception {
        Fixture fix = new Fixture("RR", req -> Collections.emptyList());

        runOnFx(() -> {
            fix.modal.getInputModeControl().setValue("Nhập tay Console");
            fix.shell.setEditorText(CpuConsoleParser.DEFAULT_CONSOLE_SAMPLE);
            fix.modal.validate(false);
        });

        Thread.sleep(250);

        runOnFx(() -> {
            Button btnApplyRun = (Button) fix.shell.getModalRoot().lookup("#btnApplyRun");
            btnApplyRun.fire();

            assertTrue(fix.committedRun.get(), "Apply & Run button must pass run==true to commit callback");
            CpuRequest committed = fix.committedRequest.get();
            assertNotNull(committed);
            assertEquals("RR", committed.getAlgorithm());

            // Original sample order: P5, P1, P4, P2, P6, P3
            List<ProcessTask> tasks = committed.getProcesses();
            assertEquals(6, tasks.size());
            assertEquals("P5", tasks.get(0).getName());
            assertEquals("P1", tasks.get(1).getName());
            assertEquals("P4", tasks.get(2).getName());
            assertEquals("P2", tasks.get(3).getName());
            assertEquals("P6", tasks.get(4).getName());
            assertEquals("P3", tasks.get(5).getName());
        });

        fix.close();
    }

    @Test
    @DisplayName("Graph Input Modal remains completely functional (zero regression)")
    void testGraphModalRegressionSafety() throws Exception {
        CompletableFuture<SharedInputModalController> shellFuture = new CompletableFuture<>();
        CompletableFuture<Stage> stageFuture = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/shared_input_modal_shell.fxml"));
                Parent root = loader.load();
                SharedInputModalController s = loader.getController();
                Stage st = new Stage();
                st.setScene(new Scene(root, 950, 650));
                st.show();
                stageFuture.complete(st);
                shellFuture.complete(s);
            } catch (Exception e) {
                shellFuture.completeExceptionally(e);
            }
        });
        SharedInputModalController shell = shellFuture.get(5, TimeUnit.SECONDS);
        Stage stage = stageFuture.get(5, TimeUnit.SECONDS);

        CompletableFuture<GraphInputModalController> graphModalFuture = new CompletableFuture<>();
        Platform.runLater(() -> {
            GraphInputModalController gm = new GraphInputModalController(
                    shell, GraphInputModalController.DEFAULT_CONSOLE_SAMPLE, GraphInputModalController.DEFAULT_CONSOLE_SAMPLE,
                    "Dijkstra", "Undirected", "1", "10",
                    req -> Collections.emptyList(), (req, run) -> {}
            );
            graphModalFuture.complete(gm);
        });
        GraphInputModalController graphModal = graphModalFuture.get(5, TimeUnit.SECONDS);

        runOnFx(() -> {
            assertEquals("graph_normalized", shell.getNormalizedFileBaseName(), "Graph modal must keep graph_normalized base name");
            graphModal.getInputModeControl().setValue("Nhập tay Console");
            assertTrue(graphModal.isConsoleMode());
            assertTrue(graphModal.getConsoleEditorPane().isConsoleModeActive());
            graphModal.dispose();
            stage.close();
        });
    }
}
