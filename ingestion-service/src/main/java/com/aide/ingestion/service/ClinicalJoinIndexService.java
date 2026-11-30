package com.aide.ingestion.service;

import com.aide.ingestion.reader.ClinicalArchiveCatalog;
import com.aide.ingestion.reader.CsvParsing;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;

import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.io.File;
import java.io.FileReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Streams selected clinical CSV tables into PostgreSQL join staging. */
@Service
@RequiredArgsConstructor
public class ClinicalJoinIndexService {
    private static final int INSERT_BATCH_SIZE = 500;
    private static final TypeReference<LinkedHashMap<String, String>> ROW_TYPE =
            new TypeReference<>() {};

    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    public void clear(String jobId) {
        jdbcTemplate.update("DELETE FROM ingestion_join_stage WHERE job_id = ?", jobId);
    }

    public void build(
            String jobId,
            String domain,
            String relation,
            File file,
            List<String> relatedKeys,
            Map<String, ?> settings) {
        if (file == null) return;
        jdbcTemplate.update(
                "DELETE FROM ingestion_join_stage WHERE job_id = ? AND relation = ?",
                jobId,
                relation);
        List<Map<String, Object>> batch = new ArrayList<>(INSERT_BATCH_SIZE);
        try (Reader reader = new FileReader(file, StandardCharsets.UTF_8);
                CSVParser parser = CsvParsing.format(file, settings).parse(reader)) {
            List<String> headers = CsvParsing.headers(parser);
            List<String> keys = relatedKeys;
            if (keys == null || keys.isEmpty()) {
                throw new IllegalArgumentException(
                        "Clinical relation " + relation + " has no configured join key");
            }
            for (CSVRecord record : parser) {
                Map<String, String> row = new LinkedHashMap<>();
                for (int column = 0; column < headers.size(); column++)
                    row.put(headers.get(column), CsvParsing.value(record, column));
                String key = ClinicalArchiveCatalog.stagingKey(row, keys);
                if (key == null) continue;
                Map<String, Object> staged = new LinkedHashMap<>();
                staged.put("jobId", jobId);
                staged.put("relation", relation);
                staged.put("joinKey", key);
                staged.put("ordinal", record.getRecordNumber());
                staged.put("payload", objectMapper.writeValueAsString(row));
                batch.add(staged);
                if (batch.size() >= INSERT_BATCH_SIZE) insert(batch);
            }
            insert(batch);
        } catch (Exception exception) {
            jdbcTemplate.update(
                    "DELETE FROM ingestion_join_stage WHERE job_id = ? AND relation = ?",
                    jobId,
                    relation);
            throw new IllegalStateException(
                    "Could not build bounded clinical join index for " + relation, exception);
        }
    }

    public static Map<String, String> resolveUniqueRows(
            String relation, List<String> payloads, ObjectMapper objectMapper) {
        List<Map<String, String>> rows =
                payloads.stream()
                        .<Map<String, String>>map(
                                payload -> {
                                    try {
                                        return objectMapper.readValue(payload, ROW_TYPE);
                                    } catch (Exception exception) {
                                        throw new IllegalArgumentException(
                                                "Could not read clinical relation "
                                                        + relation
                                                        + " row",
                                                exception);
                                    }
                                })
                        .toList();
        if (rows.isEmpty()) return Map.of();
        if (rows.size() == 1) return rows.get(0);

        Map<String, String> first = rows.get(0);
        java.util.Set<String> allFields = new java.util.LinkedHashSet<>();
        rows.forEach(row -> allFields.addAll(row.keySet()));
        java.util.Set<String> varyingTemporalFields =
                allFields.stream()
                        .filter(ClinicalJoinIndexService::isTemporalField)
                        .filter(
                                field ->
                                        rows.stream().map(row -> row.get(field)).distinct().count()
                                                > 1)
                        .collect(java.util.stream.Collectors.toSet());
        boolean sameNonTemporalValues =
                rows.stream()
                        .allMatch(
                                row -> {
                                    Map<String, String> semanticValues = new LinkedHashMap<>(row);
                                    varyingTemporalFields.forEach(semanticValues::remove);
                                    Map<String, String> firstSemanticValues =
                                            new LinkedHashMap<>(first);
                                    varyingTemporalFields.forEach(firstSemanticValues::remove);
                                    return firstSemanticValues.equals(semanticValues);
                                });
        if (sameNonTemporalValues && !varyingTemporalFields.isEmpty()) {
            Map<String, String> resolved = new LinkedHashMap<>(first);
            varyingTemporalFields.forEach(resolved::remove);
            return resolved;
        }
        throw new IllegalArgumentException(
                "Clinical relation "
                        + relation
                        + " has multiple related rows with conflicting mapped values for a"
                        + " ONE-cardinality key. Review the mapping keys or configure an explicit"
                        + " temporal join.");
    }

    private static boolean isTemporalField(String name) {
        String normalized =
                name == null
                        ? ""
                        : name.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9]", "");
        return normalized.contains("time")
                || normalized.contains("date")
                || normalized.contains("timestamp");
    }

    private void insert(List<Map<String, Object>> batch) {
        if (batch.isEmpty()) return;
        jdbcTemplate.batchUpdate(
                "INSERT INTO ingestion_join_stage(job_id, relation, join_key, row_ordinal, payload)"
                    + " VALUES (?, ?, ?, ?, ?::jsonb)",
                batch,
                batch.size(),
                (statement, row) -> {
                    statement.setString(1, (String) row.get("jobId"));
                    statement.setString(2, (String) row.get("relation"));
                    statement.setString(3, (String) row.get("joinKey"));
                    statement.setLong(4, ((Number) row.get("ordinal")).longValue());
                    statement.setString(5, (String) row.get("payload"));
                });
        batch.clear();
    }
}
