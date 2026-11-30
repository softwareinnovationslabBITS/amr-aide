package com.analytical.ehr.config;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import com.zaxxer.hikari.HikariDataSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;

class QueryDataSourceConfigurationTest {
    @Test
    void configuresReadOnlyMemoryAndPoolBounds() {
        QueryDataSourceConfiguration configuration = new QueryDataSourceConfiguration();
        JdbcTemplate template = configuration.queryJdbcTemplate(mock(JdbcTemplate.class), true, false,
                "amr_query_reader", "reader-secret", "writer-secret", "jdbc:postgresql://unused", 100, 64);
        try (HikariDataSource source = (HikariDataSource) template.getDataSource()) {
            assertTrue(source.isReadOnly());
            assertEquals("SET work_mem = '64MB'", source.getConnectionInitSql());
            assertEquals(10, source.getMaximumPoolSize());
        }
    }

    @Test
    void rejectsWorkMemoryOutsideTheConfiguredBounds() {
        QueryDataSourceConfiguration configuration = new QueryDataSourceConfiguration();
        JdbcTemplate writer = mock(JdbcTemplate.class);
        for (int memory : new int[]{3, 257}) {
            assertThrows(IllegalStateException.class, () -> configuration.queryJdbcTemplate(
                    writer, true, false, "amr_query_reader", "reader-secret", "writer-secret",
                    "jdbc:postgresql://unused", 5, memory));
        }
    }
}
