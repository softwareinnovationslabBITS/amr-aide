package com.aide.ingestion.reader;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/** Shared CSV format choices used by profiling and production streaming. */
public final class CsvParsing {
    private CsvParsing() { }

    public static char delimiter(File file, Map<String, ?> settings) {
        Character configured = configuredDelimiter(settings);
        if (configured != null) return configured;
        try (BufferedReader reader = new BufferedReader(new FileReader(file, StandardCharsets.UTF_8))) {
            return detectDelimiter(reader.readLine());
        } catch (Exception exception) {
            throw new IllegalArgumentException("Unable to detect CSV delimiter for " + file.getName(), exception);
        }
    }

    public static CSVFormat format(File file, Map<String, ?> settings) {
        return format(delimiter(file, settings), settings);
    }

    public static CSVFormat format(char delimiter, Map<String, ?> settings) {
        Object headerRow = settings == null ? null : settings.get("headerRow");
        if (headerRow != null && Integer.parseInt(headerRow.toString()) != 1) {
            throw new IllegalArgumentException("CSV parser setting headerRow currently supports only 1; select or correct the header row before mapping");
        }
        return CSVFormat.DEFAULT.builder()
                .setDelimiter(delimiter)
                .setHeader()
                .setSkipHeaderRecord(true)
                .setAllowMissingColumnNames(true)
                .setIgnoreEmptyLines(booleanSetting(settings, "skipEmptyLines", true))
                .setTrim(booleanSetting(settings, "trim", true))
                .build();
    }

    public static char delimiter(String firstLine, Map<String, ?> settings) {
        Character configured = configuredDelimiter(settings);
        return configured == null ? detectDelimiter(firstLine) : configured;
    }

    private static Character configuredDelimiter(Map<String, ?> settings) {
        Object configured = settings == null ? null : settings.get("delimiter");
        String value = configured == null ? "auto" : configured.toString().trim();
        if (value.isEmpty() || "auto".equalsIgnoreCase(value)) return null;
        return switch (value.toLowerCase(java.util.Locale.ROOT)) {
            case "\t", "tab" -> '\t';
            case "comma" -> ',';
            case "semicolon" -> ';';
            case "pipe" -> '|';
            default -> value.length() == 1 ? value.charAt(0) : throwInvalidDelimiter(value);
        };
    }

    private static char detectDelimiter(String firstLine) {
        if (firstLine == null) return ',';
        long tabs = firstLine.chars().filter(ch -> ch == '\t').count();
        long commas = firstLine.chars().filter(ch -> ch == ',').count();
        long semicolons = firstLine.chars().filter(ch -> ch == ';').count();
        long pipes = firstLine.chars().filter(ch -> ch == '|').count();
        char best = ',';
        long bestCount = commas;
        if (tabs > bestCount) { best = '\t'; bestCount = tabs; }
        if (semicolons > bestCount) { best = ';'; bestCount = semicolons; }
        if (pipes > bestCount) best = '|';
        return best;
    }

    public static List<String> headers(CSVParser parser) {
        return normalizeHeaders(parser.getHeaderNames());
    }

    public static List<String> normalizeHeaders(List<String> raw) {
        List<String> headers = new ArrayList<>();
        Set<String> used = new HashSet<>();
        if (raw == null) return headers;
        for (int index = 0; index < raw.size(); index++) {
            String name = raw.get(index);
            String candidate = name == null || name.isBlank() ? "column_" + index
                    : name.trim().replaceFirst("^\\uFEFF", "");
            String unique = candidate;
            int suffix = 2;
            while (!used.add(unique.toLowerCase(java.util.Locale.ROOT))) unique = candidate + "_" + suffix++;
            headers.add(unique);
        }
        return headers;
    }

    public static String value(CSVRecord record, int column) {
        return record != null && column < record.size() ? record.get(column) : null;
    }

    private static boolean booleanSetting(Map<String, ?> settings, String key, boolean defaultValue) {
        Object value = settings == null ? null : settings.get(key);
        if (value == null) return defaultValue;
        if (value instanceof Boolean bool) return bool;
        if ("true".equalsIgnoreCase(value.toString())) return true;
        if ("false".equalsIgnoreCase(value.toString())) return false;
        throw new IllegalArgumentException("CSV parser setting " + key + " must be true or false");
    }

    private static char throwInvalidDelimiter(String value) {
        throw new IllegalArgumentException("CSV delimiter must be one character, comma, tab, semicolon, pipe, or auto");
    }
}
