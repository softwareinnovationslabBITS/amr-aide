package com.analytical.amr.util;

/**
 * Central constants for AMR CSV ingestion and control-flow handling.
 */
public final class AmrIngestionConstants {
    private AmrIngestionConstants() {
    }

    public static final class ParserConfigKeys {
        public static final String METADATA_END_COLUMN_INDEX = "metadataEndColumnIndex";
        public static final String ANTIBIOTIC_START_COLUMN_INDEX = "antibioticStartColumnIndex";
        public static final String INTERPRETATION_START_COLUMN_INDEX = "interpretationStartColumnIndex";
        public static final String LAYOUT_MODE = "layoutMode";
        public static final String HAS_GENETIC_INFORMATION = "hasGeneticInformation";
        public static final String GENETIC_START_COLUMN_INDEX = "geneticStartColumnIndex";
        public static final String FIELD_MAPPINGS = "fieldMappings";

        private ParserConfigKeys() {
        }
    }

    public static final class LayoutMode {
        public static final String PAIRWISE_ADJACENT = "PAIRWISE_ADJACENT";
        public static final String GROUPED_BLOCKS = "GROUPED_BLOCKS";

        private LayoutMode() {
        }
    }

    public static final class ControlAction {
        public static final String PAUSE = "PAUSE";
        public static final String CANCEL = "CANCEL";
        public static final String DELETE = "DELETE";
        public static final String RESUME = "RESUME";
        public static final String ACTIVATE = "ACTIVATE";
        public static final String DEACTIVATE = "DEACTIVATE";
        public static final String DELIMITER = "::";
        public static final String DEFAULT_REQUESTED_BY = "system";

        private ControlAction() {
        }
    }

    public static final class ProgressStatus {
        public static final String RUNNING = "Running";
        public static final String REFRESHING = "Refreshing";
        public static final String PAUSED = "Paused";
        public static final String FAILED = "Failed";
        public static final String PROCESSED = "Processed";
        public static final String CANCELLED = "Cancelled";
        public static final String DELETED = "Deleted";

        private ProgressStatus() {
        }
    }

    public static final class RedisKeys {
        public static final String JOB_SKIP_KEY_PREFIX = "amr:job:skip:";
        public static final String JOB_TOTAL_ROWS_KEY_PREFIX = "amr:job:totalRows:";
        public static final String JOB_CONTROL_KEY_PREFIX = "amr:job:control:";
        public static final String JOB_CONTROL_DEDUPE_PREFIX = "amr:job:control:dedupe:";
        public static final String JOB_ACTIVATION_TS_KEY_PREFIX = "amr:job:activationTs:";

        private RedisKeys() {
        }
    }

    public static final class Progress {
        public static int CHECKPOINT_INTERVAL_ROWS;

        private Progress() {
        }
    }

    public static final class Parsing {
        public static final String RESUME_EPOCH_MS_KEY = "__resumeEpochMs";
        public static final String UPLOAD_CONTROL_INTERRUPT_PREFIX = "UPLOAD_CONTROL_INTERRUPT:";
        public static final String INTERPRETATION_SUFFIX = "_i";
        public static final String INTERPRETATION_S = "s";
        public static final String INTERPRETATION_I = "i";
        public static final String INTERPRETATION_R = "r";
        public static final String INTERPRETATION_SUS = "sus";
        public static final String INTERPRETATION_INT = "int";
        public static final String INTERPRETATION_RES = "res";
        public static final String GENE_NEG = "NEG";
        public static final String YEAR_PLACEHOLDER = "-";
        public static final String MIC_NORMALIZE_REGEX = "(?i)ND|\\s|mg/l|ug/ml|\\u00b5g/ml";
        public static int COUNTRY_LOOKUP_CACHE_MAX_ENTRIES;
        public static int STATE_LOOKUP_CACHE_MAX_ENTRIES;
        public static int PATHOGEN_LOOKUP_CACHE_MAX_ENTRIES;
        public static int PHENOTYPE_LOOKUP_CACHE_MAX_ENTRIES;
        public static int AGE_GROUP_LOOKUP_CACHE_MAX_ENTRIES;
        public static int SPECIALTY_LOOKUP_CACHE_MAX_ENTRIES;
        public static int SOURCE_LOOKUP_CACHE_MAX_ENTRIES;
        public static int DRUG_LOOKUP_CACHE_MAX_ENTRIES;
        public static int GENE_LOOKUP_CACHE_MAX_ENTRIES;

        private Parsing() {
        }
    }
}
