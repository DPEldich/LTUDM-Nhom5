package com.algorithmstudio.protocol.crypto;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Objects;
import java.util.UUID;

/**
 * Packs and unpacks the 29-byte Additional Authenticated Data (AAD) header (PROTOCOL_V1 §4.4).
 *
 * Layout:
 * - version   (4 bytes Big-Endian): 0x00000001
 * - direction (1 byte): 0x01 (Client->Server) or 0x02 (Server->Client)
 * - sequence  (8 bytes Big-Endian): Monotonic signed 64-bit sequence counter
 * - sessionId (16 bytes Big-Endian): 128-bit UUID (mostSigBits, leastSigBits)
 * Total: 29 bytes.
 */
public final class AadHeader {

    public static final int HEADER_LENGTH = CryptoConstants.AAD_HEADER_LENGTH_BYTES; // 29

    private final int version;
    private final byte direction;
    private final long sequence;
    private final UUID sessionId;

    public AadHeader(int version, byte direction, long sequence, UUID sessionId) {
        this.version = version;
        this.direction = direction;
        this.sequence = sequence;
        this.sessionId = Objects.requireNonNull(sessionId, "sessionId cannot be null");
    }

    public AadHeader(byte direction, long sequence, UUID sessionId) {
        this(CryptoConstants.PROTOCOL_VERSION, direction, sequence, sessionId);
    }

    /**
     * Packs this header into a 29-byte array.
     */
    public byte[] pack() {
        ByteBuffer buf = ByteBuffer.allocate(HEADER_LENGTH);
        buf.order(ByteOrder.BIG_ENDIAN);
        buf.putInt(version);
        buf.put(direction);
        buf.putLong(sequence);
        buf.putLong(sessionId.getMostSignificantBits());
        buf.putLong(sessionId.getLeastSignificantBits());
        return buf.array();
    }

    /**
     * Unpacks and strictly validates a 29-byte AAD header.
     *
     * @param bytes header bytes
     * @return unpacked AadHeader
     * @throws CryptoException if length is not 29 or version is unsupported
     */
    public static AadHeader unpack(byte[] bytes) throws CryptoException {
        if (bytes == null || bytes.length != HEADER_LENGTH) {
            throw new CryptoException("Độ dài AAD header không hợp lệ: " +
                    (bytes == null ? "null" : bytes.length + " bytes (yêu cầu đúng 29 bytes)."));
        }

        ByteBuffer buf = ByteBuffer.wrap(bytes);
        buf.order(ByteOrder.BIG_ENDIAN);
        int version = buf.getInt();
        if (version != CryptoConstants.PROTOCOL_VERSION) {
            throw new CryptoException("Phiên bản giao thức trong AAD header không được hỗ trợ: " +
                    version + " (yêu cầu phiên bản 1).");
        }

        byte direction = buf.get();
        if (direction != CryptoConstants.DIRECTION_CLIENT_TO_SERVER &&
            direction != CryptoConstants.DIRECTION_SERVER_TO_CLIENT) {
            throw new CryptoException("Chiều truyền thông (direction) trong AAD header không hợp lệ: 0x" +
                    String.format("%02X", direction));
        }

        long sequence = buf.getLong();
        long msb = buf.getLong();
        long lsb = buf.getLong();
        UUID sessionId = new UUID(msb, lsb);

        return new AadHeader(version, direction, sequence, sessionId);
    }

    /**
     * Helper to construct a 96-bit (12-byte) AES-GCM nonce:
     * Nonce = NoncePrefix (4 bytes) || Sequence (8 bytes Big-Endian).
     */
    public static byte[] constructNonce(byte[] noncePrefix, long sequence) {
        if (noncePrefix == null || noncePrefix.length != CryptoConstants.NONCE_PREFIX_LENGTH_BYTES) {
            throw new IllegalArgumentException("noncePrefix must be 4 bytes");
        }
        byte[] nonce = new byte[CryptoConstants.AES_GCM_NONCE_LENGTH_BYTES]; // 12
        System.arraycopy(noncePrefix, 0, nonce, 0, 4);
        ByteBuffer.wrap(nonce, 4, 8).order(ByteOrder.BIG_ENDIAN).putLong(sequence);
        return nonce;
    }

    public int getVersion() {
        return version;
    }

    public byte getDirection() {
        return direction;
    }

    public long getSequence() {
        return sequence;
    }

    public UUID getSessionId() {
        return sessionId;
    }

    @Override
    public String toString() {
        return "AadHeader[version=" + version + ", dir=0x" + String.format("%02X", direction) +
                ", seq=" + sequence + ", session=" + sessionId + "]";
    }
}
