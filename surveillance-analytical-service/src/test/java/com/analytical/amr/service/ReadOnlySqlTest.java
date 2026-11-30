package com.analytical.amr.service;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ReadOnlySqlTest {
    @Test
    void doesNotMistakeAliasesOrLiteralTextForStatements() {
        String sql = "SELECT do.species, 'drop; update pg_roles' AS label FROM dim_organism do -- delete\n";
        String parsed = ReadOnlySql.validate(sql);
        assertTrue(parsed.contains("do.species"));
        assertTrue(parsed.contains("'drop; update pg_roles'"));
        assertFalse(parsed.contains("-- delete"));
        assertDoesNotThrow(() -> ReadOnlySql.validate("WITH counts AS (SELECT COUNT(*) AS total FROM fact_amr) SELECT total FROM counts;"));
    }

    @Test
    void rejectsWritesAndMultipleStatementsIncludingNestedQueries() {
        for (String sql : new String[]{"DELETE FROM fact_amr", "SELECT 1; DELETE FROM fact_amr",
                "WITH removed AS (DELETE FROM fact_amr RETURNING id) SELECT id FROM removed",
                "SELECT id INTO copied FROM fact_amr", "SELECT id FROM fact_amr FOR UPDATE",
                "SELECT id FROM (SELECT id INTO copied FROM fact_amr) records"}) {
            assertThrows(IllegalArgumentException.class, () -> ReadOnlySql.validate(sql), sql);
        }
    }

    @Test
    void rejectsUnsafeFunctionsAndCatalogAccessInNestedQueries() {
        for (String sql : new String[]{"SELECT pg_sleep(1)", "SELECT pg_catalog.nextval('seq')",
                "SELECT nextval('seq')", "SELECT \"pg_sleep\"(1)",
                "WITH secrets AS (SELECT rolname FROM pg_roles) SELECT rolname FROM secrets",
                "SELECT name FROM information_schema.tables", "SELECT name FROM \"pg_catalog\".\"pg_roles\""}) {
            assertThrows(IllegalArgumentException.class, () -> ReadOnlySql.validate(sql), sql);
        }
    }
}
