package com.aide.ingestion.service;

import com.aide.ingestion.dto.MappingPlanDto;
import com.aide.ingestion.reader.ClinicalArchiveCatalog;
import com.fasterxml.jackson.databind.*;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import java.io.File;
import java.util.*;

/** Iterates over measured source evidence; the model never executes joins or SQL. */
@Service
@RequiredArgsConstructor
@Slf4j
public class ClinicalArchivePlanner {
    private final ClinicalArchiveCatalog catalog;
    private final OllamaMappingClient model;
    private final MappingPromptEvidence evidence;
    private final ObjectMapper objectMapper;
    private final ClinicalBundlePreview bundlePreview;

    @Value("${ingestion.ai.planning-output-tokens:4096}")
    private int outputTokens = 4096;

    @Value("${ingestion.ai.max-attempts:3}")
    private int repairAttempts = 3;

    public record Inspection(
            String type,
            String leftFile,
            List<String> leftKeys,
            String rightFile,
            List<String> rightKeys) {}

    public record Decision(
            String status, MappingPlanDto plan, List<Inspection> inspections, String message) {}

    private void strengthenWardLookup(File file, MappingPlanDto plan,
            List<ClinicalArchiveCatalog.Table> tables, Map<String, ?> settings) throws Exception {
        var ward = plan.getFieldSources().get("ward");
        if (ward == null) return;
        var sources = ClinicalSourceLayout.sources(plan);
        for (var join : plan.getJoins()) {
            if (!join.getRelation().equals(ward.getRelation()) || join.getTemporal() != null
                    || join.getCardinality() != com.aide.ingestion.dto.MappingJoinDto.Cardinality.ONE) continue;
            String parent = sources.get(join.getParentRelation());
            var candidates = catalog.candidates(tables).stream()
                    .filter(candidate -> Objects.equals(parent, candidate.leftFile())
                            && join.getSourceFile().equals(candidate.rightFile())
                            && extendsJoin(join, candidate))
                    .sorted(Comparator.comparingInt(
                            (ClinicalArchiveCatalog.Comparison candidate) -> candidate.leftKeys().size())
                            .reversed())
                    .toList();
            if (candidates.isEmpty()) continue;
            var current = bundlePreview.compare(file, tables, parent, join.getDrivingKeys(),
                    join.getSourceFile(), join.getRelatedKeys(), settings);
            if (current.multipleMatchRows() == 0) continue;
            for (var candidate : candidates) {
                var refined = bundlePreview.compare(file, tables, parent, candidate.leftKeys(),
                        join.getSourceFile(), candidate.rightKeys(), settings);
                if (refined.multipleMatchRows() == 0 && refined.matchedRows() == current.matchedRows()) {
                    join.setDrivingKeys(List.copyOf(candidate.leftKeys()));
                    join.setRelatedKeys(List.copyOf(candidate.rightKeys()));
                    break;
                }
            }
        }
    }

    private static boolean extendsJoin(com.aide.ingestion.dto.MappingJoinDto join,
            ClinicalArchiveCatalog.Comparison candidate) {
        if (join.getDrivingKeys().size() >= candidate.leftKeys().size()
                || join.getDrivingKeys().size() != join.getRelatedKeys().size()) return false;
        for (int index = 0; index < join.getDrivingKeys().size(); index++) {
            int candidateIndex = candidate.leftKeys().indexOf(join.getDrivingKeys().get(index));
            if (candidateIndex < 0 || !join.getRelatedKeys().get(index)
                    .equals(candidate.rightKeys().get(candidateIndex))) return false;
        }
        return true;
    }

    public MappingPlanDto plan(
            File file, Map<String, ?> settings, MappingPlanDto previous, String instruction)
            throws Exception {
        var allTables = catalog.inspect(file, settings);
        var tables = catalog.filterAmrRelevantTables(allTables, instruction);
        Map<String, Object> schema;
        var schemaResource = new ClassPathResource("prompts/clinical-layout-schema.json");
        try (var input = schemaResource.getInputStream()) {
            schema = objectMapper.readValue(input, new com.fasterxml.jackson.core.type.TypeReference<>() {});
        }
        var mapper = objectMapper.copy().enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
        Map<String, Object> facts = new LinkedHashMap<>();
        facts.put("tables", tables);
        Map<String, String> examples = new LinkedHashMap<>();
        for (var table : tables) {
            List<Map<String, Object>> rows =
                    table.rows().stream()
                            .map(
                                    row ->
                                            (Map<String, Object>)
                                                    new LinkedHashMap<String, Object>(row))
                            .toList();
            examples.put(table.file(), evidence.compactSamples(rows, 3));
        }
        facts.put("examples", examples);
        facts.put("sampledComparisons", catalog.comparisonEvidence(tables));
        Map<String, List<String>> headers = new LinkedHashMap<>();
        tables.forEach(
                table ->
                        headers.put(
                                table.file(),
                                table.columns().stream()
                                        .map(ClinicalArchiveCatalog.Column::name)
                                        .toList()));
        var headerHints = new com.aide.ingestion.tools.RelationalJoinInferenceTool();
        Map<String, Object> identifiers = new LinkedHashMap<>();
        headers.forEach(
                (name, columns) -> identifiers.put(name, headerHints.identifierHints(columns)));
        facts.put("identifierRoleHints", identifiers);
        facts.put("unverifiedHeaderHints", headerHints.infer(headers).toPromptGuidance());
        if (previous != null) {
            var selected = mapper.convertValue(previous, MappingPlanDto.class);
            selected.setTransformerScript(null);
            selected.setValidation(null);
            facts.put("previousPlan", selected);
        }
        if (instruction != null)
            facts.put("requestedChange", evidence.sanitizePromptInput(instruction));
        List<Object> inspections = new ArrayList<>();
        Set<String> inspected = new HashSet<>(), failed = new HashSet<>();
        String diagnostic = "";
        int failures = 0;
        boolean reviewConfirmed = false;
        MappingPlanDto lastPlan = previous;
        while (!Thread.currentThread().isInterrupted()) {
            if (lastPlan != null && lastPlan != previous) {
                var selection = mapper.convertValue(lastPlan, MappingPlanDto.class);
                selection.setTransformerScript(null);
                selection.setValidation(null);
                facts.put("currentSelection", selection);
            }
            facts.put("additionalEvidence", inspections);
            facts.put("diagnostic", diagnostic);
            String user = mapper.writeValueAsString(facts);
            String system = IngestionPrompts.CLINICAL_LAYOUT;
            evidence.ensurePromptSectionFits(
                    "clinical source analysis", system + user, outputTokens);
            String response = null;
            try {
                response =
                        model.completeTask("clinical-layout", system, user, outputTokens, schema);
                Decision decision = mapper.readValue(response, Decision.class);
                if (decision.plan() != null) lastPlan = decision.plan();
                if ("NEEDS_REVIEW".equals(decision.status())) {
                    if (reviewConfirmed)
                        throw new LayoutReviewException(decision.message(), lastPlan);
                    reviewConfirmed = true;
                    facts.put("reviewDiagnosis", Objects.toString(decision.message(), ""));
                    diagnostic = IngestionPrompts.CLINICAL_LAYOUT_REVIEW;
                    continue;
                }
                if ("INSPECT".equals(decision.status())) {
                    if (decision.inspections() == null || decision.inspections().isEmpty())
                        throw new IllegalArgumentException(
                                "Select an inspection to obtain new evidence");
                    int count = inspections.size();
                    for (Inspection request : decision.inspections()) {
                        String identity = mapper.writeValueAsString(request);
                        if (inspected.contains(identity)) continue;
                        Object result;
                        if ("COMPARE".equals(request.type())) {
                            result =
                                    bundlePreview.compare(
                                            file,
                                            tables,
                                            request.leftFile(),
                                            request.leftKeys(),
                                            request.rightFile(),
                                            request.rightKeys(),
                                            settings);
                        } else if ("SAMPLE".equals(request.type())) {
                            var table = ClinicalArchiveCatalog.table(tables, request.leftFile());
                            ClinicalArchiveCatalog.validateColumns(table, request.leftKeys());
                            List<Map<String, Object>> rows =
                                    table.rows().stream()
                                            .map(
                                                    row -> {
                                                        Map<String, Object> selected =
                                                                new LinkedHashMap<>();
                                                        request.leftKeys()
                                                                .forEach(
                                                                        key ->
                                                                                selected.put(
                                                                                        key,
                                                                                        row.get(
                                                                                                key)));
                                                        return selected;
                                                    })
                                            .toList();
                            result =
                                    Map.of(
                                            "file",
                                            table.file(),
                                            "columns",
                                            request.leftKeys(),
                                            "examples",
                                            evidence.compactSamples(rows, 4));
                        } else
                            throw new IllegalArgumentException(
                                    "Supported inspections are COMPARE and SAMPLE");
                        inspected.add(identity);
                        inspections.add(Map.of("request", request, "result", result));
                        log.info("Ingestion tool call traceId={} tool={}",
                                org.slf4j.MDC.get("traceId"), request.type());
                    }
                    if (count == inspections.size())
                        throw new LayoutReviewException(
                                "Clinical analysis repeated inspections without new evidence;"
                                    + " review the unresolved relationship",
                                lastPlan);
                    diagnostic = "Use the additional evidence to resolve the remaining choices.";
                    log.info(
                            "Clinical source analysis added inspections={} files={}",
                            inspections.size() - count,
                            tables.size());
                    continue;
                }
                if (!"READY".equals(decision.status()) || decision.plan() == null)
                    throw new IllegalArgumentException(
                            "Return READY with a source plan, INSPECT, or NEEDS_REVIEW");
                MappingPlanDto plan = decision.plan();
                if (plan.getTransformerScript() != null && !plan.getTransformerScript().isBlank())
                    throw new IllegalArgumentException(
                            "Source planning selects fields and relationships, not code");
                ClinicalSourceLayout.resolveReferences(plan);
                ClinicalSourceBindingValidator.preserveExistingColumns(plan, previous, tables);
                ClinicalSourceBindingValidator.omitCurrentObservationHistory(plan);
                ClinicalSourceBindingValidator.completeExposureBindings(plan, tables);
                strengthenWardLookup(file, plan, tables, settings);
                ClinicalSourceLayout.resolveCardinality(plan, tables);
                ClinicalSourceLayout.preserveHistoryCollections(plan);
                ClinicalSourceLayout.validate(plan, tables);
                plan.setParserSettings(new LinkedHashMap<>(settings));
                bundlePreview
                        .sample(file, plan, 50, settings)
                        .forEach(
                                bundle ->
                                        ClinicalMappingCoverageValidator.validatePrimaryAst(
                                                bundle,
                                                com.aide.ingestion.transform.AstInterpretation
                                                        .parse(
                                                                ClinicalSourceBindings.value(
                                                                        bundle,
                                                                        plan,
                                                                        "susceptibility"))));
                log.info(
                        "Validated clinical source layout files={} driving={} joins={}"
                            + " selectedFields={}",
                        tables.size(),
                        plan.getDrivingFile(),
                        plan.getJoins(),
                        plan.getFieldSources().size());
                return plan;
            } catch (LayoutReviewException exception) {
                throw exception;
            } catch (org.springframework.web.client.ResourceAccessException transportFailure) {
                throw transportFailure;
            } catch (Exception exception) {
                String failureIdentity =
                        response == null
                                ? exception.getClass().getName() + ":" + exception.getMessage()
                                : response;
                if (!failed.add(failureIdentity) || ++failures >= repairAttempts)
                    throw new LayoutReviewException(
                            "Clinical source selection needs review: " + exception.getMessage(),
                            lastPlan);
                diagnostic = exception.getMessage();
                if (exception instanceof ClinicalBundlePreview.JoinPreviewException ambiguity
                        && lastPlan != null) {
                    var join = ambiguity.getJoin();
                    String leftFile =
                            ClinicalSourceLayout.sources(lastPlan).get(join.getParentRelation());
                    List<Inspection> comparisons = new ArrayList<>();
                    comparisons.add(
                            new Inspection(
                                    "COMPARE",
                                    leftFile,
                                    join.getDrivingKeys(),
                                    join.getSourceFile(),
                                    join.getRelatedKeys()));
                    catalog.candidates(tables).stream()
                            .filter(
                                    candidate ->
                                            candidate.leftFile().equals(leftFile)
                                                    && candidate
                                                            .rightFile()
                                                            .equals(join.getSourceFile()))
                            .filter(candidate -> candidate.leftKeys().size() > 1)
                            .forEach(
                                    candidate ->
                                            comparisons.add(
                                                    new Inspection(
                                                            "COMPARE",
                                                            leftFile,
                                                            candidate.leftKeys(),
                                                            join.getSourceFile(),
                                                            candidate.rightKeys())));
                    for (Inspection comparison : comparisons) {
                        String identity = mapper.writeValueAsString(comparison);
                        if (!inspected.add(identity)) continue;
                        var measured =
                                bundlePreview.compare(
                                        file,
                                        tables,
                                        comparison.leftFile(),
                                        comparison.leftKeys(),
                                        comparison.rightFile(),
                                        comparison.rightKeys(),
                                        settings);
                        inspections.add(Map.of("request", comparison, "result", measured));
                        diagnostic +=
                                " Measured candidate "
                                        + measured.leftKeys()
                                        + " -> "
                                        + measured.rightKeys()
                                        + ": matched="
                                        + measured.matchedRows()
                                        + "/"
                                        + measured.sampledLeftRows()
                                        + ", multipleMatches="
                                        + measured.multipleMatchRows()
                                        + ".";
                    }
                    diagnostic +=
                            " Choose keys at the source observation grain using these measurements."
                                + " Do not repeat conflicting keys or drop observations to hide"
                                + " ambiguity.";
                }
                log.info(
                        "Clinical source selection requires repair attempt={} reason={} joins={}",
                        failures,
                        exception.getMessage(),
                        lastPlan == null ? List.of() : lastPlan.getJoins());
            }
        }
        throw new InterruptedException("Clinical source analysis cancelled");
    }

    public static class LayoutReviewException extends IllegalArgumentException {
        private final MappingPlanDto plan;

        public LayoutReviewException(String message, MappingPlanDto plan) {
            super(message == null ? "Clinical source relationships need review" : message);
            this.plan = plan;
        }

        public MappingPlanDto getPlan() {
            return plan;
        }
    }
}
