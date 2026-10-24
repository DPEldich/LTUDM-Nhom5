package com.algorithmstudio;
import com.algorithmstudio.util.*;
import javafx.application.*;
import javafx.scene.*;
import javafx.scene.control.*;
import javafx.stage.Stage;
import javafx.embed.swing.SwingFXUtils;
import javax.imageio.ImageIO;
import java.nio.file.*;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;

public class SceneTransitionRunner extends Application {
 private Stage stage; private int checks;
 private void check(boolean ok,String msg){checks++;if(!ok)throw new AssertionError(msg);}
 private void fx(Runnable r)throws Exception{FutureTask<Void> t=new FutureTask<>(r,null);Platform.runLater(t);t.get(10,TimeUnit.SECONDS);}
 private void await(BooleanSupplier condition)throws Exception{long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(8);while(System.nanoTime()<end){FutureTask<Boolean> t=new FutureTask<>(condition::getAsBoolean);Platform.runLater(t);if(t.get(5,TimeUnit.SECONDS))return;Thread.sleep(15);}throw new AssertionError("Transition did not finish");}
 private void capture(String name){try{Path dir=Path.of("docs/ui/screenshots/scene-transition");Files.createDirectories(dir);ImageIO.write(SwingFXUtils.fromFXImage(stage.getScene().snapshot(null),null),"png",dir.resolve(name+".png").toFile());}catch(Exception e){throw new RuntimeException(e);}}
 public void start(Stage s){stage=s;Platform.setImplicitExit(false);new Thread(()->{try{review();fx(stage::close);System.out.println("SCENE_TRANSITION_PASS checks="+checks);Platform.exit();}catch(Throwable e){e.printStackTrace();System.exit(1);}},"scene-transition-review").start();}
 private void review()throws Exception{
  fx(()->{AppState.getInstance().setCurrentUser(null);new App().start(stage);});Thread.sleep(450);
  fx(()->{((Button)stage.getScene().lookup("#btnSubmitLogin")).fire();check(AppSceneTransition.isActive(),"Login starts transition");Scene bridge=stage.getScene();App.enterWorkspace();check(stage.getScene()==bridge,"Duplicate request ignored");App.logout();check(AppState.getInstance().isLoggedIn(),"Conflicting logout ignored during transition");});
  Thread.sleep(200);fx(()->capture("login-bridge"));
  await(()->!AppSceneTransition.isActive());
  fx(()->{check(stage.getScene().lookup("#sidebar")!=null,"Actual workspace appears");check(stage.getScene().lookup("#sceneTransitionCover")==null,"Cover removed");check(!stage.getScene().lookup("#sidebar").isDisabled(),"Workspace enabled");AppState.getInstance().setCurrentTheme("dark");ThemeManager.applyTheme("dark");App.logout();check(!AppState.getInstance().isLoggedIn(),"Logout clears user immediately");check(AppSceneTransition.isActive(),"Logout starts transition");});
  Thread.sleep(200);fx(()->capture("logout-bridge-dark"));
  await(()->!AppSceneTransition.isActive());
  fx(()->{check(stage.getScene().lookup("#loginUsername")!=null,"Actual auth scene appears");check(stage.getScene().lookup("#sceneTransitionCover")==null,"Logout cover removed");check(stage.getScene().getFocusOwner()==stage.getScene().lookup("#loginUsername"),"Focus restored to login");((Button)stage.getScene().lookup("#btnSubmitLogin")).fire();});
  await(()->!AppSceneTransition.isActive());
  fx(()->{check(stage.getScene().lookup("#sidebar")!=null,"Login works again after logout");App.logout();stage.hide();check(!AppSceneTransition.isActive(),"Hiding cancels transition");});
  Thread.sleep(400);
  fx(()->check(!AppSceneTransition.isActive(),"No delayed transition restarts after hiding"));
 }
 public static void main(String[]args){launch(args);}
}
