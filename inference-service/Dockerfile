FROM python:3.11-slim AS build

WORKDIR /app

RUN apt-get update && apt-get install -y --no-install-recommends curl && rm -rf /var/lib/apt/lists/*

COPY requirements.txt .
RUN --mount=type=cache,target=/root/.cache/pip \
    pip install --index-url https://mirrors.aliyun.com/pypi/simple/ \
                --extra-index-url https://pypi.org/simple/ \
                --retries 5 --default-timeout=100 -r requirements.txt

COPY . .

RUN python -m unittest discover -s tests -p "test_*.py"

FROM python:3.11-slim

WORKDIR /app

RUN apt-get update && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd -r appgroup && useradd -r -g appgroup -d /app appuser \
    && mkdir -p /models && chown appuser:appgroup /app /models

COPY --from=build /usr/local /usr/local
COPY --from=build --chown=appuser:appgroup /app/app.py /app/model_registry.py /app/schemas.py /app/security_utils.py ./
COPY --from=build --chown=appuser:appgroup /app/models ./models
COPY --from=build --chown=appuser:appgroup /app/schemas ./schemas

USER appuser

HEALTHCHECK --interval=10s --timeout=5s --start-period=5s --retries=3 \
    CMD curl -f http://localhost:5001/health || exit 1

EXPOSE 5001

CMD ["gunicorn", "--preload", "--worker-class", "gthread", "--threads", "4", "--bind", "0.0.0.0:5001", "--timeout", "120", "app:app"]
