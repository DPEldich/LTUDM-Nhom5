package com.algorithmstudio.protocol.dto.auth;

import java.io.Serializable;

/**
 * Standard data payload returned by operations confirming success (AUTH_LOGOUT, PASSWORD_CHANGE, DATASET_DELETE).
 */
public final class SuccessResponseDto implements Serializable {

    private final boolean success;

    public SuccessResponseDto() {
        this(true);
    }

    public SuccessResponseDto(boolean success) {
        this.success = success;
    }

    public boolean isSuccess() {
        return success;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        SuccessResponseDto that = (SuccessResponseDto) o;
        return success == that.success;
    }

    @Override
    public int hashCode() {
        return Boolean.hashCode(success);
    }

    @Override
    public String toString() {
        return "SuccessResponseDto{success=" + success + '}';
    }
}
