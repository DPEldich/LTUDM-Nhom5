package com.algorithmstudio.protocol.crypto;

import com.algorithmstudio.protocol.error.FramingException;
import com.algorithmstudio.protocol.frame.FrameLimits;
import com.algorithmstudio.protocol.frame.FrameReader;
import com.algorithmstudio.protocol.frame.FrameWriter;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Socket;
import java.util.Arrays;
import java.util.Objects;
import java.util.UUID;

/**
 * Bounded, authenticated, directional encrypted channel over a TCP socket (PROTOCOL_V1 §4.3 & §4.4).
 *
 * Invariants:
 * 1. Monotonic signed 64-bit sequence counters per direction (handshake uses 0, RPC starts at 1).
 * 2. Hard sequence ceiling: closes immediately when Long.MAX_VALUE is reached; NEVER wraps around.
 * 3. Exact expected sequence verification: rejects replays, skips, and out-of-order frames.
 * 4. Strict direction verification: rejects reflection attacks (mirroring messages).
 * 5. Strict session ID verification: rejects frames belonging to other sessions.
 * 6. Hard pre-allocation and pre-encryption bounds checking (handshake 32KiB, request 4MiB, response 16MiB).
 * 7. Fail-closed: on tamper, tag error, reflection, or sequence anomaly, closes socket immediately and NEVER delivers plaintext to handler.
 * 8. Sequence cannot be reused after encryption failure: failed encrypt transitions channel to broken state.
 * 9. Zero credential exposure: keys, passwords, and nonces are excluded from logs, errors, and toString().
 */
public final class EncryptedChannel implements AutoCloseable {

    public enum Role {
        CLIENT,
        SERVER
    }

    private final Socket socket;
    private final InputStream in;
    private final OutputStream out;
    private final UUID sessionId;
    private final Role role;

    private final SecretKey sendKey;
    private final SecretKey recvKey;
    private final byte[] sendNoncePrefix;
    private final byte[] recvNoncePrefix;
    private final byte sendDirection;
    private final byte recvDirection;

    private final int maxOutgoingLimit;
    private final int maxIncomingLimit;

    private long sendSequence;
    private long expectedRecvSequence;
    private volatile boolean closed = false;

    private final Object sendLock = new Object();
    private final Object recvLock = new Object();

    public EncryptedChannel(Socket socket,
                            InputStream in,
                            OutputStream out,
                            UUID sessionId,
                            Role role,
                            byte[] sendKeyBytes,
                            byte[] recvKeyBytes,
                            byte[] sendNoncePrefix,
                            byte[] recvNoncePrefix,
                            byte sendDirection,
                            byte recvDirection,
                            int maxOutgoingLimit,
                            int maxIncomingLimit,
                            long initialSendSequence,
                            long initialRecvSequence) {
        this.socket = Objects.requireNonNull(socket, "socket cannot be null");
        this.in = Objects.requireNonNull(in, "in cannot be null");
        this.out = Objects.requireNonNull(out, "out cannot be null");
        this.sessionId = Objects.requireNonNull(sessionId, "sessionId cannot be null");
        this.role = Objects.requireNonNull(role, "role cannot be null");

        Objects.requireNonNull(sendKeyBytes, "sendKeyBytes cannot be null");
        Objects.requireNonNull(recvKeyBytes, "recvKeyBytes cannot be null");
        Objects.requireNonNull(sendNoncePrefix, "sendNoncePrefix cannot be null");
        Objects.requireNonNull(recvNoncePrefix, "recvNoncePrefix cannot be null");

        if (sendKeyBytes.length != CryptoConstants.AES_KEY_SIZE_BYTES) throw new IllegalArgumentException("sendKeyBytes must be 32 bytes");
        if (recvKeyBytes.length != CryptoConstants.AES_KEY_SIZE_BYTES) throw new IllegalArgumentException("recvKeyBytes must be 32 bytes");
        if (sendNoncePrefix.length != CryptoConstants.NONCE_PREFIX_LENGTH_BYTES) throw new IllegalArgumentException("sendNoncePrefix must be 4 bytes");
        if (recvNoncePrefix.length != CryptoConstants.NONCE_PREFIX_LENGTH_BYTES) throw new IllegalArgumentException("recvNoncePrefix must be 4 bytes");

        if (initialSendSequence < 0) {
            throw new IllegalArgumentException("initialSendSequence không được là số âm: " + initialSendSequence);
        }
        if (initialRecvSequence < 0) {
            throw new IllegalArgumentException("initialRecvSequence không được là số âm: " + initialRecvSequence);
        }

        if (sendDirection != CryptoConstants.DIRECTION_CLIENT_TO_SERVER && sendDirection != CryptoConstants.DIRECTION_SERVER_TO_CLIENT) {
            throw new IllegalArgumentException("sendDirection không hợp lệ: 0x" + String.format("%02X", sendDirection));
        }
        if (recvDirection != CryptoConstants.DIRECTION_CLIENT_TO_SERVER && recvDirection != CryptoConstants.DIRECTION_SERVER_TO_CLIENT) {
            throw new IllegalArgumentException("recvDirection không hợp lệ: 0x" + String.format("%02X", recvDirection));
        }
        if (sendDirection == recvDirection) {
            throw new IllegalArgumentException("sendDirection và recvDirection không được trùng nhau: 0x" + String.format("%02X", sendDirection));
        }

        if (role == Role.CLIENT) {
            if (sendDirection != CryptoConstants.DIRECTION_CLIENT_TO_SERVER || recvDirection != CryptoConstants.DIRECTION_SERVER_TO_CLIENT) {
                throw new IllegalArgumentException("Role CLIENT yêu cầu sendDirection=0x01 và recvDirection=0x02");
            }
        } else if (role == Role.SERVER) {
            if (sendDirection != CryptoConstants.DIRECTION_SERVER_TO_CLIENT || recvDirection != CryptoConstants.DIRECTION_CLIENT_TO_SERVER) {
                throw new IllegalArgumentException("Role SERVER yêu cầu sendDirection=0x02 và recvDirection=0x01");
            }
        }

        if (maxOutgoingLimit < CryptoConstants.MIN_ENCRYPTED_FRAME_BYTES || maxOutgoingLimit > FrameLimits.RESPONSE_MAX_BYTES) {
            throw new IllegalArgumentException("maxOutgoingLimit không hợp lệ: " + maxOutgoingLimit +
                    " (yêu cầu từ " + CryptoConstants.MIN_ENCRYPTED_FRAME_BYTES + " đến " + FrameLimits.RESPONSE_MAX_BYTES + ")");
        }
        if (maxIncomingLimit < CryptoConstants.MIN_ENCRYPTED_FRAME_BYTES || maxIncomingLimit > FrameLimits.RESPONSE_MAX_BYTES) {
            throw new IllegalArgumentException("maxIncomingLimit không hợp lệ: " + maxIncomingLimit +
                    " (yêu cầu từ " + CryptoConstants.MIN_ENCRYPTED_FRAME_BYTES + " đến " + FrameLimits.RESPONSE_MAX_BYTES + ")");
        }

        this.sendKey = new SecretKeySpec(sendKeyBytes, CryptoConstants.AES_ALGORITHM);
        this.recvKey = new SecretKeySpec(recvKeyBytes, CryptoConstants.AES_ALGORITHM);
        this.sendNoncePrefix = sendNoncePrefix.clone();
        this.recvNoncePrefix = recvNoncePrefix.clone();
        this.sendDirection = sendDirection;
        this.recvDirection = recvDirection;
        this.maxOutgoingLimit = maxOutgoingLimit;
        this.maxIncomingLimit = maxIncomingLimit;
        this.sendSequence = initialSendSequence;
        this.expectedRecvSequence = initialRecvSequence;
    }

    /**
     * Factory for Client-side encrypted channel (after handshake).
     * RPC requests send Direction 0x01 (max 4 MiB), RPC responses receive Direction 0x02 (max 16 MiB).
     */
    public static EncryptedChannel forClient(Socket socket,
                                             UUID sessionId,
                                             byte[] aesKeyClientToServer,
                                             byte[] aesKeyServerToClient,
                                             byte[] clientNoncePrefix,
                                             byte[] serverNoncePrefix) throws IOException {
        return new EncryptedChannel(
                socket,
                socket.getInputStream(),
                socket.getOutputStream(),
                sessionId,
                Role.CLIENT,
                aesKeyClientToServer,
                aesKeyServerToClient,
                clientNoncePrefix,
                serverNoncePrefix,
                CryptoConstants.DIRECTION_CLIENT_TO_SERVER,
                CryptoConstants.DIRECTION_SERVER_TO_CLIENT,
                FrameLimits.REQUEST_MAX_BYTES,   // Client sends requests <= 4 MiB
                FrameLimits.RESPONSE_MAX_BYTES,  // Client receives responses <= 16 MiB
                1L, // Handshake finished at 0; RPC begins at 1
                1L
        );
    }

    /**
     * Factory for Server-side encrypted channel (after handshake).
     * RPC requests receive Direction 0x01 (max 4 MiB), RPC responses send Direction 0x02 (max 16 MiB).
     */
    public static EncryptedChannel forServer(Socket socket,
                                             UUID sessionId,
                                             byte[] aesKeyClientToServer,
                                             byte[] aesKeyServerToClient,
                                             byte[] clientNoncePrefix,
                                             byte[] serverNoncePrefix) throws IOException {
        return new EncryptedChannel(
                socket,
                socket.getInputStream(),
                socket.getOutputStream(),
                sessionId,
                Role.SERVER,
                aesKeyServerToClient,
                aesKeyClientToServer,
                serverNoncePrefix,
                clientNoncePrefix,
                CryptoConstants.DIRECTION_SERVER_TO_CLIENT,
                CryptoConstants.DIRECTION_CLIENT_TO_SERVER,
                FrameLimits.RESPONSE_MAX_BYTES,  // Server sends responses <= 16 MiB
                FrameLimits.REQUEST_MAX_BYTES,   // Server receives requests <= 4 MiB
                1L, // Handshake finished at 0; RPC begins at 1
                1L
        );
    }

    /**
     * Encrypts and sends a plaintext message inside an authenticated frame.
     * Enforces pre-allocation frame bounds and monotonic sequence progression.
     *
     * @param plaintext raw plaintext bytes
     * @throws CryptoException if channel is closed, sequence is exhausted, or encryption fails
     * @throws IOException on socket write failure
     */
    public void write(byte[] plaintext) throws CryptoException, IOException {
        if (closed) {
            throw new CryptoException("Kênh mã hóa đã đóng hoặc bị lỗi; không thể gửi dữ liệu.");
        }
        Objects.requireNonNull(plaintext, "plaintext cannot be null");

        synchronized (sendLock) {
            if (closed) {
                throw new CryptoException("Kênh mã hóa đã đóng hoặc bị lỗi; không thể gửi dữ liệu.");
            }

            // Sequence ceiling protection: NEVER wrap around Long.MAX_VALUE!
            if (sendSequence == Long.MAX_VALUE) {
                closeQuietly();
                throw new CryptoException("Bộ đếm sequence đã đạt giá trị tối đa (Long.MAX_VALUE). Kênh đã bị đóng để bảo mật.");
            }

            // Bounded frame verification BEFORE allocation or encryption (64-bit long prevents overflow):
            long totalFrameBodyLength = (long) CryptoConstants.AAD_HEADER_LENGTH_BYTES + (long) plaintext.length + (long) CryptoConstants.AES_GCM_TAG_LENGTH_BYTES;
            if (totalFrameBodyLength > (long) maxOutgoingLimit) {
                throw new CryptoException("Kích thước khung tin sau khi mã hóa vượt quá giới hạn tối đa cho phép: " +
                        totalFrameBodyLength + " > " + maxOutgoingLimit + " bytes.");
            }

            // Advance sequence: cannot reuse sequence even if encryption fails
            long currentSeq = sendSequence++;

            try {
                AadHeader header = new AadHeader(sendDirection, currentSeq, sessionId);
                byte[] aadBytes = header.pack();
                byte[] nonce = AadHeader.constructNonce(sendNoncePrefix, currentSeq);

                byte[] cipherWithTag = AesGcmCipher.encrypt(sendKey, nonce, aadBytes, plaintext);

                byte[] wireBody = new byte[CryptoConstants.AAD_HEADER_LENGTH_BYTES + cipherWithTag.length];
                System.arraycopy(aadBytes, 0, wireBody, 0, CryptoConstants.AAD_HEADER_LENGTH_BYTES);
                System.arraycopy(cipherWithTag, 0, wireBody, CryptoConstants.AAD_HEADER_LENGTH_BYTES, cipherWithTag.length);

                FrameWriter.writeFrame(out, wireBody, maxOutgoingLimit);
            } catch (Exception e) {
                // Fail-closed: invalidate channel on encryption or transport failure
                closeQuietly();
                if (e instanceof CryptoException ce) throw ce;
                if (e instanceof IOException ioe) throw ioe;
                throw new CryptoException("Lỗi gửi dữ liệu qua kênh mã hóa", e);
            }
        }
    }

    /**
     * Reads and authenticates an incoming encrypted frame, returning the verified plaintext.
     *
     * @return decrypted plaintext, or null if peer performed clean socket closure (clean EOF)
     * @throws FramingException on framing violations (truncated header, body, or oversized frame)
     * @throws CryptoException on bad tag, replay, out-of-order sequence, reflection, or version mismatch
     * @throws IOException on underlying I/O error
     */
    public byte[] read() throws FramingException, CryptoException, IOException {
        if (closed) {
            throw new CryptoException("Kênh mã hóa đã đóng; không thể đọc dữ liệu.");
        }

        synchronized (recvLock) {
            if (closed) {
                throw new CryptoException("Kênh mã hóa đã đóng; không thể đọc dữ liệu.");
            }

            byte[] wireBody;
            try {
                wireBody = FrameReader.readFrame(in, maxIncomingLimit);
            } catch (FramingException e) {
                if (e.getErrorType() == FramingException.FramingErrorType.CLEAN_EOF) {
                    closeQuietly();
                    return null;
                }
                closeQuietly();
                throw e;
            } catch (IOException e) {
                closeQuietly();
                throw e;
            }

            if (wireBody.length < CryptoConstants.MIN_ENCRYPTED_FRAME_BYTES) {
                closeQuietly();
                throw new CryptoException("Khung tin mã hóa quá ngắn: " + wireBody.length +
                        " bytes (tối thiểu " + CryptoConstants.MIN_ENCRYPTED_FRAME_BYTES + " bytes).");
            }

            // 1. Unpack & verify AAD header (first 29 bytes)
            byte[] aadBytes = Arrays.copyOfRange(wireBody, 0, CryptoConstants.AAD_HEADER_LENGTH_BYTES);
            AadHeader header;
            try {
                header = AadHeader.unpack(aadBytes);
            } catch (CryptoException e) {
                closeQuietly();
                throw e;
            }

            // 2. Strict direction verification (anti-reflection)
            if (header.getDirection() != recvDirection) {
                closeQuietly();
                throw new CryptoException("Chiều truyền thông (direction) không hợp lệ: nhận được 0x" +
                        String.format("%02X", header.getDirection()) + ", yêu cầu 0x" +
                        String.format("%02X", recvDirection) + " (phát hiện tấn công phản xạ / reflection attack).");
            }

            // 3. Strict session ID verification
            if (!sessionId.equals(header.getSessionId())) {
                closeQuietly();
                throw new CryptoException("Mã phiên (sessionId) không khớp với phiên hiện tại. Kênh bị đóng.");
            }

            // 4. Exact sequence verification (anti-replay, anti-skip, anti-reorder)
            if (header.getSequence() != expectedRecvSequence) {
                closeQuietly();
                throw new CryptoException("Số thứ tự khung tin (sequence) không hợp lệ: nhận được " +
                        header.getSequence() + ", yêu cầu đúng " + expectedRecvSequence +
                        " (phát hiện tấn công phát lại / replay attack hoặc mất gói tin).");
            }

            // 5. Decrypt and verify GCM authentication tag
            byte[] cipherWithTag = Arrays.copyOfRange(wireBody, CryptoConstants.AAD_HEADER_LENGTH_BYTES, wireBody.length);
            byte[] nonce = AadHeader.constructNonce(recvNoncePrefix, header.getSequence());

            byte[] plaintext;
            try {
                plaintext = AesGcmCipher.decrypt(recvKey, nonce, aadBytes, cipherWithTag);
            } catch (CryptoException e) {
                // Tag failure: Close immediately and NEVER deliver plaintext!
                closeQuietly();
                throw e;
            }

            // 6. Monotonic increment of expected receive sequence
            if (expectedRecvSequence == Long.MAX_VALUE) {
                closeQuietly();
                throw new CryptoException("Bộ đếm sequence nhận đã đạt ngưỡng tối đa (Long.MAX_VALUE). Kênh đã bị đóng.");
            }
            expectedRecvSequence++;

            return plaintext;
        }
    }

    private void closeQuietly() {
        closed = true;
        try {
            socket.close();
        } catch (IOException ignored) {}
    }

    @Override
    public void close() throws IOException {
        closed = true;
        socket.close();
    }

    public boolean isOpen() {
        return !closed && socket.isConnected() && !socket.isClosed();
    }

    public UUID getSessionId() {
        return sessionId;
    }

    public Role getRole() {
        return role;
    }

    public long getSendSequence() {
        return sendSequence;
    }

    public long getExpectedRecvSequence() {
        return expectedRecvSequence;
    }

    public byte getSendDirection() {
        return sendDirection;
    }

    public byte getRecvDirection() {
        return recvDirection;
    }

    public Socket getSocket() {
        return socket;
    }

    @Override
    public String toString() {
        // SECURITY: Exclude secret keys, nonces, and session tokens from toString!
        return "EncryptedChannel[sessionId=" + sessionId + ", role=" + role +
                ", open=" + isOpen() + ", sendSeq=" + sendSequence +
                ", recvSeq=" + expectedRecvSequence + "]";
    }
}
