// Author: vishrut.bhushan
// AI prediction schema and results state
import { createSlice, PayloadAction } from '@reduxjs/toolkit';
import type {
  PredictionState,
  PredictionSchema,
  PredictionResponse,
  PredictionRequestPayload,
} from '../../types/prediction';

const initialState: PredictionState = {
  schema: null,
  isLoadingSchema: false,
  schemaError: null,

  result: null,
  isPredicting: false,
  predictionError: null,
};

const predictionSlice = createSlice({
  name: 'prediction',
  initialState,
  reducers: {
    // ── Schema ────────────────────────────────────────────────────────────
    fetchSchemaRequest(state, _action: PayloadAction<string>) {
      state.isLoadingSchema = true;
      state.schemaError = null;
    },
    fetchSchemaSuccess(state, action: PayloadAction<PredictionSchema>) {
      state.schema = action.payload;
      state.isLoadingSchema = false;
    },
    fetchSchemaFailure(state, action: PayloadAction<string>) {
      state.isLoadingSchema = false;
      state.schemaError = action.payload;
    },

    // ── Prediction ────────────────────────────────────────────────────────
    predictRequest(state, _action: PayloadAction<PredictionRequestPayload>) {
      state.isPredicting = true;
      state.predictionError = null;
      state.result = null;
    },
    predictSuccess(state, action: PayloadAction<PredictionResponse>) {
      state.isPredicting = false;
      state.result = action.payload;
    },
    predictFailure(state, action: PayloadAction<string>) {
      state.isPredicting = false;
      state.predictionError = action.payload;
    },

    // ── Reset ─────────────────────────────────────────────────────────────
    clearPredictionResult(state) {
      state.result = null;
      state.predictionError = null;
    },
  },
});

export const {
  fetchSchemaRequest,
  fetchSchemaSuccess,
  fetchSchemaFailure,
  predictRequest,
  predictSuccess,
  predictFailure,
  clearPredictionResult,
} = predictionSlice.actions;

export default predictionSlice.reducer;
