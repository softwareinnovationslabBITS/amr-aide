"""Schema loader for inference request validation payloads."""

import json
import logging
import os
from dataclasses import dataclass, field
from typing import Dict, List

logger = logging.getLogger(__name__)

_SCHEMAS_DIR = os.path.join(os.path.dirname(os.path.abspath(__file__)), "schemas")


@dataclass(frozen=True)
class PredictionSchema:
    """Describes the allowed input fields and outputs for a prediction type."""

    prediction_type: str
    input_fields: Dict[str, List[str]]
    output_classes: List[str]
    raw_columns: List[str] = field(default_factory=list)


def _load_schema_file(file_path: str) -> PredictionSchema:
    """Load a single prediction schema definition from JSON."""

    with open(file_path, "r", encoding="utf-8") as fh:
        data = json.load(fh)

    prediction_type = data["predictionType"]
    input_fields = data.get("inputFields", {})
    output_classes = data.get("outputClasses", [])
    raw_columns = list(input_fields.keys())

    return PredictionSchema(
        prediction_type=prediction_type,
        input_fields=input_fields,
        output_classes=output_classes,
        raw_columns=raw_columns,
    )


def _load_all_schemas() -> Dict[str, PredictionSchema]:
    """Load every schema JSON file from the schemas directory."""

    schemas: Dict[str, PredictionSchema] = {}

    if not os.path.isdir(_SCHEMAS_DIR):
        logger.warning("Schema directory not found: %s", _SCHEMAS_DIR)
        return schemas

    for filename in sorted(os.listdir(_SCHEMAS_DIR)):
        if not filename.endswith(".json"):
            continue
        file_path = os.path.join(_SCHEMAS_DIR, filename)
        try:
            schema = _load_schema_file(file_path)
            key = schema.prediction_type.upper()
            schemas[key] = schema
            logger.info(
                "Loaded schema '%s' from %s (%d input fields, %d output classes)",
                key, filename, len(schema.input_fields), len(schema.output_classes),
            )
        except Exception as exc:
            logger.error("Failed to load schema from %s: %s", filename, exc)

    return schemas


SCHEMAS: Dict[str, PredictionSchema] = _load_all_schemas()


def get_schema(prediction_type: str) -> PredictionSchema:
    """Return the schema for the requested prediction type."""

    key = prediction_type.upper()
    if key not in SCHEMAS:
        raise ValueError(
            f"Unknown prediction type '{prediction_type}'. "
            f"Supported: {list(SCHEMAS.keys())}"
        )
    return SCHEMAS[key]
