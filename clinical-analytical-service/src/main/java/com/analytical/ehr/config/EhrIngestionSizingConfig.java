package com.analytical.ehr.config;

import com.analytical.ehr.util.EhrIngestionConstants;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;

@Configuration
public class EhrIngestionSizingConfig {

    @Value("${CLINICAL_BATCH_SIZE:1000}")
    private int batchSize;

    @Value("${CLINICAL_ANTIBIOTIC_LOOKUP_CACHE_MAX_ENTRIES:25000}")
    private int antibioticLookupCacheMaxEntries;

    @Value("${CLINICAL_PATIENT_LOOKUP_CACHE_MAX_ENTRIES:250000}")
    private int patientLookupCacheMaxEntries;

    @Value("${CLINICAL_PATIENT_PERSISTED_CACHE_MAX_ENTRIES:250000}")
    private int patientPersistedCacheMaxEntries;

    @Value("${CLINICAL_ORGANISM_LOOKUP_CACHE_MAX_ENTRIES:20000}")
    private int organismLookupCacheMaxEntries;

    @Value("${CLINICAL_ANTIBIOTIC_DIM_LOOKUP_CACHE_MAX_ENTRIES:20000}")
    private int antibioticDimLookupCacheMaxEntries;

    @PostConstruct
    void applySizing() {
        EhrIngestionConstants.Parsing.BATCH_SIZE = batchSize;
        EhrIngestionConstants.Parsing.ANTIBIOTIC_LOOKUP_CACHE_MAX_ENTRIES = antibioticLookupCacheMaxEntries;
        EhrIngestionConstants.Parsing.PATIENT_LOOKUP_CACHE_MAX_ENTRIES = patientLookupCacheMaxEntries;
        EhrIngestionConstants.Parsing.PATIENT_PERSISTED_CACHE_MAX_ENTRIES = patientPersistedCacheMaxEntries;
        EhrIngestionConstants.Parsing.ORGANISM_LOOKUP_CACHE_MAX_ENTRIES = organismLookupCacheMaxEntries;
        EhrIngestionConstants.Parsing.ANTIBIOTIC_DIM_LOOKUP_CACHE_MAX_ENTRIES = antibioticDimLookupCacheMaxEntries;
    }
}