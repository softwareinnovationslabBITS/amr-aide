// Author: vishrut.bhushan
// Admin Broadcast Page for sending announcements to registered platform users

import React, { useState } from 'react';
import { useNavigate, Link } from 'react-router-dom';
import {
  Box,
  Button,
  CircularProgress,
  TextField,
  Typography,
  Paper,
  Alert,
  Checkbox,
  FormControlLabel,
  Divider,
} from '@mui/material';
import SendIcon from '@mui/icons-material/Send';
import ArrowBackIcon from '@mui/icons-material/ArrowBack';

import { authService } from '../../../services/authService';
import { ROUTES } from '../../../config/routes';
import useNotification from '../../../hooks/useNotification';
import '../../../styles/admin/AdminPage.css';

/** Admin page to compose and dispatch broadcast email notifications to users. */
const AdminBroadcastPage: React.FC = () => {
  const navigate = useNavigate();
  const { success: notifySuccess, error: notifyError } = useNotification();

  const [subject, setSubject] = useState('');
  const [message, setMessage] = useState('');
  const [includeAdmins, setIncludeAdmins] = useState(false);
  const [isSending, setIsSending] = useState(false);
  const [resultAlert, setResultAlert] = useState<{ type: 'success' | 'error'; message: string } | null>(null);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!subject.trim() || !message.trim()) {
      notifyError('Please provide both subject and message content.');
      return;
    }

    setIsSending(true);
    setResultAlert(null);

    try {
      const response = await authService.broadcastAnnouncement({
        subject: subject.trim(),
        message: message.trim(),
        includeAdmins,
      });

      const successMsg = `Announcement dispatched successfully! (${response.recipientCount || 0} recipient(s))`;
      setResultAlert({ type: 'success', message: successMsg });
      notifySuccess(successMsg);
      setSubject('');
      setMessage('');
    } catch (err: any) {
      const errorMsg = err.message || 'Failed to dispatch broadcast email.';
      setResultAlert({ type: 'error', message: errorMsg });
      notifyError(errorMsg);
    } finally {
      setIsSending(false);
    }
  };

  return (
    <div className="admin-container">
      <div className="admin-content" style={{ maxWidth: '850px' }}>
        <Box mb={2}>
          <Button
            component={Link}
            to={ROUTES.ADMIN}
            startIcon={<ArrowBackIcon />}
            sx={{
              color: '#505081',
              textTransform: 'none',
              fontWeight: 600,
              '&:hover': { background: 'rgba(80, 80, 129, 0.08)', color: '#272757' },
            }}
          >
            Back to Admin Panel
          </Button>
        </Box>

        <h1 className="admin-title">
          User Broadcast & Announcements
        </h1>
        <p className="admin-subtitle">
          Dispatch email announcements to registered platform users via the notification service.
        </p>

        {resultAlert && (
          <Box mb={3}>
            <Alert severity={resultAlert.type} onClose={() => setResultAlert(null)}>
              {resultAlert.message}
            </Alert>
          </Box>
        )}

        <Paper elevation={2} sx={{ p: 4, borderRadius: '12px', background: '#ffffff', border: '1px solid #e2e8f0' }}>
          <form onSubmit={handleSubmit}>
            <Box mb={3}>
              <TextField
                label="Email Subject"
                placeholder="e.g. Scheduled System Maintenance on Sunday"
                fullWidth
                required
                value={subject}
                onChange={(e) => setSubject(e.target.value)}
                disabled={isSending}
                variant="outlined"
                sx={{
                  '& .MuiOutlinedInput-root.Mui-focused .MuiOutlinedInput-notchedOutline': {
                    borderColor: '#505081',
                  },
                  '& .MuiInputLabel-root.Mui-focused': {
                    color: '#505081',
                  },
                }}
              />
            </Box>

            <Box mb={3}>
              <TextField
                label="Announcement Message"
                placeholder="Write the announcement body here. It will be formatted into a branded notification template..."
                fullWidth
                required
                multiline
                rows={8}
                value={message}
                onChange={(e) => setMessage(e.target.value)}
                disabled={isSending}
                variant="outlined"
                helperText="Plain text will be preserved with proper paragraphing in the HTML email."
                sx={{
                  '& .MuiOutlinedInput-root.Mui-focused .MuiOutlinedInput-notchedOutline': {
                    borderColor: '#505081',
                  },
                  '& .MuiInputLabel-root.Mui-focused': {
                    color: '#505081',
                  },
                }}
              />
            </Box>

            <Box mb={3} sx={{ p: 2, background: '#f8fafc', borderRadius: '8px', border: '1px solid #e2e8f0' }}>
              <FormControlLabel
                control={
                  <Checkbox
                    checked={includeAdmins}
                    onChange={(e) => setIncludeAdmins(e.target.checked)}
                    disabled={isSending}
                    sx={{ color: '#505081', '&.Mui-checked': { color: '#505081' } }}
                  />
                }
                label={
                  <Typography variant="body2" sx={{ fontWeight: 600, color: '#1e293b' }}>
                    Include Administrators in Broadcast
                  </Typography>
                }
              />
              <Typography variant="caption" sx={{ display: 'block', color: '#64748b', mt: 0.5 }}>
                When unchecked, the broadcast email is sent only to standard users.
              </Typography>
            </Box>



            <Divider sx={{ my: 2.5 }} />

            <Box sx={{ display: 'flex', justifyContent: 'flex-end', gap: 2, alignItems: 'center' }}>
              <Button
                variant="outlined"
                onClick={() => navigate(ROUTES.ADMIN)}
                disabled={isSending}
                sx={{
                  textTransform: 'none',
                  color: '#505081',
                  borderColor: '#cbd5e1',
                  '&:hover': { borderColor: '#505081', background: '#f8f8fc' },
                }}
              >
                Cancel
              </Button>
              <Button
                type="submit"
                variant="contained"
                disabled={isSending || !subject.trim() || !message.trim()}
                startIcon={isSending ? <CircularProgress size={20} color="inherit" /> : <SendIcon />}
                sx={{
                  textTransform: 'none',
                  px: 4,
                  py: 1.2,
                  fontWeight: 600,
                  fontSize: '0.95rem',
                  background: '#505081',
                  '&:hover': { background: '#3f3f6d' },
                  '&.Mui-disabled': { background: '#e2e8f0', color: '#94a3b8' },
                }}
              >
                {isSending ? 'Sending Announcement...' : 'Send Announcement'}
              </Button>
            </Box>
          </form>
        </Paper>
      </div>
    </div>
  );
};

export default AdminBroadcastPage;

