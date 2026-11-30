package com.aide.ingestion.service;

import com.aide.ingestion.dto.MappingPlanDto;
import com.aide.ingestion.dto.MappingStepDto;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class DeclarativeMappingExecutorTest {
    private final DeclarativeMappingExecutor executor = new DeclarativeMappingExecutor();

    @Test
    void renamesAndCoalescesWithoutLosingSourceValues() {
        Map<String, Object> row = new LinkedHashMap<>(Map.of("Isolate ID", "i-1", "sample_id", "s-1"));
        MappingPlanDto plan = plan(
                step("rename", "Isolate ID", "isolateId"),
                MappingStepDto.builder().operation("coalesce").target("sampleId").options(Map.of("sources", List.of("missing", "sample_id"))).build());
        Map<String, Object> mapped = executor.execute(plan, row).get(0);
        assertEquals("i-1", mapped.get("isolateId"));
        assertFalse(mapped.containsKey("Isolate ID"));
        assertEquals("s-1", mapped.get("sampleId"));
    }

    @Test
    void unpivotsHeaderFamiliesWithoutFixedAntibioticNames() {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("New agent_MIC", "<=0.5");
        row.put("New agent_Interpretation", "S");
        row.put("Other drug_I", "R");
        MappingPlanDto plan = plan(MappingStepDto.builder().operation("unpivotAntibiotics").build());
        List<Map<String, Object>> result = executor.execute(plan, row);
        assertEquals(2, result.size());
        assertEquals("New agent", result.get(0).get("antibiotic"));
        assertEquals("<=0.5", result.get(0).get("mic"));
        assertEquals("S", result.get(0).get("susceptibility"));
        assertEquals("Other drug", result.get(1).get("antibiotic"));
    }

    @Test
    void keepsNonPointAgeRangesUncollapsed() {
        Map<String, Object> row = new LinkedHashMap<>(Map.of("age", "65-74"));
        Map<String, Object> mapped = executor.execute(plan(step("ageBucket", "age", "ageGroup")), row).get(0);
        assertEquals("65-74", mapped.get("age"));
        assertFalse(mapped.containsKey("ageGroup"));
    }

    @Test
    void rejectsAmbiguousDatesUntilAFormatIsSpecified() {
        Map<String, Object> row = new LinkedHashMap<>(Map.of("date", "01/02/2024"));
        assertThrows(IllegalArgumentException.class,
                () -> executor.execute(plan(step("parseDate", "date", "collectionDate")), row));
    }

    private MappingPlanDto plan(MappingStepDto... steps) {
        return MappingPlanDto.builder().version(1).steps(List.of(steps)).build();
    }

    private MappingStepDto step(String operation, String source, String target) {
        return MappingStepDto.builder().operation(operation).source(source).target(target).build();
    }
}
