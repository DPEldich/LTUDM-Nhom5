package com.algorithmstudio.protocol.crypto;

import org.junit.jupiter.api.Test;
import java.net.ServerSocket;
import java.net.Socket;
import java.security.KeyPairGenerator;
import java.util.UUID;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

class OwnerCryptoLifecycleTest {
    @Test void closeInterruptsBlockedRead() throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try (ServerSocket listener = new ServerSocket(0);
             Socket peer = new Socket("127.0.0.1", listener.getLocalPort());
             Socket socket = listener.accept()) {
            EncryptedChannel channel = EncryptedChannel.forServer(socket, UUID.randomUUID(),
                    new byte[32], new byte[32], new byte[4], new byte[4]);
            Future<?> reader = executor.submit(() -> { try { channel.read(); } catch (Exception expected) {} });
            // Wait until the reader holds the original channel monitor / enters blocking I/O.
            Thread.sleep(100);
            Future<?> closer = executor.submit(() -> { try { channel.close(); } catch (Exception e) { throw new RuntimeException(e); } });
            try {
                closer.get(500, TimeUnit.MILLISECONDS);
                reader.get(500, TimeUnit.MILLISECONDS);
                assertTrue(socket.isClosed());
            } finally { socket.close(); }
        } finally {
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(2, TimeUnit.SECONDS));
        }
    }

    @Test void rejectedPinClosesOwnedSocket() throws Exception {
        try (ServerSocket listener = new ServerSocket(0);
             Socket socket = new Socket("127.0.0.1", listener.getLocalPort());
             Socket accepted = listener.accept()) {
            assertThrows(Exception.class, () -> ClientHandshakeHandler.performHandshake(socket, "REPLACE_PIN", 500));
            assertTrue(socket.isClosed(), "Rejected handshake must close its owned socket");
        }
    }

    @Test void materialDefensivelyCopiesCallerArrays() {
        byte[] key = new byte[32]; key[0] = 7;
        ClientKeyExchangeMaterial material = new ClientKeyExchangeMaterial(new byte[32], key,
                new byte[32], new byte[4], new byte[4], new byte[32]);
        key[0] = 99;
        assertEquals(7, material.getAesKeyClientToServer()[0]);
        material.zeroize();
        assertEquals(99, key[0], "Wiping owned material must not mutate caller arrays");
    }

    @Test void successfulHandshakeRestoresApplicationReadTimeout() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA"); generator.initialize(3072);
        var keys = generator.generateKeyPair();
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try (ServerSocket listener = new ServerSocket(0);
             Socket client = new Socket("127.0.0.1", listener.getLocalPort());
             Socket server = listener.accept()) {
            client.setSoTimeout(17000); server.setSoTimeout(19000);
            Future<EncryptedChannel> serverFuture = executor.submit(() -> ServerHandshakeHandler.performHandshake(
                    server, keys.getPrivate(), keys.getPublic().getEncoded(), 5000));
            try (EncryptedChannel clientChannel = ClientHandshakeHandler.performHandshake(client,
                    PinValidator.computePin(keys.getPublic()), 5000);
                 EncryptedChannel serverChannel = serverFuture.get(6, TimeUnit.SECONDS)) {
                assertEquals(17000, client.getSoTimeout());
                assertEquals(19000, server.getSoTimeout());
            }
        } finally {
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(2, TimeUnit.SECONDS));
        }
    }
}
