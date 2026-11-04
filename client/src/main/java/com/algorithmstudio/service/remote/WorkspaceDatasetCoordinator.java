package com.algorithmstudio.service.remote;

import com.algorithmstudio.component.FloatingLabelHelper;
import com.algorithmstudio.protocol.dto.auth.PublicProfileDto;
import com.algorithmstudio.protocol.dto.dataset.DatasetCreateRequestDto;
import com.algorithmstudio.protocol.dto.dataset.DatasetDetailDto;
import com.algorithmstudio.protocol.dto.dataset.DatasetUpdateRequestDto;
import com.algorithmstudio.protocol.error.ErrorCode;
import com.algorithmstudio.protocol.error.ProtocolSyntaxException;
import com.algorithmstudio.util.AppState;
import com.algorithmstudio.util.DialogHelper;
import com.algorithmstudio.util.TrialLockHelper;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.GridPane;
import javafx.stage.Window;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

/**
 * Shared workspace coordinator for dataset provenance retention, asynchronous persistence,
 * optimistic version tracking, idempotent retry handling, and Save-As-Copy affordances (DATASET-PERSIST-01).
 *
 * Each workspace (GraphController / CpuController) maintains its own independent coordinator instance.
 */
public class WorkspaceDatasetCoordinator {

    public enum SaveStatus {
        IDLE,       // No dataset or clean baseline state
        SAVING,     // Async mutation in flight
        SAVED,      // Last snapshot successfully persisted
        FAILED,     // Network or validation failure during save; retryable
        CONFLICT    // Optimistic version conflict (server has higher version)
    }

    private final String workspaceType; // "GRAPH" or "CPU"
    private RemoteDatasetClient datasetClient;

    // Provenance of currently loaded dataset
    private DatasetDetailDto activeDataset;
    private int currentVersion;
    private boolean isOwner;
    private boolean isSystemSeed;

    // Truthful dirty revision tracking
    private boolean dirty = false;
    private final AtomicLong editRevision = new AtomicLong(0);
    private long lastSavedRevision = 0;

    // Save lifecycle & state tracking
    private SaveStatus status = SaveStatus.IDLE;
    private String statusMessage = "";
    private String lastErrorMessage = "";

    // Retained failed mutation request for exact idempotent retry
    private DatasetUpdateRequestDto activeSaveRequest;
    private long activeSaveRevision = 0;
    private DatasetCreateRequestDto activeCopyRequest;
    private long activeCopyRevision;

    // Queued snapshot for concurrent/rapid saves
    private static class QueuedSnapshot {
        final String canonical;
        final Map<String, Object> config;
        final long revision;

        QueuedSnapshot(String canonical, Map<String, Object> config, long revision) {
            this.canonical = canonical;
            this.config = config != null ? new LinkedHashMap<>(config) : Collections.emptyMap();
            this.revision = revision;
        }
    }
    private QueuedSnapshot queuedSnapshot = null;

    // Full processing future representing overall save lifecycle on FX thread
    private CompletableFuture<DatasetDetailDto> fullProcessingFuture;
    private final AtomicLong saveEpoch = new AtomicLong(0);

    private boolean disposed = false;
    private boolean suppressAlertsForTesting = false;

    // Bound authenticated user id to prevent cross-account writes
    private String boundUserId = null;

    // Listeners for UI state binding
    private final List<Consumer<WorkspaceDatasetCoordinator>> statusListeners = new CopyOnWriteArrayList<>();

    public WorkspaceDatasetCoordinator(String workspaceType) {
        this(workspaceType, RemoteDatasetClient.getInstance());
    }

    public WorkspaceDatasetCoordinator(String workspaceType, RemoteDatasetClient datasetClient) {
        this.workspaceType = Objects.requireNonNull(workspaceType, "workspaceType cannot be null");
        this.datasetClient = Objects.requireNonNull(datasetClient, "datasetClient cannot be null");
    }

    public synchronized void setDatasetClient(RemoteDatasetClient datasetClient) {
        this.datasetClient = Objects.requireNonNull(datasetClient, "datasetClient cannot be null");
    }

    public synchronized RemoteDatasetClient getDatasetClient() {
        return datasetClient;
    }

    public void addStatusListener(Consumer<WorkspaceDatasetCoordinator> listener) {
        if (listener != null) {
            statusListeners.add(listener);
            listener.accept(this);
        }
    }

    public void removeStatusListener(Consumer<WorkspaceDatasetCoordinator> listener) {
        if (listener != null) {
            statusListeners.remove(listener);
        }
    }

    private void notifyListeners() {
        if (Platform.isFxApplicationThread()) {
            for (Consumer<WorkspaceDatasetCoordinator> l : statusListeners) {
                l.accept(this);
            }
        } else {
            Platform.runLater(() -> {
                for (Consumer<WorkspaceDatasetCoordinator> l : statusListeners) {
                    l.accept(this);
                }
            });
        }
    }

    // =========================================================================
    // PROVENANCE & DIRTY LIFECYCLE
    // =========================================================================

    public synchronized void bindDataset(DatasetDetailDto detail) {
        cancelInFlightSave();
        if (detail == null) {
            clear();
            return;
        }

        this.activeDataset = detail;
        this.currentVersion = detail.getVersion();
        this.isSystemSeed = (detail.getOwnerId() == null);

        PublicProfileDto profile = ClientSessionCoordinator.getInstance().getCurrentProfile();
        this.boundUserId = profile != null ? profile.getUserId() : (detail.isOwner() ? detail.getOwnerId() : null);

        boolean matchesCurrentUser = false;
        if (detail.getOwnerId() != null && this.boundUserId != null) {
            matchesCurrentUser = detail.getOwnerId().equals(this.boundUserId);
        }
        this.isOwner = (detail.isOwner() || matchesCurrentUser) && !this.isSystemSeed;

        this.dirty = false;
        this.lastSavedRevision = editRevision.incrementAndGet();
        this.activeSaveRequest = null;
        this.activeCopyRequest = null;
        this.queuedSnapshot = null;
        this.status = SaveStatus.SAVED;

        if (this.isOwner) {
            this.statusMessage = "Đã lưu (v" + currentVersion + ")";
        } else if (this.isSystemSeed) {
            this.statusMessage = "Dữ liệu mẫu hệ thống (Chỉ đọc)";
        } else {
            this.statusMessage = "Dữ liệu công khai (Chỉ đọc)";
        }

        notifyListeners();
    }

    public synchronized void onUserChanged(String newUserId) {
        if (boundUserId != null && !Objects.equals(boundUserId, newUserId)) {
            // A missing principal also means transport loss. Keep the draft and exact mutation for reauthentication.
            CompletableFuture<DatasetDetailDto> interrupted = fullProcessingFuture;
            saveEpoch.incrementAndGet();
            fullProcessingFuture = null;
            if ((activeSaveRequest != null || activeCopyRequest != null) && status != SaveStatus.CONFLICT) {
                status = SaveStatus.FAILED;
            }
            boolean unsaved = dirty || activeSaveRequest != null || activeCopyRequest != null;
            statusMessage = newUserId == null
                    ? (unsaved ? "Chưa lưu. Đăng nhập lại đúng tài khoản để lưu tiếp." : "Đăng nhập lại đúng tài khoản để tiếp tục.")
                    : "Dữ liệu thuộc tài khoản khác. Đăng nhập đúng tài khoản để tiếp tục.";
            lastErrorMessage = statusMessage;
            notifyListeners();
            if (interrupted != null) interrupted.completeExceptionally(authenticationRequired());
        } else if (status == SaveStatus.FAILED && canResumeSaving()) {
            statusMessage = "Chưa lưu. Có thể thử lưu lại.";
            notifyListeners();
        } else if (canResumeSaving() && !isSaving() && status != SaveStatus.CONFLICT) {
            lastErrorMessage = "";
            statusMessage = dirty ? "Có thay đổi chưa phân tích" : "Đã lưu (v" + currentVersion + ")";
            notifyListeners();
        }
    }

    public synchronized void markDirty() {
        this.editRevision.incrementAndGet();
        this.dirty = true;
        if (status == SaveStatus.SAVED) {
            this.status = SaveStatus.IDLE;
            if (isOwner) {
                this.statusMessage = "Có thay đổi chưa phân tích";
            }
        }
        notifyListeners();
    }

    public synchronized long captureRevision() {
        return editRevision.get();
    }

    public synchronized void clear() {
        cancelInFlightSave();
        this.activeDataset = null;
        this.currentVersion = 0;
        this.isOwner = false;
        this.isSystemSeed = false;
        this.dirty = false;
        this.boundUserId = null;
        this.activeSaveRequest = null;
        this.activeCopyRequest = null;
        this.queuedSnapshot = null;
        this.status = SaveStatus.IDLE;
        this.statusMessage = "";
        this.lastErrorMessage = "";
        notifyListeners();
    }

    public synchronized void cancelInFlightSave() {
        saveEpoch.incrementAndGet();
        if (fullProcessingFuture != null && !fullProcessingFuture.isDone()) {
            fullProcessingFuture.cancel(true);
            fullProcessingFuture = null;
        }
        queuedSnapshot = null;
    }

    public synchronized void dispose() {
        this.disposed = true;
        cancelInFlightSave();
        statusListeners.clear();
    }

    public synchronized boolean hasActiveDataset() {
        return activeDataset != null && activeDataset.getId() != null && !activeDataset.getId().isBlank();
    }

    public synchronized boolean isOwnedByCurrentUser() {
        return hasActiveDataset() && isOwner && !isSystemSeed && canResumeSaving()
                && Objects.equals(activeDataset.getOwnerId(), boundUserId);
    }

    public synchronized boolean canResumeSaving() {
        ClientSessionCoordinator session = ClientSessionCoordinator.getInstance();
        PublicProfileDto profile = session.getCurrentProfile();
        return !disposed && session.isAuthenticated() && profile != null
                && Objects.equals(boundUserId, profile.getUserId());
    }

    public synchronized boolean canSaveCopy() {
        return canResumeSaving() && !isOwner;
    }

    public synchronized boolean isSystemSeed() {
        return hasActiveDataset() && isSystemSeed;
    }

    public synchronized boolean canAutoPersist() {
        return isOwnedByCurrentUser();
    }

    public synchronized boolean isSaving() {
        return fullProcessingFuture != null && !fullProcessingFuture.isDone();
    }

    public synchronized boolean hasUnsavedChanges() {
        return dirty || isSaving() || status == SaveStatus.FAILED || status == SaveStatus.CONFLICT;
    }

    public synchronized DatasetDetailDto getActiveDataset() {
        return activeDataset;
    }

    public synchronized String getDatasetId() {
        return activeDataset != null ? activeDataset.getId() : null;
    }

    public synchronized int getCurrentVersion() {
        return currentVersion;
    }

    public synchronized String getTitle() {
        return activeDataset != null ? activeDataset.getTitle() : "";
    }

    public synchronized String getDescription() {
        return activeDataset != null ? activeDataset.getDescription() : "";
    }

    public synchronized String getVisibility() {
        return activeDataset != null ? activeDataset.getVisibility() : "PRIVATE";
    }

    public synchronized SaveStatus getStatus() {
        return status;
    }

    public synchronized String getStatusMessage() {
        return statusMessage;
    }

    public synchronized String getLastErrorMessage() {
        return lastErrorMessage;
    }

    public synchronized CompletableFuture<DatasetDetailDto> getInFlightSaveFuture() {
        return fullProcessingFuture;
    }

    public void setSuppressAlertsForTesting(boolean suppress) {
        this.suppressAlertsForTesting = suppress;
    }

    public boolean isSuppressAlertsForTesting() {
        return suppressAlertsForTesting;
    }

    // =========================================================================
    // PERSISTENCE MUTATION (REPRESENTING FULL PROCESSING ON FX THREAD)
    // =========================================================================

    public synchronized CompletableFuture<DatasetDetailDto> persistAfterAnalysisAsync(
            String canonicalData, Map<String, Object> configMetadata) {
        return persistAfterAnalysisAsync(canonicalData, configMetadata, editRevision.get());
    }

    public synchronized CompletableFuture<DatasetDetailDto> persistAfterAnalysisAsync(
            String canonicalData, Map<String, Object> configMetadata, long analysisRevision) {
        if (disposed) return CompletableFuture.failedFuture(new IllegalStateException("Không gian làm việc đã đóng."));
        if (!hasActiveDataset() || canonicalData == null || canonicalData.isBlank()) {
            return CompletableFuture.completedFuture(null);
        }
        if (!canAutoPersist()) {
            return isOwner ? CompletableFuture.failedFuture(authenticationRequired())
                    : CompletableFuture.completedFuture(null);
        }
        QueuedSnapshot snapshot = new QueuedSnapshot(canonicalData, configMetadata, analysisRevision);
        if (isSaving()) {
            queuedSnapshot = snapshot;
            return fullProcessingFuture;
        }
        if (status == SaveStatus.CONFLICT) {
            return CompletableFuture.failedFuture(new ProtocolSyntaxException(ErrorCode.CONFLICT, statusMessage));
        }
        if (activeSaveRequest != null || activeCopyRequest != null) {
            // Resolve an uncertain commit with the original key before saving newer analyzed input.
            queuedSnapshot = snapshot;
            return retrySaveAsync();
        }
        return startUpdate(snapshot);
    }

    private CompletableFuture<DatasetDetailDto> startUpdate(QueuedSnapshot snapshot) {
        activeSaveRequest = new DatasetUpdateRequestDto(UUID.randomUUID().toString(), activeDataset.getId(),
                currentVersion, activeDataset.getTitle(), activeDataset.getDescription(), activeDataset.getVisibility(),
                snapshot.canonical, snapshot.config);
        activeSaveRevision = snapshot.revision;
        return sendMutation(false);
    }

    public synchronized CompletableFuture<DatasetDetailDto> retrySaveAsync() {
        if (isSaving()) return fullProcessingFuture;
        if (status == SaveStatus.CONFLICT) {
            return CompletableFuture.failedFuture(new ProtocolSyntaxException(ErrorCode.CONFLICT, statusMessage));
        }
        if (activeCopyRequest != null) return sendMutation(true);
        if (activeSaveRequest != null) return sendMutation(false);
        return CompletableFuture.completedFuture(activeDataset);
    }

    public synchronized CompletableFuture<DatasetDetailDto> saveAsCopyAsync(
            String newTitle, String newDescription, String visibility, String canonical, Map<String, Object> config) {
        if (disposed) return CompletableFuture.failedFuture(new IllegalStateException("Không gian làm việc đã đóng."));
        if (canonical == null || canonical.isBlank()) {
            return CompletableFuture.failedFuture(new IllegalArgumentException("Dữ liệu cấu hình không hợp lệ."));
        }
        PublicProfileDto profile = ClientSessionCoordinator.getInstance().getCurrentProfile();
        if (boundUserId == null && profile != null) boundUserId = profile.getUserId();
        if (!canResumeSaving()) return CompletableFuture.failedFuture(authenticationRequired());
        if (isSaving()) {
            return activeCopyRequest != null ? fullProcessingFuture
                    : CompletableFuture.failedFuture(new IllegalStateException("Đang lưu dữ liệu. Vui lòng chờ hoàn tất."));
        }
        if (activeSaveRequest != null) {
            return CompletableFuture.failedFuture(new IllegalStateException("Vui lòng xử lý yêu cầu lưu trước khi tạo bản sao."));
        }
        String title = newTitle != null ? newTitle.trim() : "Bản sao bộ dữ liệu";
        String description = newDescription != null ? newDescription.trim() : "";
        String targetVisibility = visibility != null ? visibility : "PRIVATE";
        Map<String, Object> metadata = config != null ? new LinkedHashMap<>(config) : Collections.emptyMap();
        boolean sameRequest = activeCopyRequest != null
                && Objects.equals(activeCopyRequest.getTitle(), title)
                && Objects.equals(activeCopyRequest.getDescription(), description)
                && Objects.equals(activeCopyRequest.getVisibility(), targetVisibility)
                && Objects.equals(activeCopyRequest.getCanonicalData(), canonical)
                && Objects.equals(activeCopyRequest.getConfigMetadata(), metadata);
        if (!sameRequest) {
            activeCopyRequest = new DatasetCreateRequestDto(UUID.randomUUID().toString(), workspaceType,
                    title, description, targetVisibility, canonical, metadata);
            activeCopyRevision = editRevision.get();
        }
        return sendMutation(true);
    }

    private CompletableFuture<DatasetDetailDto> sendMutation(boolean copy) {
        if (!canResumeSaving()) {
            CompletableFuture<DatasetDetailDto> failed = new CompletableFuture<>();
            finishFailure(failed, authenticationRequired());
            return failed;
        }
        long epoch = saveEpoch.incrementAndGet();
        long sessionEpoch = ClientSessionCoordinator.getInstance().getGeneration();
        long revision = copy ? activeCopyRevision : activeSaveRevision;
        DatasetUpdateRequestDto update = activeSaveRequest;
        CompletableFuture<DatasetDetailDto> completed = new CompletableFuture<>();
        fullProcessingFuture = completed;
        status = SaveStatus.SAVING;
        statusMessage = copy ? "Đang tạo bản sao lên máy chủ…" : "Đang lưu lên máy chủ…";
        lastErrorMessage = "";
        notifyListeners();

        CompletableFuture<DatasetDetailDto> delivery;
        try {
            delivery = ClientSessionCoordinator.getInstance().forAuthenticatedUser(boundUserId,
                    () -> Objects.requireNonNull(copy ? datasetClient.createAsync(activeCopyRequest)
                            : datasetClient.updateAsync(update), "Không nhận được yêu cầu lưu từ adapter."));
        } catch (RuntimeException failure) {
            delivery = CompletableFuture.failedFuture(failure);
        }
        delivery.whenComplete((result, error) -> {
            Runnable finish = () -> {
                synchronized (WorkspaceDatasetCoordinator.this) {
                    if (disposed || epoch != saveEpoch.get()) {
                        completed.completeExceptionally(new java.util.concurrent.CancellationException("Yêu cầu lưu đã thay đổi."));
                        return;
                    }
                    if (sessionEpoch != ClientSessionCoordinator.getInstance().getGeneration() || !canResumeSaving()) {
                        finishFailure(completed, authenticationRequired());
                        return;
                    }
                    if (error != null) {
                        finishFailure(completed, error);
                        return;
                    }
                    if (result == null || !workspaceType.equals(result.getType())
                            || !Objects.equals(boundUserId, result.getOwnerId())
                            || (!copy && !Objects.equals(update.getDatasetId(), result.getId()))) {
                        finishFailure(completed, new IllegalStateException("Phản hồi lưu dữ liệu không hợp lệ."));
                        return;
                    }
                    activeDataset = result;
                    currentVersion = result.getVersion();
                    isOwner = result.isOwner();
                    isSystemSeed = false;
                    if (copy) activeCopyRequest = null;
                    else activeSaveRequest = null;
                    lastSavedRevision = revision;
                    dirty = editRevision.get() > revision;
                    fullProcessingFuture = null;
                    if (queuedSnapshot != null) {
                        QueuedSnapshot next = queuedSnapshot;
                        queuedSnapshot = null;
                        startUpdate(next).whenComplete((latest, failure) -> {
                            if (failure != null) completed.completeExceptionally(failure);
                            else completed.complete(latest);
                        });
                    } else {
                        status = dirty ? SaveStatus.IDLE : SaveStatus.SAVED;
                        statusMessage = "Đã lưu (v" + currentVersion + ")" + (dirty ? ", có thay đổi mới chưa phân tích" : "");
                        notifyListeners();
                        completed.complete(result);
                    }
                }
            };
            if (Platform.isFxApplicationThread()) finish.run();
            else Platform.runLater(finish);
        });
        return completed;
    }

    private void finishFailure(CompletableFuture<DatasetDetailDto> completed, Throwable error) {
        while ((error instanceof java.util.concurrent.CompletionException || error instanceof java.util.concurrent.ExecutionException)
                && error.getCause() != null) error = error.getCause();
        fullProcessingFuture = null;
        dirty = true;
        lastErrorMessage = error.getMessage() != null ? error.getMessage() : "Không thể lưu dữ liệu.";
        status = error instanceof ProtocolSyntaxException protocol && protocol.getErrorCode() == ErrorCode.CONFLICT
                ? SaveStatus.CONFLICT : SaveStatus.FAILED;
        statusMessage = "Lưu thất bại: " + lastErrorMessage;
        notifyListeners();
        completed.completeExceptionally(error);
    }

    private static ProtocolSyntaxException authenticationRequired() {
        return new ProtocolSyntaxException(ErrorCode.UNAUTHENTICATED,
                "Đăng nhập lại đúng tài khoản đã mở bản nháp rồi bấm Thử lại.");
    }

    public void showSaveAsCopyDialog(
            Window owner,
            String canonical,
            Map<String, Object> config,
            Runnable onSuccess
    ) {
        if (AppState.getInstance().isTrial()) {
            TrialLockHelper.showTrialLoginPrompt(owner);
            return;
        }
        if (!AppState.getInstance().isLoggedIn()) {
            Alert alert = DialogHelper.createAlert(Alert.AlertType.WARNING, "Yêu cầu đăng nhập",
                    "Bạn cần đăng nhập", "Vui lòng đăng nhập để lưu bản sao bộ dữ liệu vào tài khoản của bạn.", owner);
            alert.showAndWait();
            return;
        }

        Dialog<ButtonType> dialog = new Dialog<>();
        String typeLabel = "GRAPH".equalsIgnoreCase(workspaceType) ? "Đồ thị" : "CPU";
        dialog.setTitle("Lưu bản sao bộ dữ liệu " + typeLabel);

        ButtonType btnTypeSave = new ButtonType("Lưu bản sao", ButtonBar.ButtonData.OK_DONE);
        ButtonType btnTypeCancel = new ButtonType("Hủy", ButtonBar.ButtonData.CANCEL_CLOSE);
        dialog.getDialogPane().getButtonTypes().addAll(btnTypeSave, btnTypeCancel);

        Node headerNode = DialogHelper.createDialogHeader(
                "Lưu bản sao bộ dữ liệu " + typeLabel,
                "Tạo một bộ dữ liệu mới của bạn từ cấu hình hiện tại",
                "copy",
                dialog::close
        );
        dialog.getDialogPane().setHeader(headerNode);

        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(12);
        grid.setPadding(new Insets(16, 20, 10, 10));

        String defaultTitle = getTitle();
        if (defaultTitle.isBlank()) defaultTitle = "Bộ dữ liệu " + typeLabel;
        if (!defaultTitle.startsWith("Bản sao - ")) {
            defaultTitle = "Bản sao - " + defaultTitle;
        }

        TextField txtName = new TextField(defaultTitle);
        txtName.setPromptText("Tên bộ dữ liệu (bắt buộc)");
        txtName.setPrefWidth(320);

        TextArea txtDesc = new TextArea(getDescription());
        txtDesc.setPromptText("Mô tả tóm tắt (tùy chọn)");
        txtDesc.setPrefRowCount(3);
        txtDesc.setPrefWidth(320);
        txtDesc.setWrapText(true);

        ComboBox<String> cmbVisibility = new ComboBox<>();
        cmbVisibility.getItems().addAll("Riêng tư (Chỉ mình tôi)", "Công khai (Mọi người đều xem được)");
        cmbVisibility.setValue("Riêng tư (Chỉ mình tôi)");
        cmbVisibility.setMaxWidth(Double.MAX_VALUE);

        Label lblError = new Label();
        lblError.getStyleClass().add("dialog-error-label");
        lblError.setWrapText(true);
        lblError.setVisible(false);

        Label lblName = new Label("Tên bộ dữ liệu *");
        lblName.getStyleClass().add("dialog-field-label");
        Label lblDesc = new Label("Mô tả");
        lblDesc.getStyleClass().add("dialog-field-label");
        Label lblVis = new Label("Quyền hiển thị");
        lblVis.getStyleClass().add("dialog-field-label");

        grid.add(lblName, 0, 0);
        grid.add(txtName, 1, 0);
        grid.add(lblDesc, 0, 1);
        grid.add(txtDesc, 1, 1);
        grid.add(lblVis, 0, 2);
        grid.add(cmbVisibility, 1, 2);
        grid.add(lblError, 0, 3, 2, 1);

        FloatingLabelHelper.wrap(txtName, "Tên bộ dữ liệu *", lblName);
        FloatingLabelHelper.wrap(txtDesc, "Mô tả", lblDesc);
        FloatingLabelHelper.wrap(cmbVisibility, "Quyền hiển thị", lblVis);

        ScrollPane scroll = new ScrollPane(grid);
        scroll.getStyleClass().add("dialog-content-scroll");
        scroll.setFitToWidth(true);
        scroll.setMaxHeight(380);

        dialog.getDialogPane().setContent(scroll);
        DialogHelper.styleDialog(dialog, owner);

        Button saveBtn = (Button) dialog.getDialogPane().lookupButton(btnTypeSave);

        saveBtn.addEventFilter(javafx.event.ActionEvent.ACTION, event -> {
            event.consume();

            String name = txtName.getText() != null ? txtName.getText().trim() : "";
            if (name.isBlank()) {
                lblError.setText("Vui lòng nhập tên bộ dữ liệu.");
                lblError.setVisible(true);
                return;
            }

            saveBtn.setDisable(true);
            lblError.setVisible(false);

            String visibility = cmbVisibility.getValue().startsWith("Công khai") ? "PUBLIC" : "PRIVATE";
            String desc = txtDesc.getText() != null ? txtDesc.getText().trim() : "";

            saveAsCopyAsync(name, desc, visibility, canonical, config)
                    .whenComplete((created, ex) -> Platform.runLater(() -> {
                        if (ex != null) {
                            saveBtn.setDisable(false);
                            Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
                            lblError.setText("Lỗi tạo bản sao: " + (cause.getMessage() != null ? cause.getMessage() : "Thất bại"));
                            lblError.setVisible(true);
                        } else {
                            dialog.setResult(btnTypeSave);
                            dialog.close();
                            if (onSuccess != null) {
                                onSuccess.run();
                            }
                        }
                    }));
        });

        dialog.showAndWait();
    }
}
