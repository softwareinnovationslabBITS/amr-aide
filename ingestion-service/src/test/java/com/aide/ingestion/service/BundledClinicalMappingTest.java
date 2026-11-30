package com.aide.ingestion.service;

import static org.junit.jupiter.api.Assertions.*;

import com.aide.ingestion.dto.MappingPlanDto;
import com.aide.ingestion.dto.TemplateDto;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

class BundledClinicalMappingTest {
    private final ObjectMapper mapper = new ObjectMapper();
    private final MappingPreviewService previews = new MappingPreviewService(
            new GroovySandboxRunner(), new DeclarativeMappingExecutor(),
            new CanonicalRecordEnricher());

    private MappingPlanDto plan(String name) throws Exception {
        try (var input = new ClassPathResource("templates/mappings/" + name + ".json").getInputStream()) {
            return mapper.readValue(input, TemplateDto.class).getMappingPlan();
        }
    }

    private Map<String, Object> preview(MappingPlanDto plan, Map<String, Object> input) throws Exception {
        Map<String, Object> selected = new LinkedHashMap<>();
        plan.getFieldSources().keySet().forEach(field ->
                selected.put(field, ClinicalSourceBindings.value(input, plan, field)));
        input.put("selectedFields", selected);
        return previews.executePreview(plan, List.of(input), Map.of(), "CLINICAL").get(0);
    }

    @TestFactory
    Stream<DynamicTest> everyBundledScriptCompilesInTheIsolatedWorker() throws Exception {
        var resources = new PathMatchingResourcePatternResolver()
                .getResources("classpath:templates/mappings/*.json");
        assertTrue(resources.length > 0);
        return Arrays.stream(resources).map(resource -> DynamicTest.dynamicTest(resource.getFilename(), () -> {
            TemplateDto template;
            try (var input = resource.getInputStream()) {
                template = mapper.readValue(input, TemplateDto.class);
            }
            assertEquals(template.getTransformerCode(), template.getMappingPlan().getTransformerScript());
            try (var worker = new GroovySandboxRunner().compileIsolated(template.getTransformerCode())) {
                assertNotNull(worker);
            }
        }));
    }

    @Test
    void positiveCultureDoesNotImplyPreliminaryResultOrBirthDate() throws Exception {
        var plan = plan("STANFORD_CLINICAL");
        Map<String, Object> input = new LinkedHashMap<>();
        input.put("cohort", Map.of("anon_id", UUID.randomUUID().toString(),
                "order_proc_id_coded", UUID.randomUUID().toString(), "organism", "Example species",
                "antibiotic", "Example agent", "susceptibility", "S", "was_positive", "1"));
        input.put("demographics", Map.of("age", "42", "gender", "F"));
        input.put("ward", Map.of("hosp_ward_IP", "1", "hosp_ward_OP", "0"));
        var output = preview(plan, input);
        assertNull(output.get("resultIsPreliminary"));
        assertFalse(plan.getFieldSources().containsKey("birthDate"));
        assertEquals(42, output.get("age"));
        assertEquals("FEMALE", output.get("gender"));
        assertEquals("IP", output.get("ward"));
    }

    @Test
    void resultFinalityUsesPreliminaryFlagInsteadOfAstPresence() throws Exception {
        var plan = plan("MGB_CLINICAL");
        Map<String, Object> input = new LinkedHashMap<>();
        Map<String, Object> observation = new LinkedHashMap<>(Map.of(
                "anon_id", UUID.randomUUID().toString(), "order_proc_id_coded", UUID.randomUUID().toString(),
                "organism", "Example species", "antibiotic", "Example agent", "AST_pheno", "R",
                "has_AST", "X", "prelim_AST", ""));
        input.put("cohort", observation);
        input.put("ward", Map.of("hosp_ward_day_surg", "1"));
        assertEquals(false, preview(plan, input).get("resultIsPreliminary"));
        assertNull(preview(plan, input).get("ward"));
        observation.put("prelim_AST", "X");
        assertEquals(true, preview(plan, input).get("resultIsPreliminary"));
    }

    @Test
    void dilutionAndGrowthValuesDoNotBecomeExposureOrInfectionHistory() throws Exception {
        var plan = plan("RELATIONAL_CLINICAL");
        Map<String, Object> input = new LinkedHashMap<>();
        input.put("cohort", Map.of("order_uid", UUID.randomUUID().toString(),
                "antimicrobial_agent", "Example agent", "sir_interpretation", "S",
                "dilution_reading", "8", "is_preliminary", "0"));
        input.put("orders", Map.of("isolated_organism", "Example species", "growth_quantitation", "20",
                "order_dttm", "2026-06-01", "specimen_source", "Blood"));
        input.put("ward", Map.of("patient_class", "OUTPATIENT"));
        input.put("demographics", Map.of("patient_uid", UUID.randomUUID().toString(),
                "birth_date", "1980-06-01", "gender", "M"));
        var output = preview(plan, input);
        assertNull(output.get("hadSameClassExposure"));
        assertNull(output.get("minDaysSameClass"));
        assertEquals(false, output.get("hadPriorSameOrganism"));
        assertNull(output.get("minDaysPriorSameOrganism"));
        assertEquals(46, output.get("age"));
        assertEquals("MALE", output.get("gender"));
        assertEquals("OP", output.get("ward"));
        assertEquals("Blood", output.get("cultureDescription"));
    }
}
