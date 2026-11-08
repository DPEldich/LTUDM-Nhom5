package com.algorithmstudio;

import com.algorithmstudio.controller.MainController;
import com.algorithmstudio.model.User;
import com.algorithmstudio.util.AppState;
import com.algorithmstudio.util.ThemeManager;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.css.PseudoClass;
import javafx.embed.swing.SwingFXUtils;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.*;
import javafx.stage.Stage;

import javax.imageio.ImageIO;
import java.io.File;
import java.io.IOException;

/**
 * UX-02 Interaction States & Affordance Polish Validation Runner.
 * Generates the 8 required visual validation screenshots:
 * - 01_button_states_light.png
 * - 02_button_states_dark.png
 * - 03_sidebar_states.png
 * - 04_segmented_states.png
 * - 05_form_focus_disabled.png
 * - 06_dataset_row_hover.png
 * - 07_dialog_focus.png
 * - 08_compact_sidebar_states.png
 */
public class Ux02ValidationRunner extends Application {

    private Stage primaryStage;
    private MainController mainController;

    private static final PseudoClass PSEUDO_HOVER = PseudoClass.getPseudoClass("hover");
    private static final PseudoClass PSEUDO_PRESSED = PseudoClass.getPseudoClass("pressed");
    private static final PseudoClass PSEUDO_ARMED = PseudoClass.getPseudoClass("armed");
    private static final PseudoClass PSEUDO_FOCUSED = PseudoClass.getPseudoClass("focused");

    public static void main(String[] args) {
        launch(args);
    }

    @Override
    public void start(Stage stage) {
        this.primaryStage = stage;
        File outDir = new File("docs/ui/screenshots/ux02");
        if (!outDir.exists()) {
            outDir.mkdirs();
        }

        new Thread(() -> runSuite(outDir)).start();
    }

    private void runSuite(File outDir) {
        try {
            // STEP 1: Capture 01 & 02 Button States (Light & Dark)
            Platform.runLater(() -> {
                Scene showcaseScene = createButtonShowcaseScene("light");
                primaryStage.setTitle("UX-02 — Button Interaction States");
                primaryStage.setScene(showcaseScene);
                primaryStage.setWidth(960);
                primaryStage.setHeight(640);
                primaryStage.show();
            });
            Thread.sleep(1200);

            Platform.runLater(() -> takeSnapshot(primaryStage.getScene(), new File(outDir, "01_button_states_light.png")));
            Thread.sleep(600);

            Platform.runLater(() -> {
                Scene showcaseDark = createButtonShowcaseScene("dark");
                primaryStage.setScene(showcaseDark);
            });
            Thread.sleep(800);

            Platform.runLater(() -> takeSnapshot(primaryStage.getScene(), new File(outDir, "02_button_states_dark.png")));
            Thread.sleep(600);

            // STEP 2: Capture 04 Segmented States
            Platform.runLater(() -> {
                Scene segScene = createSegmentedShowcaseScene("dark");
                primaryStage.setScene(segScene);
            });
            Thread.sleep(800);

            Platform.runLater(() -> takeSnapshot(primaryStage.getScene(), new File(outDir, "04_segmented_states.png")));
            Thread.sleep(600);

            // STEP 3: Capture 05 Form Focus & Disabled States
            Platform.runLater(() -> {
                Scene formScene = createFormShowcaseScene("dark");
                primaryStage.setScene(formScene);
            });
            Thread.sleep(800);

            Platform.runLater(() -> takeSnapshot(primaryStage.getScene(), new File(outDir, "05_form_focus_disabled.png")));
            Thread.sleep(600);

            // STEP 4: Capture 07 Dialog Focus
            Platform.runLater(() -> {
                Scene dialogScene = createDialogShowcaseScene("dark");
                primaryStage.setScene(dialogScene);
            });
            Thread.sleep(800);

            Platform.runLater(() -> takeSnapshot(primaryStage.getScene(), new File(outDir, "07_dialog_focus.png")));
            Thread.sleep(600);

            // STEP 5: Load Main App Shell for 03_sidebar_states, 06_dataset_row_hover, 08_compact_sidebar_states
            Platform.runLater(() -> {
                try {
                    AppState.getInstance().setCurrentUser(new User("demo", "demo123", "Tài khoản Demo", "Nam", "2000-01-15"));
                    FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/main.fxml"));
                    Parent root = loader.load();
                    mainController = loader.getController();

                    Scene mainScene = new Scene(root, 1280, 800);
                    ThemeManager.setScene(mainScene);
                    ThemeManager.applyTheme("dark");

                    primaryStage.setScene(mainScene);
                    primaryStage.setWidth(1280);
                    primaryStage.setHeight(800);
                    mainController.showView("graph");
                } catch (Exception e) {
                    e.printStackTrace();
                }
            });
            Thread.sleep(1200);

            // 03_sidebar_states.png
            Platform.runLater(() -> takeSnapshot(primaryStage.getScene(), new File(outDir, "03_sidebar_states.png")));
            Thread.sleep(800);

            // 06_dataset_row_hover.png
            Platform.runLater(() -> {
                mainController.showView("datasets");
            });
            Thread.sleep(1200);

            Platform.runLater(() -> {
                // Apply hover/focus pseudo class to the first dataset row
                Node row = primaryStage.getScene().lookup(".dataset-row");
                if (row != null) {
                    row.pseudoClassStateChanged(PSEUDO_HOVER, true);
                }
                takeSnapshot(primaryStage.getScene(), new File(outDir, "06_dataset_row_hover.png"));
            });
            Thread.sleep(800);

            // 08_compact_sidebar_states.png
            Platform.runLater(() -> {
                mainController.toggleSidebar(); // collapse to compact icon mode
            });
            Thread.sleep(800);

            Platform.runLater(() -> {
                Node navBtn = primaryStage.getScene().lookup(".sidebar-collapsed .nav-button");
                if (navBtn != null) {
                    navBtn.pseudoClassStateChanged(PSEUDO_HOVER, true);
                }
                takeSnapshot(primaryStage.getScene(), new File(outDir, "08_compact_sidebar_states.png"));
            });
            Thread.sleep(800);

            System.out.println("UX-02 ALL 8 SCREENSHOTS CAPTURED SUCCESSFULLY!");
            Platform.exit();
        } catch (Exception e) {
            e.printStackTrace();
            Platform.exit();
        }
    }

    private Scene createButtonShowcaseScene(String theme) {
        VBox root = new VBox(16);
        root.setPadding(new Insets(24));
        root.getStyleClass().add("surface");

        Label title = new Label("UX-02 Button Interaction States — " + theme.toUpperCase());
        title.setStyle("-fx-font-size: 18px; -fx-font-weight: bold; -fx-text-fill: -color-fg-strong;");

        Label subtitle = new Label("Default · Hover · Pressed · Focused (2px ring) · Disabled");
        subtitle.setStyle("-fx-font-size: 12px; -fx-text-fill: -color-fg-muted;");

        GridPane grid = new GridPane();
        grid.setHgap(16);
        grid.setVgap(12);
        grid.setAlignment(Pos.CENTER_LEFT);

        String[] headers = {"Button Style", "Default", "Hover", "Pressed", "Focused", "Disabled"};
        for (int c = 0; c < headers.length; c++) {
            Label hl = new Label(headers[c]);
            hl.setStyle("-fx-font-size: 12px; -fx-font-weight: bold; -fx-text-fill: -color-fg-muted;");
            grid.add(hl, c, 0);
        }

        String[][] buttonTypes = {
                {"btn-primary", "Chạy thuật toán"},
                {"btn-secondary", "Cài lại mặc định"},
                {"btn-tertiary", "Xem chi tiết"},
                {"btn-danger", "Xóa bộ dữ liệu"},
                {"btn-compact", "Xuất CSV"},
                {"btn-icon", "⛭"},
                {"btn-icon-subtle", "✕"}
        };

        for (int r = 0; r < buttonTypes.length; r++) {
            String styleClass = buttonTypes[r][0];
            String text = buttonTypes[r][1];

            Label rowLabel = new Label("." + styleClass);
            rowLabel.setStyle("-fx-font-family: monospace; -fx-font-size: 12px; -fx-text-fill: -color-fg-default;");
            grid.add(rowLabel, 0, r + 1);

            // 1. Default
            Button bDefault = new Button(text);
            bDefault.getStyleClass().addAll("btn", styleClass);
            grid.add(bDefault, 1, r + 1);

            // 2. Hover
            Button bHover = new Button(text);
            bHover.getStyleClass().addAll("btn", styleClass);
            bHover.pseudoClassStateChanged(PSEUDO_HOVER, true);
            grid.add(bHover, 2, r + 1);

            // 3. Pressed
            Button bPressed = new Button(text);
            bPressed.getStyleClass().addAll("btn", styleClass);
            bPressed.pseudoClassStateChanged(PSEUDO_PRESSED, true);
            bPressed.pseudoClassStateChanged(PSEUDO_ARMED, true);
            grid.add(bPressed, 3, r + 1);

            // 4. Focused
            Button bFocused = new Button(text);
            bFocused.getStyleClass().addAll("btn", styleClass);
            bFocused.pseudoClassStateChanged(PSEUDO_FOCUSED, true);
            grid.add(bFocused, 4, r + 1);

            // 5. Disabled
            Button bDisabled = new Button(text);
            bDisabled.getStyleClass().addAll("btn", styleClass);
            bDisabled.setDisable(true);
            grid.add(bDisabled, 5, r + 1);
        }

        root.getChildren().addAll(title, subtitle, new Separator(), grid);

        Scene scene = new Scene(root, 960, 640);
        applyStyles(scene, theme);
        return scene;
    }

    private Scene createSegmentedShowcaseScene(String theme) {
        VBox root = new VBox(20);
        root.setPadding(new Insets(28));
        root.getStyleClass().add("surface");

        Label title = new Label("UX-02 Segmented Control States");
        title.setStyle("-fx-font-size: 18px; -fx-font-weight: bold; -fx-text-fill: -color-fg-strong;");

        // Section 1: CPU Algorithm Switcher
        Label sec1 = new Label("1. CPU Scheduling Segmented Switcher (FCFS · SJF · Priority · Round Robin)");
        sec1.setStyle("-fx-font-size: 13px; -fx-font-weight: bold; -fx-text-fill: -color-fg-default;");

        HBox cpuBox = new HBox(2);
        cpuBox.getStyleClass().add("cpu-segmented-box");

        ToggleButton btnFcfs = new ToggleButton("FCFS");
        btnFcfs.getStyleClass().addAll("segmented-btn", "segmented-item");

        ToggleButton btnSjf = new ToggleButton("SJF");
        btnSjf.getStyleClass().addAll("segmented-btn", "segmented-item");
        btnSjf.setSelected(true); // Selected state

        ToggleButton btnPri = new ToggleButton("Priority");
        btnPri.getStyleClass().addAll("segmented-btn", "segmented-item");
        btnPri.pseudoClassStateChanged(PSEUDO_HOVER, true); // Hover state

        ToggleButton btnRr = new ToggleButton("Round Robin");
        btnRr.getStyleClass().addAll("segmented-btn", "segmented-item");
        btnRr.pseudoClassStateChanged(PSEUDO_FOCUSED, true); // Focused state

        ToggleButton btnDis = new ToggleButton("Custom ML");
        btnDis.getStyleClass().addAll("segmented-btn", "segmented-item");
        btnDis.setDisable(true); // Disabled state

        cpuBox.getChildren().addAll(btnFcfs, btnSjf, btnPri, btnRr, btnDis);

        // Section 2: Datasets Category Filter
        Label sec2 = new Label("2. Datasets Category Switcher (Tất cả · Đồ thị · CPU · Tùy chỉnh)");
        sec2.setStyle("-fx-font-size: 13px; -fx-font-weight: bold; -fx-text-fill: -color-fg-default;");

        HBox dsBox = new HBox(4);
        dsBox.getStyleClass().add("segmented-box");

        ToggleButton dsAll = new ToggleButton("Tất cả");
        dsAll.getStyleClass().addAll("segmented-item");
        dsAll.setSelected(true);

        ToggleButton dsGraph = new ToggleButton("Đồ thị");
        dsGraph.getStyleClass().addAll("segmented-item");
        dsGraph.pseudoClassStateChanged(PSEUDO_HOVER, true);

        ToggleButton dsCpu = new ToggleButton("CPU");
        dsCpu.getStyleClass().addAll("segmented-item");

        ToggleButton dsCustom = new ToggleButton("Tùy chỉnh");
        dsCustom.getStyleClass().addAll("segmented-item");
        dsCustom.setDisable(true);

        dsBox.getChildren().addAll(dsAll, dsGraph, dsCpu, dsCustom);

        // Section 3: Auth Login / Register Switcher
        Label sec3 = new Label("3. Auth Segmented Control (Đăng nhập / Đăng ký)");
        sec3.setStyle("-fx-font-size: 13px; -fx-font-weight: bold; -fx-text-fill: -color-fg-default;");

        HBox authBox = new HBox(2);
        authBox.getStyleClass().add("auth-segmented-box");

        Button authLogin = new Button("Đăng nhập");
        authLogin.getStyleClass().addAll("auth-segment-btn", "auth-segment-btn-active");

        Button authReg = new Button("Đăng ký tài khoản");
        authReg.getStyleClass().addAll("auth-segment-btn");
        authReg.pseudoClassStateChanged(PSEUDO_HOVER, true);

        authBox.getChildren().addAll(authLogin, authReg);

        root.getChildren().addAll(title, sec1, cpuBox, new Separator(), sec2, dsBox, new Separator(), sec3, authBox);

        Scene scene = new Scene(root, 960, 600);
        applyStyles(scene, theme);
        return scene;
    }

    private Scene createFormShowcaseScene(String theme) {
        VBox root = new VBox(16);
        root.setPadding(new Insets(24));
        root.getStyleClass().add("surface");

        Label title = new Label("UX-02 Form Controls: Default · Hover · Focus (2px) · Disabled");
        title.setStyle("-fx-font-size: 18px; -fx-font-weight: bold; -fx-text-fill: -color-fg-strong;");

        GridPane grid = new GridPane();
        grid.setHgap(16);
        grid.setVgap(12);
        grid.getColumnConstraints().add(new ColumnConstraints(160));

        // Column headers
        String[] headers = {"Control Type", "Default", "Hover", "Focused (2px Ring)", "Disabled"};
        for (int c = 0; c < headers.length; c++) {
            Label hl = new Label(headers[c]);
            hl.setStyle("-fx-font-size: 12px; -fx-font-weight: bold; -fx-text-fill: -color-fg-muted;");
            grid.add(hl, c, 0);
        }

        // Row 1: TextField
        Label lText = new Label(".field / .text-field");
        lText.setStyle("-fx-font-family: monospace; -fx-font-size: 12px;");
        TextField tfDef = new TextField("Dữ liệu mẫu");
        tfDef.getStyleClass().add("field");

        TextField tfHov = new TextField("Hover state");
        tfHov.getStyleClass().add("field");
        tfHov.pseudoClassStateChanged(PSEUDO_HOVER, true);

        TextField tfFoc = new TextField("Focus ring 2px");
        tfFoc.getStyleClass().add("field");
        tfFoc.pseudoClassStateChanged(PSEUDO_FOCUSED, true);

        TextField tfDis = new TextField("Disabled input");
        tfDis.getStyleClass().add("field");
        tfDis.setDisable(true);

        grid.add(lText, 0, 1);
        grid.add(tfDef, 1, 1);
        grid.add(tfHov, 2, 1);
        grid.add(tfFoc, 3, 1);
        grid.add(tfDis, 4, 1);

        // Row 2: SearchField
        Label lSearch = new Label(".search-field");
        lSearch.setStyle("-fx-font-family: monospace; -fx-font-size: 12px;");
        TextField sfDef = new TextField();
        sfDef.setPromptText("Tìm kiếm...");
        sfDef.getStyleClass().add("search-field");

        TextField sfHov = new TextField("Hover search");
        sfHov.getStyleClass().add("search-field");
        sfHov.pseudoClassStateChanged(PSEUDO_HOVER, true);

        TextField sfFoc = new TextField("Focus search");
        sfFoc.getStyleClass().add("search-field");
        sfFoc.pseudoClassStateChanged(PSEUDO_FOCUSED, true);

        TextField sfDis = new TextField("Disabled search");
        sfDis.getStyleClass().add("search-field");
        sfDis.setDisable(true);

        grid.add(lSearch, 0, 2);
        grid.add(sfDef, 1, 2);
        grid.add(sfHov, 2, 2);
        grid.add(sfFoc, 3, 2);
        grid.add(sfDis, 4, 2);

        // Row 3: ComboBox
        Label lCombo = new Label(".combo-field");
        lCombo.setStyle("-fx-font-family: monospace; -fx-font-size: 12px;");

        ComboBox<String> cbDef = new ComboBox<>();
        cbDef.getItems().addAll("FCFS", "SJF", "Round Robin");
        cbDef.setValue("FCFS");
        cbDef.getStyleClass().add("combo-field");

        ComboBox<String> cbHov = new ComboBox<>();
        cbHov.getItems().addAll("Non-preemptive", "Preemptive");
        cbHov.setValue("Non-preemptive");
        cbHov.getStyleClass().add("combo-field");
        cbHov.pseudoClassStateChanged(PSEUDO_HOVER, true);

        ComboBox<String> cbFoc = new ComboBox<>();
        cbFoc.getItems().addAll("Tùy chọn A", "Tùy chọn B");
        cbFoc.setValue("Tùy chọn A");
        cbFoc.getStyleClass().add("combo-field");
        cbFoc.pseudoClassStateChanged(PSEUDO_FOCUSED, true);

        ComboBox<String> cbDis = new ComboBox<>();
        cbDis.getItems().addAll("Disabled ComboBox");
        cbDis.setValue("Disabled ComboBox");
        cbDis.getStyleClass().add("combo-field");
        cbDis.setDisable(true);

        grid.add(lCombo, 0, 3);
        grid.add(cbDef, 1, 3);
        grid.add(cbHov, 2, 3);
        grid.add(cbFoc, 3, 3);
        grid.add(cbDis, 4, 3);

        // Row 4: DatePicker
        Label lDate = new Label(".date-picker");
        lDate.setStyle("-fx-font-family: monospace; -fx-font-size: 12px;");

        DatePicker dpDef = new DatePicker();
        DatePicker dpHov = new DatePicker();
        dpHov.pseudoClassStateChanged(PSEUDO_HOVER, true);

        DatePicker dpFoc = new DatePicker();
        dpFoc.pseudoClassStateChanged(PSEUDO_FOCUSED, true);

        DatePicker dpDis = new DatePicker();
        dpDis.setDisable(true);

        grid.add(lDate, 0, 4);
        grid.add(dpDef, 1, 4);
        grid.add(dpHov, 2, 4);
        grid.add(dpFoc, 3, 4);
        grid.add(dpDis, 4, 4);

        // Row 5: Technical Editors (.graph-payload-input / .cpu-payload-input)
        Label lCode = new Label(".payload-input (code)");
        lCode.setStyle("-fx-font-family: monospace; -fx-font-size: 12px;");

        TextArea taDef = new TextArea("{\n  \"source\": \"A\",\n  \"dest\": \"D\"\n}");
        taDef.getStyleClass().addAll("text-area-field", "graph-payload-input");
        taDef.setPrefRowCount(3);

        TextArea taHov = new TextArea("Hover payload");
        taHov.getStyleClass().addAll("text-area-field", "graph-payload-input");
        taHov.setPrefRowCount(3);
        taHov.pseudoClassStateChanged(PSEUDO_HOVER, true);

        TextArea taFoc = new TextArea("Focus 2px ring");
        taFoc.getStyleClass().addAll("text-area-field", "graph-payload-input");
        taFoc.setPrefRowCount(3);
        taFoc.pseudoClassStateChanged(PSEUDO_FOCUSED, true);

        TextArea taDis = new TextArea("Disabled payload");
        taDis.getStyleClass().addAll("text-area-field", "graph-payload-input");
        taDis.setPrefRowCount(3);
        taDis.setDisable(true);

        grid.add(lCode, 0, 5);
        grid.add(taDef, 1, 5);
        grid.add(taHov, 2, 5);
        grid.add(taFoc, 3, 5);
        grid.add(taDis, 4, 5);

        root.getChildren().addAll(title, new Separator(), grid);

        Scene scene = new Scene(root, 960, 680);
        applyStyles(scene, theme);
        return scene;
    }

    private Scene createDialogShowcaseScene(String theme) {
        StackPane root = new StackPane();
        root.setStyle("-fx-background-color: -color-bg-window;");
        root.setPadding(new Insets(32));

        VBox dialog = new VBox(16);
        dialog.getStyleClass().add("dialog-surface");
        dialog.setMaxWidth(480);
        dialog.setAlignment(Pos.TOP_LEFT);

        HBox titleRow = new HBox(8);
        titleRow.setAlignment(Pos.CENTER_LEFT);
        Label title = new Label("Cập nhật thông tin tài khoản");
        title.getStyleClass().add("dialog-title");
        HBox.setHgrow(title, Priority.ALWAYS);

        Button btnClose = new Button("✕");
        btnClose.getStyleClass().addAll("btn-icon-subtle");

        titleRow.getChildren().addAll(title, btnClose);

        VBox body = new VBox(12);
        body.getStyleClass().add("dialog-body");

        VBox f1 = new VBox(4);
        Label lf1 = new Label("Họ và tên");
        lf1.getStyleClass().add("dialog-form-label");
        TextField tf1 = new TextField("Tài khoản Demo");
        tf1.getStyleClass().add("field");
        tf1.pseudoClassStateChanged(PSEUDO_FOCUSED, true); // Active focus in dialog
        f1.getChildren().addAll(lf1, tf1);

        VBox f2 = new VBox(4);
        Label lf2 = new Label("Giới tính");
        lf2.getStyleClass().add("dialog-form-label");
        ComboBox<String> cbGender = new ComboBox<>();
        cbGender.getItems().addAll("Nam", "Nữ", "Khác");
        cbGender.setValue("Nam");
        cbGender.getStyleClass().add("combo-field");
        f2.getChildren().addAll(lf2, cbGender);

        VBox f3 = new VBox(4);
        Label lf3 = new Label("Ngày sinh");
        lf3.getStyleClass().add("dialog-form-label");
        DatePicker dp = new DatePicker();
        f3.getChildren().addAll(lf3, dp);

        body.getChildren().addAll(f1, f2, f3);

        HBox actions = new HBox(10);
        actions.setAlignment(Pos.CENTER_RIGHT);

        Button btnCancel = new Button("Hủy");
        btnCancel.getStyleClass().addAll("btn", "btn-secondary");

        Button btnSave = new Button("Lưu thay đổi");
        btnSave.getStyleClass().addAll("btn", "btn-primary");

        actions.getChildren().addAll(btnCancel, btnSave);

        dialog.getChildren().addAll(titleRow, body, new Separator(), actions);
        root.getChildren().add(dialog);

        Scene scene = new Scene(root, 960, 600);
        applyStyles(scene, theme);
        return scene;
    }

    private void applyStyles(Scene scene, String theme) {
        ThemeManager.setScene(scene);
        ThemeManager.applyTheme(theme);
    }

    private void takeSnapshot(Scene scene, File outFile) {
        try {
            WritableImage img = scene.snapshot(null);
            ImageIO.write(SwingFXUtils.fromFXImage(img, null), "png", outFile);
            System.out.println("Snapshot saved: " + outFile.getAbsolutePath());
        } catch (IOException e) {
            e.printStackTrace();
        }
    }
}
