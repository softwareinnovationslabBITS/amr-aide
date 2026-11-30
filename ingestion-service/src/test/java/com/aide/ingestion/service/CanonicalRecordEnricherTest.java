package com.aide.ingestion.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.aide.ingestion.dto.TaxonomyDrugDto;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

class CanonicalRecordEnricherTest {
    private final CanonicalRecordEnricher enricher = new CanonicalRecordEnricher();

    @Test
    void unambiguousWardFlagsOverrideIncorrectGeneratedFormatting() {
        Map<String, Object> record = new java.util.LinkedHashMap<>(Map.of("ward", "[OP]"));
        enricher.enrich(
                "CLINICAL",
                Map.of("ward", Map.of("hosp_ward_OP", "1", "hosp_ward_IP", "0")),
                List.of(record),
                Map.of());
        assertEquals("OP", record.get("ward"));
    }

    @Test
    void numericGenderCodesWithoutALegendRemainUnknown() {
        for (String code : List.of("1", "2")) {
            Map<String, Object> record = new java.util.LinkedHashMap<>(Map.of("gender", "UNKNOWN"));
            enricher.enrich(
                    "CLINICAL",
                    Map.of("demographics", Map.of("gender", code)),
                    List.of(record),
                    Map.of());
            assertEquals("UNKNOWN", record.get("gender"));
        }
    }

    @Test
    void knownReferenceReplacesUnknownAndUnknownHistoryDoesNotImplyDifference() {
        Map<String, Object> record =
                new java.util.LinkedHashMap<>(
                        Map.of(
                                "antibiotic",
                                "Ampicillin",
                                "antibioticClass",
                                "Unknown",
                                "awareClassification",
                                "UNKNOWN",
                                "organism",
                                "Escherichia coli"));
        Map<String, Object> input =
                Map.of(
                        "prior_abx", List.of(Map.of("antibiotic_class", "Unknown", "days", 2)),
                        "prior_infection", List.of(Map.of("prior_organism", "UNKNOWN", "days", 3)));
        Map<String, Object> references =
                Map.of(
                        "drugs",
                        Map.of(
                                "ampicillin",
                                TaxonomyDrugDto.builder()
                                        .canonicalName("Ampicillin")
                                        .drugClass("Penicillin")
                                        .awareCategory("Access")
                                        .build()));
        enricher.enrich("CLINICAL", input, List.of(record), references);
        assertEquals("Penicillin", record.get("antibioticClass"));
        assertEquals("Access", record.get("awareClassification"));
        assertEquals(null, record.get("hadDiffClassExposure"));
        assertEquals(Boolean.FALSE, record.get("hadPriorDiffOrganism"));
    }

    @Test
    void recognizedReferenceIsAuthoritativeOverGeneratedClassifications() {
        Map<String, Object> record =
                new java.util.LinkedHashMap<>(
                        Map.of(
                                "antibiotic",
                                "Ampicillin",
                                "antibioticClass",
                                "Wrong class",
                                "awareClassification",
                                "Reserve"));
        var reference =
                TaxonomyDrugDto.builder()
                        .canonicalName("Ampicillin")
                        .drugClass("Penicillin")
                        .awareCategory("Access")
                        .build();
        enricher.enrich(
                "CLINICAL",
                Map.of(),
                List.of(record),
                Map.of("drugs", Map.of("ampicillin", reference)));
        assertEquals("Penicillin", record.get("antibioticClass"));
        assertEquals("Access", record.get("awareClassification"));
    }

    @Test
    void mapsPriorAntibioticRowsToSameAndDifferentClassExposure() {
        Map<String, Object> record =
                new java.util.LinkedHashMap<>(
                        Map.of("antibiotic", "Ampicillin", "susceptibility", "RESISTANT"));
        Map<String, Object> input =
                Map.of(
                        "prior_abx",
                        List.of(
                                Map.of(
                                        "medication_name",
                                        "Amoxicillin",
                                        "antibiotic_class",
                                        "Beta Lactam",
                                        "time_to_culturetime",
                                        "6"),
                                Map.of(
                                        "medication_name",
                                        "Ciprofloxacin",
                                        "antibiotic_class",
                                        "Fluoroquinolone",
                                        "time_to_culturetime",
                                        "3")));
        Map<String, Object> references =
                Map.of(
                        "drugs",
                        Map.of(
                                "ampicillin",
                                TaxonomyDrugDto.builder()
                                        .canonicalName("Ampicillin")
                                        .drugClass("Beta Lactam")
                                        .awareCategory("Access")
                                        .build()));

        enricher.enrich("CLINICAL", input, List.of(record), references);

        assertEquals("Beta Lactam", record.get("antibioticClass"));
        assertEquals("Access", record.get("awareClassification"));
        assertTrue((Boolean) record.get("hadSameClassExposure"));
        assertEquals(6, record.get("minDaysSameClass"));
        assertTrue((Boolean) record.get("hadDiffClassExposure"));
        assertEquals(3, record.get("minDaysDiffClass"));
    }

    @Test
    void collapsesIdenticalDuplicateAntibioticResultsGeneratedFromPairedColumns() {
        Map<String, Object> result =
                Map.of("antibiotic", "Cefixime", "mic", "1.0", "interpretation", "SUSCEPTIBLE");
        Map<String, Object> record =
                new java.util.LinkedHashMap<>(
                        Map.of("isolateId", "A1", "results", List.of(result, result)));

        enricher.enrich("SURVEILLANCE", Map.of(), List.of(record), Map.of());

        assertEquals(1, ((List<?>) record.get("results")).size());
    }

    @Test
    void rejectsConflictingDuplicateAntibioticResults() {
        Map<String, Object> first =
                Map.of("antibiotic", "Cefixime", "mic", "1", "interpretation", "SUSCEPTIBLE");
        Map<String, Object> second =
                Map.of("antibiotic", "cefixime", "mic", "2", "interpretation", "RESISTANT");
        Map<String, Object> record =
                new java.util.LinkedHashMap<>(Map.of("results", List.of(first, second)));

        assertThrows(
                IllegalArgumentException.class,
                () -> enricher.enrich("SURVEILLANCE", Map.of(), List.of(record), Map.of()));
    }

    @Test
    void enrichesSurveillanceDrugAndPathogenMetadataAcrossAliasPunctuation() {
        Map<String, Object> result =
                new java.util.LinkedHashMap<>(
                        Map.of(
                                "antibiotic",
                                "Piperacillin tazobactam",
                                "interpretation",
                                "RESISTANT"));
        Map<String, Object> record = new java.util.LinkedHashMap<>();
        record.put("species", "Escherichia coli");
        record.put("results", List.of(result));
        Map<String, Object> references =
                Map.of(
                        "drugs",
                                Map.of(
                                        "piperacillin/tazobactam",
                                        TaxonomyDrugDto.builder()
                                                .aliasName("piperacillin/tazobactam")
                                                .canonicalName("Piperacillin-tazobactam")
                                                .drugClass("Beta-lactam combination")
                                                .awareCategory("Access")
                                                .build()),
                        "pathogens",
                                Map.of(
                                        "e. coli",
                                        com.aide.ingestion.dto.TaxonomyPathogenDto.builder()
                                                .aliasSpecies("E. coli")
                                                .canonicalSpecies("Escherichia coli")
                                                .genus("Escherichia")
                                                .family("Enterobacteriaceae")
                                                .build()));

        enricher.enrich("SURVEILLANCE", Map.of(), List.of(record), references);

        Map<?, ?> enrichedResult = (Map<?, ?>) ((List<?>) record.get("results")).get(0);
        assertEquals("Beta-lactam combination", enrichedResult.get("antibioticClass"));
        assertEquals("Access", enrichedResult.get("awareClassification"));
        assertEquals("Escherichia", record.get("genus"));
        assertEquals("Enterobacteriaceae", record.get("family"));
    }

    @Test
    void enrichesClinicalOrganismTaxonomyAndDrugAlias() {
        Map<String, Object> record =
                new java.util.LinkedHashMap<>(
                        Map.of(
                                "organism",
                                "E_COLI",
                                "antibiotic",
                                "trimethoprim_sulfamethoxazole"));
        Map<String, Object> references =
                Map.of(
                        "drugs",
                                Map.of(
                                        "trimethoprim/sulfamethoxazole",
                                        TaxonomyDrugDto.builder()
                                                .aliasName("trimethoprim/sulfamethoxazole")
                                                .canonicalName("Trimethoprim/sulfamethoxazole")
                                                .drugClass("Folate pathway inhibitor")
                                                .build()),
                        "pathogens",
                                Map.of(
                                        "e. coli",
                                        com.aide.ingestion.dto.TaxonomyPathogenDto.builder()
                                                .aliasSpecies("E. coli")
                                                .canonicalSpecies("Escherichia coli")
                                                .genus("Escherichia")
                                                .family("Enterobacteriaceae")
                                                .build()));

        enricher.enrich("CLINICAL", Map.of(), List.of(record), references);

        assertEquals("Folate pathway inhibitor", record.get("antibioticClass"));
        assertEquals("Escherichia coli", record.get("species"));
        assertEquals("Escherichia", record.get("genus"));
        assertEquals("Enterobacteriaceae", record.get("family"));
    }

    @Test
    void fillsUnknownClinicalTaxonomyAndUsesJoinedAgeAndPriorInfection() {
        Map<String, Object> record =
                new java.util.LinkedHashMap<>(
                        Map.of(
                                "organism",
                                "E_COLI",
                                "family",
                                "Unknown",
                                "ageGroup",
                                "Unknown",
                                "antibiotic",
                                "Ampicillin"));
        Map<String, Object> input =
                Map.of(
                        "demographics",
                        Map.of("age", "42"),
                        "prior_infection",
                        List.of(Map.of("organism", "Escherichia coli", "days_before_order", "4")));
        Map<String, Object> references =
                Map.of(
                        "drugs",
                                Map.of(
                                        "ampicillin",
                                        TaxonomyDrugDto.builder()
                                                .aliasName("ampicillin")
                                                .canonicalName("Ampicillin")
                                                .drugClass("Penicillin")
                                                .build()),
                        "pathogens",
                                Map.of(
                                        "e. coli",
                                        com.aide.ingestion.dto.TaxonomyPathogenDto.builder()
                                                .aliasSpecies("E. coli")
                                                .canonicalSpecies("Escherichia coli")
                                                .genus("Escherichia")
                                                .family("Enterobacteriaceae")
                                                .build()));
        enricher.enrich("CLINICAL", input, List.of(record), references);
        assertEquals("19-64", record.get("ageGroup"));
        assertEquals("Escherichia coli", record.get("organism"));
        assertEquals("Enterobacteriaceae", record.get("family"));
        assertEquals(Boolean.TRUE, record.get("hadPriorSameOrganism"));
        assertEquals(4, record.get("minDaysPriorSameOrganism"));
    }

    @Test
    void normalizesClinicalIntervalAgeIntoSelectedBand() {
        Map<String, Object> record =
                new java.util.LinkedHashMap<>(Map.of("antibiotic", "Ampicillin"));
        enricher.enrich(
                "CLINICAL",
                Map.of("demographics", Map.of("age", "18-24 years")),
                List.of(record),
                Map.of());
        assertEquals("19-64", record.get("ageGroup"));
    }

    @Test
    void normalizesUnknownCaseVariantsAcrossNestedMappedValues() {
        Map<String, Object> result =
                new java.util.LinkedHashMap<>(
                        Map.of(
                                "antibiotic",
                                "Amikacin",
                                "antibioticClass",
                                "UNKNOWN",
                                "interpretation",
                                "S"));
        Map<String, Object> record = new java.util.LinkedHashMap<>();
        record.put("gender", "unknown");
        record.put("results", List.of(result));

        enricher.enrich("SURVEILLANCE", Map.of(), List.of(record), Map.of());

        assertEquals("Unknown", record.get("gender"));
        Map<?, ?> normalizedResult = (Map<?, ?>) ((List<?>) record.get("results")).get(0);
        assertEquals("Unknown", normalizedResult.get("antibioticClass"));
    }

    @Test
    void comparesKnownExposureDrugsUsingTheSameTaxonomyGranularity() {
        Map<String, Object> record =
                new java.util.LinkedHashMap<>(Map.of("antibiotic", "Ampicillin"));
        Map<String, Object> input =
                Map.of(
                        "prior_abx",
                        List.of(
                                Map.of(
                                        "medication_name",
                                        "Amoxicillin",
                                        "antibiotic_class",
                                        "Beta Lactam",
                                        "time_to_culturetime",
                                        "4")));
        Map<String, Object> references =
                Map.of(
                        "drugs",
                        Map.of(
                                "ampicillin",
                                        TaxonomyDrugDto.builder()
                                                .canonicalName("Ampicillin")
                                                .drugClass("Penicillin")
                                                .build(),
                                "amoxicillin",
                                        TaxonomyDrugDto.builder()
                                                .canonicalName("Amoxicillin")
                                                .drugClass("Penicillin")
                                                .build()));
        enricher.enrich("CLINICAL", input, List.of(record), references);
        assertTrue((Boolean) record.get("hadSameClassExposure"));
        assertEquals(4, record.get("minDaysSameClass"));
    }

    @Test
    void retainsSuppliedExposureClassWhenTaxonomyClassIsUnknown() {
        Map<String, Object> record = new java.util.LinkedHashMap<>(
                Map.of("antibiotic", "Ampicillin", "antibioticClass", "Penicillin"));
        Map<String, Object> input = Map.of("prior_abx", List.of(Map.of(
                "medication_name", "Amoxicillin", "antibiotic_class", "Penicillin", "days", "2.4")));
        Map<String, Object> references = Map.of("drugs", Map.of(
                "amoxicillin", TaxonomyDrugDto.builder()
                        .canonicalName("Amoxicillin")
                        .drugClass("Unknown")
                        .build()));

        enricher.enrich("CLINICAL", input, List.of(record), references);

        assertEquals(Boolean.TRUE, record.get("hadSameClassExposure"));
        assertEquals(3, record.get("minDaysSameClass"));
    }

    @Test
    void mapsSourcePriorOrganismAliasesAndRoundsFractionalTimingUpToWholeDays() {
        Map<String, Object> record =
                new java.util.LinkedHashMap<>(
                        Map.of("organism", "Escherichia coli", "antibiotic", "Ampicillin"));
        Map<String, Object> input =
                Map.of(
                        "prior_infection",
                        List.of(
                                Map.of(
                                        "prior_org",
                                        "Escherichia coli",
                                        "prior_org_days_to_culture",
                                        "0.2"),
                                Map.of(
                                        "prior_org",
                                        "Klebsiella pneumoniae",
                                        "prior_org_days_to_culture",
                                        "2.1")));

        enricher.enrich("CLINICAL", input, List.of(record), genusReferences());

        assertEquals(Boolean.TRUE, record.get("hadPriorSameOrganism"));
        assertEquals(1, record.get("minDaysPriorSameOrganism"));
        assertEquals(Boolean.TRUE, record.get("hadPriorDiffOrganism"));
        assertEquals(3, record.get("minDaysPriorDiffOrganism"));
    }

    @Test
    void derivesEncounterAndPreliminaryMetadataFromSemanticallyNamedSourceColumns() {
        Map<String, Object> record =
                new java.util.LinkedHashMap<>(
                        Map.of("organism", "Escherichia coli", "antibiotic", "Ampicillin"));
        Map<String, Object> input =
                Map.of(
                        "cohort",
                        Map.of(
                                "order_time_jittered_utc_shifted", "2024-02-03T10:15:00Z",
                                "ast_result_time", "2024-02-03T11:00:00Z",
                                "prelim_AST", "X"));

        enricher.enrich("CLINICAL", input, List.of(record), Map.of());

        assertEquals("2024-02-03T10:15Z", record.get("ageObservedAt"));
        assertEquals("2024-02-03T11:00Z", record.get("resultObservedAt"));
        assertEquals(Boolean.TRUE, record.get("resultIsPreliminary"));
    }

    @Test
    void acceptsEquivalentSqlStyleEncounterTimestamps() {
        Map<String, Object> record = new java.util.LinkedHashMap<>(Map.of("ageGroup", "65+"));
        enricher.enrich(
                "CLINICAL",
                Map.of("cohort", Map.of("order_time", "2023-01-19 11:36:00+00:00")),
                List.of(record),
                Map.of());
        assertEquals("2023-01-19T11:36Z", record.get("ageObservedAt"));
    }

    @Test
    void removesMicOnlyResultsAndNormalizesUnknownAstValues() {
        Map<String, Object> ast =
                new java.util.LinkedHashMap<>(
                        Map.of("antibiotic", "Amikacin", "interpretation", "SDD"));
        Map<String, Object> micOnly = Map.of("antibiotic", "Cefepime", "mic", ">32");
        Map<String, Object> record =
                new java.util.LinkedHashMap<>(Map.of("results", List.of(ast, micOnly)));

        enricher.enrich("SURVEILLANCE", Map.of(), List.of(record), Map.of());

        List<?> retained = (List<?>) record.get("results");
        assertEquals(1, retained.size());
        assertEquals("SUSCEPTIBLE", ((Map<?, ?>) retained.get(0)).get("interpretation"));
    }

    @Test
    void removesGenusPunctuationWithoutChangingOrganismDescriptions() {
        for (String domain : List.of("SURVEILLANCE", "CLINICAL")) {
            for (String genus : List.of("Providencia", "Streptococcus", "Citrobacter")) {
                String species = genus + ", non-speciated";
                Map<String, Object> record =
                        new java.util.LinkedHashMap<>(
                                Map.of(
                                        "species",
                                        species,
                                        "organism",
                                        species,
                                        "genus",
                                        genus + ", "));
                enricher.enrich(domain, Map.of(), List.of(record), Map.of());
                assertEquals(genus, record.get("genus"));
                assertEquals(species, record.get("species"));
                assertEquals(species, record.get("organism"));
            }
        }
    }

    @Test
    void comparesGenusLabelsWithSpeciesAndReplacesGeneratedSpeciesFlags() {
        Map<String, Object> record =
                new java.util.LinkedHashMap<>(
                        Map.of(
                                "organism",
                                "Escherichia coli",
                                "hadPriorDiffOrganism",
                                true,
                                "minDaysPriorDiffOrganism",
                                1));
        var input =
                Map.<String, Object>of(
                        "prior_infection",
                        List.of(
                                Map.of("prior_organism", "ESCHERICHIA", "days", 5),
                                Map.of("prior_organism", "Escherichia albertii", "days", 2),
                                Map.of("prior_organism", "Klebsiella", "days", 9),
                                Map.of("prior_organism", "Unknown", "days", 1),
                                Map.of("prior_organism", "unclassified group", "days", 1)));
        enricher.enrich("CLINICAL", input, List.of(record), genusReferences());
        assertEquals(Boolean.TRUE, record.get("hadPriorSameOrganism"));
        assertEquals(2, record.get("minDaysPriorSameOrganism"));
        assertEquals(Boolean.TRUE, record.get("hadPriorDiffOrganism"));
        assertEquals(9, record.get("minDaysPriorDiffOrganism"));
    }

    @Test
    void unmatchedGenusAndEmptyHistoryDoNotProduceExposure() {
        for (String organism : List.of("Escherichia coli", "unclassified group")) {
            Map<String, Object> record =
                    new java.util.LinkedHashMap<>(
                            Map.of(
                                    "organism",
                                    organism,
                                    "hadPriorSameOrganism",
                                    true,
                                    "minDaysPriorSameOrganism",
                                    1));
            enricher.enrich(
                    "CLINICAL",
                    Map.of("prior_infection", List.of()),
                    List.of(record),
                    genusReferences());
            assertEquals(Boolean.FALSE, record.get("hadPriorSameOrganism"));
            assertEquals(null, record.get("minDaysPriorSameOrganism"));
        }
    }

    @Test
    void enrichesJoinedWardAndDemographicsFromCompanionTables() {
        Map<String, Object> record =
                new java.util.LinkedHashMap<>(
                        Map.of(
                                "cultureOrderId", "ORD-1",
                                "patientId", "PAT-1",
                                "organism", "Escherichia coli",
                                "antibiotic", "Ampicillin",
                                "susceptibility", "SUSCEPTIBLE"));
        Map<String, Object> input =
                Map.of(
                        "ward", Map.of("hosp_ward_OP", "1", "hosp_ward_IP", "0"),
                        "demographics", Map.of("gender", "m", "patientAge", 45));

        enricher.enrich("CLINICAL", input, List.of(record), Map.of());

        assertEquals("OP", record.get("ward"));
        assertEquals("MALE", record.get("gender"));
    }

    @Test
    void doesNotOverwriteExistingWardOrDemographicsIfAlreadySet() {
        Map<String, Object> record =
                new java.util.LinkedHashMap<>(
                        Map.of(
                                "cultureOrderId", "ORD-1",
                                "patientId", "PAT-1",
                                "ward", "ICU",
                                "gender", "FEMALE",
                                "organism", "Escherichia coli",
                                "antibiotic", "Ampicillin",
                                "susceptibility", "SUSCEPTIBLE"));
        Map<String, Object> input =
                Map.of(
                        "ward", Map.of("hosp_ward_OP", "1"),
                        "demographics", Map.of("gender", "m"));

        enricher.enrich("CLINICAL", input, List.of(record), Map.of());

        assertEquals("ICU", record.get("ward"));
        assertEquals("FEMALE", record.get("gender"));
    }

    private static Map<String, Object> genusReferences() {
        return Map.of(
                "pathogens",
                Map.of(
                        "e. coli",
                                com.aide.ingestion.dto.TaxonomyPathogenDto.builder()
                                        .aliasSpecies("E. coli")
                                        .canonicalSpecies("Escherichia coli")
                                        .genus("Escherichia")
                                        .build(),
                        "klebsiella pneumoniae",
                                com.aide.ingestion.dto.TaxonomyPathogenDto.builder()
                                        .canonicalSpecies("Klebsiella pneumoniae")
                                        .genus("Klebsiella")
                                        .build()));
    }
}
