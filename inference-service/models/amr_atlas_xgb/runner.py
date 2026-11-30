"""Runner for the AMR Atlas XGBoost inference bundle."""

from __future__ import annotations

from typing import Any, Dict, List
import os
import pickle

import numpy as np
import pandas as pd


class AtlasXgbRunner:
    """Loads the XGBoost bundle and produces a single prediction result."""

    def __init__(self, model_dir: str, pickle_file: str) -> None:
        self._model_dir = model_dir
        self._pickle_file = pickle_file
        self._model: Any = None
        self._label_encoder: Any = None
        self._feature_columns: List[str] = []

    @property
    def model_file_path(self) -> str:
        """Return the on-disk path to the model bundle."""

        return os.path.join(self._model_dir, self._pickle_file)

    def load(self) -> None:
        """Load the model bundle, label encoder, and feature columns."""

        with open(self.model_file_path, "rb") as fh:
            payload = pickle.load(fh)

        if isinstance(payload, dict):
            model = payload.get("model")
            label_encoder = payload.get("label_encoder")
            feature_columns = payload.get("feature_columns") or getattr(model, "feature_names_in_", [])
        else:
            model = payload
            label_encoder = getattr(payload, "label_encoder", None)
            feature_columns = getattr(model, "feature_names_in_", [])

        if model is None:
            raise ValueError("Atlas XGB bundle must contain a model object")

        if hasattr(feature_columns, "tolist"):
            feature_columns = feature_columns.tolist()

        feature_columns = [str(value) for value in feature_columns if str(value).strip()]
        if not feature_columns:
            raise ValueError("Atlas XGB model must expose feature columns")

        self._model = model
        self._label_encoder = label_encoder
        self._feature_columns = list(feature_columns)

    def _ensure_loaded(self) -> None:
        """Load the bundle on demand if it has not been initialized yet."""

        if self._model is None:
            self.load()

    def _decode_labels(self, raw_classes: Any) -> List[str]:
        """Convert model class labels to display strings."""

        classes = list(raw_classes)
        if self._label_encoder is not None:
            numeric = np.asarray(classes)
            if np.issubdtype(numeric.dtype, np.integer):
                decoded = self._label_encoder.inverse_transform(numeric)
                return [str(value) for value in decoded]
        return [str(value) for value in classes]

    def predict(self, input_df_onehot: pd.DataFrame) -> Dict[str, Any]:
        """Run inference against a one-row one-hot input frame."""

        self._ensure_loaded()

        aligned = input_df_onehot.reindex(columns=self._feature_columns, fill_value=0.0)
        aligned = aligned.astype("float32")

        raw_prediction = self._model.predict(aligned)
        predicted_class = str(raw_prediction[0])
        if self._label_encoder is not None:
            predicted_class = str(self._label_encoder.inverse_transform(raw_prediction)[0])

        result: Dict[str, Any] = {"predictedClass": predicted_class}

        if hasattr(self._model, "predict_proba") and hasattr(self._model, "classes_"):
            probabilities = self._model.predict_proba(aligned)
            if probabilities.ndim == 2 and probabilities.shape[0] == 1:
                labels = self._decode_labels(self._model.classes_)
                if len(labels) == probabilities.shape[1]:
                    result["probabilities"] = {
                        label: round(float(np.clip(probability, 0.0, 1.0)), 4)
                        for label, probability in zip(labels, probabilities[0].tolist())
                    }

        return result


def create_runner(model_dir: str, pickle_file: str) -> AtlasXgbRunner:
    """Factory used by the registry to construct this runner."""

    return AtlasXgbRunner(model_dir=model_dir, pickle_file=pickle_file)
