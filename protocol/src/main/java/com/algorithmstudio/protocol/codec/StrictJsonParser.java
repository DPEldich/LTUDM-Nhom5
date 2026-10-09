package com.algorithmstudio.protocol.codec;

import com.algorithmstudio.protocol.error.ErrorCode;
import com.algorithmstudio.protocol.error.ProtocolSyntaxException;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import com.google.gson.stream.MalformedJsonException;

import java.io.IOException;
import java.io.StringReader;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;

/**
 * Strict JSON parser enforcing PROTOCOL_V1 §2.2 invariants:
 * - Exact UTF-8 decoding (rejects malformed bytes)
 * - Maximum nesting depth: 64 levels
 * - Duplicate property rejection
 * - No trailing content after the closing JSON document
 * - Rejection of unquoted NaN, Infinity, and lenient syntax
 * - Exact string capture of numbers without premature conversion
 */
public final class StrictJsonParser {

    public static final int MAX_NESTING_DEPTH = 64;

    private StrictJsonParser() {}

    /**
     * Parses raw UTF-8 bytes into a StrictElement AST.
     *
     * @param utf8Bytes raw frame body
     * @return parsed root StrictElement
     * @throws ProtocolSyntaxException on UTF-8, syntax, duplicate key, or depth violation
     */
    public static StrictElement parse(byte[] utf8Bytes) throws ProtocolSyntaxException {
        if (utf8Bytes == null || utf8Bytes.length == 0) {
            throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "Dữ liệu JSON rỗng.");
        }

        String jsonString;
        try {
            CharsetDecoder decoder = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT);
            CharBuffer cb = decoder.decode(ByteBuffer.wrap(utf8Bytes));
            jsonString = cb.toString();
        } catch (CharacterCodingException e) {
            throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "Dữ liệu UTF-8 không hợp lệ: " + e.getMessage(), e);
        }

        return parse(jsonString);
    }

    /**
     * Parses a JSON string into a StrictElement AST with strict validations.
     */
    public static StrictElement parse(String jsonString) throws ProtocolSyntaxException {
        if (jsonString == null || jsonString.isBlank()) {
            throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "Chuỗi JSON rỗng hoặc chỉ chứa khoảng trắng.");
        }

        try (JsonReader reader = new JsonReader(new StringReader(jsonString))) {
            reader.setLenient(false);
            StrictElement root = parseElement(reader, 0);

            // Verify that no trailing content exists after root document
            if (reader.peek() != JsonToken.END_DOCUMENT) {
                throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST,
                        "Phát hiện dữ liệu thừa (trailing characters) sau đối tượng JSON đóng: token " + reader.peek());
            }

            return root;
        } catch (MalformedJsonException e) {
            throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "Cú pháp JSON không hợp lệ (trailing/malformed): " + e.getMessage(), e);
        } catch (IOException e) {
            throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "Lỗi đọc dữ liệu JSON: " + e.getMessage(), e);
        }
    }

    private static StrictElement parseElement(JsonReader reader, int depth) throws IOException, ProtocolSyntaxException {
        if (depth > MAX_NESTING_DEPTH) {
            throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST,
                    "Độ sâu lồng nhau của JSON vượt quá giới hạn tối đa 64 cấp (depth=" + depth + ").");
        }

        JsonToken token = reader.peek();
        switch (token) {
            case BEGIN_OBJECT:
                reader.beginObject();
                StrictObject obj = new StrictObject();
                Set<String> seenKeys = new HashSet<>();
                while (reader.hasNext()) {
                    String propName = reader.nextName();
                    if (!seenKeys.add(propName)) {
                        throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST,
                                "Phát hiện thuộc tính JSON trùng lặp (duplicate key): '" + propName + "'.");
                    }
                    StrictElement val = parseElement(reader, depth + 1);
                    obj.put(propName, val);
                }
                reader.endObject();
                return obj;

            case BEGIN_ARRAY:
                reader.beginArray();
                StrictArray arr = new StrictArray();
                while (reader.hasNext()) {
                    StrictElement val = parseElement(reader, depth + 1);
                    arr.add(val);
                }
                reader.endArray();
                return arr;

            case STRING:
                return new StrictPrimitive(reader.nextString(), StrictPrimitive.PrimitiveType.STRING);

            case NUMBER:
                return new StrictPrimitive(reader.nextString(), StrictPrimitive.PrimitiveType.NUMBER);

            case BOOLEAN:
                return new StrictPrimitive(reader.nextBoolean());

            case NULL:
                reader.nextNull();
                return StrictNull.INSTANCE;

            default:
                throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST, "Token JSON không mong đợi: " + token);
        }
    }
}
