package com.aide.ingestion.service;

import com.aide.ingestion.dto.MappingPlanDto;
import com.aide.ingestion.transform.AstInterpretation;

import java.time.*;
import java.util.*;

/** Adapts explicit semantic selections for existing trusted clinical enrichment. */
final class ClinicalSourceBindings {
    private ClinicalSourceBindings() {}

    static Object value(Map<String, Object> input, MappingPlanDto plan, String field) {
        var source = plan.getFieldSources().get(field);
        if (source == null) return null;
        Object relation = input.get(source.getRelation());
        if (!(relation instanceof Map<?, ?> row)) return null;
        Object value = row.get(source.getColumn());
        if (("organism".equals(field) || "antibiotic".equals(field))
                && !CanonicalRecordValidator.hasDataText(value)) return null;
        return value;
    }

    static Map<String, Object> enrichmentInput(Map<String, Object> input, MappingPlanDto plan) {
        if (plan == null)
            throw new IllegalArgumentException(
                    "Clinical enrichment requires a source mapping plan");
        Map<String, Object> adapted = new LinkedHashMap<>(input);
        Map<String, Object> demographics = new LinkedHashMap<>();
        for (String field : List.of("age", "gender")) {
            if (plan.getFieldSources().containsKey(field))
                demographics.put(field, value(input, plan, field));
        }
        adapted.put("demographics", demographics);
        Object ward = value(input, plan, "ward");
        adapted.put("ward", ward == null ? Map.of() : Map.of("category", ward));
        adaptHistory(
                input,
                adapted,
                plan,
                "prior_abx",
                Map.of(
                        "exposureDrug",
                        "medication_name",
                        "exposureClass",
                        "antibiotic_class",
                        "exposureDays",
                        "daysBeforeCulture"));
        adaptHistory(
                input,
                adapted,
                plan,
                "prior_infection",
                Map.of(
                        "priorOrganism",
                        "prior_organism",
                        "priorOrganismDays",
                        "daysBeforeCulture"));
        return adapted;
    }

    private static void adaptHistory(
            Map<String, Object> input,
            Map<String, Object> adapted,
            MappingPlanDto plan,
            String targetRelation,
            Map<String, String> fields) {
        String sourceRelation =
                fields.keySet().stream()
                        .map(plan.getFieldSources()::get)
                        .filter(Objects::nonNull)
                        .map(MappingPlanDto.FieldSource::getRelation)
                        .findFirst()
                        .orElse(null);
        Object source = sourceRelation == null ? null : input.get(sourceRelation);
        List<?> rows =
                source instanceof List<?> list
                        ? list
                        : source instanceof Map<?, ?> map ? List.of(map) : List.of();
        List<Map<String, Object>> normalized = new ArrayList<>();
        for (Object item : rows) {
            if (!(item instanceof Map<?, ?> row)) continue;
            Map<String, Object> copy = new LinkedHashMap<>();
            fields.forEach(
                    (semantic, canonical) -> {
                        var binding = plan.getFieldSources().get(semantic);
                        if (binding != null && binding.getRelation().equals(sourceRelation))
                            copy.put(canonical, row.get(binding.getColumn()));
                    });
            normalized.add(copy);
        }
        adapted.put(targetRelation, normalized);
    }

    static void applyContext(
            Map<String, Object> input, Map<String, Object> output, MappingPlanDto plan) {
        if (plan == null || plan.getFieldSources().isEmpty()) return;
        var wardSource = plan.getFieldSources().get("ward");
        Object wardContext = input.get(wardSource == null ? "ward" : wardSource.getRelation());
        String category = ClinicalWardCategories.parse(value(input, plan, "ward"));
        if (wardContext instanceof Map<?, ?> ward && ClinicalWardCategories.hasFlags(ward)) {
            var flags = ClinicalWardCategories.activeFlags(ward);
            if (flags.size() == 1) category = flags.get(0);
            if (category == null) output.remove("ward");
        } else if (category == null && wardContext instanceof Map<?, ?> ward) {
            category = ClinicalWardCategories.unambiguous(ward);
        }
        if (category != null) output.put("ward", category);
        Boolean preliminary = CanonicalRecordEnricher.parsePreliminaryStatus(
                value(input, plan, "resultIsPreliminary"));
        if (preliminary != null) output.put("resultIsPreliminary", preliminary);
        if (plan.getFieldSources().containsKey("birthDate")
                && plan.getFieldSources().containsKey("ageReferenceDate")) {
            LocalDate born = calendarDate(value(input, plan, "birthDate"));
            LocalDate observed = calendarDate(value(input, plan, "ageReferenceDate"));
            if (born != null && observed != null && !observed.isBefore(born)) {
                int age = Period.between(born, observed).getYears();
                output.put("age", age);
                output.put("ageGroup", CanonicalAgeGroups.clinical(null, age));
            }
        }
    }

    private static LocalDate calendarDate(Object raw) {
        if (raw == null) return null;
        String text = raw.toString().trim();
        try {
            return LocalDate.parse(text.length() >= 10 ? text.substring(0, 10) : text);
        } catch (java.time.format.DateTimeParseException exception) {
            return null;
        }
    }

    static void validate(
            Map<String, Object> input, Map<String, Object> output, MappingPlanDto plan) {
        if (plan == null || plan.getFieldSources().isEmpty()) return;
        for (String field : List.of("patientId", "cultureOrderId")) {
            Object source = value(input, plan, field), actual = output.get(field);
            if (source == null
                    || actual == null
                    || !source.toString().trim().equals(actual.toString().trim()))
                throw new IllegalArgumentException(
                        "Preserve the selected source identifier and entity level: " + field);
        }
        if (!Objects.equals(
                AstInterpretation.parse(value(input, plan, "susceptibility")),
                AstInterpretation.parse(output.get("susceptibility"))))
            throw new IllegalArgumentException(
                    "Preserve the primary selected AST interpretation, including missingness");
    }
}
