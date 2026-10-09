package com.algorithmstudio.server.connection;

import com.algorithmstudio.protocol.dto.auth.PingResponseDto;
import com.algorithmstudio.protocol.envelope.ResponseEnvelope;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

public class BoundedResponseSerializerTest {

    @Test
    @DisplayName("Normal response serializes successfully within payload bound")
    void testNormalResponseSerializesSuccessfully() throws Exception {
        String reqId = UUID.randomUUID().toString();
        PingResponseDto dto = new PingResponseDto("READY", "2026-10-07T00:00:00Z", 1);
        ResponseEnvelope<PingResponseDto> resp = ResponseEnvelope.success(reqId, dto);

        byte[] bytes = BoundedResponseSerializer.serializeResponse(resp);
        assertNotNull(bytes);
        assertTrue(bytes.length > 0);
        assertTrue(bytes.length <= BoundedResponseSerializer.MAX_PAYLOAD_BYTES);
    }

    @Test
    @DisplayName("Oversized response exceeding 16 MiB limit throws ResponseTooLargeException promptly")
    void testOversizedResponseThrowsResponseTooLargeException() {
        String reqId = UUID.randomUUID().toString();
        int hugeLength = BoundedResponseSerializer.MAX_PAYLOAD_BYTES + 1000;
        char[] chars = new char[hugeLength];
        java.util.Arrays.fill(chars, 'A');
        String hugeStr = new String(chars);

        PingResponseDto dto = new PingResponseDto(hugeStr, "2026-10-07T00:00:00Z", 1);
        ResponseEnvelope<PingResponseDto> resp = ResponseEnvelope.success(reqId, dto);

        ResponseTooLargeException ex = assertThrows(ResponseTooLargeException.class, () ->
                BoundedResponseSerializer.serializeResponse(resp));
        assertTrue(ex.getMessage().contains("Kích thước dữ liệu phản hồi vượt quá giới hạn tối đa cho phép"));
    }
}
