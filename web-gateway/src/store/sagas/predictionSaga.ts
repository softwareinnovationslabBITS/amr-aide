// Author: vishrut.bhushan
// Saga for AI prediction schema fetch and inference
import { call, put, takeLatest } from 'redux-saga/effects';
import { PayloadAction } from '@reduxjs/toolkit';
import { predictionService } from '../../services/predictionService';
import { addNotification } from '../slices/notificationSlice';
import {
  fetchSchemaRequest,
  fetchSchemaSuccess,
  fetchSchemaFailure,
  predictRequest,
  predictSuccess,
  predictFailure,
} from '../slices/predictionSlice';
import type { PredictionSchema, PredictionResponse, PredictionRequestPayload } from '../../types/prediction';

/** Fetches the prediction input schema for a given model. */
function* fetchSchemaSaga(action: PayloadAction<string>) {
  try {
    const schema: PredictionSchema = yield call(predictionService.fetchSchema, action.payload);
    yield put(fetchSchemaSuccess(schema));
  } catch (error: any) {
    const msg = error?.message || 'Failed to load prediction schema';
    yield put(fetchSchemaFailure(msg));
    yield put(addNotification({ type: 'error', message: msg, duration: 5000 }));
  }
}

/** Submits a prediction request and handles multi-model response. */
function* predictSaga(action: PayloadAction<PredictionRequestPayload>) {
  try {
    const response: PredictionResponse = yield call(predictionService.predict, action.payload);
    yield put(predictSuccess(response));

    if (response.activeModelCount === 0) {
      yield put(addNotification({
        type: 'warning',
        message: 'No active models available. Ask an admin to activate models first.',
        duration: 6000,
      }));
    } else if (response.errors.length > 0 && response.predictions.length === 0) {
      yield put(addNotification({
        type: 'error',
        message: 'All models failed during prediction.',
        duration: 5000,
      }));
    } else if (response.errors.length > 0) {
      yield put(addNotification({
        type: 'warning',
        message: `${response.errors.length} model(s) encountered errors during prediction.`,
        duration: 4000,
      }));
    } else {
      yield put(addNotification({
        type: 'success',
        message: `Prediction complete - ${response.predictions.length} model(s) responded.`,
        duration: 3000,
      }));
    }
  } catch (error: any) {
    const msg = error?.message || 'Prediction failed';
    yield put(predictFailure(msg));
    yield put(addNotification({ type: 'error', message: msg, duration: 5000 }));
  }
}

/** Watcher saga for prediction schema and inference actions. */
export default function* predictionSaga() {
  yield takeLatest(fetchSchemaRequest.type, fetchSchemaSaga);
  yield takeLatest(predictRequest.type, predictSaga);
}
