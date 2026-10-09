package com.algorithmstudio.server.persistence;

import com.algorithmstudio.server.persistence.digest.CanonicalPayloadDigest;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class OwnerDigestLimitsTest {
    @Test void tinyJsonCannotBypassExpandedNumericLimit() {
        assertThrows(IllegalArgumentException.class,
                () -> CanonicalPayloadDigest.computeDigest("{\"n\":1e2147483648}"),
                "An unrepresentable exponent must be rejected, not hashed as raw scientific notation");
    }

    @Test void codePointOrderAndExactNumbersArePreserved() throws Exception {
        var first = "{\"\uD800\uDC00\":1.00,\"\uE000\":9007199254740993,\"a\":[2,1]}";
        var second = "{\"a\":[2.0,1e0],\"\uE000\":9007199254740993.0,\"\uD800\uDC00\":1}";
        assertEquals(CanonicalPayloadDigest.computeDigest(first), CanonicalPayloadDigest.computeDigest(second));
        assertNotEquals(CanonicalPayloadDigest.computeDigest(first),
                CanonicalPayloadDigest.computeDigest(second.replace("9007199254740993.0", "9007199254740992")));
    }
}
