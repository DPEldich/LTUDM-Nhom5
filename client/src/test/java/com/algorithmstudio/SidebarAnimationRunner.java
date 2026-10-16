package com.algorithmstudio;
import com.algorithmstudio.controller.MainController;
import com.algorithmstudio.util.*;
import javafx.application.*;
import javafx.fxml.*;
import javafx.scene.*;
import javafx.scene.control.Button;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import java.util.concurrent.*;

/** Checks real intermediate layout, interruption and cleanup, rather than Timeline configuration. */
public class SidebarAnimationRunner extends Application {
    private Stage stage; private MainController main; private Scene scene; private VBox sidebar; private int checks;
    private void check(boolean ok,String message){checks++;if(!ok)throw new AssertionError(message);}
    private void fx(Runnable action)throws Exception{FutureTask<Void> t=new FutureTask<>(action,null);Platform.runLater(t);t.get(5,TimeUnit.SECONDS);}
    public void start(Stage s){stage=s;Platform.setImplicitExit(false);new Thread(()->{try{review();fx(stage::close);System.out.println("SIDEBAR_ANIMATION_PASS checks="+checks);Platform.exit();}catch(Throwable e){e.printStackTrace();System.exit(1);}},"sidebar-animation-review").start();}
    private void review()throws Exception{
        fx(()->{try{
            AppState.getInstance().setSidebarCollapsed(false);
            AppState.getInstance().setCurrentUser(AppState.getInstance().findUser("demo"));
            FXMLLoader loader=new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/main.fxml"));
            scene=new Scene(loader.load(),1366,768);main=loader.getController();ThemeManager.setScene(scene);stage.setScene(scene);stage.show();
            sidebar=(VBox)scene.lookup("#sidebar");scene.getRoot().applyCss();scene.getRoot().layout();
            check(main.getBrandTitle()!=null&&"Algorithms Studio".equals(main.getBrandTitle().getText()),"Brand title is EXACT Algorithms Studio");
            check(main.getBrandLogoView()!=null&&main.getBrandLogoView().getImage()!=null,"Triangle logo ImageView is loaded");
            check(scene.lookup("#btnApiContract")==null,"API contract button removed from topbar");
            check(scene.lookup("#breadcrumbCurrent")==null,"Redundant breadcrumb removed from header");
        }catch(Exception e){throw new RuntimeException(e);}});
        Thread.sleep(250);
        fx(()->{
            check(((Button)scene.lookup("#btnSidebarToggle")).getTooltip().getText().contains("Thu gọn"),"Expanded tooltip indicates collapse action");
            ((Button)scene.lookup("#btnSidebarToggle")).fire();
            check(AppState.getInstance().isSidebarCollapsed(),"Target changes immediately");
        });
        Thread.sleep(80);
        fx(()->{
            check(sidebar.getWidth()>56&&sidebar.getWidth()<248,"Collapse has a real intermediate width");
            check(sidebar.getClip()!=null,"Text cannot overflow shrinking sidebar");
            check(main.getBrandLogoView().getRotate()>0.0,"Logo ImageView has intermediate 360-degree rotation");
            double width=sidebar.getWidth();main.toggleSidebar();
            check(Math.abs(sidebar.getPrefWidth()-width)<1,"Reversal continues at current position");
        });
        Thread.sleep(450);
        fx(()->{
            check(Math.abs(sidebar.getWidth()-248)<1,"Interrupted collapse settles expanded");
            check(!sidebar.getStyleClass().contains("sidebar-collapsed"),"Expanded presentation restored");
            check(main.getBrandLogoView().getRotate()==0.0,"Logo rotation normalized to 0.0 after settling");
            main.toggleSidebar();main.toggleSidebar();main.toggleSidebar();
        });
        Thread.sleep(450);
        fx(()->{
            check(Math.abs(sidebar.getWidth()-56)<1,"Rapid toggles settle at latest target");
            check(sidebar.getStyleClass().contains("sidebar-collapsed"),"Compact presentation applied");
            check(((Button)scene.lookup("#btnNavGraph")).getText().isEmpty(),"Compact buttons keep icons only");
            check(!scene.lookup("#brandCopy").isManaged(),"Compact text does not take layout space");
            check(((Button)scene.lookup("#btnSidebarToggle")).getTooltip().getText().contains("Mở"),"Compact tooltip indicates open action");
            check(main.getBrandLogoView().getRotate()==0.0,"Rotation normalized to 0.0 after rapid toggles settle");
            main.toggleSidebar();
        });
        Thread.sleep(80);
        fx(()->{
            check(sidebar.getWidth()>56&&sidebar.getWidth()<248,"Expansion has a real intermediate width");
            ThemeManager.toggleTheme();
            main.disposePermanently();
            check(Math.abs(sidebar.getPrefWidth()-248)<1,"Disposal settles width and cancels playback");
            check(main.getBrandLogoView().getRotate()==0.0,"Disposal normalizes logo rotation");
            check(main.getLogoSpinTimeline()==null,"Disposal cancels logo rotation timeline");
        });
        Thread.sleep(250);
        fx(()->check(Math.abs(sidebar.getPrefWidth()-248)<1,"No old animation callback changes disposed shell"));
    }
    public static void main(String[]args){launch(args);}
}
