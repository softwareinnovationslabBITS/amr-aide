package com.analytical.amr.config;

import com.zaxxer.hikari.HikariDataSource;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

class QueryDataSourceConfigurationTest {
    private JdbcTemplate configure(int memoryMb) {
        return new QueryDataSourceConfiguration().queryJdbcTemplate(
                mock(JdbcTemplate.class), true, false, "query_reader", "reader-password",
                "writer-password", "jdbc:postgresql://localhost/test", 5, memoryMb);
    }

    @Test
    void boundsQueryMemoryAndKeepsConnectionsReadOnly() {
        try (HikariDataSource source = (HikariDataSource) configure(64).getDataSource()) {
            assertTrue(source.isReadOnly());
            assertEquals("SET work_mem = '64MB'", source.getConnectionInitSql());
            assertEquals(5, source.getMaximumPoolSize());
        }
    }

    @Test
    void rejectsUnboundedQueryMemory() {
        assertThrows(IllegalStateException.class, () -> configure(0));
        assertThrows(IllegalStateException.class, () -> configure(1024));
    }
}
