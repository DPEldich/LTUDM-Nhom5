package com.algorithmstudio.service.remote;

import com.algorithmstudio.protocol.dto.auth.SuccessResponseDto;
import com.algorithmstudio.protocol.dto.dataset.*;
import com.algorithmstudio.protocol.envelope.OperationType;
import com.algorithmstudio.protocol.envelope.RequestEnvelope;
import com.algorithmstudio.protocol.envelope.ResponseEnvelope;
import com.algorithmstudio.protocol.error.ErrorCode;
import com.algorithmstudio.protocol.error.ProtocolException;
import com.algorithmstudio.protocol.error.ProtocolSyntaxException;

import java.util.Objects;
import java.util.concurrent.*;

/**
 * Production remote dataset client communicating over encrypted TCP (BE-09).
 *
 * Invariants:
 * 1. Delegates all 7 dataset operations strictly to remote server via ClientSessionCoordinator.
 * 2. Propagates cancellation to underlying network transport and preserves interrupt status.
 * 3. Never falls back to local fake data or mock storage.
 */
public class RemoteDatasetClient {

    private static final RemoteDatasetClient INSTANCE = new RemoteDatasetClient();

    private final ClientSessionCoordinator coordinator;

    public RemoteDatasetClient() {
        this(ClientSessionCoordinator.getInstance());
    }

    public RemoteDatasetClient(ClientSessionCoordinator coordinator) {
        this.coordinator = Objects.requireNonNull(coordinator, "coordinator cannot be null");
    }

    public static RemoteDatasetClient getInstance() {
        return INSTANCE;
    }

    // =========================================================================
    // 1. DATASET_LIST
    // =========================================================================

    public CompletableFuture<DatasetListResponseDto> listAsync(DatasetListRequestDto request) {
        DatasetListRequestDto req = request != null ? request : new DatasetListRequestDto();
        RequestEnvelope<DatasetListRequestDto> env = RequestEnvelope.of(OperationType.DATASET_LIST, req);
        return unwrap(coordinator.send(env, OperationType.DATASET_LIST), "Truy vấn danh sách bộ dữ liệu thất bại.");
    }

    public DatasetListResponseDto list(DatasetListRequestDto request) throws Exception {
        return getBlocking(listAsync(request), "Truy vấn danh sách bộ dữ liệu");
    }

    // =========================================================================
    // 2. DATASET_GET
    // =========================================================================

    public CompletableFuture<DatasetDetailDto> getAsync(String datasetId) {
        Objects.requireNonNull(datasetId, "datasetId cannot be null");
        DatasetGetRequestDto req = new DatasetGetRequestDto(datasetId);
        RequestEnvelope<DatasetGetRequestDto> env = RequestEnvelope.of(OperationType.DATASET_GET, req);
        return unwrap(coordinator.send(env, OperationType.DATASET_GET), "Lấy chi tiết bộ dữ liệu thất bại.");
    }

    public DatasetDetailDto get(String datasetId) throws Exception {
        return getBlocking(getAsync(datasetId), "Lấy chi tiết bộ dữ liệu");
    }

    // =========================================================================
    // 3. DATASET_LOAD
    // =========================================================================

    public CompletableFuture<DatasetDetailDto> loadAsync(String datasetId, String idempotencyKey) {
        Objects.requireNonNull(datasetId, "datasetId cannot be null");
        Objects.requireNonNull(idempotencyKey, "idempotencyKey cannot be null");
        DatasetLoadRequestDto req = new DatasetLoadRequestDto(datasetId, idempotencyKey);
        RequestEnvelope<DatasetLoadRequestDto> env = RequestEnvelope.of(OperationType.DATASET_LOAD, req);
        return unwrap(coordinator.send(env, OperationType.DATASET_LOAD), "Nạp bộ dữ liệu thất bại.");
    }

    public DatasetDetailDto load(String datasetId, String idempotencyKey) throws Exception {
        return getBlocking(loadAsync(datasetId, idempotencyKey), "Nạp bộ dữ liệu");
    }

    // =========================================================================
    // 4. DATASET_CREATE
    // =========================================================================

    public CompletableFuture<DatasetDetailDto> createAsync(DatasetCreateRequestDto request) {
        Objects.requireNonNull(request, "request cannot be null");
        RequestEnvelope<DatasetCreateRequestDto> env = RequestEnvelope.of(OperationType.DATASET_CREATE, request);
        return unwrap(coordinator.send(env, OperationType.DATASET_CREATE), "Tạo mới bộ dữ liệu thất bại.");
    }

    public DatasetDetailDto create(DatasetCreateRequestDto request) throws Exception {
        return getBlocking(createAsync(request), "Tạo mới bộ dữ liệu");
    }

    // =========================================================================
    // 5. DATASET_UPDATE
    // =========================================================================

    public CompletableFuture<DatasetDetailDto> updateAsync(DatasetUpdateRequestDto request) {
        Objects.requireNonNull(request, "request cannot be null");
        RequestEnvelope<DatasetUpdateRequestDto> env = RequestEnvelope.of(OperationType.DATASET_UPDATE, request);
        return unwrap(coordinator.send(env, OperationType.DATASET_UPDATE), "Cập nhật bộ dữ liệu thất bại.");
    }

    public DatasetDetailDto update(DatasetUpdateRequestDto request) throws Exception {
        return getBlocking(updateAsync(request), "Cập nhật bộ dữ liệu");
    }

    // =========================================================================
    // 6. DATASET_DELETE
    // =========================================================================

    public CompletableFuture<SuccessResponseDto> deleteAsync(String datasetId) {
        Objects.requireNonNull(datasetId, "datasetId cannot be null");
        DatasetDeleteRequestDto req = new DatasetDeleteRequestDto(datasetId);
        RequestEnvelope<DatasetDeleteRequestDto> env = RequestEnvelope.of(OperationType.DATASET_DELETE, req);
        return unwrap(coordinator.send(env, OperationType.DATASET_DELETE), "Xóa bộ dữ liệu thất bại.");
    }

    public SuccessResponseDto delete(String datasetId) throws Exception {
        return getBlocking(deleteAsync(datasetId), "Xóa bộ dữ liệu");
    }

    // =========================================================================
    // 7. DATASET_SET_VISIBILITY
    // =========================================================================

    public CompletableFuture<DatasetSummaryDto> setVisibilityAsync(String datasetId, int version, String visibility) {
        Objects.requireNonNull(datasetId, "datasetId cannot be null");
        Objects.requireNonNull(visibility, "visibility cannot be null");
        DatasetSetVisibilityRequestDto req = new DatasetSetVisibilityRequestDto(datasetId, version, visibility);
        RequestEnvelope<DatasetSetVisibilityRequestDto> env = RequestEnvelope.of(OperationType.DATASET_SET_VISIBILITY, req);
        return unwrap(coordinator.send(env, OperationType.DATASET_SET_VISIBILITY), "Thay đổi quyền chia sẻ thất bại.");
    }

    public DatasetSummaryDto setVisibility(String datasetId, int version, String visibility) throws Exception {
        return getBlocking(setVisibilityAsync(datasetId, version, visibility), "Thay đổi quyền chia sẻ");
    }

    // =========================================================================
    // 8. DATASET_SET_STAR
    // =========================================================================

    public CompletableFuture<DatasetSetStarResponseDto> setStarAsync(String datasetId, boolean starred) {
        Objects.requireNonNull(datasetId, "datasetId cannot be null");
        DatasetSetStarRequestDto req = new DatasetSetStarRequestDto(datasetId, starred);
        RequestEnvelope<DatasetSetStarRequestDto> env = RequestEnvelope.of(OperationType.DATASET_SET_STAR, req);
        return unwrap(coordinator.send(env, OperationType.DATASET_SET_STAR), "Thao tác gắn sao bộ dữ liệu thất bại.");
    }

    public DatasetSetStarResponseDto setStar(String datasetId, boolean starred) throws Exception {
        return getBlocking(setStarAsync(datasetId, starred), "Gắn sao bộ dữ liệu");
    }

    // =========================================================================
    // INTERNAL UTILITIES
    // =========================================================================

    private <T> CompletableFuture<T> unwrap(CompletableFuture<ResponseEnvelope<T>> rawFuture, String defaultErrorMsg) {
        CompletableFuture<T> resultFuture = new CompletableFuture<>();
        rawFuture.whenComplete((resp, ex) -> {
            if (ex != null) {
                resultFuture.completeExceptionally(ex);
                return;
            }
            if (resp == null || !resp.isOk() || resp.getData() == null) {
                String msg = (resp != null && resp.getError() != null && resp.getError().getMessage() != null)
                        ? resp.getError().getMessage()
                        : defaultErrorMsg;
                ErrorCode code = null;
                if (resp != null && resp.getError() != null && resp.getError().getCode() != null) {
                    try {
                        code = ErrorCode.valueOf(resp.getError().getCode());
                    } catch (Exception ignored) {}
                }
                resultFuture.completeExceptionally(new ProtocolSyntaxException(
                        code != null ? code : ErrorCode.INTERNAL_ERROR,
                        ClientErrorMapper.mapProtocolError(code, msg)
                ));
                return;
            }
            resultFuture.complete(resp.getData());
        });

        resultFuture.whenComplete((r, ex) -> {
            if (resultFuture.isCancelled() && !rawFuture.isDone()) {
                rawFuture.cancel(true);
            }
        });

        return resultFuture;
    }

    private <T> T getBlocking(CompletableFuture<T> future, String operationLabel) throws Exception {
        try {
            return future.get(coordinator.getConfig().getRequestTimeoutMs(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            future.cancel(true);
            throw new Exception("Thao tác " + operationLabel + " bị ngắt.", e);
        } catch (CancellationException e) {
            future.cancel(true);
            throw new Exception("Thao tác " + operationLabel + " đã bị hủy.", e);
        } catch (TimeoutException e) {
            future.cancel(true);
            throw new Exception("Hết thời gian chờ phản hồi từ máy chủ cho thao tác " + operationLabel + ".", e);
        } catch (ExecutionException e) {
            throw new Exception(ClientErrorMapper.toUserFriendlyMessage(e.getCause()), e.getCause());
        }
    }
}
