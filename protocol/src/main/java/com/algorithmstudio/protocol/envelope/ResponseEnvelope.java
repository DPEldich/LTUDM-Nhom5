package com.algorithmstudio.protocol.envelope;

import java.io.Serializable;
import java.util.Objects;

/**
 * Standard response envelope for all server-to-client RPC replies (PROTOCOL_V1 §3.2).
 *
 * @param <T> typed response data DTO
 */
public final class ResponseEnvelope<T> implements Serializable {

    public static final int PROTOCOL_VERSION = 1;

    private final int version;
    private final String requestId;
    private final boolean ok;
    private final T data;
    private final ErrorPayload error;

    public ResponseEnvelope(int version, String requestId, boolean ok, T data, ErrorPayload error) {
        this.version = version;
        this.requestId = Objects.requireNonNull(requestId, "requestId không được null.");
        this.ok = ok;
        this.data = data;
        this.error = error;
    }

    public static <T> ResponseEnvelope<T> success(String requestId, T data) {
        return new ResponseEnvelope<>(PROTOCOL_VERSION, requestId, true, Objects.requireNonNull(data, "data không được null khi ok = true."), null);
    }

    public static <T> ResponseEnvelope<T> failure(String requestId, ErrorPayload error) {
        return new ResponseEnvelope<>(PROTOCOL_VERSION, requestId, false, null, Objects.requireNonNull(error, "error không được null khi ok = false."));
    }

    public int getVersion() {
        return version;
    }

    public String getRequestId() {
        return requestId;
    }

    public boolean isOk() {
        return ok;
    }

    public T getData() {
        return data;
    }

    public ErrorPayload getError() {
        return error;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        ResponseEnvelope<?> that = (ResponseEnvelope<?>) o;
        return version == that.version && ok == that.ok && requestId.equals(that.requestId) && Objects.equals(data, that.data) && Objects.equals(error, that.error);
    }

    @Override
    public int hashCode() {
        return Objects.hash(version, requestId, ok, data, error);
    }

    @Override
    public String toString() {
        return "ResponseEnvelope{version=" + version + ", requestId='" + requestId + "', ok=" + ok + ", data=" + data + ", error=" + error + '}';
    }
}
