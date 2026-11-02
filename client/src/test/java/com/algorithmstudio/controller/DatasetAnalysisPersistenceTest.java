package com.algorithmstudio.controller;

import com.algorithmstudio.model.*;
import com.algorithmstudio.protocol.dto.dataset.*;
import com.algorithmstudio.service.AlgorithmClient;
import com.algorithmstudio.service.input.*;
import com.algorithmstudio.service.remote.RemoteDatasetClient;
import com.algorithmstudio.service.remote.DatasetSessionTestSupport;
import com.google.gson.JsonParser;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class DatasetAnalysisPersistenceTest {
    @TempDir Path files;
    private final List<Runnable> cleanup = new ArrayList<>();
    private final AtomicBoolean failSolve = new AtomicBoolean();
    private final RecordingClient client = new RecordingClient();
    private final AlgorithmClient algorithms = new AlgorithmClient() {
        public GraphResponse solveShortestPath(GraphRequest request) {
            if (failSolve.get()) throw new IllegalArgumentException("Solve failed");
            return new GraphResponse(request.getAlgorithm(), request.getNodes(), request.getEdges(),
                    request.getSource(), request.getDestination(), List.of(), -1);
        }
        public CpuResponse scheduleCpu(CpuRequest request) {
            if (failSolve.get()) throw new IllegalArgumentException("Schedule failed");
            return new CpuResponse(request.getAlgorithm(), request.getQuantum(), List.of(), List.of(), 0, 0, 0, 0);
        }
    };

    @BeforeAll static void startFx() {
        try { Platform.startup(() -> {}); } catch (IllegalStateException ignored) {}
        Platform.setImplicitExit(false);
    }

    @BeforeEach void authenticate() throws Exception { fx(() -> DatasetSessionTestSupport.authenticate("owner")); }

    private static void fx(Runnable action) throws Exception {
        CompletableFuture<Void> done = new CompletableFuture<>();
        Platform.runLater(() -> {
            try { action.run(); done.complete(null); }
            catch (Throwable failure) { done.completeExceptionally(failure); }
        });
        done.get(8, TimeUnit.SECONDS);
    }

    @AfterEach void dispose() throws Exception {
        fx(() -> { cleanup.forEach(Runnable::run); DatasetSessionTestSupport.authenticate(null); });
    }

    private GraphController graph() throws Exception {
        AtomicReference<GraphController> result = new AtomicReference<>();
        fx(() -> {
            try {
                GraphController controller = new GraphController();
                controller.setSuppressAlertsForTesting(true);
                controller.setAlgorithmClientForTesting(algorithms);
                controller.setValidationServiceForTesting(new GraphInputValidator());
                controller.setDatasetClient(client);
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/graph.fxml"));
                loader.setControllerFactory(type -> controller);
                new Scene(loader.load(), 1180, 650);
                controller.cancelPendingTasks();
                cleanup.add(controller::dispose);
                result.set(controller);
            } catch (Exception failure) { throw new RuntimeException(failure); }
        });
        return result.get();
    }

    private CpuController cpu() throws Exception {
        AtomicReference<CpuController> result = new AtomicReference<>();
        fx(() -> {
            try {
                CpuController controller = new CpuController(algorithms, client);
                controller.setSuppressAlertsForTesting(true);
                controller.setValidationServiceForTesting(request -> List.of());
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/cpu.fxml"));
                loader.setControllerFactory(type -> controller);
                new Scene(loader.load(), 1180, 650);
                controller.cancelPendingTasks();
                cleanup.add(controller::dispose);
                result.set(controller);
            } catch (Exception failure) { throw new RuntimeException(failure); }
        });
        return result.get();
    }

    private static DatasetDetailDto detail(String type, String canonical, Map<String, Object> config) {
        return new DatasetDetailDto(type + "-dataset", "owner", "alice", true, type,
                "Saved dataset", "Keep description", "PRIVATE", 1, 0, "now", "now", canonical, config);
    }

    private DatasetDetailDto saved() throws Exception {
        DatasetDetailDto value = client.saved.poll(8, TimeUnit.SECONDS);
        assertNotNull(value, "Successful explicit analysis must send a dataset update");
        fx(() -> {});
        return value;
    }

    @Test void graphImportsXmlThenAnalysisPersistsAndFreshControllerRestoresIt() throws Exception {
        GraphController controller = graph();
        String initial = controller.getCanonicalPayload();
        String xml = "<graph><nodes>";
        for (char node = 'A'; node <= 'L'; node++) xml += "<node>" + node + "</node>";
        xml += "</nodes><edges>";
        for (char node = 'A'; node < 'L'; node++) xml += "<edge source=\"" + node + "\" target=\"" + (char)(node + 1) + "\" weight=\"9\"/>";
        xml += "</edges></graph>";
        Path file = files.resolve("graph.xml");
        Files.writeString(file, xml);
        GraphInputParser parser = new GraphInputParser();
        String imported = parser.canonical(parser.parse(InputSupport.readFile(file), "XML", "A*", "Directed", "B", "L"));
        fx(() -> {
            controller.loadDataset(detail("GRAPH", initial, Map.of("source", "A", "destination", "L")));
            assertTrue(client.requests.isEmpty(), "Loading must not save automatically");
            try {
                var payload = GraphController.class.getDeclaredField("graphPayload");
                payload.setAccessible(true);
                payload.set(controller, imported);
            } catch (Exception failure) { throw new RuntimeException(failure); }
            controller.getSourceNode().setText("B");
            controller.getGraphMode().setValue("Directed");
            controller.getGraphAlgorithm().setValue("A*");
            controller.triggerRun();
        });
        DatasetDetailDto persisted = saved();
        assertEquals(JsonParser.parseString(imported), JsonParser.parseString(persisted.getCanonicalData()));
        assertEquals("Saved dataset", persisted.getTitle());
        assertEquals("Keep description", persisted.getDescription());
        assertEquals("PRIVATE", persisted.getVisibility());
        assertEquals(1, client.requests.get(0).getVersion());
        GraphController restored = graph();
        fx(() -> {
            restored.loadDataset(persisted);
            assertEquals("B", restored.getSourceNode().getText());
            assertEquals("L", restored.getDestinationNode().getText());
            assertEquals("A*", restored.getGraphAlgorithm().getValue());
            assertEquals("Directed", restored.getGraphMode().getValue());
            restored.getSourceNode().setText("C");
            restored.triggerRun();
        });
        assertEquals(3, saved().getVersion());
        assertEquals(2, client.requests.get(1).getVersion(), "Next update must use returned server version");
    }

    @Test void cpuImportsXmlThenAnalysisPersistsAndFreshControllerRestoresMlfq() throws Exception {
        CpuController controller = cpu();
        String xml = "<cpu><processes><process name=\"P1\" arrival=\"0\" burst=\"8\" priority=\"2\"/>"
                + "<process name=\"P2\" arrival=\"1\" burst=\"4\" priority=\"1\"/>"
                + "<process name=\"P3\" arrival=\"2\" burst=\"6\" priority=\"3\"/>"
                + "<process name=\"P4\" arrival=\"3\" burst=\"2\" priority=\"4\"/></processes></cpu>";
        Path file = files.resolve("cpu.xml");
        Files.writeString(file, xml);
        CpuInputParser parser = new CpuInputParser();
        String imported = parser.canonical(parser.parse(InputSupport.readFile(file), "XML", "MLFQ", "7", "Lower number = higher priority"));
        fx(() -> {
            controller.loadDataset(detail("CPU", controller.getCanonicalPayload(), Map.of("algorithm", "FCFS")));
            assertTrue(client.requests.isEmpty(), "Loading must not save automatically");
            controller.simulateApplyModal(imported, false);
            controller.selectAlgorithm("MLFQ");
            controller.getTxtQuantum().setText("7");
            controller.getTxtMlfqQ0().setText("1");
            controller.getTxtMlfqQ1().setText("3");
            controller.getTxtMlfqQ2().setText("6");
            controller.getTxtMlfqBoost().setText("15");
            controller.triggerRun();
        });
        DatasetDetailDto persisted = saved();
        assertEquals(JsonParser.parseString(imported), JsonParser.parseString(persisted.getCanonicalData()));
        CpuController restored = cpu();
        fx(() -> {
            restored.loadDataset(persisted);
            assertEquals("MLFQ", restored.getSelectedAlgorithm());
            assertEquals("7", restored.getTxtQuantum().getText());
            assertEquals("1", restored.getTxtMlfqQ0().getText());
            assertEquals("3", restored.getTxtMlfqQ1().getText());
            assertEquals("6", restored.getTxtMlfqQ2().getText());
            assertEquals("15", restored.getTxtMlfqBoost().getText());
            restored.selectAlgorithm("RR");
            restored.getTxtQuantum().setText("5");
            restored.triggerRun();
        });
        DatasetDetailDto rr = saved();
        assertEquals(3, rr.getVersion());
        assertEquals("RR", rr.getConfigMetadata().get("algorithm"));
        assertEquals(5, rr.getConfigMetadata().get("quantum"));
    }

    @Test void failedAnalysisDoesNotUpdateEitherDataset() throws Exception {
        GraphController graph = graph();
        CpuController cpu = cpu();
        AtomicReference<Future<?>> graphTask = new AtomicReference<>(), cpuTask = new AtomicReference<>();
        fx(() -> {
            graph.loadDataset(detail("GRAPH", graph.getCanonicalPayload(), Map.of("source", "A", "destination", "L")));
            cpu.loadDataset(detail("CPU", cpu.getCanonicalPayload(), Map.of("algorithm", "FCFS")));
            failSolve.set(true);
            graph.triggerRun(); graphTask.set(graph.getActiveTask());
            cpu.triggerRun(); cpuTask.set(cpu.getActiveTask());
        });
        graphTask.get().get(5, TimeUnit.SECONDS);
        cpuTask.get().get(5, TimeUnit.SECONDS);
        fx(() -> assertTrue(client.requests.isEmpty(), "Failed solves must not persist inputs"));
    }

    @Test void loginActionKeepsBothControllersAndRetriesRetainedDraft() throws Exception {
        for (String type : List.of("GRAPH", "CPU")) {
            fx(() -> DatasetSessionTestSupport.authenticate("owner"));
            Object controller = type.equals("GRAPH") ? graph() : cpu();
            AuthenticationHost host = new AuthenticationHost();
            var draft = controller instanceof GraphController graph ? graph.getDatasetCoordinator()
                    : ((CpuController) controller).getDatasetCoordinator();
            CompletableFuture<Void> disconnected = new CompletableFuture<>();
            AtomicReference<String> expected = new AtomicReference<>();
            fx(() -> {
                draft.addStatusListener(state -> {
                    if (state.getStatus() == com.algorithmstudio.service.remote.WorkspaceDatasetCoordinator.SaveStatus.FAILED) disconnected.complete(null);
                });
                client.disconnectOnSave = true;
                if (controller instanceof GraphController graph) {
                    graph.setMainController(host);
                    graph.loadDataset(detail("GRAPH", graph.getCanonicalPayload(), Map.of("source", "A", "destination", "L")));
                    graph.getSourceNode().setText("B");
                    expected.set(graph.getCanonicalPayload());
                    graph.triggerRun();
                } else {
                    CpuController cpu = (CpuController) controller;
                    cpu.setMainController(host);
                    cpu.loadDataset(detail("CPU", cpu.getCanonicalPayload(), Map.of("algorithm", "RR", "quantum", 3)));
                    var processes = JsonParser.parseString(cpu.getCanonicalPayload()).getAsJsonArray();
                    processes.get(0).getAsJsonObject().addProperty("burst", 17);
                    cpu.simulateApplyModal(processes.toString(), false);
                    cpu.getTxtQuantum().setText("9");
                    expected.set(cpu.getCanonicalPayload());
                    cpu.triggerRun();
                }
            });
            disconnected.get(8, TimeUnit.SECONDS);
            fx(() -> {
                assertTrue(draft.hasActiveDataset());
                assertTrue(draft.hasUnsavedChanges());
                Button retry = retryButton(controller);
                assertTrue(retry.isVisible());
                assertEquals("Đăng nhập để lưu", retry.getText());
                retry.fire();
                assertEquals(1, host.opened);
                assertEquals(expected.get(), controller instanceof GraphController graph
                        ? graph.getCanonicalPayload() : ((CpuController) controller).getCanonicalPayload());
                DatasetSessionTestSupport.authenticate("owner");
                client.disconnectOnSave = false;
                assertEquals("Thử lại", retry.getText());
                retry.fire();
            });
            DatasetDetailDto saved = saved();
            assertEquals(JsonParser.parseString(expected.get()), JsonParser.parseString(saved.getCanonicalData()));
            assertFalse(draft.hasUnsavedChanges());
            int count = client.requests.size();
            assertEquals(client.requests.get(count - 2).getIdempotencyKey(), client.requests.get(count - 1).getIdempotencyKey());
        }
    }

    private static Button retryButton(Object controller) {
        try {
            var field = controller.getClass().getDeclaredField("btnDatasetRetry");
            field.setAccessible(true);
            return (Button) field.get(controller);
        } catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
    }

    private static class AuthenticationHost extends MainController {
        int opened;
        @Override public void openAuthModal(String tab) { assertEquals("login", tab); opened++; }
    }

    private static class RecordingClient extends RemoteDatasetClient {
        final List<DatasetUpdateRequestDto> requests = new CopyOnWriteArrayList<>();
        final BlockingQueue<DatasetDetailDto> saved = new LinkedBlockingQueue<>();
        boolean disconnectOnSave;
        public CompletableFuture<DatasetDetailDto> updateAsync(DatasetUpdateRequestDto request) {
            requests.add(request);
            if (disconnectOnSave) {
                DatasetSessionTestSupport.authenticate(null);
                return CompletableFuture.failedFuture(new java.io.IOException("Connection lost"));
            }
            String type = request.getDatasetId().startsWith("GRAPH") ? "GRAPH" : "CPU";
            DatasetDetailDto result = new DatasetDetailDto(request.getDatasetId(), "owner", "alice", true, type,
                    request.getTitle(), request.getDescription(), request.getVisibility(), request.getVersion() + 1,
                    0, "now", "now", request.getCanonicalData(), request.getConfigMetadata());
            saved.add(result);
            return CompletableFuture.completedFuture(result);
        }
    }
}
