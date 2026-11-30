package com.aide.ingestion.service;

import com.aide.ingestion.dto.MappingPlanDto;
import com.aide.ingestion.dto.MappingStepDto;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Executes the small, versioned mapping operation set without evaluating code. */
@Component
public class DeclarativeMappingExecutor {
    private static final Set<String> SUPPORTED = Set.of("rename", "copy", "coalesce", "trim", "lowercase",
            "uppercase", "valuemap", "parseinteger", "parsedecimal", "parsedate", "agebucket", "filtereq",
            "unpivotantibiotics", "decodeonehot");
    private static final Pattern AGE_RANGE = Pattern.compile("^\\s*(\\d+)\\s*[-–]\\s*(\\d+)\\s*$");

    public List<Map<String, Object>> execute(MappingPlanDto plan, Map<String, Object> input) {
        if (plan == null || plan.getVersion() != 1) throw new IllegalArgumentException("Unsupported mapping plan version");
        List<Map<String, Object>> rows = new ArrayList<>();
        rows.add(new LinkedHashMap<>(input));
        if (plan.getSteps() == null) return rows;
        for (MappingStepDto step : plan.getSteps()) {
            if (step == null) throw new IllegalArgumentException("Mapping steps cannot be null");
            String op = step.getOperation() == null ? "" : step.getOperation().toLowerCase(Locale.ROOT);
            if (!SUPPORTED.contains(op)) throw new IllegalArgumentException("Unsupported mapping operation: " + step.getOperation());
            if (op.equals("unpivotantibiotics")) {
                rows = unpivot(rows, step);
            } else {
                rows = rows.stream().map(row -> apply(row, step, op)).filter(Objects::nonNull).toList();
            }
        }
        return rows;
    }

    private Map<String, Object> apply(Map<String, Object> row, MappingStepDto step, String op) {
        String source = step.getSource();
        String target = step.getTarget();
        Object value = source == null ? null : row.get(source);
        switch (op) {
            case "rename" -> { if (target != null && value != null) { row.put(target, value); row.remove(source); } }
            case "copy" -> { if (target != null && value != null) row.put(target, value); }
            case "coalesce" -> {
                if (target != null && (row.get(target) == null || row.get(target).toString().isBlank())) {
                    Object resolved = value;
                    Object alternatives = option(step, "sources");
                    if (alternatives instanceof Collection<?> candidates) {
                        for (Object candidate : candidates) {
                            if (candidate != null && row.get(candidate.toString()) != null && !row.get(candidate.toString()).toString().isBlank()) {
                                resolved = row.get(candidate.toString()); break;
                            }
                        }
                    }
                    if (resolved != null) row.put(target, resolved);
                }
            }
            case "trim" -> setString(row, target == null ? source : target, value, String::trim);
            case "lowercase" -> setString(row, target == null ? source : target, value, v -> v.toLowerCase(Locale.ROOT));
            case "uppercase" -> setString(row, target == null ? source : target, value, v -> v.toUpperCase(Locale.ROOT));
            case "valuemap" -> {
                Object values = option(step, "values");
                if (value != null && values instanceof Map<?, ?> map) {
                    Object replacement = map.get(value.toString());
                    if (replacement == null) replacement = map.get(value.toString().trim().toLowerCase(Locale.ROOT));
                    if (replacement != null) row.put(target == null ? source : target, replacement);
                }
            }
            case "parseinteger" -> { if (value != null) row.put(target == null ? source : target, new BigDecimal(value.toString().trim()).intValueExact()); }
            case "parsedecimal" -> { if (value != null) row.put(target == null ? source : target, new BigDecimal(value.toString().trim())); }
            case "parsedate" -> parseDate(row, step, value);
            case "agebucket" -> ageBucket(row, target == null ? source : target, value);
            case "filtereq" -> { if (!Objects.equals(value == null ? null : value.toString(), Objects.toString(option(step, "value"), null))) return null; }
            case "decodeonehot" -> decodeOneHot(row, step);
            default -> throw new IllegalArgumentException("Unsupported mapping operation: " + op);
        }
        return row;
    }

    private List<Map<String, Object>> unpivot(List<Map<String, Object>> rows, MappingStepDto step) {
        String suffix = Objects.toString(option(step, "suffixPattern"), "_(MIC|I|INTERPRETATION)$");
        Pattern pattern = Pattern.compile(suffix, Pattern.CASE_INSENSITIVE);
        List<Map<String, Object>> result = new ArrayList<>();
        String antibioticField = Objects.toString(option(step, "antibioticField"), "antibiotic");
        String micField = Objects.toString(option(step, "micField"), "mic");
        String interpretationField = Objects.toString(option(step, "interpretationField"), "susceptibility");
        for (Map<String, Object> row : rows) {
            Map<String, Map<String, Object>> families = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
            for (var entry : row.entrySet()) {
                if (entry.getValue() == null || entry.getValue().toString().isBlank()) continue;
                Matcher matcher = pattern.matcher(entry.getKey());
                if (!matcher.find()) continue;
                String family = entry.getKey().substring(0, matcher.start()).trim();
                String kind = matcher.group(1).toLowerCase(Locale.ROOT);
                String field = kind.equals("mic") ? micField : interpretationField;
                families.computeIfAbsent(family, ignored -> new LinkedHashMap<>()).put(field, entry.getValue());
            }
            for (var family : families.entrySet()) {
                if (family.getValue().get(interpretationField) == null && family.getValue().get(micField) == null) continue;
                Map<String, Object> mapped = new LinkedHashMap<>(row);
                mapped.put(antibioticField, family.getKey());
                mapped.putAll(family.getValue());
                result.add(mapped);
            }
        }
        return result;
    }

    private void decodeOneHot(Map<String, Object> row, MappingStepDto step) {
        String prefix = step.getSource() == null ? "" : step.getSource();
        String target = step.getTarget();
        if (target == null) throw new IllegalArgumentException("decodeOneHot requires a target field");
        List<String> active = new ArrayList<>();
        for (var entry : row.entrySet()) {
            if (!entry.getKey().startsWith(prefix) || entry.getValue() == null) continue;
            String value = entry.getValue().toString().trim();
            if (Set.of("1", "true", "x", "yes").contains(value.toLowerCase(Locale.ROOT))) {
                active.add(entry.getKey().substring(prefix.length()));
            }
        }
        if (active.size() > 1) throw new IllegalArgumentException("Multiple active one-hot values for " + prefix + ": " + active);
        if (!active.isEmpty()) row.put(target, active.get(0));
    }

    private void ageBucket(Map<String, Object> row, String target, Object value) {
        if (value == null || target == null) return;
        String text = value.toString().trim();
        if (text.matches("\\d+(?:\\.0+)?")) {
            String bucket = CanonicalAgeGroups.surveillance(text);
            if (bucket != null) row.put(target, bucket);
        }
    }

    private void parseDate(Map<String, Object> row, MappingStepDto step, Object value) {
        if (value == null) return;
        String text = value.toString().trim();
        Object configured = option(step, "patterns");
        LocalDate parsed = null;
        if (configured instanceof Collection<?> patterns) {
            for (Object patternValue : patterns) {
                String pattern = Objects.toString(patternValue, "");
                try {
                    parsed = "ISO_LOCAL_DATE".equals(pattern) ? LocalDate.parse(text)
                            : LocalDate.parse(text, DateTimeFormatter.ofPattern(pattern, Locale.ROOT));
                    break;
                } catch (Exception ignored) { }
            }
        } else if (text.matches("\\d{4}-\\d{2}-\\d{2}")) {
            parsed = LocalDate.parse(text);
        } else if (text.matches("\\d{1,2}/\\d{1,2}/\\d{4}")) {
            String[] parts = text.split("/");
            int first = Integer.parseInt(parts[0]);
            int second = Integer.parseInt(parts[1]);
            if (first <= 12 && second <= 12) {
                throw new IllegalArgumentException("Ambiguous date " + text + "; choose M/d/uuuu or d/M/uuuu");
            }
            String pattern = first > 12 ? "d/M/uuuu" : "M/d/uuuu";
            parsed = LocalDate.parse(text, DateTimeFormatter.ofPattern(pattern, Locale.ROOT));
        }
        if (parsed == null) throw new IllegalArgumentException("Cannot parse date value: " + text);
        String target = step.getTarget() == null ? step.getSource() : step.getTarget();
        if (target == null) throw new IllegalArgumentException("parseDate requires a source or target field");
        row.put(target, parsed.toString());
    }

    private void setString(Map<String, Object> row, String target, Object value, java.util.function.UnaryOperator<String> op) {
        if (target != null && value != null) row.put(target, op.apply(value.toString()));
    }

    private Object option(MappingStepDto step, String name) { return step.getOptions() == null ? null : step.getOptions().get(name); }
}
