package com.algorithmstudio.protocol.crypto;

import com.algorithmstudio.protocol.error.FramingException;
import com.algorithmstudio.protocol.error.ProtocolException;
import com.algorithmstudio.protocol.frame.FrameReader;
import com.algorithmstudio.protocol.frame.FrameWriter;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.spec.InvalidKeySpecException;
import java.security.spec.X509EncodedKeySpec;
import java.util.Arrays;
import java.util.Base64;
import java.util.Objects;
import java.util.UUID;

/**
 * Client-side cryptographic handshake execution (PROTOCOL_V1 §4.1).
 *
 * Sequence of events:
 * 1. Validates configured public key pin BEFORE connecting / beginning handshake.
 * 2. Reads Frame 1: SERVER_HELLO (plaintext, <= 32 KiB) -> exact raw transmitted bytes H.
 * 3. Decodes SERVER_HELLO, verifies public key DER against configured pin (constant-time).
 * 4. Generates 138-byte fresh material including SHA-256(H).
 * 5. Emits Frame 2: CLIENT_KEY_EXCHANGE (384 bytes ciphertext K).
 * 6. Computes canonical TranscriptDigest.
 * 7. Reads and verifies Frame 3: SERVER_FINISHED (AES-256 GCM, Direction 0x02, Seq 0).
 * 8. Emits Frame 4: CLIENT_ACK (AES-256 GCM, Direction 0x01, Seq 0).
 * 9. Returns fully established Client EncryptedChannel (RPC sequences start at 1).
 */
public final class ClientHandshakeHandler {

    private ClientHandshakeHandler() {}

    /**
     * Connects to the server over TCP and performs the cryptographic handshake (PROTOCOL_V1 §4.1).
     *
     * Validates that the configured public key pin is present, non-blank, non-placeholder, and
     * valid 64-hex format BEFORE constructing or connecting the TCP socket.
     *
     * @param host server hostname or IP address
     * @param port server port (1..65535)
     * @param configuredPublicKeyPin 64-hex character public key pin
     * @param connectTimeoutMs socket connect timeout in milliseconds
     * @param handshakeTimeoutMs total monotonic handshake deadline in milliseconds
     * @return fully established EncryptedChannel
     * @throws ProtocolException on handshake validation or crypto failure
     * @throws IOException on connection or I/O failure
     */
    public static EncryptedChannel connect(String host,
                                           int port,
                                           String configuredPublicKeyPin,
                                           int connectTimeoutMs,
                                           long handshakeTimeoutMs) throws ProtocolException, IOException {
        return connect(host, port, configuredPublicKeyPin, connectTimeoutMs, handshakeTimeoutMs, new SecureRandom());
    }

    public static EncryptedChannel connect(String host,
                                           int port,
                                           String configuredPublicKeyPin,
                                           int connectTimeoutMs,
                                           long handshakeTimeoutMs,
                                           SecureRandom random) throws ProtocolException, IOException {
        Objects.requireNonNull(host, "host cannot be null");
        if (port <= 0 || port > 65535) {
            throw new IllegalArgumentException("Port không hợp lệ: " + port);
        }
        if (connectTimeoutMs <= 0) {
            throw new IllegalArgumentException("connectTimeoutMs phải > 0 (nhận được: " + connectTimeoutMs + ")");
        }
        if (handshakeTimeoutMs <= 0) {
            throw new IllegalArgumentException("handshakeTimeoutMs phải > 0 (nhận được: " + handshakeTimeoutMs + ")");
        }

        // CRITICAL: Validate PIN BEFORE opening or constructing any TCP connection!
        String normalizedPin = PinValidator.validatePinFormat(configuredPublicKeyPin);

        Socket socket = new Socket();
        try {
            socket.connect(new InetSocketAddress(host, port), connectTimeoutMs);
            return performHandshake(socket, normalizedPin, handshakeTimeoutMs, random);
        } catch (Exception e) {
            try {
                socket.close();
            } catch (IOException ignored) {}
            if (e instanceof ProtocolException pe) throw pe;
            if (e instanceof IOException ioe) throw ioe;
            throw new CryptoException("Kết nối hoặc bắt tay với máy chủ thất bại (" + host + ":" + port + ")", e);
        }
    }

    /**
     * Executes the client handshake on a connected socket.
     *
     * @param socket connected server socket
     * @param configuredPublicKeyPin 64-character hex pin from client configuration
     * @param timeoutMillis monotonic deadline timeout in milliseconds (e.g. 5000 ms)
     * @return established EncryptedChannel
     * @throws ProtocolException on handshake validation or crypto failure
     * @throws IOException on socket I/O error
     */
    public static EncryptedChannel performHandshake(Socket socket,
                                                    String configuredPublicKeyPin,
                                                    long timeoutMillis) throws ProtocolException, IOException {
        return performHandshake(socket, configuredPublicKeyPin, timeoutMillis, new SecureRandom());
    }

    public static EncryptedChannel performHandshake(Socket socket,
                                                    String configuredPublicKeyPin,
                                                    long timeoutMillis,
                                                    SecureRandom random) throws ProtocolException, IOException {
        Objects.requireNonNull(socket, "socket cannot be null");
        Objects.requireNonNull(configuredPublicKeyPin, "configuredPublicKeyPin cannot be null");
        Objects.requireNonNull(random, "random cannot be null");

        try {
            int originalTimeout = socket.getSoTimeout();

            // CRITICAL: Fail fast if configured pin is missing, blank, placeholder, or invalid hex
            String normalizedPin = PinValidator.validatePinFormat(configuredPublicKeyPin);

            HandshakeDeadlineGuard guard = new HandshakeDeadlineGuard(socket, timeoutMillis);
            try {
                MonotonicDeadlineInputStream deadlineIn = new MonotonicDeadlineInputStream(socket.getInputStream(), guard);
                OutputStream out = socket.getOutputStream();

                // 1. Read Frame 1: SERVER_HELLO
                guard.checkDeadline("Client:PreReadServerHello");
                byte[] hBytes = FrameReader.readHandshakeFrame(deadlineIn);
                guard.checkDeadline("Client:PostReadServerHello");

                // 2. Decode SERVER_HELLO and extract parameters
                ServerHelloDto helloDto = HandshakeCodec.decodeServerHello(hBytes);
                UUID sessionId = helloDto.getSessionUuid();
                byte[] serverPubKeyDer = Base64.getDecoder().decode(helloDto.getServerPublicKeyDer());

                // 3. Cryptographic pinning verification: verify server public key against pin
                PinValidator.verifyPin(serverPubKeyDer, normalizedPin);

                // Construct RSA PublicKey from DER
                PublicKey serverPublicKey;
                try {
                    KeyFactory kf = KeyFactory.getInstance(CryptoConstants.RSA_ALGORITHM);
                    serverPublicKey = kf.generatePublic(new X509EncodedKeySpec(serverPubKeyDer));
                } catch (NoSuchAlgorithmException | InvalidKeySpecException e) {
                    throw new CryptoException("Không thể tạo khóa công khai RSA từ DER của máy chủ", e);
                }

                // 4. Compute transcriptHashSoFar = SHA-256(H) and generate fresh material
                byte[] transcriptHashSoFar;
                try {
                    MessageDigest md = MessageDigest.getInstance(CryptoConstants.SHA256_ALGORITHM);
                    transcriptHashSoFar = md.digest(hBytes);
                } catch (NoSuchAlgorithmException e) {
                    throw new IllegalStateException("Hàm băm SHA-256 không khả dụng trong JRE", e);
                }

                ClientKeyExchangeMaterial material = ClientKeyExchangeMaterial.generateFresh(random, transcriptHashSoFar);
                byte[] material138 = material.pack();

                // 5. Encrypt material with RSA-3072 OAEP -> K (384 bytes)
                byte[] kBytes = RsaOaepCipher.encrypt(serverPublicKey, material138);

                // 6. Emit Frame 2: CLIENT_KEY_EXCHANGE
                guard.checkDeadline("Client:PreWriteKeyExchange");
                FrameWriter.writeHandshakeFrame(out, kBytes);
                guard.checkDeadline("Client:PostWriteKeyExchange");

                // 7. Compute canonical TranscriptDigest
                byte[] transcriptDigest = TranscriptDigest.compute(hBytes, kBytes);

                byte[] aesKeyC2S = material.getAesKeyClientToServer();
                byte[] aesKeyS2C = material.getAesKeyServerToClient();
                byte[] clientNoncePrefix = material.getClientNoncePrefix();
                byte[] serverNoncePrefix = material.getServerNoncePrefix();

                // 8. Read and verify Frame 3: SERVER_FINISHED (AES-256 GCM, Direction 0x02, Seq 0)
                guard.checkDeadline("Client:PreReadServerFinished");
                byte[] finishedWireBody = FrameReader.readHandshakeFrame(deadlineIn);
                guard.checkDeadline("Client:PostReadServerFinished");

                if (finishedWireBody.length < CryptoConstants.MIN_ENCRYPTED_FRAME_BYTES) {
                    throw new CryptoException("Khung tin SERVER_FINISHED quá ngắn: " + finishedWireBody.length + " bytes.");
                }

                byte[] finishedAad = Arrays.copyOfRange(finishedWireBody, 0, CryptoConstants.AAD_HEADER_LENGTH_BYTES);
                AadHeader finishedHeader = AadHeader.unpack(finishedAad);

                if (finishedHeader.getDirection() != CryptoConstants.DIRECTION_SERVER_TO_CLIENT) {
                    throw new CryptoException("Chiều tin SERVER_FINISHED không hợp lệ: 0x" +
                            String.format("%02X", finishedHeader.getDirection()) + " (yêu cầu 0x02).");
                }
                if (finishedHeader.getSequence() != 0L) {
                    throw new CryptoException("Sequence SERVER_FINISHED không hợp lệ: " + finishedHeader.getSequence() + " (yêu cầu 0).");
                }
                if (!sessionId.equals(finishedHeader.getSessionId())) {
                    throw new CryptoException("SessionId trong SERVER_FINISHED không khớp với phiên bắt tay.");
                }

                byte[] finishedCipherWithTag = Arrays.copyOfRange(finishedWireBody, CryptoConstants.AAD_HEADER_LENGTH_BYTES, finishedWireBody.length);
                byte[] finishedNonce = AadHeader.constructNonce(serverNoncePrefix, 0L);
                byte[] finishedPlaintext = AesGcmCipher.decrypt(aesKeyS2C, finishedNonce, finishedAad, finishedCipherWithTag);

                HandshakeConfirmationDto finishedDto = HandshakeCodec.decodeConfirmation(finishedPlaintext, "ServerFinished");
                byte[] finishedVerifyData = Base64.getDecoder().decode(finishedDto.getVerifyData());
                HmacVerifyData.verify(aesKeyS2C, CryptoConstants.LABEL_SERVER_FINISHED, transcriptDigest, finishedVerifyData);

                // 9. Emit Frame 4: CLIENT_ACK (AES-256 GCM, Direction 0x01, Seq 0)
                byte[] clientVerifyData = HmacVerifyData.compute(aesKeyC2S, CryptoConstants.LABEL_CLIENT_ACK, transcriptDigest);
                String clientVerifyDataB64 = Base64.getEncoder().encodeToString(clientVerifyData);
                HandshakeConfirmationDto ackDto = new HandshakeConfirmationDto(CryptoConstants.HANDSHAKE_STATUS_READY, clientVerifyDataB64);
                byte[] ackPlaintext = HandshakeCodec.encodeConfirmation(ackDto);

                AadHeader ackAadHeader = new AadHeader(CryptoConstants.DIRECTION_CLIENT_TO_SERVER, 0L, sessionId);
                byte[] ackAad = ackAadHeader.pack();
                byte[] ackNonce = AadHeader.constructNonce(clientNoncePrefix, 0L);
                byte[] ackCipherWithTag = AesGcmCipher.encrypt(aesKeyC2S, ackNonce, ackAad, ackPlaintext);

                byte[] ackWireBody = new byte[CryptoConstants.AAD_HEADER_LENGTH_BYTES + ackCipherWithTag.length];
                System.arraycopy(ackAad, 0, ackWireBody, 0, CryptoConstants.AAD_HEADER_LENGTH_BYTES);
                System.arraycopy(ackCipherWithTag, 0, ackWireBody, CryptoConstants.AAD_HEADER_LENGTH_BYTES, ackCipherWithTag.length);

                guard.checkDeadline("Client:PreWriteClientAck");
                FrameWriter.writeHandshakeFrame(out, ackWireBody);
                guard.checkDeadline("Client:PostWriteClientAck");

                // 10. Check deadline right before returning channel
                guard.checkDeadline("Client:FinalReturn");

                // Disarm watchdog only after verified success transition
                if (!guard.disarm()) {
                    throw new CryptoException("Thời hạn bắt tay mật mã đã hết trước khi hoàn tất kênh.");
                }
                material.zeroize();
                socket.setSoTimeout(originalTimeout);
                return EncryptedChannel.forClient(socket, sessionId, aesKeyC2S, aesKeyS2C, clientNoncePrefix, serverNoncePrefix);

            } catch (Exception e) {
                guard.close();
                throw e;
            }

        } catch (Exception e) {
            try {
                socket.close();
            } catch (IOException ignored) {}
            if (e instanceof ProtocolException pe) throw pe;
            if (e instanceof IOException ioe) throw ioe;
            throw new CryptoException("Lỗi trong quá trình bắt tay phía client", e);
        }
    }
}
