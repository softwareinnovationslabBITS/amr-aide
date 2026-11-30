// Author: vishrut.bhushan
// Branded left panel used on login and signup pages

import React from 'react';

/** Branded left panel for login and signup pages. */
const AuthLeftPanel: React.FC = () => {
  return (
    <div className="login-panel-left">
      <div className="left-content">
        <div className="logo-container">
          <img
            src={`${process.env.PUBLIC_URL}/logo.svg`}
            alt="AMR AIDE Logo"
            className="main-logo"
          />
        </div>

        <div className="center-content">
          <h1 className="aide-title">AMR AIDE</h1>
          <p className="aide-description">
            AI enabled Ingestion &amp; Data Exploration for antimicrobial resistance.
          </p>
        </div>

        <div className="college-section">
          <img src="/BITS_Pilani-Logo.svg" alt="BITS Pilani Logo" className="auth-college-logo" />
          <div className="college-text">
            <p className="developed-by">Developed and Maintained by :</p>
            <p className="college-name">BITS-Pilani</p>
          </div>
        </div>
      </div>
    </div>
  );
};

export default AuthLeftPanel;
