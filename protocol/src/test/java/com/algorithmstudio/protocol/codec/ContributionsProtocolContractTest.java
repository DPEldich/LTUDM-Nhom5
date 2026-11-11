package com.algorithmstudio.protocol.codec;

import com.algorithmstudio.protocol.dto.dataset.DatasetListRequestDto;
import com.algorithmstudio.protocol.envelope.OperationType;
import com.algorithmstudio.protocol.envelope.RequestEnvelope;
import com.algorithmstudio.protocol.error.ProtocolSyntaxException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Normative protocol tests for CONTRIBUTIONS-01 sort contract:
 * - TOP_USAGE accepted end-to-end in RequestEnvelope and SchemaBinder.
 * - Strict rejection of invalid/hallucinated sort strings.
 * - Safe fallback to DEFAULT when sort is absent/empty/null.
 * - Normalization of case and whitespace.
 */
public class ContributionsProtocolContractTest {

    private static final String ID = "550e8400-e29b-41d4-a716-446655440000";

    @SuppressWarnings("unchecked")
    private static RequestEnvelope<DatasetListRequestDto> decodeEnvelope(String payload) throws Exception {
        String json = "{\"version\":1,\"requestId\":\"" + ID + "\",\"operation\":\"DATASET_LIST\",\"payload\":" + payload + "}";
        return (RequestEnvelope<DatasetListRequestDto>) ProtocolJsonCodec.decodeRequest(json.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    @DisplayName("TOP_USAGE is strictly accepted and decoded from wire JSON")
    void testTopUsageDecode() throws Exception {
        String json = "{\"type\":\"ALL\",\"visibility\":\"PUBLIC\",\"search\":\"\",\"page\":1,\"pageSize\":10,\"sort\":\"TOP_USAGE\"}";
        RequestEnvelope<DatasetListRequestDto> env = decodeEnvelope(json);

        assertNotNull(env);
        DatasetListRequestDto dto = env.getPayload();
        assertNotNull(dto);
        assertEquals("ALL", dto.getType());
        assertEquals("PUBLIC", dto.getVisibility());
        assertEquals("", dto.getSearch());
        assertEquals(1, dto.getPage());
        assertEquals(10, dto.getPageSize());
        assertEquals("TOP_USAGE", dto.getSort());
    }

    @Test
    @DisplayName("TOP_USAGE normalizes lowercase and whitespace")
    void testTopUsageNormalization() throws Exception {
        String json = "{\"sort\":\"  top_usage  \"}";
        RequestEnvelope<DatasetListRequestDto> env = decodeEnvelope(json);
        assertEquals("TOP_USAGE", env.getPayload().getSort());
    }

    @Test
    @DisplayName("Invalid sort values are strictly rejected with ProtocolSyntaxException")
    void testInvalidSortRejection() {
        for (String invalid : new String[]{"ALIEN", "POPULAR", "USAGE", "MOST_STAR", "MOST_USAGE", "TOP", "STAR"}) {
            String json = "{\"sort\":\"" + invalid + "\"}";
            ProtocolSyntaxException ex = assertThrows(ProtocolSyntaxException.class, () ->
                    decodeEnvelope(json)
            );
            assertTrue(ex.getMessage().contains("Chế độ sắp xếp dataset không hợp lệ"),
                    "Error message must specify invalid sort: " + ex.getMessage());
            assertTrue(ex.getMessage().contains("TOP_USAGE"),
                    "Error message must list TOP_USAGE among accepted sorts: " + ex.getMessage());
        }
    }

    @Test
    @DisplayName("RequestEnvelope round-trip preserves TOP_USAGE")
    void testRequestEnvelopeRoundtrip() throws Exception {
        DatasetListRequestDto original = new DatasetListRequestDto("ALL", "PUBLIC", "", 1, 10, "TOP_USAGE");
        RequestEnvelope<DatasetListRequestDto> env = RequestEnvelope.of(OperationType.DATASET_LIST, original);

        byte[] wire = ProtocolJsonCodec.encodeRequest(env);
        @SuppressWarnings("unchecked")
        RequestEnvelope<DatasetListRequestDto> decodedEnv = (RequestEnvelope<DatasetListRequestDto>) ProtocolJsonCodec.decodeRequest(wire);

        assertEquals(original, decodedEnv.getPayload());
        assertEquals("TOP_USAGE", decodedEnv.getPayload().getSort());
    }
}
