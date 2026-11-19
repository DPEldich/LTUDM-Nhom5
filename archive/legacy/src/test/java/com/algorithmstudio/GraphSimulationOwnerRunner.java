package com.algorithmstudio;

import com.algorithmstudio.controller.*;
import com.algorithmstudio.service.graph.GraphTraceFrameType;
import com.algorithmstudio.service.graph.replay.GraphReplayState;
import com.algorithmstudio.util.*;
import javafx.application.*;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.control.ComboBox;
import javafx.stage.Stage;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;

/** Small owner review through actual navigation, main FXML and production controls. */
public final class GraphSimulationOwnerRunner extends Application {
    private Stage window;
    private Scene scene;
    private MainController main;
    private GraphController graph;
    private int checks;
    @Override public void start(Stage stage) {
        Platform.setImplicitExit(false); window=stage;
        new Thread(()-> {
            try { review(); fx(window::close); System.out.println("GRAPH_SIMULATION_OWNER_PASS checks="+checks); Platform.exit(); }
            catch(Throwable failure) { failure.printStackTrace(); System.exit(1); }
        },"graph-simulation-owner").start();
    }
    private void check(boolean value,String message) {
        checks++; if(!value) throw new AssertionError(message);
    }
    @SuppressWarnings("unchecked") private void review() throws Exception {
        fx(()-> {
            try {
                AppState.getInstance().setCurrentUser(AppState.getInstance().findUser("demo"));
                var loader=new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/main.fxml"));
                scene=new Scene(loader.load(),1366,768); main=loader.getController();
                ThemeManager.setScene(scene); window.setScene(scene); window.show();
                // Exercise the real dispatcher: Graph registers a listener during first load.
                AppState.getInstance().navigateTo("graph");
                graph=(GraphController)main.getController("graph");
            } catch(Exception failure) { throw new RuntimeException(failure); }
        });
        await(()->!graph.isBusy());
        String[] old=new String[3];
        fx(()-> { old[0]=graph.getGraphPayload(); old[1]=graph.getResultCost().getText(); old[2]=graph.getResultPath().getText(); });
        for(String algorithm:new String[]{"Dijkstra","A*"}) {
            fx(()-> { ((ComboBox<String>)scene.lookup("#graphAlgorithm")).setValue(algorithm); graph.getBtnGraphSimulate().fire(); });
            await(()->main.getGraphSimulationModalController().getSession()!=null);
            fx(()-> {
                var modal=main.getGraphSimulationModalController();
                check(modal.getCurrentTrace()!=null,"Ready must retain trace after disposing old session");
                check(modal.getCurrentSnapshot()!=null,"Ready must retain captured algorithm/query");
                check(modal.getCurrentSnapshot().getAlgorithm().equals(algorithm),"Captured selected algorithm");
                check(modal.getSession().getCurrentFrameIndex()==0,"No autoplay");
                check(modal.getLblCostSummary().getText().equals("—"),"No future cost shown");
                check(modal.getLblPathSummary().getText().equals("—"),"No future path shown");
                var node=modal.getReplayCanvas().getNodePanes().get("A");
                double x=node.getLayoutX(),y=node.getLayoutY();
                modal.getBtnNext().fire(); modal.getBtnPrev().fire();
                check(modal.getReplayCanvas().getNodePanes().get("A")==node,"Cache identity survives steps");
                check(node.getLayoutX()==x&&node.getLayoutY()==y,"Node position stable between steps");
                modal.getCmbSpeed().setValue("2.0×"); modal.getBtnNext().fire(); modal.getBtnReset().fire();
                check(modal.getSession().getSpeedMultiplier()==2,"Reset preserves speed");
                while(modal.getSession().getCurrentFrame().type()!=GraphTraceFrameType.START_SEARCH) modal.getBtnNext().fire();
                if(algorithm.equals("A*")) check(modal.getListFrontier().getItems().get(0).contains("f="),"A* frontier labels f, not distance");
                scene.getRoot().applyCss(); scene.getRoot().layout();
                check(Math.abs(modal.getBtnPrev().getWidth()-modal.getBtnNext().getWidth())<1,"Equal Prev/Next width");
                check(Math.abs(modal.getBtnPrev().getWidth()-modal.getBtnReset().getWidth())<1,"Equal Prev/Reset width");
                check(Math.abs(modal.getBtnPrev().getHeight()-modal.getBtnNext().getHeight())<1,"Equal control heights");
                modal.getBtnPlayPause().fire(); check(modal.getSession().getState()==GraphReplayState.PLAYING,"Play real session");
            });
            await(()->main.getGraphSimulationModalController().getSession().getCurrentFrame().type()!=GraphTraceFrameType.START_SEARCH);
            fx(()-> {
                var modal=main.getGraphSimulationModalController(); modal.getBtnPlayPause().fire();
                check(modal.getSession().getState()==GraphReplayState.PAUSED,"Pause real timer");
                modal.getSession().jumpToFrame(modal.getSession().getFrameCount()-1); modal.updateView(modal.getSession().getCurrentFrame());
                check(modal.getLblCostSummary().getText().equals("15"),"Final independently known cost");
                check(modal.getBtnNext().isDisabled(),"Final cannot advance");
                var session=modal.getSession(); main.closeModal();
                check(session.getState()==GraphReplayState.CLOSED,"Closed replay");
                check(modal.getSession()==null&&modal.getCurrentTrace()==null,"Release old trace/session");
                check(graph.getGraphPayload().equals(old[0])&&graph.getResultCost().getText().equals(old[1])&&graph.getResultPath().getText().equals(old[2]),"Main data/result preserved");
            });
        }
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
        throw new AssertionError("Timed out waiting for small UI fixture");
    }
    public static void main(String[] args) { launch(args); }
}
