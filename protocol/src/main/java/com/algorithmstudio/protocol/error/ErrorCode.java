package com.algorithmstudio.protocol.error;

/**
 * Catalog of standard protocol error codes defined in PROTOCOL_V1 §10.
 */
public enum ErrorCode {
    BAD_REQUEST(false),
    UNSUPPORTED_VERSION(false),
    UNKNOWN_OPERATION(false),
    VALIDATION_FAILED(false),
    UNAUTHENTICATED(false),
    INVALID_CREDENTIALS(false),
    USERNAME_TAKEN(false),
    FORBIDDEN(false),
    NOT_FOUND(false),
    CONFLICT(false),
    RESOURCE_LIMIT(false),
    SERVER_BUSY(true),
    TIMEOUT(true),
    DATABASE_UNAVAILABLE(true),
    INTERNAL_ERROR(false),
    EMAIL_LINK_REQUIRED(false),
    OTP_REQUIRED(false);

    private final boolean defaultRetryable;

    ErrorCode(boolean defaultRetryable) {
        this.defaultRetryable = defaultRetryable;
    }

    public boolean isDefaultRetryable() {
        return defaultRetryable;
    }

    public static ErrorCode validateErrorCode(String code) throws ProtocolSyntaxException {
        if (code == null || code.isBlank()) {
            throw new ProtocolSyntaxException(BAD_REQUEST, "Mã lỗi không được để trống.");
        }
        String trimmed = code.trim();
        for (ErrorCode ec : values()) {
            if (ec.name().equals(trimmed)) {
                return ec;
            }
        }
        throw new ProtocolSyntaxException(BAD_REQUEST, "Mã lỗi không thuộc danh mục mã lỗi chuẩn: '" + code + "'.");
    }

    public static ErrorCode fromString(String code) {
        if (code == null) {
            return BAD_REQUEST;
        }
        for (ErrorCode ec : values()) {
            if (ec.name().equalsIgnoreCase(code.trim())) {
                return ec;
            }
        }
        return BAD_REQUEST;
    }
}
