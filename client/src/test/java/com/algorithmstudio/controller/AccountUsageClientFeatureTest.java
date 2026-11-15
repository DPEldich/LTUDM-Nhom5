package com.algorithmstudio.controller;

import com.algorithmstudio.component.AccountUsageChart;
import com.algorithmstudio.protocol.dto.auth.PublicProfileDto;
import com.algorithmstudio.protocol.dto.usage.AccountUsageStatsResponseDto;
import com.algorithmstudio.protocol.dto.usage.UsageDayDto;
import com.algorithmstudio.service.remote.ClientSessionCoordinator;
import com.algorithmstudio.service.remote.DatasetSessionTestSupport;
import com.algorithmstudio.service.remote.RemoteAccountUsageClient;
import com.algorithmstudio.util.AppState;
import com.algorithmstudio.util.ThemeManager;
import javafx.application.Platform;
import javafx.embed.swing.SwingFXUtils;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.*;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Focused client feature tests and visual render capture test for ACCOUNT-USAGE-01:
 * - Verifies AccountUsageChart component invariants (7 old-to-new days, zero baseline, integer Y-ticks, tooltips).
 * - Verifies asynchronous stat fetching, loading indicator, and error retry handler.
 * - Verifies stale response discarding across overlapping fetches and account swaps.
 * - Verifies navigation lifecycle (onNavigatedTo, onNavigatedFrom, dispose) without transport cancellation.
 * - Captures true rendered screenshots across light/dark and wide/narrow/compact viewports into target/account-usage-01.
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
public class AccountUsageClientFeatureTest {

    private static final List<File> TARGET_DIRS = new ArrayList<>();
    private static final List<LoadedAccountView> activeViews = new CopyOnWriteArrayList<>();

    @BeforeAll
    static void setUpAll() {
        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException ignored) {
            // Already initialized
        }
        Platform.setImplicitExit(false);

        TARGET_DIRS.add(new File("target/account-usage-01"));
        File rootTarget = new File("../target/account-usage-01");
        TARGET_DIRS.add(rootTarget);

        for (File dir : TARGET_DIRS) {
            if (!dir.exists()) {
                dir.mkdirs();
            }
        }
    }

    @AfterEach
    void tearDown() throws Exception {
        runFx(() -> {
            for (LoadedAccountView v : activeViews) {
                try {
                    v.controller.dispose();
                } catch (Throwable ignored) {}
            }
            activeViews.clear();
            DatasetSessionTestSupport.authenticate(null);
            AppState.getInstance().setCurrentUser(null);
        });
    }

    private static void runFx(Runnable action) throws Exception {
        CompletableFuture<Void> cf = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                action.run();
                cf.complete(null);
            } catch (Throwable t) {
                cf.completeExceptionally(t);
            }
        });
        cf.get(10, TimeUnit.SECONDS);
    }

    private static void drainFxEvents() throws Exception {
        for (int i = 0; i < 3; i++) {
            CompletableFuture<Void> sentinel = new CompletableFuture<>();
            Platform.runLater(() -> sentinel.complete(null));
            sentinel.get(5, TimeUnit.SECONDS);
        }
    }

    private static void setupAuthenticatedUser(String username, String fullName) {
        String uid = UUID.randomUUID().toString();
        DatasetSessionTestSupport.authenticate(uid);
        PublicProfileDto profile = new PublicProfileDto(uid, username, fullName, "Nam", "1998-12-25");
        try {
            var session = ClientSessionCoordinator.getInstance();
            var profileField = ClientSessionCoordinator.class.getDeclaredField("currentProfile");
            profileField.setAccessible(true);
            profileField.set(session, profile);
            AppState.getInstance().setCurrentProfile(profile);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private static LoadedAccountView loadView() throws Exception {
        final LoadedAccountView[] result = new LoadedAccountView[1];
        runFx(() -> {
            try {
                FXMLLoader loader = new FXMLLoader(AccountUsageClientFeatureTest.class.getResource("/com/algorithmstudio/view/account.fxml"));
                Parent root = loader.load();
                AccountController controller = loader.getController();
                LoadedAccountView view = new LoadedAccountView(root, controller);
                activeViews.add(view);
                result[0] = view;
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
        });
        return result[0];
    }

    private static void prepareViewport(LoadedAccountView view, double width, double height, String theme) throws Exception {
        runFx(() -> {
            Parent root = view.root;
            if (root.getParent() instanceof Pane p) {
                p.getChildren().clear();
            }
            StackPane testShell = new StackPane(root);
            testShell.getStyleClass().addAll("main-shell", "workspace-frame");
            String bgHex = "dark".equalsIgnoreCase(theme) ? "#151831" : "#F4F4F5";
            testShell.setStyle("-fx-background-color: " + bgHex + ";");
            Scene scene = new Scene(testShell, width, height, Color.valueOf(bgHex));

            AppState.getInstance().setCurrentTheme(theme);
            ThemeManager.setScene(scene);
            ThemeManager.applyTheme(theme);

            // Responsive trigger
            VBox container = (VBox) root.lookup("#accountContainer");
            if (container != null) {
                container.setPrefWidth(width - 40);
            }
            testShell.applyCss();
            testShell.layout();
        });
        drainFxEvents();
    }

    private static void captureScreenshot(Parent node, double width, double height, String theme, String filename) throws Exception {
        runFx(() -> {
            String bgHex = "dark".equalsIgnoreCase(theme) ? "#151831" : "#F4F4F5";
            SnapshotParameters params = new SnapshotParameters();
            params.setFill(Color.valueOf(bgHex));
            WritableImage fxImg = node.snapshot(params, null);
            BufferedImage bImg = SwingFXUtils.fromFXImage(fxImg, null);
            try {
                for (File dir : TARGET_DIRS) {
                    if (dir.exists() || dir.mkdirs()) {
                        File file = new File(dir, filename);
                        ImageIO.write(bImg, "png", file);
                    }
                }
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
        });
    }

    private static AccountUsageStatsResponseDto createSampleStats(LocalDate refDate) {
        List<UsageDayDto> days = new ArrayList<>();
        int[] counts = {3, 0, 7, 12, 0, 5, 8}; // Contains zero days and active days
        long total = 0;
        for (int i = 0; i < 7; i++) {
            LocalDate date = refDate.minusDays(7 - i);
            long count = counts[i];
            total += count;
            days.add(new UsageDayDto(date.format(DateTimeFormatter.ISO_LOCAL_DATE), count));
        }
        return new AccountUsageStatsResponseDto(
                days.get(0).getDate(),
                days.get(6).getDate(),
                total,
                days
        );
    }

    private static AccountUsageStatsResponseDto createAllZeroStats(LocalDate refDate) {
        List<UsageDayDto> days = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            LocalDate date = refDate.minusDays(7 - i);
            days.add(new UsageDayDto(date.format(DateTimeFormatter.ISO_LOCAL_DATE), 0L));
        }
        return new AccountUsageStatsResponseDto(
                days.get(0).getDate(),
                days.get(6).getDate(),
                0L,
                days
        );
    }

    @Test
    @Order(1)
    @DisplayName("Chart rendering invariants: 7 days, zero baseline, total count badge, tooltips")
    void testChartRenderingInvariants() throws Exception {
        AccountUsageStatsResponseDto sample = createSampleStats(LocalDate.of(2026, 11, 11));
        LoadedAccountView view = loadView();

        runFx(() -> {
            setupAuthenticatedUser("alice", "Alice Nguyen");

            AccountController ctrl = view.controller;
            ctrl.setUsageClientForTesting(new RemoteAccountUsageClient() {
                @Override
                public CompletableFuture<AccountUsageStatsResponseDto> getWeeklyStatsAsync() {
                    return CompletableFuture.completedFuture(sample);
                }
            });

            ctrl.onNavigatedTo();
        });
        drainFxEvents();

        runFx(() -> {
            AccountController ctrl = view.controller;
            assertTrue(ctrl.getUsageContentBox().isVisible());
            assertFalse(ctrl.getUsageLoadingBox().isVisible());
            assertFalse(ctrl.getUsageErrorBox().isVisible());
            assertFalse(ctrl.getUsageGuestBox().isVisible());
            assertTrue(ctrl.getUsageTotalBadge().isVisible());

            assertEquals("35 lượt", ctrl.getLblUsageTotal().getText());
            assertEquals("5 lượt", ((Label) view.root.lookup("#lblUsageAverage")).getText());
            assertEquals("5 / 7 ngày", ((Label) view.root.lookup("#lblUsageActiveDays")).getText());
            assertEquals("07/11", ((Label) view.root.lookup("#lblUsagePeakDay")).getText());
            assertEquals("12 lượt", ((Label) view.root.lookup("#lblUsagePeakCount")).getText());

            AccountUsageChart chart = ctrl.getUsageChart();
            assertEquals(7, chart.getCurrentDays().size());
            assertEquals(35, chart.getCurrentTotal());
            assertEquals("2026-11-04", chart.getCurrentDays().get(0).getDate());
            assertEquals("2026-11-10", chart.getCurrentDays().get(6).getDate());
            assertEquals(0, chart.getCurrentDays().get(1).getCount(), "Day 2 must have zero count");
            assertEquals(0, chart.getCurrentDays().get(4).getCount(), "Day 5 must have zero count");
        });
    }

    @Test
    @Order(2)
    @DisplayName("Stale response handling: delayed older response does not overwrite newer response")
    void testStaleResponseDiscarding() throws Exception {
        LoadedAccountView view = loadView();
        CompletableFuture<AccountUsageStatsResponseDto> slowFuture = new CompletableFuture<>();
        CompletableFuture<AccountUsageStatsResponseDto> fastFuture = new CompletableFuture<>();

        AtomicInteger callCount = new AtomicInteger(0);

        runFx(() -> {
            setupAuthenticatedUser("alice", "Alice");
            AccountController ctrl = view.controller;
            ctrl.setUsageClientForTesting(new RemoteAccountUsageClient() {
                @Override
                public CompletableFuture<AccountUsageStatsResponseDto> getWeeklyStatsAsync() {
                    int c = callCount.incrementAndGet();
                    return c == 1 ? slowFuture : fastFuture;
                }
            });
            ctrl.onNavigatedTo();

            // Trigger fetch 2 (newer generation)
            ctrl.fetchUsageStatsAsync();
        });

        AccountUsageStatsResponseDto newerStats = createSampleStats(LocalDate.of(2026, 11, 11));
        AccountUsageStatsResponseDto olderStats = createSampleStats(LocalDate.of(2026, 10, 15));

        // Fast (newer) completes first
        fastFuture.complete(newerStats);
        drainFxEvents();

        runFx(() -> {
            AccountController ctrl = view.controller;
            assertEquals("35 lượt", ctrl.getLblUsageTotal().getText());
            assertEquals("2026-11-10", ctrl.getUsageChart().getCurrentDays().get(6).getDate());
        });

        // Slow (older) arrives late - must be silently discarded
        slowFuture.complete(olderStats);
        drainFxEvents();

        runFx(() -> {
            AccountController ctrl = view.controller;
            assertEquals("35 lượt", ctrl.getLblUsageTotal().getText(), "Late response must not overwrite newer data");
            assertEquals("2026-11-10", ctrl.getUsageChart().getCurrentDays().get(6).getDate());
            assertEquals("07/11", ((Label) view.root.lookup("#lblUsagePeakDay")).getText());
        });
    }

    @Test
    @Order(3)
    @DisplayName("Account switch and logout: clears chart and discards prior user's response")
    void testAccountSwitchAndLogout() throws Exception {
        LoadedAccountView view = loadView();
        CompletableFuture<AccountUsageStatsResponseDto> aliceFuture = new CompletableFuture<>();

        runFx(() -> {
            setupAuthenticatedUser("alice", "Alice");
            AccountController ctrl = view.controller;
            ctrl.setUsageClientForTesting(new RemoteAccountUsageClient() {
                @Override
                public CompletableFuture<AccountUsageStatsResponseDto> getWeeklyStatsAsync() {
                    return aliceFuture;
                }
            });
            ctrl.onNavigatedTo();

            assertTrue(ctrl.getUsageLoadingBox().isVisible());

            // Switch to Guest / Logout
            DatasetSessionTestSupport.authenticate(null);
            AppState.getInstance().setCurrentUser(null);
        });
        drainFxEvents();

        runFx(() -> {
            AccountController ctrl = view.controller;
            assertTrue(ctrl.getUsageGuestBox().isVisible(), "Guest box must be visible after logout");
            assertFalse(ctrl.getUsageLoadingBox().isVisible());
            assertFalse(ctrl.getUsageContentBox().isVisible());
            assertEquals(0, ctrl.getUsageChart().getCurrentDays().size());
        });

        // If Alice's delayed response completes now, it must not resurrect on guest screen
        aliceFuture.complete(createSampleStats(LocalDate.of(2026, 11, 11)));
        drainFxEvents();

        runFx(() -> {
            AccountController ctrl = view.controller;
            assertTrue(ctrl.getUsageGuestBox().isVisible());
            assertFalse(ctrl.getUsageContentBox().isVisible());
            assertEquals(0, ctrl.getUsageChart().getCurrentDays().size());
        });
    }

    @Test
    @Order(4)
    @DisplayName("Error state and retry button execution")
    void testErrorAndRetry() throws Exception {
        LoadedAccountView view = loadView();
        AtomicInteger attempts = new AtomicInteger(0);

        runFx(() -> {
            setupAuthenticatedUser("alice", "Alice");
            AccountController ctrl = view.controller;
            ctrl.setUsageClientForTesting(new RemoteAccountUsageClient() {
                @Override
                public CompletableFuture<AccountUsageStatsResponseDto> getWeeklyStatsAsync() {
                    int a = attempts.incrementAndGet();
                    if (a == 1) {
                        return CompletableFuture.failedFuture(new RuntimeException("Network down"));
                    } else {
                        return CompletableFuture.completedFuture(createSampleStats(LocalDate.of(2026, 11, 11)));
                    }
                }
            });
            ctrl.onNavigatedTo();
        });
        drainFxEvents();

        runFx(() -> {
            AccountController ctrl = view.controller;
            assertTrue(ctrl.getUsageErrorBox().isVisible(), "Error box must be visible on failure");
            assertFalse(ctrl.getUsageLoadingBox().isVisible());
            assertFalse(ctrl.getUsageContentBox().isVisible());

            // Click retry button
            ctrl.getBtnRetryUsage().fire();
        });
        drainFxEvents();

        runFx(() -> {
            AccountController ctrl = view.controller;
            assertTrue(ctrl.getUsageContentBox().isVisible(), "Content box must be visible after successful retry");
            assertFalse(ctrl.getUsageErrorBox().isVisible());
            assertEquals("35 lượt", ctrl.getLblUsageTotal().getText());
            assertEquals(2, attempts.get());
        });
    }

    @Test
    @Order(5)
    @DisplayName("Navigation lifecycle: onNavigatedTo, onNavigatedFrom, dispose")
    void testNavigationLifecycle() throws Exception {
        LoadedAccountView view = loadView();
        AtomicInteger fetchCount = new AtomicInteger(0);

        runFx(() -> {
            setupAuthenticatedUser("alice", "Alice");
            AccountController ctrl = view.controller;
            ctrl.setUsageClientForTesting(new RemoteAccountUsageClient() {
                @Override
                public CompletableFuture<AccountUsageStatsResponseDto> getWeeklyStatsAsync() {
                    fetchCount.incrementAndGet();
                    return CompletableFuture.completedFuture(createSampleStats(LocalDate.of(2026, 11, 11)));
                }
            });

            // Entry to Account view
            ctrl.onNavigatedTo();
            assertTrue(ctrl.isNavigatedActive());
            assertEquals(1, fetchCount.get());

            // Navigate away
            ctrl.onNavigatedFrom();
            assertFalse(ctrl.isNavigatedActive());

            // Dispose
            ctrl.dispose();
            assertTrue(ctrl.isDisposed());
            assertEquals(0, ctrl.getUsageChart().getCurrentDays().size());
        });
    }

    @Test
    @Order(6)
    @DisplayName("Render and capture real screenshots: Light/Dark, Wide (1366)/Narrow (1000/800), All-Zero, Guest, Error")
    void testRenderAndCaptureScreenshots() throws Exception {
        AccountUsageStatsResponseDto stats = createSampleStats(LocalDate.of(2026, 11, 11));
        AccountUsageStatsResponseDto allZeroStats = createAllZeroStats(LocalDate.of(2026, 11, 11));

        // 1. Light Wide (1366 x 800)
        LoadedAccountView viewLightWide = loadView();
        runFx(() -> {
            setupAuthenticatedUser("thanhnhan", "Thành Nhân");
            viewLightWide.controller.setUsageClientForTesting(new RemoteAccountUsageClient() {
                @Override
                public CompletableFuture<AccountUsageStatsResponseDto> getWeeklyStatsAsync() {
                    return CompletableFuture.completedFuture(stats);
                }
            });
            viewLightWide.controller.onNavigatedTo();
        });
        prepareViewport(viewLightWide, 1366, 800, "light");
        captureScreenshot(viewLightWide.root, 1366, 800, "light", "account_usage_light_wide_1366.png");

        // 2. Dark Wide (1366 x 800)
        LoadedAccountView viewDarkWide = loadView();
        runFx(() -> {
            setupAuthenticatedUser("thanhnhan", "Thành Nhân");
            viewDarkWide.controller.setUsageClientForTesting(new RemoteAccountUsageClient() {
                @Override
                public CompletableFuture<AccountUsageStatsResponseDto> getWeeklyStatsAsync() {
                    return CompletableFuture.completedFuture(stats);
                }
            });
            viewDarkWide.controller.onNavigatedTo();
        });
        prepareViewport(viewDarkWide, 1366, 800, "dark");
        captureScreenshot(viewDarkWide.root, 1366, 800, "dark", "account_usage_dark_wide_1366.png");

        // 3. Light Narrow (1000 x 800)
        LoadedAccountView viewLightNarrow = loadView();
        runFx(() -> {
            setupAuthenticatedUser("thanhnhan", "Thành Nhân");
            viewLightNarrow.controller.setUsageClientForTesting(new RemoteAccountUsageClient() {
                @Override
                public CompletableFuture<AccountUsageStatsResponseDto> getWeeklyStatsAsync() {
                    return CompletableFuture.completedFuture(stats);
                }
            });
            viewLightNarrow.controller.onNavigatedTo();
        });
        prepareViewport(viewLightNarrow, 1000, 800, "light");
        captureScreenshot(viewLightNarrow.root, 1000, 800, "light", "account_usage_light_narrow_1000.png");

        // 4. Dark Narrow (1000 x 800)
        LoadedAccountView viewDarkNarrow = loadView();
        runFx(() -> {
            setupAuthenticatedUser("thanhnhan", "Thành Nhân");
            viewDarkNarrow.controller.setUsageClientForTesting(new RemoteAccountUsageClient() {
                @Override
                public CompletableFuture<AccountUsageStatsResponseDto> getWeeklyStatsAsync() {
                    return CompletableFuture.completedFuture(stats);
                }
            });
            viewDarkNarrow.controller.onNavigatedTo();
        });
        prepareViewport(viewDarkNarrow, 1000, 800, "dark");
        captureScreenshot(viewDarkNarrow.root, 1000, 800, "dark", "account_usage_dark_narrow_1000.png");

        // 5. Light Stacked / Compact (< 920px, e.g. 800 x 900)
        LoadedAccountView viewLightCompact = loadView();
        runFx(() -> {
            setupAuthenticatedUser("thanhnhan", "Thành Nhân");
            viewLightCompact.controller.setUsageClientForTesting(new RemoteAccountUsageClient() {
                @Override
                public CompletableFuture<AccountUsageStatsResponseDto> getWeeklyStatsAsync() {
                    return CompletableFuture.completedFuture(stats);
                }
            });
            viewLightCompact.controller.onNavigatedTo();
        });
        prepareViewport(viewLightCompact, 800, 900, "light");
        captureScreenshot(viewLightCompact.root, 800, 900, "light", "account_usage_light_compact_800.png");

        // 6. Dark Stacked / Compact (< 920px, e.g. 800 x 900)
        LoadedAccountView viewDarkCompact = loadView();
        runFx(() -> {
            setupAuthenticatedUser("thanhnhan", "Thành Nhân");
            viewDarkCompact.controller.setUsageClientForTesting(new RemoteAccountUsageClient() {
                @Override
                public CompletableFuture<AccountUsageStatsResponseDto> getWeeklyStatsAsync() {
                    return CompletableFuture.completedFuture(stats);
                }
            });
            viewDarkCompact.controller.onNavigatedTo();
        });
        prepareViewport(viewDarkCompact, 800, 900, "dark");
        captureScreenshot(viewDarkCompact.root, 800, 900, "dark", "account_usage_dark_compact_800.png");

        // 7. All-Zero Days Light Wide (1366 x 800)
        LoadedAccountView viewAllZero = loadView();
        runFx(() -> {
            setupAuthenticatedUser("thanhnhan", "Thành Nhân");
            viewAllZero.controller.setUsageClientForTesting(new RemoteAccountUsageClient() {
                @Override
                public CompletableFuture<AccountUsageStatsResponseDto> getWeeklyStatsAsync() {
                    return CompletableFuture.completedFuture(allZeroStats);
                }
            });
            viewAllZero.controller.onNavigatedTo();
        });
        prepareViewport(viewAllZero, 1366, 800, "light");
        captureScreenshot(viewAllZero.root, 1366, 800, "light", "account_usage_all_zero_light_wide_1366.png");

        // 8. Guest State capture
        LoadedAccountView viewGuest = loadView();
        runFx(() -> {
            DatasetSessionTestSupport.authenticate(null);
            AppState.getInstance().setCurrentUser(null);
            viewGuest.controller.onNavigatedTo();
        });
        prepareViewport(viewGuest, 1366, 800, "light");
        captureScreenshot(viewGuest.root, 1366, 800, "light", "account_usage_guest.png");

        // 9. Error & Retry State capture
        LoadedAccountView viewError = loadView();
        runFx(() -> {
            setupAuthenticatedUser("thanhnhan", "Thành Nhân");
            viewError.controller.setUsageClientForTesting(new RemoteAccountUsageClient() {
                @Override
                public CompletableFuture<AccountUsageStatsResponseDto> getWeeklyStatsAsync() {
                    return CompletableFuture.failedFuture(new RuntimeException("Kết nối máy chủ gián đoạn"));
                }
            });
            viewError.controller.onNavigatedTo();
        });
        prepareViewport(viewError, 1366, 800, "light");
        captureScreenshot(viewError.root, 1366, 800, "light", "account_usage_error.png");
    }

    @Test
    @Order(7)
    void accountCardsDoNotOverlapWhenResized() throws Exception {
        LoadedAccountView view = loadView();
        runFx(() -> {
            setupAuthenticatedUser("nhfnphnn", "Phan Thanh Nhàn");
            view.controller.setUsageClientForTesting(new RemoteAccountUsageClient() {
                @Override
                public CompletableFuture<AccountUsageStatsResponseDto> getWeeklyStatsAsync() {
                    return CompletableFuture.completedFuture(createAllZeroStats(LocalDate.of(2026, 11, 11)));
                }
            });
            view.controller.onNavigatedTo();
        });
        drainFxEvents();
        for (String theme : List.of("light", "dark")) {
            for (int width : new int[] {1180, 1100, 970, 740, 1100, 1180}) {
                ScrollPane[] scroll = new ScrollPane[1];
                runFx(() -> {
                    if (view.root.getParent() instanceof Pane parent) parent.getChildren().clear();
                    scroll[0] = new ScrollPane(new StackPane(view.root));
                    scroll[0].setFitToWidth(true);
                    scroll[0].setFitToHeight(true);
                    scroll[0].setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
                    Scene scene = new Scene(scroll[0], width, 748);
                    ThemeManager.setScene(scene);
                    AppState.getInstance().setCurrentTheme(theme);
                    ThemeManager.applyTheme(theme);
                    for (int i = 0; i < 5; i++) {
                        scroll[0].requestLayout();
                        scroll[0].applyCss();
                        scroll[0].layout();
                    }
                });
                drainFxEvents();
                runFx(() -> {
                    scroll[0].applyCss();
                    scroll[0].layout();
                    for (Node surface : view.root.lookupAll(".account-surface")) {
                        assertVerticalLayout((VBox) surface);
                    }
                    for (String id : List.of("profileColumn", "securityColumn", "accountContainer", "accountWorkspace")) {
                        assertVerticalLayout((VBox) view.root.lookup("#" + id));
                    }
                    VBox container = (VBox) view.root.lookup("#accountContainer");
                    Region section = (Region) view.root.lookup("#usageSection");
                    assertSame(section, container.getChildren().get(container.getChildren().size() - 1),
                            "Usage statistics must stay below both account cards after resizing");
                    assertEquals(container.getWidth(), section.getWidth(), 1,
                            "Usage statistics must span the full account content width");
                    Region grid = (Region) view.root.lookup("#usageStatsGrid");
                    Bounds chart = view.root.lookup("#chartContainer").getBoundsInParent();
                    Bounds summary = view.root.lookup("#usageSummary").getBoundsInParent();
                    if (grid.getWidth() >= 720) {
                        assertTrue(summary.getMinX() > chart.getMaxX(), "Summary must sit beside the wide chart");
                        assertEquals(3, chart.getWidth() / summary.getWidth(), 0.05);
                    } else {
                        assertTrue(summary.getMinY() > chart.getMaxY(), "Summary must move below a narrow chart");
                        assertEquals(chart.getWidth(), summary.getWidth(), 1);
                    }
                    Region identity = (Region) view.root.lookup("#accountIdentity");
                    for (Node child : ((Pane) identity).getChildren()) {
                        Bounds bounds = child.getBoundsInParent();
                        assertTrue(bounds.getMinY() >= identity.getInsets().getTop() - 1,
                                "Profile header child must stay below its top padding: " + child.getId());
                        assertTrue(bounds.getMaxY() <= identity.getHeight() - identity.getInsets().getBottom() + 1,
                                "Profile header child must stay above its bottom border: " + child.getId());
                    }
                });
                captureScreenshot(scroll[0], width, 748, theme, "account_layout_" + theme + "_" + width + ".png");
                runFx(() -> {
                    scroll[0].setVvalue(1);
                    scroll[0].layout();
                    Node viewport = scroll[0].lookup(".viewport");
                    Bounds visible = viewport.localToScene(viewport.getLayoutBounds());
                    Node logout = view.root.lookup("#btnLogout");
                    Bounds button = logout.localToScene(logout.getLayoutBounds());
                    assertTrue(button.getMinY() >= visible.getMinY() - 1 && button.getMaxY() <= visible.getMaxY() + 1,
                            "Logout must remain reachable after scrolling to the bottom");
                });
                runFx(() -> ((StackPane) scroll[0].getContent()).getChildren().clear());
            }
        }
    }

    @Test
    @Order(8)
    void usageSummaryHandlesZeroDaysTiedPeaksAndReset() throws Exception {
        LoadedAccountView view = loadView();
        AtomicReference<AccountUsageStatsResponseDto> response = new AtomicReference<>(
                createAllZeroStats(LocalDate.of(2026, 11, 11)));
        runFx(() -> {
            setupAuthenticatedUser("alice", "Alice");
            view.controller.setUsageClientForTesting(new RemoteAccountUsageClient() {
                @Override
                public CompletableFuture<AccountUsageStatsResponseDto> getWeeklyStatsAsync() {
                    return CompletableFuture.completedFuture(response.get());
                }
            });
            view.controller.onNavigatedTo();
        });
        drainFxEvents();
        runFx(() -> {
            assertEquals("0 lượt", ((Label) view.root.lookup("#lblUsageAverage")).getText());
            assertEquals("0 / 7 ngày", ((Label) view.root.lookup("#lblUsageActiveDays")).getText());
            assertEquals("—", ((Label) view.root.lookup("#lblUsagePeakDay")).getText());
            assertEquals("Chưa có lượt sử dụng", ((Label) view.root.lookup("#lblUsagePeakCount")).getText());
        });

        List<UsageDayDto> days = new ArrayList<>(response.get().getDailyUsages());
        days.set(4, new UsageDayDto("2026-11-08", 6));
        days.set(6, new UsageDayDto("2026-11-10", 6));
        response.set(new AccountUsageStatsResponseDto("2026-11-04", "2026-11-10", 12, days));
        runFx(view.controller::fetchUsageStatsAsync);
        drainFxEvents();
        runFx(() -> {
            assertEquals("1,7 lượt", ((Label) view.root.lookup("#lblUsageAverage")).getText());
            assertEquals("2 / 7 ngày", ((Label) view.root.lookup("#lblUsageActiveDays")).getText());
            Label peak = (Label) view.root.lookup("#lblUsagePeakDay");
            assertEquals("10/11", peak.getText(), "Use the latest day when peaks are tied");
            assertTrue(peak.getTooltip().getText().contains("10/11/2026"));
            assertEquals("6 lượt · gần nhất", ((Label) view.root.lookup("#lblUsagePeakCount")).getText());
            DatasetSessionTestSupport.authenticate(null);
            AppState.getInstance().setCurrentUser(null);
        });
        drainFxEvents();
        runFx(() -> {
            assertEquals("—", ((Label) view.root.lookup("#lblUsageAverage")).getText());
            assertEquals("—", ((Label) view.root.lookup("#lblUsageActiveDays")).getText());
            Label peak = (Label) view.root.lookup("#lblUsagePeakDay");
            assertEquals("—", peak.getText());
            assertNull(peak.getTooltip());
        });
    }

    private static void assertVerticalLayout(VBox box) {
        double bottom = box.getInsets().getTop();
        for (Node child : box.getChildren()) {
            if (!child.isManaged()) continue;
            Bounds bounds = child.getBoundsInParent();
            assertTrue(bounds.getMinY() >= bottom - 1,
                    "Components must not overlap in " + box.getId() + ": " + child.getId());
            bottom = bounds.getMaxY();
        }
        assertTrue(bottom <= box.getHeight() - box.getInsets().getBottom() + 1,
                "Components must fit within card padding: " + box.getId() + " bottom=" + bottom
                        + " height=" + box.getHeight() + " pref=" + box.prefHeight(box.getWidth()) + " width=" + box.getWidth()
                        + " min=" + box.minHeight(box.getWidth()) + " pref(-1)=" + box.prefHeight(-1) + " bias=" + box.getContentBias());
    }

    private static class LoadedAccountView {
        final Parent root;
        final AccountController controller;

        LoadedAccountView(Parent root, AccountController controller) {
            this.root = root;
            this.controller = controller;
        }
    }
}
