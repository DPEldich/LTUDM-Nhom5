package com.algorithmstudio.protocol.crypto;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.PublicKey;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Validates and computes cryptographic public key pins (SHA-256 fingerprint of X.509 SubjectPublicKeyInfo DER).
 * Enforces fail-fast validation before network connection is opened (rejects missing, blank, or placeholder values).
 */
public final class PinValidator {

    private static final Pattern HEX_64_PATTERN = Pattern.compile("^[0-9a-fA-F]{64}$");

    private PinValidator() {}

    /**
     * Validates that the configured public key pin has valid syntax and is not a placeholder.
     * MUST be called before establishing any TCP socket connection to the server.
     *
     * @param pinHex the pin string from configuration
     * @return normalized lowercase 64-hex character pin string
     * @throws CryptoException if pin is missing, blank, placeholder, or invalid hex
     */
    public static String validatePinFormat(String pinHex) throws CryptoException {
        if (pinHex == null || pinHex.isBlank()) {
            throw new CryptoException("Cấu hình 'server.public_key_pin' bị thiếu hoặc rỗng. " +
                    "Bắt buộc cấu hình mã băm SHA-256 (64 ký tự hex) của khóa công khai máy chủ trước khi kết nối.");
        }

        String trimmed = pinHex.trim();
        String lower = trimmed.toLowerCase(Locale.ROOT);

        if (lower.contains("replace") || lower.contains("placeholder") || lower.contains("todo")) {
            throw new CryptoException("Cấu hình 'server.public_key_pin' chứa giá trị mẫu (placeholder): '" + trimmed + "'. " +
                    "Vui lòng chạy script sinh khóa trên máy chủ và cập nhật mã PIN thật vào cấu hình.");
        }

        if (!HEX_64_PATTERN.matcher(trimmed).matches()) {
            throw new CryptoException("Cấu hình 'server.public_key_pin' không hợp lệ: độ dài " + trimmed.length() +
                    " ký tự (yêu cầu đúng 64 ký tự hex chuẩn SHA-256).");
        }

        return lower;
    }

    /**
     * Computes the SHA-256 public key pin from an RSA PublicKey (SubjectPublicKeyInfo DER format).
     *
     * @param publicKey the public key
     * @return lowercase 64-character hex string
     */
    public static String computePin(PublicKey publicKey) {
        Objects.requireNonNull(publicKey, "PublicKey không được null.");
        return computePin(publicKey.getEncoded());
    }

    /**
     * Computes the SHA-256 public key pin from raw binary X.509 DER bytes.
     *
     * @param publicKeyDerBytes raw DER bytes
     * @return lowercase 64-character hex string
     */
    public static String computePin(byte[] publicKeyDerBytes) {
        Objects.requireNonNull(publicKeyDerBytes, "publicKeyDerBytes không được null.");
        try {
            MessageDigest md = MessageDigest.getInstance(CryptoConstants.SHA256_ALGORITHM);
            byte[] digest = md.digest(publicKeyDerBytes);
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Hàm băm SHA-256 không khả dụng trong JRE", e);
        }
    }

    /**
     * Verifies that the received server public key DER matches the configured pin.
     * Uses constant-time comparison to prevent timing attacks.
     *
     * @param publicKeyDerBytes received public key DER bytes
     * @param expectedPinHex configured pin string
     * @throws CryptoException if pin does not match or configured pin is invalid
     */
    public static void verifyPin(byte[] publicKeyDerBytes, String expectedPinHex) throws CryptoException {
        String normalizedExpected = validatePinFormat(expectedPinHex);
        String actualPin = computePin(publicKeyDerBytes);

        byte[] expectedBytes = normalizedExpected.getBytes(StandardCharsets.US_ASCII);
        byte[] actualBytes = actualPin.getBytes(StandardCharsets.US_ASCII);

        if (!MessageDigest.isEqual(expectedBytes, actualBytes)) {
            throw new CryptoException("Mã PIN khóa công khai của máy chủ không khớp với cấu hình tin cậy (Public key pin mismatch). " +
                    "Kết nối bị hủy ngay lập tức để phòng chống tấn công mạo danh (Man-In-The-Middle).");
        }
    }
}
