// Author: vishrut.bhushan
// Root application component with route definitions and session bootstrap

import React, { useEffect } from 'react';
import { BrowserRouter as Router, Routes, Route, Navigate } from 'react-router-dom';
import { useDispatch } from 'react-redux';
import { restoreSession, startValidationPolling, bootstrapApp } from './store/slices/authSlice';
import { loadAuth } from './utils/storage';
import { ROUTES } from './config/routes';

import Header from './components/Header';
import Notification from './components/Notification';
import ProtectedRoute from './components/ProtectedRoute';

import LoginPage from './pages/auth/LoginPage';
import SignupPage from './pages/auth/SignupPage';
import HomePage from './pages/HomePage';
import SurveillanceAMRPage from './pages/surveillance/SurveillanceAMRPage';
import ClinicalAMRPage from './pages/clinical/ClinicalAMRPage';
import RawDataPage from './pages/data/RawDataPage';
import GenomicAMRPage from './pages/genomic/GenomicAMRPage';

// Admin Pages
import AdminPage from './pages/admin/AdminPage';
import UserManagementPage from './pages/admin/users/UserManagementPage';
import DataManagementPage from './pages/admin/data/DataManagementPage';
import CacheManagementPage from './pages/admin/cache/CacheManagementPage';
import ModelManagementPage from './pages/admin/models/ModelManagementPage';
import AIPredictionPage from './pages/prediction/AIPredictionPage';
import TalkToDataPage from './pages/query/TalkToDataPage';
import VectorIngestionPage from './pages/admin/VectorIngestionPage';
import TaxonomyMappingPage from './pages/admin/mappings/TaxonomyMappingPage';
import TemplateManagementPage from './pages/admin/templates/TemplateManagementPage';
import AdminBroadcastPage from './pages/admin/broadcast/AdminBroadcastPage';

/** Root component that bootstraps auth session and defines all application routes. */
const App: React.FC = () => {
  const dispatch = useDispatch();

  useEffect(() => {
    const savedAuth = loadAuth();
    if (savedAuth) {
      dispatch(restoreSession({
        token: savedAuth.token,
        user: savedAuth.user,
        expiry: savedAuth.expiry,
      }));
      
      dispatch(startValidationPolling());
    }

    dispatch(bootstrapApp());
  }, [dispatch]);

  return (
    <Router>
      <Notification />
      <Header />
      <Routes>
        <Route path={ROUTES.LOGIN} element={<LoginPage />} />
        <Route path={ROUTES.SIGNUP} element={<SignupPage />} />

        <Route
          path={ROUTES.HOME}
          element={
            <ProtectedRoute>
              <HomePage />
            </ProtectedRoute>
          }
        />
        <Route
          path={ROUTES.SURVEILLANCE}
          element={
            <ProtectedRoute>
              <SurveillanceAMRPage />
            </ProtectedRoute>
          }
        />
        <Route
          path={ROUTES.CLINICAL}
          element={
            <ProtectedRoute>
              <ClinicalAMRPage />
            </ProtectedRoute>
          }
        />
        <Route path={ROUTES.RAW_DATA} element={<ProtectedRoute><RawDataPage /></ProtectedRoute>} />
        <Route
          path={ROUTES.GENOMIC}
          element={
            <ProtectedRoute>
              <GenomicAMRPage />
            </ProtectedRoute>
          }
        />
        <Route
          path={ROUTES.AI_PREDICTION}
          element={
            <ProtectedRoute>
              <AIPredictionPage />
            </ProtectedRoute>
          }
        />
        <Route
          path={ROUTES.TALK_TO_DATA}
          element={
            <ProtectedRoute>
              <TalkToDataPage />
            </ProtectedRoute>
          }
        />

        {/* Admin Routes */}
        <Route
          path={ROUTES.ADMIN}
          element={
            <ProtectedRoute requiredRole="ADMIN">
              <AdminPage />
            </ProtectedRoute>
          }
        />
        <Route
          path={ROUTES.ADMIN_USERS}
          element={
            <ProtectedRoute requiredRole="ADMIN">
              <UserManagementPage />
            </ProtectedRoute>
          }
        />

        {/* Data Management Routes */}
        <Route
          path={ROUTES.ADMIN_DATA}
          element={
            <ProtectedRoute requiredRole="ADMIN">
              <DataManagementPage />
            </ProtectedRoute>
          }
        />

        {/* Cache Management Routes */}
        <Route
          path={ROUTES.ADMIN_CACHE}
          element={
            <ProtectedRoute requiredRole="ADMIN">
              <CacheManagementPage />
            </ProtectedRoute>
          }
        />

        {/* Model Management Routes */}
        <Route
          path={ROUTES.ADMIN_MODELS}
          element={
            <ProtectedRoute requiredRole="ADMIN">
              <ModelManagementPage />
            </ProtectedRoute>
          }
        />

        {/* Vector DB Ingestion Routes */}
        <Route
          path={ROUTES.ADMIN_VECTOR}
          element={
            <ProtectedRoute requiredRole="ADMIN">
              <VectorIngestionPage />
            </ProtectedRoute>
          }
        />

        {/* Taxonomy & Ingestion Mapping Routes */}
        <Route
          path={ROUTES.ADMIN_MAPPINGS}
          element={
            <ProtectedRoute requiredRole="ADMIN">
              <TaxonomyMappingPage />
            </ProtectedRoute>
          }
        />

        {/* Ingestion Templates Management */}
        <Route
          path={ROUTES.ADMIN_TEMPLATES}
          element={
            <ProtectedRoute requiredRole="ADMIN">
              <TemplateManagementPage />
            </ProtectedRoute>
          }
        />

        {/* Admin Broadcast Announcements */}
        <Route
          path={ROUTES.ADMIN_BROADCAST}
          element={
            <ProtectedRoute requiredRole="ADMIN">
              <AdminBroadcastPage />
            </ProtectedRoute>
          }
        />


        <Route path="*" element={<Navigate to={ROUTES.HOME} replace />} />
      </Routes>
    </Router>
  );
};

export default App;
