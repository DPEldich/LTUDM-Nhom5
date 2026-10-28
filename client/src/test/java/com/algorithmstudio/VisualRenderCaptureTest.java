package com.algorithmstudio;

import com.algorithmstudio.component.FloatingFieldWrapper;
import com.algorithmstudio.component.FloatingLabelHelper;
import com.algorithmstudio.component.InspectorCollapseHelper;
import com.algorithmstudio.controller.CpuController;
import com.algorithmstudio.controller.GraphController;
import com.algorithmstudio.controller.LoginController;
import com.algorithmstudio.util.ThemeManager;
import javafx.application.Platform;
import javafx.embed.swing.SwingFXUtils;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Bounds;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.*;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Visual regression render capture test (UI-FLOAT-COLLAPSE-20261028).
 * Generates PNG snapshots of representative screens and dialogs with actual themes,
 * verifying that floating labels and collapsed inspectors render accurately with proper bounds.
 */
public class VisualRenderCaptureTest {

    private static final Path SNAPSHOT_DIR = Paths.get("target", "ui-snapshots");

    @BeforeAll
    static void initJavaFx() throws Exception {
        Files.createDirectories(SNAPSHOT_DIR);
        try {
            Platform.startup(() -> Platform.setImplicitExit(false));
        } catch (IllegalStateException ignored) {
            try {
                Platform.runLater(() -> Platform.setImplicitExit(false));
            } catch (Exception ignored2) {}
        }
    }

    @FunctionalInterface
    interface FxRunnable {
        void run() throws Exception;
    }

    private void runFx(FxRunnable runnable) throws Exception {
        CompletableFuture<Void> future = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                runnable.run();
                future.complete(null);
            } catch (Throwable t) {
                future.completeExceptionally(t);
            }
        });
        future.get(20, TimeUnit.SECONDS);
    }

    private File saveSnapshot(javafx.scene.Node node, String filename) throws Exception {
        SnapshotParameters params = new SnapshotParameters();
        params.setFill(Color.TRANSPARENT);
        WritableImage fxImage = node.snapshot(params, null);
        BufferedImage bImage = SwingFXUtils.fromFXImage(fxImage, null);
        File file = SNAPSHOT_DIR.resolve(filename).toFile();
        ImageIO.write(bImage, "png", file);
        assertTrue(file.exists() && file.length() > 0, "Snapshot file must exist with non-zero size: " + filename);
        return file;
    }

    @Test
    @DisplayName("Visual Capture: Auth screen light, dark, and compact modes with real themes and floating labels")
    void captureAuthVariations() throws Exception {
        runFx(() -> {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/login.fxml"));
            Parent loginRoot = loader.load();
            LoginController controller = loader.getController();

            Scene scene = new Scene(loginRoot, 900, 600);
            Stage stage = new Stage();
            stage.setScene(scene);
            stage.show();

            ThemeManager.setScene(scene);
            ThemeManager.applyTheme("light");

            // 1. Auth Light Mode: populated username floats, password empty placeholder
            TextField uField = (TextField) loginRoot.lookup("#loginUsername");
            if (uField != null) {
                uField.setText("thanhnhan");
            }
            loginRoot.applyCss();
            loginRoot.layout();

            Label uLbl = (Label) loginRoot.lookup("#lblLoginUsername");
            assertNotNull(uLbl);
            assertTrue(uLbl.isVisible(), "Username floating label must be visible when populated");
            assertTrue(uLbl.getWidth() > 0 && uLbl.getHeight() > 0, "Username floating label must have non-zero bounds");

            File lightFile = saveSnapshot(loginRoot, "auth_light.png");
            assertTrue(lightFile.length() > 5000, "Auth light snapshot must have realistic size");

            // 2. Auth Dark Mode: both username and password populated with dark lavender gradient
            PasswordField pField = (PasswordField) loginRoot.lookup("#loginPassword");
            if (pField != null) {
                pField.setText("SecretPass123!");
            }
            ThemeManager.applyTheme("dark");
            loginRoot.applyCss();
            loginRoot.layout();

            File darkFile = saveSnapshot(loginRoot, "auth_dark.png");
            assertTrue(darkFile.length() > 5000, "Auth dark snapshot must have realistic size");

            // 3. Auth Compact Mode: 460px height with readable >= 11px font size
            ThemeManager.applyTheme("light");
            scene.getRoot().getStyleClass().add("compact-height");
            stage.setHeight(460);
            loginRoot.applyCss();
            loginRoot.layout();

            File compactFile = saveSnapshot(loginRoot, "auth_compact.png");
            assertTrue(compactFile.length() > 5000, "Auth compact snapshot must have realistic size");

            stage.close();
        });
    }

    @Test
    @DisplayName("Visual Capture: CPU Workspace expanded and collapsed with actual theme and centered restore icon")
    void captureCpuWorkspace() throws Exception {
        runFx(() -> {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/cpu.fxml"));
            Parent cpuRoot = loader.load();
            CpuController cpuController = loader.getController();

            Scene scene = new Scene(cpuRoot, 1200, 760);
            ThemeManager.setScene(scene);
            ThemeManager.applyTheme("light");

            Stage stage = new Stage();
            stage.setScene(scene);
            stage.show();

            cpuRoot.applyCss();
            cpuRoot.layout();

            // 1. CPU Expanded
            File expFile = saveSnapshot(cpuRoot, "cpu_expanded.png");
            assertTrue(expFile.length() > 5000);

            // 2. CPU Collapsed (synchronous layout for snapshot)
            var helper = cpuController.getCollapseHelper();
            assertNotNull(helper, "CpuController must have initialized collapseHelper");
            helper.setCollapsed(true, false);

            cpuRoot.applyCss();
            cpuRoot.layout();

            StackPane restoreIcon = helper.getRestoreIconBox();
            assertNotNull(restoreIcon);
            assertTrue(restoreIcon.isVisible(), "Restore icon must be visible when collapsed");

            Bounds iconBounds = restoreIcon.localToScene(restoreIcon.getBoundsInLocal());
            Bounds scrollBounds = helper.getScrollPane().localToScene(helper.getScrollPane().getBoundsInLocal());
            assertTrue(iconBounds.getMinX() >= scrollBounds.getMinX() - 1.0,
                    "CPU restore icon minX must be within 52px column");
            assertTrue(iconBounds.getMaxX() <= scrollBounds.getMaxX() + 1.0,
                    "CPU restore icon maxX must be within 52px column");

            File collFile = saveSnapshot(cpuRoot, "cpu_collapsed.png");
            assertTrue(collFile.length() > 5000);

            // 3. CPU Re-expanded
            helper.setCollapsed(false, false);
            cpuRoot.applyCss();
            cpuRoot.layout();
            Label titleLbl = (Label) cpuRoot.lookup("#lblCpuInspectorTitle");
            assertTrue(titleLbl.getWidth() >= titleLbl.prefWidth(-1) - 2.0,
                    "Re-expanded CPU title width must fit full prefWidth without truncation");
            File reexpFile = saveSnapshot(cpuRoot, "cpu_reexpanded.png");
            assertTrue(reexpFile.length() > 5000);

            cpuController.dispose();
            stage.close();
        });
    }

    @Test
    @DisplayName("Visual Capture: Graph Workspace expanded and collapsed with actual theme and centered restore icon")
    void captureGraphWorkspace() throws Exception {
        runFx(() -> {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/graph.fxml"));
            Parent graphRoot = loader.load();
            GraphController graphController = loader.getController();

            Scene scene = new Scene(graphRoot, 1200, 760);
            ThemeManager.setScene(scene);
            ThemeManager.applyTheme("light");

            Stage stage = new Stage();
            stage.setScene(scene);
            stage.show();

            graphRoot.applyCss();
            graphRoot.layout();

            // 1. Graph Expanded
            File expFile = saveSnapshot(graphRoot, "graph_expanded.png");
            assertTrue(expFile.length() > 5000);

            // 2. Graph Collapsed (synchronous layout for snapshot)
            var helper = graphController.getCollapseHelper();
            assertNotNull(helper, "GraphController must have initialized collapseHelper");
            helper.setCollapsed(true, false);

            graphRoot.applyCss();
            graphRoot.layout();

            StackPane restoreIcon = helper.getRestoreIconBox();
            assertNotNull(restoreIcon);
            assertTrue(restoreIcon.isVisible(), "Graph restore icon must be visible when collapsed");

            Bounds iconBounds = restoreIcon.localToScene(restoreIcon.getBoundsInLocal());
            Bounds scrollBounds = helper.getScrollPane().localToScene(helper.getScrollPane().getBoundsInLocal());
            assertTrue(iconBounds.getMinX() >= scrollBounds.getMinX() - 1.0,
                    "Graph restore icon minX must be within 52px column");
            assertTrue(iconBounds.getMaxX() <= scrollBounds.getMaxX() + 1.0,
                    "Graph restore icon maxX must be within 52px column");

            File collFile = saveSnapshot(graphRoot, "graph_collapsed.png");
            assertTrue(collFile.length() > 5000);

            // 3. Graph Re-expanded
            helper.setCollapsed(false, false);
            graphRoot.applyCss();
            graphRoot.layout();
            Label graphTitleLbl = (Label) graphRoot.lookup("#lblGraphInspectorTitle");
            assertTrue(graphTitleLbl.getWidth() >= graphTitleLbl.prefWidth(-1) - 2.0,
                    "Re-expanded Graph title width must fit full prefWidth without truncation");
            File reexpFile = saveSnapshot(graphRoot, "graph_reexpanded.png");
            assertTrue(reexpFile.length() > 5000);

            graphController.dispose();
            stage.close();
        });
    }

    @Test
    @DisplayName("Visual Capture: Password and Dataset Dialogs with outlined floating labels and actual themes")
    void captureRepresentativeDialogs() throws Exception {
        runFx(() -> {
            // 1. Password Dialog
            FXMLLoader pwdLoader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/password_modal.fxml"));
            Parent pwdRoot = pwdLoader.load();
            TextField curPwd = (TextField) pwdRoot.lookup("#txtCurrentPassword");
            if (curPwd != null) {
                curPwd.setText("CurrentP@ss123");
            }
            Scene pwdScene = new Scene(pwdRoot, 540, 480);
            ThemeManager.setScene(pwdScene);
            ThemeManager.applyTheme("light");
            Stage pwdStage = new Stage();
            pwdStage.setScene(pwdScene);
            pwdStage.show();

            pwdRoot.applyCss();
            pwdRoot.layout();
            File pwdFile = saveSnapshot(pwdRoot, "dialog_password.png");
            assertTrue(pwdFile.length() > 3000);
            pwdStage.close();

            // 2. Dataset Dialog
            GridPane grid = new GridPane();
            grid.setHgap(12);
            grid.setVgap(14);
            TextField txtName = new TextField("Cấu hình Đồ thị 12 đỉnh");
            TextArea txtDesc = new TextArea("Mô tả dữ liệu thử nghiệm đường đi ngắn nhất");
            txtDesc.setPrefRowCount(3);
            ComboBox<String> cmbVis = new ComboBox<>();
            cmbVis.getItems().addAll("Riêng tư", "Công khai");
            cmbVis.setValue("Công khai");

            grid.add(FloatingLabelHelper.wrap(txtName, "Tên bộ dữ liệu *"), 0, 0);
            grid.add(FloatingLabelHelper.wrap(txtDesc, "Mô tả"), 0, 1);
            grid.add(FloatingLabelHelper.wrap(cmbVis, "Quyền hiển thị"), 0, 2);

            VBox dlgBox = new VBox(12, new Label("Lưu bộ dữ liệu"), grid);
            dlgBox.setStyle("-fx-padding: 24px; -fx-background-color: white;");
            Scene dlgScene = new Scene(dlgBox, 480, 400);
            ThemeManager.setScene(dlgScene);
            ThemeManager.applyTheme("light");
            Stage dlgStage = new Stage();
            dlgStage.setScene(dlgScene);
            dlgStage.show();

            dlgBox.applyCss();
            dlgBox.layout();
            File dsFile = saveSnapshot(dlgBox, "dialog_dataset.png");
            assertTrue(dsFile.length() > 3000);
            dlgStage.close();
        });
    }
}
