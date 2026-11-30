package com.processing.query.dto;

import com.processing.query.model.QueryDomain;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

/**
 * Response payload for NL2SQL queries.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class QueryResponse {
    private QueryDomain domain;
    private String sql;
    private List<String> columns;
    private List<Map<String, Object>> rows;
    private String summary;
    private List<String> warnings;
    private long elapsedMs;
    private String conversationId;
    private ContextInfoDTO contextInfo;
}
