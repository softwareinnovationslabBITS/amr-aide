package com.aide.ingestion.tools;

import com.aide.ingestion.dto.MappingPlanDto;
import com.aide.ingestion.service.CanonicalRecordValidator;
import com.aide.ingestion.service.ClinicalMappingCoverageValidator;
import com.aide.ingestion.service.GroovySandboxRunner;
import com.aide.ingestion.service.SurveillanceMappingCoverageValidator;
import com.aide.ingestion.transform.DataTransformer;

import lombok.Builder;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.stereotype.Component;

import java.util.*;

/** Reports compilation and preview failures for the mapping repair loop. */
@Component
@RequiredArgsConstructor
@Slf4j
public class SandboxDiagnosticTool {

    private final GroovySandboxRunner sandboxRunner;
    private final FrameworkCodeKnowledgeTool frameworkKnowledgeTool;

    @Data
    @Builder
    public static class DiagnosticReport {
        private boolean success;
        private int evaluatedRows;
        private int producedRows;
        private String errorMessage;
        private List<String> missingMandatoryFields;
        private Map<String, String> candidateSuggestions;
        private String repairPromptTrace;

        public String formatForRepairPrompt() {
            if (repairPromptTrace != null && !repairPromptTrace.isBlank()) {
                return repairPromptTrace;
            }
            return errorMessage != null ? errorMessage : "Unknown sandbox execution failure.";
        }
    }

    public DiagnosticReport diagnose(
            MappingPlanDto plan,
            List<Map<String, Object>> sampleRows,
            Map<String, Object> referenceMaps,
            String domain,
            ColumnSemanticAnalyzerTool.ColumnSemanticsReport semantics) {

        if (plan == null
                || plan.getTransformerScript() == null
                || plan.getTransformerScript().isBlank()) {
            return DiagnosticReport.builder()
                    .success(false)
                    .errorMessage("No Groovy transformer script provided for diagnostic execution.")
                    .build();
        }

        DataTransformer transformer = null;
        try {
            transformer = sandboxRunner.compileIsolated(plan.getTransformerScript());
        } catch (Exception compileEx) {
            log.warn(
                    "Sandbox compilation failed during diagnostic inspection: {}",
                    compileEx.getMessage());
            String errorMsg =
                    compileEx.getMessage() != null ? compileEx.getMessage() : "Compilation failure";
            String frameworkCode = frameworkKnowledgeTool.getRelevantMethodCodeForError(errorMsg);
            String trace =
                    "Compilation failed with error:\n"
                            + errorMsg
                            + "\nEnsure valid Groovy class syntax extending BaseDataTransformer.";
            if (!frameworkCode.isBlank()) {
                trace += "\n\nFRAMEWORK CODE REFERENCE:\n" + frameworkCode;
            }
            return DiagnosticReport.builder()
                    .success(false)
                    .errorMessage("Compilation Error: " + errorMsg)
                    .repairPromptTrace(trace)
                    .build();
        }

        try {
            int inputCount = sampleRows != null ? sampleRows.size() : 0;
            List<Map<String, Object>> outputRows = new ArrayList<>();
            List<String> missingFields = new ArrayList<>();
            Map<String, String> suggestions = new LinkedHashMap<>();

            if (sampleRows != null) {
                for (Map<String, Object> row : sampleRows) {
                    try {
                        List<Map<String, Object>> res = transformer.transform(row, referenceMaps);
                        if (res != null && !res.isEmpty()) {
                            for (Map<String, Object> r : res) {
                                List<String> missing =
                                        CanonicalRecordValidator.missingFields(domain, r);
                                if (!missing.isEmpty()) {
                                    missingFields.addAll(missing);
                                } else {
                                    CanonicalRecordValidator.validate(domain, r);
                                    if ("CLINICAL".equalsIgnoreCase(domain)) {
                                        ClinicalMappingCoverageValidator.validate(domain, row, r);
                                    } else if ("SURVEILLANCE".equalsIgnoreCase(domain)) {
                                        SurveillanceMappingCoverageValidator.validate(
                                                domain, row, r, referenceMaps);
                                    }
                                    outputRows.add(r);
                                }
                            }
                        }
                    } catch (Exception rowEx) {
                        String rowErr =
                                rowEx.getMessage() != null ? rowEx.getMessage() : rowEx.toString();
                        String frameworkCode =
                                frameworkKnowledgeTool.getRelevantMethodCodeForError(rowErr);
                        StringBuilder trace = new StringBuilder();
                        trace.append("Validation failed on sample row with error: ").append(rowErr);
                        if (rowErr.contains("Supplied AST interpretation was changed")) {
                            trace.append(
                                    "\n"
                                        + "- Specific Fix: Map susceptibility strictly from"
                                        + " 'AST_pheno' alone without falling back to secondary"
                                        + " guidelines (like CLSI_2022_pheno). If AST_pheno is"
                                        + " empty/null, assign susceptibility: null.");
                        } else if (rowErr.contains(
                                "Canonical record is missing or has invalid fields: year")) {
                            trace.append(
                                    "\n"
                                        + "- Specific Fix: Check if year is null, 0, or outside"
                                        + " 1900-2100. If so, return [] to discard the record"
                                        + " rather than emitting an invalid year (e.g. 'if (!year"
                                        + " || year < 1900 || year > 2100) return []').");
                        } else if (rowErr.contains("findVal()")) {
                            trace.append(
                                    "\n"
                                        + "- Specific Fix: Ensure the first argument to findVal is"
                                        + " a Map (e.g. findVal(record, ['fieldName'])). Do not"
                                        + " pass closures or method references.");
                        } else if (rowErr.contains("No such property")
                                && rowErr.contains("String")) {
                            trace.append(
                                    "\n"
                                        + "- Specific Fix: findVal returns the field value directly"
                                        + " (e.g. 'def cultureOrderId = findVal(record,"
                                        + " [\"test_uid\"])'). Do not treat the return value of"
                                        + " findVal as a Map like 'cohort[\"test_uid\"]'. Call"
                                        + " findVal directly for each desired field.");
                        }
                        trace.append("\nAddress this issue directly in the transformer script.");
                        if (!frameworkCode.isBlank()) {
                            trace.append("\n\nFRAMEWORK CODE REFERENCE:\n").append(frameworkCode);
                        }
                        String validationRule =
                                frameworkKnowledgeTool.lookupValidationRules(domain);
                        if (!validationRule.isBlank()) {
                            trace.append("\n\nDOMAIN CONTRACT:\n").append(validationRule);
                        }
                        return DiagnosticReport.builder()
                                .success(false)
                                .evaluatedRows(inputCount)
                                .producedRows(outputRows.size())
                                .errorMessage("Validation Error: " + rowErr)
                                .repairPromptTrace(trace.toString())
                                .build();
                    }
                }
            }

            if (outputRows.isEmpty()) {
                StringBuilder trace = new StringBuilder();
                trace.append("EVALUATION FAILURE: Evaluated ")
                        .append(inputCount)
                        .append(" sample rows, but 0 valid canonical rows were produced.\n");

                if (!missingFields.isEmpty()) {
                    trace.append("- Missing/Invalid Mandatory Fields: ")
                            .append(new LinkedHashSet<>(missingFields))
                            .append("\n");
                } else {
                    trace.append(
                            "- Cause: Transformer returned an empty list [] for all evaluated"
                                + " rows.\n");
                }

                // Check for year/date in surveillance
                if ("SURVEILLANCE".equalsIgnoreCase(domain)) {
                    if (semantics != null
                            && semantics.getCandidateYearColumns() != null
                            && !semantics.getCandidateYearColumns().isEmpty()) {
                        String dateCol = semantics.getCandidateYearColumns().get(0);
                        String sampleVal =
                                semantics.getSampleDateValues() != null
                                        ? semantics.getSampleDateValues().get(dateCol)
                                        : null;
                        trace.append(
                                        "- Diagnostic Hint: Dataset contains collection date/time"
                                            + " column '")
                                .append(dateCol);
                        if (sampleVal != null)
                            trace.append("' (sample value: '").append(sampleVal).append("')");
                        trace.append(". Extract 4-digit collection year with extractYear(val).\n");
                        suggestions.put("year", dateCol);
                    }
                }

                // Check for organism / identifier in clinical
                if ("CLINICAL".equalsIgnoreCase(domain)) {
                    if (sampleRows != null && !sampleRows.isEmpty()) {
                        Map<String, Object> first = sampleRows.get(0);
                        trace.append("- Available Top-Level Keys in Record: ")
                                .append(first.keySet())
                                .append("\n");
                        for (Map.Entry<String, Object> entry : first.entrySet()) {
                            if (entry.getValue() instanceof Map<?, ?> m) {
                                trace.append("  * ")
                                        .append(entry.getKey())
                                        .append(" fields: ")
                                        .append(m.keySet())
                                        .append("\n");
                            }
                        }
                    }
                    trace.append(
                            "- Anti-Premature Discard Directive: Do NOT return [] if optional"
                                + " companion tables (such as ward or demographics) are empty or"
                                + " null. Extract cultureOrderId, patientId, organism, antibiotic,"
                                + " and susceptibility from whichever tables supply them, or use"
                                + " findVal(record, [\"field\"]) to locate them across nested"
                                + " tables.\n");
                    if (semantics != null) {
                        if (semantics.getOrganismColumns() != null
                                && !semantics.getOrganismColumns().isEmpty()) {
                            suggestions.put("organism", semantics.getOrganismColumns().get(0));
                        }
                        if (semantics.getIdentifierColumns() != null
                                && !semantics.getIdentifierColumns().isEmpty()) {
                            suggestions.put(
                                    "cultureOrderId", semantics.getIdentifierColumns().get(0));
                        }
                    }
                }

                String frameworkCode =
                        frameworkKnowledgeTool.getRelevantMethodCodeForError(trace.toString());
                if (!frameworkCode.isBlank()) {
                    trace.append("\nFRAMEWORK CODE REFERENCE:\n")
                            .append(frameworkCode)
                            .append("\n");
                }
                String validationRule = frameworkKnowledgeTool.lookupValidationRules(domain);
                if (!validationRule.isBlank()) {
                    trace.append("\nDOMAIN CONTRACT:\n").append(validationRule).append("\n");
                }

                return DiagnosticReport.builder()
                        .success(false)
                        .evaluatedRows(inputCount)
                        .producedRows(0)
                        .errorMessage("Mapping produced no canonical preview rows.")
                        .missingMandatoryFields(new ArrayList<>(new LinkedHashSet<>(missingFields)))
                        .candidateSuggestions(suggestions)
                        .repairPromptTrace(trace.toString())
                        .build();
            }

            return DiagnosticReport.builder()
                    .success(true)
                    .evaluatedRows(inputCount)
                    .producedRows(outputRows.size())
                    .build();

        } finally {
            try {
                if (transformer != null) {
                    transformer.close();
                }
            } catch (Exception ignored) {
            }
        }
    }
}
