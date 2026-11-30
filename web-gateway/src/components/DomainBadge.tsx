import React from 'react';
import { Box, Typography } from '@mui/material';
import BiotechIcon from '@mui/icons-material/Biotech';
import LocalHospitalIcon from '@mui/icons-material/LocalHospital';
import HubIcon from '@mui/icons-material/Hub';

interface DomainBadgeProps {
  domain: string;
}

export const DomainBadge: React.FC<DomainBadgeProps> = ({ domain }) => {
  const d = (domain || '').toUpperCase();

  let icon = <BiotechIcon sx={{ fontSize: 13 }} />;
  let bg = 'linear-gradient(135deg, #505081 0%, #3a3a5f 100%)';

  if (d === 'CLINICAL') {
    icon = <LocalHospitalIcon sx={{ fontSize: 13 }} />;
    bg = 'linear-gradient(135deg, #0d7377 0%, #064e50 100%)';
  } else if (d === 'GENOMIC') {
    icon = <HubIcon sx={{ fontSize: 13 }} />;
    bg = 'linear-gradient(135deg, #7c3aed 0%, #5b21b6 100%)';
  }

  return (
    <Box
      sx={{
        display: 'inline-flex',
        alignItems: 'center',
        gap: 0.6,
        px: 1.2,
        py: 0.35,
        borderRadius: '999px',
        background: bg,
        color: '#ffffff',
        fontSize: '0.72rem',
        fontWeight: 700,
        letterSpacing: '0.04em',
        textTransform: 'uppercase',
      }}
    >
      {icon}
      <Typography component="span" sx={{ fontSize: 'inherit', fontWeight: 'inherit', lineHeight: 1 }}>
        {d}
      </Typography>
    </Box>
  );
};

export default DomainBadge;
