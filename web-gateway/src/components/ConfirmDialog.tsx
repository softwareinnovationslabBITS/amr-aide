// Author: vishrut.bhushan
// Reusable confirmation dialog with configurable actions and theme

import React from 'react';
import {
  Box,
  Dialog,
  DialogTitle,
  DialogContent,
  DialogContentText,
  DialogActions,
  Button,
  CircularProgress,
} from '@mui/material';
import './UploadPopup.css';
import './ConfirmDialog.css';

interface ConfirmDialogProps {
  open: boolean;
  title: string;
  message: React.ReactNode;
  onConfirm: () => void;
  onCancel: () => void;
  isLoading?: boolean;
  confirmButtonColor?: 'inherit' | 'primary' | 'secondary' | 'error' | 'warning' | 'info' | 'success';
  confirmButtonText?: string;
  cancelButtonText?: string;
}

/** Reusable confirmation dialog with configurable actions. */
const ConfirmDialog: React.FC<ConfirmDialogProps> = ({
  open,
  title,
  message,
  onConfirm,
  onCancel,
  isLoading = false,
  confirmButtonColor = 'primary',
  confirmButtonText = 'Confirm',
  cancelButtonText = 'Cancel',
}) => {
  const confirmButtonStyles =
    confirmButtonColor === 'error'
      ? {
          backgroundColor: '#b42318',
          borderColor: '#b42318',
          '&:hover': { backgroundColor: '#912018' },
        }
      : confirmButtonColor === 'warning'
        ? {
            backgroundColor: '#b54708',
            borderColor: '#b54708',
            '&:hover': { backgroundColor: '#93370d' },
          }
        : {
            backgroundColor: '#505081',
            borderColor: '#505081',
            '&:hover': { backgroundColor: '#3d3d63' },
          };

  return (
    <Dialog
      open={open}
      onClose={onCancel}
      aria-labelledby="confirm-dialog-title"
      aria-describedby="confirm-dialog-description"
      PaperProps={{ className: 'upload-popup-paper upload-popup-paper-compact confirm-dialog-paper' }}
      fullWidth={false}
      maxWidth="xs"
    >
      <DialogTitle id="confirm-dialog-title" className="upload-popup-header confirm-dialog-title">
        {title}
      </DialogTitle>
      <DialogContent className="upload-popup-content confirm-dialog-content">
        <DialogContentText id="confirm-dialog-description" className="confirm-dialog-message">
          {message}
        </DialogContentText>
      </DialogContent>
      <DialogActions className="upload-popup-actions confirm-dialog-actions">
        <Box sx={{ flex: 1 }} />
        <Button
          onClick={onCancel}
          disabled={isLoading}
          variant="outlined"
          className="upload-popup-btn upload-popup-btn-cancel"
        >
          {cancelButtonText}
        </Button>
        <Button
          onClick={onConfirm}
          disabled={isLoading}
          variant="contained"
          className="upload-popup-btn"
          sx={confirmButtonStyles}
        >
          {isLoading ? <CircularProgress size={16} color="inherit" /> : confirmButtonText}
        </Button>
      </DialogActions>
    </Dialog>
  );
};

export default ConfirmDialog;
