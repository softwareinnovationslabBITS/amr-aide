package com.aide.ingestion.service;

import com.aide.ingestion.dto.MappingJoinDto;
import com.aide.ingestion.dto.MappingPlanDto;
import com.aide.ingestion.reader.ClinicalArchiveCatalog;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ClinicalSourceBindingValidatorTest {
    @Test
    void usesExplicitCareSettingWhenJoinedWardHasNoScalarBinding() {
        var result = new LinkedHashMap<String, Object>(Map.of("ward", "Medical unit"));
        ClinicalSourceBindings.applyContext(
                Map.of("ward", Map.of("setting", "ICU", "department", "Medical unit")),
                result, plan());

        assertEquals("ICU", result.get("ward"));
    }

    @Test
    void keepsAllHistoryAlreadyLinkedToTheCurrentCulture() {
        var join = MappingJoinDto.builder().relation("history")
                .drivingKeys(List.of("subject_ref", "specimen_ref"))
                .cardinality(MappingJoinDto.Cardinality.MANY)
                .temporal(MappingJoinDto.Temporal.builder().windowSeconds(86400L).build())
                .build();
        var layout = plan();
        layout.setJoins(List.of(join));
        layout.getFieldSources().put(
                "exposureDays", new MappingPlanDto.FieldSource("history", "elapsed_days"));
        layout.getFieldSources().put(
                "exposureDrug", new MappingPlanDto.FieldSource("history", "medication"));

        ClinicalSourceLayout.preserveHistoryCollections(layout);

        assertNull(join.getTemporal());
        assertEquals(MappingJoinDto.Cardinality.MANY, join.getCardinality());
    }

    @Test
    void preservesReviewedSourceColumnWhenRefinementAppendsAnUnknownSuffix() {
        var original = new MappingPlanDto.FieldSource("cohort", "elapsed_days");
        var before = MappingPlanDto.builder().drivingFile("observations.csv")
                .fieldSources(new LinkedHashMap<>(Map.of("priorOrganismDays", original))).build();
        var after = MappingPlanDto.builder().drivingFile("observations.csv")
                .fieldSources(new LinkedHashMap<>(Map.of(
                        "priorOrganismDays", new MappingPlanDto.FieldSource("cohort", "elapsed_days extra"))))
                .build();
        var columns = List.of(new ClinicalArchiveCatalog.Column("elapsed_days", "numeric-looking text", 1, 1));
        var table = new ClinicalArchiveCatalog.Table("observations.csv", 1, true, columns, List.of());

        ClinicalSourceBindingValidator.preserveExistingColumns(after, before, List.of(table));

        assertEquals(original, after.getFieldSources().get("priorOrganismDays"));
    }

    @Test
    void completesUnambiguousFieldsFromSelectedExposureTable() {
        var plan = MappingPlanDto.builder()
                .joins(List.of(MappingJoinDto.builder()
                        .relation("prior_abx").sourceFile("medications.csv").build()))
                .build();
        var columns = List.of(
                new ClinicalArchiveCatalog.Column("Drug Label", "text", 2, 2),
                new ClinicalArchiveCatalog.Column("Drug Class", "text", 2, 1),
                new ClinicalArchiveCatalog.Column("Elapsed Days", "numeric-looking text", 2, 2));
        var table = new ClinicalArchiveCatalog.Table("medications.csv", 2, true, columns, List.of());

        ClinicalSourceBindingValidator.completeExposureBindings(plan, List.of(table));

        assertEquals(new MappingPlanDto.FieldSource("prior_abx", "Drug Label"),
                plan.getFieldSources().get("exposureDrug"));
        assertEquals(new MappingPlanDto.FieldSource("prior_abx", "Drug Class"),
                plan.getFieldSources().get("exposureClass"));
        assertEquals(new MappingPlanDto.FieldSource("prior_abx", "Elapsed Days"),
                plan.getFieldSources().get("exposureDays"));
        assertDoesNotThrow(() -> ClinicalSourceBindingValidator.validate(plan));
    }

    private MappingPlanDto plan() {
        var fields = new LinkedHashMap<String, MappingPlanDto.FieldSource>();
        fields.put("patientId", new MappingPlanDto.FieldSource("cohort", "subject_ref"));
        fields.put("cultureOrderId", new MappingPlanDto.FieldSource("cohort", "specimen_ref"));
        fields.put("antibiotic", new MappingPlanDto.FieldSource("cohort", "tested_agent"));
        fields.put("organism", new MappingPlanDto.FieldSource("order", "organism_label"));
        return MappingPlanDto.builder().fieldSources(fields).joins(List.of(
                MappingJoinDto.builder().relation("person").parentRelation("cohort")
                        .drivingKeys(List.of("subject_ref")).relatedKeys(List.of("subject_key"))
                        .cardinality(MappingJoinDto.Cardinality.ONE).build())).build();
    }

    @Test
    void rejectsIdentifierLookupWhenEquivalentParentKeyAlreadyExists() {
        var plan = plan();
        plan.getFieldSources().put("patientId", new MappingPlanDto.FieldSource("person", "subject_key"));
        var error = assertThrows(IllegalArgumentException.class, () -> ClinicalSourceBindingValidator.validateIdentifiers(plan, List.of(Map.of("cohort", Map.of("subject_ref", "present")))));
        assertTrue(error.getMessage().contains("cohort.subject_ref"));
    }

    @Test
    void permitsCompleteLookupCoverage() {
        var plan = plan();
        plan.getFieldSources().put("patientId", new MappingPlanDto.FieldSource("person", "subject_key"));
        assertDoesNotThrow(() -> ClinicalSourceBindingValidator.validateIdentifiers(plan,
                List.of(Map.of("cohort", Map.of("subject_ref", "present"),
                        "person", Map.of("subject_key", "present")))));
    }

    @Test
    void allowsParentIdentifiersAndDistinctHistoryBindings() {
        var plan = plan();
        plan.getFieldSources().put("exposureDrug", new MappingPlanDto.FieldSource("history", "agent"));
        plan.getFieldSources().put("exposureDays", new MappingPlanDto.FieldSource("history", "elapsed_days"));
        plan.getFieldSources().put("priorOrganism", new MappingPlanDto.FieldSource("cohort", "previous_organism"));
        assertDoesNotThrow(() -> ClinicalSourceBindingValidator.validate(plan));
    }

    @Test
    void rejectsCurrentAntibioticAndOrganismAsHistoricalEvents() {
        for (var fields : List.of(List.of("exposureDrug", "antibiotic"),
                List.of("exposureClass", "antibiotic"), List.of("priorOrganism", "organism"))) {
            var plan = plan();
            plan.getFieldSources().put(fields.get(0), plan.getFieldSources().get(fields.get(1)));
            assertThrows(IllegalArgumentException.class, () -> ClinicalSourceBindingValidator.validate(plan));
        }
    }
    @Test
    void usesActiveEmergencyFlagInsteadOfInferredOutpatient() {
        Map<String, Object> result = new java.util.HashMap<>(Map.of("ward", "OP"));
        ClinicalSourceBindings.applyContext(
                Map.of("ward", Map.of("hosp_ward_IP", "0", "hosp_ward_ER", "1")),
                result, plan());
        assertEquals("ER", result.get("ward"));
    }
    @Test
    void recognizesDifferentSourceHeadersForWardFlags() {
        Map<String, Object> result = new java.util.LinkedHashMap<>(Map.of("ward", "OP"));
        ClinicalSourceBindings.applyContext(
                Map.of("ward", Map.of("care_setting_outpatient", "false",
                        "care_setting_emergency", "true", "ER_test_positive", "true")),
                result, plan());
        assertEquals("ER", result.get("ward"));
    }

    @Test
    void inactiveOrAmbiguousWardFlagsClearTheGeneratedWard() {
        var plan = plan();
        plan.getFieldSources().put(
                "ward", new MappingPlanDto.FieldSource("location", "care_setting_inpatient"));
        for (String active : List.of("0", "1")) {
            Map<String, Object> result = new LinkedHashMap<>(Map.of("ward", "OP"));
            ClinicalSourceBindings.applyContext(
                    Map.of("location", Map.of(
                            "care_setting_inpatient", active, "care_setting_emergency", active)),
                    result, plan);
            assertFalse(result.containsKey("ward"));
        }
    }
}
