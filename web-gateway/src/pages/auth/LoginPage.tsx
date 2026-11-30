// Author: vishrut.bhushan
// Login page with email and password validation

import React, { useState, useEffect } from 'react';
import { useNavigate } from 'react-router-dom';
import { useDispatch, useSelector } from 'react-redux';
import { RootState } from '../../store';
import { loginRequest, clearError } from '../../store/slices/authSlice';
import { validateRequired, validateEmail } from '../../utils/validation';
import { ROUTES } from '../../config/routes';
import { authService } from '../../services/authService';
import LoadingOverlay from '../../components/LoadingOverlay';
import AuthLeftPanel from '../../components/AuthLeftPanel';
import '../../styles/auth/index.css';
import useNotification from '../../hooks/useNotification';

/** Login form with email/password validation and direct credential authentication. */
const LoginPage: React.FC = () => {
  const navigate = useNavigate();
  const dispatch = useDispatch();
  const { isAuthenticated, isLoading } = useSelector((state: RootState) => state.auth);

  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [showPassword, setShowPassword] = useState(false);

  // Forgot Password modal state
  const [showForgotModal, setShowForgotModal] = useState(false);
  const [forgotStep, setForgotStep] = useState<1 | 2>(1);
  const [forgotEmail, setForgotEmail] = useState('');
  const [resetOtp, setResetOtp] = useState('');
  const [resetNewPassword, setResetNewPassword] = useState('');
  const [resetConfirmPassword, setResetConfirmPassword] = useState('');
  const [forgotLoading, setForgotLoading] = useState(false);

  const notification = useNotification();

  useEffect(() => {
    if (isAuthenticated) {
      navigate(ROUTES.HOME, { replace: true });
    }
  }, [isAuthenticated, navigate]);

  useEffect(() => {
    return () => {
      dispatch(clearError());
    };
  }, [dispatch]);

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();

    const emailValidation = validateRequired(email, 'Email');
    if (!emailValidation.valid) {
      notification.error(emailValidation.error!);
      return;
    }

    if (!validateEmail(email)) {
      notification.error('Invalid email format');
      return;
    }

    const passwordValidation = validateRequired(password, 'Password');
    if (!passwordValidation.valid) {
      notification.error(passwordValidation.error!);
      return;
    }

    dispatch(loginRequest({ email, password }));
  };

  const handleSendResetCode = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!validateEmail(forgotEmail)) {
      notification.error('Please enter a valid email address');
      return;
    }
    setForgotLoading(true);
    try {
      const res = await authService.forgotPassword(forgotEmail.trim());
      notification.success(res.message || 'Reset code dispatched to your email');
      setForgotStep(2);
    } catch (err: any) {
      notification.error(err.message || 'Failed to send reset code');
    } finally {
      setForgotLoading(false);
    }
  };

  const handleResetPassword = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!resetOtp || resetOtp.trim().length !== 6) {
      notification.error('Please enter the 6-digit verification code');
      return;
    }
    if (resetNewPassword.length < 6) {
      notification.error('Password must be at least 6 characters');
      return;
    }
    if (resetNewPassword !== resetConfirmPassword) {
      notification.error('Passwords do not match');
      return;
    }
    setForgotLoading(true);
    try {
      const res = await authService.resetPassword({
        email: forgotEmail.trim(),
        otp: resetOtp.trim(),
        newPassword: resetNewPassword,
      });
      notification.success(res.message || 'Password reset successfully');
      setShowForgotModal(false);
      setForgotStep(1);
      setForgotEmail('');
      setResetOtp('');
      setResetNewPassword('');
      setResetConfirmPassword('');
    } catch (err: any) {
      notification.error(err.message || 'Password reset failed');
    } finally {
      setForgotLoading(false);
    }
  };

  return (
    <div className="login-container">
      <LoadingOverlay isVisible={isLoading || forgotLoading} message="Please wait..." />
      
      <AuthLeftPanel />

      <div className="login-panel-right">
        <div className="login-card">
          <h2 className="login-heading">Welcome Back</h2>
          <p className="login-subtitle">Sign in to your account to continue</p>

          <form onSubmit={handleSubmit} className="login-form">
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
              <label htmlFor="password">Password</label>
              <div className="password-input-wrapper">
                <input
                  id="password"
                  type={showPassword ? 'text' : 'password'}
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  disabled={isLoading}
                  autoComplete="current-password"
                  placeholder="Enter your password"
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
              <div style={{ textAlign: 'right', marginTop: '6px' }}>
                <span
                  className="auth-link"
                  style={{ fontSize: '0.82rem', color: '#64748b', cursor: 'pointer' }}
                  onClick={() => {
                    setForgotEmail(email);
                    setForgotStep(1);
                    setShowForgotModal(true);
                  }}
                >
                  Forgot password?
                </span>
              </div>
            </div>

            <button type="submit" className="login-btn" disabled={isLoading}>
              {isLoading ? 'Signing in...' : 'Sign In'}
            </button>
          </form>

          <div className="login-footer">
            <p>
              Don't have an account?{' '}
              <span className="auth-link" onClick={() => navigate(ROUTES.SIGNUP)}>
                Create one
              </span>
            </p>
          </div>
        </div>
      </div>

      {/* Forgot Password Modal */}
      {showForgotModal && (
        <div
          style={{
            position: 'fixed',
            top: 0,
            left: 0,
            right: 0,
            bottom: 0,
            backgroundColor: 'rgba(15, 23, 42, 0.65)',
            backdropFilter: 'blur(4px)',
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'center',
            zIndex: 9999,
            padding: '16px',
          }}
        >
          <div
            style={{
              backgroundColor: '#ffffff',
              borderRadius: '12px',
              maxWidth: '440px',
              width: '100%',
              padding: '28px',
              boxShadow: '0 20px 25px -5px rgba(0, 0, 0, 0.1), 0 10px 10px -5px rgba(0, 0, 0, 0.04)',
            }}
          >
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '16px' }}>
              <h3 style={{ margin: 0, color: '#1e293b', fontSize: '1.25rem', fontWeight: 700 }}>
                {forgotStep === 1 ? 'Reset Your Password' : 'Enter Verification Code'}
              </h3>
              <button
                type="button"
                onClick={() => setShowForgotModal(false)}
                style={{ background: 'none', border: 'none', fontSize: '1.5rem', cursor: 'pointer', color: '#94a3b8' }}
              >
                &times;
              </button>
            </div>

            {forgotStep === 1 ? (
              <form onSubmit={handleSendResetCode} className="login-form">
                <p style={{ color: '#64748b', fontSize: '0.9rem', marginBottom: '16px' }}>
                  Enter your registered email address and we'll send you a single-use verification code to reset your password.
                </p>
                <div className="form-group">
                  <label htmlFor="forgotEmail">Email Address</label>
                  <input
                    id="forgotEmail"
                    type="email"
                    value={forgotEmail}
                    onChange={(e) => setForgotEmail(e.target.value)}
                    disabled={forgotLoading}
                    placeholder="Enter your email"
                    required
                  />
                </div>
                <button type="submit" className="login-btn" disabled={forgotLoading} style={{ marginTop: '8px' }}>
                  {forgotLoading ? 'Sending Code...' : 'Send Verification Code'}
                </button>
              </form>
            ) : (
              <form onSubmit={handleResetPassword} className="login-form">
                <p style={{ color: '#64748b', fontSize: '0.9rem', marginBottom: '16px' }}>
                  Enter the code sent to <b>{forgotEmail}</b> and create a new password.
                </p>
                <div className="form-group">
                  <label htmlFor="resetOtp">6-Digit Code</label>
                  <input
                    id="resetOtp"
                    type="text"
                    inputMode="numeric"
                    pattern="[0-9]*"
                    maxLength={6}
                    value={resetOtp}
                    onChange={(e) => setResetOtp(e.target.value.replace(/\D/g, ''))}
                    disabled={forgotLoading}
                    autoFocus
                    placeholder="• • • • • •"
                    className="otp-input-field"
                    required
                  />
                </div>
                <div className="form-group">
                  <label htmlFor="resetNewPassword">New Password</label>
                  <input
                    id="resetNewPassword"
                    type="password"
                    value={resetNewPassword}
                    onChange={(e) => setResetNewPassword(e.target.value)}
                    disabled={forgotLoading}
                    placeholder="At least 6 characters"
                    required
                  />
                </div>
                <div className="form-group">
                  <label htmlFor="resetConfirmPassword">Confirm New Password</label>
                  <input
                    id="resetConfirmPassword"
                    type="password"
                    value={resetConfirmPassword}
                    onChange={(e) => setResetConfirmPassword(e.target.value)}
                    disabled={forgotLoading}
                    placeholder="Re-enter new password"
                    required
                  />
                </div>
                <button type="submit" className="login-btn" disabled={forgotLoading} style={{ marginTop: '8px' }}>
                  {forgotLoading ? 'Updating Password...' : 'Reset Password'}
                </button>
              </form>
            )}
          </div>
        </div>
      )}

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

export default LoginPage;
