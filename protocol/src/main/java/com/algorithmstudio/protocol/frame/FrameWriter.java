package com.algorithmstudio.protocol.frame;

import com.algorithmstudio.protocol.error.FramingException;

import java.io.IOException;
import java.io.OutputStream;
import java.util.Objects;

/**
 * Bounded 4-byte Big-Endian length-prefixed frame writer.
 * Enforces frame size boundaries and flushes output.
 */
public final class FrameWriter {

    private FrameWriter() {}

    /**
     * Writes a length-prefixed frame to the output stream.
     *
     * @param out the output stream
     * @param body frame body bytes
     * @param maxLimit maximum allowed body size in bytes
     * @throws FramingException if body is null/empty or exceeds maxLimit
     * @throws IOException on I/O error
     */
    public static void writeFrame(OutputStream out, byte[] body, int maxLimit) throws FramingException, IOException {
        Objects.requireNonNull(out, "OutputStream không được null.");
        if (body == null || body.length == 0) {
            throw FramingException.invalidLength(body == null ? 0 : body.length);
        }
        if (body.length > maxLimit) {
            throw FramingException.frameTooLarge(body.length, maxLimit);
        }

        int length = body.length;
        out.write((length >>> 24) & 0xFF);
        out.write((length >>> 16) & 0xFF);
        out.write((length >>> 8) & 0xFF);
        out.write(length & 0xFF);
        out.write(body);
        out.flush();
    }

    public static void writeHandshakeFrame(OutputStream out, byte[] body) throws FramingException, IOException {
        writeFrame(out, body, FrameLimits.HANDSHAKE_MAX_BYTES);
    }

    public static void writeRequestFrame(OutputStream out, byte[] body) throws FramingException, IOException {
        writeFrame(out, body, FrameLimits.REQUEST_MAX_BYTES);
    }

    public static void writeResponseFrame(OutputStream out, byte[] body) throws FramingException, IOException {
        writeFrame(out, body, FrameLimits.RESPONSE_MAX_BYTES);
    }
}
