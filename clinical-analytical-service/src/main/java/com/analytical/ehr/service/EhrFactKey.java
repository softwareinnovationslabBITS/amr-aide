package com.analytical.ehr.service;

import com.analytical.ehr.entity.FactAmr;

import java.util.Locale;

/**
 * Normalized key used to identify one fact record deterministically.
 */
record EhrFactKey(String patientId, String cultureOrderId, String organism, String antibiotic) {

    /**
     * Builds a normalized key from source field values.
     */
    static EhrFactKey of(String patientId, String cultureOrderId, String organism, String antibiotic) {
        return new EhrFactKey(identifier(patientId), identifier(cultureOrderId), normalizePart(organism), normalizePart(antibiotic));
    }

    /**
     * Builds a normalized key from an existing fact entity.
     */
    static EhrFactKey of(FactAmr fact) {
        return of(
                fact.getPatient() == null ? null : fact.getPatient().getPatientId(),
                fact.getCultureOrderId(),
                fact.getOrganism() == null ? null : fact.getOrganism().getOrganismName(),
                fact.getAntibiotic() == null ? null : fact.getAntibiotic().getAntibioticName());
    }

    private static String identifier(String value) {
        return value == null ? "" : value.trim();
    }

    private static String normalizePart(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }
}
