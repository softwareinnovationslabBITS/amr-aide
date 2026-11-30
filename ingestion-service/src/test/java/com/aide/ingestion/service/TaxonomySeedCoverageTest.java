package com.aide.ingestion.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

class TaxonomySeedCoverageTest {
    private Map<String, List<String>> rows(String resource) throws Exception {
        try (var stream = getClass().getResourceAsStream("/sql/seeds/" + resource)) {
            assertNotNull(stream);
            var matcher = Pattern.compile("\\('([^']+)', '([^']+)', '([^']+)', '([^']+)'\\)")
                    .matcher(new String(stream.readAllBytes(), StandardCharsets.UTF_8));
            Map<String, List<String>> result = new HashMap<>();
            while (matcher.find()) {
                assertNull(result.put(matcher.group(1), List.of(matcher.group(2), matcher.group(3), matcher.group(4))),
                        "Duplicate SQL alias: " + matcher.group(1));
            }
            assertFalse(result.isEmpty());
            return result;
        }
    }

    private String key(String text) {
        return text.trim().toLowerCase(Locale.ROOT).replaceAll("[_/\\\\-]+", " ").replaceAll("\\s+", " ");
    }

    @Test
    void everyLegacyInputHasAnExplicitDatabaseMapping() throws Exception {
        var drugs = rows("drug-taxonomy.sql");
        var organisms = rows("organism-taxonomy.sql");
        Map<String, List<String>> inputs;
        try (var stream = getClass().getResourceAsStream("/taxonomy/legacy-input-coverage.json")) {
            assertNotNull(stream);
            inputs = new ObjectMapper().readValue(stream, new TypeReference<>() {});
        }
        for (var group : inputs.entrySet()) {
            Map<String, List<String>> index = new HashMap<>();
            var source = group.getKey().startsWith("organism_") ? organisms : drugs;
            source.forEach((alias, values) -> {
                index.put(key(alias), values);
                index.putIfAbsent(key(values.get(0)), values);
            });
            for (String input : group.getValue()) {
                assertTrue(index.containsKey(key(input)), group.getKey() + ": " + input);
            }
        }
    }

    @Test
    void normalizedAliasesAndCanonicalDrugMetadataDoNotConflict() throws Exception {
        for (String resource : List.of("drug-taxonomy.sql", "organism-taxonomy.sql")) {
            Map<String, List<String>> normalized = new HashMap<>();
            Map<String, List<String>> canonical = new HashMap<>();
            for (var row : rows(resource).entrySet()) {
                var previous = normalized.putIfAbsent(key(row.getKey()), row.getValue());
                if (previous != null) assertEquals(previous, row.getValue(), "Conflicting normalized alias: " + row.getKey());
                if (resource.startsWith("drug")) {
                    var metadata = row.getValue().subList(1, 3);
                    var old = canonical.putIfAbsent(key(row.getValue().get(0)), metadata);
                    if (old != null) assertEquals(old, metadata, "Conflicting canonical drug: " + row.getKey());
                }
            }
        }
    }

    @Test
    void distinctDrugsAreNotCollapsedIntoRelatedMolecules() throws Exception {
        var drugs = rows("drug-taxonomy.sql");
        assertEquals("Amoxicillin", drugs.get("amoxicillin").get(0));
        assertEquals("Amoxicillin-clavulanate", drugs.get("augmentin").get(0));
        assertEquals("Ofloxacin", drugs.get("ofloxacin").get(0));
        assertEquals("Gatifloxacin", drugs.get("gatifloxacin").get(0));
        assertEquals("Dicloxacillin", drugs.get("dicloxacillin").get(0));
        assertEquals("Cefadroxil", drugs.get("cefadroxil").get(0));
    }
    @Test
    void geneAliasesAreUniqueAndDoNotConflictAfterNormalization() throws Exception {
        try (var stream = getClass().getResourceAsStream("/sql/seeds/gene-taxonomy.sql")) {
            assertNotNull(stream);
            var matcher = Pattern.compile("\\('([^']+)', '([^']+)', '([^']+)'\\)")
                    .matcher(new String(stream.readAllBytes(), StandardCharsets.UTF_8));
            Map<String, List<String>> aliases = new HashMap<>();
            Map<String, List<String>> normalized = new HashMap<>();
            while (matcher.find()) {
                var metadata = List.of(matcher.group(2), matcher.group(3));
                assertNull(aliases.put(matcher.group(1), metadata), "Duplicate gene alias");
                var old = normalized.putIfAbsent(key(matcher.group(1)), metadata);
                if (old != null) assertEquals(old, metadata, "Conflicting gene alias");
            }
            assertFalse(aliases.isEmpty());
        }
    }
}
