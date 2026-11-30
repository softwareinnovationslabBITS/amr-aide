package com.analytical.ehr.service;

import com.analytical.ehr.entity.SusceptibilityType;
import com.analytical.ehr.entity.WardType;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Iterator;
import java.util.Set;

final class ClinicalCsvSupport {
    private ClinicalCsvSupport() { }

    static Map<String, EhrDemographicsData> loadDemographicsByCulture(Path demographicsFile, int expectedRows) throws IOException {
        return loadDemographicsByCulture(demographicsFile, expectedRows, Collections.emptyMap());
    }

    static Map<String, EhrDemographicsData> loadDemographicsByCulture(Path demographicsFile, int expectedRows, Map<String, String> columnMapping) throws IOException {
        Map<String, EhrDemographicsData> map = new HashMap<>(initialCapacityFor(expectedRows));
        try (Reader reader = Files.newBufferedReader(demographicsFile, StandardCharsets.UTF_8);
             CSVParser parser = csvParser(reader)) {
            for (CSVRecord record : parser) {
                String cultureOrderId = resolveMappedValue(record, columnMapping, "demographics.orderId",
                        resolveMappedValue(record, columnMapping, "demographics.cultureOrderId", "order_proc_id_coded"));
                if (isBlank(cultureOrderId)) {
                    continue;
                }
                String rawAge = resolveMappedValue(record, columnMapping, "demographics.age", "age");
                String rawGender = resolveMappedValue(record, columnMapping, "demographics.gender", "gender");
                map.put(cultureOrderId, new EhrDemographicsData(
                        normalizeAge(rawAge),
                        parseGender(rawGender)));
            }
        }
        return map;
    }

    static String normalizeAge(String raw) {
        return com.analytical.ehr.util.ClinicalAgeGroupNormalizer.normalize(raw, null);
    }

    static Map<String, WardType> loadWardByCulture(Path wardFile, int expectedRows) throws IOException {
        return loadWardByCulture(wardFile, expectedRows, Collections.emptyMap());
    }

    static Map<String, WardType> loadWardByCulture(Path wardFile, int expectedRows, Map<String, String> columnMapping) throws IOException {
        Map<String, WardType> map = new HashMap<>(initialCapacityFor(expectedRows));
        try (Reader reader = Files.newBufferedReader(wardFile, StandardCharsets.UTF_8);
             CSVParser parser = csvParser(reader)) {
            for (CSVRecord record : parser) {
                String cultureOrderId = resolveMappedValue(record, columnMapping, "ward.orderId",
                        resolveMappedValue(record, columnMapping, "ward.cultureOrderId", "order_proc_id_coded"));
                if (isBlank(cultureOrderId)) {
                    continue;
                }
                WardType ward = parseWard(record, columnMapping);
                if (ward != null) {
                    map.put(cultureOrderId, ward);
                }
            }
        }
        return map;
    }

    static WardType parseWard(CSVRecord record) {
        return parseWard(record, Collections.emptyMap());
    }

    static WardType parseWard(CSVRecord record, Map<String, String> columnMapping) {
        String categorical = resolveMappedValue(record, columnMapping, "ward.type", "ward_type");
        if (!isBlank(categorical)) {
            String norm = categorical.trim().toLowerCase(Locale.ROOT);
            if (norm.contains("icu") || norm.contains("intensive")) return WardType.ICU;
            if (norm.contains("er") || norm.contains("emerg")) return WardType.ER;
            if (norm.contains("ip") || norm.contains("inpat")) return WardType.IP;
            if (norm.contains("op") || norm.contains("outpat")) return WardType.OP;
        }

        String ipCol = resolveMappedHeader(columnMapping, "ward.ip", "hosp_ward_IP");
        String opCol = resolveMappedHeader(columnMapping, "ward.op", "hosp_ward_OP");
        String erCol = resolveMappedHeader(columnMapping, "ward.er", "hosp_ward_ER");
        String icuCol = resolveMappedHeader(columnMapping, "ward.icu", "hosp_ward_ICU");

        if ("1".equals(csvValue(record, ipCol))) {
            return WardType.IP;
        }
        if ("1".equals(csvValue(record, opCol))) {
            return WardType.OP;
        }
        if ("1".equals(csvValue(record, erCol))) {
            return WardType.ER;
        }
        if ("1".equals(csvValue(record, icuCol))) {
            return WardType.ICU;
        }
        return null;
    }

    static SusceptibilityType parseSusceptibility(String raw) {
        if (isBlank(raw)) {
            return null;
        }
        String normalized = raw.trim().toUpperCase(Locale.ROOT).replace('-', ' ').replaceAll("\\s+", " ");
        return switch (normalized) {
            case "S", "SUSCEPTIBLE", "SENSITIVE", "SDD", "SUSCEPTIBLE DOSE DEPENDENT" -> SusceptibilityType.Susceptible;
            case "I", "INTERMEDIATE" -> SusceptibilityType.Intermediate;
            case "R", "RESISTANT" -> SusceptibilityType.Resistant;
            default -> null;
        };
    }

    static Boolean parsePositiveOnly(String value) {
        if (isBlank(value)) {
            return null;
        }
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        if ("1".equals(normalized) || "true".equals(normalized)) {
            return Boolean.TRUE;
        }
        if ("0".equals(normalized) || "false".equals(normalized)) {
            return Boolean.FALSE;
        }
        return null;
    }

    static String parseGender(String value) {
        if (isBlank(value)) {
            return null;
        }
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        if ("null".equals(normalized)) {
            return null;
        }
        if ("f".equals(normalized) || "female".equals(normalized)) {
            return "female";
        }
        if ("m".equals(normalized) || "male".equals(normalized)) {
            return "male";
        }
        return null;
    }

    static int countRows(Path csvPath) throws IOException {
        int count = 0;
        try (Reader reader = Files.newBufferedReader(csvPath, StandardCharsets.UTF_8);
             CSVParser parser = csvParser(reader)) {
            Iterator<CSVRecord> iterator = parser.iterator();
            while (iterator.hasNext()) {
                iterator.next();
                count++;
            }
        }
        return count;
    }

    static int initialCapacityFor(int expectedEntries) {
        if (expectedEntries <= 0) {
            return 16;
        }
        return (int) Math.ceil(expectedEntries / 0.75d);
    }

    static CSVParser csvParser(Reader reader) throws IOException {
        CSVFormat format = CSVFormat.DEFAULT.builder()
                .setHeader()
                .setSkipHeaderRecord(true)
                .setIgnoreHeaderCase(true)
                .setTrim(true)
                .build();
        return new CSVParser(reader, format);
    }

    static String resolveMappedHeader(Map<String, String> columnMapping, String key, String defaultHeader) {
        if (columnMapping != null && columnMapping.containsKey(key)) {
            String mapped = columnMapping.get(key);
            if (mapped != null && !mapped.isBlank()) {
                return mapped.trim();
            }
        }
        return defaultHeader;
    }

    static String resolveMappedValue(CSVRecord record, Map<String, String> columnMapping, String key, String defaultHeader) {
        String header = resolveMappedHeader(columnMapping, key, defaultHeader);
        return csvValue(record, header);
    }

    static OffsetDateTime sourceEventTime(CSVRecord record) { return sourceTime(record, false); }

    static OffsetDateTime sourceResultTime(CSVRecord record) { return sourceTime(record, true); }

    static OffsetDateTime sourceTime(CSVRecord record, boolean result) {
        Set<OffsetDateTime> matches = new LinkedHashSet<>();
        for (String header : record.toMap().keySet()) {
            String normalized = header.toLowerCase(Locale.ROOT).replaceAll("[^a-z]", "");
            boolean semantic = result ? normalized.contains("result") || normalized.contains("ast")
                    : normalized.contains("order") || normalized.contains("culture") || normalized.contains("encounter");
            if (!semantic || !(normalized.contains("time") || normalized.contains("date") || normalized.contains("timestamp"))) continue;
            String value = csvValue(record, header);
            if (isBlank(value)) continue;
            value = value.replaceFirst("^(\\d{4}-\\d{2}-\\d{2})\\s+(?=\\d{2}:)", "$1T");
            try { matches.add(OffsetDateTime.parse(value.trim())); continue; } catch (RuntimeException ignored) { }
            try { matches.add(java.time.Instant.parse(value.trim()).atOffset(java.time.ZoneOffset.UTC)); continue; } catch (RuntimeException ignored) { }
            try { matches.add(java.time.LocalDateTime.parse(value.trim()).atOffset(java.time.ZoneOffset.UTC)); continue; } catch (RuntimeException ignored) { }
            try { matches.add(java.time.LocalDate.parse(value.trim()).atStartOfDay().atOffset(java.time.ZoneOffset.UTC)); } catch (RuntimeException ignored) { }
        }
        return matches.size() == 1 ? matches.iterator().next() : null;
    }

    static Boolean sourcePreliminary(CSVRecord record) {
        boolean explicitFlagHeader = false;
        for (String header : record.toMap().keySet()) {
            String normalizedHeader = header.toLowerCase(Locale.ROOT).replaceAll("[^a-z]", "");
            if (!normalizedHeader.contains("prelim") || !(normalizedHeader.contains("flag") || normalizedHeader.endsWith("ast"))) continue;
            explicitFlagHeader = true;
            String value = csvValue(record, header);
            if (isBlank(value)) continue;
            if (Set.of("true", "yes", "y", "1", "x", "preliminary").contains(value.trim().toLowerCase(Locale.ROOT))) return true;
            if (Set.of("false", "no", "n", "0", "final").contains(value.trim().toLowerCase(Locale.ROOT))) return false;
        }
        return explicitFlagHeader ? Boolean.FALSE : null;
    }

    static String csvValue(CSVRecord record, String key) {
        if (record == null || key == null) {
            return "";
        }
        try {
            String value = record.get(key);
            return value == null ? "" : value.trim();
        } catch (IllegalArgumentException ex) {
            return "";
        }
    }

    static String normalize(String value) {
        if (value == null) {
            return "";
        }
        return value.trim().toLowerCase(Locale.ROOT);
    }

    static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
