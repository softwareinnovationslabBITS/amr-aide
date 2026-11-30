import { ScientificName } from '../common/ScientificName';
import React from 'react';
import { Box, Typography, Table, TableHead, TableRow, TableCell, TableBody, Chip, Paper, Tooltip } from '@mui/material';
import { BRAND_PRIMARY, BRAND_DARK, BRAND_MUTED } from './constants';
import type { DatasetUploadState } from './useDatasetUpload';

export function SurveillancePreviewTables(props: Pick<DatasetUploadState, 'selectedDomain' | 'previewTab' | 'setPreviewTab' | 'sampleResult' | 'isolateColumns' | 'astRows' | 'geneRows'>) {
  const { selectedDomain, previewTab, setPreviewTab, sampleResult, isolateColumns, astRows, geneRows } = props;
  return (<>
            {/* SURVEILLANCE DOMAIN TABLES (Target DB: surveillance_analytics) */}
            {selectedDomain !== 'CLINICAL' && (
              <>
                {/* TABLE 1: Canonical Isolates & Demographics Table */}
                {(previewTab === 'isolates' || previewTab === 'all') && (
                  <Box sx={{ mb: previewTab === 'all' ? 3 : 2 }}>
                    {previewTab === 'all' && (
                      <Typography variant="caption" fontWeight={700} sx={{ color: BRAND_DARK, display: 'block', mb: 0.8, textTransform: 'uppercase', letterSpacing: '0.5px' }}>
                        Table 1: isolate ({sampleResult.previewRows.length} records • Target: surveillance_analytics.isolate)
                      </Typography>
                    )}
                    <Paper
                      sx={{
                        maxHeight: previewTab === 'all' ? 280 : 380,
                        overflow: 'auto',
                        border: '1px solid #e2e8f0',
                        borderRadius: '8px',
                        boxShadow: 'none',
                        '&::-webkit-scrollbar': { width: 8, height: 8 },
                        '&::-webkit-scrollbar-thumb': { backgroundColor: 'rgba(80, 80, 129, 0.25)', borderRadius: 4 },
                      }}
                    >
                      <Table size="small" stickyHeader sx={{ minWidth: 800 }}>
                        <TableHead>
                          <TableRow>
                            <TableCell sx={{ fontWeight: 700, fontSize: '0.74rem', color: BRAND_DARK, backgroundColor: '#f1f5f9', py: 1, px: 1.2, width: 48, borderBottom: '2px solid rgba(80, 80, 129, 0.2)' }}>
                              #
                            </TableCell>
                            {isolateColumns.map((col) => {
                              let label = col;
                              if (col === '_resultsCount') label = 'AST Tests';
                              else if (col === '_genesCount') label = 'Genes';
                              else label = col.replace(/([A-Z])/g, ' $1').replace(/^./, (s) => s.toUpperCase());
                              return (
                                <TableCell key={col} sx={{ fontWeight: 700, fontSize: '0.74rem', color: BRAND_DARK, backgroundColor: '#f1f5f9', py: 1, px: 1.5, whiteSpace: 'nowrap', borderBottom: '2px solid rgba(80, 80, 129, 0.2)' }}>
                                  {label}
                                </TableCell>
                              );
                            })}
                          </TableRow>
                        </TableHead>
                        <TableBody>
                          {sampleResult.previewRows.map((row, rIdx) => (
                            <TableRow key={rIdx} hover sx={{ '&:nth-of-type(even)': { backgroundColor: '#fafafa' } }}>
                              <TableCell sx={{ fontSize: '0.72rem', py: 0.8, px: 1.2, color: BRAND_MUTED, fontWeight: 600 }}>
                                {rIdx + 1}
                              </TableCell>
                              {isolateColumns.map((col) => {
                                if (col === '_resultsCount') {
                                  const count = Array.isArray(row.results) ? row.results.length : 0;
                                  return (
                                    <TableCell key={col} sx={{ fontSize: '0.74rem', py: 0.8, px: 1.5, whiteSpace: 'nowrap' }}>
                                      <Tooltip title="Click to view full AST Results table">
                                        <Chip
                                          label={`${count} AST Tests`}
                                          size="small"
                                          onClick={() => setPreviewTab('ast')}
                                          sx={{ height: 20, fontSize: '0.68rem', backgroundColor: 'rgba(80, 80, 129, 0.1)', color: BRAND_PRIMARY, cursor: 'pointer', fontWeight: 600 }}
                                        />
                                      </Tooltip>
                                    </TableCell>
                                  );
                                }
                                if (col === '_genesCount') {
                                  const count = Array.isArray(row.genes) ? row.genes.length : 0;
                                  return (
                                    <TableCell key={col} sx={{ fontSize: '0.74rem', py: 0.8, px: 1.5, whiteSpace: 'nowrap' }}>
                                      <Tooltip title="Click to view Resistance Genes table">
                                        <Chip
                                          label={`${count} Genes`}
                                          size="small"
                                          onClick={() => setPreviewTab('genes')}
                                          sx={{ height: 20, fontSize: '0.68rem', backgroundColor: '#e0f2fe', color: '#0369a1', cursor: 'pointer', fontWeight: 600 }}
                                        />
                                      </Tooltip>
                                    </TableCell>
                                  );
                                }
                                const val = row[col];
                                let displayVal = '-';
                                if (val !== null && val !== undefined) {
                                  if (typeof val === 'object') {
                                    displayVal = JSON.stringify(val);
                                  } else {
                                    displayVal = String(val);
                                  }
                                }
                                return (
                                  <TableCell key={col} sx={{ fontSize: '0.74rem', py: 0.8, px: 1.5, color: '#334155', whiteSpace: 'nowrap' }}>
                                    {displayVal}
                                  </TableCell>
                                );
                              })}
                            </TableRow>
                          ))}
                        </TableBody>
                      </Table>
                    </Paper>
                  </Box>
                )}

                {/* TABLE 2: Antibiotic Susceptibility Tests (AST) Table */}
                {(previewTab === 'ast' || previewTab === 'all') && (
                  <Box sx={{ mb: previewTab === 'all' ? 3 : 2 }}>
                    {previewTab === 'all' && (
                      <Typography variant="caption" fontWeight={700} sx={{ color: BRAND_DARK, display: 'block', mb: 0.8, textTransform: 'uppercase', letterSpacing: '0.5px' }}>
                        Table 2: antibiotic_result ({astRows.length} tests • Target: surveillance_analytics.antibiotic_result)
                      </Typography>
                    )}
                    {astRows.length === 0 ? (
                      <Paper sx={{ p: 3, textAlign: 'center', border: '1px solid #e2e8f0', borderRadius: '8px', backgroundColor: '#fcfcff' }}>
                        <Typography variant="body2" sx={{ color: BRAND_MUTED }}>
                          No individual AST test results were found in this dataset sample.
                        </Typography>
                      </Paper>
                    ) : (
                      <Paper
                        sx={{
                          maxHeight: previewTab === 'all' ? 280 : 380,
                          overflow: 'auto',
                          border: '1px solid #e2e8f0',
                          borderRadius: '8px',
                          boxShadow: 'none',
                          '&::-webkit-scrollbar': { width: 8, height: 8 },
                          '&::-webkit-scrollbar-thumb': { backgroundColor: 'rgba(80, 80, 129, 0.25)', borderRadius: 4 },
                        }}
                      >
                        <Table size="small" stickyHeader sx={{ minWidth: 720 }}>
                          <TableHead>
                            <TableRow>
                              <TableCell sx={{ fontWeight: 700, fontSize: '0.74rem', color: BRAND_DARK, backgroundColor: '#f1f5f9', py: 1, px: 1.2, width: 48, borderBottom: '2px solid rgba(80, 80, 129, 0.2)' }}>
                                #
                              </TableCell>
                              <TableCell sx={{ fontWeight: 700, fontSize: '0.74rem', color: BRAND_DARK, backgroundColor: '#f1f5f9', py: 1, px: 1.5, whiteSpace: 'nowrap', borderBottom: '2px solid rgba(80, 80, 129, 0.2)' }}>
                                Isolate ID
                              </TableCell>
                              <TableCell sx={{ fontWeight: 700, fontSize: '0.74rem', color: BRAND_DARK, backgroundColor: '#f1f5f9', py: 1, px: 1.5, whiteSpace: 'nowrap', borderBottom: '2px solid rgba(80, 80, 129, 0.2)' }}>
                                Organism / Species
                              </TableCell>
                              <TableCell sx={{ fontWeight: 700, fontSize: '0.74rem', color: BRAND_DARK, backgroundColor: '#f1f5f9', py: 1, px: 1.5, whiteSpace: 'nowrap', borderBottom: '2px solid rgba(80, 80, 129, 0.2)' }}>
                                Antibiotic
                              </TableCell>
                              <TableCell sx={{ fontWeight: 700, fontSize: '0.74rem', color: BRAND_DARK, backgroundColor: '#f1f5f9', py: 1, px: 1.5, whiteSpace: 'nowrap', borderBottom: '2px solid rgba(80, 80, 129, 0.2)' }}>
                                MIC Value
                              </TableCell>
                              <TableCell sx={{ fontWeight: 700, fontSize: '0.74rem', color: BRAND_DARK, backgroundColor: '#f1f5f9', py: 1, px: 1.5, whiteSpace: 'nowrap', borderBottom: '2px solid rgba(80, 80, 129, 0.2)' }}>
                                Interpretation
                              </TableCell>
                              <TableCell sx={{ fontWeight: 700, fontSize: '0.74rem', color: BRAND_DARK, backgroundColor: '#f1f5f9', py: 1, px: 1.5, whiteSpace: 'nowrap', borderBottom: '2px solid rgba(80, 80, 129, 0.2)' }}>
                                Breakpoint
                              </TableCell>
                              <TableCell sx={{ fontWeight: 700, fontSize: '0.74rem', color: BRAND_DARK, backgroundColor: '#f1f5f9', py: 1, px: 1.5, whiteSpace: 'nowrap', borderBottom: '2px solid rgba(80, 80, 129, 0.2)' }}>
                                Country
                              </TableCell>
                              <TableCell sx={{ fontWeight: 700, fontSize: '0.74rem', color: BRAND_DARK, backgroundColor: '#f1f5f9', py: 1, px: 1.5, whiteSpace: 'nowrap', borderBottom: '2px solid rgba(80, 80, 129, 0.2)' }}>
                                Year
                              </TableCell>
                            </TableRow>
                          </TableHead>
                          <TableBody>
                            {astRows.map((ast, aIdx) => {
                              const cleanInterp = String(ast.interpretation || '').toUpperCase().trim();
                              let interpChip = <Chip label={ast.interpretation || '-'} size="small" sx={{ height: 20, fontSize: '0.68rem', backgroundColor: '#f1f5f9', color: '#475569' }} />;
                              if (cleanInterp === 'RESISTANT' || cleanInterp === 'R') {
                                interpChip = <Chip label="Resistant" size="small" sx={{ height: 20, fontSize: '0.68rem', backgroundColor: '#fee2e2', color: '#991b1b', fontWeight: 700 }} />;
                              } else if (cleanInterp === 'SUSCEPTIBLE' || cleanInterp === 'S') {
                                interpChip = <Chip label="Susceptible" size="small" sx={{ height: 20, fontSize: '0.68rem', backgroundColor: '#dcfce7', color: '#166534', fontWeight: 700 }} />;
                              } else if (cleanInterp === 'INTERMEDIATE' || cleanInterp === 'I') {
                                interpChip = <Chip label="Intermediate" size="small" sx={{ height: 20, fontSize: '0.68rem', backgroundColor: '#fef3c7', color: '#92400e', fontWeight: 700 }} />;
                              }

                              return (
                                <TableRow key={aIdx} hover sx={{ '&:nth-of-type(even)': { backgroundColor: '#fafafa' } }}>
                                  <TableCell sx={{ fontSize: '0.72rem', py: 0.7, px: 1.2, color: BRAND_MUTED, fontWeight: 600 }}>
                                    {ast.rowNum}
                                  </TableCell>
                                  <TableCell sx={{ fontSize: '0.74rem', py: 0.7, px: 1.5, fontWeight: 600, color: BRAND_DARK, whiteSpace: 'nowrap' }}>
                                    {ast.isolateId}
                                  </TableCell>
                                  <TableCell sx={{ fontSize: '0.74rem', py: 0.7, px: 1.5, color: '#334155', whiteSpace: 'nowrap' }}>
                                    {<ScientificName value={ast.organism} />}
                                  </TableCell>
                                  <TableCell sx={{ fontSize: '0.74rem', py: 0.7, px: 1.5, fontWeight: 600, color: BRAND_PRIMARY, whiteSpace: 'nowrap' }}>
                                    {ast.antibiotic}
                                  </TableCell>
                                  <TableCell sx={{ fontSize: '0.74rem', py: 0.7, px: 1.5, color: '#334155', fontFamily: 'monospace', whiteSpace: 'nowrap' }}>
                                    {ast.mic}
                                  </TableCell>
                                  <TableCell sx={{ fontSize: '0.74rem', py: 0.7, px: 1.5, whiteSpace: 'nowrap' }}>
                                    {interpChip}
                                  </TableCell>
                                  <TableCell sx={{ fontSize: '0.74rem', py: 0.7, px: 1.5, color: BRAND_MUTED, whiteSpace: 'nowrap' }}>
                                    {ast.breakpoint}
                                  </TableCell>
                                  <TableCell sx={{ fontSize: '0.74rem', py: 0.7, px: 1.5, color: '#334155', whiteSpace: 'nowrap' }}>
                                    {ast.country}
                                  </TableCell>
                                  <TableCell sx={{ fontSize: '0.74rem', py: 0.7, px: 1.5, color: '#334155', whiteSpace: 'nowrap' }}>
                                    {ast.year}
                                  </TableCell>
                                </TableRow>
                              );
                            })}
                          </TableBody>
                        </Table>
                      </Paper>
                    )}
                  </Box>
                )}

                {/* TABLE 3: Resistance Genes / Genomic Markers Table */}
                {(previewTab === 'genes' || previewTab === 'all') && (
                  <Box sx={{ mb: 2 }}>
                    {previewTab === 'all' && (
                      <Typography variant="caption" fontWeight={700} sx={{ color: BRAND_DARK, display: 'block', mb: 0.8, textTransform: 'uppercase', letterSpacing: '0.5px' }}>
                        Table 3: isolate_gene ({geneRows.length} markers • Target: surveillance_analytics.isolate_gene)
                      </Typography>
                    )}
                {geneRows.length === 0 ? (
                  <Paper sx={{ p: 3, textAlign: 'center', border: '1px solid #e2e8f0', borderRadius: '8px', backgroundColor: '#fcfcff' }}>
                    <Typography variant="body2" sx={{ color: BRAND_MUTED }}>
                      No genomic resistance markers detected in this dataset sample.
                    </Typography>
                  </Paper>
                ) : (
                  <Paper
                    sx={{
                      maxHeight: previewTab === 'all' ? 280 : 380,
                      overflow: 'auto',
                      border: '1px solid #e2e8f0',
                      borderRadius: '8px',
                      boxShadow: 'none',
                      '&::-webkit-scrollbar': { width: 8, height: 8 },
                      '&::-webkit-scrollbar-thumb': { backgroundColor: 'rgba(80, 80, 129, 0.25)', borderRadius: 4 },
                    }}
                  >
                    <Table size="small" stickyHeader sx={{ minWidth: 600 }}>
                      <TableHead>
                        <TableRow>
                          <TableCell sx={{ fontWeight: 700, fontSize: '0.74rem', color: BRAND_DARK, backgroundColor: '#f1f5f9', py: 1, px: 1.2, width: 48, borderBottom: '2px solid rgba(80, 80, 129, 0.2)' }}>
                            #
                          </TableCell>
                          <TableCell sx={{ fontWeight: 700, fontSize: '0.74rem', color: BRAND_DARK, backgroundColor: '#f1f5f9', py: 1, px: 1.5, whiteSpace: 'nowrap', borderBottom: '2px solid rgba(80, 80, 129, 0.2)' }}>
                            Isolate ID
                          </TableCell>
                          <TableCell sx={{ fontWeight: 700, fontSize: '0.74rem', color: BRAND_DARK, backgroundColor: '#f1f5f9', py: 1, px: 1.5, whiteSpace: 'nowrap', borderBottom: '2px solid rgba(80, 80, 129, 0.2)' }}>
                            Organism / Species
                          </TableCell>
                          <TableCell sx={{ fontWeight: 700, fontSize: '0.74rem', color: BRAND_DARK, backgroundColor: '#f1f5f9', py: 1, px: 1.5, whiteSpace: 'nowrap', borderBottom: '2px solid rgba(80, 80, 129, 0.2)' }}>
                            Gene / Allele
                          </TableCell>
                          <TableCell sx={{ fontWeight: 700, fontSize: '0.74rem', color: BRAND_DARK, backgroundColor: '#f1f5f9', py: 1, px: 1.5, whiteSpace: 'nowrap', borderBottom: '2px solid rgba(80, 80, 129, 0.2)' }}>
                            Class / Family
                          </TableCell>
                          <TableCell sx={{ fontWeight: 700, fontSize: '0.74rem', color: BRAND_DARK, backgroundColor: '#f1f5f9', py: 1, px: 1.5, whiteSpace: 'nowrap', borderBottom: '2px solid rgba(80, 80, 129, 0.2)' }}>
                            Status
                          </TableCell>
                        </TableRow>
                      </TableHead>
                      <TableBody>
                        {geneRows.map((gene, gIdx) => (
                          <TableRow key={gIdx} hover sx={{ '&:nth-of-type(even)': { backgroundColor: '#fafafa' } }}>
                            <TableCell sx={{ fontSize: '0.72rem', py: 0.7, px: 1.2, color: BRAND_MUTED, fontWeight: 600 }}>
                              {gene.rowNum}
                            </TableCell>
                            <TableCell sx={{ fontSize: '0.74rem', py: 0.7, px: 1.5, fontWeight: 600, color: BRAND_DARK, whiteSpace: 'nowrap' }}>
                              {gene.isolateId}
                            </TableCell>
                            <TableCell sx={{ fontSize: '0.74rem', py: 0.7, px: 1.5, color: '#334155', whiteSpace: 'nowrap' }}>
                              {<ScientificName value={gene.organism} />}
                            </TableCell>
                            <TableCell sx={{ fontSize: '0.74rem', py: 0.7, px: 1.5, fontWeight: 600, color: BRAND_PRIMARY, whiteSpace: 'nowrap' }}>
                              {gene.geneName}
                            </TableCell>
                            <TableCell sx={{ fontSize: '0.74rem', py: 0.7, px: 1.5, color: BRAND_MUTED, whiteSpace: 'nowrap' }}>
                              {gene.family}
                            </TableCell>
                            <TableCell sx={{ fontSize: '0.74rem', py: 0.7, px: 1.5, whiteSpace: 'nowrap' }}>
                              <Chip
                                label={gene.present}
                                size="small"
                                sx={{
                                  height: 20,
                                  fontSize: '0.68rem',
                                  fontWeight: 600,
                                  backgroundColor: gene.isPositive ? '#ede9fe' : '#f1f5f9',
                                  color: gene.isPositive ? '#6d28d9' : '#64748b',
                                }}
                              />
                            </TableCell>
                          </TableRow>
                        ))}
                      </TableBody>
                    </Table>
                  </Paper>
                )}
              </Box>
            )}
              </>
            )}


  </>);
}
