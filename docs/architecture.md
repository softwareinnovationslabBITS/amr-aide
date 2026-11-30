# Overall architecture

AMR AIDE runs as independent services on a single-server Docker Compose deployment. The web application is the entry point. Spring Cloud Gateway routes authenticated requests to services; domain services own their databases. Kubernetes manifests provide an optional deployment layout.

## Services and ownership

| Component | Responsibility | State and dependencies |
| --- | --- | --- |
| Web Gateway | React screens; Nginx proxies HTTP and progress streams | Browser session; API gateway |
| Spring Cloud Gateway | JWT validation, identity forwarding and request limits | IAM; Redis |
| IAM | Accounts, passwords, OTP flows, token issuance and revocation | IAM PostgreSQL; Redis; notifications |
| Ingestion | Source profiling, mapping preparation, reviewed transformation and job control | Ingestion PostgreSQL; shared uploads; Ollama; RabbitMQ; Redis |
| Clinical analytics | Patient-linked facts, antibiograms, exposure summaries and raw data | Clinical PostgreSQL; Redis; RabbitMQ |
| Surveillance analytics | Isolates, susceptibility results, geography and temporal views | Surveillance PostgreSQL; Redis; RabbitMQ |
| Talk-to-Data | Conversation ownership, schema inspection, SQL generation and summaries | TTD PostgreSQL; analytical APIs; Ollama; Qdrant |
| Inference | Input validation and registered prediction adapters | Trained artifacts; shared activation-state file |
| Notifications | OTP, job lifecycle and administrator email | SMTP; IAM; Redis |
| Observability | Logs, metrics and dashboards | Prometheus; Promtail; Loki; Grafana |

Ingestion owns the editable drug and organism dictionaries. It publishes complete taxonomy snapshots through RabbitMQ after edits and periodically. Clinical and Surveillance keep local snapshots for ingestion and reporting; they do not call back into ingestion for reference lookups.

Genomic service scaffolding is retained in the source tree but is not part of the active Compose deployment or supported UI workflows.

```mermaid
flowchart LR
    Browser --> Web[Web Gateway]
    Web --> Gateway[API gateway]
    Gateway --> IAM
    Gateway --> Ingestion
    Gateway --> Clinical
    Gateway --> Surveillance
    Gateway --> TTD[Talk-to-Data]
    Gateway --> Inference
    Gateway --> Notifications
    Ingestion --> Broker[RabbitMQ]
    Broker --> Clinical
    Broker --> Surveillance
    Clinical --> Broker
    Surveillance --> Broker
    Broker --> Ingestion
    Ingestion --> Ollama
    TTD --> Ollama
    TTD --> Qdrant
    TTD --> Clinical
    TTD --> Surveillance
    IAM --> Notifications
```

## Communication

Browser requests use `/auth/*` and `/api/*` through Nginx and the API gateway. The gateway validates tokens, removes caller-supplied identity headers and signs the authenticated identity. Spring services verify that signature. The Flask inference service checks forwarded roles and relies on the private gateway/network boundary; its port is not published.

Ingestion preparation uses HTTP and local model requests. After approval, Groovy transforms streamed records in a reused worker JVM. Clinical joins use PostgreSQL staging. Persistent RabbitMQ batches carry canonical records to the owning analytical service. That service commits records and an idempotent receipt together, then publishes the outcome. Publisher confirmation and analytical commit are separate events.

TTD reads metadata and executes validated SQL through the selected analytical service, not through ingestion or a shared database connection. Read-only credentials and active-dataset policies apply to analytical execution.

Dataset controls, metadata and cache refresh use HTTP. Job and refresh progress use authenticated server-sent events. Redis distributes progress and supports token revocation, rate limits and analytical caches.

## Persistence

IAM, ingestion, Clinical, Surveillance and TTD use separate PostgreSQL databases. Shared storage holds staged inputs and inference activation state. Ollama and Qdrant persist their own files under `temp/`. Database tables, materialized views and API metadata have explicit owners; services do not write another service's tables.

Only completed, activated datasets participate in analytical views. Cancellation retains partial data inactive. View refresh and cache invalidation accompany availability changes.

[Deployment](deployment.md) describes ports and storage. [Security](security-and-notifications.md) describes authentication boundaries. [Observability](observability.md) describes logs, metrics and progress inspection.
