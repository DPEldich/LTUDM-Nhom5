package com.algorithmstudio;

import com.algorithmstudio.component.GanttChartPane;
import com.algorithmstudio.controller.CpuController;
import com.algorithmstudio.controller.MainController;
import com.algorithmstudio.model.CpuResponse;
import com.algorithmstudio.model.GanttSegment;
import com.algorithmstudio.model.ProcessMetric;
import com.algorithmstudio.util.AppState;
import com.algorithmstudio.util.ThemeManager;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.embed.swing.SwingFXUtils;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

import javax.imageio.ImageIO;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

/**
 * Focused UI and layout validation runner for ADV-01C:
 * - 6 algorithm toggle buttons (2 rows x 3 equal percent columns, 36px fixed height, 8px gaps)
 * - Single ToggleGroup invariant (always exactly 1 selected, cannot untoggle current)
 * - Applicable parameter containers (RR, Priority, MLFQ 4 fields, non-parametric FCFS/SJF/SRTF)
 * - Sidebar scrolling in compact/small viewports (no clipped actions)
 * - Modal draft MLFQ values, cancel/apply/apply-and-run behaviors
 * - Genuine scheduling execution for all 6 algorithms with mathematically proven metrics
 * - GanttChartPane scrollability and track/tick alignment up to high segment counts
 * - Multi-viewport visual QA screenshots across light/dark themes
 */
public final class CpuAdv01cUiValidationRunner extends Application {

    private Stage stage;
    private Scene scene;
    private MainController main;
    private CpuController cpu;
    private int checks = 0;

    @Override
    public void start(Stage stage) {
        this.stage = stage;
        new Thread(() -> {
            try {
                runSuite();
                System.out.println("CPU_ADV01C_UI_PASS checks=" + checks);
                Platform.runLater(stage::close);
                System.exit(0);
            } catch (Throwable t) {
                t.printStackTrace();
                Platform.runLater(stage::close);
                System.exit(1);
            }
        }, "adv01c-ui-test-thread").start();
    }

    private void runSuite() throws Exception {
        // 1. Initialize Application Shell and navigate to CPU Workspace
        fx(() -> {
            try {
                AppState.getInstance().setCurrentUser(AppState.getInstance().findUser("demo"));
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/main.fxml"));
                scene = new Scene(loader.load(), 1366, 768);
                main = loader.getController();
                ThemeManager.setScene(scene);
                ThemeManager.applyTheme("light");
                stage.setScene(scene);
                stage.setTitle("Algorithm Studio - ADV-01C Validation");
                stage.show();
                main.showView("cpu");
                cpu = (CpuController) main.getController("cpu");
            } catch (Exception ex) {
                throw new RuntimeException(ex);
            }
        });

        awaitCondition(() -> cpu != null && !cpu.isBusy());

        // 2. Validate Geometry of the 6 Algorithm Buttons (2 rows x 3 columns)
        testAlgorithmSelectorGeometry();

        // 3. Validate ToggleGroup Invariant (Always 1 Selected, Clicking Current Retains Selection)
        testToggleGroupInvariants();

        // 4. Validate Parameter Containers Applicability and Management
        testParameterContainersRelevance();

        // 5. Validate Selection Changes Do Not Auto-Run, Explicit Run & Reset Invariants
        testAlgorithmToggleRunInvariants();

        // 6. Validate Modal Advanced Input MLFQ Integration (Cancel, Sample, Apply, Apply & Run)
        testModalMlfqWorkflow();

        // 7. Validate Genuine Execution & True Metrics for All 6 Algorithms
        testAllSixAlgorithmsExecution();

        // 8. Validate Gantt Multi-Segment Proportions, Visible Bounds & Scroll Alignment
        testGanttChartScrollAndAlignment();

        // 9. Capture Settled Layout Multi-Viewport Responsive, MLFQ & Modal Popup Screenshots
        testResponsiveScreenshots();
    }

    private void testAlgorithmSelectorGeometry() throws Exception {
        fx(() -> {
            ToggleButton fcfs = cpu.getBtnAlgFcfs();
            ToggleButton sjf = cpu.getBtnAlgSjf();
            ToggleButton priority = cpu.getBtnAlgPriority();
            ToggleButton rr = cpu.getBtnAlgRr();
            ToggleButton srtf = cpu.getBtnAlgSrtf();
            ToggleButton mlfq = cpu.getBtnAlgMlfq();

            require(fcfs != null && sjf != null && priority != null, "Row 0 buttons exist (FCFS, SJF, Priority)");
            require(rr != null && srtf != null && mlfq != null, "Row 1 buttons exist (RR, SRTF, MLFQ)");

            scene.getRoot().applyCss();
            scene.getRoot().layout();

            Bounds bFcfs = fcfs.localToParent(fcfs.getLayoutBounds());
            Bounds bSjf = sjf.localToParent(sjf.getLayoutBounds());
            Bounds bPriority = priority.localToParent(priority.getLayoutBounds());
            Bounds bRr = rr.localToParent(rr.getLayoutBounds());
            Bounds bSrtf = srtf.localToParent(srtf.getLayoutBounds());
            Bounds bMlfq = mlfq.localToParent(mlfq.getLayoutBounds());

            // Height equality: all 6 must be 36px within ±1.0px
            double expectedHeight = 36.0;
            for (Bounds b : List.of(bFcfs, bSjf, bPriority, bRr, bSrtf, bMlfq)) {
                require(Math.abs(b.getHeight() - expectedHeight) <= 1.0, "Button height 36px (actual: " + b.getHeight() + ")");
            }

            // Width equality across all 6 buttons within ±1.0px
            double refWidth = bFcfs.getWidth();
            for (Bounds b : List.of(bSjf, bPriority, bRr, bSrtf, bMlfq)) {
                require(Math.abs(b.getWidth() - refWidth) <= 1.0, "Button width equality within 1px (ref: " + refWidth + ", actual: " + b.getWidth() + ")");
            }

            // Horizontal gaps between columns in Row 0 (FCFS -> SJF -> Priority)
            double hGap01 = bSjf.getMinX() - bFcfs.getMaxX();
            double hGap12 = bPriority.getMinX() - bSjf.getMaxX();
            require(Math.abs(hGap01 - 8.0) <= 1.0, "Row 0 gap col 0-1 is 8px (actual: " + hGap01 + ")");
            require(Math.abs(hGap12 - 8.0) <= 1.0, "Row 0 gap col 1-2 is 8px (actual: " + hGap12 + ")");

            // Horizontal gaps between columns in Row 1 (RR -> SRTF -> MLFQ)
            double hGapRrSrtf = bSrtf.getMinX() - bRr.getMaxX();
            double hGapSrtfMlfq = bMlfq.getMinX() - bSrtf.getMaxX();
            require(Math.abs(hGapRrSrtf - 8.0) <= 1.0, "Row 1 gap col 0-1 is 8px (actual: " + hGapRrSrtf + ")");
            require(Math.abs(hGapSrtfMlfq - 8.0) <= 1.0, "Row 1 gap col 1-2 is 8px (actual: " + hGapSrtfMlfq + ")");

            // Vertical gaps between Row 0 and Row 1
            double vGapCol0 = bRr.getMinY() - bFcfs.getMaxY();
            double vGapCol1 = bSrtf.getMinY() - bSjf.getMaxY();
            double vGapCol2 = bMlfq.getMinY() - bPriority.getMaxY();
            require(Math.abs(vGapCol0 - 8.0) <= 1.0, "Col 0 vertical gap is 8px (actual: " + vGapCol0 + ")");
            require(Math.abs(vGapCol1 - 8.0) <= 1.0, "Col 1 vertical gap is 8px (actual: " + vGapCol1 + ")");
            require(Math.abs(vGapCol2 - 8.0) <= 1.0, "Col 2 vertical gap is 8px (actual: " + vGapCol2 + ")");

            // Selected/Focused geometry invariant check:
            // Ensure selecting or focusing does not alter node layout bounds
            double unselectedWidth = bMlfq.getWidth();
            double unselectedHeight = bMlfq.getHeight();
            mlfq.setSelected(true);
            mlfq.requestFocus();
            scene.getRoot().applyCss();
            scene.getRoot().layout();
            Bounds bMlfqSelected = mlfq.localToParent(mlfq.getLayoutBounds());
            require(Math.abs(bMlfqSelected.getWidth() - unselectedWidth) <= 0.01, "Selected/Focused MLFQ width unaltered");
            require(Math.abs(bMlfqSelected.getHeight() - unselectedHeight) <= 0.01, "Selected/Focused MLFQ height unaltered");

            // Restore RR default
            rr.setSelected(true);
        });
    }

    private void testToggleGroupInvariants() throws Exception {
        fx(() -> {
            ToggleButton rr = cpu.getBtnAlgRr();
            ToggleButton mlfq = cpu.getBtnAlgMlfq();

            require(rr.isSelected(), "Default algorithm is RR");

            // Clicking current toggle (RR) must retain selection
            rr.fire();
            require(rr.isSelected(), "Clicking currently selected RR retains selection (never deselected)");

            // Fire MLFQ toggle
            mlfq.fire();
            require(mlfq.isSelected(), "Clicking MLFQ selects MLFQ");
            require(!rr.isSelected(), "RR deselected when MLFQ selected");

            // Clicking current toggle (MLFQ) must retain selection
            mlfq.fire();
            require(mlfq.isSelected(), "Clicking currently selected MLFQ retains selection");

            // Restore RR
            rr.fire();
            require(rr.isSelected(), "Restored RR selection");
        });
    }

    private void testParameterContainersRelevance() throws Exception {
        fx(() -> {
            // Test RR
            cpu.setSelectedAlgorithm("RR");
            require(cpu.getContainerQuantum().isVisible() && cpu.getContainerQuantum().isManaged(), "RR quantum container visible & managed");
            require(!cpu.getContainerPriority().isVisible() && !cpu.getContainerPriority().isManaged(), "Priority container hidden on RR");
            require(!cpu.getContainerMlfq().isVisible() && !cpu.getContainerMlfq().isManaged(), "MLFQ container hidden on RR");
            require(!cpu.getContainerNoParams().isVisible() && !cpu.getContainerNoParams().isManaged(), "NoParams container hidden on RR");

            // Test Priority
            cpu.setSelectedAlgorithm("Priority");
            require(!cpu.getContainerQuantum().isVisible() && !cpu.getContainerQuantum().isManaged(), "Quantum container hidden on Priority");
            require(cpu.getContainerPriority().isVisible() && cpu.getContainerPriority().isManaged(), "Priority container visible & managed on Priority");
            require(!cpu.getContainerMlfq().isVisible() && !cpu.getContainerMlfq().isManaged(), "MLFQ container hidden on Priority");
            require(!cpu.getContainerNoParams().isVisible() && !cpu.getContainerNoParams().isManaged(), "NoParams container hidden on Priority");

            // Test MLFQ
            cpu.setSelectedAlgorithm("MLFQ");
            require(!cpu.getContainerQuantum().isVisible() && !cpu.getContainerQuantum().isManaged(), "Quantum container hidden on MLFQ");
            require(!cpu.getContainerPriority().isVisible() && !cpu.getContainerPriority().isManaged(), "Priority container hidden on MLFQ");
            require(cpu.getContainerMlfq().isVisible() && cpu.getContainerMlfq().isManaged(), "MLFQ container visible & managed on MLFQ");
            require(!cpu.getContainerNoParams().isVisible() && !cpu.getContainerNoParams().isManaged(), "NoParams container hidden on MLFQ");

            // Check default MLFQ text values
            require("2".equals(cpu.getTxtMlfqQ0().getText()), "MLFQ default Q0 is 2");
            require("4".equals(cpu.getTxtMlfqQ1().getText()), "MLFQ default Q1 is 4");
            require("8".equals(cpu.getTxtMlfqQ2().getText()), "MLFQ default Q2 is 8");
            require("20".equals(cpu.getTxtMlfqBoost().getText()), "MLFQ default Boost is 20");

            // Test FCFS (non-parametric)
            cpu.setSelectedAlgorithm("FCFS");
            require(!cpu.getContainerQuantum().isVisible() && !cpu.getContainerQuantum().isManaged(), "Quantum container hidden on FCFS");
            require(!cpu.getContainerPriority().isVisible() && !cpu.getContainerPriority().isManaged(), "Priority container hidden on FCFS");
            require(!cpu.getContainerMlfq().isVisible() && !cpu.getContainerMlfq().isManaged(), "MLFQ container hidden on FCFS");
            require(cpu.getContainerNoParams().isVisible() && cpu.getContainerNoParams().isManaged(), "NoParams container visible & managed on FCFS");

            // Test SJF (non-parametric)
            cpu.setSelectedAlgorithm("SJF");
            require(!cpu.getContainerQuantum().isVisible() && !cpu.getContainerQuantum().isManaged(), "Quantum container hidden on SJF");
            require(!cpu.getContainerPriority().isVisible() && !cpu.getContainerPriority().isManaged(), "Priority container hidden on SJF");
            require(!cpu.getContainerMlfq().isVisible() && !cpu.getContainerMlfq().isManaged(), "MLFQ container hidden on SJF");
            require(cpu.getContainerNoParams().isVisible() && cpu.getContainerNoParams().isManaged(), "NoParams container visible & managed on SJF");

            // Test SRTF (non-parametric)
            cpu.setSelectedAlgorithm("SRTF");
            require(!cpu.getContainerQuantum().isVisible() && !cpu.getContainerQuantum().isManaged(), "Quantum container hidden on SRTF");
            require(!cpu.getContainerPriority().isVisible() && !cpu.getContainerPriority().isManaged(), "Priority container hidden on SRTF");
            require(!cpu.getContainerMlfq().isVisible() && !cpu.getContainerMlfq().isManaged(), "MLFQ container hidden on SRTF");
            require(cpu.getContainerNoParams().isVisible() && cpu.getContainerNoParams().isManaged(), "NoParams container visible & managed on SRTF");

            // Reset algorithm to RR
            cpu.setSelectedAlgorithm("RR");
        });
    }

    private void testAlgorithmToggleRunInvariants() throws Exception {
        fx(() -> {
            cpu.setSelectedAlgorithm("RR");
            cpu.triggerRun();
        });
        awaitCondition(() -> !cpu.isBusy() && ("RR".equalsIgnoreCase(cpu.getCurrentResponse().getAlgorithm()) || "Round Robin".equalsIgnoreCase(cpu.getCurrentResponse().getAlgorithm())));

        fx(() -> {
            long verBefore = cpu.getExecutionVersion();
            CpuResponse respBefore = cpu.getCurrentResponse();
            require(respBefore != null, "Previous response exists");

            // Toggling to SJF: updates parameters and cancels stale task, but must NOT auto-run
            cpu.getBtnAlgSjf().fire();
            require("SJF".equals(cpu.getSelectedAlgorithm()), "SJF selected");
            require(!cpu.isBusy(), "Toggling algorithm does NOT trigger async execution");
            require(cpu.getCurrentResponse() == respBefore, "Response was NOT replaced by auto-run");
            require(cpu.getExecutionVersion() > verBefore, "Execution version incremented to cancel stale tasks");

            // Explicit Run triggers execution
            cpu.triggerRun();
        });
        awaitCondition(() -> !cpu.isBusy() && "SJF".equals(cpu.getCurrentResponse().getAlgorithm()));

        fx(() -> {
            require("SJF".equals(cpu.getCurrentResponse().getAlgorithm()), "Explicit triggerRun executed SJF");
            // Test Reset: executes exactly once and restores RR
            cpu.triggerReset();
        });
        awaitCondition(() -> !cpu.isBusy() && ("RR".equalsIgnoreCase(cpu.getCurrentResponse().getAlgorithm()) || "Round Robin".equalsIgnoreCase(cpu.getCurrentResponse().getAlgorithm())));

        fx(() -> {
            require("RR".equals(cpu.getSelectedAlgorithm()), "Reset restored RR algorithm");
            require("3".equals(cpu.getTxtQuantum().getText()), "Reset restored quantum 3");
        });
    }

    private void testModalMlfqWorkflow() throws Exception {
        // Select MLFQ on main screen
        fx(() -> {
            cpu.setSelectedAlgorithm("MLFQ");
            require("MLFQ".equals(cpu.getSelectedAlgorithm()), "Selected algorithm is MLFQ");
            button("btnAdvancedCpu").fire();
        });

        // 1. Verify MLFQ fields exist in advanced modal
        fx(() -> {
            require(scene.lookup("#inputMlfqQ0") != null, "inputMlfqQ0 exists in modal");
            require(scene.lookup("#inputMlfqQ1") != null, "inputMlfqQ1 exists in modal");
            require(scene.lookup("#inputMlfqQ2") != null, "inputMlfqQ2 exists in modal");
            require(scene.lookup("#inputMlfqBoost") != null, "inputMlfqBoost exists in modal");
            require(scene.lookup("#inputQuantum") == null || !scene.lookup("#inputQuantum").isManaged(), "inputQuantum unmanaged when MLFQ");

            // Edit draft values to custom
            ((TextField) scene.lookup("#inputMlfqQ0")).setText("3");
            ((TextField) scene.lookup("#inputMlfqQ1")).setText("6");
            ((TextField) scene.lookup("#inputMlfqQ2")).setText("12");
            ((TextField) scene.lookup("#inputMlfqBoost")).setText("30");

            // Cancel modal
            button("btnCancel").fire();
        });

        // Verify Cancel never committed the draft changes
        fx(() -> {
            require("2".equals(cpu.getTxtMlfqQ0().getText()), "Cancel did not commit draft Q0 (still 2)");
            require("4".equals(cpu.getTxtMlfqQ1().getText()), "Cancel did not commit draft Q1 (still 4)");
            require("8".equals(cpu.getTxtMlfqQ2().getText()), "Cancel did not commit draft Q2 (still 8)");
            require("20".equals(cpu.getTxtMlfqBoost().getText()), "Cancel did not commit draft Boost (still 20)");

            // Reopen modal
            button("btnAdvancedCpu").fire();
        });

        // 2. Test sample reset in modal
        fx(() -> {
            ((TextField) scene.lookup("#inputMlfqQ0")).setText("5");
            button("btnSample").fire();
            require("2".equals(((TextField) scene.lookup("#inputMlfqQ0")).getText()), "btnSample resets modal draft Q0 to 2");
            require("4".equals(((TextField) scene.lookup("#inputMlfqQ1")).getText()), "btnSample resets modal draft Q1 to 4");
            require("8".equals(((TextField) scene.lookup("#inputMlfqQ2")).getText()), "btnSample resets modal draft Q2 to 8");
            require("20".equals(((TextField) scene.lookup("#inputMlfqBoost")).getText()), "btnSample resets modal draft Boost to 20");

            // Edit to custom valid values and click Apply
            ((TextField) scene.lookup("#inputMlfqQ0")).setText("1");
            ((TextField) scene.lookup("#inputMlfqQ1")).setText("3");
            ((TextField) scene.lookup("#inputMlfqQ2")).setText("7");
            ((TextField) scene.lookup("#inputMlfqBoost")).setText("15");
            button("inputValidate").fire();
            require(!button("btnApply").isDisabled(), "Valid MLFQ values enable Apply");
            button("btnApply").fire();
        });

        // Verify Apply committed applicable MLFQ fields
        fx(() -> {
            require("1".equals(cpu.getTxtMlfqQ0().getText()), "Apply committed custom Q0 (1)");
            require("3".equals(cpu.getTxtMlfqQ1().getText()), "Apply committed custom Q1 (3)");
            require("7".equals(cpu.getTxtMlfqQ2().getText()), "Apply committed custom Q2 (7)");
            require("15".equals(cpu.getTxtMlfqBoost().getText()), "Apply committed custom Boost (15)");
        });

        // 3. Test Apply & Run exactly once
        fx(() -> button("btnAdvancedCpu").fire());
        fx(() -> button("btnApplyRun").fire());
        awaitCondition(() -> !cpu.isBusy());

        fx(() -> {
            require(cpu.getCurrentResponse() != null, "Apply & Run executed scheduling");
            require("MLFQ".equals(cpu.getCurrentResponse().getAlgorithm()), "Run executed MLFQ engine");
        });
    }

    private void testAllSixAlgorithmsExecution() throws Exception {
        // Reset defaults first
        fx(() -> cpu.triggerReset());
        awaitCondition(() -> !cpu.isBusy());

        // 1. FCFS
        fx(() -> {
            cpu.setSelectedAlgorithm("FCFS");
            cpu.triggerRun();
        });
        awaitCondition(() -> !cpu.isBusy() && "FCFS".equals(cpu.getCurrentResponse().getAlgorithm()));
        fx(() -> {
            CpuResponse res = cpu.getCurrentResponse();
            require(res.getMakespan() == 25, "FCFS makespan = 25");
            require(!cpu.getContainerQuantum().isVisible(), "FCFS has no quantum parameter");
            require(cpu.getGanttChartPane().getTrack().getChildren().size() == 6, "FCFS 6 processes non-preemptive = 6 segments");
        });

        // 2. SJF
        fx(() -> {
            cpu.setSelectedAlgorithm("SJF");
            cpu.triggerRun();
        });
        awaitCondition(() -> !cpu.isBusy() && "SJF".equals(cpu.getCurrentResponse().getAlgorithm()));
        fx(() -> {
            CpuResponse res = cpu.getCurrentResponse();
            require(res.getMakespan() == 25, "SJF makespan = 25");
            require(!cpu.getContainerQuantum().isVisible(), "SJF has no quantum parameter");
            require(cpu.getGanttChartPane().getTrack().getChildren().size() == 6, "SJF non-preemptive = 6 segments");
        });

        // 3. Priority
        fx(() -> {
            cpu.setSelectedAlgorithm("Priority");
            cpu.triggerRun();
        });
        awaitCondition(() -> !cpu.isBusy() && "Priority".equals(cpu.getCurrentResponse().getAlgorithm()));
        fx(() -> {
            CpuResponse res = cpu.getCurrentResponse();
            require(res.getMakespan() == 25, "Priority makespan = 25");
            require(!cpu.getContainerQuantum().isVisible(), "Priority has no quantum parameter");
            require(cpu.getGanttChartPane().getTrack().getChildren().size() == 6, "Priority non-preemptive = 6 segments");
        });

        // 4. RR (with q=3 handtrace mathematical proof)
        // Handtrace for sample: P1(0,5), P2(1,3), P3(2,6), P4(3,2), P5(5,4), P6(6,5) with q=3:
        // Segments: P1 0-3, P2 3-6, P3 6-9, P4 9-11, P1 11-13, P5 13-16, P6 16-19, P3 19-22, P5 22-23, P6 23-25.
        // CT: 13, 6, 22, 11, 23, 25 (sum 100, avg 100/6 = 16.666... -> formatted 16.67)
        // WT: 8, 2, 14, 6, 14, 14 (sum 58, avg 58/6 = 9.666... -> formatted 9.67)
        // TAT: 13, 5, 20, 8, 18, 19 (sum 83, avg 83/6 = 13.833...)
        fx(() -> {
            cpu.setSelectedAlgorithm("RR");
            cpu.getTxtQuantum().setText("3");
            cpu.triggerRun();
        });
        awaitCondition(() -> !cpu.isBusy() && ("RR".equalsIgnoreCase(cpu.getCurrentResponse().getAlgorithm()) || "Round Robin".equalsIgnoreCase(cpu.getCurrentResponse().getAlgorithm())));
        fx(() -> {
            CpuResponse res = cpu.getCurrentResponse();
            require(res.getMakespan() == 25, "RR makespan = 25");
            require(cpu.getContainerQuantum().isVisible() && "3".equals(cpu.getTxtQuantum().getText()), "RR quantum is 3");
            require(label("valAvgWait").getText().equals("9.67"), "RR Avg WT formatted 9.67 (58/6 true math proof)");
            require(label("valAvgCompletion").getText().equals("16.67"), "RR Avg CT formatted 16.67 (100/6 true math proof)");
            require(res.getSegments().size() == 10, "RR segment count is exactly 10");
            require(cpu.getGanttChartPane().getTrack().getChildren().size() == 10, "RR Gantt rendered 10 segments");
            verifyExactBoundaryAlignment(cpu.getGanttChartPane(), res);
        });

        // 5. SRTF
        fx(() -> {
            cpu.setSelectedAlgorithm("SRTF");
            cpu.triggerRun();
        });
        awaitCondition(() -> !cpu.isBusy() && "SRTF".equals(cpu.getCurrentResponse().getAlgorithm()));
        fx(() -> {
            CpuResponse res = cpu.getCurrentResponse();
            require(res.getMakespan() == 25, "SRTF makespan = 25");
            require(!cpu.getContainerQuantum().isVisible(), "SRTF has no quantum parameter");
            require(res.getSegments().size() > 0, "SRTF generated valid segments");
        });

        // 6. MLFQ
        fx(() -> {
            cpu.setSelectedAlgorithm("MLFQ");
            cpu.getTxtMlfqQ0().setText("2");
            cpu.getTxtMlfqQ1().setText("4");
            cpu.getTxtMlfqQ2().setText("8");
            cpu.getTxtMlfqBoost().setText("20");
            cpu.triggerRun();
        });
        awaitCondition(() -> !cpu.isBusy() && "MLFQ".equals(cpu.getCurrentResponse().getAlgorithm()));
        fx(() -> {
            CpuResponse res = cpu.getCurrentResponse();
            require(res.getMakespan() == 25, "MLFQ makespan = 25");
            require(cpu.getContainerMlfq().isVisible() && "2".equals(cpu.getTxtMlfqQ0().getText()) && "4".equals(cpu.getTxtMlfqQ1().getText()) && "8".equals(cpu.getTxtMlfqQ2().getText()), "MLFQ quantum parameters are 2/4/8");
            require(res.getSegments().size() > 0, "MLFQ generated valid segments");
        });
    }

    private void testGanttChartScrollAndAlignment() throws Exception {
        GanttChartPane pane = cpu.getGanttChartPane();
        require(pane != null, "GanttChartPane exists");
        require(pane.getScrollPane() != null, "GanttChartPane contains horizontal ScrollPane");
        require(pane.getScrollPane().getHbarPolicy() == ScrollPane.ScrollBarPolicy.AS_NEEDED, "Gantt ScrollPane AS_NEEDED hbar");
        require(pane.getScrollPane().getVbarPolicy() == ScrollPane.ScrollBarPolicy.NEVER, "Gantt ScrollPane NEVER vbar");

        // 1. Test dedicated uneven durations workload
        fx(() -> {
            List<GanttSegment> unevenSegs = new ArrayList<>();
            int[] durations = new int[] {1, 7, 2, 15, 3, 1, 9};
            int cur = 0;
            for (int d : durations) {
                unevenSegs.add(new GanttSegment("P" + (unevenSegs.size() + 1), cur, cur + d));
                cur += d;
            }
            CpuResponse unevenRes = new CpuResponse("RR", 1, unevenSegs, new ArrayList<>(), 5.0, 10.0, 0.5, cur);
            pane.renderGantt(unevenRes);
            scene.getRoot().applyCss();
            scene.getRoot().layout();
            verifyExactBoundaryAlignment(pane, unevenRes);
        });

        // 2. Test 120 segments with varying durations
        fx(() -> {
            List<GanttSegment> largeSegs120 = new ArrayList<>();
            int cur120 = 0;
            for (int i = 0; i < 120; i++) {
                int dur = (i % 5) + 1;
                largeSegs120.add(new GanttSegment("P" + ((i % 6) + 1), cur120, cur120 + dur));
                cur120 += dur;
            }
            CpuResponse res120 = new CpuResponse("RR", 1, largeSegs120, new ArrayList<>(), 5.0, 10.0, 0.5, cur120);
            pane.renderGantt(res120);
            scene.getRoot().applyCss();
            scene.getRoot().layout();
            require(pane.getTrack().getChildren().size() == 120, "Rendered 120 segments");
            require(pane.getTimelineAxis().getChildren().size() == 121, "Rendered 121 ticks");
            verifyExactBoundaryAlignment(pane, res120);
        });

        // 3. Test 2000 segments and MAX_RENDER_WIDTH bound
        fx(() -> {
            List<GanttSegment> segs2000 = new ArrayList<>();
            for (int i = 0; i < 2000; i++) {
                segs2000.add(new GanttSegment("P" + ((i % 10) + 1), i, i + 1));
            }
            CpuResponse res2000 = new CpuResponse("RR", 1, segs2000, new ArrayList<>(), 5.0, 10.0, 0.5, 2000);
            pane.renderGantt(res2000);
            scene.getRoot().applyCss();
            scene.getRoot().layout();
            require(pane.getLastCalculatedRenderWidth() <= GanttChartPane.MAX_RENDER_WIDTH, "2000 segments width <= MAX_RENDER_WIDTH");
            require(pane.getTrack().getChildren().size() == 2000, "2000 segments track rendered");
            require(pane.getTimelineAxis().getChildren().size() == 2001, "2001 ticks rendered");
            // Test sample indices across the workload for boundary alignment within 1px
            for (int idx : List.of(0, 1, 50, 100, 500, 1000, 1500, 1999)) {
                Node b = pane.getTrack().getChildren().get(idx);
                Node tStart = pane.getTimelineAxis().getChildren().get(idx);
                Node tEnd = pane.getTimelineAxis().getChildren().get(idx + 1);
                require(Math.abs(b.getBoundsInParent().getMinX() - tStart.getBoundsInParent().getMinX()) <= 1.0, "Index " + idx + " start boundary within 1px");
                require(Math.abs(b.getBoundsInParent().getMaxX() - tEnd.getBoundsInParent().getMinX()) <= 1.0, "Index " + idx + " end boundary within 1px");
            }
        });

        // 4. Test extreme duration safety bound (no billion-pixel content)
        fx(() -> {
            List<GanttSegment> extremeSegs = List.of(new GanttSegment("P1", 0, 1_000_000));
            CpuResponse extremeRes = new CpuResponse("RR", 1, extremeSegs, new ArrayList<>(), 5.0, 10.0, 0.5, 1_000_000);
            pane.renderGantt(extremeRes);
            require(pane.getLastCalculatedRenderWidth() <= GanttChartPane.MAX_RENDER_WIDTH, "Extreme duration does not exceed MAX_RENDER_WIDTH (no billion-pixel content)");
        });

        // 5. Restore genuine RR sample and verify short segment legibility & exact alignment
        fx(() -> {
            cpu.setSelectedAlgorithm("RR");
            cpu.triggerRun();
        });
        awaitCondition(() -> !cpu.isBusy());

        fx(() -> {
            CpuResponse res = cpu.getCurrentResponse();
            require(res != null, "RR response restored");
            require(pane.getTrack().getChildren().size() == 10, "RR sample track has 10 segments");
            require(pane.getTimelineAxis().getChildren().size() == 11, "RR sample axis has 11 ticks");
            verifyExactBoundaryAlignment(pane, res);

            // Verify short-segment legibility: P5[22, 23] (duration 1)
            Node b8 = pane.getTrack().getChildren().get(8);
            require(b8 instanceof VBox, "Segment 8 (P5) is VBox block");
            VBox block8 = (VBox) b8;
            require(block8.getWidth() >= 48.0, "Short segment duration 1 width >= 48px for legibility (actual: " + block8.getWidth() + ")");

            Label titleLabel = (Label) block8.getChildren().get(0);
            Label intervalLabel = (Label) block8.getChildren().get(1);
            require("P5".equals(titleLabel.getText()), "Short segment title reads P5");
            require("22–23".equals(intervalLabel.getText()), "Short segment interval reads 22–23");
            require(titleLabel.isVisible() && intervalLabel.isVisible(), "Labels are visible");
            require(titleLabel.getLayoutBounds().getWidth() < block8.getWidth(), "Title label fits inside block without clipping");
            require(intervalLabel.getLayoutBounds().getWidth() < block8.getWidth(), "Interval label fits inside block without clipping");
        });
    }

    private void verifyExactBoundaryAlignment(GanttChartPane pane, CpuResponse res) {
        scene.getRoot().applyCss();
        scene.getRoot().layout();

        HBox track = pane.getTrack();
        HBox axis = pane.getTimelineAxis();

        require(track.getHeight() >= 80.0, "Gantt track height >= 80px (actual: " + track.getHeight() + ")");
        require(axis.getHeight() >= 18.0, "Gantt axis height >= 18px (actual: " + axis.getHeight() + ")");

        int segmentCount = res.getSegments().size();
        require(track.getChildren().size() == segmentCount, "Track children matches segments count (" + segmentCount + ")");
        require(axis.getChildren().size() == segmentCount + 1, "Axis ticks matches boundaries count (" + (segmentCount + 1) + ")");

        for (int i = 0; i < segmentCount; i++) {
            GanttSegment seg = res.getSegments().get(i);
            Node blockNode = track.getChildren().get(i);
            require(blockNode instanceof VBox, "Track child " + i + " is VBox");
            VBox block = (VBox) blockNode;

            Node startTickNode = axis.getChildren().get(i);
            Node endTickNode = axis.getChildren().get(i + 1);
            require(startTickNode instanceof Label, "Tick " + i + " is Label");
            require(endTickNode instanceof Label, "Tick " + (i + 1) + " is Label");

            double blockStart = block.getBoundsInParent().getMinX();
            double blockEnd = block.getBoundsInParent().getMaxX();
            double tickStart = startTickNode.getBoundsInParent().getMinX();
            double tickEnd = endTickNode.getBoundsInParent().getMinX();

            // Independent geometric assertion for start and end boundaries within 1px
            require(Math.abs(blockStart - tickStart) <= 1.0,
                    "Segment " + i + " start boundary matches tick within 1px (blockStart=" + blockStart + ", tickStart=" + tickStart + ")");
            require(Math.abs(blockEnd - tickEnd) <= 1.0,
                    "Segment " + i + " end boundary matches tick within 1px (blockEnd=" + blockEnd + ", tickEnd=" + tickEnd + ")");

            // Adjacent continuity
            if (i < segmentCount - 1) {
                Node nextBlockNode = track.getChildren().get(i + 1);
                double nextBlockStart = nextBlockNode.getBoundsInParent().getMinX();
                require(Math.abs(blockEnd - nextBlockStart) <= 1.0,
                        "Segment " + i + " end matches Segment " + (i + 1) + " start within 1px");
            }

            // Child labels non-blank
            require(block.getChildren().size() >= 2, "Block " + i + " contains title and interval labels");
            Label title = (Label) block.getChildren().get(0);
            Label interval = (Label) block.getChildren().get(1);
            require(!title.getText().isBlank(), "Block " + i + " title non-blank");
            require(!interval.getText().isBlank(), "Block " + i + " interval non-blank");

            // Complete, accessible tooltip verification
            String tooltipText = (String) block.getUserData();
            require(tooltipText != null && !tooltipText.isBlank(), "Block " + i + " has accessible tooltip");
            require(tooltipText.contains(seg.getName()), "Tooltip contains process name " + seg.getName());
            require(tooltipText.contains(String.valueOf(seg.getStart())), "Tooltip contains start time " + seg.getStart());
            require(tooltipText.contains(String.valueOf(seg.getEnd())), "Tooltip contains end time " + seg.getEnd());
            require(tooltipText.contains(String.valueOf(seg.getDuration())), "Tooltip contains duration " + seg.getDuration());
        }

        // Ticks tooltip verification
        for (int i = 0; i < axis.getChildren().size(); i++) {
            Node tickNode = axis.getChildren().get(i);
            Label tick = (Label) tickNode;
            require(!tick.getText().isBlank(), "Tick " + i + " text non-blank");
            String tickTt = (String) tick.getUserData();
            require(tickTt != null && !tickTt.isBlank(), "Tick " + i + " has accessible tooltip");
            require(tickTt.contains(tick.getText()), "Tick tooltip contains timestamp " + tick.getText());
        }
    }

    private void testResponsiveScreenshots() throws Exception {
        int[][] viewports = new int[][] {
                {1366, 768},
                {1440, 900},
                {1920, 1080},
                {940, 640},
                {960, 600}
        };

        Path screenshotDir = Path.of("docs", "ui", "screenshots", "advanced-cpu", "adv01");
        Files.createDirectories(screenshotDir);

        for (String theme : List.of("light", "dark")) {
            fx(() -> ThemeManager.applyTheme(theme));

            for (int[] vp : viewports) {
                int width = vp[0];
                int height = vp[1];

                fx(() -> {
                    stage.setWidth(width);
                    stage.setHeight(height);
                    scene.getRoot().applyCss();
                    scene.getRoot().layout();
                });

                // Let layout settle
                Thread.sleep(150);

                fx(() -> {
                    // Check small viewports (940x640, 960x600): inspector must not clip actions
                    ScrollPane inspectorScroll = (ScrollPane) scene.lookup(".cpu-inspector-scroll");
                    require(inspectorScroll != null, "Inspector scrollpane exists");
                    require(inspectorScroll.getMinHeight() <= 1.0, "Inspector scrollpane minHeight enables shrinking");

                    Node btnRun = scene.lookup("#btnCpuRun");
                    Node btnReset = scene.lookup("#btnCpuReset");
                    require(btnRun != null && btnReset != null, "Action buttons exist in inspector");

                    // Capture settled screenshot
                    var snapshot = scene.snapshot(null);
                    String fileName = String.format("adv01_%s_%dx%d.png", theme, width, height);
                    File out = screenshotDir.resolve(fileName).toFile();
                    try {
                        ImageIO.write(SwingFXUtils.fromFXImage(snapshot, null), "png", out);
                        require(out.exists() && out.length() > 0, "Screenshot saved: " + fileName);
                    } catch (Exception ex) {
                        throw new RuntimeException(ex);
                    }
                });
            }
        }

        // Capture MLFQ configured screen and MLFQ popup modal at small and large viewports
        int[][] keyViewports = new int[][] {
                {1366, 768},
                {940, 640}
        };

        for (String theme : List.of("light", "dark")) {
            fx(() -> ThemeManager.applyTheme(theme));

            for (int[] vp : keyViewports) {
                int width = vp[0];
                int height = vp[1];

                fx(() -> {
                    stage.setWidth(width);
                    stage.setHeight(height);
                    cpu.setSelectedAlgorithm("MLFQ");
                    cpu.getTxtMlfqQ0().setText("2");
                    cpu.getTxtMlfqQ1().setText("4");
                    cpu.getTxtMlfqQ2().setText("8");
                    cpu.getTxtMlfqBoost().setText("20");
                    cpu.triggerRun();
                });
                awaitCondition(() -> !cpu.isBusy() && "MLFQ".equals(cpu.getCurrentResponse().getAlgorithm()));

                fx(() -> {
                    scene.getRoot().applyCss();
                    scene.getRoot().layout();
                });
                Thread.sleep(150);

                // 1. Capture MLFQ settled main workspace
                fx(() -> {
                    var snapshot = scene.snapshot(null);
                    String fileName = String.format("adv01_mlfq_%s_%dx%d.png", theme, width, height);
                    File out = screenshotDir.resolve(fileName).toFile();
                    try {
                        ImageIO.write(SwingFXUtils.fromFXImage(snapshot, null), "png", out);
                        require(out.exists() && out.length() > 0, "Screenshot saved: " + fileName);
                    } catch (Exception ex) {
                        throw new RuntimeException(ex);
                    }
                });

                // 2. Open Advanced Input modal and capture popup
                fx(() -> {
                    button("btnAdvancedCpu").fire();
                    scene.getRoot().applyCss();
                    scene.getRoot().layout();
                });
                Thread.sleep(150);

                fx(() -> {
                    var snapshot = scene.snapshot(null);
                    String fileName = String.format("adv01_popup_mlfq_%s_%dx%d.png", theme, width, height);
                    File out = screenshotDir.resolve(fileName).toFile();
                    try {
                        ImageIO.write(SwingFXUtils.fromFXImage(snapshot, null), "png", out);
                        require(out.exists() && out.length() > 0, "Screenshot saved: " + fileName);
                    } catch (Exception ex) {
                        throw new RuntimeException(ex);
                    }
                    button("btnCancel").fire();
                });
            }
        }

        // Restore RR default and light theme
        fx(() -> {
            ThemeManager.applyTheme("light");
            cpu.triggerReset();
        });
        awaitCondition(() -> !cpu.isBusy());
    }

    private Button button(String id) {
        return (Button) scene.lookup("#" + id);
    }

    private Label label(String id) {
        return (Label) scene.lookup("#" + id);
    }

    private void require(boolean condition, String description) {
        checks++;
        if (!condition) {
            throw new AssertionError("Assertion Failed [" + checks + "]: " + description);
        }
    }

    private void awaitCondition(Callable<Boolean> condition) throws Exception {
        long deadline = System.currentTimeMillis() + 8000;
        while (System.currentTimeMillis() < deadline) {
            final boolean[] ok = new boolean[1];
            fx(() -> {
                try {
                    ok[0] = Boolean.TRUE.equals(condition.call());
                } catch (Exception e) {
                    ok[0] = false;
                }
            });
            if (ok[0]) return;
            Thread.sleep(40);
        }
        throw new AssertionError("Condition timed out after 8000ms");
    }

    private void fx(Runnable work) throws Exception {
        FutureTask<Void> task = new FutureTask<>(work, null);
        Platform.runLater(task);
        task.get(15, TimeUnit.SECONDS);
    }

    public static void main(String[] args) {
        launch(args);
    }
}
