package com.analytical.ehr.service;

import com.analytical.ehr.dto.QueryExecutionRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

class QueryExecutionServiceTest {
    private JdbcTemplate jdbcTemplate;
    private QueryExecutionService service;

    @Test
    void injectsQueryReaderWhenWriterIsPrimary() {
        JdbcTemplate writer = mock(JdbcTemplate.class);
        JdbcTemplate reader = mock(JdbcTemplate.class);
        try (var context = new org.springframework.context.annotation.AnnotationConfigApplicationContext()) {
            context.registerBean("jdbcTemplate", JdbcTemplate.class, () -> writer,
                    definition -> definition.setPrimary(true));
            context.registerBean("queryJdbcTemplate", JdbcTemplate.class, () -> reader);
            context.registerBean(QueryExecutionService.class);
            context.refresh();
            org.junit.jupiter.api.Assertions.assertSame(reader,
                    ReflectionTestUtils.getField(context.getBean(QueryExecutionService.class), "jdbcTemplate"));
        }
    }

    @BeforeEach
    void setUp() {
        jdbcTemplate = mock(JdbcTemplate.class);
        service = new QueryExecutionService(jdbcTemplate);
        ReflectionTestUtils.setField(service, "defaultMaxRows", 500);
    }

    @Test
    void rejectsSystemCatalogAndRoleViewsBeforeQuerying() {
        assertRejected("SELECT rolname FROM pg_roles");
        assertRejected("SELECT schemaname FROM pg_catalog.pg_tables");
        assertRejected("SELECT table_name FROM information_schema.tables");
    }

    @Test
    void rejectsStatefulAndUnsafeFunctionsBeforeQuerying() {
        assertRejected("SELECT nextval('sequence_name')");
        assertRejected("SELECT current_setting('server_version')");
        assertRejected("SELECT dblink('connection', 'SELECT 1')");
    }

    @Test
    void rejectsMultipleStatementsBeforeQuerying() {
        assertRejected("SELECT 1; SELECT 2");
    }

    private void assertRejected(String sql) {
        assertThrows(IllegalArgumentException.class, () -> service.execute(
                QueryExecutionRequest.builder().sql(sql).build()));
        verifyNoInteractions(jdbcTemplate);
    }
}
