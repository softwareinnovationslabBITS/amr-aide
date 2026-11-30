# AMR AIDE

AMR AIDE (AI enabled Ingestion & Data Exploration) prepares microbiology datasets and provides Clinical and Surveillance analytics, natural-language querying and registered model inference.

Surveillance accepts one CSV. Clinical accepts one ZIP of related CSV tables with one antibiotic test per driving row. Administrators review generated mappings before ingestion; clinicians and analysts explore the prepared records through dashboards, raw-data views and Talk-to-Data.

## Run locally

Docker Compose is the primary deployment. The supplied Ollama service requires NVIDIA GPU access. Copy `.env.example` to `.env`, configure credentials and model settings, then follow [Deployment setup](docs/deployment.md) for startup and model installation.

The web interface is available at `http://localhost:3000` with the default host port. Sign in with the administrator credentials configured in `.env`.

## Documentation

1. [Overall architecture](docs/architecture.md)
2. [AI Ingestion](docs/ai-ingestion.md)
3. [Talk-to-Data](docs/talk-to-data.md)
4. [Analytical workspaces: Clinical and Surveillance](docs/analytical-workspaces.md)
5. [Model inference](docs/model-inference.md)
6. [Observability stack](docs/observability.md)
7. [Security setup and notifications](docs/security-and-notifications.md)
8. [Testing](docs/testing.md)
9. [Deployment setup, including local models](docs/deployment.md)
10. [UI guide](docs/ui-guide.md)

Each service directory contains its API, configuration and development instructions. [CONTRIBUTING.md](CONTRIBUTING.md) and [AGENTS.md](AGENTS.md) describe contribution and implementation practices. The project license is [GPL version 3](LICENSE).

Bundled drug, organism and gene dictionaries and reusable ingestion mappings are described in [reference data](ingestion-service/README.md#reference-data).
