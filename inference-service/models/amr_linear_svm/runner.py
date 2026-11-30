"""Runner for the AMR linear SVM inference bundle."""

from __future__ import annotations

from typing import Any, Dict, List
import os
import pickle

import numpy as np
import pandas as pd


class BundleModelRunner:
    """Loads the SVM bundle and produces predictions with calibrated probabilities."""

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
            bundle = pickle.load(fh)

        model = bundle["model"]
        label_encoder = bundle.get("label_encoder")
        feature_columns = bundle["feature_columns"]

        if hasattr(feature_columns, "tolist"):
            feature_columns = feature_columns.tolist()

        feature_columns = [str(v) for v in feature_columns if str(v).strip()]

        if not feature_columns:
            raise ValueError("Model must expose feature_columns or feature_names_in_")

        self._model = model
        self._label_encoder = label_encoder
        self._feature_columns = list(feature_columns)

    def _ensure_loaded(self) -> None:
        """Load the bundle on demand if it has not been initialized yet."""

        if self._model is None:
            self.load()

    def _decode_model_classes(self, raw_classes: Any) -> List[str]:
        """Convert model class labels to display strings."""

        classes = list(raw_classes)
        if self._label_encoder is not None:
            numeric = np.asarray(classes)
            if np.issubdtype(numeric.dtype, np.integer):
                decoded = self._label_encoder.inverse_transform(numeric)
                return [str(v) for v in decoded]
        return [str(v) for v in classes]

    def _decision_probabilities(self, aligned: pd.DataFrame) -> Dict[str, float] | None:
        """Approximate class probabilities from decision scores when needed."""

        if not hasattr(self._model, "decision_function") or not hasattr(self._model, "classes_"):
            return None

        scores = np.asarray(self._model.decision_function(aligned))
        if scores.ndim == 1:
            scores = np.column_stack([-scores, scores])
        elif scores.ndim == 2 and scores.shape[1] == 1:
            scores = np.concatenate([-scores, scores], axis=1)

        if scores.ndim != 2 or scores.shape[0] != 1:
            return None

        labels = self._decode_model_classes(self._model.classes_)
        if len(labels) != scores.shape[1]:
            return None

        shifted = scores - np.max(scores, axis=1, keepdims=True)
        exp_scores = np.exp(shifted)
        probabilities = exp_scores / np.sum(exp_scores, axis=1, keepdims=True)

        return {
            label: round(float(np.clip(prob, 0.0, 1.0)), 4)
            for label, prob in zip(labels, probabilities[0].tolist())
        }

    def predict(self, input_df_onehot: pd.DataFrame) -> Dict[str, Any]:
        """Run inference against a one-row one-hot input frame."""

        self._ensure_loaded()

        aligned = input_df_onehot.reindex(columns=self._feature_columns, fill_value=0.0)
        aligned = aligned.astype("float32")

        raw_pred = self._model.predict(aligned)
        predicted_class = str(raw_pred[0])

        if self._label_encoder is not None:
            decoded = self._label_encoder.inverse_transform(raw_pred)
            predicted_class = str(decoded[0])

        result: Dict[str, Any] = {"predictedClass": predicted_class}

        if hasattr(self._model, "predict_proba") and hasattr(self._model, "classes_"):
            probabilities = self._model.predict_proba(aligned)
            if probabilities.ndim == 2 and probabilities.shape[0] == 1:
                labels = self._decode_model_classes(self._model.classes_)
                if len(labels) == probabilities.shape[1]:
                    result["probabilities"] = {
                        label: round(float(np.clip(prob, 0.0, 1.0)), 4)
                        for label, prob in zip(labels, probabilities[0].tolist())
                    }
        else:
            decision_probabilities = self._decision_probabilities(aligned)
            if decision_probabilities is not None:
                result["probabilities"] = decision_probabilities

        return result


def create_runner(model_dir: str, pickle_file: str) -> BundleModelRunner:
    """Factory used by the registry to construct this runner."""

    return BundleModelRunner(model_dir=model_dir, pickle_file=pickle_file)
