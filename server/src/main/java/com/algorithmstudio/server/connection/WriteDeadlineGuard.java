package com.algorithmstudio.server.connection;

import com.algorithmstudio.protocol.crypto.CryptoException;
import com.algorithmstudio.protocol.crypto.EncryptedChannel;

import java.io.IOException;
import java.util.Objects;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * Bounds socket writes with a monotonic deadline guard and atomic disarm (PROTOCOL_V1 §5.2).
 *
 * Modeled after HandshakeDeadlineGuard principles:
 * 1. Closes the channel if a write hangs beyond timeoutMs, interrupting blocked peer writes.
 * 2. Shared atomic stateLock transition with expiry ensures watchdog never closes subsequent healthy RPCs.
 * 3. Never blocks the scheduler thread.
 * 4. Verifies monotonic deadline at disarm/finish before allowing subsequent RPC execution.
 */
public final class WriteDeadlineGuard implements AutoCloseable {

    private final EncryptedChannel channel;
    private final ScheduledFuture<?> watchdog;
    private final long deadlineNanos;
    private final Object stateLock = new Object();
    private boolean disarmed = false;
    private boolean expired = false;
    private boolean closed = false;

    public WriteDeadlineGuard(EncryptedChannel channel, ScheduledExecutorService scheduler, long timeoutMs) {
        this.channel = Objects.requireNonNull(channel, "channel cannot be null");
        Objects.requireNonNull(scheduler, "scheduler cannot be null");
        this.deadlineNanos = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs);

        this.watchdog = scheduler.schedule(this::onWatchdogExpiry, timeoutMs, TimeUnit.MILLISECONDS);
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
                channel.close();
            } catch (IOException ignored) {}
        }
    }

    /**
     * Atomically disarms the write watchdog guard.
     *
     * @return true if successfully disarmed within monotonic deadline; false if expired, closed, or deadline elapsed.
     */
    public boolean disarm() {
        boolean shouldClose = false;
        synchronized (stateLock) {
            if (expired || closed) {
                return false;
            }
            long now = System.nanoTime();
            if (now >= deadlineNanos || !channel.isOpen()) {
                expired = true;
                closed = true;
                shouldClose = true;
            } else {
                disarmed = true;
            }
        }
        if (shouldClose) {
            try {
                channel.close();
            } catch (IOException ignored) {}
            return false;
        }
        if (watchdog != null) {
            watchdog.cancel(false);
        }
        return true;
    }

    @Override
    public void close() {
        disarm();
    }

    public static void writeGuarded(EncryptedChannel channel, byte[] data, ScheduledExecutorService scheduler, long timeoutMs)
            throws IOException, CryptoException {
        WriteDeadlineGuard guard = new WriteDeadlineGuard(channel, scheduler, timeoutMs);
        try {
            channel.write(data);
        } finally {
            if (!guard.disarm()) {
                throw new IOException("Thời hạn ghi kênh bảo mật (write deadline) đã hết hoặc kênh bị đóng.");
            }
        }
    }
}
