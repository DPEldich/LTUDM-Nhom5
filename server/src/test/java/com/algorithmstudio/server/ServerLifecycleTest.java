package com.algorithmstudio.server;

import com.algorithmstudio.protocol.crypto.CryptoConstants;
import com.algorithmstudio.protocol.dto.auth.PingResponseDto;
import com.algorithmstudio.protocol.envelope.ResponseEnvelope;
import com.algorithmstudio.protocol.transport.ClientAsyncTransport;
import com.algorithmstudio.protocol.transport.ClientTransportConfig;
import com.algorithmstudio.server.config.ServerConfig;
import com.algorithmstudio.server.security.ServerKeyManager;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.net.ServerSocket;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

public class ServerLifecycleTest {

    private static KeyPair serverKeyPair;
    private static ServerKeyManager keyManager;

    @BeforeAll
    static void setupKeys() throws Exception {
        KeyPairGenerator kpg = KeyPairGenerator.getInstance(CryptoConstants.RSA_ALGORITHM);
        kpg.initialize(CryptoConstants.RSA_KEY_SIZE_BITS);
        serverKeyPair = kpg.generateKeyPair();
        keyManager = new ServerKeyManager("algovisual_server", serverKeyPair.getPrivate(), serverKeyPair.getPublic());
    }

    @Test
    @DisplayName("Ephemeral port 0 start, PING RPC execution, and idempotent close")
    void testEphemeralLifecycleAndPing() throws Exception {
        ServerConfig config = ServerConfig.ofEphemeral(8, 4, 16);
        AlgoVisualServer server = new AlgoVisualServer(config, keyManager);

        assertFalse(server.isRunning());
        assertEquals(-1, server.getPort());

        server.start();
        assertTrue(server.isRunning());
        int boundPort = server.getPort();
        assertTrue(boundPort > 0, "Bound port must be a valid ephemeral port (> 0)");

        // Client connects and performs real PING over encrypted channel
        ClientTransportConfig clientConfig = ClientTransportConfig.of("127.0.0.1", boundPort, keyManager.getPublicKeyPin());
        try (ClientAsyncTransport client = new ClientAsyncTransport(clientConfig)) {
            CompletableFuture<ResponseEnvelope<PingResponseDto>> future = client.ping();
            ResponseEnvelope<PingResponseDto> resp = future.get(5, TimeUnit.SECONDS);

            assertNotNull(resp);
            assertTrue(resp.isOk());
            assertNotNull(resp.getData());
            assertEquals("READY", resp.getData().getStatus());
            assertEquals(1, resp.getData().getProtocolVersion());
            assertNotNull(resp.getData().getServerTime());
        }

        // Idempotent close
        server.close();
        assertFalse(server.isRunning());
        assertDoesNotThrow(server::close, "Calling close() multiple times must be idempotent");
    }

    @Test
    @DisplayName("Port can be rebound immediately after server close")
    void testPortCanRebindAfterShutdown() throws Exception {
        ServerConfig config = ServerConfig.ofEphemeral(4, 2, 8);
        int ephemeralPort;

        try (AlgoVisualServer server1 = new AlgoVisualServer(config, keyManager)) {
            server1.start();
            ephemeralPort = server1.getPort();
            assertTrue(server1.isRunning());
        } // server1 closed here

        // Prove port can be bound again
        try (ServerSocket probe = new ServerSocket(ephemeralPort)) {
            assertTrue(probe.isBound());
            assertEquals(ephemeralPort, probe.getLocalPort());
        }
    }

    @Test
    @DisplayName("ConnectionRegistry shutdown state prevents late admission and negative counters")
    void testRegistryShutdownPreventsLateAcquire() {
        com.algorithmstudio.server.connection.ConnectionRegistry registry =
                new com.algorithmstudio.server.connection.ConnectionRegistry(5);
        assertTrue(registry.tryAcquireSlot());
        assertEquals(1, registry.getActiveCount());

        registry.closeAll();
        assertTrue(registry.isClosed());
        assertEquals(0, registry.getActiveCount());

        // Late acquire slot must fail
        assertFalse(registry.tryAcquireSlot(), "Late tryAcquireSlot after closeAll must return false");
        assertEquals(0, registry.getActiveCount(), "Active count must remain 0");

        // Release slot cannot make counter negative
        registry.releaseSlot();
        assertEquals(0, registry.getActiveCount(), "Active count must never be negative");
    }
}
