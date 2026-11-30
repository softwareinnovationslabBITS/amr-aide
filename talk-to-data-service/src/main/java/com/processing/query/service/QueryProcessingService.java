package com.processing.query.service;

import com.processing.query.dto.ContextInfoDTO;
import com.processing.query.dto.LlmSqlRepairRequest;
import com.processing.query.dto.LlmSqlRequest;
import com.processing.query.dto.LlmSqlResponse;
import com.processing.query.dto.LlmSummaryRequest;
import com.processing.query.dto.LlmSummaryResponse;
import com.processing.query.dto.QueryExecutionRequest;
import com.processing.query.dto.QueryExecutionResponse;
import com.processing.query.dto.QueryRequest;
import com.processing.query.dto.QueryResponse;
import com.processing.query.dto.SchemaMetadataResponse;
import com.processing.query.dto.SqlValidationResult;
import com.processing.query.model.QueryDomain;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class QueryProcessingService {

    private final MetadataCache metadataCache;
    private final MetadataSyncService metadataSyncService;
    private final SchemaPromptBuilder schemaPromptBuilder;
    private final SqlValidator sqlValidator;
    private final LlmClient llmClient;
    private final DomainQueryClient domainQueryClient;
    private final DomainGuardrailService domainGuardrailService;
    private final DatabaseInspectionService databaseInspectionService;
    private final QueryConversationService queryConversationService;
    private final QueryPreparationService queryPreparationService;

    @Value("${query.max-rows:500}")
    private int defaultMaxRows;

    @Value("${query.llm.max-tokens-sql:8192}")
    private int maxTokensSql;

    @Value("${query.llm.max-tokens-summary:256}")
    private int maxTokensSummary;

    @Value("${query.llm.max-retries:3}")
    private int maxRetries;

    public QueryResponse execute(QueryRequest request, String userIdHeader) {
        if (request == null) {
            throw new IllegalArgumentException("Request body is required");
        }
        QueryDomain domain = request.getDomain();
        if (domain == null) {
            throw new IllegalArgumentException("Domain is required");
        }
        String question = request.getQuestion();
        if (question == null || question.isBlank()) {
            throw new IllegalArgumentException("Question is required");
        }

        String verifiedPreviousSql = queryConversationService.previousSql(request, userIdHeader);
        String previousQuestion = queryConversationService.previousQuestion(request, userIdHeader);

        DomainGuardrailService.GuardrailResult guardrail = domainGuardrailService.evaluate(question, previousQuestion);
        if (!guardrail.isAllowed()) {
            return QueryResponse.builder()
                    .domain(domain)
                    .sql(null)
                    .columns(List.of())
                    .rows(List.of())
                    .summary(guardrail.getRejectionMessage())
                    .warnings(List.of("Out of domain"))
                    .elapsedMs(0)
                    .conversationId(request.getConversationId())
                    .contextInfo(ContextInfoDTO.builder()
                            .guardrailPassed(false)
                            .defaultContext(ContextInfoDTO.DefaultContext.builder()
                                    .domain(domain.name())
                                    .build())
                            .build())
                    .build();
        }

        int requestedMaxRows = request.getMaxRows() != null && request.getMaxRows() > 0
                ? request.getMaxRows()
                : defaultMaxRows;
        int maxRows = Math.min(requestedMaxRows, Math.max(1, defaultMaxRows));

        SchemaMetadataResponse schema = metadataCache.get(domain)
                .orElseThrow(() -> new IllegalStateException("Schema metadata not available for " + domain));

        databaseInspectionService.enrichDomainMetadata(domain);

        String schemaDdl = schemaPromptBuilder.buildSchemaDdl(schema);
        List<String> tablesLoaded = schema.getTables() != null
                ? schema.getTables().stream().map(t -> t.getName()).filter(n -> !n.contains("_p_")).toList()
                : List.of();

        var preparation = queryPreparationService.prepare(request, verifiedPreviousSql, schemaDdl, maxTokensSql, maxRows);
        String extractedSql = preparation.sql();
        String directAnswer = preparation.directAnswer();
        String rejectReason = preparation.rejectReason();
        List<String> accumulatedChunks = preparation.chunks();
        List<String> accumulatedObservations = preparation.observations();
        List<ContextInfoDTO.ToolCallTrace> toolCallTraces = preparation.tools();

        if (rejectReason != null && (extractedSql == null || extractedSql.isBlank())) {
            return QueryResponse.builder()
                    .domain(domain)
                    .sql(null)
                    .columns(List.of())
                    .rows(List.of())
                    .summary(rejectReason)
                    .warnings(List.of("Query declined by clinical model"))
                    .elapsedMs(0)
                    .conversationId(request.getConversationId())
                    .contextInfo(ContextInfoDTO.builder()
                            .guardrailPassed(true)
                            .defaultContext(ContextInfoDTO.DefaultContext.builder()
                                    .domain(domain.name())
                                    .tablesLoaded(tablesLoaded)
                                    .build())
                            .toolCalls(toolCallTraces)
                            .build())
                    .build();
        }

        if (directAnswer != null && !directAnswer.isBlank()) {
            var context = ContextInfoDTO.builder()
                    .guardrailPassed(true)
                    .defaultContext(ContextInfoDTO.DefaultContext.builder()
                            .domain(domain.name())
                            .tablesLoaded(tablesLoaded)
                            .build())
                    .toolCalls(toolCallTraces)
                    .build();
            var emptyResult = QueryExecutionResponse.builder().columns(List.of()).rows(List.of()).build();
            String conversationId = queryConversationService.saveTurn(
                    request, userIdHeader, null, directAnswer, emptyResult, context);
            return QueryResponse.builder()
                    .domain(domain)
                    .columns(List.of())
                    .rows(List.of())
                    .summary(directAnswer)
                    .warnings(List.of())
                    .elapsedMs(0)
                    .conversationId(conversationId)
                    .contextInfo(context)
                    .build();
        }

        if (extractedSql == null || extractedSql.isBlank()) {
            StringBuilder augmentedDdl = new StringBuilder(schemaDdl);
            if (!accumulatedObservations.isEmpty()) {
                augmentedDdl.append("\n\n-- Verified Database Observations from Tools (Use these exact literal values/casing):\n");
                for (String obs : accumulatedObservations) {
                    augmentedDdl.append("-- ").append(obs).append("\n");
                }
            }
            if (!accumulatedChunks.isEmpty()) {
                augmentedDdl.append("\n\n-- Retrieved Medical Knowledge Chunks:\n");
                for (String chunk : accumulatedChunks) {
                    augmentedDdl.append("-- ").append(chunk).append("\n");
                }
            }
            LlmSqlResponse sqlResponse = llmClient.generateSql(LlmSqlRequest.builder()
                    .question(question.trim())
                    .previousQuestion(request.getPreviousQuestion())
                    .previousSql(verifiedPreviousSql)
                    .schemaDdl(augmentedDdl.toString())
                    .domain(domain.name())
                    .maxTokens(maxTokensSql)
                    .build());
            extractedSql = sqlResponse != null ? sqlResponse.getSql() : "";
        }

        if (extractedSql == null || extractedSql.isBlank()) {
            throw new IllegalStateException("LLM returned an empty SQL query");
        }

        SqlValidationResult validationResult = null;
        QueryExecutionResponse executionResponse = null;
        String currentSql = extractedSql;
        int sqlAttempts = 0;

        for (int attempt = 0; attempt <= maxRetries; attempt++) {
            sqlAttempts++;
            try {
                log.info("Executing validated query domain={} attempt={} maxAttempts={}", domain, attempt + 1, maxRetries + 1);
                if (currentSql.matches("(?is).*\\bwhere\\b.*\\bresult_is_preliminary\\b.*")
                        && !question.matches("(?is).*\\b(?:preliminary|final|finalized)\\b.*")) {
                    throw new IllegalArgumentException(
                            "Remove the preliminary-status filter. The question does not request a status restriction.");
                }
                if (question.matches("(?is).*(?:most|highest|lowest|least).*")
                        && !question.matches("(?is).*\\b(?:top|bottom|single|only|one)\\b.*")
                        && currentSql.matches("(?is).*\\border\\s+by\\b.*\\blimit\\s+1\\s*;?\\s*$")) {
                    throw new IllegalArgumentException(
                            "LIMIT 1 drops tied winners. Rank by the unrounded metric in a CTE and filter rank = 1.");
                }
                boolean requiresBothDrugs = "CLINICAL".equals(domain.name())
                        && question.matches("(?is).*\\bcultures?\\b.*\\bresistan(?:t|ce)\\s+to\\s+both\\b.*");
                validationResult = requiresBothDrugs
                        ? sqlValidator.validate(currentSql, schema, maxRows, true)
                        : sqlValidator.validate(currentSql, schema, maxRows);

                executionResponse = domainQueryClient.execute(domain,
                        QueryExecutionRequest.builder()
                                .sql(validationResult.getSql())
                                .maxRows(maxRows)
                                .build());

                break;
            } catch (Exception exc) {
                log.warn("SQL execution failed on attempt {}: {}", attempt + 1, exc.getMessage());
                if (attempt == maxRetries) {
                    throw new IllegalStateException("Query execution failed after " + (maxRetries + 1) + " attempts: " + exc.getMessage(), exc);
                }

                LlmSqlResponse repaired = llmClient.repairSql(LlmSqlRepairRequest.builder()
                        .question(question)
                        .failedSql(currentSql)
                        .errorMessage(sanitizeDatabaseErrorMessage(exc.getMessage()))
                        .schemaDdl(schemaDdl)
                        .build());

                if (repaired == null || repaired.getSql() == null || repaired.getSql().isBlank()) {
                    throw new IllegalStateException("LLM failed to repair query", exc);
                }
                if (currentSql.strip().equals(repaired.getSql().strip())) {
                    log.warn("SQL repair made no changes domain={} attempt={}", domain, attempt + 1);
                    throw new IllegalStateException("LLM SQL repair returned an unchanged query", exc);
                }
                currentSql = repaired.getSql();
            }
        }

        if (executionResponse == null || validationResult == null) {
            throw new IllegalStateException("Query execution produced no result");
        }

        LlmSummaryResponse summaryResponse = llmClient.summarize(LlmSummaryRequest.builder()
                .domain(domain.name())
                .question(question)
                .sql(validationResult.getSql())
                .rows(executionResponse.getRows())
                .maxTokens(maxTokensSummary)
                .build());

        List<String> warnings = new ArrayList<>(validationResult.getWarnings());
        if (executionResponse.getWarning() != null && !executionResponse.getWarning().isBlank()) {
            warnings.add(executionResponse.getWarning());
        }

        ContextInfoDTO contextInfo = ContextInfoDTO.builder()
                .guardrailPassed(true)
                .defaultContext(ContextInfoDTO.DefaultContext.builder()
                        .domain(domain.name())
                        .tablesLoaded(tablesLoaded)
                        .build())
                .toolCalls(toolCallTraces)
                .sqlAttempts(sqlAttempts)
                .build();

        String conversationId = queryConversationService.saveTurn(request, userIdHeader,
                validationResult.getSql(), summaryResponse.getSummary(), executionResponse, contextInfo);

        return QueryResponse.builder()
                .domain(domain)
                .sql(validationResult.getSql())
                .columns(executionResponse.getColumns())
                .rows(executionResponse.getRows())
                .summary(summaryResponse.getSummary())
                .warnings(warnings)
                .elapsedMs(executionResponse.getElapsedMs())
                .conversationId(conversationId)
                .contextInfo(contextInfo)
                .build();
    }

    public void refreshMetadata(boolean includeExtras) {
        metadataSyncService.refreshAll(includeExtras);
    }

    private String sanitizeDatabaseErrorMessage(String error) {
        if (error == null) return "Database execution error";
        String clean = error.replaceAll("(?i)```[a-z]*|```|<[^>]*>", " ")
                            .replaceAll("[\\r\\n]+", " ")
                            .trim();
        if (clean.length() > 250) {
            clean = clean.substring(0, 250);
        }
        return clean;
    }
}
