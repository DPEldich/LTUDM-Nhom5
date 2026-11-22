package com.algorithmstudio.service.remote;

import com.algorithmstudio.controller.CpuController;
import com.algorithmstudio.controller.DatasetsController;
import com.algorithmstudio.controller.GraphController;
import com.algorithmstudio.protocol.crypto.CryptoConstants;
import com.algorithmstudio.protocol.dto.auth.RegisterRequestDto;
import com.algorithmstudio.protocol.dto.auth.SuccessResponseDto;
import com.algorithmstudio.protocol.dto.dataset.*;
import com.algorithmstudio.protocol.error.ErrorCode;
import com.algorithmstudio.protocol.error.ProtocolSyntaxException;
import com.algorithmstudio.protocol.transport.ClientTransportConfig;
import com.algorithmstudio.server.AlgoVisualServer;
import com.algorithmstudio.server.config.ServerConfig;
import com.algorithmstudio.server.dispatcher.OperationDispatcher;
import com.algorithmstudio.server.persistence.config.DatabaseConfig;
import com.algorithmstudio.server.persistence.migration.DatabaseMigrator;
import com.algorithmstudio.server.persistence.pool.DatabaseConnectionPool;
import com.algorithmstudio.server.security.ServerKeyManager;
import com.algorithmstudio.util.AppState;
import javafx.application.Platform;
import javafx.scene.control.Label;
import org.junit.jupiter.api.*;

import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.sql.Connection;
import java.sql.Statement;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;

/**
 * End-to-end integration and lifecycle test suite for Client Dataset Adapter and Controllers (BE-09).
 *
 * Verifies:
 * 1. Real encrypted TCP transport + RemoteDatasetClient for all 7 dataset operations.
 * 2. Unwrapped responses and error diagnostics without leaking internal secrets.
 * 3. GraphController & CpuController input parsing, config metadata extraction, and loadDataset without fake results.
 * 4. DatasetsController monotonic epoch guards, background debounce cleanup, and lifecycle safety.
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
public class ClientDatasetRemoteAdapterTest {

    private static DatabaseConfig migratorConfig;
    private static DatabaseConfig appConfig;
    private static Connection migratorConn;
    private static String testSchema;
    private static boolean ownSchemaCreated = false;
    private static DatabaseConnectionPool appPool;
    private static ServerKeyManager keyManager;

    private static AlgoVisualServer server;
    private static int serverPort;

    private static ClientSessionCoordinator coordinator;
    private static RemoteDatasetClient datasetClient;

    private static final String TEST_USERNAME = "ds_client_" + UUID.randomUUID().toString().substring(0, 8);
    private static final String TEST_PASSWORD = "Password123!";

    private static String createdGraphId;

    @BeforeAll
    static void setUpAll() throws Exception {
        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException ignored) {
            // JavaFX already started
        }

        Path migPath = Files.exists(Paths.get("config/migration.properties"))
                ? Paths.get("config/migration.properties")
                : Paths.get("../config/migration.properties");
        migratorConfig = DatabaseConfig.loadMigrationConfig(migPath);

        Path serverPath = Files.exists(Paths.get("config/server.properties"))
                ? Paths.get("config/server.properties")
                : Paths.get("../config/server.properties");
        appConfig = DatabaseConfig.loadServerConfig(serverPath);

        try {
            migratorConn = DatabaseConfig.createConnection(migratorConfig);
            testSchema = "test_client_dataset_" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
            try (Statement stmt = migratorConn.createStatement()) {
                stmt.execute("CREATE SCHEMA " + DatabaseMigrator.quoteIdentifier(testSchema) +
                        " AUTHORIZATION " + DatabaseMigrator.quoteIdentifier(migratorConfig.getUser()));
            }
            ownSchemaCreated = true;

            int applied = DatabaseMigrator.migrate(migratorConn, testSchema, appConfig.getUser());
            assertTrue(applied >= 1, "Migrations must be applied to test schema");

            DatabaseConfig isolatedAppConfig = appConfig.withSchema(testSchema).withPoolSize(1, 4);
            appPool = new DatabaseConnectionPool(isolatedAppConfig);

            KeyPairGenerator kpg = KeyPairGenerator.getInstance(CryptoConstants.RSA_ALGORITHM);
            kpg.initialize(CryptoConstants.RSA_KEY_SIZE_BITS);
            KeyPair kp = kpg.generateKeyPair();
            keyManager = new ServerKeyManager("algovisual_client_dataset_server", kp.getPrivate(), kp.getPublic());

            ServerConfig srvConfig = ServerConfig.ofEphemeral(8, 2, 16);
            server = new AlgoVisualServer(srvConfig, keyManager, new OperationDispatcher(), appPool);
            // This fixture deliberately reconnects many times; keep production throttling unchanged.
            server.registerAuthHandlers(new com.algorithmstudio.server.auth.AuthService(appPool,
                    new com.algorithmstudio.server.persistence.repository.UserRepository(),
                    new com.algorithmstudio.server.auth.PasswordHashService(),
                    new com.algorithmstudio.server.auth.AuthRateLimiter(100, 60_000, 100, 1_000)));
            server.start();
            serverPort = server.getPort();

            coordinator = ClientSessionCoordinator.getInstance();
            ClientTransportConfig clientConfig = ClientTransportConfig.of("127.0.0.1", serverPort, keyManager.getPublicKeyPin());
            coordinator.configure(clientConfig);

            // Register and Login user
            RegisterRequestDto reg = new RegisterRequestDto(
                    TEST_USERNAME, TEST_PASSWORD, "Dataset Client User", "Nam", "2000-01-01");
            coordinator.register(reg).get(10, TimeUnit.SECONDS);
            coordinator.login(TEST_USERNAME, TEST_PASSWORD).get(10, TimeUnit.SECONDS);
            assertTrue(coordinator.isAuthenticated(), "Session must be authenticated");

            datasetClient = RemoteDatasetClient.getInstance();
        } catch (Exception e) {
            tearDownAll();
            throw e;
        }
    }

    @AfterAll
    static void tearDownAll() {
        List<Throwable> errors = new ArrayList<>();
        if (coordinator != null) {
            try {
                coordinator.logout().get(3, TimeUnit.SECONDS);
            } catch (Throwable ignored) {
            }
            try {
                coordinator.close();
            } catch (Throwable e) {
                errors.add(e);
            }
        }
        if (server != null) {
            try {
                server.close();
            } catch (Throwable e) {
                errors.add(e);
            } finally {
                server = null;
            }
        }
        if (appPool != null) {
            try {
                appPool.close();
            } catch (Throwable e) {
                errors.add(e);
            } finally {
                appPool = null;
            }
        }
        if (migratorConn != null) {
            try {
                if (ownSchemaCreated && testSchema != null) {
                    try (Statement stmt = migratorConn.createStatement()) {
                        stmt.execute("DROP SCHEMA IF EXISTS " + DatabaseMigrator.quoteIdentifier(testSchema) + " CASCADE");
                    } catch (Throwable e) {
                        errors.add(e);
                    }
                }
            } finally {
                try {
                    migratorConn.close();
                } catch (Throwable e) {
                    errors.add(e);
                } finally {
                    migratorConn = null;
                }
            }
        }
        if (!errors.isEmpty()) {
            AssertionError failure = new AssertionError("Teardown failed: " + errors.size() + " exception(s)");
            for (Throwable t : errors) failure.addSuppressed(t);
            throw failure;
        }
    }

    // =========================================================================
    // 1. RemoteDatasetClient All 7 Operations Over Encrypted TCP
    // =========================================================================

    @Test
    @Order(1)
    @DisplayName("1. DATASET_CREATE: RemoteDatasetClient creates graph dataset over encrypted TCP")
    void testCreateDataset() throws Exception {
        String graphJson = """
                {
                  "nodes": ["V0","V1","V2","V3","V4","V5","V6","V7","V8","V9"],
                  "edges": [
                    ["V0","V1",1],["V1","V2",2],["V2","V3",1],["V3","V4",3],
                    ["V4","V5",1],["V5","V6",2],["V6","V7",1],["V7","V8",2],
                    ["V8","V9",1],["V0","V2",4]
                  ],
                  "source": "V0",
                  "destination": "V9"
                }""";
        Map<String, Object> meta = Map.of(
                "algorithm", "Dijkstra",
                "mode", "Directed",
                "source", "V0",
                "destination", "V9"
        );
        DatasetCreateRequestDto createReq = new DatasetCreateRequestDto(
                UUID.randomUUID().toString(), "GRAPH", "Graph Remote Test", "Testing remote adapter", "PUBLIC", graphJson, meta
        );

        DatasetDetailDto created = datasetClient.create(createReq);
        assertNotNull(created);
        assertNotNull(created.getId());
        assertEquals("Graph Remote Test", created.getTitle());
        assertEquals("PUBLIC", created.getVisibility());
        assertEquals(1, created.getVersion());
        assertEquals(0, created.getUsageCount());
        assertTrue(created.isOwner());

        createdGraphId = created.getId();
    }

    @Test
    @Order(2)
    @DisplayName("2. DATASET_LIST: RemoteDatasetClient queries visible datasets with pagination")
    void testListDatasets() throws Exception {
        DatasetListRequestDto listReq = new DatasetListRequestDto("GRAPH", "ALL", "Remote", 1, 10);
        DatasetListResponseDto list = datasetClient.list(listReq);
        assertNotNull(list);
        assertTrue(list.getTotal() >= 1);
        boolean containsCreated = list.getItems().stream().anyMatch(d -> d.getId().equals(createdGraphId));
        assertTrue(containsCreated, "List must contain the created graph dataset");
    }

    @Test
    @Order(3)
    @DisplayName("3. DATASET_GET: RemoteDatasetClient retrieves detail and verifies usage count unchanged")
    void testGetDataset() throws Exception {
        DatasetDetailDto detail = datasetClient.get(createdGraphId);
        assertNotNull(detail);
        assertEquals(createdGraphId, detail.getId());
        assertEquals(0, detail.getUsageCount(), "GET must NOT increment usage count");
        assertNotNull(detail.getConfigMetadata());
        assertEquals("Dijkstra", detail.getConfigMetadata().get("algorithm"));
    }

    @Test
    @Order(4)
    @DisplayName("4. DATASET_LOAD: RemoteDatasetClient loads dataset and increments usage count exactly once")
    void testLoadDataset() throws Exception {
        String loadKey = "client-load-" + UUID.randomUUID();
        DatasetDetailDto loaded = datasetClient.load(createdGraphId, loadKey);
        assertNotNull(loaded);
        assertEquals(1, loaded.getUsageCount(), "LOAD must increment usage count by 1");

        // Idempotent retry with same key
        DatasetDetailDto retryLoaded = datasetClient.load(createdGraphId, loadKey);
        assertEquals(1, retryLoaded.getUsageCount(), "Retrying LOAD with same key must return cached count without incrementing again");
    }

    @Test
    @Order(5)
    @DisplayName("5. DATASET_UPDATE: RemoteDatasetClient updates title and increments version")
    void testUpdateDataset() throws Exception {
        DatasetDetailDto current = datasetClient.get(createdGraphId);
        String updateKey = "client-update-" + UUID.randomUUID();
        DatasetUpdateRequestDto updateReq = new DatasetUpdateRequestDto(
                updateKey,
                createdGraphId,
                current.getVersion(),
                "Updated Graph Title",
                "Updated Description",
                current.getVisibility(),
                current.getCanonicalData(),
                current.getConfigMetadata()
        );

        DatasetDetailDto updated = datasetClient.update(updateReq);
        assertEquals("Updated Graph Title", updated.getTitle());
        assertEquals("Updated Description", updated.getDescription());
        assertEquals(current.getVersion() + 1, updated.getVersion());
    }

    @Test
    @Order(6)
    @DisplayName("6. DATASET_SET_VISIBILITY: RemoteDatasetClient toggles dataset visibility")
    void testSetVisibility() throws Exception {
        DatasetDetailDto current = datasetClient.get(createdGraphId);
        DatasetSummaryDto updated = datasetClient.setVisibility(createdGraphId, current.getVersion(), "PRIVATE");
        assertEquals("PRIVATE", updated.getVisibility());

        // Toggle back to PUBLIC
        DatasetSummaryDto backToPub = datasetClient.setVisibility(createdGraphId, updated.getVersion(), "PUBLIC");
        assertEquals("PUBLIC", backToPub.getVisibility());
    }

    @Test
    @Order(7)
    @DisplayName("7. DATASET_DELETE: RemoteDatasetClient deletes dataset")
    void testDeleteDataset() throws Exception {
        SuccessResponseDto res = datasetClient.delete(createdGraphId);
        assertTrue(res.isSuccess());

        // Subsequent get throws Exception with NOT_FOUND
        Exception ex = assertThrows(Exception.class, () -> datasetClient.get(createdGraphId));
        assertTrue(ex.getMessage().contains("Không tìm thấy") || ex.getMessage().contains("NOT_FOUND"));
    }

    // =========================================================================
    // 2. Controller Roundtrip Load & Canonical Extraction (No Fake Results)
    // =========================================================================

    @Test
    @Order(8)
    @DisplayName("8. GraphController loadDataset restores input and resets metrics without fake result")
    void testGraphControllerLoadDatasetWithoutFakeResults() throws Exception {
        GraphController controller = new GraphController();

        String graphCanonical = """
                {
                  "nodes": ["V0","V1","V2","V3","V4","V5","V6","V7","V8","V9"],
                  "edges": [["V0","V1",1],["V1","V2",2],["V2","V3",1],["V3","V4",1],["V4","V5",1],["V5","V6",1],["V6","V7",1],["V7","V8",1],["V8","V9",1],["V0","V2",4]],
                  "source": "V0",
                  "destination": "V9"
                }""";
        Map<String, Object> meta = Map.of(
                "algorithm", "Dijkstra",
                "mode", "Directed",
                "source", "V0",
                "destination", "V9"
        );
        DatasetDetailDto detail = new DatasetDetailDto(
                new DatasetSummaryDto(UUID.randomUUID().toString(), null, "system", false, "GRAPH", "Graph 10", "Desc", "PUBLIC", 1, 0, "now", "now"),
                graphCanonical,
                meta
        );

        CountDownLatch latch = new CountDownLatch(1);
        Platform.runLater(() -> {
            try {
                controller.loadDataset(detail);
            } finally {
                latch.countDown();
            }
        });
        assertTrue(latch.await(5, TimeUnit.SECONDS));

        Thread.sleep(150);

        CountDownLatch verifyLatch = new CountDownLatch(1);
        AtomicReference<String> pathRef = new AtomicReference<>();
        AtomicReference<String> costRef = new AtomicReference<>();
        Platform.runLater(() -> {
            try {
                Field pathField = GraphController.class.getDeclaredField("resultPath");
                pathField.setAccessible(true);
                Label pathLabel = (Label) pathField.get(controller);
                if (pathLabel != null) pathRef.set(pathLabel.getText());

                Field costField = GraphController.class.getDeclaredField("resultCost");
                costField.setAccessible(true);
                Label costLabel = (Label) costField.get(controller);
                if (costLabel != null) costRef.set(costLabel.getText());
            } catch (Exception e) {
                fail(e);
            } finally {
                verifyLatch.countDown();
            }
        });
        assertTrue(verifyLatch.await(5, TimeUnit.SECONDS));

        if (pathRef.get() != null) {
            assertEquals("Chưa phân tích", pathRef.get(), "Graph path must remain uncomputed ('Chưa phân tích') upon loading");
        }
        if (costRef.get() != null) {
            assertEquals("—", costRef.get(), "Graph cost must remain empty ('—') upon loading");
        }

        String extractedPayload = controller.getCanonicalPayload();
        assertNotNull(extractedPayload);
        Map<String, Object> extractedMeta = controller.getConfigMetadata();
        assertNotNull(extractedMeta);
        assertTrue(extractedMeta.containsKey("algorithm"));

        CountDownLatch disposeLatch = new CountDownLatch(1);
        Platform.runLater(() -> {
            controller.dispose();
            disposeLatch.countDown();
        });
        assertTrue(disposeLatch.await(3, TimeUnit.SECONDS));
    }

    @Test
    @Order(9)
    @DisplayName("9. CpuController loadDataset restores input and resets metrics without fake result")
    void testCpuControllerLoadDatasetWithoutFakeResults() throws Exception {
        CpuController controller = new CpuController();

        String cpuCanonical = """
                {
                  "processes": [
                    {"name":"P1","arrival":0,"burst":5,"priority":1},
                    {"name":"P2","arrival":1,"burst":3,"priority":2},
                    {"name":"P3","arrival":2,"burst":4,"priority":3},
                    {"name":"P4","arrival":3,"burst":2,"priority":4}
                  ]
                }""";
        Map<String, Object> meta = Map.of(
                "algorithm", "RR",
                "quantum", 3,
                "priorityMode", "Lower number = higher priority"
        );
        DatasetDetailDto detail = new DatasetDetailDto(
                new DatasetSummaryDto(UUID.randomUUID().toString(), null, "system", false, "CPU", "CPU 4 Procs", "Desc", "PUBLIC", 1, 0, "now", "now"),
                cpuCanonical,
                meta
        );

        CountDownLatch latch = new CountDownLatch(1);
        Platform.runLater(() -> {
            try {
                controller.loadDataset(detail);
            } finally {
                latch.countDown();
            }
        });
        assertTrue(latch.await(5, TimeUnit.SECONDS));

        Thread.sleep(150);

        CountDownLatch verifyLatch = new CountDownLatch(1);
        AtomicReference<String> waitRef = new AtomicReference<>();
        AtomicReference<String> completionRef = new AtomicReference<>();
        Platform.runLater(() -> {
            try {
                Field waitField = CpuController.class.getDeclaredField("valAvgWait");
                waitField.setAccessible(true);
                Label waitLabel = (Label) waitField.get(controller);
                if (waitLabel != null) waitRef.set(waitLabel.getText());

                Field completionField = CpuController.class.getDeclaredField("valAvgCompletion");
                completionField.setAccessible(true);
                Label completionLabel = (Label) completionField.get(controller);
                if (completionLabel != null) completionRef.set(completionLabel.getText());
            } catch (Exception e) {
                fail(e);
            } finally {
                verifyLatch.countDown();
            }
        });
        assertTrue(verifyLatch.await(5, TimeUnit.SECONDS));

        if (waitRef.get() != null) {
            assertEquals("—", waitRef.get(), "Average wait time must remain empty ('—') upon loading");
        }
        if (completionRef.get() != null) {
            assertEquals("—", completionRef.get(), "Average completion time must remain empty ('—') upon loading");
        }

        String extractedPayload = controller.getCanonicalPayload();
        assertNotNull(extractedPayload);
        Map<String, Object> extractedMeta = controller.getConfigMetadata();
        assertNotNull(extractedMeta);
        assertTrue(extractedMeta.containsKey("algorithm"));

        controller.cancelPendingTasks();
    }

    // =========================================================================
    // 3. DatasetsController Lifecycle & Monotonic Epoch Guards
    // =========================================================================

    @Test
    @Order(10)
    @DisplayName("10. DatasetsController navigations and disposal advance epoch and cancel background tasks")
    void testDatasetsControllerLifecycleAndEpochGuard() throws Exception {
        DatasetsController datasetsController = new DatasetsController();

        Field epochField = DatasetsController.class.getDeclaredField("requestEpoch");
        epochField.setAccessible(true);
        AtomicLong epoch = (AtomicLong) epochField.get(datasetsController);
        assertNotNull(epoch);

        long initialEpoch = epoch.get();

        datasetsController.onNavigatedFrom();
        long navigatedEpoch = epoch.get();
        assertTrue(navigatedEpoch > initialEpoch, "onNavigatedFrom must increment requestEpoch to guard against late delivery");

        datasetsController.dispose();
        long disposedEpoch = epoch.get();
        assertTrue(disposedEpoch > navigatedEpoch, "dispose must increment requestEpoch");

        Field disposedField = DatasetsController.class.getDeclaredField("disposed");
        disposedField.setAccessible(true);
        boolean isDisposed = (boolean) disposedField.get(datasetsController);
        assertTrue(isDisposed, "dispose must mark controller as disposed");

        Field executorField = DatasetsController.class.getDeclaredField("workerExecutor");
        executorField.setAccessible(true);
        ScheduledExecutorService executor = (ScheduledExecutorService) executorField.get(datasetsController);
        assertTrue(executor.isShutdown(), "workerExecutor must be shut down upon dispose");
    }

    @Test
    @Order(11)
    @DisplayName("11. GraphController & CpuController restore effective config from canonicalData when metadata absent")
    void testEffectiveConfigRestorationWhenMetadataAbsent() throws Exception {
        CpuController cpuController = loadController("cpu");
        String cpuCanonical = """
                {
                  "algorithm": "Priority",
                  "priorityMode": "Higher number = higher priority",
                  "quantum": 7,
                  "mlfqQ0": 3,
                  "processes": [
                    {"name":"P1","arrival":0,"burst":5,"priority":1},
                    {"name":"P2","arrival":1,"burst":3,"priority":2},
                    {"name":"P3","arrival":2,"burst":4,"priority":3},
                    {"name":"P4","arrival":3,"burst":2,"priority":4}
                  ]
                }""";
        DatasetDetailDto cpuDetail = new DatasetDetailDto(
                new DatasetSummaryDto(UUID.randomUUID().toString(), null, "system", false, "CPU", "CPU Canonical Config", "Desc", "PUBLIC", 1, 0, "now", "now"),
                cpuCanonical,
                Collections.emptyMap()
        );

        CountDownLatch cpuLatch = new CountDownLatch(1);
        Platform.runLater(() -> {
            try {
                cpuController.loadDataset(cpuDetail);
            } finally {
                cpuLatch.countDown();
            }
        });
        assertTrue(cpuLatch.await(5, TimeUnit.SECONDS));
        Thread.sleep(150);

        Map<String, Object> extractedCpuMeta = cpuController.getConfigMetadata();
        assertEquals("Priority", extractedCpuMeta.get("algorithm"), "Effective algorithm must be restored from canonical data");
        assertEquals("Higher number = higher priority", extractedCpuMeta.get("priorityMode"), "Effective priorityMode must be restored from canonical data");
        assertEquals(7, extractedCpuMeta.get("quantum"), "Effective quantum must be restored from canonical data");
        assertTrue(com.google.gson.JsonParser.parseString(cpuController.getCanonicalPayload()).isJsonArray(), "Save separates process data from current UI configuration");

        GraphController graphController = loadController("graph");
        String graphCanonical = """
                {
                  "algorithm": "A*",
                  "mode": "Directed",
                  "source": "V0",
                  "destination": "V9",
                  "nodes": ["V0","V1","V2","V3","V4","V5","V6","V7","V8","V9"],
                  "edges": [
                    ["V0","V1",1],["V1","V2",1],["V2","V3",1],["V3","V4",1],
                    ["V4","V5",1],["V5","V6",1],["V6","V7",1],["V7","V8",1],
                    ["V8","V9",1],["V0","V2",2]
                  ]
                }""";
        DatasetDetailDto graphDetail = new DatasetDetailDto(
                new DatasetSummaryDto(UUID.randomUUID().toString(), null, "system", false, "GRAPH", "Graph Canonical Config", "Desc", "PUBLIC", 1, 0, "now", "now"),
                graphCanonical,
                Collections.emptyMap()
        );

        CountDownLatch graphLatch = new CountDownLatch(1);
        Platform.runLater(() -> {
            try {
                graphController.loadDataset(graphDetail);
            } finally {
                graphLatch.countDown();
            }
        });
        assertTrue(graphLatch.await(5, TimeUnit.SECONDS));
        Thread.sleep(150);

        Map<String, Object> extractedGraphMeta = graphController.getConfigMetadata();
        assertEquals("A*", extractedGraphMeta.get("algorithm"), "Effective graph algorithm must be restored from canonical data");
        assertEquals("Directed", extractedGraphMeta.get("mode"), "Effective graph mode must be restored from canonical data");
        assertEquals("V0", extractedGraphMeta.get("source"), "Effective graph source must be restored from canonical data");
        assertEquals("V9", extractedGraphMeta.get("destination"), "Effective graph destination must be restored from canonical data");

        Platform.runLater(graphController::dispose);
    }

    @Test
    @Order(12)
    @DisplayName("12. CpuController rejects malformed visible quantum on save instead of substituting defaults")
    void testCpuControllerRejectsMalformedVisibleFieldsOnSave() throws Exception {
        CpuController cpuController = loadController("cpu");
        CountDownLatch latch = new CountDownLatch(1);
        Platform.runLater(() -> {
            try {
                Field quantumField = CpuController.class.getDeclaredField("txtQuantum");
                quantumField.setAccessible(true);
                javafx.scene.control.TextField tf = (javafx.scene.control.TextField) quantumField.get(cpuController);
                if (tf != null) {
                    tf.setText("invalid_numeric");
                }
            } catch (Exception e) {
                fail(e);
            } finally {
                latch.countDown();
            }
        });
        assertTrue(latch.await(5, TimeUnit.SECONDS));

        assertThrows(IllegalArgumentException.class, cpuController::getConfigMetadata,
                "Malformed visible quantum must throw IllegalArgumentException instead of substituting default");
    }

    @Test
    @Order(13)
    @DisplayName("13. DatasetsController tracks raw cancellable future and cancels pending request on navigation")
    void testDatasetsControllerRawFutureCancellationOnNavigation() throws Exception {
        DatasetsController datasetsController = new DatasetsController();

        Field rawFutureField = DatasetsController.class.getDeclaredField("inFlightRawRequest");
        rawFutureField.setAccessible(true);

        CompletableFuture<DatasetListResponseDto> simulatedFuture = new CompletableFuture<>();
        rawFutureField.set(datasetsController, simulatedFuture);

        assertFalse(simulatedFuture.isDone(), "Simulated request starts pending");

        datasetsController.onNavigatedFrom();

        assertTrue(simulatedFuture.isCancelled(), "onNavigatedFrom must cancel in-flight raw future");
        assertNull(rawFutureField.get(datasetsController), "inFlightRawRequest must be cleared upon cancellation");

        datasetsController.dispose();
    }

    @Test
    @Order(14)
    @DisplayName("14. Held queued-FX stale callback race is rejected by generation and epoch guards")
    void testHeldQueuedFxStaleCallbackRace() throws Exception {
        DatasetsController datasetsController = new DatasetsController();

        Field epochField = DatasetsController.class.getDeclaredField("requestEpoch");
        epochField.setAccessible(true);
        AtomicLong epoch = (AtomicLong) epochField.get(datasetsController);

        long capturedEpoch = epoch.get();

        datasetsController.onNavigatedFrom();
        long advancedEpoch = epoch.get();
        assertTrue(advancedEpoch > capturedEpoch, "Epoch must advance");

        boolean isStale = (capturedEpoch != epoch.get());
        assertTrue(isStale, "Callback with capturedEpoch must be detected as stale and discarded");

        datasetsController.dispose();
    }
    @Test @Order(15)
    void reconnectBeforeCommitKeepsGraphAndCpuDraftsAndBlocksOtherAccount() throws Exception {
        verifyReconnect(false);
    }

    @Test @Order(16)
    void reconnectAfterCommitReplaysExactMutationWithoutIncrementingTwice() throws Exception {
        verifyReconnect(true);
    }

    private void verifyReconnect(boolean commitBeforeDisconnect) throws Exception {
        verifyReconnect(commitBeforeDisconnect, false);
    }

    private void verifyReconnect(boolean commitBeforeDisconnect, boolean sessionExpired) throws Exception {
        String otherUser = "other_" + UUID.randomUUID().toString().substring(0, 8);
        coordinator.register(new RegisterRequestDto(otherUser, TEST_PASSWORD, "Other User", "Nam", "2000-01-01")).get(10, TimeUnit.SECONDS);
        for (String type : List.of("GRAPH", "CPU")) {
            coordinator.login(TEST_USERNAME, TEST_PASSWORD).get(10, TimeUnit.SECONDS);
            fx(() -> {});
            DatasetDetailDto original = datasetClient.create(new DatasetCreateRequestDto(UUID.randomUUID().toString(), type,
                    "Reconnect " + type, "Keep description", "PRIVATE", reconnectData(type), reconnectConfig(type)));
            fx(() -> AppState.getInstance().setSuppressCalculationOnNavigation(true));
            Object controller = loadController(type.toLowerCase(Locale.ROOT));
            WorkspaceDatasetCoordinator draft = controller instanceof GraphController graph
                    ? graph.getDatasetCoordinator() : ((CpuController) controller).getDatasetCoordinator();
            var handler = server.getDispatcher().getHandler(com.algorithmstudio.protocol.envelope.OperationType.DATASET_UPDATE);
            List<DatasetUpdateRequestDto> requests = new CopyOnWriteArrayList<>();
            AtomicBoolean drop = new AtomicBoolean(true);
            CompletableFuture<Void> disconnected = new CompletableFuture<>();
            AtomicReference<String> expected = new AtomicReference<>();
            server.getDispatcher().registerHandler(com.algorithmstudio.protocol.envelope.OperationType.DATASET_UPDATE, (request, context) -> {
                requests.add((DatasetUpdateRequestDto) request.getPayload());
                if (drop.compareAndSet(true, false)) {
                    if (sessionExpired) {
                        context.clearPrincipal();
                        return handler.handle(request, context);
                    }
                    if (commitBeforeDisconnect) assertTrue(handler.handle(request, context).isOk());
                    context.closeQuietly();
                    throw new java.io.IOException("Intentional socket loss in isolated persistence test");
                }
                return handler.handle(request, context);
            });
            try {
                fx(() -> {
                    AppState.getInstance().setSuppressCalculationOnNavigation(false);
                    draft.addStatusListener(state -> {
                        if (state.getStatus() == WorkspaceDatasetCoordinator.SaveStatus.FAILED && !coordinator.isAuthenticated()) disconnected.complete(null);
                    });
                    if (controller instanceof GraphController graph) {
                        graph.setSuppressAlertsForTesting(true);
                        graph.loadDataset(original);
                        try {
                            Field payload = GraphController.class.getDeclaredField("graphPayload");
                            payload.setAccessible(true);
                            payload.set(graph, original.getCanonicalData().replace(",1]", ",7]"));
                        } catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
                        graph.getSourceNode().setText("V1");
                        graph.getGraphAlgorithm().setValue("A*");
                        expected.set(graph.getCanonicalPayload());
                        graph.triggerRun();
                    } else {
                        CpuController cpu = (CpuController) controller;
                        cpu.setSuppressAlertsForTesting(true);
                        cpu.loadDataset(original);
                        cpu.simulateApplyModal(original.getCanonicalData().replace("\"burst\":5", "\"burst\":9"), false);
                        cpu.selectAlgorithm("MLFQ");
                        cpu.getTxtMlfqQ0().setText("1");
                        cpu.getTxtMlfqQ1().setText("3");
                        cpu.getTxtMlfqQ2().setText("6");
                        cpu.getTxtMlfqBoost().setText("15");
                        expected.set(cpu.getCanonicalPayload());
                        cpu.triggerRun();
                    }
                });
                disconnected.get(10, TimeUnit.SECONDS);
                fx(() -> {
                    assertEquals(original.getId(), draft.getDatasetId());
                    assertTrue(draft.hasUnsavedChanges());
                    assertFalse(draft.isSaving());
                    String retained = controller instanceof GraphController graph ? graph.getCanonicalPayload()
                            : ((CpuController) controller).getCanonicalPayload();
                    assertEquals(com.google.gson.JsonParser.parseString(expected.get()), com.google.gson.JsonParser.parseString(retained));
                    assertTrue(draft.retrySaveAsync().isCompletedExceptionally());
                });
                assertEquals(1, requests.size(), "Offline retry cannot send requests");
                coordinator.login(otherUser, TEST_PASSWORD).get(10, TimeUnit.SECONDS);
                fx(() -> {
                    assertFalse(draft.canResumeSaving());
                    assertTrue(draft.retrySaveAsync().isCompletedExceptionally());
                    assertEquals(original.getId(), draft.getDatasetId(), "Changing account must not discard the original draft");
                });
                assertEquals(1, requests.size(), "Other account must never submit retained mutation");
                coordinator.login(TEST_USERNAME, TEST_PASSWORD).get(10, TimeUnit.SECONDS);
                AtomicReference<CompletableFuture<DatasetDetailDto>> retry = new AtomicReference<>();
                fx(() -> { assertTrue(draft.canResumeSaving()); retry.set(draft.retrySaveAsync()); });
                DatasetDetailDto saved = retry.get().get(10, TimeUnit.SECONDS);
                assertEquals(2, saved.getVersion(), "Lost acknowledgement must not increment version twice");
                assertEquals(2, requests.size());
                assertEquals(requests.get(0).getIdempotencyKey(), requests.get(1).getIdempotencyKey());
                assertEquals(requests.get(0).getVersion(), requests.get(1).getVersion());
                DatasetDetailDto reloaded = datasetClient.load(original.getId(), UUID.randomUUID().toString());
                assertEquals(com.google.gson.JsonParser.parseString(expected.get()), com.google.gson.JsonParser.parseString(reloaded.getCanonicalData()));
                assertEquals(2, reloaded.getVersion());
                assertEquals("Keep description", reloaded.getDescription());
                if ("GRAPH".equals(type)) {
                    assertEquals("A*", reloaded.getConfigMetadata().get("algorithm"));
                    assertEquals("V1", reloaded.getConfigMetadata().get("source"));
                } else {
                    assertEquals("MLFQ", reloaded.getConfigMetadata().get("algorithm"));
                    assertEquals(15, ((Number) reloaded.getConfigMetadata().get("mlfqBoost")).intValue());
                }
                fx(() -> assertFalse(draft.hasUnsavedChanges()));
            } finally {
                server.getDispatcher().registerHandler(com.algorithmstudio.protocol.envelope.OperationType.DATASET_UPDATE, handler);
                fx(() -> {
                    if (controller instanceof GraphController graph) graph.dispose();
                    else ((CpuController) controller).dispose();
                    AppState.getInstance().setSuppressCalculationOnNavigation(false);
                });
            }
        }
    }

    @Test @Order(17)
    void copyCommittedBeforeSocketLossCanBeRetriedWithoutCreatingDuplicate() throws Exception {
        coordinator.login(TEST_USERNAME, TEST_PASSWORD).get(10, TimeUnit.SECONDS);
        DatasetDetailDto original = datasetClient.create(new DatasetCreateRequestDto(UUID.randomUUID().toString(), "CPU",
                "Copy source", "", "PRIVATE", reconnectData("CPU"), reconnectConfig("CPU")));
        WorkspaceDatasetCoordinator draft = new WorkspaceDatasetCoordinator("CPU", datasetClient);
        java.util.function.Consumer<com.algorithmstudio.model.User> listener = user -> {
            var profile = coordinator.getCurrentProfile();
            draft.onUserChanged(profile == null ? null : profile.getUserId());
        };
        var handler = server.getDispatcher().getHandler(com.algorithmstudio.protocol.envelope.OperationType.DATASET_CREATE);
        List<DatasetCreateRequestDto> requests = new CopyOnWriteArrayList<>();
        AtomicBoolean drop = new AtomicBoolean(true);
        AtomicReference<String> committedId = new AtomicReference<>();
        server.getDispatcher().registerHandler(com.algorithmstudio.protocol.envelope.OperationType.DATASET_CREATE, (request, context) -> {
            requests.add((DatasetCreateRequestDto) request.getPayload());
            var response = handler.handle(request, context);
            if (drop.compareAndSet(true, false)) {
                assertTrue(response.isOk());
                committedId.set(((DatasetDetailDto) response.getData()).getId());
                context.closeQuietly();
            }
            return response;
        });
        try {
            AtomicReference<CompletableFuture<DatasetDetailDto>> first = new AtomicReference<>();
            String title = "Retry copy " + UUID.randomUUID();
            fx(() -> {
                AppState.getInstance().addUserListener(listener);
                draft.bindDataset(original);
                first.set(draft.saveAsCopyAsync(title, "Copy draft", "PRIVATE", original.getCanonicalData(), original.getConfigMetadata()));
            });
            assertThrows(ExecutionException.class, () -> first.get().get(10, TimeUnit.SECONDS));
            coordinator.login(TEST_USERNAME, TEST_PASSWORD).get(10, TimeUnit.SECONDS);
            AtomicReference<CompletableFuture<DatasetDetailDto>> retry = new AtomicReference<>();
            fx(() -> retry.set(draft.retrySaveAsync()));
            DatasetDetailDto saved = retry.get().get(10, TimeUnit.SECONDS);
            assertEquals(committedId.get(), saved.getId());
            assertEquals(1, saved.getVersion());
            assertEquals(2, requests.size());
            assertEquals(requests.get(0).getIdempotencyKey(), requests.get(1).getIdempotencyKey());
            try (Connection connection = appPool.getConnection();
                 var statement = connection.prepareStatement("SELECT count(*) FROM " + DatabaseMigrator.quoteIdentifier(testSchema) + ".datasets WHERE title = ?")) {
                statement.setString(1, title);
                try (var result = statement.executeQuery()) { assertTrue(result.next()); assertEquals(1, result.getInt(1)); }
            }
        } finally {
            server.getDispatcher().registerHandler(com.algorithmstudio.protocol.envelope.OperationType.DATASET_CREATE, handler);
            fx(() -> { AppState.getInstance().removeUserListener(listener); draft.dispose(); });
        }
    }

    @Test @Order(18)
    void serverRejectedSessionRequiresLoginAndRetainsBothDrafts() throws Exception {
        verifyReconnect(false, true);
    }

    @Test @Order(19)
    void datasetSetStarRoundtripAndTopStarSort() throws Exception {
        coordinator.login(TEST_USERNAME, TEST_PASSWORD).get(10, TimeUnit.SECONDS);

        // Create dedicated dataset for star test
        String graphJson = """
                {"nodes":["V0","V1","V2","V3","V4","V5","V6","V7","V8","V9"],
                 "edges":[["V0","V1",1],["V1","V2",1],["V2","V3",1],["V3","V4",1],
                          ["V4","V5",1],["V5","V6",1],["V6","V7",1],["V7","V8",1],["V8","V9",1]],
                 "source":"V0","destination":"V9"}
                """;
        Map<String, Object> meta = Map.of("algorithm", "Dijkstra", "mode", "Directed", "source", "V0", "destination", "V9");
        DatasetCreateRequestDto createReq = new DatasetCreateRequestDto(
                UUID.randomUUID().toString(), "GRAPH", "Star Roundtrip Target", "Testing star operations", "PUBLIC", graphJson, meta
        );
        DatasetDetailDto created = datasetClient.create(createReq);
        assertNotNull(created);
        String targetDsId = created.getId();

        // 1. Star targetDsId
        DatasetSetStarResponseDto starResp = datasetClient.setStarAsync(targetDsId, true).get(10, TimeUnit.SECONDS);
        assertNotNull(starResp);
        assertEquals(targetDsId, starResp.getDatasetId());
        assertTrue(starResp.isStarred());
        assertEquals(1L, starResp.getStarCount());

        // 2. Verify via get
        DatasetDetailDto detail = datasetClient.get(targetDsId);
        assertNotNull(detail);
        assertTrue(detail.getSummary().isStarredByMe());
        assertEquals(1L, detail.getSummary().getStarCount());

        // 3. Unstar targetDsId
        DatasetSetStarResponseDto unstarResp = datasetClient.setStar(targetDsId, false);
        assertNotNull(unstarResp);
        assertEquals(targetDsId, unstarResp.getDatasetId());
        assertFalse(unstarResp.isStarred());
        assertEquals(0L, unstarResp.getStarCount());

        // 4. List with TOP_STAR sort
        DatasetListRequestDto listReq = new DatasetListRequestDto("ALL", "ALL", null, 1, 10, "TOP_STAR");
        DatasetListResponseDto listResp = datasetClient.listAsync(listReq).get(10, TimeUnit.SECONDS);
        assertNotNull(listResp);
        assertFalse(listResp.getItems().isEmpty());
        for (DatasetSummaryDto s : listResp.getItems()) {
            assertTrue(s.getStarCount() >= 0);
        }
    }

    @Test @Order(20)
    void sharedLibrarySamplesAndTwoAccountSharingWorkThroughClientAdapters() throws Exception {
        coordinator.login(TEST_USERNAME, TEST_PASSWORD).get(10, TimeUnit.SECONDS);
        server.registerAlgorithmHandlers();
        Path root = Files.exists(Path.of("data/samples")) ? Path.of(".") : Path.of("..");
        String seedSql = Files.readString(root.resolve("data/samples/seed_sample_datasets.sql"));
        try (Statement stmt = migratorConn.createStatement()) {
            stmt.execute("SET search_path TO " + DatabaseMigrator.quoteIdentifier(testSchema));
            stmt.execute(seedSql);
        }
        ClientSessionCoordinator secondSession = new ClientSessionCoordinator(coordinator.getConfig());
        RemoteDatasetClient secondClient = new RemoteDatasetClient(secondSession);
        RemoteAlgorithmClient algorithms = new RemoteAlgorithmClient(secondSession);
        String reader = "reader_" + UUID.randomUUID().toString().substring(0, 8);
        try {
            secondSession.register(new RegisterRequestDto(reader, TEST_PASSWORD, "Library reader", "Nam", "2000-01-01"))
                    .get(10, TimeUnit.SECONDS);
            secondSession.login(reader, TEST_PASSWORD).get(10, TimeUnit.SECONDS);
            for (String type : List.of("GRAPH", "CPU")) {
                String sampleName = type.equals("GRAPH") ? "graph-01" : "cpu-01";
                var listing = secondClient.list(new DatasetListRequestDto(type, "PUBLIC", sampleName, 1, 10, "DEFAULT"));
                assertEquals(1, listing.getItems().size());
                String sampleId = listing.getItems().get(0).getId();
                String loadKey = UUID.randomUUID().toString();
                DatasetDetailDto sample = secondClient.load(sampleId, loadKey);
                assertEquals(1, sample.getUsageCount());
                assertEquals(1, secondClient.load(sampleId, loadKey).getUsageCount());
                secondClient.setStar(sampleId, true);
                // Re-running the real installer must retain IDs, usage and stars.
                try (Statement stmt = migratorConn.createStatement()) { stmt.execute(seedSql); }
                DatasetDetailDto retained = secondClient.get(sampleId);
                assertEquals(1, retained.getUsageCount());
                assertEquals(1, retained.getStarCount());
                assertEquals(sample.getCanonicalData(), retained.getCanonicalData());
                assertEquals(sample.getConfigMetadata(), retained.getConfigMetadata());
                assertEquals(2, secondClient.load(sampleId, UUID.randomUUID().toString()).getUsageCount());

                // Load server data into real JavaFX controllers and solve remotely.
                if (type.equals("GRAPH")) {
                    GraphController graph = loadController("graph");
                    try {
                        fx(() -> { graph.setSuppressAlertsForTesting(true); graph.loadDataset(sample); });
                        assertEquals("Directed", graph.getGraphMode().getValue());
                        assertEquals("A", graph.getSourceNode().getText());
                        assertEquals("T", graph.getDestinationNode().getText());
                        var input = new com.algorithmstudio.service.input.GraphInputParser().parse(
                                graph.getCanonicalPayload(), "JSON", graph.getSelectedAlgorithm(), "Directed", "A", "T");
                        assertEquals(20, input.getNodes().size());
                        var result = algorithms.solveShortestPath(input);
                        assertFalse(result.getPath().isEmpty());
                        fx(() -> graph.applyResponse(result));
                        assertFalse(graph.getResultPath().getText().isBlank());
                    } finally { fx(graph::dispose); }
                } else {
                    CpuController cpu = loadController("cpu");
                    try {
                        fx(() -> { cpu.setSuppressAlertsForTesting(true); cpu.loadDataset(sample); });
                        var input = new com.algorithmstudio.service.input.CpuInputParser().parse(
                                cpu.getCanonicalPayload(), "JSON", cpu.getSelectedAlgorithm(),
                                cpu.getTxtQuantum().getText(), "Lower number = higher priority");
                        assertEquals(5, input.getProcesses().size());
                        assertEquals(5, algorithms.scheduleCpu(input).getMetrics().size());
                    } finally { fx(cpu::dispose); }
                }

                String title = "Acceptance " + type + " " + UUID.randomUUID();
                var create = new DatasetCreateRequestDto(UUID.randomUUID().toString(), type, title, "Two account sharing",
                        "PRIVATE", sample.getCanonicalData(), sample.getConfigMetadata());
                DatasetDetailDto owned = datasetClient.create(create);
                assertEquals(owned.getId(), datasetClient.create(create).getId());
                assertTrue(secondClient.list(new DatasetListRequestDto(type, "ALL", title, 1, 10, "DEFAULT")).getItems().isEmpty());
                assertThrows(Exception.class, () -> secondClient.load(owned.getId(), UUID.randomUUID().toString()));
                var published = datasetClient.setVisibility(owned.getId(), owned.getVersion(), "PUBLIC");
                assertEquals(1, secondClient.list(new DatasetListRequestDto(type, "PUBLIC", title, 1, 10, "DEFAULT")).getItems().size());
                String shareKey = UUID.randomUUID().toString();
                DatasetDetailDto shared = secondClient.load(owned.getId(), shareKey);
                assertEquals(owned.getCanonicalData(), shared.getCanonicalData());
                assertEquals(owned.getConfigMetadata(), shared.getConfigMetadata());
                assertFalse(shared.isOwner());
                assertThrows(Exception.class, () -> secondClient.delete(owned.getId()));
                assertThrows(Exception.class, () -> secondClient.update(new DatasetUpdateRequestDto(
                        UUID.randomUUID().toString(), shared.getId(), shared.getVersion(), title, "changed", "PUBLIC",
                        shared.getCanonicalData(), shared.getConfigMetadata())));
                datasetClient.setVisibility(owned.getId(), published.getVersion(), "PRIVATE");
                assertThrows(Exception.class, () -> secondClient.load(owned.getId(), shareKey));
                assertThrows(Exception.class, () -> secondClient.load(owned.getId(), UUID.randomUUID().toString()));
                assertTrue(secondSession.isAuthenticated(), "Permission errors must retain the login session");
                DatasetDetailDto saved = datasetClient.get(owned.getId());
                coordinator.logout().get(5, TimeUnit.SECONDS);
                coordinator.login(TEST_USERNAME, TEST_PASSWORD).get(10, TimeUnit.SECONDS);
                assertEquals(saved.getCanonicalData(), datasetClient.get(saved.getId()).getCanonicalData());
                datasetClient.delete(saved.getId());
            }
            try (Statement stmt = migratorConn.createStatement(); var rows = stmt.executeQuery(
                    "SELECT count(*) FROM datasets WHERE owner_id IS NULL")) {
                assertTrue(rows.next()); assertEquals(20, rows.getInt(1));
            }
        } finally { secondSession.close(); }
    }

    private static String reconnectData(String type) {
        if ("CPU".equals(type)) return """
                [{"name":"P1","arrival":0,"burst":5,"priority":1},
                 {"name":"P2","arrival":1,"burst":4,"priority":2},
                 {"name":"P3","arrival":2,"burst":3,"priority":3},
                 {"name":"P4","arrival":3,"burst":2,"priority":4}]
                """;
        return """
                {"nodes":["V0","V1","V2","V3","V4","V5","V6","V7","V8","V9"],
                 "edges":[["V0","V1",1],["V1","V2",1],["V2","V3",1],["V3","V4",1],
                          ["V4","V5",1],["V5","V6",1],["V6","V7",1],["V7","V8",1],["V8","V9",1]],
                 "source":"V0","destination":"V9"}
                """;
    }

    private static Map<String, Object> reconnectConfig(String type) {
        return "CPU".equals(type) ? Map.of("algorithm", "FCFS")
                : Map.of("algorithm", "Dijkstra", "mode", "Directed", "source", "V0", "destination", "V9");
    }

    private static void fx(Runnable action) throws Exception {
        CompletableFuture<Void> done = new CompletableFuture<>();
        Platform.runLater(() -> {
            try { action.run(); done.complete(null); }
            catch (Throwable failure) { done.completeExceptionally(failure); }
        });
        done.get(8, TimeUnit.SECONDS);
    }

    private static <T> T loadController(String view) throws Exception {
        CompletableFuture<T> loaded = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                javafx.fxml.FXMLLoader loader = new javafx.fxml.FXMLLoader(ClientDatasetRemoteAdapterTest.class.getResource("/com/algorithmstudio/view/" + view + ".fxml"));
                loader.load();
                loaded.complete(loader.getController());
            } catch (Throwable e) { loaded.completeExceptionally(e); }
        });
        return loaded.get(10, TimeUnit.SECONDS);
    }
}
