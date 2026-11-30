package com.aide.ingestion.service;

import com.aide.ingestion.dto.*;
import com.aide.ingestion.entity.IngestionTemplate;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class MappingAiService {
    private final OllamaMappingClient ollamaMappingClient;
    private final TargetDbCatalogService targetDbCatalog;
    private final MappingPromptEvidence evidence;

    @Value("${ingestion.ai.max-attempts:2}")
    private int maxSelfFixAttempts = 2;

    public String generateInitialTransformerWithAI(
            SampledFileBundle bundle,
            IngestionTemplate refTemplate,
            com.aide.ingestion.tools.ColumnSemanticAnalyzerTool.ColumnSemanticsReport semantics,
            String frameworkHelpers) {
        String sampleJson = evidence.compactSamples(bundle.getSampleRows(), 6);

        List<String> sanitizedHeaders =
                bundle.getHeaders() != null
                        ? bundle.getHeaders().stream().map(evidence::sanitizePromptInput).toList()
                        : Collections.emptyList();

        String referencePattern = "";
        if (refTemplate != null) {
            referencePattern =
                    IngestionPrompts.MAPPING_REFERENCE
                            .formatted(refTemplate.getDisplayName(), bundle.getDomain());
        }

        String systemPrompt = IngestionPrompts.MAPPING_SYSTEM;

        String profileSummary = evidence.formatProfileSummary(bundle.getFileProfile());
        String headerSummary = evidence.formatHeaderSummary(sanitizedHeaders);
        evidence.ensurePromptSectionFits("headers", headerSummary);
        evidence.ensurePromptSectionFits("profile", profileSummary);
        evidence.ensurePromptSectionFits("sample records", sampleJson);

        String toolGuidance = semantics != null ? semantics.toPromptGuidance() : "";
        String helperCode =
                (frameworkHelpers != null && !frameworkHelpers.isBlank()) ? frameworkHelpers : "";

        String guidelines = getDomainExtractionGuidelines(bundle.getDomain());
        if (bundle.getSourcePlan() != null)
            guidelines +=
                    "\nVALIDATED SOURCE SELECTIONS (use these actual paths):\n"
                            + bundle.getSourcePlan().getFieldSources()
                            + "\n"
                            + "Related CSVs have already been joined into separate named"
                            + " objects/lists. Preserve source ownership; do not assume mandatory"
                            + " observations all reside in cohort.";
        if (!toolGuidance.isBlank() || !helperCode.isBlank()) {
            StringBuilder extra = new StringBuilder();
            if (!toolGuidance.isBlank()) extra.append("\n\n").append(toolGuidance);
            if (!helperCode.isBlank()) extra.append("\n\n").append(helperCode);
            guidelines = guidelines + extra.toString();
        }

        String userPrompt =
                IngestionPrompts.MAPPING_INITIAL
                        .formatted(
                                bundle.getDomain(),
                                headerSummary,
                                profileSummary,
                                sampleJson,
                                bundle.getDomain(),
                                getTargetSchemaDescription(bundle.getDomain()),
                                guidelines,
                                referencePattern);

        evidence.ensurePromptSectionFits("initial mapping request", systemPrompt + userPrompt);
        try {
            String response = ollamaMappingClient.complete(systemPrompt, userPrompt);
            String script = extractGroovyCode(response);
            log.info(
                    "Generated mapping domain={} file={} codeCharacters={}",
                    bundle.getDomain(),
                    bundle.getFileName(),
                    script.length());
            return script;
        } catch (Exception ex) {
            log.error("AI mapping generation failed; stopping for human review", ex);
            throw new IllegalArgumentException(
                    "AI could not generate a safe mapping for this dataset. Review the detected"
                            + " columns and provide a mapping/template.",
                    ex);
        }
    }

    public String fixScriptWithAI(
            String failedScript, String errorMessage, SampledFileBundle bundle, int attempt) {
        String systemPrompt =
                IngestionPrompts.MAPPING_SYSTEM
                        + "\n"
                        + IngestionPrompts.MAPPING_REPAIR_SYSTEM;

        String repairSamples = "[]";
        String repairProfile = "No file profile is available.";
        try {
            if (bundle != null
                    && bundle.getSampleRows() != null
                    && !bundle.getSampleRows().isEmpty()) {
                int sampleCount = Math.min(3, bundle.getSampleRows().size());
                repairSamples = evidence.compactSamples(bundle.getSampleRows(), sampleCount);
            }
            if (bundle != null && bundle.getFileProfile() != null) {
                repairProfile = evidence.formatProfileSummary(bundle.getFileProfile());
            }
        } catch (Exception exception) {
            log.debug("Could not serialize bounded self-fix evidence: {}", exception.getMessage());
        }

        String userPrompt =
                IngestionPrompts.MAPPING_REPAIR
                                .formatted(
                                        attempt,
                                        maxSelfFixAttempts,
                                        bundle != null ? bundle.getDomain() : "SURVEILLANCE",
                                        bundle != null && bundle.getHeaders() != null
                                                ? bundle.getHeaders().toString()
                                                : "[]",
                                        repairSamples,
                                        repairProfile,
                                        errorMessage,
                                        failedScript)
                        + "\nDOMAIN CONTRACT (retain during repair):\n"
                        + getDomainExtractionGuidelines(
                                bundle == null ? "SURVEILLANCE" : bundle.getDomain())
                        + "\nCANONICAL JSON API CONTRACT:\n"
                        + getTargetSchemaDescription(
                                bundle == null ? "SURVEILLANCE" : bundle.getDomain());

        evidence.ensurePromptSectionFits("mapping self-fix request", systemPrompt + userPrompt);
        try {
            String response = ollamaMappingClient.complete(systemPrompt, userPrompt);
            String fixed = extractGroovyCode(response);
            log.info(
                    "Generated mapping repair domain={} attempt={} codeCharacters={}",
                    bundle.getDomain(),
                    attempt,
                    fixed.length());
            return fixed;
        } catch (Exception ex) {
            log.error(
                    "Mapping repair failed domain={} attempt={}", bundle.getDomain(), attempt, ex);
            throw new IllegalArgumentException(
                    "AI repair failed. Review the mapping or try again.", ex);
        }
    }

    public String refineTransformerWithAI(RefineMappingRequest request) {
        String cleanInstruction = evidence.sanitizePromptInput(request.getUserInstruction());
        String headersStr = request.getHeaders() != null ? request.getHeaders().toString() : "[]";
        String sampleJson = "[]";
        try {
            if (request.getSampleRows() != null && !request.getSampleRows().isEmpty()) {
                int count = Math.min(4, request.getSampleRows().size());
                sampleJson = evidence.compactSamples(request.getSampleRows(), count);
            }
        } catch (Exception exception) {
            throw new IllegalArgumentException("Unable to prepare refinement evidence", exception);
        }

        String prompt =
                IngestionPrompts.MAPPING_REFINEMENT
                                .formatted(
                                        headersStr,
                                        sampleJson,
                                        request.getDomain(),
                                        getTargetSchemaDescription(request.getDomain()),
                                        request.getCurrentScript(),
                                        cleanInstruction)
                        + "\nDOMAIN CONTRACT:\n"
                        + getDomainExtractionGuidelines(request.getDomain())
                        + "\nSelected source fields:\n"
                        + (request.getMappingPlan() == null
                                ? ""
                                : request.getMappingPlan().getFieldSources());
        String systemPrompt = IngestionPrompts.MAPPING_SYSTEM;

        evidence.ensurePromptSectionFits("mapping refinement request", systemPrompt + prompt);
        try {
            String response = ollamaMappingClient.complete(systemPrompt, prompt);
            return extractGroovyCode(response);
        } catch (Exception ex) {
            log.error("Mapping refinement failed domain={}", request.getDomain(), ex);
            throw new IllegalArgumentException(
                    "AI refinement failed. The existing mapping was not changed.", ex);
        }
    }

    private String extractGroovyCode(String text) {
        if (text == null) return "";
        if (text.contains("```groovy")) {
            int start = text.indexOf("```groovy") + 9;
            int end = text.indexOf("```", start);
            return end != -1 ? text.substring(start, end).trim() : text.substring(start).trim();
        } else if (text.contains("```")) {
            int start = text.indexOf("```") + 3;
            int end = text.indexOf("```", start);
            return end != -1 ? text.substring(start, end).trim() : text.substring(start).trim();
        }
        return text.trim();
    }

    private String getTargetSchemaDescription(String domain) {
        return targetDbCatalog.getFormattedTargetSchemaPrompt(domain);
    }

    private String getDomainExtractionGuidelines(String domain) {
        return "CLINICAL".equalsIgnoreCase(domain)
                ? IngestionPrompts.MAPPING_CLINICAL
                : IngestionPrompts.MAPPING_SURVEILLANCE;
    }
}
