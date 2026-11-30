// Author: vishrut.bhushan
// Code-first model management with activation toggle

import React, { useEffect, useMemo } from 'react';
import { useDispatch, useSelector } from 'react-redux';
import { Alert, Box } from '@mui/material';
import ToggleOnIcon from '@mui/icons-material/ToggleOn';
import ToggleOffIcon from '@mui/icons-material/ToggleOff';
import DataGrid, { DataGridColumn, DataGridAction } from '../../../components/DataGrid';
import {
  fetchModelJobsRequest,
  toggleModelActivationRequest,
} from '../../../store/slices/admin/modelJobsSlice';
import { RootState, AppDispatch } from '../../../store';
import { ModelRecord } from '../../../types/admin';
import '../../../styles/admin/AdminPage.css';

const formatBytes = (bytes: number | null | undefined) => {
  if (!bytes) return 'N/A';
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
  return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
};

const ModelManagementPage: React.FC = () => {
  const dispatch = useDispatch<AppDispatch>();
  const { records, isLoading, isToggling, error } = useSelector((state: RootState) => state.modelJobs);

  useEffect(() => {
    dispatch(fetchModelJobsRequest());
  }, [dispatch]);

  const columns = useMemo<DataGridColumn<ModelRecord>[]>(
    () => [
      { id: 'modelName', label: 'Model Name', width: '26%' },
      { id: 'modelType', label: 'Type', width: '10%' },
      {
        id: 'modelSize',
        label: 'Size',
        width: '14%',
        render: (value: number) => formatBytes(value),
      },
      {
        id: 'status',
        label: 'Status',
        width: '16%',
        render: (value: string) => (
          <span className={`upload-status-chip status-chip-${value === 'unavailable' ? 'inactive' : value.toLowerCase()}`}>
            {value}
          </span>
        ),
      },
    ],
    []
  );

  const handleToggle = (record: ModelRecord) => {
    dispatch(
      toggleModelActivationRequest({ modelId: record.id, activate: record.status !== 'active' })
    );
  };

  const getRowActions = (record: ModelRecord): DataGridAction[] => {
    return [
      {
        label: record.status === 'unavailable' ? 'Model file missing' : record.status === 'active' ? 'Deactivate' : 'Activate',
        onClick: () => handleToggle(record),
        color: record.status === 'active' ? 'warning' : 'success',
        icon: record.status === 'active'
          ? <ToggleOnIcon fontSize="small" />
          : <ToggleOffIcon fontSize="small" />,
        disabled: isToggling || record.status === 'unavailable',
      },
    ];
  };

  return (
    <div className="admin-container">
      <div className="admin-content">
        <h1 className="admin-title">AI Model Management</h1>
        <p className="admin-subtitle">Manage models for Surveillance, Clinical, and Genomic inference.</p>

        {error && <Alert severity="error">{error}</Alert>}

        <Box className="user-management-grid-wrapper">
          <DataGrid
            columns={columns}
            rows={records}
            keyField="id"
            isLoading={isLoading}
            actions={getRowActions}
            actionsWidth="96px"
          />
        </Box>
      </div>
    </div>
  );
};

export default ModelManagementPage;
