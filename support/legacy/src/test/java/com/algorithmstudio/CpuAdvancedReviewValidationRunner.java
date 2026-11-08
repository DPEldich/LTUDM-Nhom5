package com.algorithmstudio;

import com.algorithmstudio.controller.*;
import com.algorithmstudio.model.*;
import com.algorithmstudio.service.*;
import com.algorithmstudio.util.*;
import javafx.application.*;
import javafx.event.Event;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Bounds;
import javafx.scene.*;
import javafx.scene.control.*;
import javafx.scene.input.*;
import javafx.stage.Stage;
import javafx.embed.swing.SwingFXUtils;
import javax.imageio.ImageIO;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

/** Independent owner review: keyboard behavior, actual invocation counts and reachable controls. */
public final class CpuAdvancedReviewValidationRunner extends Application {
    private Scene scene;
    private Stage window;
    private MainController main;
    private CpuController cpu;
    private int checks;
    private final AtomicInteger calls = new AtomicInteger();

    public void start(Stage stage) {
        window = stage;
        new Thread(() -> {
            try { review(); System.out.println("CPU_ADVANCED_REVIEW_PASS checks=" + checks); System.exit(0); }
            catch (Throwable ex) { ex.printStackTrace(); System.exit(1); }
        }, "cpu-owner-review").start();
    }

    private void review() throws Exception {
        fx(() -> {
            try {
                AppState.getInstance().setCurrentUser(AppState.getInstance().findUser("demo"));
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/main.fxml"));
                scene = new Scene(loader.load(), 1366, 768);
                main = loader.getController();
                ThemeManager.setScene(scene);
                window.setScene(scene); window.show(); main.showView("cpu");
                cpu = (CpuController) main.getController("cpu");
            } catch (Exception ex) { throw new RuntimeException(ex); }
        });
        await(() -> !cpu.isBusy());
        fx(() -> cpu.setAlgorithmClientForTesting(new AlgorithmClient() {
            private final DemoAlgorithmAdapter delegate = new DemoAlgorithmAdapter();
            public GraphResponse solveShortestPath(GraphRequest r) throws Exception { return delegate.solveShortestPath(r); }
            public CpuResponse scheduleCpu(CpuRequest r) throws Exception { calls.incrementAndGet(); return delegate.scheduleCpu(r); }
        }));
        CpuResponse[] previous = new CpuResponse[1];
        fx(() -> { previous[0] = cpu.getCurrentResponse(); cpu.getBtnAlgRr().requestFocus(); });
        key(cpu.getBtnAlgRr(), KeyCode.SPACE);
        fx(() -> require(cpu.getBtnAlgRr().isSelected(), "Space cannot clear selected RR"));
        fx(() -> cpu.getBtnAlgSrtf().requestFocus());
        key(cpu.getBtnAlgSrtf(), KeyCode.SPACE);
        fx(() -> require(cpu.getBtnAlgSrtf().isSelected(), "Space selects focused SRTF through control behavior"));
        key(cpu.getBtnAlgSrtf(), KeyCode.SPACE);
        fx(() -> {
            require(cpu.getBtnAlgSrtf().isSelected(), "Repeated Space retains SRTF");
            require(selectedCount() == 1, "Keyboard keeps exactly one selection");
            require(calls.get() == 0 && cpu.getCurrentResponse() == previous[0], "Selection never runs or changes displayed result");
        });
        key(cpu.getBtnAlgSrtf(), KeyCode.RIGHT);
        fx(() -> require(selectedCount() == 1, "Arrow navigation retains one selection"));
        fx(() -> cpu.triggerReset()); await(() -> !cpu.isBusy());
        fx(() -> require(calls.get() == 1, "Reset invokes service exactly once"));

        Path dir = Path.of("docs/ui/screenshots/advanced-cpu/adv01");
        Files.createDirectories(dir);
        for (String theme : List.of("light", "dark")) {
            for (int[] size : new int[][]{{1366,768},{1440,900},{1920,1080},{940,640},{960,600}}) {
                fx(() -> {
                    ThemeManager.applyTheme(theme); window.setWidth(size[0]); window.setHeight(size[1]);
                    cpu.setSelectedAlgorithm("MLFQ"); layout();
                });
                fx(() -> {}); Thread.sleep(120); fx(this::layout);
                fx(() -> {
                    List<ToggleButton> buttons = buttons();
                    double width = buttons.get(0).getWidth();
                    for (ToggleButton b : buttons) {
                        require(Math.abs(b.getWidth() - width) <= 1, "Equal selector widths at " + theme + Arrays.toString(size));
                        require(Math.abs(b.getHeight() - 36) <= 1, "36px selector height");
                    }
                    for (int r = 0; r < 2; r++) for (int c = 0; c < 2; c++) {
                        Bounds a = buttons.get(r*3+c).localToParent(buttons.get(r*3+c).getLayoutBounds()), b = buttons.get(r*3+c+1).localToParent(buttons.get(r*3+c+1).getLayoutBounds());
                        require(Math.abs(b.getMinX() - a.getMaxX() - 8) <= 1, "8px horizontal gap");
                    }
                    for (int c = 0; c < 3; c++) require(Math.abs(buttons.get(c+3).localToParent(buttons.get(c+3).getLayoutBounds()).getMinY()
                        - buttons.get(c).localToParent(buttons.get(c).getLayoutBounds()).getMaxY() - 8) <= 1, "8px vertical gap");
                    ScrollPane inspector = (ScrollPane) scene.lookup(".cpu-inspector-scroll");
                    inspector.setVvalue(1); layout();
                });
                fx(() -> {}); fx(() -> {
                    ScrollPane inspector = (ScrollPane) scene.lookup(".cpu-inspector-scroll");
                    require(inside(cpu.getBtnCpuReset(), inspector.lookup(".viewport")), "Reset reachable after inspector scroll");
                    cpu.openAdvancedInput(); layout();
                });
                fx(() -> {}); Thread.sleep(120); fx(() -> {
                    layout();
                    TextField boost = (TextField) scene.lookup("#inputMlfqBoost");
                    ScrollPane config = (ScrollPane) scene.lookup(".config-scroll-pane");
                    config.setVvalue(1); layout();
                    require(boost != null && inside(boost, config.lookup(".viewport")), "Boost field reachable by scrolling");
                    require(inside(scene.lookup("#btnApplyRun"), scene.getRoot()), "Apply & Run stays inside modal viewport");
                    try { ImageIO.write(SwingFXUtils.fromFXImage(scene.snapshot(null), null), "png",
                        dir.resolve("adv01_review_popup_" + theme + "_" + size[0] + "x" + size[1] + ".png").toFile()); }
                    catch (Exception ex) { throw new RuntimeException(ex); }
                    main.closeModal();
                });
            }
        }
        int before = calls.get();
        fx(() -> { cpu.openAdvancedInput(); });
        await(() -> !((Button)scene.lookup("#btnApplyRun")).isDisabled());
        fx(() -> ((Button)scene.lookup("#btnApplyRun")).fire()); await(() -> !cpu.isBusy());
        fx(() -> {
            require(calls.get() == before+1, "Actual modal Apply & Run invokes service exactly once");
            require("MLFQ".equals(cpu.getCurrentResponse().getAlgorithm()), "Apply & Run executes applied MLFQ");
            cpu.getGanttChartPane().getScrollPane().setHvalue(1); layout();
        });
        fx(() -> {}); fx(() -> {
            var pane = cpu.getGanttChartPane();
            Node last = pane.getTrack().getChildren().get(pane.getTrack().getChildren().size()-1);
            require(inside(last, pane.getScrollPane().lookup(".viewport")), "Final Gantt segment reachable at scroll end");
            require(last.getProperties().get("tooltipText").toString().contains("25"), "Final segment tooltip contains actual end time");
        });
    }

    private List<ToggleButton> buttons() { return List.of(cpu.getBtnAlgFcfs(),cpu.getBtnAlgSjf(),cpu.getBtnAlgPriority(),cpu.getBtnAlgRr(),cpu.getBtnAlgSrtf(),cpu.getBtnAlgMlfq()); }
    private long selectedCount() { return buttons().stream().filter(ToggleButton::isSelected).count(); }
    private boolean inside(Node child, Node container) {
        if (child == null || container == null) return false;
        Bounds c = child.localToScene(child.getBoundsInLocal()), p = container.localToScene(container.getBoundsInLocal());
        return c.getMinY() >= p.getMinY()-1 && c.getMaxY() <= p.getMaxY()+1 && c.getMinX() >= p.getMinX()-1 && c.getMaxX() <= p.getMaxX()+1;
    }
    private void layout() { scene.getRoot().applyCss(); scene.getRoot().layout(); }
    private void require(boolean value, String message) { checks++; if (!value) throw new AssertionError(message); }
    private void key(Node target, KeyCode code) throws Exception {
        fx(() -> Event.fireEvent(target, new KeyEvent(KeyEvent.KEY_PRESSED,"","",code,false,false,false,false)));
        fx(() -> Event.fireEvent(target, new KeyEvent(KeyEvent.KEY_RELEASED,"","",code,false,false,false,false)));
    }
    private void await(BooleanSupplier predicate) throws Exception {
        long end = System.nanoTime()+TimeUnit.SECONDS.toNanos(10);
        while (System.nanoTime()<end) { boolean[] ok={false}; fx(() -> ok[0]=predicate.getAsBoolean()); if(ok[0])return; Thread.sleep(30); }
        throw new AssertionError("Review condition timeout");
    }
    private void fx(Runnable action) throws Exception { FutureTask<Void> task=new FutureTask<>(action,null); Platform.runLater(task); task.get(15,TimeUnit.SECONDS); }
    public static void main(String[] args) { launch(args); }
}

