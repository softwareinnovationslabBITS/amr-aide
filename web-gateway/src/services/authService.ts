// Author: vishrut.bhushan
// Auth API service for login, signup, token validation, and extension

import { API_ENDPOINTS } from '../config/api';
import { apiFetch, getAuthHeaders } from '../utils/apiClient';
import { getToken } from '../utils/storage';
import type { LoginRequest, SignupRequest, SignupResponse, AuthResponse } from '../types/auth';

export interface ValidateTokenResponse {
  valid: boolean;
  status?: string;
  remainingTime?: number;
  expiryTime?: number;
  showExtendModal?: boolean;
  error?: string;
}

export const authService = {
  /** Authenticates user credentials and returns an access token. */
  async login(credentials: LoginRequest): Promise<AuthResponse> {
    const response = await fetch(API_ENDPOINTS.LOGIN, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(credentials),
    });

    if (!response.ok) {
      const error = await response.json().catch(() => ({ error: 'Login failed' }));
      let errorMessage = error.error || error.message || 'Login failed';
      if (error.attemptsRemaining !== undefined && error.attemptsRemaining !== null) {
        if (error.attemptsRemaining > 0) {
          errorMessage = `${errorMessage.split('(')[0].trim()} (${error.attemptsRemaining} attempt${error.attemptsRemaining === 1 ? '' : 's'} remaining)`;
        }
      }
      
      throw new Error(errorMessage);
    }

    return response.json();
  },

  /** Registers a new user account. */
  async signup(credentials: SignupRequest): Promise<SignupResponse> {
    const response = await fetch(API_ENDPOINTS.SIGNUP, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(credentials),
    });

    if (!response.ok) {
      const error = await response.json().catch(() => ({ message: 'Signup failed' }));
      throw new Error(error.message || 'Signup failed');
    }

    return response.json();
  },

  /** Checks if the current JWT is still valid. */
  async validateToken(token: string): Promise<ValidateTokenResponse> {
    try {
      const response = await fetch(API_ENDPOINTS.VALIDATE_TOKEN, {
        method: 'GET',
        headers: {
          Authorization: `Bearer ${token}`,
        },
      });

      if (!response.ok) {
        const body = await response.json().catch(() => ({}));
        return {
          valid: false,
          error: body?.error || `Validation failed (${response.status})`,
        };
      }

      return response.json();
    } catch (error) {
      return { valid: false, error: 'Validation request failed' };
    }
  },

  /** Requests a new token to extend the current session. */
  async extendToken(token: string): Promise<AuthResponse> {
    const response = await apiFetch(API_ENDPOINTS.EXTEND_TOKEN, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${token}`,
      },
    });

    if (!response.ok) {
      throw new Error('Failed to extend token');
    }

    return response.json();
  },

  /** Revokes the current access token on the server. */
  async logout(token: string): Promise<void> {
    await apiFetch('/auth/logout', {
      method: 'POST',
      headers: {
        Authorization: `Bearer ${token}`,
      },
    });
  },

  /** Verifies 6-digit OTP code during login. */
  async verifyOtp(payload: { email: string; otp: string }): Promise<AuthResponse> {
    const response = await fetch(API_ENDPOINTS.VERIFY_OTP, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload),
    });

    if (!response.ok) {
      const error = await response.json().catch(() => ({ message: 'Verification failed' }));
      throw new Error(error.message || error.error || 'Verification failed');
    }

    return response.json();
  },

  /** Verifies 6-digit OTP code to complete account registration. */
  async verifySignupOtp(payload: { email: string; otp: string }): Promise<SignupResponse> {
    const response = await fetch(API_ENDPOINTS.SIGNUP_VERIFY_OTP, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload),
    });

    if (!response.ok) {
      const error = await response.json().catch(() => ({ message: 'Verification failed' }));
      throw new Error(error.message || error.error || 'Verification failed');
    }

    return response.json();
  },

  /** Requests a password reset code. */
  async forgotPassword(email: string): Promise<{ message: string }> {
    const response = await fetch(API_ENDPOINTS.FORGOT_PASSWORD, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ email }),
    });

    if (!response.ok) {
      const error = await response.json().catch(() => ({ message: 'Request failed' }));
      throw new Error(error.message || error.error || 'Request failed');
    }

    return response.json();
  },

  /** Resets password using OTP code. */
  async resetPassword(payload: { email: string; otp: string; newPassword: string }): Promise<{ message: string }> {
    const response = await fetch(API_ENDPOINTS.RESET_PASSWORD, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload),
    });

    if (!response.ok) {
      const error = await response.json().catch(() => ({ message: 'Password reset failed' }));
      throw new Error(error.message || error.error || 'Password reset failed');
    }

    return response.json();
  },

  /** Sends an announcement email to all registered users (Admin only). */
  async broadcastAnnouncement(payload: { subject: string; message: string; includeAdmins: boolean }): Promise<{ status: string; message: string; recipientCount: number }> {
    const response = await apiFetch(API_ENDPOINTS.NOTIFICATIONS_BROADCAST, {
      method: 'POST',
      headers: getAuthHeaders(getToken() ?? ''),
      body: JSON.stringify(payload),
    });

    if (!response.ok) {
      const error = await response.json().catch(() => ({ message: 'Broadcast failed' }));
      throw new Error(error.message || error.error || 'Broadcast failed');
    }

    return response.json();
  },
};
