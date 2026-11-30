package com.aide.ingestion.transform;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.*;

class BaseDataTransformerTest {
    @Test
    void patientTypeUsesWholeCategoriesRatherThanMatchingInsideUnrelatedWords() {
        var transformer =
                new BaseDataTransformer() {
                    @Override
                    public List<Map<String, Object>> transform(
                            Map<String, Object> row, Map<String, Object> references) {
                        return List.of();
                    }
                };
        assertEquals("INPATIENT", transformer.parsePatientType("In patient"));
        assertEquals("OUTPATIENT", transformer.parsePatientType("out-patient"));
        assertEquals("INPATIENT", transformer.parsePatientType("IP"));
        assertEquals("OUTPATIENT", transformer.parsePatientType("OP"));
        assertEquals("UNKNOWN", transformer.parsePatientType("clinic"));
        assertEquals("UNKNOWN", transformer.parsePatientType("pending review"));
        assertEquals("UNKNOWN", transformer.parsePatientType(null));
    }

    private BaseDataTransformer transformer;

    @BeforeEach
    void setUp() {
        transformer =
                new BaseDataTransformer() {
                    @Override
                    public List<Map<String, Object>> transform(
                            Map<String, Object> record, Map<String, Object> referenceMaps) {
                        return Collections.emptyList();
                    }
                };
    }

    @Test
    @DisplayName("findVal searches selected nested clinical tables and list-valued relations")
    void testFindValInSelectedNestedTables() {
        Map<String, Object> record = new LinkedHashMap<>();
        record.put("cohort", Map.of("organism", "Escherichia coli"));
        record.put("demographics", Map.of("age", "42"));
        record.put("prior_abx", List.of(Map.of("drug", "Amikacin"), Map.of("drug", "Cefepime")));

        assertEquals(
                "Escherichia coli",
                transformer.findVal(
                        record, List.of("cohort", "demographics"), List.of("organism", "Species")));
        assertEquals(
                "42", transformer.findVal(record, List.of("demographics"), List.of("age", "Age")));
        assertEquals(
                "Amikacin", transformer.findVal(record, List.of("prior_abx"), List.of("drug")));
        assertNull(transformer.findVal(record, List.of("ward"), List.of("age")));
    }

    @Test
    void explicitPathsPreserveSourceScopeAndLiteralDottedHeaders() {
        Map<String, Object> record = new LinkedHashMap<>();
        record.put("cohort", Map.of("identity", "001", "test.result", "S"));
        record.put("demographics", Map.of("identity", "another", "age", "42"));
        assertEquals("001", transformer.findVal(record, List.of("cohort.identity")));
        assertEquals("S", transformer.findVal(record, List.of("cohort.test.result")));
        assertNull(transformer.findVal(record, List.of("cohort.age")));
        assertNull(transformer.findVal(record, List.of("missing.identity")));
    }

    @Test
    @DisplayName(
            "parseStructuredValue safely parses JSON object and array cells while preserving"
                    + " ordinary text")
    void testParseStructuredValue() {
        Object object = transformer.parseStructuredValue("{\"antibiotic\":\"Drug\",\"mic\":1}");
        assertInstanceOf(Map.class, object);
        assertEquals("Drug", ((Map<?, ?>) object).get("antibiotic"));
        ((Map<String, Object>) object).put("rows", new ArrayList<>());
        Object array = transformer.parseStructuredValue("[\"S\",\"R\"]");
        assertInstanceOf(List.class, array);
        assertEquals(List.of("S", "R"), array);
        ((List<Object>) array).add("I");
        assertEquals(List.of("S", "R", "I"), array);
        assertEquals("not json", transformer.parseStructuredValue("not json"));
        assertEquals("{invalid", transformer.parseStructuredValue("{invalid"));
        assertEquals(42, transformer.parseStructuredValue(42));
    }

    @Test
    @DisplayName("parseInteger handles string numbers, decimals, ranges, and negative values")
    void testParseInteger() {
        assertEquals(42, transformer.parseInteger("42"));
        assertEquals(42, transformer.parseInteger(42));
        assertEquals(42, transformer.parseInteger(41.9));
        assertEquals(42, transformer.parseInteger("41.6"));
        assertNull(transformer.parseInteger("13 to 18 Years"));
        assertNull(transformer.parseInteger("65-84"));
        assertNull(transformer.parseInteger(""));
        assertNull(transformer.parseInteger("-"));
        assertNull(transformer.parseInteger(null));
    }

    @Test
    @DisplayName("mapToCanonicalAgeGroup correctly maps numeric and string age categories")
    void testMapToCanonicalAgeGroup() {
        assertEquals("0 to 2 Years", transformer.mapToCanonicalAgeGroup(1));
        assertEquals("0 to 2 Years", transformer.mapToCanonicalAgeGroup("infant"));
        assertEquals("3 to 12 Years", transformer.mapToCanonicalAgeGroup(7));
        assertEquals("3 to 12 Years", transformer.mapToCanonicalAgeGroup("child"));
        assertEquals("13 to 18 Years", transformer.mapToCanonicalAgeGroup(16));
        assertEquals("13 to 18 Years", transformer.mapToCanonicalAgeGroup("13 to 18 Years"));
        assertEquals("19 to 64 Years", transformer.mapToCanonicalAgeGroup(35));
        assertEquals("19 to 64 Years", transformer.mapToCanonicalAgeGroup("adult"));
        assertEquals("65 to 84 Years", transformer.mapToCanonicalAgeGroup(70));
        assertEquals("65 to 84 Years", transformer.mapToCanonicalAgeGroup("senior"));
        assertEquals("85+ Years", transformer.mapToCanonicalAgeGroup(89));
        assertEquals("85+ Years", transformer.mapToCanonicalAgeGroup("85 and Over"));
        assertNull(transformer.mapToCanonicalAgeGroup(null));
        assertNull(transformer.mapToCanonicalAgeGroup(""));
    }

    @Test
    @DisplayName("parseGender correctly maps gender strings and numeric representations")
    void testParseGender() {
        assertEquals("MALE", transformer.parseGender("Male"));
        assertEquals("MALE", transformer.parseGender("M"));
        assertEquals("UNKNOWN", transformer.parseGender("1"));
        assertEquals("FEMALE", transformer.parseGender("Female"));
        assertEquals("FEMALE", transformer.parseGender("F"));
        assertEquals("UNKNOWN", transformer.parseGender("2"));
        assertEquals("OTHER", transformer.parseGender("Other"));
        assertEquals("OTHER", transformer.parseGender("Non-Binary"));
        assertEquals("OTHER", transformer.parseGender("non binary"));
        assertEquals("UNKNOWN", transformer.parseGender(null));
        assertEquals("UNKNOWN", transformer.parseGender(""));
    }

    @Test
    @DisplayName("parseMicNumeric parses raw MIC strings with inequality signs")
    void testParseMicNumeric() {
        assertEquals(8.0, transformer.parseMicNumeric("8"));
        assertEquals(8.0, transformer.parseMicNumeric(">8"));
        assertEquals(0.015, transformer.parseMicNumeric("</= 0.015"));
        assertEquals(0.25, transformer.parseMicNumeric("<=0.25"));
        assertEquals(16.0001, transformer.parseMicNumeric("16.0001"));
        assertNull(transformer.parseMicNumeric("-"));
        assertNull(transformer.parseMicNumeric("NA"));
        assertNull(transformer.parseMicNumeric(null));
    }

    @Test
    @DisplayName("parseSusceptibility normalizes various susceptibility strings")
    void testParseSusceptibility() {
        assertEquals("SUSCEPTIBLE", transformer.parseSusceptibility("S"));
        assertEquals("SUSCEPTIBLE", transformer.parseSusceptibility("Susceptible"));
        assertEquals("RESISTANT", transformer.parseSusceptibility("R"));
        assertEquals("RESISTANT", transformer.parseSusceptibility("Resistant"));
        assertEquals("INTERMEDIATE", transformer.parseSusceptibility("I"));
        assertEquals("INTERMEDIATE", transformer.parseSusceptibility("Intermediate"));
        assertEquals("SUSCEPTIBLE", transformer.parseSusceptibility("Susceptible dose dependent"));
        assertEquals("SUSCEPTIBLE", transformer.parseSusceptibility("SDD"));
        assertNull(transformer.parseSusceptibility(null));
        assertNull(transformer.parseSusceptibility("-"));
        assertNull(transformer.parseSusceptibility("Invalid"));
        assertNull(transformer.parseSusceptibility("Screen pending"));
        assertNull(transformer.parseSusceptibility("Resistant status unknown"));
        assertNull(transformer.parseSusceptibility("Positive"));
        assertNull(transformer.parseSusceptibility("Negative"));
        assertEquals("SUSCEPTIBLE", transformer.parseSusceptibility("Susceptible dose-dependent"));
    }

    @Test
    @DisplayName(
            "unpivotAntibiotics converts wide format MIC and interpretation columns to long rows")
    void testUnpivotAntibiotics() {
        Map<String, Object> record = new HashMap<>();
        record.put("Isolate ID", "ISO-101");
        record.put("Amikacin_mic", "8");
        record.put("Amikacin_ris", "S");
        record.put("Cefepime_mic", "32");
        record.put("Cefepime_ris", "R");

        List<Map<String, Object>> unpivoted = transformer.unpivotAntibiotics(record, null);
        assertNotNull(unpivoted);
        assertEquals(2, unpivoted.size());

        Map<String, Object> amikacin =
                unpivoted.stream()
                        .filter(
                                m ->
                                        "Amikacin"
                                                .equalsIgnoreCase(
                                                        String.valueOf(m.get("antibiotic"))))
                        .findFirst()
                        .orElse(null);
        assertNotNull(amikacin);
        assertEquals("8", amikacin.get("mic"));
        assertEquals("SUSCEPTIBLE", amikacin.get("interpretation"));

        Map<String, Object> cefepime =
                unpivoted.stream()
                        .filter(
                                m ->
                                        "Cefepime"
                                                .equalsIgnoreCase(
                                                        String.valueOf(m.get("antibiotic"))))
                        .findFirst()
                        .orElse(null);
        assertNotNull(cefepime);
        assertEquals("32", cefepime.get("mic"));
        assertEquals("RESISTANT", cefepime.get("interpretation"));
    }

    @Test
    @DisplayName("unpivotAntibiotics pairs MIC with long interpretation suffixes and _I suffixes")
    void testUnpivotAntibioticsWithInterpretationSuffixes() {
        Map<String, Object> record = new LinkedHashMap<>();
        record.put("Amoxycillin_MIC", "<=0.5");
        record.put("Ceftriaxone_MIC", "1");
        record.put("Amoxycillin_Interpretation", "Susceptible");
        record.put("Ceftriaxone_I", "R");

        List<Map<String, Object>> rows = transformer.unpivotAntibiotics(record, null);
        assertEquals(2, rows.size());
        Map<String, Object> amoxicillin =
                rows.stream()
                        .filter(row -> "Amoxycillin".equals(row.get("antibiotic")))
                        .findFirst()
                        .orElseThrow();
        Map<String, Object> ceftriaxone =
                rows.stream()
                        .filter(row -> "Ceftriaxone".equals(row.get("antibiotic")))
                        .findFirst()
                        .orElseThrow();
        assertEquals("SUSCEPTIBLE", amoxicillin.get("interpretation"));
        assertEquals("RESISTANT", ceftriaxone.get("interpretation"));
        assertEquals("<=0.5", amoxicillin.get("mic"));
        assertEquals("1", ceftriaxone.get("mic"));
    }

    @Test
    void pairsBareMicColumnsWithInterpretationsWithoutARecognizedDrugList() {
        Map<String, Object> record = new LinkedHashMap<>();
        record.put("NovelDrug", "<=0.5");
        record.put("noveldrug_I", "S");
        List<Map<String, Object>> rows = transformer.unpivotAntibiotics(record, null);
        assertEquals(1, rows.size());
        assertEquals("<=0.5", rows.get(0).get("mic"));
        assertEquals("SUSCEPTIBLE", rows.get(0).get("interpretation"));
    }

    @Test
    void groupsCaseVariationsOfTheSameAntibioticFamily() {
        List<Map<String, Object>> rows =
                transformer.unpivotAntibiotics(
                        Map.of("NovelDrug_MIC", ">32", "NOVELDRUG_Interpretation", "R"), null);
        assertEquals(1, rows.size());
        assertEquals(">32", rows.get(0).get("mic"));
    }

    @Test
    @DisplayName("unpivotAntibiotics drops MIC-only observations")
    void dropsMicOnlyObservations() {
        Map<String, Object> record = new LinkedHashMap<>();
        record.put("Amikacin_MIC", ">32");
        record.put("Cefepime_MIC", "8");
        record.put("Cefepime_Interpretation", "R");

        List<Map<String, Object>> rows = transformer.unpivotAntibiotics(record, null);

        assertEquals(1, rows.size());
        assertEquals("Cefepime", rows.get(0).get("antibiotic"));
        assertEquals("RESISTANT", rows.get(0).get("interpretation"));
    }

    @Test
    @DisplayName("decodeOneHotFlags decodes binary column flags into active label lists")
    void testDecodeOneHotFlags() {
        Map<String, Object> record =
                Map.of(
                        "hosp_ward_IP", "1",
                        "hosp_ward_OP", "0",
                        "icu_ward", "0");
        List<String> activeFlags = transformer.decodeOneHotFlags(record, "hosp_ward_");
        assertEquals(1, activeFlags.size());
        assertEquals("IP", activeFlags.get(0));
    }

    @Test
    @DisplayName("extractGenes extracts admin dictionary genes and prefix-based gene markers")
    void testExtractGenes() {
        Map<String, Object> geneRef =
                Map.of(
                        "ndm",
                                com.aide.ingestion.dto.TaxonomyGeneDto.builder()
                                        .aliasName("ndm")
                                        .canonicalName("NDM")
                                        .geneFamily("MBL")
                                        .build(),
                        "ctxm1",
                                com.aide.ingestion.dto.TaxonomyGeneDto.builder()
                                        .aliasName("ctxm1")
                                        .canonicalName("CTX-M-1")
                                        .geneFamily("ESBL")
                                        .build(),
                        "kpc",
                                com.aide.ingestion.dto.TaxonomyGeneDto.builder()
                                        .aliasName("kpc")
                                        .canonicalName("KPC")
                                        .geneFamily("Carbapenemase")
                                        .build());

        Map<String, Object> record = new LinkedHashMap<>();
        record.put("NDM", "Positive");
        record.put("ctxm1", "1");
        record.put("kpc", "0"); // negative
        record.put("blaOXA-48", "POS"); // dynamic prefix
        record.put("vanA", "NEG"); // dynamic prefix, negative
        record.put("TEM", "-"); // not present / empty marker

        List<Map<String, Object>> genes = transformer.extractGenes(record, geneRef);

        assertEquals(
                5, genes.size()); // NDM (true), CTX-M-1 (true), KPC (false), blaOXA-48 (true), vanA
        // (false)

        Map<String, Boolean> geneMap = new HashMap<>();
        for (Map<String, Object> g : genes) {
            geneMap.put((String) g.get("geneName"), (Boolean) g.get("present"));
        }

        assertEquals(Boolean.TRUE, geneMap.get("NDM"));
        assertEquals(Boolean.TRUE, geneMap.get("CTX-M-1"));
        assertEquals(Boolean.FALSE, geneMap.get("KPC"));
        assertEquals(Boolean.TRUE, geneMap.get("blaOXA-48"));
        assertEquals(Boolean.FALSE, geneMap.get("vanA"));
    }
}
