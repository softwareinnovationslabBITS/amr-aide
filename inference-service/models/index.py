"""Registry of inference models available to the model loader."""

REGISTERED_MODELS = [
    {
        "id": "surveillance-atlas-xgb",
        "name": "ATLAS Surveillance XGBoost",
        "type": "SURVEILLANCE",
        "folder": "amr_atlas_xgb",
        "module": "models.amr_atlas_xgb.runner",
        "factory": "create_runner",
        "pickleFile": "xgb_pheno_model.pkl",
    },
    {
        "id": "surveillance-linear-svm",
        "name": "Surveillance Linear SVM",
        "type": "SURVEILLANCE",
        "folder": "amr_linear_svm",
        "module": "models.amr_linear_svm.runner",
        "factory": "create_runner",
        "pickleFile": "secondary_amr_model.pkl",
    },
    {
        "id": "clinical-stanford-xgb",
        "name": "Stanford Clinical XGBoost",
        "type": "CLINICAL",
        "folder": "ehr_stanford_xgb",
        "module": "models.ehr_stanford_xgb.runner",
        "factory": "create_runner",
        "pickleFile": "model.ubj.gz",
    },
    {
        "id": "clinical-stanford-tabtransformer",
        "name": "Stanford Clinical TabTransformer",
        "type": "CLINICAL",
        "folder": "ehr_stanford_tabtransformer",
        "module": "models.ehr_stanford_tabtransformer.runner",
        "factory": "create_runner",
        "pickleFile": "amr_model.pt",
    },
]
