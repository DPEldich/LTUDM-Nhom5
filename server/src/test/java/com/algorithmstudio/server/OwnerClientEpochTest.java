package com.algorithmstudio.server;

import com.algorithmstudio.protocol.dto.auth.PingResponseDto;
import com.algorithmstudio.protocol.envelope.OperationType;
import com.algorithmstudio.protocol.envelope.ResponseEnvelope;
import com.algorithmstudio.protocol.transport.ClientAsyncTransport;
import com.algorithmstudio.protocol.transport.ClientTransportConfig;
import com.algorithmstudio.server.config.ServerConfig;
import com.algorithmstudio.server.dispatcher.OperationDispatcher;
import com.algorithmstudio.server.security.ServerKeyManager;
import org.junit.jupiter.api.Test;
import java.security.KeyPairGenerator;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;

class OwnerClientEpochTest {
    @Test void cancellationCannotReplayRequestsQueuedForLostSession() throws Exception {
        var gen = KeyPairGenerator.getInstance("RSA"); gen.initialize(3072);
        var pair = gen.generateKeyPair();
        var keys = new ServerKeyManager("owner", pair.getPrivate(), pair.getPublic());
        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var calls = new AtomicInteger();
        var connection = new java.util.concurrent.atomic.AtomicReference<
                com.algorithmstudio.server.connection.ConnectionContext>();
        var dispatcher = new OperationDispatcher();
        dispatcher.registerHandler(OperationType.PING, (request, context) -> {
            if (calls.incrementAndGet() == 1) {
                connection.set(context);
                entered.countDown();
                release.await();
            }
            return ResponseEnvelope.success(request.getRequestId(), PingResponseDto.ready());
        });
        try (var server = new AlgoVisualServer(ServerConfig.ofEphemeral(3, 2, 2), keys, dispatcher)) {
            server.start();
            try (var client = new ClientAsyncTransport(ClientTransportConfig.of("127.0.0.1", server.getPort(), keys.getPublicKeyPin()))) {
                var first = client.ping();
                assertTrue(entered.await(3, TimeUnit.SECONDS));
                var queued = client.ping();
                assertTrue(first.cancel(true));
                // Future cancellation alone retains the authenticated channel.
                // Force a real session loss before asserting that queued work fails.
                connection.get().closeQuietly();
                try { queued.get(3, TimeUnit.SECONDS); fail("Queued request was replayed after its session was cancelled"); }
                catch (ExecutionException | CancellationException expected) { }
                assertEquals(1, calls.get(), "Affected queued request must never be dispatched on a fresh session");
                assertTrue(client.ping().get(3, TimeUnit.SECONDS).isOk(), "An explicit new request can reconnect");
            } finally { release.countDown(); }
        }
    }
}
