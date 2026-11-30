// Author: vishrut.bhushan
// Saga for fetching AMR map resistance data
import { call, put, takeLatest } from 'redux-saga/effects';
import {
  fetchMapDataRequest,
  fetchMapDataSuccess,
  fetchMapDataFailure,
  fetchStateDataRequest,
  fetchStateDataSuccess,
  fetchStateDataFailure,
} from '../slices/surveillanceMapSlice';
import { fetchCountryResistance, fetchStateResistance } from '../../services/surveillanceAnalysisService';
import type { CountryResistanceData, StateResistanceData } from '../../types/surveillance';

/** Fetches country-level resistance data for the map. */
function* handleFetchMapData(action: ReturnType<typeof fetchMapDataRequest>) {
  try {
    const data: CountryResistanceData[] = yield call(fetchCountryResistance, action.payload);
    yield put(fetchMapDataSuccess(data));
  } catch (e: any) {
    yield put(fetchMapDataFailure(e.message || 'Failed to fetch map data'));
  }
}

/** Fetches state/province-level resistance data for the map. */
function* handleFetchStateData(action: ReturnType<typeof fetchStateDataRequest>) {
  try {
    const data: StateResistanceData[] = yield call(fetchStateResistance, action.payload);
    yield put(fetchStateDataSuccess(data));
  } catch (e: any) {
    yield put(fetchStateDataFailure(e.message || 'Failed to fetch state data'));
  }
}

/** Watcher saga for AMR map data requests. */
export default function* surveillanceMapSaga() {
  yield takeLatest(fetchMapDataRequest.type, handleFetchMapData);
  yield takeLatest(fetchStateDataRequest.type, handleFetchStateData);
}
