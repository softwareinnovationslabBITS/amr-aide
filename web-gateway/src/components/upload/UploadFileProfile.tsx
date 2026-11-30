import React from 'react';
import { Button, Box, Typography, Card, CardContent, Table, TableHead, TableRow, TableCell, TableBody, Chip, Collapse } from '@mui/material';
import ExpandMoreIcon from '@mui/icons-material/ExpandMore';
import ExpandLessIcon from '@mui/icons-material/ExpandLess';
import { BRAND_DARK, BRAND_MUTED } from './constants';
import type { DatasetUploadState } from './useDatasetUpload';

export function UploadFileProfile(props: Pick<DatasetUploadState, 'activeFile' | 'sampleResult' | 'showProfileStats' | 'setShowProfileStats'>) {
  const { activeFile, sampleResult, showProfileStats, setShowProfileStats } = props;
  return (<>
            {/* Dataset Profile & Column Statistics Card */}
            {sampleResult.fileProfile && (
              <Card
                sx={{
                  mb: 2,
                  border: '1px solid #e2e8f0',
                  borderRadius: '10px',
                  backgroundColor: '#f8fafc',
                }}
              >
                <CardContent sx={{ p: 2, '&:last-child': { pb: 2 } }}>
                  <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: 1 }}>
                    <Box sx={{ display: 'flex', alignItems: 'center', gap: 2, flexWrap: 'wrap' }}>
                      <Box>
                        <Typography variant="caption" sx={{ color: BRAND_MUTED, display: 'block', fontWeight: 600 }}>
                          {sampleResult.fileProfile.sampled ? 'TOTAL SOURCE ROWS (NOT ESTIMATED)' : 'TOTAL ROWS'}
                        </Typography>
                        <Typography variant="subtitle2" fontWeight={700} sx={{ color: BRAND_DARK }}>
                          {sampleResult.fileProfile.multiFileZip && sampleResult.fileProfile.totalRows === 0
                            ? 'Not estimated'
                            : sampleResult.fileProfile.totalRows.toLocaleString()}
                        </Typography>
                      </Box>
                      {sampleResult.fileProfile.multiFileZip && (
                        <Box sx={{ borderLeft: '1px solid #cbd5e1', pl: 2 }}>
                          <Typography variant="caption" sx={{ color: BRAND_MUTED, display: 'block', fontWeight: 600 }}>
                            PREVIEW BUNDLES
                          </Typography>
                          <Typography variant="subtitle2" fontWeight={700} sx={{ color: BRAND_DARK }}>
                            {sampleResult.fileProfile.previewRowsCount ?? sampleResult.fileProfile.sampleRows.length}
                          </Typography>
                        </Box>
                      )}
                      <Box sx={{ borderLeft: '1px solid #cbd5e1', pl: 2 }}>
                        <Typography variant="caption" sx={{ color: BRAND_MUTED, display: 'block', fontWeight: 600 }}>
                          COLUMNS
                        </Typography>
                        <Typography variant="subtitle2" fontWeight={700} sx={{ color: BRAND_DARK }}>
                          {sampleResult.fileProfile.columnCount}
                        </Typography>
                      </Box>
                      <Box sx={{ borderLeft: '1px solid #cbd5e1', pl: 2 }}>
                        <Typography variant="caption" sx={{ color: BRAND_MUTED, display: 'block', fontWeight: 600 }}>
                          FILE SIZE
                        </Typography>
                        <Typography variant="subtitle2" fontWeight={700} sx={{ color: BRAND_DARK }}>
                          {(sampleResult.fileProfile.fileSizeBytes / 1024 / 1024).toFixed(2)} MB
                        </Typography>
                      </Box>
                      <Box sx={{ borderLeft: '1px solid #cbd5e1', pl: 2 }}>
                        <Typography variant="caption" sx={{ color: BRAND_MUTED, display: 'block', fontWeight: 600 }}>
                          FORMAT
                        </Typography>
                        <Typography variant="subtitle2" fontWeight={700} sx={{ color: BRAND_DARK }}>
                          {(sampleResult.fileName || activeFile?.name || '').split('.').pop()?.toUpperCase() || 'DATASET'}
                        </Typography>
                      </Box>
                    </Box>

                    <Button
                      size="small"
                      variant="outlined"
                      onClick={() => setShowProfileStats((prev) => !prev)}
                      endIcon={showProfileStats ? <ExpandLessIcon /> : <ExpandMoreIcon />}
                      sx={{
                        textTransform: 'none',
                        fontSize: '0.78rem',
                        borderColor: '#cbd5e1',
                        color: BRAND_DARK,
                      }}
                    >
                      {showProfileStats ? 'Hide Column Statistics' : `Inspect Column Statistics (${sampleResult.fileProfile.columnCount})`}
                    </Button>
                  </Box>

                  <Collapse in={showProfileStats}>
                    <Box sx={{ mt: 2, maxHeight: 260, overflowY: 'auto', border: '1px solid #e2e8f0', borderRadius: '8px', backgroundColor: '#ffffff' }}>
                      <Table size="small" stickyHeader>
                        <TableHead>
                          <TableRow>
                            <TableCell sx={{ fontWeight: 700, fontSize: '0.75rem', backgroundColor: '#f1f5f9' }}>Column</TableCell>
                            <TableCell sx={{ fontWeight: 700, fontSize: '0.75rem', backgroundColor: '#f1f5f9' }}>Inferred Type</TableCell>
                            <TableCell sx={{ fontWeight: 700, fontSize: '0.75rem', backgroundColor: '#f1f5f9' }}>Nulls (%)</TableCell>
                            <TableCell sx={{ fontWeight: 700, fontSize: '0.75rem', backgroundColor: '#f1f5f9' }}>Min / Max</TableCell>
                            <TableCell sx={{ fontWeight: 700, fontSize: '0.75rem', backgroundColor: '#f1f5f9' }}>Distinct Count</TableCell>
                            <TableCell sx={{ fontWeight: 700, fontSize: '0.75rem', backgroundColor: '#f1f5f9' }}>Sample Values</TableCell>
                          </TableRow>
                        </TableHead>
                        <TableBody>
                          {(sampleResult.fileProfile.columns || []).map((col) => (
                            <TableRow key={col.name} hover>
                              <TableCell sx={{ fontSize: '0.75rem', fontWeight: 600, color: BRAND_DARK }}>{col.name}</TableCell>
                              <TableCell sx={{ fontSize: '0.72rem' }}>
                                <Chip label={col.inferredType} size="small" sx={{ height: 18, fontSize: '0.65rem' }} />
                              </TableCell>
                              <TableCell sx={{ fontSize: '0.72rem' }}>
                                {col.nullCount.toLocaleString()} ({col.nullPercentage.toFixed(1)}%)
                              </TableCell>
                              <TableCell sx={{ fontSize: '0.72rem', color: '#64748b' }}>
                                {col.min != null || col.max != null ? `${col.min ?? '-'} to ${col.max ?? '-'}` : '-'}
                              </TableCell>
                              <TableCell sx={{ fontSize: '0.72rem' }}>{col.distinctCount}</TableCell>
                              <TableCell sx={{ fontSize: '0.72rem', maxWidth: 220, overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>
                                {col.sampleDistinctValues && col.sampleDistinctValues.length > 0
                                  ? col.sampleDistinctValues.slice(0, 5).join(', ')
                                  : '-'}
                              </TableCell>
                            </TableRow>
                          ))}
                        </TableBody>
                      </Table>
                    </Box>
                  </Collapse>
                </CardContent>
              </Card>
            )}


  </>);
}
