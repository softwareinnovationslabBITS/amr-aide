// Author: vishrut.bhushan
// Redux store configuration with saga middleware and combined reducers
import { configureStore } from '@reduxjs/toolkit';
import createSagaMiddleware from 'redux-saga';
import authReducer from './slices/authSlice';
import notificationReducer from './slices/notificationSlice';
import userManagementReducer from './slices/admin/userManagementSlice';
import datasetUploadReducer from './slices/admin/datasetUploadSlice';
import modelJobsReducer from './slices/admin/modelJobsSlice';
import surveillanceMapReducer from './slices/surveillanceMapSlice';
import surveillanceChartsReducer from './slices/surveillanceChartsSlice';
import surveillanceFilterReducer from './slices/surveillanceFilterSlice';
import predictionReducer from './slices/predictionSlice';
import talkToDataReducer from './slices/talkToDataSlice';
import clinicalAntibiogramReducer from './slices/clinicalAntibiogramSlice';
import clinicalScatterReducer from './slices/clinicalScatterSlice';
import clinicalSummaryReducer from './slices/clinicalSummarySlice';

import rootSaga from './sagas/rootSaga';

const sagaMiddleware = createSagaMiddleware();

/** Configured Redux store with saga middleware and all feature reducers. */
export const store = configureStore({
  reducer: {
    auth: authReducer,
    notification: notificationReducer,
    userManagement: userManagementReducer,
    datasetUploads: datasetUploadReducer,
    modelJobs: modelJobsReducer,
    surveillanceMap: surveillanceMapReducer,
    surveillanceCharts: surveillanceChartsReducer,
    surveillanceFilter: surveillanceFilterReducer,
    clinicalAntibiogram: clinicalAntibiogramReducer,
    clinicalScatter: clinicalScatterReducer,
    clinicalSummary: clinicalSummaryReducer,
    prediction: predictionReducer,
    talkToData: talkToDataReducer,
  },
  middleware: (getDefaultMiddleware) =>
    getDefaultMiddleware({ thunk: false, serializableCheck: false }).concat(sagaMiddleware),
  devTools: process.env.NODE_ENV !== 'production',
});

sagaMiddleware.run(rootSaga);

/** Top-level application state derived from all combined reducers. */
export type RootState = ReturnType<typeof store.getState>;
/** Typed dispatch that includes saga middleware. */
export type AppDispatch = typeof store.dispatch;

export default store;
