-- @author vishrut.bhushan
-- @description Database schema for AMR Analytical Service
-- @version 3.0

CREATE TABLE IF NOT EXISTS country (
    country_id BIGSERIAL PRIMARY KEY,
    iso3 VARCHAR(3) UNIQUE,
    name VARCHAR(100) NOT NULL
);

CREATE TABLE IF NOT EXISTS state (
    state_id BIGSERIAL PRIMARY KEY,
    country_id BIGINT NOT NULL REFERENCES country(country_id),
    name VARCHAR(100) NOT NULL,
    code VARCHAR(10)
);

CREATE TABLE IF NOT EXISTS pathogen (
    pathogen_id BIGSERIAL PRIMARY KEY,
    species VARCHAR(150) NOT NULL,
    genus VARCHAR(100),
    family VARCHAR(100),
    CONSTRAINT unique_species_genus UNIQUE (species, genus)
);

CREATE TABLE IF NOT EXISTS drug (
    drug_id BIGSERIAL PRIMARY KEY,
    name VARCHAR(150) NOT NULL UNIQUE,
    drug_class VARCHAR(150),
    aware_category VARCHAR(30)
);

CREATE TABLE IF NOT EXISTS gene (
    gene_id BIGSERIAL PRIMARY KEY,
    name VARCHAR(100) NOT NULL UNIQUE,
    family VARCHAR(150)
);

CREATE TABLE IF NOT EXISTS year_lookup (
    year INT PRIMARY KEY
);

CREATE TABLE IF NOT EXISTS age_group (
    age_group_id BIGSERIAL PRIMARY KEY,
    age_group VARCHAR(50) NOT NULL UNIQUE
);

CREATE TABLE IF NOT EXISTS lu_source (
    source_id BIGSERIAL PRIMARY KEY,
    name VARCHAR(200) NOT NULL UNIQUE
);

CREATE TABLE IF NOT EXISTS lu_specialty (
    specialty_id BIGSERIAL PRIMARY KEY,
    name VARCHAR(150) NOT NULL UNIQUE
);

CREATE TABLE IF NOT EXISTS phenotype (
    phenotype_id BIGSERIAL PRIMARY KEY,
    name VARCHAR(150) NOT NULL UNIQUE
);

CREATE TABLE IF NOT EXISTS isolate (
    isolate_id BIGSERIAL,
    country_id BIGINT NOT NULL REFERENCES country(country_id),
    state_id BIGINT REFERENCES state(state_id),
    pathogen_id BIGINT NOT NULL REFERENCES pathogen(pathogen_id),
    year INT NOT NULL REFERENCES year_lookup(year),
    phenotype_id BIGINT REFERENCES phenotype(phenotype_id),
    gender VARCHAR(20),
    age_group_id BIGINT REFERENCES age_group(age_group_id),
    patient_type VARCHAR(20),
    specialty_id BIGINT REFERENCES lu_specialty(specialty_id),
    source_id BIGINT REFERENCES lu_source(source_id),
    study VARCHAR(50),
    csv_isolate_id VARCHAR(100) NOT NULL,
    source_upload_id UUID,
    is_deleted BOOLEAN NOT NULL DEFAULT FALSE,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_by VARCHAR(255),
    updated_by VARCHAR(255),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP,
    PRIMARY KEY (isolate_id, year),
    CONSTRAINT uc_isolate_source_csv_id_year UNIQUE (source_upload_id, csv_isolate_id, year)
) PARTITION BY RANGE (year);

-- Partition by 4-year groups
CREATE TABLE IF NOT EXISTS isolate_p_2004_2007 PARTITION OF isolate FOR VALUES FROM (2004) TO (2008);
CREATE TABLE IF NOT EXISTS isolate_p_2008_2011 PARTITION OF isolate FOR VALUES FROM (2008) TO (2012);
CREATE TABLE IF NOT EXISTS isolate_p_2012_2015 PARTITION OF isolate FOR VALUES FROM (2012) TO (2016);
CREATE TABLE IF NOT EXISTS isolate_p_2016_2019 PARTITION OF isolate FOR VALUES FROM (2016) TO (2020);
CREATE TABLE IF NOT EXISTS isolate_p_2020_2023 PARTITION OF isolate FOR VALUES FROM (2020) TO (2024);
CREATE TABLE IF NOT EXISTS isolate_p_2024_2027 PARTITION OF isolate FOR VALUES FROM (2024) TO (2028);
CREATE TABLE IF NOT EXISTS isolate_p_2028_2031 PARTITION OF isolate FOR VALUES FROM (2028) TO (2032);

-- Insert years into year_lookup for all partition ranges
-- Covers 1990-2039 to accommodate historical and near-future data
INSERT INTO year_lookup (year) VALUES
    (1990), (1991), (1992), (1993), (1994), (1995), (1996), (1997), (1998), (1999),
    (2000), (2001), (2002), (2003),
    (2004), (2005), (2006), (2007),
    (2008), (2009), (2010), (2011),
    (2012), (2013), (2014), (2015),
    (2016), (2017), (2018), (2019),
    (2020), (2021), (2022), (2023),
    (2024), (2025), (2026), (2027),
    (2028), (2029), (2030), (2031),
    (2032), (2033), (2034), (2035),
    (2036), (2037), (2038), (2039)
ON CONFLICT DO NOTHING;

CREATE TABLE IF NOT EXISTS antibiotic_result (
    id BIGSERIAL PRIMARY KEY,
    isolate_id BIGINT NOT NULL,
    year INT NOT NULL,
    drug_id BIGINT NOT NULL REFERENCES drug(drug_id),
    interpretation VARCHAR(20),
    mic_text VARCHAR(255),
    mic_value DOUBLE PRECISION,
    FOREIGN KEY (isolate_id, year) REFERENCES isolate(isolate_id, year)
);

CREATE INDEX IF NOT EXISTS idx_antibiotic_resistance_analysis
    ON antibiotic_result (drug_id, interpretation, isolate_id, year);

CREATE INDEX IF NOT EXISTS idx_antibiotic_isolate_resistance
    ON antibiotic_result (isolate_id, year, interpretation, drug_id);

CREATE INDEX IF NOT EXISTS idx_antibiotic_drug_interpretation
    ON antibiotic_result (interpretation, drug_id, isolate_id, year);

-- Prevent duplicate antibiotic results when the same CSV is re-uploaded
CREATE UNIQUE INDEX IF NOT EXISTS idx_antibiotic_result_unique
    ON antibiotic_result (isolate_id, year, drug_id);

CREATE TABLE IF NOT EXISTS isolate_gene (
    id BIGSERIAL PRIMARY KEY,
    isolate_id BIGINT NOT NULL,
    year INT NOT NULL,
    gene_id BIGINT NOT NULL REFERENCES gene(gene_id),
    detected BOOLEAN NOT NULL DEFAULT TRUE,
    variant VARCHAR(255),
    FOREIGN KEY (isolate_id, year) REFERENCES isolate(isolate_id, year)
);

CREATE INDEX IF NOT EXISTS idx_isolate_gene_analysis
    ON isolate_gene (gene_id, detected, isolate_id, year);

-- Prevent duplicate gene records when the same CSV is re-uploaded
CREATE UNIQUE INDEX IF NOT EXISTS idx_isolate_gene_unique
    ON isolate_gene (isolate_id, year, gene_id);

CREATE INDEX IF NOT EXISTS idx_isolate_core_filters
    ON isolate (year, pathogen_id, country_id, state_id, age_group_id, source_id);

CREATE INDEX IF NOT EXISTS idx_isolate_country_filters
    ON isolate (year, pathogen_id, country_id, age_group_id, source_id);

CREATE INDEX IF NOT EXISTS idx_isolate_trend_analysis
    ON isolate (pathogen_id, country_id, year, state_id);

CREATE INDEX IF NOT EXISTS idx_isolate_gender_analysis
    ON isolate (gender, pathogen_id, country_id, year);

CREATE INDEX IF NOT EXISTS idx_isolate_age_analysis
    ON isolate (age_group_id, pathogen_id, country_id, year);

CREATE INDEX IF NOT EXISTS idx_isolate_source_analysis
    ON isolate (source_id, pathogen_id, country_id, year);

CREATE INDEX IF NOT EXISTS idx_isolate_phenotype_analysis
    ON isolate (phenotype_id, pathogen_id, country_id, year);

CREATE INDEX IF NOT EXISTS idx_isolate_specialty_analysis
    ON isolate (specialty_id, pathogen_id, country_id, year);

CREATE INDEX IF NOT EXISTS idx_isolate_patient_type_analysis
    ON isolate (patient_type, pathogen_id, country_id, year);

CREATE INDEX IF NOT EXISTS idx_isolate_resistance_ranking
    ON isolate (pathogen_id, country_id, year, isolate_id);

CREATE INDEX IF NOT EXISTS idx_isolate_source_upload
    ON isolate (source_upload_id, is_deleted, is_active);

CREATE MATERIALIZED VIEW IF NOT EXISTS mv_country_resistance_summary AS
SELECT
    c.iso3 AS country_code,
    c.name AS country_name,
    COUNT(ar.isolate_id) AS total_pairs,
    SUM(CASE WHEN ar.interpretation = 'RESISTANT' THEN 1 ELSE 0 END) AS resistant_count,
    SUM(CASE WHEN ar.interpretation = 'INTERMEDIATE' THEN 1 ELSE 0 END) AS intermediate_count,
    SUM(CASE WHEN ar.interpretation = 'SUSCEPTIBLE' THEN 1 ELSE 0 END) AS susceptible_count
FROM antibiotic_result ar
JOIN isolate i ON ar.isolate_id = i.isolate_id AND ar.year = i.year
JOIN country c ON i.country_id = c.country_id
WHERE COALESCE(i.is_deleted, FALSE) = FALSE
  AND COALESCE(i.is_active, TRUE) = TRUE
  AND ar.interpretation IS NOT NULL
GROUP BY c.iso3, c.name;

CREATE UNIQUE INDEX IF NOT EXISTS idx_mv_country_resistance_summary_code
    ON mv_country_resistance_summary (country_code);

CREATE MATERIALIZED VIEW IF NOT EXISTS mv_state_resistance_summary AS
SELECT
    s.code AS state_code,
    s.name AS state_name,
    c.iso3 AS country_iso3,
    COUNT(ar.isolate_id) AS total_pairs,
    SUM(CASE WHEN ar.interpretation = 'RESISTANT' THEN 1 ELSE 0 END) AS resistant_count,
    SUM(CASE WHEN ar.interpretation = 'INTERMEDIATE' THEN 1 ELSE 0 END) AS intermediate_count,
    SUM(CASE WHEN ar.interpretation = 'SUSCEPTIBLE' THEN 1 ELSE 0 END) AS susceptible_count
FROM antibiotic_result ar
JOIN isolate i ON ar.isolate_id = i.isolate_id AND ar.year = i.year
JOIN state s ON i.state_id = s.state_id
JOIN country c ON i.country_id = c.country_id
WHERE COALESCE(i.is_deleted, FALSE) = FALSE
  AND i.is_active = TRUE
    AND ar.interpretation IS NOT NULL
GROUP BY s.code, s.name, c.iso3;

CREATE UNIQUE INDEX IF NOT EXISTS idx_mv_state_resistance_summary_code_country
    ON mv_state_resistance_summary (country_iso3, state_code);

CREATE MATERIALIZED VIEW IF NOT EXISTS mv_chart_trend_yearly AS
SELECT
    y.year,
    COUNT(*) AS total_samples,
    SUM(CASE WHEN ar.interpretation = 'RESISTANT' THEN 1 ELSE 0 END) AS resistant_count,
    SUM(CASE WHEN ar.interpretation = 'SUSCEPTIBLE' THEN 1 ELSE 0 END) AS susceptible_count
FROM year_lookup y
INNER JOIN isolate i ON i.year = y.year
INNER JOIN antibiotic_result ar ON ar.isolate_id = i.isolate_id AND ar.year = i.year
WHERE ar.interpretation IS NOT NULL
  AND COALESCE(i.is_deleted, FALSE) = FALSE
  AND COALESCE(i.is_active, TRUE) = TRUE
  AND y.year <= EXTRACT(YEAR FROM CURRENT_DATE)
GROUP BY y.year
HAVING COUNT(*) > 0;

CREATE UNIQUE INDEX IF NOT EXISTS idx_mv_chart_trend_yearly_year
    ON mv_chart_trend_yearly (year);

CREATE MATERIALIZED VIEW IF NOT EXISTS mv_chart_source_distribution AS
SELECT
    ls.name AS source_name,
    COUNT(*) AS total_count
FROM isolate i
LEFT JOIN lu_source ls ON ls.source_id = i.source_id
WHERE ls.name IS NOT NULL
  AND COALESCE(i.is_deleted, FALSE) = FALSE
    AND COALESCE(i.is_active, TRUE) = TRUE
GROUP BY ls.name;

CREATE UNIQUE INDEX IF NOT EXISTS idx_mv_chart_source_distribution_name
    ON mv_chart_source_distribution (source_name);

CREATE MATERIALIZED VIEW IF NOT EXISTS mv_chart_age_distribution AS
SELECT
    ag.age_group,
    COUNT(*) AS total_count
FROM isolate i
INNER JOIN age_group ag ON ag.age_group_id = i.age_group_id
WHERE ag.age_group IS NOT NULL
  AND COALESCE(i.is_deleted, FALSE) = FALSE
    AND COALESCE(i.is_active, TRUE) = TRUE
GROUP BY ag.age_group;

CREATE UNIQUE INDEX IF NOT EXISTS idx_mv_chart_age_distribution_group
    ON mv_chart_age_distribution (age_group);

CREATE MATERIALIZED VIEW IF NOT EXISTS mv_country_resistance_dim AS
SELECT
    c.iso3 AS country_code,
    c.name AS country_name,
    COALESCE(NULLIF(trim(d.drug_class), ''), 'Others') AS drug_class,
    COALESCE(NULLIF(trim(p.genus), ''), 'Others') AS pathogen_genus,
    i.year AS year,
    COUNT(ar.isolate_id) AS total_pairs,
    SUM(CASE WHEN ar.interpretation = 'RESISTANT' THEN 1 ELSE 0 END) AS resistant_count,
    SUM(CASE WHEN ar.interpretation = 'INTERMEDIATE' THEN 1 ELSE 0 END) AS intermediate_count,
    SUM(CASE WHEN ar.interpretation = 'SUSCEPTIBLE' THEN 1 ELSE 0 END) AS susceptible_count
FROM antibiotic_result ar
JOIN isolate i ON ar.isolate_id = i.isolate_id AND ar.year = i.year
JOIN country c ON i.country_id = c.country_id
JOIN drug d ON ar.drug_id = d.drug_id
JOIN pathogen p ON i.pathogen_id = p.pathogen_id
WHERE COALESCE(i.is_deleted, FALSE) = FALSE
    AND COALESCE(i.is_active, TRUE) = TRUE
    AND ar.interpretation IS NOT NULL
GROUP BY c.iso3, c.name, COALESCE(NULLIF(trim(d.drug_class), ''), 'Others'),
        COALESCE(NULLIF(trim(p.genus), ''), 'Others'), i.year;

CREATE INDEX IF NOT EXISTS idx_mv_country_resistance_dim_filters
    ON mv_country_resistance_dim (drug_class, pathogen_genus, year, country_code);

CREATE UNIQUE INDEX IF NOT EXISTS idx_mv_country_resistance_dim_unique
    ON mv_country_resistance_dim (country_code, drug_class, pathogen_genus, year);

CREATE MATERIALIZED VIEW IF NOT EXISTS mv_state_resistance_dim AS
SELECT
    s.code AS state_code,
    s.name AS state_name,
    c.iso3 AS country_iso3,
    COALESCE(NULLIF(trim(d.drug_class), ''), 'Others') AS drug_class,
    COALESCE(NULLIF(trim(p.genus), ''), 'Others') AS pathogen_genus,
    i.year AS year,
    COUNT(ar.isolate_id) AS total_pairs,
    SUM(CASE WHEN ar.interpretation = 'RESISTANT' THEN 1 ELSE 0 END) AS resistant_count,
    SUM(CASE WHEN ar.interpretation = 'INTERMEDIATE' THEN 1 ELSE 0 END) AS intermediate_count,
    SUM(CASE WHEN ar.interpretation = 'SUSCEPTIBLE' THEN 1 ELSE 0 END) AS susceptible_count
FROM antibiotic_result ar
JOIN isolate i ON ar.isolate_id = i.isolate_id AND ar.year = i.year
JOIN state s ON i.state_id = s.state_id
JOIN country c ON i.country_id = c.country_id
JOIN drug d ON ar.drug_id = d.drug_id
JOIN pathogen p ON i.pathogen_id = p.pathogen_id
WHERE COALESCE(i.is_deleted, FALSE) = FALSE
    AND COALESCE(i.is_active, TRUE) = TRUE
    AND ar.interpretation IS NOT NULL
GROUP BY s.code, s.name, c.iso3, COALESCE(NULLIF(trim(d.drug_class), ''), 'Others'),
        COALESCE(NULLIF(trim(p.genus), ''), 'Others'), i.year;

CREATE INDEX IF NOT EXISTS idx_mv_state_resistance_dim_filters
    ON mv_state_resistance_dim (country_iso3, drug_class, pathogen_genus, year, state_code);

CREATE UNIQUE INDEX IF NOT EXISTS idx_mv_state_resistance_dim_unique
    ON mv_state_resistance_dim (country_iso3, state_code, drug_class, pathogen_genus, year);

CREATE MATERIALIZED VIEW IF NOT EXISTS mv_chart_trend_dim AS
SELECT
    i.year AS year,
    COALESCE(NULLIF(trim(d.drug_class), ''), 'Others') AS drug_class,
    COALESCE(NULLIF(trim(p.genus), ''), 'Others') AS pathogen_genus,
    c.iso3 AS country_iso3,
    COUNT(*) AS total_samples,
    SUM(CASE WHEN ar.interpretation = 'RESISTANT' THEN 1 ELSE 0 END) AS resistant_count,
    SUM(CASE WHEN ar.interpretation = 'SUSCEPTIBLE' THEN 1 ELSE 0 END) AS susceptible_count
FROM antibiotic_result ar
JOIN isolate i ON ar.isolate_id = i.isolate_id AND ar.year = i.year
JOIN drug d ON ar.drug_id = d.drug_id
JOIN pathogen p ON i.pathogen_id = p.pathogen_id
JOIN country c ON i.country_id = c.country_id
WHERE ar.interpretation IN ('RESISTANT', 'INTERMEDIATE', 'SUSCEPTIBLE')
    AND COALESCE(i.is_deleted, FALSE) = FALSE
    AND COALESCE(i.is_active, TRUE) = TRUE
GROUP BY i.year, COALESCE(NULLIF(trim(d.drug_class), ''), 'Others'),
        COALESCE(NULLIF(trim(p.genus), ''), 'Others'), c.iso3;

CREATE INDEX IF NOT EXISTS idx_mv_chart_trend_dim_filters
    ON mv_chart_trend_dim (drug_class, pathogen_genus, country_iso3, year);

CREATE UNIQUE INDEX IF NOT EXISTS idx_mv_chart_trend_dim_unique
    ON mv_chart_trend_dim (year, drug_class, pathogen_genus, country_iso3);

CREATE MATERIALIZED VIEW IF NOT EXISTS mv_chart_source_dim AS
SELECT
    ls.name AS source_name,
    COALESCE(NULLIF(trim(d.drug_class), ''), 'Others') AS drug_class,
    COALESCE(NULLIF(trim(p.genus), ''), 'Others') AS pathogen_genus,
    c.iso3 AS country_iso3,
    COUNT(DISTINCT i.isolate_id) AS total_count
FROM isolate i
LEFT JOIN lu_source ls ON ls.source_id = i.source_id
JOIN antibiotic_result ar ON ar.isolate_id = i.isolate_id AND ar.year = i.year
JOIN drug d ON ar.drug_id = d.drug_id
JOIN pathogen p ON i.pathogen_id = p.pathogen_id
JOIN country c ON i.country_id = c.country_id
WHERE ls.name IS NOT NULL
    AND COALESCE(i.is_deleted, FALSE) = FALSE
    AND COALESCE(i.is_active, TRUE) = TRUE
GROUP BY ls.name, COALESCE(NULLIF(trim(d.drug_class), ''), 'Others'),
        COALESCE(NULLIF(trim(p.genus), ''), 'Others'), c.iso3;

CREATE INDEX IF NOT EXISTS idx_mv_chart_source_dim_filters
    ON mv_chart_source_dim (drug_class, pathogen_genus, country_iso3, source_name);

CREATE UNIQUE INDEX IF NOT EXISTS idx_mv_chart_source_dim_unique
    ON mv_chart_source_dim (source_name, drug_class, pathogen_genus, country_iso3);

CREATE MATERIALIZED VIEW IF NOT EXISTS mv_chart_age_dim AS
SELECT
    ag.age_group,
    COALESCE(NULLIF(trim(d.drug_class), ''), 'Others') AS drug_class,
    COALESCE(NULLIF(trim(p.genus), ''), 'Others') AS pathogen_genus,
    c.iso3 AS country_iso3,
    COUNT(DISTINCT i.isolate_id) AS total_count
FROM isolate i
JOIN age_group ag ON ag.age_group_id = i.age_group_id
JOIN antibiotic_result ar ON ar.isolate_id = i.isolate_id AND ar.year = i.year
JOIN drug d ON ar.drug_id = d.drug_id
JOIN pathogen p ON i.pathogen_id = p.pathogen_id
JOIN country c ON i.country_id = c.country_id
WHERE ag.age_group IS NOT NULL
    AND COALESCE(i.is_deleted, FALSE) = FALSE
    AND COALESCE(i.is_active, TRUE) = TRUE
GROUP BY ag.age_group, COALESCE(NULLIF(trim(d.drug_class), ''), 'Others'),
        COALESCE(NULLIF(trim(p.genus), ''), 'Others'), c.iso3;

CREATE INDEX IF NOT EXISTS idx_mv_chart_age_dim_filters
    ON mv_chart_age_dim (drug_class, pathogen_genus, country_iso3, age_group);

CREATE UNIQUE INDEX IF NOT EXISTS idx_mv_chart_age_dim_unique
    ON mv_chart_age_dim (age_group, drug_class, pathogen_genus, country_iso3);

CREATE MATERIALIZED VIEW IF NOT EXISTS mv_chart_source_resistance_distribution AS
SELECT
    ls.name AS source_name,
    COUNT(*) AS total_samples,
    SUM(CASE WHEN ar.interpretation = 'RESISTANT' THEN 1 ELSE 0 END) AS resistant_count,
    SUM(CASE WHEN ar.interpretation = 'SUSCEPTIBLE' THEN 1 ELSE 0 END) AS susceptible_count
FROM antibiotic_result ar
JOIN isolate i ON ar.isolate_id = i.isolate_id AND ar.year = i.year
LEFT JOIN lu_source ls ON ls.source_id = i.source_id
JOIN drug d ON ar.drug_id = d.drug_id
JOIN pathogen p ON i.pathogen_id = p.pathogen_id
JOIN country c ON i.country_id = c.country_id
WHERE ar.interpretation IN ('RESISTANT', 'INTERMEDIATE', 'SUSCEPTIBLE')
    AND ls.name IS NOT NULL
    AND COALESCE(i.is_deleted, FALSE) = FALSE
    AND COALESCE(i.is_active, TRUE) = TRUE
GROUP BY ls.name;

CREATE UNIQUE INDEX IF NOT EXISTS idx_mv_chart_source_resistance_distribution
    ON mv_chart_source_resistance_distribution (source_name);

CREATE MATERIALIZED VIEW IF NOT EXISTS mv_chart_source_resistance_dim AS
SELECT
    ls.name AS source_name,
    COALESCE(NULLIF(trim(d.drug_class), ''), 'Others') AS drug_class,
    COALESCE(NULLIF(trim(p.genus), ''), 'Others') AS pathogen_genus,
    c.iso3 AS country_iso3,
    COUNT(*) AS total_samples,
    SUM(CASE WHEN ar.interpretation = 'RESISTANT' THEN 1 ELSE 0 END) AS resistant_count,
    SUM(CASE WHEN ar.interpretation = 'SUSCEPTIBLE' THEN 1 ELSE 0 END) AS susceptible_count
FROM antibiotic_result ar
JOIN isolate i ON ar.isolate_id = i.isolate_id AND ar.year = i.year
LEFT JOIN lu_source ls ON ls.source_id = i.source_id
JOIN drug d ON ar.drug_id = d.drug_id
JOIN pathogen p ON i.pathogen_id = p.pathogen_id
JOIN country c ON i.country_id = c.country_id
WHERE ar.interpretation IN ('RESISTANT', 'INTERMEDIATE', 'SUSCEPTIBLE')
    AND ls.name IS NOT NULL
    AND COALESCE(i.is_deleted, FALSE) = FALSE
    AND COALESCE(i.is_active, TRUE) = TRUE
GROUP BY ls.name,
    COALESCE(NULLIF(trim(d.drug_class), ''), 'Others'),
    COALESCE(NULLIF(trim(p.genus), ''), 'Others'),
    c.iso3;

CREATE INDEX IF NOT EXISTS idx_mv_chart_source_resistance_dim_filters
    ON mv_chart_source_resistance_dim (drug_class, pathogen_genus, country_iso3, source_name);

CREATE UNIQUE INDEX IF NOT EXISTS idx_mv_chart_source_resistance_dim_unique
    ON mv_chart_source_resistance_dim (source_name, drug_class, pathogen_genus, country_iso3);

CREATE MATERIALIZED VIEW IF NOT EXISTS mv_chart_age_resistance_distribution AS
SELECT
    ag.age_group,
    COUNT(*) AS total_samples,
    SUM(CASE WHEN ar.interpretation = 'RESISTANT' THEN 1 ELSE 0 END) AS resistant_count,
    SUM(CASE WHEN ar.interpretation = 'SUSCEPTIBLE' THEN 1 ELSE 0 END) AS susceptible_count
FROM antibiotic_result ar
JOIN isolate i ON ar.isolate_id = i.isolate_id AND ar.year = i.year
JOIN age_group ag ON ag.age_group_id = i.age_group_id
JOIN drug d ON ar.drug_id = d.drug_id
JOIN pathogen p ON i.pathogen_id = p.pathogen_id
JOIN country c ON i.country_id = c.country_id
WHERE ar.interpretation IN ('RESISTANT', 'INTERMEDIATE', 'SUSCEPTIBLE')
    AND ag.age_group IS NOT NULL
    AND COALESCE(i.is_deleted, FALSE) = FALSE
    AND COALESCE(i.is_active, TRUE) = TRUE
GROUP BY ag.age_group;

CREATE UNIQUE INDEX IF NOT EXISTS idx_mv_chart_age_resistance_distribution
    ON mv_chart_age_resistance_distribution (age_group);

CREATE MATERIALIZED VIEW IF NOT EXISTS mv_chart_age_resistance_dim AS
SELECT
    ag.age_group,
    COALESCE(NULLIF(trim(d.drug_class), ''), 'Others') AS drug_class,
    COALESCE(NULLIF(trim(p.genus), ''), 'Others') AS pathogen_genus,
    c.iso3 AS country_iso3,
    COUNT(*) AS total_samples,
    SUM(CASE WHEN ar.interpretation = 'RESISTANT' THEN 1 ELSE 0 END) AS resistant_count,
    SUM(CASE WHEN ar.interpretation = 'SUSCEPTIBLE' THEN 1 ELSE 0 END) AS susceptible_count
FROM antibiotic_result ar
JOIN isolate i ON ar.isolate_id = i.isolate_id AND ar.year = i.year
JOIN age_group ag ON ag.age_group_id = i.age_group_id
JOIN drug d ON ar.drug_id = d.drug_id
JOIN pathogen p ON i.pathogen_id = p.pathogen_id
JOIN country c ON i.country_id = c.country_id
WHERE ar.interpretation IN ('RESISTANT', 'INTERMEDIATE', 'SUSCEPTIBLE')
    AND ag.age_group IS NOT NULL
    AND COALESCE(i.is_deleted, FALSE) = FALSE
    AND COALESCE(i.is_active, TRUE) = TRUE
GROUP BY ag.age_group,
    COALESCE(NULLIF(trim(d.drug_class), ''), 'Others'),
    COALESCE(NULLIF(trim(p.genus), ''), 'Others'),
    c.iso3;

CREATE INDEX IF NOT EXISTS idx_mv_chart_age_resistance_dim_filters
    ON mv_chart_age_resistance_dim (drug_class, pathogen_genus, country_iso3, age_group);

CREATE UNIQUE INDEX IF NOT EXISTS idx_mv_chart_age_resistance_dim_unique
    ON mv_chart_age_resistance_dim (age_group, drug_class, pathogen_genus, country_iso3);

CREATE MATERIALIZED VIEW IF NOT EXISTS mv_chart_gender_distribution AS
SELECT
    COALESCE(NULLIF(trim(i.gender), ''), 'Unknown') AS gender,
    COUNT(*) AS total_samples,
    SUM(CASE WHEN ar.interpretation = 'RESISTANT' THEN 1 ELSE 0 END) AS resistant_count,
    SUM(CASE WHEN ar.interpretation = 'SUSCEPTIBLE' THEN 1 ELSE 0 END) AS susceptible_count
FROM antibiotic_result ar
JOIN isolate i ON ar.isolate_id = i.isolate_id AND ar.year = i.year
WHERE ar.interpretation IN ('RESISTANT', 'INTERMEDIATE', 'SUSCEPTIBLE')
    AND COALESCE(i.is_deleted, FALSE) = FALSE
    AND COALESCE(i.is_active, TRUE) = TRUE
GROUP BY COALESCE(NULLIF(trim(i.gender), ''), 'Unknown');

CREATE UNIQUE INDEX IF NOT EXISTS idx_mv_chart_gender_distribution
    ON mv_chart_gender_distribution (gender);

CREATE MATERIALIZED VIEW IF NOT EXISTS mv_chart_gender_dim AS
SELECT
    COALESCE(NULLIF(trim(i.gender), ''), 'Unknown') AS gender,
    COALESCE(NULLIF(trim(d.drug_class), ''), 'Others') AS drug_class,
    COALESCE(NULLIF(trim(p.genus), ''), 'Others') AS pathogen_genus,
    c.iso3 AS country_iso3,
    COUNT(*) AS total_samples,
    SUM(CASE WHEN ar.interpretation = 'RESISTANT' THEN 1 ELSE 0 END) AS resistant_count,
    SUM(CASE WHEN ar.interpretation = 'SUSCEPTIBLE' THEN 1 ELSE 0 END) AS susceptible_count
FROM antibiotic_result ar
JOIN isolate i ON ar.isolate_id = i.isolate_id AND ar.year = i.year
JOIN drug d ON ar.drug_id = d.drug_id
JOIN pathogen p ON i.pathogen_id = p.pathogen_id
JOIN country c ON i.country_id = c.country_id
WHERE ar.interpretation IN ('RESISTANT', 'INTERMEDIATE', 'SUSCEPTIBLE')
    AND COALESCE(i.is_deleted, FALSE) = FALSE
    AND COALESCE(i.is_active, TRUE) = TRUE
GROUP BY COALESCE(NULLIF(trim(i.gender), ''), 'Unknown'),
    COALESCE(NULLIF(trim(d.drug_class), ''), 'Others'),
    COALESCE(NULLIF(trim(p.genus), ''), 'Others'),
    c.iso3;

CREATE INDEX IF NOT EXISTS idx_mv_chart_gender_dim_filters
    ON mv_chart_gender_dim (drug_class, pathogen_genus, country_iso3, gender);

CREATE UNIQUE INDEX IF NOT EXISTS idx_mv_chart_gender_dim_unique
    ON mv_chart_gender_dim (gender, drug_class, pathogen_genus, country_iso3);

CREATE MATERIALIZED VIEW IF NOT EXISTS mv_chart_patient_type_distribution AS
SELECT
    COALESCE(NULLIF(trim(i.patient_type), ''), 'Unknown') AS patient_type,
    COUNT(*) AS total_samples,
    SUM(CASE WHEN ar.interpretation = 'RESISTANT' THEN 1 ELSE 0 END) AS resistant_count,
    SUM(CASE WHEN ar.interpretation = 'SUSCEPTIBLE' THEN 1 ELSE 0 END) AS susceptible_count
FROM antibiotic_result ar
JOIN isolate i ON ar.isolate_id = i.isolate_id AND ar.year = i.year
WHERE ar.interpretation IN ('RESISTANT', 'INTERMEDIATE', 'SUSCEPTIBLE')
    AND COALESCE(i.is_deleted, FALSE) = FALSE
    AND COALESCE(i.is_active, TRUE) = TRUE
GROUP BY COALESCE(NULLIF(trim(i.patient_type), ''), 'Unknown');

CREATE UNIQUE INDEX IF NOT EXISTS idx_mv_chart_patient_type_distribution
    ON mv_chart_patient_type_distribution (patient_type);

CREATE MATERIALIZED VIEW IF NOT EXISTS mv_chart_patient_type_dim AS
SELECT
    COALESCE(NULLIF(trim(i.patient_type), ''), 'Unknown') AS patient_type,
    COALESCE(NULLIF(trim(d.drug_class), ''), 'Others') AS drug_class,
    COALESCE(NULLIF(trim(p.genus), ''), 'Others') AS pathogen_genus,
    c.iso3 AS country_iso3,
    COUNT(*) AS total_samples,
    SUM(CASE WHEN ar.interpretation = 'RESISTANT' THEN 1 ELSE 0 END) AS resistant_count,
    SUM(CASE WHEN ar.interpretation = 'SUSCEPTIBLE' THEN 1 ELSE 0 END) AS susceptible_count
FROM antibiotic_result ar
JOIN isolate i ON ar.isolate_id = i.isolate_id AND ar.year = i.year
JOIN drug d ON ar.drug_id = d.drug_id
JOIN pathogen p ON i.pathogen_id = p.pathogen_id
JOIN country c ON i.country_id = c.country_id
WHERE ar.interpretation IN ('RESISTANT', 'INTERMEDIATE', 'SUSCEPTIBLE')
    AND COALESCE(i.is_deleted, FALSE) = FALSE
    AND COALESCE(i.is_active, TRUE) = TRUE
GROUP BY COALESCE(NULLIF(trim(i.patient_type), ''), 'Unknown'),
    COALESCE(NULLIF(trim(d.drug_class), ''), 'Others'),
    COALESCE(NULLIF(trim(p.genus), ''), 'Others'),
    c.iso3;

CREATE INDEX IF NOT EXISTS idx_mv_chart_patient_type_dim_filters
    ON mv_chart_patient_type_dim (drug_class, pathogen_genus, country_iso3, patient_type);

CREATE UNIQUE INDEX IF NOT EXISTS idx_mv_chart_patient_type_dim_unique
    ON mv_chart_patient_type_dim (patient_type, drug_class, pathogen_genus, country_iso3);

CREATE MATERIALIZED VIEW IF NOT EXISTS mv_chart_aware_distribution AS
SELECT
    COALESCE(NULLIF(trim(d.aware_category), ''), 'Unknown') AS category,
    COUNT(*) AS total_samples,
    SUM(CASE WHEN ar.interpretation = 'RESISTANT' THEN 1 ELSE 0 END) AS resistant_count,
    SUM(CASE WHEN ar.interpretation = 'SUSCEPTIBLE' THEN 1 ELSE 0 END) AS susceptible_count
FROM antibiotic_result ar
JOIN isolate i ON ar.isolate_id = i.isolate_id AND ar.year = i.year
JOIN drug d ON ar.drug_id = d.drug_id
WHERE ar.interpretation IN ('RESISTANT', 'INTERMEDIATE', 'SUSCEPTIBLE')
  AND COALESCE(i.is_deleted, FALSE) = FALSE
  AND COALESCE(i.is_active, TRUE) = TRUE
GROUP BY COALESCE(NULLIF(trim(d.aware_category), ''), 'Unknown');

CREATE UNIQUE INDEX IF NOT EXISTS idx_mv_chart_aware_distribution ON mv_chart_aware_distribution (category);

CREATE MATERIALIZED VIEW IF NOT EXISTS mv_chart_aware_dim AS
SELECT
    COALESCE(NULLIF(trim(d.aware_category), ''), 'Unknown') AS category,
    COALESCE(NULLIF(trim(d.drug_class), ''), 'Others') AS drug_class,
    COALESCE(NULLIF(trim(p.genus), ''), 'Others') AS pathogen_genus,
    c.iso3 AS country_iso3,
    COUNT(*) AS total_samples,
    SUM(CASE WHEN ar.interpretation = 'RESISTANT' THEN 1 ELSE 0 END) AS resistant_count,
    SUM(CASE WHEN ar.interpretation = 'SUSCEPTIBLE' THEN 1 ELSE 0 END) AS susceptible_count
FROM antibiotic_result ar
JOIN isolate i ON ar.isolate_id = i.isolate_id AND ar.year = i.year
JOIN drug d ON ar.drug_id = d.drug_id
JOIN pathogen p ON i.pathogen_id = p.pathogen_id
JOIN country c ON i.country_id = c.country_id
WHERE ar.interpretation IN ('RESISTANT', 'INTERMEDIATE', 'SUSCEPTIBLE')
  AND COALESCE(i.is_deleted, FALSE) = FALSE
  AND COALESCE(i.is_active, TRUE) = TRUE
GROUP BY COALESCE(NULLIF(trim(d.aware_category), ''), 'Unknown'),
         COALESCE(NULLIF(trim(d.drug_class), ''), 'Others'),
         COALESCE(NULLIF(trim(p.genus), ''), 'Others'),
         c.iso3;

CREATE INDEX IF NOT EXISTS idx_mv_chart_aware_dim_filters ON mv_chart_aware_dim (drug_class, pathogen_genus, country_iso3, category);
CREATE UNIQUE INDEX IF NOT EXISTS idx_mv_chart_aware_dim_unique ON mv_chart_aware_dim (category, drug_class, pathogen_genus, country_iso3);

CREATE MATERIALIZED VIEW IF NOT EXISTS mv_chart_gene_distribution AS
SELECT
    g.name AS gene_name,
    COALESCE(NULLIF(trim(g.family), ''), 'Others') AS gene_family,
    COUNT(DISTINCT ig.isolate_id) AS detection_count
FROM isolate_gene ig
JOIN gene g ON ig.gene_id = g.gene_id
JOIN isolate i ON ig.isolate_id = i.isolate_id AND ig.year = i.year
WHERE ig.detected = TRUE
  AND COALESCE(i.is_deleted, FALSE) = FALSE
  AND COALESCE(i.is_active, TRUE) = TRUE
GROUP BY g.name, COALESCE(NULLIF(trim(g.family), ''), 'Others');

CREATE UNIQUE INDEX IF NOT EXISTS idx_mv_chart_gene_distribution ON mv_chart_gene_distribution (gene_name);

CREATE MATERIALIZED VIEW IF NOT EXISTS mv_chart_gene_dim AS
SELECT
    g.name AS gene_name,
    COALESCE(NULLIF(trim(g.family), ''), 'Others') AS gene_family,
    COALESCE(NULLIF(trim(p.genus), ''), 'Others') AS pathogen_genus,
    c.iso3 AS country_iso3,
    COUNT(DISTINCT ig.isolate_id) AS detection_count
FROM isolate_gene ig
JOIN gene g ON ig.gene_id = g.gene_id
JOIN isolate i ON ig.isolate_id = i.isolate_id AND ig.year = i.year
JOIN pathogen p ON i.pathogen_id = p.pathogen_id
JOIN country c ON i.country_id = c.country_id
WHERE ig.detected = TRUE
  AND COALESCE(i.is_deleted, FALSE) = FALSE
  AND COALESCE(i.is_active, TRUE) = TRUE
GROUP BY g.name, COALESCE(NULLIF(trim(g.family), ''), 'Others'),
         COALESCE(NULLIF(trim(p.genus), ''), 'Others'),
         c.iso3;

CREATE INDEX IF NOT EXISTS idx_mv_chart_gene_dim_filters ON mv_chart_gene_dim (pathogen_genus, country_iso3, gene_name);
CREATE UNIQUE INDEX IF NOT EXISTS idx_mv_chart_gene_dim_unique ON mv_chart_gene_dim (gene_name, pathogen_genus, country_iso3);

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
