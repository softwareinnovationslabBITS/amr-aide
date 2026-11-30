// Author: vishrut.bhushan
// ML model upload configuration popup with name and type inputs

import React, { useEffect, useState } from 'react';
import {
  Alert,
  Box,
  Dialog,
  DialogTitle,
  DialogContent,
  DialogActions,
  Typography,
  TextField,
  FormControl,
  InputLabel,
  Select,
  MenuItem,
  Button,
} from '@mui/material';
import type { UploadType } from '../types/admin';
import './UploadPopup.css';

interface ModelUploadPopupProps {
  open: boolean;
  file: File | null;
  onClose: () => void;
  onConfirm: (modelName: string, modelType: UploadType) => void;
}

const MODEL_TYPES: UploadType[] = ['SURVEILLANCE', 'CLINICAL', 'GENOMIC'];

/** ML model upload popup with name and type configuration. */
const ModelUploadPopup: React.FC<ModelUploadPopupProps> = ({
  open,
  file,
  onClose,
  onConfirm,
}) => {
  const [modelName, setModelName] = useState('');
  const [modelType, setModelType] = useState<UploadType>('SURVEILLANCE');
  const [nameError, setNameError] = useState('');

  useEffect(() => {
    if (open) {
      const autoName = file ? file.name.replace(/\.pkl$/i, '') : '';
      setModelName(autoName);
      setModelType('SURVEILLANCE');
      setNameError('');
    }
  }, [open, file]);

  const handleConfirm = () => {
    if (!modelName.trim()) {
      setNameError('Model name is required');
      return;
    }
    onConfirm(modelName.trim(), modelType);
  };

  return (
    <Dialog
      open={open}
      onClose={onClose}
      aria-labelledby="model-upload-popup-title"
      fullWidth={false}
      maxWidth="xs"
      PaperProps={{ className: 'upload-popup-paper upload-popup-paper-compact' }}
    >
      <DialogTitle id="model-upload-popup-title" className="upload-popup-header">
        Configure Model Upload
      </DialogTitle>

      <DialogContent className="upload-popup-content">
        <Box className="upload-popup-file-meta">
          <Box className="upload-popup-file-row">
            <Typography variant="caption" className="upload-popup-file-label">File</Typography>
            <Typography variant="body2" className="upload-popup-file-value" title={file?.name ?? '-'}>
              {file?.name ?? '-'}
            </Typography>
          </Box>
        </Box>

        {nameError && (
          <Alert severity="error" sx={{ mt: 1, mb: 1 }}>
            {nameError}
          </Alert>
        )}

        <TextField
          label="Model Name"
          fullWidth
          value={modelName}
          onChange={(e) => { setModelName(e.target.value); setNameError(''); }}
          error={!!nameError}
          helperText={!nameError ? 'A human-readable name for this model' : ''}
          sx={{ mt: 2, mb: 2 }}
          inputProps={{ maxLength: 255 }}
          size="small"
        />

        <FormControl fullWidth sx={{ mb: 2 }}>
          <InputLabel id="model-type-label">Model Type</InputLabel>
          <Select
            labelId="model-type-label"
            value={modelType}
            label="Model Type"
            onChange={(e) => setModelType(e.target.value as UploadType)}
            size="small"
          >
            {MODEL_TYPES.map((t) => (
              <MenuItem key={t} value={t}>{t}</MenuItem>
            ))}
          </Select>
        </FormControl>

        <Typography className="upload-popup-note">
          All uploaded models start as <strong>inactive</strong>. Activate them from the grid once ready.
        </Typography>
      </DialogContent>

      <DialogActions className="upload-popup-actions">
        <Box sx={{ flex: 1 }} />
        <Button
          onClick={onClose}
          variant="outlined"
          className="upload-popup-btn upload-popup-btn-cancel"
        >
          Cancel
        </Button>
        <Button
          onClick={handleConfirm}
          variant="contained"
          className="upload-popup-btn upload-popup-btn-confirm"
        >
          Upload Model
        </Button>
      </DialogActions>
    </Dialog>
  );
};

export default ModelUploadPopup;

