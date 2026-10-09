package com.algorithmstudio.protocol.crypto;

import com.algorithmstudio.protocol.frame.FrameLimits;

/**
 * Authoritative cryptographic constants and parameters defined in PROTOCOL_V1 §4.
 */
public final class CryptoConstants {

    private CryptoConstants() {}

    // --- RSA Parameters ---
    public static final int RSA_KEY_SIZE_BITS = 3072;
    public static final int RSA_MODULUS_BYTES = 384; // 3072 / 8
    public static final String RSA_ALGORITHM = "RSA";
    public static final String RSA_CIPHER_TRANSFORMATION = "RSA/ECB/OAEPPadding";
    public static final String OAEP_HASH_ALGORITHM = "SHA-256";
    public static final String OAEP_MGF_ALGORITHM = "MGF1";

    // --- AES-GCM Parameters ---
    public static final int AES_KEY_SIZE_BYTES = 32; // AES-256
    public static final int AES_KEY_SIZE_BITS = 256;
    public static final String AES_ALGORITHM = "AES";
    public static final String AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding";
    public static final int AES_GCM_TAG_LENGTH_BITS = 128;
    public static final int AES_GCM_TAG_LENGTH_BYTES = 16;
    public static final int AES_GCM_NONCE_LENGTH_BYTES = 12; // 96 bits
    public static final int NONCE_PREFIX_LENGTH_BYTES = 4;
    public static final int SEQUENCE_LENGTH_BYTES = 8; // 64 bits

    // --- Frame and Layout Dimensions ---
    public static final int AAD_HEADER_LENGTH_BYTES = 29; // version(4) + dir(1) + seq(8) + sessionId(16)
    public static final int CLIENT_MATERIAL_LENGTH_BYTES = 138;
    public static final int NONCE_LENGTH_BYTES = 32;
    public static final int DIGEST_LENGTH_BYTES = 32; // SHA-256

    // --- Magic and Direction Identifiers ---
    public static final byte MAGIC_BYTE_0 = (byte) 0x41; // 'A'
    public static final byte MAGIC_BYTE_1 = (byte) 0x56; // 'V'
    public static final byte DIRECTION_CLIENT_TO_SERVER = (byte) 0x01;
    public static final byte DIRECTION_SERVER_TO_CLIENT = (byte) 0x02;

    // --- HMAC & Hash Algorithms ---
    public static final String SHA256_ALGORITHM = "SHA-256";
    public static final String HMAC_SHA256_ALGORITHM = "HmacSHA256";
    public static final String LABEL_SERVER_FINISHED = "ALGOVISUAL_V1_SERVER_FINISHED";
    public static final String LABEL_CLIENT_ACK = "ALGOVISUAL_V1_CLIENT_ACK";
    public static final String HANDSHAKE_STATUS_READY = "READY";

    // --- Protocol Limits & Timeouts ---
    public static final int PROTOCOL_VERSION = 1;
    public static final int HANDSHAKE_TIMEOUT_MS = 5000;
    public static final int HANDSHAKE_MAX_BYTES = FrameLimits.HANDSHAKE_MAX_BYTES; // 32 KiB
    public static final int REQUEST_MAX_BYTES = FrameLimits.REQUEST_MAX_BYTES;     // 4 MiB
    public static final int RESPONSE_MAX_BYTES = FrameLimits.RESPONSE_MAX_BYTES;   // 16 MiB

    // Minimum encrypted frame length (AAD 29B + Tag 16B = 45B)
    public static final int MIN_ENCRYPTED_FRAME_BYTES = AAD_HEADER_LENGTH_BYTES + AES_GCM_TAG_LENGTH_BYTES;
}
