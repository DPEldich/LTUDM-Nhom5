package com.algorithmstudio.server.connection;

import java.util.Objects;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledFuture;

/**
 * Tracks the end-to-end lifecycle and terminal state of an individual RPC request (PROTOCOL_V1 §5.2).
 *
 * Invariants:
 * 1. Exactly one terminal response (success, error, or timeout) may be claimed per request.
 * 2. Cancellation and response claiming share atomic state: a disconnected/cancelled request CANNOT claim a response.
 * 3. Cleanup does not discard the compute task; subsequent cancellation promptly interrupts/terminalizes it.
 * 4. Post-cancel or post-completion task installations are immediately cancelled (no resurrection).
 */
public final class RequestLifecycle {

    public enum State {
        ACTIVE,
        TERMINAL_CLAIMED,
        CANCELLED,
        COMPLETED
    }

    private final String requestId;
    private final long generation;
    private final long deadlineNanos;

    private final Object stateLock = new Object();
    private State state = State.ACTIVE;

    private Future<?> computeFuture = null;
    private ScheduledFuture<?> watchdogFuture = null;

    public RequestLifecycle(String requestId, long generation, long deadlineNanos) {
        this.requestId = Objects.requireNonNull(requestId, "requestId cannot be null");
        this.generation = generation;
        this.deadlineNanos = deadlineNanos;
    }

    public String getRequestId() {
        return requestId;
    }

    public long getGeneration() {
        return generation;
    }

    public long getDeadlineNanos() {
        return deadlineNanos;
    }

    public State getState() {
        synchronized (stateLock) {
            return state;
        }
    }

    public void setComputeFuture(Future<?> future) {
        if (future == null) return;
        boolean mustCancel = false;
        synchronized (stateLock) {
            this.computeFuture = future;
            if (state == State.CANCELLED || state == State.COMPLETED) {
                mustCancel = true;
            }
        }
        if (mustCancel) {
            future.cancel(true);
        }
    }

    public void setWatchdogFuture(ScheduledFuture<?> future) {
        if (future == null) return;
        boolean mustCancel = false;
        synchronized (stateLock) {
            this.watchdogFuture = future;
            if (state != State.ACTIVE) {
                mustCancel = true;
            }
        }
        if (mustCancel) {
            future.cancel(false);
        }
    }

    /**
     * Atomically claims the right to send the single terminal response for this request.
     *
     * @return true if caller is the sole winner; false if cancelled, timed out, or already claimed
     */
    public boolean tryBeginTerminalResponse() {
        synchronized (stateLock) {
            if (state != State.ACTIVE) {
                return false;
            }
            state = State.TERMINAL_CLAIMED;
            return true;
        }
    }

    /**
     * Marks the request as fully completed after terminal response is successfully sent.
     */
    public void markCompleted() {
        ScheduledFuture<?> w = null;
        synchronized (stateLock) {
            if (state == State.TERMINAL_CLAIMED) {
                state = State.COMPLETED;
            }
            w = watchdogFuture;
        }
        if (w != null) {
            w.cancel(false);
        }
    }

    public boolean isTerminal() {
        synchronized (stateLock) {
            return state != State.ACTIVE;
        }
    }

    public boolean isCancelled() {
        synchronized (stateLock) {
            return state == State.CANCELLED;
        }
    }

    /**
     * Cancels compute and watchdog timers upon client disconnect or explicit cancellation.
     */
    public void cancel() {
        ScheduledFuture<?> w = null;
        Future<?> f = null;
        synchronized (stateLock) {
            if (state == State.CANCELLED) {
                return;
            }
            state = State.CANCELLED;
            w = watchdogFuture;
            f = computeFuture;
        }
        if (w != null) {
            w.cancel(false);
        }
        if (f != null) {
            f.cancel(true);
        }
    }

    /**
     * Cleans up watchdog timers upon normal RPC completion without hiding the compute future.
     */
    public void cleanup() {
        ScheduledFuture<?> w = null;
        synchronized (stateLock) {
            w = watchdogFuture;
        }
        if (w != null) {
            w.cancel(false);
        }
    }
}
