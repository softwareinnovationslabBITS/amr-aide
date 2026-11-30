// Author: vishrut.bhushan
// AMR filter metadata dropdowns state
import { createSlice, type PayloadAction } from '@reduxjs/toolkit';
import type { FilterState, DropdownOption } from '../../types/surveillance';

const initialState: FilterState = {
  loading: false,
  antibioticClasses: [],
  pathogenGenus: [],
  years: [],
};

const surveillanceFilterSlice = createSlice({
  name: 'surveillanceFilter',
  initialState,
  reducers: {
    fetchAntibioticClassesRequest(state) {
      state.loading = true;
    },
    fetchAntibioticClassesSuccess(state, action: PayloadAction<DropdownOption[]>) {
      state.antibioticClasses = action.payload;
      state.loading = false;
    },
    fetchPathogenGenusRequest(state) {
      state.loading = true;
    },
    fetchPathogenGenusSuccess(state, action: PayloadAction<DropdownOption[]>) {
      state.pathogenGenus = action.payload;
      state.loading = false;
    },
    fetchYearsRequest(state) {
      state.loading = true;
    },
    fetchYearsSuccess(state, action: PayloadAction<DropdownOption[]>) {
      state.years = action.payload;
      state.loading = false;
    },
    filterFailure(state) {
      state.loading = false;
    },
  },
});

export const {
  fetchAntibioticClassesRequest,
  fetchAntibioticClassesSuccess,
  fetchPathogenGenusRequest,
  fetchPathogenGenusSuccess,
  fetchYearsRequest,
  fetchYearsSuccess,
  filterFailure,
} = surveillanceFilterSlice.actions;

export default surveillanceFilterSlice.reducer;
