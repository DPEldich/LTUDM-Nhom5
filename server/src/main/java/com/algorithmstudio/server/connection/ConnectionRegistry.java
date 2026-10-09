package com.algorithmstudio.server.connection;

import com.algorithmstudio.server.auth.UserPrincipal;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Thread-safe registry for active client connection sessions (PROTOCOL_V1 §1, §5.1, §6.1).
 *
 * Invariants:
 * 1. Bounded admission limit: rejects new connections when maxConnections is reached.
 * 2. Overcapacity rejection closes only the newly arrived connection without dropping existing ones.
 * 3. Session invalidation seam: allows invalidating other sessions for a user on password change.
 * 4. Graceful shutdown closes all registered connection channels, prevents late register/acquire,
 *    and ensures exactly-once release with nonnegative counters.
 */
public final class ConnectionRegistry {

    private final int maxConnections;
    private final AtomicInteger activeCount = new AtomicInteger(0);
    private final Map<UUID, ConnectionContext> activeSessions = new ConcurrentHashMap<>();
    private final AtomicBoolean closed = new AtomicBoolean(false);

    public ConnectionRegistry(int maxConnections) {
        if (maxConnections <= 0) {
            throw new IllegalArgumentException("maxConnections phải > 0: " + maxConnections);
        }
        this.maxConnections = maxConnections;
    }

    /**
     * Atomically reserves an admission slot before handshake.
     *
     * @return true if admitted; false if server is at max capacity or registry is closed
     */
    public boolean tryAcquireSlot() {
        if (closed.get()) {
            return false;
        }
        while (true) {
            if (closed.get()) {
                return false;
            }
            int current = activeCount.get();
            if (current >= maxConnections) {
                return false;
            }
            if (activeCount.compareAndSet(current, current + 1)) {
                if (closed.get()) {
                    releaseSlot();
                    return false;
                }
                return true;
            }
        }
    }

    /**
     * Releases an unestablished admission slot if handshake fails or is rejected.
     */
    public void releaseSlot() {
        activeCount.updateAndGet(c -> Math.max(0, c - 1));
    }

    /**
     * Registers an established session associated with a previously acquired slot.
     */
    public void registerSession(UUID sessionId, ConnectionContext context) {
        Objects.requireNonNull(sessionId, "sessionId cannot be null");
        Objects.requireNonNull(context, "context cannot be null");
        if (closed.get()) {
            context.closeQuietly();
            return;
        }
        activeSessions.put(sessionId, context);
        if (closed.get()) {
            activeSessions.remove(sessionId);
            context.closeQuietly();
        }
    }

    /**
     * Atomically tries to admit a new connection and register its session.
     *
     * @return true if admitted; false if server is at max capacity or closed
     */
    public boolean tryAcquire(UUID sessionId, ConnectionContext context) {
        if (!tryAcquireSlot()) {
            return false;
        }
        registerSession(sessionId, context);
        return true;
    }

    /**
     * Releases a connection from the registry with non-negative counter guarantee.
     */
    public void release(UUID sessionId) {
        if (sessionId == null) return;
        ConnectionContext removed = activeSessions.remove(sessionId);
        if (removed != null) {
            activeCount.updateAndGet(c -> Math.max(0, c - 1));
        }
    }

    public ConnectionContext get(UUID sessionId) {
        return activeSessions.get(sessionId);
    }

    public int getActiveCount() {
        return activeCount.get();
    }

    public List<ConnectionContext> getActiveSessions() {
        return new ArrayList<>(activeSessions.values());
    }

    public int getMaxConnections() {
        return maxConnections;
    }

    /**
     * Invalidation seam for future BE-06 password change:
     * Invalidates all OTHER active sessions belonging to the same user,
     * while retaining the current session where the password change occurred.
     *
     * @param userId authenticated user ID
     * @param currentSessionId session ID to retain
     * @return number of other sessions invalidated
     */
    public int invalidateOtherSessionsForUser(UUID userId, UUID currentSessionId) {
        Objects.requireNonNull(userId, "userId cannot be null");
        List<UUID> sessionsToClose = new ArrayList<>();

        for (Map.Entry<UUID, ConnectionContext> entry : activeSessions.entrySet()) {
            UUID sid = entry.getKey();
            if (sid.equals(currentSessionId)) {
                continue;
            }
            ConnectionContext ctx = entry.getValue();
            UserPrincipal principal = ctx.getPrincipal();
            if (principal != null && userId.equals(principal.getUserId())) {
                sessionsToClose.add(sid);
            }
        }

        int count = 0;
        for (UUID sid : sessionsToClose) {
            ConnectionContext ctx = activeSessions.remove(sid);
            if (ctx != null) {
                activeCount.updateAndGet(c -> Math.max(0, c - 1));
                ctx.closeQuietly();
                count++;
            }
        }
        return count;
    }

    /**
     * Closes all active connections and marks registry as permanently closed.
     */
    public void closeAll() {
        if (closed.compareAndSet(false, true)) {
            List<ConnectionContext> toClose = new ArrayList<>(activeSessions.values());
            activeSessions.clear();
            activeCount.set(0);
            for (ConnectionContext ctx : toClose) {
                ctx.closeQuietly();
            }
        }
    }

    public boolean isClosed() {
        return closed.get();
    }
}
