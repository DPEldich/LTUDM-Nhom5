package com.algorithmstudio.server.auth;

import com.algorithmstudio.protocol.crypto.CryptoConstants;
import com.algorithmstudio.protocol.dto.auth.AuthProfileResponseDto;
import com.algorithmstudio.protocol.dto.auth.EmptyPayloadDto;
import com.algorithmstudio.protocol.dto.auth.LoginRequestDto;
import com.algorithmstudio.protocol.dto.auth.PasswordChangeRequestDto;
import com.algorithmstudio.protocol.dto.auth.PasswordVerifyRequestDto;
import com.algorithmstudio.protocol.dto.auth.RegisterRequestDto;
import com.algorithmstudio.protocol.dto.auth.SuccessResponseDto;
import com.algorithmstudio.protocol.envelope.OperationType;
import com.algorithmstudio.protocol.envelope.RequestEnvelope;
import com.algorithmstudio.protocol.envelope.ResponseEnvelope;
import com.algorithmstudio.protocol.error.ErrorCode;
import com.algorithmstudio.protocol.transport.ClientAsyncTransport;
import com.algorithmstudio.protocol.transport.ClientTransportConfig;
import com.algorithmstudio.server.AlgoVisualServer;
import com.algorithmstudio.server.config.ServerConfig;
import com.algorithmstudio.server.email.FakeEmailSender;
import com.algorithmstudio.server.persistence.config.DatabaseConfig;
import com.algorithmstudio.server.persistence.migration.DatabaseMigrator;
import com.algorithmstudio.server.persistence.model.UserRecord;
import com.algorithmstudio.server.persistence.pool.DatabaseConnectionPool;
import com.algorithmstudio.server.persistence.repository.UserRepository;
import com.algorithmstudio.server.security.ServerKeyManager;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Paths;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Arrays;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

import static com.algorithmstudio.server.auth.EmailOtpTcpTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Focused encrypted TCP integration test suite for read-only PASSWORD_VERIFY
 * and defense-in-depth PASSWORD_CHANGE behavior against real PostgreSQL.
 */
public class ServerPasswordVerificationTcpTest {

    private static DatabaseConfig migratorConfig;
    private static DatabaseConfig appConfig;
    private static Connection migratorConn;
    private static String testSchema;
    private static DatabaseConnectionPool appPool;
    private static ServerKeyManager keyManager;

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

        testSchema = "test_pwd_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        try (Statement stmt = migratorConn.createStatement()) {
            stmt.execute("CREATE SCHEMA " + DatabaseMigrator.quoteIdentifier(testSchema) +
                    " AUTHORIZATION " + DatabaseMigrator.quoteIdentifier(migratorConfig.getUser()));
        }

        int applied = DatabaseMigrator.migrate(migratorConn, testSchema, appConfig.getUser());
        assertTrue(applied >= 1);

        DatabaseConfig isolatedAppConfig = appConfig.withSchema(testSchema).withPoolSize(2, 6);
        appPool = new DatabaseConnectionPool(isolatedAppConfig);

        KeyPairGenerator kpg = KeyPairGenerator.getInstance(CryptoConstants.RSA_ALGORITHM);
        kpg.initialize(CryptoConstants.RSA_KEY_SIZE_BITS);
        KeyPair kp = kpg.generateKeyPair();
        keyManager = new ServerKeyManager("algovisual_pwd_test_server", kp.getPrivate(), kp.getPublic());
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

    @Test
    @DisplayName("PASSWORD_VERIFY: Wrong current fails with INVALID_CREDENTIALS without mutating password hash or session")
    void testVerifyWrongCurrentPasswordFailsWithoutModifyingSessionOrHash() throws Exception {
        ServerConfig config = ServerConfig.ofEphemeral(8, 4, 16);
        try (AlgoVisualServer server = new AlgoVisualServer(config, keyManager, appPool)) {
            server.start();
            int port = server.getPort();
            ClientTransportConfig clientConfig = ClientTransportConfig.of("127.0.0.1", port, keyManager.getPublicKeyPin());

            String user = "helena_" + UUID.randomUUID().toString().substring(0, 8);
            String pass = "HelenaPass123!";

            try (ClientAsyncTransport client = new ClientAsyncTransport(clientConfig)) {
                // Register
                ResponseEnvelope<?> regResp = client.send(RequestEnvelope.of(OperationType.AUTH_REGISTER,
                        new RegisterRequestDto(user, pass, "Helena Troy", "Nữ", "1995-05-05")),
                        OperationType.AUTH_REGISTER).get(10, TimeUnit.SECONDS);
                assertTrue(regResp.isOk());

                // Login
                ResponseEnvelope<?> loginResp = client.send(RequestEnvelope.of(OperationType.AUTH_LOGIN,
                        new LoginRequestDto(user, pass)),
                        OperationType.AUTH_LOGIN).get(10, TimeUnit.SECONDS);
                assertTrue(loginResp.isOk());
                UUID userId = UUID.fromString(((AuthProfileResponseDto) loginResp.getData()).getProfile().getUserId());

                // Capture initial DB state
                String initialHash;
                String initialSalt;
                try (Connection conn = appPool.getConnection()) {
                    UserRepository repo = new UserRepository();
                    UserRecord rec = repo.findById(conn, userId).orElseThrow();
                    initialHash = rec.getPasswordHash();
                    initialSalt = rec.getPasswordSalt();
                }

                // Verify with wrong password
                RequestEnvelope<PasswordVerifyRequestDto> wrongVerifyReq = RequestEnvelope.of(
                        OperationType.PASSWORD_VERIFY,
                        new PasswordVerifyRequestDto("WrongPass999#")
                );
                ResponseEnvelope<?> verifyResp = client.send(wrongVerifyReq, OperationType.PASSWORD_VERIFY).get(10, TimeUnit.SECONDS);
                assertFalse(verifyResp.isOk(), "Verify with wrong password must return error");
                assertNotNull(verifyResp.getError());
                assertEquals(ErrorCode.INVALID_CREDENTIALS.name(), verifyResp.getError().getCode());

                // Session remains authenticated on same socket
                ResponseEnvelope<?> meResp = client.send(RequestEnvelope.of(OperationType.AUTH_ME, new EmptyPayloadDto()),
                        OperationType.AUTH_ME).get(5, TimeUnit.SECONDS);
                assertTrue(meResp.isOk(), "Session must remain authenticated after failed verification");

                // Password hash and salt in DB are completely unchanged (read-only proof)
                try (Connection conn = appPool.getConnection()) {
                    UserRepository repo = new UserRepository();
                    UserRecord recAfter = repo.findById(conn, userId).orElseThrow();
                    assertEquals(initialHash, recAfter.getPasswordHash(), "Password hash must not be mutated");
                    assertEquals(initialSalt, recAfter.getPasswordSalt(), "Password salt must not be mutated");
                }
            }
        }
    }

    @Test
    @DisplayName("PASSWORD_VERIFY: Correct verification succeeds and leaves password and session unchanged")
    void testVerifyCorrectLeavesPasswordAndSessionUnchanged() throws Exception {
        ServerConfig config = ServerConfig.ofEphemeral(8, 4, 16);
        try (AlgoVisualServer server = new AlgoVisualServer(config, keyManager, appPool)) {
            server.start();
            int port = server.getPort();
            ClientTransportConfig clientConfig = ClientTransportConfig.of("127.0.0.1", port, keyManager.getPublicKeyPin());

            String user = "ivan_" + UUID.randomUUID().toString().substring(0, 8);
            String pass = "IvanPass123!";

            try (ClientAsyncTransport client = new ClientAsyncTransport(clientConfig)) {
                client.send(RequestEnvelope.of(OperationType.AUTH_REGISTER,
                        new RegisterRequestDto(user, pass, "Ivan Petrov", "Nam", "1992-02-02")),
                        OperationType.AUTH_REGISTER).get(10, TimeUnit.SECONDS);

                ResponseEnvelope<?> loginResp = client.send(RequestEnvelope.of(OperationType.AUTH_LOGIN,
                        new LoginRequestDto(user, pass)),
                        OperationType.AUTH_LOGIN).get(10, TimeUnit.SECONDS);
                assertTrue(loginResp.isOk());
                UUID userId = UUID.fromString(((AuthProfileResponseDto) loginResp.getData()).getProfile().getUserId());

                // Correct verify
                RequestEnvelope<PasswordVerifyRequestDto> verifyReq = RequestEnvelope.of(
                        OperationType.PASSWORD_VERIFY,
                        new PasswordVerifyRequestDto(pass)
                );
                ResponseEnvelope<?> verifyResp = client.send(verifyReq, OperationType.PASSWORD_VERIFY).get(10, TimeUnit.SECONDS);
                assertTrue(verifyResp.isOk(), "Verify with correct password must succeed");
                assertTrue(((SuccessResponseDto) verifyResp.getData()).isSuccess());

                // Password hash remains identical; session remains authenticated
                ResponseEnvelope<?> meResp = client.send(RequestEnvelope.of(OperationType.AUTH_ME, new EmptyPayloadDto()),
                        OperationType.AUTH_ME).get(5, TimeUnit.SECONDS);
                assertTrue(meResp.isOk());

                // Verify login still works with original password
                try (ClientAsyncTransport client2 = new ClientAsyncTransport(clientConfig)) {
                    ResponseEnvelope<?> login2 = client2.send(RequestEnvelope.of(OperationType.AUTH_LOGIN,
                            new LoginRequestDto(user, pass)),
                            OperationType.AUTH_LOGIN).get(10, TimeUnit.SECONDS);
                    assertTrue(login2.isOk(), "Original password still logs in cleanly");
                }
            }
        }
    }

    @Test
    @DisplayName("PASSWORD_CHANGE: Rejects current == new password via direct RPC with VALIDATION_FAILED")
    void testDirectRpcCurrentEqualsNewRejected() throws Exception {
        ServerConfig config = ServerConfig.ofEphemeral(8, 4, 16);
        try (AlgoVisualServer server = new AlgoVisualServer(config, keyManager, appPool)) {
            server.start();
            int port = server.getPort();
            ClientTransportConfig clientConfig = ClientTransportConfig.of("127.0.0.1", port, keyManager.getPublicKeyPin());

            String user = "kara_" + UUID.randomUUID().toString().substring(0, 8);
            String pass = "KaraSecretPass123!";

            try (ClientAsyncTransport client = new ClientAsyncTransport(clientConfig)) {
                client.send(RequestEnvelope.of(OperationType.AUTH_REGISTER,
                        new RegisterRequestDto(user, pass, "Kara Danvers", "Nữ", null)),
                        OperationType.AUTH_REGISTER).get(10, TimeUnit.SECONDS);

                client.send(RequestEnvelope.of(OperationType.AUTH_LOGIN,
                        new LoginRequestDto(user, pass)),
                        OperationType.AUTH_LOGIN).get(10, TimeUnit.SECONDS);

                // Direct RPC attempt with current == new
                RequestEnvelope<PasswordChangeRequestDto> samePassReq = RequestEnvelope.of(
                        OperationType.PASSWORD_CHANGE,
                        new PasswordChangeRequestDto(pass, pass)
                );
                ResponseEnvelope<?> passResp = client.send(samePassReq, OperationType.PASSWORD_CHANGE).get(10, TimeUnit.SECONDS);
                assertFalse(passResp.isOk(), "Direct RPC with same current and new password must be rejected");
                assertEquals(ErrorCode.VALIDATION_FAILED.name(), passResp.getError().getCode());
                assertNotNull(passResp.getError().getDetails());
                assertTrue(passResp.getError().getDetails().stream().anyMatch(d -> "newPassword".equals(d.field())));
            }
        }
    }

    @Test
    @DisplayName("PASSWORD_CHANGE: Final submission with wrong current is rejected with INVALID_CREDENTIALS")
    void testFinalWrongCurrentRejected() throws Exception {
        ServerConfig config = ServerConfig.ofEphemeral(8, 4, 16);
        FakeEmailSender sender = new FakeEmailSender();
        try (AlgoVisualServer server = server(config, keyManager, appPool, sender)) {
            server.start();
            int port = server.getPort();
            ClientTransportConfig clientConfig = ClientTransportConfig.of("127.0.0.1", port, keyManager.getPublicKeyPin());

            String user = "leo_" + UUID.randomUUID().toString().substring(0, 8);
            String pass = "LeoOriginalPass123!";

            try (ClientAsyncTransport client = new ClientAsyncTransport(clientConfig)) {
                client.send(RequestEnvelope.of(OperationType.AUTH_REGISTER,
                        new RegisterRequestDto(user, pass, "Leo Tolstoy", "Nam", null)),
                        OperationType.AUTH_REGISTER).get(10, TimeUnit.SECONDS);

                client.send(RequestEnvelope.of(OperationType.AUTH_LOGIN,
                        new LoginRequestDto(user, pass)),
                        OperationType.AUTH_LOGIN).get(10, TimeUnit.SECONDS);

                link(client, sender, pass);
                String grant = verifyPasswordCode(client, sendPasswordCode(client, sender));

                RequestEnvelope<PasswordChangeRequestDto> badReq = RequestEnvelope.of(
                        OperationType.PASSWORD_CHANGE,
                        new PasswordChangeRequestDto("WrongCurrentPass999!", "BrandNewValidPass456#", grant)
                );
                ResponseEnvelope<?> passResp = client.send(badReq, OperationType.PASSWORD_CHANGE).get(10, TimeUnit.SECONDS);
                assertFalse(passResp.isOk());
                assertEquals(ErrorCode.INVALID_CREDENTIALS.name(), passResp.getError().getCode());
            }
        }
    }

    @Test
    @DisplayName("Race condition: Password changed between Step 1 and Step 2 causes Step 2 final change to fail cleanly")
    void testRacePasswordChangedBetweenStepsFinalFails() throws Exception {
        ServerConfig config = ServerConfig.ofEphemeral(8, 4, 16);
        FakeEmailSender sender = new FakeEmailSender();
        try (AlgoVisualServer server = server(config, keyManager, appPool, sender)) {
            server.start();
            int port = server.getPort();
            ClientTransportConfig clientConfig = ClientTransportConfig.of("127.0.0.1", port, keyManager.getPublicKeyPin());

            String user = "mona_" + UUID.randomUUID().toString().substring(0, 8);
            String initialPass = "MonaPassStep1!";
            String intermediatePass = "MonaInterPass2!";
            String proposedNewPass = "MonaProposedNew3!";

            try (ClientAsyncTransport client = new ClientAsyncTransport(clientConfig)) {
                client.send(RequestEnvelope.of(OperationType.AUTH_REGISTER,
                        new RegisterRequestDto(user, initialPass, "Mona Lisa", "Nữ", null)),
                        OperationType.AUTH_REGISTER).get(10, TimeUnit.SECONDS);

                ResponseEnvelope<?> loginResp = client.send(RequestEnvelope.of(OperationType.AUTH_LOGIN,
                        new LoginRequestDto(user, initialPass)),
                        OperationType.AUTH_LOGIN).get(10, TimeUnit.SECONDS);
                UUID userId = UUID.fromString(((AuthProfileResponseDto) loginResp.getData()).getProfile().getUserId());

                link(client, sender, initialPass);
                String grant = verifyPasswordCode(client, sendPasswordCode(client, sender));

                // Step 1: Client verifies initial password -> succeeds
                ResponseEnvelope<?> verifyResp = client.send(RequestEnvelope.of(OperationType.PASSWORD_VERIFY,
                        new PasswordVerifyRequestDto(initialPass)),
                        OperationType.PASSWORD_VERIFY).get(10, TimeUnit.SECONDS);
                assertTrue(verifyResp.isOk());

                // Simulated race: another session or external mutation updates password hash in DB before Step 2 is submitted
                PasswordHashService hashService = new PasswordHashService();
                PasswordHashResult newHash = hashService.hashNewPassword(intermediatePass);
                try (Connection conn = appPool.getConnection()) {
                    UserRepository repo = new UserRepository();
                    boolean updated = repo.updatePasswordHash(conn, userId, newHash.algorithm(), newHash.iterations(), newHash.salt(), newHash.hash());
                    assertTrue(updated);
                }

                // Step 2: Client submits final change with initialPass and proposedNewPass
                // Server re-verifies current password against latest stored hash, and rejects because initialPass no longer matches!
                ResponseEnvelope<?> finalChangeResp = client.send(RequestEnvelope.of(OperationType.PASSWORD_CHANGE,
                        new PasswordChangeRequestDto(initialPass, proposedNewPass, grant)),
                        OperationType.PASSWORD_CHANGE).get(10, TimeUnit.SECONDS);

                assertFalse(finalChangeResp.isOk(), "Final change must fail because current password changed in race");
                assertEquals(ErrorCode.INVALID_CREDENTIALS.name(), finalChangeResp.getError().getCode());
            }
        }
    }

    @Test
    @DisplayName("PASSWORD_VERIFY: Enforces rate limiter accounting on repeated invalid attempts")
    void testVerifyRateLimitAccounting() throws Exception {
        ServerConfig config = ServerConfig.ofEphemeral(8, 4, 16);
        try (AlgoVisualServer server = new AlgoVisualServer(config, keyManager, appPool)) {
            server.start();
            int port = server.getPort();
            ClientTransportConfig clientConfig = ClientTransportConfig.of("127.0.0.1", port, keyManager.getPublicKeyPin());

            String user = "noah_" + UUID.randomUUID().toString().substring(0, 8);
            String pass = "NoahOriginalPass123!";

            try (ClientAsyncTransport client = new ClientAsyncTransport(clientConfig)) {
                client.send(RequestEnvelope.of(OperationType.AUTH_REGISTER,
                        new RegisterRequestDto(user, pass, "Noah Webster", "Nam", null)),
                        OperationType.AUTH_REGISTER).get(10, TimeUnit.SECONDS);

                client.send(RequestEnvelope.of(OperationType.AUTH_LOGIN,
                        new LoginRequestDto(user, pass)),
                        OperationType.AUTH_LOGIN).get(10, TimeUnit.SECONDS);

                // Max attempts in AuthRateLimiter is 10
                boolean hitRateLimit = false;
                for (int i = 0; i < 15; i++) {
                    ResponseEnvelope<?> resp = client.send(RequestEnvelope.of(OperationType.PASSWORD_VERIFY,
                            new PasswordVerifyRequestDto("WrongAttempt" + i + "!")),
                            OperationType.PASSWORD_VERIFY).get(10, TimeUnit.SECONDS);
                    if (!resp.isOk() && resp.getError() != null && ErrorCode.RESOURCE_LIMIT.name().equals(resp.getError().getCode())) {
                        hitRateLimit = true;
                        break;
                    }
                }
                assertTrue(hitRateLimit, "Exceeding allowed attempts must trigger RESOURCE_LIMIT rate limit");
            }
        }
    }
}
