package com.aide.ingestion.service;

import com.aide.ingestion.dto.TaxonomyDrugDto;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

class TaxonomySeedTest {
    private Map<String, TaxonomyDrugDto> seededDrugs() throws Exception {
        try (var stream = getClass().getResourceAsStream("/sql/seeds/drug-taxonomy.sql")) {
            assertNotNull(stream);
            String sql = new String(stream.readAllBytes(), StandardCharsets.UTF_8)
                    .split("ON CONFLICT \\(alias_name\\)")[0];
            var rows = Pattern.compile("\\('([^']+)', '([^']+)', '([^']+)', '([^']+)'\\)").matcher(sql);
            Map<String, TaxonomyDrugDto> drugs = new LinkedHashMap<>();
            while (rows.find()) {
                var drug = TaxonomyDrugDto.builder().aliasName(rows.group(1)).canonicalName(rows.group(2))
                        .drugClass(rows.group(3)).awareCategory(rows.group(4)).build();
                assertNull(drugs.put(drug.getAliasName(), drug), "Duplicate seeded alias");
            }
            return drugs;
        }
    }

    @Test
    void seededAntifungalClassSupportsExposureWithoutInventingAware() throws Exception {
        Map<String, Object> record = new LinkedHashMap<>(Map.of("antibiotic", "caspofungin", "awareClassification", "Access"));
        Map<String, Object> input = Map.of("prior_abx", List.of(Map.of("medication_name", "micafungin", "days", 3)));
        new CanonicalRecordEnricher().enrich("CLINICAL", input, List.of(record), Map.of("drugs", seededDrugs()));
        assertEquals("Caspofungin", record.get("antibiotic"));
        assertEquals("Echinocandin antifungal", record.get("antibioticClass"));
        assertEquals("Unknown", record.get("awareClassification"));
        assertEquals(Boolean.TRUE, record.get("hadSameClassExposure"));
        assertEquals(3, record.get("minDaysSameClass"));
    }

    @Test
    void verifiedAntibacterialAliasesHaveIndependentStewardshipCategories() throws Exception {
        var drugs = seededDrugs();
        assertEquals("Cephalothin", drugs.get("cefalotin").getCanonicalName());
        assertEquals("Access", drugs.get("cephalothin").getAwareCategory());
        assertEquals("Watch", drugs.get("kanamycin").getAwareCategory());
        assertEquals("Reserve", drugs.get("aztreonam_avibactam").getAwareCategory());
        assertEquals("Hydrazide", drugs.get("isoniazid").getDrugClass());
        assertEquals("Unknown", drugs.get("isoniazid").getAwareCategory());
        assertEquals("Nalidixic acid", drugs.get("nalidixic\u00a0acid").getCanonicalName());
    }

    @Test
    void ambiguousSourceLabelsAreNotAssignedToOneDrug() throws Exception {
        var drugs = seededDrugs();
        assertFalse(drugs.containsKey("meropenem_imipenem"));
        assertFalse(drugs.containsKey("cefotaxime_clavulanate"));
        Map<String, Object> record = new LinkedHashMap<>(Map.of("antibiotic", "meropenem_imipenem"));
        new CanonicalRecordEnricher().enrich("CLINICAL", Map.of(), List.of(record), Map.of("drugs", drugs));
        assertEquals("meropenem_imipenem", record.get("antibiotic"));
        assertNull(record.get("antibioticClass"));
    }
}
