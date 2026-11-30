// Author: vishrut.bhushan
// Toast notification queue state management
import { createSlice, PayloadAction } from '@reduxjs/toolkit';

export type NotificationType = 'success' | 'error' | 'warning' | 'info';

export interface Notification {
  id: string;
  type: NotificationType;
  message: string;
  duration?: number; // in milliseconds, undefined = no auto-dismiss
}

export interface NotificationState {
  notifications: Notification[];
  warningCooldownByMessage: Record<string, number>;
}

const initialState: NotificationState = {
  notifications: [],
  warningCooldownByMessage: {},
};

const MAX_NOTIFICATIONS = 5;
const NOTIFICATION_DURATION_MS = 5000;
const WARNING_DEDUPE_WINDOW_MS = 3000;

const normalizeWarningMessage = (message: string): string => message.trim().toLowerCase();

const notificationSlice = createSlice({
  name: 'notification',
  initialState,
  reducers: {
    addNotification: (state, action: PayloadAction<Omit<Notification, 'id'>>) => {
      const now = Date.now();
      if (action.payload.type === 'warning') {
        const warningKey = normalizeWarningMessage(action.payload.message);
        const previousShownAt = state.warningCooldownByMessage[warningKey];
        if (previousShownAt && (now - previousShownAt) < WARNING_DEDUPE_WINDOW_MS) {
          return;
        }
        state.warningCooldownByMessage[warningKey] = now;
      }

      if (state.notifications.length >= MAX_NOTIFICATIONS) {
        state.notifications.shift();
      }
      const id = now.toString();
      state.notifications.push({
        id,
        type: action.payload.type,
        message: action.payload.message,
        duration: NOTIFICATION_DURATION_MS,
      });
    },
    removeNotification: (state, action: PayloadAction<string>) => {
      state.notifications = state.notifications.filter((n) => n.id !== action.payload);
    },
    clearNotifications: (state) => {
      state.notifications = [];
      state.warningCooldownByMessage = {};
    },
  },
});

/** Actions for adding, removing, and clearing toast notifications. */
export const { addNotification, removeNotification, clearNotifications } =
  notificationSlice.actions;

export default notificationSlice.reducer;
