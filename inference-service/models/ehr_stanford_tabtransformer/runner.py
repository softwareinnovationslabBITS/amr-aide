"""Runner for the EHR Stanford TabTransformer deep-learning model."""

from __future__ import annotations

import logging
import os
from typing import Any, Dict, List, Optional

import numpy as np
import pandas as pd
import torch

from models.ehr_common.preprocessor import get_ehr_preprocessor
from models.ehr_stanford_tabtransformer.tabtransformer_arch import AMRTabTransformer

logger = logging.getLogger(__name__)


def resolve_device() -> torch.device:
    """Select CUDA if available on the system, otherwise fallback to CPU."""
    override = os.getenv("INFERENCE_DEVICE", "").strip().lower()
    if override in ("cuda", "gpu") and torch.cuda.is_available():
        return torch.device("cuda")
    if override == "cpu":
        return torch.device("cpu")
    return torch.device("cuda" if torch.cuda.is_available() else "cpu")


class EhrStanfordTabTransformerRunner:
    """Loads the TabTransformer PyTorch model and executes GPU/CPU inference."""

    def __init__(self, model_dir: str, pickle_file: str) -> None:
        self._model_dir = model_dir
        self._model_file = pickle_file or "amr_model.pt"
        self._model: Optional[AMRTabTransformer] = None
        self._device = resolve_device()
        self._threshold: float = 0.50
        self._preprocessor = get_ehr_preprocessor()

    @property
    def model_file_path(self) -> str:
        """Return the on-disk path to the model weights."""
        return os.path.join(self._model_dir, self._model_file)

    def load(self) -> None:
        """Load weights, initialize AMRTabTransformer, and put in eval mode."""
        if not os.path.isfile(self.model_file_path):
            raise FileNotFoundError(f"TabTransformer model file not found: {self.model_file_path}")

        logger.info(
            "Loading Stanford TabTransformer weights from %s on device: %s",
            self.model_file_path,
            self._device,
        )

        checkpoint = torch.load(self.model_file_path, map_location=self._device, weights_only=True)

        if isinstance(checkpoint, dict) and "model_state_dict" in checkpoint:
            state_dict = checkpoint["model_state_dict"]
            cat_cards = checkpoint.get("cat_cardinalities")
            cat_embeds = checkpoint.get("cat_embed_dims")
            n_cont = checkpoint.get("n_cont")
            n_bin = checkpoint.get("n_bin")
        else:
            state_dict = checkpoint
            cat_cards = None
            cat_embeds = None
            n_cont = None
            n_bin = None

        # If architecture metadata not in checkpoint, pull from preprocessor bundle
        if not cat_cards or not cat_embeds or n_cont is None or n_bin is None:
            if not self._preprocessor.is_available():
                raise ValueError(
                    "TabTransformer checkpoint lacks architecture metadata, and feature bundle is missing."
                )
            self._preprocessor.load()
            cat_cards = cat_cards or self._preprocessor.cat_cardinalities
            cat_embeds = cat_embeds or self._preprocessor.cat_embed_dims
            n_cont = n_cont if n_cont is not None else len(self._preprocessor.cont_features)
            n_bin = n_bin if n_bin is not None else len(self._preprocessor.binary_features)

        model = AMRTabTransformer(
            cat_cardinalities=cat_cards,
            cat_embed_dims=cat_embeds,
            n_cont=n_cont,
            n_bin=n_bin,
        )
        model.load_state_dict(state_dict)
        model.to(self._device)
        model.eval()

        self._model = model
        logger.info("Stanford TabTransformer successfully loaded and initialized.")

    def _ensure_loaded(self) -> None:
        if self._model is None:
            self.load()

    def predict(self, input_df_onehot: pd.DataFrame) -> Dict[str, Any]:
        """Run single-instance inference."""
        self._ensure_loaded()

        raw_dict = self._preprocessor.extract_raw_dict(input_df_onehot)
        x_cat, x_cont, x_bin = self._preprocessor.prepare_tabtransformer_tensors(raw_dict)

        x_cat = x_cat.to(self._device)
        x_cont = x_cont.to(self._device)
        x_bin = x_bin.to(self._device)

        with torch.no_grad():
            logits = self._model(x_cat, x_cont, x_bin)
            prob_resistant = float(torch.sigmoid(logits).cpu().item())

        prob_resistant = float(np.clip(prob_resistant, 0.0, 1.0))
        prob_susceptible = float(np.clip(1.0 - prob_resistant, 0.0, 1.0))

        predicted_class = "Resistant" if prob_resistant >= self._threshold else "Susceptible"

        return {
            "predictedClass": predicted_class,
            "probabilities": {
                "Resistant": round(prob_resistant, 4),
                "Susceptible": round(prob_susceptible, 4),
            },
        }


def create_runner(model_dir: str, pickle_file: str) -> EhrStanfordTabTransformerRunner:
    """Factory used by the registry to construct the TabTransformer runner."""
    return EhrStanfordTabTransformerRunner(model_dir=model_dir, pickle_file=pickle_file)
