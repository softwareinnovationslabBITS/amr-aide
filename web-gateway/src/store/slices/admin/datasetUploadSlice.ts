// Author: vishrut.bhushan
// Dataset upload job tracking state
import { createSlice, PayloadAction } from '@reduxjs/toolkit';
import type {
  DatasetControlFailurePayload,
  DatasetControlPayload,
  DatasetUpload,
  DatasetUploadState,
  UploadDatasetPayload,
} from '../../../types/admin';

const toEpoch = (value?: string) => {
  if (!value) return 0;
  const parsed = Date.parse(value);
  return Number.isNaN(parsed) ? 0 : parsed;
};

const pickNewest = (current: DatasetUpload, incoming: DatasetUpload): DatasetUpload => {
  const currentUpdated = toEpoch(current.updatedDate);
  const incomingUpdated = toEpoch(incoming.updatedDate);
  if (incomingUpdated > currentUpdated) {
    return incoming;
  }
  if (incomingUpdated < currentUpdated) {
    return current;
  }

  const currentUpload = toEpoch(current.uploadDate);
  const incomingUpload = toEpoch(incoming.uploadDate);
  return incomingUpload >= currentUpload ? incoming : current;
};

const mergeUploads = (existing: DatasetUpload[], incoming: DatasetUpload[]) => {
  const byId = new Map<string, DatasetUpload>();
  for (const upload of existing) {
    byId.set(upload.id, upload);
  }
  for (const upload of incoming) {
    const current = byId.get(upload.id);
    byId.set(upload.id, current ? pickNewest(current, upload) : upload);
  }
  return Array.from(byId.values()).sort((a, b) => toEpoch(b.uploadDate) - toEpoch(a.uploadDate));
};

const mergeSingleUpload = (existing: DatasetUpload[], incoming: DatasetUpload) => {
  const current = existing.find((upload) => upload.id === incoming.id);
  if (!current) {
    return [incoming, ...existing];
  }
  return existing.map((upload) =>
    upload.id === incoming.id ? pickNewest(upload, incoming) : upload
  );
};

const initialState: DatasetUploadState = {
  uploads: [],
  isLoading: false,
  isUploading: false,
  error: null,
  pendingControls: {},
};

const datasetUploadSlice = createSlice({
  name: 'datasetUploads',
  initialState,
  reducers: {
    fetchDatasetUploadsRequest(state) {
      state.isLoading = true;
      state.error = null;
    },
    fetchDatasetUploadsSuccess(state, action: PayloadAction<DatasetUpload[]>) {
      state.uploads = mergeUploads(state.uploads, action.payload);
      state.isLoading = false;
    },
    fetchDatasetUploadsFailure(state, action: PayloadAction<string>) {
      state.isLoading = false;
      state.error = action.payload;
    },
    uploadDatasetRequest(state, _action: PayloadAction<UploadDatasetPayload>) {
      state.isUploading = true;
      state.error = null;
    },
    uploadDatasetSuccess(state, action: PayloadAction<DatasetUpload>) {
      state.isUploading = false;
      state.uploads = mergeSingleUpload(state.uploads, action.payload);
    },
    uploadDatasetFailure(state, action: PayloadAction<string>) {
      state.isUploading = false;
      state.error = action.payload;
    },
    controlDatasetRequest(state, action: PayloadAction<DatasetControlPayload>) {
      state.error = null;
      state.pendingControls[action.payload.jobId] = action.payload.action;
    },
    controlDatasetSuccess(state, action: PayloadAction<DatasetUpload>) {
      delete state.pendingControls[action.payload.id];
      state.uploads = mergeSingleUpload(state.uploads, action.payload);
    },
    controlDatasetFailure(state, action: PayloadAction<DatasetControlFailurePayload>) {
      delete state.pendingControls[action.payload.jobId];
      state.error = action.payload.error;
    },
  },
});

export const {
  fetchDatasetUploadsRequest,
  fetchDatasetUploadsSuccess,
  fetchDatasetUploadsFailure,
  uploadDatasetRequest,
  uploadDatasetSuccess,
  uploadDatasetFailure,
  controlDatasetRequest,
  controlDatasetSuccess,
  controlDatasetFailure,
} = datasetUploadSlice.actions;

export default datasetUploadSlice.reducer;

