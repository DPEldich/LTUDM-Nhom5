package com.algorithmstudio.controller;

import com.algorithmstudio.model.CpuRequest;
import com.algorithmstudio.model.GraphRequest;
import com.algorithmstudio.model.User;
import com.algorithmstudio.protocol.dto.dataset.DatasetDetailDto;
import com.algorithmstudio.protocol.dto.dataset.DatasetListRequestDto;
import com.algorithmstudio.protocol.dto.dataset.DatasetListResponseDto;
import com.algorithmstudio.protocol.dto.dataset.DatasetSummaryDto;
import com.algorithmstudio.protocol.error.ErrorCode;
import com.algorithmstudio.protocol.error.ProtocolSyntaxException;
import com.algorithmstudio.service.input.CpuInputParser;
import com.algorithmstudio.service.input.GraphInputParser;
import com.algorithmstudio.service.input.InputSupport;
import com.algorithmstudio.service.remote.ClientSessionCoordinator;
import com.algorithmstudio.service.remote.RemoteDatasetClient;
import com.algorithmstudio.util.AppState;
import com.algorithmstudio.util.DatasetExportHelper;
import com.algorithmstudio.util.ThemeManager;
import com.algorithmstudio.util.TrialLockHelper;
import javafx.application.Platform;
import javafx.embed.swing.SwingFXUtils;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Bounds;
import javafx.geometry.Rectangle2D;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.*;
import javafx.scene.image.WritableImage;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.paint.Paint;
import javafx.scene.shape.SVGPath;
import javafx.scene.text.Text;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiFunction;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Focused client tests for DATASET-DOWNLOAD-01:
 * - Bottom-row download controls placement, accessibility, tooltip, icon-only button, JSON/XML options.
 * - Uses DATASET_GET (RemoteDatasetClient.getAsync) only; never DATASET_LOAD.
 * - Graph & CPU JSON/XML download -> UTF-8 write -> reimport via GraphInputParser / CpuInputParser.
 * - Save dialog cancellation is harmless and restores controls.
 * - Stale private card (FORBIDDEN), synchronous transport error, and write failure handling.
 * - Pending disabled state and restoration across async operations.
 * - Stale response rejection on logout / navigation / during open Save dialog.
 * - Trial mode lock wrappers and login prompt behavior.
 * - Narrow card layout (460px, 340px) and Light/Dark theme visual capture.
 */
public class DatasetDownloadClientFeatureTest {

    private static final File SCREENSHOTS_DIR = new File("target/datasets-download-01/screenshots");

    private final List<ControllerFixture> fixtures = new ArrayList<>();

    @BeforeAll
    static void setupFx() {
        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException ignored) {}
        Platform.setImplicitExit(false);
        SCREENSHOTS_DIR.mkdirs();
    }

    @AfterEach
    void tearDown() throws Exception {
        runFx(() -> {
            for (ControllerFixture f : fixtures) {
                f.controller.dispose();
            }
            fixtures.clear();
            TrialLockHelper.closeActiveDialog();
            AppState.getInstance().setCurrentUser(null);
            AppState.getInstance().exitToLogin();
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
        cf.get(15, TimeUnit.SECONDS);
    }

    private static void waitForCondition(String desc, BooleanSupplier condition) throws Exception {
        long deadline = System.currentTimeMillis() + 8000;
        while (System.currentTimeMillis() < deadline) {
            AtomicBoolean ok = new AtomicBoolean(false);
            runFx(() -> ok.set(condition.getAsBoolean()));
            if (ok.get()) {
                return;
            }
            Thread.sleep(20);
        }
        fail("Timed out waiting for: " + desc);
    }

    private static class StubDownloadDatasetClient extends RemoteDatasetClient {
        final List<DatasetSummaryDto> items = new ArrayList<>();
        final Map<String, DatasetDetailDto> detailsById = new HashMap<>();
        final AtomicInteger getCallCount = new AtomicInteger(0);
        final AtomicInteger loadCallCount = new AtomicInteger(0);
        final AtomicReference<String> lastGetDatasetId = new AtomicReference<>();
        volatile CompletableFuture<DatasetDetailDto> pendingGetFuture = null;
        volatile RuntimeException syncThrowOnGet = null;
        volatile Throwable asyncFailOnGet = null;

        StubDownloadDatasetClient(List<DatasetSummaryDto> initial, Map<String, DatasetDetailDto> details) {
            this.items.addAll(initial);
            this.detailsById.putAll(details);
        }

        @Override
        public CompletableFuture<DatasetListResponseDto> listAsync(DatasetListRequestDto request) {
            int pageSize = request != null && request.getPageSize() > 0 ? request.getPageSize() : DatasetsController.PAGE_SIZE;
            int page = request != null && request.getPage() > 0 ? request.getPage() : 1;
            List<DatasetSummaryDto> subList = items.stream()
                    .skip((long) (page - 1) * pageSize)
                    .limit(pageSize)
                    .toList();
            return CompletableFuture.completedFuture(new DatasetListResponseDto(new ArrayList<>(subList), items.size(), page, pageSize));
        }

        @Override
        public CompletableFuture<DatasetDetailDto> getAsync(String datasetId) {
            getCallCount.incrementAndGet();
            lastGetDatasetId.set(datasetId);
            if (syncThrowOnGet != null) {
                throw syncThrowOnGet;
            }
            if (asyncFailOnGet != null) {
                return CompletableFuture.failedFuture(asyncFailOnGet);
            }
            if (pendingGetFuture != null) {
                return pendingGetFuture;
            }
            DatasetDetailDto detail = detailsById.get(datasetId);
            if (detail == null) {
                return CompletableFuture.failedFuture(
                        new ProtocolSyntaxException(ErrorCode.NOT_FOUND, "Không tìm thấy tài nguyên yêu cầu."));
            }
            return CompletableFuture.completedFuture(detail);
        }

        @Override
        public CompletableFuture<DatasetDetailDto> loadAsync(String datasetId, String idempotencyKey) {
            loadCallCount.incrementAndGet();
            throw new AssertionError("Download must NEVER call DATASET_LOAD!");
        }
    }

    private static class TestableDownloadController extends DatasetsController {
        final List<Alert.AlertType> alertTypes = Collections.synchronizedList(new ArrayList<>());
        final List<String> alertMessages = Collections.synchronizedList(new ArrayList<>());
        final AtomicInteger saveDialogCalls = new AtomicInteger(0);
        final AtomicReference<String> lastSuggestedFileName = new AtomicReference<>();
        final AtomicReference<DatasetExportHelper.ExportFormat> lastRequestedFormat = new AtomicReference<>();
        volatile BiFunction<String, DatasetExportHelper.ExportFormat, File> saveDialogHandler = (name, fmt) -> null;

        TestableDownloadController(RemoteDatasetClient client) {
            super(client);
        }

        @Override
        File chooseDatasetSaveFile(String suggestedFileName, DatasetExportHelper.ExportFormat format) {
            saveDialogCalls.incrementAndGet();
            lastSuggestedFileName.set(suggestedFileName);
            lastRequestedFormat.set(format);
            return saveDialogHandler.apply(suggestedFileName, format);
        }

        @Override
        <T> Optional<T> showDatasetDialog(Dialog<T> dialog) {
            if (dialog instanceof Alert alert) {
                alertTypes.add(alert.getAlertType());
                String text = alert.getTitle() + " | " + alert.getHeaderText();
                if (alert.getDialogPane() != null) {
                    Node lbl = alert.getDialogPane().lookup(".dialog-message-label");
                    if (lbl instanceof Label l) {
                        text += " | " + l.getText();
                    }
                }
                alertMessages.add(text);
            }
            return Optional.empty();
        }
    }

    private static class ControllerFixture {
        final TestableDownloadController controller;
        final StubDownloadDatasetClient client;
        final StackPane root;
        final Scene scene;

        ControllerFixture(TestableDownloadController controller, StubDownloadDatasetClient client, StackPane root, Scene scene) {
            this.controller = controller;
            this.client = client;
            this.root = root;
            this.scene = scene;
        }
    }

    private ControllerFixture createFixture(List<DatasetSummaryDto> items, Map<String, DatasetDetailDto> details) throws Exception {
        StubDownloadDatasetClient client = new StubDownloadDatasetClient(items, details);
        AtomicReference<ControllerFixture> ref = new AtomicReference<>();
        runFx(() -> {
            try {
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/datasets.fxml"));
                TestableDownloadController controller = new TestableDownloadController(client);
                loader.setControllerFactory(param -> controller);
                Parent content = loader.load();
                StackPane root = new StackPane(content);
                root.setAlignment(javafx.geometry.Pos.TOP_LEFT);
                Scene scene = new Scene(root, 1200, 760);
                scene.getStylesheets().setAll(ThemeManager.getThemeStylesheets("light"));
                controller.onNavigatedTo();
                root.applyCss();
                root.layout();
                ref.set(new ControllerFixture(controller, client, root, scene));
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        ControllerFixture fixture = ref.get();
        fixtures.add(fixture);
        waitForCondition("Datasets rendered", () -> !fixture.controller.isLoading()
                && (items.isEmpty() || fixture.root.lookup(".dataset-row") != null));
        return fixture;
    }

    private static DatasetSummaryDto graphOwnerSummary() {
        return new DatasetSummaryDto(
                "graph-owner-1", "u1", "Alice Tran", true, "GRAPH",
                "Đồ thị A* / Mạng: kiểm thử?", "Graph desc",
                "PRIVATE", 2, 11L, "2026-01-01T00:00:00Z", "2026-01-01T00:00:00Z", 4L, true
        );
    }

    private static DatasetDetailDto graphOwnerDetail() {
        String canonical = """
                {
                  "nodes": ["A", "B & <1>", "C", "ISO_NODE"],
                  "edges": [["A", "B & <1>", 5], ["B & <1>", "C", 2147483647]],
                  "source": "A",
                  "destination": "C"
                }
                """;
        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("algorithm", "A*");
        meta.put("mode", "Directed");
        meta.put("source", "A");
        meta.put("destination", "C");
        return new DatasetDetailDto(graphOwnerSummary(), canonical, meta);
    }

    private static DatasetSummaryDto cpuPublicOtherSummary() {
        return new DatasetSummaryDto(
                "cpu-public-2", "u2", "Bob Le", false, "CPU",
                "CON", "CPU desc",
                "PUBLIC", 1, 7L, "2026-01-02T00:00:00Z", "2026-01-02T00:00:00Z", 2L, false
        );
    }

    private static DatasetDetailDto cpuPublicOtherDetail() {
        String canonical = """
                {
                  "processes": [
                    {"name": "P2 & <1>", "arrival": 2, "burst": 6, "priority": 3},
                    {"name": "P1", "arrival": 0, "burst": 4, "priority": 1},
                    {"name": "P4", "arrival": 4, "burst": 5, "priority": 2},
                    {"name": "P3", "arrival": 1, "burst": 2, "priority": 4}
                  ]
                }
                """;
        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("algorithm", "RR");
        meta.put("quantum", 3);
        return new DatasetDetailDto(cpuPublicOtherSummary(), canonical, meta);
    }

    private static DatasetSummaryDto systemSeedSummary() {
        return new DatasetSummaryDto(
                "seed-graph-3", null, null, false, "GRAPH",
                "Đồ thị chuẩn hệ thống", "System seed",
                "PUBLIC", 1, 99L, "2026-01-03T00:00:00Z", "2026-01-03T00:00:00Z", 12L, false
        );
    }

    @Test
    @DisplayName("1. Top action row has an unlabeled JSON/XML selector and download icon spaced before load/edit/delete")
    void testDownloadControlsPlacementAccessibilityAndDefaults() throws Exception {
        runFx(() -> AppState.getInstance().setCurrentUser(new User("alice", "pw", "Alice Tran", "Nữ", null)));
        List<DatasetSummaryDto> items = List.of(graphOwnerSummary(), cpuPublicOtherSummary(), systemSeedSummary());
        ControllerFixture fixture = createFixture(items, Map.of(
                graphOwnerSummary().getId(), graphOwnerDetail(),
                cpuPublicOtherSummary().getId(), cpuPublicOtherDetail()
        ));

        runFx(() -> {
            fixture.root.applyCss();
            fixture.root.layout();

            List<Node> rows = new ArrayList<>(fixture.root.lookupAll(".dataset-row"));
            assertEquals(3, rows.size());

            for (Node rowNode : rows) {
                assertNull(rowNode.lookup(".dataset-download-format-label"), "Format label must be removed");

                @SuppressWarnings("unchecked")
                ComboBox<String> cmb = (ComboBox<String>) rowNode.lookup(".dataset-download-format");
                assertNotNull(cmb, "Format ComboBox must exist on every card");
                assertEquals(List.of("JSON", "XML"), new ArrayList<>(cmb.getItems()));
                assertEquals("JSON", cmb.getValue(), "Default format must be JSON");
                assertEquals("Kiểu file", cmb.getAccessibleText());

                Button btnDownload = (Button) rowNode.lookup(".dataset-btn-download");
                assertNotNull(btnDownload, "Download button must exist on every card");
                assertTrue(btnDownload.getText() == null || btnDownload.getText().isEmpty(), "Download button must be icon-only");
                assertEquals(ContentDisplay.GRAPHIC_ONLY, btnDownload.getContentDisplay());
                assertNotNull(btnDownload.getGraphic(), "Download button must have icon graphic");
                assertEquals(16, ((Region) btnDownload.getGraphic()).getPrefWidth());
                assertNotNull(btnDownload.getTooltip(), "Download button must have tooltip");
                assertEquals("Tải bộ dữ liệu", btnDownload.getTooltip().getText());
                assertEquals("Tải bộ dữ liệu", btnDownload.getAccessibleText());

                Node downloadCluster = rowNode.lookup(".dataset-download-controls");
                Node visControl = rowNode.lookup(".dataset-visibility-segmented");
                if (visControl == null) {
                    visControl = rowNode.lookup(".dataset-visibility-label");
                }
                assertNotNull(downloadCluster);
                assertNotNull(visControl);

                Bounds cmbBounds = cmb.localToScene(cmb.getBoundsInLocal());
                Bounds btnBounds = btnDownload.localToScene(btnDownload.getBoundsInLocal());
                Bounds clusterBounds = downloadCluster.localToScene(downloadCluster.getBoundsInLocal());
                Node actions = rowNode.lookup(".dataset-actions");
                Node load = actions.lookup(".dataset-btn-load");
                Bounds loadBounds = load.localToScene(load.getBoundsInLocal());
                assertSame(downloadCluster, actions.lookup(".dataset-download-controls"));

                assertEquals(cmbBounds.getMaxX(), btnBounds.getMinX(), 0.5, "Format and download must form one adjoining group");
                assertEquals(btnBounds.getCenterY(), loadBounds.getCenterY(), 1.0, "Download and load must share the top row");
                for (String actionClass : List.of(".dataset-btn-load", ".dataset-btn-edit", ".dataset-btn-delete")) {
                    Node action = actions.lookup(actionClass);
                    if (action != null) {
                        Button button = (Button) action;
                        assertTrue(button.getText() == null || button.getText().isEmpty());
                        assertEquals(ContentDisplay.GRAPHIC_ONLY, button.getContentDisplay());
                        assertEquals(17, ((Region) button.getGraphic()).getPrefWidth());
                        assertFalse(button.getAccessibleText().isBlank());
                        assertNotNull(button.getTooltip());
                        Bounds bounds = action.localToScene(action.getBoundsInLocal());
                        assertEquals(loadBounds.getCenterY(), bounds.getCenterY(), 1.0, "All actions must share the desktop row");
                    }
                }
                double groupGap = loadBounds.getMinX() - btnBounds.getMaxX();
                assertEquals(8, groupGap, 0.5, "Action groups keep a compact gap");
                assertFalse(clusterBounds.intersects(loadBounds), "Action groups must not overlap");
            }
        });
    }

    @Test
    @DisplayName("2. Download Graph XML and CPU JSON/XML via DATASET_GET only, write UTF-8 off FX thread, and reimport cleanly")
    void testDownloadGraphAndCpuFilesViaGetOnlyAndReimport(@TempDir Path tempDir) throws Exception {
        runFx(() -> AppState.getInstance().setCurrentUser(new User("alice", "pw", "Alice Tran", "Nữ", null)));
        ControllerFixture fixture = createFixture(
                List.of(graphOwnerSummary(), cpuPublicOtherSummary()),
                Map.of(
                        graphOwnerSummary().getId(), graphOwnerDetail(),
                        cpuPublicOtherSummary().getId(), cpuPublicOtherDetail()
                )
        );

        // Part A: Download owner PRIVATE Graph as XML
        Path graphXmlPath = tempDir.resolve("exported-graph.xml");
        fixture.controller.saveDialogHandler = (suggested, fmt) -> graphXmlPath.toFile();

        runFx(() -> {
            VBox graphRow = (VBox) ((VBox) fixture.root.lookup("#containerGraphRows")).getChildren().get(0);
            @SuppressWarnings("unchecked")
            ComboBox<String> cmb = (ComboBox<String>) graphRow.lookup(".dataset-download-format");
            Button btn = (Button) graphRow.lookup(".dataset-btn-download");
            cmb.setValue("XML");
            btn.fire();
        });

        waitForCondition("Graph XML file written and success alert recorded",
                () -> Files.exists(graphXmlPath) && fixture.controller.alertTypes.size() == 1);

        assertEquals(1, fixture.client.getCallCount.get());
        assertEquals(0, fixture.client.loadCallCount.get(), "Download must NEVER call DATASET_LOAD");
        assertEquals("graph-owner-1", fixture.client.lastGetDatasetId.get());
        assertEquals("Đồ thị A_ Mạng_ kiểm thử_.xml", fixture.controller.lastSuggestedFileName.get());
        assertEquals(DatasetExportHelper.ExportFormat.XML, fixture.controller.lastRequestedFormat.get());
        assertEquals(Alert.AlertType.INFORMATION, fixture.controller.alertTypes.get(0));

        String graphXml = InputSupport.readFile(graphXmlPath);
        GraphRequest reimportedGraph = new GraphInputParser().parse(graphXml, "XML", "A*", "Directed", "A", "C");
        assertEquals(List.of("A", "B & <1>", "C", "ISO_NODE"), reimportedGraph.getNodes());
        assertEquals(2, reimportedGraph.getEdges().size());
        assertArrayEquals(new Object[]{"B & <1>", "C", 2147483647}, reimportedGraph.getEdges().get(1));

        // Verify controls restored
        runFx(() -> {
            VBox graphRow = (VBox) ((VBox) fixture.root.lookup("#containerGraphRows")).getChildren().get(0);
            assertFalse(graphRow.lookup(".dataset-download-format").isDisabled());
            assertFalse(graphRow.lookup(".dataset-btn-download").isDisabled());
        });

        // Part B: Download other user's PUBLIC CPU as JSON (title "CON" -> Windows-safe "dataset_CON.json")
        Path cpuJsonPath = tempDir.resolve("exported-cpu.json");
        fixture.controller.saveDialogHandler = (suggested, fmt) -> cpuJsonPath.toFile();

        runFx(() -> {
            VBox cpuRow = (VBox) ((VBox) fixture.root.lookup("#containerCpuRows")).getChildren().get(0);
            Button btn = (Button) cpuRow.lookup(".dataset-btn-download");
            btn.fire(); // default JSON
        });

        waitForCondition("CPU JSON file written", () -> Files.exists(cpuJsonPath) && fixture.controller.alertTypes.size() == 2);

        assertEquals(2, fixture.client.getCallCount.get());
        assertEquals(0, fixture.client.loadCallCount.get());
        assertEquals("dataset_CON.json", fixture.controller.lastSuggestedFileName.get());
        assertEquals(DatasetExportHelper.ExportFormat.JSON, fixture.controller.lastRequestedFormat.get());

        String cpuJson = InputSupport.readFile(cpuJsonPath);
        CpuRequest reimportedCpu = new CpuInputParser().parse(cpuJson, "JSON", "RR", "3", "Lower number = higher priority");
        assertEquals(List.of("P2 & <1>", "P1", "P4", "P3"),
                reimportedCpu.getProcesses().stream().map(p -> p.getName()).toList());
    }

    @Test
    @DisplayName("3. Pending disable during fetch, Save dialog cancellation is harmless, and error paths restore controls")
    void testPendingDisableCancellationAndErrorHandling(@TempDir Path tempDir) throws Exception {
        runFx(() -> AppState.getInstance().setCurrentUser(new User("alice", "pw", "Alice Tran", "Nữ", null)));
        ControllerFixture fixture = createFixture(
                List.of(graphOwnerSummary()),
                Map.of(graphOwnerSummary().getId(), graphOwnerDetail())
        );

        // A. Pending disable -> Save dialog cancel
        CompletableFuture<DatasetDetailDto> held = new CompletableFuture<>();
        fixture.client.pendingGetFuture = held;
        fixture.controller.saveDialogHandler = (suggested, fmt) -> null; // Cancel

        runFx(() -> {
            Node row = fixture.root.lookup(".dataset-row");
            Button btn = (Button) row.lookup(".dataset-btn-download");
            Node cmb = row.lookup(".dataset-download-format");
            btn.fire();
            assertTrue(btn.isDisabled(), "Download button must be disabled while fetch is in flight");
            assertTrue(cmb.isDisabled(), "Format ComboBox must be disabled while fetch is in flight");
        });

        held.complete(graphOwnerDetail());
        waitForCondition("Save dialog opened and controls restored after cancel", () -> {
            Node row = fixture.root.lookup(".dataset-row");
            return fixture.controller.saveDialogCalls.get() == 1
                    && !row.lookup(".dataset-btn-download").isDisabled()
                    && !row.lookup(".dataset-download-format").isDisabled();
        });
        assertTrue(fixture.controller.alertTypes.isEmpty(), "Cancelling Save dialog must show no alerts");
        fixture.client.pendingGetFuture = null;

        // B. Stale card became private -> FORBIDDEN from server
        fixture.client.asyncFailOnGet = new ProtocolSyntaxException(ErrorCode.FORBIDDEN, "Bạn không có quyền truy cập dataset riêng tư này.");
        runFx(() -> ((Button) fixture.root.lookup(".dataset-btn-download")).fire());

        waitForCondition("Access denied alert shown and controls restored", () -> {
            Node row = fixture.root.lookup(".dataset-row");
            return fixture.controller.alertTypes.size() == 1
                    && !row.lookup(".dataset-btn-download").isDisabled()
                    && !row.lookup(".dataset-download-format").isDisabled();
        });
        assertEquals(Alert.AlertType.ERROR, fixture.controller.alertTypes.get(0));
        assertEquals(1, fixture.controller.saveDialogCalls.get(), "Save dialog must NOT open when access is denied");
        fixture.client.asyncFailOnGet = null;

        // C. Synchronous transport failure -> restores controls & shows alert
        fixture.client.syncThrowOnGet = new RuntimeException("Mất kết nối mạng đồng bộ");
        runFx(() -> {
            Node row = fixture.root.lookup(".dataset-row");
            ((Button) row.lookup(".dataset-btn-download")).fire();
            assertFalse(row.lookup(".dataset-btn-download").isDisabled());
            assertFalse(row.lookup(".dataset-download-format").isDisabled());
        });
        assertEquals(2, fixture.controller.alertTypes.size());
        assertEquals(Alert.AlertType.ERROR, fixture.controller.alertTypes.get(1));
        fixture.client.syncThrowOnGet = null;

        // D. Write failure (target path is an existing directory) -> restores controls & shows error alert
        Path existingDir = tempDir.resolve("dir-target");
        Files.createDirectory(existingDir);
        fixture.controller.saveDialogHandler = (suggested, fmt) -> existingDir.toFile();
        runFx(() -> ((Button) fixture.root.lookup(".dataset-btn-download")).fire());

        waitForCondition("Write failure alert shown and controls restored", () -> {
            Node row = fixture.root.lookup(".dataset-row");
            return fixture.controller.alertTypes.size() == 3
                    && !row.lookup(".dataset-btn-download").isDisabled()
                    && !row.lookup(".dataset-download-format").isDisabled();
        });
        assertEquals(Alert.AlertType.ERROR, fixture.controller.alertTypes.get(2));
    }

    @Test
    @DisplayName("4. Stale responses after navigation/logout or during Save dialog do not open dialogs or write files")
    void testStaleResponseGuardsOnNavigationLogoutAndSaveDialog(@TempDir Path tempDir) throws Exception {
        runFx(() -> AppState.getInstance().setCurrentUser(new User("alice", "pw", "Alice Tran", "Nữ", null)));
        ControllerFixture fixture = createFixture(
                List.of(graphOwnerSummary()),
                Map.of(graphOwnerSummary().getId(), graphOwnerDetail())
        );

        // Case 1: Navigate away while getAsync is pending
        CompletableFuture<DatasetDetailDto> nonCancellableFetch = new CompletableFuture<>() {
            @Override
            public boolean cancel(boolean mayInterruptIfRunning) {
                return false; // Simulate late network callback arriving after navigation
            }
        };
        fixture.client.pendingGetFuture = nonCancellableFetch;
        Path forbiddenFile1 = tempDir.resolve("should-not-exist-nav.json");
        fixture.controller.saveDialogHandler = (name, fmt) -> forbiddenFile1.toFile();

        runFx(() -> {
            ((Button) fixture.root.lookup(".dataset-btn-download")).fire();
            fixture.controller.onNavigatedFrom();
        });
        nonCancellableFetch.complete(graphOwnerDetail());
        Thread.sleep(200);
        runFx(() -> {});

        assertEquals(0, fixture.controller.saveDialogCalls.get(), "Late response after navigation must not open Save dialog");
        assertFalse(Files.exists(forbiddenFile1), "Late response after navigation must not write file");
        assertTrue(fixture.controller.alertTypes.isEmpty(), "Late response after navigation must not show alerts");

        // Re-activate view for Case 2: Logout while Save dialog is open
        fixture.client.pendingGetFuture = null;
        runFx(() -> fixture.controller.onNavigatedTo());
        waitForCondition("Reloaded after navigation back", () -> !fixture.controller.isLoading() && fixture.root.lookup(".dataset-row") != null);

        Path forbiddenFile2 = tempDir.resolve("should-not-exist-logout.json");
        fixture.controller.saveDialogHandler = (name, fmt) -> {
            // Simulate logout happening while modal Save dialog is open
            ClientSessionCoordinator.getInstance().logout();
            return forbiddenFile2.toFile();
        };

        runFx(() -> ((Button) fixture.root.lookup(".dataset-btn-download")).fire());
        waitForCondition("Save dialog invoked", () -> fixture.controller.saveDialogCalls.get() == 1);
        Thread.sleep(200);
        runFx(() -> {});

        assertFalse(Files.exists(forbiddenFile2), "File must NOT be written when session invalidated during Save dialog");
        assertTrue(fixture.controller.alertTypes.isEmpty(), "No alert should appear after session invalidation during Save dialog");
    }

    @Test
    @DisplayName("5. Trial mode locks format ComboBox and Download button with login prompt wrappers and never sends DATASET_GET")
    void testTrialModeLocksDownloadControls() throws Exception {
        runFx(() -> AppState.getInstance().enterTrial());
        ControllerFixture fixture = createFixture(
                List.of(cpuPublicOtherSummary()),
                Map.of(cpuPublicOtherSummary().getId(), cpuPublicOtherDetail())
        );

        runFx(() -> {
            Node row = fixture.root.lookup(".dataset-row");
            assertNotNull(row);
            Node cmb = row.lookup(".dataset-download-format");
            Button btn = (Button) row.lookup(".dataset-btn-download");
            assertNotNull(cmb);
            assertNotNull(btn);
            assertTrue(cmb.isDisabled(), "Format ComboBox must be disabled in Trial mode");
            assertTrue(btn.isDisabled(), "Download button must be disabled in Trial mode");
            assertTrue(cmb.getParent().getStyleClass().contains("trial-lock-wrapper"));
            assertTrue(btn.getParent().getStyleClass().contains("trial-lock-wrapper"));
            assertTrue(cmb.getParent().isFocusTraversable());
            assertTrue(btn.getParent().isFocusTraversable());

            // Clicking download lock wrapper opens Trial prompt
            AtomicBoolean sawDownloadPrompt = new AtomicBoolean(false);
            Platform.runLater(() -> {
                sawDownloadPrompt.set(TrialLockHelper.isDialogShowing());
                TrialLockHelper.closeActiveDialog();
            });
            btn.getParent().fireEvent(new MouseEvent(MouseEvent.MOUSE_CLICKED, 0, 0, 0, 0, MouseButton.PRIMARY, 1,
                    false, false, false, false, false, false, false, false, false, true, null));
            assertTrue(sawDownloadPrompt.get(), "Clicking locked download button must open Trial prompt");

            // Pressing Enter on format lock wrapper opens Trial prompt
            AtomicBoolean sawFormatPrompt = new AtomicBoolean(false);
            Platform.runLater(() -> {
                sawFormatPrompt.set(TrialLockHelper.isDialogShowing());
                TrialLockHelper.closeActiveDialog();
            });
            cmb.getParent().fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false));
            assertTrue(sawFormatPrompt.get(), "Pressing Enter on locked format selector must open Trial prompt");
        });

        assertEquals(0, fixture.client.getCallCount.get(), "Trial mode must never call DATASET_GET");
    }

    @Test
    @DisplayName("6. Narrow widths (460px, 340px) and Light/Dark themes keep download controls usable without clipping + visual capture")
    void testNarrowLayoutAndLightDarkStylingCapture() throws Exception {
        runFx(() -> AppState.getInstance().setCurrentUser(new User("alice", "pw", "Alice Tran", "Nữ", null)));
        ControllerFixture fixture = createFixture(
                List.of(graphOwnerSummary(), cpuPublicOtherSummary(), systemSeedSummary()),
                Map.of(
                        graphOwnerSummary().getId(), graphOwnerDetail(),
                        cpuPublicOtherSummary().getId(), cpuPublicOtherDetail()
                )
        );

        // Light desktop 1200x760 + icon stroke verification (#000000)
        runFx(() -> {
            applyThemeAndLayout(fixture.scene, fixture.root, 1200, 760, "light");
            verifyDownloadIconStroke(fixture.root, 0.0, "light");
            verifyFormatComboNoTruncation(fixture.root, "light");
            capturePng(fixture.root, 1200, 760, "01_desktop_light_1200x760.png");
        });

        // Dark desktop 1200x760 + icon stroke verification (#FFFFFF)
        runFx(() -> {
            applyThemeAndLayout(fixture.scene, fixture.root, 1200, 760, "dark");
            verifyDownloadIconStroke(fixture.root, 1.0, "dark");
            verifyFormatComboNoTruncation(fixture.root, "dark");
            capturePng(fixture.root, 1200, 760, "02_desktop_dark_1200x760.png");
        });

        // Narrow 460px card check (Light & Dark)
        for (String theme : List.of("light", "dark")) {
            runFx(() -> {
                applyThemeAndLayout(fixture.scene, fixture.root, 520, 820, theme);
                for (Node rowNode : fixture.root.lookupAll(".dataset-row")) {
                    VBox row = (VBox) rowNode;
                    row.setPrefWidth(460);
                    row.setMaxWidth(460);
                    row.resize(460, 220);
                }
                fixture.root.applyCss();
                fixture.root.layout();

                for (Node rowNode : fixture.root.lookupAll(".dataset-row")) {
                    Node botLeft = rowNode.lookup(".dataset-bottom-left");
                    Node downloadControls = rowNode.lookup(".dataset-download-controls");
                    Node visControl = rowNode.lookup(".dataset-visibility-segmented");
                    if (visControl == null) {
                        visControl = rowNode.lookup(".dataset-visibility-label");
                    }
                    Bounds bl = botLeft.localToScene(botLeft.getBoundsInLocal());
                    Bounds dl = downloadControls.localToScene(downloadControls.getBoundsInLocal());
                    Bounds vis = visControl.localToScene(visControl.getBoundsInLocal());
                    assertFalse(bl.intersects(dl), theme + " narrow 460px: bottomLeft and downloadControls must not collide");
                    assertFalse(dl.intersects(vis), theme + " narrow 460px: downloadControls and visibility must not collide");
                    assertTrue(dl.getMaxY() <= bl.getMinY() + 1.0, theme + " narrow 460px: download controls belong above bottomLeft with the actions");
                }
                capturePng(fixture.root, 520, 820, "03_narrow_460_" + theme + ".png");
            });
        }

        // Ultra-narrow 340px card wraps cleanly without overlap
        runFx(() -> {
            applyThemeAndLayout(fixture.scene, fixture.root, 400, 900, "light");
            for (Node rowNode : fixture.root.lookupAll(".dataset-row")) {
                VBox row = (VBox) rowNode;
                row.setPrefWidth(340);
                row.setMaxWidth(340);
                row.resize(340, 260);
            }
            fixture.root.applyCss();
            fixture.root.layout();

            VBox ownerRow = (VBox) ((VBox) fixture.root.lookup("#containerGraphRows")).getChildren().get(0);
            Node downloadControls = ownerRow.lookup(".dataset-download-controls");
            Node visControl = ownerRow.lookup(".dataset-visibility-segmented");
            Bounds dl = downloadControls.localToScene(downloadControls.getBoundsInLocal());
            Bounds vis = visControl.localToScene(visControl.getBoundsInLocal());
            Node load = ownerRow.lookup(".dataset-btn-load");
            Node delete = ownerRow.lookup(".dataset-btn-delete");
            Bounds loadBounds = load.localToScene(load.getBoundsInLocal());
            Bounds deleteBounds = delete.localToScene(delete.getBoundsInLocal());
            assertEquals(loadBounds.getCenterY(), deleteBounds.getCenterY(), 1.0, "Delete must stay on the same row as load at narrow widths");
            assertFalse(dl.intersects(vis), "Ultra-narrow 340px: downloadControls and segmented visibility must wrap without colliding");
            assertTrue(vis.getMinY() >= dl.getMaxY() - 1.0, "Ultra-narrow 340px: visibility should wrap below downloadControls");
            capturePng(fixture.root, 400, 900, "04_ultranarrow_340_light.png");
        });
    }

    @Test
    @DisplayName("Hovering dataset cards and controls keeps card sizes and neighboring positions stable")
    void testHoverKeepsDatasetLayoutStable() throws Exception {
        runFx(() -> AppState.getInstance().setCurrentUser(new User("alice", "pw", "Alice Tran", "Nữ", null)));
        ControllerFixture fixture = createFixture(
                List.of(graphOwnerSummary(), cpuPublicOtherSummary(), systemSeedSummary()),
                Map.of(graphOwnerSummary().getId(), graphOwnerDetail(),
                        cpuPublicOtherSummary().getId(), cpuPublicOtherDetail()));

        runFx(() -> {
            var hover = javafx.css.PseudoClass.getPseudoClass("hover");
            for (String theme : List.of("light", "dark")) {
                for (int width : List.of(1200, 1000, 520)) {
                    applyThemeAndLayout(fixture.scene, fixture.root, width, 900, theme);
                    List<Node> tracked = new ArrayList<>(fixture.root.lookupAll(".dataset-row"));
                    tracked.addAll(fixture.root.lookupAll(".dataset-action-btn"));
                    tracked.addAll(fixture.root.lookupAll(".dataset-download-format"));
                    if (width >= 1000) {
                        for (Node row : fixture.root.lookupAll(".dataset-row")) {
                            Region header = (Region) row.lookup(".dataset-top-tier");
                            assertTrue(header.prefHeight(-1) <= 42, "Desktop header must fit one action row, actual height " + header.prefHeight(-1));
                            Region actions = (Region) row.lookup(".dataset-actions");
                            assertTrue(actions.maxWidth(-1) >= actions.minWidth(-1), "Action width constraints must allow the complete row without conflicting sizes");
                        }
                    }
                    Map<Node, Bounds> baseline = new LinkedHashMap<>();
                    for (Node node : tracked) {
                        baseline.put(node, node.localToScene(node.getLayoutBounds()));
                    }
                    for (Node target : tracked) {
                        for (boolean entered : List.of(true, false, true, false)) {
                            for (Node current = target; current != null; current = current.getParent()) {
                                current.pseudoClassStateChanged(hover, entered);
                            }
                            fixture.root.applyCss();
                            fixture.root.layout();
                            for (Node node : tracked) {
                                Bounds expected = baseline.get(node);
                                Bounds actual = node.localToScene(node.getLayoutBounds());
                                String context = theme + " " + width + " hover " + target.getStyleClass() + " changed " + node.getStyleClass();
                                assertEquals(expected.getMinX(), actual.getMinX(), 0.01, context + " x");
                                assertEquals(expected.getMinY(), actual.getMinY(), 0.01, context + " y");
                                assertEquals(expected.getWidth(), actual.getWidth(), 0.01, context + " width");
                                assertEquals(expected.getHeight(), actual.getHeight(), 0.01, context + " height");
                            }
                        }
                    }
                }
            }
        });
    }

    private static void applyThemeAndLayout(Scene scene, StackPane root, int w, int h, String theme) {
        AppState.getInstance().setCurrentTheme(theme);
        ThemeManager.setScene(scene);
        ThemeManager.applyTheme(theme);
        root.setMinWidth(w);
        root.setPrefWidth(w);
        root.setMaxWidth(w);
        root.setMinHeight(h);
        root.setPrefHeight(h);
        root.setMaxHeight(h);
        root.resize(w, h);
        for (int i = 0; i < 6; i++) {
            root.applyCss();
            root.layout();
        }
    }

    private static void verifyDownloadIconStroke(Parent root, double expectedRgb, String theme) {
        Set<Node> svgs = root.lookupAll(".dataset-action-icon .icon-svg");
        assertFalse(svgs.isEmpty(), "Action SVG icons must exist");
        for (Node n : svgs) {
            SVGPath svg = assertInstanceOf(SVGPath.class, n);
            Paint stroke = svg.getStroke();
            Color c = assertInstanceOf(Color.class, stroke, "Stroke must be Color in " + theme);
            assertEquals(expectedRgb, c.getRed(), 0.05);
            assertEquals(expectedRgb, c.getGreen(), 0.05);
            assertEquals(expectedRgb, c.getBlue(), 0.05);
            assertEquals(0.80, c.getOpacity(), 0.01, "Action icons must use a softer tone in " + theme);
        }
    }

    private static void verifyFormatComboNoTruncation(Parent root, String theme) {
        for (Node n : root.lookupAll(".dataset-download-format")) {
            @SuppressWarnings("unchecked")
            ComboBox<String> cmb = (ComboBox<String>) n;
            for (String opt : List.of("JSON", "XML")) {
                cmb.setValue(opt);
                root.applyCss();
                root.layout();
                boolean matched = false;
                for (Node tNode : cmb.lookupAll(".text")) {
                    if (tNode instanceof Text t && !t.getText().isEmpty()) {
                        assertEquals(opt, t.getText(), "ComboBox text must not truncate in " + theme);
                        matched = true;
                    }
                }
                assertTrue(matched, "ComboBox must render visible text for " + opt + " in " + theme);
            }
            cmb.setValue("JSON");
        }
    }

    private static void capturePng(Parent root, int w, int h, String filename) {
        try {
            SnapshotParameters params = new SnapshotParameters();
            params.setViewport(new Rectangle2D(0, 0, w, h));
            WritableImage img = root.snapshot(params, null);
            File out = new File(SCREENSHOTS_DIR, filename);
            assertTrue(ImageIO.write(SwingFXUtils.fromFXImage(img, null), "png", out));
            assertTrue(out.exists() && out.length() > 1000);
        } catch (Exception e) {
            throw new RuntimeException("Failed capturing " + filename, e);
        }
    }
}
