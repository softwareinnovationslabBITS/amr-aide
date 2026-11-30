package com.aide.ingestion.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ClinicalJoinIndexServiceTest {
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void collapsesRowsThatDifferOnlyByTimestampAndOmitsAmbiguousTimestamp() {
        var result = ClinicalJoinIndexService.resolveUniqueRows("ward", List.of(
                "{\"hosp_ward_OP\":\"1\",\"order_time\":\"1942-06-08\"}",
                "{\"hosp_ward_OP\":\"1\",\"order_time\":\"1942-06-09\"}"), objectMapper);

        assertEquals("1", result.get("hosp_ward_OP"));
        org.junit.jupiter.api.Assertions.assertFalse(result.containsKey("order_time"));
    }

    @Test
    void stillRejectsRowsWithConflictingNonTemporalValues() {
        assertThrows(IllegalArgumentException.class, () -> ClinicalJoinIndexService.resolveUniqueRows("ward", List.of(
                "{\"hosp_ward_OP\":\"1\",\"order_time\":\"1942-06-08\"}",
                "{\"hosp_ward_OP\":\"0\",\"order_time\":\"1942-06-09\"}"), objectMapper));
    }
}
