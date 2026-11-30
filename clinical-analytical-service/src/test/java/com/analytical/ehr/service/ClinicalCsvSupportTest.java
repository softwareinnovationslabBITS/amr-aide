package com.analytical.ehr.service;

import java.io.StringReader;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ClinicalCsvSupportTest {
    @Test
    void normalizesSourceIntervalsToReportingBands() {
        assertEquals("19-64", ClinicalCsvSupport.normalizeAge("18-24 years"));
        assertEquals("65+", ClinicalCsvSupport.normalizeAge("65-74 years"));
        assertNull(ClinicalCsvSupport.normalizeAge("Unknown"));
    }

    @Test
    void doesNotInventMeaningForNumericGenderCodes() {
        assertNull(ClinicalCsvSupport.parseGender("0"));
        assertNull(ClinicalCsvSupport.parseGender("1"));
        assertEquals("female", ClinicalCsvSupport.parseGender("F"));
    }

    @Test
    void parsesEquivalentEncounterTimestampRepresentations() throws Exception {
        try (var csv = ClinicalCsvSupport.csvParser(new StringReader("order_time\n2023-01-19 11:36:00+00:00\n"))) {
            assertEquals(OffsetDateTime.parse("2023-01-19T11:36Z"),
                    ClinicalCsvSupport.sourceEventTime(csv.iterator().next()));
        }
    }
}
