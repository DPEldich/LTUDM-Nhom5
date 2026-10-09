package com.algorithmstudio.protocol.codec;

import com.algorithmstudio.protocol.error.ErrorCode;
import com.algorithmstudio.protocol.error.ProtocolSyntaxException;

import java.math.BigInteger;
import java.util.Objects;

/**
 * Strictly typed primitive value (String, Number, or Boolean).
 * Guarantees exact number parsing without floating-point truncation or integer overflow.
 * Enforces lexical/length bounds before BigInteger conversion and caps diagnostic token echo.
 */
public final class StrictPrimitive extends StrictElement {

    public enum PrimitiveType {
        STRING,
        NUMBER,
        BOOLEAN
    }

    private static final int MAX_INT_STRING_LENGTH = 11;  // "-2147483648" is 11 chars
    private static final int MAX_LONG_STRING_LENGTH = 20; // "-9223372036854775808" is 20 chars
    private static final int MAX_DIAGNOSTIC_ECHO_LENGTH = 32;

    private final String rawValue;
    private final PrimitiveType type;

    public StrictPrimitive(String rawValue, PrimitiveType type) {
        this.rawValue = Objects.requireNonNull(rawValue, "rawValue không được null.");
        this.type = Objects.requireNonNull(type, "type không được null.");
    }

    public StrictPrimitive(boolean value) {
        this(Boolean.toString(value), PrimitiveType.BOOLEAN);
    }

    public PrimitiveType getType() {
        return type;
    }

    public String getRawValue() {
        return rawValue;
    }

    public boolean isString() {
        return type == PrimitiveType.STRING;
    }

    public boolean isNumber() {
        return type == PrimitiveType.NUMBER;
    }

    public boolean isBoolean() {
        return type == PrimitiveType.BOOLEAN;
    }

    public String asString(String fieldName) throws ProtocolSyntaxException {
        if (type != PrimitiveType.STRING) {
            throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST,
                    "Trường '" + fieldName + "' phải là chuỗi (String), nhưng nhận được kiểu: " + type);
        }
        return rawValue;
    }

    public boolean asBoolean(String fieldName) throws ProtocolSyntaxException {
        if (type != PrimitiveType.BOOLEAN) {
            throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST,
                    "Trường '" + fieldName + "' phải là giá trị logic (Boolean), nhưng nhận được kiểu: " + type);
        }
        return Boolean.parseBoolean(rawValue);
    }

    public int asInt(String fieldName) throws ProtocolSyntaxException {
        if (type != PrimitiveType.NUMBER) {
            throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST,
                    "Trường '" + fieldName + "' phải là số nguyên (Integer), nhưng nhận được kiểu: " + type);
        }
        // Reject fractions and exponent notation for integer fields
        if (rawValue.contains(".") || rawValue.contains("e") || rawValue.contains("E")) {
            throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST,
                    "Trường '" + fieldName + "' không được chứa phần thập phân hoặc số mũ khi yêu cầu số nguyên: " + cap(rawValue));
        }

        // Fast lexical/length rejection before BigInteger allocation
        int len = rawValue.length();
        if (len > MAX_INT_STRING_LENGTH) {
            throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST,
                    "Trường '" + fieldName + "' bị tràn số nguyên 32-bit (integer overflow): " + cap(rawValue));
        }

        try {
            BigInteger bi = new BigInteger(rawValue);
            if (bi.compareTo(BigInteger.valueOf(Integer.MIN_VALUE)) < 0 || bi.compareTo(BigInteger.valueOf(Integer.MAX_VALUE)) > 0) {
                throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST,
                        "Trường '" + fieldName + "' bị tràn số nguyên 32-bit (integer overflow): " + cap(rawValue));
            }
            return bi.intValue();
        } catch (NumberFormatException e) {
            throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST,
                    "Trường '" + fieldName + "' không phải số nguyên hợp lệ: " + cap(rawValue));
        }
    }

    public long asLong(String fieldName) throws ProtocolSyntaxException {
        if (type != PrimitiveType.NUMBER) {
            throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST,
                    "Trường '" + fieldName + "' phải là số nguyên dài (Long), nhưng nhận được kiểu: " + type);
        }
        // Reject fractions and exponent notation for long integer fields
        if (rawValue.contains(".") || rawValue.contains("e") || rawValue.contains("E")) {
            throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST,
                    "Trường '" + fieldName + "' không được chứa phần thập phân hoặc số mũ khi yêu cầu số nguyên: " + cap(rawValue));
        }

        // Fast lexical/length rejection before BigInteger allocation
        int len = rawValue.length();
        if (len > MAX_LONG_STRING_LENGTH) {
            throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST,
                    "Trường '" + fieldName + "' bị tràn số nguyên 64-bit (long overflow): " + cap(rawValue));
        }

        try {
            BigInteger bi = new BigInteger(rawValue);
            if (bi.compareTo(BigInteger.valueOf(Long.MIN_VALUE)) < 0 || bi.compareTo(BigInteger.valueOf(Long.MAX_VALUE)) > 0) {
                throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST,
                        "Trường '" + fieldName + "' bị tràn số nguyên 64-bit (long overflow): " + cap(rawValue));
            }
            return bi.longValue();
        } catch (NumberFormatException e) {
            throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST,
                    "Trường '" + fieldName + "' không phải số nguyên hợp lệ: " + cap(rawValue));
        }
    }

    public double asDouble(String fieldName) throws ProtocolSyntaxException {
        if (type != PrimitiveType.NUMBER) {
            throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST,
                    "Trường '" + fieldName + "' phải là số thực (Double), nhưng nhận được kiểu: " + type);
        }
        if (rawValue.length() > 64) {
            throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST,
                    "Trường '" + fieldName + "' chứa số có độ dài vượt quá giới hạn: " + cap(rawValue));
        }
        try {
            double d = Double.parseDouble(rawValue);
            if (!Double.isFinite(d)) {
                throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST,
                        "Trường '" + fieldName + "' phải là số hữu hạn (finite), không được NaN hoặc Infinity: " + cap(rawValue));
            }
            return d;
        } catch (NumberFormatException e) {
            throw new ProtocolSyntaxException(ErrorCode.BAD_REQUEST,
                    "Trường '" + fieldName + "' không phải số thực hợp lệ: " + cap(rawValue));
        }
    }

    private static String cap(String text) {
        if (text == null) return "null";
        if (text.length() <= MAX_DIAGNOSTIC_ECHO_LENGTH) {
            return text;
        }
        return text.substring(0, MAX_DIAGNOSTIC_ECHO_LENGTH) + "... (độ dài " + text.length() + ")";
    }

    @Override
    public String toString() {
        return rawValue;
    }
}
