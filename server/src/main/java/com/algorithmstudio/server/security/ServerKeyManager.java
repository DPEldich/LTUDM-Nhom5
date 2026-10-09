package com.algorithmstudio.server.security;

import com.algorithmstudio.protocol.crypto.CryptoConstants;
import com.algorithmstudio.protocol.crypto.PinValidator;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.Key;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.cert.Certificate;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.util.Objects;

/**
 * Loads, validates, and manages server RSA-3072 PKCS12 keystores.
 * Validates key algorithm, bit length (3072 bits), and exposes the SHA-256 public key pin.
 */
public final class ServerKeyManager {

    private final String alias;
    private final PrivateKey privateKey;
    private final PublicKey publicKey;
    private final byte[] publicKeyDer;
    private final String publicKeyPin;

    public ServerKeyManager(String alias, PrivateKey privateKey, PublicKey publicKey) {
        this.alias = Objects.requireNonNull(alias, "alias cannot be null");
        this.privateKey = Objects.requireNonNull(privateKey, "privateKey cannot be null");
        this.publicKey = Objects.requireNonNull(publicKey, "publicKey cannot be null");

        validateRsaKey(privateKey, publicKey);

        this.publicKeyDer = publicKey.getEncoded();
        this.publicKeyPin = PinValidator.computePin(publicKey);
    }

    /**
     * Loads and validates a PKCS12 keystore from disk.
     *
     * @param keystorePath path to .p12 file
     * @param keystorePassword keystore password
     * @param alias key alias (e.g. algovisual_server)
     * @param keyPassword key password
     * @return validated ServerKeyManager instance
     * @throws GeneralSecurityException if keystore is corrupt, alias missing, or key invalid
     * @throws IOException on file reading failure
     */
    public static ServerKeyManager loadFromKeystore(Path keystorePath,
                                                    char[] keystorePassword,
                                                    String alias,
                                                    char[] keyPassword) throws GeneralSecurityException, IOException {
        Objects.requireNonNull(keystorePath, "keystorePath cannot be null");
        Objects.requireNonNull(alias, "alias cannot be null");

        if (!Files.exists(keystorePath)) {
            throw new IOException("Không tìm thấy file keystore tại đường dẫn: " + keystorePath.toAbsolutePath());
        }

        KeyStore ks = KeyStore.getInstance("PKCS12");
        try (InputStream in = Files.newInputStream(keystorePath)) {
            ks.load(in, keystorePassword);
        }

        if (!ks.containsAlias(alias)) {
            throw new GeneralSecurityException("Keystore không chứa alias yêu cầu: '" + alias + "'.");
        }

        Key key = ks.getKey(alias, keyPassword);
        if (key == null) {
            throw new GeneralSecurityException("Không thể trích xuất khóa với alias '" + alias + "' (sai mật khẩu hoặc khóa rỗng).");
        }
        if (!(key instanceof PrivateKey privKey)) {
            throw new GeneralSecurityException("Khóa với alias '" + alias + "' không phải là PrivateKey.");
        }

        Certificate cert = ks.getCertificate(alias);
        if (cert == null) {
            throw new GeneralSecurityException("Không tìm thấy chứng chỉ cho alias '" + alias + "'.");
        }

        PublicKey pubKey = cert.getPublicKey();
        return new ServerKeyManager(alias, privKey, pubKey);
    }

    private static void validateRsaKey(PrivateKey privKey, PublicKey pubKey) {
        if (!(privKey instanceof RSAPrivateKey rsaPrivKey)) {
            throw new IllegalArgumentException("PrivateKey không phải là RSA (nhận được: " + privKey.getAlgorithm() + ").");
        }
        if (!(pubKey instanceof RSAPublicKey rsaPubKey)) {
            throw new IllegalArgumentException("PublicKey không phải là RSA (nhận được: " + pubKey.getAlgorithm() + ").");
        }

        int privBits = rsaPrivKey.getModulus().bitLength();
        int pubBits = rsaPubKey.getModulus().bitLength();

        if (privBits != CryptoConstants.RSA_KEY_SIZE_BITS) {
            throw new IllegalArgumentException("Kích thước modulus của PrivateKey không hợp lệ: " + privBits +
                    " bits (yêu cầu đúng " + CryptoConstants.RSA_KEY_SIZE_BITS + " bits).");
        }
        if (pubBits != CryptoConstants.RSA_KEY_SIZE_BITS) {
            throw new IllegalArgumentException("Kích thước modulus của PublicKey không hợp lệ: " + pubBits +
                    " bits (yêu cầu đúng " + CryptoConstants.RSA_KEY_SIZE_BITS + " bits).");
        }
        if (!rsaPrivKey.getModulus().equals(rsaPubKey.getModulus())) {
            throw new IllegalArgumentException("Modulus của PrivateKey và PublicKey không khớp nhau (cặp khóa không tương thích).");
        }
    }

    public String getAlias() {
        return alias;
    }

    public PrivateKey getPrivateKey() {
        return privateKey;
    }

    public PublicKey getPublicKey() {
        return publicKey;
    }

    public byte[] getPublicKeyDer() {
        return publicKeyDer.clone();
    }

    public String getPublicKeyPin() {
        return publicKeyPin;
    }

    @Override
    public String toString() {
        // SECURITY: Exclude private key bytes from toString!
        return "ServerKeyManager[alias=" + alias + ", pin=" + publicKeyPin + ", keySize=" + CryptoConstants.RSA_KEY_SIZE_BITS + "]";
    }
}
