package com.analytical.amr.service;

import com.analytical.amr.dto.SchemaColumn;
import com.analytical.amr.dto.SchemaExtras;
import com.analytical.amr.dto.SchemaMetadataResponse;
import com.analytical.amr.dto.SchemaRelationship;
import com.analytical.amr.dto.SchemaTable;
import com.analytical.amr.util.MetadataProvider;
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

    @Qualifier("customMetadataProviderMap")
    private final Map<String, MetadataProvider> metadataProviderMap;

    @Value("${schema.metadata.schema-name:public}")
    private String schemaName;

    /**
     * Fetches schema metadata for the configured schema.
     */
    public SchemaMetadataResponse fetchSchema(boolean includeExtras) {
        String targetSchema = schemaName == null || schemaName.isBlank() ? DEFAULT_SCHEMA : schemaName.trim();
        log.info("Fetching AMR schema metadata for schema: {}", targetSchema);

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
                .domain("SURVEILLANCE")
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
     * Retrieves ground-truth distinct lookup values for common categorical fields.
     */
    public Map<String, List<String>> fetchGroundTruthValues() {
        Map<String, List<String>> values = new LinkedHashMap<>();
        try {
            values.put("interpretation", List.of("RESISTANT", "SUSCEPTIBLE", "INTERMEDIATE"));
            values.put("drug_names", jdbcTemplate.queryForList("SELECT DISTINCT d.name FROM drug d WHERE d.name IS NOT NULL AND EXISTS (SELECT 1 FROM antibiotic_result r JOIN isolate i USING(isolate_id,year) WHERE r.drug_id=d.drug_id AND i.is_active AND NOT i.is_deleted) ORDER BY d.name", String.class));
            values.put("drug_classes", jdbcTemplate.queryForList("SELECT DISTINCT d.drug_class FROM drug d WHERE d.drug_class IS NOT NULL AND EXISTS (SELECT 1 FROM antibiotic_result r JOIN isolate i USING(isolate_id,year) WHERE r.drug_id=d.drug_id AND i.is_active AND NOT i.is_deleted) ORDER BY d.drug_class", String.class));
            values.put("pathogen_species", jdbcTemplate.queryForList("SELECT DISTINCT d.species FROM pathogen d WHERE d.species IS NOT NULL AND EXISTS (SELECT 1 FROM isolate i WHERE i.pathogen_id=d.pathogen_id AND i.is_active AND NOT i.is_deleted) ORDER BY d.species", String.class));
            values.put("pathogen_genera", jdbcTemplate.queryForList("SELECT DISTINCT d.genus FROM pathogen d WHERE d.genus IS NOT NULL AND EXISTS (SELECT 1 FROM isolate i WHERE i.pathogen_id=d.pathogen_id AND i.is_active AND NOT i.is_deleted) ORDER BY d.genus", String.class));
            values.put("pathogen_families", jdbcTemplate.queryForList("SELECT DISTINCT d.family FROM pathogen d WHERE d.family IS NOT NULL AND EXISTS (SELECT 1 FROM isolate i WHERE i.pathogen_id=d.pathogen_id AND i.is_active AND NOT i.is_deleted) ORDER BY d.family", String.class));
            values.put("sources", jdbcTemplate.queryForList("SELECT DISTINCT d.name FROM lu_source d WHERE d.name IS NOT NULL AND EXISTS (SELECT 1 FROM isolate i WHERE i.source_id=d.source_id AND i.is_active AND NOT i.is_deleted) ORDER BY d.name", String.class));
            values.put("specialties", jdbcTemplate.queryForList("SELECT DISTINCT d.name FROM lu_specialty d WHERE d.name IS NOT NULL AND EXISTS (SELECT 1 FROM isolate i WHERE i.specialty_id=d.specialty_id AND i.is_active AND NOT i.is_deleted) ORDER BY d.name", String.class));
            values.put("age_groups", jdbcTemplate.queryForList("SELECT DISTINCT d.age_group FROM age_group d WHERE d.age_group IS NOT NULL AND EXISTS (SELECT 1 FROM isolate i WHERE i.age_group_id=d.age_group_id AND i.is_active AND NOT i.is_deleted) ORDER BY d.age_group", String.class));
            values.put("patient_types", jdbcTemplate.queryForList("SELECT DISTINCT patient_type FROM isolate WHERE is_active AND NOT is_deleted AND patient_type IS NOT NULL ORDER BY patient_type", String.class));
            values.put("genders", jdbcTemplate.queryForList("SELECT DISTINCT gender FROM isolate WHERE is_active AND NOT is_deleted AND gender IS NOT NULL ORDER BY gender", String.class));
            values.put("states", jdbcTemplate.queryForList("SELECT DISTINCT d.name FROM state d WHERE d.name IS NOT NULL AND EXISTS (SELECT 1 FROM isolate i WHERE i.state_id=d.state_id AND i.is_active AND NOT i.is_deleted) ORDER BY d.name", String.class));
            values.put("countries", jdbcTemplate.queryForList("SELECT DISTINCT d.name FROM country d WHERE d.name IS NOT NULL AND EXISTS (SELECT 1 FROM isolate i WHERE i.country_id=d.country_id AND i.is_active AND NOT i.is_deleted) ORDER BY d.name", String.class));
        } catch (Exception e) {
            log.error("Failed to query ground truth values: {}", e.getMessage());
        }
        return values;
    }
}
