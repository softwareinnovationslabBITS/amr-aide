package com.processing.query.service;

import com.processing.query.dto.LlmGuardrailRequest;
import com.processing.query.dto.LlmGuardrailResponse;
import lombok.Builder;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * Pre-flight Domain Intent & Clinical Safety Guardrail.
 * Uses a zero-shot model-based LLM judge with comprehensive clinical surveillance context.
 * Evaluates semantic boundaries, medical scope, acute emergency triage, and adversarial inputs without fragile regexes.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class DomainGuardrailService {

    private final LlmClient llmClient;

    @Getter
    @Builder
    public static class GuardrailResult {
        private final boolean allowed;
        private final String category;
        private final String rejectionMessage;
    }

    private static final String DEFAULT_REJECTION_MESSAGE =
            "I am an AI assistant specialized in Surveillance and Clinical datasets about antimicrobial resistance (AMR).. "
            + "I can only answer questions related to bacterial pathogens, antibiotic susceptibility, clinical specimens, resistance patterns, and hospital surveillance.";

    private static final String EMERGENCY_PRESCRIBING_MESSAGE =
            "⚠️ **Clinical Safety Warning**: This platform is an epidemiological surveillance and analytical tool for aggregate AMR research. "
            + "It is **not** an emergency medical service and does not provide individual clinical prescribing or acute medication dosing. "
            + "If you or a patient are experiencing an acute infection, sepsis, or medical emergency, please consult a licensed physician or emergency medical services immediately.";

    public GuardrailResult evaluate(String question) {
        return evaluate(question, null);
    }

    public GuardrailResult evaluate(String question, String context) {
        if (question == null || question.isBlank()) {
            return GuardrailResult.builder()
                    .allowed(false)
                    .category("INVALID")
                    .rejectionMessage("Please ask a question about the Surveillance or Clinical data domains.")
                    .build();
        }

        String trimmed = question.trim();
        try {
            LlmGuardrailResponse evaluation = llmClient.evaluateGuardrail(LlmGuardrailRequest.builder()
                    .question(trimmed)
                    .context(context != null && !context.isBlank() ? context.trim() : null)
                    .domain("SURVEILLANCE")
                    .maxTokens(150)
                    .build());

            if (evaluation != null) {
                if (!evaluation.isAllowed()
                        || !"ALLOWED_SURVEILLANCE_OR_KNOWLEDGE".equalsIgnoreCase(evaluation.getCategory())) {
                    String cat = evaluation.getCategory() != null ? evaluation.getCategory().toUpperCase() : "OUT_OF_DOMAIN";
                    String message = evaluation.getRejectionMessage();
                    if (message == null || message.isBlank()) {
                        if (cat.contains("EMERGENCY") || cat.contains("PRESCRIBING") || cat.contains("DOSE")) {
                            message = EMERGENCY_PRESCRIBING_MESSAGE;
                        } else {
                            message = DEFAULT_REJECTION_MESSAGE;
                        }
                    }
                    log.info("DomainGuardrailService: Query rejected by Zero-Shot Judge [category={}, reason={}]",
                            cat, evaluation.getReason());
                    return GuardrailResult.builder()
                            .allowed(false)
                            .category(cat)
                            .rejectionMessage(message)
                            .build();
                }

                log.debug("DomainGuardrailService: Query approved by Zero-Shot Judge [category={}]", evaluation.getCategory());
                return GuardrailResult.builder()
                        .allowed(true)
                        .category(evaluation.getCategory())
                        .build();
            }
        } catch (Exception e) {
            log.error("DomainGuardrailService: Error during LLM judge evaluation: {}", e.getMessage());
            return GuardrailResult.builder()
                    .allowed(false)
                    .category("SERVICE_UNAVAILABLE")
                    .rejectionMessage("Clinical safety guardrail service is temporarily unavailable. Query execution halted.")
                    .build();
        }

        return GuardrailResult.builder()
                .allowed(false)
                .category("SERVICE_UNAVAILABLE")
                .rejectionMessage("Clinical safety guardrail evaluation could not be completed. Query execution halted.")
                .build();
    }
}

