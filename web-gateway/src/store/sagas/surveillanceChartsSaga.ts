// Author: vishrut.bhushan
// Saga for fetching AMR chart and trend data
import { call, put, takeLatest, all } from 'redux-saga/effects';
import {
  fetchChartsAntibioticClassesRequest,
  fetchChartsAntibioticClassesSuccess,
  fetchChartsCountriesRequest,
  fetchChartsCountriesSuccess,
  applyChartsFiltersRequest,
  fetchTrendDataSuccess,
  fetchSourceDataSuccess,
  fetchAgeDataSuccess,
  fetchPatientTypeDataSuccess,
  fetchSourceResistanceDataSuccess,
  fetchAgeResistanceDataSuccess,
  fetchAwareDataSuccess,
  chartsFailure,
} from '../slices/surveillanceChartsSlice';
import {
  fetchMetadata,
  fetchResistanceTrend,
  fetchSourceDistribution,
  fetchAgeDistribution,
  fetchSourceResistanceRates,
  fetchAgeResistanceRates,
  fetchPatientTypeDistribution,
  fetchAwareDistribution,
} from '../../services/surveillanceAnalysisService';
import type {
  DropdownOption,
  ResistanceTrendData,
  CategoryCountData,
  ResistanceCategoryData,
  ChartFilterPayload,
} from '../../types/surveillance';

/** Loads the list of antibiotic classes for chart filters. */
function* handleFetchAntibioticClasses() {
  try {
    const data: DropdownOption[] = yield call(fetchMetadata, 'antibiotic-classes');
    yield put(fetchChartsAntibioticClassesSuccess(data));
  } catch (e: any) {
    yield put(chartsFailure(e.message));
  }
}

/** Loads the list of countries for chart filters. */
function* handleFetchCountries() {
  try {
    const data: DropdownOption[] = yield call(fetchMetadata, 'countries');
    yield put(fetchChartsCountriesSuccess(data));
  } catch (e: any) {
    yield put(chartsFailure(e.message));
  }
}

function* safeCall(fn: any, arg: any, fallback: any) {
  try {
    const res = yield call(fn, arg);
    return res ?? fallback;
  } catch (e: any) {
    console.warn(`Failed fetching chart: ${fn.name}`, e);
    return fallback;
  }
}

/** Fetches trend, source, and age distribution data in parallel with resilient fallbacks. */
function* handleApplyChartsFilters(action: ReturnType<typeof applyChartsFiltersRequest>) {
  try {
    const filters: ChartFilterPayload = action.payload;
    const [trend, source, age, patientType, sourceResistance, ageResistance, aware]: [
      ResistanceTrendData[],
      CategoryCountData[],
      CategoryCountData[],
      ResistanceCategoryData[],
      ResistanceCategoryData[],
      ResistanceCategoryData[],
      ResistanceCategoryData[],
    ] = yield all([
      call(safeCall, fetchResistanceTrend, filters, []),
      call(safeCall, fetchSourceDistribution, filters, []),
      call(safeCall, fetchAgeDistribution, filters, []),
      call(safeCall, fetchPatientTypeDistribution, filters, []),
      call(safeCall, fetchSourceResistanceRates, filters, []),
      call(safeCall, fetchAgeResistanceRates, filters, []),
      call(safeCall, fetchAwareDistribution, filters, []),
    ]);
    yield put(fetchTrendDataSuccess(trend));
    yield put(fetchSourceDataSuccess(source));
    yield put(fetchAgeDataSuccess(age));
    yield put(fetchPatientTypeDataSuccess(patientType));
    yield put(fetchSourceResistanceDataSuccess(sourceResistance));
    yield put(fetchAgeResistanceDataSuccess(ageResistance));
    yield put(fetchAwareDataSuccess(aware));
  } catch (e: any) {
    yield put(chartsFailure(e.message));
  }
}

/** Watcher saga for AMR chart data requests. */
export default function* surveillanceChartsSaga() {
  yield takeLatest(fetchChartsAntibioticClassesRequest.type, handleFetchAntibioticClasses);
  yield takeLatest(fetchChartsCountriesRequest.type, handleFetchCountries);
  yield takeLatest(applyChartsFiltersRequest.type, handleApplyChartsFilters);
}
