package com.algorithmstudio.server.persistence.exception;

public final class RepositoryNotFoundException extends PersistenceException {
    public RepositoryNotFoundException(String message) {
        super(message);
    }
}
