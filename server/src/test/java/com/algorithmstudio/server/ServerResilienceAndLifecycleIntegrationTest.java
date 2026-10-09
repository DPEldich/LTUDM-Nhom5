package com.algorithmstudio.server;

import com.algorithmstudio.protocol.crypto.CryptoConstants;
import com.algorithmstudio.protocol.dto.auth.*;
import com.algorithmstudio.protocol.envelope.OperationType;
import com.algorithmstudio.protocol.envelope.RequestEnvelope;
import com.algorithmstudio.protocol.envelope.ResponseEnvelope;
import com.algorithmstudio.protocol.error.ErrorCode;
import com.algorithmstudio.protocol.transport.ClientAsyncTransport;
import com.algorithmstudio.protocol.transport.ClientTransportConfig;
import com.algorithmstudio.server.config.ServerConfig;
import com.algorithmstudio.server.persistence.config.DatabaseConfig;
import com.algorithmstudio.server.persistence.migration.DatabaseMigrator;
import com.algorithmstudio.server.persistence.pool.DatabaseConnectionPool;
import com.algorithmstudio.server.security.ServerKeyManager;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * BE-10 Resilience, Database-Unavailable, and Lifecycle Integration Test.
 *
 * Verifies:
 * 1. Database unavailable handled gracefully via isolated finite-timeout fixture (live DB is NOT stopped).
 *    Returns DATABASE_UNAVAILABLE, retryable=true, and server remains healthy.
 * 2. Server down and restart lifecycle: persisted state survives restart, but client reconnect MUST re-login.
 * 3. Malformed frame (negative length or length > max allowed request limit) immediately closes connection.
 * 4. Tampered ciphertext or corrupted authentication tag fails closed and drops session.
 */
public class ServerResilienceAndLifecycleIntegrationTest {

    private static DatabaseConfig migratorConfig;
    private static DatabaseConfig appConfig;
    private static Connection migratorConn;
    private static String testSchema;
    private static boolean ownSchemaCreated = false;
    private static DatabaseConnectionPool appPool;
    private static ServerKeyManager keyManager;

    @BeforeAll
    static void setUpAll() throws Exception {
        Path migPath = Files.exists(Paths.get("config/migration.properties"))
                ? Paths.get("config/migration.properties")
                : Paths.get("../config/migration.properties");
        migratorConfig = DatabaseConfig.loadMigrationConfig(migPath);

        Path srvPath = Files.exists(Paths.get("config/server.properties"))
                ? Paths.get("config/server.properties")
                : Paths.get("../config/server.properties");
        appConfig = DatabaseConfig.loadServerConfig(srvPath);

        migratorConn = DatabaseConfig.createConnection(migratorConfig);

        testSchema = "test_be10_resilience_" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        try (Statement stmt = migratorConn.createStatement()) {
            stmt.execute("CREATE SCHEMA " + DatabaseMigrator.quoteIdentifier(testSchema) +
                    " AUTHORIZATION " + DatabaseMigrator.quoteIdentifier(migratorConfig.getUser()));
        }
        ownSchemaCreated = true;

        int applied = DatabaseMigrator.migrate(migratorConn, testSchema, appConfig.getUser());
        assertTrue(applied >= 1, "Migrations must be applied to test schema");

        DatabaseConfig isolatedConfig = appConfig.withSchema(testSchema).withPoolSize(1, 4);
        appPool = new DatabaseConnectionPool(isolatedConfig);

        KeyPairGenerator kpg = KeyPairGenerator.getInstance(CryptoConstants.RSA_ALGORITHM);
        kpg.initialize(CryptoConstants.RSA_KEY_SIZE_BITS);
        KeyPair kp = kpg.generateKeyPair();
        keyManager = new ServerKeyManager("algovisual_be10_resilience", kp.getPrivate(), kp.getPublic());
    }

    @AfterAll
    static void tearDownAll() {
        Throwable cleanupError = null;
        if (appPool != null) {
            try {
                appPool.close();
            } catch (Exception e) {
                cleanupError = e;
            }
        }
        if (migratorConn != null) {
            try {
                if (testSchema != null && ownSchemaCreated) {
                    try (Statement stmt = migratorConn.createStatement()) {
                        stmt.execute("DROP SCHEMA IF EXISTS " + DatabaseMigrator.quoteIdentifier(testSchema) + " CASCADE");
                    }
                }
            } catch (Exception e) {
                if (cleanupError == null) cleanupError = e;
            } finally {
                try {
                    migratorConn.close();
                } catch (Exception e) {
                    if (cleanupError == null) cleanupError = e;
                }
            }
        }
        if (cleanupError != null) {
            fail("Cleanup failed: " + cleanupError.getMessage(), cleanupError);
        }
    }

    @Test
    @DisplayName("DB unavailable using owned loopback proxy outage returns DATABASE_UNAVAILABLE and server remains healthy")
    void testDatabaseUnavailableReturnsCleanErrorWithoutCrashingServer() throws Exception {
        // Construct an owned loopback PostgreSQL proxy forwarding to the live configured database.
        // The pool is initialized through the proxy, then ONLY owned proxy connections are dropped/disabled.
        // Live PostgreSQL is never stopped or disturbed, and unrelated DB sessions are untouched.
        try (OwnedPostgresTcpProxy proxy = new OwnedPostgresTcpProxy(appConfig.getHost(), appConfig.getPort())) {
            DatabaseConfig proxyConfig = appConfig
                    .withSchema(testSchema)
                    .withPort(proxy.getProxyPort())
                    .withPoolSize(1, 1)
                    .withConnectionTimeoutMs(1000);

            // Pool initializes successfully while proxy is active (respecting production fail-fast defaults)
            try (DatabaseConnectionPool proxyPool = new DatabaseConnectionPool(proxyConfig)) {

                // Now simulate DB outage by dropping and disabling ONLY owned proxy connections
                proxy.dropAndDisableConnections();

                ServerConfig srvConfig = ServerConfig.ofEphemeral(4, 2, 8);
                try (AlgoVisualServer server = new AlgoVisualServer(srvConfig, keyManager, proxyPool)) {
                    server.start();
                    int port = server.getPort();

                    ClientTransportConfig clientConfig = ClientTransportConfig.of("127.0.0.1", port, keyManager.getPublicKeyPin());
                    try (ClientAsyncTransport client = new ClientAsyncTransport(clientConfig)) {

                        // PING succeeds because it does not require database
                        ResponseEnvelope<PingResponseDto> pingResp = client.ping().get(5, TimeUnit.SECONDS);
                        assertTrue(pingResp.isOk());
                        assertEquals("READY", pingResp.getData().getStatus());

                        // Attempt AUTH_LOGIN when DB acquire fails via disabled proxy
                        RequestEnvelope<LoginRequestDto> loginReq = RequestEnvelope.of(
                                OperationType.AUTH_LOGIN,
                                new LoginRequestDto("any_user", "Password123!")
                        );

                        ResponseEnvelope<?> loginResp = client.send(loginReq, OperationType.AUTH_LOGIN).get(10, TimeUnit.SECONDS);

                        assertNotNull(loginResp);
                        assertFalse(loginResp.isOk(), "Login must fail when DB is unavailable");
                        assertNotNull(loginResp.getError(), "Error payload must be present");
                        assertEquals(ErrorCode.DATABASE_UNAVAILABLE.name(), loginResp.getError().getCode(),
                                "Error code must be DATABASE_UNAVAILABLE");
                        assertTrue(loginResp.getError().isRetryable(), "Database unavailable errors must be marked retryable");

                        // Server is still completely alive and healthy!
                        ResponseEnvelope<PingResponseDto> subsequentPing = client.ping().get(5, TimeUnit.SECONDS);
                        assertTrue(subsequentPing.isOk());
                        assertEquals("READY", subsequentPing.getData().getStatus());
                    }
                }
            }
        }
    }

    @Test
    @DisplayName("Server restart: data persists in PostgreSQL, but reconnect MUST re-login")
    void testServerDownRestartAndReconnectMustRelogin() throws Exception {
        ServerConfig srvConfig1 = ServerConfig.ofEphemeral(4, 2, 8);
        int port1;
        String username = "restart_user_" + UUID.randomUUID().toString().substring(0, 6);
        String password = "RestartPassword123!";

        // Phase 1: Start Server 1, register user, login, verify AUTH_ME
        try (AlgoVisualServer server1 = new AlgoVisualServer(srvConfig1, keyManager, appPool)) {
            server1.start();
            port1 = server1.getPort();

            ClientTransportConfig cfg1 = ClientTransportConfig.of("127.0.0.1", port1, keyManager.getPublicKeyPin());
            try (ClientAsyncTransport client1 = new ClientAsyncTransport(cfg1)) {
                // Register
                ResponseEnvelope<?> regResp = client1.send(
                        RequestEnvelope.of(OperationType.AUTH_REGISTER, new RegisterRequestDto(username, password, "Restart User", "Nam", "1990-01-01")),
                        OperationType.AUTH_REGISTER
                ).get(5, TimeUnit.SECONDS);
                assertTrue(regResp.isOk());

                // Login
                ResponseEnvelope<?> loginResp = client1.send(
                        RequestEnvelope.of(OperationType.AUTH_LOGIN, new LoginRequestDto(username, password)),
                        OperationType.AUTH_LOGIN
                ).get(5, TimeUnit.SECONDS);
                assertTrue(loginResp.isOk());

                // AUTH_ME succeeds
                ResponseEnvelope<?> meResp = client1.send(
                        RequestEnvelope.of(OperationType.AUTH_ME, new EmptyPayloadDto()),
                        OperationType.AUTH_ME
                ).get(5, TimeUnit.SECONDS);
                assertTrue(meResp.isOk());
            }
            // Server 1 stops on exit of try-with-resources
        }

        // Phase 2: Start Server 2 on a new port using the SAME database pool
        ServerConfig srvConfig2 = ServerConfig.ofEphemeral(4, 2, 8);
        try (AlgoVisualServer server2 = new AlgoVisualServer(srvConfig2, keyManager, appPool)) {
            server2.start();
            int port2 = server2.getPort();

            ClientTransportConfig cfg2 = ClientTransportConfig.of("127.0.0.1", port2, keyManager.getPublicKeyPin());
            try (ClientAsyncTransport client2 = new ClientAsyncTransport(cfg2)) {
                // Client connects and attempts AUTH_ME BEFORE login
                ResponseEnvelope<?> meBeforeLogin = client2.send(
                        RequestEnvelope.of(OperationType.AUTH_ME, new EmptyPayloadDto()),
                        OperationType.AUTH_ME
                ).get(5, TimeUnit.SECONDS);

                // MUST fail with UNAUTHENTICATED: reconnection requires a fresh login!
                assertFalse(meBeforeLogin.isOk(), "Prior principal must not persist across reconnect");
                assertEquals(ErrorCode.UNAUTHENTICATED.name(), meBeforeLogin.getError().getCode());

                // Now log in with the previously created user
                ResponseEnvelope<?> loginResp2 = client2.send(
                        RequestEnvelope.of(OperationType.AUTH_LOGIN, new LoginRequestDto(username, password)),
                        OperationType.AUTH_LOGIN
                ).get(5, TimeUnit.SECONDS);

                assertTrue(loginResp2.isOk(), "Login must succeed because account persisted in PostgreSQL across server restart");

                // AUTH_ME now succeeds
                ResponseEnvelope<?> meAfterLogin = client2.send(
                        RequestEnvelope.of(OperationType.AUTH_ME, new EmptyPayloadDto()),
                        OperationType.AUTH_ME
                ).get(5, TimeUnit.SECONDS);

                assertTrue(meAfterLogin.isOk());
                AuthProfileResponseDto profile = (AuthProfileResponseDto) meAfterLogin.getData();
                assertEquals(username, profile.getProfile().getUsername());
            }
        }
    }

    @Test
    @DisplayName("Malformed frame with excessive length or negative length is rejected immediately")
    void testMalformedFrameImmediatelyClosesConnection() throws Exception {
        ServerConfig srvConfig = ServerConfig.ofEphemeral(4, 2, 8);
        try (AlgoVisualServer server = new AlgoVisualServer(srvConfig, keyManager, appPool)) {
            server.start();
            int port = server.getPort();

            // Case A: Excessive length (100 MiB = 0x06400000 > max frame 4 MiB)
            try (Socket sock = new Socket("127.0.0.1", port)) {
                sock.setSoTimeout(3000);
                OutputStream out = sock.getOutputStream();
                InputStream in = sock.getInputStream();
                // 4-byte big-endian length prefix: 100 MiB
                out.write(new byte[]{0x06, 0x40, 0x00, 0x00});
                out.flush();

                // Drain any buffered SERVER_HELLO bytes emitted by server until EOF (-1)
                byte[] buf = new byte[1024];
                int total = 0;
                int n;
                while ((n = in.read(buf)) != -1) {
                    total += n;
                    assertTrue(total < 64 * 1024, "Server must not send unbounded data");
                }
                // in.read returned -1: connection was cleanly closed by server
            }

            // Case B: Negative length (0xFFFFFFFF = -1)
            try (Socket sock = new Socket("127.0.0.1", port)) {
                sock.setSoTimeout(3000);
                OutputStream out = sock.getOutputStream();
                InputStream in = sock.getInputStream();
                out.write(new byte[]{(byte) 0xFF, (byte) 0xFF, (byte) 0xFF, (byte) 0xFF});
                out.flush();

                byte[] buf = new byte[1024];
                int total = 0;
                int n;
                while ((n = in.read(buf)) != -1) {
                    total += n;
                    assertTrue(total < 64 * 1024, "Server must not send unbounded data");
                }
                // in.read returned -1: connection was cleanly closed by server
            }
        }
    }

    @Test
    @DisplayName("Post-handshake AEAD tamper: mutated ciphertext/tag fails closed, closes connection, and leaves healthy clients unaffected")
    void testPostHandshakeTamperedCiphertextFailsClosedAndDoesNotAffectHealthyClients() throws Exception {
        ServerConfig srvConfig = ServerConfig.ofEphemeral(4, 2, 8);
        try (AlgoVisualServer server = new AlgoVisualServer(srvConfig, keyManager, appPool)) {
            server.start();
            int port = server.getPort();

            // Wrap PING handler on server dispatcher to assert exact dispatch count:
            // healthy before = 1, corrupted request closure = still 1 (not dispatched), healthy after = 2
            java.util.concurrent.atomic.AtomicInteger pingCount = new java.util.concurrent.atomic.AtomicInteger(0);
            com.algorithmstudio.server.dispatcher.OperationHandler origPing = server.getDispatcher().getHandler(OperationType.PING);
            server.getDispatcher().registerHandler(OperationType.PING, (req, ctx) -> {
                pingCount.incrementAndGet();
                return origPing.handle(req, ctx);
            });

            // Establish a healthy concurrent client
            ClientTransportConfig healthyCfg = ClientTransportConfig.of("127.0.0.1", port, keyManager.getPublicKeyPin());
            try (ClientAsyncTransport healthyClient = new ClientAsyncTransport(healthyCfg)) {
                ResponseEnvelope<PingResponseDto> initialPing = healthyClient.ping().get(5, TimeUnit.SECONDS);
                assertTrue(initialPing.isOk());
                assertEquals(1, pingCount.get(), "Initial healthy ping must dispatch handler once");

                // Perform real successful cryptographic handshake on a dedicated client channel
                try (com.algorithmstudio.protocol.crypto.EncryptedChannel clientChannel =
                             com.algorithmstudio.protocol.crypto.ClientHandshakeHandler.connect(
                                     "127.0.0.1", port, keyManager.getPublicKeyPin(), 2000, 2000)) {

                    assertTrue(clientChannel.isOpen(), "Client channel must be successfully negotiated and open");

                    // Construct a valid encrypted request envelope
                    RequestEnvelope<PingRequestDto> pingReq = RequestEnvelope.of(OperationType.PING, new PingRequestDto());
                    byte[] plaintext = com.algorithmstudio.protocol.codec.ProtocolJsonCodec.encodeRequest(pingReq);

                    long seq = clientChannel.getSendSequence();
                    com.algorithmstudio.protocol.crypto.AadHeader header =
                            new com.algorithmstudio.protocol.crypto.AadHeader(clientChannel.getSendDirection(), seq, clientChannel.getSessionId());
                    byte[] aadBytes = header.pack();

                    byte[] noncePrefix = getSendNoncePrefix(clientChannel);
                    byte[] nonce = com.algorithmstudio.protocol.crypto.AadHeader.constructNonce(noncePrefix, seq);

                    javax.crypto.SecretKey sendKey = getSendKey(clientChannel);
                    byte[] cipherWithTag = null;
                    try {
                        cipherWithTag = com.algorithmstudio.protocol.crypto.AesGcmCipher.encrypt(sendKey, nonce, aadBytes, plaintext);

                        // Tamper with the ciphertext by flipping a bit in the encrypted payload
                        cipherWithTag[0] ^= 0x01;

                        byte[] wireBody = new byte[CryptoConstants.AAD_HEADER_LENGTH_BYTES + cipherWithTag.length];
                        System.arraycopy(aadBytes, 0, wireBody, 0, CryptoConstants.AAD_HEADER_LENGTH_BYTES);
                        System.arraycopy(cipherWithTag, 0, wireBody, CryptoConstants.AAD_HEADER_LENGTH_BYTES, cipherWithTag.length);

                        // Write tampered frame directly to the connected socket output stream
                        com.algorithmstudio.protocol.frame.FrameWriter.writeFrame(
                                clientChannel.getSocket().getOutputStream(), wireBody, com.algorithmstudio.protocol.frame.FrameLimits.REQUEST_MAX_BYTES);

                        // Assert bounded closure on tampered connection: server must fail closed and close connection (EOF)
                        clientChannel.getSocket().setSoTimeout(2000);
                        InputStream in = clientChannel.getSocket().getInputStream();
                        byte[] drain = new byte[512];
                        int total = 0;
                        int n;
                        while ((n = in.read(drain)) != -1) {
                            total += n;
                            assertTrue(total < 64 * 1024, "Server must not stream unbounded data on tamper");
                        }
                        // in.read returned -1: connection was cleanly terminated by server
                    } finally {
                        // Promptly wipe in-memory secret byte copies
                        Arrays.fill(noncePrefix, (byte) 0);
                        if (cipherWithTag != null) {
                            Arrays.fill(cipherWithTag, (byte) 0);
                        }
                    }

                    // Item D: Post-handshake tamper must assert handler NOT dispatched!
                    assertEquals(1, pingCount.get(), "Corrupted frame must fail closed and NOT dispatch to handler; count must remain 1");
                }

                // Assert healthy client continues functioning without interruption
                ResponseEnvelope<PingResponseDto> healthyPingAfter = healthyClient.ping().get(5, TimeUnit.SECONDS);
                assertTrue(healthyPingAfter.isOk(), "Healthy client must be completely unaffected by peer AEAD tamper");
                assertEquals("READY", healthyPingAfter.getData().getStatus());
                assertEquals(2, pingCount.get(), "Subsequent healthy ping must dispatch handler, bringing count to 2");
            }
        }
    }

    @Test
    @DisplayName("Malformed handshake frame fails closed and server closes connection cleanly")
    void testMalformedHandshakeFrameFailsClosed() throws Exception {
        ServerConfig srvConfig = ServerConfig.ofEphemeral(4, 2, 8);
        try (AlgoVisualServer server = new AlgoVisualServer(srvConfig, keyManager, appPool)) {
            server.start();
            int port = server.getPort();

            try (Socket sock = new Socket("127.0.0.1", port)) {
                sock.setSoTimeout(3000);
                OutputStream out = sock.getOutputStream();
                InputStream in = sock.getInputStream();

                // Send frame of length 64 containing garbage bytes
                out.write(new byte[]{0x00, 0x00, 0x00, 0x40});
                byte[] garbage = new byte[64];
                Arrays.fill(garbage, (byte) 0xAA);
                out.write(garbage);
                out.flush();

                // Drain buffered bytes until EOF (-1)
                byte[] buf = new byte[1024];
                int total = 0;
                int n;
                while ((n = in.read(buf)) != -1) {
                    total += n;
                    assertTrue(total < 64 * 1024, "Server must not send unbounded data");
                }
                // in.read returned -1: socket was closed by server
            }
        }
    }

    /**
     * Test fixture: Owned loopback PostgreSQL TCP proxy.
     * Forwards loopback traffic to live PostgreSQL and enables dropping/disabling
     * ONLY owned proxy connections without stopping or disturbing user's live DB.
     */
    static class OwnedPostgresTcpProxy implements AutoCloseable {
        private final ServerSocket serverSocket;
        private final int proxyPort;
        private final String targetHost;
        private final int targetPort;
        // Bounded small executor adequate for 1 pool connection (accept loop + bidirectional pipes)
        private final java.util.concurrent.ExecutorService executor = java.util.concurrent.Executors.newFixedThreadPool(6);
        private final List<Socket> clientSockets = new java.util.concurrent.CopyOnWriteArrayList<>();
        private final List<Socket> targetSockets = new java.util.concurrent.CopyOnWriteArrayList<>();
        private final java.util.concurrent.atomic.AtomicBoolean active = new java.util.concurrent.atomic.AtomicBoolean(true);

        OwnedPostgresTcpProxy(String targetHost, int targetPort) throws Exception {
            this.targetHost = targetHost;
            this.targetPort = targetPort;
            this.serverSocket = new ServerSocket(0, 50, java.net.InetAddress.getByName("127.0.0.1"));
            this.proxyPort = serverSocket.getLocalPort();
            executor.submit(this::acceptLoop);
        }

        int getProxyPort() {
            return proxyPort;
        }

        private void acceptLoop() {
            while (active.get() && !serverSocket.isClosed()) {
                Socket client = null;
                Socket target = null;
                try {
                    client = serverSocket.accept();
                    if (!active.get()) {
                        closeQuietly(client);
                        break;
                    }
                    clientSockets.add(client);

                    target = new Socket();
                    // Explicit finite connect timeout (3000ms)
                    target.connect(new java.net.InetSocketAddress(targetHost, targetPort), 3000);
                    targetSockets.add(target);

                    final Socket c = client;
                    final Socket t = target;
                    executor.submit(() -> pipe(c, t));
                    executor.submit(() -> pipe(t, c));
                } catch (Exception e) {
                    closeQuietly(client);
                    closeQuietly(target);
                    if (!active.get() || serverSocket.isClosed()) {
                        break;
                    }
                }
            }
        }

        private void pipe(Socket src, Socket dst) {
            byte[] buf = new byte[8192];
            try (InputStream in = src.getInputStream(); OutputStream out = dst.getOutputStream()) {
                int n;
                while (active.get() && (n = in.read(buf)) != -1) {
                    out.write(buf, 0, n);
                    out.flush();
                }
            } catch (Exception ignored) {
            } finally {
                // Close both directions on failure or EOF
                closeQuietly(src);
                closeQuietly(dst);
            }
        }

        void dropAndDisableConnections() {
            active.set(false);
            try {
                serverSocket.close();
            } catch (Exception ignored) {}
            for (Socket s : clientSockets) {
                closeQuietly(s);
            }
            for (Socket s : targetSockets) {
                closeQuietly(s);
            }
        }

        private static void closeQuietly(Socket s) {
            try {
                if (s != null && !s.isClosed()) s.close();
            } catch (Exception ignored) {}
        }

        @Override
        public void close() throws Exception {
            dropAndDisableConnections();
            executor.shutdownNow();
            if (!executor.awaitTermination(3, TimeUnit.SECONDS)) {
                throw new IllegalStateException("OwnedPostgresTcpProxy executor did not terminate within 3 seconds");
            }
        }
    }

    private static javax.crypto.SecretKey getSendKey(com.algorithmstudio.protocol.crypto.EncryptedChannel channel) throws Exception {
        java.lang.reflect.Field field = com.algorithmstudio.protocol.crypto.EncryptedChannel.class.getDeclaredField("sendKey");
        field.setAccessible(true);
        return (javax.crypto.SecretKey) field.get(channel);
    }

    private static byte[] getSendNoncePrefix(com.algorithmstudio.protocol.crypto.EncryptedChannel channel) throws Exception {
        java.lang.reflect.Field field = com.algorithmstudio.protocol.crypto.EncryptedChannel.class.getDeclaredField("sendNoncePrefix");
        field.setAccessible(true);
        byte[] arr = (byte[]) field.get(channel);
        return arr.clone();
    }
}
