package com.aide.ingestion.dto;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TaxonomyPathogenDtoTest {

    @Test
    void implementsCharSequenceMethodsCorrectly() {
        TaxonomyPathogenDto pathogen = TaxonomyPathogenDto.builder()
                .canonicalSpecies("Escherichia coli")
                .genus("Escherichia")
                .family("Enterobacteriaceae")
                .build();

        assertEquals(16, pathogen.length());
        assertEquals('E', pathogen.charAt(0));
        assertEquals('c', pathogen.charAt(12));
        assertEquals("coli", pathogen.subSequence(12, 16).toString());
        assertEquals("Escherichia coli", pathogen.toString());
    }

    @Test
    void providesStringHelperMethodsForDynamicScripts() {
        TaxonomyPathogenDto pathogen = TaxonomyPathogenDto.builder()
                .canonicalSpecies("Klebsiella pneumoniae")
                .genus("Klebsiella")
                .family("Enterobacteriaceae")
                .build();

        assertEquals("klebsiella pneumoniae", pathogen.toLowerCase());
        assertEquals("KLEBSIELLA PNEUMONIAE", pathogen.toUpperCase());
        assertEquals("Klebsiella pneumoniae", pathogen.trim());
        assertTrue(pathogen.equalsIgnoreCase("klebsiella pneumoniae"));
        assertFalse(pathogen.equalsIgnoreCase("Pseudomonas aeruginosa"));
    }

    @Test
    void handlesNullCanonicalSpeciesGracefully() {
        TaxonomyPathogenDto pathogen = TaxonomyPathogenDto.builder()
                .canonicalSpecies(null)
                .build();

        assertEquals(0, pathogen.length());
        assertEquals("", pathogen.toString());
        assertEquals("", pathogen.toLowerCase());
        assertEquals("", pathogen.toUpperCase());
        assertEquals("", pathogen.trim());
        assertFalse(pathogen.equalsIgnoreCase("Escherichia coli"));
    }

    @Test
    void preservesTaxonomicHierarchyMetadata() {
        TaxonomyPathogenDto pathogen = TaxonomyPathogenDto.builder()
                .id(42L)
                .aliasSpecies("E. coli")
                .canonicalSpecies("Escherichia coli")
                .genus("Escherichia")
                .family("Enterobacteriaceae")
                .build();

        assertEquals(42L, pathogen.getId());
        assertEquals("E. coli", pathogen.getAliasSpecies());
        assertEquals("Escherichia coli", pathogen.getCanonicalSpecies());
        assertEquals("Escherichia", pathogen.getGenus());
        assertEquals("Enterobacteriaceae", pathogen.getFamily());
    }
}
