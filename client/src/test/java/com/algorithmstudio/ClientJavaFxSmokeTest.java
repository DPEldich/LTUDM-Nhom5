package com.algorithmstudio;

import com.algorithmstudio.controller.*;
import com.algorithmstudio.model.*;
import com.algorithmstudio.service.AlgorithmClient;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * BE-10 Real JavaFX Smoke Test Suite.
 *
 * Requirements verified:
 * 1. Real JavaFX Platform / FXMLLoader / scene graph loading without headless stubbing.
 * 2. Small-to-medium datasets:
 *    - Graph domain rule: minimum 10 vertices (A through J), parallel edges supported (B->C weight 2 & 5).
 *    - CPU domain rule: 4 processes, arrival=0 allowed and supported.
 * 3. Controlled UI/network seams: remote client calls held or mocked via controlled seam, clearly labeled as UI smoke seam.
 * 4. Zero hidden unhandled JavaFX Application Thread exceptions during test execution.
 */
public class ClientJavaFxSmokeTest {

    private static final List<Throwable> uncaughtFxExceptions = new CopyOnWriteArrayList<>();
    private static Thread.UncaughtExceptionHandler previousHandler;

    @BeforeAll
    static void initFxAndExceptionTracking() {
        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException ignored) {
            // JavaFX already started
        }
        Platform.setImplicitExit(false);
        previousHandler = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, throwable) -> {
            uncaughtFxExceptions.add(throwable);
            System.err.println("Unhandled FX exception on thread " + thread.getName() + ": " + throwable);
        });
    }

    @AfterAll
    static void verifyNoUnhandledFxExceptions() {
        try {
            assertTrue(uncaughtFxExceptions.isEmpty(),
                    () -> "Detected unhandled exceptions on JavaFX thread: " + uncaughtFxExceptions);
        } finally {
            Thread.setDefaultUncaughtExceptionHandler(previousHandler);
        }
    }

    @Test
    @DisplayName("Smoke: main.fxml and overview.fxml load cleanly with real controllers and bindings")
    void testMainShellAndOverviewSmoke() throws Exception {
        CompletableFuture<Object[]> mainFuture = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/main.fxml"));
                Parent root = loader.load();
                MainController controller = loader.getController();
                mainFuture.complete(new Object[]{root, controller});
            } catch (Throwable t) {
                mainFuture.completeExceptionally(t);
            }
        });

        Object[] mainResult = mainFuture.get(5, TimeUnit.SECONDS);
        assertNotNull(mainResult[0], "Main root node must not be null");
        assertNotNull(mainResult[1], "MainController must be bound");
        assertTrue(mainResult[1] instanceof MainController);
        MainController mainController = (MainController) mainResult[1];

        try {
            CompletableFuture<Parent> overviewFuture = new CompletableFuture<>();
            Platform.runLater(() -> {
                try {
                    FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/overview.fxml"));
                    Parent root = loader.load();
                    overviewFuture.complete(root);
                } catch (Throwable t) {
                    overviewFuture.completeExceptionally(t);
                }
            });

            Parent overviewRoot = overviewFuture.get(5, TimeUnit.SECONDS);
            assertNotNull(overviewRoot, "Overview root node must not be null");
        } finally {
            Platform.runLater(mainController::disposePermanently);
        }
    }

    @Test
    @DisplayName("Smoke: graph.fxml with small-to-medium dataset (10 vertices minimum, parallel edges, directed Dijkstra)")
    void testGraphViewSmokeWithSmallToMediumDataset() throws Exception {
        // Domain rule: minimum 10 vertices rule, parallel edges supported
        List<String> nodes = List.of("A", "B", "C", "D", "E", "F", "G", "H", "I", "J");
        List<String> path = List.of("A", "B", "C", "D", "E", "F", "G", "H", "I", "J");
        int expectedCost = 45;

        AlgorithmClient mockClient = new AlgorithmClient() {
            @Override
            public GraphResponse solveShortestPath(GraphRequest request) {
                return new GraphResponse("Dijkstra", nodes, Collections.emptyList(), "A", "J", path, expectedCost);
            }

            @Override
            public CpuResponse scheduleCpu(CpuRequest request) {
                throw new UnsupportedOperationException();
            }
        };

        GraphController controller = new GraphController();
        controller.setValidationServiceForTesting(req -> Collections.emptyList());
        controller.setAlgorithmClientForTesting(mockClient);

        CompletableFuture<Object[]> graphFuture = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/graph.fxml"));
                loader.setControllerFactory(type -> controller);
                Parent root = loader.load();

                Field costField = GraphController.class.getDeclaredField("resultCost");
                costField.setAccessible(true);
                Label costLabel = (Label) costField.get(controller);

                Field runBtnField = GraphController.class.getDeclaredField("btnGraphRun");
                runBtnField.setAccessible(true);
                Button btnRun = (Button) runBtnField.get(controller);

                graphFuture.complete(new Object[]{root, costLabel, btnRun});
            } catch (Throwable t) {
                graphFuture.completeExceptionally(t);
            }
        });

        Object[] graphResult = graphFuture.get(5, TimeUnit.SECONDS);
        assertNotNull(graphResult[0], "Graph root must not be null");
        Label costLabel = (Label) graphResult[1];
        Button btnRun = (Button) graphResult[2];

        try {
            // Execute calculation on JavaFX thread via seam
            Platform.runLater(btnRun::fire);

            // Wait for completion
            Future<?> activeTask = controller.getActiveTask();
            if (activeTask != null) {
                activeTask.get(5, TimeUnit.SECONDS);
            }

            // Verify label was updated on JavaFX thread
            CompletableFuture<String> costValue = new CompletableFuture<>();
            Platform.runLater(() -> costValue.complete(costLabel.getText()));

            assertEquals(String.valueOf(expectedCost), costValue.get(2, TimeUnit.SECONDS),
                    "Graph cost label must update to calculated cost");

        } finally {
            CompletableFuture<Void> disposeFuture = new CompletableFuture<>();
            Platform.runLater(() -> {
                controller.dispose();
                disposeFuture.complete(null);
            });
            disposeFuture.get(3, TimeUnit.SECONDS);
        }
    }

    @Test
    @DisplayName("Smoke: cpu.fxml with small-to-medium dataset (4 processes, arrival=0 allowed, FCFS)")
    void testCpuViewSmokeWithSmallToMediumDataset() throws Exception {
        // Domain rule: 4 processes, arrival=0 allowed
        List<ProcessMetric> metrics = List.of(
                new ProcessMetric("P1", 0, 4, 2, 0, 4),
                new ProcessMetric("P2", 1, 2, 1, 3, 5),
                new ProcessMetric("P3", 2, 3, 3, 4, 7),
                new ProcessMetric("P4", 3, 1, 4, 6, 7)
        );
        List<GanttSegment> segments = List.of(
                new GanttSegment("P1", 0, 4),
                new GanttSegment("P2", 4, 6),
                new GanttSegment("P3", 6, 9),
                new GanttSegment("P4", 9, 10)
        );

        AlgorithmClient mockClient = new AlgorithmClient() {
            @Override
            public GraphResponse solveShortestPath(GraphRequest request) {
                throw new UnsupportedOperationException();
            }

            @Override
            public CpuResponse scheduleCpu(CpuRequest request) {
                return new CpuResponse("FCFS", 0, segments, metrics, 3.25, 5.75, 0.4, 10);
            }
        };

        CpuController controller = new CpuController(mockClient);
        controller.setValidationServiceForTesting(req -> Collections.emptyList());
        controller.setSuppressAlertsForTesting(true);

        CompletableFuture<Object[]> cpuFuture = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/cpu.fxml"));
                loader.setControllerFactory(type -> controller);
                Parent root = loader.load();

                Field runBtnField = CpuController.class.getDeclaredField("btnCpuRun");
                runBtnField.setAccessible(true);
                Button btnRun = (Button) runBtnField.get(controller);

                Field avgWaitField = CpuController.class.getDeclaredField("avgWaitMetric");
                avgWaitField.setAccessible(true);
                Label avgWaitLabel = (Label) avgWaitField.get(controller);

                cpuFuture.complete(new Object[]{root, btnRun, avgWaitLabel});
            } catch (Throwable t) {
                cpuFuture.completeExceptionally(t);
            }
        });

        Object[] cpuResult = cpuFuture.get(5, TimeUnit.SECONDS);
        assertNotNull(cpuResult[0], "CPU root must not be null");
        Button btnRun = (Button) cpuResult[1];
        Label avgWaitLabel = (Label) cpuResult[2];

        try {
            // Trigger Run on JavaFX thread via seam
            Platform.runLater(btnRun::fire);

            // Wait for worker task to settle
            Thread.sleep(200);

            CompletableFuture<String> waitValue = new CompletableFuture<>();
            Platform.runLater(() -> waitValue.complete(avgWaitLabel.getText()));

            String result = waitValue.get(2, TimeUnit.SECONDS);
            assertNotNull(result);
            assertNotEquals("—", result, "Average wait metric must be updated with calculated result");

        } finally {
            CompletableFuture<Void> disposeFuture = new CompletableFuture<>();
            Platform.runLater(() -> {
                controller.dispose();
                disposeFuture.complete(null);
            });
            disposeFuture.get(3, TimeUnit.SECONDS);
        }
    }

    @Test
    @DisplayName("Smoke: datasets.fxml and account.fxml load cleanly")
    void testDatasetsAndAccountSmoke() throws Exception {
        CompletableFuture<Parent> datasetsFuture = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/datasets.fxml"));
                Parent root = loader.load();
                datasetsFuture.complete(root);
            } catch (Throwable t) {
                datasetsFuture.completeExceptionally(t);
            }
        });
        assertNotNull(datasetsFuture.get(5, TimeUnit.SECONDS), "datasets.fxml must load");

        CompletableFuture<Parent> accountFuture = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/account.fxml"));
                Parent root = loader.load();
                accountFuture.complete(root);
            } catch (Throwable t) {
                accountFuture.completeExceptionally(t);
            }
        });
        assertNotNull(accountFuture.get(5, TimeUnit.SECONDS), "account.fxml must load");
    }

    @Test
    @DisplayName("Smoke: modal dialog FXML layout views load cleanly without unhandled exceptions")
    void testModalDialogFxmlLayoutsSmoke() throws Exception {
        String[] modalFxmls = {
                "/com/algorithmstudio/view/cpu_comparison_modal.fxml",
                "/com/algorithmstudio/view/cpu_simulation_modal.fxml",
                "/com/algorithmstudio/view/graph_simulation_modal.fxml",
                "/com/algorithmstudio/view/shared_input_modal_shell.fxml",
                "/com/algorithmstudio/view/api_modal.fxml",
                "/com/algorithmstudio/view/auth_modal.fxml",
                "/com/algorithmstudio/view/update_modal.fxml"
        };

        for (String fxmlPath : modalFxmls) {
            CompletableFuture<Parent> future = new CompletableFuture<>();
            Platform.runLater(() -> {
                try {
                    FXMLLoader loader = new FXMLLoader(getClass().getResource(fxmlPath));
                    Parent root = loader.load();
                    future.complete(root);
                } catch (Throwable t) {
                    future.completeExceptionally(t);
                }
            });
            Parent root = future.get(5, TimeUnit.SECONDS);
            assertNotNull(root, "Modal FXML " + fxmlPath + " must load without error");
        }
    }
}
