package com.aide.ingestion.service;

import com.aide.ingestion.transform.AstInterpretation;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/** Checks that supplied joined attributes survive a proposed mapping. */
public final class ClinicalMappingCoverageValidator {
    private ClinicalMappingCoverageValidator() {}

    public static void validate(
            String domain, Map<String, Object> input, Map<String, Object> output) {
        if (!"CLINICAL".equalsIgnoreCase(domain)) return;
        validatePrimaryAst(input, output.get("susceptibility"));
        if (input.get("demographics") instanceof Map<?, ?> demographics) {
            Object gender = demographics.get("gender");
            String expected = canonicalGender(gender);
            if (expected != null && !expected.equals(canonicalGender(output.get("gender")))) {
                throw new IllegalArgumentException(
                        "Joined demographics gender was omitted or changed. Read gender from the"
                            + " demographics section, not cohort.");
            }
        }
        if (input.get("ward") instanceof Map<?, ?> ward) {
            List<String> selected = ClinicalWardCategories.activeFlags(ward);
            String category = selected.isEmpty() ? ClinicalWardCategories.unambiguous(ward) : null;
            if (category != null) selected = List.of(category);
            Object actualVal = output.get("ward");
            String actualStr =
                    actualVal instanceof java.util.Collection<?> coll && !coll.isEmpty()
                            ? String.valueOf(coll.iterator().next())
                            : (actualVal != null ? String.valueOf(actualVal) : null);
            if (selected.size() == 1
                    && (actualStr == null || !selected.get(0).equalsIgnoreCase(actualStr))) {
                String guidance =
                        category == null
                                ? "Decode the complete one-hot group from the related source"
                                      + " object; an inactive flag does not identify another"
                                      + " category."
                                : "Read the explicit care-setting column(s) "
                                        + ward.entrySet().stream()
                                                .filter(
                                                        entry ->
                                                                ClinicalWardCategories.parse(
                                                                                entry.getValue())
                                                                        != null)
                                                .map(entry -> entry.getKey().toString())
                                                .sorted()
                                                .toList()
                                        + "; normalize their category rather than classifying"
                                        + " department names.";
                throw new IllegalArgumentException(
                        "Joined care setting was omitted or changed: expected="
                                + selected.get(0)
                                + ", actual="
                                + output.get("ward")
                                + ". "
                                + guidance);
            }
            if (actualStr != null && !Objects.equals(actualVal, actualStr)) {
                try {
                    output.put("ward", actualStr);
                } catch (UnsupportedOperationException ignored) {
                }
            }
        }
    }

    public static void validatePrimaryAst(Map<String, Object> input, Object interpretation) {
        Map<?, ?> source = input.get("cohort") instanceof Map<?, ?> cohort ? cohort : input;
        for (Map.Entry<?, ?> field : source.entrySet()) {
            if (field.getKey() != null
                    && field.getKey()
                            .toString()
                            .replaceAll("[\\s_-]", "")
                            .equalsIgnoreCase("ASTpheno")) {
                String expected = AstInterpretation.parse(field.getValue());
                String actual =
                        interpretation == null
                                ? null
                                : interpretation.toString().toUpperCase(Locale.ROOT);
                if (!Objects.equals(expected, actual)) {
                    throw new IllegalArgumentException(
                            "Supplied AST interpretation was changed: expected="
                                    + expected
                                    + ", actual="
                                    + actual
                                    + ". Use AST_pheno only, including null when missing or"
                                    + " unrecognized; never substitute another breakpoint"
                                    + " interpretation.");
                }
            }
        }
    }



    private static String canonicalGender(Object value) {
        if (value == null) return null;
        return switch (value.toString().trim().toLowerCase(Locale.ROOT)) {
            case "m", "male" -> "MALE";
            case "f", "female" -> "FEMALE";
            case "other", "o" -> "OTHER";
            default -> null;
        };
    }
}
