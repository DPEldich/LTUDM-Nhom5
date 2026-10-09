package com.algorithmstudio.server.persistence.digest;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

public class CanonicalPayloadDigestTest {

    @Test
    @DisplayName("Recursive Unicode code point key sort")
    void testRecursiveKeySorting() throws Exception {
        String json1 = "{\"z\": 1, \"b\": 2, \"a\": {\"nestedZ\": 10, \"nestedA\": 20}}";
        String json2 = "{\"a\": {\"nestedA\": 20, \"nestedZ\": 10}, \"b\": 2, \"z\": 1}";

        String digest1 = CanonicalPayloadDigest.computeDigest(json1);
        String digest2 = CanonicalPayloadDigest.computeDigest(json2);

        assertEquals(digest1, digest2, "Keys in different order must produce identical canonical digest");
        assertEquals(64, digest1.length(), "SHA-256 digest must be 64 characters");
        assertTrue(digest1.matches("^[0-9a-f]{64}$"), "Digest must be lowercase hexadecimal");
    }

    @Test
    @DisplayName("Unicode code point comparison order (including accented characters)")
    void testUnicodeCodePointKeySorting() {
        // 'Đ' (U+0110) vs 'A' (U+0041) vs 'Z' (U+005A)
        assertTrue(CanonicalPayloadDigest.compareCodePoints("A", "B") < 0);
        assertTrue(CanonicalPayloadDigest.compareCodePoints("Z", "a") < 0); // uppercase before lowercase in ASCII
        assertTrue(CanonicalPayloadDigest.compareCodePoints("a", "b") < 0);
        assertTrue(CanonicalPayloadDigest.compareCodePoints("z", "Đ") < 0); // BMP extended character
    }

    @Test
    @DisplayName("Array element order is strictly preserved")
    void testArrayOrderPreserved() throws Exception {
        String json1 = "{\"list\": [1, 2, 3]}";
        String json2 = "{\"list\": [3, 2, 1]}";

        String digest1 = CanonicalPayloadDigest.computeDigest(json1);
        String digest2 = CanonicalPayloadDigest.computeDigest(json2);

        assertNotEquals(digest1, digest2, "Arrays with different element order must NOT produce identical digest");
    }

    @Test
    @DisplayName("Number normalization without double loss")
    void testNumberNormalization() throws Exception {
        assertEquals("42", CanonicalPayloadDigest.normalizeNumber("42.0"));
        assertEquals("42", CanonicalPayloadDigest.normalizeNumber("42.000"));
        assertEquals("-7", CanonicalPayloadDigest.normalizeNumber("-7.0"));
        assertEquals("0", CanonicalPayloadDigest.normalizeNumber("0.0"));
        assertEquals("0", CanonicalPayloadDigest.normalizeNumber("0.000"));
        assertEquals("3.14", CanonicalPayloadDigest.normalizeNumber("3.1400"));
        assertEquals("0.123", CanonicalPayloadDigest.normalizeNumber("0.123000"));

        String json1 = "{\"val\": 42.0, \"ratio\": 3.140}";
        String json2 = "{\"ratio\": 3.14, \"val\": 42}";

        assertEquals(CanonicalPayloadDigest.computeDigest(json1), CanonicalPayloadDigest.computeDigest(json2));
    }

    @Test
    @DisplayName("Payload size limit strictly enforced <= 2 MiB")
    void testPayloadSizeLimit() {
        char[] huge = new char[2 * 1024 * 1024 + 10];
        Arrays.fill(huge, 'a');
        String hugeString = "{\"data\":\"" + new String(huge) + "\"}";

        assertThrows(IllegalArgumentException.class, () -> {
            CanonicalPayloadDigest.computeDigest(hugeString);
        });
    }

    @Test
    @DisplayName("Repeated large-exponent numbers early reject without massive memory allocation")
    void testRepeatedLargeExponentNumbersEarlyReject() {
        // 300 elements of 1e10000 is ~2.4 KB in raw JSON, but expands to ~3 MB in plain string.
        // Must reject cleanly with IllegalArgumentException.
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < 300; i++) {
            if (i > 0) sb.append(",");
            sb.append("1e10000");
        }
        sb.append("]");

        assertThrows(IllegalArgumentException.class, () -> {
            CanonicalPayloadDigest.computeDigest(sb.toString());
        });
    }

    @Test
    @DisplayName("Exceeding recursion depth 64 throws IllegalArgumentException")
    void testRecursionDepthLimit() {
        com.algorithmstudio.protocol.codec.StrictElement curr = new com.algorithmstudio.protocol.codec.StrictPrimitive(true);
        for (int i = 0; i < 65; i++) {
            com.algorithmstudio.protocol.codec.StrictArray arr = new com.algorithmstudio.protocol.codec.StrictArray();
            arr.add(curr);
            curr = arr;
        }
        com.algorithmstudio.protocol.codec.StrictElement deepElement = curr;

        assertThrows(IllegalArgumentException.class, () -> {
            CanonicalPayloadDigest.computeDigest(deepElement);
        });
    }

    @Test
    @DisplayName("Unpaired UTF-16 surrogates are rejected")
    void testUnpairedSurrogatesRejected() {
        // High surrogate \uD800 without low surrogate
        assertThrows(IllegalArgumentException.class, () -> {
            CanonicalPayloadDigest.computeDigest("{\"bad\":\"\uD800\"}");
        });
        // Low surrogate \uDC00 alone
        assertThrows(IllegalArgumentException.class, () -> {
            CanonicalPayloadDigest.computeDigest("{\"bad\":\"\uDC00\"}");
        });
    }

    @Test
    @DisplayName("Positive scale with large leading zero expansion correctly checks byte budget before expansion")
    void testPositiveScaleLeadingZeroExpansion() {
        // "1e-10000" normalizes to "0." + 9999 zeros + "1", which is exactly 10002 characters
        String normalizedPositive = CanonicalPayloadDigest.normalizeNumber("1e-10000");
        assertEquals(10002, normalizedPositive.length());
        assertTrue(normalizedPositive.startsWith("0.0000"));
        assertTrue(normalizedPositive.endsWith("1"));

        // Negative sign adds 1 char: "-1e-10000" -> 10003 chars
        String normalizedNegative = CanonicalPayloadDigest.normalizeNumber("-1e-10000");
        assertEquals(10003, normalizedNegative.length());
        assertTrue(normalizedNegative.startsWith("-0.0000"));
        assertTrue(normalizedNegative.endsWith("1"));

        // 300 elements of 1e-10000 expand to ~3 MB of leading zeros, exceeding 2 MiB byte budget
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < 300; i++) {
            if (i > 0) sb.append(",");
            sb.append("1e-10000");
        }
        sb.append("]");

        assertThrows(IllegalArgumentException.class, () -> {
            CanonicalPayloadDigest.computeDigest(sb.toString());
        });
    }
}
