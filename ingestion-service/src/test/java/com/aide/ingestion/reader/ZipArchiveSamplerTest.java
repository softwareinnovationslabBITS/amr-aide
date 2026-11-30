package com.aide.ingestion.reader;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.aide.ingestion.dto.MappingJoinDto;
import com.aide.ingestion.dto.MappingPlanDto;
import com.aide.ingestion.service.ClinicalBundleBuilder;
import com.aide.ingestion.service.ClinicalBundlePreview;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

class ZipArchiveSamplerTest {
    @TempDir Path temporaryDirectory;

    @Test
    void selectsRelatedRowsByCompositeKeysBeyondTheMemberPrefix() throws Exception {
        File archive = temporaryDirectory.resolve("reordered.zip").toFile();
        Map<String, String> tables =
                Map.of(
                        "observations.csv",
                                "patient_id;cultureOrderId;organism;antibiotic;susceptibility\n"
                                    + "p1;c1;E. coli;ampicillin;S\n"
                                    + "p2;c2;K. pneumoniae;ceftriaxone;R\n",
                        "people.csv",
                                "patient_id;cultureOrderId;age;gender\n"
                                        + "other;c1;80;M\nx;cx;30;F\ny;cy;20;M\nz;cz;50;F\n"
                                        + "p2;c2;65;F\np1;c1;42;M\n");
        try (ZipOutputStream output =
                new ZipOutputStream(Files.newOutputStream(archive.toPath()))) {
            for (var table : tables.entrySet()) {
                output.putNextEntry(new ZipEntry(table.getKey()));
                output.write(table.getValue().getBytes(StandardCharsets.UTF_8));
                output.closeEntry();
            }
        }
        ZipArchiveSampler sampler = new ZipArchiveSampler();
        org.springframework.test.util.ReflectionTestUtils.setField(
                sampler, "archiveCatalog", new ClinicalArchiveCatalog());
        org.springframework.test.util.ReflectionTestUtils.setField(
                sampler,
                "clinicalBundlePreview",
                new ClinicalBundlePreview(new ClinicalBundleBuilder(), new ObjectMapper()));

        var sampled =
                sampler.inspectAndSample(archive, 2, plan("observations.csv", true), Map.of());

        assertEquals(2, sampled.sampleBundles.size());
        assertEquals(
                "42", ((Map<?, ?>) sampled.sampleBundles.get(0).get("demographics")).get("age"));
        assertEquals(
                "65", ((Map<?, ?>) sampled.sampleBundles.get(1).get("demographics")).get("age"));
    }

    @Test
    void samplesValidCsvWhenPreviewBoundaryFallsInsideLongQuotedField() throws Exception {
        File archive = temporaryDirectory.resolve("long-row.zip").toFile();
        String header =
                "patient_id,cultureOrderId,organism,antibiotic,susceptibility,description\n";
        String first = "p1,1,E. coli,ampicillin,S,\"" + "x".repeat(300_000) + "\"\n";
        String second = "p2,2,K. pneumoniae,ceftriaxone,R,short\n";
        try (ZipOutputStream output =
                new ZipOutputStream(Files.newOutputStream(archive.toPath()))) {
            output.putNextEntry(new ZipEntry("tables/cultures.csv"));
            output.write((header + first + second).getBytes(StandardCharsets.UTF_8));
            output.closeEntry();
        }

        ZipArchiveSampler sampler = new ZipArchiveSampler();
        org.springframework.test.util.ReflectionTestUtils.setField(
                sampler, "archiveCatalog", new ClinicalArchiveCatalog());
        org.springframework.test.util.ReflectionTestUtils.setField(
                sampler,
                "clinicalBundlePreview",
                new ClinicalBundlePreview(new ClinicalBundleBuilder(), new ObjectMapper()));

        ZipArchiveSampler.ZipSampleResult sampled =
                sampler.inspectAndSample(archive, 2, plan("cultures.csv", false), Map.of());

        assertEquals(
                List.of(
                        "patient_id",
                        "cultureOrderId",
                        "organism",
                        "antibiotic",
                        "susceptibility",
                        "description"),
                sampled.headersByFile.get("cultures.csv"));
        assertEquals(2, sampled.sampleBundles.size());
        @SuppressWarnings("unchecked")
        Map<String, String> secondRow =
                (Map<String, String>) sampled.sampleBundles.get(1).get("cohort");
        assertEquals("2", secondRow.get("cultureOrderId"));
    }

    private MappingPlanDto plan(String file, boolean demographics) {
        Map<String, MappingPlanDto.FieldSource> fields = new java.util.LinkedHashMap<>();
        Map.of(
                        "patientId",
                        "patient_id",
                        "cultureOrderId",
                        "cultureOrderId",
                        "organism",
                        "organism",
                        "antibiotic",
                        "antibiotic",
                        "susceptibility",
                        "susceptibility")
                .forEach(
                        (field, column) ->
                                fields.put(
                                        field, new MappingPlanDto.FieldSource("cohort", column)));
        return MappingPlanDto.builder()
                .drivingFile(file)
                .fieldSources(fields)
                .joins(
                        demographics
                                ? List.of(
                                        MappingJoinDto.builder()
                                                .relation("demographics")
                                                .sourceFile("people.csv")
                                                .drivingKeys(
                                                        List.of("patient_id", "cultureOrderId"))
                                                .relatedKeys(
                                                        List.of("patient_id", "cultureOrderId"))
                                                .cardinality(MappingJoinDto.Cardinality.ONE)
                                                .build())
                                : List.of())
                .build();
    }
}
