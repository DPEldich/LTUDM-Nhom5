package com.algorithmstudio.server.persistence.exception;

public final class RepositoryConflictException extends PersistenceException {
    public RepositoryConflictException(String message) {
        super(message);
    }
}
