package com.aide.ingestion.transform;

import java.util.*;

/**
 * Common functional interface for all Groovy mapping scripts.
 * Maps incoming row/bundle data and reference taxonomy dictionaries
 * into canonical DTO attribute maps ready for analytical service persistence.
 */
public interface DataTransformer extends AutoCloseable {

    @Override
    default void close() throws Exception { }

    /**
     * Transforms a raw row or multi-file relational bundle into canonical record maps.
     *
     * @param record        Map containing incoming record data
     * @param referenceMaps Database taxonomies:
     *                      - "drugs": Map<alias, TaxonomyDrugDto>
     *                      - "pathogens": Map<alias, TaxonomyPathogenDto>
     *                      - "genes": Map<alias, TaxonomyGeneDto>
     * @return List of canonical attribute maps. Returns empty list if row should be skipped.
     */
    List<Map<String, Object>> transform(Map<String, Object> record, Map<String, Object> referenceMaps);

    default List<Map<String, Object>> extractGenes(Map<String, Object> record, Object geneReferenceObj) {
        return Collections.emptyList();
    }

    default Object findVal(Map<?, ?> record, Object candidateOrCandidates) {
        if (record == null || candidateOrCandidates == null) return null;
        if (candidateOrCandidates instanceof Iterable<?> iter) {
            for (Object c : iter) {
                Object res = matchKey(record, c);
                if (res != null) return res;
            }
        } else if (candidateOrCandidates instanceof Object[] arr) {
            for (Object c : arr) {
                Object res = matchKey(record, c);
                if (res != null) return res;
            }
        } else {
            return matchKey(record, candidateOrCandidates);
        }
        return null;
    }

    private Object matchKey(Map<?, ?> record, Object candidate) {
        if (candidate == null) return null;
        String cStr = candidate.toString();
        for (Map.Entry<?, ?> entry : record.entrySet()) {
            if (entry.getKey() != null) {
                if (isKeyEquivalent(entry.getKey().toString(), cStr)) {
                    Object val = entry.getValue();
                    if (val instanceof Map || val instanceof Collection) return val;
                    if (val != null && !val.toString().trim().isEmpty()) {
                        return val;
                    }
                }
            }
        }
        // If not found at top level, check nested maps (e.g. relational zip bundles with 'cohort', 'demographics', 'ward')
        for (Map.Entry<?, ?> entry : record.entrySet()) {
            if (entry.getValue() instanceof Map<?, ?> nestedMap) {
                Object nestedRes = matchKey(nestedMap, candidate);
                if (nestedRes != null) return nestedRes;
            }
        }
        return null;
    }

    static boolean isKeyEquivalent(String left, String right) {
        if (left == null || right == null) return false;
        if (left.equalsIgnoreCase(right)) return true;
        String leftClean = left.replaceAll("[\\s_-]+", "").toLowerCase(Locale.ROOT);
        String rightClean = right.replaceAll("[\\s_-]+", "").toLowerCase(Locale.ROOT);
        if (leftClean.equals(rightClean)) return true;
        String leftNorm = leftClean.replace("uid", "id");
        String rightNorm = rightClean.replace("uid", "id");
        if (leftNorm.equals(rightNorm)) return true;
        if ((leftNorm.contains("order") && rightNorm.contains("order"))
                || (leftNorm.contains("patient") && rightNorm.contains("patient"))
                || (leftNorm.contains("encounter") && rightNorm.contains("encounter"))) {
            if (leftNorm.endsWith(rightNorm) || rightNorm.endsWith(leftNorm)) {
                return true;
            }
        }
        if (isOrganismKey(leftNorm) && isOrganismKey(rightNorm)) return true;
        if (isDrugKey(leftNorm) && isDrugKey(rightNorm)) return true;
        if (isAstKey(leftNorm) && isAstKey(rightNorm)) return true;
        if (leftNorm.contains("specimen") && rightNorm.contains("specimen")) return true;
        return false;
    }

    static boolean isOrganismKey(String k) {
        if (k.contains("genus") || k.contains("family") || k.contains("group")) return false;
        return k.contains("organism") || k.contains("pathogen") || k.contains("species") || k.equals("bug");
    }

    static boolean isDrugKey(String k) {
        if (k.contains("class") || k.contains("category") || k.contains("family")) return false;
        return k.contains("antibiotic") || k.contains("antimicrobial") || k.contains("drug") || k.contains("agent");
    }

    static boolean isAstKey(String k) {
        if (k.contains("mic") || k.contains("dilution") || k.contains("zone") || k.contains("breakpoint")) return false;
        return k.contains("susceptibility") || k.contains("interpretation") || k.contains("sir") || k.contains("ris");
    }

    default Integer parseInteger(Object val) {
        if (val == null) return null;
        String s = val.toString().trim();
        if (s.isEmpty()) return null;
        try {
            String str = s.split("\\.")[0];
            return Integer.parseInt(str);
        } catch (Exception ignored) {
            try {
                java.util.regex.Matcher m = java.util.regex.Pattern.compile("^(\\d+)").matcher(s);
                if (m.find()) {
                    return Integer.parseInt(m.group(1));
                }
            } catch (Exception ignored2) {}
            return null;
        }
    }

    default String parseAgeGroup(Object val) {
        if (val == null) return null;
        String s = val.toString().trim();
        if (s.isEmpty() || "-".equals(s) || "NA".equalsIgnoreCase(s) || "NULL".equalsIgnoreCase(s)) return null;
        return s;
    }

    default String parseAgeGroup(Object ageGroupVal, Object ageVal) {
        return formatAgeGroup(ageGroupVal, ageVal);
    }

    default String parseSusceptibility(Object val) {
        return AstInterpretation.parse(val);
    }

    default Object resolveDrug(Object raw, Object drugMap) {
        if (raw == null) return "";
        if (raw instanceof com.aide.ingestion.dto.TaxonomyDrugDto dto) return dto.getCanonicalName();
        if (raw instanceof Map<?, ?> rawMap) {
            Object cn = rawMap.get("canonicalName");
            if (cn != null && !cn.toString().isBlank()) return cn.toString().trim();
        }
        String r = raw.toString().trim();
        if (drugMap instanceof Map<?, ?> map) {
            Object match = map.get(r.toLowerCase(Locale.ROOT));
            if (match instanceof com.aide.ingestion.dto.TaxonomyDrugDto dto) return dto.getCanonicalName();
            if (match instanceof Map<?, ?> m) {
                Object cn = m.get("canonicalName");
                if (cn != null && !cn.toString().isBlank()) return cn.toString().trim();
            }
            if (match != null) return match.toString();
        }
        return r;
    }

    default Object resolvePathogen(Object raw, Object bugMap) {
        if (raw == null) return "";
        if (raw instanceof com.aide.ingestion.dto.TaxonomyPathogenDto dto) return dto;
        if (raw instanceof Map<?, ?> rawMap) {
            return com.aide.ingestion.dto.TaxonomyPathogenDto.builder()
                    .canonicalSpecies(rawMap.get("canonicalSpecies") != null ? rawMap.get("canonicalSpecies").toString() : raw.toString())
                    .aliasSpecies(rawMap.get("aliasSpecies") != null ? rawMap.get("aliasSpecies").toString() : raw.toString())
                    .genus(rawMap.get("genus") != null ? rawMap.get("genus").toString() : null)
                    .family(rawMap.get("family") != null ? rawMap.get("family").toString() : null)
                    .build();
        }
        String r = raw.toString().trim();
        if (bugMap instanceof Map<?, ?> map) {
            Object match = map.get(r.toLowerCase(Locale.ROOT));
            if (match instanceof com.aide.ingestion.dto.TaxonomyPathogenDto dto) return dto;
            if (match instanceof Map<?, ?> m) {
                return com.aide.ingestion.dto.TaxonomyPathogenDto.builder()
                        .canonicalSpecies(m.get("canonicalSpecies") != null ? m.get("canonicalSpecies").toString() : r)
                        .aliasSpecies(m.get("aliasSpecies") != null ? m.get("aliasSpecies").toString() : r)
                        .genus(m.get("genus") != null ? m.get("genus").toString() : null)
                        .family(m.get("family") != null ? m.get("family").toString() : null)
                        .build();
            }
            if (match != null) return new com.aide.ingestion.dto.TaxonomyPathogenDto(match.toString());
        }
        return new com.aide.ingestion.dto.TaxonomyPathogenDto(r);
    }

    default String resolveGenus(Object raw, Object bugMap) {
        if (raw == null) return "";
        Object resolved = resolvePathogen(raw, bugMap);
        String r = resolved != null ? resolved.toString().trim() : raw.toString().trim();
        if (bugMap instanceof Map<?, ?> map) {
            Object match = map.get(r.toLowerCase(Locale.ROOT));
            if (match != null) {
                if (match instanceof Map<?, ?> m) {
                    Object g = m.get("genus");
                    if (g != null) return g.toString();
                }
                try {
                    var method = match.getClass().getMethod("getGenus");
                    Object g = method.invoke(match);
                    if (g != null) return g.toString();
                } catch (Exception ignored) {}
            }
        }
        String[] parts = r.split("\\s+");
        return parts.length > 0 ? parts[0] : "";
    }

    default String resolveFamily(Object raw, Object bugMap) {
        if (raw == null) return "";
        Object resolved = resolvePathogen(raw, bugMap);
        String r = resolved != null ? resolved.toString().trim() : raw.toString().trim();
        if (bugMap instanceof Map<?, ?> map) {
            Object match = map.get(r.toLowerCase(Locale.ROOT));
            if (match != null) {
                if (match instanceof Map<?, ?> m) {
                    Object f = m.get("family");
                    if (f != null) return f.toString();
                }
                try {
                    var method = match.getClass().getMethod("getFamily");
                    Object f = method.invoke(match);
                    if (f != null) return f.toString();
                } catch (Exception ignored) {}
            }
        }
        return "";
    }

    default String formatAgeGroup(Object ageGroupVal, Object ageVal) {
        String ag = parseAgeGroup(ageGroupVal);
        if (ag != null && !ag.isBlank()) return ag;
        Integer age = parseInteger(ageVal);
        if (age != null) return age + " Years";
        return null;
    }

    @SuppressWarnings("unchecked")
    default Map<String, Object> sanitizeRow(Map<String, Object> map) {
        if (map == null) return Collections.emptyMap();
        Map<String, Object> clean = new LinkedHashMap<>();
        map.forEach((k, v) -> clean.put(k != null ? k.toString() : null, sanitizeVal(v)));
        return clean;
    }

    @SuppressWarnings("unchecked")
    private Object sanitizeVal(Object val) {
        if (val == null) return null;
        if (val instanceof CharSequence) return val.toString();
        if (val instanceof Map<?, ?> m) {
            Map<String, Object> res = new LinkedHashMap<>();
            m.forEach((k, v) -> res.put(k != null ? k.toString() : null, sanitizeVal(v)));
            return res;
        }
        if (val instanceof List<?> l) {
            return l.stream().map(this::sanitizeVal).toList();
        }
        return val;
    }
}
