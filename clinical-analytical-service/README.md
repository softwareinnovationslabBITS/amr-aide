# Clinical analytical service

Owns patient-linked antibiotic facts, Clinical dimensions, antibiograms, exposure summaries, raw-data access and analytical refresh. PostgreSQL is the source of truth; materialized views and Redis cache active-data summaries.

## Interfaces and records

| Interface | Input/output |
| --- | --- |
| `GET /api/clinical/antibiogram` | `organisms` and `antibiotics` filters; resistance matrix, class groups and culture counts |
| `/api/clinical/summary/*`, `/charts/exploratory/{view}` | View-specific filters; demographic, ward, AWaRe, specimen and resistance summaries |
| `/api/clinical/data/*` | Table metadata, paginated facts, related culture results and CSV export |
| `/api/clinical/metadata/schema`, `/values` | Canonical contract/schema (`includeExtras=false` by default) and stored category evidence |
| `POST /api/clinical/query/execute` | Administrator/internal `sql` and optional `maxRows`; validated read-only tabular results |
| `POST /api/clinical/refresh` | Administrator analytical-view/cache refresh |
| RabbitMQ `ingestion.batch.clinical` | Canonical batch envelope; durable analytical commit outcome |

A fact is unique by dataset, patient, culture, organism and antibiotic. Patient/culture identity is preserved across source joins. Supplied AST stays distinct from missing interpretation. Equivalent readings collapse; finality/time can resolve precedence; tied conflicts remain flagged and are excluded from resistance rates.

Patient age retains the latest eligible observation, using 0–18, 19–64 and 65+ groups. Known gender can fill previously unknown context. Ward categories are IP, OP, ER and ICU. Prior-history columns store flags and nearest days by drug class/pathogen genus; they are not a full history-event store.

The batch consumer commits data and an idempotent receipt in one transaction before publishing an outcome. Stable batch identity supports retries without double insertion. Deletion tombstones prevent late redelivery from restoring deleted jobs. The manual-ack listener uses prefetch 1; broker acknowledgement timeout is configured in `rabbitmq.conf`.

## Configuration

| Setting | Supplied value or requirement | Purpose |
| --- | --- | --- |
| `CLINICAL_SERVICE_PORT` | 8086 | Internal HTTP port |
| `DB_URL` | Derived from `CLINICAL_DB_HOST`, `CLINICAL_DB_NAME`, `POSTGRES_PORT` | Clinical PostgreSQL |
| `DB_USER`, `DB_PASSWORD` | Required | Write/maintenance connection |
| `QUERY_DB_USER`, `QUERY_DB_PASSWORD` | `amr_query_reader`; distinct password required | Read-only analytical connection |
| `JWT_SECRET` | Required | Trusted identity verification |
| `REDIS_HOST`, `REDIS_PORT`, `REDIS_PASSWORD` | `redis`, 6379; password required | Analytical cache |
| `REDIS_TIMEOUT_MS`, `REDIS_CACHE_TTL_MS` | 2000 / 3600000 ms | Redis deadline and cache lifetime |
| `RABBITMQ_HOST`, `RABBITMQ_PORT`, `RABBITMQ_USER`, `RABBITMQ_PASSWORD` | Internal broker and configured credentials | Batch and receipt transport |
| `RABBITMQ_CONNECTION_TIMEOUT_MS` | 10000 ms | Broker connection deadline |
| `QUERY_EXECUTION_TIMEOUT_SECONDS`, `QUERY_EXECUTION_MAX_ROWS` | 120 seconds / 500; time fallback 30 seconds | Read-only query bounds |
| `QUERY_READONLY_WORK_MEM_MB` | 64 MiB | Per-operation query memory; accepted range 4–256 MiB |
| `SCHEMA_METADATA_SCHEMA` | `public` | Metadata schema |
| `HIBERNATE_JDBC_BATCH_SIZE`, `CLINICAL_BATCH_SIZE` | 50 / 1000 | JDBC and ingestion sizing |
| `CLINICAL_PATIENT_LOOKUP_CACHE_MAX_ENTRIES`, `CLINICAL_PATIENT_PERSISTED_CACHE_MAX_ENTRIES` | 250000 each | Bounded patient caches |
| `CLINICAL_ORGANISM_LOOKUP_CACHE_MAX_ENTRIES` | 20000 | Organism lookup cache |
| `CLINICAL_ANTIBIOTIC_LOOKUP_CACHE_MAX_ENTRIES`, `CLINICAL_ANTIBIOTIC_DIM_LOOKUP_CACHE_MAX_ENTRIES` | 25000 / 20000 | Antibiotic caches |
| `SPRING_JPA_SHOW_SQL`, `LOG_LEVEL` | `false`, `INFO` | SQL/application logging |

`schema.sql` initializes fresh tables and views; `ddl-auto=none` prevents automatic schema migration. Health/metrics use `/actuator/health` and `/actuator/prometheus`. See [analytical counting and browse parameters](../docs/analytical-workspaces.md), [security](../docs/security-and-notifications.md) and [testing](../docs/testing.md). Database contract tests cover commit receipts, dimensions, result precedence and linked context.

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
