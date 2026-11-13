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
import javafx.scene.image.WritableImage;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.paint.Paint;
import javafx.scene.shape.SVGPath;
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
 * Focused JavaFX Client tests for CONTRIBUTIONS-01:
 * - Verifies strict request shape: type ALL, visibility PUBLIC, empty search, page 1, pageSize 10, TOP_STAR and TOP_USAGE.
 * - Verifies independent table loading, empty, and error/retry states.
 * - Verifies separate per-table epochs during overlapping refreshes (Star refresh does not abort Usage).
 * - Verifies navigation away, dispose, and session disconnect drop stale arrivals without cancelling shared RPCs.
 * - Verifies responsive layout mode switching at BREAKPOINT_WIDE without unnecessary detach/rebuild.
 * - Captures true rendered screenshots across light/dark and wide/narrow viewports into target/contributions-01/screenshots.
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
            String bgHex = "dark".equals(theme) ? "#151831" : "#F8F8FA";
            testShell.setStyle("-fx-background-color: " + bgHex + ";");
            Scene scene = new Scene(testShell, width, height, Color.valueOf(bgHex));
            AppState.getInstance().setCurrentTheme(theme);
            ThemeManager.setScene(scene);
            ThemeManager.applyTheme(theme);
            ctrl.applyLayoutMode(width);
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

            String bgHex = "dark".equals(theme) ? "#151831" : "#F8F8FA";
            Scene scene = new Scene(mainShell, appWidth, appHeight, Color.valueOf(bgHex));
            AppState.getInstance().setCurrentTheme(theme);
            ThemeManager.setScene(scene);
            ThemeManager.applyTheme(theme);

            mainShell.applyCss();
            mainShell.layout();
            if (ctrl != null) {
                ctrl.applyLayoutMode(contentScrollPane.getWidth());
            }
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
                String bgHex = "dark".equals(theme) ? "#151831" : "#F8F8FA";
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
    // 8. Visual Capture & Precise Anti-Clipping Geometry
    // =========================================================================
    @Test
    @Order(8)
    @DisplayName("Visual verification across light/dark and wide/narrow viewports into target/contributions-01")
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

        // 1. Light Wide (1366x900)
        prepareViewport(ctrl, root, 1366, 900, "light");
        File lightWide = saveSnapshot(root.getParent(), "contributions-light-wide-1366x900.png", "light");
        assertTrue(lightWide.exists() && lightWide.length() > 0, "Light wide screenshot must exist");
        BufferedImage imgLightWide = ImageIO.read(lightWide);
        assertEquals(1366, imgLightWide.getWidth(), "Light wide width must be 1366");
        assertEquals(900, imgLightWide.getHeight(), "Light wide height must be 900");

        // Assert geometry: 2 columns side-by-side in wide mode
        assertTrue(ctrl.isWideLayout(), "Wide mode must be active at 1366px");
        assertEquals(2, ctrl.getTablesContainer().getColumnConstraints().size(), "GridPane must have 2 columns when wide");
        assertTrue(ctrl.getBtnRefreshAll().isVisible());
        assertTrue(ctrl.getBtnRefreshAll().getWidth() > 0, "Refresh all button must have valid non-zero width");

        // 2. Light Narrow (1000x680)
        prepareViewport(ctrl, root, 1000, 680, "light");
        File lightNarrow = saveSnapshot(root.getParent(), "contributions-light-narrow-1000x680.png", "light");
        assertTrue(lightNarrow.exists() && lightNarrow.length() > 0, "Light narrow screenshot must exist");
        BufferedImage imgLightNarrow = ImageIO.read(lightNarrow);
        assertEquals(1000, imgLightNarrow.getWidth(), "Light narrow width must be 1000");
        assertEquals(680, imgLightNarrow.getHeight(), "Light narrow height must be 680");

        // Assert geometry: 1 column stacked in narrow mode, no horizontal clipping
        assertFalse(ctrl.isWideLayout(), "Stacked mode must be active at 1000px");
        assertEquals(1, ctrl.getTablesContainer().getColumnConstraints().size(), "GridPane must have 1 column when narrow");

        // 3. Dark Wide (1366x900)
        prepareViewport(ctrl, root, 1366, 900, "dark");
        File darkWide = saveSnapshot(root.getParent(), "contributions-dark-wide-1366x900.png", "dark");
        assertTrue(darkWide.exists() && darkWide.length() > 0, "Dark wide screenshot must exist");
        BufferedImage imgDarkWide = ImageIO.read(darkWide);
        assertEquals(1366, imgDarkWide.getWidth(), "Dark wide width must be 1366");
        assertEquals(900, imgDarkWide.getHeight(), "Dark wide height must be 900");
        assertTrue(ctrl.isWideLayout(), "Wide mode must be active at 1366px");
        assertEquals(2, ctrl.getTablesContainer().getColumnConstraints().size(), "GridPane must have 2 columns when wide");

        // 4. Dark Narrow (1000x680)
        prepareViewport(ctrl, root, 1000, 680, "dark");
        File darkNarrow = saveSnapshot(root.getParent(), "contributions-dark-narrow-1000x680.png", "dark");
        assertTrue(darkNarrow.exists() && darkNarrow.length() > 0, "Dark narrow screenshot must exist");
        BufferedImage imgDarkNarrow = ImageIO.read(darkNarrow);
        assertEquals(1000, imgDarkNarrow.getWidth(), "Dark narrow width must be 1000");
        assertEquals(680, imgDarkNarrow.getHeight(), "Dark narrow height must be 680");
        assertFalse(ctrl.isWideLayout(), "Stacked mode must be active at 1000px");
        assertEquals(1, ctrl.getTablesContainer().getColumnConstraints().size(), "GridPane must have 1 column when narrow");

        // Prepare wide mode for geometric alignment assertions
        prepareViewport(ctrl, root, 1366, 900, "light");

        // Assert rows rendered
        assertEquals(10, ctrl.getRowsContainerStar().getChildren().size());
        assertEquals(10, ctrl.getRowsContainerUsage().getChildren().size());

        // Verify rank medals: row 0 has rank-gold, row 1 has rank-silver, row 2 has rank-bronze
        HBox top1StarRow = (HBox) ctrl.getRowsContainerStar().getChildren().get(0);
        Label top1StarBadge = (Label) top1StarRow.getChildren().get(0);
        assertTrue(top1StarBadge.getStyleClass().contains("rank-gold"), "Rank 1 badge must contain rank-gold");
        assertEquals("1", top1StarBadge.getText(), "Rank 1 badge must display numeric 1");

        HBox top2StarRow = (HBox) ctrl.getRowsContainerStar().getChildren().get(1);
        Label top2StarBadge = (Label) top2StarRow.getChildren().get(0);
        assertTrue(top2StarBadge.getStyleClass().contains("rank-silver"), "Rank 2 badge must contain rank-silver");
        assertEquals("2", top2StarBadge.getText(), "Rank 2 badge must display numeric 2");

        HBox top3StarRow = (HBox) ctrl.getRowsContainerStar().getChildren().get(2);
        Label top3StarBadge = (Label) top3StarRow.getChildren().get(0);
        assertTrue(top3StarBadge.getStyleClass().contains("rank-bronze"), "Rank 3 badge must contain rank-bronze");
        assertEquals("3", top3StarBadge.getText(), "Rank 3 badge must display numeric 3");

        HBox top4StarRow = (HBox) ctrl.getRowsContainerStar().getChildren().get(3);
        Label top4StarBadge = (Label) top4StarRow.getChildren().get(0);
        assertTrue(top4StarBadge.getStyleClass().contains("rank-neutral"), "Rank 4 badge must contain rank-neutral");
        assertEquals("4", top4StarBadge.getText(), "Rank 4 badge must display numeric 4");

        // Verify contributor system fallback when owner is absent
        Label top2AuthorLbl = (Label) top2StarRow.getChildren().get(2);
        assertEquals("Hệ thống", top2AuthorLbl.getText(), "Null owner must fallback to 'Hệ thống'");

        // Verify precise geometry: Title width > 120px in wide mode, type badge 62px, GRAPH fits
        Label top1TitleLbl = (Label) top1StarRow.getChildren().get(1);
        assertTrue(top1TitleLbl.getWidth() >= 120.0, "Title cell must have width >= 120px in wide mode, was: " + top1TitleLbl.getWidth());

        Label top1TypeBadge = (Label) top1StarRow.getChildren().get(3);
        assertEquals("Đồ thị", top1TypeBadge.getText(), "GRAPH type must use a readable Vietnamese label");
        assertEquals(62.0, top1TypeBadge.getWidth(), 1.0, "Type badge width must be fixed 62px");

        // Verify Column Header X-alignment with Row Cells
        HBox headerStar = (HBox) ctrl.getTableBoxStar().getChildren().get(0);
        assertEquals(((Label) headerStar.getChildren().get(0)).getLayoutX(), top1StarBadge.getLayoutX(), 2.0, "Rank X must align");
        assertEquals(((Label) headerStar.getChildren().get(2)).getLayoutX(), ((Label) top1StarRow.getChildren().get(2)).getLayoutX(), 2.0, "Author X must align");
        assertEquals(((Label) headerStar.getChildren().get(3)).getLayoutX(), top1TypeBadge.getLayoutX(), 2.0, "Type X must align");
        assertEquals(((Label) headerStar.getChildren().get(4)).getLayoutX(), ((HBox) top1StarRow.getChildren().get(4)).getLayoutX(), 2.0, "Star X must align");
        assertEquals(((Label) headerStar.getChildren().get(5)).getLayoutX(), ((HBox) top1StarRow.getChildren().get(5)).getLayoutX(), 2.0, "Usage X must align");

        // Final column within card bounds
        HBox top1UsageBox = (HBox) top1StarRow.getChildren().get(5);
        assertTrue(top1UsageBox.getLayoutX() + top1UsageBox.getWidth() <= ctrl.getCardTopStar().getWidth(), "Usage cell must be within card bounds without clipping");

        // 5. CONTRIBUTIONS-ICONS-01: Computed-style & icon size checks
        HBox top1StarBox = (HBox) top1StarRow.getChildren().get(4);
        Node starIconNode = top1StarBox.getChildren().get(0);
        assertEquals(12.0, ((StackPane) starIconNode).getPrefWidth(), 0.1, "Row star width must be 12px");
        assertEquals(12.0, ((StackPane) starIconNode).getPrefHeight(), 0.1, "Row star height must be 12px");
        SVGPath starSvg = (SVGPath) starIconNode.lookup(".icon-path-primary");
        assertNotNull(starSvg, "Row star must contain primary SVGPath");
        Paint starFill = starSvg.getFill();
        assertNotNull(starFill, "Row star fill must not be null");
        assertNotEquals(Color.TRANSPARENT, starFill, "Row star must not be transparent");
        assertNotEquals(Color.BLACK, starFill, "Row star must not be black");
        assertNotEquals(Color.WHITE, starFill, "Row star must not be white");
        assertEquals(Color.valueOf("#E5A100"), starFill, "Row star actual SVG must be filled gold in light mode");

        // Ensure boundsGuide is transparent (prevents gold square artifact)
        SVGPath boundsGuideLight = (SVGPath) starIconNode.lookup(".icon-bounds-guide");
        assertNotNull(boundsGuideLight, "Row star must contain boundsGuide");
        Paint boundsFillLight = boundsGuideLight.getFill();
        assertTrue(boundsFillLight == null || Color.TRANSPARENT.equals(boundsFillLight), "boundsGuide fill must be transparent in light mode");
        Paint boundsStrokeLight = boundsGuideLight.getStroke();
        assertTrue(boundsStrokeLight == null || Color.TRANSPARENT.equals(boundsStrokeLight), "boundsGuide stroke must be transparent in light mode");

        // Verify dark theme boundsGuide transparency and star gold fill
        prepareViewport(ctrl, root, 1366, 900, "dark");
        SVGPath starSvgDark = (SVGPath) starIconNode.lookup(".icon-path-primary");
        assertNotNull(starSvgDark, "Row star must contain primary SVGPath in dark mode");
        assertEquals(Color.valueOf("#FFD54F"), starSvgDark.getFill(), "Row star actual SVG must be filled gold in dark mode");
        SVGPath boundsGuideDark = (SVGPath) starIconNode.lookup(".icon-bounds-guide");
        assertNotNull(boundsGuideDark, "Row star must contain boundsGuide in dark mode");
        Paint boundsFillDark = boundsGuideDark.getFill();
        assertTrue(boundsFillDark == null || Color.TRANSPARENT.equals(boundsFillDark), "boundsGuide fill must be transparent in dark mode");
        Paint boundsStrokeDark = boundsGuideDark.getStroke();
        assertTrue(boundsStrokeDark == null || Color.TRANSPARENT.equals(boundsStrokeDark), "boundsGuide stroke must be transparent in dark mode");

        // Revert to light mode for remaining checks and state captures
        prepareViewport(ctrl, root, 1366, 900, "light");

        // Headings use text without decorative icons or their surrounding tiles.
        assertNull(ctrl.getWorkspaceRoot().lookup(".contributions-header-icon"));
        assertTrue(ctrl.getWorkspaceRoot().lookupAll(".table-card-icon").isEmpty());

        // Check refresh button icon sizes
        assertEquals(16.0, ((StackPane) ctrl.getBtnRefreshAll().getGraphic()).getPrefWidth(), 0.1, "Refresh all icon must be 16px");
        assertEquals(14.0, ((StackPane) ctrl.getBtnRefreshStar().getGraphic()).getPrefWidth(), 0.1, "Refresh star icon must be 14px");
        assertEquals(14.0, ((StackPane) ctrl.getBtnRefreshUsage().getGraphic()).getPrefWidth(), 0.1, "Refresh usage icon must be 14px");

        // 6. Compact error & empty-state capture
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
        assertEquals(32.0, ((StackPane) errIcon).getPrefWidth(), 0.1, "Error icon width must be 32px");
        assertEquals(32.0, ((StackPane) errIcon).getPrefHeight(), 0.1, "Error icon height must be 32px");

        Node emptyIcon = ctrl.getEmptyBoxUsage().lookup(".contributions-empty-icon");
        assertNotNull(emptyIcon, "Empty icon must exist");
        assertEquals(32.0, ((StackPane) emptyIcon).getPrefWidth(), 0.1, "Empty icon width must be 32px");
        assertEquals(32.0, ((StackPane) emptyIcon).getPrefHeight(), 0.1, "Empty icon height must be 32px");

        File statesFile = saveSnapshot(ctrl.getTablesContainer(), "contributions-states-compact.png", "light");
        assertTrue(statesFile.exists() && statesFile.length() > 0, "States compact screenshot must exist");

        // 7. Sidebar nav icon check & capture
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
        assertNotNull(navGraphic, "Nav button graphic must exist");
        assertEquals(23.0, ((StackPane) navGraphic).getPrefWidth(), 0.1, "Nav icon width must be 23px");

        SVGPath navPrimary = (SVGPath) navGraphic.lookup(".icon-svg");
        assertNotNull(navPrimary, "Nav icon must have primary SVGPath");
        Paint navStroke = navPrimary.getStroke();
        assertNotNull(navStroke, "Nav icon stroke must not be null");
        assertNotEquals(Color.TRANSPARENT, navStroke, "Nav icon stroke must not be transparent");
        assertNotEquals(Color.BLACK, navStroke, "Nav icon stroke must not be black");
        assertEquals(Color.web("#2F4F82"), navStroke, "Active sidebar icons use deep blue on the light glass");

        File navFile = saveSnapshot(navBtn.getParent(), "contributions-nav-icon.png", "light");
        assertTrue(navFile.exists() && navFile.length() > 0, "Nav icon screenshot must exist");
    }

    // =========================================================================
    // 9. Nested Shell Geometry Regression: Viewport Coverage & Reachable Last Row
    // =========================================================================
    @Test
    @Order(9)
    @DisplayName("Nested shell embedding: background fills viewport when short, full height & reachable last row when long")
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

        // 1366x866 application dimensions adjusted for sidebar (248), header (44), footer (26), and insets (16+2)
        ShellFixture shortShell = createNestedShell(shortCtrl, shortRoot, 1366, 866, "light");
        drainFxEvents();

        // An expanded sidebar leaves too little room for two readable tables.
        assertFalse(shortCtrl.isWideLayout(), "Shell at 1366px with expanded sidebar must stack the tables");
        assertEquals(2, shortCtrl.getRowsContainerStar().getChildren().size(), "Star table must have exactly 2 rows");
        assertEquals(2, shortCtrl.getRowsContainerUsage().getChildren().size(), "Usage table must have exactly 2 rows");

        // Verify fitToHeight is active on contributions scrollPane
        assertTrue(shortCtrl.getScrollPane().isFitToHeight(), "Contributions ScrollPane must have fitToHeight=true");

        // Measured comparison to the containing shell/outer viewport, allowing only the actual ScrollPane insets
        runFx(() -> {
            Node outerViewport = shortShell.contentScrollPane.lookup(".viewport");
            assertNotNull(outerViewport, "Outer contentScrollPane viewport must exist");
            Node innerViewport = shortCtrl.getScrollPane().lookup(".viewport");
            assertNotNull(innerViewport, "Inner contributions ScrollPane viewport must exist");

            Bounds outerBounds = outerViewport.localToScene(outerViewport.getBoundsInLocal());
            Bounds innerBounds = innerViewport.localToScene(innerViewport.getBoundsInLocal());

            // ScrollPane insets on the inner ScrollPane (borders, padding)
            double topInset = shortCtrl.getScrollPane().snappedTopInset();
            double bottomInset = shortCtrl.getScrollPane().snappedBottomInset();
            double expectedInnerHeight = outerBounds.getHeight() - (topInset + bottomInset);

            assertEquals(expectedInnerHeight, innerBounds.getHeight(), 1.0,
                    "Inner viewport height must match outer viewport height minus ScrollPane insets");

            // Natural height of 2 rows would be ~260px, but with fitToHeight workspaceRoot fills available viewport height:
            double workspaceHeight = shortCtrl.getWorkspaceRoot().getHeight();
            assertTrue(workspaceHeight >= innerBounds.getHeight() - 1.0,
                    "Workspace root height (" + workspaceHeight + ") must fill or exceed viewport height (" + innerBounds.getHeight() + ")");

            // Short content fits within viewport without requiring scrolling
            assertTrue(workspaceHeight <= innerBounds.getHeight() + 1.0,
                    "Short content must fit within viewport without requiring scrolling");
            assertEquals(0.0, shortCtrl.getScrollPane().getVvalue(), 0.001,
                    "Initial Vvalue must be 0 when content fits");
        });

        // Visual evidence of the fixed bottom with few rows
        File fewRowsFile = saveSnapshot(shortShell.mainShell, "contributions-nested-shell-few-rows-fixed-bottom.png", "light");
        assertTrue(fewRowsFile.exists() && fewRowsFile.length() > 0, "Few rows visual evidence must be generated");

        // Case B: 10 rows in reduced/narrow viewport (1000x680 shell) -> stacked layout, long content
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

        // Embed in reduced 1000x680 shell (available width ~734 -> stacked layout)
        ShellFixture narrowShell = createNestedShell(longCtrl, longRoot, 1000, 680, "light");
        drainFxEvents();

        assertFalse(longCtrl.isWideLayout(), "Shell at 1000px width must activate stacked 1-column layout");
        assertEquals(10, longCtrl.getRowsContainerStar().getChildren().size());
        assertEquals(10, longCtrl.getRowsContainerUsage().getChildren().size());

        // In stacked layout with 20 total rows, natural content height is > 1100px while viewport is ~592px
        double[] narrowViewportHeightHolder = new double[1];
        double[] narrowWorkspaceHeightHolder = new double[1];
        runFx(() -> {
            Node innerViewport = longCtrl.getScrollPane().lookup(".viewport");
            assertNotNull(innerViewport, "Inner contributions ScrollPane viewport must exist");
            narrowViewportHeightHolder[0] = innerViewport.getLayoutBounds().getHeight();
            narrowWorkspaceHeightHolder[0] = longCtrl.getWorkspaceRoot().getHeight();
        });
        double narrowViewportHeight = narrowViewportHeightHolder[0];
        double narrowWorkspaceHeight = narrowWorkspaceHeightHolder[0];

        assertTrue(narrowWorkspaceHeight > narrowViewportHeight + 300.0,
                "Long stacked workspace (" + narrowWorkspaceHeight + ") must maintain its full natural height above viewport (" + narrowViewportHeight + ")");

        // Scroll to the very bottom and explicitly apply CSS and layout on the FX thread
        runFx(() -> {
            longCtrl.getScrollPane().setVvalue(1.0);
            narrowShell.mainShell.applyCss();
            narrowShell.mainShell.layout();
        });
        drainFxEvents();

        // Perform geometry inspections on the FX thread: verify last row and padding are inside viewports
        runFx(() -> {
            narrowShell.mainShell.applyCss();
            narrowShell.mainShell.layout();

            Node innerViewport = longCtrl.getScrollPane().lookup(".viewport");
            assertNotNull(innerViewport, "Inner ScrollPane viewport must exist");

            Node outerViewport = narrowShell.contentScrollPane.lookup(".viewport");
            assertNotNull(outerViewport, "Outer contentScrollPane viewport must exist");

            HBox lastUsageRow = (HBox) longCtrl.getRowsContainerUsage().getChildren().get(9);
            assertTrue(lastUsageRow.getHeight() > 25.0, "Last row must have valid rendered height");

            Bounds innerViewportBounds = innerViewport.localToScene(innerViewport.getBoundsInLocal());
            Bounds outerViewportBounds = outerViewport.localToScene(outerViewport.getBoundsInLocal());
            Bounds lastRowBounds = lastUsageRow.localToScene(lastUsageRow.getBoundsInLocal());
            Bounds workspaceBounds = longCtrl.getWorkspaceRoot().localToScene(longCtrl.getWorkspaceRoot().getBoundsInLocal());

            // Assert BOTH top and bottom of the last row lie within the inner viewport (1px tolerance)
            assertTrue(lastRowBounds.getMinY() >= innerViewportBounds.getMinY() - 1.0,
                    "Last row top (" + lastRowBounds.getMinY() + ") must lie within inner viewport top (" + innerViewportBounds.getMinY() + ")");
            assertTrue(lastRowBounds.getMaxY() <= innerViewportBounds.getMaxY() + 1.0,
                    "Last row bottom (" + lastRowBounds.getMaxY() + ") must lie within inner viewport bottom (" + innerViewportBounds.getMaxY() + ")");

            // Workspace bottom padding remains visible: bottom of workspace is at or above viewport bottom,
            // and distance between last row bottom and workspace bottom is >= 20px (CSS specifies 32px workspace padding + 22px card padding)
            double bottomPadding = workspaceBounds.getMaxY() - lastRowBounds.getMaxY();
            assertTrue(bottomPadding >= 20.0, "Workspace bottom padding must remain visible below the last row (was: " + bottomPadding + ")");
            assertTrue(workspaceBounds.getMaxY() <= innerViewportBounds.getMaxY() + 1.0,
                    "Workspace bottom (" + workspaceBounds.getMaxY() + ") must be within inner viewport bottom (" + innerViewportBounds.getMaxY() + ")");

            // Also assert last row lies inside the outer contentScrollPane viewport to cover nested clipping
            assertTrue(lastRowBounds.getMinY() >= outerViewportBounds.getMinY() - 1.0,
                    "Last row top must lie within outer contentScrollPane viewport top");
            assertTrue(lastRowBounds.getMaxY() <= outerViewportBounds.getMaxY() + 1.0,
                    "Last row bottom must lie within outer contentScrollPane viewport bottom");
        });

        // Visual evidence of scrolled reachable bottom in stacked shell
        File scrolledBottomFile = saveSnapshot(narrowShell.mainShell, "contributions-nested-shell-stacked-scrolled-bottom.png", "light");
        assertTrue(scrolledBottomFile.exists() && scrolledBottomFile.length() > 0, "Scrolled bottom visual evidence must be generated");
    }

    @Test
    @Order(10)
    @DisplayName("Ranking text remains readable and columns fit across both themes and the layout breakpoint")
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
            for (double width : new double[]{720, 1199, 1200, 1202, 1366}) {
                prepareViewport(ctrl, root[0], width, 900, theme);
                runFx(() -> {
                    assertEquals(ctrl.getScrollPane().getWidth() >= ContributionsController.BREAKPOINT_WIDE,
                            ctrl.isWideLayout(), "Layout must follow the available content width");
                    HBox header = (HBox) ctrl.getTableBoxStar().getChildren().get(0);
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
                        Label title = (Label) row.getChildren().get(1);
                        Label author = (Label) row.getChildren().get(2);
                        Label type = (Label) row.getChildren().get(3);
                        assertTrue(title.getWidth() >= 120, "Dataset titles need at least 120px");
                        assertEquals("Google Sans", title.getFont().getFamily());
                        assertEquals(14, title.getFont().getSize());
                        assertTrue(title.getTooltip().getText().startsWith(title.getText()));
                        assertReadable(title, row);
                        assertReadable(author, row);
                        assertReadable(type, type);
                        assertReadable((Label) row.getChildren().get(0), (Region) row.getChildren().get(0));
                        Node lastCell = row.getChildren().get(5);
                        assertTrue(lastCell.getBoundsInParent().getMaxX() <= row.getWidth(), "Counts must fit in the row");
                        row.pseudoClassStateChanged(PseudoClass.getPseudoClass("hover"), true);
                        row.applyCss();
                        assertReadable(title, row);
                        assertReadable(author, row);
                        row.pseudoClassStateChanged(PseudoClass.getPseudoClass("hover"), false);
                    }
                });
            }
        }
    }

    private static void assertReadable(Label label, Region surface) {
        Color foreground = (Color) label.getTextFill();
        Color background = (Color) surface.getBackground().getFills().get(0).getFill();
        double a = luminance(foreground), b = luminance(background);
        double contrast = (Math.max(a, b) + 0.05) / (Math.min(a, b) + 0.05);
        assertTrue(contrast >= 4.5, () -> label.getText() + " contrast is " + contrast);
    }

    private static double luminance(Color color) {
        double[] channels = {color.getRed(), color.getGreen(), color.getBlue()};
        for (int i = 0; i < channels.length; i++) {
            double c = channels[i];
            channels[i] = c <= 0.04045 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
        }
        return channels[0] * 0.2126 + channels[1] * 0.7152 + channels[2] * 0.0722;
    }
}
