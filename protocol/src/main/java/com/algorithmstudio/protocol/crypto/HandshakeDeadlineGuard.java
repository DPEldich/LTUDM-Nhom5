package com.algorithmstudio.protocol.crypto;

import java.io.IOException;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.util.Objects;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.LongSupplier;

/**
 * Enforces an owned, monotonic whole-handshake deadline across the entire handshake lifecycle
 * (PROTOCOL_V1 §4.1).
 *
 * Guarantees:
 * 1. Bounded cleanup: automatically closes the owned socket upon deadline expiration,
 *    interrupting both blocked reads AND blocked writes.
 * 2. Continuous transition checks: verifies the monotonic deadline before and after every read,
 *    write, cryptographic computation, and final channel establishment.
 * 3. Never reports established after deadline: success is checked before disarming the guard.
 * 4. Zero thread leaks: uses a bounded, shared daemon scheduler across all handshakes.
 * 5. Deterministic testing: provides package-private clock and stage seams for injecting
 *    slow partial reads and post-read/final-stage expirations.
 */
public final class HandshakeDeadlineGuard implements AutoCloseable {

    private static final ScheduledThreadPoolExecutor WATCHDOG_SCHEDULER;
    static {
        ScheduledThreadPoolExecutor executor = new ScheduledThreadPoolExecutor(1, r -> {
            Thread t = new Thread(r, "HandshakeDeadlineWatchdog");
            t.setDaemon(true);
            return t;
        });
        executor.setRemoveOnCancelPolicy(true);
        WATCHDOG_SCHEDULER = executor;
    }

    private final Socket socket;
    private final long timeoutMillis;
    private final long deadlineNanos;
    private final ScheduledFuture<?> watchdogFuture;
    private final Object stateLock = new Object();
    private boolean disarmed = false;
    private boolean expired = false;
    private boolean closed = false;

    private final LongSupplier instanceClock;
    private final Consumer<String> instanceStageHook;

    // Scoped / thread-local test seams (affects ONLY the calling thread, no global mutation)
    static final ThreadLocal<LongSupplier> threadClock = new ThreadLocal<>();
    static final ThreadLocal<Consumer<String>> threadStageHook = new ThreadLocal<>();

    public HandshakeDeadlineGuard(Socket socket, long timeoutMillis) {
        this(socket, timeoutMillis, null, null);
    }

    HandshakeDeadlineGuard(Socket socket, long timeoutMillis, LongSupplier instanceClock, Consumer<String> instanceStageHook) {
        this.socket = Objects.requireNonNull(socket, "socket cannot be null");
        if (timeoutMillis <= 0) {
            throw new IllegalArgumentException("timeoutMillis phải > 0 (nhận được: " + timeoutMillis + ")");
        }
        this.timeoutMillis = timeoutMillis;
        this.instanceClock = instanceClock;
        this.instanceStageHook = instanceStageHook;

        long now = currentNanoTime();
        this.deadlineNanos = now + TimeUnit.MILLISECONDS.toNanos(timeoutMillis);

        // Schedule watchdog to close socket if deadline elapses while blocked on I/O
        this.watchdogFuture = WATCHDOG_SCHEDULER.schedule(this::onWatchdogExpiry, timeoutMillis, TimeUnit.MILLISECONDS);
    }

    static int getWatchdogQueueSize() {
        return WATCHDOG_SCHEDULER.getQueue().size();
    }

    private long currentNanoTime() {
        if (instanceClock != null) {
            return instanceClock.getAsLong();
        }
        LongSupplier tc = threadClock.get();
        if (tc != null) {
            return tc.getAsLong();
        }
        return System.nanoTime();
    }

    private Consumer<String> getStageHook() {
        if (instanceStageHook != null) {
            return instanceStageHook;
        }
        return threadStageHook.get();
    }

    private void onWatchdogExpiry() {
        boolean shouldClose = false;
        synchronized (stateLock) {
            if (!disarmed && !closed && !expired) {
                expired = true;
                closed = true;
                shouldClose = true;
            }
        }
        if (shouldClose) {
            try {
                socket.close();
            } catch (IOException ignored) {}
        }
    }

    /**
     * Checks the monotonic deadline at an explicit handshake lifecycle transition.
     *
     * @param stage descriptive name of the handshake transition point
     * @throws CryptoException if deadline has expired or socket is closed
     */
    public void checkDeadline(String stage) throws CryptoException {
        Consumer<String> hook = getStageHook();
        if (hook != null) {
            hook.accept(stage);
        }

        synchronized (stateLock) {
            if (disarmed) {
                return;
            }
            long now = currentNanoTime();
            if (now >= deadlineNanos || socket.isClosed() || expired || closed) {
                expired = true;
                closed = true;
                try {
                    socket.close();
                } catch (IOException ignored) {}
                throw new CryptoException("Thời hạn bắt tay mật mã (monotonic handshake deadline) đã hết (" +
                        timeoutMillis + "ms) tại giai đoạn: " + stage + ". Kết nối mạng đã bị đóng.");
            }
        }
    }

    /**
     * Returns remaining milliseconds before deadline expires.
     */
    public long getRemainingMillis() {
        long now = currentNanoTime();
        long remainingNanos = deadlineNanos - now;
        return Math.max(0, TimeUnit.NANOSECONDS.toMillis(remainingNanos));
    }

    /**
     * Updates socket SO_TIMEOUT based on remaining monotonic time before performing a read.
     */
    public void updateSocketReadTimeout() throws IOException {
        long remaining = getRemainingMillis();
        if (remaining <= 0) {
            close();
            throw new SocketTimeoutException("Thời hạn bắt tay mật mã đã hết: " + timeoutMillis + "ms.");
        }
        int remainingMillis = (int) Math.min(Integer.MAX_VALUE, Math.max(1, remaining));
        socket.setSoTimeout(remainingMillis);
    }

    /**
     * Disarms the watchdog guard ONLY upon a checked successful handshake transition.
     * Shared atomic state transition with expiry ensures watchdog never closes an established channel.
     *
     * @return true if successfully disarmed, false if expired or already closed
     */
    public boolean disarm() {
        synchronized (stateLock) {
            if (expired || closed) {
                return false;
            }
            long now = currentNanoTime();
            if (now >= deadlineNanos || socket.isClosed()) {
                expired = true;
                closed = true;
                try {
                    socket.close();
                } catch (IOException ignored) {}
                return false;
            }
            disarmed = true;
        }
        if (watchdogFuture != null) {
            watchdogFuture.cancel(false);
        }
        return true;
    }

    public boolean isDisarmed() {
        synchronized (stateLock) {
            return disarmed;
        }
    }

    public boolean isExpired() {
        synchronized (stateLock) {
            return expired;
        }
    }

    @Override
    public void close() {
        boolean shouldClose = false;
        synchronized (stateLock) {
            if (!closed) {
                closed = true;
                shouldClose = true;
            }
        }
        if (watchdogFuture != null) {
            watchdogFuture.cancel(false);
        }
        if (shouldClose) {
            try {
                socket.close();
            } catch (IOException ignored) {}
        }
    }
}
