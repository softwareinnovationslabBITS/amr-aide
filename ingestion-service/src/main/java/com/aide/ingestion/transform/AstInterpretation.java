package com.aide.ingestion.transform;

import java.util.Locale;

/** Canonical reporting policy for supplied susceptibility readings. */
public final class AstInterpretation {
    private AstInterpretation() { }

    public static String parse(Object value) {
        if (value == null) return null;
        String label = value.toString().trim().toUpperCase(Locale.ROOT)
                .replace('-', ' ').replaceAll("\\s+", " ");
        return switch (label) {
            case "S", "SUSCEPTIBLE", "SENSITIVE", "SDD", "SUSCEPTIBLE DOSE DEPENDENT" -> "SUSCEPTIBLE";
            case "I", "INTERMEDIATE" -> "INTERMEDIATE";
            case "R", "RESISTANT" -> "RESISTANT";
            default -> null;
        };
    }
}
