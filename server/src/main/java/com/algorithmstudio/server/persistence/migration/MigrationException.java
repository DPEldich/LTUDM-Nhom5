package com.algorithmstudio.server.persistence.migration;

import com.algorithmstudio.server.persistence.exception.PersistenceException;

public class MigrationException extends PersistenceException {
    public MigrationException(String message) {
        super(message);
    }

    public MigrationException(String message, Throwable cause) {
        super(message, cause);
    }
}
