package com.algorithmstudio.server;

import com.algorithmstudio.protocol.frame.FrameReader;
import com.algorithmstudio.server.config.ServerConfig;
import com.algorithmstudio.server.security.ServerKeyManager;
import com.algorithmstudio.server.dispatcher.OperationDispatcher;
import com.algorithmstudio.protocol.envelope.OperationType;
import com.algorithmstudio.protocol.envelope.ResponseEnvelope;
import com.algorithmstudio.protocol.dto.auth.PingResponseDto;
import com.algorithmstudio.protocol.transport.ClientAsyncTransport;
import com.algorithmstudio.protocol.transport.ClientTransportConfig;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import java.net.Socket;
import java.security.KeyPairGenerator;
import java.util.concurrent.TimeUnit;
import static org.junit.jupiter.api.Assertions.*;

class OwnerAdmissionLifecycleTest {
    static ServerKeyManager keys;
    @BeforeAll static void keys() throws Exception {
        var generator = KeyPairGenerator.getInstance("RSA"); generator.initialize(3072);
        var pair = generator.generateKeyPair();
        keys = new ServerKeyManager("algovisual_server", pair.getPrivate(), pair.getPublic());
    }

    @Test void admissionCountsConnectionsStillInHandshake() throws Exception {
        try (AlgoVisualServer server = new AlgoVisualServer(ServerConfig.ofEphemeral(1, 1, 1), keys)) {
            server.start();
            try (Socket first = new Socket("127.0.0.1", server.getPort())) {
                first.setSoTimeout(2000);
                FrameReader.readHandshakeFrame(first.getInputStream());
                try (Socket excess = new Socket("127.0.0.1", server.getPort())) {
                    excess.setSoTimeout(700);
                    assertEquals(-1, excess.getInputStream().read(), "Pending handshake already consumes admission slot");
                }
            }
        }
    }

    @Test void shutdownClosesRawPendingHandshakeSocket() throws Exception {
        try (AlgoVisualServer server = new AlgoVisualServer(ServerConfig.ofEphemeral(1, 1, 1), keys)) {
            server.start();
            try (Socket peer = new Socket("127.0.0.1", server.getPort())) {
                peer.setSoTimeout(2000);
                FrameReader.readHandshakeFrame(peer.getInputStream());
                long start = System.nanoTime();
                server.close();
                long elapsed = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
                assertTrue(elapsed < 1000, "shutdown should close pending I/O before waiting, elapsed=" + elapsed);
                peer.setSoTimeout(700);
                assertEquals(-1, peer.getInputStream().read());
            }
        }
    }

    @Test void disconnectedQueuedRequestReleasesComputeCapacity() throws Exception {
        var entered = new java.util.concurrent.CountDownLatch(1);
        var release = new java.util.concurrent.CountDownLatch(1);
        var dispatcher = new OperationDispatcher();
        dispatcher.registerHandler(OperationType.PING, (request, context) -> {
            entered.countDown();
            release.await();
            return ResponseEnvelope.success(request.getRequestId(), PingResponseDto.ready());
        });
        try (AlgoVisualServer server = new AlgoVisualServer(ServerConfig.ofEphemeral(3, 1, 1), keys, dispatcher)) {
            server.start();
            var config = ClientTransportConfig.of("127.0.0.1", server.getPort(), keys.getPublicKeyPin());
            try (ClientAsyncTransport active = new ClientAsyncTransport(config);
                 ClientAsyncTransport queued = new ClientAsyncTransport(config)) {
                active.ping();
                assertTrue(entered.await(2, TimeUnit.SECONDS));
                var queuedFuture = queued.ping();
                long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2);
                while (server.getComputePool().getQueueSize() != 1 && System.nanoTime() < deadline) Thread.sleep(10);
                assertEquals(1, server.getComputePool().getQueueSize());
                assertTrue(queuedFuture.cancel(true));
                // Cancelling a caller future keeps its shared session alive. Disconnect
                // the transport to exercise server-side cleanup of the queued request.
                queued.close();
                deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(1);
                while (server.getComputePool().getQueueSize() != 0 && System.nanoTime() < deadline) Thread.sleep(10);
                assertEquals(0, server.getComputePool().getQueueSize(), "Cancelled queued RPC must release bounded capacity while worker stays occupied");
            } finally { release.countDown(); }
        }
    }
}
