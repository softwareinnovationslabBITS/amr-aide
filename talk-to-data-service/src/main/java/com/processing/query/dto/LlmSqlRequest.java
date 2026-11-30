package com.processing.query.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Request payload for LLM SQL generation.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LlmSqlRequest {
    private String question;
    private String schemaDdl;
    private String domain;
    private String previousQuestion;
    private String previousSql;
    private String groundedValues;
    private Integer maxTokens;
}
