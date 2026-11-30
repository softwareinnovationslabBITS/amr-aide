// Author: vishrut.bhushan
// Saga for loading AMR filter metadata dropdowns
import { call, put, takeLatest } from 'redux-saga/effects';
import {
  fetchAntibioticClassesRequest,
  fetchAntibioticClassesSuccess,
  fetchPathogenGenusRequest,
  fetchPathogenGenusSuccess,
  fetchYearsRequest,
  fetchYearsSuccess,
  filterFailure,
} from '../slices/surveillanceFilterSlice';
import { fetchMetadata } from '../../services/surveillanceAnalysisService';
import type { DropdownOption } from '../../types/surveillance';

/** Fetches antibiotic class dropdown options. */
function* handleFetchAntibioticClasses() {
  try {
    const data: DropdownOption[] = yield call(fetchMetadata, 'antibiotic-classes');
    yield put(fetchAntibioticClassesSuccess(data));
  } catch {
    yield put(filterFailure());
  }
}

/** Fetches pathogen genus dropdown options. */
function* handleFetchPathogenGenus() {
  try {
    const data: DropdownOption[] = yield call(fetchMetadata, 'pathogen-genus');
    yield put(fetchPathogenGenusSuccess(data));
  } catch {
    yield put(filterFailure());
  }
}

/** Fetches available year dropdown options. */
function* handleFetchYears() {
  try {
    const data: DropdownOption[] = yield call(fetchMetadata, 'years');
    yield put(fetchYearsSuccess(data));
  } catch {
    yield put(filterFailure());
  }
}

/** Watcher saga for AMR filter metadata requests. */
export default function* surveillanceFilterSaga() {
  yield takeLatest(fetchAntibioticClassesRequest.type, handleFetchAntibioticClasses);
  yield takeLatest(fetchPathogenGenusRequest.type, handleFetchPathogenGenus);
  yield takeLatest(fetchYearsRequest.type, handleFetchYears);
}
