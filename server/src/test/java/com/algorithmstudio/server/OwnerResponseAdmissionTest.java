package com.algorithmstudio.server;

import com.algorithmstudio.protocol.crypto.EncryptedChannel;
import com.algorithmstudio.server.connection.ConnectionContext;
import org.junit.jupiter.api.Test;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class OwnerResponseAdmissionTest {
    @Test void claimingResponseDoesNotAdmitNextRpcBeforeDelivery() throws Exception {
        try (var listener = new ServerSocket(0);
             var peer = new Socket("127.0.0.1", listener.getLocalPort());
             var socket = listener.accept();
             var channel = EncryptedChannel.forServer(socket, UUID.randomUUID(), new byte[32], new byte[32], new byte[4], new byte[4])) {
            var context = new ConnectionContext(channel.getSessionId(), channel, socket);
            var first = context.tryBeginRpc(UUID.randomUUID().toString(), Long.MAX_VALUE);
            assertNotNull(first);
            assertTrue(first.tryBeginTerminalResponse());
            assertTrue(context.hasInFlightRpc(), "Response claim is not completed delivery; pipelining must remain blocked");
            assertNull(context.tryBeginRpc(UUID.randomUUID().toString(), Long.MAX_VALUE), "Do not replace request until delivery has completed");
            assertFalse(context.awaitDeliveryHandoff(0), "Pending delivery cannot grant admission even when response was claimed");
            context.endRpc(first);
            assertTrue(context.awaitDeliveryHandoff(0));
            var next = context.tryBeginRpc(UUID.randomUUID().toString(), Long.MAX_VALUE);
            assertNotNull(next);
            assertFalse(context.awaitDeliveryHandoff(100), "ACTIVE work rejects pipelining without waiting");
            assertTrue(next.tryBeginTerminalResponse());
            var executor = java.util.concurrent.Executors.newSingleThreadExecutor();
            try {
                var ready = new java.util.concurrent.CountDownLatch(1);
                var admission = executor.submit(() -> { ready.countDown(); return context.awaitDeliveryHandoff(1000); });
                assertTrue(ready.await(1, java.util.concurrent.TimeUnit.SECONDS));
                context.endRpc(next);
                assertTrue(admission.get(1, java.util.concurrent.TimeUnit.SECONDS));
            } finally { executor.shutdownNow(); }
            context.closeQuietly();
            assertFalse(context.awaitDeliveryHandoff(0), "A closed session cannot admit more work");
        }
    }
}
