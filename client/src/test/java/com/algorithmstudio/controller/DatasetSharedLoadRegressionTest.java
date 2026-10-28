package com.algorithmstudio.controller;

import com.algorithmstudio.model.*;
import com.algorithmstudio.protocol.dto.dataset.*;
import com.algorithmstudio.service.AlgorithmClient;
import com.algorithmstudio.service.remote.RemoteDatasetClient;
import com.algorithmstudio.util.AppState;
import com.algorithmstudio.util.ThemeManager;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import javafx.application.Platform;
import javafx.embed.swing.SwingFXUtils;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.image.WritableImage;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.io.File;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

public class DatasetSharedLoadRegressionTest {

    private final List<MainController> activeMainControllers = new ArrayList<>();
    private final List<Stage> activeStages = new ArrayList<>();

    @BeforeAll
    static void initFx() {
        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException ignored) {}
        Platform.setImplicitExit(false);
    }

    @AfterEach
    void tearDown() throws Exception {
        runOnFx(() -> {
            for (MainController mc : activeMainControllers) {
                try {
                    mc.disposePermanently();
                } catch (Exception ignored) {}
            }
            activeMainControllers.clear();

            for (Stage st : activeStages) {
                try {
                    st.close();
                } catch (Exception ignored) {}
            }
            activeStages.clear();

            AppState.getInstance().resetForTesting();
            try {
                Field f = com.algorithmstudio.service.remote.ClientSessionCoordinator.class.getDeclaredField("state");
                f.setAccessible(true);
                f.set(com.algorithmstudio.service.remote.ClientSessionCoordinator.getInstance(),
                      com.algorithmstudio.service.remote.ClientSessionCoordinator.SessionState.DISCONNECTED);
            } catch (Exception ignored) {}
        });
    }

    private static void runOnFx(Runnable action) throws Exception {
        if (Platform.isFxApplicationThread()) {
            action.run();
            return;
        }
        CompletableFuture<Void> future = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                action.run();
                future.complete(null);
            } catch (Throwable t) {
                future.completeExceptionally(t);
            }
        });
        future.get(15, TimeUnit.SECONDS);
    }

    private MainController loadMainController() throws Exception {
        CompletableFuture<MainController> future = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/main.fxml"));
                Parent root = loader.load();
                MainController controller = loader.getController();
                Stage stage = new Stage();
                Scene scene = new Scene(root, 1200, 800);
                stage.setScene(scene);
                stage.show();
                activeMainControllers.add(controller);
                activeStages.add(stage);
                future.complete(controller);
            } catch (Throwable t) {
                future.completeExceptionally(t);
            }
        });
        return future.get(15, TimeUnit.SECONDS);
    }

    private File getPortableFixtureFile() throws Exception {
        InputStream stream = getClass().getResourceAsStream("/fixtures/test.JSON");
        assertNotNull(stream, "Fixture /fixtures/test.JSON must exist on classpath");
        Path tempFile = Files.createTempFile("algo-fixture-", ".json");
        tempFile.toFile().deleteOnExit();
        Files.copy(stream, tempFile, StandardCopyOption.REPLACE_EXISTING);
        return tempFile.toFile();
    }

    private void assertGraphMatchesFixture(JsonObject actualJson, JsonObject fixtureJson) {
        assertEquals(fixtureJson.getAsJsonArray("nodes"), actualJson.getAsJsonArray("nodes"), "Nodes array must match fixture exactly");
        assertEquals(fixtureJson.get("source").getAsString(), actualJson.get("source").getAsString(), "Source must match fixture");
        assertEquals(fixtureJson.get("destination").getAsString(), actualJson.get("destination").getAsString(), "Destination must match fixture");

        Set<String> fixtureEdges = new HashSet<>();
        fixtureJson.getAsJsonArray("edges").forEach(el -> {
            JsonArray arr = el.getAsJsonArray();
            String u = arr.get(0).getAsString();
            String v = arr.get(1).getAsString();
            int w = arr.get(2).getAsInt();
            String key = u.compareTo(v) < 0 ? u + "-" + v + ":" + w : v + "-" + u + ":" + w;
            fixtureEdges.add(key);
        });

        Set<String> actualEdges = new HashSet<>();
        actualJson.getAsJsonArray("edges").forEach(el -> {
            JsonArray arr = el.getAsJsonArray();
            String u = arr.get(0).getAsString();
            String v = arr.get(1).getAsString();
            int w = arr.get(2).getAsInt();
            String key = u.compareTo(v) < 0 ? u + "-" + v + ":" + w : v + "-" + u + ":" + w;
            actualEdges.add(key);
        });

        assertEquals(fixtureEdges.size(), actualEdges.size(), "Edge count must match fixture");
        assertEquals(fixtureEdges, actualEdges, "Edges and weights must match fixture exactly");
    }

    @Test
    void testImportFileParameterSyncDestinationT() throws Exception {
        runOnFx(() -> {
            AppState.getInstance().setCurrentUser(new User("tester", "pass", "Tester User", "Nam", null));
        });

        File fixture = getPortableFixtureFile();
        MainController main = loadMainController();

        runOnFx(() -> {
            main.showView("graph");
            GraphController gc = main.getGraphController();
            assertNotNull(gc, "GraphController must exist");

            // Mock validation
            GraphInputModalController.setDefaultValidatorForTesting(request -> Collections.emptyList());
            gc.setValidationServiceForTesting(request -> Collections.emptyList());

            // Open Advanced Input modal
            gc.openAdvancedInput();
            SharedInputModalController shell = main.getSharedInputModalController();
            assertNotNull(shell, "SharedInputModalController must be open");

            // Extract InputWorkspaceController
            InputWorkspaceController<?> iwc;
            try {
                Field f = SharedInputModalController.class.getDeclaredField("onLoadFileCallback");
                f.setAccessible(true);
                Object cb = f.get(shell);
                Field targetF = cb.getClass().getDeclaredFields()[0];
                targetF.setAccessible(true);
                iwc = (InputWorkspaceController<?>) targetF.get(cb);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }

            boolean loaded = iwc.loadFile(fixture);
            assertTrue(loaded, "loadFile must succeed");

            TextField dstField = (TextField) shell.getModalRoot().lookup("#inputDestination");
            assertNotNull(dstField, "#inputDestination field must exist in modal");
            TextField srcField = (TextField) shell.getModalRoot().lookup("#inputSource");
            assertNotNull(srcField, "#inputSource field must exist in modal");

            // Regression verification: destination is now synced to 'T' from the file!
            assertEquals("A", srcField.getText(), "Source must match file source");
            assertEquals("T", dstField.getText(), "Destination must match file destination 'T'");
        });

        // Wait briefly for background validation task
        Thread.sleep(500);

        runOnFx(() -> {
            SharedInputModalController shell = main.getSharedInputModalController();
            assertFalse(shell.isApplyButtonDisabled(), "Apply button must be enabled after validation");

            // Fire Apply button
            shell.getApplyButton().fire();
            assertFalse(main.getModalOverlay().isVisible(), "Modal must close on apply");

            GraphController gc = main.getGraphController();
            String canonical = gc.getCanonicalPayload();
            JsonObject json = JsonParser.parseString(canonical).getAsJsonObject();

            // Assert 20 nodes, 38 edges, source A, destination T
            assertEquals(20, json.getAsJsonArray("nodes").size(), "Nodes count must be 20");
            assertEquals(38, json.getAsJsonArray("edges").size(), "Edges count must be 38");
            assertEquals("A", json.get("source").getAsString(), "Canonical source must be A");
            assertEquals("T", json.get("destination").getAsString(), "Canonical destination must be T");

            Map<String, Object> meta = gc.getConfigMetadata();
            assertEquals("A", meta.get("source"), "Metadata source must be A");
            assertEquals("T", meta.get("destination"), "Metadata destination must be T");
        });
    }

    @Test
    void testAddGraphSaveButtonRequestCapture() throws Exception {
        runOnFx(() -> {
            AppState.getInstance().setCurrentUser(new User("tester", "pass", "Tester User", "Nam", null));
        });

        File fixture = getPortableFixtureFile();
        JsonObject fixtureJson = JsonParser.parseString(Files.readString(fixture.toPath())).getAsJsonObject();
        MainController main = loadMainController();

        // 1. Import fixture and apply
        runOnFx(() -> {
            main.showView("graph");
            GraphController gc = main.getGraphController();
            GraphInputModalController.setDefaultValidatorForTesting(request -> Collections.emptyList());
            gc.setValidationServiceForTesting(request -> Collections.emptyList());
            gc.openAdvancedInput();
            SharedInputModalController shell = main.getSharedInputModalController();

            try {
                Field f = SharedInputModalController.class.getDeclaredField("onLoadFileCallback");
                f.setAccessible(true);
                Object cb = f.get(shell);
                Field targetF = cb.getClass().getDeclaredFields()[0];
                targetF.setAccessible(true);
                InputWorkspaceController<?> iwc = (InputWorkspaceController<?>) targetF.get(cb);
                iwc.loadFile(fixture);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });

        Thread.sleep(500);

        runOnFx(() -> {
            SharedInputModalController shell = main.getSharedInputModalController();
            shell.getApplyButton().fire();
            main.showView("datasets");
        });

        // 2. Spy on RemoteDatasetClient.createAsync
        AtomicReference<DatasetCreateRequestDto> capturedRequest = new AtomicReference<>();
        CountDownLatch createLatch = new CountDownLatch(1);

        RemoteDatasetClient testClient = new RemoteDatasetClient() {
            @Override
            public CompletableFuture<DatasetDetailDto> createAsync(DatasetCreateRequestDto req) {
                capturedRequest.set(req);
                DatasetSummaryDto summary = new DatasetSummaryDto(
                        "ds-20-38-id", "tester-id", "tester", false, req.getType(), req.getTitle(), req.getDescription(),
                        req.getVisibility(), 1, 0, "2026-10-28T20:00:00", "2026-10-28T20:00:00"
                );
                createLatch.countDown();
                return CompletableFuture.completedFuture(new DatasetDetailDto(summary, req.getCanonicalData(), req.getConfigMetadata()));
            }
            @Override
            public CompletableFuture<DatasetListResponseDto> listAsync(DatasetListRequestDto req) {
                return CompletableFuture.completedFuture(new DatasetListResponseDto(Collections.emptyList(), 0, 1, 10));
            }
        };

        // 3. Trigger "+ Lưu cấu hình đồ thị hiện tại" in nested loop
        Platform.runLater(() -> {
            DatasetsController dc = (DatasetsController) main.getController("datasets");
            try {
                Field fClient = DatasetsController.class.getDeclaredField("datasetClient");
                fClient.setAccessible(true);
                fClient.set(dc, testClient);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
            dc.handleAddGraphDataset();
        });

        // 4. In nested event loop, fill dialog fields and fire save button
        Platform.runLater(() -> {
            try {
                DatasetsController dc = (DatasetsController) main.getController("datasets");
                Dialog<?> dialog = dc.getActiveDialog();
                assertNotNull(dialog, "Save dialog must be active");
                DialogPane pane = dialog.getDialogPane();

                TextField txtName = (TextField) pane.lookup(".text-field");
                txtName.setText("Shared 20-Node Graph");

                TextArea txtDesc = (TextArea) pane.lookup(".text-area");
                if (txtDesc != null) txtDesc.setText("Imported from test.JSON fixture");

                ComboBox<?> cmbVis = (ComboBox<?>) pane.lookup(".combo-box");
                if (cmbVis != null) cmbVis.getSelectionModel().select(1); // Public

                ButtonType btnSave = pane.getButtonTypes().stream()
                        .filter(b -> b.getButtonData() == ButtonBar.ButtonData.OK_DONE)
                        .findFirst().orElseThrow();
                Button saveButton = (Button) pane.lookupButton(btnSave);
                saveButton.fire();
            } catch (Exception e) {
                fail("Failed to interact with save dialog: " + e.getMessage());
            }
        });

        assertTrue(createLatch.await(5, TimeUnit.SECONDS), "createAsync must be called within 5 seconds");

        // 5. Assert captured request contents
        DatasetCreateRequestDto req = capturedRequest.get();
        assertNotNull(req, "DatasetCreateRequestDto must have been sent to client.createAsync");
        assertEquals("GRAPH", req.getType());
        assertEquals("Shared 20-Node Graph", req.getTitle());
        assertEquals("PUBLIC", req.getVisibility());

        JsonObject canonical = JsonParser.parseString(req.getCanonicalData()).getAsJsonObject();
        assertGraphMatchesFixture(canonical, fixtureJson);

        // Verify metadata
        Map<String, Object> meta = req.getConfigMetadata();
        assertNotNull(meta);
        assertEquals("A", meta.get("source"));
        assertEquals("T", meta.get("destination"));
        assertEquals("Undirected", meta.get("mode"));
    }

    @Test
    void testCrossUserSaveAndLoadWithActualNapHandler() throws Exception {
        // Setup isolated in-memory dataset store representing remote server
        Map<String, DatasetDetailDto> isolatedStore = new ConcurrentHashMap<>();
        AtomicReference<DatasetCreateRequestDto> savedRequestRef = new AtomicReference<>();
        CountDownLatch saveLatch = new CountDownLatch(1);

        RemoteDatasetClient isolatedClient = new RemoteDatasetClient() {
            @Override
            public CompletableFuture<DatasetDetailDto> createAsync(DatasetCreateRequestDto req) {
                savedRequestRef.set(req);
                DatasetSummaryDto summary = new DatasetSummaryDto(
                        "ds-20-38-id", "tester-id", "tester", false, req.getType(), req.getTitle(), req.getDescription(),
                        req.getVisibility(), 1, 0, "2026-10-28T20:00:00", "2026-10-28T20:00:00"
                );
                DatasetDetailDto detail = new DatasetDetailDto(summary, req.getCanonicalData(), req.getConfigMetadata());
                isolatedStore.put("ds-20-38-id", detail);
                saveLatch.countDown();
                return CompletableFuture.completedFuture(detail);
            }

            @Override
            public CompletableFuture<DatasetDetailDto> loadAsync(String id, String idempotencyKey) {
                DatasetDetailDto detail = isolatedStore.get(id);
                if (detail == null) {
                    return CompletableFuture.failedFuture(new IllegalArgumentException("Dataset not found: " + id));
                }
                return CompletableFuture.completedFuture(detail);
            }

            @Override
            public CompletableFuture<DatasetListResponseDto> listAsync(DatasetListRequestDto req) {
                List<DatasetSummaryDto> list = isolatedStore.values().stream().map(DatasetDetailDto::getSummary).toList();
                return CompletableFuture.completedFuture(new DatasetListResponseDto(list, list.size(), 1, 10));
            }
        };

        // --- STEP 1: USER TESTER IMPORTS AND SAVES ---
        runOnFx(() -> {
            AppState.getInstance().setCurrentUser(new User("tester", "pass", "Tester User", "Nam", null));
        });

        File fixture = getPortableFixtureFile();
        JsonObject fixtureJson = JsonParser.parseString(Files.readString(fixture.toPath())).getAsJsonObject();
        MainController mainTester = loadMainController();

        runOnFx(() -> {
            mainTester.showView("graph");
            GraphController gc = mainTester.getGraphController();
            GraphInputModalController.setDefaultValidatorForTesting(request -> Collections.emptyList());
            gc.setValidationServiceForTesting(request -> Collections.emptyList());
            gc.openAdvancedInput();
            SharedInputModalController shell = mainTester.getSharedInputModalController();

            try {
                Field f = SharedInputModalController.class.getDeclaredField("onLoadFileCallback");
                f.setAccessible(true);
                Object cb = f.get(shell);
                Field targetF = cb.getClass().getDeclaredFields()[0];
                targetF.setAccessible(true);
                InputWorkspaceController<?> iwc = (InputWorkspaceController<?>) targetF.get(cb);
                iwc.loadFile(fixture);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });

        Thread.sleep(500);

        runOnFx(() -> {
            SharedInputModalController shell = mainTester.getSharedInputModalController();
            shell.getApplyButton().fire();
            mainTester.showView("datasets");
        });

        Platform.runLater(() -> {
            DatasetsController dc = (DatasetsController) mainTester.getController("datasets");
            try {
                Field fClient = DatasetsController.class.getDeclaredField("datasetClient");
                fClient.setAccessible(true);
                fClient.set(dc, isolatedClient);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
            dc.handleAddGraphDataset();
        });

        Platform.runLater(() -> {
            try {
                DatasetsController dc = (DatasetsController) mainTester.getController("datasets");
                Dialog<?> dialog = dc.getActiveDialog();
                DialogPane pane = dialog.getDialogPane();
                TextField txtName = (TextField) pane.lookup(".text-field");
                txtName.setText("Shared 20-Node Graph");
                ComboBox<?> cmbVis = (ComboBox<?>) pane.lookup(".combo-box");
                if (cmbVis != null) cmbVis.getSelectionModel().select(1);

                ButtonType btnSave = pane.getButtonTypes().stream()
                        .filter(b -> b.getButtonData() == ButtonBar.ButtonData.OK_DONE)
                        .findFirst().orElseThrow();
                ((Button) pane.lookupButton(btnSave)).fire();
            } catch (Exception e) {
                fail("Failed to save: " + e.getMessage());
            }
        });

        assertTrue(saveLatch.await(5, TimeUnit.SECONDS), "Save must complete within 5 seconds");
        assertNotNull(isolatedStore.get("ds-20-38-id"), "Dataset must be saved in isolated store");

        // --- STEP 2: LOGOUT TESTER & LOGIN NHFNPHNN ---
        runOnFx(() -> {
            // Close tester stage and reset state
            if (!activeStages.isEmpty()) {
                activeStages.get(activeStages.size() - 1).close();
            }
            AppState.getInstance().resetForTesting();
            try {
                Field f = com.algorithmstudio.service.remote.ClientSessionCoordinator.class.getDeclaredField("state");
                f.setAccessible(true);
                f.set(com.algorithmstudio.service.remote.ClientSessionCoordinator.getInstance(),
                      com.algorithmstudio.service.remote.ClientSessionCoordinator.SessionState.DISCONNECTED);
            } catch (Exception ignored) {}
            AppState.getInstance().setCurrentUser(new User("nhfnphnn", "pass2", "NHFN PHNN", "Nam", null));
        });

        // Launch fresh MainController for nhfnphnn
        MainController mainNhfnphnn = loadMainController();
        Stage currentStage = activeStages.get(activeStages.size() - 1);

        runOnFx(() -> {
            // Apply real dark ThemeManager style to surface
            ThemeManager.applyThemeToSurface(currentStage.getScene().getRoot(), "dark");

            mainNhfnphnn.showView("datasets");
            DatasetsController dc = (DatasetsController) mainNhfnphnn.getController("datasets");
            assertNotNull(dc, "DatasetsController for nhfnphnn must exist");

            try {
                Field fClient = DatasetsController.class.getDeclaredField("datasetClient");
                fClient.setAccessible(true);
                fClient.set(dc, isolatedClient);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }

            // Simulate user clicking 'Nạp' button on the shared dataset
            DatasetSummaryDto summary = isolatedStore.get("ds-20-38-id").getSummary();
            dc.handleLoadDataset(summary);
        });

        // Wait for JavaFX event loop to process navigation and dataset load
        Thread.sleep(500);

        runOnFx(() -> {
            // View should have automatically navigated to 'graph'
            GraphController gc = mainNhfnphnn.getGraphController();
            assertNotNull(gc, "GraphController must exist after load navigation");

            // Mock algorithmClient for solve
            gc.setAlgorithmClientForTesting(new AlgorithmClient() {
                @Override
                public GraphResponse solveShortestPath(GraphRequest request) {
                    List<String> path = List.of("A", "C", "F", "J", "M", "Q", "T");
                    return new GraphResponse("Dijkstra", request.getNodes(), request.getEdges(), request.getSource(), request.getDestination(), path, 16);
                }
                @Override
                public CpuResponse scheduleCpu(CpuRequest request) { return null; }
            });
            gc.setValidationServiceForTesting(request -> Collections.emptyList());

            // VERIFY: Graph canvas and controller render exactly 20 nodes, 38 edges, source A, destination T
            String loadedPayload = gc.getCanonicalPayload();
            JsonObject json = JsonParser.parseString(loadedPayload).getAsJsonObject();
            assertGraphMatchesFixture(json, fixtureJson);

            // Verify uncomputed metrics reset on load
            Label lblCost = (Label) currentStage.getScene().lookup("#resultCost");
            if (lblCost != null) assertEquals("—", lblCost.getText(), "Cost must be reset on load");
            Label lblPath = (Label) currentStage.getScene().lookup("#resultPath");
            if (lblPath != null) assertEquals("Chưa phân tích", lblPath.getText(), "Path must be 'Chưa phân tích' on load");

            // Execute Solve
            Button btnRun = (Button) currentStage.getScene().lookup("#btnGraphRun");
            assertNotNull(btnRun, "#btnGraphRun must exist");
            btnRun.fire();
        });

        // Wait for solve task
        Thread.sleep(600);

        runOnFx(() -> {
            Label lblCost = (Label) currentStage.getScene().lookup("#resultCost");
            if (lblCost != null) assertEquals("16", lblCost.getText(), "Solved cost from A to T must be 16");

            // Capture screenshots with real ThemeManager styles under target/verification/
            try {
                Path outDir = Path.of("target/verification");
                Files.createDirectories(outDir);
                File shotFile = outDir.resolve("graph_20_38_loaded_and_solved_dark.png").toFile();
                WritableImage img = currentStage.getScene().snapshot(null);
                ImageIO.write(SwingFXUtils.fromFXImage(img, null), "png", shotFile);
                assertTrue(shotFile.exists() && shotFile.length() > 0, "Screenshot must be generated");
                System.out.println("Captured visual evidence to: " + shotFile.getAbsolutePath());

                // Also capture light theme with real ThemeManager styles
                ThemeManager.applyTheme("light");
                File lightShotFile = outDir.resolve("graph_20_38_loaded_and_solved_light.png").toFile();
                WritableImage lightImg = currentStage.getScene().snapshot(null);
                ImageIO.write(SwingFXUtils.fromFXImage(lightImg, null), "png", lightShotFile);
                assertTrue(lightShotFile.exists() && lightShotFile.length() > 0, "Light theme screenshot must be generated");
                System.out.println("Captured light visual evidence to: " + lightShotFile.getAbsolutePath());
                ThemeManager.applyTheme("dark");
            } catch (Exception e) {
                fail("Failed to capture screenshot: " + e.getMessage());
            }
        });
    }

    @Test
    void testPendingLoadThenListRefreshThenCompleteLoad() throws Exception {
        MainController main = loadMainController();

        CompletableFuture<DatasetDetailDto> pendingLoadFuture = new CompletableFuture<>();
        CompletableFuture<DatasetListResponseDto> listResponseFuture = CompletableFuture.completedFuture(
                new DatasetListResponseDto(Collections.emptyList(), 0, 1, 10)
        );

        RemoteDatasetClient client = new RemoteDatasetClient() {
            @Override
            public CompletableFuture<DatasetDetailDto> loadAsync(String id, String idempotencyKey) {
                return pendingLoadFuture;
            }
            @Override
            public CompletableFuture<DatasetListResponseDto> listAsync(DatasetListRequestDto req) {
                return listResponseFuture;
            }
        };

        File fixture = getPortableFixtureFile();
        JsonObject fixtureJson = JsonParser.parseString(Files.readString(fixture.toPath())).getAsJsonObject();
        String fixturePayload = Files.readString(fixture.toPath());

        runOnFx(() -> {
            main.showView("datasets");
            DatasetsController dc = (DatasetsController) main.getController("datasets");
            try {
                Field fClient = DatasetsController.class.getDeclaredField("datasetClient");
                fClient.setAccessible(true);
                fClient.set(dc, client);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }

            // 1. User clicks 'Nạp' -> load request begins and is pending
            DatasetSummaryDto summary = new DatasetSummaryDto("ds-pending", "tester", "tester", false, "GRAPH", "Pending DS", "", "PUBLIC", 1, 0, "", "");
            dc.handleLoadDataset(summary);

            // 2. While load is in flight, a list refresh occurs (e.g. search, pagination, debounce)
            // This increments controllerGeneration and requestEpoch
            dc.fetchDatasets();
        });

        // 3. Now the load completes
        DatasetSummaryDto summary = new DatasetSummaryDto("ds-pending", "tester", "tester", false, "GRAPH", "Pending DS", "", "PUBLIC", 1, 0, "", "");
        DatasetDetailDto detail = new DatasetDetailDto(summary, fixturePayload, Map.of("source", "A", "destination", "T"));
        pendingLoadFuture.complete(detail);

        Thread.sleep(400);

        // 4. Verify that list refresh did NOT drop the pending load; navigation and load succeeded!
        runOnFx(() -> {
            GraphController gc = main.getGraphController();
            assertNotNull(gc, "GraphController must exist after load");
            JsonObject loadedJson = JsonParser.parseString(gc.getCanonicalPayload()).getAsJsonObject();
            assertGraphMatchesFixture(loadedJson, fixtureJson);
        });

        // 5. Verify that genuine navigation away DOES drop a pending load
        CompletableFuture<DatasetDetailDto> secondLoadFuture = new CompletableFuture<>();
        runOnFx(() -> {
            main.showView("datasets");
            DatasetsController dc = (DatasetsController) main.getController("datasets");

            RemoteDatasetClient client2 = new RemoteDatasetClient() {
                @Override
                public CompletableFuture<DatasetDetailDto> loadAsync(String id, String idempotencyKey) {
                    return secondLoadFuture;
                }
                @Override
                public CompletableFuture<DatasetListResponseDto> listAsync(DatasetListRequestDto req) {
                    return listResponseFuture;
                }
            };
            try {
                Field fClient = DatasetsController.class.getDeclaredField("datasetClient");
                fClient.setAccessible(true);
                fClient.set(dc, client2);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }

            // Start second load
            dc.handleLoadDataset(summary);

            // User genuinely navigates away before completion
            dc.onNavigatedFrom();
        });

        // Complete the second load after navigation away
        DatasetDetailDto secondDetail = new DatasetDetailDto(summary, "{\"nodes\":[\"X\",\"Y\"],\"edges\":[[\"X\",\"Y\",1]],\"source\":\"X\",\"destination\":\"Y\"}", Collections.emptyMap());
        secondLoadFuture.complete(secondDetail);

        Thread.sleep(300);

        // Verify that secondDetail was rejected due to navigation away
        runOnFx(() -> {
            GraphController gc = main.getGraphController();
            JsonObject loadedJson = JsonParser.parseString(gc.getCanonicalPayload()).getAsJsonObject();
            assertNotEquals("X", loadedJson.get("source").getAsString(), "Cancelled load must not be applied after navigation away");
        });
    }

    @Test
    void testLateDefaultCalculationDoesNotOverwriteLoadedDataset() throws Exception {
        runOnFx(() -> {
            AppState.getInstance().setCurrentUser(new User("nhfnphnn", "pass", "NHFN PHNN", "Nam", null));
            try {
                Field f = com.algorithmstudio.service.remote.ClientSessionCoordinator.class.getDeclaredField("state");
                f.setAccessible(true);
                f.set(com.algorithmstudio.service.remote.ClientSessionCoordinator.getInstance(),
                      com.algorithmstudio.service.remote.ClientSessionCoordinator.SessionState.AUTHENTICATED);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });

        CountDownLatch solveStarted = new CountDownLatch(1);
        CompletableFuture<GraphResponse> heldDefaultSolveFuture = new CompletableFuture<>();

        AlgorithmClient mockAlgorithmClient = new AlgorithmClient() {
            @Override
            public GraphResponse solveShortestPath(GraphRequest request) {
                // If this is the default 12-node request, signal that solve started and hold it
                if (request.getNodes() != null && request.getNodes().size() == 12) {
                    solveStarted.countDown();
                    while (true) {
                        try {
                            return heldDefaultSolveFuture.get(10, TimeUnit.SECONDS);
                        } catch (InterruptedException e) {
                            // Ignore thread interruption from cancelPendingTasks to simulate late network arrival
                        } catch (Exception e) {
                            throw new RuntimeException(e);
                        }
                    }
                }
                return new GraphResponse("Dijkstra", request.getNodes(), request.getEdges(), request.getSource(), request.getDestination(), List.of("A", "T"), 16);
            }

            @Override
            public CpuResponse scheduleCpu(CpuRequest request) { return null; }
        };

        File fixture = getPortableFixtureFile();
        JsonObject fixtureJson = JsonParser.parseString(Files.readString(fixture.toPath())).getAsJsonObject();
        String fixtureData = Files.readString(fixture.toPath());

        MainController main = loadMainController();
        Stage currentStage = activeStages.get(activeStages.size() - 1);

        // 1. Inject client, validate service, and explicitly start the default 12-node solve
        runOnFx(() -> {
            main.showView("graph");
            GraphController gc = main.getGraphController();
            gc.cancelPendingTasks();
            gc.setAlgorithmClientForTesting(mockAlgorithmClient);
            gc.setValidationServiceForTesting(request -> Collections.emptyList());
            // Explicitly trigger solve on the initial default 12-node graph
            gc.triggerRun();
        });

        // 2. Await OUTSIDE FX thread that the default 12-node solve actually started and is blocked in mock
        assertTrue(solveStarted.await(5, TimeUnit.SECONDS), "Default 12-node solve must start and be blocked");

        // 3. Load the 20-node/38-edge dataset while default computation is held
        runOnFx(() -> {
            GraphController gc = main.getGraphController();
            DatasetSummaryDto summary = new DatasetSummaryDto("ds-id", "tester", "tester", false, "GRAPH", "Title", "", "PUBLIC", 1, 0, "", "");
            DatasetDetailDto detail = new DatasetDetailDto(summary, fixtureData, Map.of("source", "A", "destination", "T"));
            gc.loadDataset(detail);

            // Verify payload has 20 nodes immediately upon load
            JsonObject json = JsonParser.parseString(gc.getCanonicalPayload()).getAsJsonObject();
            assertEquals(20, json.getAsJsonArray("nodes").size());
        });

        // 4. Release the held default 12-node response (simulating late network arrival)
        List<String> defaultNodes = List.of("A", "B", "C", "D", "E", "F", "G", "H", "I", "J", "K", "L");
        heldDefaultSolveFuture.complete(new GraphResponse("Dijkstra", defaultNodes, Collections.emptyList(), "A", "L", List.of("A", "L"), 14));

        Thread.sleep(500);

        // 5. Assert canonical payload AND actual graphCanvas rendered nodes/edges/count labels
        runOnFx(() -> {
            GraphController gc = main.getGraphController();
            JsonObject jsonAfter = JsonParser.parseString(gc.getCanonicalPayload()).getAsJsonObject();
            assertGraphMatchesFixture(jsonAfter, fixtureJson);

            // Assert actual graphCanvas rendered snapshot
            var snapshot = gc.getGraphCanvas().getLayoutSnapshot();
            assertNotNull(snapshot);
            assertEquals(20, snapshot.getNodeNames().size(), "Rendered canvas node count must remain 20");

            // Assert count labels
            Label lblNodes = (Label) currentStage.getScene().lookup("#graphNodeCount");
            if (lblNodes != null) assertEquals("20", lblNodes.getText(), "Node count label must remain 20");
            Label lblEdges = (Label) currentStage.getScene().lookup("#graphEdgeCount");
            if (lblEdges != null) assertEquals("38", lblEdges.getText(), "Edge count label must remain 38");

            // Assert solve metrics did NOT get overwritten by default cost 14
            Label lblCost = (Label) currentStage.getScene().lookup("#resultCost");
            if (lblCost != null) assertEquals("—", lblCost.getText(), "Cost must remain '—' and not 14");
            Label lblPath = (Label) currentStage.getScene().lookup("#resultPath");
            if (lblPath != null) assertEquals("Chưa phân tích", lblPath.getText(), "Path must remain 'Chưa phân tích'");
        });
    }

    @Test
    void testOutOfOrderDatasetLoadsPreservesLatest() throws Exception {
        MainController main = loadMainController();

        CompletableFuture<DatasetDetailDto> slowFutureA = new CompletableFuture<>() {
            @Override
            public boolean cancel(boolean mayInterruptIfRunning) {
                return false; // Non-cancellable to simulate late network arrival
            }
        };
        CompletableFuture<DatasetDetailDto> fastFutureB = new CompletableFuture<>();

        runOnFx(() -> {
            main.showView("datasets");
            DatasetsController dc = (DatasetsController) main.getController("datasets");

            RemoteDatasetClient outOfOrderClient = new RemoteDatasetClient() {
                @Override
                public CompletableFuture<DatasetDetailDto> loadAsync(String id, String idempotencyKey) {
                    if ("ds-A".equals(id)) return slowFutureA;
                    if ("ds-B".equals(id)) return fastFutureB;
                    return CompletableFuture.completedFuture(null);
                }
                @Override
                public CompletableFuture<DatasetListResponseDto> listAsync(DatasetListRequestDto req) {
                    return CompletableFuture.completedFuture(new DatasetListResponseDto(Collections.emptyList(), 0, 1, 10));
                }
            };

            try {
                Field fClient = DatasetsController.class.getDeclaredField("datasetClient");
                fClient.setAccessible(true);
                fClient.set(dc, outOfOrderClient);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }

            // Click load dataset A
            dc.handleLoadDataset(new DatasetSummaryDto("ds-A", "user", "user", false, "GRAPH", "Dataset A", "", "PUBLIC", 1, 0, "", ""));
            // Rapidly click load dataset B
            dc.handleLoadDataset(new DatasetSummaryDto("ds-B", "user", "user", false, "GRAPH", "Dataset B", "", "PUBLIC", 1, 0, "", ""));

            // Dataset B returns first
            String bPayload = "{\"nodes\":[\"1\",\"2\",\"3\",\"4\",\"5\",\"6\",\"7\",\"8\",\"9\",\"10\"],\"edges\":[[\"1\",\"2\",1]],\"source\":\"1\",\"destination\":\"10\"}";
            fastFutureB.complete(new DatasetDetailDto(
                    new DatasetSummaryDto("ds-B", "user", "user", false, "GRAPH", "Dataset B", "", "PUBLIC", 1, 0, "", ""),
                    bPayload,
                    Map.of("source", "1", "destination", "10")
            ));
        });

        Thread.sleep(400);

        // Verify Dataset B is applied
        runOnFx(() -> {
            GraphController gc = main.getGraphController();
            JsonObject jsonB = JsonParser.parseString(gc.getCanonicalPayload()).getAsJsonObject();
            assertEquals("1", jsonB.get("source").getAsString(), "Dataset B must be loaded");
            assertEquals("10", jsonB.get("destination").getAsString(), "Dataset B destination must be 10");
        });

        // Now complete slowFutureA AFTER B has already been applied
        String aPayload = "{\"nodes\":[\"99\",\"100\"],\"edges\":[[\"99\",\"100\",5]],\"source\":\"99\",\"destination\":\"100\"}";
        boolean completed = slowFutureA.complete(new DatasetDetailDto(
                new DatasetSummaryDto("ds-A", "user", "user", false, "GRAPH", "Dataset A", "", "PUBLIC", 1, 0, "", ""),
                aPayload,
                Map.of("source", "99", "destination", "100")
        ));
        assertTrue(completed, "complete(A) must succeed");

        Thread.sleep(400);

        // Verify Dataset B remains intact and was NOT overwritten by late-arriving Dataset A
        runOnFx(() -> {
            GraphController gc = main.getGraphController();
            JsonObject currentJson = JsonParser.parseString(gc.getCanonicalPayload()).getAsJsonObject();
            assertEquals("1", currentJson.get("source").getAsString(), "Dataset B must NOT be overwritten by late-arriving Dataset A");
            assertEquals("10", currentJson.get("destination").getAsString(), "Dataset B destination must remain 10");
        });
    }

    @Test
    void testInvalidOrNullDatasetShowsErrorAndDoesNotCorruptState() throws Exception {
        MainController main = loadMainController();
        File fixture = getPortableFixtureFile();
        JsonObject fixtureJson = JsonParser.parseString(Files.readString(fixture.toPath())).getAsJsonObject();
        String fixtureData = Files.readString(fixture.toPath());

        runOnFx(() -> {
            main.showView("graph");
            GraphController gc = main.getGraphController();
            gc.setSuppressAlertsForTesting(true);

            // 1. FIRST establish a NON-DEFAULT 20-node/38-edge state
            DatasetSummaryDto validSummary = new DatasetSummaryDto("ds-20", "user", "user", false, "GRAPH", "Valid 20", "", "PUBLIC", 1, 0, "", "");
            DatasetDetailDto validDetail = new DatasetDetailDto(validSummary, fixtureData, Map.of("source", "A", "destination", "T"));
            gc.loadDataset(validDetail);

            JsonObject establishedJson = JsonParser.parseString(gc.getCanonicalPayload()).getAsJsonObject();
            assertGraphMatchesFixture(establishedJson, fixtureJson);

            // 2. Pass null detail
            gc.loadDataset(null);
            assertNotNull(gc.getLastLoadError(), "Rejected null graph load must report an error");
            JsonObject afterNullJson = JsonParser.parseString(gc.getCanonicalPayload()).getAsJsonObject();
            assertGraphMatchesFixture(afterNullJson, fixtureJson); // Must retain established 20-node/38-edge graph!

            // 3. Pass corrupt JSON: rejected, preserves previous valid 20-node/38-edge graph
            DatasetSummaryDto errSummary = new DatasetSummaryDto("ds-err", "user", "user", false, "GRAPH", "Err", "", "PUBLIC", 1, 0, "", "");
            DatasetDetailDto corruptDetail = new DatasetDetailDto(errSummary, "{ this is not valid json }", Collections.emptyMap());
            gc.loadDataset(corruptDetail);
            assertNotNull(gc.getLastLoadError(), "Rejected corrupt graph load must report an error");
            JsonObject afterCorruptJson = JsonParser.parseString(gc.getCanonicalPayload()).getAsJsonObject();
            assertGraphMatchesFixture(afterCorruptJson, fixtureJson); // Must retain established 20-node/38-edge graph!
            assertNotNull(gc.getGraphCanvas().getLayoutSnapshot(), "Canvas layout must be preserved on rejected load");

            // 4. Test CPU analogous load path: establish NON-DEFAULT CPU state first
            main.showView("cpu");
            CpuController cc = main.getCpuController();
            cc.setSuppressAlertsForTesting(true);

            String nonDefaultCpu = "[{\"name\":\"P100\",\"arrival\":1,\"burst\":8,\"priority\":2}," +
                    "{\"name\":\"P101\",\"arrival\":2,\"burst\":4,\"priority\":1}," +
                    "{\"name\":\"P102\",\"arrival\":3,\"burst\":6,\"priority\":3}]";
            DatasetSummaryDto cpuSummary = new DatasetSummaryDto("ds-cpu", "user", "user", false, "CPU", "CPU 3 Procs", "", "PUBLIC", 1, 0, "", "");
            DatasetDetailDto validCpuDetail = new DatasetDetailDto(cpuSummary, nonDefaultCpu, Map.of("algorithm", "Priority"));
            cc.loadDataset(validCpuDetail);

            assertEquals(nonDefaultCpu, cc.getCanonicalPayload(), "CPU must establish non-default 3 processes");

            // Null CPU detail must preserve established state
            cc.loadDataset(null);
            assertNotNull(cc.getLastLoadError(), "Rejected null CPU load must report an error");
            assertEquals(nonDefaultCpu, cc.getCanonicalPayload(), "Null CPU detail must not corrupt established CPU state");

            // Corrupt CPU detail must preserve established state
            DatasetDetailDto corruptCpu = new DatasetDetailDto(cpuSummary, "{ invalid cpu json", Collections.emptyMap());
            cc.loadDataset(corruptCpu);
            assertNotNull(cc.getLastLoadError(), "Rejected corrupt CPU load must report an error");
            assertEquals(nonDefaultCpu, cc.getCanonicalPayload(), "Corrupt CPU payload must preserve established state");
        });
    }
}
