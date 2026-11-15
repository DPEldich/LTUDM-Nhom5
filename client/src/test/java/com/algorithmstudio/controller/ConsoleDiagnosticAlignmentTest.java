package com.algorithmstudio.controller;

import com.algorithmstudio.component.ConsoleEditorPane;
import com.algorithmstudio.util.AppState;
import com.algorithmstudio.util.ThemeManager;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.geometry.BoundingBox;
import javafx.geometry.Bounds;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.scene.text.Text;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import java.io.File;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

class ConsoleDiagnosticAlignmentTest {
    private Scene scene;
    private Stage stage;
    private SharedInputModalController shell;
    private ConsoleEditorPane pane;
    private Runnable check, dispose;

    @Test void diagnosticsTrackActualTextRowsInBothConsoleEditors() throws Exception {
        try { Platform.startup(() -> {}); } catch (IllegalStateException alreadyStarted) {}
        Platform.setImplicitExit(false);
        String previousTheme = AppState.getInstance().getCurrentTheme();
        try {
            for (boolean cpu : List.of(false, true)) {
                fx(() -> open(cpu));
                try {
                    for (String theme : List.of("light", "dark")) {
                        fx(() -> {
                            AppState.getInstance().setCurrentTheme(theme);
                            ThemeManager.applyThemeToSurface(scene.getRoot(), theme);
                        });
                        String raw = cpu ? "p1 1 3 4\np2 -1 0 0" : "10 2\n1 2 3\n1 2 3";
                        for (String prefix : List.of("", "\n", "\n# comment\n\n", "\r\n# comment\r\n\r\n", "# comment\n".repeat(40))) {
                            fx(() -> {
                                shell.setEditorText(prefix + raw + "\n");
                                check.run();
                                shell.getEditorControl().positionCaret(shell.getEditorText().length());
                            });
                            if (prefix.length() > 100) afterLayout(() -> shell.getEditorControl().setScrollTop(10000));
                            afterLayout(() -> assertAligned(cpu, theme, prefix.isEmpty()));
                        }
                    }
                } finally { fx(() -> { dispose.run(); stage.close(); }); }
            }
        } finally { fx(() -> AppState.getInstance().setCurrentTheme(previousTheme)); }
    }

    private void open(boolean cpu) throws Exception {
        FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/shared_input_modal_shell.fxml"));
        scene = new Scene(loader.load(), 1100, 760);
        shell = loader.getController();
        if (cpu) {
            CpuInputModalController modal = new CpuInputModalController(shell, "[]", "[]", "RR", "3",
                    "Lower number = higher priority", "2", "4", "8", "20", request -> List.of(), (request, run) -> {});
            modal.getInputModeControl().setValue("Nhập tay Console");
            pane = modal.getConsoleEditorPane();
            check = () -> modal.runLocalConsoleCheck(false);
            dispose = modal::dispose;
        } else {
            GraphInputModalController modal = new GraphInputModalController(shell, "{}", "{}", "Dijkstra",
                    "Undirected", "1", "10", request -> List.of(), (request, run) -> {});
            modal.getInputModeControl().setValue("Nhập tay Console");
            pane = modal.getConsoleEditorPane();
            check = () -> modal.runLocalConsoleCheck(false);
            dispose = modal::dispose;
        }
        stage = new Stage();
        stage.setScene(scene);
        stage.show();
    }

    private void assertAligned(boolean cpu, String theme, boolean capture) throws Exception {
        var diagnostic = pane.getCurrentDiagnostics().stream()
                .filter(d -> cpu ? d.title().contains("Arrival") : d.relatedLineNumber() > 0).findFirst().orElseThrow();
        String text = shell.getEditorText();
        assertEquals(cpu ? "-1" : "1 2", text.substring(diagnostic.startChar(), diagnostic.endChar()));
        List<Integer> starts = new ArrayList<>(List.of(0));
        for (int i = 0; i < text.length(); i++) if (text.charAt(i) == '\n') starts.add(i + 1);
        assertEquals(text.substring(0, diagnostic.startChar()).chars().filter(c -> c == '\n').count() + 1,
                diagnostic.lineNumber(), "Messages count blank and comment lines");
        Text visibleText = shell.getEditorControl().lookupAll(".text").stream()
                .filter(node -> node instanceof Text rendered && rendered.isVisible() && rendered.getText().equals(text))
                .map(node -> (Text) node).findFirst().orElseThrow();
        double lineHeight = visibleText.getLayoutBounds().getHeight() / starts.size();
        Bounds sceneRow = visibleText.localToScene(new BoundingBox(0, (diagnostic.lineNumber() - 1) * lineHeight, 1, lineHeight));
        Bounds expected = pane.getHighlightCanvas().sceneToLocal(sceneRow);
        var actual = pane.getTokenBounds(diagnostic.startChar(), diagnostic.endChar());
        assertEquals(expected.getMinY(), actual.getMinY(), 1, "Highlight geometry matches visible text");
        Bounds gutterRow = pane.getGutterCanvas().sceneToLocal(sceneRow);
        var line = pane.getLineBounds(diagnostic.lineNumber(), starts, text);
        assertEquals(gutterRow.getMinY() + lineHeight / 2, line.getMinY() + line.getHeight() / 2, 1);
        for (int row = 1; row <= starts.size(); row++) {
            var rowBounds = pane.getLineBounds(row, starts, text);
            var expectedRow = pane.getGutterCanvas().sceneToLocal(visibleText.localToScene(
                    new BoundingBox(0, (row - 1) * lineHeight, 1, lineHeight)));
            assertEquals(expectedRow.getMinY() + lineHeight / 2, rowBounds.getMinY() + rowBounds.getHeight() / 2, 1,
                    "Every gutter number includes blank and trailing rows");
        }
        assertEquals(gutterRow.getMinY() + lineHeight / 2,
                redCenterY(pane.getGutterCanvas().snapshot(null, null), 12), 1.5,
                "Painted marker follows the actual row after layout and scrolling");
        int underlineX = (int) Math.floor(actual.getMinX() + actual.getWidth() / 2);
        assertEquals(expected.getMaxY() - 1,
                redCenterY(pane.getHighlightCanvas().snapshot(null, null), underlineX), 1.5,
                "Painted underline is beneath the actual error token");
        if (capture) {
            File directory = new File("target/console-alignment");
            assertTrue(directory.exists() || directory.mkdirs());
            javax.imageio.ImageIO.write(javafx.embed.swing.SwingFXUtils.fromFXImage(scene.snapshot(null), null),
                    "png", new File(directory, (cpu ? "cpu-" : "graph-") + theme + ".png"));
        }
    }

    private static double redCenterY(Image image, int x) {
        double total = 0;
        int count = 0;
        for (int y = 0; y < image.getHeight(); y++) {
            var color = image.getPixelReader().getColor(x, y);
            if (color.getRed() > 0.7 && color.getGreen() < 0.5 && color.getBlue() < 0.5 && color.getOpacity() > 0.6) {
                total += y; count++;
            }
        }
        assertTrue(count > 0, "An error mark must be painted");
        return total / count;
    }

    private void afterLayout(FxAction action) throws Exception {
        CompletableFuture<Void> done = new CompletableFuture<>();
        fx(() -> {
            Runnable[] listener = new Runnable[1];
            listener[0] = () -> { scene.removePostLayoutPulseListener(listener[0]); complete(done, action); };
            scene.addPostLayoutPulseListener(listener[0]);
            Platform.requestNextPulse();
        });
        done.get(10, TimeUnit.SECONDS);
    }

    private static void fx(FxAction action) throws Exception {
        CompletableFuture<Void> done = new CompletableFuture<>();
        Platform.runLater(() -> complete(done, action));
        done.get(10, TimeUnit.SECONDS);
    }
    private static void complete(CompletableFuture<Void> done, FxAction action) {
        try { action.run(); done.complete(null); }
        catch (Throwable error) { done.completeExceptionally(error); }
    }
    @FunctionalInterface private interface FxAction { void run() throws Exception; }
}
