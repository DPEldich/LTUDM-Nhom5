package com.algorithmstudio.server.auth;

import com.algorithmstudio.protocol.error.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

class EmailOtpStoreTest {

    private EmailOtpStore otpStore;
    private UUID userId;
    private UUID sessionId;
    private AtomicLong fakeClockMillis;

    @BeforeEach
    void setUp() {
        fakeClockMillis = new AtomicLong(1_000_000_000L);
        otpStore = new EmailOtpStore(fakeClockMillis::get);
        userId = UUID.randomUUID();
        sessionId = UUID.randomUUID();
    }

    @Test
    void testCreateOtpGeneratesSixAsciiDigits() {
        String code = otpStore.createOtp(userId, sessionId, EmailOtpStore.OtpPurpose.PASSWORD_CHANGE, "user@example.com");
        assertNotNull(code);
        assertEquals(6, code.length());
        assertTrue(code.matches("^[0-9]{6}$"), "Code must consist of 6 ASCII digits");
    }

    @Test
    void testVerifyOtpSuccess() {
        String code = otpStore.createOtp(userId, sessionId, EmailOtpStore.OtpPurpose.PASSWORD_CHANGE, "user@example.com");
        assertDoesNotThrow(() -> otpStore.verifyOtp(userId, sessionId, EmailOtpStore.OtpPurpose.PASSWORD_CHANGE, code));
    }

    @Test
    void testVerifyOtpDifferentSessionFails() {
        String code = otpStore.createOtp(userId, sessionId, EmailOtpStore.OtpPurpose.PASSWORD_CHANGE, "user@example.com");
        UUID otherSession = UUID.randomUUID();
        AuthException ex = assertThrows(AuthException.class,
                () -> otpStore.verifyOtp(userId, otherSession, EmailOtpStore.OtpPurpose.PASSWORD_CHANGE, code));
        assertEquals(ErrorCode.VALIDATION_FAILED, ex.getErrorCode());
    }

    @Test
    void testVerifyOtpWrongPurposeFails() {
        String code = otpStore.createOtp(userId, sessionId, EmailOtpStore.OtpPurpose.LINK_EMAIL, "user@example.com");
        AuthException ex = assertThrows(AuthException.class,
                () -> otpStore.verifyOtp(userId, sessionId, EmailOtpStore.OtpPurpose.PASSWORD_CHANGE, code));
        assertEquals(ErrorCode.VALIDATION_FAILED, ex.getErrorCode());
    }

    @Test
    void testVerifyOtpWrongCodeIncrementsFailuresUntilMax() {
        String code = otpStore.createOtp(userId, sessionId, EmailOtpStore.OtpPurpose.PASSWORD_CHANGE, "user@example.com");
        String wrongCode = code.equals("000000") ? "111111" : "000000";

        for (int i = 0; i < 4; i++) {
            AuthException ex = assertThrows(AuthException.class,
                    () -> otpStore.verifyOtp(userId, sessionId, EmailOtpStore.OtpPurpose.PASSWORD_CHANGE, wrongCode));
            assertEquals(ErrorCode.INVALID_CREDENTIALS, ex.getErrorCode());
        }

        // 5th attempt invalidates code
        AuthException ex5 = assertThrows(AuthException.class,
                () -> otpStore.verifyOtp(userId, sessionId, EmailOtpStore.OtpPurpose.PASSWORD_CHANGE, wrongCode));
        assertEquals(ErrorCode.VALIDATION_FAILED, ex5.getErrorCode());

        // Even correct code should now fail because max failures reached and code was removed
        AuthException ex6 = assertThrows(AuthException.class,
                () -> otpStore.verifyOtp(userId, sessionId, EmailOtpStore.OtpPurpose.PASSWORD_CHANGE, code));
        assertEquals(ErrorCode.VALIDATION_FAILED, ex6.getErrorCode());
    }

    @Test
    void testOtpExpiresAfterFiveMinutes() {
        String code = otpStore.createOtp(userId, sessionId, EmailOtpStore.OtpPurpose.PASSWORD_CHANGE, "user@example.com");
        // Advance clock by 5m + 1s
        fakeClockMillis.addAndGet(EmailOtpStore.OTP_TTL_MS + 1000);

        AuthException ex = assertThrows(AuthException.class,
                () -> otpStore.verifyOtp(userId, sessionId, EmailOtpStore.OtpPurpose.PASSWORD_CHANGE, code));
        assertEquals(ErrorCode.VALIDATION_FAILED, ex.getErrorCode());
    }

    @Test
    void testResendCooldownEnforced() {
        otpStore.createOtp(userId, sessionId, EmailOtpStore.OtpPurpose.PASSWORD_CHANGE, "user@example.com");
        AuthException ex = assertThrows(AuthException.class,
                () -> otpStore.createOtp(userId, sessionId, EmailOtpStore.OtpPurpose.PASSWORD_CHANGE, "user@example.com"));
        assertEquals(ErrorCode.RESOURCE_LIMIT, ex.getErrorCode());

        // Advance past 60s cooldown -> should be allowed
        fakeClockMillis.addAndGet(EmailOtpStore.RESEND_COOLDOWN_MS + 1000);
        assertDoesNotThrow(() -> otpStore.createOtp(userId, sessionId, EmailOtpStore.OtpPurpose.PASSWORD_CHANGE, "user@example.com"));
    }

    @Test
    void testRollbackOnSendFailureRetainsRateBudgetNoCooldownBypass() {
        otpStore.createOtp(userId, sessionId, EmailOtpStore.OtpPurpose.PASSWORD_CHANGE, "user@example.com");
        otpStore.rollbackOtpOnSendFailure(userId);

        // Failed challenge is removed, but cooldown must STILL be enforced (no bypass by failure)
        AuthException ex = assertThrows(AuthException.class,
                () -> otpStore.createOtp(userId, sessionId, EmailOtpStore.OtpPurpose.PASSWORD_CHANGE, "user@example.com"));
        assertEquals(ErrorCode.RESOURCE_LIMIT, ex.getErrorCode());
    }

    @Test
    void testGrantIssuanceValidationAndSingleUseConsumption() {
        String grant = otpStore.issuePasswordChangeGrant(userId, sessionId);
        assertNotNull(grant);
        assertFalse(grant.isBlank());

        // Validating grant succeeds
        assertDoesNotThrow(() -> otpStore.validateGrant(grant, userId, sessionId));

        // Wrong session fails with OTP_REQUIRED
        UUID otherSession = UUID.randomUUID();
        AuthException exWrongSession = assertThrows(AuthException.class,
                () -> otpStore.validateGrant(grant, userId, otherSession));
        assertEquals(ErrorCode.OTP_REQUIRED, exWrongSession.getErrorCode());

        // Wrong user fails with OTP_REQUIRED
        AuthException exWrongUser = assertThrows(AuthException.class,
                () -> otpStore.validateGrant(grant, UUID.randomUUID(), sessionId));
        assertEquals(ErrorCode.OTP_REQUIRED, exWrongUser.getErrorCode());

        // Consume grant post commit
        otpStore.consumeGrant(grant);

        // Subsequent validation fails (single-use)
        AuthException exConsumed = assertThrows(AuthException.class,
                () -> otpStore.validateGrant(grant, userId, sessionId));
        assertEquals(ErrorCode.OTP_REQUIRED, exConsumed.getErrorCode());
    }

    @Test
    void testClearStateForSession() {
        String code = otpStore.createOtp(userId, sessionId, EmailOtpStore.OtpPurpose.PASSWORD_CHANGE, "user@example.com");
        String grant = otpStore.issuePasswordChangeGrant(userId, sessionId);

        otpStore.clearStateForSession(sessionId);

        // Both OTP and grant should be inaccessible
        assertThrows(AuthException.class, () -> otpStore.verifyOtp(userId, sessionId, EmailOtpStore.OtpPurpose.PASSWORD_CHANGE, code));
        assertThrows(AuthException.class, () -> otpStore.validateGrant(grant, userId, sessionId));
    }
    @Test
    void retainsBoundedHistoryAfterFailedSends() {
        for (int i = 0; i < EmailOtpStore.MAX_TRACKED_ENTRIES; i++) {
            UUID account = new UUID(0, i);
            otpStore.createOtp(account, sessionId, EmailOtpStore.OtpPurpose.PASSWORD_CHANGE, "user@example.com");
            otpStore.rollbackOtpOnSendFailure(account);
        }
        AuthException limited = assertThrows(AuthException.class, () ->
                otpStore.createOtp(userId, sessionId, EmailOtpStore.OtpPurpose.PASSWORD_CHANGE, "user@example.com"));
        assertEquals(ErrorCode.RESOURCE_LIMIT, limited.getErrorCode());

        fakeClockMillis.addAndGet(EmailOtpStore.ISSUANCE_WINDOW_MS + 1);
        assertNotNull(otpStore.createOtp(userId, sessionId, EmailOtpStore.OtpPurpose.PASSWORD_CHANGE, "user@example.com"));
    }

}
