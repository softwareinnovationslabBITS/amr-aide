package com.aide.ingestion.service;

import com.aide.ingestion.dto.MappingPlanDto;
import com.aide.ingestion.reader.ClinicalArchiveCatalog;

import java.util.List;
import java.util.Objects;
import java.util.Map;
import java.util.Locale;

/** Checks source-role conflicts before a clinical plan reaches code generation. */
final class ClinicalSourceBindingValidator {
    private ClinicalSourceBindingValidator() {}

    static void preserveExistingColumns(
            MappingPlanDto plan, MappingPlanDto previous, List<ClinicalArchiveCatalog.Table> tables) {
        if (previous == null) return;
        var sources = ClinicalSourceLayout.sources(plan);
        var previousSources = ClinicalSourceLayout.sources(previous);
        plan.getFieldSources().replaceAll((field, candidate) -> {
            var existing = previous.getFieldSources().get(field);
            if (existing == null || candidate == null || candidate.getColumn() == null
                    || existing.getColumn() == null
                    || !Objects.equals(existing.getRelation(), candidate.getRelation())
                    || !candidate.getColumn().startsWith(existing.getColumn() + " ")) return candidate;
            String file = sources.get(candidate.getRelation());
            if (file == null || !file.equals(previousSources.get(existing.getRelation()))) return candidate;
            var columns = ClinicalArchiveCatalog.table(tables, file).columns();
            boolean knownOriginal = columns.stream().anyMatch(c -> c.name().equals(existing.getColumn()));
            boolean knownCandidate = columns.stream().anyMatch(c -> c.name().equals(candidate.getColumn()));
            return knownOriginal && !knownCandidate ? existing : candidate;
        });
    }

    static void completeExposureBindings(
            MappingPlanDto plan, List<ClinicalArchiveCatalog.Table> tables) {
        var exposure = plan.getJoins().stream()
                .filter(join -> "prior_abx".equals(join.getRelation()))
                .findFirst();
        if (exposure.isEmpty()) return;
        var join = exposure.get();
        var table = ClinicalArchiveCatalog.table(tables, join.getSourceFile());
        bindUniqueColumn(plan, table, join.getRelation(), "exposureDrug",
                "(medication|drug|antibiotic) (name|label)");
        bindUniqueColumn(plan, table, join.getRelation(), "exposureClass",
                "(medication|drug|antibiotic) class");
        bindUniqueColumn(plan, table, join.getRelation(), "exposureDays",
                "(elapsed days|days (before|to) (culture|observation|test)"
                        + "|(time|last dose) to culture( time|time)?)");
    }

    private static void bindUniqueColumn(
            MappingPlanDto plan, ClinicalArchiveCatalog.Table table, String relation,
            String field, String role) {
        if (plan.getFieldSources().containsKey(field)) return;
        var candidates = table.columns().stream()
                .filter(column -> column.present() > 0)
                .filter(column -> !"exposureDays".equals(field)
                        || "numeric-looking text".equals(column.type()))
                .map(ClinicalArchiveCatalog.Column::name)
                .filter(name -> name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ")
                        .strip().matches(role))
                .limit(2)
                .toList();
        if (candidates.size() == 1)
            plan.getFieldSources().put(field, new MappingPlanDto.FieldSource(relation, candidates.get(0)));
    }

    static void validateIdentifiers(MappingPlanDto plan, List<Map<String, Object>> bundles) {
        for (String field : List.of("patientId", "cultureOrderId")) {
            var source = plan.getFieldSources().get(field);
            if (source == null || "cohort".equals(source.getRelation())) continue;
            for (var join : plan.getJoins()) {
                if (!join.getRelation().equals(source.getRelation())) continue;
                int index = join.getRelatedKeys().indexOf(source.getColumn());
                if (index >= 0 && bundles.stream().anyMatch(bundle -> {
                    Object parent = bundle.get(join.getParentRelation());
                    Object available = parent instanceof Map<?, ?> row ? row.get(join.getDrivingKeys().get(index)) : null;
                    Object selected = ClinicalSourceBindings.value(bundle, plan, field);
                    return available != null && !available.toString().isBlank()
                            && (selected == null || selected.toString().isBlank());
                })) {
                    throw new IllegalArgumentException(
                            field + " selects a joined lookup key, but the same identifier is already"
                            + " available from " + join.getParentRelation() + "."
                            + join.getDrivingKeys().get(index)
                            + ". Select that parent field so an unmatched context row cannot discard"
                            + " a valid observation.");
                }
            }
        }
    }

    static void omitCurrentObservationHistory(MappingPlanDto plan) {
        var fields = plan.getFieldSources();
        var antibiotic = fields.get("antibiotic");
        if (antibiotic != null && (antibiotic.equals(fields.get("exposureDrug"))
                || antibiotic.equals(fields.get("exposureClass")))) {
            ClinicalSourceLayout.EXPOSURE_FIELDS.forEach(fields::remove);
        }
        var organism = fields.get("organism");
        if (organism != null && organism.equals(fields.get("priorOrganism"))) {
            ClinicalSourceLayout.PRIOR_INFECTION_FIELDS.forEach(fields::remove);
        }
    }

    static void validate(MappingPlanDto plan) {
        var fields = plan.getFieldSources();
        var birthDate = fields.get("birthDate");
        if (birthDate != null && birthDate.equals(fields.get("age"))) {
            throw new IllegalArgumentException("Use the numeric age directly and omit birthDate.");
        }
        var status = fields.get("resultIsPreliminary");
        if (status != null && status.getColumn().toLowerCase(java.util.Locale.ROOT).contains("positiv")) {
            throw new IllegalArgumentException(
                    "Culture positivity does not indicate preliminary AST status. Remove this binding unless the source reports result status.");
        }
        rejectCurrentObservation(plan, "exposureDrug", "antibiotic");
        rejectCurrentObservation(plan, "exposureClass", "antibiotic");
        rejectCurrentObservation(plan, "priorOrganism", "organism");
        requireHistoryBindings(plan, "prior_abx", "exposureDays", List.of("exposureDrug", "exposureClass"));
        requireHistoryBindings(plan, "prior_infection", "priorOrganismDays", List.of("priorOrganism"));
    }

    private static void requireHistoryBindings(
            MappingPlanDto plan, String relation, String daysField, List<String> eventFields) {
        if (plan.getJoins().stream().noneMatch(join -> relation.equals(join.getRelation()))) return;
        var fields = plan.getFieldSources();
        var days = fields.get(daysField);
        boolean hasEvent = eventFields.stream().map(fields::get).filter(Objects::nonNull)
                .anyMatch(field -> relation.equals(field.getRelation()));
        if (days == null || !relation.equals(days.getRelation()) || !hasEvent)
            throw new IllegalArgumentException(
                    "History relation " + relation + " requires " + daysField + " and a binding for "
                            + eventFields + " from that relation. Select the source columns or remove"
                            + " the relationship if it supplies no usable history.");
    }

    private static void rejectCurrentObservation(MappingPlanDto plan, String history, String current) {
        var source = plan.getFieldSources().get(history);
        if (source != null && Objects.equals(source, plan.getFieldSources().get(current))) {
            throw new IllegalArgumentException(
                    history + " reuses the current observation's " + current
                    + " field. Select an actual prior-event source and its elapsed-day field, or omit"
                    + " the history bindings when no historical evidence exists. Current AST/MIC"
                    + " measurements are not historical events or durations.");
        }
    }
}
