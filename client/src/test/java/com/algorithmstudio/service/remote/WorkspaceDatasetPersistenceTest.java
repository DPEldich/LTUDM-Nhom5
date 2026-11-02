package com.algorithmstudio.service.remote;

import com.algorithmstudio.protocol.dto.dataset.DatasetCreateRequestDto;
import com.algorithmstudio.protocol.dto.dataset.DatasetDetailDto;
import com.algorithmstudio.protocol.dto.dataset.DatasetUpdateRequestDto;
import javafx.application.Platform;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Client-side integration tests for dataset provenance, analysis-driven auto-persistence,
 * version bump, parameter retention, foreign/system dataset read-only protection,
 * and multi-workspace independence (DATASET-PERSIST-01).
 */
public class WorkspaceDatasetPersistenceTest {

    @BeforeEach void authenticate() throws Exception { fx(() -> DatasetSessionTestSupport.authenticate("user-123")); }
    @AfterEach void signOut() throws Exception { fx(() -> DatasetSessionTestSupport.authenticate(null)); }

    @BeforeAll
    static void initFx() {
        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException alreadyStarted) {
            // FX platform already started
        }
        Platform.setImplicitExit(false);
    }

    private static void fx(Runnable r) throws Exception {
        CompletableFuture<Void> done = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                r.run();
                done.complete(null);
            } catch (Throwable t) {
                done.completeExceptionally(t);
            }
        });
        done.get(5, TimeUnit.SECONDS);
    }

    static class RecordingDatasetClient extends RemoteDatasetClient {
        final List<DatasetUpdateRequestDto> updateRequests = new ArrayList<>();
        final List<DatasetCreateRequestDto> createRequests = new ArrayList<>();

        @Override
        public CompletableFuture<DatasetDetailDto> updateAsync(DatasetUpdateRequestDto r) {
            updateRequests.add(r);
            DatasetDetailDto updated = new DatasetDetailDto(
                    r.getDatasetId(), "user-123", "alice", true, r.getDatasetId().startsWith("cpu") ? "CPU" : "GRAPH",
                    r.getTitle(), r.getDescription(), r.getVisibility(),
                    r.getVersion() + 1, 1, "now", "now",
                    r.getCanonicalData(), r.getConfigMetadata()
            );
            return CompletableFuture.completedFuture(updated);
        }

        @Override
        public CompletableFuture<DatasetDetailDto> createAsync(DatasetCreateRequestDto r) {
            createRequests.add(r);
            DatasetDetailDto created = new DatasetDetailDto(
                    "new-copy-id", "user-123", "alice", true, r.getType(),
                    r.getTitle(), r.getDescription(), r.getVisibility(),
                    1, 0, "now", "now",
                    r.getCanonicalData(), r.getConfigMetadata()
            );
            return CompletableFuture.completedFuture(created);
        }
    }

    @Test
    void testGraphDatasetAnalysisPersistenceLifecycle() throws Exception {
        RecordingDatasetClient client = new RecordingDatasetClient();
        WorkspaceDatasetCoordinator coord = new WorkspaceDatasetCoordinator("GRAPH", client);

        DatasetDetailDto initialDataset = new DatasetDetailDto(
                "graph-ds-1", "user-123", "alice", true, "GRAPH",
                "Graph Route", "Test Graph", "PRIVATE", 1, 0,
                "now", "now",
                "{\"nodes\":[\"A\",\"B\"],\"edges\":[[\"A\",\"B\",1]]}",
                Map.of("algorithm", "Dijkstra", "mode", "Undirected", "source", "A", "destination", "B")
        );

        fx(() -> {
            coord.bindDataset(initialDataset);
        });
        fx(() -> {});

        assertEquals("graph-ds-1", coord.getDatasetId());
        assertEquals(1, coord.getCurrentVersion());
        assertFalse(coord.hasUnsavedChanges(), "Initially bound dataset should not have unsaved changes");
        assertEquals(WorkspaceDatasetCoordinator.SaveStatus.SAVED, coord.getStatus());

        // User edits graph payload
        fx(coord::markDirty);
        fx(() -> {});
        assertTrue(coord.hasUnsavedChanges(), "Marking dirty must report unsaved changes");

        // User successfully solves/analyzes updated graph
        String updatedCanonical = "{\"nodes\":[\"A\",\"B\",\"C\"],\"edges\":[[\"A\",\"B\",1],[\"B\",\"C\",2]]}";
        Map<String, Object> updatedMeta = Map.of("algorithm", "A*", "mode", "Directed", "source", "A", "destination", "C");

        fx(() -> {
            coord.persistAfterAnalysisAsync(updatedCanonical, updatedMeta);
        });
        fx(() -> {});

        assertEquals(1, client.updateRequests.size(), "Remote update must have been invoked");
        DatasetUpdateRequestDto req = client.updateRequests.get(0);
        assertEquals("graph-ds-1", req.getDatasetId());
        assertEquals(1, req.getVersion(), "Sent request must use base version 1");
        assertEquals(updatedCanonical, req.getCanonicalData());
        assertEquals("A*", req.getConfigMetadata().get("algorithm"));

        // Coordinator must advance to version 2 and status SAVED
        assertEquals(2, coord.getCurrentVersion(), "Version must bump to 2");
        assertFalse(coord.hasUnsavedChanges(), "Changes are now persisted");
        assertEquals(WorkspaceDatasetCoordinator.SaveStatus.SAVED, coord.getStatus());
    }

    @Test
    void testCpuDatasetAnalysisPersistenceLifecycle() throws Exception {
        RecordingDatasetClient client = new RecordingDatasetClient();
        WorkspaceDatasetCoordinator coord = new WorkspaceDatasetCoordinator("CPU", client);

        DatasetDetailDto initialDataset = new DatasetDetailDto(
                "cpu-ds-1", "user-123", "alice", true, "CPU",
                "Scheduling Batch", "Test CPU", "PRIVATE", 1, 0,
                "now", "now",
                "[{\"name\":\"P1\",\"arrival\":0,\"burst\":4}]",
                Map.of("algorithm", "FCFS")
        );

        fx(() -> {
            coord.bindDataset(initialDataset);
        });
        fx(() -> {});

        assertEquals(1, coord.getCurrentVersion());
        assertFalse(coord.hasUnsavedChanges());

        // User changes algorithm to MLFQ and tunes parameters
        fx(coord::markDirty);
        assertTrue(coord.hasUnsavedChanges());

        String updatedCanonical = "[{\"name\":\"P1\",\"arrival\":0,\"burst\":8},{\"name\":\"P2\",\"arrival\":2,\"burst\":4}]";
        Map<String, Object> updatedMeta = new LinkedHashMap<>();
        updatedMeta.put("algorithm", "MLFQ");
        updatedMeta.put("quantum", 4);
        updatedMeta.put("mlfqQ0", 2);
        updatedMeta.put("mlfqQ1", 5);
        updatedMeta.put("mlfqQ2", 10);
        updatedMeta.put("mlfqBoost", 20);

        fx(() -> {
            coord.persistAfterAnalysisAsync(updatedCanonical, updatedMeta);
        });
        fx(() -> {});

        assertEquals(1, client.updateRequests.size());
        DatasetUpdateRequestDto req = client.updateRequests.get(0);
        assertEquals("cpu-ds-1", req.getDatasetId());
        assertEquals(1, req.getVersion());
        assertEquals(updatedCanonical, req.getCanonicalData());
        assertEquals("MLFQ", req.getConfigMetadata().get("algorithm"));
        assertEquals(4, req.getConfigMetadata().get("quantum"));
        assertEquals(2, req.getConfigMetadata().get("mlfqQ0"));
        assertEquals(5, req.getConfigMetadata().get("mlfqQ1"));
        assertEquals(10, req.getConfigMetadata().get("mlfqQ2"));
        assertEquals(20, req.getConfigMetadata().get("mlfqBoost"));

        assertEquals(2, coord.getCurrentVersion());
        assertFalse(coord.hasUnsavedChanges());
        assertEquals(WorkspaceDatasetCoordinator.SaveStatus.SAVED, coord.getStatus());
    }

    @Test
    void testForeignAndSystemDatasetReadOnlyAndSaveAsCopy() throws Exception {
        RecordingDatasetClient client = new RecordingDatasetClient();
        WorkspaceDatasetCoordinator coord = new WorkspaceDatasetCoordinator("CPU", client);

        // Foreign dataset owned by Bob (isOwner = false)
        DatasetDetailDto foreignDataset = new DatasetDetailDto(
                "foreign-ds", "user-bob", "bob", false, "CPU",
                "Bob's Processes", "Public Benchmark", "PUBLIC", 3, 10,
                "now", "now",
                "[{\"name\":\"P1\",\"arrival\":0,\"burst\":5}]",
                Map.of("algorithm", "SJF")
        );

        fx(() -> {
            coord.bindDataset(foreignDataset);
        });
        fx(() -> {});

        assertFalse(coord.isOwnedByCurrentUser(), "Foreign dataset is not owned by current user");
        assertFalse(coord.canAutoPersist(), "Foreign dataset cannot auto-persist");
        assertEquals("Dữ liệu công khai (Chỉ đọc)", coord.getStatusMessage());

        // User edits and calculates
        fx(coord::markDirty);
        fx(() -> {
            coord.persistAfterAnalysisAsync("[{\"name\":\"P1\",\"arrival\":0,\"burst\":10}]", Map.of("algorithm", "SJF"));
        });
        fx(() -> {});

        // No update request should have been dispatched to server!
        assertEquals(0, client.updateRequests.size(), "Foreign dataset must NOT trigger remote update");

        // User uses Save As Copy affordance
        CompletableFuture<DatasetDetailDto>[] copyFuture = new CompletableFuture[1];
        fx(() -> {
            copyFuture[0] = coord.saveAsCopyAsync(
                    "My Fork of Bob's Processes",
                    "Forked description",
                    "PRIVATE",
                    "[{\"name\":\"P1\",\"arrival\":0,\"burst\":10}]",
                    Map.of("algorithm", "SJF")
            );
        });
        fx(() -> {});

        DatasetDetailDto created = copyFuture[0].get(1, TimeUnit.SECONDS);
        assertNotNull(created);
        assertEquals("new-copy-id", created.getId());
        assertEquals(1, client.createRequests.size(), "Remote create must have been dispatched");

        // Coordinator is now bound to the new owned dataset
        assertEquals("new-copy-id", coord.getDatasetId());
        assertTrue(coord.isOwnedByCurrentUser(), "Forked dataset is owned by current user");
        assertTrue(coord.canAutoPersist(), "Forked dataset can auto-persist");
        assertEquals(WorkspaceDatasetCoordinator.SaveStatus.SAVED, coord.getStatus());
    }

    @Test
    void testSystemSeedDatasetReadOnlyProtection() throws Exception {
        RecordingDatasetClient client = new RecordingDatasetClient();
        WorkspaceDatasetCoordinator coord = new WorkspaceDatasetCoordinator("GRAPH", client);

        // System seed dataset (ownerId == null)
        DatasetDetailDto seedDataset = new DatasetDetailDto(
                "seed-graph-1", null, null, false, "GRAPH",
                "Standard 10-node Graph", "Built-in System Template", "PUBLIC", 1, 50,
                "now", "now",
                "{\"nodes\":[\"A\"],\"edges\":[]}",
                Map.of("algorithm", "Dijkstra")
        );

        fx(() -> {
            coord.bindDataset(seedDataset);
        });
        fx(() -> {});

        assertTrue(coord.isSystemSeed());
        assertFalse(coord.canAutoPersist());
        assertEquals("Dữ liệu mẫu hệ thống (Chỉ đọc)", coord.getStatusMessage());

        // Modifying and running must not send update
        fx(coord::markDirty);
        fx(() -> {
            coord.persistAfterAnalysisAsync("{\"nodes\":[\"A\",\"B\"],\"edges\":[[\"A\",\"B\",1]]}", Map.of());
        });
        fx(() -> {});

        assertEquals(0, client.updateRequests.size(), "System seed must never be updated");
    }

    @Test
    void testMultiWorkspaceDatasetIndependence() throws Exception {
        RecordingDatasetClient client = new RecordingDatasetClient();
        WorkspaceDatasetCoordinator ws1 = new WorkspaceDatasetCoordinator("GRAPH", client);
        WorkspaceDatasetCoordinator ws2 = new WorkspaceDatasetCoordinator("GRAPH", client);

        DatasetDetailDto ds1 = new DatasetDetailDto("ds-1", "user-123", "alice", true, "GRAPH", "Route 1", "", "PRIVATE", 1, 0, "now", "now", "[]", Map.of());
        DatasetDetailDto ds2 = new DatasetDetailDto("ds-2", "user-123", "alice", true, "GRAPH", "Route 2", "", "PRIVATE", 5, 0, "now", "now", "[]", Map.of());

        fx(() -> {
            ws1.bindDataset(ds1);
            ws2.bindDataset(ds2);
        });
        fx(() -> {});

        assertEquals("ds-1", ws1.getDatasetId());
        assertEquals(1, ws1.getCurrentVersion());
        assertEquals("ds-2", ws2.getDatasetId());
        assertEquals(5, ws2.getCurrentVersion());

        // Modifying ws1 does not dirty ws2
        fx(ws1::markDirty);
        assertTrue(ws1.hasUnsavedChanges());
        assertFalse(ws2.hasUnsavedChanges());

        // Persisting ws1 updates only ds-1
        fx(() -> {
            ws1.persistAfterAnalysisAsync("[new-graph-1]", Map.of());
        });
        fx(() -> {});

        assertEquals(2, ws1.getCurrentVersion());
        assertEquals(5, ws2.getCurrentVersion(), "ws2 version must remain unchanged");
        assertFalse(ws1.hasUnsavedChanges());

        // Clearing ws1 does not affect ws2
        fx(ws1::clear);
        assertFalse(ws1.hasActiveDataset());
        assertTrue(ws2.hasActiveDataset());
        assertEquals("ds-2", ws2.getDatasetId());
    }
}
