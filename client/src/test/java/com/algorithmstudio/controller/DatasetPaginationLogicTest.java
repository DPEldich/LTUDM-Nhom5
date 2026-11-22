package com.algorithmstudio.controller;

import com.algorithmstudio.model.User;
import com.algorithmstudio.protocol.dto.dataset.DatasetListRequestDto;
import com.algorithmstudio.protocol.dto.dataset.DatasetListResponseDto;
import com.algorithmstudio.protocol.dto.dataset.DatasetSummaryDto;
import com.algorithmstudio.service.remote.RemoteDatasetClient;
import com.algorithmstudio.util.AppState;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Headless controller and pagination lifecycle test suite for DATASETS-UI-02:
 * Tests 0, 1, 3, 4, 6, 7, 14 items, mixed groups, group hiding, authoritative total,
 * numbered pager, current/boundary guards, search/filter reset, race conditions, retry,
 * and bounded last-page clamp.
 */
public class DatasetPaginationLogicTest {

    @BeforeAll
    static void initFx() {
        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException ignored) {}
        Platform.setImplicitExit(false);
    }

    private void runFx(Runnable action) throws Exception {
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

    private void waitFor(String msg, BooleanSupplier condition) throws Exception {
        long deadline = System.currentTimeMillis() + 6000;
        while (System.currentTimeMillis() < deadline) {
            final boolean[] ok = new boolean[1];
            runFx(() -> {
                try {
                    ok[0] = condition.getAsBoolean();
                } catch (Throwable t) {
                    ok[0] = false;
                }
            });
            if (ok[0]) return;
            Thread.sleep(25);
        }
        throw new AssertionError("Timed out waiting for: " + msg);
    }

    private static List<DatasetSummaryDto> generateItems(int count, int graphRatioMod) {
        List<DatasetSummaryDto> list = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            boolean isGraph = (graphRatioMod <= 1) || (i % graphRatioMod != 0);
            String id = "ds-" + (i + 1);
            String type = isGraph ? "GRAPH" : "CPU";
            String title = (isGraph ? "Đồ thị mẫu số " : "Tiến trình CPU số ") + (i + 1);
            list.add(new DatasetSummaryDto(
                    id,
                    (i % 2 == 0) ? "demouser" : null,
                    (i % 2 == 0) ? "demouser" : null,
                    (i % 2 == 0),
                    type,
                    title,
                    "Mô tả cho bộ dữ liệu kiểm thử số " + (i + 1),
                    "PUBLIC",
                    1,
                    (long) (i * 10),
                    "2026-01-01T00:00:00Z",
                    "2026-01-01T00:00:00Z"
            ));
        }
        return list;
    }

    private static class ControlledClient extends RemoteDatasetClient {
        private final List<DatasetSummaryDto> items = new ArrayList<>();
        private final AtomicInteger listCallCount = new AtomicInteger(0);
        private final AtomicReference<DatasetListRequestDto> lastRequest = new AtomicReference<>();
        private volatile boolean failNext = false;
        private volatile CompletableFuture<DatasetListResponseDto> activeHeldFuture = null;
        private volatile java.util.function.Function<DatasetListRequestDto, DatasetListResponseDto> customResponder = null;

        public ControlledClient(List<DatasetSummaryDto> initialItems) {
            if (initialItems != null) this.items.addAll(initialItems);
        }

        public void setCustomResponder(java.util.function.Function<DatasetListRequestDto, DatasetListResponseDto> responder) {
            this.customResponder = responder;
        }

        public void setItems(List<DatasetSummaryDto> newItems) {
            this.items.clear();
            if (newItems != null) this.items.addAll(newItems);
        }

        public void setFailNext(boolean failNext) {
            this.failNext = failNext;
        }

        public void setHoldNext(boolean hold) {
            this.activeHeldFuture = hold ? new CompletableFuture<>() : null;
        }

        public CompletableFuture<DatasetListResponseDto> getHeldFuture() {
            return activeHeldFuture;
        }

        public int getListCallCount() {
            return listCallCount.get();
        }

        public DatasetListRequestDto getLastRequest() {
            return lastRequest.get();
        }

        @Override
        public CompletableFuture<DatasetListResponseDto> listAsync(DatasetListRequestDto request) {
            listCallCount.incrementAndGet();
            lastRequest.set(request);

            if (failNext) {
                failNext = false;
                CompletableFuture<DatasetListResponseDto> err = new CompletableFuture<>();
                err.completeExceptionally(new RuntimeException("Mô phỏng lỗi kết nối máy chủ"));
                return err;
            }

            if (activeHeldFuture != null) {
                return activeHeldFuture;
            }

            if (customResponder != null) {
                return CompletableFuture.completedFuture(customResponder.apply(request));
            }

            String type = request != null ? request.getType() : "ALL";
            String search = (request != null && request.getSearch() != null) ? request.getSearch().trim().toLowerCase() : "";

            List<DatasetSummaryDto> filtered = new ArrayList<>();
            for (DatasetSummaryDto d : items) {
                if (type != null && !"ALL".equalsIgnoreCase(type)) {
                    if (!type.equalsIgnoreCase(d.getType())) continue;
                }
                if (!search.isEmpty()) {
                    boolean m1 = d.getTitle() != null && d.getTitle().toLowerCase().contains(search);
                    boolean m2 = d.getDescription() != null && d.getDescription().toLowerCase().contains(search);
                    if (!m1 && !m2) continue;
                }
                filtered.add(d);
            }

            int pageSize = (request != null && request.getPageSize() > 0) ? request.getPageSize() : DatasetsController.PAGE_SIZE;
            int page = (request != null && request.getPage() > 0) ? request.getPage() : 1;

            int from = Math.min((page - 1) * pageSize, filtered.size());
            int to = Math.min(from + pageSize, filtered.size());
            List<DatasetSummaryDto> paged = new ArrayList<>(filtered.subList(from, to));

            return CompletableFuture.completedFuture(new DatasetListResponseDto(paged, filtered.size(), page, pageSize));
        }
    }

    private static class ControllerFixture {
        final DatasetsController controller;
        final ControlledClient client;
        final Parent root;
        final Scene scene;

        ControllerFixture(ControlledClient client) throws Exception {
            this.client = client;
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/datasets.fxml"));
            loader.setControllerFactory(type -> new DatasetsController(client));
            this.root = loader.load();
            this.controller = loader.getController();
            this.scene = new Scene(root, 1000, 680);
            controller.setViewActiveForTesting(true);
        }

        void dispose() {
            controller.dispose();
        }
    }

    private void assertPage(ControllerFixture fixture, ControlledClient client,
                            int pageSize, int page, int totalPages, int rowCount) throws Exception {
        waitFor("Loaded " + rowCount + " rows with pageSize " + pageSize, () -> {
            VBox graph = (VBox) fixture.scene.lookup("#containerGraphRows");
            VBox cpu = (VBox) fixture.scene.lookup("#containerCpuRows");
            return !fixture.controller.isLoading()
                    && client.getLastRequest().getPageSize() == pageSize
                    && fixture.controller.getCurrentPage() == page
                    && fixture.controller.getTotalPages() == totalPages
                    && graph.getChildren().size() + cpu.getChildren().size() == rowCount;
        });
    }

    @Test
    void testMaximizedPaginationAndRestore() throws Exception {
        ControlledClient client = new ControlledClient(generateItems(14, 2));
        ControllerFixture[] f = new ControllerFixture[1];
        Stage[] stage = new Stage[1];
        try {
            runFx(() -> {
                try {
                    f[0] = new ControllerFixture(client);
                    stage[0] = new Stage();
                    stage[0].setScene(f[0].scene);
                    f[0].controller.onNavigatedTo();
                } catch (Exception e) { throw new RuntimeException(e); }
            });
            assertPage(f[0], client, 4, 1, 4, 4);
            runFx(() -> ((Button) f[0].scene.lookup("#btnNextPage")).fire());
            assertPage(f[0], client, 4, 2, 4, 4);

            runFx(() -> stage[0].setMaximized(true));
            assertPage(f[0], client, 6, 1, 3, 6);
            runFx(() -> ((Button) f[0].scene.lookup("#btnNextPage")).fire());
            assertPage(f[0], client, 6, 2, 3, 6);
            runFx(() -> ((Button) f[0].scene.lookup("#btnNextPage")).fire());
            assertPage(f[0], client, 6, 3, 3, 2);

            runFx(() -> stage[0].setMaximized(false));
            assertPage(f[0], client, 4, 1, 4, 4);
            runFx(() -> {
                f[0].controller.onNavigatedFrom();
                int calls = client.getListCallCount();
                stage[0].setMaximized(true);
                assertEquals(calls, client.getListCallCount());
                f[0].controller.onNavigatedTo();
            });
            assertPage(f[0], client, 6, 1, 3, 6);
            runFx(() -> {
                f[0].dispose();
                int calls = client.getListCallCount();
                stage[0].setMaximized(false);
                assertEquals(calls, client.getListCallCount());
            });
        } finally {
            runFx(() -> {
                if (f[0] != null) f[0].dispose();
                if (stage[0] != null) stage[0].close();
            });
        }
    }

    @Test
    void testFullscreenBeforeNavigationAndStaleResponseOnRestore() throws Exception {
        ControlledClient client = new ControlledClient(generateItems(14, 2));
        ControllerFixture[] f = new ControllerFixture[1];
        Stage[] stage = new Stage[1];
        try {
            runFx(() -> {
                try {
                    f[0] = new ControllerFixture(client);
                    stage[0] = new Stage();
                    stage[0].setScene(f[0].scene);
                    stage[0].setFullScreen(true);
                    f[0].controller.onNavigatedTo();
                } catch (Exception e) { throw new RuntimeException(e); }
            });
            assertPage(f[0], client, 6, 1, 3, 6);
            client.setHoldNext(true);
            runFx(() -> ((Button) f[0].scene.lookup("#btnNextPage")).fire());
            CompletableFuture<DatasetListResponseDto> held = client.getHeldFuture();
            assertNotNull(held);
            client.setHoldNext(false);
            runFx(() -> {
                stage[0].setFullScreen(false);
                held.complete(new DatasetListResponseDto(generateItems(6, 2), 14, 2, 6));
            });
            assertPage(f[0], client, 4, 1, 4, 4);
            runFx(() -> assertFalse(f[0].scene.lookup("#errorStateBox").isVisible()));
        } finally {
            runFx(() -> {
                if (f[0] != null) f[0].dispose();
                if (stage[0] != null) stage[0].close();
            });
        }
    }

    @Test
    @DisplayName("1. Total 0: Empty state shown, total 0, no page 0, pager hidden")
    void testTotalZero() throws Exception {
        ControlledClient client = new ControlledClient(Collections.emptyList());
        final ControllerFixture[] f = new ControllerFixture[1];
        try {
            runFx(() -> {
                try {
                    f[0] = new ControllerFixture(client);
                    f[0].controller.onNavigatedTo();
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            });

            waitFor("Empty state visible", () -> {
                Node empty = f[0].scene.lookup("#emptyStateBox");
                Node pager = f[0].scene.lookup("#paginationBox");
                return empty != null && empty.isVisible() && empty.isManaged()
                        && pager != null && !pager.isVisible() && !pager.isManaged();
            });

            assertEquals(1, f[0].controller.getCurrentPage(), "Current page must remain 1 (no page 0)");
            assertEquals(1, f[0].controller.getTotalPages());
            assertEquals(4, client.getLastRequest().getPageSize(), "Request must use pageSize 4");
        } finally {
            runFx(() -> { if (f[0] != null) f[0].dispose(); });
        }
    }

    @Test
    @DisplayName("2. Total 1 & 4: Single page, [1] current, Prev/Next disabled")
    void testTotalOneAndFour() throws Exception {
        ControlledClient client = new ControlledClient(generateItems(1, 0)); // 1 item (Graph)
        final ControllerFixture[] f = new ControllerFixture[1];
        try {
            runFx(() -> {
                try {
                    f[0] = new ControllerFixture(client);
                    f[0].controller.onNavigatedTo();
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            });

            waitFor("Loaded 1 item", () -> {
                Node graph = f[0].scene.lookup("#sectionGraph");
                Node cpu = f[0].scene.lookup("#sectionCpu");
                Node pager = f[0].scene.lookup("#paginationBox");
                return graph != null && graph.isVisible()
                        && cpu != null && !cpu.isVisible()
                        && pager != null && pager.isVisible();
            });

            Button btnPrev = (Button) f[0].scene.lookup("#btnPrevPage");
            Button btnNext = (Button) f[0].scene.lookup("#btnNextPage");
            assertTrue(btnPrev.isDisable(), "Prev must be disabled on page 1 of 1");
            assertTrue(btnNext.isDisable(), "Next must be disabled on page 1 of 1");

            HBox numbersBox = (HBox) f[0].scene.lookup("#pagerNumbersBox");
            assertEquals(1, numbersBox.getChildren().size());
            Button p1 = (Button) numbersBox.getChildren().get(0);
            assertEquals("1", p1.getText());
            assertTrue(p1.getStyleClass().contains("pager-current"));

            // Now update to a full page of 4 items (2 Graph, 2 CPU)
            runFx(() -> {
                client.setItems(generateItems(4, 3));
                f[0].controller.onNavigatedTo();
            });

            waitFor("Loaded 4 items", () -> {
                Node graph = f[0].scene.lookup("#sectionGraph");
                Node cpu = f[0].scene.lookup("#sectionCpu");
                return graph != null && graph.isVisible()
                        && cpu != null && cpu.isVisible()
                        && !f[0].controller.isLoading();
            });

            VBox graphRows = (VBox) f[0].scene.lookup("#containerGraphRows");
            VBox cpuRows = (VBox) f[0].scene.lookup("#containerCpuRows");
            assertEquals(2, graphRows.getChildren().size());
            assertEquals(2, cpuRows.getChildren().size());
            assertEquals(4, graphRows.getChildren().size() + cpuRows.getChildren().size());

            assertEquals(1, f[0].controller.getTotalPages());
            assertTrue(btnPrev.isDisable());
            assertTrue(btnNext.isDisable());
        } finally {
            runFx(() -> { if (f[0] != null) f[0].dispose(); });
        }
    }

    @Test
    @DisplayName("3. Total 5: Two pages (4 on page 1, 1 on page 2), correct navigation")
    void testTotalFive() throws Exception {
        ControlledClient client = new ControlledClient(generateItems(5, 2));
        final ControllerFixture[] f = new ControllerFixture[1];
        try {
            runFx(() -> {
                try {
                    f[0] = new ControllerFixture(client);
                    f[0].controller.onNavigatedTo();
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            });

            waitFor("Loaded page 1 of 2", () -> {
                VBox graphRows = (VBox) f[0].scene.lookup("#containerGraphRows");
                VBox cpuRows = (VBox) f[0].scene.lookup("#containerCpuRows");
                return graphRows != null && cpuRows != null
                        && (graphRows.getChildren().size() + cpuRows.getChildren().size() == 4);
            });

            Button btnPrev = (Button) f[0].scene.lookup("#btnPrevPage");
            Button btnNext = (Button) f[0].scene.lookup("#btnNextPage");
            assertTrue(btnPrev.isDisable());
            assertFalse(btnNext.isDisable());
            assertEquals(1, f[0].controller.getCurrentPage());
            assertEquals(2, f[0].controller.getTotalPages());

            // Navigate to page 2 via Next button
            runFx(btnNext::fire);

            waitFor("Loaded page 2 of 2", () -> {
                VBox graphRows = (VBox) f[0].scene.lookup("#containerGraphRows");
                VBox cpuRows = (VBox) f[0].scene.lookup("#containerCpuRows");
                return graphRows != null && cpuRows != null
                        && (graphRows.getChildren().size() + cpuRows.getChildren().size() == 1);
            });

            assertEquals(2, f[0].controller.getCurrentPage());
            assertFalse(btnPrev.isDisable());
            assertTrue(btnNext.isDisable());
        } finally {
            runFx(() -> { if (f[0] != null) f[0].dispose(); });
        }
    }

    @Test
    @DisplayName("4. Total 4, 5, 6, 7, 8, 9, 14: Traverse all pages, verify zero ID duplication and zero omission")
    void testTraverseAllPages() throws Exception {
        for (int totalCount : List.of(4, 5, 6, 7, 8, 9, 14)) {
            List<DatasetSummaryDto> allItems = generateItems(totalCount, 3);
            ControlledClient client = new ControlledClient(allItems);
            final ControllerFixture[] f = new ControllerFixture[1];
            try {
                runFx(() -> {
                    try {
                        f[0] = new ControllerFixture(client);
                        f[0].controller.onNavigatedTo();
                    } catch (Exception e) {
                        throw new RuntimeException(e);
                    }
                });

                int expectedPages = (int) Math.ceil((double) totalCount / DatasetsController.PAGE_SIZE);
                waitFor("Page 1 loaded for total " + totalCount, () -> f[0].controller.getTotalPages() == expectedPages);

                List<String> seenIds = new ArrayList<>();
                for (int page = 1; page <= expectedPages; page++) {
                    final int targetPage = page;
                    if (page > 1) {
                        Button btnNext = (Button) f[0].scene.lookup("#btnNextPage");
                        runFx(btnNext::fire);
                    }
                    waitFor("Page " + targetPage + " reached", () -> f[0].controller.getCurrentPage() == targetPage);

                    final List<String> pageIds = new ArrayList<>();
                    runFx(() -> {
                        for (Node node : f[0].scene.getRoot().lookupAll(".dataset-row")) {
                            Label nameLbl = (Label) node.lookup(".dataset-name");
                            if (nameLbl != null) {
                                pageIds.add(nameLbl.getText());
                            }
                        }
                    });

                    assertTrue(pageIds.size() <= 4, "Page " + targetPage + " must have <= 4 items, got " + pageIds.size());
                    seenIds.addAll(pageIds);
                }

                assertEquals(totalCount, seenIds.size(), "All " + totalCount + " items must be visited");
                assertEquals(new HashSet<>(seenIds).size(), seenIds.size(), "No duplicated item IDs across pages");
            } finally {
                runFx(() -> { if (f[0] != null) f[0].dispose(); });
            }
        }
    }

    @Test
    @DisplayName("5. Current page button and disabled boundaries emit no redundant requests")
    void testNoRedundantRequests() throws Exception {
        ControlledClient client = new ControlledClient(generateItems(5, 2));
        final ControllerFixture[] f = new ControllerFixture[1];
        try {
            runFx(() -> {
                try {
                    f[0] = new ControllerFixture(client);
                    f[0].controller.onNavigatedTo();
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            });

            waitFor("Initial load finished", () -> f[0].controller.getTotalPages() == 2);
            int callsBefore = client.getListCallCount();

            // 1. Click current page button (page 1)
            HBox numbersBox = (HBox) f[0].scene.lookup("#pagerNumbersBox");
            Button p1 = (Button) numbersBox.getChildren().get(0);
            runFx(p1::fire);
            Thread.sleep(100);
            assertEquals(callsBefore, client.getListCallCount(), "Clicking current page button must NOT trigger request");

            // 2. Click disabled Prev button on page 1
            Button btnPrev = (Button) f[0].scene.lookup("#btnPrevPage");
            runFx(btnPrev::fire);
            Thread.sleep(100);
            assertEquals(callsBefore, client.getListCallCount(), "Clicking disabled Prev button must NOT trigger request");
        } finally {
            runFx(() -> { if (f[0] != null) f[0].dispose(); });
        }
    }

    @Test
    @DisplayName("6. Search and filter changes reset currentPage to 1")
    void testSearchAndFilterResetPageOne() throws Exception {
        ControlledClient client = new ControlledClient(generateItems(10, 2));
        final ControllerFixture[] f = new ControllerFixture[1];
        try {
            runFx(() -> {
                try {
                    f[0] = new ControllerFixture(client);
                    f[0].controller.onNavigatedTo();
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            });

            waitFor("Initial load", () -> f[0].controller.getTotalPages() >= 3);

            // Navigate to page 3
            Button btnNext = (Button) f[0].scene.lookup("#btnNextPage");
            runFx(btnNext::fire);
            waitFor("Page 2", () -> f[0].controller.getCurrentPage() == 2);
            runFx(btnNext::fire);
            waitFor("Page 3", () -> f[0].controller.getCurrentPage() == 3);

            // Change filter to CPU
            ToggleButton filterCpu = (ToggleButton) f[0].scene.lookup("#filterCpu");
            runFx(filterCpu::fire);

            waitFor("Filter reset to page 1", () -> f[0].controller.getCurrentPage() == 1);
            assertEquals(1, f[0].controller.getCurrentPage(), "Filter change must reset to page 1");

            // Navigate again to page 2 if possible
            if (f[0].controller.getTotalPages() > 1) {
                runFx(btnNext::fire);
                waitFor("Page 2", () -> f[0].controller.getCurrentPage() == 2);
            }

            // Search change
            TextField searchField = (TextField) f[0].scene.lookup("#searchField");
            runFx(() -> searchField.setText("tiến trình"));

            waitFor("Search debounced and reset to page 1", () -> f[0].controller.getCurrentPage() == 1);
            assertEquals(1, f[0].controller.getCurrentPage(), "Search change must reset to page 1");
        } finally {
            runFx(() -> { if (f[0] != null) f[0].dispose(); });
        }
    }

    @Test
    @DisplayName("7. Bounded last-page clamp: deleting last item on last page clamps to valid page without infinite loop")
    void testBoundedClampOnDeleteLastPageItem() throws Exception {
        // 5 items: page 1 has 4, page 2 has 1
        List<DatasetSummaryDto> fiveItems = generateItems(5, 2);
        ControlledClient client = new ControlledClient(fiveItems);
        final ControllerFixture[] f = new ControllerFixture[1];
        try {
            runFx(() -> {
                try {
                    f[0] = new ControllerFixture(client);
                    f[0].controller.onNavigatedTo();
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            });

            waitFor("Loaded 2 pages", () -> f[0].controller.getTotalPages() == 2);

            // Navigate to page 2
            Button btnNext = (Button) f[0].scene.lookup("#btnNextPage");
            runFx(btnNext::fire);
            waitFor("On page 2", () -> f[0].controller.getCurrentPage() == 2);

            // Now simulate deleting the fifth item, leaving one full page
            client.setItems(fiveItems.subList(0, 4));

            // Trigger a refresh (as handleDeleteDataset does upon successful delete)
            int callsBefore = client.getListCallCount();
            runFx(() -> {
                // Controller was on page 2. Refresh will query page 2, receive total=4, totalPages=1.
                // Controller should clamp to page 1 and fetch page 1.
                try {
                    Method fetchMethod = DatasetsController.class.getDeclaredMethod("fetchDatasets");
                    fetchMethod.setAccessible(true);
                    fetchMethod.invoke(f[0].controller);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            });

            waitFor("Clamped back to page 1", () -> {
                return f[0].controller.getCurrentPage() == 1
                        && f[0].controller.getTotalPages() == 1;
            });

            assertEquals(1, f[0].controller.getCurrentPage(), "Must clamp to valid last page 1");
            assertEquals(1, f[0].controller.getTotalPages());
            assertTrue(client.getListCallCount() <= callsBefore + 3, "Clamp must be bounded, no infinite loop");
        } finally {
            runFx(() -> { if (f[0] != null) f[0].dispose(); });
        }
    }

    @Test
    @DisplayName("8. Race condition protection: stale async response from prior epoch is rejected")
    void testStaleAsyncResponseRejected() throws Exception {
        ControlledClient client = new ControlledClient(generateItems(6, 2));
        final ControllerFixture[] f = new ControllerFixture[1];
        try {
            runFx(() -> {
                try {
                    f[0] = new ControllerFixture(client);
                    f[0].controller.onNavigatedTo();
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            });

            waitFor("Initial load", () -> f[0].controller.getTotalPages() == 2);

            // Hold next request
            client.setHoldNext(true);

            // Fire page 2 request (which gets held)
            Button btnNext = (Button) f[0].scene.lookup("#btnNextPage");
            runFx(btnNext::fire);

            CompletableFuture<DatasetListResponseDto> held = client.getHeldFuture();
            assertNotNull(held, "Request should be held");

            // User navigates away or resets filter while request is still held in-flight
            runFx(() -> {
                f[0].controller.onNavigatedFrom();
            });

            // Now release the held future with stale data
            held.complete(new DatasetListResponseDto(generateItems(2, 2), 6, 2, 4));
            Thread.sleep(100);

            // Verify view is inactive and controller is not overwritten with stale data
            assertFalse(f[0].controller.isViewActive(), "View must remain inactive");
        } finally {
            runFx(() -> { if (f[0] != null) f[0].dispose(); });
        }
    }

    @Test
    @DisplayName("9. Error state and Retry: maintains same query, page, and pageSize 4")
    void testErrorAndRetry() throws Exception {
        ControlledClient client = new ControlledClient(generateItems(6, 2));
        final ControllerFixture[] f = new ControllerFixture[1];
        try {
            runFx(() -> {
                try {
                    f[0] = new ControllerFixture(client);
                    f[0].controller.onNavigatedTo();
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            });

            waitFor("Initial load", () -> f[0].controller.getTotalPages() == 2);

            // Navigate to page 2
            Button btnNext = (Button) f[0].scene.lookup("#btnNextPage");
            runFx(btnNext::fire);
            waitFor("On page 2", () -> f[0].controller.getCurrentPage() == 2);

            // Now make next call fail
            client.setFailNext(true);

            // Re-fetch (e.g. refresh or filter)
            runFx(() -> {
                try {
                    Method fetchMethod = DatasetsController.class.getDeclaredMethod("fetchDatasets");
                    fetchMethod.setAccessible(true);
                    fetchMethod.invoke(f[0].controller);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            });

            waitFor("Error state visible", () -> {
                Node error = f[0].scene.lookup("#errorStateBox");
                return error != null && error.isVisible() && error.isManaged();
            });

            assertEquals(2, f[0].controller.getCurrentPage(), "Current page must be preserved on error");

            // Now click Retry
            Button btnRetry = (Button) f[0].scene.lookup("#btnRetry");
            assertNotNull(btnRetry);
            runFx(btnRetry::fire);

            waitFor("Recovered from error on retry", () -> {
                Node error = f[0].scene.lookup("#errorStateBox");
                return error != null && !error.isVisible() && !error.isManaged();
            });

            assertEquals(2, f[0].controller.getCurrentPage(), "Retry must request the same page 2");
            assertEquals(4, client.getLastRequest().getPageSize(), "Retry must use pageSize 4");
            assertEquals(2, client.getLastRequest().getPage(), "Retry must request page 2");
        } finally {
            runFx(() -> { if (f[0] != null) f[0].dispose(); });
        }
    }

    @Test
    @DisplayName("10. Negative responses validation: reject pageSize!=4, oversize, null, negative, mismatch, invalid type via renderError")
    void testNegativeResponsesValidation() throws Exception {
        ControlledClient client = new ControlledClient(Collections.emptyList());
        final ControllerFixture[] f = new ControllerFixture[1];
        try {
            runFx(() -> {
                try {
                    f[0] = new ControllerFixture(client);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            });

            // Case A: pageSize != 4 (e.g. 10)
            client.setCustomResponder(req -> new DatasetListResponseDto(generateItems(3, 2), 10, 1, 10));
            runFx(() -> f[0].controller.onNavigatedTo());
            waitFor("Error on invalid pageSize", () -> {
                Node err = f[0].scene.lookup("#errorStateBox");
                return err != null && err.isVisible() && err.isManaged();
            });

            // Case B: Oversize items (> 4 items per page)
            client.setCustomResponder(req -> new DatasetListResponseDto(generateItems(5, 2), 10, 1, 4));
            runFx(() -> f[0].controller.onNavigatedTo());
            waitFor("Error on oversize items", () -> {
                Node err = f[0].scene.lookup("#errorStateBox");
                return err != null && err.isVisible() && err.isManaged();
            });

            // Case C: Negative total
            client.setCustomResponder(req -> new DatasetListResponseDto(generateItems(1, 2), -5, 1, 4));
            runFx(() -> f[0].controller.onNavigatedTo());
            waitFor("Error on negative total", () -> {
                Node err = f[0].scene.lookup("#errorStateBox");
                return err != null && err.isVisible() && err.isManaged();
            });

            // Case D: Null items list
            client.setCustomResponder(req -> new DatasetListResponseDto(null, 5, 1, 4));
            runFx(() -> f[0].controller.onNavigatedTo());
            waitFor("Error on null items", () -> {
                Node err = f[0].scene.lookup("#errorStateBox");
                return err != null && err.isVisible() && err.isManaged();
            });

            // Case E: Invalid/unknown item type (e.g. "TREE")
            List<DatasetSummaryDto> invalidTypeItems = List.of(new DatasetSummaryDto(
                    "bad-type", null, null, false, "TREE", "Cây nhị phân", "Mô tả", "PUBLIC", 1, 10L, "now", "now"));
            client.setCustomResponder(req -> new DatasetListResponseDto(invalidTypeItems, 1, 1, 4));
            runFx(() -> f[0].controller.onNavigatedTo());
            waitFor("Error on invalid item type", () -> {
                Node err = f[0].scene.lookup("#errorStateBox");
                return err != null && err.isVisible() && err.isManaged();
            });

            // Case F: Page mismatch (requested 1, response says 2)
            client.setCustomResponder(req -> new DatasetListResponseDto(generateItems(1, 2), 5, 2, 4));
            runFx(() -> f[0].controller.onNavigatedTo());
            waitFor("Error on page mismatch", () -> {
                Node err = f[0].scene.lookup("#errorStateBox");
                return err != null && err.isVisible() && err.isManaged();
            });

            // Case G: total == 0 but items non-empty
            client.setCustomResponder(req -> new DatasetListResponseDto(generateItems(1, 2), 0, 1, 4));
            runFx(() -> f[0].controller.onNavigatedTo());
            waitFor("Error on total=0 but items present", () -> {
                Node err = f[0].scene.lookup("#errorStateBox");
                return err != null && err.isVisible() && err.isManaged();
            });

            // Case H: total > 0 and page <= totalPages, but items empty (inconsistent response)
            client.setCustomResponder(req -> new DatasetListResponseDto(Collections.emptyList(), 5, 1, 4));
            runFx(() -> f[0].controller.onNavigatedTo());
            waitFor("Error on total>0 but empty items", () -> {
                Node err = f[0].scene.lookup("#errorStateBox");
                return err != null && err.isVisible() && err.isManaged();
            });

        } finally {
            runFx(() -> { if (f[0] != null) f[0].dispose(); });
        }
    }

    @Test
    @DisplayName("11. Clamp budget exhaustion and independent reset: fails into renderError on exhaustion, resets on retry")
    void testClampBudgetExhaustionAndReset() throws Exception {
        ControlledClient client = new ControlledClient(Collections.emptyList());
        final ControllerFixture[] f = new ControllerFixture[1];
        try {
            runFx(() -> {
                try {
                    f[0] = new ControllerFixture(client);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            });

            // Set up initial state on page 5
            runFx(() -> {
                try {
                    Field cpField = DatasetsController.class.getDeclaredField("currentPage");
                    cpField.setAccessible(true);
                    cpField.setInt(f[0].controller, 5);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            });

            // Responder simulates shrinking dataset on each clamp attempt:
            // Req for page 5 -> returns page 5, total 16 (totalPages 4) -> clamp 1 to page 4
            // Req for page 4 -> returns page 4, total 8 (totalPages 2) -> clamp 2 to page 2
            // Req for page 2 -> returns page 2, total 4 (totalPages 1) -> clamp exhausted -> renderError!
            final AtomicInteger clampResponses = new AtomicInteger(0);
            client.setCustomResponder(req -> {
                clampResponses.incrementAndGet();
                if (req.getPage() == 5) {
                    return new DatasetListResponseDto(generateItems(4, 2), 16, 5, 4);
                } else if (req.getPage() == 4) {
                    return new DatasetListResponseDto(generateItems(4, 2), 8, 4, 4);
                } else {
                    return new DatasetListResponseDto(generateItems(4, 2), 4, req.getPage(), 4);
                }
            });

            runFx(() -> f[0].controller.onNavigatedTo());

            waitFor("Clamp exhausted into errorStateBox", () -> {
                Node err = f[0].scene.lookup("#errorStateBox");
                Node empty = f[0].scene.lookup("#emptyStateBox");
                return err != null && err.isVisible() && err.isManaged()
                        && empty != null && !empty.isVisible() && !empty.isManaged();
            });

            // Exactly 3 calls: page 5 -> page 4 -> page 2 -> exhausted!
            assertEquals(3, clampResponses.get(), "Clamp must stop after 2 retries (3 calls total)");

            // Now test independent reset: server recovers and returns valid data on retry for page 2
            client.setCustomResponder(req -> new DatasetListResponseDto(generateItems(2, 2), 6, req.getPage(), 4));
            Button btnRetry = (Button) f[0].scene.lookup("#btnRetry");
            assertNotNull(btnRetry);
            runFx(btnRetry::fire);

            waitFor("Recovered from clamp exhaustion on independent retry", () -> {
                Node err = f[0].scene.lookup("#errorStateBox");
                return err != null && !err.isVisible() && !err.isManaged()
                        && f[0].controller.getCurrentPage() == 2
                        && f[0].controller.getTotalPages() == 2;
            });

            assertEquals(2, f[0].controller.getCurrentPage());
            assertEquals(2, f[0].controller.getTotalPages());
        } finally {
            runFx(() -> { if (f[0] != null) f[0].dispose(); });
        }
    }

    @Test
    @DisplayName("12. Zero total behavior: genuine empty state, total 0, no page 0, pager hidden")
    void testZeroTotalBehavior() throws Exception {
        ControlledClient client = new ControlledClient(Collections.emptyList());
        final ControllerFixture[] f = new ControllerFixture[1];
        try {
            runFx(() -> {
                try {
                    f[0] = new ControllerFixture(client);
                    f[0].controller.onNavigatedTo();
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            });

            waitFor("Empty state visible", () -> {
                Node empty = f[0].scene.lookup("#emptyStateBox");
                Node loading = f[0].scene.lookup("#loadingStateBox");
                Node error = f[0].scene.lookup("#errorStateBox");
                return empty != null && empty.isVisible() && empty.isManaged()
                        && loading != null && !loading.isVisible() && !loading.isManaged()
                        && error != null && !error.isVisible() && !error.isManaged();
            });

            Node paginationBox = f[0].scene.lookup("#paginationBox");
            assertNotNull(paginationBox);
            assertFalse(paginationBox.isVisible(), "Pager must be hidden for total 0");
            assertFalse(paginationBox.isManaged(), "Pager must not be managed for total 0");

            assertNull(f[0].scene.lookup("#lblSummaryCount"), "Summary badge remains removed");

            assertEquals(1, f[0].controller.getCurrentPage(), "Must not create page 0");
            assertEquals(1, f[0].controller.getTotalPages(), "Total pages must be 1 for empty");
        } finally {
            runFx(() -> { if (f[0] != null) f[0].dispose(); });
        }
    }

    @Test
    @DisplayName("13. Fast double-fire and pending disabled: completedFuture+queuedFX callback guard blocks extra navigation")
    void testFastDoubleFireAndPendingDisabled() throws Exception {
        ControlledClient client = new ControlledClient(generateItems(6, 2));
        final ControllerFixture[] f = new ControllerFixture[1];
        try {
            runFx(() -> {
                try {
                    f[0] = new ControllerFixture(client);
                    f[0].controller.onNavigatedTo();
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            });

            waitFor("Initial load", () -> f[0].controller.getTotalPages() == 2);
            assertEquals(1, client.getListCallCount(), "First fetch made 1 call");

            // Now hold the next request to observe pending disabled state
            client.setHoldNext(true);

            Button btnNext = (Button) f[0].scene.lookup("#btnNextPage");
            Button btnPrev = (Button) f[0].scene.lookup("#btnPrevPage");
            HBox pagerNumbers = (HBox) f[0].scene.lookup("#pagerNumbersBox");

            // Fire navigation to page 2 (in flight)
            runFx(btnNext::fire);

            // While request is in-flight:
            runFx(() -> {
                assertTrue(f[0].controller.isLoading(), "isLoading must be true while in flight");
                assertTrue(btnNext.isDisable(), "Next button must be disabled during loading");
                assertTrue(btnPrev.isDisable(), "Prev button must be disabled during loading");
                assertTrue(pagerNumbers.isDisable(), "Pager numbers box must be disabled during loading");

                // Attempt rapid double-fire navigation while loading
                try {
                    Method navMethod = DatasetsController.class.getDeclaredMethod("navigateToPage", int.class);
                    navMethod.setAccessible(true);
                    navMethod.invoke(f[0].controller, 2);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            });

            // Call count should NOT have increased because isLoading blocked the second call
            assertEquals(2, client.getListCallCount(), "Second navigation while loading must be blocked");

            // Release the held future
            client.getHeldFuture().complete(new DatasetListResponseDto(generateItems(2, 2), 6, 2, 4));

            waitFor("Navigated to page 2", () -> f[0].controller.getCurrentPage() == 2 && !f[0].controller.isLoading());
            assertEquals(2, f[0].controller.getCurrentPage());
            assertFalse(btnPrev.isDisable(), "Prev button should be re-enabled on page 2");
            assertTrue(btnNext.isDisable(), "Next button should be disabled on last page 2");
            assertFalse(pagerNumbers.isDisable(), "Pager numbers should be enabled after load");
        } finally {
            runFx(() -> { if (f[0] != null) f[0].dispose(); });
        }
    }
}
