package com.algorithmstudio.protocol.frame;

import com.algorithmstudio.protocol.error.FramingException;

import java.io.IOException;
import java.io.InputStream;
import java.util.Objects;

/**
 * Bounded 4-byte Big-Endian length-prefixed frame reader.
 * Validates length bounds BEFORE allocating buffers and reads the complete body via readFully logic.
 */
public final class FrameReader {

    private FrameReader() {}

    /**
     * Reads a single length-prefixed frame from the input stream.
     *
     * @param in the input stream (e.g. from socket)
     * @param maxLimit maximum allowed body size in bytes
     * @return the raw frame body
     * @throws FramingException if EOF is hit, header is truncated, length is invalid/oversized, or body is truncated
     * @throws IOException on underlying I/O failure
     */
    public static byte[] readFrame(InputStream in, int maxLimit) throws FramingException, IOException {
        Objects.requireNonNull(in, "InputStream không được null.");
        if (maxLimit <= 0) {
            throw new IllegalArgumentException("maxLimit phải > 0 (nhận được: " + maxLimit + ").");
        }

        int b1 = in.read();
        if (b1 == -1) {
            throw FramingException.cleanEof();
        }
        int b2 = in.read();
        if (b2 == -1) {
            throw FramingException.truncatedHeader(1);
        }
        int b3 = in.read();
        if (b3 == -1) {
            throw FramingException.truncatedHeader(2);
        }
        int b4 = in.read();
        if (b4 == -1) {
            throw FramingException.truncatedHeader(3);
        }

        int length = (b1 << 24) | (b2 << 16) | (b3 << 8) | b4;

        // CRITICAL SECURITY INVARIANT: Validate BEFORE allocating buffer to prevent OutOfMemory/DoS attacks!
        if (length <= 0) {
            throw FramingException.invalidLength(length);
        }
        if (length > maxLimit) {
            throw FramingException.frameTooLarge(length, maxLimit);
        }

        byte[] body = new byte[length];
        int totalRead = 0;
        while (totalRead < length) {
            int count = in.read(body, totalRead, length - totalRead);
            if (count == -1) {
                throw FramingException.truncatedBody(totalRead, length);
            }
            totalRead += count;
        }

        return body;
    }

    public static byte[] readHandshakeFrame(InputStream in) throws FramingException, IOException {
        return readFrame(in, FrameLimits.HANDSHAKE_MAX_BYTES);
    }

    public static byte[] readRequestFrame(InputStream in) throws FramingException, IOException {
        return readFrame(in, FrameLimits.REQUEST_MAX_BYTES);
    }

    public static byte[] readResponseFrame(InputStream in) throws FramingException, IOException {
        return readFrame(in, FrameLimits.RESPONSE_MAX_BYTES);
    }
}
