package com.algorithmstudio.protocol.crypto;

import com.algorithmstudio.protocol.codec.StrictElement;
import com.algorithmstudio.protocol.codec.StrictJsonParser;
import com.algorithmstudio.protocol.codec.StrictJsonSerializer;
import com.algorithmstudio.protocol.codec.StrictObject;
import com.algorithmstudio.protocol.error.ErrorCode;
import com.algorithmstudio.protocol.error.ProtocolSyntaxException;

import java.util.Base64;
import java.util.Set;
import java.util.UUID;

/**
 * Strict JSON encoder and decoder for handshake frames.
 * Enforces strict whitelisting, RFC 8259 compliance, and field-level validation.
 */
public final class HandshakeCodec {

    private static final Set<String> SERVER_HELLO_FIELDS = Set.of(
            "version", "sessionId", "serverNonce", "serverPublicKeyDer"
    );

    private static final Set<String> CONFIRMATION_FIELDS = Set.of(
            "status", "verifyData"
    );

    private HandshakeCodec() {}

    /**
     * Decodes and strictly validates a SERVER_HELLO frame.
     *
     * @param utf8Bytes raw frame bytes H
     * @return validated ServerHelloDto
     * @throws ProtocolSyntaxException on schema/whitelist/validation failure
     * @throws CryptoException on cryptographic format errors (e.g. invalid Base64 or nonce size)
     */
    public static ServerHelloDto decodeServerHello(byte[] utf8Bytes) throws ProtocolSyntaxException, CryptoException {
        StrictElement root = StrictJsonParser.parse(utf8Bytes);
        StrictObject obj = root.asObject("ServerHello");
        obj.validateWhitelist(SERVER_HELLO_FIELDS, "ServerHello");

        int version = obj.getRequired("version", "ServerHello").asPrimitive("version").asInt("version");
        if (version != CryptoConstants.PROTOCOL_VERSION) {
            throw new ProtocolSyntaxException(ErrorCode.UNSUPPORTED_VERSION,
                    "Phiên bản giao thức không được hỗ trợ trong SERVER_HELLO: " + version + " (yêu cầu phiên bản 1).");
        }

        String sessionIdStr = obj.getRequired("sessionId", "ServerHello").asPrimitive("sessionId").asString("sessionId");
        try {
            UUID.fromString(sessionIdStr);
        } catch (IllegalArgumentException e) {
            throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "sessionId không đúng định dạng UUID: " + sessionIdStr);
        }

        String serverNonce = obj.getRequired("serverNonce", "ServerHello").asPrimitive("serverNonce").asString("serverNonce");
        try {
            byte[] nonceBytes = Base64.getDecoder().decode(serverNonce);
            if (nonceBytes.length != CryptoConstants.NONCE_LENGTH_BYTES) {
                throw new CryptoException("Kích thước serverNonce không đúng: " + nonceBytes.length + " bytes (yêu cầu đúng 32 bytes).");
            }
        } catch (IllegalArgumentException e) {
            throw new CryptoException("serverNonce không phải là Base64 hợp lệ", e);
        }

        String serverPublicKeyDer = obj.getRequired("serverPublicKeyDer", "ServerHello").asPrimitive("serverPublicKeyDer").asString("serverPublicKeyDer");
        try {
            Base64.getDecoder().decode(serverPublicKeyDer);
        } catch (IllegalArgumentException e) {
            throw new CryptoException("serverPublicKeyDer không phải là Base64 hợp lệ", e);
        }

        return new ServerHelloDto(version, sessionIdStr, serverNonce, serverPublicKeyDer);
    }

    /**
     * Encodes a ServerHelloDto into canonical UTF-8 bytes.
     * The resulting byte array is exact H transmitted over the wire.
     */
    public static byte[] encodeServerHello(ServerHelloDto dto) {
        return StrictJsonSerializer.toBytes(dto);
    }

    /**
     * Decodes and strictly validates a handshake confirmation (SERVER_FINISHED or CLIENT_ACK).
     */
    public static HandshakeConfirmationDto decodeConfirmation(byte[] utf8Bytes, String frameName)
            throws ProtocolSyntaxException, CryptoException {
        StrictElement root = StrictJsonParser.parse(utf8Bytes);
        StrictObject obj = root.asObject(frameName);
        obj.validateWhitelist(CONFIRMATION_FIELDS, frameName);

        String status = obj.getRequired("status", frameName).asPrimitive("status").asString("status");
        if (!CryptoConstants.HANDSHAKE_STATUS_READY.equals(status)) {
            throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST,
                    "Trạng thái xác nhận handshake không hợp lệ: '" + status + "' (yêu cầu 'READY').");
        }

        String verifyData = obj.getRequired("verifyData", frameName).asPrimitive("verifyData").asString("verifyData");
        try {
            byte[] verifyDataBytes = Base64.getDecoder().decode(verifyData);
            if (verifyDataBytes.length != CryptoConstants.DIGEST_LENGTH_BYTES) {
                throw new CryptoException("Kích thước verifyData không hợp lệ: " + verifyDataBytes.length +
                        " bytes (yêu cầu đúng 32 bytes).");
            }
        } catch (IllegalArgumentException e) {
            throw new CryptoException("verifyData không phải là Base64 hợp lệ", e);
        }

        return new HandshakeConfirmationDto(status, verifyData);
    }

    /**
     * Encodes a confirmation DTO into UTF-8 bytes.
     */
    public static byte[] encodeConfirmation(HandshakeConfirmationDto dto) {
        return StrictJsonSerializer.toBytes(dto);
    }
}
