package com.algorithmstudio;

import com.algorithmstudio.component.GraphCanvas;
import com.algorithmstudio.component.GraphReplayCanvas;
import com.algorithmstudio.controller.*;
import com.algorithmstudio.model.*;
import com.algorithmstudio.service.AlgorithmClient;
import com.algorithmstudio.service.DemoAlgorithmAdapter;
import com.algorithmstudio.service.graph.*;
import com.algorithmstudio.service.graph.replay.GraphReplaySession;
import com.algorithmstudio.service.graph.replay.GraphReplayState;
import com.algorithmstudio.util.AppState;
import com.algorithmstudio.util.ThemeManager;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.embed.swing.SwingFXUtils;
import javafx.event.Event;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.image.WritableImage;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import javafx.stage.WindowEvent;

import javax.imageio.ImageIO;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

/**
 * Task SIM-GRAPH-04 Verification Runner: Medium-and-below QA, lifecycle, uncovered cases,
 * independent hand answers, UI validation, and selective offscreen screenshot capture.
 */
public final class GraphSimulationQa04Runner extends Application {

    private static int checks = 0;
    private static final Path SCREENSHOT_DIR = Paths.get("docs", "ui", "screenshots", "graph-simulation");

    private Stage window;
    private Scene scene;
    private MainController main;
    private GraphController graph;

    // Fixture 1: 10 arbitrary nodes, 12 edges, 2 non-isolated components, parallel & opposite edges,
    // self-loop, and zero-weight edge (wMin = 0).
    public static final List<String> FIXTURE1_NODES = List.of(
            "N_alpha", "N_beta", "N_gamma", "N_delta", "N_eps",
            "N_zeta", "N_eta", "N_theta", "N_iota", "N_kappa"
    );

    public static final List<Object[]> FIXTURE1_EDGES = List.of(
            new Object[]{"N_alpha", "N_beta", 10}, // edge 0: parallel expensive
            new Object[]{"N_alpha", "N_beta", 4},  // edge 1: parallel cheap (optimal)
            new Object[]{"N_beta", "N_alpha", 6},  // edge 2: opposite edge
            new Object[]{"N_beta", "N_beta", 2},   // edge 3: self-loop
            new Object[]{"N_beta", "N_gamma", 0},  // edge 4: zero-weight edge (wMin = 0)
            new Object[]{"N_gamma", "N_delta", 3}, // edge 5
            new Object[]{"N_delta", "N_eps", 2},   // edge 6
            new Object[]{"N_alpha", "N_gamma", 8}, // edge 7: alternate branch
            // Component 2 (non-isolated vertices, but disconnected from Component 1):
            new Object[]{"N_zeta", "N_eta", 5},    // edge 8
            new Object[]{"N_eta", "N_theta", 2},   // edge 9
            new Object[]{"N_theta", "N_iota", 3},  // edge 10
            new Object[]{"N_iota", "N_kappa", 4}   // edge 11
    );

    public static String getFixture1Json() {
        return """
                {
                  "nodes": ["N_alpha", "N_beta", "N_gamma", "N_delta", "N_eps", "N_zeta", "N_eta", "N_theta", "N_iota", "N_kappa"],
                  "edges": [
                    ["N_alpha", "N_beta", 10],
                    ["N_alpha", "N_beta", 4],
                    ["N_beta", "N_alpha", 6],
                    ["N_beta", "N_beta", 2],
                    ["N_beta", "N_gamma", 0],
                    ["N_gamma", "N_delta", 3],
                    ["N_delta", "N_eps", 2],
                    ["N_alpha", "N_gamma", 8],
                    ["N_zeta", "N_eta", 5],
                    ["N_eta", "N_theta", 2],
                    ["N_theta", "N_iota", 3],
                    ["N_iota", "N_kappa", 4]
                  ]
                }
                """;
    }

    public static void main(String[] args) {
        try {
            System.out.println("=== PART 1: FUNCTIONAL & ALGORITHMIC QA (HAND-CALCULATED FIXTURES) ===");
            runFunctionalSuite();
            System.out.println("Functional QA checks passed. Starting UI & Lifecycle suite...");
            Application.launch(GraphSimulationQa04Runner.class, args);
        } catch (Throwable t) {
            t.printStackTrace();
            System.exit(1);
        }
    }

    private static void check(boolean condition, String description) {
        checks++;
        if (!condition) {
            throw new AssertionError("SIM-GRAPH-04 QA Assertion Failed: " + description);
        }
    }

    // =========================================================================
    // PART 1: PURE FUNCTIONAL & ALGORITHMIC VERIFICATION
    // =========================================================================

    public static void runFunctionalSuite() {
        GraphShortestPathEngine engine = new GraphShortestPathEngine();
        DemoAlgorithmAdapter adapter = new DemoAlgorithmAdapter();

        // 1. Forward query on Component 1: N_alpha -> N_delta
        // Hand calculation: N_alpha --(edge 1: 4)--> N_beta --(edge 4: 0)--> N_gamma --(edge 5: 3)--> N_delta
        // Total cost = 4 + 0 + 3 = 7. Path = [N_alpha, N_beta, N_gamma, N_delta], pathEdgeIds = [1, 4, 5].
        for (String alg : List.of("Dijkstra", "A*")) {
            for (String mode : List.of("Directed", "Undirected")) {
                GraphSolveResult res = engine.solve(alg, mode, "N_alpha", "N_delta", FIXTURE1_NODES, FIXTURE1_EDGES);
                check(res.isFound(), alg + " " + mode + " found path N_alpha -> N_delta");
                check(res.totalCost() == 7L, alg + " " + mode + " optimal cost is 7");
                check(res.getIntTotalCost() == 7, alg + " " + mode + " int total cost is 7");
                check(res.path().equals(List.of("N_alpha", "N_beta", "N_gamma", "N_delta")), alg + " " + mode + " path vertices");
                check(res.pathEdgeIds().equals(List.of(1, 4, 5)), alg + " " + mode + " pathEdgeIds chooses edge 1 (cost 4) not edge 0 (cost 10)");

                // Verify trace matches normal solve
                GraphTrace trace = engine.solveWithTrace(alg, mode, "N_alpha", "N_delta", FIXTURE1_NODES, FIXTURE1_EDGES);
                check(trace.solveResult().totalCost() == 7L, alg + " " + mode + " trace solve result cost 7");
                check(trace.getLastFrame().type() == GraphTraceFrameType.COMPLETE, alg + " " + mode + " final frame is COMPLETE");
                check(trace.getLastFrame().totalCostSoFar() == 7L, alg + " " + mode + " final frame cost 7");
                check(trace.getLastFrame().reconstructedEdgeIds().equals(List.of(1, 4, 5)), alg + " " + mode + " reconstructedEdgeIds is [1, 4, 5]");

                if ("A*".equals(alg)) {
                    // wMin = 0 check and explanation verification
                    check(res.heuristicMinWeight() == 0L, "A* wMin is 0 due to 0-weight edge");
                    GraphTraceFrame prepFrame = trace.frames().get(1);
                    check(prepFrame.type() == GraphTraceFrameType.PREPARE_HEURISTIC, "A* frame 1 is PREPARE_HEURISTIC");
                    check(prepFrame.explanation().contains("wMin = 0: heuristic h = 0"), "A* explains wMin = 0 and h = 0");
                }
            }
        }

        // 2. Reverse query: N_delta -> N_alpha
        // In Directed: N_delta has no outgoing edge back to N_gamma/N_beta/N_alpha -> NO_PATH (cost -1).
        // In Undirected: N_delta --(5: 3)--> N_gamma --(4: 0)--> N_beta --(1: 4)--> N_alpha -> cost 7.
        for (String alg : List.of("Dijkstra", "A*")) {
            // Directed reverse query
            GraphSolveResult resDir = engine.solve(alg, "Directed", "N_delta", "N_alpha", FIXTURE1_NODES, FIXTURE1_EDGES);
            check(resDir.status() == GraphSolveStatus.NO_PATH, alg + " Directed reverse query status NO_PATH");
            check(resDir.totalCost() == -1L, alg + " Directed reverse query cost -1");
            check(resDir.getIntTotalCost() == -1, alg + " Directed reverse query getIntTotalCost -1");
            check(resDir.path().isEmpty(), alg + " Directed reverse query path is empty");
            check(resDir.pathEdgeIds().isEmpty(), alg + " Directed reverse query pathEdgeIds is empty");

            GraphTrace traceDir = engine.solveWithTrace(alg, "Directed", "N_delta", "N_alpha", FIXTURE1_NODES, FIXTURE1_EDGES);
            check(traceDir.getLastFrame().type() == GraphTraceFrameType.NO_PATH, alg + " Directed reverse trace final frame NO_PATH");
            if ("A*".equals(alg)) {
                // A* detects in PREPARE_HEURISTIC that source N_delta cannot reach goal N_alpha!
                check(traceDir.frames().size() == 3, "A* Directed reverse exits in 3 frames (INITIAL -> PREP -> NO_PATH)");
            }

            // Undirected reverse query
            GraphSolveResult resUndir = engine.solve(alg, "Undirected", "N_delta", "N_alpha", FIXTURE1_NODES, FIXTURE1_EDGES);
            check(resUndir.isFound(), alg + " Undirected reverse query found");
            check(resUndir.totalCost() == 7L, alg + " Undirected reverse query cost 7");
            check(resUndir.path().equals(List.of("N_delta", "N_gamma", "N_beta", "N_alpha")), alg + " Undirected reverse path");
            check(resUndir.pathEdgeIds().equals(List.of(5, 4, 1)), alg + " Undirected reverse pathEdgeIds [5, 4, 1]");
        }

        // 3. Opposite edges contrast: N_beta -> N_alpha
        // In Directed: uses edge 2 (weight 6) -> cost 6.
        // In Undirected: uses edge 1 (weight 4) -> cost 4.
        GraphSolveResult dirBetaAlpha = engine.solve("Dijkstra", "Directed", "N_beta", "N_alpha", FIXTURE1_NODES, FIXTURE1_EDGES);
        check(dirBetaAlpha.totalCost() == 6L && dirBetaAlpha.pathEdgeIds().equals(List.of(2)), "Directed N_beta -> N_alpha uses edge 2 (weight 6)");

        GraphSolveResult undirBetaAlpha = engine.solve("Dijkstra", "Undirected", "N_beta", "N_alpha", FIXTURE1_NODES, FIXTURE1_EDGES);
        check(undirBetaAlpha.totalCost() == 4L && undirBetaAlpha.pathEdgeIds().equals(List.of(1)), "Undirected N_beta -> N_alpha uses edge 1 (weight 4)");

        // 4. Two non-isolated components cross-query: N_alpha -> N_kappa
        for (String mode : List.of("Directed", "Undirected")) {
            for (String alg : List.of("Dijkstra", "A*")) {
                GraphSolveResult res = engine.solve(alg, mode, "N_alpha", "N_kappa", FIXTURE1_NODES, FIXTURE1_EDGES);
                check(res.status() == GraphSolveStatus.NO_PATH, alg + " " + mode + " cross-component status NO_PATH");
                check(res.totalCost() == -1L && res.getIntTotalCost() == -1, alg + " " + mode + " cross-component cost -1");
            }
        }

        // 5. Source == Destination: N_alpha -> N_alpha
        for (String alg : List.of("Dijkstra", "A*")) {
            GraphSolveResult res = engine.solve(alg, "Directed", "N_alpha", "N_alpha", FIXTURE1_NODES, FIXTURE1_EDGES);
            check(res.isFound() && res.totalCost() == 0L, alg + " source==destination found cost 0");
            check(res.path().equals(List.of("N_alpha")) && res.pathEdgeIds().isEmpty(), alg + " source==destination path [N_alpha]");
            GraphTrace trace = engine.solveWithTrace(alg, "Directed", "N_alpha", "N_alpha", FIXTURE1_NODES, FIXTURE1_EDGES);
            check(trace.frames().size() == 2, alg + " source==destination trace has exactly 2 frames (INITIAL -> COMPLETE)");
            check(trace.getLastFrame().type() == GraphTraceFrameType.COMPLETE, alg + " source==destination final is COMPLETE");
        }

        // 6. Self-loop inspection verification
        GraphTrace traceWithLoop = engine.solveWithTrace("Dijkstra", "Directed", "N_beta", "N_gamma", FIXTURE1_NODES, FIXTURE1_EDGES);
        boolean loopInspected = traceWithLoop.frames().stream()
                .anyMatch(f -> f.type() == GraphTraceFrameType.INSPECT_EDGE
                        && f.decision() == GraphEdgeDecision.SELF_LOOP
                        && f.currentEdge() != null && f.currentEdge().id() == 3);
        check(loopInspected, "Self-loop edge 3 is inspected with decision SELF_LOOP and does not loop infinitely");

        // 7. Integer cost overflow on few large edges
        List<Object[]> overflowEdges = List.of(
                new Object[]{"N_alpha", "N_beta", 1500000000},
                new Object[]{"N_beta", "N_gamma", 1500000000},
                new Object[]{"N_gamma", "N_delta", 1},
                new Object[]{"N_delta", "N_eps", 1},
                new Object[]{"N_eps", "N_zeta", 1},
                new Object[]{"N_zeta", "N_eta", 1},
                new Object[]{"N_eta", "N_theta", 1},
                new Object[]{"N_theta", "N_iota", 1},
                new Object[]{"N_iota", "N_kappa", 1}
        );
        GraphSolveResult overflowRes = engine.solve("Dijkstra", "Directed", "N_alpha", "N_gamma", FIXTURE1_NODES, overflowEdges);
        check(overflowRes.totalCost() == 3000000000L, "Overflow fixture 64-bit cost computed correctly as 3,000,000,000");
        boolean overflowCaught = false;
        try {
            overflowRes.getIntTotalCost();
        } catch (ArithmeticException ex) {
            overflowCaught = true;
            check(ex.getMessage().contains("vượt phạm vi hỗ trợ"), "ArithmeticException guidance message on int overflow");
        }
        check(overflowCaught, "getIntTotalCost() rejects > Integer.MAX_VALUE with ArithmeticException");

        boolean solveWithTraceOverflowCaught = false;
        try {
            engine.solveWithTrace("Dijkstra", "Directed", "N_alpha", "N_gamma", FIXTURE1_NODES, overflowEdges);
        } catch (ArithmeticException ex) {
            solveWithTraceOverflowCaught = true;
        }
        check(solveWithTraceOverflowCaught, "solveWithTrace rejects cost > Integer.MAX_VALUE with ArithmeticException");

        // 8. Pre-allocation budget guards & injected low frame cap
        List<String> tooManyNodes = new ArrayList<>();
        for (int i = 0; i < 41; i++) tooManyNodes.add("V" + i);
        boolean maxNodesCaught = false;
        try {
            engine.solveWithTrace("Dijkstra", "Directed", "V0", "V1", tooManyNodes, List.<Object[]>of(new Object[]{"V0", "V1", 1}));
        } catch (IllegalArgumentException ex) {
            maxNodesCaught = true;
            check(ex.getMessage().contains("40 đỉnh"), "Guardrail guidance message for >40 nodes");
        }
        check(maxNodesCaught, "Guardrail rejects > 40 vertices before allocation");

        List<Object[]> tooManyEdges = new ArrayList<>();
        for (int i = 0; i < 121; i++) tooManyEdges.add(new Object[]{"N_alpha", "N_beta", 1});
        boolean maxEdgesCaught = false;
        try {
            engine.solveWithTrace("Dijkstra", "Directed", "N_alpha", "N_beta", FIXTURE1_NODES, tooManyEdges);
        } catch (IllegalArgumentException ex) {
            maxEdgesCaught = true;
            check(ex.getMessage().contains("120 cạnh"), "Guardrail guidance message for >120 edges");
        }
        check(maxEdgesCaught, "Guardrail rejects > 120 edges before allocation");

        // Injected low frame cap: 3 frames on fixture requiring ~15 frames
        boolean frameCapCaught = false;
        try {
            engine.solveWithTrace("Dijkstra", "Directed", "N_alpha", "N_delta", FIXTURE1_NODES, FIXTURE1_EDGES,
                    new GraphTraceOptions(40, 120, 3));
        } catch (GraphTraceLimitExceededException ex) {
            frameCapCaught = true;
            check(ex.getMessage().contains("3 frames"), "Frame cap message cites 3 frames limit");
        }
        check(frameCapCaught, "Low frame cap throws GraphTraceLimitExceededException without emitting false COMPLETE");

        // 9. Thread interruption cancellation checkpoint
        Thread.currentThread().interrupt();
        boolean interruptedCaught = false;
        try {
            engine.solveWithTrace("Dijkstra", "Directed", "N_alpha", "N_delta", FIXTURE1_NODES, FIXTURE1_EDGES);
        } catch (CancellationException ex) {
            interruptedCaught = true;
        } finally {
            Thread.interrupted(); // clear interrupted status
        }
        check(interruptedCaught, "Engine throws CancellationException when thread is interrupted");
    }

    // =========================================================================
    // PART 2: UI, LIFECYCLE & VISUAL QA (JAVAFX APPLICATION THREAD)
    // =========================================================================

    @Override
    public void start(Stage stage) {
        Platform.setImplicitExit(false);
        this.window = stage;
        new Thread(() -> {
            try {
                Files.createDirectories(SCREENSHOT_DIR);
                System.out.println("=== PART 2: UI & LIFECYCLE QA ===");
                runUiLifecycleSuite();
                Platform.runLater(window::close);
                System.out.println("GRAPH_SIMULATION_QA04_PASS checks=" + checks);
                Platform.exit();
                System.exit(0);
            } catch (Throwable t) {
                t.printStackTrace();
                Platform.runLater(window::close);
                System.exit(1);
            }
        }, "qa04-ui-lifecycle-thread").start();
    }

    private void resizeSceneExact(int targetW, int targetH) throws Exception {
        fx(() -> {
            double dw = window.getWidth() - scene.getWidth();
            double dh = window.getHeight() - scene.getHeight();
            window.setWidth(targetW + dw);
            window.setHeight(targetH + dh);
        });
        await(() -> Math.abs(scene.getWidth() - targetW) < 1.0 && Math.abs(scene.getHeight() - targetH) < 1.0);
    }

    private void runUiLifecycleSuite() throws Exception {
        // Setup App Shell
        fx(() -> {
            try {
                AppState.getInstance().setCurrentUser(AppState.getInstance().findUser("demo"));
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/main.fxml"));
                scene = new Scene(loader.load(), 1366, 768);
                main = loader.getController();
                ThemeManager.setScene(scene);
                ThemeManager.applyTheme("light");
                window.setScene(scene);
                window.show();
                AppState.getInstance().navigateTo("graph");
                graph = (GraphController) main.getController("graph");
            } catch (Exception ex) {
                throw new RuntimeException(ex);
            }
        });

        resizeSceneExact(1366, 768);
        await(() -> graph != null && !graph.isBusy());

        // Baseline main results
        String[] baseline = new String[3];
        fx(() -> {
            baseline[0] = graph.getGraphPayload();
            baseline[1] = graph.getResultCost().getText();
            baseline[2] = graph.getResultPath().getText();
        });
        String baselinePayload = baseline[0];
        String baselineCost = baseline[1];
        String baselinePath = baseline[2];

        // ---------------------------------------------------------------------
        // 1. Error state handling & Footer controls disabled
        // ---------------------------------------------------------------------
        System.out.println("--> Testing error states for invalid inputs");
        // 1a. Negative edge weight
        String badNegativePayload = """
                {"nodes":["A","B","C","D","E","F","G","H","I","J"],
                 "edges":[["A","B",-5],["B","C",1],["C","D",1],["D","E",1],["E","F",1],["F","G",1],["G","H",1],["H","I",1],["I","J",1]]}
                """;
        testErrorScenario(badNegativePayload, "Dijkstra", "Undirected", "A", "J", "không âm");

        // 1b. Missing source
        String badSourcePayload = """
                {"nodes":["A","B","C","D","E","F","G","H","I","J"],
                 "edges":[["A","B",1],["B","C",1],["C","D",1],["D","E",1],["E","F",1],["F","G",1],["G","H",1],["H","I",1],["I","J",1]]}
                """;
        testErrorScenario(badSourcePayload, "Dijkstra", "Undirected", "GhostNode", "J", "Nguồn không tồn tại");

        // 1c. Missing endpoint in edges
        String badEndpointPayload = """
                {"nodes":["A","B","C","D","E","F","G","H","I","J"],
                 "edges":[["A","GhostTarget",1],["B","C",1],["C","D",1],["D","E",1],["E","F",1],["F","G",1],["G","H",1],["H","I",1],["I","J",1]]}
                """;
        testErrorScenario(badEndpointPayload, "Dijkstra", "Undirected", "A", "J", "đỉnh lạ");

        // 1d. Fewer than 10 nodes
        String badMin10Payload = """
                {"nodes":["A","B","C","D","E"],
                 "edges":[["A","B",1],["B","C",1],["C","D",1],["D","E",1]]}
                """;
        testErrorScenario(badMin10Payload, "Dijkstra", "Undirected", "A", "E", "10 đỉnh");

        // 1e. Integer cost overflow (> Integer.MAX_VALUE)
        String overflowPayload = """
                {"nodes":["N1","N2","N3","N4","N5","N6","N7","N8","N9","N10"],
                 "edges":[["N1","N2",1500000000],["N2","N3",1500000000],["N3","N4",1],["N4","N5",1],["N5","N6",1],["N6","N7",1],["N7","N8",1],["N8","N9",1],["N9","N10",1]]}
                """;
        testErrorScenario(overflowPayload, "Dijkstra", "Undirected", "N1", "N3", "vượt phạm vi hỗ trợ");

        // 1f. Reopen with valid graph after errors restores READY state cleanly
        System.out.println("--> Testing valid reopen after errors");
        GraphSimulationSnapshot validSnap = new GraphSimulationSnapshot(baselinePayload, "Dijkstra", "Undirected", "A", "L");
        // Owner addition: actual trace budget failure through the production worker/error view.
        fx(() -> {
            var m = main.openGraphSimulationModal(graph.getBtnGraphSimulate());
            m.setTraceProviderForTesting((request, options) -> new GraphShortestPathEngine()
                    .solveWithTrace(request, new GraphTraceOptions(40, 120, 2)));
            m.startSimulation(validSnap);
        });
        await(() -> main.getGraphSimulationModalController().getErrorView().isVisible());
        fx(() -> {
            var m = main.getGraphSimulationModalController();
            check(m.getSession() == null && m.getBtnPlayPause().isDisabled() && m.getCmbSpeed().isDisabled(),
                    "Budget failure cannot expose a partial playable session");
            check(((Label) scene.lookup("#lblErrorMessage")).getText().contains("giới hạn"),
                    "Budget error explains the guard limit");
            main.closeModal();
            m.setTraceProviderForTesting(null);
        });
        fx(() -> {
            var m = main.openGraphSimulationModal(graph.getBtnGraphSimulate());
            m.startSimulation(validSnap);
        });
        await(() -> main.getGraphSimulationModalController().getSession() != null);
        fx(() -> {
            var m = main.getGraphSimulationModalController();
            check(m.getReadyScrollPane().isVisible(), "Valid reopen shows ready scroll pane");
            check(m.getSession().getCurrentFrameIndex() == 0, "Valid reopen starts at Frame 0");
            check(!m.getBtnPlayPause().isDisabled(), "Play button is enabled in ready state");
            check(!m.getCmbSpeed().isDisabled(), "Speed combo is enabled in ready state");
            main.closeModal();
        });

        // ---------------------------------------------------------------------
        // 2. Controlled provider latch: close during loading & stale callbacks
        // ---------------------------------------------------------------------
        System.out.println("--> Testing controlled provider cancellation & late callbacks");
        var entered1 = new CountDownLatch(1);
        var release1 = new CountDownLatch(1);
        var oldFinished1 = new CountDownLatch(1);
        var workerCalls = new AtomicInteger();

        fx(() -> {
            var modal = main.openGraphSimulationModal(graph.getBtnGraphSimulate());
            modal.setTraceProviderForTesting((req, opts) -> {
                if (workerCalls.incrementAndGet() == 1) {
                    entered1.countDown();
                    while (release1.getCount() > 0) {
                        try { release1.await(); } catch (InterruptedException ignored) {}
                    }
                    oldFinished1.countDown();
                    throw new IllegalStateException("LATE_WORKER_1_ERROR");
                }
                return new GraphShortestPathEngine().solveWithTrace(req, opts);
            });
            modal.startSimulation(validSnap);
            check(modal.getLoadingView().isVisible(), "Modal enters LOADING state");
            check(modal.getCmbSpeed().isDisabled(), "Speed disabled in loading");
        });

        check(entered1.await(5, TimeUnit.SECONDS), "Worker 1 started");
        // Close modal while Worker 1 is in progress
        fx(() -> {
            main.closeModal();
            check(!main.isGraphSimulationModalActive(), "Modal closed during loading");
            // Reopen Session 2 immediately
            main.openGraphSimulationModal(graph.getBtnGraphSimulate());
            main.getGraphSimulationModalController().startSimulation(validSnap);
        });

        // Release old Worker 1 and let it fail
        release1.countDown();
        check(oldFinished1.await(5, TimeUnit.SECONDS), "Old worker 1 released");

        // Wait for Session 2 to reach Ready
        await(() -> main.getGraphSimulationModalController().getSession() != null);
        fx(() -> {
            var m = main.getGraphSimulationModalController();
            check(m.getReadyScrollPane().isVisible(), "Session 2 reached READY; Late old error suppressed");
            check(m.getErrorView() == null || !m.getErrorView().isVisible(), "Error view not triggered by old error");
            main.closeModal();
        });

        // Now test Late-Ready callback suppression (Session 2 finishes late with success after close)
        var entered2 = new CountDownLatch(1);
        var release2 = new CountDownLatch(1);
        var oldFinished2 = new CountDownLatch(1);
        GraphSimulationSnapshot snapAlternative = new GraphSimulationSnapshot(baselinePayload, "A*", "Undirected", "A", "L");

        fx(() -> {
            var modal = main.openGraphSimulationModal(graph.getBtnGraphSimulate());
            modal.setTraceProviderForTesting((req, opts) -> {
                if (workerCalls.incrementAndGet() == 3) { // cycle 2 call
                    entered2.countDown();
                    while (release2.getCount() > 0) {
                        try { release2.await(); } catch (InterruptedException ignored) {}
                    }
                    oldFinished2.countDown();
                    // Returns a valid trace late
                    return new GraphShortestPathEngine().solveWithTrace(req, opts);
                }
                return new GraphShortestPathEngine().solveWithTrace(req, opts);
            });
            modal.startSimulation(validSnap);
        });

        check(entered2.await(5, TimeUnit.SECONDS), "Worker 2 started");
        fx(() -> {
            main.closeModal();
            // Reopen Session 3 (cycle 3) with alternative snapshot (A*)
            var m = main.openGraphSimulationModal(graph.getBtnGraphSimulate());
            m.startSimulation(snapAlternative);
        });

        // Release Worker 2
        release2.countDown();
        check(oldFinished2.await(5, TimeUnit.SECONDS), "Worker 2 released");

        await(() -> main.getGraphSimulationModalController().getSession() != null);
        fx(() -> {
            var m = main.getGraphSimulationModalController();
            check(m.getCurrentSnapshot().getAlgorithm().equals("A*"), "Session 3 retains A* algorithm; Late old Dijkstra trace ignored");
            m.setTraceProviderForTesting(null); // restore default provider
            main.closeModal();
        });

        // ---------------------------------------------------------------------
        // 3. Dismissal Routes & Modal Replacement
        // ---------------------------------------------------------------------
        System.out.println("--> Testing dismissal routes & modal replacement");
        // Route 3a: Header X button
        fx(() -> {
            var m = main.openGraphSimulationModal(graph.getBtnGraphSimulate());
            m.startSimulation(validSnap);
        });
        await(() -> main.getGraphSimulationModalController().getSession() != null);
        fx(() -> {
            var m = main.getGraphSimulationModalController();
            m.getBtnCloseHeader().fire();
            check(!main.isGraphSimulationModalActive(), "Header X button dismissed modal");
        });

        // Route 3b: Footer Close button
        fx(() -> {
            var m = main.openGraphSimulationModal(graph.getBtnGraphSimulate());
            m.startSimulation(validSnap);
        });
        await(() -> main.getGraphSimulationModalController().getSession() != null);
        fx(() -> {
            var m = main.getGraphSimulationModalController();
            m.getBtnModalClose().fire();
            check(!main.isGraphSimulationModalActive(), "Footer Close button dismissed modal");
        });

        // Route 3c: Backdrop click outside modal
        fx(() -> {
            var m = main.openGraphSimulationModal(graph.getBtnGraphSimulate());
            m.startSimulation(validSnap);
        });
        await(() -> main.getGraphSimulationModalController().getSession() != null);
        fx(() -> {
            Node overlay = scene.lookup("#modalOverlay");
            overlay.fireEvent(new MouseEvent(MouseEvent.MOUSE_CLICKED, 10, 10, 10, 10,
                    MouseButton.PRIMARY, 1, false, false, false, false, true, false, false, false, false, false, null));
            check(!main.isGraphSimulationModalActive(), "Backdrop click dismissed modal");
        });

        // Route 3d: Modal Replacement (API modal, Shared Input modal, CPU modal)
        fx(() -> {
            var m = main.openGraphSimulationModal(graph.getBtnGraphSimulate());
            m.startSimulation(validSnap);
        });
        await(() -> main.getGraphSimulationModalController().getSession() != null);
        fx(() -> {
            main.openApiModal();
            check(!main.isGraphSimulationModalActive(), "API modal replaced Graph simulation modal");
            main.closeModal();

            var m = main.openGraphSimulationModal(graph.getBtnGraphSimulate());
            m.startSimulation(validSnap);
        });
        await(() -> main.getGraphSimulationModalController().getSession() != null);
        fx(() -> {
            main.openSharedInputModal("Test Title", "Test Sub", graph.getBtnGraphSimulate());
            check(!main.isGraphSimulationModalActive(), "Shared input modal replaced Graph simulation modal");
            main.closeModal();

            var m = main.openGraphSimulationModal(graph.getBtnGraphSimulate());
            m.startSimulation(validSnap);
        });
        await(() -> main.getGraphSimulationModalController().getSession() != null);
        fx(() -> {
            main.openCpuComparisonModal(graph.getBtnGraphSimulate());
            check(!main.isGraphSimulationModalActive(), "CPU comparison modal replaced Graph simulation modal");
            main.closeModal();

            var m = main.openGraphSimulationModal(graph.getBtnGraphSimulate());
            m.startSimulation(validSnap);
        });
        await(() -> main.getGraphSimulationModalController().getSession() != null);
        fx(() -> {
            main.openCpuSimulationModal(graph.getBtnGraphSimulate());
            check(!main.isGraphSimulationModalActive(), "CPU simulation modal replaced Graph simulation modal");
            main.closeModal();
        });

        // ---------------------------------------------------------------------
        // 4. Focus Trap, Return Focus & Keyboard Navigation
        // ---------------------------------------------------------------------
        System.out.println("--> Testing focus trap, focus return & keyboard navigation");
        fx(() -> {
            graph.getBtnGraphSimulate().requestFocus();
            check(scene.getFocusOwner() == graph.getBtnGraphSimulate(), "btnGraphSimulate originally focused");
            var m = main.openGraphSimulationModal(graph.getBtnGraphSimulate());
            m.startSimulation(validSnap);
        });
        await(() -> main.getGraphSimulationModalController().getSession() != null);
        fx(() -> {
            var m = main.getGraphSimulationModalController();
            // Test Tab key moves focus
            Event.fireEvent(m.getModalRoot(), new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.TAB, false, false, false, false));
            Node focused = scene.getFocusOwner();
            check(focused != null, "Tab key moved focus");
            m.getBtnCloseHeader().requestFocus();
            Event.fireEvent(m.getModalRoot(), new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.TAB, true, false, false, false));
            check(scene.getFocusOwner() == m.getBtnModalClose(), "Shift-Tab wraps inside popup to footer Close");
            Event.fireEvent(m.getModalRoot(), new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.TAB, false, false, false, false));
            check(scene.getFocusOwner() == m.getBtnCloseHeader(), "Tab wraps back to header X inside popup");

            // Test Space key toggles Play/Pause when focus is not on a Button/ComboBox
            m.getReadyScrollPane().requestFocus();
            Event.fireEvent(m.getModalRoot(), new KeyEvent(KeyEvent.KEY_PRESSED, " ", " ", KeyCode.SPACE, false, false, false, false));
            check(m.getSession().getState() == GraphReplayState.PLAYING, "Space shortcut starts playback");
            Event.fireEvent(m.getModalRoot(), new KeyEvent(KeyEvent.KEY_PRESSED, " ", " ", KeyCode.SPACE, false, false, false, false));
            check(m.getSession().getState() == GraphReplayState.PAUSED, "Space shortcut pauses playback");

            // Test Next/Prev stepping
            m.getBtnNext().requestFocus();
            Event.fireEvent(m.getBtnNext(), new KeyEvent(KeyEvent.KEY_PRESSED, " ", " ", KeyCode.SPACE, false, false, false, false));
            Event.fireEvent(m.getBtnNext(), new KeyEvent(KeyEvent.KEY_RELEASED, " ", " ", KeyCode.SPACE, false, false, false, false));
            check(m.getSession().getCurrentFrameIndex() == 1, "Next steps forward to frame 1");
            m.getBtnPrev().requestFocus();
            Event.fireEvent(m.getBtnPrev(), new KeyEvent(KeyEvent.KEY_PRESSED, " ", " ", KeyCode.SPACE, false, false, false, false));
            Event.fireEvent(m.getBtnPrev(), new KeyEvent(KeyEvent.KEY_RELEASED, " ", " ", KeyCode.SPACE, false, false, false, false));
            check(m.getSession().getCurrentFrameIndex() == 0, "Prev steps back to frame 0");

            // Dismiss via Escape and check focus restored to btnGraphSimulate
            Event.fireEvent(m.getModalRoot(), new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE, false, false, false, false));
            check(!main.isGraphSimulationModalActive(), "Escape key dismissed modal");
        });
        await(() -> scene.getFocusOwner() == graph.getBtnGraphSimulate());
        fx(() -> check(scene.getFocusOwner() == graph.getBtnGraphSimulate(), "Focus returned to btnGraphSimulate after modal dismiss"));

        // ---------------------------------------------------------------------
        // 5. Theme change & Scene resize while open
        // ---------------------------------------------------------------------
        System.out.println("--> Testing theme toggling & dynamic responsive resize while open");
        fx(() -> {
            var m = main.openGraphSimulationModal(graph.getBtnGraphSimulate());
            m.startSimulation(validSnap);
        });
        await(() -> main.getGraphSimulationModalController().getSession() != null);
        fx(() -> {
            ThemeManager.applyTheme("dark");
            check(scene.getRoot().getStyleClass().contains("theme-dark"), "Dark theme applied while open");
            ThemeManager.applyTheme("light");
            check(!scene.getRoot().getStyleClass().contains("theme-dark"), "Light theme restored while open");
        });

        // Resize to narrow 940x640 while modal is open
        resizeSceneExact(940, 640);
        fx(() -> {
            var m = main.getGraphSimulationModalController();
            check(Boolean.FALSE.equals(m.getCurrentIsHorizontal()), "Narrow viewport switches to stacked layout (<900px)");
        });

        // Resize back to 1366x768
        resizeSceneExact(1366, 768);
        fx(() -> {
            var m = main.getGraphSimulationModalController();
            check(Boolean.TRUE.equals(m.getCurrentIsHorizontal()), "Standard 1366 viewport switches to side-by-side layout (>=900px)");
            main.closeModal();
        });

        // ---------------------------------------------------------------------
        // 6. Visual QA & Selected Screenshot Evidence Generation
        // ---------------------------------------------------------------------
        System.out.println("--> Generating selective QA04 screenshot evidence");
        // Snapshot Fixture 1 (arbitrary names, directed, parallel edges)
        GraphSimulationSnapshot snapFixture1 = new GraphSimulationSnapshot(getFixture1Json(), "Dijkstra", "Directed", "N_alpha", "N_delta");
        fx(() -> {
            var m = main.openGraphSimulationModal(graph.getBtnGraphSimulate());
            m.startSimulation(snapFixture1);
        });
        await(() -> main.getGraphSimulationModalController().getSession() != null);

        // Step to relaxation frame (UPDATED)
        fx(() -> {
            var m = main.getGraphSimulationModalController();
            while (m.getSession().getCurrentFrame().decision() != GraphEdgeDecision.UPDATED) {
                m.getBtnNext().fire();
            }
            GraphTraceFrame f = m.getSession().getCurrentFrame();
            check(f.decision() == GraphEdgeDecision.UPDATED, "Reached UPDATED relaxation frame");
            captureSceneToFile("graph_simulation_qa04_arbitrary_updated.png");

            // Jump to COMPLETE frame
            m.getSession().jumpToFrame(m.getSession().getFrameCount() - 1);
            m.updateView(m.getSession().getCurrentFrame());
            check(m.getSession().getCurrentFrame().type() == GraphTraceFrameType.COMPLETE, "Reached COMPLETE frame");
            check(m.getLblCostSummary().getText().equals("7"), "Final cost is 7 for arbitrary fixture");
            captureSceneToFile("graph_simulation_qa04_arbitrary_complete.png");
        });

        // Narrow 940 scrolled body screenshot
        resizeSceneExact(940, 640);
        fx(() -> {
            var m = main.getGraphSimulationModalController();
            m.getReadyScrollPane().setVvalue(0.35); // capture explanation; table is further below
            captureSceneToFile("graph_simulation_qa04_940_scrolledbody.png");
            m.getReadyScrollPane().setVvalue(1.0);
            captureSceneToFile("graph_simulation_qa04_940_table.png");
            main.closeModal();
        });
        resizeSceneExact(1366, 768);

        // ---------------------------------------------------------------------
        // 7. Main View Isolation & Programmatic GraphCanvas Capture
        // ---------------------------------------------------------------------
        System.out.println("--> Verifying main workspace isolation & programmatic canvas capture");
        fx(() -> {
            check(graph.getGraphPayload().equals(baselinePayload), "Main graph payload completely untouched");
            check(graph.getResultCost().getText().equals(baselineCost), "Main result cost completely untouched");
            check(graph.getResultPath().getText().equals(baselinePath), "Main result path completely untouched");

            // Programmatic capture of main GraphCanvas
            GraphCanvas gc = graph.getGraphCanvas();
            check(gc != null, "Main GraphCanvas exists");
            WritableImage capturedImg = gc.captureImage();
            check(capturedImg != null && capturedImg.getWidth() > 100 && capturedImg.getHeight() > 100,
                    "Programmatic GraphCanvas captureImage succeeded with valid dimensions");
            try {
                File canvasOut = SCREENSHOT_DIR.resolve("graph_main_canvas_programmatic.png").toFile();
                ImageIO.write(SwingFXUtils.fromFXImage(capturedImg, null), "png", canvasOut);
            } catch (IOException ex) {
                throw new RuntimeException("Failed to save programmatic canvas image", ex);
            }
        });

        // ---------------------------------------------------------------------
        // 8. Small CPU Integration Smoke
        // ---------------------------------------------------------------------
        System.out.println("--> Testing small CPU Run + Compare + Simulation integration smoke");
        fx(() -> {
            AppState.getInstance().navigateTo("cpu");
        });
        await(() -> main.getController("cpu") != null);
        CpuController cpu = (CpuController) main.getController("cpu");
        await(() -> !cpu.isBusy());
        fx(() -> {
            cpu.getBtnCpuRun().fire();
        });
        await(() -> !cpu.isBusy());
        fx(() -> {
            check(cpu.getCurrentResponse() != null, "CPU Run succeeded in shared shell");
            cpu.getBtnCpuCompare().fire();
            check(main.isCpuComparisonModalActive(), "CPU Comparison modal opened");
            main.closeModal();
            check(!main.isCpuComparisonModalActive(), "CPU Comparison modal closed cleanly");

            cpu.getBtnCpuSimulate().fire();
            check(main.isCpuSimulationModalActive(), "CPU Simulation modal opened");
            main.closeModal();
            check(!main.isCpuSimulationModalActive(), "CPU Simulation modal closed cleanly");

            AppState.getInstance().navigateTo("graph");
        });
        await(() -> !graph.isBusy());

        // ---------------------------------------------------------------------
        // 9. Permanent Disposal & Window Close Event
        // ---------------------------------------------------------------------
        System.out.println("--> Testing permanent disposal & window close event");
        fx(() -> main.openGraphSimulationModal(graph.getBtnGraphSimulate()).startSimulation(validSnap));
        await(() -> main.getGraphSimulationModalController().getSession() != null);
        fx(() -> {
            var m = main.getGraphSimulationModalController();
            var active = m.getSession();
            m.getBtnPlayPause().fire();
            Event.fireEvent(window, new WindowEvent(window, WindowEvent.WINDOW_CLOSE_REQUEST));
            check(active.getState() == GraphReplayState.CLOSED && !main.isGraphSimulationModalActive(),
                    "Actual window close event cleans an active playing session");
        });
        fx(() -> {
            main.disposePermanently();
            var modalCtrl = main.getGraphSimulationModalController();
            check(modalCtrl.getSession() == null, "Permanently disposed modal has null session");
            boolean restartRejected = false;
            try {
                modalCtrl.startSimulation(validSnap);
            } catch (IllegalStateException ex) {
                restartRejected = true;
                check(ex.getMessage().contains("hoàn toàn"), "Disposed popup cites permanent closure");
            }
            check(restartRejected, "Permanently disposed popup rejects starting simulation");

            // Window close request trigger
            if (window.getOnCloseRequest() != null) {
                window.getOnCloseRequest().handle(new WindowEvent(window, WindowEvent.WINDOW_CLOSE_REQUEST));
            }
        });
    }

    private void testErrorScenario(String payload, String alg, String mode, String src, String dst, String expectedSnippet) throws Exception {
        GraphSimulationSnapshot snap = new GraphSimulationSnapshot(payload, alg, mode, src, dst);
        fx(() -> {
            var m = main.openGraphSimulationModal(graph.getBtnGraphSimulate());
            m.startSimulation(snap);
        });
        await(() -> {
            var m = main.getGraphSimulationModalController();
            return m != null && m.getErrorView() != null && m.getErrorView().isVisible();
        });
        fx(() -> {
            var m = main.getGraphSimulationModalController();
            Label lblErr = (Label) m.getErrorView().lookup("#lblErrorMessage");
            check(lblErr != null && lblErr.getText().toLowerCase().contains(expectedSnippet.toLowerCase()),
                    "Error view displays expected message containing: " + expectedSnippet);
            check(m.getBtnPlayPause().isDisabled(), "Play button disabled on error");
            check(m.getBtnNext().isDisabled(), "Next button disabled on error");
            check(m.getBtnPrev().isDisabled(), "Prev button disabled on error");
            check(m.getBtnReset().isDisabled(), "Reset button disabled on error");
            check(m.getCmbSpeed().isDisabled(), "Speed combo disabled on error");
            check(!m.getBtnErrorClose().isDisabled(), "Error close button enabled on error");
            check(!m.getBtnCloseHeader().isDisabled(), "Header close button enabled on error");
            m.getBtnErrorClose().fire();
            check(!main.isGraphSimulationModalActive(), "Modal closed via error close button");
        });
    }

    private void captureSceneToFile(String filename) {
        scene.getRoot().applyCss();
        scene.getRoot().layout();
        WritableImage img = scene.snapshot(null);
        File dest = SCREENSHOT_DIR.resolve(filename).toFile();
        try {
            ImageIO.write(SwingFXUtils.fromFXImage(img, null), "png", dest);
            System.out.println("Captured screenshot: " + filename + " (" + (int)img.getWidth() + "x" + (int)img.getHeight() + ", " + dest.length() + " bytes)");
        } catch (IOException e) {
            throw new RuntimeException("Failed to save screenshot: " + filename, e);
        }
    }

    private void fx(Runnable action) throws Exception {
        CompletableFuture<Void> future = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                action.run();
                future.complete(null);
            } catch (Throwable t) {
                future.completeExceptionally(t);
            }
        });
        try {
            future.get(10, TimeUnit.SECONDS);
        } catch (ExecutionException ex) {
            if (ex.getCause() instanceof Exception e) throw e;
            throw new RuntimeException(ex.getCause());
        }
    }

    private void await(BooleanSupplier predicate) throws Exception {
        long limit = System.nanoTime() + TimeUnit.SECONDS.toNanos(12);
        while (System.nanoTime() < limit) {
            CompletableFuture<Boolean> future = new CompletableFuture<>();
            Platform.runLater(() -> {
                try {
                    future.complete(predicate.getAsBoolean());
                } catch (Throwable t) {
                    future.completeExceptionally(t);
                }
            });
            if (future.get(3, TimeUnit.SECONDS)) {
                return;
            }
            Thread.sleep(25);
        }
        throw new AssertionError("Timed out waiting for condition in QA04 runner");
    }
}
