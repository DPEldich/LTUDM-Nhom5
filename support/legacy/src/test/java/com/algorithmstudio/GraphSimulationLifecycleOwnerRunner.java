package com.algorithmstudio;

import com.algorithmstudio.controller.*;
import com.algorithmstudio.service.graph.*;
import com.algorithmstudio.service.graph.replay.GraphReplayState;
import com.algorithmstudio.service.*;
import com.algorithmstudio.model.*;
import com.algorithmstudio.util.*;
import javafx.application.*;
import javafx.fxml.FXMLLoader;
import javafx.scene.*;
import javafx.scene.input.*;
import javafx.scene.control.Button;
import javafx.stage.Stage;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

/** Controlled, small-fixture lifecycle review; no long sleeps or stress loop. */
public final class GraphSimulationLifecycleOwnerRunner extends Application {
    private MainController main;
    private GraphController graph;
    private Scene scene;
    private Stage window;
    private GraphSimulationModalController modal;
    private int checks;
    @Override public void start(Stage stage) {
        Platform.setImplicitExit(false); window=stage;
        new Thread(()-> {
            try { review(); fx(window::close); System.out.println("GRAPH_SIMULATION_LIFECYCLE_OWNER_PASS checks="+checks); Platform.exit(); }
            catch(Throwable failure) { failure.printStackTrace(); System.exit(1); }
        },"graph-lifecycle-owner").start();
    }
    private void check(boolean value,String message) { checks++; if(!value) throw new AssertionError(message); }
    private void review() throws Exception {
        fx(()-> {
            try {
                AppState.getInstance().setCurrentUser(AppState.getInstance().findUser("demo"));
                var loader=new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/main.fxml"));
                scene=new Scene(loader.load(),1366,768); main=loader.getController();
                ThemeManager.setScene(scene); window.setScene(scene); window.show();
                AppState.getInstance().navigateTo("graph"); graph=(GraphController)main.getController("graph");
            } catch(Exception failure) { throw new RuntimeException(failure); }
        });
        await(()->!graph.isBusy());
        GraphSimulationSnapshot[] captured=new GraphSimulationSnapshot[1];
        fx(()-> {
            captured[0]=new GraphSimulationSnapshot(graph.getGraphPayload(),"Dijkstra","Undirected","A","L");
            modal=main.openGraphSimulationModal(graph.getBtnGraphSimulate());
        });
        // An old provider intentionally ignores interrupt, then fails: token must suppress its late error.
        var entered=new CountDownLatch(1); var release=new CountDownLatch(1); var oldFinished=new CountDownLatch(1);
        var calls=new AtomicInteger();
        fx(()-> {
            modal.setTraceProviderForTesting((request,options)-> {
                if(calls.incrementAndGet()==1) {
                    entered.countDown();
                    while(release.getCount()>0) try { release.await(); } catch(InterruptedException ignored) { }
                    oldFinished.countDown(); throw new IllegalStateException("OLD SESSION ERROR");
                }
                return new GraphShortestPathEngine().solveWithTrace(request,options);
            });
            modal.startSimulation(captured[0]);
            check(modal.getCmbSpeed().isDisabled(),"Loading controls disabled");
        });
        check(entered.await(5,TimeUnit.SECONDS),"Controlled old worker started");
        fx(()-> {
            main.closeModal(); check(modal.getSession()==null&&modal.getCurrentSnapshot()==null,"Loading close releases state");
            main.openGraphSimulationModal(graph.getBtnGraphSimulate()); modal.startSimulation(captured[0]);
        });
        release.countDown(); check(oldFinished.await(5,TimeUnit.SECONDS),"Old worker released");
        await(()->modal.getSession()!=null);
        fx(()-> {
            check(modal.getCurrentTrace()!=null&&modal.getReadyScrollPane().isVisible(),"Late old error cannot overwrite new Ready");
            check(modal.getSession().getCurrentFrameIndex()==0,"Reopen starts fresh");
            modal.getBtnPlayPause().fire();
            check(modal.getSession().getState()==GraphReplayState.PLAYING,"Playing before Escape");
            scene.getRoot().fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED,"","",KeyCode.ESCAPE,false,false,false,false));
            check(!main.isGraphSimulationModalActive()&&modal.getSession()==null,"Escape closes and cancels playback");
        });
        // Third opening exercises navigation cleanup through the actual dispatcher.
        fx(()-> { main.openGraphSimulationModal(graph.getBtnGraphSimulate()); modal.startSimulation(captured[0]); });
        await(()->modal.getSession()!=null);
        fx(()-> {
            var saved=modal.getSession(); modal.getBtnPlayPause().fire(); AppState.getInstance().navigateTo("overview");
            check(saved.getState()==GraphReplayState.CLOSED&&!main.isGraphSimulationModalActive(),"Navigation closes old replay");
            AppState.getInstance().navigateTo("graph");
            main.openGraphSimulationModal(graph.getBtnGraphSimulate()); modal.startSimulation(captured[0]);
        });
        await(()->modal.getSession()!=null);
        // Accepted advanced-input data must invalidate an old main calculation and run the new one.
        fx(main::closeModal);
        var runEntered=new CountDownLatch(1); var runRelease=new CountDownLatch(1); var runCalls=new AtomicInteger();
        var adapter=new DemoAlgorithmAdapter();
        fx(()-> {
            graph.setAlgorithmClientForTesting(new AlgorithmClient() {
                public GraphResponse solveShortestPath(GraphRequest request) throws Exception {
                    if(runCalls.incrementAndGet()==1) {
                        runEntered.countDown();
                        while(runRelease.getCount()>0) try { runRelease.await(); } catch(InterruptedException ignored) { }
                    }
                    return adapter.solveShortestPath(request);
                }
                public CpuResponse scheduleCpu(CpuRequest request) throws Exception { return adapter.scheduleCpu(request); }
            });
            graph.triggerRun();
        });
        check(runEntered.await(5,TimeUnit.SECONDS),"Controlled old main calculation started");
        fx(()-> {
            graph.openAdvancedInput();
            main.getSharedInputModalController().setEditorText(graph.getGraphPayload().replace("[\"C\",\"E\",3]","[\"C\",\"E\",1]"));
            ((Button)scene.lookup("#inputValidate")).fire();
            ((Button)scene.lookup("#btnApplyRun")).fire();
            check(graph.isBusy(),"Apply and Run starts replacement calculation while old one was busy");
        });
        runRelease.countDown();
        await(()->!graph.isBusy());
        fx(()-> {
            check(runCalls.get()==2,"New calculation was not silently dropped");
            check(graph.getResultCost().getText().equals("13"),"Latest committed graph has independently known cost13");
            graph.setAlgorithmClientForTesting(null);
            main.openGraphSimulationModal(graph.getBtnGraphSimulate()); modal.startSimulation(captured[0]);
        });
        await(()->modal.getSession()!=null);
        fx(()-> {
            var saved=modal.getSession(); modal.getBtnPlayPause().fire(); window.hide();
            check(saved.getState()==GraphReplayState.CLOSED&&!main.isGraphSimulationModalActive(),"Window hide stops replay");
            window.show(); main.openGraphSimulationModal(graph.getBtnGraphSimulate()); modal.startSimulation(captured[0]);
        });
        await(()->modal.getSession()!=null);
        fx(()-> {
            var saved=modal.getSession(); modal.getBtnPlayPause().fire();
            scene.setRoot(new javafx.scene.layout.StackPane());
            check(saved.getState()==GraphReplayState.CLOSED&&modal.getSession()==null,"Scene detach stops replay");
            boolean rejected=false;
            try { modal.startSimulation(captured[0]); } catch(IllegalStateException expected) { rejected=true; }
            check(rejected&&modal.getCurrentSnapshot()==null,"Permanently disposed popup cannot silently recreate its worker");
        });
    }
    private void fx(Runnable action) throws Exception {
        var task=new FutureTask<Void>(action,null); Platform.runLater(task); task.get(5,TimeUnit.SECONDS);
    }
    private void await(BooleanSupplier predicate) throws Exception {
        long limit=System.nanoTime()+TimeUnit.SECONDS.toNanos(12);
        while(System.nanoTime()<limit) {
            var task=new FutureTask<Boolean>(predicate::getAsBoolean); Platform.runLater(task);
            if(task.get(3,TimeUnit.SECONDS)) return;
            Thread.sleep(25);
        }
        throw new AssertionError("Timed out waiting for small lifecycle fixture");
    }
    public static void main(String[] args) { launch(args); }
}
