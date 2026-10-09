package com.algorithmstudio.protocol.envelope;

import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

/**
 * Standard request envelope for all client-to-server RPCs (PROTOCOL_V1 §3.1).
 *
 * @param <T> typed request payload DTO
 */
public final class RequestEnvelope<T> implements Serializable {

    public static final int PROTOCOL_VERSION = 1;

    private final int version;
    private final String requestId;
    private final String operation;
    private final T payload;

    public RequestEnvelope(int version, String requestId, String operation, T payload) {
        this.version = version;
        this.requestId = Objects.requireNonNull(requestId, "requestId không được null.");
        this.operation = Objects.requireNonNull(operation, "operation không được null.");
        this.payload = Objects.requireNonNull(payload, "payload không được null.");
    }

    public static <T> RequestEnvelope<T> of(String operation, T payload) {
        return new RequestEnvelope<>(PROTOCOL_VERSION, UUID.randomUUID().toString(), operation, payload);
    }

    public static <T> RequestEnvelope<T> of(OperationType op, T payload) {
        return new RequestEnvelope<>(PROTOCOL_VERSION, UUID.randomUUID().toString(), op.name(), payload);
    }

    public static <T> RequestEnvelope<T> of(String requestId, OperationType op, T payload) {
        return new RequestEnvelope<>(PROTOCOL_VERSION, requestId, op.name(), payload);
    }

    public int getVersion() {
        return version;
    }

    public String getRequestId() {
        return requestId;
    }

    public String getOperation() {
        return operation;
    }

    public T getPayload() {
        return payload;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        RequestEnvelope<?> that = (RequestEnvelope<?>) o;
        return version == that.version && requestId.equals(that.requestId) && operation.equals(that.operation) && payload.equals(that.payload);
    }

    @Override
    public int hashCode() {
        return Objects.hash(version, requestId, operation, payload);
    }

    @Override
    public String toString() {
        return "RequestEnvelope{version=" + version + ", requestId='" + requestId + "', operation='" + operation + "', payload=" + payload + '}';
    }
}
