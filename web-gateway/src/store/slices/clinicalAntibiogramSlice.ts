// Author: vishrut.bhushan
// Clinical antibiogram matrix state and actions

import { createSlice, type PayloadAction } from '@reduxjs/toolkit';
import type {
  AntibiogramDataResponse,
  AntibiogramFilterPayload,
  EhrAntibiogramState,
} from '../../types/clinical';

const DEFAULT_FILTERS: AntibiogramFilterPayload = {
  organisms: [],
  antibiotics: [],
};

const EMPTY_DATA: AntibiogramDataResponse = {
  antibioticClasses: [],
  organismData: {},
  totalIsolates: 0,
};

const initialState: EhrAntibiogramState = {
  loading: false,
  error: null,
  data: EMPTY_DATA,
  availableOrganisms: [],
  availableAntibiotics: [],
  filters: DEFAULT_FILTERS,
};

const clinicalAntibiogramSlice = createSlice({
  name: 'clinicalAntibiogram',
  initialState,
  reducers: {
    initializeAntibiogramRequest(state) {
      state.loading = true;
      state.error = null;
      state.filters = DEFAULT_FILTERS;
    },
    fetchAntibiogramRequest(state, action: PayloadAction<AntibiogramFilterPayload>) {
      state.loading = true;
      state.error = null;
      state.filters = action.payload;
    },
    fetchAntibiogramSuccess(state, action: PayloadAction<AntibiogramDataResponse>) {
      state.data = action.payload;
      state.loading = false;
    },
    setAntibiogramOptions(
      state,
      action: PayloadAction<{ organisms: string[]; antibiotics: string[] }>,
    ) {
      state.availableOrganisms = action.payload.organisms;
      state.availableAntibiotics = action.payload.antibiotics;
    },
    clearAntibiogramFilters(state) {
      state.filters = DEFAULT_FILTERS;
    },
    antibiogramFailure(state, action: PayloadAction<string>) {
      state.loading = false;
      state.error = action.payload;
    },
  },
});

export const {
  initializeAntibiogramRequest,
  fetchAntibiogramRequest,
  fetchAntibiogramSuccess,
  setAntibiogramOptions,
  clearAntibiogramFilters,
  antibiogramFailure,
} = clinicalAntibiogramSlice.actions;

export default clinicalAntibiogramSlice.reducer;
