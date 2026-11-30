package com.analytical.amr.util;

import java.sql.SQLException;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SqlErrorFeedbackTest {
    @Test
    void wrappedTypeErrorProvidesUsefulRepairFeedbackWithoutSqlOrValues() {
        var feedback = SqlErrorFeedback.from(new RuntimeException("SQL with private value",
                new SQLException("private database detail", "42804")));
        assertTrue(feedback.queryError());
        assertEquals("42804", feedback.sqlState());
        assertTrue(feedback.error().contains("CASE branches"));
        assertFalse(feedback.error().contains("private"));
    }

    @Test
    void unknownFailuresDoNotExposeInternalExceptionMessages() {
        var feedback = SqlErrorFeedback.from(new SQLException("private literal", "22018"));
        assertFalse(feedback.queryError());
        assertEquals("22018", feedback.sqlState());
        assertEquals("Query execution failed.", feedback.error());
    }
}
