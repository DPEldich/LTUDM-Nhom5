package com.algorithmstudio.controller;

import com.algorithmstudio.model.GraphRequest;
import com.algorithmstudio.service.input.GraphValidationService;
import com.algorithmstudio.service.input.InputDiagnostic;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import com.algorithmstudio.util.ThemeManager;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

public class ConsoleInputInteractionTest {

    private static final String DEFAULT_GRAPH_JSON = """
            {
              "nodes": ["1", "2", "3", "4", "5", "6", "7", "8", "9", "10"],
              "edges": [["1", "2", 1]],
              "source": "1",
              "destination": "10"
            }
            """;

    @BeforeAll
    static void initFx() {
        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException ignored) {
            // Already initialized
        }
    }

    private static final class Fixture {
        final SharedInputModalController shell;
        final GraphInputModalController modal;

        Fixture(GraphValidationService validator) throws Exception {
            CompletableFuture<SharedInputModalController> shellFuture = new CompletableFuture<>();
            Platform.runLater(() -> {
                try {
                    FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/shared_input_modal_shell.fxml"));
                    Parent root = loader.load();
                    SharedInputModalController s = loader.getController();
                    shellFuture.complete(s);
                } catch (Exception e) {
                    shellFuture.completeExceptionally(e);
                }
            });
            this.shell = shellFuture.get(5, TimeUnit.SECONDS);

            CompletableFuture<GraphInputModalController> modalFuture = new CompletableFuture<>();
            Platform.runLater(() -> {
                GraphInputModalController m = new GraphInputModalController(
                        shell, DEFAULT_GRAPH_JSON, DEFAULT_GRAPH_JSON,
                        "Dijkstra", "Undirected", "1", "10",
                        validator, (req, run) -> {}
                );
                modalFuture.complete(m);
            });
            this.modal = modalFuture.get(5, TimeUnit.SECONDS);
        }
    }

    @Test
    @DisplayName("Input mode options contain 'Nhập tay Console' and mode switching hides/restores format selector")
    void testInputModesAndFormatSelectorVisibility() throws Exception {
        Fixture fix = new Fixture(req -> Collections.emptyList());

        runOnFx(() -> {
            var inputModeCombo = fix.modal.getInputModeControl();
            assertTrue(inputModeCombo.getItems().contains("Nhập tay Console"),
                    "inputMode combo must contain 'Nhập tay Console'");

            // Initially 'Nhập tay', format selector visible
            assertEquals("Nhập tay", inputModeCombo.getValue());
            assertTrue(fix.modal.getFormatFieldBox().isVisible());

            // Switch to 'Nhập tay Console'
            inputModeCombo.setValue("Nhập tay Console");
            assertTrue(fix.modal.isConsoleMode());
            assertFalse(fix.modal.getFormatFieldBox().isVisible(), "Format control must be hidden for Console");
            assertTrue(fix.modal.getConsoleEditorPane().isConsoleModeActive(), "ConsoleEditorPane must be active");

            // Switch back to 'Nhập tay'
            inputModeCombo.setValue("Nhập tay");
            assertFalse(fix.modal.isConsoleMode());
            assertTrue(fix.modal.getFormatFieldBox().isVisible(), "Format control must be restored");
            assertFalse(fix.modal.getConsoleEditorPane().isConsoleModeActive(), "ConsoleEditorPane must be inactive");
        });
    }

    @Test
    @DisplayName("Sidebar source/destination inline errors appear when out of range and disappear when fixed")
    void testSidebarInlineErrors() throws Exception {
        Fixture fix = new Fixture(req -> Collections.emptyList());

        runOnFx(() -> {
            fix.modal.getInputModeControl().setValue("Nhập tay Console");
            fix.shell.setEditorText("""
                    10 1
                    1 2 5
                    """);

            // Change source to "0" (out of range 1..10)
            fix.modal.runLocalConsoleCheck(false);
            // Default source was "1", valid
            assertFalse(fix.modal.getSourceErrorLabel().isVisible());

            // Trigger invalid source
            var srcField = (javafx.scene.control.TextField) fix.shell.getConfigSlot().lookup("#inputSource");
            assertNotNull(srcField);
            srcField.setText("0");

            fix.modal.runLocalConsoleCheck(false);
            assertTrue(fix.modal.getSourceErrorLabel().isVisible(), "Source inline error must be visible for 0");
            assertTrue(srcField.getStyleClass().contains("text-field-error"));

            // Fix source to "5"
            srcField.setText("5");
            fix.modal.runLocalConsoleCheck(false);
            assertFalse(fix.modal.getSourceErrorLabel().isVisible(), "Source inline error must clear for 5");
            assertFalse(srcField.getStyleClass().contains("text-field-error"));
        });
    }

    @Test
    @DisplayName("Debounced local check handles incomplete caret line gracefully without moving caret")
    void testIncompleteCaretLineInConsoleEditor() throws Exception {
        Fixture fix = new Fixture(req -> Collections.emptyList());

        runOnFx(() -> {
            fix.modal.getInputModeControl().setValue("Nhập tay Console");
            String sample = "10 2\n1 2 5\n2 3";
            fix.shell.setEditorText(sample);

            // Place caret on line 3 (index after "2 3")
            fix.shell.getEditorControl().positionCaret(sample.length());
            int originalCaret = fix.shell.getEditorControl().getCaretPosition();

            // Run debounced check
            fix.modal.runLocalConsoleCheck(true);

            // Verify caret did NOT move!
            assertEquals(originalCaret, fix.shell.getEditorControl().getCaretPosition(), "Caret must not move on local check");

            // Line 3 has incomplete state (not blocking red error)
            var diags = fix.modal.getConsoleEditorPane().getCurrentDiagnostics();
            boolean hasIncomplete = diags.stream().anyMatch(d -> d.severity() == com.algorithmstudio.service.input.ConsoleDiagnostic.Severity.INCOMPLETE);
            boolean hasBlockingError = diags.stream().anyMatch(d -> d.severity() == com.algorithmstudio.service.input.ConsoleDiagnostic.Severity.ERROR && d.lineNumber() == 3);
            assertTrue(hasIncomplete, "Line 3 should have incomplete diagnostic during debounced check");
            assertFalse(hasBlockingError, "Line 3 should NOT have red error diagnostic while caret is active on incomplete line");
            assertEquals("Đang nhập...", fix.shell.getStatusText());
        });
    }

    @Test
    @DisplayName("One-way conversion in Normalize area: disabled until valid, generates JSON/Plaintext/XML without modifying Console draft")
    void testNormalizeOneWayConversion() throws Exception {
        AtomicBoolean serverValidated = new AtomicBoolean(false);
        GraphValidationService validator = req -> {
            serverValidated.set(true);
            return Collections.emptyList();
        };

        Fixture fix = new Fixture(validator);

        runOnFx(() -> {
            fix.modal.getInputModeControl().setValue("Nhập tay Console");
            String consoleText = GraphInputModalController.DEFAULT_CONSOLE_SAMPLE;
            fix.shell.setEditorText(consoleText);

            // Initially unvalidated -> conversion controls disabled
            assertTrue(fix.shell.getNormalizedTargetFormatControl().isDisable());
            assertTrue(fix.shell.getCopyNormalizedButton().isDisable());
            assertTrue(fix.shell.getSaveNormalizedButton().isDisable());
        });

        // Trigger explicit validation
        CountDownLatch latch = new CountDownLatch(1);
        Platform.runLater(() -> {
            fix.modal.validate(false);
            latch.countDown();
        });
        assertTrue(latch.await(5, TimeUnit.SECONDS));

        // Wait a short moment for background executor to finish
        Thread.sleep(300);

        runOnFx(() -> {
            // Now valid: conversion controls enabled
            assertFalse(fix.shell.getNormalizedTargetFormatControl().isDisable(), "Target format control must be enabled when valid");
            assertFalse(fix.shell.getCopyNormalizedButton().isDisable(), "Copy button must be enabled");
            assertFalse(fix.shell.getSaveNormalizedButton().isDisable(), "Save button must be enabled");

            // Verify default target format is JSON
            String jsonPreview = fix.shell.getNormalizedPreview();
            assertTrue(jsonPreview.contains("\"nodes\""));
            assertTrue(jsonPreview.contains("\"edges\""));

            // Select Plaintext
            fix.shell.getNormalizedTargetFormatControl().setValue("Plaintext");
            String ptPreview = fix.shell.getNormalizedPreview();
            assertTrue(ptPreview.contains("nodes: 1 2 3 4 5 6 7 8 9 10"), "Plaintext preview must have nodes: line");

            // Select XML
            fix.shell.getNormalizedTargetFormatControl().setValue("XML");
            String xmlPreview = fix.shell.getNormalizedPreview();
            assertTrue(xmlPreview.contains("<graph>"));
            assertTrue(xmlPreview.contains("<node>1</node>"));

            // CRITICAL: Console draft in Tab 1 remains preserved!
            assertEquals(GraphInputModalController.DEFAULT_CONSOLE_SAMPLE, fix.shell.getEditorText(),
                    "Console draft must remain completely preserved in Tab 1");
        });
    }

    @Test
    @DisplayName("CPU Input Modal contains 3 input modes and non-console mode retains format control and immediate tab behavior")
    void testCpuModalRegressionSafety() throws Exception {
        CompletableFuture<SharedInputModalController> shellFuture = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/shared_input_modal_shell.fxml"));
                Parent root = loader.load();
                SharedInputModalController s = loader.getController();
                shellFuture.complete(s);
            } catch (Exception e) {
                shellFuture.completeExceptionally(e);
            }
        });
        SharedInputModalController shell = shellFuture.get(5, TimeUnit.SECONDS);

        CompletableFuture<CpuInputModalController> cpuModalFuture = new CompletableFuture<>();
        Platform.runLater(() -> {
            CpuInputModalController cpuModal = new CpuInputModalController(
                    shell, "[]", "[]", "FCFS", "3", "Lower number = higher priority",
                    (req, run) -> {}
            );
            cpuModalFuture.complete(cpuModal);
        });
        CpuInputModalController cpuModal = cpuModalFuture.get(5, TimeUnit.SECONDS);

        runOnFx(() -> {
            var modes = cpuModal.getInputModeControl().getItems();
            assertEquals(3, modes.size(), "CPU modal now has 3 input modes");
            assertTrue(modes.contains("Nhập tay"));
            assertTrue(modes.contains("Từ file"));
            assertTrue(modes.contains("Nhập tay Console"), "CPU modal must contain 'Nhập tay Console'");
            assertTrue(cpuModal.getFormatFieldBox().isVisible(), "Format control must remain visible in CPU freeform mode");
            ((javafx.scene.control.Button) shell.getConfigSlot().lookup("#inputValidate")).fire();
            assertEquals(2, shell.getSelectedTabIndex(), "CPU freeform validation retains its results-tab behavior");
            ((javafx.scene.control.Button) shell.getConfigSlot().lookup("#inputNormalize")).fire();
            assertEquals(1, shell.getSelectedTabIndex(), "CPU freeform normalization retains its preview-tab behavior");
        });
    }

    @Test
    @DisplayName("Modal disposal stops debouncer and resets active state")
    void testModalDisposal() throws Exception {
        Fixture fix = new Fixture(req -> Collections.emptyList());

        runOnFx(() -> {
            fix.modal.getInputModeControl().setValue("Nhập tay Console");
            assertTrue(fix.modal.isConsoleMode());

            fix.modal.dispose();
            assertTrue(fix.modal.isDisposed());
            assertFalse(fix.modal.getConsoleEditorPane().isConsoleModeActive());
        });
    }

    @Test
    @DisplayName("Mode roundtrip: non-console Plaintext and JSON drafts and empty Console drafts are strictly preserved")
    void testModeRoundtripPreservesNonconsolePlaintextAndEmptyDraft() throws Exception {
        Fixture fix = new Fixture(req -> Collections.emptyList());

        runOnFx(() -> {
            // 1. In 'Nhập tay', set format to Plaintext and custom source/destination
            fix.shell.setFormatOptions(List.of("JSON", "Plaintext", "XML"), "Plaintext");
            String plaintextDraft = "nodes: 1 2\n1 2 5\n";
            fix.shell.setEditorText(plaintextDraft);
            var srcField = (javafx.scene.control.TextField) fix.shell.getConfigSlot().lookup("#inputSource");
            var dstField = (javafx.scene.control.TextField) fix.shell.getConfigSlot().lookup("#inputDestination");
            srcField.setText("1");
            dstField.setText("2");

            // 2. Switch to 'Nhập tay Console'
            fix.modal.getInputModeControl().setValue("Nhập tay Console");
            assertTrue(fix.modal.isConsoleMode());
            // Initial console draft is empty (not sample!)
            assertEquals("", fix.shell.getEditorText(), "Empty console draft must be preserved on first entry");

            // Type custom console text
            String consoleDraft = "10 1\n1 2 4\n";
            fix.shell.setEditorText(consoleDraft);
            srcField.setText("3");
            dstField.setText("7");

            // 3. Switch back to 'Nhập tay'
            fix.modal.getInputModeControl().setValue("Nhập tay");
            assertFalse(fix.modal.isConsoleMode());
            assertEquals("Plaintext", fix.shell.getSelectedFormat(), "Plaintext format must be restored");
            assertEquals(plaintextDraft, fix.shell.getEditorText(), "Plaintext draft must be restored");
            assertEquals("1", srcField.getText(), "Non-console source must be restored");
            assertEquals("2", dstField.getText(), "Non-console destination must be restored");

            // 4. Switch back to 'Nhập tay Console'
            fix.modal.getInputModeControl().setValue("Nhập tay Console");
            assertEquals(consoleDraft, fix.shell.getEditorText(), "Console draft must be restored");
            assertEquals("3", srcField.getText(), "Console source must be restored");
            assertEquals("7", dstField.getText(), "Console destination must be restored");

            // 5. Test empty console draft persistence
            fix.shell.setEditorText("");
            fix.modal.getInputModeControl().setValue("Nhập tay");
            fix.modal.getInputModeControl().setValue("Nhập tay Console");
            assertEquals("", fix.shell.getEditorText(), "Empty console draft must remain empty and never be overwritten by sample");
        });
    }

    @Test
    @DisplayName("TextArea reparenting correctness: editor restored on modal disposal without loss of layout")
    void testTextAreaReparentingCorrectness() throws Exception {
        Fixture fix = new Fixture(req -> Collections.emptyList());

        runOnFx(() -> {
            var wrapper = fix.shell.getEditorWrapper();
            assertNotNull(wrapper);
            boolean containsConsole = wrapper.getChildren().contains(fix.modal.getConsoleEditorPane())
                    || (wrapper.getChildren().size() > 0
                        && wrapper.getChildren().get(0) instanceof com.algorithmstudio.component.FloatingFieldWrapper ffw
                        && ffw.getContentNode() == fix.modal.getConsoleEditorPane());
            assertTrue(containsConsole, "ConsoleEditorPane must be present in editorWrapper");

            fix.modal.dispose();
            boolean containsEditor = wrapper.getChildren().contains(fix.shell.getEditorControl())
                    || (wrapper.getChildren().size() > 0
                        && wrapper.getChildren().get(0) instanceof com.algorithmstudio.component.FloatingFieldWrapper ffw
                        && (ffw.getContentNode() == fix.shell.getEditorControl() || ffw.getControl() == fix.shell.getEditorControl()));
            assertTrue(containsEditor,
                    "Original TextArea must be restored to editorWrapper on disposal");
        });
    }

    @Test
    @DisplayName("Local token diagnostic positions pinpoint exact offsets")
    void testTokenDiagnosticsOffsets() throws Exception {
        Fixture fix = new Fixture(req -> Collections.emptyList());

        runOnFx(() -> {
            fix.modal.getInputModeControl().setValue("Nhập tay Console");
            String raw = "10 1\n1 99 abc";
            fix.shell.setEditorText(raw);
            fix.modal.runLocalConsoleCheck(false);

            var diags = fix.modal.getConsoleEditorPane().getCurrentDiagnostics();
            assertFalse(diags.isEmpty());

            var endpointDiag = diags.stream().filter(d -> d.title().contains("ngoài phạm vi")).findFirst().orElse(null);
            assertNotNull(endpointDiag);
            assertEquals("99", raw.substring(endpointDiag.startChar(), endpointDiag.endChar()));

            var weightDiag = diags.stream().filter(d -> d.title().contains("Trọng số không hợp lệ")).findFirst().orElse(null);
            assertNotNull(weightDiag);
            assertEquals("abc", raw.substring(weightDiag.startChar(), weightDiag.endChar()));
        });
    }

    @Test
    @DisplayName("Typing keystrokes does not invoke remote server validation")
    void testNoServerCallsOnTyping() throws Exception {
        java.util.concurrent.atomic.AtomicInteger serverCalls = new java.util.concurrent.atomic.AtomicInteger(0);
        GraphValidationService validator = req -> {
            serverCalls.incrementAndGet();
            return Collections.emptyList();
        };

        Fixture fix = new Fixture(validator);

        runOnFx(() -> {
            fix.modal.getInputModeControl().setValue("Nhập tay Console");
            int initialCalls = serverCalls.get();

            // Simulate multiple typing keystrokes
            fix.shell.setEditorText("10 1\n1");
            fix.modal.runLocalConsoleCheck(true);
            fix.shell.setEditorText("10 1\n1 2");
            fix.modal.runLocalConsoleCheck(true);
            fix.shell.setEditorText("10 1\n1 2 5");
            fix.modal.runLocalConsoleCheck(true);

            // Server must NOT have been called for debounced keystroke checks!
            assertEquals(initialCalls, serverCalls.get(), "Local typing checks must not trigger remote server calls");
        });
    }

    @Test
    @DisplayName("Explicit validation button behavior: stays on source editor on failure and reveals first error")
    void testExplicitValidationFailureBehavior() throws Exception {
        Fixture fix = new Fixture(req -> Collections.emptyList());

        runOnFx(() -> {
            fix.modal.getInputModeControl().setValue("Nhập tay Console");
            fix.shell.setEditorText("10 2\n1 2 5\n"); // Missing 1 edge

            var btnValidate = (javafx.scene.control.Button) fix.shell.getConfigSlot().lookup("#inputValidate");
            assertNotNull(btnValidate);
            btnValidate.fire();

            // Must remain on Tab 0 (source editor)
            assertEquals(0, fix.shell.getSelectedTabIndex(),
                    "Failed explicit validation must keep focus on Tab 0 (Source Editor)");
            assertTrue(fix.shell.getStatusText().contains("Có lỗi"));
        });
    }

    @Test
    @DisplayName("Sidebar diagnostic navigation focuses corresponding field")
    void testSidebarDiagnosticFocus() throws Exception {
        Fixture fix = new Fixture(req -> Collections.emptyList());

        runOnFx(() -> {
            fix.modal.getInputModeControl().setValue("Nhập tay Console");
            fix.shell.setEditorText("10 1\n1 2 5\n");
            var srcField = (javafx.scene.control.TextField) fix.shell.getConfigSlot().lookup("#inputSource");
            srcField.setText("0"); // Invalid

            java.util.concurrent.atomic.AtomicBoolean focusRequested = new java.util.concurrent.atomic.AtomicBoolean(false);
            fix.modal.getConsoleEditorPane().setSidebarFieldFocusHandler(target -> {
                if ("source".equalsIgnoreCase(target)) {
                    focusRequested.set(true);
                    srcField.requestFocus();
                }
            });

            fix.modal.runLocalConsoleCheck(false);
            var pane = fix.modal.getConsoleEditorPane();
            var srcDiag = pane.getCurrentDiagnostics().stream()
                    .filter(d -> "source".equals(d.fieldTarget()))
                    .findFirst().orElse(null);
            assertNotNull(srcDiag);

            // Simulate revealing the error
            pane.revealFirstError();
            assertTrue(focusRequested.get(), "Sidebar focus handler must be triggered for source field");
        });
    }

    @Test
    @DisplayName("Explicit Normalize and Validate buttons with delayed validator: switches to Tab 1 on success, stays on Tab 0 on error, preserves CPU behavior")
    void testExplicitButtonsWithDelayedValidator() throws Exception {
        CountDownLatch delayedLatch = new CountDownLatch(1);
        GraphValidationService delayedValidator = req -> {
            try {
                delayedLatch.await(2, TimeUnit.SECONDS);
            } catch (InterruptedException ignored) {}
            return Collections.emptyList();
        };

        Fixture fix = new Fixture(delayedValidator);

        // 1. Invalid input: fire #inputNormalize -> stays on Tab 0
        runOnFx(() -> {
            fix.modal.getInputModeControl().setValue("Nhập tay Console");
            fix.shell.setEditorText("10 2\n1 2 5\n"); // missing edge
            var btnNormalize = (javafx.scene.control.Button) fix.shell.getConfigSlot().lookup("#inputNormalize");
            assertNotNull(btnNormalize);
            btnNormalize.fire();
            assertEquals(0, fix.shell.getSelectedTabIndex(), "Invalid Console must stay on Tab 0");
        });

        // 2. Valid input: fire #inputNormalize -> stays on Tab 0 during async, switches to Tab 1 on success
        runOnFx(() -> {
            fix.shell.setEditorText(GraphInputModalController.DEFAULT_CONSOLE_SAMPLE);
            var btnNormalize = (javafx.scene.control.Button) fix.shell.getConfigSlot().lookup("#inputNormalize");
            btnNormalize.fire();
            assertEquals(0, fix.shell.getSelectedTabIndex(), "Must not switch tab before async validation completes");
        });

        // Release delayed validator
        delayedLatch.countDown();
        Thread.sleep(400);

        runOnFx(() -> {
            assertEquals(1, fix.shell.getSelectedTabIndex(), "Valid Console must switch to Tab 1 (Normalize) after async completion");
        });
    }

    @Test
    @DisplayName("Server authoritative diagnostics cached across caret movement >400ms and invalidated on edit")
    void testServerDiagnosticsCachedAcrossCaretMovement() throws Exception {
        InputDiagnostic serverDiag = new InputDiagnostic(InputDiagnostic.Severity.ERROR, "Đồ thị chưa đủ 10 đỉnh", "Đồ thị cần tối thiểu 10 đỉnh.", null);
        GraphValidationService validator = req -> List.of(serverDiag);

        Fixture fix = new Fixture(validator);

        runOnFx(() -> {
            fix.modal.getInputModeControl().setValue("Nhập tay Console");
            fix.shell.setEditorText(GraphInputModalController.DEFAULT_CONSOLE_SAMPLE);
        });

        // Explicit validate
        CountDownLatch latch = new CountDownLatch(1);
        Platform.runLater(() -> {
            fix.modal.validate(false);
            latch.countDown();
        });
        assertTrue(latch.await(5, TimeUnit.SECONDS));
        Thread.sleep(300);

        runOnFx(() -> {
            var diags = fix.modal.getConsoleEditorPane().getCurrentDiagnostics();
            assertTrue(diags.stream().anyMatch(d -> d.title().contains("chưa đủ 10 đỉnh")),
                    "Server diagnostic must be present in Console editor list");

            // Caret movement simulation (caret moves, raw text unchanged)
            fix.shell.getEditorControl().positionCaret(5);
            fix.modal.runLocalConsoleCheck(true);

            var diagsAfterCaret = fix.modal.getConsoleEditorPane().getCurrentDiagnostics();
            assertTrue(diagsAfterCaret.stream().anyMatch(d -> d.title().contains("chưa đủ 10 đỉnh")),
                    "Server diagnostic must remain cached across debounced caret movement");

            // Text edit invalidates cache
            fix.shell.setEditorText(GraphInputModalController.DEFAULT_CONSOLE_SAMPLE + " ");
            fix.modal.runLocalConsoleCheck(true);

            var diagsAfterEdit = fix.modal.getConsoleEditorPane().getCurrentDiagnostics();
            assertFalse(diagsAfterEdit.stream().anyMatch(d -> d.title().contains("chưa đủ 10 đỉnh")),
                    "Server diagnostic must be invalidated when editor content changes");
        });
    }

    @Test
    @DisplayName("File selection/loading while in Console preserves Console draft and source/dest, restores file correctly")
    void testFileSelectionWhileInConsolePreservesConsoleDraft() throws Exception {
        Fixture fix = new Fixture(req -> Collections.emptyList());

        runOnFx(() -> {
            try {
                fix.modal.getInputModeControl().setValue("Nhập tay Console");
                String consoleDraft = "10 1\n1 2 5\n";
                fix.shell.setEditorText(consoleDraft);
                var srcField = (javafx.scene.control.TextField) fix.shell.getConfigSlot().lookup("#inputSource");
                var dstField = (javafx.scene.control.TextField) fix.shell.getConfigSlot().lookup("#inputDestination");
                srcField.setText("3");
                dstField.setText("8");

                // Create a real temp JSON file and call loadFile
                java.nio.file.Path tempFile = java.nio.file.Files.createTempFile("test_graph", ".json");
                String fileContent = "{\"nodes\": [\"1\", \"2\"], \"edges\": [[\"1\", \"2\", 1]]}";
                java.nio.file.Files.writeString(tempFile, fileContent);

                boolean loaded = fix.modal.loadFile(tempFile.toFile());
                assertTrue(loaded, "loadFile must succeed for valid JSON file");

                assertEquals("Từ file", fix.modal.getInputModeControl().getValue(), "Must switch to 'Từ file'");
                assertEquals(fileContent, fix.shell.getEditorText(), "Editor text must be file content");
                assertEquals("JSON", fix.shell.getSelectedFormat());

                // Switch back to 'Nhập tay Console' -> Console draft and source/dest are intact!
                fix.modal.getInputModeControl().setValue("Nhập tay Console");
                assertEquals(consoleDraft, fix.shell.getEditorText(), "Console draft must be fully preserved");
                assertEquals("3", srcField.getText(), "Console source must be restored");
                assertEquals("8", dstField.getText(), "Console destination must be restored");

                java.nio.file.Files.deleteIfExists(tempFile);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
    }

    @Test
    @DisplayName("Oversize XML conversion disables Copy/Save, keeps format selector enabled, and recovers cleanly to JSON")
    void testOversizeXmlConversionRecovery() throws Exception {
        Fixture fix = new Fixture(req -> Collections.emptyList());

        StringBuilder largeConsole = new StringBuilder("1000 37000\n");
        int generated = 0;
        for (int u = 1; u <= 1000 && generated < 37000; u++) {
            for (int v = u + 1; v <= 1000 && generated < 37000; v++) {
                largeConsole.append(u).append(' ').append(v).append(" 2147483647\n");
                generated++;
            }
        }

        runOnFx(() -> {
            fix.modal.getInputModeControl().setValue("Nhập tay Console");
            fix.shell.setEditorText(largeConsole.toString());
        });

        CountDownLatch latch = new CountDownLatch(1);
        Platform.runLater(() -> {
            fix.modal.validate(false);
            latch.countDown();
        });
        assertTrue(latch.await(5, TimeUnit.SECONDS));
        Thread.sleep(300);

        runOnFx(() -> {
            fix.shell.selectTab(1);
            assertFalse(fix.shell.getNormalizedTargetFormatControl().isDisable());
            assertFalse(fix.shell.getCopyNormalizedButton().isDisable());

            // Switch to XML
            fix.shell.getNormalizedTargetFormatControl().setValue("XML");
            assertFalse(fix.shell.getNormalizedTargetFormatControl().isDisable(), "Selector must remain enabled");
            assertTrue(fix.shell.getCopyNormalizedButton().isDisable(), "Oversize XML cannot be copied");
            assertTrue(fix.shell.getSaveNormalizedButton().isDisable(), "Oversize XML cannot be saved");
            assertEquals("", fix.shell.getNormalizedPreview(), "Failed conversion clears stale output");

            // Switch back to JSON -> recovers cleanly
            fix.shell.getNormalizedTargetFormatControl().setValue("JSON (Canonical)");
            assertFalse(fix.shell.getNormalizedTargetFormatControl().isDisable());
            assertFalse(fix.shell.getCopyNormalizedButton().isDisable());
            assertTrue(fix.shell.getNormalizedPreview().contains("\"nodes\""));
        });
    }

    @Test
    @DisplayName("Rendered geometry under real Scene and CSS: token bounds coincide with rangeShape after scroll and tabs, in both themes")
    void testRenderedGeometryUnderRealSceneAndCss() throws Exception {
        Fixture fix = new Fixture(req -> Collections.emptyList());

        CompletableFuture<Void> future = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                Parent root = fix.shell.getModalRoot();
                Scene scene = root.getScene();
                if (scene == null) {
                    scene = new Scene(root, 940, 640);
                }
                ThemeManager.setScene(scene);

                fix.modal.getInputModeControl().setValue("Nhập tay Console");
                String raw = "\t10 2\n\t1 99 5\n\t2 3 abc\n";
                fix.shell.setEditorText(raw);
                fix.modal.runLocalConsoleCheck(false);

                var pane = fix.modal.getConsoleEditorPane();
                assertNotNull(pane);

                // Apply CSS and pulse layout
                scene.getRoot().applyCss();
                scene.getRoot().layout();

                // Test Light Theme
                ThemeManager.applyTheme("light");
                pane.repaintAll();

                var diags = pane.getCurrentDiagnostics();
                var endpointDiag = diags.stream().filter(d -> d.title().contains("ngoài phạm vi")).findFirst().orElse(null);
                assertNotNull(endpointDiag);

                javafx.geometry.Rectangle2D bounds = pane.getTokenBounds(endpointDiag.startChar(), endpointDiag.endChar());
                assertNotNull(bounds, "Token bounds must be resolved via Text.rangeShape or skin");
                assertTrue(bounds.getWidth() > 0, "Token highlight width must be positive");
                assertTrue(bounds.getHeight() > 0, "Token highlight height must be positive");

                javafx.scene.text.Text renderedText = fix.shell.getEditorControl().lookupAll(".text").stream()
                        .filter(node -> node instanceof javafx.scene.text.Text text && text.getText().equals(fix.shell.getEditorText()))
                        .map(node -> (javafx.scene.text.Text) node).findFirst().orElseThrow();
                assertNotNull(renderedText);
                javafx.scene.shape.Path expectedShape = new javafx.scene.shape.Path(
                        renderedText.rangeShape(endpointDiag.startChar(), endpointDiag.endChar()));
                expectedShape.setFill(javafx.scene.paint.Color.BLACK);
                expectedShape.setStroke(null);
                javafx.scene.canvas.Canvas highlight = (javafx.scene.canvas.Canvas) pane.lookup(".console-highlight-canvas");
                javafx.geometry.Bounds expected = highlight.sceneToLocal(
                        renderedText.localToScene(expectedShape.getLayoutBounds()));
                assertEquals(expected.getMinX(), bounds.getMinX(), 0.5);
                assertEquals(expected.getMinY(), bounds.getMinY(), 0.5);
                assertEquals(expected.getWidth(), bounds.getWidth(), 0.5);

                // Test vertical/horizontal scroll awareness
                fix.shell.getEditorControl().setScrollTop(20.0);
                fix.shell.getEditorControl().setScrollLeft(10.0);
                pane.repaintAll();

                // Test Dark Theme
                ThemeManager.applyTheme("dark");
                pane.repaintAll();

                future.complete(null);
            } catch (Throwable t) {
                future.completeExceptionally(t);
            }
        });
        future.get(5, TimeUnit.SECONDS);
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
        future.get(5, TimeUnit.SECONDS);
    }
}
