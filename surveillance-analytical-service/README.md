# Surveillance analytical service

Owns isolate surveillance records, antibiotic/gene observations, geographic and temporal summaries, raw-data access and analytical refresh. Organism, drug, location and other dimensions support active-dataset views.

## Interfaces and records

| Interface | Input/output |
| --- | --- |
| `POST /api/surveillance/data/resistance/map` and `/states` | `years`, `pathogenGenus`, `antibioticClasses`, `type`; geographic counts and resistance/susceptibility rates |
| Chart and exploratory endpoints under `/api/surveillance` | View-specific filters and distribution/trend results |
| `/api/surveillance/data/*` | Available tables, paginated isolates, related observations and CSV export |
| `/api/surveillance/metadata/schema`, `/values` | Canonical contract/schema and stored categories |
| `POST /api/surveillance/query/execute` | Administrator/internal `sql`, optional `maxRows`; validated read-only results |
| RabbitMQ `ingestion.batch.surveillance` | Canonical batch envelope; durable analytical commit outcome |

One primary record is an isolate within an upload. Antibiotic results join the isolate by ID and year. Shared taxonomies normalize labels; MIC text retains supplied comparison operators alongside retained interpreted results. Missing S/I/R is not inferred from MIC. Only active data contributes to analytical reads.

The consumer commits records and an idempotent receipt in one transaction, then publishes the outcome. Duplicate batch delivery reuses the recorded receipt; deletion tombstones prevent late messages restoring deleted data. The manual-ack listener uses prefetch 1; broker acknowledgement timeout comes from `rabbitmq.conf`. Availability changes refresh views and invalidate caches.

## Configuration

| Setting | Supplied value or requirement | Purpose |
| --- | --- | --- |
| `SURVEILLANCE_SERVICE_PORT` | 8081 | Internal HTTP port |
| `DB_URL` | Derived from `SURVEILLANCE_DB_HOST`, `SURVEILLANCE_DB_NAME`, `POSTGRES_PORT` | Surveillance PostgreSQL |
| `DB_USER`, `DB_PASSWORD` | Required | Write/maintenance connection |
| `QUERY_DB_USER`, `QUERY_DB_PASSWORD` | `amr_query_reader`; distinct password required | Read-only analytical connection |
| `JWT_SECRET` | Required | Trusted identity verification |
| `REDIS_HOST`, `REDIS_PORT`, `REDIS_PASSWORD` | `redis`, 6379; password required | Analytical cache |
| `REDIS_TIMEOUT_MS`, `REDIS_CACHE_TTL_MS` | 2000 / 3600000 ms | Redis deadline and cache lifetime |
| `RABBITMQ_HOST`, `RABBITMQ_PORT`, `RABBITMQ_USER`, `RABBITMQ_PASSWORD` | Internal broker and configured credentials | Batch/outcome transport |
| `RABBITMQ_CONNECTION_TIMEOUT_MS` | 10000 ms | Broker connection deadline |
| `QUERY_EXECUTION_TIMEOUT_SECONDS`, `QUERY_EXECUTION_MAX_ROWS` | 120 seconds / 500; time fallback 30 seconds | Read-only query bounds |
| `QUERY_READONLY_WORK_MEM_MB`, `SCHEMA_METADATA_SCHEMA` | 64 MiB, `public` | Query memory and metadata scope |
| `HIBERNATE_JDBC_BATCH_SIZE`, `SURVEILLANCE_CHECKPOINT_INTERVAL_ROWS` | 50 / 1000 | JDBC and ingestion sizing |
| `SURVEILLANCE_COUNTRY_LOOKUP_CACHE_MAX_ENTRIES`, `SURVEILLANCE_STATE_LOOKUP_CACHE_MAX_ENTRIES` | 5000 / 25000 | Location lookup caches |
| `SURVEILLANCE_PATHOGEN_LOOKUP_CACHE_MAX_ENTRIES`, `SURVEILLANCE_PHENOTYPE_LOOKUP_CACHE_MAX_ENTRIES` | 50000 / 10000 | Pathogen/phenotype caches |
| `SURVEILLANCE_AGE_GROUP_LOOKUP_CACHE_MAX_ENTRIES`, `SURVEILLANCE_SPECIALTY_LOOKUP_CACHE_MAX_ENTRIES`, `SURVEILLANCE_SOURCE_LOOKUP_CACHE_MAX_ENTRIES` | 5000 / 10000 / 10000 | Context lookup caches |
| `SURVEILLANCE_DRUG_LOOKUP_CACHE_MAX_ENTRIES`, `SURVEILLANCE_GENE_LOOKUP_CACHE_MAX_ENTRIES` | 50000 each | Drug/gene lookup caches |
| `SPRING_JPA_SHOW_SQL`, `LOG_LEVEL` | `false`, `INFO` | SQL/application logging |

`schema.sql` initializes fresh storage and views; schema migration is not automatic. Health/metrics use `/actuator/health` and `/actuator/prometheus`. [Analytical workspaces](../docs/analytical-workspaces.md) defines rate denominators and raw-data parameters. [Testing](../docs/testing.md) covers chart values, maps, delivery and source comparisons.

## Shared taxonomy

Drug aliases, drug classes, AWaRe categories and organism genus/family assignments come from the ingestion database. The Taxonomy Mappings screen edits these records. Ingestion publishes complete snapshots through RabbitMQ after changes and every 10 seconds; analytics never call ingestion for each row or maintain competing dictionaries.

| Setting | Default | Purpose |
| --- | --- | --- |
| `TAXONOMY_EXCHANGE` | `amr.taxonomy` | Durable fanout exchange |
| `TAXONOMY_CLINICAL_QUEUE` | `clinical.taxonomy` | Clinical snapshot queue |
| `TAXONOMY_SURVEILLANCE_QUEUE` | `surveillance.taxonomy` | Surveillance snapshot queue |
| `TAXONOMY_INITIAL_WAIT_SECONDS` | `30` seconds | Maximum wait for the first snapshot |

Each durable queue retains the latest pending snapshot. The consumer replaces its complete in-memory dictionary, including deletions. Malformed messages leave the previous dictionary intact. A broker or publisher outage leaves the last received snapshot available; a cold service without any snapshot waits up to the configured limit and fails explicitly. Canonical ingestion checks reference availability before processing source rows, allowing the existing batch retry mechanism to handle this failure.

Canonical batches and Surveillance CSV files use one snapshot per processing unit. Unknown names retain source-supplied classifications when available; otherwise classifications remain unknown. Administrator edits affect subsequent lookups once the snapshot arrives. Already stored dimensions are not bulk rewritten; reprocess affected datasets and refresh summaries when stored classifications need updating.
