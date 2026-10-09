package com.algorithmstudio.protocol.crypto;

import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Objects;

/**
 * Packs and unpacks the fixed 138-byte binary layout for CLIENT_KEY_EXCHANGE (PROTOCOL_V1 §4.3).
 *
 * Layout:
 * 0x00..0x01 (2 bytes):  Magic Header ('A', 'V' -> 0x41, 0x56)
 * 0x02..0x21 (32 bytes): clientNonce
 * 0x22..0x41 (32 bytes): aesKeyClientToServer
 * 0x42..0x61 (32 bytes): aesKeyServerToClient
 * 0x62..0x65 (4 bytes):  clientNoncePrefix
 * 0x66..0x69 (4 bytes):  serverNoncePrefix
 * 0x6A..0x89 (32 bytes): transcriptHashSoFar = SHA-256(H)
 * Total: 138 bytes.
 */
public final class ClientKeyExchangeMaterial {

    public static final int TOTAL_LENGTH = CryptoConstants.CLIENT_MATERIAL_LENGTH_BYTES; // 138

    private final byte[] clientNonce;           // 32B
    private final byte[] aesKeyClientToServer;  // 32B
    private final byte[] aesKeyServerToClient;  // 32B
    private final byte[] clientNoncePrefix;     // 4B
    private final byte[] serverNoncePrefix;     // 4B
    private final byte[] transcriptHashSoFar;   // 32B

    public ClientKeyExchangeMaterial(byte[] clientNonce,
                                     byte[] aesKeyClientToServer,
                                     byte[] aesKeyServerToClient,
                                     byte[] clientNoncePrefix,
                                     byte[] serverNoncePrefix,
                                     byte[] transcriptHashSoFar) {
        Objects.requireNonNull(clientNonce, "clientNonce cannot be null");
        Objects.requireNonNull(aesKeyClientToServer, "aesKeyClientToServer cannot be null");
        Objects.requireNonNull(aesKeyServerToClient, "aesKeyServerToClient cannot be null");
        Objects.requireNonNull(clientNoncePrefix, "clientNoncePrefix cannot be null");
        Objects.requireNonNull(serverNoncePrefix, "serverNoncePrefix cannot be null");
        Objects.requireNonNull(transcriptHashSoFar, "transcriptHashSoFar cannot be null");

        if (clientNonce.length != 32) throw new IllegalArgumentException("clientNonce must be 32 bytes");
        if (aesKeyClientToServer.length != 32) throw new IllegalArgumentException("aesKeyClientToServer must be 32 bytes");
        if (aesKeyServerToClient.length != 32) throw new IllegalArgumentException("aesKeyServerToClient must be 32 bytes");
        if (clientNoncePrefix.length != 4) throw new IllegalArgumentException("clientNoncePrefix must be 4 bytes");
        if (serverNoncePrefix.length != 4) throw new IllegalArgumentException("serverNoncePrefix must be 4 bytes");
        if (transcriptHashSoFar.length != 32) throw new IllegalArgumentException("transcriptHashSoFar must be 32 bytes");

        this.clientNonce = clientNonce.clone();
        this.aesKeyClientToServer = aesKeyClientToServer.clone();
        this.aesKeyServerToClient = aesKeyServerToClient.clone();
        this.clientNoncePrefix = clientNoncePrefix.clone();
        this.serverNoncePrefix = serverNoncePrefix.clone();
        this.transcriptHashSoFar = transcriptHashSoFar.clone();
    }

    /**
     * Generates fresh cryptographic material using the provided SecureRandom and transcript hash SHA-256(H).
     */
    public static ClientKeyExchangeMaterial generateFresh(SecureRandom random, byte[] transcriptHashSoFar) {
        Objects.requireNonNull(random, "SecureRandom cannot be null");
        Objects.requireNonNull(transcriptHashSoFar, "transcriptHashSoFar cannot be null");
        if (transcriptHashSoFar.length != 32) {
            throw new IllegalArgumentException("transcriptHashSoFar must be 32 bytes");
        }

        byte[] clientNonce = new byte[32];
        byte[] aesKeyC2S = new byte[32];
        byte[] aesKeyS2C = new byte[32];
        byte[] clientNoncePrefix = new byte[4];
        byte[] serverNoncePrefix = new byte[4];

        random.nextBytes(clientNonce);
        random.nextBytes(aesKeyC2S);
        random.nextBytes(aesKeyS2C);
        random.nextBytes(clientNoncePrefix);
        random.nextBytes(serverNoncePrefix);

        return new ClientKeyExchangeMaterial(clientNonce, aesKeyC2S, aesKeyS2C,
                clientNoncePrefix, serverNoncePrefix, transcriptHashSoFar.clone());
    }

    /**
     * Packs the material into a 138-byte array.
     */
    public byte[] pack() {
        byte[] buf = new byte[TOTAL_LENGTH];
        buf[0] = CryptoConstants.MAGIC_BYTE_0; // 'A'
        buf[1] = CryptoConstants.MAGIC_BYTE_1; // 'V'
        System.arraycopy(clientNonce, 0, buf, 2, 32);
        System.arraycopy(aesKeyClientToServer, 0, buf, 34, 32);
        System.arraycopy(aesKeyServerToClient, 0, buf, 66, 32);
        System.arraycopy(clientNoncePrefix, 0, buf, 98, 4);
        System.arraycopy(serverNoncePrefix, 0, buf, 102, 4);
        System.arraycopy(transcriptHashSoFar, 0, buf, 106, 32);
        return buf;
    }

    /**
     * Unpacks and strictly validates the 138-byte binary layout.
     *
     * @param bytes binary data (must be exactly 138 bytes)
     * @return unpacked ClientKeyExchangeMaterial
     * @throws CryptoException if length is wrong or magic bytes do not match 'AV'
     */
    public static ClientKeyExchangeMaterial unpack(byte[] bytes) throws CryptoException {
        if (bytes == null || bytes.length != TOTAL_LENGTH) {
            throw new CryptoException("Dữ liệu CLIENT_KEY_EXCHANGE không đúng kích thước: " +
                    (bytes == null ? "null" : bytes.length + " bytes (yêu cầu đúng 138 bytes)."));
        }

        if (bytes[0] != CryptoConstants.MAGIC_BYTE_0 || bytes[1] != CryptoConstants.MAGIC_BYTE_1) {
            throw new CryptoException("Dữ liệu CLIENT_KEY_EXCHANGE có magic header không hợp lệ: " +
                    String.format("0x%02X, 0x%02X (yêu cầu 'AV': 0x41, 0x56).", bytes[0], bytes[1]));
        }

        byte[] clientNonce = Arrays.copyOfRange(bytes, 2, 34);
        byte[] aesKeyC2S = Arrays.copyOfRange(bytes, 34, 66);
        byte[] aesKeyS2C = Arrays.copyOfRange(bytes, 66, 98);
        byte[] clientNoncePrefix = Arrays.copyOfRange(bytes, 98, 102);
        byte[] serverNoncePrefix = Arrays.copyOfRange(bytes, 102, 106);
        byte[] transcriptHashSoFar = Arrays.copyOfRange(bytes, 106, 138);

        return new ClientKeyExchangeMaterial(clientNonce, aesKeyC2S, aesKeyS2C,
                clientNoncePrefix, serverNoncePrefix, transcriptHashSoFar);
    }

    public byte[] getClientNonce() {
        return clientNonce.clone();
    }

    public byte[] getAesKeyClientToServer() {
        return aesKeyClientToServer.clone();
    }

    public byte[] getAesKeyServerToClient() {
        return aesKeyServerToClient.clone();
    }

    public byte[] getClientNoncePrefix() {
        return clientNoncePrefix.clone();
    }

    public byte[] getServerNoncePrefix() {
        return serverNoncePrefix.clone();
    }

    public byte[] getTranscriptHashSoFar() {
        return transcriptHashSoFar.clone();
    }

    /**
     * Securely wipes sensitive key arrays in memory.
     */
    public void zeroize() {
        Arrays.fill(clientNonce, (byte) 0);
        Arrays.fill(aesKeyClientToServer, (byte) 0);
        Arrays.fill(aesKeyServerToClient, (byte) 0);
        Arrays.fill(clientNoncePrefix, (byte) 0);
        Arrays.fill(serverNoncePrefix, (byte) 0);
        Arrays.fill(transcriptHashSoFar, (byte) 0);
    }

    @Override
    public String toString() {
        // SECURITY: Never leak keys or nonces in toString!
        return "ClientKeyExchangeMaterial[length=138, magic=AV]";
    }
}
