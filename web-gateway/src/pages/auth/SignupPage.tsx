// Author: vishrut.bhushan
// User registration page with form validation

import React, { useState, useEffect } from 'react';
import { useNavigate } from 'react-router-dom';
import { useDispatch, useSelector } from 'react-redux';
import { RootState } from '../../store';
import { signupRequest, verifySignupOtpRequest, cancelSignupOtp, clearError, resetSignupStatus } from '../../store/slices/authSlice';
import { validateRequired, validateEmail, validatePassword } from '../../utils/validation';
import { ROUTES } from '../../config/routes';
import LoadingOverlay from '../../components/LoadingOverlay';
import AuthLeftPanel from '../../components/AuthLeftPanel';
import '../../styles/auth/index.css';
import useNotification from '../../hooks/useNotification';

/** Registration form with field validation and OTP account activation. */
const SignupPage: React.FC = () => {
  const navigate = useNavigate();
  const dispatch = useDispatch();
  const { isAuthenticated, isLoading, signupComplete, signupRequireOtp, signupOtpEmail } = useSelector((state: RootState) => state.auth);

  const [email, setEmail] = useState('');
  const [firstName, setFirstName] = useState('');
  const [lastName, setLastName] = useState('');
  const [password, setPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [showConfirmPassword, setShowConfirmPassword] = useState(false);
  const [otpCode, setOtpCode] = useState('');
  const notification = useNotification();

  useEffect(() => {
    if (isAuthenticated) {
      navigate(ROUTES.HOME, { replace: true });
    }
  }, [isAuthenticated, navigate]);

  useEffect(() => {
    if (signupComplete) {
      const timer = setTimeout(() => {
        dispatch(resetSignupStatus());
        navigate(ROUTES.LOGIN);
      }, 400);
      return () => clearTimeout(timer);
    }
  }, [signupComplete, navigate, dispatch]);

  useEffect(() => {
    return () => {
      dispatch(clearError());
    };
  }, [dispatch]);

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();

    const firstNameValidation = validateRequired(firstName, 'First Name');
    if (!firstNameValidation.valid) {
      notification.error(firstNameValidation.error!);
      return;
    }

    const emailValidation = validateRequired(email, 'Email');
    if (!emailValidation.valid) {
      notification.error(emailValidation.error!);
      return;
    }

    if (!validateEmail(email)) {
      notification.error('Invalid email format');
      return;
    }

    const passwordValidation = validatePassword(password);
    if (!passwordValidation.valid) {
      notification.error(passwordValidation.error!);
      return;
    }

    if (password !== confirmPassword) {
      notification.error('Passwords do not match');
      return;
    }

    dispatch(signupRequest({
      email,
      password,
      firstName,
      lastName: lastName || undefined,
    }));
  };

  const handleOtpSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    if (!otpCode || otpCode.trim().length !== 6) {
      notification.error('Please enter the 6-digit verification code');
      return;
    }
    dispatch(verifySignupOtpRequest({ email: signupOtpEmail || email, otp: otpCode.trim() }));
  };

  const handleCancelOtp = () => {
    dispatch(cancelSignupOtp());
    setOtpCode('');
  };

  return (
    <div className="login-container">
      <LoadingOverlay
        isVisible={isLoading || signupComplete}
        message={signupComplete ? 'Redirecting to login...' : signupRequireOtp ? 'Verifying code...' : 'Creating your account...'}
      />
      
      <AuthLeftPanel />

      <div className="login-panel-right">
        {signupRequireOtp ? (
          <div className="login-card">
            <h2 className="login-heading">Account Verification</h2>
            <p className="login-subtitle">
              Enter the 6-digit verification code sent to <b>{signupOtpEmail || email}</b> to activate your account.
            </p>

            <form onSubmit={handleOtpSubmit} className="login-form">
              <div className="form-group">
                <label htmlFor="signupOtpCode">6-Digit Verification Code</label>
                <input
                  id="signupOtpCode"
                  type="text"
                  inputMode="numeric"
                  pattern="[0-9]*"
                  maxLength={6}
                  value={otpCode}
                  onChange={(e) => setOtpCode(e.target.value.replace(/\D/g, ''))}
                  disabled={isLoading}
                  autoComplete="one-time-code"
                  autoFocus
                  placeholder="• • • • • •"
                  className="otp-input-field"
                />
              </div>

              <button type="submit" className="submit-btn" disabled={isLoading || otpCode.length !== 6}>
                {isLoading ? 'Verifying...' : 'Verify & Activate Account'}
              </button>

              <button
                type="button"
                className="cancel-link-btn"
                onClick={handleCancelOtp}
                disabled={isLoading}
              >
                Go Back to Registration
              </button>
            </form>
          </div>
        ) : (
          <div className="login-card">
            <h2 className="login-heading">Create Account</h2>
            <p className="login-subtitle">Sign up to start using AMR AIDE</p>

          <form onSubmit={handleSubmit} className="login-form">
            <div className="form-group">
              <label htmlFor="firstName">First Name</label>
              <input
                id="firstName"
                type="text"
                value={firstName}
                onChange={(e) => setFirstName(e.target.value)}
                disabled={isLoading}
                placeholder="Enter your first name"
              />
            </div>
            
            <div className="form-group">
              <label htmlFor="lastName">Last Name (Optional)</label>
              <input
                id="lastName"
                type="text"
                value={lastName}
                onChange={(e) => setLastName(e.target.value)}
                disabled={isLoading}
                placeholder="Enter your last name"
              />
            </div>

            <div className="form-group">
              <label htmlFor="email">Email Address</label>
              <input
                id="email"
                type="email"
                value={email}
                onChange={(e) => setEmail(e.target.value)}
                disabled={isLoading}
                autoComplete="email"
                placeholder="Enter your email"
              />
            </div>

            <div className="form-group">
              <label htmlFor="password">
                Password
                <span className="password-info-icon">
                  i
                  <div className="password-tooltip">
                    <div className="password-tooltip-content">
                      <div>Password must contain:</div>
                      <div>• At least 8 characters</div>
                      <div>• One uppercase letter (A-Z)</div>
                      <div>• One lowercase letter (a-z)</div>
                      <div>• One number (0-9)</div>
                      <div>• One special character (&*@-_ etc.)</div>
                    </div>
                  </div>
                </span>
              </label>
              <div className="password-input-wrapper">
                <input
                  id="password"
                  type={showPassword ? 'text' : 'password'}
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  disabled={isLoading}
                  autoComplete="new-password"
                  placeholder="Minimum 8 characters"
                />
                <button
                  type="button"
                  className="password-toggle-btn"
                  onClick={() => setShowPassword(!showPassword)}
                  aria-label={showPassword ? 'Hide password' : 'Show password'}
                  disabled={isLoading}
                >
                  {showPassword ? (
                    <svg viewBox="0 0 24 24" xmlns="http://www.w3.org/2000/svg">
                      <path d="M12 4.5C7 4.5 2.73 7.61 1 12c1.73 4.39 6 7.5 11 7.5s9.27-3.11 11-7.5c-1.73-4.39-6-7.5-11-7.5zM12 17c-2.76 0-5-2.24-5-5s2.24-5 5-5 5 2.24 5 5-2.24 5-5 5zm0-8c-1.66 0-3 1.34-3 3s1.34 3 3 3 3-1.34 3-3-1.34-3-3-3z"/>
                    </svg>
                  ) : (
                    <svg viewBox="0 0 24 24" xmlns="http://www.w3.org/2000/svg">
                      <path d="M12 7c2.76 0 5 2.24 5 5 0 .65-.13 1.26-.36 1.83l2.92 2.92c1.51-1.26 2.7-2.89 3.43-4.75-1.73-4.39-6-7.5-11-7.5-1.4 0-2.74.25-3.98.7l2.16 2.16C10.74 7.13 11.35 7 12 7zM2 4.27l2.28 2.28.46.46C3.08 8.3 1.78 10.02 1 12c1.73 4.39 6 7.5 11 7.5 1.55 0 3.03-.3 4.38-.84l.42.42L19.73 22 21 20.73 3.27 3 2 4.27zM7.53 9.8l1.55 1.55c-.05.21-.08.43-.08.65 0 1.66 1.34 3 3 3 .22 0 .44-.03.65-.08l1.55 1.55c-.67.33-1.41.53-2.2.53-2.76 0-5-2.24-5-5 0-.79.2-1.53.53-2.2zm4.31-.78l3.15 3.15.02-.16c0-1.66-1.34-3-3-3l-.17.01z"/>
                    </svg>
                  )}
                </button>
              </div>
            </div>

            <div className="form-group">
              <label htmlFor="confirmPassword">Confirm Password</label>
              <div className="password-input-wrapper">
                <input
                  id="confirmPassword"
                  type={showConfirmPassword ? 'text' : 'password'}
                  value={confirmPassword}
                  onChange={(e) => setConfirmPassword(e.target.value)}
                  disabled={isLoading}
                  autoComplete="new-password"
                  placeholder="Re-enter your password"
                />
                <button
                  type="button"
                  className="password-toggle-btn"
                  onClick={() => setShowConfirmPassword(!showConfirmPassword)}
                  aria-label={showConfirmPassword ? 'Hide password' : 'Show password'}
                  disabled={isLoading}
                >
                  {showConfirmPassword ? (
                    <svg viewBox="0 0 24 24" xmlns="http://www.w3.org/2000/svg">
                      <path d="M12 4.5C7 4.5 2.73 7.61 1 12c1.73 4.39 6 7.5 11 7.5s9.27-3.11 11-7.5c-1.73-4.39-6-7.5-11-7.5zM12 17c-2.76 0-5-2.24-5-5s2.24-5 5-5 5 2.24 5 5-2.24 5-5 5zm0-8c-1.66 0-3 1.34-3 3s1.34 3 3 3 3-1.34 3-3-1.34-3-3-3z"/>
                    </svg>
                  ) : (
                    <svg viewBox="0 0 24 24" xmlns="http://www.w3.org/2000/svg">
                      <path d="M12 7c2.76 0 5 2.24 5 5 0 .65-.13 1.26-.36 1.83l2.92 2.92c1.51-1.26 2.7-2.89 3.43-4.75-1.73-4.39-6-7.5-11-7.5-1.4 0-2.74.25-3.98.7l2.16 2.16C10.74 7.13 11.35 7 12 7zM2 4.27l2.28 2.28.46.46C3.08 8.3 1.78 10.02 1 12c1.73 4.39 6 7.5 11 7.5 1.55 0 3.03-.3 4.38-.84l.42.42L19.73 22 21 20.73 3.27 3 2 4.27zM7.53 9.8l1.55 1.55c-.05.21-.08.43-.08.65 0 1.66 1.34 3 3 3 .22 0 .44-.03.65-.08l1.55 1.55c-.67.33-1.41.53-2.2.53-2.76 0-5-2.24-5-5 0-.79.2-1.53.53-2.2zm4.31-.78l3.15 3.15.02-.16c0-1.66-1.34-3-3-3l-.17.01z"/>
                    </svg>
                  )}
                </button>
              </div>
            </div>

            <button type="submit" className="submit-btn" disabled={isLoading}>
              {isLoading ? 'Creating Account...' : 'Sign Up'}
            </button>
          </form>

            <div className="login-footer">
              <p>
                Already have an account?{' '}
                <span className="auth-link" onClick={() => navigate(ROUTES.LOGIN)}>
                  Login
                </span>
              </p>
            </div>
          </div>
        )}
      </div>

      <div className="auth-mobile-footer" aria-hidden="true">
        <img src="/BITS_Pilani-Logo.svg" alt="BITS Pilani Logo" className="auth-college-logo" />
        <div className="college-text">
          <p className="developed-by">Developed and Maintained by :</p>
          <p className="college-name">BITS-Pilani</p>
        </div>
      </div>
    </div>
  );
};

export default SignupPage;
