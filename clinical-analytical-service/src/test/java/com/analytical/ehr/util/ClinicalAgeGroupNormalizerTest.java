package com.analytical.ehr.util;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class ClinicalAgeGroupNormalizerTest {
    @Test
    void normalizesBandsAndPointAgesToTheClinicalReportingGroups() {
        assertEquals("0-18", ClinicalAgeGroupNormalizer.normalize("0-18", null));
        assertEquals("19-64", ClinicalAgeGroupNormalizer.normalize("18-24 years", null));
        assertEquals("65+", ClinicalAgeGroupNormalizer.normalize("above 90", null));
        assertEquals("19-64", ClinicalAgeGroupNormalizer.normalize(null, 42));
    }
}
