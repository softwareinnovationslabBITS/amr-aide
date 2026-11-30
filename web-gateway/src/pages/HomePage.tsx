// Author: vishrut.bhushan
// Dashboard landing page with feature navigation cards

import React from 'react';
import { useNavigate } from 'react-router-dom';
import { useSelector } from 'react-redux';
import { RootState } from '../store';
import { ROUTES } from '../config/routes';
import BiotechIcon from '@mui/icons-material/Biotech';
import MedicalInformationIcon from '@mui/icons-material/MedicalInformation';
import HubIcon from '@mui/icons-material/Hub';
import AdminPanelSettingsIcon from '@mui/icons-material/AdminPanelSettings';
import AnalyticsIcon from '@mui/icons-material/Analytics';
import ChatBubbleOutlineIcon from '@mui/icons-material/ChatBubbleOutline';
import './HomePage.css';

/** Dashboard landing page with feature navigation cards. */
const HomePage: React.FC = () => {
  const navigate = useNavigate();
  const { user } = useSelector((state: RootState) => state.auth);

  return (
    <div className="home-container">
      <div className="home-content">
        <h1 className="home-title">Dashboard</h1>
        <p className="home-subtitle">Select a module to view detailed analysis and data</p>

        <div className="features-grid">
          <div className="feature-card" onClick={() => navigate(ROUTES.SURVEILLANCE)}>
            <div className="feature-icon"><BiotechIcon /></div>
            <div className="feature-content">
              <h2>Surveillance</h2>
              <p>Population-level in-vitro AST surveillance data analysis and visualization</p>
            </div>
          </div>

          <div className="feature-card" onClick={() => navigate(ROUTES.CLINICAL)}>
            <div className="feature-icon"><MedicalInformationIcon /></div>
            <div className="feature-content">
              <h2>Clinical</h2>
              <p>Hospital electronic health records, patient encounters, and antibiograms</p>
            </div>
          </div>

          <div className="feature-card" onClick={() => navigate(ROUTES.GENOMIC)}>
            <div className="feature-icon"><HubIcon /></div>
            <div className="feature-content">
              <h2>Genomic</h2>
              <p>Whole genome sequencing, molecular resistome profiles, and resistance genes</p>
            </div>
          </div>

          <div className="feature-card" onClick={() => navigate(ROUTES.AI_PREDICTION)}>
            <div className="feature-icon"><AnalyticsIcon /></div>
            <div className="feature-content">
              <h2>AI Prediction</h2>
              <p>Run predictions using AI models</p>
            </div>
          </div>

          <div className="feature-card" onClick={() => navigate(ROUTES.TALK_TO_DATA)}>
            <div className="feature-icon"><ChatBubbleOutlineIcon /></div>
            <div className="feature-content">
              <h2>Talk to Data</h2>
              <p>Ask questions over Surveillance and Clinical datasets using natural language</p>
            </div>
          </div>

          {user?.role === 'ADMIN' && (
            <div className="feature-card" onClick={() => navigate(ROUTES.ADMIN)}>
              <div className="feature-icon"><AdminPanelSettingsIcon /></div>
              <div className="feature-content">
                <h2>Admin Panel</h2>
                <p>System administration and user management</p>
              </div>
            </div>
          )}
        </div>
      </div>
    </div>
  );
};

export default HomePage;
