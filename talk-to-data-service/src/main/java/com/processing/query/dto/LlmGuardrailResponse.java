package com.processing.query.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Response payload from Zero-Shot LLM Guardrail Judge.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LlmGuardrailResponse {
    private boolean allowed;
    private String category;
    private String reason;
    private String rejectionMessage;
}
