package com.analytical.ehr.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/** Applies database-enforced active-dataset visibility to all query-reader scans. */
@Component
@Slf4j
public class DatasetVisibilityPolicyInitializer implements ApplicationRunner {
    private static final Pattern SAFE_ROLE = Pattern.compile("[a-z][a-z0-9_]*");
    private final JdbcTemplate jdbcTemplate;
    private final String queryRole;

    public DatasetVisibilityPolicyInitializer(
            @Qualifier("jdbcTemplate") JdbcTemplate jdbcTemplate,
            @Value("${query.readonly.username:amr_query_reader}") String queryRole) {
        this.jdbcTemplate = jdbcTemplate;
        this.queryRole = queryRole;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!SAFE_ROLE.matcher(queryRole).matches()) {
            throw new IllegalStateException("Read-only query role name is invalid");
        }
        List<String> tables = jdbcTemplate.queryForList("""
                SELECT c.relname
                FROM pg_class c
                JOIN pg_namespace n ON n.oid = c.relnamespace
                WHERE n.nspname = 'public'
                  AND c.relkind IN ('r', 'p')
                  AND EXISTS (
                    SELECT 1 FROM pg_attribute a
                    WHERE a.attrelid = c.oid AND a.attname = 'is_active'
                      AND a.attnum > 0 AND NOT a.attisdropped
                  )
                ORDER BY c.relname
                """, String.class);
        jdbcTemplate.execute("ALTER ROLE \"" + queryRole + "\" SET row_security = on");
        for (String table : tables) {
            applyPolicy(table, "is_active IS TRUE");
        }
        Map<String, String> dimensions = Map.of("dim_patient", "patient_id",
                "dim_organism", "organism_id", "dim_antibiotic", "antibiotic_id");
        dimensions.forEach((table, column) -> applyPolicy(table, column
                + " IN (SELECT " + column + " FROM public.fact_amr WHERE is_active IS TRUE)"));
        log.info("Applied active-dataset row security for queryRole={} tables={} dimensions={}",
                queryRole, tables.size(), dimensions.size());
    }

    private void applyPolicy(String table, String predicate) {
        String relation = "\"public\".\"" + table.replace("\"", "\"\"") + "\"";
        jdbcTemplate.execute("ALTER TABLE " + relation + " ENABLE ROW LEVEL SECURITY");
        jdbcTemplate.execute("DROP POLICY IF EXISTS dataset_active_visibility ON " + relation);
        jdbcTemplate.execute("CREATE POLICY dataset_active_visibility ON " + relation
                + " FOR SELECT TO \"" + queryRole + "\" USING (" + predicate + ")");
    }
}
