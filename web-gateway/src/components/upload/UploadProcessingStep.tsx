import React from 'react';
import { Button, Box, Typography, CircularProgress, LinearProgress, Alert, Chip, TextField, Paper } from '@mui/material';
import CloudUploadIcon from '@mui/icons-material/CloudUpload';
import ErrorOutlineIcon from '@mui/icons-material/ErrorOutline';
import RefreshIcon from '@mui/icons-material/Refresh';
import AutoFixHighIcon from '@mui/icons-material/AutoFixHigh';
import { BRAND_PRIMARY, BRAND_DARK, BRAND_MUTED } from './constants';
import type { DatasetUploadState } from './useDatasetUpload';
import { UploadMappingDetails } from './UploadMappingDetails';
import { UploadMappingFeedback } from './UploadMappingFeedback';

export function UploadProcessingStep(
  props: Pick<
    DatasetUploadState,
    | 'step'
    | 'setStep'
    | 'samplingLoading'
    | 'samplingError'
    | 'uploadPhase'
    | 'uploadPercent'
    | 'uploadLoadedBytes'
    | 'uploadTotalBytes'
    | 'handleStartSampling'
    | 'sampleResult'
    | 'userTweakText'
    | 'setUserTweakText'
    | 'handleRefine'
    | 'refiningLoading'
    | 'showScript'
    | 'setShowScript'
    | 'copiedScript'
    | 'setCopiedScript'
  >
) {
  const {
    step,
    setStep,
    samplingLoading,
    samplingError,
    uploadPhase,
    uploadPercent,
    uploadLoadedBytes,
    uploadTotalBytes,
    handleStartSampling,
    sampleResult,
    userTweakText,
    setUserTweakText,
    handleRefine,
    refiningLoading,
  } = props;
  const isGuidanceNeeded = sampleResult?.needsUserGuidance;
  const suggestions = sampleResult?.candidateSuggestions || {};
  const suggestionKeys = Object.keys(suggestions);

  return (
    <>
      {step === 3 && (
        <Box sx={{ display: 'flex', flexDirection: 'column', alignItems: 'center', justifyContent: 'center', py: 6 }}>
          {samplingLoading ? (
            <Box sx={{ width: '100%', maxWidth: 520, textAlign: 'center', px: 2, py: 4 }}>
              {uploadPhase === 'UPLOADING' ? (
                <Box>
                  <CloudUploadIcon sx={{ fontSize: 54, color: BRAND_PRIMARY, mb: 2 }} />
                  <Typography variant="h6" fontWeight={700} sx={{ color: BRAND_DARK, mb: 1 }}>
                    Transferring File to Server...
                  </Typography>
                  <Typography variant="body2" sx={{ color: BRAND_MUTED, mb: 3 }}>
                    Streaming full dataset to server staging storage prior to deep inspection.
                  </Typography>
                  <LinearProgress
                    variant="determinate"
                    value={uploadPercent}
                    sx={{
                      height: 10,
                      borderRadius: 5,
                      backgroundColor: '#e2e8f0',
                      '& .MuiLinearProgress-bar': {
                        background: BRAND_PRIMARY,
                        borderRadius: 5,
                      },
                      mb: 1.5,
                    }}
                  />
                  <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                    <Typography variant="caption" fontWeight={700} sx={{ color: BRAND_PRIMARY }}>
                      {uploadPercent}% Uploaded
                    </Typography>
                    <Typography variant="caption" sx={{ color: BRAND_MUTED }}>
                      {(uploadLoadedBytes / 1024 / 1024).toFixed(2)} MB / {(uploadTotalBytes / 1024 / 1024).toFixed(2)} MB
                    </Typography>
                  </Box>
                </Box>
              ) : (
                <Box>
                  <CircularProgress size={48} sx={{ mb: 2, color: BRAND_PRIMARY }} />
                  <Typography variant="h6" fontWeight={700} sx={{ color: BRAND_DARK, mb: 0.5 }}>
                    Analyzing dataset and generating mapping...
                  </Typography>
                  <Typography variant="body2" sx={{ color: BRAND_MUTED }}>
                    Please wait while the dataset schema is profiled and mapped.
                  </Typography>
                </Box>
              )}
            </Box>
          ) : samplingError ? (
            <Box sx={{ width: '100%', maxWidth: 640 }}>
              <Alert
                severity="error"
                icon={<ErrorOutlineIcon />}
                sx={{
                  mb: 2.5,
                  borderRadius: '10px',
                  border: isGuidanceNeeded ? '1px solid #fed7aa' : '1px solid #fecaca',
                  backgroundColor: isGuidanceNeeded ? '#fff7ed' : '#fef2f2',
                }}
              >
                <Typography variant="subtitle2" fontWeight={700} sx={{ color: isGuidanceNeeded ? '#9a3412' : '#991b1b', mb: 0.5 }}>
                  {isGuidanceNeeded ? 'Preparation needs clarification' : 'Preparation failed'}
                </Typography>
                <Typography variant="body2" sx={{ color: isGuidanceNeeded ? '#7c2d12' : '#7f1d1d', fontSize: '0.85rem' }}>
                  {samplingError}
                </Typography>
                <Typography variant="body2" sx={{ mt: 1 }}>Ingestion cannot start until preview validation passes. Provide clarification below, or retry preparation. Unsupported data must be formatted as the documented CSV/ZIP input; contact the developer if needed.</Typography>
              </Alert>

              {sampleResult && <Box sx={{ mb: 3 }}><UploadMappingFeedback feedback={sampleResult.previewFeedback} /><UploadMappingDetails {...props} /></Box>}

              {/* Clickable candidate suggestion chips */}
              {suggestionKeys.length > 0 && (
                <Box sx={{ mb: 2.5, p: 2, backgroundColor: '#f8fafc', borderRadius: '10px', border: '1px solid #e2e8f0' }}>
                  <Typography variant="caption" fontWeight={700} sx={{ color: BRAND_DARK, display: 'block', mb: 1 }}>
                    Suggested Column Mappings (click to insert):
                  </Typography>
                  <Box sx={{ display: 'flex', flexWrap: 'wrap', gap: 1 }}>
                    {suggestionKeys.map((key) => {
                      const col = suggestions[key];
                      const promptText = `Use column '${col}' as ${key}.`;
                      return (
                        <Chip
                          key={key}
                          label={`Map '${col}' -> ${key}`}
                          size="small"
                          onClick={() => {
                            setUserTweakText((prev) => (prev ? `${prev.trim()} ${promptText}` : promptText));
                          }}
                          sx={{
                            cursor: 'pointer',
                            backgroundColor: 'rgba(80, 80, 129, 0.08)',
                            color: BRAND_PRIMARY,
                            fontWeight: 600,
                            '&:hover': { backgroundColor: 'rgba(80, 80, 129, 0.16)' },
                          }}
                        />
                      );
                    })}
                  </Box>
                </Box>
              )}

              {/* Refinement Box (Active if staged file is available) */}
              {sampleResult && (
                <Paper sx={{ p: 2.5, mb: 3, border: '1px solid #e2e8f0', borderRadius: '10px' }}>
                  <Typography variant="subtitle2" fontWeight={700} sx={{ color: BRAND_DARK, mb: 1 }}>
                    Provide Instructions to AI Mapper
                  </Typography>
                  <Typography variant="caption" sx={{ color: BRAND_MUTED, display: 'block', mb: 1.5 }}>
                    Specify how ambiguous columns should be treated (e.g. date format, identifier, or join key).
                  </Typography>
                  <TextField
                    fullWidth
                    multiline
                    rows={2}
                    size="small"
                    value={userTweakText}
                    onChange={(e) => setUserTweakText(e.target.value)}
                    placeholder="e.g. Use SPEC_DATE as the collection date, or map isolate_code as isolateId."
                    sx={{ mb: 1.5 }}
                  />
                  <Box sx={{ display: 'flex', justifyContent: 'flex-end' }}>
                    <Button
                      variant="contained"
                      size="small"
                      startIcon={refiningLoading ? <CircularProgress size={16} color="inherit" /> : <AutoFixHighIcon />}
                      disabled={refiningLoading || !userTweakText.trim()}
                      onClick={handleRefine}
                      sx={{
                        background: BRAND_PRIMARY,
                        color: '#ffffff',
                        textTransform: 'none',
                        borderRadius: '8px',
                        '&:hover': { background: '#3f3f6d' },
                      }}
                    >
                      {refiningLoading ? 'Refining...' : 'Refine Mapping with AI'}
                    </Button>
                  </Box>
                </Paper>
              )}

              <Box sx={{ display: 'flex', justifyContent: 'center', gap: 2 }}>
                <Button
                  variant="outlined"
                  onClick={() => setStep(2)}
                  sx={{
                    textTransform: 'none',
                    color: BRAND_DARK,
                    borderColor: '#c2c4d6',
                    borderRadius: '8px',
                  }}
                >
                  Select Another Template
                </Button>
                <Button
                  variant="contained"
                  startIcon={<RefreshIcon />}
                  onClick={handleStartSampling}
                  sx={{
                    background: BRAND_PRIMARY,
                    color: '#ffffff',
                    textTransform: 'none',
                    borderRadius: '8px',
                    '&:hover': { background: '#3f3f6d' },
                  }}
                >
                  Retry Auto-Mapping
                </Button>
              </Box>
            </Box>
          ) : null}
        </Box>
      )}
    </>
  );
}
