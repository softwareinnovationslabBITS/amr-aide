package com.analytical.ehr.service;

import com.analytical.ehr.dto.SchemaColumn;
import com.analytical.ehr.dto.SchemaExtras;
import com.analytical.ehr.dto.SchemaMetadataResponse;
import com.analytical.ehr.dto.SchemaRelationship;
import com.analytical.ehr.dto.SchemaTable;
import com.analytical.ehr.util.MetadataProvider;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class SchemaMetadataService {

    private static final String DEFAULT_SCHEMA = "public";

    private final JdbcTemplate jdbcTemplate;

    @Qualifier("ehrMetadataProviderMap")
    private final Map<String, MetadataProvider> metadataProviderMap;

    @Value("${schema.metadata.schema-name:public}")
    private String schemaName;

    /**
     * Fetches schema metadata for the configured schema.
     */
    public SchemaMetadataResponse fetchSchema(boolean includeExtras) {
        String targetSchema = schemaName == null || schemaName.isBlank() ? DEFAULT_SCHEMA : schemaName.trim();
        log.info("Fetching EHR schema metadata for schema: {}", targetSchema);

        Map<String, String> tableTypes = loadTableTypes(targetSchema);
        Map<String, Set<String>> primaryKeys = loadPrimaryKeys(targetSchema);
        Map<String, SchemaTable> tableMap = new LinkedHashMap<>();

        String columnSql = """
            select c.table_name,
                   c.column_name,
                   c.data_type,
                   c.is_nullable
            from information_schema.columns c
            where c.table_schema = ?
            order by c.table_name, c.ordinal_position
            """;

        jdbcTemplate.query(columnSql, rs -> {
            String tableName = rs.getString("table_name");
            String columnName = rs.getString("column_name");
            String dataType = rs.getString("data_type");
            String nullableValue = rs.getString("is_nullable");
            boolean nullable = "YES".equalsIgnoreCase(nullableValue);
            boolean primaryKey = primaryKeys.getOrDefault(tableName, Set.of()).contains(columnName);

            SchemaTable table = tableMap.computeIfAbsent(tableName, name -> SchemaTable.builder()
                    .name(name)
                    .type(tableTypes.getOrDefault(name, "BASE TABLE"))
                    .columns(new ArrayList<>())
                    .build());

            table.getColumns().add(SchemaColumn.builder()
                    .name(columnName)
                    .dataType(dataType)
                    .nullable(nullable)
                    .primaryKey(primaryKey)
                    .build());
        }, targetSchema);

        List<SchemaRelationship> relationships = loadRelationships(targetSchema);
        SchemaExtras extras = includeExtras ? buildExtras() : null;

        return SchemaMetadataResponse.builder()
                .domain("CLINICAL")
                .schemaName(targetSchema)
                .tables(new ArrayList<>(tableMap.values()))
                .relationships(relationships)
                .extras(extras)
                .build();
    }

    private Map<String, String> loadTableTypes(String targetSchema) {
        String tableSql = """
            select table_name, table_type
            from information_schema.tables
            where table_schema = ?
            """;
        Map<String, String> tableTypes = new LinkedHashMap<>();
        jdbcTemplate.query(tableSql, rs -> {
            tableTypes.put(rs.getString("table_name"), normalizeTableType(rs.getString("table_type")));
        }, targetSchema);
        return tableTypes;
    }

    private Map<String, Set<String>> loadPrimaryKeys(String targetSchema) {
        String pkSql = """
            select tc.table_name, kcu.column_name
            from information_schema.table_constraints tc
            join information_schema.key_column_usage kcu
              on tc.constraint_name = kcu.constraint_name
             and tc.table_schema = kcu.table_schema
            where tc.constraint_type = 'PRIMARY KEY'
              and tc.table_schema = ?
            """;
        Map<String, Set<String>> primaryKeys = new LinkedHashMap<>();
        jdbcTemplate.query(pkSql, rs -> {
            String tableName = rs.getString("table_name");
            String columnName = rs.getString("column_name");
            primaryKeys.computeIfAbsent(tableName, name -> new TreeSet<>()).add(columnName);
        }, targetSchema);
        return primaryKeys;
    }

    private List<SchemaRelationship> loadRelationships(String targetSchema) {
        String fkSql = """
            select tc.table_name,
                   kcu.column_name,
                   ccu.table_name as foreign_table_name,
                   ccu.column_name as foreign_column_name
            from information_schema.table_constraints tc
            join information_schema.key_column_usage kcu
              on tc.constraint_name = kcu.constraint_name
             and tc.table_schema = kcu.table_schema
            join information_schema.constraint_column_usage ccu
              on ccu.constraint_name = tc.constraint_name
             and ccu.table_schema = tc.table_schema
            where tc.constraint_type = 'FOREIGN KEY'
              and tc.table_schema = ?
            order by tc.table_name
            """;
        List<SchemaRelationship> relationships = new ArrayList<>();
        jdbcTemplate.query(fkSql, rs -> {
            relationships.add(SchemaRelationship.builder()
                    .table(rs.getString("table_name"))
                    .column(rs.getString("column_name"))
                    .referencedTable(rs.getString("foreign_table_name"))
                    .referencedColumn(rs.getString("foreign_column_name"))
                    .build());
        }, targetSchema);
        return relationships;
    }

    private SchemaExtras buildExtras() {
        List<String> metadataTypes = metadataProviderMap == null
                ? List.of()
                : metadataProviderMap.keySet().stream()
                    .filter(Objects::nonNull)
                    .map(String::toLowerCase)
                    .sorted()
                    .collect(Collectors.toList());

        return SchemaExtras.builder()
                .metadataTypes(metadataTypes)
                .build();
    }

    private String normalizeTableType(String tableType) {
        if (tableType == null) {
            return "BASE TABLE";
        }
        String normalized = tableType.trim().toUpperCase(Locale.ROOT);
        return normalized.isBlank() ? "BASE TABLE" : normalized;
    }

    /**
     * Retrieves ground-truth distinct lookup values for EHR domain.
     */
    public Map<String, List<String>> fetchGroundTruthValues() {
        Map<String, List<String>> values = new LinkedHashMap<>();
        try {
            values.put("susceptibility", List.of("Resistant", "Susceptible", "Intermediate"));
            values.put("ward", List.of("ICU", "OP", "IP", "ER"));
            values.put("antibiotic_names", jdbcTemplate.queryForList("SELECT DISTINCT d.antibiotic_name FROM dim_antibiotic d WHERE d.antibiotic_name IS NOT NULL AND EXISTS (SELECT 1 FROM fact_amr f WHERE f.antibiotic_id=d.antibiotic_id AND f.is_active) ORDER BY d.antibiotic_name", String.class));
            values.put("antibiotic_classes", jdbcTemplate.queryForList("SELECT DISTINCT d.antibiotic_class FROM dim_antibiotic d WHERE d.antibiotic_class IS NOT NULL AND EXISTS (SELECT 1 FROM fact_amr f WHERE f.antibiotic_id=d.antibiotic_id AND f.is_active) ORDER BY d.antibiotic_class", String.class));
            values.put("organisms", jdbcTemplate.queryForList("SELECT DISTINCT d.organism_name FROM dim_organism d WHERE d.organism_name IS NOT NULL AND EXISTS (SELECT 1 FROM fact_amr f WHERE f.organism_id=d.organism_id AND f.is_active) ORDER BY d.organism_name", String.class));
            values.put("species", jdbcTemplate.queryForList("SELECT DISTINCT d.species FROM dim_organism d WHERE d.species IS NOT NULL AND EXISTS (SELECT 1 FROM fact_amr f WHERE f.organism_id=d.organism_id AND f.is_active) ORDER BY d.species", String.class));
            values.put("genus", jdbcTemplate.queryForList("SELECT DISTINCT d.genus FROM dim_organism d WHERE d.genus IS NOT NULL AND EXISTS (SELECT 1 FROM fact_amr f WHERE f.organism_id=d.organism_id AND f.is_active) ORDER BY d.genus", String.class));
            values.put("age_groups", jdbcTemplate.queryForList("SELECT DISTINCT d.age_group FROM dim_patient d WHERE d.age_group IS NOT NULL AND EXISTS (SELECT 1 FROM fact_amr f WHERE f.patient_id=d.patient_id AND f.is_active) ORDER BY d.age_group", String.class));
            values.put("genders", jdbcTemplate.queryForList("SELECT DISTINCT d.gender FROM dim_patient d WHERE d.gender IS NOT NULL AND EXISTS (SELECT 1 FROM fact_amr f WHERE f.patient_id=d.patient_id AND f.is_active) ORDER BY d.gender", String.class));
        } catch (Exception e) {
            log.error("Failed to query EHR ground truth values: {}", e.getMessage());
        }
        return values;
    }
}
