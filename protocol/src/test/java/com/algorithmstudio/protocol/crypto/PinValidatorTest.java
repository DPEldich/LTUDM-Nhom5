package com.algorithmstudio.protocol.crypto;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.util.HexFormat;

import static org.junit.jupiter.api.Assertions.*;

class PinValidatorTest {

    private static final String VALID_PIN = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";

    @Test
    @DisplayName("PinValidator accepts valid 64-hex pins and normalizes to lowercase")
    void testValidPin() throws CryptoException {
        String result = PinValidator.validatePinFormat(VALID_PIN);
        assertEquals(VALID_PIN, result);

        String upper = VALID_PIN.toUpperCase();
        String resultUpper = PinValidator.validatePinFormat(upper);
        assertEquals(VALID_PIN, resultUpper);
    }

    @Test
    @DisplayName("PinValidator rejects missing, null, or empty pins")
    void testMissingPin() {
        CryptoException ex1 = assertThrows(CryptoException.class, () -> PinValidator.validatePinFormat(null));
        assertTrue(ex1.getMessage().contains("bị thiếu hoặc rỗng"));

        CryptoException ex2 = assertThrows(CryptoException.class, () -> PinValidator.validatePinFormat(""));
        assertTrue(ex2.getMessage().contains("bị thiếu hoặc rỗng"));

        CryptoException ex3 = assertThrows(CryptoException.class, () -> PinValidator.validatePinFormat("   "));
        assertTrue(ex3.getMessage().contains("bị thiếu hoặc rỗng"));
    }

    @Test
    @DisplayName("PinValidator rejects placeholder pins fail-fast")
    void testPlaceholderPin() {
        String placeholder1 = "REPLACE_WITH_SERVER_PUBLIC_KEY_SHA256_HEX_PIN_64_CHARS";
        CryptoException ex1 = assertThrows(CryptoException.class, () -> PinValidator.validatePinFormat(placeholder1));
        assertTrue(ex1.getMessage().contains("placeholder"));

        String placeholder2 = "replace_with_actual_pin_hex_value_0123456789abcdef0123456789abcdef";
        CryptoException ex2 = assertThrows(CryptoException.class, () -> PinValidator.validatePinFormat(placeholder2));
        assertTrue(ex2.getMessage().contains("placeholder"));

        String placeholder3 = "todo_generate_new_pin_value_here_0123456789abcdef0123456789abcdef";
        CryptoException ex3 = assertThrows(CryptoException.class, () -> PinValidator.validatePinFormat(placeholder3));
        assertTrue(ex3.getMessage().contains("placeholder"));
    }

    @Test
    @DisplayName("PinValidator rejects invalid length or non-hex characters")
    void testInvalidHexOrLength() {
        // 63 characters (too short)
        assertThrows(CryptoException.class, () -> PinValidator.validatePinFormat(VALID_PIN.substring(1)));

        // 65 characters (too long)
        assertThrows(CryptoException.class, () -> PinValidator.validatePinFormat(VALID_PIN + "0"));

        // 64 characters with invalid hex character 'g'
        String invalidHex = VALID_PIN.substring(0, 63) + "g";
        assertThrows(CryptoException.class, () -> PinValidator.validatePinFormat(invalidHex));
    }

    @Test
    @DisplayName("Pin computation from PublicKey matches raw DER bytes SHA-256")
    void testComputePinFromKey() throws Exception {
        KeyPairGenerator kpg = KeyPairGenerator.getInstance("RSA");
        kpg.initialize(CryptoConstants.RSA_KEY_SIZE_BITS);
        KeyPair kp = kpg.generateKeyPair();

        String pinFromKey = PinValidator.computePin(kp.getPublic());
        String pinFromDer = PinValidator.computePin(kp.getPublic().getEncoded());

        assertNotNull(pinFromKey);
        assertEquals(64, pinFromKey.length());
        assertEquals(pinFromKey, pinFromDer);

        // Constant-time verifyPin succeeds
        assertDoesNotThrow(() -> PinValidator.verifyPin(kp.getPublic().getEncoded(), pinFromKey));

        // Wrong pin throws CryptoException
        assertThrows(CryptoException.class, () -> PinValidator.verifyPin(kp.getPublic().getEncoded(), VALID_PIN));
    }
}
