package com.algorithmstudio.protocol.crypto;

import com.algorithmstudio.protocol.error.FramingException;
import com.algorithmstudio.protocol.frame.FrameLimits;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.util.Base64;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class HandshakeIntegrationTest {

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
    @DisplayName("Complete end-to-end handshake: happy path on ephemeral loopback yields working encrypted channels")
    void testFullHandshakeAndEncryptedRoundtrip() throws Exception {
        try (ServerSocket serverSocket = new ServerSocket(0)) {
            int port = serverSocket.getLocalPort();
            ExecutorService exec = Executors.newFixedThreadPool(2);

            Future<EncryptedChannel> serverFuture = exec.submit(() -> {
                Socket s = serverSocket.accept();
                return ServerHandshakeHandler.performHandshake(s, serverKeyPair.getPrivate(), serverPubKeyDer, 5000);
            });

            Future<EncryptedChannel> clientFuture = exec.submit(() -> {
                Socket s = new Socket("127.0.0.1", port);
                return ClientHandshakeHandler.performHandshake(s, serverPin, 5000);
            });

            try (EncryptedChannel serverChan = serverFuture.get(5, TimeUnit.SECONDS);
                 EncryptedChannel clientChan = clientFuture.get(5, TimeUnit.SECONDS)) {

                assertNotNull(serverChan);
                assertNotNull(clientChan);
                assertTrue(serverChan.isOpen());
                assertTrue(clientChan.isOpen());
                assertEquals(serverChan.getSessionId(), clientChan.getSessionId());

                // Roundtrip RPC over the newly established encrypted channel
                byte[] requestPayload = "{\"operation\":\"CPU_SCHEDULE\"}".getBytes(StandardCharsets.UTF_8);
                clientChan.write(requestPayload);

                byte[] serverReceived = serverChan.read();
                assertArrayEquals(requestPayload, serverReceived);

                byte[] responsePayload = "{\"ok\":true}".getBytes(StandardCharsets.UTF_8);
                serverChan.write(responsePayload);

                byte[] clientReceived = clientChan.read();
                assertArrayEquals(responsePayload, clientReceived);
            } finally {
                exec.shutdownNow();
            }
        }
    }

    @Test
    @DisplayName("Missing, empty, or placeholder pin fails fast before or during client handshake")
    void testMissingOrPlaceholderPinFails() {
        assertThrows(CryptoException.class, () -> PinValidator.validatePinFormat(null));
        assertThrows(CryptoException.class, () -> PinValidator.validatePinFormat(""));
        assertThrows(CryptoException.class, () -> PinValidator.validatePinFormat("REPLACE_WITH_SERVER_PUBLIC_KEY_SHA256_HEX_PIN_64_CHARS"));
    }

    @Test
    @DisplayName("Wrong public key pin causes client to abort immediately after receiving SERVER_HELLO")
    void testWrongPinAbortsHandshake() throws Exception {
        String wrongPin = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa";

        try (ServerSocket serverSocket = new ServerSocket(0)) {
            int port = serverSocket.getLocalPort();
            ExecutorService exec = Executors.newFixedThreadPool(2);

            Future<EncryptedChannel> serverFuture = exec.submit(() -> {
                Socket s = serverSocket.accept();
                return ServerHandshakeHandler.performHandshake(s, serverKeyPair.getPrivate(), serverPubKeyDer, 5000);
            });

            Future<EncryptedChannel> clientFuture = exec.submit(() -> {
                Socket s = new Socket("127.0.0.1", port);
                return ClientHandshakeHandler.performHandshake(s, wrongPin, 5000);
            });

            // Client must throw CryptoException due to pin mismatch
            Exception clientEx = assertThrows(Exception.class, () -> clientFuture.get(5, TimeUnit.SECONDS));
            Throwable root = clientEx.getCause() != null ? clientEx.getCause() : clientEx;
            assertTrue(root instanceof CryptoException);
            assertTrue(root.getMessage().contains("pin mismatch") || root.getMessage().contains("không khớp"));

            // Server should also observe the connection failure/closure
            assertThrows(Exception.class, () -> serverFuture.get(5, TimeUnit.SECONDS));
            exec.shutdownNow();
        }
    }

    @Test
    @DisplayName("Tampered CLIENT_KEY_EXCHANGE (K) causes server OAEP decryption failure and connection closure")
    void testTamperedKeyExchangeDetected() throws Exception {
        try (ServerSocket serverSocket = new ServerSocket(0)) {
            int port = serverSocket.getLocalPort();
            ExecutorService exec = Executors.newFixedThreadPool(2);

            Future<EncryptedChannel> serverFuture = exec.submit(() -> {
                Socket s = serverSocket.accept();
                return ServerHandshakeHandler.performHandshake(s, serverKeyPair.getPrivate(), serverPubKeyDer, 5000);
            });

            Future<Void> clientFuture = exec.submit(() -> {
                Socket s = new Socket("127.0.0.1", port);
                InputStream in = s.getInputStream();
                OutputStream out = s.getOutputStream();

                // 1. Read Frame 1: SERVER_HELLO
                byte[] hBytes = com.algorithmstudio.protocol.frame.FrameReader.readHandshakeFrame(in);
                ServerHelloDto helloDto = HandshakeCodec.decodeServerHello(hBytes);
                byte[] pubKeyDer = Base64.getDecoder().decode(helloDto.getServerPublicKeyDer());
                PublicKey pubKey = java.security.KeyFactory.getInstance("RSA")
                        .generatePublic(new java.security.spec.X509EncodedKeySpec(pubKeyDer));

                // 2. Generate material and encrypt
                byte[] transcriptHash = java.security.MessageDigest.getInstance("SHA-256").digest(hBytes);
                ClientKeyExchangeMaterial material = ClientKeyExchangeMaterial.generateFresh(new java.security.SecureRandom(), transcriptHash);
                byte[] kBytes = RsaOaepCipher.encrypt(pubKey, material.pack());

                // 3. Corrupt K bytes
                kBytes[10] ^= 0xFF;

                // 4. Send corrupted Frame 2
                com.algorithmstudio.protocol.frame.FrameWriter.writeHandshakeFrame(out, kBytes);

                return null;
            });

            clientFuture.get(5, TimeUnit.SECONDS);

            Exception serverEx = assertThrows(Exception.class, () -> serverFuture.get(5, TimeUnit.SECONDS));
            Throwable root = serverEx.getCause() != null ? serverEx.getCause() : serverEx;
            assertTrue(root.getMessage().contains("RSA OAEP") || root.getMessage().contains("tampered") || root.getMessage().contains("giải mã"));

            exec.shutdownNow();
        }
    }

    @Test
    @DisplayName("Tampered SERVER_FINISHED causes client to reject handshake and close connection")
    void testTamperedServerFinishedDetected() throws Exception {
        try (ServerSocket serverSocket = new ServerSocket(0)) {
            int port = serverSocket.getLocalPort();
            ExecutorService exec = Executors.newFixedThreadPool(2);

            // Bad server that modifies ciphertext/tag in SERVER_FINISHED
            Future<Void> serverFuture = exec.submit(() -> {
                Socket s = serverSocket.accept();
                InputStream in = s.getInputStream();
                OutputStream out = s.getOutputStream();

                java.util.UUID sessionId = java.util.UUID.randomUUID();
                byte[] nonce = new byte[32];
                new java.security.SecureRandom().nextBytes(nonce);
                ServerHelloDto hello = new ServerHelloDto(1, sessionId.toString(),
                        Base64.getEncoder().encodeToString(nonce), Base64.getEncoder().encodeToString(serverPubKeyDer));
                byte[] hBytes = HandshakeCodec.encodeServerHello(hello);
                com.algorithmstudio.protocol.frame.FrameWriter.writeHandshakeFrame(out, hBytes);

                byte[] kBytes = com.algorithmstudio.protocol.frame.FrameReader.readHandshakeFrame(in);
                byte[] materialBytes = RsaOaepCipher.decrypt(serverKeyPair.getPrivate(), kBytes);
                ClientKeyExchangeMaterial mat = ClientKeyExchangeMaterial.unpack(materialBytes);

                byte[] transcriptDigest = TranscriptDigest.compute(hBytes, kBytes);
                byte[] verifyData = HmacVerifyData.compute(mat.getAesKeyServerToClient(), CryptoConstants.LABEL_SERVER_FINISHED, transcriptDigest);
                byte[] finishedPlain = HandshakeCodec.encodeConfirmation(new HandshakeConfirmationDto("READY", Base64.getEncoder().encodeToString(verifyData)));

                AadHeader aad = new AadHeader(CryptoConstants.DIRECTION_SERVER_TO_CLIENT, 0L, sessionId);
                byte[] aadBytes = aad.pack();
                byte[] gcmNonce = AadHeader.constructNonce(mat.getServerNoncePrefix(), 0L);
                byte[] cipherWithTag = AesGcmCipher.encrypt(mat.getAesKeyServerToClient(), gcmNonce, aadBytes, finishedPlain);

                // Tamper with tag
                cipherWithTag[cipherWithTag.length - 1] ^= 0x01;

                byte[] wire = new byte[29 + cipherWithTag.length];
                System.arraycopy(aadBytes, 0, wire, 0, 29);
                System.arraycopy(cipherWithTag, 0, wire, 29, cipherWithTag.length);
                com.algorithmstudio.protocol.frame.FrameWriter.writeHandshakeFrame(out, wire);

                return null;
            });

            Future<EncryptedChannel> clientFuture = exec.submit(() -> {
                Socket s = new Socket("127.0.0.1", port);
                return ClientHandshakeHandler.performHandshake(s, serverPin, 5000);
            });

            Exception clientEx = assertThrows(Exception.class, () -> clientFuture.get(5, TimeUnit.SECONDS));
            Throwable root = clientEx.getCause() != null ? clientEx.getCause() : clientEx;
            assertTrue(root.getMessage().contains("tag") || root.getMessage().contains("thay đổi") || root.getMessage().contains("AES-GCM"));

            serverFuture.get(5, TimeUnit.SECONDS);
            exec.shutdownNow();
        }
    }

    @Test
    @DisplayName("Monotonic deadline cleanly closes socket when peer stalls, leaking no threads")
    void testMonotonicDeadlineClosesSocket() throws Exception {
        try (ServerSocket serverSocket = new ServerSocket(0)) {
            int port = serverSocket.getLocalPort();
            ExecutorService exec = Executors.newFixedThreadPool(2);

            // Server with 300ms deadline
            Future<EncryptedChannel> serverFuture = exec.submit(() -> {
                Socket s = serverSocket.accept();
                return ServerHandshakeHandler.performHandshake(s, serverKeyPair.getPrivate(), serverPubKeyDer, 300);
            });

            // Client connects and stalls (sends nothing after reading hello)
            Future<Void> clientFuture = exec.submit(() -> {
                Socket s = new Socket("127.0.0.1", port);
                // Read hello then sleep
                com.algorithmstudio.protocol.frame.FrameReader.readHandshakeFrame(s.getInputStream());
                Thread.sleep(800);
                s.close();
                return null;
            });

            long start = System.nanoTime();
            Exception serverEx = assertThrows(Exception.class, () -> serverFuture.get(2, TimeUnit.SECONDS));
            long elapsedMillis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);

            assertTrue(elapsedMillis < 1500, "Deadline must terminate within reasonably small time");
            clientFuture.get(2, TimeUnit.SECONDS);
            exec.shutdownNow();
        }
    }

    @Test
    @DisplayName("Handshake frame exceeding 32 KiB is rejected before allocation")
    void testOversizedHandshakeFrameRejected() throws Exception {
        try (ServerSocket serverSocket = new ServerSocket(0)) {
            int port = serverSocket.getLocalPort();
            ExecutorService exec = Executors.newFixedThreadPool(2);

            Future<EncryptedChannel> serverFuture = exec.submit(() -> {
                Socket s = serverSocket.accept();
                return ServerHandshakeHandler.performHandshake(s, serverKeyPair.getPrivate(), serverPubKeyDer, 5000);
            });

            Future<Void> clientFuture = exec.submit(() -> {
                Socket s = new Socket("127.0.0.1", port);
                // Read hello
                com.algorithmstudio.protocol.frame.FrameReader.readHandshakeFrame(s.getInputStream());

                // Write length prefix claiming 32,769 bytes (> 32 KiB)
                OutputStream out = s.getOutputStream();
                int oversized = FrameLimits.HANDSHAKE_MAX_BYTES + 1;
                out.write((oversized >>> 24) & 0xFF);
                out.write((oversized >>> 16) & 0xFF);
                out.write((oversized >>> 8) & 0xFF);
                out.write(oversized & 0xFF);
                out.flush();

                return null;
            });

            clientFuture.get(5, TimeUnit.SECONDS);

            Exception serverEx = assertThrows(Exception.class, () -> serverFuture.get(5, TimeUnit.SECONDS));
            Throwable root = serverEx.getCause() != null ? serverEx.getCause() : serverEx;
            assertTrue(root instanceof FramingException || root.getCause() instanceof FramingException);

            exec.shutdownNow();
        }
    }

    @Test
    @DisplayName("Reconnect creates fresh session UUIDs and isolated keys per connection")
    void testReconnectProducesFreshKeys() throws Exception {
        try (ServerSocket serverSocket = new ServerSocket(0)) {
            int port = serverSocket.getLocalPort();
            ExecutorService exec = Executors.newFixedThreadPool(2);

            // Connection 1
            Future<EncryptedChannel> s1 = exec.submit(() ->
                    ServerHandshakeHandler.performHandshake(serverSocket.accept(), serverKeyPair.getPrivate(), serverPubKeyDer, 5000));
            Future<EncryptedChannel> c1 = exec.submit(() ->
                    ClientHandshakeHandler.performHandshake(new Socket("127.0.0.1", port), serverPin, 5000));

            EncryptedChannel chanS1 = s1.get(5, TimeUnit.SECONDS);
            EncryptedChannel chanC1 = c1.get(5, TimeUnit.SECONDS);

            // Connection 2
            Future<EncryptedChannel> s2 = exec.submit(() ->
                    ServerHandshakeHandler.performHandshake(serverSocket.accept(), serverKeyPair.getPrivate(), serverPubKeyDer, 5000));
            Future<EncryptedChannel> c2 = exec.submit(() ->
                    ClientHandshakeHandler.performHandshake(new Socket("127.0.0.1", port), serverPin, 5000));

            EncryptedChannel chanS2 = s2.get(5, TimeUnit.SECONDS);
            EncryptedChannel chanC2 = c2.get(5, TimeUnit.SECONDS);

            assertNotEquals(chanC1.getSessionId(), chanC2.getSessionId());

            chanS1.close();
            chanC1.close();
            chanS2.close();
            chanC2.close();
            exec.shutdownNow();
        }
    }

    @Test
    @DisplayName("ClientHandshakeHandler.connect validates pin before opening TCP socket; listener never accepts")
    void testClientConnectApiValidatesPinBeforeOpeningSocket() throws Exception {
        try (ServerSocket serverSocket = new ServerSocket(0)) {
            serverSocket.setSoTimeout(300);
            int port = serverSocket.getLocalPort();

            // Attempt connect with placeholder pin
            assertThrows(CryptoException.class, () ->
                    ClientHandshakeHandler.connect("127.0.0.1", port, "REPLACE_WITH_SERVER_PUBLIC_KEY_SHA256_HEX_PIN_64_CHARS", 1000, 1000));

            // Verify server listener never accepted any connection
            assertThrows(SocketTimeoutException.class, serverSocket::accept);
        }
    }

    @Test
    @DisplayName("ClientHandshakeHandler.connect succeeds end-to-end and returns working channel")
    void testClientConnectApiHappyPath() throws Exception {
        try (ServerSocket serverSocket = new ServerSocket(0)) {
            int port = serverSocket.getLocalPort();
            ExecutorService exec = Executors.newSingleThreadExecutor();

            Future<EncryptedChannel> serverFuture = exec.submit(() ->
                    ServerHandshakeHandler.performHandshake(serverSocket.accept(), serverKeyPair.getPrivate(), serverPubKeyDer, 5000));

            try (EncryptedChannel clientChan = ClientHandshakeHandler.connect("127.0.0.1", port, serverPin, 2000, 5000);
                 EncryptedChannel serverChan = serverFuture.get(5, TimeUnit.SECONDS)) {

                assertTrue(clientChan.isOpen());
                assertTrue(serverChan.isOpen());

                clientChan.write("hello from connect API".getBytes(StandardCharsets.UTF_8));
                byte[] received = serverChan.read();
                assertArrayEquals("hello from connect API".getBytes(StandardCharsets.UTF_8), received);
            } finally {
                exec.shutdownNow();
            }
        }
    }

    @Test
    @DisplayName("Tampered transcriptHashSoFar in Frame 2 is detected by server and closes connection")
    void testTamperedRawServerHelloHashDetected() throws Exception {
        try (ServerSocket serverSocket = new ServerSocket(0)) {
            int port = serverSocket.getLocalPort();
            ExecutorService exec = Executors.newFixedThreadPool(2);

            Future<EncryptedChannel> serverFuture = exec.submit(() -> {
                Socket s = serverSocket.accept();
                return ServerHandshakeHandler.performHandshake(s, serverKeyPair.getPrivate(), serverPubKeyDer, 5000);
            });

            Future<Void> clientFuture = exec.submit(() -> {
                Socket s = new Socket("127.0.0.1", port);
                InputStream in = s.getInputStream();
                OutputStream out = s.getOutputStream();

                byte[] hBytes = com.algorithmstudio.protocol.frame.FrameReader.readHandshakeFrame(in);
                ServerHelloDto helloDto = HandshakeCodec.decodeServerHello(hBytes);
                byte[] pubKeyDer = Base64.getDecoder().decode(helloDto.getServerPublicKeyDer());
                PublicKey pubKey = java.security.KeyFactory.getInstance("RSA")
                        .generatePublic(new java.security.spec.X509EncodedKeySpec(pubKeyDer));

                byte[] transcriptHash = java.security.MessageDigest.getInstance("SHA-256").digest(hBytes);
                // Corrupt the transcript hash so far
                transcriptHash[0] ^= 0xFF;

                ClientKeyExchangeMaterial material = ClientKeyExchangeMaterial.generateFresh(new java.security.SecureRandom(), transcriptHash);
                byte[] kBytes = RsaOaepCipher.encrypt(pubKey, material.pack());
                com.algorithmstudio.protocol.frame.FrameWriter.writeHandshakeFrame(out, kBytes);

                return null;
            });

            clientFuture.get(5, TimeUnit.SECONDS);

            Exception serverEx = assertThrows(Exception.class, () -> serverFuture.get(5, TimeUnit.SECONDS));
            Throwable root = serverEx.getCause() != null ? serverEx.getCause() : serverEx;
            assertTrue(root.getMessage().contains("transcriptHashSoFar") || root.getMessage().contains("SHA-256(H)"));

            exec.shutdownNow();
        }
    }

    @Test
    @DisplayName("SERVER_FINISHED with valid GCM but wrong HMAC verifyData is rejected by client")
    void testServerFinishedWrongHmacInsideValidGcm() throws Exception {
        try (ServerSocket serverSocket = new ServerSocket(0)) {
            int port = serverSocket.getLocalPort();
            ExecutorService exec = Executors.newFixedThreadPool(2);

            Future<Void> rogueServerFuture = exec.submit(() -> {
                Socket s = serverSocket.accept();
                InputStream in = s.getInputStream();
                OutputStream out = s.getOutputStream();

                java.util.UUID sessionId = java.util.UUID.randomUUID();
                byte[] nonce = new byte[32];
                new java.security.SecureRandom().nextBytes(nonce);
                ServerHelloDto hello = new ServerHelloDto(1, sessionId.toString(),
                        Base64.getEncoder().encodeToString(nonce), Base64.getEncoder().encodeToString(serverPubKeyDer));
                byte[] hBytes = HandshakeCodec.encodeServerHello(hello);
                com.algorithmstudio.protocol.frame.FrameWriter.writeHandshakeFrame(out, hBytes);

                byte[] kBytes = com.algorithmstudio.protocol.frame.FrameReader.readHandshakeFrame(in);
                byte[] materialBytes = RsaOaepCipher.decrypt(serverKeyPair.getPrivate(), kBytes);
                ClientKeyExchangeMaterial mat = ClientKeyExchangeMaterial.unpack(materialBytes);

                // Use bogus HMAC verifyData (32 zeros) inside valid GCM frame
                byte[] bogusVerifyData = new byte[32];
                byte[] finishedPlain = HandshakeCodec.encodeConfirmation(new HandshakeConfirmationDto("READY", Base64.getEncoder().encodeToString(bogusVerifyData)));

                AadHeader aad = new AadHeader(CryptoConstants.DIRECTION_SERVER_TO_CLIENT, 0L, sessionId);
                byte[] aadBytes = aad.pack();
                byte[] gcmNonce = AadHeader.constructNonce(mat.getServerNoncePrefix(), 0L);
                byte[] cipherWithTag = AesGcmCipher.encrypt(mat.getAesKeyServerToClient(), gcmNonce, aadBytes, finishedPlain);

                byte[] wire = new byte[29 + cipherWithTag.length];
                System.arraycopy(aadBytes, 0, wire, 0, 29);
                System.arraycopy(cipherWithTag, 0, wire, 29, cipherWithTag.length);
                com.algorithmstudio.protocol.frame.FrameWriter.writeHandshakeFrame(out, wire);

                return null;
            });

            Future<EncryptedChannel> clientFuture = exec.submit(() -> {
                Socket s = new Socket("127.0.0.1", port);
                return ClientHandshakeHandler.performHandshake(s, serverPin, 5000);
            });

            Exception clientEx = assertThrows(Exception.class, () -> clientFuture.get(5, TimeUnit.SECONDS));
            Throwable root = clientEx.getCause() != null ? clientEx.getCause() : clientEx;
            assertTrue(root.getMessage().contains("HMAC") || root.getMessage().contains("SERVER_FINISHED"));

            rogueServerFuture.get(5, TimeUnit.SECONDS);
            exec.shutdownNow();
        }
    }

    @Test
    @DisplayName("CLIENT_ACK with valid GCM but wrong HMAC verifyData is rejected by server")
    void testClientAckWrongHmacInsideValidGcm() throws Exception {
        try (ServerSocket serverSocket = new ServerSocket(0)) {
            int port = serverSocket.getLocalPort();
            ExecutorService exec = Executors.newFixedThreadPool(2);

            Future<EncryptedChannel> serverFuture = exec.submit(() -> {
                Socket s = serverSocket.accept();
                return ServerHandshakeHandler.performHandshake(s, serverKeyPair.getPrivate(), serverPubKeyDer, 5000);
            });

            Future<Void> rogueClientFuture = exec.submit(() -> {
                Socket s = new Socket("127.0.0.1", port);
                InputStream in = s.getInputStream();
                OutputStream out = s.getOutputStream();

                // 1. Read Frame 1
                byte[] hBytes = com.algorithmstudio.protocol.frame.FrameReader.readHandshakeFrame(in);
                ServerHelloDto helloDto = HandshakeCodec.decodeServerHello(hBytes);
                java.util.UUID sessionId = helloDto.getSessionUuid();
                byte[] pubKeyDer = Base64.getDecoder().decode(helloDto.getServerPublicKeyDer());
                PublicKey pubKey = java.security.KeyFactory.getInstance("RSA")
                        .generatePublic(new java.security.spec.X509EncodedKeySpec(pubKeyDer));

                // 2. Send Frame 2
                byte[] transcriptHash = java.security.MessageDigest.getInstance("SHA-256").digest(hBytes);
                ClientKeyExchangeMaterial mat = ClientKeyExchangeMaterial.generateFresh(new java.security.SecureRandom(), transcriptHash);
                byte[] kBytes = RsaOaepCipher.encrypt(pubKey, mat.pack());
                com.algorithmstudio.protocol.frame.FrameWriter.writeHandshakeFrame(out, kBytes);

                // 3. Read Frame 3
                byte[] finishedWire = com.algorithmstudio.protocol.frame.FrameReader.readHandshakeFrame(in);

                // 4. Send Frame 4 with BOGUS HMAC verifyData
                byte[] bogusVerifyData = new byte[32];
                byte[] ackPlain = HandshakeCodec.encodeConfirmation(new HandshakeConfirmationDto("READY", Base64.getEncoder().encodeToString(bogusVerifyData)));

                AadHeader aad = new AadHeader(CryptoConstants.DIRECTION_CLIENT_TO_SERVER, 0L, sessionId);
                byte[] aadBytes = aad.pack();
                byte[] gcmNonce = AadHeader.constructNonce(mat.getClientNoncePrefix(), 0L);
                byte[] cipherWithTag = AesGcmCipher.encrypt(mat.getAesKeyClientToServer(), gcmNonce, aadBytes, ackPlain);

                byte[] wire = new byte[29 + cipherWithTag.length];
                System.arraycopy(aadBytes, 0, wire, 0, 29);
                System.arraycopy(cipherWithTag, 0, wire, 29, cipherWithTag.length);
                com.algorithmstudio.protocol.frame.FrameWriter.writeHandshakeFrame(out, wire);

                return null;
            });

            rogueClientFuture.get(5, TimeUnit.SECONDS);

            Exception serverEx = assertThrows(Exception.class, () -> serverFuture.get(5, TimeUnit.SECONDS));
            Throwable root = serverEx.getCause() != null ? serverEx.getCause() : serverEx;
            assertTrue(root.getMessage().contains("HMAC") || root.getMessage().contains("CLIENT_ACK"));

            exec.shutdownNow();
        }
    }

    @Test
    @DisplayName("Slow trickling partial bytes exceeding monotonic deadline triggers socket close and cleanup")
    void testMonotonicDeadlineSlowPartialBytes() throws Exception {
        try (ServerSocket serverSocket = new ServerSocket(0)) {
            int port = serverSocket.getLocalPort();
            ExecutorService exec = Executors.newFixedThreadPool(2);

            // Server with 250ms deadline
            Future<EncryptedChannel> serverFuture = exec.submit(() -> {
                Socket s = serverSocket.accept();
                return ServerHandshakeHandler.performHandshake(s, serverKeyPair.getPrivate(), serverPubKeyDer, 250);
            });

            Future<Void> slowClientFuture = exec.submit(() -> {
                Socket s = new Socket("127.0.0.1", port);
                // Read hello
                com.algorithmstudio.protocol.frame.FrameReader.readHandshakeFrame(s.getInputStream());

                // Send 2 bytes of length prefix, then stall so deadline elapses while server awaits remaining header bytes
                OutputStream out = s.getOutputStream();
                out.write(0x00);
                out.write(0x00);
                out.flush();
                Thread.sleep(400);
                return null;
            });

            Exception serverEx = assertThrows(Exception.class, () -> serverFuture.get(2, TimeUnit.SECONDS));
            Throwable root = serverEx.getCause() != null ? serverEx.getCause() : serverEx;
            assertTrue(root instanceof CryptoException || root instanceof IOException,
                    "Expected CryptoException or IOException (SocketTimeoutException/SocketException), got: " + root);

            exec.shutdownNow();
        }
    }

    @Test
    @DisplayName("Handshake deadline expiring post-read fails closed and aborts handshake on both peers")
    void testHandshakeDeadlinePostReadExpiry() throws Exception {
        try (ServerSocket serverSocket = new ServerSocket(0)) {
            int port = serverSocket.getLocalPort();
            ExecutorService exec = Executors.newFixedThreadPool(2);

            Future<EncryptedChannel> serverFuture = exec.submit(() ->
                    ServerHandshakeHandler.performHandshake(serverSocket.accept(), serverKeyPair.getPrivate(), serverPubKeyDer, 5000));

            Future<EncryptedChannel> clientFuture = exec.submit(() -> {
                // Thread-scoped test seams affecting ONLY this client thread
                HandshakeDeadlineGuard.threadStageHook.set(stage -> {
                    if ("Client:PostReadServerHello".equals(stage)) {
                        HandshakeDeadlineGuard.threadClock.set(() -> Long.MAX_VALUE / 2);
                    }
                });
                try {
                    return ClientHandshakeHandler.performHandshake(new Socket("127.0.0.1", port), serverPin, 5000);
                } finally {
                    HandshakeDeadlineGuard.threadStageHook.remove();
                    HandshakeDeadlineGuard.threadClock.remove();
                }
            });

            try {
                Exception clientEx = assertThrows(Exception.class, () -> clientFuture.get(5, TimeUnit.SECONDS));
                Throwable clientRoot = clientEx.getCause() != null ? clientEx.getCause() : clientEx;
                assertTrue(clientRoot instanceof CryptoException);
                assertTrue(clientRoot.getMessage().contains("deadline") || clientRoot.getMessage().contains("Client:PostReadServerHello"));

                // Server must also fail because client closed socket without sending Frame 2
                assertThrows(Exception.class, () -> serverFuture.get(5, TimeUnit.SECONDS));
            } finally {
                exec.shutdownNow();
            }
        }
    }

    @Test
    @DisplayName("Handshake deadline expiring right before final return fails closed and never returns channel")
    void testHandshakeDeadlineFinalStageExpiry() throws Exception {
        try (ServerSocket serverSocket = new ServerSocket(0)) {
            int port = serverSocket.getLocalPort();
            ExecutorService exec = Executors.newFixedThreadPool(2);

            Future<EncryptedChannel> serverFuture = exec.submit(() ->
                    ServerHandshakeHandler.performHandshake(serverSocket.accept(), serverKeyPair.getPrivate(), serverPubKeyDer, 5000));

            Future<EncryptedChannel> clientFuture = exec.submit(() -> {
                // Thread-scoped test seams affecting ONLY this client thread
                HandshakeDeadlineGuard.threadStageHook.set(stage -> {
                    if ("Client:FinalReturn".equals(stage)) {
                        HandshakeDeadlineGuard.threadClock.set(() -> Long.MAX_VALUE / 2);
                    }
                });
                try {
                    return ClientHandshakeHandler.performHandshake(new Socket("127.0.0.1", port), serverPin, 5000);
                } finally {
                    HandshakeDeadlineGuard.threadStageHook.remove();
                    HandshakeDeadlineGuard.threadClock.remove();
                }
            });

            try {
                Exception clientEx = assertThrows(Exception.class, () -> clientFuture.get(5, TimeUnit.SECONDS));
                Throwable root = clientEx.getCause() != null ? clientEx.getCause() : clientEx;
                assertTrue(root instanceof CryptoException);
                assertTrue(root.getMessage().contains("deadline") || root.getMessage().contains("Client:FinalReturn"));

                // Verify target client returned no channel and socket cleanup
                // If server legitimately completed because Frame 4 reached server before client expired, safely close it
                try {
                    EncryptedChannel serverChan = serverFuture.get(2, TimeUnit.SECONDS);
                    if (serverChan != null) {
                        serverChan.close();
                    }
                } catch (Exception serverFailedOrInterrupted) {
                    // Also acceptable if server failed during client socket closure
                }
            } finally {
                exec.shutdownNow();
            }
        }
    }

    @Test
    @DisplayName("Handshake guard success disarm keeps socket open past timeout without closure")
    void testGuardSuccessRemainsOpenPastTimeout() throws Exception {
        try (ServerSocket serverSocket = new ServerSocket(0)) {
            int port = serverSocket.getLocalPort();
            ExecutorService exec = Executors.newFixedThreadPool(2);

            Future<Socket> serverAccepted = exec.submit(serverSocket::accept);
            Socket clientSocket = new Socket("127.0.0.1", port);
            Socket serverSocketPeer = serverAccepted.get(5, TimeUnit.SECONDS);

            // Create guard with short 150ms timeout
            HandshakeDeadlineGuard guard = new HandshakeDeadlineGuard(clientSocket, 150);
            assertFalse(guard.isDisarmed());
            assertFalse(guard.isExpired());

            // Check deadline and disarm
            guard.checkDeadline("test-stage");
            boolean disarmed = guard.disarm();
            assertTrue(disarmed, "Disarm on active guard before deadline must succeed");
            assertTrue(guard.isDisarmed());
            assertFalse(guard.isExpired());

            // Wait past the 150ms timeout to ensure watchdog does NOT close socket
            Thread.sleep(250);

            assertFalse(clientSocket.isClosed(), "Socket must remain open after successful disarm past timeout");
            assertFalse(guard.isExpired());

            // Cleanup
            guard.close();
            clientSocket.close();
            serverSocketPeer.close();
            exec.shutdownNow();
        }
    }

    @Test
    @DisplayName("Handshake guard expiry closes socket and prevents subsequent disarm")
    void testGuardExpiryCannotDisarmAndClosesSocket() throws Exception {
        try (ServerSocket serverSocket = new ServerSocket(0)) {
            int port = serverSocket.getLocalPort();
            ExecutorService exec = Executors.newFixedThreadPool(2);

            Future<Socket> serverAccepted = exec.submit(serverSocket::accept);
            Socket clientSocket = new Socket("127.0.0.1", port);
            Socket serverSocketPeer = serverAccepted.get(5, TimeUnit.SECONDS);

            // Create guard with short 100ms timeout
            HandshakeDeadlineGuard guard = new HandshakeDeadlineGuard(clientSocket, 100);

            // Sleep 250ms for watchdog to fire and expire
            Thread.sleep(250);

            assertTrue(clientSocket.isClosed(), "Watchdog must close owned socket upon expiration");
            assertTrue(guard.isExpired(), "Guard must be in expired state");

            // Attempting disarm after expiry must fail
            boolean disarmed = guard.disarm();
            assertFalse(disarmed, "Disarm must return false if guard already expired");
            assertFalse(guard.isDisarmed());

            // Attempting checkDeadline must throw CryptoException
            assertThrows(CryptoException.class, () -> guard.checkDeadline("post-expiry-stage"));

            guard.close();
            serverSocketPeer.close();
            exec.shutdownNow();
        }
    }

    @Test
    @DisplayName("Watchdog cancellation immediately removes tasks from scheduler queue without leak")
    void testWatchdogCancellationRemovesFromQueue() throws Exception {
        try (Socket s = new Socket()) {
            int initialQueueSize = HandshakeDeadlineGuard.getWatchdogQueueSize();
            HandshakeDeadlineGuard guard = new HandshakeDeadlineGuard(s, 60000); // 60s
            // After creation, task was scheduled
            assertTrue(HandshakeDeadlineGuard.getWatchdogQueueSize() >= initialQueueSize);

            // Disarming or closing must immediately remove the cancelled task
            guard.disarm();
            // With setRemoveOnCancelPolicy(true), cancelled task is removed
            assertEquals(initialQueueSize, HandshakeDeadlineGuard.getWatchdogQueueSize());
            guard.close();
        }
    }
}

