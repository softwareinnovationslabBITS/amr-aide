# Analytical workspaces

Clinical and Surveillance analyze prepared records in fixed database structures. Both services expose metadata, filtered views, raw-data browsing, export and read-only query execution. Only available datasets participate in normal analytical reads.

## Clinical

Clinical facts represent a dataset, patient, culture, organism and antibiotic combination. `fact_amr` links patient, organism and antibiotic dimensions. Culture details remain on the fact rather than in a separate culture-event table.

The workspace provides an antibiogram, age/ward and specimen summaries, antibiotic-class and AWaRe views, exposure comparisons and resistance patterns. The antibiogram counts stored readings for each organism–antibiotic pair; its isolate count uses distinct culture identity. Co-resistance counts cultures, not individual antibiotic rows.

Equivalent readings collapse. Reliable finality and result timestamps select precedence. Unresolved conflicting readings remain flagged and are excluded from resistance-rate calculations. Patient age retains the latest eligible observation. Prior exposure and infection are stored as flags and nearest-day values, not full event histories.

## Surveillance

Surveillance stores isolates with related antibiotic results and gene observations. Antibiotic results join their isolate using both isolate ID and year. Shared organism and drug taxonomies normalize labels; drug classes and AWaRe groups support summaries. Ingestion distributes complete dictionary snapshots over RabbitMQ rather than having analytics maintain separate drug/family maps or call back into ingestion. Administrator edits affect subsequent lookups after receipt; previously stored dimensions require reprocessing to apply changes.

The workspace provides geographic resistance/susceptibility maps, state drilldowns, temporal charts and pathogen/drug distributions. Rates use interpreted test results. Intermediate is distinct from Resistant; non-susceptibility must be labelled separately. Missing interpretations are not inferred from MIC values.

## Inputs and APIs

| API | Main parameters and output |
| --- | --- |
| `GET /api/clinical/antibiogram` | `organisms`, `antibiotics`; filtered matrix and counts |
| `POST /api/surveillance/data/resistance/map` or `/states` | Filter body selects years, organisms/classes and resistance or susceptibility; returns geographic counts and rates |
| `GET /api/{domain}/data/tables` | Available raw-data tables and column descriptions |
| `GET /api/{domain}/data/{table}` | `page` starts at 0; `size` defaults to 50 and is capped at 200; `search`, `sort`, `direction` and `filter.{columnKey}` parameters select rows |
| `GET /api/clinical/data/fact_amr/{factId}/related` | Other results from the same dataset, patient, culture and site |
| `GET /api/surveillance/data/isolate/{isolateId}/{year}/related` | Antibiotic and gene observations for an isolate |
| `GET /api/clinical/data/fact_amr/export` or `/api/surveillance/data/isolate/export` | Filtered or selected-row CSV export |
| `GET /api/{domain}/metadata/schema` and `/values` | Schema and stored categorical evidence for preparation and TTD |
| `POST /api/{domain}/query/execute` | `sql`, optional `maxRows`; validated read-only tabular output |

Use `clinical` or `surveillance` for `{domain}`. Endpoint-specific DTOs define additional chart filters. Table and sort identifiers are allowlisted; arbitrary database objects are not browseable.

## Database and availability

`DB_URL`, `DB_USER` and `DB_PASSWORD` select the service's own database. `QUERY_DB_USER` and `QUERY_DB_PASSWORD` identify the separate analytical reader. Compose supplies query execution limits of 120 seconds and 500 rows; read-only work memory defaults to 64 MiB. Service fallbacks and cache settings are listed in each service README.

Materialized views aggregate active records; Redis caches responses. Activation/deactivation and deletion refresh summaries and invalidate affected caches. Startup initializes fresh schemas and does not migrate old data. Changing schemas in this development setup requires recreating the affected database volumes.

See [Clinical](../clinical-analytical-service/README.md), [Surveillance](../surveillance-analytical-service/README.md), [ingestion](ai-ingestion.md) and [UI controls](ui-guide.md).
