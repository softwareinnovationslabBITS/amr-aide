"""Shared EHR Preprocessor for Stanford-ARMD ML Models (XGBoost and TabTransformer)."""

from __future__ import annotations

import logging
import os
from typing import Any, Dict, List, Optional, Tuple

import joblib
import numpy as np
import pandas as pd

logger = logging.getLogger(__name__)

# Default mappings matching Stanford ARMD preprocessing
CULTURE_TYPE_MAP = {"URINE": 0, "BLOOD": 1, "RESPIRATORY": 2}
ORDERING_MODE_MAP = {"Inpatient": 0, "Outpatient": 1, "Null": 2}
AGE_MAP = {
    "18-24 years": 0,
    "25-34 years": 1,
    "35-44 years": 2,
    "45-54 years": 3,
    "55-64 years": 4,
    "65-74 years": 5,
    "75-84 years": 6,
    "85-89 years": 7,
    "90+ years": 8,
}
GENDER_MAP = {"Female": 0, "Male": 1, "Unknown": 0}


class EhrPreprocessor:
    """Loads feature definitions and encoders to prepare raw EHR inputs for inference."""

    def __init__(self, search_dirs: Optional[List[str]] = None) -> None:
        self._search_dirs = search_dirs or []
        self._bundle: Optional[Dict[str, Any]] = None
        self._loaded_path: Optional[str] = None

    def find_bundle_path(self) -> Optional[str]:
        """Search candidate locations for amr_analysis_bundle.joblib or ehr_inference_bundle.joblib."""
        base_dir = os.path.dirname(os.path.abspath(__file__))
        models_dir = os.path.dirname(base_dir)

        candidate_dirs = list(self._search_dirs) + [
            base_dir,
            os.path.join(models_dir, "ehr_common"),
            os.path.join(models_dir, "ehr_stanford_xgb"),
            os.path.join(models_dir, "ehr_stanford_tabtransformer"),
            "/app/models/ehr_common",
            "/models/ehr_common",
            os.path.join(models_dir, "..", "dataset"),
        ]

        candidate_names = [
            "ehr_inference_bundle.joblib",
            "amr_analysis_bundle.joblib",
            "feature_bundle.joblib",
        ]

        for cdir in candidate_dirs:
            if not cdir or not os.path.isdir(cdir):
                continue
            for name in candidate_names:
                full_path = os.path.join(cdir, name)
                if os.path.isfile(full_path):
                    return full_path

        return None

    def is_available(self) -> bool:
        """Check if preprocessor bundle exists on disk."""
        return self.find_bundle_path() is not None

    def load(self) -> None:
        """Load the feature bundle from disk."""
        bundle_path = self.find_bundle_path()
        if not bundle_path:
            raise FileNotFoundError(
                "EHR feature bundle not found. Please copy 'amr_analysis_bundle.joblib' or "
                "'ehr_inference_bundle.joblib' to 'models/ehr_common/'."
            )

        logger.info("Loading EHR preprocessing bundle from: %s", bundle_path)
        raw_bundle = joblib.load(bundle_path)

        self._bundle = {
            "CAT_FEATURES": list(raw_bundle.get("CAT_FEATURES", [
                "organism_enc", "antibiotic_enc", "culture_type_enc",
                "ordering_mode_enc", "age_enc", "gender_enc", "order_year", "order_month"
            ])),
            "CONT_FEATURES": list(raw_bundle.get("CONT_FEATURES", [])),
            "BINARY_FEATURES": list(raw_bundle.get("BINARY_FEATURES", [])),
            "ALL_FEATURES": list(raw_bundle.get("ALL_FEATURES", [])),
            "cat_cardinalities": raw_bundle.get("cat_cardinalities", {}),
            "cat_embed_dims": raw_bundle.get("cat_embed_dims", {}),
            "scaler": raw_bundle.get("scaler"),
            "org_le": raw_bundle.get("org_le"),
            "ab_le": raw_bundle.get("ab_le"),
        }
        self._loaded_path = bundle_path

    def _ensure_loaded(self) -> None:
        if self._bundle is None:
            self.load()

    @property
    def cat_features(self) -> List[str]:
        self._ensure_loaded()
        return self._bundle["CAT_FEATURES"]

    @property
    def cont_features(self) -> List[str]:
        self._ensure_loaded()
        return self._bundle["CONT_FEATURES"]

    @property
    def binary_features(self) -> List[str]:
        self._ensure_loaded()
        return self._bundle["BINARY_FEATURES"]

    @property
    def all_features(self) -> List[str]:
        self._ensure_loaded()
        return self._bundle["ALL_FEATURES"]

    @property
    def cat_cardinalities(self) -> Dict[str, int]:
        self._ensure_loaded()
        return self._bundle["cat_cardinalities"]

    @property
    def cat_embed_dims(self) -> Dict[str, int]:
        self._ensure_loaded()
        return self._bundle["cat_embed_dims"]

    def extract_raw_dict(self, input_df_onehot: pd.DataFrame) -> Dict[str, Any]:
        """Extract user input parameters from DataFrame attrs or one-hot columns."""
        if hasattr(input_df_onehot, "attrs") and "raw_dict" in input_df_onehot.attrs:
            return dict(input_df_onehot.attrs["raw_dict"])

        # Fallback: recover from one-hot columns
        raw = {}
        for col in input_df_onehot.columns:
            if "_" in col and input_df_onehot[col].iloc[0] == 1.0:
                parts = col.split("_", 1)
                raw[parts[0]] = parts[1]
        return raw

    def encode_categorical(self, raw_input: Dict[str, Any]) -> Dict[str, int]:
        """Encode the 8 categorical features."""
        self._ensure_loaded()

        org_name = str(raw_input.get("Organism", raw_input.get("organism", "ESCHERICHIA COLI"))).strip()
        ab_name = str(raw_input.get("Antibiotic", raw_input.get("antibiotic", "Ciprofloxacin"))).strip()

        org_le = self._bundle.get("org_le")
        if org_le is not None and hasattr(org_le, "classes_"):
            org_upper = org_name.upper()
            org_lookup = {c.strip().upper(): c for c in org_le.classes_}
            safe_org = org_lookup.get(org_upper)
            if not safe_org:
                for k, v in org_lookup.items():
                    if org_upper in k or k in org_upper:
                        safe_org = v
                        break
            if not safe_org:
                safe_org = org_lookup.get("ESCHERICHIA COLI", org_le.classes_[0])
            org_enc = int(org_le.transform([safe_org])[0])
        else:
            org_enc = 0

        ab_le = self._bundle.get("ab_le")
        if ab_le is not None and hasattr(ab_le, "classes_"):
            ab_upper = ab_name.upper()
            ab_lookup = {c.strip().upper(): c for c in ab_le.classes_}
            safe_ab = ab_lookup.get(ab_upper)
            if not safe_ab:
                for k, v in ab_lookup.items():
                    if ab_upper in k or k in ab_upper:
                        safe_ab = v
                        break
            if not safe_ab:
                safe_ab = ab_lookup.get("CIPROFLOXACIN", ab_le.classes_[0])
            ab_enc = int(ab_le.transform([safe_ab])[0])
        else:
            ab_enc = 0

        ctype = str(raw_input.get("Culture Type", raw_input.get("culture_type", "URINE"))).strip().upper()
        culture_enc = CULTURE_TYPE_MAP.get(ctype, 0)

        omode = str(raw_input.get("Ordering Mode", raw_input.get("ordering_mode", "Inpatient"))).strip()
        ordering_enc = ORDERING_MODE_MAP.get(omode, 0)

        age_grp = str(raw_input.get("Age Group", raw_input.get("age", "65-74 years"))).strip()
        age_enc = AGE_MAP.get(age_grp, 5)

        gender = str(raw_input.get("Gender", raw_input.get("gender", "Female"))).strip()
        gender_enc = GENDER_MAP.get(gender, 0)

        cards = self.cat_cardinalities
        order_year = int(raw_input.get("order_year", 2024))
        max_year = cards.get("order_year", 2025) - 1
        order_year = max(0, min(order_year, max_year))

        order_month = int(raw_input.get("order_month", 6))
        max_month = cards.get("order_month", 13) - 1
        order_month = max(1, min(order_month, max_month))

        return {
            "organism_enc": org_enc,
            "antibiotic_enc": ab_enc,
            "culture_type_enc": culture_enc,
            "ordering_mode_enc": ordering_enc,
            "age_enc": age_enc,
            "gender_enc": gender_enc,
            "order_year": order_year,
            "order_month": order_month,
        }

    def build_feature_series(self, raw_input: Dict[str, Any]) -> Tuple[np.ndarray, np.ndarray, np.ndarray]:
        """Produce encoded (cat_values, cont_values_scaled, bin_values)."""
        self._ensure_loaded()

        cat_dict = self.encode_categorical(raw_input)
        cat_values = np.array([cat_dict.get(c, 0) for c in self.cat_features], dtype=np.int64)

        # Build continuous array
        cont_cols = self.cont_features
        raw_cont = np.zeros(len(cont_cols), dtype=np.float32)
        scaler = self._bundle.get("scaler")
        means = scaler.mean_ if scaler is not None and hasattr(scaler, "mean_") else None

        for idx, col in enumerate(cont_cols):
            if col in raw_input and raw_input[col] not in (None, ""):
                try:
                    raw_cont[idx] = float(raw_input[col])
                except (ValueError, TypeError):
                    raw_cont[idx] = float(means[idx]) if means is not None else 0.0
            elif col == "adi_score":
                raw_cont[idx] = 50.0
            elif col == "adi_state_rank":
                raw_cont[idx] = 5.0
            elif col == "min_resistance_days":
                has_prior = "prior resistant" in str(raw_input.get("Prior Resistance", "")).lower()
                raw_cont[idx] = 30.0 if has_prior else 9999.0
            elif col == "prior_resistance_count":
                has_prior = "prior resistant" in str(raw_input.get("Prior Resistance", "")).lower()
                raw_cont[idx] = 1.0 if has_prior else 0.0
            else:
                raw_cont[idx] = float(means[idx]) if means is not None else 0.0

        if scaler is not None and hasattr(scaler, "transform"):
            cont_scaled = scaler.transform(raw_cont.reshape(1, -1))[0].astype(np.float32)
        else:
            cont_scaled = raw_cont.astype(np.float32)

        # Build binary array
        bin_cols = self.binary_features
        bin_values = np.zeros(len(bin_cols), dtype=np.float32)
        ward = str(raw_input.get("Hospital Ward", raw_input.get("ward", ""))).upper()

        for idx, col in enumerate(bin_cols):
            if col in raw_input:
                bin_values[idx] = 1.0 if raw_input[col] in (1, "1", True, "True") else 0.0
            elif col == "hosp_ward_IP" and ("INPATIENT" in ward or "(IP)" in ward):
                bin_values[idx] = 1.0
            elif col == "hosp_ward_OP" and ("OUTPATIENT" in ward or "(OP)" in ward):
                bin_values[idx] = 1.0
            elif col == "hosp_ward_ER" and ("EMERGENCY" in ward or "(ER)" in ward):
                bin_values[idx] = 1.0
            elif col == "hosp_ward_ICU" and ("INTENSIVE" in ward or "(ICU)" in ward):
                bin_values[idx] = 1.0

        return cat_values, cont_scaled, bin_values

    def prepare_xgb_df(self, raw_input: Dict[str, Any]) -> pd.DataFrame:
        """Produce a 1-row DataFrame aligned to ALL_FEATURES for XGBoost."""
        cat_vals, cont_vals, bin_vals = self.build_feature_series(raw_input)
        all_cols = self.all_features

        data: Dict[str, Any] = {}
        for c, v in zip(self.cat_features, cat_vals):
            data[c] = int(v)
        for c, v in zip(self.cont_features, cont_vals):
            data[c] = float(v)
        for c, v in zip(self.binary_features, bin_vals):
            data[c] = float(v)

        df = pd.DataFrame([data])
        # Reorder strictly to all_features
        df = df.reindex(columns=all_cols, fill_value=0.0)

        # Cast categorical columns to pd.CategoricalDtype matching training categories
        cards = self.cat_cardinalities
        for c in self.cat_features:
            if c in df.columns:
                card = cards.get(c, 100)
                allowed = list(range(0, card))
                code = int(df[c].iloc[0])
                safe_code = code if 0 <= code < card else 0
                df[c] = pd.Series([safe_code]).astype(pd.CategoricalDtype(categories=allowed, ordered=False))

        return df

    def prepare_tabtransformer_tensors(self, raw_input: Dict[str, Any]):
        """Produce (x_cat, x_cont, x_bin) PyTorch tensors."""
        import torch

        cat_vals, cont_vals, bin_vals = self.build_feature_series(raw_input)
        x_cat = torch.LongTensor(cat_vals).unsqueeze(0)
        x_cont = torch.FloatTensor(cont_vals).unsqueeze(0)
        x_bin = torch.FloatTensor(bin_vals).unsqueeze(0)
        return x_cat, x_cont, x_bin


_GLOBAL_PREPROCESSOR = EhrPreprocessor()


def get_ehr_preprocessor() -> EhrPreprocessor:
    """Return the shared EHR preprocessor instance."""
    return _GLOBAL_PREPROCESSOR
