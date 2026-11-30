package com.aide.ingestion.service;

import static org.junit.jupiter.api.Assertions.*;

import com.aide.ingestion.dto.MappingJoinDto;
import com.aide.ingestion.dto.MappingPlanDto;
import com.aide.ingestion.reader.ClinicalArchiveCatalog;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

class ClinicalBundlePreviewTest {
    @TempDir Path temporary;

    private Path archive(String related) throws Exception {
        Path file = temporary.resolve("sources.zip");
        try (var output = new ZipOutputStream(Files.newOutputStream(file))) {
            output.putNextEntry(new ZipEntry("observations.csv"));
            output.write("ref,reading\nsecond,S\n".getBytes());
            output.closeEntry();
            output.putNextEntry(new ZipEntry("context.csv"));
            output.write(related.getBytes());
            output.closeEntry();
        }
        return file;
    }

    @Test
    void requestedComparisonFindsMatchesBeyondTheRelatedProfileSample() throws Exception {
        var file = archive("key,age\nfirst,30\nsecond,40\n").toFile();
        var catalog = new ClinicalArchiveCatalog();
        ReflectionTestUtils.setField(catalog, "profileRows", 1);
        var tables = catalog.inspect(file, Map.of());
        assertEquals(
                0,
                catalog.compare(
                                tables,
                                "observations.csv",
                                List.of("ref"),
                                "context.csv",
                                List.of("key"))
                        .matchedRows());
        var preview = new ClinicalBundlePreview(new ClinicalBundleBuilder(), new ObjectMapper());
        var measured =
                preview.compare(
                        file,
                        tables,
                        "observations.csv",
                        List.of("ref"),
                        "context.csv",
                        List.of("key"),
                        Map.of());
        assertEquals(1, measured.matchedRows());
        assertEquals(0, measured.multipleMatchRows());
        assertEquals(2L, measured.rightRowsScanned());
        assertTrue(measured.completeRight());
    }

    @Test
    void ambiguousJoinIdentifiesTheRelationshipForTargetedInspection() throws Exception {
        var file = archive("key,age\nsecond,30\nsecond,40\n").toFile();
        var join =
                MappingJoinDto.builder()
                        .relation("context")
                        .sourceFile("context.csv")
                        .drivingKeys(List.of("ref"))
                        .relatedKeys(List.of("key"))
                        .cardinality(MappingJoinDto.Cardinality.ONE)
                        .build();
        var plan =
                MappingPlanDto.builder()
                        .drivingFile("observations.csv")
                        .joins(List.of(join))
                        .build();
        var preview = new ClinicalBundlePreview(new ClinicalBundleBuilder(), new ObjectMapper());
        var failure =
                assertThrows(
                        ClinicalBundlePreview.JoinPreviewException.class,
                        () -> preview.sample(file, plan, 10, Map.of()));
        assertEquals("context", failure.getJoin().getRelation());
    }

    @Test
    void selectedClinicalFieldsNormalizeMissingLabelsAndPreserveSourceValues() {
        var plan =
                MappingPlanDto.builder()
                        .drivingFile("observations.csv")
                        .fieldSources(
                                Map.of(
                                        "organism",
                                                new MappingPlanDto.FieldSource("cohort", "isolate_label"),
                                        "antibiotic",
                                                new MappingPlanDto.FieldSource("cohort", "tested_agent")))
                        .build();
        var builder = new ClinicalBundleBuilder();
        var missing = Map.of("isolate_label", "  NULL  ", "tested_agent", "n/a");
        var bundle = builder.build(plan, missing, (join, parent) -> null);
        var selected = (Map<?, ?>) bundle.get("selectedFields");
        assertTrue(selected.containsKey("organism"));
        assertTrue(selected.containsKey("antibiotic"));
        assertNull(selected.get("organism"));
        assertNull(selected.get("antibiotic"));
        assertEquals(missing, bundle.get("cohort"));

        var present = Map.of("isolate_label", "Unmapped isolate", "tested_agent", "Unmapped drug");
        var valid = builder.build(plan, present, (join, parent) -> null);
        assertEquals(
                Map.of("organism", "Unmapped isolate", "antibiotic", "Unmapped drug"),
                valid.get("selectedFields"));
    }
}
