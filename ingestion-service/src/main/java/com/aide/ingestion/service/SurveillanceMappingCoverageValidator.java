package com.aide.ingestion.service;

import java.math.BigDecimal;
import java.math.MathContext;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/** Checks that supplied AST readings and paired MIC values survive mapping. */
public final class SurveillanceMappingCoverageValidator {
    private static final Pattern INTERPRETATION =
            Pattern.compile("_(?:I|Interpretation|RIS|SIR|Interp)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern NUMBER =
            Pattern.compile("([<>]=?|=)?([0-9]+(?:\\.[0-9]*)?(?:[eE][+-]?[0-9]+)?)");

    private SurveillanceMappingCoverageValidator() {}

    public static void validate(
            String domain,
            Map<String, Object> input,
            Map<String, Object> output,
            Map<String, Object> references) {
        if (!"SURVEILLANCE".equalsIgnoreCase(domain)) return;
        List<?> results = output.get("results") instanceof List<?> values ? values : List.of();
        @SuppressWarnings("unchecked")
        Map<String, ?> drugs =
                references.get("drugs") instanceof Map<?, ?> values
                        ? (Map<String, ?>) values
                        : Map.of();
        Map<String, Map<?, ?>> emitted = new HashMap<>();
        for (Object item : results) {
            if (item instanceof Map<?, ?> result && result.get("antibiotic") != null) {
                Object rawAbx = result.get("antibiotic");
                String abxName;
                if (rawAbx instanceof Map<?, ?> m) {
                    Object cn = m.get("canonicalName");
                    abxName = cn != null ? cn.toString() : rawAbx.toString();
                } else if (rawAbx instanceof com.aide.ingestion.dto.TaxonomyDrugDto dto) {
                    abxName = dto.getCanonicalName();
                } else {
                    abxName = rawAbx.toString();
                }
                emitted.put(drugKey(abxName, drugs), result);
            }
        }
        for (String column : input.keySet()) {
            if (column == null || !INTERPRETATION.matcher(column).find()) continue;
            String antibiotic = INTERPRETATION.matcher(column).replaceFirst("");
            String sourceReading = interpretation(input.get(column));
            if (sourceReading.isEmpty()) continue;
            Map<?, ?> result = emitted.get(drugKey(antibiotic, drugs));
            if (result == null
                    || !sourceReading.equals(interpretation(result.get("interpretation")))) {
                org.slf4j.LoggerFactory.getLogger(SurveillanceMappingCoverageValidator.class)
                        .warn(
                                "AST coverage mismatch sourceColumn={} emittedResultCount={}",
                                column,
                                emitted.size());
                throw new IllegalArgumentException(
                        "Supplied AST interpretation was omitted or changed for "
                                + antibiotic
                                + ": sourceColumn="
                                + column
                                + ", expected="
                                + sourceReading
                                + ", actual="
                                + (result == null
                                        ? "missing result"
                                        : interpretation(result.get("interpretation")))
                                + ". Emit each recognized source antibiotic result exactly once.");
            }
            Object sourceMic = find(input, antibiotic + "_MIC", antibiotic + "_conc", antibiotic);
            if (!normalizeMeasurement(sourceMic).isEmpty()
                    && !normalizeMeasurement(sourceMic)
                            .equals(normalizeMeasurement(result.get("mic")))) {
                throw new IllegalArgumentException(
                        "Supplied MIC was omitted or changed for "
                                + antibiotic
                                + ": expected="
                                + diagnosticMeasurement(sourceMic)
                                + ", actual="
                                + diagnosticMeasurement(result.get("mic"))
                                + ". Preserve original measurement text in mic, including <, >, <="
                                + " or >=; parseMicNumeric alone loses comparison operators.");
            }
        }
    }

    private static String interpretation(Object value) {
        if (value == null) return "";
        return switch (value.toString()
                .trim()
                .toUpperCase(Locale.ROOT)
                .replace('-', ' ')
                .replaceAll("\\s+", " ")) {
            case "R", "RESISTANT" -> "R";
            case "I", "INTERMEDIATE" -> "I";
            case "S", "SUSCEPTIBLE", "SENSITIVE", "SDD", "SUSCEPTIBLE DOSE DEPENDENT" -> "S";
            default -> "";
        };
    }

    private static Object find(Map<String, Object> input, String... candidates) {
        for (String candidate : candidates) {
            for (Map.Entry<String, Object> item : input.entrySet()) {
                if (candidate.equalsIgnoreCase(item.getKey())
                        && !normalizeMeasurement(item.getValue()).isEmpty()) return item.getValue();
            }
        }
        return null;
    }

    private static String drugKey(String name, Map<String, ?> drugs) {
        return CanonicalRecordEnricher.canonicalDrugName(name, drugs)
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]", "");
    }

    private static String diagnosticMeasurement(Object value) {
        String normalized = normalizeMeasurement(value);
        return normalized.length() <= 80 ? normalized : normalized.substring(0, 80);
    }

    private static String normalizeMeasurement(Object value) {
        if (value == null) return "";
        String label =
                value.toString()
                        .trim()
                        .replaceAll("\\s+", "")
                        .replace("≤", "<=")
                        .replace("≥", ">=");
        if (List.of("", "-", "null", "na", "n/a", "nan").contains(label.toLowerCase(Locale.ROOT)))
            return "";
        var match = NUMBER.matcher(label);
        if (match.matches())
            return (match.group(1) == null ? "" : match.group(1))
                    + new BigDecimal(match.group(2))
                            .round(new MathContext(12))
                            .stripTrailingZeros()
                            .toPlainString();
        return label.toLowerCase(Locale.ROOT);
    }
}
