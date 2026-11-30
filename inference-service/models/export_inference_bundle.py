#!/usr/bin/env python3
"""
Lightweight EHR Inference Bundle Exporter.
Run this script on the remote server where 'dataset/amr_analysis_bundle.joblib' is located.
It strips the large train/validation/test matrices (which are hundreds of MBs) and saves
a tiny (~100 KB) 'ehr_inference_bundle.joblib' containing ONLY the encoders, scaler, and
feature schema needed for inference.

Usage:
    python export_inference_bundle.py [path_to_amr_analysis_bundle.joblib] [output_path]
"""

import sys
import os
import joblib

def main():
    src_path = sys.argv[1] if len(sys.argv) > 1 else "dataset/amr_analysis_bundle.joblib"
    out_path = sys.argv[2] if len(sys.argv) > 2 else "ehr_inference_bundle.joblib"

    if not os.path.isfile(src_path):
        print(f"[ERROR] Source bundle not found at: {src_path}")
        sys.exit(1)

    print(f"Loading source bundle: {src_path} ...")
    raw = joblib.load(src_path)

    keys_to_keep = [
        "CAT_FEATURES", "CONT_FEATURES", "BINARY_FEATURES", "ALL_FEATURES",
        "cat_idx", "cont_idx", "bin_idx", "cat_cardinalities", "cat_embed_dims",
        "scaler", "org_le", "ab_le", "MERGE_KEY", "n_features_total"
    ]

    inference_bundle = {k: raw[k] for k in keys_to_keep if k in raw}

    print(f"Saving stripped inference bundle to: {out_path} ...")
    joblib.dump(inference_bundle, out_path, compress=3)

    raw_size_mb = os.path.getsize(src_path) / (1024 * 1024)
    out_size_kb = os.path.getsize(out_path) / 1024
    print(f"[SUCCESS] Exported inference bundle: {raw_size_mb:.1f} MB -> {out_size_kb:.1f} KB!")

if __name__ == "__main__":
    main()
