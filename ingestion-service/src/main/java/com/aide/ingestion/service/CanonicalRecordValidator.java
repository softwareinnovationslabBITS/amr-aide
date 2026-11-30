package com.aide.ingestion.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Shared checks for canonical rows returned by either mapping execution path. */
public final class CanonicalRecordValidator {
    private CanonicalRecordValidator() {}

    public static List<String> missingFields(String domain, Map<String, Object> record) {
        List<String> missing = new ArrayList<>();
        if (record == null) return List.of("record");
        String normalizedDomain = domain == null ? "SURVEILLANCE" : domain.toUpperCase(Locale.ROOT);
        switch (normalizedDomain) {
            case "SURVEILLANCE" -> {
                requireText(record, "isolateId", missing);
                requireText(record, "species", missing);
                requireText(record, "country", missing);
                Object year = record.get("year");
                if (year == null || !isValidYear(year.toString())) missing.add("year");
            }
            case "CLINICAL" -> {
                requireText(record, "cultureOrderId", missing);
                requireText(record, "patientId", missing);
                requireText(record, "organism", missing);
                requireText(record, "antibiotic", missing);
            }
            case "GENOMIC" -> {
                if (!hasText(record, "isolateId") && !hasText(record, "sampleId"))
                    missing.add("isolateId or sampleId");
                requireText(record, "organism", missing);
                requireText(record, "gene", missing);
            }
            default -> throw new IllegalArgumentException(
                    "Unsupported ingestion domain: " + domain);
        }
        return missing;
    }

    public static void validate(String domain, Map<String, Object> record) {
        if ("CLINICAL".equalsIgnoreCase(domain) && record != null) {
            record.forEach(
                    (field, value) -> {
                        if (value instanceof Map<?, ?>
                                || value instanceof java.util.Collection<?>) {
                            throw new IllegalArgumentException(
                                    "Canonical Clinical field "
                                            + field
                                            + " must be a scalar, not a joined object or list."
                                            + " Select its source column using a dotted path.");
                        }
                    });
        }
        List<String> missing = missingFields(domain, record);
        if (!missing.isEmpty())
            throw new IllegalArgumentException(
                    "Canonical record is missing or has invalid fields: "
                            + String.join(", ", missing));
        if ("SURVEILLANCE".equalsIgnoreCase(domain)
                && record.get("results") instanceof List<?> results) {
            for (Object result : results) {
                if (!(result instanceof Map<?, ?> item))
                    throw new IllegalArgumentException("AST result must be an object");
                Object antibiotic = item.get("antibiotic");
                if (antibiotic == null || antibiotic.toString().isBlank())
                    throw new IllegalArgumentException("AST antibiotic is required");
                if (item.get("interpretation") == null)
                    throw new IllegalArgumentException(
                            "AST result requires a supplied S/I/R interpretation; MIC-only"
                                + " observations are excluded");
                validateInterpretation(item.get("interpretation"));
            }
        }
        if ("CLINICAL".equalsIgnoreCase(domain)) {
            validateInterpretation(record.get("susceptibility"));
            for (String field : List.of("ageObservedAt", "resultObservedAt")) {
                if (record.get(field) == null) continue;
                try {
                    java.time.OffsetDateTime.parse(record.get(field).toString());
                } catch (java.time.format.DateTimeParseException exception) {
                    throw new IllegalArgumentException(
                            "Canonical "
                                    + field
                                    + " requires a timestamp with an explicit offset. parseDate"
                                    + " returns a date, not an offset timestamp. Omit this optional"
                                    + " field or set it to null when the source does not declare an"
                                    + " offset; never invent a timezone.");
                }
            }
        }
        for (String field : record.keySet())
            if (field.contains("_"))
                throw new IllegalArgumentException(
                        "Use canonical API camelCase output fields, not database/source column"
                            + " names: "
                                + field);
    }

    private static void validateInterpretation(Object value) {
        if (value == null) return;
        if (!List.of("RESISTANT", "INTERMEDIATE", "SUSCEPTIBLE")
                .contains(value.toString().trim().toUpperCase(Locale.ROOT))) {
            throw new IllegalArgumentException("Invalid AST interpretation: " + value);
        }
    }

    private static void requireText(Map<String, Object> record, String key, List<String> missing) {
        if (!hasText(record, key)) missing.add(key);
    }

    private static boolean hasText(Map<String, Object> record, String key) {
        return hasDataText(record.get(key));
    }

    static boolean hasDataText(Object value) {
        if (value == null) return false;
        String text = value.toString().trim();
        return !text.isEmpty()
                && !List.of("unknown", "dummy", "null", "n/a", "na", "none")
                        .contains(text.toLowerCase(Locale.ROOT));
    }

    private static boolean isValidYear(String value) {
        try {
            int year = Integer.parseInt(value.trim());
            return year >= 1900 && year <= 2100;
        } catch (RuntimeException ex) {
            return false;
        }
    }
}
