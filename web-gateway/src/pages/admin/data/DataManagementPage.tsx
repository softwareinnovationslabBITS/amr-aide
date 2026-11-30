/**
 * Dataset upload management with drag-drop upload, live SSE progress tracking,
 * and parser configuration handoff from popup.
 *
 * @author vishrut.bhushan
 * @author rashi.mishra
 */

import React, { useEffect, useMemo, useRef, useState } from 'react';
import { useDispatch, useSelector } from 'react-redux';
import {
  Box,
  Button,
  CircularProgress,
  Tooltip,
} from '@mui/material';
import CloudUploadIcon from '@mui/icons-material/CloudUpload';
import PauseCircleOutlineIcon from '@mui/icons-material/PauseCircleOutline';
import PlayCircleOutlineIcon from '@mui/icons-material/PlayCircleOutline';
import CancelOutlinedIcon from '@mui/icons-material/CancelOutlined';
import DeleteSweepIcon from '@mui/icons-material/DeleteSweep';
import ToggleOnIcon from '@mui/icons-material/ToggleOn';
import ToggleOffIcon from '@mui/icons-material/ToggleOff';
import DataGrid, { DataGridAction, DataGridColumn } from '../../../components/DataGrid';
import DatasetUploadPopup from '../../../components/DatasetUploadPopup';
import { MAX_UPLOAD_BYTES } from '../../../components/upload/constants';
import ConfirmDialog from '../../../components/ConfirmDialog';
import {
  controlDatasetRequest,
  fetchDatasetUploadsRequest,
} from '../../../store/slices/admin/datasetUploadSlice';
import { RootState, AppDispatch } from '../../../store';
import type { DatasetUpload, JobProgress } from '../../../types/admin';
import { jobProgressSse } from '../../../services/jobProgressSse';
import '../../../styles/admin/AdminPage.css';

const formatDate = (value: string) =>
  new Date(value).toLocaleString('en-US', {
    year: 'numeric',
    month: 'short',
    day: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
  });

const isSupportedUploadFile = (fileName: string) => {
  const normalized = fileName.toLowerCase();
  return (
    normalized.endsWith('.csv') || normalized.endsWith('.zip')
  );
};

// Paused jobs remain live until resumed or cancelled.
const ACTIVE_UPLOAD_STATUSES: DatasetUpload['status'][] = ['Queued', 'Unzipping', 'Running', 'Refreshing', 'Paused'];
const isActiveUploadStatus = (status: DatasetUpload['status']) => ACTIVE_UPLOAD_STATUSES.includes(status);

// Isolates frequent progress updates to a small component subtree.
interface ProgressCellProps {
  jobId: string;
  initialProgress: JobProgress;
  updatersRef: React.MutableRefObject<Map<string, (p: JobProgress) => void>>;
}

const mergeProgress = (current: JobProgress, incoming: JobProgress): JobProgress => {
  const processedRows = Math.max(current.processedRows, incoming.processedRows);
  const mappedRows = Math.max(current.mappedRows, incoming.mappedRows);
  const failedRows = Math.max(current.failedRows, incoming.failedRows);
  const rejectedRows = Math.max(current.rejectedRows, incoming.rejectedRows);
  const discardedRows = Math.max(current.discardedRows, incoming.discardedRows);
  const totalRows = (incoming.totalRows && incoming.totalRows > 0) ? incoming.totalRows : current.totalRows;
  const isFinished = ['Processed', 'PartiallyProcessed', 'Failed', 'Cancelled'].includes(incoming.status);
  const computedPercent = (totalRows > 0) ? Math.min(100, (processedRows / totalRows) * 100) : incoming.completion;
  const completion = isFinished ? 100 : Math.max(current.completion, computedPercent);

  return {
    ...incoming,
    processedRows,
    mappedRows,
    failedRows,
    rejectedRows,
    discardedRows,
    totalRows,
    completion,
  };
};

const ProgressCell: React.FC<ProgressCellProps> = React.memo(({ jobId, initialProgress, updatersRef }) => {
  const [progress, setProgress] = useState<JobProgress>(initialProgress);

  useEffect(() => {
    setProgress((current) => {
      if (initialProgress.completion >= current.completion) {
        return initialProgress;
      }
      return current;
    });
  }, [initialProgress]);

  useEffect(() => {
    const updaterMap = updatersRef.current;
    updaterMap.set(jobId, (incoming) => {
      setProgress((current) => mergeProgress(current, incoming));
    });
    return () => { updaterMap.delete(jobId); };
  }, [jobId, updatersRef]);

  const completion = progress.completion;
  const tooltipContent = (
    <Box sx={{ fontSize: '0.78rem', lineHeight: 1.8 }}>
      <div><strong>Input rows:</strong> {progress.processedRows.toLocaleString()} / {progress.totalRows.toLocaleString()}</div>
      <div><strong>Mapped outputs:</strong> {progress.mappedRows.toLocaleString()}</div>
      <div><strong>Rejected:</strong> {progress.rejectedRows.toLocaleString()}</div>
      <div><strong>Discarded:</strong> {progress.discardedRows.toLocaleString()}</div>
      <div><strong>Mapping failures:</strong> {progress.failedRows.toLocaleString()}</div>
      <div><strong>Completion:</strong> {completion.toFixed(1)}%</div>
    </Box>
  );

  return (
    <Tooltip
      title={tooltipContent}
      arrow
      placement="top"
      componentsProps={{
        tooltip: {
          sx: {
            bgcolor: '#272757',
            color: '#fff',
            borderRadius: '8px',
            padding: '10px 14px',
            boxShadow: '0 6px 20px rgba(39,39,87,0.4)',
            borderLeft: '3px solid #8686AC',
            '& .MuiTooltip-arrow': { color: '#272757' },
          },
        },
      }}
    >
      <Box sx={{ display: 'inline-flex', alignItems: 'center', gap: 1, cursor: 'default' }}>
        <Box sx={{ position: 'relative', display: 'inline-flex' }}>
          <CircularProgress
            variant="determinate"
            value={100}
            size={28}
            thickness={4}
            sx={{ color: '#e0e0e0' }}
          />
          <CircularProgress
            variant="determinate"
            value={Math.min(100, completion)}
            size={28}
            thickness={4}
            sx={{ color: '#0f9d58', position: 'absolute', left: 0 }}
          />
        </Box>
        <span style={{ color: '#0f9d58', fontSize: '0.75rem', fontWeight: 600 }}>
          {completion.toFixed(0)}%
        </span>
      </Box>
    </Tooltip>
  );
});

/** Dataset upload management with drag-drop upload and live SSE progress. */
const DataManagementPage: React.FC = () => {
  const dispatch = useDispatch<AppDispatch>();
  const { uploads, isLoading, isUploading, pendingControls } = useSelector((state: RootState) => state.datasetUploads);

  const [isDragging, setIsDragging] = useState(false);
  const [popupOpen, setPopupOpen] = useState(false);
  const [pendingFile, setPendingFile] = useState<File | null>(null);
  const [fileValidationError, setFileValidationError] = useState<string>('');
  const [pendingCancelJobId, setPendingCancelJobId] = useState<string | null>(null);
  const [pendingDeleteJobId, setPendingDeleteJobId] = useState<string | null>(null);
  /** Map of jobId → unsubscribe function for active SSE subscriptions. */
  const sseSubscriptionsRef = useRef<Map<string, () => void>>(new Map());
  /** Tracks last SSE status per job to avoid repeated REST refresh calls. */
  const sseLastStatusRef = useRef<Map<string, string>>(new Map());
  /** Map of jobId -> ProgressCell setState. SSE updates call this directly so only that cell re-renders. */
  const progressUpdatersRef = useRef<Map<string, (p: JobProgress) => void>>(new Map());
  /** Guards against dispatching overlapping upload-list refresh calls from multiple triggers. */
  const fetchInFlightRef = useRef(false);
  const lastRefreshAtRef = useRef(0);

  const requestUploadsRefresh = React.useCallback((minIntervalMs = 0) => {
    const now = Date.now();
    if (fetchInFlightRef.current) {
      return;
    }
    if (minIntervalMs > 0 && now - lastRefreshAtRef.current < minIntervalMs) {
      return;
    }
    lastRefreshAtRef.current = now;
    dispatch(fetchDatasetUploadsRequest());
  }, [dispatch]);

  useEffect(() => {
    fetchInFlightRef.current = isLoading;
  }, [isLoading]);

  // Initial fetch on mount.
  useEffect(() => {
    requestUploadsRefresh();
  }, [requestUploadsRefresh]);

  // Open/close SSE subscriptions in sync with active jobs in the uploads list.
  useEffect(() => {
    const activeIds = new Set(
      uploads
        .filter((u) => isActiveUploadStatus(u.status))
        .map((u) => u.id),
    );

    // Close subscriptions for jobs no longer active.
    for (const [jobId, unsubscribe] of sseSubscriptionsRef.current) {
      if (!activeIds.has(jobId)) {
        unsubscribe();
        sseSubscriptionsRef.current.delete(jobId);
        sseLastStatusRef.current.delete(jobId);
      }
    }

    // Open subscriptions for newly active jobs.
    for (const job of uploads.filter((u) => isActiveUploadStatus(u.status))) {
      if (!sseSubscriptionsRef.current.has(job.id)) {
        sseLastStatusRef.current.set(job.id, job.status);
        const unsubscribe = jobProgressSse.subscribe(job.id, (progress) => {
          progressUpdatersRef.current.get(job.id)?.(progress);

          const previousStatus = sseLastStatusRef.current.get(job.id);
          sseLastStatusRef.current.set(job.id, progress.status);

          // Refresh only when status changes so we avoid repeated REST refresh calls.
          if (previousStatus !== progress.status) {
            requestUploadsRefresh(400);
          }
        });
        sseSubscriptionsRef.current.set(job.id, unsubscribe);
      }
    }
  }, [uploads, requestUploadsRefresh]);

  // Disconnect all SSE subscriptions on unmount.
  useEffect(() => {
    const activeSubscriptions = sseSubscriptionsRef.current;
    const statusTracker = sseLastStatusRef.current;
    return () => {
      for (const unsubscribe of activeSubscriptions.values()) unsubscribe();
      statusTracker.clear();
    };
  }, []);

  const columns = useMemo<DataGridColumn<DatasetUpload>[]>(
    () => [
      { id: 'fileName', label: 'File Name', width: '26%' },
      {
        id: 'type',
        label: 'Type',
        width: '10%',
        render: (value: string) => {
          if (value === 'SURVEILLANCE') return 'Surveillance';
          if (value === 'CLINICAL') return 'Clinical';
          if (value === 'GENOMIC') return 'Genomic';
          return value;
        },
      },
      {
        id: 'fileType',
        label: 'Extension',
        width: '10%',
        render: (_v: string, row: DatasetUpload) => {
          const parts = row.fileName?.split('.');
          return parts && parts.length > 1 ? `.${parts[parts.length - 1].toLowerCase()}` : '';
        },
      },
      { id: 'uploadUser', label: 'Upload User', width: '14%' },
      {
        id: 'uploadDate',
        label: 'Uploaded At',
        width: '16%',
        render: (value: string) => formatDate(value),
      },
      {
        id: 'updatedDate',
        label: 'Last Updated',
        width: '16%',
        render: (_value: string, row: DatasetUpload) => {
          const source = row.lastUpdatedDate || row.updatedDate;
          return source ? formatDate(source) : '-';
        },
      },
      {
        id: 'status',
        label: 'Progress',
        width: '20%',
        render: (_value: string, row: DatasetUpload) => {
          if (row.status === 'Unzipping' || row.status === 'Running' || row.status === 'Refreshing' || row.status === 'Paused') {
            const safeCompletion = Number.isFinite(Number(row.completion)) ? Number(row.completion) : 0;
            const baselineProgress: JobProgress = {
              status: row.status,
              processedRows: row.processedRows ?? 0,
              mappedRows: row.mappedRows ?? 0,
              failedRows: row.failedRows ?? 0,
              rejectedRows: row.rejectedRows ?? 0,
              discardedRows: row.discardedRows ?? 0,
              totalRows: row.totalRows ?? 0,
              completion: safeCompletion,
            };
            return <ProgressCell jobId={row.id} initialProgress={baselineProgress} updatersRef={progressUpdatersRef} />;
          }
          const hasMetrics = typeof row.processedRows === 'number'
            && typeof row.failedRows === 'number'
            && typeof row.totalRows === 'number';

          const metricsText = hasMetrics
            ? [
                `Input: ${(row.processedRows ?? 0).toLocaleString()} / ${(row.totalRows ?? 0).toLocaleString()}`,
                `Mapped: ${(row.mappedRows ?? 0).toLocaleString()}`,
                `Published: ${(row.publishedRows ?? 0).toLocaleString()}`,
                `Inserted: ${(row.insertedRows ?? 0).toLocaleString()}`,
                `Duplicates: ${(row.duplicateRows ?? 0).toLocaleString()}`,
                `Rejected: ${(row.rejectedRows ?? 0).toLocaleString()}`,
                `Discarded: ${(row.discardedRows ?? 0).toLocaleString()}`,
                `Mapping failures: ${(row.failedRows ?? 0).toLocaleString()}`,
                `Delivery failures: ${(row.deliveryFailedRows ?? 0).toLocaleString()}`,
              ].join(' | ')
            : null;

          const chipLabel = row.status === 'Failed' && (row.failedRows ?? 0) > 0
            ? `Failed (${row.failedRows})`
            : row.status === 'PartiallyProcessed' ? 'Partially Processed' : row.status;

          return (
            <Tooltip title={metricsText ?? row.status} arrow placement="top">
              <span className={`upload-status-chip status-chip-${row.status.toLowerCase()}`}>
                {chipLabel}
              </span>
            </Tooltip>
          );
        },
      },
      {
        id: 'isActive',
        label: 'Active',
        width: '10%',
        render: (value: boolean, row: DatasetUpload) => {
          if (row.status === 'Deleted' || (row.status !== 'Processed' && row.status !== 'PartiallyProcessed')) {
            return (
              <span className="upload-status-chip status-chip-inactive">
                Inactive
              </span>
            );
          }
          return (
            <span className={`upload-status-chip ${value ? 'status-chip-active' : 'status-chip-inactive'}`}>
              {value ? 'Active' : 'Inactive'}
            </span>
          );
        },
      },
    ],
    [],
  );

  const getUploadActions = (row: DatasetUpload): DataGridAction[] => {
    if (row.status === 'Deleted') {
      return [];
    }
    const pendingAction = pendingControls[row.id];
    const isControlPending = Boolean(pendingAction);
    const isGenomic = row.type === 'GENOMIC';
    const canToggleActivation = !isGenomic && (row.status === 'Processed' || row.status === 'PartiallyProcessed');
    const activationAction: DataGridAction | null = canToggleActivation
      ? {
        label: row.isActive ? 'Deactivate' : 'Activate',
        onClick: () => dispatch(controlDatasetRequest({
          jobId: row.id,
          action: row.isActive ? 'deactivate' : 'activate',
        })),
        color: row.isActive ? 'warning' : 'success',
        icon: row.isActive ? <ToggleOffIcon fontSize="small" /> : <ToggleOnIcon fontSize="small" />,
        disabled: isControlPending,
      }
      : null;

    if (isGenomic) {
      return [];
    }

    if (row.status === 'Unzipping' || row.status === 'Running') {
      return [
        {
          label: pendingAction === 'pause' ? 'Pausing...' : 'Pause',
          onClick: () => dispatch(controlDatasetRequest({ jobId: row.id, action: 'pause' })),
          color: 'warning',
          icon: <PauseCircleOutlineIcon fontSize="small" />,
          disabled: isControlPending,
        },
        {
          label: pendingAction === 'cancel' ? 'Cancelling...' : 'Cancel',
          onClick: () => setPendingCancelJobId(row.id),
          color: 'error',
          icon: <CancelOutlinedIcon fontSize="small" />,
          disabled: isControlPending,
        },
      ];
    }

    if (row.status === 'Paused') {
      return [
        {
          label: pendingAction === 'resume' ? 'Resuming...' : 'Resume',
          onClick: () => dispatch(controlDatasetRequest({ jobId: row.id, action: 'resume' })),
          color: 'success',
          icon: <PlayCircleOutlineIcon fontSize="small" />,
          disabled: isControlPending,
        },
        {
          label: pendingAction === 'cancel' ? 'Cancelling...' : 'Cancel',
          onClick: () => setPendingCancelJobId(row.id),
          color: 'error',
          icon: <CancelOutlinedIcon fontSize="small" />,
          disabled: isControlPending,
        },
      ];
    }

    if (row.status === 'Queued') {
      return [
        {
          label: pendingAction === 'cancel' ? 'Cancelling...' : 'Cancel',
          onClick: () => setPendingCancelJobId(row.id),
          color: 'error',
          icon: <CancelOutlinedIcon fontSize="small" />,
          disabled: isControlPending,
        },
      ];
    }

    if (row.status === 'Processed' || row.status === 'PartiallyProcessed' || row.status === 'Cancelled' || row.status === 'Failed') {
      return [
        ...(activationAction ? [activationAction] : []),
        {
          label: pendingAction === 'delete' ? 'Deleting...' : 'Delete',
          onClick: () => setPendingDeleteJobId(row.id),
          color: 'error',
          icon: <DeleteSweepIcon fontSize="small" />,
          disabled: isControlPending,
        },
      ];
    }

    return [];
  };

  const openUploadPopup = () => {
    setPendingFile(null);
    setFileValidationError('');
    setPopupOpen(true);
  };

  const handleFileSelection = (file: File) => {
    if (!isSupportedUploadFile(file.name)) {
      setFileValidationError('Use one CSV for Surveillance or one ZIP of CSV tables for Clinical.');
      return;
    }
    if (file.size > MAX_UPLOAD_BYTES) {
      setFileValidationError('File is too large. Maximum allowed size is 2 GB.');
      return;
    }
    setFileValidationError('');
    setPendingFile(file);
    setPopupOpen(true);
  };

  const handleDrop = (event: React.DragEvent<HTMLDivElement>) => {
    event.preventDefault();
    setIsDragging(false);
    const file = event.dataTransfer.files?.[0];
    if (file) handleFileSelection(file);
  };

  const handleDragOver = (event: React.DragEvent<HTMLDivElement>) => {
    event.preventDefault();
    setIsDragging(true);
  };

  const handleDragLeave = () => setIsDragging(false);

  const showLoadingIndicator = isLoading && uploads.length === 0;

  return (
    <div className="admin-container">
      <div className="admin-content">
        <h1 className="admin-title">Data Management</h1>
        <p className="admin-subtitle">Upload and monitor datasets across Surveillance, Clinical, and Genomic.</p>

        <div className="upload-panel">
          <div className="upload-panel-header">
            <div>
              <h2>Dataset Upload</h2>
              <p>
                Select the analytical domain, then choose a dataset file. You can also drag and drop a CSV or ZIP here.
              </p>
            </div>
          </div>

          <div
            className={`upload-dropzone ${isDragging ? 'dragging' : ''}`}
            onDragOver={handleDragOver}
            onDragLeave={handleDragLeave}
            onDrop={handleDrop}
            onClick={openUploadPopup}
          >
            <CloudUploadIcon sx={{ fontSize: 50, color: '#505081' }} />
            <p className="upload-dropzone-text">
              Drop a CSV for Surveillance or a ZIP for Clinical, or select Upload dataset to begin.
            </p>
            <Button
              startIcon={isUploading ? <CircularProgress size={18} color="inherit" /> : <CloudUploadIcon />}
              variant="contained"
              disabled={isUploading}
              sx={{
                background: '#505081',
                '&:hover': { background: '#3f3f6d' },
                textTransform: 'none',
                borderRadius: '999px',
                px: 2.5,
                fontWeight: 600,
                color: '#ffffff',
                '&.Mui-disabled': {
                  color: '#ffffff',
                  opacity: 0.8,
                  background: '#505081',
                },
                boxShadow: 'none',
              }}
            >
              {isUploading ? 'Uploading…' : 'Upload dataset'}
            </Button>
            <small>{pendingFile?.name ?? 'CSV (Surveillance) and ZIP (Clinical) files supported, up to 2GB each.'}</small>
            {fileValidationError && <small className="upload-file-error">{fileValidationError}</small>}
          </div>
        </div>

        {showLoadingIndicator ? (
          <Box display="flex" justifyContent="center" alignItems="center" minHeight="260px">
            <CircularProgress />
          </Box>
        ) : uploads.length > 0 ? (
          <Box className="upload-grid-wrapper">
            <DataGrid columns={columns} rows={uploads} keyField="id" isLoading={false} actions={getUploadActions} />
          </Box>
        ) : null}
      </div>

      <DatasetUploadPopup
        open={popupOpen}
        file={pendingFile}
        onSuccess={() => {
          dispatch(fetchDatasetUploadsRequest());
        }}
        onClose={() => {
          setPopupOpen(false);
          setPendingFile(null);
        }}
      />

      <ConfirmDialog
        open={pendingCancelJobId !== null}
        title="Cancel Upload Job"
        message="Cancel this upload job?"
        onConfirm={() => {
          if (!pendingCancelJobId) return;
          dispatch(controlDatasetRequest({ jobId: pendingCancelJobId, action: 'cancel' }));
          setPendingCancelJobId(null);
        }}
        onCancel={() => setPendingCancelJobId(null)}
        confirmButtonText="Cancel Job"
        cancelButtonText="Back"
        confirmButtonColor="error"
        isLoading={isLoading}
      />

      <ConfirmDialog
        open={pendingDeleteJobId !== null}
        title="Delete Job"
        message="Delete this job? This will soft-delete all entries created by this upload."
        onConfirm={() => {
          if (!pendingDeleteJobId) return;
          dispatch(controlDatasetRequest({ jobId: pendingDeleteJobId, action: 'delete' }));
          setPendingDeleteJobId(null);
        }}
        onCancel={() => setPendingDeleteJobId(null)}
        confirmButtonText="Delete Job"
        cancelButtonText="Back"
        confirmButtonColor="error"
        isLoading={isLoading}
      />
    </div>
  );
};

export default DataManagementPage;
