// Author: vishrut.bhushan
// Saga orchestrating ML model upload workflow
import { call, put, takeLatest } from 'redux-saga/effects';
import { PayloadAction } from '@reduxjs/toolkit';
import { modelUploadService } from '../../services/modelUploadService';
import { addNotification } from '../slices/notificationSlice';
import {
  fetchModelJobsRequest,
  fetchModelJobsSuccess,
  fetchModelJobsFailure,
  toggleModelActivationRequest,
  toggleModelActivationSuccess,
  toggleModelActivationFailure,
} from '../slices/admin/modelJobsSlice';
import type { ModelRecord, ToggleModelPayload } from '../../types/admin';

/** Fetches the list of all model records. */
function* fetchModelJobsSaga() {
  try {
    const response: ModelRecord[] = yield call(modelUploadService.fetchModelJobs);
    yield put(fetchModelJobsSuccess(response));
  } catch (error: any) {
    const errorMessage = error?.message || 'Failed to load models';
    yield put(fetchModelJobsFailure(errorMessage));
    yield put(addNotification({ type: 'error', message: errorMessage, duration: 5000 }));
  }
}

/** Toggles a model between active and inactive status. */
function* toggleModelActivationSaga(action: PayloadAction<ToggleModelPayload>) {
  try {
    const response: ModelRecord = yield call(
      modelUploadService.toggleModelActivation,
      action.payload.modelId,
      action.payload.activate
    );
    yield put(toggleModelActivationSuccess(response));
    yield put(addNotification({
      type: 'success',
      message: `Model '${response.modelName}' ${response.status === 'active' ? 'activated' : 'deactivated'} successfully`,
      duration: 4000,
    }));
  } catch (error: any) {
    const errorMessage = error?.message || 'Failed to update model status';
    yield put(toggleModelActivationFailure(errorMessage));
    yield put(addNotification({ type: 'error', message: errorMessage, duration: 5000 }));
  }
}

/** Watcher saga for model upload and activation actions. */
export default function* modelUploadSaga() {
  yield takeLatest(fetchModelJobsRequest.type, fetchModelJobsSaga);
  yield takeLatest(toggleModelActivationRequest.type, toggleModelActivationSaga);
}

