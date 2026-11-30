package com.aide.ingestion.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.aide.ingestion.dto.MappingPlanDto;
import com.aide.ingestion.reader.ClinicalArchiveCatalog;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

class ClinicalReviewProtocolTest {
    @TempDir Path temporary;
    private final ObjectMapper mapper = new ObjectMapper();

    private Path archive(boolean hasPerson) throws Exception {
        Path file = temporary.resolve("source.zip");
        try (var output = new ZipOutputStream(Files.newOutputStream(file))) {
            output.putNextEntry(new ZipEntry("observations.csv"));
            output.write(
                    ((hasPerson ? "person," : "")
                                    + "order,organism,drug,reading\n"
                                    + (hasPerson ? "person," : "")
                                    + "order,Example species,Drug,S\n")
                            .getBytes());
            output.closeEntry();
        }
        return file;
    }

    private ClinicalArchivePlanner planner(OllamaMappingClient model) {
        return new ClinicalArchivePlanner(
                new ClinicalArchiveCatalog(),
                model,

                new MappingPromptEvidence(mapper),
                mapper,
                new ClinicalBundlePreview(new ClinicalBundleBuilder(), mapper));
    }

    @Test
    void aCorrectionDescribedAsReviewCanBecomeAValidatedPlan() throws Exception {
        var fields = new LinkedHashMap<String, MappingPlanDto.FieldSource>();
        Map.of(
                        "patientId",
                        "person",
                        "cultureOrderId",
                        "order",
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
        var model = mock(OllamaMappingClient.class);
        when(model.completeTask(anyString(), anyString(), anyString(), anyInt(), anyMap()))
                .thenReturn(
                        "{\"status\":\"NEEDS_REVIEW\",\"message\":\"The selected fields should come"
                            + " from the driving observation.\"}",
                        mapper.writeValueAsString(Map.of("status", "READY", "plan", plan)));
        assertEquals(
                "observations.csv",
                planner(model).plan(archive(true).toFile(), Map.of(), null, null).getDrivingFile());
        verify(model, times(2))
                .completeTask(anyString(), anyString(), anyString(), anyInt(), anyMap());
    }

    @Test
    void confirmedMissingInformationStillRequiresHumanReview() throws Exception {
        var model = mock(OllamaMappingClient.class);
        when(model.completeTask(anyString(), anyString(), anyString(), anyInt(), anyMap()))
                .thenReturn(
                        "{\"status\":\"NEEDS_REVIEW\",\"message\":\"The source has no person"
                            + " identifier.\"}");
        var failure =
                assertThrows(
                        ClinicalArchivePlanner.LayoutReviewException.class,
                        () -> planner(model).plan(archive(false).toFile(), Map.of(), null, null));
        assertTrue(failure.getMessage().contains("no person identifier"));
        verify(model, times(2))
                .completeTask(anyString(), anyString(), anyString(), anyInt(), anyMap());
    }
}
