package com.processing.query.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

/**
 * Request payload for LLM summarization.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LlmSummaryRequest {
    private String question;
    private String sql;
    private String domain;
    private List<String> columns;
    private List<Map<String, Object>> rows;
    private Integer maxTokens;
}
