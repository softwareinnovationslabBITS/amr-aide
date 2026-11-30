package com.analytical.amr.util;

import java.util.HashMap;
import java.util.Map;

/**
 * Helper methods for reading parser config and header mappings.
 */
public final class CsvParserConfigUtil {

    private CsvParserConfigUtil() {
    }

    public static Integer getInt(Map<String, Object> parserConfig, String key) {
        if (parserConfig == null || parserConfig.isEmpty()) {
            return null;
        }
        Object value = parserConfig.get(key);
        if (value == null) {
            return null;
        }
        try {
            return Integer.parseInt(value.toString());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public static String getString(Map<String, Object> parserConfig, String key, String defaultValue) {
        if (parserConfig == null || parserConfig.isEmpty()) {
            return defaultValue;
        }
        Object value = parserConfig.get(key);
        return value == null ? defaultValue : value.toString();
    }

    public static boolean getBoolean(Map<String, Object> parserConfig, String key, boolean defaultValue) {
        if (parserConfig == null || parserConfig.isEmpty()) {
            return defaultValue;
        }
        Object value = parserConfig.get(key);
        if (value == null) {
            return defaultValue;
        }
        if (value instanceof Boolean boolValue) {
            return boolValue;
        }
        String normalized = value.toString().trim().toLowerCase();
        if (normalized.isEmpty()) {
            return defaultValue;
        }
        if ("true".equals(normalized) || "1".equals(normalized) || "yes".equals(normalized)) {
            return true;
        }
        if ("false".equals(normalized) || "0".equals(normalized) || "no".equals(normalized)) {
            return false;
        }
        return defaultValue;
    }

    public static Map<String, Integer> resolveMappedFieldIndexes(
            Map<String, Object> parserConfig,
            Map<String, Integer> headerIndex) {
        Map<String, Integer> mapped = new HashMap<>();
        if (parserConfig == null || parserConfig.isEmpty()) {
            return mapped;
        }

        Object fieldMappingsObj = parserConfig.get(AmrIngestionConstants.ParserConfigKeys.FIELD_MAPPINGS);
        if (!(fieldMappingsObj instanceof Map<?, ?> fieldMappingsMap)) {
            return mapped;
        }

        for (Map.Entry<?, ?> entry : fieldMappingsMap.entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null) {
                continue;
            }
            String canonicalField = entry.getKey().toString().trim();
            String mappedHeader = entry.getValue().toString().trim().toLowerCase();
            if (canonicalField.isEmpty() || mappedHeader.isEmpty()) {
                continue;
            }
            Integer idx = headerIndex.get(mappedHeader);
            if (idx != null) {
                mapped.put(canonicalField, idx);
            }
        }
        return mapped;
    }
}
