"""Inference service API for model activation, schema lookup, and predictions."""

from flask import Flask, jsonify, request, g
from security_utils import log_request_context, require_admin, require_role
from schemas import get_schema
from model_registry import model_registry, ModelNotFoundError
import logging
import os
import uuid
import time
import pandas as pd
from pythonjsonlogger import jsonlogger
from prometheus_client import Counter, Histogram, generate_latest, CONTENT_TYPE_LATEST

SERVICE_NAME = os.getenv("SERVICE_NAME", "inference-service")
LOG_LEVEL = os.getenv("LOG_LEVEL", "INFO")


class _TraceIdFilter(logging.Filter):
    """Attach the current request trace ID to log records."""

    def filter(self, record):
        try:
            record.trace_id = g.get('trace_id', '-')
        except RuntimeError:
            record.trace_id = '-'
        return True


def _setup_logging():
    """Configure structured JSON logging with trace ID propagation."""

    handler = logging.StreamHandler()
    formatter = jsonlogger.JsonFormatter(
        fmt="%(asctime)s %(levelname)s %(name)s %(message)s %(trace_id)s",
        rename_fields={"asctime": "@timestamp", "levelname": "level", "name": "logger"},
        static_fields={"service": SERVICE_NAME},
    )
    handler.setFormatter(formatter)
    handler.addFilter(_TraceIdFilter())
    root = logging.getLogger()
    root.handlers.clear()
    root.addHandler(handler)
    root.setLevel(getattr(logging, LOG_LEVEL.upper(), logging.INFO))


_setup_logging()
logger = logging.getLogger(__name__)

app = Flask(__name__)
app.config['MAX_CONTENT_LENGTH'] = 2 * 1024 * 1024

REQUEST_COUNT = Counter(
    "http_requests_total",
    "Total HTTP requests",
    ["service", "method", "endpoint", "status"],
)
REQUEST_LATENCY = Histogram(
    "http_request_duration_seconds",
    "HTTP request latency in seconds",
    ["service", "method", "endpoint"],
)


@app.before_request
def before_request():
    """Initialize request-scoped trace metadata and timing state."""

    trace_id = request.headers.get("X-Trace-ID") or uuid.uuid4().hex[:16]
    g.trace_id = trace_id
    g.request_started_at = time.perf_counter()
    log_request_context()


@app.after_request
def after_request(response):
    """Record request metrics after each response is produced."""

    endpoint = request.endpoint or "unknown"
    elapsed = max(time.perf_counter() - getattr(g, 'request_started_at', time.perf_counter()), 0.0)
    REQUEST_COUNT.labels(SERVICE_NAME, request.method, endpoint, str(response.status_code)).inc()
    REQUEST_LATENCY.labels(SERVICE_NAME, request.method, endpoint).observe(elapsed)
    return response


@app.route("/health", methods=["GET"])
def health():
    """Return a lightweight health check response."""

    return jsonify({"status": "Inference Service is running"}), 200


@app.route("/metrics", methods=["GET"])
def metrics():
    """Expose Prometheus metrics for scraping."""

    return generate_latest(), 200, {"Content-Type": CONTENT_TYPE_LATEST}


@app.route("/api/inference/models", methods=["GET"])
@require_admin
def list_models():
    """Return the configured models and their active state."""

    return jsonify(model_registry.list_models()), 200


@app.route("/api/inference/models/<string:model_id>/activate", methods=["PUT"])
@require_admin
def activate_model(model_id):
    """Activate the requested model for prediction requests."""

    try:
        record = model_registry.activate_model(model_id)
    except ModelNotFoundError:
        return jsonify({"error": "Model not found"}), 404
    except Exception as exc:
        logger.error("Model activation failed", extra={"model_id": model_id, "error": str(exc)})
        return jsonify({"error": f"Failed to activate model: {exc}"}), 400
    return jsonify(record), 200


@app.route("/api/inference/models/<string:model_id>/deactivate", methods=["PUT"])
@require_admin
def deactivate_model(model_id):
    """Deactivate the requested model and unload its runner."""

    try:
        record = model_registry.deactivate_model(model_id)
    except ModelNotFoundError:
        return jsonify({"error": "Model not found"}), 404
    return jsonify(record), 200


@app.route("/api/inference/schema/<string:prediction_type>", methods=["GET"])
@require_role('ADMIN', 'VIEWER')
def get_prediction_schema(prediction_type):
    """Return the allowed input fields and output classes for a prediction type."""

    try:
        schema = get_schema(prediction_type)
    except ValueError as exc:
        return jsonify({"error": str(exc)}), 400

    return jsonify(
        {
            "predictionType": prediction_type.upper(),
            "inputFields": schema.input_fields,
            "outputClasses": schema.output_classes,
        }
    ), 200


@app.route("/api/inference/predict/<string:prediction_type>", methods=["POST"])
@require_role('ADMIN', 'VIEWER')
def predict(prediction_type):
    """Validate input and fan out inference across all active models."""

    prediction_type = prediction_type.upper()

    body = request.get_json(silent=True)
    if not isinstance(body, dict):
        return jsonify({"error": "Request body must be a JSON object"}), 400

    try:
        schema = get_schema(prediction_type)
    except ValueError as exc:
        return jsonify({"error": str(exc)}), 400

    expected_fields = set(schema.input_fields)
    provided_fields = set(body)
    unexpected_fields = sorted(provided_fields - expected_fields)
    if unexpected_fields:
        return jsonify({
            "error": "Input validation failed",
            "details": [f"Unexpected field(s): {', '.join(unexpected_fields)}"],
        }), 400

    normalized_input = {
        key: (value.strip() if isinstance(value, str) else value)
        for key, value in body.items()
    }

    errors = []
    for field_name, allowed_values in schema.input_fields.items():
        raw_value = normalized_input.get(field_name)
        value = raw_value.strip() if isinstance(raw_value, str) else raw_value
        if value is None or value == "":
            errors.append(f"Missing required field: '{field_name}'")
        elif value not in allowed_values:
            errors.append(f"Invalid value for '{field_name}': '{value}'")
        else:
            normalized_input[field_name] = value

    if errors:
        return jsonify({"error": "Input validation failed", "details": errors}), 400

    input_df = pd.DataFrame([normalized_input])
    input_onehot = pd.get_dummies(input_df, dtype="float32")
    input_onehot.attrs["raw_dict"] = normalized_input
    input_onehot.attrs["raw_df"] = input_df

    successes, pred_errors, active_count = model_registry.predict_all(prediction_type, input_onehot)
    if active_count == 0:
        return jsonify({
            "predictionType": prediction_type,
            "input": normalized_input,
            "predictions": [],
            "errors": [],
            "activeModelCount": 0,
            "message": "No active models available for this prediction type",
        }), 200

    logger.info("Prediction complete", extra={
        "prediction_type": prediction_type,
        "active_models": active_count,
        "successes": len(successes),
        "errors": len(pred_errors),
    })

    return jsonify({
        "predictionType": prediction_type,
        "input": normalized_input,
        "predictions": successes,
        "errors": pred_errors,
        "activeModelCount": active_count,
    }), 200


