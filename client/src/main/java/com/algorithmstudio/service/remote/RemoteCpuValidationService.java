package com.algorithmstudio.service.remote;

import com.algorithmstudio.model.CpuRequest;
import com.algorithmstudio.protocol.dto.cpu.CpuInputDto;
import com.algorithmstudio.protocol.envelope.FieldDiagnosticDto;
import com.algorithmstudio.protocol.envelope.OperationType;
import com.algorithmstudio.protocol.envelope.RequestEnvelope;
import com.algorithmstudio.protocol.envelope.ResponseEnvelope;
import com.algorithmstudio.protocol.envelope.ValidationResponseDto;
import com.algorithmstudio.service.input.CpuValidationService;
import com.algorithmstudio.service.input.InputDiagnostic;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * Production CpuValidationService delegating authoritative validation to remote server via CPU_VALIDATE (BE-08).
 */
public class RemoteCpuValidationService implements CpuValidationService {

    private static final RemoteCpuValidationService INSTANCE = new RemoteCpuValidationService();

    private final ClientSessionCoordinator coordinator;

    public RemoteCpuValidationService() {
        this(ClientSessionCoordinator.getInstance());
    }

    public RemoteCpuValidationService(ClientSessionCoordinator coordinator) {
        this.coordinator = Objects.requireNonNull(coordinator, "coordinator cannot be null");
    }

    public static RemoteCpuValidationService getInstance() {
        return INSTANCE;
    }

    @Override
    public List<InputDiagnostic> validate(CpuRequest request) {
        if (request == null) {
            return List.of(new InputDiagnostic(InputDiagnostic.Severity.ERROR, "Tiến trình rỗng", "Yêu cầu CPU không được null.", ""));
        }

        CpuInputDto inputDto = RemoteAlgorithmClient.toCpuInputDto(request);
        RequestEnvelope<CpuInputDto> reqEnvelope = RequestEnvelope.of(OperationType.CPU_VALIDATE, inputDto);

        CompletableFuture<ResponseEnvelope<ValidationResponseDto>> future =
                coordinator.send(reqEnvelope, OperationType.CPU_VALIDATE);
        try {
            ResponseEnvelope<ValidationResponseDto> resp = future.get(coordinator.getConfig().getRequestTimeoutMs(), TimeUnit.MILLISECONDS);

            if (!resp.isOk() || resp.getData() == null) {
                String msg = resp.getError() != null ? resp.getError().getMessage() : "Lỗi xác thực CPU từ máy chủ.";
                return List.of(new InputDiagnostic(InputDiagnostic.Severity.ERROR, "Lỗi máy chủ", msg, ""));
            }

            ValidationResponseDto valDto = resp.getData();
            if (valDto.isValid() || valDto.getDiagnostics().isEmpty()) {
                return Collections.emptyList();
            }

            List<InputDiagnostic> result = new ArrayList<>(valDto.getDiagnostics().size());
            for (FieldDiagnosticDto fd : valDto.getDiagnostics()) {
                InputDiagnostic.Severity sev = "WARNING".equalsIgnoreCase(fd.severity())
                        ? InputDiagnostic.Severity.WARNING
                        : InputDiagnostic.Severity.ERROR;
                String title = (fd.field() != null && !fd.field().isBlank()) ? fd.field() : "Dữ liệu CPU";
                result.add(new InputDiagnostic(sev, title, fd.message(), fd.field()));
            }
            return result;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            future.cancel(true);
            return List.of(new InputDiagnostic(InputDiagnostic.Severity.ERROR, "Đã hủy", "Quá trình kiểm tra CPU bị ngắt.", "Hệ thống"));
        } catch (java.util.concurrent.CancellationException e) {
            future.cancel(true);
            return List.of(new InputDiagnostic(InputDiagnostic.Severity.ERROR, "Đã hủy", "Quá trình kiểm tra CPU đã bị hủy.", "Hệ thống"));
        } catch (java.util.concurrent.TimeoutException e) {
            future.cancel(true);
            return List.of(new InputDiagnostic(InputDiagnostic.Severity.ERROR, "Hết thời gian", "Hết thời gian chờ phản hồi xác thực CPU từ máy chủ.", "Mạng"));
        } catch (java.util.concurrent.ExecutionException e) {
            String msg = ClientErrorMapper.toUserFriendlyMessage(e.getCause());
            return List.of(new InputDiagnostic(InputDiagnostic.Severity.ERROR, "Lỗi kết nối", msg, "Mạng"));
        } catch (Exception e) {
            future.cancel(true);
            String msg = ClientErrorMapper.toUserFriendlyMessage(e);
            return List.of(new InputDiagnostic(InputDiagnostic.Severity.ERROR, "Lỗi kết nối", msg, "Mạng"));
        }
    }
}
