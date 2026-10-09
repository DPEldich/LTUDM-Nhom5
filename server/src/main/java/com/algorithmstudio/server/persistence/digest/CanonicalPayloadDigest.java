package com.algorithmstudio.server.persistence.digest;

import com.algorithmstudio.protocol.codec.*;
import com.algorithmstudio.protocol.error.ProtocolSyntaxException;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Bounded streaming canonical JSON serializer and SHA-256 digest calculator.
 * PROTOCOL_V1 §8.1, BE-05 requirements.
 *
 * Invariants:
 * 1. Recursive key sort in strict Unicode code point order.
 * 2. Array element order strictly preserved.
 * 3. Exact BigDecimal preserved without precision loss (integers without .0, decimals without trailing zeros).
 * 4. Compact formatting: no whitespace around delimiters (':', ',').
 * 5. Bounded canonical representation <= 2 MiB (2,097,152 bytes) checked streaming before expansion.
 * 6. Maximum nesting recursion depth 64.
 * 7. Unpaired/malformed UTF-16 surrogate pairs rejected without silent replacement.
 * 8. Returns 64-character lowercase SHA-256 hex digest.
 */
public final class CanonicalPayloadDigest {

    public static final int MAX_CANONICAL_BYTES = 2 * 1024 * 1024; // 2 MiB
    public static final int MAX_RECURSION_DEPTH = 64;

    private CanonicalPayloadDigest() {}

    /**
     * Computes the 64-character lowercase SHA-256 digest of a JSON string.
     */
    public static String computeDigest(String jsonString) throws ProtocolSyntaxException {
        Objects.requireNonNull(jsonString, "jsonString cannot be null");
        byte[] utf8 = jsonString.getBytes(StandardCharsets.UTF_8);
        if (utf8.length > MAX_CANONICAL_BYTES) {
            throw new IllegalArgumentException("Payload vượt quá giới hạn tối đa 2 MiB (" + utf8.length + " bytes).");
        }

        StrictElement element = StrictJsonParser.parse(jsonString);
        return computeDigest(element);
    }

    /**
     * Computes the 64-character lowercase SHA-256 digest of a parsed StrictElement.
     */
    public static String computeDigest(StrictElement element) {
        CanonicalStreamer streamer = new CanonicalStreamer();
        appendCanonical(element, streamer);
        String canonical = streamer.finish();
        byte[] bytes = canonical.getBytes(StandardCharsets.UTF_8);

        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] hash = md.digest(bytes);
            return toHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 digest algorithm không khả dụng", e);
        }
    }

    /**
     * Serializes a StrictElement into its canonical, sorted, normalized JSON string.
     */
    public static String toCanonicalJson(StrictElement element) {
        CanonicalStreamer streamer = new CanonicalStreamer();
        appendCanonical(element, streamer);
        return streamer.finish();
    }

    private static void appendCanonical(StrictElement element, CanonicalStreamer s) {
        if (element == null || element.isNull()) {
            s.appendAscii("null");
        } else if (element instanceof StrictObject obj) {
            s.enter();
            s.appendChar('{');
            Map<String, StrictElement> props = obj.getProperties();
            List<String> sortedKeys = new ArrayList<>(props.keySet());
            sortedKeys.sort(CanonicalPayloadDigest::compareCodePoints);

            for (int i = 0; i < sortedKeys.size(); i++) {
                if (i > 0) {
                    s.appendChar(',');
                }
                String key = sortedKeys.get(i);
                s.appendEscapedString(key);
                s.appendChar(':');
                appendCanonical(props.get(key), s);
            }
            s.appendChar('}');
            s.leave();
        } else if (element instanceof StrictArray arr) {
            s.enter();
            s.appendChar('[');
            List<StrictElement> items = arr.getElements();
            for (int i = 0; i < items.size(); i++) {
                if (i > 0) {
                    s.appendChar(',');
                }
                appendCanonical(items.get(i), s);
            }
            s.appendChar(']');
            s.leave();
        } else if (element instanceof StrictPrimitive prim) {
            if (prim.isString()) {
                s.appendEscapedString(prim.getRawValue());
            } else if (prim.isBoolean()) {
                s.appendAscii(prim.getRawValue());
            } else if (prim.isNumber()) {
                s.appendNumber(prim.getRawValue());
            } else {
                s.appendEscapedString(prim.getRawValue());
            }
        }
    }

    /**
     * Compares two strings by Unicode code point order.
     */
    public static int compareCodePoints(String s1, String s2) {
        int len1 = s1.length();
        int len2 = s2.length();
        int i1 = 0, i2 = 0;
        while (i1 < len1 && i2 < len2) {
            int cp1 = s1.codePointAt(i1);
            int cp2 = s2.codePointAt(i2);
            if (cp1 != cp2) {
                return Integer.compare(cp1, cp2);
            }
            i1 += Character.charCount(cp1);
            i2 += Character.charCount(cp2);
        }
        return Integer.compare(len1, len2);
    }

    /**
     * Normalizes a number string without precision loss.
     */
    public static String normalizeNumber(String raw) {
        return normalizeNumber(raw, null);
    }

    private static String normalizeNumber(String raw, CanonicalStreamer streamer) {
        int eIdx = Math.max(raw.indexOf('e'), raw.indexOf('E'));
        if (eIdx >= 0) {
            String expPart = raw.substring(eIdx + 1);
            if (expPart.startsWith("+")) {
                expPart = expPart.substring(1);
            }
            try {
                long exp = Long.parseLong(expPart);
                if (exp > 10000 || exp < -10000) {
                    throw new IllegalArgumentException("Exponent out of bounds: " + exp);
                }
            } catch (NumberFormatException ex) {
                throw new IllegalArgumentException("Unrepresentable numeric exponent: " + raw, ex);
            }
        }
        BigDecimal bd;
        try {
            bd = new BigDecimal(raw);
        } catch (NumberFormatException | ArithmeticException ex) {
            throw new IllegalArgumentException("Invalid or unrepresentable number: " + raw, ex);
        }
        if (bd.compareTo(BigDecimal.ZERO) == 0) {
            return "0";
        }
        BigDecimal stripped = bd.stripTrailingZeros();
        if (stripped.scale() > 10000 || stripped.scale() < -10000) {
            throw new IllegalArgumentException("Number scale out of bounds: " + stripped.scale());
        }

        int signLen = (stripped.signum() < 0) ? 1 : 0;
        long exactLen;
        int scale = stripped.scale();
        int precision = stripped.precision();
        if (scale <= 0) {
            exactLen = (long) signLen + precision + Math.abs((long) scale);
        } else if (scale >= precision) {
            exactLen = (long) signLen + 2 + scale;
        } else {
            exactLen = (long) signLen + precision + 1;
        }

        if (streamer != null) {
            streamer.checkRemaining((int) Math.min(exactLen, Integer.MAX_VALUE));
        } else if (exactLen > MAX_CANONICAL_BYTES) {
            throw new IllegalArgumentException("Expanded number length exceeds 2 MiB: " + exactLen);
        }

        if (stripped.scale() <= 0) {
            return stripped.toBigInteger().toString();
        }
        return stripped.toPlainString();
    }

    private static String toHex(byte[] bytes) {
        StringBuilder hex = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            int v = b & 0xFF;
            if (v < 16) {
                hex.append('0');
            }
            hex.append(Integer.toHexString(v));
        }
        return hex.toString();
    }

    /**
     * Bounded streaming writer counting UTF-8 byte budget before append/expansion.
     */
    private static final class CanonicalStreamer {
        private final StringBuilder sb = new StringBuilder(1024);
        private int byteCount = 0;
        private int depth = 0;

        void checkRemaining(int bytesToAdd) {
            if ((long) byteCount + bytesToAdd > MAX_CANONICAL_BYTES) {
                throw new IllegalArgumentException(
                        "Canonical JSON vượt quá giới hạn 2 MiB (đã đếm " + (byteCount + bytesToAdd) + " bytes)."
                );
            }
        }

        void appendChar(char c) {
            int utf8Bytes = (c <= 0x7F) ? 1 : ((c <= 0x7FF) ? 2 : 3);
            checkRemaining(utf8Bytes);
            sb.append(c);
            byteCount += utf8Bytes;
        }

        void appendAscii(String ascii) {
            int len = ascii.length();
            checkRemaining(len);
            sb.append(ascii);
            byteCount += len;
        }

        void appendCodePoint(int cp) {
            int utf8Bytes = (cp <= 0x7F) ? 1 : ((cp <= 0x7FF) ? 2 : ((cp <= 0xFFFF) ? 3 : 4));
            checkRemaining(utf8Bytes);
            sb.appendCodePoint(cp);
            byteCount += utf8Bytes;
        }

        void appendEscapedString(String s) {
            appendChar('"');
            int len = s.length();
            for (int i = 0; i < len; i++) {
                char c = s.charAt(i);
                if (Character.isHighSurrogate(c)) {
                    if (i + 1 < len && Character.isLowSurrogate(s.charAt(i + 1))) {
                        int cp = Character.toCodePoint(c, s.charAt(i + 1));
                        i++; // consume low surrogate
                        appendCodePoint(cp);
                    } else {
                        throw new IllegalArgumentException("Malformed UTF-16 string: unpaired high surrogate at " + i);
                    }
                } else if (Character.isLowSurrogate(c)) {
                    throw new IllegalArgumentException("Malformed UTF-16 string: unpaired low surrogate at " + i);
                } else {
                    switch (c) {
                        case '"' -> appendAscii("\\\"");
                        case '\\' -> appendAscii("\\\\");
                        case '\b' -> appendAscii("\\b");
                        case '\f' -> appendAscii("\\f");
                        case '\n' -> appendAscii("\\n");
                        case '\r' -> appendAscii("\\r");
                        case '\t' -> appendAscii("\\t");
                        default -> {
                            if (c < 0x20) {
                                appendAscii(String.format("\\u%04x", (int) c));
                            } else {
                                appendChar(c);
                            }
                        }
                    }
                }
            }
            appendChar('"');
        }

        void appendNumber(String raw) {
            String norm = normalizeNumber(raw, this);
            appendAscii(norm);
        }

        void enter() {
            depth++;
            if (depth > MAX_RECURSION_DEPTH) {
                throw new IllegalArgumentException("Vượt quá độ sâu đệ quy tối đa 64");
            }
        }

        void leave() {
            depth--;
        }

        String finish() {
            return sb.toString();
        }
    }
}
