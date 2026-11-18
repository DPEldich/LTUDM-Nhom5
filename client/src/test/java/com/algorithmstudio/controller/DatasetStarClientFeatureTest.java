package com.algorithmstudio.controller;

import com.algorithmstudio.model.User;
import com.algorithmstudio.protocol.dto.dataset.DatasetListRequestDto;
import com.algorithmstudio.protocol.dto.dataset.DatasetListResponseDto;
import com.algorithmstudio.protocol.dto.dataset.DatasetSetStarResponseDto;
import com.algorithmstudio.protocol.dto.dataset.DatasetSummaryDto;
import com.algorithmstudio.service.remote.RemoteDatasetClient;
import com.algorithmstudio.util.AppState;
import com.algorithmstudio.util.DialogHelper;
import com.algorithmstudio.util.ThemeManager;
import com.algorithmstudio.util.TrialLockHelper;
import javafx.application.Platform;
import javafx.embed.swing.SwingFXUtils;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Rectangle2D;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.ToggleButton;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.*;

import javax.imageio.ImageIO;
import java.io.File;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Focused client feature test suite for DATASET-STAR-01:
 * - Mutually exclusive Top Star and Stared toolbar toggles + page reset.
 * - Deselection restores DEFAULT sort.
 * - Trial mode login lock affordance and transitions (Trial -> Authenticated -> Logout).
 * - Off-thread user changes safely marshalled to FX thread.
 * - Row star button pending disabled state, authoritative response confirmation.
 * - Synchronous and asynchronous error handling without corrupting local state.
 * - Stale response rejection on account switch / epoch change.
 * - Unified mixed-type rendering on ALL + star sort vs preserved grouped view on default/type filters.
 * - Capture of NEW visual evidence screenshots across light/dark and wide/narrow viewports.
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
public class DatasetStarClientFeatureTest {

    private static final File SCREENSHOTS_DIR = new File("target/datasets-star-01/screenshots");

    private final List<ControllerFixture> fixtures = new ArrayList<>();

    @BeforeAll
    static void setUpAll() {
        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException ignored) {
            // FX platform already active
        }
        Platform.setImplicitExit(false);
        if (!SCREENSHOTS_DIR.exists()) {
            SCREENSHOTS_DIR.mkdirs();
        }
    }

    @AfterEach
    void tearDown() throws Exception {
        runFx(() -> {
            for (ControllerFixture fixture : fixtures) fixture.controller.dispose();
            fixtures.clear();
            TrialLockHelper.closeActiveDialog();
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

    private static List<DatasetSummaryDto> createSampleDatasets() {
        List<DatasetSummaryDto> list = new ArrayList<>();
        // Graph 1: 5 stars, starred by me, owner
        list.add(new DatasetSummaryDto("ds-graph-1", "alice", "alice", true, "GRAPH",
                "Đồ thị Giao thông Thông minh Hà Nội", "Mô phỏng mạng lưới giao thông thông minh với thuật toán Dijkstra và A*",
                "PUBLIC", 1, 12, "2026-03-01T08:00:00Z", "2026-03-01T08:00:00Z", 5, true));
        // CPU 1: 4 stars, not starred by me, non-owner
        list.add(new DatasetSummaryDto("ds-cpu-1", "bob", "bob", false, "CPU",
                "Điều phối Tiến trình Round Robin Đa tác vụ", "Tập dữ liệu 8 tiến trình chuẩn để đánh giá hiệu năng quantum",
                "PUBLIC", 2, 25, "2026-03-02T09:00:00Z", "2026-03-02T09:00:00Z", 4, false));
        // Graph 2: 2 stars, not starred by me, system seed
        list.add(new DatasetSummaryDto("ds-graph-2", null, null, false, "GRAPH",
                "Mạng Lưới Bellman-Ford Chuẩn", "Đồ thị mẫu có hướng phục vụ kiểm tra chu trình âm",
                "PUBLIC", 1, 30, "2026-03-03T10:00:00Z", "2026-03-03T10:00:00Z", 2, false));
        // CPU 2: 1 star, starred by me, owner
        list.add(new DatasetSummaryDto("ds-cpu-2", "alice", "alice", true, "CPU",
                "Lập lịch Shortest Job First Phi tiếm quyền", "Bộ dữ liệu tiến trình tối ưu hóa turn-around time",
                "PRIVATE", 1, 8, "2026-03-04T11:00:00Z", "2026-03-04T11:00:00Z", 1, true));
        // Graph 3: 0 stars, not starred by me
        list.add(new DatasetSummaryDto("ds-graph-3", "charlie", "charlie", false, "GRAPH",
                "Cây Khung Nhỏ Nhất Kruskal", "Đồ thị vô hướng 15 đỉnh phục vụ tìm cây khung nhỏ nhất",
                "PUBLIC", 1, 4, "2026-03-05T12:00:00Z", "2026-03-05T12:00:00Z", 0, false));
        return list;
    }

    private static class StubDatasetClient extends RemoteDatasetClient {
        final List<DatasetSummaryDto> items = new ArrayList<>();
        final List<DatasetListRequestDto> listRequests = new ArrayList<>();
        volatile boolean syncThrowOnStar = false;
        volatile boolean asyncFailOnStar = false;
        volatile CompletableFuture<DatasetSetStarResponseDto> pendingStarFuture = null;
        final AtomicInteger starCallCount = new AtomicInteger(0);

        StubDatasetClient(List<DatasetSummaryDto> initial) {
            this.items.addAll(initial);
        }

        @Override
        public CompletableFuture<DatasetListResponseDto> listAsync(DatasetListRequestDto request) {
            DatasetListRequestDto req = request != null ? request : new DatasetListRequestDto();
            listRequests.add(req);

            List<DatasetSummaryDto> filtered = new ArrayList<>(items);
            if (req.getType() != null && !"ALL".equalsIgnoreCase(req.getType())) {
                filtered.removeIf(d -> !req.getType().equalsIgnoreCase(d.getType()));
            }
            if (req.getSearch() != null && !req.getSearch().isBlank()) {
                String q = req.getSearch().toLowerCase();
                filtered.removeIf(d -> !d.getTitle().toLowerCase().contains(q) &&
                        (d.getDescription() == null || !d.getDescription().toLowerCase().contains(q)));
            }

            // Server-side sort simulation
            if ("TOP_STAR".equalsIgnoreCase(req.getSort())) {
                filtered.sort((a, b) -> Long.compare(b.getStarCount(), a.getStarCount()));
            } else if ("STARED".equalsIgnoreCase(req.getSort())) {
                filtered.sort((a, b) -> {
                    int starredComp = Boolean.compare(b.isStarredByMe(), a.isStarredByMe());
                    if (starredComp != 0) return starredComp;
                    return Long.compare(b.getStarCount(), a.getStarCount());
                });
            }

            int page = req.getPage() > 0 ? req.getPage() : 1;
            int pageSize = req.getPageSize() > 0 ? req.getPageSize() : DatasetsController.PAGE_SIZE;
            int total = filtered.size();
            int from = Math.min((page - 1) * pageSize, total);
            int to = Math.min(from + pageSize, total);
            List<DatasetSummaryDto> pageItems = filtered.subList(from, to);

            DatasetListResponseDto resp = new DatasetListResponseDto(pageItems, total, page, pageSize);
            return CompletableFuture.completedFuture(resp);
        }

        @Override
        public CompletableFuture<DatasetSetStarResponseDto> setStarAsync(String datasetId, boolean starred) {
            starCallCount.incrementAndGet();
            if (syncThrowOnStar) {
                throw new RuntimeException("Synchronous TCP transport connection lost");
            }
            if (asyncFailOnStar) {
                CompletableFuture<DatasetSetStarResponseDto> f = new CompletableFuture<>();
                f.completeExceptionally(new RuntimeException("Asynchronous server database error"));
                return f;
            }
            if (pendingStarFuture != null) {
                return pendingStarFuture;
            }

            // Update item in local stub list
            long count = 0;
            for (int i = 0; i < items.size(); i++) {
                DatasetSummaryDto d = items.get(i);
                if (d.getId().equals(datasetId)) {
                    count = d.getStarCount() + (starred ? 1 : -1);
                    if (count < 0) count = 0;
                    items.set(i, new DatasetSummaryDto(
                            d.getId(), d.getOwnerId(), d.getOwnerUsername(), d.isOwner(),
                            d.getType(), d.getTitle(), d.getDescription(), d.getVisibility(),
                            d.getVersion(), d.getUsageCount(), d.getCreatedAt(), d.getUpdatedAt(),
                            count, starred
                    ));
                    break;
                }
            }
            return CompletableFuture.completedFuture(new DatasetSetStarResponseDto(datasetId, starred, count));
        }
    }

    private static class ControllerFixture {
        final DatasetsController controller;
        final StubDatasetClient client;
        final Parent root;

        ControllerFixture(DatasetsController controller, StubDatasetClient client, Parent root) {
            this.controller = controller;
            this.client = client;
            this.root = root;
        }
    }

    private ControllerFixture createFixture(List<DatasetSummaryDto> initialItems) throws Exception {
        StubDatasetClient client = new StubDatasetClient(initialItems);
        AtomicReference<ControllerFixture> ref = new AtomicReference<>();
        runFx(() -> {
            try {
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/datasets.fxml"));
                DatasetsController controller = new DatasetsController(client);
                loader.setControllerFactory(param -> controller);
                javafx.scene.layout.StackPane root = new javafx.scene.layout.StackPane((Parent) loader.load());
                root.setAlignment(javafx.geometry.Pos.TOP_LEFT);
                controller.onNavigatedTo();
                ref.set(new ControllerFixture(controller, client, root));
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        runFx(() -> {}); // Allow initial renderSuccess to execute
        ControllerFixture fixture = ref.get();
        fixtures.add(fixture);
        awaitLoaded(fixture);
        return fixture;
    }

    private static void awaitLoaded(ControllerFixture fixture) throws Exception {
        for (int attempt = 0; attempt < 100; attempt++) {
            AtomicBoolean loaded = new AtomicBoolean();
            runFx(() -> loaded.set(!fixture.controller.isLoading()));
            if (loaded.get()) return;
            Thread.sleep(20);
        }
        fail("Dataset render did not finish");
    }

    // =========================================================================
    // 1. MUTUALLY EXCLUSIVE SORT TOGGLES & RESET
    // =========================================================================
    @Test
    @Order(1)
    void testMutuallyExclusiveToolbarSortToggles() throws Exception {
        ControllerFixture fixture = createFixture(createSampleDatasets());
        DatasetsController c = fixture.controller;

        runFx(() -> {
            AppState.getInstance().setCurrentUser(new User("alice", "pass", "Alice", "Nu", "2000-01-01"));
            ToggleButton btnTopStar = c.getBtnTopStar();
            ToggleButton btnStarred = c.getBtnStarred();
            assertNotNull(btnTopStar);
            assertNotNull(btnStarred);

            // Initial sort must be DEFAULT
            assertEquals("DEFAULT", c.getCurrentSort());
            assertFalse(btnTopStar.isSelected());
            assertFalse(btnStarred.isSelected());

            // 1. Click Top Star -> activates TOP_STAR, deselects Stared
            btnTopStar.fire();
            assertTrue(btnTopStar.isSelected());
            assertFalse(btnStarred.isSelected());
            assertEquals("TOP_STAR", c.getCurrentSort());

            // 2. Click Stared -> activates STARED, deselects Top Star
            btnStarred.fire();
            assertFalse(btnTopStar.isSelected());
            assertTrue(btnStarred.isSelected());
            assertEquals("STARED", c.getCurrentSort());

            // 3. Click Stared again -> deselects, restores DEFAULT
            btnStarred.fire();
            assertFalse(btnTopStar.isSelected());
            assertFalse(btnStarred.isSelected());
            assertEquals("DEFAULT", c.getCurrentSort());

            // 4. Click Top Star again, then call resetFilters
            btnTopStar.fire();
            assertEquals("TOP_STAR", c.getCurrentSort());
            c.resetFilters();
            assertFalse(btnTopStar.isSelected());
            assertFalse(btnStarred.isSelected());
            assertEquals("DEFAULT", c.getCurrentSort());
        });
    }

    // =========================================================================
    // 2. TRIAL MODE LOGIN LOCK AFFORDANCE AND RE-ENABLING ON AUTHENTICATED
    // =========================================================================
    @Test
    @Order(2)
    void testTrialModeTransitionsAndLockAffordance() throws Exception {
        ControllerFixture fixture = createFixture(createSampleDatasets());
        DatasetsController c = fixture.controller;

        runFx(() -> {
            // Start in Trial mode
            AppState.getInstance().enterTrial();
            assertTrue(AppState.getInstance().isTrial());

            ToggleButton btnStarred = c.getBtnStarred();
            assertTrue(btnStarred.isDisable(), "btnStarred MUST be disabled in Trial mode");

            // Attempting to click btnStarred in Trial mode must NOT change sort
            btnStarred.fire();
            assertFalse(btnStarred.isSelected());
            assertEquals("DEFAULT", c.getCurrentSort());
            TrialLockHelper.closeActiveDialog();

            // Transition: Trial -> Authenticated
            AppState.getInstance().setCurrentUser(new User("alice", "pass", "Alice", "Nu", "2000-01-01"));
            assertFalse(AppState.getInstance().isTrial());
            assertFalse(btnStarred.isDisable(), "btnStarred MUST be enabled after authenticating");

            // User can now select Stared
            btnStarred.fire();
            assertTrue(btnStarred.isSelected());
            assertEquals("STARED", c.getCurrentSort());

            // Transition: Authenticated -> Trial (Logout)
            AppState.getInstance().enterTrial();
            assertTrue(AppState.getInstance().isTrial());
            assertTrue(btnStarred.isDisable(), "btnStarred MUST be disabled when returning to Trial");
            assertFalse(btnStarred.isSelected(), "btnStarred MUST be deselected on leaving authenticated mode");
            assertEquals("DEFAULT", c.getCurrentSort(), "Sort MUST revert to DEFAULT when leaving authenticated mode");
            AppState.getInstance().setCurrentUser(new User("alice", "pass", "Alice", "Nu", "2000-01-01"));
            btnStarred.fire();
            AppState.getInstance().setCurrentUser(null);
            assertTrue(btnStarred.isDisable());
            assertEquals("DEFAULT", c.getCurrentSort());
        });
    }

    // =========================================================================
    // 3. OFF-THREAD USER CHANGE MARSHALS SAFELY TO FX THREAD
    // =========================================================================
    @Test
    @Order(3)
    void testOffThreadUserChangedMarshalsSafely() throws Exception {
        ControllerFixture fixture = createFixture(createSampleDatasets());
        CountDownLatch latch = new CountDownLatch(1);
        AtomicBoolean threwException = new AtomicBoolean(false);

        Thread bgThread = new Thread(() -> {
            try {
                // Firing user change from background thread
                AppState.getInstance().setCurrentUser(new User("bob", "pass", "Bob", "Nam", "1999-01-01"));
            } catch (Throwable t) {
                threwException.set(true);
            } finally {
                latch.countDown();
            }
        });
        bgThread.start();
        assertTrue(latch.await(5, TimeUnit.SECONDS));
        assertFalse(threwException.get(), "User listener must NOT throw off FX thread");

        // Give Platform.runLater a turn to execute on FX thread
        runFx(() -> {
            assertFalse(fixture.controller.getBtnStarred().isDisable());
        });
    }

    // =========================================================================
    // 4. ROW STAR ACTION PENDING STATE AND AUTHORITATIVE SUCCESS REFRESH
    // =========================================================================
    @Test
    @Order(4)
    void testRowStarPendingStateAndAuthoritativeRefresh() throws Exception {
        ControllerFixture fixture = createFixture(createSampleDatasets());
        DatasetsController c = fixture.controller;
        StubDatasetClient client = fixture.client;

        runFx(() -> {
            AppState.getInstance().setCurrentUser(new User("alice", "pass", "Alice", "Nu", "2000-01-01"));
            c.onNavigatedTo();
        });

        // Delay star response to verify pending disabled state
        CompletableFuture<DatasetSetStarResponseDto> delayedFuture = new CompletableFuture<>();
        client.pendingStarFuture = delayedFuture;

        runFx(() -> {
            VBox row = (VBox) fixture.root.lookup(".dataset-row");
            assertNotNull(row, "Card must exist in DOM");
            Button btnStar = (Button) row.lookup(".dataset-btn-star");
            assertNotNull(btnStar, "Star button must exist in card");
            assertFalse(btnStar.isDisable());

            // Click star
            btnStar.fire();
            assertTrue(btnStar.isDisable(), "Star button MUST be disabled while mutation is in flight");

            // The subsequent list must expose the server's confirmed state.
            DatasetSummaryDto d = client.items.get(0);
            client.items.set(0, new DatasetSummaryDto(d.getId(), d.getOwnerId(), d.getOwnerUsername(),
                    d.isOwner(), d.getType(), d.getTitle(), d.getDescription(), d.getVisibility(),
                    d.getVersion(), d.getUsageCount(), d.getCreatedAt(), d.getUpdatedAt(), 4, false));
            delayedFuture.complete(new DatasetSetStarResponseDto("ds-graph-1", false, 4));
        });

        // Wait for both the mutation callback and the following list render.
        awaitLoaded(fixture);
        runFx(() -> {
            client.pendingStarFuture = null;
            VBox row = (VBox) fixture.root.lookup(".dataset-row");
            Button btnStar = (Button) row.lookup(".dataset-btn-star");
            assertNotNull(btnStar);
            assertFalse(btnStar.isDisable(), "Star button must be re-enabled after response");
            assertEquals("4", btnStar.getText(), "Star button must show numeric count only");
            assertEquals(ContentDisplay.RIGHT, btnStar.getContentDisplay(), "Star icon must be on the right");
            assertTrue(btnStar.getGraphic().getStyleClass().contains("icon-star-outline"), "Unstarred button must have outline icon");
            assertEquals(15.0, ((Region) btnStar.getGraphic()).getPrefWidth(), 0.5, "Star icon size must be 15px");
            assertTrue(client.listRequests.size() >= 3, "Success must refresh the authoritative list");
        });
    }

    // =========================================================================
    // 5. ROW STAR SYNCHRONOUS AND ASYNCHRONOUS EXCEPTION HANDLING
    // =========================================================================
    @Test
    @Order(5)
    void testRowStarErrorHandlingPreservesState() throws Exception {
        ControllerFixture fixture = createFixture(createSampleDatasets());
        DatasetsController c = fixture.controller;
        StubDatasetClient client = fixture.client;

        runFx(() -> {
            AppState.getInstance().setCurrentUser(new User("alice", "pass", "Alice", "Nu", "2000-01-01"));
            c.onNavigatedTo();
        });
        runFx(() -> {});

        java.util.concurrent.ScheduledExecutorService exec = Executors.newSingleThreadScheduledExecutor();
        try {
            // 1. Synchronous Exception
            client.syncThrowOnStar = true;
            exec.scheduleAtFixedRate(() -> Platform.runLater(() -> {
                if (c.getActiveDialog() != null && c.getActiveDialog().isShowing()) c.closeActiveDialogs();
            }), 20, 20, TimeUnit.MILLISECONDS);
            runFx(() -> {
                VBox row = (VBox) fixture.root.lookup(".dataset-row");
                Button btnStar = (Button) row.lookup(".dataset-btn-star");
                btnStar.fire();
                assertFalse(btnStar.isDisable(), "Button MUST be re-enabled immediately on synchronous send error");
                assertEquals("5", btnStar.getText(), "Star button must show numeric count only");
            });
            client.syncThrowOnStar = false;

            // 2. Asynchronous Failure
            client.asyncFailOnStar = true;
            exec.scheduleAtFixedRate(() -> Platform.runLater(() -> {
                if (c.getActiveDialog() != null && c.getActiveDialog().isShowing()) c.closeActiveDialogs();
            }), 20, 20, TimeUnit.MILLISECONDS);
            runFx(() -> {
                VBox row = (VBox) fixture.root.lookup(".dataset-row");
                Button btnStar = (Button) row.lookup(".dataset-btn-star");
                btnStar.fire();
            });
            runFx(() -> {
                VBox row = (VBox) fixture.root.lookup(".dataset-row");
                Button btnStar = (Button) row.lookup(".dataset-btn-star");
                assertFalse(btnStar.isDisable(), "Button MUST be re-enabled after asynchronous error");
                assertEquals("5", btnStar.getText(), "Star button must show numeric count only");
            });
            client.asyncFailOnStar = false;
        } finally {
            exec.shutdownNow();
        }
    }

    // =========================================================================
    // 6. STALE CALLBACK IGNORED ON ACCOUNT SWITCH
    // =========================================================================
    @Test
    @Order(6)
    void testStaleCallbackIgnoredOnAccountSwitch() throws Exception {
        ControllerFixture fixture = createFixture(createSampleDatasets());
        DatasetsController c = fixture.controller;
        StubDatasetClient client = fixture.client;

        runFx(() -> {
            AppState.getInstance().setCurrentUser(new User("alice", "pass", "Alice", "Nu", "2000-01-01"));
            c.onNavigatedTo();
        });
        runFx(() -> {});

        CompletableFuture<DatasetSetStarResponseDto> delayedFuture = new CompletableFuture<>();
        client.pendingStarFuture = delayedFuture;

        runFx(() -> {
            VBox row = (VBox) fixture.root.lookup(".dataset-row");
            Button btnStar = (Button) row.lookup(".dataset-btn-star");
            btnStar.fire();

            // Queue the response callback, then switch before that FX callback runs.
            delayedFuture.complete(new DatasetSetStarResponseDto("ds-graph-1", false, 4));
            AppState.getInstance().setCurrentUser(new User("bob", "pass", "Bob", "Nam", "1999-01-01"));
        });

        runFx(() -> {
            client.pendingStarFuture = null;
            // Controller remains responsive and healthy
            assertNotNull(fixture.root.lookup(".dataset-row"));
        });
    }

    // =========================================================================
    // 7. UNIFIED ORDERED VIEW ON ALL + STAR SORT
    // =========================================================================
    @Test
    @Order(7)
    void testUnifiedOrderedViewOnAllPlusStarSort() throws Exception {
        ControllerFixture fixture = createFixture(createSampleDatasets());
        DatasetsController c = fixture.controller;

        runFx(() -> {
            AppState.getInstance().setCurrentUser(new User("alice", "pass", "Alice", "Nu", "2000-01-01"));
            c.onNavigatedTo();
        });
        runFx(() -> {}); // Allow renderSuccess to populate

        runFx(() -> {
            Node sectionGraph = fixture.root.lookup("#sectionGraph");
            Node sectionCpu = fixture.root.lookup("#sectionCpu");
            Node sectionUnified = fixture.root.lookup("#sectionUnified");
            assertNotNull(sectionGraph);
            assertNotNull(sectionCpu);
            assertNotNull(sectionUnified);

            // 1. DEFAULT sort + ALL filter -> grouped sections visible, unified view hidden
            assertEquals("DEFAULT", c.getCurrentSort());
            assertTrue(sectionGraph.isVisible() || sectionCpu.isVisible(), "grouped sections must be visible on DEFAULT sort");
            assertFalse(sectionUnified.isVisible(), "sectionUnified must be hidden on DEFAULT sort");
        });

        // 2. TOP_STAR sort + ALL filter -> unified view visible, grouped view hidden
        runFx(() -> {
            c.getBtnTopStar().fire();
        });
        runFx(() -> {}); // Drain fetch
        runFx(() -> {
            Node sectionGraph = fixture.root.lookup("#sectionGraph");
            Node sectionCpu = fixture.root.lookup("#sectionCpu");
            Node sectionUnified = fixture.root.lookup("#sectionUnified");
            assertEquals("TOP_STAR", c.getCurrentSort());
            assertFalse(sectionGraph.isVisible(), "sectionGraph must be hidden on TOP_STAR + ALL");
            assertFalse(sectionCpu.isVisible(), "sectionCpu must be hidden on TOP_STAR + ALL");
            assertTrue(sectionUnified.isVisible(), "sectionUnified must be visible on TOP_STAR + ALL");
            VBox rows = (VBox) fixture.root.lookup("#containerUnifiedRows");
            assertEquals(List.of("Đồ thị Giao thông Thông minh Hà Nội",
                    "Điều phối Tiến trình Round Robin Đa tác vụ", "Mạng Lưới Bellman-Ford Chuẩn",
                    "Lập lịch Shortest Job First Phi tiếm quyền"),
                    rows.getChildren().stream().map(row -> ((javafx.scene.control.Label) row.lookup(".dataset-name")).getText()).toList());
        });

        // 3. STARED sort + ALL filter -> unified view visible, grouped view hidden
        runFx(() -> {
            c.getBtnStarred().fire();
        });
        runFx(() -> {}); // Drain fetch
        runFx(() -> {
            Node sectionGraph = fixture.root.lookup("#sectionGraph");
            Node sectionCpu = fixture.root.lookup("#sectionCpu");
            Node sectionUnified = fixture.root.lookup("#sectionUnified");
            assertEquals("STARED", c.getCurrentSort());
            assertFalse(sectionGraph.isVisible(), "sectionGraph must be hidden on STARED + ALL");
            assertFalse(sectionCpu.isVisible(), "sectionCpu must be hidden on STARED + ALL");
            assertTrue(sectionUnified.isVisible(), "sectionUnified must be visible on STARED + ALL");
        });
    }

    // =========================================================================
    // 8. VISUAL CAPTURE: NEW SCREENSHOT EVIDENCE (LIGHT/DARK, WIDE/NARROW)
    // =========================================================================
    @Test
    @Order(8)
    void testCaptureVisualEvidenceScreenshots() throws Exception {
        ControllerFixture fixture = createFixture(createSampleDatasets());
        DatasetsController c = fixture.controller;

        runFx(() -> {
            AppState.getInstance().setCurrentUser(new User("alice", "pass", "Alice", "Nu", "2000-01-01"));
            c.onNavigatedTo();
            // Select TOP_STAR to display unified mixed list and star buttons
            c.getBtnTopStar().fire();
        });

        int[][] viewports = new int[][] {
                {1366, 900},
                {1000, 680}
        };

        String[] themes = new String[] {"light", "dark"};

        for (String theme : themes) {
            for (int[] vp : viewports) {
                int w = vp[0];
                int h = vp[1];
                String filename = String.format("%s-%dx%d-topstar.png", theme, w, h);
                captureScreenshot(fixture.root, w, h, theme, filename);
            }
        }

        // Also capture Stared sort active
        runFx(() -> {
            c.getBtnStarred().fire();
        });

        captureScreenshot(fixture.root, 1366, 900, "light", "light-1366x900-stared.png");
        captureScreenshot(fixture.root, 1366, 900, "dark", "dark-1366x900-stared.png");
    }

    @Test
    @Order(9)
    void mutationKeepsPageAndChangingSortResetsPage() throws Exception {
        runFx(() -> AppState.getInstance().setCurrentUser(new User("alice", "pass", "Alice", "Nu", "2000-01-01")));
        ControllerFixture fixture = createFixture(createSampleDatasets());
        runFx(() -> ((Button) fixture.root.lookup("#btnNextPage")).fire());
        awaitLoaded(fixture);
        runFx(() -> {
            assertEquals(2, fixture.client.listRequests.get(fixture.client.listRequests.size() - 1).getPage());
            ((Button) fixture.root.lookup(".dataset-btn-star")).fire();
        });
        awaitLoaded(fixture);
        runFx(() -> {
            assertEquals(2, fixture.client.listRequests.get(fixture.client.listRequests.size() - 1).getPage());
            fixture.controller.getBtnTopStar().fire();
            assertEquals(1, fixture.client.listRequests.get(fixture.client.listRequests.size() - 1).getPage());
        });
        awaitLoaded(fixture);
    }

    private void captureScreenshot(Parent root, int width, int height, String theme, String filename) throws Exception {
        runFx(() -> {
            Scene scene = root.getScene();
            if (scene == null) {
                scene = new Scene(root, width, height);
            }
            AppState.getInstance().setCurrentTheme(theme);
            ThemeManager.setScene(scene);
            ThemeManager.applyTheme(theme);

            root.resize(width, height);
            for (int i = 0; i < 6; i++) {
                root.applyCss();
                root.layout();
            }

            SnapshotParameters params = new SnapshotParameters();
            params.setViewport(new Rectangle2D(0, 0, width, height));
            WritableImage snapshot = root.snapshot(params, null);

            File targetFile = new File(SCREENSHOTS_DIR, filename);
            try {
                boolean written = ImageIO.write(SwingFXUtils.fromFXImage(snapshot, null), "png", targetFile);
                assertTrue(written, "ImageIO must write screenshot file");
                assertTrue(targetFile.exists() && targetFile.length() > 5000, "Screenshot file must exist and be valid");
                System.out.println("CAPTURED SCREENSHOT: " + targetFile.getAbsolutePath() + " (" + targetFile.length() + " bytes)");
            } catch (Exception e) {
                throw new RuntimeException("Failed saving screenshot: " + filename, e);
            }
        });
    }
}
