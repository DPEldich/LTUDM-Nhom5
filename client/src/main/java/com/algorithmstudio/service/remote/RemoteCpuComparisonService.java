package com.algorithmstudio.service.remote;

import com.algorithmstudio.model.CpuComparisonResult;
import com.algorithmstudio.protocol.codec.DomainWireMapper;
import com.algorithmstudio.protocol.dto.cpu.CpuCompareInputDto;
import com.algorithmstudio.protocol.dto.cpu.CpuCompareResponseDto;
import com.algorithmstudio.protocol.dto.cpu.ProcessInputDto;
import com.algorithmstudio.protocol.envelope.OperationType;
import com.algorithmstudio.protocol.envelope.RequestEnvelope;
import com.algorithmstudio.protocol.envelope.ResponseEnvelope;
import com.algorithmstudio.protocol.error.ErrorCode;
import com.algorithmstudio.protocol.error.ProtocolException;
import com.algorithmstudio.service.cpu.CpuComparisonException;
import com.algorithmstudio.service.cpu.CpuComparisonService;
import com.algorithmstudio.service.cpu.CpuComparisonSnapshot;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.BooleanSupplier;

/**
 * Production CpuComparisonService delegating 6-algorithm comparison to remote server via CPU_COMPARE (BE-08).
 */
public class RemoteCpuComparisonService implements CpuComparisonService {

    private static final RemoteCpuComparisonService INSTANCE = new RemoteCpuComparisonService();

    private final ClientSessionCoordinator coordinator;

    public RemoteCpuComparisonService() {
        this(ClientSessionCoordinator.getInstance());
    }

    public RemoteCpuComparisonService(ClientSessionCoordinator coordinator) {
        this.coordinator = Objects.requireNonNull(coordinator, "coordinator cannot be null");
    }

    public static RemoteCpuComparisonService getInstance() {
        return INSTANCE;
    }

    @Override
    public CpuComparisonResult compare(CpuComparisonSnapshot snapshot) throws Exception {
        return compare(snapshot, () -> false);
    }

    @Override
    public CpuComparisonResult compare(CpuComparisonSnapshot snapshot, BooleanSupplier cancellationCheck) throws Exception {
        Objects.requireNonNull(snapshot, "snapshot cannot be null");
        if (cancellationCheck != null && cancellationCheck.getAsBoolean()) {
            throw new CancellationException("Thao tác so sánh CPU đã bị hủy.");
        }

        List<ProcessInputDto> procDtos = new ArrayList<>(snapshot.getSnapshotProcesses().size());
        for (CpuComparisonSnapshot.SnapshotProcess p : snapshot.getSnapshotProcesses()) {
            procDtos.add(new ProcessInputDto(p.name(), p.arrival(), p.burst(), p.priority()));
        }

        CpuCompareInputDto compInput = new CpuCompareInputDto(
                procDtos,
                snapshot.getQuantum(),
                snapshot.getPriorityMode(),
                snapshot.getMlfqQ0(),
                snapshot.getMlfqQ1(),
                snapshot.getMlfqQ2(),
                snapshot.getMlfqBoost()
        );

        RequestEnvelope<CpuCompareInputDto> reqEnvelope = RequestEnvelope.of(OperationType.CPU_COMPARE, compInput);
        CompletableFuture<ResponseEnvelope<CpuCompareResponseDto>> future =
                coordinator.send(reqEnvelope, OperationType.CPU_COMPARE);

        // Cancel remote future if locally cancelled
        if (cancellationCheck != null) {
            future.whenComplete((res, ex) -> {
                if (cancellationCheck.getAsBoolean()) {
                    future.cancel(true);
                }
            });
        }

        ResponseEnvelope<CpuCompareResponseDto> resp;
        try {
            resp = future.get(coordinator.getConfig().getRequestTimeoutMs(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            future.cancel(true);
            throw new CancellationException("Thao tác so sánh CPU bị ngắt.");
        } catch (CancellationException e) {
            future.cancel(true);
            throw e;
        } catch (TimeoutException e) {
            future.cancel(true);
            throw new CpuComparisonException("Hết thời gian chờ phản hồi so sánh CPU từ máy chủ.", null, e);
        } catch (ExecutionException e) {
            throw new CpuComparisonException(ClientErrorMapper.toUserFriendlyMessage(e.getCause()), null, e.getCause());
        }

        if (cancellationCheck != null && cancellationCheck.getAsBoolean()) {
            throw new CancellationException("Thao tác so sánh CPU đã bị hủy.");
        }

        if (!resp.isOk() || resp.getData() == null) {
            String msg = resp.getError() != null ? resp.getError().getMessage() : "So sánh CPU thất bại.";
            ErrorCode code = null;
            if (resp.getError() != null && resp.getError().getCode() != null) {
                try {
                    code = ErrorCode.valueOf(resp.getError().getCode());
                } catch (Exception ignored) {}
            }
            throw new CpuComparisonException(ClientErrorMapper.mapProtocolError(code, msg), null);
        }

        return DomainWireMapper.mapDtoToCpuComparisonResult(resp.getData());
    }
}
