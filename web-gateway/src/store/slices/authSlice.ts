// Author: vishrut.bhushan
// Auth state management with login, periodic validation heartbeat, and session extension
import { createSlice, PayloadAction } from '@reduxjs/toolkit';
import type { AuthState, User } from '../../types/auth';

const initialState: AuthState = {
  token: null,
  user: null,
  isAuthenticated: false,
  isLoading: false,
  error: null,
  sessionExpiry: null,
  remainingTime: null,
  validationPollingConnected: false,
  showExtendModal: false,
  suppressModalUntil: null,
  signupComplete: false,
  isBootstrapped: false,
  signupRequireOtp: false,
  signupOtpEmail: null,
};

const authSlice = createSlice({
  name: 'auth',
  initialState,
  reducers: {
    loginRequest: (state, _action: PayloadAction<{ email: string; password: string }>) => {
      state.isLoading = true;
      state.error = null;
    },
    loginSuccess: (state, action: PayloadAction<{ token: string; user: User; expiry: number }>) => {
      state.token = action.payload.token;
      state.user = action.payload.user;
      state.sessionExpiry = action.payload.expiry;
      state.isAuthenticated = true;
      state.isLoading = false;
      state.error = null;
      state.isBootstrapped = true;
      state.signupRequireOtp = false;
      state.signupOtpEmail = null;
    },
    loginFailure: (state, action: PayloadAction<string>) => {
      state.isLoading = false;
      state.error = action.payload;
      state.isBootstrapped = true;
    },
    signupRequest: (state, _action: PayloadAction<any>) => {
      state.isLoading = true;
      state.error = null;
      state.signupComplete = false;
      state.signupRequireOtp = false;
      state.signupOtpEmail = null;
    },
    signupOtpRequired: (state, action: PayloadAction<{ email: string }>) => {
      state.isLoading = false;
      state.signupRequireOtp = true;
      state.signupOtpEmail = action.payload.email;
      state.error = null;
    },
    verifySignupOtpRequest: (state, _action: PayloadAction<{ email: string; otp: string }>) => {
      state.isLoading = true;
      state.error = null;
    },
    cancelSignupOtp: (state) => {
      state.signupRequireOtp = false;
      state.signupOtpEmail = null;
      state.isLoading = false;
      state.error = null;
    },
    signupSuccess: (state) => {
      state.isLoading = false;
      state.error = null;
      state.signupComplete = true;
      state.signupRequireOtp = false;
      state.signupOtpEmail = null;
    },
    signupFailure: (state, action: PayloadAction<string>) => {
      state.isLoading = false;
      state.error = action.payload;
      state.signupComplete = false;
    },
    restoreSession: (state, action: PayloadAction<{ token: string; user: User; expiry: number }>) => {
      state.token = action.payload.token;
      state.user = action.payload.user;
      state.sessionExpiry = action.payload.expiry;
      state.isAuthenticated = true;
      state.isBootstrapped = true;
    },
    extendSessionRequest: (state) => {
      state.isLoading = true;
    },
    extendSessionSuccess: (state, action: PayloadAction<{ token: string; expiry: number }>) => {
      state.token = action.payload.token;
      state.sessionExpiry = action.payload.expiry;
      state.isLoading = false;
    },
    extendSessionFailure: (state, action: PayloadAction<string>) => {
      state.isLoading = false;
      state.error = action.payload;
    },
    logout: () => ({
      ...initialState,
      isBootstrapped: true,
    }),
    clearError: (state) => {
      state.error = null;
      state.signupComplete = false;
    },
    bootstrapApp: (state) => {
      state.isBootstrapped = true;
    },
    resetSignupStatus: (state) => {
      state.signupComplete = false;
    },
    startValidationPolling: (state) => {
      state.validationPollingConnected = false;
    },
    validationPollingConnected: (state) => {
      state.validationPollingConnected = true;
    },
    validationPollingDisconnected: (state) => {
      state.validationPollingConnected = false;
    },
    validationHeartbeat: (state, action: PayloadAction<{ remainingTime: number; expiryTime?: number }>) => {
      const expiresAt = action.payload.expiryTime || (Date.now() + action.payload.remainingTime);
      state.sessionExpiry = expiresAt;
      state.remainingTime = action.payload.remainingTime;

      const isSuppressed = state.suppressModalUntil !== null && Date.now() < state.suppressModalUntil;

      if (
        action.payload.remainingTime <= 300000 &&
        action.payload.remainingTime > 0 &&
        !state.showExtendModal &&
        !state.isLoading &&
        !isSuppressed
      ) {
        state.showExtendModal = true;
      }
    },
    showExtendModal: (state) => {
      state.showExtendModal = true;
    },
    /**
     * User clicked "Extend Session" - just hide the modal.
     * No suppression needed: the server will return an updated expiryTime
     * on the next heartbeat so remainingTime will be well above 5 minutes.
     */
    hideExtendModal: (state) => {
      state.showExtendModal = false;
      state.suppressModalUntil = null;
    },
    /**
     * User clicked "Cancel" - hide the modal AND suppress it from
     * re-appearing on subsequent heartbeats. The session will expire
     * naturally; we should not keep nagging the user.
     */
    cancelExtendModal: (state) => {
      state.showExtendModal = false;
      state.suppressModalUntil = Date.now() + 3_600_000; // never re-show this session
    },
  },
});

export const {
  loginRequest,
  loginSuccess,
  loginFailure,
  signupRequest,
  signupOtpRequired,
  verifySignupOtpRequest,
  cancelSignupOtp,
  signupSuccess,
  signupFailure,
  restoreSession,
  extendSessionRequest,
  extendSessionSuccess,
  extendSessionFailure,
  logout,
  clearError,
  startValidationPolling,
  validationPollingConnected,
  validationPollingDisconnected,
  validationHeartbeat,
  showExtendModal,
  hideExtendModal,
  cancelExtendModal,
  bootstrapApp,
  resetSignupStatus,
} = authSlice.actions;

export default authSlice.reducer;
