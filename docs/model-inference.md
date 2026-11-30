# Model inference

The inference service validates structured inputs and invokes active model adapters. Surveillance registers ATLAS XGBoost and Linear SVM; Clinical registers Stanford XGBoost and TabTransformer. Genomic has no working predictor.

## Request flow

1. Fetch `GET /api/inference/schema/{type}` for the selected domain.
2. Send its structured field values to `POST /api/inference/predict/{type}`.
3. The service validates and normalizes fields, builds the adapter input and runs active models.
4. The response includes normalized input, per-model predictions, errors and `activeModelCount`. With no active model it returns an empty prediction list.

Input names and categories come from the schema; callers must not substitute UI labels or infer a shared feature layout across models. Each adapter owns preprocessing, feature alignment, thresholds and output conversion. Displayed probabilities are model outputs; API tests do not establish predictive accuracy.

## Artifacts and state

| Adapter | Artifact under `inference-service/models/` |
| --- | --- |
| ATLAS XGBoost | `amr_atlas_xgb/xgb_pheno_model.pkl` |
| Linear SVM | `amr_linear_svm/secondary_amr_model.pkl` |
| Stanford XGBoost | `ehr_stanford_xgb/model.ubj.gz` |
| Stanford TabTransformer | `ehr_stanford_tabtransformer/amr_model.pt` |
| Shared Clinical preprocessing | `ehr_common/ehr_inference_bundle.joblib` |

Registration in `models/index.py` determines adapter modules and configured filenames. Missing artifacts make a model unavailable. Only trusted serialized artifacts should be loaded. Replacing weights or encoders requires compatible dependencies and a rebuilt image. Existing serialized artifacts may emit library-version warnings; numerical parity with their training environment needs separate verification.

`GET /api/inference/models` lists availability. Administrator `PUT` requests to `/models/{id}/activate` or `/deactivate` update state. Compose persists it at `MODEL_STATE_FILE=/shared/inference/model_state.json`. The bundled `models/state.json` seeds a missing state file.

## Execution

Compose runs one Gunicorn process with four request threads. Model loading is synchronized within that process to avoid duplicate initial loads. More processes duplicate model memory and hold separate loaded adapters/state. Compressed XGBoost artifacts stream through temporary files that are removed after loading.

`MODEL_PREDICT_MAX_WORKERS` bounds concurrent adapter dispatch; `MODEL_PREDICT_TIMEOUT` controls per-model waiting. These differ from Gunicorn's request timeout. Detailed defaults and API permissions are in [the service README](../inference-service/README.md).
