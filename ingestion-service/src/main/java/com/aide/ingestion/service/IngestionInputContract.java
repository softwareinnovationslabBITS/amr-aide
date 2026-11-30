package com.aide.ingestion.service;

import java.util.Locale;

/** Domain upload boundaries shared by inspection, refinement and execution. */
public final class IngestionInputContract {
    private IngestionInputContract() {}

    public static String validate(String domain, String fileName) {
        String normalized = domain == null ? "" : domain.trim().toUpperCase(Locale.ROOT);
        String name = fileName == null ? "" : fileName.toLowerCase(Locale.ROOT);
        switch (normalized) {
            case "SURVEILLANCE" -> {
                if (!name.endsWith(".csv") && !name.endsWith(".xlsx"))
                    throw new IllegalArgumentException("Surveillance requires one CSV or XLSX file.");
            }
            case "CLINICAL" -> {
                if (!name.endsWith(".zip"))
                    throw new IllegalArgumentException(
                            "Clinical requires a ZIP containing CSV tables.");
            }
            default -> throw new IllegalArgumentException(
                    "Choose Surveillance or Clinical ingestion.");
        }
        return normalized;
    }
}
