import React from 'react';
import { Alert, Typography } from '@mui/material';

export function UploadMappingFeedback({ feedback, canProceed = false }: { feedback?: string; canProceed?: boolean }) {
  if (!feedback?.trim()) return null;
  return <Alert severity="info" sx={{ mb: 2 }}>
    <Typography variant="body2" fontWeight={600}>Mapping review · AI suggestion</Typography>
    <Typography variant="body2">{feedback}</Typography>
    <Typography variant="caption">{canProceed ? 'Refine the mapping below, or continue with this reviewed mapping if the preview is acceptable.' : 'Use this advice to clarify the mapping. Ingestion remains blocked until required validation passes.'}</Typography>
  </Alert>;
}
