# Deployment Setup

Step-by-step instructions for deploying the AMR AIDE platform using Docker Compose.

---

## 1. Prerequisites

- **OS**: Linux (recommended) or WSL2 on Windows with Docker engine installed.
- **Hardware**:
  - **GPU**: NVIDIA GPU (e.g., L4 with 24 GB VRAM or RTX series) with [NVIDIA Container Toolkit](https://docs.nvidia.com/datacenter/cloud-native/container-toolkit/latest/install-guide.html) installed.
  - **RAM**: Minimum 16 GB system memory (32 GB recommended).
  - **Disk**: 40+ GB free storage for model weights, databases, and Docker images.
- **Software**: Docker Compose v2.20+.

Verify NVIDIA runtime in Docker:
```bash
docker run --rm --gpus all nvidia/cuda:12.4.1-base-ubuntu22.04 nvidia-smi
```

---

## 2. Environment Configuration

### Step 2.1: Create `.env` file
Copy the environment template:
```bash
cp .env.example .env
```

### Step 2.2: Configure Secrets & Credentials
Edit `.env`:
1. **Passwords**: Replace placeholder passwords for PostgreSQL, Redis, RabbitMQ, and Grafana.
   ```bash
   # Generate strong passwords:
   openssl rand -hex 24
   ```
2. **JWT Secret**: Generate a 64-byte base64 secret:
   ```bash
   openssl rand -base64 64
   ```
3. **Local Testing / Offline Mode** (optional):
   To run without an external SMTP server:
   ```dotenv
   AUTH_OTP_ENABLED=false
   INGESTION_EMAIL_NOTIFICATIONS_ENABLED=false
   ```
4. **AI Model Selection**:
   Ensure the active model and context are set:
   ```dotenv
   LLM_MODEL_NAME=gemma4:26b
   LLM_EMBEDDING_MODEL_NAME=all-minilm
   OLLAMA_CONTEXT_LENGTH=32768
   INGESTION_AI_CONTEXT_TOKENS=32768
   ```

---

## 3. Build and Start Services

### Step 3.1: Build Container Images
Build images sequentially to manage memory usage during compilation:
```bash
docker compose --parallel 1 build
```

### Step 3.2: Launch the Stack
Start all services in detached mode and wait for healthchecks:
```bash
docker compose up -d --wait
```

### Step 3.3: Verify Container Health
Check that all core services report `healthy`:
```bash
docker compose ps
```

---

## 4. Install Models in the Ollama Container

Once the `ollama` container is running, pull the LLM and embedding models into its persistent volume (`./temp/ollama`):

### Step 4.1: Pull Required Models
```bash
# 1. Pull the primary generation LLM (Gemma 4 26B)
docker compose exec -T ollama ollama pull gemma4:26b

# 2. Pull the embedding model for Talk-to-Data semantic retrieval
docker compose exec -T ollama ollama pull all-minilm
```

### Step 4.2: Verify Installed Models
```bash
docker compose exec -T ollama ollama list
```

---

## 5. Access the Platform

| Interface | URL | Default Credentials | Description |
|---|---|---|---|
| **Web Gateway UI** | [http://localhost:3000](http://localhost:3000) | `admin@amr.dev` / `ADMIN_PASSWORD` | Main dashboard, Ingestion Studio & Talk-To-Data |
| **Grafana Monitoring** | [http://localhost:3001](http://localhost:3001) | `admin` / `GRAFANA_PASSWORD` | System telemetry, model latencies, JVM & queue metrics |

---

## 6. Maintenance & Useful Commands

### View Service Logs
```bash
# Stream logs for a specific service
docker compose logs -f ingestion-service
docker compose logs -f talk-to-data-service
docker compose logs -f ollama

# View last 100 lines
docker compose logs --tail 100 <service-name>
```

### Stop Services
```bash
# Stop containers (preserves database and model volumes)
docker compose stop

# Stop and remove containers and network (preserves volumes)
docker compose down

# FULL RESET: Remove containers, networks, and database volumes
# WARNING: Deletes all staged and ingested PostgreSQL database records!
docker compose down -v
```

---

## 7. Model & Context Reference

| Variable | Configured Value | Scope / Usage |
|---|---|---|
| `LLM_MODEL_NAME` | `gemma4:26b` | Autonomous schema mapping and Talk-to-Data Text-to-SQL |
| `LLM_EMBEDDING_MODEL_NAME` | `all-minilm` | Semantic search and schema exemplar retrieval |
| `OLLAMA_CONTEXT_LENGTH` | `32768` | Ollama context window size |
| `INGESTION_AI_CONTEXT_TOKENS` | `32768` | Context limit allocated for multi-file profiling |
| `INGESTION_AI_MAX_OUTPUT_TOKENS` | `16384` | Max Groovy script generation token budget |
| `LLM_MAX_TOKENS_SQL` | `8192` | SQL query output token budget |
| `OLLAMA_NUM_PARALLEL` | `1` | Strict single-request queueing for deterministic GPU execution |
