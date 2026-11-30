CREATE TABLE IF NOT EXISTS taxonomy_drug_mapping (
    id BIGSERIAL PRIMARY KEY,
    alias_name VARCHAR(150) NOT NULL UNIQUE,
    canonical_name VARCHAR(150) NOT NULL,
    drug_class VARCHAR(150) NOT NULL,
    aware_category VARCHAR(50) NOT NULL,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_drug_alias ON taxonomy_drug_mapping(alias_name);

CREATE TABLE IF NOT EXISTS taxonomy_pathogen_mapping (
    id BIGSERIAL PRIMARY KEY,
    alias_species VARCHAR(150) NOT NULL UNIQUE,
    canonical_species VARCHAR(150) NOT NULL,
    genus VARCHAR(100) DEFAULT 'Unknown',
    family VARCHAR(100) DEFAULT 'Unknown',
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_pathogen_alias ON taxonomy_pathogen_mapping(alias_species);

CREATE TABLE IF NOT EXISTS taxonomy_gene_mapping (
    id BIGSERIAL PRIMARY KEY,
    alias_name VARCHAR(150) NOT NULL UNIQUE,
    canonical_name VARCHAR(150) NOT NULL,
    gene_family VARCHAR(150) DEFAULT 'Unknown',
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_gene_alias ON taxonomy_gene_mapping(alias_name);

CREATE TABLE IF NOT EXISTS ingestion_template (
    template_id VARCHAR(50) PRIMARY KEY,
    domain VARCHAR(20) NOT NULL,
    display_name VARCHAR(100) NOT NULL,
    description TEXT,
    fingerprint VARCHAR(128) NOT NULL,
    transformer_code TEXT,
    mapping_plan TEXT,
    usage_count INT NOT NULL DEFAULT 0,
    is_approved BOOLEAN NOT NULL DEFAULT TRUE,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_template_domain ON ingestion_template(domain);
CREATE INDEX IF NOT EXISTS idx_template_fingerprint ON ingestion_template(fingerprint);

CREATE TABLE IF NOT EXISTS data_upload_jobs (
    id UUID PRIMARY KEY,
    type VARCHAR(50) NOT NULL,
    status VARCHAR(50) NOT NULL,
    file_name VARCHAR(255) NOT NULL,
    file_type VARCHAR(50) NOT NULL,
    file_path VARCHAR(500) NOT NULL,
    column_mapping TEXT NOT NULL DEFAULT '{}',
    parser_config TEXT NOT NULL DEFAULT '{}',
    processed_rows INT NOT NULL DEFAULT 0,
    mapped_rows INT NOT NULL DEFAULT 0,
    failed_rows INT NOT NULL DEFAULT 0,
    discarded_rows INT NOT NULL DEFAULT 0,
    rejected_rows INT NOT NULL DEFAULT 0,
    published_rows INT NOT NULL DEFAULT 0,
    inserted_rows INT NOT NULL DEFAULT 0,
    duplicate_rows INT NOT NULL DEFAULT 0,
    delivery_failed_rows INT NOT NULL DEFAULT 0,
    total_rows INT NOT NULL DEFAULT 0,
    completion DOUBLE PRECISION NOT NULL DEFAULT 0.0,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    upload_user VARCHAR(150) NOT NULL,
    upload_date TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_user VARCHAR(150),
    updated_date TIMESTAMP,
    worker_lease_owner VARCHAR(64),
    worker_lease_until TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_jobs_upload_date ON data_upload_jobs(upload_date DESC);
CREATE INDEX IF NOT EXISTS idx_jobs_type_status ON data_upload_jobs(type, status);

CREATE TABLE IF NOT EXISTS ingestion_batch_delivery (
    job_id VARCHAR(64) NOT NULL,
    batch_id VARCHAR(64) NOT NULL,
    published_rows INT NOT NULL,
    inserted_rows INT NOT NULL DEFAULT 0,
    duplicate_rows INT NOT NULL DEFAULT 0,
    rejected_rows INT NOT NULL DEFAULT 0,
    delivery_failed_rows INT NOT NULL DEFAULT 0,
    state VARCHAR(16) NOT NULL,
    attempts INT NOT NULL DEFAULT 0,
    last_error TEXT,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (job_id, batch_id)
);
CREATE INDEX IF NOT EXISTS idx_ingestion_batch_pending ON ingestion_batch_delivery(job_id, state, created_at);

CREATE TABLE IF NOT EXISTS ingestion_join_stage (
    job_id VARCHAR(64) NOT NULL,
    relation VARCHAR(32) NOT NULL,
    join_key TEXT NOT NULL,
    row_ordinal BIGINT NOT NULL DEFAULT 0,
    payload JSONB NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_ingestion_join_stage_lookup
    ON ingestion_join_stage(job_id, relation, join_key);

CREATE TABLE IF NOT EXISTS ingestion_mapping_approval (
    approval_id UUID PRIMARY KEY,
    staged_file_path VARCHAR(1000) NOT NULL,
    domain VARCHAR(20) NOT NULL,
    source_fingerprint VARCHAR(128) NOT NULL,
    mapping_plan_hash VARCHAR(64) NOT NULL,
    issued_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    expires_at TIMESTAMP NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_mapping_approval_expires ON ingestion_mapping_approval(expires_at);
