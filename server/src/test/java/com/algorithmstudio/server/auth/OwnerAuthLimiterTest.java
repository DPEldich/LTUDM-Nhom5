package com.algorithmstudio.server.auth;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class OwnerAuthLimiterTest {
    @Test void successfulLoginCannotResetTheAdmissionBudget() {
        AuthRateLimiter limiter = new AuthRateLimiter(2, 60_000, 3);
        for (int i = 0; i < 3; i++) {
            limiter.checkAllowed("valid-client");
            limiter.recordSuccess("valid-client");
        }
        assertThrows(AuthException.class, () -> limiter.checkAllowed("valid-client"),
                "Knowing valid credentials must not bypass the finite expensive-auth attempt budget");
    }
    @Test void admissionLimitsAttemptsEvenWithoutFailedLoginCallbacks() {
        AuthRateLimiter limiter = new AuthRateLimiter(2, 60_000, 3);
        for (int i = 0; i < 3; i++) limiter.checkAllowed("one-client");
        assertThrows(AuthException.class, () -> limiter.checkAllowed("one-client"),
                "Register and successful login attempts must still consume a bounded admission budget");
    }

    @Test void capacityCannotEvictAnActiveBlockedClientToAdmitNewKeys() {
        AuthRateLimiter limiter = new AuthRateLimiter(1, 60_000, 1);
        limiter.checkAllowed("blocked-client");
        limiter.recordFailure("blocked-client");
        assertThrows(AuthException.class, () -> limiter.checkAllowed("new-client"),
                "Full capacity must fail closed rather than forget an active client's limit");
        assertThrows(AuthException.class, () -> limiter.checkAllowed("blocked-client"));
        assertEquals(1, limiter.getTrackedCount());
    }
}
