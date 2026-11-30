package com.analytical.amr.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

/**
 * Response payload for executed read-only SQL queries.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class QueryExecutionResponse {
    private List<String> columns;
    private List<Map<String, Object>> rows;
    private int rowCount;
    private long elapsedMs;
    private String warning;
}
