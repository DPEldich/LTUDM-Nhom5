package com.algorithmstudio.server.compute;

/**
 * Exception thrown when the server compute queue is saturated.
 */
public class ServerBusyException extends RuntimeException {

    public ServerBusyException(String message) {
        super(message);
    }
}
