package com.analytical.ehr.repository;

/**
 * Projection over mv_ehr_antibiogram_fact rows used for antibiogram aggregation.
 */
public interface AntibiogramFactViewRow {
    String getOrganismName();

    String getAntibioticName();

    String getAntibioticClass();

    String getCultureOrderId();

    String getSusceptibility();
}
