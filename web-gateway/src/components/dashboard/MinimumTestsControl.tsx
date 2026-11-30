import React from 'react';
import { FormControl, InputLabel, MenuItem, Select } from '@mui/material';

type Props = { value: number; onChange: (value: number) => void; label?: string };
const OPTIONS = [1, 5, 10, 25, 50, 100, 500, 1000, 5000, 10000];

export default function MinimumTestsControl({ value, onChange, label = 'Minimum tests' }: Props) {
  const id = React.useId();
  return <FormControl size="small" sx={{ minWidth: 150, ml: 'auto', '& .MuiOutlinedInput-root': { backgroundColor: '#fff', color: '#272757', fontSize: '0.82rem' }, '& .MuiInputLabel-root': { color: '#505081' }, '& .MuiOutlinedInput-notchedOutline': { borderColor: '#dfe0eb' }, '& .Mui-focused .MuiOutlinedInput-notchedOutline': { borderColor: '#505081' } }}>
    <InputLabel id={id}>{label}</InputLabel>
    <Select labelId={id} label={label} value={value}
      onChange={event => onChange(Number(event.target.value))}>
      {OPTIONS.map(count => <MenuItem key={count} value={count}>{count.toLocaleString()}+</MenuItem>)}
    </Select>
  </FormControl>;
}
