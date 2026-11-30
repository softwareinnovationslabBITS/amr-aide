// Author: vishrut.bhushan
// Saga for loading Clinical resistance summary charts

import { all, call, put, takeLatest } from 'redux-saga/effects';
import {
  initializeSummaryRequest,
  fetchSummaryRequest,
  fetchWardSummarySuccess,
  fetchAgeSummarySuccess,
  fetchWardDistributionSuccess,
  fetchAgeDistributionSuccess,
  fetchAwareSummarySuccess,
  fetchCultureSourceSummarySuccess,
  fetchStayDurationSummarySuccess,
  fetchMdrSummarySuccess,
  summaryFailure,
} from '../slices/clinicalSummarySlice';
import {
  fetchEhrWardSummary,
  fetchEhrAgeSummary,
  fetchEhrWardDistribution,
  fetchEhrAgeDistribution,
  fetchEhrAwareSummary,
  fetchEhrCultureSourceSummary,
  fetchEhrStayDurationSummary,
  fetchEhrMdrSummary,
} from '../../services/clinicalAnalysisService';
import type {
  AntibiogramFilterPayload,
  EhrDistributionSummary,
  EhrResistanceSummary,
} from '../../types/clinical';

const EMPTY_FILTERS: AntibiogramFilterPayload = {
  organisms: [],
  antibiotics: [],
};

function* handleInitializeSummary() {
  try {
    const [ward, age, wardDistribution, ageDistribution, aware, cultureSource, stayDuration, mdr]: [
      EhrResistanceSummary[],
      EhrResistanceSummary[],
      EhrDistributionSummary[],
      EhrDistributionSummary[],
      EhrResistanceSummary[],
      EhrResistanceSummary[],
      EhrResistanceSummary[],
      EhrDistributionSummary[],
    ] = yield all([
      call(fetchEhrWardSummary, EMPTY_FILTERS),
      call(fetchEhrAgeSummary, EMPTY_FILTERS),
      call(fetchEhrWardDistribution, EMPTY_FILTERS),
      call(fetchEhrAgeDistribution, EMPTY_FILTERS),
      call(fetchEhrAwareSummary, EMPTY_FILTERS),
      call(fetchEhrCultureSourceSummary, EMPTY_FILTERS),
      call(fetchEhrStayDurationSummary, EMPTY_FILTERS),
      call(fetchEhrMdrSummary, EMPTY_FILTERS),
    ]);
    yield put(fetchWardSummarySuccess(ward));
    yield put(fetchAgeSummarySuccess(age));
    yield put(fetchWardDistributionSuccess(wardDistribution));
    yield put(fetchAgeDistributionSuccess(ageDistribution));
    yield put(fetchAwareSummarySuccess(aware));
    yield put(fetchCultureSourceSummarySuccess(cultureSource));
    yield put(fetchStayDurationSummarySuccess(stayDuration));
    yield put(fetchMdrSummarySuccess(mdr));
  } catch (e: any) {
    yield put(summaryFailure(e.message));
  }
}

function* handleFetchSummary(action: ReturnType<typeof fetchSummaryRequest>) {
  try {
    const [ward, age, wardDistribution, ageDistribution, aware, cultureSource, stayDuration, mdr]: [
      EhrResistanceSummary[],
      EhrResistanceSummary[],
      EhrDistributionSummary[],
      EhrDistributionSummary[],
      EhrResistanceSummary[],
      EhrResistanceSummary[],
      EhrResistanceSummary[],
      EhrDistributionSummary[],
    ] = yield all([
      call(fetchEhrWardSummary, action.payload),
      call(fetchEhrAgeSummary, action.payload),
      call(fetchEhrWardDistribution, action.payload),
      call(fetchEhrAgeDistribution, action.payload),
      call(fetchEhrAwareSummary, action.payload),
      call(fetchEhrCultureSourceSummary, action.payload),
      call(fetchEhrStayDurationSummary, action.payload),
      call(fetchEhrMdrSummary, action.payload),
    ]);
    yield put(fetchWardSummarySuccess(ward));
    yield put(fetchAgeSummarySuccess(age));
    yield put(fetchWardDistributionSuccess(wardDistribution));
    yield put(fetchAgeDistributionSuccess(ageDistribution));
    yield put(fetchAwareSummarySuccess(aware));
    yield put(fetchCultureSourceSummarySuccess(cultureSource));
    yield put(fetchStayDurationSummarySuccess(stayDuration));
    yield put(fetchMdrSummarySuccess(mdr));
  } catch (e: any) {
    yield put(summaryFailure(e.message));
  }
}

export default function* clinicalSummarySaga() {
  yield takeLatest(initializeSummaryRequest.type, handleInitializeSummary);
  yield takeLatest(fetchSummaryRequest.type, handleFetchSummary);
}
