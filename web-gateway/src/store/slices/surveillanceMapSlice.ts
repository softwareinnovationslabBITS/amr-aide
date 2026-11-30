// Author: vishrut.bhushan
// AMR geographic resistance map data state
import { createSlice, type PayloadAction } from '@reduxjs/toolkit';
import type { MapState, CountryResistanceData, StateResistanceData, ResistanceFilterPayload } from '../../types/surveillance';

const DEFAULT_FILTERS: ResistanceFilterPayload = {
  antibioticClasses: [],
  pathogenGenus: [],
  years: [],
  type: 'resistance',
};

const initialState: MapState = {
  loading: false,
  error: null,
  countryData: [],
  stateData: [],
  mapLevel: 'countries',
  filters: DEFAULT_FILTERS,
};

const surveillanceMapSlice = createSlice({
  name: 'surveillanceMap',
  initialState,
  reducers: {
    fetchMapDataRequest(state, _action: PayloadAction<ResistanceFilterPayload>) {
      state.loading = true;
      state.error = null;
      state.filters = _action.payload;
    },
    fetchMapDataSuccess(state, action: PayloadAction<CountryResistanceData[]>) {
      state.loading = false;
      state.countryData = action.payload;
    },
    fetchMapDataFailure(state, action: PayloadAction<string>) {
      state.loading = false;
      state.error = action.payload;
    },
    fetchStateDataRequest(state, _action: PayloadAction<ResistanceFilterPayload>) {
      state.loading = true;
      state.error = null;
      state.mapLevel = 'states';
      state.filters = _action.payload;
    },
    fetchStateDataSuccess(state, action: PayloadAction<StateResistanceData[]>) {
      state.loading = false;
      state.stateData = action.payload;
    },
    fetchStateDataFailure(state, action: PayloadAction<string>) {
      state.loading = false;
      state.error = action.payload;
    },
    setMapLevel(state, action: PayloadAction<'countries' | 'states'>) {
      state.mapLevel = action.payload;
    },
    backToNation(state) {
      state.mapLevel = 'countries';
      state.stateData = [];
    },
  },
});

export const {
  fetchMapDataRequest,
  fetchMapDataSuccess,
  fetchMapDataFailure,
  fetchStateDataRequest,
  fetchStateDataSuccess,
  fetchStateDataFailure,
  setMapLevel,
  backToNation,
} = surveillanceMapSlice.actions;

export default surveillanceMapSlice.reducer;
