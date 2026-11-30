package com.aide.ingestion.transform;

import java.util.*;

/**
 * Base abstract class for Groovy transformers, providing standard helper utility methods to ensure
 * deterministic mapping into fixed database enums without dynamic schema alterations.
 */
public abstract class BaseDataTransformer implements DataTransformer {

    @Override
    public abstract List<Map<String, Object>> transform(
            Map<String, Object> record, Map<String, Object> referenceMaps);

    /**
     * Overload for resilient Groovy dynamic dispatch: accepts generic Object containers and
     * candidate lists/arrays/closures.
     */
    public Object findVal(Object container, Object candidates) {
        if (container == null || candidates == null) return null;
        List<String> candList;
        if (candidates instanceof List<?> l) {
            candList = l.stream().map(Object::toString).toList();
        } else if (candidates.getClass().isArray()) {
            candList = Arrays.stream((Object[]) candidates).map(Object::toString).toList();
        } else {
            candList = List.of(candidates.toString());
        }

        if (container instanceof Map<?, ?> m) {
            @SuppressWarnings("unchecked")
            Map<String, Object> map = (Map<String, Object>) m;
            return findVal(map, candList);
        }
        if (container instanceof groovy.lang.Closure<?> closure) {
            try {
                Object res = closure.call();
                return findVal(res, candList);
            } catch (Exception ignored) {
                return null;
            }
        }
        return null;
    }

    /**
     * Looks up value from record using candidates in order, ignoring case and whitespace. Supports
     * explicit dotted paths into nested maps. Unqualified names search nested maps recursively.
     */
    public Object findVal(Map<String, Object> record, List<String> candidates) {
        if (record == null || candidates == null) return null;
        for (String candidate : candidates) {
            if (candidate == null) continue;
            for (Map.Entry<String, Object> entry : record.entrySet()) {
                String key = entry.getKey();
                if (key == null) continue;
                if (sameLookupKey(key, candidate)) {
                    Object val = entry.getValue();
                    if (val instanceof Map || val instanceof Collection) {
                        return val;
                    }
                    if (val != null) {
                        String s = val.toString().trim();
                        if (!s.isEmpty()
                                && !"-".equals(s)
                                && !"NULL".equalsIgnoreCase(s)
                                && !"NA".equalsIgnoreCase(s)) {
                            return val;
                        }
                    }
                }
            }
            int separator = candidate.indexOf('.');
            if (separator > 0) {
                String section = candidate.substring(0, separator);
                for (Map.Entry<String, Object> entry : record.entrySet()) {
                    if (sameLookupKey(entry.getKey(), section)
                            && entry.getValue() instanceof Map<?, ?> nested) {
                        @SuppressWarnings("unchecked")
                        Map<String, Object> values = (Map<String, Object>) nested;
                        Object found = findVal(values, List.of(candidate.substring(separator + 1)));
                        if (found != null) return found;
                    }
                }
            }
        }
        List<String> unqualified =
                candidates.stream()
                        .filter(candidate -> candidate != null && !candidate.contains("."))
                        .toList();
        if (unqualified.isEmpty()) return null;

        // Search nested maps (e.g. relational zip bundles containing cohort, demographics, ward)
        for (Object val : record.values()) {
            if (val instanceof Map) {
                @SuppressWarnings("unchecked")
                Map<String, Object> nested = (Map<String, Object>) val;
                Object found = findVal(nested, unqualified);
                if (found != null) {
                    return found;
                }
            }
        }

        return null;
    }

    /**
     * Looks up candidates only within the named nested sections, in section order. Clinical ZIP
     * inputs commonly expose a bundle of related tables; this overload lets generated mappings
     * state which tables may supply a value without duplicating traversal logic in each
     * transformer.
     */
    public Object findVal(
            Map<String, Object> record, List<String> containers, List<String> candidates) {
        if (record == null || containers == null || candidates == null) return null;
        for (String container : containers) {
            if (container == null) continue;
            for (Map.Entry<String, Object> entry : record.entrySet()) {
                if (sameLookupKey(entry.getKey(), container)) {
                    Object found = findValInSection(entry.getValue(), candidates);
                    if (found != null) return found;
                }
            }
        }
        return null;
    }

    private Object findValInSection(Object section, List<String> candidates) {
        if (section instanceof Map<?, ?> map) {
            @SuppressWarnings("unchecked")
            Map<String, Object> values = (Map<String, Object>) map;
            return findVal(values, candidates);
        }
        if (section instanceof Collection<?> rows) {
            for (Object row : rows) {
                if (row instanceof Map<?, ?> map) {
                    @SuppressWarnings("unchecked")
                    Map<String, Object> values = (Map<String, Object>) map;
                    Object found = findVal(values, candidates);
                    if (found != null) return found;
                }
            }
        }
        return null;
    }

    private boolean sameLookupKey(String left, String right) {
        return DataTransformer.isKeyEquivalent(left, right);
    }

    /**
     * Parses JSON object/array cells with the application JSON parser; leaves ordinary text
     * unchanged.
     */
    public Object parseStructuredValue(Object value) {
        if (!(value instanceof CharSequence)) return value;
        String text = value.toString().trim();
        if (text.length() < 2
                || !((text.startsWith("{") && text.endsWith("}"))
                        || (text.startsWith("[") && text.endsWith("]")))) return value;
        try {
            com.fasterxml.jackson.databind.JsonNode node = STRUCTURED_VALUE_MAPPER.readTree(text);
            if (node != null && (node.isObject() || node.isArray())) {
                return toMutableStructuredValue(node);
            }
        } catch (com.fasterxml.jackson.core.JsonProcessingException ignored) {
            return value;
        }
        return value;
    }

    private Object toMutableStructuredValue(com.fasterxml.jackson.databind.JsonNode node) {
        if (node.isObject()) {
            Map<String, Object> values = new LinkedHashMap<>();
            node.fields()
                    .forEachRemaining(
                            field ->
                                    values.put(
                                            field.getKey(),
                                            toMutableStructuredValue(field.getValue())));
            return values;
        }
        if (node.isArray()) {
            List<Object> values = new ArrayList<>(node.size());
            node.forEach(value -> values.add(toMutableStructuredValue(value)));
            return values;
        }
        if (node.isNull()) return null;
        return STRUCTURED_VALUE_MAPPER.convertValue(node, Object.class);
    }

    private static final com.fasterxml.jackson.databind.ObjectMapper STRUCTURED_VALUE_MAPPER =
            new com.fasterxml.jackson.databind.ObjectMapper();

    /** Parses numeric integer safely from string, double, or formatted number. */
    public Integer parseInteger(Object val) {
        if (val == null) return null;
        if (val instanceof Number) return (int) Math.round(((Number) val).doubleValue());
        String str = val.toString().trim();
        if (str.isEmpty() || "-".equals(str)) return null;
        // Do not parse range strings (e.g. "13 to 18 Years", "13-18", "65-84") into mashed integers
        String lower = str.toLowerCase(Locale.ROOT);
        if (lower.contains("to")
                || lower.contains("years")
                || lower.contains("year")
                || lower.matches(".*\\d+\\s*-\\s*\\d+.*")) {
            return null;
        }
        try {
            if (str.contains(".")) {
                return (int) Math.round(Double.parseDouble(str));
            }
            return Integer.parseInt(str.replaceAll("[^0-9-]", ""));
        } catch (Exception ignored) {
            return null;
        }
    }

    /**
     * Extracts a 4-digit collection year (1900-2100) from an integer year, double, or any supported
     * date/timestamp string (e.g. '2023-11-24', '12/10/2022', ISO timestamps).
     */
    public Integer extractYear(Object val) {
        if (val == null) return null;
        Integer direct = parseInteger(val);
        if (direct != null && direct >= 1900 && direct <= 2100) return direct;
        String dateStr = parseDate(val);
        if (dateStr != null && dateStr.length() >= 4) {
            try {
                int y = Integer.parseInt(dateStr.substring(0, 4));
                if (y >= 1900 && y <= 2100) return y;
            } catch (Exception ignored) {
            }
        }
        return null;
    }

    /** Maps source ages and ranges to Surveillance reporting bands. */
    public String mapToCanonicalAgeGroup(Object val) {
        return com.aide.ingestion.service.CanonicalAgeGroups.surveillance(val);
    }

    /** Maps point ages and interval labels to the shared clinical reporting bands. */
    public String mapToCanonicalClinicalAgeGroup(Object val) {
        return com.aide.ingestion.service.CanonicalAgeGroups.clinical(val, null);
    }

    /** Maps gender strictly to fixed enum: MALE, FEMALE, OTHER, UNKNOWN. */
    public String parseGender(Object val) {
        if (val == null) return "UNKNOWN";
        String s = val.toString().trim().toUpperCase(Locale.ROOT);
        if ("M".equals(s) || "MALE".equals(s)) return "MALE";
        if ("F".equals(s) || "FEMALE".equals(s)) return "FEMALE";
        if ("O".equals(s) || "OTHER".equals(s) || "NONBINARY".equals(s.replaceAll("[\\s-]", "")))
            return "OTHER";
        return "UNKNOWN";
    }

    /** Maps patient type strictly to fixed enum: INPATIENT, OUTPATIENT, UNKNOWN. */
    public String parsePatientType(Object val) {
        if (val == null) return "UNKNOWN";
        String normalized = val.toString().toUpperCase(Locale.ROOT).replaceAll("[^A-Z]", "");
        return switch (normalized) {
            case "IN", "IP", "INPATIENT" -> "INPATIENT";
            case "OUT", "OP", "OUTPATIENT" -> "OUTPATIENT";
            default -> "UNKNOWN";
        };
    }

    /**
     * Maps susceptibility interpretation strictly to fixed enum: RESISTANT, INTERMEDIATE,
     * SUSCEPTIBLE.
     */
    public String parseSusceptibility(Object val) {
        return AstInterpretation.parse(val);
    }

    public Object propertyMissing(String name) {
        return null;
    }

    public void propertyMissing(String name, Object value) {
        // Safe no-op for dynamic property assignment in Groovy sandbox
    }

    /** Resolves antibiotic drug alias to canonical name from taxonomy dictionary. */
    @SuppressWarnings("unchecked")
    public String resolveDrug(Object rawDrug, Object drugMapObj) {
        if (rawDrug == null) return null;
        if (rawDrug instanceof com.aide.ingestion.dto.TaxonomyDrugDto dto) {
            return dto.getCanonicalName();
        }
        if (rawDrug instanceof Map<?, ?> rawMap) {
            Object cn = rawMap.get("canonicalName");
            if (cn != null && !cn.toString().isBlank()) return cn.toString().trim();
        }
        String s = rawDrug.toString().trim();
        if (s.isBlank()) return null;
        if (drugMapObj instanceof Map) {
            Map<?, ?> drugMap = (Map<?, ?>) drugMapObj;
            String clean = s.toLowerCase(Locale.ROOT);
            Object dto = drugMap.get(clean);
            if (dto instanceof com.aide.ingestion.dto.TaxonomyDrugDto tDto) {
                return tDto.getCanonicalName();
            } else if (dto instanceof Map<?, ?> m) {
                Object cn = m.get("canonicalName");
                if (cn != null && !cn.toString().isBlank()) return cn.toString().trim();
            } else if (dto != null) {
                return dto.toString();
            }
        }
        return s;
    }

    /** Resolves pathogen species alias to canonical name from taxonomy dictionary. */
    @SuppressWarnings("unchecked")
    public Object resolvePathogen(Object rawSpecies, Object pathogenMapObj) {
        if (rawSpecies == null) return null;
        if (rawSpecies instanceof com.aide.ingestion.dto.TaxonomyPathogenDto dto) {
            return dto;
        }
        if (rawSpecies instanceof Map<?, ?> rawMap) {
            return com.aide.ingestion.dto.TaxonomyPathogenDto.builder()
                    .canonicalSpecies(
                            rawMap.get("canonicalSpecies") != null
                                    ? rawMap.get("canonicalSpecies").toString()
                                    : rawSpecies.toString())
                    .aliasSpecies(
                            rawMap.get("aliasSpecies") != null
                                    ? rawMap.get("aliasSpecies").toString()
                                    : rawSpecies.toString())
                    .genus(rawMap.get("genus") != null ? rawMap.get("genus").toString() : null)
                    .family(rawMap.get("family") != null ? rawMap.get("family").toString() : null)
                    .build();
        }
        String s = rawSpecies.toString().trim();
        if (s.isBlank()) return null;
        if (pathogenMapObj instanceof Map) {
            Map<?, ?> bugMap = (Map<?, ?>) pathogenMapObj;
            String clean = s.toLowerCase(Locale.ROOT);
            Object dto = bugMap.get(clean);
            if (dto instanceof com.aide.ingestion.dto.TaxonomyPathogenDto pDto) {
                return pDto;
            } else if (dto instanceof Map<?, ?> m) {
                return com.aide.ingestion.dto.TaxonomyPathogenDto.builder()
                        .canonicalSpecies(
                                m.get("canonicalSpecies") != null
                                        ? m.get("canonicalSpecies").toString()
                                        : s)
                        .aliasSpecies(
                                m.get("aliasSpecies") != null
                                        ? m.get("aliasSpecies").toString()
                                        : s)
                        .genus(m.get("genus") != null ? m.get("genus").toString() : null)
                        .family(m.get("family") != null ? m.get("family").toString() : null)
                        .build();
            } else if (dto != null) {
                return new com.aide.ingestion.dto.TaxonomyPathogenDto(dto.toString());
            }
        }
        return new com.aide.ingestion.dto.TaxonomyPathogenDto(s);
    }

    /** Resolves species string from raw species using taxonomy reference dictionary. */
    public String resolveSpecies(Object rawSpecies, Object pathogenMapObj) {
        Object res = resolvePathogen(rawSpecies, pathogenMapObj);
        return res != null
                ? res.toString()
                : (rawSpecies != null ? rawSpecies.toString().trim() : null);
    }

    /** Resolves genus from species or taxonomy. */
    public String resolveGenus(Object rawSpecies, Object pathogenMapObj) {
        if (rawSpecies == null) return null;
        if (rawSpecies instanceof com.aide.ingestion.dto.TaxonomyPathogenDto dto) {
            return dto.getGenus() != null
                    ? dto.getGenus()
                    : resolveGenus(dto.getCanonicalSpecies(), pathogenMapObj);
        }
        Object resolved = resolvePathogen(rawSpecies, pathogenMapObj);
        if (resolved instanceof com.aide.ingestion.dto.TaxonomyPathogenDto dto) {
            if (dto.getGenus() != null) return dto.getGenus();
            resolved = dto.getCanonicalSpecies();
        }
        String target =
                (resolved != null && !resolved.toString().isBlank())
                        ? resolved.toString().trim()
                        : rawSpecies.toString().trim();
        String[] parts = target.trim().split("\\s+");
        return parts.length > 0 ? parts[0] : target;
    }

    /** Resolves family from species or taxonomy. */
    public String resolveFamily(Object rawSpecies, Object pathogenMapObj) {
        if (rawSpecies == null) return null;
        if (rawSpecies instanceof com.aide.ingestion.dto.TaxonomyPathogenDto dto) {
            return dto.getFamily();
        }
        Object resolved = resolvePathogen(rawSpecies, pathogenMapObj);
        if (resolved instanceof com.aide.ingestion.dto.TaxonomyPathogenDto dto) {
            return dto.getFamily();
        }
        if (pathogenMapObj instanceof Map<?, ?> map) {
            String clean = rawSpecies.toString().trim().toLowerCase(Locale.ROOT);
            Object match = map.get(clean);
            if (match instanceof com.aide.ingestion.dto.TaxonomyPathogenDto dto) {
                return dto.getFamily();
            }
        }
        return null;
    }

    /**
     * Extracts numeric value from MIC string with qualifiers (e.g. '<=0.5' -> 0.5, '>32' -> 32.0,
     * '8 ug/mL' -> 8.0).
     */
    public Double parseMicNumeric(Object val) {
        if (val == null) return null;
        String s = val.toString().trim();
        if (s.isEmpty() || "-".equals(s) || "NA".equalsIgnoreCase(s) || "NULL".equalsIgnoreCase(s))
            return null;
        try {
            java.util.regex.Matcher m =
                    java.util.regex.Pattern.compile("([0-9]+(?:\\.[0-9]+)?)").matcher(s);
            if (m.find()) {
                return Double.parseDouble(m.group(1));
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    /**
     * Safely parses dates across multiple common formats (yyyy-MM-dd, dd/MM/yyyy, MM/dd/yyyy,
     * yyyy/MM/dd, etc.) and returns ISO 'yyyy-MM-dd' or original string.
     */
    public String parseDate(Object val) {
        if (val == null) return null;
        String s = val.toString().trim();
        if (s.isEmpty() || "-".equals(s) || "NULL".equalsIgnoreCase(s)) return null;
        if (s.length() >= 10 && s.charAt(4) == '-' && s.charAt(7) == '-') {
            return s.substring(0, 10);
        }
        String[] patterns = {
            "dd/MM/yyyy", "MM/dd/yyyy", "yyyy/MM/dd", "dd-MM-yyyy", "MM-dd-yyyy", "yyyyMMdd"
        };
        for (String pattern : patterns) {
            try {
                java.time.format.DateTimeFormatter dtf =
                        java.time.format.DateTimeFormatter.ofPattern(pattern);
                java.time.LocalDate d =
                        java.time.LocalDate.parse(s.split(" ")[0].split("T")[0], dtf);
                return d.toString();
            } catch (Exception ignored) {
            }
        }
        return s;
    }

    /**
     * Decodes one-hot encoded boolean flags (e.g. 'res_esbl=1', 'res_mrsa=true') with given prefix
     * into a list of active names.
     */
    public List<String> decodeOneHotFlags(Object recordObj, String prefix) {
        if (recordObj == null) return Collections.emptyList();
        if (recordObj instanceof groovy.lang.Closure<?> closure) {
            try {
                return decodeOneHotFlags(closure.call(), prefix);
            } catch (Exception ignored) {
                return Collections.emptyList();
            }
        }
        if (!(recordObj instanceof Map<?, ?>)) return Collections.emptyList();
        @SuppressWarnings("unchecked")
        Map<String, Object> record = (Map<String, Object>) recordObj;
        List<String> active = new ArrayList<>();
        String pfx = prefix != null ? prefix.toLowerCase(Locale.ROOT) : "";
        for (Map.Entry<String, Object> entry : record.entrySet()) {
            String k = entry.getKey().toLowerCase(Locale.ROOT);
            if (!pfx.isEmpty() && !k.startsWith(pfx)) continue;
            Object v = entry.getValue();
            if (v != null) {
                String str = v.toString().trim().toLowerCase(Locale.ROOT);
                if ("1".equals(str)
                        || "1.0".equals(str)
                        || "true".equals(str)
                        || "yes".equals(str)
                        || "y".equals(str)
                        || "+".equals(str)) {
                    String marker =
                            !pfx.isEmpty()
                                    ? entry.getKey().substring(pfx.length())
                                    : entry.getKey();
                    active.add(marker);
                }
            }
        }
        return active;
    }

    /** Convenience helper to decode ward code (e.g. 'IP', 'OP', 'ICU') from one-hot ward map. */
    public String decodeWard(Object wardRecord, String prefix) {
        List<String> active = decodeOneHotFlags(wardRecord, prefix != null ? prefix : "hosp_ward_");
        return active.isEmpty() ? null : active.get(0);
    }

    /**
     * Unpivots wide antibiotic columns into one result per drug when a supplied S/I/R
     * interpretation exists. MIC-only measurements are intentionally omitted.
     */
    @SuppressWarnings("unchecked")
    public List<Map<String, Object>> unpivotAntibiotics(
            Map<String, Object> record, Object drugMapObj) {
        if (record == null) return new ArrayList<>();
        Map<String, Map<String, Object>> byDrug = new LinkedHashMap<>();
        Set<String> interpretationFamilies = new HashSet<>();
        for (String header : record.keySet()) {
            if (header == null) continue;
            String normalized = header.trim().toLowerCase(Locale.ROOT);
            if (normalized.matches(".*_(?:ris|sir|interp|interpretation|i)$")) {
                interpretationFamilies.add(normalized.substring(0, normalized.lastIndexOf('_')));
            }
        }

        for (Map.Entry<String, Object> entry : record.entrySet()) {
            String rawKey = entry.getKey();
            if (rawKey == null) continue;
            String lowerKey = rawKey.toLowerCase(Locale.ROOT).trim();
            Object rawVal = entry.getValue();
            if (rawVal == null) continue;
            String valStr = rawVal.toString().trim();
            if (valStr.isEmpty()
                    || "-".equals(valStr)
                    || "NULL".equalsIgnoreCase(valStr)
                    || "NA".equalsIgnoreCase(valStr)) continue;

            String candidateDrug = null;
            boolean isMic = false;
            boolean isRis = false;

            if (lowerKey.endsWith("_mic") || lowerKey.endsWith("_conc")) {
                candidateDrug = rawKey.substring(0, rawKey.lastIndexOf('_'));
                isMic = true;
            } else if (lowerKey.endsWith("_ris")
                    || lowerKey.endsWith("_sir")
                    || lowerKey.endsWith("_interp")
                    || lowerKey.endsWith("_interpretation")
                    || lowerKey.endsWith("_i")) {
                candidateDrug = rawKey.substring(0, rawKey.lastIndexOf('_'));
                isRis = true;
            } else {
                Object resolvedObj = resolveDrug(rawKey, drugMapObj);
                String resolved = resolvedObj != null ? resolvedObj.toString() : null;
                boolean knownAlias =
                        drugMapObj instanceof Map<?, ?> dictionary
                                && dictionary.containsKey(lowerKey);
                if (interpretationFamilies.contains(lowerKey)
                        || knownAlias
                        || resolved != null && !resolved.equalsIgnoreCase(rawKey)) {
                    candidateDrug = rawKey;
                    if (parseSusceptibility(valStr) != null) {
                        isRis = true;
                    } else if (parseMicNumeric(valStr) != null) {
                        isMic = true;
                    }
                }
            }

            if (candidateDrug != null && !candidateDrug.isBlank()) {
                Object canonicalDrugObj = resolveDrug(candidateDrug, drugMapObj);
                String canonicalDrug;
                if (canonicalDrugObj instanceof Map<?, ?> m && m.get("canonicalName") != null) {
                    canonicalDrug = m.get("canonicalName").toString().trim();
                } else if (canonicalDrugObj instanceof com.aide.ingestion.dto.TaxonomyDrugDto dto) {
                    canonicalDrug = dto.getCanonicalName();
                } else if (canonicalDrugObj != null) {
                    canonicalDrug = canonicalDrugObj.toString().trim();
                } else {
                    canonicalDrug = candidateDrug.trim();
                }
                if (canonicalDrug == null || canonicalDrug.isBlank())
                    canonicalDrug = candidateDrug.trim();
                String canonicalName = canonicalDrug;
                String familyKey =
                        canonicalDrug.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
                Map<String, Object> astEntry =
                        byDrug.computeIfAbsent(
                                familyKey,
                                k -> {
                                    Map<String, Object> m = new LinkedHashMap<>();
                                    m.put("antibiotic", canonicalName);
                                    return m;
                                });

                if (isMic) {
                    Double mic = parseMicNumeric(valStr);
                    if (mic != null) astEntry.put("mic", valStr);
                } else if (isRis) {
                    String sus = parseSusceptibility(valStr);
                    if (sus != null) astEntry.put("interpretation", sus);
                }
            }
        }

        return byDrug.values().stream()
                .filter(result -> parseSusceptibility(result.get("interpretation")) != null)
                .map(value -> (Map<String, Object>) new LinkedHashMap<>(value))
                .collect(java.util.stream.Collectors.toCollection(ArrayList::new));
    }

    /**
     * Extracts resistance gene markers from record using admin-managed gene dictionary and dynamic
     * resistance prefix patterns (bla*, van*, mcr*, aac*, aph*).
     *
     * @param record Row map containing dataset columns
     * @param geneReferenceObj Admin gene reference map or collection
     * @return List of canonical gene maps with keys "geneName" (String) and "present" (Boolean)
     */
    @Override
    public List<Map<String, Object>> extractGenes(
            Map<String, Object> record, Object geneReferenceObj) {
        if (record == null || record.isEmpty()) return Collections.emptyList();

        Set<String> targetGeneAliases = new LinkedHashSet<>();
        Map<String, String> canonicalLookup = new HashMap<>();

        if (geneReferenceObj instanceof Map<?, ?> geneMap) {
            for (Map.Entry<?, ?> entry : geneMap.entrySet()) {
                if (entry.getKey() != null) {
                    String alias = entry.getKey().toString().trim().toLowerCase(Locale.ROOT);
                    targetGeneAliases.add(alias);
                    Object val = entry.getValue();
                    if (val instanceof com.aide.ingestion.dto.TaxonomyGeneDto dto
                            && dto.getCanonicalName() != null) {
                        canonicalLookup.put(alias, dto.getCanonicalName());
                    } else if (val instanceof Map<?, ?> m && m.get("canonicalName") != null) {
                        canonicalLookup.put(alias, m.get("canonicalName").toString());
                    }
                }
            }
        } else if (geneReferenceObj instanceof Collection<?> geneList) {
            for (Object item : geneList) {
                if (item != null) {
                    targetGeneAliases.add(item.toString().trim().toLowerCase(Locale.ROOT));
                }
            }
        }

        Map<String, Boolean> detected = new LinkedHashMap<>();

        // 1. Check known admin-configured gene columns
        for (Map.Entry<String, Object> entry : record.entrySet()) {
            String col = entry.getKey();
            if (col == null) continue;
            String normalizedCol = col.trim().toLowerCase(Locale.ROOT);
            String cleanLookup = normalizedCol.replaceAll("[^a-z0-9]", "");

            boolean matched =
                    targetGeneAliases.contains(normalizedCol)
                            || targetGeneAliases.contains(cleanLookup);
            String matchedAlias = normalizedCol;
            if (!matched) {
                for (String alias : targetGeneAliases) {
                    if (alias.replaceAll("[^a-z0-9]", "").equals(cleanLookup)) {
                        matched = true;
                        matchedAlias = alias;
                        break;
                    }
                }
            }

            if (matched) {
                Object rawVal = entry.getValue();
                if (rawVal != null) {
                    String v = rawVal.toString().trim();
                    if (!v.isEmpty()
                            && !"-".equals(v)
                            && !"null".equalsIgnoreCase(v)
                            && !"na".equalsIgnoreCase(v)) {
                        boolean isPresent =
                                !v.equalsIgnoreCase("Negative")
                                        && !v.equalsIgnoreCase("NEG")
                                        && !v.equals("0")
                                        && !v.equalsIgnoreCase("false");
                        String canonical = canonicalLookup.getOrDefault(matchedAlias, col.trim());
                        detected.put(canonical, isPresent);
                    }
                }
            }
        }

        // 2. Catch-all for prefix-based gene markers (bla*, van*, mcr*, aac*, aph*)
        for (Map.Entry<String, Object> entry : record.entrySet()) {
            String col = entry.getKey();
            if (col == null) continue;
            String lower = col.trim().toLowerCase(Locale.ROOT);
            if (lower.startsWith("bla")
                    || lower.startsWith("van")
                    || lower.startsWith("mcr")
                    || lower.startsWith("aac")
                    || lower.startsWith("aph")) {
                if (detected.containsKey(col.trim())) continue;
                Object rawVal = entry.getValue();
                if (rawVal != null) {
                    String v = rawVal.toString().trim();
                    if (!v.isEmpty()
                            && !"-".equals(v)
                            && !"null".equalsIgnoreCase(v)
                            && !"na".equalsIgnoreCase(v)) {
                        boolean isPresent =
                                !v.equalsIgnoreCase("Negative")
                                        && !v.equalsIgnoreCase("NEG")
                                        && !v.equals("0")
                                        && !v.equalsIgnoreCase("false");
                        detected.put(col.trim(), isPresent);
                    }
                }
            }
        }

        List<Map<String, Object>> result = new ArrayList<>(detected.size());
        detected.forEach(
                (geneName, present) -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("geneName", geneName);
                    m.put("present", present);
                    result.add(m);
                });
        return result;
    }
}
