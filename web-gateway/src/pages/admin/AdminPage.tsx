// Author: vishrut.bhushan
// Admin dashboard hub with feature management cards

import React from 'react';
import { useNavigate } from 'react-router-dom';
import { ROUTES } from '../../config/routes';
import PeopleIcon from '@mui/icons-material/People';
import StorageIcon from '@mui/icons-material/Storage';
import CachedIcon from '@mui/icons-material/Cached';
import PsychologyIcon from '@mui/icons-material/Psychology';
import SavedSearchIcon from '@mui/icons-material/SavedSearch';
import SchemaIcon from '@mui/icons-material/Schema';
import ViewListIcon from '@mui/icons-material/ViewList';
import CampaignIcon from '@mui/icons-material/Campaign';
import '../../styles/admin/AdminPage.css';
import '../HomePage.css';

/** Admin dashboard hub with feature management cards. */
const AdminPage: React.FC = () => {
  const navigate = useNavigate();

  return (
    <div className="admin-container">
      <div className="admin-content">
        <h1 className="admin-title">Admin Panel</h1>
        <p className="admin-subtitle">
          Manage users, data, cache, AI models, and knowledge retrieval database
        </p>

        <div className="features-grid">
          <div className="feature-card" onClick={() => navigate(ROUTES.ADMIN_USERS)}>
            <div className="feature-icon">
              <PeopleIcon />
            </div>
            <div className="feature-content">
              <h2>User Management</h2>
              <p>Manage system users and roles</p>
            </div>
          </div>

          <div className="feature-card" onClick={() => navigate(ROUTES.ADMIN_DATA)}>
            <div className="feature-icon">
              <StorageIcon />
            </div>
            <div className="feature-content">
              <h2>Data Management</h2>
              <p>Manage Surveillance, Clinical, and Genomic data sources</p>
            </div>
          </div>

          <div className="feature-card" onClick={() => navigate(ROUTES.ADMIN_CACHE)}>
            <div className="feature-icon">
              <CachedIcon />
            </div>
            <div className="feature-content">
              <h2>Cache Management</h2>
              <p>Monitor and manage system cache performance</p>
            </div>
          </div>

          <div className="feature-card" onClick={() => navigate(ROUTES.ADMIN_MODELS)}>
            <div className="feature-icon">
              <PsychologyIcon />
            </div>
            <div className="feature-content">
              <h2>AI Model Management</h2>
              <p>Manage and deploy AI models for analysis</p>
            </div>
          </div>

          <div className="feature-card" onClick={() => navigate(ROUTES.ADMIN_VECTOR)}>
            <div className="feature-icon">
              <SavedSearchIcon />
            </div>
            <div className="feature-content">
              <h2>Knowledge Retrieval Database</h2>
              <p>Manage clinical terminology, concept embeddings, and vector store.</p>
            </div>
          </div>

          <div className="feature-card" onClick={() => navigate(ROUTES.ADMIN_MAPPINGS)}>
            <div className="feature-icon">
              <SchemaIcon />
            </div>
            <div className="feature-content">
              <h2>Taxonomies & Reference Maps</h2>
              <p>Manage antibiotic AWaRe classes and pathogen aliases</p>
            </div>
          </div>

          <div className="feature-card" onClick={() => navigate(ROUTES.ADMIN_TEMPLATES)}>
            <div className="feature-icon">
              <ViewListIcon />
            </div>
            <div className="feature-content">
              <h2>Ingestion Templates</h2>
              <p>Manage reusable ingestion mappings and transformers</p>
            </div>
          </div>

          <div className="feature-card" onClick={() => navigate(ROUTES.ADMIN_BROADCAST)}>
            <div className="feature-icon">
              <CampaignIcon />
            </div>
            <div className="feature-content">
              <h2>Email Broadcast</h2>
              <p>Send announcement emails to registered users</p>
            </div>
          </div>
        </div>

      </div>
    </div>
  );
};

export default AdminPage;
