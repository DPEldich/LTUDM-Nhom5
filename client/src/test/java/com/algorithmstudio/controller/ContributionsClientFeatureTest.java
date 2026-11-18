package com.algorithmstudio.controller;

import com.algorithmstudio.model.User;
import com.algorithmstudio.protocol.dto.dataset.DatasetListRequestDto;
import com.algorithmstudio.protocol.dto.dataset.DatasetListResponseDto;
import com.algorithmstudio.protocol.dto.dataset.DatasetSummaryDto;
import com.algorithmstudio.service.remote.ClientSessionCoordinator;
import com.algorithmstudio.service.remote.RemoteDatasetClient;
import com.algorithmstudio.util.AppState;
import com.algorithmstudio.util.IconHelper;
import com.algorithmstudio.util.ThemeManager;
import javafx.application.Platform;
import javafx.css.PseudoClass;
import javafx.embed.swing.SwingFXUtils;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.image.WritableImage;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Border;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.BorderStroke;
import javafx.scene.layout.BorderWidths;
import javafx.scene.layout.CornerRadii;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Paint;
import javafx.scene.paint.Stop;
import javafx.scene.shape.SVGPath;
import javafx.scene.text.Font;
import javafx.scene.text.Text;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Focused JavaFX Client tests for CONTRIBUTIONS-TABS-20261118:
 * - Single full-width shared card with inline text selectors ("Yêu thích nhiều nhất" and "Sử dụng nhiều nhất").
 * - Default selected favorite; exactly one table visible and managed at any time; no blank deselection.
 * - Skellige Italic Regular for ranks and IBM Plex Sans Regular (400) for metrics.
 * - Lightmode background matching #FAFAFB on scrollPane, viewport and workspace.
 * - Global btnRefreshAll and subtitle removed; single small header refresh button for active table only.
 * - Independent request epochs, query shape preservation, caching across tab switches and window resize.
 * - Visual captures across both selectors and themes at wide 1366x900 and narrow 1000x680.
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
public class ContributionsClientFeatureTest {

    private static final File SCREENSHOTS_DIR = new File("target/contributions-icons-01/screenshots");

    private final List<ContributionsController> activeControllers = new ArrayList<>();

    @BeforeAll
    static void setUpAll() {
        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException ignored) {
            // JavaFX runtime already initialized
        }
        Platform.setImplicitExit(false);
        if (!SCREENSHOTS_DIR.exists()) {
            SCREENSHOTS_DIR.mkdirs();
        }
        File legacyDir = new File("target/contributions-01/screenshots");
        if (!legacyDir.exists()) {
            legacyDir.mkdirs();
        }
    }

    @AfterEach
    void tearDown() throws Exception {
        runFx(() -> {
            for (ContributionsController ctrl : activeControllers) {
                ctrl.dispose();
            }
            activeControllers.clear();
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

    private static void prepareViewport(ContributionsController ctrl, Parent root, double width, double height, String theme) throws Exception {
        runFx(() -> {
            if (root.getParent() instanceof Pane p) {
                p.getChildren().clear();
            }
            StackPane testShell = new StackPane(root);
            testShell.getStyleClass().addAll("main-shell", "workspace-frame");
            String bgHex = "dark".equals(theme) ? "#151831" : "#FAFAFB";
            testShell.setStyle("-fx-background-color: " + bgHex + ";");
            Scene scene = new Scene(testShell, width, height, Color.valueOf(bgHex));
            AppState.getInstance().setCurrentTheme(theme);
            ThemeManager.setScene(scene);
            ThemeManager.applyTheme(theme);
            testShell.applyCss();
            testShell.layout();
        });
        drainFxEvents();
    }

    static class ShellFixture {
        final StackPane mainShell;
        final ScrollPane contentScrollPane;
        final StackPane contentArea;
        final Scene scene;

        ShellFixture(StackPane mainShell, ScrollPane contentScrollPane, StackPane contentArea, Scene scene) {
            this.mainShell = mainShell;
            this.contentScrollPane = contentScrollPane;
            this.contentArea = contentArea;
            this.scene = scene;
        }
    }

    private static ShellFixture createNestedShell(ContributionsController ctrl, Parent contributionsRoot, double appWidth, double appHeight, String theme) throws Exception {
        ShellFixture[] holder = new ShellFixture[1];
        runFx(() -> {
            if (contributionsRoot.getParent() instanceof Pane p) {
                p.getChildren().clear();
            }

            StackPane mainShell = new StackPane();
            mainShell.getStyleClass().add("main-shell");
            mainShell.setPrefSize(appWidth, appHeight);

            BorderPane borderPane = new BorderPane();

            // 1. Sidebar (width 248)
            VBox sidebar = new VBox();
            sidebar.getStyleClass().add("shell-sidebar");
            sidebar.setPrefWidth(248);
            sidebar.setMinWidth(248);
            sidebar.setMaxWidth(248);
            borderPane.setLeft(sidebar);

            // 2. Center
            BorderPane centerPane = new BorderPane();

            // Shell Header: 44px
            HBox header = new HBox();
            header.getStyleClass().addAll("topbar", "shell-header");
            header.setMinHeight(44);
            header.setPrefHeight(44);
            header.setMaxHeight(44);
            centerPane.setTop(header);

            // Shell Inset & Workspace Frame
            StackPane workspaceInset = new StackPane();
            workspaceInset.getStyleClass().add("workspace-inset");

            StackPane workspaceFrame = new StackPane();
            workspaceFrame.getStyleClass().add("workspace-frame");

            ScrollPane contentScrollPane = new ScrollPane();
            contentScrollPane.setId("contentScrollPane");
            contentScrollPane.setFitToWidth(true);
            contentScrollPane.setFitToHeight(true);
            contentScrollPane.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);

            StackPane contentArea = new StackPane();
            contentArea.setId("contentArea");
            contentArea.getChildren().add(contributionsRoot);

            contentScrollPane.setContent(contentArea);
            workspaceFrame.getChildren().add(contentScrollPane);
            workspaceInset.getChildren().add(workspaceFrame);
            centerPane.setCenter(workspaceInset);

            // Shell Bottom: 26px
            HBox statusBar = new HBox();
            statusBar.getStyleClass().add("status-bar");
            statusBar.setMinHeight(26);
            statusBar.setPrefHeight(26);
            statusBar.setMaxHeight(26);
            borderPane.setBottom(statusBar);

            borderPane.setCenter(centerPane);
            mainShell.getChildren().add(borderPane);

            String bgHex = "dark".equals(theme) ? "#151831" : "#FAFAFB";
            Scene scene = new Scene(mainShell, appWidth, appHeight, Color.valueOf(bgHex));
            AppState.getInstance().setCurrentTheme(theme);
            ThemeManager.setScene(scene);
            ThemeManager.applyTheme(theme);

            mainShell.applyCss();
            mainShell.layout();

            holder[0] = new ShellFixture(mainShell, contentScrollPane, contentArea, scene);
        });
        drainFxEvents();
        return holder[0];
    }

    private static File saveSnapshot(Node node, String filename, String theme) throws Exception {
        File[] result = new File[1];
        runFx(() -> {
            try {
                Parent parent = (node.getParent() != null) ? node.getParent() : (node instanceof Parent p ? p : null);
                if (parent != null) {
                    for (int i = 0; i < 4; i++) {
                        parent.applyCss();
                        parent.layout();
                    }
                }
                SnapshotParameters params = new SnapshotParameters();
                String bgHex = "dark".equals(theme) ? "#151831" : "#FAFAFB";
                params.setFill(Color.valueOf(bgHex));
                WritableImage fxImage = node.snapshot(params, null);
                BufferedImage bImg = SwingFXUtils.fromFXImage(fxImage, null);

                File targetFile = new File(SCREENSHOTS_DIR, filename);
                ImageIO.write(bImg, "png", targetFile);

                // Also copy to root target if running in submodule
                File rootIconsTarget = new File("../target/contributions-icons-01/screenshots", filename);
                if (rootIconsTarget.getParentFile().mkdirs() || rootIconsTarget.getParentFile().exists()) {
                    ImageIO.write(bImg, "png", rootIconsTarget);
                }

                File legacyTarget = new File("target/contributions-01/screenshots", filename);
                if (legacyTarget.getParentFile().mkdirs() || legacyTarget.getParentFile().exists()) {
                    ImageIO.write(bImg, "png", legacyTarget);
                }
                File rootLegacyTarget = new File("../target/contributions-01/screenshots", filename);
                if (rootLegacyTarget.getParentFile().mkdirs() || rootLegacyTarget.getParentFile().exists()) {
                    ImageIO.write(bImg, "png", rootLegacyTarget);
                }

                result[0] = targetFile;
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
        });
        return result[0];
    }

    private static List<DatasetSummaryDto> createMockItems(String sortMode, int count) {
        List<DatasetSummaryDto> list = new ArrayList<>();
        for (int i = 1; i <= count; i++) {
            long star = "TOP_STAR".equals(sortMode) ? (100 - i * 8) : (10 - i);
            long usage = "TOP_USAGE".equals(sortMode) ? (1000 - i * 75) : (50 - i * 4);
            String type = (i % 2 == 1) ? "GRAPH" : "CPU";
            String title = "Đồ thị Mạng Giao Thông & Lập Lịch Tối Ưu #" + i;
            String owner = (i == 1) ? "danang_traffic_lab" : (i == 2 ? null : "contributor_" + i);

            list.add(new DatasetSummaryDto(
                    "ds-mock-" + sortMode + "-" + i,
                    owner != null ? "user-" + i : null,
                    owner,
                    false,
                    type,
                    title,
                    "Mô tả chi tiết thuật toán cho bộ dữ liệu xếp hạng #" + i,
                    "PUBLIC",
                    1,
                    usage,
                    "2026-10-01T00:00:00Z",
                    "2026-10-07T00:00:00Z",
                    star,
                    false
            ));
        }
        return list;
    }

    private static List<DatasetSummaryDto> createMockTop10(String sortMode) {
        return createMockItems(sortMode, 10);
    }

    // =========================================================================
    // Controllable Mock Client
    // =========================================================================
    static class MockRemoteDatasetClient extends RemoteDatasetClient {
        final List<DatasetListRequestDto> capturedRequests = new CopyOnWriteArrayList<>();
        Function<DatasetListRequestDto, CompletableFuture<DatasetListResponseDto>> listHandler =
                req -> CompletableFuture.completedFuture(new DatasetListResponseDto(createMockTop10(req.getSort()), 10, 1, 10));

        MockRemoteDatasetClient() {
            super(ClientSessionCoordinator.getInstance());
        }

        @Override
        public CompletableFuture<DatasetListResponseDto> listAsync(DatasetListRequestDto request) {
            capturedRequests.add(request);
            return listHandler.apply(request);
        }
    }

    // =========================================================================
    // 1. Request Shape & Parameters Verification
    // =========================================================================
    @Test
    @Order(1)
    @DisplayName("Queries strictly adhere to type=ALL, visibility=PUBLIC, search='', page=1, pageSize=10, sorts")
    void testRequestShape() throws Exception {
        MockRemoteDatasetClient mockClient = new MockRemoteDatasetClient();

        runFx(() -> {
            ContributionsController ctrl = new ContributionsController(mockClient);
            activeControllers.add(ctrl);
            ctrl.onNavigatedTo();
        });

        drainFxEvents();

        assertEquals(2, mockClient.capturedRequests.size(), "onNavigatedTo must issue 2 ranking queries");

        DatasetListRequestDto starReq = mockClient.capturedRequests.stream()
                .filter(r -> "TOP_STAR".equals(r.getSort()))
                .findFirst()
                .orElseThrow();
        assertEquals("ALL", starReq.getType());
        assertEquals("PUBLIC", starReq.getVisibility());
        assertEquals("", starReq.getSearch());
        assertEquals(1, starReq.getPage());
        assertEquals(10, starReq.getPageSize());

        DatasetListRequestDto usageReq = mockClient.capturedRequests.stream()
                .filter(r -> "TOP_USAGE".equals(r.getSort()))
                .findFirst()
                .orElseThrow();
        assertEquals("ALL", usageReq.getType());
        assertEquals("PUBLIC", usageReq.getVisibility());
        assertEquals("", usageReq.getSearch());
        assertEquals(1, usageReq.getPage());
        assertEquals(10, usageReq.getPageSize());
    }

    // =========================================================================
    // 2. Independent Table States: Loading, Error, Empty, and Rows
    // =========================================================================
    @Test
    @Order(2)
    @DisplayName("Tables operate independently: Star failure does not break Usage success, and vice-versa")
    void testIndependentTableStates() throws Exception {
        MockRemoteDatasetClient mockClient = new MockRemoteDatasetClient();
        mockClient.listHandler = req -> {
            if ("TOP_STAR".equals(req.getSort())) {
                return CompletableFuture.failedFuture(new RuntimeException("Mạng chập chờn trên bảng star"));
            } else {
                return CompletableFuture.completedFuture(new DatasetListResponseDto(Collections.emptyList(), 0, 1, 10));
            }
        };

        FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/contributions.fxml"));
        loader.setControllerFactory(param -> new ContributionsController(mockClient));

        runFx(() -> {
            try {
                Parent root = loader.load();
                ContributionsController ctrl = loader.getController();
                activeControllers.add(ctrl);
                ctrl.onNavigatedTo();
            } catch (Exception e) {
                fail(e);
            }
        });

        drainFxEvents();

        ContributionsController ctrl = loader.getController();
        // Star table must show error state
        assertTrue(ctrl.getErrorBoxStar().isVisible());
        assertFalse(ctrl.getTableBoxStar().isVisible());
        assertFalse(ctrl.getLoadingBoxStar().isVisible());

        // Usage table must show empty state (returned 0 items)
        assertTrue(ctrl.getEmptyBoxUsage().isVisible());
        assertFalse(ctrl.getErrorBoxUsage().isVisible());
        assertFalse(ctrl.getTableBoxUsage().isVisible());
        assertFalse(ctrl.getLoadingBoxUsage().isVisible());
    }

    // =========================================================================
    // 3. Separate Request Tokens & Overlapping Refreshes
    // =========================================================================
    @Test
    @Order(3)
    @DisplayName("Refreshing Star increments only starRequestEpoch; pending Usage request resolves safely")
    void testSeparateRequestTokensOverlappingRefreshes() throws Exception {
        MockRemoteDatasetClient mockClient = new MockRemoteDatasetClient();
        CompletableFuture<DatasetListResponseDto> pendingUsage = new CompletableFuture<>();

        mockClient.listHandler = req -> {
            if ("TOP_USAGE".equals(req.getSort())) {
                return pendingUsage; // Slow usage response
            } else {
                return CompletableFuture.completedFuture(new DatasetListResponseDto(createMockTop10("TOP_STAR"), 10, 1, 10));
            }
        };

        FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/contributions.fxml"));
        loader.setControllerFactory(param -> new ContributionsController(mockClient));

        runFx(() -> {
            try {
                Parent root = loader.load();
                ContributionsController ctrl = loader.getController();
                activeControllers.add(ctrl);
                ctrl.onNavigatedTo();
            } catch (Exception e) {
                fail(e);
            }
        });

        drainFxEvents();

        ContributionsController ctrl = loader.getController();
        // Star table is rendered
        assertTrue(ctrl.getTableBoxStar().isVisible());
        // Usage table is still loading
        assertTrue(ctrl.getLoadingBoxUsage().isVisible());

        long starEpochBefore = ctrl.getStarRequestEpoch();
        long usageEpochBefore = ctrl.getUsageRequestEpoch();

        // Now trigger refresh on Star table only
        runFx(ctrl::refreshStarTable);
        drainFxEvents();

        assertEquals(starEpochBefore + 1, ctrl.getStarRequestEpoch(), "Star epoch must increment");
        assertEquals(usageEpochBefore, ctrl.getUsageRequestEpoch(), "Usage epoch must remain identical!");

        // Now slow usage response arrives
        runFx(() -> pendingUsage.complete(new DatasetListResponseDto(createMockTop10("TOP_USAGE"), 10, 1, 10)));
        drainFxEvents();

        // Usage table must successfully render without being invalidated by Star's refresh!
        assertTrue(ctrl.getTableBoxUsage().isVisible(), "Usage table must render successfully");
        assertFalse(ctrl.getLoadingBoxUsage().isVisible());
        assertEquals(10, ctrl.getRowsContainerUsage().getChildren().size());
    }

    // =========================================================================
    // 4. Stale Arrival Protection on Navigation Away / Dispose
    // =========================================================================
    @Test
    @Order(4)
    @DisplayName("Navigation away invalidates epochs; late arrival is safely ignored without errors")
    void testNavigationAwayStaleGuard() throws Exception {
        MockRemoteDatasetClient mockClient = new MockRemoteDatasetClient();
        CompletableFuture<DatasetListResponseDto> pendingStar = new CompletableFuture<>();
        mockClient.listHandler = req -> pendingStar;

        FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/contributions.fxml"));
        loader.setControllerFactory(param -> new ContributionsController(mockClient));

        runFx(() -> {
            try {
                Parent root = loader.load();
                ContributionsController ctrl = loader.getController();
                activeControllers.add(ctrl);
                ctrl.onNavigatedTo();
                // Immediately navigate away before network arrives
                ctrl.onNavigatedFrom();
            } catch (Exception e) {
                fail(e);
            }
        });

        drainFxEvents();

        ContributionsController ctrl = loader.getController();
        assertFalse(ctrl.isViewActive());

        // Late response arrives after user has navigated away
        runFx(() -> pendingStar.complete(new DatasetListResponseDto(createMockTop10("TOP_STAR"), 10, 1, 10)));
        drainFxEvents();

        // Table must NOT have rendered because view is inactive and epoch was invalidated
        assertFalse(ctrl.getTableBoxStar().isVisible(), "Late response must be dropped when navigated away");
    }

    // =========================================================================
    // 5. Initial TRIAL_CONNECTED Must Not Cancel or Duplicate In-Flight
    // =========================================================================
    @Test
    @Order(5)
    @DisplayName("Initial TRIAL_CONNECTED state change must not refetch or duplicate in-flight requests")
    void testInitialTrialConnectedDoesNotCancelOrDuplicateInFlight() throws Exception {
        MockRemoteDatasetClient mockClient = new MockRemoteDatasetClient();
        CompletableFuture<DatasetListResponseDto> pendingStar = new CompletableFuture<>();
        CompletableFuture<DatasetListResponseDto> pendingUsage = new CompletableFuture<>();
        AtomicInteger callCount = new AtomicInteger(0);

        mockClient.listHandler = req -> {
            callCount.incrementAndGet();
            return "TOP_STAR".equals(req.getSort()) ? pendingStar : pendingUsage;
        };

        FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/contributions.fxml"));
        loader.setControllerFactory(param -> new ContributionsController(mockClient));

        runFx(() -> {
            try {
                Parent root = loader.load();
                ContributionsController ctrl = loader.getController();
                activeControllers.add(ctrl);
                ctrl.onNavigatedTo();
            } catch (Exception e) {
                fail(e);
            }
        });
        drainFxEvents();

        ContributionsController ctrl = loader.getController();
        assertEquals(2, callCount.get(), "Initial navigation must launch exactly 2 requests (Star and Usage)");
        long starEpoch = ctrl.getStarRequestEpoch();
        long usageEpoch = ctrl.getUsageRequestEpoch();

        // Simulate TRIAL_CONNECTED with matching session generation
        runFx(() -> {
            try {
                Method m = ContributionsController.class.getDeclaredMethod("onSessionStateChanged", ClientSessionCoordinator.SessionState.class);
                m.setAccessible(true);
                m.invoke(ctrl, ClientSessionCoordinator.SessionState.TRIAL_CONNECTED);
            } catch (Exception e) {
                fail(e);
            }
        });
        drainFxEvents();

        // Verify requests were not duplicated and epochs were not incremented
        assertEquals(2, callCount.get(), "TRIAL_CONNECTED must not duplicate requests when already loading");
        assertEquals(starEpoch, ctrl.getStarRequestEpoch(), "Star request epoch must not change");
        assertEquals(usageEpoch, ctrl.getUsageRequestEpoch(), "Usage request epoch must not change");

        // Complete in-flight requests
        runFx(() -> {
            pendingStar.complete(new DatasetListResponseDto(createMockTop10("TOP_STAR"), 10, 1, 10));
            pendingUsage.complete(new DatasetListResponseDto(createMockTop10("TOP_USAGE"), 10, 1, 10));
        });
        drainFxEvents();

        assertTrue(ctrl.getTableBoxStar().isVisible());
        assertTrue(ctrl.getTableBoxUsage().isVisible());
    }

    // =========================================================================
    // 6. Session Disconnect and Dispose Guard Against Stale Responses
    // =========================================================================
    @Test
    @Order(6)
    @DisplayName("Session disconnect and dispose invalidate epochs so late network responses are safely dropped")
    void testSessionDisconnectAndDisposeDropLateResponses() throws Exception {
        MockRemoteDatasetClient mockClient = new MockRemoteDatasetClient();
        CompletableFuture<DatasetListResponseDto> pendingStar = new CompletableFuture<>();
        mockClient.listHandler = req -> pendingStar;

        FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/contributions.fxml"));
        loader.setControllerFactory(param -> new ContributionsController(mockClient));

        runFx(() -> {
            try {
                Parent root = loader.load();
                ContributionsController ctrl = loader.getController();
                activeControllers.add(ctrl);
                ctrl.onNavigatedTo();
            } catch (Exception e) {
                fail(e);
            }
        });
        drainFxEvents();

        ContributionsController ctrl = loader.getController();

        // Simulate Session DISCONNECTED
        runFx(() -> {
            try {
                Method m = ContributionsController.class.getDeclaredMethod("onSessionStateChanged", ClientSessionCoordinator.SessionState.class);
                m.setAccessible(true);
                m.invoke(ctrl, ClientSessionCoordinator.SessionState.DISCONNECTED);
            } catch (Exception e) {
                fail(e);
            }
        });
        drainFxEvents();

        // Both tables show disconnected error state
        assertTrue(ctrl.getErrorBoxStar().isVisible());
        assertFalse(ctrl.getTableBoxStar().isVisible());

        // Late response arrives after disconnect
        runFx(() -> pendingStar.complete(new DatasetListResponseDto(createMockTop10("TOP_STAR"), 10, 1, 10)));
        drainFxEvents();

        // Stale result must not be rendered
        assertFalse(ctrl.getTableBoxStar().isVisible(), "Late response after disconnect must be dropped");

        // Dispose
        runFx(ctrl::dispose);
        assertTrue(ctrl.isDisposed());
    }

    // =========================================================================
    // 7. Synchronous RuntimeException in listAsync Shows Error Per Table
    // =========================================================================
    @Test
    @Order(7)
    @DisplayName("Synchronous RuntimeException in listAsync displays error in that table while other table succeeds")
    void testSynchronousListAsyncExceptionDisplaysPerTableError() throws Exception {
        MockRemoteDatasetClient mockClient = new MockRemoteDatasetClient();
        mockClient.listHandler = req -> {
            if ("TOP_STAR".equals(req.getSort())) {
                throw new RuntimeException("Lỗi IO đồng bộ từ transport");
            } else {
                return CompletableFuture.completedFuture(new DatasetListResponseDto(createMockTop10("TOP_USAGE"), 10, 1, 10));
            }
        };

        FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/contributions.fxml"));
        loader.setControllerFactory(param -> new ContributionsController(mockClient));

        runFx(() -> {
            try {
                Parent root = loader.load();
                ContributionsController ctrl = loader.getController();
                activeControllers.add(ctrl);
                ctrl.onNavigatedTo();
            } catch (Exception e) {
                fail(e);
            }
        });
        drainFxEvents();

        ContributionsController ctrl = loader.getController();
        // Star table threw synchronously -> error state displayed
        assertTrue(ctrl.getErrorBoxStar().isVisible(), "Star table must show error state on synchronous exception");
        assertFalse(ctrl.getTableBoxStar().isVisible());
        assertFalse(ctrl.getLoadingBoxStar().isVisible());

        // Usage table succeeded -> rendered table
        assertTrue(ctrl.getTableBoxUsage().isVisible(), "Usage table must succeed and render independently");
        assertFalse(ctrl.getErrorBoxUsage().isVisible());
        assertFalse(ctrl.getLoadingBoxUsage().isVisible());
        assertEquals(10, ctrl.getRowsContainerUsage().getChildren().size());
    }

    // =========================================================================
    // 8. Visual Capture & Anti-Clipping Geometry (Both Selectors, Both Themes, Wide & Narrow)
    // =========================================================================
    @Test
    @Order(8)
    @DisplayName("Visual verification across both selectors in light/dark and wide/narrow viewports")
    void testVisualCapturesAndGeometry() throws Exception {
        MockRemoteDatasetClient mockClient = new MockRemoteDatasetClient();
        mockClient.listHandler = req -> CompletableFuture.completedFuture(
                new DatasetListResponseDto(createMockTop10(req.getSort()), 10, 1, 10)
        );

        FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/contributions.fxml"));
        loader.setControllerFactory(param -> new ContributionsController(mockClient));

        Parent[] rootHolder = new Parent[1];
        ContributionsController[] ctrlHolder = new ContributionsController[1];

        runFx(() -> {
            try {
                rootHolder[0] = loader.load();
                ctrlHolder[0] = loader.getController();
                activeControllers.add(ctrlHolder[0]);
                ctrlHolder[0].onNavigatedTo();
            } catch (Exception e) {
                fail(e);
            }
        });

        drainFxEvents();

        Parent root = rootHolder[0];
        ContributionsController ctrl = ctrlHolder[0];

        // Ensure default favorite selection
        assertTrue(ctrl.isFavoriteTabSelected(), "Default tab must be Favorite");
        assertFalse(ctrl.isUsageTabSelected());
        assertTrue(ctrl.getContentAreaStar().isVisible());
        assertTrue(ctrl.getContentAreaStar().isManaged());
        assertFalse(ctrl.getContentAreaUsage().isVisible());
        assertFalse(ctrl.getContentAreaUsage().isManaged());

        // Verify global top-right Làm mới button and subtitle are removed
        assertNull(ctrl.getWorkspaceRoot().lookup("#btnRefreshAll"), "Global btnRefreshAll must be removed");
        assertNull(ctrl.getWorkspaceRoot().lookup(".contributions-subtitle"), "Global subtitle must be removed");

        // 1. Light Wide (1366x900) - Both Selectors
        prepareViewport(ctrl, root, 1366, 900, "light");
        runFx(ctrl::selectFavoriteTab);
        File lightWideFav = saveSnapshot(root.getParent(), "contributions-light-wide-1366x900.png", "light");
        assertTrue(lightWideFav.exists() && lightWideFav.length() > 0);
        BufferedImage imgLightWide = ImageIO.read(lightWideFav);
        assertEquals(1366, imgLightWide.getWidth());
        assertEquals(900, imgLightWide.getHeight());

        runFx(ctrl::selectUsageTab);
        File lightWideUsage = saveSnapshot(root.getParent(), "contributions-usage-light-wide-1366x900.png", "light");
        assertTrue(lightWideUsage.exists() && lightWideUsage.length() > 0);
        runFx(ctrl::selectFavoriteTab);

        // 2. Light Narrow (1000x680) - Both Selectors
        prepareViewport(ctrl, root, 1000, 680, "light");
        runFx(ctrl::selectFavoriteTab);
        File lightNarrowFav = saveSnapshot(root.getParent(), "contributions-light-narrow-1000x680.png", "light");
        assertTrue(lightNarrowFav.exists() && lightNarrowFav.length() > 0);
        BufferedImage imgLightNarrow = ImageIO.read(lightNarrowFav);
        assertEquals(1000, imgLightNarrow.getWidth());
        assertEquals(680, imgLightNarrow.getHeight());

        runFx(ctrl::selectUsageTab);
        File lightNarrowUsage = saveSnapshot(root.getParent(), "contributions-usage-light-narrow-1000x680.png", "light");
        assertTrue(lightNarrowUsage.exists() && lightNarrowUsage.length() > 0);
        runFx(ctrl::selectFavoriteTab);

        // 3. Dark Wide (1366x900) - Both Selectors
        prepareViewport(ctrl, root, 1366, 900, "dark");
        runFx(ctrl::selectFavoriteTab);
        File darkWideFav = saveSnapshot(root.getParent(), "contributions-dark-wide-1366x900.png", "dark");
        assertTrue(darkWideFav.exists() && darkWideFav.length() > 0);
        BufferedImage imgDarkWide = ImageIO.read(darkWideFav);
        assertEquals(1366, imgDarkWide.getWidth());
        assertEquals(900, imgDarkWide.getHeight());

        runFx(ctrl::selectUsageTab);
        File darkWideUsage = saveSnapshot(root.getParent(), "contributions-usage-dark-wide-1366x900.png", "dark");
        assertTrue(darkWideUsage.exists() && darkWideUsage.length() > 0);
        runFx(ctrl::selectFavoriteTab);

        // 4. Dark Narrow (1000x680) - Both Selectors
        prepareViewport(ctrl, root, 1000, 680, "dark");
        runFx(ctrl::selectFavoriteTab);
        File darkNarrowFav = saveSnapshot(root.getParent(), "contributions-dark-narrow-1000x680.png", "dark");
        assertTrue(darkNarrowFav.exists() && darkNarrowFav.length() > 0);
        BufferedImage imgDarkNarrow = ImageIO.read(darkNarrowFav);
        assertEquals(1000, imgDarkNarrow.getWidth());
        assertEquals(680, imgDarkNarrow.getHeight());

        runFx(ctrl::selectUsageTab);
        File darkNarrowUsage = saveSnapshot(root.getParent(), "contributions-usage-dark-narrow-1000x680.png", "dark");
        assertTrue(darkNarrowUsage.exists() && darkNarrowUsage.length() > 0);
        runFx(ctrl::selectFavoriteTab);

        // Prepare wide light mode for geometric alignment assertions
        prepareViewport(ctrl, root, 1366, 900, "light");
        runFx(ctrl::selectFavoriteTab);

        // Verify shared card geometry
        VBox card = ctrl.getSharedCard();
        assertNotNull(card, "Shared card must exist");
        assertTrue(card.getWidth() > 0, "Shared card width must be positive");

        // Assert 10 rows in both containers
        assertEquals(10, ctrl.getRowsContainerStar().getChildren().size());
        assertEquals(10, ctrl.getRowsContainerUsage().getChildren().size());

        // Verify Star Row geometry (tested while Star table is active)
        HBox top1StarRow = (HBox) ctrl.getRowsContainerStar().getChildren().get(0);
        assertEquals(4, top1StarRow.getChildren().size(), "Star row must have exactly 4 columns");

        Label top1StarRank = (Label) top1StarRow.getChildren().get(0);
        assertEquals("1", top1StarRank.getText());
        assertEquals("Skellige Italic Regular", top1StarRank.getFont().getFamily(), "Rank font family must be Skellige Italic Regular");
        assertEquals(22.0, top1StarRank.getFont().getSize(), 0.01);
        assertEquals(Color.web("#947031"), top1StarRank.getTextFill(), "Rank color must be light muted gold #947031");

        HBox top1TitleCell = (HBox) top1StarRow.getChildren().get(1);
        Label top1TypeLbl = (Label) top1StarRow.getChildren().get(2);
        Label top1StarStat = (Label) top1StarRow.getChildren().get(3);
        assertTrue(top1StarStat.getFont().getFamily().toLowerCase().contains("plex"), "Stat font family must be IBM Plex Sans");
        assertEquals("Regular", top1StarStat.getFont().getStyle(), "Stat font style must be Regular (400)");

        // Verify Column Header X-alignment with Star Row Cells
        HBox headerStar = (HBox) ctrl.getTableBoxStar().getChildren().get(0);
        assertEquals(4, headerStar.getChildren().size());
        assertEquals(((Label) headerStar.getChildren().get(0)).getLayoutX(), top1StarRank.getLayoutX(), 2.0);
        assertEquals(((Label) headerStar.getChildren().get(1)).getLayoutX(), top1TitleCell.getLayoutX(), 2.0);
        assertEquals(((Label) headerStar.getChildren().get(2)).getLayoutX(), top1TypeLbl.getLayoutX(), 2.0);
        assertEquals(((Label) headerStar.getChildren().get(3)).getLayoutX(), top1StarStat.getLayoutX(), 2.0);
        assertTrue(top1StarStat.getLayoutX() + top1StarStat.getWidth() <= card.getWidth(), "Stat cell must be within card bounds");

        // Switch to Usage tab to verify Usage geometry
        runFx(ctrl::selectUsageTab);
        HBox top1UsageRow = (HBox) ctrl.getRowsContainerUsage().getChildren().get(0);
        assertEquals(4, top1UsageRow.getChildren().size(), "Usage row must have exactly 4 columns");

        Label top1UsageRank = (Label) top1UsageRow.getChildren().get(0);
        HBox top1UsageTitleCell = (HBox) top1UsageRow.getChildren().get(1);
        Label top1UsageTypeLbl = (Label) top1UsageRow.getChildren().get(2);
        Label top1UsageStat = (Label) top1UsageRow.getChildren().get(3);

        HBox headerUsage = (HBox) ctrl.getTableBoxUsage().getChildren().get(0);
        assertEquals(4, headerUsage.getChildren().size());
        assertEquals(((Label) headerUsage.getChildren().get(0)).getLayoutX(), top1UsageRank.getLayoutX(), 2.0);
        assertEquals(((Label) headerUsage.getChildren().get(1)).getLayoutX(), top1UsageTitleCell.getLayoutX(), 2.0);
        assertEquals(((Label) headerUsage.getChildren().get(2)).getLayoutX(), top1UsageTypeLbl.getLayoutX(), 2.0);
        assertEquals(((Label) headerUsage.getChildren().get(3)).getLayoutX(), top1UsageStat.getLayoutX(), 2.0);
        assertTrue(top1UsageStat.getLayoutX() + top1UsageStat.getWidth() <= card.getWidth(), "Usage stat cell must be within card bounds");

        // Switch back to Favorite tab
        runFx(ctrl::selectFavoriteTab);

        // Verify refresh buttons
        assertEquals(14.0, ((StackPane) ctrl.getBtnRefreshStar().getGraphic()).getPrefWidth(), 0.1);
        assertEquals(14.0, ((StackPane) ctrl.getBtnRefreshUsage().getGraphic()).getPrefWidth(), 0.1);

        // Compact error & empty-state capture
        runFx(() -> {
            try {
                Method showError = ContributionsController.class.getDeclaredMethod("showErrorState",
                        VBox.class, Label.class, VBox.class, VBox.class, VBox.class, Throwable.class);
                showError.setAccessible(true);
                showError.invoke(ctrl, ctrl.getErrorBoxStar(), ctrl.getWorkspaceRoot().lookup("#lblErrorStar"),
                        ctrl.getLoadingBoxStar(), ctrl.getEmptyBoxStar(), ctrl.getTableBoxStar(),
                        new RuntimeException("Lỗi kết nối máy chủ mô phỏng"));

                Method showEmpty = ContributionsController.class.getDeclaredMethod("showEmptyState",
                        VBox.class, VBox.class, VBox.class, VBox.class);
                showEmpty.setAccessible(true);
                showEmpty.invoke(ctrl, ctrl.getEmptyBoxUsage(), ctrl.getLoadingBoxUsage(), ctrl.getErrorBoxUsage(), ctrl.getTableBoxUsage());
            } catch (Exception e) {
                fail(e);
            }
        });
        drainFxEvents();

        Node errIcon = ctrl.getErrorBoxStar().lookup(".contributions-error-icon");
        assertNotNull(errIcon, "Error icon must exist");
        assertEquals(32.0, ((StackPane) errIcon).getPrefWidth(), 0.1);

        Node emptyIcon = ctrl.getEmptyBoxUsage().lookup(".contributions-empty-icon");
        assertNotNull(emptyIcon, "Empty icon must exist");
        assertEquals(32.0, ((StackPane) emptyIcon).getPrefWidth(), 0.1);

        File statesFile = saveSnapshot(ctrl.getSharedCard(), "contributions-states-compact.png", "light");
        assertTrue(statesFile.exists() && statesFile.length() > 0, "States compact screenshot must exist");

        // Sidebar nav icon check & capture
        Button[] navBtnHolder = new Button[1];
        runFx(() -> {
            Button navBtn = new Button("Cống hiến");
            navBtn.setId("btnNavContributions");
            navBtn.getStyleClass().addAll("nav-button", "nav-button-active");
            Node navIcon = IconHelper.createIcon("trophy", 23, "icon");
            navBtn.setGraphic(navIcon);
            navBtnHolder[0] = navBtn;

            StackPane navShell = new StackPane(navBtn);
            navShell.getStyleClass().add("shell-sidebar");
            navShell.setStyle("-fx-background-color: #E9EBEF; -fx-padding: 12px;");
            Scene navScene = new Scene(navShell, 220, 60);
            ThemeManager.setScene(navScene);
            ThemeManager.applyTheme("light");
            navShell.applyCss();
            navShell.layout();
        });
        drainFxEvents();

        Button navBtn = navBtnHolder[0];
        Node navGraphic = navBtn.getGraphic();
        assertNotNull(navGraphic);
        assertEquals(23.0, ((StackPane) navGraphic).getPrefWidth(), 0.1);

        File navFile = saveSnapshot(navBtn.getParent(), "contributions-nav-icon.png", "light");
        assertTrue(navFile.exists() && navFile.length() > 0);
    }

    // =========================================================================
    // 9. Nested Shell Geometry Regression: Viewport Coverage & Reachable Last Row
    // =========================================================================
    @Test
    @Order(9)
    @DisplayName("Nested shell embedding: background fills viewport when short, reachable last row when long")
    void testNestedShellGeometryAndReachableBottom() throws Exception {
        // Case A: Few rows (2 rows per table) in standard 1366x866 shell
        MockRemoteDatasetClient shortClient = new MockRemoteDatasetClient();
        shortClient.listHandler = req -> CompletableFuture.completedFuture(
                new DatasetListResponseDto(createMockItems(req.getSort(), 2), 2, 1, 10)
        );

        FXMLLoader shortLoader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/contributions.fxml"));
        shortLoader.setControllerFactory(param -> new ContributionsController(shortClient));

        Parent[] shortRootHolder = new Parent[1];
        ContributionsController[] shortCtrlHolder = new ContributionsController[1];

        runFx(() -> {
            try {
                shortRootHolder[0] = shortLoader.load();
                shortCtrlHolder[0] = shortLoader.getController();
                activeControllers.add(shortCtrlHolder[0]);
                shortCtrlHolder[0].onNavigatedTo();
            } catch (Exception e) {
                fail(e);
            }
        });
        drainFxEvents();

        Parent shortRoot = shortRootHolder[0];
        ContributionsController shortCtrl = shortCtrlHolder[0];

        ShellFixture shortShell = createNestedShell(shortCtrl, shortRoot, 1366, 866, "light");
        drainFxEvents();

        assertEquals(2, shortCtrl.getRowsContainerStar().getChildren().size(), "Star table must have exactly 2 rows");
        assertEquals(2, shortCtrl.getRowsContainerUsage().getChildren().size(), "Usage table must have exactly 2 rows");
        assertTrue(shortCtrl.getScrollPane().isFitToHeight(), "Contributions ScrollPane must have fitToHeight=true");

        runFx(() -> {
            Node outerViewport = shortShell.contentScrollPane.lookup(".viewport");
            assertNotNull(outerViewport);
            Node innerViewport = shortCtrl.getScrollPane().lookup(".viewport");
            assertNotNull(innerViewport);

            Bounds outerBounds = outerViewport.localToScene(outerViewport.getBoundsInLocal());
            Bounds innerBounds = innerViewport.localToScene(innerViewport.getBoundsInLocal());

            double topInset = shortCtrl.getScrollPane().snappedTopInset();
            double bottomInset = shortCtrl.getScrollPane().snappedBottomInset();
            double expectedInnerHeight = outerBounds.getHeight() - (topInset + bottomInset);

            assertEquals(expectedInnerHeight, innerBounds.getHeight(), 1.0);
            double workspaceHeight = shortCtrl.getWorkspaceRoot().getHeight();
            assertTrue(workspaceHeight >= innerBounds.getHeight() - 1.0);
            assertTrue(workspaceHeight <= innerBounds.getHeight() + 1.0);
            assertEquals(0.0, shortCtrl.getScrollPane().getVvalue(), 0.001);
        });

        File fewRowsFile = saveSnapshot(shortShell.mainShell, "contributions-nested-shell-few-rows-fixed-bottom.png", "light");
        assertTrue(fewRowsFile.exists() && fewRowsFile.length() > 0);

        // Case B: 10 rows in reduced/narrow viewport (1000x680 shell)
        MockRemoteDatasetClient longClient = new MockRemoteDatasetClient();
        longClient.listHandler = req -> CompletableFuture.completedFuture(
                new DatasetListResponseDto(createMockTop10(req.getSort()), 10, 1, 10)
        );

        FXMLLoader longLoader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/contributions.fxml"));
        longLoader.setControllerFactory(param -> new ContributionsController(longClient));

        Parent[] longRootHolder = new Parent[1];
        ContributionsController[] longCtrlHolder = new ContributionsController[1];

        runFx(() -> {
            try {
                longRootHolder[0] = longLoader.load();
                longCtrlHolder[0] = longLoader.getController();
                activeControllers.add(longCtrlHolder[0]);
                longCtrlHolder[0].onNavigatedTo();
            } catch (Exception e) {
                fail(e);
            }
        });
        drainFxEvents();

        Parent longRoot = longRootHolder[0];
        ContributionsController longCtrl = longCtrlHolder[0];

        ShellFixture narrowShell = createNestedShell(longCtrl, longRoot, 1000, 680, "light");
        drainFxEvents();

        assertEquals(10, longCtrl.getRowsContainerStar().getChildren().size());
        assertEquals(10, longCtrl.getRowsContainerUsage().getChildren().size());

        // Scroll to the bottom and verify last row reachable
        runFx(() -> {
            longCtrl.getScrollPane().setVvalue(1.0);
            narrowShell.mainShell.applyCss();
            narrowShell.mainShell.layout();
        });
        drainFxEvents();

        runFx(() -> {
            narrowShell.mainShell.applyCss();
            narrowShell.mainShell.layout();

            Node innerViewport = longCtrl.getScrollPane().lookup(".viewport");
            assertNotNull(innerViewport);
            Node outerViewport = narrowShell.contentScrollPane.lookup(".viewport");
            assertNotNull(outerViewport);

            HBox lastRow = (HBox) longCtrl.getRowsContainerStar().getChildren().get(9);
            assertTrue(lastRow.getHeight() > 25.0);

            Bounds innerViewportBounds = innerViewport.localToScene(innerViewport.getBoundsInLocal());
            Bounds lastRowBounds = lastRow.localToScene(lastRow.getBoundsInLocal());

            assertTrue(lastRowBounds.getMinY() >= innerViewportBounds.getMinY() - 1.0,
                    "Last row top must lie within inner viewport");
            assertTrue(lastRowBounds.getMaxY() <= innerViewportBounds.getMaxY() + 1.0,
                    "Last row bottom must lie within inner viewport");
        });

        File scrolledBottomFile = saveSnapshot(narrowShell.mainShell, "contributions-nested-shell-stacked-scrolled-bottom.png", "light");
        assertTrue(scrolledBottomFile.exists() && scrolledBottomFile.length() > 0);
    }

    // =========================================================================
    // 10. Readability, Typography and Header Underline Across Themes & Widths
    // =========================================================================
    @Test
    @Order(10)
    @DisplayName("Ranking text remains readable and columns fit across both themes and viewports")
    void testRankingReadabilityAndLayoutBoundary() throws Exception {
        FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/contributions.fxml"));
        Parent[] root = new Parent[1];
        runFx(() -> {
            try { root[0] = loader.load(); }
            catch (IOException e) { throw new RuntimeException(e); }
            ContributionsController ctrl = loader.getController();
            activeControllers.add(ctrl);
            ctrl.renderStarRows(createMockTop10("TOP_STAR"));
            ctrl.getLoadingBoxStar().setVisible(false);
            ctrl.getLoadingBoxStar().setManaged(false);
            ctrl.getTableBoxStar().setVisible(true);
            ctrl.getTableBoxStar().setManaged(true);
        });
        ContributionsController ctrl = loader.getController();
        for (String theme : List.of("light", "dark")) {
            for (double width : new double[]{720, 1000, 1200, 1366}) {
                prepareViewport(ctrl, root[0], width, 900, theme);
                runFx(() -> {
                    // Check underline on selectors:
                    // Selected selector: bottom border 1px, top/left/right 0px
                    // Inactive selector: bottom border 0px
                    ToggleButton selectedTab = ctrl.getTabFavorite().isSelected() ? ctrl.getTabFavorite() : ctrl.getTabUsage();
                    ToggleButton inactiveTab = ctrl.getTabFavorite().isSelected() ? ctrl.getTabUsage() : ctrl.getTabFavorite();

                    assertNotNull(selectedTab.getBorder(), "Selected selector must have border");
                    BorderStroke selStroke = selectedTab.getBorder().getStrokes().get(0);
                    BorderWidths selBw = selStroke.getWidths();
                    assertEquals(1.0, selBw.getBottom(), 0.01, "Selected selector must have exactly 1px bottom underline");
                    assertEquals(0.0, selBw.getTop(), 0.01);
                    assertEquals(0.0, selBw.getLeft(), 0.01);
                    assertEquals(0.0, selBw.getRight(), 0.01);
                    Color expectedUnderline = "dark".equals(theme) ? Color.web("#46516F") : Color.web("#DCE2EE");
                    assertEquals(expectedUnderline, selStroke.getBottomStroke(), "Bottom stroke must be -ranking-border in " + theme);

                    if (inactiveTab.getBorder() != null && !inactiveTab.getBorder().getStrokes().isEmpty()) {
                        BorderWidths inactBw = inactiveTab.getBorder().getStrokes().get(0).getWidths();
                        assertEquals(0.0, inactBw.getBottom(), 0.01, "Inactive selector must have 0px bottom border");
                    }

                    // Column header row
                    HBox header = (HBox) ctrl.getTableBoxStar().getChildren().get(0);
                    assertEquals(4, header.getChildren().size());
                    BorderWidths headerBw = header.getBorder().getStrokes().get(0).getWidths();
                    assertEquals(1.0, headerBw.getBottom(), 0.01, "Header must have SINGLE 1px bottom separator");

                    // Card border: width 0
                    VBox card = ctrl.getSharedCard();
                    if (card.getBorder() != null && !card.getBorder().getStrokes().isEmpty()) {
                        BorderWidths cardBw = card.getBorder().getStrokes().get(0).getWidths();
                        assertEquals(0.0, cardBw.getTop(), 0.01);
                        assertEquals(0.0, cardBw.getRight(), 0.01);
                        assertEquals(0.0, cardBw.getBottom(), 0.01);
                        assertEquals(0.0, cardBw.getLeft(), 0.01);
                    }

                    for (Node node : header.getChildren()) {
                        Label label = (Label) node;
                        Text fullText = new Text(label.getText());
                        fullText.setFont(label.getFont());
                        assertTrue(fullText.getLayoutBounds().getWidth() <= label.getWidth() + 1,
                                () -> "Clipped column header: " + label.getText());
                        assertReadable(label, header);
                    }

                    for (Node node : ctrl.getRowsContainerStar().getChildren()) {
                        HBox row = (HBox) node;
                        assertEquals(4, row.getChildren().size());

                        Label rank = (Label) row.getChildren().get(0);
                        HBox titleCell = (HBox) row.getChildren().get(1);
                        StackPane avatar = (StackPane) titleCell.getChildren().get(0);
                        Label avatarText = (Label) avatar.getChildren().get(0);
                        VBox vBox = (VBox) titleCell.getChildren().get(1);
                        Label title = (Label) vBox.getChildren().get(0);
                        Label author = (Label) vBox.getChildren().get(1);
                        Label type = (Label) row.getChildren().get(2);
                        Label stat = (Label) row.getChildren().get(3);

                        assertEquals(16.0, stat.getFont().getSize(), 0.01, "Metric font must be 16px");
                        Text renderedStat = (Text) stat.lookup(".text");
                        assertNotNull(renderedStat);
                        Bounds statCell = stat.localToScene(stat.getLayoutBounds());
                        Bounds statText = renderedStat.localToScene(renderedStat.getLayoutBounds());
                        assertEquals(statCell.getCenterX(), statText.getCenterX(), 1.0, "Metric text must be centered horizontally");
                        assertEquals(statCell.getCenterY(), statText.getCenterY(), 1.0, "Metric text must be centered vertically");

                        // Skellige for rank, IBM Plex Sans for stat
                        assertEquals("Skellige Italic Regular", rank.getFont().getFamily(), "Rank font family must be Skellige Italic Regular");
                        assertEquals(22.0, rank.getFont().getSize(), 0.01);
                        Color expectedRankColor = "dark".equals(theme) ? Color.web("#D8BF86") : Color.web("#947031");
                        assertEquals(expectedRankColor, rank.getTextFill(), "Rank color must match muted gold in " + theme);

                        assertTrue(stat.getFont().getFamily().toLowerCase().contains("plex"), "Stat font family must be IBM Plex Sans");
                        assertEquals("Regular", stat.getFont().getStyle());
                        assertEquals("Google Sans", title.getFont().getFamily());
                        assertEquals("Google Sans", author.getFont().getFamily());

                        assertReadable(title, row);
                        assertReadable(author, row);
                        assertReadable(type, row);
                        assertReadable(rank, row);
                        assertReadable(stat, row);
                        assertReadable(avatarText, avatar);
                    }
                });
            }
        }
    }

    private static void assertReadable(Label label, Region surface) {
        assertTrue(label.getTextFill() instanceof Color, "Label textFill must be a Color");
        Color foreground = (Color) label.getTextFill();

        List<Node> chain = new ArrayList<>();
        Node curr = surface;
        while (curr != null) {
            chain.add(0, curr);
            curr = curr.getParent();
        }

        assertNotNull(surface.getScene(), "Surface must be attached to a scene");
        assertTrue(surface.getScene().getFill() instanceof Color, "Scene fill must be a solid Color");
        Color base = (Color) surface.getScene().getFill();

        for (int i = 0; i < chain.size() - 1; i++) {
            Node n = chain.get(i);
            if (n instanceof Region r && r.getBackground() != null) {
                for (javafx.scene.layout.BackgroundFill bf : r.getBackground().getFills()) {
                    Paint p = bf.getFill();
                    if (p instanceof Color c) {
                        base = composite(c, base);
                    } else if (p instanceof LinearGradient lg) {
                        for (Stop stop : lg.getStops()) {
                            base = composite(stop.getColor(), base);
                        }
                    } else if (p != null) {
                        fail("Unknown Paint type on ancestor: " + p.getClass().getName());
                    }
                }
            }
        }

        List<Color> backgroundsToTest = new ArrayList<>();
        if (surface.getBackground() != null && !surface.getBackground().getFills().isEmpty()) {
            for (javafx.scene.layout.BackgroundFill bf : surface.getBackground().getFills()) {
                Paint p = bf.getFill();
                if (p instanceof Color c) {
                    backgroundsToTest.add(composite(c, base));
                } else if (p instanceof LinearGradient lg) {
                    for (Stop stop : lg.getStops()) {
                        backgroundsToTest.add(composite(stop.getColor(), base));
                    }
                } else if (p != null) {
                    fail("Unknown Paint type on surface: " + p.getClass().getName());
                }
            }
        } else {
            backgroundsToTest.add(base);
        }

        for (Color bg : backgroundsToTest) {
            double a = luminance(foreground);
            double b = luminance(bg);
            double contrast = (Math.max(a, b) + 0.05) / (Math.min(a, b) + 0.05);
            assertTrue(contrast >= 4.5,
                    () -> String.format("Text '%s' (fg=%s) contrast against bg=%s is %.2f (expected >= 4.5)",
                            label.getText(), foreground, bg, contrast));
        }
    }

    private static Color composite(Color top, Color bottom) {
        double a = top.getOpacity();
        if (a <= 0.0) {
            return bottom;
        }
        if (a >= 1.0) {
            return top;
        }
        double r = a * top.getRed() + (1.0 - a) * bottom.getRed();
        double g = a * top.getGreen() + (1.0 - a) * bottom.getGreen();
        double b = a * top.getBlue() + (1.0 - a) * bottom.getBlue();
        return new Color(
                Math.min(1.0, Math.max(0.0, r)),
                Math.min(1.0, Math.max(0.0, g)),
                Math.min(1.0, Math.max(0.0, b)),
                1.0
        );
    }

    private static double luminance(Color color) {
        double[] channels = {color.getRed(), color.getGreen(), color.getBlue()};
        for (int i = 0; i < channels.length; i++) {
            double c = channels[i];
            channels[i] = c <= 0.04045 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
        }
        return channels[0] * 0.2126 + channels[1] * 0.7152 + channels[2] * 0.0722;
    }

    // =========================================================================
    // 11. Author Initials Derivation
    // =========================================================================
    @Test
    @Order(11)
    @DisplayName("Design Acceptance: Author initials derivation logic")
    void testAuthorInitialsDerivation() {
        assertEquals("HT", ContributionsController.deriveAuthorInitials(null));
        assertEquals("HT", ContributionsController.deriveAuthorInitials(""));
        assertEquals("HT", ContributionsController.deriveAuthorInitials("   "));
        assertEquals("HT", ContributionsController.deriveAuthorInitials("Hệ thống"));
        assertEquals("AD", ContributionsController.deriveAuthorInitials("admin"));
        assertEquals("DA", ContributionsController.deriveAuthorInitials("danang_traffic_lab"));
        assertEquals("JD", ContributionsController.deriveAuthorInitials("John Doe"));
        assertEquals("NA", ContributionsController.deriveAuthorInitials("Nguyen Van A"));
        assertEquals("X", ContributionsController.deriveAuthorInitials("X"));
    }

    // =========================================================================
    // 12. Numeric Typography: Tabular Advance Widths
    // =========================================================================
    @Test
    @Order(12)
    @DisplayName("Design Acceptance: IBM Plex Sans Regular numbers advance widths verification")
    void testTabularNumbersEqualAdvanceWidths() throws Exception {
        runFx(() -> {
            Font plexFont = ContributionsController.getStatFont(16.0);
            assertTrue(plexFont.getFamily().toLowerCase().contains("plex"), "Stat font must be IBM Plex Sans");
            assertEquals("Regular", plexFont.getStyle(), "Font style must be Regular");

            Text text0 = new Text("0");
            text0.setFont(plexFont);
            double width0 = text0.getLayoutBounds().getWidth();
            assertTrue(width0 > 0, "Digit 0 width must be positive");

            for (char d = '1'; d <= '9'; d++) {
                Text t = new Text(String.valueOf(d));
                t.setFont(plexFont);
                double w = t.getLayoutBounds().getWidth();
                assertEquals(width0, w, 0.5, "IBM Plex Sans digit " + d + " advance width (" + w + ") should be close to 0 (" + width0 + ")");
            }
        });
    }

    // =========================================================================
    // 13. Skellige Rank Font and IBM Plex Sans Stat Font Verification
    // =========================================================================
    @Test
    @Order(13)
    @DisplayName("Design Acceptance: Skellige Italic rank font and IBM Plex Sans stat font verification")
    void testRankAndStatFontVerification() throws Exception {
        runFx(() -> {
            // Rank Font: Skellige Italic Regular (22px)
            Font rankFont = ContributionsController.getRankFont(22.0);
            assertNotNull(rankFont, "Rank font must not be null");
            assertEquals("Skellige Italic Regular", rankFont.getFamily(), "Rank font family must be Skellige Italic Regular");
            assertEquals("Skellige Italic Regular", ContributionsController.getRankFontFamily());

            // Rank #10 must fit in 40px column without clipping
            Text t10 = new Text("10");
            t10.setFont(rankFont);
            assertTrue(t10.getLayoutBounds().getWidth() <= 38.0,
                    "Rank 10 width (" + t10.getLayoutBounds().getWidth() + ") must fit inside 40px column without clipping");

            // Stat Font: IBM Plex Sans Regular (16px)
            Font statFont = ContributionsController.getStatFont(16.0);
            assertNotNull(statFont, "Stat font must not be null");
            assertTrue(statFont.getFamily().toLowerCase().contains("plex"), "Stat font family must contain 'Plex'");
            assertTrue(ContributionsController.getStatFontFamily().toLowerCase().contains("plex"));
            assertEquals("Regular", statFont.getStyle(), "Stat font style must be Regular (400)");
        });
    }

    // =========================================================================
    // 14. Four Columns and Isolated Metrics
    // =========================================================================
    @Test
    @Order(14)
    @DisplayName("Design Acceptance: Isolated metrics when starCount != usageCount and no star icon")
    void testFourColumnsAndIsolatedMetrics() throws Exception {
        MockRemoteDatasetClient mockClient = new MockRemoteDatasetClient();
        List<DatasetSummaryDto> starFixtures = createMockTop10("TOP_STAR");
        List<DatasetSummaryDto> usageFixtures = createMockTop10("TOP_USAGE");
        mockClient.listHandler = req -> CompletableFuture.completedFuture(
                new DatasetListResponseDto("TOP_STAR".equals(req.getSort()) ? starFixtures : usageFixtures, 10, 1, 10)
        );

        FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/contributions.fxml"));
        loader.setControllerFactory(param -> new ContributionsController(mockClient));

        runFx(() -> {
            try {
                Parent root = loader.load();
                ContributionsController ctrl = loader.getController();
                activeControllers.add(ctrl);
                ctrl.onNavigatedTo();
            } catch (Exception e) {
                fail(e);
            }
        });
        drainFxEvents();

        ContributionsController ctrl = loader.getController();

        // 1. Star Table Header & Row 0 (tested while Star table is active)
        runFx(ctrl::selectFavoriteTab);
        HBox starHeader = (HBox) ctrl.getTableBoxStar().getChildren().get(0);
        assertEquals(4, starHeader.getChildren().size());
        assertEquals("#", ((Label) starHeader.getChildren().get(0)).getText());
        assertEquals("Tiêu đề", ((Label) starHeader.getChildren().get(1)).getText());
        assertEquals("Thể loại", ((Label) starHeader.getChildren().get(2)).getText());
        assertEquals("Yêu thích", ((Label) starHeader.getChildren().get(3)).getText());

        HBox starRow0 = (HBox) ctrl.getRowsContainerStar().getChildren().get(0);
        assertEquals(4, starRow0.getChildren().size());
        Label starStatLbl = (Label) starRow0.getChildren().get(3);
        long expectedStar = starFixtures.get(0).getStarCount();
        assertEquals(String.valueOf(expectedStar), starStatLbl.getText());

        // 2. Usage Table Header & Row 0 (switch to Usage table first)
        runFx(ctrl::selectUsageTab);
        HBox usageHeader = (HBox) ctrl.getTableBoxUsage().getChildren().get(0);
        assertEquals(4, usageHeader.getChildren().size());
        assertEquals("#", ((Label) usageHeader.getChildren().get(0)).getText());
        assertEquals("Tiêu đề", ((Label) usageHeader.getChildren().get(1)).getText());
        assertEquals("Thể loại", ((Label) usageHeader.getChildren().get(2)).getText());
        assertEquals("Lượt nạp", ((Label) usageHeader.getChildren().get(3)).getText());

        HBox usageRow0 = (HBox) ctrl.getRowsContainerUsage().getChildren().get(0);
        assertEquals(4, usageRow0.getChildren().size());
        Label usageStatLbl = (Label) usageRow0.getChildren().get(3);
        long expectedUsage = usageFixtures.get(0).getUsageCount();
        assertEquals(String.valueOf(expectedUsage), usageStatLbl.getText());

        assertNotEquals(expectedStar, expectedUsage, "Fixtures must have star != usage");

        // Verify no star icon in rows
        assertNull(starRow0.lookup(".row-cell-star-icon"));
        assertNull(usageRow0.lookup(".row-cell-star-icon"));
        assertNull(starRow0.lookup(".icon-path-primary"));
        assertNull(usageRow0.lookup(".icon-path-primary"));
    }

    // =========================================================================
    // 15. Large Counts Regression
    // =========================================================================
    @Test
    @Order(15)
    @DisplayName("Design Acceptance: Dynamic metric width, no ellipsis, and header alignment for large counts")
    void testLargeCountsRegression() throws Exception {
        MockRemoteDatasetClient mockClient = new MockRemoteDatasetClient();
        List<DatasetSummaryDto> starFixtures = new ArrayList<>();
        List<DatasetSummaryDto> usageFixtures = new ArrayList<>();

        long[] starCounts = {Long.MAX_VALUE, 123456789012345L, 9876543210L, 5000000L, 400000L, 30000L, 2000L, 100L, 50L, 10L};
        long[] usageCounts = {987654321098765432L, Long.MAX_VALUE, 87654321098765L, 12345678L, 654321L, 54321L, 4321L, 321L, 21L, 1L};

        for (int i = 0; i < 10; i++) {
            starFixtures.add(new DatasetSummaryDto(
                    "star-" + i,
                    "user-" + i,
                    "Author " + i,
                    false,
                    "GRAPH",
                    "Large Star Dataset #" + (i + 1),
                    "Public dataset with very large star count",
                    "PUBLIC",
                    1,
                    100L + i,
                    "2026-10-01T00:00:00Z",
                    "2026-10-07T00:00:00Z",
                    starCounts[i],
                    false
            ));
            usageFixtures.add(new DatasetSummaryDto(
                    "usage-" + i,
                    "user-" + i,
                    "Author " + i,
                    false,
                    "CPU",
                    "Large Usage Dataset #" + (i + 1),
                    "Public dataset with very large usage count",
                    "PUBLIC",
                    1,
                    usageCounts[i],
                    "2026-10-01T00:00:00Z",
                    "2026-10-07T00:00:00Z",
                    50L + i,
                    false
            ));
        }

        mockClient.listHandler = req -> CompletableFuture.completedFuture(
                new DatasetListResponseDto("TOP_STAR".equals(req.getSort()) ? starFixtures : usageFixtures, 10, 1, 10)
        );

        FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/contributions.fxml"));
        loader.setControllerFactory(param -> new ContributionsController(mockClient));
        Parent[] rootHolder = new Parent[1];
        ContributionsController[] ctrlHolder = new ContributionsController[1];

        runFx(() -> {
            try {
                rootHolder[0] = loader.load();
                ctrlHolder[0] = loader.getController();
                activeControllers.add(ctrlHolder[0]);
                ctrlHolder[0].onNavigatedTo();
            } catch (Exception e) {
                fail(e);
            }
        });
        drainFxEvents();

        Parent root = rootHolder[0];
        ContributionsController ctrl = ctrlHolder[0];

        prepareViewport(ctrl, root, 1202, 850, "light");
        drainFxEvents();

        runFx(() -> {
            // 1. Star Table Header & Rows
            ctrl.selectFavoriteTab();
            HBox starHeader = (HBox) ctrl.getTableBoxStar().getChildren().get(0);
            Label starHeaderCol3 = (Label) starHeader.getChildren().get(3);
            double starMetricWidth = starHeaderCol3.getPrefWidth();
            assertTrue(starMetricWidth > 85.0, "Star metric width for Long.MAX_VALUE (" + starMetricWidth + ") must be > 85px");

            for (Node rowNode : ctrl.getRowsContainerStar().getChildren()) {
                HBox row = (HBox) rowNode;
                Label statLbl = (Label) row.getChildren().get(3);
                assertEquals(starMetricWidth, statLbl.getPrefWidth(), 0.01);
                assertFalse(statLbl.getText().contains("..."));
                Text text = new Text(statLbl.getText());
                text.setFont(statLbl.getFont());
                assertTrue(text.getLayoutBounds().getWidth() <= statLbl.getWidth());
                assertEquals(starHeaderCol3.getBoundsInParent().getMaxX(), statLbl.getBoundsInParent().getMaxX(), 1.0);

                HBox titleCell = (HBox) row.getChildren().get(1);
                assertTrue(titleCell.getWidth() >= 100.0);
            }

            // 2. Usage Table Header & Rows
            ctrl.selectUsageTab();
            root.applyCss();
            root.layout();
            HBox usageHeader = (HBox) ctrl.getTableBoxUsage().getChildren().get(0);
            Label usageHeaderCol3 = (Label) usageHeader.getChildren().get(3);
            double usageMetricWidth = usageHeaderCol3.getPrefWidth();
            assertTrue(usageMetricWidth > 85.0, "Usage metric width for Long.MAX_VALUE (" + usageMetricWidth + ") must be > 85px");

            for (Node rowNode : ctrl.getRowsContainerUsage().getChildren()) {
                HBox row = (HBox) rowNode;
                Label statLbl = (Label) row.getChildren().get(3);
                assertEquals(usageMetricWidth, statLbl.getPrefWidth(), 0.01);
                assertFalse(statLbl.getText().contains("..."));
                Text text = new Text(statLbl.getText());
                text.setFont(statLbl.getFont());
                assertTrue(text.getLayoutBounds().getWidth() <= statLbl.getWidth());
                assertEquals(usageHeaderCol3.getBoundsInParent().getMaxX(), statLbl.getBoundsInParent().getMaxX(), 1.0);

                HBox titleCell = (HBox) row.getChildren().get(1);
                assertTrue(titleCell.getWidth() >= 100.0);
            }
        });

        File largeCountsFile = saveSnapshot(root, "contributions-large-counts-regression.png", "light");
        assertTrue(largeCountsFile.exists() && largeCountsFile.length() > 0);
    }

    // =========================================================================
    // 16. Focused Check: Default Favorite, Click/Keyboard Tab Switching
    // =========================================================================
    @Test
    @Order(16)
    @DisplayName("Focused Check: Default favorite, click and keyboard tab switching, exactly one visible+managed pane")
    void testDefaultFavoriteAndSwitching() throws Exception {
        MockRemoteDatasetClient mockClient = new MockRemoteDatasetClient();
        FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/contributions.fxml"));
        loader.setControllerFactory(param -> new ContributionsController(mockClient));

        runFx(() -> {
            try {
                Parent root = loader.load();
                ContributionsController ctrl = loader.getController();
                activeControllers.add(ctrl);
            } catch (Exception e) {
                fail(e);
            }
        });
        drainFxEvents();

        ContributionsController ctrl = loader.getController();

        // Check exact selector texts
        assertEquals("Yêu thích nhiều nhất", ctrl.getTabFavorite().getText());
        assertEquals("Sử dụng nhiều nhất", ctrl.getTabUsage().getText());

        // Default state
        assertTrue(ctrl.isFavoriteTabSelected(), "Default must be Favorite selected");
        assertFalse(ctrl.isUsageTabSelected());
        assertTrue(ctrl.getContentAreaStar().isVisible());
        assertTrue(ctrl.getContentAreaStar().isManaged());
        assertFalse(ctrl.getContentAreaUsage().isVisible());
        assertFalse(ctrl.getContentAreaUsage().isManaged());

        // Switch to Usage
        runFx(ctrl::selectUsageTab);
        assertTrue(ctrl.isUsageTabSelected(), "Usage tab must be selected");
        assertFalse(ctrl.isFavoriteTabSelected());
        assertFalse(ctrl.getContentAreaStar().isVisible());
        assertFalse(ctrl.getContentAreaStar().isManaged());
        assertTrue(ctrl.getContentAreaUsage().isVisible());
        assertTrue(ctrl.getContentAreaUsage().isManaged());

        // Keyboard Enter on Favorite tab
        runFx(() -> {
            KeyEvent enterKey = new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false);
            ctrl.getTabFavorite().fireEvent(enterKey);
        });
        assertTrue(ctrl.isFavoriteTabSelected(), "Enter key on favorite tab must switch to Favorite");
        assertFalse(ctrl.isUsageTabSelected());
        assertTrue(ctrl.getContentAreaStar().isVisible());
        assertTrue(ctrl.getContentAreaStar().isManaged());
        assertFalse(ctrl.getContentAreaUsage().isVisible());
        assertFalse(ctrl.getContentAreaUsage().isManaged());

        // Keyboard Enter on Usage tab
        runFx(() -> {
            KeyEvent enterKey = new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false);
            ctrl.getTabUsage().fireEvent(enterKey);
        });
        assertTrue(ctrl.isUsageTabSelected());
        assertFalse(ctrl.isFavoriteTabSelected());
    }

    // =========================================================================
    // 17. Focused Check: No Blank Deselection
    // =========================================================================
    @Test
    @Order(17)
    @DisplayName("Focused Check: No blank deselection - attempting to deselect active tab restores selection")
    void testNoBlankDeselection() throws Exception {
        MockRemoteDatasetClient mockClient = new MockRemoteDatasetClient();
        FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/contributions.fxml"));
        loader.setControllerFactory(param -> new ContributionsController(mockClient));

        runFx(() -> {
            try {
                Parent root = loader.load();
                ContributionsController ctrl = loader.getController();
                activeControllers.add(ctrl);
            } catch (Exception e) {
                fail(e);
            }
        });
        drainFxEvents();

        ContributionsController ctrl = loader.getController();

        // 1. With Favorite selected, try to deselect it
        assertTrue(ctrl.getTabFavorite().isSelected());
        runFx(() -> ctrl.getTabFavorite().setSelected(false));
        assertTrue(ctrl.getTabFavorite().isSelected(), "Deselection must be rejected; Favorite remains selected");
        assertNotNull(ctrl.getRankingTabs().getSelectedToggle());

        // 2. Switch to Usage, then try to deselect it
        runFx(() -> ctrl.getTabUsage().setSelected(true));
        assertTrue(ctrl.getTabUsage().isSelected());
        runFx(() -> ctrl.getTabUsage().setSelected(false));
        assertTrue(ctrl.getTabUsage().isSelected(), "Deselection must be rejected; Usage remains selected");
        assertNotNull(ctrl.getRankingTabs().getSelectedToggle());
    }

    // =========================================================================
    // 18. Focused Check: Cached Rows Retained Across Tab Switch & Window Resize
    // =========================================================================
    @Test
    @Order(18)
    @DisplayName("Focused Check: Switching tabs and resizing window preserves cached rows without redundant fetch")
    void testCachedRowsRetainedAcrossSwitchAndResize() throws Exception {
        MockRemoteDatasetClient mockClient = new MockRemoteDatasetClient();
        FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/contributions.fxml"));
        loader.setControllerFactory(param -> new ContributionsController(mockClient));

        Parent[] rootHolder = new Parent[1];
        runFx(() -> {
            try {
                rootHolder[0] = loader.load();
                ContributionsController ctrl = loader.getController();
                activeControllers.add(ctrl);
                ctrl.onNavigatedTo();
            } catch (Exception e) {
                fail(e);
            }
        });
        drainFxEvents();

        ContributionsController ctrl = loader.getController();
        assertEquals(2, mockClient.capturedRequests.size(), "Initial load issued 2 queries");
        assertEquals(10, ctrl.getRowsContainerStar().getChildren().size());
        assertEquals(10, ctrl.getRowsContainerUsage().getChildren().size());

        // Switch to Usage tab: no new queries issued, rows cached
        runFx(ctrl::selectUsageTab);
        drainFxEvents();
        assertEquals(2, mockClient.capturedRequests.size(), "Tab switch must not issue network queries");
        assertEquals(10, ctrl.getRowsContainerStar().getChildren().size());
        assertEquals(10, ctrl.getRowsContainerUsage().getChildren().size());

        // Switch back to Favorite tab
        runFx(ctrl::selectFavoriteTab);
        drainFxEvents();
        assertEquals(2, mockClient.capturedRequests.size());
        assertEquals(10, ctrl.getRowsContainerStar().getChildren().size());
        assertEquals(10, ctrl.getRowsContainerUsage().getChildren().size());

        // Window resize
        prepareViewport(ctrl, rootHolder[0], 800, 600, "light");
        drainFxEvents();
        prepareViewport(ctrl, rootHolder[0], 1400, 900, "light");
        drainFxEvents();

        // Selected tab and rows are still intact
        assertTrue(ctrl.isFavoriteTabSelected());
        assertEquals(10, ctrl.getRowsContainerStar().getChildren().size());
        assertEquals(10, ctrl.getRowsContainerUsage().getChildren().size());
        assertEquals(2, mockClient.capturedRequests.size(), "Window resize must not re-fetch");
    }

    // =========================================================================
    // 19. Focused Check: Refresh Targets ONLY the Selected Sort
    // =========================================================================
    @Test
    @Order(19)
    @DisplayName("Focused Check: Header refresh button targets only the currently active table")
    void testRefreshTargetsSelectedSort() throws Exception {
        MockRemoteDatasetClient mockClient = new MockRemoteDatasetClient();
        FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/contributions.fxml"));
        loader.setControllerFactory(param -> new ContributionsController(mockClient));

        runFx(() -> {
            try {
                Parent root = loader.load();
                ContributionsController ctrl = loader.getController();
                activeControllers.add(ctrl);
                ctrl.onNavigatedTo();
            } catch (Exception e) {
                fail(e);
            }
        });
        drainFxEvents();

        ContributionsController ctrl = loader.getController();
        assertEquals(2, mockClient.capturedRequests.size());

        // 1. While on Favorite tab, only btnRefreshStar is visible
        assertTrue(ctrl.getBtnRefreshStar().isVisible());
        assertTrue(ctrl.getBtnRefreshStar().isManaged());
        assertFalse(ctrl.getBtnRefreshUsage().isVisible());
        assertFalse(ctrl.getBtnRefreshUsage().isManaged());

        long starEpochBefore = ctrl.getStarRequestEpoch();
        long usageEpochBefore = ctrl.getUsageRequestEpoch();

        // Click Star refresh button
        runFx(() -> ctrl.getBtnRefreshStar().fire());
        drainFxEvents();

        assertEquals(3, mockClient.capturedRequests.size());
        assertEquals("TOP_STAR", mockClient.capturedRequests.get(2).getSort(), "Must only request TOP_STAR");
        assertEquals(starEpochBefore + 1, ctrl.getStarRequestEpoch());
        assertEquals(usageEpochBefore, ctrl.getUsageRequestEpoch());

        // 2. Switch to Usage tab: only btnRefreshUsage is visible
        runFx(ctrl::selectUsageTab);
        drainFxEvents();

        assertFalse(ctrl.getBtnRefreshStar().isVisible());
        assertFalse(ctrl.getBtnRefreshStar().isManaged());
        assertTrue(ctrl.getBtnRefreshUsage().isVisible());
        assertTrue(ctrl.getBtnRefreshUsage().isManaged());

        long starEpochBeforeUsage = ctrl.getStarRequestEpoch();
        long usageEpochBeforeUsage = ctrl.getUsageRequestEpoch();

        // Click Usage refresh button
        runFx(() -> ctrl.getBtnRefreshUsage().fire());
        drainFxEvents();

        assertEquals(4, mockClient.capturedRequests.size());
        assertEquals("TOP_USAGE", mockClient.capturedRequests.get(3).getSort(), "Must only request TOP_USAGE");
        assertEquals(starEpochBeforeUsage, ctrl.getStarRequestEpoch());
        assertEquals(usageEpochBeforeUsage + 1, ctrl.getUsageRequestEpoch());
    }

    // =========================================================================
    // 20. Focused Check: Inactive Pending or Error Does Not Leak Into Active Panel
    // =========================================================================
    @Test
    @Order(20)
    @DisplayName("Focused Check: Inactive pending/error state never leaks into active panel")
    void testInactivePendingOrErrorNotLeakingIntoActivePanel() throws Exception {
        MockRemoteDatasetClient mockClient = new MockRemoteDatasetClient();
        FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/contributions.fxml"));
        loader.setControllerFactory(param -> new ContributionsController(mockClient));

        runFx(() -> {
            try {
                Parent root = loader.load();
                ContributionsController ctrl = loader.getController();
                activeControllers.add(ctrl);
            } catch (Exception e) {
                fail(e);
            }
        });
        drainFxEvents();

        ContributionsController ctrl = loader.getController();

        // Set Star to error state, and Usage to loading state
        runFx(() -> {
            try {
                Method showError = ContributionsController.class.getDeclaredMethod("showErrorState",
                        VBox.class, Label.class, VBox.class, VBox.class, VBox.class, Throwable.class);
                showError.setAccessible(true);
                showError.invoke(ctrl, ctrl.getErrorBoxStar(), ctrl.getWorkspaceRoot().lookup("#lblErrorStar"),
                        ctrl.getLoadingBoxStar(), ctrl.getEmptyBoxStar(), ctrl.getTableBoxStar(),
                        new RuntimeException("Lỗi bảng Star"));

                Method showLoading = ContributionsController.class.getDeclaredMethod("showLoadingState",
                        VBox.class, VBox.class, VBox.class, VBox.class);
                showLoading.setAccessible(true);
                showLoading.invoke(ctrl, ctrl.getLoadingBoxUsage(), ctrl.getErrorBoxUsage(), ctrl.getEmptyBoxUsage(), ctrl.getTableBoxUsage());
            } catch (Exception e) {
                fail(e);
            }
        });
        drainFxEvents();

        // Active panel is Favorite: contentAreaStar is visible, contentAreaUsage is hidden & unmanaged
        runFx(ctrl::selectFavoriteTab);
        assertTrue(ctrl.getContentAreaStar().isVisible());
        assertTrue(ctrl.getContentAreaStar().isManaged());
        assertTrue(ctrl.getErrorBoxStar().isVisible());
        assertFalse(ctrl.getContentAreaUsage().isVisible());
        assertFalse(ctrl.getContentAreaUsage().isManaged());

        // Switch to Usage tab: contentAreaUsage is visible, contentAreaStar is hidden & unmanaged
        runFx(ctrl::selectUsageTab);
        assertTrue(ctrl.getContentAreaUsage().isVisible());
        assertTrue(ctrl.getContentAreaUsage().isManaged());
        assertTrue(ctrl.getLoadingBoxUsage().isVisible());
        assertFalse(ctrl.getContentAreaStar().isVisible());
        assertFalse(ctrl.getContentAreaStar().isManaged());
    }

    // =========================================================================
    // 21. Focused Check: Subtle 1px Underline on Selected Selector in Both Themes
    // =========================================================================
    @Test
    @Order(21)
    @DisplayName("Focused Check: Selected selector has exactly 1px underline in both themes; inactive selector has 0px")
    void testUnderlineAcrossBothThemesAndStates() throws Exception {
        FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/contributions.fxml"));
        Parent[] root = new Parent[1];
        runFx(() -> {
            try { root[0] = loader.load(); }
            catch (IOException e) { throw new RuntimeException(e); }
            ContributionsController ctrl = loader.getController();
            activeControllers.add(ctrl);
        });
        ContributionsController ctrl = loader.getController();

        for (String theme : List.of("light", "dark")) {
            prepareViewport(ctrl, root[0], 1200, 800, theme);
            Color expectedUnderlineColor = "dark".equals(theme) ? Color.web("#46516F") : Color.web("#DCE2EE");
            Color expectedTextColor = "dark".equals(theme) ? Color.web("#C1CBFF") : Color.web("#454F87");

            runFx(() -> {
                // Favorite selected
                ctrl.selectFavoriteTab();
                root[0].applyCss();
                root[0].layout();

                ToggleButton sel = ctrl.getTabFavorite();
                ToggleButton inact = ctrl.getTabUsage();

                // 1. Base selected state: 1px bottom underline with -ranking-border color
                assertNotNull(sel.getBorder(), "Selected tab must have border in " + theme);
                BorderStroke baseStroke = sel.getBorder().getStrokes().get(0);
                BorderWidths selBw = baseStroke.getWidths();
                assertEquals(1.0, selBw.getBottom(), 0.01, "Selected tab must have exactly 1px bottom underline in " + theme);
                assertEquals(0.0, selBw.getTop(), 0.01);
                assertEquals(0.0, selBw.getLeft(), 0.01);
                assertEquals(0.0, selBw.getRight(), 0.01);
                assertEquals(expectedUnderlineColor, baseStroke.getBottomStroke(), "Bottom underline color must match -ranking-border in " + theme);
                assertEquals(expectedTextColor, sel.getTextFill(), "Selected text color must match -ranking-accent in " + theme);

                if (inact.getBorder() != null && !inact.getBorder().getStrokes().isEmpty()) {
                    BorderWidths inactBw = inact.getBorder().getStrokes().get(0).getWidths();
                    assertEquals(0.0, inactBw.getBottom(), 0.01, "Inactive tab must have 0px bottom border in " + theme);
                }

                // 2. Hover on selected tab: maintains 1px underline and pale color
                sel.pseudoClassStateChanged(PseudoClass.getPseudoClass("hover"), true);
                sel.applyCss();
                BorderStroke hoverStroke = sel.getBorder().getStrokes().get(0);
                BorderWidths hoverBw = hoverStroke.getWidths();
                assertEquals(1.0, hoverBw.getBottom(), 0.01, "Hovered selected tab must keep 1px underline in " + theme);
                assertEquals(expectedUnderlineColor, hoverStroke.getBottomStroke(), "Hovered underline color must match -ranking-border in " + theme);
                sel.pseudoClassStateChanged(PseudoClass.getPseudoClass("hover"), false);

                // 3. Focus on selected tab: maintains 1px underline and pale color
                sel.pseudoClassStateChanged(PseudoClass.getPseudoClass("focused"), true);
                sel.applyCss();
                BorderStroke focusedStroke = sel.getBorder().getStrokes().get(0);
                BorderWidths focusedBw = focusedStroke.getWidths();
                assertEquals(1.0, focusedBw.getBottom(), 0.01, "Focused selected tab must keep 1px underline in " + theme);
                assertEquals(expectedUnderlineColor, focusedStroke.getBottomStroke(), "Focused underline color must match -ranking-border in " + theme);
                sel.pseudoClassStateChanged(PseudoClass.getPseudoClass("focused"), false);
            });
        }
    }

    // =========================================================================
    // 22. Focused Check: Light Mode Screen Background #FAFAFB Matching
    // =========================================================================
    @Test
    @Order(22)
    @DisplayName("Focused Check: Lightmode background #FAFAFB applied to scrollPane, viewport, and workspace")
    void testLightModeBackgroundMatchingRootAndViewportAndRemovedGlobalNodes() throws Exception {
        FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/contributions.fxml"));
        Parent[] root = new Parent[1];
        runFx(() -> {
            try { root[0] = loader.load(); }
            catch (IOException e) { throw new RuntimeException(e); }
            ContributionsController ctrl = loader.getController();
            activeControllers.add(ctrl);
        });
        ContributionsController ctrl = loader.getController();

        prepareViewport(ctrl, root[0], 1200, 800, "light");

        runFx(() -> {
            // Check workspace title retained
            Label pageTitle = (Label) ctrl.getWorkspaceRoot().lookup(".page-title");
            assertNotNull(pageTitle, "Page title must be retained");
            assertEquals("Bảng xếp hạng cống hiến", pageTitle.getText());

            // Global nodes removed
            assertNull(ctrl.getWorkspaceRoot().lookup("#btnRefreshAll"), "btnRefreshAll must be removed");
            assertNull(ctrl.getWorkspaceRoot().lookup(".contributions-subtitle"), "contributions-subtitle must be removed");

            // Check styleClass
            assertTrue(ctrl.getScrollPane().getStyleClass().contains("contributions-scroll"));
            assertTrue(ctrl.getWorkspaceRoot().getStyleClass().contains("contributions-workspace"));

            // Background checks on scrollPane, viewport and workspace
            Node viewport = ctrl.getScrollPane().lookup(".viewport");
            assertNotNull(viewport, "Viewport must exist in scrollPane");

            assertNotNull(ctrl.getWorkspaceRoot().getBackground());
            Color wsBg = (Color) ctrl.getWorkspaceRoot().getBackground().getFills().get(0).getFill();
            assertEquals(Color.web("#FAFAFB"), wsBg, "Workspace background must match #FAFAFB in light mode");

            assertNotNull(ctrl.getScrollPane().getBackground());
            Color spBg = (Color) ctrl.getScrollPane().getBackground().getFills().get(0).getFill();
            assertEquals(Color.web("#FAFAFB"), spBg, "ScrollPane background must match #FAFAFB in light mode");

            if (viewport instanceof Region vpReg && vpReg.getBackground() != null && !vpReg.getBackground().getFills().isEmpty()) {
                Color vpBg = (Color) vpReg.getBackground().getFills().get(0).getFill();
                assertEquals(Color.web("#FAFAFB"), vpBg, "Viewport background must match #FAFAFB in light mode");
            }
        });
    }
}
