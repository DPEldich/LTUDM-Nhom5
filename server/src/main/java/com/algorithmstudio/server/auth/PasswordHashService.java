package com.algorithmstudio.server.auth;

import com.algorithmstudio.server.compute.ServerBusyException;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.security.spec.InvalidKeySpecException;
import java.util.Arrays;
import java.util.Base64;
import java.util.Objects;
import java.util.concurrent.Semaphore;

/**
 * Production PBKDF2WithHmacSHA256 password hashing and constant-time verification service (PROTOCOL_V1 §5.2, §6).
 *
 * Invariants:
 * 1. Exactly 600,000 iterations per OWASP Password Storage recommendation. Never reduced in production or tests.
 * 2. Cryptographic salt exactly 16 bytes generated via SecureRandom; derived hash is 32 bytes (256 bits).
 * 3. Constant-time equality comparison via MessageDigest.isEqual.
 * 4. Memory hygiene: temporary char[] arrays, PBEKeySpec, and derived/computed byte arrays cleared in finally blocks.
 * 5. Bounded hashing concurrency: non-blocking Semaphore with 2 permits rejects overcapacity with ServerBusyException.
 * 6. Dummy hashing with constant 600,000 iterations for nonexistent users normalizes timing against user enumeration.
 * 7. Bounded string length check before Base64 decoding; unexpected or corrupted DB metadata rejected safely.
 * 8. Zero password/salt/hash exposure in toString() or logs.
 */
public final class PasswordHashService {

    public static final String ALGORITHM = "PBKDF2WithHmacSHA256";
    public static final int ITERATIONS = 600_000;
    public static final int SALT_BYTES = 16;
    public static final int DERIVED_KEY_BYTES = 32;
    public static final int DERIVED_KEY_BITS = DERIVED_KEY_BYTES * 8; // 256 bits
    public static final int MAX_CONCURRENT_HASHES = 2;

    private final SecureRandom secureRandom;
    private final Semaphore hashingSemaphore;
    private final byte[] dummySalt;

    public PasswordHashService() {
        this(new SecureRandom(), new Semaphore(MAX_CONCURRENT_HASHES, true));
    }

    // Package-private constructor for deterministic testing
    PasswordHashService(SecureRandom secureRandom, Semaphore hashingSemaphore) {
        this.secureRandom = Objects.requireNonNull(secureRandom, "secureRandom cannot be null");
        this.hashingSemaphore = Objects.requireNonNull(hashingSemaphore, "hashingSemaphore cannot be null");

        // Pre-generate a 16-byte fixed dummy salt for non-existent username timing equalization
        this.dummySalt = new byte[SALT_BYTES];
        this.secureRandom.nextBytes(this.dummySalt);
    }

    /**
     * Hashes a new password using PBKDF2WithHmacSHA256 with 600,000 iterations and a fresh random salt.
     *
     * @param password raw password string
     * @return PasswordHashResult containing algorithm, iterations, Base64 salt, Base64 hash
     * @throws ServerBusyException if hashing concurrency exceeds 2 permits
     */
    public PasswordHashResult hashNewPassword(String password) {
        Objects.requireNonNull(password, "password cannot be null");
        byte[] salt = new byte[SALT_BYTES];
        byte[] derivedHash = null;
        try {
            secureRandom.nextBytes(salt);
            derivedHash = deriveKey(password, salt, ITERATIONS);

            String saltB64 = Base64.getEncoder().encodeToString(salt);
            String hashB64 = Base64.getEncoder().encodeToString(derivedHash);

            return new PasswordHashResult(ALGORITHM, ITERATIONS, saltB64, hashB64);
        } finally {
            if (derivedHash != null) {
                Arrays.fill(derivedHash, (byte) 0);
            }
            Arrays.fill(salt, (byte) 0);
        }
    }

    /**
     * Verifies a raw password against stored user credentials in constant time.
     *
     * @param password raw password to verify
     * @param storedSaltB64 Base64 encoded salt from DB
     * @param storedHashB64 Base64 encoded hash from DB
     * @param storedIterations iteration count from DB (must match 600,000)
     * @param storedAlgo algorithm from DB (must match PBKDF2WithHmacSHA256)
     * @return true if password matches; false otherwise
     * @throws ServerBusyException if hashing concurrency exceeds 2 permits
     */
    public boolean verifyPassword(String password, String storedSaltB64, String storedHashB64,
                                  int storedIterations, String storedAlgo) {
        if (password == null || storedSaltB64 == null || storedHashB64 == null || storedAlgo == null) {
            return false;
        }

        // Validate stored Base64 salt/hash bounded length BEFORE decoding
        if (storedSaltB64.length() < 20 || storedSaltB64.length() > 64) {
            return false;
        }
        if (storedHashB64.length() < 40 || storedHashB64.length() > 64) {
            return false;
        }

        // Safe rejection of corrupted/unexpected DB metadata: reject without running arbitrary iterations
        if (!ALGORITHM.equalsIgnoreCase(storedAlgo.trim()) || storedIterations != ITERATIONS) {
            return false;
        }

        byte[] salt = null;
        byte[] expectedHash = null;
        byte[] computedHash = null;
        try {
            try {
                salt = Base64.getDecoder().decode(storedSaltB64);
                expectedHash = Base64.getDecoder().decode(storedHashB64);
            } catch (IllegalArgumentException e) {
                // Corrupted Base64: reject safely
                return false;
            }

            // Require exact production-generated salt 16 bytes and hash 32 bytes
            if (salt.length != SALT_BYTES || expectedHash.length != DERIVED_KEY_BYTES) {
                return false;
            }

            computedHash = deriveKey(password, salt, ITERATIONS);
            return MessageDigest.isEqual(expectedHash, computedHash);
        } finally {
            if (salt != null) {
                Arrays.fill(salt, (byte) 0);
            }
            if (expectedHash != null) {
                Arrays.fill(expectedHash, (byte) 0);
            }
            if (computedHash != null) {
                Arrays.fill(computedHash, (byte) 0);
            }
        }
    }

    /**
     * Executes a dummy PBKDF2 calculation with constant 600,000 iterations and dummy salt.
     * Used when an unknown username is supplied to equalize timing against timing attacks.
     *
     * @param password password candidate
     * @throws ServerBusyException if hashing concurrency exceeds 2 permits
     */
    public void computeDummyHash(String password) {
        byte[] dummyResult = null;
        try {
            dummyResult = deriveKey(password != null ? password : "", dummySalt, ITERATIONS);
        } finally {
            if (dummyResult != null) {
                Arrays.fill(dummyResult, (byte) 0);
            }
        }
    }

    /**
     * Derives key using PBKDF2WithHmacSHA256 under non-blocking semaphore bound with memory clearing.
     */
    private byte[] deriveKey(String password, byte[] salt, int iterations) {
        if (!hashingSemaphore.tryAcquire()) {
            throw new ServerBusyException("Máy chủ đang bận xử lý băm mật khẩu (tối đa " +
                    MAX_CONCURRENT_HASHES + " tác vụ băm đồng thời). Vui lòng thử lại sau.");
        }

        char[] passwordChars = password.toCharArray();
        PBEKeySpec spec = null;
        try {
            spec = new PBEKeySpec(passwordChars, salt, iterations, DERIVED_KEY_BITS);
            SecretKeyFactory skf = SecretKeyFactory.getInstance(ALGORITHM);
            return skf.generateSecret(spec).getEncoded();
        } catch (NoSuchAlgorithmException | InvalidKeySpecException e) {
            throw new IllegalStateException("Thuật toán băm PBKDF2 không khả dụng trên môi trường Java hiện tại: " + e.getMessage(), e);
        } finally {
            if (spec != null) {
                spec.clearPassword();
            }
            Arrays.fill(passwordChars, '\0');
            hashingSemaphore.release();
        }
    }

    /**
     * Benchmark utility to measure PBKDF2 host latency in milliseconds.
     */
    public long measureHostLatencyMs() {
        long start = System.nanoTime();
        byte[] probeResult = null;
        try {
            probeResult = deriveKey("benchmark_probe_password_600k", dummySalt, ITERATIONS);
        } finally {
            if (probeResult != null) {
                Arrays.fill(probeResult, (byte) 0);
            }
        }
        return (System.nanoTime() - start) / 1_000_000L;
    }

    Semaphore getHashingSemaphoreForTest() {
        return hashingSemaphore;
    }

    @Override
    public String toString() {
        return "PasswordHashService[algorithm=" + ALGORITHM + ", iterations=" + ITERATIONS +
                ", maxConcurrency=" + MAX_CONCURRENT_HASHES + "]";
    }
}
