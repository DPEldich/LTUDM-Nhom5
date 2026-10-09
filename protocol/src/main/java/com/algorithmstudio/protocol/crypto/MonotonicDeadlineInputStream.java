package com.algorithmstudio.protocol.crypto;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

/**
 * FilterInputStream that enforces a strict MONOTONIC deadline across all socket read calls.
 * Unlike standard Socket SO_TIMEOUT which only bounds individual read operations, this stream
 * ensures the cumulative time spent across all partial reads and stalling periods cannot exceed
 * the specified deadline.
 *
 * When integrated with {@link HandshakeDeadlineGuard}, it shares the whole-handshake watchdog
 * and transition tracking.
 */
public final class MonotonicDeadlineInputStream extends FilterInputStream {

    private final HandshakeDeadlineGuard guard;
    private final Socket legacySocket;
    private final long legacyDeadlineNanos;
    private final long legacyTotalTimeoutMillis;

    public MonotonicDeadlineInputStream(InputStream in, HandshakeDeadlineGuard guard) {
        super(Objects.requireNonNull(in, "InputStream cannot be null"));
        this.guard = Objects.requireNonNull(guard, "HandshakeDeadlineGuard cannot be null");
        this.legacySocket = null;
        this.legacyDeadlineNanos = 0;
        this.legacyTotalTimeoutMillis = 0;
    }

    public MonotonicDeadlineInputStream(InputStream in, Socket socket, long timeoutMillis) {
        super(Objects.requireNonNull(in, "InputStream cannot be null"));
        this.legacySocket = Objects.requireNonNull(socket, "Socket cannot be null");
        if (timeoutMillis <= 0) {
            throw new IllegalArgumentException("timeoutMillis must be > 0 (got " + timeoutMillis + ")");
        }
        this.legacyTotalTimeoutMillis = timeoutMillis;
        this.legacyDeadlineNanos = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMillis);
        this.guard = null;
    }

    private void checkDeadlineAndUpdateSocketTimeout() throws IOException {
        if (guard != null) {
            guard.updateSocketReadTimeout();
            return;
        }

        long remainingNanos = legacyDeadlineNanos - System.nanoTime();
        if (remainingNanos <= 0) {
            closeSocketQuietly();
            throw new SocketTimeoutException("Thời hạn bắt tay mật mã (monotonic handshake deadline) đã hết: " +
                    legacyTotalTimeoutMillis + "ms. Kết nối socket đã bị đóng để bảo vệ tài nguyên.");
        }

        int remainingMillis = (int) Math.min(Integer.MAX_VALUE, Math.max(1, TimeUnit.NANOSECONDS.toMillis(remainingNanos)));
        legacySocket.setSoTimeout(remainingMillis);
    }

    private void closeSocketQuietly() {
        if (guard != null) {
            guard.close();
            return;
        }
        try {
            if (legacySocket != null) {
                legacySocket.close();
            }
        } catch (IOException ignored) {}
    }

    @Override
    public int read() throws IOException {
        checkDeadlineAndUpdateSocketTimeout();
        try {
            return super.read();
        } catch (SocketTimeoutException e) {
            closeSocketQuietly();
            throw e;
        }
    }

    @Override
    public int read(byte[] b, int off, int len) throws IOException {
        checkDeadlineAndUpdateSocketTimeout();
        try {
            return super.read(b, off, len);
        } catch (SocketTimeoutException e) {
            closeSocketQuietly();
            throw e;
        }
    }

    public long getRemainingMillis() {
        if (guard != null) {
            return guard.getRemainingMillis();
        }
        long remainingNanos = legacyDeadlineNanos - System.nanoTime();
        return Math.max(0, TimeUnit.NANOSECONDS.toMillis(remainingNanos));
    }

    @Override
    public void close() throws IOException {
        try {
            super.close();
        } finally {
            closeSocketQuietly();
        }
    }
}
