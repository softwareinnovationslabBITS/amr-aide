package com.aide.ingestion.service;

import com.aide.ingestion.dto.IngestionSampleResponse;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class PreviewFeedbackService {
    private final OllamaMappingClient client;
    private final ObjectMapper mapper;

    @org.springframework.beans.factory.annotation.Value(
            "${ingestion.ai.feedback-output-tokens:1024}")
    private int outputTokens;

    public void review(IngestionSampleResponse response) {
        try {
            Map<String, Object> evidence = new LinkedHashMap<>();
            evidence.put("domain", response.getDomain());
            evidence.put("mappingExplanation", response.getExplanation());
            String domainContract = switch (response.getDomain().toUpperCase(Locale.ROOT)) {
                case "CLINICAL" -> IngestionPrompts.MAPPING_CLINICAL;
                case "SURVEILLANCE" -> IngestionPrompts.MAPPING_SURVEILLANCE;
                default -> throw new IllegalArgumentException("Unsupported ingestion domain");
            };
            evidence.put("domainContract", domainContract);
            evidence.put("plan", response.getMappingPlan());
            evidence.put("validationErrors", response.getValidationErrors());
            evidence.put("diagnostic", response.getDiagnosticAlert());
            Map<String, Map<String, Integer>> counts = new LinkedHashMap<>();
            for (var row : response.getPreviewRows())
                row.forEach(
                        (field, value) -> {
                            var stats = counts.computeIfAbsent(field, key -> new LinkedHashMap<>());
                            String state =
                                    value == null || value.toString().isBlank()
                                            ? "missing"
                                            : "present";
                            stats.merge(state, 1, Integer::sum);
                        });
            evidence.put("previewRowCount", response.getPreviewRows().size());
            evidence.put("previewFields", counts);
            evidence.put(
                    "sourceColumns",
                    response.getFileProfile() == null
                            ? null
                            : response.getFileProfile().getColumns());
            var schema =
                    Map.<String, Object>of(
                            "type",
                            "object",
                            "properties",
                            Map.of("message", Map.of("type", "string", "maxLength", 600)),
                            "required",
                            java.util.List.of("message"),
                            "additionalProperties",
                            false);
            String result =
                    client.completeTask(
                            "preview-feedback",
                            IngestionPrompts.PREVIEW_FEEDBACK,
                            mapper.writeValueAsString(evidence),
                            outputTokens,
                            schema);
            String message = mapper.readTree(result).path("message").asText("").trim();
            if (message.length() > 600)
                throw new IllegalArgumentException("Feedback exceeds message limit");
            response.setPreviewFeedback(message);
        } catch (Exception exception) {
            log.warn(
                    "Preview feedback unavailable domain={} failure={}",
                    response.getDomain(),
                    exception.getClass().getSimpleName());
            response.setPreviewFeedback(
                    "Automated mapping review is unavailable. Inspect the preview and validation"
                        + " results before continuing.");
        }
    }
}
