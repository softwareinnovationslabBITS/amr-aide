// Author: vishrut.bhushan
// AMR chart visualizations data state
import { createSlice, type PayloadAction } from '@reduxjs/toolkit';
import type {
  ChartsState,
  ResistanceTrendData,
  CategoryCountData,
  ResistanceCategoryData,
  ChartFilterPayload,
  DropdownOption,
} from '../../types/surveillance';

const DEFAULT_CHART_FILTERS: ChartFilterPayload = { antibioticClasses: [], pathogenGenus: [], countries: [] };

const initialState: ChartsState = {
  loading: false,
  error: null,
  trendData: [],
  sourceData: [],
  ageData: [],
  genderData: [],
  patientTypeData: [],
  sourceResistanceData: [],
  ageResistanceData: [],
  awareData: [],
  antibioticClasses: [],
  countries: [],
  filters: DEFAULT_CHART_FILTERS,
  metric: 'resistance',
};

const surveillanceChartsSlice = createSlice({
  name: 'surveillanceCharts',
  initialState,
  reducers: {
    fetchChartsAntibioticClassesRequest(state) {
      state.loading = true;
    },
    fetchChartsAntibioticClassesSuccess(state, action: PayloadAction<DropdownOption[]>) {
      state.antibioticClasses = action.payload;
      state.loading = false;
    },
    fetchChartsCountriesRequest(state) {
      state.loading = true;
    },
    fetchChartsCountriesSuccess(state, action: PayloadAction<DropdownOption[]>) {
      state.countries = action.payload;
      state.loading = false;
    },
    applyChartsFiltersRequest(state, action: PayloadAction<ChartFilterPayload>) {
      state.loading = true;
      state.error = null;
      state.filters = action.payload;
    },
    fetchTrendDataSuccess(state, action: PayloadAction<ResistanceTrendData[]>) {
      state.trendData = action.payload;
      state.loading = false;
    },
    fetchSourceDataSuccess(state, action: PayloadAction<CategoryCountData[]>) {
      state.sourceData = action.payload;
      state.loading = false;
    },
    fetchAgeDataSuccess(state, action: PayloadAction<CategoryCountData[]>) {
      state.ageData = action.payload;
      state.loading = false;
    },
    fetchGenderDataSuccess(state, action: PayloadAction<ResistanceCategoryData[]>) {
      state.genderData = action.payload;
      state.loading = false;
    },
    fetchPatientTypeDataSuccess(state, action: PayloadAction<ResistanceCategoryData[]>) {
      state.patientTypeData = action.payload;
      state.loading = false;
    },
    fetchSourceResistanceDataSuccess(state, action: PayloadAction<ResistanceCategoryData[]>) {
      state.sourceResistanceData = action.payload;
      state.loading = false;
    },
    fetchAgeResistanceDataSuccess(state, action: PayloadAction<ResistanceCategoryData[]>) {
      state.ageResistanceData = action.payload;
      state.loading = false;
    },
    fetchAwareDataSuccess(state, action: PayloadAction<ResistanceCategoryData[]>) {
      state.awareData = action.payload;
      state.loading = false;
    },

    chartsFailure(state, action: PayloadAction<string>) {
      state.loading = false;
      state.error = action.payload;
    },
    setMetric(state, action: PayloadAction<'resistance' | 'susceptibility'>) {
      state.metric = action.payload;
    },
  },
});

export const {
  fetchChartsAntibioticClassesRequest,
  fetchChartsAntibioticClassesSuccess,
  fetchChartsCountriesRequest,
  fetchChartsCountriesSuccess,
  applyChartsFiltersRequest,
  fetchTrendDataSuccess,
  fetchSourceDataSuccess,
  fetchAgeDataSuccess,
  fetchGenderDataSuccess,
  fetchPatientTypeDataSuccess,
  fetchSourceResistanceDataSuccess,
  fetchAgeResistanceDataSuccess,
  fetchAwareDataSuccess,
  chartsFailure,
  setMetric,
} = surveillanceChartsSlice.actions;

export default surveillanceChartsSlice.reducer;
