import React from 'react';
import { Box, Typography, Card, CardContent } from '@mui/material';
import CloudUploadIcon from '@mui/icons-material/CloudUpload';
import LocalHospitalIcon from '@mui/icons-material/LocalHospital';
import BiotechIcon from '@mui/icons-material/Biotech';
import { BRAND_PRIMARY, BRAND_DARK, BRAND_MUTED } from './constants';
import type { DatasetUploadState } from './useDatasetUpload';

export function UploadDomainStep(props: Pick<DatasetUploadState, 'step' | 'selectedDomain' | 'setSelectedDomain' | 'activeFile'>) {
  const { step, selectedDomain, setSelectedDomain, activeFile } = props;
  return (<>
        {step === 1 && (
          <Box>
            <Typography variant="subtitle1" fontWeight={700} sx={{ color: BRAND_DARK, mb: 0.5 }}>
              Step 1: Select Target Analytical Domain
            </Typography>
            <Typography variant="body2" sx={{ color: BRAND_MUTED, mb: 3 }}>
              Select where this dataset will be stored and visualized. Ingestion automatically transforms the data into the golden canonical schema for this domain.
            </Typography>

            <Box sx={{ display: 'grid', gridTemplateColumns: { xs: '1fr', sm: '1fr 1fr' }, gap: 2 }}>
              {/* Surveillance Card */}
              <Card
                sx={{
                  cursor: 'pointer',
                  border: selectedDomain === 'SURVEILLANCE' ? `2px solid ${BRAND_PRIMARY}` : '1px solid #e2e8f0',
                  backgroundColor: selectedDomain === 'SURVEILLANCE' ? 'rgba(80, 80, 129, 0.05)' : '#ffffff',
                  borderRadius: '12px',
                  transition: 'all 0.2s',
                  boxShadow: selectedDomain === 'SURVEILLANCE' ? '0 4px 16px rgba(80, 80, 129, 0.15)' : 'none',
                  '&:hover': { borderColor: BRAND_PRIMARY, transform: 'translateY(-2px)' },
                }}
                onClick={() => setSelectedDomain('SURVEILLANCE')}
              >
                <CardContent sx={{ textAlign: 'center', p: 3 }}>
                  <BiotechIcon sx={{ fontSize: 42, color: BRAND_PRIMARY, mb: 1.5 }} />
                  <Typography variant="subtitle1" fontWeight={700} sx={{ color: BRAND_DARK, mb: 0.5 }}>
                    Surveillance
                  </Typography>
                  <Typography variant="body2" sx={{ color: BRAND_MUTED, fontSize: '0.85rem' }}>
                    One CSV containing isolate information and antibiotic susceptibility results.
                  </Typography>
                </CardContent>
              </Card>

              {/* Clinical Card */}
              <Card
                sx={{
                  cursor: 'pointer',
                  border: selectedDomain === 'CLINICAL' ? `2px solid ${BRAND_PRIMARY}` : '1px solid #e2e8f0',
                  backgroundColor: selectedDomain === 'CLINICAL' ? 'rgba(80, 80, 129, 0.05)' : '#ffffff',
                  borderRadius: '12px',
                  transition: 'all 0.2s',
                  boxShadow: selectedDomain === 'CLINICAL' ? '0 4px 16px rgba(80, 80, 129, 0.15)' : 'none',
                  '&:hover': { borderColor: BRAND_PRIMARY, transform: 'translateY(-2px)' },
                }}
                onClick={() => setSelectedDomain('CLINICAL')}
              >
                <CardContent sx={{ textAlign: 'center', p: 3 }}>
                  <LocalHospitalIcon sx={{ fontSize: 42, color: BRAND_PRIMARY, mb: 1.5 }} />
                  <Typography variant="subtitle1" fontWeight={700} sx={{ color: BRAND_DARK, mb: 0.5 }}>
                    Clinical
                  </Typography>
                  <Typography variant="body2" sx={{ color: BRAND_MUTED, fontSize: '0.85rem' }}>
                    One ZIP of CSV tables containing clinical observations and linked patient/order information.
                  </Typography>
                </CardContent>
              </Card>


            </Box>

            {activeFile && (
              <Box
                sx={{
                  mt: 3,
                  p: 2,
                  backgroundColor: '#f8fafc',
                  borderRadius: '10px',
                  display: 'flex',
                  alignItems: 'center',
                  gap: 1.5,
                  border: '1px solid #e2e8f0',
                }}
              >
                <CloudUploadIcon sx={{ color: BRAND_PRIMARY }} />
                <Typography variant="body2" sx={{ color: BRAND_DARK }}>
                  Pre-selected File: <b>{activeFile.name}</b> ({(activeFile.size / 1024 / 1024).toFixed(2)} MB)
                </Typography>
              </Box>
            )}
          </Box>
        )}


  </>);
}
