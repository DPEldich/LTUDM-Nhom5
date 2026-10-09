package com.algorithmstudio.protocol.frame;

/**
 * Size bounds and limits for TCP transport frames defined in PROTOCOL_V1 §2.1.
 */
public final class FrameLimits {

    private FrameLimits() {}

    /**
     * Handshake frame limit: 32 KiB (inclusive of crypto header and tag).
     */
    public static final int HANDSHAKE_MAX_BYTES = 32 * 1024; // 32,768 bytes

    /**
     * RPC Request frame limit: 4 MiB (inclusive of crypto header and tag).
     */
    public static final int REQUEST_MAX_BYTES = 4 * 1024 * 1024; // 4,194,304 bytes

    /**
     * RPC Response frame limit: 16 MiB (inclusive of crypto header and tag).
     */
    public static final int RESPONSE_MAX_BYTES = 16 * 1024 * 1024; // 16,777,216 bytes

    /**
     * Client-side local file import limit: 2 MiB.
     */
    public static final int LOCAL_FILE_MAX_BYTES = 2 * 1024 * 1024; // 2,097,152 bytes

    /**
     * Length prefix size: 4 bytes Big-Endian signed integer.
     */
    public static final int HEADER_BYTES = 4;
}
