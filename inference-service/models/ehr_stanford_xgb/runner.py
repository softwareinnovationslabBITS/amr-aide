"""Runner for the EHR Stanford XGBoost inference model."""

from __future__ import annotations

import gzip
import json
import logging
import os
import pickle
import shutil
import tempfile
from typing import Any, Dict, Optional

import joblib
import numpy as np
import pandas as pd
import xgboost as xgb

from models.ehr_common.preprocessor import get_ehr_preprocessor

logger = logging.getLogger(__name__)


class EhrStanfordXgbRunner:
    """Loads the Stanford-ARMD XGBoost model (.ubj, .json, or .pkl) and executes inference."""

    def __init__(self, model_dir: str, pickle_file: str) -> None:
        self._model_dir = model_dir
        self._pickle_file = pickle_file or "model.ubj"
        self._model: Optional[Any] = None
        self._threshold: float = 0.50
        self._preprocessor = get_ehr_preprocessor()

    @property
    def model_file_path(self) -> str:
        """Return the on-disk path to the model file."""
        return os.path.join(self._model_dir, self._pickle_file)

    def load(self) -> None:
        """Load the XGBoost model and threshold metadata."""
        filepath = self.model_file_path
        if not os.path.isfile(filepath):
            raise FileNotFoundError(
                f"Stanford XGBoost model file not found: {filepath}"
            )

        if filepath.endswith(".gz"):
            model = xgb.XGBClassifier()
            suffix = os.path.splitext(filepath[:-3])[1]
            with gzip.open(filepath, "rb") as compressed:
                with tempfile.NamedTemporaryFile(suffix=suffix) as unpacked:
                    shutil.copyfileobj(compressed, unpacked)
                    unpacked.flush()
                    logger.info(
                        "Loading compressed XGBoost model through a temporary file"
                    )
                    model.load_model(unpacked.name)
        elif filepath.endswith(".ubj") or filepath.endswith(".json"):
            logger.info("Loading Stanford XGBoost model from %s", filepath)
            model = xgb.XGBClassifier()
            model.load_model(filepath)
        else:
            try:
                model = joblib.load(filepath)
            except Exception:
                with open(filepath, "rb") as fh:
                    model = pickle.load(fh)

            if isinstance(model, dict) and "model" in model:
                model = model["model"]

        # Check for metadata.json for custom threshold
        meta_path = os.path.join(self._model_dir, "metadata.json")
        if os.path.isfile(meta_path):
            try:
                with open(meta_path, "r", encoding="utf-8") as fh:
                    meta = json.load(fh)
                if "threshold" in meta and isinstance(meta["threshold"], (int, float)):
                    self._threshold = float(meta["threshold"])
                    logger.info("Loaded optimized threshold: %.4f", self._threshold)
            except Exception as exc:
                logger.warning("Could not read metadata.json for threshold: %s", exc)

        if self._preprocessor.is_available():
            self._preprocessor.load()

        self._model = model
        logger.info("Stanford XGBoost model successfully loaded.")

    def _ensure_loaded(self) -> None:
        if self._model is None:
            self.load()

    def predict(self, input_df_onehot: pd.DataFrame) -> Dict[str, Any]:
        """Run single-instance inference."""
        self._ensure_loaded()

        raw_dict = self._preprocessor.extract_raw_dict(input_df_onehot)
        df_input = self._preprocessor.prepare_xgb_df(raw_dict)

        # Generate predictions
        if hasattr(self._model, "predict_proba"):
            probs = self._model.predict_proba(df_input)
            if probs.ndim == 2:
                prob_resistant = float(probs[0, 1])
            else:
                prob_resistant = float(probs[0])
        else:
            prob_resistant = float(self._model.predict(df_input)[0])

        prob_resistant = float(np.clip(prob_resistant, 0.0, 1.0))
        prob_susceptible = float(np.clip(1.0 - prob_resistant, 0.0, 1.0))

        predicted_class = (
            "Resistant" if prob_resistant >= self._threshold else "Susceptible"
        )

        return {
            "predictedClass": predicted_class,
            "probabilities": {
                "Resistant": round(prob_resistant, 4),
                "Susceptible": round(prob_susceptible, 4),
            },
        }


def create_runner(model_dir: str, pickle_file: str) -> EhrStanfordXgbRunner:
    """Factory used by the registry to construct the XGBoost runner."""
    return EhrStanfordXgbRunner(model_dir=model_dir, pickle_file=pickle_file)
