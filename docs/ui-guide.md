# UI guide

## Access and navigation

Sign in with an existing account or use signup when enabled. OTP prompts depend on deployment settings. The top navigation provides workspaces, home/back controls and logout. Administrator-only screens manage users, datasets, mappings, models, cache and notifications. Genomic screens remain disabled.

## Prepare and ingest a dataset

1. Open Data Management and select Upload dataset to open Ingestion Studio. A CSV or ZIP can also be dragged onto the upload area.
2. Select the analytical domain, then choose one CSV for Surveillance or one ZIP of CSV tables for Clinical. A dropped file stays selected. Clinical expects one antibiotic test per driving row and shared keys for related tables.
3. Choose fresh AI preparation or an approved saved template. Templates reuse reviewed source selections and transformation code.
4. Inspect the source profile, canonical preview, selected Clinical sources/joins and transformer code. The backend may provide an AI review suggestion. Required validation controls approval; optional suggestions can be refined or left unchanged.
5. Enter refinement instructions when source choices or assumptions need correction. The revised preview must validate before it can be used. If refinement fails, its diagnostics remain visible and an earlier valid mapping is retained separately.
6. Start ingestion only after reviewing the candidate. A checkbox can save it as a named reusable template. Watch source, mapping, delivery and commit counters in Data Management.
7. Pause or resume at safe batch boundaries. Cancelled partial data remains inactive. Activate/deactivate completed datasets to control analytical availability; delete removes their availability and marks their records deleted.

A failed preview does not produce approval. Unsupported source layouts require reformatting to the documented CSV/ZIP contract. Full-ingestion failures do not automatically rewrite the approved mapping. See [AI Ingestion](ai-ingestion.md).

## Clinical and Surveillance

Use workspace filters to select organisms, drugs, dates and available demographic or location dimensions. Clinical exposes antibiograms and exposure/resistance-pattern views; Surveillance exposes geographic and temporal summaries. Charts reflect active data, and rate denominators differ by view. [Analytical workspaces](analytical-workspaces.md) defines the record grains and counting rules.

Raw Data supports search, column filters, sorting and CSV export. Expand Surveillance isolates to inspect AST/gene results; expand Clinical facts for other results from that culture. Organism names use biological italics; drug and class names remain upright.

## Talk-to-Data and prediction

TTD uses the selected Clinical or Surveillance domain. Ask a question, inspect the returned SQL/table/summary and continue within the same conversation. Only the owner can access the conversation. A valid SQL result does not guarantee a correct explanation.

Prediction screens load the selected domain's schema and send structured inputs to active model adapters. Administrators control installed-model availability. No active model produces an empty prediction list; missing artifacts cannot be enabled.

## Administration

Data Management controls jobs and dataset availability. Taxonomy Mapping manages shared aliases/classes. Ingestion Templates manages reviewed mappings by domain. Model Management changes predictor activation. Cache controls trigger analytical refresh with progress reporting. User Management changes account status/roles. Broadcast sends administrator email through configured SMTP.

Errors distinguish upload/service failures, unresolved mapping, failed validation and processing failures. Read the diagnostic before retrying or providing more specific source guidance.
