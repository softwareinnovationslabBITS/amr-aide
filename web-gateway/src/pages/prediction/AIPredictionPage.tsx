import { ScientificName, isOrganismField } from '../../components/common/ScientificName';
// Author: vishrut.bhushan
// AI prediction page with dynamic schema forms and multi-model results

import React, { useEffect, useState, useCallback } from 'react';
import { useDispatch, useSelector } from 'react-redux';
import {
  Box,
  Button,
  FormControl,
  InputLabel,
  Select,
  MenuItem,
  Typography,
  CircularProgress,
  Tabs,
  Tab,
} from '@mui/material';
import AnalyticsIcon from '@mui/icons-material/Analytics';
import BiotechIcon from '@mui/icons-material/Biotech';
import MedicalInformationIcon from '@mui/icons-material/MedicalInformation';
import HubIcon from '@mui/icons-material/Hub';
import type { RootState, AppDispatch } from '../../store';
import type { PredictionType, ModelPrediction, ModelPredictionError } from '../../types/prediction';
import {
  fetchSchemaRequest,
  predictRequest,
  clearPredictionResult,
} from '../../store/slices/predictionSlice';
import './AIPredictionPage.css';

const TABS: { type: PredictionType; label: string; icon: React.ReactElement; enabled: boolean }[] = [
  { type: 'CLINICAL', label: 'Clinical', icon: <MedicalInformationIcon />, enabled: true },
  { type: 'SURVEILLANCE', label: 'Surveillance', icon: <BiotechIcon />, enabled: true },
  { type: 'GENOMIC', label: 'Genomic', icon: <HubIcon />, enabled: false },
];

/* ────────── Result Card ────────── */

const PredictionResultCard: React.FC<{ prediction: ModelPrediction }> = ({ prediction }) => {
  const probabilityEntries: Array<[string, number]> = prediction.probabilities
    ? Object.entries(prediction.probabilities).map(([label, value]) => [label, Number(value)])
    : [];
  const maxProba = probabilityEntries.length > 0
    ? Math.max(...probabilityEntries.map(([, probability]) => probability))
    : null;

  return (
    <div className="pred-result-card">
      <div className="pred-result-header">
        <AnalyticsIcon sx={{ fontSize: 20, color: '#505081' }} />
        <span className="pred-result-model-name">{prediction.modelName}</span>
      </div>
      <div className="pred-result-body">
        <div className="pred-result-class">
          <span className="pred-result-label">Prediction</span>
          <span className={`pred-result-value pred-class-${prediction.predictedClass.toLowerCase().replace(/[^a-z]/g, '')}`}>
            {prediction.predictedClass}
          </span>
        </div>
        {probabilityEntries.length > 0 && (
          <div className="pred-result-probabilities">
            <span className="pred-result-label">Confidence</span>
            <div className="pred-prob-bars">
              {probabilityEntries
                .slice()
                .sort((a, b) => b[1] - a[1])
                .map(([cls, prob]) => (
                  <div key={cls} className="pred-prob-row">
                    <span className="pred-prob-class">{cls}</span>
                    <div className="pred-prob-bar-track">
                      <div
                        className={`pred-prob-bar-fill ${prob === maxProba ? 'pred-prob-bar-max' : ''}`}
                        style={{ width: `${Math.round(prob * 100)}%` }}
                      />
                    </div>
                    <span className="pred-prob-pct">{(prob * 100).toFixed(1)}%</span>
                  </div>
                ))}
            </div>
          </div>
        )}
      </div>
    </div>
  );
};

/* ────────── Error Card ────────── */

const PredictionErrorCard: React.FC<{ err: ModelPredictionError }> = ({ err }) => (
  <div className="pred-result-card pred-error-card">
    <div className="pred-result-header">
      <AnalyticsIcon sx={{ fontSize: 20, color: '#d32f2f' }} />
      <span className="pred-result-model-name">{err.modelName}</span>
    </div>
    <div className="pred-result-body">
      <Typography className="pred-error-text">{err.error}</Typography>
    </div>
  </div>
);

/** AI prediction page with dynamic schema forms and multi-model results. */
const AIPredictionPage: React.FC = () => {
  const dispatch = useDispatch<AppDispatch>();
  const { schema, isLoadingSchema, result, isPredicting } = useSelector(
    (state: RootState) => state.prediction,
  );

  const [activeTab, setActiveTab] = useState(0);
  const [formValues, setFormValues] = useState<Record<string, string>>({});

  const currentType = TABS[activeTab].type;
  const isEnabled = TABS[activeTab].enabled;

  // Load schema when tab changes
  useEffect(() => {
    if (isEnabled) {
      dispatch(fetchSchemaRequest(currentType));
      setFormValues({});
      dispatch(clearPredictionResult());
    }
  }, [dispatch, currentType, isEnabled]);

  const handleFieldChange = useCallback((field: string, value: string) => {
    setFormValues((prev) => ({ ...prev, [field]: value }));
  }, []);

  const handlePredict = useCallback(() => {
    if (!schema) return;
    dispatch(predictRequest({ predictionType: currentType, input: formValues }));
  }, [dispatch, currentType, formValues, schema]);

  const handleClear = useCallback(() => {
    setFormValues({});
    dispatch(clearPredictionResult());
  }, [dispatch]);

  // Check if all fields are filled
  const allFieldsFilled = schema
    ? Object.keys(schema.inputFields).every((f) => !!formValues[f])
    : false;

  return (
    <div className="ai-pred-container">
      <div className="ai-pred-content">
        <div className="ai-pred-title-row">
          <AnalyticsIcon sx={{ fontSize: 32, color: '#505081' }} />
          <h1 className="ai-pred-title">AI Prediction</h1>
        </div>
        <p className="ai-pred-subtitle">
          Run antimicrobial resistance predictions using active ML models
        </p>

        {/* Tab Switcher */}
        <Box className="ai-pred-tabs-wrapper">
          <Tabs
            value={activeTab}
            onChange={(_, v) => setActiveTab(v)}
            className="ai-pred-tabs"
            TabIndicatorProps={{ style: { backgroundColor: '#505081' } }}
          >
            {TABS.map((tab, idx) => (
              <Tab
                key={tab.type}
                label={tab.label}
                icon={tab.icon}
                iconPosition="start"
                disabled={!tab.enabled}
                className={idx === activeTab ? 'ai-pred-tab ai-pred-tab-active' : 'ai-pred-tab'}
              />
            ))}
          </Tabs>
        </Box>

        {/* Not-implemented notice */}
        {!isEnabled && (
          <div className="ai-pred-notice">
            <Typography variant="h6" sx={{ color: '#505081' }}>
              {TABS[activeTab].label} - Coming Soon
            </Typography>
            <Typography variant="body2" sx={{ color: '#666', mt: 1 }}>
              This prediction type is not yet implemented. Surveillance and Clinical prediction are currently available.
            </Typography>
          </div>
        )}

        {/* Loading schema */}
        {isEnabled && isLoadingSchema && (
          <Box display="flex" justifyContent="center" alignItems="center" minHeight="200px">
            <CircularProgress sx={{ color: '#505081' }} />
          </Box>
        )}

        {/* Input Form */}
        {isEnabled && schema && !isLoadingSchema && (
          <div className="ai-pred-card">
            <div className="ai-pred-card-header">
              <h2>Input Parameters</h2>
              <p>Provide values for each field to run the prediction</p>
            </div>
            <div className="ai-pred-form-grid">
              {Object.entries(schema.inputFields).map(([fieldName, options]) => {
                const opts = options as string[];
                return (
                  <FormControl key={fieldName} size="small" className="ai-pred-field">
                    <InputLabel sx={{ fontSize: '14px' }}>{fieldName}</InputLabel>
                    <Select
                      value={formValues[fieldName] || ''}
                      label={fieldName}
                      renderValue={(value) => isOrganismField(fieldName) ? <ScientificName value={value} /> : String(value)}
                      onChange={(e) => handleFieldChange(fieldName, e.target.value)}
                      MenuProps={{ PaperProps: { sx: { maxHeight: 300 } } }}
                      sx={{
                        backgroundColor: '#fff',
                        '& .MuiOutlinedInput-input': {
                          padding: '10px 14px',
                        },
                      }}
                    >
                      {opts.map((opt) => (
                        <MenuItem key={opt} value={opt}>
                          {isOrganismField(fieldName) ? <ScientificName value={opt} /> : opt}
                        </MenuItem>
                      ))}
                    </Select>
                  </FormControl>
                );
              })}
            </div>
            <div className="ai-pred-actions">
              <Button
                variant="contained"
                onClick={handlePredict}
                disabled={!allFieldsFilled || isPredicting}
                startIcon={isPredicting ? <CircularProgress size={18} color="inherit" /> : <AnalyticsIcon />}
                sx={{
                  textTransform: 'none',
                  fontWeight: 600,
                  fontSize: '14px',
                  borderRadius: '10px',
                  padding: '10px 28px',
                  background: '#505081',
                  '&:hover': { background: '#3f3f6d' },
                  '&.Mui-disabled': { backgroundColor: '#b0b0c8', color: '#fff' },
                }}
              >
                {isPredicting ? 'Predicting...' : 'Predict Now'}
              </Button>
              <Button
                variant="outlined"
                onClick={handleClear}
                sx={{
                  textTransform: 'none',
                  fontWeight: 600,
                  fontSize: '14px',
                  borderRadius: '10px',
                  padding: '10px 28px',
                  color: '#505081',
                  borderColor: '#8686AC',
                }}
              >
                Clear
              </Button>
            </div>
          </div>
        )}

        {/* Results */}
        {result && (
          <div className="ai-pred-results-section">
            <div className="ai-pred-results-header">
              <h2>Prediction Results</h2>
              <span className="ai-pred-model-count">
                {result.activeModelCount} model{result.activeModelCount !== 1 ? 's' : ''} active
              </span>
            </div>

            {result.activeModelCount === 0 && (
              <div className="ai-pred-notice">
                <Typography variant="body1" sx={{ color: '#666' }}>
                  No active models available. Contact administrator.
                </Typography>
              </div>
            )}

            {result.predictions.length > 0 && (
              <div className="ai-pred-results-grid">
                {result.predictions.map((p) => (
                  <PredictionResultCard key={p.modelId} prediction={p} />
                ))}
              </div>
            )}

            {result.errors.length > 0 && (
              <>
                <h3 className="ai-pred-errors-title">Errors</h3>
                <div className="ai-pred-results-grid">
                  {result.errors.map((e) => (
                    <PredictionErrorCard key={e.modelId} err={e} />
                  ))}
                </div>
              </>
            )}

            {/* Input summary */}
            <div className="ai-pred-input-summary">
              <h3>Input Summary</h3>
              <div className="ai-pred-input-chips">
                {Object.entries(result.input).map(([k, v]) => (
                  <span key={k} className="ai-pred-input-chip">
                    <strong>{k}:</strong> {String(v)}
                  </span>
                ))}
              </div>
            </div>
          </div>
        )}
      </div>
    </div>
  );
};

export default AIPredictionPage;
