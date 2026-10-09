package com.algorithmstudio.server.dataset;

import org.junit.jupiter.api.Test;
import com.google.gson.JsonSyntaxException;
import java.math.BigInteger;
import java.math.BigDecimal;
import static org.junit.jupiter.api.Assertions.*;

class OwnerCanonicalJsonTest {
    @Test void rejectsAmbiguousAndNonJsonDocuments() {
        for (String value : new String[]{"{\"x\":1,\"x\":2}", "{\"n\":{\"x\":1,\"x\":2}}", "{'x':1}", "{}{}", "{\"x\":NaN}"}) {
            assertThrows(JsonSyntaxException.class, () -> CanonicalJson.parse(value), value);
        }
    }
    @Test void rejectsExcessiveDepthBeforeDomainParsing() {
        assertThrows(JsonSyntaxException.class, () -> CanonicalJson.parse("[".repeat(66)+"0"+"]".repeat(66)));
        assertEquals(0, CanonicalJson.parse("{\"arrival\":0}").getAsJsonObject().get("arrival").getAsInt());
    }
    @Test void exactMetadataCannotWrapOrTruncate() {
        for (Number value : new Number[]{new BigDecimal("1.5"), new BigInteger("18446744073709551617"), 4294967297L, Double.NaN}) {
            assertThrows(DatasetValidationException.class, () -> DatasetService.parseExactMetaInt(value, "quantum"));
        }
        assertEquals(0, DatasetService.parseExactMetaInt(0, "arrival"));
        assertThrows(DatasetValidationException.class, () -> DatasetService.parseExactInt(CanonicalJson.parse("\"3\""), "burst"));
    }
}
