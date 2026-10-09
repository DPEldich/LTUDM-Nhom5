package com.algorithmstudio.protocol.transport;

import org.junit.jupiter.api.Test;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.TimeUnit;
import static org.junit.jupiter.api.Assertions.*;

class OwnerClientLifecycleTest {
    private ClientAsyncTransport transport(int port) {
        return new ClientAsyncTransport(new ClientTransportConfig("127.0.0.1", port, "0".repeat(64),
                1000, 5000, 5000, 8));
    }

    @Test void cancellingDuringHandshakeClosesOwnedSocketPromptly() throws Exception {
        try (ServerSocket listener = new ServerSocket(0);
             ClientAsyncTransport client = transport(listener.getLocalPort())) {
            listener.setSoTimeout(2000);
            var future = client.ping();
            try (Socket peer = listener.accept()) {
                peer.setSoTimeout(700);
                assertTrue(future.cancel(true));
                assertEquals(-1, peer.getInputStream().read(), "Cancelled handshake must close TCP connection immediately");
            }
        }
    }

    @Test void closeDoesNotBlockCallerWhileHandshakeIsPending() throws Exception {
        try (ServerSocket listener = new ServerSocket(0);
             ClientAsyncTransport client = transport(listener.getLocalPort())) {
            listener.setSoTimeout(2000);
            var future = client.ping();
            try (Socket peer = listener.accept()) {
                long start = System.nanoTime();
                client.close();
                long elapsed = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
                assertTrue(elapsed < 300, "close must stay responsive on GUI caller, elapsed=" + elapsed);
                assertTrue(future.isDone(), "close must terminalize in-flight future");
                peer.setSoTimeout(700);
                assertEquals(-1, peer.getInputStream().read());
            }
        }
    }
}
