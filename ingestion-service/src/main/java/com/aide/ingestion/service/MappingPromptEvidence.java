package com.aide.ingestion.service;

import com.aide.ingestion.dto.*;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class MappingPromptEvidence {
    private final ObjectMapper objectMapper;

    @Value("${ingestion.ai.context-tokens:32768}")
    private int contextTokens = 32768;

    @Value("${ingestion.ai.max-output-tokens:8192}")
    private int maxOutputTokens = 8192;

    @Value("${ingestion.ai.max-input-characters:72000}")
    private int maxInputCharacters = 72000;

    @Value("${ingestion.ai.sample-list-items:3}")
    private int sampleListItems = 3;

    @Value("${ingestion.ai.sample-value-characters:512}")
    private int sampleValueCharacters = 512;

    private static final java.util.regex.Pattern PROFILE_FAMILY_SUFFIX =
            java.util.regex.Pattern.compile(
                    "(?i)^(.+?)[ _.-](MIC|I|INTERPRETATION|RESULT|PHENO|RIS|SIR|VALUE|ZONE)$");

    public String compactSamples(List<Map<String, Object>> rows, int limit) {
        if (sampleListItems < 1 || sampleValueCharacters < 1)
            throw new IllegalStateException("Prompt example limits must be positive");
        List<Map<String, Object>> samples = new ArrayList<>();
        Map<String, String> pseudonyms = new LinkedHashMap<>();
        if (rows != null) {
            for (Map<String, Object> row : PromptSampleSelector.select(rows, limit)) {
                if (row == null) continue;
                Map<String, Object> clean = new LinkedHashMap<>();
                Map<String, Map<String, Object>> families =
                        new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
                for (var entry : row.entrySet()) {
                    if (entry.getKey() == null || entry.getValue() == null) continue;
                    String text = entry.getValue().toString().trim();
                    if (text.isEmpty() || "-".equals(text)) continue;
                    var family = PROFILE_FAMILY_SUFFIX.matcher(entry.getKey());
                    Object value = maskIdentifiers(entry.getKey(), entry.getValue(), pseudonyms);
                    if (family.matches()) {
                        families.computeIfAbsent(family.group(1), ignored -> new LinkedHashMap<>())
                                .put(family.group(2), value);
                    } else clean.put(entry.getKey(), value);
                }
                families.forEach(
                        (prefix, values) -> clean.put("measurement_family:" + prefix, values));
                var structure = PromptSampleSelector.structure(row);
                if (!structure.isEmpty()) clean.put("__amr_prompt_evidence", structure);
                samples.add(clean);
            }
        }
        try {
            return objectMapper.writeValueAsString(samples);
        } catch (Exception exception) {
            throw new IllegalArgumentException("Unable to serialize mapping evidence", exception);
        }
    }

    private Object maskIdentifiers(String key, Object value, Map<String, String> pseudonyms) {
        if (value == null) return null;
        String normalized = key.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
        if (Set.of(
                                "patientid",
                                "patientname",
                                "patientfirstname",
                                "patientlastname",
                                "mrn",
                                "ssn",
                                "dob",
                                "dateofbirth",
                                "birthdate",
                                "phone",
                                "address",
                                "email",
                                "orderid",
                                "orderprocidcoded",
                                "accession",
                                "anonid",
                                "patid",
                                "subjectid")
                        .contains(normalized)
                || normalized.endsWith("id")
                || normalized.contains("idcoded")
                || normalized.endsWith("key")
                || normalized.endsWith("ref")) {
            return pseudonyms.computeIfAbsent(
                    normalized + ":" + value,
                    ignored ->
                            "SYNTHETIC_"
                                    + normalized.toUpperCase(Locale.ROOT)
                                    + "_"
                                    + (pseudonyms.size() + 1));
        }
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> masked = new LinkedHashMap<>();
            map.forEach(
                    (nestedKey, nestedValue) ->
                            masked.put(
                                    String.valueOf(nestedKey),
                                    maskIdentifiers(
                                            String.valueOf(nestedKey), nestedValue, pseudonyms)));
            return masked;
        }
        if (value instanceof List<?> values)
            return values.stream()
                    .limit(sampleListItems)
                    .map(item -> maskIdentifiers("", item, pseudonyms))
                    .toList();
        if (value instanceof CharSequence text && text.length() > sampleValueCharacters)
            return text.subSequence(0, sampleValueCharacters).toString()
                    + " [truncated example; runtime value is complete]";
        return value;
    }

    public String sanitizePromptInput(String input) {
        if (input == null) return "";
        return input.replaceAll("```", "").replaceAll("<[^>]*>", "").trim();
    }

    public String formatHeaderSummary(List<String> headers) {
        if (headers == null || headers.isEmpty()) return "[]";
        Map<String, List<String>> families = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        List<String> individual = new ArrayList<>();
        for (String header : headers) {
            java.util.regex.Matcher matcher = PROFILE_FAMILY_SUFFIX.matcher(header);
            if (matcher.matches())
                families.computeIfAbsent(matcher.group(1), ignored -> new ArrayList<>())
                        .add(header);
            else individual.add(header);
        }
        List<String> summarized = new ArrayList<>(individual);
        families.forEach(
                (prefix, suffixes) -> {
                    if (suffixes.size() < 2) {
                        summarized.addAll(suffixes);
                    } else {
                        summarized.add(
                                prefix
                                        + " {"
                                        + String.join(
                                                ", ",
                                                suffixes.stream()
                                                        .map(
                                                                header ->
                                                                        header.substring(
                                                                                prefix.length()
                                                                                        + 1))
                                                        .toList())
                                        + "}");
                    }
                });
        return summarized.toString();
    }

    public String formatProfileSummary(com.aide.ingestion.dto.FileProfileDto profile) {
        if (profile == null || profile.getColumns() == null || profile.getColumns().isEmpty()) {
            return "No pre-computed profile available.";
        }
        Map<String, List<com.aide.ingestion.dto.ColumnProfileDto>> families =
                new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        List<com.aide.ingestion.dto.ColumnProfileDto> individual = new ArrayList<>();
        for (com.aide.ingestion.dto.ColumnProfileDto column : profile.getColumns()) {
            java.util.regex.Matcher matcher =
                    PROFILE_FAMILY_SUFFIX.matcher(Objects.toString(column.getName(), ""));
            if (matcher.matches())
                families.computeIfAbsent(matcher.group(1), ignored -> new ArrayList<>())
                        .add(column);
            else individual.add(column);
        }
        StringBuilder summary = new StringBuilder();
        summary.append(
                profile.isSampled()
                        ? "Sampled source statistics; full row count not inferred. "
                        : "Full source profile. ");
        summary.append("Rows=")
                .append(profile.getTotalRows())
                .append("; columns=")
                .append(profile.getColumnCount())
                .append("\nFields:\n");
        for (com.aide.ingestion.dto.ColumnProfileDto column : individual)
            appendColumnProfile(summary, column);
        summary.append(
                "Repeated measurement families (each item lists the exact source column):\n");
        for (var family : families.entrySet()) {
            if (family.getValue().size() < 2) {
                family.getValue().forEach(column -> appendColumnProfile(summary, column));
                continue;
            }
            summary.append("- ").append(family.getKey()).append(": ");
            for (int i = 0; i < family.getValue().size(); i++) {
                if (i > 0) summary.append("; ");
                var column = family.getValue().get(i);
                summary.append(column.getName())
                        .append(" [")
                        .append(column.getInferredType())
                        .append(", null=")
                        .append(String.format(Locale.ROOT, "%.1f%%", column.getNullPercentage()));
                if (column.getMin() != null || column.getMax() != null)
                    summary.append(", min=")
                            .append(column.getMin())
                            .append(", max=")
                            .append(column.getMax());
                summary.append(']');
            }
            summary.append('\n');
        }
        ensurePromptSectionFits("profile", summary.toString());
        return summary.toString();
    }

    private void appendColumnProfile(
            StringBuilder summary, com.aide.ingestion.dto.ColumnProfileDto column) {
        summary.append("- ")
                .append(column.getName())
                .append(" [type=")
                .append(column.getInferredType())
                .append(", null=")
                .append(String.format(Locale.ROOT, "%.1f%%", column.getNullPercentage()));
        if (column.getMin() != null || column.getMax() != null)
            summary.append(", min=")
                    .append(column.getMin())
                    .append(", max=")
                    .append(column.getMax());
        if (column.getSampleDistinctValues() != null && !column.getSampleDistinctValues().isEmpty())
            summary.append(", example values=")
                    .append(column.getSampleDistinctValues().stream().limit(8).toList());
        summary.append("]\n");
    }

    public void ensurePromptSectionFits(String section, String value) {
        ensurePromptSectionFits(section, value, maxOutputTokens);
    }

    public void ensurePromptSectionFits(String section, String value, int reservedOutput) {
        if (value == null) return;
        int characters = value.length();
        int estimatedInputTokens = (characters + 3) / 4;
        log.info(
                "Prepared bounded AI request section={} characters={} estimatedInputTokens={}"
                    + " reservedOutputTokens={} contextTokens={}",
                section,
                characters,
                estimatedInputTokens,
                reservedOutput,
                contextTokens);
        if (characters > maxInputCharacters
                || estimatedInputTokens + reservedOutput > contextTokens) {
            throw new IllegalArgumentException(
                    "The "
                            + section
                            + " exceeds the configured AI request budget. Input is limited to "
                            + maxInputCharacters
                            + " characters with "
                            + reservedOutput
                            + " output tokens reserved within a "
                            + contextTokens
                            + " token context. No schema evidence was dropped; split related tables"
                            + " or revise the budget after validating available model memory.");
        }
    }
}
