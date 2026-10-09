package com.algorithmstudio.server.auth;

import com.algorithmstudio.protocol.error.ErrorCode;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;

/**
 * Bounded expiring rate limiter for authentication operations (PROTOCOL_V1 §5.2, §6).
 *
 * Invariants:
 * 1. Finite capacity: bounds maximum tracked keys (default 1,000) to prevent memory exhaustion attacks.
 * 2. Finite fixed window: fixed-duration window (default 60,000 ms / 1 minute) with expiring attempt buckets.
 *    Resets attempt and failure counters when monotonic elapsed time exceeds the fixed window duration.
 *    Uses monotonic elapsed nanoseconds converted to consistent milliseconds (System.nanoTime),
 *    preventing backward or forward wall-clock manipulation attacks (NTP skew, daylight saving, manual tampering).
 * 3. Client address / connection keying: tracks per connection/address rather than raw usernames,
 *    preventing unbounded map growth or rate limiter bypass by attackers generating infinite usernames.
 * 4. Separate attempt budget from failure counter: checkAllowed atomically reserves an attempt count
 *    for every authentication request (register, login, password change).
 * 5. Success reset policy: successful authentications reset the failed-login counter, but NEVER reset
 *    the finite expensive-auth attempt admission budget.
 * 6. Record failure non-double counting: recordFailure increments failureCount without double-counting attemptCount.
 * 7. Bounded global admission budget: enforces an aggregate limit per fixed window across all addresses (default 2,000)
 *    so distributed clients cannot monopolize PBKDF hashing capacity under per-address quotas.
 * 8. Capacity safety (fail-closed): when active tracked capacity is full, new keys are rejected immediately
 *    with ErrorCode.RESOURCE_LIMIT rather than evicting active blocked clients.
 * 9. Inline bounded cleanup: purges expired entries to maintain exact capacity bounds without background threads.
 */
public final class AuthRateLimiter {

    public static final int DEFAULT_MAX_CAPACITY = 1000;
    public static final long DEFAULT_WINDOW_MS = 60_000L; // 1 minute
    public static final int DEFAULT_MAX_ATTEMPTS = 10;
    public static final int DEFAULT_MAX_GLOBAL_ATTEMPTS = 2000;

    private static final LongSupplier MONOTONIC_CLOCK = () -> TimeUnit.NANOSECONDS.toMillis(System.nanoTime());

    private final int maxCapacity;
    private final long windowMs;
    private final int maxAttempts;
    private final int maxGlobalAttempts;
    private final LongSupplier clock;

    private final Map<String, AttemptTracker> trackers = new HashMap<>();
    private long globalWindowStartTime;
    private int globalAttemptsCount;

    public AuthRateLimiter() {
        this(DEFAULT_MAX_CAPACITY, DEFAULT_WINDOW_MS, DEFAULT_MAX_ATTEMPTS, DEFAULT_MAX_GLOBAL_ATTEMPTS, MONOTONIC_CLOCK);
    }

    public AuthRateLimiter(int maxCapacity, long windowMs, int maxAttempts) {
        this(maxCapacity, windowMs, maxAttempts, calculateSafeGlobalBudget(maxCapacity, maxAttempts), MONOTONIC_CLOCK);
    }

    public AuthRateLimiter(int maxCapacity, long windowMs, int maxAttempts, int maxGlobalAttempts) {
        this(maxCapacity, windowMs, maxAttempts, maxGlobalAttempts, MONOTONIC_CLOCK);
    }

    public AuthRateLimiter(int maxCapacity, long windowMs, int maxAttempts, int maxGlobalAttempts, LongSupplier clock) {
        if (maxCapacity <= 0 || maxCapacity > 100_000) {
            throw new IllegalArgumentException("maxCapacity phải nằm trong khoảng 1 đến 100,000: " + maxCapacity);
        }
        if (windowMs <= 0 || windowMs > 86_400_000L) {
            throw new IllegalArgumentException("windowMs phải nằm trong khoảng 1 đến 86,400,000 ms: " + windowMs);
        }
        if (maxAttempts <= 0 || maxAttempts > 10_000) {
            throw new IllegalArgumentException("maxAttempts phải nằm trong khoảng 1 đến 10,000: " + maxAttempts);
        }
        if (maxGlobalAttempts <= 0 || maxGlobalAttempts > 1_000_000) {
            throw new IllegalArgumentException("maxGlobalAttempts phải nằm trong khoảng 1 đến 1,000,000: " + maxGlobalAttempts);
        }

        this.maxCapacity = maxCapacity;
        this.windowMs = windowMs;
        this.maxAttempts = maxAttempts;
        this.maxGlobalAttempts = maxGlobalAttempts;
        this.clock = Objects.requireNonNull(clock, "clock cannot be null");
        this.globalWindowStartTime = clock.getAsLong();
        this.globalAttemptsCount = 0;
    }

    private static int calculateSafeGlobalBudget(int capacity, int attempts) {
        if (capacity <= 0 || attempts <= 0) {
            return DEFAULT_MAX_GLOBAL_ATTEMPTS;
        }
        long product = (long) capacity * (long) attempts;
        if (product <= 0 || product > 1_000_000L) {
            return 1_000_000;
        }
        return (int) Math.max(100L, product);
    }

    /**
     * Atomically checks and reserves an admission attempt for the client key.
     * Enforces per-client attempt quota, per-client failure quota, capacity limit, and global budget.
     *
     * @param clientKey identifier for the client (IP address or session ID)
     * @throws AuthException with ErrorCode.RESOURCE_LIMIT if any rate limit or capacity bound is exceeded
     */
    public synchronized void checkAllowed(String clientKey) {
        Objects.requireNonNull(clientKey, "clientKey cannot be null");
        long now = clock.getAsLong();
        pruneExpiredEntries(now);
        advanceGlobalWindowIfNecessary(now);

        // Check bounded global admission budget
        if (globalAttemptsCount >= maxGlobalAttempts) {
            throw new AuthException(
                    ErrorCode.RESOURCE_LIMIT,
                    "Máy chủ đang bận xử lý lưu lượng xác thực tối đa toàn cục. Vui lòng thử lại sau.",
                    null,
                    false
            );
        }

        AttemptTracker tracker = trackers.get(clientKey);
        if (tracker == null) {
            // New client key arriving when capacity is full: fail closed, never evict active blocked clients
            if (trackers.size() >= maxCapacity) {
                throw new AuthException(
                        ErrorCode.RESOURCE_LIMIT,
                        "Máy chủ đang bận xử lý lưu lượng xác thực tối đa. Vui lòng thử lại sau.",
                        null,
                        false
                );
            }
            if (1 > maxAttempts) {
                throw new AuthException(
                        ErrorCode.RESOURCE_LIMIT,
                        "Đã vượt quá số lần thử đăng nhập/đăng ký cho phép (" + maxAttempts +
                                " lần trong " + (windowMs / 1000) + "s). Vui lòng thử lại sau.",
                        null,
                        false
                );
            }
            globalAttemptsCount++;
            trackers.put(clientKey, new AttemptTracker(now, 1, 0));
            return;
        }

        if (now - tracker.windowStartTime > windowMs) {
            tracker.windowStartTime = now;
            tracker.attemptCount = 1;
            tracker.failureCount = 0;
            globalAttemptsCount++;
            return;
        }

        if (tracker.attemptCount >= maxAttempts || tracker.failureCount >= maxAttempts) {
            throw new AuthException(
                    ErrorCode.RESOURCE_LIMIT,
                    "Đã vượt quá số lần thử đăng nhập/đăng ký cho phép (" + maxAttempts +
                            " lần trong " + (windowMs / 1000) + "s). Vui lòng thử lại sau.",
                    null,
                    false
            );
        }

        tracker.attemptCount++;
        globalAttemptsCount++;
    }

    /**
     * Records a failed authentication attempt for the client key.
     * Invariant: Increments failure counter only; does NOT double-count the reserved attempt budget.
     *
     * @param clientKey identifier for the client
     */
    public synchronized void recordFailure(String clientKey) {
        Objects.requireNonNull(clientKey, "clientKey cannot be null");
        long now = clock.getAsLong();
        pruneExpiredEntries(now);

        AttemptTracker tracker = trackers.get(clientKey);
        if (tracker == null) {
            if (trackers.size() < maxCapacity) {
                trackers.put(clientKey, new AttemptTracker(now, 0, 1));
            }
            return;
        }

        if (now - tracker.windowStartTime > windowMs) {
            tracker.windowStartTime = now;
            tracker.attemptCount = 0;
            tracker.failureCount = 1;
        } else {
            tracker.failureCount++;
        }
    }

    /**
     * Resets failed-login count upon successful authentication.
     * Invariant: NEVER resets or clears the finite expensive-auth attempt admission budget.
     *
     * @param clientKey identifier for the client
     */
    public synchronized void recordSuccess(String clientKey) {
        if (clientKey == null) return;
        AttemptTracker tracker = trackers.get(clientKey);
        if (tracker != null) {
            tracker.failureCount = 0;
        }
    }

    public synchronized int getTrackedCount() {
        return trackers.size();
    }

    public synchronized int getGlobalAttemptsCount() {
        return globalAttemptsCount;
    }

    public int getMaxCapacity() {
        return maxCapacity;
    }

    public long getWindowMs() {
        return windowMs;
    }

    public int getMaxAttempts() {
        return maxAttempts;
    }

    public int getMaxFailedAttempts() {
        return maxAttempts;
    }

    public int getMaxGlobalAttempts() {
        return maxGlobalAttempts;
    }

    public synchronized void clear() {
        trackers.clear();
        globalAttemptsCount = 0;
    }

    private void pruneExpiredEntries(long now) {
        trackers.entrySet().removeIf(entry -> (now - entry.getValue().windowStartTime) > windowMs);
    }

    private void advanceGlobalWindowIfNecessary(long now) {
        if (now - globalWindowStartTime > windowMs) {
            globalWindowStartTime = now;
            globalAttemptsCount = 0;
        }
    }

    private static final class AttemptTracker {
        long windowStartTime;
        int attemptCount;
        int failureCount;

        AttemptTracker(long windowStartTime, int initialAttempts, int initialFailures) {
            this.windowStartTime = windowStartTime;
            this.attemptCount = initialAttempts;
            this.failureCount = initialFailures;
        }
    }
}
