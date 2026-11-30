package com.analytical.ehr.taxonomy;

import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class TaxonomySnapshotTest {
    @Test
    void resolvesDatabaseAliasesWithoutConfusingAmoxicillinAndCombinationDrugs() {
        var snapshot = new TaxonomySnapshot(List.of(
                Map.of("aliasName", "amoxicillin", "canonicalName", "Amoxicillin", "drugClass", "Penicillin", "awareCategory", "Access"),
                Map.of("aliasName", "augmentin", "canonicalName", "Amoxicillin-clavulanate", "drugClass", "Combination", "awareCategory", "Access")), List.of());
        assertEquals("Amoxicillin", snapshot.drug(" AMOXICILLIN ").name());
        assertEquals("Amoxicillin-clavulanate", snapshot.drug("Augmentin").name());
        assertEquals("Combination", snapshot.drug("Amoxicillin/clavulanate").drugClass());
    }

    @Test
    void usesEditableSpeciesAndGenusRowsWithoutAnEmbeddedFamilyDictionary() {
        var snapshot = new TaxonomySnapshot(List.of(), List.of(
                Map.of("aliasSpecies", "e. coli", "canonicalSpecies", "Escherichia coli", "genus", "Escherichia", "family", "Edited family"),
                Map.of("aliasSpecies", "escherichia", "canonicalSpecies", "Escherichia", "genus", "Escherichia", "family", "Genus family")));
        assertEquals("Escherichia coli", snapshot.pathogen("E. coli").species());
        assertEquals("Edited family", snapshot.pathogen("Escherichia coli").family());
        assertEquals("Genus family", snapshot.pathogen("Escherichia albertii").family());
        assertEquals("Unknown", snapshot.pathogen("Unregistered species").family());
        assertEquals("Unregistered drug", snapshot.drug("Unregistered drug").name());
        assertEquals("Unknown", snapshot.drug("Unregistered drug").drugClass());
    }
    @Test
    void derivesGenusWithoutTrailingSourcePunctuation() {
        var snapshot = new TaxonomySnapshot(List.of(), List.of());
        assertEquals("Providencia", snapshot.pathogen(" Providencia, non-speciated ").genus());
        assertEquals("Streptococcus", snapshot.pathogen("Streptococcus, Beta Hemolytic").genus());
        assertEquals("Citrobacter", snapshot.pathogen("Citrobacter, non-speciated").genus());
        assertEquals("Unknown", snapshot.pathogen(null).family());
    }
    @Test
    void handlesSourceQualifiersUsingDatabaseAliases() {
        var snapshot = new TaxonomySnapshot(
                List.of(Map.of("aliasName", "ampicillin", "canonicalName", "Ampicillin", "drugClass", "Penicillin", "awareCategory", "Access")),
                List.of(Map.of("aliasSpecies", "gram", "canonicalSpecies", "Unknown", "genus", "Unknown", "family", "Unknown"),
                        Map.of("aliasSpecies", "escherichia", "canonicalSpecies", "Escherichia", "genus", "Escherichia", "family", "Editable family")));
        assertEquals("Ampicillin", snapshot.drug("Ampicillin (sodium)").name());
        assertEquals("Escherichia", snapshot.pathogen("Gram negative Escherichia coli").genus());
        assertEquals("Editable family", snapshot.pathogen("Gram negative Escherichia coli").family());
        assertEquals("Unknown", snapshot.pathogen("Gram").genus());
    }
    @Test
    void preservesSuppliedMetadataForUnregisteredNames() {
        var snapshot = new TaxonomySnapshot(List.of(), List.of(
                Map.of("aliasSpecies", "enterobacterales", "canonicalSpecies", "Enterobacterales", "genus", "Unknown", "family", "Enterobacteriaceae")));
        var drug = snapshot.drug("Unregistered drug", "Source class", "Source category");
        assertEquals("Source class", drug.drugClass());
        assertEquals("Source category", drug.aware());
        var organism = snapshot.pathogen("Unregistered species", "Sourcegenus", "Source family");
        assertEquals("Sourcegenus", organism.genus());
        assertEquals("Source family", organism.family());
        assertEquals("Enterobacteriaceae", snapshot.pathogen("Unregistered species", null, "Enterobacterales").family());
        assertEquals("Newgenus", snapshot.pathogen("zzzNewgenus species").genus());
    }
}
