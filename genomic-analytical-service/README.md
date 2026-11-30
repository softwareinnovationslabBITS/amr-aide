# Genomic service foundation

Retains Spring, persistence and security scaffolding for a future Genomic domain. It is not included in the active Compose deployment, and Genomic ingestion, dashboards, prediction and TTD are not supported product workflows.

`WgsController` contains health, cache and batch scaffolding under `/api/genomic`. These endpoints do not provide a verified end-to-end Genomic workspace. Do not enable the UI on that basis.

## Existing configuration

| Setting | Purpose |
| --- | --- |
| `server.port` | Fixed at 8087 in application properties |
| `DB_URL`, `DB_USER`, `DB_PASSWORD` | Genomic PostgreSQL connection if the scaffold is run independently |
| `REDIS_HOST`, `REDIS_PORT`, `REDIS_PASSWORD` | Cache connection |
| `RABBITMQ_USER`, `RABBITMQ_PASSWORD` | Declared broker credentials |
| `JWT_SECRET` | Trusted identity verification |
| `SPRING_JPA_SHOW_SQL`, `LOG_LEVEL` | SQL/application logging |

There is no active default database container or storage workflow for this service. Its Java tests validate the existing scaffold only. See [overall architecture](../docs/architecture.md) for supported services and [testing](../docs/testing.md) for test scope.
