// Author: vishrut.bhushan
// Talk to Data (NL2SQL) state slice
import { createSlice, PayloadAction } from '@reduxjs/toolkit';
import type { TalkToDataDomain, TalkToDataRequest, TalkToDataResponse, TalkToDataState } from '../../types/talkToData';

const initialState: TalkToDataState = {
  domain: 'SURVEILLANCE',
  isSubmitting: false,
  error: null,
  response: null,
};

const talkToDataSlice = createSlice({
  name: 'talkToData',
  initialState,
  reducers: {
    setDomain(state, action: PayloadAction<TalkToDataDomain>) {
      state.domain = action.payload;
    },
    submitQueryRequest(state, _action: PayloadAction<TalkToDataRequest>) {
      state.isSubmitting = true;
      state.error = null;
      state.response = null;
    },
    submitQuerySuccess(state, action: PayloadAction<TalkToDataResponse>) {
      state.isSubmitting = false;
      state.response = action.payload;
    },
    submitQueryFailure(state, action: PayloadAction<string>) {
      state.isSubmitting = false;
      state.error = action.payload;
    },
    clearQuery(state) {
      state.response = null;
      state.error = null;
    },
  },
});

export const {
  setDomain,
  submitQueryRequest,
  submitQuerySuccess,
  submitQueryFailure,
  clearQuery,
} = talkToDataSlice.actions;

export default talkToDataSlice.reducer;
