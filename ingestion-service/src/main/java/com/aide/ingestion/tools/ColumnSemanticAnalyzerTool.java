package com.aide.ingestion.tools;

import lombok.Builder;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.regex.Pattern;

/**
 * Modular agent analysis tool: inspects dataset headers and sample rows to classify
 * semantic column roles (dates, paired AST measurements, identifiers, organisms)
 * so the AI mapper and diagnostic tools receive objective semantic evidence.
 */
@Component
@Slf4j
public class ColumnSemanticAnalyzerTool {

    private static final Pattern DATE_PATTERN = Pattern.compile(
            "^(\\d{4}[-/.]\\d{1,2}[-/.]\\d{1,2}|\\d{1,2}[-/.]\\d{1,2}[-/.]\\d{4}|\\d{4}[-/.]\\d{1,2}[-/.]\\d{1,2}[T\\s].*)$");
    private static final Pattern AST_SUFFIX = Pattern.compile(
            "_(?:mic|conc|ris|sir|interp|interpretation|i|d|disk|zone)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern ID_PATTERN = Pattern.compile(
            ".*(?:id|uid|key|accession|barcode|number|code)$", Pattern.CASE_INSENSITIVE);

    @Data
    @Builder
    public static class ColumnSemanticsReport {
        private String domain;
        private List<String> dateColumns;
        private Map<String, String> sampleDateValues;
        private List<String> candidateYearColumns;
        private Map<String, List<String>> pairedAstFamilies;
        private List<String> identifierColumns;
        private List<String> organismColumns;
        private List<String> locationColumns;
        private boolean wideAstMatrix;

        public String toPromptGuidance() {
            StringBuilder sb = new StringBuilder();
            sb.append("ANALYZER TOOL EVIDENCE (Pre-Inference Semantic Profile):\n");
            if (wideAstMatrix) {
                sb.append("- Wide AST Matrix: Detected ")
                        .append(pairedAstFamilies.size())
                        .append(" antibiotic column families. Unpivot paired measurements using unpivotAntibiotics(record, referenceMaps.get(\"drugs\")).\n");
            }
            List<String> yearCandidates = !dateColumns.isEmpty() ? dateColumns : candidateYearColumns;
            if (!yearCandidates.isEmpty()) {
                sb.append("- Collection Date/Year: Detected column(s) ").append(yearCandidates);
                if (sampleDateValues != null && !sampleDateValues.isEmpty()) {
                    sb.append(" (sample: ").append(sampleDateValues).append(")");
                }
                sb.append(". Extract 4-digit collection year with extractYear(val).\n");
            }
            if (!identifierColumns.isEmpty()) {
                sb.append("- Candidate Identifiers: ").append(identifierColumns).append("\n");
            }
            if (!organismColumns.isEmpty()) {
                sb.append("- Candidate Organism Columns: ").append(organismColumns).append("\n");
            }
            if (!locationColumns.isEmpty()) {
                sb.append("- Candidate Location/Country Columns: ").append(locationColumns).append("\n");
            }
            return sb.toString();
        }
    }

    public ColumnSemanticsReport analyze(List<String> headers, List<Map<String, Object>> sampleRows, String domain) {
        if (headers == null) headers = Collections.emptyList();
        if (sampleRows == null) sampleRows = Collections.emptyList();
        log.info("Analyzing column semantics: domain={}, headersCount={}, sampleRowsCount={}", domain, headers.size(), sampleRows.size());

        List<String> dateCols = new ArrayList<>();
        Map<String, String> sampleDates = new LinkedHashMap<>();
        List<String> candidateYearCols = new ArrayList<>();
        Map<String, List<String>> pairedAst = new LinkedHashMap<>();
        List<String> idCols = new ArrayList<>();
        List<String> orgCols = new ArrayList<>();
        List<String> locCols = new ArrayList<>();

        for (String header : headers) {
            if (header == null) continue;
            String lower = header.toLowerCase(Locale.ROOT).trim();
            String clean = lower.replaceAll("[^a-z0-9]", "");

            // 1. Identifiers
            if (ID_PATTERN.matcher(lower).matches() || clean.contains("uuid") || clean.contains("guid")
                    || clean.startsWith("whonet") || clean.endsWith("id")) {
                idCols.add(header);
            }

            // 2. Organisms / Pathogens
            if (lower.contains("organism") || lower.contains("species") || lower.contains("pathogen")
                    || lower.contains("bacteria") || lower.contains("bug") || lower.contains("isolate_name")) {
                orgCols.add(header);
            }

            // 3. Location / Country
            if (lower.contains("country") || lower.contains("nation") || lower.contains("state")
                    || lower.contains("region") || lower.contains("hospital") || lower.contains("institution")) {
                locCols.add(header);
            }

            // 4. Date & Year Detection
            boolean isExplicitDate = lower.contains("date") || lower.contains("time") || lower.contains("dttm")
                    || lower.contains("spec_date") || lower.contains("chartdate") || lower.contains("collection");
            boolean isExplicitYear = lower.contains("year") || lower.equals("yr");

            if (isExplicitYear) {
                candidateYearCols.add(header);
            }

            // Check sample row values for actual date string formats
            for (Map<String, Object> row : sampleRows) {
                Object val = row.get(header);
                if (val != null) {
                    String strVal = val.toString().trim();
                    if (DATE_PATTERN.matcher(strVal).matches()) {
                        if (!dateCols.contains(header)) {
                            dateCols.add(header);
                            sampleDates.put(header, strVal);
                            candidateYearCols.add(header);
                        }
                        break;
                    } else if (isExplicitDate && strVal.length() >= 4 && strVal.matches("^\\d{4}.*")) {
                        if (!dateCols.contains(header)) {
                            dateCols.add(header);
                            sampleDates.put(header, strVal);
                            candidateYearCols.add(header);
                        }
                        break;
                    }
                }
            }

            // 5. AST column suffix pairing
            if (AST_SUFFIX.matcher(lower).find()) {
                String prefix = header.substring(0, header.lastIndexOf('_'));
                pairedAst.computeIfAbsent(prefix, k -> new ArrayList<>()).add(header);
            }
        }

        boolean isWide = pairedAst.size() >= 3;
        log.info("Column semantics analyzed: domain={}, dateCols={}, candidateYearCols={}, wideAstMatrix={}, pairedFamilies={}, idCols={}",
                domain, dateCols, candidateYearCols, isWide, pairedAst.keySet(), idCols);

        return ColumnSemanticsReport.builder()
                .domain(domain)
                .dateColumns(dateCols)
                .sampleDateValues(sampleDates)
                .candidateYearColumns(candidateYearCols)
                .pairedAstFamilies(pairedAst)
                .identifierColumns(idCols)
                .organismColumns(orgCols)
                .locationColumns(locCols)
                .wideAstMatrix(isWide)
                .build();
    }
}
