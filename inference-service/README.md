# Inference service

Flask API for registered prediction models. Validates inputs against domain schemas, loads active adapters, applies model-specific preprocessing and returns predictions/errors. Clinical and Surveillance each register two models; Genomic prediction is unavailable.

## APIs and fields

| Operation | Input/output |
| --- | --- |
| `GET /api/inference/schema/{type}` | Input field/category schema for `clinical` or `surveillance` |
| `POST /api/inference/predict/{type}` | Schema-defined JSON fields; normalized input, predictions, per-model errors and `activeModelCount` |
| `GET /api/inference/models` | Registered models, installed sizes and activation state |
| `PUT /api/inference/models/{id}/activate` or `/deactivate` | Administrator state change; unavailable artifacts cannot be activated |
| `GET /health`, `/metrics` | Health and Prometheus metrics |

Requests contain one JSON object and have a fixed 2 MiB body limit. Inputs come from the selected schema; adapter encodings and thresholds differ. An empty active-model set produces an empty prediction list. Registration is in [models/index.py](models/index.py); artifact paths and preprocessing are described in [model inference](../docs/model-inference.md).

The service trusts gateway-forwarded user-role headers on the private Compose network. It does not verify the Spring HMAC identity signature itself. Do not publish its internal HTTP port directly.

## Configuration

| Setting | Value | Purpose |
| --- | --- | --- |
| `MODEL_STATE_FILE` | Compose: `/shared/inference/model_state.json`; standalone fallback: `models/state.json` within the service | Writable activation state; bundled state seeds a missing file |
| `INFERENCE_WORKERS` | Compose command default 1 | Gunicorn worker processes; set in `.env` to override |
| `INFERENCE_THREADS` | Compose command default 4 | Threads per process |
| `INFERENCE_TIMEOUT` | Compose command default 120 seconds | Gunicorn request timeout |
| `MODEL_PREDICT_MAX_WORKERS` | 8 | Maximum concurrent adapter-dispatch workers |
| `MODEL_PREDICT_TIMEOUT` | 30 seconds | Per-model wait limit |
| `SERVICE_NAME`, `LOG_LEVEL` | `inference-service`, `INFO` | Structured logging and metric labels |

Gunicorn binds internal port 5001 in Compose. The models directory is mounted read-only; state uses shared storage and temporary decompression uses `/tmp`. The container root filesystem is read-only. More Gunicorn processes duplicate large model memory and hold separate in-memory adapters/state.

Initial loading is synchronized within a process. Compressed XGBoost artifacts stream through a temporary file removed after loading or failure. Only trusted serialized artifacts should be loaded. Existing artifacts may emit dependency-version warnings; successful functional checks do not establish training-environment parity or predictive accuracy.

Image-build tests cover Clinical age preprocessing, compressed-model loading/cleanup and concurrent initialization. [Testing](../docs/testing.md) describes explicit live prediction and activation checks. No Ollama request is involved in prediction adapters.
