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
public final class CpuComparisonLifecycleReviewRunner extends Application {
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
                System.out.println("CPU_COMPARISON_LIFECYCLE_REVIEW_PASS checks="+checks);
                Platform.exit();
            }
            catch (Throwable failure) { failure.printStackTrace(); System.exit(1); }
        }, "comparison-owner-review").start();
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
        CpuResponse[] mainResult={null}; fx(() -> mainResult[0]=cpu.getCurrentResponse());
        for (String route : new String[]{"header","footer","escape","main","navigation","hide"}) {
            CountDownLatch started=new CountDownLatch(1), interrupted=new CountDownLatch(1);
            fx(() -> {
                cpu.setComparisonServiceForTesting(new DefaultCpuComparisonService(request -> {
                    started.countDown();
                    try { new CountDownLatch(1).await(); }
                    catch(InterruptedException expected) { interrupted.countDown(); throw expected; }
                    throw new AssertionError("Unreachable scheduler release");
                }));
                cpu.getBtnCpuCompare().fire();
                require(main.isCpuComparisonModalActive(),route+": overlay opens");
                require(main.getCpuComparisonModalController().getLoadingView().isVisible(),route+": loading immediate");
                require(main.getCpuComparisonModalController().getCurrentResult()==null,route+": prior result cleared");
            });
            require(started.await(3,TimeUnit.SECONDS),route+": worker entered blocked scheduler");
            fx(() -> {
                var modal=main.getCpuComparisonModalController();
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
                future[0]=cpu.getActiveComparisonTask(); generation[0]=cpu.getComparisonGeneration();
                var modal=main.getCpuComparisonModalController();
                switch(route) {
                    case "header" -> modal.getBtnCloseHeader().fire();
                    case "footer" -> modal.getBtnModalClose().fire();
                    case "escape" -> Event.fireEvent(scene.getFocusOwner(),new KeyEvent(KeyEvent.KEY_PRESSED,"","",KeyCode.ESCAPE,false,false,false,false));
                    case "navigation" -> main.showView("graph");
                    case "hide" -> window.hide();
                    default -> main.closeModal();
                }
            });
            require(interrupted.await(3,TimeUnit.SECONDS),route+": close interrupts scheduler without releasing it");
            fx(() -> {
                require(future[0].isCancelled(),route+": Future cancelled");
                require(cpu.getComparisonGeneration()>generation[0],route+": stale generation invalidated");
                require(!main.isCpuComparisonModalActive(),route+": overlay no longer active");
                require(cpu.getCurrentResponse()==mainResult[0],route+": main result unchanged");
                if(!window.isShowing())window.show();
                if(route.equals("navigation"))main.showView("cpu");
                cpu.setComparisonServiceForTesting(new DefaultCpuComparisonService());
                cpu.getTxtQuantum().setText("7"); cpu.getBtnCpuCompare().fire();
            });
            await(() -> main.getCpuComparisonModalController().getReadyScrollPane().isVisible());
            fx(() -> {
                require(main.getCpuComparisonModalController().getCurrentSnapshot().getQuantum()==7,route+": reopening captures new config");
                require(main.getCpuComparisonModalController().getTableComparison().getItems().size()==6,route+": fresh comparison completes all six");
                require(cpu.getCurrentResponse()==mainResult[0],route+": reopening still preserves main result");
                main.closeModal(); cpu.getTxtQuantum().setText("3");
            });
            await(() -> scene.getFocusOwner()==cpu.getBtnCpuCompare());
            fx(() -> require(scene.getFocusOwner()==cpu.getBtnCpuCompare(),route+": focus returns to Compare after closing ready result"));
        }
        for(String theme : new String[]{"light","dark"}) {
            fx(() -> { ThemeManager.applyTheme(theme); window.setWidth(1100); window.setHeight(720); cpu.getBtnCpuCompare().fire(); });
            await(() -> main.getCpuComparisonModalController().getReadyScrollPane().isVisible());
            fx(() -> {}); Thread.sleep(150);
            fx(() -> {
                scene.getRoot().applyCss(); scene.getRoot().layout();
                var modal=main.getCpuComparisonModalController();
                var first=modal.getCardAvgWait(); var second=modal.getCardAvgTurnaround();
                double available=first.getParent().getLayoutBounds().getWidth();
                require(available<900,"1100px window exercises actual inner body below900: "+available);
                require(second.getLayoutY()>first.getLayoutY(),theme+": actual inner body below900 stacks cards; available="+available);
                main.closeModal();
            });
        }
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
