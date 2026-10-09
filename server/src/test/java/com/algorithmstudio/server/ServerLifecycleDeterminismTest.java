package com.algorithmstudio.server;

import com.algorithmstudio.protocol.crypto.CryptoConstants;
import com.algorithmstudio.protocol.crypto.EncryptedChannel;
import com.algorithmstudio.protocol.dto.auth.PingRequestDto;
import com.algorithmstudio.protocol.dto.auth.PingResponseDto;
import com.algorithmstudio.protocol.envelope.OperationType;
import com.algorithmstudio.protocol.envelope.RequestEnvelope;
import com.algorithmstudio.protocol.envelope.ResponseEnvelope;
import com.algorithmstudio.protocol.error.ErrorCode;
import com.algorithmstudio.protocol.transport.ClientAsyncTransport;
import com.algorithmstudio.protocol.transport.ClientTransportConfig;
import com.algorithmstudio.server.config.ServerConfig;
import com.algorithmstudio.server.connection.WriteDeadlineGuard;
import com.algorithmstudio.server.security.ServerKeyManager;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

public class ServerLifecycleDeterminismTest {

    private static KeyPair serverKeyPair;
    private static ServerKeyManager keyManager;
    private static final SecureRandom RANDOM = new SecureRandom();

    @BeforeAll
    static void setupKeys() throws Exception {
        KeyPairGenerator kpg = KeyPairGenerator.getInstance(CryptoConstants.RSA_ALGORITHM);
        kpg.initialize(CryptoConstants.RSA_KEY_SIZE_BITS);
        serverKeyPair = kpg.generateKeyPair();
        keyManager = new ServerKeyManager("algovisual_server", serverKeyPair.getPrivate(), serverKeyPair.getPublic());
    }

    private static record ChannelPair(EncryptedChannel clientChannel, EncryptedChannel serverChannel) implements AutoCloseable {
        @Override
        public void close() throws Exception {
            clientChannel.close();
            serverChannel.close();
        }
    }

    private static ChannelPair createConnectedLoopbackChannels() throws Exception {
        UUID sessionId = UUID.randomUUID();
        byte[] aesKeyC2S = new byte[32];
        byte[] aesKeyS2C = new byte[32];
        byte[] clientNoncePrefix = new byte[4];
        byte[] serverNoncePrefix = new byte[4];
        RANDOM.nextBytes(aesKeyC2S);
        RANDOM.nextBytes(aesKeyS2C);
        RANDOM.nextBytes(clientNoncePrefix);
        RANDOM.nextBytes(serverNoncePrefix);

        try (ServerSocket serverSocket = new ServerSocket(0)) {
            int port = serverSocket.getLocalPort();
            ExecutorService exec = Executors.newSingleThreadExecutor();
            Future<Socket> serverAcceptedFuture = exec.submit(serverSocket::accept);

            Socket clientSocket = new Socket("127.0.0.1", port);
            Socket serverSocketAccepted = serverAcceptedFuture.get();
            exec.shutdown();

            EncryptedChannel clientChannel = EncryptedChannel.forClient(
                    clientSocket, sessionId, aesKeyC2S, aesKeyS2C, clientNoncePrefix, serverNoncePrefix);
            EncryptedChannel serverChannel = EncryptedChannel.forServer(
                    serverSocketAccepted, sessionId, aesKeyC2S, aesKeyS2C, clientNoncePrefix, serverNoncePrefix);

            return new ChannelPair(clientChannel, serverChannel);
        }
    }

    @Test
    @DisplayName("Next legitimate RPC immediately after response succeeds without false pipelining error")
    void testNextLegitimateRpcImmediatelyAfterResponseSucceeds() throws Exception {
        ServerConfig config = ServerConfig.ofEphemeral(8, 2, 4);
        try (AlgoVisualServer server = new AlgoVisualServer(config, keyManager)) {
            server.start();
            int port = server.getPort();

            ClientTransportConfig clientConfig = ClientTransportConfig.of("127.0.0.1", port, keyManager.getPublicKeyPin());
            try (ClientAsyncTransport client = new ClientAsyncTransport(clientConfig)) {
                // Sequential pipelining: send 10 RPCs consecutively where next request is sent
                // immediately upon receiving previous response
                for (int i = 0; i < 10; i++) {
                    ResponseEnvelope<PingResponseDto> resp = client.ping().get(3, TimeUnit.SECONDS);
                    assertNotNull(resp);
                    assertTrue(resp.isOk(), "Sequential RPC #" + i + " must succeed");
                    assertEquals("READY", resp.getData().getStatus());
                }
            }
        }
    }

    @Test
    @DisplayName("Stale write watchdog timer cannot close subsequent healthy RPCs")
    void testStaleTimerCannotCloseNextRpc() throws Exception {
        ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();
        try (ChannelPair pair = createConnectedLoopbackChannels()) {
            EncryptedChannel channel = pair.serverChannel();
            assertTrue(channel.isOpen());

            // Guard with 50ms timeout
            WriteDeadlineGuard guard = new WriteDeadlineGuard(channel, scheduler, 50);

            // Disarm promptly before deadline expires
            boolean disarmed = guard.disarm();
            assertTrue(disarmed, "Guard must be successfully disarmed");

            // Wait 120ms so the scheduled watchdog runnable definitely executes
            Thread.sleep(120);

            // Channel must NOT be closed because guard was disarmed before expiry!
            assertTrue(channel.isOpen(), "Stale watchdog must NEVER close the channel after successful disarm");

        } finally {
            scheduler.shutdownNow();
        }
    }

    @Test
    @DisplayName("Callback queues NEW request that survives old connection failure cleanup")
    void testCallbackQueuesNewRequestSurvivingOldCleanup() throws Exception {
        ServerConfig config = ServerConfig.ofEphemeral(8, 2, 4);
        try (AlgoVisualServer server = new AlgoVisualServer(config, keyManager)) {
            server.start();
            int port = server.getPort();

            AtomicInteger callCount = new AtomicInteger(0);
            server.getDispatcher().registerHandler(OperationType.PING, (req, ctx) -> {
                int call = callCount.incrementAndGet();
                if (call == 1) {
                    // First call fails closed by closing connection context
                    ctx.closeQuietly();
                    throw new RuntimeException("Simulated connection drop on first call");
                }
                return ResponseEnvelope.success(req.getRequestId(), PingResponseDto.ready());
            });

            ClientTransportConfig clientConfig = ClientTransportConfig.of("127.0.0.1", port, keyManager.getPublicKeyPin());
            try (ClientAsyncTransport client = new ClientAsyncTransport(clientConfig)) {
                CompletableFuture<ResponseEnvelope<PingResponseDto>> first = client.ping();

                // Synchronous callback on first failure queues a NEW request
                CompletableFuture<ResponseEnvelope<PingResponseDto>> second = new CompletableFuture<>();
                first.whenComplete((res, ex) -> {
                    // This callback runs when first RPC fails
                    client.ping().whenComplete((res2, ex2) -> {
                        if (ex2 != null) second.completeExceptionally(ex2);
                        else second.complete(res2);
                    });
                });

                // First must fail
                try {
                    first.get(3, TimeUnit.SECONDS);
                    fail("First call must fail due to connection drop");
                } catch (ExecutionException expected) {}

                // Second must survive old session cleanup, connect fresh session, and succeed!
                ResponseEnvelope<PingResponseDto> resp2 = second.get(5, TimeUnit.SECONDS);
                assertNotNull(resp2);
                assertTrue(resp2.isOk(), "New request queued in callback must survive and succeed on new session");
            }
        }
    }

    @Test
    @DisplayName("Timeout vs completion forced barrier: exactly one terminal response winner")
    void testTimeoutVsCompletionBarrier() throws Exception {
        // Compute deadline 400ms
        ServerConfig config = new ServerConfig("127.0.0.1", 0, 8, 2, 4, 5000, 30000, 400, 600000);
        try (AlgoVisualServer server = new AlgoVisualServer(config, keyManager)) {
            server.start();
            int port = server.getPort();

            // Handler that completes right at the 400ms boundary
            server.getDispatcher().registerHandler(OperationType.PING, (req, ctx) -> {
                try {
                    Thread.sleep(400);
                } catch (InterruptedException ignored) {}
                return ResponseEnvelope.success(req.getRequestId(), PingResponseDto.ready());
            });

            ClientTransportConfig clientConfig = ClientTransportConfig.of("127.0.0.1", port, keyManager.getPublicKeyPin());
            try (ClientAsyncTransport client = new ClientAsyncTransport(clientConfig)) {
                ResponseEnvelope<PingResponseDto> resp = client.ping().get(3, TimeUnit.SECONDS);
                assertNotNull(resp);
                // Exactly one outcome: either success or TIMEOUT error, but never malformed or stranded
                if (resp.isOk()) {
                    assertEquals("READY", resp.getData().getStatus());
                } else {
                    assertEquals(ErrorCode.TIMEOUT.name(), resp.getError().getCode());
                }
            }
        }
    }

    @Test
    @DisplayName("Close and send futures all terminal: no stranded futures")
    void testCloseSendFuturesAllTerminal() throws Exception {
        // Pointing to a dummy server that accepts but hangs
        try (ServerSocket dummy = new ServerSocket(0)) {
            dummy.setSoTimeout(1000);
            int port = dummy.getLocalPort();

            ClientTransportConfig clientConfig = new ClientTransportConfig(
                    "127.0.0.1", port, "0".repeat(64), 1000, 5000, 5000, 8
            );

            ClientAsyncTransport client = new ClientAsyncTransport(clientConfig);

            List<CompletableFuture<?>> futures = new ArrayList<>();
            for (int i = 0; i < 5; i++) {
                futures.add(client.ping());
            }

            // Close client immediately
            client.close();

            // Every future must be terminal (completed exceptionally)
            for (int i = 0; i < futures.size(); i++) {
                CompletableFuture<?> f = futures.get(i);
                assertTrue(f.isDone(), "Future #" + i + " must be completed after close()");
                assertTrue(f.isCompletedExceptionally(), "Future #" + i + " must be exceptionally completed");
            }

            // Subsequent send must also immediately fail
            CompletableFuture<?> postCloseFuture = client.ping();
            assertTrue(postCloseFuture.isDone());
            assertTrue(postCloseFuture.isCompletedExceptionally());
        }
    }
}
