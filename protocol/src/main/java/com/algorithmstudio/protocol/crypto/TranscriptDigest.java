package com.algorithmstudio.protocol.crypto;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Objects;

/**
 * Computes canonical TranscriptInput and TranscriptDigest (PROTOCOL_V1 §4.2).
 *
 * Formula:
 * TranscriptInput = uint32(len(H)) || H || uint32(len(K)) || K
 * TranscriptDigest = SHA-256(TranscriptInput) (32 binary bytes)
 */
public final class TranscriptDigest {

    private TranscriptDigest() {}

    /**
     * Builds the serialized TranscriptInput byte sequence.
     *
     * @param hBytes raw transmitted bytes of SERVER_HELLO (no JSON re-serialization)
     * @param kBytes raw 384-byte RSA ciphertext of CLIENT_KEY_EXCHANGE
     * @return concatenated byte array
     */
    public static byte[] buildTranscriptInput(byte[] hBytes, byte[] kBytes) {
        Objects.requireNonNull(hBytes, "hBytes cannot be null");
        Objects.requireNonNull(kBytes, "kBytes cannot be null");

        ByteBuffer buf = ByteBuffer.allocate(4 + hBytes.length + 4 + kBytes.length);
        buf.order(ByteOrder.BIG_ENDIAN);
        buf.putInt(hBytes.length);
        buf.put(hBytes);
        buf.putInt(kBytes.length);
        buf.put(kBytes);
        return buf.array();
    }

    /**
     * Computes the 32-byte SHA-256 transcript digest from raw H and K bytes.
     *
     * @param hBytes raw transmitted bytes of SERVER_HELLO
     * @param kBytes raw 384-byte RSA ciphertext of CLIENT_KEY_EXCHANGE
     * @return 32-byte binary SHA-256 digest
     */
    public static byte[] compute(byte[] hBytes, byte[] kBytes) {
        byte[] input = buildTranscriptInput(hBytes, kBytes);
        try {
            MessageDigest md = MessageDigest.getInstance(CryptoConstants.SHA256_ALGORITHM);
            return md.digest(input);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Hàm băm SHA-256 không khả dụng trong JRE", e);
        }
    }
}
