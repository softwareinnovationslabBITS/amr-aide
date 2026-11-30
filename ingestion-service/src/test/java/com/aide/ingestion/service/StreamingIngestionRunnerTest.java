package com.aide.ingestion.service;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class StreamingIngestionRunnerTest {
    @Test
    void zeroCommittedRowsIsFailedEvenWhenRowsWereMapped() {
        assertEquals("FAILED", StreamingIngestionRunner.classifyCompletion(2318, 0, 963, 1355, 0));
    }

    @Test
    void committedRowsWithMappingFailuresIsPartiallyProcessed() {
        assertEquals("PartiallyProcessed", StreamingIngestionRunner.classifyCompletion(100, 75, 10, 15, 0));
    }

    @Test
    void fullyAccountedRowsAreProcessed() {
        assertEquals("PROCESSED", StreamingIngestionRunner.classifyCompletion(100, 100, 0, 0, 0));
    }

    @Test
    void emptySurveillanceMappingWithRequiredIdentityButMissingYearIsARowFailure() {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("Isolate ID", "ISO-1");
        row.put("Species", "E. coli");
        row.put("Country", "Canada");
        row.put("Year", " ");

        IllegalArgumentException error = org.junit.jupiter.api.Assertions.assertThrows(
                IllegalArgumentException.class,
                () -> StreamingIngestionRunner.validateEmptySurveillanceRow(row, "SURVEILLANCE"));
        assertEquals("Missing mandatory source field [Year] for Surveillance isolate ISO-1", error.getMessage());
    }

    @Test
    void emptyClinicalMappingRemainsAnExpectedDiscard() {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("patient_id", "P-1");
        StreamingIngestionRunner.validateEmptySurveillanceRow(row, "CLINICAL");
    }

    @Test
    void serverJobIdentityOverridesValuesFromMappedData() {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("sourceUploadId", "other-dataset");
        row.put("jobId", "other-job");
        row.put("organism", "E. coli");

        StreamingIngestionRunner.attachDatasetIdentity(row, "trusted-job");

        assertEquals("trusted-job", row.get("sourceUploadId"));
        assertEquals("trusted-job", row.get("jobId"));
        assertEquals("E. coli", row.get("organism"));
    }
}
