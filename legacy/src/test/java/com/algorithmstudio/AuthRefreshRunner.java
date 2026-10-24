package com.algorithmstudio;
import com.algorithmstudio.controller.LoginController;
import com.algorithmstudio.util.*;
import javafx.application.*;
import javafx.fxml.*;
import javafx.scene.*;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Stage;
import javafx.embed.swing.SwingFXUtils;
import javax.imageio.ImageIO;
import java.nio.file.*;
import java.util.concurrent.*;

public class AuthRefreshRunner extends Application {
    private Stage stage; private Scene scene; private LoginController controller; private int checks;
    private void check(boolean value,String message){checks++;if(!value)throw new AssertionError(message);}
    private void fx(Runnable action)throws Exception{FutureTask<Void> task=new FutureTask<>(action,null);Platform.runLater(task);task.get(10,TimeUnit.SECONDS);}
    private Button button(String id){return (Button)scene.lookup("#"+id);}
    private TextField field(String id){return (TextField)scene.lookup("#"+id);}
    private void capture(String name){try{scene.getRoot().applyCss();scene.getRoot().layout();Path dir=Path.of("docs/ui/screenshots/auth-refresh");Files.createDirectories(dir);ImageIO.write(SwingFXUtils.fromFXImage(scene.snapshot(null),null),"png",dir.resolve(name+".png").toFile());}catch(Exception e){throw new RuntimeException(e);}}
    public void start(Stage s){stage=s;Platform.setImplicitExit(false);new Thread(()->{try{review();fx(stage::close);System.out.println("AUTH_REFRESH_PASS checks="+checks);Platform.exit();}catch(Throwable e){e.printStackTrace();System.exit(1);}},"auth-refresh-review").start();}
    private void review()throws Exception{
        fx(()->{try{FXMLLoader loader=new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/login.fxml"));scene=new Scene(loader.load(),1024,640);controller=loader.getController();ThemeManager.setScene(scene);stage.setScene(scene);stage.show();}catch(Exception e){throw new RuntimeException(e);}});
        Thread.sleep(500);
        fx(()->{
            check(scene.lookup("#authStory").isManaged(),"Wide layout shows story");
            check(field("loginUsername").getText().equals("demo"),"Demo credentials preserved");
            check(Math.abs(button("tabLogin").getWidth()-button("tabRegister").getWidth())<1,"Tab buttons have equal widths");
            capture("desktop-login-light");button("tabRegister").fire();
        });
        Thread.sleep(80);
        fx(()->{Node p=scene.lookup("#panelRegister");check(p.getTranslateX()>0&&p.getTranslateX()<28,"Actual sliding register intermediate state");check(p.getOpacity()>0&&p.getOpacity()<1,"Actual fading intermediate state");button("tabLogin").fire();button("tabRegister").fire();});
        Thread.sleep(320);
        fx(()->{
            check(scene.lookup("#panelRegister").isVisible(),"Rapid switch settles on register");
            check(!scene.lookup("#panelLogin").isManaged(),"Hidden form excluded from layout");
            check(scene.lookup("#panelRegister").getTranslateX()==0,"Final transform reset");
            check(scene.getFocusOwner()==field("regUsername"),"Focus follows final form");
            capture("desktop-register-light");
            Node submit=button("btnSubmitRegister");
            check(submit.localToScene(submit.getBoundsInLocal()).getMaxY()<scene.getHeight(),"Desktop register action fits viewport");
            button("btnSubmitRegister").fire();
            check(!((Label)scene.lookup("#msgRegister")).getText().isBlank(),"Required field validation preserved");
            field("regUsername").setText("demo");field("regPassword").setText("pass");field("regFullName").setText("Test User");button("btnSubmitRegister").fire();
            check(((Label)scene.lookup("#msgRegister")).getText().contains("tồn tại"),"Duplicate username validation preserved");
            ThemeManager.applyTheme("dark");capture("desktop-register-dark");
            stage.setWidth(720+stage.getWidth()-scene.getWidth());stage.setHeight(520+stage.getHeight()-scene.getHeight());
        });
        Thread.sleep(250);
        fx(()->{
            check(!scene.lookup("#authStory").isManaged(),"Narrow layout hides story");
            ScrollPane scroll=(ScrollPane)scene.getRoot();scroll.setVvalue(1);
            check(scene.lookup("#authShell").getBoundsInParent().getWidth()<=scene.getWidth(),"Narrow card fits width");
            ThemeManager.applyTheme("light");capture("compact-register-light");
            scroll.setVvalue(0);capture("compact-register-top-light");
            field("regUsername").setText("auth_refresh_test");field("regPassword").setText("test_pass");field("regFullName").setText("Người dùng mới");button("btnSubmitRegister").fire();
            check(AppState.getInstance().findUser("auth_refresh_test")!=null,"Registration adds local user");
            check(field("loginUsername").getText().equals("auth_refresh_test"),"Registration copies new username to login");
        });
        Thread.sleep(300);
        fx(()->{
            check(scene.lookup("#panelLogin").isVisible(),"Registration returns to login");
            check(((Label)scene.lookup("#msgLogin")).getText().contains("thành công"),"Success survives transition");
            field("loginPassword").setText("wrong");button("btnSubmitLogin").fire();
            check(((Label)scene.lookup("#msgLogin")).getText().contains("không đúng"),"Invalid password feedback preserved");
            field("loginPassword").setText("test_pass");
            try{var primary=App.class.getDeclaredField("primaryStage");primary.setAccessible(true);primary.set(null,stage);}catch(Exception e){throw new RuntimeException(e);}
            button("btnSubmitLogin").fire();
            check(AppState.getInstance().getCurrentUser().getUsername().equals("auth_refresh_test"),"Valid login authenticates");
            check(stage.getScene()!=scene,"Valid login opens actual main scene");
            check(scene.lookup("#authShell").getOpacity()==1,"Detached auth has no running entrance effect");
        });
    }
    public static void main(String[]args){launch(args);}
}
