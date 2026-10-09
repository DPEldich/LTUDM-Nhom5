package com.algorithmstudio.server.persistence.exception;

import com.algorithmstudio.protocol.error.ErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.*;

public class SqlStateClassifierTest {

    @Test
    @DisplayName("Classify standard PostgreSQL SQLState codes safely")
    void testSqlStateClassification() {
        assertEquals(ErrorCode.CONFLICT, SqlStateClassifier.classify(new SQLException("err", "23505")));
        assertEquals(ErrorCode.NOT_FOUND, SqlStateClassifier.classify(new SQLException("err", "23503")));
        assertEquals(ErrorCode.VALIDATION_FAILED, SqlStateClassifier.classify(new SQLException("err", "23514")));
        assertEquals(ErrorCode.FORBIDDEN, SqlStateClassifier.classify(new SQLException("err", "42501")));
        assertEquals(ErrorCode.TIMEOUT, SqlStateClassifier.classify(new SQLException("err", "57014")));
        assertEquals(ErrorCode.DATABASE_UNAVAILABLE, SqlStateClassifier.classify(new SQLException("err", "08001")));
        assertEquals(ErrorCode.DATABASE_UNAVAILABLE, SqlStateClassifier.classify(new SQLException("err", "57P01")));
        assertEquals(ErrorCode.DATABASE_UNAVAILABLE, SqlStateClassifier.classify(new java.sql.SQLTransientConnectionException("pool timeout")));
        assertEquals(ErrorCode.DATABASE_UNAVAILABLE, SqlStateClassifier.classify(new SQLException("hikari wrapper", new SQLException("refused", "08001"))));
        assertEquals(ErrorCode.CONFLICT, SqlStateClassifier.classify(new SQLException("hikari wrapper", new SQLException("dup", "23505"))));
        assertEquals(ErrorCode.INTERNAL_ERROR, SqlStateClassifier.classify(new SQLException("err", "99999")));
        assertEquals(ErrorCode.INTERNAL_ERROR, SqlStateClassifier.classify(null));
    }

    @Test
    @DisplayName("safeMessage does not leak raw SQL query or table details")
    void testSafeMessageDoesNotLeak() {
        SQLException ex = new SQLException("SELECT * FROM secret_table WHERE pass='123' failed", "23505");
        String safeMsg = SqlStateClassifier.safeMessage(ex);

        assertFalse(safeMsg.contains("secret_table"));
        assertFalse(safeMsg.contains("pass='123'"));
        assertTrue(safeMsg.contains("xung đột"));
    }
}
