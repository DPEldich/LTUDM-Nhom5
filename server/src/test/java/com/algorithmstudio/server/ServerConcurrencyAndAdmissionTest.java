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

import java.io.OutputStream;
import java.net.Socket;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

public class ServerConcurrencyAndAdmissionTest {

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
    @DisplayName("3 concurrent loopback clients PING simultaneously with independent session UUIDs and request IDs")
    void testThreeConcurrentClientsIndependentPing() throws Exception {
        ServerConfig config = ServerConfig.ofEphemeral(8, 4, 16);
        try (AlgoVisualServer server = new AlgoVisualServer(config, keyManager)) {
            server.start();
            int port = server.getPort();

            int clientCount = 3;
            ExecutorService exec = Executors.newFixedThreadPool(clientCount);
            List<Future<ResponseEnvelope<PingResponseDto>>> futures = new ArrayList<>();
            List<ClientAsyncTransport> clients = new ArrayList<>();

            try {
                for (int i = 0; i < clientCount; i++) {
                    ClientTransportConfig clientConfig = ClientTransportConfig.of("127.0.0.1", port, keyManager.getPublicKeyPin());
                    ClientAsyncTransport client = new ClientAsyncTransport(clientConfig);
                    clients.add(client);
                    futures.add(exec.submit(() -> client.ping().get(5, TimeUnit.SECONDS)));
                }

                Set<String> requestIds = new HashSet<>();
                for (Future<ResponseEnvelope<PingResponseDto>> f : futures) {
                    ResponseEnvelope<PingResponseDto> resp = f.get(5, TimeUnit.SECONDS);
                    assertNotNull(resp);
                    assertTrue(resp.isOk());
                    assertEquals("READY", resp.getData().getStatus());
                    requestIds.add(resp.getRequestId());
                }

                // All 3 request IDs must be distinct UUIDs
                assertEquals(clientCount, requestIds.size(), "Each client must receive an independent distinct requestId");
                assertEquals(3, server.getRegistry().getActiveCount(), "Server registry must track exactly 3 active sessions");

            } finally {
                for (ClientAsyncTransport c : clients) {
                    c.close();
                }
                exec.shutdownNow();
            }
        }
    }

    @Test
    @DisplayName("One bad or tampered disconnecting client leaves other good clients working normally")
    void testTamperedClientLeavesOtherClientsWorking() throws Exception {
        ServerConfig config = ServerConfig.ofEphemeral(8, 4, 16);
        try (AlgoVisualServer server = new AlgoVisualServer(config, keyManager)) {
            server.start();
            int port = server.getPort();

            ClientTransportConfig goodConfig = ClientTransportConfig.of("127.0.0.1", port, keyManager.getPublicKeyPin());
            try (ClientAsyncTransport goodClient1 = new ClientAsyncTransport(goodConfig);
                 ClientAsyncTransport goodClient2 = new ClientAsyncTransport(goodConfig)) {

                // Initial verify
                assertTrue(goodClient1.ping().get(5, TimeUnit.SECONDS).isOk());
                assertTrue(goodClient2.ping().get(5, TimeUnit.SECONDS).isOk());

                // Malicious / corrupted raw socket sends random garbage and closes
                try (Socket badSocket = new Socket("127.0.0.1", port)) {
                    OutputStream out = badSocket.getOutputStream();
                    // Send 4-byte big-endian length prefix followed by invalid garbage
                    out.write(new byte[]{0x00, 0x00, 0x00, 0x10}); // length 16
                    out.write(new byte[]{0x01, 0x02, 0x03, 0x04, 0x05, 0x06, 0x07, 0x08,
                                         0x09, 0x0A, 0x0B, 0x0C, 0x0D, 0x0E, 0x0F, 0x10});
                    out.flush();
                } // badSocket closed

                // Allow brief moment for bad connection cleanup
                Thread.sleep(100);

                // Both good clients must continue to communicate and receive valid responses!
                ResponseEnvelope<PingResponseDto> resp1 = goodClient1.ping().get(5, TimeUnit.SECONDS);
                ResponseEnvelope<PingResponseDto> resp2 = goodClient2.ping().get(5, TimeUnit.SECONDS);

                assertTrue(resp1.isOk());
                assertTrue(resp2.isOk());
                assertEquals("READY", resp1.getData().getStatus());
                assertEquals("READY", resp2.getData().getStatus());
            }
        }
    }

    @Test
    @DisplayName("Bounded admission: maxConnections limit rejects overcapacity and recovers on client disconnect")
    void testBoundedAdmissionRejectionAndRecovery() throws Exception {
        // Configure strict max 2 connections
        ServerConfig config = ServerConfig.ofEphemeral(2, 2, 4);
        try (AlgoVisualServer server = new AlgoVisualServer(config, keyManager)) {
            server.start();
            int port = server.getPort();

            ClientTransportConfig clientConfig = ClientTransportConfig.of("127.0.0.1", port, keyManager.getPublicKeyPin());

            ClientAsyncTransport client1 = new ClientAsyncTransport(clientConfig);
            ClientAsyncTransport client2 = new ClientAsyncTransport(clientConfig);

            try {
                // Admit client 1 and client 2
                assertTrue(client1.ping().get(5, TimeUnit.SECONDS).isOk());
                assertTrue(client2.ping().get(5, TimeUnit.SECONDS).isOk());
                assertEquals(2, server.getRegistry().getActiveCount());

                // 3rd client attempts connection: overcapacity!
                // Server should reject by closing the 3rd connection promptly
                ClientAsyncTransport client3 = new ClientAsyncTransport(clientConfig);
                try {
                    CompletableFuture<ResponseEnvelope<PingResponseDto>> f3 = client3.ping();
                    assertThrows(ExecutionException.class, () -> f3.get(3, TimeUnit.SECONDS));
                } finally {
                    client3.close();
                }

                // Existing 2 connections remain fully operational
                assertTrue(client1.ping().get(5, TimeUnit.SECONDS).isOk());
                assertTrue(client2.ping().get(5, TimeUnit.SECONDS).isOk());
                assertEquals(2, server.getRegistry().getActiveCount());

                // Disconnect client 1
                client1.close();
                Thread.sleep(100);
                assertEquals(1, server.getRegistry().getActiveCount());

                // Now client 4 can connect successfully
                try (ClientAsyncTransport client4 = new ClientAsyncTransport(clientConfig)) {
                    ResponseEnvelope<PingResponseDto> resp4 = client4.ping().get(5, TimeUnit.SECONDS);
                    assertTrue(resp4.isOk());
                    assertEquals("READY", resp4.getData().getStatus());
                    assertEquals(2, server.getRegistry().getActiveCount());
                }

            } finally {
                client1.close();
                client2.close();
            }
        }
    }
}
