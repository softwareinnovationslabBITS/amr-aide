package com.analytical.ehr.config;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.junit.jupiter.api.Assertions.assertThrows;

class DatasetVisibilityPolicyInitializerTest {
    @Test
    void createsActiveRowPoliciesForTablesWithAnActiveColumn() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.queryForList(anyString(), eq(String.class))).thenReturn(List.of("fact_amr"));
        DatasetVisibilityPolicyInitializer initializer = new DatasetVisibilityPolicyInitializer(jdbc, "amr_query_reader");

        initializer.run(null);

        verify(jdbc).execute("ALTER ROLE \"amr_query_reader\" SET row_security = on");
        verify(jdbc).execute("ALTER TABLE \"public\".\"fact_amr\" ENABLE ROW LEVEL SECURITY");
        verify(jdbc).execute("CREATE POLICY dataset_active_visibility ON \"public\".\"fact_amr\" FOR SELECT TO \"amr_query_reader\" USING (is_active IS TRUE)");
        for (String table : List.of("dim_patient", "dim_organism", "dim_antibiotic")) {
            String column = table.substring(4) + "_id";
            verify(jdbc).execute("ALTER TABLE \"public\".\"" + table + "\" ENABLE ROW LEVEL SECURITY");
            verify(jdbc).execute("CREATE POLICY dataset_active_visibility ON \"public\".\"" + table
                    + "\" FOR SELECT TO \"amr_query_reader\" USING (" + column
                    + " IN (SELECT " + column + " FROM public.fact_amr WHERE is_active IS TRUE))");
        }
    }

    @Test
    void rejectsUnsafeRoleNamesBeforeApplyingPolicies() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        DatasetVisibilityPolicyInitializer initializer = new DatasetVisibilityPolicyInitializer(jdbc, "reader\";");
        assertThrows(IllegalStateException.class, () -> initializer.run(null));
    }
}
