package com.aide.ingestion.service;

import com.aide.ingestion.dto.*;
import com.aide.ingestion.reader.ClinicalArchiveCatalog;

import java.util.*;

/** Validates source bindings and orders clinical joins without changing source rows. */
public final class ClinicalSourceLayout {
    private ClinicalSourceLayout() {}

    public static List<MappingJoinDto> ordered(MappingPlanDto plan) {
        if (plan == null || plan.getDrivingFile() == null)
            throw new IllegalArgumentException("A clinical driving CSV must be selected");
        List<MappingJoinDto> pending = new ArrayList<>(plan.getJoins());
        Set<String> declared = new HashSet<>(Set.of("cohort"));
        for (MappingJoinDto join : pending) {
            if (join == null
                    || join.getRelation() == null
                    || !join.getRelation().matches("[A-Za-z][A-Za-z0-9_]{0,31}")
                    || "selectedFields".equals(join.getRelation())
                    || !declared.add(join.getRelation()))
                throw new IllegalArgumentException(
                        "Clinical relationship names must be unique; cohort and selectedFields are"
                            + " reserved");
            if (join.getSourceFile() == null || join.getCardinality() == null)
                throw new IllegalArgumentException(
                        "Each join needs a CSV source and ONE/MANY cardinality");
            if (join.getParentRelation() == null || join.getParentRelation().isBlank())
                join.setParentRelation("cohort");
        }
        for (MappingJoinDto join : pending) {
            if (!declared.contains(join.getParentRelation()))
                throw new IllegalArgumentException(
                        "Unknown parent relation '"
                                + join.getParentRelation()
                                + "' for '"
                                + join.getRelation()
                                + "'. Choose a declared relation "
                                + declared
                                + "; the driving CSV is cohort.");
            if (join.getRelation().equals(join.getParentRelation()))
                throw new IllegalArgumentException(
                        "Relation '"
                                + join.getRelation()
                                + "' cannot be its own parent; the driving CSV is cohort.");
        }
        List<MappingJoinDto> result = new ArrayList<>();
        Set<String> available = new HashSet<>(Set.of("cohort"));
        while (!pending.isEmpty()) {
            MappingJoinDto next =
                    pending.stream()
                            .filter(join -> available.contains(join.getParentRelation()))
                            .findFirst()
                            .orElseThrow(
                                    () ->
                                            new IllegalArgumentException(
                                                    "Clinical joins contain a cycle: "
                                                            + pending.stream()
                                                                    .map(
                                                                            join ->
                                                                                    join
                                                                                                    .getRelation()
                                                                                            + " <- "
                                                                                            + join
                                                                                                    .getParentRelation())
                                                                    .toList()
                                                            + "; available parents="
                                                            + available));
            if (result.stream()
                    .anyMatch(
                            join ->
                                    join.getRelation().equals(next.getParentRelation())
                                            && join.getCardinality()
                                                    == MappingJoinDto.Cardinality.MANY))
                throw new IllegalArgumentException(
                        "Join through a ONE relationship; independent histories must remain"
                            + " separate collections");
            result.add(next);
            available.add(next.getRelation());
            pending.remove(next);
        }
        return result;
    }

    public static Map<String, String> sources(MappingPlanDto plan) {
        Map<String, String> result = new LinkedHashMap<>();
        result.put("cohort", plan.getDrivingFile());
        ordered(plan).forEach(join -> result.put(join.getRelation(), join.getSourceFile()));
        return result;
    }

    private static final List<String> REQUIRED_FIELDS =
            List.of("patientId", "cultureOrderId", "organism", "antibiotic", "susceptibility");
    static final List<String> EXPOSURE_FIELDS = List.of("exposureDrug", "exposureClass", "exposureDays");
    static final List<String> PRIOR_INFECTION_FIELDS = List.of("priorOrganism", "priorOrganismDays");

    public static void resolveReferences(MappingPlanDto plan) {
        Map<String, String> sources = new LinkedHashMap<>();
        sources.put("cohort", plan.getDrivingFile());
        for (var join : plan.getJoins()) sources.put(join.getRelation(), join.getSourceFile());
        for (var join : plan.getJoins())
            join.setParentRelation(resolveReference(join.getParentRelation(), sources));
        plan.getFieldSources().entrySet().removeIf(entry ->
                !REQUIRED_FIELDS.contains(entry.getKey())
                        && (entry.getValue() == null
                                || ("none".equalsIgnoreCase(entry.getValue().getRelation())
                                        && "none".equalsIgnoreCase(entry.getValue().getColumn()))));
        plan.getFieldSources().values().stream()
                .filter(Objects::nonNull)
                .forEach(
                        source ->
                                source.setRelation(
                                        resolveReference(source.getRelation(), sources)));
    }

    private static String resolveReference(String reference, Map<String, String> sources) {
        if (reference == null || sources.containsKey(reference)) return reference;
        var matches =
                sources.entrySet().stream()
                        .filter(entry -> entry.getValue() != null)
                        .filter(
                                entry ->
                                        reference.equals(entry.getValue())
                                                || reference.equals(
                                                        entry.getValue()
                                                                .replaceFirst("\\.[^.]+$", "")))
                        .map(Map.Entry::getKey)
                        .toList();
        return matches.size() == 1 ? matches.get(0) : reference;
    }

    public static void resolveCardinality(
            MappingPlanDto plan, List<ClinicalArchiveCatalog.Table> tables) {
        for (MappingJoinDto join : plan.getJoins()) {
            var table = ClinicalArchiveCatalog.table(tables, join.getSourceFile());
            ClinicalArchiveCatalog.validateColumns(table, join.getRelatedKeys());
            if (!table.complete() || table.rows().isEmpty()) continue;
            Set<List<String>> keys = new HashSet<>();
            boolean unique = true;
            for (var row : table.rows()) {
                var key = ClinicalArchiveCatalog.key(row, join.getRelatedKeys());
                if (key != null && !keys.add(key)) {
                    unique = false;
                    break;
                }
            }
            if (unique) join.setCardinality(MappingJoinDto.Cardinality.ONE);
        }
    }

    static void preserveHistoryCollections(MappingPlanDto plan) {
        var historyFields = new HashSet<>(EXPOSURE_FIELDS);
        historyFields.addAll(PRIOR_INFECTION_FIELDS);
        var culture = plan.getFieldSources().get("cultureOrderId");
        for (var join : plan.getJoins()) {
            if (plan.getJoins().stream()
                    .anyMatch(child -> join.getRelation().equals(child.getParentRelation()))) continue;
            var selected = plan.getFieldSources().entrySet().stream()
                    .filter(entry -> entry.getValue() != null && join.getRelation().equals(entry.getValue().getRelation()))
                    .map(Map.Entry::getKey).toList();
            if (selected.isEmpty() || !historyFields.containsAll(selected)) continue;
            if (join.getTemporal() != null) {
                if (culture == null || !join.getParentRelation().equals(culture.getRelation())
                        || !join.getDrivingKeys().contains(culture.getColumn())) continue;
                join.setTemporal(null);
            }
            join.setCardinality(MappingJoinDto.Cardinality.MANY);
        }
    }

    public static void validate(MappingPlanDto plan, List<ClinicalArchiveCatalog.Table> tables) {
        Map<String, String> sources = sources(plan);
        ClinicalArchiveCatalog.table(tables, plan.getDrivingFile());
        for (MappingJoinDto join : ordered(plan)) {
            var parent =
                    ClinicalArchiveCatalog.table(tables, sources.get(join.getParentRelation()));
            var related = ClinicalArchiveCatalog.table(tables, join.getSourceFile());
            ClinicalArchiveCatalog.validateColumns(parent, join.getDrivingKeys());
            ClinicalArchiveCatalog.validateColumns(related, join.getRelatedKeys());
            if (join.getDrivingKeys().size() != join.getRelatedKeys().size())
                throw new IllegalArgumentException(
                        "Join key counts differ for " + join.getRelation());
            if (join.getTemporal() != null) {
                if (join.getCardinality() != MappingJoinDto.Cardinality.ONE)
                    throw new IllegalArgumentException(
                            "Temporal relationships must select ONE row");
                var time = join.getTemporal();
                ClinicalArchiveCatalog.validateColumns(
                        parent,
                        List.of(
                                Objects.requireNonNull(
                                        time.getDrivingTimeField(), "Driving timestamp required")));
                ClinicalArchiveCatalog.validateColumns(
                        related,
                        List.of(
                                Objects.requireNonNull(
                                        time.getRelatedTimeField(), "Related timestamp required")));
                if (time.getWindowSeconds() == null
                        || time.getWindowSeconds() <= 0
                        || time.getDirection() == null
                        || time.getTiePolicy() == null)
                    throw new IllegalArgumentException(
                            "A temporal relationship requires a positive window, direction and tie"
                                + " policy");
            }
        }
        for (String required : REQUIRED_FIELDS) {
            if (plan.getFieldSources().get(required) == null)
                throw new IllegalArgumentException("Select a source field for " + required);
        }
        var identifierHints = new com.aide.ingestion.tools.RelationalJoinInferenceTool();
        var person = plan.getFieldSources().get("patientId");
        String personFile = sources.get(person.getRelation());
        var selectedHeaders =
                ClinicalArchiveCatalog.table(tables, personFile).columns().stream()
                        .map(ClinicalArchiveCatalog.Column::name)
                        .toList();
        boolean encounterSelected =
                identifierHints
                        .identifierHints(selectedHeaders)
                        .get("encounterIdentifiers")
                        .contains(person.getColumn());
        boolean personAvailable =
                tables.stream()
                        .anyMatch(
                                table ->
                                        !identifierHints
                                                .identifierHints(
                                                        table.columns().stream()
                                                                .map(
                                                                        ClinicalArchiveCatalog
                                                                                        .Column
                                                                                ::name)
                                                                .toList())
                                                .get("personIdentifiers")
                                                .isEmpty());
        if (encounterSelected && personAvailable)
            throw new IllegalArgumentException(
                    "patientId selects encounter column '"
                            + person.getColumn()
                            + "' while a separate person identifier is available. Use"
                            + " identifierRoleHints to preserve person identity across visits.");
        if (Objects.equals(
                plan.getFieldSources().get("patientId"),
                plan.getFieldSources().get("cultureOrderId")))
            throw new IllegalArgumentException(
                    "Patient and culture-order identifiers represent different entities");
        for (String required : REQUIRED_FIELDS) {
            var selected = plan.getFieldSources().get(required);
            var repeated =
                    plan.getJoins().stream()
                            .filter(
                                    join ->
                                            join.getRelation().equals(selected.getRelation())
                                                    && join.getCardinality()
                                                            == MappingJoinDto.Cardinality.MANY)
                            .findFirst();
            if (repeated.isPresent()) {
                String action =
                        required.equals("antibiotic") || required.equals("susceptibility")
                                ? " Select "
                                        + repeated.get().getSourceFile()
                                        + " as drivingFile so each bundle represents one antibiotic"
                                        + " test; join its parent order and person tables through"
                                        + " ONE relationships."
                                : " Review the parent route and join keys so this field resolves to"
                                      + " one source value.";
                throw new IllegalArgumentException(
                        "Required scalar field "
                                + required
                                + " comes from MANY relation "
                                + selected.getRelation()
                                + "."
                                + action);
            }
        }
        for (List<String> group :
                List.of(
                        EXPOSURE_FIELDS, PRIOR_INFECTION_FIELDS)) {
            long relations =
                    group.stream()
                            .map(plan.getFieldSources()::get)
                            .filter(Objects::nonNull)
                            .map(MappingPlanDto.FieldSource::getRelation)
                            .distinct()
                            .count();
            if (relations > 1)
                throw new IllegalArgumentException(
                        "History fields must describe the same related record: " + group);
        }
        plan.getFieldSources()
                .forEach(
                        (field, source) -> {
                            if (source == null || !sources.containsKey(source.getRelation()))
                                throw new IllegalArgumentException(
                                        "Unknown relationship for " + field);
                            ClinicalArchiveCatalog.validateColumns(
                                    ClinicalArchiveCatalog.table(
                                            tables, sources.get(source.getRelation())),
                                    List.of(source.getColumn()));
                        });
        ClinicalSourceBindingValidator.validate(plan);
        var age = plan.getFieldSources().get("age");
        if (age != null
                && ClinicalArchiveCatalog.table(tables, sources.get(age.getRelation()))
                        .rows()
                        .stream()
                        .map(row -> row.get(age.getColumn()))
                        .filter(Objects::nonNull)
                        .anyMatch(value -> value.matches("\\d{4}-\\d{2}-\\d{2}.*")))
            throw new IllegalArgumentException(
                    "age must select an age value, not a date. For date-of-birth sources select"
                        + " birthDate and ageReferenceDate (the current observation/order date);"
                        + " Java derives age in completed years.");
    }
}
