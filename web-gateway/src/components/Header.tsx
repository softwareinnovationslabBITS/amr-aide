// Author: vishrut.bhushan
// App header with navigation, user profile dropdown, logout confirmation, and session extension modal

import React from 'react';
import { useSelector } from 'react-redux';
import { useLocation, useNavigate } from 'react-router-dom';
import { RootState } from '../store';
import { ROUTES } from '../config/routes';
import HomeIcon from '@mui/icons-material/Home';
import LogoutIcon from '@mui/icons-material/Logout';
import ArrowBackIcon from '@mui/icons-material/ArrowBack';
import ExtendSessionModal from './ExtendSessionModal';
import UserProfile from './UserProfile';
import ConfirmDialog from './ConfirmDialog';
import { useLogoutConfirm } from '../hooks/useLogoutConfirm';
import './Header.css';

/** App header with nav links, user profile, and logout confirmation. */
const Header: React.FC = () => {
  const navigate = useNavigate();
  const location = useLocation();
  const { isAuthenticated } = useSelector((state: RootState) => state.auth);
  const { showConfirm, handleLogoutClick, handleConfirmLogout, handleCancelLogout } = useLogoutConfirm();
  const onHomePage = location.pathname === ROUTES.HOME;

  const handleHome = () => {
    navigate(ROUTES.HOME);
  };

  const handleBack = () => {
    navigate(-1);
  };

  if (!isAuthenticated) return null;

  return (
    <>
      <header className="app-header">
        <div className="header-left">
          <div className="header-logo">
            <img
              src={`${process.env.PUBLIC_URL}/logo.svg`}
              alt="AMR AIDE Logo"
              title="AMR AIDE"
            />
          </div>
          <h1 className="header-title">
            AMR AIDE
          </h1>
        </div>

        <div className="header-right">
          <UserProfile />
          {!onHomePage && (
            <>
              <button onClick={handleHome} className="icon-btn" title="Home">
                <HomeIcon />
              </button>

              <button onClick={handleBack} className="icon-btn" title="Back">
                <ArrowBackIcon />
              </button>
            </>
          )}

          <button onClick={handleLogoutClick} className="icon-btn" title="Logout">
            <LogoutIcon />
          </button>
        </div>
      </header>

      <ConfirmDialog
        open={showConfirm}
        title="Confirm Logout"
        message="Are you sure you want to logout?"
        onConfirm={handleConfirmLogout}
        onCancel={handleCancelLogout}
        confirmButtonText="Logout"
        cancelButtonText="Cancel"
        confirmButtonColor="error"
      />

      <ExtendSessionModal />
    </>
  );
};

export default Header;
