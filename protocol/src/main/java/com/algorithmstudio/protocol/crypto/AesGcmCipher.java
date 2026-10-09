package com.algorithmstudio.protocol.crypto;

import javax.crypto.AEADBadTagException;
import javax.crypto.Cipher;
import javax.crypto.NoSuchPaddingException;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.security.InvalidAlgorithmParameterException;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.util.Objects;

/**
 * AES-256 GCM authenticated cipher (PROTOCOL_V1 §4.3 & §4.4).
 * Enforces 128-bit authentication tag, 96-bit (12-byte) nonce, and 29-byte AAD update.
 */
public final class AesGcmCipher {

    private AesGcmCipher() {}

    /**
     * Encrypts plaintext using AES-256 GCM with AAD.
     *
     * @param key 32-byte AES key (or SecretKey)
     * @param nonce 12-byte GCM nonce (noncePrefix || sequence)
     * @param aad 29-byte AAD header
     * @param plaintext plaintext bytes
     * @return ciphertext concatenated with 16-byte authentication tag
     * @throws CryptoException on encryption failure
     */
    public static byte[] encrypt(SecretKey key, byte[] nonce, byte[] aad, byte[] plaintext) throws CryptoException {
        Objects.requireNonNull(key, "SecretKey cannot be null");
        Objects.requireNonNull(nonce, "nonce cannot be null");
        Objects.requireNonNull(aad, "aad cannot be null");
        Objects.requireNonNull(plaintext, "plaintext cannot be null");

        if (nonce.length != CryptoConstants.AES_GCM_NONCE_LENGTH_BYTES) {
            throw new IllegalArgumentException("nonce must be 12 bytes");
        }
        if (aad.length != CryptoConstants.AAD_HEADER_LENGTH_BYTES) {
            throw new IllegalArgumentException("aad must be 29 bytes");
        }

        try {
            Cipher cipher = Cipher.getInstance(CryptoConstants.AES_GCM_TRANSFORMATION);
            GCMParameterSpec spec = new GCMParameterSpec(CryptoConstants.AES_GCM_TAG_LENGTH_BITS, nonce);
            cipher.init(Cipher.ENCRYPT_MODE, key, spec);
            cipher.updateAAD(aad);
            return cipher.doFinal(plaintext);
        } catch (NoSuchAlgorithmException | NoSuchPaddingException | InvalidKeyException |
                 InvalidAlgorithmParameterException | javax.crypto.IllegalBlockSizeException |
                 javax.crypto.BadPaddingException e) {
            throw new CryptoException("Mã hóa AES-256 GCM thất bại", e);
        }
    }

    public static byte[] encrypt(byte[] keyBytes, byte[] nonce, byte[] aad, byte[] plaintext) throws CryptoException {
        Objects.requireNonNull(keyBytes, "keyBytes cannot be null");
        if (keyBytes.length != CryptoConstants.AES_KEY_SIZE_BYTES) {
            throw new IllegalArgumentException("keyBytes must be 32 bytes");
        }
        return encrypt(new SecretKeySpec(keyBytes, CryptoConstants.AES_ALGORITHM), nonce, aad, plaintext);
    }

    /**
     * Decrypts ciphertext and verifies GCM authentication tag with AAD.
     *
     * @param key 32-byte AES key
     * @param nonce 12-byte GCM nonce
     * @param aad 29-byte AAD header
     * @param ciphertextWithTag ciphertext concatenated with 16-byte tag
     * @return decrypted plaintext
     * @throws CryptoException on bad tag, tampering, corruption, or decryption failure
     */
    public static byte[] decrypt(SecretKey key, byte[] nonce, byte[] aad, byte[] ciphertextWithTag) throws CryptoException {
        Objects.requireNonNull(key, "SecretKey cannot be null");
        Objects.requireNonNull(nonce, "nonce cannot be null");
        Objects.requireNonNull(aad, "aad cannot be null");
        Objects.requireNonNull(ciphertextWithTag, "ciphertextWithTag cannot be null");

        if (nonce.length != CryptoConstants.AES_GCM_NONCE_LENGTH_BYTES) {
            throw new IllegalArgumentException("nonce must be 12 bytes");
        }
        if (aad.length != CryptoConstants.AAD_HEADER_LENGTH_BYTES) {
            throw new IllegalArgumentException("aad must be 29 bytes");
        }
        if (ciphertextWithTag.length < CryptoConstants.AES_GCM_TAG_LENGTH_BYTES) {
            throw new CryptoException("Dữ liệu mã hóa quá ngắn: " + ciphertextWithTag.length + " bytes (tối thiểu 16 bytes tag).");
        }

        try {
            Cipher cipher = Cipher.getInstance(CryptoConstants.AES_GCM_TRANSFORMATION);
            GCMParameterSpec spec = new GCMParameterSpec(CryptoConstants.AES_GCM_TAG_LENGTH_BITS, nonce);
            cipher.init(Cipher.DECRYPT_MODE, key, spec);
            cipher.updateAAD(aad);
            return cipher.doFinal(ciphertextWithTag);
        } catch (AEADBadTagException e) {
            // CRITICAL SECURITY INVARIANT: NEVER deliver plaintext on tag failure!
            throw new CryptoException("Xác thực AES-GCM tag thất bại: Dữ liệu đã bị thay đổi, giả mạo hoặc khóa/nonce/AAD sai.", e);
        } catch (NoSuchAlgorithmException | NoSuchPaddingException | InvalidKeyException |
                 InvalidAlgorithmParameterException | javax.crypto.IllegalBlockSizeException |
                 javax.crypto.BadPaddingException e) {
            throw new CryptoException("Giải mã AES-256 GCM thất bại", e);
        }
    }

    public static byte[] decrypt(byte[] keyBytes, byte[] nonce, byte[] aad, byte[] ciphertextWithTag) throws CryptoException {
        Objects.requireNonNull(keyBytes, "keyBytes cannot be null");
        if (keyBytes.length != CryptoConstants.AES_KEY_SIZE_BYTES) {
            throw new IllegalArgumentException("keyBytes must be 32 bytes");
        }
        return decrypt(new SecretKeySpec(keyBytes, CryptoConstants.AES_ALGORITHM), nonce, aad, ciphertextWithTag);
    }
}
