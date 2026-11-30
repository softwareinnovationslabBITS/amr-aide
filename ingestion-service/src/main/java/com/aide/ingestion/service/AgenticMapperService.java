package com.aide.ingestion.service;

import com.aide.ingestion.dto.AgentContextInfoDto;
import com.aide.ingestion.dto.IngestionSampleResponse;
import com.aide.ingestion.dto.MappingPlanDto;
import com.aide.ingestion.dto.RefineMappingRequest;
import com.aide.ingestion.dto.SampledFileBundle;
import com.aide.ingestion.entity.IngestionTemplate;
import com.aide.ingestion.repository.IngestionTemplateRepository;
import com.aide.ingestion.tools.ColumnSemanticAnalyzerTool;
import com.aide.ingestion.tools.FrameworkCodeKnowledgeTool;
import com.aide.ingestion.tools.SandboxDiagnosticTool;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.*;

@Service
@Slf4j
public class AgenticMapperService {

    @Value("${ingestion.ai.max-attempts:2}")
    private int maxSelfFixAttempts = 2;

    private final IngestionTemplateRepository templateRepository;
    private final TaxonomyReferenceService referenceService;
    private final MappingAiService mappingAiService;
    private final MappingPreviewService previewService;
    private final ObjectMapper objectMapper;
    private final TargetDbCatalogService targetDbCatalog;
    private final SourceSchemaFingerprintService schemaFingerprintService;
    private final ColumnSemanticAnalyzerTool columnAnalyzerTool;
    private final SandboxDiagnosticTool sandboxDiagnosticTool;
    private final FrameworkCodeKnowledgeTool frameworkKnowledgeTool;

    public AgenticMapperService(
            IngestionTemplateRepository templateRepository,
            TaxonomyReferenceService referenceService,
            MappingAiService mappingAiService,
            MappingPreviewService previewService,
            ObjectMapper objectMapper,
            TargetDbCatalogService targetDbCatalog,
            SourceSchemaFingerprintService schemaFingerprintService,
            ColumnSemanticAnalyzerTool columnAnalyzerTool,
            SandboxDiagnosticTool sandboxDiagnosticTool,
            FrameworkCodeKnowledgeTool frameworkKnowledgeTool) {
        this.templateRepository = templateRepository;
        this.referenceService = referenceService;
        this.mappingAiService = mappingAiService;
        this.previewService = previewService;
        this.objectMapper = objectMapper;
        this.targetDbCatalog = targetDbCatalog;
        this.schemaFingerprintService = schemaFingerprintService;
        this.columnAnalyzerTool = columnAnalyzerTool;
        this.sandboxDiagnosticTool = sandboxDiagnosticTool;
        this.frameworkKnowledgeTool = frameworkKnowledgeTool;
    }

    /**
     * Inspects the sampled dataset, executes a user-selected or auto-matched template, or invokes
     * Spring AI Ollama with a self-fix loop until a verified preview is produced.
     */
    public IngestionSampleResponse inspectAndAutoMap(
            SampledFileBundle bundle, String requestedTemplateId) {
        String fingerprint = computeFingerprint(bundle);
        bundle.setFingerprint(fingerprint);

        log.info(
                "Inspecting dataset domain={} file={} requestedTemplateId={} fingerprint={}",
                bundle.getDomain(),
                bundle.getFileName(),
                requestedTemplateId,
                fingerprint);

        Map<String, Object> referenceMaps = referenceService.getReferenceMaps();

        boolean aiOnly =
                requestedTemplateId == null
                        || requestedTemplateId.isBlank()
                        || "AI_ONLY".equalsIgnoreCase(requestedTemplateId.trim())
                        || "AUTO".equalsIgnoreCase(requestedTemplateId.trim());

        // 1. If user explicitly selected a saved template (not an AI generation mode)
        if (!aiOnly) {
            String tid = requestedTemplateId.trim();
            log.info("User explicitly requested template: {}", tid);
            IngestionTemplate template =
                    templateRepository
                            .findById(tid)
                            .orElseThrow(
                                    () ->
                                            new IllegalArgumentException(
                                                    "Requested template '"
                                                            + tid
                                                            + "' not found in database"));

            if (!bundle.getDomain().equalsIgnoreCase(template.getDomain())) {
                throw new IllegalArgumentException(
                        "Selected template belongs to a different domain");
            }
            try {
                MappingPlanDto plan =
                        readPlan(
                                template.getMappingPlan(),
                                template.getTransformerCode(),
                                fingerprint);
                applySourcePlan(plan, bundle);
                applyProfileParserSettings(plan, bundle);
                List<Map<String, Object>> previewRows =
                        previewService.executePreview(
                                plan, bundle.getSampleRows(), referenceMaps, bundle.getDomain());

                previewService.validateMandatoryCanonicalFields(
                        bundle.getDomain(), previewRows, bundle);
                plan.setValidation(
                        com.aide.ingestion.dto.MappingValidationDto.builder()
                                .passed(true)
                                .summary("Preview passed required canonical field checks")
                                .rejectedRecords(0)
                                .unmatchedJoins(0)
                                .build());

                AgentContextInfoDto contextInfo =
                        AgentContextInfoDto.builder()
                                .domain(bundle.getDomain())
                                .detectedColumnsCount(
                                        bundle.getHeaders() != null
                                                ? bundle.getHeaders().size()
                                                : 0)
                                .detectedColumns(
                                        bundle.getHeaders() != null
                                                ? bundle.getHeaders()
                                                : Collections.emptyList())
                                .referenceTemplateName(template.getDisplayName())
                                .referenceTemplateId(template.getTemplateId())
                                .selfRepairAttempts(0)
                                .sandboxValidationPassed(true)
                                .taxonomyGrounding(
                                        List.of(
                                                "WHO AWaRe Drug Taxonomy Dictionary",
                                                "Pathogen Taxonomy Reference"))
                                .targetCanonicalTables(
                                        targetDbCatalog.getTargetTableNames(bundle.getDomain()))
                                .generationMode("Explicit User-Selected Golden Template")
                                .build();

                return IngestionSampleResponse.builder()
                        .stagedFilePath(bundle.getStagedFilePath())
                        .fileName(bundle.getFileName())
                        .domain(bundle.getDomain())
                        .fingerprint(fingerprint)
                        .matchedTemplateId(template.getTemplateId())
                        .matchedTemplateName(template.getDisplayName())
                        .isAutoMatched(false)
                        .transformerScript(plan.getTransformerScript())
                        .mappingPlan(plan)
                        .sampleRowsCount(bundle.getSampleRows().size())
                        .previewRows(previewRows)
                        .explanation("Applied selected template: " + template.getDisplayName())
                        .fileProfile(bundle.getFileProfile())
                        .contextInfo(contextInfo)
                        .build();
            } catch (Exception ex) {
                log.warn(
                        "Explicitly selected template '{}' failed execution: {}",
                        tid,
                        ex.getMessage());
                throw new IllegalArgumentException(
                        "The selected template '"
                                + template.getDisplayName()
                                + "' cannot process this dataset: "
                                + ex.getMessage(),
                        ex);
            }
        }

        // AUTO may use a matching template as a structural hint. AI_ONLY bypasses all saved
        // templates.
        Optional<IngestionTemplate> refTemplateOpt =
                aiOnly ? Optional.empty() : findMatchingApprovedTemplate(bundle, fingerprint);
        IngestionTemplate refTemplate = refTemplateOpt.orElse(null);
        if (refTemplate != null) {
            log.info(
                    "Found approved template '{}' ({}) to guide AI transformer synthesis without"
                        + " direct shortcut",
                    refTemplate.getDisplayName(),
                    refTemplate.getTemplateId());
        }

        // 3. Pre-check domain structural feasibility before AI auto-mapping
        previewService.preCheckDomainFeasibility(bundle);

        // 4. Execute AI Auto-Mapping agent with self-fix loop
        log.info(
                "Executing AI Auto-Mapping agent with self-fix loop for domain={} file={}",
                bundle.getDomain(),
                bundle.getFileName());
        return generateWithSelfFixLoop(bundle, referenceMaps, refTemplate);
    }

    /**
     * Executes AI transformer generation within the configured repair budget. Captures compiler
     * errors, runtime exceptions, and empty previews, sending feedback to Ollama.
     */
    private IngestionSampleResponse generateWithSelfFixLoop(
            SampledFileBundle bundle,
            Map<String, Object> referenceMaps,
            IngestionTemplate refTemplate) {
        ColumnSemanticAnalyzerTool.ColumnSemanticsReport semantics =
                columnAnalyzerTool.analyze(
                        bundle.getHeaders(), bundle.getSampleRows(), bundle.getDomain());
        String frameworkHelpers = frameworkKnowledgeTool.getTargetedHelperCode(semantics);

        String generatedScript =
                mappingAiService.generateInitialTransformerWithAI(
                        bundle, refTemplate, semantics, frameworkHelpers);
        String currentScript = GroovyScriptNormalizer.normalizeScript(generatedScript);
        if (!currentScript.equals(generatedScript)) {
            log.info("Normalized AI transformer syntax/contract for file={}", bundle.getFileName());
        }
        String lastError = null;
        SandboxDiagnosticTool.DiagnosticReport lastDiagnostic = null;

        int attemptsRun = 0;
        for (int attempt = 1; attempt <= maxSelfFixAttempts; attempt++) {
            attemptsRun = attempt;
            MappingPlanDto plan =
                    MappingPlanDto.builder()
                            .version(1)
                            .sourceFingerprint(bundle.getFingerprint())
                            .parserSettings(profileParserSettings(bundle))
                            .transformerScript(currentScript)
                            .build();
            applySourcePlan(plan, bundle);
            try {
                log.info(
                        "AI mapping candidate file={} traceId={} attempt={} codeCharacters={}"
                            + " codeNonblankLines={}",
                        bundle.getFileName(),
                        org.slf4j.MDC.get("traceId"),
                        attempt,
                        currentScript.length(),
                        currentScript.lines().filter(line -> !line.isBlank()).count());
                log.debug(
                        "Validating mapping domain={} attempt={} maxAttempts={}",
                        bundle.getDomain(),
                        attempt,
                        maxSelfFixAttempts);

                List<Map<String, Object>> previewRows =
                        previewService.executePreview(
                                plan, bundle.getSampleRows(), referenceMaps, bundle.getDomain());

                // Strict Canonical Validation for all mandatory domain fields
                previewService.validateMandatoryCanonicalFields(
                        bundle.getDomain(), previewRows, bundle);
                plan.setValidation(
                        com.aide.ingestion.dto.MappingValidationDto.builder()
                                .passed(true)
                                .summary("Preview passed required canonical field checks")
                                .rejectedRecords(0)
                                .unmatchedJoins(0)
                                .build());

                log.info(
                        "AI Auto-Mapping succeeded on attempt {} with {} canonical preview rows",
                        attempt,
                        previewRows.size());
                String explanation =
                        attempt == 1
                                ? "AI Agent successfully synthesized Groovy transformer tailored to"
                                      + " dataset"
                                : "AI Agent successfully synthesized Groovy transformer"
                                      + " (auto-repaired syntax/logic in self-fix attempt "
                                        + attempt
                                        + ")";

                AgentContextInfoDto contextInfo =
                        AgentContextInfoDto.builder()
                                .domain(bundle.getDomain())
                                .detectedColumnsCount(
                                        bundle.getHeaders() != null
                                                ? bundle.getHeaders().size()
                                                : 0)
                                .detectedColumns(
                                        bundle.getHeaders() != null
                                                ? bundle.getHeaders()
                                                : Collections.emptyList())
                                .referenceTemplateName(
                                        refTemplate != null
                                                ? refTemplate.getDisplayName()
                                                : "Zero-Shot Synthesis")
                                .referenceTemplateId(
                                        refTemplate != null ? refTemplate.getTemplateId() : null)
                                .selfRepairAttempts(attempt)
                                .sandboxValidationPassed(true)
                                .taxonomyGrounding(
                                        List.of(
                                                "Shared antibiotic alias, class and AWaRe"
                                                    + " reference",
                                                "Pathogen Species & Genus Taxonomies"))
                                .targetCanonicalTables(
                                        targetDbCatalog.getTargetTableNames(bundle.getDomain()))
                                .generationMode(
                                        "Spring AI LLM Code Generation (Autonomous Sandbox"
                                            + " Synthesis)")
                                .build();

                return IngestionSampleResponse.builder()
                        .stagedFilePath(bundle.getStagedFilePath())
                        .fileName(bundle.getFileName())
                        .domain(bundle.getDomain())
                        .fingerprint(bundle.getFingerprint())
                        .matchedTemplateId(null)
                        .matchedTemplateName("Custom AI-Generated Transformer")
                        .isAutoMatched(false)
                        .transformerScript(currentScript)
                        .mappingPlan(plan)
                        .sampleRowsCount(bundle.getSampleRows().size())
                        .previewRows(previewRows)
                        .explanation(explanation)
                        .fileProfile(bundle.getFileProfile())
                        .contextInfo(contextInfo)
                        .needsUserGuidance(false)
                        .build();
            } catch (Exception ex) {
                lastError =
                        ex.getMessage() != null
                                ? ex.getMessage()
                                : "Unknown sandbox execution error";
                lastDiagnostic =
                        sandboxDiagnosticTool.diagnose(
                                plan,
                                bundle.getSampleRows(),
                                referenceMaps,
                                bundle.getDomain(),
                                semantics);
                String repairTrace = lastDiagnostic.formatForRepairPrompt();
                if (repairTrace == null
                        || repairTrace.isBlank()
                        || repairTrace.contains("Unknown sandbox execution failure")) {
                    repairTrace =
                            "Execution failed during preview validation with error:\n" + lastError;
                }
                log.warn(
                        "AI mapping preview failed attempt={}/{} domain={} failureType={}",
                        attempt,
                        maxSelfFixAttempts,
                        bundle.getDomain(),
                        ex.getClass().getSimpleName());

                if (attempt < maxSelfFixAttempts) {
                    log.info(
                            "Triggering AI self-fix prompt with error diagnostics for attempt {}",
                            attempt + 1);
                    String correctedScript =
                            mappingAiService.fixScriptWithAI(
                                    currentScript, repairTrace, bundle, attempt + 1);
                    correctedScript = GroovyScriptNormalizer.normalizeScript(correctedScript);
                    if (correctedScript.trim().equals(currentScript.trim())) {
                        String contractRepairedScript =
                                GroovyScriptNormalizer.isMapToListContractError(lastError)
                                        ? GroovyScriptNormalizer.normalizeSingleRecordListReturn(
                                                currentScript)
                                        : currentScript;
                        if (!contractRepairedScript.equals(currentScript)) {
                            log.warn(
                                    "Applied deterministic singleton-list repair after unchanged AI"
                                        + " correction attempt={}",
                                    attempt);
                            correctedScript = contractRepairedScript;
                        } else {
                            lastError +=
                                    "; AI self-correction returned the unchanged script, stopping"
                                        + " retries";
                            log.warn(
                                    "Stopping self-fix loop because the model repeated the failing"
                                        + " transformer attempt={}",
                                    attempt);
                            break;
                        }
                    }
                    currentScript = correctedScript;
                }
            }
        }

        log.warn(
                "Autonomous AI generation exhausted {} attempts for domain={} file={}. Returning"
                    + " user guidance response.",
                attemptsRun,
                bundle.getDomain(),
                bundle.getFileName());

        MappingPlanDto unverifiedPlan =
                MappingPlanDto.builder()
                        .version(1)
                        .sourceFingerprint(bundle.getFingerprint())
                        .parserSettings(profileParserSettings(bundle))
                        .transformerScript(currentScript)
                        .validation(
                                com.aide.ingestion.dto.MappingValidationDto.builder()
                                        .passed(false)
                                        .summary(lastError)
                                        .rejectedRecords(0)
                                        .unmatchedJoins(0)
                                        .build())
                        .build();

        applySourcePlan(unverifiedPlan, bundle);
        return IngestionSampleResponse.builder()
                .stagedFilePath(bundle.getStagedFilePath())
                .fileName(bundle.getFileName())
                .domain(bundle.getDomain())
                .fingerprint(bundle.getFingerprint())
                .needsUserGuidance(true)
                .diagnosticAlert(lastError)
                .candidateSuggestions(
                        lastDiagnostic != null
                                ? lastDiagnostic.getCandidateSuggestions()
                                : Collections.emptyMap())
                .validationErrors(
                        lastDiagnostic != null
                                ? lastDiagnostic.getMissingMandatoryFields()
                                : Collections.emptyList())
                .transformerScript(currentScript)
                .mappingPlan(unverifiedPlan)
                .sampleRowsCount(bundle.getSampleRows() != null ? bundle.getSampleRows().size() : 0)
                .previewRows(Collections.emptyList())
                .explanation(
                        "Autonomous mapping could not resolve all mandatory domain fields. Please"
                            + " review the diagnostic suggestions or provide guidance.")
                .fileProfile(bundle.getFileProfile())
                .build();
    }

    public IngestionSampleResponse refineMapping(RefineMappingRequest request) {
        log.info(
                "Refining transformer script for domain={} source={} instructionLength={}",
                request.getDomain(),
                request.getStagedFilePath(),
                request.getUserInstruction() == null ? 0 : request.getUserInstruction().length());
        Map<String, Object> referenceMaps = referenceService.getReferenceMaps();

        String refinedScript;
        if (request.getCurrentScript() == null || request.getCurrentScript().isBlank()) {
            SampledFileBundle source = refineBundle(request);
            source.setSourcePlan(request.getMappingPlan());
            var semantics =
                    columnAnalyzerTool.analyze(
                            source.getHeaders(), source.getSampleRows(), source.getDomain());
            refinedScript =
                    mappingAiService.generateInitialTransformerWithAI(
                            source,
                            null,
                            semantics,
                            frameworkKnowledgeTool.getTargetedHelperCode(semantics));
        } else refinedScript = mappingAiService.refineTransformerWithAI(request);
        refinedScript = GroovyScriptNormalizer.normalizeScript(refinedScript);
        MappingPlanDto refinedPlan =
                request.getMappingPlan() == null
                        ? MappingPlanDto.builder()
                                .version(1)
                                .transformerScript(refinedScript)
                                .build()
                        : request.getMappingPlan();
        refinedPlan.setTransformerScript(refinedScript);

        String refinementError =
                "The transformation produced no preview records. Check the selected source fields"
                    + " and filters.";
        try {
            List<Map<String, Object>> previewRows =
                    previewService.executePreview(
                            refinedPlan,
                            request.getSampleRows(),
                            referenceMaps,
                            request.getDomain());
            if (previewRows != null && !previewRows.isEmpty()) {
                previewService.validateMandatoryCanonicalFields(
                        request.getDomain(), previewRows, refineBundle(request));
                refinedPlan.setValidation(
                        com.aide.ingestion.dto.MappingValidationDto.builder()
                                .passed(true)
                                .summary("Refined preview passed required canonical field checks")
                                .rejectedRecords(0)
                                .unmatchedJoins(0)
                                .build());
                AgentContextInfoDto contextInfo =
                        AgentContextInfoDto.builder()
                                .domain(request.getDomain())
                                .selfRepairAttempts(1)
                                .sandboxValidationPassed(true)
                                .generationMode("Conversational AI Mapping Refinement")
                                .build();

                return IngestionSampleResponse.builder()
                        .stagedFilePath(request.getStagedFilePath())
                        .domain(request.getDomain())
                        .fingerprint(refinedPlan.getSourceFingerprint())
                        .fileName(new java.io.File(request.getStagedFilePath()).getName())
                        .fileProfile(request.getFileProfile())
                        .isAutoMatched(false)
                        .transformerScript(refinedScript)
                        .mappingPlan(refinedPlan)
                        .previewRows(previewRows)
                        .explanation("Updated based on feedback: " + request.getUserInstruction())
                        .contextInfo(contextInfo)
                        .build();
            }
        } catch (Exception ex) {
            refinementError =
                    Objects.toString(ex.getMessage(), "The revised preview failed validation.");
            log.warn(
                    "Refined preview failed domain={} failureType={}",
                    request.getDomain(),
                    ex.getClass().getSimpleName());
            refinedScript =
                    mappingAiService.fixScriptWithAI(
                            refinedScript, ex.getMessage(), refineBundle(request), 1);
            refinedScript = GroovyScriptNormalizer.normalizeScript(refinedScript);
            try {
                refinedPlan.setTransformerScript(refinedScript);
                List<Map<String, Object>> previewRows =
                        previewService.executePreview(
                                refinedPlan,
                                request.getSampleRows(),
                                referenceMaps,
                                request.getDomain());
                if (previewRows != null && !previewRows.isEmpty()) {
                    previewService.validateMandatoryCanonicalFields(
                            request.getDomain(), previewRows, refineBundle(request));
                    refinedPlan.setValidation(
                            com.aide.ingestion.dto.MappingValidationDto.builder()
                                    .passed(true)
                                    .summary(
                                            "Repaired preview passed required canonical field"
                                                + " checks")
                                    .rejectedRecords(0)
                                    .unmatchedJoins(0)
                                    .build());
                    AgentContextInfoDto contextInfo =
                            AgentContextInfoDto.builder()
                                    .domain(request.getDomain())
                                    .selfRepairAttempts(2)
                                    .sandboxValidationPassed(true)
                                    .generationMode(
                                            "Conversational AI Mapping Refinement (Auto-Repaired)")
                                    .build();

                    return IngestionSampleResponse.builder()
                            .stagedFilePath(request.getStagedFilePath())
                            .domain(request.getDomain())
                            .fingerprint(refinedPlan.getSourceFingerprint())
                            .fileName(new java.io.File(request.getStagedFilePath()).getName())
                            .fileProfile(request.getFileProfile())
                            .isAutoMatched(false)
                            .transformerScript(refinedScript)
                            .mappingPlan(refinedPlan)
                            .previewRows(previewRows)
                            .explanation(
                                    "Updated and auto-repaired based on feedback: "
                                            + request.getUserInstruction())
                            .contextInfo(contextInfo)
                            .build();
                }
            } catch (Exception repairError) {
                refinementError =
                        Objects.toString(
                                repairError.getMessage(),
                                "The repaired preview failed validation.");
                log.warn(
                        "Mapping refinement repair failed domain={} failureType={}",
                        request.getDomain(),
                        repairError.getClass().getSimpleName());
            }
        }

        refinedPlan.setValidation(
                com.aide.ingestion.dto.MappingValidationDto.builder()
                        .passed(false)
                        .summary(refinementError)
                        .build());
        return IngestionSampleResponse.builder()
                .stagedFilePath(request.getStagedFilePath())
                .domain(request.getDomain())
                .mappingPlan(refinedPlan)
                .transformerScript(refinedScript)
                .fileProfile(request.getFileProfile())
                .needsUserGuidance(true)
                .diagnosticAlert(refinementError)
                .validationErrors(List.of(refinementError))
                .explanation(
                        "The revised mapping was not approved. Clarify the source selections or"
                            + " transformation and retry.")
                .build();
    }

    private SampledFileBundle refineBundle(RefineMappingRequest request) {
        SampledFileBundle bundle = new SampledFileBundle();
        bundle.setStagedFilePath(request.getStagedFilePath());
        bundle.setFileName(
                request.getFileProfile() != null
                        ? request.getFileProfile().getFileName()
                        : new java.io.File(request.getStagedFilePath()).getName());
        bundle.setDomain(request.getDomain());
        bundle.setFingerprint(
                request.getMappingPlan() == null
                        ? null
                        : request.getMappingPlan().getSourceFingerprint());
        bundle.setMultiFileZip(request.isMultiFileZip());
        bundle.setFileList(
                request.getFileList() == null ? Collections.emptyList() : request.getFileList());
        bundle.setHeaders(
                request.getHeaders() == null ? Collections.emptyList() : request.getHeaders());
        bundle.setSampleRows(
                request.getSampleRows() == null
                        ? Collections.emptyList()
                        : request.getSampleRows());
        bundle.setFileProfile(request.getFileProfile());
        if (request.getFileProfile() != null
                && request.getFileProfile().getHeadersByFile() != null) {
            bundle.setHeadersByFile(request.getFileProfile().getHeadersByFile());
        }
        return bundle;
    }

    private Optional<IngestionTemplate> findMatchingApprovedTemplate(
            SampledFileBundle bundle, String fingerprint) {
        return templateRepository.findFirstByDomainAndFingerprintAndIsApprovedTrue(
                bundle.getDomain(), fingerprint);
    }

    private Map<String, Object> profileParserSettings(SampledFileBundle bundle) {
        if (bundle == null
                || bundle.getFileProfile() == null
                || bundle.getFileProfile().getParserSettings() == null) {
            return new LinkedHashMap<>();
        }
        return new LinkedHashMap<>(bundle.getFileProfile().getParserSettings());
    }

    private void applyProfileParserSettings(MappingPlanDto plan, SampledFileBundle bundle) {
        if (plan.getParserSettings() == null || plan.getParserSettings().isEmpty()) {
            plan.setParserSettings(profileParserSettings(bundle));
        }
    }

    private MappingPlanDto readPlan(
            String json, String transformerScript, String sourceFingerprint) {
        try {
            if (json != null && !json.isBlank()) {
                MappingPlanDto plan = objectMapper.readValue(json, MappingPlanDto.class);
                if (plan.getSourceFingerprint() != null
                        && !plan.getSourceFingerprint().equals(sourceFingerprint)) {
                    throw new IllegalArgumentException(
                            "Saved mapping plan does not match the source schema");
                }
                return plan;
            }
        } catch (IllegalArgumentException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalStateException("Saved mapping plan is invalid", ex);
        }
        return MappingPlanDto.builder()
                .version(1)
                .sourceFingerprint(sourceFingerprint)
                .transformerScript(transformerScript)
                .build();
    }

    private void applySourcePlan(MappingPlanDto plan, SampledFileBundle bundle) {
        MappingPlanDto source = bundle.getSourcePlan();
        if (source == null) return;
        plan.setDrivingFile(source.getDrivingFile());
        plan.setJoins(
                objectMapper.convertValue(
                        source.getJoins(),
                        new com.fasterxml.jackson.core.type.TypeReference<
                                java.util.List<com.aide.ingestion.dto.MappingJoinDto>>() {}));
        plan.setFieldSources(new java.util.LinkedHashMap<>(source.getFieldSources()));
    }

    private String computeFingerprint(SampledFileBundle bundle) {
        if (!bundle.isMultiFileZip())
            return schemaFingerprintService.fingerprint(bundle.getHeaders());
        try {
            return schemaFingerprintService.fingerprint(
                    new java.io.File(bundle.getStagedFilePath()), profileParserSettings(bundle));
        } catch (Exception exception) {
            throw new IllegalArgumentException(
                    "Could not verify the source archive schema", exception);
        }
    }
}
