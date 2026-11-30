import React, { useRef } from 'react';
import { Button, Box, Typography, Card, CardContent, CircularProgress, Alert, Chip, Collapse, Paper, Radio, RadioGroup, FormControlLabel, IconButton, Tooltip } from '@mui/material';
import CloudUploadIcon from '@mui/icons-material/CloudUpload';
import BookmarkBorderIcon from '@mui/icons-material/BookmarkBorder';
import InfoOutlinedIcon from '@mui/icons-material/InfoOutlined';
import { BRAND_PRIMARY, BRAND_DARK, BRAND_MUTED } from './constants';
import type { DatasetUploadState } from './useDatasetUpload';

export function UploadFileStep(props: Pick<DatasetUploadState, 'step' | 'selectedDomain' | 'activeFile' | 'setActiveFile' | 'domainTemplates' | 'loadingTemplates' | 'strategyMode' | 'setStrategyMode' | 'selectedTemplateId' | 'setSelectedTemplateId' | 'handleFileChosen' | 'samplingError'>) {
  const {
    step, selectedDomain, activeFile, setActiveFile,
    domainTemplates, loadingTemplates, strategyMode, setStrategyMode,
    selectedTemplateId, setSelectedTemplateId, handleFileChosen, samplingError,
  } = props;
  const fileInputRef = useRef<HTMLInputElement>(null);
  return (<>
        {step === 2 && (
          <Box>
            <Box sx={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', mb: 0.5 }}>
              <Typography variant="subtitle1" fontWeight={700} sx={{ color: BRAND_DARK }}>
                Step 2: Upload File & Select Ingestion Template
              </Typography>
              <Tooltip
                arrow
                placement="left"
                title={
                  <Box sx={{ p: 1, maxWidth: 360 }}>
                    <Typography variant="subtitle2" fontWeight={700} sx={{ mb: 0.5, color: '#f8fafc' }}>
                      Domain Data Expectations & Scope
                    </Typography>
                    <Typography variant="caption" sx={{ display: 'block', mb: 1, color: '#e2e8f0', lineHeight: 1.4 }}>
                      {selectedDomain === 'CLINICAL' ? (
                        <>
                          <b>Expected for Clinical:</b> Upload one ZIP containing CSV tables, with one antibiotic test per driving row. Required: patient/person ID, culture-order/specimen ID, organism, tested antibiotic and an AST interpretation column. Shared keys must connect related tables. Reshape wide Clinical antibiotic matrices before upload. Demographics, ward and histories are optional.
                        </>
                      ) : (
                        <>
                          <b>Expected for Surveillance:</b> Upload one CSV. Required: isolate/sample ID, organism, country, collection year/date and antibiotic susceptibility columns. Wide antibiotic columns and long antibiotic/result rows are supported. Missing individual interpretations remain missing; MIC alone is not an S/I/R result.
                        </>
                      )}
                    </Typography>
                    <Typography variant="caption" sx={{ display: 'block', color: '#94a3b8', lineHeight: 1.3 }}>
                      <b>Supported:</b> {selectedDomain === 'CLINICAL' ? 'one ZIP of CSV tables' : 'one CSV file'}.<br />
                      <b>Excluded:</b> Scanned image PDFs or unstructured narrative notes.
                    </Typography>
                  </Box>
                }
              >
                <IconButton size="small" sx={{ color: BRAND_PRIMARY }} aria-label="Dataset domain expectations and limitations">
                  <InfoOutlinedIcon fontSize="small" />
                </IconButton>
              </Tooltip>
            </Box>
            <Typography variant="body2" sx={{ color: BRAND_MUTED, mb: 2.5 }}>
              Target Domain: <b>{selectedDomain}</b>. Choose an approved domain template or let AI auto-detect and generate the mapper.
            </Typography>

            <Alert severity="info" sx={{ mb: 2 }}>
              {selectedDomain === 'CLINICAL'
                ? 'ZIP of CSV tables: patient ID, culture/order ID, organism, antibiotic and AST interpretation. Use one antibiotic test per driving row; reshape wide Clinical matrices first. Related tables need shared keys. Encounter IDs cannot replace patient IDs.'
                : 'One CSV: isolate/sample ID, organism, country, collection year/date and antibiotic susceptibility results.'}
            </Alert>

            {samplingError && <Alert severity="error" sx={{ mb: 2 }}>{samplingError}</Alert>}

            <input
              ref={fileInputRef}
              type="file"
              hidden
              aria-label="Dataset file"
              accept={selectedDomain === 'CLINICAL' ? '.zip,application/zip,application/x-zip-compressed' : '.csv,text/csv'}
              onChange={(event) => {
                const file = event.currentTarget.files?.[0];
                if (file) handleFileChosen(file);
                event.currentTarget.value = '';
              }}
            />

            {/* File Dropzone / Active File Card */}
            {!activeFile ? (
              <Paper
                component="button"
                type="button"
                aria-label="Select a dataset file"
                sx={{
                  width: '100%',
                  font: 'inherit',
                  p: 4,
                  border: '2px dashed #94a3b8',
                  borderRadius: '12px',
                  cursor: 'pointer',
                  backgroundColor: '#fcfcff',
                  textAlign: 'center',
                  mb: 3,
                  transition: 'all 0.2s ease',
                  '&:hover': { backgroundColor: 'rgba(80, 80, 129, 0.04)', borderColor: BRAND_PRIMARY },
                }}
                onClick={() => fileInputRef.current?.click()}
              >
                <CloudUploadIcon sx={{ fontSize: 48, color: BRAND_PRIMARY, mb: 1 }} />
                <Typography variant="subtitle1" fontWeight={600} sx={{ color: BRAND_DARK }}>
                  Click to select a dataset file
                </Typography>
                <Typography variant="caption" sx={{ color: BRAND_MUTED }}>
                  {selectedDomain === 'CLINICAL' ? 'One ZIP containing CSV tables.' : 'One CSV file.'} Max 2 GB.
                </Typography>
              </Paper>
            ) : (
              <Box
                sx={{
                  p: 2,
                  mb: 3,
                  backgroundColor: 'rgba(80, 80, 129, 0.04)',
                  borderRadius: '10px',
                  border: `1px solid rgba(80, 80, 129, 0.2)`,
                  display: 'flex',
                  alignItems: 'center',
                  justifyContent: 'space-between',
                }}
              >
                <Box sx={{ display: 'flex', alignItems: 'center', gap: 1.5 }}>
                  <CloudUploadIcon sx={{ color: BRAND_PRIMARY, fontSize: 32 }} />
                  <Box>
                    <Typography variant="subtitle2" fontWeight={700} sx={{ color: BRAND_DARK }}>
                      {activeFile.name}
                    </Typography>
                    <Typography variant="caption" sx={{ color: BRAND_MUTED }}>
                      Size: {(activeFile.size / 1024 / 1024).toFixed(2)} MB
                    </Typography>
                  </Box>
                </Box>
                <Button
                  size="small"
                  onClick={() => setActiveFile(null)}
                  sx={{ color: '#ef4444', textTransform: 'none' }}
                >
                  Change File
                </Button>
              </Box>
            )}

            {/* Template Selection Section */}
            <Typography variant="subtitle2" fontWeight={700} sx={{ color: BRAND_DARK, mb: 1.5, display: 'flex', alignItems: 'center', gap: 1 }}>
              <BookmarkBorderIcon sx={{ color: BRAND_PRIMARY, fontSize: 20 }} /> Ingestion Strategy & Saved Templates
            </Typography>

            <Box sx={{ display: 'flex', flexDirection: 'column', gap: 1.5 }}>
              {/* Option 1: AI Auto-Detect & Dynamic Mapping (Default) */}
              <Card
                sx={{
                  border: strategyMode === 'AUTO' ? `2px solid ${BRAND_PRIMARY}` : '1px solid #e2e8f0',
                  backgroundColor: strategyMode === 'AUTO' ? 'rgba(80, 80, 129, 0.05)' : '#ffffff',
                  borderRadius: '10px',
                  cursor: 'pointer',
                  transition: 'all 0.2s',
                  boxShadow: strategyMode === 'AUTO' ? '0 3px 12px rgba(80, 80, 129, 0.12)' : 'none',
                  '&:hover': { borderColor: BRAND_PRIMARY },
                }}
                onClick={() => {
                  setStrategyMode('AUTO');
                  setSelectedTemplateId('AUTO');
                }}
              >
                <CardContent sx={{ py: 1.8, px: 2.2, '&:last-child': { pb: 1.8 } }}>
                  <Box sx={{ display: 'flex', alignItems: 'flex-start', gap: 1.5 }}>
                    <Radio
                      checked={strategyMode === 'AUTO'}
                      onChange={() => {
                        setStrategyMode('AUTO');
                        setSelectedTemplateId('AUTO');
                      }}
                      size="small"
                      sx={{ color: BRAND_PRIMARY, '&.Mui-checked': { color: BRAND_PRIMARY }, p: 0.5 }}
                    />
                    <Box sx={{ flex: 1 }}>
                      <Box sx={{ display: 'flex', alignItems: 'center', gap: 1, mb: 0.4 }}>
                        <Typography variant="subtitle2" fontWeight={700} sx={{ color: BRAND_DARK }}>
                          AI Auto-Detect & Dynamic Mapping
                        </Typography>
                        <Chip
                          label="Default • Intelligent"
                          size="small"
                          sx={{ height: 20, fontSize: '0.68rem', backgroundColor: BRAND_PRIMARY, color: '#fff', fontWeight: 600 }}
                        />
                      </Box>
                      <Typography variant="caption" sx={{ color: BRAND_MUTED, display: 'block' }}>
                        Automatically detect columns and map data using AI.
                      </Typography>
                    </Box>
                  </Box>
                </CardContent>
              </Card>

              {/* Option 2: Select Pre-Approved Saved Template */}
              <Card
                sx={{
                  border: strategyMode === 'TEMPLATE' ? `2px solid ${BRAND_PRIMARY}` : '1px solid #e2e8f0',
                  backgroundColor: strategyMode === 'TEMPLATE' ? 'rgba(80, 80, 129, 0.05)' : '#ffffff',
                  borderRadius: '10px',
                  cursor: 'pointer',
                  transition: 'all 0.2s',
                  boxShadow: strategyMode === 'TEMPLATE' ? '0 3px 12px rgba(80, 80, 129, 0.12)' : 'none',
                  '&:hover': { borderColor: BRAND_PRIMARY },
                }}
                onClick={() => {
                  setStrategyMode('TEMPLATE');
                  if (domainTemplates.length > 0 && (selectedTemplateId === 'AUTO' || !domainTemplates.some((t) => t.templateId === selectedTemplateId))) {
                    setSelectedTemplateId(domainTemplates[0].templateId);
                  }
                }}
              >
                <CardContent sx={{ py: 1.8, px: 2.2, '&:last-child': { pb: 1.8 } }}>
                  <Box sx={{ display: 'flex', alignItems: 'flex-start', gap: 1.5 }}>
                    <Radio
                      checked={strategyMode === 'TEMPLATE'}
                      onChange={() => {
                        setStrategyMode('TEMPLATE');
                        if (domainTemplates.length > 0 && (selectedTemplateId === 'AUTO' || !domainTemplates.some((t) => t.templateId === selectedTemplateId))) {
                          setSelectedTemplateId(domainTemplates[0].templateId);
                        }
                      }}
                      size="small"
                      sx={{ color: BRAND_PRIMARY, '&.Mui-checked': { color: BRAND_PRIMARY }, p: 0.5 }}
                    />
                    <Box sx={{ flex: 1 }}>
                      <Box sx={{ display: 'flex', alignItems: 'center', gap: 1, mb: 0.4 }}>
                        <Typography variant="subtitle2" fontWeight={700} sx={{ color: BRAND_DARK }}>
                          Select Pre-Approved Saved Template
                        </Typography>
                        <Chip
                          label={`${domainTemplates.length} Available`}
                          size="small"
                          variant="outlined"
                          sx={{ height: 20, fontSize: '0.68rem', borderColor: BRAND_PRIMARY, color: BRAND_PRIMARY, fontWeight: 600 }}
                        />
                      </Box>
                      <Typography variant="caption" sx={{ color: BRAND_MUTED, display: 'block' }}>
                        Apply a pre-verified template for standard recurring schemas.
                      </Typography>
                    </Box>
                  </Box>
                </CardContent>
              </Card>

              {/* Sub-selection: Only show approved templates list when strategyMode === 'TEMPLATE' */}
              <Collapse in={strategyMode === 'TEMPLATE'}>
                <Box sx={{ pl: 2.5, pr: 1, py: 1.5, borderLeft: `3px solid ${BRAND_PRIMARY}`, ml: 2, mt: 0.5 }}>
                  <Typography variant="caption" fontWeight={700} sx={{ color: BRAND_DARK, display: 'block', mb: 1.2 }}>
                    Choose Approved Template for {selectedDomain}:
                  </Typography>
                  {loadingTemplates ? (
                    <Box sx={{ display: 'flex', alignItems: 'center', gap: 1, py: 1 }}>
                      <CircularProgress size={16} sx={{ color: BRAND_PRIMARY }} />
                      <Typography variant="caption" sx={{ color: BRAND_MUTED }}>Loading approved templates...</Typography>
                    </Box>
                  ) : domainTemplates.length === 0 ? (
                    <Alert severity="info" sx={{ py: 0.5, borderRadius: '8px', fontSize: '0.8rem' }}>
                      No approved templates found for domain <b>{selectedDomain}</b>. Please use AI Auto-Detect & Map, or configure an approved template in the Taxonomy &amp; Ingestion Hub.
                    </Alert>
                  ) : (
                    <RadioGroup
                      value={selectedTemplateId}
                      onChange={(e) => setSelectedTemplateId(e.target.value)}
                      sx={{ display: 'flex', flexDirection: 'column', gap: 1 }}
                    >
                      {domainTemplates.map((tmpl) => (
                        <Card
                          key={tmpl.templateId}
                          sx={{
                            border: selectedTemplateId === tmpl.templateId ? `2px solid ${BRAND_PRIMARY}` : '1px solid #e2e8f0',
                            backgroundColor: selectedTemplateId === tmpl.templateId ? 'rgba(80, 80, 129, 0.05)' : '#ffffff',
                            borderRadius: '8px',
                            cursor: 'pointer',
                          }}
                          onClick={() => setSelectedTemplateId(tmpl.templateId)}
                        >
                          <CardContent sx={{ py: 1.2, px: 2, '&:last-child': { pb: 1.2 } }}>
                            <FormControlLabel
                              value={tmpl.templateId}
                              control={<Radio size="small" sx={{ color: BRAND_PRIMARY, '&.Mui-checked': { color: BRAND_PRIMARY } }} />}
                              label={
                                <Box>
                                  <Box sx={{ display: 'flex', alignItems: 'center', gap: 1 }}>
                                    <Typography variant="subtitle2" fontWeight={700} sx={{ color: BRAND_DARK, fontSize: '0.85rem' }}>
                                      {tmpl.displayName}
                                    </Typography>
                                    <Chip label={tmpl.templateId} size="small" variant="outlined" sx={{ height: 18, fontSize: '0.65rem', borderColor: '#94a3b8', color: BRAND_DARK }} />
                                  </Box>
                                </Box>
                              }
                              sx={{ m: 0, width: '100%' }}
                            />
                          </CardContent>
                        </Card>
                      ))}
                    </RadioGroup>
                  )}
                </Box>
              </Collapse>
            </Box>
          </Box>
        )}


  </>);
}
