package com.algorithmstudio;

import com.algorithmstudio.controller.*;
import com.algorithmstudio.model.*;
import com.algorithmstudio.service.cpu.*;
import com.algorithmstudio.util.*;
import javafx.application.*;
import javafx.event.Event;
import javafx.fxml.FXMLLoader;
import javafx.scene.*;
import javafx.scene.input.*;
import javafx.stage.Stage;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;

/** Owner review: cancellation must interrupt a blocked scheduler, not just hide its result. */
public final class CpuSimulationLifecycleOwnerRunner extends Application {
    private Stage window;
    private Scene scene;
    private MainController main;
    private CpuController cpu;
    private int checks;
    public void start(Stage stage) {
        Platform.setImplicitExit(false);
        window = stage;
        new Thread(() -> {
            try {
                review(); fx(window::close);
                System.out.println("CPU_SIMULATION_LIFECYCLE_OWNER_PASS checks="+checks);
                Platform.exit();
            }
            catch (Throwable failure) { failure.printStackTrace(); System.exit(1); }
        }, "simulation-lifecycle-owner").start();
    }
    private void review() throws Exception {
        fx(() -> {
            try {
                AppState.getInstance().setCurrentUser(AppState.getInstance().findUser("demo"));
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/main.fxml"));
                scene = new Scene(loader.load(),1366,768); main=loader.getController();
                ThemeManager.setScene(scene); window.setScene(scene); window.show(); main.showView("cpu");
                cpu=(CpuController)main.getController("cpu");
            } catch(Exception ex) { throw new RuntimeException(ex); }
        });
        await(() -> !cpu.isBusy());
        CpuResponse[] mainResult={null}; fx(() -> { mainResult[0]=cpu.getCurrentResponse(); cpu.getBtnAlgRr().fire(); });
        for (String route : new String[]{"header","footer","escape","main","navigation","hide","backdrop","replacement"}) {
            CountDownLatch started=new CountDownLatch(1), interrupted=new CountDownLatch(1);
            fx(() -> {
                cpu.setSimulationTraceProviderForTesting(snapshot -> {
                    started.countDown();
                    try { new CountDownLatch(1).await(); }
                    catch(InterruptedException expected) { interrupted.countDown(); throw expected; }
                    throw new AssertionError("Unreachable trace release");
                });
                cpu.getBtnCpuSimulate().fire();
                require(main.isCpuSimulationModalActive(),route+": overlay opens");
                require(main.getCpuSimulationModalController().getLoadingView().isVisible(),route+": loading immediate");
                require(main.getCpuSimulationModalController().getCurrentTrace()==null,route+": prior result cleared");
            });
            require(started.await(3,TimeUnit.SECONDS),route+": worker entered blocked scheduler");
            fx(() -> {
                var modal=main.getCpuSimulationModalController();
                require(scene.getFocusOwner()==modal.getBtnCloseHeader(),route+": initial loading focus is X");
                Event.fireEvent(scene.getFocusOwner(),new KeyEvent(KeyEvent.KEY_PRESSED,"","",KeyCode.TAB,false,false,false,false));
                require(scene.getFocusOwner()==modal.getBtnModalClose(),route+": loading Tab reaches footer close");
                Event.fireEvent(scene.getFocusOwner(),new KeyEvent(KeyEvent.KEY_PRESSED,"","",KeyCode.TAB,true,false,false,false));
                require(scene.getFocusOwner()==modal.getBtnCloseHeader(),route+": ShiftTab returns to X");
                long before=cpu.getExecutionVersion();
                Event.fireEvent(scene.getRoot(),new KeyEvent(KeyEvent.KEY_PRESSED,"","",KeyCode.ENTER,false,false,false,false));
                require(cpu.getExecutionVersion()==before,route+": background Enter cannot run");
            });
            Future<?>[] future={null}; long[] generation={0};
            fx(() -> {
                future[0]=cpu.getActiveSimulationTask(); generation[0]=cpu.getSimulationGeneration();
                var modal=main.getCpuSimulationModalController();
                switch(route) {
                    case "header" -> modal.getBtnCloseHeader().fire();
                    case "footer" -> modal.getBtnModalClose().fire();
                    case "escape" -> Event.fireEvent(scene.getFocusOwner(),new KeyEvent(KeyEvent.KEY_PRESSED,"","",KeyCode.ESCAPE,false,false,false,false));
                    case "navigation" -> main.showView("graph");
                    case "hide" -> window.hide();
                    case "backdrop" -> backdrop();
                    case "replacement" -> main.openApiModal();
                    default -> main.closeModal();
                }
            });
            require(interrupted.await(3,TimeUnit.SECONDS),route+": close interrupts scheduler without releasing it");
            fx(() -> {
                require(future[0].isCancelled(),route+": Future cancelled");
                require(cpu.getSimulationGeneration()>generation[0],route+": stale generation invalidated");
                require(!main.isCpuSimulationModalActive(),route+": overlay no longer active");
                require(cpu.getCurrentResponse()==mainResult[0],route+": main result unchanged");
                if(route.equals("replacement"))main.closeModal();
                if(!window.isShowing())window.show();
                if(route.equals("navigation"))main.showView("cpu");
                cpu.setSimulationTraceProviderForTesting(null);
                cpu.getTxtQuantum().setText("7"); cpu.getBtnCpuSimulate().fire();
            });
            await(() -> main.getCpuSimulationModalController().getReadyScrollPane().isVisible());
            fx(() -> {
                require(main.getCpuSimulationModalController().getCurrentSnapshot().getQuantum()==7,route+": reopening captures new config");
                require(main.getCpuSimulationModalController().getTableProcesses().getItems().size()==6,route+": fresh simulation captures all six processes");
                require(cpu.getCurrentResponse()==mainResult[0],route+": reopening still preserves main result");
                main.closeModal(); cpu.getTxtQuantum().setText("3");
            });
            await(() -> scene.getFocusOwner()==cpu.getBtnCpuSimulate());
            fx(() -> require(scene.getFocusOwner()==cpu.getBtnCpuSimulate(),route+": focus returns to Simulation after closing ready result"));
        }
        for(boolean lateError:new boolean[]{false,true}) {
            CountDownLatch started=new CountDownLatch(1), interrupted=new CountDownLatch(1), release=new CountDownLatch(1);
            var calls=new java.util.concurrent.atomic.AtomicInteger();
            Future<?>[] old={null};
            fx(() -> {
                cpu.setSimulationTraceProviderForTesting(snapshot -> {
                    if(calls.incrementAndGet()==1) {
                        started.countDown();
                        while(release.getCount()!=0) {
                            try { release.await(); }
                            catch(InterruptedException ignoredForRaceTest) { interrupted.countDown(); }
                        }
                        if(lateError)throw new IllegalStateException("STALE_OWNER_ERROR");
                    }
                    return new CpuSchedulingEngine().scheduleWithTrace(snapshot);
                });
                cpu.getTxtQuantum().setText("3"); cpu.getBtnCpuSimulate().fire(); old[0]=cpu.getActiveSimulationTask();
            });
            require(started.await(3,TimeUnit.SECONDS),"Stale "+lateError+": old worker entered");
            fx(() -> { main.closeModal(); cpu.getTxtQuantum().setText("7"); cpu.getBtnCpuSimulate().fire();
                require(cpu.getActiveSimulationTask()!=old[0],"Stale "+lateError+": new Future submitted");
                require(main.getCpuSimulationModalController().getLoadingView().isVisible(),"Stale "+lateError+": fresh loading behind deliberately uncooperative old work");
            });
            require(interrupted.await(3,TimeUnit.SECONDS),"Stale "+lateError+": old worker receives interruption before release");
            release.countDown();
            await(() -> main.getCpuSimulationModalController().getReadyScrollPane().isVisible());
            fx(() -> {
                var modal=main.getCpuSimulationModalController();
                require(old[0].isCancelled(),"Stale "+lateError+": old Future remains cancelled");
                require(modal.getCurrentSnapshot().getQuantum()==7,"Stale "+lateError+": current snapshot is newest config");
                require(!modal.getErrorView().isVisible(),"Stale "+lateError+": old error cannot replace fresh result");
                require(modal.getSession().getState()==com.algorithmstudio.service.cpu.replay.CpuReplayState.READY,"Stale "+lateError+": new replay stays ready");
                require(cpu.getCurrentResponse()==mainResult[0],"Stale "+lateError+": main result untouched");
                main.closeModal();
            });
        }
        for(String route:new String[]{"backdrop","replacement"}) {
            fx(() -> { cpu.setSimulationTraceProviderForTesting(null); cpu.getBtnCpuSimulate().fire(); });
            await(() -> main.getCpuSimulationModalController().getReadyScrollPane().isVisible());
            fx(() -> {
                var modal=main.getCpuSimulationModalController(); var session=modal.getSession();
                modal.getBtnPlayPause().fire();
                require(modal.getPlaybackTimeline().getStatus()==javafx.animation.Animation.Status.RUNNING,route+": actual timer playing before close");
                if(route.equals("backdrop"))backdrop(); else main.openApiModal();
                require(session.isClosed(),route+": playing session disposed");
                require(modal.getSession()==null && modal.getCurrentTrace()==null && modal.getCurrentSnapshot()==null,route+": playing model references cleared");
                require(modal.getPlaybackTimeline().getStatus()==javafx.animation.Animation.Status.STOPPED,route+": playing timer stopped");
                require(modal.getTableProcesses().getItems().isEmpty(),route+": table model cleared");
                require(!main.isCpuSimulationModalActive(),route+": simulation no longer active");
                require(cpu.getCurrentResponse()==mainResult[0],route+": playing close preserves main result");
                if(route.equals("replacement"))main.closeModal();
            });
        }
    }
    private void backdrop() {
        var overlay=scene.lookup("#modalOverlay");
        require(overlay!=null,"Backdrop Node exists in real FXML shell");
        Event.fireEvent(overlay,new MouseEvent(MouseEvent.MOUSE_CLICKED,0,0,0,0,MouseButton.PRIMARY,1,false,false,false,false,true,false,false,true,false,false,new PickResult(overlay,0,0)));
    }
    private void require(boolean pass,String message) { checks++; if(!pass)throw new AssertionError(message); }
    private void await(BooleanSupplier condition) throws Exception {
        long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(10);
        while(System.nanoTime()<end) { boolean[] done={false}; fx(() -> done[0]=condition.getAsBoolean()); if(done[0])return; Thread.sleep(30); }
        throw new AssertionError("Owner review wait timed out");
    }
    private void fx(Runnable action) throws Exception { FutureTask<Void> work=new FutureTask<>(action,null); Platform.runLater(work); work.get(15,TimeUnit.SECONDS); }
    public static void main(String[] args) { launch(args); }
}

