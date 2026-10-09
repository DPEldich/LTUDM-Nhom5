package com.algorithmstudio.server.dispatcher;

import com.algorithmstudio.protocol.envelope.RequestEnvelope;
import com.algorithmstudio.protocol.envelope.ResponseEnvelope;
import com.algorithmstudio.server.connection.ConnectionContext;

/**
 * Functional handler for an individual protocol operation.
 */
@FunctionalInterface
public interface OperationHandler {

    /**
     * Executes the operation and produces a response envelope.
     *
     * @param request validated request envelope
     * @param context active connection context
     * @return response envelope
     * @throws Exception on execution failure
     */
    ResponseEnvelope<?> handle(RequestEnvelope<?> request, ConnectionContext context) throws Exception;
}
