package com.algorithmstudio.server.auth;

import com.algorithmstudio.protocol.dto.auth.LoginRequestDto;
import com.algorithmstudio.protocol.dto.auth.PasswordChangeRequestDto;
import com.algorithmstudio.protocol.dto.auth.ProfileUpdateRequestDto;
import com.algorithmstudio.protocol.dto.auth.PublicProfileDto;
import com.algorithmstudio.protocol.dto.auth.RegisterRequestDto;
import com.algorithmstudio.protocol.dto.auth.SuccessResponseDto;
import com.algorithmstudio.protocol.error.ErrorCode;
import com.algorithmstudio.server.connection.ConnectionContext;
import com.algorithmstudio.server.connection.ConnectionRegistry;
import com.algorithmstudio.server.persistence.config.DatabaseConfig;
import com.algorithmstudio.server.email.FakeEmailSender;
import com.algorithmstudio.server.persistence.migration.DatabaseMigrator;
import com.algorithmstudio.server.persistence.model.UserRecord;
import com.algorithmstudio.protocol.crypto.EncryptedChannel;
import com.algorithmstudio.server.persistence.pool.DatabaseConnectionPool;
import com.algorithmstudio.server.persistence.repository.UserRepository;
import org.junit.jupiter.api.*;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Arrays;
import java.util.Base64;
import java.util.Optional;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Real PostgreSQL integration tests for authentication, hashing, sessions, and concurrency (PROTOCOL_V1 §5.2, §6, BE-06).
 *
 * Invariants:
 * 1. Runs against real local PostgreSQL with isolated random schema owned by algovisual_migrator.
 * 2. Cleanup ONLY drops the test schema created by this run; never drops public tables or roles.
 * 3. Real PBKDF2WithHmacSHA256 600,000 iterations preserved.
 * 4. Stored passwords are never plaintext; responses contain no secrets.
 * 5. Concurrent registration conflicts handled gracefully with USERNAME_TAKEN.
 * 6. Password change invalidates other sessions and persists across pool reopens.
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
public class PostgresAuthIntegrationTest {

    private static DatabaseConfig migratorConfig;
    private static DatabaseConfig appConfig;
    private static Connection migratorConn;
    private static String testSchema;
    private static DatabaseConnectionPool appPool;

    private static UserRepository userRepo;
    private static PasswordHashService passwordHasher;
    private static AuthRateLimiter rateLimiter;
    private static AuthService authService;
    private static EmailOtpStore otpStore;
    private static ConnectionRegistry registry;

    @BeforeAll
    static void setUpAll() throws Exception {
        migratorConfig = DatabaseConfig.loadMigrationConfig(Paths.get("config/migration.properties"));
        appConfig = DatabaseConfig.loadServerConfig(Paths.get("config/server.properties"));

        char[] migratorPass = migratorConfig.getPassword();
        try {
            migratorConn = DriverManager.getConnection(
                    migratorConfig.toJdbcUrl(),
                    migratorConfig.getUser(),
                    new String(migratorPass)
            );
        } finally {
            Arrays.fill(migratorPass, '\0');
        }

        // Generate isolated test schema: test_auth_<uuid>
        testSchema = "test_auth_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);

        try (Statement stmt = migratorConn.createStatement()) {
            stmt.execute("CREATE SCHEMA " + DatabaseMigrator.quoteIdentifier(testSchema) +
                    " AUTHORIZATION " + DatabaseMigrator.quoteIdentifier(migratorConfig.getUser()));
        }

        int applied = DatabaseMigrator.migrate(migratorConn, testSchema, appConfig.getUser());
        assertTrue(applied >= 1, "At least 1 migration should be applied to the test schema");

        DatabaseConfig isolatedAppConfig = appConfig.withSchema(testSchema).withPoolSize(1, 3);
        appPool = new DatabaseConnectionPool(isolatedAppConfig);

        userRepo = new UserRepository();
        passwordHasher = new PasswordHashService();
        rateLimiter = new AuthRateLimiter(1000, 60_000L, 500);
        otpStore = new EmailOtpStore();
        authService = new AuthService(appPool, userRepo, passwordHasher, rateLimiter, otpStore, new FakeEmailSender());
        registry = new ConnectionRegistry(8);
    }

    @AfterAll
    static void tearDownAll() {
        if (appPool != null) {
            appPool.close();
        }
        if (migratorConn != null && testSchema != null) {
            try (Statement stmt = migratorConn.createStatement()) {
                stmt.execute("DROP SCHEMA IF EXISTS " + DatabaseMigrator.quoteIdentifier(testSchema) + " CASCADE");
            } catch (SQLException ignored) {
            }
            try {
                migratorConn.close();
            } catch (SQLException ignored) {
            }
        }
    }

    private final java.util.List<Socket> clientSockets = new java.util.concurrent.CopyOnWriteArrayList<>();
    private final java.util.List<ConnectionContext> serverContexts = new java.util.concurrent.CopyOnWriteArrayList<>();

    @AfterEach
    void tearDownEach() {
        for (ConnectionContext ctx : serverContexts) {
            try {
                if (registry != null && ctx.getSessionId() != null) {
                    registry.release(ctx.getSessionId());
                }
                ctx.closeQuietly();
            } catch (Exception ignored) {}
        }
        serverContexts.clear();

        for (Socket s : clientSockets) {
            try {
                s.close();
            } catch (Exception ignored) {}
        }
        clientSockets.clear();
    }

    private ConnectionContext createMockContext() {
        try {
            ServerSocket listener = new ServerSocket(0);
            Socket client = new Socket("127.0.0.1", listener.getLocalPort());
            Socket serverSock = listener.accept();
            listener.close();
            clientSockets.add(client);
            UUID sid = UUID.randomUUID();
            EncryptedChannel channel = EncryptedChannel.forServer(
                    serverSock, sid, new byte[32], new byte[32], new byte[4], new byte[4]
            );
            ConnectionContext ctx = new ConnectionContext(sid, channel, serverSock);
            serverContexts.add(ctx);
            return ctx;
        } catch (Exception e) {
            throw new RuntimeException("Lỗi khởi tạo test connection context: " + e.getMessage(), e);
        }
    }

    @Test
    @Order(1)
    @DisplayName("1. Register persists user, hashes password with PBKDF2 600,000 iterations, and does NOT auto-login")
    void testRegisterPersistsUserAndHashesPassword() throws Exception {
        ConnectionContext ctx = createMockContext();
        RegisterRequestDto req = new RegisterRequestDto(
                "charlie", "SecretPass123!", "Charlie Nguyen", "Nam", "1996-03-25"
        );

        PublicProfileDto profile = authService.register(req, ctx);

        assertNotNull(profile);
        assertEquals("charlie", profile.getUsername());
        assertEquals("Charlie Nguyen", profile.getFullName());
        assertEquals("Nam", profile.getGender());
        assertEquals("1996-03-25", profile.getDob());
        assertNotNull(profile.getUserId());

        // Invariant: Register does NOT bind principal to connection context
        assertFalse(ctx.isAuthenticated(), "Register must not auto-login");
        assertNull(ctx.getPrincipal());

        // Invariant: Stored in DB with 600,000 iterations, random salt, derived hash, NO plaintext password
        try (Connection conn = appPool.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("SELECT username, password_algo, password_iterations, password_salt, password_hash FROM users WHERE username = 'charlie'")) {

            assertTrue(rs.next(), "User record must exist in DB");
            assertEquals("charlie", rs.getString("username"));
            assertEquals("PBKDF2WithHmacSHA256", rs.getString("password_algo"));
            assertEquals(600_000, rs.getInt("password_iterations"));

            String salt = rs.getString("password_salt");
            String hash = rs.getString("password_hash");

            assertNotNull(salt);
            assertNotNull(hash);
            assertNotEquals("SecretPass123!", salt);
            assertNotEquals("SecretPass123!", hash);

            byte[] saltBytes = Base64.getDecoder().decode(salt);
            byte[] hashBytes = Base64.getDecoder().decode(hash);
            assertTrue(saltBytes.length >= 16, "Salt must be at least 16 bytes");
            assertEquals(32, hashBytes.length, "Hash must be 32 bytes (256 bits)");
        }
    }

    @Test
    @Order(2)
    @DisplayName("2. Two users with identical password have distinct salts and distinct hashes")
    void testSamePasswordTwoUsersDifferentSaltAndHash() throws Exception {
        ConnectionContext ctx1 = createMockContext();
        ConnectionContext ctx2 = createMockContext();

        String commonPassword = "IdenticalPass123#";

        authService.register(new RegisterRequestDto("user_alpha", commonPassword, "Alpha User", "Khác", null), ctx1);
        authService.register(new RegisterRequestDto("user_beta", commonPassword, "Beta User", "Khác", null), ctx2);

        try (Connection conn = appPool.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("SELECT username, password_salt, password_hash FROM users WHERE username IN ('user_alpha', 'user_beta') ORDER BY username")) {

            assertTrue(rs.next());
            String saltAlpha = rs.getString("password_salt");
            String hashAlpha = rs.getString("password_hash");

            assertTrue(rs.next());
            String saltBeta = rs.getString("password_salt");
            String hashBeta = rs.getString("password_hash");

            assertNotEquals(saltAlpha, saltBeta, "Salts must be distinct for identical passwords");
            assertNotEquals(hashAlpha, hashBeta, "Hashes must be distinct for identical passwords");
        }
    }

    @Test
    @Order(3)
    @DisplayName("3. Concurrent registration conflict with normalized username: exactly one succeeds, one gets USERNAME_TAKEN")
    void testNormalizedConcurrentRegistrationConflict() throws Exception {
        int workerCount = 2;
        ExecutorService exec = Executors.newFixedThreadPool(workerCount);
        CyclicBarrier barrier = new CyclicBarrier(workerCount);

        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger takenCount = new AtomicInteger(0);

        Callable<Void> task1 = () -> {
            barrier.await();
            try {
                authService.register(new RegisterRequestDto("david", "PassWord123!", "David One", "Nam", null), createMockContext());
                successCount.incrementAndGet();
            } catch (AuthException ae) {
                if (ae.getErrorCode() == ErrorCode.USERNAME_TAKEN) {
                    takenCount.incrementAndGet();
                }
            }
            return null;
        };

        Callable<Void> task2 = () -> {
            barrier.await();
            try {
                authService.register(new RegisterRequestDto("DAVID", "PassWord123!", "David Two", "Nam", null), createMockContext());
                successCount.incrementAndGet();
            } catch (AuthException ae) {
                if (ae.getErrorCode() == ErrorCode.USERNAME_TAKEN) {
                    takenCount.incrementAndGet();
                }
            }
            return null;
        };

        Future<Void> f1 = exec.submit(task1);
        Future<Void> f2 = exec.submit(task2);

        f1.get(10, TimeUnit.SECONDS);
        f2.get(10, TimeUnit.SECONDS);
        exec.shutdown();

        assertEquals(1, successCount.get(), "Exactly one registration must succeed");
        assertEquals(1, takenCount.get(), "The competing registration must fail with USERNAME_TAKEN");
    }

    @Test
    @Order(4)
    @DisplayName("4. Login derives principal from DB row and binds this connection on success")
    void testLoginSuccessBindsPrincipal() throws Exception {
        ConnectionContext ctx = createMockContext();
        LoginRequestDto req = new LoginRequestDto("charlie", "SecretPass123!");

        PublicProfileDto profile = authService.login(req, ctx);

        assertNotNull(profile);
        assertEquals("charlie", profile.getUsername());
        assertTrue(ctx.isAuthenticated(), "Connection must be authenticated after successful login");
        assertNotNull(ctx.getPrincipal());
        assertEquals("charlie", ctx.getPrincipal().getUsername());
        assertEquals(UUID.fromString(profile.getUserId()), ctx.getPrincipal().getUserId());
    }

    @Test
    @Order(5)
    @DisplayName("5. Login with wrong password and nonexistent username return identical generic INVALID_CREDENTIALS error")
    void testLoginWrongPasswordAndUnknownUserReturnIdenticalGenericError() {
        ConnectionContext ctx1 = createMockContext();
        ConnectionContext ctx2 = createMockContext();

        // 1. Wrong password for existing user
        AuthException exWrongPass = assertThrows(AuthException.class, () ->
                authService.login(new LoginRequestDto("charlie", "WrongPassword123!"), ctx1));
        assertEquals(ErrorCode.INVALID_CREDENTIALS, exWrongPass.getErrorCode());
        assertFalse(ctx1.isAuthenticated());

        // 2. Unknown nonexistent user
        AuthException exUnknownUser = assertThrows(AuthException.class, () ->
                authService.login(new LoginRequestDto("nonexistent_user_999", "AnyPassword123!"), ctx2));
        assertEquals(ErrorCode.INVALID_CREDENTIALS, exUnknownUser.getErrorCode());
        assertFalse(ctx2.isAuthenticated());

        // Generic identical message
        assertEquals(exWrongPass.getMessage(), exUnknownUser.getMessage(),
                "Error message for wrong password and nonexistent user must be identical");
        assertEquals("Tên đăng nhập hoặc mật khẩu không chính xác.", exWrongPass.getMessage());
    }

    @Test
    @Order(6)
    @DisplayName("6. Protected operations are unauthenticated gated when called without principal")
    void testProtectedOperationsUnauthenticatedGated() {
        ConnectionContext unauthCtx = createMockContext();
        assertFalse(unauthCtx.isAuthenticated());

        // AUTH_ME
        AuthException e1 = assertThrows(AuthException.class, () -> authService.getProfile(unauthCtx));
        assertEquals(ErrorCode.UNAUTHENTICATED, e1.getErrorCode());

        // PROFILE_UPDATE
        AuthException e2 = assertThrows(AuthException.class, () ->
                authService.updateProfile(new ProfileUpdateRequestDto("New Name", "Nam", null), unauthCtx));
        assertEquals(ErrorCode.UNAUTHENTICATED, e2.getErrorCode());

        // PASSWORD_CHANGE
        AuthException e3 = assertThrows(AuthException.class, () ->
                authService.changePassword(new PasswordChangeRequestDto("OldPass123", "NewPass456"), unauthCtx, registry));
        assertEquals(ErrorCode.UNAUTHENTICATED, e3.getErrorCode());

        // AUTH_LOGOUT
        AuthException e4 = assertThrows(AuthException.class, () -> authService.logout(unauthCtx));
        assertEquals(ErrorCode.UNAUTHENTICATED, e4.getErrorCode());
    }

    @Test
    @Order(7)
    @DisplayName("7. AUTH_ME returns real persisted profile")
    void testAuthMeReturnsRealPersistedProfile() throws Exception {
        ConnectionContext ctx = createMockContext();
        authService.login(new LoginRequestDto("charlie", "SecretPass123!"), ctx);

        PublicProfileDto profile = authService.getProfile(ctx);
        assertNotNull(profile);
        assertEquals("charlie", profile.getUsername());
        assertEquals("Charlie Nguyen", profile.getFullName());
        assertEquals("Nam", profile.getGender());
        assertEquals("1996-03-25", profile.getDob());
    }

    @Test
    @Order(8)
    @DisplayName("8. PROFILE_UPDATE is principal-scoped and username is immutable")
    void testProfileUpdatePrincipalScopedAndImmutableUsername() throws Exception {
        ConnectionContext ctx = createMockContext();
        authService.login(new LoginRequestDto("charlie", "SecretPass123!"), ctx);

        ProfileUpdateRequestDto updateReq = new ProfileUpdateRequestDto(
                "Charlie Master", "Khác", "1996-04-01"
        );
        PublicProfileDto updated = authService.updateProfile(updateReq, ctx);

        assertEquals("Charlie Master", updated.getFullName());
        assertEquals("Khác", updated.getGender());
        assertEquals("1996-04-01", updated.getDob());
        assertEquals("charlie", updated.getUsername(), "Username must remain immutable");

        // Verify in DB directly
        try (Connection conn = appPool.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("SELECT full_name, gender, dob, username FROM users WHERE username = 'charlie'")) {
            assertTrue(rs.next());
            assertEquals("Charlie Master", rs.getString("full_name"));
            assertEquals("Khác", rs.getString("gender"));
            assertEquals("1996-04-01", rs.getString("dob"));
            assertEquals("charlie", rs.getString("username"));
        }
    }

    @Test
    @Order(9)
    @DisplayName("9. PASSWORD_CHANGE fails when current password is incorrect, without modifying DB")
    void testPasswordChangeIncorrectCurrentPasswordFails() throws Exception {
        ConnectionContext ctx = createMockContext();
        authService.login(new LoginRequestDto("charlie", "SecretPass123!"), ctx);

        // Fetch original salt/hash/timestamp
        String origHash;
        try (Connection conn = appPool.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("SELECT password_hash FROM users WHERE username = 'charlie'")) {
            assertTrue(rs.next());
            origHash = rs.getString("password_hash");
        }

        PasswordChangeRequestDto badReq = new PasswordChangeRequestDto("WrongCurrentPass!", "BrandNewPass999#", grantFor(ctx));
        AuthException ex = assertThrows(AuthException.class, () -> authService.changePassword(badReq, ctx, registry));
        assertEquals(ErrorCode.INVALID_CREDENTIALS, ex.getErrorCode());

        // In DB: hash remains unchanged
        try (Connection conn = appPool.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("SELECT password_hash FROM users WHERE username = 'charlie'")) {
            assertTrue(rs.next());
            assertEquals(origHash, rs.getString("password_hash"), "Password hash must not change on failure");
        }

        // Old password still works for login
        ConnectionContext freshCtx = createMockContext();
        assertDoesNotThrow(() -> authService.login(new LoginRequestDto("charlie", "SecretPass123!"), freshCtx));
    }

    @Test
    @Order(10)
    @DisplayName("10. PASSWORD_CHANGE updates credentials in transaction, invalidates other sessions, retains current session")
    void testPasswordChangeUpdatesCredentialsAndInvalidatesOtherSessions() throws Exception {
        // Register user "emma"
        ConnectionContext regCtx = createMockContext();
        authService.register(new RegisterRequestDto("emma", "EmmaOldPass123!", "Emma Watson", "Nữ", null), regCtx);

        // Session 1 (will perform password change)
        ConnectionContext ctx1 = createMockContext();
        authService.login(new LoginRequestDto("emma", "EmmaOldPass123!"), ctx1);
        assertTrue(registry.tryAcquire(ctx1.getSessionId(), ctx1));

        // Session 2 (other session of emma)
        ConnectionContext ctx2 = createMockContext();
        authService.login(new LoginRequestDto("emma", "EmmaOldPass123!"), ctx2);
        assertTrue(registry.tryAcquire(ctx2.getSessionId(), ctx2));

        assertEquals(2, registry.getActiveCount());

        // Session 1 changes password
        PasswordChangeRequestDto changeReq = new PasswordChangeRequestDto("EmmaOldPass123!", "EmmaNewPass888#", grantFor(ctx1));
        SuccessResponseDto success = authService.changePassword(changeReq, ctx1, registry);
        assertTrue(success.isSuccess());

        // Current session ctx1 is retained
        assertTrue(ctx1.isAuthenticated(), "Current session must remain authenticated");
        assertEquals("emma", ctx1.getPrincipal().getUsername());
        assertFalse(ctx1.isClosed(), "Current session must not be closed");

        // Other session ctx2 is invalidated and closed
        assertTrue(ctx2.isClosed(), "Other session must be closed upon password change");
        assertNull(ctx2.getPrincipal(), "Other session principal must be cleared");

        // Old password fails to login; new password succeeds
        ConnectionContext testCtxOld = createMockContext();
        assertThrows(AuthException.class, () ->
                authService.login(new LoginRequestDto("emma", "EmmaOldPass123!"), testCtxOld));

        ConnectionContext testCtxNew = createMockContext();
        PublicProfileDto loginProfile = authService.login(new LoginRequestDto("emma", "EmmaNewPass888#"), testCtxNew);
        assertNotNull(loginProfile);
        assertEquals("emma", loginProfile.getUsername());
    }

    @Test
    @Order(11)
    @DisplayName("11. Password change persists across database connection pool shutdown and reopen")
    void testPasswordPersistsAcrossPoolReopen() throws Exception {
        // Close and reopen connection pool
        appPool.close();
        DatabaseConfig isolatedAppConfig = appConfig.withSchema(testSchema).withPoolSize(1, 3);
        appPool = new DatabaseConnectionPool(isolatedAppConfig);
        otpStore = new EmailOtpStore();
        authService = new AuthService(appPool, userRepo, passwordHasher, rateLimiter, otpStore, new FakeEmailSender());

        // Login with new password on reopened pool works
        ConnectionContext ctx = createMockContext();
        PublicProfileDto profile = authService.login(new LoginRequestDto("emma", "EmmaNewPass888#"), ctx);
        assertNotNull(profile);
        assertEquals("emma", profile.getUsername());
    }

    @Test
    @Order(12)
    @DisplayName("12. AUTH_LOGOUT clears principal immediately and flags context for post-response closure")
    void testLogoutClearsPrincipalAndFlagsClosure() throws Exception {
        ConnectionContext ctx = createMockContext();
        authService.login(new LoginRequestDto("charlie", "SecretPass123!"), ctx);
        assertTrue(ctx.isAuthenticated());
        assertFalse(ctx.isCloseAfterResponse());

        SuccessResponseDto resp = authService.logout(ctx);
        assertTrue(resp.isSuccess());

        assertFalse(ctx.isAuthenticated(), "Principal must be cleared immediately upon logout");
        assertNull(ctx.getPrincipal());
        assertTrue(ctx.isCloseAfterResponse(), "Context must be flagged for post-response closure");
    }

    @Test
    @Order(13)
    @DisplayName("13. DemoUserSeedService opt-in only: skips when disabled; seeds valid policy when enabled; never overwrites")
    void testOptInDemoSeed() {
        // Disabled by default
        Properties disabledProps = new Properties();
        disabledProps.setProperty("seed.demo_enabled", "false");
        assertFalse(DemoUserSeedService.seedIfEnabled(disabledProps, appPool));

        // Enabled with valid policy
        Properties enabledProps = new Properties();
        enabledProps.setProperty("seed.demo_enabled", "true");
        enabledProps.setProperty("seed.demo_username", "demo_test");
        enabledProps.setProperty("seed.demo_password", "DemoStrongPass2026!");

        boolean firstRun = DemoUserSeedService.seedIfEnabled(enabledProps, appPool);
        assertTrue(firstRun, "First run with valid config should seed demo user");

        // Second run must NOT overwrite or recreate
        boolean secondRun = DemoUserSeedService.seedIfEnabled(enabledProps, appPool);
        assertFalse(secondRun, "Second run should detect existing account and skip");

        // Verify seeded user can login
        ConnectionContext ctx = createMockContext();
        assertDoesNotThrow(() -> authService.login(new LoginRequestDto("demo_test", "DemoStrongPass2026!"), ctx));
    }

    @Test
    @Order(14)
    @DisplayName("14. Cancelled or closed context during register/login throws InterruptedException with no DB mutation or late binding")
    void testCancellationDuringRegisterAndLogin() throws Exception {
        // Register on closed context fails cleanly with InterruptedException; user is NOT persisted
        ConnectionContext closedCtx = createMockContext();
        closedCtx.closeQuietly();
        RegisterRequestDto regReq = new RegisterRequestDto("cancel_user", "CancelPass123!", "Cancel User", "Nam", null);
        assertThrows(InterruptedException.class, () -> authService.register(regReq, closedCtx));

        try (Connection conn = appPool.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("SELECT username FROM users WHERE username = 'cancel_user'")) {
            assertFalse(rs.next(), "Cancelled registration must not mutate database");
        }

        // Register valid user first
        ConnectionContext liveCtx = createMockContext();
        authService.register(new RegisterRequestDto("cancel_login", "CancelLoginPass123!", "Cancel Login", "Nam", null), liveCtx);

        // Login on context with cancelled request throws InterruptedException and NEVER binds principal
        ConnectionContext ctxToCancel = createMockContext();
        com.algorithmstudio.server.connection.RequestLifecycle lifecycle =
                ctxToCancel.tryBeginRpc("cancel-req-id-1", System.nanoTime() + TimeUnit.SECONDS.toNanos(10));
        assertNotNull(lifecycle);
        lifecycle.cancel(); // Flag request as cancelled

        assertThrows(InterruptedException.class, () ->
                authService.login(new LoginRequestDto("cancel_login", "CancelLoginPass123!"), ctxToCancel));

        assertFalse(ctxToCancel.isAuthenticated(), "Cancelled request must never bind principal");
        assertNull(ctxToCancel.getPrincipal());
    }

    @Test
    @Order(15)
    @DisplayName("15. Cancelled context during updateProfile or changePassword rolls back and leaves DB untouched")
    void testCancellationDuringProfileUpdateAndChangePassword() throws Exception {
        ConnectionContext authCtx = createMockContext();
        authService.register(new RegisterRequestDto("profile_cancel", "ProfileCancel123!", "Original Name", "Nam", null), authCtx);
        authService.login(new LoginRequestDto("profile_cancel", "ProfileCancel123!"), authCtx);
        assertTrue(authCtx.isAuthenticated());

        // Cancelled context during profile update
        com.algorithmstudio.server.connection.RequestLifecycle lifecycle =
                authCtx.tryBeginRpc("profile-cancel-rpc", System.nanoTime() + TimeUnit.SECONDS.toNanos(10));
        assertNotNull(lifecycle);
        lifecycle.cancel();

        assertThrows(InterruptedException.class, () ->
                authService.updateProfile(new ProfileUpdateRequestDto("Mutated Name", "Khác", null), authCtx));

        // Verify DB still contains Original Name
        try (Connection conn = appPool.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("SELECT full_name FROM users WHERE username = 'profile_cancel'")) {
            assertTrue(rs.next());
            assertEquals("Original Name", rs.getString("full_name"), "Profile must not be mutated on cancelled request");
        }

        // Cancelled context during changePassword (pre-commit cancellation on separate authenticated context)
        ConnectionContext passCtx = createMockContext();
        authService.register(new RegisterRequestDto("pass_cancel_pre", "PassCancelPre123!", "Pass Cancel Pre", "Nam", null), passCtx);
        authService.login(new LoginRequestDto("pass_cancel_pre", "PassCancelPre123!"), passCtx);
        assertTrue(passCtx.isAuthenticated());

        com.algorithmstudio.server.connection.RequestLifecycle passLifecycle =
                passCtx.tryBeginRpc("pass-cancel-rpc", System.nanoTime() + TimeUnit.SECONDS.toNanos(10));
        assertNotNull(passLifecycle);
        passLifecycle.cancel();

        assertThrows(InterruptedException.class, () ->
                authService.changePassword(new PasswordChangeRequestDto("PassCancelPre123!", "NewAttemptedPass456#"), passCtx, registry));

        // Verify DB password hash is untouched and old password still valid
        try (Connection conn = appPool.getConnection()) {
            Optional<UserRecord> userOpt = userRepo.findByUsername(conn, "pass_cancel_pre");
            assertTrue(userOpt.isPresent());
            assertTrue(passwordHasher.verifyPassword("PassCancelPre123!",
                    userOpt.get().getPasswordSalt(),
                    userOpt.get().getPasswordHash(),
                    userOpt.get().getPasswordIterations(),
                    userOpt.get().getPasswordAlgo()));
            assertFalse(passwordHasher.verifyPassword("NewAttemptedPass456#",
                    userOpt.get().getPasswordSalt(),
                    userOpt.get().getPasswordHash(),
                    userOpt.get().getPasswordIterations(),
                    userOpt.get().getPasswordAlgo()));
        }
    }

    @Test
    @Order(16)
    @DisplayName("16. PasswordHashService semaphore saturation maps to ErrorCode.SERVER_BUSY (retryable=true)")
    void testPasswordHashServiceBusyMapsToServerBusy() throws Exception {
        java.util.concurrent.Semaphore sem = passwordHasher.getHashingSemaphoreForTest();
        sem.acquire(2); // Drain all 2 permits
        try {
            // Service throws ServerBusyException directly
            assertThrows(com.algorithmstudio.server.compute.ServerBusyException.class, () ->
                    passwordHasher.hashNewPassword("AnyPassword123!"));

            // AuthHandlers maps ServerBusyException to ErrorCode.SERVER_BUSY with retryable=true
            com.algorithmstudio.server.dispatcher.OperationDispatcher dispatcher = new com.algorithmstudio.server.dispatcher.OperationDispatcher();
            AuthHandlers.register(dispatcher, authService, registry);

            ConnectionContext ctx = createMockContext();
            com.algorithmstudio.protocol.envelope.RequestEnvelope<LoginRequestDto> req =
                    com.algorithmstudio.protocol.envelope.RequestEnvelope.of(
                            com.algorithmstudio.protocol.envelope.OperationType.AUTH_LOGIN,
                            new LoginRequestDto("any_user", "AnyPassword123!")
                    );

            com.algorithmstudio.protocol.envelope.ResponseEnvelope<?> resp = dispatcher.dispatch(req, ctx);
            assertNotNull(resp);
            assertFalse(resp.isOk());
            assertNotNull(resp.getError());
            assertEquals(ErrorCode.SERVER_BUSY.name(), resp.getError().getCode());
            assertTrue(resp.getError().isRetryable(), "SERVER_BUSY must be retryable");
        } finally {
            sem.release(2); // Restore permits
        }
    }

    @Test
    @Order(17)
    @DisplayName("17. Post-commit cancellation forces lost reply but unconditionally invalidates other sessions of user")
    void testPostCommitCancellationInvalidatesOtherSessions() throws Exception {
        // Register user for password change test
        ConnectionContext seedCtx = createMockContext();
        authService.register(new RegisterRequestDto("postcommit_usr", "OldPassword123!", "PostCommit User", "Nam", null), seedCtx);

        // Register a distinct other user
        ConnectionContext otherSeedCtx = createMockContext();
        authService.register(new RegisterRequestDto("unaffected_usr", "UnaffectedPass123!", "Unaffected User", "Nữ", null), otherSeedCtx);

        // 1. Session 1 (initiator, changing password)
        ConnectionContext ctxCurrent = createMockContext();
        authService.login(new LoginRequestDto("postcommit_usr", "OldPassword123!"), ctxCurrent);
        assertTrue(registry.tryAcquire(ctxCurrent.getSessionId(), ctxCurrent));

        // 2. Session 2 (same user, concurrent session on another client)
        ConnectionContext ctxSameUser = createMockContext();
        authService.login(new LoginRequestDto("postcommit_usr", "OldPassword123!"), ctxSameUser);
        assertTrue(registry.tryAcquire(ctxSameUser.getSessionId(), ctxSameUser));

        // 3. Session 3 (different user, should be completely unaffected)
        ConnectionContext ctxOtherUser = createMockContext();
        authService.login(new LoginRequestDto("unaffected_usr", "UnaffectedPass123!"), ctxOtherUser);
        assertTrue(registry.tryAcquire(ctxOtherUser.getSessionId(), ctxOtherUser));

        assertEquals(3, registry.getActiveCount());
        assertTrue(ctxCurrent.isAuthenticated());
        assertTrue(ctxSameUser.isAuthenticated());
        assertTrue(ctxOtherUser.isAuthenticated());

        // Set test hook to simulate cancel/disconnect immediately AFTER successful DB commit
        authService.setPostCommitHookForTest(() -> {
            ctxCurrent.closeQuietly();
        });

        try {
            // Begin RPC on ctxCurrent
            com.algorithmstudio.server.connection.RequestLifecycle lifecycle =
                    ctxCurrent.tryBeginRpc("post-commit-rpc-1", System.nanoTime() + TimeUnit.SECONDS.toNanos(10));
            assertNotNull(lifecycle);

            // Attempt changePassword: DB commit succeeds, hook runs closing ctxCurrent,
            // mandatory session invalidation runs in finally, checkCancellation detects closed context and throws
            assertThrows(InterruptedException.class, () ->
                    authService.changePassword(
                            new PasswordChangeRequestDto("OldPassword123!", "NewPassword888#", grantFor(ctxCurrent)),
                            ctxCurrent,
                            registry
                    )
            );

            // 1. DB: new password hash is stored persistently
            try (Connection conn = appPool.getConnection()) {
                Optional<UserRecord> userOpt = userRepo.findByUsername(conn, "postcommit_usr");
                assertTrue(userOpt.isPresent(), "User must exist in DB");
                UserRecord user = userOpt.get();
                assertTrue(passwordHasher.verifyPassword(
                        "NewPassword888#",
                        user.getPasswordSalt(),
                        user.getPasswordHash(),
                        user.getPasswordIterations(),
                        user.getPasswordAlgo()
                ), "New password hash must be stored in DB");
                assertFalse(passwordHasher.verifyPassword(
                        "OldPassword123!",
                        user.getPasswordSalt(),
                        user.getPasswordHash(),
                        user.getPasswordIterations(),
                        user.getPasswordAlgo()
                ), "Old password must no longer be valid");
            }

            // 2. All other same-user sessions closed and invalidated
            assertTrue(ctxSameUser.isClosed(), "Other session of same user must be closed");
            assertNull(ctxSameUser.getPrincipal(), "Other session principal must be cleared");

            // 3. Other user sockets unaffected
            assertFalse(ctxOtherUser.isClosed(), "Different user session must NOT be closed");
            assertTrue(ctxOtherUser.isAuthenticated(), "Different user must remain authenticated");
            assertEquals("unaffected_usr", ctxOtherUser.getPrincipal().getUsername());

            // 4. Current already-closed session is NOT resurrected
            assertTrue(ctxCurrent.isClosed(), "Current session must remain closed");
        } finally {
            authService.setPostCommitHookForTest(null);
            registry.release(ctxCurrent.getSessionId());
            registry.release(ctxSameUser.getSessionId());
            registry.release(ctxOtherUser.getSessionId());
        }
    }
    private static String grantFor(ConnectionContext context) {
        return otpStore.issuePasswordChangeGrant(context.getPrincipal().getUserId(), context.getSessionId());
    }

}

