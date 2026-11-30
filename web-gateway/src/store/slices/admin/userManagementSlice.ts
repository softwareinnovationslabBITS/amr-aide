// Author: vishrut.bhushan
// Admin user CRUD operations state
import { createSlice, PayloadAction } from '@reduxjs/toolkit';
import type { UserManagementState, User } from '../../../types/admin';

const initialState: UserManagementState = {
  users: [],
  isLoading: false,
  error: null,
  selectedUser: null,
  actionLoading: false,
  actionError: null,
};

const userManagementSlice = createSlice({
  name: 'userManagement',
  initialState,
  reducers: {
    fetchUsersRequest: (state) => {
      state.isLoading = true;
      state.error = null;
    },
    fetchUsersSuccess: (state, action: PayloadAction<User[]>) => {
      state.isLoading = false;
      state.users = action.payload;
    },
    fetchUsersFailure: (state, action: PayloadAction<string>) => {
      state.isLoading = false;
      state.error = action.payload;
    },

    promoteUserRequest: (state, action: PayloadAction<{ userId: number }>) => {
      state.actionLoading = true;
      state.actionError = null;
    },
    promoteUserSuccess: (state, action: PayloadAction<User>) => {
      state.actionLoading = false;
      const index = state.users.findIndex(u => u.id === action.payload.id);
      if (index !== -1) {
        state.users[index] = action.payload;
      }
    },
    promoteUserFailure: (state, action: PayloadAction<string>) => {
      state.actionLoading = false;
      state.actionError = action.payload;
    },

    deleteUserRequest: (state, action: PayloadAction<{ userId: number }>) => {
      state.actionLoading = true;
      state.actionError = null;
    },
    deleteUserSuccess: (state, action: PayloadAction<number>) => {
      state.actionLoading = false;
      state.users = state.users.filter(u => u.id !== action.payload);
    },
    deleteUserFailure: (state, action: PayloadAction<string>) => {
      state.actionLoading = false;
      state.actionError = action.payload;
    },

    activateUserRequest: (state, action: PayloadAction<{ userId: number }>) => {
      state.actionLoading = true;
      state.actionError = null;
    },
    activateUserSuccess: (state, action: PayloadAction<User>) => {
      state.actionLoading = false;
      const index = state.users.findIndex(u => u.id === action.payload.id);
      if (index !== -1) {
        state.users[index] = action.payload;
      }
    },
    activateUserFailure: (state, action: PayloadAction<string>) => {
      state.actionLoading = false;
      state.actionError = action.payload;
    },

    inactivateUserRequest: (state, action: PayloadAction<{ userId: number }>) => {
      state.actionLoading = true;
      state.actionError = null;
    },
    inactivateUserSuccess: (state, action: PayloadAction<User>) => {
      state.actionLoading = false;
      const index = state.users.findIndex(u => u.id === action.payload.id);
      if (index !== -1) {
        state.users[index] = action.payload;
      }
    },
    inactivateUserFailure: (state, action: PayloadAction<string>) => {
      state.actionLoading = false;
      state.actionError = action.payload;
    },

    clearError: (state) => {
      state.error = null;
      state.actionError = null;
    },
  },
});

export const {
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
  clearError,
} = userManagementSlice.actions;

export default userManagementSlice.reducer;
