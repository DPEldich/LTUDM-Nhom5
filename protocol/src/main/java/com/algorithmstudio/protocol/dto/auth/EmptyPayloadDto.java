package com.algorithmstudio.protocol.dto.auth;

import java.io.Serializable;

/**
 * Empty payload {} used by operations requiring no arguments (AUTH_ME, AUTH_LOGOUT).
 */
public final class EmptyPayloadDto implements Serializable {

    public EmptyPayloadDto() {}

    @Override
    public boolean equals(Object obj) {
        return obj instanceof EmptyPayloadDto;
    }

    @Override
    public int hashCode() {
        return EmptyPayloadDto.class.hashCode();
    }

    @Override
    public String toString() {
        return "EmptyPayloadDto{}";
    }
}
