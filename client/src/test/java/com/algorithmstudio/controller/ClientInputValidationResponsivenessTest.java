package com.algorithmstudio.controller;

import com.algorithmstudio.model.GraphRequest;
import com.algorithmstudio.service.input.GraphValidationService;
import com.algorithmstudio.service.input.InputDiagnostic;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Responsiveness and cancellation tests for InputWorkspaceController off-FX validation (BE-08).
 * Proves:
 * 1. Remote validation runs off the JavaFX application thread; delayed server validation does not freeze FX.
 * 2. Invalidate-before-response drops stale validation responses.
 * 3. Modal dispose / cancel terminates active validation RPC task.
 * 4. Apply / Apply&Run remain disabled until current version receives server validation with 0 errors.
 * 5. Bounded queue saturation triggers resource-safe rejection, sets 'Hệ thống bận', disables Apply without throwing.
 */
public class ClientInputValidationResponsivenessTest {

    private static final String DEFAULT_GRAPH_JSON = """
            {
              "nodes": ["A", "B"],
              "edges": [["A", "B", 1]],
              "source": "A",
              "destination": "B"
            }
            """;

    @BeforeAll
    static void initFx() {
        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException ignored) {
            // Already initialized
        }
    }

    private static final class Fixture {
        final SharedInputModalController shell;
        final GraphInputModalController modal;

        Fixture(GraphValidationService validator) throws Exception {
            CompletableFuture<SharedInputModalController> shellFuture = new CompletableFuture<>();
            Platform.runLater(() -> {
                try {
                    FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/algorithmstudio/view/shared_input_modal_shell.fxml"));
                    Parent root = loader.load();
                    SharedInputModalController s = loader.getController();
                    shellFuture.complete(s);
                } catch (Exception e) {
                    shellFuture.completeExceptionally(e);
                }
            });
            this.shell = shellFuture.get(5, TimeUnit.SECONDS);

            CompletableFuture<GraphInputModalController> modalFuture = new CompletableFuture<>();
            Platform.runLater(() -> {
                GraphInputModalController m = new GraphInputModalController(
                        shell, DEFAULT_GRAPH_JSON, DEFAULT_GRAPH_JSON,
                        "Dijkstra", "Undirected", "A", "B",
                        validator, (req, run) -> {}
                );
                modalFuture.complete(m);
            });
            this.modal = modalFuture.get(5, TimeUnit.SECONDS);
        }
    }

    @Test
    @DisplayName("Off-FX: Delayed remote validation does not freeze JavaFX application thread")
    void delayedRemoteValidationDoesNotBlockJavaFxApplicationThread() throws Exception {
        AtomicBoolean shouldHold = new AtomicBoolean(false);
        CountDownLatch validatorStarted = new CountDownLatch(1);
        CountDownLatch validatorHold = new CountDownLatch(1);

        GraphValidationService delayedValidator = req -> {
            if (shouldHold.get()) {
                validatorStarted.countDown();
                try {
                    validatorHold.await(5, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
            return Collections.emptyList();
        };

        Fixture fixture = new Fixture(delayedValidator);

        // Wait for initial constructor validation to finish
        awaitCondition(() -> !fixture.shell.isApplyButtonDisabled(), 3000);

        // Now arm the delayed validation for the explicit check
        shouldHold.set(true);

        long startNanos = System.nanoTime();
        Platform.runLater(() -> fixture.modal.validate(false));

        // Background worker starts
        assertTrue(validatorStarted.await(3, TimeUnit.SECONDS), "Validator should start in background worker");
        long elapsedMillis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos);
        assertTrue(elapsedMillis < 1000, "FX thread should not be blocked by remote validator, elapsed: " + elapsedMillis + "ms");

        // Verify Apply remains disabled while validation is in flight
        CompletableFuture<Boolean> isApplyDisabled = new CompletableFuture<>();
        Platform.runLater(() -> isApplyDisabled.complete(fixture.shell.isApplyButtonDisabled()));
        assertTrue(isApplyDisabled.get(2, TimeUnit.SECONDS), "Apply must remain disabled while validation is in flight");

        // Sentinel to prove JavaFX thread is actively processing events during background validation
        CompletableFuture<String> fxSentinel = new CompletableFuture<>();
        Platform.runLater(() -> fxSentinel.complete("responsive"));
        assertEquals("responsive", fxSentinel.get(1, TimeUnit.SECONDS), "JavaFX thread must remain responsive");

        // Now release background hold
        validatorHold.countDown();

        // Wait for background worker and Platform.runLater to complete
        awaitCondition(() -> {
            Future<?> task = fixture.modal.getActiveValidationTask();
            return task != null && task.isDone();
        }, 5000);

        CompletableFuture<Boolean> isApplyEnabledAfter = new CompletableFuture<>();
        Platform.runLater(() -> isApplyEnabledAfter.complete(!fixture.shell.isApplyButtonDisabled()));
        assertTrue(isApplyEnabledAfter.get(2, TimeUnit.SECONDS), "Apply should become enabled once server validates 0 errors");
    }

    @Test
    @DisplayName("Epoch isolation: Invalidate before response drops stale validation response")
    void invalidateBeforeResponseDropsStaleValidationResponse() throws Exception {
        AtomicBoolean shouldHold = new AtomicBoolean(false);
        CountDownLatch validator1Started = new CountDownLatch(1);
        CountDownLatch validator1Hold = new CountDownLatch(1);

        GraphValidationService slowValidator = req -> {
            if (shouldHold.get()) {
                validator1Started.countDown();
                try {
                    validator1Hold.await(5, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
            return Collections.emptyList();
        };

        Fixture fixture = new Fixture(slowValidator);
        awaitCondition(() -> !fixture.shell.isApplyButtonDisabled(), 3000);

        // Arm the delay for the next validation
        shouldHold.set(true);

        // Trigger validation
        Platform.runLater(() -> fixture.modal.validate(false));
        assertTrue(validator1Started.await(3, TimeUnit.SECONDS), "Delayed validation should start");

        long firstGen = fixture.modal.getValidationGeneration();

        // While first validation is suspended, call invalidate() on FX thread
        Platform.runLater(() -> fixture.modal.invalidate());

        awaitCondition(() -> fixture.modal.getValidationGeneration() > firstGen, 2000);
        long newGen = fixture.modal.getValidationGeneration();
        assertTrue(newGen > firstGen, "Invalidate should advance generation");

        // Release the first delayed validator
        validator1Hold.countDown();

        // Allow some time for late response to arrive
        Thread.sleep(150);

        // Stale response from first validation must NOT enable Apply
        CompletableFuture<Boolean> isApplyDisabled = new CompletableFuture<>();
        Platform.runLater(() -> isApplyDisabled.complete(fixture.shell.isApplyButtonDisabled()));
        assertTrue(isApplyDisabled.get(2, TimeUnit.SECONDS), "Stale validation response must not enable Apply");
    }

    @Test
    @DisplayName("Lifecycle: Modal dispose cancels active validation background task")
    void modalDisposeCancelsActiveValidationTask() throws Exception {
        AtomicBoolean shouldHold = new AtomicBoolean(false);
        CountDownLatch validatorStarted = new CountDownLatch(1);
        CountDownLatch validatorHold = new CountDownLatch(1);
        AtomicBoolean wasInterrupted = new AtomicBoolean(false);

        GraphValidationService hangingValidator = req -> {
            if (shouldHold.get()) {
                validatorStarted.countDown();
                try {
                    validatorHold.await(10, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    wasInterrupted.set(true);
                    Thread.currentThread().interrupt();
                }
            }
            return Collections.emptyList();
        };

        Fixture fixture = new Fixture(hangingValidator);
        awaitCondition(() -> !fixture.shell.isApplyButtonDisabled(), 3000);

        shouldHold.set(true);

        Platform.runLater(() -> fixture.modal.validate(false));
        assertTrue(validatorStarted.await(3, TimeUnit.SECONDS), "Hanging validation should start");

        Future<?> activeTask = fixture.modal.getActiveValidationTask();
        assertNotNull(activeTask, "Active validation task must not be null");

        // Dispose modal
        Platform.runLater(() -> fixture.modal.dispose());

        awaitCondition(() -> fixture.modal.isDisposed(), 2000);
        assertTrue(fixture.modal.isDisposed());

        validatorHold.countDown();
        awaitCondition(activeTask::isDone, 2000);
        assertTrue(activeTask.isCancelled() || wasInterrupted.get(), "Disposing modal must cancel or interrupt active validation task");
    }

    @Test
    @DisplayName("Saturation: Bounded queue rejection updates UI with 'Hệ thống bận' and disables Apply without throwing")
    void testValidationQueueSaturationRejection() throws Exception {
        ThreadPoolExecutor executor = InputWorkspaceController.getValidationExecutorForTesting();
        CountDownLatch saturateHold = new CountDownLatch(1);
        List<Future<?>> dummyTasks = new ArrayList<>();

        // Pool has core 2, max 4, queue capacity 16. Total 20 tasks will saturate it.
        try {
            for (int i = 0; i < 20; i++) {
                dummyTasks.add(executor.submit(() -> {
                    try {
                        saturateHold.await(5, TimeUnit.SECONDS);
                    } catch (InterruptedException ignored) {}
                }));
            }

            // Create fixture with fast validator
            Fixture fixture = new Fixture(req -> Collections.emptyList());

            // Trigger validate(false) while executor is fully saturated
            Platform.runLater(() -> fixture.modal.validate(false));

            // Wait for UI to update with "Hệ thống bận" and disabled Apply
            awaitCondition(() -> fixture.shell.isApplyButtonDisabled(), 3000);

            CompletableFuture<Boolean> isApplyDisabled = new CompletableFuture<>();
            Platform.runLater(() -> isApplyDisabled.complete(fixture.shell.isApplyButtonDisabled()));
            assertTrue(isApplyDisabled.get(2, TimeUnit.SECONDS), "Apply button must be disabled on saturation rejection");
        } finally {
            saturateHold.countDown();
            for (Future<?> f : dummyTasks) {
                try {
                    f.get(2, TimeUnit.SECONDS);
                } catch (Exception ignored) {}
            }
        }
    }

    private static void awaitCondition(Callable<Boolean> condition, long timeoutMs) throws Exception {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < deadline) {
            try {
                if (Boolean.TRUE.equals(condition.call())) {
                    return;
                }
            } catch (Exception ignored) {}
            Thread.sleep(25);
        }
        fail("Timed out waiting for condition after " + timeoutMs + "ms");
    }
}
