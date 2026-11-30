// Author: vishrut.bhushan
// ML model management operations state
import { createSlice, PayloadAction } from '@reduxjs/toolkit';
import type {
  ModelRecord,
  ModelRecordsState,
  ToggleModelPayload,
} from '../../../types/admin';

const initialState: ModelRecordsState = {
  records: [],
  isLoading: false,
  isToggling: false,
  error: null,
};

const modelJobsSlice = createSlice({
  name: 'modelJobs',
  initialState,
  reducers: {
    fetchModelJobsRequest(state) {
      state.isLoading = true;
      state.error = null;
    },
    fetchModelJobsSuccess(state, action: PayloadAction<ModelRecord[]>) {
      state.records = action.payload;
      state.isLoading = false;
    },
    fetchModelJobsFailure(state, action: PayloadAction<string>) {
      state.isLoading = false;
      state.error = action.payload;
    },
    toggleModelActivationRequest(state, _action: PayloadAction<ToggleModelPayload>) {
      state.isToggling = true;
      state.error = null;
    },
    toggleModelActivationSuccess(state, action: PayloadAction<ModelRecord>) {
      state.isToggling = false;
      state.records = state.records.map((r) =>
        r.id === action.payload.id ? action.payload : r
      );
    },
    toggleModelActivationFailure(state, action: PayloadAction<string>) {
      state.isToggling = false;
      state.error = action.payload;
    },
  },
});

export const {
  fetchModelJobsRequest,
  fetchModelJobsSuccess,
  fetchModelJobsFailure,
  toggleModelActivationRequest,
  toggleModelActivationSuccess,
  toggleModelActivationFailure,
} = modelJobsSlice.actions;

export default modelJobsSlice.reducer;

