package com.aide.ingestion.service;

import com.aide.ingestion.dto.MappingJoinDto;
import com.aide.ingestion.reader.ClinicalArchiveCatalog;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

/** Fetches a bounded source chunk's related keys in one streaming query per relationship. */
@Service
@RequiredArgsConstructor
public class ClinicalJoinBatchLoader {
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;

    @Value("${ingestion.join.max-rows-per-key:2000}")
    private int maxRowsPerKey = 2000;

    @Value("${ingestion.join.lookup-max-bytes:33554432}")
    private long maxBytes = 33554432;

    public static String key(Map<String, String> parent, MappingJoinDto join) {
        return ClinicalArchiveCatalog.stagingKey(parent, join.getDrivingKeys());
    }

    @Transactional(readOnly = true)
    public Map<String, List<Map<String, String>>> load(
            String job, MappingJoinDto join, List<Map<String, String>> parents) {
        String[] keys =
                parents.stream()
                        .map(parent -> key(parent, join))
                        .filter(Objects::nonNull)
                        .distinct()
                        .toArray(String[]::new);
        Map<String, List<Map<String, String>>> rows = new HashMap<>();
        if (keys.length == 0) return rows;
        long[] bytes = {0};
        jdbc.query(
                connection -> {
                    var statement =
                            connection.prepareStatement(
                                    "SELECT join_key,payload::text FROM ingestion_join_stage WHERE"
                                        + " job_id=? AND relation=? AND join_key=ANY(?) ORDER BY"
                                        + " join_key,row_ordinal");
                    statement.setString(1, job);
                    statement.setString(2, join.getRelation());
                    statement.setArray(3, connection.createArrayOf("text", keys));
                    statement.setFetchSize(128);
                    return statement;
                },
                (org.springframework.jdbc.core.RowCallbackHandler)
                        result -> {
                            String payload = result.getString(2);
                            bytes[0] += payload.length() * 2L;
                            if (bytes[0] > maxBytes)
                                throw new IllegalStateException(
                                        "Related source chunk exceeds the join memory budget;"
                                            + " reduce INGESTION_JOIN_LOOKUP_BATCH_ROWS");
                            var matches =
                                    rows.computeIfAbsent(
                                            result.getString(1), ignored -> new ArrayList<>());
                            if (matches.size() >= maxRowsPerKey) return;
                            try {
                                matches.add(
                                        mapper.readValue(
                                                payload,
                                                new TypeReference<
                                                        LinkedHashMap<String, String>>() {}));
                            } catch (java.io.IOException exception) {
                                throw new IllegalStateException(
                                        "Cannot read staged clinical record", exception);
                            }
                        });
        return rows;
    }
}
