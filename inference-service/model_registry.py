"""Model registry and runtime activation state for inference models."""

from __future__ import annotations

from concurrent.futures import ThreadPoolExecutor, TimeoutError as FuturesTimeout
from importlib import import_module
import json
import logging
import os
import threading
from typing import Any, Dict, List, Optional, Protocol, Tuple

import pandas as pd

from models.index import REGISTERED_MODELS

logger = logging.getLogger(__name__)

_STATE_FILE = os.getenv(
    "MODEL_STATE_FILE",
    os.path.join(os.path.dirname(os.path.abspath(__file__)), "models", "state.json"),
)
_PREDICT_TIMEOUT = int(os.getenv("MODEL_PREDICT_TIMEOUT", "30"))
_MAX_WORKERS = int(os.getenv("MODEL_PREDICT_MAX_WORKERS", "8"))
_SUPPORTED_TYPES = {"SURVEILLANCE", "CLINICAL", "GENOMIC"}


class ModelNotFoundError(Exception):
    pass


class ModelRunner(Protocol):
    @property
    def model_file_path(self) -> str: ...

    def load(self) -> None: ...

    def predict(self, input_df_onehot: pd.DataFrame) -> Dict[str, Any]: ...


class ModelRegistry:
    """Tracks available models, active state, and concurrent prediction runs."""

    def __init__(self, state_file_path: str) -> None:
        self._lock = threading.Lock()
        self._state_file_path = state_file_path
        self._runners: Dict[str, ModelRunner] = {}
        self._models_by_id = self._build_registry()

    def _build_registry(self) -> Dict[str, Dict[str, Any]]:
        models: Dict[str, Dict[str, Any]] = {}
        for item in REGISTERED_MODELS:
            model_id = str(item.get("id", "")).strip()
            if not model_id:
                raise ValueError(
                    "Each model in models/index.py must define a non-empty 'id'"
                )
            if model_id in models:
                raise ValueError(f"Duplicate model id in models/index.py: {model_id}")

            model_type = str(item.get("type", "")).upper().strip()
            if model_type not in _SUPPORTED_TYPES:
                raise ValueError(
                    f"Invalid model type '{model_type}' for model id '{model_id}'"
                )

            folder_name = str(item.get("folder", "")).strip()
            if not folder_name:
                raise ValueError(f"Model '{model_id}' must define 'folder'")

            module_name = str(item.get("module", "")).strip()
            factory_name = str(item.get("factory", "")).strip()
            if not module_name or not factory_name:
                raise ValueError(
                    f"Model '{model_id}' must define 'module' and 'factory'"
                )

            models[model_id] = {
                "id": model_id,
                "name": str(item.get("name", model_id)).strip() or model_id,
                "type": model_type,
                "folder": folder_name,
                "module": module_name,
                "factory": factory_name,
                "pickleFile": str(item.get("pickleFile", "model.pkl")).strip()
                or "model.pkl",
            }

        return models

    def _load_state(self) -> Dict[str, Any]:
        os.makedirs(os.path.dirname(self._state_file_path), exist_ok=True)
        if not os.path.exists(self._state_file_path):
            seed_file = os.path.join(
                os.path.dirname(os.path.abspath(__file__)), "models", "state.json"
            )
            if os.path.exists(seed_file):
                try:
                    with open(seed_file, "r", encoding="utf-8") as sf:
                        seed_data = json.load(sf)
                        default_state = {
                            "activeModelIds": seed_data.get(
                                "activeModelIds", list(self._models_by_id.keys())
                            )
                        }
                except Exception:
                    default_state = {"activeModelIds": list(self._models_by_id.keys())}
            else:
                default_state = {"activeModelIds": list(self._models_by_id.keys())}
            self._save_state(default_state)
            return default_state

        with open(self._state_file_path, "r", encoding="utf-8") as fh:
            raw = json.load(fh)

        active = raw.get("activeModelIds", [])
        if not isinstance(active, list):
            raise ValueError(
                "Model activation state must contain an activeModelIds list"
            )

        return {
            "activeModelIds": [
                m for m in active if isinstance(m, str) and m in self._models_by_id
            ],
        }

    def _save_state(self, state: Dict[str, Any]) -> None:
        temp_file = f"{self._state_file_path}.tmp"
        with open(temp_file, "w", encoding="utf-8") as fh:
            json.dump(state, fh, indent=2)
        os.replace(temp_file, self._state_file_path)

    def _resolve_model_dir(self, model_id: str) -> str:
        item = self._models_by_id[model_id]
        return os.path.join(
            os.path.dirname(os.path.abspath(__file__)), "models", item["folder"]
        )

    def _resolve_pickle_path(self, model_id: str) -> Optional[str]:
        item = self._models_by_id[model_id]
        direct = os.path.join(self._resolve_model_dir(model_id), item["pickleFile"])
        if os.path.isfile(direct):
            return direct
        if os.path.isfile(direct + ".gz"):
            return direct + ".gz"
        return direct

    def _create_runner(self, model_id: str) -> ModelRunner:
        item = self._models_by_id[model_id]
        module = import_module(item["module"])
        factory = getattr(module, item["factory"])
        runner = factory(
            model_dir=self._resolve_model_dir(model_id), pickle_file=item["pickleFile"]
        )
        return runner

    def _get_or_load_runner(self, model_id: str) -> ModelRunner:
        with self._lock:
            existing = self._runners.get(model_id)
            if existing is not None:
                return existing
            # Loading outside the lock can allocate duplicate large models for concurrent requests.
            runner = self._create_runner(model_id)
            runner.load()
            self._runners[model_id] = runner
            return runner

    def _record_status(self, model_id: str, is_active: bool) -> None:
        with self._lock:
            state = self._load_state()
            active_ids = set(state["activeModelIds"])

            if is_active:
                active_ids.add(model_id)
            else:
                active_ids.discard(model_id)

            state["activeModelIds"] = sorted(active_ids)
            self._save_state(state)
        logger.info(
            "Model activation updated",
            extra={"model_id": model_id, "active": is_active},
        )

    def _status_for_model(self, model_id: str, state: Dict[str, Any]) -> str:
        active_ids = set(state["activeModelIds"])
        return "active" if model_id in active_ids else "inactive"

    def _to_record(self, model_id: str, state: Dict[str, Any]) -> Dict[str, Any]:
        item = self._models_by_id[model_id]
        pickle_path = self._resolve_pickle_path(model_id)
        model_size = (
            os.path.getsize(pickle_path)
            if (pickle_path and os.path.isfile(pickle_path))
            else 0
        )
        status = (
            self._status_for_model(model_id, state) if model_size else "unavailable"
        )

        return {
            "id": item["id"],
            "modelName": item["name"],
            "modelType": item["type"],
            "modelSize": model_size,
            "status": status,
        }

    def list_models(self) -> List[Dict[str, Any]]:
        """Return all registered models with their current activation status."""

        with self._lock:
            state = self._load_state()

        records = [self._to_record(model_id, state) for model_id in self._models_by_id]
        return sorted(records, key=lambda r: (r["modelName"], r["id"]))

    def _ensure_model_exists(self, model_id: str) -> None:
        if model_id not in self._models_by_id:
            raise ModelNotFoundError(model_id)

    def activate_model(self, model_id: str) -> Dict[str, Any]:
        """Load a model runner and mark the model active."""

        self._ensure_model_exists(model_id)

        model_path = self._resolve_pickle_path(model_id)
        if not model_path or not os.path.isfile(model_path):
            raise ValueError(
                f"Model artifact missing: models/{self._models_by_id[model_id]['folder']}/{self._models_by_id[model_id]['pickleFile']}"
            )
        self._get_or_load_runner(model_id)

        self._record_status(model_id, is_active=True)
        with self._lock:
            state = self._load_state()
        return self._to_record(model_id, state)

    def deactivate_model(self, model_id: str) -> Dict[str, Any]:
        """Unload a model runner and mark the model inactive."""

        self._ensure_model_exists(model_id)

        with self._lock:
            self._runners.pop(model_id, None)
        self._record_status(model_id, is_active=False)

        with self._lock:
            state = self._load_state()
        return self._to_record(model_id, state)

    def _active_models_by_type(self, model_type: str) -> List[Dict[str, Any]]:
        with self._lock:
            state = self._load_state()
        active_ids = set(state["activeModelIds"])

        return [
            item
            for item in self._models_by_id.values()
            if item["id"] in active_ids and item["type"] == model_type.upper()
        ]

    def _predict_single(
        self, item: Dict[str, Any], input_df_onehot: pd.DataFrame
    ) -> Dict[str, Any]:
        runner = self._get_or_load_runner(item["id"])
        result = runner.predict(input_df_onehot)
        if "predictedClass" not in result:
            raise ValueError("Runner result must include 'predictedClass'")

        payload = {
            "modelId": item["id"],
            "modelName": item["name"],
            "predictedClass": result["predictedClass"],
        }
        if "probabilities" in result:
            payload["probabilities"] = result["probabilities"]
        return payload

    def predict_all(
        self,
        model_type: str,
        input_df_onehot: pd.DataFrame,
    ) -> Tuple[List[Dict[str, Any]], List[Dict[str, Any]], int]:
        """Run prediction for every active model of the requested type."""

        active_models = self._active_models_by_type(model_type)
        if not active_models:
            return [], [], 0

        successes: List[Dict[str, Any]] = []
        errors: List[Dict[str, Any]] = []

        with ThreadPoolExecutor(
            max_workers=min(len(active_models), _MAX_WORKERS)
        ) as executor:
            futures = {
                executor.submit(self._predict_single, item, input_df_onehot): item
                for item in active_models
            }
            for future, item in futures.items():
                try:
                    successes.append(future.result(timeout=_PREDICT_TIMEOUT))
                except FuturesTimeout:
                    message = f"Prediction timed out after {_PREDICT_TIMEOUT}s"
                    errors.append(
                        {
                            "modelId": item["id"],
                            "modelName": item["name"],
                            "error": message,
                        }
                    )
                except Exception as exc:
                    message = str(exc)
                    errors.append(
                        {
                            "modelId": item["id"],
                            "modelName": item["name"],
                            "error": message,
                        }
                    )

        return successes, errors, len(active_models)


model_registry = ModelRegistry(_STATE_FILE)
