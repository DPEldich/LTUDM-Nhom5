package com.algorithmstudio;

import com.algorithmstudio.controller.*;
import com.algorithmstudio.util.*;
import javafx.application.*;
import javafx.fxml.FXMLLoader;
import javafx.scene.*;
import javafx.scene.control.*;
import javafx.stage.Stage;
import javafx.embed.swing.SwingFXUtils;
import javax.imageio.ImageIO;
import java.nio.file.*;
import java.util.concurrent.*;

public final class AdvancedInputUiValidationRunner extends Application {
    private Scene scene; private MainController main; private Stage stage; private int checks;
    @Override public void start(Stage stage) {
        this.stage = stage;
        new Thread(() -> {
            try { suite(); System.out.println("ADVANCED_UI_PASS checks=" + checks); Platform.runLater(stage::close); System.exit(0); }
            catch (Throwable e) { e.printStackTrace(); System.exit(1); }
        }).start();
    }
    private void suite() throws Exception {
        fx(() -> {
            try {
                AppState.getInstance().setCurrentUser(AppState.getInstance().findUser("demo"));
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/main.fxml"));
                scene = new Scene(loader.load(), 1366, 768); main = loader.getController();
                ThemeManager.setScene(scene); ThemeManager.applyTheme("light"); stage.setScene(scene); stage.show(); main.showView("graph");
            } catch(Exception e) { throw new RuntimeException(e); }
        });
        pause();
        fx(() -> button("btnAdvancedGraph").fire()); pause();
        fx(() -> {
            require(!button("btnApply").isDisabled(), "Default graph valid");
            require(button("btnApplyRun").getText().equals("Áp dụng & Phân tích"), "Graph copy");
            require(scene.lookup("#graphPayload") == null, "Main raw editor removed");
            TextArea editor = main.getSharedInputModalController().getEditorControl(); editor.setText("broken");
            require(button("btnApply").isDisabled(), "Editing invalidates normalized data");
            button("inputValidate").fire(); require(button("btnApplyRun").isDisabled(), "Parse errors block run");
            main.getSharedInputModalController().selectTab(0);
            screenshot("graph_parse_error"); button("btnCancel").fire();
        }); pause();
        fx(() -> { require(label("graphNodeCount").getText().equals("12") && label("graphEdgeCount").getText().equals("18"), "Cancel preserves committed graph"); button("btnAdvancedGraph").fire(); }); pause();
        fx(() -> {
            ((TextField)scene.lookup("#inputSource")).setText("B"); button("inputValidate").fire();
            require(!button("btnApply").isDisabled(), "Updated source validates"); screenshot("graph_valid_light"); button("btnApply").fire();
        }); pause();
        fx(() -> {
            require(((TextField)scene.lookup("#sourceNode")).getText().equals("B"), "Apply synchronizes source");
            button("btnGraphReset").fire(); button("btnAdvancedGraph").fire();
        }); pause();
        fx(() -> { button("btnApplyRun").fire(); }); pause();
        fx(() -> {
            require(label("resultCost").getText().equals("16"), "Protected graph result cost");
            require(label("resultPath").getText().equals("A → C → E → F → H → I → J → L"), "Protected graph result path");
        });
        fx(() -> main.showView("cpu")); pause();
        fx(() -> button("btnAdvancedCpu").fire()); pause();
        fx(() -> {
            require(!button("btnApplyRun").isDisabled(), "CPU default validates");
            require(scene.lookup("#inputSource") == null, "Graph config cleared for CPU");
            require(scene.lookup("#cpuPayload") == null, "CPU main raw editor removed");
            ((TextField)scene.lookup("#inputQuantum")).setText("0"); button("inputValidate").fire();
            require(button("btnApplyRun").isDisabled(), "Invalid RR quantum blocks run");
            ((TextField)scene.lookup("#inputQuantum")).setText("3"); button("inputValidate").fire();
            ThemeManager.applyTheme("dark"); screenshot("cpu_valid_dark"); button("btnCancel").fire();
        }); pause();
        fx(() -> { require(((TextField)scene.lookup("#txtQuantum")).getText().equals("3"), "CPU cancel retains quantum"); button("btnAdvancedCpu").fire(); }); pause();
        fx(() -> {
            var shell = main.getSharedInputModalController();
            shell.setFormatOptions(java.util.List.of("JSON","Plaintext","CSV"),"CSV");
            shell.setEditorText("name,arrival,burst,priority\nP1,0,5,2\nP2,1,3,1\nP3,2,6,4\nP4,3,2,3\nP5,5,4,2\nP6,6,5,1");
            button("inputNormalize").fire(); require(!button("btnApplyRun").isDisabled(), "CSV CPU validates");
            require(((TextArea)scene.lookup("#txtNormalizedPreview")).getText().contains("\"arrival\""), "CPU canonical field names");
            button("btnApplyRun").fire();
        });
        awaitCondition(() -> !((CpuController) main.getController("cpu")).isBusy() && label("valAvgWait") != null && !label("valAvgWait").getText().isEmpty());
        fx(() -> {
            // Handtrace math proof: P1-P6 q=3: WT = [8, 2, 14, 6, 14, 14], sum = 58, avg = 58/6 = 9.666... -> formatted 9.67
            require(label("valAvgWait").getText().equals("9.67"), "CPU RR wait true math proof");
            require(label("valMakespan").getText().equals("25"), "CPU RR makespan unchanged");
            require(((TableView<?>)scene.lookup("#tableCpu")).getItems().size()==6, "CPU metrics table unchanged");
            button("btnCpuReset").fire();
        });
        awaitCondition(() -> !((CpuController) main.getController("cpu")).isBusy());
        fx(() -> button("btnAdvancedCpu").fire()); pause();
        fx(() -> {
            var shell = main.getSharedInputModalController();
            shell.setEditorText("[]"); // deliberately bypass edit listener to simulate stale normalized state
            require(!button("btnApply").isDisabled(), "Valid preview existed before stale source injection");
            button("btnApply").fire();
            require(scene.lookup("#modalOverlay").isVisible(), "Apply guard keeps invalid draft open");
            require(button("btnApply").isDisabled(), "Apply guard disables stale preview");
            require(label("cpuDataSummary").getText().equals("6 tiến trình • JSON"), "Invalid stale draft never commits");
            button("btnSample").fire(); shell.setEditorText("[{\"name\":\"P1\",\"arrival\":0}]"); button("inputValidate").fire();
            require(((ListView<?>)scene.lookup("#lstValidationDiagnostics")).getItems().get(0).toString().startsWith("Lỗi dữ liệu"), "Missing field validation taxonomy");
            shell.setEditorText("[broken"); button("inputValidate").fire();
            require(((ListView<?>)scene.lookup("#lstValidationDiagnostics")).getItems().get(0).toString().startsWith("Lỗi cú pháp"), "Syntax taxonomy");
            button("btnCancel").fire();
        }); pause();
        java.util.concurrent.atomic.AtomicInteger commits = new java.util.concurrent.atomic.AtomicInteger();
        GraphInputModalController[] session = new GraphInputModalController[1];
        String[] raw = new String[1];
        fx(() -> {
            main.showView("graph"); button("btnAdvancedGraph").fire(); raw[0] = main.getSharedInputModalController().getEditorText();
            main.closeModal();
            var shell = main.openSharedInputModal("Kiểm tra đọc tệp", "JSON → JSON", scene.lookup("#btnAdvancedGraph"));
            session[0] = new GraphInputModalController(shell,raw[0],raw[0],"Dijkstra","Undirected","A","L",(r,run)->commits.incrementAndGet());
        }); pause();
        Path file = Path.of("target", "graph-ui-input.json"); Files.writeString(file,raw[0]);
        try {
            fx(() -> {
                require(session[0].loadFile(file.toFile()), "Graph file input loads");
                require(!main.getSharedInputModalController().getEditorControl().isEditable(), "File preview readonly");
                require(!button("btnApply").isDisabled(), "File validates before apply");
                button("btnApply").fire(); require(commits.get()==1,"File apply delivers request exactly once");
            });
        } finally { Files.deleteIfExists(file); }
        responsiveQa();
        keyboardQa();
        finalRegression();
    }
    private void keyboardQa() throws Exception {
        fx(() -> { main.showView("cpu"); button("btnAdvancedCpu").fire(); }); pause();
        fx(() -> {
            require(!button("btnCpuRun").isDefaultButton(),"Background CPU default action suspended");
            main.getSharedInputModalController().getEditorControl().requestFocus();
        }); pause();
        Node[] previous = new Node[1];
        fx(() -> { previous[0]=scene.getFocusOwner(); key(javafx.scene.input.KeyCode.TAB,false); }); pause();
        fx(() -> { require(scene.getFocusOwner()!=previous[0],"Tab changes focus"); require(inModal(scene.getFocusOwner()),"Tab stays in modal"); key(javafx.scene.input.KeyCode.TAB,true); }); pause();
        fx(() -> { require(inModal(scene.getFocusOwner()),"ShiftTab stays in modal"); key(javafx.scene.input.KeyCode.ESCAPE,false); }); pause();
        fx(() -> {
            require(!scene.lookup("#modalOverlay").isVisible(),"Escape closes advanced modal");
            require(scene.getFocusOwner()==scene.lookup("#btnAdvancedCpu"),"Escape restores trigger focus");
            require(button("btnCpuRun").isDefaultButton(),"Background default action restored");
        });
    }
    private void key(javafx.scene.input.KeyCode code, boolean shift) {
        scene.getFocusOwner().fireEvent(new javafx.scene.input.KeyEvent(javafx.scene.input.KeyEvent.KEY_PRESSED,"","",code,shift,false,false,false));
    }
    private boolean inModal(Node node) {
        for(Node current=node;current!=null;current=current.getParent()) if(current==scene.lookup("#modalCardContainer"))return true;
        return false;
    }
    private void finalRegression() throws Exception {
        fx(() -> {
            main.showView("graph"); button("btnGraphReset").fire();
            var container = (javafx.scene.layout.StackPane)scene.lookup("#graphCanvasContainer");
            var canvas = (com.algorithmstudio.component.GraphCanvas)container.getChildren().get(0);
            var image = canvas.captureImage(); require(image.getWidth()>0 && image.getHeight()>0,"Graph PNG capture valid");
            try {
                Path dir = Path.of("docs/ui/screenshots/advanced-input");
                require(ImageIO.write(SwingFXUtils.fromFXImage(image,null),"png",dir.resolve("graph_png_export.png").toFile()),"PNG encoder available");
            } catch(Exception e) { throw new RuntimeException(e); }
            main.showView("cpu"); button("btnCpuReset").fire();
        });
        awaitCondition(() -> !((CpuController) main.getController("cpu")).isBusy());
        fx(() -> {
            var gantt = (com.algorithmstudio.component.GanttChartPane)((javafx.scene.layout.StackPane)scene.lookup("#ganttContainer")).getChildren().get(0);
            require(gantt.getTrack().getChildren().size()==10,"RR Gantt sample segments unchanged");
            var table = (TableView<com.algorithmstudio.model.ProcessMetric>)scene.lookup("#tableCpu");
            StringBuilder csv = new StringBuilder("Process,Arrival,Burst,Priority,Completion,Waiting\n");
            for(var m : table.getItems()) csv.append(com.algorithmstudio.service.input.InputSupport.csvField(m.getProcessName())).append(',').append(m.getArrival()).append(',').append(m.getBurst()).append(',').append(m.getPriority()).append(',').append(m.getCompletion()).append(',').append(m.getWaiting()).append('\n');
            require(csv.toString().startsWith("Process,Arrival,Burst,Priority,Completion,Waiting\nP1,0,5,2,13,8\n"),"CSV sample header and row unchanged");
            require(csv.toString().lines().count()==7,"CSV six process rows");
            main.setSidebarState(false); main.toggleSidebar(); require(AppState.getInstance().isSidebarCollapsed(),"Sidebar toggle intact"); main.toggleSidebar(); require(!AppState.getInstance().isSidebarCollapsed(),"Sidebar restore intact");
            ThemeManager.applyTheme("light"); ThemeManager.applyTheme("dark"); ThemeManager.applyTheme("light");
            require(new java.util.HashSet<>(scene.getStylesheets()).size()==scene.getStylesheets().size(),"Atomic theme no duplicate sheets");
            main.showView("account"); require(scene.lookup("#modalOverlay")!=null,"Account loads within shell");
            main.openUpdateModal(); require(scene.lookup("#txtUsername")!=null,"Account update modal loads"); main.closeModal();
            main.openApiModal(); require(scene.lookup("#modalOverlay").isVisible(),"API modal works"); main.closeModal();
            main.openAuthModal("login"); require(scene.lookup("#loginUsername")!=null,"Auth modal works"); main.closeModal();
            AppState.getInstance().setCurrentUser(null); main.openAuthModal("login"); main.closeModal();
            require(scene.lookup("#modalOverlay").isVisible(),"Unauthenticated login cannot dismiss");
            AppState.getInstance().setCurrentUser(AppState.getInstance().findUser("demo")); main.closeModal();
        });
    }
    private void responsiveQa() throws Exception {
        for (String domain : java.util.List.of("graph","cpu")) {
            fx(() -> { main.showView(domain); button(domain.equals("graph") ? "btnAdvancedGraph" : "btnAdvancedCpu").fire(); }); pause();
            for (String theme : java.util.List.of("light","dark")) {
                fx(() -> ThemeManager.applyTheme(theme));
                for (int[] viewport : java.util.List.of(new int[]{1366,768},new int[]{1440,900},new int[]{1920,1080},new int[]{940,640})) {
                    fx(() -> { stage.setWidth(viewport[0] + stage.getWidth()-scene.getWidth()); stage.setHeight(viewport[1] + stage.getHeight()-scene.getHeight()); main.getSharedInputModalController().selectTab(0); }); pause();
                    fx(() -> {
                        scene.getRoot().applyCss(); scene.getRoot().layout();
                        for(String selector : java.util.List.of(".advanced-modal-head",".advanced-modal-foot")) {
                            Node node = scene.lookup(selector); var bounds = node.localToScene(node.getLayoutBounds());
                            require(bounds.getMinX()>=0 && bounds.getMaxX()<=scene.getWidth()+1 && bounds.getMinY()>=0 && bounds.getMaxY()<=scene.getHeight()+1,"Full bounds " + domain + theme + selector);
                        }
                        Node editor = scene.lookup("#txtRawEditor"); require(editor.getLayoutBounds().getWidth()>=250 && editor.getLayoutBounds().getHeight()>=180,"Usable editor " + domain + theme);
                        require(!((TextArea)scene.lookup("#txtNormalizedPreview")).isEditable(),"Readonly canonical preview");
                        require(scene.lookup("#txtRawEditor").getAccessibleText()!=null,"Editor accessible name");
                        require(scene.lookup("#inputMode")!=null && main.getSharedInputModalController().getFormatControl().getParent()!=null,"Input configuration controls visible");
                        require(!((Button)scene.lookup("#btnApplyRun")).isDefaultButton(),"Multiline default action safeguard");
                        screenshot(domain+"_"+theme+"_"+viewport[0]+"x"+viewport[1]);
                    });
                }
            }
            fx(() -> main.closeModal()); pause();
        }
    }
    private Button button(String id) { return (Button)scene.lookup("#" + id); }
    private Label label(String id) { return (Label)scene.lookup("#" + id); }
    private void require(boolean ok, String label) { checks++; if (!ok) throw new AssertionError(label); }
    private void screenshot(String name) {
        try { scene.getRoot().applyCss(); scene.getRoot().layout(); Path dir = Path.of("docs/ui/screenshots/advanced-input"); Files.createDirectories(dir); ImageIO.write(SwingFXUtils.fromFXImage(scene.snapshot(null),null),"png",dir.resolve(name + ".png").toFile()); }
        catch(Exception e) { throw new RuntimeException(e); }
    }
    private void pause() throws InterruptedException { Thread.sleep(300); }
    private void awaitCondition(java.util.concurrent.Callable<Boolean> condition) throws Exception {
        long deadline = System.currentTimeMillis() + 8000;
        while (System.currentTimeMillis() < deadline) {
            final boolean[] result = new boolean[1];
            fx(() -> {
                try {
                    result[0] = Boolean.TRUE.equals(condition.call());
                } catch (Exception e) {
                    result[0] = false;
                }
            });
            if (result[0]) return;
            Thread.sleep(30);
        }
        throw new AssertionError("Condition timed out after 8000ms");
    }
    private void fx(Runnable work) throws Exception {
        FutureTask<Void> task = new FutureTask<>(work, null); Platform.runLater(task); task.get(15,TimeUnit.SECONDS);
    }
    public static void main(String[] args) { launch(args); }
}
