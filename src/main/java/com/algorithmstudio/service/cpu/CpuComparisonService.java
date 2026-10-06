package com.algorithmstudio.service.cpu;

import com.algorithmstudio.model.CpuComparisonResult;
import com.algorithmstudio.model.CpuRequest;
import com.algorithmstudio.model.CpuResponse;
import com.algorithmstudio.service.AlgorithmClient;
import com.algorithmstudio.service.DemoAlgorithmAdapter;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.BooleanSupplier;

/**
 * Pure Java comparison service that executes scheduling across all 6 canonical algorithms
 * from a single immutable {@link CpuComparisonSnapshot}.
 *
 * <p>Key characteristics:
 * <ul>
 *   <li>Runs on the calling worker thread. Separate working state is instantiated per algorithm.</li>
 *   <li>Enforces checked cancellation between algorithms and propagates engine interruption.</li>
 *   <li>Atomic: Any algorithm failure immediately aborts execution with field/algorithm context;
 *       no partial result list is ever returned.</li>
 *   <li>Injectable: Supports a custom {@link AlgorithmScheduler} for unit testing,
 *       cancellation verification, and failure isolation, defaulting to {@link CpuSchedulingEngine}.</li>
 * </ul>
 */
public final class CpuComparisonService {

    @FunctionalInterface
    public interface AlgorithmScheduler {
        CpuResponse schedule(CpuRequest request) throws Exception;
    }

    private final AlgorithmScheduler scheduler;

    /**
     * Default constructor using the shared real {@link CpuSchedulingEngine}.
     */
    public CpuComparisonService() {
        this(new CpuSchedulingEngine()::schedule);
    }

    /**
     * Constructs a comparison service delegating to the specified {@link CpuSchedulingEngine}.
     */
    public CpuComparisonService(CpuSchedulingEngine engine) {
        this(Objects.requireNonNull(engine, "engine không được null.")::schedule);
    }

    /**
     * Constructs a comparison service delegating to an {@link AlgorithmClient}.
     */
    public CpuComparisonService(AlgorithmClient client) {
        this(Objects.requireNonNull(client, "client không được null.")::scheduleCpu);
    }

    /**
     * Constructs a comparison service with an injectable {@link AlgorithmScheduler}
     * for testing cancellation, failure isolation, and spy inspection.
     */
    public CpuComparisonService(AlgorithmScheduler scheduler) {
        this.scheduler = Objects.requireNonNull(scheduler, "scheduler không được null.");
    }

    /**
     * Compares all 6 algorithms from the provided snapshot without cancellation check.
     */
    public CpuComparisonResult compare(CpuComparisonSnapshot snapshot) throws Exception {
        return compare(snapshot, () -> false);
    }

    /**
     * Compares all 6 algorithms from the provided snapshot with checked cancellation.
     *
     * @param snapshot the immutable input snapshot
     * @param cancellationCheck optional supplier indicating if cancellation was requested
     * @return immutable {@link CpuComparisonResult} containing chart and table entries
     * @throws InterruptedException if interrupted or cancellation requested
     * @throws CpuComparisonException if an algorithm fails (with algorithm context)
     */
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
                // Restore interrupted flag and propagate InterruptedException immediately
                Thread.currentThread().interrupt();
                throw ex;
            } catch (Exception ex) {
                // Wrap in CpuComparisonException with algorithm context; abort immediately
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
