package com.analytical.ehr.entity;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class WardTypeTest {
    @Test
    void acceptsCanonicalCodesWithoutChangingTheirMeaning() {
        assertEquals(WardType.IP, WardType.fromCanonical(" ip "));
        assertEquals(WardType.ICU, WardType.fromCanonical("ICU"));
    }

    @Test
    void doesNotMistakeTheLettersInGeneralForEmergencyCare() {
        assertNull(WardType.fromCanonical("General inpatient ward"));
        assertNull(WardType.fromCanonical("Other"));
    }

    @Test
    void missingCareSettingRemainsUnknown() {
        assertNull(WardType.fromCanonical(null));
        assertNull(WardType.fromCanonical(" "));
    }
}
