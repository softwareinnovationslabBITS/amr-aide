package com.aide.ingestion.service;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SurveillanceMappingCoverageValidatorTest {
    @Test
    void rejectsLostComparisonOperatorAndAcceptsEquivalentNumericText() {
        Map<String, Object> input = Map.of("Drug_I", "R", "Drug_MIC", ">=2");
        var error = assertThrows(IllegalArgumentException.class, () -> SurveillanceMappingCoverageValidator.validate("SURVEILLANCE", input,
                Map.of("results", List.of(Map.of("antibiotic", "Drug", "interpretation", "R", "mic", 2))), Map.of()));
        assertTrue(error.getMessage().contains("expected=>=2, actual=2"));
        assertDoesNotThrow(() -> SurveillanceMappingCoverageValidator.validate("SURVEILLANCE", input,
                Map.of("results", List.of(Map.of("antibiotic", "Drug", "interpretation", "R", "mic", "≥2.0"))), Map.of()));
        assertDoesNotThrow(() -> SurveillanceMappingCoverageValidator.validate("SURVEILLANCE",
                Map.of("Drug_I", "R", "Drug", "0.11990000000000001"),
                Map.of("results", List.of(Map.of("antibiotic", "Drug", "interpretation", "R", "mic", "0.1199"))), Map.of()));
    }
    @Test
    void rejectsOmittedOrChangedAstEvenWhenNoMicWasSupplied() {
        Map<String, Object> source = Map.of("NovelDrug_Interpretation", "R");
        assertThrows(IllegalArgumentException.class, () -> SurveillanceMappingCoverageValidator.validate(
                "SURVEILLANCE", source, Map.of("results", List.of()), Map.of()));
        assertThrows(IllegalArgumentException.class, () -> SurveillanceMappingCoverageValidator.validate(
                "SURVEILLANCE", source, Map.of("results", List.of(Map.of("antibiotic", "NovelDrug", "interpretation", "S"))), Map.of()));
        assertDoesNotThrow(() -> SurveillanceMappingCoverageValidator.validate("SURVEILLANCE", source,
                Map.of("results", List.of(Map.of("antibiotic", "NovelDrug", "interpretation", "RESISTANT"))), Map.of()));
    }

    @Test
    void allowsMicOnlyColumnsToBeExcluded() {
        assertDoesNotThrow(() -> SurveillanceMappingCoverageValidator.validate("SURVEILLANCE",
                Map.of("NovelDrug_MIC", ">32", "NovelDrug_I", ""), Map.of(), Map.of()));
    }
}
