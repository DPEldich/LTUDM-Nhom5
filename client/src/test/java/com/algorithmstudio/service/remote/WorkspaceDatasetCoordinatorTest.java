package com.algorithmstudio.service.remote;

import com.algorithmstudio.protocol.dto.auth.PublicProfileDto;
import com.algorithmstudio.protocol.dto.dataset.DatasetCreateRequestDto;
import com.algorithmstudio.protocol.dto.dataset.DatasetDetailDto;
import com.algorithmstudio.protocol.dto.dataset.DatasetUpdateRequestDto;
import com.algorithmstudio.protocol.error.ErrorCode;
import com.algorithmstudio.protocol.error.ProtocolSyntaxException;
import javafx.application.Platform;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

public class WorkspaceDatasetCoordinatorTest {

    @BeforeEach void authenticate() throws Exception { fx(() -> DatasetSessionTestSupport.authenticate("u1")); }
    @AfterEach void signOut() throws Exception { fx(() -> DatasetSessionTestSupport.authenticate(null)); }

    @BeforeAll
    static void initFx() {
        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException alreadyStarted) {
            // FX platform already running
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

    static class FakeDatasetClient extends RemoteDatasetClient {
        final List<String> writes = new ArrayList<>();
        final List<DatasetUpdateRequestDto> updateRequests = new ArrayList<>();
        final List<DatasetCreateRequestDto> createRequests = new ArrayList<>();
        CompletableFuture<DatasetDetailDto> update = new CompletableFuture<>();
        CompletableFuture<DatasetDetailDto> create = new CompletableFuture<>();
        boolean autoAcknowledge;
        boolean throwSynchronously;

        @Override
        public CompletableFuture<DatasetDetailDto> updateAsync(DatasetUpdateRequestDto r) {
            if (throwSynchronously) throw new IllegalStateException("Adapter unavailable");
            writes.add(r.getCanonicalData());
            updateRequests.add(r);
            if (autoAcknowledge) return CompletableFuture.completedFuture(new DatasetDetailDto("d1", "u1", "owner", true,
                    "CPU", r.getTitle(), r.getDescription(), r.getVisibility(), r.getVersion() + 1, 0,
                    "now", "now", r.getCanonicalData(), r.getConfigMetadata()));
            return update;
        }

        @Override
        public CompletableFuture<DatasetDetailDto> createAsync(DatasetCreateRequestDto r) {
            if (throwSynchronously) throw new IllegalStateException("Adapter unavailable");
            createRequests.add(r);
            return create;
        }
    }

    static DatasetDetailDto data(int version) {
        return new DatasetDetailDto(
                "d1", "u1", "owner", true, "CPU",
                "title", "desc", "PRIVATE", version, 0,
                "now", "now", "[]", Map.of("algorithm", "FCFS")
        );
    }

    @Test
    void testCopyFutureNotCancelledOnSuccess() throws Exception {
        FakeDatasetClient client = new FakeDatasetClient();
        WorkspaceDatasetCoordinator coord = new WorkspaceDatasetCoordinator("CPU", client);
        final CompletableFuture<DatasetDetailDto>[] copy = new CompletableFuture[1];

        fx(() -> {
            coord.bindDataset(data(1));
            copy[0] = coord.saveAsCopyAsync("copy", "", "PRIVATE", "[]", Map.of());
            client.create.complete(new DatasetDetailDto(
                    "d2", "u1", "owner", true, "CPU",
                    "copy", "", "PRIVATE", 1, 0,
                    "now", "now", "[]", Map.of()
            ));
        });
        fx(() -> {});

        assertFalse(copy[0].isCancelled(), "COPY_FUTURE_CANCELLED must be false");
        assertTrue(copy[0].isDone(), "Copy future must be done");
        DatasetDetailDto created = copy[0].get(1, TimeUnit.SECONDS);
        assertEquals("d2", created.getId());
        assertEquals("d2", coord.getDatasetId());
        assertEquals(WorkspaceDatasetCoordinator.SaveStatus.SAVED, coord.getStatus());
    }

    @Test
    void testNewerUnanalyzedEditRemainsDirtyOnRetrySuccess() throws Exception {
        FakeDatasetClient retryClient = new FakeDatasetClient();
        WorkspaceDatasetCoordinator retry = new WorkspaceDatasetCoordinator("CPU", retryClient);

        fx(() -> {
            retry.bindDataset(data(1));
            retry.markDirty();
            retry.persistAfterAnalysisAsync("[1]", Map.of());
            retryClient.update.completeExceptionally(new RuntimeException("network lost"));
        });
        fx(() -> {});

        fx(() -> {
            retry.markDirty(); // New unanalyzed edit after failed save
            retryClient.update = new CompletableFuture<>();
            retry.retrySaveAsync(); // Retrying the old save request for [1]
            retryClient.update.complete(data(2));
        });
        fx(() -> {});

        assertTrue(retry.hasUnsavedChanges(), "NEWER_UNANALYZED_EDIT_REMAINS_DIRTY must be true");
        assertEquals(WorkspaceDatasetCoordinator.SaveStatus.IDLE, retry.getStatus());
    }

    @Test
    void testAnalysisWriteOrderDropsObsoleteQueuedSnapshot() throws Exception {
        FakeDatasetClient queueClient = new FakeDatasetClient();
        WorkspaceDatasetCoordinator queue = new WorkspaceDatasetCoordinator("CPU", queueClient);

        fx(() -> {
            queue.bindDataset(data(1));
            queue.markDirty();
            queue.persistAfterAnalysisAsync("A", Map.of());
            queue.markDirty();
            queue.persistAfterAnalysisAsync("B", Map.of());
            queueClient.update.completeExceptionally(new RuntimeException("lost"));
        });
        fx(() -> {});

        fx(() -> {
            queue.markDirty();
            queueClient.autoAcknowledge = true;
            queue.persistAfterAnalysisAsync("C", Map.of());
        });
        fx(() -> {});

        assertEquals(List.of("A", "A", "C"), queueClient.writes, "Resolve uncertain A before saving C; obsolete B must never overwrite C");
        assertEquals(queueClient.updateRequests.get(0).getIdempotencyKey(), queueClient.updateRequests.get(1).getIdempotencyKey());
        assertEquals(2, queueClient.updateRequests.get(2).getVersion());
        assertEquals(3, queue.getCurrentVersion());
    }

    @Test
    void testSaveAsCopyPreservesEditsMadeWhileInFlight() throws Exception {
        FakeDatasetClient client = new FakeDatasetClient();
        WorkspaceDatasetCoordinator coord = new WorkspaceDatasetCoordinator("CPU", client);

        fx(() -> {
            coord.bindDataset(data(1));
            coord.saveAsCopyAsync("copy", "", "PRIVATE", "[]", Map.of());
            coord.markDirty(); // user edits while copy is in flight
            client.create.complete(new DatasetDetailDto(
                    "d2", "u1", "owner", true, "CPU",
                    "copy", "", "PRIVATE", 1, 0,
                    "now", "now", "[]", Map.of()
            ));
        });
        fx(() -> {});

        assertTrue(coord.hasUnsavedChanges(), "Edits made during in-flight copy must keep workspace dirty");
        assertEquals("d2", coord.getDatasetId());
    }

    @Test
    void testSaveAsCopyReusesKeyOnlyForIdenticalPayload() throws Exception {
        FakeDatasetClient client = new FakeDatasetClient();
        WorkspaceDatasetCoordinator coord = new WorkspaceDatasetCoordinator("CPU", client);

        fx(() -> {
            coord.bindDataset(data(1));
            coord.saveAsCopyAsync("title1", "desc1", "PRIVATE", "[1]", Map.of("a", 1));
            client.create.completeExceptionally(new RuntimeException("fail"));
        });
        fx(() -> {});

        // Now retry/save with DIFFERENT canonical data:
        fx(() -> {
            client.create = new CompletableFuture<>();
            coord.saveAsCopyAsync("title1", "desc1", "PRIVATE", "[2]", Map.of("a", 1));
        });
        fx(() -> {});

        assertEquals(2, client.createRequests.size());
        assertNotEquals(
                client.createRequests.get(0).getIdempotencyKey(),
                client.createRequests.get(1).getIdempotencyKey(),
                "Different data payload must generate fresh idempotency key"
        );
    }

    @Test
    void testRetryPreservesOriginalIdempotencyKey() throws Exception {
        FakeDatasetClient client = new FakeDatasetClient();
        WorkspaceDatasetCoordinator coord = new WorkspaceDatasetCoordinator("CPU", client);

        fx(() -> {
            coord.bindDataset(data(1));
            coord.markDirty();
            coord.persistAfterAnalysisAsync("[data]", Map.of());
            client.update.completeExceptionally(new RuntimeException("disconnect"));
        });
        fx(() -> {});

        fx(() -> {
            client.update = new CompletableFuture<>();
            coord.retrySaveAsync();
        });
        fx(() -> {});

        assertEquals(2, client.updateRequests.size());
        assertEquals(
                client.updateRequests.get(0).getIdempotencyKey(),
                client.updateRequests.get(1).getIdempotencyKey(),
                "Retrying a failed save must reuse identical idempotency key"
        );
    }

    @Test
    void testSaveAsCopyPreventsDuplicateConcurrentCopies() throws Exception {
        FakeDatasetClient client = new FakeDatasetClient();
        WorkspaceDatasetCoordinator coord = new WorkspaceDatasetCoordinator("CPU", client);

        final CompletableFuture<DatasetDetailDto>[] futures = new CompletableFuture[2];
        fx(() -> {
            coord.bindDataset(data(1));
            futures[0] = coord.saveAsCopyAsync("copy", "", "PRIVATE", "[]", Map.of());
            futures[1] = coord.saveAsCopyAsync("copy", "", "PRIVATE", "[]", Map.of());
        });
        fx(() -> {});

        assertSame(futures[0], futures[1], "Second concurrent copy call must return existing in-flight future");
        assertEquals(1, client.createRequests.size(), "Only one network request must be dispatched");
    }

    @Test
    void testNullResponseFailsGracefully() throws Exception {
        FakeDatasetClient client = new FakeDatasetClient();
        WorkspaceDatasetCoordinator coord = new WorkspaceDatasetCoordinator("CPU", client);

        final CompletableFuture<DatasetDetailDto>[] updateFuture = new CompletableFuture[1];
        fx(() -> {
            coord.bindDataset(data(1));
            coord.markDirty();
            updateFuture[0] = coord.persistAfterAnalysisAsync("[data]", Map.of());
            client.update.complete(null); // Server returned null payload
        });
        fx(() -> {});

        assertTrue(updateFuture[0].isCompletedExceptionally(), "Null response must complete exceptionally");
        assertEquals(WorkspaceDatasetCoordinator.SaveStatus.FAILED, coord.getStatus(), "Status must be FAILED, not SAVED");
    }

    @Test
    void testAnalysisRevisionCapturedAtStart() throws Exception {
        FakeDatasetClient client = new FakeDatasetClient();
        WorkspaceDatasetCoordinator coord = new WorkspaceDatasetCoordinator("CPU", client);

        fx(() -> {
            coord.bindDataset(data(1));
            long tokenAtStart = coord.captureRevision();
            // User edits parameter/graph while calculation is running
            coord.markDirty();
            // Calculation finishes, persisting with token captured at start
            coord.persistAfterAnalysisAsync("[old]", Map.of(), tokenAtStart);
            client.update.complete(data(2));
        });
        fx(() -> {});

        assertTrue(coord.hasUnsavedChanges(), "Workspace must remain dirty because of edits occurred during calculation");
        assertEquals(WorkspaceDatasetCoordinator.SaveStatus.IDLE, coord.getStatus());
    }

    @Test void lostSessionRetainsExactRequestAndRejectsOtherAccount() throws Exception {
        FakeDatasetClient client = new FakeDatasetClient();
        WorkspaceDatasetCoordinator coord = new WorkspaceDatasetCoordinator("CPU", client);
        fx(() -> {
            coord.bindDataset(data(1));
            coord.markDirty();
            coord.persistAfterAnalysisAsync("draft", Map.of("algorithm", "RR", "quantum", 5));
            DatasetSessionTestSupport.authenticate(null);
            coord.onUserChanged(null);
        });
        assertTrue(coord.hasActiveDataset());
        assertTrue(coord.hasUnsavedChanges());
        assertFalse(coord.isSaving());
        assertEquals(WorkspaceDatasetCoordinator.SaveStatus.FAILED, coord.getStatus());
        fx(() -> {
            assertTrue(coord.retrySaveAsync().isCompletedExceptionally());
            DatasetSessionTestSupport.authenticate("other-user");
            coord.onUserChanged("other-user");
            assertTrue(coord.retrySaveAsync().isCompletedExceptionally());
            assertTrue(coord.saveAsCopyAsync("Copy", "", "PRIVATE", "draft", Map.of()).isCompletedExceptionally());
        });
        assertEquals(1, client.updateRequests.size(), "Unauthenticated/different account must never dispatch old mutation");
        fx(() -> {
            DatasetSessionTestSupport.authenticate("u1");
            coord.onUserChanged("u1");
            client.update = new CompletableFuture<>();
            coord.retrySaveAsync();
            client.update.complete(data(2));
        });
        assertEquals(client.updateRequests.get(0), client.updateRequests.get(1), "Retry must retain the entire request including key/version");
        assertEquals(2, coord.getCurrentVersion());
        assertFalse(coord.hasUnsavedChanges());
    }

    @Test void lateResponseCannotFinishNewRetryOrTouchReplacedDataset() throws Exception {
        FakeDatasetClient client = new FakeDatasetClient();
        WorkspaceDatasetCoordinator coord = new WorkspaceDatasetCoordinator("CPU", client);
        CompletableFuture<DatasetDetailDto> oldResponse = client.update;
        fx(() -> {
            coord.bindDataset(data(1));
            coord.markDirty();
            coord.persistAfterAnalysisAsync("draft", Map.of());
            DatasetSessionTestSupport.authenticate(null);
            coord.onUserChanged(null);
            DatasetSessionTestSupport.authenticate("u1");
            coord.onUserChanged("u1");
            client.update = new CompletableFuture<>();
            coord.retrySaveAsync();
            oldResponse.complete(data(99));
            assertEquals(1, coord.getCurrentVersion());
            assertTrue(coord.isSaving());
            coord.bindDataset(data(7));
            client.update.complete(data(2));
            assertEquals(7, coord.getCurrentVersion());
        });
    }

    @Test void synchronousAdapterFailuresAndNullFuturesDoNotLeaveSaving() throws Exception {
        for (boolean copy : List.of(false, true)) {
            FakeDatasetClient client = new FakeDatasetClient();
            WorkspaceDatasetCoordinator coord = new WorkspaceDatasetCoordinator("CPU", client);
            fx(() -> {
                coord.bindDataset(data(1));
                client.throwSynchronously = true;
                CompletableFuture<DatasetDetailDto> failed = copy
                        ? coord.saveAsCopyAsync("Copy", "", "PRIVATE", "[]", Map.of())
                        : coord.persistAfterAnalysisAsync("[]", Map.of());
                assertTrue(failed.isCompletedExceptionally());
                assertFalse(coord.isSaving());
                assertEquals(WorkspaceDatasetCoordinator.SaveStatus.FAILED, coord.getStatus());
                client.throwSynchronously = false;
                client.create = null;
                client.update = null;
                assertTrue(coord.retrySaveAsync().isCompletedExceptionally());
                assertFalse(coord.isSaving());
            });
        }
    }

    @Test void failedCopyCanBeRetriedAfterReauthenticationWithoutNewKey() throws Exception {
        FakeDatasetClient client = new FakeDatasetClient();
        WorkspaceDatasetCoordinator coord = new WorkspaceDatasetCoordinator("CPU", client);
        fx(() -> {
            coord.bindDataset(data(1));
            coord.saveAsCopyAsync("Copy", "Keep", "PRIVATE", "[]", Map.of("algorithm", "FCFS"));
            DatasetSessionTestSupport.authenticate(null);
            coord.onUserChanged(null);
            client.create.completeExceptionally(new RuntimeException("connection lost"));
            DatasetSessionTestSupport.authenticate("u1");
            coord.onUserChanged("u1");
            client.create = new CompletableFuture<>();
            coord.retrySaveAsync();
            client.create.complete(new DatasetDetailDto("copy-id", "u1", "owner", true, "CPU",
                    "Copy", "Keep", "PRIVATE", 1, 0, "now", "now", "[]", Map.of("algorithm", "FCFS")));
        });
        assertEquals(client.createRequests.get(0).getIdempotencyKey(), client.createRequests.get(1).getIdempotencyKey());
        assertEquals("copy-id", coord.getDatasetId());
        assertFalse(coord.hasUnsavedChanges());
    }

    @Test void conflictDoesNotOverwriteOrResubmitAcrossLoginChanges() throws Exception {
        FakeDatasetClient client = new FakeDatasetClient();
        WorkspaceDatasetCoordinator coord = new WorkspaceDatasetCoordinator("CPU", client);
        fx(() -> {
            coord.bindDataset(data(1));
            coord.markDirty();
            coord.persistAfterAnalysisAsync("draft", Map.of());
            client.update.completeExceptionally(new ProtocolSyntaxException(ErrorCode.CONFLICT, "Version changed"));
            DatasetSessionTestSupport.authenticate(null);
            coord.onUserChanged(null);
            DatasetSessionTestSupport.authenticate("u1");
            coord.onUserChanged("u1");
            assertTrue(coord.retrySaveAsync().isCompletedExceptionally());
            assertTrue(coord.persistAfterAnalysisAsync("new", Map.of()).isCompletedExceptionally());
        });
        assertEquals(WorkspaceDatasetCoordinator.SaveStatus.CONFLICT, coord.getStatus());
        assertTrue(coord.hasUnsavedChanges());
        assertEquals(1, client.updateRequests.size());
    }

    @Test void accountChangeBetweenSaveCheckAndDispatchCannotSendEitherMutation() throws Exception {
        for (boolean copy : List.of(false, true)) {
            fx(() -> DatasetSessionTestSupport.authenticate("u1"));
            FakeDatasetClient client = new FakeDatasetClient();
            WorkspaceDatasetCoordinator coord = new WorkspaceDatasetCoordinator("CPU", client);
            fx(() -> {
                coord.bindDataset(data(1));
                coord.addStatusListener(state -> {
                    if (state.getStatus() == WorkspaceDatasetCoordinator.SaveStatus.SAVING) {
                        DatasetSessionTestSupport.authenticate("other-user");
                    }
                });
                CompletableFuture<DatasetDetailDto> result = copy
                        ? coord.saveAsCopyAsync("Copy", "", "PRIVATE", "[]", Map.of())
                        : coord.persistAfterAnalysisAsync("[]", Map.of());
                assertTrue(result.isCompletedExceptionally());
                assertFalse(coord.isSaving());
                assertTrue(coord.hasActiveDataset());
            });
            assertTrue(client.updateRequests.isEmpty());
            assertTrue(client.createRequests.isEmpty());
        }
    }
}
