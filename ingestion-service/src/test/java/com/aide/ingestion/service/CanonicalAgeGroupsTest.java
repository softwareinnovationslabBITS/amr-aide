package com.aide.ingestion.service;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CanonicalAgeGroupsTest {
    @Test
    void surveillanceUsesFixedCategoriesAndRejectsUnknownText() {
        assertEquals("0 to 2 Years", CanonicalAgeGroups.surveillance("infant"));
        assertEquals("13 to 18 Years", CanonicalAgeGroups.surveillance("13 to 18 Years"));
        assertEquals("85+ Years", CanonicalAgeGroups.surveillance("85 and Over"));
        assertNull(CanonicalAgeGroups.surveillance("age not reported"));
    }

    @Test
    void clinicalIntervalsUseTheApprovedBroadBins() {
        assertEquals("0-18", CanonicalAgeGroups.clinical("13-18 years", null));
        assertEquals("19-64", CanonicalAgeGroups.clinical("18-24 years", null));
        assertEquals("65+", CanonicalAgeGroups.clinical("above 90", null));
    }
}
