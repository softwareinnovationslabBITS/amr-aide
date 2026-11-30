// Author: vishrut.bhushan
// Saga for loading Clinical antibiogram matrix and filter metadata

import { all, call, put, takeLatest } from 'redux-saga/effects';
import {
  initializeAntibiogramRequest,
  fetchAntibiogramRequest,
  fetchAntibiogramSuccess,
  setAntibiogramOptions,
  antibiogramFailure,
} from '../slices/clinicalAntibiogramSlice';
import { fetchAntibiogramData, fetchEhrMetadata } from '../../services/clinicalAnalysisService';
import type { AntibiogramDataResponse, AntibiogramFilterPayload } from '../../types/clinical';
import type { DropdownOption } from '../../types/surveillance';

const EMPTY_FILTERS: AntibiogramFilterPayload = {
  organisms: [],
  antibiotics: [],
};

/** Loads baseline unfiltered data to initialize options and matrix. */
function* handleInitializeAntibiogram() {
  try {
    const [
      data,
      organisms,
      antibiotics,
    ]: [AntibiogramDataResponse, DropdownOption[], DropdownOption[]] = yield all([
      call(fetchAntibiogramData, EMPTY_FILTERS),
      call(fetchEhrMetadata, 'organisms'),
      call(fetchEhrMetadata, 'antibiotics'),
    ]);

    yield put(fetchAntibiogramSuccess(data));
    yield put(setAntibiogramOptions({
      organisms: organisms.map((item) => item.value),
      antibiotics: antibiotics.map((item) => item.value),
    }));
  } catch (e: any) {
    yield put(antibiogramFailure(e.message));
  }
}

/** Applies selected filters and refreshes matrix data from API. */
function* handleFetchAntibiogram(action: ReturnType<typeof fetchAntibiogramRequest>) {
  try {
    const data: AntibiogramDataResponse = yield call(fetchAntibiogramData, action.payload);
    yield put(fetchAntibiogramSuccess(data));
  } catch (e: any) {
    yield put(antibiogramFailure(e.message));
  }
}

/** Watcher saga for Clinical antibiogram data flow. */
export default function* clinicalAntibiogramSaga() {
  yield takeLatest(initializeAntibiogramRequest.type, handleInitializeAntibiogram);
  yield takeLatest(fetchAntibiogramRequest.type, handleFetchAntibiogram);
}
