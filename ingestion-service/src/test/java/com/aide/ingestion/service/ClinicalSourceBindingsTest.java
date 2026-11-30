package com.aide.ingestion.service;

import static org.junit.jupiter.api.Assertions.*;

import com.aide.ingestion.dto.*;

import org.junit.jupiter.api.Test;

import java.util.*;

class ClinicalSourceBindingsTest {
    @Test
    void derivesAgeAtTheSelectedObservationDateWithoutInventingATimezone() {
        var plan =
                MappingPlanDto.builder()
                        .fieldSources(
                                Map.of(
                                        "birthDate",
                                                new MappingPlanDto.FieldSource("person", "born"),
                                        "ageReferenceDate",
                                                new MappingPlanDto.FieldSource(
                                                        "order", "observed")))
                        .build();
        Map<String, Object> output = new LinkedHashMap<>();
        ClinicalSourceBindings.applyContext(
                Map.of(
                        "person",
                        Map.of("born", "2000-05-20"),
                        "order",
                        Map.of("observed", "2024-05-19 10:30:00")),
                output,
                plan);
        assertEquals(23, output.get("age"));
        assertFalse(output.containsKey("ageObservedAt"));
        ClinicalSourceBindings.applyContext(
                Map.of(
                        "person",
                        Map.of("born", "2000-05-20"),
                        "order",
                        Map.of("observed", "2024-05-20")),
                output,
                plan);
        assertEquals(24, output.get("age"));
    }

    @Test
    void knownEncounterIdentifierCannotReplaceAnAvailablePersonIdentifier() {
        var names = List.of("anon_id", "encounter_id", "order_id", "organism", "drug", "reading");
        var columns =
                names.stream()
                        .map(
                                name ->
                                        new com.aide.ingestion.reader.ClinicalArchiveCatalog.Column(
                                                name, "text", 0, 0))
                        .toList();
        var table =
                new com.aide.ingestion.reader.ClinicalArchiveCatalog.Table(
                        "observations.csv", 0, true, columns, List.of());
        Map<String, MappingPlanDto.FieldSource> fields = new LinkedHashMap<>();
        Map.of(
                        "patientId",
                        "encounter_id",
                        "cultureOrderId",
                        "order_id",
                        "organism",
                        "organism",
                        "antibiotic",
                        "drug",
                        "susceptibility",
                        "reading")
                .forEach(
                        (field, column) ->
                                fields.put(
                                        field, new MappingPlanDto.FieldSource("cohort", column)));
        var plan =
                MappingPlanDto.builder()
                        .drivingFile("observations.csv")
                        .fieldSources(fields)
                        .build();
        var failure =
                assertThrows(
                        IllegalArgumentException.class,
                        () -> ClinicalSourceLayout.validate(plan, List.of(table)));
        assertTrue(failure.getMessage().contains("encounter column"));
    }

    @Test
    void rejectsIdentifierSubstitutionAndAlternativeAstFallback() {
        var plan =
                MappingPlanDto.builder()
                        .fieldSources(
                                Map.of(
                                        "patientId",
                                                new MappingPlanDto.FieldSource("cohort", "person"),
                                        "cultureOrderId",
                                                new MappingPlanDto.FieldSource("cohort", "order"),
                                        "susceptibility",
                                                new MappingPlanDto.FieldSource(
                                                        "cohort", "primary")))
                        .build();
        Map<String, Object> source =
                Map.of("cohort", Map.of("person", "001", "order", "o", "primary", ""));
        var result =
                new LinkedHashMap<String, Object>(
                        Map.of("patientId", "001", "cultureOrderId", "o"));
        assertDoesNotThrow(() -> ClinicalSourceBindings.validate(source, result, plan));
        result.put("susceptibility", "SUSCEPTIBLE");
        assertThrows(
                IllegalArgumentException.class,
                () -> ClinicalSourceBindings.validate(source, result, plan));
        result.remove("susceptibility");
        result.put("patientId", "1");
        assertThrows(
                IllegalArgumentException.class,
                () -> ClinicalSourceBindings.validate(source, result, plan));
    }

    @Test
    void enforcesTheTwoDomainUploadContracts() {
        assertEquals("SURVEILLANCE", IngestionInputContract.validate("surveillance", "data.csv"));
        assertEquals("SURVEILLANCE", IngestionInputContract.validate("surveillance", "data.xlsx"));
        assertEquals("CLINICAL", IngestionInputContract.validate("clinical", "tables.zip"));
        assertThrows(
                IllegalArgumentException.class,
                () -> IngestionInputContract.validate("CLINICAL", "data.csv"));
        assertThrows(
                IllegalArgumentException.class,
                () -> IngestionInputContract.validate("SURVEILLANCE", "data.txt"));
    }

    @Test
    void rejectsCyclicClinicalRelationships() {
        var plan =
                MappingPlanDto.builder()
                        .drivingFile("observations.csv")
                        .joins(
                                List.of(
                                        MappingJoinDto.builder()
                                                .relation("a")
                                                .parentRelation("b")
                                                .sourceFile("a.csv")
                                                .cardinality(MappingJoinDto.Cardinality.ONE)
                                                .build(),
                                        MappingJoinDto.builder()
                                                .relation("b")
                                                .parentRelation("a")
                                                .sourceFile("b.csv")
                                                .cardinality(MappingJoinDto.Cardinality.ONE)
                                                .build()))
                        .build();
        assertThrows(IllegalArgumentException.class, () -> ClinicalSourceLayout.ordered(plan));
    }

    @Test
    void usesSelectedRelationsInsteadOfFamiliarSourceNames() {
        var plan =
                MappingPlanDto.builder()
                        .fieldSources(
                                Map.of(
                                        "gender",
                                                new MappingPlanDto.FieldSource(
                                                        "personDetails", "sexLabel"),
                                        "ward",
                                                new MappingPlanDto.FieldSource(
                                                        "visitDetails", "setting"),
                                        "exposureDrug",
                                                new MappingPlanDto.FieldSource(
                                                        "medicationHistory", "agent"),
                                        "exposureDays",
                                                new MappingPlanDto.FieldSource(
                                                        "medicationHistory", "elapsed")))
                        .build();
        var input =
                Map.<String, Object>of(
                        "personDetails",
                        Map.of("sexLabel", "Female"),
                        "visitDetails",
                        Map.of("setting", "ICU"),
                        "medicationHistory",
                        List.of(Map.of("agent", "Amikacin", "elapsed", 5)),
                        "demographics",
                        Map.of("gender", "Male"),
                        "prior_abx",
                        List.of(Map.of("medication_name", "Other drug")));
        var adapted = ClinicalSourceBindings.enrichmentInput(input, plan);
        assertEquals(Map.of("gender", "Female"), adapted.get("demographics"));
        assertEquals(Map.of("category", "ICU"), adapted.get("ward"));
        assertEquals(
                List.of(Map.of("medication_name", "Amikacin", "daysBeforeCulture", 5)),
                adapted.get("prior_abx"));
        var unselected =
                ClinicalSourceBindings.enrichmentInput(input, MappingPlanDto.builder().build());
        assertEquals(Map.of(), unselected.get("demographics"));
        assertEquals(List.of(), unselected.get("prior_abx"));
    }
}
