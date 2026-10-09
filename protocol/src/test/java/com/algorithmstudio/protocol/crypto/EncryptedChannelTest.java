package com.algorithmstudio.protocol.crypto;

import com.algorithmstudio.protocol.frame.FrameLimits;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.*;

class EncryptedChannelTest {

    private final SecureRandom random = new SecureRandom();

    private record ChannelPair(EncryptedChannel clientChannel, EncryptedChannel serverChannel) implements AutoCloseable {
        @Override
        public void close() throws Exception {
            clientChannel.close();
            serverChannel.close();
        }
    }

    private ChannelPair createConnectedLoopbackChannels() throws Exception {
        UUID sessionId = UUID.randomUUID();
        byte[] aesKeyC2S = new byte[32];
        byte[] aesKeyS2C = new byte[32];
        byte[] clientNoncePrefix = new byte[4];
        byte[] serverNoncePrefix = new byte[4];
        random.nextBytes(aesKeyC2S);
        random.nextBytes(aesKeyS2C);
        random.nextBytes(clientNoncePrefix);
        random.nextBytes(serverNoncePrefix);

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
    @DisplayName("EncryptedChannel roundtrip: bidirectional message exchange with sequence 1, 2, 3...")
    void testBidirectionalRoundtrip() throws Exception {
        try (ChannelPair pair = createConnectedLoopbackChannels()) {
            EncryptedChannel client = pair.clientChannel();
            EncryptedChannel server = pair.serverChannel();

            assertEquals(1L, client.getSendSequence());
            assertEquals(1L, server.getExpectedRecvSequence());

            // 1. Client -> Server RPC 1
            byte[] req1 = "{\"operation\":\"PING\",\"requestId\":\"1\"}".getBytes(StandardCharsets.UTF_8);
            client.write(req1);
            byte[] receivedReq1 = server.read();
            assertArrayEquals(req1, receivedReq1);
            assertEquals(2L, client.getSendSequence());
            assertEquals(2L, server.getExpectedRecvSequence());

            // 2. Server -> Client Response 1
            byte[] resp1 = "{\"ok\":true,\"status\":\"READY\"}".getBytes(StandardCharsets.UTF_8);
            server.write(resp1);
            byte[] receivedResp1 = client.read();
            assertArrayEquals(resp1, receivedResp1);
            assertEquals(2L, server.getSendSequence());
            assertEquals(2L, client.getExpectedRecvSequence());

            // 3. Client -> Server RPC 2
            byte[] req2 = "{\"operation\":\"AUTH_LOGIN\",\"requestId\":\"2\"}".getBytes(StandardCharsets.UTF_8);
            client.write(req2);
            byte[] receivedReq2 = server.read();
            assertArrayEquals(req2, receivedReq2);
            assertEquals(3L, client.getSendSequence());
            assertEquals(3L, server.getExpectedRecvSequence());
        }
    }

    @Test
    @DisplayName("EncryptedChannel fail-closed: tampered frame body closes socket and never delivers plaintext")
    void testTamperedFrameClosesChannel() throws Exception {
        UUID sessionId = UUID.randomUUID();
        byte[] aesKeyC2S = new byte[32];
        byte[] aesKeyS2C = new byte[32];
        byte[] clientNoncePrefix = new byte[4];
        byte[] serverNoncePrefix = new byte[4];
        random.nextBytes(aesKeyC2S);
        random.nextBytes(aesKeyS2C);
        random.nextBytes(clientNoncePrefix);
        random.nextBytes(serverNoncePrefix);

        try (ServerSocket serverSocket = new ServerSocket(0)) {
            int port = serverSocket.getLocalPort();

            ExecutorService exec = Executors.newSingleThreadExecutor();
            Future<Socket> serverAcceptedFuture = exec.submit(serverSocket::accept);

            Socket clientSocket = new Socket("127.0.0.1", port);
            Socket serverSocketAccepted = serverAcceptedFuture.get();
            exec.shutdown();

            EncryptedChannel serverChannel = EncryptedChannel.forServer(
                    serverSocketAccepted, sessionId, aesKeyC2S, aesKeyS2C, clientNoncePrefix, serverNoncePrefix);

            // Craft a frame manually with tampered tag
            AadHeader header = new AadHeader(CryptoConstants.DIRECTION_CLIENT_TO_SERVER, 1L, sessionId);
            byte[] aad = header.pack();
            byte[] nonce = AadHeader.constructNonce(clientNoncePrefix, 1L);
            byte[] plaintext = "Secret payload".getBytes(StandardCharsets.UTF_8);
            byte[] cipherWithTag = AesGcmCipher.encrypt(aesKeyC2S, nonce, aad, plaintext);

            // Flip 1 bit in tag
            cipherWithTag[cipherWithTag.length - 1] ^= 0x01;

            byte[] wireBody = new byte[29 + cipherWithTag.length];
            System.arraycopy(aad, 0, wireBody, 0, 29);
            System.arraycopy(cipherWithTag, 0, wireBody, 29, cipherWithTag.length);

            OutputStream clientOut = clientSocket.getOutputStream();
            int len = wireBody.length;
            clientOut.write((len >>> 24) & 0xFF);
            clientOut.write((len >>> 16) & 0xFF);
            clientOut.write((len >>> 8) & 0xFF);
            clientOut.write(len & 0xFF);
            clientOut.write(wireBody);
            clientOut.flush();

            // Server read must fail and close channel
            CryptoException ex = assertThrows(CryptoException.class, serverChannel::read);
            assertTrue(ex.getMessage().contains("tag") || ex.getMessage().contains("thay đổi"));
            assertFalse(serverChannel.isOpen());

            clientSocket.close();
            serverSocketAccepted.close();
        }
    }

    @Test
    @DisplayName("EncryptedChannel anti-replay & anti-skip: wrong sequence closes channel immediately")
    void testSequenceAnomalyRejection() throws Exception {
        UUID sessionId = UUID.randomUUID();
        byte[] aesKeyC2S = new byte[32];
        byte[] aesKeyS2C = new byte[32];
        byte[] clientNoncePrefix = new byte[4];
        byte[] serverNoncePrefix = new byte[4];
        random.nextBytes(aesKeyC2S);
        random.nextBytes(aesKeyS2C);
        random.nextBytes(clientNoncePrefix);
        random.nextBytes(serverNoncePrefix);

        try (ServerSocket serverSocket = new ServerSocket(0)) {
            int port = serverSocket.getLocalPort();

            ExecutorService exec = Executors.newSingleThreadExecutor();
            Future<Socket> serverAcceptedFuture = exec.submit(serverSocket::accept);

            Socket clientSocket = new Socket("127.0.0.1", port);
            Socket serverSocketAccepted = serverAcceptedFuture.get();
            exec.shutdown();

            EncryptedChannel serverChannel = EncryptedChannel.forServer(
                    serverSocketAccepted, sessionId, aesKeyC2S, aesKeyS2C, clientNoncePrefix, serverNoncePrefix);

            // Craft frame with sequence 2 instead of expected 1 (skip attack)
            AadHeader header = new AadHeader(CryptoConstants.DIRECTION_CLIENT_TO_SERVER, 2L, sessionId);
            byte[] aad = header.pack();
            byte[] nonce = AadHeader.constructNonce(clientNoncePrefix, 2L);
            byte[] plaintext = "Skip to seq 2".getBytes(StandardCharsets.UTF_8);
            byte[] cipherWithTag = AesGcmCipher.encrypt(aesKeyC2S, nonce, aad, plaintext);

            byte[] wireBody = new byte[29 + cipherWithTag.length];
            System.arraycopy(aad, 0, wireBody, 0, 29);
            System.arraycopy(cipherWithTag, 0, wireBody, 29, cipherWithTag.length);

            OutputStream clientOut = clientSocket.getOutputStream();
            int len = wireBody.length;
            clientOut.write((len >>> 24) & 0xFF);
            clientOut.write((len >>> 16) & 0xFF);
            clientOut.write((len >>> 8) & 0xFF);
            clientOut.write(len & 0xFF);
            clientOut.write(wireBody);
            clientOut.flush();

            CryptoException ex = assertThrows(CryptoException.class, serverChannel::read);
            assertTrue(ex.getMessage().contains("sequence"));
            assertFalse(serverChannel.isOpen());

            clientSocket.close();
            serverSocketAccepted.close();
        }
    }

    @Test
    @DisplayName("EncryptedChannel anti-reflection: direction mismatch closes channel immediately")
    void testAntiReflectionDirectionMismatch() throws Exception {
        UUID sessionId = UUID.randomUUID();
        byte[] aesKeyC2S = new byte[32];
        byte[] aesKeyS2C = new byte[32];
        byte[] clientNoncePrefix = new byte[4];
        byte[] serverNoncePrefix = new byte[4];
        random.nextBytes(aesKeyC2S);
        random.nextBytes(aesKeyS2C);
        random.nextBytes(clientNoncePrefix);
        random.nextBytes(serverNoncePrefix);

        try (ServerSocket serverSocket = new ServerSocket(0)) {
            int port = serverSocket.getLocalPort();

            ExecutorService exec = Executors.newSingleThreadExecutor();
            Future<Socket> serverAcceptedFuture = exec.submit(serverSocket::accept);

            Socket clientSocket = new Socket("127.0.0.1", port);
            Socket serverSocketAccepted = serverAcceptedFuture.get();
            exec.shutdown();

            EncryptedChannel clientChannel = EncryptedChannel.forClient(
                    clientSocket, sessionId, aesKeyC2S, aesKeyS2C, clientNoncePrefix, serverNoncePrefix);

            // Attacker reflects a client frame back to client (Direction 0x01 instead of 0x02)
            AadHeader header = new AadHeader(CryptoConstants.DIRECTION_CLIENT_TO_SERVER, 1L, sessionId);
            byte[] aad = header.pack();
            byte[] nonce = AadHeader.constructNonce(clientNoncePrefix, 1L);
            byte[] plaintext = "Reflected".getBytes(StandardCharsets.UTF_8);
            byte[] cipherWithTag = AesGcmCipher.encrypt(aesKeyC2S, nonce, aad, plaintext);

            byte[] wireBody = new byte[29 + cipherWithTag.length];
            System.arraycopy(aad, 0, wireBody, 0, 29);
            System.arraycopy(cipherWithTag, 0, wireBody, 29, cipherWithTag.length);

            OutputStream serverOut = serverSocketAccepted.getOutputStream();
            int len = wireBody.length;
            serverOut.write((len >>> 24) & 0xFF);
            serverOut.write((len >>> 16) & 0xFF);
            serverOut.write((len >>> 8) & 0xFF);
            serverOut.write(len & 0xFF);
            serverOut.write(wireBody);
            serverOut.flush();

            CryptoException ex = assertThrows(CryptoException.class, clientChannel::read);
            assertTrue(ex.getMessage().contains("phản xạ") || ex.getMessage().contains("direction"));
            assertFalse(clientChannel.isOpen());

            clientSocket.close();
            serverSocketAccepted.close();
        }
    }

    @Test
    @DisplayName("EncryptedChannel session ID mismatch closes channel immediately")
    void testSessionIdMismatch() throws Exception {
        UUID sessionId = UUID.randomUUID();
        UUID otherSessionId = UUID.randomUUID();

        byte[] aesKeyC2S = new byte[32];
        byte[] aesKeyS2C = new byte[32];
        byte[] clientNoncePrefix = new byte[4];
        byte[] serverNoncePrefix = new byte[4];
        random.nextBytes(aesKeyC2S);
        random.nextBytes(aesKeyS2C);
        random.nextBytes(clientNoncePrefix);
        random.nextBytes(serverNoncePrefix);

        try (ServerSocket serverSocket = new ServerSocket(0)) {
            int port = serverSocket.getLocalPort();

            ExecutorService exec = Executors.newSingleThreadExecutor();
            Future<Socket> serverAcceptedFuture = exec.submit(serverSocket::accept);

            Socket clientSocket = new Socket("127.0.0.1", port);
            Socket serverSocketAccepted = serverAcceptedFuture.get();
            exec.shutdown();

            EncryptedChannel serverChannel = EncryptedChannel.forServer(
                    serverSocketAccepted, sessionId, aesKeyC2S, aesKeyS2C, clientNoncePrefix, serverNoncePrefix);

            // Craft frame with otherSessionId
            AadHeader header = new AadHeader(CryptoConstants.DIRECTION_CLIENT_TO_SERVER, 1L, otherSessionId);
            byte[] aad = header.pack();
            byte[] nonce = AadHeader.constructNonce(clientNoncePrefix, 1L);
            byte[] plaintext = "Wrong session".getBytes(StandardCharsets.UTF_8);
            byte[] cipherWithTag = AesGcmCipher.encrypt(aesKeyC2S, nonce, aad, plaintext);

            byte[] wireBody = new byte[29 + cipherWithTag.length];
            System.arraycopy(aad, 0, wireBody, 0, 29);
            System.arraycopy(cipherWithTag, 0, wireBody, 29, cipherWithTag.length);

            OutputStream clientOut = clientSocket.getOutputStream();
            int len = wireBody.length;
            clientOut.write((len >>> 24) & 0xFF);
            clientOut.write((len >>> 16) & 0xFF);
            clientOut.write((len >>> 8) & 0xFF);
            clientOut.write(len & 0xFF);
            clientOut.write(wireBody);
            clientOut.flush();

            CryptoException ex = assertThrows(CryptoException.class, serverChannel::read);
            assertTrue(ex.getMessage().contains("Session ID") || ex.getMessage().contains("sessionId"));
            assertFalse(serverChannel.isOpen());

            clientSocket.close();
            serverSocketAccepted.close();
        }
    }

    @Test
    @DisplayName("EncryptedChannel sequence ceiling: Long.MAX_VALUE closes channel and never wraps around")
    void testSequenceCeilingEnforcement() throws Exception {
        UUID sessionId = UUID.randomUUID();
        byte[] aesKeyC2S = new byte[32];
        byte[] aesKeyS2C = new byte[32];
        byte[] clientNoncePrefix = new byte[4];
        byte[] serverNoncePrefix = new byte[4];
        random.nextBytes(aesKeyC2S);
        random.nextBytes(aesKeyS2C);
        random.nextBytes(clientNoncePrefix);
        random.nextBytes(serverNoncePrefix);

        try (ServerSocket serverSocket = new ServerSocket(0)) {
            int port = serverSocket.getLocalPort();

            ExecutorService exec = Executors.newSingleThreadExecutor();
            Future<Socket> serverAcceptedFuture = exec.submit(serverSocket::accept);

            Socket clientSocket = new Socket("127.0.0.1", port);
            Socket serverSocketAccepted = serverAcceptedFuture.get();
            exec.shutdown();

            // Client initialized with sequence already at Long.MAX_VALUE
            EncryptedChannel clientChannel = new EncryptedChannel(
                    clientSocket, clientSocket.getInputStream(), clientSocket.getOutputStream(),
                    sessionId, EncryptedChannel.Role.CLIENT, aesKeyC2S, aesKeyS2C,
                    clientNoncePrefix, serverNoncePrefix,
                    CryptoConstants.DIRECTION_CLIENT_TO_SERVER, CryptoConstants.DIRECTION_SERVER_TO_CLIENT,
                    FrameLimits.REQUEST_MAX_BYTES, FrameLimits.RESPONSE_MAX_BYTES,
                    Long.MAX_VALUE, 1L);

            CryptoException ex = assertThrows(CryptoException.class, () -> clientChannel.write(new byte[]{0x01}));
            assertTrue(ex.getMessage().contains("Long.MAX_VALUE"));
            assertFalse(clientChannel.isOpen());

            clientSocket.close();
            serverSocketAccepted.close();
        }
    }

    @Test
    @DisplayName("EncryptedChannel bounds enforcement: oversized plaintext rejected before allocation/encryption")
    void testOversizedFrameRejected() throws Exception {
        try (ChannelPair pair = createConnectedLoopbackChannels()) {
            EncryptedChannel client = pair.clientChannel();

            // Frame limit is 4 MiB (4,194,304 bytes).
            // Header is 29B, tag is 16B -> maximum plaintext is 4,194,259 bytes.
            // Plaintext of 4,194,260 bytes should be rejected before encryption!
            byte[] oversizedPlaintext = new byte[FrameLimits.REQUEST_MAX_BYTES - 44]; // 4,194,304 - 44 = 4,194,260 bytes
            CryptoException ex = assertThrows(CryptoException.class, () -> client.write(oversizedPlaintext));
            assertTrue(ex.getMessage().contains("giới hạn tối đa"));
        }
    }

    @Test
    @DisplayName("Actual replay of previously consumed frame is detected and closes channel")
    void testActualReplayOfConsumedFrame() throws Exception {
        UUID sessionId = UUID.randomUUID();
        byte[] aesKeyC2S = new byte[32];
        byte[] aesKeyS2C = new byte[32];
        byte[] clientNoncePrefix = new byte[4];
        byte[] serverNoncePrefix = new byte[4];
        random.nextBytes(aesKeyC2S);
        random.nextBytes(aesKeyS2C);
        random.nextBytes(clientNoncePrefix);
        random.nextBytes(serverNoncePrefix);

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

            // Craft valid Frame Seq 1
            AadHeader header1 = new AadHeader(CryptoConstants.DIRECTION_CLIENT_TO_SERVER, 1L, sessionId);
            byte[] aad1 = header1.pack();
            byte[] nonce1 = AadHeader.constructNonce(clientNoncePrefix, 1L);
            byte[] plaintext = "Legitimate frame 1".getBytes(StandardCharsets.UTF_8);
            byte[] cipherWithTag1 = AesGcmCipher.encrypt(aesKeyC2S, nonce1, aad1, plaintext);

            byte[] wireBody1 = new byte[29 + cipherWithTag1.length];
            System.arraycopy(aad1, 0, wireBody1, 0, 29);
            System.arraycopy(cipherWithTag1, 0, wireBody1, 29, cipherWithTag1.length);

            OutputStream clientOut = clientSocket.getOutputStream();
            int len = wireBody1.length;

            // 1. Send Frame Seq 1 first time
            clientOut.write((len >>> 24) & 0xFF);
            clientOut.write((len >>> 16) & 0xFF);
            clientOut.write((len >>> 8) & 0xFF);
            clientOut.write(len & 0xFF);
            clientOut.write(wireBody1);
            clientOut.flush();

            // Server reads and consumes Frame Seq 1 successfully
            byte[] consumed = serverChannel.read();
            assertArrayEquals(plaintext, consumed);
            assertEquals(2L, serverChannel.getExpectedRecvSequence());

            // 2. Replay the exact same consumed wire frame Seq 1
            clientOut.write((len >>> 24) & 0xFF);
            clientOut.write((len >>> 16) & 0xFF);
            clientOut.write((len >>> 8) & 0xFF);
            clientOut.write(len & 0xFF);
            clientOut.write(wireBody1);
            clientOut.flush();

            // Server must detect sequence mismatch (got 1, expected 2) and close channel immediately
            CryptoException ex = assertThrows(CryptoException.class, serverChannel::read);
            assertTrue(ex.getMessage().contains("replay") || ex.getMessage().contains("sequence"));
            assertFalse(serverChannel.isOpen());

            clientChannel.close();
            serverChannel.close();
        }
    }

    @Test
    @DisplayName("Invalid protocol version in AAD header is rejected and closes channel")
    void testInvalidVersionHeaderRejected() throws Exception {
        UUID sessionId = UUID.randomUUID();
        byte[] aesKeyC2S = new byte[32];
        byte[] aesKeyS2C = new byte[32];
        byte[] clientNoncePrefix = new byte[4];
        byte[] serverNoncePrefix = new byte[4];
        random.nextBytes(aesKeyC2S);
        random.nextBytes(aesKeyS2C);
        random.nextBytes(clientNoncePrefix);
        random.nextBytes(serverNoncePrefix);

        try (ServerSocket serverSocket = new ServerSocket(0)) {
            int port = serverSocket.getLocalPort();
            ExecutorService exec = Executors.newSingleThreadExecutor();
            Future<Socket> serverAcceptedFuture = exec.submit(serverSocket::accept);

            Socket clientSocket = new Socket("127.0.0.1", port);
            Socket serverSocketAccepted = serverAcceptedFuture.get();
            exec.shutdown();

            EncryptedChannel serverChannel = EncryptedChannel.forServer(
                    serverSocketAccepted, sessionId, aesKeyC2S, aesKeyS2C, clientNoncePrefix, serverNoncePrefix);

            // Craft frame with version 2 instead of 1
            AadHeader header = new AadHeader(2, CryptoConstants.DIRECTION_CLIENT_TO_SERVER, 1L, sessionId);
            byte[] aad = header.pack();
            byte[] nonce = AadHeader.constructNonce(clientNoncePrefix, 1L);
            byte[] plaintext = "Invalid version payload".getBytes(StandardCharsets.UTF_8);
            byte[] cipherWithTag = AesGcmCipher.encrypt(aesKeyC2S, nonce, aad, plaintext);

            byte[] wireBody = new byte[29 + cipherWithTag.length];
            System.arraycopy(aad, 0, wireBody, 0, 29);
            System.arraycopy(cipherWithTag, 0, wireBody, 29, cipherWithTag.length);

            OutputStream clientOut = clientSocket.getOutputStream();
            int len = wireBody.length;
            clientOut.write((len >>> 24) & 0xFF);
            clientOut.write((len >>> 16) & 0xFF);
            clientOut.write((len >>> 8) & 0xFF);
            clientOut.write(len & 0xFF);
            clientOut.write(wireBody);
            clientOut.flush();

            CryptoException ex = assertThrows(CryptoException.class, serverChannel::read);
            assertTrue(ex.getMessage().contains("Phiên bản giao thức"));
            assertFalse(serverChannel.isOpen());

            clientSocket.close();
            serverSocketAccepted.close();
        }
    }

    @Test
    @DisplayName("Exact inclusive body bound (29 AAD + 16 tag = 45 min) and sub-minimum rejected")
    void testExactInclusiveBodyBoundAndSubMinimum() throws Exception {
        assertEquals(29, CryptoConstants.AAD_HEADER_LENGTH_BYTES);
        assertEquals(16, CryptoConstants.AES_GCM_TAG_LENGTH_BYTES);
        assertEquals(45, CryptoConstants.MIN_ENCRYPTED_FRAME_BYTES);

        UUID sessionId = UUID.randomUUID();
        byte[] aesKeyC2S = new byte[32];
        byte[] aesKeyS2C = new byte[32];
        byte[] clientNoncePrefix = new byte[4];
        byte[] serverNoncePrefix = new byte[4];
        random.nextBytes(aesKeyC2S);
        random.nextBytes(aesKeyS2C);
        random.nextBytes(clientNoncePrefix);
        random.nextBytes(serverNoncePrefix);

        try (ServerSocket serverSocket = new ServerSocket(0)) {
            int port = serverSocket.getLocalPort();
            ExecutorService exec = Executors.newSingleThreadExecutor();
            Future<Socket> serverAcceptedFuture = exec.submit(serverSocket::accept);

            Socket clientSocket = new Socket("127.0.0.1", port);
            Socket serverSocketAccepted = serverAcceptedFuture.get();
            exec.shutdown();

            EncryptedChannel serverChannel = EncryptedChannel.forServer(
                    serverSocketAccepted, sessionId, aesKeyC2S, aesKeyS2C, clientNoncePrefix, serverNoncePrefix);

            // Sub-minimum wire body: 44 bytes (< 45 min)
            byte[] subMinWireBody = new byte[44];
            OutputStream clientOut = clientSocket.getOutputStream();
            int len = subMinWireBody.length;
            clientOut.write((len >>> 24) & 0xFF);
            clientOut.write((len >>> 16) & 0xFF);
            clientOut.write((len >>> 8) & 0xFF);
            clientOut.write(len & 0xFF);
            clientOut.write(subMinWireBody);
            clientOut.flush();

            CryptoException ex = assertThrows(CryptoException.class, serverChannel::read);
            assertTrue(ex.getMessage().contains("quá ngắn"));
            assertFalse(serverChannel.isOpen());

            clientSocket.close();
            serverSocketAccepted.close();
        }
    }

    @Test
    @DisplayName("Constructor hardening rejects invalid sequences, directions, roles, and limits")
    void testConstructorHardening() throws Exception {
        UUID sessionId = UUID.randomUUID();
        byte[] key32 = new byte[32];
        byte[] prefix4 = new byte[4];

        try (ServerSocket ss = new ServerSocket(0);
             Socket client = new Socket("127.0.0.1", ss.getLocalPort());
             Socket server = ss.accept()) {

            // Negative initial send sequence
            assertThrows(IllegalArgumentException.class, () -> new EncryptedChannel(
                    client, client.getInputStream(), client.getOutputStream(),
                    sessionId, EncryptedChannel.Role.CLIENT, key32, key32, prefix4, prefix4,
                    CryptoConstants.DIRECTION_CLIENT_TO_SERVER, CryptoConstants.DIRECTION_SERVER_TO_CLIENT,
                    FrameLimits.REQUEST_MAX_BYTES, FrameLimits.RESPONSE_MAX_BYTES, -1L, 1L));

            // Negative initial recv sequence
            assertThrows(IllegalArgumentException.class, () -> new EncryptedChannel(
                    client, client.getInputStream(), client.getOutputStream(),
                    sessionId, EncryptedChannel.Role.CLIENT, key32, key32, prefix4, prefix4,
                    CryptoConstants.DIRECTION_CLIENT_TO_SERVER, CryptoConstants.DIRECTION_SERVER_TO_CLIENT,
                    FrameLimits.REQUEST_MAX_BYTES, FrameLimits.RESPONSE_MAX_BYTES, 1L, -1L));

            // Invalid send direction
            assertThrows(IllegalArgumentException.class, () -> new EncryptedChannel(
                    client, client.getInputStream(), client.getOutputStream(),
                    sessionId, EncryptedChannel.Role.CLIENT, key32, key32, prefix4, prefix4,
                    (byte) 0x05, CryptoConstants.DIRECTION_SERVER_TO_CLIENT,
                    FrameLimits.REQUEST_MAX_BYTES, FrameLimits.RESPONSE_MAX_BYTES, 1L, 1L));

            // Matching send and recv direction
            assertThrows(IllegalArgumentException.class, () -> new EncryptedChannel(
                    client, client.getInputStream(), client.getOutputStream(),
                    sessionId, EncryptedChannel.Role.CLIENT, key32, key32, prefix4, prefix4,
                    CryptoConstants.DIRECTION_CLIENT_TO_SERVER, CryptoConstants.DIRECTION_CLIENT_TO_SERVER,
                    FrameLimits.REQUEST_MAX_BYTES, FrameLimits.RESPONSE_MAX_BYTES, 1L, 1L));

            // Role CLIENT with SERVER directions
            assertThrows(IllegalArgumentException.class, () -> new EncryptedChannel(
                    client, client.getInputStream(), client.getOutputStream(),
                    sessionId, EncryptedChannel.Role.CLIENT, key32, key32, prefix4, prefix4,
                    CryptoConstants.DIRECTION_SERVER_TO_CLIENT, CryptoConstants.DIRECTION_CLIENT_TO_SERVER,
                    FrameLimits.REQUEST_MAX_BYTES, FrameLimits.RESPONSE_MAX_BYTES, 1L, 1L));

            // Unbounded or negative limits below 45 bytes
            assertThrows(IllegalArgumentException.class, () -> new EncryptedChannel(
                    client, client.getInputStream(), client.getOutputStream(),
                    sessionId, EncryptedChannel.Role.CLIENT, key32, key32, prefix4, prefix4,
                    CryptoConstants.DIRECTION_CLIENT_TO_SERVER, CryptoConstants.DIRECTION_SERVER_TO_CLIENT,
                    44, FrameLimits.RESPONSE_MAX_BYTES, 1L, 1L));
        }
    }

    @Test
    @DisplayName("Cross-session AES isolation: authenticating frame under different session AES keys fails tag check")
    void testCrossSessionAesIsolation() throws Exception {
        try (ChannelPair pair1 = createConnectedLoopbackChannels();
             ChannelPair pair2 = createConnectedLoopbackChannels()) {

            byte[] plaintext = "Confidential Session 1 Data".getBytes(StandardCharsets.UTF_8);

            // Client 1 sends to Server 1
            pair1.clientChannel().write(plaintext);
            byte[] server1Recv = pair1.serverChannel().read();
            assertArrayEquals(plaintext, server1Recv);

            // Now craft a frame with Session 1's key and inject into pair2's server
            byte[] keyC2S_Session1 = pair1.clientChannel().getSessionId().toString().getBytes(StandardCharsets.UTF_8); // different key
            // Decrypting pair1's ciphertext with pair2's key must fail AEAD tag check
            AadHeader header2 = new AadHeader(CryptoConstants.DIRECTION_CLIENT_TO_SERVER, 1L, pair2.clientChannel().getSessionId());
            byte[] aad2 = header2.pack();
            byte[] nonce2 = AadHeader.constructNonce(new byte[]{1, 2, 3, 4}, 1L);

            byte[] cipherWithTagFromOtherKey = AesGcmCipher.encrypt(new byte[32], nonce2, aad2, plaintext);

            // Feed into server2
            Socket clientSock2 = pair2.clientChannel().getSocket();
            int len = 29 + cipherWithTagFromOtherKey.length;
            byte[] wireBody = new byte[len];
            System.arraycopy(aad2, 0, wireBody, 0, 29);
            System.arraycopy(cipherWithTagFromOtherKey, 0, wireBody, 29, cipherWithTagFromOtherKey.length);

            OutputStream out = clientSock2.getOutputStream();
            out.write((len >>> 24) & 0xFF);
            out.write((len >>> 16) & 0xFF);
            out.write((len >>> 8) & 0xFF);
            out.write(len & 0xFF);
            out.write(wireBody);
            out.flush();

            // Server 2 decryption must fail tag verification
            CryptoException ex = assertThrows(CryptoException.class, pair2.serverChannel()::read);
            assertTrue(ex.getMessage().contains("tag") || ex.getMessage().contains("thay đổi"));
        }
    }
}
