package com.analytical.amr.config;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DatasetVisibilityPolicyInitializerTest {
    @Test
    void createsActiveRowPoliciesForEveryTableWithAnActiveColumn() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.queryForList(anyString(), eq(String.class))).thenReturn(List.of("isolate", "fact\"table"));
        DatasetVisibilityPolicyInitializer initializer = new DatasetVisibilityPolicyInitializer(jdbc, "amr_query_reader");

        initializer.run(null);

        verify(jdbc).execute("ALTER ROLE \"amr_query_reader\" SET row_security = on");
        verify(jdbc).execute("ALTER TABLE \"public\".\"isolate\" ENABLE ROW LEVEL SECURITY");
        verify(jdbc).execute("CREATE POLICY dataset_active_visibility ON \"public\".\"isolate\" FOR SELECT TO \"amr_query_reader\" USING (is_active IS TRUE)");
        verify(jdbc).execute("ALTER TABLE \"public\".\"antibiotic_result\" ENABLE ROW LEVEL SECURITY");
        verify(jdbc).execute("ALTER TABLE \"public\".\"isolate_gene\" ENABLE ROW LEVEL SECURITY");
        for (String table : List.of("antibiotic_result", "isolate_gene")) {
            verify(jdbc).execute("CREATE POLICY dataset_active_visibility ON \"public\".\"" + table
                    + "\" FOR SELECT TO \"amr_query_reader\" USING ((isolate_id, year) IN"
                    + " (SELECT isolate_id, year FROM public.isolate"
                    + " WHERE is_active IS TRUE AND is_deleted IS FALSE))");
        }
        verify(jdbc).execute("ALTER TABLE \"public\".\"fact\"\"table\" ENABLE ROW LEVEL SECURITY");
    }
}
