// Author: vishrut.bhushan
// Admin user management with promote, delete, activate, and inactivate actions

import React, { useEffect, useState, useRef } from 'react';
import { useDispatch, useSelector } from 'react-redux';
import {
  Box,
  CircularProgress,
} from '@mui/material';
import BlockOutlinedIcon from '@mui/icons-material/BlockOutlined';
import DeleteForeverIcon from '@mui/icons-material/DeleteForever';
import ArrowUpwardIcon from '@mui/icons-material/ArrowUpward';
import CheckCircleOutlineIcon from '@mui/icons-material/CheckCircleOutline';
import DataGrid, { DataGridColumn, DataGridAction } from '../../../components/DataGrid';
import ConfirmDialog from '../../../components/ConfirmDialog';
import {
  fetchUsersRequest,
  promoteUserRequest,
  deleteUserRequest,
  activateUserRequest,
  inactivateUserRequest,
} from '../../../store/slices/admin/userManagementSlice';
import { RootState, AppDispatch } from '../../../store';
import { User } from '../../../types/admin';
import '../../../styles/admin/AdminPage.css';

interface ConfirmAction {
  type: 'promote' | 'delete' | 'activate' | 'inactivate' | null;
  user: User | null;
}

interface ConfirmationContent {
  title: string;
  message: React.ReactNode;
  confirmText: string;
  confirmColor: 'success' | 'warning' | 'error' | 'primary';
}

/** Admin user management with promote, delete, activate, and inactivate. */
const UserManagementPage: React.FC = () => {
  const dispatch = useDispatch<AppDispatch>();
  const { users, isLoading, actionLoading } = useSelector(
    (state: RootState) => state.userManagement
  );
  const currentUser = useSelector((state: RootState) => state.auth.user);

  const [confirmAction, setConfirmAction] = useState<ConfirmAction>({
    type: null,
    user: null,
  });
  const prevActionLoadingRef = useRef(false);

  useEffect(() => {
    dispatch(fetchUsersRequest());
  }, [dispatch]);

  useEffect(() => {
    if (prevActionLoadingRef.current && !actionLoading) {
      setConfirmAction({ type: null, user: null });
    }
    prevActionLoadingRef.current = actionLoading;
  }, [actionLoading]);

  const handlePromote = (user: User) => {
    setConfirmAction({ type: 'promote', user });
  };

  const handleDelete = (user: User) => {
    setConfirmAction({ type: 'delete', user });
  };

  const handleActivate = (user: User) => {
    setConfirmAction({ type: 'activate', user });
  };

  const handleInactivate = (user: User) => {
    setConfirmAction({ type: 'inactivate', user });
  };

  const handleConfirmAction = () => {
    if (!confirmAction.user) return;

    switch (confirmAction.type) {
      case 'promote':
        dispatch(promoteUserRequest({ userId: confirmAction.user.id }));
        break;
      case 'delete':
        dispatch(deleteUserRequest({ userId: confirmAction.user.id }));
        break;
      case 'activate':
        dispatch(activateUserRequest({ userId: confirmAction.user.id }));
        break;
      case 'inactivate':
        dispatch(inactivateUserRequest({ userId: confirmAction.user.id }));
        break;
    }
  };

  const handleCloseConfirm = () => {
    if (!actionLoading) {
      setConfirmAction({ type: null, user: null });
    }
  };

  const getConfirmDialogContent = (): ConfirmationContent | null => {
    switch (confirmAction.type) {
      case 'promote':
        return {
          title: 'Promote User to Admin',
          message: (
            <>
              Are you sure you want to promote "{confirmAction.user?.username}" to ADMIN?
              <br />
              This user will receive full administrative permissions immediately.
            </>
          ),
          confirmText: 'Promote',
          confirmColor: 'success' as const,
        };
      case 'delete':
        return {
          title: 'Delete User',
          message: (
            <>
              Are you sure you want to delete "{confirmAction.user?.username}"?
              <br />
              This action is permanent and cannot be undone.
            </>
          ),
          confirmText: 'Delete',
          confirmColor: 'error' as const,
        };
      case 'activate':
        return {
          title: 'Activate User',
          message: (
            <>
              Are you sure you want to activate "{confirmAction.user?.username}"?
              <br />
              The user will regain access immediately.
            </>
          ),
          confirmText: 'Activate',
          confirmColor: 'success' as const,
        };
      case 'inactivate':
        return {
          title: 'Inactivate User',
          message: (
            <>
              Are you sure you want to inactivate "{confirmAction.user?.username}"?
              <br />
              They will be blocked from logging in until reactivated.
            </>
          ),
          confirmText: 'Inactivate',
          confirmColor: 'warning' as const,
        };
      default:
        return null;
    }
  };

  const columns: DataGridColumn<User>[] = [
    {
      id: 'username',
      label: 'User Name',
      width: '20%',
    },
    {
      id: 'email',
      label: 'User Email',
      width: '25%',
    },
    {
      id: 'lastLogin',
      label: 'Last Logged In',
      width: '20%',
      render: (value: string | null) =>
        value
          ? new Date(value).toLocaleString('en-US', {
              year: 'numeric',
              month: 'short',
              day: 'numeric',
              hour: '2-digit',
              minute: '2-digit',
            })
          : 'Never',
    },
    {
      id: 'isActive',
      label: 'Status',
      width: '15%',
      render: (value: boolean) => (
        <span className={`status-chip ${value ? 'status-chip-active' : 'status-chip-inactive'}`}>
          {value ? 'Active' : 'Inactive'}
        </span>
      ),
    },
    {
      id: 'role',
      label: 'Role',
      width: '15%',
      render: (value: string) => (
        <span className="role-chip">{value}</span>
      ),
    },
  ];

  const getActions = (user: User): DataGridAction[] => {
    const actions: DataGridAction[] = [];
    const isCurrentUser = currentUser?.id === user.id;

    if (user.isActive && !isCurrentUser) {
      actions.push({
        label: 'Inactivate',
        icon: <BlockOutlinedIcon fontSize="small" />, 
        onClick: () => handleInactivate(user),
        color: 'warning',
        disabled: actionLoading,
      });
    }

    if (!user.isActive) {
      actions.push({
        label: 'Activate',
        icon: <CheckCircleOutlineIcon fontSize="small" />, 
        onClick: () => handleActivate(user),
        color: 'success',
        disabled: actionLoading,
      });
    }

    if (user.role !== 'ADMIN') {
      actions.push({
        label: 'Delete',
        icon: <DeleteForeverIcon fontSize="small" />, 
        onClick: () => handleDelete(user),
        color: 'error',
        disabled: actionLoading,
      });
    }

    if (user.role === 'VIEWER') {
      actions.push({
        label: 'Promote',
        icon: <ArrowUpwardIcon fontSize="small" />, 
        onClick: () => handlePromote(user),
        color: 'primary',
        disabled: actionLoading,
      });
    }

    return actions;
  };

  const dialogContent = getConfirmDialogContent();

  return (
    <div className="admin-container">
      <div className="admin-content">
        <h1 className="admin-title">User Management</h1>
        <p className="admin-subtitle">
          Manage system users and roles
        </p>

        {isLoading ? (
          <Box display="flex" justifyContent="center" alignItems="center" minHeight="400px">
            <CircularProgress />
          </Box>
        ) : (
          <Box className="user-management-grid-wrapper">
            <DataGrid
              columns={columns}
              rows={users}
              keyField="id"
              isLoading={isLoading}
              actions={getActions}
            />
          </Box>
        )}
      </div>

      {dialogContent && (
        <ConfirmDialog
          open={confirmAction.type !== null}
          title={dialogContent.title}
          message={dialogContent.message}
          confirmButtonText={dialogContent.confirmText}
          confirmButtonColor={dialogContent.confirmColor}
          onConfirm={handleConfirmAction}
          onCancel={handleCloseConfirm}
          isLoading={actionLoading}
        />
      )}
    </div>
  );
};

export default UserManagementPage;

