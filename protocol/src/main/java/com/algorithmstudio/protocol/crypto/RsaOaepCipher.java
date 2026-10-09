package com.algorithmstudio.protocol.crypto;

import javax.crypto.BadPaddingException;
import javax.crypto.Cipher;
import javax.crypto.IllegalBlockSizeException;
import javax.crypto.NoSuchPaddingException;
import java.security.spec.MGF1ParameterSpec;
import javax.crypto.spec.OAEPParameterSpec;
import javax.crypto.spec.PSource;
import java.security.InvalidAlgorithmParameterException;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.interfaces.RSAKey;
import java.util.Objects;

/**
 * RSA-3072 OAEP SHA-256 cipher implementing PROTOCOL_V1 §4.3 specifications.
 * Explicitly configures OAEPParameterSpec with SHA-256, MGF1(SHA-256), and PSpecified.DEFAULT.
 */
public final class RsaOaepCipher {

    private static final OAEPParameterSpec OAEP_SPEC = new OAEPParameterSpec(
            CryptoConstants.OAEP_HASH_ALGORITHM,
            CryptoConstants.OAEP_MGF_ALGORITHM,
            MGF1ParameterSpec.SHA256,
            PSource.PSpecified.DEFAULT
    );

    private RsaOaepCipher() {}

    /**
     * Encrypts the 138-byte client key exchange material using the server's RSA-3072 public key.
     *
     * @param publicKey server's RSA-3072 public key
     * @param plaintext 138-byte client material
     * @return exactly 384-byte ciphertext K
     * @throws CryptoException on encryption failure or invalid key size
     */
    public static byte[] encrypt(PublicKey publicKey, byte[] plaintext) throws CryptoException {
        Objects.requireNonNull(publicKey, "PublicKey cannot be null");
        Objects.requireNonNull(plaintext, "Plaintext cannot be null");

        if (publicKey instanceof RSAKey rsaKey) {
            int bitLength = rsaKey.getModulus().bitLength();
            if (bitLength != CryptoConstants.RSA_KEY_SIZE_BITS) {
                throw new CryptoException("Kích thước khóa RSA máy chủ không hợp lệ: " + bitLength +
                        " bits (yêu cầu đúng 3072 bits).");
            }
        }

        if (plaintext.length != CryptoConstants.CLIENT_MATERIAL_LENGTH_BYTES) {
            throw new CryptoException("Kích thước dữ liệu bắt tay RSA không hợp lệ: " + plaintext.length +
                    " bytes (yêu cầu đúng 138 bytes).");
        }

        try {
            Cipher cipher = Cipher.getInstance(CryptoConstants.RSA_CIPHER_TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, publicKey, OAEP_SPEC);
            byte[] ciphertext = cipher.doFinal(plaintext);

            if (ciphertext.length != CryptoConstants.RSA_MODULUS_BYTES) {
                throw new CryptoException("Kích thước ciphertext RSA không khớp: " + ciphertext.length +
                        " bytes (yêu cầu đúng 384 bytes).");
            }
            return ciphertext;
        } catch (NoSuchAlgorithmException | NoSuchPaddingException | InvalidKeyException |
                 InvalidAlgorithmParameterException | IllegalBlockSizeException | BadPaddingException e) {
            throw new CryptoException("Mã hóa RSA OAEP thất bại", e);
        }
    }

    /**
     * Decrypts the 384-byte ciphertext K using the server's RSA-3072 private key.
     *
     * @param privateKey server's RSA-3072 private key
     * @param ciphertext 384-byte ciphertext K
     * @return exactly 138-byte decrypted client material
     * @throws CryptoException on decryption failure, bad padding, or size mismatch
     */
    public static byte[] decrypt(PrivateKey privateKey, byte[] ciphertext) throws CryptoException {
        Objects.requireNonNull(privateKey, "PrivateKey cannot be null");
        Objects.requireNonNull(ciphertext, "Ciphertext cannot be null");

        if (ciphertext.length != CryptoConstants.RSA_MODULUS_BYTES) {
            throw new CryptoException("Kích thước ciphertext K không đúng: " + ciphertext.length +
                    " bytes (yêu cầu đúng 384 bytes).");
        }

        try {
            Cipher cipher = Cipher.getInstance(CryptoConstants.RSA_CIPHER_TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, privateKey, OAEP_SPEC);
            byte[] plaintext = cipher.doFinal(ciphertext);

            if (plaintext.length != CryptoConstants.CLIENT_MATERIAL_LENGTH_BYTES) {
                throw new CryptoException("Kích thước dữ liệu giải mã không đúng: " + plaintext.length +
                        " bytes (yêu cầu đúng 138 bytes).");
            }
            return plaintext;
        } catch (BadPaddingException e) {
            throw new CryptoException("Giải mã RSA OAEP thất bại: Bad padding hoặc ciphertext đã bị thay đổi (tampered).", e);
        } catch (NoSuchAlgorithmException | NoSuchPaddingException | InvalidKeyException |
                 InvalidAlgorithmParameterException | IllegalBlockSizeException e) {
            throw new CryptoException("Giải mã RSA OAEP thất bại", e);
        }
    }
}
