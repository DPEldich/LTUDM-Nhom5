package com.algorithmstudio;

import com.algorithmstudio.controller.*;
import com.algorithmstudio.model.*;
import com.algorithmstudio.service.cpu.*;
import com.algorithmstudio.service.cpu.replay.*;
import com.algorithmstudio.util.*;
import javafx.application.*;
import javafx.event.Event;
import javafx.fxml.FXMLLoader;
import javafx.scene.*;
import javafx.scene.control.*;
import javafx.scene.input.*;
import javafx.stage.Stage;
import java.lang.reflect.Field;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BooleanSupplier;

/** Owner assertions on actual FX nodes; no production focus correction after a failed key. */
public final class CpuSimulationUiOwnerRunner extends Application {
    private Stage window; private Scene scene; private MainController main; private CpuController cpu;
    private int checks;
    @Override public void start(Stage stage) {
        Platform.setImplicitExit(false); window=stage;
        new Thread(() -> {
            try { review(); fx(window::close); System.out.println("CPU_SIMULATION_UI_OWNER_PASS checks="+checks); Platform.exit(); }
            catch(Throwable failure) { failure.printStackTrace(); System.exit(1); }
        },"simulation-ui-owner").start();
    }
    private void review() throws Exception {
        fx(() -> {
            try {
                AppState.getInstance().setCurrentUser(AppState.getInstance().findUser("demo"));
                var loader=new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/main.fxml"));
                scene=new Scene(loader.load(),1366,768); main=loader.getController();
                ThemeManager.setScene(scene); window.setScene(scene); window.show(); main.showView("cpu");
                cpu=(CpuController)main.getController("cpu");
            } catch(Exception failure) { throw new RuntimeException(failure); }
        });
        await(() -> !cpu.isBusy());
        CpuResponse[] old={null}; fx(() -> old[0]=cpu.getCurrentResponse());
        var engine=new CpuSchedulingEngine();
        for(String algorithm : new String[]{"FCFS","SJF","Priority","RR","SRTF","MLFQ"}) {
            var request=new CpuRequest(); request.setAlgorithm(algorithm); request.setQuantum(2);
            request.setPriorityMode("Lower number = higher priority");
            request.setMlfqQ0(2); request.setMlfqQ1(4); request.setMlfqQ2(8); request.setMlfqBoost(5);
            request.setProcesses(List.of(process("A",0,8),process("B",1,4),process("C",2,2),process("D",3,1)));
            var snapshot=CpuSimulationSnapshot.fromRequest(request); var trace=engine.scheduleWithTrace(snapshot);
            CpuSimulationModalController[] holder={null};
            fx(() -> { holder[0]=main.openCpuSimulationModal(null); holder[0].setReadyState(snapshot,trace); });
            fx(() -> {}); Thread.sleep(100);
            fx(() -> {
                var modal=holder[0]; scene.getRoot().applyCss(); scene.getRoot().layout();
                require(modal.getSession().getState()==CpuReplayState.READY,algorithm+": no autoplay");
                require(modal.getBadgePlaybackState().getText().equalsIgnoreCase("Sẵn sàng"),algorithm+": ready caption in Vietnamese");
                require(modal.getPlaybackTimeline().getStatus()==javafx.animation.Animation.Status.STOPPED,algorithm+": timer stopped initially");
                require(modal.getTableProcesses().getItems().size()==4,algorithm+": all input rows present");
                for(var row:modal.getTableProcesses().getItems()) {
                    require(row.getStatus()==CpuSimulationProcessStatus.NOT_ARRIVED,algorithm+": baseline before arrivals");
                    require(row.getCt().equals("—") && row.getWt().equals("—") && row.getTat().equals("—") && row.getRt().equals("—"),algorithm+": no future completion metrics");
                }
                require(!modal.getCardFinalStats().isVisible(),algorithm+": totals gated until FINISHED");
                List<Button> buttons=List.of(modal.getBtnPrev(),modal.getBtnPlayPause(),modal.getBtnNext(),modal.getBtnReset());
                for(Button button:buttons) near(button.getHeight(),36,algorithm+": control height");
                near(buttons.get(0).getWidth(),buttons.get(2).getWidth(),algorithm+": previous/next equal widths");
                near(buttons.get(0).getWidth(),buttons.get(3).getWidth(),algorithm+": reset equal width");
                for(int i=1;i<buttons.size();i++) {
                    var left=buttons.get(i-1).localToScene(buttons.get(i-1).getBoundsInLocal());
                    var right=buttons.get(i).localToScene(buttons.get(i).getBoundsInLocal());
                    near(right.getMinX()-left.getMaxX(),8,algorithm+": equal gap");
                }
                var items=modal.getTableProcesses().getItems(); var first=items.get(0);
                modal.getBtnNext().fire(); modal.getBtnNext().fire();
                require(modal.getTableProcesses().getItems()==items && items.get(0)==first,algorithm+": stable table identity when stepping");
                modal.getBtnPrev().fire(); modal.getBtnReset().fire();
                require(modal.getSession().getCurrentFrameIndex()==0,algorithm+": reset returns pre-admission");
                var fakeClock=new AtomicLong(); var replay=new CpuReplaySession(trace,fakeClock::get);
                replay.play(); fakeClock.set(500_000_000L); replay.tick(); modal.updateView(replay.getView());
                require(modal.getBadgePlaybackState().getText().equalsIgnoreCase("Đang phát"),algorithm+": playing caption in Vietnamese");
                near(modal.getReplayGanttPane().getCurrentSimulatedTime(),0.5,algorithm+": fractional Gantt follows clock");
                require(modal.getTableProcesses().getItems()==items && items.get(0)==first,algorithm+": interpolation preserves table identities");
                var firstTooltip=tooltips(modal.getReplayGanttPane()).get(0).getText();
                require(firstTooltip.contains("0.5"),algorithm+": partial tooltip reports current end: "+firstTooltip);
                replay.pause(); modal.updateView(replay.getView());
                require(modal.getBadgePlaybackState().getText().equalsIgnoreCase("Tạm dừng"),algorithm+": paused caption in Vietnamese");
                while(modal.getSession().getState()!=CpuReplayState.FINISHED) modal.getBtnNext().fire();
                require(modal.getCardFinalStats().isVisible(),algorithm+": finished statistics visible");
                require(modal.getBadgePlaybackState().getText().equalsIgnoreCase("Kết thúc"),algorithm+": finished caption in Vietnamese");
                for(var row:items) require(row.getStatus()==CpuSimulationProcessStatus.COMPLETED && !row.getCt().equals("—"),algorithm+": final metrics visible");
                modal.getTableProcesses().requestFocus(); key(KeyCode.SPACE,false);
                require(modal.getPlaybackTimeline().getStatus()==javafx.animation.Animation.Status.STOPPED,algorithm+": SPACE after completion cannot restart timer");
                require(cpu.getCurrentResponse()==old[0],algorithm+": popup preserves main result");
                main.closeModal();
                require(modal.getSession()==null && modal.getCurrentTrace()==null && modal.getCurrentSnapshot()==null,algorithm+": disposed model references cleared");
                require(items.isEmpty(),algorithm+": table cleared on close");
                require(modal.getPlaybackTimeline().getStatus()==javafx.animation.Animation.Status.STOPPED,algorithm+": closed timer stopped");
                replay.close();
            });
        }
        var layoutRequest=new CpuRequest(); layoutRequest.setAlgorithm("FCFS");
        layoutRequest.setProcesses(List.of(process("A",0,8),process("B",1,4),process("C",2,2),process("D",3,1)));
        var layoutSnapshot=CpuSimulationSnapshot.fromRequest(layoutRequest); var layoutTrace=engine.scheduleWithTrace(layoutSnapshot);
        for(String theme:new String[]{"light","dark"}) {
            for(int[] dimensions:new int[][]{{1366,768},{1440,900},{1920,1080},{1100,720},{940,640},{960,600}}) {
                fx(() -> {
                    ThemeManager.applyTheme(theme);
                    double decorationWidth=window.getWidth()-scene.getWidth(), decorationHeight=window.getHeight()-scene.getHeight();
                    window.setWidth(dimensions[0]+decorationWidth); window.setHeight(dimensions[1]+decorationHeight);
                    main.openCpuSimulationModal(null).setLoadingState();
                });
                Thread.sleep(130); fx(() -> {});
                fx(() -> {
                    var modal=main.getCpuSimulationModalController(); scene.getRoot().applyCss(); scene.getRoot().layout();
                    near(scene.getWidth(),dimensions[0],theme+": real requested viewport width");
                    near(scene.getHeight(),dimensions[1],theme+": real requested viewport height");
                    var footer=modal.getBtnModalClose().localToScene(modal.getBtnModalClose().getBoundsInLocal());
                    require(footer.getMinX()>=0 && footer.getMaxX()<=scene.getWidth()+1 && footer.getMaxY()<=scene.getHeight()+1,theme+": footer fits "+Arrays.toString(dimensions));
                    require(scene.getFocusOwner()==modal.getBtnCloseHeader(),theme+": initial focus close");
                    key(KeyCode.TAB,false); require(scene.getFocusOwner()==modal.getBtnModalClose(),theme+": loading Tab reaches footer without correction");
                    key(KeyCode.TAB,true); require(scene.getFocusOwner()==modal.getBtnCloseHeader(),theme+": ShiftTab cycles back");
                    long version=cpu.getExecutionVersion();
                    Event.fireEvent(scene.getRoot(),new KeyEvent(KeyEvent.KEY_PRESSED,"","",KeyCode.ENTER,false,false,false,false));
                    require(cpu.getExecutionVersion()==version,theme+": background Enter suspended");
                    key(KeyCode.ESCAPE,false); require(!main.isCpuSimulationModalActive(),theme+": ESC closes");
                    require(cpu.getCurrentResponse()==old[0],theme+": layout/theme/keyboard preserves main result");
                });
                fx(() -> main.openCpuSimulationModal(null).setReadyState(layoutSnapshot,layoutTrace));
                Thread.sleep(150); fx(() -> {
                    scene.getRoot().applyCss(); scene.getRoot().layout();
                    var modal=main.getCpuSimulationModalController();
                    double actualBody=modal.getCardQueues().getParent().getLayoutBounds().getWidth();
                    near(modal.getLastKnownBodyWidth(),actualBody,theme+": breakpoint uses actual body width");
                    require(modal.getCurrentIsHorizontal()==(actualBody>=900),theme+": responsive choice matches actual width "+actualBody);
                    var tableBounds=modal.getCardProcessTable().localToScene(modal.getCardProcessTable().getBoundsInLocal());
                    var queueBounds=modal.getCardQueues().localToScene(modal.getCardQueues().getBoundsInLocal());
                    if(actualBody<900) require(tableBounds.getMinY()>queueBounds.getMinY(),theme+": narrow cards stack vertically");
                    else require(tableBounds.getMinX()>queueBounds.getMinX(),theme+": wide cards side by side");
                    var rootBounds=modal.getModalRoot().localToScene(modal.getModalRoot().getBoundsInLocal());
                    require(rootBounds.getMinX()>=-1 && rootBounds.getMaxX()<=scene.getWidth()+1 && rootBounds.getMaxY()<=scene.getHeight()+1,theme+": ready modal fits real resized scene");
                    System.out.printf(java.util.Locale.US,"UI_OWNER_BOUNDS theme=%s requested=%dx%d scene=%.0fx%.0f body=%.1f horizontal=%s%n",theme,dimensions[0],dimensions[1],scene.getWidth(),scene.getHeight(),actualBody,modal.getCurrentIsHorizontal());
                    try {
                        var output=new java.io.File("docs/ui/screenshots/animation-cpu/owner-"+theme+"-"+dimensions[0]+"x"+dimensions[1]+".png");
                        output.getParentFile().mkdirs();
                        javax.imageio.ImageIO.write(javafx.embed.swing.SwingFXUtils.fromFXImage(scene.snapshot(null),null),"png",output);
                        require(output.length()>1000,theme+": actual viewport screenshot saved");
                    } catch(java.io.IOException failure) { throw new RuntimeException(failure); }
                    main.closeModal();
                });
            }
        }
        reviewMlfqSemanticImages();
    }
    private void reviewMlfqSemanticImages() throws Exception {
        fx(() -> {
            ThemeManager.applyTheme("light");
            window.setWidth(1366+window.getWidth()-scene.getWidth());
            window.setHeight(768+window.getHeight()-scene.getHeight());
            cpu.setSelectedAlgorithm("MLFQ");
            cpu.getTxtMlfqQ0().setText("4"); cpu.getTxtMlfqQ1().setText("8");
            cpu.getTxtMlfqQ2().setText("16"); cpu.getTxtMlfqBoost().setText("5");
            cpu.simulateApplyModal("[{\"name\":\"P1\",\"arrival\":0,\"burst\":10},{\"name\":\"P2\",\"arrival\":0,\"burst\":10},{\"name\":\"P3\",\"arrival\":5,\"burst\":1},{\"name\":\"P4\",\"arrival\":30,\"burst\":1}]",true);
        });
        await(() -> !cpu.isBusy());
        CpuResponse[] baseline={null}; fx(() -> { baseline[0]=cpu.getCurrentResponse(); cpu.getBtnCpuSimulate().fire(); });
        await(() -> main.getCpuSimulationModalController().getSession()!=null);
        Thread.sleep(150);
        fx(() -> {
            var modal=main.getCpuSimulationModalController();
            while(modal.getSession().getView().getSimulatedTime()<5) modal.getBtnNext().fire();
            var frame=modal.getCurrentTrace().getFrame(modal.getSession().getCurrentFrameIndex());
            require(frame.getEvents().stream().anyMatch(e -> e.type()==CpuSimulationEventType.BOOST),"Owner capture actual boost event");
            require(modal.getListMlfqQ0().getItems().size()==2,"Boost ready Q0 holds P3 and P1");
            require(modal.getListMlfqQ1().getItems().isEmpty() && modal.getListMlfqQ2().getItems().isEmpty(),"Boost empties lower queues");
            modal.getReadyScrollPane().setVvalue(0.55);
        });
        Thread.sleep(130);
        fx(() -> saveSemanticImage("owner-mlfq-boost-queues.png"));
        fx(() -> main.getCpuSimulationModalController().getReadyScrollPane().setVvalue(1));
        Thread.sleep(130);
        fx(() -> {
            var modal=main.getCpuSimulationModalController();
            require(modal.getListExplanations().getItems().stream().anyMatch(s -> s.contains("MLFQ: Mốc nâng độ ưu tiên định kỳ tại t=5")),"Owner boost explanation accessible");
            saveSemanticImage("owner-mlfq-boost-explanation.png");
            while(modal.getSession().getView().canStepNext()) modal.getBtnNext().fire();
            modal.getReadyScrollPane().setVvalue(0.55);
        });
        Thread.sleep(130);
        fx(() -> {
            var modal=main.getCpuSimulationModalController();
            for(var row:modal.getTableProcesses().getItems()) require(row.getStatus()==CpuSimulationProcessStatus.COMPLETED && !row.getCt().equals("—"),"Owner completed row has CT");
            saveSemanticImage("owner-mlfq-finished-table.png");
            modal.getReadyScrollPane().setVvalue(1);
        });
        Thread.sleep(130);
        fx(() -> {
            var modal=main.getCpuSimulationModalController();
            near(modal.getSession().getView().getAvgWaitOrThrow(),6,"MLFQ final WT");
            near(modal.getSession().getView().getAvgTurnaroundOrThrow(),11.5,"MLFQ final TAT");
            near(modal.getSession().getView().getAvgResponseOrThrow(),2,"MLFQ final RT");
            require(modal.getSession().getView().getMakespanOrThrow()==31,"MLFQ final makespan31");
            saveSemanticImage("owner-mlfq-finished-totals.png");
            modal.getReadyScrollPane().setVvalue(0);
            modal.getReplayGanttPane().getScrollPane().setHvalue(1);
        });
        Thread.sleep(130);
        fx(() -> {
            saveSemanticImage("owner-mlfq-finished-gantt-end.png");
            require(cpu.getCurrentResponse()==baseline[0],"Owner semantic capture leaves main response untouched");
            main.closeModal();
        });
    }
    private void saveSemanticImage(String filename) {
        scene.getRoot().applyCss(); scene.getRoot().layout();
        try {
            var output=new java.io.File("docs/ui/screenshots/animation-cpu/"+filename);
            javax.imageio.ImageIO.write(javafx.embed.swing.SwingFXUtils.fromFXImage(scene.snapshot(null),null),"png",output);
            require(output.length()>1000,"Owner semantic screenshot saved: "+filename);
        } catch(java.io.IOException failure) { throw new RuntimeException(failure); }
    }
    @SuppressWarnings("unchecked") private List<Tooltip> tooltips(Object chart) {
        try { Field field=chart.getClass().getDeclaredField("tooltips"); field.setAccessible(true); return (List<Tooltip>)field.get(chart); }
        catch(ReflectiveOperationException failure) { throw new AssertionError(failure); }
    }
    private static ProcessTask process(String name,int arrival,int burst) { var task=new ProcessTask(); task.setName(name); task.setArrival(arrival); task.setBurst(burst); task.setPriority(1); return task; }
    private void key(KeyCode code,boolean shift) { Event.fireEvent(scene.getFocusOwner(),new KeyEvent(KeyEvent.KEY_PRESSED,"","",code,shift,false,false,false)); }
    private void require(boolean value,String message) { checks++; if(!value)throw new AssertionError(message); }
    private void near(double actual,double expected,String message) { require(Math.abs(actual-expected)<1.1,message+": "+actual+" vs "+expected); }
    private void await(BooleanSupplier condition) throws Exception { long until=System.nanoTime()+TimeUnit.SECONDS.toNanos(10); while(System.nanoTime()<until) { boolean[] result={false}; fx(() -> result[0]=condition.getAsBoolean()); if(result[0])return; Thread.sleep(30); } throw new AssertionError("Owner UI timeout"); }
    private void fx(Runnable action) throws Exception { var work=new FutureTask<Void>(action,null); Platform.runLater(work); work.get(15,TimeUnit.SECONDS); }
    public static void main(String[] args) { launch(args); }
}
