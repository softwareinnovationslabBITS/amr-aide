// Author: vishrut.bhushan
// Saga orchestrating dataset upload workflow
import { call, put, takeEvery, takeLatest, takeLeading } from 'redux-saga/effects';
import { PayloadAction } from '@reduxjs/toolkit';
import { datasetUploadService } from '../../services/datasetUploadService';
import { addNotification } from '../slices/notificationSlice';
import {
  fetchDatasetUploadsRequest,
  fetchDatasetUploadsSuccess,
  fetchDatasetUploadsFailure,
  uploadDatasetRequest,
  uploadDatasetSuccess,
  uploadDatasetFailure,
  controlDatasetRequest,
  controlDatasetSuccess,
  controlDatasetFailure,
} from '../slices/admin/datasetUploadSlice';
import type { DatasetControlPayload, DatasetUpload, UploadDatasetPayload } from '../../types/admin';

/** Fetches the list of previous dataset upload jobs. */
function* handleFetchDatasetUploads() {
  try {
    const response: DatasetUpload[] = yield call(datasetUploadService.fetchDatasetUploads);
    yield put(fetchDatasetUploadsSuccess(response));
  } catch (error: any) {
    const errorMessage = error?.message || 'Failed to load dataset uploads';
    yield put(fetchDatasetUploadsFailure(errorMessage));
    yield put(addNotification({ type: 'error', message: errorMessage, duration: 5000 }));
  }
}

/** Uploads a new dataset and queues the processing job. */
function* handleUploadDataset(action: PayloadAction<UploadDatasetPayload>) {
  try {
    const response: DatasetUpload = yield call(datasetUploadService.uploadDataset, action.payload);
    yield put(uploadDatasetSuccess(response));
    yield put(fetchDatasetUploadsRequest());
    yield put(addNotification({
      type: 'success',
      message: `Dataset upload queued - job ID: ${response.id}`,
      duration: 5000,
    }));
  } catch (error: any) {
    const errorMessage = error?.message || 'Failed to upload dataset';
    yield put(uploadDatasetFailure(errorMessage));
    yield put(addNotification({ type: 'error', message: errorMessage, duration: 5000 }));
  }
}

/** Sends pause/resume/cancel command for a dataset upload job. */
function* handleControlDataset(action: PayloadAction<DatasetControlPayload>) {
  try {
    const response: DatasetUpload = yield call(
      datasetUploadService.controlUpload,
      action.payload.jobId,
      action.payload.action
    );
    yield put(controlDatasetSuccess(response));
    yield put(fetchDatasetUploadsRequest());
    const actionLabel = action.payload.action === 'delete'
      ? 'delete'
      : action.payload.action;
    yield put(addNotification({
      type: 'success',
      message: `Upload ${actionLabel} request accepted`,
      duration: 4000,
    }));
  } catch (error: any) {
    const errorMessage = error?.message || `Failed to ${action.payload.action} upload`;
    yield put(controlDatasetFailure({ jobId: action.payload.jobId, error: errorMessage }));
    yield put(addNotification({ type: 'error', message: errorMessage, duration: 5000 }));
  }
}

/** Watcher saga for dataset upload actions. */
export default function* datasetUploadSaga() {
  yield takeLeading(fetchDatasetUploadsRequest.type, handleFetchDatasetUploads);
  yield takeLatest(uploadDatasetRequest.type, handleUploadDataset);
  yield takeEvery(controlDatasetRequest.type, handleControlDataset);
}

