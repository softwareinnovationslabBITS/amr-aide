// Author: vishrut.bhushan
// Root saga that forks all feature sagas in parallel
import { all } from 'redux-saga/effects';
import authSaga from './authSaga';
import userManagementSaga from './userManagementSaga';
import datasetUploadSaga from './dataUploadSaga';
import modelUploadSaga from './modelUploadSaga';
import surveillanceMapSaga from './surveillanceMapSaga';
import surveillanceChartsSaga from './surveillanceChartsSaga';
import surveillanceFilterSaga from './surveillanceFilterSaga';
import predictionSaga from './predictionSaga';
import clinicalAntibiogramSaga from './clinicalAntibiogramSaga';
import clinicalScatterSaga from './clinicalScatterSaga';
import clinicalSummarySaga from './clinicalSummarySaga';
import talkToDataSaga from './talkToDataSaga';

/** Forks all feature sagas so they run concurrently. */
export default function* rootSaga() {
  yield all([
    authSaga(),
    userManagementSaga(),
    datasetUploadSaga(),
    modelUploadSaga(),
    surveillanceMapSaga(),
    surveillanceChartsSaga(),
    surveillanceFilterSaga(),
    clinicalAntibiogramSaga(),
    clinicalScatterSaga(),
    clinicalSummarySaga(),
    predictionSaga(),
    talkToDataSaga(),
  ]);
}
