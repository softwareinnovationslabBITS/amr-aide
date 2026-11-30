package com.analytical.ehr.service;

import com.analytical.ehr.dto.QueryExecutionRequest;
import com.analytical.ehr.dto.QueryExecutionResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import java.sql.ResultSetMetaData;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@Slf4j
public class QueryExecutionService {

    private final JdbcTemplate jdbcTemplate;

    public QueryExecutionService(@Qualifier("queryJdbcTemplate") JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Value("${query.execution.timeout-seconds:30}")
    private int timeoutSeconds;

    @Value("${query.execution.max-rows:500}")
    private int defaultMaxRows;

    /**
     * Executes a read-only SQL query and returns the rows as a tabular response.
     */
    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    public QueryExecutionResponse execute(QueryExecutionRequest request) {
        if (request == null || request.getSql() == null || request.getSql().isBlank()) {
            throw new IllegalArgumentException("SQL must be provided");
        }

        int requestedMaxRows = request.getMaxRows() != null && request.getMaxRows() > 0
                ? request.getMaxRows()
                : defaultMaxRows;
        int maxRows = Math.min(requestedMaxRows, Math.max(1, defaultMaxRows));

        String sql = ReadOnlySql.validate(request.getSql());
        String limitedSql = enforceLimit(sql, maxRows);

        jdbcTemplate.setQueryTimeout(timeoutSeconds);
        long startedAt = System.currentTimeMillis();

        return jdbcTemplate.query(limitedSql, rs -> {
            ResultSetMetaData meta = rs.getMetaData();
            int columnCount = meta.getColumnCount();
            List<String> columns = new ArrayList<>();
            for (int i = 1; i <= columnCount; i++) {
                columns.add(meta.getColumnLabel(i));
            }

            List<Map<String, Object>> rows = new ArrayList<>();
            boolean truncated = false;
            while (rs.next()) {
                if (rows.size() >= maxRows) {
                    truncated = true;
                    break;
                }
                Map<String, Object> row = new LinkedHashMap<>();
                for (int i = 1; i <= columnCount; i++) {
                    row.put(columns.get(i - 1), rs.getObject(i));
                }
                rows.add(row);
            }

            long elapsedMs = System.currentTimeMillis() - startedAt;
            String warning = truncated ? "Results truncated to maxRows=" + maxRows : null;

            return QueryExecutionResponse.builder()
                    .columns(columns)
                    .rows(rows)
                    .rowCount(rows.size())
                    .elapsedMs(elapsedMs)
                    .warning(warning)
                    .build();
        });
    }

    private String enforceLimit(String sql, int maxRows) {
        return "SELECT * FROM (" + sql + ") AS bounded_query LIMIT " + maxRows;
    }
}
