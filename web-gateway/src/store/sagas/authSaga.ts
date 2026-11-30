// Author: vishrut.bhushan
// Auth saga handling login, signup, session validation polling, and session lifecycle
import { call, put, takeLatest, select, delay, race, take } from 'redux-saga/effects';
import { PayloadAction } from '@reduxjs/toolkit';
import { authService } from '../../services/authService';
import { saveAuth, clearAuth, getToken } from '../../utils/storage';
import { addNotification } from '../slices/notificationSlice';
import {
  loginRequest,
  loginSuccess,
  loginFailure,
  signupRequest,
  signupOtpRequired,
  verifySignupOtpRequest,
  signupSuccess,
  signupFailure,
  extendSessionRequest,
  extendSessionSuccess,
  extendSessionFailure,
  logout,
  startValidationPolling,
  validationPollingConnected,
  validationPollingDisconnected,
  validationHeartbeat,
} from '../slices/authSlice';
import type { LoginRequest, SignupRequest, AuthResponse, SignupResponse, VerifyOtpRequest } from '../../types/auth';
import type { RootState } from '../index';

/** Authenticates the user and starts token-validation polling. */
function* handleLogin(action: PayloadAction<LoginRequest>) {
  try {
    const response: AuthResponse = yield call(authService.login, action.payload);
    
    const user = {
      id: response.userId,
      email: response.email,
      role: response.role,
      firstName: response.firstName,
      lastName: response.lastName,
    };

    const expiry = Date.now() + response.expiresIn * 1000;
    
    saveAuth(response.accessToken, user, response.expiresIn);
    
    yield put(loginSuccess({ token: response.accessToken, user, expiry }));
    
    yield put(startValidationPolling());
  } catch (error: any) {
    const errorMessage = error.message || 'Login failed';
    yield put(addNotification({
      type: 'error',
      message: errorMessage,
      duration: 5000,
    }));
    yield put(loginFailure(errorMessage));
  }
}

/** Registers a new user account. */
function* handleSignup(action: PayloadAction<SignupRequest>) {
  try {
    const response: SignupResponse = yield call(authService.signup, action.payload);
    
    if (response.requireOtp) {
      yield put(signupOtpRequired({ email: action.payload.email }));
      yield put(addNotification({
        type: 'info',
        message: response.message || 'Verification code sent to your email to complete registration.',
        duration: 5000,
      }));
      return;
    }

    yield put(addNotification({
      type: 'success',
      message: response.message || 'Account created successfully! Please log in with your credentials.',
      duration: 5000,
    }));
    
    yield put(signupSuccess());
  } catch (error: any) {
    yield put(addNotification({
      type: 'error',
      message: error.message || 'Signup failed',
      duration: 5000,
    }));
    yield put(signupFailure(error.message || 'Signup failed'));
  }
}

/** Refreshes the auth token and restarts validation polling with the new token. */
function* handleExtendSession() {
  try {
    const token: string = yield call(getToken);
    if (!token) {
      yield put(extendSessionFailure('No token found'));
      yield put(addNotification({
        type: 'error',
        message: 'Session expired. Please log in again.',
        duration: 5000,
      }));
      yield put(logout());
      return;
    }

    const response: AuthResponse = yield call(authService.extendToken, token);
    
    const userStr = localStorage.getItem('authUser');
    let user = userStr ? JSON.parse(userStr) : null;
    
    const expiry = Date.now() + response.expiresIn * 1000;
    
    if (user) {
      user.firstName = response.firstName ?? user.firstName;
      user.lastName = response.lastName ?? user.lastName;
      saveAuth(response.accessToken, user, response.expiresIn);
    }
    
    yield put(extendSessionSuccess({ token: response.accessToken, expiry }));
    yield put(addNotification({
      type: 'success',
      message: 'Session extended successfully!',
      duration: 3000,
    }));

    yield put(startValidationPolling());
  } catch (error: any) {
    yield put(extendSessionFailure(error.message || 'Failed to extend session'));
    yield put(addNotification({
      type: 'error',
      message: error.message || 'Failed to extend session. Logging out.',
      duration: 5000,
    }));
    yield put(logout());
  }
}

/** Starts one-minute token validation polling and updates session timing state. */
function* handleStartValidationPolling() {
  try {
    const initialState: RootState = yield select();
    if (!initialState.auth.token) {
      return;
    }

    yield put(validationPollingConnected());

    while (true) {
      const state: RootState = yield select();
      const token = state.auth.token;
      if (!token) {
        yield put(validationPollingDisconnected());
        return;
      }

      const validation: { valid: boolean; remainingTime?: number; expiryTime?: number; error?: string } =
        yield call(authService.validateToken, token);

      if (!validation.valid) {
        yield put(addNotification({
          type: 'error',
          message: validation.error || 'Your session has expired. Please log in again.',
          duration: 5000,
        }));
        yield put(logout());
        return;
      }

      const now = Date.now();
      const expiryTime = validation.expiryTime
        || (validation.remainingTime != null ? now + validation.remainingTime : now);
      const remainingTime = validation.remainingTime != null
        ? validation.remainingTime
        : Math.max(0, expiryTime - now);

      yield put(validationHeartbeat({
        remainingTime,
        expiryTime,
      }));

      const { loggedOut } = yield race({
        loggedOut: take(logout.type),
        timeout: delay(60_000),
      });
      if (loggedOut) {
        yield put(validationPollingDisconnected());
        return;
      }
    }
  } catch {
    yield put(validationPollingDisconnected());
  }
}

/** Stops validation polling and clears persisted auth on logout. */
function* handleLogout() {
  try {
    const token: string = yield call(getToken);
    if (token) {
      try {
        yield call(authService.logout, token);
      } catch {
        // Server-side revoke failure should not block local logout.
      }
    }

    clearAuth();
  } catch {
    // ignore
  } finally {
    yield put(validationPollingDisconnected());
  }
}

/** Verifies 6-digit OTP to complete account registration. */
function* handleVerifySignupOtp(action: PayloadAction<VerifyOtpRequest>) {
  try {
    const response: SignupResponse = yield call(authService.verifySignupOtp, action.payload);
    yield put(addNotification({
      type: 'success',
      message: response.message || 'Account verified and created successfully! Please log in.',
      duration: 5000,
    }));
    yield put(signupSuccess());
  } catch (error: any) {
    const errorMessage = error.message || 'Verification failed';
    yield put(addNotification({
      type: 'error',
      message: errorMessage,
      duration: 5000,
    }));
    yield put(signupFailure(errorMessage));
  }
}

/** Watcher saga that binds auth-related actions to their handlers. */
export default function* authSaga() {
  yield takeLatest(loginRequest.type, handleLogin);
  yield takeLatest(signupRequest.type, handleSignup);
  yield takeLatest(verifySignupOtpRequest.type, handleVerifySignupOtp);
  yield takeLatest(extendSessionRequest.type, handleExtendSession);
  yield takeLatest(logout.type, handleLogout);
  yield takeLatest(startValidationPolling.type, handleStartValidationPolling);
}
