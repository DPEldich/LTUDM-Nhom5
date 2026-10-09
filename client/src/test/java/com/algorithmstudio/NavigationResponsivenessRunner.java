package com.algorithmstudio;

import com.algorithmstudio.controller.*;
import com.algorithmstudio.model.*;
import com.algorithmstudio.service.*;
import com.algorithmstudio.util.*;
import javafx.application.*;
import javafx.fxml.*;
import javafx.scene.*;
import javafx.scene.control.*;
import javafx.scene.layout.StackPane;
import javafx.stage.*;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;

/** Focused navigation regression; timings are observations, not performance assertions. */
public class NavigationResponsivenessRunner extends Application {
    private MainController main;
    private Scene scene;
    private Stage stage;
    private int checks;
    private int detachments;
    private void check(boolean ok, String message) {
        checks++;
        if (!ok) throw new AssertionError(message);
    }
    public void start(Stage s) {
        stage = s;
        Platform.setImplicitExit(false);
        new Thread(() -> {
            try {
                review(); fx(stage::close);
                System.out.println("NAVIGATION_PASS checks=" + checks);
                Platform.exit();
            } catch (Throwable e) { e.printStackTrace(); System.exit(1); }
        }, "navigation-review").start();
    }
    private void fx(Runnable action) throws Exception {
        FutureTask<Void> task = new FutureTask<>(action, null);
        Platform.runLater(task); task.get(10, TimeUnit.SECONDS);
    }
    private void await(BooleanSupplier condition) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline) {
            FutureTask<Boolean> task = new FutureTask<>(condition::getAsBoolean);
            Platform.runLater(task);
            if (task.get(5, TimeUnit.SECONDS)) return;
            Thread.sleep(10);
        }
        throw new AssertionError("Worker did not reach expected state");
    }
    private void navigate(String route) {
        long start = System.nanoTime();
        AppState.getInstance().navigateTo(route);
        long attached = System.nanoTime();
        scene.getRoot().applyCss(); scene.getRoot().layout();
        StackPane content = (StackPane) scene.lookup("#contentArea");
        check(content.getChildren().stream().filter(Node::isVisible).count() == 1,
                "Exactly one visible view: " + route);
        check(content.getChildren().stream().filter(Node::isManaged).count() == 1,
                "Only active view participates in layout: " + route);
        System.out.printf("NAV %s dispatch=%.1f layout=%.1f ms%n", route,
                (attached - start) / 1e6, (System.nanoTime() - attached) / 1e6);
    }
    private void review() throws Exception {
        fx(() -> {
            try {
                AppState.getInstance().setCurrentUser(AppState.getInstance().findUser("demo"));
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/main.fxml"));
                scene = new Scene(loader.load(), 1366, 768); main = loader.getController();
                check(main.getController("datasets") != null, "Library constructed before navigation");
                ThemeManager.setScene(scene); stage.setScene(scene); stage.show();
                ((Button) scene.lookup("#btnOpenGraph")).fire();
                Node graphRoot = scene.lookup("#graphCanvasContainer");
                graphRoot.sceneProperty().addListener((o, before, after) -> { if (after == null) detachments++; });
            } catch (Exception e) { throw new RuntimeException(e); }
        });
        GraphController graph = (GraphController) main.getController("graph");
        await(() -> !graph.isBusy());
        Object library = main.getController("datasets");
        String graphPayload = graph.getGraphPayload();
        fx(() -> {
            navigate("datasets"); navigate("overview");
            ((Button) scene.lookup("#btnOpenCpu")).fire();
            Node cpuRoot = scene.lookup("#ganttContainer");
            cpuRoot.sceneProperty().addListener((o, before, after) -> { if (after == null) detachments++; });
        });
        CpuController cpu = (CpuController) main.getController("cpu");
        await(() -> !cpu.isBusy());
        String cpuPayload = cpu.getCpuPayload();
        for (String route : new String[]{"datasets", "graph", "cpu", "datasets", "graph", "cpu", "datasets"}) {
            fx(() -> navigate(route));
        }
        fx(() -> {
            check(detachments == 0, "Navigation never detaches cached workspaces");
            check(main.getController("datasets") == library, "Library controller identity retained");
            check(graph.getGraphPayload().equals(graphPayload), "Graph input retained");
            check(cpu.getCpuPayload().equals(cpuPayload), "CPU input retained");
        });
        verifyPendingNavigation(graph, cpu, true);
        verifyPendingNavigation(graph, cpu, false);
        fx(main::disposePermanently);
    }
    private void verifyPendingNavigation(GraphController graph, CpuController cpu, boolean graphCase) throws Exception {
        CountDownLatch entered = new CountDownLatch(1), release = new CountDownLatch(1), done = new CountDownLatch(1);
        AlgorithmClient slow = new DemoAlgorithmAdapter() {
            private void hold() {
                entered.countDown();
                boolean waiting = true;
                while (waiting) { try { release.await(); waiting = false; } catch (InterruptedException ignored) { } }
            }
            public GraphResponse solveShortestPath(GraphRequest r) throws Exception {
                try { hold(); return super.solveShortestPath(r); } finally { done.countDown(); }
            }
            public CpuResponse scheduleCpu(CpuRequest r) throws Exception {
                try { hold(); return super.scheduleCpu(r); } finally { done.countDown(); }
            }
        };
        Object[] originalResult = new Object[1];
        fx(() -> {
            navigate(graphCase ? "graph" : "cpu");
            if (graphCase) {
                originalResult[0] = graph.getResultCost().getText();
                graph.setAlgorithmClientForTesting(slow); graph.triggerRun();
            } else {
                originalResult[0] = cpu.getCurrentResponse();
                cpu.setAlgorithmClientForTesting(slow); cpu.triggerRun();
            }
        });
        check(entered.await(5, TimeUnit.SECONDS), "Controlled worker started");
        try {
            fx(() -> {
                navigate("datasets");
                check(graphCase ? !graph.isBusy() : !cpu.isBusy(), "Leaving cancels busy state without waiting for worker");
                ((TextField) scene.lookup("#searchField")).setText("CPU");
                check(((TextField) scene.lookup("#searchField")).getText().equals("CPU"), "Dataset controls respond while old worker is blocked");
            });
        } finally { release.countDown(); }
        check(done.await(5, TimeUnit.SECONDS), "Old worker returned");
        fx(() -> {
            if (graphCase) check(graph.getResultCost().getText().equals(originalResult[0]), "Late Graph result ignored");
            else check(cpu.getCurrentResponse() == originalResult[0], "Late CPU result ignored");
            graph.setAlgorithmClientForTesting(null); cpu.setAlgorithmClientForTesting(null);
        });
    }
    public static void main(String[] args) { launch(args); }
}
