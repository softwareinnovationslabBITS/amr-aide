package com.aide.ingestion.service;

import com.aide.ingestion.dto.*;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;

import java.util.*;

@Service
@RequiredArgsConstructor
public class MappingPreviewService {
    private final GroovySandboxRunner sandboxRunner;
    private final DeclarativeMappingExecutor declarativeExecutor;
    private final CanonicalRecordEnricher canonicalRecordEnricher;

    public List<Map<String, Object>> executePreview(
            MappingPlanDto plan,
            List<Map<String, Object>> inputRows,
            Map<String, Object> referenceMaps,
            String domain)
            throws Exception {
        if (plan.getVersion() != 1)
            throw new IllegalArgumentException("Unsupported mapping plan version");
        String script = plan.getTransformerScript();
        com.aide.ingestion.transform.DataTransformer groovy =
                script == null || script.isBlank() ? null : sandboxRunner.compileIsolated(script);
        List<Map<String, Object>> output = new ArrayList<>();
        try {
            for (Map<String, Object> input : inputRows) {
                List<Map<String, Object>> interim =
                        plan.getSteps() == null || plan.getSteps().isEmpty()
                                ? List.of(new LinkedHashMap<>(input))
                                : declarativeExecutor.execute(plan, input);
                List<Map<String, Object>> current = new ArrayList<>();
                if (groovy == null) current.addAll(interim);
                else
                    for (Map<String, Object> row : interim) {
                        List<Map<String, Object>> transformed =
                                groovy.transform(row, referenceMaps);
                        if (transformed != null) {
                            current.addAll(transformed);
                        }
                    }
                canonicalRecordEnricher.enrich(
                        domain,
                        "CLINICAL".equalsIgnoreCase(domain)
                                ? ClinicalSourceBindings.enrichmentInput(input, plan)
                                : input,
                        current,
                        referenceMaps);
                if ("CLINICAL".equalsIgnoreCase(domain))
                    current.forEach(
                            row -> {
                                ClinicalSourceBindings.applyContext(input, row, plan);
                                ClinicalSourceBindings.validate(input, row, plan);
                            });
                current.forEach(
                        row -> {
                            CanonicalRecordValidator.validate(domain, row);
                            ClinicalMappingCoverageValidator.validate(domain, input, row);
                            SurveillanceMappingCoverageValidator.validate(
                                    domain, input, row, referenceMaps);
                        });
                output.addAll(current);
            }
            return output;
        } finally {
            if (groovy != null) groovy.close();
        }
    }

    public void preCheckDomainFeasibility(SampledFileBundle bundle) {
        if (bundle == null) {
            throw new IllegalArgumentException(
                    "No file bundle provided for domain feasibility check.");
        }
        List<String> headers = bundle.getHeaders();
        if (bundle.isMultiFileZip()) return;

        if (headers == null || headers.isEmpty()) {
            throw new IllegalArgumentException(
                    "Uploaded file contains no readable columns or headers.");
        }

        List<String> lowerHeaders =
                headers.stream()
                        .filter(Objects::nonNull)
                        .map(h -> h.toLowerCase(Locale.ROOT))
                        .toList();

        String domain =
                bundle.getDomain() != null
                        ? bundle.getDomain().toUpperCase(Locale.ROOT)
                        : "SURVEILLANCE";

        if ("SURVEILLANCE".equals(domain)) {
            boolean hasIsolateIndicator =
                    lowerHeaders.stream()
                            .anyMatch(
                                    h ->
                                            h.contains("isolate")
                                                    || h.contains("sample")
                                                    || h.contains("strain")
                                                    || h.contains("key")
                                                    || h.contains("accession")
                                                    || h.contains("id")
                                                    || h.contains("specimen"));
            boolean hasOrganismIndicator =
                    lowerHeaders.stream()
                            .anyMatch(
                                    h ->
                                            h.contains("species")
                                                    || h.contains("organism")
                                                    || h.contains("pathogen")
                                                    || h.contains("genus")
                                                    || h.contains("bug")
                                                    || h.contains("bacteria"));
            boolean hasAstIndicator = hasAstColumnsInHeaders(headers);

            if (!hasIsolateIndicator && !hasOrganismIndicator && !hasAstIndicator) {
                throw new IllegalArgumentException(
                        "Uploaded dataset does not match the AMR SURVEILLANCE domain: No isolate"
                            + " identifiers, bacterial organisms, or antibiotic susceptibility test"
                            + " columns were detected. Please upload an AMR surveillance dataset or"
                            + " verify the selected domain.");
            }
        } else if ("CLINICAL".equals(domain)) {
            if (bundle.getSourcePlan() == null) {
                throw new IllegalArgumentException(
                        "Select and validate clinical source fields before generating a"
                            + " transformation");
            }
        } else if ("GENOMIC".equals(domain)) {
            boolean hasGenomicIndicator =
                    lowerHeaders.stream()
                            .anyMatch(
                                    h ->
                                            h.contains("gene")
                                                    || h.contains("isolate")
                                                    || h.contains("sample")
                                                    || h.contains("coverage")
                                                    || h.contains("identity")
                                                    || h.contains("contig")
                                                    || h.contains("organism")
                                                    || h.contains("accession"));

            if (!hasGenomicIndicator) {
                throw new IllegalArgumentException(
                        "Uploaded dataset does not match the AMR GENOMIC domain: No gene markers,"
                            + " genomic identifiers, or coverage metrics were detected. Please"
                            + " upload a genomic AMR dataset or verify the selected domain.");
            }
        }
    }

    public void validateMandatoryCanonicalFields(
            String domain, List<Map<String, Object>> previewRows, SampledFileBundle bundle) {
        if (previewRows == null || previewRows.isEmpty()) {
            throw new IllegalArgumentException(
                    "Mapping produced no canonical preview rows. Review the source fields and"
                        + " mapping.");
        }
        for (Map<String, Object> row : previewRows) CanonicalRecordValidator.validate(domain, row);
    }

    private boolean hasAstColumnsInHeaders(List<String> headers) {
        if (headers == null || headers.isEmpty()) return false;
        return headers.stream()
                .filter(Objects::nonNull)
                .anyMatch(
                        h -> {
                            String l = h.toLowerCase(Locale.ROOT);
                            return l.endsWith("_i")
                                    || l.endsWith("_interpretation")
                                    || l.contains("susceptibility")
                                    || l.contains("interpretation")
                                    || l.contains("antibiotic");
                        });
    }
}
