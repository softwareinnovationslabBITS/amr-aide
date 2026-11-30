package com.analytical.ehr.service;

/**
 * Lightweight demographics container used during cohort ingestion.
 */
final class EhrDemographicsData {
    final String ageGroup;
    final String gender;

    EhrDemographicsData(String ageGroup, String gender) {
        this.ageGroup = ageGroup;
        this.gender = gender;
    }
}
