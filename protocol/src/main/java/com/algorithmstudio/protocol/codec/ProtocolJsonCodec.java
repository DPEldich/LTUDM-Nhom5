package com.algorithmstudio.protocol.codec;

import com.algorithmstudio.protocol.envelope.OperationType;
import com.algorithmstudio.protocol.envelope.RequestEnvelope;
import com.algorithmstudio.protocol.envelope.ResponseEnvelope;
import com.algorithmstudio.protocol.error.ProtocolSyntaxException;

/**
 * Unified protocol JSON codec providing bidirectional encode/decode between wire bytes and envelopes.
 */
public final class ProtocolJsonCodec {

    private ProtocolJsonCodec() {}

    /**
     * Decodes and strictly validates a request envelope from raw UTF-8 frame bytes.
     */
    public static RequestEnvelope<?> decodeRequest(byte[] utf8Bytes) throws ProtocolSyntaxException {
        StrictElement root = StrictJsonParser.parse(utf8Bytes);
        return SchemaBinder.bindRequestEnvelope(root);
    }

    /**
     * Decodes and strictly validates a response envelope from raw UTF-8 frame bytes.
     */
    public static ResponseEnvelope<?> decodeResponse(byte[] utf8Bytes, OperationType expectedOp) throws ProtocolSyntaxException {
        StrictElement root = StrictJsonParser.parse(utf8Bytes);
        return SchemaBinder.bindResponseEnvelope(root, expectedOp);
    }

    /**
     * Encodes a request envelope to UTF-8 JSON bytes.
     */
    public static byte[] encodeRequest(RequestEnvelope<?> request) {
        return StrictJsonSerializer.toBytes(request);
    }

    /**
     * Encodes a response envelope to UTF-8 JSON bytes.
     */
    public static byte[] encodeResponse(ResponseEnvelope<?> response) {
        return StrictJsonSerializer.toBytes(response);
    }
}
