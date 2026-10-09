package com.algorithmstudio.protocol.crypto;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Objects;

/**
 * Computes and verifies HMAC-SHA256 verifyData for SERVER_FINISHED and CLIENT_ACK (PROTOCOL_V1 §4.2).
 *
 * Formula:
 * VerifyData = HMAC-SHA256(directionAESKey, ASCII(DomainLabel) || TranscriptDigest)
 */
public final class HmacVerifyData {

    private HmacVerifyData() {}

    /**
     * Computes the 32-byte HMAC-SHA256 verifyData.
     *
     * @param directionalAesKey 32-byte AES key for that direction
     * @param domainLabel ASCII domain label (e.g. "ALGOVISUAL_V1_SERVER_FINISHED")
     * @param transcriptDigest 32-byte binary TranscriptDigest
     * @return 32-byte binary HMAC result
     */
    public static byte[] compute(byte[] directionalAesKey, String domainLabel, byte[] transcriptDigest) {
        Objects.requireNonNull(directionalAesKey, "directionalAesKey cannot be null");
        Objects.requireNonNull(domainLabel, "domainLabel cannot be null");
        Objects.requireNonNull(transcriptDigest, "transcriptDigest cannot be null");

        if (directionalAesKey.length != CryptoConstants.AES_KEY_SIZE_BYTES) {
            throw new IllegalArgumentException("directionalAesKey must be 32 bytes (got " + directionalAesKey.length + ")");
        }
        if (transcriptDigest.length != CryptoConstants.DIGEST_LENGTH_BYTES) {
            throw new IllegalArgumentException("transcriptDigest must be 32 bytes (got " + transcriptDigest.length + ")");
        }

        try {
            Mac mac = Mac.getInstance(CryptoConstants.HMAC_SHA256_ALGORITHM);
            SecretKeySpec keySpec = new SecretKeySpec(directionalAesKey, CryptoConstants.HMAC_SHA256_ALGORITHM);
            mac.init(keySpec);
            mac.update(domainLabel.getBytes(StandardCharsets.US_ASCII));
            mac.update(transcriptDigest);
            return mac.doFinal();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("HmacSHA256 không khả dụng trong JRE", e);
        } catch (InvalidKeyException e) {
            throw new IllegalArgumentException("Khóa HMAC không hợp lệ", e);
        }
    }

    /**
     * Verifies the candidate verifyData using constant-time comparison.
     *
     * @param directionalAesKey 32-byte AES key
     * @param domainLabel domain label
     * @param transcriptDigest 32-byte transcript digest
     * @param candidateVerifyData candidate verifyData to verify
     * @throws CryptoException if verifyData does not match or is null
     */
    public static void verify(byte[] directionalAesKey, String domainLabel, byte[] transcriptDigest, byte[] candidateVerifyData)
            throws CryptoException {
        if (candidateVerifyData == null || candidateVerifyData.length != CryptoConstants.DIGEST_LENGTH_BYTES) {
            throw new CryptoException("Dữ liệu verifyData không hợp lệ: " +
                    (candidateVerifyData == null ? "null" : candidateVerifyData.length + " bytes (yêu cầu đúng 32 bytes)."));
        }

        byte[] expected = compute(directionalAesKey, domainLabel, transcriptDigest);
        if (!MessageDigest.isEqual(expected, candidateVerifyData)) {
            throw new CryptoException("Xác minh handshake thất bại: verifyData (" + domainLabel +
                    ") không khớp. Kết nối bị ngắt ngay lập tức để phòng ngừa tấn công thay đổi thông điệp.");
        }
    }
}
