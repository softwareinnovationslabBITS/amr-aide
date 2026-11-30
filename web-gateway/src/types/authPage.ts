// Author: vishrut.bhushan
// Auth page specific type definitions

export interface LoginFormData {
  email: string;
  password: string;
}

export interface SignupFormData {
  email: string;
  firstName: string;
  lastName: string;
  password: string;
  confirmPassword: string;
}

export interface ValidationResult {
  valid: boolean;
  error?: string;
}
