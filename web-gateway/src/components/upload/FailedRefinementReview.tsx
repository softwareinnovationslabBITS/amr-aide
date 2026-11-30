import React, { useState } from 'react';
import { Accordion, AccordionSummary, AccordionDetails, Alert } from '@mui/material';
import ExpandMoreIcon from '@mui/icons-material/ExpandMore';
import type { IngestionSampleResponse } from '../../services/ingestionService';
import { UploadMappingDetails } from './UploadMappingDetails';
import { UploadMappingFeedback } from './UploadMappingFeedback';

export function FailedRefinementReview({ candidate }: { candidate: IngestionSampleResponse }) {
  const [showScript, setShowScript] = useState(false);
  const [copiedScript, setCopiedScript] = useState(false);
  return <Accordion sx={{ mb: 2 }}>
    <AccordionSummary expandIcon={<ExpandMoreIcon />}>Failed refinement · not applied</AccordionSummary>
    <AccordionDetails>
      <Alert severity="error" sx={{ mb: 2 }}>{candidate.diagnosticAlert || 'The revised mapping did not pass validation.'}</Alert>
      <UploadMappingFeedback feedback={candidate.previewFeedback} />
      <UploadMappingDetails sampleResult={candidate} showScript={showScript} setShowScript={setShowScript}
        copiedScript={copiedScript} setCopiedScript={setCopiedScript} />
    </AccordionDetails>
  </Accordion>;
}
