package com.algorithmstudio.controller;

import com.algorithmstudio.util.AppState;
import com.algorithmstudio.util.IconHelper;
import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.ParallelTransition;
import javafx.animation.ScaleTransition;
import javafx.animation.Timeline;
import javafx.animation.TranslateTransition;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.control.Button;
import javafx.scene.Node;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

import java.net.URL;
import java.util.List;
import java.util.ResourceBundle;

/**
 * Controller for the Overview workspace featuring:
 * - Section 1: Unified algorithm exploration feature card with 8 staggered, tilted algorithm
 *   node tiles (Dijkstra, A*, FCFS, SJF, Priority, RR, SRTF, MLFQ) and an interactive detail panel.
 * - Section 2: "Run IT, NOW!" quick exploration cards with sample data.
 * - Responsive stacking: automatically stacks cards in a single column when available width < 820px.
 */
public class OverviewController implements Initializable {

    @FXML private VBox overviewRoot;
    @FXML private Label overviewTitle;

    // Section 1: Unified Algorithm Exploration Feature Card
    @FXML private GridPane cardFeature;
    @FXML private VBox nodeField;
    @FXML private VBox detailPanel;
    @FXML private VBox detailCopyContainer;
    @FXML private ToggleGroup nodeToggleGroup;
    @FXML private Label summaryTitle;
    @FXML private Label summaryHook;
    @FXML private Button btnAddAlgorithm;

    @FXML private ToggleButton btnNodeDijkstra;
    @FXML private ToggleButton btnNodeAstar;
    @FXML private ToggleButton btnNodeFcfs;
    @FXML private ToggleButton btnNodeSjf;
    @FXML private ToggleButton btnNodePriority;
    @FXML private ToggleButton btnNodeRr;
    @FXML private ToggleButton btnNodeSrtf;
    @FXML private ToggleButton btnNodeMlfq;

    // Section 2: Run IT, NOW!
    @FXML private GridPane gridSection2;
    @FXML private VBox cardGraphSample;
    @FXML private StackPane iconGraphSampleCard;
    @FXML private Button btnRunItGraph;
    @FXML private VBox cardCpuSample;
    @FXML private StackPane iconCpuSampleCard;
    @FXML private Button btnRunItCpu;

    private boolean isStacked = false;
    private ParallelTransition summaryTransition;
    private ParallelTransition nodeSelectionTransition;
    private Timeline nodeShake;
    private ToggleButton shakingNode;
    private double restingRotation;

    private record AlgorithmMeta(String key, String title, String hook, String workspace, String icon) {}

    private static final List<AlgorithmMeta> METAS = List.of(
            new AlgorithmMeta("Dijkstra", "Dijkstra",
                    "Dijkstra luôn xét đỉnh gần nguồn nhất trong số các đỉnh chưa chốt. Khi trọng số cạnh không âm, nó tìm được đường ngắn nhất. Hãy quan sát cách chi phí lan dần từ đỉnh nguồn.",
                    "graph", "route"),
            new AlgorithmMeta("A*", "A*",
                    "A* kết hợp chi phí đã đi với ước lượng phần đường còn lại để ưu tiên đỉnh có triển vọng. Hãy quan sát cách ước lượng hướng quá trình tìm kiếm về phía đích.",
                    "graph", "compass"),
            new AlgorithmMeta("FCFS", "First Come, First Served",
                    "Tiến trình đến trước được dùng CPU trước và giữ CPU cho đến khi xong. Thử đặt một tiến trình dài ở đầu hàng đợi để thấy các tiến trình ngắn phải chờ ra sao.",
                    "cpu", "list-ordered"),
            new AlgorithmMeta("SJF", "Shortest Job First",
                    "Khi CPU rảnh, SJF chọn tiến trình có thời gian chạy ngắn nhất trong hàng đợi. Hãy quan sát những tiến trình dài phải chờ thế nào khi có nhiều việc ngắn.",
                    "cpu", "timer"),
            new AlgorithmMeta("Priority", "Priority Scheduling",
                    "CPU ưu tiên tiến trình có mức ưu tiên cao nhất trong số các tiến trình đang chờ. Thử đổi mức ưu tiên để xem thứ tự chạy thay đổi thế nào.",
                    "cpu", "flag"),
            new AlgorithmMeta("RR", "Round Robin",
                    "Mỗi tiến trình nhận một lát thời gian gọi là quantum. Hết lượt mà chưa xong, tiến trình quay về cuối hàng đợi. Đổi quantum để thấy nhịp chuyển lượt thay đổi.",
                    "cpu", "repeat-2"),
            new AlgorithmMeta("SRTF", "Shortest Remaining Time First",
                    "CPU luôn ưu tiên tiến trình còn ít thời gian chạy nhất. Thử cho một tiến trình ngắn đến giữa chừng để thấy khi nào tiến trình đang chạy bị ngắt.",
                    "cpu", "hourglass"),
            new AlgorithmMeta("MLFQ", "Multilevel Feedback Queue",
                    "MLFQ xếp tiến trình vào nhiều hàng đợi ưu tiên và điều chỉnh vị trí theo cách chúng dùng CPU. Hãy theo dõi tiến trình dài khi nó dùng hết lượt ở một hàng đợi.",
                    "cpu", "layers")
    );

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        overviewTitle.setGraphic(IconHelper.createIcon("layers", 23, "overview-title-icon"));

        List<ToggleButton> buttons = List.of(
                btnNodeDijkstra, btnNodeAstar, btnNodeFcfs, btnNodeSjf,
                btnNodePriority, btnNodeRr, btnNodeSrtf, btnNodeMlfq
        );

        for (int i = 0; i < buttons.size() && i < METAS.size(); i++) {
            ToggleButton btn = buttons.get(i);
            AlgorithmMeta meta = METAS.get(i);
            btn.setUserData(meta);
            Node icon = IconHelper.createIcon(meta.icon(), 20, "algo-icon");
            Label name = new Label(btn.getText());
            name.getStyleClass().add("algo-node-name");
            StackPane content = new StackPane(icon, name);
            content.getStyleClass().add("algo-node-content");
            content.setMouseTransparent(true);
            btn.setGraphic(content);
            btn.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
            btn.setTooltip(new Tooltip(meta.title()));

            btn.addEventFilter(MouseEvent.MOUSE_PRESSED, e -> {
                if (btn.isSelected()) {
                    if (e.getButton() == MouseButton.PRIMARY) {
                        shakeNode(btn);
                        displayAlgorithm(meta, true);
                    }
                    e.consume();
                }
            });
            btn.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
                if (e.getCode() == KeyCode.SPACE && btn.isSelected()) {
                    shakeNode(btn);
                    displayAlgorithm(meta, true);
                    e.consume();
                }
            });
            btn.setOnAction(e -> shakeNode(btn));

            TranslateTransition tt = new TranslateTransition(Duration.millis(140), btn);
            btn.hoverProperty().addListener((obs, oldH, isH) -> {
                tt.stop();
                tt.setToY(isH ? -3.0 : 0.0);
                tt.play();
            });
        }

        if (nodeToggleGroup != null) {
            nodeToggleGroup.selectedToggleProperty().addListener((obs, oldVal, newVal) -> {
                if (newVal == null) {
                    if (oldVal != null) oldVal.setSelected(true);
                    return;
                }
                if (newVal.getUserData() instanceof AlgorithmMeta meta) {
                    displayAlgorithm(meta, true);
                }
                updateNodeEmphasis(buttons, true);
            });
        }

        if (btnNodeDijkstra != null) {
            btnNodeDijkstra.setSelected(true);
            displayAlgorithm(METAS.get(0), false);
        }
        updateNodeEmphasis(buttons, false);

        if (btnAddAlgorithm != null) {
            btnAddAlgorithm.setGraphic(IconHelper.createIcon("plus", 14, "algo-icon-add"));
            btnAddAlgorithm.setOnAction(e -> {
                if (nodeToggleGroup != null && nodeToggleGroup.getSelectedToggle() != null
                        && nodeToggleGroup.getSelectedToggle().getUserData() instanceof AlgorithmMeta meta) {
                    AppState.getInstance().navigateTo(meta.workspace(), meta.key());
                }
            });
        }

        // Section 2 icons and navigation
        if (iconGraphSampleCard != null && iconGraphSampleCard.getChildren().isEmpty()) {
            iconGraphSampleCard.getChildren().add(IconHelper.createIcon("route", 16, "icon-overview-accent"));
        }
        if (iconCpuSampleCard != null && iconCpuSampleCard.getChildren().isEmpty()) {
            iconCpuSampleCard.getChildren().add(IconHelper.createIcon("timer", 16, "icon-overview-accent"));
        }
        if (btnRunItGraph != null) {
            btnRunItGraph.setGraphic(IconHelper.createIcon("arrow-right", 14, "icon-white"));
            btnRunItGraph.setOnAction(e -> AppState.getInstance().navigateToFromOverview("graph"));
        }
        if (btnRunItCpu != null) {
            btnRunItCpu.setGraphic(IconHelper.createIcon("arrow-right", 14, "icon-white"));
            btnRunItCpu.setOnAction(e -> AppState.getInstance().navigateToFromOverview("cpu"));
        }

        // Responsive width monitoring
        if (overviewRoot != null) {
            overviewRoot.widthProperty().addListener((obs, oldW, newW) -> {
                if (newW != null) updateLayoutResponsiveness(newW.doubleValue());
            });
            if (overviewRoot.getWidth() > 0) {
                updateLayoutResponsiveness(overviewRoot.getWidth());
            }
        }
    }

    private void updateNodeEmphasis(List<ToggleButton> buttons, boolean animate) {
        if (nodeSelectionTransition != null) nodeSelectionTransition.stop();
        nodeSelectionTransition = new ParallelTransition();
        for (ToggleButton button : buttons) {
            Node icon = button.getGraphic().lookup(".algo-icon");
            Label name = (Label) button.getGraphic().lookup(".algo-node-name");
            boolean selected = button.isSelected();
            double opacity = selected ? 1.0 : 0.0;
            double scale = button.isSelected() ? 1.15 : 1.0;
            name.setVisible(selected || name.getOpacity() > 0);
            if (animate) {
                FadeTransition fade = new FadeTransition(Duration.millis(180), name);
                fade.setToValue(opacity);
                fade.setInterpolator(Interpolator.EASE_BOTH);
                TranslateTransition nameSlide = new TranslateTransition(Duration.millis(180), name);
                nameSlide.setToY(selected ? 14 : 22);
                nameSlide.setInterpolator(Interpolator.EASE_BOTH);
                TranslateTransition iconSlide = new TranslateTransition(Duration.millis(180), icon);
                iconSlide.setToY(selected ? -9 : 0);
                iconSlide.setInterpolator(Interpolator.EASE_BOTH);
                ScaleTransition resize = new ScaleTransition(Duration.millis(180), button);
                resize.setToX(scale);
                resize.setToY(scale);
                nodeSelectionTransition.getChildren().addAll(fade, nameSlide, iconSlide, resize);
            } else {
                name.setOpacity(opacity);
                name.setVisible(selected);
                name.setTranslateY(selected ? 14 : 22);
                icon.setTranslateY(selected ? -9 : 0);
                button.setScaleX(scale);
                button.setScaleY(scale);
            }
        }
        if (animate) {
            nodeSelectionTransition.setOnFinished(event -> buttons.forEach(button ->
                    button.getGraphic().lookup(".algo-node-name").setVisible(button.isSelected())));
            nodeSelectionTransition.play();
        }
    }

    private void shakeNode(ToggleButton button) {
        if (nodeShake != null) {
            nodeShake.stop();
            shakingNode.setRotate(restingRotation);
        }
        shakingNode = button;
        restingRotation = button.getRotate();
        nodeShake = new Timeline(
                new KeyFrame(Duration.ZERO, new KeyValue(button.rotateProperty(), restingRotation)),
                new KeyFrame(Duration.millis(45), new KeyValue(button.rotateProperty(), restingRotation - 5, Interpolator.EASE_BOTH)),
                new KeyFrame(Duration.millis(90), new KeyValue(button.rotateProperty(), restingRotation + 4, Interpolator.EASE_BOTH)),
                new KeyFrame(Duration.millis(135), new KeyValue(button.rotateProperty(), restingRotation - 3, Interpolator.EASE_BOTH)),
                new KeyFrame(Duration.millis(175), new KeyValue(button.rotateProperty(), restingRotation + 2, Interpolator.EASE_BOTH)),
                new KeyFrame(Duration.millis(220), new KeyValue(button.rotateProperty(), restingRotation, Interpolator.EASE_BOTH))
        );
        nodeShake.play();
    }

    private void displayAlgorithm(AlgorithmMeta meta, boolean animate) {
        if (summaryTitle != null) summaryTitle.setText(meta.title());
        if (summaryHook != null) summaryHook.setText(meta.hook());
        if (btnAddAlgorithm != null) btnAddAlgorithm.setAccessibleText("Add " + meta.title());

        if (animate && detailCopyContainer != null) {
            if (summaryTransition != null) summaryTransition.stop();
            summaryTransition = new ParallelTransition();
            List<Label> labels = List.of(summaryTitle, summaryHook);
            for (int i = 0; i < labels.size(); i++) {
                Label label = labels.get(i);
                label.setOpacity(0.0);
                label.setTranslateY(i == 0 ? 10.0 : 14.0);
                Duration duration = Duration.millis(i == 0 ? 200 : 250);
                Duration delay = Duration.millis(i * 65);
                FadeTransition fade = new FadeTransition(duration, label);
                fade.setToValue(1.0);
                fade.setDelay(delay);
                fade.setInterpolator(Interpolator.EASE_OUT);
                TranslateTransition slide = new TranslateTransition(duration, label);
                slide.setToY(0.0);
                slide.setDelay(delay);
                slide.setInterpolator(Interpolator.EASE_OUT);
                summaryTransition.getChildren().addAll(fade, slide);
            }
            summaryTransition.play();
        }
    }

    public void updateLayoutResponsiveness(double width) {
        if (cardFeature == null || gridSection2 == null) return;
        boolean shouldStack = width > 0 && width < 820;
        if (shouldStack == isStacked) return;
        isStacked = shouldStack;

        cardFeature.getColumnConstraints().clear();
        gridSection2.getColumnConstraints().clear();

        if (shouldStack) {
            setColumnPercent(cardFeature, 100.0);
            setColumnPercent(gridSection2, 100.0);

            GridPane.setColumnIndex(nodeField, 0);
            GridPane.setRowIndex(nodeField, 0);
            GridPane.setColumnIndex(detailPanel, 0);
            GridPane.setRowIndex(detailPanel, 1);
            GridPane.setColumnIndex(cardGraphSample, 0);
            GridPane.setRowIndex(cardGraphSample, 0);
            GridPane.setColumnIndex(cardCpuSample, 0);
            GridPane.setRowIndex(cardCpuSample, 1);

            if (!cardFeature.getStyleClass().contains("stacked")) {
                cardFeature.getStyleClass().add("stacked");
            }
        } else {
            setColumnPercent(cardFeature, 57.0, 43.0);
            setColumnPercent(gridSection2, 50.0, 50.0);

            GridPane.setColumnIndex(nodeField, 0);
            GridPane.setRowIndex(nodeField, 0);
            GridPane.setColumnIndex(detailPanel, 1);
            GridPane.setRowIndex(detailPanel, 0);
            GridPane.setColumnIndex(cardGraphSample, 0);
            GridPane.setRowIndex(cardGraphSample, 0);
            GridPane.setColumnIndex(cardCpuSample, 1);
            GridPane.setRowIndex(cardCpuSample, 0);

            cardFeature.getStyleClass().remove("stacked");
        }
    }

    private void setColumnPercent(GridPane grid, double... percents) {
        for (double p : percents) {
            ColumnConstraints col = new ColumnConstraints();
            col.setPercentWidth(p);
            col.setHgrow(Priority.ALWAYS);
            grid.getColumnConstraints().add(col);
        }
    }

    public boolean isLayoutStacked() {
        return isStacked;
    }
}
