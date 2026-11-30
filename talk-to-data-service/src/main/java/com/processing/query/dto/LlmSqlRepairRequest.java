package com.processing.query.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Request payload for LLM SQL error repair and self-correction.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LlmSqlRepairRequest {
    private String question;
    private String failedSql;
    private String errorMessage;
    private String schemaDdl;
    private String groundedValues;
    private Integer maxTokens;
}
