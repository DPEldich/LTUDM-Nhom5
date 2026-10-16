package com.algorithmstudio;

import com.algorithmstudio.controller.MainController;
import com.algorithmstudio.model.User;
import com.algorithmstudio.util.AppState;
import com.algorithmstudio.util.FontHelper;
import com.algorithmstudio.util.ThemeManager;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.css.PseudoClass;
import javafx.embed.swing.SwingFXUtils;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Side;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.image.ImageView;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

import javax.imageio.ImageIO;
import java.io.File;
import java.io.IOException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Visual validation runner and high-fidelity screenshot harness for SHELL-03.
 * Captures actual rendered JavaFX screenshots into docs/ui/screenshots/shell-03/:
 * 1. 01_desktop_light_expanded_1380x880.png
 * 2. 02_desktop_light_collapsed_1380x880.png
 * 3. 03_desktop_dark_expanded_1380x880.png
 * 4. 04_desktop_dark_collapsed_1380x880.png
 * 5. 05_breakpoint_1070_auto_collapse.png
 * 6. 06_breakpoint_1120_auto_expand.png
 * 7. 07_small_supported_window_1024x640.png
 * 8. 08_intermediate_360_rotation.png
 * 9. 09_route_navigation_graph.png
 * 10. 10_route_navigation_cpu.png
 * 11. 11_route_navigation_datasets.png
 * 12. 12_route_navigation_account.png
 * 13. 13_account_context_menu_action.png
 * 14. 14_simulated_hover_and_focus.png
 */
public class Shell03UiValidationRunner extends Application {

    private Stage stage;
    private Scene scene;
    private Parent root;
    private MainController controller;
    private int checks = 0;
    private final File outDir = new File("docs/ui/screenshots/shell-03");

    private void check(boolean condition, String message) {
        checks++;
        if (!condition) {
            throw new AssertionError("[CHECK FAILED] " + message);
        }
    }

    private void fx(Runnable action) throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        Throwable[] error = new Throwable[1];
        Platform.runLater(() -> {
            try {
                action.run();
            } catch (Throwable t) {
                error[0] = t;
            } finally {
                latch.countDown();
            }
        });
        if (!latch.await(10, TimeUnit.SECONDS)) {
            throw new RuntimeException("FX action timed out");
        }
        if (error[0] != null) {
            throw new RuntimeException("FX error", error[0]);
        }
    }

    private void capture(String filename) throws Exception {
        fx(() -> {
            try {
                scene.getRoot().applyCss();
                scene.getRoot().layout();
                WritableImage snapshot = scene.snapshot(null);
                File dest = new File(outDir, filename);
                ImageIO.write(SwingFXUtils.fromFXImage(snapshot, null), "png", dest);
                System.out.println("Captured: " + dest.getAbsolutePath() + " (" + (int) scene.getWidth() + "x" + (int) scene.getHeight() + ")");
            } catch (IOException e) {
                throw new RuntimeException("Failed to capture snapshot: " + filename, e);
            }
        });
    }

    @Override
    public void start(Stage primaryStage) {
        this.stage = primaryStage;
        Platform.setImplicitExit(false);
        if (!outDir.exists()) {
            outDir.mkdirs();
        }

        new Thread(() -> {
            try {
                runSuite();
                fx(stage::close);
                System.out.println("SHELL_03_VALIDATION_PASS checks=" + checks);
                Platform.exit();
                System.exit(0);
            } catch (Throwable e) {
                System.err.println("SHELL_03_VALIDATION_FAIL: " + e.getMessage());
                e.printStackTrace();
                Platform.exit();
                System.exit(1);
            }
        }, "shell-03-validation").start();
    }

    private void runSuite() throws Exception {
        // Step 1: Initialize at Desktop 1380x880 Light Expanded
        fx(() -> {
            try {
                AppState.getInstance().setCurrentTheme("light");
                AppState.getInstance().setSidebarCollapsed(false);
                AppState.getInstance().setCurrentUser(new User("demo", "pass", "Demo User", "Nam", "2000-01-01"));

                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/main.fxml"));
                root = loader.load();
                controller = loader.getController();

                scene = new Scene(root, 1380, 880);
                ThemeManager.setScene(scene);
                stage.setScene(scene);
                stage.setWidth(1380);
                stage.setHeight(880);
                stage.show();

                root.applyCss();
                root.layout();
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        Thread.sleep(300);

        // Verification: Light tokens, brand, typography
        fx(() -> {
            check(controller.getBrandTitle() != null, "Brand title label bound");
            check("Algorithms Studio".equals(controller.getBrandTitle().getText()), "Brand title text is EXACT Algorithms Studio");
            check(FontHelper.isBrandFontLoaded(), "Cormorant Garamond brand font loaded");
            check(controller.getBrandLogoView() != null && controller.getBrandLogoView().getImage() != null, "Triangle logo loaded");
            check(scene.lookup("#btnApiContract") == null, "API contract button removed");
            check(scene.lookup("#breadcrumbCurrent") == null, "Breadcrumb removed");
            Label pageTitle = (Label) scene.lookup("#pageTitle");
            check(pageTitle != null && "Tổng quan".equals(pageTitle.getText()), "Overview page title is Tổng quan");
            check(controller.getBrandTitle().getFont().getFamily().toLowerCase().contains("cormorant"), "Brand font family applied after applyCss");
        });

        // 1. Desktop Light Expanded (1380x880)
        capture("01_desktop_light_expanded_1380x880.png");

        // 2. Desktop Light Collapsed (56px)
        fx(() -> {
            Button toggleBtn = (Button) scene.lookup("#btnSidebarToggle");
            toggleBtn.fire();
        });
        Thread.sleep(450); // wait for width and rotation animation to settle
        fx(() -> {
            check(AppState.getInstance().isSidebarCollapsed(), "Sidebar collapsed state is true");
            VBox sidebar = (VBox) scene.lookup("#sidebar");
            check(Math.abs(sidebar.getWidth() - 56) < 2.0, "Sidebar width settled at 56px");
            check(controller.getBrandLogoView().getRotate() == 0.0, "Logo rotation normalized to 0.0");
        });
        capture("02_desktop_light_collapsed_1380x880.png");

        // 3. Desktop Dark Collapsed (1380x880)
        fx(() -> {
            Button themeBtn = (Button) scene.lookup("#btnThemeToggle");
            themeBtn.fire();
            check("dark".equalsIgnoreCase(AppState.getInstance().getCurrentTheme()), "Theme switched to dark");
        });
        Thread.sleep(250);
        capture("04_desktop_dark_collapsed_1380x880.png");

        // 4. Desktop Dark Expanded (1380x880)
        fx(() -> {
            Button toggleBtn = (Button) scene.lookup("#btnSidebarToggle");
            toggleBtn.fire();
        });
        Thread.sleep(450);
        fx(() -> {
            check(!AppState.getInstance().isSidebarCollapsed(), "Sidebar expanded in dark mode");
            VBox sidebar = (VBox) scene.lookup("#sidebar");
            check(Math.abs(sidebar.getWidth() - 248) < 2.0, "Sidebar width settled at 248px");
        });
        capture("03_desktop_dark_expanded_1380x880.png");

        // Switch back to light theme for breakpoint and route tests
        fx(() -> {
            Button themeBtn = (Button) scene.lookup("#btnThemeToggle");
            themeBtn.fire();
            check("light".equalsIgnoreCase(AppState.getInstance().getCurrentTheme()), "Theme restored to light");
            controller.resetUserManualSidebarToggle();
        });
        Thread.sleep(200);

        // 5. Responsive Breakpoint: Resize to 1070px (< 1080px auto-collapse)
        fx(() -> {
            stage.setWidth(1070);
        });
        Thread.sleep(450);
        fx(() -> {
            check(AppState.getInstance().isSidebarCollapsed(), "Auto-collapse below 1080px");
        });
        capture("05_breakpoint_1070_auto_collapse.png");

        // 6. Responsive Breakpoint: Resize to 1120px (>= 1080px auto-expand)
        fx(() -> {
            stage.setWidth(1120);
        });
        Thread.sleep(400);
        fx(() -> {
            check(!AppState.getInstance().isSidebarCollapsed(), "Auto-expand at >= 1080px");
        });
        capture("06_breakpoint_1120_auto_expand.png");

        // 7. Small supported main window (1024x640)
        fx(() -> {
            stage.setWidth(1024);
            stage.setHeight(640);
        });
        Thread.sleep(400);
        capture("07_small_supported_window_1024x640.png");

        // Restore window size for remaining navigation and interaction checks
        fx(() -> {
            stage.setWidth(1380);
            stage.setHeight(880);
        });
        Thread.sleep(300);

        // 8. Intermediate 360-degree rotation capture (at ~300ms into 400ms spin, width settled at 56px)
        fx(() -> {
            controller.toggleSidebar(); // start spin and collapse
        });
        Thread.sleep(300);
        fx(() -> {
            double rotate = controller.getBrandLogoView().getRotate();
            System.out.println("300ms mid-spin logo rotation angle: " + rotate + " degrees");
            check(rotate > 10.0 && rotate < 350.0, "Intermediate rotation captured at 300ms mid-animation");
        });
        capture("08_intermediate_360_rotation.png");
        Thread.sleep(200); // settle

        // Re-expand sidebar for route navigation captures
        fx(() -> {
            controller.toggleSidebar();
        });
        Thread.sleep(450);

        // 9. Route Navigation: Graph ("Đường đi ngắn nhất")
        fx(() -> {
            AppState.getInstance().navigateTo("graph");
            Label title = (Label) scene.lookup("#pageTitle");
            check("Đường đi ngắn nhất".equals(title.getText()), "Graph page title matches spec");
        });
        Thread.sleep(200);
        capture("09_route_navigation_graph.png");

        // 10. Route Navigation: CPU ("Lập lịch CPU")
        fx(() -> {
            AppState.getInstance().navigateTo("cpu");
            Label title = (Label) scene.lookup("#pageTitle");
            check("Lập lịch CPU".equals(title.getText()), "CPU page title matches spec");
        });
        Thread.sleep(200);
        capture("10_route_navigation_cpu.png");

        // 11. Route Navigation: Datasets ("Bộ dữ liệu")
        fx(() -> {
            AppState.getInstance().navigateTo("datasets");
            Label title = (Label) scene.lookup("#pageTitle");
            check("Bộ dữ liệu".equals(title.getText()), "Datasets page title matches spec");
        });
        Thread.sleep(200);
        capture("11_route_navigation_datasets.png");

        // 12. Route Navigation: Account ("Tài khoản")
        fx(() -> {
            AppState.getInstance().navigateTo("account");
            Label title = (Label) scene.lookup("#pageTitle");
            check("Tài khoản".equals(title.getText()), "Account page title matches spec");
        });
        Thread.sleep(200);
        capture("12_route_navigation_account.png");

        // 13. Account context menu action (bottom account row click)
        fx(() -> {
            Button accountBtn = (Button) scene.lookup("#sidebarAccountRow");
            accountBtn.fire();
        });
        Thread.sleep(200);
        capture("13_account_context_menu_action.png");

        // 14. Explicitly labeled simulated CSS hover/focus state probe
        fx(() -> {
            // Dismiss context menu
            AppState.getInstance().navigateTo("overview");
            Button logoBtn = (Button) scene.lookup("#btnSidebarToggle");
            Button navBtn = (Button) scene.lookup("#btnNavOverview");
            Button themeBtn = (Button) scene.lookup("#btnThemeToggle");

            // Apply simulated pseudo-classes
            PseudoClass hoverPc = PseudoClass.getPseudoClass("hover");
            PseudoClass focusedPc = PseudoClass.getPseudoClass("focused");

            logoBtn.pseudoClassStateChanged(hoverPc, true);
            navBtn.pseudoClassStateChanged(focusedPc, true);
            themeBtn.pseudoClassStateChanged(hoverPc, true);
        });
        Thread.sleep(200);
        capture("14_simulated_hover_and_focus.png");

        // Final cleanup
        fx(controller::disposePermanently);
    }

    public static void main(String[] args) {
        launch(args);
    }
}
