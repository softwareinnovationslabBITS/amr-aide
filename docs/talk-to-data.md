# Talk-to-Data

TTD answers questions about available Surveillance and Clinical records. Genomic querying is unavailable.

## Execution

1. Validate the question, domain and row limit. Verify any conversation owner before reading history or calling AI.
2. Apply the safety/domain guardrail. Database modification, administration and deliberate-delay requests are rejected, including requests mixed with valid analysis. Only an explicit allowed-domain classification proceeds; unavailable or malformed guardrail responses fail closed.
3. Load the schema and inspect allowlisted descriptions, values, samples or relevant knowledge when needed.
4. Generate structured SQL, validate its parsed form and execute with read-only credentials.
5. Repair within the retry bound using the failed SQL, question, schema and safe error feedback.
6. Summarize results and save the turn. Persistence failures are logged without invalidating a completed answer.

## Prompts and configuration

Fixed instructions are visible in [prompt resources](../talk-to-data-service/src/main/resources/prompts). `TtdPrompts` loads generation, repair, guardrail, preparation and summary text. Request-specific schema, history and tool observations are assembled separately.

SQL prompts apply minimum group sizes only when the question requests them. The SQL validator normalizes literal equality and literal `IN` comparisons on text labels to `LOWER(...)`. Primary keys, foreign keys, identifier columns and column-to-column joins retain their original semantics. A response warning records this normalization.

| Setting | Purpose |
| --- | --- |
| `{LLM_MODEL_NAME:gemma4:26b}` | Local text model |
| `{OLLAMA_CONTEXT_LENGTH:32768}` | Runtime context budget |
| `{TTD_SQL_REASONING_ENABLED:true}` | Reasoning for preparation and SQL generation |
| `{LLM_MAX_TOKENS_SQL:8192}` | SQL output budget |
| `{TTD_AI_MAX_RETRIES:3}` | Configured retry control |
| `{QUERY_EXECUTION_TIMEOUT_SECONDS:120}` | Analytical query deadline |
| `{QUERY_HTTP_READ_TIMEOUT_MS:135000}` | Service response deadline; keep above the analytical deadline |
| `{QUERY_READONLY_WORK_MEM_MB:64}` | Domain query memory per database operation, bounded to 4–256 MiB |
| `{POSTGRES_SHM_SIZE:1g}` | Compose setting in `.env` for analytical PostgreSQL shared memory |

Compose supplies the analytical and HTTP query deadlines through `system.env`; standalone service fallbacks are 30 seconds and 35,000 milliseconds.

Repair, guardrails and summaries use fast mode. Reasoning text is not returned, logged or persisted. Numeric reasoning/answer sizes and provider counters support measurement; separate reasoning-token usage is unavailable.

## Safety and correctness

- Only allowlisted SELECT queries and safe functions pass validation. Analytical endpoints parse SQL independently, rejecting writes, locking queries and system access while preserving legal aliases and literal text. Database credentials cannot write.
- Availability policies restrict inactive data, including direct inspection and child surveillance results.
- Outer row caps preserve aggregate subquery and CTE input populations. Analytical endpoints enforce limits and timeouts again.
- CTE and derived-table projections are checked alongside their input columns. Generated relation aliases are quoted consistently before execution.
- Conversation reads, deletes and follow-ups enforce ownership and domain. Previous SQL comes from stored turns.
- SQLSTATE feedback uses bounded guidance, never raw SQL, literals or exception messages.
- Sample values are evidence, not default filters. Queries must not select a study/site/dataset unless requested.
- Structured responses must contain valid JSON. No regex repair rewrites returned SQL.

Clinical cultures use dataset/patient/culture identity; resistance breadth counts distinct antibiotics within that culture. Resistance uses Resistant readings over supplied S/I/R and excludes conflicts. Non-susceptibility includes Intermediate and is labelled separately. Class queries use stored class membership. Summaries receive the selected domain and report the query’s actual metric. Guardrails and valid SQL do not prove a correct answer; independent comparisons remain necessary.

See [service API](../talk-to-data-service/README.md), [storage](analytical-workspaces.md), [testing](testing.md) and [Ollama thinking](https://docs.ollama.com/capabilities/thinking).

Name inspection preserves literal punctuation and returns bounded token-matching candidates when a prefix has no matches. Tool responses report truncation and search scope; limited listings do not establish absence of a requested name. SQL repair stops if the proposed query is unchanged.
