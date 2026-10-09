package com.algorithmstudio.server.auth;

import com.algorithmstudio.server.compute.ServerBusyException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Base64;
import java.util.concurrent.Semaphore;

import static org.junit.jupiter.api.Assertions.*;

public class PasswordHashServiceTest {

    private final PasswordHashService service = new PasswordHashService();

    @Test
    @DisplayName("Same password for different users produces different salt and different hash")
    void testDifferentUsersSamePasswordDifferentSaltAndHash() {
        String password = "CorrectHorseBatteryStaple123!";

        PasswordHashResult r1 = service.hashNewPassword(password);
        PasswordHashResult r2 = service.hashNewPassword(password);

        assertEquals("PBKDF2WithHmacSHA256", r1.algorithm());
        assertEquals("PBKDF2WithHmacSHA256", r2.algorithm());
        assertEquals(600_000, r1.iterations());
        assertEquals(600_000, r2.iterations());

        assertNotEquals(r1.salt(), r2.salt(), "Salts must be randomly generated and distinct");
        assertNotEquals(r1.hash(), r2.hash(), "Hashes for distinct salts must be distinct");

        byte[] salt1 = Base64.getDecoder().decode(r1.salt());
        byte[] salt2 = Base64.getDecoder().decode(r2.salt());
        assertEquals(16, salt1.length, "Salt must be at least 16 bytes");
        assertEquals(16, salt2.length, "Salt must be at least 16 bytes");

        byte[] hash1 = Base64.getDecoder().decode(r1.hash());
        byte[] hash2 = Base64.getDecoder().decode(r2.hash());
        assertEquals(32, hash1.length, "Derived key must be 32 bytes (256 bits)");
        assertEquals(32, hash2.length, "Derived key must be 32 bytes (256 bits)");
    }

    @Test
    @DisplayName("Verify password succeeds for correct password and fails for wrong password")
    void testVerifyPasswordSuccessAndFailure() {
        String password = "MySuperSecretPassword#2026";
        PasswordHashResult result = service.hashNewPassword(password);

        assertTrue(service.verifyPassword(password, result.salt(), result.hash(), result.iterations(), result.algorithm()),
                "Verification must succeed for correct password");

        assertFalse(service.verifyPassword("WrongPassword123!", result.salt(), result.hash(), result.iterations(), result.algorithm()),
                "Verification must fail for wrong password");
        assertFalse(service.verifyPassword(password + "extra", result.salt(), result.hash(), result.iterations(), result.algorithm()),
                "Verification must fail when password has trailing characters");
        assertFalse(service.verifyPassword("", result.salt(), result.hash(), result.iterations(), result.algorithm()),
                "Verification must fail for empty password");
    }

    @Test
    @DisplayName("Corrupted or unexpected DB hash metadata is safely rejected without unbounded execution")
    void testVerifyPasswordRejectsCorruptedMetadata() {
        PasswordHashResult valid = service.hashNewPassword("ValidPass123");

        // Wrong algorithm
        assertFalse(service.verifyPassword("ValidPass123", valid.salt(), valid.hash(), valid.iterations(), "MD5"));
        assertFalse(service.verifyPassword("ValidPass123", valid.salt(), valid.hash(), valid.iterations(), "BCrypt"));

        // Wrong iterations (tampered or unexpected)
        assertFalse(service.verifyPassword("ValidPass123", valid.salt(), valid.hash(), 1000, valid.algorithm()));
        assertFalse(service.verifyPassword("ValidPass123", valid.salt(), valid.hash(), 1_000_000, valid.algorithm()));

        // Corrupted Base64 salt or hash
        assertFalse(service.verifyPassword("ValidPass123", "!!!not_base64!!!", valid.hash(), valid.iterations(), valid.algorithm()));
        assertFalse(service.verifyPassword("ValidPass123", valid.salt(), "!!!not_base64!!!", valid.iterations(), valid.algorithm()));

        // Truncated salt (< 16 bytes)
        String shortSalt = Base64.getEncoder().encodeToString(new byte[8]);
        assertFalse(service.verifyPassword("ValidPass123", shortSalt, valid.hash(), valid.iterations(), valid.algorithm()));

        // Truncated hash (!= 32 bytes)
        String shortHash = Base64.getEncoder().encodeToString(new byte[16]);
        assertFalse(service.verifyPassword("ValidPass123", valid.salt(), shortHash, valid.iterations(), valid.algorithm()));

        // Null parameters
        assertFalse(service.verifyPassword(null, valid.salt(), valid.hash(), valid.iterations(), valid.algorithm()));
        assertFalse(service.verifyPassword("ValidPass123", null, valid.hash(), valid.iterations(), valid.algorithm()));
        assertFalse(service.verifyPassword("ValidPass123", valid.salt(), null, valid.iterations(), valid.algorithm()));
        assertFalse(service.verifyPassword("ValidPass123", valid.salt(), valid.hash(), valid.iterations(), null));
    }

    @Test
    @DisplayName("Dummy hashing succeeds with fixed iterations for nonexistent user timing equalization")
    void testDummyHashExecutesSuccessfully() {
        assertDoesNotThrow(() -> service.computeDummyHash("SomeUnknownUserPass123"));
        assertDoesNotThrow(() -> service.computeDummyHash(null));
    }

    @Test
    @DisplayName("Hashing concurrency is strictly bounded by 2 non-blocking semaphore permits")
    void testBoundedConcurrencySemaphore() {
        Semaphore sem = service.getHashingSemaphoreForTest();
        assertEquals(2, sem.availablePermits());

        // Acquire both permits manually
        assertTrue(sem.tryAcquire());
        assertTrue(sem.tryAcquire());
        assertEquals(0, sem.availablePermits());

        // 3rd attempt must immediately throw ServerBusyException without blocking or unbounded queuing
        assertThrows(ServerBusyException.class, () -> service.hashNewPassword("TestPassword"));
        assertThrows(ServerBusyException.class, () -> service.computeDummyHash("TestPassword"));

        // Release permits
        sem.release(2);
        assertEquals(2, sem.availablePermits());

        // Can hash again
        assertDoesNotThrow(() -> service.hashNewPassword("TestPassword"));
    }

    @Test
    @DisplayName("PasswordHashResult toString masks salt and hash")
    void testToStringSecurityMasking() {
        PasswordHashResult res = new PasswordHashResult("PBKDF2WithHmacSHA256", 600000, "SecretSaltBase64", "SecretHashBase64");
        String s = res.toString();
        assertFalse(s.contains("SecretSaltBase64"), "Salt must not appear in toString");
        assertFalse(s.contains("SecretHashBase64"), "Hash must not appear in toString");
        assertTrue(s.contains("[PROTECTED]"));
    }

    @Test
    @DisplayName("Measure host hashing latency with 600,000 iterations")
    void testMeasureHostLatency() {
        long latencyMs = service.measureHostLatencyMs();
        System.out.println("Host PBKDF2WithHmacSHA256 (600,000 iterations) latency: " + latencyMs + " ms");
        assertTrue(latencyMs > 0, "Latency must be positive");
    }
}
