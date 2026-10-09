package com.algorithmstudio.service.cpu;

import com.algorithmstudio.model.CpuComparisonResult;
import com.algorithmstudio.model.CpuRequest;
import com.algorithmstudio.model.CpuResponse;
import com.algorithmstudio.service.AlgorithmClient;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.BooleanSupplier;

/**
 * Headless server-side CPU comparison service that executes scheduling across all 6 canonical algorithms
 * from a single immutable {@link CpuComparisonSnapshot}.
 */
public final class DefaultCpuComparisonService implements CpuComparisonService {

    private final AlgorithmScheduler scheduler;

    /**
     * Default constructor using local {@link CpuSchedulingEngine}.
     */
    public DefaultCpuComparisonService() {
        this(new CpuSchedulingEngine()::schedule);
    }

    /**
     * Constructs a comparison service delegating to the specified {@link CpuSchedulingEngine}.
     */
    public DefaultCpuComparisonService(CpuSchedulingEngine engine) {
        this(Objects.requireNonNull(engine, "engine không được null.")::schedule);
    }

    /**
     * Constructs a comparison service delegating to an {@link AlgorithmClient}.
     */
    public DefaultCpuComparisonService(AlgorithmClient client) {
        this(Objects.requireNonNull(client, "client không được null.")::scheduleCpu);
    }

    /**
     * Constructs a comparison service with an injectable {@link AlgorithmScheduler}.
     */
    public DefaultCpuComparisonService(AlgorithmScheduler scheduler) {
        this.scheduler = Objects.requireNonNull(scheduler, "scheduler không được null.");
    }

    @Override
    public CpuComparisonResult compare(CpuComparisonSnapshot snapshot) throws Exception {
        return compare(snapshot, () -> false);
    }

    @Override
    public CpuComparisonResult compare(CpuComparisonSnapshot snapshot, BooleanSupplier cancellationCheck) throws Exception {
        if (snapshot == null) {
            throw new CpuComparisonException("CpuComparisonSnapshot không được null.", "snapshot");
        }

        List<CpuResponse> responses = new ArrayList<>(CpuComparisonSnapshot.STABLE_ALGORITHMS.size());

        for (String alg : CpuComparisonSnapshot.STABLE_ALGORITHMS) {
            checkCancellation(cancellationCheck);

            CpuRequest request = snapshot.createRequestFor(alg);
            CpuResponse response;
            try {
                response = scheduler.schedule(request);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                throw ex;
            } catch (Exception ex) {
                throw CpuComparisonException.forAlgorithm("Lỗi khi lập lịch thuật toán " + alg + ": " + ex.getMessage(), alg, ex);
            }

            if (response == null) {
                throw CpuComparisonException.forAlgorithm("Thuật toán " + alg + " trả về kết quả rỗng (null).", alg, null);
            }

            responses.add(response);
        }

        checkCancellation(cancellationCheck);

        return CpuComparisonResult.build(snapshot, responses);
    }

    private static void checkCancellation(BooleanSupplier cancellationCheck) throws InterruptedException {
        if (Thread.currentThread().isInterrupted() || (cancellationCheck != null && cancellationCheck.getAsBoolean())) {
            throw new InterruptedException("Lập lịch so sánh CPU bị hủy.");
        }
    }
}
