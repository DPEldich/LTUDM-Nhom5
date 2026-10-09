package com.algorithmstudio.protocol.error;

/**
 * Exception thrown when transport framing fails.
 * Framing errors result in immediate socket closure without attempting
 * to parse or send an application error response.
 */
public class FramingException extends ProtocolException {

    public enum FramingErrorType {
        CLEAN_EOF,
        TRUNCATED_HEADER,
        INVALID_LENGTH,
        FRAME_TOO_LARGE,
        TRUNCATED_BODY
    }

    private final FramingErrorType errorType;
    private final int specifiedLength;
    private final int maxLimit;

    public FramingException(FramingErrorType errorType, String message) {
        this(errorType, message, -1, -1);
    }

    public FramingException(FramingErrorType errorType, String message, int specifiedLength, int maxLimit) {
        super(message);
        this.errorType = errorType;
        this.specifiedLength = specifiedLength;
        this.maxLimit = maxLimit;
    }

    public FramingErrorType getErrorType() {
        return errorType;
    }

    public int getSpecifiedLength() {
        return specifiedLength;
    }

    public int getMaxLimit() {
        return maxLimit;
    }

    public static FramingException cleanEof() {
        return new FramingException(FramingErrorType.CLEAN_EOF, "Kết nối đã đóng một cách bình thường (clean EOF).");
    }

    public static FramingException truncatedHeader(int bytesRead) {
        return new FramingException(FramingErrorType.TRUNCATED_HEADER,
                "Header độ dài khung tin bị cắt ngắn (đọc được " + bytesRead + "/4 bytes trước khi EOF).");
    }

    public static FramingException invalidLength(int length) {
        return new FramingException(FramingErrorType.INVALID_LENGTH,
                "Độ dài khung tin không hợp lệ: " + length + " (phải > 0).", length, -1);
    }

    public static FramingException frameTooLarge(int length, int maxLimit) {
        return new FramingException(FramingErrorType.FRAME_TOO_LARGE,
                "Kích thước khung tin vượt giới hạn tối đa: " + length + " > " + maxLimit + " bytes.", length, maxLimit);
    }

    public static FramingException truncatedBody(int bytesRead, int expectedLength) {
        return new FramingException(FramingErrorType.TRUNCATED_BODY,
                "Thân khung tin bị cắt ngắn (đọc được " + bytesRead + "/" + expectedLength + " bytes trước khi EOF).",
                expectedLength, -1);
    }
}
