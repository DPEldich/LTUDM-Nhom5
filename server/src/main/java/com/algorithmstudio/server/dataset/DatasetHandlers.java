package com.algorithmstudio.server.dataset;

import com.algorithmstudio.protocol.dto.auth.SuccessResponseDto;
import com.algorithmstudio.protocol.dto.dataset.*;
import com.algorithmstudio.protocol.envelope.ErrorPayload;
import com.algorithmstudio.protocol.envelope.OperationType;
import com.algorithmstudio.protocol.envelope.ResponseEnvelope;
import com.algorithmstudio.protocol.error.ErrorCode;
import com.algorithmstudio.server.compute.ServerBusyException;
import com.algorithmstudio.server.dispatcher.OperationDispatcher;
import com.algorithmstudio.server.persistence.exception.RepositoryConflictException;
import com.algorithmstudio.server.persistence.exception.RepositoryForbiddenException;
import com.algorithmstudio.server.persistence.exception.RepositoryNotFoundException;

import java.sql.SQLException;
import java.util.Collections;
import java.util.Objects;

/**
 * Operation handlers binding Protocol v1 dataset envelopes to DatasetService.
 * (PROTOCOL_V1 §4.2, §7, §8, §9.2, OPERATION_SCHEMAS).
 */
public final class DatasetHandlers {

    private DatasetHandlers() {}

    /**
     * Registers all 7 dataset operations onto the dispatcher.
     *
     * @param dispatcher operation dispatcher
     * @param service dataset business and persistence service
     */
    public static void register(OperationDispatcher dispatcher, DatasetService service) {
        Objects.requireNonNull(dispatcher, "dispatcher cannot be null");
        Objects.requireNonNull(service, "service cannot be null");

        // 1. DATASET_LIST
        dispatcher.registerHandler(OperationType.DATASET_LIST, (req, ctx) -> {
            try {
                DatasetListRequestDto payload = (DatasetListRequestDto) req.getPayload();
                DatasetListResponseDto result = service.list(payload, ctx);
                return ResponseEnvelope.success(req.getRequestId(), result);
            } catch (Exception e) {
                return handleFailure(req.getRequestId(), e, "Lỗi máy chủ nội bộ trong quá trình truy vấn danh sách bộ dữ liệu.");
            }
        });

        // 2. DATASET_GET
        dispatcher.registerHandler(OperationType.DATASET_GET, (req, ctx) -> {
            try {
                DatasetGetRequestDto payload = (DatasetGetRequestDto) req.getPayload();
                DatasetDetailDto result = service.get(payload, ctx);
                return ResponseEnvelope.success(req.getRequestId(), result);
            } catch (Exception e) {
                return handleFailure(req.getRequestId(), e, "Lỗi máy chủ nội bộ trong quá trình lấy chi tiết bộ dữ liệu.");
            }
        });

        // 3. DATASET_LOAD
        dispatcher.registerHandler(OperationType.DATASET_LOAD, (req, ctx) -> {
            try {
                DatasetLoadRequestDto payload = (DatasetLoadRequestDto) req.getPayload();
                DatasetDetailDto result = service.load(payload, ctx);
                return ResponseEnvelope.success(req.getRequestId(), result);
            } catch (Exception e) {
                return handleFailure(req.getRequestId(), e, "Lỗi máy chủ nội bộ trong quá trình nạp bộ dữ liệu.");
            }
        });

        // 4. DATASET_CREATE
        dispatcher.registerHandler(OperationType.DATASET_CREATE, (req, ctx) -> {
            try {
                DatasetCreateRequestDto payload = (DatasetCreateRequestDto) req.getPayload();
                DatasetDetailDto result = service.create(payload, ctx);
                return ResponseEnvelope.success(req.getRequestId(), result);
            } catch (Exception e) {
                return handleFailure(req.getRequestId(), e, "Lỗi máy chủ nội bộ trong quá trình tạo mới bộ dữ liệu.");
            }
        });

        // 5. DATASET_UPDATE
        dispatcher.registerHandler(OperationType.DATASET_UPDATE, (req, ctx) -> {
            try {
                DatasetUpdateRequestDto payload = (DatasetUpdateRequestDto) req.getPayload();
                DatasetDetailDto result = service.update(payload, ctx);
                return ResponseEnvelope.success(req.getRequestId(), result);
            } catch (Exception e) {
                return handleFailure(req.getRequestId(), e, "Lỗi máy chủ nội bộ trong quá trình cập nhật bộ dữ liệu.");
            }
        });

        // 6. DATASET_DELETE
        dispatcher.registerHandler(OperationType.DATASET_DELETE, (req, ctx) -> {
            try {
                DatasetDeleteRequestDto payload = (DatasetDeleteRequestDto) req.getPayload();
                SuccessResponseDto result = service.delete(payload, ctx);
                return ResponseEnvelope.success(req.getRequestId(), result);
            } catch (Exception e) {
                return handleFailure(req.getRequestId(), e, "Lỗi máy chủ nội bộ trong quá trình xóa bộ dữ liệu.");
            }
        });

        // 7. DATASET_SET_VISIBILITY
        dispatcher.registerHandler(OperationType.DATASET_SET_VISIBILITY, (req, ctx) -> {
            try {
                DatasetSetVisibilityRequestDto payload = (DatasetSetVisibilityRequestDto) req.getPayload();
                DatasetSummaryDto result = service.setVisibility(payload, ctx);
                return ResponseEnvelope.success(req.getRequestId(), result);
            } catch (Exception e) {
                return handleFailure(req.getRequestId(), e, "Lỗi máy chủ nội bộ trong quá trình thay đổi chế độ chia sẻ bộ dữ liệu.");
            }
        });

        // 8. DATASET_SET_STAR
        dispatcher.registerHandler(OperationType.DATASET_SET_STAR, (req, ctx) -> {
            try {
                DatasetSetStarRequestDto payload = (DatasetSetStarRequestDto) req.getPayload();
                DatasetSetStarResponseDto result = service.setStar(payload, ctx);
                return ResponseEnvelope.success(req.getRequestId(), result);
            } catch (Exception e) {
                return handleFailure(req.getRequestId(), e, "Lỗi máy chủ nội bộ trong quá trình cập nhật trạng thái yêu thích bộ dữ liệu.");
            }
        });
    }

    private static ResponseEnvelope<?> handleFailure(String requestId, Exception e, String defaultInternalMsg) throws Exception {
        if (e instanceof InterruptedException) {
            throw e;
        }
        if (e instanceof DatasetValidationException dve) {
            return ResponseEnvelope.failure(requestId,
                    new ErrorPayload(dve.getErrorCode().name(), dve.getMessage(), dve.getDetails(), dve.getErrorCode().isDefaultRetryable()));
        }
        if (e instanceof RepositoryNotFoundException) {
            return ResponseEnvelope.failure(requestId,
                    new ErrorPayload(ErrorCode.NOT_FOUND.name(), e.getMessage(), Collections.emptyList(), false));
        }
        if (e instanceof RepositoryForbiddenException) {
            return ResponseEnvelope.failure(requestId,
                    new ErrorPayload(ErrorCode.FORBIDDEN.name(), e.getMessage(), Collections.emptyList(), false));
        }
        if (e instanceof RepositoryConflictException) {
            return ResponseEnvelope.failure(requestId,
                    new ErrorPayload(ErrorCode.CONFLICT.name(), e.getMessage(), Collections.emptyList(), false));
        }
        if (e instanceof ServerBusyException || (e.getCause() instanceof ServerBusyException)) {
            return ResponseEnvelope.failure(requestId,
                    new ErrorPayload(ErrorCode.SERVER_BUSY.name(),
                            "Hệ thống kho dữ liệu đang bận xử lý giao dịch. Vui lòng thử lại sau.",
                            Collections.emptyList(), true));
        }
        if (e instanceof SQLException || (e.getCause() instanceof SQLException)) {
            return ResponseEnvelope.failure(requestId,
                    new ErrorPayload(ErrorCode.DATABASE_UNAVAILABLE.name(),
                            "Hệ thống cơ sở dữ liệu tạm thời không khả dụng. Vui lòng thử lại sau.",
                            Collections.emptyList(), true));
        }
        return ResponseEnvelope.failure(requestId,
                new ErrorPayload(ErrorCode.INTERNAL_ERROR.name(), defaultInternalMsg, Collections.emptyList(), false));
    }
}
