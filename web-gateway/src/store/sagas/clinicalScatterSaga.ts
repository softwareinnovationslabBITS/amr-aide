// Author: vishrut.bhushan
// Saga for loading Clinical scatter plot data and metadata

import { call, put, takeLatest } from 'redux-saga/effects';
import {
  initializeScatterRequest,
  fetchScatterRequest,
  fetchScatterSuccess,
  scatterFailure,
} from '../slices/clinicalScatterSlice';
import { fetchEhrScatterData } from '../../services/clinicalAnalysisService';
import type { AntibiogramFilterPayload, EhrScatterPoint } from '../../types/clinical';

const EMPTY_FILTERS: AntibiogramFilterPayload = {
  organisms: [],
  antibiotics: [],
};

/** Loads scatter plot data with no filters applied. */
function* handleInitializeScatter() {
  try {
    const data: EhrScatterPoint[] = yield call(fetchEhrScatterData, EMPTY_FILTERS);
    yield put(fetchScatterSuccess(data));
  } catch (e: any) {
    yield put(scatterFailure(e.message));
  }
}

/** Fetches scatter plot data for selected organism/antibiotic filters. */
function* handleFetchScatter(action: ReturnType<typeof fetchScatterRequest>) {
  try {
    const data: EhrScatterPoint[] = yield call(fetchEhrScatterData, action.payload);
    yield put(fetchScatterSuccess(data));
  } catch (e: any) {
    yield put(scatterFailure(e.message));
  }
}

/** Watcher saga for Clinical scatter data flow. */
export default function* clinicalScatterSaga() {
  yield takeLatest(initializeScatterRequest.type, handleInitializeScatter);
  yield takeLatest(fetchScatterRequest.type, handleFetchScatter);
}
