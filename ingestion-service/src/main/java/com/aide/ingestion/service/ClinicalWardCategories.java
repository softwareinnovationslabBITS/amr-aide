package com.aide.ingestion.service;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/** Normalizes explicit care-setting categories without guessing from department names. */
public final class ClinicalWardCategories {
    private ClinicalWardCategories() {}

    public static String parse(Object value) {
        if (value == null) return null;
        return switch (value.toString().toUpperCase(Locale.ROOT).replaceAll("[^A-Z]", "")) {
            case "IP", "INPATIENT" -> "IP";
            case "OP", "OUTPATIENT" -> "OP";
            case "ER", "ED", "EMERGENCY" -> "ER";
            case "ICU", "INTENSIVECARE", "INTENSIVECAREUNIT" -> "ICU";
            default -> null;
        };
    }

    static List<String> activeFlags(Map<?, ?> context) {
        return context.entrySet().stream()
                .filter(entry -> entry.getKey() != null && entry.getValue() != null)
                .filter(entry -> switch (entry.getValue().toString().strip().toLowerCase(Locale.ROOT)) {
                    case "1", "1.0", "true", "t" -> true;
                    default -> false;
                })
                .map(entry -> flagCategory(entry.getKey().toString()))
                .filter(Objects::nonNull)
                .distinct()
                .toList();
    }

    static boolean hasFlags(Map<?, ?> context) {
        return context.keySet().stream()
                .filter(Objects::nonNull)
                .anyMatch(header -> flagCategory(header.toString()) != null);
    }

    private static String flagCategory(String header) {
        String name = header.strip().toUpperCase(Locale.ROOT);
        String[] tokens = name.split("[^A-Z]+");
        for (int index = 0; index < tokens.length - 1; index++) {
            if ("WARD".equals(tokens[index])) {
                return parse(String.join("", Arrays.copyOfRange(tokens, index + 1, tokens.length)));
            }
            if ("CARE".equals(tokens[index]) && "SETTING".equals(tokens[index + 1])) {
                return parse(String.join("", Arrays.copyOfRange(tokens, index + 2, tokens.length)));
            }
        }
        return null;
    }

    public static String unambiguous(Map<?, ?> context) {
        var categories =
                context.values().stream()
                        .map(ClinicalWardCategories::parse)
                        .filter(Objects::nonNull)
                        .distinct()
                        .limit(2)
                        .toList();
        return categories.size() == 1 ? categories.get(0) : null;
    }
}
