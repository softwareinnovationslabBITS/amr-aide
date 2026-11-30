package com.aide.ingestion.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.Map;

class CanonicalRecordValidatorTest {
    @Test
    void acceptsCanonicalSurveillanceRecordAndRejectsMissingYear() {
        Map<String, Object> row =
                Map.of(
                        "isolateId",
                        "iso-1",
                        "species",
                        "E. coli",
                        "country",
                        "Canada",
                        "year",
                        2024);
        assertTrue(CanonicalRecordValidator.missingFields("SURVEILLANCE", row).isEmpty());
        assertEquals(
                java.util.List.of("year"),
                CanonicalRecordValidator.missingFields(
                        "SURVEILLANCE",
                        Map.of(
                                "isolateId",
                                "iso-1",
                                "species",
                                "E. coli",
                                "country",
                                "Canada",
                                "year",
                                "unknown")));
    }

    @Test
    void clinicalUnknownInterpretationCanRemainUnspecified() {
        Map<String, Object> row =
                Map.of(
                        "cultureOrderId",
                        "order-1",
                        "patientId",
                        "patient-1",
                        "organism",
                        "E. coli",
                        "antibiotic",
                        "Ceftriaxone");
        assertTrue(CanonicalRecordValidator.missingFields("CLINICAL", row).isEmpty());
    }

    @Test
    void rejectsMicOnlyResultsAndInventedInterpretations() {
        java.util.Map<String, Object> row =
                new java.util.HashMap<>(
                        Map.of(
                                "isolateId",
                                "iso-1",
                                "species",
                                "E. coli",
                                "country",
                                "Canada",
                                "year",
                                2024));
        java.util.Map<String, Object> result =
                new java.util.HashMap<>(Map.of("antibiotic", "Amikacin", "mic", "<=8"));
        result.put("interpretation", null);
        row.put("results", java.util.List.of(result));
        org.junit.jupiter.api.Assertions.assertThrows(
                IllegalArgumentException.class,
                () -> CanonicalRecordValidator.validate("SURVEILLANCE", row));
        result.put("interpretation", "Invented");
        org.junit.jupiter.api.Assertions.assertThrows(
                IllegalArgumentException.class,
                () -> CanonicalRecordValidator.validate("SURVEILLANCE", row));
        result.put("interpretation", null);
        result.remove("mic");
        org.junit.jupiter.api.Assertions.assertThrows(
                IllegalArgumentException.class,
                () -> CanonicalRecordValidator.validate("SURVEILLANCE", row));
    }

    @Test
    void rejectsJoinedObjectsInFlatClinicalFields() {
        var row =
                new java.util.LinkedHashMap<String, Object>(
                        Map.of(
                                "cultureOrderId",
                                "order",
                                "patientId",
                                "patient",
                                "organism",
                                "Example species",
                                "antibiotic",
                                "Example drug"));
        row.put("cultureDescription", Map.of("source", "value"));
        var error =
                org.junit.jupiter.api.Assertions.assertThrows(
                        IllegalArgumentException.class,
                        () -> CanonicalRecordValidator.validate("CLINICAL", row));
        assertTrue(error.getMessage().contains("cultureDescription"));
        row.put("cultureDescription", null);
        org.junit.jupiter.api.Assertions.assertDoesNotThrow(
                () -> CanonicalRecordValidator.validate("CLINICAL", row));
    }
}
