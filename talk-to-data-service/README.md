# Talk-to-Data service

Translates Clinical and Surveillance questions into read-only analytical queries and summaries. Owns conversations, turns, question/SQL feedback and retrieval records; the analytical services own the queried data.

## Request and response

`POST /api/query/execute` accepts:

| Field | Meaning |
| --- | --- |
| `domain` | `CLINICAL` or `SURVEILLANCE`; Genomic querying is unavailable |
| `question` | Natural-language question |
| `maxRows` | Optional output-row limit, bounded by service/query controls |
| `conversationId` | Existing owned conversation for a follow-up; omitted for a new conversation |
| `previousQuestion`, `previousSql` | Optional client context; only stored conversation SQL is used as verified previous SQL. Use `conversationId` for follow-ups |

The response includes `domain`, validated `sql`, `columns`, `rows`, `summary`, optional `warnings`, `elapsedMs`, `conversationId` and inspection/execution context. The service checks ownership before loading stored context or calling the model.

Preparation can inspect schema, stored values, taxonomy aliases, source samples, retrieved knowledge and past queries. SQL passes AST checks, then the selected analytical service validates and executes it with read-only credentials. Bounded repair sees safe execution diagnostics. Returned rows support the summary. Correct syntax does not guarantee correct question scope or explanation.

## Other APIs

- `/api/query/conversations` lists/deletes the caller's conversations; `/{id}` reads/deletes an owned conversation.
- `/api/query/feedback` records question/SQL feedback.
- `/api/query/metadata/refresh` and `/status` maintain cached schema metadata.
- `/api/query/admin/vector/*` ingests, lists, searches and deletes retrieval documents. Maintenance operations require administrator access.

## Configuration

Supplied Compose values are listed below; standalone fallbacks are noted where different.

| Setting | Value | Purpose |
| --- | --- | --- |
| `TALK_TO_DATA_SERVICE_PORT` | 8084 | Internal HTTP port |
| `DB_URL`, `DB_USER`, `DB_PASSWORD` | TTD PostgreSQL; credentials required | Conversation/turn persistence |
| `JWT_SECRET` | Required | Forwarded identity verification and internal signing |
| `OLLAMA_BASE_URL`, `LLM_MODEL_NAME` | Internal Ollama URL; `gemma4:26b` | Generation model |
| `OLLAMA_CONTEXT_LENGTH` | 32768 tokens | Request context |
| `OLLAMA_CONNECT_TIMEOUT_MS`, `OLLAMA_READ_TIMEOUT_MS` | 10000 / 300000 ms | Model HTTP deadlines |
| `LLM_EMBEDDING_MODEL_NAME`, `QDRANT_URL` | `all-minilm`; internal Qdrant URL | Retrieval embeddings/storage |
| `TTD_SQL_REASONING_ENABLED` | `true` in example; service fallback `false` | Preparation/SQL reasoning |
| `LLM_MAX_TOKENS_SQL`, `LLM_MAX_TOKENS_SUMMARY` | 8192 / 256 tokens | SQL and explanation output |
| `TTD_AI_MAX_RETRIES` | 3 | Repair bound |
| `QUERY_MAX_ROWS` | 500 | Requested-result bound |
| `QUERY_HTTP_CONNECT_TIMEOUT_MS`, `QUERY_HTTP_READ_TIMEOUT_MS` | 2000 / 135000 ms; read fallback 35000 ms | Analytical API deadlines |
| `SURVEILLANCE_METADATA_URL`, `CLINICAL_METADATA_URL` | Domain `/metadata/schema` URLs | Domain schema inspection |
| `SURVEILLANCE_QUERY_URL`, `CLINICAL_QUERY_URL` | Domain `/query/execute` URLs | Read-only execution |
| `AI_SERVICE_USER_ID`, `AI_SERVICE_USER_EMAIL`, `AI_SERVICE_USER_ROLE` | `amr-ai-agent`, `ai-agent@local`, `ADMIN` | Trusted internal analytical identity |
| `INGESTION_SERVICE_URL` | Internal ingestion URL | Shared taxonomy resolution |
| `LOG_LEVEL` | `INFO` | Application logs |

Repair, guardrail and summary stages use fast mode. Fixed prompts are in [resources/prompts](src/main/resources/prompts). Secrets and operator overrides belong in `.env`; [deployment](../docs/deployment.md) explains precedence. Health and metrics use `/actuator/health` and `/actuator/prometheus`.

Service tests cover SQL handling, guardrails, ownership and prompt assembly without live model calls. [TTD](../docs/talk-to-data.md) documents query semantics; [testing](../docs/testing.md) separates smoke tests from source/reference accuracy evaluation.
