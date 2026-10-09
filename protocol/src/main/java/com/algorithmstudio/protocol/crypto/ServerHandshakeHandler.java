package com.algorithmstudio.protocol.crypto;

import com.algorithmstudio.protocol.error.FramingException;
import com.algorithmstudio.protocol.error.ProtocolException;
import com.algorithmstudio.protocol.frame.FrameReader;
import com.algorithmstudio.protocol.frame.FrameWriter;

import java.io.IOException;
import java.io.OutputStream;
import java.net.Socket;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.PrivateKey;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.Objects;
import java.util.UUID;

/**
 * Server-side cryptographic handshake execution (PROTOCOL_V1 §4.1).
 *
 * Sequence of events:
 * 1. Generates sessionId (UUID) and serverNonce (32B).
 * 2. Emits Frame 1: SERVER_HELLO (plaintext, <= 32 KiB) -> byte array H.
 * 3. Reads Frame 2: CLIENT_KEY_EXCHANGE (384 bytes) -> ciphertext K.
 * 4. Decrypts K via RSA-3072 OAEP, unpacks 138B material, verifies transcriptHashSoFar == SHA-256(H).
 * 5. Computes canonical TranscriptDigest.
 * 6. Emits Frame 3: SERVER_FINISHED (AES-256 GCM, Direction 0x02, Seq 0).
 * 7. Reads and verifies Frame 4: CLIENT_ACK (AES-256 GCM, Direction 0x01, Seq 0).
 * 8. Returns fully established Server EncryptedChannel (RPC sequences start at 1).
 */
public final class ServerHandshakeHandler {

    private ServerHandshakeHandler() {}

    /**
     * Executes the server handshake on a connected socket.
     *
     * @param socket connected client socket
     * @param serverPrivateKey server RSA-3072 private key
     * @param serverPublicKeyDer binary X.509 DER SubjectPublicKeyInfo bytes of server public key
     * @param timeoutMillis monotonic deadline timeout in milliseconds (e.g. 5000 ms)
     * @return established EncryptedChannel
     * @throws ProtocolException on handshake validation or crypto failure
     * @throws IOException on socket I/O error
     */
    public static EncryptedChannel performHandshake(Socket socket,
                                                    PrivateKey serverPrivateKey,
                                                    byte[] serverPublicKeyDer,
                                                    long timeoutMillis) throws ProtocolException, IOException {
        return performHandshake(socket, serverPrivateKey, serverPublicKeyDer, timeoutMillis, new SecureRandom());
    }

    public static EncryptedChannel performHandshake(Socket socket,
                                                    PrivateKey serverPrivateKey,
                                                    byte[] serverPublicKeyDer,
                                                    long timeoutMillis,
                                                    SecureRandom random) throws ProtocolException, IOException {
        Objects.requireNonNull(socket, "socket cannot be null");
        Objects.requireNonNull(serverPrivateKey, "serverPrivateKey cannot be null");
        Objects.requireNonNull(serverPublicKeyDer, "serverPublicKeyDer cannot be null");
        Objects.requireNonNull(random, "random cannot be null");

        try {
            int originalTimeout = socket.getSoTimeout();

            HandshakeDeadlineGuard guard = new HandshakeDeadlineGuard(socket, timeoutMillis);
            try {
                MonotonicDeadlineInputStream deadlineIn = new MonotonicDeadlineInputStream(socket.getInputStream(), guard);
                OutputStream out = socket.getOutputStream();

                // 1. Generate session parameters
                UUID sessionId = UUID.randomUUID();
                byte[] serverNonce = new byte[CryptoConstants.NONCE_LENGTH_BYTES];
                random.nextBytes(serverNonce);

                String serverNonceB64 = Base64.getEncoder().encodeToString(serverNonce);
                String pubKeyB64 = Base64.getEncoder().encodeToString(serverPublicKeyDer);

                // 2. Emit Frame 1: SERVER_HELLO
                guard.checkDeadline("Server:PreWriteServerHello");
                ServerHelloDto helloDto = new ServerHelloDto(CryptoConstants.PROTOCOL_VERSION, sessionId.toString(), serverNonceB64, pubKeyB64);
                byte[] hBytes = HandshakeCodec.encodeServerHello(helloDto);
                FrameWriter.writeHandshakeFrame(out, hBytes);
                guard.checkDeadline("Server:PostWriteServerHello");

                // 3. Read Frame 2: CLIENT_KEY_EXCHANGE
                guard.checkDeadline("Server:PreReadClientKeyExchange");
                byte[] kBytes = FrameReader.readHandshakeFrame(deadlineIn);
                guard.checkDeadline("Server:PostReadClientKeyExchange");

                if (kBytes.length != CryptoConstants.RSA_MODULUS_BYTES) {
                    throw new CryptoException("Kích thước CLIENT_KEY_EXCHANGE không hợp lệ: " + kBytes.length +
                            " bytes (yêu cầu đúng 384 bytes).");
                }

                // 4. Decrypt K and verify material
                byte[] material138 = RsaOaepCipher.decrypt(serverPrivateKey, kBytes);
                ClientKeyExchangeMaterial material = ClientKeyExchangeMaterial.unpack(material138);

                // Verify transcriptHashSoFar matches SHA-256(H)
                byte[] expectedHashH;
                try {
                    MessageDigest md = MessageDigest.getInstance(CryptoConstants.SHA256_ALGORITHM);
                    expectedHashH = md.digest(hBytes);
                } catch (NoSuchAlgorithmException e) {
                    throw new IllegalStateException("Hàm băm SHA-256 không khả dụng trong JRE", e);
                }

                if (!MessageDigest.isEqual(expectedHashH, material.getTranscriptHashSoFar())) {
                    throw new CryptoException("Xác thực bắt tay thất bại: transcriptHashSoFar không khớp với SHA-256(H). " +
                            "Dữ liệu SERVER_HELLO có thể đã bị sửa đổi trên đường truyền.");
                }

                // 5. Compute canonical TranscriptDigest
                byte[] transcriptDigest = TranscriptDigest.compute(hBytes, kBytes);

                byte[] aesKeyC2S = material.getAesKeyClientToServer();
                byte[] aesKeyS2C = material.getAesKeyServerToClient();
                byte[] clientNoncePrefix = material.getClientNoncePrefix();
                byte[] serverNoncePrefix = material.getServerNoncePrefix();

                // 6. Emit Frame 3: SERVER_FINISHED (AES-256 GCM, Direction 0x02, Seq 0)
                byte[] serverVerifyData = HmacVerifyData.compute(aesKeyS2C, CryptoConstants.LABEL_SERVER_FINISHED, transcriptDigest);
                String serverVerifyDataB64 = Base64.getEncoder().encodeToString(serverVerifyData);
                HandshakeConfirmationDto finishedDto = new HandshakeConfirmationDto(CryptoConstants.HANDSHAKE_STATUS_READY, serverVerifyDataB64);
                byte[] finishedPlaintext = HandshakeCodec.encodeConfirmation(finishedDto);

                AadHeader finishedAadHeader = new AadHeader(CryptoConstants.DIRECTION_SERVER_TO_CLIENT, 0L, sessionId);
                byte[] finishedAad = finishedAadHeader.pack();
                byte[] finishedNonce = AadHeader.constructNonce(serverNoncePrefix, 0L);
                byte[] finishedCipherWithTag = AesGcmCipher.encrypt(aesKeyS2C, finishedNonce, finishedAad, finishedPlaintext);

                byte[] finishedWireBody = new byte[CryptoConstants.AAD_HEADER_LENGTH_BYTES + finishedCipherWithTag.length];
                System.arraycopy(finishedAad, 0, finishedWireBody, 0, CryptoConstants.AAD_HEADER_LENGTH_BYTES);
                System.arraycopy(finishedCipherWithTag, 0, finishedWireBody, CryptoConstants.AAD_HEADER_LENGTH_BYTES, finishedCipherWithTag.length);

                guard.checkDeadline("Server:PreWriteServerFinished");
                FrameWriter.writeHandshakeFrame(out, finishedWireBody);
                guard.checkDeadline("Server:PostWriteServerFinished");

                // 7. Read and verify Frame 4: CLIENT_ACK (AES-256 GCM, Direction 0x01, Seq 0)
                guard.checkDeadline("Server:PreReadClientAck");
                byte[] ackWireBody = FrameReader.readHandshakeFrame(deadlineIn);
                guard.checkDeadline("Server:PostReadClientAck");

                if (ackWireBody.length < CryptoConstants.MIN_ENCRYPTED_FRAME_BYTES) {
                    throw new CryptoException("Khung tin CLIENT_ACK quá ngắn: " + ackWireBody.length + " bytes.");
                }

                byte[] ackAad = Arrays.copyOfRange(ackWireBody, 0, CryptoConstants.AAD_HEADER_LENGTH_BYTES);
                AadHeader ackHeader = AadHeader.unpack(ackAad);

                if (ackHeader.getDirection() != CryptoConstants.DIRECTION_CLIENT_TO_SERVER) {
                    throw new CryptoException("Chiều tin CLIENT_ACK không hợp lệ: 0x" + String.format("%02X", ackHeader.getDirection()) +
                            " (yêu cầu 0x01).");
                }
                if (ackHeader.getSequence() != 0L) {
                    throw new CryptoException("Sequence CLIENT_ACK không hợp lệ: " + ackHeader.getSequence() + " (yêu cầu 0).");
                }
                if (!sessionId.equals(ackHeader.getSessionId())) {
                    throw new CryptoException("SessionId trong CLIENT_ACK không khớp với phiên bắt tay.");
                }

                byte[] ackCipherWithTag = Arrays.copyOfRange(ackWireBody, CryptoConstants.AAD_HEADER_LENGTH_BYTES, ackWireBody.length);
                byte[] ackNonce = AadHeader.constructNonce(clientNoncePrefix, 0L);
                byte[] ackPlaintext = AesGcmCipher.decrypt(aesKeyC2S, ackNonce, ackAad, ackCipherWithTag);

                HandshakeConfirmationDto ackDto = HandshakeCodec.decodeConfirmation(ackPlaintext, "ClientAck");
                byte[] ackVerifyData = Base64.getDecoder().decode(ackDto.getVerifyData());
                HmacVerifyData.verify(aesKeyC2S, CryptoConstants.LABEL_CLIENT_ACK, transcriptDigest, ackVerifyData);

                // 8. Check deadline right before returning channel
                guard.checkDeadline("Server:FinalReturn");

                // Disarm watchdog only after verified success transition
                if (!guard.disarm()) {
                    throw new CryptoException("Thời hạn bắt tay mật mã đã hết trước khi hoàn tất kênh.");
                }
                material.zeroize();
                socket.setSoTimeout(originalTimeout);
                return EncryptedChannel.forServer(socket, sessionId, aesKeyC2S, aesKeyS2C, clientNoncePrefix, serverNoncePrefix);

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
            throw new CryptoException("Lỗi trong quá trình bắt tay phía máy chủ", e);
        }
    }
}
