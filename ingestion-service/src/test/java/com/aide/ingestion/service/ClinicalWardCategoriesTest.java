package com.aide.ingestion.service;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

import java.util.Map;

class ClinicalWardCategoriesTest {
    @Test
    void explicitCareSettingTakesPrecedenceOverFreeTextLocation() {
        assertEquals(
                "IP",
                ClinicalWardCategories.unambiguous(
                        Map.of("setting", "Inpatient", "location", "General ward")));
        assertEquals("ICU", ClinicalWardCategories.parse("Intensive care"));
        assertNull(ClinicalWardCategories.parse("General Inpatient Ward 3E"));
    }

    @Test
    void conflictingCategoriesRemainUnresolved() {
        assertNull(ClinicalWardCategories.unambiguous(Map.of("first", "OP", "second", "ICU")));
    }
}
