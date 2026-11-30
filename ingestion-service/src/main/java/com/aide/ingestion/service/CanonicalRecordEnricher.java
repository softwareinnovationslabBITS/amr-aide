package com.aide.ingestion.service;

import com.aide.ingestion.dto.TaxonomyDrugDto;
import com.aide.ingestion.dto.TaxonomyPathogenDto;

import lombok.extern.slf4j.Slf4j;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.*;

/** Applies domain rules that depend on related clinical tables or canonical taxonomies. */
@Component
@Slf4j
public class CanonicalRecordEnricher {
    public void enrich(
            String domain,
            Map<String, Object> input,
            List<Map<String, Object>> records,
            Map<String, Object> referenceMaps) {
        if (records == null) return;
        log.debug("Enriching canonical records: domain={}, recordCount={}", domain, records.size());
        records.forEach(CanonicalRecordEnricher::normalizeUnknownValues);
        if ("SURVEILLANCE".equalsIgnoreCase(domain)) {
            Map<String, ?> drugs = asMap(first(referenceMaps, "drugs"));
            Map<String, ?> pathogens = asMap(first(referenceMaps, "pathogens"));
            for (Map<String, Object> record : records) {
                Object age = first(record, "ageGroup", "age", "ageCategory");
                normalizeSurveillanceResults(record);
                enrichSurveillanceTaxonomy(record, drugs, pathogens);
                if (age != null) {
                    String group = CanonicalAgeGroups.surveillance(age);
                    if (group == null) record.remove("ageGroup");
                    else record.put("ageGroup", group);
                }
            }
        }
        if (!"CLINICAL".equalsIgnoreCase(domain)) return;

        Object demographics = first(input, "demographics");
        Object sourceAge = first(demographics, "age", "patientAge");
        List<?> exposures = asList(first(input, "prior_abx", "priorAntibiotics", "exposures"));
        List<?> priorInfections =
                asList(first(input, "prior_infection", "priorInfections", "priorOrganisms"));
        Map<String, ?> drugs = asMap(first(referenceMaps, "drugs"));
        Map<String, ?> pathogens = asMap(first(referenceMaps, "pathogens"));
        Map<String, ?> encounter = sourceEncounter(input);
        OffsetDateTime encounterTime = eventTime(encounter);
        OffsetDateTime readingTime = resultTime(encounter);
        Boolean preliminary = preliminaryFlag(encounter);

        List<String> wardTypes = List.of("IP", "OP", "ER", "ICU");
        Object wardObj = first(input, "ward");
        String categoricalWard =
                wardObj instanceof Map<?, ?> context
                        ? ClinicalWardCategories.unambiguous(context)
                        : null;
        List<String> activeWards = wardObj instanceof Map<?, ?> wardMap
                ? ClinicalWardCategories.activeFlags(wardMap)
                : List.of();

        String demoGender = null;
        if (demographics instanceof Map<?, ?> demoMap) {
            Object rawG = demoMap.get("gender");
            if (rawG != null) {
                demoGender =
                        switch (rawG.toString().trim().toLowerCase(Locale.ROOT)) {
                            case "m", "male" -> "MALE";
                            case "f", "female" -> "FEMALE";
                            case "other", "o" -> "OTHER";
                            default -> "UNKNOWN";
                        };
            }
        }

        for (Map<String, Object> record : records) {
            if (activeWards.isEmpty() && categoricalWard != null)
                record.put("ward", categoricalWard);
            Object assignedWard = record.get("ward");
            boolean missingWard = assignedWard == null || assignedWard.toString().isBlank();
            boolean invalidWard =
                    !missingWard
                            && !wardTypes.contains(
                                    assignedWard.toString().trim().toUpperCase(Locale.ROOT));
            if (!activeWards.isEmpty()
                    && (missingWard || (activeWards.size() == 1 && invalidWard))) {
                record.put("ward", activeWards.get(0));
            }
            if (demoGender != null
                    && (record.get("gender") == null || isUnknown(record.get("gender")))) {
                record.put("gender", demoGender);
            }
            Object ageGroup = first(record, "ageGroup");
            Object age = first(record, "age");
            if (ageGroup == null || isUnknown(ageGroup)) ageGroup = sourceAge;
            Integer numericAge = integer(age);
            String normalizedAge = CanonicalAgeGroups.clinical(ageGroup, numericAge);
            if (normalizedAge != null) record.put("ageGroup", normalizedAge);
            if (encounterTime != null) record.put("ageObservedAt", encounterTime.toString());
            if (readingTime != null) record.put("resultObservedAt", readingTime.toString());
            if (preliminary != null) record.put("resultIsPreliminary", preliminary);
            else record.remove("resultIsPreliminary");
            enrichPathogen(record, pathogens);

            if (first(input, "prior_infection", "priorInfections", "priorOrganisms") != null)
                enrichPriorInfections(record, priorInfections, pathogens);

            String antibiotic = text(first(record, "antibiotic", "drug", "medication"));
            DrugMetadata currentDrug = drugMetadata(antibiotic, drugs);
            if (currentDrug.canonicalName() != null)
                record.put("antibiotic", currentDrug.canonicalName());
            if (!missingTaxonomyValue(currentDrug.drugClass())) {
                record.put("antibioticClass", currentDrug.drugClass());
            }
            if (currentDrug.awareCategory() != null) {
                record.put("awareClassification", currentDrug.awareCategory());
            }
            String currentClass = text(first(record, "antibioticClass"));
            if (missingTaxonomyValue(currentClass)) currentClass = currentDrug.drugClass();
            if (missingTaxonomyValue(currentClass)) continue;

            for (Object exposure : exposures) {
                String medication =
                        text(
                                first(
                                        exposure,
                                        "medication_name",
                                        "medication",
                                        "drug",
                                        "antibiotic"));
                String exposureClass =
                        text(
                                first(
                                        exposure,
                                        "antibiotic_class",
                                        "drug_class",
                                        "antibioticClass",
                                        "drugClass"));
                String canonicalExposureClass = drugMetadata(medication, drugs).drugClass();
                if (!missingTaxonomyValue(canonicalExposureClass))
                    exposureClass = canonicalExposureClass;
                Integer days =
                        wholeDays(
                                first(
                                        exposure,
                                        "time_to_culturetime",
                                        "last_dose_to_culture",
                                        "days",
                                        "daysBeforeCulture"));
                if (missingTaxonomyValue(exposureClass) || days == null || days < 0) continue;

                boolean sameClass =
                        normalizeClass(currentClass).equals(normalizeClass(exposureClass));
                String daysKey = sameClass ? "minDaysSameClass" : "minDaysDiffClass";
                String flagKey = sameClass ? "hadSameClassExposure" : "hadDiffClassExposure";
                Integer existing = integer(record.get(daysKey));
                if (existing == null || days < existing) record.put(daysKey, days);
                record.put(flagKey, Boolean.TRUE);
            }
        }
    }

    private static void normalizeUnknownValues(Map<String, Object> record) {
        for (Map.Entry<String, Object> entry : new ArrayList<>(record.entrySet())) {
            record.put(entry.getKey(), normalizeUnknownValue(entry.getValue()));
        }
    }

    private static Object normalizeUnknownValue(Object value) {
        if (value instanceof String text)
            return "unknown".equalsIgnoreCase(text.trim()) ? "Unknown" : text;
        if (value instanceof Map<?, ?> map) {
            Map<Object, Object> normalized = new LinkedHashMap<>();
            map.forEach((key, nested) -> normalized.put(key, normalizeUnknownValue(nested)));
            return normalized;
        }
        if (value instanceof List<?> list) {
            List<Object> normalized = new ArrayList<>(list.size());
            list.forEach(nested -> normalized.add(normalizeUnknownValue(nested)));
            return normalized;
        }
        return value;
    }

    private static void enrichSurveillanceTaxonomy(
            Map<String, Object> record, Map<String, ?> drugs, Map<String, ?> pathogens) {
        enrichPathogen(record, pathogens);
        Object value = record.get("results");
        if (!(value instanceof List<?> results)) return;
        for (Object item : results) {
            if (!(item instanceof Map<?, ?> raw)) continue;
            @SuppressWarnings("unchecked")
            Map<String, Object> result = (Map<String, Object>) raw;
            DrugMetadata metadata =
                    drugMetadata(text(first(result, "antibiotic", "drug", "drugName")), drugs);
            if (metadata.canonicalName() != null)
                result.put("antibiotic", metadata.canonicalName());
            if (!missingTaxonomyValue(metadata.drugClass()))
                result.put("antibioticClass", metadata.drugClass());
            if (metadata.awareCategory() != null)
                result.put("awareClassification", metadata.awareCategory());
        }
    }

    private static void enrichPathogen(Map<String, Object> record, Map<String, ?> pathogens) {
        String species = text(first(record, "species", "organism", "pathogen"));
        if (species == null) return;
        Object match = taxonomyMatch(species, pathogens, TaxonomyPathogenDto.class);
        String canonical = null, genus = null, family = null;
        if (match instanceof TaxonomyPathogenDto dto) {
            canonical = clean(dto.getCanonicalSpecies());
            genus = clean(dto.getGenus());
            family = clean(dto.getFamily());
        } else if (match instanceof Map<?, ?> map) {
            canonical = text(first(map, "canonicalSpecies"));
            genus = text(first(map, "genus"));
            family = text(first(map, "family"));
        }
        if (canonical != null) {
            record.put("species", canonical);
            if (record.containsKey("organism")) record.put("organism", canonical);
        }
        String genusValue = genus;
        if (genusValue == null) {
            String genusSource = canonical == null ? species : canonical;
            genusValue = genusSource.split("[\\s,]+", 2)[0];
        }
        String suppliedGenus = text(first(record, "genus"));
        if (genus == null && !missingTaxonomyValue(suppliedGenus)) genusValue = suppliedGenus;
        if (genusValue != null) {
            String normalizedGenus = genusValue.trim().replaceAll("[^A-Za-z0-9]+$", "");
            if (!normalizedGenus.isBlank()) record.put("genus", normalizedGenus);
        }
        if (missingTaxonomyValue(first(record, "family")) && family != null)
            record.put("family", family);
    }

    private static void enrichPriorInfections(
            Map<String, Object> record, List<?> priorInfections, Map<String, ?> pathogens) {
        record.put("hadPriorSameOrganism", Boolean.FALSE);
        record.put("hadPriorDiffOrganism", Boolean.FALSE);
        record.remove("minDaysPriorSameOrganism");
        record.remove("minDaysPriorDiffOrganism");
        String genus =
                pathogenGenus(text(first(record, "organism", "species", "pathogen")), pathogens);
        if (genus == null) return;
        for (Object infection : priorInfections) {
            String prior =
                    text(
                            first(
                                    infection,
                                    "organism",
                                    "species",
                                    "pathogen",
                                    "organism_name",
                                    "infecting_organism",
                                    "prior_org",
                                    "prior_organism"));
            Integer days =
                    wholeDays(
                            first(
                                    infection,
                                    "prior_org_days_to_culture",
                                    "prior_infecting_organism_days_to_culture",
                                    "prior_infecting_organism_days_to_culutre",
                                    "days_before_culture",
                                    "days_to_culture",
                                    "days_before_order",
                                    "time_to_culturetime",
                                    "days",
                                    "day_difference"));
            if (missingTaxonomyValue(prior) || days == null || days < 0) continue;
            String priorGenus = pathogenGenus(prior, pathogens);
            if (priorGenus == null) continue;
            boolean same = normalizeTaxonomyName(genus).equals(normalizeTaxonomyName(priorGenus));
            String daysKey = same ? "minDaysPriorSameOrganism" : "minDaysPriorDiffOrganism";
            String flagKey = same ? "hadPriorSameOrganism" : "hadPriorDiffOrganism";
            Integer existing = integer(record.get(daysKey));
            if (existing == null || days < existing) record.put(daysKey, days);
            record.put(flagKey, Boolean.TRUE);
        }
    }

    private static String pathogenGenus(String name, Map<String, ?> pathogens) {
        if (missingTaxonomyValue(name)) return null;
        Object match = taxonomyMatch(name, pathogens, TaxonomyPathogenDto.class);
        String matched =
                match instanceof TaxonomyPathogenDto dto
                        ? clean(dto.getGenus())
                        : match instanceof Map<?, ?> map ? text(first(map, "genus")) : null;
        if (!missingTaxonomyValue(matched)) return matched;
        String firstWord = normalizeTaxonomyName(name.trim().split("\\s+", 2)[0]);
        for (Object value : pathogens.values()) {
            String genus =
                    value instanceof TaxonomyPathogenDto dto
                            ? clean(dto.getGenus())
                            : value instanceof Map<?, ?> map ? text(first(map, "genus")) : null;
            if (!missingTaxonomyValue(genus) && firstWord.equals(normalizeTaxonomyName(genus)))
                return genus;
        }
        return null;
    }

    private static boolean isUnknown(Object value) {
        return value != null
                && Set.of("unknown", "n/a", "na", "none", "not available")
                        .contains(value.toString().trim().toLowerCase(Locale.ROOT));
    }

    private static boolean missingTaxonomyValue(Object value) {
        return value == null || value.toString().isBlank() || isUnknown(value);
    }

    private static void normalizeSurveillanceResults(Map<String, Object> record) {
        Object sourceResults = record.get("results");
        if (!(sourceResults instanceof List<?> results) || results.isEmpty()) return;
        Map<String, Map<String, Object>> unique = new LinkedHashMap<>();
        for (Object item : results) {
            if (!(item instanceof Map<?, ?> raw)) continue;
            Map<String, Object> result = new LinkedHashMap<>();
            raw.forEach(
                    (key, value) -> {
                        if (key != null) result.put(key.toString(), value);
                    });
            String antibiotic = text(first(result, "antibiotic", "drug", "drugName"));
            if (antibiotic == null) continue;
            String interpretation =
                    AstValue.normalize(first(result, "interpretation", "susceptibility", "sir"));
            if (interpretation == null) continue;
            result.put("interpretation", interpretation);
            String key = normalizeClass(antibiotic);
            Map<String, Object> existing = unique.putIfAbsent(key, result);
            if (existing != null && !sameSusceptibility(existing, result)) {
                throw new IllegalArgumentException(
                        "Mapping produced conflicting susceptibility results for antibiotic "
                                + antibiotic);
            }
        }
        record.put("results", new ArrayList<>(unique.values()));
    }

    private static boolean sameSusceptibility(
            Map<String, Object> first, Map<String, Object> second) {
        return normalizedValue(first(first, "interpretation", "susceptibility", "sir"))
                .equals(normalizedValue(first(second, "interpretation", "susceptibility", "sir")));
    }

    private static String normalizedValue(Object value) {
        return value == null ? "" : value.toString().trim().toUpperCase(Locale.ROOT);
    }

    static String canonicalDrugName(String name, Map<String, ?> drugs) {
        String canonical = drugMetadata(name, drugs).canonicalName();
        return canonical == null ? name : canonical;
    }

    private static DrugMetadata drugMetadata(String name, Map<String, ?> drugs) {
        if (name == null || drugs == null) return new DrugMetadata(null, null, null);
        Object match = taxonomyMatch(name, drugs, TaxonomyDrugDto.class);
        if (match instanceof TaxonomyDrugDto dto)
            return new DrugMetadata(
                    clean(dto.getDrugClass()),
                    clean(dto.getAwareCategory()),
                    clean(dto.getCanonicalName()));
        if (match instanceof Map<?, ?> map) {
            return new DrugMetadata(
                    text(first(map, "drugClass", "class")),
                    text(first(map, "awareCategory", "awareClassification")),
                    text(first(map, "canonicalName")));
        }
        return new DrugMetadata(null, null, null);
    }

    private static Object taxonomyMatch(String raw, Map<String, ?> mappings, Class<?> type) {
        if (raw == null || mappings == null) return null;
        Object direct = mappings.get(raw.trim().toLowerCase(Locale.ROOT));
        if (direct != null) return direct;
        String key = normalizeTaxonomyName(raw);
        return mappings.values().stream()
                .filter(
                        value -> {
                            if (type == TaxonomyDrugDto.class
                                    && value instanceof TaxonomyDrugDto dto)
                                return key.equals(normalizeTaxonomyName(dto.getCanonicalName()))
                                        || key.equals(normalizeTaxonomyName(dto.getAliasName()));
                            if (type == TaxonomyPathogenDto.class
                                    && value instanceof TaxonomyPathogenDto dto)
                                return key.equals(normalizeTaxonomyName(dto.getCanonicalSpecies()))
                                        || key.equals(normalizeTaxonomyName(dto.getAliasSpecies()));
                            if (value instanceof Map<?, ?> map) {
                                String canonical =
                                        text(
                                                first(
                                                        map,
                                                        type == TaxonomyDrugDto.class
                                                                ? "canonicalName"
                                                                : "canonicalSpecies"));
                                String alias =
                                        text(
                                                first(
                                                        map,
                                                        type == TaxonomyDrugDto.class
                                                                ? "aliasName"
                                                                : "aliasSpecies"));
                                return key.equals(normalizeTaxonomyName(canonical))
                                        || key.equals(normalizeTaxonomyName(alias));
                            }
                            return false;
                        })
                .findFirst()
                .orElse(null);
    }

    private static String normalizeTaxonomyName(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    private static String normalizeClass(String value) {
        return value.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    private static Object first(Object source, String... keys) {
        if (!(source instanceof Map<?, ?> map)) return null;
        for (String wanted : keys) {
            String normalized = wanted.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                if (entry.getKey() != null
                        && entry.getKey()
                                .toString()
                                .toLowerCase(Locale.ROOT)
                                .replaceAll("[^a-z0-9]", "")
                                .equals(normalized)) {
                    Object value = entry.getValue();
                    if (value != null && !value.toString().isBlank()) return value;
                }
            }
        }
        return null;
    }

    private static List<?> asList(Object value) {
        return value instanceof List<?> list ? list : List.of();
    }

    private static Map<String, ?> asMap(Object value) {
        if (!(value instanceof Map<?, ?> map)) return Map.of();
        Map<String, Object> result = new HashMap<>();
        map.forEach(
                (key, item) -> {
                    if (key != null) result.put(key.toString(), item);
                });
        return result;
    }

    private static String text(Object value) {
        if (value == null) return null;
        if (value instanceof Map<?, ?> m) {
            Object name =
                    first(
                            m,
                            "canonicalName",
                            "canonicalSpecies",
                            "name",
                            "aliasName",
                            "aliasSpecies");
            if (name != null && !name.toString().isBlank()) return name.toString().trim();
        }
        if (value instanceof com.aide.ingestion.dto.TaxonomyDrugDto dto) {
            return dto.getCanonicalName();
        }
        if (value instanceof com.aide.ingestion.dto.TaxonomyPathogenDto dto) {
            return dto.getCanonicalSpecies();
        }
        return value.toString().isBlank() ? null : value.toString().trim();
    }

    private static String clean(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static Integer integer(Object value) {
        if (value == null) return null;
        try {
            return new BigDecimal(value.toString().trim()).intValueExact();
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private static Integer wholeDays(Object value) {
        if (value == null) return null;
        try {
            BigDecimal days = new BigDecimal(value.toString().trim());
            if (days.signum() < 0) return null;
            return days.setScale(0, RoundingMode.CEILING).intValueExact();
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private static Map<String, ?> sourceEncounter(Map<String, Object> input) {
        for (String section : List.of("cohort", "culture", "encounter")) {
            Object value = first(input, section);
            if (value instanceof Map<?, ?> map) return asMap(map);
        }
        return input == null ? Map.of() : input;
    }

    static Boolean preliminaryFlag(Map<String, ?> row) {
        boolean explicitFlagHeader = false;
        for (Map.Entry<String, ?> entry : row.entrySet()) {
            if (entry.getKey() == null) continue;
            String header = entry.getKey().toLowerCase(Locale.ROOT).replaceAll("[^a-z]", "");
            boolean isFlag =
                    header.contains("prelim")
                            && (header.contains("flag") || header.endsWith("ast") || header.startsWith("isprelim"));
            if (!isFlag) continue;
            explicitFlagHeader |= header.equals("prelimast") && text(entry.getValue()) == null;
            Boolean status = parsePreliminaryStatus(entry.getValue());
            if (status != null) return status;
        }
        return explicitFlagHeader ? Boolean.FALSE : null;
    }

    static Boolean parsePreliminaryStatus(Object raw) {
        String value = text(raw);
        if (value == null) return null;
        return switch (value.toLowerCase(Locale.ROOT)) {
            case "true", "yes", "y", "1", "x", "preliminary" -> true;
            case "false", "no", "n", "0", "final" -> false;
            default -> null;
        };
    }

    private static OffsetDateTime eventTime(Map<String, ?> row) {
        return findTime(row, false);
    }

    private static OffsetDateTime resultTime(Map<String, ?> row) {
        return findTime(row, true);
    }

    private static OffsetDateTime findTime(Map<String, ?> row, boolean result) {
        Set<OffsetDateTime> matches = new LinkedHashSet<>();
        for (Map.Entry<String, ?> entry : row.entrySet()) {
            if (entry.getKey() == null) continue;
            String key = entry.getKey().toLowerCase(Locale.ROOT).replaceAll("[^a-z]", "");
            boolean semantic =
                    result
                            ? key.contains("result") || key.contains("ast")
                            : key.contains("order")
                                    || key.contains("culture")
                                    || key.contains("encounter");
            if (semantic
                    && (key.contains("time")
                            || key.contains("date")
                            || key.contains("timestamp"))) {
                OffsetDateTime parsed = parseDateTime(entry.getValue());
                if (parsed != null) matches.add(parsed);
            }
        }
        return matches.size() == 1 ? matches.iterator().next() : null;
    }

    private static OffsetDateTime parseDateTime(Object value) {
        String text = text(value);
        if (text == null) return null;
        text = text.replaceFirst("^(\\d{4}-\\d{2}-\\d{2})\\s+(?=\\d{2}:)", "$1T");
        try {
            return OffsetDateTime.parse(text);
        } catch (RuntimeException ignored) {
        }
        try {
            return Instant.parse(text).atOffset(ZoneOffset.UTC);
        } catch (RuntimeException ignored) {
        }
        try {
            return LocalDateTime.parse(text, DateTimeFormatter.ISO_LOCAL_DATE_TIME)
                    .atOffset(ZoneOffset.UTC);
        } catch (RuntimeException ignored) {
        }
        try {
            return LocalDate.parse(text).atStartOfDay().atOffset(ZoneOffset.UTC);
        } catch (RuntimeException ignored) {
        }
        return null;
    }

    private static final class AstValue {
        private static String normalize(Object value) {
            if (value == null) return null;
            return switch (value.toString()
                    .trim()
                    .toUpperCase(Locale.ROOT)
                    .replace('-', ' ')
                    .replaceAll("\\s+", " ")) {
                case "R", "RESISTANT" -> "RESISTANT";
                case "I", "INTERMEDIATE" -> "INTERMEDIATE";
                case "S",
                        "SUSCEPTIBLE",
                        "SENSITIVE",
                        "SDD",
                        "SUSCEPTIBLE DOSE DEPENDENT" -> "SUSCEPTIBLE";
                default -> null;
            };
        }
    }

    private record DrugMetadata(String drugClass, String awareCategory, String canonicalName) {}
}
