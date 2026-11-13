package com.algorithmstudio.protocol.transport;

import com.algorithmstudio.protocol.codec.ProtocolJsonCodec;
import com.algorithmstudio.protocol.crypto.CryptoConstants;
import com.algorithmstudio.protocol.crypto.EncryptedChannel;
import com.algorithmstudio.protocol.crypto.PinValidator;
import com.algorithmstudio.protocol.crypto.ServerHandshakeHandler;
import com.algorithmstudio.protocol.dto.auth.PingRequestDto;
import com.algorithmstudio.protocol.dto.auth.PingResponseDto;
import com.algorithmstudio.protocol.envelope.OperationType;
import com.algorithmstudio.protocol.envelope.RequestEnvelope;
import com.algorithmstudio.protocol.envelope.ResponseEnvelope;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.net.ServerSocket;
import java.net.Socket;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

public class ClientAsyncTransportTest {

    private static KeyPair serverKeyPair;
    private static byte[] serverPubKeyDer;
    private static String serverPin;

    @BeforeAll
    static void setupKeys() throws Exception {
        KeyPairGenerator kpg = KeyPairGenerator.getInstance(CryptoConstants.RSA_ALGORITHM);
        kpg.initialize(CryptoConstants.RSA_KEY_SIZE_BITS);
        serverKeyPair = kpg.generateKeyPair();
        serverPubKeyDer = serverKeyPair.getPublic().getEncoded();
        serverPin = PinValidator.computePin(serverPubKeyDer);
    }

    @Test
    @DisplayName("Asynchronous PING over ClientAsyncTransport on loopback socket")
    void testPingOverLoopbackWithTransport() throws Exception {
        try (ServerSocket serverSocket = new ServerSocket(0)) {
            int port = serverSocket.getLocalPort();
            ExecutorService serverExec = Executors.newSingleThreadExecutor();

            Future<?> serverTask = serverExec.submit(() -> {
                try {
                    Socket s = serverSocket.accept();
                    try (EncryptedChannel ch = ServerHandshakeHandler.performHandshake(
                            s, serverKeyPair.getPrivate(), serverPubKeyDer, 5000)) {

                        byte[] reqBytes = ch.read();
                        assertNotNull(reqBytes);
                        RequestEnvelope<?> req = ProtocolJsonCodec.decodeRequest(reqBytes);
                        assertEquals("PING", req.getOperation());

                        PingResponseDto pingDto = new PingResponseDto("READY", Instant.now().toString(), 1);
                        ResponseEnvelope<PingResponseDto> resp = ResponseEnvelope.success(req.getRequestId(), pingDto);
                        ch.write(ProtocolJsonCodec.encodeResponse(resp));
                    }
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            });

            ClientTransportConfig config = ClientTransportConfig.of("127.0.0.1", port, serverPin);
            try (ClientAsyncTransport transport = new ClientAsyncTransport(config)) {
                CompletableFuture<ResponseEnvelope<PingResponseDto>> future = transport.ping();
                ResponseEnvelope<PingResponseDto> resp = future.get(5, TimeUnit.SECONDS);

                assertNotNull(resp);
                assertTrue(resp.isOk());
                assertEquals("READY", resp.getData().getStatus());
                assertEquals(1, resp.getData().getProtocolVersion());
                assertEquals(1L, transport.getGeneration());
                assertTrue(transport.isConnected());
            } finally {
                serverExec.shutdownNow();
                serverTask.get(2, TimeUnit.SECONDS);
            }
        }
    }

    @Test
    @DisplayName("Client queue capacity rejection when queue is full")
    void testClientQueueCapacityRejection() throws Exception {
        try (ServerSocket serverSocket = new ServerSocket(0)) {
            int port = serverSocket.getLocalPort();
            CountDownLatch clientConnectedLatch = new CountDownLatch(1);
            CountDownLatch releaseServerLatch = new CountDownLatch(1);
            ExecutorService serverExec = Executors.newSingleThreadExecutor();

            serverExec.submit(() -> {
                try (Socket s = serverSocket.accept()) {
                    clientConnectedLatch.countDown();
                    releaseServerLatch.await(5, TimeUnit.SECONDS);
                } catch (Exception ignored) {}
            });

            // Create config with queue capacity = 2
            ClientTransportConfig config = new ClientTransportConfig(
                    "127.0.0.1", port, serverPin, 5000, 5000, 5000, 2
            );

            try (ClientAsyncTransport transport = new ClientAsyncTransport(config)) {
                // First request is picked up by worker thread and blocks in handshake
                CompletableFuture<?> inFlight = transport.ping();
                assertTrue(clientConnectedLatch.await(5, TimeUnit.SECONDS), "Client worker should connect to server");

                // Fill queue to its capacity = 2 while worker is busy with the in-flight request
                CompletableFuture<?> q1 = transport.ping();
                CompletableFuture<?> q2 = transport.ping();

                // 3rd request must be rejected immediately because queue capacity of 2 is exhausted
                CompletableFuture<ResponseEnvelope<PingResponseDto>> rejected = transport.ping();
                assertTrue(rejected.isCompletedExceptionally());
                ExecutionException ex = assertThrows(ExecutionException.class, () -> rejected.get(1, TimeUnit.SECONDS));
                assertInstanceOf(IllegalStateException.class, ex.getCause());
                assertTrue(ex.getCause().getMessage().contains("Hàng đợi client đã đầy"));
            } finally {
                releaseServerLatch.countDown();
                serverExec.shutdownNow();
            }
        }
    }

    @Test
    @DisplayName("Mismatched requestId from server causes connection close and fails in-flight request")
    void testMismatchedRequestIdClosesConnection() throws Exception {
        try (ServerSocket serverSocket = new ServerSocket(0)) {
            int port = serverSocket.getLocalPort();
            ExecutorService serverExec = Executors.newSingleThreadExecutor();

            serverExec.submit(() -> {
                try {
                    Socket s = serverSocket.accept();
                    try (EncryptedChannel ch = ServerHandshakeHandler.performHandshake(
                            s, serverKeyPair.getPrivate(), serverPubKeyDer, 5000)) {

                        byte[] reqBytes = ch.read();
                        RequestEnvelope<?> req = ProtocolJsonCodec.decodeRequest(reqBytes);

                        // Respond with WRONG requestId
                        String wrongRequestId = "00000000-0000-0000-0000-000000000000";
                        PingResponseDto pingDto = new PingResponseDto("READY", Instant.now().toString(), 1);
                        ResponseEnvelope<PingResponseDto> resp = ResponseEnvelope.success(wrongRequestId, pingDto);
                        ch.write(ProtocolJsonCodec.encodeResponse(resp));
                    }
                } catch (Exception ignored) {}
            });

            ClientTransportConfig config = ClientTransportConfig.of("127.0.0.1", port, serverPin);
            try (ClientAsyncTransport transport = new ClientAsyncTransport(config)) {
                CompletableFuture<ResponseEnvelope<PingResponseDto>> future = transport.ping();

                ExecutionException ex = assertThrows(ExecutionException.class, () -> future.get(5, TimeUnit.SECONDS));
                assertInstanceOf(TransportException.class, ex.getCause());
                assertTrue(ex.getCause().getMessage().contains("không khớp"));
                assertFalse(transport.isConnected());
            } finally {
                serverExec.shutdownNow();
            }
        }
    }

    @Test
    @DisplayName("Pin validation fails fast without opening socket")
    void testPinValidationFailsFast() {
        assertThrows(IllegalArgumentException.class, () ->
                ClientTransportConfig.of("127.0.0.1", 5050, "invalid_pin"));
        assertThrows(IllegalArgumentException.class, () ->
                ClientTransportConfig.of("127.0.0.1", 5050, "REPLACE_WITH_SERVER_PUBLIC_KEY_SHA256_HEX_PIN_64_CHARS"));
    }

    @Test
    @DisplayName("Close transport drains and fails pending requests")
    void testCloseTransportFailsPending() {
        ClientTransportConfig config = ClientTransportConfig.of("127.0.0.1", 65534, serverPin);
        ClientAsyncTransport transport = new ClientAsyncTransport(config);

        CompletableFuture<ResponseEnvelope<PingResponseDto>> f1 = transport.ping();
        transport.close();

        assertTrue(f1.isCompletedExceptionally());
        assertThrows(ExecutionException.class, () -> f1.get(1, TimeUnit.SECONDS));

        // Subsequent send after close is also rejected
        CompletableFuture<ResponseEnvelope<PingResponseDto>> f2 = transport.ping();
        assertTrue(f2.isCompletedExceptionally());
    }

    @Test
    @DisplayName("Concurrent close vs send never leaves stranded futures")
    void testConcurrentCloseVsSendNeverStrandsFutures() throws Exception {
        ClientTransportConfig config = ClientTransportConfig.of("127.0.0.1", 65534, serverPin);
        ClientAsyncTransport transport = new ClientAsyncTransport(config);

        int threadCount = 8;
        ExecutorService exec = Executors.newFixedThreadPool(threadCount);
        List<CompletableFuture<?>> allFutures = new CopyOnWriteArrayList<>();
        CountDownLatch startLatch = new CountDownLatch(1);

        for (int i = 0; i < threadCount; i++) {
            exec.submit(() -> {
                try {
                    startLatch.await();
                    for (int j = 0; j < 5; j++) {
                        allFutures.add(transport.ping());
                    }
                } catch (Exception ignored) {}
            });
        }

        // Trigger start and close concurrently
        startLatch.countDown();
        Thread.sleep(5);
        transport.close();
        exec.shutdown();
        assertTrue(exec.awaitTermination(2, TimeUnit.SECONDS));

        // Every future must be completed (either exceptionally or normally), none hanging
        for (CompletableFuture<?> f : allFutures) {
            assertTrue(f.isDone(), "All futures must be completed, no stranded futures allowed");
        }
    }

    @Test
    @DisplayName("Mismatched operation type fails immediately with IllegalArgumentException")
    void testMismatchedOperationRejectedImmediately() {
        ClientTransportConfig config = ClientTransportConfig.of("127.0.0.1", 65534, serverPin);
        try (ClientAsyncTransport transport = new ClientAsyncTransport(config)) {
            RequestEnvelope<PingRequestDto> req = RequestEnvelope.of(OperationType.PING, new PingRequestDto());
            // Expected operation is GRAPH_SOLVE while envelope is PING
            CompletableFuture<?> future = transport.send(req, OperationType.GRAPH_SOLVE);
            assertTrue(future.isCompletedExceptionally());
            ExecutionException ex = assertThrows(ExecutionException.class, () -> future.get(1, TimeUnit.SECONDS));
            assertInstanceOf(IllegalArgumentException.class, ex.getCause());
        }
    }
}
