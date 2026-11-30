package com.analytical.ehr.util;

/**
 * Shared constants used by EHR ingestion, progress, and control workflows.
 *
 * @author vishrut.bhushan
 */
public final class EhrIngestionConstants {
    /**
     * Prevents utility class instantiation.
     */
    private EhrIngestionConstants() {
    }

    /**
     * Upload control actions consumed from the control queue.
     */
    public static final class ControlAction {
        public static final String PAUSE = "PAUSE";
        public static final String RESUME = "RESUME";
        public static final String CANCEL = "CANCEL";
        public static final String DELETE = "DELETE";
        public static final String ACTIVATE = "ACTIVATE";
        public static final String DEACTIVATE = "DEACTIVATE";
        public static final String DELIMITER = "::";
        public static final String DEFAULT_REQUESTED_BY = "system";

        /**
         * Prevents utility class instantiation.
         */
        private ControlAction() {
        }
    }

    /**
     * Progress statuses published to ingestion-service.
     */
    public static final class ProgressStatus {
        public static final String UNZIPPING = "Unzipping";
        public static final String RUNNING = "Running";
        public static final String PAUSED = "Paused";
        public static final String FAILED = "Failed";
        public static final String PROCESSED = "Processed";
        public static final String CANCELLED = "Cancelled";
        public static final String DELETED = "Deleted";

        /**
         * Prevents utility class instantiation.
         */
        private ProgressStatus() {
        }
    }

    /**
     * Redis key prefixes used for EHR ingestion checkpoints.
     */
    public static final class RedisKeys {
        public static final String JOB_SKIP_KEY_PREFIX = "ehr:job:skip:";
        public static final String JOB_TOTAL_ROWS_KEY_PREFIX = "ehr:job:totalRows:";
        public static final String JOB_FILE_PROGRESS_KEY_PREFIX = "ehr:job:fileProgress:";
        public static final String JOB_CONTROL_KEY_PREFIX = "ehr:job:control:";
        public static final String JOB_CONTROL_DEDUPE_PREFIX = "ehr:job:control:dedupe:";
        public static final String JOB_ACTIVATION_TS_KEY_PREFIX = "ehr:job:activationTs:";

        /**
         * Prevents utility class instantiation.
         */
        private RedisKeys() {
        }
    }

    /**
     * CSV parsing and ingestion constants.
     */
    public static final class Parsing {
        public static int BATCH_SIZE;
        public static int ANTIBIOTIC_LOOKUP_CACHE_MAX_ENTRIES;
        public static int PATIENT_LOOKUP_CACHE_MAX_ENTRIES;
        public static int PATIENT_PERSISTED_CACHE_MAX_ENTRIES;
        public static int ORGANISM_LOOKUP_CACHE_MAX_ENTRIES;
        public static int ANTIBIOTIC_DIM_LOOKUP_CACHE_MAX_ENTRIES;
        public static final String RESUME_EPOCH_MS_KEY = "__resumeEpochMs";

        public static final String FILE_COHORT = "microbiology_cultures_cohort.csv";
        public static final String FILE_DEMOGRAPHICS = "microbiology_cultures_demographics.csv";
        public static final String FILE_WARD = "microbiology_cultures_ward_info.csv";
        public static final String FILE_RESISTANCE = "microbiology_cultures_microbial_resistance.csv";
        public static final String FILE_EXPOSURE = "microbiology_cultures_antibiotic_class_exposure.csv";
        public static final String FILE_PRIOR = "microbiology_culture_prior_infecting_organism.csv";

        /**
         * Prevents utility class instantiation.
         */
        private Parsing() {
        }
    }
}
