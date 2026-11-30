// Author: vishrut.bhushan
// Saga for admin user CRUD operations
import { call, put, takeEvery } from 'redux-saga/effects';
import { PayloadAction } from '@reduxjs/toolkit';
import {
  fetchUsersRequest,
  fetchUsersSuccess,
  fetchUsersFailure,
  promoteUserRequest,
  promoteUserSuccess,
  promoteUserFailure,
  deleteUserRequest,
  deleteUserSuccess,
  deleteUserFailure,
  activateUserRequest,
  activateUserSuccess,
  activateUserFailure,
  inactivateUserRequest,
  inactivateUserSuccess,
  inactivateUserFailure,
} from '../slices/admin/userManagementSlice';
import { addNotification } from '../slices/notificationSlice';
import { userManagementService } from '../../services/userManagementService';
import type { User } from '../../types/admin';

/** Fetches the full user list for the admin panel. */
function* fetchUsersSaga() {
  try {
    const response: User[] = yield call(userManagementService.fetchUsers);
    yield put(fetchUsersSuccess(response));
  } catch (error: any) {
    const errorMessage = error?.message || 'Failed to fetch users';
    yield put(fetchUsersFailure(errorMessage));
    yield put(addNotification({
      type: 'error',
      message: errorMessage,
      duration: 5000,
    }));
  }
}

/** Promotes a user to ADMIN role and refreshes the list. */
function* promoteUserSaga(action: PayloadAction<{ userId: number }>) {
  try {
    const userId = action.payload.userId;
    const response: User = yield call(userManagementService.promoteUser, userId);
    yield put(promoteUserSuccess(response));
    yield put(addNotification({
      type: 'success',
      message: 'User promoted to ADMIN successfully',
      duration: 3000,
    }));
    yield put(fetchUsersRequest());
  } catch (error: any) {
    const errorMessage = error?.message || 'Failed to promote user';
    yield put(promoteUserFailure(errorMessage));
    yield put(addNotification({
      type: 'error',
      message: errorMessage,
      duration: 5000,
    }));
  }
}

/** Deletes a user account and refreshes the list. */
function* deleteUserSaga(action: PayloadAction<{ userId: number }>) {
  try {
    const userId = action.payload.userId;
    yield call(userManagementService.deleteUser, userId);
    yield put(deleteUserSuccess(userId));
    yield put(addNotification({
      type: 'success',
      message: 'User deleted successfully',
      duration: 3000,
    }));
    yield put(fetchUsersRequest());
  } catch (error: any) {
    const errorMessage = error?.message || 'Failed to delete user';
    yield put(deleteUserFailure(errorMessage));
    yield put(addNotification({
      type: 'error',
      message: errorMessage,
      duration: 5000,
    }));
  }
}

/** Activates a user account and refreshes the list. */
function* activateUserSaga(action: PayloadAction<{ userId: number }>) {
  try {
    const userId = action.payload.userId;
    const response: User = yield call(userManagementService.activateUser, userId);
    yield put(activateUserSuccess(response));
    yield put(addNotification({
      type: 'success',
      message: 'User activated successfully',
      duration: 3000,
    }));
    yield put(fetchUsersRequest());
  } catch (error: any) {
    const errorMessage = error?.message || 'Failed to activate user';
    yield put(activateUserFailure(errorMessage));
    yield put(addNotification({
      type: 'error',
      message: errorMessage,
      duration: 5000,
    }));
  }
}

/** Inactivates a user account and refreshes the list. */
function* inactivateUserSaga(action: PayloadAction<{ userId: number }>) {
  try {
    const userId = action.payload.userId;
    const response: User = yield call(userManagementService.inactivateUser, userId);
    yield put(inactivateUserSuccess(response));
    yield put(addNotification({
      type: 'success',
      message: 'User inactivated successfully',
      duration: 3000,
    }));
    yield put(fetchUsersRequest());
  } catch (error: any) {
    const errorMessage = error?.message || 'Failed to inactivate user';
    yield put(inactivateUserFailure(errorMessage));
    yield put(addNotification({
      type: 'error',
      message: errorMessage,
      duration: 5000,
    }));
  }
}

/** Watcher saga for all user management admin actions. */
export default function* userManagementSaga() {
  yield takeEvery(fetchUsersRequest.type, fetchUsersSaga);
  yield takeEvery(promoteUserRequest.type, promoteUserSaga);
  yield takeEvery(deleteUserRequest.type, deleteUserSaga);
  yield takeEvery(activateUserRequest.type, activateUserSaga);
  yield takeEvery(inactivateUserRequest.type, inactivateUserSaga);
}
