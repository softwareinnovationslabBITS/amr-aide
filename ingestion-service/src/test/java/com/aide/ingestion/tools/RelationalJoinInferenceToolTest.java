package com.aide.ingestion.tools;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

class RelationalJoinInferenceToolTest {

    private RelationalJoinInferenceTool inferenceTool;

    @BeforeEach
    void setUp() {
        inferenceTool = new RelationalJoinInferenceTool();
    }

    @Test
    void detectsNormalizedThreeNormalFormClinicalArchive() {
        Map<String, List<String>> headersByFile = new LinkedHashMap<>();
        headersByFile.put(
                "susceptibility_tests.csv",
                List.of("order_uid", "antibiotic", "mic", "susceptibility"));
        headersByFile.put(
                "microbiology_orders.csv",
                List.of("order_uid", "organism", "encounter_uid", "spec_date"));
        headersByFile.put("encounters.csv", List.of("encounter_uid", "patient_uid", "ward"));
        headersByFile.put("patients.csv", List.of("patient_uid", "gender", "birthdate"));

        RelationalJoinInferenceTool.InferredArchivePlan plan = inferenceTool.infer(headersByFile);

        assertTrue(plan.isMultiTableHierarchyDetected());
        assertEquals("susceptibility_tests.csv", plan.getTestsTable());
        assertEquals("microbiology_orders.csv", plan.getOrdersTable());
        assertEquals("order_uid", plan.getSharedOrderKey());
        assertEquals("encounters.csv", plan.getEncountersTable());
        assertEquals("patients.csv", plan.getPatientsTable());
        assertEquals(3, plan.getInferredJoins().size());
        assertEquals("orders", plan.getInferredJoins().get(0).getRelation());
        assertEquals("order_uid", plan.getInferredJoins().get(0).getDrivingKeys().get(0));
        assertEquals("ward", plan.getInferredJoins().get(1).getRelation());
        assertEquals("encounter_uid", plan.getInferredJoins().get(1).getDrivingKeys().get(0));
        assertEquals("demographics", plan.getInferredJoins().get(2).getRelation());
        assertEquals("patient_uid", plan.getInferredJoins().get(2).getDrivingKeys().get(0));
        assertEquals("microbiology_orders.csv", plan.getInferredJoins().get(0).getSourceFile());
        assertEquals("cohort", plan.getInferredJoins().get(0).getParentRelation());
        assertEquals("orders", plan.getInferredJoins().get(1).getParentRelation());
        assertEquals("ward", plan.getInferredJoins().get(2).getParentRelation());

        String guidance = plan.toPromptGuidance();
        assertTrue(guidance.contains("HEADER-BASED RELATIONSHIP HINTS"));
        assertTrue(guidance.contains("susceptibility_tests.csv"));
        assertTrue(guidance.contains("microbiology_orders.csv"));
        assertTrue(guidance.contains("order_uid"));
    }

    @Test
    void skipsNormalizedJoinInferenceWhenCombinedDriverPresent() {
        Map<String, List<String>> combinedArchive = new LinkedHashMap<>();
        combinedArchive.put(
                "microbiology_cultures_cohort.csv",
                List.of(
                        "anon_id",
                        "order_proc_id_coded",
                        "organism",
                        "antibiotic",
                        "susceptibility"));
        combinedArchive.put(
                "microbiology_cultures_demographics.csv", List.of("anon_id", "age", "gender"));

        RelationalJoinInferenceTool.InferredArchivePlan plan = inferenceTool.infer(combinedArchive);

        assertFalse(plan.isMultiTableHierarchyDetected());
    }

    @Test
    void rejectsSingleFileOrFlatArchives() {
        Map<String, List<String>> singleFile =
                Map.of(
                        "surveillance_flat.csv",
                        List.of("isolate_id", "year", "country", "species"));

        RelationalJoinInferenceTool.InferredArchivePlan plan = inferenceTool.infer(singleFile);

        assertFalse(plan.isMultiTableHierarchyDetected());
        assertEquals("", plan.toPromptGuidance());
    }

    @Test
    void handlesNullAndEmptyHeaderMapsGracefully() {
        RelationalJoinInferenceTool.InferredArchivePlan plan = inferenceTool.infer(null);

        assertFalse(plan.isMultiTableHierarchyDetected());
    }
}
