package com.algorithmstudio.server.connection;

import com.algorithmstudio.protocol.crypto.CryptoConstants;
import com.algorithmstudio.protocol.dto.graph.GraphEdgeInputDto;
import com.algorithmstudio.protocol.envelope.ResponseEnvelope;
import com.algorithmstudio.protocol.frame.FrameLimits;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonSerializer;
import com.google.gson.stream.JsonWriter;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

/**
 * Bounded response serializer enforcing the 16 MiB protocol limit and 45-byte crypto overhead (PROTOCOL_V1 §4.3).
 *
 * Invariants:
 * 1. Aborts streaming serialization immediately before allocating more memory if limit is exceeded.
 * 2. Total wire length = AAD header (29) + serialized payload + GCM tag (16) <= 16 MiB (16,777,216 bytes).
 * 3. Max allowable serialized payload bytes = 16,777,216 - 45 = 16,777,171 bytes.
 */
public final class BoundedResponseSerializer {

    public static final int MAX_WIRE_OVERHEAD_BYTES =
            CryptoConstants.AAD_HEADER_LENGTH_BYTES + CryptoConstants.AES_GCM_TAG_LENGTH_BYTES; // 29 + 16 = 45 bytes

    public static final int MAX_PAYLOAD_BYTES = FrameLimits.RESPONSE_MAX_BYTES - MAX_WIRE_OVERHEAD_BYTES; // 16,777,171 bytes

    private static final Gson GSON = new GsonBuilder()
            .serializeNulls()
            .disableHtmlEscaping()
            .registerTypeAdapter(GraphEdgeInputDto.class, (JsonSerializer<GraphEdgeInputDto>) (src, typeOfSrc, context) -> {
                JsonArray arr = new JsonArray(3);
                arr.add(src.getU());
                arr.add(src.getV());
                arr.add(src.getWeight());
                return arr;
            })
            .create();

    private BoundedResponseSerializer() {}

    /**
    /**
     * Serializes a response envelope with strict byte limit enforcement.
     *
     * @param response response envelope to serialize
     * @return serialized UTF-8 bytes guaranteed to fit within frame limits including wire crypto overhead
     * @throws ResponseTooLargeException if serialization exceeds MAX_PAYLOAD_BYTES
     * @throws InterruptedException if current thread is interrupted during streaming
     */
    public static byte[] serializeResponse(ResponseEnvelope<?> response) throws ResponseTooLargeException, InterruptedException {
        Objects.requireNonNull(response, "response cannot be null");

        BoundedOutputStream boundedOut = new BoundedOutputStream(MAX_PAYLOAD_BYTES);
        try {
            try (OutputStreamWriter osw = new OutputStreamWriter(boundedOut, StandardCharsets.UTF_8);
                 JsonWriter writer = new JsonWriter(osw)) {
                writer.setLenient(false);
                GSON.toJson(response, ResponseEnvelope.class, writer);
                writer.flush();
            }
        } catch (RuntimeInterruptedException e) {
            Thread.currentThread().interrupt();
            throw new InterruptedException(e.getMessage());
        } catch (RuntimeLimitException e) {
            throw new ResponseTooLargeException("Kích thước dữ liệu phản hồi vượt quá giới hạn tối đa cho phép (" +
                    MAX_PAYLOAD_BYTES + " bytes tải trọng + 45 bytes mã hóa dây <= 16 MiB).");
        } catch (IOException e) {
            throw new RuntimeException("Lỗi I/O bất ngờ khi tuần tự hóa phản hồi: " + e.getMessage(), e);
        }

        return boundedOut.toByteArray();
    }

    private static final class LimitExceededIOException extends IOException {
        LimitExceededIOException(String msg) {
            super(msg);
        }
    }

    private static final class BoundedOutputStream extends ByteArrayOutputStream {
        private final int maxBytes;

        BoundedOutputStream(int maxBytes) {
            super(Math.min(maxBytes, 8192));
            this.maxBytes = maxBytes;
        }

        @Override
        public synchronized void write(int b) {
            if (Thread.currentThread().isInterrupted()) {
                throw new RuntimeInterruptedException("Quá trình tuần tự hóa phản hồi bị ngắt.");
            }
            if (count + 1 > maxBytes) {
                sneakyThrowLimit();
            }
            super.write(b);
        }

        @Override
        public synchronized void write(byte[] b, int off, int len) {
            if (Thread.currentThread().isInterrupted()) {
                throw new RuntimeInterruptedException("Quá trình tuần tự hóa phản hồi bị ngắt.");
            }
            if (count + len > maxBytes) {
                sneakyThrowLimit();
            }
            super.write(b, off, len);
        }

        private void sneakyThrowLimit() {
            throw new RuntimeLimitException("Giới hạn kích thước phản hồi bị vượt quá.");
        }
    }

    private static final class RuntimeLimitException extends RuntimeException {
        RuntimeLimitException(String message) {
            super(message);
        }
    }

    private static final class RuntimeInterruptedException extends RuntimeException {
        RuntimeInterruptedException(String message) {
            super(message);
        }
    }

    /**
     * Helper to wrap runtime limit exception into LimitExceededIOException during writer operations.
     */
    public static byte[] serializeResponseSafely(ResponseEnvelope<?> response, int maxBytes) throws ResponseTooLargeException, InterruptedException {
        Objects.requireNonNull(response, "response cannot be null");
        int effectiveLimit = Math.min(maxBytes, MAX_PAYLOAD_BYTES);

        BoundedOutputStream boundedOut = new BoundedOutputStream(effectiveLimit);
        try {
            try (OutputStreamWriter osw = new OutputStreamWriter(boundedOut, StandardCharsets.UTF_8);
                 JsonWriter writer = new JsonWriter(osw)) {
                writer.setLenient(false);
                GSON.toJson(response, ResponseEnvelope.class, writer);
                writer.flush();
            }
        } catch (RuntimeInterruptedException e) {
            Thread.currentThread().interrupt();
            throw new InterruptedException(e.getMessage());
        } catch (RuntimeLimitException e) {
            throw new ResponseTooLargeException("Kích thước dữ liệu phản hồi vượt quá giới hạn tối đa cho phép (" +
                    effectiveLimit + " bytes).");
        } catch (IOException e) {
            throw new RuntimeException("Lỗi I/O bất ngờ khi tuần tự hóa phản hồi: " + e.getMessage(), e);
        }

        return boundedOut.toByteArray();
    }
}
