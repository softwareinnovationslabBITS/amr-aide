# Ingestion service

Profiles source files, prepares and reviews mappings, runs approved transformations and delivers canonical batches to the analytical services. Owns the ingestion database, staged-input references, templates, taxonomies, job state, delivery ledger and Clinical join staging.

## API and data flow

| Operation | Input | Output |
| --- | --- | --- |
| `POST /api/ingestion/stage` | Multipart `file` | Staged identity/path, filename and byte size; profiling follows in `inspect-profile` |
| `POST /api/ingestion/inspect-profile` | `stagedFilePath`, `domain`, `templateId` | Generated or selected mapping, canonical preview, diagnostics and approval when valid |
| `POST /api/ingestion/sample` | Multipart file/domain/template selection | Combined staging and preparation response |
| `POST /api/ingestion/refine` | Staged path, domain, mapping plan, current script and `userInstruction` | Revised preview, feedback and renewed approval only if valid |
| `POST /api/ingestion/jobs/start` | `stagedFilePath`, `domain`, `mappingPlan`, `transformerScript`, `mappingApprovalId`; optional `saveAsTemplate`, `templateName`, `templateId`, `totalRows` | `jobId`; execution continues asynchronously |
| `GET /api/job/uploads` | Authenticated administrator | Job state and source/mapping/delivery counters |
| `PUT /api/job/uploads/{id}/{action}` | `pause`, `resume`, `cancel`, `activate`, `deactivate` or `delete` | Updated job/dataset state |
| `GET /api/job/uploads/{id}/progress/stream` | Authenticated SSE request | Job progress events |
| `/api/ingestion/templates`, `/api/ingestion/taxonomies/*` | Administrator mapping/reference changes | Saved templates and shared aliases/classes |

Surveillance accepts one CSV. Clinical accepts one ZIP of CSV tables with one antibiotic test per driving row. Required fields, ONE/MANY join limits and interpretation rules are in [AI Ingestion](../docs/ai-ingestion.md).

`AI_ONLY` bypasses saved templates and template hints. An explicit template ID selects its reviewed source plan and script. Mapping plans contain a format version, source fingerprint, parser settings, selected scalar fields, joins, declarative steps, Groovy and validation state. The format version is not a stored revision history.

Clinical source planning can request samples and measured key comparisons. Java builds source-preserving bundles and stages related tables for bounded lookups. The model generates Groovy against canonical API fields and Java helper signatures, not physical analytical tables. Fixed prompts are in [resources/prompts](src/main/resources/prompts).

Preview applies syntax/import checks and canonical/source coverage validation. Backend-generated review text is advisory. A refinement re-reads the staged source rather than trusting client preview rows. Approval binds the reviewed mapping and source; client identity fields do not replace the authenticated actor.

After approval, the worker JVM reuses the script and dictionaries across records. No model call runs per row. Persistent RabbitMQ batches go to the selected domain, and only an analytical commit receipt advances committed accounting/checkpoints. Cancellation retains partial data inactive. Unsubmitted staged files are discarded on close or expiry; submitted files support resume.

## Connections and identity

| Setting | Default or requirement | Purpose |
| --- | --- | --- |
| `INGESTION_SERVICE_PORT` | 8089 | Internal HTTP port |
| `DB_URL`, `DB_USER`, `DB_PASSWORD` | Compose derives the ingestion URL; credentials required | Ingestion PostgreSQL |
| `REDIS_HOST`, `REDIS_PORT`, `REDIS_PASSWORD` | `redis`, 6379; password required | Progress and job controls |
| `RABBITMQ_HOST`, `RABBITMQ_PORT`, `RABBITMQ_USER`, `RABBITMQ_PASSWORD` | `rabbitmq`, 5672; configured credentials | Batch delivery and outcomes |
| `SURVEILLANCE_SERVICE_URL`, `CLINICAL_SERVICE_URL` | Internal analytical service URLs | Dataset controls and refresh |
| `SURVEILLANCE_METADATA_URL`, `CLINICAL_METADATA_URL` | Domain `/metadata/schema` URLs | Canonical ingestion contract |
| `SURVEILLANCE_VALUES_URL`, `CLINICAL_VALUES_URL` | Domain `/metadata/values` URLs | Stored categorical evidence |
| `JWT_SECRET` | Required shared secret | Trusted identity verification/signing |
| `AI_SERVICE_USER_ID`, `AI_SERVICE_USER_EMAIL`, `AI_SERVICE_USER_ROLE` | `amr-ai-agent`, `ai-agent@local`, `ADMIN` | Signed internal analytical requests |
| `NOTIFICATION_SERVICE_URL`, `INGESTION_EMAIL_NOTIFICATIONS_ENABLED` | Internal notification URL; `true` | Lifecycle email |

## Model settings

Values describe the supplied Compose configuration and `.env.example`; explicitly noted fallbacks apply outside it.

| Setting | Value | Purpose |
| --- | --- | --- |
| `OLLAMA_BASE_URL`, `LLM_MODEL_NAME` | Internal Ollama URL; `gemma4:26b` | Text model |
| `INGESTION_AI_CONTEXT_TOKENS` | 32768 tokens | Request context |
| `INGESTION_AI_MAX_INPUT_CHARACTERS` | 72000 characters | Assembled evidence bound |
| `INGESTION_AI_MAX_OUTPUT_TOKENS` | 8192 tokens | Code generation output |
| `INGESTION_AI_PLANNING_OUTPUT_TOKENS` | 4096 tokens | Structured source selection output |
| `INGESTION_AI_FEEDBACK_OUTPUT_TOKENS` | 1024 tokens | Review suggestion output |
| `INGESTION_AI_MAX_ATTEMPTS` | 2 in example; service fallback 3 | Bounded generation/repair attempts |
| `INGESTION_AI_OLLAMA_THINK`, `INGESTION_AI_PLANNING_THINK` | `false` | Code-generation and planning reasoning |
| `INGESTION_AI_TEMPERATURE`, `INGESTION_AI_PLANNING_TEMPERATURE` | 0.0 | Generation and planning sampling |
| `INGESTION_AI_OLLAMA_CONNECT_TIMEOUT_MS`, `INGESTION_AI_OLLAMA_READ_TIMEOUT_MS` | 10000 / 600000 ms | Ollama HTTP deadlines |
| `INGESTION_AI_SAMPLE_LIST_ITEMS`, `INGESTION_AI_SAMPLE_VALUE_CHARACTERS` | 3 items / 512 characters | Bounded prompt samples |

## Execution and storage settings

| Setting | Value | Purpose |
| --- | --- | --- |
| `FILE_UPLOAD_DIR` | `/shared/uploads` | Container staging path |
| `INGESTION_MULTIPART_MAX_FILE_SIZE`, `INGESTION_MULTIPART_MAX_REQUEST_SIZE` | 2048 MB each | Upload limits |
| `INGESTION_STAGED_UPLOAD_RETENTION_HOURS` | 24 hours | Unsubmitted-file retention |
| `INGESTION_BATCH_SIZE` | 500 records | Canonical delivery batch size |
| `INGESTION_CLINICAL_PROFILE_ROWS`, `INGESTION_CLINICAL_CANDIDATE_PAIRS_PER_TABLE` | 500 / 8 | Clinical source evidence bounds |
| `INGESTION_JOIN_LOOKUP_BATCH_ROWS` | 50 driving rows | Join lookup chunk |
| `INGESTION_JOIN_LOOKUP_MAX_BYTES`, `INGESTION_JOIN_MAX_ROWS_PER_KEY` | 33554432 bytes / 2000 rows | Reject excessive join expansion |
| `INGESTION_GROOVY_EXECUTION_MODE` | `isolated` | Approved execution mode; `in_process` is explicit opt-in |
| `INGESTION_GROOVY_MAX_WORKERS` | 2 | Worker capacity |
| `INGESTION_GROOVY_WORKER_ACQUIRE_TIMEOUT_MS`, `INGESTION_GROOVY_WORKER_TIMEOUT_MS` | 30000 / 5000 ms | Capacity wait and per-record response deadline |
| `INGESTION_DELIVERY_PUBLISH_TIMEOUT_SECONDS`, `INGESTION_DELIVERY_COMPLETION_TIMEOUT_SECONDS` | 15 / 600 seconds | Broker confirmation and analytical completion waits |
| `INGESTION_WORKER_LEASE_SECONDS`, `INGESTION_WORKER_HEARTBEAT_MS`, `INGESTION_WORKER_RECOVERY_SCAN_MS` | 60 seconds / 15000 ms / 15000 ms | Lease ownership, renewal and recovery |

The isolated worker has a fixed 192 MiB heap and 96 MiB metaspace cap. ZIP extraction separately limits each entry to 8 GiB and total expanded data to 12 GiB through `ingestion.zip.max-entry-bytes` and `ingestion.zip.max-total-bytes`. A completion timeout leaves a batch pending reconciliation rather than claiming a database commit.

`LOG_LEVEL` controls application logs. `/actuator/health` and `/actuator/prometheus` support operations. Service unit tests run during its image build; [testing](../docs/testing.md) covers offline checks and manual verification. [Deployment](../docs/deployment.md) defines configuration precedence.

## Reference data

Taxonomy maps live in the ingestion database and are editable through Taxonomy Mapping. Startup SQL inserts missing aliases without overwriting saved edits.

| SQL seed (`src/main/resources/sql/seeds/`) | Table | Entries |
| --- | --- | ---: |
| `drug-taxonomy.sql` | `taxonomy_drug_mapping` | 248 |
| `organism-taxonomy.sql` | `taxonomy_pathogen_mapping` | 165 |
| `gene-taxonomy.sql` | `taxonomy_gene_mapping` | 38 |

Clinical and Surveillance receive drug and organism snapshots through RabbitMQ for ingestion and family grouping. Edits apply to subsequent lookups; stored classifications require reprocessing. The nine bundled mapping templates remain in `src/main/resources/templates/mappings/`.

`TAXONOMY_PUBLISH_INTERVAL_MS` defaults to `10000`; `TAXONOMY_CONFIRM_TIMEOUT_SECONDS` to `5`. The durable fanout exchange (`TAXONOMY_EXCHANGE`, default `amr.taxonomy`) and queues (`TAXONOMY_CLINICAL_QUEUE`, default `clinical.taxonomy`; `TAXONOMY_SURVEILLANCE_QUEUE`, default `surveillance.taxonomy`) must match across the three services. Persistent snapshots use broker confirmations; failed publication is logged and retried on the next interval.
