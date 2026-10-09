package com.algorithmstudio.server.connection;

import com.algorithmstudio.protocol.crypto.EncryptedChannel;
import com.algorithmstudio.server.auth.UserPrincipal;

import java.io.IOException;
import java.net.Socket;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

/**
 * State and context associated with an individual client connection session (PROTOCOL_V1 §1, §4.3).
 *
 * Invariants:
 * 1. Each connection has its own independent session identity and principal.
 * 2. Principal can only be mutated by trusted server authentication handlers; cleared on close and cannot be resurrected.
 * 3. Exactly one in-flight RPC is permitted per connection.
 * 4. Close and lifecycle installation are mutually atomic under contextLock (no zombie lifecycle installs).
 * 5. Active compute Future is tracked so EOF/disconnect immediately triggers cancellation.
 */
public final class ConnectionContext {

    private final UUID sessionId;
    private final EncryptedChannel channel;
    private final Socket socket;
    private final long connectedAtNanos;

    private final Object contextLock = new Object();
    private final AtomicReference<UserPrincipal> principal = new AtomicReference<>(null);
    private final AtomicReference<RequestLifecycle> currentRequest = new AtomicReference<>(null);
    private final AtomicLong requestGenerationCounter = new AtomicLong(0);
    private final AtomicBoolean closed = new AtomicBoolean(false);
    private final AtomicBoolean closeAfterResponse = new AtomicBoolean(false);

    public ConnectionContext(UUID sessionId, EncryptedChannel channel, Socket socket) {
        this.sessionId = Objects.requireNonNull(sessionId, "sessionId cannot be null");
        this.channel = Objects.requireNonNull(channel, "channel cannot be null");
        this.socket = Objects.requireNonNull(socket, "socket cannot be null");
        this.connectedAtNanos = System.nanoTime();
    }

    public UUID getSessionId() {
        return sessionId;
    }

    public EncryptedChannel getChannel() {
        return channel;
    }

    public Socket getSocket() {
        return socket;
    }

    public long getConnectedAtNanos() {
        return connectedAtNanos;
    }

    public UserPrincipal getPrincipal() {
        return principal.get();
    }

    public void setPrincipal(UserPrincipal userPrincipal) {
        synchronized (contextLock) {
            if (closed.get() || closeAfterResponse.get()) {
                return; // Forbid resurrection after connection is closed or flagged for closure
            }
            this.principal.set(userPrincipal);
        }
    }

    /**
     * Atomically attempts to bind the user principal to this connection context.
     * Rejects binding if context is closed, flagged for post-response closure, or active request is cancelled/expired.
     *
     * @param userPrincipal principal to bind
     * @return true if successfully bound; false otherwise
     */
    public boolean tryBindPrincipal(UserPrincipal userPrincipal) {
        synchronized (contextLock) {
            if (closed.get() || closeAfterResponse.get()) {
                return false;
            }
            RequestLifecycle req = currentRequest.get();
            if (req != null && (req.isCancelled() || System.nanoTime() > req.getDeadlineNanos())) {
                return false;
            }
            this.principal.set(userPrincipal);
            return true;
        }
    }

    public void clearPrincipal() {
        this.principal.set(null);
    }

    public boolean isAuthenticated() {
        return principal.get() != null;
    }

    public boolean isClosed() {
        return closed.get();
    }

    public void requestCloseAfterResponse() {
        closeAfterResponse.set(true);
    }

    public boolean isCloseAfterResponse() {
        return closeAfterResponse.get();
    }

    /**
     * Atomically initiates an RPC request lifecycle if no active request is currently in flight.
     * Invariant: Refuses admission if connection is closed or flagged for post-response closure.
     *
     * @return the newly installed RequestLifecycle, or null if pipelining is violated, connection is closed, or closing
     */
    public RequestLifecycle tryBeginRpc(String requestId, long deadlineNanos) {
        synchronized (contextLock) {
            if (closed.get() || closeAfterResponse.get()) {
                return null;
            }
            RequestLifecycle existing = currentRequest.get();
            if (existing != null) {
                return null; // The delivery owner releases admission only after its write finishes.
            }
            long gen = requestGenerationCounter.incrementAndGet();
            RequestLifecycle lifecycle = new RequestLifecycle(requestId, gen, deadlineNanos);
            currentRequest.set(lifecycle);
            return lifecycle;
        }
    }

    public boolean tryBeginRpc() {
        return tryBeginRpc("legacy-" + System.nanoTime(), Long.MAX_VALUE) != null;
    }

    public void endRpc(RequestLifecycle lifecycle) {
        if (lifecycle == null) return;
        lifecycle.markCompleted();
        synchronized (contextLock) {
            if (currentRequest.get() == lifecycle) {
                currentRequest.set(null);
                contextLock.notifyAll();
            }
        }
    }

    public void endRpc() {
        RequestLifecycle req;
        synchronized (contextLock) {
            req = currentRequest.getAndSet(null);
            contextLock.notifyAll();
        }
        if (req != null) {
            req.markCompleted();
        }
    }

    public boolean hasInFlightRpc() {
        synchronized (contextLock) {
            if (closed.get()) return false;
            RequestLifecycle req = currentRequest.get();
            return req != null;
        }
    }

    /**
     * A peer can receive the last response byte before the writer releases admission.
     * Wait only for that delivery handoff; an ACTIVE request still rejects pipelining.
     * The wait releases contextLock so disconnect/shutdown can cancel the request.
     */
    public boolean awaitDeliveryHandoff(long timeoutMs) throws InterruptedException {
        long deadline = System.nanoTime() + java.util.concurrent.TimeUnit.MILLISECONDS.toNanos(timeoutMs);
        synchronized (contextLock) {
            if (closed.get() || closeAfterResponse.get()) {
                return false;
            }
            while (!closed.get() && !closeAfterResponse.get() && currentRequest.get() != null) {
                if (currentRequest.get().getState() == RequestLifecycle.State.ACTIVE) return false;
                long remaining = deadline - System.nanoTime();
                if (remaining <= 0) return false;
                java.util.concurrent.TimeUnit.NANOSECONDS.timedWait(contextLock, remaining);
            }
            return !closed.get() && !closeAfterResponse.get();
        }
    }

    public RequestLifecycle getCurrentRequest() {
        return currentRequest.get();
    }

    public boolean cancelActiveCompute() {
        RequestLifecycle req;
        synchronized (contextLock) {
            req = currentRequest.get();
        }
        if (req != null) {
            req.cancel();
            return true;
        }
        return false;
    }

    public void setActiveComputeTask(Future<?> future) {
        RequestLifecycle req = currentRequest.get();
        if (req != null) {
            req.setComputeFuture(future);
        }
    }

    public void closeQuietly() {
        RequestLifecycle reqToCancel = null;
        synchronized (contextLock) {
            if (!closed.compareAndSet(false, true)) {
                return;
            }
            principal.set(null);
            reqToCancel = currentRequest.get();
            contextLock.notifyAll();
        }
        if (reqToCancel != null) {
            reqToCancel.cancel();
        }
        try {
            channel.close();
        } catch (IOException ignored) {}
        try {
            socket.close();
        } catch (IOException ignored) {}
    }

    @Override
    public String toString() {
        return "ConnectionContext[sessionId=" + sessionId +
                ", authenticated=" + isAuthenticated() +
                ", principal=" + (principal.get() != null ? principal.get().getUsername() : "none") +
                ", inFlight=" + hasInFlightRpc() + "]";
    }
}
