package com.processing.query.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.processing.query.dto.LlmGuardrailRequest;
import com.processing.query.dto.LlmGuardrailResponse;
import com.processing.query.dto.LlmSqlRepairRequest;
import com.processing.query.dto.LlmSqlRequest;
import com.processing.query.dto.LlmSqlResponse;
import com.processing.query.dto.LlmSummaryRequest;
import com.processing.query.dto.LlmSummaryResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.ollama.OllamaEmbeddingModel;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Value;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class LlmClient {

    private final OllamaTextGenerationClient textGenerationClient;
    private final OllamaEmbeddingModel embeddingModel;
    private final ObjectMapper objectMapper;
    @Value("${query.llm.sql-reasoning-enabled:false}")
    private boolean sqlReasoningEnabled;
    @Value("${query.llm.max-tokens-sql:8192}")
    private int sqlOutputTokens;

    public String generate(String prompt, int maxTokens, String format) {
        try {
            return textGenerationClient.generate(prompt, maxTokens, format, sqlReasoningEnabled);
        } catch (Exception e) {
            log.error("Spring AI ChatClient generation failed: {}", e.getMessage());
            return null;
        }
    }

    public LlmSqlResponse generateSql(LlmSqlRequest request) {
        StringBuilder prompt = new StringBuilder();
        prompt.append(TtdPrompts.SQL_GENERATION);
        if (request.getGroundedValues() != null && !request.getGroundedValues().isBlank()) {
            prompt.append("### Ground-Truth Database Values & Mappings\n");
            prompt.append(request.getGroundedValues()).append("\n\n");
        }

        prompt.append("Question: ").append(request.getQuestion()).append("\n");
        if (request.getPreviousQuestion() != null && !request.getPreviousQuestion().isBlank()) {
            prompt.append("Previous Question: ").append(request.getPreviousQuestion()).append("\n");
        }
        if (request.getPreviousSql() != null && !request.getPreviousSql().isBlank()) {
            prompt.append("Previous SQL: ").append(request.getPreviousSql()).append("\n");
            prompt.append(TtdPrompts.FOLLOWUP_GENERATION);
        }
        prompt.append("\nDatabase Schema:\n").append(request.getSchemaDdl()).append("\n\n");
        prompt.append("### Output JSON\n");

        try {
            String rawResponse = textGenerationClient.generate(
                    prompt.toString(), request.getMaxTokens() != null ? request.getMaxTokens() : sqlOutputTokens,
                    "json", sqlReasoningEnabled);

            String sql = extractSqlFromJson(rawResponse);
            return LlmSqlResponse.builder().sql(sql).build();
        } catch (Exception e) {
            log.error("Failed to generate SQL via Spring AI: {}", e.getMessage());
            throw new IllegalStateException("LLM SQL generation failed: " + e.getMessage(), e);
        }
    }

    public LlmSqlResponse repairSql(LlmSqlRepairRequest request) {
        StringBuilder prompt = new StringBuilder();
        prompt.append(TtdPrompts.SQL_REPAIR);
        prompt.append("Question: ").append(request.getQuestion()).append("\n");
        prompt.append("Failed SQL: ").append(request.getFailedSql()).append("\n");
        prompt.append("Error: ").append(request.getErrorMessage()).append("\n\n");
        prompt.append("Database Schema:\n").append(request.getSchemaDdl()).append("\n\n");
        prompt.append("### Corrected Output JSON\n");

        try {
            String rawResponse = textGenerationClient.generate(prompt.toString(),
                    request.getMaxTokens() != null ? request.getMaxTokens() : sqlOutputTokens, "json", false);

            String sql = extractSqlFromJson(rawResponse);
            return LlmSqlResponse.builder().sql(sql).build();
        } catch (Exception e) {
            log.error("Failed to repair SQL via Spring AI: {}", e.getMessage());
            throw new IllegalStateException("LLM SQL repair failed: " + e.getMessage(), e);
        }
    }

    public LlmSummaryResponse summarize(LlmSummaryRequest request) {
        try {
            String rowsJson = objectMapper.writeValueAsString(request.getRows());
            String prompt = TtdPrompts.SUMMARY.formatted(
                    request.getDomain(), request.getQuestion(), request.getSql(), rowsJson);

            String summary = textGenerationClient.generate(
                    prompt, request.getMaxTokens() != null ? request.getMaxTokens() : 256, null, false);

            return LlmSummaryResponse.builder().summary(summary != null ? summary.trim() : "").build();
        } catch (Exception e) {
            log.error("Failed to summarize query results via Spring AI: {}", e.getMessage());
            return LlmSummaryResponse.builder().summary("Query executed successfully. View tabular results below.").build();
        }
    }

    public LlmGuardrailResponse evaluateGuardrail(LlmGuardrailRequest request) {
        if (request == null || request.getQuestion() == null || request.getQuestion().isBlank()) {
            return LlmGuardrailResponse.builder()
                    .allowed(false)
                    .category("INVALID")
                    .rejectionMessage("Please ask a question about the Surveillance or Clinical data domains.")
                    .build();
        }

        StringBuilder prompt = new StringBuilder();
        prompt.append(TtdPrompts.GUARDRAIL);
        if (request.getContext() != null && !request.getContext().isBlank()) {
            prompt.append("### Conversation Context & Previous Discussion\n\"")
                    .append(request.getContext().trim()).append("\"\n\n");
        }
        prompt.append("### User Question to Evaluate\n\"").append(request.getQuestion().trim()).append("\"\n\n");
        prompt.append(TtdPrompts.GUARDRAIL_OUTPUT);

        try {
            String rawResponse = textGenerationClient.generate(prompt.toString(), 512, "json", false);

            if (rawResponse != null && !rawResponse.isBlank()) {
                Map<?, ?> map = objectMapper.readValue(rawResponse, Map.class);
                if (map != null) {
                    boolean allowed = Boolean.TRUE.equals(map.get("allowed")) || "true".equalsIgnoreCase(String.valueOf(map.get("allowed")));
                    String category = map.get("category") != null ? String.valueOf(map.get("category")) : "INVALID";
                    String reason = map.get("reason") != null ? String.valueOf(map.get("reason")) : "";
                    String rejectionMsg = map.get("rejection_message") != null ? String.valueOf(map.get("rejection_message")) : null;
                    if ("null".equalsIgnoreCase(rejectionMsg)) {
                        rejectionMsg = null;
                    }
                    return LlmGuardrailResponse.builder()
                            .allowed(allowed)
                            .category(category)
                            .reason(reason)
                            .rejectionMessage(rejectionMsg)
                            .build();
                }
            }
        } catch (Exception e) {
            log.error("Guardrail zero-shot evaluation failed: {}", e.getMessage());
        }

        // Fail-closed safety invariant: do not execute unverified queries if guardrail evaluation fails
        return LlmGuardrailResponse.builder()
                .allowed(false)
                .category("SERVICE_UNAVAILABLE")
                .reason("LLM safety evaluation unavailable")
                .rejectionMessage("Clinical safety guardrail service is temporarily unavailable. Query execution halted.")
                .build();
    }

    public List<Float> embed(String text) {
        if (text == null || text.isBlank()) {
            return List.of();
        }
        try {
            float[] vector = embeddingModel.embed(text);
            if (vector == null) {
                return List.of();
            }
            List<Float> list = new ArrayList<>(vector.length);
            for (float val : vector) {
                list.add(val);
            }
            return list;
        } catch (Exception e) {
            log.error("Spring AI embedding failed for text snippet: {}", e.getMessage());
            return List.of();
        }
    }

    private String extractSqlFromJson(String raw) {
        try {
            Map<?, ?> response = objectMapper.readValue(raw, Map.class);
            if (response.get("sql") instanceof String sql && !sql.isBlank()) return sql.trim();
            throw new IllegalArgumentException("Model response must contain a nonblank sql string");
        } catch (java.io.IOException exception) {
            throw new IllegalArgumentException("Model returned invalid SQL JSON", exception);
        }
    }
}
