# AMR AIDE

AMR AIDE (Assisted Ingestion and Data Exploration) is an open-source platform for importing and analyzing antimicrobial resistance data. It uses AI to inspect source files, identify relevant fields, and generate mappings to a common data structure. It accepts one CSV for Surveillance or one ZIP of related CSV tables for Clinical.

Users can compare antibiotic susceptibility patterns through clinical antibiograms, explore geographic trends on surveillance maps, and browse or export filtered records. Talk-to-Data answers plain-language questions using read-only database queries.

## Features

- Automatic field mapping for Clinical and Surveillance data
- Clinical ingestion from related CSV tables
- Clinical antibiograms and geographic surveillance maps
- Plain-language queries with Talk-to-Data
- Filterable data tables and CSV export
- Docker Compose setup and optional Kubernetes manifests
- Local language models through Ollama for ingestion and Talk-to-Data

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
