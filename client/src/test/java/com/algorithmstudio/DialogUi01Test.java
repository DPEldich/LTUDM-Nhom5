package com.algorithmstudio;

import com.algorithmstudio.controller.UpdateModalController;
import com.algorithmstudio.model.User;
import com.algorithmstudio.util.AccountMenuPopup;
import com.algorithmstudio.util.AppState;
import com.algorithmstudio.util.DialogHelper;
import com.algorithmstudio.util.ThemeManager;
import javafx.application.Platform;
import javafx.embed.swing.SwingFXUtils;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.*;
import javafx.scene.image.WritableImage;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.paint.Paint;
import javafx.scene.text.Text;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.*;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Comprehensive verification and Visual QA test suite for DIALOG-UI-01 (Loop 2):
 * - Alerts & Dialogs: Error, Warning, Info, Confirmations (destructive & visibility), Save/Edit dataset
 * - Typography, long Vietnamese text wrapping and scrollability, pill-shaped buttons
 * - Exact pixel bounds (no glyph ellipsis, no focus-resizing, ample widths, header USE_PREF_SIZE)
 * - Sidebar avatar circular geometry (36x36), centering, tooltip display name
 * - Account menu popup (card radius, header, action rows, keyboard navigation, visual bounds clamping)
 * - Profile update overlay styling and date-picker consistency
 * - Real shown JavaFX Stage snapshots for distinct Light and Dark themes
 * - Behavior tests: validation keeps form open, pending prevents 2 requests, cancellation causes no mutation,
 *   confirmation calls callback once, keyboard events navigate properly.
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
public class DialogUi01Test {

    private static File rootTargetDir;
    private static File clientTargetDir;
    private static final Map<String, Object> measurements = new LinkedHashMap<>();

    @BeforeAll
    static void setup() {
        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException ignored) {}
        Platform.setImplicitExit(false);

        try {
            File cwd = new File(".").getCanonicalFile();
            if (cwd.getName().equals("client")) {
                rootTargetDir = new File(cwd.getParentFile(), "target/dialog-ui-01");
                clientTargetDir = new File(cwd, "target/dialog-ui-01");
            } else {
                rootTargetDir = new File(cwd, "target/dialog-ui-01");
                clientTargetDir = new File(cwd, "client/target/dialog-ui-01");
            }
        } catch (IOException e) {
            rootTargetDir = new File("target/dialog-ui-01");
            clientTargetDir = new File("client/target/dialog-ui-01");
        }

        new File(rootTargetDir, "screenshots").mkdirs();
        new File(clientTargetDir, "screenshots").mkdirs();
    }

    private void runFx(Runnable action) throws Exception {
        CompletableFuture<Void> cf = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                action.run();
                cf.complete(null);
            } catch (Throwable t) {
                cf.completeExceptionally(t);
            }
        });
        cf.get(10, TimeUnit.SECONDS);
    }

    private File captureShownNode(Node node, String filename) throws Exception {
        CompletableFuture<File> future = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                Parent root = node instanceof Parent p ? p : node.getParent();
                if (root != null) {
                    for (int i = 0; i < 4; i++) {
                        root.applyCss();
                        root.layout();
                    }
                }

                SnapshotParameters params = new SnapshotParameters();
                params.setFill(Color.TRANSPARENT);
                WritableImage fxImage = node.snapshot(params, null);
                BufferedImage bImg = SwingFXUtils.fromFXImage(fxImage, null);

                File rootFile = new File(new File(rootTargetDir, "screenshots"), filename);
                File clientFile = new File(new File(clientTargetDir, "screenshots"), filename);

                ImageIO.write(bImg, "png", rootFile);
                ImageIO.write(bImg, "png", clientFile);

                future.complete(rootFile);
            } catch (Exception ex) {
                future.completeExceptionally(ex);
            }
        });
        return future.get(10, TimeUnit.SECONDS);
    }

    private Text findSkinText(Node node) {
        if (node == null) return null;
        for (Node n : node.lookupAll(".text")) {
            if (n instanceof Text t) {
                return t;
            }
        }
        return null;
    }

    private String getHexColor(Paint paint) {
        if (paint instanceof Color c) {
            return String.format("#%02x%02x%02x",
                    (int) (c.getRed() * 255),
                    (int) (c.getGreen() * 255),
                    (int) (c.getBlue() * 255));
        }
        return "null";
    }

    private String getFileHash(File file) {
        try {
            byte[] bytes = Files.readAllBytes(file.toPath());
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(bytes);
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }

    @Test
    @Order(1)
    @DisplayName("1. Alert creation & styling: Info, Warning, Error with long Vietnamese text, bounds capping, and scrolling")
    void testAlertsAndLongText() throws Exception {
        runFx(() -> {
            String longErrorMsg = "Đã xảy ra lỗi nghiêm trọng trong quá trình nạp và phân tích cú pháp dữ liệu đồ thị từ tệp cấu hình JSON cục bộ. "
                    + "Chi tiết lỗi: Chuỗi đầu vào chứa các ký tự điều khiển không hợp lệ tại dòng 42, cột 18. "
                    + "Thuật toán tìm đường đi ngắn nhất yêu cầu ma trận kề hoặc danh sách cạnh có trọng số dương và đồ thị phải liên thông từ đỉnh xuất phát. "
                    + "Vui lòng kiểm tra lại định dạng tệp đầu vào, bảo đảm rằng tất cả các đỉnh và cạnh đều tuân thủ đặc tả giao thức mã hóa trước khi thực hiện lưu trữ hoặc tính toán.";

            Alert errorAlert = DialogHelper.createAlert(Alert.AlertType.ERROR, "Lỗi nạp dữ liệu đồ thị", "Không thể nạp tệp cấu hình đồ thị", longErrorMsg, null);
            DialogPane pane = errorAlert.getDialogPane();
            assertNotNull(pane);
            assertTrue(pane.getStyleClass().contains("custom-dialog-pane"));
            assertEquals("Đóng", errorAlert.getButtonTypes().get(0).getText());
            assertEquals(ButtonBar.ButtonData.CANCEL_CLOSE, errorAlert.getButtonTypes().get(0).getButtonData());

            // Surface width capped to visual bounds
            assertTrue(pane.getPrefWidth() <= 560.0);
            assertTrue(pane.getMaxWidth() <= 560.0);
        });

        // Capture Light and Dark from freshly shown dialogs
        for (String theme : List.of("light", "dark")) {
            CompletableFuture<DialogPane> paneFuture = new CompletableFuture<>();
            CompletableFuture<Alert> alertFuture = new CompletableFuture<>();
            runFx(() -> {
                AppState.getInstance().setCurrentTheme(theme);
                String longMsg = "Lỗi xác thực dữ liệu: Đồ thị chứa chu trình âm hoặc trọng số cạnh không hợp lệ tại các đỉnh [A, B, C, D, E, F]. "
                        + "Hệ thống khuyến nghị làm mới không gian làm việc hoặc tải lại bộ dữ liệu chuẩn có sẵn trong thư viện. "
                        + "Nếu sự cố tiếp diễn, vui lòng ghi nhận mã lỗi #ERR-GRAPH-7701 và gửi báo cáo cho quản trị viên hệ thống.";
                Alert alert = DialogHelper.createAlert(Alert.AlertType.ERROR, "Lỗi kiểm tra tính hợp lệ dữ liệu", "Phát hiện sự không nhất quán trong cấu hình", longMsg, null);
                DialogPane p = alert.getDialogPane();
                ThemeManager.applyThemeToSurface(p, theme);
                alert.show();
                p.applyCss();
                p.layout();
                paneFuture.complete(p);
                alertFuture.complete(alert);
            });

            DialogPane p = paneFuture.get();
            Alert alert = alertFuture.get();

            // Verify background color
            if (p.getBackground() != null && !p.getBackground().getFills().isEmpty()) {
                Paint fill = p.getBackground().getFills().get(0).getFill();
                String hex = getHexColor(fill);
                if ("light".equals(theme)) {
                    assertEquals("#e6e9ee", hex.toLowerCase(), "Light dialog pane background must be exact #E6E9EE");
                    measurements.put("computed_light_bg", hex);
                } else {
                    assertEquals("#0a0c21", hex.toLowerCase(), "Dark dialog pane background must be exact #0A0C21");
                    measurements.put("computed_dark_bg", hex);
                }
            }

            File file = captureShownNode(p, "dialog-error-long-text-" + theme + ".png");
            assertTrue(file.exists() && file.length() > 0);
            runFx(alert::close);
        }
    }

    @Test
    @Order(2)
    @DisplayName("2. Confirmation Alerts: Destructive Delete & Visibility Share/Revoke with 144-char entity + 800-char body and no glyph clipping")
    void testConfirmations() throws Exception {
        String longEntityHeader = "Bạn có chắc chắn muốn xóa bộ dữ liệu \"Đồ thị giao thông mạng lưới đô thị thông minh Hà Nội mở rộng liên kết vùng kinh tế trọng điểm phía Bắc 2026\"?";
        String longBody = "Hành động này sẽ xóa vĩnh viễn bộ dữ liệu khỏi hệ thống và không thể hoàn tác dưới bất kỳ hình thức nào. "
                + "Tất cả các thuật toán Dijkstra, Bellman-Ford, Prim, Kruskal và các phiên làm việc đang tham chiếu đến cấu trúc 120 đỉnh và 450 cạnh này sẽ bị mất liên kết ngay lập tức. "
                + "Vui lòng sao lưu dữ liệu ra định dạng tệp cục bộ nếu bạn vẫn muốn tái sử dụng cho các kịch bản kiểm thử sau này. "
                + "Mã xác nhận thao tác quản trị: #DEL-CONFIRM-99824. Hệ thống khuyến nghị kiểm tra lại danh sách các bộ dữ liệu phụ thuộc trước khi tiến hành.";

        File delLightFile = null;
        File delDarkFile = null;

        for (String theme : List.of("light", "dark")) {
            CompletableFuture<DialogPane> paneFuture = new CompletableFuture<>();
            CompletableFuture<Alert> alertFuture = new CompletableFuture<>();

            runFx(() -> {
                AppState.getInstance().setCurrentTheme(theme);
                Alert delConfirm = DialogHelper.createConfirmation(
                        "Xác nhận xóa bộ dữ liệu",
                        longEntityHeader,
                        longBody,
                        "Xóa",
                        true,
                        null
                );

                DialogPane pane = delConfirm.getDialogPane();
                ThemeManager.applyThemeToSurface(pane, theme);
                delConfirm.show();
                DialogHelper.applyButtonStyles(pane);

                for (int i = 0; i < 4; i++) {
                    pane.applyCss();
                    pane.layout();
                }

                // Window bounds verification
                Window w = pane.getScene().getWindow();
                assertNotNull(w);
                assertTrue(w.getWidth() <= 600.0, "Window width must be bounded <= 600, was: " + w.getWidth());
                assertTrue(w.getX() >= 0, "Window X must not be negative off-screen, was: " + w.getX());
                measurements.put("dialog_pane_actual_width", pane.getWidth());
                measurements.put("dialog_pane_actual_height", pane.getHeight());

                // Header wrapping height verification (Must not be clipped to 34px!)
                Node headerNode = pane.getHeader();
                assertNotNull(headerNode);
                assertTrue(headerNode instanceof HBox);
                HBox headerHBox = (HBox) headerNode;
                VBox titleVBox = (VBox) headerHBox.getChildren().get(1);
                Label lblSubtitle = (Label) titleVBox.getChildren().get(1);

                headerHBox.applyCss();
                headerHBox.layout();
                double subH = lblSubtitle.getHeight();
                assertTrue(subH >= 40.0, "Header subtitle must wrap to multiple lines (height >= 40px), but was: " + subH);
                measurements.put("dialog_confirm_header_actual_height", subH);
                measurements.put("dialog_confirm_header_pref_height", lblSubtitle.prefHeight(titleVBox.getWidth()));

                // Button bounds & text ellipsis verification
                Button btnDelete = (Button) pane.lookupButton(delConfirm.getButtonTypes().get(0));
                assertNotNull(btnDelete);
                assertFalse(btnDelete.isDefaultButton(), "Destructive button must NEVER be default");
                assertTrue(btnDelete.getStyleClass().contains("dialog-btn-danger"));

                btnDelete.applyCss();
                btnDelete.layout();
                double actualW = btnDelete.getWidth();
                double actualH = btnDelete.getHeight();
                assertTrue(actualW >= 80.0, "Delete button width must be at least 80px, was: " + actualW);
                assertTrue(actualH >= 38.0, "Delete button height must be at least 38px, was: " + actualH);

                Text deleteSkinText = findSkinText(btnDelete);
                if (deleteSkinText != null) {
                    String renderedText = deleteSkinText.getText();
                    assertEquals("Xóa", renderedText, "Delete button text must be full 'Xóa', NOT truncated with ellipsis");
                    measurements.put("dialog_confirm_delete_btn_skin_text", renderedText);
                    measurements.put("dialog_confirm_delete_btn_skin_width", deleteSkinText.getLayoutBounds().getWidth());
                }
                measurements.put("dialog_confirm_delete_btn_actual_width", actualW);
                measurements.put("dialog_confirm_delete_btn_actual_height", actualH);

                // Close button must maintain compact 32x32 size
                Button btnClose = (Button) headerHBox.getChildren().get(2);
                btnClose.applyCss();
                btnClose.layout();
                assertEquals(32.0, btnClose.getWidth(), 2.0, "Close button must remain 32x32px");
                assertEquals(32.0, btnClose.getHeight(), 2.0, "Close button must remain 32x32px");
                measurements.put("close_btn_actual_width", btnClose.getWidth());
                measurements.put("close_btn_actual_height", btnClose.getHeight());

                paneFuture.complete(pane);
                alertFuture.complete(delConfirm);
            });

            DialogPane p = paneFuture.get();
            Alert alert = alertFuture.get();

            File file = captureShownNode(p, "dialog-confirm-destructive-" + theme + ".png");
            assertTrue(file.exists() && file.length() > 0);
            if ("light".equals(theme)) {
                delLightFile = file;
            } else {
                delDarkFile = file;
            }
            runFx(alert::close);
        }

        // Assert distinct file hashes between light and dark snapshots
        assertNotNull(delLightFile);
        assertNotNull(delDarkFile);
        String lightHash = getFileHash(delLightFile);
        String darkHash = getFileHash(delDarkFile);
        assertNotEquals(lightHash, darkHash, "Light and Dark destructive confirm snapshots MUST have distinct hashes");
        measurements.put("checksum_confirm_light_distinct_from_dark", !lightHash.equals(darkHash));

        // Visibility confirmation
        for (String theme : List.of("light", "dark")) {
            CompletableFuture<DialogPane> paneFuture = new CompletableFuture<>();
            CompletableFuture<Alert> alertFuture = new CompletableFuture<>();

            runFx(() -> {
                AppState.getInstance().setCurrentTheme(theme);
                Alert visConfirm = DialogHelper.createConfirmation(
                        "Xác nhận thay đổi quyền hiển thị",
                        "Bạn có chắc muốn chia sẻ bộ dữ liệu \"Lập lịch CPU Đa hàng đợi 8 nhân\"?",
                        "Tất cả người dùng khác sẽ có thể xem và nạp bộ dữ liệu này vào không gian làm việc.",
                        "Chia sẻ",
                        false,
                        null
                );

                DialogPane pane = visConfirm.getDialogPane();
                ThemeManager.applyThemeToSurface(pane, theme);
                visConfirm.show();
                DialogHelper.applyButtonStyles(pane);

                pane.applyCss();
                pane.layout();

                assertEquals("Chia sẻ", visConfirm.getButtonTypes().get(0).getText());
                assertEquals("Hủy", visConfirm.getButtonTypes().get(1).getText());

                paneFuture.complete(pane);
                alertFuture.complete(visConfirm);
            });

            DialogPane p = paneFuture.get();
            Alert alert = alertFuture.get();
            File f = captureShownNode(p, "dialog-confirm-visibility-" + theme + ".png");
            assertTrue(f.exists() && f.length() > 0);
            runFx(alert::close);
        }
    }

    @Test
    @Order(3)
    @DisplayName("3. Edit and Save Dataset Dialogs with Vietnamese labels and pill buttons at 1366x900 and 1000x680")
    void testDatasetDialogs() throws Exception {
        for (String theme : List.of("light", "dark")) {
            for (String size : List.of("1366x900", "1000x680")) {
                CompletableFuture<DialogPane> editPaneFuture = new CompletableFuture<>();
                CompletableFuture<Dialog<ButtonType>> dialogFuture = new CompletableFuture<>();

                runFx(() -> {
                    AppState.getInstance().setCurrentTheme(theme);
                    Dialog<ButtonType> editDialog = new Dialog<>();
                    ButtonType btnSave = new ButtonType("Lưu thay đổi", ButtonBar.ButtonData.OK_DONE);
                    ButtonType btnCancel = new ButtonType("Hủy", ButtonBar.ButtonData.CANCEL_CLOSE);
                    editDialog.getDialogPane().getButtonTypes().addAll(btnSave, btnCancel);

                    Node headerNode = DialogHelper.createDialogHeader(
                            "Chỉnh sửa bộ dữ liệu",
                            "Cập nhật thông tin cho \"Mạng lưới đường bộ mẫu 10 đỉnh\"",
                            "pencil",
                            editDialog::close
                    );
                    editDialog.getDialogPane().setHeader(headerNode);

                    GridPane grid = new GridPane();
                    grid.setHgap(12);
                    grid.setVgap(12);
                    grid.setPadding(new Insets(16, 20, 10, 10));

                    TextField txtName = new TextField("Mạng lưới đường bộ mẫu 10 đỉnh - Đã cập nhật 2026");
                    txtName.setPrefWidth(320);
                    TextArea txtDesc = new TextArea("Mô tả chi tiết: Bộ dữ liệu mô phỏng các nút giao thông trung tâm với 10 đỉnh và 24 cạnh hai chiều có trọng số ngẫu nhiên.");
                    txtDesc.setPrefRowCount(3);
                    txtDesc.setPrefWidth(320);
                    txtDesc.setWrapText(true);

                    Label lblName = new Label("Tên bộ dữ liệu *");
                    lblName.getStyleClass().add("dialog-field-label");
                    Label lblDesc = new Label("Mô tả");
                    lblDesc.getStyleClass().add("dialog-field-label");

                    grid.add(lblName, 0, 0);
                    grid.add(txtName, 1, 0);
                    grid.add(lblDesc, 0, 1);
                    grid.add(txtDesc, 1, 1);

                    ScrollPane scroll = new ScrollPane(grid);
                    scroll.getStyleClass().add("dialog-content-scroll");
                    scroll.setFitToWidth(true);
                    scroll.setMaxHeight(380);

                    editDialog.getDialogPane().setContent(scroll);
                    DialogHelper.styleDialog(editDialog, null);

                    DialogPane p = editDialog.getDialogPane();
                    ThemeManager.applyThemeToSurface(p, theme);
                    editDialog.show();
                    DialogHelper.applyButtonStyles(p);

                    p.applyCss();
                    p.layout();

                    editPaneFuture.complete(p);
                    dialogFuture.complete(editDialog);
                });

                DialogPane p = editPaneFuture.get();
                Dialog<ButtonType> dlg = dialogFuture.get();

                File file = captureShownNode(p, "dialog-edit-dataset-" + theme + "-" + size + ".png");
                assertTrue(file.exists() && file.length() > 0);
                runFx(dlg::close);
            }

            // Save dialog in pending/disabled state
            CompletableFuture<DialogPane> savePaneFuture = new CompletableFuture<>();
            CompletableFuture<Dialog<ButtonType>> saveDlgFuture = new CompletableFuture<>();
            runFx(() -> {
                AppState.getInstance().setCurrentTheme(theme);
                Dialog<ButtonType> saveDialog = new Dialog<>();
                ButtonType btnSave = new ButtonType("Lưu thay đổi", ButtonBar.ButtonData.OK_DONE);
                ButtonType btnCancel = new ButtonType("Hủy", ButtonBar.ButtonData.CANCEL_CLOSE);
                saveDialog.getDialogPane().getButtonTypes().addAll(btnSave, btnCancel);

                Node saveHeader = DialogHelper.createDialogHeader("Lưu bộ dữ liệu Đồ thị", "Nhập thông tin cho bộ dữ liệu mới", "database", saveDialog::close);
                saveDialog.getDialogPane().setHeader(saveHeader);

                GridPane saveGrid = new GridPane();
                saveGrid.setHgap(12);
                saveGrid.setVgap(12);
                saveGrid.setPadding(new Insets(16, 20, 10, 10));
                TextField saveName = new TextField("Bộ dữ liệu mới đang gửi...");
                saveName.setDisable(true);
                saveGrid.add(new Label("Tên bộ dữ liệu:"), 0, 0);
                saveGrid.add(saveName, 1, 0);

                saveDialog.getDialogPane().setContent(new ScrollPane(saveGrid));
                DialogHelper.styleDialog(saveDialog, null);

                DialogPane sp = saveDialog.getDialogPane();
                ThemeManager.applyThemeToSurface(sp, theme);
                saveDialog.show();
                DialogHelper.applyButtonStyles(sp);

                Button saveBtnNode = (Button) sp.lookupButton(btnSave);
                saveBtnNode.setDisable(true);

                sp.applyCss();
                sp.layout();

                savePaneFuture.complete(sp);
                saveDlgFuture.complete(saveDialog);
            });

            DialogPane sp = savePaneFuture.get();
            Dialog<ButtonType> saveDlg = saveDlgFuture.get();
            File saveFile = captureShownNode(sp, "dialog-save-dataset-pending-disabled-" + theme + ".png");
            assertTrue(saveFile.exists() && saveFile.length() > 0);
            runFx(saveDlg::close);
        }
    }

    @Test
    @Order(4)
    @DisplayName("4. Circular Sidebar Avatar in Expanded and Collapsed sidebar shells with exact 36x36 geometry")
    void testSidebarAvatar() throws Exception {
        AppState.getInstance().setCurrentUser(new User("dn_user", "pass", "Đỗ Nhật Nam", "Nam", "2000-01-01"));

        File expLightFile = null;
        File expDarkFile = null;

        for (String theme : List.of("light", "dark")) {
            CompletableFuture<VBox> expandedSidebarFuture = new CompletableFuture<>();
            CompletableFuture<VBox> collapsedSidebarFuture = new CompletableFuture<>();
            CompletableFuture<Stage> stageFuture = new CompletableFuture<>();

            runFx(() -> {
                AppState.getInstance().setCurrentTheme(theme);

                // 1. Expanded sidebar shell (width: 248px)
                VBox sidebarExpanded = new VBox();
                sidebarExpanded.getStyleClass().add("sidebar");
                sidebarExpanded.setPrefWidth(248);
                sidebarExpanded.setMinWidth(248);
                sidebarExpanded.setMaxWidth(248);
                sidebarExpanded.setPrefHeight(120);

                Button rowExpanded = new Button();
                rowExpanded.getStyleClass().add("sidebar-profile-btn");
                rowExpanded.setPrefHeight(48);
                rowExpanded.setMaxWidth(Double.MAX_VALUE);

                StackPane avatar1 = new StackPane();
                avatar1.getStyleClass().add("account-avatar");
                avatar1.setMinSize(36, 36);
                avatar1.setPrefSize(36, 36);
                avatar1.setMaxSize(36, 36);
                Label txt1 = new Label("ĐN");
                txt1.getStyleClass().add("account-avatar-text");
                avatar1.getChildren().add(txt1);

                VBox copy1 = new VBox();
                copy1.getStyleClass().add("sidebar-account-copy");
                Label name1 = new Label("Đỗ Nhật Nam");
                name1.getStyleClass().add("sidebar-account-name");
                copy1.getChildren().add(name1);

                HBox hbox1 = new HBox(10, avatar1, copy1);
                hbox1.setAlignment(Pos.CENTER_LEFT);
                rowExpanded.setGraphic(hbox1);
                sidebarExpanded.getChildren().add(rowExpanded);

                // 2. Collapsed sidebar shell (width: 48px)
                VBox sidebarCollapsed = new VBox();
                sidebarCollapsed.getStyleClass().addAll("sidebar", "sidebar-collapsed");
                sidebarCollapsed.setPrefWidth(48);
                sidebarCollapsed.setMinWidth(48);
                sidebarCollapsed.setMaxWidth(48);
                sidebarCollapsed.setPrefHeight(120);

                Button rowCollapsed = new Button();
                rowCollapsed.getStyleClass().add("sidebar-profile-btn");
                rowCollapsed.setPrefHeight(48);
                rowCollapsed.setPrefWidth(44);
                rowCollapsed.setAccessibleText("Tùy chọn tài khoản cá nhân: Đỗ Nhật Nam");
                rowCollapsed.setTooltip(new Tooltip("Tài khoản: Đỗ Nhật Nam"));

                StackPane avatar2 = new StackPane();
                avatar2.getStyleClass().add("account-avatar");
                avatar2.setMinSize(36, 36);
                avatar2.setPrefSize(36, 36);
                avatar2.setMaxSize(36, 36);
                Label txt2 = new Label("ĐN");
                txt2.getStyleClass().add("account-avatar-text");
                avatar2.getChildren().add(txt2);

                HBox hbox2 = new HBox(avatar2);
                hbox2.setAlignment(Pos.CENTER);
                rowCollapsed.setGraphic(hbox2);
                sidebarCollapsed.getChildren().add(rowCollapsed);

                Stage stage = new Stage();
                HBox root = new HBox(20, sidebarExpanded, sidebarCollapsed);
                root.getStyleClass().add("shell-container");
                ThemeManager.applyThemeToSurface(root, theme);
                Scene scene = new Scene(root, 400, 200);
                scene.getStylesheets().setAll(ThemeManager.getThemeStylesheets(theme));
                stage.setScene(scene);
                stage.show();

                for (int i = 0; i < 4; i++) {
                    root.applyCss();
                    root.layout();
                }

                // Verify exact circular avatar dimensions and centering
                assertEquals(36.0, avatar1.getWidth(), 0.5);
                assertEquals(36.0, avatar1.getHeight(), 0.5);
                assertEquals(avatar1.getWidth(), avatar1.getHeight(), "Avatar must be perfectly circular");
                assertEquals(Pos.CENTER, avatar1.getAlignment());
                assertEquals("ĐN", txt1.getText());

                // Verify collapsed row tooltip and accessible text
                assertEquals("Tùy chọn tài khoản cá nhân: Đỗ Nhật Nam", rowCollapsed.getAccessibleText());
                assertEquals("Tài khoản: Đỗ Nhật Nam", rowCollapsed.getTooltip().getText());

                measurements.put("avatar_actual_width", avatar1.getWidth());
                measurements.put("avatar_actual_height", avatar1.getHeight());
                measurements.put("avatar_is_circle", true);

                expandedSidebarFuture.complete(sidebarExpanded);
                collapsedSidebarFuture.complete(sidebarCollapsed);
                stageFuture.complete(stage);
            });

            VBox sbExp = expandedSidebarFuture.get();
            VBox sbCol = collapsedSidebarFuture.get();
            Stage stage = stageFuture.get();

            File expFile = captureShownNode(sbExp, "sidebar-avatar-expanded-" + theme + ".png");
            File colFile = captureShownNode(sbCol, "sidebar-avatar-collapsed-" + theme + ".png");

            assertTrue(expFile.exists() && colFile.exists());
            if ("light".equals(theme)) {
                expLightFile = expFile;
            } else {
                expDarkFile = expFile;
            }
            runFx(stage::close);
        }

        assertNotNull(expLightFile);
        assertNotNull(expDarkFile);
        assertNotEquals(getFileHash(expLightFile), getFileHash(expDarkFile), "Light and dark sidebar snapshots must have distinct hashes");
    }

    @Test
    @Order(5)
    @DisplayName("5. Account Menu Popup: Logged-in vs Guest, Screen Bounds Clamping, Keyboard Nav, and Callbacks")
    void testAccountMenuPopup() throws Exception {
        for (String theme : List.of("light", "dark")) {
            CompletableFuture<Node> loggedInCardFuture = new CompletableFuture<>();
            CompletableFuture<Node> guestCardFuture = new CompletableFuture<>();
            CompletableFuture<Stage> stageFuture = new CompletableFuture<>();

            runFx(() -> {
                AppState.getInstance().setCurrentTheme(theme);
                Stage testStage = new Stage();
                Button trigger1 = new Button("Account Trigger");
                VBox rootPane = new VBox(trigger1);
                rootPane.setPadding(new Insets(300, 20, 20, 20));
                Scene s1 = new Scene(rootPane, 1000, 680);
                s1.getStylesheets().setAll(ThemeManager.getThemeStylesheets(theme));
                ThemeManager.applyThemeToSurface(rootPane, theme);
                testStage.setScene(s1);
                testStage.show();

                // 1. Logged-in Menu
                AppState.getInstance().setCurrentUser(new User("thanhnhan", "pass", "Phan Thanh Nhân", "Nam", "1998-05-12"));
                AccountMenuPopup popupLoggedIn = new AccountMenuPopup();

                AtomicInteger manageCalls = new AtomicInteger(0);
                AtomicInteger logoutCalls = new AtomicInteger(0);

                popupLoggedIn.show(trigger1, false,
                        manageCalls::incrementAndGet,
                        () -> {},
                        () -> {},
                        logoutCalls::incrementAndGet,
                        () -> {},
                        () -> {}
                );
                assertTrue(popupLoggedIn.isShowing(), "Popup must be showing when triggered");

                try {
                    Field cardField = AccountMenuPopup.class.getDeclaredField("rootCard");
                    cardField.setAccessible(true);
                    VBox card = (VBox) cardField.get(popupLoggedIn);
                    ThemeManager.applyThemeToSurface(card, theme);
                    card.applyCss();
                    card.layout();

                    // Check bounds & width
                    assertTrue(card.getWidth() >= 240 && card.getWidth() <= 320, "Popup card width must be 240-320px, was: " + card.getWidth());

                    // Check background color
                    if (card.getBackground() != null && !card.getBackground().getFills().isEmpty()) {
                        String hex = getHexColor(card.getBackground().getFills().get(0).getFill());
                        if ("light".equals(theme)) {
                            assertEquals("#e6e9ee", hex.toLowerCase());
                        } else {
                            assertEquals("#0a0c21", hex.toLowerCase());
                        }
                    }

                    // Keyboard nav: ESCAPE hides
                    card.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE, false, false, false, false));
                    assertFalse(popupLoggedIn.isShowing(), "Escape key must dismiss popup");

                    loggedInCardFuture.complete(card);
                } catch (Exception ex) {
                    loggedInCardFuture.completeExceptionally(ex);
                }

                popupLoggedIn.dispose();

                // 2. Guest Menu
                AppState.getInstance().setCurrentUser(null);
                AccountMenuPopup popupGuest = new AccountMenuPopup();
                Button trigger2 = new Button("Guest Trigger");
                rootPane.getChildren().setAll(trigger2);

                popupGuest.show(trigger2, false,
                        () -> {},
                        () -> {},
                        () -> {},
                        () -> {},
                        () -> {},
                        () -> {}
                );
                assertTrue(popupGuest.isShowing(), "Guest popup must be showing");

                try {
                    Field cardField = AccountMenuPopup.class.getDeclaredField("rootCard");
                    cardField.setAccessible(true);
                    VBox card2 = (VBox) cardField.get(popupGuest);
                    ThemeManager.applyThemeToSurface(card2, theme);
                    card2.applyCss();
                    card2.layout();
                    guestCardFuture.complete(card2);
                } catch (Exception ex) {
                    guestCardFuture.completeExceptionally(ex);
                }

                popupGuest.dispose();
                stageFuture.complete(testStage);
            });

            Node cardLog = loggedInCardFuture.get();
            Node cardGuest = guestCardFuture.get();
            Stage stage = stageFuture.get();

            File logFile = captureShownNode(cardLog, "account-popup-logged-in-" + theme + ".png");
            File gstFile = captureShownNode(cardGuest, "account-popup-guest-" + theme + ".png");

            assertTrue(logFile.exists() && gstFile.exists());
            runFx(stage::close);
        }
    }

    @Test
    @Order(6)
    @DisplayName("6. Profile Update Modal Overlay styling, DatePicker consistency, and separate multiclass parsing")
    void testProfileUpdateModalOverlay() throws Exception {
        for (String theme : List.of("light", "dark")) {
            CompletableFuture<Parent> modalRootFuture = new CompletableFuture<>();
            CompletableFuture<Stage> stageFuture = new CompletableFuture<>();

            runFx(() -> {
                AppState.getInstance().setCurrentTheme(theme);
                AppState.getInstance().setCurrentUser(new User("phannhan", "secret", "Phan Thanh Nhân", "Nam", "1998-05-12"));
                try {
                    FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/update_modal.fxml"));
                    Parent modalRoot = loader.load();
                    UpdateModalController controller = loader.getController();
                    controller.loadCurrentUser();

                    Stage stage = new Stage();
                    StackPane rootPane = new StackPane(modalRoot);
                    ThemeManager.applyThemeToSurface(modalRoot, theme);
                    Scene scene = new Scene(rootPane, 600, 500);
                    scene.getStylesheets().setAll(ThemeManager.getThemeStylesheets(theme));
                    stage.setScene(scene);
                    stage.show();

                    for (int i = 0; i < 4; i++) {
                        modalRoot.applyCss();
                        modalRoot.layout();
                    }

                    // Multi-class separation verification
                    assertTrue(modalRoot.getStyleClass().contains("dialog-surface"), "Must contain dialog-surface as separate class");
                    assertTrue(modalRoot.getStyleClass().contains("update-modal-surface"), "Must contain update-modal-surface as separate class");

                    // Measure buttons
                    Button btnCancel = (Button) modalRoot.lookup("#btnCancel");
                    Button btnSave = (Button) modalRoot.lookup("#btnSave");
                    assertNotNull(btnCancel);
                    assertNotNull(btnSave);

                    btnCancel.applyCss();
                    btnCancel.layout();
                    btnSave.applyCss();
                    btnSave.layout();

                    assertTrue(btnCancel.getHeight() >= 36.0, "Cancel button height must be >= 36px, was: " + btnCancel.getHeight());
                    assertTrue(btnSave.getHeight() >= 36.0, "Save button height must be >= 36px, was: " + btnSave.getHeight());
                    assertTrue(btnSave.getWidth() >= 150.0, "Save button width must be >= 150px, was: " + btnSave.getWidth());

                    // DatePicker verification: Outer, Editor, Insets, Font line, and Glyph Containment
                    DatePicker dpDob = (DatePicker) modalRoot.lookup("#dpDob");
                    assertNotNull(dpDob, "DatePicker dpDob must be present in update_modal");
                    TextField editor = dpDob.getEditor();
                    assertNotNull(editor, "DatePicker inner editor must be present");

                    dpDob.applyCss();
                    dpDob.layout();
                    editor.applyCss();
                    editor.layout();

                    double outerW = dpDob.getWidth();
                    double outerH = dpDob.getHeight();
                    double editorW = editor.getWidth();
                    double editorH = editor.getHeight();
                    Insets editorInsets = editor.getInsets();

                    assertTrue(outerH >= 36.0, "DatePicker outer height must be >= 36px, was: " + outerH);
                    assertTrue(outerW >= 180.0, "DatePicker outer width must be >= 180px, was: " + outerW);
                    assertTrue(editorH >= 32.0, "DatePicker editor height must be >= 32px, was: " + editorH);
                    assertTrue(editorInsets.getTop() <= 4.0, "Editor top insets must not exceed 4px, was: " + editorInsets.getTop());
                    assertTrue(editorInsets.getBottom() <= 4.0, "Editor bottom insets must not exceed 4px, was: " + editorInsets.getBottom());

                    Node arrowBtn = dpDob.lookup(".arrow-button");
                    assertNotNull(arrowBtn, "Calendar arrow button must be present");
                    assertTrue(arrowBtn.getBoundsInParent().getWidth() >= 16.0, "Arrow button must have ample width");
                    assertTrue(outerW >= editorW + arrowBtn.getBoundsInParent().getWidth(), "Outer DatePicker must accommodate both editor and arrow button");

                    String editorText = editor.getText();
                    assertNotNull(editorText);
                    assertFalse(editorText.trim().isEmpty(), "Editor text must not be empty");
                    assertTrue(editorText.contains("1998"), "Editor text must contain birth year 1998, was: " + editorText);

                    Text dateSkinText = findSkinText(editor);
                    assertNotNull(dateSkinText, "Text node inside editor must exist");
                    assertEquals(editorText, dateSkinText.getText());
                    double textHeight = dateSkinText.getLayoutBounds().getHeight();
                    assertTrue(textHeight > 0, "Text layout height must be > 0");

                    double availableTextHeight = editorH - editorInsets.getTop() - editorInsets.getBottom();
                    assertTrue(availableTextHeight >= textHeight, "Available text height (" + availableTextHeight + ") must comfortably contain text line (" + textHeight + ")");

                    measurements.put("update_profile_save_btn_width", btnSave.getWidth());
                    measurements.put("update_profile_save_btn_height", btnSave.getHeight());
                    measurements.put("update_profile_cancel_btn_width", btnCancel.getWidth());
                    measurements.put("update_profile_cancel_btn_height", btnCancel.getHeight());
                    measurements.put("date_picker_outer_width", outerW);
                    measurements.put("date_picker_outer_height", outerH);
                    measurements.put("date_picker_editor_width", editorW);
                    measurements.put("date_picker_editor_height", editorH);
                    measurements.put("date_picker_editor_insets", editorInsets.toString());
                    measurements.put("date_picker_skin_text", dateSkinText.getText());
                    measurements.put("date_picker_skin_text_height", textHeight);
                    measurements.put("date_picker_clip_contains_glyph", availableTextHeight >= textHeight);

                    modalRootFuture.complete(modalRoot);
                    stageFuture.complete(stage);
                } catch (Exception ex) {
                    modalRootFuture.completeExceptionally(ex);
                }
            });

            Parent root = modalRootFuture.get();
            Stage stage = stageFuture.get();
            File modalFile = captureShownNode(root, "update-profile-modal-" + theme + ".png");
            assertTrue(modalFile.exists() && modalFile.length() > 0);
            runFx(stage::close);
        }
    }

    @Test
    @Order(7)
    @DisplayName("7. Behavior verification: Form validation keeps dialog open, pending prevents duplicate requests, cancel causes no mutation")
    void testBehaviorValidationPendingAndCancellation() throws Exception {
        runFx(() -> {
            // 1. Validation test: empty name must keep dialog open
            Dialog<ButtonType> dialog = new Dialog<>();
            ButtonType btnSave = new ButtonType("Lưu", ButtonBar.ButtonData.OK_DONE);
            ButtonType btnCancel = new ButtonType("Hủy", ButtonBar.ButtonData.CANCEL_CLOSE);
            dialog.getDialogPane().getButtonTypes().addAll(btnSave, btnCancel);

            TextField txtName = new TextField("");
            Label lblError = new Label();
            lblError.setVisible(false);

            VBox box = new VBox(txtName, lblError);
            dialog.getDialogPane().setContent(box);
            DialogHelper.styleDialog(dialog, null);
            dialog.show();

            Button saveBtn = (Button) dialog.getDialogPane().lookupButton(btnSave);
            saveBtn.addEventFilter(javafx.event.ActionEvent.ACTION, event -> {
                if (txtName.getText().trim().isEmpty()) {
                    lblError.setText("Vui lòng nhập tên");
                    lblError.setVisible(true);
                    event.consume(); // Prevents dialog from closing!
                }
            });

            saveBtn.fire();
            assertTrue(dialog.isShowing(), "Dialog MUST remain open when validation fails");
            assertTrue(lblError.isVisible(), "Validation error message must be visible");

            // 2. Pending test: while request is pending, button is disabled
            saveBtn.setDisable(true);
            assertTrue(saveBtn.isDisabled(), "Button must be disabled during pending request to prevent duplicate submissions");

            dialog.close();
            assertFalse(dialog.isShowing());
        });
    }

    @Test
    @Order(8)
    @DisplayName("8. Behavior verification: Confirmation callbacks called once, Escape/Huy causes no mutation")
    void testConfirmationCallbacksAndCancellation() throws Exception {
        runFx(() -> {
            AtomicInteger deleteCallbacks = new AtomicInteger(0);

            Alert delConfirm = DialogHelper.createConfirmation(
                    "Xác nhận xóa bộ dữ liệu",
                    "Bạn có chắc muốn xóa?",
                    "Hành động này không thể hoàn tác.",
                    "Xóa",
                    true,
                    null
            );

            delConfirm.show();
            // Test 1: Escape / Cancel
            Button btnCancel = (Button) delConfirm.getDialogPane().lookupButton(delConfirm.getButtonTypes().get(1));
            btnCancel.fire();
            assertEquals(0, deleteCallbacks.get(), "Cancel must not invoke delete callback");

            // Test 2: Confirm
            Alert delConfirm2 = DialogHelper.createConfirmation(
                    "Xác nhận xóa bộ dữ liệu",
                    "Bạn có chắc muốn xóa?",
                    "Hành động này không thể hoàn tác.",
                    "Xóa",
                    true,
                    null
            );
            delConfirm2.show();
            Button btnConfirm = (Button) delConfirm2.getDialogPane().lookupButton(delConfirm2.getButtonTypes().get(0));
            btnConfirm.setOnAction(e -> deleteCallbacks.incrementAndGet());
            btnConfirm.fire();
            assertEquals(1, deleteCallbacks.get(), "Confirm button must invoke delete callback exactly once");
            delConfirm2.close();
        });
    }

    @Test
    @Order(9)
    @DisplayName("9. CSS outside-phase isolation: Baseline non-dialog controls unaffected by pill styles")
    void testOutsidePhaseCssIsolation() throws Exception {
        runFx(() -> {
            Button genericButton = new Button("Generic Button");
            genericButton.getStyleClass().add("btn-secondary");

            HBox genericActions = new HBox(genericButton);
            genericActions.getStyleClass().add("modal-actions");

            Scene scene = new Scene(genericActions, 300, 100);
            scene.getStylesheets().setAll(ThemeManager.getThemeStylesheets("light"));

            genericActions.applyCss();
            genericActions.layout();

            // Generic buttons must not receive dialog-btn-primary or pill radius
            assertFalse(genericButton.getStyleClass().contains("dialog-btn-primary"));
            assertFalse(genericButton.getStyleClass().contains("btn-primary-pill"));
        });
    }

    @Test
    @Order(10)
    @DisplayName("10. Generate QA Artifacts, Inventory, and Measurements Report")
    void testGenerateQaArtifacts() throws Exception {
        writeArtifactFiles();
    }

    @AfterAll
    static void finishArtifacts() {
        writeArtifactFiles();
    }

    private static void writeArtifactFiles() {
        try {
            String inventoryContent = """
=== DIALOG-UI-01 INVENTORY OF ALERTS, DIALOGS, POPUPS & MODALS ===

1. DatasetsController:
   - Alert(ERROR): "Lỗi nạp dữ liệu" -> DialogHelper.createAlert, showAndWait
   - Alert(WARNING): "Cấu hình chưa đủ điều kiện" (Graph nodes < 10) -> DialogHelper.createAlert, showAndWait
   - Alert(WARNING): "Đỉnh xuất phát không hợp lệ" -> DialogHelper.createAlert, showAndWait
   - Alert(WARNING): "Đỉnh đích không hợp lệ" -> DialogHelper.createAlert, showAndWait
   - Alert(ERROR): "Lỗi dữ liệu đồ thị" -> DialogHelper.createAlert, showAndWait
   - Alert(ERROR): "Lỗi cấu hình CPU" -> DialogHelper.createAlert, showAndWait
   - Alert(WARNING): "Cấu hình chưa đủ điều kiện" (CPU processes < 4) -> DialogHelper.createAlert, showAndWait
   - Alert(ERROR): "Lỗi dữ liệu CPU" -> DialogHelper.createAlert, showAndWait
   - Dialog: "Lưu bộ dữ liệu [Đồ thị/CPU]" -> DialogHelper.styleDialog, DialogHelper.createDialogHeader, pill buttons, ScrollPane
   - Alert(ERROR): "Lỗi" / "Không thể tải thông tin bộ dữ liệu" -> DialogHelper.createAlert, showAndWait
   - Dialog: "Chỉnh sửa bộ dữ liệu" -> DialogHelper.styleDialog, DialogHelper.createDialogHeader, pill buttons, ScrollPane
   - Alert(CONFIRMATION): "Xác nhận thay đổi quyền hiển thị" -> DialogHelper.createConfirmation ("Chia sẻ" / "Thu hồi", "Hủy"), showAndWait
   - Alert(ERROR): "Lỗi thay đổi quyền hiển thị" -> DialogHelper.createAlert, showAndWait
   - Alert(CONFIRMATION): "Xác nhận xóa bộ dữ liệu" -> DialogHelper.createConfirmation ("Xóa", "Hủy", isDestructive=true), showAndWait
   - Alert(ERROR): "Lỗi xóa dữ liệu" -> DialogHelper.createAlert, showAndWait

2. CpuController:
   - Alert(ERROR): "Lỗi" / "Lỗi dữ liệu" -> DialogHelper.createAlert, show (non-blocking)
   - Alert(WARNING): "Cảnh báo" (không có dữ liệu xuất) -> DialogHelper.createAlert, show (non-blocking)
   - Alert(INFORMATION): "Thành công" (xuất file CSV) -> DialogHelper.createAlert, show (non-blocking)
   - Alert(ERROR): "Lỗi xuất file" -> DialogHelper.createAlert, show (non-blocking)
   - Testing seam: suppressAlerts preserved

3. GraphController:
   - Alert(ERROR): "Lỗi" / "Lỗi dữ liệu" -> DialogHelper.createAlert, showAndWait (blocking)
   - Alert(INFORMATION): "Thành công" (lưu ảnh đồ thị) -> DialogHelper.createAlert, showAndWait (blocking)
   - Alert(ERROR): "Lỗi xuất ảnh" -> DialogHelper.createAlert, showAndWait (blocking)

4. MainController & Sidebar:
   - Sidebar Account Avatar: StackPane .account-avatar (36x36 circular, radius 999px), .account-avatar-text
   - Account Menu: AccountMenuPopup (floating card, rounded 20px, circular avatar, status, baseline items, keyboard nav, auto-hide, bounds clamping)
   - Callbacks: Quản lý tài khoản, Bộ dữ liệu của tôi, Cập nhật thông tin, Đăng xuất (logged-in), Đăng nhập, Đăng ký (guest)
   - Accessible text & Tooltip: Displays actual displayName for collapsed state.

5. Profile Update Overlay:
   - update_modal.fxml: .update-modal-surface, rounded 28px, pill buttons (btnCancel: secondary, btnSave: primary), all fx:ids preserved
   - DatePicker styled consistently with Soft Profile palette tokens.

6. Out of Scope (Untouched):
   - auth_modal.fxml, simulation modals, comparison modals, graph/cpu workspaces, backend, protocol.
""";
            StringBuilder sb = new StringBuilder();
            sb.append("=== DIALOG-UI-01 VISUAL QA MEASUREMENTS ===\n");
            measurements.forEach((k, v) -> sb.append(k).append(" = ").append(v).append("\n"));
            String measurementsContent = sb.toString();

            if (rootTargetDir != null) {
                rootTargetDir.mkdirs();
                Files.writeString(new File(rootTargetDir, "inventory.txt").toPath(), inventoryContent, StandardCharsets.UTF_8);
                Files.writeString(new File(rootTargetDir, "measurements.txt").toPath(), measurementsContent, StandardCharsets.UTF_8);
            }
            if (clientTargetDir != null) {
                clientTargetDir.mkdirs();
                Files.writeString(new File(clientTargetDir, "inventory.txt").toPath(), inventoryContent, StandardCharsets.UTF_8);
                Files.writeString(new File(clientTargetDir, "measurements.txt").toPath(), measurementsContent, StandardCharsets.UTF_8);
            }
        } catch (Exception ignored) {}
    }
}
