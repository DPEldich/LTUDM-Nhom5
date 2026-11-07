package com.algorithmstudio.server.auth;

import com.algorithmstudio.protocol.crypto.CryptoConstants;
import com.algorithmstudio.protocol.dto.auth.AuthProfileResponseDto;
import com.algorithmstudio.protocol.dto.auth.EmptyPayloadDto;
import com.algorithmstudio.protocol.dto.auth.EmailLinkSendRequestDto;
import com.algorithmstudio.protocol.dto.auth.EmailLinkVerifyRequestDto;
import com.algorithmstudio.protocol.dto.auth.PasswordChangeOtpSendRequestDto;
import com.algorithmstudio.protocol.dto.auth.PasswordChangeOtpVerifyRequestDto;
import com.algorithmstudio.protocol.dto.auth.LoginRequestDto;
import com.algorithmstudio.protocol.dto.auth.PasswordChangeRequestDto;
import com.algorithmstudio.protocol.dto.auth.PingRequestDto;
import com.algorithmstudio.protocol.dto.auth.ProfileUpdateRequestDto;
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
import com.algorithmstudio.server.persistence.pool.DatabaseConnectionPool;
import com.algorithmstudio.server.security.ServerKeyManager;
import org.junit.jupiter.api.*;

import java.nio.file.Paths;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Arrays;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static com.algorithmstudio.server.auth.EmailOtpTcpTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * End-to-end integration test suite over real Encrypted TCP (RSA-3072 + AES-256 GCM)
 * with real PostgreSQL backend (PROTOCOL_V1 §1, §4, §5, §6, BE-06).
 */
public class ServerAuthTcpIntegrationTest {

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

        testSchema = "test_tcp_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        try (Statement stmt = migratorConn.createStatement()) {
            stmt.execute("CREATE SCHEMA " + DatabaseMigrator.quoteIdentifier(testSchema) +
                    " AUTHORIZATION " + DatabaseMigrator.quoteIdentifier(migratorConfig.getUser()));
        }

        int applied = DatabaseMigrator.migrate(migratorConn, testSchema, appConfig.getUser());
        assertTrue(applied >= 1);

        DatabaseConfig isolatedAppConfig = appConfig.withSchema(testSchema).withPoolSize(1, 4);
        appPool = new DatabaseConnectionPool(isolatedAppConfig);

        // Generate RSA-3072 server keys
        KeyPairGenerator kpg = KeyPairGenerator.getInstance(CryptoConstants.RSA_ALGORITHM);
        kpg.initialize(CryptoConstants.RSA_KEY_SIZE_BITS);
        KeyPair kp = kpg.generateKeyPair();
        keyManager = new ServerKeyManager("algovisual_test_server", kp.getPrivate(), kp.getPublic());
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
    @DisplayName("Full authentication lifecycle over encrypted TCP: PING -> unauth gate -> REGISTER -> LOGIN -> ME -> PROFILE_UPDATE -> PASSWORD_CHANGE -> LOGOUT (ACK received then EOF)")
    void testFullAuthLifecycleOverEncryptedTcp() throws Exception {
        ServerConfig config = ServerConfig.ofEphemeral(8, 4, 16);
        FakeEmailSender sender = new FakeEmailSender();
        try (AlgoVisualServer server = server(config, keyManager, appPool, sender)) {
            server.start();
            int port = server.getPort();

            ClientTransportConfig clientConfig = ClientTransportConfig.of("127.0.0.1", port, keyManager.getPublicKeyPin());
            try (ClientAsyncTransport client = new ClientAsyncTransport(clientConfig)) {

                // 1. PING succeeds before login
                RequestEnvelope<PingRequestDto> pingReq = RequestEnvelope.of(OperationType.PING, new PingRequestDto());
                ResponseEnvelope<?> pingResp = client.send(pingReq, OperationType.PING).get(5, TimeUnit.SECONDS);
                assertTrue(pingResp.isOk());

                // 2. AUTH_ME before login returns UNAUTHENTICATED
                RequestEnvelope<EmptyPayloadDto> meBeforeLogin = RequestEnvelope.of(OperationType.AUTH_ME, new EmptyPayloadDto());
                ResponseEnvelope<?> meBeforeResp = client.send(meBeforeLogin, OperationType.AUTH_ME).get(5, TimeUnit.SECONDS);
                assertFalse(meBeforeResp.isOk());
                assertEquals(ErrorCode.UNAUTHENTICATED.name(), meBeforeResp.getError().getCode());

                // 3. AUTH_REGISTER creates user but does NOT login
                RequestEnvelope<RegisterRequestDto> regReq = RequestEnvelope.of(OperationType.AUTH_REGISTER,
                        new RegisterRequestDto("felix", "FelixPass123!", "Felix Pham", "Nam", "1997-07-07"));
                ResponseEnvelope<?> regResp = client.send(regReq, OperationType.AUTH_REGISTER).get(10, TimeUnit.SECONDS);
                assertTrue(regResp.isOk(), "Register must succeed");
                AuthProfileResponseDto regProfile = (AuthProfileResponseDto) regResp.getData();
                assertEquals("felix", regProfile.getProfile().getUsername());

                // Still unauthenticated after register
                ResponseEnvelope<?> meAfterReg = client.send(meBeforeLogin, OperationType.AUTH_ME).get(5, TimeUnit.SECONDS);
                assertFalse(meAfterReg.isOk());
                assertEquals(ErrorCode.UNAUTHENTICATED.name(), meAfterReg.getError().getCode());

                // 4. AUTH_LOGIN succeeds and binds session
                RequestEnvelope<LoginRequestDto> loginReq = RequestEnvelope.of(OperationType.AUTH_LOGIN,
                        new LoginRequestDto("felix", "FelixPass123!"));
                ResponseEnvelope<?> loginResp = client.send(loginReq, OperationType.AUTH_LOGIN).get(10, TimeUnit.SECONDS);
                assertTrue(loginResp.isOk(), "Login must succeed");
                AuthProfileResponseDto loginProfile = (AuthProfileResponseDto) loginResp.getData();
                assertEquals("felix", loginProfile.getProfile().getUsername());

                // 5. AUTH_ME succeeds now
                ResponseEnvelope<?> meAfterLogin = client.send(meBeforeLogin, OperationType.AUTH_ME).get(5, TimeUnit.SECONDS);
                assertTrue(meAfterLogin.isOk());
                AuthProfileResponseDto meProfile = (AuthProfileResponseDto) meAfterLogin.getData();
                assertEquals("felix", meProfile.getProfile().getUsername());
                assertEquals("Felix Pham", meProfile.getProfile().getFullName());

                // 6. PROFILE_UPDATE updates profile
                RequestEnvelope<ProfileUpdateRequestDto> updateReq = RequestEnvelope.of(OperationType.PROFILE_UPDATE,
                        new ProfileUpdateRequestDto("Felix Super Pham", "Khác", "1997-08-08"));
                ResponseEnvelope<?> updateResp = client.send(updateReq, OperationType.PROFILE_UPDATE).get(5, TimeUnit.SECONDS);
                assertTrue(updateResp.isOk());
                AuthProfileResponseDto updatedProfile = (AuthProfileResponseDto) updateResp.getData();
                assertEquals("Felix Super Pham", updatedProfile.getProfile().getFullName());
                assertEquals("Khác", updatedProfile.getProfile().getGender());

                ResponseEnvelope<?> bypass = rpc(client, OperationType.PASSWORD_CHANGE,
                        new PasswordChangeRequestDto("FelixPass123!", "FelixNewPass456#"));
                assertFalse(bypass.isOk());
                assertEquals(ErrorCode.OTP_REQUIRED.name(), bypass.getError().getCode());

                ResponseEnvelope<?> unlinked = rpc(client, OperationType.PASSWORD_CHANGE_OTP_SEND,
                        new PasswordChangeOtpSendRequestDto());
                assertFalse(unlinked.isOk());
                assertEquals(ErrorCode.EMAIL_LINK_REQUIRED.name(), unlinked.getError().getCode());

                ResponseEnvelope<?> linkSent = rpc(client, OperationType.EMAIL_LINK_SEND,
                        new EmailLinkSendRequestDto(TEST_EMAIL, "FelixPass123!"));
                assertTrue(linkSent.isOk());
                String linkCode = lastCode(sender);
                ResponseEnvelope<?> wrongPurpose = rpc(client, OperationType.PASSWORD_CHANGE_OTP_VERIFY,
                        new PasswordChangeOtpVerifyRequestDto(linkCode));
                assertFalse(wrongPurpose.isOk());
                assertTrue(rpc(client, OperationType.EMAIL_LINK_VERIFY, new EmailLinkVerifyRequestDto(linkCode)).isOk());

                String otp = sendPasswordCode(client, sender);
                String grant = verifyPasswordCode(client, otp);
                ResponseEnvelope<?> reusedCode = rpc(client, OperationType.PASSWORD_CHANGE_OTP_VERIFY,
                        new PasswordChangeOtpVerifyRequestDto(otp));
                assertFalse(reusedCode.isOk());

                RequestEnvelope<PasswordChangeRequestDto> passReq = RequestEnvelope.of(OperationType.PASSWORD_CHANGE,
                        new PasswordChangeRequestDto("FelixPass123!", "FelixNewPass456#", grant));
                ResponseEnvelope<?> passResp = client.send(passReq, OperationType.PASSWORD_CHANGE).get(10, TimeUnit.SECONDS);
                assertTrue(passResp.isOk());
                SuccessResponseDto passSuccess = (SuccessResponseDto) passResp.getData();
                assertTrue(passSuccess.isSuccess());
                ResponseEnvelope<?> replay = rpc(client, OperationType.PASSWORD_CHANGE,
                        new PasswordChangeRequestDto("FelixNewPass456#", "FelixAnotherPass789!", grant));
                assertFalse(replay.isOk());
                assertEquals(ErrorCode.OTP_REQUIRED.name(), replay.getError().getCode());

                // Session remains authenticated after password change
                ResponseEnvelope<?> meAfterPass = client.send(meBeforeLogin, OperationType.AUTH_ME).get(5, TimeUnit.SECONDS);
                assertTrue(meAfterPass.isOk());

                // 8. AUTH_LOGOUT: client receives success ACK, then server closes socket
                RequestEnvelope<EmptyPayloadDto> logoutReq = RequestEnvelope.of(OperationType.AUTH_LOGOUT, new EmptyPayloadDto());
                ResponseEnvelope<?> logoutResp = client.send(logoutReq, OperationType.AUTH_LOGOUT).get(5, TimeUnit.SECONDS);
                assertTrue(logoutResp.isOk(), "Logout response must be received successfully before close");
                SuccessResponseDto logoutSuccess = (SuccessResponseDto) logoutResp.getData();
                assertTrue(logoutSuccess.isSuccess());

                // Verify subsequent operation on same socket fails because server cleanly closed connection
                Thread.sleep(100);
                CompletableFuture<ResponseEnvelope<Object>> deadCall = client.send(
                        RequestEnvelope.of(OperationType.PING, new PingRequestDto()),
                        OperationType.PING
                );
                assertThrows(ExecutionException.class, () -> deadCall.get(3, TimeUnit.SECONDS));
            }
        }
    }

    @Test
    @DisplayName("Password change invalidates other connected sockets of the same user, while retaining current socket")
    void testPasswordChangeClosesOtherSessionOverEncryptedTcp() throws Exception {
        ServerConfig config = ServerConfig.ofEphemeral(8, 4, 16);
        FakeEmailSender sender = new FakeEmailSender();
        try (AlgoVisualServer server = server(config, keyManager, appPool, sender)) {
            server.start();
            int port = server.getPort();

            ClientTransportConfig clientConfig = ClientTransportConfig.of("127.0.0.1", port, keyManager.getPublicKeyPin());

            // Register user "george"
            try (ClientAsyncTransport regClient = new ClientAsyncTransport(clientConfig)) {
                regClient.send(RequestEnvelope.of(OperationType.AUTH_REGISTER,
                        new RegisterRequestDto("george", "GeorgePass123!", "George Washington", "Nam", null)),
                        OperationType.AUTH_REGISTER).get(10, TimeUnit.SECONDS);
            }

            // Connect Client 1 and Client 2 simultaneously
            try (ClientAsyncTransport client1 = new ClientAsyncTransport(clientConfig);
                 ClientAsyncTransport client2 = new ClientAsyncTransport(clientConfig)) {

                // Both log in as george
                client1.send(RequestEnvelope.of(OperationType.AUTH_LOGIN,
                        new LoginRequestDto("george", "GeorgePass123!")),
                        OperationType.AUTH_LOGIN).get(10, TimeUnit.SECONDS);

                client2.send(RequestEnvelope.of(OperationType.AUTH_LOGIN,
                        new LoginRequestDto("george", "GeorgePass123!")),
                        OperationType.AUTH_LOGIN).get(10, TimeUnit.SECONDS);

                // Both are authenticated and can call AUTH_ME
                ResponseEnvelope<?> me1 = client1.send(RequestEnvelope.of(OperationType.AUTH_ME, new EmptyPayloadDto()), OperationType.AUTH_ME).get(5, TimeUnit.SECONDS);
                ResponseEnvelope<?> me2 = client2.send(RequestEnvelope.of(OperationType.AUTH_ME, new EmptyPayloadDto()), OperationType.AUTH_ME).get(5, TimeUnit.SECONDS);
                assertTrue(me1.isOk());
                assertTrue(me2.isOk());

                link(client1, sender, "GeorgePass123!");
                String code = sendPasswordCode(client1, sender);
                ResponseEnvelope<?> wrongSession = rpc(client2, OperationType.PASSWORD_CHANGE_OTP_VERIFY,
                        new PasswordChangeOtpVerifyRequestDto(code));
                assertFalse(wrongSession.isOk());
                assertEquals(ErrorCode.VALIDATION_FAILED.name(), wrongSession.getError().getCode());

                String grant = verifyPasswordCode(client1, code);
                ResponseEnvelope<?> wrongGrantSession = rpc(client2, OperationType.PASSWORD_CHANGE,
                        new PasswordChangeRequestDto("GeorgePass123!", "GeorgeNewPass789#", grant));
                assertFalse(wrongGrantSession.isOk());
                assertEquals(ErrorCode.OTP_REQUIRED.name(), wrongGrantSession.getError().getCode());

                // Client 1 changes password
                ResponseEnvelope<?> passResp = client1.send(RequestEnvelope.of(OperationType.PASSWORD_CHANGE,
                        new PasswordChangeRequestDto("GeorgePass123!", "GeorgeNewPass789#", grant)),
                        OperationType.PASSWORD_CHANGE).get(10, TimeUnit.SECONDS);
                assertTrue(passResp.isOk());

                // Client 1 is retained and can still call AUTH_ME
                ResponseEnvelope<?> me1After = client1.send(RequestEnvelope.of(OperationType.AUTH_ME, new EmptyPayloadDto()), OperationType.AUTH_ME).get(5, TimeUnit.SECONDS);
                assertTrue(me1After.isOk());

                // Client 2 was invalidated and closed: sending on client2 fails with ExecutionException
                Thread.sleep(100);
                CompletableFuture<ResponseEnvelope<Object>> client2Call = client2.send(
                        RequestEnvelope.of(OperationType.AUTH_ME, new EmptyPayloadDto()),
                        OperationType.AUTH_ME
                );
                assertThrows(ExecutionException.class, () -> client2Call.get(3, TimeUnit.SECONDS));
            }
        }
    }

    @Test
    @DisplayName("Idle socket expires and closes gracefully with injected short test timeout (no 10 minute sleep)")
    void testIdleExpiryWithInjectedShortTimeout() throws Exception {
        int shortIdleTimeoutMs = 300;
        ServerConfig config = new ServerConfig(
                "127.0.0.1", 0, 8, 4, 16, 5000, 30000, 10000, shortIdleTimeoutMs
        );

        try (AlgoVisualServer server = new AlgoVisualServer(config, keyManager, appPool)) {
            server.start();
            int port = server.getPort();

            ClientTransportConfig clientConfig = ClientTransportConfig.of("127.0.0.1", port, keyManager.getPublicKeyPin());
            try (ClientAsyncTransport client = new ClientAsyncTransport(clientConfig)) {
                // 1. Initial request establishes connection and encrypted channel
                assertTrue(client.ping().get(5, TimeUnit.SECONDS).isOk(), "Initial PING must succeed");

                // 2. Sit idle past the injected 300ms timeout
                Thread.sleep(500);

                // 3. Subsequent request on expired socket fails because server closed the idle connection
                CompletableFuture<ResponseEnvelope<Object>> future = client.send(
                        RequestEnvelope.of(OperationType.PING, new PingRequestDto()),
                        OperationType.PING
                );
                assertThrows(ExecutionException.class, () -> future.get(3, TimeUnit.SECONDS));
            }
        }
    }
}
