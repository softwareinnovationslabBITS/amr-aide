package com.analytical.amr.config;

import com.analytical.amr.util.AmrIngestionConstants;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;

@Configuration
public class AmrIngestionSizingConfig {

    @Value("${SURVEILLANCE_CHECKPOINT_INTERVAL_ROWS:1000}")
    private int checkpointIntervalRows;

    @Value("${SURVEILLANCE_COUNTRY_LOOKUP_CACHE_MAX_ENTRIES:5000}")
    private int countryLookupCacheMaxEntries;

    @Value("${SURVEILLANCE_STATE_LOOKUP_CACHE_MAX_ENTRIES:25000}")
    private int stateLookupCacheMaxEntries;

    @Value("${SURVEILLANCE_PATHOGEN_LOOKUP_CACHE_MAX_ENTRIES:50000}")
    private int pathogenLookupCacheMaxEntries;

    @Value("${SURVEILLANCE_PHENOTYPE_LOOKUP_CACHE_MAX_ENTRIES:10000}")
    private int phenotypeLookupCacheMaxEntries;

    @Value("${SURVEILLANCE_AGE_GROUP_LOOKUP_CACHE_MAX_ENTRIES:5000}")
    private int ageGroupLookupCacheMaxEntries;

    @Value("${SURVEILLANCE_SPECIALTY_LOOKUP_CACHE_MAX_ENTRIES:10000}")
    private int specialtyLookupCacheMaxEntries;

    @Value("${SURVEILLANCE_SOURCE_LOOKUP_CACHE_MAX_ENTRIES:10000}")
    private int sourceLookupCacheMaxEntries;

    @Value("${SURVEILLANCE_DRUG_LOOKUP_CACHE_MAX_ENTRIES:50000}")
    private int drugLookupCacheMaxEntries;

    @Value("${SURVEILLANCE_GENE_LOOKUP_CACHE_MAX_ENTRIES:50000}")
    private int geneLookupCacheMaxEntries;

    @PostConstruct
    void applySizing() {
        AmrIngestionConstants.Progress.CHECKPOINT_INTERVAL_ROWS = checkpointIntervalRows;
        AmrIngestionConstants.Parsing.COUNTRY_LOOKUP_CACHE_MAX_ENTRIES = countryLookupCacheMaxEntries;
        AmrIngestionConstants.Parsing.STATE_LOOKUP_CACHE_MAX_ENTRIES = stateLookupCacheMaxEntries;
        AmrIngestionConstants.Parsing.PATHOGEN_LOOKUP_CACHE_MAX_ENTRIES = pathogenLookupCacheMaxEntries;
        AmrIngestionConstants.Parsing.PHENOTYPE_LOOKUP_CACHE_MAX_ENTRIES = phenotypeLookupCacheMaxEntries;
        AmrIngestionConstants.Parsing.AGE_GROUP_LOOKUP_CACHE_MAX_ENTRIES = ageGroupLookupCacheMaxEntries;
        AmrIngestionConstants.Parsing.SPECIALTY_LOOKUP_CACHE_MAX_ENTRIES = specialtyLookupCacheMaxEntries;
        AmrIngestionConstants.Parsing.SOURCE_LOOKUP_CACHE_MAX_ENTRIES = sourceLookupCacheMaxEntries;
        AmrIngestionConstants.Parsing.DRUG_LOOKUP_CACHE_MAX_ENTRIES = drugLookupCacheMaxEntries;
        AmrIngestionConstants.Parsing.GENE_LOOKUP_CACHE_MAX_ENTRIES = geneLookupCacheMaxEntries;
    }
}