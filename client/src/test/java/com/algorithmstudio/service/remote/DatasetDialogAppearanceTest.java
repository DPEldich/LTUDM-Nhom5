package com.algorithmstudio.service.remote;

import com.algorithmstudio.controller.DatasetsController;
import com.algorithmstudio.protocol.dto.dataset.*;
import com.algorithmstudio.util.AppState;
import com.algorithmstudio.util.DialogHelper;
import com.algorithmstudio.util.ThemeManager;
import javafx.application.Platform;
import javafx.embed.swing.SwingFXUtils;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.effect.BoxBlur;
import javafx.scene.effect.GaussianBlur;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class DatasetDialogAppearanceTest {
    @BeforeAll static void startFx() {
        try { Platform.startup(() -> {}); } catch (IllegalStateException alreadyStarted) {}
        Platform.setImplicitExit(false);
    }

    private static <T> T fx(Callable<T> action) throws Exception {
        CompletableFuture<T> future = new CompletableFuture<>();
        Platform.runLater(() -> {
            try { future.complete(action.call()); }
            catch (Throwable error) { future.completeExceptionally(error); }
        });
        return future.get(10, TimeUnit.SECONDS);
    }

    private static Object invoke(DatasetsController controller, String name, Class<?>[] types, Object... args) throws Exception {
        var method = DatasetsController.class.getDeclaredMethod(name, types);
        method.setAccessible(true);
        return method.invoke(controller, args);
    }

    private static Dialog<?> activeDialog(DatasetsController controller) throws Exception {
        var field = DatasetsController.class.getDeclaredField("activeDialog");
        field.setAccessible(true);
        return (Dialog<?>) field.get(controller);
    }

    @Test void datasetSaveEditAndConfirmationUseDenseGlassWithComfortableFieldsInBothThemes() throws Exception {
        Scene previousScene = ThemeManager.getCurrentScene();
        String previousTheme = AppState.getInstance().getCurrentTheme();
        try {
            for (String theme : List.of("light", "dark")) {
                DatasetsController[] controller = new DatasetsController[1];
                Stage owner = fx(() -> {
                    RemoteDatasetClient remote = new RemoteDatasetClient() {
                        @Override public CompletableFuture<DatasetListResponseDto> listAsync(DatasetListRequestDto request) {
                            return CompletableFuture.completedFuture(new DatasetListResponseDto(List.of(), 0, 1, 8));
                        }
                    };
                    FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/datasets.fxml"));
                    loader.setControllerFactory(type -> new DatasetsController(remote));
                    Parent root = loader.load();
                    controller[0] = loader.getController();
                    AppState.getInstance().setCurrentTheme(theme);
                    Scene scene = new Scene(new StackPane(root), 1100, 760);
                    ThemeManager.setScene(scene);
                    Stage stage = new Stage();
                    stage.setScene(scene);
                    stage.show();
                    return stage;
                });
                try {
                    for (String kind : List.of("save", "edit", "confirmation")) {
                        AtomicReference<Dialog<?>> dialogRef = new AtomicReference<>();
                        CompletableFuture<Void> ended = new CompletableFuture<>();
                        BoxBlur sentinel = new BoxBlur(1, 1, 1);
                        fx(() -> { owner.getScene().getRoot().setEffect(sentinel); return null; });
                        Platform.runLater(() -> {
                            try {
                                switch (kind) {
                                    case "save" -> invoke(controller[0], "showSaveDatasetDialog",
                                            new Class<?>[]{String.class, String.class, Map.class}, "CPU", "[]", Map.of());
                                    case "edit" -> invoke(controller[0], "showEditDialog", new Class<?>[]{DatasetDetailDto.class},
                                            new DatasetDetailDto("fixture", "owner", "tester", true, "CPU", "Bộ dữ liệu mẫu",
                                                    "Mô tả nhiều dòng", "PRIVATE", 1, 0, "2026-11-14", "2026-11-14", "[]", Map.of()));
                                    default -> {
                                        Alert alert = DialogHelper.createConfirmation("Xóa bộ dữ liệu", "Xóa bộ dữ liệu mẫu?",
                                                "Đây là dữ liệu giả lập, kiểm thử chỉ đóng hộp thoại.", "Xóa", true, owner);
                                        dialogRef.set(alert);
                                        invoke(controller[0], "showDatasetDialog", new Class<?>[]{Dialog.class}, alert);
                                    }
                                }
                                ended.complete(null);
                            } catch (Throwable error) { ended.completeExceptionally(error); }
                        });
                        try {
                            fx(() -> {
                                Dialog<?> dialog = dialogRef.get() != null ? dialogRef.get() : activeDialog(controller[0]);
                                dialogRef.set(dialog);
                                assertNotNull(dialog);
                                DialogPane pane = dialog.getDialogPane();
                                pane.applyCss();
                                pane.layout();
                                assertTrue(pane.getStyleClass().contains("dataset-dialog"));
                                assertTrue(pane.getStyleClass().contains("auth-glass-card"));
                                assertEquals(Color.TRANSPARENT, pane.getScene().getFill());
                                assertTrue(owner.getScene().getRoot().getEffect() instanceof GaussianBlur);

                                var surface = assertInstanceOf(javafx.scene.paint.LinearGradient.class,
                                        pane.getBackground().getFills().get(0).getFill());
                                assertTrue(surface.getStops().stream().allMatch(stop -> stop.getColor().getOpacity() >= 0.94 - 0.000001),
                                        "Dataset popup backgrounds must be opaque enough to keep underlying rows from competing with the form: " + surface);
                                for (var node : pane.lookupAll(".text-field")) {
                                    assertTrue(((TextField) node).getHeight() >= 46, "Single-line fields match account popup height");
                                }
                                for (var node : pane.lookupAll(".combo-box")) {
                                    assertTrue(((ComboBox<?>) node).getHeight() >= 46);
                                }
                                if (!kind.equals("confirmation")) {
                                    assertFalse(pane.lookupAll(".text-field").isEmpty());
                                    assertTrue(((TextArea) pane.lookup(".text-area")).getHeight() > 60, "Description stays multiline");
                                    assertNull(pane.getHeader().lookup(".dialog-icon-container"), "Dataset form header has no icon");
                                    assertNull(pane.getHeader().lookup(".dialog-header-desc"), "Dataset form header contains only the title");
                                    var header = pane.getHeader().localToScene(pane.getHeader().getLayoutBounds());
                                    for (var wrapper : pane.lookupAll(".floating-field-wrapper")) {
                                        var bounds = wrapper.localToScene(wrapper.getLayoutBounds());
                                        assertEquals(header.getMinX(), bounds.getMinX(), 1, "Fields align with the header's left edge");
                                        assertEquals(header.getMaxX(), bounds.getMaxX(), 1, "Fields fill the available form width");
                                    }
                                    double actionsRight = pane.lookup(".button-bar").lookupAll(".button").stream()
                                            .mapToDouble(button -> button.localToScene(button.getLayoutBounds()).getMaxX()).max().orElseThrow();
                                    assertEquals(header.getMaxX(), actionsRight, 1, "Actions align with the form's right edge");
                                    assertFalse(pane.lookup(".dialog-error-label").isManaged(), "Hidden errors must not reserve an empty row");
                                }
                                var popupImage = pane.getScene().snapshot(null);
                                if (theme.equals("light")) {
                                    int bottom = (int) popupImage.getHeight() - 2;
                                    for (int x : new int[]{1, (int) popupImage.getWidth() - 2}) {
                                        assertEquals(0, popupImage.getPixelReader().getColor(x, bottom).getOpacity(), 0.01,
                                                "Rounded lower corners must remain transparent without clipped shadow patches");
                                    }
                                }
                                var base = SwingFXUtils.fromFXImage(owner.getScene().snapshot(null), null);
                                var popup = SwingFXUtils.fromFXImage(popupImage, null);
                                var graphics = base.createGraphics();
                                graphics.drawImage(popup,
                                        (int) Math.round(pane.getScene().getWindow().getX() + pane.getScene().getX() - owner.getX() - owner.getScene().getX()),
                                        (int) Math.round(pane.getScene().getWindow().getY() + pane.getScene().getY() - owner.getY() - owner.getScene().getY()), null);
                                graphics.dispose();
                                Path folder = Path.of("target", "dataset-dialogs");
                                Files.createDirectories(folder);
                                ImageIO.write(base, "png", folder.resolve(theme + "-" + kind + ".png").toFile());
                                return null;
                            });
                        } finally {
                            fx(() -> {
                                Dialog<?> dialog = dialogRef.get() != null ? dialogRef.get() : activeDialog(controller[0]);
                                if (dialog != null) dialog.close();
                                return null;
                            });
                        }
                        ended.get(10, TimeUnit.SECONDS);
                        fx(() -> {
                            assertSame(sentinel, owner.getScene().getRoot().getEffect(), "Closing restores the exact previous effect");
                            return null;
                        });
                    }
                } finally {
                    fx(() -> { controller[0].dispose(); owner.close(); return null; });
                }
            }
        } finally {
            fx(() -> {
                AppState.getInstance().setCurrentTheme(previousTheme);
                ThemeManager.setScene(previousScene);
                return null;
            });
        }
    }
}
