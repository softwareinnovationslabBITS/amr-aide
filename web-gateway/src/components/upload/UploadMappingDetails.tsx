import React from 'react';
import { Button, Box, Typography, Chip, Collapse, Paper, Accordion, AccordionSummary, AccordionDetails } from '@mui/material';
import TuneIcon from '@mui/icons-material/Tune';
import CodeIcon from '@mui/icons-material/Code';
import ExpandMoreIcon from '@mui/icons-material/ExpandMore';
import ExpandLessIcon from '@mui/icons-material/ExpandLess';
import ContentCopyIcon from '@mui/icons-material/ContentCopy';
import CheckIcon from '@mui/icons-material/Check';
import CheckCircleOutlineIcon from '@mui/icons-material/CheckCircleOutline';
import { BRAND_PRIMARY, BRAND_DARK, BRAND_MUTED } from './constants';
import type { DatasetUploadState } from './useDatasetUpload';

export function UploadMappingDetails(props: Pick<DatasetUploadState, 'sampleResult' | 'showScript' | 'setShowScript' | 'copiedScript' | 'setCopiedScript'>) {
  const { sampleResult, showScript, setShowScript, copiedScript, setCopiedScript } = props;

  const handleCopy = (text: string) => {
    if (!text) return;
    if (navigator.clipboard && window.isSecureContext) {
      navigator.clipboard.writeText(text).then(() => {
        setCopiedScript(true);
        setTimeout(() => setCopiedScript(false), 2000);
      }).catch(() => {
        fallbackCopy(text);
      });
    } else {
      fallbackCopy(text);
    }
  };

  const fallbackCopy = (text: string) => {
    try {
      const textArea = document.createElement('textarea');
      textArea.value = text;
      textArea.style.position = 'fixed';
      textArea.style.left = '-999999px';
      textArea.style.top = '-999999px';
      document.body.appendChild(textArea);
      textArea.focus();
      textArea.select();
      document.execCommand('copy');
      document.body.removeChild(textArea);
      setCopiedScript(true);
      setTimeout(() => setCopiedScript(false), 2000);
    } catch (err) {
      console.error('Copy failed', err);
    }
  };

  if (!sampleResult) return null;
  const colCount = sampleResult.fileProfile?.columnCount || sampleResult.contextInfo?.detectedColumnsCount || 0;

  const sourcePlan = sampleResult.mappingPlan;

  return (<>
            {sourcePlan?.drivingFile && (
              <Accordion defaultExpanded={false} sx={{ mb: 2, border: '1px solid #e2e8f0', borderRadius: '8px !important', boxShadow: 'none', '&:before': { display: 'none' } }}>
                <AccordionSummary expandIcon={<ExpandMoreIcon />}>
                  <TuneIcon sx={{ mr: 1, color: BRAND_PRIMARY }} />
                  <Typography variant="subtitle2" color={BRAND_DARK}>Selected clinical sources</Typography>
                </AccordionSummary>
                <AccordionDetails sx={{ borderTop: '1px solid #f1f5f9', overflowWrap: 'anywhere' }}>
                  <Typography variant="overline" color="text.secondary">Driving table</Typography>
                  <Typography variant="body2" sx={{ mb: 2 }}>{sourcePlan.drivingFile}</Typography>
                  {!!sourcePlan.joins?.length && <Typography variant="overline" color="text.secondary">Relationships</Typography>}
                  {sourcePlan.joins?.map(join => (
                    <Box key={join.relation} sx={{ p: 1.5, mb: 1, bgcolor: '#f8fafc', borderRadius: 1 }}>
                      <Typography variant="body2" fontWeight={600}>{join.sourceFile} → {join.relation}</Typography>
                      <Typography variant="caption" color="text.secondary">
                        {join.parentRelation || 'cohort'} [{(join.drivingKeys || []).join(', ')}] ↔ [{(join.relatedKeys || []).join(', ')}] · {join.cardinality}
                      </Typography>
                    </Box>
                  ))}
                  <Typography variant="overline" color="text.secondary">Field selections</Typography>
                  <Box component="dl" sx={{ m: 0, display: 'grid', gridTemplateColumns: { xs: '1fr', sm: 'minmax(120px, 1fr) 2fr' }, gap: 1 }}>
                    {Object.entries(sourcePlan.fieldSources || {}).map(([field, source]) => (
                      <React.Fragment key={field}>
                        <Typography component="dt" variant="body2" fontWeight={600}>{field}</Typography>
                        <Typography component="dd" variant="body2" sx={{ m: 0 }} color="text.secondary">{source.relation}.{source.column}</Typography>
                      </React.Fragment>
                    ))}
                  </Box>
                  {(sampleResult.fileProfile?.fileList || []).filter(name => name !== sourcePlan.drivingFile && !sourcePlan.joins?.some(join => join.sourceFile === name))
                    .map(name => <Typography variant="body2" color="text.secondary" sx={{ mt: 1 }} key={name}>Not selected: {name}</Typography>)}
                </AccordionDetails>
              </Accordion>
            )}
            {/* Mapping Details Accordion */}
            <Accordion
              defaultExpanded={false}
              sx={{
                mb: 2,
                backgroundColor: '#ffffff',
                borderRadius: '8px !important',
                border: '1px solid #e2e8f0',
                boxShadow: 'none',
                '&:before': { display: 'none' },
              }}
            >
              <AccordionSummary
                expandIcon={<ExpandMoreIcon sx={{ fontSize: 18, color: '#505081' }} />}
                sx={{ px: 2, minHeight: '40px !important', '& .MuiAccordionSummary-content': { my: 1, alignItems: 'center', gap: 1 } }}
              >
                <TuneIcon sx={{ fontSize: 18, color: BRAND_PRIMARY }} />
                <Typography sx={{ fontSize: '0.85rem', fontWeight: 600, color: BRAND_DARK }}>
                  Mapping Details
                </Typography>
                {sampleResult.matchedTemplateName ? (
                  <Chip
                    size="small"
                    label={sampleResult.matchedTemplateName}
                    sx={{ height: 20, fontSize: '10px', backgroundColor: '#eef2ff', color: '#3730a3', fontWeight: 600 }}
                  />
                ) : (
                  <Chip
                    size="small"
                    label="Auto Mapped"
                    sx={{ height: 20, fontSize: '10px', backgroundColor: '#f1f5f9', color: '#475569', fontWeight: 600 }}
                  />
                )}
              </AccordionSummary>
              <AccordionDetails sx={{ px: 2, pt: 1, pb: 2, borderTop: '1px solid #f1f5f9' }}>
                <Box sx={{ display: 'flex', gap: 1, flexWrap: 'wrap', alignItems: 'center' }}>
                  <Chip size="small" label={`Domain: ${sampleResult.domain}`} sx={{ fontSize: '11px', height: 22 }} />
                  {colCount > 0 && (
                    <Chip size="small" label={`${colCount} columns profiled`} sx={{ fontSize: '11px', height: 22 }} />
                  )}
                  {sampleResult.contextInfo?.referenceTemplateName && (
                    <Chip size="small" label={`Template: ${sampleResult.contextInfo.referenceTemplateName}`} sx={{ fontSize: '11px', height: 22 }} />
                  )}
                  <Chip
                    size="small"
                    icon={<CheckCircleOutlineIcon sx={{ fontSize: '14px !important' }} />}
                    label={sourcePlan?.validation?.passed && !sampleResult.needsUserGuidance ? 'Sandbox Validated' : 'Not validated — refinement required'}
                    color={sourcePlan?.validation?.passed && !sampleResult.needsUserGuidance ? 'success' : 'warning'}
                    variant="outlined"
                    sx={{ fontSize: '11px', height: 22 }}
                  />
                </Box>
              </AccordionDetails>
            </Accordion>

            {/* Collapsible Script Inspector with Copy button */}
            <Box>
              <Box sx={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between' }}>
                <Button
                  size="small"
                  startIcon={<CodeIcon sx={{ fontSize: 16 }} />}
                  endIcon={showScript ? <ExpandLessIcon sx={{ fontSize: 16 }} /> : <ExpandMoreIcon sx={{ fontSize: 16 }} />}
                  onClick={() => setShowScript(!showScript)}
                  disabled={!sampleResult.transformerScript}
                  sx={{ textTransform: 'none', color: BRAND_MUTED, fontSize: '0.8rem', p: 0 }}
                >
                  {!sampleResult.transformerScript ? 'No transformer code generated yet' : showScript ? 'Hide Transformer Script' : 'Inspect Transformer Script'}
                </Button>
                {showScript && (
                  <Button
                    size="small"
                    startIcon={copiedScript ? <CheckIcon sx={{ fontSize: 14 }} /> : <ContentCopyIcon sx={{ fontSize: 14 }} />}
                    onClick={() => {
                      if (sampleResult?.transformerScript) {
                        handleCopy(sampleResult.transformerScript);
                      }
                    }}
                    sx={{
                      textTransform: 'none',
                      fontSize: '0.75rem',
                      color: BRAND_PRIMARY,
                      py: 0.2,
                      px: 1,
                      border: '1px solid #dcdce8',
                      borderRadius: '4px',
                    }}
                  >
                    {copiedScript ? 'Copied!' : 'Copy Script'}
                  </Button>
                )}
              </Box>
              <Collapse in={showScript}>
                <Paper
                  sx={{
                    p: 2,
                    backgroundColor: '#0f172a',
                    color: '#e2e8f0',
                    mt: 1,
                    maxHeight: 260,
                    overflow: 'auto',
                    borderRadius: '8px',
                    border: '1px solid #334155',
                  }}
                >
                  <pre style={{ margin: 0, fontFamily: "'JetBrains Mono', 'Fira Code', monospace", fontSize: '11px', lineHeight: 1.5 }}>
                    {sampleResult.transformerScript}
                  </pre>
                </Paper>
              </Collapse>
            </Box>

  </>);
}
