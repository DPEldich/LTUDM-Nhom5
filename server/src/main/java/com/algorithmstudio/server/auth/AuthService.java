package com.algorithmstudio.server.auth;

import com.algorithmstudio.server.email.EmailSender;
import com.algorithmstudio.protocol.dto.auth.LoginRequestDto;
import com.algorithmstudio.protocol.dto.auth.EmailLinkSendRequestDto;
import com.algorithmstudio.protocol.dto.auth.EmailLinkSendResponseDto;
import com.algorithmstudio.protocol.dto.auth.EmailLinkVerifyRequestDto;
import com.algorithmstudio.protocol.dto.auth.EmailLinkVerifyResponseDto;
import com.algorithmstudio.protocol.dto.auth.PasswordChangeOtpSendRequestDto;
import com.algorithmstudio.protocol.dto.auth.PasswordChangeOtpSendResponseDto;
import com.algorithmstudio.protocol.dto.auth.PasswordChangeOtpVerifyRequestDto;
import com.algorithmstudio.protocol.dto.auth.PasswordChangeOtpVerifyResponseDto;
import com.algorithmstudio.protocol.dto.auth.PasswordChangeRequestDto;
import com.algorithmstudio.protocol.dto.auth.PasswordVerifyRequestDto;
import com.algorithmstudio.protocol.dto.auth.ProfileUpdateRequestDto;
import com.algorithmstudio.protocol.dto.auth.PublicProfileDto;
import com.algorithmstudio.protocol.dto.auth.RegisterRequestDto;
import com.algorithmstudio.protocol.dto.auth.SuccessResponseDto;
import com.algorithmstudio.protocol.error.ErrorCode;
import com.algorithmstudio.protocol.util.EmailMasker;
import com.algorithmstudio.server.connection.ConnectionContext;
import com.algorithmstudio.server.connection.ConnectionRegistry;
import com.algorithmstudio.server.connection.RequestLifecycle;
import com.algorithmstudio.server.persistence.exception.SqlStateClassifier;
import com.algorithmstudio.server.persistence.model.UserRecord;
import com.algorithmstudio.server.persistence.pool.DatabaseConnectionPool;
import com.algorithmstudio.server.persistence.repository.UserRepository;

import java.net.InetAddress;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CancellationException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Production authentication and session management service (PROTOCOL_V1 §5, §6, OPERATION_SCHEMAS).
 *
 * Invariants:
 * 1. Register persists public profile without binding principal to the connection.
 * 2. Login derives principal from DB row only, binds principal to this connection on success via tryBindPrincipal.
 *    Generic identical INVALID_CREDENTIALS error for wrong username or password.
 * 3. Dummy PBKDF2 hash on unknown username normalizes execution time against timing attacks.
 * 4. Bounded per-user striped ReentrantLock with interruptible deadline-respecting acquisition + PostgreSQL row lock.
 * 5. After password change commit: invalidates all other active sessions of the user in registry,
 *    keeps current session authenticated. No auth lock held during network write.
 * 6. Profile update is principal-scoped only (uses context.getPrincipal().getUserId()); username is immutable.
 * 7. AUTH_LOGOUT clears principal immediately, then flags context for graceful closure after response delivery.
 * 8. Cancellation and deadline checks at expensive/DB boundaries prevent DB mutation or late principal binding.
 */
public final class AuthService {

    private static final int STRIPE_COUNT = 64;
    private final ReentrantLock[] userStripes;

    private final DatabaseConnectionPool dbPool;
    private final UserRepository userRepo;
    private final PasswordHashService passwordHasher;
    private final AuthRateLimiter rateLimiter;
    private final EmailOtpStore emailOtpStore;
    private final EmailSender emailSender;

    public AuthService(DatabaseConnectionPool dbPool) {
        this(dbPool, new UserRepository(), new PasswordHashService(), new AuthRateLimiter(),
                new EmailOtpStore(), new com.algorithmstudio.server.email.SmtpEmailSender(
                        com.algorithmstudio.server.email.SmtpEmailConfig.fromEnvironmentAndProperties(null)));
    }

    public AuthService(DatabaseConnectionPool dbPool,
                       UserRepository userRepo,
                       PasswordHashService passwordHasher,
                       AuthRateLimiter rateLimiter) {
        this(dbPool, userRepo, passwordHasher, rateLimiter,
                new EmailOtpStore(), new com.algorithmstudio.server.email.SmtpEmailSender(
                        com.algorithmstudio.server.email.SmtpEmailConfig.fromEnvironmentAndProperties(null)));
    }

    public AuthService(DatabaseConnectionPool dbPool,
                       UserRepository userRepo,
                       PasswordHashService passwordHasher,
                       AuthRateLimiter rateLimiter,
                       EmailOtpStore emailOtpStore,
                       EmailSender emailSender) {
        this.dbPool = Objects.requireNonNull(dbPool, "dbPool cannot be null");
        this.userRepo = Objects.requireNonNull(userRepo, "userRepo cannot be null");
        this.passwordHasher = Objects.requireNonNull(passwordHasher, "passwordHasher cannot be null");
        this.rateLimiter = Objects.requireNonNull(rateLimiter, "rateLimiter cannot be null");
        this.emailOtpStore = Objects.requireNonNull(emailOtpStore, "emailOtpStore cannot be null");
        this.emailSender = Objects.requireNonNull(emailSender, "emailSender cannot be null");

        this.userStripes = new ReentrantLock[STRIPE_COUNT];
        for (int i = 0; i < STRIPE_COUNT; i++) {
            this.userStripes[i] = new ReentrantLock();
        }
    }

    /**
     * Executes AUTH_REGISTER: validates input, hashes password, and persists user in PostgreSQL.
     * Invariant: Does NOT bind principal to the connection.
     */
    public PublicProfileDto register(RegisterRequestDto req, ConnectionContext context) throws InterruptedException {
        checkCancellation(context);
        AuthValidator.validateRegister(req);

        String clientKey = resolveClientKey(context);
        rateLimiter.checkAllowed(clientKey);

        String normalizedUsername = AuthValidator.normalizeUsername(req.getUsername());

        checkCancellation(context);
        PasswordHashResult hashResult = passwordHasher.hashNewPassword(req.getPassword());

        checkCancellation(context);
        try {
            UserRecord created = dbPool.executeInTransaction(conn -> {
                checkCancellationUnchecked(context);
                Optional<UserRecord> existing = userRepo.findByUsername(conn, normalizedUsername);
                if (existing.isPresent()) {
                    throw new AuthException(ErrorCode.USERNAME_TAKEN, "Tên đăng nhập đã tồn tại trong hệ thống.");
                }

                checkCancellationUnchecked(context);
                LocalDate dob = null;
                if (req.getDob() != null && !req.getDob().isBlank()) {
                    dob = LocalDate.parse(req.getDob().trim());
                }

                UserRecord toCreate = UserRecord.createNew(
                        normalizedUsername,
                        hashResult.algorithm(),
                        hashResult.iterations(),
                        hashResult.salt(),
                        hashResult.hash(),
                        req.getFullName().trim(),
                        req.getGender() != null && !req.getGender().isBlank() ? req.getGender().trim() : "Chưa cập nhật",
                        dob
                );

                UserRecord createdRecord = userRepo.create(conn, toCreate);
                checkCancellationUnchecked(context);
                return createdRecord;
            });

            checkCancellation(context);
            return created.toPublicProfileDto();
        } catch (CancellationException ce) {
            throw new InterruptedException(ce.getMessage());
        } catch (SQLException e) {
            if ("23505".equals(e.getSQLState())) {
                throw new AuthException(ErrorCode.USERNAME_TAKEN, "Tên đăng nhập đã tồn tại trong hệ thống.");
            }
            throw mapSqlException(e);
        }
    }

    /**
     * Executes AUTH_LOGIN: validates credentials, derives principal from DB row, and binds to context.
     * Invariant: Generic identical message for wrong username or password; dummy PBKDF2 hash on unknown user.
     */
    public PublicProfileDto login(LoginRequestDto req, ConnectionContext context) throws InterruptedException {
        checkCancellation(context);
        AuthValidator.validateLogin(req);

        String clientKey = resolveClientKey(context);
        rateLimiter.checkAllowed(clientKey);

        String normalizedUsername = AuthValidator.normalizeUsername(req.getUsername());

        Optional<UserRecord> userOpt;
        try (Connection conn = dbPool.getConnection()) {
            checkCancellation(context);
            userOpt = userRepo.findByUsername(conn, normalizedUsername);
        } catch (SQLException e) {
            throw mapSqlException(e);
        }

        if (userOpt.isEmpty()) {
            // Equalize execution time with dummy PBKDF2 hash to prevent user enumeration
            checkCancellation(context);
            passwordHasher.computeDummyHash(req.getPassword());
            rateLimiter.recordFailure(clientKey);
            throw new AuthException(ErrorCode.INVALID_CREDENTIALS, "Tên đăng nhập hoặc mật khẩu không chính xác.");
        }

        UserRecord initialUser = userOpt.get();
        ReentrantLock lock = getUserStripe(initialUser.getId());
        long deadlineNanos = getDeadlineNanos(context);
        long remainingNanos = deadlineNanos - System.nanoTime();
        if (remainingNanos <= 0) {
            throw new InterruptedException("Yêu cầu RPC đã quá thời hạn xử lý.");
        }
        boolean locked = lock.tryLock(remainingNanos, TimeUnit.NANOSECONDS);
        if (!locked) {
            throw new InterruptedException("Hết thời gian chờ khóa tài khoản người dùng.");
        }
        try {
            checkCancellation(context);
            // Re-fetch fresh user record under the user lock to avoid stale hash/password races
            Optional<UserRecord> freshUserOpt;
            try (Connection conn = dbPool.getConnection()) {
                checkCancellation(context);
                freshUserOpt = userRepo.findById(conn, initialUser.getId());
            } catch (SQLException e) {
                throw mapSqlException(e);
            }

            if (freshUserOpt.isEmpty()) {
                passwordHasher.computeDummyHash(req.getPassword());
                rateLimiter.recordFailure(clientKey);
                throw new AuthException(ErrorCode.INVALID_CREDENTIALS, "Tên đăng nhập hoặc mật khẩu không chính xác.");
            }

            UserRecord freshUser = freshUserOpt.get();

            checkCancellation(context);
            boolean verified = passwordHasher.verifyPassword(
                    req.getPassword(),
                    freshUser.getPasswordSalt(),
                    freshUser.getPasswordHash(),
                    freshUser.getPasswordIterations(),
                    freshUser.getPasswordAlgo()
            );

            if (!verified) {
                rateLimiter.recordFailure(clientKey);
                throw new AuthException(ErrorCode.INVALID_CREDENTIALS, "Tên đăng nhập hoặc mật khẩu không chính xác.");
            }

            checkCancellation(context);

            // Authentication succeeded: reset rate limit failure counter and bind principal atomically
            rateLimiter.recordSuccess(clientKey);
            UserPrincipal principal = new UserPrincipal(freshUser.getId(), freshUser.getUsername());
            boolean bound = context.tryBindPrincipal(principal);
            if (!bound) {
                throw new InterruptedException("Kết nối đã đóng hoặc yêu cầu đã bị hủy, từ chối gán danh tính.");
            }

            return freshUser.toPublicProfileDto();
        } finally {
            lock.unlock();
        }
    }

    /**
     * Executes AUTH_ME: fetches real persisted user profile for active authenticated session.
     */
    public PublicProfileDto getProfile(ConnectionContext context) throws InterruptedException {
        checkCancellation(context);
        UserPrincipal principal = context.getPrincipal();
        if (principal == null) {
            throw new AuthException(ErrorCode.UNAUTHENTICATED, "Thao tác yêu cầu đăng nhập trước khi thực thi.");
        }

        Optional<UserRecord> user;
        try (Connection conn = dbPool.getConnection()) {
            checkCancellation(context);
            user = userRepo.findById(conn, principal.getUserId());
            checkCancellation(context);
        } catch (SQLException e) {
            throw mapSqlException(e);
        }

        if (user.isEmpty()) {
            throw new AuthException(ErrorCode.NOT_FOUND, "Không tìm thấy thông tin tài khoản người dùng.");
        }

        return user.get().toPublicProfileDto();
    }

    /**
     * Executes PROFILE_UPDATE: updates full_name, gender, and dob for the authenticated user.
     * Invariant: Principal-scoped only; username is immutable.
     */
    public PublicProfileDto updateProfile(ProfileUpdateRequestDto req, ConnectionContext context) throws InterruptedException {
        checkCancellation(context);
        AuthValidator.validateProfileUpdate(req);

        UserPrincipal principal = context.getPrincipal();
        if (principal == null) {
            throw new AuthException(ErrorCode.UNAUTHENTICATED, "Thao tác yêu cầu đăng nhập trước khi thực thi.");
        }

        final LocalDate dob = (req.getDob() != null && !req.getDob().isBlank())
                ? LocalDate.parse(req.getDob().trim())
                : null;
        String gender = (req.getGender() != null && !req.getGender().isBlank()) ? req.getGender().trim() : "Chưa cập nhật";

        ReentrantLock lock = getUserStripe(principal.getUserId());
        long deadlineNanos = getDeadlineNanos(context);
        long remainingNanos = deadlineNanos - System.nanoTime();
        if (remainingNanos <= 0) {
            throw new InterruptedException("Yêu cầu RPC đã quá thời hạn xử lý.");
        }
        boolean locked = lock.tryLock(remainingNanos, TimeUnit.NANOSECONDS);
        if (!locked) {
            throw new InterruptedException("Hết thời gian chờ khóa tài khoản người dùng.");
        }
        try {
            checkCancellation(context);
            UserPrincipal principalNow = context.getPrincipal();
            if (principalNow == null || !principalNow.getUserId().equals(principal.getUserId())) {
                throw new AuthException(ErrorCode.UNAUTHENTICATED, "Phiên đăng nhập đã bị vô hiệu hóa.");
            }

            try {
                UserRecord updatedRecord = dbPool.executeInTransaction(conn -> {
                    checkCancellationUnchecked(context);
                    boolean updated = userRepo.updateProfile(conn, principal.getUserId(), req.getFullName().trim(), gender, dob);
                    if (!updated) {
                        throw new AuthException(ErrorCode.NOT_FOUND, "Không tìm thấy người dùng để cập nhật hồ sơ.");
                    }
                    checkCancellationUnchecked(context);
                    Optional<UserRecord> freshUser = userRepo.findById(conn, principal.getUserId());
                    if (freshUser.isEmpty()) {
                        throw new AuthException(ErrorCode.NOT_FOUND, "Không tìm thấy thông tin người dùng sau khi cập nhật.");
                    }
                    checkCancellationUnchecked(context);
                    return freshUser.get();
                });
                checkCancellation(context);
                return updatedRecord.toPublicProfileDto();
            } catch (CancellationException ce) {
                throw new InterruptedException(ce.getMessage());
            } catch (SQLException e) {
                throw mapSqlException(e);
            }
        } finally {
            lock.unlock();
        }
    }

    /**
     * Executes PASSWORD_CHANGE: validates current password, computes new PBKDF2 hash,
     * updates DB in transaction with row locking, and invalidates other sessions of the same user.
     * Invariant: Current session remains authenticated.
     */
    public SuccessResponseDto changePassword(PasswordChangeRequestDto req,
                                             ConnectionContext context,
                                             ConnectionRegistry registry) throws InterruptedException {
        checkCancellation(context);
        AuthValidator.validatePasswordChange(req);

        UserPrincipal principal = context.getPrincipal();
        if (principal == null) {
            throw new AuthException(ErrorCode.UNAUTHENTICATED, "Thao tác yêu cầu đăng nhập trước khi thực thi.");
        }

        UUID userId = principal.getUserId();

        String clientKey = resolveClientKey(context);
        rateLimiter.checkAllowed(clientKey);

        ReentrantLock lock = getUserStripe(userId);
        long deadlineNanos = getDeadlineNanos(context);
        long remainingNanos = deadlineNanos - System.nanoTime();
        if (remainingNanos <= 0) {
            throw new InterruptedException("Yêu cầu RPC đã quá thời hạn xử lý.");
        }
        boolean locked = lock.tryLock(remainingNanos, TimeUnit.NANOSECONDS);
        if (!locked) {
            throw new InterruptedException("Hết thời gian chờ khóa tài khoản người dùng.");
        }
        try {
            checkCancellation(context);
            UserPrincipal principalNow = context.getPrincipal();
            if (principalNow == null || !principalNow.getUserId().equals(userId)) {
                throw new AuthException(ErrorCode.UNAUTHENTICATED, "Phiên đăng nhập đã bị vô hiệu hóa.");
            }

            // Fail-closed direct check under user stripe immediately before DB transaction
            if (req.getGrant() == null || req.getGrant().isBlank()) {
                throw new AuthException(ErrorCode.OTP_REQUIRED, "Yêu cầu mã ủy quyền OTP hợp lệ trước khi đổi mật khẩu.");
            }
            emailOtpStore.validateGrant(req.getGrant(), userId, context.getSessionId());

            boolean committed = false;
            try {
                dbPool.executeInTransaction(conn -> {
                    checkCancellationUnchecked(context);
                    Optional<UserRecord> lockedUser = userRepo.findByIdForUpdate(conn, userId);
                    if (lockedUser.isEmpty()) {
                        throw new AuthException(ErrorCode.NOT_FOUND, "Không tìm thấy tài khoản người dùng.");
                    }

                    checkCancellationUnchecked(context);
                    UserRecord user = lockedUser.get();

                    boolean verified = passwordHasher.verifyPassword(
                            req.getCurrentPassword(),
                            user.getPasswordSalt(),
                            user.getPasswordHash(),
                            user.getPasswordIterations(),
                            user.getPasswordAlgo()
                    );

                    if (!verified) {
                        rateLimiter.recordFailure(clientKey);
                        throw new AuthException(ErrorCode.INVALID_CREDENTIALS, "Mật khẩu hiện tại không chính xác.");
                    }

                    checkCancellationUnchecked(context);
                    PasswordHashResult newHash = passwordHasher.hashNewPassword(req.getNewPassword());

                    checkCancellationUnchecked(context);
                    boolean updated = userRepo.updatePasswordHash(
                            conn,
                            userId,
                            newHash.algorithm(),
                            newHash.iterations(),
                            newHash.salt(),
                            newHash.hash()
                    );

                    if (!updated) {
                        throw new SQLException("Cập nhật mật khẩu thất bại trong cơ sở dữ liệu.");
                    }

                    checkCancellationUnchecked(context);
                    return null;
                });
                committed = true;
            } catch (CancellationException ce) {
                throw new InterruptedException(ce.getMessage());
            } catch (SQLException e) {
                throw mapSqlException(e);
            }

            // Mandatory post-commit security cleanup: MUST execute once commit succeeded even if
            // the request was cancelled, interrupted, or the connection disconnected during/after commit.
            // Per-user stripe lock remains held throughout this block, preventing any competing
            // login from verifying against stale credentials or binding a session before invalidation completes.
            if (committed) {
                emailOtpStore.consumeGrant(req.getGrant());
                try {
                    Runnable hook = postCommitHookForTest;
                    if (hook != null) {
                        hook.run();
                    }
                } finally {
                    if (registry != null) {
                        registry.invalidateOtherSessionsForUser(userId, context.getSessionId());
                    }
                }
            }

            // After mandatory post-commit session invalidation, check if current request was cancelled
            // or connection closed. If cancelled, throw InterruptedException to represent committed state
            // with lost reply (connection closed). The current closed session is NOT resurrected.
            checkCancellation(context);

            // Current session remains authenticated if not cancelled
            return new SuccessResponseDto(true);
        } finally {
            lock.unlock();
        }
    }

    /**
     * Executes PASSWORD_VERIFY: read-only verification of current password against latest stored hash.
     * Does NOT mutate password, session, or profile.
     * Invariant: Authenticated principal required; rate limited using same failure accounting;
     * serialized with per-user stripe lock to protect against concurrent password change or invalidation.
     */
    public SuccessResponseDto verifyPassword(PasswordVerifyRequestDto req, ConnectionContext context) throws InterruptedException {
        checkCancellation(context);
        AuthValidator.validatePasswordVerify(req);

        String clientKey = resolveClientKey(context);
        rateLimiter.checkAllowed(clientKey);

        UserPrincipal principal = context.getPrincipal();
        if (principal == null) {
            throw new AuthException(ErrorCode.UNAUTHENTICATED, "Thao tác yêu cầu đăng nhập trước khi thực thi.");
        }

        UUID userId = principal.getUserId();
        ReentrantLock lock = getUserStripe(userId);
        long deadlineNanos = getDeadlineNanos(context);
        long remainingNanos = deadlineNanos - System.nanoTime();
        if (remainingNanos <= 0) {
            throw new InterruptedException("Yêu cầu RPC đã quá thời hạn xử lý.");
        }
        boolean locked = lock.tryLock(remainingNanos, TimeUnit.NANOSECONDS);
        if (!locked) {
            throw new InterruptedException("Hết thời gian chờ khóa tài khoản người dùng.");
        }
        try {
            checkCancellation(context);
            UserPrincipal principalNow = context.getPrincipal();
            if (principalNow == null || !principalNow.getUserId().equals(userId)) {
                throw new AuthException(ErrorCode.UNAUTHENTICATED, "Phiên đăng nhập đã bị vô hiệu hóa.");
            }

            Optional<UserRecord> user;
            try (Connection conn = dbPool.getConnection()) {
                checkCancellation(context);
                user = userRepo.findById(conn, userId);
                checkCancellation(context);
            } catch (SQLException e) {
                throw mapSqlException(e);
            }

            if (user.isEmpty()) {
                throw new AuthException(ErrorCode.NOT_FOUND, "Không tìm thấy thông tin tài khoản người dùng.");
            }

            UserRecord userRecord = user.get();
            boolean verified = passwordHasher.verifyPassword(
                    req.getCurrentPassword(),
                    userRecord.getPasswordSalt(),
                    userRecord.getPasswordHash(),
                    userRecord.getPasswordIterations(),
                    userRecord.getPasswordAlgo()
            );

            if (!verified) {
                rateLimiter.recordFailure(clientKey);
                throw new AuthException(ErrorCode.INVALID_CREDENTIALS, "Mật khẩu hiện tại không chính xác.");
            }

            // checkCancellation and same principal after hashing before reporting success
            checkCancellation(context);
            UserPrincipal principalAfter = context.getPrincipal();
            if (principalAfter == null || !principalAfter.getUserId().equals(userId)) {
                throw new AuthException(ErrorCode.UNAUTHENTICATED, "Phiên đăng nhập đã bị vô hiệu hóa.");
            }

            rateLimiter.recordSuccess(clientKey);
            return new SuccessResponseDto(true);
        } finally {
            lock.unlock();
        }
    }

    public SuccessResponseDto logout(ConnectionContext context) {
        if (context != null) {
            emailOtpStore.clearStateForSession(context.getSessionId());
        }
        UserPrincipal principal = context != null ? context.getPrincipal() : null;
        if (principal == null) {
            throw new AuthException(ErrorCode.UNAUTHENTICATED, "Thao tác yêu cầu đăng nhập trước khi thực thi.");
        }

        // Clear principal from context immediately
        context.clearPrincipal();

        // Flag context to close socket gracefully AFTER response delivery
        context.requestCloseAfterResponse();

        return new SuccessResponseDto(true);
    }

    public EmailLinkSendResponseDto sendEmailLinkOtp(
            EmailLinkSendRequestDto req,
            ConnectionContext context
    ) throws InterruptedException {
        checkCancellation(context);
        AuthValidator.validateEmailLinkSend(req);

        UserPrincipal principal = context.getPrincipal();
        if (principal == null) {
            throw new AuthException(ErrorCode.UNAUTHENTICATED, "Thao tác yêu cầu đăng nhập trước khi thực thi.");
        }
        UUID userId = principal.getUserId();

        String clientKey = resolveClientKey(context);
        rateLimiter.checkAllowed(clientKey);

        ReentrantLock lock = getUserStripe(userId);
        long deadlineNanos = getDeadlineNanos(context);
        long remainingNanos = deadlineNanos - System.nanoTime();
        if (remainingNanos <= 0) throw new InterruptedException("Yêu cầu RPC đã quá thời hạn xử lý.");
        boolean locked = lock.tryLock(remainingNanos, TimeUnit.NANOSECONDS);
        if (!locked) throw new InterruptedException("Hết thời gian chờ khóa tài khoản người dùng.");
        try {
            checkCancellation(context);
            try {
                dbPool.executeInTransaction(conn -> {
                    checkCancellationUnchecked(context);
                    Optional<UserRecord> userOpt = userRepo.findById(conn, userId);
                    if (userOpt.isEmpty()) {
                        throw new AuthException(ErrorCode.NOT_FOUND, "Không tìm thấy tài khoản người dùng.");
                    }
                    UserRecord user = userOpt.get();
                    if (user.hasLinkedEmail()) {
                        throw new AuthException(ErrorCode.VALIDATION_FAILED, "Tài khoản đã được liên kết email.");
                    }
                    boolean passMatch = passwordHasher.verifyPassword(
                            req.getCurrentPassword(),
                            user.getPasswordSalt(),
                            user.getPasswordHash(),
                            user.getPasswordIterations(),
                            user.getPasswordAlgo()
                    );
                    if (!passMatch) {
                        rateLimiter.recordFailure(clientKey);
                        throw new AuthException(ErrorCode.INVALID_CREDENTIALS, "Mật khẩu hiện tại không chính xác.");
                    }
                    rateLimiter.recordSuccess(clientKey);
                    return null;
                });
            } catch (SQLException e) {
                throw mapSqlException(e);
            }

            checkCancellation(context);
            sendOtp(principal, context, EmailOtpStore.OtpPurpose.LINK_EMAIL, req.getCandidateEmail().trim());

            return new EmailLinkSendResponseDto(
                    true, EmailMasker.mask(req.getCandidateEmail()), 60);
        } finally {
            lock.unlock();
        }
    }

    public EmailLinkVerifyResponseDto verifyEmailLinkOtp(
            EmailLinkVerifyRequestDto req,
            ConnectionContext context
    ) throws InterruptedException {
        checkCancellation(context);
        AuthValidator.validateEmailLinkVerify(req);

        UserPrincipal principal = context.getPrincipal();
        if (principal == null) {
            throw new AuthException(ErrorCode.UNAUTHENTICATED, "Thao tác yêu cầu đăng nhập trước khi thực thi.");
        }
        UUID userId = principal.getUserId();
        ReentrantLock lock = getUserStripe(userId);
        long deadlineNanos = getDeadlineNanos(context);
        long remainingNanos = deadlineNanos - System.nanoTime();
        if (remainingNanos <= 0) throw new InterruptedException("Yêu cầu RPC đã quá thời hạn xử lý.");
        boolean locked = lock.tryLock(remainingNanos, TimeUnit.NANOSECONDS);
        if (!locked) throw new InterruptedException("Hết thời gian chờ khóa tài khoản người dùng.");
        try {
            checkCancellation(context);
            EmailOtpStore.ActiveOtp otp = emailOtpStore.verifyOtp(userId, context.getSessionId(), EmailOtpStore.OtpPurpose.LINK_EMAIL, req.getCode());

            try {
                dbPool.executeInTransaction(conn -> {
                    checkCancellationUnchecked(context);
                    boolean linked = userRepo.linkEmailIfNull(conn, userId, otp.candidateEmail());
                    if (!linked) {
                        throw new AuthException(ErrorCode.CONFLICT, "Tài khoản đã có email liên kết hoặc không thể cập nhật.");
                    }
                    checkCancellationUnchecked(context);
                    return null;
                });
                emailOtpStore.allowPasswordChangeAfterLink(userId);
            } catch (CancellationException e) {
                throw new InterruptedException(e.getMessage());
            } catch (SQLException e) {
                throw mapSqlException(e);
            }

            return new EmailLinkVerifyResponseDto(
                    true, EmailMasker.mask(otp.candidateEmail()));
        } finally {
            lock.unlock();
        }
    }

    public PasswordChangeOtpSendResponseDto sendPasswordChangeOtp(
            PasswordChangeOtpSendRequestDto req,
            ConnectionContext context
    ) throws InterruptedException {
        checkCancellation(context);

        UserPrincipal principal = context.getPrincipal();
        if (principal == null) {
            throw new AuthException(ErrorCode.UNAUTHENTICATED, "Thao tác yêu cầu đăng nhập trước khi thực thi.");
        }
        UUID userId = principal.getUserId();
        ReentrantLock lock = getUserStripe(userId);
        long deadlineNanos = getDeadlineNanos(context);
        long remainingNanos = deadlineNanos - System.nanoTime();
        if (remainingNanos <= 0) throw new InterruptedException("Yêu cầu RPC đã quá thời hạn xử lý.");
        boolean locked = lock.tryLock(remainingNanos, TimeUnit.NANOSECONDS);
        if (!locked) throw new InterruptedException("Hết thời gian chờ khóa tài khoản người dùng.");
        try {
            checkCancellation(context);
            final String userEmail;
            try {
                userEmail = dbPool.executeInTransaction(conn -> {
                    checkCancellationUnchecked(context);
                    Optional<UserRecord> userOpt = userRepo.findById(conn, userId);
                    if (userOpt.isEmpty()) {
                        throw new AuthException(ErrorCode.NOT_FOUND, "Không tìm thấy tài khoản người dùng.");
                    }
                    UserRecord user = userOpt.get();
                    if (!user.hasLinkedEmail()) {
                        throw new AuthException(ErrorCode.EMAIL_LINK_REQUIRED,
                                "Tài khoản chưa liên kết email. Vui lòng liên kết email trước khi đổi mật khẩu.");
                    }
                    return user.getEmail();
                });
            } catch (SQLException e) {
                throw mapSqlException(e);
            }

            checkCancellation(context);
            sendOtp(principal, context, EmailOtpStore.OtpPurpose.PASSWORD_CHANGE, userEmail);

            return new PasswordChangeOtpSendResponseDto(
                    true, EmailMasker.mask(userEmail), 60);
        } finally {
            lock.unlock();
        }
    }

    public PasswordChangeOtpVerifyResponseDto verifyPasswordChangeOtp(
            PasswordChangeOtpVerifyRequestDto req,
            ConnectionContext context
    ) throws InterruptedException {
        checkCancellation(context);
        AuthValidator.validatePasswordChangeOtpVerify(req);

        UserPrincipal principal = context.getPrincipal();
        if (principal == null) {
            throw new AuthException(ErrorCode.UNAUTHENTICATED, "Thao tác yêu cầu đăng nhập trước khi thực thi.");
        }
        UUID userId = principal.getUserId();
        ReentrantLock lock = getUserStripe(userId);
        long deadlineNanos = getDeadlineNanos(context);
        long remainingNanos = deadlineNanos - System.nanoTime();
        if (remainingNanos <= 0) throw new InterruptedException("Yêu cầu RPC đã quá thời hạn xử lý.");
        boolean locked = lock.tryLock(remainingNanos, TimeUnit.NANOSECONDS);
        if (!locked) throw new InterruptedException("Hết thời gian chờ khóa tài khoản người dùng.");
        try {
            checkCancellation(context);
            emailOtpStore.verifyOtp(userId, context.getSessionId(), EmailOtpStore.OtpPurpose.PASSWORD_CHANGE, req.getCode());
            String grant = emailOtpStore.issuePasswordChangeGrant(userId, context.getSessionId());
            return new PasswordChangeOtpVerifyResponseDto(
                    true, grant, (int) TimeUnit.MILLISECONDS.toSeconds(EmailOtpStore.GRANT_TTL_MS));
        } finally {
            lock.unlock();
        }
    }

    private void sendOtp(UserPrincipal principal, ConnectionContext context,
                         EmailOtpStore.OtpPurpose purpose, String email) {
        if (!emailSender.isConfigured()) {
            throw new AuthException(ErrorCode.INTERNAL_ERROR, "Máy chủ chưa cấu hình gửi email. Vui lòng liên hệ quản trị viên.");
        }

        UUID userId = principal.getUserId();
        String code = emailOtpStore.createOtp(userId, context.getSessionId(), purpose, email);
        String action = purpose == EmailOtpStore.OtpPurpose.LINK_EMAIL ? "liên kết email" : "đổi mật khẩu";
        String subject = "[AlgoVisual] Mã xác nhận " + action;
        String body = "Mã xác nhận để " + action + " cho tài khoản AlgoVisual của bạn là " + code + ".\n\n"
                + "Mã có hiệu lực trong 5 phút. Vui lòng giữ mã này riêng tư.";
        try {
            emailSender.sendEmail(email, subject, body);
        } catch (com.algorithmstudio.server.email.EmailException e) {
            emailOtpStore.rollbackOtpOnSendFailure(userId);
            throw new AuthException(ErrorCode.INTERNAL_ERROR, "Máy chủ không gửi được email. Vui lòng thử lại sau.");
        }
    }

    public PasswordHashService getPasswordHasher() {
        return passwordHasher;
    }

    public AuthRateLimiter getRateLimiter() {
        return rateLimiter;
    }

    public UserRepository getUserRepository() {
        return userRepo;
    }

    private ReentrantLock getUserStripe(UUID userId) {
        if (userId == null) {
            return userStripes[0];
        }
        int index = Math.abs(userId.hashCode() % STRIPE_COUNT);
        return userStripes[index];
    }

    private long getDeadlineNanos(ConnectionContext context) {
        if (context != null) {
            RequestLifecycle req = context.getCurrentRequest();
            if (req != null) {
                return req.getDeadlineNanos();
            }
        }
        return System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
    }

    private void checkCancellation(ConnectionContext context) throws InterruptedException {
        if (Thread.currentThread().isInterrupted()) {
            throw new InterruptedException("Tác vụ tính toán/xác thực đã bị ngắt.");
        }
        if (context != null) {
            if (context.isClosed()) {
                throw new InterruptedException("Kết nối client đã đóng.");
            }
            RequestLifecycle req = context.getCurrentRequest();
            if (req != null) {
                if (req.isCancelled()) {
                    throw new InterruptedException("Yêu cầu RPC đã bị hủy.");
                }
                if (System.nanoTime() > req.getDeadlineNanos()) {
                    throw new InterruptedException("Yêu cầu RPC đã quá thời hạn xử lý.");
                }
            }
        }
    }

    private void checkCancellationUnchecked(ConnectionContext context) {
        if (Thread.currentThread().isInterrupted()) {
            throw new CancellationException("Tác vụ tính toán/xác thực đã bị ngắt.");
        }
        if (context != null) {
            if (context.isClosed()) {
                throw new CancellationException("Kết nối client đã đóng.");
            }
            RequestLifecycle req = context.getCurrentRequest();
            if (req != null) {
                if (req.isCancelled()) {
                    throw new CancellationException("Yêu cầu RPC đã bị hủy.");
                }
                if (System.nanoTime() > req.getDeadlineNanos()) {
                    throw new CancellationException("Yêu cầu RPC đã quá thời hạn xử lý.");
                }
            }
        }
    }

    private String resolveClientKey(ConnectionContext context) {
        if (context != null && context.getSocket() != null) {
            InetAddress addr = context.getSocket().getInetAddress();
            if (addr != null && addr.getHostAddress() != null) {
                return addr.getHostAddress();
            }
            if (context.getSessionId() != null) {
                return context.getSessionId().toString();
            }
        }
        return "unknown-client";
    }

    private AuthException mapSqlException(SQLException e) throws InterruptedException {
        if (e.getCause() instanceof InterruptedException ie) {
            throw ie;
        }
        if (e.getCause() instanceof CancellationException ce) {
            throw new InterruptedException(ce.getMessage());
        }
        if (Thread.currentThread().isInterrupted()) {
            throw new InterruptedException("Tác vụ bị gián đoạn trong khi thao tác cơ sở dữ liệu.");
        }
        ErrorCode code = SqlStateClassifier.classify(e);
        if (code == ErrorCode.DATABASE_UNAVAILABLE) {
            return new AuthException(ErrorCode.DATABASE_UNAVAILABLE, "Dịch vụ cơ sở dữ liệu tạm thời không khả dụng.", null, true);
        }
        if (code == ErrorCode.TIMEOUT) {
            return new AuthException(ErrorCode.TIMEOUT, "Thời gian truy vấn cơ sở dữ liệu đã quá hạn.", null, true);
        }
        if (code == ErrorCode.CONFLICT) {
            return new AuthException(ErrorCode.CONFLICT, "Xung đột dữ liệu trong cơ sở dữ liệu.", null, false);
        }
        return new AuthException(ErrorCode.INTERNAL_ERROR, "Lỗi máy chủ nội bộ trong quá trình truy vấn dữ liệu.", null, false);
    }

    private volatile Runnable postCommitHookForTest;

    void setPostCommitHookForTest(Runnable hook) {
        this.postCommitHookForTest = hook;
    }
}
