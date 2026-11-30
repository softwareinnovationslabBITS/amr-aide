package com.analytical.ehr.service;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class EhrFactKeyTest {
    @Test
    void sameCultureInDifferentPatientsHasDifferentIdentity() {
        assertNotEquals(EhrFactKey.of("patient-a", "culture", "E coli", "Ampicillin"),
                EhrFactKey.of("patient-b", "culture", "E coli", "Ampicillin"));
    }

    @Test
    void categoricalCaseAndWhitespaceDoNotChangeIdentity() {
        assertEquals(EhrFactKey.of("patient", "culture", "E coli", "Ampicillin"),
                EhrFactKey.of(" patient ", " culture ", " E COLI ", " AMPICILLIN "));
    }

    @Test
    void identifierCaseRemainsSignificant() {
        assertNotEquals(EhrFactKey.of("patient-A", "culture", "E coli", "Ampicillin"),
                EhrFactKey.of("patient-a", "culture", "E coli", "Ampicillin"));
    }
}
