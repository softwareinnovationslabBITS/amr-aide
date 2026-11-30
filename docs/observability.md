# Observability stack

Prometheus collects metrics, Promtail forwards container logs to Loki, and Grafana provides dashboards. These components run on the Compose network; only Grafana has a published host port by default.

## Components

| Component | Configuration | Storage and access |
| --- | --- | --- |
| Prometheus | [prometheus.yml](../prometheus.yml) | `prometheus-data`; internal port 9090 |
| Promtail | [promtail-config.yml](../promtail-config.yml) | Docker log/socket read mounts; `promtail-positions` |
| Loki | [loki-config.yml](../loki-config.yml) | `loki-data`; internal port 3100 |
| Grafana | [datasources](../grafana-datasources.yml) and [dashboards](../grafana-provisioning/dashboards) | `grafana-data`; host port `GRAFANA_HOST_PORT`, default 3001 |

Prometheus scrapes Spring `/actuator/prometheus`, inference `/metrics`, and supported broker/vector-store metrics. Scrape interval is 15 seconds and scrape timeout is 10 seconds in the supplied configuration. Prometheus retention comes from `PROMETHEUS_RETENTION_TIME`, default `7d`. RabbitMQ metrics on port 15692 require its Prometheus plugin; check enabled plugins when that scrape target is down.

Grafana provisions Loki and Prometheus data sources. `GRAFANA_USER`, `GRAFANA_PASSWORD` and `GRAFANA_EMAIL` configure the initial administrator. Anonymous access is disabled. The host port is published by Compose; access restrictions and external TLS belong in deployment configuration.

## Logs and correlation

Requests carry `X-Trace-ID`. Service logging includes trace context where supported, so a request can be followed from the gateway to preparation, analytical execution or notifications. `LOG_LEVEL` controls application verbosity. Model-call logs record sizes and provider counters rather than complete prompts or reasoning text.

Promtail needs access to the Docker socket and container logs. Those mounts are operational privileges and should remain on a controlled host. Raw uploaded records and credentials must not be copied into diagnostic reports.

## Inspecting a deployment

```bash
docker compose ps
docker compose logs --tail 100 ingestion-service
docker compose logs --tail 100 rabbitmq
```

Open Grafana at `http://localhost:3001` with the configured administrator account. Health checks use Spring `/actuator/health`, inference `/health`, Loki `/ready`, Prometheus `/-/healthy` and Grafana `/api/health`. Service health does not prove that a language model is installed or that a mapping is correct.

Job progress is separate from monitoring: the UI subscribes to authenticated SSE at `/api/job/uploads/{jobId}/progress/stream`. Refresh operations also expose progress streams. See [AI Ingestion](ai-ingestion.md) for the meaning of processing counters and checkpoints.
