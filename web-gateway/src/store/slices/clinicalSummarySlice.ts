// Author: vishrut.bhushan
// Clinical resistance summary charts state and actions

import { createSlice, type PayloadAction } from '@reduxjs/toolkit';
import type {
  AntibiogramFilterPayload,
  EhrDistributionSummary,
  EhrResistanceSummary,
  EhrSummaryState,
} from '../../types/clinical';

const DEFAULT_FILTERS: AntibiogramFilterPayload = {
  organisms: [],
  antibiotics: [],
};

const initialState: EhrSummaryState = {
  loading: false,
  error: null,
  wardData: [],
  ageData: [],
  genderResistanceData: [],
  genderDistributionData: [],
  wardDistributionData: [],
  ageDistributionData: [],
  awareData: [],
  cultureSourceData: [],
  stayDurationData: [],
  mdrData: [],
  filters: DEFAULT_FILTERS,
};

const clinicalSummarySlice = createSlice({
  name: 'clinicalSummary',
  initialState,
  reducers: {
    initializeSummaryRequest(state) {
      state.loading = true;
      state.error = null;
      state.filters = DEFAULT_FILTERS;
    },
    fetchSummaryRequest(state, action: PayloadAction<AntibiogramFilterPayload>) {
      state.loading = true;
      state.error = null;
      state.filters = action.payload;
    },
    fetchWardSummarySuccess(state, action: PayloadAction<EhrResistanceSummary[]>) {
      state.wardData = action.payload;
      state.loading = false;
    },
    fetchAgeSummarySuccess(state, action: PayloadAction<EhrResistanceSummary[]>) {
      state.ageData = action.payload;
      state.loading = false;
    },
    fetchGenderResistanceSuccess(state, action: PayloadAction<EhrResistanceSummary[]>) {
      state.genderResistanceData = action.payload;
      state.loading = false;
    },
    fetchGenderDistributionSuccess(state, action: PayloadAction<EhrDistributionSummary[]>) {
      state.genderDistributionData = action.payload;
      state.loading = false;
    },
    fetchWardDistributionSuccess(state, action: PayloadAction<EhrDistributionSummary[]>) {
      state.wardDistributionData = action.payload;
      state.loading = false;
    },
    fetchAgeDistributionSuccess(state, action: PayloadAction<EhrDistributionSummary[]>) {
      state.ageDistributionData = action.payload;
      state.loading = false;
    },
    fetchAwareSummarySuccess(state, action: PayloadAction<EhrResistanceSummary[]>) {
      state.awareData = action.payload;
      state.loading = false;
    },
    fetchCultureSourceSummarySuccess(state, action: PayloadAction<EhrResistanceSummary[]>) {
      state.cultureSourceData = action.payload;
      state.loading = false;
    },
    fetchStayDurationSummarySuccess(state, action: PayloadAction<EhrResistanceSummary[]>) {
      state.stayDurationData = action.payload;
      state.loading = false;
    },
    fetchMdrSummarySuccess(state, action: PayloadAction<EhrDistributionSummary[]>) {
      state.mdrData = action.payload;
      state.loading = false;
    },
    summaryFailure(state, action: PayloadAction<string>) {
      state.loading = false;
      state.error = action.payload;
    },
  },
});

export const {
  initializeSummaryRequest,
  fetchSummaryRequest,
  fetchWardSummarySuccess,
  fetchAgeSummarySuccess,
  fetchGenderResistanceSuccess,
  fetchGenderDistributionSuccess,
  fetchWardDistributionSuccess,
  fetchAgeDistributionSuccess,
  fetchAwareSummarySuccess,
  fetchCultureSourceSummarySuccess,
  fetchStayDurationSummarySuccess,
  fetchMdrSummarySuccess,
  summaryFailure,
} = clinicalSummarySlice.actions;

export default clinicalSummarySlice.reducer;
