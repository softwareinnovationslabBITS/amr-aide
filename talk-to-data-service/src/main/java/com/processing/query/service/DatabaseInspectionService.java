package com.processing.query.service;

import com.processing.query.dto.QueryExecutionRequest;
import com.processing.query.dto.QueryExecutionResponse;
import com.processing.query.dto.SchemaMetadataResponse;
import com.processing.query.dto.SchemaTable;
import com.processing.query.dto.SchemaColumn;
import com.processing.query.model.QueryDomain;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Service providing dynamic schema and database inspection tools for the agent.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class DatabaseInspectionService {

    private final MetadataCache metadataCache;
    private final DomainQueryClient domainQueryClient;

    private static final java.util.regex.Pattern SAFE_IDENTIFIER = java.util.regex.Pattern.compile("^[a-zA-Z_][a-zA-Z0-9_]*$");

    private boolean isSafeIdentifier(String identifier) {
        return identifier != null && SAFE_IDENTIFIER.matcher(identifier.trim()).matches();
    }

    /**
     * Tool: list_tables
     * Returns all table names for the specified domain.
     */
    public List<String> listTables(QueryDomain domain) {
        return metadataCache.get(domain)
                .map(SchemaMetadataResponse::getTables)
                .orElse(List.of())
                .stream()
                .map(SchemaTable::getName)
                .filter(name -> name != null && !name.contains("_p_"))
                .sorted()
                .collect(Collectors.toList());
    }

    /**
     * Tool: describe_table
     * Returns column details and relationships for a table.
     */
    public Map<String, Object> describeTable(QueryDomain domain, String tableName) {
        if (tableName == null || tableName.isBlank()) {
            return Map.of("error", "Table name must not be blank");
        }
        String cleanName = tableName.trim().toLowerCase(Locale.ROOT);
        if (!isSafeIdentifier(cleanName)) {
            return Map.of("error", "Invalid table identifier: " + tableName);
        }
        Optional<SchemaMetadataResponse> metaOpt = metadataCache.get(domain);
        if (metaOpt.isEmpty()) {
            return Map.of("error", "Metadata not available for domain " + domain);
        }

        SchemaMetadataResponse meta = metaOpt.get();
        SchemaTable foundTable = meta.getTables().stream()
                .filter(t -> t.getName().equalsIgnoreCase(cleanName))
                .findFirst()
                .orElse(null);

        if (foundTable == null) {
            return Map.of("error", "Table '" + tableName + "' not found in domain " + domain);
        }

        List<Map<String, Object>> cols = foundTable.getColumns().stream()
                .map(c -> {
                    Map<String, Object> colMap = new LinkedHashMap<>();
                    colMap.put("name", c.getName());
                    colMap.put("type", c.getDataType());
                    colMap.put("primaryKey", c.isPrimaryKey());
                    colMap.put("nullable", c.isNullable());

                    String colName = c.getName().toLowerCase(Locale.ROOT);
                    String dt = c.getDataType() != null ? c.getDataType().toLowerCase(Locale.ROOT) : "";
                    if ((dt.contains("varchar") || dt.contains("char") || dt.contains("text"))
                            && !colName.endsWith("_id") && !colName.contains("description") && !colName.contains("name")) {
                        try {
                            String sampleSql = String.format("SELECT DISTINCT %s FROM %s WHERE %s IS NOT NULL%s LIMIT 6",
                                    c.getName(), foundTable.getName(), c.getName(), activePredicate(domain, foundTable.getName()));
                            QueryExecutionResponse resp = domainQueryClient.execute(domain, QueryExecutionRequest.builder().sql(sampleSql).build());
                            if (resp.getRows() != null && resp.getRows().size() <= 5) {
                                List<Object> vals = new ArrayList<>();
                                for (Map<String, Object> row : resp.getRows()) {
                                    vals.addAll(row.values());
                                }
                                colMap.put("distinctValues", vals);
                            }
                        } catch (Exception ignored) {}
                    }
                    return colMap;
                })
                .collect(Collectors.toList());

        List<String> relationships = new ArrayList<>();
        if (meta.getRelationships() != null) {
            meta.getRelationships().stream()
                    .filter(r -> (r.getTable() != null && r.getTable().equalsIgnoreCase(cleanName))
                              || (r.getReferencedTable() != null && r.getReferencedTable().equalsIgnoreCase(cleanName)))
                    .forEach(r -> relationships.add(String.format("%s.%s -> %s.%s",
                            r.getTable(), r.getColumn(), r.getReferencedTable(), r.getReferencedColumn())));
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("table", foundTable.getName());
        result.put("columns", cols);
        if (!relationships.isEmpty()) {
            result.put("relationships", relationships);
        }
        return result;
    }

    /**
     * Tool: get_unique_values
     * Returns distinct values for a column, with optional prefix filtering.
     */
    public Map<String, Object> getUniqueValues(QueryDomain domain, String tableName, String columnName, String prefixFilter, int limit) {
        if (tableName == null || columnName == null || tableName.isBlank() || columnName.isBlank()) {
            return Map.of("error", "Table and column must not be blank");
        }

        String cleanTable = tableName.trim();
        String cleanCol = columnName.trim();
        if (!isSafeIdentifier(cleanTable) || !isSafeIdentifier(cleanCol)) {
            return Map.of("error", "Invalid table or column identifier");
        }

        boolean valid = metadataCache.get(domain)
                .map(meta -> meta.getTables().stream()
                        .filter(t -> t.getName().equalsIgnoreCase(cleanTable))
                        .flatMap(t -> t.getColumns().stream())
                        .anyMatch(c -> c.getName().equalsIgnoreCase(cleanCol)))
                .orElse(false);

        if (!valid) {
            return Map.of("error", "Column '" + cleanCol + "' does not exist on table '" + cleanTable + "'");
        }

        int safeLimit = Math.min(Math.max(limit, 1), 50);
        String sql;
        if (prefixFilter != null && !prefixFilter.isBlank()) {
            String escapedPrefix = prefixFilter.replace("\\", "\\\\")
                    .replace("%", "\\%").replace("_", "\\_").replace("'", "''").trim();
            sql = String.format("SELECT DISTINCT %s FROM %s WHERE %s IS NOT NULL%s AND CAST(%s AS TEXT) ILIKE '%s%%' ORDER BY %s LIMIT %d",
                    cleanCol, cleanTable, cleanCol, activePredicate(domain, cleanTable), cleanCol, escapedPrefix, cleanCol, safeLimit + 1);
        } else {
            sql = String.format("SELECT DISTINCT %s FROM %s WHERE %s IS NOT NULL%s ORDER BY %s LIMIT %d",
                    cleanCol, cleanTable, cleanCol, activePredicate(domain, cleanTable), cleanCol, safeLimit + 1);
        }

        try {
            QueryExecutionResponse resp = domainQueryClient.execute(domain, QueryExecutionRequest.builder().sql(sql).build());
            List<Object> values = new ArrayList<>();
            if (resp.getRows() != null) {
                for (Map<String, Object> row : resp.getRows()) {
                    values.addAll(row.values());
                }
            }

            String matchNote = null;
            if (values.isEmpty() && prefixFilter != null && !prefixFilter.isBlank()) {
                String tokenPredicate = Arrays.stream(prefixFilter.split("[^\\p{L}\\p{N}]+"))
                        .filter(token -> !token.isBlank()).distinct().limit(6)
                        .map(token -> String.format("CAST(%s AS TEXT) ILIKE '%%%s%%'", cleanCol, token))
                        .collect(Collectors.joining(" AND "));
                String candidateSql = String.format(
                        "SELECT DISTINCT %s FROM %s WHERE %s IS NOT NULL%s%s ORDER BY %s LIMIT %d",
                        cleanCol, cleanTable, cleanCol, activePredicate(domain, cleanTable),
                        tokenPredicate.isEmpty() ? "" : " AND " + tokenPredicate, cleanCol, safeLimit + 1);
                QueryExecutionResponse candidates = domainQueryClient.execute(domain,
                        QueryExecutionRequest.builder().sql(candidateSql).build());
                if (candidates.getRows() != null) {
                    for (Map<String, Object> row : candidates.getRows()) {
                        values.addAll(row.values());
                    }
                }
                matchNote = "No literal prefix matches. Candidate values contain the search tokens; verify the intended canonical name.";
            }

            boolean truncated = values.size() > safeLimit;
            if (truncated) values = new ArrayList<>(values.subList(0, safeLimit));
            Map<String, Object> res = new LinkedHashMap<>();
            res.put("table", tableName);
            res.put("column", columnName);
            res.put("uniqueValues", values);
            res.put("count", values.size());
            res.put("limit", safeLimit);
            res.put("truncated", truncated);
            res.put("scope", prefixFilter == null || prefixFilter.isBlank() ? "unfiltered" : "name-search");
            if (prefixFilter != null && !prefixFilter.isBlank()) res.put("prefix", prefixFilter);
            res.put("guidance", "A bounded list is not the entire column. Search each requested name with a prefix before concluding it is absent.");
            if (matchNote != null) {
                res.put("note", matchNote);
            }
            return res;
        } catch (Exception e) {
            log.warn("Failed to get unique values for {}.{}: {}", tableName, columnName, e.getMessage());
            return Map.of("error", "Failed to query unique values: " + e.getMessage());
        }
    }

    /**
     * Tool: sample_rows
     * Returns 1-5 sample data rows from a table.
     */
    public Map<String, Object> sampleRows(QueryDomain domain, String tableName, int limit) {
        if (tableName == null || tableName.isBlank()) {
            return Map.of("error", "Table name must not be blank");
        }
        String cleanTable = tableName.trim();
        if (!isSafeIdentifier(cleanTable)) {
            return Map.of("error", "Invalid table identifier: " + tableName);
        }
        SchemaTable table = metadataCache.get(domain)
                .map(meta -> meta.getTables().stream()
                        .filter(candidate -> candidate.getName().equalsIgnoreCase(cleanTable))
                        .findFirst()
                        .orElse(null))
                .orElse(null);

        if (table == null) {
            return Map.of("error", "Table '" + cleanTable + "' does not exist in domain " + domain);
        }
        List<String> columns = table.getColumns() == null ? List.of() : table.getColumns().stream()
                .map(SchemaColumn::getName)
                .filter(this::isSafeIdentifier)
                .toList();
        if (columns.isEmpty()) {
            return Map.of("error", "No safe columns are available to sample from table '" + cleanTable + "'");
        }

        int safeLimit = Math.min(Math.max(limit, 1), 5);
        String selectedColumns = columns.stream().map(name -> "\"" + name + "\"").collect(Collectors.joining(", "));
        String activeFilter = activePredicate(domain, cleanTable);
        String where = activeFilter.isBlank() ? "" : " WHERE " + activeFilter.trim().substring("AND ".length());
        String sql = String.format("SELECT %s FROM %s%s LIMIT %d", selectedColumns, cleanTable, where, safeLimit);
        try {
            QueryExecutionResponse resp = domainQueryClient.execute(domain, QueryExecutionRequest.builder().sql(sql).build());
            Map<String, Object> res = new LinkedHashMap<>();
            res.put("table", cleanTable);
            res.put("sampleRows", resp.getRows());
            return res;
        } catch (Exception e) {
            log.warn("Failed to fetch sample rows for {}: {}", cleanTable, e.getMessage());
            return Map.of("error", "Failed to query sample rows: " + e.getMessage());
        }
    }


    private String activePredicate(QueryDomain domain, String tableName) {
        boolean hasActiveColumn = metadataCache.get(domain)
                .map(meta -> meta.getTables().stream()
                        .filter(table -> table.getName().equalsIgnoreCase(tableName))
                        .flatMap(table -> table.getColumns().stream())
                        .anyMatch(column -> "is_active".equalsIgnoreCase(column.getName())))
                .orElse(false);
        return hasActiveColumn ? " AND is_active = TRUE" : "";
    }

    /**
     * Dynamically samples low-cardinality values for text columns to document the schema DDL.
     */
    public void enrichDomainMetadata(QueryDomain domain) {
        Optional<SchemaMetadataResponse> metaOpt = metadataCache.get(domain);
        if (metaOpt.isEmpty() || metaOpt.get().getTables() == null) {
            return;
        }
        for (SchemaTable table : metaOpt.get().getTables()) {
            if (table.getColumns() == null || !isSafeIdentifier(table.getName())) continue;
            for (SchemaColumn col : table.getColumns()) {
                if (col.getSampleValues() != null || !isSafeIdentifier(col.getName())) continue;
                String colName = col.getName().toLowerCase(Locale.ROOT);
                String dt = col.getDataType() != null ? col.getDataType().toLowerCase(Locale.ROOT) : "";
                if ((dt.contains("varchar") || dt.contains("char") || dt.contains("text"))
                        && !colName.endsWith("_id") && !colName.contains("description") && !colName.contains("name") && !colName.contains("notes")) {
                    try {
                        String sampleSql = String.format("SELECT DISTINCT %s FROM %s WHERE %s IS NOT NULL%s LIMIT 12",
                                col.getName(), table.getName(), col.getName(), activePredicate(domain, table.getName()));
                        QueryExecutionResponse resp = domainQueryClient.execute(domain, QueryExecutionRequest.builder().sql(sampleSql).build());
                        if (resp.getRows() != null && resp.getRows().size() <= 10 && !resp.getRows().isEmpty()) {
                            List<String> vals = new ArrayList<>();
                            for (Map<String, Object> row : resp.getRows()) {
                                row.values().forEach(v -> vals.add(String.valueOf(v)));
                            }
                            col.setSampleValues(vals);
                        }
                    } catch (Exception ignored) {}
                }
            }
        }
    }
}

