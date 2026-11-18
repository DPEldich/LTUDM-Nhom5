package com.algorithmstudio.controller;

import com.algorithmstudio.util.ThemeManager;
import javafx.application.Platform;
import javafx.embed.swing.SwingFXUtils;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.input.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class SharedInputModalLayoutTest {
    private static final String GRAPH = """
            {"nodes":["A","B","C","D","E","F","G","H","I","J"],
             "edges":[["A","J",1]],"source":"A","destination":"J"}
            """;
    private static final String CPU = """
            [{"name":"P1","arrival":0,"burst":5,"priority":1},
             {"name":"P2","arrival":1,"burst":3,"priority":2},
             {"name":"P3","arrival":2,"burst":4,"priority":1},
             {"name":"P4","arrival":3,"burst":2,"priority":2}]
            """;

    @BeforeAll
    static void startFx() {
        try { Platform.startup(() -> {}); } catch (IllegalStateException alreadyStarted) {}
        Platform.setImplicitExit(false);
    }

    private static void fx(Runnable action) throws Exception {
        CompletableFuture<Void> done = new CompletableFuture<>();
        Platform.runLater(() -> {
            try { action.run(); done.complete(null); }
            catch (Throwable failure) { done.completeExceptionally(failure); }
        });
        done.get(15, TimeUnit.SECONDS);
    }

    @Test
    void sharedNavigationAndFileActionsFitBothDomainsAndThemes() throws Exception {
        for (boolean cpu : List.of(false, true)) {
            for (String theme : List.of("light", "dark")) {
                for (int[] size : List.of(new int[]{1366, 900}, new int[]{1000, 680})) {
                    fx(() -> verifyModal(cpu, theme, size[0], size[1]));
                }
            }
        }
    }

    private void verifyModal(boolean cpu, String theme, int width, int height) {
        InputWorkspaceController<?> domain = null;
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/shared_input_modal_shell.fxml"));
            var modal = (javafx.scene.layout.VBox) loader.load();
            SharedInputModalController shell = loader.getController();
            domain = cpu
                    ? new CpuInputModalController(shell, CPU, CPU, "RR", "3", "Lower number = higher priority",
                            "2", "4", "8", "20", request -> List.of(), (request, run) -> {})
                    : new GraphInputModalController(shell, GRAPH, GRAPH, "Dijkstra", "Undirected", "A", "J",
                            request -> List.of(), (request, run) -> {});
            StackPane backdrop = new StackPane(modal);
            backdrop.getStyleClass().add("theme-" + theme);
            Scene scene = new Scene(backdrop, width, height);
            scene.getStylesheets().setAll(ThemeManager.getThemeStylesheets(theme));
            shell.updateModalDimensions(width, height);
            backdrop.applyCss();
            backdrop.layout();

            assertEquals(0.0, shell.getTabPane().lookup(".tab-header-area").getLayoutBounds().getHeight(), 0.1);
            assertNull(modal.lookup("#lblModalTitle"));
            assertNull(modal.lookup("#lblModalSubtitle"));
            assertNull(modal.lookup(".column-separator"));
            assertNull(modal.lookup(".editor-toolbar"));
            HBox header = (HBox) modal.lookup("#workspaceNavigation");
            HBox actions = (HBox) modal.lookup("#fileActions");
            Node validate = modal.lookup("#inputValidate");
            assertTrue(sceneBounds(actions).getMinY() >= sceneBounds(validate).getMaxY(), "File actions must follow validation");
            assertTrue(sceneBounds(actions).getMaxX() < sceneBounds(shell.getEditorWrapper()).getMinX(), "File actions stay in the left column");
            assertTrue(sceneBounds(shell.getModalStatusLabel()).getMaxX() < sceneBounds(shell.getEditorWrapper()).getMinX());
            assertEquals(0, shell.getSelectedTabIndex());

            for (int index = 0; index < 4; index++) {
                ToggleButton button = (ToggleButton) header.getChildren().get(index);
                button.fire();
                backdrop.applyCss();
                backdrop.layout();
                assertEquals(index, shell.getSelectedTabIndex());
                assertTrue(button.isSelected());
                assertEquals(1, header.getChildren().stream().filter(node -> ((ToggleButton) node).isSelected()).count());
                var stroke = button.getBorder().getStrokes().get(0);
                assertEquals(1.0, stroke.getWidths().getBottom(), 0.01);
                assertTrue(((Color) stroke.getBottomStroke()).getOpacity() > 0);
                assertTrue(sceneBounds(button).getMaxY() <= sceneBounds(modal.lookup(".advanced-modal-body")).getMinY());
                assertTrue(sceneBounds(button).getMaxX() < sceneBounds(modal.lookup("#btnCloseModal")).getMinX());
                javafx.scene.text.Text text = (javafx.scene.text.Text) button.lookup(".text");
                assertEquals(button.getText(), text.getText(), "Navigation labels must not be truncated");
                button.fire();
                assertTrue(button.isSelected(), "Clicking the active item must not clear selection");
                if (index == 0 || index == 2) {
                    Path output = Path.of("target", "input-navigation", (cpu ? "cpu" : "graph") + "-" + theme + "-" + width + "-" + index + ".png");
                    Files.createDirectories(output.getParent());
                    ImageIO.write(SwingFXUtils.fromFXImage(modal.snapshot(null, null), null), "png", output.toFile());
                }
            }
            shell.selectTab(0);
            header.getChildren().get(0).fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.RIGHT, false, false, false, false));
            assertTrue(((ToggleButton) header.getChildren().get(1)).isSelected(), "Domain-driven selection must update the header");
            modal.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.TAB, false, true, false, false));
            assertEquals(2, shell.getSelectedTabIndex(), "Ctrl+Tab must switch content");
            header.getChildren().get(0).fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false));
            assertEquals(0, shell.getSelectedTabIndex());
            AtomicInteger loads = new AtomicInteger();
            shell.setOnLoadFileCallback(loads::incrementAndGet);
            shell.selectTab(3);
            ((Button) modal.lookup("#btnLoadFile")).fire();
            assertEquals(1, loads.get(), "The relocated file button must retain its callback");

            Clipboard clipboard = Clipboard.getSystemClipboard();
            Map<DataFormat, Object> previous = new HashMap<>();
            clipboard.getContentTypes().forEach(type -> previous.put(type, clipboard.getContent(type)));
            try {
                ClipboardContent content = new ClipboardContent();
                content.putString(cpu ? CPU : GRAPH);
                clipboard.setContent(content);
                ((Button) modal.lookup("#btnPasteClipboard")).fire();
                assertEquals(cpu ? CPU : GRAPH, shell.getEditorText());
                assertEquals(0, shell.getSelectedTabIndex(), "Pasting from another view must reveal the source");
            } finally {
                clipboard.setContent(previous);
            }
            shell.resetState();
            assertSame(actions, modal.lookup("#fileActions"), "Reset must preserve the relocated actions");
            assertEquals(0, shell.getSelectedTabIndex());
        } catch (Exception failure) {
            throw new RuntimeException(failure);
        } finally {
            if (domain != null) domain.dispose();
        }
    }

    private static Bounds sceneBounds(Node node) {
        return node.localToScene(node.getLayoutBounds());
    }
}
