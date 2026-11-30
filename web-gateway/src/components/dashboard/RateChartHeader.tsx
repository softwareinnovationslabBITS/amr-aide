import React from 'react';
import { Box } from '@mui/material';
import MinimumTestsControl from './MinimumTestsControl';

type Props = { title: string; titleClassName: string; minimum: number; onMinimumChange: (value: number) => void; minimumLabel?: string };

export default function RateChartHeader({ title, titleClassName, minimum, onMinimumChange, minimumLabel }: Props) {
  return <Box className="rate-chart-header" sx={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', flexWrap: 'wrap', gap: 2, mb: 2 }}>
    <h3 className={titleClassName} style={{ margin: 0, flex: '1 1 160px' }}>{title}</h3>
    <MinimumTestsControl value={minimum} onChange={onMinimumChange} label={minimumLabel} />
  </Box>;
}
