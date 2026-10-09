package com.algorithmstudio.server;

import com.algorithmstudio.protocol.crypto.CryptoConstants;
import com.algorithmstudio.protocol.dto.auth.PingRequestDto;
import com.algorithmstudio.protocol.dto.auth.PingResponseDto;
import com.algorithmstudio.protocol.envelope.OperationType;
import com.algorithmstudio.protocol.envelope.RequestEnvelope;
import com.algorithmstudio.protocol.envelope.ResponseEnvelope;
import com.algorithmstudio.protocol.error.ErrorCode;
import com.algorithmstudio.protocol.transport.ClientAsyncTransport;
import com.algorithmstudio.protocol.transport.ClientTransportConfig;
import com.algorithmstudio.server.config.ServerConfig;
import com.algorithmstudio.server.security.ServerKeyManager;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;

public class ServerCancellationAndDeadlineTest {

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
    @DisplayName("Client disconnect while compute in flight interrupts running thread and recovers capacity")
    void testClientDisconnectInterruptsActiveCompute() throws Exception {
        ServerConfig config = ServerConfig.ofEphemeral(8, 2, 4);
        try (AlgoVisualServer server = new AlgoVisualServer(config, keyManager)) {
            server.start();
            int port = server.getPort();

            CountDownLatch startedLatch = new CountDownLatch(1);
            CountDownLatch interruptedLatch = new CountDownLatch(1);
            AtomicBoolean wasInterrupted = new AtomicBoolean(false);

            // Register test handler simulating long running algorithm compute
            server.getDispatcher().registerHandler(OperationType.PING, (req, ctx) -> {
                startedLatch.countDown();
                try {
                    // Simulating computation loop honoring Thread.interrupted()
                    for (int i = 0; i < 50; i++) {
                        Thread.sleep(100);
                        if (Thread.currentThread().isInterrupted()) {
                            throw new InterruptedException("Thread interrupted during calculation");
                        }
                    }
                } catch (InterruptedException e) {
                    wasInterrupted.set(true);
                    interruptedLatch.countDown();
                    throw e;
                }
                return ResponseEnvelope.success(req.getRequestId(), PingResponseDto.ready());
            });

            ClientTransportConfig clientConfig = ClientTransportConfig.of("127.0.0.1", port, keyManager.getPublicKeyPin());
            ClientAsyncTransport client = new ClientAsyncTransport(clientConfig);

            // Send request
            CompletableFuture<ResponseEnvelope<PingResponseDto>> future = client.ping();

            // Await compute started
            assertTrue(startedLatch.await(3, TimeUnit.SECONDS), "Compute handler must begin execution");

            // Client disconnects while compute is in flight
            client.close();

            // Server reader must detect EOF and promptly call Future.cancel(true) on active compute!
            assertTrue(interruptedLatch.await(3, TimeUnit.SECONDS),
                    "Server compute thread must receive Thread.interrupt() promptly upon client disconnect!");
            assertTrue(wasInterrupted.get(), "wasInterrupted flag must be set to true");

            // Verify capacity is recovered
            Thread.sleep(150);
            assertEquals(0, server.getComputePool().getActiveCount(), "Compute pool workers must be recovered");
        }
    }

    @Test
    @DisplayName("Idle connection does not consume compute workers")
    void testIdleConnectionDoesNotOccupyComputeWorkers() throws Exception {
        ServerConfig config = ServerConfig.ofEphemeral(8, 2, 4);
        try (AlgoVisualServer server = new AlgoVisualServer(config, keyManager)) {
            server.start();
            int port = server.getPort();

            ClientTransportConfig clientConfig = ClientTransportConfig.of("127.0.0.1", port, keyManager.getPublicKeyPin());
            try (ClientAsyncTransport client = new ClientAsyncTransport(clientConfig)) {
                // Initial ping
                assertTrue(client.ping().get(5, TimeUnit.SECONDS).isOk());

                // Client stays connected and idle
                Thread.sleep(300);

                // Compute workers must be completely free
                assertEquals(0, server.getComputePool().getActiveCount(),
                        "Idle connections must NEVER occupy compute worker threads");
                assertEquals(0, server.getComputePool().getQueueSize(),
                        "Compute queue must be empty for idle connection");
            }
        }
    }

    @Test
    @DisplayName("Queue full returns ErrorCode.SERVER_BUSY with retryable=true")
    void testComputeQueueFullReturnsServerBusy() throws Exception {
        // 1 worker, queue capacity 1
        ServerConfig config = new ServerConfig(
                "127.0.0.1", 0, 8, 1, 1, 5000, 30000, 10000, 600000
        );
        try (AlgoVisualServer server = new AlgoVisualServer(config, keyManager)) {
            server.start();
            int port = server.getPort();

            CountDownLatch blockWorkerLatch = new CountDownLatch(1);
            CountDownLatch workerOccupiedLatch = new CountDownLatch(1);

            server.getDispatcher().registerHandler(OperationType.PING, (req, ctx) -> {
                workerOccupiedLatch.countDown();
                try {
                    blockWorkerLatch.await(3, TimeUnit.SECONDS);
                } catch (InterruptedException ignored) {}
                return ResponseEnvelope.success(req.getRequestId(), PingResponseDto.ready());
            });

            ClientTransportConfig clientConfig = ClientTransportConfig.of("127.0.0.1", port, keyManager.getPublicKeyPin());

            try (ClientAsyncTransport client1 = new ClientAsyncTransport(clientConfig);
                 ClientAsyncTransport client2 = new ClientAsyncTransport(clientConfig);
                 ClientAsyncTransport client3 = new ClientAsyncTransport(clientConfig)) {

                // Request 1 occupies the single compute worker
                CompletableFuture<?> f1 = client1.ping();
                assertTrue(workerOccupiedLatch.await(3, TimeUnit.SECONDS));

                // Request 2 fills the compute queue (capacity 1)
                CompletableFuture<?> f2 = client2.ping();
                Thread.sleep(50);

                // Request 3 arrives when worker is occupied AND queue is full -> SERVER_BUSY!
                CompletableFuture<ResponseEnvelope<PingResponseDto>> f3 = client3.ping();
                ResponseEnvelope<PingResponseDto> resp3 = f3.get(3, TimeUnit.SECONDS);

                assertNotNull(resp3);
                assertFalse(resp3.isOk());
                assertNotNull(resp3.getError());
                assertEquals(ErrorCode.SERVER_BUSY.name(), resp3.getError().getCode());
                assertTrue(resp3.getError().isRetryable(), "SERVER_BUSY must be retryable");

                // Unblock worker
                blockWorkerLatch.countDown();
                f1.get(2, TimeUnit.SECONDS);
                f2.get(2, TimeUnit.SECONDS);
            }
        }
    }

    @Test
    @DisplayName("Monotonic compute deadline returns ErrorCode.TIMEOUT with retryable=true")
    void testComputeDeadlineReturnsTimeout() throws Exception {
        // Short compute deadline: 300 ms
        ServerConfig config = new ServerConfig(
                "127.0.0.1", 0, 8, 2, 4, 5000, 30000, 300, 600000
        );
        try (AlgoVisualServer server = new AlgoVisualServer(config, keyManager)) {
            server.start();
            int port = server.getPort();

            // Handler that exceeds the 300ms compute deadline
            server.getDispatcher().registerHandler(OperationType.PING, (req, ctx) -> {
                Thread.sleep(1000);
                return ResponseEnvelope.success(req.getRequestId(), PingResponseDto.ready());
            });

            ClientTransportConfig clientConfig = ClientTransportConfig.of("127.0.0.1", port, keyManager.getPublicKeyPin());
            try (ClientAsyncTransport client = new ClientAsyncTransport(clientConfig)) {
                CompletableFuture<ResponseEnvelope<PingResponseDto>> f = client.ping();
                ResponseEnvelope<PingResponseDto> resp = f.get(3, TimeUnit.SECONDS);

                assertNotNull(resp);
                assertFalse(resp.isOk());
                assertNotNull(resp.getError());
                assertEquals(ErrorCode.TIMEOUT.name(), resp.getError().getCode());
                assertTrue(resp.getError().isRetryable(), "TIMEOUT error must be retryable");
            }
        }
    }

    @Test
    @DisplayName("Response exceeding 16 MiB wire limit fails with RESOURCE_LIMIT")
    void testOversizedResponseReturnsResourceLimit() throws Exception {
        ServerConfig config = ServerConfig.ofEphemeral(8, 2, 4);
        try (AlgoVisualServer server = new AlgoVisualServer(config, keyManager)) {
            server.start();
            int port = server.getPort();

            // Handler that attempts to return a response > 16 MiB
            server.getDispatcher().registerHandler(OperationType.PING, (req, ctx) -> {
                // Create oversized string > 16 MiB
                int size = 16 * 1024 * 1024 + 100;
                char[] chars = new char[size];
                java.util.Arrays.fill(chars, 'X');
                String hugeStatus = new String(chars);
                return ResponseEnvelope.success(req.getRequestId(), new PingResponseDto(hugeStatus, "2026-10-07T00:00:00Z", 1));
            });

            ClientTransportConfig clientConfig = ClientTransportConfig.of("127.0.0.1", port, keyManager.getPublicKeyPin());
            try (ClientAsyncTransport client = new ClientAsyncTransport(clientConfig)) {
                CompletableFuture<ResponseEnvelope<PingResponseDto>> f = client.ping();
                ResponseEnvelope<PingResponseDto> resp = f.get(5, TimeUnit.SECONDS);

                assertNotNull(resp);
                assertFalse(resp.isOk());
                assertNotNull(resp.getError());
                assertEquals(ErrorCode.RESOURCE_LIMIT.name(), resp.getError().getCode());
                assertFalse(resp.getError().isRetryable(), "RESOURCE_LIMIT must not be retryable");
            }
        }
    }
}
