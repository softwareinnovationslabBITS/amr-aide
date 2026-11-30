// Author: vishrut.bhushan
// Saga for Talk to Data (NL2SQL) queries
import { call, put, takeLatest } from 'redux-saga/effects';
import type { PayloadAction } from '@reduxjs/toolkit';
import { addNotification } from '../slices/notificationSlice';
import { talkToDataService } from '../../services/talkToDataService';
import {
  submitQueryRequest,
  submitQuerySuccess,
  submitQueryFailure,
} from '../slices/talkToDataSlice';
import type { TalkToDataRequest, TalkToDataResponse } from '../../types/talkToData';

function* submitQuerySaga(action: PayloadAction<TalkToDataRequest>) {
  try {
    const response: TalkToDataResponse = yield call(talkToDataService.execute, action.payload);
    yield put(submitQuerySuccess(response));
    yield put(addNotification({
      type: 'success',
      message: 'Query completed successfully.',
      duration: 3000,
    }));
  } catch (error: any) {
    const msg = error?.message || 'Query failed';
    yield put(submitQueryFailure(msg));
    yield put(addNotification({ type: 'error', message: msg, duration: 5000 }));
  }
}

export default function* talkToDataSaga() {
  yield takeLatest(submitQueryRequest.type, submitQuerySaga);
}
