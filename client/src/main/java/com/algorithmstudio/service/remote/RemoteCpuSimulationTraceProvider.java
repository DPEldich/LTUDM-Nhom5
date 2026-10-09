package com.algorithmstudio.service.remote;

import com.algorithmstudio.controller.CpuController;
import com.algorithmstudio.protocol.codec.DomainWireMapper;
import com.algorithmstudio.protocol.dto.cpu.CpuInputDto;
import com.algorithmstudio.protocol.dto.cpu.CpuTraceResponseDto;
import com.algorithmstudio.protocol.dto.cpu.ProcessInputDto;
import com.algorithmstudio.protocol.envelope.OperationType;
import com.algorithmstudio.protocol.envelope.RequestEnvelope;
import com.algorithmstudio.protocol.envelope.ResponseEnvelope;
import com.algorithmstudio.protocol.error.ErrorCode;
import com.algorithmstudio.protocol.error.ProtocolException;
import com.algorithmstudio.service.cpu.CpuSimulationException;
import com.algorithmstudio.service.cpu.CpuSimulationSnapshot;
import com.algorithmstudio.service.cpu.CpuSimulationTrace;
import com.algorithmstudio.service.cpu.SimulationTraceProvider;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Production CPU SimulationTraceProvider delegating step-by-step trace generation to remote server via CPU_TRACE (BE-08).
 * Pure data-driven replay on the client without rerunning CPU scheduling engines locally.
 */
public class RemoteCpuSimulationTraceProvider implements SimulationTraceProvider, CpuController.SimulationTraceProvider {

    private static final RemoteCpuSimulationTraceProvider INSTANCE = new RemoteCpuSimulationTraceProvider();

    private final ClientSessionCoordinator coordinator;

    public RemoteCpuSimulationTraceProvider() {
        this(ClientSessionCoordinator.getInstance());
    }

    public RemoteCpuSimulationTraceProvider(ClientSessionCoordinator coordinator) {
        this.coordinator = Objects.requireNonNull(coordinator, "coordinator cannot be null");
    }

    public static RemoteCpuSimulationTraceProvider getInstance() {
        return INSTANCE;
    }

    @Override
    public CpuSimulationTrace generateTrace(CpuSimulationSnapshot snapshot) throws Exception {
        Objects.requireNonNull(snapshot, "snapshot cannot be null");

        List<ProcessInputDto> procDtos = new ArrayList<>(snapshot.getSnapshotProcesses().size());
        for (CpuSimulationSnapshot.SnapshotProcess p : snapshot.getSnapshotProcesses()) {
            procDtos.add(new ProcessInputDto(p.name(), p.arrival(), p.burst(), p.priority()));
        }

        CpuInputDto cpuInput = new CpuInputDto(
                snapshot.getAlgorithm(),
                procDtos,
                snapshot.getQuantum(),
                snapshot.getPriorityMode(),
                snapshot.getMlfqQ0(),
                snapshot.getMlfqQ1(),
                snapshot.getMlfqQ2(),
                snapshot.getMlfqBoost()
        );

        RequestEnvelope<CpuInputDto> reqEnvelope = RequestEnvelope.of(OperationType.CPU_TRACE, cpuInput);
        CompletableFuture<ResponseEnvelope<CpuTraceResponseDto>> future =
                coordinator.send(reqEnvelope, OperationType.CPU_TRACE);

        ResponseEnvelope<CpuTraceResponseDto> resp;
        try {
            resp = future.get(coordinator.getConfig().getRequestTimeoutMs(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            future.cancel(true);
            throw new CpuSimulationException("Quá trình mô phỏng CPU bị ngắt.", null, e);
        } catch (CancellationException e) {
            future.cancel(true);
            throw new CpuSimulationException("Quá trình mô phỏng CPU đã bị hủy.", null, e);
        } catch (TimeoutException e) {
            future.cancel(true);
            throw new CpuSimulationException("Hết thời gian chờ phản hồi mô phỏng CPU từ máy chủ.", null, e);
        } catch (ExecutionException e) {
            throw new CpuSimulationException(ClientErrorMapper.toUserFriendlyMessage(e.getCause()), null, e.getCause());
        }

        if (!resp.isOk() || resp.getData() == null) {
            String msg = resp.getError() != null ? resp.getError().getMessage() : "Mô phỏng CPU thất bại.";
            ErrorCode code = null;
            if (resp.getError() != null && resp.getError().getCode() != null) {
                try {
                    code = ErrorCode.valueOf(resp.getError().getCode());
                } catch (Exception ignored) {}
            }
            throw new CpuSimulationException(ClientErrorMapper.mapProtocolError(code, msg));
        }

        return DomainWireMapper.mapDtoToCpuSimulationTrace(resp.getData());
    }
}
