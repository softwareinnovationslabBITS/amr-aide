// Author: vishrut.bhushan
// TypeScript interfaces for authentication state and payloads

export type UserRole = 'ADMIN' | 'VIEWER';

export interface User {
  id: number;
  email: string;
  role: UserRole;
  firstName?: string;
  lastName?: string;
}

export interface AuthResponse {
  accessToken: string;
  expiresIn: number;
  userId: number;
  email: string;
  role: UserRole;
  firstName?: string;
  lastName?: string;
  requireOtp?: boolean;
  message?: string;
}

export interface VerifyOtpRequest {
  email: string;
  otp: string;
}

export interface ForgotPasswordRequest {
  email: string;
}

export interface ResetPasswordRequest {
  email: string;
  otp: string;
  newPassword: string;
}

export interface LoginRequest {
  email: string;
  password: string;
}

export interface SignupRequest {
  email: string;
  password: string;
  firstName: string;
  lastName?: string;
}

export interface SignupResponse {
  message: string;
  userId?: number;
  email?: string;
  role?: UserRole;
  requireOtp?: boolean;
}

export interface AuthState {
  token: string | null;
  user: User | null;
  isAuthenticated: boolean;
  isLoading: boolean;
  error: string | null;
  sessionExpiry: number | null;
  remainingTime: number | null;
  validationPollingConnected: boolean;
  showExtendModal: boolean;
  /** Timestamp (ms) before which the extend-session modal must NOT re-appear */
  suppressModalUntil: number | null;
  signupComplete: boolean;
  isBootstrapped: boolean;
  signupRequireOtp?: boolean;
  signupOtpEmail?: string | null;
}

