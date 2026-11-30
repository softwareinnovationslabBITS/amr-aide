import { ScientificName } from '../common/ScientificName';
import React from 'react';
import { Box, Typography, Table, TableHead, TableRow, TableCell, TableBody, Chip, Paper } from '@mui/material';
import { BRAND_PRIMARY, BRAND_DARK, BRAND_MUTED } from './constants';
import type { DatasetUploadState } from './useDatasetUpload';

export function ClinicalPreviewTables(props: Pick<DatasetUploadState, 'selectedDomain' | 'previewTab' | 'clinicalFactRows' | 'clinicalPatientRows' | 'clinicalOrganismRows' | 'clinicalAntibioticRows'>) {
  const { selectedDomain, previewTab, clinicalFactRows, clinicalPatientRows, clinicalOrganismRows, clinicalAntibioticRows } = props;
  return (<>
            {/* CLINICAL DOMAIN TABLES (Target DB: clinical_analytics) */}
            {selectedDomain === 'CLINICAL' && (
              <>
                {/* Table 1: fact_amr */}
                {(previewTab === 'fact_amr' || previewTab === 'all') && (
                  <Box sx={{ mb: previewTab === 'all' ? 3 : 2 }}>
                    {previewTab === 'all' && (
                      <Typography variant="caption" fontWeight={700} sx={{ color: BRAND_DARK, display: 'block', mb: 0.8, textTransform: 'uppercase', letterSpacing: '0.5px' }}>
                        Table 1: fact_amr ({clinicalFactRows.length} records • Target: clinical_analytics.fact_amr)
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
                      <Table size="small" stickyHeader sx={{ minWidth: 900 }}>
                        <TableHead>
                          <TableRow>
                            <TableCell sx={{ fontWeight: 700, fontSize: '0.74rem', color: BRAND_DARK, backgroundColor: '#f1f5f9', py: 1, px: 1.2, width: 48 }}>#</TableCell>
                            <TableCell sx={{ fontWeight: 700, fontSize: '0.74rem', color: BRAND_DARK, backgroundColor: '#f1f5f9', py: 1, px: 1.5, whiteSpace: 'nowrap' }}>Culture Order ID</TableCell>
                            <TableCell sx={{ fontWeight: 700, fontSize: '0.74rem', color: BRAND_DARK, backgroundColor: '#f1f5f9', py: 1, px: 1.5, whiteSpace: 'nowrap' }}>Patient ID</TableCell>
                            <TableCell sx={{ fontWeight: 700, fontSize: '0.74rem', color: BRAND_DARK, backgroundColor: '#f1f5f9', py: 1, px: 1.5, whiteSpace: 'nowrap' }}>Organism</TableCell>
                            <TableCell sx={{ fontWeight: 700, fontSize: '0.74rem', color: BRAND_DARK, backgroundColor: '#f1f5f9', py: 1, px: 1.5, whiteSpace: 'nowrap' }}>Antibiotic</TableCell>
                            <TableCell sx={{ fontWeight: 700, fontSize: '0.74rem', color: BRAND_DARK, backgroundColor: '#f1f5f9', py: 1, px: 1.5, whiteSpace: 'nowrap' }}>Susceptibility</TableCell>
                            <TableCell sx={{ fontWeight: 700, fontSize: '0.74rem', color: BRAND_DARK, backgroundColor: '#f1f5f9', py: 1, px: 1.5, whiteSpace: 'nowrap' }}>Ward</TableCell>
                            <TableCell sx={{ fontWeight: 700, fontSize: '0.74rem', color: BRAND_DARK, backgroundColor: '#f1f5f9', py: 1, px: 1.5, whiteSpace: 'nowrap' }}>Site</TableCell>
                            <TableCell sx={{ fontWeight: 700, fontSize: '0.74rem', color: BRAND_DARK, backgroundColor: '#f1f5f9', py: 1, px: 1.5, whiteSpace: 'nowrap' }}>Days to Culture</TableCell>
                            <TableCell sx={{ fontWeight: 700, fontSize: '0.74rem', color: BRAND_DARK, backgroundColor: '#f1f5f9', py: 1, px: 1.5, whiteSpace: 'nowrap' }}>Class Exposure</TableCell>
                            <TableCell sx={{ fontWeight: 700, fontSize: '0.74rem', color: BRAND_DARK, backgroundColor: '#f1f5f9', py: 1, px: 1.5, whiteSpace: 'nowrap' }}>Prior Same-Genus Infection</TableCell>
                          </TableRow>
                        </TableHead>
                        <TableBody>
                          {clinicalFactRows.map((fact, fIdx) => {
                            const cleanInterp = String(fact.susceptibility || '').toUpperCase().trim();
                            let interpChip = <Chip label={fact.susceptibility || '-'} size="small" sx={{ height: 20, fontSize: '0.68rem', backgroundColor: '#f1f5f9', color: '#475569' }} />;
                            if (cleanInterp === 'RESISTANT' || cleanInterp === 'R') {
                              interpChip = <Chip label="Resistant" size="small" sx={{ height: 20, fontSize: '0.68rem', backgroundColor: '#fee2e2', color: '#991b1b', fontWeight: 700 }} />;
                            } else if (cleanInterp === 'SUSCEPTIBLE' || cleanInterp === 'S') {
                              interpChip = <Chip label="Susceptible" size="small" sx={{ height: 20, fontSize: '0.68rem', backgroundColor: '#dcfce7', color: '#166534', fontWeight: 700 }} />;
                            } else if (cleanInterp === 'INTERMEDIATE' || cleanInterp === 'I') {
                              interpChip = <Chip label="Intermediate" size="small" sx={{ height: 20, fontSize: '0.68rem', backgroundColor: '#fef3c7', color: '#92400e', fontWeight: 700 }} />;
                            }
                            return (
                              <TableRow key={fIdx} hover sx={{ '&:nth-of-type(even)': { backgroundColor: '#fafafa' } }}>
                                <TableCell sx={{ fontSize: '0.72rem', py: 0.7, px: 1.2, color: BRAND_MUTED, fontWeight: 600 }}>{fact.rowNum}</TableCell>
                                <TableCell sx={{ fontSize: '0.74rem', py: 0.7, px: 1.5, fontWeight: 600, color: BRAND_DARK, whiteSpace: 'nowrap' }}>{fact.cultureOrderId}</TableCell>
                                <TableCell sx={{ fontSize: '0.74rem', py: 0.7, px: 1.5, color: '#334155', whiteSpace: 'nowrap' }}>{fact.patientId}</TableCell>
                                <TableCell sx={{ fontSize: '0.74rem', py: 0.7, px: 1.5, color: '#334155', whiteSpace: 'nowrap' }}>{<ScientificName value={fact.organism} />}</TableCell>
                                <TableCell sx={{ fontSize: '0.74rem', py: 0.7, px: 1.5, fontWeight: 600, color: BRAND_PRIMARY, whiteSpace: 'nowrap' }}>{fact.antibiotic}</TableCell>
                                <TableCell sx={{ fontSize: '0.74rem', py: 0.7, px: 1.5, whiteSpace: 'nowrap' }}>{interpChip}</TableCell>
                                <TableCell sx={{ fontSize: '0.74rem', py: 0.7, px: 1.5, whiteSpace: 'nowrap' }}>
                                  <Chip label={fact.ward} size="small" sx={{ height: 20, fontSize: '0.68rem', backgroundColor: 'rgba(80, 80, 129, 0.08)', color: BRAND_DARK, fontWeight: 600 }} />
                                </TableCell>
                                <TableCell sx={{ fontSize: '0.74rem', py: 0.7, px: 1.5, color: '#64748b', whiteSpace: 'nowrap' }}>{fact.site}</TableCell>
                                <TableCell sx={{ fontSize: '0.74rem', py: 0.7, px: 1.5, color: '#64748b', whiteSpace: 'nowrap' }}>{fact.resistantTimeToCulture}</TableCell>
                                <TableCell sx={{ fontSize: '0.74rem', py: 0.7, px: 1.5, color: '#64748b', whiteSpace: 'nowrap' }}>
                                  {fact.hadSameClassExposure === 'Yes' ? `Yes (${fact.minDaysSameClass}d)` : fact.hadSameClassExposure}
                                </TableCell>
                                <TableCell sx={{ fontSize: '0.74rem', py: 0.7, px: 1.5, color: '#64748b', whiteSpace: 'nowrap' }}>{fact.hadPriorSameOrganism}</TableCell>
                              </TableRow>
                            );
                          })}
                        </TableBody>
                      </Table>
                    </Paper>
                  </Box>
                )}

                {/* Table 2: dim_patient */}
                {(previewTab === 'dim_patient' || previewTab === 'all') && (
                  <Box sx={{ mb: previewTab === 'all' ? 3 : 2 }}>
                    {previewTab === 'all' && (
                      <Typography variant="caption" fontWeight={700} sx={{ color: BRAND_DARK, display: 'block', mb: 0.8, textTransform: 'uppercase', letterSpacing: '0.5px' }}>
                        Table 2: dim_patient ({clinicalPatientRows.length} unique patients • Target: clinical_analytics.dim_patient)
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
                      <Table size="small" stickyHeader sx={{ minWidth: 600 }}>
                        <TableHead>
                          <TableRow>
                            <TableCell sx={{ fontWeight: 700, fontSize: '0.74rem', color: BRAND_DARK, backgroundColor: '#f1f5f9', py: 1, px: 1.2, width: 48 }}>#</TableCell>
                            <TableCell sx={{ fontWeight: 700, fontSize: '0.74rem', color: BRAND_DARK, backgroundColor: '#f1f5f9', py: 1, px: 1.5, whiteSpace: 'nowrap' }}>Patient ID</TableCell>
                            <TableCell sx={{ fontWeight: 700, fontSize: '0.74rem', color: BRAND_DARK, backgroundColor: '#f1f5f9', py: 1, px: 1.5, whiteSpace: 'nowrap' }}>Age / Age Group</TableCell>
                            <TableCell sx={{ fontWeight: 700, fontSize: '0.74rem', color: BRAND_DARK, backgroundColor: '#f1f5f9', py: 1, px: 1.5, whiteSpace: 'nowrap' }}>Gender</TableCell>
                            <TableCell sx={{ fontWeight: 700, fontSize: '0.74rem', color: BRAND_DARK, backgroundColor: '#f1f5f9', py: 1, px: 1.5, whiteSpace: 'nowrap' }}>Encounter Records</TableCell>
                          </TableRow>
                        </TableHead>
                        <TableBody>
                          {clinicalPatientRows.map((patient, pIdx) => (
                            <TableRow key={pIdx} hover sx={{ '&:nth-of-type(even)': { backgroundColor: '#fafafa' } }}>
                              <TableCell sx={{ fontSize: '0.72rem', py: 0.7, px: 1.2, color: BRAND_MUTED, fontWeight: 600 }}>{patient.rowNum}</TableCell>
                              <TableCell sx={{ fontSize: '0.74rem', py: 0.7, px: 1.5, fontWeight: 600, color: BRAND_DARK, whiteSpace: 'nowrap' }}>{patient.patientId}</TableCell>
                              <TableCell sx={{ fontSize: '0.74rem', py: 0.7, px: 1.5, color: '#334155', whiteSpace: 'nowrap' }}>{patient.age}</TableCell>
                              <TableCell sx={{ fontSize: '0.74rem', py: 0.7, px: 1.5, color: '#334155', whiteSpace: 'nowrap' }}>{patient.gender}</TableCell>
                              <TableCell sx={{ fontSize: '0.74rem', py: 0.7, px: 1.5, whiteSpace: 'nowrap' }}>
                                <Chip label={`${patient.count} cultures`} size="small" sx={{ height: 20, fontSize: '0.68rem', backgroundColor: 'rgba(80, 80, 129, 0.08)', color: BRAND_PRIMARY, fontWeight: 600 }} />
                              </TableCell>
                            </TableRow>
                          ))}
                        </TableBody>
                      </Table>
                    </Paper>
                  </Box>
                )}

                {/* Table 3: dim_organism */}
                {(previewTab === 'dim_organism' || previewTab === 'all') && (
                  <Box sx={{ mb: previewTab === 'all' ? 3 : 2 }}>
                    {previewTab === 'all' && (
                      <Typography variant="caption" fontWeight={700} sx={{ color: BRAND_DARK, display: 'block', mb: 0.8, textTransform: 'uppercase', letterSpacing: '0.5px' }}>
                        Table 3: dim_organism ({clinicalOrganismRows.length} unique organisms • Target: clinical_analytics.dim_organism)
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
                      <Table size="small" stickyHeader sx={{ minWidth: 650 }}>
                        <TableHead>
                          <TableRow>
                            <TableCell sx={{ fontWeight: 700, fontSize: '0.74rem', color: BRAND_DARK, backgroundColor: '#f1f5f9', py: 1, px: 1.2, width: 48 }}>#</TableCell>
                            <TableCell sx={{ fontWeight: 700, fontSize: '0.74rem', color: BRAND_DARK, backgroundColor: '#f1f5f9', py: 1, px: 1.5, whiteSpace: 'nowrap' }}>Organism Name</TableCell>
                            <TableCell sx={{ fontWeight: 700, fontSize: '0.74rem', color: BRAND_DARK, backgroundColor: '#f1f5f9', py: 1, px: 1.5, whiteSpace: 'nowrap' }}>Species</TableCell>
                            <TableCell sx={{ fontWeight: 700, fontSize: '0.74rem', color: BRAND_DARK, backgroundColor: '#f1f5f9', py: 1, px: 1.5, whiteSpace: 'nowrap' }}>Genus</TableCell>
                            <TableCell sx={{ fontWeight: 700, fontSize: '0.74rem', color: BRAND_DARK, backgroundColor: '#f1f5f9', py: 1, px: 1.5, whiteSpace: 'nowrap' }}>Family</TableCell>
                            <TableCell sx={{ fontWeight: 700, fontSize: '0.74rem', color: BRAND_DARK, backgroundColor: '#f1f5f9', py: 1, px: 1.5, whiteSpace: 'nowrap' }}>Total Occurrences</TableCell>
                          </TableRow>
                        </TableHead>
                        <TableBody>
                          {clinicalOrganismRows.map((org, oIdx) => (
                            <TableRow key={oIdx} hover sx={{ '&:nth-of-type(even)': { backgroundColor: '#fafafa' } }}>
                              <TableCell sx={{ fontSize: '0.72rem', py: 0.7, px: 1.2, color: BRAND_MUTED, fontWeight: 600 }}>{org.rowNum}</TableCell>
                              <TableCell sx={{ fontSize: '0.74rem', py: 0.7, px: 1.5, fontWeight: 600, color: BRAND_DARK, whiteSpace: 'nowrap' }}>{<ScientificName value={org.organism} />}</TableCell>
                              <TableCell sx={{ fontSize: '0.74rem', py: 0.7, px: 1.5, color: '#334155', whiteSpace: 'nowrap' }}>{<ScientificName value={org.species} />}</TableCell>
                              <TableCell sx={{ fontSize: '0.74rem', py: 0.7, px: 1.5, color: '#334155', whiteSpace: 'nowrap' }}>{<ScientificName value={org.genus} />}</TableCell>
                              <TableCell sx={{ fontSize: '0.74rem', py: 0.7, px: 1.5, color: '#64748b', whiteSpace: 'nowrap' }}>{org.family}</TableCell>
                              <TableCell sx={{ fontSize: '0.74rem', py: 0.7, px: 1.5, whiteSpace: 'nowrap' }}>
                                <Chip label={`${org.count} tests`} size="small" sx={{ height: 20, fontSize: '0.68rem', backgroundColor: '#e0f2fe', color: '#0369a1', fontWeight: 600 }} />
                              </TableCell>
                            </TableRow>
                          ))}
                        </TableBody>
                      </Table>
                    </Paper>
                  </Box>
                )}

                {/* Table 4: dim_antibiotic */}
                {(previewTab === 'dim_antibiotic' || previewTab === 'all') && (
                  <Box sx={{ mb: previewTab === 'all' ? 3 : 2 }}>
                    {previewTab === 'all' && (
                      <Typography variant="caption" fontWeight={700} sx={{ color: BRAND_DARK, display: 'block', mb: 0.8, textTransform: 'uppercase', letterSpacing: '0.5px' }}>
                        Table 4: dim_antibiotic ({clinicalAntibioticRows.length} unique antibiotics • Target: clinical_analytics.dim_antibiotic)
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
                      <Table size="small" stickyHeader sx={{ minWidth: 650 }}>
                        <TableHead>
                          <TableRow>
                            <TableCell sx={{ fontWeight: 700, fontSize: '0.74rem', color: BRAND_DARK, backgroundColor: '#f1f5f9', py: 1, px: 1.2, width: 48 }}>#</TableCell>
                            <TableCell sx={{ fontWeight: 700, fontSize: '0.74rem', color: BRAND_DARK, backgroundColor: '#f1f5f9', py: 1, px: 1.5, whiteSpace: 'nowrap' }}>Antibiotic Name</TableCell>
                            <TableCell sx={{ fontWeight: 700, fontSize: '0.74rem', color: BRAND_DARK, backgroundColor: '#f1f5f9', py: 1, px: 1.5, whiteSpace: 'nowrap' }}>Antibiotic Class</TableCell>
                            <TableCell sx={{ fontWeight: 700, fontSize: '0.74rem', color: BRAND_DARK, backgroundColor: '#f1f5f9', py: 1, px: 1.5, whiteSpace: 'nowrap' }}>WHO AWaRe Classification</TableCell>
                            <TableCell sx={{ fontWeight: 700, fontSize: '0.74rem', color: BRAND_DARK, backgroundColor: '#f1f5f9', py: 1, px: 1.5, whiteSpace: 'nowrap' }}>Total Tests</TableCell>
                          </TableRow>
                        </TableHead>
                        <TableBody>
                          {clinicalAntibioticRows.map((abx, aIdx) => (
                            <TableRow key={aIdx} hover sx={{ '&:nth-of-type(even)': { backgroundColor: '#fafafa' } }}>
                              <TableCell sx={{ fontSize: '0.72rem', py: 0.7, px: 1.2, color: BRAND_MUTED, fontWeight: 600 }}>{abx.rowNum}</TableCell>
                              <TableCell sx={{ fontSize: '0.74rem', py: 0.7, px: 1.5, fontWeight: 600, color: BRAND_PRIMARY, whiteSpace: 'nowrap' }}>{abx.antibiotic}</TableCell>
                              <TableCell sx={{ fontSize: '0.74rem', py: 0.7, px: 1.5, color: '#334155', whiteSpace: 'nowrap' }}>{abx.antibioticClass}</TableCell>
                              <TableCell sx={{ fontSize: '0.74rem', py: 0.7, px: 1.5, whiteSpace: 'nowrap' }}>
                                <Chip label={abx.awareClassification} size="small" sx={{ height: 20, fontSize: '0.68rem', backgroundColor: '#fef3c7', color: '#92400e', fontWeight: 600 }} />
                              </TableCell>
                              <TableCell sx={{ fontSize: '0.74rem', py: 0.7, px: 1.5, whiteSpace: 'nowrap' }}>
                                <Chip label={`${abx.count} tests`} size="small" sx={{ height: 20, fontSize: '0.68rem', backgroundColor: 'rgba(80, 80, 129, 0.08)', color: BRAND_DARK, fontWeight: 600 }} />
                              </TableCell>
                            </TableRow>
                          ))}
                        </TableBody>
                      </Table>
                    </Paper>
                  </Box>
                )}
              </>
            )}


  </>);
}
