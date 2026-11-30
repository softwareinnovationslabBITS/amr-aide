package com.aide.ingestion.service;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.ObjectMapper;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

class MappingPromptEvidenceTest {
    private final MappingPromptEvidence evidence = new MappingPromptEvidence(new ObjectMapper());

    @Test
    void keepsClinicalEvidenceWhileMaskingNestedIdentifiers() throws Exception {
        String json =
                evidence.compactSamples(
                        List.of(
                                Map.of(
                                        "cohort",
                                        Map.of(
                                                "patient_id",
                                                "private-id",
                                                "medication_name",
                                                "Ampicillin",
                                                "organism_name",
                                                "Escherichia coli"))),
                        3);
        var row = new ObjectMapper().readTree(json).get(0).get("cohort");
        assertNotEquals("private-id", row.get("patient_id").asText());
        assertEquals("Ampicillin", row.get("medication_name").asText());
        assertEquals("Escherichia coli", row.get("organism_name").asText());
    }

    @Test
    void preservesRepeatedIdentityAndFullRuntimeHistoriesWhileBoundingExamples() throws Exception {
        var history = new java.util.ArrayList<Map<String, Object>>();
        for (int index = 0; index < 100; index++) history.add(Map.of("interval", index));
        history.add(Map.of("lateField", "available"));
        var input = Map.<String, Object>of("patient_id", "same-person", "history", history);
        var parsed = new ObjectMapper().readTree(evidence.compactSamples(List.of(input, input), 2));
        assertEquals(parsed.get(0).get("patient_id"), parsed.get(1).get("patient_id"));
        assertEquals(3, parsed.get(0).get("history").size());
        assertTrue(parsed.get(0).get("__amr_prompt_evidence").toString().contains("lateField"));
        assertEquals(101, history.size());
    }

    @Test
    void preservesExactSourceHeaderForUnpairedMeasurement() {
        assertEquals("[Drug_MIC]", evidence.formatHeaderSummary(List.of("Drug_MIC")));
    }

    @Test
    void refusesOversizedEvidenceRatherThanSilentlyDroppingIt() {
        assertThrows(
                IllegalArgumentException.class,
                () -> evidence.ensurePromptSectionFits("sample", "x".repeat(72001)));
    }
}
