package com.algorithmstudio.controller;

import com.algorithmstudio.component.AccountUsageChart;
import com.algorithmstudio.model.User;
import com.algorithmstudio.protocol.dto.usage.AccountUsageStatsResponseDto;
import com.algorithmstudio.service.remote.ClientSessionCoordinator;
import com.algorithmstudio.service.remote.RemoteAccountUsageClient;
import com.algorithmstudio.util.AppState;
import com.algorithmstudio.util.IconHelper;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.geometry.HPos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.net.URL;
import java.util.ResourceBundle;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

public class AccountController implements Initializable {

    // Header & State Badge
    @FXML private HBox badgeAccountState;
    @FXML private Label lblAccountBadge;

    // Profile Identity
    @FXML private GridPane accountIdentity;
    @FXML private HBox identityActionsBox;
    @FXML private Label accountLargeAvatar;
    @FXML private Label accountDisplayName;
    @FXML private Label accountDisplayHandle;
    @FXML private Button btnChangePassword;
    @FXML private Button btnEditProfile;

    // Profile Details
    @FXML private Label accountUsernameValue;
    @FXML private Label accountFullNameValue;
    @FXML private Label accountGenderValue;
    @FXML private Label accountDobValue;

    // Session & Security
    @FXML private Label accountSessionType;
    @FXML private Label accountSessionState;
    @FXML private Button btnLogout;
    @FXML private Button btnLinkEmail;

    // Responsive Containers
    @FXML private VBox accountWorkspace;
    @FXML private VBox accountContainer;
    @FXML private HBox accountColumns;
    @FXML private VBox profileColumn;
    @FXML private VBox securityColumn;

    // Callout / Note
    @FXML private HBox accountNoteBox;

    // Usage Statistics (ACCOUNT-USAGE-01)
    @FXML private HBox usageTotalBadge;
    @FXML private Label lblUsageTotal;
    @FXML private VBox usageCard;
    @FXML private VBox usageLoadingBox;
    @FXML private ProgressIndicator usageLoadingSpinner;
    @FXML private VBox usageErrorBox;
    @FXML private Label lblUsageError;
    @FXML private Button btnRetryUsage;
    @FXML private VBox usageGuestBox;
    @FXML private VBox usageContentBox;
    @FXML private StackPane chartContainer;
    @FXML private HBox usageNoteBox;

    private final AccountUsageChart usageChart = new AccountUsageChart();
    private final AtomicLong fetchGeneration = new AtomicLong(0);
    private RemoteAccountUsageClient usageClient = RemoteAccountUsageClient.getInstance();
    private boolean isNavigatedActive = false;
    private boolean disposed = false;
    private Boolean wideComposition;
    private Boolean stackedIdentity;
    private final Consumer<User> userStateListener = this::syncUserData;
    private final Consumer<ClientSessionCoordinator.SessionState> sessionListener = this::onSessionStateChanged;

    private MainController mainController;

    public void setMainController(MainController mainController) {
        this.mainController = mainController;
    }

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        // 1. Setup Icons for active controls
        if (badgeAccountState != null && badgeAccountState.getChildren().size() <= 1) {
            badgeAccountState.getChildren().add(0, IconHelper.createIcon("check-circle-2", 12, "icon-success"));
        }

        if (btnChangePassword != null) {
            btnChangePassword.setGraphic(IconHelper.createIcon("key", 14, "icon-mint"));
            btnChangePassword.setOnAction(e -> {
                if (mainController != null) {
                    mainController.openPasswordModal(btnChangePassword);
                }
            });
        }

        if (btnEditProfile != null) {
            btnEditProfile.setGraphic(IconHelper.createIcon("pencil", 14, "icon-mint"));
            btnEditProfile.setText("");
            btnEditProfile.setOnAction(e -> {
                if (mainController != null) {
                    mainController.openUpdateModal();
                }
            });
        }

        if (btnLinkEmail != null) {
            btnLinkEmail.setOnAction(event -> {
                if (mainController != null) mainController.openEmailLinkModal(btnLinkEmail);
            });
        }

        if (btnLogout != null) {
            btnLogout.setGraphic(IconHelper.createIcon("log-out", 14, "icon-white"));
            btnLogout.setOnAction(e -> {
                com.algorithmstudio.App.logout();
            });
        }

        if (accountNoteBox != null && accountNoteBox.getChildren().size() <= 1) {
            accountNoteBox.getChildren().add(0, IconHelper.createIcon("info", 16, "icon-info"));
        }

        // 2. Setup Usage Chart & Retry Handler (ACCOUNT-USAGE-01)
        if (chartContainer != null) {
            chartContainer.getChildren().setAll(usageChart);
        }

        if (btnRetryUsage != null) {
            btnRetryUsage.setOnAction(e -> fetchUsageStatsAsync());
        }

        // 3. Setup responsive composition (2-column on desktop >= 920px, stacked on < 920px)
        if (accountContainer != null) {
            accountContainer.widthProperty().addListener((obs, oldVal, newVal) -> {
                if (newVal != null) {
                    updateResponsiveComposition(newVal.doubleValue());
                }
            });
        }

        if (accountIdentity != null) {
            accountIdentity.widthProperty().addListener((obs, oldVal, newVal) -> {
                if (newVal != null) {
                    updateIdentityLayout(newVal.doubleValue());
                }
            });
        }

        // 4. Sync with AppState active user & coordinator session state
        ClientSessionCoordinator.getInstance().addSessionStateListener(sessionListener);
        AppState.getInstance().addUserListener(userStateListener);
        syncUserData(AppState.getInstance().getCurrentUser());
    }

    private void onSessionStateChanged(ClientSessionCoordinator.SessionState state) {
        if (state == ClientSessionCoordinator.SessionState.DISCONNECTED) {
            fetchGeneration.incrementAndGet();
            if (isNavigatedActive) {
                User current = AppState.getInstance().getCurrentUser();
                if (current == null || AppState.getInstance().isTrial()) {
                    showGuestState();
                } else {
                    showErrorState("Mất kết nối máy chủ. Vui lòng kết nối lại để xem thống kê.");
                }
            }
        } else if (state == ClientSessionCoordinator.SessionState.AUTHENTICATED) {
            if (isNavigatedActive) {
                fetchUsageStatsAsync();
            }
        }
    }

    public void updateIdentityLayout(double width) {
        if (accountIdentity == null || identityActionsBox == null) return;
        boolean stacked = width < 540.0;
        if (stackedIdentity != null && stackedIdentity == stacked) return;
        stackedIdentity = stacked;
        if (stacked) {
            GridPane.setRowIndex(identityActionsBox, 1);
            GridPane.setColumnIndex(identityActionsBox, 0);
            GridPane.setColumnSpan(identityActionsBox, 3);
            GridPane.setHalignment(identityActionsBox, HPos.RIGHT);
        } else {
            GridPane.setRowIndex(identityActionsBox, 0);
            GridPane.setColumnIndex(identityActionsBox, 2);
            GridPane.setColumnSpan(identityActionsBox, 1);
            GridPane.setHalignment(identityActionsBox, HPos.RIGHT);
        }
        requestAccountLayout();
    }

    private void updateResponsiveComposition(double width) {
        if (accountContainer == null || accountColumns == null || profileColumn == null || securityColumn == null) return;
        boolean wide = width >= 920;
        if (wideComposition != null && wideComposition == wide) return;
        wideComposition = wide;
        if (wide) {
            // 2-column composition
            if (!accountColumns.getChildren().contains(profileColumn)) {
                accountColumns.getChildren().setAll(profileColumn, securityColumn);
            }
            if (!accountContainer.getChildren().contains(accountColumns)) {
                accountContainer.getChildren().remove(profileColumn);
                accountContainer.getChildren().remove(securityColumn);
                accountContainer.getChildren().add(accountColumns);
            }
            HBox.setHgrow(profileColumn, javafx.scene.layout.Priority.ALWAYS);
            profileColumn.setMaxWidth(Double.MAX_VALUE);
            securityColumn.setPrefWidth(460);
            securityColumn.setMinWidth(400);
            securityColumn.setMaxWidth(480);
        } else {
            // Stacked vertically on compact
            if (accountContainer.getChildren().contains(accountColumns)) {
                accountContainer.getChildren().remove(accountColumns);
                accountContainer.getChildren().addAll(profileColumn, securityColumn);
            }
            profileColumn.setMaxWidth(Double.MAX_VALUE);
            securityColumn.setPrefWidth(Double.MAX_VALUE);
            securityColumn.setMinWidth(0);
            securityColumn.setMaxWidth(Double.MAX_VALUE);
        }
        requestAccountLayout();
    }

    private void requestAccountLayout() {
        // Row/column changes during layout need a fresh height calculation on the next pulse.
        Platform.runLater(() -> {
            if (!disposed && accountWorkspace != null) accountWorkspace.requestLayout();
        });
    }

    public void syncUserData(User user) {
        if (user != null) {
            if (lblAccountBadge != null) lblAccountBadge.setText("Đang hoạt động");
            if (badgeAccountState != null) {
                badgeAccountState.getStyleClass().removeAll("warning", "danger", "neutral");
                if (!badgeAccountState.getStyleClass().contains("success")) {
                    badgeAccountState.getStyleClass().add("success");
                }
            }

            if (accountLargeAvatar != null) accountLargeAvatar.setText(user.getInitials());
            if (accountDisplayName != null) {
                String name = user.getFullName() != null && !user.getFullName().isBlank() ? user.getFullName() : user.getUsername();
                accountDisplayName.setText(name);
            }
            if (accountDisplayHandle != null) accountDisplayHandle.setText("@" + user.getUsername());

            if (accountUsernameValue != null) accountUsernameValue.setText(user.getUsername());
            if (accountFullNameValue != null) {
                accountFullNameValue.setText(user.getFullName() != null && !user.getFullName().isBlank() ? user.getFullName() : "Chưa cập nhật");
            }
            if (accountGenderValue != null) {
                accountGenderValue.setText(user.getGender() != null && !user.getGender().isBlank() ? user.getGender() : "Chưa cập nhật");
            }
            if (accountDobValue != null) {
                accountDobValue.setText(user.getFormattedDob() != null && !user.getFormattedDob().isBlank() ? user.getFormattedDob() : "Chưa cập nhật");
            }

            if (accountSessionType != null) accountSessionType.setText("Kết nối TCP mã hóa (RSA-3072 + AES-GCM)");
            if (accountSessionState != null) {
                var coord = com.algorithmstudio.service.remote.ClientSessionCoordinator.getInstance();
                accountSessionState.setText(coord.isAuthenticated() ? "Đã xác thực máy chủ" : "Chưa xác thực");
            }
        } else {
            if (lblAccountBadge != null) lblAccountBadge.setText("Khách (Guest)");
            if (badgeAccountState != null) {
                badgeAccountState.getStyleClass().removeAll("success", "danger");
                if (!badgeAccountState.getStyleClass().contains("neutral")) {
                    badgeAccountState.getStyleClass().add("neutral");
                }
            }

            if (accountLargeAvatar != null) accountLargeAvatar.setText("?");
            if (accountDisplayName != null) accountDisplayName.setText("Chưa đăng nhập");
            if (accountDisplayHandle != null) accountDisplayHandle.setText("@guest");

            if (accountUsernameValue != null) accountUsernameValue.setText("Chưa đăng nhập");
            if (accountFullNameValue != null) accountFullNameValue.setText("Chưa cập nhật");
            if (accountGenderValue != null) accountGenderValue.setText("Chưa cập nhật");
            if (accountDobValue != null) accountDobValue.setText("Chưa cập nhật");

            if (accountSessionType != null) accountSessionType.setText("Không có phiên");
            if (accountSessionState != null) accountSessionState.setText("Chưa xác thực");
        }

        boolean isAuthUser = user != null && !AppState.getInstance().isTrial();
        if (btnLinkEmail != null) btnLinkEmail.setDisable(!isAuthUser);
        if (btnChangePassword != null) {
            btnChangePassword.setDisable(!isAuthUser);
        }
        if (btnEditProfile != null) {
            btnEditProfile.setDisable(!isAuthUser);
        }

        fetchGeneration.incrementAndGet();
        usageChart.clear();
        if (lblUsageTotal != null) {
            lblUsageTotal.setText("0 lượt");
        }
        setBoxVisible(usageTotalBadge, false);

        if (!isAuthUser) {
            showGuestState();
        } else if (isNavigatedActive) {
            fetchUsageStatsAsync();
        }
    }

    public void onNavigatedTo() {
        isNavigatedActive = true;
        if (disposed) return;
        User current = AppState.getInstance().getCurrentUser();
        boolean isAuthUser = current != null && !AppState.getInstance().isTrial()
                && ClientSessionCoordinator.getInstance().isAuthenticated();
        if (isAuthUser) {
            fetchUsageStatsAsync();
        } else {
            showGuestState();
        }
    }

    public void onNavigatedFrom() {
        isNavigatedActive = false;
        fetchGeneration.incrementAndGet();
        // Do NOT cancel transport! Stale generation handles responses.
    }

    public void dispose() {
        disposed = true;
        isNavigatedActive = false;
        fetchGeneration.incrementAndGet();
        AppState.getInstance().removeUserListener(userStateListener);
        ClientSessionCoordinator.getInstance().removeSessionStateListener(sessionListener);
        usageChart.clear();
    }

    public void fetchUsageStatsAsync() {
        if (disposed || !isNavigatedActive) return;
        User current = AppState.getInstance().getCurrentUser();
        boolean isAuthUser = current != null && !AppState.getInstance().isTrial()
                && ClientSessionCoordinator.getInstance().isAuthenticated();
        if (!isAuthUser) {
            showGuestState();
            return;
        }

        long gen = fetchGeneration.incrementAndGet();
        String expectedUsername = current.getUsername();
        long expectedSessionGen = AppState.getInstance().getSessionGeneration();

        showLoadingState();

        CompletableFuture<AccountUsageStatsResponseDto> future;
        try {
            future = usageClient.getWeeklyStatsAsync();
            if (future == null) {
                showErrorState("Không thể tải dữ liệu sử dụng. Vui lòng thử lại sau.");
                return;
            }
        } catch (Throwable t) {
            showErrorState("Không thể tải dữ liệu sử dụng. Vui lòng thử lại sau.");
            return;
        }

        future.whenComplete((stats, ex) -> {
            Platform.runLater(() -> {
                if (disposed || !isNavigatedActive || fetchGeneration.get() != gen) {
                    return; // Discard stale, hidden, or disposed response
                }
                User nowUser = AppState.getInstance().getCurrentUser();
                if (nowUser == null || !java.util.Objects.equals(nowUser.getUsername(), expectedUsername)) {
                    return; // Discard: user switched during flight
                }
                if (AppState.getInstance().getSessionGeneration() != expectedSessionGen) {
                    return; // Discard: session generation changed
                }
                if (ex != null || stats == null) {
                    String msg = "Không thể tải dữ liệu sử dụng. Vui lòng thử lại sau.";
                    showErrorState(msg);
                } else {
                    showContentState(stats);
                }
            });
        });
    }

    private void showLoadingState() {
        setBoxVisible(usageLoadingBox, true);
        setBoxVisible(usageErrorBox, false);
        setBoxVisible(usageGuestBox, false);
        setBoxVisible(usageContentBox, false);
        setBoxVisible(usageTotalBadge, false);
    }

    private void showErrorState(String message) {
        setBoxVisible(usageLoadingBox, false);
        setBoxVisible(usageErrorBox, true);
        setBoxVisible(usageGuestBox, false);
        setBoxVisible(usageContentBox, false);
        setBoxVisible(usageTotalBadge, false);
        if (lblUsageError != null && message != null) {
            lblUsageError.setText(message);
        }
    }

    private void showGuestState() {
        setBoxVisible(usageLoadingBox, false);
        setBoxVisible(usageErrorBox, false);
        setBoxVisible(usageGuestBox, true);
        setBoxVisible(usageContentBox, false);
        setBoxVisible(usageTotalBadge, false);
        usageChart.clear();
    }

    private void showContentState(AccountUsageStatsResponseDto stats) {
        setBoxVisible(usageLoadingBox, false);
        setBoxVisible(usageErrorBox, false);
        setBoxVisible(usageGuestBox, false);
        setBoxVisible(usageContentBox, true);
        usageChart.setData(stats);
        if (lblUsageTotal != null) {
            lblUsageTotal.setText(stats.getTotalCount() + " lượt");
        }
        setBoxVisible(usageTotalBadge, true);
    }

    private void setBoxVisible(Node node, boolean visible) {
        if (node != null) {
            node.setVisible(visible);
            node.setManaged(visible);
        }
    }

    public void setUsageClientForTesting(RemoteAccountUsageClient client) {
        this.usageClient = client;
    }

    public AccountUsageChart getUsageChart() {
        return usageChart;
    }

    public Button getBtnRetryUsage() {
        return btnRetryUsage;
    }

    public VBox getUsageLoadingBox() {
        return usageLoadingBox;
    }

    public VBox getUsageErrorBox() {
        return usageErrorBox;
    }

    public VBox getUsageGuestBox() {
        return usageGuestBox;
    }

    public VBox getUsageContentBox() {
        return usageContentBox;
    }

    public Label getLblUsageTotal() {
        return lblUsageTotal;
    }

    public HBox getUsageTotalBadge() {
        return usageTotalBadge;
    }

    public Label getLblUsageError() {
        return lblUsageError;
    }

    public boolean isNavigatedActive() {
        return isNavigatedActive;
    }

    public boolean isDisposed() {
        return disposed;
    }

    public Button getBtnChangePassword() {
        return btnChangePassword;
    }

    public Button getBtnEditProfile() {
        return btnEditProfile;
    }

    public GridPane getAccountIdentity() {
        return accountIdentity;
    }

    public HBox getIdentityActionsBox() {
        return identityActionsBox;
    }
}
