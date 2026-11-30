package com.aide.ingestion.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.aide.ingestion.dto.*;
import com.aide.ingestion.reader.ClinicalArchiveCatalog;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

class ClinicalArchivePlannerTest {
    @TempDir Path temporary;
    private final ObjectMapper mapper = new ObjectMapper();

    private Path archive() throws Exception {
        Path zip = temporary.resolve("input.zip");
        try (var out = new ZipOutputStream(Files.newOutputStream(zip))) {
            out.putNextEntry(new ZipEntry("observations.csv"));
            out.write(
                    "observation,person_ref,organism,drug,reading\no1,001,Example species,Example drug,S\no2,001,Example species,Example drug,R\n"
                            .getBytes());
            out.closeEntry();
            out.putNextEntry(new ZipEntry("people.csv"));
            out.write("person_key,age\n001,42\n".getBytes());
            out.closeEntry();
        }
        return zip;
    }

    private MappingPlanDto layout() {
        var fields = new LinkedHashMap<String, MappingPlanDto.FieldSource>();
        Map.of(
                        "patientId",
                        "person_ref",
                        "cultureOrderId",
                        "observation",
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
        fields.put("age", new MappingPlanDto.FieldSource("demographics", "age"));
        return MappingPlanDto.builder()
                .drivingFile("observations.csv")
                .fieldSources(fields)
                .joins(
                        List.of(
                                MappingJoinDto.builder()
                                        .relation("demographics")
                                        .sourceFile("people.csv")
                                        .drivingKeys(List.of("person_ref"))
                                        .relatedKeys(List.of("person_key"))
                                        .cardinality(MappingJoinDto.Cardinality.ONE)
                                        .build()))
                .build();
    }

    @Test
    void gathersEvidenceAcrossSeveralCallsBeforeAcceptingTheLayout() throws Exception {
        var model = mock(OllamaMappingClient.class);
        String compare =
                "{\"status\":\"INSPECT\",\"inspections\":[{\"type\":\"COMPARE\",\"leftFile\":\"observations.csv\",\"leftKeys\":[\"person_ref\"],\"rightFile\":\"people.csv\",\"rightKeys\":[\"person_key\"]}]}";
        String sample =
                "{\"status\":\"INSPECT\",\"inspections\":[{\"type\":\"SAMPLE\",\"leftFile\":\"people.csv\",\"leftKeys\":[\"person_key\",\"age\"]}]}";
        when(model.completeTask(anyString(), anyString(), anyString(), anyInt(), anyMap()))
                .thenReturn(
                        compare,
                        sample,
                        mapper.writeValueAsString(Map.of("status", "READY", "plan", layout())));
        var planner =
                new ClinicalArchivePlanner(
                        new ClinicalArchiveCatalog(),
                        model,

                        new MappingPromptEvidence(mapper),
                        mapper,
                        new ClinicalBundlePreview(new ClinicalBundleBuilder(), mapper));
        var result = planner.plan(archive().toFile(), Map.of(), null, null);
        assertEquals("observations.csv", result.getDrivingFile());
        assertEquals("person_key", result.getJoins().get(0).getRelatedKeys().get(0));
        var evidence = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(model, times(3))
                .completeTask(
                        eq("clinical-layout"), anyString(), evidence.capture(), anyInt(), anyMap());
        assertTrue(evidence.getAllValues().get(2).contains("additionalEvidence"));
        assertTrue(evidence.getAllValues().get(2).contains("matchedRows"));
    }

    @Test
    void repeatedInspectionWithoutNewEvidenceNeedsReview() throws Exception {
        var model = mock(OllamaMappingClient.class);
        String sample =
                "{\"status\":\"INSPECT\",\"inspections\":[{\"type\":\"SAMPLE\",\"leftFile\":\"people.csv\",\"leftKeys\":[\"age\"]}]}";
        when(model.completeTask(anyString(), anyString(), anyString(), anyInt(), anyMap()))
                .thenReturn(sample);
        var planner =
                new ClinicalArchivePlanner(
                        new ClinicalArchiveCatalog(),
                        model,

                        new MappingPromptEvidence(mapper),
                        mapper,
                        new ClinicalBundlePreview(new ClinicalBundleBuilder(), mapper));
        assertThrows(
                ClinicalArchivePlanner.LayoutReviewException.class,
                () -> planner.plan(archive().toFile(), Map.of(), null, null));
        verify(model, times(2))
                .completeTask(anyString(), anyString(), anyString(), anyInt(), anyMap());
    }

    @Test
    void joinPreviewFailuresAreReturnedToSourcePlanning() throws Exception {
        var model = mock(OllamaMappingClient.class);
        var preview = mock(ClinicalBundlePreview.class);
        when(model.completeTask(anyString(), anyString(), anyString(), anyInt(), anyMap()))
                .thenReturn(mapper.writeValueAsString(Map.of("status", "READY", "plan", layout())));
        when(preview.sample(any(), any(), anyInt(), anyMap()))
                .thenThrow(
                        new IllegalArgumentException(
                                "ONE relationship has conflicting source rows"))
                .thenReturn(List.of());
        var planner =
                new ClinicalArchivePlanner(
                        new ClinicalArchiveCatalog(),
                        model,

                        new MappingPromptEvidence(mapper),
                        mapper,
                        preview);
        planner.plan(archive().toFile(), Map.of(), null, null);
        var requests = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(model, times(2))
                .completeTask(anyString(), anyString(), requests.capture(), anyInt(), anyMap());
        assertTrue(requests.getAllValues().get(1).contains("conflicting source rows"));
        assertTrue(requests.getAllValues().get(1).contains("currentSelection"));
    }

    @Test
    void explicitBindingsPreserveDrivingValuesAndPreviewRelationships() throws Exception {
        var plan = layout();
        var builder = new ClinicalBundleBuilder();
        var preview = new ClinicalBundlePreview(builder, mapper);
        var rows = preview.sample(archive().toFile(), plan, 10, Map.of());
        assertEquals(2, rows.size());
        assertEquals("001", ((Map<?, ?>) rows.get(0).get("cohort")).get("person_ref"));
        assertFalse(((Map<?, ?>) rows.get(0).get("cohort")).containsKey("age"));
        assertEquals("42", ((Map<?, ?>) rows.get(0).get("demographics")).get("age"));
        assertEquals("001", ((Map<?, ?>) rows.get(0).get("selectedFields")).get("patientId"));
        assertEquals("42", ((Map<?, ?>) rows.get(0).get("selectedFields")).get("age"));
        var runtime =
                builder.build(
                        plan,
                        Map.of("person_ref", "001", "age", "original"),
                        (join, parent) -> Map.of("age", "42"));
        assertEquals("original", ((Map<?, ?>) runtime.get("cohort")).get("age"));
        assertEquals("42", ((Map<?, ?>) runtime.get("demographics")).get("age"));
    }

    @Test
    void profilesAndComparisonsPreserveTextIdentifiersWithoutSerializingRawRows() throws Exception {
        var catalog = new ClinicalArchiveCatalog();
        var tables = catalog.inspect(archive().toFile(), Map.of());
        var comparison =
                catalog.compare(
                        tables,
                        "observations.csv",
                        List.of("person_ref"),
                        "people.csv",
                        List.of("person_key"));
        assertEquals(2, comparison.matchedRows());
        assertEquals(0, comparison.multipleMatchRows());
        assertFalse(mapper.writeValueAsString(tables).contains("Example species"));
        assertThrows(
                IllegalArgumentException.class,
                () ->
                        catalog.compare(
                                tables,
                                "observations.csv",
                                List.of("absent"),
                                "people.csv",
                                List.of("person_key")));
    }

    @Test
    void stagingKeysUseExactColumnsAndUnambiguousTupleEncoding() {
        var row = new LinkedHashMap<String, String>();
        row.put("person-id", "wrong");
        row.put("person_id", "001");
        assertEquals("3:001", ClinicalArchiveCatalog.stagingKey(row, List.of("person_id")));
        assertNull(ClinicalArchiveCatalog.stagingKey(row, List.of("PERSON_ID")));
        assertNotEquals(
                ClinicalArchiveCatalog.stagingKey(
                        Map.of("a", "x\u001fy", "b", "z"), List.of("a", "b")),
                ClinicalArchiveCatalog.stagingKey(
                        Map.of("a", "x", "b", "y\u001fz"), List.of("a", "b")));
    }

    @Test
    void onlyCompleteTablesCanProveOneCardinality() throws Exception {
        var tables = new ClinicalArchiveCatalog().inspect(archive().toFile(), Map.of());
        var plan = layout();
        plan.getJoins().get(0).setCardinality(MappingJoinDto.Cardinality.MANY);
        ClinicalSourceLayout.resolveCardinality(plan, tables);
        assertEquals(MappingJoinDto.Cardinality.ONE, plan.getJoins().get(0).getCardinality());
        var sampled =
                tables.stream()
                        .map(
                                table ->
                                        new ClinicalArchiveCatalog.Table(
                                                table.file(),
                                                table.sampledRows(),
                                                false,
                                                table.columns(),
                                                table.rows()))
                        .toList();
        plan.getJoins().get(0).setCardinality(MappingJoinDto.Cardinality.MANY);
        ClinicalSourceLayout.resolveCardinality(plan, sampled);
        assertEquals(MappingJoinDto.Cardinality.MANY, plan.getJoins().get(0).getCardinality());
    }

    @Test
    void exactFileReferencesResolveWithoutGuessingUnknownRelations() {
        var plan = layout();
        plan.getJoins().get(0).setParentRelation("observations.csv");
        plan.getFieldSources().get("age").setRelation("people");
        ClinicalSourceLayout.resolveReferences(plan);
        assertEquals("cohort", plan.getJoins().get(0).getParentRelation());
        assertEquals("demographics", plan.getFieldSources().get("age").getRelation());
        plan.getJoins().get(0).setParentRelation("not-a-source");
        ClinicalSourceLayout.resolveReferences(plan);
        var failure =
                assertThrows(
                        IllegalArgumentException.class, () -> ClinicalSourceLayout.ordered(plan));
        assertTrue(failure.getMessage().contains("not-a-source"));
    }

    @Test
    void originalAstPolicyRepairsFieldSelectionBeforeCodeGeneration() throws Exception {
        Path source = temporary.resolve("contrasting.zip");
        try (var out = new ZipOutputStream(Files.newOutputStream(source))) {
            out.putNextEntry(new ZipEntry("observations.csv"));
            out.write(
                    "observation,person_ref,organism,drug,reading,AST_pheno,CLSI_2022_pheno\no,person,Example species,Drug,S,S,R\n"
                            .getBytes());
            out.closeEntry();
            out.putNextEntry(new ZipEntry("people.csv"));
            out.write("person_key,age\nperson,42\n".getBytes());
            out.closeEntry();
        }
        var bad = layout();
        bad.getFieldSources().get("susceptibility").setColumn("CLSI_2022_pheno");
        var good = layout();
        good.getFieldSources().get("susceptibility").setColumn("AST_pheno");
        var model = mock(OllamaMappingClient.class);
        when(model.completeTask(anyString(), anyString(), anyString(), anyInt(), anyMap()))
                .thenReturn(
                        mapper.writeValueAsString(Map.of("status", "READY", "plan", bad)),
                        mapper.writeValueAsString(Map.of("status", "READY", "plan", good)));
        var planner =
                new ClinicalArchivePlanner(
                        new ClinicalArchiveCatalog(),
                        model,

                        new MappingPromptEvidence(mapper),
                        mapper,
                        new ClinicalBundlePreview(new ClinicalBundleBuilder(), mapper));
        var result = planner.plan(source.toFile(), Map.of(), null, null);
        assertEquals("AST_pheno", result.getFieldSources().get("susceptibility").getColumn());
        verify(model, times(2))
                .completeTask(anyString(), anyString(), anyString(), anyInt(), anyMap());
    }
}
