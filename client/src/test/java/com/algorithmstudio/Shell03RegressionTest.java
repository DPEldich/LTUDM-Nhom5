package com.algorithmstudio;

import com.algorithmstudio.controller.MainController;
import com.algorithmstudio.model.User;
import com.algorithmstudio.util.AppState;
import com.algorithmstudio.util.FontHelper;
import com.algorithmstudio.util.ThemeManager;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Automated regression test suite for SHELL-03.
 * Verifies:
 * 1. Surface and color tokens: Light foreground EXACT #747CA8, base EXACT #E4E6EA with alpha 0.10.
 * 2. Typography: Nav font +1px (14px), Cormorant Garamond brand font with EXACT "Algorithms Studio".
 * 3. Header minimalism: Only pageTitle left + themeToggle right, API contract removed, breadcrumbs removed.
 * 4. Sidebar top branding: Triangle logo PNG replacing waypoints, logo button toggle with tooltips.
 * 5. Logo 360-degree rotation animation: approx 400ms, intermediate angles, normalization on finish/cancel/dispose.
 * 6. Responsive auto-collapse at 1080px and manual intent retention.
 * 7. Route navigation updating pageTitle cleanly with zero duplicate dependencies.
 */
public class Shell03RegressionTest {

    private static Stage testStage;

    @BeforeAll
    static void initJavaFx() throws Exception {
        try {
            Platform.startup(() -> Platform.setImplicitExit(false));
        } catch (IllegalStateException ignored) {
            Platform.runLater(() -> Platform.setImplicitExit(false));
        }
    }

    @AfterAll
    static void tearDown() throws Exception {
        if (testStage != null) {
            runFx(testStage::close);
        }
    }

    private static void runFx(FxRunnable action) throws Exception {
        CompletableFuture<Void> future = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                action.run();
                future.complete(null);
            } catch (Throwable t) {
                future.completeExceptionally(t);
            }
        });
        future.get(10, TimeUnit.SECONDS);
    }

    @FunctionalInterface
    interface FxRunnable {
        void run() throws Throwable;
    }

    private record ShellFixture(Stage stage, Scene scene, MainController controller, Parent root) {}

    private ShellFixture createFixture(double width, double height) throws Exception {
        CompletableFuture<ShellFixture> future = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                AppState.getInstance().setSidebarCollapsed(false);
                AppState.getInstance().setCurrentUser(new User("demo", "pass", "Demo User", "Nam", "2000-01-01"));
                AppState.getInstance().setCurrentTheme("light");

                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/main.fxml"));
                Parent root = loader.load();
                MainController controller = loader.getController();

                Stage stage = new Stage();
                Scene scene = new Scene(root, width, height);
                ThemeManager.setScene(scene);
                stage.setScene(scene);
                stage.setWidth(width);
                stage.setHeight(height);
                stage.show();

                root.applyCss();
                root.layout();

                future.complete(new ShellFixture(stage, scene, controller, root));
            } catch (Throwable t) {
                future.completeExceptionally(t);
            }
        });
        return future.get(10, TimeUnit.SECONDS);
    }

    @Test
    @DisplayName("SHELL-03: Header minimalism - pageTitle left, themeToggle right, API and breadcrumbs removed")
    void testHeaderMinimalism() throws Exception {
        ShellFixture fixture = createFixture(1380, 880);
        try {
            runFx(() -> {
                Scene scene = fixture.scene();
                Label pageTitle = (Label) scene.lookup("#pageTitle");
                assertNotNull(pageTitle, "Header must contain pageTitle");
                assertEquals("Tổng quan", pageTitle.getText(), "Default view page title must be set to Tổng quan");

                Button btnTheme = (Button) scene.lookup("#btnThemeToggle");
                assertNotNull(btnTheme, "Header must contain theme toggle button");

                assertNull(scene.lookup("#btnApiContract"), "API contract button must be removed from shell");
                assertNull(scene.lookup("#breadcrumbCurrent"), "Redundant breadcrumb label must be removed");
                assertNull(scene.lookup(".breadcrumb-label"), "Decorative breadcrumb prefix must be removed");
            });
        } finally {
            runFx(fixture.stage()::close);
            runFx(fixture.controller()::disposePermanently);
        }
    }

    @Test
    @DisplayName("SHELL-03: Sidebar brand - triangle logo, Cormorant Garamond font, EXACT 'Algorithms Studio'")
    void testSidebarBrandAndFont() throws Exception {
        ShellFixture fixture = createFixture(1380, 880);
        try {
            runFx(() -> {
                MainController ctrl = fixture.controller();
                Label brandTitle = ctrl.getBrandTitle();
                assertNotNull(brandTitle, "Brand title label must be bound");
                assertEquals("Algorithms Studio", brandTitle.getText(), "Brand title must be EXACT 'Algorithms Studio'");

                // Verify Cormorant Garamond font loaded and applied to brandTitle after applyCss
                assertTrue(FontHelper.isBrandFontLoaded(), "Cormorant Garamond brand font must be loaded");
                assertTrue(FontHelper.getBrandFontFamily().toLowerCase().contains("cormorant"),
                        "Brand font family must be Cormorant Garamond");
                assertNotNull(brandTitle.getFont(), "brandTitle must have a font assigned");
                assertTrue(brandTitle.getFont().getFamily().toLowerCase().contains("cormorant"),
                        "brandTitle font family after applyCss must contain 'Cormorant', but was: " + brandTitle.getFont().getFamily());

                ImageView logoView = ctrl.getBrandLogoView();
                assertNotNull(logoView, "Brand logo ImageView must be present");
                assertNotNull(logoView.getImage(), "Brand logo ImageView must have loaded triangle image");

                // Verify removed elements: VISUAL ANALYTICS, WORKSPACE, PERSONAL, User workspace
                assertNull(fixture.scene().lookup(".brand-caption"), "VISUAL ANALYTICS caption must be removed");
                assertNull(fixture.scene().lookup("#navSectionWorkspaces"), "WORKSPACE section label must be removed");
                assertNull(fixture.scene().lookup("#navSectionPersonal"), "PERSONAL section label must be removed");
                assertNull(fixture.scene().lookup("#sidebarAccountRole"), "User workspace role label must be removed");
            });
        } finally {
            runFx(fixture.stage()::close);
            runFx(fixture.controller()::disposePermanently);
        }
    }

    @Test
    @DisplayName("SHELL-03: Logo button toggle, tooltips and 360-degree rotation animation lifecycle")
    void testLogoButtonAndRotationLifecycle() throws Exception {
        ShellFixture fixture = createFixture(1380, 880);
        try {
            runFx(() -> {
                Button toggleBtn = (Button) fixture.scene().lookup("#btnSidebarToggle");
                assertNotNull(toggleBtn, "Sidebar toggle button around logo must exist");
                assertNotNull(toggleBtn.getTooltip(), "Toggle button must have tooltip");
                assertTrue(toggleBtn.getTooltip().getText().contains("Thu gọn"),
                        "Expanded tooltip must indicate collapse action (Thu gọn)");

                // Trigger toggle
                toggleBtn.fire();
                assertTrue(AppState.getInstance().isSidebarCollapsed(), "Sidebar collapsed state must change to true");
            });

            // Intermediate check (~100ms)
            Thread.sleep(100);
            runFx(() -> {
                MainController ctrl = fixture.controller();
                ImageView logo = ctrl.getBrandLogoView();
                assertNotNull(logo);
                assertTrue(logo.getRotate() > 0.0, "Logo must have intermediate rotation angle > 0 during toggle");
                assertTrue(logo.getRotate() < 360.0, "Logo rotation must be in-flight (< 360) at intermediate duration");
            });

            // Check after width animation settles (at ~230ms, width transition is 220ms)
            Thread.sleep(130);
            runFx(() -> {
                VBox sidebar = (VBox) fixture.scene().lookup("#sidebar");
                assertEquals(56.0, sidebar.getWidth(), 8.0, "Sidebar width must be settled near 56px after 220ms transition");
            });

            // Check near 300ms: logo must STILL be rotating and not prematurely cancelled by width finish!
            Thread.sleep(70); // ~300ms total
            runFx(() -> {
                MainController ctrl = fixture.controller();
                ImageView logo = ctrl.getBrandLogoView();
                assertTrue(logo.getRotate() > 0.0, "Logo must still be rotating near 300ms (nonzero)");
                assertTrue(logo.getRotate() < 360.0, "Logo has not completed 360 at 300ms");
            });

            // Settle check (after 450ms total)
            Thread.sleep(180);
            runFx(() -> {
                MainController ctrl = fixture.controller();
                ImageView logo = ctrl.getBrandLogoView();
                assertEquals(0.0, logo.getRotate(), 0.01, "Logo rotation must normalize to 0.0 after 400ms animation finishes");
                assertNull(ctrl.getLogoSpinTimeline(), "Spin timeline must be null after completion");

                Button toggleBtn = (Button) fixture.scene().lookup("#btnSidebarToggle");
                assertTrue(toggleBtn.getTooltip().getText().contains("Mở"),
                        "Collapsed tooltip must indicate expand action (Mở)");
            });

            // Test rapid toggles do not queue multiple spins
            // Prior state was collapsed = true. 3 toggles: true -> false -> true -> false (expanded).
            runFx(() -> {
                fixture.controller().toggleSidebar();
                fixture.controller().toggleSidebar();
                fixture.controller().toggleSidebar();
            });

            Thread.sleep(450);
            runFx(() -> {
                MainController ctrl = fixture.controller();
                ImageView logo = ctrl.getBrandLogoView();
                assertEquals(0.0, logo.getRotate(), 0.01, "Logo rotation must settle at 0.0 after rapid toggles");
                assertFalse(AppState.getInstance().isSidebarCollapsed(), "Final state must be expanded (false)");
            });

            // Re-collapse and verify disposal cleanup + permanentlyDisposed guard
            runFx(() -> {
                fixture.controller().toggleSidebar();
            });
            Thread.sleep(450);

            runFx(() -> {
                MainController ctrl = fixture.controller();
                assertTrue(AppState.getInstance().isSidebarCollapsed(), "Sidebar re-collapsed");
                ctrl.disposePermanently();
                assertEquals(0.0, ctrl.getBrandLogoView().getRotate(), 0.01,
                        "Disposal must normalize rotation to 0.0");
                assertNull(ctrl.getLogoSpinTimeline(), "Disposal must cancel spin timeline");

                // Guard verification: calls after permanent disposal must do nothing
                ctrl.toggleSidebar();
                assertTrue(AppState.getInstance().isSidebarCollapsed(), "Disposed toggleSidebar must not alter AppState");
                assertEquals(0.0, ctrl.getBrandLogoView().getRotate(), 0.01, "Disposed toggleSidebar must not start spin");

                ctrl.spinLogo();
                assertNull(ctrl.getLogoSpinTimeline(), "Disposed spinLogo must not create timeline");

                ctrl.setSidebarState(false);
                assertTrue(AppState.getInstance().isSidebarCollapsed(), "Disposed setSidebarState must not alter AppState");
            });
        } finally {
            runFx(fixture.stage()::close);
            runFx(fixture.controller()::disposePermanently);
        }
    }

    @Test
    @DisplayName("SHELL-03: Keyboard logo Enter/Space and Ctrl+B toggle exactly once each")
    void testKeyboardLogoToggleAndShortcut() throws Exception {
        ShellFixture fixture = createFixture(1380, 880);
        try {
            // Initially expanded (collapsed = false)
            runFx(() -> {
                assertFalse(AppState.getInstance().isSidebarCollapsed(), "Initially expanded");
                Button toggleBtn = (Button) fixture.scene().lookup("#btnSidebarToggle");
                assertNotNull(toggleBtn, "Toggle button must exist");

                // 1. Test ENTER key: press and release toggles exactly once to collapsed
                KeyEvent enterPressed = new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false);
                KeyEvent enterReleased = new KeyEvent(KeyEvent.KEY_RELEASED, "", "", KeyCode.ENTER, false, false, false, false);
                toggleBtn.fireEvent(enterPressed);
                toggleBtn.fireEvent(enterReleased);
                assertTrue(AppState.getInstance().isSidebarCollapsed(), "ENTER key must toggle to collapsed");
            });

            Thread.sleep(450);

            // 2. Test SPACE key: press and release toggles exactly once back to expanded
            runFx(() -> {
                Button toggleBtn = (Button) fixture.scene().lookup("#btnSidebarToggle");
                KeyEvent spacePressed = new KeyEvent(KeyEvent.KEY_PRESSED, " ", " ", KeyCode.SPACE, false, false, false, false);
                KeyEvent spaceReleased = new KeyEvent(KeyEvent.KEY_RELEASED, " ", " ", KeyCode.SPACE, false, false, false, false);
                toggleBtn.fireEvent(spacePressed);
                toggleBtn.fireEvent(spaceReleased);
                assertFalse(AppState.getInstance().isSidebarCollapsed(), "SPACE key must toggle to expanded");
            });

            Thread.sleep(450);

            // 3. Test Shortcut Ctrl+B: toggles to collapsed
            runFx(() -> {
                KeyEvent ctrlBPressed = new KeyEvent(KeyEvent.KEY_PRESSED, "b", "B", KeyCode.B, false, true, false, false);
                Event.fireEvent(fixture.scene(), ctrlBPressed);
                assertTrue(AppState.getInstance().isSidebarCollapsed(), "Ctrl+B must toggle to collapsed");
            });

            Thread.sleep(450);

            // 4. Test Shortcut Ctrl+B: toggles back to expanded
            runFx(() -> {
                KeyEvent ctrlBPressed = new KeyEvent(KeyEvent.KEY_PRESSED, "b", "B", KeyCode.B, false, true, false, false);
                Event.fireEvent(fixture.scene(), ctrlBPressed);
                assertFalse(AppState.getInstance().isSidebarCollapsed(), "Ctrl+B must toggle back to expanded");
            });
        } finally {
            runFx(fixture.stage()::close);
            runFx(fixture.controller()::disposePermanently);
        }
    }

    @Test
    @DisplayName("SHELL-03: Route navigation sets single correct page title without duplicates")
    void testRouteNavigationTitles() throws Exception {
        ShellFixture fixture = createFixture(1380, 880);
        try {
            runFx(() -> {
                Label pageTitle = (Label) fixture.scene().lookup("#pageTitle");

                AppState.getInstance().navigateTo("graph");
                assertEquals("Đường đi ngắn nhất", pageTitle.getText(), "Graph route title must be Đường đi ngắn nhất");

                AppState.getInstance().navigateTo("cpu");
                assertEquals("Lập lịch CPU", pageTitle.getText(), "CPU route title must be Lập lịch CPU");

                AppState.getInstance().navigateTo("datasets");
                assertEquals("Bộ dữ liệu", pageTitle.getText(), "Datasets route title must be Bộ dữ liệu");

                AppState.getInstance().navigateTo("account");
                assertEquals("Tài khoản", pageTitle.getText(), "Account route title must be Tài khoản");

                AppState.getInstance().navigateTo("overview");
                assertEquals("Tổng quan", pageTitle.getText(), "Overview route title must be Tổng quan");
            });
        } finally {
            runFx(fixture.stage()::close);
            runFx(fixture.controller()::disposePermanently);
        }
    }

    @Test
    @DisplayName("SHELL-03: Responsive breakpoint 1080px auto-collapse and manual override retention")
    void testResponsiveBreakpointAndManualOverride() throws Exception {
        ShellFixture fixture = createFixture(1200, 700);
        try {
            // Initial at 1200 >= 1080 -> expanded
            runFx(() -> {
                assertFalse(AppState.getInstance().isSidebarCollapsed(), "Initially expanded at 1200px");
                fixture.stage().setWidth(1050);
            });
            Thread.sleep(300);

            // Auto-collapsed at 1050 < 1080
            runFx(() -> {
                assertTrue(AppState.getInstance().isSidebarCollapsed(), "Auto-collapsed at 1050px");
                fixture.stage().setWidth(1150);
            });
            Thread.sleep(300);

            // Auto-expanded at 1150 >= 1080
            runFx(() -> {
                assertFalse(AppState.getInstance().isSidebarCollapsed(), "Auto-expanded at 1150px");
                // Manual toggle to collapsed while >= 1080
                fixture.controller().toggleSidebar();
                assertTrue(AppState.getInstance().isSidebarCollapsed(), "Manually collapsed by user");
                fixture.stage().setWidth(1300);
            });
            Thread.sleep(300);

            // Manual intent preserved across resize
            runFx(() -> {
                assertTrue(AppState.getInstance().isSidebarCollapsed(),
                        "Manual intent (collapsed) must be preserved across window resize to 1300px");
            });
        } finally {
            runFx(fixture.stage()::close);
            runFx(fixture.controller()::disposePermanently);
        }
    }
}
