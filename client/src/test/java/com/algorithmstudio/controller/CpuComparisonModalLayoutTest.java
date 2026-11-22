package com.algorithmstudio.controller;

import com.algorithmstudio.model.CpuComparisonResult;
import com.algorithmstudio.service.cpu.CpuComparisonException;
import com.algorithmstudio.service.cpu.CpuComparisonSnapshot;
import com.algorithmstudio.service.cpu.DefaultCpuComparisonService;
import com.algorithmstudio.util.ThemeManager;
import javafx.application.Platform;
import javafx.embed.swing.SwingFXUtils;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class CpuComparisonModalLayoutTest {
    private static final CpuComparisonSnapshot SNAPSHOT = CpuComparisonSnapshot.captureFromCanonicalJson("""
            [{"name":"P1","arrival":0,"burst":5,"priority":2},
             {"name":"P2","arrival":1,"burst":3,"priority":1},
             {"name":"P3","arrival":2,"burst":6,"priority":4},
             {"name":"P4","arrival":3,"burst":2,"priority":3}]
            """);

    @BeforeAll
    static void startFx() {
        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException ignored) {}
        Platform.setImplicitExit(false);
    }

    private static void onFx(Runnable action) throws Exception {
        CompletableFuture<Void> finished = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                action.run();
                finished.complete(null);
            } catch (Throwable failure) {
                finished.completeExceptionally(failure);
            }
        });
        finished.get(20, TimeUnit.SECONDS);
    }

    private static void layout(StackPane root) {
        for (int i = 0; i < 5; i++) {
            root.applyCss();
            root.layout();
        }
    }

    @Test
    void modalSizeIsStableAcrossLoadingReadyErrorAndHover() throws Exception {
        CpuComparisonResult result = new DefaultCpuComparisonService().compare(SNAPSHOT);
        onFx(() -> {
            try {
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/cpu_comparison_modal.fxml"));
                Region modal = loader.load();
                CpuComparisonModalController controller = loader.getController();
                StackPane root = new StackPane(modal);
                Scene scene = new Scene(root, 1379, 876);
                root.resize(1379, 876);
                ThemeManager.setScene(scene);
                ThemeManager.applyTheme("dark");
                controller.updateModalDimensions(1379, 876);
                layout(root);
                Bounds loading = modal.getLayoutBounds();
                assertEquals(780, loading.getHeight(), 0.5, "Loading must reserve the full comparison frame");

                controller.setReadyState(SNAPSHOT, result);
                layout(root);
                assertEquals(loading.getWidth(), modal.getWidth(), 0.5);
                assertEquals(loading.getHeight(), modal.getHeight(), 0.5);
                assertEquals(6, controller.getTableComparison().getItems().size());
                assertFalse(controller.getReadyScrollPane().prefViewportHeightProperty().isBound(),
                        "Viewport height must be independent of the content height");
                ScrollPane scroll = controller.getReadyScrollPane();
                Node viewport = scroll.lookup(".viewport");
                Bounds visible = viewport.localToScene(viewport.getLayoutBounds());
                Bounds table = controller.getTableComparison().localToScene(controller.getTableComparison().getLayoutBounds());
                assertTrue(table.getMaxY() <= visible.getMaxY() + 1, "Desktop frame must show all six ranked rows");
                var hover = javafx.css.PseudoClass.getPseudoClass("hover");
                for (int i = 0; i < 8; i++) {
                    controller.getCardAvgWait().pseudoClassStateChanged(hover, i % 2 == 0);
                    layout(root);
                    assertEquals(loading.getHeight(), modal.getHeight(), 0.5);
                }
                save(root, "desktop-dark");
                ThemeManager.applyTheme("light");
                layout(root);
                save(root, "desktop-light");
                controller.setErrorState(new CpuComparisonException("Test error", "quantum"));
                layout(root);
                assertEquals(loading.getHeight(), modal.getHeight(), 0.5);
                assertTrue(controller.getBtnCloseHeader().isVisible());
            } catch (Exception failure) {
                throw new RuntimeException(failure);
            }
        });
    }

    @Test
    void repeatedResizesKeepChartsWithinCardsAndLastRowReachable() throws Exception {
        CpuComparisonResult result = new DefaultCpuComparisonService().compare(SNAPSHOT);
        onFx(() -> {
            try {
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/cpu_comparison_modal.fxml"));
                Region modal = loader.load();
                CpuComparisonModalController controller = loader.getController();
                StackPane root = new StackPane(modal);
                Scene scene = new Scene(root, 1600, 900);
                ThemeManager.setScene(scene);
                ThemeManager.applyTheme("light");
                controller.setReadyState(SNAPSHOT, result);
                for (int width : List.of(1600, 1000, 800, 1379, 1000, 800)) {
                    root.resize(width, 680);
                    controller.updateModalDimensions(width, 680);
                    layout(root);
                    assertTrue(modal.getWidth() <= width * 0.96 + 1);
                    assertTrue(modal.getHeight() <= 680 * 0.92 + 1);
                    for (Node card : modal.lookupAll(".comparison-chart-card")) {
                        Bounds cardBounds = card.localToScene(card.getLayoutBounds());
                        for (Node value : ((Region) card).lookupAll(".chart-row-value")) {
                            Bounds valueBounds = value.localToScene(value.getLayoutBounds());
                            assertTrue(valueBounds.getMinX() >= cardBounds.getMinX());
                            assertTrue(valueBounds.getMaxX() <= cardBounds.getMaxX() + 1,
                                    "Values must stay inside chart after resize to " + width);
                        }
                    }
                    ScrollPane scroll = controller.getReadyScrollPane();
                    scroll.setVvalue(scroll.getVmax());
                    layout(root);
                    Node viewport = scroll.lookup(".viewport");
                    Bounds visible = viewport.localToScene(viewport.getLayoutBounds());
                    Bounds table = controller.getTableComparison().localToScene(controller.getTableComparison().getLayoutBounds());
                    assertTrue(table.getMaxY() <= visible.getMaxY() + 1, "Last ranked row must be reachable");
                    save(root, "compact-" + width);
                }
            } catch (Exception failure) {
                throw new RuntimeException(failure);
            }
        });
    }

    private static void save(StackPane root, String name) throws Exception {
        Path directory = Path.of("target", "cpu-comparison-layout");
        Files.createDirectories(directory);
        ImageIO.write(SwingFXUtils.fromFXImage(root.snapshot(null, null), null), "png", directory.resolve(name + ".png").toFile());
    }
}
