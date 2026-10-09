package com.algorithmstudio.server.persistence.exception;

public final class RepositoryForbiddenException extends PersistenceException {
    public RepositoryForbiddenException(String message) {
        super(message);
    }
}
