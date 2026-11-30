// Author: vishrut.bhushan
// Clinical scatter plot state and actions

import { createSlice, type PayloadAction } from '@reduxjs/toolkit';
import type { AntibiogramFilterPayload, EhrScatterPoint, EhrScatterState } from '../../types/clinical';

const EMPTY_FILTERS: AntibiogramFilterPayload = {
  organisms: [],
  antibiotics: [],
};

const initialState: EhrScatterState = {
  loading: false,
  error: null,
  points: [],
  filters: EMPTY_FILTERS,
};

const clinicalScatterSlice = createSlice({
  name: 'clinicalScatter',
  initialState,
  reducers: {
    initializeScatterRequest(state) {
      state.loading = true;
      state.error = null;
      state.filters = EMPTY_FILTERS;
    },
    fetchScatterRequest(state, action: PayloadAction<AntibiogramFilterPayload>) {
      state.loading = true;
      state.error = null;
      state.filters = action.payload;
    },
    fetchScatterSuccess(state, action: PayloadAction<EhrScatterPoint[]>) {
      state.points = action.payload;
      state.loading = false;
    },
    scatterFailure(state, action: PayloadAction<string>) {
      state.loading = false;
      state.error = action.payload;
    },
  },
});

export const {
  initializeScatterRequest,
  fetchScatterRequest,
  fetchScatterSuccess,
  scatterFailure,
} = clinicalScatterSlice.actions;

export default clinicalScatterSlice.reducer;
