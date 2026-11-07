package com.algorithmstudio.server.auth;

import com.algorithmstudio.protocol.error.ErrorCode;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.LongSupplier;

/**
 * Thread-safe, truly bounded memory OTP and Grant store.
 * PROTOCOL_V1 §5, AV-PASSWORD-EMAIL-OTP.
 *
 * Invariants:
 * 1. Keyed digest (HMAC-SHA256) for OTP codes; plaintext code is NEVER persisted in state.
 * 2. OTP expires after 5 minutes; maximum 5 verification failures per code.
 * 3. 60-second cooldown between resends per account; bounded total issuance per sliding window.
 * 4. Password change grant and OTP challenges bound to account, auth session, and purpose.
 * 5. Truly bounded memory with proactive eviction of expired entries; refuses new entries at capacity.
 * 6. Rate limits are retained on send failure (only failed challenge removed, no cooldown bypass).
 * 7. Never log plaintext codes or full emails.
 */
public final class EmailOtpStore {

    public static final long OTP_TTL_MS = TimeUnit.MINUTES.toMillis(5);
    public static final int OTP_MAX_FAILURES = 5;
    public static final long RESEND_COOLDOWN_MS = TimeUnit.SECONDS.toMillis(60);
    public static final long ISSUANCE_WINDOW_MS = TimeUnit.MINUTES.toMillis(10);
    public static final int MAX_ISSUANCE_PER_WINDOW = 5;
    public static final long GRANT_TTL_MS = TimeUnit.MINUTES.toMillis(5);
    public static final int MAX_TRACKED_ENTRIES = 2000;

    public enum OtpPurpose {
        LINK_EMAIL,
        PASSWORD_CHANGE
    }

    public record ActiveOtp(
            OtpPurpose purpose,
            UUID sessionId,
            byte[] codeDigest,
            String candidateEmail,
            long createdAtMs,
            long expiresAtMs,
            AtomicInteger failureCount
    ) {}

    public record PasswordChangeGrant(
            UUID userId,
            UUID sessionId,
            long createdAtMs,
            long expiresAtMs
    ) {}

    private final LongSupplier elapsedMillis;
    private final SecureRandom secureRandom = new SecureRandom();
    private final byte[] hmacKey = new byte[32];

    private final Map<UUID, ActiveOtp> activeOtps = new HashMap<>();
    private final Map<UUID, Long> lastSentTimes = new HashMap<>();
    private final Map<UUID, List<Long>> issuanceHistories = new HashMap<>();
    private final Map<String, PasswordChangeGrant> activeGrants = new HashMap<>();

    public EmailOtpStore() {
        this(() -> TimeUnit.NANOSECONDS.toMillis(System.nanoTime()));
    }

    EmailOtpStore(LongSupplier elapsedMillis) {
        this.elapsedMillis = Objects.requireNonNull(elapsedMillis, "elapsedMillis cannot be null");
        this.secureRandom.nextBytes(hmacKey);
    }

    /**
     * Generates a 6-digit ASCII OTP code (including leading zero), records it in the store
     * bound to the user and session, and returns the generated plaintext code to be delivered via EmailSender.
     */
    public synchronized String createOtp(UUID userId, UUID sessionId, OtpPurpose purpose, String candidateEmail) throws AuthException {
        Objects.requireNonNull(userId, "userId cannot be null");
        Objects.requireNonNull(purpose, "purpose cannot be null");
        Objects.requireNonNull(sessionId, "sessionId cannot be null");

        cleanupStaleEntries();

        // Truly bounded check: refuse new entries when capacity is reached
        if (!issuanceHistories.containsKey(userId) && issuanceHistories.size() >= MAX_TRACKED_ENTRIES) {
            throw new AuthException(ErrorCode.RESOURCE_LIMIT,
                    "Máy chủ đang xử lý số lượng lớn yêu cầu xác thực. Vui lòng thử lại sau.");
        }

        long now = elapsedMillis.getAsLong();

        // 1. Resend cooldown check (60s)
        Long lastSent = lastSentTimes.get(userId);
        if (lastSent != null && (now - lastSent) < RESEND_COOLDOWN_MS) {
            long remainingSec = TimeUnit.MILLISECONDS.toSeconds(RESEND_COOLDOWN_MS - (now - lastSent)) + 1;
            throw new AuthException(ErrorCode.RESOURCE_LIMIT,
                    "Vui lòng chờ " + remainingSec + " giây trước khi yêu cầu gửi lại mã OTP.");
        }

        // 2. Bounded total issuance check (max 5 per 10m)
        List<Long> history = issuanceHistories.computeIfAbsent(userId, k -> new ArrayList<>());
        history.removeIf(ts -> (now - ts) > ISSUANCE_WINDOW_MS);
        if (history.size() >= MAX_ISSUANCE_PER_WINDOW) {
            throw new AuthException(ErrorCode.RESOURCE_LIMIT,
                    "Bạn đã yêu cầu gửi mã quá số lần cho phép. Vui lòng thử lại sau.");
        }

        // 3. Invalidate any existing grant on resend/replacement
        revokeGrantForUser(userId);

        // 4. Generate 6-digit ASCII OTP [000000..999999] using Locale.ROOT
        int num = secureRandom.nextInt(1_000_000);
        String code = String.format(Locale.ROOT, "%06d", num);

        byte[] digest = computeDigest(code);
        ActiveOtp otp = new ActiveOtp(
                purpose,
                sessionId,
                digest,
                candidateEmail,
                now,
                now + OTP_TTL_MS,
                new AtomicInteger(0)
        );

        activeOtps.put(userId, otp);
        lastSentTimes.put(userId, now);
        history.add(now);

        return code;
    }

    /**
     * Rolls back an OTP challenge if email sending failed.
     * Retains rate limit budget (lastSentTimes and issuanceHistories) so cooldown cannot be bypassed.
     */
    public synchronized void rollbackOtpOnSendFailure(UUID userId) {
        if (userId != null) {
            activeOtps.remove(userId);
        }
    }

    /**
     * Verifies an OTP code for a user, session, and purpose.
     * Single use: removes OTP on success or when max failures exceeded.
     */
    public synchronized ActiveOtp verifyOtp(UUID userId, UUID sessionId, OtpPurpose expectedPurpose, String candidateCode) throws AuthException {
        Objects.requireNonNull(userId, "userId cannot be null");
        Objects.requireNonNull(expectedPurpose, "expectedPurpose cannot be null");

        cleanupStaleEntries();

        ActiveOtp otp = activeOtps.get(userId);
        if (otp == null) {
            throw new AuthException(ErrorCode.VALIDATION_FAILED, "Mã xác thực không tồn tại hoặc đã hết hạn. Vui lòng yêu cầu mã mới.");
        }

        long now = elapsedMillis.getAsLong();
        if (now >= otp.expiresAtMs()) {
            activeOtps.remove(userId);
            throw new AuthException(ErrorCode.VALIDATION_FAILED, "Mã xác thực đã hết hạn (quá 5 phút). Vui lòng yêu cầu mã mới.");
        }

        // Session binding check
        if (!otp.sessionId().equals(sessionId)) {
            throw new AuthException(ErrorCode.VALIDATION_FAILED, "Mã xác thực thuộc về phiên làm việc khác.");
        }

        if (otp.purpose() != expectedPurpose) {
            throw new AuthException(ErrorCode.VALIDATION_FAILED, "Mã xác thực không đúng mục đích sử dụng.");
        }

        byte[] candidateDigest = computeDigest(candidateCode);
        boolean matches = MessageDigest.isEqual(otp.codeDigest(), candidateDigest);

        if (!matches) {
            int failures = otp.failureCount().incrementAndGet();
            if (failures >= OTP_MAX_FAILURES) {
                activeOtps.remove(userId);
                throw new AuthException(ErrorCode.VALIDATION_FAILED,
                        "Bạn đã nhập sai mã xác thực quá " + OTP_MAX_FAILURES + " lần. Mã đã bị hủy. Vui lòng yêu cầu mã mới.");
            }
            int remaining = OTP_MAX_FAILURES - failures;
            throw new AuthException(ErrorCode.INVALID_CREDENTIALS,
                    "Mã xác thực không chính xác. Bạn còn " + remaining + " lần thử.");
        }

        // Single-use: consume and remove active OTP immediately
        activeOtps.remove(userId);
        return otp;
    }

    /**
     * Issues an opaque grant token for PASSWORD_CHANGE bound to user, session, and unexpired.
     */
    public synchronized String issuePasswordChangeGrant(UUID userId, UUID sessionId) throws AuthException {
        Objects.requireNonNull(userId, "userId cannot be null");
        Objects.requireNonNull(sessionId, "sessionId cannot be null");

        cleanupStaleEntries();

        if (activeGrants.size() >= MAX_TRACKED_ENTRIES) {
            throw new AuthException(ErrorCode.RESOURCE_LIMIT,
                    "Máy chủ đang xử lý số lượng lớn yêu cầu xác thực. Vui lòng thử lại sau.");
        }

        // Remove any old grants for this user
        revokeGrantForUser(userId);

        byte[] tokenBytes = new byte[32];
        secureRandom.nextBytes(tokenBytes);
        StringBuilder sb = new StringBuilder();
        for (byte b : tokenBytes) {
            sb.append(String.format(Locale.ROOT, "%02x", b));
        }
        String grantToken = sb.toString();

        long now = elapsedMillis.getAsLong();
        PasswordChangeGrant grant = new PasswordChangeGrant(userId, sessionId, now, now + GRANT_TTL_MS);
        activeGrants.put(grantToken, grant);

        return grantToken;
    }

    /**
     * Validates that a grant is valid and bound to the user and session, without consuming it yet.
     */
    public synchronized void validateGrant(String grantToken, UUID userId, UUID sessionId) throws AuthException {
        if (grantToken == null || grantToken.isBlank()) {
            throw new AuthException(ErrorCode.OTP_REQUIRED, "Yêu cầu mã ủy quyền OTP hợp lệ trước khi đổi mật khẩu.");
        }

        PasswordChangeGrant grant = activeGrants.get(grantToken.trim());
        if (grant == null) {
            throw new AuthException(ErrorCode.OTP_REQUIRED, "Mã ủy quyền đổi mật khẩu không hợp lệ hoặc đã bị sử dụng.");
        }

        long now = elapsedMillis.getAsLong();
        if (now >= grant.expiresAtMs()) {
            activeGrants.remove(grantToken);
            throw new AuthException(ErrorCode.OTP_REQUIRED, "Mã ủy quyền đổi mật khẩu đã hết hạn. Vui lòng xác thực lại OTP.");
        }

        if (!Objects.equals(grant.userId(), userId)) {
            throw new AuthException(ErrorCode.OTP_REQUIRED, "Mã ủy quyền không thuộc về tài khoản này.");
        }

        if (!grant.sessionId().equals(sessionId)) {
            throw new AuthException(ErrorCode.OTP_REQUIRED, "Mã ủy quyền thuộc về phiên làm việc khác. Vui lòng thử lại.");
        }
    }

    /**
     * Consumes a grant token upon successful transaction commit.
     */
    public synchronized void consumeGrant(String grantToken) {
        if (grantToken != null) {
            activeGrants.remove(grantToken.trim());
        }
    }

    /**
     * Clears all OTP challenges and grants associated with a session (e.g. on logout or disconnect).
     */
    public synchronized void clearStateForSession(UUID sessionId) {
        if (sessionId == null) return;
        activeOtps.entrySet().removeIf(e -> Objects.equals(e.getValue().sessionId(), sessionId));
        activeGrants.entrySet().removeIf(e -> Objects.equals(e.getValue().sessionId(), sessionId));
    }

    /**
     * Revokes all grants for a specific user.
     */
    public synchronized void revokeGrantForUser(UUID userId) {
        if (userId == null) return;
        activeGrants.entrySet().removeIf(e -> Objects.equals(e.getValue().userId(), userId));
    }

    synchronized void allowPasswordChangeAfterLink(UUID userId) {
        // The first password-change code may follow a completed link. Keep the account's issuance history.
        lastSentTimes.remove(userId);
    }

    private byte[] computeDigest(String code) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(hmacKey, "HmacSHA256"));
            return mac.doFinal((code != null ? code.trim() : "").getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            throw new IllegalStateException("HmacSHA256 unavailable: " + e.getMessage(), e);
        }
    }

    private void cleanupStaleEntries() {
        long now = elapsedMillis.getAsLong();
        activeOtps.entrySet().removeIf(e -> now >= e.getValue().expiresAtMs());
        activeGrants.entrySet().removeIf(e -> now >= e.getValue().expiresAtMs());
        lastSentTimes.entrySet().removeIf(e -> (now - e.getValue()) > ISSUANCE_WINDOW_MS);
        issuanceHistories.values().forEach(history -> history.removeIf(ts -> (now - ts) > ISSUANCE_WINDOW_MS));
        issuanceHistories.entrySet().removeIf(e -> e.getValue().isEmpty());
    }
}
