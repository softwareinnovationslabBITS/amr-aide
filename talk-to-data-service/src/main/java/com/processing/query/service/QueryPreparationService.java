package com.processing.query.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.processing.query.dto.ContextInfoDTO;
import com.processing.query.dto.QueryRequest;
import com.processing.query.model.QueryDomain;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Slf4j
public class QueryPreparationService {
    private final LlmClient llmClient;
    private final DatabaseInspectionService databaseInspectionService;
    private final TaxonomyResolutionService taxonomyResolutionService;
    private final VectorDbService vectorDbService;
    private final ObjectMapper objectMapper;

    public record Preparation(String sql, String directAnswer, String rejectReason,
            List<String> chunks, List<String> observations, List<ContextInfoDTO.ToolCallTrace> tools) { }

    public Preparation prepare(QueryRequest request, String verifiedPreviousSql, String schemaDdl,
            int maxTokensSql, int maxRows) {
        String question = request.getQuestion();
        QueryDomain domain = request.getDomain();
        List<ContextInfoDTO.ToolCallTrace> toolCallTraces = new ArrayList<>();
        List<String> accumulatedChunks = new ArrayList<>();
        List<String> accumulatedObservations = new ArrayList<>();
        Set<String> searchedKeywords = new HashSet<>();
        String extractedSql = null;
        String directAnswer = null;
        String rejectReason = null;

        int targetLimit = 5;
        int targetOffset = 0;
        if (verifiedPreviousSql != null && !verifiedPreviousSql.isBlank()) {
            String trimmedQ = question.trim().toLowerCase(Locale.ROOT);
            java.util.regex.Matcher m = java.util.regex.Pattern
                    .compile("^(?:show\\s+)?(?:the\\s+)?(?:give\\s+me\\s+)?next(?:\\s+(\\d+))?(?:\\s+rows?|\\s+pathogens?|\\s+results?|\\s+items?|\\s+more)?$")
                    .matcher(trimmedQ);
            if (m.matches() || trimmedQ.equals("next") || trimmedQ.equals("more") || trimmedQ.equals("next page") || trimmedQ.equals("load more")) {
                int requestedCount = 0;
                if (m.matches() && m.group(1) != null) {
                    try {
                        requestedCount = Integer.parseInt(m.group(1));
                    } catch (Exception ignored) {}
                }

                int prevLimit = 5;
                int prevOffset = 0;
                String prevSql = verifiedPreviousSql;
                java.util.regex.Matcher limMatch = java.util.regex.Pattern.compile("(?i)\\bLIMIT\\s+(\\d+)").matcher(prevSql);
                if (limMatch.find()) {
                    try {
                        prevLimit = Integer.parseInt(limMatch.group(1));
                    } catch (Exception ignored) {}
                }
                java.util.regex.Matcher offMatch = java.util.regex.Pattern.compile("(?i)\\bOFFSET\\s+(\\d+)").matcher(prevSql);
                if (offMatch.find()) {
                    try {
                        prevOffset = Integer.parseInt(offMatch.group(1));
                    } catch (Exception ignored) {}
                }
                targetLimit = Math.min(requestedCount > 0 ? requestedCount : prevLimit, maxRows);
                targetOffset = Math.toIntExact(Math.min((long) prevOffset + prevLimit, Integer.MAX_VALUE));

                String cleanSql = prevSql.replaceAll("(?i)\\s*\\bLIMIT\\s+\\d+(\\s+OFFSET\\s+\\d+)?", "")
                                         .replaceAll("(?i)\\s*\\bOFFSET\\s+\\d+(\\s+LIMIT\\s+\\d+)?", "")
                                         .trim();
                extractedSql = cleanSql + " LIMIT " + targetLimit + " OFFSET " + targetOffset;
                log.info("Detected pagination follow-up: advancing to LIMIT {} OFFSET {}", targetLimit, targetOffset);
            }
        }

        if (extractedSql == null) {
            for (int turn = 0; turn < 4; turn++) {
                StringBuilder promptBuilder = new StringBuilder();
                promptBuilder.append(TtdPrompts.PREPARATION_TASK);
                promptBuilder.append("User Question: ").append(question).append("\n\n");
                if (request.getPreviousQuestion() != null && !request.getPreviousQuestion().isBlank()) {
                    promptBuilder.append("Previous Question: ").append(request.getPreviousQuestion()).append("\n");
                }
                if (verifiedPreviousSql != null && !verifiedPreviousSql.isBlank()) {
                    promptBuilder.append("Previous SQL Query: ").append(verifiedPreviousSql).append("\n");
                    promptBuilder.append(TtdPrompts.FOLLOWUP_PREPARATION);
                }

                promptBuilder.append("### Database Schema:\n").append(schemaDdl).append("\n\n");

                if (!accumulatedObservations.isEmpty()) {
                    promptBuilder.append("### Tool Observations Received So Far (USE THESE EXACT VALUES IN YOUR SQL):\n");
                    for (String obs : accumulatedObservations) {
                        promptBuilder.append("- ").append(obs).append("\n");
                    }
                    promptBuilder.append(TtdPrompts.TOOL_GUIDANCE);
                }

                promptBuilder.append(TtdPrompts.PREPARATION_ACTIONS);

                try {
                    String llmOutput = llmClient.generate(promptBuilder.toString(), maxTokensSql, "json");
                    if (llmOutput == null || llmOutput.isBlank()) {
                        break;
                    }

                    Map<String, Object> decision = objectMapper.readValue(llmOutput,
                            new com.fasterxml.jackson.core.type.TypeReference<Map<String, Object>>() { });

                    if (decision != null) {
                        String action = decision.get("action") != null ? decision.get("action").toString().toLowerCase(Locale.ROOT) : "";

                        if (action.contains("reject") && decision.containsKey("reason")) {
                            rejectReason = String.valueOf(decision.get("reason"));
                            break;
                        }

                        if ((action.contains("direct_answer") || action.contains("answer")) && (decision.containsKey("answer") || decision.containsKey("response"))) {
                            directAnswer = decision.get("answer") != null ? decision.get("answer").toString().trim() : decision.get("response").toString().trim();
                            break;
                        }

                        if (action.contains("resolve_taxonomy") || action.contains("taxonomy")) {
                            String term = decision.get("term") != null ? decision.get("term").toString().trim()
                                    : (decision.get("name") != null ? decision.get("name").toString().trim() : "");
                            Map<String, Object> tax = taxonomyResolutionService.resolveTaxonomy(term);
                            String obsJson = objectMapper.writeValueAsString(tax);
                            accumulatedObservations.add("resolve_taxonomy(" + term + ") -> " + obsJson);
                            log.info("Agent invoked resolve_taxonomy on '{}' (turn {}/4)", term, turn + 1);
                            toolCallTraces.add(ContextInfoDTO.ToolCallTrace.builder()
                                    .turn(turn + 1)
                                    .toolName("resolve_taxonomy")
                                    .arguments(Map.of("term", term))
                                    .observation(tax)
                                    .build());
                            continue;
                        }

                        if (action.contains("describe")) {
                            String tbl = decision.get("table") != null ? decision.get("table").toString().trim()
                                    : (decision.get("tableName") != null ? decision.get("tableName").toString().trim() : "");
                            Map<String, Object> desc = databaseInspectionService.describeTable(domain, tbl);
                            String obsJson = objectMapper.writeValueAsString(desc);
                            accumulatedObservations.add("describe_table(" + tbl + ") -> " + obsJson);
                            log.info("Agent invoked describe_table on '{}' (turn {}/4)", tbl, turn + 1);
                            toolCallTraces.add(ContextInfoDTO.ToolCallTrace.builder()
                                    .turn(turn + 1)
                                    .toolName("describe_table")
                                    .arguments(Map.of("table", tbl))
                                    .observation(desc)
                                    .build());
                            continue;
                        }

                        if (action.contains("unique") || action.contains("get_unique_values")) {
                            if (decision.get("checks") instanceof List) {
                                List<?> checks = (List<?>) decision.get("checks");
                                for (Object chk : checks) {
                                    if (chk instanceof Map<?, ?> m) {
                                        String tbl = m.get("table") != null ? m.get("table").toString().trim() : "";
                                        String col = m.get("column") != null ? m.get("column").toString().trim() : "";
                                        String pfx = m.get("prefix") != null ? m.get("prefix").toString().trim() : null;
                                        Map<String, Object> uVals = databaseInspectionService.getUniqueValues(domain, tbl, col, pfx, 25);
                                        log.info("Agent invoked get_unique_values domain={} table={} column={} turn={} batched=true", domain, tbl, col, turn + 1);
                                        String obsJson = objectMapper.writeValueAsString(uVals);
                                        accumulatedObservations.add("get_unique_values(" + tbl + "." + col + ") -> " + obsJson);
                                        toolCallTraces.add(ContextInfoDTO.ToolCallTrace.builder()
                                                .turn(turn + 1)
                                                .toolName("get_unique_values")
                                                .arguments(pfx == null ? Map.of("table", tbl, "column", col)
                                                : Map.of("table", tbl, "column", col, "prefix", pfx))
                                                .observation(uVals)
                                                .build());
                                    }
                                }
                                continue;
                            }
                            String tbl = decision.get("table") != null ? decision.get("table").toString().trim()
                                    : (decision.get("tableName") != null ? decision.get("tableName").toString().trim() : "");
                            String col = decision.get("column") != null ? decision.get("column").toString().trim()
                                    : (decision.get("columnName") != null ? decision.get("columnName").toString().trim() : "");
                            String pfx = decision.containsKey("prefix") && decision.get("prefix") != null ? String.valueOf(decision.get("prefix")).trim() : null;
                            Map<String, Object> uVals = databaseInspectionService.getUniqueValues(domain, tbl, col, pfx, 25);
                            String obsJson = objectMapper.writeValueAsString(uVals);
                            accumulatedObservations.add("get_unique_values(" + tbl + "." + col + ") -> " + obsJson);
                            log.info("Agent invoked get_unique_values on '{}.{}' (turn {}/4)", tbl, col, turn + 1);
                            toolCallTraces.add(ContextInfoDTO.ToolCallTrace.builder()
                                    .turn(turn + 1)
                                    .toolName("get_unique_values")
                                    .arguments(pfx == null ? Map.of("table", tbl, "column", col)
                                                : Map.of("table", tbl, "column", col, "prefix", pfx))
                                    .observation(uVals)
                                    .build());
                            continue;
                        }

                        if (action.contains("sample")) {
                            String tbl = decision.get("table") != null ? decision.get("table").toString().trim()
                                    : (decision.get("tableName") != null ? decision.get("tableName").toString().trim() : "");
                            int lim = 2;
                            if (decision.containsKey("limit")) {
                                try { lim = Integer.parseInt(decision.get("limit").toString()); } catch (Exception ignored) {}
                            }
                            Map<String, Object> sRows = databaseInspectionService.sampleRows(domain, tbl, lim);
                            String obsJson = objectMapper.writeValueAsString(sRows);
                            accumulatedObservations.add("sample_rows(" + tbl + ") -> " + obsJson);
                            log.info("Agent invoked sample_rows on '{}' (turn {}/4)", tbl, turn + 1);
                            toolCallTraces.add(ContextInfoDTO.ToolCallTrace.builder()
                                    .turn(turn + 1)
                                    .toolName("sample_rows")
                                    .arguments(Map.of("table", tbl, "limit", lim))
                                    .observation(sRows)
                                    .build());
                            continue;
                        }

                        if ((action.contains("search") || action.contains("knowledge")) && decision.get("keywords") instanceof List) {
                            List<?> rawKeywords = (List<?>) decision.get("keywords");
                            List<String> newKeywords = new ArrayList<>();
                            for (Object kw : rawKeywords) {
                                if (kw != null) {
                                    String cleanKw = kw.toString().trim();
                                    if (!cleanKw.isBlank() && searchedKeywords.add(cleanKw.toLowerCase(Locale.ROOT))) {
                                        newKeywords.add(cleanKw);
                                    }
                                }
                            }

                            if (!newKeywords.isEmpty()) {
                                log.info("Agent invoked search_knowledge domain={} turn={} keywordCount={}", domain, turn + 1, newKeywords.size());
                                List<ContextInfoDTO.ToolChunkSnippet> snippets =
                                        vectorDbService.searchSnippetsByKeywords("medical_info", newKeywords, 2);
                                List<String> chunks = snippets == null ? List.of() : snippets.stream()
                                        .map(snippet -> snippet.getTitle() + ": " + snippet.getPreview()).toList();

                                if (chunks != null && !chunks.isEmpty()) {
                                    accumulatedChunks.addAll(chunks);
                                    accumulatedObservations.add("search_knowledge(" + newKeywords + ") -> " + chunks);
                                }

                                toolCallTraces.add(ContextInfoDTO.ToolCallTrace.builder()
                                        .turn(turn + 1)
                                        .toolName("search_knowledge")
                                        .keywords(newKeywords)
                                        .chunksCount(snippets != null ? snippets.size() : 0)
                                        .chunks(snippets != null ? snippets : List.of())
                                        .build());

                                continue;
                            }
                        }

                        if (action.contains("search_past_queries") || action.contains("search_exemplars") || action.contains("past_queries")) {
                            String searchQuery = decision.containsKey("query") ? decision.get("query").toString() : question;
                            log.info("Agent invoked search_past_queries domain={} turn={}", domain, turn + 1);
                            List<String> exemplars = vectorDbService.searchExemplars(searchQuery, 2);
                            List<ContextInfoDTO.ToolChunkSnippet> snippets =
                                    vectorDbService.searchSnippetsByKeywords("ttd_verified_exemplars", List.of(searchQuery), 2);

                            if (exemplars != null && !exemplars.isEmpty()) {
                                accumulatedObservations.add("search_past_queries('" + searchQuery + "') -> Found verified SQL pattern: " + String.join(" | ", exemplars));
                            } else {
                                accumulatedObservations.add("search_past_queries('" + searchQuery + "') -> No verified past queries found matching '" + searchQuery + "'. Proceed with schema inspection or SQL generation.");
                            }

                            toolCallTraces.add(ContextInfoDTO.ToolCallTrace.builder()
                                    .turn(turn + 1)
                                    .toolName("search_past_queries")
                                    .keywords(List.of(searchQuery))
                                    .chunksCount(snippets != null ? snippets.size() : 0)
                                    .chunks(snippets != null ? snippets : List.of())
                                    .build());

                            continue;
                        }

                        if (decision.containsKey("sql")) {
                            extractedSql = String.valueOf(decision.get("sql")).trim();
                            break;
                        }
                    }
                } catch (Exception e) {
                    log.warn("Error during Agent tool loop round {}: {}", turn + 1, e.getMessage());
                    break;
                }
            }
        }

        return new Preparation(extractedSql, directAnswer, rejectReason,
                accumulatedChunks, accumulatedObservations, toolCallTraces);
    }
}
