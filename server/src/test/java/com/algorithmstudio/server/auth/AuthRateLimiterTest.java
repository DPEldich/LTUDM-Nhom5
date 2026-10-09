package com.algorithmstudio.server.auth;

import com.algorithmstudio.protocol.error.ErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

public class AuthRateLimiterTest {

    @Test
    @DisplayName("Normal requests within rate limit are allowed")
    void testNormalRequestsAllowed() {
        AuthRateLimiter limiter = new AuthRateLimiter(100, 60_000L, 5);

        assertDoesNotThrow(() -> limiter.checkAllowed("127.0.0.1"));
        limiter.recordFailure("127.0.0.1");
        assertDoesNotThrow(() -> limiter.checkAllowed("127.0.0.1"));
    }

    @Test
    @DisplayName("Exceeding max failed attempts triggers fast RESOURCE_LIMIT rejection")
    void testExceedingMaxFailuresRejectsWithResourceLimit() {
        AuthRateLimiter limiter = new AuthRateLimiter(100, 60_000L, 3);

        limiter.checkAllowed("192.168.1.50");
        limiter.recordFailure("192.168.1.50");
        limiter.checkAllowed("192.168.1.50");
        limiter.recordFailure("192.168.1.50");
        limiter.checkAllowed("192.168.1.50");
        limiter.recordFailure("192.168.1.50"); // 3rd failure

        AuthException ex = assertThrows(AuthException.class, () -> limiter.checkAllowed("192.168.1.50"));
        assertEquals(ErrorCode.RESOURCE_LIMIT, ex.getErrorCode());
        assertFalse(ex.isRetryable());
        assertTrue(ex.getMessage().contains("Đã vượt quá số lần thử"));

        // Different client is still allowed
        assertDoesNotThrow(() -> limiter.checkAllowed("192.168.1.51"));
    }

    @Test
    @DisplayName("Successful login resets failure counter but NEVER resets attempt admission budget")
    void testSuccessResetsFailureCounter() {
        AuthRateLimiter limiter = new AuthRateLimiter(100, 60_000L, 5);

        // 2 failed attempts
        limiter.checkAllowed("10.0.0.1");
        limiter.recordFailure("10.0.0.1");
        limiter.checkAllowed("10.0.0.1");
        limiter.recordFailure("10.0.0.1");

        // 3rd attempt succeeds: resets failure count, but attemptCount stays at 3
        limiter.checkAllowed("10.0.0.1");
        limiter.recordSuccess("10.0.0.1");

        // 4th and 5th attempts are allowed within attempt budget of 5
        assertDoesNotThrow(() -> limiter.checkAllowed("10.0.0.1"));
        assertDoesNotThrow(() -> limiter.checkAllowed("10.0.0.1"));

        // 6th attempt exceeds the attempt budget (5) -> fails with RESOURCE_LIMIT
        assertThrows(AuthException.class, () -> limiter.checkAllowed("10.0.0.1"),
                "Attempt admission budget must not be bypassed by successful login");
    }

    @Test
    @DisplayName("Capacity is bounded to prevent memory exhaustion under spoofing attack")
    void testBoundedCapacityUnderLoad() {
        int maxCapacity = 50;
        AuthRateLimiter limiter = new AuthRateLimiter(maxCapacity, 60_000L, 5);

        // Record failures for 100 distinct client keys
        for (int i = 0; i < 100; i++) {
            limiter.recordFailure("client-" + i);
        }

        // Bounded capacity must never exceed maxCapacity
        assertTrue(limiter.getTrackedCount() <= maxCapacity,
                "Tracked entries (" + limiter.getTrackedCount() + ") must not exceed max capacity (" + maxCapacity + ")");
    }

    @Test
    @DisplayName("Injected monotonic clock enables deterministic window expiry without sleep")
    void testInjectedClockExpiry() {
        AtomicLong simulatedTime = new AtomicLong(10_000L);
        AuthRateLimiter limiter = new AuthRateLimiter(10, 60_000L, 2, 100, simulatedTime::get);

        limiter.checkAllowed("clock-client");
        limiter.checkAllowed("clock-client");
        assertThrows(AuthException.class, () -> limiter.checkAllowed("clock-client"));

        // Advance simulated time past 60s window
        simulatedTime.addAndGet(61_000L);

        // Client is allowed again
        assertDoesNotThrow(() -> limiter.checkAllowed("clock-client"));
    }

    @Test
    @DisplayName("Bounded global admission budget prevents distributed address exhaustion attacks")
    void testGlobalAdmissionBudget() {
        int maxGlobal = 5;
        AuthRateLimiter limiter = new AuthRateLimiter(50, 60_000L, 3, maxGlobal);

        // 5 distinct addresses consume global budget
        for (int i = 1; i <= maxGlobal; i++) {
            final int id = i;
            assertDoesNotThrow(() -> limiter.checkAllowed("distinct-ip-" + id));
        }

        // 6th distinct address is rejected by global budget
        AuthException ex = assertThrows(AuthException.class, () -> limiter.checkAllowed("distinct-ip-overflow"));
        assertEquals(ErrorCode.RESOURCE_LIMIT, ex.getErrorCode());
        assertTrue(ex.getMessage().contains("toàn cục"));
    }

    @Test
    @DisplayName("Small 2-worker concurrency enforces atomic reservation and strict capacity bounds")
    void testSmallConcurrencyCapacityAndAdmission() throws Exception {
        int capacity = 20;
        int maxAttempts = 10;
        AuthRateLimiter limiter = new AuthRateLimiter(capacity, 60_000L, maxAttempts);

        int workers = 2;
        int totalRequests = 40;
        ExecutorService pool = Executors.newFixedThreadPool(workers);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(workers);
        AtomicInteger successfulAdmissions = new AtomicInteger(0);
        AtomicInteger rejectedAdmissions = new AtomicInteger(0);

        for (int w = 0; w < workers; w++) {
            final int workerId = w;
            pool.submit(() -> {
                try {
                    startLatch.await();
                    for (int i = 0; i < totalRequests / workers; i++) {
                        String key = "worker-" + workerId + "-key-" + i;
                        try {
                            limiter.checkAllowed(key);
                            successfulAdmissions.incrementAndGet();
                        } catch (AuthException ae) {
                            rejectedAdmissions.incrementAndGet();
                        }
                    }
                } catch (InterruptedException ignored) {
                } finally {
                    doneLatch.countDown();
                }
            });
        }

        startLatch.countDown();
        assertTrue(doneLatch.await(5, TimeUnit.SECONDS));
        pool.shutdown();

        // Exact capacity bound is maintained: tracked count never exceeds capacity (20)
        assertTrue(limiter.getTrackedCount() <= capacity,
                "Tracked count (" + limiter.getTrackedCount() + ") must be <= capacity (" + capacity + ")");
        assertEquals(totalRequests, successfulAdmissions.get() + rejectedAdmissions.get());
    }

    @Test
    @DisplayName("Default constructor wires DEFAULT_MAX_GLOBAL_ATTEMPTS (2000) and standard parameters")
    void testDefaultConstructorWiresConstantsAndMonotonicClock() {
        AuthRateLimiter limiter = new AuthRateLimiter();
        assertEquals(AuthRateLimiter.DEFAULT_MAX_CAPACITY, limiter.getMaxCapacity());
        assertEquals(AuthRateLimiter.DEFAULT_WINDOW_MS, limiter.getWindowMs());
        assertEquals(AuthRateLimiter.DEFAULT_MAX_ATTEMPTS, limiter.getMaxAttempts());
        assertEquals(AuthRateLimiter.DEFAULT_MAX_GLOBAL_ATTEMPTS, limiter.getMaxGlobalAttempts());
        assertEquals(2000, limiter.getMaxGlobalAttempts(), "Default global budget must be exactly 2000");
    }

    @Test
    @DisplayName("Constructor parameter guards enforce strict bounds and prevent arithmetic overflow")
    void testConstructorParameterBoundsAndOverflowProtection() {
        assertThrows(IllegalArgumentException.class, () -> new AuthRateLimiter(0, 60_000L, 5));
        assertThrows(IllegalArgumentException.class, () -> new AuthRateLimiter(100_001, 60_000L, 5));
        assertThrows(IllegalArgumentException.class, () -> new AuthRateLimiter(10, 0L, 5));
        assertThrows(IllegalArgumentException.class, () -> new AuthRateLimiter(10, 86_400_001L, 5));
        assertThrows(IllegalArgumentException.class, () -> new AuthRateLimiter(10, 60_000L, 0));
        assertThrows(IllegalArgumentException.class, () -> new AuthRateLimiter(10, 60_000L, 10_001));
        assertThrows(IllegalArgumentException.class, () -> new AuthRateLimiter(10, 60_000L, 5, 0));
        assertThrows(IllegalArgumentException.class, () -> new AuthRateLimiter(10, 60_000L, 5, 1_000_001));

        // 3-arg constructor safely clamps high product without integer overflow
        AuthRateLimiter highLimiter = new AuthRateLimiter(50_000, 60_000L, 5_000);
        assertTrue(highLimiter.getMaxGlobalAttempts() <= 1_000_000, "Global budget must be clamped safely");
    }

    @Test
    @DisplayName("Monotonic window rollover resets both per-client and global attempt budgets")
    void testMonotonicWindowRolloverForPerClientAndGlobalBudget() {
        AtomicLong monotonicTime = new AtomicLong(1_000_000L);
        int maxAttempts = 2;
        int maxGlobal = 3;
        AuthRateLimiter limiter = new AuthRateLimiter(10, 60_000L, maxAttempts, maxGlobal, monotonicTime::get);

        // Consume per-client and global quota
        limiter.checkAllowed("client-A");
        limiter.checkAllowed("client-A");
        assertThrows(AuthException.class, () -> limiter.checkAllowed("client-A"), "Per-client budget exhausted");

        limiter.checkAllowed("client-B");
        assertThrows(AuthException.class, () -> limiter.checkAllowed("client-C"), "Global budget exhausted");

        // Advance monotonic clock past 60s window
        monotonicTime.addAndGet(60_001L);

        // After window rollover, both client-A and client-C are admitted
        assertDoesNotThrow(() -> limiter.checkAllowed("client-A"));
        assertDoesNotThrow(() -> limiter.checkAllowed("client-C"));
    }

    @Test
    @DisplayName("2-worker concurrent admission on the same address strictly enforces attempt quota without race condition")
    void testPerAddressConcurrencyWithTwoWorkers() throws Exception {
        int maxAttempts = 10;
        AuthRateLimiter limiter = new AuthRateLimiter(50, 60_000L, maxAttempts);

        int workers = 2;
        int totalRequests = 30; // 30 requests contending for 10 permits
        ExecutorService pool = Executors.newFixedThreadPool(workers);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(workers);
        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger rejectedCount = new AtomicInteger(0);

        String sharedClientKey = "192.168.1.100";

        for (int w = 0; w < workers; w++) {
            pool.submit(() -> {
                try {
                    startLatch.await();
                    for (int i = 0; i < totalRequests / workers; i++) {
                        try {
                            limiter.checkAllowed(sharedClientKey);
                            successCount.incrementAndGet();
                        } catch (AuthException ae) {
                            if (ae.getErrorCode() == ErrorCode.RESOURCE_LIMIT) {
                                rejectedCount.incrementAndGet();
                            }
                        }
                    }
                } catch (InterruptedException ignored) {
                } finally {
                    doneLatch.countDown();
                }
            });
        }

        startLatch.countDown();
        assertTrue(doneLatch.await(5, TimeUnit.SECONDS));
        pool.shutdown();

        assertEquals(maxAttempts, successCount.get(), "Exactly maxAttempts (10) must succeed under race");
        assertEquals(totalRequests - maxAttempts, rejectedCount.get(), "Remaining requests must be rejected");
    }
}

