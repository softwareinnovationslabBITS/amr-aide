package com.aide.ingestion.service;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

import java.util.Map;

class ClinicalMappingCoverageValidatorTest {
    @Test
    void rejectsOmittedJoinedAttributesAndAcceptsFaithfulMapping() {
        Map<String, Object> input =
                Map.of(
                        "demographics",
                        Map.of("gender", "Female"),
                        "ward",
                        Map.of("hosp_ward_ER", "1", "hosp_ward_IP", "0"));
        assertThrows(
                IllegalArgumentException.class,
                () ->
                        ClinicalMappingCoverageValidator.validate(
                                "CLINICAL", input, Map.of("gender", "UNKNOWN", "ward", "IP")));
        assertThrows(
                IllegalArgumentException.class,
                () ->
                        ClinicalMappingCoverageValidator.validate(
                                "CLINICAL", input, Map.of("gender", "FEMALE", "ward", "IP")));
        assertDoesNotThrow(
                () ->
                        ClinicalMappingCoverageValidator.validate(
                                "CLINICAL", input, Map.of("gender", "FEMALE", "ward", "ER")));
    }

    @Test
    void doesNotInventAttributesForUnmatchedJoins() {
        assertDoesNotThrow(
                () -> ClinicalMappingCoverageValidator.validate("CLINICAL", Map.of(), Map.of()));
    }

    @Test
    void preservesSuppliedAstAndDoesNotSubstituteBreakpointReadings() {
        Map<String, Object> input =
                Map.of("cohort", Map.of("AST_pheno", "", "CLSI_2022_pheno", "Resistant"));
        assertThrows(
                IllegalArgumentException.class,
                () ->
                        ClinicalMappingCoverageValidator.validate(
                                "CLINICAL", input, Map.of("susceptibility", "RESISTANT")));
        assertDoesNotThrow(
                () -> ClinicalMappingCoverageValidator.validate("CLINICAL", input, Map.of()));
        assertDoesNotThrow(
                () ->
                        ClinicalMappingCoverageValidator.validate(
                                "CLINICAL",
                                Map.of("cohort", Map.of("AST_pheno", "Susceptible dose dependent")),
                                Map.of("susceptibility", "SUSCEPTIBLE")));
    }

    @org.junit.jupiter.api.Test
    void categoricalDiagnosticNamesTheSourceColumnWithoutInventingFlagInstructions() {
        var error =
                org.junit.jupiter.api.Assertions.assertThrows(
                        IllegalArgumentException.class,
                        () ->
                                ClinicalMappingCoverageValidator.validate(
                                        "CLINICAL",
                                        Map.of(
                                                "ward",
                                                Map.of(
                                                        "settingLabel",
                                                        "IP",
                                                        "departmentLabel",
                                                        "Unclassified department")),
                                        Map.of()));
        org.junit.jupiter.api.Assertions.assertTrue(error.getMessage().contains("settingLabel"));
        org.junit.jupiter.api.Assertions.assertFalse(error.getMessage().contains("hosp_ward_"));
    }
}
