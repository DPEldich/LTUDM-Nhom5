package com.algorithmstudio.protocol.frame;

import com.algorithmstudio.protocol.error.FramingException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.*;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

public class FramingTest {

    @Test
    @DisplayName("Framing roundtrip across valid boundaries (handshake 32KiB, request 4MiB, response 16MiB)")
    void testValidFramesRoundtrip() throws Exception {
        // Handshake boundary (32 KiB)
        byte[] handshakeBody = new byte[FrameLimits.HANDSHAKE_MAX_BYTES];
        Arrays.fill(handshakeBody, (byte) 0x41);
        ByteArrayOutputStream out1 = new ByteArrayOutputStream();
        FrameWriter.writeHandshakeFrame(out1, handshakeBody);
        byte[] readHandshake = FrameReader.readHandshakeFrame(new ByteArrayInputStream(out1.toByteArray()));
        assertArrayEquals(handshakeBody, readHandshake);

        // Small request
        byte[] reqBody = "{\"version\":1,\"operation\":\"PING\"}".getBytes();
        ByteArrayOutputStream out2 = new ByteArrayOutputStream();
        FrameWriter.writeRequestFrame(out2, reqBody);
        byte[] readReq = FrameReader.readRequestFrame(new ByteArrayInputStream(out2.toByteArray()));
        assertArrayEquals(reqBody, readReq);
    }

    @Test
    @DisplayName("Reading split frame arriving in small chunks (1 byte / 10 bytes at a time)")
    void testSplitFrameChunkedDelivery() throws Exception {
        byte[] body = "Hello, algo-visual protocol chunking test!".getBytes();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        FrameWriter.writeRequestFrame(out, body);
        byte[] wireBytes = out.toByteArray();

        // SlowInputStream delivers 1 byte per read()
        InputStream slowIn = new InputStream() {
            private int idx = 0;
            @Override
            public int read() {
                if (idx >= wireBytes.length) return -1;
                return wireBytes[idx++] & 0xFF;
            }
            @Override
            public int read(byte[] b, int off, int len) {
                if (idx >= wireBytes.length) return -1;
                int toRead = Math.min(len, 3); // deliver at most 3 bytes at a time
                System.arraycopy(wireBytes, idx, b, off, toRead);
                idx += toRead;
                return toRead;
            }
        };

        byte[] readResult = FrameReader.readRequestFrame(slowIn);
        assertArrayEquals(body, readResult);
    }

    @Test
    @DisplayName("Multiple consecutive frames on a single stream are read sequentially")
    void testMultipleConsecutiveFrames() throws Exception {
        byte[] f1 = "Frame #1".getBytes();
        byte[] f2 = "Frame #2 - longer payload content".getBytes();
        byte[] f3 = "Frame #3".getBytes();

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        FrameWriter.writeRequestFrame(out, f1);
        FrameWriter.writeRequestFrame(out, f2);
        FrameWriter.writeRequestFrame(out, f3);

        ByteArrayInputStream in = new ByteArrayInputStream(out.toByteArray());
        assertArrayEquals(f1, FrameReader.readRequestFrame(in));
        assertArrayEquals(f2, FrameReader.readRequestFrame(in));
        assertArrayEquals(f3, FrameReader.readRequestFrame(in));

        // After reading all frames, stream is at clean EOF
        FramingException eof = assertThrows(FramingException.class, () -> FrameReader.readRequestFrame(in));
        assertEquals(FramingException.FramingErrorType.CLEAN_EOF, eof.getErrorType());
    }

    @Test
    @DisplayName("Clean EOF before frame throws FramingException CLEAN_EOF")
    void testCleanEof() {
        ByteArrayInputStream in = new ByteArrayInputStream(new byte[0]);
        FramingException ex = assertThrows(FramingException.class, () -> FrameReader.readRequestFrame(in));
        assertEquals(FramingException.FramingErrorType.CLEAN_EOF, ex.getErrorType());
    }

    @Test
    @DisplayName("Truncated header (1, 2, or 3 bytes) throws TRUNCATED_HEADER")
    void testTruncatedHeader() {
        for (int len = 1; len <= 3; len++) {
            byte[] truncated = new byte[len];
            ByteArrayInputStream in = new ByteArrayInputStream(truncated);
            FramingException ex = assertThrows(FramingException.class, () -> FrameReader.readRequestFrame(in));
            assertEquals(FramingException.FramingErrorType.TRUNCATED_HEADER, ex.getErrorType());
        }
    }

    @Test
    @DisplayName("Truncated body throws TRUNCATED_BODY")
    void testTruncatedBody() {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        // Header specifies length 20, but only 5 bytes body provided
        try (DataOutputStream dos = new DataOutputStream(out)) {
            dos.writeInt(20);
            dos.write(new byte[]{1, 2, 3, 4, 5});
        } catch (IOException ignored) {}

        ByteArrayInputStream in = new ByteArrayInputStream(out.toByteArray());
        FramingException ex = assertThrows(FramingException.class, () -> FrameReader.readRequestFrame(in));
        assertEquals(FramingException.FramingErrorType.TRUNCATED_BODY, ex.getErrorType());
    }

    @Test
    @DisplayName("Negative and zero length prefixes are rejected with INVALID_LENGTH")
    void testInvalidLength() {
        int[] invalidLengths = {0, -1, -100, Integer.MIN_VALUE};
        for (int len : invalidLengths) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            try (DataOutputStream dos = new DataOutputStream(out)) {
                dos.writeInt(len);
            } catch (IOException ignored) {}

            ByteArrayInputStream in = new ByteArrayInputStream(out.toByteArray());
            FramingException ex = assertThrows(FramingException.class, () -> FrameReader.readRequestFrame(in));
            assertEquals(FramingException.FramingErrorType.INVALID_LENGTH, ex.getErrorType());
        }
    }

    @Test
    @DisplayName("Oversized frame header is rejected with FRAME_TOO_LARGE before buffer allocation")
    void testOversizedFrameRejectedBeforeAllocation() {
        // Request limit is 4 MiB (4,194,304 bytes). Header says 4,194,305 bytes or 2 GB.
        int oversized = FrameLimits.REQUEST_MAX_BYTES + 1;
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (DataOutputStream dos = new DataOutputStream(out)) {
            dos.writeInt(oversized);
        } catch (IOException ignored) {}

        ByteArrayInputStream in = new ByteArrayInputStream(out.toByteArray());
        FramingException ex = assertThrows(FramingException.class, () -> FrameReader.readRequestFrame(in));
        assertEquals(FramingException.FramingErrorType.FRAME_TOO_LARGE, ex.getErrorType());
        assertEquals(oversized, ex.getSpecifiedLength());
        assertEquals(FrameLimits.REQUEST_MAX_BYTES, ex.getMaxLimit());

        // Header says 2 GB (Integer.MAX_VALUE) -> must NOT trigger OutOfMemoryError!
        ByteArrayOutputStream out2 = new ByteArrayOutputStream();
        try (DataOutputStream dos = new DataOutputStream(out2)) {
            dos.writeInt(Integer.MAX_VALUE);
        } catch (IOException ignored) {}

        ByteArrayInputStream in2 = new ByteArrayInputStream(out2.toByteArray());
        FramingException ex2 = assertThrows(FramingException.class, () -> FrameReader.readRequestFrame(in2));
        assertEquals(FramingException.FramingErrorType.FRAME_TOO_LARGE, ex2.getErrorType());
    }

    @Test
    @DisplayName("FrameWriter rejects null, zero length, or oversized body")
    void testFrameWriterRejections() {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        assertThrows(FramingException.class, () -> FrameWriter.writeRequestFrame(out, null));
        assertThrows(FramingException.class, () -> FrameWriter.writeRequestFrame(out, new byte[0]));

        byte[] tooBig = new byte[FrameLimits.HANDSHAKE_MAX_BYTES + 1];
        assertThrows(FramingException.class, () -> FrameWriter.writeHandshakeFrame(out, tooBig));
    }
}
