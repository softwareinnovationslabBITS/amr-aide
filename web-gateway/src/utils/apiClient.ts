// Author: vishrut.bhushan
// HTTP fetch wrapper with JWT auth, 401 intercept, and error handling

import { store } from '../store';
import { logout } from '../store/slices/authSlice';
import { addNotification } from '../store/slices/notificationSlice';
import { getToken } from './storage';

/** Fetch wrapper that intercepts 401/440 responses to trigger logout. */
export async function apiFetch(url: string, options: RequestInit = {}): Promise<Response> {
  try {
    const headers = new Headers(options.headers || {});
    if (!headers.has('Authorization')) {
      const token = getToken();
      if (token) {
        headers.set('Authorization', `Bearer ${token}`);
      }
    }
    if (!headers.has('Content-Type') && !(options.body instanceof FormData)) {
      headers.set('Content-Type', 'application/json');
    }

    const response = await fetch(url, { ...options, headers });
    const isLogoutRequest = url.includes('/auth/logout');

    if ((response.status === 401 || response.status === 440) && !isLogoutRequest) {
      const state = store.getState();
      if (state.auth.isAuthenticated) {
        store.dispatch(addNotification({
          type: 'error',
          message: 'Your session has expired. Please log in again.',
          duration: 5000,
        }));

        store.dispatch(logout());
      }

      throw new Error('Session expired');
    }

    return response;
  } catch (error) {
    throw error;
  }
}

/** Returns standard auth headers with Bearer token, optional X-User-ID, and JSON content type. */
export function getAuthHeaders(token: string): Record<string, string> {
  const headers: Record<string, string> = {
    'Authorization': `Bearer ${token}`,
    'Content-Type': 'application/json',
  };
  try {
    const state = store?.getState();
    const userId = state?.auth?.user?.id;
    if (userId) {
      headers['X-User-ID'] = String(userId);
    }
  } catch (ignored) {}
  return headers;
}
