import React from 'react';
import { FailedRefinementReview } from './FailedRefinementReview';
import { Button, Box, Typography, CircularProgress, Alert, TextField, Chip } from '@mui/material';
import CheckCircleOutlineIcon from '@mui/icons-material/CheckCircleOutline';
import TuneIcon from '@mui/icons-material/Tune';
import AutoAwesomeIcon from '@mui/icons-material/AutoAwesome';
import TableViewIcon from '@mui/icons-material/TableView';
import { BRAND_PRIMARY, BRAND_DARK, BRAND_MUTED } from './constants';
import type { DatasetUploadState } from './useDatasetUpload';
import { UploadFileProfile } from './UploadFileProfile';
import { ClinicalPreviewTables } from './ClinicalPreviewTables';
import { SurveillancePreviewTables } from './SurveillancePreviewTables';
import { UploadMappingDetails } from './UploadMappingDetails';
import { UploadMappingFeedback } from './UploadMappingFeedback';

export function UploadPreviewStep(props: Pick<DatasetUploadState, 'step' | 'failedRefinement' | 'samplingError' | 'selectedDomain' | 'activeFile' | 'previewTab' | 'setPreviewTab' | 'sampleResult' | 'showProfileStats' | 'setShowProfileStats' | 'userTweakText' | 'setUserTweakText' | 'refiningLoading' | 'showScript' | 'setShowScript' | 'copiedScript' | 'setCopiedScript' | 'isolateColumns' | 'astRows' | 'geneRows' | 'clinicalFactRows' | 'clinicalPatientRows' | 'clinicalOrganismRows' | 'clinicalAntibioticRows' | 'handleRefine'>) {
  const {
    step, samplingError, selectedDomain, previewTab, setPreviewTab,
    sampleResult, userTweakText, setUserTweakText, refiningLoading,
    astRows, geneRows, clinicalFactRows, clinicalPatientRows,
    clinicalOrganismRows, clinicalAntibioticRows, handleRefine,
  } = props;
  return (<>
        {step === 4 && sampleResult && (
          <Box>
            {/* Status Banner */}
            <Alert
              icon={<AutoAwesomeIcon sx={{ color: BRAND_PRIMARY }} />}
              sx={{
                mb: 2,
                borderRadius: '10px',
                border: '1px solid rgba(80, 80, 129, 0.2)',
                backgroundColor: 'rgba(80, 80, 129, 0.05)',
                color: BRAND_DARK,
                py: 0.5,
              }}
            >
              <Box sx={{ display: 'flex', alignItems: 'center', gap: 1, flexWrap: 'wrap' }}>
                <Typography variant="subtitle2" fontWeight={700} sx={{ color: BRAND_DARK }}>
                  {sampleResult.matchedTemplateName ? sampleResult.matchedTemplateName : 'Mapping Complete'}
                </Typography>
                <Chip
                  size="small"
                  label={selectedDomain === 'CLINICAL' ? `${clinicalFactRows.length} records mapped` : `${sampleResult.previewRows.length} records mapped`}
                  sx={{ height: 20, fontSize: '0.72rem', backgroundColor: 'rgba(80, 80, 129, 0.1)', color: BRAND_DARK, fontWeight: 600 }}
                />
                {selectedDomain === 'SURVEILLANCE' && astRows.length > 0 && (
                  <Chip
                    size="small"
                    label={`${astRows.length} AST results`}
                    sx={{ height: 20, fontSize: '0.72rem', backgroundColor: 'rgba(80, 80, 129, 0.06)', color: BRAND_MUTED }}
                  />
                )}
                {selectedDomain === 'SURVEILLANCE' && geneRows.length > 0 && (
                  <Chip
                    size="small"
                    label={`${geneRows.length} genes`}
                    sx={{ height: 20, fontSize: '0.72rem', backgroundColor: 'rgba(80, 80, 129, 0.06)', color: BRAND_MUTED }}
                  />
                )}
              </Box>
            </Alert>

            {samplingError && <Alert severity="error" sx={{ mb: 2 }}>{samplingError}</Alert>}
            {props.failedRefinement && <FailedRefinementReview candidate={props.failedRefinement} />}
            <UploadMappingFeedback feedback={sampleResult.previewFeedback} canProceed={Boolean(sampleResult.mappingApprovalId)} />
            <UploadFileProfile {...props} />
            {/* Table Navigation Header */}
            <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', mb: 1.5, flexWrap: 'wrap', gap: 1 }}>
              <Typography variant="subtitle2" fontWeight={700} sx={{ color: BRAND_DARK, display: 'flex', alignItems: 'center', gap: 1 }}>
                <CheckCircleOutlineIcon sx={{ color: '#10b981', fontSize: 18 }} />
                {selectedDomain === 'CLINICAL'
                  ? 'Clinical Database Preview (Target: clinical_analytics)'
                  : 'Surveillance Database Preview (Target: surveillance_analytics)'}
              </Typography>
              <Box sx={{ display: 'flex', gap: 0.8, alignItems: 'center', flexWrap: 'wrap' }}>
                {selectedDomain === 'CLINICAL' ? (
                  <>
                    <Chip
                      label={`fact_amr (${clinicalFactRows.length})`}
                      size="small"
                      sx={{
                        height: 24,
                        fontSize: '0.73rem',
                        fontWeight: 600,
                        cursor: 'pointer',
                        backgroundColor: previewTab === 'fact_amr' ? BRAND_PRIMARY : 'rgba(80, 80, 129, 0.08)',
                        color: previewTab === 'fact_amr' ? '#ffffff' : BRAND_DARK,
                        '&:hover': { backgroundColor: previewTab === 'fact_amr' ? BRAND_DARK : 'rgba(80, 80, 129, 0.16)' },
                      }}
                      onClick={() => setPreviewTab('fact_amr')}
                    />
                    <Chip
                      label={`dim_patient (${clinicalPatientRows.length})`}
                      size="small"
                      sx={{
                        height: 24,
                        fontSize: '0.73rem',
                        fontWeight: 600,
                        cursor: 'pointer',
                        backgroundColor: previewTab === 'dim_patient' ? BRAND_PRIMARY : 'rgba(80, 80, 129, 0.08)',
                        color: previewTab === 'dim_patient' ? '#ffffff' : BRAND_DARK,
                        '&:hover': { backgroundColor: previewTab === 'dim_patient' ? BRAND_DARK : 'rgba(80, 80, 129, 0.16)' },
                      }}
                      onClick={() => setPreviewTab('dim_patient')}
                    />
                    <Chip
                      label={`dim_organism (${clinicalOrganismRows.length})`}
                      size="small"
                      sx={{
                        height: 24,
                        fontSize: '0.73rem',
                        fontWeight: 600,
                        cursor: 'pointer',
                        backgroundColor: previewTab === 'dim_organism' ? BRAND_PRIMARY : 'rgba(80, 80, 129, 0.08)',
                        color: previewTab === 'dim_organism' ? '#ffffff' : BRAND_DARK,
                        '&:hover': { backgroundColor: previewTab === 'dim_organism' ? BRAND_DARK : 'rgba(80, 80, 129, 0.16)' },
                      }}
                      onClick={() => setPreviewTab('dim_organism')}
                    />
                    <Chip
                      label={`dim_antibiotic (${clinicalAntibioticRows.length})`}
                      size="small"
                      sx={{
                        height: 24,
                        fontSize: '0.73rem',
                        fontWeight: 600,
                        cursor: 'pointer',
                        backgroundColor: previewTab === 'dim_antibiotic' ? BRAND_PRIMARY : 'rgba(80, 80, 129, 0.08)',
                        color: previewTab === 'dim_antibiotic' ? '#ffffff' : BRAND_DARK,
                        '&:hover': { backgroundColor: previewTab === 'dim_antibiotic' ? BRAND_DARK : 'rgba(80, 80, 129, 0.16)' },
                      }}
                      onClick={() => setPreviewTab('dim_antibiotic')}
                    />
                  </>
                ) : (
                  <>
                    <Chip
                      label={`isolate (${sampleResult.previewRows.length})`}
                      size="small"
                      sx={{
                        height: 24,
                        fontSize: '0.73rem',
                        fontWeight: 600,
                        cursor: 'pointer',
                        backgroundColor: previewTab === 'isolates' ? BRAND_PRIMARY : 'rgba(80, 80, 129, 0.08)',
                        color: previewTab === 'isolates' ? '#ffffff' : BRAND_DARK,
                        '&:hover': { backgroundColor: previewTab === 'isolates' ? BRAND_DARK : 'rgba(80, 80, 129, 0.16)' },
                      }}
                      onClick={() => setPreviewTab('isolates')}
                    />
                    <Chip
                      label={`antibiotic_result (${astRows.length})`}
                      size="small"
                      sx={{
                        height: 24,
                        fontSize: '0.73rem',
                        fontWeight: 600,
                        cursor: 'pointer',
                        backgroundColor: previewTab === 'ast' ? BRAND_PRIMARY : 'rgba(80, 80, 129, 0.08)',
                        color: previewTab === 'ast' ? '#ffffff' : BRAND_DARK,
                        '&:hover': { backgroundColor: previewTab === 'ast' ? BRAND_DARK : 'rgba(80, 80, 129, 0.16)' },
                      }}
                      onClick={() => setPreviewTab('ast')}
                    />
                    {geneRows.length > 0 && (
                      <Chip
                        label={`isolate_gene (${geneRows.length})`}
                        size="small"
                        sx={{
                          height: 24,
                          fontSize: '0.73rem',
                          fontWeight: 600,
                          cursor: 'pointer',
                          backgroundColor: previewTab === 'genes' ? BRAND_PRIMARY : 'rgba(80, 80, 129, 0.08)',
                          color: previewTab === 'genes' ? '#ffffff' : BRAND_DARK,
                          '&:hover': { backgroundColor: previewTab === 'genes' ? BRAND_DARK : 'rgba(80, 80, 129, 0.16)' },
                        }}
                        onClick={() => setPreviewTab('genes')}
                      />
                    )}
                  </>
                )}
                <Chip
                  icon={<TableViewIcon sx={{ fontSize: '15px !important' }} />}
                  label="All Tables Stacked"
                  size="small"
                  variant="outlined"
                  sx={{
                    height: 24,
                    fontSize: '0.73rem',
                    fontWeight: previewTab === 'all' ? 700 : 500,
                    cursor: 'pointer',
                    borderColor: previewTab === 'all' ? BRAND_PRIMARY : '#cbd5e1',
                    color: previewTab === 'all' ? BRAND_PRIMARY : '#64748b',
                    backgroundColor: previewTab === 'all' ? 'rgba(80, 80, 129, 0.06)' : 'transparent',
                  }}
                  onClick={() => setPreviewTab('all')}
                />
              </Box>
            </Box>

            <ClinicalPreviewTables {...props} />
            <SurveillancePreviewTables {...props} />
            {/* Conversational Tweak Input */}
            <Box sx={{ p: 1.8, backgroundColor: '#fcfcff', border: '1px solid #e2e8f0', borderRadius: '8px', mb: 2 }}>
              <Typography variant="caption" fontWeight={700} sx={{ color: BRAND_DARK, display: 'flex', alignItems: 'center', gap: 0.8, mb: 0.8 }}>
                <TuneIcon sx={{ fontSize: 16, color: BRAND_PRIMARY }} /> Refine Mapping (Optional)
              </Typography>
              <Box sx={{ display: 'flex', gap: 1.5 }}>
                <TextField
                  size="small"
                  fullWidth
                placeholder="e.g., 'Use the source dictionary for ward codes' or 'Map resistance code R to Resistant'"
                  value={userTweakText}
                  onChange={(e) => setUserTweakText(e.target.value)}
                  disabled={refiningLoading}
                  sx={{
                    '& .MuiOutlinedInput-root': {
                      fontSize: '0.85rem',
                      borderRadius: '6px',
                    },
                  }}
                />
                <Button
                  variant="outlined"
                  onClick={handleRefine}
                  disabled={!userTweakText.trim() || refiningLoading}
                  sx={{
                    whiteSpace: 'nowrap',
                    textTransform: 'none',
                    color: BRAND_PRIMARY,
                    borderColor: BRAND_PRIMARY,
                    borderRadius: '6px',
                    fontWeight: 600,
                    '&:hover': { borderColor: BRAND_DARK, backgroundColor: 'rgba(80, 80, 129, 0.04)' },
                  }}
                >
                  {refiningLoading ? <CircularProgress size={18} sx={{ color: BRAND_PRIMARY }} /> : 'Update Preview'}
                </Button>
              </Box>
            </Box>

            <UploadMappingDetails {...props} />
          </Box>
        )}



  </>);
}
