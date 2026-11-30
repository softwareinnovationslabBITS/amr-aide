// Author: vishrut.bhushan
// Custom hook managing logout confirmation dialog state

import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useDispatch } from 'react-redux';
import { logout } from '../store/slices/authSlice';
import { ROUTES } from '../config/routes';

/** Manages logout confirmation dialog open/close state and dispatches logout. */
export const useLogoutConfirm = () => {
  const navigate = useNavigate();
  const dispatch = useDispatch();
  const [showConfirm, setShowConfirm] = useState(false);

  const handleLogoutClick = () => {
    setShowConfirm(true);
  };

  const handleConfirmLogout = () => {
    setShowConfirm(false);
    dispatch(logout());
    navigate(ROUTES.LOGIN, { replace: true });
  };

  const handleCancelLogout = () => {
    setShowConfirm(false);
  };

  return {
    showConfirm,
    handleLogoutClick,
    handleConfirmLogout,
    handleCancelLogout,
  };
};
