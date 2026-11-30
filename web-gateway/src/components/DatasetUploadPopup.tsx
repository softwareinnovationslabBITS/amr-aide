import React from 'react';
import { Dialog, DialogTitle, DialogContent, DialogActions, Button, Box, Typography, CircularProgress, TextField, Chip, Paper, Checkbox, FormControlLabel } from '@mui/material';
import CheckCircleOutlineIcon from '@mui/icons-material/CheckCircleOutline';
import { BRAND_PRIMARY, BRAND_DARK, BRAND_MUTED } from './upload/constants';
import type { DatasetUploadPopupProps } from './upload/types';
import { useDatasetUpload } from './upload/useDatasetUpload';
import { UploadDomainStep } from './upload/UploadDomainStep';
import { UploadFileStep } from './upload/UploadFileStep';
import { UploadProcessingStep } from './upload/UploadProcessingStep';
import { UploadPreviewStep } from './upload/UploadPreviewStep';

const DatasetUploadPopup: React.FC<DatasetUploadPopupProps> = (props) => {
  const { open } = props;
  const state = useDatasetUpload(props);
  const {
    step, setStep, activeFile, domainTemplates,
    strategyMode, selectedTemplateId, samplingError, sampleResult,
    submitLoading, refiningLoading, submittedJobId, saveAsTemplate, setSaveAsTemplate,
    templateSaveName, setTemplateSaveName, handleProceedToFileUpload, handleStartSampling,
    handleSubmit, handleClose,
  } = state;
  return (
    <Dialog
      open={open}
      onClose={handleClose}
      maxWidth="lg"
      fullWidth
      PaperProps={{
        sx: {
          borderRadius: '16px',
          boxShadow: '0 24px 56px rgba(18, 18, 46, 0.2)',
          border: '1px solid rgba(104, 104, 145, 0.22)',
          overflow: 'hidden',
        },
      }}
    >
      {/* Header */}
      <DialogTitle
        sx={{
          pb: 1.5,
          pt: 2,
          px: 3,
          backgroundColor: '#fcfcff',
          borderBottom: '1px solid rgba(134, 134, 172, 0.18)',
        }}
      >
        <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: 1 }}>
          <Typography variant="h6" fontWeight={700} sx={{ color: BRAND_DARK, fontSize: '1.2rem' }}>
            Ingestion Studio
          </Typography>
          <Box sx={{ display: 'flex', gap: 0.8 }}>
            {[
              { num: 1, label: '1. Domain' },
              { num: 2, label: '2. File & Template' },
              { num: 3, label: '3. Auto-Map' },
              { num: 4, label: '4. Preview' },
              { num: 5, label: '5. Done' },
            ].map((s) => (
              <Chip
                key={s.num}
                label={s.label}
                size="small"
                sx={{
                  fontWeight: 600,
                  fontSize: '0.74rem',
                  backgroundColor:
                    step === s.num
                      ? BRAND_PRIMARY
                      : step > s.num
                      ? 'rgba(80, 80, 129, 0.12)'
                      : '#f1f5f9',
                  color:
                    step === s.num
                      ? '#ffffff'
                      : step > s.num
                      ? BRAND_PRIMARY
                      : '#64748b',
                  border:
                    step === s.num
                      ? `1px solid ${BRAND_PRIMARY}`
                      : step > s.num
                      ? '1px solid rgba(80, 80, 129, 0.3)'
                      : '1px solid #e2e8f0',
                }}
              />
            ))}
          </Box>
        </Box>
      </DialogTitle>

      <DialogContent sx={{ minHeight: 460, p: 3, backgroundColor: '#ffffff' }}>



        <UploadDomainStep {...state} />



        <UploadFileStep {...state} />



        <UploadProcessingStep {...state} />
        <UploadPreviewStep {...state} />



        {step === 5 && (
          <Box sx={{ textAlign: 'center', py: 6 }}>
            <CheckCircleOutlineIcon sx={{ fontSize: 64, color: '#10b981', mb: 2 }} />
            <Typography variant="h5" fontWeight={700} sx={{ color: BRAND_DARK, mb: 1 }}>
              Ingestion Job Submitted Successfully!
            </Typography>
            <Typography variant="body1" sx={{ color: BRAND_MUTED, mb: 2.5 }}>
              Job ID: <code style={{ fontWeight: 700, color: BRAND_PRIMARY }}>{submittedJobId}</code>
            </Typography>
            <Typography variant="body2" sx={{ color: BRAND_MUTED, maxWidth: 480, margin: '0 auto', mb: 4 }}>
              Streaming pipeline has started. Real-time Redis checkpoints and Server-Sent Events (SSE) will update the Data Management table automatically.
            </Typography>
          </Box>
        )}
        {step === 4 && (
          <Paper
            variant="outlined"
            sx={{ mt: 2, p: { xs: 1.5, sm: 2 }, borderColor: '#e2e3ed', borderRadius: '10px', backgroundColor: '#fafafd' }}
          >
            <FormControlLabel
              control={
                <Checkbox
                  checked={saveAsTemplate}
                  onChange={(event) => setSaveAsTemplate(event.target.checked)}
                  size="small"
                  sx={{ color: '#505081', '&.Mui-checked': { color: '#505081' } }}
                />
              }
              label={
                <Typography sx={{ fontSize: '0.88rem', color: BRAND_DARK, fontWeight: 600 }}>
                  Save this mapping as a reusable template
                </Typography>
              }
              sx={{ m: 0 }}
            />
            {saveAsTemplate && (
              <TextField
                size="small"
                fullWidth
                required
                label="Template name"
                placeholder="Enter a name to find this template next time"
                value={templateSaveName}
                onChange={(event) => setTemplateSaveName(event.target.value)}
                error={!templateSaveName.trim()}
                helperText={!templateSaveName.trim() ? 'Enter a name to save this mapping.' : 'Saved templates appear in this domain’s template list.'}
                sx={{ mt: 1, '& .MuiOutlinedInput-root': { borderRadius: '8px', backgroundColor: '#fff' } }}
              />
            )}
          </Paper>
        )}
      </DialogContent>

      {/* Footer Actions */}
      <DialogActions sx={{ px: 3, py: 2, backgroundColor: '#fcfcff', borderTop: '1px solid rgba(134, 134, 172, 0.18)', flexWrap: 'wrap', gap: 1 }}>
        {step === 1 && (
          <>
            <Button
              onClick={handleClose}
              sx={{ textTransform: 'none', color: '#37375a', borderRadius: '8px' }}
            >
              Cancel
            </Button>
            <Button
              variant="contained"
              onClick={handleProceedToFileUpload}
              sx={{
                background: BRAND_PRIMARY,
                color: '#ffffff',
                textTransform: 'none',
                fontWeight: 600,
                borderRadius: '8px',
                px: 2.5,
                '&:hover': { background: '#3f3f6d' },
              }}
            >
              Next
            </Button>
          </>
        )}

        {step === 2 && (
          <>
            <Button
              variant="outlined"
              onClick={() => setStep(1)}
              sx={{ textTransform: 'none', color: '#37375a', borderColor: '#dcdce8', borderRadius: '8px', px: 2 }}
            >
              Prev
            </Button>
            <Button
              variant="contained"
              onClick={handleStartSampling}
              disabled={
                !activeFile ||
                (strategyMode === 'TEMPLATE' &&
                  (!selectedTemplateId || selectedTemplateId === 'AUTO' || domainTemplates.length === 0))
              }
              sx={{
                background: BRAND_PRIMARY,
                color: '#ffffff',
                textTransform: 'none',
                fontWeight: 600,
                borderRadius: '8px',
                px: 2.5,
                '&:hover': { background: '#3f3f6d' },
                '&.Mui-disabled': {
                  background: '#e1e3ec !important',
                  color: '#9294a6 !important',
                },
              }}
            >
              Next: Auto-Map &amp; Preview
            </Button>
          </>
        )}

        {step === 3 && samplingError && (
          <Button
            variant="outlined"
            onClick={() => setStep(2)}
            sx={{ textTransform: 'none', color: '#37375a', borderColor: '#dcdce8', borderRadius: '8px', px: 2 }}
          >
            Back to File &amp; Templates
          </Button>
        )}

        {step === 4 && (
          <>
            <Box sx={{ mr: 'auto' }} />
            <Button
              variant="outlined"
              onClick={() => setStep(2)}
              sx={{ textTransform: 'none', color: '#37375a', borderColor: '#dcdce8', borderRadius: '8px', px: 2 }}
            >
              Prev
            </Button>
            <Button
              variant="contained"
              onClick={handleSubmit}
              disabled={
                submitLoading ||
                refiningLoading ||
                !sampleResult ||
                sampleResult.needsUserGuidance ||
                !sampleResult.mappingApprovalId ||
                !sampleResult.mappingPlan?.validation?.passed ||
                !sampleResult.previewRows ||
                sampleResult.previewRows.length === 0 ||
                (saveAsTemplate && !templateSaveName.trim())
              }
              startIcon={submitLoading ? <CircularProgress size={18} color="inherit" /> : <CheckCircleOutlineIcon />}

              sx={{
                background: BRAND_PRIMARY,
                color: '#ffffff',
                textTransform: 'none',
                fontWeight: 600,
                borderRadius: '8px',
                px: 3,
                py: 0.9,
                '&:hover': { background: '#3f3f6d' },
                '&.Mui-disabled': {
                  background: '#e1e3ec !important',
                  color: '#9294a6 !important',
                },
              }}
            >
              {submitLoading ? 'Submitting...' : 'Start Ingestion'}
            </Button>
          </>
        )}

        {step === 5 && (
          <Button
            variant="contained"
            onClick={handleClose}
            sx={{
              background: BRAND_PRIMARY,
              color: '#ffffff',
              textTransform: 'none',
              fontWeight: 600,
              borderRadius: '8px',
              px: 3,
              '&:hover': { background: '#3f3f6d' },
            }}
          >
            Done
          </Button>
        )}
      </DialogActions>
    </Dialog>
  );
};

export default DatasetUploadPopup;
