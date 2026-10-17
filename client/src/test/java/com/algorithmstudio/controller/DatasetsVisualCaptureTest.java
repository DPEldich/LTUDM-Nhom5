package com.algorithmstudio.controller;

import com.algorithmstudio.model.User;
import com.algorithmstudio.protocol.dto.dataset.DatasetListRequestDto;
import com.algorithmstudio.protocol.dto.dataset.DatasetListResponseDto;
import com.algorithmstudio.protocol.dto.dataset.DatasetSummaryDto;
import com.algorithmstudio.service.remote.RemoteDatasetClient;
import com.algorithmstudio.util.AppState;
import com.algorithmstudio.util.ThemeManager;
import javafx.application.Platform;
import javafx.embed.swing.SwingFXUtils;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Rectangle2D;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.*;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.paint.Paint;
import javafx.scene.shape.SVGPath;
import javafx.scene.text.Text;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Visual verification & UI contract test for Task DATASETS-UI-01:
 * 1. Verifies FXML structure, pill filter ToggleGroup, rounded search, responsive FlowPane toolbar.
 * 2. Verifies removal of duplicated type badges & system labels, omission of empty description row.
 * 3. Verifies new Lucide vector action icons (file-input, link-2-off / link-2, pencil, trash-2) without fallback.
 * 4. Verifies SVG strokes are #000000 in Light mode and #FFFFFF in Dark mode, including dynamic cache switching.
 * 5. Verifies typography (+1px computed), glyph headroom, insets, and anti-clipping across button states.
 * 6. Captures exact-sized rendered screenshots (1366x900 and 1000x680) to target/datasets-ui-01/screenshots/.
 * 7. Waits for asynchronous completion so screenshots capture true rendered states instead of loading.
 * 8. Validates pagination next/prev navigation with a fixture having >10 items.
 */
public class DatasetsVisualCaptureTest {

    private static final List<Throwable> uncaughtExceptions = new CopyOnWriteArrayList<>();
    private static Thread.UncaughtExceptionHandler previousHandler;

    private static File getTargetOutputDir() {
        File dir = new File("../target/datasets-ui-01/screenshots");
        if (!dir.exists()) {
            dir.mkdirs();
        }
        if (!dir.exists()) {
            dir = new File("target/datasets-ui-01/screenshots");
            dir.mkdirs();
        }
        return dir;
    }

    private static File getMeasurementFile() {
        File dir = new File("../target/datasets-ui-01");
        if (!dir.exists()) {
            dir.mkdirs();
        }
        if (!dir.exists()) {
            dir = new File("target/datasets-ui-01");
            dir.mkdirs();
        }
        return new File(dir, "measurements.txt");
    }

    private static File getReportFile() {
        File dir = new File("../target/datasets-ui-01");
        if (!dir.exists()) {
            dir.mkdirs();
        }
        if (!dir.exists()) {
            dir = new File("target/datasets-ui-01");
            dir.mkdirs();
        }
        return new File(dir, "DATASETS-UI-01-REPORT.md");
    }

    @BeforeAll
    static void setupFx() {
        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException ignored) {}
        Platform.setImplicitExit(false);
        previousHandler = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> uncaughtExceptions.add(e));
    }

    @AfterAll
    static void cleanup() {
        Thread.setDefaultUncaughtExceptionHandler(previousHandler);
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
        cf.get(15, TimeUnit.SECONDS);
    }

    private void waitForCondition(String desc, BooleanSupplier condition) throws Exception {
        long deadline = System.currentTimeMillis() + 8000;
        while (System.currentTimeMillis() < deadline) {
            final boolean[] ok = new boolean[1];
            runFx(() -> {
                try {
                    ok[0] = condition.getAsBoolean();
                } catch (Throwable ignored) {
                    ok[0] = false;
                }
            });
            if (ok[0]) {
                runFx(() -> {
                    if (currentScene != null && currentScene.getRoot() != null) {
                        currentScene.getRoot().applyCss();
                        currentScene.getRoot().layout();
                    }
                });
                return;
            }
            Thread.sleep(30);
        }
        throw new AssertionError("Timed out waiting for: " + desc);
    }

    private Scene currentScene;

    private void prepareScene(Parent root, int width, int height, String theme) {
        if (currentScene == null) {
            currentScene = new Scene(root, 1366, 900);
        }
        AppState.getInstance().setCurrentTheme(theme);
        ThemeManager.setScene(currentScene);
        ThemeManager.applyTheme(theme);

        root.resize(width, height);
        for (int i = 0; i < 8; i++) {
            root.applyCss();
            root.layout();
        }
    }

    private void saveSnapshot(Parent root, int width, int height, String theme, String filename, StringBuilder report) throws IOException {
        prepareScene(root, width, height, theme);

        // Verification: loading must NOT be visible in saved screenshots
        Node loading = currentScene.lookup("#loadingStateBox");
        if (loading != null) {
            assertFalse(loading.isVisible(), "loadingStateBox must NOT be visible when saving screenshot " + filename);
        }

        SnapshotParameters params = new SnapshotParameters();
        params.setViewport(new Rectangle2D(0, 0, width, height));
        WritableImage snapshot = root.snapshot(params, null);

        File targetFile = new File(getTargetOutputDir(), filename);
        boolean written = ImageIO.write(SwingFXUtils.fromFXImage(snapshot, null), "png", targetFile);
        if (!written) {
            throw new IOException("Failed to write PNG image to " + targetFile.getAbsolutePath());
        }
        int actualW = (int) snapshot.getWidth();
        int actualH = (int) snapshot.getHeight();
        String msg = String.format("Saved snapshot: %s (%dx%d, requested %dx%d, theme: %s)",
                targetFile.getName(), actualW, actualH, width, height, theme);
        System.out.println(msg);
        if (report != null) {
            report.append(msg).append("\n");
        }
        assertEquals(width, actualW, "Screenshot PNG width must match requested scene width");
        assertEquals(height, actualH, "Screenshot PNG height must match requested scene height");
    }

    private static String getFileSha256(File file) throws Exception {
        byte[] bytes = Files.readAllBytes(file.toPath());
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        byte[] digest = md.digest(bytes);
        StringBuilder sb = new StringBuilder();
        for (byte b : digest) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }

    // Controlled Test Fixture Dataset Generator (14 items to validate 2 pages of pagination)
    private static List<DatasetSummaryDto> createTestDatasets() {
        List<DatasetSummaryDto> list = new ArrayList<>();

        // 1. System Seed Graph (ownerId == null, type GRAPH)
        list.add(new DatasetSummaryDto(
                "seed-graph-dijkstra",
                null,
                null,
                false,
                "GRAPH",
                "Đồ thị Dijkstra mẫu",
                "Đồ thị có hướng 6 đỉnh 9 cạnh có trọng số dương để kiểm thử thuật toán Dijkstra.",
                "PUBLIC",
                1,
                42L,
                "2026-01-01T00:00:00Z",
                "2026-01-01T00:00:00Z"
        ));

        // 2. Owner PUBLIC Graph (ownerId == "demouser", visibility PUBLIC, has 4 action buttons: Nạp, Thu hồi, Sửa, Xóa)
        list.add(new DatasetSummaryDto(
                "owner-graph-pub",
                "demouser",
                "demouser",
                true,
                "GRAPH",
                "Đồ thị A* cá nhân của tôi",
                "Cấu hình lưới bản đồ 2D cho thuật toán A* với hàm heuristic khoảng cách Manhattan.",
                "PUBLIC",
                2,
                15L,
                "2026-01-02T00:00:00Z",
                "2026-01-02T00:00:00Z"
        ));

        // 3. Non-owner PUBLIC Graph (ownerId != "demouser", visibility PUBLIC, only 1 action button: Nạp)
        list.add(new DatasetSummaryDto(
                "nonowner-graph",
                "user-456",
                "tranthib",
                false,
                "GRAPH",
                "Mạng giao thông liên tỉnh (Trần Thị B)",
                "Bộ dữ liệu đồ thị giao thông thực tế gồm 20 nút giao thông và kết nối đa chiều.",
                "PUBLIC",
                3,
                88L,
                "2026-01-03T00:00:00Z",
                "2026-01-03T00:00:00Z"
        ));

        // 4. System Seed CPU (ownerId == null, type CPU)
        list.add(new DatasetSummaryDto(
                "seed-cpu-rr",
                null,
                null,
                false,
                "CPU",
                "Lập lịch Round Robin cơ bản",
                "Tập tiến trình mẫu gồm 5 tiến trình có arrival time và burst time khác nhau.",
                "PUBLIC",
                1,
                27L,
                "2026-01-01T00:00:00Z",
                "2026-01-01T00:00:00Z"
        ));

        // 5. Owner PRIVATE CPU (ownerId == "demouser", visibility PRIVATE, empty description to verify placeholder omission)
        list.add(new DatasetSummaryDto(
                "owner-cpu-priv",
                "demouser",
                "demouser",
                true,
                "CPU",
                "Tiến trình kiểm thử áp lực MLFQ",
                "",
                "PRIVATE",
                1,
                0L,
                "2026-01-04T00:00:00Z",
                "2026-01-04T00:00:00Z"
        ));

        // 6. Long Vietnamese text dataset to verify wrapping and anti-clipping
        list.add(new DatasetSummaryDto(
                "long-vietnamese-dataset",
                "demouser",
                "demouser",
                true,
                "GRAPH",
                "Tập hợp bộ dữ liệu giải thuật nâng cao bao gồm đồ thị mạng lưới đa đường đi phức tạp và kiểm thử tải áp lực cực lớn",
                "Mô tả rất chi tiết nhằm mục đích kiểm tra phản hồi giao diện khi nội dung văn bản tiếng Việt dài nhiều dòng, đảm bảo rằng text được wrap một cách tự nhiên và mềm mại, không bao giờ đè lên hoặc che khuất cụm nút thao tác ở bên phải của thẻ dữ liệu.",
                "PUBLIC",
                4,
                150L,
                "2026-01-05T00:00:00Z",
                "2026-01-05T00:00:00Z"
        ));

        // 7. System Seed Graph
        list.add(new DatasetSummaryDto(
                "seed-graph-bellman",
                null,
                null,
                false,
                "GRAPH",
                "Đồ thị Bellman-Ford chuẩn",
                "Mẫu đồ thị có trọng số âm không có chu trình âm để kiểm tra thuật toán Bellman-Ford.",
                "PUBLIC",
                1,
                33L,
                "2026-01-06T00:00:00Z",
                "2026-01-06T00:00:00Z"
        ));

        // 8. Owner PUBLIC CPU
        list.add(new DatasetSummaryDto(
                "owner-cpu-cfs",
                "demouser",
                "demouser",
                true,
                "CPU",
                "Điều phối CFS đa lõi",
                "Tập cấu hình mô phỏng thuật toán Completely Fair Scheduler trên kiến trúc 4 lõi.",
                "PUBLIC",
                2,
                45L,
                "2026-01-07T00:00:00Z",
                "2026-01-07T00:00:00Z"
        ));

        // 9. Non-owner PUBLIC Graph
        list.add(new DatasetSummaryDto(
                "nonowner-graph-kruskal",
                "user-789",
                "levanc",
                false,
                "GRAPH",
                "Đồ thị Kruskal cây khung nhỏ nhất",
                "Đồ thị vô hướng 15 đỉnh phục vụ thuật toán Kruskal tìm cây khung nhỏ nhất.",
                "PUBLIC",
                1,
                19L,
                "2026-01-08T00:00:00Z",
                "2026-01-08T00:00:00Z"
        ));

        // 10. System Seed CPU
        list.add(new DatasetSummaryDto(
                "seed-cpu-sjf",
                null,
                null,
                false,
                "CPU",
                "Lập lịch Shortest Job First",
                "Kịch bản SJF phi ưu tiên với thời gian CPU burst đa dạng.",
                "PUBLIC",
                1,
                58L,
                "2026-01-09T00:00:00Z",
                "2026-01-09T00:00:00Z"
        ));

        // 11. Owner PRIVATE Graph (Page 2 item)
        list.add(new DatasetSummaryDto(
                "owner-graph-tarjan",
                "demouser",
                "demouser",
                true,
                "GRAPH",
                "Đồ thị Tarjan thành phần liên thông mạnh",
                "Kiểm thử tìm Strongly Connected Components trên đồ thị có hướng phức hợp.",
                "PRIVATE",
                1,
                5L,
                "2026-01-10T00:00:00Z",
                "2026-01-10T00:00:00Z"
        ));

        // 12. Non-owner PUBLIC CPU (Page 2 item)
        list.add(new DatasetSummaryDto(
                "nonowner-cpu-prio",
                "user-999",
                "phamthid",
                false,
                "CPU",
                "Lập lịch Priority Preemptive",
                "Kiểm thử định thời dựa trên độ ưu tiên có tiếm quyền.",
                "PUBLIC",
                2,
                12L,
                "2026-01-11T00:00:00Z",
                "2026-01-11T00:00:00Z"
        ));

        // 13. System Seed Graph (Page 2 item)
        list.add(new DatasetSummaryDto(
                "seed-graph-ford",
                null,
                null,
                false,
                "GRAPH",
                "Mạng luồng Ford-Fulkerson",
                "Mạng luồng cực đại với điểm phát s và điểm thu t rõ ràng.",
                "PUBLIC",
                1,
                64L,
                "2026-01-12T00:00:00Z",
                "2026-01-12T00:00:00Z"
        ));

        // 14. Owner PUBLIC CPU (Page 2 item)
        list.add(new DatasetSummaryDto(
                "owner-cpu-edf",
                "demouser",
                "demouser",
                true,
                "CPU",
                "Lập lịch thời gian thực EDF",
                "Earliest Deadline First cho hệ thống nhúng thời gian thực.",
                "PUBLIC",
                3,
                77L,
                "2026-01-13T00:00:00Z",
                "2026-01-13T00:00:00Z"
        ));

        return list;
    }

    private static class ControlledDatasetClient extends RemoteDatasetClient {
        private final List<DatasetSummaryDto> allDatasets;
        private volatile boolean simulateEmpty = false;
        private volatile boolean simulateError = false;

        public ControlledDatasetClient(List<DatasetSummaryDto> datasets) {
            this.allDatasets = new ArrayList<>(datasets);
        }

        public void setSimulateEmpty(boolean simulateEmpty) {
            this.simulateEmpty = simulateEmpty;
        }

        public void setSimulateError(boolean simulateError) {
            this.simulateError = simulateError;
        }

        @Override
        public CompletableFuture<DatasetListResponseDto> listAsync(DatasetListRequestDto request) {
            if (simulateError) {
                CompletableFuture<DatasetListResponseDto> f = new CompletableFuture<>();
                f.completeExceptionally(new RuntimeException("Mất kết nối máy chủ kiểm thử"));
                return f;
            }

            if (simulateEmpty) {
                return CompletableFuture.completedFuture(new DatasetListResponseDto(Collections.emptyList(), 0, 1, 10));
            }

            String typeFilter = request != null ? request.getType() : null;
            String search = (request != null && request.getSearch() != null) ? request.getSearch().trim().toLowerCase() : "";

            List<DatasetSummaryDto> filtered = new ArrayList<>();
            for (DatasetSummaryDto d : allDatasets) {
                if (typeFilter != null && !typeFilter.isBlank() && !"ALL".equalsIgnoreCase(typeFilter)) {
                    if (!typeFilter.equalsIgnoreCase(d.getType())) {
                        continue;
                    }
                }
                if (!search.isEmpty()) {
                    boolean matchTitle = d.getTitle() != null && d.getTitle().toLowerCase().contains(search);
                    boolean matchDesc = d.getDescription() != null && d.getDescription().toLowerCase().contains(search);
                    if (!matchTitle && !matchDesc) {
                        continue;
                    }
                }
                filtered.add(d);
            }

            int pageSize = 10;
            int page = request != null ? Math.max(1, request.getPage()) : 1;
            int fromIndex = Math.min((page - 1) * pageSize, filtered.size());
            int toIndex = Math.min(fromIndex + pageSize, filtered.size());
            List<DatasetSummaryDto> pagedItems = new ArrayList<>(filtered.subList(fromIndex, toIndex));

            return CompletableFuture.completedFuture(new DatasetListResponseDto(pagedItems, filtered.size(), page, pageSize));
        }
    }

    private void measureButtonGlyphFit(Button btn, StringBuilder report) {
        assertNotNull(btn, "Button must not be null");
        Insets insets = btn.getInsets();
        if (insets == null) insets = Insets.EMPTY;

        double iconWidth = 0;
        double iconHeight = 0;
        if (btn.getGraphic() != null) {
            Bounds gb = btn.getGraphic().getLayoutBounds();
            iconWidth = gb.getWidth();
            iconHeight = gb.getHeight();
            if (iconWidth <= 0) iconWidth = 16;
            if (iconHeight <= 0) iconHeight = 16;
        }
        double gap = (btn.getGraphic() != null && btn.getText() != null && !btn.getText().isEmpty())
                ? btn.getGraphicTextGap() : 0;

        Text textNode = new Text(btn.getText() != null ? btn.getText() : "");
        textNode.setFont(btn.getFont());
        double textWidth = textNode.getLayoutBounds().getWidth();
        double textHeight = textNode.getLayoutBounds().getHeight();

        double neededWidth = insets.getLeft() + insets.getRight() + iconWidth + gap + textWidth;
        double neededHeight = insets.getTop() + insets.getBottom() + Math.max(textHeight, iconHeight);

        double actualWidth = btn.getWidth();
        double actualHeight = btn.getHeight();

        report.append(String.format("Button [%s]: Actual=(%.1fx%.1f) Insets(H:%.1f, V:%.1f) Icon=%.1f Text=(%.1fx%.1f) Req=(%.1fx%.1f) Headroom=(w:%.1f, h:%.1f)\n",
                btn.getText(), actualWidth, actualHeight,
                insets.getLeft() + insets.getRight(), insets.getTop() + insets.getBottom(),
                iconWidth, textWidth, textHeight,
                neededWidth, neededHeight,
                actualWidth - neededWidth, actualHeight - neededHeight));

        assertTrue(actualWidth >= neededWidth - 1.0,
                String.format("Button '%s' actual width (%.1f) must accommodate required width (%.1f)", btn.getText(), actualWidth, neededWidth));
        assertTrue(actualHeight >= neededHeight - 1.0,
                String.format("Button '%s' actual height (%.1f) must accommodate content height (%.1f)", btn.getText(), actualHeight, neededHeight));
    }

    private void measurePillToggle(ToggleButton btn, StringBuilder report) {
        assertNotNull(btn, "ToggleButton must not be null");
        double w = btn.getWidth();
        double h = btn.getHeight();

        Text textNode = new Text(btn.getText());
        textNode.setFont(btn.getFont());
        double textWidth = textNode.getLayoutBounds().getWidth();
        double textHeight = textNode.getLayoutBounds().getHeight();

        report.append(String.format("Pill Toggle [%s]: Actual=(%.1fx%.1f) Text=(%.1fx%.1f) Headroom=(w:%.1f, h:%.1f)\n",
                btn.getText(), w, h, textWidth, textHeight, w - textWidth, h - textHeight));

        // Height must be in range 36-40px (per requirement)
        assertTrue(h >= 35.0 && h <= 42.0, String.format("Toggle '%s' height (%.1f) must be 36-40px", btn.getText(), h));
        // Width must expand grid and be wider than height (pill shape, not circle)
        assertTrue(w >= 60.0, String.format("Toggle '%s' width (%.1f) must expand (>=60px)", btn.getText(), w));
        assertTrue(w > h, String.format("Toggle '%s' must be rounded rectangular pill (w=%.1f > h=%.1f)", btn.getText(), w, h));

        // Text must fit within pill area with positive clearance (no clipping)
        assertTrue(w >= textWidth + 8.0, String.format("Toggle '%s' width (%.1f) must fit text width (%.1f)", btn.getText(), w, textWidth));
        assertTrue(h >= textHeight + 6.0, String.format("Toggle '%s' height (%.1f) must fit text height (%.1f)", btn.getText(), h, textHeight));
    }

    @Test
    @DisplayName("DATASETS-UI-01: Full Visual QA, Layout Measurements, and Theme Verification")
    void testDatasetsVisualAndContract() throws Exception {
        StringBuilder report = new StringBuilder();
        StringBuilder measurements = new StringBuilder();

        report.append("# DATASETS-UI-01 Execution Report\n\n");
        report.append("- Date: 2026-10-17\n");
        report.append("- Task: DATASETS-UI-01\n");
        report.append("- Executor: Antigravity Task Runner\n\n");

        measurements.append("DATASETS-UI-01 MEASUREMENT REPORT\n");
        measurements.append("==================================\n\n");

        final ControlledDatasetClient testClient = new ControlledDatasetClient(createTestDatasets());
        final Parent[] mainRootHolder = new Parent[1];
        final MainController[] mainCtrlHolder = new MainController[1];
        final DatasetsController[] dcHolder = new DatasetsController[1];

        try {
            // STEP 1: Initialize Shell and Controller, attach Scene
            runFx(() -> {
                try {
                    AppState.getInstance().setCurrentUser(new User("demouser", "pass", "Demo User", "student", null));
                    AppState.getInstance().setCurrentTheme("light");

                    FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/main.fxml"));
                    mainRootHolder[0] = loader.load();
                    mainCtrlHolder[0] = loader.getController();

                    Field cacheField = MainController.class.getDeclaredField("controllerCache");
                    cacheField.setAccessible(true);
                    @SuppressWarnings("unchecked")
                    Map<String, Object> cache = (Map<String, Object>) cacheField.get(mainCtrlHolder[0]);
                    Object ctrl = cache.get("datasets");
                    if (ctrl instanceof DatasetsController datasetsCtrl) {
                        dcHolder[0] = datasetsCtrl;
                        Field clientField = DatasetsController.class.getDeclaredField("datasetClient");
                        clientField.setAccessible(true);
                        clientField.set(datasetsCtrl, testClient);
                    }

                    prepareScene(mainRootHolder[0], 1366, 900, "light");
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            });

            assertNotNull(dcHolder[0], "DatasetsController must be loaded");

            // STEP 2: Navigate to Datasets tab (triggers async fetch)
            runFx(() -> {
                AppState.getInstance().navigateTo("datasets");
            });

            // Wait for datasets to be loaded and rendered (loading false, rows > 0)
            waitForCondition("Loaded datasets list", () -> {
                Node loading = currentScene.lookup("#loadingStateBox");
                VBox graph = (VBox) currentScene.lookup("#containerGraphRows");
                VBox cpu = (VBox) currentScene.lookup("#containerCpuRows");
                return loading != null && !loading.isVisible() && !loading.isManaged()
                        && graph != null && cpu != null && (!graph.getChildren().isEmpty() || !cpu.getChildren().isEmpty());
            });

            // STEP 3: Verification & Measurements in Desktop Light (1366x900)
            runFx(() -> {
                try {
                    prepareScene(mainRootHolder[0], 1366, 900, "light");

                    Node datasetsWorkspace = currentScene.lookup(".datasets-workspace");
                    assertNotNull(datasetsWorkspace, ".datasets-workspace node must exist");

                    // 1. Verify ToggleGroup Pill Filters
                    ToggleButton filterAll = (ToggleButton) currentScene.lookup("#filterAll");
                    ToggleButton filterGraph = (ToggleButton) currentScene.lookup("#filterGraph");
                    ToggleButton filterCpu = (ToggleButton) currentScene.lookup("#filterCpu");
                    assertNotNull(filterAll, "filterAll must exist");
                    assertNotNull(filterGraph, "filterGraph must exist");
                    assertNotNull(filterCpu, "filterCpu must exist");

                    measurements.append("--- 1. FILTER PILLS MEASUREMENTS ---\n");
                    measurePillToggle(filterAll, measurements);
                    measurePillToggle(filterGraph, measurements);
                    measurePillToggle(filterCpu, measurements);
                    measurements.append("\n");

                    // Invariant: clicking currently selected filter keeps it selected
                    assertTrue(filterAll.isSelected(), "filterAll must be selected");
                    filterAll.fire();
                    assertTrue(filterAll.isSelected(), "Clicking selected filterAll must remain selected");

                    // 2. Verify Search Field metrics
                    TextField searchField = (TextField) currentScene.lookup("#searchField");
                    assertNotNull(searchField, "searchField must exist");
                    double sfHeight = searchField.getHeight();
                    double sfWidth = searchField.getWidth();
                    measurements.append(String.format("Search Field: Actual=(%.1fx%.1f), Font=%s, Insets=%s\n\n",
                            sfWidth, sfHeight, searchField.getFont(), searchField.getInsets()));
                    assertTrue(sfHeight >= 36.0 && sfHeight <= 42.0, "Search field height must be 36-40px");

                    // 3. Verify Toolbar FlowPane wrapping
                    Node toolbar = currentScene.lookup(".datasets-toolbar");
                    assertNotNull(toolbar, ".datasets-toolbar must exist");
                    assertTrue(toolbar instanceof FlowPane, "Toolbar must be FlowPane for responsive wrapping");

                    // 4. Verify Action Buttons and all 4 owner actions
                    measurements.append("--- 2. DATASET ACTION BUTTONS MEASUREMENTS ---\n");
                    Set<Node> actionButtons = datasetsWorkspace.lookupAll(".dataset-action-btn");
                    assertFalse(actionButtons.isEmpty(), "Action buttons must be rendered");

                    Button sampleLoad = null;
                    Button sampleRevoke = null;
                    Button sampleEdit = null;
                    Button sampleDelete = null;

                    for (Node n : actionButtons) {
                        if (n instanceof Button btn) {
                            measureButtonGlyphFit(btn, measurements);
                            if ("Nạp".equals(btn.getText()) && sampleLoad == null) sampleLoad = btn;
                            if ("Thu hồi".equals(btn.getText()) && sampleRevoke == null) sampleRevoke = btn;
                            if ("Sửa".equals(btn.getText()) && sampleEdit == null) sampleEdit = btn;
                            if ("Xóa".equals(btn.getText()) && sampleDelete == null) sampleDelete = btn;
                        }
                    }
                    measurements.append("\n");

                    assertNotNull(sampleLoad, "Sample 'Nạp' button must exist");
                    assertNotNull(sampleRevoke, "Sample 'Thu hồi' button must exist");
                    assertNotNull(sampleEdit, "Sample 'Sửa' button must exist");
                    assertNotNull(sampleDelete, "Sample 'Xóa' button must exist");

                    // 5. Verify SVG Stroke Color: Light Mode = #000000 (Black)
                    measurements.append("--- 3. SVG STROKE VERIFICATION ---\n");
                    Set<Node> actionSvgNodes = datasetsWorkspace.lookupAll(".dataset-action-icon .icon-svg");
                    assertFalse(actionSvgNodes.isEmpty(), "Action SVG icon nodes must exist");

                    for (Node svgNode : actionSvgNodes) {
                        assertTrue(svgNode instanceof SVGPath, "Icon node must be SVGPath");
                        SVGPath svg = (SVGPath) svgNode;
                        Paint stroke = svg.getStroke();
                        measurements.append(String.format("Light Theme SVG Stroke: %s\n", stroke));
                        if (stroke instanceof Color c) {
                            assertEquals(0.0, c.getRed(), 0.05, "Light theme SVG stroke red must be 0");
                            assertEquals(0.0, c.getGreen(), 0.05, "Light theme SVG stroke green must be 0");
                            assertEquals(0.0, c.getBlue(), 0.05, "Light theme SVG stroke blue must be 0");
                        }
                    }

                    // 6. Verify Computed Fonts (+1px baseline check) and Contract Palette
                    measurements.append("\n--- 4. COMPUTED FONTS MEASUREMENTS ---\n");
                    Label sampleTitle = (Label) datasetsWorkspace.lookup(".page-title");
                    Label sampleSubtitle = (Label) datasetsWorkspace.lookup(".datasets-subtitle");
                    Label sampleSection = (Label) datasetsWorkspace.lookup(".section-title");
                    Label sampleName = (Label) datasetsWorkspace.lookup(".dataset-name");
                    Label sampleDesc = (Label) datasetsWorkspace.lookup(".dataset-description");
                    Label sampleMeta = (Label) datasetsWorkspace.lookup(".dataset-meta");
                    Label sampleBadge = (Label) datasetsWorkspace.lookup(".badge");

                    assertNotNull(sampleTitle, "sampleTitle must exist");
                    assertNotNull(sampleSubtitle, "sampleSubtitle must exist");
                    assertNotNull(sampleSection, "sampleSection must exist");
                    assertNotNull(sampleName, "sampleName must exist");
                    assertNotNull(sampleDesc, "sampleDesc must exist");
                    assertNotNull(sampleMeta, "sampleMeta must exist");
                    assertNotNull(sampleBadge, "sampleBadge must exist");

                    measurements.append(String.format("Page Title Font: %s (size=%.1f)\n", sampleTitle.getFont(), sampleTitle.getFont().getSize()));
                    measurements.append(String.format("Subtitle Font: %s (size=%.1f)\n", sampleSubtitle.getFont(), sampleSubtitle.getFont().getSize()));
                    measurements.append(String.format("Section Title Font: %s (size=%.1f)\n", sampleSection.getFont(), sampleSection.getFont().getSize()));
                    measurements.append(String.format("Dataset Name Font: %s (size=%.1f)\n", sampleName.getFont(), sampleName.getFont().getSize()));
                    measurements.append(String.format("Dataset Description Font: %s (size=%.1f)\n", sampleDesc.getFont(), sampleDesc.getFont().getSize()));
                    measurements.append(String.format("Dataset Meta Font: %s (size=%.1f)\n", sampleMeta.getFont(), sampleMeta.getFont().getSize()));
                    measurements.append(String.format("Badge Font: %s (size=%.1f)\n", sampleBadge.getFont(), sampleBadge.getFont().getSize()));
                    measurements.append(String.format("Pill Toggle Font: %s (size=%.1f)\n", filterAll.getFont(), filterAll.getFont().getSize()));
                    measurements.append(String.format("Action Button Font: %s (size=%.1f)\n", sampleLoad.getFont(), sampleLoad.getFont().getSize()));

                    assertEquals(25.0, sampleTitle.getFont().getSize(), 0.5, "Page title font must be 25px");
                    assertEquals(17.0, sampleSection.getFont().getSize(), 0.5, "Section title font must be 17px");
                    assertEquals(15.0, sampleName.getFont().getSize(), 0.5, "Dataset name font must be 15px");
                    assertEquals(14.0, sampleSubtitle.getFont().getSize(), 0.5, "Subtitle font must be 14px");
                    assertEquals(14.0, sampleDesc.getFont().getSize(), 0.5, "Description font must be 14px");
                    assertEquals(13.0, sampleMeta.getFont().getSize(), 0.5, "Meta font must be 13px");
                    assertEquals(13.0, sampleBadge.getFont().getSize(), 0.5, "Badge font must be 13px");
                    assertEquals(13.0, filterAll.getFont().getSize(), 0.5, "Pill toggle font must be 13px");
                    assertEquals(13.0, sampleLoad.getFont().getSize(), 0.5, "Action button font must be 13px");
                    assertEquals(14.0, searchField.getFont().getSize(), 0.5, "Search field font must be 14px");

                    // Primary text contract: #5A6399 in Light mode
                    assertEquals(Color.web("#5A6399"), sampleName.getTextFill(), "Dataset name Light fg must be #5A6399");

                    // 7. Verify Omission of Absent Description Placeholder
                    Set<Node> allLabels = datasetsWorkspace.lookupAll(".label");
                    for (Node lbl : allLabels) {
                        if (lbl instanceof Label l) {
                            assertNotEquals("Không có mô tả", l.getText(), "Placeholder 'Không có mô tả' must be eliminated");
                        }
                    }

                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            });

            // Wait for any async list update triggered by filter test
            waitForCondition("Loaded datasets list ready for snapshot 01", () -> {
                Node loading = currentScene.lookup("#loadingStateBox");
                VBox graph = (VBox) currentScene.lookup("#containerGraphRows");
                VBox cpu = (VBox) currentScene.lookup("#containerCpuRows");
                return loading != null && !loading.isVisible() && !loading.isManaged()
                        && graph != null && cpu != null && (!graph.getChildren().isEmpty() || !cpu.getChildren().isEmpty());
            });

            // 8. Capture Snapshot 1: Desktop Light (1366x900)
            runFx(() -> {
                try {
                    saveSnapshot(mainRootHolder[0], 1366, 900, "light", "01_desktop_light_1366x900.png", report);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            });

            // STEP 4: Live Theme Switch to Dark & Capture Snapshot 2
            runFx(() -> {
                try {
                    prepareScene(mainRootHolder[0], 1366, 900, "dark");
                    Node datasetsWorkspace = currentScene.lookup(".datasets-workspace");

                    measurements.append("\n--- 5. LIVE THEME SWITCH (DARK) SVG STROKE VERIFICATION ---\n");
                    Set<Node> darkActionSvgNodes = datasetsWorkspace.lookupAll(".dataset-action-icon .icon-svg");
                    for (Node svgNode : darkActionSvgNodes) {
                        SVGPath svg = (SVGPath) svgNode;
                        Paint stroke = svg.getStroke();
                        measurements.append(String.format("Dark Theme SVG Stroke: %s\n", stroke));
                        if (stroke instanceof Color c) {
                            assertEquals(1.0, c.getRed(), 0.05, "Dark theme SVG stroke red must be 1");
                            assertEquals(1.0, c.getGreen(), 0.05, "Dark theme SVG stroke green must be 1");
                            assertEquals(1.0, c.getBlue(), 0.05, "Dark theme SVG stroke blue must be 1");
                        }
                    }

                    Label darkName = (Label) datasetsWorkspace.lookup(".dataset-name");
                    assertNotNull(darkName);
                    assertEquals(Color.web("#B6BCD4"), darkName.getTextFill(), "Dataset name Dark fg must be #B6BCD4");

                    saveSnapshot(mainRootHolder[0], 1366, 900, "dark", "02_desktop_dark_1366x900.png", report);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            });

            // STEP 5: Compact Window 1000x680, Sidebar Expanded, Light
            runFx(() -> {
                try {
                    AppState.getInstance().setSidebarCollapsed(false);
                    prepareScene(mainRootHolder[0], 1000, 680, "light");

                    // Verify no overlap between dataset name glyph and action buttons
                    for (Node rowNode : currentScene.getRoot().lookupAll(".dataset-row")) {
                        for (Node nameNode : rowNode.lookupAll(".dataset-name")) {
                            for (Node glyph : nameNode.lookupAll(".text")) {
                                Bounds tb = glyph.localToScene(glyph.getBoundsInLocal());
                                for (Node act : rowNode.lookupAll(".dataset-actions .button")) {
                                    Bounds ab = act.localToScene(act.getBoundsInLocal());
                                    assertFalse(tb.intersects(ab), "Name glyph must not overlap action button at 1000x680 expanded");
                                }
                            }
                        }
                    }

                    saveSnapshot(mainRootHolder[0], 1000, 680, "light", "03_compact_expanded_light_1000x680.png", report);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            });

            // STEP 6: Compact Window 1000x680, Sidebar Collapsed, Dark
            runFx(() -> {
                try {
                    AppState.getInstance().setSidebarCollapsed(true);
                    prepareScene(mainRootHolder[0], 1000, 680, "dark");

                    for (Node rowNode : currentScene.getRoot().lookupAll(".dataset-row")) {
                        for (Node nameNode : rowNode.lookupAll(".dataset-name")) {
                            for (Node glyph : nameNode.lookupAll(".text")) {
                                Bounds tb = glyph.localToScene(glyph.getBoundsInLocal());
                                for (Node act : rowNode.lookupAll(".dataset-actions .button")) {
                                    Bounds ab = act.localToScene(act.getBoundsInLocal());
                                    assertFalse(tb.intersects(ab), "Name glyph must not overlap action button at 1000x680 collapsed");
                                }
                            }
                        }
                    }

                    saveSnapshot(mainRootHolder[0], 1000, 680, "dark", "04_compact_collapsed_dark_1000x680.png", report);
                    AppState.getInstance().setSidebarCollapsed(false);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            });

            // STEP 7: Long Vietnamese Text Wrapping Snapshot (1366x900 Light)
            runFx(() -> {
                try {
                    prepareScene(mainRootHolder[0], 1366, 900, "light");
                    saveSnapshot(mainRootHolder[0], 1366, 900, "light", "05_long_vietnamese_text_and_wrap.png", report);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            });

            // STEP 8: Pagination Controls & Navigation Verification
            runFx(() -> {
                try {
                    prepareScene(mainRootHolder[0], 1366, 900, "light");
                    ScrollPane sp = (ScrollPane) mainRootHolder[0].lookup("#contentScrollPane");
                    if (sp != null) {
                        sp.setVvalue(1.0);
                    }

                    Node paginationBox = currentScene.lookup("#paginationBox");
                    assertNotNull(paginationBox, "paginationBox must exist");
                    assertTrue(paginationBox.isVisible(), "paginationBox must be visible with >10 items");

                    Label lblPageInfo = (Label) currentScene.lookup("#lblPageInfo");
                    assertNotNull(lblPageInfo);
                    assertTrue(lblPageInfo.getText().contains("Trang 1 / 2"), "Page info must indicate Trang 1 / 2");

                    Button btnNext = (Button) currentScene.lookup("#btnNextPage");
                    Button btnPrev = (Button) currentScene.lookup("#btnPrevPage");
                    assertNotNull(btnNext);
                    assertNotNull(btnPrev);
                    assertFalse(btnNext.isDisabled(), "Next button must be enabled on page 1");
                    assertTrue(btnPrev.isDisabled(), "Prev button must be disabled on page 1");

                    saveSnapshot(mainRootHolder[0], 1366, 900, "light", "06_scrolled_to_bottom_pagination.png", report);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            });

            // Test Pagination Navigation: Next page
            runFx(() -> {
                try {
                    Field dispField = DatasetsController.class.getDeclaredField("disposed");
                    dispField.setAccessible(true);
                    assertFalse((boolean) dispField.get(dcHolder[0]), "DatasetsController must not be disposed before pagination test");

                    Field vaField = DatasetsController.class.getDeclaredField("viewActive");
                    vaField.setAccessible(true);
                    assertTrue((boolean) vaField.get(dcHolder[0]), "DatasetsController must be viewActive before pagination test");

                    Field btnNextField = DatasetsController.class.getDeclaredField("btnNextPage");
                    btnNextField.setAccessible(true);
                    Button ctrlBtnNext = (Button) btnNextField.get(dcHolder[0]);
                    Button lookedUpBtnNext = (Button) currentScene.lookup("#btnNextPage");
                    assertSame(ctrlBtnNext, lookedUpBtnNext, "Button looked up from scene must be identical to controller-backed field");

                    assertNotNull(ctrlBtnNext, "Next button must not be null");
                    ctrlBtnNext.fire();
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            });

            waitForCondition("Pagination navigated to Page 2", () -> {
                Label lblPageInfo = (Label) currentScene.lookup("#lblPageInfo");
                Button btnNext = (Button) currentScene.lookup("#btnNextPage");
                Button btnPrev = (Button) currentScene.lookup("#btnPrevPage");
                Node loading = currentScene.lookup("#loadingStateBox");
                return loading != null && !loading.isVisible()
                        && lblPageInfo != null && lblPageInfo.getText().contains("Trang 2 / 2")
                        && btnNext != null && btnNext.isDisable()
                        && btnPrev != null && !btnPrev.isDisable();
            });

            // Test Pagination Navigation: Back to Previous page
            runFx(() -> {
                try {
                    Field dispField = DatasetsController.class.getDeclaredField("disposed");
                    dispField.setAccessible(true);
                    assertFalse((boolean) dispField.get(dcHolder[0]), "DatasetsController must not be disposed before pagination test");

                    Field vaField = DatasetsController.class.getDeclaredField("viewActive");
                    vaField.setAccessible(true);
                    assertTrue((boolean) vaField.get(dcHolder[0]), "DatasetsController must be viewActive before pagination test");

                    Field btnPrevField = DatasetsController.class.getDeclaredField("btnPrevPage");
                    btnPrevField.setAccessible(true);
                    Button ctrlBtnPrev = (Button) btnPrevField.get(dcHolder[0]);
                    Button lookedUpBtnPrev = (Button) currentScene.lookup("#btnPrevPage");
                    assertSame(ctrlBtnPrev, lookedUpBtnPrev, "Button looked up from scene must be identical to controller-backed field");

                    assertNotNull(ctrlBtnPrev, "Prev button must not be null");
                    ctrlBtnPrev.fire();
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            });

            waitForCondition("Pagination returned to Page 1", () -> {
                Label lblPageInfo = (Label) currentScene.lookup("#lblPageInfo");
                Button btnNext = (Button) currentScene.lookup("#btnNextPage");
                Button btnPrev = (Button) currentScene.lookup("#btnPrevPage");
                Node loading = currentScene.lookup("#loadingStateBox");
                return loading != null && !loading.isVisible()
                        && lblPageInfo != null && lblPageInfo.getText().contains("Trang 1 / 2")
                        && btnNext != null && !btnNext.isDisable()
                        && btnPrev != null && btnPrev.isDisable();
            });

            // STEP 9: Empty State View
            runFx(() -> {
                testClient.setSimulateEmpty(true);
                testClient.setSimulateError(false);
                dcHolder[0].onNavigatedTo();
            });

            waitForCondition("Empty state visible and loading false", () -> {
                Node loading = currentScene.lookup("#loadingStateBox");
                Node empty = currentScene.lookup("#emptyStateBox");
                return loading != null && !loading.isVisible() && !loading.isManaged()
                        && empty != null && empty.isVisible() && empty.isManaged();
            });

            runFx(() -> {
                try {
                    saveSnapshot(mainRootHolder[0], 1366, 900, "light", "07_empty_state_light.png", report);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            });

            // STEP 10: Error State View
            runFx(() -> {
                testClient.setSimulateEmpty(false);
                testClient.setSimulateError(true);
                dcHolder[0].onNavigatedTo();
            });

            waitForCondition("Error state visible and loading false", () -> {
                Node loading = currentScene.lookup("#loadingStateBox");
                Node error = currentScene.lookup("#errorStateBox");
                return loading != null && !loading.isVisible() && !loading.isManaged()
                        && error != null && error.isVisible() && error.isManaged();
            });

            runFx(() -> {
                try {
                    saveSnapshot(mainRootHolder[0], 1366, 900, "dark", "08_error_retry_state_dark.png", report);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            });

            // STEP 11: Verify Screenshots Distinctness and Write Reports
            File f01 = new File(getTargetOutputDir(), "01_desktop_light_1366x900.png");
            File f07 = new File(getTargetOutputDir(), "07_empty_state_light.png");
            File f08 = new File(getTargetOutputDir(), "08_error_retry_state_dark.png");

            assertTrue(f01.exists() && f01.length() > 0, "01_desktop_light_1366x900.png must exist and be non-empty");
            assertTrue(f07.exists() && f07.length() > 0, "07_empty_state_light.png must exist and be non-empty");
            assertTrue(f08.exists() && f08.length() > 0, "08_error_retry_state_dark.png must exist and be non-empty");

            String hash01 = getFileSha256(f01);
            String hash07 = getFileSha256(f07);
            String hash08 = getFileSha256(f08);

            assertNotEquals(hash01, hash07, "Loaded list (01) and Empty state (07) screenshots must have distinct contents");
            assertNotEquals(hash01, hash08, "Loaded list (01) and Error state (08) screenshots must have distinct contents");
            assertNotEquals(hash07, hash08, "Empty state (07) and Error state (08) screenshots must have distinct contents");

            report.append("\n## Distinct Screenshot Hashes\n");
            report.append(String.format("- `01_desktop_light_1366x900.png`: %s (%d bytes)\n", hash01, f01.length()));
            report.append(String.format("- `07_empty_state_light.png`: %s (%d bytes)\n", hash07, f07.length()));
            report.append(String.format("- `08_error_retry_state_dark.png`: %s (%d bytes)\n", hash08, f08.length()));

            // Write measurement & report files
            try (FileWriter fw = new FileWriter(getMeasurementFile(), StandardCharsets.UTF_8)) {
                fw.write(measurements.toString());
            }
            try (FileWriter fw = new FileWriter(getReportFile(), StandardCharsets.UTF_8)) {
                fw.write(report.toString());
            }

        } finally {
            runFx(() -> {
                if (dcHolder[0] != null) dcHolder[0].dispose();
                if (mainCtrlHolder[0] != null) mainCtrlHolder[0].disposePermanently();
            });
            assertTrue(uncaughtExceptions.isEmpty(),
                    "Expected 0 uncaught exceptions during UI capture test, found: " + uncaughtExceptions);
        }
    }
}
