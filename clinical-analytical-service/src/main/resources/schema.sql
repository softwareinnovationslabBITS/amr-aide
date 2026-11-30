-- EHR analytical schema definition.
-- Author: prithvish + vishrut.bhushan

-- DIMENSIONS

CREATE TABLE IF NOT EXISTS dim_patient (
    patient_id VARCHAR PRIMARY KEY,   -- anon_id
    age_group VARCHAR,                -- age bins
    age_observed_at TIMESTAMPTZ,
    gender VARCHAR                    -- 'female'/'male'
);

CREATE TABLE IF NOT EXISTS dim_organism (
    organism_id SERIAL PRIMARY KEY,
    organism_name VARCHAR UNIQUE NOT NULL,
    species VARCHAR NOT NULL,
    genus VARCHAR NOT NULL,
    family VARCHAR NOT NULL
);

CREATE TABLE IF NOT EXISTS dim_antibiotic (
    antibiotic_id SERIAL PRIMARY KEY,
    antibiotic_name VARCHAR UNIQUE NOT NULL,
    antibiotic_class VARCHAR,
    aware_classification VARCHAR
);

-- FACT TABLE
-- Grain: (dataset × patient × culture × organism × antibiotic)

CREATE TABLE IF NOT EXISTS fact_amr (
    fact_id BIGSERIAL PRIMARY KEY,

    -- Identifiers
    culture_order_id VARCHAR NOT NULL,
    patient_id VARCHAR NOT NULL REFERENCES dim_patient(patient_id),

    organism_id INT NOT NULL REFERENCES dim_organism(organism_id),
    antibiotic_id INT NOT NULL REFERENCES dim_antibiotic(antibiotic_id),

    -- Culture info
    culture_description VARCHAR,
    ward VARCHAR,

    -- Outcome
    susceptibility VARCHAR,
    result_observed_at TIMESTAMPTZ,
    result_is_preliminary BOOLEAN,
    result_conflict BOOLEAN NOT NULL DEFAULT FALSE,

    -- Resistance timing
    resistant_time_to_culture INT,

    -- Antibiotic exposure (class-level)
    had_same_class_exposure BOOLEAN NOT NULL DEFAULT FALSE,
    min_days_same_class INT,

    had_diff_class_exposure BOOLEAN NOT NULL DEFAULT FALSE,
    min_days_diff_class INT,

    -- Prior infection
    had_prior_same_organism BOOLEAN NOT NULL DEFAULT FALSE,
    min_days_prior_same_organism INT,

    had_prior_diff_organism BOOLEAN NOT NULL DEFAULT FALSE,
    min_days_prior_diff_organism INT,

    -- Query inclusion toggle
    is_active BOOLEAN NOT NULL DEFAULT TRUE,

    -- Ingestion metadata
    site VARCHAR(50) NOT NULL DEFAULT 'STANFORD',
    job_id VARCHAR NOT NULL,
    loaded_by VARCHAR NOT NULL,
    loaded_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    -- One AMR result per (culture, organism, antibiotic)
    CONSTRAINT uq_fact_amr_job_patient_culture_org_abx UNIQUE (job_id, patient_id, culture_order_id, organism_id, antibiotic_id)
);

-- INDEXES

-- Core analytical pattern
CREATE INDEX IF NOT EXISTS idx_fact_org_abx_susc
ON fact_amr (organism_id, antibiotic_id, susceptibility);

-- Culture-level joins / grouping
CREATE INDEX IF NOT EXISTS idx_fact_culture
ON fact_amr (culture_order_id);

-- FK support indexes
CREATE INDEX IF NOT EXISTS idx_fact_patient_id
ON fact_amr (patient_id);

CREATE INDEX IF NOT EXISTS idx_fact_organism_id
ON fact_amr (organism_id);

CREATE INDEX IF NOT EXISTS idx_fact_antibiotic_id
ON fact_amr (antibiotic_id);

-- Ward-based slicing
CREATE INDEX IF NOT EXISTS idx_fact_ward
ON fact_amr (ward);

-- Exposure feature filtering
CREATE INDEX IF NOT EXISTS idx_fact_same_class_exp
ON fact_amr (had_same_class_exposure);

CREATE INDEX IF NOT EXISTS idx_fact_prior_org
ON fact_amr (had_prior_same_organism);

CREATE INDEX IF NOT EXISTS idx_fact_loaded_at
ON fact_amr (loaded_at);

CREATE INDEX IF NOT EXISTS idx_fact_job_id
ON fact_amr (job_id);

CREATE INDEX IF NOT EXISTS idx_fact_job_loaded_at
ON fact_amr (job_id, loaded_at);

CREATE INDEX IF NOT EXISTS idx_fact_is_active
ON fact_amr (is_active);

CREATE INDEX IF NOT EXISTS idx_fact_site
ON fact_amr (site);

-- Dimension lookup speed
CREATE INDEX IF NOT EXISTS idx_org_name
ON dim_organism (organism_name);

CREATE INDEX IF NOT EXISTS idx_abx_name
ON dim_antibiotic (antibiotic_name);

-- MATERIALIZED VIEWS

CREATE MATERIALIZED VIEW IF NOT EXISTS mv_ehr_antibiogram_fact AS
SELECT
    o.organism_name AS organism_name,
    a.antibiotic_name AS antibiotic_name,
    COALESCE(a.antibiotic_class, 'Unclassified') AS antibiotic_class,
    f.culture_order_id AS culture_order_id,
    f.susceptibility::text AS susceptibility
FROM fact_amr f
JOIN dim_organism o ON o.organism_id = f.organism_id
JOIN dim_antibiotic a ON a.antibiotic_id = f.antibiotic_id
WHERE f.is_active = TRUE;

CREATE INDEX IF NOT EXISTS idx_mv_ehr_antibiogram_fact_org_abx
ON mv_ehr_antibiogram_fact (organism_name, antibiotic_name);

CREATE INDEX IF NOT EXISTS idx_mv_ehr_antibiogram_fact_culture
ON mv_ehr_antibiogram_fact (culture_order_id);

CREATE MATERIALIZED VIEW IF NOT EXISTS mv_ehr_scatter_day_summary AS
SELECT
	day_value,
	exposure_group,
	exposure_type,
	COUNT(*) AS total_count,
	SUM(CASE WHEN susceptibility = 'Resistant' THEN 1 ELSE 0 END) AS resistant_count
FROM (
	SELECT
		f.min_days_same_class AS day_value,
		'antibiotic' AS exposure_group,
		'same' AS exposure_type,
		f.susceptibility AS susceptibility
	FROM fact_amr f
	WHERE f.is_active = TRUE
            AND f.had_same_class_exposure = TRUE
            AND f.min_days_same_class BETWEEN 0 AND 200
            AND f.susceptibility IN ('Susceptible', 'Intermediate', 'Resistant')
	UNION ALL
	SELECT
		f.min_days_diff_class AS day_value,
		'antibiotic' AS exposure_group,
		'different' AS exposure_type,
		f.susceptibility AS susceptibility
	FROM fact_amr f
	WHERE f.is_active = TRUE
            AND f.had_diff_class_exposure = TRUE
            AND f.min_days_diff_class BETWEEN 0 AND 200
            AND f.susceptibility IN ('Susceptible', 'Intermediate', 'Resistant')
	UNION ALL
	SELECT
		f.min_days_prior_same_organism AS day_value,
		'organism' AS exposure_group,
		'same' AS exposure_type,
		f.susceptibility AS susceptibility
	FROM fact_amr f
	WHERE f.is_active = TRUE
            AND f.had_prior_same_organism = TRUE
            AND f.min_days_prior_same_organism BETWEEN 0 AND 200
            AND f.susceptibility IN ('Susceptible', 'Intermediate', 'Resistant')
	UNION ALL
	SELECT
		f.min_days_prior_diff_organism AS day_value,
		'organism' AS exposure_group,
		'different' AS exposure_type,
		f.susceptibility AS susceptibility
	FROM fact_amr f
	WHERE f.is_active = TRUE
            AND f.had_prior_diff_organism = TRUE
            AND f.min_days_prior_diff_organism BETWEEN 0 AND 200
            AND f.susceptibility IN ('Susceptible', 'Intermediate', 'Resistant')
) scatter_days
GROUP BY day_value, exposure_group, exposure_type;

CREATE INDEX IF NOT EXISTS idx_mv_ehr_scatter_day_summary
ON mv_ehr_scatter_day_summary (exposure_group, exposure_type, day_value);

CREATE MATERIALIZED VIEW IF NOT EXISTS mv_ehr_ward_resistance_summary AS
SELECT
	COALESCE(cast(f.ward as text), 'Unknown') AS ward,
	COUNT(*) AS total_count,
	SUM(CASE WHEN f.susceptibility = 'Resistant' THEN 1 ELSE 0 END) AS resistant_count,
	SUM(CASE WHEN f.susceptibility = 'Susceptible' THEN 1 ELSE 0 END) AS susceptible_count,
	SUM(CASE WHEN f.susceptibility = 'Intermediate' THEN 1 ELSE 0 END) AS intermediate_count
FROM fact_amr f
WHERE f.is_active = TRUE
    AND f.susceptibility IN ('Susceptible', 'Intermediate', 'Resistant')
GROUP BY COALESCE(cast(f.ward as text), 'Unknown');

CREATE INDEX IF NOT EXISTS idx_mv_ehr_ward_summary
ON mv_ehr_ward_resistance_summary (ward);

CREATE MATERIALIZED VIEW IF NOT EXISTS mv_ehr_age_resistance_summary AS
SELECT
	COALESCE(NULLIF(trim(p.age_group), ''), 'Unknown') AS age_group,
	COUNT(*) AS total_count,
	SUM(CASE WHEN f.susceptibility = 'Resistant' THEN 1 ELSE 0 END) AS resistant_count,
	SUM(CASE WHEN f.susceptibility = 'Susceptible' THEN 1 ELSE 0 END) AS susceptible_count,
	SUM(CASE WHEN f.susceptibility = 'Intermediate' THEN 1 ELSE 0 END) AS intermediate_count
FROM fact_amr f
JOIN dim_patient p ON p.patient_id = f.patient_id
WHERE f.is_active = TRUE
    AND f.susceptibility IN ('Susceptible', 'Intermediate', 'Resistant')
GROUP BY COALESCE(NULLIF(trim(p.age_group), ''), 'Unknown');

CREATE INDEX IF NOT EXISTS idx_mv_ehr_age_summary
ON mv_ehr_age_resistance_summary (age_group);

CREATE MATERIALIZED VIEW IF NOT EXISTS mv_ehr_gender_resistance_summary AS
SELECT
	COALESCE(NULLIF(trim(p.gender), ''), 'Unknown') AS gender,
	COUNT(*) AS total_count,
	SUM(CASE WHEN f.susceptibility = 'Resistant' THEN 1 ELSE 0 END) AS resistant_count,
	SUM(CASE WHEN f.susceptibility = 'Susceptible' THEN 1 ELSE 0 END) AS susceptible_count,
	SUM(CASE WHEN f.susceptibility = 'Intermediate' THEN 1 ELSE 0 END) AS intermediate_count
FROM fact_amr f
JOIN dim_patient p ON p.patient_id = f.patient_id
WHERE f.is_active = TRUE
    AND f.susceptibility IN ('Susceptible', 'Intermediate', 'Resistant')
GROUP BY COALESCE(NULLIF(trim(p.gender), ''), 'Unknown');

CREATE INDEX IF NOT EXISTS idx_mv_ehr_gender_summary
ON mv_ehr_gender_resistance_summary (gender);

CREATE MATERIALIZED VIEW IF NOT EXISTS mv_ehr_gender_distribution AS
SELECT
	COALESCE(NULLIF(trim(p.gender), ''), 'Unknown') AS gender,
	COUNT(*) AS total_count
FROM fact_amr f
JOIN dim_patient p ON p.patient_id = f.patient_id
WHERE f.is_active = TRUE
    AND f.susceptibility IN ('Susceptible', 'Intermediate', 'Resistant')
GROUP BY COALESCE(NULLIF(trim(p.gender), ''), 'Unknown');

CREATE INDEX IF NOT EXISTS idx_mv_ehr_gender_distribution
ON mv_ehr_gender_distribution (gender);

CREATE MATERIALIZED VIEW IF NOT EXISTS mv_ehr_ward_distribution AS
SELECT
	COALESCE(cast(f.ward as text), 'Unknown') AS ward,
	COUNT(*) AS total_count
FROM fact_amr f
WHERE f.is_active = TRUE
    AND f.susceptibility IN ('Susceptible', 'Intermediate', 'Resistant')
GROUP BY COALESCE(cast(f.ward as text), 'Unknown');

CREATE INDEX IF NOT EXISTS idx_mv_ehr_ward_distribution
ON mv_ehr_ward_distribution (ward);

CREATE MATERIALIZED VIEW IF NOT EXISTS mv_ehr_age_distribution AS
SELECT
	COALESCE(NULLIF(trim(p.age_group), ''), 'Unknown') AS age_group,
	COUNT(*) AS total_count
FROM fact_amr f
JOIN dim_patient p ON p.patient_id = f.patient_id
WHERE f.is_active = TRUE
    AND f.susceptibility IN ('Susceptible', 'Intermediate', 'Resistant')
GROUP BY COALESCE(NULLIF(trim(p.age_group), ''), 'Unknown');

CREATE INDEX IF NOT EXISTS idx_mv_ehr_age_distribution
ON mv_ehr_age_distribution (age_group);

CREATE MATERIALIZED VIEW IF NOT EXISTS mv_ehr_aware_summary AS
SELECT
    COALESCE(NULLIF(trim(a.aware_classification), ''), 'Unknown') AS category,
    COUNT(*) AS total_samples,
    SUM(CASE WHEN f.susceptibility = 'Resistant' THEN 1 ELSE 0 END) AS resistant_count,
    SUM(CASE WHEN f.susceptibility = 'Susceptible' THEN 1 ELSE 0 END) AS susceptible_count,
    SUM(CASE WHEN f.susceptibility = 'Intermediate' THEN 1 ELSE 0 END) AS intermediate_count
FROM fact_amr f
JOIN dim_antibiotic a ON a.antibiotic_id = f.antibiotic_id
WHERE f.is_active = TRUE
  AND f.susceptibility IN ('Susceptible', 'Intermediate', 'Resistant')
GROUP BY COALESCE(NULLIF(trim(a.aware_classification), ''), 'Unknown');

CREATE UNIQUE INDEX IF NOT EXISTS idx_mv_ehr_aware_summary ON mv_ehr_aware_summary (category);

CREATE MATERIALIZED VIEW IF NOT EXISTS mv_ehr_culture_source_summary AS
SELECT
    COALESCE(NULLIF(trim(f.culture_description), ''), 'Unknown') AS category,
    COUNT(*) AS total_samples,
    SUM(CASE WHEN f.susceptibility = 'Resistant' THEN 1 ELSE 0 END) AS resistant_count,
    SUM(CASE WHEN f.susceptibility = 'Susceptible' THEN 1 ELSE 0 END) AS susceptible_count,
    SUM(CASE WHEN f.susceptibility = 'Intermediate' THEN 1 ELSE 0 END) AS intermediate_count
FROM fact_amr f
WHERE f.is_active = TRUE
  AND f.susceptibility IN ('Susceptible', 'Intermediate', 'Resistant')
GROUP BY COALESCE(NULLIF(trim(f.culture_description), ''), 'Unknown');

CREATE UNIQUE INDEX IF NOT EXISTS idx_mv_ehr_culture_source_summary ON mv_ehr_culture_source_summary (category);

CREATE MATERIALIZED VIEW IF NOT EXISTS mv_ehr_stay_duration_summary AS
SELECT
    CASE
        WHEN f.resistant_time_to_culture <= 2 THEN '0-2 days'
        WHEN f.resistant_time_to_culture BETWEEN 3 AND 7 THEN '3-7 days'
        WHEN f.resistant_time_to_culture BETWEEN 8 AND 14 THEN '8-14 days'
        ELSE '>14 days'
    END AS category,
    COUNT(*) AS total_samples,
    SUM(CASE WHEN f.susceptibility = 'Resistant' THEN 1 ELSE 0 END) AS resistant_count,
    SUM(CASE WHEN f.susceptibility = 'Susceptible' THEN 1 ELSE 0 END) AS susceptible_count,
    SUM(CASE WHEN f.susceptibility = 'Intermediate' THEN 1 ELSE 0 END) AS intermediate_count
FROM fact_amr f
WHERE f.is_active = TRUE
  AND f.resistant_time_to_culture IS NOT NULL
  AND f.susceptibility IN ('Susceptible', 'Intermediate', 'Resistant')
GROUP BY 1;

CREATE UNIQUE INDEX IF NOT EXISTS idx_mv_ehr_stay_duration_summary ON mv_ehr_stay_duration_summary (category);

CREATE MATERIALIZED VIEW IF NOT EXISTS mv_ehr_mdr_summary AS
WITH culture_class_res AS (
    SELECT
        f.culture_order_id,
        COUNT(DISTINCT a.antibiotic_class) FILTER (WHERE f.susceptibility = 'Resistant' AND a.antibiotic_class IS NOT NULL AND lower(trim(a.antibiotic_class)) <> 'unknown') AS resistant_classes
    FROM fact_amr f
    JOIN dim_antibiotic a ON f.antibiotic_id = a.antibiotic_id
    WHERE f.is_active = TRUE
      AND f.susceptibility IN ('Susceptible', 'Intermediate', 'Resistant')
    GROUP BY f.job_id, f.patient_id, f.culture_order_id
)
SELECT
    CASE
        WHEN resistant_classes = 0 THEN '0 known resistant classes'
        WHEN resistant_classes BETWEEN 1 AND 2 THEN '1-2 known resistant classes'
        WHEN resistant_classes BETWEEN 3 AND 4 THEN '3-4 known resistant classes'
        ELSE '5+ known resistant classes'
    END AS category,
    COUNT(*) AS total_samples
FROM culture_class_res
GROUP BY 1;

CREATE UNIQUE INDEX IF NOT EXISTS idx_mv_ehr_mdr_summary ON mv_ehr_mdr_summary (category);

CREATE SCHEMA IF NOT EXISTS ingestion_internal;
CREATE TABLE IF NOT EXISTS ingestion_internal.batch_receipt (
    job_id UUID NOT NULL,
    batch_id VARCHAR(64) NOT NULL,
    payload_hash VARCHAR(64) NOT NULL,
    outcome JSONB NOT NULL,
    committed_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY(job_id, batch_id)
);

CREATE TABLE IF NOT EXISTS ingestion_internal.dataset_tombstone (
    job_id UUID PRIMARY KEY,
    deleted_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
