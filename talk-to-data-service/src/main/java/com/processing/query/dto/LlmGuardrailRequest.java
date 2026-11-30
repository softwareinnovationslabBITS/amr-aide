package com.processing.query.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Request payload for Zero-Shot LLM Guardrail Judge.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LlmGuardrailRequest {
    private String question;
    private String context;
    private String domain;
    private Integer maxTokens;
}
